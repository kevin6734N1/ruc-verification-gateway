# Stubs WireMock del padrón SOAP `getDatosPrincipales` (ADR-002)

Simulan al padrón externo (`ACT-03`) para laboratorio. Namespace:
`http://service.consultaruc.registro.servicio2.sunat.gob.pe`.

## Convención RUC → escenario

Cada stub se dispara por el **RUC presente en el cuerpo del request SOAP** (el gateway
envía `getDatosPrincipales` con el RUC como parámetro). Todos los RUC de prueba tienen
11 dígitos (formato válido según `R-01`) para que superen la validación y lleguen al padrón.

| RUC de prueba | Escenario | Respuesta | Clasificación esperada (DEC-P06) |
| :--- | :--- | :--- | :--- |
| `20000000001` | Normal (1) | `200` + retardo `1200 ms` + XML con los 7 campos `DEC-P01` (+ `ddp_*` extra a ignorar) | `OK` (cacheable, `FETCHED_SOAP`) |
| `20000000007` | Normal (2) | `200` + retardo `1200 ms` + XML con los 7 campos `DEC-P01` (+ `ddp_*` extra a ignorar) | `OK` (cacheable, `FETCHED_SOAP`) |
| `20000000008` | Normal (3) | `200` + retardo `1200 ms` + XML con los 7 campos `DEC-P01` (+ `ddp_*` extra a ignorar) | `OK` (cacheable, `FETCHED_SOAP`) |
| `20000000002` | Inexistente | `200` + XML con resultado vacío (sin `ddp_*`) | `NOT_FOUND` (no cacheable) |
| `20000000003` | Lento | `200` + retardo `5000 ms` (> presupuesto `SOAP_TIMEOUT_MS=3000`) | `TIMEOUT` (no cacheable) |
| `20000000004` | Error del proveedor | `500` + SOAP Fault | `ERROR_PROVEEDOR` (no cacheable) |
| `20000000005` | XML roto | `200` + XML mal formado (sin cerrar) | `ERROR_PROVEEDOR` (no cacheable) |
| `20000000006` | Campo obligatorio ausente | `200` + XML válido pero sin `ddp_ubigeo` | `ERROR_PROVEEDOR` (no cacheable) |

## Estructura

- `mappings/*.json` — un mapping por escenario; matchea `POST` cuyo cuerpo contiene
  `getDatosPrincipales` y el RUC del escenario.
- `__files/*.xml` — cuerpo de respuesta SOAP de cada escenario (incluido el XML roto a
  propósito en `xml-roto-response.xml`).

## Uso

Levantados por `infra/compose.yaml` (servicio `wiremock`, puerto host `8081`). El gateway
apunta a `SOAP_BASE_URL=http://<ip-mint>:8081`. Estos mismos stubs se reutilizan en los
tests `*IT` del adaptador SOAP (`T-07`).

Ejemplo manual (dispara el escenario normal):

```bash
curl -s -X POST "http://<ip-mint>:8081/" \
  -H "Content-Type: text/xml" \
  -d '<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:serv="http://service.consultaruc.registro.servicio2.sunat.gob.pe"><soapenv:Body><serv:getDatosPrincipales><serv:ddp_numruc>20000000001</serv:ddp_numruc></serv:getDatosPrincipales></soapenv:Body></soapenv:Envelope>'
```
