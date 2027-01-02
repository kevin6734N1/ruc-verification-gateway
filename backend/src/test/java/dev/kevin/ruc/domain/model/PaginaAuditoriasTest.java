package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-16 · Tests puros de {@link PaginaAuditorias} (sin Spring): derivación de
 * {@code totalPages} (DEC-P05, plan §5) e invariantes del tipo.
 */
@Tag("R-12")
class PaginaAuditoriasTest {

    @Test
    void R_12_totalPagesSeDerivaDeTotalElementsYSize() {
        assertThat(new PaginaAuditorias(List.of(), 0, 20, 0).totalPages()).isZero();
        assertThat(new PaginaAuditorias(List.of(), 0, 20, 1).totalPages()).isEqualTo(1);
        assertThat(new PaginaAuditorias(List.of(), 0, 20, 20).totalPages()).isEqualTo(1);
        assertThat(new PaginaAuditorias(List.of(), 0, 20, 21).totalPages()).isEqualTo(2);
        assertThat(new PaginaAuditorias(List.of(), 4, 20, 100).totalPages()).isEqualTo(5);
        assertThat(new PaginaAuditorias(List.of(), 0, 100, 101).totalPages()).isEqualTo(2);
    }

    @Test
    void R_12_invariantesDelTipoPaginaSizeYTotal() {
        assertThatThrownBy(() -> new PaginaAuditorias(List.of(), -1, 20, 0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaAuditorias(List.of(), 0, 0, 0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaginaAuditorias(List.of(), 0, 20, -1))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_12_itemsQuedanInmutables() {
        List<RegistroAuditoria> mutables = new ArrayList<>();
        PaginaAuditorias pagina = new PaginaAuditorias(mutables, 0, 20, 0);
        mutables.add(registro());
        assertThat(pagina.items()).isEmpty();
        assertThatThrownBy(() -> pagina.items().add(registro()))
            .isInstanceOf(UnsupportedOperationException.class);
    }

    private static RegistroAuditoria registro() {
        return new RegistroAuditoria(
            java.util.UUID.fromString("10000000-0000-0000-0000-000000000001"),
            "20000000001", "test-admin", java.time.Instant.parse("2027-01-01T00:00:00Z"),
            EstadoOperacion.OK, OrigenDato.HIT_CACHE, 10L, null);
    }
}
