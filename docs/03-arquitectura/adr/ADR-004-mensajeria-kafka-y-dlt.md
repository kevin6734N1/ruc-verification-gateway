# ADR-004 · Mensajería asíncrona, idempotencia y DLT con Kafka

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-28 · enmendado 2026-12-30` |
| Fecha | `2026-12-28` |
| Dueño | Kevin |
| Requisitos | `RF-06`, `RF-07`, `RF-08`, `RN-07`, `RN-08`, `RN-09`, `RNF-01`, `RNF-04`, `DEC-P04`, `DEC-P06`, `DEC-P07`, `DEC-P08`, `ENT-004`, `ENT-007`, `EST-02` |

## Contexto

Cada verificación aceptada para respuesta debe publicar un evento con `eventId` único y `latenciaMs` antes de devolver la respuesta HTTP (`DEC-P04`, `DEC-P08`). Si el gateway confirma el fallo de publicación, responde `503 ProblemDetail` sin crear histórico ni `estadoOperacion`, conservando la caché válida existente. La persistencia histórica debe ser asíncrona (`RNF-04`), idempotente por `eventId` (`RN-08`), aislar mensajes corruptos/ilegibles (`RN-09`) y reintentar fallos de persistencia **3 reintentos después del intento inicial** —4 intentos totales— con esperas `1s`, `2s`, `4s` antes de desviar a DLT (`DEC-P07`).

## Decisión

**API seleccionada:** **Spring Kafka** para productor, consumidor, manejo de errores y DLT; **Apache Camel queda limitado a la adaptación SOAP/XML** (`ADR-002`, `F-001 p.3 §6`).

1. **Broker:** Apache Kafka en modo **KRaft** (sin ZooKeeper), una sola instancia para laboratorio, con conexión mediante `KAFKA_BOOTSTRAP_SERVERS` (`ADR-007`).
2. **Tópicos:**
   - Principal: `ruc.verification.events` (`KAFKA_TOPIC_EVENTS`), con **3 particiones para laboratorio** y clave de mensaje `eventId`; Kafka reparte por hash de ese identificador y no garantiza orden por RUC.
   - DLT: `ruc.verification.events.dlt` (`KAFKA_TOPIC_DLT`), que conserva el payload original en el `value` del registro (`mensajeOriginal` lógico de `ENT-007`) y las cabeceras propias `motivoError` y `recibidoEn`.
3. **Productor (`CU-01`):**
   - `acks=all`, `enable.idempotence=true`, `linger.ms=0` (reduce latencia en el camino caliente de `RNF-01`).
   - Timeouts iniciales de laboratorio: `max.block.ms=5000`, `request.timeout.ms=2000`, `delivery.timeout.ms=5000` y espera aplicativa del `Future` mediante `KAFKA_SEND_TIMEOUT_MS=5500`. Son cotas distintas: bloqueo previo de `send()`, respuesta por petición, entrega completa y espera del llamador; no forman una única cota HTTP total.
   - Espera explícitamente el `CompletableFuture` del broker antes de retornar al controlador; **no** espera al consumidor ni a PostgreSQL (`RNF-04`).
4. **Consumidor (`CU-05`):**
   - El consumer es el listener **Spring Kafka** del gateway, dentro de un *consumer group* de auditoría; JMeter solo genera las llamadas HTTP que originan los eventos.
   - Deserialización defensiva con `ErrorHandlingDeserializer` y validación explícita del esquema: JSON inválido o campos obligatorios ausentes se clasifican como **no reintentables** y se envían de inmediato a `ruc.verification.events.dlt` sin bloquear el resto de la partición (`RN-09`).
   - Reintentos por fallo de persistencia: `DefaultErrorHandler` con `ExponentialBackOffWithMaxRetries(3)` configurado para **1 intento inicial + 3 reintentos (4 intentos totales)** y esperas `1s`, `2s`, `4s` (`DEC-P07`) + `DeadLetterPublishingRecoverer` hacia `.dlt` con cabecera `motivoError`.
   - Confirmación de offsets solo tras persistir, detectar duplicado (`eventId`) o publicar en `.dlt`. Si PostgreSQL confirma el insert y después falla el commit del offset, Kafka reentrega el mensaje y la PK `event_id` con `ON CONFLICT DO NOTHING` evita duplicados (`RN-08`).

**Identidad del evento:** los reintentos del productor, las reentregas de Kafka y los reintentos de persistencia de CU-05 conservan el mismo `eventId` (`RN-07`, `RN-08`). Una petición HTTP nueva que prepara otra verificación aceptada para respuesta genera un `eventId` nuevo (`DEC-P08`).

## Alternativas descartadas

- **Componente Kafka de Apache Camel:** se descarta para mensajería; Spring Kafka es la API única de Kafka y Camel se reserva para SOAP.
- **Outbox transaccional en MVP:** diferido explícitamente en `DEC-P08` para una futura fase de producción.
- **Publicación *fire-and-forget* sin esperar ack del broker:** contradice `DEC-P08` (el gateway no sabría cuándo devolver `503`).
- **ZooKeeper:** legado y consumo innecesario de RAM en la laptop secundaria.

## Consecuencias y riesgos

- **Timeout incierto (`DEC-P08`):** si el envío expira (`TimeoutException`), el broker podría haber recibido el evento; el `503` no prueba ausencia garantizada. En MVP se acepta este límite de laboratorio y **no se añade `Idempotency-Key` HTTP** (`shortcut: sin Outbox ni reconciliación de timeouts inciertos en publicación, escalar antes de producción`). Los timeouts acotan esperas, no garantizan que el broker no haya recibido el evento.
- **RNF-01:** pendiente de medición con JMeter; no se declara cumplimiento del umbral `< 50 ms` hasta disponer de resultados.
- **Reparto con `eventId`:** las 3 particiones permiten paralelismo, pero no orden por RUC ni una distribución uniforme garantizada para una muestra pequeña de eventos.
- **DLT sin consumidor de reproceso en MVP:** los mensajes en `.dlt` quedan aislados e inspeccionables manualmente.

## Aprobación

Las decisiones técnicas fueron confirmadas por Kevin el `2026-12-27`. **ADR aprobado formalmente por Kevin el `2026-12-28`.**

## Enmiendas

- **Enmienda `2026-12-30` · fallo de recuperación en DLT, tombstones, `recibidoEn` y cabeceras (decisiones de Kevin tras el ataque de `C-3`; evidencia en `output/c3-p2/`):**
  1. **Fallo de recuperación en DLT → parar y preservar offset.** Si la recuperación hacia `.dlt` falla después de agotar los reintentos (`DEC-P07`), el recoverer se envuelve en un `ConsumerAwareRecordRecoverer` propio que, ante **cualquier `RuntimeException` del delegado** (fallo de publicación o de construcción de cabeceras), **detiene el container del listener de forma anormal** (`stopAbnormally` asíncrono en otro hilo + espera acotada con `ListenerUtils.stoppableSleep`, la misma secuencia de `CommonContainerStoppingErrorHandler` pero disparada únicamente en fallo de recuperación, nunca durante el backoff normal): el offset queda **sin confirmar**, no hay ciclo infinito de recuperación ni amplificación de carga en PostgreSQL, y el mensaje se reentrega al rearrancar el listener. Los errores que **sí** logran publicarse en el DLT (contrato inválido o persistencia agotada) **no** detienen el container. **En el MVP el rearranque es controlado por operación; no hay auto-rearranque, Actuator ni health check.**
  2. **Tombstone (valor `null`):** se clasifica como error de contrato **no reintentable** (`EventoAuditoriaInvalidoException`) y va directo a `.dlt` en el intento 1, sin consumir la ventana de 4 intentos.
  3. **`recibidoEn` es el instante de entrada al DLT**, sellado en el `DeadLetterPublishingRecoverer` con `ClockPort.now()`; **no** es la primera recepción del listener (puede diferir en hasta la ventana de reintentos `1s`/`2s`/`4s`).
  4. **Cabeceras del DLT:** se excluyen las cabeceras estándar de excepción de Spring Kafka (`kafka_dlt-exception-message`, `kafka_dlt-exception-stacktrace`, `kafka_dlt-exception-fqcn` y su causa), que pueden contener SQL y datos de conexión (`P-03`); se conservan los metadatos originales de Kafka y las cabeceras propias `motivoError` y `recibidoEn`. `motivoError` lleva **mensaje propio solo para `EventoAuditoriaInvalidoException`**; en cualquier otro caso —incluidos JSON inválidos de Jackson y fallos técnicos— lleva el `simpleName` de la causa. **Límite declarado:** las trazas técnicas siguen registrándose en el **log local del gateway** (comportamiento estándar del container y del recoverer); sanitizar los logs queda como issue pendiente y no se reimplementa el recoverer en el MVP.
  5. **`mensajeOriginal` viaja una sola vez (decisión de Kevin de `2026-12-30` tras el hallazgo MEDIA de poison pill por tamaño):** el payload original se conserva en el **`value` del registro DLT** y **no se duplica en una cabecera**. Así un mensaje que cabe solo en Kafka no deja de caber por duplicarlo en `value` + cabecera; los límites físicos del broker no cambian. `motivoError` y `recibidoEn` permanecen como cabeceras propias (`ENT-007`). **Techo operativo:** el productor DLT conserva `max.request.size` por defecto (~1 MB); por encima, la recuperación falla, el container se detiene y el offset se preserva, sin pérdida ni corrupción, hasta intervención manual. **Ruta latente:** si el deserializador del valor lanzara `DeserializationException`, el DLT podría llevar `value=null` y los bytes en `springDeserializerExceptionValue`; hoy es inalcanzable con `ByteArrayDeserializer` y los tombstones se rechazan antes en el listener, pero queda registrado como issue.
