# 03 — Arquitectura

Estado: `aprobado · 2026-12-28`.

Todos los ADR de arquitectura (`ADR-001`–`ADR-007`) están **aprobados**; el siguiente paso obligatorio es aprobar `plan.md` antes de pasar a `tasks.md` e implementación (`docs/00-constitucion.md` §4):

- [ADR-001 · Stack base y estructura de carpetas](adr/ADR-001-stack-y-estructura-modular.md) — `aprobado · 2026-12-27 · enmendado 2026-12-28`
- [ADR-002 · Adaptación SOAP/XML (`getDatosPrincipales`)](adr/ADR-002-adaptacion-soap.md) — `aprobado · 2026-12-27 · sin reintentos SOAP`
- [ADR-003 · Caché temporal con Redis (Cache-Aside)](adr/ADR-003-cache-redis.md) — `aprobado · 2026-12-27`
- [ADR-004 · Mensajería asíncrona, idempotencia y DLT con Kafka](adr/ADR-004-mensajeria-kafka-y-dlt.md) — `aprobado · 2026-12-28`
- [ADR-005 · Persistencia e inmutabilidad en PostgreSQL](adr/ADR-005-persistencia-postgresql-inmutable.md) — `aprobado · 2026-12-27`
- [ADR-006 · Seguridad JWT / OAuth2 y estrategia sin Keycloak](adr/ADR-006-seguridad-jwt-oauth2.md) — `aprobado · 2026-12-27 · enmendado 2026-12-28`
- [ADR-007 · Topología híbrida Windows + laptop secundaria Linux Mint (Docker)](adr/ADR-007-topologia-homelab-docker.md) — `aprobado · 2026-12-28`

`F-001 p.3 §6` menciona Java 25 LTS, Spring Boot 4.x, Camel, Redis, Kafka, PostgreSQL y OpenAPI como escenario técnico de soporte. Esa mención es una entrada para evaluar, no una decisión aprobada hasta que se aprueben los ADR correspondientes.

## Formato de diagramas

Según `DEC-007`, esta carpeta reservará **HTML autocontenido para diagramas de carriles (swimlanes) que representen la implementación** cuando exista arquitectura aprobada. Los flujos de negocio, actores, entidades y estados permanecen en bloques Mermaid dentro de sus Markdown dueños. No se creará un diagrama de carriles antes de aprobar los ADR correspondientes.
