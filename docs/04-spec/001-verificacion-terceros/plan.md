# PLAN — `001` · Verificación de terceros · cómo se construye

> **Qué es:** el CÓMO técnico de [SPEC 001](spec.md) (`v1.1`). Se redacta contra el estado real del repositorio (`e01f69c`), donde aún no existe código fuente de aplicación.
> **Gobernanza y actualización:** plan **aprobado** por Kevin el `2026-12-28`, alineado con la constitución, las fuentes aprobadas y los **ADR-001–ADR-007 aprobados**. Si este plan difiere de esas fuentes o de los ADR aplicables, manda la fuente correspondiente. Habilita el desglose en [TASKS 001](tasks.md) y su implementación ordenada.

## 1. Resumen

| Campo | Valor |
| :--- | :--- |
| Feature | `001 · Verificación de terceros` |
| Spec de referencia | [`docs/04-spec/001-verificacion-terceros/spec.md`](spec.md) · `v1.1` · `b4604e5` |
| Estado | `aprobado · 2026-12-28` |
| Aprobación | Kevin · 2026-12-28 |
| Dueño técnico | Kevin |
| Rama / HEAD de partida | `main · e01f69c` — si al arrancar implementación ya existe código no contemplado en `backend/` o `infra/`, se detiene |

Se construirá un servicio backend único (`backend/`) con **Arquitectura Limpia (Clean Architecture)**, caché Cache-Aside, adaptación SOAP/XML → JSON con **Apache Camel**, publicación síncrona previa al retorno HTTP de eventos de verificación y consumo asíncrono idempotente con reintentos de persistencia y DLT (`DEC-P07`) hacia un historial inmutable (`R-01`–`R-19`). Se descartan explícitamente del MVP: **`frontend/`** (y pruebas E2E con Playwright), Keycloak (`DEC-001`), Outbox transaccional (`DEC-P08`), filtros u ordenaciones dinámicas en auditorías (`DEC-P05`), borrado automático del historial (`RN-12`) y métricas/SLOs de producción. `RNF-01` sí es un criterio local del MVP y queda pendiente de medición con JMeter (§7).

## 2. Contraste con el código actual

Estado verificado en `main · e01f69c`: el repositorio solo contiene documentación (`docs/`), el PDF fuente `F-001` y el validador documental (`scripts/validate-docs.cjs`). No existen `pom.xml`, `build.gradle`, `src/`, migraciones, `Dockerfile` ni `compose.yaml`. Entorno registrado en `ADR-001`/`ADR-007`: OpenJDK `25.0.5.1 LTS` (Temurin), Apache Maven `3.9.16`, Node `v26.12.1` y Docker Desktop en Windows; infraestructura en Linux Mint con Docker `29.1.3` y Compose `2.40.3`.

| Requisito | Qué exige la spec (cita) | Qué hace hoy el código | Veredicto |
| :--- | :--- | :--- | :--- |
| `R-01` | Validación exacta de 11 dígitos; orden distinto en `CU-01` y `CU-02` (`RN-01`, `RN-02`, `DEC-P02`) | No existe código | `nuevo` |
| `R-02` | Reutilización de respuesta vigente sin llamar al padrón y `< 50 ms` local (`RNF-01`, `DEC-P05`) | No existe código | `nuevo` |
| `R-03` | Consulta al padrón con timeout `3s` y normalización `DEC-P01` (`RF-02`, `RF-04`, `DEC-P05`) | No existe código | `nuevo` |
| `R-04` | Origen explícito `HIT_CACHE` o `FETCHED_SOAP` (`RN-11`) | No existe código | `nuevo` |
| `R-05` | Caché solo para respuestas válidas con TTL `60s` configurable (`RN-05`, `DEC-P05`) | No existe código | `nuevo` |
| `R-06` | Fallo/timeout/XML inesperado nunca en caché; error `DEC-P06` y evento fallido (`RN-06`, `RN-07`) | No existe código | `nuevo` |
| `R-07` | Publicación previa con `eventId` único y `latenciaMs` (`DEC-P04`, `DEC-P08`) | No existe código | `nuevo` |
| `R-08` | Persistencia asíncrona e idempotente por `eventId` (`RN-08`, `RNF-04`) | No existe código | `nuevo` |
| `R-09` | Mensaje corrupto/ilegible aislado en DLT sin bloquear otros (`RN-09`) | No existe código | `nuevo` |
| `R-10` | Historial inmutable y sin borrado automático (`RN-12`, `DEC-P05`) | No existe código | `nuevo` |
| `R-11` | Invalidación manual por RUC, idempotente `204` (`RN-10`, `DEC-P03`) | No existe código | `nuevo` |
| `R-12` | Historial paginado `{ items, page, size, totalElements, totalPages }` sin filtros (`DEC-P05`) | No existe código | `nuevo` |
| `R-13` | Métricas sobre todo el histórico según fórmulas y frontera `latenciaMs` (`DEC-P04`) | No existe código | `nuevo` |
| `R-14` | JWT / OAuth2 y roles `CONSUMER`/`ADMIN` en los 4 endpoints (`DEC-001`, `DEC-P02`, `RNF-03`) | No existe código | `nuevo` |
| `R-15` | RUC inexistente → `404 NOT_FOUND`, sin caché y con evento `NOT_FOUND` (`DEC-P03`, `DEC-P06`) | No existe código | `nuevo` |
| `R-16` | Estados `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`; `503` sin `estadoOperacion` (`DEC-P06`, `DEC-P08`) | No existe código | `nuevo` |
| `R-17` | 1 intento inicial + 3 reintentos (`1s`, `2s`, `4s`; 4 intentos totales) ante fallo de persistencia y desvío a DLT (`DEC-P07`) | No existe código | `nuevo` |
| `R-18` | Acceso al padrón centralizado únicamente por el gateway (`RN-16`) | No existe código | `nuevo` |
| `R-19` | Adaptación SOAP/XML encapsulada fuera del dominio (`P-01`, `RNF-05`) | No existe código | `nuevo` |

