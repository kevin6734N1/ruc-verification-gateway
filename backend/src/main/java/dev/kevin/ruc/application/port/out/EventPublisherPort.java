package dev.kevin.ruc.application.port.out;

import dev.kevin.ruc.domain.model.EventoVerificacion;

/**
 * Puerto de publicación de eventos (ADR-004, R-07). {@code publish} espera la confirmación
 * del broker antes de retornar; ante un fallo confirmado lanza
 * {@link DependencyUnavailableException} (→ 503 ProblemDetail, DEC-P08).
 */
public interface EventPublisherPort {

    void publish(EventoVerificacion evento);
}
