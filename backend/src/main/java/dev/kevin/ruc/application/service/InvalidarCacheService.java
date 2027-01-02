package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.in.InvalidarCacheUseCase;
import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.domain.model.Ruc;

/**
 * CU-02 · InvalidarCacheService (plan §4; R-01, R-11, INV-07). Orden exacto: validar el
 * RUC (rechazo 400 sin tocar la caché) → {@code cachePort.delete} de la clave exacta.
 * Idempotente por construcción (DEL de clave ausente no es error, DEC-P03); un fallo de
 * Redis propaga {@code DependencyUnavailableException} (→ 503, sin fingir 204, ADR-003).
 */
public class InvalidarCacheService implements InvalidarCacheUseCase {

    private final CachePort cachePort;

    public InvalidarCacheService(CachePort cachePort) {
        this.cachePort = cachePort;
    }

    @Override
    public void invalidar(String ruc) {
        // R-01: el formato se valida aquí (la authz ADMIN ya ocurrió en el borde, INV-07);
        // un RUC inválido se rechaza antes de tocar la caché.
        Ruc rucValidado = new Ruc(ruc);
        // R-11/DEC-P03: DEL de la clave exacta; idempotente si la entrada ya está ausente.
        // Un fallo de Redis propaga DependencyUnavailableException (→ 503, ADR-003).
        cachePort.delete(rucValidado);
    }
}
