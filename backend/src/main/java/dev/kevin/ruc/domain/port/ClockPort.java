package dev.kevin.ruc.domain.port;

import java.time.Instant;

/**
 * Reloj de pared para hora/TTL de dominio (ADR-001): permite inyectar un reloj falso
 * en tests. No mide {@code latenciaMs}: esa se mide en {@code application/service} con
 * reloj monotónico ({@code System.nanoTime()}) según DEC-P04.
 */
public interface ClockPort {

    Instant now();
}
