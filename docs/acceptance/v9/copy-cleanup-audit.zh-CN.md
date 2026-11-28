# v9 文案与退休资源审计（仅源码）

初审阶段只新增 `fullmod/tools/v9_copy_cleanup.py` 和本报告/JSON。后续获得资源尾清与单张 Rabbit R 生成授权，已完成，见末节；没有构建、游戏操作或 hash 检查，人工 VictimB 未触碰。

初审候选为 735933 字节、33 英雄、195 技能、103 状态。审计期间根作者于 2026-11-28 09:59:05 刷新候选并接入清理 pass；末次读取候选为 730713 字节、33 英雄、195 技能、91 状态，再应用 pass 为零变化。该数量只描述目录，不是实机验收。

## 文案结果

逐条核对中文简述、详述、英雄总览与实际作者效果。覆盖本次 18 英雄、28 个机制变化的主技能/变招/helper，并额外通读苦力怕、闪电苦力怕、岩浆怪等涉及视觉重做的既有规则文本。完整 28 条简/详原文收录在 `copy-cleanup-audit.json`；没有仅靠英文关键词扫描判定通过。

| 英雄 / 记录 | 核对后的关键规则 |
| --- | --- |
| skeleton / shove、skeleton_counter_v9 | 原地一次全伤害格挡；8 格内反击，只有真实反击命中返还自身 W 剩余冷却 35% |
| zombie / carrion | 原尸潮与两只重装僵尸，召唤物防火；不是连续跳砸 |
| wither / skull、chorus_skull | 0.56 格窄弹道；合唱三首不同起点、同一终点 |
| elder_guardian / reef | 目标脚底中心 5×5 高 2 围墙；仅实际墙格接触减攻速与首次短沉默 |
| warden / sonic | 满层目标定向、12 格 55° 锥形贯岩真伤 |
| stray / fletch、iceblind | Q 0.5 格窄弹道；W 4 宽 3 高冰墙及一次法术格挡 |
| spider / molt、snare | 当前完整时装假身；R 自身向外径向蛛网，没有旧拖线 |
| cave_spider / pinch、burrow、sac、mine | Q 无生命代价；W 纯加速且在自己的 E/R 网中提高；E 留网；R 缓慢推进至距离终点消失 |
| silverfish / fault | 敌人脚底为中心的 12×1.5 长椭圆，区域伤害与资源流失 |
| guardian / prism | 自身起点、敌人优先、墙面约束的最多三次反射与估计预览 |
| phantom / flyby | 先以正常移速 150% 真正飞到起点，再穿行；没有瞬移 |
| panda / roll | 原地蓄力可转向；越蓄越快、越远、越窄 |
| enderman / afterimage | 真实当前完整时装假身；前闪隐身与原锚点返回 |
| slime / bank_shot、springboard、quiver、quiver_fragment | Q 普攻击退；弹垫读接触者移动方向；R 主砸加五分体落圈，重复命中追加一次重压 |
| spider_jockey / palisade | 从自身向前的固定叠网长带，不再拖拽放置 |
| skeleton_horse_rider / sentence | 从自身直线冲锋，短按短冲、长按远冲；实际终点展开弧扇 |
| killer_rabbit / sneeze | 沿选定敌人到自身方向跳离，不再格挡 |
| mutant_zombie / carrion | 三次可更新下一落点的跳砸，不重选则在当前落点再砸 |

发现并精确修复 7 个字段：

1. 洞穴蜘蛛总览的耗血、刷新位移冷却、矿蛛包夹残留。
2. 史莱姆总览的胶球折墙禁锢残留。
3. 监守者总览的听井挡弹残留。
4. 闪电苦力怕总览的弹道格挡残留。
5. 守卫者总览由长直线更新为多段反射。
6. 骑兵正面减伤状态改成明确的“伤害降低 45%”，消除“正前方 45% 的攻击”歧义。
7. 骷髅连弦箭雨补齐第五阶 65% 攻速。原文字夹带百分号，未被普通数字斜线规则展开；实际效果是 45% + 每阶 5%。

新作者只匹配完整旧字段；不会覆盖其他作者后续新文案。不会移除技能、变招或运行时 helper。

## 私有状态与独立资源

精确退休 12 个没有目录引用、两个 Java 源集也没有硬编码引用的私有状态：

`zombie_scent`、`zombie_march`、`wither_blight`、`wither_eclipse`、`reef_spines`、`reef_steadfast`、`echo_stride`、`elder_fatigue_060`、`bee_spent`、`chicken_quarry_v6`、`chicken_jockey_v8_feather_rush`、`ravager_momentum_v8`。

pass 在移除前再检查完整目录，包括字典键、直接 ID、命名空间及路径引用。新增引用会阻止该项退休。共享 `carapace`、`exhausted`、`invulnerable`、`renewal` 保留。

以下没有目录引用但仍受运行时保护，未删除：

| ID | 依赖 / 处理 |
| --- | --- |
| bone_notch | `StatusStrip` 仍构造旧骨刺标记文案；需拥有者确认死路径并清除后再退休 |
| wither_blue_mail_060 | `ArenaSkills` 仍有旧被动减伤比例特例；需根作者处理后再退休 |
| chicken_flock_v6 | `HeroResourceView` 仍有旧战鸡资源行；需根作者处理后再退休 |
| cave_spider_web_stride_v9 | `V9RoleCRuntime` 真正应用的自身毒网加速，必须保留 |

`skeleton/return_shot_v8` 与 `skeleton_return_shot_v8` 已由 A 作者退休；鸡骑士职业由根作者退休。其他 attack、shield_absorbed、linked_area、生命周期 helper 均不能凭“不是主动槽”删除。

