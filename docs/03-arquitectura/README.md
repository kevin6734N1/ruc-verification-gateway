# 03 — Arquitectura

Estado: `borrador`.

No hay ADR aprobados.

`F-001 p.3 §6` menciona Java 25 LTS, Spring Boot 4.x, Camel, Redis, Kafka, PostgreSQL y OpenAPI como escenario técnico de soporte. Esa mención es una entrada para evaluar, no un ADR aprobado por este proyecto.

Los ADR se crearán después de aprobar las fuentes de requisitos y la spec, cuando se decidan adaptación SOAP, caché, mensajería, persistencia, seguridad y publicación de OpenAPI/Swagger. Cada ADR citará los `RN-*`, `RF-*` y `RNF-*` que resuelve.

## Formato de diagramas

Según `DEC-007`, esta carpeta reservará **HTML autocontenido para diagramas de carriles (swimlanes) que representen la implementación** cuando exista arquitectura aprobada. Los flujos de negocio, actores, entidades y estados permanecen en bloques Mermaid dentro de sus Markdown dueños. No se creará un diagrama de carriles antes de aprobar los ADR correspondientes.
