package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("R-07")
@Tag("R-16")
class EventoVerificacionTest {

    private static final UUID EVENT_ID = UUID.fromString("123e4567-e89b-42d3-a456-556642440000");
    private static final Instant INSTANTE = Instant.parse("2026-12-29T10:15:30Z");

    @Test
    void R_16_eventoOkSinOrigenEsRechazado() {
        assertThatThrownBy(() -> evento(EstadoOperacion.OK, null, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_16_eventoOkConOrigenEsValido() {
        assertThatCode(() -> evento(EstadoOperacion.OK, OrigenDato.HIT_CACHE, null))
            .doesNotThrowAnyException();
        assertThatCode(() -> evento(EstadoOperacion.OK, OrigenDato.FETCHED_SOAP, null))
            .doesNotThrowAnyException();
    }

    @Test
    void R_16_eventoNoOkConOrigenEsRechazado() {
        // Combinación inválida citada literalmente en plan.md §5: TIMEOUT con origen FETCHED_SOAP.
        assertThatThrownBy(() -> evento(EstadoOperacion.TIMEOUT, OrigenDato.FETCHED_SOAP, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> evento(EstadoOperacion.NOT_FOUND, OrigenDato.HIT_CACHE, null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> evento(EstadoOperacion.ERROR_PROVEEDOR, OrigenDato.FETCHED_SOAP, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_16_eventoNoOkConOrigenNullEsValido() {
        assertThatCode(() -> evento(EstadoOperacion.NOT_FOUND, null, null)).doesNotThrowAnyException();
        assertThatCode(() -> evento(EstadoOperacion.ERROR_PROVEEDOR, null, null)).doesNotThrowAnyException();
        assertThatCode(() -> evento(EstadoOperacion.TIMEOUT, null, null)).doesNotThrowAnyException();
    }

    @Test
    void R_07_eventoConContenidoNoNullEsRechazado() {
        // MVP: contenido = null siempre (tasks T-05, plan §5 payload ENT-004).
        assertThatThrownBy(() -> evento(EstadoOperacion.OK, OrigenDato.HIT_CACHE, "{\"ruc\":\"20000000001\"}"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_07_eventoTimeoutConContenidoNoNullEsRechazado() {
        // H-3 (ETAPA=A): la regla contenido = null aplica también a los estados no OK.
        assertThatThrownBy(() -> evento(EstadoOperacion.TIMEOUT, null, "payload inesperado"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    private static EventoVerificacion evento(EstadoOperacion estado, OrigenDato origen, String contenido) {
        return new EventoVerificacion(
            EVENT_ID, "20000000001", "consumidor-1", INSTANTE, estado, origen, 12L, contenido, INSTANTE);
    }
}
