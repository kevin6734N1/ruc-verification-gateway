# ADR-002 · Adaptación SOAP/XML (`getDatosPrincipales`)

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-27 · enmendado 2026-12-29` |
| Fecha | `2026-12-27` |
| Dueño | Kevin |
| Requisitos | `RF-04`, `RF-12`, `RN-04`, `RN-05`, `RN-06`, `RN-16`, `RNF-02`, `RNF-05`, `DEC-P01`, `DEC-P03`, `DEC-P05`, `DEC-P06`, `P-01` |

## Contexto

`ACT-03` expone un padrón externo SOAP/XML (`getDatosPrincipales`, namespace `http://service.consultaruc.registro.servicio2.sunat.gob.pe`). El gateway debe invocarlo solo cuando no exista caché vigente, respetar timeout de `3s` (`DEC-P05`), normalizar al contrato `DEC-P01` y aislar todo detalle SOAP/XML fuera del dominio (`P-01`, `RNF-05`).

## Opciones evaluadas

| Opción | Ventajas | Desventajas |
| :--- | :--- | :--- |
| **A · Apache Camel (`camel-spring-boot-starter`) — seleccionada** | Alineado con el objetivo principal de aprendizaje del laboratorio (patrones EIP y rutas `direct:consultarPadron`) y con `F-001 p.3 §6` | Mayor peso de dependencias; las versiones se fijan en `ADR-001` |
| **B · `RestClient` (Spring) + parser XML seguro (DOM/StAX/JAXB)** | Menor superficie de dependencias y más simple si solo se busca un cliente SOAP básico | No cumple el objetivo de integrar y practicar Apache Camel (queda solo como respaldo) |

## Decisión

**Opción A seleccionada por Kevin:** integrar **Apache Camel** para encapsular el protocolo SOAP/XML, la ruta de transformación (`direct:consultarPadron`), el envelope SOAP, el mapeo de `DEC-P01` y la clasificación `OK` / `NOT_FOUND` / `ERROR_PROVEEDOR` / `TIMEOUT` (`DEC-P06`).

- **Stack y ubicación según `ADR-001`:** las versiones de Java, Spring Boot y Camel, y la ubicación de `PadronPort` y demás puertos, se rigen por `ADR-001`; el adaptador y las rutas Camel viven en `infrastructure/soap/`.
- **Timeout total:** la invocación completa, incluida conexión y lectura, tiene un presupuesto máximo de `<= 3s`, configurable vía `SOAP_TIMEOUT_MS=3000`; ninguna invocación puede quedar pendiente más allá de ese límite (`RNF-02`, `DEC-P05`).
- **Reintentos SOAP/Camel:** ninguno en el MVP; una sola tentativa, sin `redelivery` ni reintentos automáticos. Los reintentos de persistencia de `DEC-P07` son independientes. Cualquier cambio futuro exige revisar este ADR y el presupuesto total de `3s` (`RNF-02`, `DEC-P05`).
- Deshabilitar DTDs y entidades externas en el parser XML (`disallow-doctype-decl`) para prevenir XXE.
- Ignorar campos `ddp_*` no listados en `DEC-P01`.
- **Campos obligatorios para `OK`:** los siete campos normalizados de `DEC-P01`: `ruc`, `razonSocial`, `estadoContribuyente`, `condicionDomicilio`, `tipoContribuyente`, `ubigeo` y `direccionFiscal`. Cualquier ausencia se clasifica como `ERROR_PROVEEDOR` (`502`, `DEC-P06`) y **no se almacena en caché** (`RN-05`, `RN-06`).

## Consecuencias y riesgos

- El dominio y los casos de uso no conocen Camel, SOAP, HTTP ni XML (`P-01`).
- En pruebas de laboratorio, el padrón real se reemplaza por un mock WireMock (ver `ADR-007`) con escenarios normal (`~1.2s`), inexistente (`NOT_FOUND`), lento (`> 3s`), error HTTP 5xx/SOAP Fault, XML inválido y campo obligatorio ausente (que debe producir `ERROR_PROVEEDOR` sin caché).
- **Riesgo de compatibilidad:** las versiones se rigen por `ADR-001`; cualquier cambio debe revalidar la compatibilidad allí antes de pasar a Opción B.

## Enmiendas

- **Enmienda `2026-12-29` (aprobada por Kevin):** el escenario normal (`~1.2s`) de WireMock define 3 RUCs válidos (`20000000001`, `20000000007`, `20000000008`) para ejercitar caché múltiple, invalidación selectiva y tráfico paralelo en laboratorio.
