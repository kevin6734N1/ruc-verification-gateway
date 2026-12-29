package dev.kevin.ruc.infrastructure.config;

import dev.kevin.ruc.application.port.in.VerificarContribuyenteUseCase;
import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.application.port.out.EventPublisherPort;
import dev.kevin.ruc.application.port.out.PadronPort;
import dev.kevin.ruc.application.service.VerificarContribuyenteService;
import dev.kevin.ruc.domain.port.ClockPort;
import dev.kevin.ruc.infrastructure.cache.RedisCacheAdapter;
import dev.kevin.ruc.infrastructure.messaging.KafkaEventPublisher;
import dev.kevin.ruc.infrastructure.soap.PadronSoapAdapter;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Duration;
import java.time.Instant;

/**
 * Cableado Spring de CU-01 (plan §4; T-10): beans del caso de uso y de los adaptadores leídos
 * desde {@code application.yml} con {@code @Value}. Las firmas de los constructores son las
 * congeladas por los *IT de T-07/T-08/T-09.
 *
 * <p>Notas de ciclo de vida: {@link RedisCacheAdapter} es {@code AutoCloseable} (Spring infiere
 * el destroy al apagarse); {@link PadronSoapAdapter} es un {@code RouteBuilder} que Camel
 * Spring Boot auto-registra. El {@code KafkaAdmin} con los {@code NewTopic} se añade en el
 * slice de tópicos.</p>
 */
@Configuration(proxyBeanMethods = false)
public class VerificacionConfiguration {

    @Bean
    ClockPort clockPort() {
        // Hora de pared UTC para consultadoEn/emitidoEn; el reloj monotónico de latenciaMs es
        // System::nanoTime, inyectado en el servicio (DEC-P04).
        return Instant::now;
    }

    @Bean
    KafkaMessagingConfiguration kafkaMessagingConfiguration(
        @Value("${app.kafka.topic-events}") String topicEvents,
        @Value("${app.kafka.topic-dlt}") String topicDlt) {
        return new KafkaMessagingConfiguration(topicEvents, topicDlt);
    }

    @Bean
    CachePort cachePort(
        @Value("${spring.data.redis.host}") String host,
        @Value("${spring.data.redis.port}") int port,
        @Value("${spring.data.redis.password:}") String password,
        @Value("${spring.data.redis.timeout}") long timeoutMs) {
        return new RedisCacheAdapter(host, port, password, Duration.ofMillis(timeoutMs));
    }

    @Bean
    PadronPort padronPort(
        @Value("${app.soap.base-url}") String baseUrl,
        @Value("${app.soap.timeout-ms}") long timeoutMs) {
        // RouteBuilder: Camel Spring Boot lo auto-registra en su CamelContext.
        return new PadronSoapAdapter(baseUrl, Duration.ofMillis(timeoutMs));
    }

    @Bean
    DefaultKafkaProducerFactory<String, String> kafkaProducerFactory(
        KafkaMessagingConfiguration messaging,
        @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        // H-7 (atacante-producto): bean propio para que Spring invoque su destroy() al cerrar
        // el contexto (DefaultKafkaProducerFactory implements DisposableBean) en vez de crearla
        // inline dentro del KafkaTemplate y perder el ciclo de vida del Producer subyacente.
        return new DefaultKafkaProducerFactory<>(messaging.producerProps(bootstrapServers));
    }

    @Bean
    KafkaTemplate<String, String> kafkaTemplate(DefaultKafkaProducerFactory<String, String> producerFactory) {
        // Config de productor aprobada por ADR-004 (no la de spring.kafka.producer.* por defecto).
        return new KafkaTemplate<>(producerFactory);
    }

    @Bean
    EventPublisherPort eventPublisherPort(
        KafkaTemplate<String, String> kafkaTemplate,
        @Value("${app.kafka.topic-events}") String topicEvents,
        @Value("${app.kafka.send-timeout-ms}") long sendTimeoutMs) {
        return new KafkaEventPublisher(kafkaTemplate, topicEvents, Duration.ofMillis(sendTimeoutMs));
    }

    @Bean
    VerificarContribuyenteUseCase verificarContribuyenteUseCase(
        CachePort cachePort,
        PadronPort padronPort,
        EventPublisherPort eventPublisherPort,
        ClockPort clockPort,
        @Value("${app.cache.ttl-seconds}") long cacheTtlSeconds) {
        return new VerificarContribuyenteService(cachePort, padronPort, eventPublisherPort, clockPort,
            Duration.ofSeconds(cacheTtlSeconds), System::nanoTime);
    }

    /**
     * Crea los tópicos al arrancar con las mismas instancias {@link NewTopic} de
     * {@link KafkaMessagingConfiguration} (ADR-004). Límite declarado (orquestador): la app de
     * laboratorio arranca con el broker caído (clases B/C de los *IT); la semántica 503 sale
     * del fallo de publish, no del arranque.
     */
    @Bean
    KafkaAdmin kafkaAdmin(
        KafkaMessagingConfiguration messaging,
        @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers) {
        KafkaAdmin admin = new KafkaAdmin(messaging.adminProps(bootstrapServers));
        admin.setOperationTimeout(5);
        admin.setFatalIfBrokerNotAvailable(false);
        return admin;
    }

    @Bean
    NewTopic eventsTopic(KafkaMessagingConfiguration messaging) {
        return messaging.eventsTopic();
    }

    @Bean
    NewTopic dltTopic(KafkaMessagingConfiguration messaging) {
        return messaging.dltTopic();
    }
}
