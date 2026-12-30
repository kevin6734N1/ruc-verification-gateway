# ADR-007 · Topología híbrida Windows + laptop secundaria Linux Mint (Docker)

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-28 · enmendado 2026-12-28 y 2026-12-30` |
| Fecha | `2026-12-28` |
| Dueño | Kevin |
| Requisitos | `DEC-001`, `DEC-002`, `DEC-P05`, `RNF-01`, `RNF-02`, `RNF-04`, `P-03` |

## Contexto

El laboratorio dispone de dos equipos: **Windows (`16 GB RAM`)** para desarrollo, JVM del gateway (`OpenJDK 25.0.5.1 LTS`) y Docker Desktop, y **Linux Mint (`12 GB RAM` / `11 GiB` útiles, `6` núcleos)** con Docker `29.1.3` + Compose `2.40.3` (`DEC-001`).

- **Conectividad Ethernet verificada (2026-12-28, evidencia en `output/`):** enlace Ethernet directo `1 Gbps` configurado con subred estática punto-a-punto sin alterar la ruta predeterminada de Wi-Fi en ninguno de los dos equipos (`50/50` pings sin pérdida; mínimo `0 ms`, media `1 ms`, máximo `3 ms`; SSH operativo sobre Ethernet).
- **Capacidad y puertos en Mint verificados (2026-12-28):** tras detener los contenedores ajenos descartables (`0` contenedores activos), Mint dispone de **`7,9 GiB` de RAM libres** (`0 B` swap) y los puertos **`5432`, `6379`, `9092`, `8081` y `8180` libres** (`ss -lnt` solo muestra `:22` en `0.0.0.0`).

## Comparativa de topologías

| Criterio | Opción A · Gateway en Windows + infraestructura en Mint *(seleccionada)* | Opción B · Todo en Windows `16 GB RAM` con Docker Desktop *(contingencia)* |
| :--- | :--- | :--- |
| Uso de recursos | Descarga la infraestructura de Windows; corre 4 contenedores en Mint (`7,9 GiB` RAM disponibles) | Todo corre en Windows (`16 GB RAM`); descarga totalmente a Mint |
| Latencia `RNF-01` (`< 50 ms`) | Red Ethernet verificada en `0–3 ms` (media `1 ms`); `RNF-01` pendiente de medir con JMeter | Loopback `127.0.0.1`; produce/consume Kafka pendiente de validar |
| Complejidad operativa | IP estática punto-a-punto ya operativa y bind explícito en `${INFRA_HOST}` | Reutiliza el mismo `infra/compose.yaml` con `INFRA_HOST=127.0.0.1`, sin `Dockerfile` ni Actuator |

## Decisión

1. **Topología activa (Opción A) y contingencia (Opción B):** correr el gateway JVM en Windows y 4 contenedores MVP (`redis`, `postgres`, `kafka`, `wiremock`) en Mint bajo un proyecto Compose aislado (`name: ruc-gateway`). Si `RNF-01` falla en JMeter o Mint se satura, conmutar a Windows levantando el mismo `infra/compose.yaml` con `INFRA_HOST=127.0.0.1`. No se crean `Dockerfile`, servicio `gateway` en Compose ni Actuator en este MVP.
2. **Enlace Ethernet directo:** mantener la subred estática punto-a-punto entre ambas interfaces Ethernet **sin puerta de enlace ni DNS** para no alterar Wi-Fi. En archivos versionados solo se usa `<ip-mint>` / `${INFRA_HOST}`; las IPs reales y secretos viven en `.env` local excluido por `.gitignore` (`P-03`).
3. **Aislamiento y seguridad de `infra/compose.yaml` (`P-03`):** publicar los puertos del gateway exclusivamente en `${INFRA_HOST}` (nunca `0.0.0.0`, ya que Docker inserta reglas en `iptables` que eluden `ufw`), verificar con `ss -lnt` / `ss -lntp` al levantar la pila y no ejecutar limpiezas globales de Docker. Esta garantía aplica a `infra/compose.yaml` (no sustituye la higiene del host ni de `ufw`).
4. **Servicios MVP y Kafka KRaft:**
   - `redis` arranca con `--requirepass`; `postgres` usa BD `ruc_gateway` con volumen persistente propio; `wiremock` monta `infra/wiremock/` (`ADR-002`).
   - `kafka` corre en KRaft (broker único, replicación `1`) separando bind interno y anuncio externo: `KAFKA_LISTENERS=INTERNAL://:29092,EXTERNAL://:9092,CONTROLLER://:29093` (host vacío equivalente a `0.0.0.0` dentro del contenedor, requerido por `apache/kafka:3.9.0`) y `KAFKA_ADVERTISED_LISTENERS=INTERNAL://kafka:29092,EXTERNAL://${INFRA_HOST}:9092` (sin publicar `29093` al host). Spring Kafka (`KafkaAdmin`/`NewTopic`) crea `ruc.verification.events` (`3` particiones) y `.dlt` (`ADR-004`) sin contenedor `kafka-init`.
   - **Keycloak (`DEC-001`):** puerto `8180` y `profile: [auth]` quedan reservados; no se declara en `compose.yaml` durante el MVP inicial.
5. **Frontera de pruebas:** Mint atiende ejecución manual, Swagger (`local`), curl y JMeter (`backend/perf/`). Las pruebas automatizadas de integración corren en Windows con **Testcontainers** para aislar datos y ciclo de vida efímero por corrida sin saturar Mint; deben ejercitar explícitamente Flyway `V1`, el trigger de inmutabilidad y la idempotencia por `eventId` (`ADR-005`).

## Mapa de servicios, puertos y variables

