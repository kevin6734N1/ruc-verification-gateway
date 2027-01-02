package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.Ruc;

import java.time.Duration;
import java.util.Optional;

/**
 * Puerto de caché temporal (ADR-003, ENT-002, R-02, R-05). Solo resultados {@code OK}
 * se cachean (INV-02). La clave física {@code taxpayer:ruc:{ruc}} y el JSON plano son
 * responsabilidad del adaptador en infrastructure. Si Redis no está disponible se lanza
 * {@link DependencyUnavailableException} (→ 503, sin fail-open).
 */
public interface CachePort {

    Optional<Contribuyente> get(Ruc ruc);

    void put(Ruc ruc, Contribuyente contribuyente, Duration ttl);

    /**
     * Invalidación (CU-02, R-11, ADR-003): {@code DEL} de la clave exacta. Idempotente:
     * borrar una clave ausente no es error (DEC-P03). Si Redis no está disponible se lanza
     * {@link DependencyUnavailableException} (→ 503, sin fingir 204).
     */
    void delete(Ruc ruc);
}
