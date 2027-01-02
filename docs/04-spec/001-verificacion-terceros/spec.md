# SPEC — `001` · Verificación de terceros · MVP del gateway RUC

> Documento dueño del QUÉ y del PORQUÉ. Estado: aprobada por Kevin el 2026-12-20; decisiones de laboratorio actualizadas y aprobadas el 2026-12-24. La arquitectura, los contratos físicos, la infraestructura y las tareas se definirán después en ADR/plan y sus artefactos correspondientes.

## 1. Contexto y problema

| Campo | Valor |
| :--- | :--- |
| Feature | `001 · Verificación de terceros` |
| Estado | `implementada` |
| Aprobación | Kevin · mensaje · 2026-12-20; actualizaciones · 2026-12-24; cierre de implementación · 2027-01-01 |
| Dueño del negocio | Kevin |
| Versión / fecha | `v1.2 · 2027-01-01` |
| Constitución aplicada | [`docs/00-constitucion.md`](../../00-constitucion.md) · `v5` |
| Fuente de contexto | [`F-001`](../../01-requerimientos/fuentes/contexto-mvp-corte-a.md) |

Las organizaciones necesitan validar la identidad y la situación tributaria de proveedores, clientes y socios antes de registrar operaciones. La consulta directa y repetida de múltiples sistemas internos al padrón heredado provoca latencia, dependencia de su disponibilidad inmediata y falta de trazabilidad consolidada (`F-001 p.1 §1`).

Se necesita una capacidad central que estandarice la verificación, reutilice temporalmente respuestas vigentes, aísle a los consumidores de la complejidad del padrón y conserve un historial asíncrono, inmutable y sin duplicados (`RF-12`, `RN-16`, `RN-12`).

**Fuentes canónicas:** [decisiones](../../01-requerimientos/decisiones.md) · [actores](../../01-requerimientos/actores.md) · [RN](../../01-requerimientos/rn.md) · [RF](../../01-requerimientos/rf.md) · [RNF](../../01-requerimientos/rnf.md) · [casos de uso](../../01-requerimientos/casos-uso.md) · [entidades](../../02-dominio/entidades.md) · [estados](../../02-dominio/estados.md) · [matrices](../../01-requerimientos/matrices.md). Esta spec cita esos IDs y no redefine sus descripciones canónicas.

## 2. Objetivo y criterio de éxito

* **Qué cambia para el usuario:** un consumidor interno autenticado obtiene una respuesta normalizada y conoce su origen; un operador autorizado puede invalidar datos temporales y consultar trazabilidad e indicadores sin alterar el historial (`ACT-01`, `ACT-02`, `CU-01`–`CU-04`).
* **Criterios de éxito:**
  * El 100 % de los RUC inválidos se rechaza según el orden de `CU-01`, sin caché, padrón ni evento (`RF-01`, `RN-01`, `RN-02`).
  * El 100 % de las respuestas exitosas sigue el contrato normalizado de `DEC-P01` y declara su origen (`RF-02`, `RN-11`).
  * Ningún fallo, timeout, resultado inexistente o formato inesperado se almacena o reutiliza como dato válido (`RN-05`, `RN-06`, `DEC-P03`, `DEC-P06`).
  * Una respuesta desde memoria temporal evita invocar al padrón y cumple `RNF-01` con el umbral aprobado en `DEC-P05`.
  * Cada verificación aceptada para respuesta publica antes de responder un evento con `eventId` único y `latenciaMs`; si el gateway confirma el fallo de publicación, se aplica `503` sin histórico y conservando la caché válida ya existente (`RN-07`, `RN-08`, `DEC-P04`, `DEC-P06`, `DEC-P08`).
  * Los mensajes defectuosos o irrecuperables quedan aislados sin bloquear los demás eventos (`RN-09`, `DEC-P07`).
  * La respuesta de verificación no espera la persistencia histórica (`RNF-04`) y todas las capacidades de la API aplican la autenticación y los roles de `DEC-001` y `DEC-P02` (`RNF-03`).
  * La latencia promedio usa la frontera de `DEC-P04` sobre todos los registros persistidos; `RNF-01` mide aparte el tiempo HTTP completo, incluida la publicación (`DEC-P04`, `DEC-P08`).
* **Cómo sabremos que falló:** apareciendo tráfico al padrón por RUC inválidos, respuestas exitosas sin evento, respuestas sin origen, errores almacenados como válidos, auditorías ausentes o duplicadas, bloqueo por mensajes defectuosos, acceso sin el rol aprobado o indicadores que contradigan `DEC-P04`.

