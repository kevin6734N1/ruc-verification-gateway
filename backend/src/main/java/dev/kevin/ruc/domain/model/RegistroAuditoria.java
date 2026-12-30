package dev.kevin.ruc.domain.model;

import java.time.Instant;
import java.util.UUID;

public record RegistroAuditoria(
    UUID eventId,
    String ruc,
    String consultadoPor,
    Instant consultadoEn,
    EstadoOperacion estadoOperacion,
    OrigenDato origen,
    long latenciaMs,
    Instant persistidoEn) {

    public RegistroAuditoria {
        ValidacionOrigen.validar(estadoOperacion, origen);
    }
}
