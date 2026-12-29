package dev.kevin.ruc.infrastructure.config;

import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;

import java.util.Map;
import java.util.Optional;

/**
 * Configuración reutilizable de mensajería Kafka (ADR-004, ADR-007, T-09): tópicos
 * {@link NewTopic} y props de productor/admin. Clase plana, instanciable por constructor
 * (los tests la instancian directamente, sin Spring; T-10 la cablea como @Configuration).
 */
public class KafkaMessagingConfiguration {

    private final String topicEvents;
    private final String topicDlt;

    /**
     * @param topicEvents nombre del tópico de eventos ( {@code app.kafka.topic-events} ).
     * @param topicDlt    nombre del tópico DLT ( {@code app.kafka.topic-dlt} ).
     */
    public KafkaMessagingConfiguration(String topicEvents, String topicDlt) {
        this.topicEvents = topicEvents;
        this.topicDlt = topicDlt;
    }

    /** Tópico principal: 3 particiones, factor de replicación 1 (ADR-004). */
    public NewTopic eventsTopic() {
        return new NewTopic(topicEvents, 3, (short) 1);
    }

    /** Tópico DLT: particiones por defecto del broker (1), salvo que las fuentes digan otra cosa. */
    public NewTopic dltTopic() {
        return new NewTopic(topicDlt, Optional.empty(), Optional.empty());
    }

    /**
     * Props del productor fijadas por ADR-004: acks=all, idempotencia, linger.ms=0 y las
     * cotas max.block.ms=5000 / request.timeout.ms=2000 / delivery.timeout.ms=5000.
     * Los tipos (Integer/Boolean/String) son los que el test del contrato aserta.
     */
    public Map<String, Object> producerProps(String bootstrapServers) {
        return Map.of(
            ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
            ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
            ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
            ProducerConfig.ACKS_CONFIG, "all",
            ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,
            ProducerConfig.LINGER_MS_CONFIG, 0,
            ProducerConfig.MAX_BLOCK_MS_CONFIG, 5000,
            ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 2000,
            ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 5000);
    }

    /** Props de administración (KafkaAdmin / AdminClient). */
    public Map<String, Object> adminProps(String bootstrapServers) {
        return Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    }
}
