package dev.kevin.ruc.infrastructure.persistence;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.time.ZoneOffset;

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
}
