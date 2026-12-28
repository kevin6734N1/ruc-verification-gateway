# ADR-007 · Topología híbrida Windows + laptop secundaria Linux Mint (Docker)

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · en revisión` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `DEC-001`, `DEC-002`, `DEC-P05`, `RNF-01`, `RNF-02`, `RNF-04`, `P-03` |

## Contexto

Se dispone de dos equipos en red local:
- **Laptop principal (Windows):** desarrollo, pruebas, ejecución de la JVM del gateway (`mvn`, OpenJDK `25.0.5.1 LTS`).
- **Laptop secundaria (Linux Mint):** prevista como homelab con Docker Engine + Compose plugin (`DEC-001`).

La idea es descargar de la laptop principal los servicios pesados en contenedores (**Kafka, Redis, PostgreSQL, mock SOAP y, al final, Keycloak**) dejando solo el proceso del gateway corriendo en Windows. Se dispone de **cable Ethernet** para probar la conexión directa en laboratorio.

## Comparativa de topologías

| Criterio | Opción A · Gateway en Windows + dependencias en Mint (preferida para desarrollo) | Opción B · Todo el runtime en Mint (gateway + dependencias en Docker) |
| :--- | :--- | :--- |
| Ergonomía de desarrollo / debug | Alta (IDE, hot-reload y tests en Windows) | Media (requiere rebuild de imagen o remote debug) |
| Consumo de RAM en Windows | Bajo (solo IDE + JVM del gateway) | Mínimo |
| Latencia y riesgo `RNF-01` (`< 50 ms`) | **Bajo/medio por Ethernet; alto por Wi-Fi** (cada `CU-01` hace Redis `GET` + Kafka `acks=all`) | **Menor riesgo:** comunicación interna en red Docker |
| Configuración de Kafka | Requiere `KAFKA_ADVERTISED_LISTENERS` con la IP LAN fija de Mint | Simple (`kafka:9092` dentro de red Compose) |
| Superficie de red / firewall | Hay que abrir puertos `5432`, `6379`, `9092`, `8081` (y `8180` luego) solo a la subred LAN | Solo se expone el puerto HTTP del gateway (y opcionalmente Keycloak) |

## Decisión propuesta

1. **Desarrollo diario:** **Opción A** — correr el gateway en Windows y las dependencias de infraestructura en Docker Compose (`infra/compose.yaml`) sobre la laptop secundaria Linux Mint.
2. **Validación final / demo (opcional):** mantener un servicio o perfil opcional `gateway` en Compose para poder probar **Opción B** si la red LAN/Wi-Fi impide cumplir `RNF-01` (`< 50 ms`) desde Windows.
3. **Keycloak al final (`DEC-001`):** declararlo bajo un `profile: [auth]` en `infra/compose.yaml` para que **no** arranque en el MVP inicial y se active cuando se cierre esa fase.
4. **Higiene operativa:** preparar en Mint únicamente Docker Engine + Compose plugin y una prueba mínima antes de levantar toda la pila.

## Mapa de servicios, hosts, puertos y variables de entorno

Todos los valores secretos van en `.env` (ignorado por Git); solo `infra/.env.example` se versiona sin valores reales (`P-03`).

| Servicio | Ubicación (Opción A) | Puerto host (Mint) | Variable(s) de entorno en gateway | Notas |
| :--- | :--- | :--- | :--- | :--- |
| Gateway (`ruc-verification-gateway` con Camel SOAP + Spring Kafka según ADR-004) | Windows (JVM) | `8080` (local) | `SERVER_PORT=8080`, `JWT_ROLES_CLAIM=roles`, `JWT_LOCAL_SECRET=<en-env>` *(solo perfil `local`, `>= 32` bytes, nunca versionada; `ADR-006`)* | Proceso principal (`backend/`); el perfil `local` con `HS256` no debe convivir con un `ISSUER_URI` real |
| Redis | Mint (Docker) | `6379` | `REDIS_HOST=<ip-mint>`, `REDIS_PORT=6379`, `REDIS_PASSWORD=<en-env>`, `CACHE_TTL_SECONDS=60` | Solo accesible desde LAN |
| PostgreSQL | Mint (Docker) | `5432` | `DB_URL=jdbc:postgresql://<ip-mint>:5432/ruc_gateway`, `DB_USER=<en-env>`, `DB_PASSWORD=<en-env>` | Volumen persistente en Mint |
| Kafka (KRaft) | Mint (Docker) | `9092` (externo LAN) / `29092` (interno Docker) | `KAFKA_BOOTSTRAP_SERVERS=<ip-mint>:9092`, `KAFKA_TOPIC_EVENTS`, `KAFKA_TOPIC_DLT`, `KAFKA_SEND_TIMEOUT_MS` | **Obligatorio** `KAFKA_ADVERTISED_LISTENERS=PLAINTEXT://<ip-mint>:9092`; nombres y valores de topics, número de particiones y valores de `max.block.ms`, `request.timeout.ms`, `delivery.timeout.ms` y `KAFKA_SEND_TIMEOUT_MS` según `ADR-004` |
| Mock SOAP (WireMock) | Mint (Docker) | `8081` | `SOAP_BASE_URL=http://<ip-mint>:8081`, `SOAP_TIMEOUT_MS=3000` | Stubs de `getDatosPrincipales` |
| Keycloak *(diferido, `DEC-001`)* | Mint (Docker, `profile: auth`) | `8180` | `ISSUER_URI=http://<ip-mint>:8180/realms/<realm>` | No arranca en fase inicial MVP; su *realm* debe emitir `roles` planos mediante un *Protocol Mapper* (`ADR-006`) |

