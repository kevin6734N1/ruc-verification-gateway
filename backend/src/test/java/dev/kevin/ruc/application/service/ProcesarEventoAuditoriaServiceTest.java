package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("R-08")
@Tag("R-09")
@Tag("R-10")
@Tag("R-17")
class ProcesarEventoAuditoriaServiceTest {

    @Test
    void R_08_R_09_R_10_R_17_procesaCuatroEventosValidosYLosPersiste() {
        AuditRepositoryFake repository = new AuditRepositoryFake();
        ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);

        service.procesar(evento(
            "123e4567-e89b-42d3-a456-556642440000", "OK", "HIT_CACHE", 12));
        service.procesar(evento(
            "123e4567-e89b-42d3-a456-556642440001", "NOT_FOUND", null, 13));
        service.procesar(evento(
            "123e4567-e89b-42d3-a456-556642440002", "ERROR_PROVEEDOR", null, 14));
        service.procesar(evento(
            "123e4567-e89b-42d3-a456-556642440003", "TIMEOUT", null, 15));

        List<RegistroAuditoria> esperados = List.of(
            new RegistroAuditoria(
                UUID.fromString("123e4567-e89b-42d3-a456-556642440000"),
                "20000000001",
                "consumidor-1",
                Instant.parse("2026-01-01T00:00:00Z"),
                EstadoOperacion.OK,
                OrigenDato.HIT_CACHE,
                12L,
                null),
            new RegistroAuditoria(
                UUID.fromString("123e4567-e89b-42d3-a456-556642440001"),
                "20000000001",
                "consumidor-1",
                Instant.parse("2026-01-01T00:00:00Z"),
                EstadoOperacion.NOT_FOUND,
                null,
                13L,
                null),
            new RegistroAuditoria(
                UUID.fromString("123e4567-e89b-42d3-a456-556642440002"),
                "20000000001",
                "consumidor-1",
                Instant.parse("2026-01-01T00:00:00Z"),
                EstadoOperacion.ERROR_PROVEEDOR,
                null,
                14L,
                null),
            new RegistroAuditoria(
                UUID.fromString("123e4567-e89b-42d3-a456-556642440003"),
                "20000000001",
                "consumidor-1",
                Instant.parse("2026-01-01T00:00:00Z"),
                EstadoOperacion.TIMEOUT,
                null,
                15L,
                null));

