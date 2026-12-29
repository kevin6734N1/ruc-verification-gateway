package dev.kevin.ruc.infrastructure.rest;

import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.ResultadoVerificacion;

/**
 * Cuerpo del 200 de CU-01 (plan §5, DEC-P01): los 7 campos normalizados del contribuyente +
 * {@code origen} + {@code estadoOperacion} ("OK"). Nueve campos, sin metadatos extra.
 */
public record VerificacionResponse(
    String ruc,
    String razonSocial,
    String estadoContribuyente,
    String condicionDomicilio,
    String tipoContribuyente,
    String ubigeo,
    String direccionFiscal,
    String origen,
    String estadoOperacion) {

    public static VerificacionResponse de(ResultadoVerificacion resultado) {
        Contribuyente c = resultado.contribuyente();
        return new VerificacionResponse(
            resultado.ruc(),
            c.razonSocial(),
            c.estadoContribuyente(),
            c.condicionDomicilio(),
            c.tipoContribuyente(),
            c.ubigeo(),
            c.direccionFiscal(),
            resultado.origen().name(),
            resultado.estadoOperacion().name());
    }
}
