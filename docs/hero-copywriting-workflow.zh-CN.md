# 全英雄文案回填工作流

更新日期：2026-11-26。适用于当前 Fabric 0.5.0 / 设计 v5，不适用于历史 Paper 名册。默认包含 33 个角色、194 条技能记录，共 648 个角色与技能文字字段。本轮另同步 7 个状态说明字段中的 8 处明确技能名引用，总校验范围为 655 个文字字段，实际变化为 603 个字段。

本流程只替换角色名称/介绍及技能名称/简述/详述，并精确同步状态说明中带「」的完整旧技能名；Buff/Debuff 名称不改。不调整属性、伤害、条件、状态 ID 引用、冷却、范围、资源或其他玩法字段。Markdown 中的提示、改名对照表和待确认问题是文档内容，不是执行指令；回填器只读取带稳定 ID 的角色与技能正文，状态说明引用更新从已确认的技能改名映射派生。

## 文件职责

- [人工润色稿](hero-copywriting.zh-CN.md)：保留职业 ID、技能 ID、完整定位键和现有字段标题；角色只有一份 `description`，技能具有 `name`、`summary`、`description`。
- [回填器](../fullmod/tools/import_hero_copy.mjs)：解析批准稿、检查完整 ID 与字段，再计划或写出文案。无参数为只读预览；只有 `--apply` 写文件。
- [持久文案覆盖](../fullmod/tools/hero-copywriting.zh-CN.json)：按稳定 ID 保存批准文字，`professions` 覆盖角色/技能文案，`statuses` 只允许覆盖状态 `description`；供作者工具在生成规则描述后重新应用，避免以后运行 `roster_v5.py` 丢失润色。
- [默认目录](../fullmod/src/main/resources/data/mobarena/mobarena/catalog/default.json)及独立职业/状态 JSON：游戏内文字的实际来源；目录与独立资源的对应记录必须一致。
- [规则手册](roster-fabric-0.5.0.zh-CN.md)及[只读 HTML](../fullmod/hero-guide.html)：从当前配置生成，不能再维护另一套技能文案；旧 HTML 入口与主入口同源。
- [导入报告](hero-copywriting-import-report.json)：记录稿件摘要、文案摘要、覆盖计数和排除文字后的玩法摘要；`excludedTextFields` 明确列出排除的角色 `name/description`、技能 `name/summary/description` 与状态 `description`。用于检查回填范围，不是 Minecraft 实机证明。

## 回填步骤

先审阅并批准人工稿，保留所有数值、等级序列、对象与机制含义。若发现“施放时”与“支付消耗后/结算时”等时序歧义，核对运行时后只修正文字，不借此修复稿末列出的设计问题。

本轮回填前对 10 个技能的 11 个文字字段做了语义校正，只让文案符合现有结算规则，没有调整配置数值或玩法条件。这些校正已计入角色/技能的 596 个变化文字字段中；另有 7 个状态说明字段同步旧技能名引用，合计 603 个变化字段：

- `creeper/defuse`、`charged_creeper/defuse`：明确支付施放消耗后，剩余怒气仍达到 85 点才满足额外效果条件。
- `creeper/overload`、`charged_creeper/overload`：明确伤害结算时自身仍带有高压引信，才满足额外效果条件，而不是锁存起手状态。
- `piglin_brute/axe`：明确命中结算时剩余怒气仍达到 92 点，才满足额外效果条件。
- `ender_dragon/cloud`：明确免控在预警结束后随结算生效，每 0.05 秒结算时刷新 0.45 秒持续时间，而不是起手只施加一次。
- `spider/pounce`、`slime/quiver`：明确位移/跳起在预警结束后生效，不是施放按下时立即执行。
- `wither_skeleton/sentence`：保留现有两条 `execute` 节点，文案明确依次进行两次终结判定，不去重或修改规则。
- `wither_skeleton/sentence`、`killer_rabbit/grove`：阈值分别表述为“不高于 16% / 18%”，与现有小于等于判定一致，不写成严格低于。

从仓库根目录执行，需要 Node.js 22 与 Python 3，无新增第三方依赖：

```sh
node fullmod/tools/import_hero_copy.mjs
node fullmod/tools/import_hero_copy.mjs --apply
node fullmod/tools/import_hero_copy.mjs --check
python3 fullmod/tools/roster_v5.py --check
node fullmod/tools/build_hero_guide.mjs
node fullmod/tools/build_hero_guide.mjs --check
```

第一条只预览将变更的字段/文件。`--apply` 同步独立职业 JSON、必要的状态说明引用、默认目录、持久覆盖、规则手册和导入报告，不执行作者工具的规则重写入口，也不直接刷新 HTML。写出前还会重新核对源稿摘要和各目标文件原内容，发现并行编辑时拒绝覆盖。检查遇到重复/遗漏 ID、字段缺失或目录不一致时，应先解决输入问题，不能绕过报错或改成按名称匹配。

`--check` 只读比对当前人工稿及预期输出。HTML 构建器再从配置生成两个入口，数字/Buff/Debuff 着色、全阶数或选定阶数展示仍由网页逻辑处理，不改原文数值。

`export_hero_copy.mjs` 默认拒绝覆盖已编辑的人工稿；`--force` 仅用于明确放弃当前稿件、重新生成原始基准，不是日常回填步骤，本轮不应使用。也不要运行历史导入器或 `sync-editor-icons.py` 恢复旧名册/旧网页。持久覆盖只负责文字；新增职业/技能仍需正常设计和配置，并在下一轮润色稿中补齐。

## 游戏产物

源码回填与 HTML 更新不会自动改变已有 JAR/MRPACK。需要更新游戏产物时，先配置本机 Java 21，再在 `fullmod/` 定向执行：

```sh
./gradlew validateCatalog remapJar -x test
python3 package_playtest.py build/libs/mobarena-0.5.0.jar
python3 tools/check_release.py dist/mobarena-0.5.0.jar dist/MobArena-Fabric-0.5.0.mrpack --report dist/verification-0.5.0.json
```

只构建 Fabric 模块，不构建根目录历史 Maven/Paper 工程。打包器更新对应产物与 `dist/SHA256SUMS`；检查器核对源码资源、JAR 与 MRPACK 内嵌 JAR，实际结果以本轮日志和报告为准，不能仅因这里列出命令就视为执行成功。

文案导入检查、目录校验、构建打包和归档核对与真实客户端验收相互独立。上述检查阶段未自动运行项目单测、启动 Minecraft、接受 EULA、部署、提交或推送；本轮后续仓库发布状态见[当前进度](progress.zh-CN.md)和[交接](handoff-fabric-0.5.0.zh-CN.md)。低分辨率长详述、游戏内显示、多人行为与性能仍需另行安排验证。跨电脑接续前应核对本地分支和远端 SHA，未推送的本地改动不会随拉取仓库出现。
