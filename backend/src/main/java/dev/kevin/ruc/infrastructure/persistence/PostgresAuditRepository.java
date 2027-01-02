package dev.kevin.ruc.infrastructure.persistence;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class PostgresAuditRepository implements AuditRepositoryPort {

    private final JdbcClient jdbcClient;

    public PostgresAuditRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void save(RegistroAuditoria registro) {
        jdbcClient.sql("""
            INSERT INTO registro_auditoria (
              event_id, ruc, consultado_por, consultado_en,
              estado_operacion, origen, latencia_ms
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (event_id) DO NOTHING
            """)
            .param(1, registro.eventId())
            .param(2, registro.ruc())
            .param(3, registro.consultadoPor())
            .param(4, registro.consultadoEn().atOffset(ZoneOffset.UTC),
                Types.TIMESTAMP_WITH_TIMEZONE)
            .param(5, registro.estadoOperacion().name())
            .param(6, registro.origen() == null ? null : registro.origen().name(),
                Types.VARCHAR)
            .param(7, registro.latenciaMs())
            .update();
    }

    @Override
    public PaginaAuditorias findPage(int page, int size) {
        try {
            // Orden determinista ADR-005 (índice idx_registro_auditoria_paginado); sin filtros
            // ni orden dinámico (DEC-P05). Riesgo aceptado de desplazamiento con OFFSET ante
            // inserciones concurrentes (ADR-005).
            List<RegistroAuditoria> items = jdbcClient.sql("""
                SELECT event_id, ruc, consultado_por, consultado_en,
                       estado_operacion, origen, latencia_ms, persistido_en
                FROM registro_auditoria
                ORDER BY persistido_en DESC, event_id DESC
                LIMIT ? OFFSET ?
                """)
                .param(1, size)
                .param(2, (long) page * size)
                .query(FILA_REGISTRO)
                .list();
            long totalElements = jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria")
                .query(Long.class)
                .single();
            return new PaginaAuditorias(items, page, size, totalElements);
        } catch (DataAccessException e) {
            // Caída de PostgreSQL → DependencyUnavailableException (→ 503 genérico en el borde,
            // sin filtrar SQL ni datos de conexión, P-03). A diferencia de save(), que propaga
            // DataAccessException para la clasificación de reintentos de CU-05 (DEC-P07).
            throw new DependencyUnavailableException("PostgreSQL no disponible al consultar el historial", e);
        }
    }

    @Override
    public MetricasOperativas aggregateStats() {
        try {
            // Agregación sobre TODA la tabla con las fórmulas de DEC-P04 (plan §5): FILTER
            // (WHERE ...) + DOUBLE PRECISION + COALESCE/NULLIF para el denominador cero.
            // La paridad con la spec ejecutable de dominio (MetricasOperativas.calcular,
            // Streams) se verifica en AuditRepositoryConsultasIT (INV-09).
            //
            // shortcut: /api/v1/stats agrega toda la tabla en tiempo real, escalar a tabla
            // resumen/materializada cuando el volumen de auditoría degrade latencia
            // (DEC-P04, DEC-P05)
            return jdbcClient.sql("""
                SELECT COUNT(*) AS volumen_total,
                       COUNT(*) FILTER (WHERE estado_operacion = 'OK') AS ok,
                       COUNT(*) FILTER (WHERE estado_operacion = 'NOT_FOUND') AS not_found,
                       COUNT(*) FILTER (WHERE estado_operacion = 'ERROR_PROVEEDOR') AS error_proveedor,
                       COUNT(*) FILTER (WHERE estado_operacion = 'TIMEOUT') AS timeout,
                       COALESCE(
                         COUNT(*) FILTER (WHERE origen = 'HIT_CACHE')::DOUBLE PRECISION
                         / NULLIF(COUNT(*) FILTER (WHERE origen IN ('HIT_CACHE', 'FETCHED_SOAP')), 0),
                         0
                       ) AS tasa_cache_hit,
                       COALESCE(AVG(latencia_ms)::DOUBLE PRECISION, 0) AS latencia_promedio_ms
                FROM registro_auditoria
                """)
                .query((rs, rowNum) -> new MetricasOperativas(
                    rs.getLong("volumen_total"),
                    Map.of(
                        EstadoOperacion.OK, rs.getLong("ok"),
                        EstadoOperacion.NOT_FOUND, rs.getLong("not_found"),
                        EstadoOperacion.ERROR_PROVEEDOR, rs.getLong("error_proveedor"),
                        EstadoOperacion.TIMEOUT, rs.getLong("timeout")),
                    rs.getDouble("tasa_cache_hit"),
                    rs.getDouble("latencia_promedio_ms")))
                .single();
        } catch (DataAccessException e) {
            // Misma traducción que findPage: caída de PostgreSQL → 503 genérico en el borde.
            throw new DependencyUnavailableException("PostgreSQL no disponible al agregar métricas", e);
        }
    }

    /** Mapeo fila → ENT-005 (8 columnas de V1; timestamps vía OffsetDateTime, sin TZ local). */
    private static final RowMapper<RegistroAuditoria> FILA_REGISTRO = (rs, rowNum) -> {
        String origen = rs.getString("origen");
        return new RegistroAuditoria(
            rs.getObject("event_id", UUID.class),
            rs.getString("ruc"),
            rs.getString("consultado_por"),
            rs.getObject("consultado_en", OffsetDateTime.class).toInstant(),
            EstadoOperacion.valueOf(rs.getString("estado_operacion")),
            origen == null ? null : OrigenDato.valueOf(origen),
            rs.getLong("latencia_ms"),
            rs.getObject("persistido_en", OffsetDateTime.class).toInstant());
    };
}
