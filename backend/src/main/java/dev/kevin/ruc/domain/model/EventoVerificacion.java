package dev.kevin.ruc.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * ENT-004 · Evento de verificación publicado antes de responder (R-07, DEC-P04, DEC-P08).
 * Payload plano según plan §5: eventId, ruc, consultadoPor, consultadoEn, estadoOperacion,
 * origen, latenciaMs, contenido, emitidoEn. {@code contenido} = null siempre en el MVP y
 * {@code emitidoEn} es un Instant UTC (ISO-8601 con sufijo Z).
 *
 * <p>Reglas: origen ↔ estadoOperacion delegada a {@link ValidacionOrigen} y
 * {@code contenido} = null siempre en el MVP (validación manual, H-2).</p>
 */
public record EventoVerificacion(
    UUID eventId,
    String ruc,
    String consultadoPor,
    Instant consultadoEn,
    EstadoOperacion estadoOperacion,
    OrigenDato origen,
    long latenciaMs,
    String contenido,
    Instant emitidoEn) {

    public EventoVerificacion {
        ValidacionOrigen.validar(estadoOperacion, origen);
        if (contenido != null) {
            throw new IllegalArgumentException("contenido debe ser null en el MVP (plan §5, ENT-004)");
        }
    }
}
