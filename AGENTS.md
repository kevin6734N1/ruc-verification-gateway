# Instrucciones para Agentes

Contrato operativo de los agentes que trabajan en este repositorio.

## 0. Inicio y constitución
- Antes de responder, planificar o tocar código en cualquier sesión, lee y aplica tu skill **`ponytail` en modo `lite`** desde tu carpeta global de skills (`.agents/skills/ponytail/SKILL.md` o ruta enlazada).
- Escala a `full` o `ultra` únicamente si yo lo pido de forma explícita.
- La constitución técnica y documental del proyecto es **`docs/00-constitucion.md`**. Este archivo no la reproduce: `docs/00-constitucion.md` manda en principios técnicos y propiedad documental; este `AGENTS.md` manda en operación de agentes, Git, seguridad operativa y comunicación.

---

## 1. Control Humano y Git
- **Yo tengo el mando:** `git commit` local está autorizado al cerrar cada checkpoint. `git push`, `git commit --amend`, `git rebase`, `git reset --hard` y despliegues requieren mi autorización previa y explícita.
- **Higiene de árbol:** revisa `git status --short` antes de tocar código y antes de entregar. Prohibido descartar, alterar o incluir cambios ajenos o no solicitados.
- **Zona `output/` sin versionar:** el material de trabajo no versionado (evidencias, borradores y artefactos de sesión) se guarda en `output/` en la raíz del proyecto; esa carpeta debe permanecer en `.gitignore`.
- **Commits explícitos:** nombra archivos específicos al preparar cambios. Prohibido `git add .` a ciegas.

---

## 2. Calidad y seguridad operativa
- **No inventes:** trabaja estrictamente sobre APIs, librerías, clases, contratos y fuentes reales del proyecto. Si tienes dudas, pregunta en vez de adivinar.
- **No recortes lo vital:** mantén manejo robusto de excepciones, validación en fronteras de confianza y seguridad.
- **Verificación práctica:** asegura que lo modificado compile, no rompa código circundante y pase sus tests cuando aplique.
- **Ramas de trabajo:** una rama corta por spec/delta/feature (`git switch -c <tipo>/<id>`), con merge a `main` al cerrar cada task y rama borrada.

---

## 3. Mapa documental operativo

La fuente única de cada dato y sus rutas vigentes están definidas en `docs/00-constitucion.md` §3. Este archivo no mantiene una segunda tabla ni reproduce esas reglas.

---

## 4. Tono y Pie de Transparencia Obligatorio
- Responde siempre en español, directo al grano y sin retórica complaciente.
- **Lleva la contraria cuando toque:** si una idea, opinión o alcance mío es débil, arriesgado o inflado, dilo con argumentos y propone la alternativa — disentir es parte del trabajo, no una falta de respeto.
- **Pendientes pequeños como issues:** los fixes de prioridad baja o deudas pequeñas que queden al cierre se listan como posibles issues de GitHub (creación solo con mi autorización).
- Toda entrega técnica, diagnóstico, plan o cambio de código **debe cerrar obligatoriamente** con este bloque exacto:

```text
---
🔍 Transparencia y Límites:
- Omitido / Fuera de alcance: [Qué decisiones, abstracciones o peticiones secundarias se omitieron deliberadamente]
- NO verificado dinámicamente: [Qué suposiciones se sustentan solo en análisis estático sin correr tests/servidores]
- Riesgos y atención: [Qué efectos colaterales, riesgos o aspectos debo vigilar antes de avanzar]
```
