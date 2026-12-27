# ADR-004 · Mensajería asíncrona, idempotencia y DLT con Kafka

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · pendiente de aprobación` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `RF-06`, `RF-07`, `RF-08`, `RN-07`, `RN-08`, `RN-09`, `RNF-01`, `RNF-04`, `DEC-P04`, `DEC-P06`, `DEC-P07`, `DEC-P08`, `ENT-004`, `ENT-007`, `EST-02` |

## Contexto

Cada verificación aceptada para respuesta debe publicar un evento con `eventId` único y `latenciaMs` antes de devolver la respuesta HTTP (`DEC-P04`, `DEC-P08`). Si el gateway confirma el fallo de publicación, responde `503 ProblemDetail` sin crear histórico ni `estadoOperacion`, conservando la caché válida existente. La persistencia histórica debe ser asíncrona (`RNF-04`), idempotente por `eventId` (`RN-08`), aislar mensajes corruptos/ilegibles (`RN-09`) y reintentar fallos de persistencia 3 veces (`1s`, `2s`, `4s`) antes de desviar a DLT (`DEC-P07`).

## Decisión propuesta

1. **Broker:** Apache Kafka en modo **KRaft** (sin ZooKeeper), una sola instancia para laboratorio (`ADR-007`).
2. **Tópicos:**
   - Principal: `ruc.verification.events` (clave de mensaje: `ruc` para orden por contribuyente; alternativa `eventId` si se prioriza reparto uniforme).
   - DLT: `ruc.verification.events.dlt` (conserva `mensajeOriginal`, `motivoError` y `recibidoEn`, `ENT-007`).
3. **Productor (`CU-01`):**
   - `acks=all`, `enable.idempotence=true`, `linger.ms=0` (reduce latencia en el camino caliente de `RNF-01`).
   - Timeout acotado de publicación (p. ej. `KAFKA_SEND_TIMEOUT_MS=2000`, `max.block.ms` y `delivery.timeout.ms` alineados).
   - Espera explícitamente el `CompletableFuture` del broker antes de retornar al controlador; **no** espera al consumidor ni a PostgreSQL (`RNF-04`).
4. **Consumidor (`CU-05`):**
   - Deserialización defensiva: leer como `String`/bytes (o `ErrorHandlingDeserializer`) para que JSON inválido o campos obligatorios ausentes se envíen de inmediato a `ruc.verification.events.dlt` sin bloquear el resto de la partición (`RN-09`).
   - Reintentos por fallo de persistencia: `DefaultErrorHandler` con `ExponentialBackOffWithMaxRetries(3)` y esperas `1s`, `2s`, `4s` (`DEC-P07`) + `DeadLetterPublishingRecoverer` hacia `.dlt` con cabecera `motivoError`.
   - Confirmación de offsets solo tras persistir, detectar duplicado (`eventId`) o publicar en `.dlt`.

## Alternativas descartadas

- **Outbox transaccional en MVP:** diferido explícitamente en `DEC-P08` para una futura fase de producción.
- **Publicación *fire-and-forget* sin esperar ack del broker:** contradice `DEC-P08` (el gateway no sabría cuándo devolver `503`).
- **ZooKeeper:** legado y consumo innecesario de RAM en la laptop secundaria.

## Consecuencias y riesgos

- **Timeout incierto (`DEC-P08`):** si el envío expira (`TimeoutException`), el broker podría haber recibido el evento; el `503` no prueba ausencia garantizada. En MVP se acepta este límite de laboratorio (`shortcut: sin Outbox ni reconciliación de timeouts inciertos en publicación, escalar antes de producción`).
- **Impacto en `RNF-01` (`< 50 ms`):** esperar `acks=all` síncrono sobre LAN/Wi-Fi puede exceder `50 ms` si hay jitter de red o el productor no está precalentado. Se medirá dinámicamente en pruebas reales.
- **DLT sin consumidor de reproceso en MVP:** los mensajes en `.dlt` quedan aislados e inspeccionables manualmente.

## Para aprobar

Confirmar: (1) clave de partición (`ruc` vs `eventId`), (2) valores de timeout del productor, y (3) si el MVP acepta documentar el timeout incierto o exige además `Idempotency-Key` en la petición HTTP.
