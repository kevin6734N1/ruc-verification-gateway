# ADR-005 · Persistencia e inmutabilidad en PostgreSQL

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · pendiente de aprobación` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `RF-07`, `RF-09`, `RF-10`, `RN-08`, `RN-12`, `RN-13`, `RN-14`, `DEC-P04`, `DEC-P05`, `ENT-005`, `ENT-006` |

## Contexto

El historial de auditorías debe persistirse de forma idempotente por `eventId` (`RN-08`), permanecer inmutable desde las capacidades operativas sin borrado automático en el MVP (`RN-12`, `DEC-P05`), soportar paginación simple (`?page=0&size=20`, máx. `100`) y alimentar indicadores globales sin ventana temporal (`DEC-P04`).

## Decisión propuesta

1. **Esquema físico (`V1__create_registro_auditoria.sql`):** tabla única `registro_auditoria` con:
   - `event_id` `UUID PRIMARY KEY` (garantía física de unicidad de `RN-08`).
   - `ruc` `CHAR(11) NOT NULL CHECK (ruc ~ '^[0-9]{11}$')`.
   - `consultado_por` `VARCHAR(128) NOT NULL`.
   - `consultado_en` `TIMESTAMPTZ NOT NULL`.
   - `estado_operacion` `VARCHAR(32) NOT NULL CHECK (estado_operacion IN ('OK','NOT_FOUND','ERROR_PROVEEDOR','TIMEOUT'))`.
   - `origen` `VARCHAR(32) NULL CHECK (origen IS NULL OR origen IN ('HIT_CACHE','FETCHED_SOAP'))`.
   - `latencia_ms` `BIGINT NOT NULL CHECK (latencia_ms >= 0)`.
   - `contenido` `JSONB NOT NULL`.
   - `emitido_en` `TIMESTAMPTZ NOT NULL`.
   - `persistido_en` `TIMESTAMPTZ NOT NULL DEFAULT NOW()`.
2. **Índice para paginación (`CU-03`):** `(persistido_en DESC, event_id DESC)`.
3. **Orden por defecto en `GET /api/v1/audits`:** `ORDER BY persistido_en DESC, event_id DESC` (orden determinista sin exponer filtros ni ordenaciones por query param, conforme a `DEC-P05`).
4. **Idempotencia (`CU-05`):** `INSERT INTO registro_auditoria (...) VALUES (...) ON CONFLICT (event_id) DO NOTHING`.
5. **Inmutabilidad (`RN-12`):**
   - Capa app: sin endpoints ni métodos de repositorio `UPDATE`/`DELETE`.
   - Capa BD (propuesta): permisos mínimos `INSERT, SELECT` para el usuario de aplicación y trigger `BEFORE UPDATE OR DELETE` que lance excepción.
6. **Migraciones:** Flyway (`src/main/resources/db/migration/`).
7. **Métricas (`CU-04`):** consulta agregada sobre toda la tabla (`COUNT(*)`, `GROUP BY estado_operacion`, `FILTER (WHERE origen = ...)` y `AVG(latencia_ms)` con `COALESCE(..., 0)` para denominador cero, `DEC-P04`).

## Alternativas descartadas

- **Tabla separada `processed_events`:** redundante en MVP; la PK `event_id` en `registro_auditoria` ya garantiza idempotencia en una sola escritura atómica.
- **Vista materializada o caché para `/api/v1/stats`:** innecesario para volumen de laboratorio (`shortcut: agregar en tiempo real, escalar a preagregación cuando el volumen degrade latencia`).
- **JPA/Hibernate para el flujo de escritura idempotente:** `JdbcClient` / SQL explícito es más directo y claro para `ON CONFLICT DO NOTHING` y agregaciones `FILTER (WHERE ...)`, evitando sobreingeniería de mapeo ORM.

## Consecuencias y riesgos

- Sin borrado automático (`DEC-P05`), el crecimiento de la tabla es ilimitado en uso prolongado; aceptable en laboratorio.
- El usuario de migraciones (DDL) y el usuario de runtime (`INSERT, SELECT`) pueden separarse o unificarse en MVP (decidir al aprobar).

## Para aprobar

Confirmar: (1) Flyway vs SQL manual inicializado por Compose, (2) `JdbcClient` vs Spring Data JPA, (3) trigger anti-`UPDATE`/`DELETE` y usuario de runtime restringido, y (4) orden `persistido_en DESC, event_id DESC` en `CU-03`.
