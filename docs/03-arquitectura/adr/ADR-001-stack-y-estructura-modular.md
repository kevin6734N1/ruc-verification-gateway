# ADR-001 · Stack base y estructura de carpetas

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · en revisión` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `P-01`, `P-02`, `P-04`, `RNF-05`, `F-001 p.3 §6` |

## Contexto

`F-001 p.3 §6` sugiere Java 25 LTS, Spring Boot 4.x, Apache Camel, Redis, Kafka, PostgreSQL y OpenAPI como escenario técnico de soporte, aún sin aprobar (`docs/03-arquitectura/README.md`). En la laptop principal (Windows) están instalados OpenJDK `25.0.5.1 LTS` (Temurin), Apache Maven `3.9.16`, Node `v26.12.1` y Docker Desktop. El repositorio aún no contiene código de aplicación.

## Decisión propuesta

1. **Stack base:** Java 25 LTS (recomendado por estar instalado Temurin `25.0.5.1 LTS` y sugerido en `F-001 p.3 §6`; **Java 21 LTS** queda como respaldo si Spring Boot o Camel presentaran incompatibilidad) + Spring Boot 4.x (**`4.1.2` vs `4.2` pendiente de revisión de Kevin**) + Maven (`3.9.x`, idealmente con `mvnw`) + Springdoc OpenAPI 3.
2. **Pruebas:** JUnit 5 (unitarias e integración), ArchUnit (reglas de arquitectura `P-01`), **JMeter** (carga y concurrencia en laboratorio). **Playwright** queda anotado para pruebas E2E cuando exista `frontend/` (fuera del alcance de este MVP).
3. **Arquitectura:** **Arquitectura Limpia (Clean Architecture)** en un **único módulo Maven** con tres anillos pragmáticos (`domain` → `application` → `infrastructure`), donde toda dependencia apunta hacia adentro. Los **puertos** (interfaces) viven en `domain/port/`; los **casos de uso**, en `application/`; los **adaptadores**, en `infrastructure/`.
4. **Orden de carpetas sugerido en la raíz del repositorio:**

> **Nota sobre mayúsculas/minúsculas:** la carpeta documental actual del repositorio es **`docs/`** en minúscula (`scripts/validate-docs.cjs` y enlaces relativos dependen de esa ruta). Se sugiere mantener minúsculas en **`backend/`** y **`frontend/`** para evitar discrepancias de *case-sensitivity* en Linux Mint; si prefieres mayúsculas en `backend/` y `frontend/`, confírmalo antes del scaffolding. **`frontend/`** queda fuera del alcance de este MVP (junto con Keycloak) y se reserva para una interfaz básica futura.

```text
ruc-verification-gateway/
├── backend/                       # Servicio gateway RUC (único módulo Maven en este MVP)
│   ├── perf/                      # Planes JMeter (.jmx) para pruebas de concurrencia/carga
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/<paquete-base>/
│   │   │   │   ├── domain/
│   │   │   │   │   ├── model/     # Value objects (Ruc), entidades/records, enums, cálculo métricas
│   │   │   │   │   └── port/      # Puertos: CachePort, PadronPort, EventPublisherPort, AuditRepositoryPort, ClockPort
│   │   │   │   ├── application/   # Casos de uso CU-01..CU-05 (orquestación, latenciaMs, idempotencia)
│   │   │   │   └── infrastructure/
│   │   │   │       ├── config/    # Wiring Spring, propiedades tipadas (TTL, timeout, tópicos)
│   │   │   │       ├── rest/      # Controladores REST, DTOs, ProblemDetailAdvice, SecurityFilterChain
│   │   │   │       ├── soap/      # Adaptador Apache Camel getDatosPrincipales (ADR-002)
│   │   │   │       ├── cache/     # Adaptador RedisCacheAdapter (ADR-003)
│   │   │   │       ├── messaging/ # Productor y consumidor Kafka + DLT (ADR-004)
│   │   │   │       └── persistence/ # Repositorio PostgreSQL (ADR-005)
│   │   │   └── resources/
│   │   │       ├── application.yml
│   │   │       └── db/migration/  # Migraciones SQL V1__... (si se aprueba Flyway en ADR-005)
│   │   └── test/
│   │       └── java/<paquete-base>/
│   │           ├── architecture/  # Regla ArchUnit: Clean Architecture y P-01 / RNF-05
│   │           ├── domain/        # Tests unitarios puros (Ruc, métricas DEC-P04)
│   │           ├── application/   # Tests de casos de uso con dobles en memoria
│   │           └── integration/   # Tests integración (WireMock, Redis, Kafka, PostgreSQL, mockJwt)
│   ├── pom.xml
│   └── mvnw / mvnw.cmd
├── frontend/                      # FUERA DE ALCANCE MVP (futuro UI básico + E2E con Playwright)
├── docs/                          # Constitución, requerimientos, dominio, ADR y specs (ruta actual)
│   └── 03-arquitectura/adr/       # ADR-001 .. ADR-007
├── infra/                         # Docker Compose de servicios externos (ADR-007) y stubs WireMock
│   ├── compose.yaml               # Redis, Kafka (KRaft), PostgreSQL, WireMock SOAP; perfil auth (Keycloak)
│   ├── .env.example               # Plantilla sin valores reales (P-03)
│   └── wiremock/                  # Escenarios normal (~1.2s), not-found, lento (>3s), 5xx y XML roto
└── scripts/                       # Utilidades del repo (validate-docs.cjs)
```

## Alternativas descartadas

- **Multi-módulo Maven (`domain/`, `app/`, `infra/`):** mayor fricción de POMs y build para un único desplegable MVP; ArchUnit ya bloquea imports prohibidos (`P-01`).
- **Gradle:** Maven `3.9.16` ya está instalado en el entorno.
- **Separar el gateway en microservicios (p. ej. consumidor de auditoría aparte):** innecesario para el MVP de laboratorio; un mismo desplegable ejecuta API y `@KafkaListener` con desacoplamiento temporal (`RNF-04`).

## Consecuencias y riesgos

- Un solo `pom.xml` dentro de `backend/` simplifica compilación, tests y empaquetado local, y deja listo el repo para sumar `frontend/` más adelante sin reestructurar.
- **Riesgo de sobre-capas en Clean Architecture:** si se añaden mappers/DTOs redundantes entre `domain` y `application` para un MVP de 4 endpoints, el código se infla sin ganar claridad; usar 3 anillos pragmáticos (`domain` / `application` / `infrastructure`) evita ese exceso manteniendo el principio de inversión de dependencias.
- **Riesgo de compatibilidad:** verificar Spring Boot `4.1.2` vs `4.2` junto con Java 25 LTS y Apache Camel (`ADR-002`), Springdoc OpenAPI y ArchUnit al inicializar `pom.xml`.

## Para aprobar

Confirmar: (1) Java 25 LTS (recomendado) vs Java 21 LTS, (2) Spring Boot `4.1.2` vs `4.2`, (3) `<paquete-base>` (`groupId` / `artifactId`), y (4) convención de minúsculas (`backend/`, `frontend/`, `docs/`) vs mayúsculas en las carpetas nuevas.
