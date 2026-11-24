# Minecraft 1.21.11 包格式迁移

本次目标是 Minecraft Java / Paper **1.21.11、Java 21**，不需要安装客户端 Mod。保留现有 **26 个职业、140 个技能**，不修改职业数值、世界存档或 HTML 预览素材。

## 版本与产物

官方客户端 `version.json` 给出的协议版本为 **774**，资源格式为 **75.0**，数据格式为 **94.1**。校验过的客户端 SHA-1 是 `ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd`。

| 产物 | 元数据 |
| --- | --- |
| `target/MobArena-SkillIcons-1.21.11.zip` | `min_format: 75`、`max_format: 75` |
| `target/MobArena-Gameplay-1.21.11.zip` | `min_format: [94, 1]`、`max_format: [94, 1]` |

资源格式中的整数上界 `75` 表示该主版本的全部次版本；数据包显式限定为 `94.1`。不再保留旧的 `pack_format: 46/61` 或 `supported_formats`。官方 1.21.11 内置实验数据包同样使用 `min_format/max_format`；本项目的数据上界比官方示例的整数 `94` 更严格。

重新构建两个包：

```bash
python3 tools/build_skill_pack.py
python3 tools/build_datapack.py
```

构建资源包会更新 MobCore 的技能与手持模型索引，但不会同步或覆盖 HTML。ZIP 的排序、固定时间戳和存储方式保持不变，便于比较内容与校验和。不要把旧 `1.21.4` ZIP 改名后安装，也不要在同一世界同时启用两套 MobArena 玩法数据包。

## HUD 与原版资源

现有 HUD 由 ActionBar 位图字体、数字生命面板以及心形/食物图标的分段材质降级组成，**没有自定义核心着色器隐藏原版 HUD**。未加载资源包时仍由插件发送文字形式的生命、资源和状态信息。

核对官方客户端的 `Gui.renderOverlayMessage` 后，ActionBar 仍位于 `(guiWidth / 2, guiHeight - 68)`，文字基准偏移仍为 `-4`。因此保留现有位图字体的 `ascent` 和坐骑多行生命条偏移；GUI 缩放、不同分辨率与坐骑表现还需客户端实测。

1.21.11 的原版文本着色器使用 GLSL **330**，通过 `dynamictransforms.glsl`、`projection.glsl`、`fog.glsl` 读取 `std140` uniform blocks。`gui` 着色器在启动阶段直接声明同样布局。本次不覆盖这些文件，也不注入旧版独立 `ModelViewMat/ProjMat/ColorModulator` uniforms，避免破坏原版渲染管线。数字面板和物品模型沿用原版字体及物品模型系统。

技能 PNG、武器材质和网页预览中原先标为 1.21.4 的取材来源仍保留原始 provenance，不冒充重新取样。游戏资源引用另以官方 1.21.11 客户端检查：模型、材质、字体以及被覆盖的原版文件必须存在。`minecraft:font/unifont.zip` 来自外部资源索引，而不在客户端 JAR 内；工具支持官方索引 29 的两次构建，SHA-1 分别为 `c2f7123ffb5aabbe7bc878c19e5ea13419374783` 和 `68e5c7db2acb8fc85d17a95db8ec6a6faf55e5fc`。[此次实际客户端的官方版本元数据](https://piston-meta.mojang.com/v1/packages/58e8e30eb3ed5127cb9949cf38908a0984ee182a/1.21.11.json)

## 定向校验

只校验源文件、不写 ZIP、不更新插件索引：

```bash
python3 tools/build_skill_pack.py --check
python3 tools/build_datapack.py --check
```

额外核对全部原版资源引用时，传入官方客户端与该版本的资源索引 JSON；文件哈希必须匹配固定版本：

```bash
python3 tools/build_skill_pack.py --check \
  --client-jar /path/to/1.21.11.jar \
  --asset-index /path/to/assets/indexes/29.json
```

这项检查验证包格式、配置/技能 PNG 对齐、生成引用、原版资源存在性及不引入核心着色器覆盖；**不是** Minecraft 数据包命令解析器、真服加载或客户端画面验收。本次没有启动 Paper、接受 EULA、部署或写入任何世界。后续安装应备份世界，再独立验证包加载、数字血条、技能倒计时、循环武器动画与客户端资源包重载。

官方依据：[1.21.11 版本元数据](https://piston-meta.mojang.com/v1/packages/a969d96978af7b52dba8df44e177f48ec4ebe0d8/1.21.11.json)、[客户端 JAR](https://piston-data.mojang.com/v1/objects/ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd/client.jar)、[资源索引 29](https://piston-meta.mojang.com/v1/packages/c2f7123ffb5aabbe7bc878c19e5ea13419374783/29.json)。
