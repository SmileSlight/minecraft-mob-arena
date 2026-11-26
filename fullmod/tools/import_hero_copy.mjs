#!/usr/bin/env node
import { createHash } from 'node:crypto';
import { readFile, readdir, writeFile } from 'node:fs/promises';
import { spawnSync } from 'node:child_process';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const fullmod = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repository = path.resolve(fullmod, '..');
const documentFile = path.join(repository, 'docs/hero-copywriting.zh-CN.md');
const dataRoot = path.join(fullmod, 'src/main/resources/data');
const catalogFile = path.join(dataRoot, 'mobarena/mobarena/catalog/default.json');
const overlayFile = path.join(fullmod, 'tools/hero-copywriting.zh-CN.json');
const reportFile = path.join(repository, 'docs/hero-copywriting-import-report.json');
const guideFile = path.join(repository, 'docs/roster-fabric-0.5.0.zh-CN.md');
const relative = file => path.relative(repository, file).split(path.sep).join('/');
const object = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const compare = (a, b) => a < b ? -1 : a > b ? 1 : 0;
const sha256 = value => createHash('sha256').update(value).digest('hex');
const fieldLabels = new Map([
  ['**角色名称（name）**', ['hero', 'name']],
  ['**角色介绍（description）**', ['hero', 'description']],
  ['**技能名称（name）**', ['skill', 'name']],
  ['**简略描述（summary）**', ['skill', 'summary']],
  ['**详细描述（description）**', ['skill', 'description']],
]);
const statusSkillReferences = [
  { status: 'blaze_open', references: [{ hero: 'blaze', skill: 'stoke', legacyName: '炉棒归位' }] },
  { status: 'enderman_offended_060', references: [
    { hero: 'enderman', skill: 'ambush', legacyName: '裂隙背袭' },
    { hero: 'enderman', skill: 'frenzy_step', legacyName: '夜庭 · 折影' },
  ] },
  { status: 'enderman_court_060', references: [{ hero: 'enderman', skill: 'frenzy_step', legacyName: '夜庭 · 折影' }] },
  { status: 'blind', references: [{ hero: 'elder_guardian', skill: 'warding_tide', legacyName: '潮甲分流' }] },
  { status: 'slow', references: [{ hero: 'elder_guardian', skill: 'warding_tide', legacyName: '潮甲分流' }] },
  { status: 'grounded', references: [{ hero: 'drowned', skill: 'shore', legacyName: '返潮' }] },
  { status: 'stun', references: [{ hero: 'iron_golem', skill: 'poppy', legacyName: '虞美人' }] },
];

function canonical(value) {
  if (Array.isArray(value)) return value.map(canonical);
  if (!object(value)) return value;
  return Object.fromEntries(Object.keys(value).sort(compare).map(key => [key, canonical(value[key])]));
}

function withoutCopy(catalog) {
  const value = structuredClone(catalog);
  for (const hero of Object.values(value.professions)) {
    delete hero.name;
    delete hero.description;
    for (const skill of Object.values(hero.skills)) {
      delete skill.name;
      delete skill.summary;
      delete skill.description;
    }
  }
  for (const status of Object.values(value.buffs || {})) delete status.description;
  return JSON.stringify(canonical(value));
}

function requireText(row, field, location) {
  if (typeof row[field] !== 'string' || !row[field].trim())
    throw new Error(`Missing ${location}.${field}`);
}

