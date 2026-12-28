# ADR-006 · Seguridad JWT / OAuth2 y estrategia sin Keycloak

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado · 2026-12-27 · enmendado 2026-12-28` |
| Fecha | `2026-12-27 · enmendado 2026-12-28` |
| Dueño | Kevin |
| Requisitos | `RF-11`, `RN-15`, `RNF-03`, `DEC-001`, `DEC-P02`, `P-01`, `P-03`, `CU-01`–`CU-04`, `ENT-003`, `INV-07` |

## Contexto

Todas las capacidades de la API exigen JWT / OAuth2 (`DEC-001`) con dos roles mínimos (`DEC-P02`):
- `CONSUMER`: `GET /api/v1/taxpayers/{ruc}`
- `ADMIN`: `DELETE /api/v1/taxpayers/{ruc}/cache`, `GET /api/v1/audits`, `GET /api/v1/stats`

En `CU-02`, la autenticación y autorización deben ejecutarse **antes** de validar el formato del RUC. Además, `ADR-005` define `consultado_por VARCHAR(128) NOT NULL` en `registro_auditoria`, alimentado desde el claim `sub` del JWT (`ENT-003`). **Keycloak queda diferido** para una fase posterior sobre la laptop secundaria (`DEC-001`).

## Decisión

1. **Mecanismo y sesión:** Spring Security configurado como **OAuth2 Resource Server** sin sesión (`STATELESS`), con **CSRF deshabilitado** (autenticación exclusivamente mediante `Authorization: Bearer`) e `ISSUER_URI` configurable por variable de entorno.
2. **Autorización en el filtro HTTP (`SecurityFilterChain`) con matchers exactos:**
   - `GET /api/v1/taxpayers/{ruc}` → `hasRole("CONSUMER")`.
   - `DELETE /api/v1/taxpayers/{ruc}/cache` → `hasRole("ADMIN")`.
   - `GET /api/v1/audits` y `GET /api/v1/stats` → `hasRole("ADMIN")`.
   - **Sin jerarquía de roles:** `ADMIN` no hereda `CONSUMER` salvo que el token porte ambos roles.
   - Resto de rutas → `anyRequest().denyAll()`. Toda ruta no declarada queda denegada *fail-closed*: responde **`403`** (no `404`) ante peticiones autenticadas y `401` ante peticiones sin autenticación válida.
3. **Excepciones públicas (sin Actuator en el MVP):**
   - Solo `/v3/api-docs/**`, `/swagger-ui/**` y `/swagger-ui.html` quedan permitidos en perfil `local`; fuera de `local` caen en `anyRequest().denyAll()`.
   - **Sin Actuator en el MVP:** `ADR-001` no incluye `spring-boot-starter-actuator` y `ADR-007` no define healthchecks. La contingencia local en Windows de `ADR-007` mantiene el gateway en JVM sin `Dockerfile` ni servicio `gateway` en Compose, por lo que tampoco requiere Actuator; solo se añadirá si en una fase futura se contenedoriza el gateway.
4. **Evaluación previa al controlador y `ProblemDetail` (`401`/`403`):**
   - Al vivir en `SecurityFilterChain`, `401` y `403` se emiten antes de entrar al controlador o validar el RUC (garantiza `CU-02`, `DEC-P04`, `INV-01` e `INV-07`).
   - Las respuestas `401` y `403` se formatean con `ProblemDetail` mediante `AuthenticationEntryPoint` y `AccessDeniedHandler` propios en `infrastructure/rest/` (`ADR-001`), **no** mediante `@RestControllerAdvice`, porque los errores del `SecurityFilterChain` ocurren antes del `DispatcherServlet`. Sin exponer el token ni detalles internos (`P-03`).
5. **Mapeo de roles:**
   - Claim por defecto `roles`, usando el converter nativo `JwtGrantedAuthoritiesConverter` configurado con `authoritiesClaimName=roles` y prefijo `ROLE_`, con `JWT_ROLES_CLAIM` como variable de entorno de *override*.
6. **Validación de `sub` (`ADR-005`):**
   - `OAuth2TokenValidator<Jwt>` (no en el converter de roles) que exige `sub` no vacío y de máximo `128` caracteres; si falla, responde `401 ProblemDetail` antes del controlador. Motivo: `ADR-005` define `consultado_por VARCHAR(128) NOT NULL` y `plan.md` lo alimenta desde el claim `sub`.
7. **Frontera `P-01` (Clean Architecture):**
   - El controlador REST en `infrastructure/rest/` extrae `sub` del `Jwt` y pasa un `String consultadoPor` al puerto de entrada en `application/port/in/`; `domain` y `application` no importan Spring Security.
8. **Estrategia de pruebas y ejecución sin Keycloak (MVP):**
   - **Tests automatizados:** `mockJwt()` de Spring Security Test para verificar la matriz `401`/`403` por endpoint y rol.
   - **Pruebas manuales y locales (Swagger, curl, JMeter):** perfil `local` con `NimbusJwtDecoder` simétrico `HS256` alimentado por `JWT_LOCAL_SECRET` (mínimo `32` bytes, sin valor por defecto en `application*.yml`, fallo rápido al arrancar si falta o es más corta) más un script externo que firme tokens con `exp`, `sub` (`<= 128` caracteres) y el claim `roles`. El gateway **no emite, no firma y no loguea tokens**.
   - Se conserva el atajo documentado: `shortcut: sin Keycloak ni rotación de claves en laboratorio, activar ISSUER_URI real al desplegar Keycloak (DEC-001)`.
9. **Higiene (`P-03`):** prohibido loguear el header `Authorization` o el token JWT; solo extraer el `sub` para `consultadoPor` (`ENT-003`). `JWT_LOCAL_SECRET` nunca se versiona.

## Alternativas descartadas

- **Desplegar Keycloak desde el día 1:** contradice `DEC-001` y consume tiempo y RAM antes de probar la lógica principal del gateway.
- **Validar roles dentro de cada método de controlador con `if`:** riesgo de olvidar un endpoint o de validar el RUC antes de autorizar en `CU-02`.
- **Usar `realm_access.roles` como default con parser anidado:** exige código de seguridad propio y obliga a mantener dos formatos de token.
- **Par RSA efímero generado al arranque:** no permite firmar tokens desde un script externo y rompe los tokens emitidos entre reinicios del gateway.
- **Mantener `/actuator/health` abierto:** `ADR-001` no incluye `spring-boot-starter-actuator` y `ADR-007` no define healthchecks en el MVP.

## Consecuencias y riesgos

- **Requisito para la fase Keycloak (`ADR-007`):** el *realm* de Keycloak deberá incluir un *Protocol Mapper* que emita `roles` planos; al activarlo solo cambia `ISSUER_URI` (sin tocar `domain` ni `application`).
- **Aislamiento del perfil `local`:** el perfil `local` con `HS256` no debe convivir con un `ISSUER_URI` real de Keycloak; debe desactivarse al pasar a la fase Keycloak.
- **Protección contra DLT por `sub` inválido:** un `sub` ausente, vacío o mayor a `128` caracteres produce `401 ProblemDetail` antes del controlador, evitando que un evento muera en DLT al fallar `VARCHAR(128) NOT NULL` en PostgreSQL (`ADR-005`).
- **Cierre *fail-closed*:** las rutas no declaradas responden `403` (no `404`) ante peticiones autenticadas gracias a `anyRequest().denyAll()`.
- No se versionan tokens ni secretos/claves reales en el repositorio (`P-03`).

## Aprobación y enmiendas

- **Aprobación inicial:** aprobado formalmente por Kevin el `2026-12-27`.
- **Enmienda `2026-12-28` (aprobada por Kevin junto con `ADR-007`):** §3 actualizado para reflejar que la contingencia de `ADR-007` corre en Windows sin `Dockerfile` ni servicio `gateway` en Compose, manteniendo la exclusión de Actuator en el MVP.
