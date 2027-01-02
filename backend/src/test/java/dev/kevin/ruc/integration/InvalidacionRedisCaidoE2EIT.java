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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T-15 · *IT de aceptación de CU-02 con Redis CAÍDO (puerto cerrado) y Kafka inaccesible:
 * sin contenedores, solo WireMock embebido. Demuestra ADR-003 en la invalidación: Redis caído
 * responde {@code 503 ProblemDetail} y NO finge {@code 204}; el RUC inválido se rechaza con
 * {@code 400} ANTES de tocar Redis (un 400 y no un 503 lo demuestra) y la autorización
 * precede a todo (401/403).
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
@Tag("R-11")
@Tag("R-14")
class InvalidacionRedisCaidoE2EIT {

    static final WireMockServer wireMock = E2ESupport.arrancarWireMock();

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void crearMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registry) {
        // Dependencias "caídas": puertos reservados y sueltos AHORA (creación del contexto).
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

    private static String baseUrlPadron() {
        return "http://127.0.0.1:" + wireMock.port();
    }

    @Test
    @Tag("R-11")
    void R_11_redisCaido503ProblemDetailSinFingir204() throws Exception {
        ResultActions result = mockMvc.perform(delete("/api/v1/taxpayers/20000000001/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron());
    }

    @Test
    @Tag("R-01")
    void R_01_rucInvalido400AntesDeTocarRedisCaido() throws Exception {
        // Un 400 (y no un 503) demuestra que la validación del RUC precede a Redis (INV-01 en CU-02).
        mockMvc.perform(delete("/api/v1/taxpayers/ABC123/cache").with(mockJwt("ADMIN")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
    }

    @Test
    @Tag("R-14")
    @Tag("INV-07")
    void R_14_autorizacionPrecedeATodoConRedisCaido() throws Exception {
        mockMvc.perform(delete("/api/v1/taxpayers/20000000001/cache"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(delete("/api/v1/taxpayers/ABC123/cache").with(mockJwt("CONSUMER")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.status").value(403));
    }
}
