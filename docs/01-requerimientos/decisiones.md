# Decisiones y preguntas pendientes

Este documento es el dueño de las decisiones de Kevin y de las preguntas que impiden cerrar contratos. Una conversación no registrada aquí no se considera decisión de proyecto.

## Decisiones registradas

| ID | Decisión | Alcance y límite | Fuente / fecha | Estado |
| :--- | :--- | :--- | :--- | :--- |
| `DEC-001` | La API usará JWT / OAuth2. | Se aprueba el mecanismo en principio. El flujo concreto, emisor, validación de tokens y matriz de autorización requieren definición técnica. | Kevin · cuestionario · 2026-12-19 | `aprobado en principio` |
| `DEC-002` | Los valores de TTL, timeout, paginación y retención se propondrán como valores de MVP. | Deben quedar marcados como propuesta hasta su aprobación; no son valores confirmados. | Kevin · cuestionario · 2026-12-19 | `aprobado · valores pendientes` |
| `DEC-003` | `docs/00-constitucion.md` es la constitución técnica y documental. | `AGENTS.md` conserva operación de agentes, Git, seguridad operativa y comunicación. | Kevin · cuestionario · 2026-12-19 | `aprobado` |
| `DEC-004` | Los borradores anteriores se preservan en `output/`. | No se borra el historial; tampoco se usan como fuente aprobada. | Kevin · cuestionario · 2026-12-19 | `aprobado` |
| `DEC-005` | Los diagramas usarán el estilo visual por defecto de `diagram-design`. | Decisión histórica de estilo para los HTML; ya no aplica a los diagramas Mermaid. | Kevin · cuestionario · 2026-12-19 | `obsoleto · sustituido por DEC-007` |
| `DEC-006` | `D-001`–`D-003` serán flowcharts y `D-004` un ER en HTML autocontenido. | Formato histórico preservado en `output/borradores/2026-12-19-diagramas-html/`; no es el formato vigente. | Kevin · cuestionario · 2026-12-19 | `obsoleto · sustituido por DEC-007` |
| `DEC-007` | Los diagramas UML de flujos, actores, entidades y estados se embeben en Mermaid dentro del `.md` dueño. | HTML queda reservado para diagramas de carriles de implementación en `docs/03-arquitectura/`; los HTML anteriores se preservan en `output/borradores/2026-12-19-diagramas-html/`. | Kevin · mensaje · 2026-12-19 | `aprobado` |

## Preguntas pendientes

| ID | Pregunta | Bloquea | Responsable / estado |
| :--- | :--- | :--- | :--- |
| `DEC-P01` | ¿Cuáles son los campos normalizados del contribuyente y su mapeo desde el XML/JSON del padrón? | `RF-02`, `ENT-001`, contrato OpenAPI | Kevin adjuntará un ejemplo · **pendiente** |
| `DEC-P02` | ¿Qué rol puede verificar, invalidar, consultar auditorías y consultar métricas? | `RF-11`, `RNF-03`, `CU-01`–`CU-04` | Dueño del negocio · **pendiente** |
| `DEC-P03` | ¿Cuál es la semántica cuando el RUC no existe en el padrón o cuando no existe la entrada de caché al invalidar? | `RF-02`, `RF-05`, `CU-01`, `CU-02` | Dueño del negocio · **pendiente** |
| `DEC-P04` | ¿Qué ventana temporal y fórmulas exactas definen volumen, distribución por estado, tasa de caché y latencia promedio? | `RF-10`, `CU-04`, `ENT-003`, `ENT-006` | Dueño del negocio · **pendiente** |
| `DEC-P05` | ¿Cuáles son los valores MVP de TTL, timeout, tamaño de página, retención y umbral de desempeño, y cuál será el contrato de respuesta paginada? | `RNF-01`, `RNF-02`, `RF-03`, `RF-04`, `RF-09`, `CU-01`–`CU-04` | Valores según `DEC-002`; contrato de paginación pendiente · **pendiente** |
| `DEC-P06` | ¿Qué valores tiene el estado de la operación y qué códigos de error devuelve la API? | `RF-02`, `CU-01`, contrato de respuesta | Dueño del negocio · **pendiente** |
| `DEC-P07` | ¿Qué debe ocurrir cuando falla la persistencia de auditoría desde `PENDIENTE`: reintento, DLT u otra estrategia? | `RF-07`, `CU-05`, `EST-02`, `ENT-004`, `ENT-005` | Dueño del negocio · **pendiente** |

## Regla de uso

- Las referencias `DEC-001`–`DEC-004` y `DEC-007` pueden citarse como decisiones vigentes dentro de su alcance; `DEC-005` y `DEC-006` quedan solo como historial obsoleto.
- Las referencias `DEC-P01`–`DEC-P07` identifican una falta de definición; **no autorizan a suponer una respuesta**.
