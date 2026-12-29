package dev.kevin.ruc.infrastructure.config;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Valida la identidad que después se persistirá en `consultado_por` (ADR-005/ADR-006). */
@Component
public class JwtSubjectValidator implements OAuth2TokenValidator<Jwt> {

    private static final int MAX_SUBJECT_LENGTH = 128;
    private static final OAuth2Error INVALID_SUBJECT = new OAuth2Error(
        "invalid_subject",
        "The sub claim must be non-empty and contain at most 128 characters",
        null);

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        String subject = token.getSubject();
        if (subject == null || subject.isBlank() || subject.length() > MAX_SUBJECT_LENGTH) {
            return OAuth2TokenValidatorResult.failure(INVALID_SUBJECT);
        }
        return OAuth2TokenValidatorResult.success();
    }
}
