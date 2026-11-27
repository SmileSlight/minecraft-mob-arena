# MobArena v8 交接压缩包清单（README-MANIFEST）

本压缩包用于直接跨对话交接，包含完整 **v8 全 34 英雄数据文档（Markdown + 机读 JSON）** 以及自 v6 基线以来的全部新增/重绘图片资产（共 **108 张图片 + 2 份 PlantUML 源码**）。

## 目录结构
- `mobarena-v8-complete-data.zh-CN.md`：全 34 英雄四阶数值、LoL 三半径、5 档期待三维体型、v8 精简技能、五大触点打击感调优与路径总档。
- `mobarena-v8-complete-data.json`：全 34 英雄结构化机读 JSON（含每英雄 `package_images` 精确映射）。
- `images/v8-skill-rework/`（8 张）：按 v8 技能重做专门重绘/新增的图片（`01` 回马箭形变、`12` 羽潮疾行形变+图标、`27` 铁骑正面盾冲形变+图标、`16/30/31` 新图标）。
- `images/v7-monsters-19/`（76 张）：19 位非人形/骑鸡英雄的 65/15/15/5 生物本位怪物三视图、技能形变、怪物图标与纯 VFX。
- `images/hero-34-pillager/`（4 张）：新增 34 号英雄「掠夺者（四膛弹药射手）」全套 4 张图。
- `images/knights-mounts/`（5 张）：`27`/`30` 双骑士独立坐骑、骑乘组合三视图及 `30` 骑乘技能形变。
- `images/humanoid-skill-vfx/`（15 张）：`00` 通用六盾规范 + 14 位保留人形/巨坦/双骑士纯 VFX 构造图。
- `images/architecture-diagrams/`（2 PNG + 2 PUML）：打击感解耦总架构图与双端时序图。

## 全量文件对照表

