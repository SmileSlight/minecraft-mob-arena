# 跨电脑开发与构建

从一台空电脑接手时，先克隆私有 GitHub 仓库的 `main`，再按需要切换到另一台电脑已推送的分支。仓库含 Java 源码、职业目录、数据包函数、像素材质、离线编辑器和构建脚本。阅读职业设计可直接打开仓库里的 HTML，只有编译插件才需要 JDK。正式发布的 JAR 和 ZIP 可从 Releases 下载。[离线职业编辑器](../mob-core/src/main/resources/editor.html) · [GitHub Releases](https://github.com/SmileSlight/minecraft-mob-arena/releases)

## 第一台或新电脑

1. 安装 Git。使用 HTTPS 的话，可安装 GitHub CLI，在本机单独完成下面的登录。已有可访问该私库的 Git 凭据或 SSH 密钥时，直接克隆即可。
2. 在希望保存项目的父目录执行下面的命令。网页登录时选择有此仓库权限的 GitHub 账号；`gh auth setup-git` 会为 Git 配置凭据助手。
3. 在 IDE 中打开克隆目录根部的 `pom.xml` 作为 Maven 多模块项目。Project SDK 和 Maven Runner 都选 JDK 21。

```sh
gh auth login --hostname github.com --git-protocol https --web
gh auth setup-git
git clone https://github.com/SmileSlight/minecraft-mob-arena.git
cd minecraft-mob-arena
git status --short --branch
git log -1 --oneline
```

若账户使用 SSH，可把克隆地址换成 `git@github.com:SmileSlight/minecraft-mob-arena.git`。私库出现 `Repository not found` 时，用 `gh auth status` 检查当前账号，再用 `gh repo view SmileSlight/minecraft-mob-arena` 检查该账号的访问权限。

### 在两台电脑继续同一项工作

以改商店为例。电脑 A 从最新主线建立分支，改好后提交并推送。下面的 `git add` 举例只选中商店默认配置，请选取本次实际修改的源码、文档和生成文件。

```sh
git switch main
git pull --ff-only
git switch -c feat/shop-prices
# 在这里编辑文件
git diff
git add mob-shop/src/main/resources/config.yml
git diff --cached
git commit -m "调整大厅职业售价"
git push -u origin HEAD
```

电脑 B 在自己的克隆中执行。首次检出该分支用前三行；已有该分支时用 `git switch feat/shop-prices` 和 `git pull --ff-only`。最后一行的两个提交号应相同。

```sh
git fetch origin
git switch --track origin/feat/shop-prices
git status --short --branch
git rev-parse HEAD origin/feat/shop-prices
```

离开电脑前把要接续的改动提交并推到同一分支，记下分支名及短提交号。另一台电脑拉取后，可用 `git log -3 --oneline` 看最近的设计变化。两端如果已分别提交，先 `git fetch origin`，用 `git log --oneline --left-right HEAD...origin/feat/shop-prices` 对照两边，再按团队方式合并。完成后可在 GitHub 将这个分支合入 `main`。服务端的玩家存档、商店数据库、世界以及本机凭据由各自环境管理。

如果需要给下一位开发者交接一半做完的功能，提交说明可写明已改的入口、还差的步骤，以及已验证的范围。这样在另一台电脑打开仓库时，可以从提交和文档恢复工作。

当前 0.9.0 是开发检查点，不是正式 Release。全职业状态、光环与实体特效续开发在 `codex/continue-20261124`；PR 合入前，新电脑执行 `git fetch origin` 和 `git switch --track origin/codex/continue-20261124`。已有本地分支时用 `git switch codex/continue-20261124` 后 `git pull --ff-only`，并核对本地/远端 SHA。继续前读[最新状态阶段交接](handoff-status-v2.zh-CN.md)；[此前交接](handoff-0.9.0.zh-CN.md)保留历史实服、权限和网页记录。试玩快照是日常体验存档，不是自动回归环境。

## 工具与依赖

| 需要什么 | 用于什么 |
| --- | --- |
| JDK 21，含 `javac` | 编译三个插件；`JAVA_HOME` 指向 JDK 安装目录，终端的 `java`、`javac` 和 Maven 应使用同一版本。 |
| Maven Wrapper | 仓库自带 `mvnw` 和 `mvnw.cmd`。首次执行会下载并校验 Maven 3.9.9，随后缓存到当前用户的 Maven 目录。 |
| Python 3.9 或更高 | 从已提交的 PNG、JSON 和 Markdown 生成两个 ZIP、同步编辑器、生成技能手册与发行目录。常规打包使用标准库。 |
| Pillow、1.21.4 原版客户端 JAR | 只有从原版材质**重新绘制**技能 PNG 时需要。看现有图标、使用编辑器、构建发行包都可直接使用仓库内的 PNG。[美术取材与绘制命令](../art/README.md) |

macOS 或 Linux 在仓库根目录运行。macOS 同时安装多个 JDK 时可用 `export JAVA_HOME="$(/usr/libexec/java_home -v 21)"` 选择 21。Windows 可安装对应架构的 JDK 21，在用户环境变量里将 `JAVA_HOME` 设为该 JDK 根目录、将 `%JAVA_HOME%\bin` 加入 `Path`，重开终端后再检查。[JDK 21 下载](https://adoptium.net/temurin/releases/?version=21) · [Python 下载](https://www.python.org/downloads/) · [GitHub CLI 安装](https://cli.github.com/)

```sh
java -version
javac -version
python3 --version
./mvnw -v
```

Windows PowerShell 使用以下命令。若系统的 Python 启动器命名为 `python`，用 `python` 替换各处的 `py -3`。首次构建需要能够通过 HTTPS 访问 Maven Central 和 Paper 的 Maven 仓库。仓库的换行规则统一了数据包与资源包内文本，Windows 克隆使用仓库自带的规则即可。

```powershell
java -version
javac -version
py -3 --version
.\mvnw.cmd -v
```

Maven 的 `-v` 输出应为 Maven 3.9.9、Java 21。Paper API 使用父 POM 指定的 `io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT`，由 PaperMC 仓库提供。时装模块编译依赖 `net.dmulloy2:ProtocolLib:5.4.0`，可从 Maven Central 获取。首次编译需要联网；通过 Maven 镜像代理的环境需能解析 Paper 的快照。开服时，时装插件还需要完整的 ProtocolLib 5.4.0 服务端插件。Fabled 是运行时可选桥接，源码编译所需的依赖已声明在 POM 中。[父 POM](../pom.xml) · [时装 POM](../mob-wardrobe/pom.xml) · [Wrapper 配置](../.mvn/wrapper/maven-wrapper.properties) · [ProtocolLib 服务端发行页](https://github.com/dmulloy2/ProtocolLib/releases/tag/5.4.0)

## 按改动范围构建

在仓库根目录执行。命令中的 `-pl` 选择模块，`-am` 同时构建它需要的本仓库模块。只验证 Java 编译时用 `compile`，需要 JAR 时改用 `package`。下面都跳过单测。

| 本次改动 | macOS / Linux 示例 |
| --- | --- |
| 商店 Java | `./mvnw -pl mob-shop -am -Dmaven.test.skip=true compile` |
| 时装 Java | `./mvnw -pl mob-wardrobe -am -Dmaven.test.skip=true compile` |
| 核心战斗 Java | `./mvnw -pl mob-core -am -Dmaven.test.skip=true compile`。核心编译依赖商店和时装的公开类，Maven 会带上这两个模块。 |
| 只改原版函数或方块标签 | `python3 tools/build_datapack.py`，输出到根目录 `target/`。 |
| 只改普通说明文档 | 直接预览 Markdown。改职业配置/技能描述后运行 `python3 tools/build_roster_guide.py`；总手册直接来自配置，不再拼接历史专题。 |

例如，Windows PowerShell 定向产出商店 JAR 用 `.\mvnw.cmd -pl mob-shop -am "-Dmaven.test.skip=true" package`。模块的 JAR 位于对应目录的 `target/`。空目录首次构建使用在线命令；`-o` 只适合本机已有所有依赖和插件的 Maven 缓存。

### 修改选职与权限时

登录恢复入口在 `MobCorePlugin.restore`，OP 状态变化与技能输入门禁在 `SkillItems.checkPermissionChanges`，名册菜单权限快照在 `HeroSelection`。接入商店时用 `MobShopPlugin#getPermittedEquippedProfession(Player)` 恢复职业，它会重新检查资格；`getEquippedProfession(UUID)` 只返回保存值，不能作为当前权限证明。独立模式的 `assigned`、`starter`、`trial` 来源和旧版迁移必须与玩家 PDC、插件目录一起验证。卸职皮肤清理通过职业 ID 定向执行，不应无条件清掉玩家的独立工坊外观。

编译可按核心模块定向 `package`。只有服主明确接受 EULA 并决定启动临时服后，再执行[权限与快捷栏回归](handoff-0.9.0.zh-CN.md#新增权限与快捷栏回归)的 `shop` 和 `standalone` 两种模式；使用新的测试账号和空白世界，不对随库 `playtest/saves/` 执行脚本。记录实际跑过的模式、产物校验和、服务器输出与未覆盖场景。编译和离线检查通过不等于 Minecraft 图形显示、多人负载或真实服务端事件顺序已验收。

## 修改内置职业后交付

例如调整僵尸固定伤害，从 `professions.json` 的相应技能开始，同时更新技能描述，再生成数值手册。编辑器导出 JSON 后，对照差异保存到源文件；打包时同一目录进入插件、数据包和 HTML。新增技能需补相同职业/技能 ID 的 32×32 PNG、公共实体特效绑定与说明。当前四份专题是历史设计，不是总手册生成输入。[职业源配置](../mob-core/src/main/resources/professions.json) · [状态与光环作者指南](status-effects.zh-CN.md) · [配置契约](../mob-core/CONTRACT.md) · [数据包扩展](datapack.md)

新增状态必须同时维护解析、实际动作/结算、受术者呈现、网页字段与沙盘，不能只有一个 Buff 名字。机关命中状态由数据包标签、`ArenaObjects` 和 `tools/object_status_rules.py` 共同约束。公共网格/动画的源在 `cast-models.json`、`tools/cast_motifs.py` 与 `tools/cast_model_art.py`，同步器把同源素材写进 HTML。`tools/roster_status_v2.py` 仅是有意重建本轮默认职业的作者配方，会替换技能字段，不要在日常构建或管理员目录上运行。

发行用的构建顺序如下。每步成功后再进入下一步。用下面的步骤可在开发机完成编译和静态产物核对，无需启动服务器。

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
python3 tools/build_roster_guide.py
./mvnw -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref codex/continue-20261124
python3 tools/build_release.py --source-ref codex/continue-20261124 --check
```

```powershell
py -3 tools/build_datapack.py
py -3 tools/build_skill_pack.py
py -3 tools/sync-editor-icons.py
py -3 tools/build_roster_guide.py
.\mvnw.cmd -pl mob-core -am "-Dmaven.test.skip=true" package
py -3 tools/build_release.py --source-ref codex/continue-20261124
py -3 tools/build_release.py --source-ref codex/continue-20261124 --check
```

| 构建结果 | 如何交接 |
| --- | --- |
| 两个独立 ZIP | 根目录 `target/MobArena-Gameplay-1.21.4.zip` 是服务器玩法包，`target/MobArena-SkillIcons-1.21.4.zip` 是客户端材质包。资源包脚本会打印当前 ZIP 的 SHA-1。 |
| 编辑器、技能索引、总手册 | `editor.html` 与 `skill-icons.txt` 在核心 resources，`docs/roster-guide.md` 直接从当前职业配置生成。输入改动与已跟踪生成文件一同提交。 |
| 三个插件 JAR | 各模块的 `target/MobCore-0.9.0.jar`、`target/MobShop-0.9.0.jar`、`target/MobWardrobe-0.9.0.jar`。 |
| 完整发行目录 | `target/release-0.9.0/` 含安装 ZIP、独立附件、文档与 `SHA256SUMS.txt`。各级 `target/` 均由 Git 忽略；换机后可重建，也可以下载对应标签的 Release。 |

新增或重命名技能时若出现 `Texture/catalog mismatch`，检查 `skill-pack/assets/mobarena/textures/item/skill/<职业ID>/<技能ID>.png` 的文件名及尺寸。出现 `Stale ... resource` 时，检查是否先同步编辑器、再执行 Maven `package`。如果总手册的技能名称或数量不符，对照当前 `professions.json` 中所属职业的技能列表、槽位与变招，再重新生成手册；不要以历史专题覆盖新配置。[资源包生成器](../tools/build_skill_pack.py) · [总手册生成器](../tools/build_roster_guide.py) · [发行包校验](../tools/build_release.py)

开发分支没有正式标签时，用 `python3 tools/build_release.py --source-ref codex/continue-20261124` 生成候选包，并用相同参数加 `--check` 核对。包内没随附的源码链接会指向这个开发分支，而不是不存在的 `v0.9.0`；需要固定证据可换成实际完整提交 SHA。该命令不创建 GitHub Release，也不上传或部署。换机所需的三个 JAR 与两个 ZIP 在 `playtest/bundle/` 随 Git 保存，更新时对照源码 target 产物、重算 `SHA256SUMS.txt`，不要修改世界快照。

## 发布新版本

1. 在开发分支完成更改。若更新插件版本，同步根 POM、三个模块的父版本和各自 `plugin.yml`。同步本次发布适用的说明、手册版本和安装示例；新一代职业目录或商店初始商品改动还需要相应的升级逻辑。历史迁移的版本号代表已有玩家的安装状态，应保留原含义。
2. 按上述顺序打包。发行脚本校验 JAR 的版本和内置资源、数据包条目、技能图标、手册和安装 ZIP。已有构建输入时，使用相同 `--source-ref` 并加 `--check` 可在内存中重做这些核对。提交已跟踪的改动，确认目标提交已推送到 GitHub。
3. 在 GitHub 的 **Releases → Draft a new release** 创建本次的新版本标签，目标选刚推送的提交。将本次 `target/release-版本/` 内的文件连同 `SHA256SUMS.txt` 上传，填写改动、安装和迁移说明，再发布。日常文档或开发分支同步只需 Git 提交和推送。
4. 如需核对另一台机器的下载，在 Linux 的附件目录执行 `sha256sum -c SHA256SUMS.txt`，macOS 用 `shasum -a 256 -c SHA256SUMS.txt`。Windows 可执行 `Get-FileHash .\MobArena-0.9.0.zip -Algorithm SHA256`，将输出与同版本清单对应行核对。客户端分发使用资源包脚本给出的 SHA-1。
5. 服主从同一版本的安装包部署 JAR、数据包和客户端材质包，步骤见[服主操作手册](operations.zh-CN.md)。

要复现已发布的玩法，检出相应版本标签可得到当时的源码，例如 `git switch --detach v0.8.0`。需要直接使用当时的二进制时，选取该标签下附带校验和的发行附件。Paper API 采用快照坐标，Maven 打出的 JAR 也可能含构建时间，同一份源码在不同机器上重新打包不保证所有 JAR 的 SHA-256 与历史发行件相同。
