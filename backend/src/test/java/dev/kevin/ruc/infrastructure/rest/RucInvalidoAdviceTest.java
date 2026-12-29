package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.domain.model.RucInvalidoException;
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

/**
 * H-3 (atacante-producto): solo el rechazo de formato del RUC es 400; cualquier otro
 * {@link IllegalArgumentException} (p. ej. {@code URI.create} con SOAP_BASE_URL mal
 * configurada, o una regla de dominio rota) cae al 500 genérico de C-1. Archivo nuevo: no
 * toca el {@code ProblemDetailAdviceTest} de C-1. Mismo estilo: MockMvc standalone con el
 * advice real.
 */
class RucInvalidoAdviceTest {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new RucController())
        .setControllerAdvice(new ProblemDetailAdvice())
        .build();

    @Test
    void rucInvalidoExceptionBecomes400WithSameGenericDetailAndNoEcho() throws Exception {
        mockMvc.perform(get("/test/ruc-invalido"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.detail").value("The RUC must contain exactly 11 digits"))
            .andExpect(jsonPath("$.estadoOperacion").doesNotExist())
            // P-03: el detail es genérico; el mensaje de la excepción (con el input) no se filtra.
            .andExpect(content().string(not(containsString("ABC123"))));
    }

    @Test
    void illegalArgumentExceptionGenericaBecomes500Not400() throws Exception {
        // H-3: un IAE que NO es de formato de RUC no debe enmascararse como 400; cae al
        // handler genérico Exception->500 de C-1 ("An unexpected error occurred").
        mockMvc.perform(get("/test/otro-illegal-argument"))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(500))
            .andExpect(jsonPath("$.detail").value("An unexpected error occurred"));
    }

    @RestController
    static class RucController {

        @GetMapping("/test/ruc-invalido")
        String rucInvalido() {
            // El mensaje contiene el input: el advice NO debe reflejarlo en el ProblemDetail.
            throw new RucInvalidoException("RUC inválido: ABC123 (RN-01)");
        }

        @GetMapping("/test/otro-illegal-argument")
        String otroIllegalArgument() {
            throw new IllegalArgumentException("URI con sintaxis inválida: ::mal-formada");
        }
    }
}
