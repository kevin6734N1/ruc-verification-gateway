package dev.kevin.ruc.integration;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@Testcontainers
@Tag("R-08")
@Tag("R-10")
class AuditRepositoryPostgresIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
        DockerImageName.parse("postgres:16-alpine"))
        .withDatabaseName("ruc_gateway")
        .withUsername("test")
        .withPassword("test");

    private AnnotationConfigApplicationContext context;
    private JdbcClient jdbcClient;
    private AuditRepositoryPort repository;

    @BeforeEach
    void setUp() {
        Flyway flyway = Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .cleanDisabled(false)
            .load();
        flyway.clean();
        flyway.migrate();

        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        dataSource.setDriverClassName("org.postgresql.Driver");
        JdbcClient realJdbcClient = JdbcClient.create(dataSource);
        jdbcClient = realJdbcClient;

        context = new AnnotationConfigApplicationContext();
        context.registerBean(JdbcClient.class, () -> realJdbcClient);
        context.scan("dev.kevin.ruc.infrastructure.persistence");
        context.refresh();
        repository = context.getBean(AuditRepositoryPort.class);
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void R_08_R_10_saveDeRegistroNuevoPersisteUnaFila() {
        RegistroAuditoria registro = new RegistroAuditoria(
            UUID.fromString("123e4567-e89b-42d3-a456-556642440000"),
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-01-01T00:00:00Z"),
            EstadoOperacion.OK,
            OrigenDato.HIT_CACHE,
            12L,
            null);

        repository.save(registro);

        long filas = jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria")
            .query(Long.class)
            .single();
        assertThat(filas).isEqualTo(1L);
    }

    @Test
    void R_08_R_10_saveDuplicadoNoLanzaExcepcionYConservaElOriginal() {
        UUID eventId = UUID.fromString("123e4567-e89b-42d3-a456-556642440000");
        RegistroAuditoria original = new RegistroAuditoria(
            eventId,
            "20000000001",
            "consumidor-1",
            Instant.parse("2026-01-01T00:00:00Z"),
            EstadoOperacion.OK,
            OrigenDato.HIT_CACHE,
            12L,
            null);
        RegistroAuditoria duplicado = new RegistroAuditoria(
            eventId,
            "20000000001",
            "consumidor-2",
            Instant.parse("2026-02-02T00:00:00Z"),
            EstadoOperacion.TIMEOUT,
            null,
            99L,
            null);

        repository.save(original);

        assertThatCode(() -> repository.save(duplicado))
            .doesNotThrowAnyException();

        long filas = jdbcClient.sql("SELECT COUNT(*) FROM registro_auditoria")
            .query(Long.class)
            .single();
        assertThat(filas).isEqualTo(1L);

        RegistroAuditoria leido = jdbcClient.sql("""
            SELECT event_id, ruc, consultado_por, consultado_en,
                   estado_operacion, origen, latencia_ms, persistido_en
            FROM registro_auditoria
            WHERE event_id = ?
            """)
            .param(1, eventId)
            .query((rs, rowNum) -> {
                String origen = rs.getString("origen");
                Timestamp consultadoEn = rs.getTimestamp("consultado_en");
                Timestamp persistidoEn = rs.getTimestamp("persistido_en");
                return new RegistroAuditoria(
                    UUID.fromString(rs.getString("event_id")),
                    rs.getString("ruc"),
                    rs.getString("consultado_por"),
                    consultadoEn.toInstant(),
                    EstadoOperacion.valueOf(rs.getString("estado_operacion")),
                    origen == null ? null : OrigenDato.valueOf(origen),
                    rs.getLong("latencia_ms"),
                    persistidoEn == null ? null : persistidoEn.toInstant());
            })
            .single();

        assertThat(leido.persistidoEn()).isNotNull();
        assertThat(leido)
            .usingRecursiveComparison()
            .ignoringFields("persistidoEn")
            .isEqualTo(original);
    }
}
