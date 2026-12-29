package dev.kevin.ruc.support;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

/**
 * Arnés compartido de los *IT end-to-end de T-10 (clases A/B/C): contenedores que espejan
 * {@code infra/compose.yaml}, WireMock embebido reutilizando {@code infra/wiremock/} sin
 * copiarlo, y helpers de observación (request journal, consumer de eventos, cliente Redis
 * directo, comprobación de fugas P-03). Infraestructura de test, no criterio.
 *
 * <p>Límites declarados (H-4, igual que en T-09): estos *IT requieren Docker local activo,
 * un puerto host libre (el de Kafka se reserva con {@code ServerSocket(0)} y se fija con
 * {@code addFixedExposedPort}; la ventana TOCTOU se acepta en laboratorio) y NO ejecución
 * concurrente de las mismas clases (mismo puerto fijo y mismos tópicos). Sin lógica de
 * reintento.</p>
 */
public final class E2ESupport {

    public static final String REDIS_PASSWORD = "test-redis-password";
    public static final String TOPIC_EVENTS = "ruc.verification.events";
    public static final String TOPIC_DLT = "ruc.verification.events.dlt";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private E2ESupport() {
    }

    /** Redis 7.4-alpine con --requirepass, como {@code infra/compose.yaml}. */
    public static GenericContainer<?> redisContainer() {
        return new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379)
            .withCommand("redis-server", "--requirepass", REDIS_PASSWORD);
    }

    /** Reserva un puerto libre con {@code ServerSocket(0)} y lo suelta: queda libre (para
     *  reservarlo el contenedor Kafka) o cerrado (para simular dependencias caídas). Debe
     *  llamarse JUSTO antes de usarlo, no en class-init: una reserva en discovery queda
     *  obsoleta entre clases del mismo fork (TOCTOU, ver t10-verde-mvn-verify-intento1.log). */
    public static int puertoLibre() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo reservar un puerto libre", e);
        }
    }

    /** WireMock embebido con rootDirectory en {@code infra/wiremock/} (mappings/ + __files/). */
    public static WireMockServer arrancarWireMock() {
        WireMockServer server = new WireMockServer(options()
            .withRootDirectory(localizarStubsVersionados().toString())
            .dynamicPort());
        server.start();
        return server;
    }

    /** Cuántas peticiones llegaron al stub con este RUC en el cuerpo (request journal). */
    public static long peticionesAlStub(WireMockServer wireMock, String ruc) {
        return wireMock.getAllServeEvents().stream()
            .filter(evento -> evento.getRequest().getBodyAsString().contains(ruc))
            .count();
    }

    /** Cliente Redis directo del test (no a través del adaptador) para observar la forma física. */
    public static StringRedisTemplate clienteRedisDirecto(GenericContainer<?> redis) {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(
            redis.getHost(), redis.getMappedPort(6379));
        config.setPassword(RedisPassword.of(REDIS_PASSWORD));
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config,
            LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(500)).build());
        factory.afterPropertiesSet();
        StringRedisTemplate template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return template;
    }

    /**
     * Lee TODOS los eventos del tópico desde el principio (assign + seekToBeginning, sin grupo)
     * hasta alcanzar los end-offsets o un deadline. Devuelve lista vacía solo cuando la lectura
     * tuvo éxito y no hay eventos (tópico ausente o sin mensajes); cualquier fallo de lectura
     * (broker caído, timeout) PROPAGA la excepción (H-2: nunca un vacío que finja ausencia).
     */
    public static List<JsonNode> leerEventosDelTopico(String bootstrap, String topic) throws Exception {
        Map<String, Object> props = Map.of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap,
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false",
            ConsumerConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "10000");
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            List<org.apache.kafka.common.PartitionInfo> infos = consumer.partitionsFor(topic);
            if (infos == null || infos.isEmpty()) {
                return List.of(); // lectura exitosa: el tópico no existe -> cero eventos
            }
            List<TopicPartition> partitions = infos.stream()
                .map(info -> new TopicPartition(topic, info.partition()))
                .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Map<TopicPartition, Long> endOffsets = consumer.endOffsets(partitions);
            List<JsonNode> eventos = new ArrayList<>();
            long deadlineNs = System.nanoTime() + Duration.ofSeconds(20).toNanos();
            while (System.nanoTime() < deadlineNs) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(300));
                for (ConsumerRecord<String, String> record : records) {
                    eventos.add(MAPPER.readTree(record.value()));
                }
                boolean alDia = partitions.stream()
                    .allMatch(p -> consumer.position(p) >= endOffsets.getOrDefault(p, 0L));
                if (alDia) {
                    break;
                }
            }
            return eventos;
        }
    }

    /**
     * P-03 (H-1, helper único compartido): ninguna respuesta de error expone la URL base del
     * padrón, ni XML/SOAP/namespace, ni tokens JWT, ni eco del header Authorization.
     */
    public static ResultActions sinFugas(ResultActions result, String baseUrlPadron) throws Exception {
        return result.andExpect(content().string(not(containsString(baseUrlPadron))))
            .andExpect(content().string(not(containsString("soapenv"))))
            .andExpect(content().string(not(containsString("service.consultaruc.registro.servicio2.sunat.gob.pe"))))
            .andExpect(content().string(not(containsString("eyJ"))))
            .andExpect(header().doesNotExist(HttpHeaders.AUTHORIZATION));
    }

    /** Localiza {@code infra/wiremock/} subiendo desde el directorio de trabajo. */
    public static Path localizarStubsVersionados() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        while (dir != null) {
            Path candidato = dir.resolve(Path.of("infra", "wiremock"));
            if (Files.isDirectory(candidato.resolve("mappings"))
                && Files.isDirectory(candidato.resolve("__files"))) {
                return candidato;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException(
            "No se encontró infra/wiremock (mappings + __files) desde " + System.getProperty("user.dir"));
    }

    /**
     * Harness de test (infraestructura, no criterio): apache/kafka:3.9.0 en KRaft con los env
     * de {@code infra/compose.yaml} y puerto host fijo, para que el advertised sea routable
     * desde la JVM de test en Windows. {@code addFixedExposedPort} es protected en TC 2.0.5:
     * por eso la subclase. Sin tocar pom.xml (opción A aprobada en T-09).
     *
     * <p>El puerto host se reserva en {@link #start()} (no en el constructor/class-init): una
     * reserva anticipada queda obsoleta si otra clase del mismo fork la reutiliza antes de que
     * este contenedor arranque.</p>
     */
    public static final class KafkaKraftContainer extends GenericContainer<KafkaKraftContainer> {

        private int hostPort;

        public KafkaKraftContainer() {
            super(DockerImageName.parse("apache/kafka:3.9.0"));
            withExposedPorts(9092);
            withEnv("CLUSTER_ID", "MkU3OEVBNTcwNTJENDM2Qg")
                .withEnv("KAFKA_NODE_ID", "1")
                .withEnv("KAFKA_PROCESS_ROLES", "broker,controller")
                .withEnv("KAFKA_LISTENERS", "INTERNAL://:29092,EXTERNAL://:9092,CONTROLLER://:29093")
                .withEnv("KAFKA_LISTENER_SECURITY_PROTOCOL_MAP",
                    "INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT")
                .withEnv("KAFKA_CONTROLLER_LISTENER_NAMES", "CONTROLLER")
                .withEnv("KAFKA_INTER_BROKER_LISTENER_NAME", "INTERNAL")
                .withEnv("KAFKA_CONTROLLER_QUORUM_VOTERS", "1@127.0.0.1:29093")
                .withEnv("KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR", "1")
                .withEnv("KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR", "1")
                .withEnv("KAFKA_TRANSACTION_STATE_LOG_MIN_ISR", "1")
                .withEnv("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0");
            waitingFor(Wait.forListeningPort());
            withStartupTimeout(Duration.ofSeconds(120));
        }

        /** Puerto host del listener EXTERNAL, disponible tras {@link #start()}. */
        public int getHostPort() {
            return hostPort;
        }

        @Override
        public void start() {
            hostPort = puertoLibre();
            addFixedExposedPort(hostPort, 9092);
            withEnv("KAFKA_ADVERTISED_LISTENERS",
                "INTERNAL://127.0.0.1:29092,EXTERNAL://127.0.0.1:" + hostPort);
            super.start();
        }
    }
}
