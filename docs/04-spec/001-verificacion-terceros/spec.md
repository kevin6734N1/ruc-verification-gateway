# SPEC — `001` · Verificación de terceros · MVP del gateway RUC

> Documento dueño del QUÉ y del PORQUÉ. Estado: aprobada por Kevin el 2026-12-20. La arquitectura, los contratos físicos, la infraestructura y las tareas se definirán después en ADR/plan y sus artefactos correspondientes.

## 1. Contexto y problema

| Campo | Valor |
| :--- | :--- |
| Feature | `001 · Verificación de terceros` |
| Estado | `aprobada` |
| Aprobación | Kevin · mensaje · 2026-12-20 |
| Dueño del negocio | Kevin |
| Versión / fecha | `v1 · 2026-12-20` |
| Constitución aplicada | [`docs/00-constitucion.md`](../../00-constitucion.md) · `v4` |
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
  * Cada verificación aceptada publica un evento con `eventId` único; una reentrega produce como máximo un registro histórico (`RN-07`, `RN-08`).
  * Los mensajes defectuosos o irrecuperables quedan aislados sin bloquear los demás eventos (`RN-09`, `DEC-P07`).
  * La respuesta de verificación no espera la persistencia histórica (`RNF-04`) y todas las capacidades de la API aplican la autenticación y los roles de `DEC-001` y `DEC-P02` (`RNF-03`).
* **Cómo sabremos que falló:** apareciendo tráfico al padrón por RUC inválidos, respuestas sin origen, errores almacenados como válidos, auditorías ausentes o duplicadas, bloqueo por mensajes defectuosos, acceso sin el rol aprobado o indicadores que contradigan `DEC-P04`.

## 3. Actores

| Actor / sistema | Objetivo en esta feature | Qué puede hacer | Qué no puede hacer | Origen |
| :--- | :--- | :--- | :--- | :--- |
| `ACT-01` · Sistema consumidor interno | Validar terceros dentro de sus propios flujos | Solicitar `CU-01` con rol `CONSUMER` | Acceder a `CU-02`–`CU-04` ni consultar directamente el padrón | `F-001 p.1 §2`; `DEC-P02`; `RN-16` |
| `ACT-02` · Operador / administrador de plataforma | Operar y supervisar el servicio | Solicitar `CU-02`, `CU-03` y `CU-04` con rol `ADMIN` | Alterar o borrar el historial desde las capacidades operativas | `F-001 p.1 §2`; `DEC-P02`; `RN-12` |
| `ACT-03` · Servicio padrón externo | Actuar como fuente autoritativa | Entregar datos cuando el gateway lo consulta en `CU-01` | Administrar el gateway; se admite que falle o agote el tiempo de espera | `F-001 p.1 §2`; `CU-01` |
| `ACT-04` · Servicio de auditoría asíncrona | Consolidar el historial | Ejecutar `CU-05` de forma idempotente y aislar mensajes defectuosos | Exponer capacidades de la API ni duplicar registros | `F-001 p.1 §2`; `CU-05`; `RN-08`, `RN-09` |

## 4. Historias priorizadas

**`P1` es entregable de forma independiente:** un consumidor ya puede verificar contribuyentes con seguridad, normalización, reutilización temporal y publicación de eventos. Las historias siguientes añaden persistencia histórica, invalidación y consultas operativas.

### P1 · Verificar un contribuyente mediante el gateway

