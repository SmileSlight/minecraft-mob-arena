#!/usr/bin/env node
import { createHash } from 'node:crypto';
import { readFile, readdir, mkdir, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const fullmod = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const repository = path.resolve(fullmod, '..');
const resources = path.join(fullmod, 'src/main/resources');
const dataRoot = path.join(resources, 'data');
const assetsRoot = path.join(resources, 'assets');
const catalogRoot = path.join(dataRoot, 'mobarena/mobarena/catalog');
const templateFile = path.join(fullmod, 'tools/hero-guide.template.html');
const outputs = [
  path.join(fullmod, 'hero-guide.html'),
  path.join(repository, 'mob-core/src/main/resources/editor.html'),
];
const marker = '__HERO_GUIDE_DATA__';
const pngSignature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
const compare = (a, b) => a < b ? -1 : a > b ? 1 : 0;
const relative = file => path.relative(repository, file).split(path.sep).join('/');
const object = value => value !== null && typeof value === 'object' && !Array.isArray(value);

async function optionalRead(file) {
  try { return await readFile(file); }
  catch (error) { if (error.code === 'ENOENT') return null; throw error; }
}

async function readObject(file, optional = false) {
  const bytes = optional ? await optionalRead(file) : await readFile(file);
  if (bytes === null) return null;
  let value;
  try { value = JSON.parse(bytes.toString('utf8')); }
  catch (error) { throw new Error(`${relative(file)}: invalid JSON (${error.message})`); }
  if (!object(value)) throw new Error(`${relative(file)}: expected a JSON object`);
  return value;
}

async function jsonFiles(directory) {
  let entries;
  try { entries = await readdir(directory, { withFileTypes: true }); }
  catch (error) { if (error.code === 'ENOENT') return []; throw error; }
  const files = [];
  for (const entry of entries.sort((a, b) => compare(a.name, b.name))) {
    const file = path.join(directory, entry.name);
    if (entry.isDirectory()) files.push(...await jsonFiles(file));
    else if (entry.isFile() && entry.name.endsWith('.json')) files.push(file);
  }
  return files;
}

async function readGroup(group) {
  const entries = await readdir(dataRoot, { withFileTypes: true });
  const records = [];
  for (const entry of entries.filter(entry => entry.isDirectory()).sort((a, b) => compare(a.name, b.name))) {
    const directory = path.join(dataRoot, entry.name, 'mobarena', group);
    for (const file of await jsonFiles(directory)) {
      const resourcePath = path.relative(directory, file).split(path.sep).join('/').slice(0, -5);
      records.push({ file, namespace: entry.name, resourcePath });
    }
  }
  const identities = new Set();
  const result = Object.create(null);
  // ArenaCatalog replaces whole resource records and checks IDs even on tombstones.
  for (const { file, namespace, resourcePath } of records) {
    const value = await readObject(file);
    const inferred = namespace === 'mobarena' ? resourcePath : `${namespace}:${resourcePath}`;
    const id = value.id ?? inferred;
    if (typeof id !== 'string' || id.length === 0)
      throw new Error(`${relative(file)}: stable ID must be a nonempty string`);
    if (identities.has(id)) throw new Error(`${relative(file)}: duplicate stable ID ${id}`);
    identities.add(id);
    if (value.deleted !== true) result[id] = value;
  }
  return result;
}

function assetFile(identifier, kind, extension) {
  if (typeof identifier !== 'string' || !/^(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+$/.test(identifier)) return null;
  const colon = identifier.indexOf(':');
  const namespace = colon < 0 ? 'minecraft' : identifier.slice(0, colon);
  const resourcePath = colon < 0 ? identifier : identifier.slice(colon + 1);
  if (resourcePath.startsWith('/') || resourcePath.split('/').some(part => part === '..' || part === '.' || !part)) return null;
  if (namespace === '.' || namespace === '..') return null;
  return path.join(assetsRoot, namespace, kind, `${resourcePath}${extension}`);
}

function iconReader() {
  const models = new Map();
  const textures = new Map();

  async function modelTextures(file, ancestors = new Set()) {
    if (ancestors.has(file) || ancestors.size >= 32)
      throw new Error(`${relative(file)}: cyclic or excessively deep icon model inheritance`);
    if (models.has(file)) return models.get(file);
    const model = await readObject(file, true);
    if (model === null) { models.set(file, null); return null; }
    const next = new Set(ancestors); next.add(file);
    const parent = assetFile(model.parent, 'models', '.json');
    const inherited = parent === null ? null : await modelTextures(parent, next);
    const local = object(model.textures) ? model.textures : {};
    const merged = { ...inherited, ...local };
    models.set(file, merged);
    return merged;
  }

  return async (hero, skill) => {
    const file = assetFile(`mobarena:item/skill/${hero}/${skill}`, 'models', '.json');
    if (file === null) return '';
    const layers = await modelTextures(file);
    if (layers === null) return '';
    let texture = layers.layer0;
    const aliases = new Set();
    while (typeof texture === 'string' && texture.startsWith('#')) {
      const key = texture.slice(1);
      if (aliases.has(key)) throw new Error(`${relative(file)}: cyclic icon texture alias ${key}`);
      aliases.add(key); texture = layers[key];
    }
    const png = assetFile(texture, 'textures', '.png');
    if (png === null) return '';
    if (textures.has(png)) return textures.get(png);
    const bytes = await optionalRead(png);
    if (bytes === null) { textures.set(png, ''); return ''; }
    if (bytes.length < 24 || !bytes.subarray(0, 8).equals(pngSignature))
      throw new Error(`${relative(png)}: icon is not a PNG`);
    const uri = `data:image/png;base64,${bytes.toString('base64')}`;
    textures.set(png, uri);
    return uri;
  };
}

function canonical(value) {
  if (Array.isArray(value)) return value.map(canonical);
  if (!object(value)) return value;
  return Object.fromEntries(Object.keys(value).sort(compare).map(key => [key, canonical(value[key])]));
}

export async function buildHeroGuideData({ includeFingerprint = true } = {}) {
  const gradle = await readFile(path.join(fullmod, 'build.gradle'), 'utf8');
  const version = gradle.match(/^\s*version\s*=\s*(['"])([^'"\r\n]+)\1\s*$/m)?.[2];
  const minecraft = gradle.match(/^\s*minecraft\s+(['"])com\.mojang:minecraft:([^'"\r\n]+)\1\s*$/m)?.[2];
  if (!version || !minecraft) throw new Error('Cannot read literal version and Minecraft coordinate from fullmod/build.gradle');
  const defaults = await readObject(path.join(catalogRoot, 'default.json'));
  const config = await readObject(path.join(catalogRoot, 'config.json'), true);
  const designVersion = config?.designVersion ?? defaults.designVersion ?? null;
  const heroes = await readGroup('professions');
  const buffs = await readGroup('statuses');
  if (Object.keys(heroes).length === 0) throw new Error('Fabric profession resource group is empty');
  const icon = iconReader();
  const professions = Object.create(null);
  let skillCount = 0;
  for (const id of Object.keys(heroes).sort(compare)) {
    const hero = heroes[id];
    if (!object(hero.skills)) throw new Error(`Profession ${id}: expected a skills object`);
    const skills = Object.create(null);
    for (const skillId of Object.keys(hero.skills).sort(compare)) {
      const skill = hero.skills[skillId];
      if (!object(skill)) throw new Error(`Profession ${id}/${skillId}: expected a skill object`);
      skills[skillId] = { ...skill, guideIcon: await icon(id, skillId) };
      skillCount++;
    }
    const guideIcon = typeof hero.passiveId === 'string' ? skills[hero.passiveId]?.guideIcon ?? '' : '';
    professions[id] = { ...hero, guideIcon, skills };
  }
  // Only combat records and their 2D icons enter this payload; no catalog skin/FX geometry.
  const source = 'Fabric resources: fullmod/src/main/resources/data';
  const content = canonical({ version, minecraft, designVersion, source, professions, buffs });
  const sourceDigest = includeFingerprint ? createHash('sha256').update(JSON.stringify(content)).digest('hex') : undefined;
  return {
    meta: { version, minecraft, designVersion, sourceDigest,
      heroCount: Object.keys(professions).length, skillCount, statusCount: Object.keys(buffs).length, source },
    professions: content.professions,
    buffs: content.buffs,
  };
}

export async function renderHeroGuide(options) {
  const template = await readFile(templateFile, 'utf8');
  if (template.split(marker).length !== 2)
    throw new Error(`${relative(templateFile)}: expected exactly one ${marker} placeholder`);
  const data = await buildHeroGuideData(options);
  const escapes = { '<': '\\u003c', '>': '\\u003e', '&': '\\u0026', '\u2028': '\\u2028', '\u2029': '\\u2029' };
  const json = JSON.stringify(data).replace(/[<>&\u2028\u2029]/g, value => escapes[value]);
  return { data, html: template.replace(marker, () => json) };
}

async function main() {
  const args = process.argv.slice(2);
  if (args.some(arg => !['--check', '--skip-fingerprints'].includes(arg)))
    throw new Error('Usage: node fullmod/tools/build_hero_guide.mjs [--check] [--skip-fingerprints]');
  const { data, html } = await renderHeroGuide({ includeFingerprint: !args.includes('--skip-fingerprints') });
  if (args.includes('--check')) {
    const stale = [];
    const expected = Buffer.from(html, 'utf8');
    for (const file of outputs) {
      const actual = await optionalRead(file);
      if (actual === null || !actual.equals(expected)) stale.push(relative(file));
    }
    if (stale.length) throw new Error(`Hero guide missing or stale: ${stale.join(', ')}. Run node fullmod/tools/build_hero_guide.mjs`);
  } else {
    for (const file of outputs) {
      await mkdir(path.dirname(file), { recursive: true });
      await writeFile(file, html, 'utf8');
    }
  }
  const iconCount = Object.values(data.professions).reduce((count, hero) =>
    count + Object.values(hero.skills).filter(skill => skill.guideIcon).length, 0);
  console.log(`${args.includes('--check') ? 'Checked' : 'Generated'} hero guide: ${data.meta.heroCount} professions, `
    + `${data.meta.skillCount} skills, ${data.meta.statusCount} statuses, ${iconCount} embedded skill icons`);
}

if (process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url) {
  main().catch(error => { console.error(error.message); process.exitCode = 1; });
}