## 3. Actores

| Actor / sistema | Objetivo en esta feature | Qué puede hacer | Qué no puede hacer | Origen |
| :--- | :--- | :--- | :--- | :--- |
| `ACT-01` · Sistema consumidor interno | Validar terceros dentro de sus propios flujos | Solicitar `CU-01` con rol `CONSUMER` | Acceder a `CU-02`–`CU-04` ni consultar directamente el padrón | `F-001 p.1 §2`; `DEC-P02`; `RN-16` |
| `ACT-02` · Operador / administrador de plataforma | Operar y supervisar el servicio | Solicitar `CU-02`, `CU-03` y `CU-04` con rol `ADMIN` | Alterar o borrar el historial desde las capacidades operativas | `F-001 p.1 §2`; `DEC-P02`; `RN-12` |
| `ACT-03` · Servicio padrón externo | Actuar como fuente autoritativa | Entregar datos cuando el gateway lo consulta en `CU-01` | Administrar el gateway; se admite que falle o agote el tiempo de espera | `F-001 p.1 §2`; `CU-01` |
| `ACT-04` · Servicio de auditoría asíncrona | Consolidar el historial | Ejecutar `CU-05` de forma idempotente y aislar mensajes defectuosos | Exponer capacidades de la API ni duplicar registros | `F-001 p.1 §2`; `CU-05`; `RN-08`, `RN-09` |

### D-008

**Vista general del MVP.** Vista derivada de `ACT-01`–`ACT-04`, `CU-01`–`CU-05`, `RF-02`–`RF-10`, `RN-01`–`RN-14`, `RNF-01`, `RNF-03`, `RNF-04`, `ENT-002`–`ENT-007`, `EST-01`, `EST-02` y `DEC-P04`–`DEC-P08`; no añade reglas ni stack.

```mermaid
%%{init: {"themeVariables": {"fontSize": "18px"}, "flowchart": {"nodeSpacing": 55, "rankSpacing": 75}} }%%
flowchart TB
    A["ACT-01 · CONSUMER"] -->|CU-01| B["Autenticar + validar RUC<br/>iniciar latenciaMs · DEC-P04"]
    B -. "Rechazo · RN-02 / RNF-03" .-> J["400 / 401 / 403<br/>sin evento"]
    B -->|Acceso y formato válidos| C[(ENT-002 · Caché)]
    C -->|HIT_CACHE| R["Preparar resultado ENT-003"]
    C -->|MISS / expirada| S["Adaptador SOAP<br/>timeout DEC-P05"]
    S --> P["ACT-03 · Padrón"]
    P -->|Válido + TTL| C
    P -->|Todos los resultados| R
    R --> E["ENT-004 listo<br/>eventId + fin de latenciaMs"]
    E --> U{Resultado de publicación<br/>DEC-P08}
    U -->|Publicado| O["Devolver resultado preparado"]
    U -->|Publicado| V["ACT-04 · CU-05 asíncrono"]
    U -->|Fallo confirmado| X["503 ProblemDetail<br/>sin aceptar para respuesta<br/>caché conservada"]
    U -. "Timeout incierto" .-> Y["Riesgo ADR/plan<br/>reconciliación + eventId"]
    V --> W{eventId nuevo · RN-08}
    W -->|No| Z["No duplicar"]
    W -->|Sí| H[(ENT-005 · Historial inmutable)]
    V -. "RN-09 / DEC-P07" .-> D[(ENT-007 · EN_DLT)]
    H -->|CU-03 audits| Q["ACT-02 · ADMIN"]
    H --> M["ENT-006 · Métricas<br/>DEC-P04"]
    M -->|CU-04 stats| Q
    Q -->|CU-02 invalidar · RN-10| C
```

**Lectura:** `latenciaMs` termina al preparar `ENT-004`; no incluye publicación ni envío HTTP. `RNF-01` mide todo el recorrido HTTP, incluida la publicación. Los errores del padrón no se cachean y también preparan su evento antes de la respuesta (`RN-06`, `RN-07`). `ENT-007` (DLT) es distinto de `ENT-005`; por tanto no integra el historial usado por `CU-03`/`CU-04` ni las métricas de `DEC-P04`/`R-13`. El diagrama no resuelve un timeout incierto; esa reconciliación queda para ADR/plan (`DEC-P08`).

## 4. Historias priorizadas