* **Actor · valor:** `ACT-01` · validar un tercero sin acoplar su flujo al protocolo ni a la disponibilidad inmediata del padrón.
* **Flujo:** autenticar y autorizar; recibir el RUC; validar su formato; buscar una respuesta vigente; si existe, responder desde ella; si no, consultar al padrón dentro del límite aprobado; normalizar una respuesta válida; almacenarla solo si corresponde; devolver resultado y origen; publicar el evento de la verificación aceptada.
* **Trazabilidad:** `CU-01` · `RF-01`–`RF-04`, `RF-06`, `RF-11`, `RF-12` · `RN-01`–`RN-07`, `RN-11`, `RN-15`, `RN-16` · `RNF-01`, `RNF-02`, `RNF-03`, `RNF-05` · `ENT-001`–`ENT-004` · `EST-01` · `DEC-001`, `DEC-P01`–`DEC-P03`, `DEC-P05`, `DEC-P06`.
* **Escenarios de aceptación:**
  * `Dado un consumidor autorizado y un RUC válido sin respuesta vigente · Cuando el padrón entrega datos válidos · Entonces se devuelve la información normalizada conforme a DEC-P01, con origen FETCHED_SOAP, se aplica la vigencia de DEC-P05 y se publica un evento con eventId único.`
  * `Dado un RUC con respuesta válida y vigente · Cuando un consumidor autorizado solicita su verificación · Entonces se responde con origen HIT_CACHE sin invocar al padrón, se cumple RNF-01 y se publica el evento correspondiente.`
  * `Dado un identificador que no tiene exactamente 11 caracteres numéricos · Cuando se solicita CU-01 · Entonces se rechaza antes de consultar caché, padrón o eventos y no se genera tráfico externo ni auditoría.`
  * `Dado un RUC válido pero inexistente en el padrón · Cuando se solicita su verificación · Entonces se responde 404 NOT_FOUND conforme a DEC-P03 y DEC-P06, no se almacena en caché y se publica un evento NOT_FOUND.`
  * `Dado un RUC válido sin respuesta vigente · Cuando el padrón falla, agota el tiempo de espera o entrega un formato inesperado · Entonces se devuelve el error aprobado en DEC-P06, no se almacena como dato válido y se publica el evento fallido.`
  * `Dada una identidad ausente o inválida, o un rol insuficiente · Cuando se intenta verificar · Entonces se rechaza con 401 o 403 según RNF-03 y DEC-P02, sin entregar datos del contribuyente.`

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
* **Trazabilidad:** `CU-03`, `CU-04` · `RF-09`–`RF-11` · `RN-12`–`RN-15` · `RNF-03` · `ENT-003`, `ENT-005`, `ENT-006` · `DEC-P02`, `DEC-P04`, `DEC-P05`.
* **Escenarios de aceptación:**
  * `Dado un historial con más registros que el tamaño de una página · Cuando un operador autorizado consulta una página · Entonces recibe los elementos y metadatos definidos en DEC-P05, sin filtros ni ordenaciones adicionales.`
  * `Dados parámetros de paginación inválidos · Cuando un operador autorizado consulta el historial · Entonces se rechaza con 400 conforme a CU-03.`
  * `Dado un conjunto conocido de registros, incluido un histórico vacío · Cuando se consultan los indicadores · Entonces volumen, distribución por estado, tasa de caché y latencia promedio coinciden con las fórmulas y los casos de denominador cero de DEC-P04.`
  * `Dada una identidad ausente o inválida, o un rol insuficiente · Cuando se intenta consultar historial o indicadores · Entonces se rechaza con 401 o 403 según RNF-03 y DEC-P02.`

## 5. Requisitos

