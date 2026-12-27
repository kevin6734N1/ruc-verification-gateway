# PLAN — `001` · Verificación de terceros · cómo se construye

> **Qué es:** el CÓMO técnico de [SPEC 001](spec.md) (`v1.1`). Se redacta contra el estado real del repositorio (`b4604e5`), donde aún no existe código fuente de aplicación.
> **Gobernanza:** este plan nace en estado `borrador`. Según [docs/00-constitucion.md](../../00-constitucion.md) §4 y [docs/03-arquitectura/README.md](../../03-arquitectura/README.md), **no existen ADR aprobados**; el stack tomado de `F-001 p.3 §6` se trata aquí como **propuesta de partida pendiente de ADR**, no como decisión cerrada. Prohibido descomponer `tasks.md` o implementar hasta aprobar los ADR aplicables y este plan.

## 1. Resumen

| Campo | Valor |
| :--- | :--- |
| Feature | `001 · Verificación de terceros` |
| Spec de referencia | [`docs/04-spec/001-verificacion-terceros/spec.md`](spec.md) · `v1.1` · `b4604e5` |
| Estado | `borrador · pendiente de ADR y aprobación técnica` |
| Dueño técnico | Kevin |
| Rama / HEAD de partida | `main · b4604e5` — si no coincide al arrancar implementación, se detiene |

Se construirá un servicio backend único (`backend/`) con **Arquitectura Limpia (Clean Architecture)**, caché Cache-Aside, adaptación SOAP/XML → JSON con **Apache Camel**, publicación síncrona previa al retorno HTTP de eventos de verificación y consumo asíncrono idempotente con reintentos y DLT hacia un historial inmutable (`R-01`–`R-19`). Se descartan explícitamente del MVP: **`frontend/`** (y pruebas E2E con Playwright), Keycloak (`DEC-001`), Outbox transaccional (`DEC-P08`), filtros u ordenaciones dinámicas en auditorías (`DEC-P05`), borrado automático del historial (`RN-12`) y métricas/SLOs de producción (`RNF-01`).

## 2. Contraste con el código actual

Estado verificado en `main · b4604e5`: el repositorio solo contiene documentación (`docs/`), el PDF fuente `F-001` y el validador documental (`scripts/validate-docs.cjs`). No existen `pom.xml`, `build.gradle`, `src/`, migraciones, `Dockerfile` ni `compose.yaml`. Entorno local verificado: OpenJDK `25.0.5.1 LTS` (Temurin) y Node `v26.12.1`.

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
| `R-17` | 3 reintentos (`1s`, `2s`, `4s`) ante fallo de persistencia y desvío a DLT (`DEC-P07`) | No existe código | `nuevo` |
| `R-18` | Acceso al padrón centralizado únicamente por el gateway (`RN-16`) | No existe código | `nuevo` |
| `R-19` | Adaptación SOAP/XML encapsulada fuera del dominio (`P-01`, `RNF-05`) | No existe código | `nuevo` |

No hay contradicciones entre `spec.md` y código existente porque aún no existe implementación.

## 3. Decisión técnica (propuesta pendiente de ADR)

* **Stack y versiones (borradores ADR en revisión):**
  * Lenguaje y runtime: **Java 25 LTS** recomendado (verificado en entorno: Temurin `25.0.5.1 LTS`); **Java 21 LTS** como plan B si surgiera incompatibilidad con Camel/Spring Boot.
  * Framework y web: **Spring Boot 4.x** (**`4.1.2` vs `4.2` pendiente de revisión de Kevin**), REST, `ProblemDetail` RFC 9457, Spring Security OAuth2 Resource Server, Spring Validation.
  * Adaptación SOAP: **Apache Camel** (`camel-spring-boot-starter`, **Opción A seleccionada** en [`ADR-002`](../../03-arquitectura/adr/ADR-002-adaptacion-soap.md)).
  * Caché temporal: Redis (TTL configurable, borrado por clave exacta, [`ADR-003`](../../03-arquitectura/adr/ADR-003-cache-redis.md)).
  * Mensajería y DLT: Apache Kafka en modo KRaft (sin ZooKeeper), un tópico principal y un tópico DLT ([`ADR-004`](../../03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md)).
  * Persistencia: PostgreSQL (tabla de auditoría inmutable con clave primaria `event_id`, [`ADR-005`](../../03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md)).
  * Contrato API: OpenAPI 3 (Springdoc).
  * Pruebas: **JUnit 5** (unitarias e integración), **ArchUnit** (regla `P-01`), **JMeter** (concurrencia y carga en `backend/perf/`), Testcontainers o Compose en Linux Mint (`ADR-007`) y WireMock para escenarios SOAP (`~1.2s`, `> 3s`, `404`, error, XML roto). **Playwright** queda diferido para pruebas E2E cuando exista `frontend/`.
