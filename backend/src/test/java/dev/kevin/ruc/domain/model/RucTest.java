package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("R-01")
@Tag("INV-01")
class RucTest {

    @Test
    void R_01_aceptaExactamenteOnceDigitosAscii() {
        assertThat(new Ruc("20000000001").value()).isEqualTo("20000000001");
        assertThat(new Ruc("00000000000").value()).isEqualTo("00000000000");
        assertThat(new Ruc("99999999999").value()).isEqualTo("99999999999");
    }

    @Test
    void R_01_rechazaLongitudDistintaDeOnce() {
        assertThatThrownBy(() -> new Ruc("2000000000"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ruc("200000000011"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ruc(""))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_01_rechazaLetras() {
        // 11 caracteres: solo falla la clase de carácter, no la longitud.
        assertThatThrownBy(() -> new Ruc("2000000000A"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_01_rechazaEspacios() {
        assertThatThrownBy(() -> new Ruc("2000000 001"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ruc("20000 00001"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_01_rechazaSignos() {
        assertThatThrownBy(() -> new Ruc("+2000000001"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Ruc("-2000000001"))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void R_01_rechazaDigitosNoAscii() {
        // 11 dígitos arábigo-índicos (U+0662, 9 x U+0660, U+0661): Character.isDigit los
        // aceptaría; RN-01/T-05 exigen ASCII 0-9 exclusivamente.
        String onceDigitosNoAscii = "٢" + "٠".repeat(9) + "١";
        assertThat(onceDigitosNoAscii).hasSize(11);
        assertThatThrownBy(() -> new Ruc(onceDigitosNoAscii))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
