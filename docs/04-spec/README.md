# 04 — Specs

Estado de SPEC 001: `implementada · cierre 2027-01-01` (aprobación base `Kevin · 2026-12-20`; actualización `v1.1` aprobada · 2026-12-24; `v1.2` cierra la implementación tras C-6).

- [SPEC 001 · Verificación de terceros · MVP del gateway RUC](001-verificacion-terceros/spec.md) — `v1.2 · 2027-01-01`.
- [PLAN 001 · Verificación de terceros · Cómo se construye](001-verificacion-terceros/plan.md) — `aprobado · Kevin · 2026-12-28`.
- [TASKS 001 · Verificación de terceros · Tareas de implementación](001-verificacion-terceros/tasks.md) — `cerrada · C-1–C-6 (2027-01-01)`.

La spec 001 está implementada en `backend/`: los 19 requisitos (`R-01`–`R-19`) están demostrados por tests unitarios, de integración (Testcontainers/WireMock) y de carga (JMeter, `backend/perf/`). `ADR-001`–`ADR-007` y `PLAN 001` guiaron la construcción; los checkpoints `C-1`–`C-6` de `tasks.md` están cerrados.

**Numeración:** las specs canónicas versionadas reciben números únicos y correlativos desde `001`; los borradores locales no participan en la secuencia.
