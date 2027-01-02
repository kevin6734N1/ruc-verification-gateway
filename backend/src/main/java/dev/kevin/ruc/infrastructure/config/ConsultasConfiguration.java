package dev.kevin.ruc.infrastructure.config;

import dev.kevin.ruc.application.port.in.ConsultarAuditoriasUseCase;
import dev.kevin.ruc.application.port.in.ConsultarMetricasUseCase;
import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.application.service.ConsultarAuditoriasService;
import dev.kevin.ruc.application.service.ConsultarMetricasService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cableado Spring de CU-03/CU-04 (plan §4; T-16/T-17): los casos de uso de consulta sobre
 * {@link AuditRepositoryPort}. {@code @ConditionalOnBean} replica el patrón de
 * {@link AuditoriaKafkaConfiguration}: en slices sin persistencia (p. ej. el arnés de
 * seguridad de T-03, que escanea {@code infrastructure.config} pero no
 * {@code infrastructure.persistence}) los beans no se crean y el contexto arranca igual.
 */
@Configuration(proxyBeanMethods = false)
public class ConsultasConfiguration {

    @Bean
    @ConditionalOnBean(AuditRepositoryPort.class)
    ConsultarAuditoriasUseCase consultarAuditoriasUseCase(AuditRepositoryPort auditRepositoryPort) {
        return new ConsultarAuditoriasService(auditRepositoryPort);
    }

    @Bean
    @ConditionalOnBean(AuditRepositoryPort.class)
    ConsultarMetricasUseCase consultarMetricasUseCase(AuditRepositoryPort auditRepositoryPort) {
        return new ConsultarMetricasService(auditRepositoryPort);
    }
}
