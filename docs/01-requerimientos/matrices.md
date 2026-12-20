# Matrices de trazabilidad

Estado: `propuesto · pendiente de aprobación`. Las matrices solo enlazan IDs; las descripciones viven en sus documentos dueños.

## 1. RN → RF → CU → RNF → ENT/EST → diagrama

| RN | RF | CU | RNF | ENT / EST | Diagrama |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RN-01` | `RF-01` | `CU-01`, `CU-02` | — | `ENT-001` | `D-001`, `D-002` |
| `RN-02` | `RF-01` | `CU-01` | — | `ENT-001` | `D-001` |
| `RN-03` | `RF-02`, `RF-03` | `CU-01` | `RNF-01` | `ENT-002`, `ENT-003`, `ENT-004` · `EST-01` | `D-001`, `D-006` |
| `RN-04` | `RF-02`, `RF-04` | `CU-01` | `RNF-02`, `RNF-05` | `ENT-001`, `ENT-003` · `EST-01` | `D-001`, `D-006` |
| `RN-05` | `RF-03` | `CU-01` | `RNF-01` | `ENT-002` · `EST-01` | `D-001`, `D-006` |
| `RN-06` | `RF-03`, `RF-04` | `CU-01` | `RNF-02` | `ENT-003`, `ENT-004` · `EST-01` | `D-001`, `D-006` |
| `RN-07` | `RF-06` | `CU-01`, `CU-05` | `RNF-04` | `ENT-004` · `EST-02` | `D-001`, `D-003`, `D-007` |
| `RN-08` | `RF-07` | `CU-05` | `RNF-04` | `ENT-004`, `ENT-005` · `EST-02` | `D-003`, `D-007` |
| `RN-09` | `RF-08` | `CU-05` | — | `ENT-007` · `EST-02` | `D-003`, `D-007` |
| `RN-10` | `RF-05` | `CU-02` | — | `ENT-002` · `EST-01` | `D-002`, `D-006` |
| `RN-11` | `RF-02` | `CU-01` | `RNF-01` | `ENT-003` | `D-001` |
| `RN-12` | `RF-06`, `RF-07` | `CU-01`, `CU-03`, `CU-05` | `RNF-04` | `ENT-005` · `EST-02` | `D-003`, `D-007` |
| `RN-13` | `RF-09` | `CU-03` | — | `ENT-005` | — |
| `RN-14` | `RF-10` | `CU-04` | — | `ENT-006` | — |
| `RN-15` | `RF-02`, `RF-05`, `RF-09`, `RF-10`, `RF-11` | `CU-01`–`CU-04` | `RNF-03` | — | — |
| `RN-16` | `RF-02`, `RF-04`, `RF-12` | `CU-01` | `RNF-05` | — | `D-001` |

## 2. RF → origen → verificación

| RF | Origen | Evidencia mínima propuesta |
| :--- | :--- | :--- |
| `RF-01` | `F-001 p.2 §3.1` | Formatos válidos/inválidos; cero interacciones con caché, padrón y eventos al rechazar |
| `RF-02` | `F-001 p.2 §4` | Prueba de contrato; esquema bloqueado por `DEC-P01`; estado de operación y códigos de error pendientes `DEC-P06` |
| `RF-03` | `F-001 p.2 §3.2–3.4` | HIT, MISS, expiración, TTL y prohibición de cachear errores |
| `RF-04` | `F-001 p.2 §3.3–3.4` | SOAP simulado: éxito, timeout y XML inesperado |
| `RF-05` | `F-001 p.2 §4` | Invalidación aislada por RUC; caso ausente pendiente `DEC-P03` |
| `RF-06` | `F-001 p.2 §3.5` | Evento en éxito/fallo; ausencia de evento en RUC inválido; `eventId` único |
| `RF-07` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | Reentrega duplicada; un solo registro; inmutabilidad; fallo de persistencia pendiente `DEC-P07` |
| `RF-08` | `F-001 p.2 §3.5` | Mensaje malformado a DLT mientras otros eventos continúan |
| `RF-09` | `F-001 p.2 §4` | Páginas (tamaño `DEC-P05`); contrato de respuesta pendiente `DEC-P05` |
| `RF-10` | `F-001 p.2 §4` | Cálculo con registros conocidos; fórmulas bloqueadas por `DEC-P04` |
| `RF-11` | `DEC-001` | Autenticación y permisos; matriz pendiente `DEC-P02` |
| `RF-12` | `F-001 p.1 §1` | Revisión de arquitectura: consumidores sin acceso directo al padrón |

## 3. RNF → evidencia

| RNF | RF / CU | Evidencia mínima |
| :--- | :--- | :--- |
| `RNF-01` | `RF-02`, `RF-03` · `CU-01` | Comparación HIT/FETCH y conteo de llamadas SOAP; umbral `DEC-P05` |
| `RNF-02` | `RF-04` · `CU-01` | Prueba de demora y timeout con valor `DEC-P05` |
| `RNF-03` | `RF-11` · `CU-01`–`CU-04` | Pruebas de identidad y rol; matriz `DEC-P02` |
| `RNF-04` | `RF-06`, `RF-07` · `CU-01`, `CU-05` | Respuesta sin espera de persistencia con consumidor demorado |
| `RNF-05` | `RF-04`, `RF-12` · `CU-01` | Prueba de imports y revisión del adaptador SOAP/XML |

## 4. ENT → origen → consumidores → diagrama

| ENT | Origen | Usada por | Diagrama |
| :--- | :--- | :--- | :--- |
| `ENT-001` | `F-001 p.1 §1`; `F-001 p.2 §3` | `RF-02`, `CU-01` | `D-004` |
| `ENT-002` | `F-001 p.2 §3.2–3.4` | `RF-03`, `RF-05`, `CU-01`, `CU-02` | `D-004` |
| `ENT-003` | `F-001 p.1 §1`; `F-001 p.2 §3` | `RF-02`, `RF-06`, `CU-01`, `CU-03`, `CU-04` | `D-004` |
| `ENT-004` | `F-001 p.2 §3.5` | `RF-06`–`RF-08`, `CU-01`, `CU-05` | `D-004` |
| `ENT-005` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | `RF-07`, `RF-09`, `RF-10`, `CU-03`–`CU-05` | `D-004` |
| `ENT-006` | `F-001 p.2 §3.6`; `F-001 p.2 §4` | `RF-10`, `CU-04` · pendiente `DEC-P04` | `D-004` |
| `ENT-007` | `F-001 p.2 §3.5`; `F-001 p.3 §5` | `RF-08`, `CU-05` | `D-004` |

## 5. Bloqueos que impiden cerrar la spec

| Pendiente | Elementos afectados |
| :--- | :--- |
| `DEC-P01` | `RF-02`, `ENT-001`, contrato de respuesta |
| `DEC-P02` | `RF-11`, `RNF-03`, `CU-01`–`CU-04` |
| `DEC-P03` | `RF-02`, `RF-05`, `CU-01`, `CU-02` |
| `DEC-P04` | `RF-10`, `ENT-003`, `ENT-006`, `CU-04` |
| `DEC-P05` | `RNF-01`, `RNF-02`, `RF-03`, `RF-04`, `RF-09`, `CU-01`–`CU-04` |
| `DEC-P06` | `RF-02`, `CU-01`, contrato de respuesta y códigos de error de la API |
| `DEC-P07` | `RF-07`, `CU-05`, `EST-02`, `ENT-004`, `ENT-005` |

## 6. Actores × casos de uso · `D-005`

| Actor / sistema | `CU-01` | `CU-02` | `CU-03` | `CU-04` | `CU-05` | Origen / límite |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `ACT-01` · Consumidor interno | Solicita · autenticación `DEC-001`; permiso pendiente `DEC-P02` | — | — | — | — | `F-001 p.1 §2` |
| `ACT-02` · Operador / administrador | — | Permiso pendiente `DEC-P02` | Permiso pendiente `DEC-P02` | Permiso pendiente `DEC-P02` | — | `F-001 p.1 §2`; no se presupone la matriz |
| `ACT-03` · Servicio padrón externo | Fuente autoritativa | — | — | — | — | `F-001 p.1 §2`; no tiene capacidades sobre el gateway |
| `ACT-04` · Servicio de auditoría asíncrona | — | — | — | — | Consume eventos | `F-001 p.1 §2` |

## 7. Estados × entidades

| ID | Entidad | Estados lógicos | Reglas de origen | Diagrama |
| :--- | :--- | :--- | :--- | :--- |
| `EST-01` | `ENT-002` | `AUSENTE`, `VIGENTE`, `EXPIRADA` | `RN-03`–`RN-06`, `RN-10` | `D-006` |
| `EST-02` | `ENT-004`, `ENT-005`, `ENT-007` | `RECIBIDO`, `PENDIENTE`, `DUPLICADO`, `EN_DLT`, `PERSISTIDO` | `RN-07`–`RN-09`, `RN-12` | `D-007` |
