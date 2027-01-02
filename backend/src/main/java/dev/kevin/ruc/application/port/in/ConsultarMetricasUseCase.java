package dev.kevin.ruc.application.port.in;

import dev.kevin.ruc.domain.model.MetricasOperativas;

/**
 * Puerto de entrada CU-04 · Consultar indicadores operativos del historial (P4, R-13,
 * DEC-P04). Rol ADMIN exigido en el borde HTTP (SecurityConfig).
 */
public interface ConsultarMetricasUseCase {

    /**
     * @return las métricas sobre TODO el histórico acumulado (sin ventana en el MVP).
     * @throws dev.kevin.ruc.application.port.out.DependencyUnavailableException si PostgreSQL
     *         no está disponible (→ 503 en el borde, sin fail-open).
     */
    MetricasOperativas consultar();
}
