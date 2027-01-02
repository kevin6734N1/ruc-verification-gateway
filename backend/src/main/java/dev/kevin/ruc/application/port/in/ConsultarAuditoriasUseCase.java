package dev.kevin.ruc.application.port.in;

import dev.kevin.ruc.domain.model.PaginaAuditorias;

/**
 * Puerto de entrada CU-03 · Consultar el historial paginado de auditorías (P4, R-12).
 * Rol ADMIN exigido en el borde HTTP (SecurityConfig). Sin filtros ni ordenaciones
 * dinámicas (DEC-P05): el orden lo fija el adaptador (ADR-005).
 */
public interface ConsultarAuditoriasUseCase {

    /**
     * @param page página (0-based, {@code >= 0}; defecto 0).
     * @param size tamaño de página ({@code 1..100}; defecto 20, DEC-P05).
     * @return la página con su envoltorio definitivo.
     * @throws PaginacionInvalidaException si los parámetros están fuera de rango
     *         (antes de tocar el repositorio).
     */
    PaginaAuditorias consultar(int page, int size);
}
