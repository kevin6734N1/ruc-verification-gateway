package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.sql.Types;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-16/T-17/T-18 · *IT de aceptación de CU-03/CU-04 con el stack COMPLETO: {@code @SpringBootTest}
 * real con Testcontainers PostgreSQL + Redis + Kafka, WireMock embebido y {@code mockJwt()}.
 * Flyway aplica V1 al arrancar; el listener CU-05 está activo (auto-startup=true) para el
 * recorrido integrado de T-18.
 *
 * <p>La tabla {@code registro_auditoria} es inmutable por trigger (RN-12): los tests NO
 * borran filas; cada test usa RUCs/eventIds propios y afirman DELTAS respecto a una línea
 * base leída dentro del propio test (el orden de métodos no es contrato).</p>
 */
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "app.kafka.listener-auto-startup=true"
})
@ActiveProfiles("local")
@Testcontainers
@Tag("R-12")
class ConsultasE2EIT {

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

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcClient jdbcClient;

    MockMvc mockMvc;

    private static StringRedisTemplate directo;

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

    @BeforeEach
    void crearMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @AfterAll
    static void pararWireMock() {
        wireMock.stop();
    }

    /** INSERT directo del test (no vía CU-05): fixture controlado para las consultas. */
    private void insertarRegistro(String eventId, String ruc, String estado, String origen,
                                  long latenciaMs, String persistidoEn) {
        jdbcClient.sql("""
            INSERT INTO registro_auditoria (
              event_id, ruc, consultado_por, consultado_en,
              estado_operacion, origen, latencia_ms, persistido_en
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """)
            .param(1, UUID.fromString(eventId))
            .param(2, ruc)
            .param(3, "test-admin")
            .param(4, OffsetDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC),
                Types.TIMESTAMP_WITH_TIMEZONE)
            .param(5, estado)
            .param(6, origen, Types.VARCHAR)
            .param(7, latenciaMs)
            .param(8, OffsetDateTime.parse(persistidoEn), Types.TIMESTAMP_WITH_TIMEZONE)
            .update();
    }

    private static Map<String, Object> cuerpoJson(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return MAPPER.readValue(body, new TypeReference<Map<String, Object>>() {
        });
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> itemsDe(Map<String, Object> cuerpo) {
        return (List<Map<String, Object>>) cuerpo.get("items");
    }

    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    // ---------- T-16 · CU-03 ----------

    @Test
    @Tag("R-12")
    void R_12_audits200EnvelopePaginadoOchoCamposYOrdenDeterminista() throws Exception {
        // Línea base del total (la tabla es aditiva entre tests).
        Map<String, Object> antes = cuerpoJson(mockMvc.perform(get("/api/v1/audits").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        long totalAntes = ((Number) antes.get("totalElements")).longValue();

        // Fixture propio: 3 filas con persistido_en en 2099 (siempre las más recientes, sin
        // importar el orden de métodos: otras pruebas insertan filas con NOW()); dos empatan
        // y desempatan por event_id DESC.
        insertarRegistro("10000000-0000-0000-0000-000000000001", "20000000101", "OK", "HIT_CACHE", 10,
            "2099-01-01T10:00:00Z");
        insertarRegistro("10000000-0000-0000-0000-000000000002", "20000000102", "NOT_FOUND", null, 20,
            "2099-01-01T12:00:00Z");
        insertarRegistro("10000000-0000-0000-0000-000000000003", "20000000103", "TIMEOUT", null, 30,
            "2099-01-01T12:00:00Z");

        ResultActions result = mockMvc.perform(get("/api/v1/audits?page=0&size=2").with(mockJwt("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        Map<String, Object> cuerpo = cuerpoJson(result);

        // Envoltorio DEC-P05 exacto: 5 claves.
        assertThat(cuerpo).containsOnlyKeys("items", "page", "size", "totalElements", "totalPages");
        assertThat(cuerpo).containsEntry("page", 0).containsEntry("size", 2);
        assertThat(((Number) cuerpo.get("totalElements")).longValue()).isEqualTo(totalAntes + 3);
        long total = ((Number) cuerpo.get("totalElements")).longValue();
        assertThat(((Number) cuerpo.get("totalPages")).intValue())
            .isEqualTo((int) Math.ceil(total / 2.0));

        // Orden determinista ADR-005: persistido_en DESC, event_id DESC (empate 12:00 → 003 antes que 002).
        List<Map<String, Object>> items = itemsDe(cuerpo);
        assertThat(items).hasSize(2);
        assertThat(items.get(0)).containsEntry("eventId", "10000000-0000-0000-0000-000000000003");
        assertThat(items.get(1)).containsEntry("eventId", "10000000-0000-0000-0000-000000000002");

        // Los 8 campos por ítem (sin XML crudo), con origen null en estados no OK.
        Map<String, Object> item = items.get(1);
        assertThat(item).containsOnlyKeys("eventId", "ruc", "consultadoPor", "consultadoEn",
            "estadoOperacion", "origen", "latenciaMs", "persistidoEn");
        assertThat(item).containsEntry("ruc", "20000000102")
            .containsEntry("consultadoPor", "test-admin")
            .containsEntry("estadoOperacion", "NOT_FOUND")
            .containsEntry("origen", null)
            .containsEntry("latenciaMs", 20);
        assertThat((String) item.get("consultadoEn")).endsWith("Z");
        assertThat((String) item.get("persistidoEn")).startsWith("2099-01-01T12:00:00");
    }

    @Test
    @Tag("R-12")
    void R_12_auditsDefaultsPage0Size20() throws Exception {
        Map<String, Object> cuerpo = cuerpoJson(mockMvc.perform(get("/api/v1/audits").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        assertThat(cuerpo).containsEntry("page", 0).containsEntry("size", 20);
    }

    @Test
    @Tag("R-12")
    void R_12_parametrosInvalidos400SinExponerDetalles() throws Exception {
        // page < 0, size < 1, size > 100 (DEC-P05) y tipo inválido → 400 ProblemDetail genérico.
        String[][] casos = {
            {"page=-1&size=20"},
            {"page=0&size=0"},
            {"page=0&size=101"},
            {"page=abc&size=20"}
        };
        for (String[] caso : casos) {
            ResultActions result = mockMvc.perform(get("/api/v1/audits?" + caso[0]).with(mockJwt("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
            // P-03: ni SQL ni valores de conexión ni eco del parámetro en el detail.
            E2ESupport.sinFugas(result, baseUrlPadron());
            assertThat(result.andReturn().getResponse().getContentAsString())
                .doesNotContain("jdbc:").doesNotContain("PSQLException").doesNotContain(caso[0]);
        }
    }

    @Test
    @Tag("R-14")
    void R_14_audits401AnonimoY403Consumer() throws Exception {
        mockMvc.perform(get("/api/v1/audits"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/v1/audits").with(mockJwt("CONSUMER")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403));
    }

    // ---------- T-17 · CU-04 ----------

    @Test
    @Tag("R-13")
    void R_13_stats200FormaContratoDecP04ConCuatroClavesDeDistribucion() throws Exception {
        Map<String, Object> cuerpo = cuerpoJson(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)));

        // Contrato DEC-P04/plan §5: 4 campos de primer nivel.
        assertThat(cuerpo).containsOnlyKeys("volumenTotal", "distribucionPorEstado",
            "tasaCacheHit", "latenciaPromedioMs");
        assertThat(cuerpo.get("volumenTotal")).isInstanceOf(Number.class);
        assertThat(cuerpo.get("tasaCacheHit")).isInstanceOf(Number.class);
        assertThat(cuerpo.get("latenciaPromedioMs")).isInstanceOf(Number.class);

        // distribucionPorEstado: siempre las 4 claves, incluso en histórico vacío (plan §5).
        @SuppressWarnings("unchecked")
        Map<String, Object> distribucion = (Map<String, Object>) cuerpo.get("distribucionPorEstado");
        assertThat(distribucion).containsOnlyKeys("OK", "NOT_FOUND", "ERROR_PROVEEDOR", "TIMEOUT");
        assertThat(distribucion.values()).allMatch(v -> v instanceof Number);
    }

    @Test
    @Tag("R-13")
    void R_13_statsDeltasCoherentesConDecP04TrasInsertarFilasSinOrigen() throws Exception {
        Map<String, Object> antes = cuerpoJson(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        long v0 = ((Number) antes.get("volumenTotal")).longValue();
        double tasa0 = ((Number) antes.get("tasaCacheHit")).doubleValue();
        double lat0 = ((Number) antes.get("latenciaPromedioMs")).doubleValue();
        @SuppressWarnings("unchecked")
        Map<String, Object> dist0 = (Map<String, Object>) antes.get("distribucionPorEstado");

        // Filas con origen = null (estados no OK): NO entran en el denominador de tasaCacheHit.
        insertarRegistro("20000000-0000-0000-0000-000000000001", "20000000201", "NOT_FOUND", null, 100,
            "2027-01-01T13:00:00Z");
        insertarRegistro("20000000-0000-0000-0000-000000000002", "20000000202", "TIMEOUT", null, 200,
            "2027-01-01T14:00:00Z");

        Map<String, Object> despues = cuerpoJson(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        long v1 = ((Number) despues.get("volumenTotal")).longValue();
        double tasa1 = ((Number) despues.get("tasaCacheHit")).doubleValue();
        double lat1 = ((Number) despues.get("latenciaPromedioMs")).doubleValue();
        @SuppressWarnings("unchecked")
        Map<String, Object> dist1 = (Map<String, Object>) despues.get("distribucionPorEstado");

        // volumenTotal = COUNT(*) sobre todo el histórico (DEC-P04).
        assertThat(v1).isEqualTo(v0 + 2);
        // distribucionPorEstado: solo crecen las claves de los estados insertados.
        assertThat(((Number) dist1.get("NOT_FOUND")).longValue())
            .isEqualTo(((Number) dist0.get("NOT_FOUND")).longValue() + 1);
        assertThat(((Number) dist1.get("TIMEOUT")).longValue())
            .isEqualTo(((Number) dist0.get("TIMEOUT")).longValue() + 1);
        assertThat(((Number) dist1.get("OK")).longValue())
            .isEqualTo(((Number) dist0.get("OK")).longValue());
        assertThat(((Number) dist1.get("ERROR_PROVEEDOR")).longValue())
            .isEqualTo(((Number) dist0.get("ERROR_PROVEEDOR")).longValue());
        // tasaCacheHit = HIT_CACHE/(HIT_CACHE+FETCHED_SOAP): denominador intacto → tasa idéntica.
        assertThat(tasa1).isEqualTo(tasa0);
        // latenciaPromedioMs = AVG(latencia_ms) de TODOS los registros persistidos (DEC-P04).
        double esperado = (lat0 * v0 + 100 + 200) / (v0 + 2);
        assertThat(lat1).isCloseTo(esperado, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    @Tag("R-14")
    void R_14_stats401AnonimoY403Consumer() throws Exception {
        mockMvc.perform(get("/api/v1/stats"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/v1/stats").with(mockJwt("CONSUMER")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403));
    }

    // ---------- T-18 · contrato OpenAPI y recorrido integrado P1–P4 ----------

    @Test
    @Tag("P-04")
    void P_04_openApiPublicaExactamenteLos4EndpointsConSusCodigosYEsquemas() throws Exception {
        String docs = mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        Map<String, Object> root = MAPPER.readValue(docs, new TypeReference<Map<String, Object>>() {
        });

        // Exactamente los 4 endpoints de la API (ni más ni menos bajo /api/v1).
        @SuppressWarnings("unchecked")
        Map<String, Object> paths = (Map<String, Object>) root.get("paths");
        List<String> apiPaths = paths.keySet().stream()
            .filter(p -> p.startsWith("/api/v1"))
            .sorted()
            .toList();
        assertThat(apiPaths).containsExactly(
            "/api/v1/audits",
            "/api/v1/stats",
            "/api/v1/taxpayers/{ruc}",
            "/api/v1/taxpayers/{ruc}/cache");

        // Códigos por endpoint (P-04, plan §5).
        afirmarCodigos(paths, "/api/v1/taxpayers/{ruc}", "get",
            "200", "400", "401", "403", "404", "502", "504", "503");
        afirmarCodigos(paths, "/api/v1/taxpayers/{ruc}/cache", "delete",
            "204", "400", "401", "403", "503");
        afirmarCodigos(paths, "/api/v1/audits", "get", "200", "400", "401", "403", "503");
        afirmarCodigos(paths, "/api/v1/stats", "get", "200", "401", "403", "503");

        // Esquemas por concepto (plan §5): contribuyente normalizado DEC-P01, ProblemDetail,
        // envoltorio de paginación y métricas con distribucionPorEstado.
        @SuppressWarnings("unchecked")
        Map<String, Object> components = (Map<String, Object>) root.get("components");
        @SuppressWarnings("unchecked")
        Map<String, Object> schemas = (Map<String, Object>) components.get("schemas");
        assertThat(schemas).containsKey("ProblemDetail");
        assertThat(existeEsquemaConPropiedades(schemas,
            "ruc", "razonSocial", "estadoContribuyente", "condicionDomicilio",
            "tipoContribuyente", "ubigeo", "direccionFiscal"))
            .as("esquema del contribuyente normalizado (DEC-P01)").isTrue();
        assertThat(existeEsquemaConPropiedades(schemas,
            "items", "page", "size", "totalElements", "totalPages"))
            .as("esquema del envoltorio de paginación (DEC-P05)").isTrue();
        assertThat(existeEsquemaConPropiedades(schemas,
            "volumenTotal", "distribucionPorEstado", "tasaCacheHit", "latenciaPromedioMs"))
            .as("esquema de métricas (DEC-P04)").isTrue();
        // La garantía de las 4 claves de distribucionPorEstado se afirma en tiempo de
        // ejecución en R_13_stats200FormaContratoDecP04ConCuatroClavesDeDistribucion (un Map
        // se publica en OpenAPI como object+additionalProperties, sin claves enumeradas).
    }

    @SuppressWarnings("unchecked")
    private static void afirmarCodigos(Map<String, Object> paths, String path, String metodo,
                                       String... codigos) {
        Map<String, Object> operacion = (Map<String, Object>) ((Map<String, Object>) paths.get(path)).get(metodo);
        assertThat(operacion).as("operación %s %s", metodo, path).isNotNull();
        Map<String, Object> responses = (Map<String, Object>) operacion.get("responses");
        assertThat(responses.keySet()).as("códigos de %s %s", metodo, path)
            .containsExactlyInAnyOrder(codigos);
    }

    @SuppressWarnings("unchecked")
    private static boolean existeEsquemaConPropiedades(Map<String, Object> schemas, String... campos) {
        return schemas.values().stream()
            .filter(Map.class::isInstance)
            .map(esquema -> (Map<String, Object>) esquema)
            .map(esquema -> (Map<String, Object>) esquema.get("properties"))
            .filter(props -> props != null)
            .anyMatch(props -> props.keySet().containsAll(List.of(campos)));
    }

    @Test
    @Tag("R-07")
    @Tag("R-08")
    @Tag("R-11")
    @Tag("R-12")
    @Tag("R-13")
    void recorridoIntegradoP1P4_cu01Cu05Cu03Cu04Cu02Cu01Fresco() throws Exception {
        String ruc = "20000000008"; // stub normal (3); solo este test lo usa en la clase.
        String clave = "taxpayer:ruc:" + ruc;

        // Línea base de métricas y del stub antes de empezar el recorrido.
        Map<String, Object> statsAntes = cuerpoJson(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        long volumenAntes = ((Number) statsAntes.get("volumenTotal")).longValue();
        @SuppressWarnings("unchecked")
        Map<String, Object> distAntes = (Map<String, Object>) statsAntes.get("distribucionPorEstado");
        long okAntes = ((Number) distAntes.get("OK")).longValue();
        long stubAntes = E2ESupport.peticionesAlStub(wireMock, ruc);

        // 1) CU-01: miss → padrón → FETCHED_SOAP (publica su evento antes de responder).
        mockMvc.perform(get("/api/v1/taxpayers/" + ruc).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"))
            .andExpect(jsonPath("$.estadoOperacion").value("OK"));
        assertThat(directo().hasKey(clave)).isTrue();

        // 2) CU-05 asíncrono: la fila aparece en PostgreSQL sin que CU-01 la esperara (RNF-04).
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200))
            .until(() -> contarFilasDelRuc(ruc) == 1);
        String eventId1 = jdbcClient.sql("SELECT event_id FROM registro_auditoria WHERE ruc = ?")
            .param(1, ruc).query(String.class).single();

        // 3) CU-03: el historial paginado expone el evento con sus 8 campos.
        Map<String, Object> audits = cuerpoJson(mockMvc.perform(
                get("/api/v1/audits?size=100").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        List<Map<String, Object>> items = itemsDe(audits);
        Map<String, Object> item = items.stream()
            .filter(i -> eventId1.equals(i.get("eventId")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("evento " + eventId1 + " ausente en CU-03"));
        assertThat(item).containsEntry("ruc", ruc)
            .containsEntry("estadoOperacion", "OK")
            .containsEntry("origen", "FETCHED_SOAP")
            .containsKey("latenciaMs").containsKey("persistidoEn").containsKey("consultadoEn");

        // 4) CU-04: las métricas reflejan el evento persistido (deltas sobre la línea base).
        Map<String, Object> statsDespues = cuerpoJson(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN")))
            .andExpect(status().isOk()));
        assertThat(((Number) statsDespues.get("volumenTotal")).longValue()).isEqualTo(volumenAntes + 1);
        @SuppressWarnings("unchecked")
        Map<String, Object> distDespues = (Map<String, Object>) statsDespues.get("distribucionPorEstado");
        assertThat(((Number) distDespues.get("OK")).longValue()).isEqualTo(okAntes + 1);

        // 5) CU-02: ADMIN invalida la entrada → 204 y la clave desaparece de Redis.
        mockMvc.perform(delete("/api/v1/taxpayers/" + ruc + "/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isNoContent());
        assertThat(directo().hasKey(clave)).isFalse();

        // 6) CU-01 fresco: vuelve al padrón (FETCHED_SOAP) y persiste un evento NUEVO.
        mockMvc.perform(get("/api/v1/taxpayers/" + ruc).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"));
        assertThat(E2ESupport.peticionesAlStub(wireMock, ruc) - stubAntes).isEqualTo(2);
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200))
            .until(() -> contarFilasDelRuc(ruc) == 2);
        List<String> eventIds = jdbcClient.sql("SELECT event_id FROM registro_auditoria WHERE ruc = ? ORDER BY persistido_en")
            .param(1, ruc).query(String.class).list();
        assertThat(eventIds).hasSize(2);
        assertThat(eventIds.get(0)).isNotEqualTo(eventIds.get(1)); // eventId único por verificación (R-07)
    }

    private long contarFilasDelRuc(String ruc) {
        return jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria WHERE ruc = ?")
            .param(1, ruc).query(Long.class).single();
    }

    private static StringRedisTemplate directo() {
        if (directo == null) {
            directo = E2ESupport.clienteRedisDirecto(REDIS);
        }
        return directo;
    }
}
