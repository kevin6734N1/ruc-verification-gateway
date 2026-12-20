# Índice general de documentación

Estado: `propuesto`. Este es el único índice de entrada; los README de carpeta solo orientan a sus fuentes y no repiten esta tabla. `propuesto` no significa aprobado.

| Ruta | Contenido | Estado |
| :--- | :--- | :--- |
| [00-constitucion.md](00-constitucion.md) | Constitución, propiedad documental y orden obligatorio | `borrador` |
| [01-requerimientos/README.md](01-requerimientos/README.md) | Orientación de la carpeta de requerimientos | `propuesto` |
| [Fuente F-001](01-requerimientos/fuentes/contexto-mvp-corte-a.md) | Transcripción contrastada del PDF Corte A | `propuesto` |
| [Decisiones](01-requerimientos/decisiones.md) | `DEC-001`–`DEC-007` y pendientes `DEC-P01`–`DEC-P07` | `borrador` |
| [Actores](01-requerimientos/actores.md) | `ACT-01`–`ACT-04` | `propuesto` |
| [RN](01-requerimientos/rn.md) | Reglas de negocio `RN-01`–`RN-16` | `propuesto` |
| [RF](01-requerimientos/rf.md) | Requisitos funcionales `RF-01`–`RF-12` | `propuesto` |
| [RNF](01-requerimientos/rnf.md) | Requisitos no funcionales `RNF-01`–`RNF-05` | `propuesto` |
| [Casos de uso](01-requerimientos/casos-uso.md) | `CU-01`–`CU-05` y flujos alternos | `propuesto` |
| [Matrices](01-requerimientos/matrices.md) | Trazabilidad por IDs y bloqueos de spec | `propuesto` |
| [02-dominio/README.md](02-dominio/README.md) | Orientación de la carpeta de dominio | `propuesto` |
| [Entidades](02-dominio/entidades.md) | Modelo conceptual `ENT-001`–`ENT-007` | `propuesto` |
| [Estados](02-dominio/estados.md) | Estados lógicos `EST-01`–`EST-02` | `propuesto` |
| [03-arquitectura/README.md](03-arquitectura/README.md) | Arquitectura y ADR; sin ADR aprobados | `borrador` |
| [04-spec/README.md](04-spec/README.md) | Spec bloqueada hasta aprobar sus fuentes | `borrador` |
| [D-001](01-requerimientos/casos-uso.md#d-001) | Flujo de verificación | `propuesto` |
| [D-002](01-requerimientos/casos-uso.md#d-002) | Flujo de invalidación | `propuesto` |
| [D-003](01-requerimientos/casos-uso.md#d-003) | Procesamiento de auditoría | `propuesto` |
| [D-004](02-dominio/entidades.md#d-004) | Modelo de entidades | `propuesto` |
| [D-005](01-requerimientos/actores.md#d-005) | Actores y casos de uso | `propuesto` |
| [D-006](02-dominio/estados.md#d-006) | Estados de caché | `propuesto` |
| [D-007](02-dominio/estados.md#d-007) | Estados de procesamiento de eventos | `propuesto` |

**Glosario de prefijos:** `RN` regla de negocio · `RF` requisito funcional · `RNF` requisito no funcional · `CU` caso de uso · `ACT` actor · `ENT` entidad · `EST` estado · `D` diagrama · `F` fuente · `DEC` decisión · `DEC-P` decisión pendiente · `P` principio de la constitución.

**Validador reproducible:** `scripts/validate-docs.cjs`; sus resultados se escriben en `output/`.
