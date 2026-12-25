const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');

const root = path.resolve(__dirname, '..');
const docsRoot = path.join(root, 'docs');
const read = rel => fs.readFileSync(path.join(root, rel), 'utf8');
const exists = rel => fs.existsSync(path.join(root, rel));
const walk = dir => fs.readdirSync(dir, { withFileTypes: true }).flatMap(entry => {
  const full = path.join(dir, entry.name);
  return entry.isDirectory() ? walk(full) : [full];
});
const range = (start, end, pad) => Array.from({ length: end - start + 1 }, (_, i) => String(start + i).padStart(pad, '0'));
const checks = [];
const defined = new Set(['F-001']);
const allFiles = walk(docsRoot);
const docFiles = allFiles.filter(file => file.endsWith('.md'));
const htmlFiles = allFiles.filter(file => file.endsWith('.html'));
const allText = docFiles.map(file => fs.readFileSync(file, 'utf8')).join('\n');
const matrices = read('docs/01-requerimientos/matrices.md');

const groups = [
  { prefix: 'RN', ids: range(1, 16, 2), file: 'docs/01-requerimientos/rn.md', pattern: id => `| \`${id}\` |`, matrix: true, sourceLine: true },
  { prefix: 'RF', ids: range(1, 12, 2), file: 'docs/01-requerimientos/rf.md', pattern: id => `| \`${id}\` |`, matrix: true, sourceLine: true },
  { prefix: 'RNF', ids: range(1, 5, 2), file: 'docs/01-requerimientos/rnf.md', pattern: id => `| \`${id}\` |`, matrix: true, sourceLine: true },
  { prefix: 'CU', ids: range(1, 5, 2), file: 'docs/01-requerimientos/casos-uso.md', pattern: id => `## ${id} ·`, matrix: true, sourceBlock: true },
  { prefix: 'ACT', ids: range(1, 4, 2), file: 'docs/01-requerimientos/actores.md', pattern: id => `| \`${id}\` |`, matrix: true, sourceLine: true },
  { prefix: 'ENT', ids: range(1, 7, 3), file: 'docs/02-dominio/entidades.md', pattern: id => `## ${id} ·`, matrix: true, sourceBlock: true },
  { prefix: 'EST', ids: range(1, 2, 2), file: 'docs/02-dominio/estados.md', pattern: id => `## ${id} ·`, matrix: true, sourceBlock: true },
  { prefix: 'DEC', ids: range(1, 7, 3), file: 'docs/01-requerimientos/decisiones.md', pattern: id => `| \`${id}\` |` },
  { prefix: 'DEC-P', ids: range(1, 8, 2), file: 'docs/01-requerimientos/decisiones.md', pattern: id => `| \`${id}\` |` },
  { prefix: 'P', ids: range(1, 6, 2), file: 'docs/00-constitucion.md', pattern: id => `| \`${id}\` |` }
];

for (const group of groups) {
  const content = read(group.file);
  for (const suffix of group.ids) {
    const id = group.prefix === 'DEC-P' ? `${group.prefix}${suffix}` : `${group.prefix}-${suffix}`;
    assert(content.includes(group.pattern(id)), `Falta la definición ${id} en ${group.file}`);
    defined.add(id);
    if (group.matrix) assert(matrices.includes(`\`${id}\``), `${id} no aparece en matrices.md`);
    if (group.sourceLine) {
      const line = content.split(/\r?\n/).find(row => row.includes(`\`${id}\``));
      assert(line && /F-001|DEC-\d{3}|P-0[1-6]/.test(line), `${id} no cita una fuente`);
    }
    if (group.sourceBlock) {
      const start = content.indexOf(group.pattern(id));
      const next = content.indexOf('\n## ', start + 1);
      const block = content.slice(start, next === -1 ? content.length : next);
      assert(/F-001|DEC-\d{3}|DEC-P\d{2}/.test(block), `${id} no cita una fuente en su bloque`);
    }
  }
  checks.push(`${group.prefix}: ${group.ids.length} definiciones verificadas`);
}

