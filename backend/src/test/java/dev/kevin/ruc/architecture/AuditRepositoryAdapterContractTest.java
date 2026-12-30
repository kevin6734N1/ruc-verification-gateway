package dev.kevin.ruc.architecture;

import dev.kevin.ruc.application.port.out.AuditRepositoryPort;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@Tag("R-08")
@Tag("R-10")
class AuditRepositoryAdapterContractTest {

    @Test
    void R_08_R_10_existeBeanAuditRepositoryPortEnPersistenceConJdbcClient() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(JdbcClient.class, () -> mock(JdbcClient.class));
            context.scan("dev.kevin.ruc.infrastructure.persistence");
            context.refresh();

            assertThat(context.getBeanProvider(AuditRepositoryPort.class).getIfAvailable())
                .as("bean AuditRepositoryPort en infrastructure/persistence construido con JdbcClient")
                .isNotNull();
        }
    }
}
