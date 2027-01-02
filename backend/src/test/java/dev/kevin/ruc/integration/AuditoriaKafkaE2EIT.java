package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import dev.kevin.ruc.infrastructure.config.KafkaMessagingConfiguration;
import dev.kevin.ruc.infrastructure.persistence.PostgresAuditRepository;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(AuditoriaKafkaE2EIT.BlockingAuditRepositoryConfiguration.class)
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "app.kafka.listener-auto-startup=true"
})
@ActiveProfiles("local")
@Testcontainers
@Tag("R-08")
@Tag("R-17")
@Tag("RNF-04")
class AuditoriaKafkaE2EIT {

    private static final String RUC = "20000000001";
    private static final String LISTENER_ID = "auditEventListener";
    private static final String GROUP_ID = "ruc-verification-audit";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
        DockerImageName.parse("postgres:16-alpine"))
        .withDatabaseName("ruc_gateway")
        .withUsername("test")
        .withPassword("test");

    @Container
    static final GenericContainer<?> REDIS = E2ESupport.redisContainer();

    @Container
    static final E2ESupport.KafkaKraftContainer KAFKA = new E2ESupport.KafkaKraftContainer();

    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    private static DefaultKafkaProducerFactory<String, byte[]> testProducerFactory;
    private static KafkaTemplate<String, byte[]> testProducer;

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient jdbcClient;

    @Autowired
    BlockingAuditRepository blockingAuditRepository;

    @Autowired(required = false)
    KafkaListenerEndpointRegistry listenerRegistry;

    MockMvc mockMvc;

    private static String bootstrap() {
        return "127.0.0.1:" + KAFKA.getHostPort();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl());
        registry.add("spring.datasource.username", () -> POSTGRES.getUsername());
        registry.add("spring.datasource.password", () -> POSTGRES.getPassword());
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.data.redis.host", () -> REDIS.getHost());
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> E2ESupport.REDIS_PASSWORD);
        registry.add("spring.kafka.bootstrap-servers", () -> bootstrap());
        registry.add("app.soap.base-url", () -> "http://127.0.0.1:" + wireMock.port());
        registry.add("app.security.jwt.local-secret", () -> localSecret());
    }

    @BeforeAll
    static void crearProductor() {
        KafkaMessagingConfiguration messaging = new KafkaMessagingConfiguration(
            E2ESupport.TOPIC_EVENTS, E2ESupport.TOPIC_DLT);
        Map<String, Object> props = new HashMap<>(messaging.producerProps(bootstrap()));
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        testProducerFactory = new DefaultKafkaProducerFactory<>(props);
        testProducer = new KafkaTemplate<>(testProducerFactory);
    }

    @BeforeEach
    void crearMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterAll
    static void cerrarRecursos() {
        if (testProducerFactory != null) {
            testProducerFactory.destroy();
        }
        wireMock.stop();
    }

    @Test
    void R_08_RNF_04_respuestaNoEsperaPersistenciaYOffsetSeConfirmaDespues() throws Exception {
        assertNotNull(listenerRegistry, "Debe existir KafkaListenerEndpointRegistry");
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        assertNotNull(container, "Debe existir el container " + LISTENER_ID);

        try {
            container.pause();
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(100))
                .until(container::isContainerPaused);

            Set<String> eventIdsPrevios = registrosDelRuc(RUC).stream()
                .map(AuditoriaKafkaE2EIT::eventIdDe)
                .collect(Collectors.toSet());

            mockMvc.perform(get("/api/v1/taxpayers/" + RUC).with(mockJwt("CONSUMER")))
                .andExpect(status().isOk());

            List<ConsumerRecord<byte[], byte[]>> nuevos = List.of();
            ConditionTimeoutException aparicionTimeout = null;
            try {
                nuevos = await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                    .until(() -> registrosDelRuc(RUC).stream()
                        .filter(record -> !eventIdsPrevios.contains(eventIdDe(record)))
                        .toList(), lista -> !lista.isEmpty());
            } catch (ConditionTimeoutException e) {
                aparicionTimeout = e;
            }
            assertThat(nuevos)
                .as("Debe aparecer un evento nuevo para %s tras el 200; timeout Awaitility: %s",
                    RUC, aparicionTimeout)
                .hasSize(1);

            ConsumerRecord<byte[], byte[]> registroNuevo = nuevos.get(0);
            String eventId = eventIdDe(registroNuevo);
            assertThat(eventId).as("eventId en el JSON del evento nuevo").isNotBlank();
            TopicPartition partition = new TopicPartition(
                E2ESupport.TOPIC_EVENTS, registroNuevo.partition());
            long offset = registroNuevo.offset();

            assertThat(countPorEventId(eventId))
                .as("La respuesta 200 no debe esperar la persistencia asíncrona")
                .isZero();
            assertThat(offsetConfirmado(partition))
                .as("El offset %d no debe confirmarse con el listener pausado", offset)
                .isLessThan(offset + 1);

            blockingAuditRepository.blockNextSave(UUID.fromString(eventId));
            container.resume();

            assertThat(blockingAuditRepository.awaitSaveEntered(TIMEOUT))
                .as("Debe entrar el save bloqueado de %s antes del INSERT real", eventId)
                .isTrue();

            assertThat(countPorEventId(eventId))
                .as("El save de %s está bloqueado antes del INSERT real", eventId)
                .isZero();
            assertThat(offsetConfirmado(partition))
                .as("El offset %d no debe confirmarse mientras el save está bloqueado", offset)
                .isLessThan(offset + 1);

            blockingAuditRepository.allowSave();

            ConditionTimeoutException persistenciaTimeout = null;
            try {
                // La fila puede hacerse visible justo antes del commit: se esperan ambos efectos.
                await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                    .until(() -> countPorEventId(eventId) == 1
                        && offsetConfirmado(partition) >= offset + 1);
            } catch (ConditionTimeoutException e) {
                persistenciaTimeout = e;
            }

            assertThat(countPorEventId(eventId))
                .as("Fila de %s tras allowSave; timeout Awaitility: %s", eventId, persistenciaTimeout)
                .isEqualTo(1);
            assertThat(offsetConfirmado(partition))
                .as("Offset de %s confirmado solo después de persistir", eventId)
                .isGreaterThanOrEqualTo(offset + 1);
        } finally {
            blockingAuditRepository.allowSave();
            container.resume();
        }
    }

    @Test
    @Tag("R-09")
    void R_09_jsonInvalidoVaDirectoADltSinReintentosYNoBloquea() throws Exception {
        UUID eventIdCorrupto = UUID.fromString("123e4567-e89b-42d3-a456-556642440001");
        UUID eventIdCentinela = UUID.fromString("123e4567-e89b-42d3-a456-556642440002");
        byte[] jsonInvalido = "{\"eventId\":".getBytes(StandardCharsets.US_ASCII);
        byte[] centinela = MAPPER.writeValueAsBytes(Map.of(
            "eventId", eventIdCentinela.toString(),
            "ruc", RUC,
            "consultadoPor", "consumidor-1",
            "consultadoEn", "2026-01-01T00:00:00Z",
            "estadoOperacion", "OK",
            "origen", "HIT_CACHE",
            "latenciaMs", 12,
            "emitidoEn", "2026-01-01T00:00:01Z"));

        enviarAParticionCero(eventIdCorrupto.toString(), jsonInvalido);
        ConsumerRecord<byte[], byte[]> registroCorrupto = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, eventIdCorrupto.toString());
        assertThat(registroCorrupto).as("Registro corrupto en el tópico principal").isNotNull();

        enviarAParticionCero(eventIdCentinela.toString(), centinela);
        ConsumerRecord<byte[], byte[]> registroCentinela = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, eventIdCentinela.toString());
        assertThat(registroCentinela).as("Registro centinela en el tópico principal").isNotNull();
        assertThat(registroCorrupto.partition()).isZero();
        assertThat(registroCentinela.partition()).isZero();
        assertThat(registroCentinela.offset()).isGreaterThan(registroCorrupto.offset());

        ConsumerRecord<byte[], byte[]> registroDlt = esperarRegistroCrudo(
            E2ESupport.TOPIC_DLT, eventIdCorrupto.toString());
        assertThat(registroDlt)
            .as("El JSON inválido debe llegar directamente al DLT sin reintentos")
            .isNotNull();

        assertThat(registroDlt.value()).isEqualTo(jsonInvalido);
        assertThat(headerComoString(registroDlt, "motivoError")).isNotNull();
        assertThat(registroDlt.headers().lastHeader("mensajeOriginal")).isNull();
        assertThat(headerComoString(registroDlt, "recibidoEn")).isNotNull();
        assertThat(deliveryAttempt(registroDlt)).isEqualTo(1);

        TopicPartition particionCorrupta = new TopicPartition(
            E2ESupport.TOPIC_EVENTS, registroCorrupto.partition());
        ConditionTimeoutException centinelaTimeout = null;
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> countPorEventId(eventIdCentinela.toString()) == 1
                    && offsetConfirmado(particionCorrupta) >= registroCorrupto.offset() + 1);
        } catch (ConditionTimeoutException e) {
            centinelaTimeout = e;
        }

        assertThat(countPorEventId(eventIdCentinela.toString()))
            .as("El centinela posterior debe persistir; timeout Awaitility: %s", centinelaTimeout)
            .isEqualTo(1);
        assertThat(offsetConfirmado(particionCorrupta))
            .as("Offset del corrupto confirmado después del DLT y del centinela")
            .isGreaterThanOrEqualTo(registroCorrupto.offset() + 1);
    }

    @Test
    @Tag("R-09")
    @Tag("RN-09")
    void R_09_RN_09_tombstoneVaADltEnIntento1ConMotivoPropio() throws Exception {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440012");
        UUID centinelaId = UUID.fromString("123e4567-e89b-42d3-a456-556642440013");

        enviarAParticionCero(eventId.toString(), null);
        ConsumerRecord<byte[], byte[]> tombstone = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, eventId.toString());
        assertThat(tombstone).as("Tombstone en el tópico principal").isNotNull();
        assertThat(tombstone.value()).isNull();

        enviarAParticionCero(centinelaId.toString(), eventoValidoParaPersistencia(centinelaId));
        ConsumerRecord<byte[], byte[]> registroDlt = esperarRegistroCrudo(
            E2ESupport.TOPIC_DLT, eventId.toString());
        assertThat(registroDlt).as("Tombstone desviado al DLT").isNotNull();
        esperarFila(centinelaId.toString(), 1);

        assertAll(
            () -> assertThat(deliveryAttempt(registroDlt))
                .as("El tombstone no debe consumir reintentos")
                .isEqualTo(1),
            () -> assertThat(headerComoString(registroDlt, "motivoError"))
                .as("Motivo propio del tombstone")
                .isEqualTo("mensaje sin payload")
        );
    }

    @Test
    @Tag("R-09")
    @Tag("RN-09")
    void R_09_RN_09_mensajeGrandeVaADltSinDuplicarPayloadNiBloquear() throws Exception {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440017");
        UUID centinelaId = UUID.fromString("123e4567-e89b-42d3-a456-556642440018");
        byte[] payload = new byte[600_000];
        Arrays.fill(payload, (byte) ' ');
        payload[payload.length - 1] = (byte) '{';
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        assertThat(container).isNotNull();
        boolean dltRecibido = false;

        try {
            RecordMetadata metadata = testProducer.send(E2ESupport.TOPIC_EVENTS, 0,
                eventId.toString(), payload).get(10, TimeUnit.SECONDS).getRecordMetadata();
            testProducer.send(E2ESupport.TOPIC_EVENTS, 0, centinelaId.toString(),
                eventoValidoParaPersistencia(centinelaId)).get(10, TimeUnit.SECONDS);

            ConsumerRecord<byte[], byte[]> registroDlt = esperarRegistroCrudo(
                E2ESupport.TOPIC_DLT, eventId.toString());
            dltRecibido = registroDlt != null;
            TopicPartition partition = new TopicPartition(
                E2ESupport.TOPIC_EVENTS, metadata.partition());
            ConditionTimeoutException processingTimeout = esperarCentinelaYOffset(
                centinelaId, partition, metadata.offset());
            long filasCentinela = countPorEventId(centinelaId.toString());
            long offset = offsetConfirmado(partition);
            boolean running = container.isRunning();

            assertAll(
                () -> assertThat(registroDlt)
                    .as("DLT del payload grande; la espera capturó timeout sin Error")
                    .isNotNull(),
                () -> assertThat(running)
                    .as("El container debe seguir running")
                    .isTrue(),
                () -> assertThat(filasCentinela)
                    .as("Centinela persistido; timeout Awaitility: %s", processingTimeout)
                    .isEqualTo(1),
                () -> assertThat(offset)
                    .as("Offset avanzado sobre el payload grande; timeout Awaitility: %s",
                        processingTimeout)
                    .isGreaterThanOrEqualTo(metadata.offset() + 1)
            );
            assertAll(
                () -> assertThat(registroDlt.value())
                    .as("VALUE del DLT idéntico byte a byte")
                    .isEqualTo(payload),
                () -> assertThat(registroDlt.headers().lastHeader("mensajeOriginal"))
                    .as("No debe duplicarse el payload en una cabecera")
                    .isNull(),
                () -> assertThat(headerComoString(registroDlt, "motivoError"))
                    .isNotBlank(),
                () -> assertThat(headerComoString(registroDlt, "recibidoEn"))
                    .isNotBlank(),
                () -> assertThat(deliveryAttempt(registroDlt)).isEqualTo(1)
            );
        } finally {
            if (!dltRecibido) {
                container.stop();
            }
        }
    }

    @Test
    @Tag("R-17")
    void R_17_falloPersistenciaReintenta1_2_4sYDltSinBloquear() throws Exception {
        UUID eventIdFallido = UUID.fromString("123e4567-e89b-42d3-a456-556642440003");
        UUID eventIdCentinela = UUID.fromString("123e4567-e89b-42d3-a456-556642440004");
        byte[] eventoFallido = eventoValidoParaPersistencia(eventIdFallido);
        byte[] centinela = eventoValidoParaPersistencia(eventIdCentinela);

        blockingAuditRepository.failAlways(eventIdFallido);
        try {
            enviarAParticionCero(eventIdFallido.toString(), eventoFallido);
            ConsumerRecord<byte[], byte[]> registroFallido = esperarRegistroCrudo(
                E2ESupport.TOPIC_EVENTS, eventIdFallido.toString());
            assertThat(registroFallido).as("Evento con fallo en el tópico principal").isNotNull();

            enviarAParticionCero(eventIdCentinela.toString(), centinela);
            ConsumerRecord<byte[], byte[]> registroCentinela = esperarRegistroCrudo(
                E2ESupport.TOPIC_EVENTS, eventIdCentinela.toString());
            assertThat(registroCentinela).as("Centinela en el tópico principal").isNotNull();
            assertThat(registroFallido.partition()).isZero();
            assertThat(registroCentinela.partition()).isZero();
            assertThat(registroCentinela.offset()).isGreaterThan(registroFallido.offset());

            ConsumerRecord<byte[], byte[]> registroDlt = esperarRegistroCrudo(
                E2ESupport.TOPIC_DLT, eventIdFallido.toString());
            assertThat(registroDlt).as("Debe llegar el evento fallido al DLT").isNotNull();
            assertThat(registroDlt.value()).isEqualTo(eventoFallido);
            assertThat(headerComoString(registroDlt, "motivoError"))
                .isEqualTo("DataAccessResourceFailureException");

            List<Long> intentos = blockingAuditRepository.failureAttempts();
            assertThat(deliveryAttempt(registroDlt))
                .as("Intentos registrados=%s", intentos.size())
                .isEqualTo(4);
            assertThat(intentos).hasSize(4);
            assertThat(intentos.get(1) - intentos.get(0))
                .isGreaterThanOrEqualTo(Duration.ofMillis(900).toNanos());
            assertThat(intentos.get(2) - intentos.get(1))
                .isGreaterThanOrEqualTo(Duration.ofMillis(1900).toNanos());
            assertThat(intentos.get(3) - intentos.get(2))
                .isGreaterThanOrEqualTo(Duration.ofMillis(3900).toNanos());

            TopicPartition particionFallida = new TopicPartition(
                E2ESupport.TOPIC_EVENTS, registroFallido.partition());
            ConditionTimeoutException centinelaTimeout = null;
            try {
                await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                    .until(() -> countPorEventId(eventIdFallido.toString()) == 0
                        && countPorEventId(eventIdCentinela.toString()) == 1
                        && offsetConfirmado(particionFallida) >= registroFallido.offset() + 1);
            } catch (ConditionTimeoutException e) {
                centinelaTimeout = e;
            }

            assertThat(countPorEventId(eventIdFallido.toString())).isZero();
            assertThat(countPorEventId(eventIdCentinela.toString()))
                .as("El centinela no debe bloquearse; timeout Awaitility: %s", centinelaTimeout)
                .isEqualTo(1);
            assertThat(offsetConfirmado(particionFallida))
                .isGreaterThanOrEqualTo(registroFallido.offset() + 1);
        } finally {
            blockingAuditRepository.clearFailure();
        }
    }

    @Test
    @Tag("R-09")
    @Tag("RN-09")
    void R_09_RN_09_dltNoExponeHeadersDeExcepcionNiSecretos() throws Exception {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440014");
        UUID centinelaId = UUID.fromString("123e4567-e89b-42d3-a456-556642440015");
        byte[] eventoFallido = eventoValidoParaPersistencia(eventId);
        String mensajeSensible = "jdbc:postgresql://host/db password=hunter2";
        String causaSensible = "jdbc:postgresql://cause-host/db password=cause-secret";

        blockingAuditRepository.failAlwaysWithCause(eventId, mensajeSensible,
            new IllegalStateException(causaSensible));
        try {
            enviarAParticionCero(eventId.toString(), eventoFallido);
            ConsumerRecord<byte[], byte[]> registroFallido = esperarRegistroCrudo(
                E2ESupport.TOPIC_EVENTS, eventId.toString());
            assertThat(registroFallido).as("Evento sensible en el tópico principal").isNotNull();

            enviarAParticionCero(centinelaId.toString(), eventoValidoParaPersistencia(centinelaId));
            ConsumerRecord<byte[], byte[]> registroDlt = esperarRegistroCrudo(
                E2ESupport.TOPIC_DLT, eventId.toString());
            assertThat(registroDlt).as("Evento fallido en el DLT").isNotNull();
            esperarFila(centinelaId.toString(), 1);

            assertAll(
                () -> assertThat(registroDlt.headers().lastHeader(
                    KafkaHeaders.DLT_EXCEPTION_MESSAGE)).as("Header de mensaje técnico").isNull(),
                () -> assertThat(registroDlt.headers().lastHeader(
                    KafkaHeaders.DLT_EXCEPTION_STACKTRACE)).as("Header de stacktrace").isNull(),
                () -> assertThat(registroDlt.headers().lastHeader(
                    KafkaHeaders.DLT_EXCEPTION_FQCN)).as("Header de FQCN").isNull(),
                () -> assertThat(registroDlt.headers().lastHeader(
                    KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN)).as("Header de FQCN de causa").isNull(),
                () -> assertThat(registroDlt.headers()).allSatisfy(header ->
                    assertThat(header.key() + "=" + (header.value() == null ? ""
                        : new String(header.value(), StandardCharsets.UTF_8)))
                        .doesNotContain("hunter2", "cause-secret")),
                () -> assertThat(headerComoString(registroDlt, "motivoError"))
                    .as("motivoError propio conservado")
                    .isNotBlank(),
                () -> assertThat(registroDlt.value())
                    .as("VALUE del DLT conservado byte a byte")
                    .isEqualTo(eventoFallido),
                () -> assertThat(registroDlt.headers().lastHeader("mensajeOriginal"))
                    .as("mensajeOriginal no debe duplicar el VALUE")
                    .isNull(),
                () -> assertThat(headerComoString(registroDlt, "recibidoEn"))
                    .as("recibidoEn conservado")
                    .isNotBlank()
            );
        } finally {
            blockingAuditRepository.clearFailure();
        }
    }

    @Test
    @Tag("R-08")
    void R_08_reentregaMismoEventIdNoDuplicaYOffsetAvanza() throws Exception {
        UUID eventIdA = UUID.fromString("123e4567-e89b-42d3-a456-556642440005");
        UUID eventIdB = UUID.fromString("123e4567-e89b-42d3-a456-556642440006");
        byte[] eventoA = eventoValidoParaPersistencia(eventIdA);
        byte[] eventoB = eventoValidoParaPersistencia(eventIdB);

        enviarAParticionCero(eventIdA.toString(), eventoA);
        ConsumerRecord<byte[], byte[]> registroA = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, eventIdA.toString());
        assertThat(registroA).as("Registro original A").isNotNull();
        esperarFila(eventIdA.toString(), 1);

        byte[] copiaA = eventoA.clone();
        enviarAParticionCero(eventIdA.toString(), copiaA);
        ConsumerRecord<byte[], byte[]> registroCopia = esperarRegistroCrudoDespuesDe(
            E2ESupport.TOPIC_EVENTS, eventIdA.toString(), registroA.offset());
        assertThat(registroCopia).as("Copia byte a byte de A").isNotNull();
        assertThat(registroCopia.value()).isEqualTo(eventoA);

        enviarAParticionCero(eventIdB.toString(), eventoB);
        ConsumerRecord<byte[], byte[]> registroB = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, eventIdB.toString());
        assertThat(registroB).as("Centinela B").isNotNull();
        assertThat(registroA.partition()).isZero();
        assertThat(registroCopia.partition()).isZero();
        assertThat(registroB.partition()).isZero();
        assertThat(registroCopia.offset()).isGreaterThan(registroA.offset());
        assertThat(registroB.offset()).isGreaterThan(registroCopia.offset());

        // B está detrás de la copia en la misma partición: su fila demuestra que la copia ya fue procesada.
        esperarFila(eventIdB.toString(), 1);

        assertThat(countPorEventId(eventIdA.toString())).isEqualTo(1);
        RegistroAuditoria leidoA = leerRegistroAuditoria(eventIdA.toString());
        RegistroAuditoria esperadoA = new RegistroAuditoria(
            eventIdA,
            RUC,
            "consumidor-1",
            Instant.parse("2026-01-01T00:00:00Z"),
            EstadoOperacion.OK,
            OrigenDato.HIT_CACHE,
            12L,
            null);
        assertThat(leidoA.persistidoEn()).isNotNull();
        assertThat(leidoA)
            .usingRecursiveComparison()
            .ignoringFields("persistidoEn")
            .isEqualTo(esperadoA);

        TopicPartition particionCopia = new TopicPartition(
            E2ESupport.TOPIC_EVENTS, registroCopia.partition());
        ConditionTimeoutException offsetTimeout = null;
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> offsetConfirmado(particionCopia) >= registroCopia.offset() + 1);
        } catch (ConditionTimeoutException e) {
            offsetTimeout = e;
        }
        assertThat(offsetConfirmado(particionCopia))
            .as("Offset posterior a la copia; timeout Awaitility: %s", offsetTimeout)
            .isGreaterThanOrEqualTo(registroCopia.offset() + 1);

        assertThat(leerRegistrosCrudos(E2ESupport.TOPIC_DLT).stream()
            .noneMatch(record -> eventIdA.toString().equals(claveDe(record))))
            .as("A no debe terminar en el DLT")
            .isTrue();
    }

    @Test
    @Tag("R-10")
    void R_10_operacionesHttpNoModificanNiBorranHistorial() throws Exception {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440007");
        enviarAParticionCero(eventId.toString(), eventoValidoParaPersistencia(eventId));
        esperarFila(eventId.toString(), 1);

        RegistroAuditoria original = leerRegistroAuditoria(eventId.toString());
        assertThat(original.persistidoEn()).isNotNull();

        String path = "/api/v1/audits/" + eventId;
        mockMvc.perform(put(path).with(mockJwt("ADMIN")))
            .andExpect(status().isForbidden());
        mockMvc.perform(patch(path).with(mockJwt("ADMIN")))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete(path).with(mockJwt("ADMIN")))
            .andExpect(status().isForbidden());

        RegistroAuditoria despues = leerRegistroAuditoria(eventId.toString());
        assertThat(despues)
            .as("Historial completo, incluida persistidoEn")
            .usingRecursiveComparison()
            .isEqualTo(original);
    }

    @Test
    @Tag("R-09")
    void R_09_matrizContratoInvalidoVaDirectoADltSinReintentos() {
        assertAll(
            () -> verificarCaso("bytesNoUtf8", uuidDe("bytesNoUtf8"),
                new byte[] {(byte) 0xC3, 0x28}),
            () -> verificarCaso("jsonRootNull", uuidDe("jsonRootNull"),
                "null".getBytes(StandardCharsets.US_ASCII)),
            () -> verificarCaso("jsonRootArray", uuidDe("jsonRootArray"),
                "[]".getBytes(StandardCharsets.US_ASCII)),
            () -> verificarCasoAlterado("eventIdAusente", payload -> payload.remove("eventId")),
            () -> verificarCasoAlterado("eventIdMalformado",
                payload -> payload.put("eventId", "1-1-1-1-1")),
            () -> verificarCasoAlterado("consultadoEnAusente",
                payload -> payload.remove("consultadoEn")),
            () -> verificarCasoAlterado("consultadoEnMalformado",
                payload -> payload.put("consultadoEn", "2026-01-01")),
            () -> verificarCasoAlterado("estadoOperacionAusente",
                payload -> payload.remove("estadoOperacion")),
            () -> verificarCasoAlterado("estadoOperacionMalformado",
                payload -> payload.put("estadoOperacion", "PENDIENTE")),
            () -> verificarCasoAlterado("emitidoEnAusente", payload -> payload.remove("emitidoEn")),
            () -> verificarCasoAlterado("emitidoEnConOffset",
                payload -> payload.put("emitidoEn", "2026-01-01T00:00:00+01:00")),
            () -> verificarCasoAlterado("okOrigenNull", payload -> payload.putNull("origen")),
            () -> verificarCasoAlterado("timeoutOrigenHitCache",
                payload -> payload.put("estadoOperacion", "TIMEOUT"))
        );
    }

    private void verificarCasoAlterado(String nombre, Consumer<ObjectNode> alteracion)
            throws Exception {
        UUID key = uuidDe(nombre);
        ObjectNode payload = payloadEnt004(key);
        alteracion.accept(payload);
        verificarCaso(nombre, key, MAPPER.writeValueAsBytes(payload));
    }

    private void verificarCaso(String nombre, UUID key, byte[] payload) throws Exception {
        enviarAParticionCero(key.toString(), payload);
        ConsumerRecord<byte[], byte[]> corrupto = esperarRegistroCrudo(
            E2ESupport.TOPIC_EVENTS, key.toString());
        assertThat(corrupto).as("Registro principal de %s", nombre).isNotNull();
        assertThat(corrupto.partition()).as("Partición de %s", nombre).isZero();

        UUID centinelaId = uuidDe(nombre + ":centinela");
        enviarAParticionCero(centinelaId.toString(), eventoValidoParaPersistencia(centinelaId));

        ConsumerRecord<byte[], byte[]> dlt = esperarRegistroCrudo(
            E2ESupport.TOPIC_DLT, key.toString());
        assertThat(dlt).as("DLT de %s", nombre).isNotNull();
        assertThat(dlt.value()).as("Valor DLT de %s", nombre).isEqualTo(payload);
        assertThat(dlt.headers().lastHeader("mensajeOriginal"))
            .as("mensajeOriginal ausente en %s", nombre)
            .isNull();
        assertThat(headerComoString(dlt, "motivoError"))
            .as("motivoError de %s", nombre)
            .isNotBlank();

        String recibidoEn = headerComoString(dlt, "recibidoEn");
        assertThat(recibidoEn).as("recibidoEn Z de %s", nombre).endsWith("Z");
        assertThatCode(() -> Instant.parse(recibidoEn))
            .as("recibidoEn ISO parseable de %s", nombre)
            .doesNotThrowAnyException();
        assertThat(deliveryAttempt(dlt)).as("Intento DLT de %s", nombre).isEqualTo(1);

        TopicPartition particion = new TopicPartition(
            E2ESupport.TOPIC_EVENTS, corrupto.partition());
        ConditionTimeoutException timeout = null;
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> countPorEventId(centinelaId.toString()) == 1
                    && offsetConfirmado(particion) >= corrupto.offset() + 1);
        } catch (ConditionTimeoutException e) {
            timeout = e;
        }
        assertThat(countPorEventId(centinelaId.toString()))
            .as("Fila centinela de %s; timeout Awaitility: %s", nombre, timeout)
            .isEqualTo(1);
        assertThat(offsetConfirmado(particion))
            .as("Offset posterior a %s; timeout Awaitility: %s", nombre, timeout)
            .isGreaterThanOrEqualTo(corrupto.offset() + 1);
    }

    private static ObjectNode payloadEnt004(UUID eventId) {
        ObjectNode payload = MAPPER.createObjectNode();
        payload.put("eventId", eventId.toString());
        payload.put("ruc", RUC);
        payload.put("consultadoPor", "consumidor-1");
        payload.put("consultadoEn", "2026-01-01T00:00:00Z");
        payload.put("estadoOperacion", "OK");
        payload.put("origen", "HIT_CACHE");
        payload.put("latenciaMs", 12);
        payload.putNull("contenido");
        payload.put("emitidoEn", "2026-01-01T00:00:01Z");
        return payload;
    }

    private static UUID uuidDe(String nombre) {
        return UUID.nameUUIDFromBytes(nombre.getBytes(StandardCharsets.UTF_8));
    }

    private long countPorEventId(String eventId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria WHERE event_id = ?")
            .param(1, UUID.fromString(eventId))
            .query(Long.class)
            .single();
    }

    private void esperarFila(String eventId, long esperado) {
        ConditionTimeoutException timeout = null;
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> countPorEventId(eventId) == esperado);
        } catch (ConditionTimeoutException e) {
            timeout = e;
        }
        assertThat(countPorEventId(eventId))
            .as("Fila de %s; timeout Awaitility: %s", eventId, timeout)
            .isEqualTo(esperado);
    }

    private ConditionTimeoutException esperarCentinelaYOffset(UUID centinelaId,
            TopicPartition partition, long offsetOriginal) {
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> countPorEventId(centinelaId.toString()) == 1
                    && offsetConfirmado(partition) >= offsetOriginal + 1);
            return null;
        } catch (ConditionTimeoutException e) {
            return e;
        }
    }

    private RegistroAuditoria leerRegistroAuditoria(String eventId) {
        return jdbcClient.sql("""
            SELECT event_id, ruc, consultado_por, consultado_en,
                   estado_operacion, origen, latencia_ms, persistido_en
            FROM registro_auditoria
            WHERE event_id = ?
            """)
            .param(1, UUID.fromString(eventId))
            .query((rs, rowNum) -> {
                String origen = rs.getString("origen");
                Timestamp consultadoEn = rs.getTimestamp("consultado_en");
                Timestamp persistidoEn = rs.getTimestamp("persistido_en");
                return new RegistroAuditoria(
                    UUID.fromString(rs.getString("event_id")),
                    rs.getString("ruc"),
                    rs.getString("consultado_por"),
                    consultadoEn.toInstant(),
                    EstadoOperacion.valueOf(rs.getString("estado_operacion")),
                    origen == null ? null : OrigenDato.valueOf(origen),
                    rs.getLong("latencia_ms"),
                    persistidoEn == null ? null : persistidoEn.toInstant());
            })
            .single();
    }

    private static byte[] eventoValidoParaPersistencia(UUID eventId) {
        return MAPPER.writeValueAsBytes(Map.of(
            "eventId", eventId.toString(),
            "ruc", RUC,
            "consultadoPor", "consumidor-1",
            "consultadoEn", "2026-01-01T00:00:00Z",
            "estadoOperacion", "OK",
            "origen", "HIT_CACHE",
            "latenciaMs", 12,
            "emitidoEn", "2026-01-01T00:00:01Z"));
    }

    private static void enviarAParticionCero(String key, byte[] value) throws Exception {
        testProducer.send(E2ESupport.TOPIC_EVENTS, 0, key, value)
            .get(10, TimeUnit.SECONDS);
    }

    private static ConsumerRecord<byte[], byte[]> esperarRegistroCrudo(String topic, String key) {
        return esperarRegistroCrudoDespuesDe(topic, key, -1L);
    }

    private static ConsumerRecord<byte[], byte[]> esperarRegistroCrudoDespuesDe(
            String topic, String key, long offsetAnterior) {
        try {
            return await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> leerRegistrosCrudos(topic).stream()
                    .filter(record -> key.equals(claveDe(record)))
                    .filter(record -> record.offset() > offsetAnterior)
                    .findFirst()
                    .orElse(null), record -> record != null);
        } catch (ConditionTimeoutException e) {
            return null;
        }
    }

    private static String claveDe(ConsumerRecord<byte[], byte[]> record) {
        return new String(record.key(), StandardCharsets.UTF_8);
    }

    private static byte[] headerBytes(ConsumerRecord<byte[], byte[]> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? null : header.value();
    }

    private static String headerComoString(ConsumerRecord<byte[], byte[]> record, String name) {
        byte[] value = headerBytes(record, name);
        return value == null ? null : new String(value, StandardCharsets.UTF_8);
    }

    private static Integer deliveryAttempt(ConsumerRecord<byte[], byte[]> record) {
        Header header = record.headers().lastHeader(KafkaHeaders.DELIVERY_ATTEMPT);
        return header == null || header.value() == null
            ? null
            : ByteBuffer.wrap(header.value()).getInt();
    }

    private static String eventIdDe(ConsumerRecord<byte[], byte[]> record) {
        JsonNode eventId = MAPPER.readTree(record.value()).get("eventId");
        return eventId == null ? null : eventId.asString();
    }

    private static List<ConsumerRecord<byte[], byte[]>> registrosDelRuc(String ruc) throws Exception {
        List<ConsumerRecord<byte[], byte[]>> filtrados = new ArrayList<>();
        for (ConsumerRecord<byte[], byte[]> record : leerRegistrosCrudos(E2ESupport.TOPIC_EVENTS)) {
            JsonNode evento;
            try {
                evento = MAPPER.readTree(record.value());
            } catch (JacksonException e) {
                continue;
            }
            JsonNode rucNode = evento.get("ruc");
            if (rucNode != null && ruc.equals(rucNode.asString())) {
                filtrados.add(record);
            }
        }
        return filtrados;
    }

    private static List<ConsumerRecord<byte[], byte[]>> leerRegistrosCrudos(String topic) throws Exception {
        Map<String, Object> props = Map.of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap(),
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class,
            ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, "false",
            ConsumerConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, "10000");
        try (KafkaConsumer<byte[], byte[]> consumer = new KafkaConsumer<>(props)) {
            List<PartitionInfo> infos = consumer.partitionsFor(topic);
            assertThat(infos).as("Particiones de " + topic).isNotEmpty();
            List<TopicPartition> partitions = infos.stream()
                .map(info -> new TopicPartition(topic, info.partition()))
                .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            Map<TopicPartition, Long> endOffsets = consumer.endOffsets(partitions);
            List<ConsumerRecord<byte[], byte[]>> registros = new ArrayList<>();
            long deadlineNs = System.nanoTime() + TIMEOUT.toNanos();
            boolean alDia = false;
            while (System.nanoTime() < deadlineNs) {
                ConsumerRecords<byte[], byte[]> records = consumer.poll(Duration.ofMillis(200));
                for (ConsumerRecord<byte[], byte[]> record : records) {
                    registros.add(record);
                }
                alDia = partitions.stream()
                    .allMatch(p -> consumer.position(p) >= endOffsets.getOrDefault(p, 0L));
                if (alDia) {
                    break;
                }
            }
            assertThat(alDia).as("Lectura de " + topic + " alcanzada antes del deadline").isTrue();
            return registros;
        }
    }

    /** Devuelve -1 cuando el grupo o la partición todavía no tienen offset confirmado. */
    private static long offsetConfirmado(TopicPartition partition) throws Exception {
        try (AdminClient admin = AdminClient.create(
            Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap()))) {
            try {
                Map<TopicPartition, OffsetAndMetadata> offsets = admin
                    .listConsumerGroupOffsets(GROUP_ID)
                    .partitionsToOffsetAndMetadata()
                    .get(10, TimeUnit.SECONDS);
                OffsetAndMetadata confirmado = offsets.get(partition);
                return confirmado == null ? -1L : confirmado.offset();
            } catch (ExecutionException e) {
                if (e.getCause() instanceof GroupIdNotFoundException) {
                    return -1L;
                }
                throw e;
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class BlockingAuditRepositoryConfiguration {

        @Bean
        @Primary
        BlockingAuditRepository blockingAuditRepository(PostgresAuditRepository delegate) {
            return new BlockingAuditRepository(delegate);
        }
    }

    /** Bloquea el próximo save armado; toda escritura efectiva la realiza el adaptador real. */
    static class BlockingAuditRepository implements AuditRepositoryPort {

        private final PostgresAuditRepository delegate;
        private final AtomicReference<UUID> blockedEventId = new AtomicReference<>();
        private final AtomicReference<UUID> failingEventId = new AtomicReference<>();
        private final List<Long> failureAttemptTimes = new CopyOnWriteArrayList<>();
        private volatile String failureMessage = "Fallo de persistencia armado por el IT";
        private volatile Throwable failureCause;
        private volatile CountDownLatch saveEntered = new CountDownLatch(0);
        private volatile CountDownLatch allowSave = new CountDownLatch(0);

        BlockingAuditRepository(PostgresAuditRepository delegate) {
            this.delegate = delegate;
        }

        void blockNextSave(UUID eventId) {
            saveEntered = new CountDownLatch(1);
            allowSave = new CountDownLatch(1);
            blockedEventId.set(eventId);
        }

        boolean awaitSaveEntered(Duration timeout) throws InterruptedException {
            return saveEntered.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        void allowSave() {
            allowSave.countDown();
        }

        void failAlways(UUID eventId) {
            failAlways(eventId, "Fallo de persistencia armado por el IT");
        }

        void failAlways(UUID eventId, String message) {
            failureAttemptTimes.clear();
            failureMessage = message;
            failureCause = null;
            failingEventId.set(eventId);
        }

        void failAlwaysWithCause(UUID eventId, String message, Throwable cause) {
            failAlways(eventId, message);
            failureCause = cause;
        }

        void clearFailure() {
            failingEventId.set(null);
        }

        List<Long> failureAttempts() {
            return List.copyOf(failureAttemptTimes);
        }

        @Override
        public void save(RegistroAuditoria registro) {
            UUID fallo = failingEventId.get();
            if (fallo != null && fallo.equals(registro.eventId())) {
                failureAttemptTimes.add(System.nanoTime());
                throw new DataAccessResourceFailureException(failureMessage, failureCause);
            }
            UUID armado = blockedEventId.get();
            boolean bloquear = armado != null
                && armado.equals(registro.eventId())
                && blockedEventId.compareAndSet(armado, null);
            if (bloquear) {
                saveEntered.countDown();
                try {
                    if (!allowSave.await(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)) {
                        throw new IllegalStateException(
                            "Timeout esperando allowSave para " + registro.eventId());
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(
                        "Interrumpido esperando allowSave para " + registro.eventId(), e);
                }
            }
            delegate.save(registro);
        }

        @Override
        public PaginaAuditorias findPage(int page, int size) {
            // T-16: lectura delegada al adaptador real (este fake solo arma bloqueos/fallos de save).
            return delegate.findPage(page, size);
        }

        @Override
        public MetricasOperativas aggregateStats() {
            // T-17: lectura delegada al adaptador real.
            return delegate.aggregateStats();
        }
    }
}