**`P1` es entregable de forma independiente:** un consumidor ya puede verificar contribuyentes con seguridad, normalización, reutilización temporal y publicación de eventos. Las historias siguientes añaden persistencia histórica, invalidación y consultas operativas.

### P1 · Verificar un contribuyente mediante el gateway

* **Actor · valor:** `ACT-01` · validar un tercero sin acoplar su flujo al protocolo ni a la disponibilidad inmediata del padrón.
* **Flujo:** autenticar y autorizar; recibir el RUC; validar su formato; iniciar la medición de `latenciaMs`; buscar una respuesta vigente; si no existe, consultar al padrón dentro del límite aprobado y normalizar una respuesta válida; almacenar el resultado solo si corresponde; preparar el resultado y el evento con `latenciaMs`; publicar el evento antes de responder; si la publicación falla, aplicar `DEC-P08`; si publica, devolver resultado y origen sin esperar la persistencia histórica.
* **Trazabilidad:** `CU-01` · `RF-01`–`RF-04`, `RF-06`, `RF-11`, `RF-12` · `RN-01`–`RN-07`, `RN-11`, `RN-15`, `RN-16` · `RNF-01`–`RNF-05` · `ENT-001`–`ENT-004` · `EST-01` · `DEC-001`, `DEC-P01`–`DEC-P06`, `DEC-P08`.
* **Escenarios de aceptación:**
  * `Dado un consumidor autorizado y un RUC válido sin respuesta vigente · Cuando el padrón entrega datos válidos · Entonces se aplica la vigencia de DEC-P05, se publica un evento con eventId único y latenciaMs según DEC-P04, y se devuelve la información normalizada conforme a DEC-P01 con origen FETCHED_SOAP.`
  * `Dado un RUC con respuesta válida y vigente · Cuando un consumidor autorizado solicita su verificación · Entonces se publica el evento con latenciaMs y se responde con origen HIT_CACHE sin invocar al padrón, cumpliendo el tiempo HTTP completo de RNF-01.`
  * `Dado un identificador que no tiene exactamente 11 caracteres numéricos · Cuando se solicita CU-01 · Entonces se rechaza antes de consultar caché, padrón o eventos y no se genera tráfico externo ni auditoría.`
  * `Dado un RUC válido pero inexistente en el padrón · Cuando se solicita su verificación · Entonces se publica un evento NOT_FOUND con latenciaMs, se responde 404 NOT_FOUND conforme a DEC-P03 y DEC-P06, y no se almacena en caché.`
  * `Dado un RUC válido sin respuesta vigente · Cuando el padrón falla, agota el tiempo de espera o entrega un formato inesperado · Entonces se publica el evento fallido con latenciaMs, se devuelve el error aprobado en DEC-P06 y no se almacena como dato válido.`
  * `Dada una identidad ausente o inválida, o un rol insuficiente · Cuando se intenta verificar · Entonces se rechaza con 401 o 403 según RNF-03 y DEC-P02, sin entregar datos del contribuyente.`
  * `Dado un resultado preparado y, si corresponde, ya almacenado en caché · Cuando el gateway confirma que falló la publicación del evento · Entonces se responde 503 ProblemDetail conforme a DEC-P06 y DEC-P08, no se acepta la verificación para respuesta ni se crea histórico, y se conserva la entrada válida si existe; un reintento puede responder HIT_CACHE y publicar su propio evento.`

### P2 · Consolidar una auditoría asíncrona, idempotente e inmutable

* **Actor · valor:** `ACT-04` ejecuta el proceso; `ACT-02` obtiene un historial confiable sin que su persistencia demore la respuesta de `CU-01`.
* **Flujo:** recibir el evento publicado por `P1`; validar que sea legible; detectar duplicados por `eventId`; persistir una sola vez de forma asíncrona; ante fallos aplicar `DEC-P07`; aislar mensajes defectuosos o irrecuperables y continuar con los demás.
* **Trazabilidad:** `CU-05` · `RF-06`–`RF-08` · `RN-07`–`RN-09`, `RN-12` · `RNF-04` · `ENT-004`, `ENT-005`, `ENT-007` · `EST-02` · `DEC-P07`.
* **Escenarios de aceptación:**
  * `Dado un evento legible y nuevo · Cuando se procesa · Entonces se persiste como máximo un registro y la respuesta de CU-01 no espera esa persistencia, conforme a RNF-04.`
  * `Dado un evento ya persistido · Cuando se recibe otra entrega con el mismo eventId · Entonces no se crea un segundo registro histórico.`
  * `Dado un mensaje corrupto o ilegible · Cuando se procesa junto con eventos válidos · Entonces se desvía a DLT y los eventos válidos continúan.`
  * `Dado un fallo de persistencia desde PENDIENTE · Cuando fallan los reintentos con las esperas de DEC-P07 · Entonces el evento se desvía a DLT con el motivo del error y no bloquea los demás.`
  * `Dado un registro histórico persistido · Cuando se intenta modificarlo o borrarlo desde una capacidad operativa · Entonces se rechaza y el historial permanece inmutable conforme a RN-12.`

