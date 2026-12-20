# ENT — Modelo conceptual de dominio

Estado: `propuesto · pendiente de aprobación`. Este es un modelo conceptual, no un esquema físico de base de datos. Los campos marcados como propuestos deben validarse antes de convertirlos en contrato o persistencia.

Salvo `ruc`, `eventId`, `HIT_CACHE` y `FETCHED_SOAP`, los nombres de campos y relaciones son **propuestas de modelado** derivadas de las fuentes, no contratos confirmados.

## ENT-001 · Contribuyente

- **Propósito:** representar al tercero cuya identidad y situación tributaria se verifica.
- **Campos:** `ruc` (11 dígitos, `RN-01`); `datosNormalizados` (estructura pendiente `DEC-P01`).
- **Origen:** `F-001 p.1 §1`; `F-001 p.2 §3`.
- **Usado por:** `RF-02`, `CU-01`.

## ENT-002 · EntradaCache

- **Propósito:** representar la respuesta válida y vigente de un contribuyente en memoria temporal.
- **Campos propuestos:** `ruc`; `contribuyente` (`ENT-001`); `expiraEn` (derivado del TTL).
- **Reglas:** solo resultados válidos (`RN-05`); errores nunca se almacenan (`RN-06`); invalidación por RUC (`RN-10`).
- **Estados:** `EST-01` y `D-006` en `estados.md`.
- **Origen:** `F-001 p.2 §3.2–3.4`; `F-001 p.2 §3.6`.
- **Usado por:** `RF-03`, `RF-05`, `CU-01`, `CU-02`.

## ENT-003 · Verificacion

- **Propósito:** representar una verificación aceptada y su resultado.
- **Rol en la vista:** entidad central de `D-004`; no define un agregado físico.
- **Campos:** `ruc`; `consultadoPor`; `consultadoEn`; `estado`; `origen` en respuestas exitosas.
- **Campo propuesto:** `latencia`, necesaria para evaluar la métrica de `RN-14`; definición pendiente `DEC-P04`.
- **Origen:** `F-001 p.1 §1` (quién, cuándo y resultado); `F-001 p.2 §3`.
- **Usado por:** `RF-02`, `RF-06`, `CU-01`, `CU-03`, `CU-04`.
- **Límite:** el RUC inválido rechazado por `RN-02` no crea una verificación aceptada ni un evento.

## ENT-004 · EventoVerificacion

- **Propósito:** representar el mensaje de negocio publicado por una verificación aceptada.
- **Campos:** `eventId` único (`RN-07`); `verificacion` (`ENT-003`).
- **Campos propuestos:** `contenido`; `emitidoEn`.
- **Estados:** `EST-02` y `D-007` en `estados.md`.
- **Origen:** `F-001 p.2 §3.5`; `F-001 p.3 §4`.
- **Usado por:** `RF-06`–`RF-08`, `CU-01`, `CU-05`.

## ENT-005 · RegistroAuditoria

- **Propósito:** representar la persistencia histórica inmutable de una verificación.
- **Campos:** `eventId` con unicidad lógica (`RN-08`); `verificacion` (`ENT-003`).
- **Campo propuesto:** `persistidoEn`.
- **Restricción:** inmutable desde las capacidades operativas (`RN-12`).
- **Estados:** alcanza `PERSISTIDO` mediante `EST-02`; no tiene transiciones salientes.
- **Origen:** `F-001 p.1 §1`; `F-001 p.2 §3.5`.
- **Usado por:** `RF-07`, `RF-09`, `RF-10`, `CU-03`–`CU-05`.

## ENT-006 · MetricaOperativa

- **Propósito:** vista derivada de los registros históricos; no se asume como entidad persistente.
- **Campos:** `volumenTotal`; `distribucionPorEstado`; `tasaCacheHit`; `latenciaPromedio`.
- **Campo pendiente:** `ventana` y fórmulas exactas según `DEC-P04`.
- **Origen:** `F-001 p.2 §3.6`; `F-001 p.2 §4`.
- **Usado por:** `RF-10`, `CU-04`.

