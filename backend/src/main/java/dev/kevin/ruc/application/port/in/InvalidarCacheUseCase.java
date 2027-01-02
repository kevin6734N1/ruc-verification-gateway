package dev.kevin.ruc.application.port.in;

/**
 * Puerto de entrada CU-02 · Invalidar manualmente la vigencia de un contribuyente
 * (P3, R-11). La autenticación/autorización (rol ADMIN) ocurre en el borde HTTP
 * (SecurityConfig) ANTES de validar el formato del RUC (INV-07).
 */
public interface InvalidarCacheUseCase {

    /**
     * @param ruc RUC en formato crudo (se valida aquí con {@code Ruc}; inválido →
     *            {@code RucInvalidoException} → 400, sin tocar la caché).
     */
    void invalidar(String ruc);
}
