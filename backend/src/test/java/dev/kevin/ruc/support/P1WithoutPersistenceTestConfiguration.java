package dev.kevin.ruc.support;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import dev.kevin.ruc.domain.model.MetricasOperativas;
import dev.kevin.ruc.domain.model.PaginaAuditorias;
import dev.kevin.ruc.domain.model.RegistroAuditoria;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.mockito.Mockito.mock;

/**
 * Arnés para contextos P1 que excluyen DataSource/Flyway: satisface la inyección de
 * {@link JdbcClient} sin habilitar persistencia real ni cambiar el aislamiento de esos tests.
 */
@TestConfiguration(proxyBeanMethods = false)
public class P1WithoutPersistenceTestConfiguration {

    @Bean
    public JdbcClient jdbcClient() {
        return mock(JdbcClient.class);
    }

    @Bean
    @Primary
    public AuditRepositoryPort noOpAuditRepositoryPort() {
        // T-16/T-17 ampliaron el puerto con lecturas: en contextos P1 no se consultan.
        return new AuditRepositoryPort() {
            @Override
            public void save(RegistroAuditoria registro) {
            }

            @Override
            public PaginaAuditorias findPage(int page, int size) {
                throw new UnsupportedOperationException("Contexto P1 sin persistencia: no hay consultas");
            }

            @Override
            public MetricasOperativas aggregateStats() {
                throw new UnsupportedOperationException("Contexto P1 sin persistencia: no hay consultas");
            }
        };
    }
}
