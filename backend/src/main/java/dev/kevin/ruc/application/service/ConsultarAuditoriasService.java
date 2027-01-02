package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.in.ConsultarAuditoriasUseCase;
import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.PaginaAuditorias;

/**
 * CU-03 · ConsultarAuditoriasService (plan §4; R-12, DEC-P05). Valida los parámetros de
 * paginación ANTES de tocar el repositorio ({@code page >= 0}, {@code 1 <= size <= 100});
 * fuera de rango → {@link PaginacionInvalidaException} (→ 400). Un fallo de PostgreSQL
 * propaga {@code DependencyUnavailableException} (→ 503, sin fail-open).
 */
public class ConsultarAuditoriasService implements ConsultarAuditoriasUseCase {

    /** Tamaño de página máximo aprobado (DEC-P05). */
    static final int SIZE_MAX = 100;

    private final AuditRepositoryPort auditRepositoryPort;

    public ConsultarAuditoriasService(AuditRepositoryPort auditRepositoryPort) {
        this.auditRepositoryPort = auditRepositoryPort;
    }

    @Override
    public PaginaAuditorias consultar(int page, int size) {
        // DEC-P05: page >= 0 y 1 <= size <= 100; el rechazo ocurre ANTES de tocar el
        // repositorio (un 400 no debe depender de que PostgreSQL esté vivo).
        if (page < 0) {
            throw new PaginacionInvalidaException("page debe ser >= 0");
        }
        if (size < 1 || size > SIZE_MAX) {
            throw new PaginacionInvalidaException("size debe estar entre 1 y " + SIZE_MAX);
        }
        // Un fallo de PostgreSQL propaga DependencyUnavailableException (→ 503, sin fail-open).
        return auditRepositoryPort.findPage(page, size);
    }
}
