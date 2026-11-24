# 跨电脑开发与构建

从一台空电脑或新会话接手时，在独立目录克隆对应私有 GitHub 仓库，再从最新 `main` 建功能分支，不复用其他项目的通用工作区。仓库含纯 Java 战斗 API/Engine、Paper 插件、职业目录、数据包、像素材质、离线编辑器和构建工具。本轮目标是 **Paper / Minecraft Java 原版客户端 1.21.11、JDK 21**，实现已通过 PR #1 合入 `main`。先读[当前进度](progress.zh-CN.md)、[本轮交接](handoff-basic-v3.zh-CN.md)与[固定依赖准备](dependencies-1.21.11.zh-CN.md)。[离线编辑器](../mob-core/src/main/resources/editor.html)仍为冻结的历史预览，不证明新版游戏效果。

## 第一台或新电脑

1. 安装 Git。使用 HTTPS 的话，可安装 GitHub CLI，在本机单独完成下面的登录。已有可访问该私库的 Git 凭据或 SSH 密钥时，直接克隆即可。
2. 在希望保存项目的父目录执行下面的命令。网页登录时选择有此仓库权限的 GitHub 账号；`gh auth setup-git` 会为 Git 配置凭据助手。
3. 在 IDE 中打开克隆目录根部的 `pom.xml` 作为 Maven 多模块项目。Project SDK 和 Maven Runner 都选 JDK 21。

