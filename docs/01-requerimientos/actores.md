# ACT — Actores y sistemas relacionados

Estado: `aprobado (Kevin · 2026-12-20)`. La fuente de actores y sistemas es `F-001 p.1 §2`. El gateway es el sistema bajo análisis; no se lista como actor.

| ID | Actor / sistema | Tipo | Objetivo y relación con CU | Límites y permisos | Origen |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `ACT-01` | Sistema consumidor interno | Actor externo de API | Solicita `CU-01` para validar terceros en sus flujos. | Autenticación según `DEC-001`; rol `CONSUMER` (`DEC-P02`). No accede a administración. | `F-001 p.1 §2` |
| `ACT-02` | Operador / administrador de plataforma | Actor humano | Solicita `CU-02`, `CU-03` y `CU-04` para operación y seguimiento. | Autenticación según `DEC-001`; rol `ADMIN` (`DEC-P02`); no altera el historial inmutable. | `F-001 p.1 §2` |
| `ACT-03` | Servicio padrón externo SOAP/XML | Sistema externo autoritativo | Fuente consultada por el gateway durante `CU-01` cuando no hay respuesta vigente. | No tiene capacidades de administración sobre el gateway; puede fallar o agotar timeout. | `F-001 p.1 §2` |
| `ACT-04` | Servicio de auditoría asíncrona | Proceso interno | Ejecuta `CU-05`: consume eventos y consolida el historial sin duplicados. | Proceso interno, no capacidad de la API; mensajes defectuosos se aíslan según `RN-09`. | `F-001 p.1 §2` |

### D-005

**Mapa de actores y casos de uso.** Vista Mermaid de relaciones, no diagrama de carriles de implementación. Roles `CONSUMER` y `ADMIN` aprobados en `DEC-P02`.

```mermaid
flowchart LR
    ACT01[["ACT-01<br/>Consumidor interno"]] -->|solicita · rol CONSUMER| CU01((CU-01<br/>Verificar))
    ACT02[["ACT-02<br/>Operador"]] -->|solicita · rol ADMIN| CU02((CU-02<br/>Invalidar))
    ACT02 -->|solicita · rol ADMIN| CU03((CU-03<br/>Auditorías))
    ACT02 -->|solicita · rol ADMIN| CU04((CU-04<br/>Métricas))
    CU01 -->|consulta si falta caché| ACT03[["ACT-03<br/>Padrón externo"]]
    CU01 -->|publica evento| CU05((CU-05<br/>Procesar evento))
    ACT04[["ACT-04<br/>Auditoría asíncrona"]] -->|consume| CU05
```

La matriz de roles de `ACT-01` (`CONSUMER`) y `ACT-02` (`ADMIN`) quedó aprobada en `DEC-P02`. `ACT-03` es fuente autoritativa y `ACT-04` es el consumidor interno de eventos.
