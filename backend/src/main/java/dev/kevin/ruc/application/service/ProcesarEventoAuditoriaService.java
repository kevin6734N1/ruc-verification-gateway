package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import dev.kevin.ruc.domain.model.Ruc;
import dev.kevin.ruc.domain.model.RucInvalidoException;

import java.math.BigInteger;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

public class ProcesarEventoAuditoriaService {

    private final AuditRepositoryPort auditRepositoryPort;

    public ProcesarEventoAuditoriaService(AuditRepositoryPort auditRepositoryPort) {
        this.auditRepositoryPort = auditRepositoryPort;
    }

    public void procesar(Map<String, ?> evento) {
        if (evento.get("contenido") != null) {
            throw new EventoAuditoriaInvalidoException("contenido debe ser null o estar ausente en el MVP");
        }
        emitidoEnRequerido(evento);
        UUID eventId = uuidRequerido(evento, "eventId");
        String ruc = rucRequerido(evento, "ruc");
        String consultadoPor = consultadoPorRequerido(evento);
        Instant consultadoEn = instanteRequerido(evento, "consultadoEn");
        EstadoOperacion estadoOperacion = estadoRequerido(evento);
        OrigenDato origen = origenOpcional(evento);
        long latenciaMs = latenciaRequerida(evento);

        RegistroAuditoria registro;
        try {
            registro = new RegistroAuditoria(
                eventId,
                ruc,
                consultadoPor,
                consultadoEn,
                estadoOperacion,
                origen,
                latenciaMs,
                null);
        } catch (IllegalArgumentException e) {
            throw new EventoAuditoriaInvalidoException(
                "estadoOperacion/origen inválidos: " + e.getMessage());
        }
        auditRepositoryPort.save(registro);
    }

    private static OrigenDato origenOpcional(Map<String, ?> evento) {
        Object valor = evento.get("origen");
        if (valor == null) {
            return null;
        }
        if (!(valor instanceof String)) {
            throw new EventoAuditoriaInvalidoException("campo origen debe ser String");
        }
        try {
            return OrigenDato.valueOf((String) valor);
        } catch (IllegalArgumentException e) {
            throw new EventoAuditoriaInvalidoException(
                "campo origen inválido: " + e.getMessage());
        }
    }

    private static String textoRequerido(Map<String, ?> evento, String campo) {
        Object valor = requerido(evento, campo);
        if (!(valor instanceof String)) {
            throw new EventoAuditoriaInvalidoException("campo " + campo + " debe ser String");
        }
        return (String) valor;
    }

    private static UUID uuidRequerido(Map<String, ?> evento, String campo) {
        String texto = textoRequerido(evento, campo);
        UUID uuid;
        try {
            uuid = UUID.fromString(texto);
        } catch (IllegalArgumentException e) {
            throw new EventoAuditoriaInvalidoException(
                "campo " + campo + " tiene UUID inválido: " + e.getMessage());
        }
        if (!uuid.toString().equalsIgnoreCase(texto)) {
            throw new EventoAuditoriaInvalidoException("campo " + campo + " debe ser UUID canónico");
        }
        return uuid;
    }

    private static String rucRequerido(Map<String, ?> evento, String campo) {
        String texto = textoRequerido(evento, campo);
        try {
            return new Ruc(texto).value();
        } catch (RucInvalidoException e) {
            throw new EventoAuditoriaInvalidoException(
                "campo " + campo + " inválido: " + e.getMessage());
        }
    }

    private static String consultadoPorRequerido(Map<String, ?> evento) {
        String texto = textoRequerido(evento, "consultadoPor");
        if (texto.isBlank() || texto.length() > 128) {
            throw new EventoAuditoriaInvalidoException(
                "campo consultadoPor debe no ser blank y tener como máximo 128 caracteres");
        }
        return texto;
    }

    private static Instant instanteRequerido(Map<String, ?> evento, String campo) {
        return instante(textoRequerido(evento, campo), campo);
    }

    private static Instant instante(String texto, String campo) {
        try {
            return Instant.parse(texto);
        } catch (DateTimeParseException e) {
            throw new EventoAuditoriaInvalidoException(
                "campo " + campo + " tiene Instant inválido: " + e.getMessage());
        }
    }

    private static void emitidoEnRequerido(Map<String, ?> evento) {
        String texto = textoRequerido(evento, "emitidoEn");
        if (!texto.endsWith("Z")) {
            throw new EventoAuditoriaInvalidoException("campo emitidoEn debe terminar en Z mayúsculo");
        }
        instante(texto, "emitidoEn");
    }

    private static EstadoOperacion estadoRequerido(Map<String, ?> evento) {
        String texto = textoRequerido(evento, "estadoOperacion");
        try {
            return EstadoOperacion.valueOf(texto);
        } catch (IllegalArgumentException e) {
            throw new EventoAuditoriaInvalidoException(
                "campo estadoOperacion inválido: " + e.getMessage());
        }
    }

    private static long latenciaRequerida(Map<String, ?> evento) {
        Object valor = requerido(evento, "latenciaMs");
        long latencia;
        if (valor instanceof Byte || valor instanceof Short
            || valor instanceof Integer || valor instanceof Long) {
            latencia = ((Number) valor).longValue();
        } else if (valor instanceof BigInteger entero) {
            try {
                latencia = entero.longValueExact();
            } catch (ArithmeticException e) {
                throw new EventoAuditoriaInvalidoException(
                    "campo latenciaMs fuera de rango: " + e.getMessage());
            }
        } else {
            throw new EventoAuditoriaInvalidoException("campo latenciaMs debe ser un entero");
        }
        if (latencia < 0) {
            throw new EventoAuditoriaInvalidoException("campo latenciaMs debe ser >= 0");
        }
        return latencia;
    }

    private static Object requerido(Map<String, ?> evento, String campo) {
        Object valor = evento.get(campo);
        if (!evento.containsKey(campo) || valor == null) {
            throw new EventoAuditoriaInvalidoException("campo obligatorio ausente o null: " + campo);
        }
        return valor;
    }
}
