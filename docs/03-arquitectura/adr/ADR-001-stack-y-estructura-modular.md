# ADR-001 · Stack base y estructura de carpetas

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-27 · enmendado 2026-12-28` |
| Fecha | `2026-12-27 · enmendado 2026-12-28` |
| Dueño | Kevin |
| Requisitos | `P-01`, `P-02`, `P-04`, `RNF-05`, `F-001 p.3 §6` |

## Contexto

`F-001 p.3 §6` sugiere Java 25 LTS, Spring Boot 4.x, Apache Camel para SOAP/XML, Spring Kafka para mensajería, Redis, PostgreSQL y OpenAPI como escenario técnico de soporte. Su adopción se formaliza mediante los ADR aplicables; la mensajería quedó formalizada en `ADR-004` (`docs/03-arquitectura/README.md`). En la laptop principal (Windows) están instalados OpenJDK `25.0.5.1 LTS` (Temurin), Apache Maven `3.9.16`, Node `v26.12.1` y Docker Desktop. El repositorio aún no contiene código de aplicación.

## Decisión

1. **Stack base (aprobado):** Java 25 LTS + Spring Boot 4.1.3 + Apache Camel 4.22.3 LTS (`camel-spring-boot-starter`, solo adaptación SOAP/XML según `ADR-002`) + **Spring Kafka** para mensajería (detalle en `ADR-004`) + Maven (`3.9.x`, idealmente con `mvnw`) + Springdoc OpenAPI 3. Java 21 LTS solo sería respaldo si una dependencia específica lo exigiera. **Coordenadas Maven:** `groupId=dev.kevin.ruc`, `artifactId=ruc-verification-gateway`; el paquete base permanece en `dev.kevin.ruc`.
2. **Pruebas (suite completa):** JUnit 5 (unitarias), **Testcontainers** sobre Docker Desktop en Windows + WireMock + `mockJwt()` (integración aislada con ciclo de vida efímero por corrida, ejercitando Flyway `V1`, trigger de inmutabilidad e idempotencia por `eventId` de `ADR-005` sin saturar Mint), **ArchUnit** (reglas de arquitectura `P-01`), **JMeter** (carga y concurrencia en laboratorio contra el homelab, `ADR-007`) y **Playwright** (E2E, diferido para cuando exista `frontend/`, fuera del alcance de este MVP).
3. **Arquitectura:** **Arquitectura Limpia (Clean Architecture)** en un **único módulo Maven** con tres anillos pragmáticos (`domain` → `application` → `infrastructure`), donde toda dependencia apunta hacia adentro. **Regla de puertos:** cada puerto vive junto a su consumidor. Los puertos de salida que solo usa la capa de aplicación (`CachePort`, `PadronPort`, `EventPublisherPort`, `AuditRepositoryPort`) viven en `application/port/out/`; los puertos de entrada que consumen los controladores REST, en `application/port/in/`. **`ClockPort` se conserva en `domain/port/` por ahora**, para inyectar un reloj falso en reglas de dominio que dependan de hora o TTL; su alcance se precisa abajo. Los **casos de uso**, en `application/service/`; los **adaptadores**, en `infrastructure/`. `domain` no contiene interfaces de infraestructura ni se crea `domain/service/` en este MVP.
4. **Orden de carpetas sugerido en la raíz del repositorio:**

> **Nota sobre mayúsculas/minúsculas:** la carpeta documental actual del repositorio es **`docs/`** en minúscula (`scripts/validate-docs.cjs` y enlaces relativos dependen de esa ruta). La convención reflejada en el borrador es mantener minúsculas en **`backend/`**, **`frontend/`**, **`docs/`** y en el paquete base **`dev.kevin.ruc`** (ruta **`dev/kevin/ruc`**), para evitar discrepancias de *case-sensitivity* en Linux Mint. **`frontend/`** queda fuera del alcance de este MVP (junto con Keycloak) y se reserva para una interfaz básica futura.

```text
ruc-verification-gateway/
├── backend/                       # Servicio gateway RUC (único módulo Maven en este MVP)
│   ├── perf/                      # Planes JMeter (.jmx) para pruebas de concurrencia/carga
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/dev/kevin/ruc/
│   │   │   │   ├── domain/
│   │   │   │   │   ├── model/     # Value objects (Ruc), entidades/records, enums, cálculo métricas
│   │   │   │   │   └── port/      # ClockPort, conservado por ahora para hora/TTL de dominio
│   │   │   │   ├── application/
│   │   │   │   │   ├── port/
│   │   │   │   │   │   ├── in/    # Puertos de entrada que consumen los controladores REST
│   │   │   │   │   │   └── out/   # CachePort, PadronPort, EventPublisherPort, AuditRepositoryPort
│   │   │   │   │   └── service/   # Casos de uso CU-01..CU-05 (orquestación, latenciaMs, idempotencia)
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
│   │       └── java/dev/kevin/ruc/
│   │           ├── architecture/  # Regla ArchUnit: Clean Architecture y P-01 / RNF-05
│   │           ├── domain/        # Tests unitarios puros (Ruc, métricas DEC-P04)
│   │           ├── application/   # Tests de casos de uso con dobles en memoria
│   │           └── integration/   # Tests integración con Testcontainers (Redis, Kafka, PostgreSQL), WireMock y mockJwt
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

