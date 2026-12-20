# ruc-verification-gateway

Base documental para definir un **Gateway de Verificación de Terceros por RUC** en Perú. El proyecto pretende centralizar la consulta a un padrón SOAP/XML, reutilizar respuestas temporales y conservar trazabilidad de las verificaciones mediante eventos y auditoría asíncrona.

> **Estado actual:** propuesta en revisión. La constitución, los requisitos y las decisiones de negocio todavía no están aprobados. Este repositorio contiene documentación y validación documental; **no contiene todavía la implementación del gateway, una spec aprobada, OpenAPI, ADR ni frontend**.

## Qué es y para qué

El gateway propuesto buscará evitar que cada sistema interno consulte directamente el padrón heredado. La documentación delimita cómo se propondrá validar un RUC de 11 dígitos, consultar al padrón, usar caché temporal, publicar eventos y mantener un historial idempotente e inmutable.

La fuente de contexto es `F-001`, compuesta por el PDF de la raíz y su transcripción de trabajo en `docs/01-requerimientos/fuentes/contexto-mvp-corte-a.md`. Las propuestas deben contrastarse con esa fuente; no deben tomarse como reglas aprobadas solo por estar escritas en este repositorio.

## Qué contiene esta versión

- Constitución, propiedad documental y orden obligatorio de trabajo.
- Fuente `F-001`, decisiones `DEC-*` y preguntas pendientes `DEC-P01`–`DEC-P07`.
- Reglas de negocio (`RN`), requisitos funcionales y no funcionales (`RF`/`RNF`), casos de uso (`CU`) y actores (`ACT`).
- Entidades (`ENT`), estados lógicos (`EST`) y matrices de trazabilidad.
- Diagramas `D-001`–`D-007` en Mermaid dentro de sus documentos dueños.
- Un validador local para referencias, enlaces, matrices, simetría RF↔CU y comprobación estática básica de Mermaid.

## Cómo usarlo

### 1. Revisar la propuesta

Empieza por el [índice de documentación](docs/README.md) y por la [constitución](docs/00-constitucion.md), especialmente su sección 4. Después revisa los requisitos, el dominio y las [decisiones pendientes](docs/01-requerimientos/decisiones.md).

El orden previsto es: aprobar constitución y fuentes → redactar spec → definir arquitectura/ADR y plan → descomponer tareas → implementar. La numeración de carpetas no permite saltarse esas aprobaciones.

### 2. Ejecutar la validación documental

Requisito: Node.js; el script se probó con Node.js 26.12.1 y usa solo módulos nativos. Desde la raíz del repositorio:

```powershell
node scripts/validate-docs.cjs
```

El resultado se escribe en `output/validacion-documentacion-mermaid.json`. `output/` es local e ignorado por Git. El validador comprueba integridad referencial, enlaces, trazabilidad RN↔RF/CU en ambos sentidos, simetría RF↔CU y delimitadores Mermaid; **no renderiza Mermaid ni demuestra que la semántica de negocio esté aprobada**.

Para ver los diagramas, abre los Markdown con un visor compatible con Mermaid. HTML queda reservado para futuros diagramas de carriles de implementación en `docs/03-arquitectura/`.

## Estructura principal

| Ruta | Contenido |
| :--- | :--- |
| `docs/00-constitucion.md` | Principios, fuentes únicas y orden de aprobación |
| `docs/README.md` | Índice general de la documentación |
| `docs/01-requerimientos/` | Fuente, decisiones, actores, RN/RF/RNF, casos de uso y matrices |
| `docs/02-dominio/` | Entidades, estados y sus diagramas |
| `docs/03-arquitectura/` | Arquitectura futura y ADR; actualmente sin ADR aprobados |
| `docs/04-spec/` | Spec futura; actualmente bloqueada hasta aprobar las fuentes |
| `scripts/validate-docs.cjs` | Validador reproducible de la documentación |

## Pendientes antes de implementar

Las preguntas `DEC-P01`–`DEC-P07` cubren, entre otros, los campos del contribuyente y el ejemplo XML/JSON del padrón, roles y permisos, casos inexistentes, métricas y valores MVP, paginación, estados/códigos de la API y el fallo de persistencia de auditoría. Deben resolverse o aceptarse explícitamente su impacto antes de redactar la spec.

Ahora la prioridad es revisar las propuestas completas, no darlas por aprobadas ni empezar implementación por inercia.
