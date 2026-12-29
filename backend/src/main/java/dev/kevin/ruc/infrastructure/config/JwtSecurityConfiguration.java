package dev.kevin.ruc.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/** Configuración JWT/OAuth2; las reglas HTTP permanecen en `infrastructure/rest`. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtSecurityProperties.class)
public class JwtSecurityConfiguration {

    private static final int MIN_LOCAL_SECRET_BYTES = 32;

    @Bean
    JwtGrantedAuthoritiesConverter jwtGrantedAuthoritiesConverter(JwtSecurityProperties properties) {
        JwtGrantedAuthoritiesConverter converter = new JwtGrantedAuthoritiesConverter();
        converter.setAuthoritiesClaimName(properties.rolesClaim());
        converter.setAuthorityPrefix("ROLE_");
        return converter;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter(JwtGrantedAuthoritiesConverter authoritiesConverter) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        return converter;
    }

    /** Exige claim `exp` obligatorio tanto en perfil `local` como en `ISSUER_URI` (Spring Boot 4.1 inyecta este bean). */
    @Bean
    OAuth2TokenValidator<Jwt> jwtMandatoryExpiryValidator() {
        JwtTimestampValidator validator = new JwtTimestampValidator();
        validator.setAllowEmptyExpiryClaim(false);
        return validator;
    }

    @Bean
    @Profile("local")
    JwtDecoder localJwtDecoder(
        JwtSecurityProperties properties,
        OAuth2TokenValidator<Jwt> jwtMandatoryExpiryValidator,
        JwtSubjectValidator subjectValidator) {
        String secret = properties.localSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_LOCAL_SECRET_BYTES) {
            throw new IllegalStateException("JWT_LOCAL_SECRET must contain at least 32 bytes");
        }

        // shortcut: sin Keycloak ni rotación de claves en laboratorio, activar ISSUER_URI real al desplegar Keycloak (DEC-001)
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefault(), jwtMandatoryExpiryValidator, subjectValidator));
        return decoder;
    }
}
