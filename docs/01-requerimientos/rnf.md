# RNF — Requisitos no funcionales

Estado: `aprobado (Kevin · 2026-12-20)`; actualizaciones aprobadas (Kevin · 2026-12-24). Cuando `F-001` no fija un umbral, se indica expresamente; no se inventan cifras.

| ID | Atributo de calidad y requisito | Métrica y criterio verificable | RF / CU | Origen | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RNF-01` | **Desempeño de consultas recurrentes:** una respuesta `HIT_CACHE` debe evitar la latencia de invocación al padrón. | Comparar el tiempo HTTP completo (desde la recepción de la solicitud hasta el envío de la respuesta), incluida la publicación del evento, y el número de invocaciones SOAP entre `HIT_CACHE` y `FETCHED_SOAP`. Umbral MVP local: `< 50 ms` (`DEC-P05`). Este tiempo se mide aparte de `latenciaMs` (`DEC-P04`, `DEC-P08`). | `RF-02`, `RF-03` · `CU-01` | `F-001 p.1 §1`; `F-001 p.2 §3.2`; `DEC-P04`; `DEC-P08` | aprobado · umbral en `DEC-P05`; medición en `DEC-P04`/`DEC-P08` |
| `RNF-02` | **Timeout acotado:** toda invocación al padrón debe tener un tiempo máximo de espera definido. | Prueba con padrón demorado: ninguna invocación queda pendiente más allá de `3s` (`DEC-P05`). | `RF-04` · `CU-01` | `F-001 p.2 §3.3–3.4` | aprobado · valor en `DEC-P05` |
| `RNF-03` | **Seguridad de acceso:** las capacidades de la API exigen autenticación JWT / OAuth2 y autorización por rol (`CONSUMER` / `ADMIN`). | Pruebas de identidad inválida/ausente (`401`) y de rol insuficiente (`403`) según `DEC-P02`. | `RF-11` · `CU-01`–`CU-04` | `DEC-001` | aprobado · roles en `DEC-P02`; Keycloak diferido |
| `RNF-04` | **Desacoplamiento temporal de auditoría:** la respuesta al consumidor no debe esperar la persistencia histórica. | Prueba con consumidor de auditoría demorado: `CU-01` devuelve su respuesta mientras `CU-05` procesa después. La publicación previa y el `503` por su fallo no cambian esta asincronía (`DEC-P08`). | `RF-06`, `RF-07` · `CU-01`, `CU-05` | `F-001 p.1 §1`; `F-001 p.2 §3.5`; `DEC-P08` | aprobado · asincronía confirmado en `DEC-P08` |
| `RNF-05` | **Mantenibilidad de la adaptación:** el protocolo SOAP/XML y sus transformaciones deben quedar encapsulados fuera del dominio. | Prueba de arquitectura: el dominio no importa cliente SOAP, XML, HTTP ni framework; revisión de que la transformación vive en su adaptador. | `RF-04`, `RF-12` · `CU-01` | `F-001 p.3 §4`; `P-01` | aprobado |

## Métricas definidas y límites

- Los valores MVP de laboratorio (TTL `60s`, timeout `3s`, paginación `?page=0&size=20` máx. `100`, retención sin borrado automático y umbral local `HIT_CACHE < 50 ms`) quedaron aprobados en `DEC-P05`.
- No se fijan todavía métricas de producción (porcentaje de disponibilidad ni percentiles bajo carga real), fuera del alcance del MVP local.
