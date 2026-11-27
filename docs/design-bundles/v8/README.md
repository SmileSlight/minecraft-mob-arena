# Design v8 原始资料

用户提供的 [原始 ZIP](mobarena-v8-handoff-package.zip) 与 115 个展开文件均保留。展开内容包含 108 张参考图片、2 份架构 PlantUML，以及 README、完整技能 Markdown 和 JSON。

- [完整中文总档](mobarena-v8-handoff-package/mobarena-v8-complete-data.zh-CN.md)：全 34 英雄被动、Q/W/E/R、条件与交互的主要技能源。
- [结构化 JSON](mobarena-v8-handoff-package/mobarena-v8-complete-data.json)：34 英雄基础属性、三半径、资源说明、参考图索引完整。`skills_v8` 并非全空：末影龙 2 条、末影人 3 条、猪灵 3 条变招记录，其余 31 个数组为空。必须结合 Markdown 使用，不能将 JSON 当作空资料或仅凭这些数组删除技能。
- 用户确认主动技能保留 **5 阶**，原稿 4 档的线性数值沿现有步长外推第 5 阶，同槽变招继承加点；自动成长被动沿现有等级档位成长。
- 用户对龙的最新要求是细长头颈/躯干/四肢、宽大翼膜和自然滞空姿态；蠹虫沿用已批准的 2.5 倍视觉。原包的期待体型表不覆盖这些较新的要求。视觉仍不改变原生方块碰撞或三套竞技半径。

实施入口为 `fullmod/tools/roster_v8.py`，六个分组作者 `v8_roles_a.py` 至 `v8_roles_f.py`、末尾共用 `v8_cast_timings.py`。默认内存合成，只有 `--write` 写生产目录。旧 `roster_v6.py` 和 Paper 作者不可覆盖 v8 数据。

[实现与验证分账](../../todo/hero-redesign-v8.zh-CN.md) · [跨电脑接续进度](../../progress.zh-CN.md)
