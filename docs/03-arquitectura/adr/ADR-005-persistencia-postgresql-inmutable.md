# ADR-005 · Persistencia e inmutabilidad en PostgreSQL

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-27` |
| Fecha | `2026-12-27` |
| Dueño | Kevin |
| Requisitos | `RF-07`, `RF-09`, `RF-10`, `RN-08`, `RN-11`, `RN-12`, `RN-13`, `RN-14`, `DEC-P04`, `DEC-P05`, `DEC-P07`, `ENT-005`, `ENT-006`, `P-01` |

## Contexto

El historial de auditorías debe persistirse de forma asíncrona e idempotente por `eventId` (`RN-08`, `ADR-004`), permanecer inmutable desde las capacidades operativas sin borrado automático en el MVP (`RN-12`, `DEC-P05`), soportar paginación simple (`?page=0&size=20`, máx. `100`) y alimentar indicadores globales sin ventana temporal (`DEC-P04`).

## Decisión

1. **Puerto, adaptador y acceso a datos (`ADR-001`, `P-01`):** `AuditRepositoryPort` vive en `application/port/out/` y su adaptador PostgreSQL en `infrastructure/persistence/`, implementado con **`JdbcClient`** (Spring JDBC) y SQL explícito para una única tabla sin capa ORM.
2. **Migraciones:** **Flyway** (`12.4.0`, versión gestionada por `spring-boot-dependencies` `4.1.3`) mediante `org.springframework.boot:spring-boot-starter-flyway` y `org.flywaydb:flyway-database-postgresql` sin versiones explícitas en `pom.xml` (se selecciona el starter para la integración con Spring Boot 4). La migración inicial vive en `backend/src/main/resources/db/migration/V1__create_registro_auditoria.sql`.
3. **Esquema físico (`registro_auditoria`, `ENT-005`):** tabla única con los 8 campos que corresponden a `ENT-005` y consumen `CU-03`/`CU-04` (se omiten `contenido` y `emitido_en` de `V1` porque `ENT-005` no los enumera como campos propios y ni `CU-03` ni `CU-04` los consultan; permanecen en `ENT-004` si hacen falta):
   - `event_id` `UUID PRIMARY KEY` (garantía física de unicidad de `RN-08`).
   - `ruc` `CHAR(11) NOT NULL CHECK (ruc ~ '^[0-9]{11}$')`.
   - `consultado_por` `VARCHAR(128) NOT NULL`.
   - `consultado_en` `TIMESTAMPTZ NOT NULL`.
   - `estado_operacion` `VARCHAR(32) NOT NULL CHECK (estado_operacion IN ('OK','NOT_FOUND','ERROR_PROVEEDOR','TIMEOUT'))`.
   - `origen` `VARCHAR(32) NULL CHECK (origen IS NULL OR origen IN ('HIT_CACHE','FETCHED_SOAP'))`.
   - `latencia_ms` `BIGINT NOT NULL CHECK (latencia_ms >= 0)`.
   - `persistido_en` `TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
4. **Idempotencia (`CU-05`, `RN-08`):** `INSERT INTO registro_auditoria (...) VALUES (...) ON CONFLICT (event_id) DO NOTHING`. Si ya existe el `event_id` (`0` filas afectadas), el repositorio completa sin error para confirmar el offset en Kafka; si ocurre un fallo técnico de BD, la excepción se propaga al mecanismo de reintentos y DLT de `ADR-004` (`DEC-P07`).
5. **Orden y paginación (`CU-03`, `DEC-P05`):** índice `idx_registro_auditoria_paginado` sobre `(persistido_en DESC, event_id DESC)` y consulta fija `ORDER BY persistido_en DESC, event_id DESC` con `LIMIT :size OFFSET :offset` sin filtros ni ordenaciones por query param. `COUNT(*)` proporciona `totalElements`; `totalPages` se deriva a partir de `totalElements` y `size`.
6. **Inmutabilidad operativa (`RN-12`):** la capa de aplicación no expone endpoints ni métodos de repositorio `UPDATE`/`DELETE`. En `V1` se añade un trigger `BEFORE UPDATE OR DELETE` como salvaguarda básica contra modificaciones accidentales mientras esté habilitado, manteniendo un único usuario de BD en esta primera versión.
7. **Métricas (`CU-04`, `DEC-P04`):** consulta agregada sobre toda la tabla (`COUNT(*)`, `GROUP BY estado_operacion`, `FILTER (WHERE origen = ...)` y `COALESCE(AVG(latencia_ms), 0)`). Para `tasaCacheHit` se castea explícitamente a `DOUBLE PRECISION` (o `NUMERIC`) antes de dividir los `COUNT(...)` —evitando división entera de `bigint` en PostgreSQL— y se usa `NULLIF(..., 0)` / `COALESCE(..., 0)` para denominador cero.