No hay contradicciones entre `spec.md` y código existente porque aún no existe implementación.

## 3. Decisión técnica (referenciada a los ADR)

* **Stack y versiones (ADR-001–ADR-007 aprobados):**
  * Lenguaje y runtime: **Java 25 LTS** (verificado en entorno: Temurin `25.0.5.1 LTS`); **Java 21 LTS** solo como respaldo si una dependencia específica lo exigiera (`ADR-001`).
  * Framework y web: **Spring Boot 4.1.3**, REST, `ProblemDetail` RFC 9457, Spring Security OAuth2 Resource Server, Spring Validation (`ADR-001`).
  * Adaptación SOAP: **Apache Camel 4.22.3 LTS** (`camel-spring-boot-starter`, **Opción A seleccionada** en [`ADR-002`](../../03-arquitectura/adr/ADR-002-adaptacion-soap.md)).
  * Coordenadas Maven: `groupId=dev.kevin.ruc`, `artifactId=ruc-verification-gateway`; paquete base `dev.kevin.ruc` (`ADR-001`).
  * Caché temporal: Redis (TTL configurable, borrado por clave exacta, [`ADR-003`](../../03-arquitectura/adr/ADR-003-cache-redis.md)).
  * Mensajería y DLT: **Spring Kafka** sobre Apache Kafka en modo KRaft (sin ZooKeeper), un tópico principal y un tópico DLT; **Apache Camel queda limitado a SOAP/XML** ([`ADR-004`](../../03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md), aprobado).
  * Persistencia: PostgreSQL con **`JdbcClient`** y **Flyway `12.4.0`** (`spring-boot-starter-flyway` + `flyway-database-postgresql`), tabla `registro_auditoria` con clave primaria `event_id` ([`ADR-005`](../../03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md), aprobado).
  * Contrato API: OpenAPI 3 (Springdoc).
  * Pruebas: **JUnit 5** (unitarias), **Testcontainers** sobre Docker Desktop en Windows (integración aislada con PostgreSQL, Redis y Kafka, `ADR-001`/`ADR-007`), **ArchUnit** (regla `P-01`), **JMeter** (concurrencia y carga en `backend/perf/` contra el homelab Compose en Linux Mint, `ADR-007`) y WireMock para escenarios SOAP (`~1.2s`, `> 3s`, `404`, error, XML roto y campo obligatorio ausente). **Playwright** queda diferido para pruebas E2E cuando exista `frontend/`.
* **Patrón elegido:** **Arquitectura Limpia (Clean Architecture)** con tres anillos pragmáticos (`domain` → `application` → `infrastructure`, con puertos de salida en `application/port/out/`, de entrada en `application/port/in/` y `ClockPort` conservado en `domain/port/` por ahora según `ADR-001`) dentro de un **único proyecto Maven** en `backend/`, vigilados por ArchUnit (`P-01`). No se crea `domain/service/` en este MVP. Flujo `CU-01`: Cache-Aside + publicación previa síncrona al broker con confirmación (`DEC-P08`) + consumidor asíncrono idempotente (`RNF-04`).
* **Alternativas descartadas:**
  * *Multi-módulo Maven para MVP:* agrega POMs y fricción de build sin beneficio real mientras exista un solo desplegable (ArchUnit protege los límites en test).
  * *Outbox transaccional en MVP:* descartado explícitamente en `DEC-P08`; queda como evolución de producción.
  * *Keycloak y `frontend/` en el MVP:* diferidos (`DEC-001` y alcance actual); la integración JWT se valida con `ISSUER_URI` en fase Keycloak, `mockJwt()` en tests y perfil `local` `HS256` vía `JWT_LOCAL_SECRET` (`ADR-006`).
  * *Caché en memoria local (Caffeine/`ConcurrentHashMap`):* en un solo nodo MVP sería **más simple y más rápida** para `RNF-01`; se selecciona Redis por objetivos reales de laboratorio (practicar Redis con TTL/invalidación real, observar concurrencia en JMeter y preparar el diseño para futuras réplicas, además de alinearse con la sugerencia de `F-001 p.3 §6`).
  * *`@Cacheable` sobre el caso de uso:* filtra Spring al núcleo (`P-01`), introduce riesgo de autoinvocación por proxy y oculta el orden explícito `put` → `publish` → conservar caché ante `503` (`DEC-P08`).
  * *Cachear errores o `NOT_FOUND`:* prohibido por `RN-06` y `DEC-P03`.
