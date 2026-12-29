package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.support.SecurityIntegrationHarness;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;

import java.util.stream.Stream;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.expectProblemDetail;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.mockJwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest(classes = {
    SecurityIntegrationHarness.TestApplication.class,
    SecurityIntegrationHarness.TestEndpoints.class,
    SecurityIntegrationHarness.TestDecoderConfiguration.class
})
@Tag("R-14")
@Tag("INV-07")
class SecurityAuthorizationTest extends SecurityIntegrationHarness {

    record Endpoint(HttpMethod method, String path, String requiredRole, String wrongRole, int successStatus) {
    }

    static Stream<Endpoint> protectedEndpoints() {
        return Stream.of(
            new Endpoint(HttpMethod.GET, "/api/v1/taxpayers/12345678901", "CONSUMER", "ADMIN", 200),
            new Endpoint(HttpMethod.DELETE, "/api/v1/taxpayers/12345678901/cache", "ADMIN", "CONSUMER", 204),
            new Endpoint(HttpMethod.GET, "/api/v1/audits", "ADMIN", "CONSUMER", 200),
            new Endpoint(HttpMethod.GET, "/api/v1/stats", "ADMIN", "CONSUMER", 200));
    }

    @ParameterizedTest(name = "R-14/INV-07 anónimo {0} -> 401 ProblemDetail")
    @MethodSource("protectedEndpoints")
    void anonymousRequestReceives401ProblemDetail(Endpoint endpoint) throws Exception {
        expectProblemDetail(mockMvc.perform(request(endpoint.method(), endpoint.path())), 401);
    }

    @ParameterizedTest(name = "R-14/INV-07 rol insuficiente {0} -> 403 ProblemDetail")
    @MethodSource("protectedEndpoints")
    void insufficientRoleReceives403ProblemDetail(Endpoint endpoint) throws Exception {
        expectProblemDetail(mockMvc.perform(request(endpoint.method(), endpoint.path())
            .with(mockJwt(endpoint.wrongRole()))), 403);
    }

    @ParameterizedTest(name = "R-14/INV-07 rol asignado {0} -> acceso permitido")
    @MethodSource("protectedEndpoints")
    void assignedRoleReachesEndpoint(Endpoint endpoint) throws Exception {
        mockMvc.perform(request(endpoint.method(), endpoint.path())
                .with(mockJwt(endpoint.requiredRole())))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                .is(endpoint.successStatus()));
    }

    @Test
    void R_14_INV_07_undeclaredRouteIs403ForAuthenticatedUser() throws Exception {
        expectProblemDetail(mockMvc.perform(get("/api/v1/not-declared")
            .with(mockJwt("CONSUMER", "ADMIN"))), 403);
    }

    @Test
    void R_14_INV_07_undeclaredRouteIs401ForAnonymousUser() throws Exception {
        expectProblemDetail(mockMvc.perform(get("/api/v1/not-declared")), 401);
    }

    @ParameterizedTest(name = "R-14/INV-07 Swagger fuera de local {0} -> 403")
    @ValueSource(strings = {"/v3/api-docs", "/swagger-ui/index.html", "/swagger-ui.html"})
    void swaggerIsDeniedOutsideLocalProfile(String path) throws Exception {
        expectProblemDetail(mockMvc.perform(get(path).with(mockJwt("ADMIN"))), 403);
    }

    @Test
    void R_14_INV_07_undeclaredMethodIs403EvenWithBothRoles() throws Exception {
        expectProblemDetail(mockMvc.perform(post("/api/v1/taxpayers/12345678901")
            .with(mockJwt("CONSUMER", "ADMIN"))), 403);
    }

    @Test
    void R_14_INV_07_consumerCannotInvalidateCache() throws Exception {
        expectProblemDetail(mockMvc.perform(delete("/api/v1/taxpayers/ruc-invalido/cache")
            .with(mockJwt("CONSUMER"))), 403);
    }
}
