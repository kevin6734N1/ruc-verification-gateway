package dev.kevin.ruc.integration;

import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.EventoVerificacion;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.infrastructure.config.KafkaMessagingConfiguration;
import dev.kevin.ruc.infrastructure.messaging.KafkaEventPublisher;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-09 · *IT del productor Kafka síncrono ({@link KafkaEventPublisher}) y de los tópicos
 * {@link org.apache.kafka.clients.admin.NewTopic} de {@link KafkaMessagingConfiguration},
 * con Testcontainers (apache/kafka:3.9.0 KRaft, espejando infra/compose.yaml). JUnit plano:
 * la configuración se instancia directamente (sin Spring) y se reutilizan sus mismas
 * instancias NewTopic; KafkaAdmin crea los tópicos.
 *
 * <p>Harness del contenedor (infraestructura de test, no criterio): {@link KafkaContainer}
 * de testcontainers 2.0.5 no arranca apache/kafka:3.9.0 (su script anuncia 0.0.0.0, que
 * Kafka 3.9 rechaza), así que se usa {@link GenericContainer} del core con los env de
 * infra/compose.yaml y puerto host fijo — sin tocar pom.xml (opción A aprobada).</p>
 *
 * <p>Límites declarados (H-1, aceptados por el orquestador): requiere Docker local activo y
 * un puerto host libre (se reserva con {@code ServerSocket(0)} y se fija con
 * {@code addFixedExposedPort}; la ventana TOCTOU entre reserva y bind se acepta en laboratorio)
 * y NO debe ejecutarse concurrentemente consigo mismo (mismo puerto fijo). Sin reintentos.</p>
 */
@Testcontainers
@Tag("R-07")
@Tag("R-16")
class KafkaEventPublisherIT {

    private static final String TOPIC_EVENTS = "ruc.verification.events";
    private static final String TOPIC_DLT = "ruc.verification.events.dlt";
    /** KAFKA_SEND_TIMEOUT_MS=5500 por defecto (app.kafka.send-timeout-ms). */
    private static final Duration SEND_TIMEOUT = Duration.ofMillis(5500);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** Puerto host fijo libre, reservado antes de crear el contenedor (harness de test). */
    private static final int KAFKA_PORT = reservarPuertoLibre();

    @Container
    static final GenericContainer<?> KAFKA = new KafkaKraftContainer(KAFKA_PORT);

    /** Bootstrap routable desde la JVM de test en Windows (coincide con el advertised). */
    private static final String BOOTSTRAP = "127.0.0.1:" + KAFKA_PORT;

    private static KafkaMessagingConfiguration config;
    private static ProducerFactory<String, String> producerFactory;
    private static KafkaEventPublisher publisher;

