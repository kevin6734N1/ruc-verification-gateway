package dev.kevin.ruc.infrastructure.config;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.application.service.EventoAuditoriaInvalidoException;
import dev.kevin.ruc.application.service.ProcesarEventoAuditoriaService;
import dev.kevin.ruc.domain.port.ClockPort;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.dao.DataAccessException;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerAwareRecordRecoverer;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer.HeaderNames.HeadersToAdd;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.ListenerUtils;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import tools.jackson.core.JacksonException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;

@Configuration(proxyBeanMethods = false)
@EnableKafka
public class AuditoriaKafkaConfiguration {

    @Bean
    @ConditionalOnBean(AuditRepositoryPort.class)
    ProcesarEventoAuditoriaService procesarEventoAuditoriaService(
            AuditRepositoryPort auditRepositoryPort) {
        return new ProcesarEventoAuditoriaService(auditRepositoryPort);
    }

    @Bean
    DefaultKafkaConsumerFactory<String, byte[]> auditKafkaConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
            @Value("${app.kafka.group-id:ruc-verification-audit}") String groupId) {
        Map<String, Object> props = Map.of(
            ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
            ConsumerConfig.GROUP_ID_CONFIG, groupId,
            ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false,
            ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
            ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class,
            ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class,
            ErrorHandlingDeserializer.KEY_DESERIALIZER_CLASS, StringDeserializer.class,
            ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, ByteArrayDeserializer.class);
        return new DefaultKafkaConsumerFactory<>(props);
    }

    @Bean
    DefaultKafkaProducerFactory<String, byte[]> auditDltProducerFactory(
            KafkaMessagingConfiguration messaging,
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        Map<String, Object> props = new HashMap<>(messaging.producerProps(bootstrapServers));
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        return new DefaultKafkaProducerFactory<>(props);
    }

    @Bean
    KafkaTemplate<String, byte[]> auditDltKafkaTemplate(
            @Qualifier("auditDltProducerFactory")
            DefaultKafkaProducerFactory<String, byte[]> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }

    @Bean
    ConsumerAwareRecordRecoverer auditDltRecoverer(
            @Qualifier("auditDltKafkaTemplate") KafkaTemplate<String, byte[]> dltTemplate,
            @Value("${app.kafka.topic-dlt}") String topicDlt,
            @Value("${app.kafka.send-timeout-ms}") long sendTimeoutMs,
            ClockPort clockPort,
            KafkaListenerEndpointRegistry listenerRegistry) {
        DeadLetterPublishingRecoverer delegate = new DeadLetterPublishingRecoverer(
            dltTemplate, (record, exception) -> new TopicPartition(topicDlt, 0));
        delegate.setFailIfSendResultIsError(true);
        delegate.setWaitForSendResultTimeout(Duration.ofMillis(sendTimeoutMs));
        delegate.setRetainExceptionHeader(false);
        delegate.excludeHeader(HeadersToAdd.EXCEPTION, HeadersToAdd.EX_CAUSE,
            HeadersToAdd.EX_MSG, HeadersToAdd.EX_STACKTRACE);
        delegate.addHeadersFunction((record, exception) -> {
            Throwable causa = NestedExceptionUtils.getMostSpecificCause(exception);
            String motivo = causa instanceof EventoAuditoriaInvalidoException invalido
                ? invalido.getMessage()
                : causa.getClass().getSimpleName();
            RecordHeaders headers = new RecordHeaders();
            headers.add("motivoError", motivo.getBytes(StandardCharsets.UTF_8));
            headers.add("recibidoEn",
                clockPort.now().toString().getBytes(StandardCharsets.UTF_8));
            return headers;
        });
        Executor stopExecutor = new SimpleAsyncTaskExecutor("audit-dlt-recovery-stop-");
        return (record, consumer, exception) -> {
            try {
                delegate.accept(record, consumer, exception);
            } catch (RuntimeException recoveryFailure) {
                MessageListenerContainer container = listenerRegistry.getListenerContainer(
                    "auditEventListener");
                if (container != null) {
                    stopExecutor.execute(() -> container.stopAbnormally(() -> { }));
                    try {
                        ListenerUtils.stoppableSleep(container, 10000L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                }
                throw recoveryFailure;
            }
        };
    }

    @Bean
    DefaultErrorHandler auditErrorHandler(ConsumerRecordRecoverer auditDltRecoverer) {
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(3);
        backOff.setInitialInterval(1000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(4000L);
        DefaultErrorHandler handler = new DefaultErrorHandler(auditDltRecoverer, backOff);
        handler.addRetryableExceptions(DataAccessException.class);
        handler.addNotRetryableExceptions(
            JacksonException.class,
            EventoAuditoriaInvalidoException.class,
            DeserializationException.class);
        handler.setCommitRecovered(true);
        return handler;
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, byte[]> auditKafkaListenerContainerFactory(
            DefaultKafkaConsumerFactory<String, byte[]> auditKafkaConsumerFactory,
            @Qualifier("auditErrorHandler") DefaultErrorHandler auditErrorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, byte[]> factory =
            new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(auditKafkaConsumerFactory);
        factory.setCommonErrorHandler(auditErrorHandler);
        factory.getContainerProperties().setDeliveryAttemptHeader(true);
        return factory;
    }
}
