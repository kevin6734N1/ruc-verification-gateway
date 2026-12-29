package dev.kevin.ruc.infrastructure.config;

import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.kevin.ruc.support.SecurityIntegrationHarness;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalJwtSigningScriptTest {

    @Test
    void scriptSignsVerifiableHs256TokenWithExpirySubjectAndRoles() throws Exception {
        ProcessResult result = runScript(SecurityIntegrationHarness.localSecret(), "consumer-123", "CONSUMER,ADMIN");

        assertEquals(0, result.exitCode(), result.output());
        SignedJWT token = SignedJWT.parse(result.output().trim());
        assertTrue(token.verify(new MACVerifier(SecurityIntegrationHarness.localSecret().getBytes(StandardCharsets.UTF_8))));
        JWTClaimsSet claims = token.getJWTClaimsSet();
        assertEquals("consumer-123", claims.getSubject());
        assertEquals(List.of("CONSUMER", "ADMIN"), claims.getStringListClaim("roles"));
        assertNotNull(claims.getIssueTime());
        assertNotNull(claims.getExpirationTime());
        assertTrue(claims.getExpirationTime().after(claims.getIssueTime()));
    }

    @Test
    void scriptRejectsSubjectLongerThan128Characters() throws Exception {
        ProcessResult result = runScript(SecurityIntegrationHarness.localSecret(), "x".repeat(129), "CONSUMER");

        assertNotEquals(0, result.exitCode(), result.output());
    }

    private static ProcessResult runScript(String secret, String subject, String roles) throws Exception {
        Path script = Path.of("scripts", "sign-local-jwt.mjs").toAbsolutePath();
        ProcessBuilder builder = new ProcessBuilder(
            "node", script.toString(),
            "--sub", subject,
            "--roles", roles,
            "--expires-in", "3600");
        builder.environment().put("JWT_LOCAL_SECRET", secret);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exitCode = process.waitFor();
        return new ProcessResult(exitCode, output);
    }

    private record ProcessResult(int exitCode, String output) {
    }
}