## Alternativas descartadas

- **Persistir `contenido` (`JSONB`) o `emitido_en` en `V1`:** innecesario en el MVP mientras ningún caso de uso los lea y `ENT-005` no los requiera; agregarlos después requeriría solo una nueva migración Flyway con su contrato explícito.
- **Tabla separada `processed_events`:** redundante en MVP; la PK `event_id` en `registro_auditoria` garantiza idempotencia en una sola escritura atómica.
- **Vista materializada o caché para `/api/v1/stats`:** innecesario para volumen de laboratorio (`shortcut: agregar en tiempo real, escalar a preagregación cuando el volumen degrade latencia`).
- **Spring Data JPA / Hibernate:** añade entidades, mapeo ORM y fricción para `ON CONFLICT DO NOTHING` y agregaciones `FILTER (WHERE ...)` sobre una única tabla append-only.
- **SQL manual solo en `docker-entrypoint-initdb.d`:** únicamente se ejecuta con volumen vacío y no versiona cambios de esquema de forma homogénea.

## Puntos diferidos (asignados a plan / OpenAPI antes de `tasks.md`)

Quedan fuera del alcance de esta primera versión de `ADR-005` y se resolverán en `plan.md` / contrato OpenAPI antes de descomponer `tasks.md`:

- **Separación de usuarios/roles en PostgreSQL (`DDL` vs `INSERT, SELECT`):** fuera del MVP; decisión posterior si se endurece.
- **`CHECK` compuesto `estado_operacion ↔ origen`:** `V1` valida cada columna por separado. `RN-11` exige origen (`HIT_CACHE` o `FETCHED_SOAP`) en respuestas `OK`; añadir un constraint cruzado en BD y fijar la regla para `origen` en estados no `OK` queda para decisión posterior.
- **Contratos operativos no cerrados en `SPEC 001`:** respuesta HTTP ante caída de PostgreSQL en `CU-03`/`CU-04`, inclusión de estados con conteo `0` en `distribucionPorEstado` (`CU-04`) y definición del campo `contenido` por estado (u opcionalidad) en el payload del evento `ENT-004`.

## Consecuencias y riesgos

- **Alcance real del trigger con un único usuario:** `RN-12` exige inmutabilidad desde las capacidades operativas, no frente a un DBA. Con un solo usuario propietario en MVP, el trigger bloquea `UPDATE`/`DELETE` directos mientras esté habilitado, pero **no es inmutabilidad fuerte**: el propietario puede deshabilitarlo, eliminarlo, ejecutar DDL o lanzar `TRUNCATE`.
- **Desplazamiento con `OFFSET` en `CU-03`:** si ingresan eventos nuevos entre dos consultas paginadas, `OFFSET` puede repetir u omitir filas entre páginas. Es un riesgo conocido que **se acepta explícitamente para este MVP** (no está declarado como aceptado en `DEC-P05`).
- **Crecimiento sin retención:** sin borrado automático (`DEC-P05`), la tabla crece indefinidamente en uso prolongado; aceptable en laboratorio.
- **Verificación pendiente en runtime:** la compatibilidad declarada de Spring Boot `4.1.3` con Flyway `12.4.0` (`spring-boot-starter-flyway` + `flyway-database-postgresql`) se confirmará en ejecución contra PostgreSQL al crear `backend/pom.xml`.

## Aprobación

**ADR aprobado formalmente por Kevin el `2026-12-27`.**