* **ADR en `docs/03-arquitectura/adr/` (ADR-001–ADR-007 aprobados):**
  1. [`ADR-001`](../../03-arquitectura/adr/ADR-001-stack-y-estructura-modular.md) — Stack base, coordenadas Maven, Clean Architecture, Testcontainers en Windows y estructura `backend/` · `frontend/` (fuera MVP) · `docs/` · **aprobado 2026-12-27 · enmendado 2026-12-28**.
  2. [`ADR-002`](../../03-arquitectura/adr/ADR-002-adaptacion-soap.md) — Adaptación SOAP/XML (`getDatosPrincipales`): **Opción A (Apache Camel) seleccionada**, siete campos obligatorios, timeout total de `3s` y sin reintentos SOAP · **aprobado 2026-12-27**.
  3. [`ADR-003`](../../03-arquitectura/adr/ADR-003-cache-redis.md) — Caché temporal con Redis (puertos según `ADR-001`, `RedisCacheAdapter` en `infrastructure/cache/`) · **aprobado 2026-12-27**.
  4. [`ADR-004`](../../03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md) — Mensajería Spring Kafka, acks/timeouts, DLT (`DEC-P07`) y timeout incierto (`DEC-P08`) · **aprobado 2026-12-28**.
  5. [`ADR-005`](../../03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md) — Persistencia PostgreSQL (`JdbcClient`, Flyway `12.4.0`, esquema `V1` sin `contenido`/`emitido_en`, inmutabilidad operativa y métricas) · **aprobado 2026-12-27**.
  6. [`ADR-006`](../../03-arquitectura/adr/ADR-006-seguridad-jwt-oauth2.md) — Seguridad JWT / OAuth2 (matchers exactos, `anyRequest().denyAll()`, `roles` plano, `OAuth2TokenValidator` para `sub`, Swagger solo en `local` sin Actuator, `mockJwt()` + perfil `local` `HS256`) · **aprobado 2026-12-27 · enmendado 2026-12-28**.
  7. [`ADR-007`](../../03-arquitectura/adr/ADR-007-topologia-homelab-docker.md) — Topología híbrida Windows (`16 GB RAM`) + Linux Mint (`12 GB RAM`) por Ethernet directo, contingencia local en Windows reutilizando `infra/compose.yaml`, puertos enlazados a `${INFRA_HOST}` y Testcontainers en Windows · **aprobado 2026-12-28**.
* **Restricciones heredadas:** `P-01`–`P-06`, `DEC-001`–`DEC-004`, `DEC-007`, `DEC-P01`–`DEC-P08`. Los valores numéricos (`60s`, `3s`, `?page=0&size=20` máx. `100`, `< 50 ms`) son parámetros de laboratorio (`DEC-P05`).

## 4. Dónde vive el dominio

El paquete raíz es **`dev.kevin.ruc`** (ruta `dev/kevin/ruc`; en las tablas se abrevia como `<paquete-base>`) y las coordenadas Maven son `dev.kevin.ruc:ruc-verification-gateway` (`ADR-001`). La raíz del servicio vive en **`backend/`** (`frontend/` queda fuera de este MVP y la documentación permanece en **`docs/`**). Los límites entre los tres anillos de Clean Architecture son obligatorios desde este plan:

| Capa / anillo | Ruta propuesta | Qué vive aquí | Puede importar | Prohibido importar |
| :--- | :--- | :--- | :--- | :--- |
| Dominio | `backend/src/main/java/<paquete-base>/domain/` (`model/`, `port/`) | `model/`: value objects (`Ruc`), entidades/records (`Contribuyente`, `ResultadoVerificacion`, `EventoVerificacion`, `RegistroAuditoria`, `MetricasOperativas`), enums (`EstadoOperacion`, `OrigenDato`), cálculo puro de métricas (`DEC-P04`). `port/`: `ClockPort`, conservado por ahora para reglas de hora/TTL y tests con reloj falso (`ADR-001`); no se crea `domain/service/` en este MVP | Solo JDK (`java.*`) y `domain` | `org.springframework..`, `org.apache.camel..`, `org.apache.kafka..`, `io.lettuce..`, `redis.clients..`, `jakarta.persistence..`, `java.sql..`, `java.net.http..`, `javax.xml..`, Jackson |
| Aplicación | `backend/src/main/java/<paquete-base>/application/` (`port/in`, `port/out`, `service`) | Puertos de salida: `CachePort`, `PadronPort`, `EventPublisherPort`, `AuditRepositoryPort` (`port/out/`); puertos de entrada que consumen los controladores (`port/in/`). Casos de uso: `VerificarContribuyenteService` (`CU-01`, medición de `latenciaMs` con reloj monotónico, orquestación Cache-Aside + publicación), `InvalidarCacheService` (`CU-02`), `ConsultarAuditoriasService` (`CU-03`), `ConsultarMetricasService` (`CU-04`), `ProcesarEventoAuditoriaService` (`CU-05`, lógica de idempotencia) | `domain` (`model/` y `port/`, incluido `ClockPort` si se usa) y `application` | `infrastructure`, detalles de HTTP, SOAP/XML, Camel, Redis, Kafka, JDBC/JPA, Spring Security |
| Infraestructura | `backend/src/main/java/<paquete-base>/infrastructure/` | Adaptadores de entrada (controladores REST, `SecurityFilterChain`, `@RestControllerAdvice` con `ProblemDetail`, `@KafkaListener` con DLT y reintentos) y de salida (adaptador **Apache Camel** `getDatosPrincipales` en `soap/`, `RedisCacheAdapter` en `cache/`, productor Kafka en `messaging/`, repositorio PostgreSQL en `persistence/`, configuración/DI en `config/`) | `domain`, `application`, frameworks y SDKs | No puede contener reglas de negocio (`RN-*`) ni duplicar el cálculo de métricas o validación RUC |

