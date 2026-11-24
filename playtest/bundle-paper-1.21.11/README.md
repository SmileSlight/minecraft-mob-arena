# Paper 1.21.11 隔离候选插件包

本目录随 `main` 交付 **0.9.0 开发候选件**，包含当前四插件、两个包和完整安装 ZIP；不是正式 Release，不含 Paper 服务端、ProtocolLib、EULA、启动器或试玩世界。已在 Windows Paper #132 上开服并使用原版客户端进服。[实机试玩记录](../../docs/playtest-1.21.11-client.zh-CN.md)列出资源包与技能栏的验证范围。 [当前进度](../../docs/progress.zh-CN.md)记录源码基线与待办，[完整交接](../../docs/handoff-basic-v3.zh-CN.md)说明迁移范围和未完成验证，[原生适配限制](../../docs/combat-adapter-boundaries.zh-CN.md)说明伤害确认边界。

## 文件与安装

| 文件 | 授权部署后的目标 |
| --- | --- |
| `MobPlatform-0.9.0.jar` | 服务器 `plugins/`；共享 API、Engine、ticker 与包显示后端。 |
| `MobCore-0.9.0.jar` | 服务器 `plugins/`；硬依赖 MobPlatform + 指定 ProtocolLib。 |
| `MobShop-0.9.0.jar` | 服务器 `plugins/`；独立商店与货币，可选。 |
| `MobWardrobe-0.9.0.jar` | 服务器 `plugins/`；时装工坊，可选，硬依赖 MobPlatform + 指定 ProtocolLib。 |
| `MobArena-Gameplay-1.21.11.zip` | 主世界 `<level-name>/datapacks/`；数据包格式 94.1。 |
| `MobArena-SkillIcons-1.21.11.zip` | 原版客户端 1.21.11 资源包；资源包格式 75.0。 |
| `MobArena-0.9.0-paper-1.21.11.zip` | 完整安装归档，含四插件、两个包、配置示例、离线编辑器与详细说明文档。 |
| `manifest.json`、`SHA256SUMS.txt` | 本次候选的目标、验证范围及文件校验和；不会设置 EULA 或启动服务器。 |

独立核心最小组合仍为 **MobPlatform + MobCore + ProtocolLib**。ProtocolLib 编译坐标为 `5.5.0-dev-20261124`，运行 JAR 内版本为 `5.5.0-SNAPSHOT`，必须使用 SHA-256 `89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b` 的完整服务端 JAR；不能用 5.4.0 或任意同名快照替换。[依赖下载与上游来源](../../docs/dependencies-1.21.11.zh-CN.md)

只有服主授权后才按[操作手册](../../docs/operations.zh-CN.md)停服备份、安装和验收。不要用旧 `playtest/Start-Server.*` / `install_server.py` 启动本轮候选；旧启动器固定 1.21.4，其 `--build` 已拒绝混用当前源码。旧 `playtest/bundle/`、mrpack 与 `playtest/saves/` 保持原样，本轮没有对旧世界做升级或数据包写入。

## 校验与重建

macOS/Linux 在本目录执行 `shasum -a 256 -c SHA256SUMS.txt`；Linux 也可用 `sha256sum -c SHA256SUMS.txt`。Windows 用 `Get-FileHash -Algorithm SHA256` 对照清单。校验和匹配只说明文件完整，不代表服务端加载或游戏玩法通过。

在仓库根目录按[开发指南](../../docs/development.zh-CN.md)准备 JDK 21 和固定依赖后，定向生成并导出候选：

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/build_roster_guide.py
./mvnw -nsu -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref main --export-playtest
python3 tools/build_release.py --source-ref main --check --export-playtest
```

导出替换本目录的七个生成件、manifest 和校验清单。`--check --export-playtest` 会逐字节核对现存导出件，不生成它们。完整安装 ZIP 同时存放在本目录和 `target/release-0.9.0-paper-1.21.11/`；新电脑直接校验下载用 `shasum -a 256 -c SHA256SUMS.txt`，无需先构建。日常打包跳过单测，本轮安排的 144 项定向测试证据见交接页。HTML/预览尚未同步到此次平台及资源包迁移，不要用其中的旧数据包导出格式替代本目录的新包。