        assertThat(repository.registros).containsExactlyElementsOf(esperados);
    }

    @Test
    void R_08_R_09_R_10_R_17_contenidoAusenteONullSeAceptaYNoNullSeRechaza() {
        AuditRepositoryFake repository = new AuditRepositoryFake();
        ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);

        Map<String, Object> sinContenido = evento(
            "123e4567-e89b-42d3-a456-556642440004", "OK", "FETCHED_SOAP", 16);
        sinContenido.remove("contenido");

        service.procesar(sinContenido);

        assertThat(repository.registros).hasSize(1);

        service.procesar(evento(
            "123e4567-e89b-42d3-a456-556642440005", "OK", "FETCHED_SOAP", 17));

        assertThat(repository.registros).hasSize(2);

        Map<String, Object> conContenido = evento(
            "123e4567-e89b-42d3-a456-556642440006", "OK", "FETCHED_SOAP", 18);
        conContenido.put("contenido", "{\"demo\":true}");
        int escriturasAntes = repository.registros.size();

        assertThatThrownBy(() -> service.procesar(conContenido))
            .isInstanceOf(EventoAuditoriaInvalidoException.class);
        assertThat(repository.registros).hasSize(escriturasAntes);
    }

    @Test
    void R_08_R_09_R_10_R_17_camposObligatoriosAusentesONullSeRechazanSinEscribir() {
        List<String> campos = List.of(
            "eventId",
            "ruc",
            "consultadoPor",
            "consultadoEn",
            "estadoOperacion",
            "latenciaMs",
            "emitidoEn");

        assertAll("matriz de campos obligatorios",
            campos.stream().flatMap(campo -> Stream.of(
                subcasoObligatorio(campo, false),
                subcasoObligatorio(campo, true))));
    }

    private static Executable subcasoObligatorio(String campo, boolean valorNull) {
        String modo = valorNull ? "null" : "ausente";
        return () -> assertAll(campo + " " + modo, () -> {
            AuditRepositoryFake repository = new AuditRepositoryFake();
            ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);
            Map<String, Object> evento = evento(
                "123e4567-e89b-42d3-a456-556642440100", "OK", "HIT_CACHE", 20);
            if (valorNull) {
                evento.put(campo, null);
            } else {
                evento.remove(campo);
            }

            assertAll(
                () -> assertThatThrownBy(() -> service.procesar(evento))
                    .isInstanceOf(EventoAuditoriaInvalidoException.class),
                () -> assertThat(repository.registros).isEmpty());
        });
    }

    @Test
    void R_08_R_09_R_10_R_17_formatosInvalidosSeRechazanSinEscribir() {
        assertAll("formatos inválidos", Stream.of(
            subcasoFormato("eventId=no-uuid", "eventId", "no-uuid"),
            subcasoFormato("eventId=1-1-1-1-1 no canónico", "eventId", "1-1-1-1-1"),
            subcasoFormato("eventId=Integer 123", "eventId", 123),
            subcasoFormato("ruc=123", "ruc", "123"),
            subcasoFormato("ruc=2000000000A", "ruc", "2000000000A"),
            subcasoFormato("ruc=Integer", "ruc", 123),
            subcasoFormato("consultadoPor=vacío", "consultadoPor", ""),
            subcasoFormato("consultadoPor=espacio", "consultadoPor", " "),
            subcasoFormato("consultadoPor=129 caracteres", "consultadoPor", "x".repeat(129)),
            subcasoFormato("consultadoPor=Integer", "consultadoPor", 123),
            subcasoFormato("consultadoEn=2026-01-01", "consultadoEn", "2026-01-01"),
            subcasoFormato("consultadoEn=Integer", "consultadoEn", 123),
            subcasoFormato("estadoOperacion=PENDIENTE", "estadoOperacion", "PENDIENTE"),
            subcasoFormato("estadoOperacion=ok", "estadoOperacion", "ok"),
            subcasoFormato("estadoOperacion=Integer", "estadoOperacion", 123),
            subcasoFormato("latenciaMs=-1", "latenciaMs", -1),
            subcasoFormato("latenciaMs=12 String", "latenciaMs", "12"),
            subcasoFormato("latenciaMs=1.5", "latenciaMs", 1.5),
            subcasoFormato("latenciaMs=BigInteger 2^64+12", "latenciaMs",
                BigInteger.ONE.shiftLeft(64).add(BigInteger.valueOf(12))),
            subcasoFormato("emitidoEn=2026-01-01T00:00:00+01:00 no UTC Z",
                "emitidoEn", "2026-01-01T00:00:00+01:00"),
            subcasoFormato("emitidoEn=ayer", "emitidoEn", "ayer"),
            subcasoFormato("emitidoEn=Integer", "emitidoEn", 123)));
    }

    private static Executable subcasoFormato(String nombre, String campo, Object valor) {
        return () -> assertAll(nombre, () -> {
            AuditRepositoryFake repository = new AuditRepositoryFake();
            ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);
            Map<String, Object> evento = evento(
                "123e4567-e89b-42d3-a456-556642440200", "OK", "HIT_CACHE", 20);
            evento.put(campo, valor);

            assertAll(
                () -> assertThatThrownBy(() -> service.procesar(evento))
                    .isInstanceOf(EventoAuditoriaInvalidoException.class),
                () -> assertThat(repository.registros).isEmpty());
        });
    }

    @Test
    void R_08_R_09_R_10_R_17_estadoYOrigenInvalidosSeRechazanSinEscribir() {
        assertAll("estado/origen", Stream.of(
            subcasoEstadoOrigen("OK con origen ausente", "OK", null, true),
            subcasoEstadoOrigen("OK con origen null", "OK", null, false),
            subcasoEstadoOrigen("OK con origen=OTRO", "OK", "OTRO", false),
            subcasoEstadoOrigen("OK con origen=Integer", "OK", 123, false),
            subcasoEstadoOrigen("NOT_FOUND con HIT_CACHE", "NOT_FOUND", "HIT_CACHE", false),
            subcasoEstadoOrigen("ERROR_PROVEEDOR con FETCHED_SOAP",
                "ERROR_PROVEEDOR", "FETCHED_SOAP", false),
            subcasoEstadoOrigen("TIMEOUT con HIT_CACHE", "TIMEOUT", "HIT_CACHE", false),
            subcasoEstadoOrigen("TIMEOUT con origen=OTRO", "TIMEOUT", "OTRO", false),
            subcasoEstadoOrigen("TIMEOUT con origen=Integer", "TIMEOUT", 123, false)));
    }

    private static Executable subcasoEstadoOrigen(
        String nombre, String estado, Object origen, boolean origenAusente) {
        return () -> assertAll(nombre, () -> {
            AuditRepositoryFake repository = new AuditRepositoryFake();
            ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);
            Map<String, Object> evento = evento(
                "123e4567-e89b-42d3-a456-556642440300", "OK", "HIT_CACHE", 20);
            evento.put("estadoOperacion", estado);
            if (origenAusente) {
                evento.remove("origen");
            } else {
                evento.put("origen", origen);
            }

            assertAll(
                () -> assertThatThrownBy(() -> service.procesar(evento))
                    .isInstanceOf(EventoAuditoriaInvalidoException.class),
                () -> assertThat(repository.registros).isEmpty());
        });
    }

    @Test
    void R_08_R_09_R_10_R_17_fallosTecnicosDeBdSePropaganSinConvertir() {
        assertAll("fallos técnicos de BD", Stream.of(
            subcasoFalloTecnico("DataAccessResourceFailureException",
                new DataAccessResourceFailureException("BD no disponible")),
            subcasoFalloTecnico("DataIntegrityViolationException",
                new DataIntegrityViolationException("integridad"))));
    }

    private static Executable subcasoFalloTecnico(String nombre, RuntimeException fallo) {
        return () -> assertAll(nombre, () -> {
            // T-16 amplió el puerto con findPage: la lambda se convierte en clase anónima
            // (cambio mecánico de compilación; las aserciones del subcaso no cambian).
            AuditRepositoryPort repository = new AuditRepositoryPort() {
                @Override
                public void save(RegistroAuditoria registro) {
                    throw fallo;
                }

                @Override
                public PaginaAuditorias findPage(int page, int size) {
                    throw new UnsupportedOperationException("CU-05 no consulta");
                }

                @Override
                public MetricasOperativas aggregateStats() {
                    throw new UnsupportedOperationException("CU-05 no consulta");
                }
            };
            ProcesarEventoAuditoriaService service = new ProcesarEventoAuditoriaService(repository);
            Map<String, Object> evento = evento(
                "123e4567-e89b-42d3-a456-556642440400", "OK", "HIT_CACHE", 20);

            Throwable propagado = catchThrowable(() -> service.procesar(evento));

            assertAll(
                () -> assertThat(propagado).isSameAs(fallo),
                () -> assertThat(propagado).isNotInstanceOf(EventoAuditoriaInvalidoException.class));
        });
    }

    private static Map<String, Object> evento(
        String eventId, String estadoOperacion, String origen, Integer latenciaMs) {
        Map<String, Object> evento = new HashMap<>();
        evento.put("eventId", eventId);
        evento.put("ruc", "20000000001");
        evento.put("consultadoPor", "consumidor-1");
        evento.put("consultadoEn", "2026-01-01T00:00:00Z");
        evento.put("estadoOperacion", estadoOperacion);
        evento.put("origen", origen);
        evento.put("latenciaMs", latenciaMs);
        evento.put("emitidoEn", "2026-01-01T00:00:01Z");
        evento.put("contenido", null);
        return evento;
    }

    private static final class AuditRepositoryFake implements AuditRepositoryPort {

        private final List<RegistroAuditoria> registros = new ArrayList<>();

        @Override
        public void save(RegistroAuditoria registro) {
            registros.add(registro);
        }

        @Override
        public PaginaAuditorias findPage(int page, int size) {
            throw new UnsupportedOperationException("CU-05 no consulta");
        }

        @Override
        public MetricasOperativas aggregateStats() {
            throw new UnsupportedOperationException("CU-05 no consulta");
        }
    }
}
