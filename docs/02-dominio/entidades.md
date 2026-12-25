# ENT — Modelo conceptual de dominio

Estado: `aprobado (Kevin · 2026-12-20)`; actualizaciones aprobadas (Kevin · 2026-12-24). Este es un modelo conceptual, no un esquema físico de base de datos. Los campos derivados de `F-001` y `DEC-P01`–`DEC-P08` representan el modelo lógico aprobado para el MVP.

Los nombres de campos y relaciones forman parte del **modelo lógico aprobado para el MVP**; no constituyen contratos físicos de persistencia.

## ENT-001 · Contribuyente

- **Propósito:** representar al tercero cuya identidad y situación tributaria se verifica.
- **Campos:** `ruc` (11 dígitos, `RN-01`); `razonSocial`; `estadoContribuyente`; `condicionDomicilio`; `tipoContribuyente`; `ubigeo`; `direccionFiscal` (`DEC-P01`).
- **Origen:** `F-001 p.1 §1`; `F-001 p.2 §3`.
- **Usado por:** `RF-02`, `CU-01`.

## ENT-002 · EntradaCache

- **Propósito:** representar la respuesta válida y vigente de un contribuyente en memoria temporal.
- **Campos:** `ruc`; `contribuyente` (`ENT-001`); `expiraEn` (derivado del TTL).
- **Reglas:** solo resultados válidos (`RN-05`); errores nunca se almacenan (`RN-06`); invalidación por RUC (`RN-10`).
- **Estados:** `EST-01` y `D-006` en `estados.md`.
- **Origen:** `F-001 p.2 §3.2–3.4`; `F-001 p.2 §3.6`.
- **Usado por:** `RF-03`, `RF-05`, `CU-01`, `CU-02`.

## ENT-003 · Verificacion

- **Propósito:** representar una verificación aceptada para respuesta y su resultado.
- **Rol en la vista:** entidad central de `D-004`; no define un agregado físico.
- **Campos:** `ruc`; `consultadoPor`; `consultadoEn` (inicio de medición posterior a autenticación/autorización y validación del RUC); `estadoOperacion` (`OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT` según `DEC-P06`); `origen` en respuestas exitosas.
- **Campo de desempeño:** `latenciaMs` termina cuando el resultado y el evento están listos; incluye caché o padrón y normalización, y excluye publicación, persistencia asíncrona y envío HTTP. Se registra para todos los estados de una verificación aceptada y alimenta `latenciaPromedioMs` (`DEC-P04`).
- **Origen:** `F-001 p.1 §1` (quién, cuándo y resultado); `F-001 p.2 §3`; `DEC-P04`; `DEC-P08`.
- **Usado por:** `RF-02`, `RF-06`, `CU-01`, `CU-03`, `CU-04`.
- **Límite:** los rechazos por RUC inválido (`RN-02`), autenticación/autorización (`RNF-03`) o fallo confirmado de publicación (`DEC-P08`) no crean verificación aceptada, evento ni registro para métricas. Un timeout con resultado incierto queda como riesgo para ADR/plan.

## ENT-004 · EventoVerificacion

- **Propósito:** representar el mensaje de negocio publicado antes de responder por una verificación aceptada para respuesta.
- **Campos:** `eventId` único (`RN-07`); `verificacion` (`ENT-003`), incluida `latenciaMs` según `DEC-P04`.
- **Campos:** `contenido`; `emitidoEn`.
- **Estados:** `EST-02` y `D-007` en `estados.md`.
- **Origen:** `F-001 p.2 §3.5`; `F-001 p.3 §4`; `DEC-P04`; `DEC-P08`.
- **Usado por:** `RF-06`–`RF-08`, `CU-01`, `CU-05`.

## ENT-005 · RegistroAuditoria

- **Propósito:** representar la persistencia histórica inmutable de una verificación.
- **Campos:** `eventId` con unicidad lógica (`RN-08`); `verificacion` (`ENT-003`).
- **Campo:** `persistidoEn`.
- **Restricción:** inmutable desde las capacidades operativas (`RN-12`).
- **Estados:** alcanza `PERSISTIDO` mediante `EST-02`; no tiene transiciones salientes.
- **Origen:** `F-001 p.1 §1`; `F-001 p.2 §3.5`.
- **Usado por:** `RF-07`, `RF-09`, `RF-10`, `CU-03`–`CU-05`.

## ENT-006 · MetricaOperativa

- **Propósito:** vista derivada de los registros históricos; no se asume como entidad persistente.
- **Campos:** `volumenTotal`; `distribucionPorEstado`; `tasaCacheHit`; `latenciaPromedioMs`.
- **Cálculo:** todo el histórico acumulado, sin ventana temporal en MVP (`DEC-P04`).
- **Origen:** `F-001 p.2 §3.6`; `F-001 p.2 §4`.
- **Usado por:** `RF-10`, `CU-04`.

