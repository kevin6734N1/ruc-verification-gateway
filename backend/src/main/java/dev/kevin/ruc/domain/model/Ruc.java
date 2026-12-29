package dev.kevin.ruc.domain.model;

/**
 * Value object de RUC (R-01, RN-01, INV-01): exactamente 11 dígitos ASCII 0-9;
 * rechaza longitud distinta, letras, espacios, signos y dígitos no ASCII.
 */
public record Ruc(String value) {

    public Ruc {
        if (value == null || value.length() != 11) {
            throw new RucInvalidoException("RUC inválido: debe tener exactamente 11 dígitos (RN-01)");
        }
        if (!value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new RucInvalidoException(
                "RUC inválido: solo dígitos ASCII 0-9, sin letras, espacios ni signos (RN-01)");
        }
    }
}