| ID | Requisito | Historia | Origen | Estado |
| :--- | :--- | :--- | :--- | :--- |
| `R-01` | El RUC contiene exactamente 11 caracteres numéricos. En `CU-01`, uno inválido se rechaza antes de caché, padrón o evento; en `CU-02`, el formato se valida después de autenticación y autorización. | P1, P3 | `RF-01`, `RF-05` · `RN-01`, `RN-02` · `CU-01`, `CU-02` · `DEC-P02` · `ENT-001` | vigente |
| `R-02` | Una respuesta válida y vigente se reutiliza sin invocar al padrón y cumple el criterio de desempeño aprobado. | P1 | `RF-03` · `RN-03` · `CU-01` · `RNF-01` · `DEC-P05` · `ENT-002` · `EST-01` | vigente |
| `R-03` | Si no existe respuesta vigente, se consulta al padrón dentro del timeout aprobado y toda respuesta válida se normaliza según el contrato aprobado. | P1 | `RF-02`, `RF-04` · `RN-04` · `CU-01` · `RNF-02`, `RNF-05` · `DEC-P01`, `DEC-P05` · `ENT-001`, `ENT-003` | vigente |
| `R-04` | Toda respuesta exitosa declara expresamente si su origen es `HIT_CACHE` o `FETCHED_SOAP`. | P1 | `RF-02` · `RN-11` · `CU-01` · `DEC-P01` · `ENT-003` | vigente |
| `R-05` | Solo los resultados válidos se almacenan temporalmente, con la vigencia configurable aprobada; una entrada expirada se trata como ausencia de respuesta vigente. | P1 | `RF-03` · `RN-04`, `RN-05` · `CU-01` · `DEC-P05` · `ENT-002` · `EST-01` | vigente |
| `R-06` | Un fallo, timeout o formato inesperado del padrón se notifica con la semántica aprobada, nunca se almacena como válido y produce el evento fallido correspondiente. | P1 | `RF-04`, `RF-06` · `RN-06`, `RN-07` · `CU-01` · `RNF-02` · `DEC-P05`, `DEC-P06` · `ENT-003`, `ENT-004` | vigente |
| `R-07` | Cada verificación aceptada, exitosa o fallida, publica un evento con `eventId` único; el RUC inválido queda excluido y las reentregas conservan ese identificador. | P1 | `RF-06` · `RN-07`, `RN-08` · `CU-01`, `CU-05` · `ENT-004` · `EST-02` | vigente |
| `R-08` | La persistencia histórica es asíncrona e idempotente por `eventId`: la respuesta al consumidor no espera a `CU-05` y una repetición no crea duplicados. | P2 | `RF-07` · `RN-08`, `RN-12` · `CU-01`, `CU-05` · `RNF-04` · `ENT-004`, `ENT-005` · `EST-02` | vigente |
| `R-09` | Un mensaje corrupto o ilegible se desvía a DLT sin bloquear el procesamiento de los demás eventos. | P2 | `RF-08` · `RN-09` · `CU-05` · `ENT-007` · `EST-02` | vigente |
| `R-10` | El historial es inmutable desde las capacidades operativas y no tiene borrado automático en el MVP. | P2, P4 | `RF-07` · `RN-12` · `CU-03`, `CU-05` · `DEC-P05` · `ENT-005` · `EST-02` | vigente |
| `R-11` | Un operador autorizado puede invalidar solamente la entrada temporal de un RUC específico; si ya está ausente, el resultado es idempotente y la siguiente verificación consulta al padrón. | P3 | `RF-05` · `RN-10` · `CU-02` · `DEC-P02`, `DEC-P03` · `ENT-002` · `EST-01` | vigente |
| `R-12` | El historial se consulta con la paginación y el envoltorio aprobado, sin filtros ni ordenaciones adicionales. | P4 | `RF-09` · `RN-13` · `CU-03` · `DEC-P05` · `ENT-005` | vigente |
| `R-13` | Las métricas se calculan desde todo el historial acumulado e incluyen volumen total, distribución por estado, tasa de acierto de caché y latencia promedio según las fórmulas aprobadas. | P4 | `RF-10` · `RN-14` · `CU-04` · `DEC-P04` · `ENT-003`, `ENT-005`, `ENT-006` | vigente |
| `R-14` | Todas las capacidades de la API exigen el mecanismo de autenticación aprobado y la autorización por rol; `CONSUMER` y `ADMIN` solo ejercen las capacidades asignadas. | P1, P3, P4 | `RF-11` · `RN-15` · `CU-01`–`CU-04` · `RNF-03` · `DEC-001`, `DEC-P02` | vigente |
| `R-15` | Un RUC válido pero inexistente produce `NOT_FOUND`, no se almacena en caché y genera un evento con ese mismo estado. | P1 | `RF-02`, `RF-03`, `RF-06` · `RN-05`–`RN-07` · `CU-01` · `DEC-P03`, `DEC-P06` · `ENT-003`, `ENT-004` | vigente |
| `R-16` | Los resultados de operación distinguen `OK`, `NOT_FOUND`, `ERROR_PROVEEDOR` y `TIMEOUT`, con la semántica de respuesta aprobada. | P1 | `RF-02` · `CU-01` · `DEC-P06` · `ENT-003` | vigente |
| `R-17` | Ante un fallo de persistencia desde `PENDIENTE`, se aplican los reintentos y esperas aprobados; si el fallo persiste, el evento va a DLT con su motivo sin bloquear los demás. | P2 | `RF-07` · `RN-08`, `RN-12` · `CU-05` · `DEC-P07` · `ENT-004`, `ENT-005` · `EST-02` | vigente |
| `R-18` | Los consumidores internos acceden al padrón únicamente mediante el gateway centralizado, no mediante consultas directas. | P1 | `RF-12` · `RN-16` · `CU-01` · `ACT-01`, `ACT-03` | vigente |
| `R-19` | La adaptación del protocolo del padrón y sus transformaciones quedan encapsuladas fuera del dominio. | P1 | `RF-04`, `RF-12` · `RN-16` · `CU-01` · `RNF-05` · `P-01` | vigente |