* **Patrón elegido:** **Arquitectura Limpia (Clean Architecture)** con tres anillos pragmáticos (`domain` → `application` → `infrastructure`, con puertos en `domain/port/`) dentro de un **único proyecto Maven** en `backend/`, vigilados por ArchUnit (`P-01`). Flujo `CU-01`: Cache-Aside + publicación previa síncrona al broker con confirmación (`DEC-P08`) + consumidor asíncrono idempotente (`RNF-04`).
* **Alternativas descartadas:**
  * *Multi-módulo Maven para MVP:* agrega POMs y fricción de build sin beneficio real mientras exista un solo desplegable (ArchUnit protege los límites en test).
  * *Outbox transaccional en MVP:* descartado explícitamente en `DEC-P08`; queda como evolución de producción.
  * *Keycloak y `frontend/` en el MVP:* diferidos (`DEC-001` y alcance actual); la integración JWT se valida con `ISSUER_URI` y `mockJwt()`/emisor local.
  * *Caché en memoria local (Caffeine/`ConcurrentHashMap`):* en un solo nodo MVP sería **más simple y más rápida** para `RNF-01`; se propone Redis por objetivos reales de laboratorio (practicar Redis con TTL/invalidación real, observar concurrencia en JMeter y preparar el diseño para futuras réplicas, además de alinearse con la sugerencia de `F-001 p.3 §6`).
  * *`@Cacheable` sobre el caso de uso:* filtra Spring al núcleo (`P-01`), introduce riesgo de autoinvocación por proxy y oculta el orden explícito `put` → `publish` → conservar caché ante `503` (`DEC-P08`).
  * *Cachear errores o `NOT_FOUND`:* prohibido por `RN-06` y `DEC-P03`.
* **ADR en borrador en `docs/03-arquitectura/adr/` (pendientes de aprobación final antes de implementar):**
  1. [`ADR-001`](../../03-arquitectura/adr/ADR-001-stack-y-estructura-modular.md) — Stack base, Clean Architecture y estructura `backend/` · `frontend/` (fuera MVP) · `docs/`.
  2. [`ADR-002`](../../03-arquitectura/adr/ADR-002-adaptacion-soap.md) — Adaptación SOAP/XML (`getDatosPrincipales`): **Opción A (Apache Camel) seleccionada**.
  3. [`ADR-003`](../../03-arquitectura/adr/ADR-003-cache-redis.md) — Caché temporal con Redis (`CachePort` en `domain/port/`, `RedisCacheAdapter` en `infrastructure/cache/`).
  4. [`ADR-004`](../../03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md) — Mensajería Kafka, acks/timeouts, DLT (`DEC-P07`) y timeout incierto (`DEC-P08`).
  5. [`ADR-005`](../../03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md) — Persistencia PostgreSQL, inmutabilidad (`RN-12`) y migraciones.
  6. [`ADR-006`](../../03-arquitectura/adr/ADR-006-seguridad-jwt-oauth2.md) — Seguridad JWT / OAuth2 y pruebas sin Keycloak (`DEC-001`, `DEC-P02`).
  7. [`ADR-007`](../../03-arquitectura/adr/ADR-007-topologia-homelab-docker.md) — Topología híbrida Windows + laptop secundaria Linux Mint (Docker, **prueba con cable Ethernet**).
