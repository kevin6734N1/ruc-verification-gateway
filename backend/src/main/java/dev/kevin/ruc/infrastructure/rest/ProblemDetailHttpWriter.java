package dev.kevin.ruc.infrastructure.rest;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.http.server.ServletServerHttpResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Escritura común para errores emitidos antes de llegar al `DispatcherServlet`. */
final class ProblemDetailHttpWriter {

    private static final JacksonJsonHttpMessageConverter CONVERTER =
        new JacksonJsonHttpMessageConverter();

    private ProblemDetailHttpWriter() {
    }

    static void write(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ServletServerHttpResponse output = new ServletServerHttpResponse(response);
        output.setStatusCode(status);
        CONVERTER.write(
            ProblemDetail.forStatusAndDetail(status, detail),
            MediaType.APPLICATION_PROBLEM_JSON,
            output);
    }
}
