package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.support.SecurityIntegrationHarness;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ContextConfiguration;

import static dev.kevin.ruc.support.SecurityIntegrationHarness.expectProblemDetailWithoutToken;
import static dev.kevin.ruc.support.SecurityIntegrationHarness.signToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
    classes = {
        SecurityIntegrationHarness.TestApplication.class,
        SecurityIntegrationHarness.TestEndpoints.class,
        SecurityIntegrationHarness.TestDecoderConfiguration.class
    },
    properties = {
        "spring.profiles.active=local",
        "JWT_ROLES_CLAIM=permissions"
    })
@ContextConfiguration(initializers = SecurityIntegrationHarness.LocalSecretInitializer.class)
@Tag("R-14")
@Tag("INV-07")
class LocalRolesClaimOverrideTest extends SecurityIntegrationHarness {

    @Test
    void R_14_INV_07_customRolesClaimIsUsedByRealConverter() throws Exception {
        String token = signToken("consumer-123", true, "permissions", true, "CONSUMER");

        mockMvc.perform(get("/api/v1/taxpayers/12345678901")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk());
    }

    @Test
    void R_14_INV_07_defaultRolesClaimIsIgnoredWhenOverrideIsConfigured() throws Exception {
        String token = signToken("consumer-123", true, "roles", true, "CONSUMER");

        expectProblemDetailWithoutToken(mockMvc.perform(get("/api/v1/taxpayers/12345678901")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)), 403, token);
    }
}