* **Restricciones heredadas:** `P-01`–`P-06`, `DEC-001`–`DEC-004`, `DEC-007`, `DEC-P01`–`DEC-P08`. Los valores numéricos (`60s`, `3s`, `?page=0&size=20` máx. `100`, `< 50 ms`) son parámetros de laboratorio (`DEC-P05`).

## 4. Dónde vive el dominio

El nombre de paquete raíz (`<paquete-base>`) se fija en `ADR-001`; la raíz del servicio vive en **`backend/`** (`frontend/` queda fuera de este MVP y la documentación permanece en **`docs/`**). Los límites entre los tres anillos de Clean Architecture son obligatorios desde este plan:

| Capa / anillo | Ruta propuesta | Qué vive aquí | Puede importar | Prohibido importar |
| :--- | :--- | :--- | :--- | :--- |
| Dominio | `backend/src/main/java/<paquete-base>/domain/` (`model/`, `port/`) | `model/`: value objects (`Ruc`), entidades/records (`Contribuyente`, `ResultadoVerificacion`, `EventoVerificacion`, `RegistroAuditoria`, `MetricasOperativas`), enums (`EstadoOperacion`, `OrigenDato`), cálculo puro de métricas (`DEC-P04`). `port/`: interfaces `CachePort`, `PadronPort`, `EventPublisherPort`, `AuditRepositoryPort`, `ClockPort` | Solo JDK (`java.*`) y `domain` | `org.springframework..`, `org.apache.camel..`, `org.apache.kafka..`, `io.lettuce..`, `redis.clients..`, `jakarta.persistence..`, `java.sql..`, `java.net.http..`, `javax.xml..`, Jackson |
| Aplicación | `backend/src/main/java/<paquete-base>/application/` | Casos de uso: `VerificarContribuyenteService` (`CU-01`, medición de `latenciaMs`, orquestación Cache-Aside + publicación), `InvalidarCacheService` (`CU-02`), `ConsultarAuditoriasService` (`CU-03`), `ConsultarMetricasService` (`CU-04`), `ProcesarEventoAuditoriaService` (`CU-05`, lógica de idempotencia) | `domain` (`model/` y `port/`) y `application` | `infrastructure`, detalles de HTTP, SOAP/XML, Camel, Redis, Kafka, JDBC/JPA, Spring Security |
| Infraestructura | `backend/src/main/java/<paquete-base>/infrastructure/` | Adaptadores de entrada (controladores REST, `SecurityFilterChain`, `@RestControllerAdvice` con `ProblemDetail`, `@KafkaListener` con DLT y reintentos) y de salida (adaptador **Apache Camel** `getDatosPrincipales` en `soap/`, `RedisCacheAdapter` en `cache/`, productor Kafka en `messaging/`, repositorio PostgreSQL en `persistence/`, configuración/DI en `config/`) | `domain`, `application`, frameworks y SDKs | No puede contener reglas de negocio (`RN-*`) ni duplicar el cálculo de métricas o validación RUC |

