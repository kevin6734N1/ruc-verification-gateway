# ruc-verification-gateway

Base documental para definir un **Gateway de Verificación de Terceros por RUC** en Perú. El proyecto pretende centralizar la consulta a un padrón SOAP/XML, reutilizar respuestas temporales y conservar trazabilidad de las verificaciones mediante eventos y auditoría asíncrona.

> **Estado actual:** constitución, fuente `F-001`, decisiones `DEC-P01`–`DEC-P07`, requerimientos y modelo de dominio **aprobados por Kevin (2026-12-20)**. Existe la [spec 001](docs/04-spec/001-verificacion-terceros/spec.md) en **borrador, pendiente de aprobación de Kevin**. Este repositorio contiene documentación y validación documental; **no contiene todavía la implementación del gateway, OpenAPI, ADR ni frontend**. Los ADR quedan a cargo de Kevin.

## Qué es y para qué

El gateway buscará evitar que cada sistema interno consulte directamente el padrón heredado. La documentación delimita cómo se validará un RUC de 11 dígitos, consultar al padrón, usar caché temporal, publicar eventos y mantener un historial idempotente e inmutable.

La fuente de contexto es `F-001`, compuesta por el PDF de la raíz y su transcripción de trabajo en `docs/01-requerimientos/fuentes/contexto-mvp-corte-a.md`. Las futuras specs deben contrastarse con esa fuente y citar sus IDs; no podrán introducir reglas nuevas solo por escribirlas en este repositorio.

## Qué contiene esta versión

- Constitución, propiedad documental y orden obligatorio de trabajo.
- Fuente `F-001`, decisiones `DEC-*` y preguntas `DEC-P01`–`DEC-P07` ya resueltas.
- Reglas de negocio (`RN`), requisitos funcionales y no funcionales (`RF`/`RNF`), casos de uso (`CU`) y actores (`ACT`).
- Entidades (`ENT`), estados lógicos (`EST`) y matrices de trazabilidad.
- Diagramas `D-001`–`D-007` en Mermaid dentro de sus documentos dueños.
- Spec 001 del MVP en borrador, pendiente de aprobación.
- Un validador local para referencias, enlaces, matrices, simetría RF↔CU y comprobación estática básica de Mermaid.

## Cómo usarlo

### 1. Revisar las fuentes aprobadas

Empieza por el [índice de documentación](docs/README.md) y por la [constitución](docs/00-constitucion.md), especialmente su sección 4. Después revisa los requisitos, el dominio y las [decisiones](docs/01-requerimientos/decisiones.md).

El orden restante es: revisar y aprobar la spec 001 → definir arquitectura/ADR y plan → descomponer tareas → implementar. La numeración de carpetas no permite saltarse esas aprobaciones.

### 2. Ejecutar la validación documental

Requisito: Node.js; el script se probó con Node.js 26.12.1 y usa solo módulos nativos. Desde la raíz del repositorio:

```powershell
node scripts/validate-docs.cjs
```

El resultado se escribe en `output/validacion-documentacion-mermaid.json`. `output/` es local e ignorado por Git. El validador comprueba integridad referencial, enlaces, trazabilidad RN↔RF/CU en ambos sentidos, simetría RF↔CU y delimitadores Mermaid; **no renderiza Mermaid ni sustituye la revisión semántica contra `F-001`**. La aprobación se registra en cada documento.

Para ver los diagramas, abre los Markdown con un visor compatible con Mermaid. HTML queda reservado para futuros diagramas de carriles de implementación en `docs/03-arquitectura/`.

## Estructura principal

| Ruta | Contenido |
| :--- | :--- |
| `docs/00-constitucion.md` | Principios, fuentes únicas y orden de aprobación |
| `docs/README.md` | Índice general de la documentación |
| `docs/01-requerimientos/` | Fuente, decisiones, actores, RN/RF/RNF, casos de uso y matrices |
| `docs/02-dominio/` | Entidades, estados y sus diagramas |
| `docs/03-arquitectura/` | Arquitectura futura y ADR; actualmente sin ADR aprobados |
| `docs/04-spec/` | Spec 001 en borrador; pendiente de aprobación de Kevin |
| `scripts/validate-docs.cjs` | Validador reproducible de la documentación |

## Siguiente paso

`DEC-P01`–`DEC-P07`, la constitución y los documentos base quedaron aprobados el `2026-12-20`. El siguiente paso es que Kevin revise y apruebe la [spec 001](docs/04-spec/001-verificacion-terceros/spec.md); después se definirán los ADR en `docs/03-arquitectura/` y el plan (Keycloak queda diferido a una fase posterior, previsto junto con la infraestructura en una segunda máquina con Linux Mint y Docker Engine).
