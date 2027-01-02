package dev.kevin.ruc.integration;

import dev.kevin.ruc.application.port.out.DependencyUnavailableException;
import dev.kevin.ruc.domain.model.Contribuyente;
import dev.kevin.ruc.domain.model.Ruc;
import dev.kevin.ruc.infrastructure.cache.RedisCacheAdapter;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T-08 · *IT de {@link RedisCacheAdapter} con Testcontainers (redis:7.4-alpine espejando
 * infra/compose.yaml, incluido --requirepass del lab). JUnit plano: adaptador y cliente
 * crudo del test se instancian por constructor, sin Spring.
 */
@Testcontainers
@Tag("R-02")
@Tag("R-05")
class RedisCacheAdapterIT {

    /** Password de test (no es un secreto real; P-03). Espeja el --requirepass obligatorio del lab. */
    private static final String PASSWORD = "test-redis-password";
    private static final Duration CLIENT_TIMEOUT = Duration.ofMillis(500);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
        .withExposedPorts(6379)
        .withCommand("redis-server", "--requirepass", PASSWORD);

    private static RedisCacheAdapter adapter;
    private static StringRedisTemplate directo;
    private static LettuceConnectionFactory fabricaDirecta;

    @BeforeAll
    static void levantar() {
        RedisStandaloneConfiguration config = new RedisStandaloneConfiguration(
            REDIS.getHost(), REDIS.getMappedPort(6379));
        config.setPassword(RedisPassword.of(PASSWORD));
        LettuceClientConfiguration clientConfig = LettuceClientConfiguration.builder()
            .commandTimeout(CLIENT_TIMEOUT)
            .build();
        fabricaDirecta = new LettuceConnectionFactory(config, clientConfig);
        fabricaDirecta.afterPropertiesSet();
        directo = new StringRedisTemplate(fabricaDirecta);
        directo.afterPropertiesSet();
        adapter = new RedisCacheAdapter(REDIS.getHost(), REDIS.getMappedPort(6379), PASSWORD, CLIENT_TIMEOUT);
    }

    @AfterAll
    static void bajar() {
        if (adapter != null) {
            adapter.close(); // AutoCloseable (T-10): Spring infiere el destroy al apagarse.
        }
        if (fabricaDirecta != null) {
            fabricaDirecta.destroy();
        }
    }

    @Test
    void R_02_R_05_putGetDevuelveContribuyenteYLaFormaFisicaEsJsonPlano() {
        Ruc ruc = new Ruc("20000000001");
        Contribuyente contribuyente = new Contribuyente(
            "20000000001", "EMPRESA PRUEBA NORMAL SAC", "ACTIVO", "HABIDO",
            "PERSONA JURIDICA", "150101", "AV. PRUEBA 123");

        adapter.put(ruc, contribuyente, Duration.ofSeconds(60));

        Optional<Contribuyente> leido = adapter.get(ruc);
        assertThat(leido).isPresent();
        assertThat(leido.get()).isEqualTo(contribuyente);

        // Forma física (ADR-003): clave exacta taxpayer:ruc:{ruc} y JSON plano de 7 campos,
        // leído con un cliente directo del test (no a través del adaptador).
        String clave = "taxpayer:ruc:20000000001";
        assertThat(directo.hasKey(clave)).isTrue();
        String json = directo.opsForValue().get(clave);
        assertThat(json).isNotNull();
        JsonNode nodo = MAPPER.readTree(json);
        assertThat(nodo.size()).isEqualTo(7); // los 7 campos DEC-P01, sin metadatos ni extras
        assertThat(nodo.get("ruc").asString()).isEqualTo("20000000001");
        assertThat(nodo.get("razonSocial").asString()).isEqualTo("EMPRESA PRUEBA NORMAL SAC");
        assertThat(nodo.get("estadoContribuyente").asString()).isEqualTo("ACTIVO");
        assertThat(nodo.get("condicionDomicilio").asString()).isEqualTo("HABIDO");
        assertThat(nodo.get("tipoContribuyente").asString()).isEqualTo("PERSONA JURIDICA");
        assertThat(nodo.get("ubigeo").asString()).isEqualTo("150101");
        assertThat(nodo.get("direccionFiscal").asString()).isEqualTo("AV. PRUEBA 123");
    }