### P3 · Invalidar manualmente la vigencia de un contribuyente

* **Actor · valor:** `ACT-02` · obtener datos frescos antes del vencimiento normal sin afectar a otros contribuyentes.
* **Flujo:** autenticar y autorizar con rol `ADMIN` antes de validar el formato; recibir un RUC válido; eliminar solamente su entrada temporal; confirmar el resultado idempotente; permitir que la siguiente verificación consulte al padrón.
* **Trazabilidad:** `CU-02` · `RF-05`, `RF-11` · `RN-01`, `RN-10`, `RN-15` · `RNF-03` · `ENT-002` · `EST-01` · `DEC-P02`, `DEC-P03`.
* **Escenarios de aceptación:**
  * `Dado un RUC válido con entrada vigente · Cuando un operador autorizado la invalida · Entonces solo esa entrada deja de estar disponible y la siguiente CU-01 consulta al padrón.`
  * `Dado un RUC válido cuya entrada ya está ausente · Cuando un operador autorizado la invalida · Entonces se responde 204 No Content de forma idempotente conforme a DEC-P03.`
  * `Dado un RUC inválido · Cuando un operador autorizado intenta invalidarlo · Entonces se rechaza con 400 sin eliminar entradas.`
  * `Dada una identidad ausente o inválida, o un rol insuficiente · Cuando se intenta invalidar · Entonces se rechaza con 401 o 403 antes de validar el formato y sin eliminar entradas, conforme a CU-02 y DEC-P02.`

### P4 · Consultar trazabilidad histórica e indicadores operativos

* **Actor · valor:** `ACT-02` · entender el uso, los resultados y el rendimiento del servicio.
* **Flujo:** autenticar y autorizar con rol `ADMIN`; consultar el historial con la paginación aprobada; consultar indicadores calculados desde todo el historial acumulado según las fórmulas aprobadas.
* **Trazabilidad:** `CU-03`, `CU-04` · `RF-09`–`RF-11` · `RN-12`–`RN-15` · `RNF-03` · `ENT-003`, `ENT-005`, `ENT-006` · `DEC-P02`, `DEC-P04`, `DEC-P05`, `DEC-P08`.
* **Escenarios de aceptación:**
  * `Dado un historial con más registros que el tamaño de una página · Cuando un operador autorizado consulta una página · Entonces recibe los elementos y metadatos definidos en DEC-P05, sin filtros ni ordenaciones adicionales.`
  * `Dados parámetros de paginación inválidos · Cuando un operador autorizado consulta el historial · Entonces se rechaza con 400 conforme a CU-03.`
  * `Dado un conjunto conocido de registros con todos los estados, incluido un histórico vacío · Cuando se consultan los indicadores · Entonces volumen, distribución por estado, tasa de caché y latencia promedio coinciden con las fórmulas, la frontera de latenciaMs y los casos de denominador cero de DEC-P04; los rechazos sin evento de DEC-P08 quedan excluidos.`
  * `Dada una identidad ausente o inválida, o un rol insuficiente · Cuando se intenta consultar historial o indicadores · Entonces se rechaza con 401 o 403 según RNF-03 y DEC-P02.`

## 5. Requisitos