* **Regla verificable (`P-01`, `RNF-05`):** test ArchUnit que falle el build si alguna clase en `..domain..` importa Spring, Camel, Kafka, clientes Redis, JDBC/JPA, HTTP o XML; y si alguna clase en `..application..` importa `..infrastructure..`.
* **Dónde se protege cada invariante:**
  * `INV-01` → `domain/Ruc` (solo 11 caracteres ASCII `0-9`, sin espacios ni signos) + `VerificarContribuyenteService` (rechaza antes de llamar puertos) + `SecurityFilterChain` (en `CU-02` autentica/autoriza antes de llegar al controlador/validador).
  * `INV-02` → `VerificarContribuyenteService`: solo invoca `cachePort.put(ruc, contribuyente, ttl)` cuando `estadoOperacion == OK`; nunca en `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`.
  * `INV-03` → tipo/record de respuesta `OK` exige `origen` no nulo (`HIT_CACHE` | `FETCHED_SOAP`).
  * `INV-04` → `VerificarContribuyenteService` genera `eventId` (UUID) al preparar el evento, mide `latenciaMs` con reloj monotónico (`System.nanoTime()` convertido a ms), invoca `eventPublisherPort.publish(evento)` y solo retorna resultado si la publicación confirma; si falla de forma confirmada, lanza excepción traducida a `503 ProblemDetail` sin crear `estadoOperacion`. `ClockPort`, si se usa para hora/TTL, no sustituye ese reloj monotónico.
  * `INV-05` → consumidor `CU-05` desacoplado de `CU-01` + `INSERT ... ON CONFLICT (event_id) DO NOTHING` en repositorio PostgreSQL + ausencia de métodos/endpoints `UPDATE`/`DELETE` sobre auditoría.
  * `INV-06` → listener Spring Kafka con `ErrorHandlingDeserializer` y validación explícita: mensajes corruptos o esquema inválido van directo a DLT sin reintentos (`RN-09`); los fallos de persistencia tienen 1 intento inicial + 3 reintentos (`1s`, `2s`, `4s`; 4 intentos totales) antes de DLT con `motivoError` (`DEC-P07`).
  * `INV-07` → `SecurityFilterChain` con `hasRole("CONSUMER")` en `GET /api/v1/taxpayers/{ruc}`, `hasRole("ADMIN")` en `DELETE /api/v1/taxpayers/{ruc}/cache`, `GET /api/v1/audits` y `GET /api/v1/stats`, y `anyRequest().denyAll()` (rechaza `401`/`403` con `ProblemDetail` vía `AuthenticationEntryPoint`/`AccessDeniedHandler` y valida `sub` no vacío `<= 128` vía `OAuth2TokenValidator` antes de entrar al controlador; sin Actuator; Swagger solo en perfil `local`, `ADR-006`).
  * `INV-08` → solo el adaptador SOAP de `infrastructure` conoce la URL del padrón, su XML y su namespace; `domain` y controladores no importan clientes externos.
  * `INV-09` → cálculo de `tasaCacheHit`, `latenciaPromedioMs`, `distribucionPorEstado` y `volumenTotal` en `domain` (o consulta SQL agregada verificada contra la misma especificación pura en tests, usando Java Streams/Lambdas sobre la muestra o `FILTER (WHERE ...)` exacto); excluye rechazos sin evento.

## 5. Modelo de datos y contratos

### Endpoints REST (contrato físico fiel a `RF-02`, `RF-05`, `RF-09`, `RF-10`, `DEC-P01`–`DEC-P08`)