```sh
gh auth login --hostname github.com --git-protocol https --web
gh auth setup-git
git clone https://github.com/SmileSlight/minecraft-mob-arena.git
cd minecraft-mob-arena
git switch main
git status --short --branch
git log -1 --oneline
git rev-parse HEAD origin/main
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

本轮 0.9.0 是架构迁移候选版，已通过 [PR #1](https://github.com/SmileSlight/minecraft-mob-arena/pull/1)合入 `main`。已有克隆时执行 `git switch main` 后 `git pull --ff-only`，核对本地/远端 SHA，再从主线建立本次功能分支。[当前进度](progress.zh-CN.md)列出源码基线、产物和待办；[状态阶段](handoff-status-v2.zh-CN.md)与[此前交接](handoff-0.9.0.zh-CN.md)保留历史验证。`playtest/bundle/`、试玩世界和旧 `target/release-0.9.0/` 均为旧 1.21.4 检查点。

## 工具与依赖

| 需要什么 | 用于什么 |
| --- | --- |
| JDK 21，含 `javac` | 编译四个插件及两个纯模块；`JAVA_HOME` 指向 JDK 安装目录，终端、IDE 和 Maven 使用同一版本。 |
| Maven Wrapper | 仓库自带 `mvnw` 和 `mvnw.cmd`。首次执行会下载并校验 Maven 3.9.9，随后缓存到当前用户的 Maven 目录。 |
| Python 3.9 或更高 | 从已提交 PNG/JSON 生成两个包、职业手册与候选发行目录，常规打包使用标准库。本轮不运行编辑器或图片同步。 |
| 官方 1.21.11 客户端 JAR 与资源索引 29 JSON | 可选的原版模型/材质/字体引用校验，不启动 Minecraft。[包迁移与命令](pack-1.21.11-migration.zh-CN.md) |
| Pillow、原美术使用的 1.21.4 客户端 JAR | 只有有意重新绘制旧取材 PNG 才需要；1.21.4 是来源记录，不是当前运行目标。本轮美术/HTML 冻结，日常构建直接使用已提交 PNG。[美术来源](../art/README.md) |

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

Maven `-v` 应为 Maven 3.9.9、Java 21。父 POM 使用 `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT` 和固定 `net.dmulloy2:ProtocolLib:5.5.0-dev-20261124`。ProtocolLib 这个坐标不是 Central 发行件：先按[依赖页](dependencies-1.21.11.zh-CN.md)下载、比对 SHA-256、安装指定 JAR/POM 到 Maven 本地缓存，再编译；不得把任意 `5.5.0-SNAPSHOT` 当作同一文件。Paper SNAPSHOT 在线可能更新，需要保留本轮 API 固定件时加 `-nsu`。

运行链路为 ProtocolLib -> MobPlatform -> MobCore / MobWardrobe；MobShop 可独立运行，Core 的商店/工坊/Fabled 桥接可选。纯 API/Engine 不依赖 Bukkit 或 ProtocolLib，由 MobPlatform shade 一份供依赖插件共享，不将两个纯模块 JAR另装进 `plugins/` 或重复 shade 到 Core/工坊。独立核心仍需要 MobPlatform 和指定 ProtocolLib。[父 POM](../pom.xml) · [平台 POM](../mob-platform-paper/pom.xml) · [核心 POM](../mob-core/pom.xml) · [Wrapper 配置](../.mvn/wrapper/maven-wrapper.properties)

## 按改动范围构建

在仓库根目录执行。命令中的 `-pl` 选择模块，`-am` 同时构建它需要的本仓库模块。只验证 Java 编译时用 `compile`，需要 JAR 时改用 `package`。下面都跳过单测。

| 本次改动 | macOS / Linux 示例 |
| --- | --- |
| 纯战斗 API/Engine | `./mvnw -nsu -pl mob-combat-engine -am -Dmaven.test.skip=true compile`；只有 API 改动可选 `mob-combat-api`。 |
| 平台/包展示 Java | `./mvnw -nsu -pl mob-platform-paper -am -Dmaven.test.skip=true compile`，带 API/Engine。 |
| 商店 Java | `./mvnw -nsu -pl mob-shop -am -Dmaven.test.skip=true compile`。因源码引用工坊公开接口，`-am` 会带相应本仓库依赖。 |
| 时装 Java | `./mvnw -nsu -pl mob-wardrobe -am -Dmaven.test.skip=true compile`，带平台和纯模块。 |
| 核心战斗 Java | `./mvnw -nsu -pl mob-core -am -Dmaven.test.skip=true compile`。带上公开接口所需的商店/工坊/平台及纯模块，不用无范围的整个 reactor 命令。 |
| 只改原版函数或方块标签 | `python3 tools/build_datapack.py`，输出到根目录 `target/`。 |
| 只校验两个包 | `python3 tools/build_datapack.py --check` 和 `python3 tools/build_skill_pack.py --check`，不写 ZIP/索引。原版资源额外校验参数见包迁移文档。 |
| 只改普通说明文档 | 直接预览 Markdown。改职业配置/技能描述后运行 `python3 tools/build_roster_guide.py`；总手册直接来自配置，不再拼接历史专题。 |

例如，Windows PowerShell 定向产出商店 JAR 用 `.\mvnw.cmd -nsu -pl mob-shop -am "-Dmaven.test.skip=true" package`。JAR 位于各模块 `target/`。首次需要联网准备依赖；`-o` 仅适合所有传递依赖与 Maven 插件已缓存的机器。日常不运行单测；明确授权的定向 fixture 验证另行记录，不能把它们写成真服加载或客户端结果。

新增周期任务通过 `MobPlatformPlugin.require(...)` / `PaperCombatLoop` 注册共享 tick phase 和 scope。新增纯规则先放 API/Engine，Paper 适配负责原生事件与服务器资源；`NATIVE_OBSERVED` 不重复扣 HP。当前 `SkillEngine`、`ArenaObjects`、Arrow/Snowball 和名册成长仍有旧实现，通用虚拟弹体、`SkillPipeline` 或晋阶事务不能仅因类存在就宣布已接入。[架构与迁移边界](architecture.zh-CN.md)

### 修改选职与权限时

登录恢复入口在 `MobCorePlugin.restore`，OP 状态变化与技能输入门禁在 `SkillItems.checkPermissionChanges`，名册菜单权限快照在 `HeroSelection`。接入商店时用 `MobShopPlugin#getPermittedEquippedProfession(Player)` 恢复职业，它会重新检查资格；`getEquippedProfession(UUID)` 只返回保存值，不能作为当前权限证明。独立模式的 `assigned`、`starter`、`trial` 来源和旧版迁移必须与玩家 PDC、插件目录一起验证。卸职皮肤清理通过职业 ID 定向执行，不应无条件清掉玩家的独立工坊外观。

