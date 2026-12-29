package dev.kevin.ruc.domain.model;

/**
 * ENT-001 · Contribuyente (DEC-P01): los siete campos normalizados del padrón.
 * {@code ruc} viaja como String para que el JSON de caché y de evento sea plano
 * (ADR-003, plan §5); el formato se valida en las fronteras con {@link Ruc}.
 */
public record Contribuyente(
    String ruc,
    String razonSocial,
    String estadoContribuyente,
    String condicionDomicilio,
    String tipoContribuyente,
    String ubigeo,
    String direccionFiscal) {
}
