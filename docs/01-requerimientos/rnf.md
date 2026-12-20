# RNF — Requisitos no funcionales

Estado: `propuesto · pendiente de aprobación`. Cuando `F-001` no fija un umbral, se indica expresamente; no se inventan cifras.

| ID | Atributo de calidad y requisito | Métrica y criterio verificable | RF / CU | Origen | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `RNF-01` | **Desempeño de consultas recurrentes:** una respuesta `HIT_CACHE` debe evitar la latencia de invocación al padrón. | Comparar tiempo de respuesta y número de invocaciones SOAP entre `HIT_CACHE` y `FETCHED_SOAP`. Umbral numérico: pendiente `DEC-P05`. | `RF-02`, `RF-03` · `CU-01` | `F-001 p.1 §1`; `F-001 p.2 §3.2` | propuesto · umbral pendiente |
| `RNF-02` | **Timeout acotado:** toda invocación al padrón debe tener un tiempo máximo de espera definido. | Prueba con padrón demorado: ninguna invocación queda pendiente más allá del límite definido. Valor y mecanismo de configuración: pendientes `DEC-P05`. | `RF-04` · `CU-01` | `F-001 p.2 §3.3–3.4` | propuesto · valor pendiente |
| `RNF-03` | **Seguridad de acceso:** las capacidades de la API exigen autenticación JWT / OAuth2; la autorización por rol queda pendiente. | Pruebas de identidad inválida/ausente; pruebas de permisos solo cuando se apruebe la matriz `DEC-P02`. | `RF-11` · `CU-01`–`CU-04` | `DEC-001` | aprobado en principio · autorización pendiente |
| `RNF-04` | **Desacoplamiento temporal de auditoría:** la respuesta al consumidor no debe esperar la persistencia histórica. | Prueba con consumidor de auditoría demorado: `CU-01` devuelve su respuesta mientras `CU-05` procesa después. | `RF-06`, `RF-07` · `CU-01`, `CU-05` | `F-001 p.1 §1`; `F-001 p.2 §3.5` | propuesto |
| `RNF-05` | **Mantenibilidad de la adaptación:** el protocolo SOAP/XML y sus transformaciones deben quedar encapsulados fuera del dominio. | Prueba de arquitectura: el dominio no importa cliente SOAP, XML, HTTP ni framework; revisión de que la transformación vive en su adaptador. | `RF-04`, `RF-12` · `CU-01` | `F-001 p.3 §4`; `P-01` | propuesto |

## Métricas sin definir

- No se fija todavía un porcentaje de disponibilidad, un percentil de latencia, un TTL, un timeout ni un tamaño de página.
- Esos valores se propondrán según `DEC-002` y quedarán pendientes bajo `DEC-P05` hasta su aprobación.
