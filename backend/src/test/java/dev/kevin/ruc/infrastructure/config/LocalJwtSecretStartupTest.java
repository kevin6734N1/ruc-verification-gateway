package dev.kevin.ruc.infrastructure.config;

import dev.kevin.ruc.support.SecurityIntegrationHarness;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Tag("R-14")
@Tag("P-03")
class LocalJwtSecretStartupTest {

    @Test
    void R_14_P_03_localProfileFailsFastWhenJwtLocalSecretIsMissing() {
        assertLocalStartupFails(null);
    }

    @Test
    void R_14_P_03_localProfileFailsFastWhenJwtLocalSecretIsShorterThan32Bytes() {
        assertLocalStartupFails("x".repeat(31));
    }

    @Test
    void R_14_P_03_localProfileStartsWithExactly32Bytes() {
        try (ConfigurableApplicationContext context = runLocal("x".repeat(32))) {
            assertThat(context.isActive()).isTrue();
            assertThat(context.getBeanProvider(JwtDecoder.class).getIfAvailable()).isNotNull();
        }
    }

    private void assertLocalStartupFails(String secret) {
        RuntimeException e = assertThrows(RuntimeException.class, () -> {
            try (ConfigurableApplicationContext context = runLocal(secret)) {
                // Si el arranque tiene éxito, el cierre inmediato deja que assertThrows falle por ausencia de error.
            }
        });
        assertThat(e).hasStackTraceContaining("JWT_LOCAL_SECRET");
    }

    private static ConfigurableApplicationContext runLocal(String secret) {
        var application = SecurityIntegrationHarness.localApplication(secret);
        if (secret == null) {
            // Override explícito: una variable exportada en la shell no puede convertir este caso en válido.
            return application.run(
                "--server.port=0",
                "--spring.profiles.active=local",
                "--spring.main.banner-mode=off",
                "--app.security.jwt.local-secret=");
        }
        return application.run("--server.port=0", "--spring.profiles.active=local", "--spring.main.banner-mode=off");
    }
}
