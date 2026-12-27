# 03 — Arquitectura

Estado: `borrador`.

No hay ADR aprobados. Los siguientes documentos son **borradores propuestos** para revisión y aprobación de Kevin antes de pasar a `tasks.md` e implementación (`docs/00-constitucion.md` §4):

- [ADR-001 · Stack base y estructura de carpetas](adr/ADR-001-stack-y-estructura-modular.md) — `borrador · en revisión`
- [ADR-002 · Adaptación SOAP/XML (`getDatosPrincipales`)](adr/ADR-002-adaptacion-soap.md) — `borrador · Opción A (Camel) seleccionada`
- [ADR-003 · Caché temporal con Redis (Cache-Aside)](adr/ADR-003-cache-redis.md) — `borrador · en revisión`
- [ADR-004 · Mensajería asíncrona, idempotencia y DLT con Kafka](adr/ADR-004-mensajeria-kafka-y-dlt.md) — `borrador`
- [ADR-005 · Persistencia e inmutabilidad en PostgreSQL](adr/ADR-005-persistencia-postgresql-inmutable.md) — `borrador`
- [ADR-006 · Seguridad JWT / OAuth2 y estrategia sin Keycloak](adr/ADR-006-seguridad-jwt-oauth2.md) — `borrador`
- [ADR-007 · Topología híbrida Windows + laptop secundaria Linux Mint (Docker)](adr/ADR-007-topologia-homelab-docker.md) — `borrador · en revisión`

`F-001 p.3 §6` menciona Java 25 LTS, Spring Boot 4.x, Camel, Redis, Kafka, PostgreSQL y OpenAPI como escenario técnico de soporte. Esa mención es una entrada para evaluar, no una decisión aprobada hasta que se aprueben los ADR correspondientes.

## Formato de diagramas

Según `DEC-007`, esta carpeta reservará **HTML autocontenido para diagramas de carriles (swimlanes) que representen la implementación** cuando exista arquitectura aprobada. Los flujos de negocio, actores, entidades y estados permanecen en bloques Mermaid dentro de sus Markdown dueños. No se creará un diagrama de carriles antes de aprobar los ADR correspondientes.