    @Test
    void R_05_ttlConfigurableExpiraYElTtlRealEnRedisCorresponde() {
        Ruc ruc = new Ruc("20000000007");
        Contribuyente contribuyente = new Contribuyente(
            "20000000007", "DISTRIBUIDORA ANDINA PRUEBA SRL", "ACTIVO", "HABIDO",
            "SOCIEDAD COMERCIAL DE RESP. LTDA", "150131", "JR. LOS ANDES 456");
        String clave = "taxpayer:ruc:20000000007";

        adapter.put(ruc, contribuyente, Duration.ofSeconds(5));

        // TTL real en Redis (comando TTL), leído inmediatamente tras el put.
        // H-3 (auditor, adoptado): TTL de 5 s con rango [4,5] — menos flakiness que 1–2 s
        // y caza un TTL mal puesto (p. ej. 1 s quemado) fuera de rango.
        Long ttl = directo.getExpire(clave);
        assertThat(ttl).isNotNull();
        assertThat(ttl).isBetween(4L, 5L);

        assertThat(adapter.get(ruc)).isPresent(); // vigente antes de expirar

        // Tras expirar: miss (entrada expirada = ausencia de respuesta vigente, R-05).
        Awaitility.await().atMost(Duration.ofSeconds(12)).pollInterval(Duration.ofMillis(200))
            .until(() -> adapter.get(ruc).isEmpty());
    }

    @Test
    void R_02_redisCaidoLanzaDependencyUnavailableSinFailOpen() throws IOException {
        // Puerto cerrado (el brief permite "contenedor detenido o puerto cerrado"): se evita
        // stop/start del contenedor compartido, que en este Docker Desktop deja el port-proxy
        // en "connection refused" para los tests siguientes (evidencia en el log del intento 1).
        int puertoCerrado;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoCerrado = socket.getLocalPort();
        }
        RedisCacheAdapter adapterCaido = new RedisCacheAdapter(
            "127.0.0.1", puertoCerrado, null, CLIENT_TIMEOUT);

