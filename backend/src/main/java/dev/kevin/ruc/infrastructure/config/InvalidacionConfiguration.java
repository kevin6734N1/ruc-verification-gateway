package dev.kevin.ruc.infrastructure.config;

import dev.kevin.ruc.application.port.in.InvalidarCacheUseCase;
import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.application.service.InvalidarCacheService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cableado Spring de CU-02 (plan §4; T-15): el caso de uso de invalidación sobre el
 * {@link CachePort} ya existente. {@code CachePort} se declara en
 * {@link VerificacionConfiguration}, presente en todo contexto que escanee
 * {@code infrastructure.config}.
 */
@Configuration(proxyBeanMethods = false)
public class InvalidacionConfiguration {

    @Bean
    InvalidarCacheUseCase invalidarCacheUseCase(CachePort cachePort) {
        return new InvalidarCacheService(cachePort);
    }
}
