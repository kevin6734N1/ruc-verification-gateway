# ADR-004 · Mensajería asíncrona, idempotencia y DLT con Kafka

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-28` |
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
   - DLT: `ruc.verification.events.dlt` (`KAFKA_TOPIC_DLT`), que conserva `mensajeOriginal`, `motivoError` y `recibidoEn` (`ENT-007`).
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
