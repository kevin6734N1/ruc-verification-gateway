package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.support.SecurityIntegrationHarness;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.ContextConfiguration;

import java.util.stream.Stream;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.expectProblemDetailWithoutToken;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.signToken;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.signTokenWithoutExp;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
    classes = {
        SecurityIntegrationHarness.TestApplication.class,
        SecurityIntegrationHarness.TestEndpoints.class,
        SecurityIntegrationHarness.TestDecoderConfiguration.class
    },
    properties = "spring.profiles.active=local")
@ContextConfiguration(initializers = SecurityIntegrationHarness.LocalSecretInitializer.class)
@Tag("R-14")
@Tag("INV-07")
class LocalHs256SecurityTest extends SecurityIntegrationHarness {

    @Autowired
    private JwtDecoder jwtDecoder;

    static Stream<Arguments> invalidSubjects() {
        return Stream.of(
            Arguments.of((Object) null, false, "sub ausente"),
            Arguments.of("", true, "sub vacío"),
            Arguments.of("x".repeat(129), true, "sub de 129 caracteres"));
    }

    static Stream<Arguments> adminEndpoints() {
        return Stream.of(
            Arguments.of(HttpMethod.DELETE, "/api/v1/taxpayers/12345678901/cache"),
            Arguments.of(HttpMethod.GET, "/api/v1/audits"),
            Arguments.of(HttpMethod.GET, "/api/v1/stats"));
    }

    @ParameterizedTest(name = "R-14/INV-07 JWT HS256 real con {2} -> 401 ProblemDetail")
    @MethodSource("invalidSubjects")
    void invalidSubjectReceives401ThroughRealDecoder(String subject, boolean includeSubject, String scenario)
        throws Exception {
        String token = signToken(subject, includeSubject, "CONSUMER");

        expectProblemDetailWithoutToken(mockMvc.perform(get("/api/v1/taxpayers/12345678901")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), 401, token);
    }

    @Test
    void R_14_INV_07_invalidSubjectIsRejectedByRealDecoderValidator() throws Exception {
        String token = signToken("", true, "CONSUMER");

        assertThrows(JwtException.class, () -> jwtDecoder.decode(token));
    }

    @ParameterizedTest(name = "R-14/INV-07 CONSUMER real no puede acceder a {1}")
    @MethodSource("adminEndpoints")
    void consumerTokenCannotAccessAdminEndpoints(HttpMethod method, String path) throws Exception {
        String token = signToken("consumer-123", true, "CONSUMER");

        expectProblemDetailWithoutToken(mockMvc.perform(request(method, path)
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), 403, token);
    }

    @Test
    void R_14_INV_07_tokenWithoutExpIsRejectedWith401ProblemDetail() throws Exception {
        String token = signTokenWithoutExp("consumer-123", "CONSUMER");

        expectProblemDetailWithoutToken(mockMvc.perform(get("/api/v1/taxpayers/12345678901")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), 401, token);
    }

    @Test
    void R_14_INV_07_tokenWithoutRolesClaimIsDenied() throws Exception {
        String token = signToken("consumer-123", true, "roles", false);

        expectProblemDetailWithoutToken(mockMvc.perform(get("/api/v1/audits")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), 403, token);
    }

    @Test
    void R_14_INV_07_validHs256ConsumerTokenWith128CharSubjectReachesEndpoint() throws Exception {
        String token = signToken("x".repeat(128), true, "CONSUMER");

        mockMvc.perform(get("/api/v1/taxpayers/12345678901")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ruc").value("12345678901"))
            .andExpect(result -> assertNull(result.getRequest().getSession(false),
                "STATELESS no debe crear una sesión HTTP"));
    }

    @Test
    void R_14_INV_07_swaggerIsAvailableInLocalProfile() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openapi").isNotEmpty());
    }

    @Test
    void R_14_INV_07_validHs256AdminDeleteNeedsNoCsrfToken() throws Exception {
        String token = signToken("admin-123", true, "ADMIN");

        mockMvc.perform(delete("/api/v1/taxpayers/12345678901/cache")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isNoContent());
    }
}
