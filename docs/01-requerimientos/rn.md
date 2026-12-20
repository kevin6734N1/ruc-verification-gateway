# RN — Reglas de negocio

Estado: `propuesto · pendiente de aprobación`. Toda regla cita su origen. Las reglas técnicas de soporte se tratarán después mediante ADR; aquí no se convierten en reglas de negocio.

| ID | Regla | Origen | Estado |
| :--- | :--- | :--- | :--- |
| `RN-01` | Un RUC válido contiene exactamente 11 caracteres numéricos; no se admiten letras, espacios, signos ni otra longitud. | `F-001 p.2 §3.1`; `F-001 p.3 §5` | propuesto |
| `RN-02` | Un RUC inválido se rechaza antes de consultar caché, invocar el padrón o registrar un evento. | `F-001 p.2 §3.1` | propuesto |
| `RN-03` | Si existe una respuesta válida y vigente en memoria temporal, se responde desde ella sin invocar al padrón y se emite el evento de consulta. | `F-001 p.2 §3.2` | propuesto |
| `RN-04` | Si no existe respuesta vigente, se invoca al padrón con un tiempo máximo de espera y se normaliza su respuesta válida. | `F-001 p.2 §3.3` | propuesto |
| `RN-05` | Solo una respuesta válida del padrón se almacena temporalmente con TTL configurable; esa respuesta se identifica como `FETCHED_SOAP`. | `F-001 p.2 §3.4`; `F-001 p.3 §5` | propuesto |
| `RN-06` | Un fallo, timeout o formato inesperado del padrón nunca se almacena en caché y se notifica al consumidor. | `F-001 p.2 §3.4`; `F-001 p.3 §5` | propuesto |
| `RN-07` | Cada verificación aceptada, exitosa o fallida, publica un evento con `eventId` único; el rechazo por RUC inválido no genera evento. | `F-001 p.2 §3.1`; `F-001 p.2 §3.5` | propuesto |
| `RN-08` | La auditoría consume de forma idempotente: repeticiones del mismo `eventId` persisten como máximo una vez. | `F-001 p.2 §3.5`; `F-001 p.3 §5` | propuesto |
| `RN-09` | Un mensaje corrupto o ilegible se desvía a DLT sin bloquear el procesamiento de los demás eventos. | `F-001 p.2 §3.5`; `F-001 p.3 §5` | propuesto |
| `RN-10` | Un operador autorizado puede invalidar la entrada temporal de un RUC específico para forzar una lectura nueva en la siguiente consulta. | `F-001 p.2 §3.6`; `F-001 p.2 §4` | propuesto |
| `RN-11` | Toda respuesta exitosa declara expresamente el origen `HIT_CACHE` o `FETCHED_SOAP`. | `F-001 p.2 §4`; `F-001 p.3 §5` | propuesto |
| `RN-12` | El registro histórico de verificaciones es asíncrono e inmutable. | `F-001 p.1 §1`; `F-001 p.2 §3.5` | propuesto |
| `RN-13` | El historial de verificación se consulta de forma paginada. | `F-001 p.2 §4` | propuesto |
| `RN-14` | Las métricas se calculan desde los registros almacenados e incluyen volumen total, distribución por estado, tasa de acierto de caché y latencia promedio. | `F-001 p.2 §3.6`; `F-001 p.2 §4` | propuesto · fórmulas pendientes `DEC-P04` |
| `RN-15` | Las capacidades de la API exigen autenticación mediante JWT / OAuth2. | `DEC-001` | aprobado en principio · detalle pendiente |
| `RN-16` | Los consumidores internos acceden al padrón mediante el gateway centralizado, no mediante consultas directas al servicio heredado. | `F-001 p.1 §1` | propuesto |

## Invariantes derivadas

- `RN-01` y `RN-02` son inseparables: validar el formato no basta si el rechazo ocurre después de consumir recursos.
- `RN-05` y `RN-06` prohíben convertir un error en una entrada de caché aparentemente válida.
- `RN-07` y `RN-08` exigen conservar el mismo `eventId` durante reintentos de entrega.
- `RN-12` prohíbe actualizar o borrar el historial desde las capacidades operativas descritas en `F-001`.
