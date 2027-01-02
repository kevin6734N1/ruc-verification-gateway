package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import dev.kevin.ruc.infrastructure.config.KafkaMessagingConfiguration;
import dev.kevin.ruc.infrastructure.persistence.PostgresAuditRepository;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertAll;

@Import(AuditoriaDltCaidoE2EIT.FailingAuditRepositoryConfiguration.class)
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "app.kafka.listener-auto-startup=true",
    "app.kafka.topic-dlt=DLT INVALIDO",
    "spring.kafka.admin.fail-fast=false"
})
@ActiveProfiles("local")
@Testcontainers
@Tag("R-17")
@Tag("RN-09")
class AuditoriaDltCaidoE2EIT {

    private static final String LISTENER_ID = "auditEventListener";
    private static final String GROUP_ID = "ruc-verification-audit";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final Duration OBSERVACION = Duration.ofSeconds(15);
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
    JdbcClient jdbcClient;

    @Autowired
    KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    FailingAuditRepository failingAuditRepository;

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
            E2ESupport.TOPIC_EVENTS, "DLT INVALIDO");
        Map<String, Object> props = new HashMap<>(messaging.producerProps(bootstrap()));
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        testProducerFactory = new DefaultKafkaProducerFactory<>(props);
        testProducer = new KafkaTemplate<>(testProducerFactory);
    }

    @AfterAll
    static void cerrarRecursos() {
        if (testProducerFactory != null) {
            testProducerFactory.destroy();
        }
        wireMock.stop();
    }

    @Test
    void R_17_RN_09_dltInaccesibleDetienePreservaOffsetYReentregaTrasRearranque() throws Exception {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440010");
        UUID centinelaId = UUID.fromString("123e4567-e89b-42d3-a456-556642440011");
        assertThat(listenerRegistry).isNotNull();
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        assertThat(container).isNotNull();

        try {
            failingAuditRepository.failOn(eventId);
            RecordMetadata metadata = testProducer.send(E2ESupport.TOPIC_EVENTS, 0,
                eventId.toString(), eventoValido(eventId)).get(10, TimeUnit.SECONDS)
                .getRecordMetadata();
            testProducer.send(E2ESupport.TOPIC_EVENTS, 0,
                centinelaId.toString(), eventoValido(centinelaId)).get(10, TimeUnit.SECONDS);

            assertThat(failingAuditRepository.awaitFourthAttempt(TIMEOUT))
                .as("El fallo de persistencia debe agotar los cuatro intentos")
                .isTrue();

            ConditionTimeoutException stopTimeout = esperarParada(container);
            int intentosAntesDeObservar = failingAuditRepository.attempts();
            try {
                await().during(OBSERVACION).atMost(TIMEOUT)
                    .pollInterval(Duration.ofMillis(200))
                    .until(() -> failingAuditRepository.attempts() == intentosAntesDeObservar);
            } catch (ConditionTimeoutException e) {
                // La comparación final convierte el crecimiento en aserción, no en Error de timeout.
            }
            int intentosDespuesDeObservar = failingAuditRepository.attempts();
            TopicPartition partition = new TopicPartition(
                E2ESupport.TOPIC_EVENTS, metadata.partition());
            long offset = offsetConfirmado(partition);
            long filasCentinela = countPorEventId(centinelaId);

            assertAll(
                () -> assertThat(stopTimeout)
                    .as("El container debe detenerse dentro del timeout")
                    .isNull(),
                () -> assertThat(container.isRunning())
                    .as("Container detenido tras fallo de publicación en DLT")
                    .isFalse(),
                () -> assertThat(intentosAntesDeObservar)
                    .as("Intentos al terminar la espera de parada")
                    .isEqualTo(4),
                () -> assertThat(intentosDespuesDeObservar)
                    .as("Intentos estables durante la ventana de 15 s")
                    .isEqualTo(intentosAntesDeObservar),
                () -> assertThat(offset)
                    .as("Offset del registro fallido sin confirmar")
                    .isLessThan(metadata.offset() + 1),
                () -> assertThat(filasCentinela)
                    .as("Centinela detrás del fallo en la misma partición")
                    .isZero()
            );

            failingAuditRepository.recover();
            container.start();
            ConditionTimeoutException recoveryTimeout = esperarRecuperacion(
                eventId, centinelaId, partition, metadata.offset());
            long filasOriginalRecuperadas = countPorEventId(eventId);
            long filasCentinelaRecuperadas = countPorEventId(centinelaId);
            long offsetRecuperado = offsetConfirmado(partition);
            int intentosTrasRearranque = failingAuditRepository.attempts();

            assertAll(
                () -> assertThat(filasOriginalRecuperadas)
                    .as("Evento original reentregado; timeout Awaitility: %s", recoveryTimeout)
                    .isEqualTo(1),
                () -> assertThat(filasCentinelaRecuperadas)
                    .as("Centinela procesado tras reanudar; timeout Awaitility: %s", recoveryTimeout)
                    .isEqualTo(1),
                () -> assertThat(intentosTrasRearranque)
                    .as("La recuperación no debe reiniciar ni incrementar los intentos")
                    .isEqualTo(4),
                () -> assertThat(offsetRecuperado)
                    .as("Offset confirmado que cubre el evento original; timeout Awaitility: %s",
                        recoveryTimeout)
                    .isGreaterThanOrEqualTo(metadata.offset() + 1)
            );
        } finally {
            container.stop();
        }
    }

    private static ConditionTimeoutException esperarParada(MessageListenerContainer container) {
        try {
            await().atMost(OBSERVACION).pollInterval(Duration.ofMillis(100))
                .until(() -> !container.isRunning());
            return null;
        } catch (ConditionTimeoutException e) {
            return e;
        }
    }

    private ConditionTimeoutException esperarRecuperacion(UUID eventId, UUID centinelaId,
            TopicPartition partition, long offsetOriginal) {
        try {
            await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(200))
                .until(() -> countPorEventId(eventId) == 1
                    && countPorEventId(centinelaId) == 1
                    && offsetConfirmado(partition) >= offsetOriginal + 1);
            return null;
        } catch (ConditionTimeoutException e) {
            return e;
        }
    }

    private long countPorEventId(UUID eventId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria WHERE event_id = ?")
            .param(1, eventId)
            .query(Long.class)
            .single();
    }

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

    private static byte[] eventoValido(UUID eventId) {
        return MAPPER.writeValueAsBytes(Map.of(
            "eventId", eventId.toString(),
            "ruc", "20000000001",
            "consultadoPor", "consumidor-1",
            "consultadoEn", "2026-01-01T00:00:00Z",
            "estadoOperacion", "OK",
            "origen", "HIT_CACHE",
            "latenciaMs", 12,
            "emitidoEn", "2026-01-01T00:00:01Z"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FailingAuditRepositoryConfiguration {

        @Bean
        @Primary
        FailingAuditRepository failingAuditRepository(PostgresAuditRepository delegate) {
            return new FailingAuditRepository(delegate);
        }
    }

    static class FailingAuditRepository implements AuditRepositoryPort {

        private final PostgresAuditRepository delegate;
        private final AtomicInteger attempts = new AtomicInteger();
        private volatile UUID failedEventId;
        private volatile CountDownLatch fourthAttempt = new CountDownLatch(1);

        FailingAuditRepository(PostgresAuditRepository delegate) {
            this.delegate = delegate;
        }

        void failOn(UUID eventId) {
            attempts.set(0);
            fourthAttempt = new CountDownLatch(1);
            failedEventId = eventId;
        }

        void recover() {
            failedEventId = null;
        }

        int attempts() {
            return attempts.get();
        }

        boolean awaitFourthAttempt(Duration timeout) throws InterruptedException {
            return fourthAttempt.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        @Override
        public void save(RegistroAuditoria registro) {
            UUID armado = failedEventId;
            if (armado != null && armado.equals(registro.eventId())) {
                if (attempts.incrementAndGet() == 4) {
                    fourthAttempt.countDown();
                }
                throw new DataAccessResourceFailureException("Fallo de persistencia armado para H-1");
            }
            delegate.save(registro);
        }

        @Override
        public PaginaAuditorias findPage(int page, int size) {
            // T-16: lectura delegada al adaptador real (este fake solo arma fallos de save).
            return delegate.findPage(page, size);
        }

        @Override
        public MetricasOperativas aggregateStats() {
            // T-17: lectura delegada al adaptador real.
            return delegate.aggregateStats();
        }
    }
}