        long inicio = System.nanoTime();
        // Sin fail-open: nunca Optional vacío ni excepción cruda de lettuce.
        assertThatThrownBy(() -> adapterCaido.get(new Ruc("20000000001")))
            .isInstanceOf(DependencyUnavailableException.class);
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(transcurridoMs).isLessThan(10_000L); // cota: timeout corto de cliente + margen
    }

    @Test
    void R_02_redisCaidoPutLanzaDependencyUnavailableSinFailOpen() throws IOException {
        // H-5 (auditor, adoptado): cierra el hueco de escritura del "sin fail-open".
        // Mismo mecanismo de puerto cerrado que el test de lectura (stop/start es frágil
        // en este Docker Desktop; evidencia en el log del intento 1).
        int puertoCerrado;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoCerrado = socket.getLocalPort();
        }
        RedisCacheAdapter adapterCaido = new RedisCacheAdapter(
            "127.0.0.1", puertoCerrado, null, CLIENT_TIMEOUT);

        long inicio = System.nanoTime();
        // Sin fail-open también al escribir: nunca excepción cruda de lettuce ni silencio.
        assertThatThrownBy(() -> adapterCaido.put(new Ruc("20000000001"),
            new Contribuyente("20000000001", "EMPRESA PRUEBA NORMAL SAC", "ACTIVO", "HABIDO",
                "PERSONA JURIDICA", "150101", "AV. PRUEBA 123"),
            Duration.ofSeconds(60)))
            .isInstanceOf(DependencyUnavailableException.class);
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(transcurridoMs).isLessThan(10_000L); // cota: timeout corto de cliente + margen
    }

    @Test
    void R_02_closeDestruyeLaFactoryYGetPutFallanInmediatoYClaro() {
        // Mini-ciclo propio (decisión del orquestador, T-10): AutoCloseable para que Spring
        // infiera el destroy al apagarse y no filtrar threads de lettuce/netty.
        RedisCacheAdapter propio = new RedisCacheAdapter(
            REDIS.getHost(), REDIS.getMappedPort(6379), PASSWORD, CLIENT_TIMEOUT);
        Ruc ruc = new Ruc("20000000008");
        Contribuyente contribuyente = new Contribuyente(
            "20000000008", "SERVICIOS LOGISTICOS PRUEBA EIRL", "ACTIVO", "HABIDO",
            "EMPRESA INDIVIDUAL DE RESP. LTDA", "040101", "CAL. COMERCIO 789");
        propio.put(ruc, contribuyente, Duration.ofSeconds(60));
        assertThat(propio.get(ruc)).isPresent(); // funciona antes de close()

        propio.close();

        long inicio = System.nanoTime();
        assertThatThrownBy(() -> propio.get(ruc))
            .isInstanceOf(DependencyUnavailableException.class);
        assertThatThrownBy(() -> propio.put(ruc, contribuyente, Duration.ofSeconds(60)))
            .isInstanceOf(DependencyUnavailableException.class);
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        // Inmediato y claro: no reusar la factory viva ni esperar timeouts de red.
        assertThat(transcurridoMs).isLessThan(3_000L);
    }

    @Test
    @Tag("R-11")
    void R_11_deleteEliminaLaClaveExactaYSoloEsa() {
        Ruc rucA = new Ruc("20000000011");
        Ruc rucB = new Ruc("20000000012");
        Contribuyente contribuyenteA = new Contribuyente(
            "20000000011", "EMPRESA A PRUEBA SAC", "ACTIVO", "HABIDO",
            "PERSONA JURIDICA", "150101", "AV. A 123");
        Contribuyente contribuyenteB = new Contribuyente(
            "20000000012", "EMPRESA B PRUEBA SAC", "ACTIVO", "HABIDO",
            "PERSONA JURIDICA", "150101", "AV. B 456");
        adapter.put(rucA, contribuyenteA, Duration.ofSeconds(60));
        adapter.put(rucB, contribuyenteB, Duration.ofSeconds(60));

        adapter.delete(rucA);

        // Forma física (ADR-003): DEL de la clave exacta taxpayer:ruc:{ruc}, solo esa.
        assertThat(directo.hasKey("taxpayer:ruc:20000000011")).isFalse();
        assertThat(directo.hasKey("taxpayer:ruc:20000000012")).isTrue();
        assertThat(adapter.get(rucA)).isEmpty();
        assertThat(adapter.get(rucB)).isPresent();
    }

    @Test
    @Tag("R-11")
    void R_11_deleteSobreClaveAusenteEsIdempotenteSinError() {
        // DEC-P03: borrar una entrada ya ausente no es error (204 idempotente en el borde).
        Ruc ausente = new Ruc("20000000013");
        assertThat(directo.hasKey("taxpayer:ruc:20000000013")).isFalse();

        adapter.delete(ausente);
        adapter.delete(ausente);

        assertThat(directo.hasKey("taxpayer:ruc:20000000013")).isFalse();
    }

    @Test
    @Tag("R-11")
    void R_11_redisCaidoDeleteLanzaDependencyUnavailableSinFailOpen() throws IOException {
        // Mismo mecanismo de puerto cerrado que los tests de get/put caído (T-08).
        int puertoCerrado;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoCerrado = socket.getLocalPort();
        }
        RedisCacheAdapter adapterCaido = new RedisCacheAdapter(
            "127.0.0.1", puertoCerrado, null, CLIENT_TIMEOUT);

        long inicio = System.nanoTime();
        // Sin fail-open también al invalidar: nunca silencio ni excepción cruda de lettuce.
        assertThatThrownBy(() -> adapterCaido.delete(new Ruc("20000000001")))
            .isInstanceOf(DependencyUnavailableException.class);
        long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
        assertThat(transcurridoMs).isLessThan(10_000L); // cota: timeout corto de cliente + margen
    }

    @Test
    void R_02_timeoutClienteConfigurableAcotaLaEsperaAnteServidorQueNoResponde() throws IOException {
        // Black hole: acepta la TCP pero nunca responde. Si el timeout de cliente estuviera
        // quemado (p. ej. 60 s), la espera se dispararía y el test fallaría por la cota.
        List<Socket> abiertos = new CopyOnWriteArrayList<>();
        try (ServerSocket blackHole = new ServerSocket(0)) {
            Thread aceptador = new Thread(() -> {
                try {
                    while (!blackHole.isClosed()) {
                        abiertos.add(blackHole.accept());
                    }
                } catch (IOException ignored) {
                    // cierre del ServerSocket
                }
            });
            aceptador.setDaemon(true);
            aceptador.start();

            RedisCacheAdapter adapterBlackHole = new RedisCacheAdapter(
                "127.0.0.1", blackHole.getLocalPort(), null, Duration.ofMillis(500));

            long inicio = System.nanoTime();
            assertThatThrownBy(() -> adapterBlackHole.get(new Ruc("20000000001")))
                .isInstanceOf(DependencyUnavailableException.class);
            long transcurridoMs = (System.nanoTime() - inicio) / 1_000_000;
            // El timeout configurable de 500 ms se aplica de verdad: ni falla instantánea
            // (>= 300 ms) ni espera quemada (< 5 s). Márgenes razonable, sin igualdades exactas.
            assertThat(transcurridoMs).isBetween(300L, 5000L);
        } finally {
            abiertos.forEach(s -> {
                try {
                    s.close();
                } catch (IOException ignored) {
                    // cierre best-effort
                }
            });
        }
    }
}