## ENT-007 · MensajeDLT

- **Propósito:** representar el aislamiento de un mensaje corrupto o ilegible.
- **Campos propuestos:** `mensajeOriginal`; `motivoError`; `recibidoEn`.
- **Origen funcional:** `F-001 p.2 §3.5`; `F-001 p.3 §5`. Los nombres de campos son una propuesta de modelo, no texto literal del PDF.
- **Estados:** `EN_DLT` dentro de `EST-02`.
- **Usado por:** `RF-08`, `CU-05`.

## Relaciones conceptuales

| Relación | Cardinalidad propuesta | Origen / límite |
| :--- | :--- | :--- |
| `ENT-001` tiene `ENT-002` | `1` → `0..1` entrada vigente | Una entrada actual por RUC es propuesta de modelo; `F-001 p.2 §3.2–3.4` |
| `ENT-001` es verificado mediante `ENT-003` | `1` → `0..*` | `F-001 p.1 §1` |
| `ENT-003` publica `ENT-004` | `1` → `1` | Toda verificación aceptada publica evento; `RN-07` |
| `ENT-004` produce como máximo `ENT-005` | `1` → `0..1` | `0..1` permite el procesamiento asíncrono; como máximo uno por idempotencia |
| `ENT-004` puede desviarse a `ENT-007` | `1` → `0..1` | Solo mensajes defectuosos; `RN-09` |
| `ENT-005` alimenta `ENT-006` | `0..*` → `1` vista agregada | `RN-14`; fórmulas pendientes `DEC-P04` |

### D-004

**Modelo de entidades.** Vista Mermaid derivada de `ENT-001`–`ENT-007`; no añade campos, tipos físicos ni relaciones. Los tipos y las claves PK/FK mostrados son propuestas de modelado lógico, no contratos físicos aprobados.

```mermaid
erDiagram
    CONTRIBUYENTE ||--o| ENTRADA_CACHE : tiene
    CONTRIBUYENTE ||--o{ VERIFICACION : verifica
    VERIFICACION ||--|| EVENTO_VERIFICACION : publica
    EVENTO_VERIFICACION ||--o| REGISTRO_AUDITORIA : produce
    EVENTO_VERIFICACION ||--o| MENSAJE_DLT : desvia
    REGISTRO_AUDITORIA }o--|| METRICA_OPERATIVA : alimenta

    %% ENT-001 · DEC-P01: estructura de datosNormalizados pendiente
    CONTRIBUYENTE {
        string ruc PK
        string datosNormalizados
    }

    %% ENT-002
    ENTRADA_CACHE {
        string ruc PK
        string contribuyente FK
        datetime expiraEn
    }

    %% ENT-003 · entidad central, sin agregado físico; latencia pendiente DEC-P04
    VERIFICACION {
        string ruc
        string consultadoPor
        datetime consultadoEn
        string estado
        string origen
        number latencia
    }

    %% ENT-004 · contenido y emitidoEn son propuestas derivadas de F-001 p.2 §3.5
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

    %% ENT-006 · DEC-P04: distribucionPorEstado, ventana y fórmulas pendientes
    METRICA_OPERATIVA {
        number volumenTotal
        object distribucionPorEstado
        number tasaCacheHit
        number latenciaPromedio
    }

    %% ENT-007
    MENSAJE_DLT {
        string mensajeOriginal
        string motivoError
        datetime recibidoEn
    }
```

`datosNormalizados` depende de `DEC-P01`; `latencia`, `distribucionPorEstado`, la ventana y las fórmulas de `METRICA_OPERATIVA` dependen de `DEC-P04`. `contenido` y `emitidoEn` son propuestas derivadas de `F-001 p.2 §3.5`.
