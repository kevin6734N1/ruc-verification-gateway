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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.localSecret;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-10 · Clase C · *IT end-to-end con Redis caído (puerto cerrado) y Kafka también inaccesible:
 * sin contenedores, solo WireMock embebido. Demuestra ADR-003 sin fail-open: la caché se
 * consulta ANTES que el padrón (request journal en 0) y el RUC inválido se rechaza con 400
 * ANTES de tocar Redis (INV-01: un 400 y no un 503 lo demuestra).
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
@Tag("R-01")
@Tag("R-02")
@Tag("R-16")
class VerificacionRedisCaidoE2EIT {

    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void crearMockMvc() {
        // Patrón de SecurityIntegrationHarness (C-1): sin @AutoConfigureMockMvc (módulo no presente).
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        // Dependencias "caídas": puertos reservados y sueltos AHORA (creación del contexto),
        // no en class-init — una reserva en discovery queda obsoleta entre clases del fork.
        int redisCerrado = E2ESupport.puertoLibre();
        int kafkaCerrado = E2ESupport.puertoLibre();
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> redisCerrado);
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.kafka.bootstrap-servers", () -> "127.0.0.1:" + kafkaCerrado);
        registry.add("app.soap.base-url", () -> "http://127.0.0.1:" + wireMock.port());
        registry.add("app.security.jwt.local-secret", () -> localSecret());
    }

    @AfterAll
    static void pararWireMock() {
        wireMock.stop();
    }

    /** URL base del padrón simulado (para las comprobaciones de fuga P-03, helper en E2ESupport). */
    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    @Test
    void R_02_R_16_redisCaido503SinEstadoOperacionSinFailOpenHaciaElPadron() throws Exception {
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/20000000001").with(mockJwt("CONSUMER")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist()) // 503 SIN estadoOperacion (DEC-P06)
            .andExpect(jsonPath("$.properties").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron());
        // Sin fail-open hacia SOAP: la caché se consulta ANTES que el padrón (ADR-003).
        assertThat(E2ESupport.peticionesAlStub(wireMock, "20000000001")).isZero();
    }

    @Test
    void R_01_rucInvalido400AntesDeTocarRedis() throws Exception {
        // Un 400 (y no un 503) demuestra que la validación del RUC precede a la caché (INV-01).
        ResultActions result = mockMvc.perform(get("/api/v1/taxpayers/ABC123").with(mockJwt("CONSUMER")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron());
        assertThat(E2ESupport.peticionesAlStub(wireMock, "ABC123")).isZero();
    }
}
