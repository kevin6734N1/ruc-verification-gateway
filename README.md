# ruc-verification-gateway

Gateway centralizado para **verificación de terceros por RUC** en Perú: encapsula la consulta a un padrón SOAP/XML, acelera consultas recurrentes con caché Cache-Aside y registra trazabilidad histórica asíncrona, idempotente e inmutable.

> **Estado actual (feature 001 completa · `C-6` cerrada · `2027-01-01`):** constitución (`v5`), fuente `F-001`, requerimientos, modelo de dominio, [SPEC 001](docs/04-spec/001-verificacion-terceros/spec.md) (`v1.2 · implementada`), `ADR-001`–`ADR-007` y [PLAN 001](docs/04-spec/001-verificacion-terceros/plan.md) están **aprobados**. Las 6 fases (`T-01`–`T-21`, checkpoints `C-1`–`C-6`) están **completadas**: los 4 endpoints de negocio (`P1`–`P4`) están implementados en `backend/` con seguridad JWT/OAuth2, caché Redis, mensajería Kafka con DLT, persistencia PostgreSQL inmutable y carga integral verificada (JMeter: `media 10,4 ms < 50 ms`). Fuera del MVP inicial: `frontend/`, Keycloak, Outbox, `Dockerfile` y Actuator.

## Stack

| Capa | Tecnología | Referencia |
| :--- | :--- | :--- |
| Backend | Java 25 LTS + Spring Boot 4.1.3 (Clean Architecture, módulo Maven único) | [`ADR-001`](docs/03-arquitectura/adr/ADR-001-stack-y-estructura-modular.md) |
| Adaptación SOAP | Apache Camel 4.22.3 LTS (`getDatosPrincipales`, timeout total `3s`, sin reintentos) | [`ADR-002`](docs/03-arquitectura/adr/ADR-002-adaptacion-soap.md) |
| Caché temporal | Redis 7.4 (`--requirepass`, Cache-Aside, TTL `60s` configurable) | [`ADR-003`](docs/03-arquitectura/adr/ADR-003-cache-redis.md) |
| Mensajería y DLT | Spring Kafka + Apache Kafka 3.9 KRaft (`3` particiones + `.dlt`) | [`ADR-004`](docs/03-arquitectura/adr/ADR-004-mensajeria-kafka-y-dlt.md) |
| Persistencia | PostgreSQL 16 + `JdbcClient` + Flyway 12.4.0 (`registro_auditoria` inmutable) | [`ADR-005`](docs/03-arquitectura/adr/ADR-005-persistencia-postgresql-inmutable.md) |
| Seguridad | Spring Security OAuth2 Resource Server (`mockJwt()` + perfil `local` `HS256`; Keycloak diferido) | [`ADR-006`](docs/03-arquitectura/adr/ADR-006-seguridad-jwt-oauth2.md) |
| Pruebas | JUnit 5, Testcontainers 2.x, WireMock 3.x, ArchUnit 1.5, JMeter (`backend/perf/`) | [`ADR-001`](docs/03-arquitectura/adr/ADR-001-stack-y-estructura-modular.md) · [`ADR-007`](docs/03-arquitectura/adr/ADR-007-topologia-homelab-docker.md) |
| Laboratorio | Topología híbrida: gateway JVM en Windows + Docker Compose en Linux Mint (contingencia en Windows) | [`ADR-007`](docs/03-arquitectura/adr/ADR-007-topologia-homelab-docker.md) |

## Estructura

```text
ruc-verification-gateway/
├── backend/              Servicio Spring Boot Java 25 + tests         → ver backend/README.md
├── infra/                Docker Compose (Redis, PostgreSQL, Kafka KRaft, WireMock)
│   ├── compose.yaml      4 servicios enlazados exclusivamente a ${INFRA_HOST}
│   ├── .env.example      Plantilla sin valores reales (P-03)
│   └── wiremock/         Stubs SOAP (3 RUCs normales + 5 fallos)      → ver infra/wiremock/README.md
├── docs/                 Constitución, requerimientos, dominio, ADR y specs → ver docs/README.md
├── scripts/
│   └── validate-docs.cjs Validador reproducible de documentación y Mermaid
└── output/               Evidencias locales, datos de red y posibles issues (NO versionado, P-03)
```

