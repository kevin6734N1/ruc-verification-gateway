package dev.kevin.ruc.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Propiedades JWT externalizadas; el secreto nunca aparece en `toString`. */
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtSecurityProperties(
    @DefaultValue("roles") String rolesClaim,
    String localSecret) {

    public JwtSecurityProperties {
        if (rolesClaim == null || rolesClaim.isBlank()) {
            throw new IllegalArgumentException("app.security.jwt.roles-claim must not be blank");
        }
    }

    @Override
    public String toString() {
        return "JwtSecurityProperties[rolesClaim=" + rolesClaim + ", localSecret=<redacted>]";
    }
}
