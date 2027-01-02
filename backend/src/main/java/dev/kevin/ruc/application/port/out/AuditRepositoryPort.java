package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;

/**
 * Puerto del historial de auditorías (ENT-005, ADR-005).
 *
 * <p>Contrato de fallos: {@link #save} propaga {@code DataAccessException} tal cual porque
 * el consumidor CU-05 la clasifica como reintentable (DEC-P07); las lecturas
 * ({@link #findPage}) traducen la caída de PostgreSQL a {@link DependencyUnavailableException}
 * (→ 503 en el borde HTTP, sin filtrar SQL ni datos de conexión).</p>
 */
public interface AuditRepositoryPort {

    void save(RegistroAuditoria registro);

    /**
     * Lectura paginada (CU-03, R-12, T-16): orden determinista
     * {@code persistido_en DESC, event_id DESC} (ADR-005), sin filtros ni orden dinámico.
     */
    PaginaAuditorias findPage(int page, int size);

    /**
     * Agregación de métricas (CU-04, R-13, T-17) sobre TODO el histórico, con las fórmulas
     * de DEC-P04; el adaptador la resuelve con SQL agregado verificado en paridad contra
     * {@link MetricasOperativas#calcular} (INV-09).
     */
    MetricasOperativas aggregateStats();
}
