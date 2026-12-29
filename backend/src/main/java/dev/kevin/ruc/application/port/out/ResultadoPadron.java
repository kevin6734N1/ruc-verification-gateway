package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.EstadoOperacion;

/**
 * Resultado ya clasificado por el adaptador del padrón (ADR-002, DEC-P06): {@code OK}
 * lleva el {@link Contribuyente} normalizado (DEC-P01); {@code NOT_FOUND},
 * {@code ERROR_PROVEEDOR} y {@code TIMEOUT} lo llevan a null y nunca se cachean (RN-06).
 */
public record ResultadoPadron(EstadoOperacion estadoOperacion, Contribuyente contribuyente) {
}
