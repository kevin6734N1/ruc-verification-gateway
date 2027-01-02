package dev.kevin.ruc.integration;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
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

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

/**
 * T-16/T-17 · *IT de las lecturas de {@link AuditRepositoryPort} contra PostgreSQL real
 * (Testcontainers postgres:16-alpine, mismo patrón manual de {@link AuditRepositoryPostgresIT}:
 * Flyway clean + migrate por test → tabla fresca y aserciones exactas).
 */
@Testcontainers
@Tag("R-12")
class AuditRepositoryConsultasIT {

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
        jdbcClient = JdbcClient.create(dataSource);

        context = new AnnotationConfigApplicationContext();
        context.registerBean(JdbcClient.class, () -> jdbcClient);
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

    /** INSERT directo con persistido_en controlado (fixture determinista para el orden). */
    private void insertar(String eventId, String ruc, String estado, String origen,
                          long latenciaMs, String persistidoEn) {
        jdbcClient.sql("""
            INSERT INTO registro_auditoria (
              event_id, ruc, consultado_por, consultado_en,
              estado_operacion, origen, latencia_ms, persistido_en
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """)
            .param(1, UUID.fromString(eventId))
            .param(2, ruc)
            .param(3, "test-admin")
            .param(4, OffsetDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC),
                Types.TIMESTAMP_WITH_TIMEZONE)
            .param(5, estado)
            .param(6, origen, Types.VARCHAR)
            .param(7, latenciaMs)
            .param(8, OffsetDateTime.parse(persistidoEn), Types.TIMESTAMP_WITH_TIMEZONE)
            .update();
    }

    // ---------- T-16 · findPage ----------

    @Test
    void R_12_findPageOrdenDeterministaPaginacionYEnvoltorio() {
        insertar("10000000-0000-0000-0000-000000000001", "20000000101", "OK", "HIT_CACHE", 10,
            "2027-01-01T10:00:00Z");
        insertar("10000000-0000-0000-0000-000000000002", "20000000102", "NOT_FOUND", null, 20,
            "2027-01-01T12:00:00Z");
        insertar("10000000-0000-0000-0000-000000000003", "20000000103", "TIMEOUT", null, 30,
            "2027-01-01T12:00:00Z");
        insertar("10000000-0000-0000-0000-000000000004", "20000000104", "ERROR_PROVEEDOR", null, 40,
            "2027-01-01T11:00:00Z");

        // Página 0 (size 2): persistido_en DESC; el empate de las 12:00 se desempata event_id DESC.
        PaginaAuditorias pagina0 = repository.findPage(0, 2);
        assertThat(pagina0.page()).isZero();
        assertThat(pagina0.size()).isEqualTo(2);
        assertThat(pagina0.totalElements()).isEqualTo(4);
        assertThat(pagina0.totalPages()).isEqualTo(2);
        assertThat(pagina0.items()).extracting(RegistroAuditoria::eventId)
            .containsExactly(
                UUID.fromString("10000000-0000-0000-0000-000000000003"),
                UUID.fromString("10000000-0000-0000-0000-000000000002"));

        // Página 1: continúa el orden global sin solapes.
        PaginaAuditorias pagina1 = repository.findPage(1, 2);
        assertThat(pagina1.items()).extracting(RegistroAuditoria::eventId)
            .containsExactly(
                UUID.fromString("10000000-0000-0000-0000-000000000004"),
                UUID.fromString("10000000-0000-0000-0000-000000000001"));
        assertThat(pagina1.totalElements()).isEqualTo(4);
        assertThat(pagina1.totalPages()).isEqualTo(2);

        // Los 8 campos del ENT-005 se mapean completos (origen null en estados no OK).
        RegistroAuditoria item = pagina0.items().get(1);
        assertThat(item.ruc()).isEqualTo("20000000102");
        assertThat(item.consultadoPor()).isEqualTo("test-admin");
        assertThat(item.consultadoEn()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
        assertThat(item.estadoOperacion()).isEqualTo(EstadoOperacion.NOT_FOUND);
        assertThat(item.origen()).isNull();
        assertThat(item.latenciaMs()).isEqualTo(20L);
        assertThat(item.persistidoEn()).isEqualTo(Instant.parse("2027-01-01T12:00:00Z"));
    }

    @Test
    void R_12_findPageHistoricoVacioYPaginaFueraDeRango() {
        // Histórico vacío: items vacíos, totales en cero, totalPages 0.
        PaginaAuditorias vacia = repository.findPage(0, 20);
        assertThat(vacia.items()).isEmpty();
        assertThat(vacia.totalElements()).isZero();
        assertThat(vacia.totalPages()).isZero();

        // Página fuera de rango: items vacíos PERO totales correctos (no es error).
        insertar("10000000-0000-0000-0000-000000000001", "20000000101", "OK", "FETCHED_SOAP", 10,
            "2027-01-01T10:00:00Z");
        PaginaAuditorias fuera = repository.findPage(5, 20);
        assertThat(fuera.items()).isEmpty();
        assertThat(fuera.totalElements()).isEqualTo(1);
        assertThat(fuera.totalPages()).isEqualTo(1);
    }

    @Test
    void R_12_findPageRespetaElSizeSolicitado() {
        for (int i = 1; i <= 5; i++) {
            insertar(String.format("10000000-0000-0000-0000-%012d", i), "2000000010" + i,
                "OK", "HIT_CACHE", i, "2027-01-01T10:00:0" + i + "Z");
        }
        assertThat(repository.findPage(0, 3).items()).hasSize(3);
        assertThat(repository.findPage(1, 3).items()).hasSize(2);
        assertThat(repository.findPage(0, 100).items()).hasSize(5);
        assertThat(repository.findPage(0, 1).totalPages()).isEqualTo(5);
    }

    // ---------- T-17 · aggregateStats ----------

    @Test
    @Tag("R-13")
    void R_13_aggregateStatsHistoricoVacioDevuelveCerosConCuatroClaves() {
        MetricasOperativas metricas = repository.aggregateStats();

        assertThat(metricas.volumenTotal()).isZero();
        assertThat(metricas.distribucionPorEstado()).containsOnlyKeys(EstadoOperacion.values());
        assertThat(metricas.distribucionPorEstado().values()).allMatch(v -> v == 0L);
        assertThat(metricas.tasaCacheHit()).isZero();
        assertThat(metricas.latenciaPromedioMs()).isZero();
    }

    @Test
    @Tag("R-13")
    void R_13_aggregateStatsConjuntoMixtoParidadSqlContraCalculoDeDominio() {
        // 2 OK HIT_CACHE (10, 20), 1 OK FETCHED_SOAP (30), 1 NOT_FOUND (40), 1 TIMEOUT (50).
        insertar("30000000-0000-0000-0000-000000000001", "20000000301", "OK", "HIT_CACHE", 10,
            "2027-01-01T10:00:00Z");
        insertar("30000000-0000-0000-0000-000000000002", "20000000302", "OK", "HIT_CACHE", 20,
            "2027-01-01T11:00:00Z");
        insertar("30000000-0000-0000-0000-000000000003", "20000000303", "OK", "FETCHED_SOAP", 30,
            "2027-01-01T12:00:00Z");
        insertar("30000000-0000-0000-0000-000000000004", "20000000304", "NOT_FOUND", null, 40,
            "2027-01-01T13:00:00Z");
        insertar("30000000-0000-0000-0000-000000000005", "20000000305", "TIMEOUT", null, 50,
            "2027-01-01T14:00:00Z");

        MetricasOperativas sql = repository.aggregateStats();

        // Valores exactos de DEC-P04 sobre el conjunto conocido.
        assertThat(sql.volumenTotal()).isEqualTo(5);
        assertThat(sql.distribucionPorEstado())
            .containsEntry(EstadoOperacion.OK, 3L)
            .containsEntry(EstadoOperacion.NOT_FOUND, 1L)
            .containsEntry(EstadoOperacion.ERROR_PROVEEDOR, 0L)
            .containsEntry(EstadoOperacion.TIMEOUT, 1L);
        assertThat(sql.tasaCacheHit()).isCloseTo(2.0 / 3.0, offset(1e-12));
        assertThat(sql.latenciaPromedioMs()).isCloseTo(30.0, offset(1e-12));

        // Paridad INV-09: la agregación SQL (FILTER/DOUBLE PRECISION) coincide con la spec
        // ejecutable de dominio (Streams) sobre los mismos registros.
        MetricasOperativas dominio = MetricasOperativas.calcular(repository.findPage(0, 1000).items());
        assertThat(sql.volumenTotal()).isEqualTo(dominio.volumenTotal());
        assertThat(sql.distribucionPorEstado()).isEqualTo(dominio.distribucionPorEstado());
        assertThat(sql.tasaCacheHit()).isCloseTo(dominio.tasaCacheHit(), offset(1e-12));
        assertThat(sql.latenciaPromedioMs()).isCloseTo(dominio.latenciaPromedioMs(), offset(1e-12));
    }

    @Test
    @Tag("R-13")
    void R_13_aggregateStatsSoloEstadosSinOrigenDenominadorCero() {
        insertar("30000000-0000-0000-0000-000000000011", "20000000311", "NOT_FOUND", null, 100,
            "2027-01-01T10:00:00Z");
        insertar("30000000-0000-0000-0000-000000000012", "20000000312", "ERROR_PROVEEDOR", null, 300,
            "2027-01-01T11:00:00Z");

        MetricasOperativas sql = repository.aggregateStats();

        // Denominador de tasaCacheHit = 0 → tasa 0; las latencias SÍ promedian (DEC-P04/R-13).
        assertThat(sql.volumenTotal()).isEqualTo(2);
        assertThat(sql.tasaCacheHit()).isZero();
        assertThat(sql.latenciaPromedioMs()).isCloseTo(200.0, offset(1e-12));
        assertThat(sql.distribucionPorEstado())
            .containsEntry(EstadoOperacion.OK, 0L)
            .containsEntry(EstadoOperacion.NOT_FOUND, 1L)
            .containsEntry(EstadoOperacion.ERROR_PROVEEDOR, 1L)
            .containsEntry(EstadoOperacion.TIMEOUT, 0L);

        MetricasOperativas dominio = MetricasOperativas.calcular(repository.findPage(0, 1000).items());
        assertThat(sql.tasaCacheHit()).isEqualTo(dominio.tasaCacheHit());
        assertThat(sql.latenciaPromedioMs()).isCloseTo(dominio.latenciaPromedioMs(), offset(1e-12));
    }
}