```mermaid
flowchart LR
    subgraph WIN["Laptop principal (Windows)"]
        GW["Gateway Spring Boot :8080<br/>Camel SOAP + Spring Kafka (ADR-004)"]
    end
    subgraph MINT["Laptop secundaria (Linux Mint · Docker Compose)"]
        R[("Redis :6379")]
        K["Kafka KRaft :9092"]
        PG[("PostgreSQL :5432")]
        WM["WireMock SOAP :8081"]
        KC["Keycloak :8180<br/>(perfil auth · diferido)"]
    end
    GW -->|"GET / SET / DEL"| R
    GW -->|"Produce / Consume"| K
    GW -->|"INSERT / SELECT"| PG
    GW -->|"SOAP POST"| WM
    GW -. "JWKS / ISSUER_URI (fase final)" .-> KC
```

## Consecuencias y riesgos

- **IP dinámica en LAN (DHCP):** si la IP de Mint cambia, se rompen `REDIS_HOST`, `DB_URL`, `SOAP_BASE_URL` y `KAFKA_ADVERTISED_LISTENERS`. Mitigación: reserva DHCP en el router o nombre mDNS/hosts local (`mint-lab.local`).
- **Seguridad en LAN (`P-03`):** restringir puertos en `ufw` de Mint solo a la IP/subred local; no exponer PostgreSQL, Redis ni Kafka a redes públicas.
- **Medición `RNF-01` (`< 50 ms`) y concurrencia:** probar Opción A conectando ambos equipos por **cable Ethernet** y medir con JMeter (`backend/perf/`); mantener Opción B como respaldo si hiciera falta comparar latencia interna.
- **Alcance MVP y seguridad local (`ADR-006`, `P-03`):** ni `frontend/` ni `Keycloak` (`profile: auth`) arrancan en la fase inicial del laboratorio. En perfil `local`, `JWT_LOCAL_SECRET` vive solo en `.env` (nunca versionada ni con default en `application*.yml`); al activar Keycloak, el *realm* debe emitir `roles` planos vía *Protocol Mapper* y desactivar el perfil `local`.

## Para aprobar

Confirmar: (1) si se adopta **Opción A** para desarrollo con perfil opcional para **Opción B**, (2) la asignación de IP fija / nombre de host de Mint (sin publicar IPs personales si no corresponde versionarlas; usar `<ip-mint>` en repo), y (3) puertos elegidos (`6379`, `5432`, `9092`, `8081`, `8180` futuro).
