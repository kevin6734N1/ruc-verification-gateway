package dev.kevin.ruc.infrastructure.messaging;

import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.application.port.out.EventPublisherPort;
import dev.kevin.ruc.domain.model.EventoVerificacion;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Productor Kafka síncrono (ADR-004, T-09; R-07, R-16). Implementa {@link EventPublisherPort}:
 * publica el JSON ENT-004 con clave {@code eventId} en el tópico de eventos, espera la
 * confirmación del {@code Future} con la espera aplicativa configurable y envuelve cualquier
 * fallo confirmado en {@link dev.kevin.ruc.application.port.out.DependencyUnavailableException}
 * (T-10 lo traduce a 503). No espera a ningún consumer (RNF-04).
 *
 * <p>shortcut: sin Outbox transaccional ni reconciliación de timeouts inciertos en publicación,
 * escalar a Outbox antes de producción (DEC-P08)</p>
 */
public class KafkaEventPublisher implements EventPublisherPort {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String topic;
    private final Duration sendTimeout;

    /**
     * @param kafkaTemplate template con la config de productor aprobada por ADR-004.
     * @param topic         tópico de eventos ( {@code app.kafka.topic-events} ).
     * @param sendTimeout   espera aplicativa de la confirmación del Future
     *                      ( {@code app.kafka.send-timeout-ms}, KAFKA_SEND_TIMEOUT_MS=5500 por defecto).
     */
    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate, String topic, Duration sendTimeout) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.sendTimeout = sendTimeout;
    }

    @Override
    public void publish(EventoVerificacion evento) {
        // Payload ENT-004 plano (plan §5): Instants vía Instant.toString() (ISO-8601 UTC con Z)
        // y contenido = null explícito en el cable (MVP). Clave = eventId (ADR-004).
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", evento.eventId().toString());
        payload.put("ruc", evento.ruc());
        payload.put("consultadoPor", evento.consultadoPor());
        payload.put("consultadoEn", evento.consultadoEn().toString());
        payload.put("estadoOperacion", evento.estadoOperacion().name());
        payload.put("origen", evento.origen() == null ? null : evento.origen().name());
        payload.put("latenciaMs", evento.latenciaMs());
        payload.put("contenido", evento.contenido());
        payload.put("emitidoEn", evento.emitidoEn().toString());

        try {
            // Se espera la confirmación del broker con la espera aplicativa configurable
            // (app.kafka.send-timeout-ms), sin esperar a ningún consumer (RNF-04).
            kafkaTemplate.send(topic, evento.eventId().toString(), MAPPER.writeValueAsString(payload))
                .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DependencyUnavailableException(
                "Interrumpido esperando la confirmación de publicación en Kafka", e);
        } catch (Exception e) {
            // Fallo confirmado de publicación: se propaga como fallo de infraestructura
            // (T-10 lo traduce a 503); no se traga ni se reintenta (ADR-004, DEC-P08).
            throw new DependencyUnavailableException(
                "Kafka no disponible al publicar el evento de verificación", e);
        }
    }
}