| ID | Requisito | Historia | Origen | Estado |
| :--- | :--- | :--- | :--- | :--- |
| `R-01` | El RUC contiene exactamente 11 caracteres numéricos. En `CU-01`, uno inválido se rechaza antes de caché, padrón o evento; en `CU-02`, el formato se valida después de autenticación y autorización. | P1, P3 | `RF-01`, `RF-05` · `RN-01`, `RN-02` · `CU-01`, `CU-02` · `DEC-P02` · `ENT-001` | implementado |
| `R-02` | Una respuesta válida y vigente se reutiliza sin invocar al padrón y cumple el criterio de desempeño aprobado. | P1 | `RF-03` · `RN-03` · `CU-01` · `RNF-01` · `DEC-P05` · `ENT-002` · `EST-01` | implementado · ver nota de desvío de desempeño en §8 y §9 |
| `R-03` | Si no existe respuesta vigente, se consulta al padrón dentro del timeout aprobado y toda respuesta válida se normaliza según el contrato aprobado. | P1 | `RF-02`, `RF-04` · `RN-04` · `CU-01` · `RNF-02`, `RNF-05` · `DEC-P01`, `DEC-P05` · `ENT-001`, `ENT-003` | implementado |
| `R-04` | Toda respuesta exitosa declara expresamente si su origen es `HIT_CACHE` o `FETCHED_SOAP`. | P1 | `RF-02` · `RN-11` · `CU-01` · `DEC-P01` · `ENT-003` | implementado |
| `R-05` | Solo los resultados válidos se almacenan temporalmente, con la vigencia configurable aprobada; una entrada expirada se trata como ausencia de respuesta vigente. | P1 | `RF-03` · `RN-04`, `RN-05` · `CU-01` · `DEC-P05` · `ENT-002` · `EST-01` | implementado |
| `R-06` | Un fallo, timeout o formato inesperado del padrón se notifica con la semántica aprobada, nunca se almacena como válido y produce el evento fallido correspondiente. | P1 | `RF-04`, `RF-06` · `RN-06`, `RN-07` · `CU-01` · `RNF-02` · `DEC-P05`, `DEC-P06` · `ENT-003`, `ENT-004` | implementado |
| `R-07` | Cada verificación aceptada para respuesta, exitosa o fallida, publica antes de responder un evento con `eventId` único y `latenciaMs` según `DEC-P04`; si la publicación falla se aplica `DEC-P08`. El RUC inválido queda excluido y las reentregas conservan ese identificador. | P1 | `RF-06` · `RN-07`, `RN-08` · `CU-01`, `CU-05` · `RNF-01`, `RNF-04` · `DEC-P04`, `DEC-P06`, `DEC-P08` · `ENT-003`, `ENT-004` · `EST-02` | implementado |
| `R-08` | La persistencia histórica es asíncrona e idempotente por `eventId`: la respuesta al consumidor no espera a `CU-05` y una repetición no crea duplicados. | P2 | `RF-07` · `RN-08`, `RN-12` · `CU-01`, `CU-05` · `RNF-04` · `ENT-004`, `ENT-005` · `EST-02` | implementado |
| `R-09` | Un mensaje corrupto o ilegible se desvía a DLT sin bloquear el procesamiento de los demás eventos. | P2 | `RF-08` · `RN-09` · `CU-05` · `ENT-007` · `EST-02` | implementado |
| `R-10` | El historial es inmutable desde las capacidades operativas y no tiene borrado automático en el MVP. | P2, P4 | `RF-07` · `RN-12` · `CU-03`, `CU-05` · `DEC-P05` · `ENT-005` · `EST-02` | implementado |
| `R-11` | Un operador autorizado puede invalidar solamente la entrada temporal de un RUC específico; si ya está ausente, el resultado es idempotente y la siguiente verificación consulta al padrón. | P3 | `RF-05` · `RN-10` · `CU-02` · `DEC-P02`, `DEC-P03` · `ENT-002` · `EST-01` | implementado |
| `R-12` | El historial se consulta con la paginación y el envoltorio aprobado, sin filtros ni ordenaciones adicionales. | P4 | `RF-09` · `RN-13` · `CU-03` · `DEC-P05` · `ENT-005` | implementado |
| `R-13` | Las métricas se calculan desde todo el historial acumulado e incluyen volumen total, distribución por estado, tasa de acierto de caché y latencia promedio según las fórmulas aprobadas. `latenciaPromedioMs` promedia `latenciaMs` de todas las verificaciones aceptadas para respuesta persistidas, incluidos `NOT_FOUND`, `ERROR_PROVEEDOR` y `TIMEOUT`, con la frontera de `DEC-P04`; los rechazos sin evento quedan fuera. | P4 | `RF-10` · `RN-14` · `CU-04` · `DEC-P04`, `DEC-P08` · `ENT-003`, `ENT-005`, `ENT-006` | implementado |
| `R-14` | Todas las capacidades de la API exigen el mecanismo de autenticación aprobado y la autorización por rol; `CONSUMER` y `ADMIN` solo ejercen las capacidades asignadas. | P1, P3, P4 | `RF-11` · `RN-15` · `CU-01`–`CU-04` · `RNF-03` · `DEC-001`, `DEC-P02` | implementado |
| `R-15` | Un RUC válido pero inexistente produce `NOT_FOUND`, no se almacena en caché y genera un evento con ese mismo estado. | P1 | `RF-02`, `RF-03`, `RF-06` · `RN-05`–`RN-07` · `CU-01` · `DEC-P03`, `DEC-P06` · `ENT-003`, `ENT-004` | implementado |
| `R-16` | Los resultados de operación de las verificaciones aceptadas para respuesta distinguen `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR` y `TIMEOUT`, con la semántica de respuesta aprobada; el `503` no crea `estadoOperacion` en la respuesta y la ausencia de evento solo se afirma para un fallo confirmado de publicación. | P1 | `RF-02` · `CU-01` · `DEC-P06`, `DEC-P08` · `ENT-003` | implementado |
| `R-17` | Ante un fallo de persistencia desde `PENDIENTE`, se aplican los reintentos y esperas aprobados; si el fallo persiste, el evento va a DLT con su motivo sin bloquear los demás. | P2 | `RF-07` · `RN-08`, `RN-12` · `CU-05` · `DEC-P07` · `ENT-004`, `ENT-005`, `ENT-007` · `EST-02` | implementado |
| `R-18` | Los consumidores internos acceden al padrón únicamente mediante el gateway centralizado, no mediante consultas directas. | P1 | `RF-12` · `RN-16` · `CU-01` · `ACT-01`, `ACT-03` | implementado |
| `R-19` | La adaptación del protocolo del padrón y sus transformaciones quedan encapsuladas fuera del dominio. | P1 | `RF-04`, `RF-12` · `RN-16` · `CU-01` · `RNF-05` · `P-01` | implementado |

