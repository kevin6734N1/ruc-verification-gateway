package dev.kevin.ruc.infrastructure.config;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("R-14")
@Tag("INV-07")
class JwtSubjectValidatorTest {

    private final JwtSubjectValidator validator = new JwtSubjectValidator();

    @Test
    void R_14_INV_07_validatorAcceptsNonEmptySubjectUpTo128Characters() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWithSubject("x".repeat(128)));

        assertFalse(result.hasErrors(), () -> "sub de 128 caracteres debe ser válido: " + result.getErrors());
    }

    @Test
    void R_14_INV_07_validatorRejectsMissingSubject() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWithoutSubject());

        assertTrue(result.hasErrors(), () -> "sub ausente debe rechazarse; resultado=" + result.getErrors());
    }

    @Test
    void R_14_INV_07_validatorRejectsEmptySubject() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWithSubject(""));

        assertTrue(result.hasErrors(), () -> "sub vacío debe rechazarse; resultado=" + result.getErrors());
    }

    @Test
    void R_14_INV_07_validatorRejectsSubjectLongerThan128Characters() {
        OAuth2TokenValidatorResult result = validator.validate(jwtWithSubject("x".repeat(129)));

        assertTrue(result.hasErrors(), () -> "sub de 129 caracteres debe rechazarse; resultado=" + result.getErrors());
    }

    private static Jwt jwtWithSubject(String subject) {
        return Jwt.withTokenValue("test-token")
            .header("alg", "HS256")
            .subject(subject)
            .claim("roles", List.of("CONSUMER"))
            .build();
    }

    private static Jwt jwtWithoutSubject() {
        return Jwt.withTokenValue("test-token")
            .header("alg", "HS256")
            .claim("roles", List.of("CONSUMER"))
            .build();
    }
}
