# Matrices de trazabilidad

Estado: `aprobado (Kevin · 2026-12-20)`; actualizaciones aprobadas (Kevin · 2026-12-24). Las matrices solo enlazan IDs; las descripciones viven en sus documentos dueños.

## 1. RN → RF → CU → RNF → ENT/EST → diagrama

| RN | RF | CU | RNF | ENT / EST | Diagrama |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RN-01` | `RF-01` | `CU-01`, `CU-02` | — | `ENT-001` | `D-001`, `D-002` |
| `RN-02` | `RF-01` | `CU-01` | — | `ENT-001` | `D-001` |
| `RN-03` | `RF-02`, `RF-03` | `CU-01` | `RNF-01` | `ENT-002`, `ENT-003`, `ENT-004` · `EST-01` | `D-001`, `D-006` |
| `RN-04` | `RF-02`, `RF-04` | `CU-01` | `RNF-02`, `RNF-05` | `ENT-001`, `ENT-003` · `EST-01` | `D-001`, `D-006` |
| `RN-05` | `RF-03` | `CU-01` | `RNF-01` | `ENT-002` · `EST-01` | `D-001`, `D-006` |
| `RN-06` | `RF-03`, `RF-04` | `CU-01` | `RNF-02` | `ENT-003`, `ENT-004` · `EST-01` | `D-001`, `D-006` |
| `RN-07` | `RF-06` | `CU-01`, `CU-05` | `RNF-01`, `RNF-04` | `ENT-003`, `ENT-004` · `EST-02` | `D-001`, `D-003`, `D-007` |
| `RN-08` | `RF-07` | `CU-05` | `RNF-04` | `ENT-004`, `ENT-005` · `EST-02` | `D-003`, `D-007` |
| `RN-09` | `RF-08` | `CU-05` | — | `ENT-007` · `EST-02` | `D-003`, `D-007` |
| `RN-10` | `RF-05` | `CU-02` | — | `ENT-002` · `EST-01` | `D-002`, `D-006` |
| `RN-11` | `RF-02` | `CU-01` | `RNF-01` | `ENT-003` | `D-001` |
| `RN-12` | `RF-06`, `RF-07` | `CU-01`, `CU-03`, `CU-05` | `RNF-04` | `ENT-005` · `EST-02` | `D-003`, `D-007` |
| `RN-13` | `RF-09` | `CU-03` | — | `ENT-005` | — |
| `RN-14` | `RF-10` | `CU-04` | — | `ENT-003`, `ENT-006` | `D-004` |
| `RN-15` | `RF-02`, `RF-05`, `RF-09`, `RF-10`, `RF-11` | `CU-01`–`CU-04` | `RNF-03` | — | — |
| `RN-16` | `RF-02`, `RF-04`, `RF-12` | `CU-01` | `RNF-05` | — | `D-001` |

## 2. RF → origen → verificación

| RF | Origen | Evidencia mínima |
| :--- | :--- | :--- |
| `RF-01` | `F-001 p.2 §3.1` | Formatos válidos/inválidos; cero interacciones con caché, padrón y eventos al rechazar |
| `RF-02` | `F-001 p.2 §4`; `DEC-P06`; `DEC-P08` | Prueba de contrato `DEC-P01`, `DEC-P03` (`404`), `DEC-P06` (estados y `ProblemDetail`) y `DEC-P08` (`503` ante fallo confirmado) |
| `RF-03` | `F-001 p.2 §3.2–3.4` | HIT, MISS, expiración, TTL `60s` (`DEC-P05`), prohibición de cachear errores y caché conservada tras fallo de publicación (`DEC-P08`) |
| `RF-04` | `F-001 p.2 §3.3–3.4` | SOAP simulado (`getDatosPrincipales`): éxito, `404`, timeout `3s` y XML inesperado |
| `RF-05` | `F-001 p.2 §4` | Invalidación aislada por RUC; `204` si ausente (`DEC-P03`) |
| `RF-06` | `F-001 p.2 §3.5`; `DEC-P04`; `DEC-P06`; `DEC-P08` | Evento en éxito/fallo con `latenciaMs`; publicación previa a respuesta; `503` ante fallo confirmado y caché conservada; ausencia de evento en RUC inválido; `eventId` único; resultado incierto por timeout como riesgo para ADR/plan |
| `RF-07` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | Reentrega duplicada; un solo registro; inmutabilidad; 3 reintentos + DLT (`DEC-P07`) |
| `RF-08` | `F-001 p.2 §3.5` | Mensaje defectuoso a DLT mientras otros eventos continúan |
| `RF-09` | `F-001 p.2 §4` | Páginas `?page=0&size=20` máx. `100` y envoltorio `{ items, page, size, totalElements, totalPages }` (`DEC-P05`) |
| `RF-10` | `F-001 p.2 §4`; `DEC-P04` | Cálculo con registros conocidos de todos los estados, frontera de `latenciaMs` y exclusión de rechazos sin evento según `DEC-P04`/`DEC-P08` |
| `RF-11` | `DEC-001` | Autenticación `401` y permisos `403` para roles `CONSUMER`/`ADMIN` (`DEC-P02`) |
| `RF-12` | `F-001 p.1 §1` | Revisión de arquitectura: consumidores sin acceso directo al padrón |

## 3. RNF → evidencia

| RNF | RF / CU | Evidencia mínima |
| :--- | :--- | :--- |
| `RNF-01` | `RF-02`, `RF-03` · `CU-01` | Comparación HIT/FETCH y conteo de llamadas SOAP; tiempo HTTP completo (recepción de solicitud a envío de respuesta) incluida publicación, separado de `latenciaMs`; umbral `DEC-P05` y medición `DEC-P04`/`DEC-P08` |
| `RNF-02` | `RF-04` · `CU-01` | Prueba de demora y timeout con valor `DEC-P05` |
| `RNF-03` | `RF-11` · `CU-01`–`CU-04` | Pruebas de identidad y rol; matriz `DEC-P02` |
| `RNF-04` | `RF-06`, `RF-07` · `CU-01`, `CU-05` | Respuesta sin espera de persistencia con consumidor demorado; publicación previa y `503` ante fallo confirmado según `DEC-P08`, sin crear histórico; resultado incierto por timeout como riesgo para ADR/plan |
| `RNF-05` | `RF-04`, `RF-12` · `CU-01` | Prueba de imports y revisión del adaptador SOAP/XML |

## 4. ENT → origen → consumidores → diagrama

| ENT | Origen | Usada por | Diagrama |
| :--- | :--- | :--- | :--- |
| `ENT-001` | `F-001 p.1 §1`; `F-001 p.2 §3` | `RF-02`, `CU-01` | `D-004` |
| `ENT-002` | `F-001 p.2 §3.2–3.4` | `RF-03`, `RF-05`, `CU-01`, `CU-02` | `D-004` |
| `ENT-003` | `F-001 p.1 §1`; `F-001 p.2 §3`; `DEC-P04`; `DEC-P08` | `RF-02`, `RF-06`, `CU-01`, `CU-03`, `CU-04` | `D-004` |
| `ENT-004` | `F-001 p.2 §3.5`; `DEC-P04`; `DEC-P08` | `RF-06`–`RF-08`, `CU-01`, `CU-05` | `D-004` |
| `ENT-005` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | `RF-07`, `RF-09`, `RF-10`, `CU-03`–`CU-05` | `D-004` |
| `ENT-006` | `F-001 p.2 §3.6`; `F-001 p.2 §4` | `RF-10`, `CU-04` · fórmulas `DEC-P04` | `D-004` |
| `ENT-007` | `F-001 p.2 §3.5`; `F-001 p.3 §5`; `DEC-P07` | `RF-07`, `RF-08`, `CU-05` | `D-004` |

## 5. Bloqueos de spec (resueltos el 2026-12-20 y 2026-12-24)

| Decisión | Elementos afectados | Estado |
| :--- | :--- | :--- |
| `DEC-P01` | `RF-02`, `ENT-001`, contrato de respuesta | Resuelto (mock `getDatosPrincipales`) |
| `DEC-P02` | `RF-11`, `RNF-03`, `CU-01`–`CU-04` | Resuelto (`CONSUMER` / `ADMIN`) |
| `DEC-P03` | `RF-02`, `RF-05`, `CU-01`, `CU-02` | Resuelto (`404` / `204`) |
| `DEC-P04` | `RF-06`, `RF-10`, `RNF-01`, `CU-01`, `CU-04`, `ENT-003`, `ENT-004`, `ENT-006` | Resuelto (histórico completo, fórmulas y frontera de `latenciaMs`) |
| `DEC-P05` | `RNF-01`, `RNF-02`, `RF-03`, `RF-04`, `RF-09`, `CU-01`–`CU-04` | Resuelto (valores MVP de laboratorio) |
| `DEC-P06` | `RF-02`, `RF-06`, `CU-01`, contrato de respuesta y códigos de error de la API | Resuelto (`estadoOperacion`, `ProblemDetail` y `503` de publicación con `DEC-P08`) |
| `DEC-P07` | `RF-07`, `CU-05`, `EST-02`, `ENT-004`, `ENT-005`, `ENT-007` | Resuelto (3 reintentos + DLT) |
| `DEC-P08` | `RF-02`, `RF-03`, `RF-06`, `RNF-01`, `RNF-04`, `CU-01`, `ENT-003`, `ENT-004` | Resuelto para laboratorio (`503`, caché conservada); outbox fuera del MVP |

## 6. Actores × casos de uso · `D-005`

| Actor / sistema | `CU-01` | `CU-02` | `CU-03` | `CU-04` | `CU-05` | Origen / límite |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `ACT-01` · Consumidor interno | Solicita · rol `CONSUMER` (`DEC-P02`) | — | — | — | — | `F-001 p.1 §2` |
| `ACT-02` · Operador / administrador | — | Rol `ADMIN` (`DEC-P02`) | Rol `ADMIN` (`DEC-P02`) | Rol `ADMIN` (`DEC-P02`) | — | `F-001 p.1 §2` |
| `ACT-03` · Servicio padrón externo | Fuente autoritativa | — | — | — | — | `F-001 p.1 §2`; no tiene capacidades sobre el gateway |
| `ACT-04` · Servicio de auditoría asíncrona | — | — | — | — | Consume eventos | `F-001 p.1 §2` |

## 7. Estados × entidades

| ID | Entidad | Estados lógicos | Reglas de origen | Diagrama |
| :--- | :--- | :--- | :--- | :--- |
| `EST-01` | `ENT-002` | `AUSENTE`, `VIGENTE`, `EXPIRADA` | `RN-03`–`RN-06`, `RN-10` | `D-006` |
| `EST-02` | `ENT-004`, `ENT-005`, `ENT-007` | `RECIBIDO`, `PENDIENTE`, `DUPLICADO`, `EN_DLT`, `PERSISTIDO` | `RN-07`–`RN-09`, `RN-12`; `DEC-P07` | `D-007` |

## 8. Vista general de spec

| Diagrama | Documento dueño | IDs representados |
| :--- | :--- | :--- |
| `D-008` | `docs/04-spec/001-verificacion-terceros/spec.md` | `ACT-01`–`ACT-04`; `CU-01`–`CU-05`; `RF-02`–`RF-10`; `RN-01`–`RN-14`; `RNF-01`, `RNF-03`, `RNF-04`; `ENT-002`–`ENT-007`; `EST-01`, `EST-02`; `DEC-P04`–`DEC-P08`; `R-13` |
