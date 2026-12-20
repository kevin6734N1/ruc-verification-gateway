# CU — Casos de uso

Estado: `aprobado (Kevin · 2026-12-20)`. Los diagramas son vistas de estos flujos; este documento es su fuente textual.

## CU-01 · Verificar contribuyente

| Campo | Definición |
| :--- | :--- |
| Actor principal | Sistema consumidor interno |
| Objetivo | Obtener la situación normalizada de un tercero y el origen del dato |
| Precondición | Consumidor autenticado según `DEC-001` con rol `CONSUMER` (`DEC-P02`) |
| RF / RN | `RF-01`–`RF-04`, `RF-06`, `RF-11`, `RF-12` · `RN-01`–`RN-07`, `RN-11`, `RN-15`, `RN-16` |
| Fuente | `F-001 p.2 §3.1–3.5`; `F-001 p.2 §4` |
| Diagrama | `D-001 · bloque Mermaid en esta sección` |

**Flujo principal**

1. El consumidor solicita la verificación de un RUC.
2. El gateway valida las 11 posiciones numéricas (`RN-01`).
3. Busca una respuesta válida y vigente en memoria temporal (`RN-03`).
4. Si existe, devuelve los datos con origen `HIT_CACHE` y publica el evento (`RN-07`, `RN-11`).
5. Si no existe o expiró, invoca al padrón con timeout y normaliza la respuesta (`RN-04`).
6. Si la respuesta es válida, la almacena con TTL, devuelve origen `FETCHED_SOAP` y publica el evento (`RN-05`, `RN-07`, `RN-11`).

**Flujos alternos y de error**

- **RUC inválido:** rechaza antes de caché, padrón o evento (`RN-02`).
- **Fallo, timeout o XML inesperado:** notifica el error, no almacena en caché y publica el evento fallido (`RN-06`, `RN-07`).
- **RUC válido pero inexistente:** responde `404 Not Found`, no almacena en caché y publica evento con `estadoOperacion` = `NOT_FOUND` (`DEC-P03`, `DEC-P06`).
- **Campos normalizados:** mapeo mock desde `getDatosPrincipales` aprobado en `DEC-P01`.
- **Estado de operación y códigos de error:** `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT` y códigos HTTP `ProblemDetail` (`200`, `400`, `401`, `403`, `404`, `502`, `504`) aprobados en `DEC-P06`.

**Postcondición:** el consumidor recibe una respuesta y toda verificación aceptada deja un evento para `CU-05`; la persistencia histórica ocurre de forma asíncrona.

### D-001

**Flujo de verificación.** Vista Mermaid derivada de `CU-01`, `RN-01`–`RN-07` y `RN-11`; no añade reglas.

```mermaid
flowchart TD
    A([Solicitud RUC<br/>CU-01]) --> B{RUC válido?}
    B -- "No · RN-02" --> C([Rechazar RUC<br/>sin caché, SOAP ni evento])
    B -- "Sí" --> D{Caché vigente?}
    D -- "Sí · RN-03" --> E([Responder HIT_CACHE<br/>+ evento])
    D -- "No o expiró" --> F[Consultar padrón<br/>SOAP con timeout · RN-04]
    F --> G{XML válido?}
    G -- "Sí · RN-05" --> H[Guardar con TTL<br/>y responder FETCHED_SOAP + evento]
    G -- "No · fallo o timeout · RN-06" --> I([Responder error 502/504<br/>sin caché + evento fallido])
    G -- "No existe · DEC-P03" --> J([Responder 404 NOT_FOUND<br/>sin caché + evento NOT_FOUND])
```

El contrato de respuesta, estados y códigos HTTP siguen `DEC-P01`, `DEC-P03` y `DEC-P06`.

## CU-02 · Invalidar entrada de caché

| Campo | Definición |
| :--- | :--- |
| Actor principal | Operador / administrador de plataforma |
| Objetivo | Forzar una lectura fresca de un RUC antes del vencimiento del TTL |
| Precondición | Operador autenticado con rol `ADMIN` (`DEC-P02`) |
| RF / RN | `RF-05`, `RF-11` · `RN-01`, `RN-10`, `RN-15` |
| Fuente | `F-001 p.2 §3.6`; `F-001 p.2 §4` |
| Diagrama | `D-002 · bloque Mermaid en esta sección` |

**Flujo principal**

1. El operador solicita invalidar un RUC mediante `DELETE /api/v1/taxpayers/{ruc}/cache`.
2. El gateway valida autenticación y autorización (`ADMIN`, `DEC-P02`) antes de validar el formato.
3. Valida el formato del RUC (`RN-01`).
4. Elimina solamente la entrada temporal de ese RUC (`RN-10`).
5. Responde `204 No Content` tanto si existía como si ya estaba ausente (`DEC-P03`); la siguiente `CU-01` consulta al padrón.

