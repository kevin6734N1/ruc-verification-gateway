# ruc-verification-gateway

Base documental para definir un **Gateway de Verificación de Terceros por RUC** en Perú. El proyecto pretende centralizar la consulta a un padrón SOAP/XML, reutilizar respuestas temporales y conservar trazabilidad de las verificaciones mediante eventos y auditoría asíncrona.

> **Estado actual:** constitución, fuente `F-001`, decisiones vigentes, requerimientos, modelo de dominio y [spec 001](docs/04-spec/001-verificacion-terceros/spec.md) **aprobados por Kevin (2026-12-20)**, con decisiones de laboratorio y spec `v1.1` actualizadas y aprobadas el **2026-12-24**. Este repositorio contiene documentación y validación documental; **no contiene todavía la implementación del gateway, OpenAPI ni frontend**. **ADR-001–ADR-007 y [plan 001](docs/04-spec/001-verificacion-terceros/plan.md) están aprobados** (`ADR-001`–`ADR-003`, `ADR-005`–`ADR-006` el `2026-12-27`; `ADR-004`, `ADR-007`, enmiendas a `ADR-001`/`ADR-006` y `plan.md` el `2026-12-28`); [tasks.md](docs/04-spec/001-verificacion-terceros/tasks.md) está listo para iniciar la implementación.

## Qué es y para qué

El gateway buscará evitar que cada sistema interno consulte directamente el padrón heredado. La documentación delimita cómo se validará un RUC de 11 dígitos, consultar al padrón, usar caché temporal, publicar eventos y mantener un historial idempotente e inmutable.

La fuente de contexto es `F-001`, compuesta por el PDF de la raíz y su transcripción de trabajo en `docs/01-requerimientos/fuentes/contexto-mvp-corte-a.md`. Las futuras specs deben contrastarse con esa fuente y citar sus IDs; no podrán introducir reglas nuevas solo por escribirlas en este repositorio.

## Qué contiene esta versión

- Constitución, propiedad documental y orden obligatorio de trabajo.
- Fuente `F-001`, decisiones `DEC-*` y preguntas `DEC-P01`–`DEC-P08` ya resueltas.
- Reglas de negocio (`RN`), requisitos funcionales y no funcionales (`RF`/`RNF`), casos de uso (`CU`) y actores (`ACT`).
- Entidades (`ENT`), estados lógicos (`EST`) y matrices de trazabilidad.
- Diagramas `D-001`–`D-008` en Mermaid dentro de sus documentos dueños.
- Spec 001 del MVP en `v1.1`, con la aprobación base de Kevin del 2026-12-20 y actualizaciones aprobadas el 2026-12-24.
- Arquitectura (`ADR-001`–`ADR-007`), `PLAN 001` aprobados (`2026-12-28`) y desglose de tareas `TASKS 001`.
- Un validador local para referencias, enlaces, matrices, simetría RF↔CU y comprobación estática básica de Mermaid.

## Cómo usarlo

### 1. Revisar las fuentes aprobadas

Empieza por el [índice de documentación](docs/README.md) y por la [constitución](docs/00-constitucion.md), especialmente su sección 4. Después revisa los requisitos, el dominio y las [decisiones](docs/01-requerimientos/decisiones.md).

El orden restante es: implementar en el orden de [`tasks.md`](docs/04-spec/001-verificacion-terceros/tasks.md) respetando cada checkpoint. La numeración de carpetas no permite saltarse las aprobaciones previas.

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
| `docs/03-arquitectura/` | Arquitectura y ADR; ADR-001–ADR-007 aprobados |
| `docs/04-spec/` | Spec 001 `v1.1`, Plan 001 aprobado (`2026-12-28`) y Tasks 001 listo para implementación |
| `scripts/validate-docs.cjs` | Validador reproducible de la documentación |

## Siguiente paso

`DEC-P01`–`DEC-P08`, la constitución, los documentos base, **ADR-001–ADR-007**, la [spec 001](docs/04-spec/001-verificacion-terceros/spec.md) (`v1.1`) y el [plan 001](docs/04-spec/001-verificacion-terceros/plan.md) (`2026-12-28`) quedaron aprobados. El siguiente paso es ejecutar [`tasks.md`](docs/04-spec/001-verificacion-terceros/tasks.md) desde `T-01` respetando cada checkpoint (Keycloak y `frontend/` quedan diferidos fuera de este MVP).
