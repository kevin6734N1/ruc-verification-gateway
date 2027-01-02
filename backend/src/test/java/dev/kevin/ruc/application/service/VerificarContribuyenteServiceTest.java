package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.application.port.out.EventPublisherPort;
import dev.kevin.ruc.application.port.out.PadronPort;
import dev.kevin.ruc.application.port.out.ResultadoPadron;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.EstadoOperacion;
import dev.kevin.ruc.domain.model.EventoVerificacion;
import dev.kevin.ruc.domain.model.OrigenDato;
import dev.kevin.ruc.domain.model.ResultadoVerificacion;
import dev.kevin.ruc.domain.model.Ruc;
import dev.kevin.ruc.domain.port.ClockPort;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-06 · CU-01 con dobles en memoria (sin Spring). Cubre los 6 escenarios de negocio de
 * la fila T-06 de tasks.md más la frontera exacta de latenciaMs (DEC-P04) y emitidoEn UTC Z.
 * Los contadores de llamadas de los dobles afirman invariantes explícitos (RN-02, RN-03,
 * RN-06, DEC-P08): "no invocar al padrón" / "no tocar caché ni broker" ES el contrato.
 */
@Tag("CU-01")
class VerificarContribuyenteServiceTest {

    private static final String RUC = "20000000001";
    private static final String CONSUMIDOR = "consumidor-1";
    private static final Contribuyente CONTRIBUYENTE = new Contribuyente(
        RUC, "ACME SAC", "ACTIVO", "HABIDO", "PERSONA JURIDICA", "150101", "AV PRIMERO 123");
    private static final Instant T0 = Instant.parse("2026-12-29T10:15:30Z");
    private static final Duration TTL_60S = Duration.ofSeconds(60);

    private final AtomicLong nano = new AtomicLong();
    private final CacheFalso cache = new CacheFalso(nano);
    private final PadronFalso padron = new PadronFalso(nano);
    private final PublicadorFalso publicador = new PublicadorFalso(nano);

    // 1 · HIT_CACHE sin invocar al padrón (R-02, RN-03, R-04).
    @Test
    void R_02_hitCacheNoInvocaPadronYDevuelveOkConOrigenHitCacheConEvento() {
        cache.entradas.put(new Ruc(RUC), CONTRIBUYENTE);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        ResultadoVerificacion resultado = service.verificar(RUC, CONSUMIDOR);

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        assertThat(resultado.origen()).isEqualTo(OrigenDato.HIT_CACHE);
        assertThat(resultado.contribuyente()).isEqualTo(CONTRIBUYENTE);
        assertThat(padron.llamadas).isZero();
        assertThat(cache.putLlamadas).isZero();
        assertThat(publicador.publicados).hasSize(1);
        EventoVerificacion evento = publicador.publicados.get(0);
        assertThat(evento.estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        assertThat(evento.origen()).isEqualTo(OrigenDato.HIT_CACHE);
        assertThat(evento.ruc()).isEqualTo(RUC);
        assertThat(evento.consultadoPor()).isEqualTo(CONSUMIDOR);
        assertThat(evento.contenido()).isNull();
        assertThat(evento.eventId()).isNotNull();
    }

    // 2 · Miss + padrón OK → FETCHED_SOAP con put TTL 60s y evento (R-03, R-05, RN-05).
    @Test
    void R_03_R_05_missYPadronOkCacheaConTtl60sYDevuelveFetchedSoapConEvento() {
        padron.respuesta = new ResultadoPadron(EstadoOperacion.OK, CONTRIBUYENTE);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        ResultadoVerificacion resultado = service.verificar(RUC, CONSUMIDOR);

        assertThat(padron.llamadas).isEqualTo(1);
        assertThat(cache.putLlamadas).isEqualTo(1);
        assertThat(cache.ultimoTtl).isEqualTo(TTL_60S);
        assertThat(cache.entradas.get(new Ruc(RUC))).isEqualTo(CONTRIBUYENTE);
        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        assertThat(resultado.origen()).isEqualTo(OrigenDato.FETCHED_SOAP);
        assertThat(resultado.contribuyente()).isEqualTo(CONTRIBUYENTE);
        assertThat(publicador.publicados).hasSize(1);
        assertThat(publicador.publicados.get(0).estadoOperacion()).isEqualTo(EstadoOperacion.OK);
        assertThat(publicador.publicados.get(0).origen()).isEqualTo(OrigenDato.FETCHED_SOAP);
    }

    // 3 · RUC inválido → rechazo sin tocar caché, padrón ni broker (R-01, RN-02, INV-01).
    @Test
    void R_01_rucInvalidoSeRechazaSinTocarCachePadronNiBroker() {
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        assertThatThrownBy(() -> service.verificar("123", CONSUMIDOR))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.verificar("2000000000A", CONSUMIDOR))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(cache.getLlamadas).isZero();
        assertThat(cache.putLlamadas).isZero();
        assertThat(padron.llamadas).isZero();
        assertThat(publicador.intentos).isEmpty();
    }

