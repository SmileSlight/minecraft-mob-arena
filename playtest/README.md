# 历史 1.21.4 本地试玩服

**本页的旧 `bundle/`、双端启动器和 `MobArena-1.21.4.mrpack` 只用于复现历史 Paper / Minecraft Java 1.21.4，不是当前 1.21.11 候选版启动入口。** 原 bundle 保存当时的三个插件、两个 ZIP 与校验清单；世界快照来自 2026-11-24 正常停服后的 0.8.0 Windows 试玩服。原世界和旧 bundle 保留不动，不要默认升级它们或往旧运行目录投放新版插件。[快照信息](saves/manifest.json) · [历史状态阶段](../docs/handoff-status-v2.zh-CN.md) · [此前记录](../docs/handoff-0.9.0.zh-CN.md)

## 当前 1.21.11 候选版

| 目录或产物 | 用途与边界 |
| --- | --- |
| `playtest/bundle/` | 历史 1.21.4 / 0.9.0 三插件和旧 ZIP；旧启动器正常启动仅使用这一目录。 |
| `playtest/bundle-paper-1.21.11/` | `main` 跟踪的四插件、两个包、完整安装 ZIP 与校验清单。[候选件说明](bundle-paper-1.21.11/README.md)列出下载、核对与安装位置。 |
| `target/release-0.9.0-paper-1.21.11/` | 当前候选构建目录，安装包为 `MobArena-0.9.0-paper-1.21.11.zip`；旧 `target/release-0.9.0/` 不是新版。 |
| `MobArena-1.21.4.mrpack` 与 `Start-Server` / `Start-Client` | 原固定 1.21.4 客户端与服务端入口，不会自动升级成新目标。 |

当前源码要求 **Paper / Minecraft Java 原版客户端 1.21.11、Java 21**，无需客户端 Mod。四插件为 MobPlatform、MobCore、MobShop、MobWardrobe；Core/工坊硬依赖 MobPlatform 与固定 ProtocolLib `5.5.0-dev-20261124`（完整 JAR 内版本为 `5.5.0-SNAPSHOT`），不能用旧 5.4.0 替代。新版资源包 `MobArena-SkillIcons-1.21.11.zip` 使用 `min_format/max_format: 75`，玩法包 `MobArena-Gameplay-1.21.11.zip` 使用 `[94, 1]`，不能把旧 ZIP 仅改名安装。[固定依赖](../docs/dependencies-1.21.11.zh-CN.md) · [包格式迁移](../docs/pack-1.21.11-migration.zh-CN.md)

**当前主 POM 为 1.21.11 时，旧启动器的 `server --build` 被版本 guard 阻止**：它只允许匹配历史 1.21.4 的构建，不会把新插件装入旧 Paper。不要删除 guard、替换旧启动器下载目标或让新 Paper 直接打开旧试玩世界。要验收新版，按[本轮交接](../docs/handoff-basic-v3.zh-CN.md)和[操作手册](../docs/operations.zh-CN.md)另建独立目录，先由服主接受 EULA，再进行明确安排的验证。本轮没有启动 Paper、接受 EULA 或升级试玩存档。

新版持续右键通过原版 `USE_EFFECTS` 设置使用移动倍率 1、允许疾跑、关闭使用振动，不增大移动属性补偿；失败移除 Consumable 并拒绝输入，不退回旧减速方案。旧试玩包不能证明这些行为通过。本轮 HTML/预览素材与图片冻结，不执行编辑器同步。

## 复现旧环境

以下步骤仅在明确选择复现旧环境时使用；继续开发或验收新版请用上面的独立候选流程。

