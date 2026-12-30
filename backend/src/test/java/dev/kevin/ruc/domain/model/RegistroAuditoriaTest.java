package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("R-08")
@Tag("R-10")
class RegistroAuditoriaTest {

    @Test
    void R_08_R_10_okSinOrigenEsRechazado() {
        assertThatThrownBy(() -> new RegistroAuditoria(
            UUID.fromString("123e4567-e89b-42d3-a456-556642440000"),
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-12-29T10:15:30Z"),
            EstadoOperacion.OK,
            null,
            12L,
            Instant.parse("2026-12-29T10:15:31Z")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_08_R_10_timeoutConOrigenFetchedSoapEsRechazado() {
        assertThatThrownBy(() -> new RegistroAuditoria(
            UUID.fromString("123e4567-e89b-42d3-a456-556642440000"),
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-12-29T10:15:30Z"),
            EstadoOperacion.TIMEOUT,
            OrigenDato.FETCHED_SOAP,
            12L,
            Instant.parse("2026-12-29T10:15:31Z")))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
