package dev.kevin.ruc.architecture;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("R-08")
@Tag("R-09")
@Tag("R-10")
@Tag("R-17")
class ProcesarEventoAuditoriaServiceContractTest {

    private static final String SERVICE_CLASS_NAME =
        "dev.kevin.ruc.application.service.ProcesarEventoAuditoriaService";
    private static final String EXCEPTION_CLASS_NAME =
        "dev.kevin.ruc.application.service.EventoAuditoriaInvalidoException";

    @Test
    void R_08_R_09_R_10_R_17_contratoPublicoDelCasoDeUsoYExcepcion() {
        Class<?> service = load(SERVICE_CLASS_NAME);

        assertThat(service == null ? "<ausente>" : service.getName())
            .as("FQN del servicio")
            .isEqualTo(SERVICE_CLASS_NAME);
        assertThat(Modifier.isPublic(service.getModifiers()))
            .as("el servicio debe ser público")
            .isTrue();

        List<String> constructors = Arrays.stream(service.getDeclaredConstructors())
            .filter(constructor -> Modifier.isPublic(constructor.getModifiers()))
            .map(constructor -> parameterTypes(constructor.getParameterTypes()))
            .toList();
        assertThat(constructors)
            .as("constructor público que recibe AuditRepositoryPort")
            .contains("(" + AuditRepositoryPort.class.getName() + ")");

        List<String> procesarMethods = Arrays.stream(service.getMethods())
            .filter(method -> method.getName().equals("procesar"))
            .filter(method -> Modifier.isPublic(method.getModifiers()))
            .map(this::signature)
            .toList();
        assertThat(procesarMethods)
            .as("firma pública void procesar(Map)")
            .contains("void procesar(" + Map.class.getName() + ")");

        Class<?> exception = load(EXCEPTION_CLASS_NAME);
        assertThat(exception == null ? "<ausente>" : exception.getName())
            .as("FQN de la excepción")
            .isEqualTo(EXCEPTION_CLASS_NAME);
        assertThat(Modifier.isPublic(exception.getModifiers()))
            .as("la excepción debe ser pública")
            .isTrue();
        assertThat(IllegalArgumentException.class.isAssignableFrom(exception))
            .as("la excepción debe extender IllegalArgumentException")
            .isTrue();
    }

    private String signature(Method method) {
        return method.getReturnType().getTypeName() + " " + method.getName()
            + parameterTypes(method.getParameterTypes());
    }

    private static String parameterTypes(Class<?>[] types) {
        return Arrays.stream(types)
            .map(Class::getTypeName)
            .collect(Collectors.joining(", ", "(", ")"));
    }

    private static Class<?> load(String className) {
        try {
            return Class.forName(
                className, false, ProcesarEventoAuditoriaServiceContractTest.class.getClassLoader());
        } catch (ClassNotFoundException exception) {
            return null;
        }
    }
}
