# EST — Estados de dominio

Estado: `aprobado (Kevin · 2026-12-20)`. Son **estados lógicos de procesamiento**, no enumeraciones ni tablas físicas. Sus nombres y transiciones se derivan de `F-001`, las `RN-*` y `DEC-P07`.

## EST-01 · Ciclo de vida de EntradaCache

- **Entidad:** `ENT-002`.
- **Reglas:** `RN-03`–`RN-06`, `RN-10`.
- **Origen:** `F-001 p.2 §3.2–3.4`; `F-001 p.2 §3.6`; `F-001 p.3 §5`.

| Estado | Significado lógico | Origen / límite |
| :--- | :--- | :--- |
| `AUSENTE` | No hay una entrada vigente disponible para responder. Es el estado inicial de modelado y el resultado de invalidar una entrada vigente. | modelo lógico aprobado derivado de `RN-03` y `RN-10` |
| `VIGENTE` | Existe una respuesta válida cuyo TTL no ha vencido y puede producir `HIT_CACHE`. | `RN-03`, `RN-05` |
| `EXPIRADA` | El TTL venció; la siguiente consulta la trata como falta de respuesta vigente y consulta al padrón. | `RN-04`; `F-001 p.2 §3.3` |

### D-006

**Estados de caché.** Vista Mermaid derivada de `EST-01`.

```mermaid
stateDiagram-v2
    %% EST-01 · ENT-002
    [*] --> AUSENTE
    AUSENTE --> VIGENTE : respuesta válida · RN-05
    VIGENTE --> EXPIRADA : vence el TTL
    VIGENTE --> AUSENTE : invalidación manual · RN-10
    EXPIRADA --> VIGENTE : nueva respuesta válida · RN-04 y RN-05
```

- Un error, timeout o XML inesperado **no** produce una transición a `VIGENTE` (`RN-06`).
- `EXPIRADA` se trata como ausencia de respuesta vigente; no se afirma borrado automático. `EXPIRADA` no es un estado observable: describe la entrada cuyo TTL venció.
- `AUSENTE` como estado inicial es una convención del modelo, no un dato persistido confirmado.

## EST-02 · Procesamiento de EventoVerificacion

- **Entidades:** `ENT-004`, `ENT-005` y `ENT-007`.
- **Reglas:** `RN-07`–`RN-09`, `RN-12`; `DEC-P07`.
- **Origen:** `F-001 p.2 §3.5`; `F-001 p.3 §4–5`; `DEC-P07`.

| Estado | Significado lógico | Origen / límite |
| :--- | :--- | :--- |
| `RECIBIDO` | Una entrega del evento llega al proceso de auditoría. | `F-001 p.2 §3.5` |
| `PENDIENTE` | Evento legible y nuevo que espera persistencia asíncrona. | modelo lógico aprobado derivado de `RN-12` y `DEC-P07` |
| `DUPLICADO` | El `eventId` ya fue procesado; esa entrega no crea otro registro. | `RN-08` |
| `EN_DLT` | Mensaje corrupto o ilegible, o evento no persistido tras agotar los reintentos, aislado sin bloquear los demás. | `RN-09`, `DEC-P07` |
| `PERSISTIDO` | Registro histórico creado una vez; es inmutable. | `RN-08`, `RN-12` |

### D-007

**Estados de procesamiento de eventos.** Vista Mermaid derivada de `EST-02`.

```mermaid
stateDiagram-v2
    %% EST-02 · ENT-004, ENT-005, ENT-007
    [*] --> RECIBIDO
    RECIBIDO --> EN_DLT : mensaje corrupto o ilegible · RN-09
    RECIBIDO --> DUPLICADO : eventId ya procesado · RN-08
    RECIBIDO --> PENDIENTE : evento legible y nuevo
    PENDIENTE --> PERSISTIDO : persistir una vez · RN-08 y RN-12
    PENDIENTE --> PENDIENTE : fallo transitorio (hasta 3 reintentos 1s/2s/4s) · DEC-P07
    PENDIENTE --> EN_DLT : reintentos agotados · DEC-P07
    DUPLICADO --> [*]
    EN_DLT --> [*]
    PERSISTIDO --> [*]
```

- `PENDIENTE` hace explícita la espera asíncrona; no implica una tabla o cola física adicional.
- `DUPLICADO` y `EN_DLT` son resultados terminales de esa entrega; no significan borrar el evento original ni el historial.
- `PERSISTIDO` no tiene transiciones salientes porque el historial es inmutable (`RN-12`).
- Ante fallo de persistencia desde `PENDIENTE`, se ejecutan 3 reintentos (`1s`, `2s`, `4s`) y luego se desvía a `EN_DLT` con el motivo del error (`DEC-P07`).
