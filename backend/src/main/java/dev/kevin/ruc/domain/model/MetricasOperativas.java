package dev.kevin.ruc.domain.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * ENT-006 · Métricas operativas (CU-04, R-13, DEC-P04): calculadas sobre TODO el histórico
 * acumulado (sin ventana temporal en el MVP). {@code distribucionPorEstado} siempre incluye
 * las 4 claves de {@link EstadoOperacion} (0 si faltan); {@code tasaCacheHit} =
 * HIT_CACHE / (HIT_CACHE + FETCHED_SOAP) con 0 si el denominador es 0;
 * {@code latenciaPromedioMs} promedia {@code latenciaMs} de todos los registros persistidos
 * (incluidos NOT_FOUND, ERROR_PROVEEDOR y TIMEOUT; los rechazos sin evento quedan fuera
 * porque no se persisten).
 */
public record MetricasOperativas(
    long volumenTotal,
    Map<EstadoOperacion, Long> distribucionPorEstado,
    double tasaCacheHit,
    double latenciaPromedioMs) {

    public MetricasOperativas {
        // DEC-P04 / plan §5: la distribución SIEMPRE incluye las 4 claves, en 0 si faltan.
        // El mapa no es null por contrato: calcular() y el RowMapper del adaptador siempre
        // construyen uno (una rama null sería código muerto sin test que la pida).
        EnumMap<EstadoOperacion, Long> normalizada = new EnumMap<>(EstadoOperacion.class);
        for (EstadoOperacion estado : EstadoOperacion.values()) {
            normalizada.put(estado, distribucionPorEstado.getOrDefault(estado, 0L));
        }
        distribucionPorEstado = Collections.unmodifiableMap(normalizada);
    }

    /**
     * Spec ejecutable de DEC-P04 con Streams/Lambdas (INV-09, F-001 p.3 §6): la agregación
     * SQL del adaptador ({@code aggregateStats}) se verifica en *IT contra este cálculo
     * sobre los mismos registros (paridad SQL ↔ dominio).
     */
    public static MetricasOperativas calcular(List<RegistroAuditoria> registros) {
        Map<EstadoOperacion, Long> distribucion = registros.stream()
            .collect(Collectors.groupingBy(RegistroAuditoria::estadoOperacion, Collectors.counting()));
        long hitCache = registros.stream()
            .filter(r -> r.origen() == OrigenDato.HIT_CACHE)
            .count();
        long fetchedSoap = registros.stream()
            .filter(r -> r.origen() == OrigenDato.FETCHED_SOAP)
            .count();
        long denominador = hitCache + fetchedSoap;
        double tasaCacheHit = denominador == 0 ? 0.0 : (double) hitCache / denominador;
        double latenciaPromedioMs = registros.stream()
            .mapToLong(RegistroAuditoria::latenciaMs)
            .average()
            .orElse(0.0);
        return new MetricasOperativas(registros.size(), distribucion, tasaCacheHit, latenciaPromedioMs);
    }
}
