package dev.kevin.ruc.application.service;

/**
 * Parámetros de paginación inválidos en CU-03 (R-12, DEC-P05): {@code page < 0},
 * {@code size < 1} o {@code size > 100}. El borde HTTP lo traduce a {@code 400
 * ProblemDetail} genérico vía {@code ProblemDetailAdvice}, sin eco de los valores (P-03).
 */
public class PaginacionInvalidaException extends RuntimeException {

    public PaginacionInvalidaException(String message) {
        super(message);
    }
}
