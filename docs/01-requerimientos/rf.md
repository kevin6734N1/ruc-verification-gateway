# RF — Requisitos funcionales

Estado: `propuesto · pendiente de aprobación`. Los endpoints citados provienen de `F-001 p.2 §4`; no se añaden endpoints nuevos.

| ID | Capacidad funcional | RN de origen | CU | Fuente | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RF-01` | Validar el RUC y rechazar temprano cualquier formato inválido sin caché, padrón ni evento. | `RN-01`, `RN-02` | `CU-01` | `F-001 p.2 §3.1` | propuesto |
| `RF-02` | Exponer `GET /api/v1/taxpayers/{ruc}` con contribuyente normalizado, estado de la operación y origen. | `RN-03`, `RN-04`, `RN-11`, `RN-15`, `RN-16` | `CU-01` | `F-001 p.2 §4` | propuesto · campos pendientes `DEC-P01`; estado y códigos de error pendientes `DEC-P06` |
| `RF-03` | Implementar la búsqueda Cache-Aside, la reutilización vigente y el almacenamiento temporal solo de resultados válidos con TTL. | `RN-03`, `RN-05`, `RN-06` | `CU-01` | `F-001 p.2 §3.2–3.4` | propuesto · TTL pendiente `DEC-P05` |
| `RF-04` | Adaptar la invocación SOAP/XML a una respuesta REST/JSON normalizada, con timeout y errores controlados. | `RN-04`, `RN-06`, `RN-16` | `CU-01` | `F-001 p.2 §3.3–3.4`; `F-001 p.3 §4` | propuesto |
| `RF-05` | Exponer `DELETE /api/v1/taxpayers/{ruc}/cache` para invalidar la entrada de un RUC específico. | `RN-10`, `RN-15` | `CU-02` | `F-001 p.2 §4` | propuesto · caso ausente pendiente `DEC-P03` |
| `RF-06` | Publicar un evento con `eventId` único por cada verificación aceptada, exitosa o fallida. | `RN-07`, `RN-12` | `CU-01` | `F-001 p.2 §3.5`; `F-001 p.3 §4` | propuesto |
| `RF-07` | Consumir eventos y persistir el historial de forma asíncrona, idempotente e inmutable. | `RN-08`, `RN-12` | `CU-05` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | propuesto · fallo de persistencia pendiente `DEC-P07` |
| `RF-08` | Desviar mensajes corruptos o ilegibles a DLT sin detener los demás eventos. | `RN-09` | `CU-05` | `F-001 p.2 §3.5`; `F-001 p.3 §4` | propuesto |
| `RF-09` | Exponer `GET /api/v1/audits` para listar el historial de verificaciones de forma paginada. | `RN-13`, `RN-15` | `CU-03` | `F-001 p.2 §4` | propuesto · paginación pendiente `DEC-P05` |
| `RF-10` | Exponer `GET /api/v1/stats` con volumen, estados, tasa de caché y latencia promedio calculados desde los registros. | `RN-14`, `RN-15` | `CU-04` | `F-001 p.2 §4` | propuesto · fórmulas pendientes `DEC-P04` |
| `RF-11` | Exigir autenticación JWT / OAuth2 en las capacidades de la API. | `RN-15` | `CU-01`–`CU-04` | `DEC-001` | aprobado en principio · autorización pendiente `DEC-P02` |
| `RF-12` | Centralizar en el gateway el acceso de los consumidores internos al padrón heredado. | `RN-16` | `CU-01` | `F-001 p.1 §1` | propuesto |

## Límites de esta versión

- No se definen campos del contribuyente hasta recibir el ejemplo solicitado por `DEC-P01`.
- No se inventan filtros de auditoría, ordenaciones, códigos de error ni respuestas para casos no encontrados.
- Redis, Kafka, PostgreSQL, Camel y demás stack de `F-001 p.3 §6` se evaluarán en `docs/03-arquitectura/`; no se repiten como requisitos funcionales.
