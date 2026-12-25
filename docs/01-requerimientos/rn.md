# RN — Reglas de negocio

Estado: `aprobado (Kevin · 2026-12-20)`; actualizaciones aprobadas (Kevin · 2026-12-24). Toda regla cita su origen. Las reglas técnicas de soporte se tratarán después mediante ADR; aquí no se convierten en reglas de negocio.

| ID | Regla | Origen | Estado |
| :--- | :--- | :--- | :--- |
| `RN-01` | Un RUC válido contiene exactamente 11 caracteres numéricos; no se admiten letras, espacios, signos ni otra longitud. | `F-001 p.2 §3.1`; `F-001 p.3 §5` | aprobado |
| `RN-02` | Un RUC inválido se rechaza antes de consultar caché, invocar el padrón o registrar un evento. | `F-001 p.2 §3.1` | aprobado |
| `RN-03` | Si existe una respuesta válida y vigente en memoria temporal, se responde desde ella sin invocar al padrón y se emite el evento de consulta. | `F-001 p.2 §3.2` | aprobado |
| `RN-04` | Si no existe respuesta vigente, se invoca al padrón con un tiempo máximo de espera y se normaliza su respuesta válida. | `F-001 p.2 §3.3` | aprobado |
| `RN-05` | Solo una respuesta válida del padrón se almacena temporalmente con TTL configurable; esa respuesta se identifica como `FETCHED_SOAP`. | `F-001 p.2 §3.4`; `F-001 p.3 §5` | aprobado |
| `RN-06` | Un fallo, timeout o formato inesperado del padrón nunca se almacena en caché y se notifica al consumidor. | `F-001 p.2 §3.4`; `F-001 p.3 §5` | aprobado |
| `RN-07` | Cada verificación aceptada para respuesta, exitosa o fallida, publica un evento con `eventId` único antes de devolver la respuesta; si la publicación falla se aplica `DEC-P08`. El rechazo por RUC inválido no genera evento. | `F-001 p.2 §3.1`; `F-001 p.2 §3.5`; `DEC-P06`; `DEC-P08` | aprobado · publicación previa y `503` en `DEC-P06`/`DEC-P08` |
| `RN-08` | La auditoría consume de forma idempotente: repeticiones del mismo `eventId` persisten como máximo una vez. | `F-001 p.2 §3.5`; `F-001 p.3 §5` | aprobado |
| `RN-09` | Un mensaje corrupto o ilegible se desvía a DLT sin bloquear el procesamiento de los demás eventos. | `F-001 p.2 §3.5`; `F-001 p.3 §5` | aprobado |
| `RN-10` | Un operador autorizado puede invalidar la entrada temporal de un RUC específico para forzar una lectura nueva en la siguiente consulta. | `F-001 p.2 §3.6`; `F-001 p.2 §4` | aprobado |
| `RN-11` | Toda respuesta exitosa declara expresamente el origen `HIT_CACHE` o `FETCHED_SOAP`. | `F-001 p.2 §4`; `F-001 p.3 §5` | aprobado |
| `RN-12` | El registro histórico de verificaciones es asíncrono e inmutable. | `F-001 p.1 §1`; `F-001 p.2 §3.5` | aprobado |
| `RN-13` | El historial de verificación se consulta de forma paginada. | `F-001 p.2 §4` | aprobado |
| `RN-14` | Las métricas se calculan desde los registros almacenados e incluyen volumen total, distribución por estado, tasa de acierto de caché y latencia promedio con la frontera de `latenciaMs` definida en `DEC-P04`. | `F-001 p.2 §3.6`; `F-001 p.2 §4`; `DEC-P04` | aprobado · fórmulas y frontera en `DEC-P04` |
| `RN-15` | Las capacidades de la API exigen autenticación mediante JWT / OAuth2. | `DEC-001` | aprobado · roles en `DEC-P02`; Keycloak diferido |
| `RN-16` | Los consumidores internos acceden al padrón mediante el gateway centralizado, no mediante consultas directas al servicio heredado. | `F-001 p.1 §1` | aprobado |

## Invariantes derivadas

- `RN-01` y `RN-02` son inseparables: validar el formato no basta si el rechazo ocurre después de consumir recursos.
- `RN-05` y `RN-06` prohíben convertir un error en una entrada de caché aparentemente válida.
- `RN-07` y `RN-08` exigen conservar el mismo `eventId` durante reintentos de entrega.
- `RN-12` prohíbe actualizar o borrar el historial desde las capacidades operativas descritas en `F-001`.
