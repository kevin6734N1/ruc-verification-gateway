package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProblemDetailAdviceTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new DependencyController())
        .setControllerAdvice(new ProblemDetailAdvice())
        .build();

    @Test
    void dependencyFailureBecomesGeneric503ProblemDetailWithoutInfrastructureDetails() throws Exception {
        mockMvc.perform(get("/test/dependency-unavailable"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(503))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.detail").isNotEmpty())
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist())
            .andExpect(content().string(not(containsString("Bearer super-secret-token"))))
            .andExpect(content().string(not(containsString("jdbc:postgresql://"))));
    }

    @Test
    void unhandledExceptionBecomesGeneric500ProblemDetailWithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected-error"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.title").isNotEmpty())
            .andExpect(jsonPath("$.detail").value("An unexpected error occurred"))
            .andExpect(content().string(not(containsString("internal-secret-stack"))));
    }

    @RestController
    static class DependencyController {
        @GetMapping("/test/dependency-unavailable")
        String dependencyUnavailable() {
            throw new DependencyUnavailableException(
                "jdbc:postgresql://internal-db/secret",
                new IllegalStateException("Bearer super-secret-token"));
        }

        @GetMapping("/test/unexpected-error")
        String unexpectedError() {
            throw new IllegalStateException("internal-secret-stack");
        }
    }
}
