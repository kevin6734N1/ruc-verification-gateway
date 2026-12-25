# RF — Requisitos funcionales

Estado: `aprobado (Kevin · 2026-12-20)`; actualizaciones aprobadas (Kevin · 2026-12-24). Los endpoints citados provienen de `F-001 p.2 §4`; no se añaden endpoints nuevos.

| ID | Capacidad funcional | RN de origen | CU | Fuente | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RF-01` | Validar el RUC y rechazar temprano cualquier formato inválido sin caché, padrón ni evento. | `RN-01`, `RN-02` | `CU-01` | `F-001 p.2 §3.1` | aprobado |
| `RF-02` | Exponer `GET /api/v1/taxpayers/{ruc}` con contribuyente normalizado, estado de la operación y origen. | `RN-03`, `RN-04`, `RN-11`, `RN-15`, `RN-16` | `CU-01` | `F-001 p.2 §4` | aprobado · contrato en `DEC-P01`, `DEC-P03`, `DEC-P06`, `DEC-P08` |
| `RF-03` | Implementar la búsqueda Cache-Aside, la reutilización vigente y el almacenamiento temporal solo de resultados válidos con TTL. | `RN-03`, `RN-05`, `RN-06` | `CU-01` | `F-001 p.2 §3.2–3.4` | aprobado · TTL `60s` (`DEC-P05`); caché conservada tras fallo de publicación (`DEC-P08`) |
| `RF-04` | Adaptar la invocación SOAP/XML a una respuesta REST/JSON normalizada, con timeout y errores controlados. | `RN-04`, `RN-06`, `RN-16` | `CU-01` | `F-001 p.2 §3.3–3.4`; `F-001 p.3 §4` | aprobado · timeout `3s` (`DEC-P05`) |
| `RF-05` | Exponer `DELETE /api/v1/taxpayers/{ruc}/cache` para invalidar la entrada de un RUC específico. | `RN-10`, `RN-15` | `CU-02` | `F-001 p.2 §4` | aprobado · ausente `204` (`DEC-P03`) |
| `RF-06` | Publicar antes de responder un evento con `eventId` único y `latenciaMs` por cada verificación aceptada para respuesta, exitosa o fallida. | `RN-07`, `RN-12` | `CU-01` | `F-001 p.2 §3.5`; `F-001 p.3 §4`; `DEC-P04`; `DEC-P06`; `DEC-P08` | aprobado · latencia en `DEC-P04`; `503` y caché conservada en `DEC-P06`/`DEC-P08` |
| `RF-07` | Consumir eventos y persistir el historial de forma asíncrona, idempotente e inmutable. | `RN-08`, `RN-12` | `CU-05` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | aprobado · reintentos/DLT (`DEC-P07`) |
| `RF-08` | Desviar mensajes corruptos o ilegibles a DLT sin detener los demás eventos. | `RN-09` | `CU-05` | `F-001 p.2 §3.5`; `F-001 p.3 §4` | aprobado |
| `RF-09` | Exponer `GET /api/v1/audits` para listar el historial de verificaciones de forma paginada. | `RN-13`, `RN-15` | `CU-03` | `F-001 p.2 §4` | aprobado · paginación en `DEC-P05` |
| `RF-10` | Exponer `GET /api/v1/stats` con volumen, estados, tasa de caché y latencia promedio calculados desde los registros. | `RN-14`, `RN-15` | `CU-04` | `F-001 p.2 §4` | aprobado · fórmulas y frontera de latencia en `DEC-P04` |
| `RF-11` | Exigir autenticación JWT / OAuth2 en las capacidades de la API. | `RN-15` | `CU-01`–`CU-04` | `DEC-001` | aprobado · roles en `DEC-P02`; Keycloak diferido |
| `RF-12` | Centralizar en el gateway el acceso de los consumidores internos al padrón heredado. | `RN-16` | `CU-01` | `F-001 p.1 §1` | aprobado |

## Límites de esta versión

- Los campos normalizados del contribuyente y su mapeo mock desde `getDatosPrincipales` siguen `DEC-P01`.
- No se inventan filtros de auditoría ni ordenaciones adicionales fuera de la paginación aprobada en `DEC-P05`.
- Redis, Kafka, PostgreSQL, Camel y demás stack de `F-001 p.3 §6` se evaluarán en `docs/03-arquitectura/`; no se repiten como requisitos funcionales.
