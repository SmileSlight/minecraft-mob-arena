# 在 Mac 或 Windows 打开本地试玩服

同一台电脑可以同时运行两端。这个目录包含 `codex/continue-20261124` 随源码同步的 0.9.0 开发版三个插件、玩法数据包、客户端资源包，还有 2026-11-24 从 0.8.0 Windows 试玩服正常停服后保存的世界。此前完成 OP 试用撤权、旧快捷栏卡片清理与职业皮肤恢复，本阶段加入全职业状态重做、独立光环、受术者 UI 和差异化实体特效；原始世界快照未修改。新电脑第一次启动会解出存档副本，Paper 在副本上完成版本迁移。[快照信息](saves/manifest.json) · [最新阶段交接](../docs/handoff-status-v2.zh-CN.md) · [此前记录](../docs/handoff-0.9.0.zh-CN.md)

## 首次使用

1. 在新电脑拉取私有仓库的 `main`。安装 Python 3.9 或更高版本、JDK 21。Java 下载时，Apple 芯片选 macOS aarch64，Intel 芯片选 macOS x64。随库已有试玩所需的项目插件和两个包，直接开服可以跳过编译。[JDK 21](https://adoptium.net/temurin/releases/?version=21) · [Python](https://www.python.org/downloads/)
2. 在此目录双击 **Mac 的 `Start-Server.command`** 或 **Windows 的 `Start-Server.cmd`**。首次运行需要联网下载固定版本的 Paper 1.21.4、Minecraft 服务端及 ProtocolLib 5.4.0。阅读 Minecraft EULA 并同意后，在提示处输入 `yes`。看到 `Done` 就能进服。保留这个终端，它同时提供服务器控制台和资源包下载。[Minecraft EULA](https://www.minecraft.net/eula)
3. 双击同目录的 **`Start-Client.command`** 或 **`Start-Client.cmd`**。已有官方 Minecraft Launcher 时会直接打开，首次安装会打开官方下载页。登录原来游玩 Java 版的微软账号，在「安装配置」中创建或选择 **release 1.21.4**，点击开始游戏。[官方启动器](https://www.minecraft.net/download)
4. 游戏里选择 **多人游戏 → 直接连接**，输入 **`127.0.0.1:25565`**，进服时接受资源包。用原来的账号可接续角色和商店记录。输入 `/mobcore selector` 领名册；OP 的第 8 格打开训练面板，第 9 格退出。关服在服务端终端输入 `stop`，等世界保存完毕再关闭窗口。

使用 HMCL 或 Prism Launcher 的玩家可把 [MobArena-1.21.4.mrpack](MobArena-1.21.4.mrpack) 作为新整合包导入。它固定 Minecraft Java 版 1.21.4，并预填名为 **MobArena Local** 的服务器地址。游戏文件由启动器从官方来源获取。

## 在终端启动

从仓库根目录执行。Mac 使用两扇终端窗口分别启动服务端和客户端。

```sh
python3 -X utf8 playtest/start.py server
python3 -X utf8 playtest/start.py client
```

Windows 可以把 `python3` 替换为 `py -3`。首次启动如果提示找不到 Java 21，请先运行 `java -version`；在 Mac 上有多个 JDK 时可使用 `export JAVA_HOME="$(/usr/libexec/java_home -v 21)"`。试玩地址仅供同机连接。若要同时开第二套，可用另一目录和两个空闲端口，例如 `python3 playtest/start.py server --instance ../arena-second --port 25566 --pack-port 18765`，第二套的客户端直连 `127.0.0.1:25566`。

## 存档与后续更新

- 首次恢复的内容包括主世界、下界、末地、玩家背包与职业进度、商店 SQLite、工坊配置和原服 OP。默认运行目录是仓库根目录的 `.playtest/server/`。再次开服或执行 `git pull` 时沿用本机存档。快照以后的游玩进度写在本机，跨电脑接力时请停服备份。[跨机恢复说明](../docs/operations.zh-CN.md#六升级备份与跨电脑恢复)
- 当前开发快照的三个 JAR 和两个 ZIP 随 Git 一起下载，启动时按 SHA-256 校验。本机的 Paper、ProtocolLib、原版运行文件和微软登录状态分别由安装器与启动器管理。[随库项目文件校验清单](bundle/SHA256SUMS.txt)
- 改了 Java 或材质源码，需要测试新改动时，用 `python3 playtest/start.py server --build` 从当前工作区构建。正常启动默认使用随库的那一版。开发版的权限边界与实际游戏画面验收仍按交接清单继续。`tools/qa/` 脚本会修改测试账号背包、OP 和测试区地形，只能在另建的空白临时服运行，不能对本目录恢复的存档运行。

此前 `bbaf877` 产物与此世界快照已在独立 Windows 目录试开并重启，三个插件均加载为 0.9.0，41 个职业函数和 7 个标签全部可用，HTTP 下载的资源包通过校验。也检查了三个世界、角色文件、OP 权限和商店数据库。HMCL 3.16.3 已能读取随附的整合包配置。本阶段新 JAR 进行了定向编译、配置/产物静态核对和网页演练检查，没有运行单测或启动 Paper；它们的实服事件链以及 Minecraft 图形客户端显示、多人性能仍待验收，不能沿用旧产物的测试结论。