## 6. Reglas e invariantes

* `INV-01` · Rechazo temprano en `CU-01` y autorización previa al formato en `CU-02` (`RN-01`, `RN-02`; `R-01`); la viola consumir caché, padrón o eventos antes del rechazo.
* `INV-02` · Solo un resultado válido se almacena temporalmente (`RN-05`, `RN-06`, `DEC-P03`; `R-05`); la viola cachear errores, inexistencias, timeouts o datos vencidos como vigentes.
* `INV-03` · Toda respuesta exitosa declara su origen (`RN-11`; `R-04`).
* `INV-04` · `eventId` identifica una verificación aceptada para respuesta y se conserva entre reentregas (`RN-07`, `RN-08`, `DEC-P08`; `R-07`); la viola emitirlo por RUC inválido, devolver éxito sin publicarlo o duplicar el registro.
* `INV-05` · El historial es asíncrono, idempotente e inmutable (`RN-08`, `RN-12`, `RNF-04`; `R-08`, `R-10`); la viola bloquear `CU-01`, duplicar o alterar registros.
* `INV-06` · Un mensaje defectuoso o irrecuperable queda aislado (`RN-09`, `DEC-P07`; `R-09`, `R-17`).
* `INV-07` · El acceso está autenticado y autorizado por rol, también antes de validar el formato en `CU-02` (`DEC-001`, `DEC-P02`, `RNF-03`; `R-14`); la viola exponer una capacidad o dejar que `CONSUMER` administre.
* `INV-08` · El padrón se consume solo a través del gateway y su adaptación queda fuera del dominio (`RN-16`, `RNF-05`, `P-01`; `R-18`, `R-19`).
* `INV-09` · Las métricas derivan del historial, de las fórmulas y de la frontera de `latenciaMs` aprobadas (`RN-14`, `DEC-P04`, `DEC-P08`; `R-13`); la viola inventar ventanas, denominadores, filtros, poblaciones o fronteras de medición no aprobadas.

**Prohibido:** cachear fallos, generar eventos por RUC inválido en `CU-01`, devolver éxito sin publicar el evento, duplicar auditorías, alterar el historial, bloquear la cola por mensajes defectuosos, exponer capacidades sin el rol aprobado, medir latencia con otra frontera, eludir el gateway para llegar al padrón o introducir comportamiento nuevo solo en esta spec.

**Riesgo para ADR/plan:** un timeout de publicación puede dejar un resultado incierto y ocultar una entrega previa. La reconciliación y el `eventId` para reintentos del consumidor deben resolverse antes de producción; el `503` no demuestra por sí solo que no exista el evento (`DEC-P08`).

