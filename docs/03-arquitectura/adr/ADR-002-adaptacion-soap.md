# ADR-002 · Adaptación SOAP/XML (`getDatosPrincipales`)

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · en revisión (Opción A seleccionada por Kevin · 2026-12-26)` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `RF-04`, `RF-12`, `RN-04`, `RN-06`, `RN-16`, `RNF-02`, `RNF-05`, `DEC-P01`, `DEC-P05`, `DEC-P06`, `P-01` |

## Contexto

`ACT-03` expone un padrón externo SOAP/XML (`getDatosPrincipales`, namespace `http://service.consultaruc.registro.servicio2.sunat.gob.pe`). El gateway debe invocarlo solo cuando no exista caché vigente, respetar timeout de `3s` (`DEC-P05`), normalizar al contrato `DEC-P01` y aislar todo detalle SOAP/XML fuera del dominio (`P-01`, `RNF-05`).

## Opciones evaluadas

| Opción | Ventajas | Desventajas |
| :--- | :--- | :--- |
| **A · Apache Camel (`camel-spring-boot-starter`) — seleccionada** | Alineado con el objetivo principal de aprendizaje del laboratorio (patrones EIP y rutas `direct:consultarPadron`) y con `F-001 p.3 §6` | Mayor peso de dependencias; exige confirmar versión compatible con Spring Boot `4.1.2` / `4.2` y Java 25 |
| **B · `RestClient` (Spring) + parser XML seguro (DOM/StAX/JAXB)** | Menor superficie de dependencias y más simple si solo se busca un cliente SOAP básico | No cumple el objetivo de integrar y practicar Apache Camel (queda solo como respaldo) |

## Decisión propuesta

**Opción A seleccionada por Kevin:** integrar **Apache Camel** para encapsular el protocolo SOAP/XML, la ruta de transformación (`direct:consultarPadron`), el envelope SOAP, el mapeo de `DEC-P01` y la clasificación `OK` / `NOT_FOUND` / `ERROR_PROVEEDOR` / `TIMEOUT` (`DEC-P06`).

- **Ubicación según Clean Architecture (`ADR-001`):** la interfaz `PadronPort` vive en **`domain/port/`**; el adaptador y las rutas Camel viven en **`infrastructure/soap/`**.
- Timeout de conexión y lectura acotado (`<= 3s`, configurable vía `SOAP_TIMEOUT_MS=3000`).
- Deshabilitar DTDs y entidades externas en el parser XML (`disallow-doctype-decl`) para prevenir XXE.
- Ignorar campos `ddp_*` no listados en `DEC-P01` y validar campos obligatorios antes de marcar `OK`.

## Consecuencias y riesgos

- El dominio y los casos de uso no conocen Camel, SOAP, HTTP ni XML (`P-01`).
- En pruebas de laboratorio, el padrón real se reemplaza por un mock WireMock (ver `ADR-007`) con escenarios normal (`~1.2s`), inexistente (`NOT_FOUND`), lento (`> 3s`), error HTTP 5xx/SOAP Fault y XML inválido.
- **Riesgo de compatibilidad:** si la versión elegida de Spring Boot (`4.1.2` vs `4.2`) aún no tiene `camel-spring-boot-starter` estable compatible, evaluar bajar a Java 21 LTS o ajustar la versión de Spring Boot antes de pasar a Opción B.

## Para aprobar

Confirmar la versión exacta de `camel-spring-boot-starter` compatible con la combinación Java / Spring Boot elegida en `ADR-001`.
