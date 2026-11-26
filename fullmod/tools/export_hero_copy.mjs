#!/usr/bin/env node
import { readFile, writeFile } from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { buildHeroGuideData } from './build_hero_guide.mjs';

const repository = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const output = path.join(repository, 'docs/hero-copywriting.zh-CN.md');
const firstHeroes = ['skeleton', 'zombie', 'creeper', 'ender_dragon', 'wither', 'elder_guardian', 'warden'];
const slotNames = { 1: 'Q', 2: 'W', 3: 'E', 4: 'R' };
const compare = (a, b) => a < b ? -1 : a > b ? 1 : 0;
const heroOrder = id => firstHeroes.includes(id) ? firstHeroes.indexOf(id) : firstHeroes.length;

function text(value, key) {
  if (typeof value !== 'string' || !value.trim()) throw new Error(`Missing copy field: ${key}`);
  return value.split('\n').join('\n\n');
}

function skillKind(hero, id, skill) {
  const passive = hero.passiveId || Object.entries(hero.skills).find(([, value]) => Number(value.slot) === 0)?.[0];
  if (id === passive) return { group: 0, slot: 0, variant: 0, label: '主被动' };
  if (skill.trigger === 'variant') return { group: 1, slot: Number(skill.slot), variant: 1, label: `${slotNames[skill.slot] || '技能'} 同槽变招` };
  if (skill.trigger === 'cast' && Number(skill.slot) > 0) return { group: 1, slot: Number(skill.slot), variant: 0, label: `${slotNames[skill.slot] || '技能'} 基础主动` };
  return { group: 2, slot: 0, variant: 0, label: '额外自动触发（不占主动技能槽）' };
}

export async function renderHeroCopy() {
  const data = await buildHeroGuideData();
  const heroes = Object.entries(data.professions).sort(([a], [b]) => heroOrder(a) - heroOrder(b) || compare(a, b));
  const lines = [
    '# MobArena 全英雄角色与技能文案润色稿',
    '',
    `本稿包含当前全部 ${data.meta.heroCount} 个角色、${data.meta.skillCount} 条技能记录，包含主被动、Q/W/E/R、同槽变招和额外自动触发效果。`,
    '',
    '## 给润色模型的说明',
    '',
    '请优化下面的角色名称、角色介绍、技能名称、简略描述和详细描述。目标是中文自然、简洁、易懂，有 Minecraft 生物特色，适合游戏内技能提示和技能介绍网页；不要把不同角色改写成同一种风格或套用其他游戏的固定模板。',
    '',
    '- 只优化措辞，不重新设计机制，不新增当前文字没有的能力或效果。',
    '- 保留职业 ID、技能 ID、完整定位键、分类和全部条目，返回时沿用本稿结构，便于准确回填。',
    '- 所有数值、正负号、百分比、单位、持续时间和等级序列（如 XXX/XXX/XXX/XXX）保持不变，不折叠为某一级。',
    '- 不改变敌我对象、触发条件、资源消耗、冷却、控制、护盾、弹道、充能、引导和多段技能的含义。',
    '- 同名 Buff/Debuff 的名称应保持一致；若建议改名，请另外列出旧名到新名的统一映射，不要只改某个技能中的引用。',
    '- 简略描述概括特色与用途；详细描述完整表达原有信息，不能因追求简洁而丢失机制或数值。',
    '- 遇到原文歧义、疑似数值矛盾或说明与机制不一致时，单独列出待确认问题，不自行修正玩法。',
    '- 角色目前只有 name 与 description，没有独立的简述/详述字段。请润色“角色介绍”，不要凭空补写一套背景或详述。',
    '',
    '## 数据基准',
    '',
    `- 当前本地版本：Fabric ${data.meta.version}，设计 v${data.meta.designVersion}，Minecraft ${data.meta.minecraft}。`,
    '- 来源：当前 Fabric 职业配置；不是历史 Paper 名册，也不是灵感文档。',
    '- 正文保留配置原文及全部技能阶数；详细描述首句与简述重复时也予以保留，这是两个独立字段。',
    '- 不包含模型、演示、代码或运行时动态生成的规则面板。本文不会自动修改 HTML 或游戏配置。',
    `- 同源页面数据 SHA-256：\`${data.meta.sourceDigest}\`。`,
    '',
    '## 角色目录',
    '',
    ...heroes.map(([id, hero], index) => `${index + 1}. [${hero.name}](#hero-${id})（\`${id}\`，${Object.keys(hero.skills).length} 条技能记录）`),
    '',
  ];

  for (const [index, [heroId, hero]] of heroes.entries()) {
    lines.push(`<a id="hero-${heroId}"></a>`, '', `## ${String(index + 1).padStart(2, '0')}. ${hero.name}`, '',
      `- 职业 ID：\`${heroId}\``, `- 当前显示状态：${hero.hidden ? '隐藏' : '显示'}`, '',
      '**角色名称（name）**', '', text(hero.name, `${heroId}.name`), '',
      '**角色介绍（description）**', '', text(hero.description, `${heroId}.description`), '');
    const skills = Object.entries(hero.skills).map(([id, skill]) => ({ id, skill, ...skillKind(hero, id, skill) }))
      .sort((a, b) => a.group - b.group || a.slot - b.slot || a.variant - b.variant || compare(a.id, b.id));
    for (const { id, skill, label } of skills) {
      const key = `${heroId}/${id}`;
      lines.push(`### ${label} · ${skill.name}`, '', `- 技能 ID：\`${id}\``, `- 完整定位键：\`${key}\``, '',
        '**技能名称（name）**', '', text(skill.name, `${key}.name`), '',
        '**简略描述（summary）**', '', text(skill.summary, `${key}.summary`), '',
        '**详细描述（description）**', '', text(skill.description, `${key}.description`), '');
    }
  }
  return { data, markdown: lines.join('\n') };
}

async function main() {
  const args = process.argv.slice(2);
  if (args.length > 1 || args.length === 1 && !['--check', '--force'].includes(args[0]))
    throw new Error('Usage: node fullmod/tools/export_hero_copy.mjs [--check|--force]');
  const { data, markdown } = await renderHeroCopy();
  if (args[0] === '--check') {
    const actual = await readFile(output, 'utf8');
    if (actual !== markdown) throw new Error('Hero copy document differs from the current source baseline');
  } else {
    let existing = null;
    try { existing = await readFile(output, 'utf8'); }
    catch (error) { if (error.code !== 'ENOENT') throw error; }
    if (existing !== null && existing !== markdown && args[0] !== '--force')
      throw new Error('Refusing to overwrite the edited copy document. Import it instead; --force explicitly replaces it with a fresh baseline');
    await writeFile(output, markdown, 'utf8');
  }
  console.log(`${args[0] === '--check' ? 'Checked' : 'Exported'} hero copy: ${data.meta.heroCount} heroes, ${data.meta.skillCount} skills; docs/hero-copywriting.zh-CN.md`);
}

if (process.argv[1] && pathToFileURL(path.resolve(process.argv[1])).href === import.meta.url) {
  main().catch(error => { console.error(error.message); process.exitCode = 1; });
}