## 7. Fuera de alcance

* Implementación y puesta en marcha de Keycloak: queda diferida a una fase posterior; la autenticación y autorización aprobadas sí son obligatorias en este MVP (`DEC-001`, `DEC-P02`, `RF-11`).
* Outbox o publicación durable para producción: queda como opción preferida para una fase futura, fuera de este MVP de laboratorio y sujeta a ADR; no implica aprobar un stack (`DEC-P08`).
* Métricas de producción, disponibilidad bajo carga real o percentiles no aprobados; los únicos criterios cuantificados son los de laboratorio citados por `RNF-01`–`RNF-05` y `DEC-P05`.
* Filtros u ordenaciones de auditoría adicionales a los aprobados (`RF-09`, `CU-03`, `DEC-P05`).
* Borrado automático del historial en el MVP (`DEC-P05`, `RN-12`).
* Selección tecnológica, topología, hosts, puertos, variables de entorno, comparación de alternativas de despliegue, contratos físicos y tareas: se resolverán en ADR/plan, según la constitución §4.
* Instalación de dependencias, preparación de homelab o despliegue como parte de esta entrega documental.
* Modificación de la lógica interna del padrón externo; `ACT-03` es una fuente autoritativa externa.
* **Intocables:** las fuentes aprobadas `F-001`, `DEC-*`, `RN-*`, `RF-*`, `RNF-*`, `CU-*`, `ACT-*`, `ENT-*` y `EST-*`; cualquier cambio debe realizarse en su documento dueño y propagarse por trazabilidad, no solo aquí.

## 8. Preguntas resueltas y abiertas

| Pregunta | Respuesta | Quién / cuándo |
| :--- | :--- | :--- |
| ¿Quién puede verificar, invalidar, consultar auditorías y métricas? | **Resuelta:** roles y orden de autorización en `DEC-P02` y `CU-01`–`CU-04`. | Kevin · 2026-12-20 |
| ¿Cómo se normaliza el contribuyente y cómo se tratan inexistencia, errores y valores MVP? | **Resueltos:** `DEC-P01`, `DEC-P03`, `DEC-P05` y `DEC-P06`; esta spec los cita sin redefinirlos. | Kevin · 2026-12-20 |
| ¿Cómo se calculan las métricas y cómo se recuperan fallos de persistencia? | **Resueltos:** fórmulas y frontera de `latenciaMs` en `DEC-P04`; reintentos y DLT en `DEC-P07`. | Kevin · 2026-12-20; frontera actualizada · 2026-12-24 |
| ¿Debe exigirse autenticación y qué ocurre con Keycloak? | **Resuelto:** mecanismo obligatorio según `DEC-001`; Keycloak diferido. | Kevin · 2026-12-20 |
| ¿Qué ocurre si falla la publicación del evento? | **Resuelto para fallo confirmado en laboratorio:** publicación previa a la respuesta, `503 ProblemDetail`, verificación no aceptada para respuesta y caché válida conservada según `DEC-P08`; outbox queda para producción. Un timeout con resultado incierto queda como riesgo para ADR/plan. | Kevin · 2026-12-24 |
| ¿Quedan preguntas de negocio abiertas? | **Ninguna.** Las decisiones técnicas y de infraestructura pertenecen a ADR/plan y no se dan por aprobadas aquí. | Kevin · antes de aprobar el plan |
| ¿Cumple `RNF-01` (`media < 50 ms` en HIT_CACHE) bajo concurrencia real? | **Resuelto como límite de laboratorio aceptado (Kevin · 2027-01-02):** bajo concurrencia real de 30 hilos simultáneos (`ramp_time=0`), la media HIT_CACHE es **62,2 ms > 50 ms** (p95=88, p99=98, 0/300 errores, Opción B Windows). Las corridas v1 de T-11/T-19 (media 8,2–11,3 ms) usaban `ramp_time=5` que degeneraba a ejecución serial (`allThreads=1`) — no medían concurrencia real. Kevin acepta el desvío como límite de laboratorio documentado (issue `C6-05`); el umbral `DEC-P05` aplica a cliente único. Posibles optimizaciones (pools Lettuce/HikariCP, publicación Kafka) quedan como trabajo futuro pre-producción. | Kevin · 2027-01-02 |

## 9. Historial de cambios (solo se agrega)

