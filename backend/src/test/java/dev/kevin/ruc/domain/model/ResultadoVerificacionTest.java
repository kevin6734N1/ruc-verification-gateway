package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("R-04")
@Tag("R-16")
@Tag("INV-03")
class ResultadoVerificacionTest {

    private static final Contribuyente CONTRIBUYENTE = new Contribuyente(
        "20000000001", "ACME SAC", "ACTIVO", "HABIDO", "PERSONA JURIDICA", "150101", "AV PRIMERO 123");

    @Test
    void R_04_okConOrigenHitCacheEsValido() {
        assertThatCode(() -> new ResultadoVerificacion(
            "20000000001", CONTRIBUYENTE, EstadoOperacion.OK, OrigenDato.HIT_CACHE))
            .doesNotThrowAnyException();
    }

    @Test
    void R_04_okConOrigenFetchedSoapEsValido() {
        assertThatCode(() -> new ResultadoVerificacion(
            "20000000001", CONTRIBUYENTE, EstadoOperacion.OK, OrigenDato.FETCHED_SOAP))
            .doesNotThrowAnyException();
    }

    @Test
    void R_04_okSinOrigenEsRechazado() {
        assertThatThrownBy(() -> new ResultadoVerificacion(
            "20000000001", CONTRIBUYENTE, EstadoOperacion.OK, null))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_16_estadosNoOkConOrigenNullSonValidos() {
        assertThatCode(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.NOT_FOUND, null)).doesNotThrowAnyException();
        assertThatCode(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.ERROR_PROVEEDOR, null)).doesNotThrowAnyException();
        assertThatCode(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.TIMEOUT, null)).doesNotThrowAnyException();
    }

    @Test
    void R_16_notFoundConOrigenEsRechazado() {
        assertThatThrownBy(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.NOT_FOUND, OrigenDato.HIT_CACHE))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_16_errorProveedorConOrigenEsRechazado() {
        assertThatThrownBy(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.ERROR_PROVEEDOR, OrigenDato.FETCHED_SOAP))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_16_timeoutConOrigenEsRechazado() {
        assertThatThrownBy(() -> new ResultadoVerificacion(
            "20000000001", null, EstadoOperacion.TIMEOUT, OrigenDato.HIT_CACHE))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
