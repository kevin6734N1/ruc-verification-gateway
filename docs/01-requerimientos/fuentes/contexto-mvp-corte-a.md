# F-001 — Contexto MVP Gateway de Verificación de Terceros (Corte A)

| Campo | Valor |
| :--- | :--- |
| Tipo | Transcripción de trabajo del PDF suministrado por Kevin |
| Documento original | [PDF original en la raíz del proyecto](../../../Contexto%20MVP%20Gateway%20de%20Verificaci%C3%B3n%20de%20Terceros%20%28Corte%20A%29.pdf) |
| Páginas | 3 |
| Estado | `aprobado` |
| Aprobación | Kevin · 2026-12-20 |
| Contraste | texto extraído fiel · 2026-12-19 |
| Precedencia | Si esta transcripción discrepa del PDF original, manda el PDF original |

> Custodia y límite: el original está en la raíz del proyecto. Esta transcripción conserva el texto extraído con marcadores de página para trazabilidad; el contraste se hizo sobre texto extraído, no sobre la maquetación visual renderizada.

## Página 1

### Documento de contexto general · base para especificación funcional

**Gateway de Verificación de Terceros (RUC)**  
Contexto de negocio, actores, flujo operativo y reglas base para la extracción de RN, casos de uso y requisitos funcionales.

### 1. Contexto general y problema de negocio

En operaciones comerciales, financieras y administrativas en Perú, las organizaciones necesitan validar la identidad y situación tributaria de sus proveedores, clientes y socios antes de registrar operaciones o emitir comprobantes. La fuente oficial o padrón maestro suele residir en servicios heredados basados en mensajería SOAP/XML que presentan tiempos de respuesta elevados (entre 1 y 2 segundos por consulta) e intermitencias ocasionales.

Cuando múltiples áreas o sistemas internos consultan directamente ese servicio heredado, se producen cuellos de botella, latencia excesiva en los procesos operativos, dependencia de la disponibilidad inmediata del proveedor externo y ausencia de trazabilidad consolidada sobre quién consultó cada contribuyente, cuándo se realizó la consulta y cuál fue su resultado.

El Gateway de Verificación de Terceros (RUC) nace como un servicio intermediario centralizado que expone una interfaz REST moderna, desacopla a los consumidores internos de la complejidad del protocolo heredado, acelera las consultas recurrentes mediante almacenamiento temporal en memoria y garantiza el registro histórico asíncrono e inmutable de cada verificación realizada.

### 2. Actores y sistemas involucrados

| Actor / sistema | Tipo | Rol e interacción |
| :--- | :--- | :--- |
| Sistema consumidor interno | Actor externo (API) | Solicita la verificación de un tercero por su número de RUC para validar altas de proveedores o clientes en sus propios flujos. |
| Operador / administrador de plataforma | Actor humano | Monitorea el rendimiento mediante métricas agregadas, consulta el historial de auditoría e invalida manualmente entradas de caché cuando requiere forzar una actualización inmediata desde el padrón oficial. |
| Servicio padrón externo (SOAP/XML) | Sistema heredado | Fuente autoritativa que entrega los datos del contribuyente en XML. Presenta latencia alta y puede responder con errores temporales o tiempos de espera agotados. |
| Servicio de auditoría asíncrona | Proceso interno | Consume los eventos de negocio generados por cada intento de verificación y consolida el registro histórico garantizando que no existan duplicados. |

### 3. Escenario operativo y ciclo de vida de una consulta

El flujo principal se activa cada vez que se solicita verificar un contribuyente mediante su número de RUC. La numeración continúa en la página 2.

## Página 2

### 3. Escenario operativo y ciclo de vida de una consulta (continuación)

1. **Recepción y validación previa:** el sistema recibe el identificador RUC y comprueba que cumpla el formato estándar de 11 dígitos numéricos. Si el identificador no es válido, la solicitud se rechaza de inmediato sin generar tráfico hacia la caché, el servicio heredado ni el registro de eventos.
2. **Búsqueda en memoria temporal (Cache-Aside):** para evitar llamadas innecesarias al padrón lento, el sistema verifica primero si existe una respuesta válida y vigente almacenada en memoria. Si la encuentra, responde de forma inmediata indicando que el origen fue la caché (`HIT_CACHE`) y emite un evento de consulta completada.
3. **Consulta al servicio heredado (SOAP → REST):** si el RUC no está en caché o su registro expiró, el gateway transforma la solicitud, invoca al servicio padrón SOAP con un tiempo máximo de espera definido y convierte la respuesta XML en un objeto JSON estandarizado.
4. **Actualización de caché y manejo de fallos:** cuando el servicio externo entrega datos válidos, la respuesta se guarda temporalmente en caché con un tiempo de vida (TTL) configurable y se responde con origen `FETCHED_SOAP`. Si el servicio externo falla, responde con un formato inesperado o agota el tiempo de espera, la respuesta fallida **nunca** se almacena en caché y se notifica el error al consumidor.
5. **Registro asíncrono de auditoría:** cada verificación (exitosa o fallida) publica un evento con un identificador único (`eventId`). El proceso de auditoría consume dicho evento de forma idempotente: si un mismo evento llega más de una vez, solo se persiste una vez. Los mensajes corruptos o ilegibles se desvían automáticamente a una cola de errores (DLT) para no bloquear el procesamiento del resto de consultas.
6. **Invalidación manual y seguimiento operativo:** cuando un operador necesita obtener datos frescos antes de que venza el TTL, puede solicitar la invalidación de un RUC específico en caché. Asimismo, el sistema ofrece vistas de consulta sobre el historial de auditorías y métricas consolidadas (tasa de acierto de caché, latencia promedio y conteo por estado).

