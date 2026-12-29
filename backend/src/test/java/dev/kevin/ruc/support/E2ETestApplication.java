package dev.kevin.ruc.support;

import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

/**
 * Aplicación de test para los *IT end-to-end de T-10. Equivale a
 * {@code RucVerificationGatewayApplication} en auto-configuración, pero el component scan
 * se limita a {@code dev.kevin.ruc.infrastructure} (producción) y excluye las clases de test:
 * el scan del paquete raíz recogería {@code SecurityIntegrationHarness$TestEndpoints} y el
 * {@code @RestController} anidado de {@code ProblemDetailAdviceTest}, que mapearían rutas
 * duplicadas y romperían el arranque del contexto (patrón ya usado por C-1 con su
 * {@code TestApplication}).
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@ComponentScan(basePackages = "dev.kevin.ruc.infrastructure",
    excludeFilters = @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*Test.*"))
public class E2ETestApplication {
}
