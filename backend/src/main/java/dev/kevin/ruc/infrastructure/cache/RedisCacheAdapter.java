package dev.kevin.ruc.infrastructure.cache;

import dev.kevin.ruc.application.port.out.CachePort;
import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.Ruc;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Optional;

/**
 * Adaptador de caché Redis (ADR-003, T-08; R-02, R-05). Implementa {@link CachePort} con
 * {@code StringRedisTemplate} y JSON plano de {@link Contribuyente} bajo la clave
 * {@code taxpayer:ruc:{ruc}}. Ante caída de Redis lanza
 * {@link dev.kevin.ruc.application.port.out.DependencyUnavailableException} (sin fail-open).
 * Implementa {@link AutoCloseable}: {@link #close()} destruye la factory interna para el
 * ciclo de vida del bean (T-10).
 */
public class RedisCacheAdapter implements CachePort, AutoCloseable {

    private static final String KEY_PREFIX = "taxpayer:ruc:";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final LettuceConnectionFactory factory;
    private final StringRedisTemplate template;
    private volatile boolean closed;

    /**
     * @param host     host de Redis ( {@code spring.data.redis.host} ).
     * @param port     puerto de Redis ( {@code spring.data.redis.port} ).
     * @param password password de Redis ( {@code spring.data.redis.password} ); null o vacío = sin auth.
     * @param timeout  timeout corto de cliente, conexión y comando incluidas
     *                 ( {@code spring.data.redis.timeout}, REDIS_TIMEOUT_MS=300 por defecto).
     */
    public RedisCacheAdapter(String host, int port, String password, Duration timeout) {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(host, port);
        if (password != null && !password.isEmpty()) {
            config.setPassword(RedisPassword.of(password));
        }
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
            .commandTimeout(timeout)
            .build();
        LettuceConnectionFactory factory = new LettuceConnectionFactory(config, clientConfig);
        factory.afterPropertiesSet();
        this.factory = factory;
        this.template = new StringRedisTemplate(factory);
        this.template.afterPropertiesSet();
    }

    /**
     * Destruye la {@link LettuceConnectionFactory} interna: Spring infiere este destroy al
     * apagarse (AutoCloseable) y no se filtran threads de lettuce/netty. Tras el cierre,
     * get/put fallan de forma inmediata y clara en vez de reusar la factory viva.
     */
    @Override
    public void close() {
        closed = true;
        factory.destroy();
    }

    private void asegurarAbierta() {
        if (closed) {
            throw new DependencyUnavailableException("Caché Redis cerrada: el adaptador ya fue cerrado", null);
        }
    }

    @Override
    public Optional<Contribuyente> get(Ruc ruc) {
        asegurarAbierta();
        try {
            String json = template.opsForValue().get(KEY_PREFIX + ruc.value());
            return json == null ? Optional.empty() : Optional.of(MAPPER.readValue(json, Contribuyente.class));
        } catch (DataAccessException e) {
            // Sin fail-open: Redis caído se traduce a DependencyUnavailableException (→ 503 en T-10),
            // nunca Optional vacío ni excepción cruda de lettuce. Un JSON corrupto (JacksonException,
            // que no es DataAccessException) no se disfraza de caída de dependencia.
            throw new DependencyUnavailableException("Redis no disponible al leer la caché", e);
        }
    }

    @Override
    public void delete(Ruc ruc) {
        asegurarAbierta();
        try {
            // DEL de la clave exacta (ADR-003). Idempotente: 0 o 1 claves borradas, sin error
            // (DEC-P03); el borde responde 204 en ambos casos (CU-02).
            template.delete(KEY_PREFIX + ruc.value());
        } catch (DataAccessException e) {
            // Sin fail-open también al invalidar: Redis caído se traduce a
            // DependencyUnavailableException (→ 503), nunca un 204 fingido (ADR-003).
            throw new DependencyUnavailableException("Redis no disponible al invalidar la caché", e);
        }
    }

    @Override
    public void put(Ruc ruc, Contribuyente contribuyente, Duration ttl) {
        asegurarAbierta();
        try {
            template.opsForValue().set(KEY_PREFIX + ruc.value(), MAPPER.writeValueAsString(contribuyente), ttl);
        } catch (DataAccessException e) {
            // Sin fail-open también al escribir: el error de escritura no se traga ni se
            // convierte en silence; se propaga como fallo de infraestructura (H-5).
            throw new DependencyUnavailableException("Redis no disponible al escribir en la caché", e);
        }
    }
}