Secretos e `INFRA_HOST` van solo en `.env` (ignorado); solo `infra/.env.example` se versiona sin valores reales (`P-03`).

| Servicio | Enlace / puerto | Variables en gateway | Notas |
| :--- | :--- | :--- | :--- |
| Gateway (`backend/`) | `8080` (Windows) | `SERVER_PORT=8080`, `JWT_ROLES_CLAIM=roles`, `JWT_LOCAL_SECRET=<en-env>` *(solo `local`, `>= 32` bytes)* | Camel SOAP (`ADR-002`) + Spring Kafka (`ADR-004`); perfil `local` `HS256` incompatible con `ISSUER_URI` real (`ADR-006`) |
| Redis | `${INFRA_HOST}:6379` | `REDIS_HOST=<ip-mint>`, `REDIS_PORT=6379`, `REDIS_PASSWORD=<en-env>`, `CACHE_TTL_SECONDS=60` | `--requirepass` obligatorio (`ADR-003`) |
| PostgreSQL | `${INFRA_HOST}:5432` | `DB_URL=jdbc:postgresql://<ip-mint>:5432/ruc_gateway`, `DB_USER=<en-env>`, `DB_PASSWORD=<en-env>` | Volumen propio; esquema `V1` con Flyway (`ADR-005`) |
| Kafka (KRaft) | `${INFRA_HOST}:9092` / `29092` interno | `KAFKA_BOOTSTRAP_SERVERS=<ip-mint>:9092`, `KAFKA_TOPIC_EVENTS=ruc.verification.events`, `KAFKA_TOPIC_DLT=ruc.verification.events.dlt`, `KAFKA_SEND_TIMEOUT_MS=5500`, `KAFKA_GROUP_ID=ruc-verification-audit`, `KAFKA_LISTENER_AUTO_STARTUP=true` | `KAFKA_LISTENERS` con host vacío (`:puerto`), `KAFKA_ADVERTISED_LISTENERS` en `${INFRA_HOST}`; timeouts/acks en `ADR-004` |
| WireMock | `${INFRA_HOST}:8081` | `SOAP_BASE_URL=http://<ip-mint>:8081`, `SOAP_TIMEOUT_MS=3000` | Stubs `getDatosPrincipales` (`ADR-002`) |
| Keycloak *(diferido)* | `${INFRA_HOST}:8180` *(reservado)* | `ISSUER_URI=http://<ip-mint>:8180/realms/<realm>` | Fase `auth`; *realm* debe emitir `roles` planos (`ADR-006`) |

```mermaid
flowchart LR
    subgraph WIN["Windows (16 GB RAM)"]
        GW["Gateway :8080 (JVM)"]
        TC["Testcontainers (integración aislada)"]
    end
    subgraph MINT["Linux Mint (12 GB RAM · Ethernet 1 Gbps)"]
        R[("Redis :6379")]
        K["Kafka KRaft :9092"]
        PG[("PostgreSQL :5432")]
        WM["WireMock :8081"]
        KC["Keycloak :8180 (diferido)"]
    end
    GW --> R
    GW --> K
    GW --> PG
    GW --> WM
    GW -. "fase auth" .-> KC
```

## Riesgos y verificaciones de montaje

- **Kafka en ambos modos:** al crear `infra/compose.yaml`, validar produce/consume desde Windows tanto con `<ip-mint>` (Opción A) como con `127.0.0.1` (contingencia Opción B) antes de dar la contingencia por probada.
- **Sockets y firewall:** comprobar con `ss -lntp` que los 4 contenedores escuchen solo en `${INFRA_HOST}` (nunca `0.0.0.0`) y revisar `ufw` en Mint.
- **`RNF-01` (`< 50 ms`):** el ping Ethernet (`0–3 ms`) solo valida la red; el cumplimiento de `RNF-01` (HTTP completo `HIT_CACHE`, incluida publicación Kafka) solo se declara con JMeter (`backend/perf/`).

## Aprobación

**ADR aprobado formalmente por Kevin el `2026-12-28`**, junto con las enmiendas atómicas en `ADR-001` (Testcontainers en Windows para pruebas de integración aisladas) y `ADR-006` §3 (alineación de la contingencia en Windows sin `Dockerfile` ni Actuator).

## Enmiendas

- **Enmienda `2026-12-28` · bind de `KAFKA_LISTENERS` con host vacío (aprobada por Kevin):** en `infra/compose.yaml`, `KAFKA_LISTENERS` usa host vacío (`:puerto`) porque `apache/kafka:3.9.0` deriva `advertised.listeners` del controller desde su bind y rechaza el arranque si se especifica `0.0.0.0` explícito. Dentro del contenedor sigue escuchando en todas las interfaces y `KAFKA_ADVERTISED_LISTENERS` queda exactamente `INTERNAL://kafka:29092,EXTERNAL://${INFRA_HOST}:9092`; topología intacta y produce/consume verificado en Opción A (`<ip-mint>`) y Opción B (`127.0.0.1`).
- **Enmienda `2026-12-30` · variables del consumidor de auditoría (aprobada por Kevin):** el listener de `CU-05` (`ADR-004`) añade dos variables del proceso JVM del gateway a la fila Kafka del mapa de servicios: `KAFKA_GROUP_ID` (grupo del consumer de auditoría; default `ruc-verification-audit`) y `KAFKA_LISTENER_AUTO_STARTUP` (default `true`; con `false` el container arranca detenido, usado por los contextos P1 sin persistencia y necesario para el rearranque controlado tras la parada por fallo de recuperación en DLT de la enmienda `2026-12-30` de `ADR-004`). No se añaden como variables activas en `infra/.env.example`: ese archivo es solo para Compose y el gateway corre aparte en Windows.
