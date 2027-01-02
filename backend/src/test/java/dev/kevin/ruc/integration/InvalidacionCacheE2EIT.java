package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import dev.kevin.ruc.support.P1WithoutPersistenceTestConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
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
import tools.jackson.databind.JsonNode;

import java.util.List;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-15 · *IT de aceptación de CU-02 (P3) con el stack P1 completo: {@code @SpringBootTest}
 * real, Testcontainers Redis + Kafka, WireMock embebido con {@code infra/wiremock/} y
 * {@code mockJwt()}. Sin PostgreSQL (P1 no persiste): igual que {@link VerificacionE2EIT}.
 *
 * <p>Cubre los 5 escenarios de la fila T-15 de tasks.md: invalidación de RUC vigente (solo
 * esa entrada, la siguiente CU-01 va al padrón y publica su evento), idempotencia 204 ante
 * RUC ausente, 400 por RUC inválido sin tocar Redis, 401/403 ANTES de validar el formato
 * (INV-07) y el contrato OpenAPI del endpoint (P-04). La caída de Redis (503, sin fingir
 * 204) vive en {@link InvalidacionRedisCaidoE2EIT}.</p>
 *
 * <p>Los contadores de WireMock y del tópico se miden como DELTAS respecto a una línea base
 * tomada dentro de cada test: el orden de ejecución de métodos no es contrato.</p>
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
@Tag("R-11")
class InvalidacionCacheE2EIT {

    private static final String RUC_A = "20000000001";
    private static final String RUC_B = "20000000007";
    private static final String RUC_C = "20000000008";

    @Container
    static final GenericContainer<?> REDIS = E2ESupport.redisContainer();

    @Container
    static final E2ESupport.KafkaKraftContainer KAFKA = new E2ESupport.KafkaKraftContainer();

    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    private static StringRedisTemplate directo;

    private static String bootstrap() {
        return "127.0.0.1:" + KAFKA.getHostPort();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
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

    private static StringRedisTemplate directo() {
        if (directo == null) {
            directo = E2ESupport.clienteRedisDirecto(REDIS);
        }
        return directo;
    }

    private static String clave(String ruc) {
        return "taxpayer:ruc:" + ruc;
    }

    private static long peticionesStub(String ruc) {
        return E2ESupport.peticionesAlStub(wireMock, ruc);
    }

    private static long eventosDelRuc(String ruc) throws Exception {
        List<JsonNode> eventos = E2ESupport.leerEventosDelTopico(bootstrap(), E2ESupport.TOPIC_EVENTS);
        return eventos.stream()
            .filter(e -> e.has("ruc") && ruc.equals(e.get("ruc").asString()))
            .count();
    }

    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    @Test
    @Tag("R-11")
    @Tag("R-02")
    void R_11_adminInvalidaRucVigente204SoloEsaEntradaYSiguienteCu01VaAlPadronConEvento() throws Exception {
        // Preparar: A y B cacheadas vía CU-01 (miss → padrón → FETCHED_SOAP).
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_A).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"));
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_B).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"));
        assertThat(directo().hasKey(clave(RUC_A))).isTrue();
        assertThat(directo().hasKey(clave(RUC_B))).isTrue();
        long stubAAntes = peticionesStub(RUC_A);
        long stubBAntes = peticionesStub(RUC_B);
        long eventosAAntes = eventosDelRuc(RUC_A);

        // CU-02: ADMIN invalida solo A → 204 sin cuerpo.
        mockMvc.perform(delete("/api/v1/taxpayers/" + RUC_A + "/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));

        // Solo la entrada de A deja de estar disponible; la de B sigue vigente (R-11).
        assertThat(directo().hasKey(clave(RUC_A))).isFalse();
        assertThat(directo().hasKey(clave(RUC_B))).isTrue();

        // La siguiente CU-01 de A consulta al padrón (FETCHED_SOAP) y publica su evento.
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_A).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("FETCHED_SOAP"));
        assertThat(peticionesStub(RUC_A) - stubAAntes).isEqualTo(1);
        assertThat(eventosDelRuc(RUC_A) - eventosAAntes).isEqualTo(1);

        // B sigue respondiendo HIT_CACHE sin invocar al padrón (R-02).
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_B).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.origen").value("HIT_CACHE"));
        assertThat(peticionesStub(RUC_B) - stubBAntes).isZero();
    }

    @Test
    @Tag("R-11")
    void R_11_adminInvalidaRucAusente204Idempotente() throws Exception {
        // Estado conocido: C cacheada, luego invalidada (la clave queda ausente).
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_C).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/taxpayers/" + RUC_C + "/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isNoContent());
        assertThat(directo().hasKey(clave(RUC_C))).isFalse();

        // RUC cuya entrada ya está ausente → 204 idempotente (DEC-P03), repetido.
        mockMvc.perform(delete("/api/v1/taxpayers/" + RUC_C + "/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));
        mockMvc.perform(delete("/api/v1/taxpayers/" + RUC_C + "/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isNoContent());
        assertThat(directo().hasKey(clave(RUC_C))).isFalse();
    }

    @Test
    @Tag("R-01")
    void R_01_adminConRucInvalido400SinEliminarEntradas() throws Exception {
        // Preparar una entrada vigente ajena al RUC inválido.
        mockMvc.perform(get("/api/v1/taxpayers/" + RUC_A).with(mockJwt("CONSUMER")))
            .andExpect(status().isOk());
        assertThat(directo().hasKey(clave(RUC_A))).isTrue();

        ResultActions result = mockMvc.perform(delete("/api/v1/taxpayers/ABC123/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron());

        // El rechazo no eliminó entradas: la clave ajena sigue vigente.
        assertThat(directo().hasKey(clave(RUC_A))).isTrue();
    }

    @Test
    @Tag("R-14")
    @Tag("INV-07")
    void R_14_autorizacionAntesDeValidarFormato401AnonimoY403ConsumerConRucInvalido() throws Exception {
        // Sin identidad → 401 (antes de cualquier validación).
        mockMvc.perform(delete("/api/v1/taxpayers/" + RUC_A + "/cache"))
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(401));

        // Rol insuficiente con RUC INVÁLIDO → 403 y no 400: la autorización precede al formato (INV-07).
        mockMvc.perform(delete("/api/v1/taxpayers/ABC123/cache").with(mockJwt("CONSUMER")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(403));

        // Contraste: con el rol ADMIN correcto, el mismo RUC inválido sí se valida → 400.
        mockMvc.perform(delete("/api/v1/taxpayers/ABC123/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @Tag("P-04")
    void P_04_openApiDocumentaDeleteCacheConSusRespuestas() throws Exception {
        String path = "/api/v1/taxpayers/{ruc}/cache";
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paths['" + path + "']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete.responses['204']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete.responses['400']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete.responses['401']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete.responses['403']").exists())
            .andExpect(jsonPath("$.paths['" + path + "'].delete.responses['503']").exists());
    }
}
