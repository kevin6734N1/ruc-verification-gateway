package dev.kevin.ruc.architecture;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("R-08")
@Tag("R-10")
class AuditRepositoryPortContractTest {

    private static final String PORT_CLASS_NAME =
        "dev.kevin.ruc.application.port.out.AuditRepositoryPort";
    private static final String REGISTRO_CLASS_NAME =
        "dev.kevin.ruc.domain.model.RegistroAuditoria";

    @Test
    void R_08_R_10_puertoExponeSoloSaveVoidSinUpdateDelete() {
        Class<?> port = loadPort();

        assertThat(port == null ? "<ausente>" : port.getName())
            .as("puerto en application/port/out")
            .isEqualTo(PORT_CLASS_NAME);
        assertThat(port.isInterface())
            .as("AuditRepositoryPort debe ser una interface")
            .isTrue();

        List<Method> publicMethods = Arrays.stream(port.getMethods())
            .filter(method -> !method.isSynthetic())
            .toList();
        List<Method> voidMethods = publicMethods.stream()
            .filter(method -> method.getReturnType() == void.class)
            .toList();

        assertThat(voidMethods)
            .as("una única firma pública void de escritura")
            .hasSize(1);
        Method write = voidMethods.get(0);
        assertThat(write.getName()).isEqualTo("save");
        assertThat(Arrays.stream(write.getParameterTypes()).map(Class::getName).toList())
            .containsExactly(REGISTRO_CLASS_NAME);
        assertThat(publicMethods.stream().map(Method::getName).toList())
            .doesNotContain("update", "delete");
    }

    @Test
    void R_12_puertoDeclaraFindPageConTipoDeResultadoDefinitivo() {
        Class<?> port = loadPort();
        assertThat(port).as("puerto en application/port/out").isNotNull();

        Method findPage = Arrays.stream(port.getMethods())
            .filter(method -> method.getName().equals("findPage"))
            .findFirst()
            .orElseThrow(() -> new AssertionError("findPage ausente en AuditRepositoryPort (T-16)"));
        assertThat(Arrays.stream(findPage.getParameterTypes()).map(Class::getName).toList())
            .containsExactly("int", "int");
        assertThat(findPage.getReturnType().getName())
            .as("tipo de resultado definitivo de findPage (enmienda 2026-12-30)")
            .isEqualTo("dev.kevin.ruc.domain.model.PaginaAuditorias");
    }

    @Test
    void R_13_puertoDeclaraAggregateStatsConMetricasOperativasComoResultado() {
        Class<?> port = loadPort();
        assertThat(port).as("puerto en application/port/out").isNotNull();

        Method aggregateStats = Arrays.stream(port.getMethods())
            .filter(method -> method.getName().equals("aggregateStats"))
            .findFirst()
            .orElseThrow(() -> new AssertionError("aggregateStats ausente en AuditRepositoryPort (T-17)"));
        assertThat(aggregateStats.getParameterCount()).isZero();
        assertThat(aggregateStats.getReturnType().getName())
            .as("tipo de resultado definitivo de aggregateStats (enmienda 2026-12-30)")
            .isEqualTo("dev.kevin.ruc.domain.model.MetricasOperativas");
    }

    private static Class<?> loadPort() {
        try {
            return Class.forName(
                PORT_CLASS_NAME, false, AuditRepositoryPortContractTest.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            return null;
        }
    }
}
