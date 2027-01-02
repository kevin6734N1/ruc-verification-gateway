package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.Ruc;
import dev.kevin.ruc.domain.model.RucInvalidoException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-15 · CU-02 con dobles en memoria (sin Spring). Cubre la lógica del caso de uso:
 * validar el RUC antes de tocar la caché (R-01), borrar solo la clave exacta (R-11) y
 * propagar el fallo de Redis sin fail-open ni fingir éxito (ADR-003).
 */
@Tag("CU-02")
class InvalidarCacheServiceTest {

    private static final String RUC = "20000000001";

    private final CacheFalso cache = new CacheFalso();

    // 1 · RUC válido → DEL de la clave exacta, una sola vez (R-11).
    @Test
    void R_11_rucValidoInvalidaLaClaveExactaUnaSolaVez() {
        InvalidarCacheService service = new InvalidarCacheService(cache);

        service.invalidar(RUC);

        assertThat(cache.eliminados).containsExactly(new Ruc(RUC));
    }

    // 2 · RUC inválido → rechazo sin tocar la caché (R-01; en CU-02 el formato se valida
    //     DESPUÉS de authz, que ocurre en el borde HTTP, no aquí).
    @Test
    void R_01_rucInvalidoSeRechazaSinTocarLaCache() {
        InvalidarCacheService service = new InvalidarCacheService(cache);

        assertThatThrownBy(() -> service.invalidar("ABC123"))
            .isInstanceOf(RucInvalidoException.class);
        assertThatThrownBy(() -> service.invalidar("123"))
            .isInstanceOf(RucInvalidoException.class);

        assertThat(cache.eliminados).isEmpty();
    }

    // 3 · Redis caído → propaga DependencyUnavailableException tal cual (ADR-003: 503, no 204).
    @Test
    void R_11_falloDeRedisPropagaSinFailOpenNiFingirExito() {
        cache.caido = true;
        InvalidarCacheService service = new InvalidarCacheService(cache);

        assertThatThrownBy(() -> service.invalidar(RUC))
            .isInstanceOf(DependencyUnavailableException.class);
    }

    /** Doble en memoria de CachePort: registra los DEL y puede simular Redis caído. */
    private static final class CacheFalso implements CachePort {
        final List<Ruc> eliminados = new ArrayList<>();
        boolean caido;

        @Override
        public Optional<Contribuyente> get(Ruc ruc) {
            return Optional.empty();
        }

        @Override
        public void put(Ruc ruc, Contribuyente contribuyente, Duration ttl) {
            // No lo usa CU-02.
        }

        @Override
        public void delete(Ruc ruc) {
            if (caido) {
                throw new DependencyUnavailableException(new IllegalStateException("fake: Redis no disponible"));
            }
            eliminados.add(ruc);
        }
    }
}