**Flujos alternos:** operador no autorizado (`401`/`403`) o RUC inválido (`400`) → rechazo sin eliminar entradas. Entrada inexistente → `204 No Content` idempotente (`DEC-P03`).

### D-002

**Flujo de invalidación.** Vista Mermaid derivada de `CU-02`, `RN-01`, `RN-10` y `RN-15`.

```mermaid
flowchart TD
    A([Invalidar RUC<br/>CU-02 · DELETE]) --> B{Autorizado? ADMIN}
    B -- "No · DEC-P02" --> C([Rechazar 401/403<br/>sin eliminar entradas])
    B -- "Sí" --> D{RUC válido?}
    D -- "No · RN-01" --> E([Rechazar 400<br/>sin eliminar entradas])
    D -- "Sí" --> F[Eliminar solo esta entrada<br/>si existe · RN-10]
    F --> G([Responder 204 No Content<br/>siguiente lectura fresca · DEC-P03])
```

La respuesta idempotente (`204 No Content`) cuando la entrada no existe sigue `DEC-P03`; la matriz de roles, `DEC-P02`.

## CU-03 · Consultar historial de auditorías

| Campo | Definición |
| :--- | :--- |
| Actor principal | Operador / administrador de plataforma |
| Objetivo | Revisar la trazabilidad de verificaciones |
| Precondición | Operador autenticado con rol `ADMIN` (`DEC-P02`) |
| RF / RN | `RF-09`, `RF-11` · `RN-12`, `RN-13`, `RN-15` |
| Fuente | `F-001 p.2 §3.6`; `F-001 p.2 §4` |

**Flujo principal:** solicitar `GET /api/v1/audits?page=0&size=20` (máximo `size=100`); recibir `{ items, page, size, totalElements, totalPages }` según `DEC-P05`.

**Alternativas:** página vacía (lista `items` vacía) o parámetros inválidos (`400`).

**Límite:** sin filtros ni ordenaciones adicionales fuera de lo aprobado en `DEC-P05`.

## CU-04 · Consultar métricas operativas

| Campo | Definición |
| :--- | :--- |
| Actor principal | Operador / administrador de plataforma |
| Objetivo | Evaluar volumen, resultados, caché y latencia |
| Precondición | Operador autenticado con rol `ADMIN` (`DEC-P02`) |
| RF / RN | `RF-10`, `RF-11` · `RN-14`, `RN-15` |
| Fuente | `F-001 p.2 §3.6`; `F-001 p.2 §4` |

**Flujo principal:** solicitar `GET /api/v1/stats`; recibir `volumenTotal`, `distribucionPorEstado`, `tasaCacheHit` y `latenciaPromedioMs` sobre todo el histórico acumulado según las fórmulas de `DEC-P04`.

## CU-05 · Procesar evento de auditoría

| Campo | Definición |
| :--- | :--- |
| Actor principal | Servicio de auditoría asíncrona |
| Objetivo | Consolidar el historial sin duplicados ni bloqueo por mensajes defectuosos |
| Precondición | Evento publicado por `CU-01` |
| RF / RN | `RF-07`, `RF-08` · `RN-07`–`RN-09`, `RN-12` |
| Fuente | `F-001 p.1 §2`; `F-001 p.2 §3.5`; `F-001 p.3 §4` |
| Diagrama | `D-003 · bloque Mermaid en esta sección` |

**Flujo principal**

1. Recibir el evento.
2. Comprobar que sea legible y válido.
3. Buscar si su `eventId` ya fue procesado.
4. Si es nuevo, persistir una sola vez el registro inmutable.
5. Continuar con los demás eventos.

**Flujos alternos**

- **Mensaje corrupto o ilegible:** desviar a DLT y continuar (`RN-09`).
- **`eventId` duplicado:** no crear otro registro (`RN-08`).
- **Fallo de persistencia:** ejecutar 3 reintentos con espera exponencial corta (`1s`, `2s`, `4s`); si persiste, desviar a DLT con el motivo del error (`DEC-P07`).

**Postcondición:** como máximo existe un registro histórico por `eventId`; los mensajes defectuosos o irrecuperables quedan aislados en DLT.

### D-003

**Procesamiento de auditoría.** Vista Mermaid derivada de `CU-05`, `RN-07`–`RN-09`, `RN-12` y `DEC-P07`.

```mermaid
flowchart TD
    A([Evento recibido<br/>CU-05]) --> B{Mensaje legible?}
    B -- "No · RN-09" --> C[Enviar a DLT<br/>y continuar]
    B -- "Sí" --> D{eventId existe?}
    D -- "Sí · RN-08" --> E([Ignorar duplicado<br/>no persistir])
    D -- "No" --> F[Persistir historial<br/>una vez · inmutable]
    F --> H{Persistencia OK?}
    H -- "Sí" --> G([Fin del evento<br/>continuar con los demás eventos])
    H -- "No · DEC-P07" --> I[Reintentar hasta 3 veces<br/>1s, 2s, 4s; si falla enviar a DLT]
```
