package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;

import java.util.List;

/**
 * Cuerpo del 200 de CU-03 (plan §5, DEC-P05): envoltorio
 * {@code { items, page, size, totalElements, totalPages }} con los 8 campos de ENT-005 por
 * ítem (sin XML crudo). Los timestamps viajan como ISO-8601 UTC con sufijo Z
 * ({@code Instant.toString()}, el mismo criterio del payload ENT-004 en el cable Kafka).
 */
public record AuditoriasPageResponse(
    List<Item> items,
    int page,
    int size,
    long totalElements,
    int totalPages) {

    /** Ítem del historial: los 8 campos de ENT-005 (V1), sin contenido ni XML. */
    public record Item(
        String eventId,
        String ruc,
        String consultadoPor,
        String consultadoEn,
        String estadoOperacion,
        String origen,
        long latenciaMs,
        String persistidoEn) {

        static Item de(RegistroAuditoria registro) {
            // persistidoEn nunca es null en este camino: V1 lo declara NOT NULL DEFAULT NOW()
            // y solo se lee de PostgreSQL (una rama null sería código muerto sin test).
            return new Item(
                registro.eventId().toString(),
                registro.ruc(),
                registro.consultadoPor(),
                registro.consultadoEn().toString(),
                registro.estadoOperacion().name(),
                registro.origen() == null ? null : registro.origen().name(),
                registro.latenciaMs(),
                registro.persistidoEn().toString());
        }
    }

    public static AuditoriasPageResponse de(PaginaAuditorias pagina) {
        return new AuditoriasPageResponse(
            pagina.items().stream().map(Item::de).toList(),
            pagina.page(),
            pagina.size(),
            pagina.totalElements(),
            pagina.totalPages());
    }
}
