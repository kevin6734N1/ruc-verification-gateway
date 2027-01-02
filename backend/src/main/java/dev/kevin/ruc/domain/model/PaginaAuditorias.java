package dev.kevin.ruc.domain.model;

import java.util.List;

/**
 * Página del historial de auditorías (CU-03, R-12, DEC-P05): envoltorio
 * {@code { items, page, size, totalElements, totalPages }}. {@code totalPages} se deriva
 * de {@code totalElements} y {@code size} (plan §5); el orden de {@code items} lo fija el
 * adaptador ({@code persistido_en DESC, event_id DESC}, ADR-005).
 */
public record PaginaAuditorias(
    List<RegistroAuditoria> items,
    int page,
    int size,
    long totalElements) {

    public PaginaAuditorias {
        items = List.copyOf(items);
        if (page < 0) {
            throw new IllegalArgumentException("page debe ser >= 0");
        }
        if (size < 1) {
            throw new IllegalArgumentException("size debe ser >= 1");
        }
        if (totalElements < 0) {
            throw new IllegalArgumentException("totalElements debe ser >= 0");
        }
    }

    /** totalPages = techo(totalElements / size) (plan §5); size >= 1 por invariante del tipo. */
    public int totalPages() {
        return (int) ((totalElements + size - 1) / size);
    }
}
