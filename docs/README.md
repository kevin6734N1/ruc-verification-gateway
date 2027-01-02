# Índice general de documentación

Estado: `aprobado (Kevin · 2026-12-20)` para constitución, documentos base y SPEC 001; decisiones de laboratorio y SPEC `v1.1` actualizadas y aprobadas (Kevin · 2026-12-24); SPEC `v1.2` cierra la implementación (2027-01-01). Este es el único índice de entrada; los README de carpeta solo orientan a sus fuentes y no repiten esta tabla.

| Ruta | Contenido | Estado |
| :--- | :--- | :--- |
| [00-constitucion.md](00-constitucion.md) | Constitución, propiedad documental y orden obligatorio | `aprobado` |
| [01-requerimientos/README.md](01-requerimientos/README.md) | Orientación de la carpeta de requerimientos | `aprobado` |
| [Fuente F-001](01-requerimientos/fuentes/contexto-mvp-corte-a.md) | Transcripción contrastada del PDF Corte A | `aprobado` |
| [Decisiones](01-requerimientos/decisiones.md) | `DEC-001`–`DEC-007` y `DEC-P01`–`DEC-P08` | `aprobado`; actualizaciones · 2026-12-24 |
| [Actores](01-requerimientos/actores.md) | `ACT-01`–`ACT-04` | `aprobado` |
| [RN](01-requerimientos/rn.md) | Reglas de negocio `RN-01`–`RN-16` | `aprobado` |
| [RF](01-requerimientos/rf.md) | Requisitos funcionales `RF-01`–`RF-12` | `aprobado` |
| [RNF](01-requerimientos/rnf.md) | Requisitos no funcionales `RNF-01`–`RNF-05` | `aprobado` |
| [Casos de uso](01-requerimientos/casos-uso.md) | `CU-01`–`CU-05` y flujos alternos | `aprobado` |
| [Matrices](01-requerimientos/matrices.md) | Trazabilidad por IDs y decisiones resueltas | `aprobado` |
| [02-dominio/README.md](02-dominio/README.md) | Orientación de la carpeta de dominio | `aprobado` |
| [Entidades](02-dominio/entidades.md) | Modelo conceptual `ENT-001`–`ENT-007` | `aprobado` |
| [Estados](02-dominio/estados.md) | Estados lógicos `EST-01`–`EST-02` | `aprobado` |
| [03-arquitectura/README.md](03-arquitectura/README.md) | Arquitectura y ADR (`ADR-001`–`ADR-007`); todos aprobados | `aprobado · 2026-12-28` |
| [ADR-001 · Stack y estructura](03-arquitectura/adr/ADR-001-stack-y-estructura-modular.md) | Stack base, Clean Architecture, Testcontainers y carpetas `backend/`, `frontend/`, `docs/` | `aprobado · 2026-12-27 · enmendado 2026-12-28` |
| [ADR-002 · Adaptación SOAP](03-arquitectura/adr/ADR-002-adaptacion-soap.md) | Apache Camel seleccionado (`getDatosPrincipales`); siete campos obligatorios, timeout total, sin reintentos SOAP y 3 RUCs normales en WireMock | `aprobado · 2026-12-27 · enmendado 2026-12-29` |
| [ADR-003 · Caché Redis](03-arquitectura/adr/ADR-003-cache-redis.md) | Cache-Aside (`CachePort` en `application/port/out/`), TTL e invalidación | `aprobado · 2026-12-27` |
| [ADR-004 · Mensajería Kafka](03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md) | Publicación previa, reintentos y DLT | `aprobado · 2026-12-28` |
| [ADR-005 · Persistencia PostgreSQL](03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md) | Flyway 12.4.0, `JdbcClient`, esquema `registro_auditoria`, idempotencia e inmutabilidad operativa | `aprobado · 2026-12-27` |
| [ADR-006 · Seguridad JWT](03-arquitectura/adr/ADR-006-seguridad-jwt-oauth2.md) | OAuth2 Resource Server y pruebas sin Keycloak | `aprobado · 2026-12-27 · enmendado 2026-12-28` |
| [ADR-007 · Topología Docker](03-arquitectura/adr/ADR-007-topologia-homelab-docker.md) | Gateway en Windows + servicios Docker en Linux Mint por Ethernet directo; contingencia en Windows | `aprobado · 2026-12-28 · enmendado 2026-12-28` |
| [04-spec/README.md](04-spec/README.md) | Orientación y estado de las specs | `SPEC 001 implementada · PLAN 001 aprobado · TASKS 001 cerradas` |
| [SPEC 001 · Verificación de terceros](04-spec/001-verificacion-terceros/spec.md) | QUÉ y PORQUÉ del MVP del gateway RUC | `v1.2 · implementación cerrada 2027-01-01` |
| [PLAN 001 · Verificación de terceros](04-spec/001-verificacion-terceros/plan.md) | CÓMO técnico del MVP; alineado con ADR-001–ADR-007 aprobados | `aprobado · 2026-12-28` |
| [TASKS 001 · Verificación de terceros](04-spec/001-verificacion-terceros/tasks.md) | Desglose ejecutable de tareas y checkpoints de implementación | `cerrada · C-1–C-6 (2027-01-01)` |
| [D-001](01-requerimientos/casos-uso.md#d-001) | Flujo de verificación | `aprobado` |
| [D-002](01-requerimientos/casos-uso.md#d-002) | Flujo de invalidación | `aprobado` |
| [D-003](01-requerimientos/casos-uso.md#d-003) | Procesamiento de auditoría | `aprobado` |
| [D-004](02-dominio/entidades.md#d-004) | Modelo de entidades | `aprobado` |
| [D-005](01-requerimientos/actores.md#d-005) | Actores y casos de uso | `aprobado` |
| [D-006](02-dominio/estados.md#d-006) | Estados de caché | `aprobado` |
| [D-007](02-dominio/estados.md#d-007) | Estados de procesamiento de eventos | `aprobado` |
| [D-008](04-spec/001-verificacion-terceros/spec.md#d-008) | Vista general del MVP | `aprobado` |

**Glosario de prefijos:** `RN` regla de negocio · `RF` requisito funcional · `RNF` requisito no funcional · `CU` caso de uso · `ACT` actor · `ENT` entidad · `EST` estado · `D` diagrama · `F` fuente · `DEC` decisión · `DEC-P` pregunta de decisión (IDs históricos, actualmente resueltos) · `P` principio de la constitución.

**Validador reproducible:** `scripts/validate-docs.cjs`; sus resultados se escriben en `output/`.
