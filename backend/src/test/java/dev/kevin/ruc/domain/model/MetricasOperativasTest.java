package dev.kevin.ruc.domain.model;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

/**
 * T-17 · Tests puros de {@link MetricasOperativas} (sin Spring): las fórmulas de DEC-P04
 * con Streams/Lambdas (INV-09, F-001 p.3 §6), el caso de denominador cero y la
 * normalización de las 4 claves de {@code distribucionPorEstado}.
 */
@Tag("R-13")
class MetricasOperativasTest {

    @Test
    void R_13_historicoVacioDevuelveCerosConLasCuatroClaves() {
        MetricasOperativas metricas = MetricasOperativas.calcular(List.of());

        assertThat(metricas.volumenTotal()).isZero();
        assertThat(metricas.distribucionPorEstado()).containsOnlyKeys(EstadoOperacion.values());
        assertThat(metricas.distribucionPorEstado().values()).allMatch(v -> v == 0L);
        assertThat(metricas.tasaCacheHit()).isZero();
        assertThat(metricas.latenciaPromedioMs()).isZero();
    }

    @Test
    void R_13_soloEstadosSinOrigenDenominadorCeroTasaCeroYLatenciaIncluida() {
        // NOT_FOUND/TIMEOUT/ERROR_PROVEEDOR con origen = null: el denominador de tasaCacheHit
        // es 0 → tasa 0 (DEC-P04), pero sus latencias SÍ entran en latenciaPromedioMs (R-13:
        // promedia todos los registros persistidos, incluidos los no OK).
        MetricasOperativas metricas = MetricasOperativas.calcular(List.of(
            registro(EstadoOperacion.NOT_FOUND, null, 100),
            registro(EstadoOperacion.TIMEOUT, null, 200),
            registro(EstadoOperacion.ERROR_PROVEEDOR, null, 300)));

        assertThat(metricas.volumenTotal()).isEqualTo(3);
        assertThat(metricas.distribucionPorEstado())
            .containsEntry(EstadoOperacion.OK, 0L)
            .containsEntry(EstadoOperacion.NOT_FOUND, 1L)
            .containsEntry(EstadoOperacion.ERROR_PROVEEDOR, 1L)
            .containsEntry(EstadoOperacion.TIMEOUT, 1L);
        assertThat(metricas.tasaCacheHit()).isZero();
        assertThat(metricas.latenciaPromedioMs()).isEqualTo(200.0);
    }

    @Test
    void R_13_conjuntoMixtoCalculaLasFormulasDecP04Exactas() {
        // 2 OK HIT_CACHE (10, 20), 1 OK FETCHED_SOAP (30), 1 NOT_FOUND (40), 1 TIMEOUT (50).
        MetricasOperativas metricas = MetricasOperativas.calcular(List.of(
            registro(EstadoOperacion.OK, OrigenDato.HIT_CACHE, 10),
            registro(EstadoOperacion.OK, OrigenDato.HIT_CACHE, 20),
            registro(EstadoOperacion.OK, OrigenDato.FETCHED_SOAP, 30),
            registro(EstadoOperacion.NOT_FOUND, null, 40),
            registro(EstadoOperacion.TIMEOUT, null, 50)));

        assertThat(metricas.volumenTotal()).isEqualTo(5);
        assertThat(metricas.distribucionPorEstado())
            .containsEntry(EstadoOperacion.OK, 3L)
            .containsEntry(EstadoOperacion.NOT_FOUND, 1L)
            .containsEntry(EstadoOperacion.ERROR_PROVEEDOR, 0L)
            .containsEntry(EstadoOperacion.TIMEOUT, 1L);
        // tasaCacheHit = 2 / (2 + 1); latenciaPromedioMs = (10+20+30+40+50) / 5 = 30.
        assertThat(metricas.tasaCacheHit()).isCloseTo(2.0 / 3.0, offset(1e-12));
        assertThat(metricas.latenciaPromedioMs()).isEqualTo(30.0);
    }

    @Test
    void R_13_laDistribucionSiempreNormalizaLasCuatroClaves() {
        // Aunque el mapa de entrada traiga solo una clave (p. ej. desde la agregación SQL).
        MetricasOperativas metricas = new MetricasOperativas(
            5, Map.of(EstadoOperacion.OK, 5L), 0.5, 10.0);

        assertThat(metricas.distribucionPorEstado()).containsOnlyKeys(EstadoOperacion.values());
        assertThat(metricas.distribucionPorEstado())
            .containsEntry(EstadoOperacion.OK, 5L)
            .containsEntry(EstadoOperacion.NOT_FOUND, 0L)
            .containsEntry(EstadoOperacion.ERROR_PROVEEDOR, 0L)
            .containsEntry(EstadoOperacion.TIMEOUT, 0L);
    }

    private static RegistroAuditoria registro(EstadoOperacion estado, OrigenDato origen, long latenciaMs) {
        return new RegistroAuditoria(
            UUID.randomUUID(), "20000000001", "test-admin",
            Instant.parse("2027-01-01T00:00:00Z"), estado, origen, latenciaMs, null);
    }
}