export function parseHeroCopy(markdown) {
  const heroes = [];
  let hero = null;
  let skill = null;
  let field = null;
  let body = [];
  function flush() {
    if (field === null) return;
    const [target, key] = field;
    if (Object.hasOwn(target, key)) throw new Error(`Duplicate copy field: ${key}`);
    // Paragraph spacing and the final document separator are not in-game text.
    while (body.length && (!body.at(-1).trim() || /^\s*---\s*$/.test(body.at(-1)))) body.pop();
    target[key] = body.filter(line => line.trim()).join('\n');
    field = null;
    body = [];
  }
  for (const raw of markdown.replace(/\r\n?/g, '\n').split('\n')) {
    const line = raw.trim();
    if (/^##\s/.test(line)) {
      flush();
      skill = null;
      if (/^##\s+\d+\.\s+\S/.test(line)) {
        hero = { skills: [] };
        heroes.push(hero);
      } else hero = null;
      continue;
    }
    if (hero === null) continue;
    if (/^###\s/.test(line)) {
      flush();
      skill = {};
      hero.skills.push(skill);
      continue;
    }
    const known = fieldLabels.get(line);
    if (known) {
      flush();
      const target = known[0] === 'hero' ? hero : skill;
      if (target === null) throw new Error(`Skill field outside a skill: ${line}`);
      field = [target, known[1]];
      continue;
    }
    if (/^\*\*[^\n]+\*\*$/.test(line) || /^<a\s/.test(line)) {
      flush();
      continue;
    }
    if (field !== null) { body.push(raw); continue; }
    const id = line.match(/^-\s*职业 ID：\s*`([^`]+)`\s*$/);
    const skillId = line.match(/^-\s*技能 ID：\s*`([^`]+)`\s*$/);
    const key = line.match(/^-\s*完整定位键：\s*`([^`]+)`\s*$/);
    if (id) {
      if (Object.hasOwn(hero, 'id')) throw new Error(`Duplicate profession ID: ${id[1]}`);
      hero.id = id[1];
    }
    if (skillId || key) {
      if (skill === null) throw new Error('Skill identity outside a skill');
      const fieldName = skillId ? 'id' : 'key';
      if (Object.hasOwn(skill, fieldName)) throw new Error(`Duplicate skill identity: ${line}`);
      skill[fieldName] = (skillId || key)[1];
    }
  }
  flush();
  if (!heroes.length) throw new Error('No numbered hero sections in the copy document');
  const professions = Object.create(null);
  for (const row of heroes) {
    for (const field of ['id', 'name', 'description']) requireText(row, field, 'profession');
    if (Object.hasOwn(professions, row.id)) throw new Error(`Duplicate profession ID: ${row.id}`);
    const skills = Object.create(null);
    for (const skill of row.skills) {
      for (const field of ['id', 'key', 'name', 'summary', 'description']) requireText(skill, field, row.id);
      if (skill.key !== `${row.id}/${skill.id}`) throw new Error(`Mismatched skill identity: ${skill.key}`);
      if (Object.hasOwn(skills, skill.id)) throw new Error(`Duplicate skill ID: ${skill.key}`);
      skills[skill.id] = { name: skill.name, summary: skill.summary, description: skill.description };
    }
    professions[row.id] = { name: row.name, description: row.description, skills };
  }
  return professions;
}

async function resources() {
  const records = new Map();
  async function visit(directory, namespace, root) {
    let entries;
    try { entries = await readdir(directory, { withFileTypes: true }); }
    catch (error) { if (error.code === 'ENOENT') return; throw error; }
    for (const entry of entries.sort((a, b) => compare(a.name, b.name))) {
      const file = path.join(directory, entry.name);
      if (entry.isDirectory()) await visit(file, namespace, root);
      else if (entry.isFile() && entry.name.endsWith('.json')) {
        const bytes = await readFile(file, 'utf8');
        const value = JSON.parse(bytes);
        const resourcePath = path.relative(root, file).split(path.sep).join('/').slice(0, -5);
        const id = value.id ?? (namespace === 'mobarena' ? resourcePath : `${namespace}:${resourcePath}`);
        if (!object(value) || typeof id !== 'string' || !id) throw new Error(`Invalid profession: ${relative(file)}`);
        if (records.has(id)) throw new Error(`Duplicate resource ID: ${id}`);
        records.set(id, { id, file, bytes, value });
      }
    }
  }
  for (const entry of await readdir(dataRoot, { withFileTypes: true })) {
    if (entry.isDirectory()) {
      const directory = path.join(dataRoot, entry.name, 'mobarena/professions');
      await visit(directory, entry.name, directory);
    }
  }
  return new Map([...records].filter(([, record]) => record.value.deleted !== true));
}

export async function prepareHeroCopyImport() {
  const source = await readFile(documentFile, 'utf8');
  const approved = parseHeroCopy(source);
  const records = await resources();
  const catalogBytes = await readFile(catalogFile, 'utf8');
  const catalog = JSON.parse(catalogBytes);
  const before = withoutCopy(catalog);
  const priorSkillNames = new Map(statusSkillReferences.flatMap(row => row.references.map(link =>
    [`${link.hero}/${link.skill}`, catalog.professions[link.hero]?.skills[link.skill]?.name])));
  const plans = [];
  let skillCount = 0;
  let changedFields = 0;
  if (records.size !== Object.keys(approved).length) throw new Error('Copy document does not cover the complete current profession resource group');
  for (const [heroId, record] of records) {
    const copy = approved[heroId];
    if (!copy) throw new Error(`Profession missing from copy document: ${heroId}`);
    const hero = record.value;
    if (!object(hero.skills) || Object.keys(hero.skills).length !== Object.keys(copy.skills).length)
      throw new Error(`Copy document does not cover all skills of ${heroId}`);
    if (catalog.professions[heroId] && JSON.stringify(canonical(catalog.professions[heroId])) !== JSON.stringify(canonical(hero)))
      throw new Error(`Catalog/resource mismatch before copy import: ${heroId}`);
    const protectedBefore = withoutCopy({ professions: { [heroId]: hero } });
    for (const field of ['name', 'description']) {
      if (hero[field] !== copy[field]) changedFields++;
      hero[field] = copy[field];
    }
    for (const [skillId, skill] of Object.entries(hero.skills)) {
      if (!copy.skills[skillId]) throw new Error(`Skill missing from copy document: ${heroId}/${skillId}`);
      for (const field of ['name', 'summary', 'description']) {
        if (skill[field] !== copy.skills[skillId][field]) changedFields++;
        skill[field] = copy.skills[skillId][field];
      }
      skillCount++;
    }
    if (protectedBefore !== withoutCopy({ professions: { [heroId]: hero } })) throw new Error(`Non-copy field changed: ${heroId}`);
    if (catalog.professions[heroId]) catalog.professions[heroId] = hero;
    plans.push({ file: record.file, original: record.bytes, expected: JSON.stringify(hero, null, 2) + '\n' });
  }
  const statuses = Object.create(null);
  let statusSkillReferenceCount = 0;
  for (const { status: statusId, references } of statusSkillReferences) {
    const status = catalog.buffs?.[statusId];
    if (!status) continue;
    const file = path.join(dataRoot, 'mobarena/mobarena/statuses', `${statusId}.json`);
    const original = await readFile(file, 'utf8');
    const record = JSON.parse(original);
    if (JSON.stringify(canonical(record)) !== JSON.stringify(canonical(status)))
      throw new Error(`Catalog/resource mismatch before status reference import: ${statusId}`);
    let description = record.description;
    requireText(record, 'description', statusId);
    // Only audited, explicitly quoted skill references are renamed, never Buff names.
    for (const link of references) {
      const name = approved[link.hero]?.skills[link.skill]?.name;
      if (!name) continue;
      for (const alias of new Set([link.legacyName, priorSkillNames.get(`${link.hero}/${link.skill}`)])) {
        if (alias) description = description.split(`「${alias}」`).join(`「${name}」`);
      }
      statusSkillReferenceCount++;
    }
    if (record.description !== description) changedFields++;
    record.description = description;
    catalog.buffs[statusId] = record;
    statuses[statusId] = { description };
    plans.push({ file, original, expected: JSON.stringify(record, null, 2) + '\n' });
  }
  if (before !== withoutCopy(catalog)) throw new Error('Catalog gameplay fields changed during copy import');
  const sourceSha256 = sha256(source);
  const overlay = { schemaVersion: 1, sourceDocument: relative(documentFile), sourceSha256, professions: approved, statuses };
  const report = { schemaVersion: 1, sourceDocument: relative(documentFile), sourceSha256,
    heroCount: records.size, skillCount, heroSkillCopyFieldCount: records.size * 2 + skillCount * 3,
    statusReferenceCount: Object.keys(statuses).length, statusSkillReferenceCount,
    copyFieldCount: records.size * 2 + skillCount * 3 + Object.keys(statuses).length,
    mechanicsSha256: sha256(before), copySha256: sha256(JSON.stringify(canonical({ professions: approved, statuses }))),
    excludedTextFields: ['profession.name', 'profession.description', 'skill.name', 'skill.summary', 'skill.description', 'status.description'],
    protectedFieldsUnchanged: true };
  // Reuse the existing author guide formatter without executing its writing CLI.
  const rendered = spawnSync('python3', ['-c',
    'import json, runpy, sys\nrender = runpy.run_path(sys.argv[1])["guide"]\nsys.stdout.write(render(json.load(sys.stdin)))',
    path.join(fullmod, 'tools/roster_v5.py')], { input: JSON.stringify(catalog), encoding: 'utf8', maxBuffer: 16 * 1024 * 1024 });
  if (rendered.error || rendered.status !== 0) throw new Error(`Cannot render the roster guide: ${rendered.error?.message || rendered.stderr}`);
  plans.push({ file: catalogFile, original: catalogBytes, expected: JSON.stringify(catalog) + '\n' },
    { file: overlayFile, expected: JSON.stringify(overlay, null, 2) + '\n' },
    { file: reportFile, expected: JSON.stringify(report, null, 2) + '\n' },
    { file: guideFile, expected: rendered.stdout });
  for (const plan of plans) {
    if (!Object.hasOwn(plan, 'original')) {
      try { plan.original = await readFile(plan.file, 'utf8'); }
      catch (error) { if (error.code === 'ENOENT') plan.original = null; else throw error; }
    }
  }
  return { plans, report, changedFields };
}

async function main() {
  const args = process.argv.slice(2);
  if (args.length > 1 || args.length === 1 && !['--check', '--apply'].includes(args[0]))
    throw new Error('Usage: node fullmod/tools/import_hero_copy.mjs [--check|--apply] (default: dry run)');
  const { plans, report, changedFields } = await prepareHeroCopyImport();
  const changed = plans.filter(plan => plan.original !== plan.expected);
  if (args[0] === '--check' && changed.length)
    throw new Error(`Copy import missing or stale: ${changed.map(plan => relative(plan.file)).join(', ')}`);
  if (args[0] === '--apply') {
    if (sha256(await readFile(documentFile, 'utf8')) !== report.sourceSha256)
      throw new Error('Copy document changed during import; refusing to apply a stale plan');
    for (const plan of changed) {
      let actual;
      try { actual = await readFile(plan.file, 'utf8'); }
      catch (error) { if (error.code === 'ENOENT') actual = null; else throw error; }
      if (actual !== plan.original) throw new Error(`File changed during copy import; refusing to overwrite: ${relative(plan.file)}`);
    }
    for (const plan of changed) await writeFile(plan.file, plan.expected, 'utf8');
  }
  console.log(`${args[0] === '--apply' ? 'Imported' : args[0] === '--check' ? 'Checked' : 'Dry run'} hero copy: ${report.heroCount} heroes, ${report.skillCount} skills, ${report.copyFieldCount} copy fields; ${changedFields} text changes, ${changed.length} files ${args[0] === '--apply' ? 'updated' : 'differ'}`);
  console.log(`Gameplay fields unchanged; mechanics SHA256 ${report.mechanicsSha256}`);
}

if (process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url) {
  main().catch(error => { console.error(error.message); process.exitCode = 1; });
}
