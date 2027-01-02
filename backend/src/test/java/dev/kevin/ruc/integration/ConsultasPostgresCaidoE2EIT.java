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
 * T-16/T-17 · *IT de aceptación de CU-03/CU-04 con PostgreSQL CAÍDO (puerto cerrado):
 * el contexto arranca (Flyway deshabilitado e Hikari sin fail-fast de inicialización) y
 * las consultas responden {@code 503 ProblemDetail} genérico, sin SQL ni datos de conexión
 * (P-03). Kafka y Redis también inaccesibles; solo WireMock embebido.
 */
@SpringBootTest(classes = E2ETestApplication.class, properties = {
    "spring.flyway.enabled=false",
    "spring.datasource.hikari.initialization-fail-timeout=0",
    "spring.kafka.admin.fail-fast=false",
    "spring.kafka.admin.operation-timeout=5s",
    "app.kafka.listener-auto-startup=false"
})
@ActiveProfiles("local")
@Tag("R-12")
@Tag("R-13")
class ConsultasPostgresCaidoE2EIT {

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
        int postgresCerrado = E2ESupport.puertoLibre();
        int redisCerrado = E2ESupport.puertoLibre();
        int kafkaCerrado = E2ESupport.puertoLibre();
        registry.add("spring.datasource.url",
            () -> "jdbc:postgresql://127.0.0.1:" + postgresCerrado + "/ruc_gateway");
        registry.add("spring.datasource.username", () -> "test");
        registry.add("spring.datasource.password", () -> "test");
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

    private static void afirmar503Generico(ResultActions result) throws Exception {
        result.andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist());
        E2ESupport.sinFugas(result, baseUrlPadron());
        // P-03: el detail es genérico; no filtra SQL, driver ni datos de conexión.
        assertThat(result.andReturn().getResponse().getContentAsString())
            .doesNotContain("jdbc:").doesNotContain("PSQLException")
            .doesNotContain("Connection").doesNotContain("postgres");
    }

    @Test
    @Tag("R-12")
    void R_12_auditsConPostgresCaido503ProblemDetailGenerico() throws Exception {
        afirmar503Generico(mockMvc.perform(get("/api/v1/audits").with(mockJwt("ADMIN"))));
    }

    @Test
    @Tag("R-13")
    void R_13_statsConPostgresCaido503ProblemDetailGenerico() throws Exception {
        afirmar503Generico(mockMvc.perform(get("/api/v1/stats").with(mockJwt("ADMIN"))));
    }
}