    @BeforeAll
    static void levantar() {
        config = new KafkaMessagingConfiguration(TOPIC_EVENTS, TOPIC_DLT);
        // Sondeo de preparación (no patrón de logs Confluent): el broker responde a AdminClient.
        try (AdminClient admin = AdminClient.create(config.adminProps(BOOTSTRAP))) {
            Awaitility.await().atMost(Duration.ofSeconds(90)).pollInterval(Duration.ofSeconds(1))
                .until(() -> {
                    try {
                        admin.describeCluster().clusterId().get(3, TimeUnit.SECONDS);
                        return true;
                    } catch (Exception e) {
                        return false;
                    }
                });
        }
        // KafkaAdmin crea los tópicos con las MISMAS instancias NewTopic de la configuración.
        KafkaAdmin admin = new KafkaAdmin(config.adminProps(BOOTSTRAP));
        Awaitility.await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofSeconds(1))
            .until(() -> {
                try {
                    admin.createOrModifyTopics(config.eventsTopic(), config.dltTopic());
                    return true;
                } catch (Exception e) {
                    return false;
                }
            });
        producerFactory = new DefaultKafkaProducerFactory<>(config.producerProps(BOOTSTRAP));
        publisher = new KafkaEventPublisher(new KafkaTemplate<>(producerFactory), TOPIC_EVENTS, SEND_TIMEOUT);
    }

    @Test
    void R_07_kafkaAdminCreaLosTopicosConLasParticionesAprobadas() throws Exception {
        try (AdminClient admin = AdminClient.create(config.adminProps(BOOTSTRAP))) {
            Map<String, TopicDescription> descripcion = admin
                .describeTopics(List.of(TOPIC_EVENTS, TOPIC_DLT))
                .allTopicNames()
                .get(30, TimeUnit.SECONDS);
            assertThat(descripcion.get(TOPIC_EVENTS).partitions()).hasSize(3); // ADR-004: 3 particiones
            // H-2 (decisión del orquestador, opción b): del DLT solo se afirma su existencia;
            // ni la fila T-09 ni ADR-004 fijan su número de particiones.
            assertThat(descripcion).containsKey(TOPIC_DLT);
        }
    }

    @Test
    void R_07_R_16_publishPublicaEnt004ConClaveEventIdContenidoNullYemitidoEnConZ() {
        EventoVerificacion evento = new EventoVerificacion(
            UUID.fromString("123e4567-e89b-42d3-a456-556642440000"),
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-12-29T10:15:30Z"),
            EstadoOperacion.OK,
            OrigenDato.HIT_CACHE,
            123L,
            null,
            Instant.parse("2026-12-29T10:15:31Z"));

        publisher.publish(evento);

        Map<String, Object> consumerProps = Map.of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, BOOTSTRAP,
            ConsumerConfig.GROUP_ID_CONFIG, "it-" + UUID.randomUUID(),
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(consumerProps)) {
            consumer.subscribe(List.of(TOPIC_EVENTS));
            // Poll en bucle con deadline de 15 s (misma robustez de reintento que Awaitility)
            // + guarda de aserción: en ROJO (publish no-op) el rojo es por ASERCIÓN y no por
            // ConditionTimeoutException, que failsafe contaría como error y no como fallo.
            ConsumerRecord<String, String> record = null;
            long deadlineNs = System.nanoTime() + Duration.ofSeconds(15).toNanos();
            while (record == null && System.nanoTime() < deadlineNs) {
                ConsumerRecords<String, String> records = consumer.poll(Duration.ofMillis(200));
                for (ConsumerRecord<String, String> r : records) {
                    if (TOPIC_EVENTS.equals(r.topic()) && evento.eventId().toString().equals(r.key())) {
                        record = r;
                    }
                }
            }
            assertThat(record).as("mensaje publicado con clave eventId en %s", TOPIC_EVENTS).isNotNull();

            assertThat(record.key()).isEqualTo(evento.eventId().toString()); // clave = eventId (ADR-004)

            // Payload JSON ENT-004: los 9 campos, sin metadatos extra.
            JsonNode json = MAPPER.readTree(record.value());
            assertThat(json.size()).isEqualTo(9);
            assertThat(json.get("eventId").asString()).isEqualTo("123e4567-e89b-42d3-a456-556642440000");
            assertThat(json.get("ruc").asString()).isEqualTo("20000000001");
            assertThat(json.get("consultadoPor").asString()).isEqualTo("consumidor-1");
            assertThat(json.get("consultadoEn").asString()).isEqualTo("2026-12-29T10:15:30Z");
            assertThat(json.get("estadoOperacion").asString()).isEqualTo("OK");
            assertThat(json.get("origen").asString()).isEqualTo("HIT_CACHE");
            assertThat(json.get("latenciaMs").asLong()).isEqualTo(123L);
            JsonNode contenido = json.get("contenido");
            assertThat(contenido).isNotNull();          // la clave existe en el cable...
            assertThat(contenido.isNull()).isTrue();    // ...y su valor es null explícito (MVP)
            assertThat(json.get("emitidoEn").asString()).isEqualTo("2026-12-29T10:15:31Z");
            // H-1 de la iteración 1 (diferido a T-09): el sufijo Z se certifica en el JSON real.
            assertThat(json.get("emitidoEn").asString()).endsWith("Z");
        }
    }

    @Test
    void R_07_laConfigDelProductorEsLaAprobadaPorAdr004() {
        Map<String, Object> props = producerFactory.getConfigurationProperties();
        assertThat(props).containsEntry(ProducerConfig.ACKS_CONFIG, "all");
        assertThat(props).containsEntry(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
        assertThat(props).containsEntry(ProducerConfig.LINGER_MS_CONFIG, 0);
        assertThat(props).containsEntry(ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000);
        assertThat(props).containsEntry(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 2000);
        assertThat(props).containsEntry(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 5000);
    }

    @Test
    void R_07_publishConCeroConsumidoresRetornaSinEsperarConsumidores() throws Exception {
        // Ningún consumer suscrito en este test: publish no espera a CU-05 ni a ningún
        // consumer (RNF-04); solo espera la confirmación del broker.
        long offsetAntes = endOffsetTotal(TOPIC_EVENTS);
        long inicio = System.nanoTime();
        publisher.publish(eventoDePrueba());
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(transcurridoMs).isLessThan(10_000L);
        // Y el mensaje quedó persistido de verdad en el broker con cero consumers activos:
        // sin esta aserción, un publish no-op (esqueleto ROJO) pasaría verde solo por la cota.
        assertThat(endOffsetTotal(TOPIC_EVENTS)).isGreaterThan(offsetAntes);
    }

    /** Suma de los end-offsets de TODAS las particiones del topic. Descubre el número de
     *  particiones dinámicamente (1 en el esqueleto ROJO, 3 en VERDE) para no depender
     *  de la configuración bajo prueba. */
    private static long endOffsetTotal(String topic) throws Exception {
        try (AdminClient admin = AdminClient.create(config.adminProps(BOOTSTRAP))) {
            int particiones = admin.describeTopics(List.of(topic)).allTopicNames()
                .get(30, TimeUnit.SECONDS).get(topic).partitions().size();
            Map<TopicPartition, OffsetSpec> spec = new HashMap<>();
            for (int i = 0; i < particiones; i++) {
                spec.put(new TopicPartition(topic, i), OffsetSpec.latest());
            }
            return admin.listOffsets(spec).all().get(30, TimeUnit.SECONDS).values().stream()
                .mapToLong(ListOffsetsResult.ListOffsetsResultInfo::offset).sum();
        }
    }

    @Test
    void R_07_brokerCaidoLanzaDependencyUnavailableDentroDeCota() throws IOException {
        // Mecanismo aprobado por el orquestador: bootstrap a puerto cerrado en vez de
        // stop/start del contenedor compartido (frágil en este Docker Desktop; evidencia
        // en el log del intento 1 de T-08). La aserción es idéntica a la versión anterior.
        int puertoCerrado;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoCerrado = socket.getLocalPort();
        }
        ProducerFactory<String, String> factoryCaida = new DefaultKafkaProducerFactory<>(
            config.producerProps("127.0.0.1:" + puertoCerrado));
        KafkaEventPublisher publisherCaido = new KafkaEventPublisher(
            new KafkaTemplate<>(factoryCaida), TOPIC_EVENTS, SEND_TIMEOUT);

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> publisherCaido.publish(eventoDePrueba()))
            .isInstanceOf(DependencyUnavailableException.class); // fallo confirmado -> 503 en T-10
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        // Cota: max.block.ms=5000 (metadatos) + send-timeout 5500 + margen.
        // ADR-004: son cotas distintas y no forman una única cota HTTP total.
        assertThat(transcurridoMs).isLessThan(20_000L);
    }

    private static EventoVerificacion eventoDePrueba() {
        return new EventoVerificacion(
            UUID.randomUUID(),
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-12-29T10:15:30Z"),
            EstadoOperacion.OK,
            OrigenDato.FETCHED_SOAP,
            42L,
            null,
            Instant.parse("2026-12-29T10:15:31Z"));
    }

    private static int reservarPuertoLibre() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo reservar un puerto libre para Kafka", e);
        }
    }

    /**
     * Harness de test (infraestructura, no criterio): apache/kafka:3.9.0 en KRaft con los env
     * de infra/compose.yaml y puerto host fijo, para que el advertised sea routable desde la
     * JVM de test en Windows. {@code addFixedExposedPort} es protected en TC 2.0.5: por eso
     * la subclase. Sin tocar pom.xml (opción A aprobada por el orquestador).
     */
    private static final class KafkaKraftContainer extends GenericContainer<KafkaKraftContainer> {

        KafkaKraftContainer(int hostPort) {
            super(DockerImageName.parse("apache/kafka:3.9.0"));
            withExposedPorts(9092);
            addFixedExposedPort(hostPort, 9092);
            withEnv("CLUSTER_ID", "MkU3OEVBNTcwNTJENDM2Qg")
                .withEnv("KAFKA_NODE_ID", "1")
                .withEnv("KAFKA_PROCESS_ROLES", "broker,controller")
                .withEnv("KAFKA_LISTENERS", "INTERNAL://:29092,EXTERNAL://:9092,CONTROLLER://:29093")
                .withEnv("KAFKA_ADVERTISED_LISTENERS",
                    "INTERNAL://127.0.0.1:29092,EXTERNAL://127.0.0.1:" + hostPort)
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
    }
}