    // 4a · NOT_FOUND → sin caché y evento con origen = null (R-15, DEC-P03, RN-06).
    @Test
    void R_15_notFoundNoSeCacheaYPublicaEventoConOrigenNull() {
        padron.respuesta = new ResultadoPadron(EstadoOperacion.NOT_FOUND, null);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        ResultadoVerificacion resultado = service.verificar(RUC, CONSUMIDOR);

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.NOT_FOUND);
        assertThat(resultado.origen()).isNull();
        assertThat(resultado.contribuyente()).isNull();
        assertThat(cache.putLlamadas).isZero();
        assertThat(cache.entradas).isEmpty();
        assertThat(publicador.publicados).hasSize(1);
        EventoVerificacion evento = publicador.publicados.get(0);
        assertThat(evento.estadoOperacion()).isEqualTo(EstadoOperacion.NOT_FOUND);
        assertThat(evento.origen()).isNull();
        assertThat(evento.contenido()).isNull();
    }

    // 4b · ERROR_PROVEEDOR → sin caché y evento con origen = null (R-06, RN-06).
    @Test
    void R_06_errorProveedorNoSeCacheaYPublicaEventoConOrigenNull() {
        padron.respuesta = new ResultadoPadron(EstadoOperacion.ERROR_PROVEEDOR, null);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        ResultadoVerificacion resultado = service.verificar(RUC, CONSUMIDOR);

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(resultado.origen()).isNull();
        assertThat(cache.putLlamadas).isZero();
        assertThat(cache.entradas).isEmpty();
        assertThat(publicador.publicados).hasSize(1);
        EventoVerificacion evento = publicador.publicados.get(0);
        assertThat(evento.estadoOperacion()).isEqualTo(EstadoOperacion.ERROR_PROVEEDOR);
        assertThat(evento.origen()).isNull();
        assertThat(evento.contenido()).isNull();
    }

    // 4c · TIMEOUT → sin caché y evento con origen = null (R-06, RN-06).
    @Test
    void R_06_timeoutNoSeCacheaYPublicaEventoConOrigenNull() {
        padron.respuesta = new ResultadoPadron(EstadoOperacion.TIMEOUT, null);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        ResultadoVerificacion resultado = service.verificar(RUC, CONSUMIDOR);

        assertThat(resultado.estadoOperacion()).isEqualTo(EstadoOperacion.TIMEOUT);
        assertThat(resultado.origen()).isNull();
        assertThat(cache.putLlamadas).isZero();
        assertThat(cache.entradas).isEmpty();
        assertThat(publicador.publicados).hasSize(1);
        EventoVerificacion evento = publicador.publicados.get(0);
        assertThat(evento.estadoOperacion()).isEqualTo(EstadoOperacion.TIMEOUT);
        assertThat(evento.origen()).isNull();
        assertThat(evento.contenido()).isNull();
    }

    // 5 · Fallo confirmado de publicación → propaga excepción de infraestructura conservando
    //     la caché válida; el reintento responde HIT_CACHE con eventId nuevo (R-07, DEC-P08).
    @Test
    void R_07_falloConfirmadoPublicacionPropagaErrorConservaCacheYReintentoEsHitCacheConEventIdNuevo() {
        padron.respuesta = new ResultadoPadron(EstadoOperacion.OK, CONTRIBUYENTE);
        publicador.fallaConfirmada = true;
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        assertThatThrownBy(() -> service.verificar(RUC, CONSUMIDOR))
            .isInstanceOf(DependencyUnavailableException.class);

        // put ocurrió antes de publish y no se revierte (DEC-P08).
        assertThat(cache.putLlamadas).isEqualTo(1);
        assertThat(cache.entradas.get(new Ruc(RUC))).isEqualTo(CONTRIBUYENTE);
        assertThat(publicador.publicados).isEmpty();

        publicador.fallaConfirmada = false;
        ResultadoVerificacion reintento = service.verificar(RUC, CONSUMIDOR);

        assertThat(reintento.origen()).isEqualTo(OrigenDato.HIT_CACHE);
        assertThat(padron.llamadas).isEqualTo(1);
        assertThat(publicador.intentos).hasSize(2);
        assertThat(publicador.publicados).hasSize(1);
        assertThat(publicador.intentos.get(0).eventId())
            .isNotEqualTo(publicador.intentos.get(1).eventId());
        assertThat(publicador.publicados.get(0).origen()).isEqualTo(OrigenDato.HIT_CACHE);
    }

    // 6 · Redis no disponible → propaga excepción de infraestructura, sin fail-open (ADR-003, R-16).
    @Test
    void R_16_redisNoDisponiblePropagaExcepcionSinFailOpenNiEvento() {
        cache.caido = true;
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        assertThatThrownBy(() -> service.verificar(RUC, CONSUMIDOR))
            .isInstanceOf(DependencyUnavailableException.class);

        assertThat(padron.llamadas).isZero();
        assertThat(cache.putLlamadas).isZero();
        assertThat(publicador.intentos).isEmpty();
    }

    // Frontera DEC-P04 (camino miss): latenciaMs incluye caché + padrón + put y termina
    // ANTES de publish. Tiempos exactos gracias al reloj monotónico inyectado.
    @Test
    void R_07_latenciaMsEnMissIncluyeCachePadronYPutYTerminaAntesDePublish() {
        cache.avanceGetNs = 2_000_000L;       // 2 ms de caché (miss)
        padron.avanceNs = 1_200_000_000L;     // 1200 ms de padrón
        cache.avancePutNs = 1_000_000L;       // 1 ms de put
        publicador.avanceNs = 5_000_000_000L; // 5000 ms de publish: DEBEN quedar fuera
        padron.respuesta = new ResultadoPadron(EstadoOperacion.OK, CONTRIBUYENTE);
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        service.verificar(RUC, CONSUMIDOR);

        assertThat(publicador.publicados).hasSize(1);
        assertThat(publicador.publicados.get(0).latenciaMs()).isEqualTo(1203L);
    }

    // Frontera DEC-P04 (camino HIT_CACHE, el camino caliente de RNF-01).
    @Test
    void R_07_latenciaMsEnHitCacheTerminaAntesDePublish() {
        cache.entradas.put(new Ruc(RUC), CONTRIBUYENTE);
        cache.avanceGetNs = 2_000_000L;       // 2 ms de caché (hit)
        publicador.avanceNs = 5_000_000_000L; // 5000 ms de publish: DEBEN quedar fuera
        VerificarContribuyenteService service = nuevoService(new RelojFalso(T0, Duration.ZERO));

        service.verificar(RUC, CONSUMIDOR);

        assertThat(publicador.publicados).hasSize(1);
        assertThat(publicador.publicados.get(0).latenciaMs()).isEqualTo(2L);
    }

    // emitidoEn UTC con Z vía ClockPort; consultadoEn marca el inicio de la medición (ENT-003).
    @Test
    void R_07_eventoConEmitidoEnUtcZ_yConsultadoEnAlInicioDeLaMedicion() {
        cache.entradas.put(new Ruc(RUC), CONTRIBUYENTE);
        RelojFalso relojQueAvanza = new RelojFalso(T0, Duration.ofSeconds(1));
        VerificarContribuyenteService service = nuevoService(relojQueAvanza);

        service.verificar(RUC, CONSUMIDOR);

        assertThat(publicador.publicados).hasSize(1);
        EventoVerificacion evento = publicador.publicados.get(0);
        assertThat(evento.consultadoEn()).isEqualTo(T0);
        assertThat(evento.emitidoEn()).isEqualTo(T0.plusSeconds(1));
        assertThat(evento.emitidoEn().toString()).endsWith("Z");
    }

    private VerificarContribuyenteService nuevoService(RelojFalso reloj) {
        return new VerificarContribuyenteService(
            cache, padron, publicador, reloj, TTL_60S, nano::get);
    }

    /** Caché en memoria; puede simular caída de Redis y avanzar el reloj monotónico. */
    private static final class CacheFalso implements CachePort {
        final Map<Ruc, Contribuyente> entradas = new HashMap<>();
        private final AtomicLong nano;
        long avanceGetNs;
        long avancePutNs;
        int getLlamadas;
        int putLlamadas;
        Duration ultimoTtl;
        boolean caido;

        CacheFalso(AtomicLong nano) {
            this.nano = nano;
        }

        @Override
        public Optional<Contribuyente> get(Ruc ruc) {
            getLlamadas++;
            nano.addAndGet(avanceGetNs);
            if (caido) {
                throw new DependencyUnavailableException(new IllegalStateException("fake: Redis no disponible"));
            }
            return Optional.ofNullable(entradas.get(ruc));
        }

        @Override
        public void put(Ruc ruc, Contribuyente contribuyente, Duration ttl) {
            putLlamadas++;
            nano.addAndGet(avancePutNs);
            ultimoTtl = ttl;
            entradas.put(ruc, contribuyente);
        }

        @Override
        public void delete(Ruc ruc) {
            // T-15 añadió delete a CachePort; CU-01 nunca lo invoca (sin cambios de comportamiento).
            throw new UnsupportedOperationException("CU-01 no invalida caché");
        }
    }

    /** Padrón en memoria con respuesta enlatada (stub) y contador de llamadas. */
    private static final class PadronFalso implements PadronPort {
        private final AtomicLong nano;
        long avanceNs;
        int llamadas;
        ResultadoPadron respuesta;

        PadronFalso(AtomicLong nano) {
            this.nano = nano;
        }

        @Override
        public ResultadoPadron consultar(Ruc ruc) {
            llamadas++;
            nano.addAndGet(avanceNs);
            return respuesta;
        }
    }

    /** Broker en memoria: registra intentos y publicados; puede fallar de forma confirmada. */
    private static final class PublicadorFalso implements EventPublisherPort {
        private final AtomicLong nano;
        long avanceNs;
        final List<EventoVerificacion> intentos = new ArrayList<>();
        final List<EventoVerificacion> publicados = new ArrayList<>();
        boolean fallaConfirmada;

        PublicadorFalso(AtomicLong nano) {
            this.nano = nano;
        }

        @Override
        public void publish(EventoVerificacion evento) {
            intentos.add(evento);
            nano.addAndGet(avanceNs);
            if (fallaConfirmada) {
                throw new DependencyUnavailableException(new IllegalStateException("fake: fallo confirmado del broker"));
            }
            publicados.add(evento);
        }
    }

    /** Reloj de pared falso: devuelve el instante actual y luego avanza un paso fijo. */
    private static final class RelojFalso implements ClockPort {
        private Instant actual;
        private final Duration paso;

        RelojFalso(Instant inicial, Duration paso) {
            this.actual = inicial;
            this.paso = paso;
        }

        @Override
        public Instant now() {
            Instant resultado = actual;
            actual = actual.plus(paso);
            return resultado;
        }
    }
}
