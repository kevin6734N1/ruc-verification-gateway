package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.application.service.ProcesarEventoAuditoriaService;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import dev.kevin.ruc.support.P1WithoutPersistenceTestConfiguration;
import org.springframework.context.annotation.Import;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.TopicDescription;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-10 · Clase A · *IT end-to-end de P1 con TODO arriba: {@code @SpringBootTest} real
 * (contexto completo con seguridad, Camel, Redis y Kafka cableados), MockMvc con
 * {@code mockJwt()}, Testcontainers Redis + Kafka (espejando {@code infra/compose.yaml}) y
 * WireMock embebido reutilizando {@code infra/wiremock/} sin copiarlo. El perfil de test
 * excluye DataSource/Flyway: el contexto arranca sin PostgreSQL (P1 no persiste).
 *
 * <p>Las respuestas de error se afirman contra la forma real de {@code ProblemDetail} en este
 * stack (Spring Framework 7 + Jackson 3): las propiedades van APLANADAS en la raíz del JSON
 * ({@code $.estadoOperacion}), verificado con un probe de serialización antes de congelar
 * estas aserciones.</p>
 */
@Import(P1WithoutPersistenceTestConfiguration.class)
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
    "spring.flyway.enabled=false",
    "spring.kafka.admin.fail-fast=false",
    "app.kafka.listener-auto-startup=false"
})
@ActiveProfiles("local")
@Testcontainers
@Tag("R-14")
@Tag("R-16")
@Tag("R-18")
class VerificacionE2EIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Container
    static final GenericContainer<?> REDIS = E2ESupport.redisContainer();

    @Container
    static final E2ESupport.KafkaKraftContainer KAFKA = new E2ESupport.KafkaKraftContainer();

    /** Bootstrap routable desde la JVM de test; el puerto lo reserva el contenedor en start(). */
    private static String bootstrap() {
        return "127.0.0.1:" + KAFKA.getHostPort();
    }

    /** WireMock arrancado en la inicialización de la clase: disponible para @DynamicPropertySource. */
    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    @Autowired
    WebApplicationContext context;

    @Autowired(required = false)
    KafkaListenerEndpointRegistry listenerRegistry;

    MockMvc mockMvc;

    /** Mismo patrón que SecurityIntegrationHarness (C-1): MockMvc sobre el contexto real con
     *  la cadena de seguridad aplicada. @AutoConfigureMockMvc viviría en spring-boot-webmvc-test,
     *  módulo que no está en el classpath (sin dependencias nuevas). */
    @BeforeEach
    void crearMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static StringRedisTemplate directo;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> REDIS.getHost());
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> E2ESupport.REDIS_PASSWORD);
        registry.add("spring.kafka.bootstrap-servers", () -> bootstrap());
        registry.add("app.soap.base-url", () -> "http://127.0.0.1:" + wireMock.port());
        registry.add("app.security.jwt.local-secret", () -> localSecret());
    }

    @AfterAll
    static void pararWireMock() {
        wireMock.stop();
    }

    /** Cliente Redis directo perezoso: los contenedores ya están arriba cuando lo usa un test. */
    private static StringRedisTemplate directo() {
        if (directo == null) {
            directo = E2ESupport.clienteRedisDirecto(REDIS);
        }
        return directo;
    }

    private static List<JsonNode> eventosDelRuc(String ruc) throws Exception {
        return E2ESupport.leerEventosDelTopico(bootstrap(), E2ESupport.TOPIC_EVENTS).stream()
            .filter(e -> e.has("ruc") && ruc.equals(e.get("ruc").asString()))
            .toList();
    }

    private static Map<String, Object> cuerpoJson(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return MAPPER.readValue(body, new TypeReference<Map<String, Object>>() {
        });
    }

    /** URL base del padrón simulado (para las comprobaciones de fuga P-03, helper en E2ESupport). */
    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    @Test
    @Tag("R-03")
    @Tag("R-04")
    @Tag("R-07")
    void R_03_R_04_R_07_okFetchedSoap200ConNueveCamposEventoYCache() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000007").with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));

        // Body exacto de plan §5: los 9 campos, sin extras.
        Map<String, Object> cuerpo = cuerpoJson(result);
        assertThat(cuerpo).hasSize(9);
        assertThat(cuerpo).containsEntry("ruc", "20000000007")
            .containsEntry("razonSocial", "DISTRIBUIDORA ANDINA PRUEBA SRL")
            .containsEntry("estadoContribuyente", "ACTIVO")
            .containsEntry("condicionDomicilio", "HABIDO")
            .containsEntry("tipoContribuyente", "SOCIEDAD COMERCIAL DE RESP. LTDA")
            .containsEntry("ubigeo", "150131")
            .containsEntry("direccionFiscal", "JR. LOS ANDES 456")
            .containsEntry("origen", "FETCHED_SOAP")
            .containsEntry("estadoOperacion", "OK");
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000007")).isEqualTo(1);

        // R-05: caché escrita con la clave exacta y el JSON plano de 7 campos (ADR-003).
        String clave = "taxpayer:ruc:20000000007";
        assertThat(directo().hasKey(clave)).isTrue();
        JsonNode cacheado = MAPPER.readTree(directo().opsForValue().get(clave));
        assertThat(cacheado.size()).isEqualTo(7);

        // R-07: evento publicado ANTES de responder; consultadoPor = claim sub del JWT (mockJwt).
        List<JsonNode> eventos = eventosDelRuc("20000000007");
        assertThat(eventos).hasSize(1);
        JsonNode evento = eventos.get(0);
        assertThat(evento.get("eventId").asString()).isNotBlank();
        assertThat(evento.get("estadoOperacion").asString()).isEqualTo("OK");
        assertThat(evento.get("origen").asString()).isEqualTo("FETCHED_SOAP");
        assertThat(evento.get("consultadoPor").asString()).isEqualTo("test-subject");
        assertThat(evento.get("contenido").isNull()).isTrue();
        assertThat(evento.get("emitidoEn").asString()).endsWith("Z");
    }

    @Test
    @Tag("R-02")
    @Tag("R-04")
    @Tag("R-07")
    void R_02_R_04_R_07_segundaLlamadaDelMismoRucHitCacheSinSoapYEventoNuevo() throws Exception {
        // Primera llamada: miss → padrón → FETCHED_SOAP (prepara la caché).
        mockMvc.perform(get("/api/v1/taxpayers/20000000001").with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"));
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000001")).isEqualTo(1);

        // Segunda llamada del MISMO RUC: HIT_CACHE sin invocar al padrón (R-02/R-04).
        mockMvc.perform(get("/api/v1/taxpayers/20000000001").with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("HIT_CACHE"))
            .andExpect(jsonPath("$.razonSocial").value("EMPRESA PRUEBA NORMAL SAC"))
            .andExpect(jsonPath("$.estadoContribuyente").value("ACTIVO"))
            .andExpect(jsonPath("$.condicionDomicilio").value("HABIDO"))
            .andExpect(jsonPath("$.tipoContribuyente").value("PERSONA JURIDICA"))
            .andExpect(jsonPath("$.ubigeo").value("150101"))
            .andExpect(jsonPath("$.direccionFiscal").value("AV. PRUEBA 123"))
            .andExpect(jsonPath("$.estadoOperacion").value("OK"));
        // Request journal de WireMock congelado: el camino fue caché, no SOAP.
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000001")).isEqualTo(1);

        // R-07: evento NUEVO con eventId distinto al de la primera llamada.
        List<JsonNode> eventos = eventosDelRuc("20000000001");
        assertThat(eventos).hasSize(2);
        assertThat(eventos.get(0).get("eventId").asString())
            .isNotEqualTo(eventos.get(1).get("eventId").asString());
        assertThat(eventos).anyMatch(e -> "FETCHED_SOAP".equals(e.get("origen").asString()));
        assertThat(eventos).anyMatch(e -> "HIT_CACHE".equals(e.get("origen").asString()));
    }

    @Test
    @Tag("R-01")
    void R_01_rucInvalido400SinTraficoSinEventoSinCache() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/ABC123").with(mockJwt("CONSUMER")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist()); // 400 no crea estadoOperacion (DEC-P06)
        E2ESupport.sinFugas(result, baseUrlPadron());
        // INV-01: rechazo antes de tocar caché, padrón o broker.
        assertThat(E2ESupport.peticionesAlStub(wireMock, "ABC123")).isZero();
        assertThat(eventosDelRuc("ABC123")).isEmpty();
        assertThat(directo().hasKey("taxpayer:ruc:ABC123")).isFalse();
    }

    @Test
    void R_14_anonimo401ProblemDetail() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000001"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist())
            .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        E2ESupport.sinFugas(result, baseUrlPadron()); // H-1: P-03 también en el 401
    }

    @Test
    void R_14_rolAdmin403SinJerarquiaDeRoles() throws Exception {
        // ADMIN no hereda CONSUMER (DEC-P02): 403 con ProblemDetail, sin datos del contribuyente.
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000001").with(mockJwt("ADMIN")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron()); // H-1: P-03 también en el 403
    }

    @Test
    @Tag("R-15")
    void R_15_R_16_notFound404ConEstadoOperacionSinCacheYEventoOrigenNull() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000002").with(mockJwt("CONSUMER")))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.estadoOperacion").value("NOT_FOUND"));
        E2ESupport.sinFugas(result, baseUrlPadron());
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000002")).isEqualTo(1);
        assertThat(directo().hasKey("taxpayer:ruc:20000000002")).isFalse(); // INV-02: no se cachea
        List<JsonNode> eventos = eventosDelRuc("20000000002");
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).get("estadoOperacion").asString()).isEqualTo("NOT_FOUND");
        assertThat(eventos.get(0).get("origen").isNull()).isTrue(); // origen = null en estado no OK
    }

    @Test
    @Tag("R-06")
    void R_06_R_16_errorProveedor502ConEstadoOperacionSinCacheYEvento() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000004").with(mockJwt("CONSUMER")))
            .andExpect(status().isBadGateway())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(502))
            .andExpect(jsonPath("$.estadoOperacion").value("ERROR_PROVEEDOR"));
        E2ESupport.sinFugas(result, baseUrlPadron());
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000004")).isEqualTo(1);
        assertThat(directo().hasKey("taxpayer:ruc:20000000004")).isFalse();
        List<JsonNode> eventos = eventosDelRuc("20000000004");
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).get("estadoOperacion").asString()).isEqualTo("ERROR_PROVEEDOR");
        assertThat(eventos.get(0).get("origen").isNull()).isTrue();
    }

    @Test
    @Tag("R-06")
    void R_06_R_16_timeout504ConEstadoOperacionDentroDelPresupuestoSoap() throws Exception {
        long inicio = System.nanoTime();
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000003").with(mockJwt("CONSUMER")))
            .andExpect(status().isGatewayTimeout())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(504))
            .andExpect(jsonPath("$.estadoOperacion").value("TIMEOUT"));
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        // Presupuesto total SOAP_TIMEOUT_MS=3000 (DEC-P05/RNF-02) con márgenes, sin igualdades exactas.
        assertThat(transcurridoMs).isBetween(2000L, 4500L);
        E2ESupport.sinFugas(result, baseUrlPadron());
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000003")).isEqualTo(1); // una sola tentativa
        assertThat(directo().hasKey("taxpayer:ruc:20000000003")).isFalse();
        List<JsonNode> eventos = eventosDelRuc("20000000003");
        assertThat(eventos).hasSize(1);
        assertThat(eventos.get(0).get("estadoOperacion").asString()).isEqualTo("TIMEOUT");
        assertThat(eventos.get(0).get("origen").isNull()).isTrue();
    }

    @Test
    @Tag("R-07")
    void R_07_topicosCreadosAlArrancarElContextoConTresParticiones() throws Exception {
        // Prueba el cableado KafkaAdmin + NewTopic de producción (no solo el harness de T-09).
        try (AdminClient admin = AdminClient.create(
            Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrap()))) {
            Set<String> nombres = admin.listTopics().names().get(30, TimeUnit.SECONDS);
            assertThat(nombres).contains(E2ESupport.TOPIC_EVENTS, E2ESupport.TOPIC_DLT);
            Map<String, TopicDescription> descripcion = admin
                .describeTopics(List.of(E2ESupport.TOPIC_EVENTS))
                .allTopicNames()
                .get(30, TimeUnit.SECONDS);
            assertThat(descripcion.get(E2ESupport.TOPIC_EVENTS).partitions()).hasSize(3); // ADR-004
        }
    }

    @Test
    @Tag("P-04")
    void R_14_P04_openApiDocumentaElEndpointConSusRespuestas() throws Exception {
        String path = "/api/v1/taxpayers/{ruc}";
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['" + path + "']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.summary").isNotEmpty()) // H-3: existencia, no literal
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['200']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['400']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['401']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['403']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['404']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['502']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['504']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].get.responses['503']").exists());
    }

    @Test
    @Tag("R-08")
    void R_08_saveAuditoriaEnContextoP1SinPersistenciaNoLanzaNPE() {
        ProcesarEventoAuditoriaService service = context.getBean(
            ProcesarEventoAuditoriaService.class);
        Map<String, Object> evento = Map.of(
            "eventId", "123e4567-e89b-42d3-a456-556642440016",
            "ruc", "20000000001",
            "consultadoPor", "consumidor-1",
            "consultadoEn", "2026-01-01T00:00:00Z",
            "estadoOperacion", "OK",
            "origen", "HIT_CACHE",
            "latenciaMs", 12,
            "emitidoEn", "2026-01-01T00:00:01Z");

        assertThatCode(() -> service.procesar(evento))
            .as("El puerto P1 no-op debe aceptar save sin JDBC real")
            .doesNotThrowAnyException();
    }

    @Test
    @Tag("R-08")
    void R_08_listenerAuditoriaDesactivadoEnContextoP1SinPersistencia() {
        assertThat(listenerRegistry).isNotNull();
        MessageListenerContainer container = listenerRegistry.getListenerContainer("auditEventListener");
        assertThat(container).isNotNull();
        assertThat(container.isRunning()).isFalse();
    }

    @Test
    void contextoArrancaSinPostgreSQLDataSourceNiFlyway() {
        // P1 no persiste: el perfil de test excluye DataSource/Flyway y el contexto arranca igual.
        assertThat(context.getBeanNamesForType(DataSource.class)).isEmpty();
        assertThat(context.getBeanNamesForType(org.flywaydb.core.Flyway.class)).isEmpty();
    }
}