## Levantar el laboratorio

Requisitos: **OpenJDK 25 LTS** (`JAVA_HOME` en JDK 25), **Docker / Docker Compose**, **Node.js** (validación documental y firma JWT local).

### 1. Configurar y levantar la infraestructura (`infra/`)

En el host de infraestructura (**Linux Mint** en Opción A activa, o **Windows** en contingencia Opción B):

```bash
cd infra
cp .env.example .env
# Completar INFRA_HOST (<ip-mint> en Opción A o 127.0.0.1 en Opción B) y contraseñas locales
docker compose config
docker compose up -d
```

Al levantar en Linux Mint, comprobar con `ss -lntp` que los puertos (`5432`, `6379`, `9092`, `8081`) escuchan **solo en `${INFRA_HOST}` y nunca en `0.0.0.0`** (`ADR-007`).

### 2. Ejecutar validaciones y pruebas

Desde la raíz del repositorio:

```powershell
# Validar referencias, matrices, enlaces, secretos y Mermaid en docs/
node scripts/validate-docs.cjs
```

Desde `backend/` (ver detalle completo en [backend/README.md](backend/README.md)):

```powershell
# Pruebas unitarias (*Test) y reglas de arquitectura (ArchUnit) sin Docker
.\mvnw.cmd test

# Suite completa: unitarias + integración (*IT con Testcontainers y Flyway V1)
.\mvnw.cmd verify
```

## Comandos principales

| Ubicación | Comando | Qué hace |
| :--- | :--- | :--- |
| Raíz | `node scripts/validate-docs.cjs` | Valida integridad documental y escribe reporte en `output/` |
| `infra/` | `docker compose up -d` / `docker compose down` | Levanta o detiene Redis, PostgreSQL, Kafka KRaft y WireMock |
| `backend/` | `.\mvnw.cmd test` | Ejecuta `*Test.java` y `CleanArchitectureTest` (rápido, sin Docker) |
| `backend/` | `.\mvnw.cmd verify` | Ejecuta `*Test.java` + `*IT.java` (requiere Docker Desktop) |
| `backend/` | `node scripts/sign-local-jwt.mjs --sub <id> --roles CONSUMER` | Genera un JWT `HS256` local usando `JWT_LOCAL_SECRET` |

## Reglas operativas y seguridad

- **Constitución y fuentes únicas ([`docs/00-constitucion.md`](docs/00-constitucion.md)):** ningún código puede violar `P-01`–`P-06`; la fuente funcional es `F-001` y sus decisiones aprobadas (`DEC-*` / `DEC-P01`–`DEC-P08`).
- **Higiene de secretos y datos locales (`P-03`):** nunca se versionan `.env`, credenciales, claves privadas, IPs reales de red local ni listas de posibles issues; todo material local sensible vive exclusivamente en `output/` (ignorado por `.gitignore`).
- **Esquema de base de datos (`ADR-005`):** Flyway es el único dueño del esquema (`backend/src/main/resources/db/migration/`); no crear ni alterar tablas a mano en PostgreSQL.

Guías de cada parte: [backend/README.md](backend/README.md) · [infra/wiremock/README.md](infra/wiremock/README.md) · [docs/README.md](docs/README.md)

## Estado de la feature

**Feature `001` completada el `2027-01-01`** (checkpoints `C-1`–`C-6`, tareas `T-01`–`T-21`). Los 19 requisitos (`R-01`–`R-19`) están implementados en `backend/` y demostrados por tests unitarios, de integración (Testcontainers/WireMock) y de carga integral (JMeter: `media 8,2–10,4 ms < 50 ms` en las topologías Opción A y Opción B). La guía de estudio del repo está en `output/guia-repo/00-guia-de-estudio.md` (no versionada). Los límites aceptados del MVP (`shortcut:` en código) y las decisiones diferidas (Keycloak, Outbox, frontend) están documentados en [`docs/04-spec/001-verificacion-terceros/plan.md`](docs/04-spec/001-verificacion-terceros/plan.md) §7 y en la spec §7.