末次读取时，12 项的独立 data/statuses JSON 已随根作者刷新移除，但仍有 96 项私有图标/FX 资源残留；另旧 return_shot 的 3 个独立 selector/icon JSON 与 skeleton_return_shot 的状态 glyph 共 4 项仍存。JSON 报告包含每条完整路径与当前存在性。

**资源清理仍有待办，不能宣称已全部完成。** `arena_art.json/statusIds` 及 `v6_skill_effects.json/statuses` 仍引用退休状态，须由美术作者先刷新这些索引，再精确删除对应私有文件。新版 native scenes 的旧项已消失。`arena_art.rosterV8.retiredBindingsRemoved` 是历史清单，不当作活动引用删除。不得直接按 basename 批量删除共享资源，或把仍被同英雄 helper 复用的网格当垃圾。

## 图标核对与裁切方案

坐标均为原稿 1280×720 像素，LTRB 右/下边界不包含。这里只提方案，未生成图片。

### Stray E

当前资源 `assets/mobarena/textures/item/skill/stray/snowshoe.png` 已是包内 `images/v8-skill-rework/31-stray-v8-icons.jpg` 底左风雪扇图，并非冰墙。当前路由为 `items/kit/stray/e.json` → `mobarena:item/skill/stray/snowshoe`。

保留/重取精确框：中心 `(458,529)`、半径 166，裁切 **`(292,363,624,695)`**，332×332 等比缩至 256×256。W 冰墙是另一个框 **`(838,23,1170,355)`**。不要复制 W。若实机仍显示板状图，下一步应核实际加载包和被选物品；当前源码链不能证明实机加载正确。

### Rabbit R

旧 `images/v7-monsters-19/skill-icons/18-killer-rabbit-monster-icons.jpg` 底右 R 图含金盾；和新版扇形真伤、低血无视盾斩杀不符。旧版 `docs/art-concepts/skill-icons/18-killer-rabbit-icons.jpg` 的 R 也有盾牌，不适合作为替代。

采用同包已有 `images/v7-monsters-19/skill-vfx/18-killer-rabbit-monster-vfx.jpg` 顶左“张开的兔牙 + 红白斩线”，无盾牌，也不重复 W：

1. 从 VFX 原稿裁 **`(160,20,496,356)`**，336×336，保留完整兔牙与穿过口部的红白斩线，允许长斩线两端在图标边界自然截断。
2. 从原 R 图裁 **`(656,363,988,695)`**，332×332，保留 R 专用边框与角宝石。
3. 完整替换该框内 **`(40,40,292,292)`** 的旧盾牌/红脸主体，将兔牙裁片等比缩为 252×252 放入；避免留下任何盾缘。最后整体等比缩到 256×256，目标仍是 `textures/item/skill/killer_rabbit/grove.png`。
4. 生成前/后需要独立 2D 审图确认边框接缝、兔牙可读性和旧盾彻底消失。本轮未裁图、未做最终图片验收。

补充：Rabbit E 旧板图也含已废弃的菱形格挡符号，适合后续以同原稿的蓝白撤行轨迹替换，但不可拿 W 图重复填充。此项仅报告，未扩写本轮美术修改。

## 纯逻辑验证边界

通过：AST 语法、输入不变、幂等、初审精确 7 字段/12 状态、共享与硬编码状态保留、直接/命名空间/路径新增引用阻止退休、其他作者新文案保留。末次候选已包含清理结果，重跑无变化。

没有运行技能、编译、生成资源或客户端，也没有把文案一致性当作运行时/图像/逐技能实测通过。

## 后续授权尾清与 Rabbit R 单图交付（已完成）

上述“独立资源仍有待办”是初审快照；本节记录随后授权的实际修改。

- `art/v8_catalog_bindings.py` 新增纯过滤函数并在 build 中按当前 catalog 过滤活动 `statusIds`；只更新 `arena_art.json` 该字段，77→67。历史退休列表完整保留。
- 已定位旧元数据作者为 `art/v6_skill_effects.py`，新增纯 `prune_retired_statuses()` 与 `--prune-retired-statuses` 窄入口；只移除目录已退休的审核私有状态，`v6_skill_effects.json/statuses` 删 10 项，未运行其全量 generate。其他字段及历史数据不动。
- 删除前检查这 100 条路径之外的 5013 个现存 JSON/Java 文件，未发现活动引用；仅排除明确的 `rosterV8.retiredBindingsRemoved` 历史列表。随后精确删除 96 项退休私有状态资源和 4 项旧 helper 资源。没有递归删目录。完整路径及检查记录见 `retirement-review/resource-reference-preflight.json`，100 条路径均已验证不存在。
- 新增 `art/v9_rabbit_r_icon.py`。Pillow 13.0.0 下只写入 `textures/item/skill/killer_rabbit/grove.png` 一张生产 PNG；按上述裁切保留 R 边框，以完整兔牙/红白斩线替换金盾。已通过 `view_image` 实际查看旧图、预览新图及生产新图，未残留旧盾，没有复用 W。只能据此确认 2D 图标改动，未做实机验收。

重跑单图：

```powershell
& target/fabric-v7-acceptance/legacy-author-repro/venv/Scripts/python.exe -B fullmod/art/v9_rabbit_r_icon.py --write --preview target/fabric-v9-integration/retirement-review
```

单图作者默认仅内存构图，`--write` 才写该 PNG。若将来运行会覆盖 Rabbit 图的旧 board 作者，应在其之后重跑此单图作者。没有运行全量图标作者。

本阶段通过三作者 AST、窄过滤纯函数/共享与历史保留/重现引用保护、实际活动索引、100 路径缺失检查以及 `git diff --check`。未构建、未操作游戏、未做 hash。
