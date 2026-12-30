package dev.kevin.ruc.integration;

import com.github.tomakehurst.wiremock.WireMockServer;
import dev.kevin.ruc.support.E2ESupport;
import dev.kevin.ruc.support.E2ETestApplication;
import dev.kevin.ruc.support.P1WithoutPersistenceTestConfiguration;
import org.springframework.context.annotation.Import;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import tools.jackson.databind.ObjectMapper;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-10 · Clase B · *IT end-to-end con Kafka caído DESDE EL ARRANQUE (bootstrap a puerto
 * cerrado; sin stop/start de contenedores, frágil en este Docker Desktop). Redis y WireMock
 * arriba. Demuestra DEC-P08/DEC-P06: fallo confirmado de publicación → 503 ProblemDetail SIN
 * estadoOperacion, con la caché válida CONSERVADA, y el reintento del mismo RUC sigue 503
 * pero por el camino HIT_CACHE (request journal de WireMock congelado).
 */
@Import(P1WithoutPersistenceTestConfiguration.class)
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
    "spring.flyway.enabled=false",
    "spring.kafka.admin.fail-fast=false",
    "spring.kafka.admin.operation-timeout=5s",
    "app.kafka.listener-auto-startup=false"
})
@ActiveProfiles("local")
@Testcontainers
@Tag("R-07")
@Tag("R-16")
class VerificacionKafkaCaidoE2EIT {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Container
    static final GenericContainer<?> REDIS = E2ESupport.redisContainer();

    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void crearMockMvc() {
        // Patrón de SecurityIntegrationHarness (C-1): sin @AutoConfigureMockMvc (módulo no presente).
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static StringRedisTemplate directo;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        // Broker "caído": puerto reservado y suelto AHORA (creación del contexto), no en
        // class-init — una reserva en discovery queda obsoleta entre clases del mismo fork.
        int kafkaCerrado = E2ESupport.puertoLibre();
        registry.add("spring.data.redis.host", () -> REDIS.getHost());
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> E2ESupport.REDIS_PASSWORD);
        registry.add("spring.kafka.bootstrap-servers", () -> "127.0.0.1:" + kafkaCerrado);
        registry.add("app.soap.base-url", () -> "http://127.0.0.1:" + wireMock.port());
        registry.add("app.security.jwt.local-secret", () -> localSecret());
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

    /** URL base del padrón simulado (para las comprobaciones de fuga P-03, helper en E2ESupport). */
    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    private static ResultActions esperar503SinEstadoOperacion(ResultActions result) throws Exception {
        // H-1: el helper incluye las comprobaciones de fuga P-03 (helper único en E2ESupport),
        // así el 503 del reintento (B2) también queda cubierto.
        return E2ESupport.sinFugas(result.andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist()) // 503 SIN estadoOperacion (DEC-P06)
            .andExpect(jsonPath("$.properties").doesNotExist()), baseUrlPadron());
    }

    @Test
    void R_07_R_16_falloConfirmadoDePublicacion503SinEstadoOperacionConservandoCache() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000001").with(mockJwt("CONSUMER")));
        esperar503SinEstadoOperacion(result); // incluye sinFugas (H-1)

        // El padrón se consultó una vez y el resultado OK QUEDÓ en caché pese al 503 (DEC-P08).
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000001")).isEqualTo(1);
        String clave = "taxpayer:ruc:20000000001";
        assertThat(directo().hasKey(clave)).isTrue();
        JsonNode cacheado = MAPPER.readTree(directo().opsForValue().get(clave));
        assertThat(cacheado.size()).isEqualTo(7);
        assertThat(cacheado.get("razonSocial").asString()).isEqualTo("EMPRESA PRUEBA NORMAL SAC");
    }

    @Test
    void R_02_R_07_reintentoConKafkaCaidoSigue503PeroPorHitCacheSinNuevoSoap() throws Exception {
        // Primera llamada: miss → SOAP → put en caché → publish falla → 503.
        esperar503SinEstadoOperacion(
            mockMvc.perform(get("/api/v1/taxpayers/20000000007").with(mockJwt("CONSUMER"))));
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000007")).isEqualTo(1);
        assertThat(directo().hasKey("taxpayer:ruc:20000000007")).isTrue();

        // Segunda llamada del mismo RUC: la caché sobrevivió y el camino es HIT_CACHE;
        // publish vuelve a fallar → 503 otra vez, PERO sin nuevo tráfico al padrón.
        esperar503SinEstadoOperacion(
            mockMvc.perform(get("/api/v1/taxpayers/20000000007").with(mockJwt("CONSUMER"))));
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000007")).isEqualTo(1); // journal congelado
        assertThat(directo().hasKey("taxpayer:ruc:20000000007")).isTrue();
    }
}
