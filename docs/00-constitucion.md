# 00 — Constitución del proyecto

| Campo | Valor |
| :--- | :--- |
| Estado | `aprobado` |
| Aprobación | Kevin · 2026-12-20 |
| Dueño | Kevin |
| Versión / fecha | `v5 · 2026-12-29` |
| Ámbito | Principios técnicos, documentación y trazabilidad de `ruc-verification-gateway` |

## 1. Propiedad y precedencia

Este documento es la **única fuente de la constitución técnica y documental**. `AGENTS.md` regula únicamente la operación de agentes, Git, seguridad operativa y comunicación; no reproduce estos principios.

- En principios técnicos y propiedad documental manda este archivo.
- En operación de agentes, Git y comunicación manda `AGENTS.md`.
- Si una guía, índice o diagrama discrepa con la fuente que le corresponde, manda la fuente.

## 2. Principios verificables

| ID | Principio | Cómo se verifica |
| :--- | :--- | :--- |
| `P-01` | Las reglas de negocio no dependen de frameworks, transporte, persistencia ni mensajería. | Prueba de arquitectura que rechace imports de Spring, Camel, Kafka, Redis, JDBC/JPA y clientes HTTP desde el módulo de dominio. |
| `P-02` | Todo cambio de comportamiento entra acompañado de las pruebas que lo demuestran. | Revisión del cambio: cada requisito modificado cita su prueba; la prueba debe fallar cuando se revierte el cambio. |
| `P-03` | Las credenciales, claves privadas, secretos, IPs reales de red local, rutas/usuarios personales y borradores de posibles issues no se versionan ni se registran en logs; todo dato local sensible y la lista de posibles issues se documentan únicamente en `output/` (carpeta no versionada). | Escaneo de secretos y datos locales sobre el diff, revisión de configuraciones (solo ejemplos sin valores reales) y validación de que `output/` permanece en `.gitignore`. |
| `P-04` | Los contratos públicos y su documentación se actualizan en el mismo cambio. | Revisión del cambio: toda modificación de API, eventos o persistencia cita la actualización correspondiente de spec, plan y contrato aplicable. |
| `P-05` | Todo requisito, caso de uso y entidad tiene un origen citable y IDs estables. | La matriz de `docs/01-requerimientos/matrices.md` no debe tener IDs huérfanos ni vínculos que contradigan los declarados en RF/CU; `scripts/validate-docs.cjs` comprueba RN↔RF/CU en ambas direcciones y la simetría RF↔CU. Cada elemento cita `F-001` con página/sección o una `DEC-*` aprobada. Los IDs retirados se marcan `obsoleto`, no se reutilizan. |
| `P-06` | La spec cita las fuentes; no crea requisitos espontáneos. Los diagramas UML son vistas Mermaid embebidas en el `.md` dueño; HTML se reserva para carriles de implementación. | Revisión de la spec: cada historia y requisito enlaza `RN-*`, `RF-*`, `RNF-*`, `CU-*`, `ACT-*`, `ENT-*` o `EST-*`. Revisión de cada `D-*`: cita los IDs que representa, usa el formato permitido y no introduce reglas ausentes en sus documentos dueños. |

## 3. Mapa de propiedad documental

| Dato | Fuente única | Prohibido |
| :--- | :--- | :--- |
| Operación de agentes, Git y comunicación | `AGENTS.md` | Duplicar estas reglas en la constitución técnica |
| Constitución técnica y documental | `docs/00-constitucion.md` | Repetirla en README, specs o skills |
| Índice general de documentación | `docs/README.md` | Duplicar su tabla de navegación en los README de carpeta |
| Fuente de contexto `F-001` | `Contexto MVP Gateway de Verificación de Terceros (Corte A).pdf` en la raíz · vista de trabajo en `docs/01-requerimientos/fuentes/contexto-mvp-corte-a.md` | Presentar la transcripción como si fuera el original |
| Decisiones de Kevin | `docs/01-requerimientos/decisiones.md` | Tratar una conversación no registrada como decisión aprobada |
| Reglas de negocio (`RN-*`) | `docs/01-requerimientos/rn.md` | Redefinirlas en la spec o en diagramas |
| Requisitos funcionales (`RF-*`) | `docs/01-requerimientos/rf.md` | Crear funciones nuevas solo en la spec |
| Requisitos no funcionales (`RNF-*`) | `docs/01-requerimientos/rnf.md` | Inventar umbrales numéricos no aprobados |
| Casos de uso (`CU-*`) | `docs/01-requerimientos/casos-uso.md` | Cambiar flujos sin actualizar RN/RF de origen |
| Actores (`ACT-*`) | `docs/01-requerimientos/actores.md` | Asignar permisos sin una `DEC-P02` aprobada |
| Matrices de trazabilidad | `docs/01-requerimientos/matrices.md` | Copiar descripciones completas; la matriz solo enlaza IDs |
| Entidades (`ENT-*`) | `docs/02-dominio/entidades.md` | Confundir modelo conceptual con tablas físicas |
| Estados (`EST-*`) | `docs/02-dominio/estados.md` | Inventar transiciones o estados físicos no confirmados |
| Diagramas (`D-*`) | Bloques Mermaid en el `.md` dueño · HTML solo para carriles de implementación en `docs/03-arquitectura/` | Usar HTML para flujos o entidades de negocio, o introducir reglas solo en el diagrama |
| Arquitectura y ADR | `docs/03-arquitectura/` | Presentar stack como decidido sin ADR aprobado |
| Spec de una feature | `docs/04-spec/` | Escribirla antes de aprobar sus fuentes |
| Plan y tareas | `docs/04-spec/<NNN>-<area>/` | Implementar sin plan aprobado |
| Validación documental | `scripts/validate-docs.cjs` · resultados locales en `output/` | Mantener el validador canónico solo en material ignorado |
| Borradores, datos locales y posibles issues | `output/` | Versionar IPs reales, datos locales o listas de posibles issues, o presentar `output/` como historial versionado |