| 分类 | 包内相对路径 | 原仓库 `docs/` 路径 | 说明 |
| :--- | :--- | :--- | :--- |
| v8技能重做新增/重绘 | `images/v8-skill-rework/01-skeleton-v8-skill-forms.jpg` | `art-concepts-v8-updates/01-skeleton-v8-skill-forms.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/12-chicken-jockey-v8-icons.jpg` | `art-concepts-v8-updates/12-chicken-jockey-v8-icons.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/12-chicken-jockey-v8-skill-forms.jpg` | `art-concepts-v8-updates/12-chicken-jockey-v8-skill-forms.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/16-guardian-v8-icons.jpg` | `art-concepts-v8-updates/16-guardian-v8-icons.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/27-skeleton-horse-rider-v8-icons.jpg` | `art-concepts-v8-updates/27-skeleton-horse-rider-v8-icons.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/27-skeleton-horse-rider-v8-skill-forms.jpg` | `art-concepts-v8-updates/27-skeleton-horse-rider-v8-skill-forms.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/30-spider-jockey-v8-icons.jpg` | `art-concepts-v8-updates/30-spider-jockey-v8-icons.jpg` | 按v8新技能机制重绘 |
| v8技能重做新增/重绘 | `images/v8-skill-rework/31-stray-v8-icons.jpg` | `art-concepts-v8-updates/31-stray-v8-icons.jpg` | 按v8新技能机制重绘 |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/03-creeper-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/03-creeper-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/04-ender-dragon-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/04-ender-dragon-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/05-wither-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/05-wither-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/06-elder-guardian-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/06-elder-guardian-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/08-bee-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/08-bee-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/09-blaze-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/09-blaze-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/10-cave-spider-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/10-cave-spider-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/11-charged-creeper-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/11-charged-creeper-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/12-chicken-jockey-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/12-chicken-jockey-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/15-ghast-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/15-ghast-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/16-guardian-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/16-guardian-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/18-killer-rabbit-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/18-killer-rabbit-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/19-magma-cube-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/19-magma-cube-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/21-panda-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/21-panda-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/22-phantom-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/22-phantom-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/25-ravager-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/25-ravager-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/26-silverfish-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/26-silverfish-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/28-slime-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/28-slime-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/models-3views/29-spider-monster-3view.jpg` | `art-concepts-v7-monsters/models-3views/29-spider-monster-3view.jpg` | 19位非人形怪物化(models-3views) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/03-creeper-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/03-creeper-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/04-ender-dragon-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/04-ender-dragon-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/05-wither-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/05-wither-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/06-elder-guardian-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/06-elder-guardian-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/08-bee-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/08-bee-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/09-blaze-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/09-blaze-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/10-cave-spider-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/10-cave-spider-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/11-charged-creeper-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/11-charged-creeper-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/12-chicken-jockey-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/12-chicken-jockey-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/15-ghast-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/15-ghast-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/16-guardian-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/16-guardian-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/18-killer-rabbit-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/18-killer-rabbit-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/19-magma-cube-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/19-magma-cube-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/21-panda-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/21-panda-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/22-phantom-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/22-phantom-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/25-ravager-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/25-ravager-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/26-silverfish-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/26-silverfish-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/28-slime-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/28-slime-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-forms/29-spider-monster-skill-forms.jpg` | `art-concepts-v7-monsters/skill-forms/29-spider-monster-skill-forms.jpg` | 19位非人形怪物化(skill-forms) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/03-creeper-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/03-creeper-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/04-ender-dragon-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/04-ender-dragon-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/05-wither-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/05-wither-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/06-elder-guardian-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/06-elder-guardian-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/08-bee-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/08-bee-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/09-blaze-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/09-blaze-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/10-cave-spider-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/10-cave-spider-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/11-charged-creeper-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/11-charged-creeper-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/12-chicken-jockey-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/12-chicken-jockey-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/15-ghast-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/15-ghast-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/16-guardian-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/16-guardian-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/18-killer-rabbit-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/18-killer-rabbit-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/19-magma-cube-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/19-magma-cube-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/21-panda-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/21-panda-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/22-phantom-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/22-phantom-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/25-ravager-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/25-ravager-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/26-silverfish-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/26-silverfish-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/28-slime-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/28-slime-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-icons/29-spider-monster-icons.jpg` | `art-concepts-v7-monsters/skill-icons/29-spider-monster-icons.jpg` | 19位非人形怪物化(skill-icons) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/03-creeper-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/03-creeper-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/04-ender-dragon-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/04-ender-dragon-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/05-wither-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/05-wither-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/06-elder-guardian-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/06-elder-guardian-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/08-bee-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/08-bee-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/09-blaze-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/09-blaze-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/10-cave-spider-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/10-cave-spider-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/11-charged-creeper-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/11-charged-creeper-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/12-chicken-jockey-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/12-chicken-jockey-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/15-ghast-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/15-ghast-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/16-guardian-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/16-guardian-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/18-killer-rabbit-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/18-killer-rabbit-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/19-magma-cube-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/19-magma-cube-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/21-panda-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/21-panda-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/22-phantom-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/22-phantom-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/25-ravager-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/25-ravager-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/26-silverfish-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/26-silverfish-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/28-slime-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/28-slime-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| v7非人形/骑鸡怪物重制 | `images/v7-monsters-19/skill-vfx/29-spider-monster-vfx.jpg` | `art-concepts-v7-monsters/skill-vfx/29-spider-monster-vfx.jpg` | 19位非人形怪物化(skill-vfx) |
| 新增34号英雄掠夺者 | `images/hero-34-pillager/34-pillager-3view.jpg` | `art-concepts/armor-3views/34-pillager-3view.jpg` | 男枪×烬四膛弹药射手 |
| 新增34号英雄掠夺者 | `images/hero-34-pillager/34-pillager-skill-forms.jpg` | `art-concepts/skill-forms/34-pillager-skill-forms.jpg` | 男枪×烬四膛弹药射手 |
| 新增34号英雄掠夺者 | `images/hero-34-pillager/34-pillager-icons.jpg` | `art-concepts/skill-icons/34-pillager-icons.jpg` | 男枪×烬四膛弹药射手 |
| 新增34号英雄掠夺者 | `images/hero-34-pillager/34-pillager-vfx.jpg` | `art-concepts/skill-vfx/34-pillager-vfx.jpg` | 男枪×烬四膛弹药射手 |
| 双骑士坐骑与骑乘补充 | `images/knights-mounts/27b-skeleton-horse-mount-3view.jpg` | `art-concepts/armor-3views/27b-skeleton-horse-mount-3view.jpg` | 骷髅战马独立坐骑三视图 |
| 双骑士坐骑与骑乘补充 | `images/knights-mounts/27c-skeleton-horse-rider-mounted-3view.jpg` | `art-concepts/armor-3views/27c-skeleton-horse-rider-mounted-3view.jpg` | 骷髅马骑兵人马骑乘三视图 |
| 双骑士坐骑与骑乘补充 | `images/knights-mounts/30b-spider-mount-3view.jpg` | `art-concepts/armor-3views/30b-spider-mount-3view.jpg` | 暗影猎蛛独立坐骑三视图 |
| 双骑士坐骑与骑乘补充 | `images/knights-mounts/30c-spider-jockey-mounted-3view.jpg` | `art-concepts/armor-3views/30c-spider-jockey-mounted-3view.jpg` | 蜘蛛骑士人蛛骑乘三视图 |
| 双骑士坐骑与骑乘补充 | `images/knights-mounts/30-spider-jockey-skill-forms.jpg` | `art-concepts/skill-forms/30-spider-jockey-skill-forms.jpg` | 蜘蛛骑士骑乘双形态技能形变 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/00-shared-shields-and-auras-vfx.jpg` | `art-concepts/skill-vfx/00-shared-shields-and-auras-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/01-skeleton-vfx.jpg` | `art-concepts/skill-vfx/01-skeleton-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/02-zombie-vfx.jpg` | `art-concepts/skill-vfx/02-zombie-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/07-warden-vfx.jpg` | `art-concepts/skill-vfx/07-warden-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/13-drowned-vfx.jpg` | `art-concepts/skill-vfx/13-drowned-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/14-enderman-vfx.jpg` | `art-concepts/skill-vfx/14-enderman-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/17-iron-golem-vfx.jpg` | `art-concepts/skill-vfx/17-iron-golem-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/20-mutant-zombie-vfx.jpg` | `art-concepts/skill-vfx/20-mutant-zombie-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/23-piglin-vfx.jpg` | `art-concepts/skill-vfx/23-piglin-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/24-piglin-brute-vfx.jpg` | `art-concepts/skill-vfx/24-piglin-brute-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/27-skeleton-horse-rider-vfx.jpg` | `art-concepts/skill-vfx/27-skeleton-horse-rider-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/30-spider-jockey-vfx.jpg` | `art-concepts/skill-vfx/30-spider-jockey-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/31-stray-vfx.jpg` | `art-concepts/skill-vfx/31-stray-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/32-wither-skeleton-vfx.jpg` | `art-concepts/skill-vfx/32-wither-skeleton-vfx.jpg` | 无人物纯体素特效构造图 |
| 人形/双骑士纯VFX构造 | `images/humanoid-skill-vfx/33-zombified-piglin-vfx.jpg` | `art-concepts/skill-vfx/33-zombified-piglin-vfx.jpg` | 无人物纯体素特效构造图 |
| 打击感架构与时序图 | `images/architecture-diagrams/combat-feedback-architecture.png` | `image/combat-feedback-architecture.png` | PlantUML源码与渲染PNG |
| 打击感架构与时序图 | `images/architecture-diagrams/combat-feedback-architecture.puml` | `image/combat-feedback-architecture.puml` | PlantUML源码与渲染PNG |
| 打击感架构与时序图 | `images/architecture-diagrams/combat-feedback-sequence.png` | `image/combat-feedback-sequence.png` | PlantUML源码与渲染PNG |
| 打击感架构与时序图 | `images/architecture-diagrams/combat-feedback-sequence.puml` | `image/combat-feedback-sequence.puml` | PlantUML源码与渲染PNG |