## 6. Reglas e invariantes

* `INV-01` · Rechazo temprano en `CU-01` y autorización previa al formato en `CU-02` (`RN-01`, `RN-02`; `R-01`); la viola consumir caché, padrón o eventos antes del rechazo.
* `INV-02` · Solo un resultado válido se almacena temporalmente (`RN-05`, `RN-06`, `DEC-P03`; `R-05`); la viola cachear errores, inexistencias, timeouts o datos vencidos como vigentes.
* `INV-03` · Toda respuesta exitosa declara su origen (`RN-11`; `R-04`).
* `INV-04` · `eventId` identifica una verificación aceptada y se conserva entre reentregas (`RN-07`, `RN-08`; `R-07`); la viola emitirlo por RUC inválido o duplicar el registro.
* `INV-05` · El historial es asíncrono, idempotente e inmutable (`RN-08`, `RN-12`, `RNF-04`; `R-08`, `R-10`); la viola bloquear `CU-01`, duplicar o alterar registros.
* `INV-06` · Un mensaje defectuoso o irrecuperable queda aislado (`RN-09`, `DEC-P07`; `R-09`, `R-17`).
* `INV-07` · El acceso está autenticado y autorizado por rol, también antes de validar el formato en `CU-02` (`DEC-001`, `DEC-P02`, `RNF-03`; `R-14`); la viola exponer una capacidad o dejar que `CONSUMER` administre.
* `INV-08` · El padrón se consume solo a través del gateway y su adaptación queda fuera del dominio (`RN-16`, `RNF-05`, `P-01`; `R-18`, `R-19`).
* `INV-09` · Las métricas derivan del historial y de las fórmulas aprobadas (`RN-14`, `DEC-P04`; `R-13`); la viola inventar ventanas, denominadores o filtros no aprobados.

**Prohibido:** cachear fallos, generar eventos por RUC inválido en `CU-01`, duplicar auditorías, alterar el historial, bloquear la cola por mensajes defectuosos, exponer capacidades sin el rol aprobado, eludir el gateway para llegar al padrón o introducir comportamiento nuevo solo en esta spec.

## 7. Fuera de alcance

* Implementación y puesta en marcha de Keycloak: queda diferida a una fase posterior; la autenticación y autorización aprobadas sí son obligatorias en este MVP (`DEC-001`, `DEC-P02`, `RF-11`).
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
| ¿Cómo se calculan las métricas y cómo se recuperan fallos de persistencia? | **Resueltos:** `DEC-P04` y `DEC-P07`. | Kevin · 2026-12-20 |
| ¿Debe exigirse autenticación y qué ocurre con Keycloak? | **Resuelto:** mecanismo obligatorio según `DEC-001`; Keycloak diferido. | Kevin · 2026-12-20 |
| ¿Quedan preguntas de negocio abiertas? | **Ninguna.** Las decisiones técnicas y de infraestructura pertenecen a ADR/plan y no se dan por aprobadas aquí. | Kevin · antes de aprobar el plan |

## 9. Historial de cambios (solo se agrega)

| Fecha | Requisito | Antes → después | Motivo | Commit |
| :--- | :--- | :--- | :--- | :--- |
| 2026-12-20 | `R-01`–`R-19` | Sin spec canónica → borrador inicial `001` | Primera spec canónica del MVP; formalizar el MVP sobre las fuentes aprobadas | `076c06f` |
| 2026-12-20 | SPEC 001 · `R-01`–`R-19` | Borrador versionado en `076c06f` → aprobada | Kevin aprobó la spec; habilita ADR/plan, no tasks ni implementación | Commit correctivo de simplificación documental |