| Capacidad | Endpoint y rol | Respuesta éxito | Errores (`ProblemDetail`) | Compatibilidad |
| :--- | :--- | :--- | :--- | :--- |
| `CU-01` (`R-01`–`R-07`, `R-14`–`R-16`, `R-18`, `R-19`) | `GET /api/v1/taxpayers/{ruc}` · rol `CONSUMER` | `200 OK`: `{ ruc, razonSocial, estadoContribuyente, condicionDomicilio, tipoContribuyente, ubigeo, direccionFiscal, origen, estadoOperacion: "OK" }` | `401`/`403` (auth), `400` (RUC inválido, cero caché/SOAP/evento), `404` (`estadoOperacion: "NOT_FOUND"`), `502` (`estadoOperacion: "ERROR_PROVEEDOR"`), `504` (`estadoOperacion: "TIMEOUT"`), `503` (Redis no disponible o fallo confirmado de publicación; **sin** `estadoOperacion`; `ADR-003`, `DEC-P08`) | Nuevo (v1) |
| `CU-02` (`R-01`, `R-11`, `R-14`) | `DELETE /api/v1/taxpayers/{ruc}/cache` · rol `ADMIN` | `204 No Content` (exista o no la clave, `DEC-P03`) | `401`/`403` (**antes** de validar RUC), `400` (RUC inválido), `503` (Redis no disponible; no responde `204`; `ADR-003`) | Nuevo (v1) |
| `CU-03` (`R-10`, `R-12`, `R-14`) | `GET /api/v1/audits?page=0&size=20` · rol `ADMIN` (`size` máx. `100`) | `200 OK`: `{ items, page, size, totalElements, totalPages }` (`DEC-P05`) | `401`/`403`, `400` (`page < 0`, `size < 1` o `size > 100`, tipo inválido), `503` (PostgreSQL no disponible; cierre de `ADR-005`) | Nuevo (v1) |
| `CU-04` (`R-13`, `R-14`) | `GET /api/v1/stats` · rol `ADMIN` | `200 OK`: `{ volumenTotal, distribucionPorEstado, tasaCacheHit, latenciaPromedioMs }` (`DEC-P04`) | `401`/`403`, `503` (PostgreSQL no disponible; cierre de `ADR-005`) | Nuevo (v1) |

* **Caída de PostgreSQL:** `CU-03` y `CU-04` responden `503 ProblemDetail` con detalle genérico, sin exponer SQL ni datos de conexión. Esto no cambia `CU-01`, que no espera la persistencia histórica; en `CU-05` se aplican los reintentos y el DLT de `ADR-004`/`ADR-005`.
* **Orden exacto de `latenciaMs` (`DEC-P04`):** inicia justo tras superar auth y validación de RUC en `CU-01`; termina justo cuando resultado y `EventoVerificacion` están construidos, **antes** de `eventPublisherPort.publish(...)`. `RNF-01` (`< 50 ms` local en `HIT_CACHE`) se mide aparte como tiempo HTTP total de extremo a extremo.
* **Orden determinista en `GET /api/v1/audits` (`ADR-005`):** no expone parámetros de orden ni filtros (`DEC-P05`). Usa `ORDER BY persistido_en DESC, event_id DESC` (asumiendo el riesgo conocido de desplazamiento con `OFFSET` ante inserciones concurrentes aceptado en `ADR-005`).
* **Campos de cada elemento de `items` en `CU-03`:** `{ eventId, ruc, consultadoPor, consultadoEn, estadoOperacion, origen, latenciaMs, persistidoEn }` (sin exponer XML crudo).

### Adaptación SOAP mock (`DEC-P01`, `R-03`, `R-06`, `R-19`)

* Operación `getDatosPrincipales` (namespace `http://service.consultaruc.registro.servicio2.sunat.gob.pe`), con **presupuesto total de `<= 3s` para la invocación completa, incluida conexión y lectura**, configurable vía `SOAP_TIMEOUT_MS=3000` (`DEC-P05`, `RNF-02`).
* Mapeo en adaptador: `ddp_numruc` → `ruc`, `ddp_nombre` → `razonSocial`, `desc_estado` → `estadoContribuyente`, `desc_flag22` → `condicionDomicilio`, `desc_tpoemp` → `tipoContribuyente`, `ddp_ubigeo` → `ubigeo`, `desc_tipvia` + `ddp_nomvia` → `direccionFiscal` (ignorar otros `ddp_*`).
* **Campos obligatorios para `OK`:** `ruc`, `razonSocial`, `estadoContribuyente`, `condicionDomicilio`, `tipoContribuyente`, `ubigeo` y `direccionFiscal`. Cualquier ausencia produce `ERROR_PROVEEDOR` (`502`) y no se cachea (`ADR-002`, `RN-05`, `RN-06`, `DEC-P06`).
* Clasificación de salida:
  * Datos válidos con los siete campos obligatorios → `OK` (cacheable con TTL `60s`).
  * Respuesta SOAP de no encontrado → `NOT_FOUND` (no cacheable).
  * Timeout que supera el presupuesto total de `3s` → `TIMEOUT` (no cacheable).
  * HTTP 5xx, SOAP Fault, XML mal estructurado o cualquier campo obligatorio ausente → `ERROR_PROVEEDOR` (no cacheable).
* **Reintentos SOAP/Camel:** ninguno en el MVP; una sola tentativa, sin `redelivery` ni reintentos automáticos (`ADR-002`). Cualquier cambio futuro exige revisar el ADR y el presupuesto total de `3s` (`RNF-02`, `DEC-P05`).

### Caché temporal (Redis, `ENT-002`, `EST-01`)

* Clave: `taxpayer:ruc:{ruc}` (11 dígitos validados).
* Valor: JSON de `Contribuyente` (`ENT-001`) — nunca guarda errores, `NOT_FOUND` ni metadatos de respuesta.
* Expiración: TTL configurable vía propiedad (`60s` por defecto, `DEC-P05`).
* Invalidación (`CU-02`): `DEL taxpayer:ruc:{ruc}`; si devuelve `0` o `1`, responde `204 No Content`.
* Conservación en fallo de publicación (`DEC-P08`): `put(...)` ocurre antes de `publish(...)` y **no** se revierte si falla el broker.

