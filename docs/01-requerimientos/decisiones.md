# Decisiones del proyecto

Este documento es el dueño de las decisiones de Kevin y de las preguntas que delimitan los contratos. Una conversación no registrada aquí no se considera decisión de proyecto.

## Decisiones registradas

| ID | Decisión | Alcance y límite | Fuente / fecha | Estado |
| :--- | :--- | :--- | :--- | :--- |
| `DEC-001` | La API usará JWT / OAuth2. | Se aprueba el mecanismo. El gateway actuará como OAuth2 Resource Server configurable por `ISSUER_URI` (tests con `mockJwt()` o token local al inicio). **Keycloak queda diferido** para una fase posterior, previsto en Docker Engine sobre la segunda laptop con Linux Mint junto con la infraestructura. | Kevin · cuestionario · 2026-12-19; actualizado 2026-12-20 | `aprobado · Keycloak diferido` |
| `DEC-002` | Los valores de TTL, timeout, paginación y retención se fijan como valores de MVP de laboratorio. | Valores fijados en `DEC-P05`; no son parámetros de producción. | Kevin · cuestionario · 2026-12-19; actualizado 2026-12-20 | `aprobado · valores en DEC-P05` |
| `DEC-003` | `docs/00-constitucion.md` es la constitución técnica y documental. | `AGENTS.md` conserva operación de agentes, Git, seguridad operativa y comunicación. | Kevin · cuestionario · 2026-12-19 | `aprobado` |
| `DEC-004` | Los borradores anteriores se preservan en `output/`. | No se borra el historial; tampoco se usan como fuente aprobada. | Kevin · cuestionario · 2026-12-19 | `aprobado` |
| `DEC-005` | Los diagramas usarán el estilo visual por defecto de `diagram-design`. | Decisión histórica de estilo para los HTML; ya no aplica a los diagramas Mermaid. | Kevin · cuestionario · 2026-12-19 | `obsoleto · sustituido por DEC-007` |
| `DEC-006` | `D-001`–`D-003` serán flowcharts y `D-004` un ER en HTML autocontenido. | Formato histórico preservado en `output/borradores/2026-12-19-diagramas-html/`; no es el formato vigente. | Kevin · cuestionario · 2026-12-19 | `obsoleto · sustituido por DEC-007` |
| `DEC-007` | Los diagramas UML de flujos, actores, entidades y estados se embeben en Mermaid dentro del `.md` dueño. | HTML queda reservado para diagramas de carriles de implementación en `docs/03-arquitectura/`; los HTML anteriores se preservan en `output/borradores/2026-12-19-diagramas-html/`. | Kevin · mensaje · 2026-12-19 | `aprobado` |

## Preguntas resueltas (valores MVP de laboratorio)

| ID | Pregunta | Definición aprobada | Elementos afectados / estado |
| :--- | :--- | :--- | :--- |
| `DEC-P01` | ¿Cuáles son los campos normalizados del contribuyente y su mapeo desde el XML/JSON del padrón? | Contrato mock basado en `getDatosPrincipales` (PIDE/SUNAT, namespace `http://service.consultaruc.registro.servicio2.sunat.gob.pe`). Mapeo mínimo XML → JSON: `ddp_numruc` → `ruc`, `ddp_nombre` → `razonSocial`, `desc_estado` → `estadoContribuyente`, `desc_flag22` → `condicionDomicilio`, `desc_tpoemp` → `tipoContribuyente`, `ddp_ubigeo` → `ubigeo`, `desc_tipvia` + `ddp_nomvia` → `direccionFiscal`, además de `origen` y `estadoOperacion` en la respuesta. Campos `ddp_*` adicionales se ignoran. | `RF-02`, `ENT-001`, OpenAPI · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P02` | ¿Qué rol puede verificar, invalidar, consultar auditorías y consultar métricas? | Dos roles mínimos: `CONSUMER` (`GET /api/v1/taxpayers/{ruc}`) y `ADMIN` (`DELETE /api/v1/taxpayers/{ruc}/cache`, `GET /api/v1/audits`, `GET /api/v1/stats`). En `CU-02`, la autenticación/autorización se ejecuta antes de validar el formato del RUC. | `RF-11`, `RNF-03`, `CU-01`–`CU-04` · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P03` | ¿Cuál es la semántica cuando el RUC no existe en el padrón o cuando no existe la entrada de caché al invalidar? | RUC válido inexistente en padrón: `404 Not Found`, sin almacenamiento en caché y con evento de auditoría `NOT_FOUND`. `DELETE /api/v1/taxpayers/{ruc}/cache` cuando la clave no existe: `204 No Content` (idempotente). | `RF-02`, `RF-05`, `CU-01`, `CU-02` · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P04` | ¿Qué ventana temporal y fórmulas exactas definen volumen, distribución por estado, tasa de caché y latencia promedio? | Sin ventana temporal en el MVP (todo el histórico acumulado). `volumenTotal` = total de registros de auditoría; `distribucionPorEstado` = conteo agrupado por `estadoOperacion`; `tasaCacheHit` = `HIT_CACHE / (HIT_CACHE + FETCHED_SOAP)` (`0` si el denominador es `0`); `latenciaPromedioMs` = promedio de `latenciaMs` (`0` si no hay registros). | `RF-10`, `CU-04`, `ENT-003`, `ENT-006` · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P05` | ¿Cuáles son los valores MVP de TTL, timeout, tamaño de página, retención y umbral de desempeño, y cuál será el contrato de respuesta paginada? | TTL de caché: `60s` (configurable). Timeout SOAP: `3s` (mock normal ~`1.2s`, escenario lento `> 3s`). Paginación en `GET /api/v1/audits`: `?page=0&size=20` (máximo `size=100`), respuesta `{ items, page, size, totalElements, totalPages }`. Retención de auditoría: sin borrado automático en MVP. Umbral `RNF-01`: `HIT_CACHE` `< 50 ms` en local. | `RNF-01`, `RNF-02`, `RF-03`, `RF-04`, `RF-09`, `CU-01`–`CU-04` · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P06` | ¿Qué valores tiene el estado de la operación y qué códigos de error devuelve la API? | `estadoOperacion`: `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR`, `TIMEOUT`. Códigos HTTP (errores con `ProblemDetail` estándar): `200` (`OK`), `400` (RUC inválido, cero tráfico externo), `401`/`403` (autenticación/autorización), `404` (`NOT_FOUND`), `502` (error o XML inesperado del padrón), `504` (`TIMEOUT`). | `RF-02`, `CU-01`, contrato de respuesta · **aprobado (Kevin · 2026-12-20)** |
| `DEC-P07` | ¿Qué debe ocurrir cuando falla la persistencia de auditoría desde `PENDIENTE`: reintento, DLT u otra estrategia? | 3 reintentos con espera exponencial corta (`1s`, `2s`, `4s`); si persiste el fallo, desvío a DLT con el motivo del error para no bloquear el consumo de otros eventos. | `RF-07`, `CU-05`, `EST-02`, `ENT-004`, `ENT-005` · **aprobado (Kevin · 2026-12-20)** |

## Regla de uso

- Las referencias `DEC-001`–`DEC-004`, `DEC-007` y `DEC-P01`–`DEC-P07` están aprobadas dentro de su alcance de laboratorio/MVP; `DEC-005` y `DEC-006` quedan solo como historial obsoleto.
- Los valores de `DEC-P05` y el contrato simulado de `DEC-P01` son parámetros de laboratorio para pruebas con mocks, no parámetros de producción.
