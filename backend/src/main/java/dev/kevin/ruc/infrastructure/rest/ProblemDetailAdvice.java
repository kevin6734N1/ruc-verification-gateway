package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.application.service.PaginacionInvalidaException;
import dev.kevin.ruc.domain.model.RucInvalidoException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Traducción HTTP centralizada de fallos técnicos sin exponer mensajes de infraestructura. */
@RestControllerAdvice
public class ProblemDetailAdvice {

    @ExceptionHandler(DependencyUnavailableException.class)
    public ResponseEntity<ProblemDetail> handleDependencyUnavailable() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.SERVICE_UNAVAILABLE,
            "A required dependency is unavailable");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    @ExceptionHandler(RucInvalidoException.class)
    public ResponseEntity<ProblemDetail> handleRucInvalido() {
        // H-3 (atacante-producto): solo el rechazo de formato del RUC es 400 (R-01/DEC-P06),
        // con detail genérico y sin eco del input (P-03). cualquier otro IllegalArgumentException
        // (p. ej. URI.create con SOAP_BASE_URL mal configurada, o una regla de dominio rota)
        // cae al handler genérico Exception->500 de C-1, que se conserva intacto.
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "The RUC must contain exactly 11 digits");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    @ExceptionHandler(PaginacionInvalidaException.class)
    public ResponseEntity<ProblemDetail> handlePaginacionInvalida() {
        // CU-03 (DEC-P05): page/size fuera de rango → 400 genérico, sin eco de los valores (P-03).
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Invalid pagination parameters");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTipoParametroInvalido() {
        // p. ej. ?page=abc en CU-03 → 400 genérico (sin el handler caería al 500 genérico).
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Invalid request parameter type");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedError() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "An unexpected error occurred");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }
}