1. 确认正在使用历史 `bundle/` 与对应快照，而不是把当前源代码构建件混入旧环境。需要 Python 3.9+、JDK 21；Apple 芯片选择 macOS aarch64，Intel 选择 macOS x64。旧流程正常启动使用随库二进制，不要求编译当前源码。[JDK 21](https://adoptium.net/temurin/releases/?version=21) · [Python](https://www.python.org/downloads/)
2. 双击旧 **Mac `Start-Server.command`** 或 **Windows `Start-Server.cmd`**。它仍下载固定 Paper 1.21.4、原版服务端及 ProtocolLib 5.4.0，不下载新版依赖。由服主阅读并同意 Minecraft EULA 后，在提示处输入 `yes`。终端提供旧服控制台和资源包下载；新电脑会解出原快照副本，不将原归档改写为新版世界。[Minecraft EULA](https://www.minecraft.net/eula)
3. 双击同目录的 **`Start-Client.command`** 或 **`Start-Client.cmd`**。已有官方 Minecraft Launcher 时会直接打开，首次安装会打开官方下载页。登录原来游玩 Java 版的微软账号，在「安装配置」中创建或选择 **release 1.21.4**，点击开始游戏。[官方启动器](https://www.minecraft.net/download)
4. 游戏里选择 **多人游戏 → 直接连接**，输入 **`127.0.0.1:25565`**，进服时接受资源包。用原来的账号可接续角色和商店记录。输入 `/mobcore selector` 领名册；OP 的第 8 格打开训练面板，第 9 格退出。关服在服务端终端输入 `stop`，等世界保存完毕再关闭窗口。

HMCL 或 Prism Launcher 可导入历史 [MobArena-1.21.4.mrpack](MobArena-1.21.4.mrpack)。它固定 Java 版 1.21.4，预填 **MobArena Local**，游戏文件来自官方来源；不是当前 1.21.11 客户端配置，不能拿它验收新版职业输入。

## 旧启动器命令

仅复现旧环境时从仓库根目录执行，Mac 使用两扇终端。下列命令仍是 1.21.4 入口，不会自动使用新候选目录。

```sh
python3 -X utf8 playtest/start.py server
python3 -X utf8 playtest/start.py client
```

Windows 可以把 `python3` 替换为 `py -3`。首次启动如果提示找不到 Java 21，请先运行 `java -version`；在 Mac 上有多个 JDK 时可使用 `export JAVA_HOME="$(/usr/libexec/java_home -v 21)"`。试玩地址仅供同机连接。若要同时开第二套，可用另一目录和两个空闲端口，例如 `python3 playtest/start.py server --instance ../arena-second --port 25566 --pack-port 18765`，第二套的客户端直连 `127.0.0.1:25566`。

## 历史存档与隔离原则

- 首次恢复的内容包括主世界、下界、末地、玩家背包与职业进度、商店 SQLite、工坊配置和原服 OP。默认运行目录是仓库根目录的 `.playtest/server/`。再次开服或执行 `git pull` 时沿用本机存档。快照以后的游玩进度写在本机，跨电脑接力时请停服备份。[跨机恢复说明](../docs/operations.zh-CN.md#六升级备份与跨电脑恢复)
- 原 bundle 的三个 JAR 和两个旧 ZIP 随 Git 下载并按 SHA-256 校验；Paper、ProtocolLib、原版运行文件和微软登录由旧安装器/启动器分别管理。新候选四插件单独归档，不覆盖这份清单。[历史随库校验清单](bundle/SHA256SUMS.txt)
- `python3 playtest/start.py server --build` 在当前 1.21.11 POM 下会被版本 guard 拒绝，不是新版测试方式。正常启动只使用原 bundle；新版必须另建目录和依赖，不默认迁移 `.playtest/server/` 或 `playtest/saves/`。`tools/qa/` 会修改测试账号背包、OP 和地形，只能在获授权后的空白临时服使用，不能作用于本页存档。

此前 `bbaf877` 旧产物与快照曾在独立 Windows 目录试开并重启：三个插件加载为 0.9.0，41 个职业函数/7 个标签可用，HTTP 资源包通过校验，三个世界、角色文件、OP 和商店数据库已检查，HMCL 3.16.3 能读取随附配置。**这些是旧二进制/1.21.4 的历史结果**，不能证明本轮四插件、ProtocolLib 开发件、包展示、原版无减速输入或 1.21.11 HUD/多人性能通过。最新源码与静态检查分别见[当前交接](../docs/handoff-basic-v3.zh-CN.md)，不覆盖原历史记录。
