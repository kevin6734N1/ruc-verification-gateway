package dev.kevin.ruc.architecture;

import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("R-08")
@Tag("R-10")
class RegistroAuditoriaContractTest {

    @Test
    void R_08_R_10_recordPlanoExponeComponentesEnt005EnOrden() {
        assertThat(RegistroAuditoria.class.isRecord())
            .as("RegistroAuditoria debe ser un record")
            .isTrue();

        List<String> actual = Arrays.stream(RegistroAuditoria.class.getRecordComponents())
            .map(component -> component.getType().getTypeName() + " " + component.getName())
            .toList();

        assertThat(actual)
            .as("nombres y tipos de los componentes, en orden")
            .isEqualTo(List.of(
                "java.util.UUID eventId",
                "java.lang.String ruc",
                "java.lang.String consultadoPor",
                "java.time.Instant consultadoEn",
                "dev.kevin.ruc.domain.model.EstadoOperacion estadoOperacion",
                "dev.kevin.ruc.domain.model.OrigenDato origen",
                "long latenciaMs",
                "java.time.Instant persistidoEn"));
    }
}
