package dev.kevin.ruc.application.service;

import dev.kevin.ruc.application.port.in.VerificarContribuyenteUseCase;
import dev.kevin.ruc.application.port.out.CachePort;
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

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * CU-01 · VerificarContribuyenteService (plan §4; INV-01 a INV-04; DEC-P04, DEC-P08).
 *
 * <p>Orden exacto: validar RUC (rechazo sin tocar caché/padrón/broker) → iniciar
 * {@code latenciaMs} con reloj monotónico → {@code cachePort.get} → si miss,
 * {@code padronPort.consultar} → si OK, {@code cachePort.put} con el TTL configurado →
 * construir resultado + {@code EventoVerificacion} (latenciaMs termina ANTES de publish;
 * {@code emitidoEn} UTC con Z vía {@link ClockPort}) → {@code eventPublisherPort.publish}
 * esperando confirmación → devolver resultado. NOT_FOUND/ERROR_PROVEEDOR/TIMEOUT no se
 * cachean y publican evento con origen = null. Un fallo confirmado de publicación propaga
 * la excepción de infraestructura conservando la caché ya escrita (DEC-P08); Redis caído
 * propaga sin fail-open (ADR-003).</p>
 */
public class VerificarContribuyenteService implements VerificarContribuyenteUseCase {

    private final CachePort cachePort;
    private final PadronPort padronPort;
    private final EventPublisherPort eventPublisherPort;
    private final ClockPort clockPort;
    private final Duration cacheTtl;
    private final LongSupplier nanoClock;

    /**
     * @param nanoClock reloj monotónico en nanosegundos; en producción {@code System::nanoTime}
     *                  (DEC-P04). Se inyecta para que la frontera de latenciaMs sea testeable
     *                  de forma determinista; no sustituye a {@link ClockPort} (hora de pared).
     */
    public VerificarContribuyenteService(
        CachePort cachePort,
        PadronPort padronPort,
        EventPublisherPort eventPublisherPort,
        ClockPort clockPort,
        Duration cacheTtl,
        LongSupplier nanoClock) {
        this.cachePort = cachePort;
        this.padronPort = padronPort;
        this.eventPublisherPort = eventPublisherPort;
        this.clockPort = clockPort;
        this.cacheTtl = cacheTtl;
        this.nanoClock = nanoClock;
    }

    @Override
    public ResultadoVerificacion verificar(String ruc, String consultadoPor) {
        // R-01/RN-02/INV-01: el rechazo ocurre antes de tocar caché, padrón o broker.
        Ruc rucValidado = new Ruc(ruc);
        // DEC-P04: la medición inicia tras validar el RUC; consultadoEn marca ese inicio (ENT-003).
        long inicioNs = nanoClock.getAsLong();
        Instant consultadoEn = clockPort.now();

        Optional<Contribuyente> cacheado = cachePort.get(rucValidado);
        Contribuyente contribuyente;
        EstadoOperacion estado;
        OrigenDato origen;
        if (cacheado.isPresent()) {
            // R-02/RN-03: respuesta vigente reutilizada sin invocar al padrón (R-04: origen explícito).
            contribuyente = cacheado.get();
            estado = EstadoOperacion.OK;
            origen = OrigenDato.HIT_CACHE;
        } else {
            ResultadoPadron resultadoPadron = padronPort.consultar(rucValidado);
            estado = resultadoPadron.estadoOperacion();
            if (estado == EstadoOperacion.OK) {
                // R-03/R-05/RN-05: solo el resultado válido se cachea, con el TTL configurado (INV-02).
                contribuyente = resultadoPadron.contribuyente();
                cachePort.put(rucValidado, contribuyente, cacheTtl);
                origen = OrigenDato.FETCHED_SOAP;
            } else {
                // R-06/RN-06/R-15: nunca se cachea; resultado y evento van con origen = null.
                contribuyente = null;
                origen = null;
            }
        }
        return publicarYDevolver(rucValidado, consultadoPor, consultadoEn, inicioNs,
            contribuyente, estado, origen);
    }

    /**
     * Construye resultado + evento, cierra latenciaMs ANTES de publish (DEC-P04) y publica
     * esperando confirmación; si publish falla, la excepción se propaga tal cual (DEC-P08).
     */
    private ResultadoVerificacion publicarYDevolver(
        Ruc ruc, String consultadoPor, Instant consultadoEn, long inicioNs,
        Contribuyente contribuyente, EstadoOperacion estado, OrigenDato origen) {
        ResultadoVerificacion resultado = new ResultadoVerificacion(ruc.value(), contribuyente, estado, origen);
        long latenciaMs = (nanoClock.getAsLong() - inicioNs) / 1_000_000;
        EventoVerificacion evento = new EventoVerificacion(
            UUID.randomUUID(), ruc.value(), consultadoPor, consultadoEn,
            estado, origen, latenciaMs, null, clockPort.now());
        eventPublisherPort.publish(evento);
        return resultado;
    }
}
