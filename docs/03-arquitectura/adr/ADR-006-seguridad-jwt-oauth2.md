# ADR-006 · Seguridad JWT / OAuth2 y estrategia sin Keycloak

| Campo | Valor |
| :--- | :--- |
| Estado | `borrador · pendiente de aprobación` |
| Fecha | `2026-12-26` |
| Dueño | Kevin |
| Requisitos | `RF-11`, `RN-15`, `RNF-03`, `DEC-001`, `DEC-P02`, `P-03`, `INV-07` |

## Contexto

Todas las capacidades de la API exigen JWT / OAuth2 (`DEC-001`) con dos roles mínimos (`DEC-P02`):
- `CONSUMER`: `GET /api/v1/taxpayers/{ruc}`
- `ADMIN`: `DELETE /api/v1/taxpayers/{ruc}/cache`, `GET /api/v1/audits`, `GET /api/v1/stats`

En `CU-02`, la autenticación y autorización deben ejecutarse **antes** de validar el formato del RUC. **Keycloak queda diferido** para una fase posterior sobre la laptop secundaria (`DEC-001`).

## Decisión propuesta

1. **Mecanismo:** Spring Security configurado como **OAuth2 Resource Server** sin sesión (`STATELESS`) con `ISSUER_URI` configurable por variable de entorno.
2. **Autorización en el filtro HTTP (`SecurityFilterChain`):**
   - `GET /api/v1/taxpayers/**` → `hasRole("CONSUMER")`.
   - `DELETE /api/v1/taxpayers/*/cache` → `hasRole("ADMIN")`.
   - `GET /api/v1/audits` y `GET /api/v1/stats` → `hasRole("ADMIN")`.
   - Resto de rutas de negocio → `denyAll()` / `authenticated()`.
   - Excepciones públicas a confirmar: `/actuator/health` y documentación OpenAPI/Swagger en perfil `local`.
3. **Evaluación previa al controlador:** al vivir en `SecurityFilterChain`, `401` y `403` se emiten antes de entrar al controlador o validar el RUC (garantiza `CU-02` y `INV-01`/`INV-07`). Respuestas `401`/`403` formateadas con `ProblemDetail`.
4. **Mapeo de roles:** `JwtAuthenticationConverter` configurable mediante `JWT_ROLES_CLAIM` (compatible luego con Keycloak, p. ej. `realm_access.roles`, o un claim plano `roles` en pruebas locales).
5. **Estrategia sin Keycloak (MVP):**
   - Tests automatizados: `mockJwt()` de Spring Security Test.
   - Pruebas manuales locales (Swagger/curl): perfil opcional `local` con `JwtDecoder` respaldado por par RSA/clave simétrica efímera generada en arranque (o fuera del repo, nunca versionada) y documentada como `shortcut: sin Keycloak ni rotación de claves en laboratorio, activar ISSUER_URI real al desplegar Keycloak (DEC-001)`.
6. **Higiene (`P-03`):** prohibido loguear el header `Authorization` o el token JWT; solo extraer el `sub` para `consultadoPor` (`ENT-003`).

## Alternativas descartadas

- **Desplegar Keycloak desde el día 1:** contradice `DEC-001` y consume tiempo y RAM antes de probar la lógica principal del gateway.
- **Validar roles dentro de cada método de controlador con `if`:** riesgo de olvidar un endpoint o de validar el RUC antes de autorizar en `CU-02`.

## Consecuencias y riesgos

- Al activar Keycloak en la fase final (`ADR-007`), solo debería cambiar `ISSUER_URI` (y el claim mapeado por `JWT_ROLES_CLAIM`), sin tocar `domain` ni `application`.
- No se versionan tokens ni claves privadas reales en el repositorio (`P-03`).

## Para aprobar

Confirmar: (1) nombre del claim de roles por defecto (`realm_access.roles` vs `roles`), (2) si `/actuator/health` y Swagger UI quedan abiertos en perfil `local`, y (3) si para pruebas manuales antes de Keycloak basta `mockJwt()` en tests o se requiere un emisor de tokens local.