### Mensajería asíncrona (Kafka, `ENT-004`, `ENT-007`, `EST-02`)

* Tópicos: `ruc.verification.events` (`KAFKA_TOPIC_EVENTS`, principal, **3 particiones para laboratorio**) y `ruc.verification.events.dlt` (`KAFKA_TOPIC_DLT`, descarte aislado).
* Clave de partición: `eventId` (UUID), con reparto por hash y sin garantía de orden por RUC; la idempotencia sigue apoyándose en `event_id` (`RN-08`).
* Prueba de reparto y consumo:
  * JMeter solo genera llamadas HTTP a `CU-01` con RUCs mockeados; **no es el consumer de Kafka**.
  * El consumer es `@KafkaListener`/`CU-05` del gateway, dentro de un *consumer group* de auditoría. Como máximo 3 consumers del mismo grupo pueden estar activos con 3 particiones; se pueden usar 3 hilos del listener o 3 instancias, y una cuarta instancia queda idle.
  * Al usar `eventId` como clave, los RUCs mockeados no garantizan una partición por RUC: la prueba observa el reparto real por hash, la persistencia y la idempotencia.
* Payload JSON `ENT-004`: `{ eventId, ruc, consultadoPor, consultadoEn, estadoOperacion, origen, latenciaMs, contenido, emitidoEn }`.
  * `contenido` es opcional y nullable: el productor lo emite como `null` en `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR` y `TIMEOUT` durante el MVP, sin subesquemas por estado. `CU-05` acepta su ausencia o `null` y no lo envía a DLT por ese motivo; no se persiste en `V1` (`ADR-005`).
  * `emitidoEn` es obligatorio en el payload y debe usar formato ISO-8601 UTC con sufijo `Z`. `CU-05` valida su presencia y formato antes de persistir; su ausencia o un formato inválido es una violación de contrato no reintentable hacia `.dlt`. No se persiste en `V1` (`ADR-005`).
  * `origen` sigue la regla de mapeo `estadoOperacion ↔ origen` de §5 · Esquema físico: obligatorio en `OK` y `null` en los otros estados; su valor `null` en un estado no `OK` no convierte el evento en corrupto.
* Publicador (`CU-01`): `acks=all`, `enable.idempotence=true`, `linger.ms=0`, `max.block.ms=5000`, `request.timeout.ms=2000`, `delivery.timeout.ms=5000` y espera aplicativa del `Future` `KAFKA_SEND_TIMEOUT_MS=5500`. Son cotas distintas y no forman una única cota HTTP total. Un fallo confirmado se traduce a `503 ProblemDetail`; no espera a `CU-05` (`RNF-04`, `DEC-P08`).
* Consumidor (`CU-05`):
  * Deserialización defensiva con `ErrorHandlingDeserializer` y validación explícita del esquema: bytes corruptos, JSON inválido, campos obligatorios ausentes o violaciones de contrato/dominio —incluida una combinación `estadoOperacion ↔ origen` inválida (`OK` con `origen = null`, o `TIMEOUT` con `origen = FETCHED_SOAP`) y `emitidoEn` ausente o inválido— deben clasificarse como **no reintentables** y enviarse directo a `.dlt` con `motivoError` y `mensajeOriginal`, sin pasar por los reintentos de persistencia ni bloquear la partición (`RN-09`, `ENT-007`).
  * Idempotencia: `INSERT ... ON CONFLICT (event_id) DO NOTHING`; duplicado se descarta silenciosamente (`RN-08`).
  * Reinicio: si PostgreSQL confirma el insert y después falla el commit del offset, Kafka reentrega y la PK `event_id` evita un segundo registro; el offset se confirma solo después de persistir, detectar duplicado o publicar en DLT.
  * Fallo de persistencia: **1 intento inicial + 3 reintentos** (4 intentos totales) con espera exponencial `1s`, `2s`, `4s` (`DEC-P07`); agotados, envío a `.dlt` con `motivoError` y `recibidoEn`.

### Esquema físico (PostgreSQL, `ENT-005`, `ADR-005` aprobado)

Migración inicial `V1` con Flyway (`12.4.0` vía `spring-boot-starter-flyway` + `flyway-database-postgresql`) y acceso mediante `JdbcClient` (`ADR-005`; proyecto verde, sin datos previos ni backfill):