| Fecha | Requisito | Antes → después | Motivo | Commit |
| :--- | :--- | :--- | :--- | :--- |
| 2026-12-20 | `R-01`–`R-19` | Sin spec canónica → borrador inicial `001` | Primera spec canónica del MVP; formalizar el MVP sobre las fuentes aprobadas | `076c06f` |
| 2026-12-20 | SPEC 001 · `R-01`–`R-19` | Borrador versionado en `076c06f` → aprobada | Kevin aprobó la spec; habilita ADR/plan, no tasks ni implementación | Commit correctivo de simplificación documental |
| 2026-12-24 | `R-17` | Trazabilidad sin `ENT-007` → se incorpora `ENT-007` | Alinear la referencia con `DEC-P07` y la ampliación de `ENT-007`/`EN_DLT`; aclaración sin cambio de comportamiento | `cd27b02` |
| 2026-12-24 | `R-07`, `R-13`, `R-16` | Publicación ambigua y `latenciaMs` sin frontera → publicación previa con `503` y caché conservada (`DEC-P08`), y medición según `DEC-P04` | Kevin aprobó la opción A para laboratorio y la definición de latencia; outbox queda fuera del MVP | `cd27b02` |
| 2026-12-24 | `R-07`, `R-16` | `503` sin distinguir el resultado → garantía de ausencia de evento solo para fallo confirmado; timeout incierto derivado a ADR/plan | Evitar prometer que un timeout demuestra que el broker no recibió el evento | `cd27b02` |
| 2026-12-24 | `D-008` | Sin vista general → vista Mermaid derivada de actores, flujos, publicación, auditoría y métricas | Facilitar la lectura de la spec sin cambiar comportamiento; explicitar que DLT no integra `ENT-005` ni las métricas | `cd27b02` |
| 2026-12-24 | `D-008` | Vista general → ajustes de legibilidad sugeridos por Verifier | Rotular caminos, incluir `ENT-006` y precisar las citas; cambios presentacionales sin alterar reglas | `cd27b02` |
| 2026-12-24 | `D-008` | Orientación horizontal → vertical, fuente y espaciado ampliados | Mejorar la lectura del diagrama sin cambiar sus nodos ni relaciones | Este commit |
| 2027-01-01 | `R-01`–`R-19` | Estado `vigente` → `implementado`; spec `v1.1` → `v1.2` | Cierre de la feature 001 (checkpoint C-6, tareas T-01–T-21): los 19 requisitos están implementados en `backend/` y demostrados por sustests (`*Test` unitarias + `*IT` con Testcontainers/WireMock + recorrido E2E P1–P4 + carga integral JMeter T-19 con `media 10,4 ms < 50 ms`, `p95=20 ms`, `p99=24 ms`, 352 eventos = 352 filas sin duplicados). Alcance verificable de `R-18` en este repo: centralización y encapsulación del padrón dentro del gateway y consumo exclusivo por `:8080` en laboratorio (T-02/T-07/T-10/T-11/T-19); impedir acceso directo de otros sistemas externos reales es control de red/política fuera del alcance demostrable por tests. Evidencia en `output/c2-p1/`–`output/c6-cierre/` (no versionada). | Commit de cierre C-6 |
| 2027-01-02 | `R-02` / `RNF-01` | «Cumple `media < 50 ms`» (medido en serial encubierto) → **desvío aceptado como límite de laboratorio**: bajo concurrencia real de 30 hilos, media **62,2 ms > 50 ms** (p95=88, p99=98, 0/300 errores) | Corrección tras detectar que el plan JMeter tenía `ramp_time=5` (degeneraba a serial, `allThreads=1`): las corridas v1 de T-11/T-19 no medían concurrencia real. Enmienda `ramp_time=0` autorizada por Kevin (issue `C6-01`); re-ejecución v2 Opción B con concurrencia real (`allThreads` hasta 30) revela el desvío. Kevin **acepta el desvío** como límite de laboratorio documentado (issue `C6-05`, opción 1): el umbral `DEC-P05` aplica a cliente único; bajo 30 hilos simultáneos el laboratorio sostiene ~62 ms sin errores. Las cifras «< 50 ms» de la entrada anterior corresponden a medición serial, no concurrente. Posibles optimizaciones (pools Lettuce/HikariCP, publicación Kafka asíncrona) registradas como trabajo futuro pre-producción en `output/issues.md`. Evidencia: `output/c6-cierre/2027-01-02-t19-v2-opB-concurrencia-real-evidencia.md`. | Commit de documentación del desvío |