* **Regla verificable (`P-01`, `RNF-05`):** test ArchUnit que falle el build si alguna clase en `..domain..` importa Spring, Camel, Kafka, clientes Redis, JDBC/JPA, HTTP o XML; y si alguna clase en `..application..` importa `..infrastructure..`.
* **Dónde se protege cada invariante:**
  * `INV-01` → `domain/Ruc` (solo 11 caracteres ASCII `0-9`, sin espacios ni signos) + `VerificarContribuyenteService` (rechaza antes de llamar puertos) + `SecurityFilterChain` (en `CU-02` autentica/autoriza antes de llegar al controlador/validador).
  * `INV-02` → `VerificarContribuyenteService`: solo invoca `cachePort.put(ruc, contribuyente, ttl)` cuando `estadoOperacion == OK`; nunca en `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`.
  * `INV-03` → tipo/record de respuesta `OK` exige `origen` no nulo (`HIT_CACHE` | `FETCHED_SOAP`).
  * `INV-04` → `VerificarContribuyenteService` genera `eventId` (UUID) al preparar el evento, mide `latenciaMs` con reloj monotónico (`System.nanoTime()` convertido a ms), invoca `eventPublisherPort.publish(evento)` y solo retorna resultado si la publicación confirma; si falla de forma confirmada, lanza excepción traducida a `503 ProblemDetail` sin crear `estadoOperacion`.
  * `INV-05` → consumidor `CU-05` desacoplado de `CU-01` + `INSERT ... ON CONFLICT (event_id) DO NOTHING` en repositorio PostgreSQL + ausencia de métodos/endpoints `UPDATE`/`DELETE` sobre auditoría.
  * `INV-06` → listener Kafka con manejo explícito de errores de deserialización (envío directo a DLT, `RN-09`) y 3 reintentos (`1s`, `2s`, `4s`) para fallos de persistencia antes de DLT con `motivoError` (`DEC-P07`).
  * `INV-07` → `SecurityFilterChain` con `hasRole("CONSUMER")` en `GET /api/v1/taxpayers/**` y `hasRole("ADMIN")` en `DELETE /api/v1/taxpayers/*/cache`, `GET /api/v1/audits` y `GET /api/v1/stats` (rechaza `401`/`403` antes de entrar al controlador).
  * `INV-08` → solo el adaptador SOAP de `infrastructure` conoce la URL del padrón, su XML y su namespace; `domain` y controladores no importan clientes externos.
  * `INV-09` → cálculo de `tasaCacheHit`, `latenciaPromedioMs`, `distribucionPorEstado` y `volumenTotal` en `domain` (o consulta SQL agregada verificada contra la misma especificación pura en tests, usando Java Streams/Lambdas sobre la muestra o `FILTER (WHERE ...)` exacto); excluye rechazos sin evento.

## 5. Modelo de datos y contratos

### Endpoints REST (propuesta física fiel a `RF-02`, `RF-05`, `RF-09`, `RF-10`, `DEC-P01`–`DEC-P08`)

| Capacidad | Endpoint y rol | Respuesta éxito | Errores (`ProblemDetail`) | Compatibilidad |
| :--- | :--- | :--- | :--- | :--- |
| `CU-01` (`R-01`–`R-07`, `R-14`–`R-16`, `R-18`, `R-19`) | `GET /api/v1/taxpayers/{ruc}` · rol `CONSUMER` | `200 OK`: `{ ruc, razonSocial, estadoContribuyente, condicionDomicilio, tipoContribuyente, ubigeo, direccionFiscal, origen, estadoOperacion: "OK" }` | `401`/`403` (auth), `400` (RUC inválido, cero caché/SOAP/evento), `404` (`estadoOperacion: "NOT_FOUND"`), `502` (`estadoOperacion: "ERROR_PROVEEDOR"`), `504` (`estadoOperacion: "TIMEOUT"`), `503` (fallo confirmado de publicación; **sin** `estadoOperacion`) | Nuevo (v1) |
| `CU-02` (`R-01`, `R-11`, `R-14`) | `DELETE /api/v1/taxpayers/{ruc}/cache` · rol `ADMIN` | `204 No Content` (exista o no la clave, `DEC-P03`) | `401`/`403` (**antes** de validar RUC), `400` (RUC inválido) | Nuevo (v1) |
| `CU-03` (`R-10`, `R-12`, `R-14`) | `GET /api/v1/audits?page=0&size=20` · rol `ADMIN` (`size` máx. `100`) | `200 OK`: `{ items, page, size, totalElements, totalPages }` (`DEC-P05`) | `401`/`403`, `400` (`page < 0`, `size < 1` o `size > 100`, tipo inválido) | Nuevo (v1) |
| `CU-04` (`R-13`, `R-14`) | `GET /api/v1/stats` · rol `ADMIN` | `200 OK`: `{ volumenTotal, distribucionPorEstado, tasaCacheHit, latenciaPromedioMs }` (`DEC-P04`) | `401`/`403` | Nuevo (v1) |

* **Orden exacto de `latenciaMs` (`DEC-P04`):** inicia justo tras superar auth y validación de RUC en `CU-01`; termina justo cuando resultado y `EventoVerificacion` están construidos, **antes** de `eventPublisherPort.publish(...)`. `RNF-01` (`< 50 ms` local en `HIT_CACHE`) se mide aparte como tiempo HTTP total de extremo a extremo.
* **Propuesta de orden estable en `GET /api/v1/audits`:** no expone parámetros de orden ni filtros (`DEC-P05`). Internamente se propone `ORDER BY persistido_en DESC, event_id DESC` para evitar páginas inestables; confirmar en ADR.
* **Campos de cada elemento de `items` en `CU-03`:** `{ eventId, ruc, consultadoPor, consultadoEn, estadoOperacion, origen, latenciaMs, persistidoEn }` (sin exponer XML crudo).

