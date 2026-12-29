package dev.kevin.ruc.domain.model;

/**
 * Regla estadoOperacion ↔ origen (plan §5, R-04, R-16, INV-03), compartida por
 * {@link ResultadoVerificacion} y {@link EventoVerificacion}: {@code OK} exige origen
 * {@code HIT_CACHE}|{@code FETCHED_SOAP}; cualquier otro estado exige origen = null.
 * Validación manual con {@link IllegalArgumentException} (H-2): sin NPE.
 */
final class ValidacionOrigen {

    private ValidacionOrigen() {
    }

    static void validar(EstadoOperacion estadoOperacion, OrigenDato origen) {
        if (estadoOperacion == EstadoOperacion.OK) {
            if (origen == null) {
                throw new IllegalArgumentException(
                    "estadoOperacion OK exige origen HIT_CACHE o FETCHED_SOAP (R-04/INV-03)");
            }
        } else if (origen != null) {
            throw new IllegalArgumentException(
                "estadoOperacion " + estadoOperacion + " exige origen = null (plan §5); recibido: " + origen);
        }
    }
}