### 4. Alcance funcional de alto nivel (base para RF y casos de uso)

- **Consulta estandarizada de contribuyentes:** exponer `GET /api/v1/taxpayers/{ruc}` devolviendo la información normalizada del tercero, el origen del dato (`HIT_CACHE` o `FETCHED_SOAP`) y el estado de la operación.
- **Invalidación controlada de caché:** exponer `DELETE /api/v1/taxpayers/{ruc}/cache` para eliminar la entrada vigente de un contribuyente específico y forzar la lectura en el padrón oficial en la siguiente consulta.
- **Indicadores operativos y de rendimiento:** exponer `GET /api/v1/stats` para calcular métricas agregadas (volumen total, distribución por estado, tasa de cache hit y latencia promedio) a partir de los registros almacenados.
- **Consulta de trazabilidad histórica:** exponer `GET /api/v1/audits` para listar de forma paginada los eventos de verificación registrados de manera asíncrona.

## Página 3

### 4. Alcance funcional de alto nivel (continuación)

- **Adaptación de protocolo y resiliencia:** encapsular la comunicación SOAP/XML, la transformación de mensajes, los límites de tiempo de espera y el tratamiento controlado de fallos del proveedor externo.
- **Trazabilidad desacoplada y tolerancia a duplicados:** emitir eventos de negocio ante cada consulta y garantizar persistencia idempotente junto con desvío de mensajes defectuosos a una cola de descarte (DLT).

### 5. Directrices y restricciones de negocio (base para RN)

- **Formato estricto de RUC:** solo se admiten identificadores compuestos exactamente por 11 caracteres numéricos; cualquier otro valor debe ser rechazado antes de consumir recursos externos.
- **Política de no almacenamiento de errores:** los fallos temporales, timeouts o respuestas corruptas del padrón externo jamás deben almacenarse en caché, asegurando que la siguiente petición intente nuevamente la consulta real.
- **Vigencia temporal de los datos:** todo dato validado en caché posee un tiempo de vida (TTL) limitado para equilibrar rendimiento y actualidad de la información tributaria.
- **Idempotencia en la auditoría:** cada evento de verificación posee un identificador único; la recepción repetida de un mismo evento no debe duplicar registros en el historial.
- **Aislamiento de mensajes inválidos:** un evento malformado en el canal de auditoría no puede detener el flujo ni impedir el registro de las demás consultas.
- **Transparencia de origen:** toda respuesta exitosa debe indicar explícitamente si los datos provienen de caché (`HIT_CACHE`) o de una consulta reciente al servicio padrón (`FETCHED_SOAP`).

### 6. Escenario técnico de soporte

Para dar soporte al comportamiento descrito, el gateway se construirá con Java 25 LTS, Spring Boot 4.x, Spring Apache Camel (adaptación SOAP a REST), Spring Cache con Redis (almacenamiento temporal), Spring Kafka (mensajería asíncrona, idempotencia y DLT), PostgreSQL (persistencia de historial y control de eventos procesados) y documentación contractual mediante OpenAPI. La lógica de agregación de métricas y validaciones aprovechará programación funcional con Java Lambdas y Streams.

## Índice de citas recomendado

| Referencia | Contenido |
| :--- | :--- |
| `F-001 p.1 §1` | Problema, latencia del padrón, centralización y auditoría inmutable |
| `F-001 p.1 §2` | Actores y sistemas |
| `F-001 p.2 §3.1` | Validación estricta y rechazo sin tráfico ni eventos |
| `F-001 p.2 §3.2` | Cache-aside, `HIT_CACHE` y evento |
| `F-001 p.2 §3.3` | Consulta SOAP, timeout y normalización XML → JSON |
| `F-001 p.2 §3.4` | TTL, `FETCHED_SOAP` y prohibición de cachear errores |
| `F-001 p.2 §3.5` | `eventId`, idempotencia y DLT |
| `F-001 p.2 §3.6` | Invalidación manual, historial y métricas |
| `F-001 p.2 §4` | Cuatro endpoints de alto nivel |
| `F-001 p.3 §4` | Adaptación de protocolo y trazabilidad desacoplada |
| `F-001 p.3 §5` | Directrices y restricciones de negocio |
| `F-001 p.3 §6` | Stack de soporte, pendiente de ADR |