## ENT-007 · MensajeDLT

- **Propósito:** representar el aislamiento de un mensaje corrupto o ilegible, o de un evento que no pudo persistirse tras agotar los reintentos aprobados.
- **Campos:** `mensajeOriginal`; `motivoError`; `recibidoEn`.
- **Origen funcional:** `F-001 p.2 §3.5`; `F-001 p.3 §5`; `DEC-P07`. Los nombres de campos pertenecen al modelo lógico aprobado; no son texto literal del PDF.
- **Estados:** `EN_DLT` dentro de `EST-02`.
- **Usado por:** `RF-07`, `RF-08`, `CU-05`.

## Relaciones conceptuales

| Relación | Cardinalidad lógica | Origen / límite |
| :--- | :--- | :--- |
| `ENT-001` tiene `ENT-002` | `1` → `0..1` entrada vigente | Una entrada actual por RUC forma parte del modelo lógico aprobado; `F-001 p.2 §3.2–3.4` |
| `ENT-001` es verificado mediante `ENT-003` | `1` → `0..*` | `F-001 p.1 §1` |
| `ENT-003` publica `ENT-004` | `1` → `1` | Toda verificación aceptada para respuesta publica evento antes de responder; `RN-07`, `DEC-P08` |
| `ENT-004` produce como máximo `ENT-005` | `1` → `0..1` | `0..1` permite el procesamiento asíncrono; como máximo uno por idempotencia |
| `ENT-004` puede desviarse a `ENT-007` | `1` → `0..1` | Mensaje corrupto o ilegible (`RN-09`) o persistencia fallida tras los reintentos (`DEC-P07`) |
| `ENT-005` alimenta `ENT-006` | `0..*` → `1` vista agregada | `RN-14`; fórmulas aprobadas en `DEC-P04` |

### D-004

**Modelo de entidades.** Vista Mermaid derivada de `ENT-001`–`ENT-007`; no añade campos, tipos físicos ni relaciones. Los tipos y las claves PK/FK mostrados son notación del modelo lógico aprobado, no contratos físicos de persistencia.

```mermaid
erDiagram
    CONTRIBUYENTE ||--o| ENTRADA_CACHE : tiene
    CONTRIBUYENTE ||--o{ VERIFICACION : verifica
    VERIFICACION ||--|| EVENTO_VERIFICACION : publica
    EVENTO_VERIFICACION ||--o| REGISTRO_AUDITORIA : produce
    EVENTO_VERIFICACION ||--o| MENSAJE_DLT : desvia
    REGISTRO_AUDITORIA }o--|| METRICA_OPERATIVA : alimenta

    %% ENT-001 · DEC-P01: mapeo mock desde getDatosPrincipales
    CONTRIBUYENTE {
        string ruc PK
        string razonSocial
        string estadoContribuyente
        string condicionDomicilio
        string tipoContribuyente
        string ubigeo
        string direccionFiscal
    }

    %% ENT-002
    ENTRADA_CACHE {
        string ruc PK
        string contribuyente FK
        datetime expiraEn
    }

    %% ENT-003 · entidad central, sin agregado físico; estados DEC-P06 y latenciaMs DEC-P04
    VERIFICACION {
        string ruc
        string consultadoPor
        datetime consultadoEn
        string estadoOperacion
        string origen
        number latenciaMs
    }

    %% ENT-004 · contenido y emitidoEn derivan de F-001 p.2 §3.5
    EVENTO_VERIFICACION {
        string eventId PK
        string verificacion FK
        string contenido
        datetime emitidoEn
    }

    %% ENT-005
    REGISTRO_AUDITORIA {
        string eventId PK
        string verificacion FK
        datetime persistidoEn
    }

    %% ENT-006 · DEC-P04: histórico completo y fórmulas aprobadas
    METRICA_OPERATIVA {
        number volumenTotal
        object distribucionPorEstado
        number tasaCacheHit
        number latenciaPromedioMs
    }

    %% ENT-007
    MENSAJE_DLT {
        string mensajeOriginal
        string motivoError
        datetime recibidoEn
    }
```

Los campos de `CONTRIBUYENTE` siguen `DEC-P01`; `estadoOperacion`, `DEC-P06`; y `latenciaMs`, `distribucionPorEstado` y las fórmulas de `METRICA_OPERATIVA`, `DEC-P04`. `contenido` y `emitidoEn` derivan de `F-001 p.2 §3.5`.
