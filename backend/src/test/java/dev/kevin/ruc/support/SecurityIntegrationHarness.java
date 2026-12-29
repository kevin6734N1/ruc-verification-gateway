package dev.kevin.ruc.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.apache.camel.spring.boot.CamelAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Arnés hermético para ejercitar la cadena de seguridad real sin infraestructura externa. */
public abstract class SecurityIntegrationHarness {

    @Autowired
    protected WebApplicationContext context;

    protected MockMvc mockMvc;

    @BeforeEach
    void createMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    /**
     * Simula el JWT ya autenticado para probar autorización, no el decoder.
     * Las authorities se declaran explícitamente porque este post-procesador no usa el converter de producción.
     */
    public static JwtRequestPostProcessor mockJwt(String... roles) {
        List<GrantedAuthority> authorities = Arrays.stream(roles)
            .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
            .toList();
        return jwt()
            .jwt(builder -> builder.subject("test-subject").claim("roles", Arrays.asList(roles)))
            .authorities(authorities);
    }

    public static ResultActions expectProblemDetail(ResultActions result, int expectedStatus) throws Exception {
        return result.andExpect(status().is(expectedStatus))
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(expectedStatus))
            .andExpect(jsonPath("$.title").isNotEmpty());
    }

    public static ResultActions expectProblemDetailWithoutToken(ResultActions result, int expectedStatus, String token)
        throws Exception {
        return expectProblemDetail(result, expectedStatus)
            .andExpect(content().string(not(containsString(token))))
            .andExpect(header().doesNotExist(HttpHeaders.AUTHORIZATION));
    }

    /** Entropy determinista y exclusivamente de test; no es una credencial desplegada. */
    public static String localSecret() {
        return UUID.nameUUIDFromBytes("T-03 local HS256 test only".getBytes(StandardCharsets.UTF_8))
            .toString()
            .replace("-", "");
    }

    /** Firma un JWT HS256 real con exp, sub opcional y el claim roles plano. */
    public static String signToken(String subject, boolean includeSubject, String... roles) throws JOSEException {
        return signToken(subject, includeSubject, "roles", true, roles);
    }

    /**
     * Variante para probar override y ausencia del claim. Si includeRoles es false, no se emite el claim.
     */
    public static String signToken(
        String subject,
        boolean includeSubject,
        String rolesClaim,
        boolean includeRoles,
        String... roles) throws JOSEException {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
            .issueTime(Date.from(Instant.parse("2026-01-01T00:00:00Z")))
            .expirationTime(Date.from(Instant.parse("2099-01-01T00:00:00Z")));
        if (includeRoles) {
            claims.claim(rolesClaim, Arrays.asList(roles));
        }
        if (includeSubject) {
            claims.subject(subject);
        }
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
        token.sign(new MACSigner(localSecret().getBytes(StandardCharsets.UTF_8)));
        return token.serialize();
    }

    /** Firma un JWT HS256 sin claim `exp` para verificar que la expiración es obligatoria. */
    public static String signTokenWithoutExp(String subject, String... roles) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .issueTime(Date.from(Instant.parse("2026-01-01T00:00:00Z")))
            .subject(subject)
            .claim("roles", Arrays.asList(roles))
            .build();
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        token.sign(new MACSigner(localSecret().getBytes(StandardCharsets.UTF_8)));
        return token.serialize();
    }

    /** Aplica la misma clave que resolvería la variable de entorno JWT_LOCAL_SECRET. */
    public static class LocalSecretInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
        private final String secret;

        public LocalSecretInitializer() {
            this(localSecret());
        }

        public LocalSecretInitializer(String secret) {
            this.secret = secret;
        }

        @Override
        public void initialize(ConfigurableApplicationContext context) {
            context.getEnvironment().getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("t03TestEnvironment", Map.of("JWT_LOCAL_SECRET", secret)));
        }
    }

    /** Arranque real de Spring para comprobar el fallo rápido del perfil local. */
    public static SpringApplicationBuilder localApplication(String secret) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(
            TestApplication.class, TestEndpoints.class, TestDecoderConfiguration.class)
            .web(WebApplicationType.SERVLET);
        if (secret != null) {
            builder.initializers(new LocalSecretInitializer(secret));
        }
        return builder;
    }

    /**
     * Configuración de slice: scan de seguridad de producción, pero los controladores se sustituyen
     * por TestEndpoints para no duplicar mappings cuando lleguen T-10/T-15/T-16/T-17.
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = {
        DataSourceAutoConfiguration.class,
        FlywayAutoConfiguration.class,
        DataRedisAutoConfiguration.class,
        CamelAutoConfiguration.class,
        ServletWebSecurityAutoConfiguration.class,
        OAuth2ResourceServerAutoConfiguration.class,
        OAuth2ResourceServerWebSecurityAutoConfiguration.class
    })
    @ComponentScan(
        basePackages = {
            "dev.kevin.ruc.infrastructure.config",
            "dev.kevin.ruc.infrastructure.rest"
        },
        excludeFilters = {
            @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = RestController.class),
            @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = Controller.class)
        })
    @EnableWebSecurity
    public static class TestApplication {
    }

    /** Decoder real para la cadena no local; cede ante cualquier decoder de producción. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class TestDecoderConfiguration {
        @Bean
        @Profile("!local")
        @ConditionalOnMissingBean(JwtDecoder.class)
        JwtDecoder testJwtDecoder() {
            SecretKeySpec key = new SecretKeySpec(localSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            return NimbusJwtDecoder.withSecretKey(key).build();
        }
    }

    @RestController
    public static class TestEndpoints {
        @GetMapping("/api/v1/taxpayers/{ruc}")
        public Map<String, String> taxpayer(@PathVariable String ruc) {
            return Map.of("ruc", ruc);
        }

        @DeleteMapping("/api/v1/taxpayers/{ruc}/cache")
        public ResponseEntity<Void> invalidate(@PathVariable String ruc) {
            return ResponseEntity.noContent().build();
        }

        @GetMapping("/api/v1/audits")
        public Map<String, Object> audits() {
            return Map.<String, Object>of("items", List.of(), "page", 0);
        }

        @GetMapping("/api/v1/stats")
        public Map<String, Object> stats() {
            return Map.<String, Object>of("volumenTotal", 0);
        }
    }
}
