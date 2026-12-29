# ruc-verification-gateway — Backend

Servicio **Java 25 LTS + Spring Boot 4.1.3** que implementa el Gateway de Verificación de Terceros por RUC ([SPEC 001](../docs/04-spec/001-verificacion-terceros/spec.md) · [PLAN 001](../docs/04-spec/001-verificacion-terceros/plan.md)).

> **Estado actual (`C-1` cerrada · `T-01`–`T-04`):** esqueleto Maven, regla ArchUnit (`P-01`), seguridad JWT/OAuth2 en el borde (`ADR-006`), `ProblemDetailAdvice` (`503`/`500`), perfil `local` `HS256` con script de firma y migración Flyway `V1` (`ADR-005`) verificados. Los casos de uso y controladores de negocio (`P1`–`P4`) se implementan a partir de `T-05` ([TASKS 001](../docs/04-spec/001-verificacion-terceros/tasks.md)).

## Requisitos previos

- **OpenJDK 25 LTS** (`JAVA_HOME` apuntando a JDK 25; el proyecto incluye Maven Wrapper `mvnw` / `mvnw.cmd`).
- **Docker Desktop** abierto para ejecutar pruebas de integración `*IT` con Testcontainers.
- **Node.js** (solo para firmar tokens locales con `scripts/sign-local-jwt.mjs`).
- Pila de laboratorio levantada en Linux Mint (Opción A) o Windows (Opción B) desde `infra/` para ejecución manual o JMeter ([ADR-007](../docs/03-arquitectura/adr/ADR-007-topologia-homelab-docker.md)).

## Estructura

```text
backend/
├── .mvn/wrapper/                  Configuración del Maven Wrapper
├── scripts/
│   └── sign-local-jwt.mjs         Emisor externo de JWT HS256 para perfil local
├── src/
│   ├── main/
│   │   ├── java/dev/kevin/ruc/
│   │   │   ├── RucVerificationGatewayApplication.java
│   │   │   ├── domain/
│   │   │   │   ├── model/         Entidades, value objects y métricas puras (desde T-05)
│   │   │   │   └── port/          ClockPort (ADR-001)
│   │   │   ├── application/
│   │   │   │   ├── port/in/       Puertos de entrada consumidos por REST/Kafka
│   │   │   │   ├── port/out/      CachePort, PadronPort, EventPublisherPort, AuditRepositoryPort, DependencyUnavailableException
│   │   │   │   └── service/       Casos de uso CU-01..CU-05
│   │   │   └── infrastructure/
│   │   │       ├── config/        JwtSecurityConfiguration, JwtSecurityProperties, JwtSubjectValidator
│   │   │       ├── rest/          SecurityConfig, EntryPoint/DeniedHandler, ProblemDetailAdvice
│   │   │       ├── soap/          Adaptador Apache Camel getDatosPrincipales (T-07)
│   │   │       ├── cache/         RedisCacheAdapter (T-08)
│   │   │       ├── messaging/     Productor y consumidor Spring Kafka + DLT (T-09, T-14)
│   │   │       └── persistence/   Repositorio PostgreSQL con JdbcClient (T-12)
│   │   └── resources/
│   │       ├── application.yml          Propiedades externalizadas por entorno
│   │       ├── application-local.yml    Perfil local HS256 (loopback 127.0.0.1)
│   │       └── db/migration/
│   │           └── V1__create_registro_auditoria.sql
│   └── test/java/dev/kevin/ruc/
│       ├── architecture/          CleanArchitectureTest (ArchUnit · P-01)
│       ├── infrastructure/        Tests de seguridad, JWT, advice y script local
│       ├── integration/           Tests *IT con Testcontainers (Failsafe)
│       └── support/               SecurityIntegrationHarness
├── pom.xml
└── mvnw / mvnw.cmd
```

## Variables de entorno

Las credenciales, secretos e IPs reales **nunca se versionan** (`P-03`).

| Variable | Por defecto (`application.yml`) | Finalidad |
| :--- | :--- | :--- |
| `SERVER_PORT` | `8080` | Puerto HTTP del gateway (`application-local.yml` enlaza `127.0.0.1`) |
| `REDIS_HOST` / `REDIS_PORT` | `127.0.0.1` / `6379` | Host y puerto de Redis (`<ip-mint>` en Opción A) |
| `REDIS_PASSWORD` | *(vacío)* | Contraseña de Redis (`--requirepass`, `ADR-003`) |
| `REDIS_TIMEOUT_MS` | `300` | Timeout de cliente Redis en ms |
| `DB_URL` | `jdbc:postgresql://127.0.0.1:5432/ruc_gateway` | URL JDBC de PostgreSQL (`<ip-mint>` en Opción A) |
| `DB_USER` / `DB_PASSWORD` | *(vacío)* | Credenciales de PostgreSQL (`ADR-005`) |
| `FLYWAY_ENABLED` | `true` | Habilita o deshabilita Flyway al arrancar |
| `KAFKA_BOOTSTRAP_SERVERS` | `127.0.0.1:9092` | Broker Kafka KRaft (`<ip-mint>:9092` en Opción A) |
| `KAFKA_TOPIC_EVENTS` | `ruc.verification.events` | Tópico principal de auditoría (`3` particiones, `ADR-004`) |
| `KAFKA_TOPIC_DLT` | `ruc.verification.events.dlt` | Tópico de descarte (DLT) |
| `KAFKA_SEND_TIMEOUT_MS` | `5500` | Espera aplicativa del `CompletableFuture` del productor |
| `SOAP_BASE_URL` | `http://127.0.0.1:8081` | URL base del padrón SOAP / WireMock (`http://<ip-mint>:8081`) |
| `SOAP_TIMEOUT_MS` | `3000` | Presupuesto total de invocación SOAP (`ADR-002`, `RNF-02`) |
| `CACHE_TTL_SECONDS` | `60` | TTL de entradas válidas en Redis (`DEC-P05`) |
| `JWT_ROLES_CLAIM` | `roles` | Claim plano de roles en el JWT (`ADR-006`) |
| `JWT_LOCAL_SECRET` | *(sin default)* | Secreto `HS256` obligatorio en perfil `local` (`>= 32` bytes; fallo rápido) |
| `ISSUER_URI` | *(vacío)* | Emisor OIDC para la fase Keycloak (`DEC-001`; incompatible con perfil `local`) |

