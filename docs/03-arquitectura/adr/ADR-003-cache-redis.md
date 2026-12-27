# ADR-003 · Caché temporal con Redis (Cache-Aside)

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · en revisión` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `RF-03`, `RF-05`, `RN-03`, `RN-05`, `RN-06`, `RN-10`, `RNF-01`, `DEC-P03`, `DEC-P05`, `DEC-P08`, `ENT-002`, `EST-01` |

## Contexto

Las consultas recurrentes válidas deben responder con origen `HIT_CACHE` sin invocar al padrón y cumplir `RNF-01` (`< 50 ms` local). Solo se cachean resultados `OK`, con TTL configurable de `60s` (`DEC-P05`). La invalidación manual por RUC debe ser idempotente (`204 No Content`, `DEC-P03`). Si falla la publicación Kafka después de cachear un resultado válido, la entrada se conserva (`DEC-P08`).

## Decisión propuesta

1. **Puerto y adaptador (Clean Architecture, `ADR-001`):** la interfaz `CachePort` vive en **`domain/port/`**. El adaptador `RedisCacheAdapter` (usando `StringRedisTemplate` y JSON plano para evitar acoplamiento a serialización binaria Java) vive en **`infrastructure/cache/`**.
2. **Clave:** `taxpayer:ruc:{ruc}` (11 dígitos previamente validados).
3. **Valor:** snapshot JSON de `Contribuyente` (`ENT-001`), sin metadatos de transporte ni resultados de error.
4. **TTL:** configurable vía `CACHE_TTL_SECONDS=60` (`DEC-P05`).
5. **Política de escritura:** `VerificarContribuyenteService` solo llama `cachePort.put(...)` cuando `estadoOperacion == OK`; nunca en `NOT_FOUND`, `ERROR_PROVEEDOR` ni `TIMEOUT`.
6. **Invalidación (`CU-02`):** `DELETE` exacto sobre `taxpayer:ruc:{ruc}`; tanto `0` como `1` claves borradas producen `204 No Content`.
7. **Timeout de cliente Redis:** timeout corto (p. ej. `<= 250 ms`–`500 ms` en LAN/local) para no ocultar caídas ni bloquear hilos de `CU-01`.

## Alternativas descartadas

- **Caché en memoria local (Caffeine / `ConcurrentHashMap`):** en un único desplegable MVP sería **más simple y más rápida** para `RNF-01` (`< 50 ms`, evitando red externa). Se propone Redis igualmente por objetivos reales del laboratorio: practicar integración real con Redis (TTL nativo, serialización JSON, invalidación externa desde `CU-02`), observar su comportamiento bajo concurrencia con JMeter y preparar el diseño para futuras réplicas (además de ser la tecnología sugerida en `F-001 p.3 §6`, entrada a evaluar y no decisión aprobada).
- **Anotación `@Cacheable` acoplada al servicio de aplicación:** se descarta porque (1) filtra anotaciones de Spring al núcleo (`P-01`), (2) introduce el riesgo clásico de autoinvocación por proxy (`this.metodo()` omite la interceptación de caché), y (3) hace menos explícito el control de `HIT_CACHE` vs `FETCHED_SOAP` y el orden `put` → `publish` → conservar caché ante `503` (`DEC-P08`).

## Consecuencias y riesgos

- Usar `CachePort` explícito mantiene el dominio/aplicación libre de anotaciones Spring (`P-01`) y garantiza trazabilidad exacta de `HIT_CACHE` vs `FETCHED_SOAP`.
- **Riesgo de latencia en red LAN (`ADR-007`):** un round-trip a Redis suma milisegundos al presupuesto de `50 ms` de `RNF-01` frente a una caché local en memoria; probar con cable Ethernet (`ADR-007`) y validar con JMeter.
- **Caso no cubierto en `spec.md`:** si Redis cae, `CU-02` no puede devolver `204` fingiendo éxito; para `CU-01` hay que decidir si degrada a SOAP (*fail-open* sin cachear) o falla con `503`.

## Para aprobar

Confirmar comportamiento ante indisponibilidad de Redis en `CU-01` (*fail-open* hacia SOAP vs fallo `503`) y si se usa `StringRedisTemplate` directo tras `CachePort` en vez de `@Cacheable`.