function expandRefs(text, prefix) {
  const ids = new Set();
  const pattern = new RegExp('`' + prefix + '-(\\d{2,3})`(?:\\s*[–-]\\s*`' + prefix + '-(\\d{2,3})`)?', 'g');
  for (const match of text.matchAll(pattern)) {
    const start = Number(match[1]);
    const end = match[2] ? Number(match[2]) : start;
    assert(end >= start, `Rango inválido en ${prefix}: ${match[0]}`);
    for (let number = start; number <= end; number++) {
      ids.add(`${prefix}-${String(number).padStart(match[1].length, '0')}`);
    }
  }
  return ids;
}

const cells = line => line.split('|').map(cell => cell.trim());

function relationshipSources(rfText, cuText) {
  const expected = new Map();
  const rfToRn = new Map();
  const rfToCu = new Map();
  const cuToRf = new Map();
  const ensure = rn => {
    if (!expected.has(rn)) expected.set(rn, { rf: new Set(), cu: new Set() });
    return expected.get(rn);
  };

  for (const line of rfText.split(/\r?\n/)) {
    if (!/^\| `RF-\d{2}` \|/.test(line)) continue;
    const columns = cells(line);
    const rf = columns[1].match(/RF-\d{2}/)[0];
    const rns = expandRefs(columns[3], 'RN');
    const cus = expandRefs(columns[4], 'CU');
    rfToRn.set(rf, rns);
    rfToCu.set(rf, cus);
    for (const rn of rns) {
      const relation = ensure(rn);
      relation.rf.add(rf);
      for (const cu of cus) relation.cu.add(cu);
    }
  }

  const headings = [...cuText.matchAll(/^## (CU-\d{2}) ·/gm)];
  for (let index = 0; index < headings.length; index++) {
    const cu = headings[index][1];
    const start = headings[index].index;
    const end = index + 1 < headings.length ? headings[index + 1].index : cuText.length;
    const block = cuText.slice(start, end);
    const line = block.split(/\r?\n/).find(row => row.startsWith('| RF / RN |'));
    assert(line, `${cu} no declara su fila RF / RN`);
    const columns = cells(line);
    cuToRf.set(cu, expandRefs(columns[2], 'RF'));
    for (const rn of expandRefs(columns[2], 'RN')) ensure(rn).cu.add(cu);
  }
  return { expected, rfToRn, rfToCu, cuToRf };
}

function validateMatrixRelations(matricesText, rfText, cuText) {
  const { expected, rfToRn, rfToCu, cuToRf } = relationshipSources(rfText, cuText);
  let rfCuPairs = 0;
  for (const [rf, cus] of rfToCu) {
    for (const cu of cus) {
      assert(cuToRf.has(cu) && cuToRf.get(cu).has(rf), `rf.md declara ${rf}→${cu}, pero ${cu} no lista ${rf}`);
      rfCuPairs++;
    }
  }
  for (const [cu, rfs] of cuToRf) {
    for (const rf of rfs) {
      assert(rfToCu.has(rf) && rfToCu.get(rf).has(cu), `${cu} declara ${rf}, pero rf.md no le asigna ${cu}`);
    }
  }

  const firstSection = matricesText.split(/^## 1\./m)[1];
  assert(firstSection, 'Falta la sección 1 de matrices.md');
  const section = firstSection.split(/^## 2\./m)[0];
  const rows = new Map();

  for (const line of section.split(/\r?\n/)) {
    if (!/^\| `RN-/.test(line)) continue;
    const columns = cells(line);
    for (const rn of expandRefs(columns[1], 'RN')) {
      assert(!rows.has(rn), `${rn} tiene más de una fila en la matriz RN→RF/CU`);
      rows.set(rn, { rf: expandRefs(columns[2], 'RF'), cu: expandRefs(columns[3], 'CU') });
    }
  }

  let relationships = 0;
  for (const [rn, relation] of expected) {
    const row = rows.get(rn);
    assert(row, `Falta la fila ${rn} en matrices.md`);
    for (const rf of relation.rf) {
      assert(row.rf.has(rf), `${rn} debe enlazar ${rf} en matrices.md`);
      relationships++;
    }
    for (const cu of relation.cu) {
      assert(row.cu.has(cu), `${rn} debe enlazar ${cu} en matrices.md`);
      relationships++;
    }
  }
  for (const [rn, row] of rows) {
    for (const rf of row.rf) {
      assert(rfToRn.has(rf) && rfToRn.get(rf).has(rn), `La matriz declara ${rn}→${rf} sin respaldo en rf.md`);
      relationships++;
    }
    for (const cu of row.cu) {
      assert(expected.has(rn) && expected.get(rn).cu.has(cu), `La matriz declara ${rn}→${cu} sin respaldo en RF/CU`);
      relationships++;
    }
  }
  return { rnRows: rows.size, relationships, rfCuPairs };
}

const relationshipSummary = validateMatrixRelations(
  matrices,
  read('docs/01-requerimientos/rf.md'),
  read('docs/01-requerimientos/casos-uso.md')
);
checks.push(`RN↔RF/CU: ${relationshipSummary.rnRows} filas y ${relationshipSummary.relationships} relaciones verificadas en ambos sentidos`);
checks.push(`RF↔CU: ${relationshipSummary.rfCuPairs} pares simétricos verificados`);

const diagramSpecs = {
  'D-001': { file: 'docs/01-requerimientos/casos-uso.md', type: 'flowchart TD' },
  'D-002': { file: 'docs/01-requerimientos/casos-uso.md', type: 'flowchart TD' },
  'D-003': { file: 'docs/01-requerimientos/casos-uso.md', type: 'flowchart TD' },
  'D-004': { file: 'docs/02-dominio/entidades.md', type: 'erDiagram' },
  'D-005': { file: 'docs/01-requerimientos/actores.md', type: 'flowchart LR' },
  'D-006': { file: 'docs/02-dominio/estados.md', type: 'stateDiagram-v2' },
  'D-007': { file: 'docs/02-dominio/estados.md', type: 'stateDiagram-v2' },
  'D-008': { file: 'docs/04-spec/001-verificacion-terceros/spec.md', type: 'flowchart TB' }
};
const mermaidDiagrams = [];
for (const [id, spec] of Object.entries(diagramSpecs)) {
  const content = read(spec.file);
  const heading = content.indexOf(`### ${id}`);
  assert(heading >= 0, `Falta el encabezado ${id} en ${spec.file}`);
  const fence = content.indexOf('```mermaid', heading);
  assert(fence >= 0, `Falta el bloque Mermaid de ${id}`);
  const start = content.indexOf('\n', fence) + 1;
  const end = content.indexOf('```', start);
  assert(end > start, `Bloque Mermaid sin cierre en ${id}`);
  const code = content.slice(start, end).trim();
  const diagramType = code.split(/\r?\n/).find(line => line.trim() && !line.trim().startsWith('%%'));
  assert(diagramType.startsWith(spec.type), `${id}: se esperaba ${spec.type}`);
  assert(matrices.includes(`\`${id}\``), `${id} no aparece en matrices.md`);
  defined.add(id);
  mermaidDiagrams.push({ id, file: spec.file, code });
}
assert.equal(mermaidDiagrams.length, 8);
checks.push('D-001–D-008: encabezados, tipos Mermaid y trazabilidad verificados');

function balancedMermaid(id, code) {
  const stack = [];
  const pairs = { ')': '(', ']': '[', '}': '{' };
  for (const rawLine of code.split('\n')) {
    const line = rawLine.split('%%')[0];
    let quoted = false;
    for (let i = 0; i < line.length; i++) {
      const char = line[i];
      if (char === '"' && line[i - 1] !== '\\') { quoted = !quoted; continue; }
      if (quoted) continue;
      if ('([{'.includes(char)) stack.push(char);
      if (')]}'.includes(char)) assert(stack.pop() === pairs[char], `${id}: delimitadores desbalanceados`);
    }
    assert(!quoted, `${id}: comillas sin cerrar`);
  }
  assert.equal(stack.length, 0, `${id}: delimitadores sin cerrar`);
}
for (const diagram of mermaidDiagrams) balancedMermaid(diagram.id, diagram.code);
checks.push('Mermaid: delimitadores y comillas balanceados en los 8 bloques');

assert.equal(htmlFiles.length, 0, 'No debe quedar HTML de diagramas en docs/');
const outputRoot = path.join(root, 'output');
const activeOutputScripts = fs.existsSync(outputRoot) ? walk(outputRoot).filter(file =>
  /\.(cjs|js)$/.test(file) && !file.includes(`${path.sep}borradores${path.sep}`)
) : [];
assert.deepEqual(activeOutputScripts, [], 'Hay scripts activos en output/; el validador canónico debe estar en scripts/');
checks.push('HTML de negocio ausente de docs/');

for (const match of allText.matchAll(/\b(?:RNF|RN|RF|CU|ENT|EST|ACT|DEC|D|F|P)-\d{2,3}\b/g)) {
  assert(defined.has(match[0]), `Referencia sin definición: ${match[0]}`);
}
for (const match of allText.matchAll(/\bDEC-P\d{2}\b/g)) {
  assert(defined.has(match[0]), `Pendiente sin definición: ${match[0]}`);
}
checks.push('Todas las referencias RN/RF/RNF/CU/ACT/ENT/EST/DEC/D/F/P resuelven');

for (const file of docFiles) {
  const content = fs.readFileSync(file, 'utf8');
  for (const match of content.matchAll(/\[[^\]]+\]\(([^)]+)\)/g)) {
    const target = match[1];
    if (/^[a-z][a-z0-9+.-]*:/i.test(target)) continue;
    const [filePart, anchor] = target.split('#');
    const resolved = path.resolve(path.dirname(file), decodeURIComponent(filePart));
    assert(fs.existsSync(resolved), `Enlace roto en ${path.relative(root, file)}: ${target}`);
    assert(!resolved.endsWith('.html'), `Enlace HTML no permitido en ${path.relative(root, file)}`);
    if (anchor) {
      const anchorHeading = `### ${anchor.toUpperCase()}`;
      assert(fs.readFileSync(resolved, 'utf8').includes(anchorHeading), `Ancla rota en ${path.relative(root, file)}: ${target}`);
    }
  }
}

const indexPath = path.join(docsRoot, 'README.md');
const indexText = fs.readFileSync(indexPath, 'utf8');
const indexedFiles = new Set();
for (const match of indexText.matchAll(/\[[^\]]+\]\(([^)]+)\)/g)) {
  const target = match[1].split('#')[0];
  if (/^[a-z][a-z0-9+.-]*:/i.test(target)) continue;
  const resolved = path.resolve(docsRoot, decodeURIComponent(target));
  if (resolved.endsWith('.md')) indexedFiles.add(path.resolve(resolved));
}
for (const file of docFiles) {
  if (path.resolve(file) === path.resolve(indexPath)) continue;
  assert(indexedFiles.has(path.resolve(file)), `docs/README.md no enlaza ${path.relative(docsRoot, file)}`);
}
for (const prefix of ['RN', 'RF', 'RNF', 'CU', 'ACT', 'ENT', 'EST', 'D', 'F', 'DEC', 'DEC-P', 'P']) {
  assert(indexText.includes(`\`${prefix}\``), `Falta el prefijo ${prefix} en el glosario de docs/README.md`);
}
checks.push(`Índice raíz: ${indexedFiles.size} documentos enlazados y glosario de prefijos verificado`);
checks.push('Enlaces relativos y anclas D-001–D-008 verificados');

const specRoot = path.join(docsRoot, '04-spec');
const specEntries = fs.readdirSync(specRoot, { withFileTypes: true });
const specDirs = specEntries.filter(entry => entry.isDirectory()).map(entry => entry.name);
assert.deepEqual(
  specEntries.filter(entry => !entry.isDirectory()).map(entry => entry.name),
  ['README.md'],
  'docs/04-spec solo debe contener README.md y carpetas de spec'
);
specDirs.sort();
for (const dir of specDirs) {
  assert(/^\d{3}-[a-z0-9-]+$/.test(dir), `Carpeta de spec con nombre inválido: ${dir}`);
  const specFile = path.join(specRoot, dir, 'spec.md');
  assert(fs.existsSync(specFile), `Falta ${dir}/spec.md`);
  const number = dir.slice(0, 3);
  assert(
    fs.readFileSync(specFile, 'utf8').startsWith(`# SPEC — \`${number}\``),
    `${dir}/spec.md no declara el número ${number}`
  );
}
const specNumbers = specDirs.map(dir => dir.slice(0, 3));
assert.deepEqual(
  specNumbers,
  specNumbers.map((_, index) => String(index + 1).padStart(3, '0')),
  'Las specs canónicas deben tener números únicos y correlativos desde 001'
);
assert(!exists('constitution.md'));
assert(!exists('specs'));
assert(read('.gitignore').split(/\r?\n/).includes('output/'));
assert(exists('Contexto MVP Gateway de Verificación de Terceros (Corte A).pdf'));
checks.push(`Specs canónicas: ${specDirs.length} (${specDirs.join(', ')}); PDF original presente`);

const hasAgents = exists('AGENTS.md');
const agents = hasAgents ? read('AGENTS.md') : '';
if (hasAgents) assert(!/(?<!\r)\n/.test(agents), 'AGENTS.md perdió CRLF');
assert(!/[\u00AD\u0400-\u04FF\u4E00-\u9FFF\uAC00-\uD7AF]/.test(allText + agents), 'Hay caracteres extraños en la documentación');
for (const bad of ['functional', 'malformed', 'assume', 'Média', 'exigida', 'Redefinoirlas', 'campos propuestas', 'reservarl', 'la formato', 'Aprobar constitution']) {
  assert(!new RegExp(bad, 'i').test(allText), `Erratas pendiente: ${bad}`);
}
assert(!/\.minimax|Users[\\/]kevin/i.test(allText + agents), 'Hay rutas locales del usuario en documentación versionada');
assert(!/(api[_-]?key|secret|password|token|credential)\s*[:=]\s*['\"]?[A-Za-z0-9_/-]{8,}|BEGIN [A-Z ]*PRIVATE KEY|AKIA[0-9A-Z]{16}/i.test(allText), 'Posible secreto en documentación');
checks.push(hasAgents
  ? 'CRLF de AGENTS.md; caracteres, erratas, portabilidad y secretos verificados'
  : 'Caracteres, erratas, portabilidad y secretos verificados; AGENTS.md local ausente');

const decPRows = read('docs/01-requerimientos/decisiones.md')
  .split(/\r?\n/)
  .filter(line => /^\| `DEC-P\d{2}` \|/.test(line));
const pendingDecisions = decPRows.filter(line => {
  const status = cells(line).filter(Boolean).at(-1);
  return !/aprobado/i.test(status);
}).length;

const report = {
  status: 'passed',
  scope: 'Integridad referencial, RN↔RF/CU bidireccional, simetría RF↔CU, índice raíz, enlaces y comprobación estática básica de Mermaid; no sustituye parse/render con Mermaid ni revisión semántica contra F-001',
  timestamp: new Date().toISOString(),
  counts: {
    documentationFiles: docFiles.length,
    indexedDocuments: indexedFiles.size,
    mermaidDiagrams: mermaidDiagrams.length,
    matrixRelationships: relationshipSummary.relationships,
    rfCuPairs: relationshipSummary.rfCuPairs,
    rn: 16,
    rf: 12,
    rnf: 5,
    cu: 5,
    actors: 4,
    entities: 7,
    states: 2,
    pendingDecisions,
    resolvedDecisions: decPRows.length - pendingDecisions
  },
  checks,
  warnings: []
};
fs.mkdirSync(outputRoot, { recursive: true });
fs.writeFileSync(path.join(outputRoot, 'validacion-documentacion-mermaid.json'), `${JSON.stringify(report, null, 2)}\n`, 'utf8');
console.log(JSON.stringify(report, null, 2));

module.exports = { expandRefs, validateMatrixRelations };