## Comandos

Ejecutar desde `backend/` (en Linux/macOS usar `./mvnw`):

| Comando | Qué hace |
| :--- | :--- |
| `.\mvnw.cmd test` | Compila y ejecuta pruebas unitarias (`*Test.java`) y ArchUnit sin Docker (Surefire) |
| `.\mvnw.cmd verify` | Ejecuta `*Test.java` + pruebas de integración (`*IT.java`) con Testcontainers (Failsafe) |
| `.\mvnw.cmd test -Dtest=CleanArchitectureTest` | Valida únicamente las reglas de arquitectura limpia (`P-01`) |
| `.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local` | Arranca el gateway en perfil `local` (requiere variables de entorno y `JWT_LOCAL_SECRET`) |
| `node scripts/sign-local-jwt.mjs --sub <id> --roles CONSUMER --expires-in 3600` | Firma un JWT `HS256` local leyendo `JWT_LOCAL_SECRET` del entorno |

## Arquitectura: Clean Architecture (3 anillos)

Toda dependencia apunta hacia adentro (`domain` ← `application` ← `infrastructure`), verificada automáticamente por [`CleanArchitectureTest`](src/test/java/dev/kevin/ruc/architecture/CleanArchitectureTest.java) (`P-01`, `ADR-001`):

| Anillo | Paquete | Regla verificada por ArchUnit |
| :--- | :--- | :--- |
| Dominio | `dev.kevin.ruc.domain..` | Solo puede depender de `java..` y `domain..` (lista blanca; prohíbe `application`, `infrastructure`, Jackson 2/3 y cualquier framework) |
| Aplicación | `dev.kevin.ruc.application..` | Solo depende de `domain..`, `application..` y JDK; prohíbe `infrastructure..` y frameworks |
| Infraestructura | `dev.kevin.ruc.infrastructure..` | Adaptadores de entrada/salida (REST, Camel SOAP, Redis, Spring Kafka, PostgreSQL `JdbcClient`); sin reglas de negocio |

## Seguridad JWT / OAuth2 (`ADR-006`)

- **Modo:** OAuth2 Resource Server `STATELESS`, CSRF deshabilitado, sin Spring Boot Actuator.
- **Autorización por endpoint (sin jerarquía entre roles):**
  - `GET /api/v1/taxpayers/{ruc}` → `ROLE_CONSUMER`
  - `DELETE /api/v1/taxpayers/{ruc}/cache` → `ROLE_ADMIN`
  - `GET /api/v1/audits` y `GET /api/v1/stats` → `ROLE_ADMIN`
  - Resto de rutas → `anyRequest().denyAll()` (*fail-closed*: `403` autenticado, `401` anónimo).
- **Validadores de token:** `JwtSubjectValidator` (`sub` no vacío `<= 128` caracteres) y `jwtMandatoryExpiryValidator` (`exp` obligatorio) aplican tanto en el perfil `local` (`HS256`) como automáticamente en el `JwtDecoder` de `ISSUER_URI` (Spring Boot 4.1).
- **Swagger / OpenAPI:** `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` solo se habilitan en perfil `local` (enlazado a `127.0.0.1`); fuera de `local` se deniegan.
- **Errores HTTP:** respuestas en `application/problem+json` (`401`/`403` en `SecurityFilterChain`; `503` y `500` genéricos en `ProblemDetailAdvice`) sin reflejar tokens, SQL ni stacktraces (`P-03`).

## Base de datos y migraciones (`ADR-005`)

- **Flyway `12.4.0`** es el único dueño del esquema (`src/main/resources/db/migration/`).
- Acceso mediante `JdbcClient` (sin JPA/Hibernate) sobre la tabla append-only `registro_auditoria` (PK `event_id`, `CHECK` por columna, índice `idx_registro_auditoria_paginado` y trigger `BEFORE UPDATE OR DELETE`).
- Las pruebas de migración (`RegistroAuditoriaMigrationIT`) corren contra un contenedor efímero `postgres:16-alpine` vía Testcontainers en `.\mvnw.cmd verify`.

## Problemas frecuentes

| Síntoma | Solución |
| :--- | :--- |
| `.\mvnw.cmd -version` muestra Java 21 en lugar de 25 | Apuntar `JAVA_HOME` al JDK 25 (Eclipse Adoptium) y reabrir la terminal |
| Arranque falla en perfil `local`: `JWT_LOCAL_SECRET must contain at least 32 bytes` | Exportar `JWT_LOCAL_SECRET` con al menos 32 bytes UTF-8 en la sesión |
| `.\mvnw.cmd verify` falla en Testcontainers | Abrir Docker Desktop antes de ejecutar los `*IT` |
| `LocalJwtSigningScriptTest` falla al ejecutar `node` | Verificar que `node` está disponible en el `PATH` |
