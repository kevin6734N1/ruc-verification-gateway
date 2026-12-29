package dev.kevin.ruc.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
@Tag("R-08")
@Tag("R-10")
@Tag("RN-12")
class RegistroAuditoriaMigrationIT {

    private static final Map<String, ColumnMetadata> EXPECTED_COLUMNS = Map.of(
        "event_id", new ColumnMetadata("uuid", null, "NO", null),
        "ruc", new ColumnMetadata("character", 11, "NO", null),
        "consultado_por", new ColumnMetadata("character varying", 128, "NO", null),
        "consultado_en", new ColumnMetadata("timestamp with time zone", null, "NO", null),
        "estado_operacion", new ColumnMetadata("character varying", 32, "NO", null),
        "origen", new ColumnMetadata("character varying", 32, "YES", null),
        "latencia_ms", new ColumnMetadata("bigint", null, "NO", null),
        "persistido_en", new ColumnMetadata("timestamp with time zone", null, "NO", "now()"));
    private static final Instant CONSULTADO_EN = Instant.parse("2026-01-01T00:00:00Z");
    private static final UUID EVENT_1 = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID EVENT_2 = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID EVENT_3 = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID EVENT_4 = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID EVENT_5 = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final String INSERT_SQL = """
        INSERT INTO registro_auditoria (
          event_id, ruc, consultado_por, consultado_en,
          estado_operacion, origen, latencia_ms
        ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
        DockerImageName.parse("postgres:16-alpine"))
        .withDatabaseName("ruc_gateway")
        .withUsername("test")
        .withPassword("test");

    private Flyway flyway;
    private Connection connection;

    @BeforeEach
    void setUp() throws SQLException {
        flyway = Flyway.configure()
            .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
            .locations("classpath:db/migration")
            .cleanDisabled(false)
            .load();
        flyway.clean();
        connection = DriverManager.getConnection(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        connection.setAutoCommit(true);
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (connection != null) {
            connection.close();
        }
    }

    @Test
    void flywayAppliesV1Cleanly() throws Exception {
        MigrateResult result = flyway.migrate();

        assertTrue(result.success);
        assertTrue(tableExists(), "Flyway debe crear registro_auditoria");
    }

    @Test
    void schemaHasApprovedColumnMetadataAndPaginationIndex() throws Exception {
        flyway.migrate();

        assertThat(columnMetadata()).containsExactlyInAnyOrderEntriesOf(EXPECTED_COLUMNS);
        List<String> indexes = queryStrings("""
            SELECT indexdef FROM pg_indexes
            WHERE schemaname = current_schema()
              AND tablename = 'registro_auditoria'
              AND indexname = 'idx_registro_auditoria_paginado'
            """);
        assertFalse(indexes.isEmpty(), "Debe existir idx_registro_auditoria_paginado");
        assertTrue(indexes.get(0).contains("persistido_en DESC"), indexes.get(0));
        assertTrue(indexes.get(0).contains("event_id DESC"), indexes.get(0));
    }

    @Test
    void checkConstraintsAreIndependent() throws Exception {
        flyway.migrate();

        List<String> definitions = queryStrings("""
            SELECT pg_get_constraintdef(c.oid)
            FROM pg_constraint c
            JOIN pg_class t ON t.oid = c.conrelid
            JOIN pg_namespace n ON n.oid = t.relnamespace
            WHERE n.nspname = current_schema()
              AND t.relname = 'registro_auditoria'
              AND c.contype = 'c'
            """);
        assertCheckPresent(definitions, "ruc");
        assertCheckPresent(definitions, "estado_operacion");
        assertCheckPresent(definitions, "origen");
        assertCheckPresent(definitions, "latencia_ms");
        assertTrue(definitions.stream().noneMatch(definition ->
            definition.contains("estado_operacion") && definition.contains("origen")), definitions.toString());
    }

    @Test
    void validRowsAreAcceptedAndCommitted() throws Exception {
        flyway.migrate();

        assertDoesNotThrow(() -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", 0));
        assertDoesNotThrow(() -> insert(EVENT_2, "12345678901", "OK", "FETCHED_SOAP", 1));
        assertDoesNotThrow(() -> insert(EVENT_3, "12345678901", "NOT_FOUND", null, 2));
        assertDoesNotThrow(() -> insert(EVENT_4, "12345678901", "ERROR_PROVEEDOR", null, 3));
        assertDoesNotThrow(() -> insert(EVENT_5, "12345678901", "TIMEOUT", null, 4));

        assertEquals(5, countRows());
    }

    @Test
    void eventIdPrimaryKeyRejectsDuplicateAndKeepsOneRow() throws Exception {
        flyway.migrate();
        assertDoesNotThrow(() -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", 1));

        assertSqlState("23505", () -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", 1));

        assertEquals(1, countRows());
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "1234567890A"})
    void rucCheckRejectsInvalidValues(String ruc) throws Exception {
        flyway.migrate();

        assertSqlState("23514", () -> insert(EVENT_1, ruc, "OK", "HIT_CACHE", 1));
    }

    @Test
    void estadoOperacionCheckRejectsUnknownState() throws Exception {
        flyway.migrate();

        assertSqlState("23514", () -> insert(EVENT_1, "12345678901", "PENDIENTE", "HIT_CACHE", 1));
    }

    @Test
    void origenCheckRejectsUnknownOrigin() throws Exception {
        flyway.migrate();

        assertSqlState("23514", () -> insert(EVENT_1, "12345678901", "OK", "OTRO", 1));
    }

    @Test
    void latenciaMsCheckRejectsNegativeValue() throws Exception {
        flyway.migrate();

        assertSqlState("23514", () -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", -1));
    }

    @Test
    void consultadoPorNotNullIsEnforced() throws Exception {
        flyway.migrate();

        assertSqlState("23502", () -> insertWithConsultadoPor(EVENT_1, null));
    }

    @Test
    void persistidoEnIsCompletedByDefaultNow() throws Exception {
        flyway.migrate();

        DefaultTimestamps timestamps = assertDoesNotThrow(() -> insertReturningDefaultTimestamps(EVENT_1));

        assertNotNull(timestamps.persistedEn());
        assertEquals(timestamps.databaseNow(), timestamps.persistedEn());
    }

    @Test
    void triggerRejectsUpdateAndPreservesRow() throws Exception {
        flyway.migrate();
        assertDoesNotThrow(() -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", 1));

        assertThrows(SQLException.class, () -> updateConsultadoPor(EVENT_1, "changed"));

        assertEquals("tester", readConsultadoPor(EVENT_1));
    }

    @Test
    void triggerRejectsDeleteAndPreservesRow() throws Exception {
        flyway.migrate();
        assertDoesNotThrow(() -> insert(EVENT_1, "12345678901", "OK", "HIT_CACHE", 1));

        assertThrows(SQLException.class, () -> delete(EVENT_1));

        assertEquals(1, countRows());
    }

    private void insert(UUID eventId, String ruc, String estado, String origen, long latenciaMs)
        throws SQLException {
        insertRow(eventId, "tester", ruc, estado, origen, latenciaMs);
    }

    private void insertWithConsultadoPor(UUID eventId, String consultadoPor) throws SQLException {
        insertRow(eventId, consultadoPor, "12345678901", "OK", "HIT_CACHE", 1);
    }

    private void insertRow(
        UUID eventId,
        String consultadoPor,
        String ruc,
        String estado,
        String origen,
        long latenciaMs) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_SQL)) {
            setInsertParameters(statement, eventId, consultadoPor, ruc, estado, origen, latenciaMs);
            statement.executeUpdate();
        }
    }

    private DefaultTimestamps insertReturningDefaultTimestamps(UUID eventId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            INSERT_SQL + " RETURNING persistido_en, NOW()")) {
            setInsertParameters(statement, eventId, "tester", "12345678901", "OK", "HIT_CACHE", 1);
            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return new DefaultTimestamps(result.getTimestamp(1), result.getTimestamp(2));
            }
        }
    }

    private static void setInsertParameters(
        PreparedStatement statement,
        UUID eventId,
        String consultadoPor,
        String ruc,
        String estado,
        String origen,
        long latenciaMs) throws SQLException {
        statement.setObject(1, eventId);
        statement.setString(2, ruc);
        if (consultadoPor == null) {
            statement.setNull(3, Types.VARCHAR);
        } else {
            statement.setString(3, consultadoPor);
        }
        statement.setTimestamp(4, Timestamp.from(CONSULTADO_EN));
        statement.setString(5, estado);
        if (origen == null) {
            statement.setNull(6, Types.VARCHAR);
        } else {
            statement.setString(6, origen);
        }
        statement.setLong(7, latenciaMs);
    }

    private void updateConsultadoPor(UUID eventId, String value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "UPDATE registro_auditoria SET consultado_por = ? WHERE event_id = ?")) {
            statement.setString(1, value);
            statement.setObject(2, eventId);
            statement.executeUpdate();
        }
    }

    private void delete(UUID eventId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "DELETE FROM registro_auditoria WHERE event_id = ?")) {
            statement.setObject(1, eventId);
            statement.executeUpdate();
        }
    }

    private long countRows() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM registro_auditoria")) {
            assertTrue(result.next());
            return result.getLong(1);
        }
    }

    private String readConsultadoPor(UUID eventId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT consultado_por FROM registro_auditoria WHERE event_id = ?")) {
            statement.setObject(1, eventId);
            try (ResultSet result = statement.executeQuery()) {
                assertTrue(result.next());
                return result.getString(1);
            }
        }
    }

    private boolean tableExists() throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                 SELECT EXISTS (
                   SELECT 1 FROM information_schema.tables
                   WHERE table_schema = current_schema()
                     AND table_name = 'registro_auditoria'
                 )
                 """)) {
            assertTrue(result.next());
            return result.getBoolean(1);
        }
    }

    private Map<String, ColumnMetadata> columnMetadata() throws SQLException {
        Map<String, ColumnMetadata> columns = new HashMap<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("""
                 SELECT column_name, data_type, character_maximum_length, is_nullable, column_default
                 FROM information_schema.columns
                 WHERE table_schema = current_schema()
                   AND table_name = 'registro_auditoria'
                 """)) {
            while (result.next()) {
                String name = result.getString("column_name");
                String dataType = result.getString("data_type");
                int length = result.getInt("character_maximum_length");
                Integer maximumLength = result.wasNull() ? null : length;
                columns.put(name, new ColumnMetadata(
                    dataType,
                    maximumLength,
                    result.getString("is_nullable"),
                    result.getString("column_default")));
            }
        }
        return columns;
    }

    private List<String> queryStrings(String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            while (result.next()) {
                values.add(result.getString(1));
            }
        }
        return values;
    }

    private static void assertCheckPresent(List<String> definitions, String column) {
        assertTrue(definitions.stream().anyMatch(definition -> definition.contains(column)),
            () -> "Falta el CHECK de " + column + ": " + definitions);
    }

    private static SQLException assertSqlState(String expectedState, SqlOperation operation) {
        SQLException exception = assertThrows(SQLException.class, operation::run);
        assertEquals(expectedState, exception.getSQLState(), exception.getMessage());
        return exception;
    }

    private record ColumnMetadata(
        String dataType,
        Integer characterMaximumLength,
        String isNullable,
        String columnDefault) {
    }

    private record DefaultTimestamps(Timestamp persistedEn, Timestamp databaseNow) {
    }

    @FunctionalInterface
    private interface SqlOperation {
        void run() throws SQLException;
    }
}
