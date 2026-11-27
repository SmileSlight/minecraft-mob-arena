# v7 设计资料分批归档

日期：2026-11-27。目标与换机接续分支为 **`main`**。本目录保存新英雄、怪物形态及战斗手感的参考原稿和原图，**不包含上述v7任务的已完成实现**；模组当前基线仍为Fabric **0.6.0-beta.10 / 协议v6，33职业、205技能记录、87状态**。本地产物发布与MR合入状态由[当前进度](../../progress.zh-CN.md)记录，不以本文推断已推送或合入。

## 原稿与索引

- [第34英雄掠夺者完整设计](../../hero-34-pillager-design.zh-CN.md)
- [全34三半径与19位怪物重制总案](../../hero-v7-monster-overhaul.zh-CN.md)
- [全34战斗手感与命中反馈规范](../../hero-v7-combat-feel-and-hitfeedback.zh-CN.md)
- [后续分批实施TODO](../../todo/hero-redesign-v7.zh-CN.md)
- [完整文件与分包索引](manifest.json)
- [归档校验和](SHA256SUMS)

完整归档范围为 **87份原始文件、13,187,378字节原始内容**，包含原稿中的 **82个图片引用**及相应附属源文件。原图与原稿保留原始字节，ZIP大小与原始总大小不同；逐文件路径、大小、哈希与所属分包以`manifest.json`为准。

原稿出现的`/Users/bytedance/Documents/ChatGPT/mob-arena-20261126-sync/...`绝对路径是历史来源索引，保留原文以便溯源，不要求新电脑创建相同目录。实际阅读采用仓库相对链接，打包条目也采用原始仓库相对路径。参考稿中的“全量完成”仅指设计图片，不代表技能、模型、三半径或手感已实现。

## 五个分包

| 分包 | 内容 |
| --- | --- |
| [01-specs-pillager-combat.zip](01-specs-pillager-combat.zip) | 三份设计原稿、掠夺者4张原图、战斗反馈架构/时序图与附属源文件。 |
| [02-monster-models.zip](02-monster-models.zip) | 19张怪物/骑鸡三视图。 |
| [03-monster-skill-forms.zip](03-monster-skill-forms.zip) | 19张技能释放与形态变化原图。 |
| [04-monster-skill-icons.zip](04-monster-skill-icons.zip) | 19张怪物技能图标合图。 |
| [05-monster-skill-vfx.zip](05-monster-skill-vfx.zip) | 19张技能本体与四象限纯VFX原图。 |

五包是资料传输批次，不是五批已实现的游戏功能。后续开发建议按P0至P7实施，见[TODO](../../todo/hero-redesign-v7.zh-CN.md)。

## 换机与解压

本批完成远端交付后，在新目录克隆`main`，不要复用有其他未提交改动的通用工作区：

```sh
git clone --branch main https://github.com/SmileSlight/minecraft-mob-arena.git mob-arena-v7
cd mob-arena-v7
git switch -c codex/v7-next-batch
```

先核对[进度](../../progress.zh-CN.md)中的实际提交/MR及本机HEAD，再读仓库`AGENTS.md`、[beta.10交接](../../skill-vfx-runtime.zh-CN.md)与[v7 TODO](../../todo/hero-redesign-v7.zh-CN.md)。源码、当前JAR/MRPACK和未来设计资料是三种不同内容，不用设计包替换游戏模组。

如需从ZIP恢复原始参考资料，先校验分包，再将五包**解压到同一个仓库根目录**，保留条目中的`docs/`路径。macOS/Linux示例：

```sh
cd docs/design-bundles/v7
shasum -a 256 -c SHA256SUMS
cd ../../..
for archive in docs/design-bundles/v7/0*.zip; do
  unzip -n "$archive" -d .
done
```

Windows可使用解压器将每包释放到同一仓库根目录，不要分别生成五个隔离的顶层目录。`unzip -n`保留已有文件，避免覆盖新电脑的人工改动；若原始文件哈希不一致，先检查是否存在自己的修改，不用覆盖或容差掩盖差异。仓库已带相同原始文件时，无需再次解压。

## 原始路径与边界

- 三份Markdown位于`docs/hero-34-pillager-design.zh-CN.md`、`docs/hero-v7-monster-overhaul.zh-CN.md`和`docs/hero-v7-combat-feel-and-hitfeedback.zh-CN.md`。
- 掠夺者图片位于`docs/art-concepts/armor-3views/34-pillager-3view.jpg`、`docs/art-concepts/skill-forms/34-pillager-skill-forms.jpg`、`docs/art-concepts/skill-icons/34-pillager-icons.jpg`和`docs/art-concepts/skill-vfx/34-pillager-vfx.jpg`。
- 76张怪物图片位于独立的`docs/art-concepts-v7-monsters/`，分为`models-3views/`、`skill-forms/`、`skill-icons/`、`skill-vfx/`四目录。
- 战斗架构与时序图位于`docs/image/`；完整附属文件列表与所有原始路径见`manifest.json`。

不覆盖v6的两份原稿、129张既有参考图或当前时装/技能运行时资源。将来v7应用非人形方向时，按TODO逐批迁移，不运行旧作者配方恢复默认数据。

**1:1原图验收必须有游戏内对照证据**：同相机三视图、阶段截帧、部件/比例/配色/材质与形变/VFX逐项核对。原稿或ZIP字节相同、编译成功、软件联系表均不能代替Shader/Mixin、实际命中、多人隐私、手感和性能验收。本次归档不启动Minecraft、不设置EULA或部署。
