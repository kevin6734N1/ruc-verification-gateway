package dev.kevin.ruc.domain.model;

/**
 * RUC con formato inválido (R-01 / RN-01). Subclase de {@link IllegalArgumentException} para
 * que el borde HTTP distinga el rechazo de formato del RUC (400, DEC-P06) de cualquier otro
 * error de argumento (500): los tests congelados que asertan
 * {@code isInstanceOf(IllegalArgumentException.class)} siguen pasando por ser subclase.
 */
public class RucInvalidoException extends IllegalArgumentException {

    public RucInvalidoException(String message) {
        super(message);
    }
}
