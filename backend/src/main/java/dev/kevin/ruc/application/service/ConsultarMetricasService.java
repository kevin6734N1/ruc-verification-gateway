package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.in.ConsultarMetricasUseCase;
import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.MetricasOperativas;

/**
 * CU-04 · ConsultarMetricasService (plan §4; R-13, DEC-P04). Delegación pura en el puerto:
 * las fórmulas viven en el dominio ({@link MetricasOperativas#calcular}, spec ejecutable con
 * Streams) y en la agregación SQL del adaptador, verificada en paridad por *IT (INV-09).
 * Un fallo de PostgreSQL propaga {@code DependencyUnavailableException} (→ 503).
 */
public class ConsultarMetricasService implements ConsultarMetricasUseCase {

    private final AuditRepositoryPort auditRepositoryPort;

    public ConsultarMetricasService(AuditRepositoryPort auditRepositoryPort) {
        this.auditRepositoryPort = auditRepositoryPort;
    }

    @Override
    public MetricasOperativas consultar() {
        return auditRepositoryPort.aggregateStats();
    }
}