* Tabla `registro_auditoria` (8 campos de `ENT-005`; `contenido` y `emitido_en` se omiten en `V1` y no se persisten; sus contratos en `ENT-004` están cerrados en §5):
  * `event_id` `UUID PRIMARY KEY` (unicidad física de `RN-08`).
  * `ruc` `CHAR(11) NOT NULL` (`CHECK (ruc ~ '^[0-9]{11}$')`).
  * `consultado_por` `VARCHAR(128) NOT NULL` (claim `sub` del JWT).
  * `consultado_en` `TIMESTAMPTZ NOT NULL`.
  * `estado_operacion` `VARCHAR(32) NOT NULL` (`CHECK` sobre `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`).
  * `origen` `VARCHAR(32) NULL` (`CHECK` sobre `HIT_CACHE`, `FETCHED_SOAP` o `NULL`).
  * `latencia_ms` `BIGINT NOT NULL CHECK (latencia_ms >= 0)`.
  * `persistido_en` `TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
* **Regla de mapeo `estadoOperacion ↔ origen` (cierre de `ADR-005`):** `OK` exige `origen` `HIT_CACHE` o `FETCHED_SOAP`; `NOT_FOUND`, `ERROR_PROVEEDOR` y `TIMEOUT` usan `origen = null`, de modo que los errores no entran en el denominador de `tasaCacheHit` (`RN-11`, `ENT-003`, `DEC-P04`). La regla se valida al construir `ENT-004`/`ENT-005` en dominio/aplicación con tests; **no** se añade un `CHECK` compuesto a `V1` y `ADR-005` queda sin enmienda.
* Índice `idx_registro_auditoria_paginado` sobre `(persistido_en DESC, event_id DESC)`; `COUNT(*)` proporciona `totalElements` y `totalPages` se deriva de `totalElements` y `size`.
* Restricción de inmutabilidad operativa (`RN-12`): sin operaciones `UPDATE`/`DELETE` en repositorio ni API, con salvaguarda básica de trigger `BEFORE UPDATE OR DELETE` en `V1` y un único usuario de BD en MVP (no equivale a inmutabilidad fuerte frente a un DBA). La separación de usuarios/roles PostgreSQL queda fuera del MVP por `ADR-005` y no bloquea `tasks.md`.
* Cálculo de `GET /api/v1/stats` (`DEC-P04`): agregación sobre toda la tabla (`COUNT(*)`, `GROUP BY estado_operacion`, `COALESCE(COUNT(*) FILTER (WHERE origen = 'HIT_CACHE')::DOUBLE PRECISION / NULLIF(COUNT(*) FILTER (WHERE origen IN ('HIT_CACHE', 'FETCHED_SOAP')), 0), 0)`, `COALESCE(AVG(latencia_ms), 0)`). Para alinear `F-001 p.3 §6` (uso de Java Lambdas/Streams), la lógica de transformación/normalización de la respuesta de métricas y validaciones vivirá en `domain`/`application` y se verificará con pruebas unitarias sobre todos los estados y denominador cero.
* Contrato de `distribucionPorEstado`: la respuesta siempre incluye las cuatro claves `{ "OK": 0, "NOT_FOUND": 0, "ERROR_PROVEEDOR": 0, "TIMEOUT": 0 }`, sustituyendo cada cero por su conteo real; incluso con el histórico vacío se devuelven las cuatro claves en `0`. La normalización se prueba con histórico vacío, estados ausentes y todos los estados presentes.
* **Autorización en el borde (`ADR-006`):** `SecurityFilterChain` sin sesión (`STATELESS`, CSRF deshabilitado) con `oauth2ResourceServer().jwt()`, `ISSUER_URI` configurable por variable de entorno (`DEC-001`), claim `roles` (`JWT_ROLES_CLAIM` como override) con `JwtGrantedAuthoritiesConverter` nativo y `OAuth2TokenValidator` para `sub` no vacío `<= 128` caracteres (`401`). Reglas exactas en Spring Security: `GET /api/v1/taxpayers/{ruc}` exige `CONSUMER`; `DELETE /api/v1/taxpayers/{ruc}/cache`, `GET /api/v1/audits` y `GET /api/v1/stats` exigen `ADMIN` (sin jerarquía entre roles); `anyRequest().denyAll()` (rutas no declaradas responden `403` fail-closed, no `404`). Sin Actuator; Swagger (`/v3/api-docs/**`, `/swagger-ui/**`, `/swagger-ui.html`) solo en perfil `local`. Errores `401`/`403` en `ProblemDetail` mediante `AuthenticationEntryPoint` y `AccessDeniedHandler` en `infrastructure/rest/`. En laboratorio sin Keycloak: `mockJwt()` en tests y perfil `local` con `NimbusJwtDecoder` `HS256` vía `JWT_LOCAL_SECRET` más script externo de firma.
* **Entorno de laboratorio:** topología híbrida aprobada en `ADR-007`: gateway JVM en Windows e infraestructura (Redis, Kafka KRaft, PostgreSQL y WireMock) en Linux Mint por Ethernet; contingencia con el mismo `infra/compose.yaml` en Windows usando `INFRA_HOST=127.0.0.1`, y Testcontainers en Windows para integración aislada. Sin secretos versionados (solo `.env.example`).

## 6. Chequeo de constitución

| Principio | Cómo lo cumple este plan | Dónde se comprueba |
| :--- | :--- | :--- |
| `P-01` | `domain/` solo importa JDK; puertos en `domain`/`application`, adaptadores en `infrastructure` | Test ArchUnit en CI/build local |
| `P-02` | Cada requisito `R-01`–`R-19` entra con pruebas unitarias/integración/arquitectura según `tasks.md` | Revisión de cada tarea y suite de pruebas en verde |
| `P-03` | `ISSUER_URI`, credenciales BD/Redis/Kafka solo por variables de entorno; `.env.example` sin valores reales; sin logs de tokens/payloads sensibles | Escaneo de secretos sobre diff y revisión de configuración |
| `P-04` | OpenAPI publicado y actualizado junto a cualquier cambio de endpoint, `ProblemDetail`, evento o esquema; `plan.md` actualizado si cambia el diseño | Revisión de PR/commit + test de contrato OpenAPI |
| `P-05` | Todos los IDs citados en este plan provienen de las fuentes canónicas aprobadas; ningún ID inventado | `node scripts/validate-docs.cjs` |
| `P-06` | No se crean reglas de negocio ni diagramas HTML de negocio; cualquier diagrama de carriles de implementación futuro irá en `docs/03-arquitectura/` tras aprobar ADRs (`DEC-007`) | Revisión del plan y `scripts/validate-docs.cjs` |

## 7. Riesgos y límites

| Riesgo | Dónde | Mitigación |
| :--- | :--- | :--- |
| **Timeout incierto de publicación (`DEC-P08`)** | Publicador Kafka en `CU-01` | Límite aceptado para el MVP: un `TimeoutException` no prueba que el broker no recibiera el evento y el `503` sigue siendo incierto. No se añade `Idempotency-Key` HTTP; Outbox y reconciliación quedan para antes de producción. |
| **Umbral `RNF-01` (`HIT_CACHE < 50 ms`) incluyendo Kafka** | `CU-01` extremo a extremo | **Pendiente de medición con JMeter** (`backend/perf/`); no se declara cumplimiento hasta disponer de resultados. Si no cumple, se registra el desvío y se decide una enmienda formal, no una aceptación automática. |
| **Frontera exacta de `latenciaMs` vs `RNF-01`** | `VerificarContribuyenteService` | Usar `System.nanoTime()` entre post-validación RUC y construcción de `EventoVerificacion`, excluyendo `publish(...)`, persistencia y serialización HTTP (`DEC-P04`). |
| **Compatibilidad Java 25 + Spring Boot `4.1.3` + Apache Camel `4.22.3` + Spring Kafka** | Build / dependencias | Stack fijado en `ADR-001` y mensajería en `ADR-004`; Camel se limita a SOAP en `ADR-002`. La convergencia real de dependencias, Springdoc y ArchUnit debe validarse al crear `backend/pom.xml`. |
| **Caída de Redis (no especificada en `spec.md`)** | `cachePort` en `CU-01`/`CU-02` | Resuelto en `ADR-003` aprobado: `CU-01` y `CU-02` responden `503 ProblemDetail`; `CU-02` no finge `204`. |
| **Origen inconsistente por escritura directa** | `V1` y `tasaCacheHit` | La regla de mapeo `estadoOperacion ↔ origen` se protege en dominio/aplicación; `V1` no tiene `CHECK` compuesto por decisión de este plan. Un `INSERT` externo podría violarla y distorsionar la métrica; si se exige defensa física, hay que enmendar `ADR-005` antes de crear `V1`. |
| **DLT sin reproceso automático** | `CU-05` / `ruc.verification.events.dlt` | Límite aceptado en MVP: los mensajes quedan aislados para inspección manual; no hay comando de reintento ni reproceso automático. |
| **Concurrencia / cache stampede y duplicados** | `CU-01` y `CU-05` | En `CU-01` MVP es aceptable doble lectura al padrón bajo carrera fría; en `CU-05`, `PRIMARY KEY (event_id)` + `ON CONFLICT DO NOTHING` garantiza idempotencia sin condiciones de carrera. |
| **Crecimiento indefinido de `registro_auditoria`** | `GET /api/v1/stats` y disco | Aceptado en MVP (`DEC-P05`: sin borrado automático). El índice `(persistido_en DESC, event_id DESC)` cubre `CU-03`; si el volumen crece fuera de laboratorio, planificar particionado/retención o preagregación. |
| **Inyección o lectura de XML malicioso (XXE)** | Adaptador SOAP | Deshabilitar DTDs y entidades externas en el parser XML (`disallow-doctype-decl`). |
| **Datos sensibles en logs** | Logging transversal | Prohibido loguear cabeceras `Authorization`, tokens JWT o cuerpos completos de error del broker; loguear solo `eventId`, `ruc` (según política de laboratorio), `estadoOperacion`, `origen` y `latenciaMs`. |

* Límites aceptados a propósito (futuros comentarios `shortcut:` en código):
  * `shortcut: sin Outbox transaccional ni reconciliación de timeouts inciertos en publicación, escalar a Outbox antes de producción (DEC-P08)`
  * `shortcut: /api/v1/stats agrega toda la tabla en tiempo real, escalar a tabla resumen/materializada cuando el volumen de auditoría degrade latencia (DEC-P04, DEC-P05)`
  * `shortcut: sin Keycloak ni rotación de claves en laboratorio, activar ISSUER_URI real al desplegar Keycloak (DEC-001)`

## 8. Puntos diferidos de `ADR-005` y aprobación

No quedan preguntas técnicas abiertas de `ADR-005`/`ENT-004`: los contratos cerrados viven en §5 (endpoints, mensajería y esquema físico).

**Plan aprobado formalmente por Kevin el `2026-12-28`.** El desglose ejecutable de tareas y checkpoints vive en [TASKS 001](tasks.md).
