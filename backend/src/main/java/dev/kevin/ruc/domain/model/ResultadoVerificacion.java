package dev.kevin.ruc.domain.model;

/**
 * Resultado de CU-01 devuelto al consumidor: datos de respuesta + estado y origen (R-04, R-16).
 *
 * <p>Regla estadoOperacion ↔ origen (plan §5): {@code OK} exige origen
 * {@code HIT_CACHE}|{@code FETCHED_SOAP}; {@code NOT_FOUND}, {@code ERROR_PROVEEDOR} y
 * {@code TIMEOUT} exigen origen = null (delegada a {@link ValidacionOrigen}).</p>
 */
public record ResultadoVerificacion(
    String ruc,
    Contribuyente contribuyente,
    EstadoOperacion estadoOperacion,
    OrigenDato origen) {

    public ResultadoVerificacion {
        ValidacionOrigen.validar(estadoOperacion, origen);
    }
}