## 4. Orden obligatorio de trabajo

1. Aprobar esta constitución y el mapa de propiedad.
2. Definir y aprobar las fuentes `F-001`/`DEC-*`, RN, RF, RNF, casos de uso, entidades, matrices y diagramas.
3. Redactar la spec en `docs/04-spec/`, citando exclusivamente esas fuentes.
4. Definir arquitectura y ADR aplicables; aprobar el plan.
5. Descomponer tareas verificables y recién entonces implementar.

La numeración de carpetas ordena la lectura; no permite saltarse las aprobaciones.

## 5. Estado actual

- Los borradores previos no aprobados (una constitución anterior y una spec anterior) se preservan solo en local, en `output/`; no se versionan ni son fuentes aprobadas.
- Los HTML anteriores de `D-001`–`D-004` se preservan solo en local, en `output/`; no se versionan. La versión Mermaid con actores y estados quedó `aprobada` (`Kevin · 2026-12-20`), con validación reproducible mediante `scripts/validate-docs.cjs` y resultados locales en `output/`.
- La spec 001 quedó aprobada por Kevin el `2026-12-20` y actualizada a `v1.1` con las decisiones de laboratorio aprobadas el `2026-12-24`; el plan (`PLAN 001`) quedó aprobado el `2026-12-28` y sus tareas (`TASKS 001`) quedaron listas para implementación.
- **Feature 001 implementada y cerrada el `2027-01-01`** (checkpoints `C-1`–`C-6`): los 19 requisitos (`R-01`–`R-19`) están implementados en `backend/` (Java 25 + Spring Boot 4.1.3, Clean Architecture) y demostrados por tests unitarios, de integración (Testcontainers/WireMock) y de carga integral (JMeter: `media 10,4 ms < 50 ms`, `p95=20 ms`, `p99=24 ms`, 352 eventos = 352 filas sin duplicados). La spec quedó en `v1.2` con estado `implementada`. Evidencia local en `output/c2-p1/`–`output/c6-cierre/` (no versionada).
- La constitución, `F-001`, `DEC-P01`–`DEC-P07` y las fuentes de requisitos y dominio quedaron aprobadas el `2026-12-20`; `DEC-P08` y las precisiones de `DEC-P04`/`DEC-P06` quedaron aprobadas el `2026-12-24`. Los ADR-001, ADR-002, ADR-003, ADR-005 y ADR-006 (`docs/03-arquitectura/`) quedaron aprobados el `2026-12-27`; ADR-004, ADR-007 (junto con las enmiendas atómicas a ADR-001 y ADR-006) y `PLAN 001` quedaron aprobados el `2026-12-28`.

## 6. Enmiendas

Los principios se añaden o se marcan `derogado (motivo)`; no se borra el historial.

| Fecha | Principio | Cambio | Motivo | Aprobación |
| :--- | :--- | :--- | :--- | :--- |
| 2026-12-19 | `P-01`–`P-06` | Constitución v2 y mapa `docs/` | Separar operación de agentes, propiedad documental y trazabilidad de origen | Aprobado (Kevin · 2026-12-20) |
| 2026-12-19 | `P-05`, `P-06` | Constitución v3: actores, estados y Mermaid | Incorporar `ACT-*`/`EST-*` y reservar HTML para carriles de implementación según `DEC-007` | Aprobado (Kevin · 2026-12-20) |
| 2026-12-19 | `P-05`, `P-06` | Constitución v4: trazabilidad inversa, índice único y validador canónico | Corregir vínculos RN↔RF/CU, registrar `DEC-P06`/`DEC-P07` y hacer reproducible la validación | Aprobado (Kevin · 2026-12-20) |
| 2026-12-29 | `P-03` | Constitución v5: prohibir versionar IPs reales, datos locales y posibles issues; confinarlos a `output/` | Evitar exposición de datos de red locales y mantener borradores de posibles issues fuera del historial versionado | Aprobado (Kevin · 2026-12-29) |