> **Mensajería:** las carpetas, pruebas y servicios Kafka mostrados arriba se rigen por `ADR-004`.

> **Alcance de `ClockPort`:** se conserva en `domain/port/` por ahora para que las reglas de dominio que dependan de hora o TTL puedan recibir un reloj falso en tests, en lugar de llamar directamente a `Instant.now()`. No es el reloj de `latenciaMs`: esta se mide en `application/service` con un reloj monotónico (`System.nanoTime()`) según `DEC-P04`, y el cálculo de métricas opera sobre `latenciaMs` ya medido. La necesidad concreta del puerto en dominio se revisará al implementar la regla de TTL; no se crea `domain/service/` por anticipado.

## Alternativas descartadas

- **Multi-módulo Maven (`domain/`, `app/`, `infra/`):** mayor fricción de POMs y build para un único desplegable MVP; ArchUnit ya bloquea imports prohibidos (`P-01`).
- **Gradle:** Maven `3.9.16` ya está instalado en el entorno.
- **Separar el gateway en microservicios (p. ej. consumidor de auditoría aparte):** innecesario para el MVP de laboratorio; un mismo desplegable ejecuta la API y un consumidor de eventos mediante `@KafkaListener` con desacoplamiento temporal (`RNF-04`, `ADR-004`).

## Consecuencias y riesgos

- Un solo `pom.xml` dentro de `backend/` simplifica compilación, tests y empaquetado local, y deja listo el repo para sumar `frontend/` más adelante sin reestructurar.
- **Riesgo de sobre-capas en Clean Architecture:** si se añaden mappers/DTOs redundantes entre `domain` y `application` para un MVP de 4 endpoints, el código se infla sin ganar claridad; usar 3 anillos pragmáticos (`domain` / `application` / `infrastructure`) evita ese exceso manteniendo el principio de inversión de dependencias.
- **Riesgo de compatibilidad:** la combinación aprobada es Java 25 LTS + Spring Boot 4.1.3 + Camel 4.22.3 LTS + Spring Kafka; validar la convergencia de dependencias, Springdoc OpenAPI y ArchUnit al inicializar `pom.xml`.

## Decisiones de cierre y enmiendas

No quedan abiertas las preguntas sobre coordenadas Maven, ubicación actual de `ClockPort` o creación de `domain/service`: quedan fijadas en la sección **Decisión**. `domain/service/` solo se reevaluará si aparece una regla pura que cruce varios modelos del dominio; los casos de uso siguen en `application/service/`.

- **Enmienda `2026-12-28` (aprobada por Kevin junto con `ADR-007`):** se incorpora **Testcontainers** en Windows en la estrategia de pruebas para aislar datos y ciclo de vida en integración (completando las 5 capas: unitarias, integración, arquitectura, carga y E2E diferido).
