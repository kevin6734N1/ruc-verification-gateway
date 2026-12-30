package dev.kevin.ruc.infrastructure.messaging;

import dev.kevin.ruc.application.service.EventoAuditoriaInvalidoException;
import dev.kevin.ruc.application.service.ProcesarEventoAuditoriaService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

@Component
public class AuditEventKafkaListener {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ProcesarEventoAuditoriaService service;

    public AuditEventKafkaListener(ProcesarEventoAuditoriaService service) {
        this.service = service;
    }

    @KafkaListener(
        id = "auditEventListener",
        topics = "${app.kafka.topic-events}",
        groupId = "${app.kafka.group-id:ruc-verification-audit}",
        containerFactory = "auditKafkaListenerContainerFactory",
        autoStartup = "${app.kafka.listener-auto-startup:true}")
    public void procesar(ConsumerRecord<String, byte[]> record) {
        if (record.value() == null) {
            throw new EventoAuditoriaInvalidoException("mensaje sin payload");
        }
        Map<String, Object> evento = MAPPER.readValue(record.value(),
            new TypeReference<Map<String, Object>>() {
            });
        if (evento == null) {
            throw new EventoAuditoriaInvalidoException(
                "Raíz JSON null: se esperaba un objeto de evento de auditoría");
        }
        service.procesar(evento);
    }
}