编译可按核心模块定向 `package`。只有服主明确接受 EULA 并决定启动临时服后，再执行[权限与快捷栏回归](handoff-0.9.0.zh-CN.md#新增权限与快捷栏回归)的 `shop` 和 `standalone` 两种模式；使用新的测试账号和空白世界，不对随库 `playtest/saves/` 执行脚本。记录实际跑过的模式、产物校验和、服务器输出与未覆盖场景。编译和离线检查通过不等于 Minecraft 图形显示、多人负载或真实服务端事件顺序已验收。

## 修改内置职业后交付

例如调整僵尸固定伤害，从 `professions.json` 技能字段开始，同时更新说明并生成数值手册。编辑器导出 JSON 后，对照差异保存到源文件；插件和数据包使用源目录。本轮 HTML/预览图片冻结，不自动同步进网页；编辑器「导出数据包」仍为旧 1.21.4 格式，应优先导出 JSON，或显式迁移包元数据后另检。新增技能通常需同 ID 的 32×32 PNG、三维绑定与说明，但美术和网页扩展须另行安排。历史专题不是总手册输入。[职业源配置](../mob-core/src/main/resources/professions.json) · [状态指南](status-effects.zh-CN.md) · [包迁移](pack-1.21.11-migration.zh-CN.md)

新增状态必须维护解析、真实结算、受术者呈现和文档，不能只有一个 Buff 名字；网页字段/沙盘是否同步须单独说明。机关状态由数据包标签、真实 `ArenaObjects` 与 `tools/object_status_rules.py` 共同约束。网格/动画源为 `cast-models.json`、`tools/cast_motifs.py` 与 `tools/cast_model_art.py`，本轮不运行其 HTML 同步器。`tools/roster_status_v2.py` 是有意重建默认职业的作者配方，会替换技能字段，不在日常构建或管理员目录上运行。

### 修改普攻与按住输入

`weapon` 支持近战/通用远程、弹体种类、速度、伤害分类和强化弹体。[字段契约](../mob-core/CONTRACT.md#武器与普通攻击)以 `Model`、`CatalogReader` 和 `CombatState` 为准，旧 mode=`arrow` 保留为兼容别名。默认所有职业右键普攻，按住按有效 ATTACK_SPEED 的 tick 周期循环；非箭弹体由安全 Snowball 承载模型，禁止为了外观直接换成会爆炸或点火的原生火球。

`SkillItems` 持有原版持续使用与输入生命周期：直接选技能下一 tick 尝试施法；在第 1 格持右键切格进入私有瞄准，松开施法，回 1 撤销范围与待释放请求。Ctrl+选格优先升级。固定第 1–5 格底层统一 PAPER，用原版 ItemModel 选择器显示 3D 武器，避免原版弓/弩动作接管输入；刷新时只转换固定武器/技能卡，不改暂存原物。

`SkillItems` 构造时直接注册 `RightUsePackets`，后者通过 ProtocolLib `PacketAdapter.optionSync` 主线程监听 `BLOCK_DIG` 的 `RELEASE_USE_ITEM`，覆盖切格停止使用到下一 tick 重绑之间的松手间隙。监听器拒绝在非主线程执行业务逻辑；Paper `PlayerStopUsingItemEvent` 为去重的后备入口。已取消的松手包只停持住并撤销自己的瞄准/待释放请求，不施法。关闭核心时移除包监听器。[释放包入口](../mob-core/src/main/java/dev/mobarena/core/RightUsePackets.java)

`NoSlowUse` 使用 Paper 正式 `DataComponentTypes.USE_EFFECTS` / `UseEffects`：使用移动倍率 1、允许疾跑、关闭使用振动；长时 Consumable 只追踪输入。失败移除 Consumable 并拒绝输入，不退回减速方案，也不使用高倍率移动属性补偿。协议门禁拒绝旧、未知和快照协议；未来稳定版本仍须独立验收。[最低版本与依赖](dependencies-1.21.11.zh-CN.md)

原版组件和包监听不提供客户端 Mod 的全局鼠标或屏幕状态。`InventoryOpenEvent` 可清理服务端菜单，不宣称能全局识别 E 背包/聊天。职业和 Buff 减速、饥饿规则仍存在，不把 HTML mouseup 或源码组件字段当成 1.21.11 真客户端验收。

六帧普通/强化模型来自 `tools/weapon_art.py` 与 `art/weapon-animation-profiles.json`，服务端按 `sampleOffset=.5` 采样。每轮攻速和强化系列锁存，高攻速跳帧；旧四状态别名仍有效。既有浏览器使用同源采样，但本轮不重建 HTML、模型素材或图片；游戏包格式升级与旧素材 provenance 分开记录。旧 `docs/images/hero-weapons.png` 是历史图。[美术契约](basic-attack-art-v3.zh-CN.md)

迁移用 `roster-0.9.0-basic-v3.applied`、`migrations/basic-weapons-090.json`，只更新除名称外仍匹配旧默认的整份武器配置，保留改名和自定义规则。射程仅在旧武器与旧值均匹配时更新；技能、解锁与成长不重写，删掉的英雄不恢复。备份与例子分别是 `professions.before-0.9.0-basic-v3.json`、`examples/professions-0.9.0-basic-v3.json`。不要删除标记逼迫迁移，也不要修改试玩世界进行破坏性回归。

候选发行顺序如下，先完成固定依赖安装。每步成功后再进入下一步；不运行 `tools/sync-editor-icons.py` 或图片同步，不接受 EULA、不启动 Paper。包检查的细节和 `--client-jar` / `--asset-index` 参数见[包迁移](pack-1.21.11-migration.zh-CN.md)。

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/build_roster_guide.py
./mvnw -nsu -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref main --export-playtest
python3 tools/build_release.py --source-ref main --check --export-playtest
```

`--export-playtest` 将七个生成件导出到 `playtest/bundle-paper-1.21.11/`；再用同一参数组合加 `--check` 逐字节核对现有导出件。该目录跟踪四个 JAR、两份包、完整安装 ZIP、目标/依赖 manifest 和校验清单。新电脑仅核对下载时，在该目录执行 `shasum -a 256 -c SHA256SUMS.txt`，无需先准备 Maven 编译输出。[候选包说明](../playtest/bundle-paper-1.21.11/README.md)

```powershell
py -3 tools/build_datapack.py
py -3 tools/build_skill_pack.py
py -3 tools/build_roster_guide.py
.\mvnw.cmd -nsu -pl mob-core -am "-Dmaven.test.skip=true" package
py -3 tools/build_release.py --source-ref main --export-playtest
py -3 tools/build_release.py --source-ref main --check --export-playtest
```

| 构建结果 | 如何交接 |
| --- | --- |
| 两个独立 ZIP | `target/MobArena-Gameplay-1.21.11.zip` 为服务器包，`target/MobArena-SkillIcons-1.21.11.zip` 为客户端包。资源包脚本打印当前 SHA-1。 |
| 技能索引、总手册与冻结 HTML | `skill-icons.txt` 等索引在核心 resources，`docs/roster-guide.md` 从配置生成；本轮不更新 `editor.html` 的内嵌素材/例子或 `docs/images/`。 |
| 四个插件 JAR | 各模块 `target/MobPlatform-0.9.0.jar`、`MobCore-0.9.0.jar`、`MobShop-0.9.0.jar`、`MobWardrobe-0.9.0.jar`。API/Engine 已打入 Platform，无须独立安装。 |
| 新候选发行目录 | `target/release-0.9.0-paper-1.21.11/` 含 `MobArena-0.9.0-paper-1.21.11.zip`、独立附件、文档与 `SHA256SUMS.txt`。`target/` 由 Git 忽略；换机可重建，或使用与实际提交绑定的附件。旧 `target/release-0.9.0/` 不再表示新版。 |
| 随库交接产物 | `playtest/bundle-paper-1.21.11/` 跟踪完整安装 ZIP、四插件、两个包和校验清单，直接随 `main` 克隆。 |

若出现 `Texture/catalog mismatch`，检查 `skill-pack/assets/mobarena/textures/item/skill/<职业ID>/<技能ID>.png` 的名称和尺寸。出现 `Stale ... resource` 时核对当前源文件、生成索引和 JAR 是否来自同次定向打包；不要为消除错误擅自运行冻结的 HTML 同步器。总手册不符则对照当前配置的槽位/变招重新生成，不以历史专题覆盖新配置。[资源包生成器](../tools/build_skill_pack.py) · [总手册生成器](../tools/build_roster_guide.py) · [发行校验](../tools/build_release.py)

无正式标签时，用 `python3 tools/build_release.py --source-ref main --export-playtest` 生成候选包，并以相同参数加 `--check` 核对；固定复现用实际完整提交 SHA。源码链接指向 `main` 或指定提交。历史 `playtest/bundle/` 内三个插件和旧 ZIP 保留原版本；跨机源码交接与服务器存档迁移分开管理。[服主恢复](operations.zh-CN.md#六升级备份与跨电脑恢复)

## 发布新版本

1. 在开发分支完成更改。若更新插件版本，同步根 POM、六个模块的父版本、四个插件的 `plugin.yml` 和当前说明。职业目录/商店默认商品改变还需保留自改内容的迁移；历史迁移号与旧文档保留原含义。本轮版本仍为 0.9.0，用 Paper 目标后缀区分候选包。
2. 按上述顺序打包。发行脚本校验 JAR 的版本和内置资源、数据包条目、技能图标、手册和安装 ZIP。已有构建输入时，使用相同 `--source-ref` 并加 `--check` 可在内存中重做这些核对。提交已跟踪的改动，确认目标提交已推送到 GitHub。
3. 只有明确要求正式发布时，才在 GitHub 创建新标签和 Release，目标选实际推送的提交，上传对应候选目录文件与 `SHA256SUMS.txt`，注明运行验证边界。日常开发同步只提交和推送分支，不因产物编译成功自动宣称可正式部署。
4. 如需核对另一台机器的下载，Linux 执行 `sha256sum -c SHA256SUMS.txt`，macOS 用 `shasum -a 256 -c SHA256SUMS.txt`。Windows 执行 `Get-FileHash .\MobArena-0.9.0-paper-1.21.11.zip -Algorithm SHA256`，与同版清单对应行核对；客户端分发使用最终 ZIP 的 SHA-1。ProtocolLib 另按依赖页校验固定件。
5. 服主从同一版本的安装包部署 JAR、数据包和客户端材质包，步骤见[服主操作手册](operations.zh-CN.md)。

要复现已发布的玩法，检出相应版本标签可得到当时的源码，例如 `git switch --detach v0.8.0`。需要直接使用当时的二进制时，选取该标签下附带校验和的发行附件。Paper API 采用快照坐标，Maven 打出的 JAR 也可能含构建时间，同一份源码在不同机器上重新打包不保证所有 JAR 的 SHA-256 与历史发行件相同。