### Adaptación SOAP mock (`DEC-P01`, `R-03`, `R-06`, `R-19`)

* Operación `getDatosPrincipales` (namespace `http://service.consultaruc.registro.servicio2.sunat.gob.pe`), timeout `3s` (`DEC-P05`, `RNF-02`).
* Mapeo en adaptador: `ddp_numruc` → `ruc`, `ddp_nombre` → `razonSocial`, `desc_estado` → `estadoContribuyente`, `desc_flag22` → `condicionDomicilio`, `desc_tpoemp` → `tipoContribuyente`, `ddp_ubigeo` → `ubigeo`, `desc_tipvia` + `ddp_nomvia` → `direccionFiscal` (ignorar otros `ddp_*`).
* Clasificación de salida:
  * Datos válidos completos → `OK` (cacheable con TTL `60s`).
  * Respuesta SOAP de no encontrado → `NOT_FOUND` (no cacheable).
  * Timeout `> 3s` → `TIMEOUT` (no cacheable).
  * HTTP 5xx, SOAP Fault, XML mal estructurado o campos obligatorios ausentes → `ERROR_PROVEEDOR` (no cacheable).

### Caché temporal (propuesta Redis, `ENT-002`, `EST-01`)

* Clave: `taxpayer:ruc:{ruc}` (11 dígitos validados).
* Valor: JSON de `Contribuyente` (`ENT-001`) — nunca guarda errores, `NOT_FOUND` ni metadatos de respuesta.
* Expiración: TTL configurable vía propiedad (`60s` por defecto, `DEC-P05`).
* Invalidación (`CU-02`): `DEL taxpayer:ruc:{ruc}`; si devuelve `0` o `1`, responde `204 No Content`.
* Conservación en fallo de publicación (`DEC-P08`): `put(...)` ocurre antes de `publish(...)` y **no** se revierte si falla el broker.

### Mensajería asíncrona (propuesta Kafka, `ENT-004`, `ENT-007`, `EST-02`)

* Tópicos: `ruc.verification.events` (principal) y `ruc.verification.events.dlt` (descarte aislado).
* Clave de partición propuesta: `ruc` (mantiene orden por contribuyente; alternativa `eventId` para mayor paralelismo, a confirmar en ADR).
* Payload JSON `ENT-004`: `{ eventId, ruc, consultadoPor, consultadoEn, estadoOperacion, origen, latenciaMs, contenido, emitidoEn }`.
* Publicador (`CU-01`): `acks=all`, `enable.idempotence=true`, espera acotada al resultado del envío antes de devolver respuesta (`DEC-P08`). Un fallo confirmado se traduce a `503 ProblemDetail`; no espera a `CU-05` (`RNF-04`).
* Consumidor (`CU-05`):
  * Deserialización defensiva: bytes corruptos o esquema inválido van directo a `.dlt` con cabecera/campo `motivoError` y `mensajeOriginal` sin bloquear la partición (`RN-09`, `ENT-007`).
  * Idempotencia: `INSERT ... ON CONFLICT (event_id) DO NOTHING`; duplicado se descarta silenciosamente (`RN-08`).
  * Fallo de persistencia: exactamente 3 reintentos con espera exponencial `1s`, `2s`, `4s` (`DEC-P07`); agotados, envío a `.dlt` con `motivoError` y `recibidoEn`.

### Esquema físico propuesto (PostgreSQL, `ENT-005`)

Migración inicial `V1` (proyecto verde; sin datos previos ni backfill; herramienta Flyway o SQL versionado a confirmar en ADR):

* Tabla `registro_auditoria`:
  * `event_id` `UUID PRIMARY KEY` (unicidad física de `RN-08`).
  * `ruc` `CHAR(11) NOT NULL` (`CHECK (ruc ~ '^[0-9]{11}$')`).
  * `consultado_por` `VARCHAR(128) NOT NULL` (claim `sub` del JWT).
  * `consultado_en` `TIMESTAMPTZ NOT NULL`.
  * `estado_operacion` `VARCHAR(32) NOT NULL` (`CHECK` sobre `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`).
  * `origen` `VARCHAR(32) NULL` (`CHECK` sobre `HIT_CACHE`, `FETCHED_SOAP` o `NULL`).
  * `latencia_ms` `BIGINT NOT NULL CHECK (latencia_ms >= 0)`.
  * `contenido` `JSONB NOT NULL`.
  * `emitido_en` `TIMESTAMPTZ NOT NULL`.
  * `persistido_en` `TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
* Índice `idx_registro_auditoria_paginado` sobre `(persistido_en DESC, event_id DESC)`.
* Restricción de inmutabilidad (`RN-12`): sin operaciones `UPDATE`/`DELETE` en repositorio ni API; en ADR evaluar trigger `BEFORE UPDATE OR DELETE` y permisos de usuario de BD solo `INSERT, SELECT`.
* Cálculo de `GET /api/v1/stats` (`DEC-P04`): agregación sobre toda la tabla (`COUNT(*)`, `GROUP BY estado_operacion`, `COUNT(*) FILTER (WHERE origen = 'HIT_CACHE') / NULLIF(COUNT(*) FILTER (WHERE origen IN ('HIT_CACHE', 'FETCHED_SOAP')), 0)`, `AVG(latencia_ms)` con `COALESCE(..., 0)`). Para alinear `F-001 p.3 §6` (uso de Java Lambdas/Streams), la lógica de transformación/normalización de la respuesta de métricas y validaciones vivirá en `domain`/`application` y se verificará con pruebas unitarias sobre todos los estados y denominador cero.
* **Autorización en el borde:** `SecurityFilterChain` con `oauth2ResourceServer().jwt()`, `ISSUER_URI` configurable por variable de entorno (`DEC-001`). Reglas declaradas en Spring Security: `GET /api/v1/taxpayers/**` exige `CONSUMER`; `DELETE /api/v1/taxpayers/*/cache`, `GET /api/v1/audits` y `GET /api/v1/stats` exigen `ADMIN`. Todo otro endpoint de API queda denegado por defecto (salvo OpenAPI/Swagger y actuator health si se aprueban en ADR). En laboratorio sin Keycloak, pruebas con `mockJwt()` o emisor JWT local.
* **Entorno de laboratorio:** Compose local (Redis, Kafka KRaft, PostgreSQL y mock SOAP) sin secretos versionados (solo `.env.example`).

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
| **Timeout incierto de publicación (`DEC-P08`)** | Publicador Kafka en `CU-01` | Un `TimeoutException` no prueba que el broker no recibiera el evento. Mitigación mínima de laboratorio: `acks=all`, `enable.idempotence=true`, timeout explícito y documentar que un `503` tras timeout es incierto; reconciliación y correlación de reintento (`Idempotency-Key` / `eventId`) deben cerrarse en el ADR de mensajería antes de producción. |
| **Umbral `RNF-01` (`HIT_CACHE < 50 ms`) incluyendo Kafka** | `CU-01` extremo a extremo | Confirmar envío síncrono al broker en el camino caliente sobre LAN puede superar `50 ms` en frío o con Wi-Fi. Probar Opción A por **cable Ethernet** (`ADR-007`) y medir en caliente con **JMeter** (`backend/perf/`); si no cumple, reportar medición real o comparar contra Opción B. |
| **Frontera exacta de `latenciaMs` vs `RNF-01`** | `VerificarContribuyenteService` | Usar `System.nanoTime()` entre post-validación RUC y construcción de `EventoVerificacion`, excluyendo `publish(...)`, persistencia y serialización HTTP (`DEC-P04`). |
| **Compatibilidad Java 25 vs 21 + Spring Boot `4.1.2` vs `4.2` + Apache Camel** | Build / dependencias | Verificar matriz real de versiones antes de crear `backend/pom.xml` (`ADR-001`, `ADR-002`); si Camel aún no soporta Java 25 o la rama de Spring Boot elegida, evaluar Java 21 LTS o ajustar versión menor. |
| **Caída de Redis (no especificada en `spec.md`)** | `cachePort` en `CU-01`/`CU-02` | Definir en ADR si `CU-01` degrada a SOAP (fail-open) o devuelve `503`; `CU-02` no puede fingir `204` si Redis no confirmó borrado. |
| **Concurrencia / cache stampede y duplicados** | `CU-01` y `CU-05` | En `CU-01` MVP es aceptable doble lectura al padrón bajo carrera fría; en `CU-05`, `PRIMARY KEY (event_id)` + `ON CONFLICT DO NOTHING` garantiza idempotencia sin condiciones de carrera. |
| **Crecimiento indefinido de `registro_auditoria`** | `GET /api/v1/stats` y disco | Aceptado en MVP (`DEC-P05`: sin borrado automático). El índice `(persistido_en DESC, event_id DESC)` cubre `CU-03`; si el volumen crece fuera de laboratorio, planificar particionado/retención o preagregación. |
| **Inyección o lectura de XML malicioso (XXE)** | Adaptador SOAP | Deshabilitar DTDs y entidades externas en el parser XML (`disallow-doctype-decl`). |
| **Datos sensibles en logs** | Logging transversal | Prohibido loguear cabeceras `Authorization`, tokens JWT o cuerpos completos de error del broker; loguear solo `eventId`, `ruc` (según política de laboratorio), `estadoOperacion`, `origen` y `latenciaMs`. |

* Límites aceptados a propósito (futuros comentarios `shortcut:` en código):
  * `shortcut: sin Outbox transaccional ni reconciliación de timeouts inciertos en publicación, escalar a Outbox antes de producción (DEC-P08)`
  * `shortcut: /api/v1/stats agrega toda la tabla en tiempo real, escalar a tabla resumen/materializada cuando el volumen de auditoría degrade latencia (DEC-P04, DEC-P05)`
  * `shortcut: sin Keycloak ni rotación de claves en laboratorio, activar ISSUER_URI real al desplegar Keycloak (DEC-001)`

## 8. Preguntas técnicas abiertas

| Pregunta | Bloquea | Dueño |
| :--- | :--- | :--- |
| ¿Se confirma **Java 25 LTS** (recomendado) vs **Java 21 LTS**, **Spring Boot `4.1.2` vs `4.2`**, y la versión compatible de `camel-spring-boot-starter`? | `ADR-001`, `ADR-002` · `R-03`, `R-19` · `tasks.md` | Kevin |
| ¿Qué paquete base (`groupId`/`artifactId`) y convención de carpetas (`backend/` / `frontend/` en minúscula como `docs/` vs mayúsculas) se fijan? | Scaffolding y `P-01` (`ADR-001`) | Kevin |
| ¿Qué claim JWT transportará los roles `CONSUMER`/`ADMIN` (p. ej. `roles` o `realm_access.roles`) y cómo se firmará el token local mientras Keycloak está diferido? | ADR de seguridad · `R-14` | Kevin |
| Ante indisponibilidad de Redis, ¿`CU-01` degrada a SOAP (sin cachear) o falla con `503`? | ADR de caché · `R-02`, `R-05` | Kevin |
| Ante un timeout incierto al publicar en Kafka (`DEC-P08`), ¿se exige `Idempotency-Key` en el MVP o basta documentar el límite de laboratorio y resolverlo antes de producción? | ADR de mensajería · `R-07` | Kevin |
| ¿Qué herramienta de migraciones (`Flyway` o SQL versionado) y qué orden por defecto (`persistido_en DESC, event_id DESC`) se fijan para `registro_auditoria` y `CU-03`? | ADR de persistencia · `R-08`, `R-10`, `R-12` | Kevin |
| ¿`GET /api/v1/audits` y `GET /api/v1/stats` leen de PostgreSQL con usuario solo lectura/escritura `INSERT+SELECT` y trigger anti-`UPDATE`/`DELETE` para reforzar `RN-12`? | ADR de persistencia · `R-10` | Kevin |
