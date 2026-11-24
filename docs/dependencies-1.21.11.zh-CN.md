# Minecraft 1.21.11 依赖与跨电脑准备

本页对应已合入 `main` 的原版右键持续输入方案，核对日期为 **2026-11-24**。它记录编译依赖、上游来源及下载校验，不代表已启动真实 Paper 服务器或验收客户端手感。[当前进度](progress.zh-CN.md)列出源码基线与接续工作。旧版 1.21.4 文档与 ProtocolLib 5.4.0 的历史验证不能用于本轮方案。

## 最低版本与选择原因

| 项目 | 本轮要求 | 说明 |
| --- | --- | --- |
| Minecraft Java 原版客户端 | **1.21.11** 起 | `minecraft:use_effects` 的最低稳定版本；协议 774。旧版本、未知协议与快照协议不进入职业右键输入。 |
| Paper 服务器/API | **1.21.11** | 编译使用 `io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT`。这里的 API 时间戳不是服务器构建号。 |
| Java | **JDK 21** | 必须包含 `javac`；Java 与 Maven Runner 使用同一个 JDK。 |
| ProtocolLib | **5.5.0-SNAPSHOT 的指定开发构建** | 本地编译坐标为 `net.dmulloy2:ProtocolLib:5.5.0-dev-20261124`；该坐标不是 Maven Central 发行版。 |
| 客户端 Mod | **不需要** | 采用原版物品组件与服务器包监听，不用 Fabric 桥接，不做高倍率移动属性补偿。 |

Mojang 在 [25w41a 快照技术说明](https://www.minecraft.net/en-us/article/minecraft-snapshot-25w41a)中加入 `minecraft:use_effects`，后进入 [Java 1.21.11 稳定版](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11)。本轮固定职业物品设置如下：

```text
use_effects.speed_multiplier = 1.0
use_effects.can_sprint = true
use_effects.interact_vibrations = false
consumable.consume_seconds = 3600
consumable.animation = NONE
consumable.has_consume_particles = false
```

`speed_multiplier=1.0` 取消使用物品本身造成的移动倍率降低；`can_sprint=true` 允许使用期间开始疾跑。它们不会消除职业减速、Buff/Debuff、饥饿等其他规则。长时、无消耗动画的 `consumable` 仅用于原版开始/持续/停止使用输入，武器动画由职业资源模型驱动。设置失败时移除 `consumable` 并拒绝相应输入，不退回会减速的旧方案。

代码使用 Paper 的 `DataComponentTypes.USE_EFFECTS` / `UseEffects` 正式 API。协议门禁优先查询可选的 ViaVersion 公共 API以取得玩家实际协议；不能因为服务器是新版就把经协议转换连接的旧客户端当作新版。门禁对后续稳定协议采用最低版本策略，但后续版本仍须单独验收，不能据此宣称全部未来版本已经兼容。

## 固定依赖与上游溯源

### Paper API

官方仓库目录：

```text
https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT/
```

本次核对的实际时间戳版本为 **`1.21.11-R0.1-20260511.115010-91`**。

| 文件 | SHA-256 |
| --- | --- |
| `paper-api-1.21.11-R0.1-20260511.115010-91.jar` | `c577b181c11a8674310e56c92a91e31c010b7f04c9bd10b91c3be18374401070` |
| `paper-api-1.21.11-R0.1-20260511.115010-91.pom` | `cc6f86c850e5199decac1364fc6110f32c4fe7df31a68700438eeaaa190b38ae` |

下载文件的 SHA-256 与各自官方 `.sha256` 响应相同。JAR 的 `UseEffects`、`UseEffects.Builder` 与 `Consumable` 签名已经通过 `javap` 核对；原始 POM 一起安装，保留官方传递依赖声明。POM 中的 Adventure 4.26.1 等依赖已在本机完成解析缓存。

### ProtocolLib

| 项目 | 固定值 |
| --- | --- |
| 官方下载 | [ProtocolLib-Spigot.jar](https://github.com/dmulloy2/ProtocolLib/releases/download/dev-build/ProtocolLib-Spigot.jar) |
| Release 资产 ID | `785495754` |
| 资产更新时间 | `2026-11-24T03:10:59Z` |
| JAR SHA-256 | `89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b` |
| JAR 内 `plugin.yml` | `version: 5.5.0-SNAPSHOT`，`api-version: "1.13"`，`load: STARTUP` |
| 官方 Actions 构建 | [45317532642](https://github.com/dmulloy2/ProtocolLib/actions/runs/45317532642) |
| 构建源码 SHA | `2b5acc16613f37ed154473576e3db2250408f4ef` |
| Actions 产物 ID / 名称 | `14886985339` / `ProtocolLib` |
| Actions ZIP SHA-256 | `47b61519527f12b33b8c29d035e70cf9bbc321d61f7757ab59eb1c075b7bf690` |

`dev-build` 是可替换资产的开发发布，而不是不可变稳定标签。本次该标签仍指向旧提交 `1aeb002afe298dc3f9e65da46059625fd5336d89`，**不能拿标签提交冒充上述 JAR 的源码提交**。构建溯源使用 Actions 的 `head_sha`、产物元数据，以及对应 SHA 下的 `.github/workflows/dev-build.yml`：工作流检出该提交，执行 `COMMIT_SHA=${github.sha} ./gradlew build shadowJar`，上传两个 JAR 后再用 `gh release upload --clobber` 更新开发资产。

Release JAR 的校验和与 GitHub 资产的官方 digest 相同。已经核对该 JAR 的 Mojang-mappings Manifest 及 `PlayerDigType.STAB`、`RELEASE_USE_ITEM`、`CHANGE_DESTROY_DIRECTION` 枚举。Actions ZIP 已完整下载，其 SHA-256 与官方产物 digest 相同；`unzip -t` 核对两个 JAR 均无压缩数据错误。ZIP 内 `ProtocolLib-Spigot.jar` 的 SHA-256 与上述 Release JAR 相同，且 `cmp` 逐字节比对相同，构建元数据与二进制来源均已核对。

**不要用 ProtocolLib 5.4.0 替代这个固定件，也不要把任意同名 `5.5.0-SNAPSHOT` 当作相同二进制。** 上游替换开发资产后，下面的校验必须失败；应重新审查新构建并显式更新坐标与清单，而不是静默修改期望校验和或覆盖旧缓存。

## 新电脑下载与 Maven 缓存

在仓库根目录执行。先确认 `java -version`、`javac -version` 和 `./mvnw -v` 均使用 Java 21。本页只下载/安装依赖，不调用整个 reactor 的编译。

### macOS / Linux

以下命令下载到临时目录，再核对三个固定校验和；`set -e` 保证任意下载或校验失败都不会执行安装。

```sh
set -eu
DEPS="$(mktemp -d)"
PAPER_BASE="https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT"
PAPER_FILE="paper-api-1.21.11-R0.1-20260511.115010-91"

curl --fail --location --retry 2 --output "$DEPS/$PAPER_FILE.jar" "$PAPER_BASE/$PAPER_FILE.jar"
curl --fail --location --retry 2 --output "$DEPS/$PAPER_FILE.pom" "$PAPER_BASE/$PAPER_FILE.pom"
curl --fail --location --retry 2 --output "$DEPS/ProtocolLib-Spigot.jar" \
  "https://github.com/dmulloy2/ProtocolLib/releases/download/dev-build/ProtocolLib-Spigot.jar"

printf '%s  %s\n' \
  c577b181c11a8674310e56c92a91e31c010b7f04c9bd10b91c3be18374401070 "$DEPS/$PAPER_FILE.jar" \
  cc6f86c850e5199decac1364fc6110f32c4fe7df31a68700438eeaaa190b38ae "$DEPS/$PAPER_FILE.pom" \
  89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b "$DEPS/ProtocolLib-Spigot.jar" \
  | shasum -a 256 -c -

./mvnw org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file \
  -Dfile="$DEPS/$PAPER_FILE.jar" -DpomFile="$DEPS/$PAPER_FILE.pom" \
  -DgroupId=io.papermc.paper -DartifactId=paper-api \
  -Dversion=1.21.11-R0.1-SNAPSHOT -Dpackaging=jar -DgeneratePom=false

./mvnw org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file \
  -Dfile="$DEPS/ProtocolLib-Spigot.jar" \
  -DgroupId=net.dmulloy2 -DartifactId=ProtocolLib \
  -Dversion=5.5.0-dev-20261124 -Dpackaging=jar -DgeneratePom=true
```

Linux 若没有 `shasum`，可把校验行改成 `sha256sum -c -`。不要跳过校验；Maven 本地缓存默认位于 `~/.m2/repository/`。ProtocolLib 将安装为：

```text
~/.m2/repository/net/dmulloy2/ProtocolLib/5.5.0-dev-20261124/ProtocolLib-5.5.0-dev-20261124.jar
```

### Windows PowerShell

使用 `curl.exe` 避免旧 PowerShell 把 `curl` 解析成其他命令。每次外部程序失败都显式抛错；下载后用 `Get-FileHash` 校验，再执行 Wrapper。

```powershell
$ErrorActionPreference = 'Stop'
$deps = Join-Path ([System.IO.Path]::GetTempPath()) ([guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $deps | Out-Null
$paperBase = 'https://repo.papermc.io/repository/maven-public/io/papermc/paper/paper-api/1.21.11-R0.1-SNAPSHOT'
$paperFile = 'paper-api-1.21.11-R0.1-20260511.115010-91'

curl.exe --fail --location --retry 2 --output "$deps/$paperFile.jar" "$paperBase/$paperFile.jar"
if ($LASTEXITCODE -ne 0) { throw 'Paper JAR download failed' }
curl.exe --fail --location --retry 2 --output "$deps/$paperFile.pom" "$paperBase/$paperFile.pom"
if ($LASTEXITCODE -ne 0) { throw 'Paper POM download failed' }
curl.exe --fail --location --retry 2 --output "$deps/ProtocolLib-Spigot.jar" 'https://github.com/dmulloy2/ProtocolLib/releases/download/dev-build/ProtocolLib-Spigot.jar'
if ($LASTEXITCODE -ne 0) { throw 'ProtocolLib download failed' }

$hashes = @{
  "$paperFile.jar" = 'c577b181c11a8674310e56c92a91e31c010b7f04c9bd10b91c3be18374401070'
  "$paperFile.pom" = 'cc6f86c850e5199decac1364fc6110f32c4fe7df31a68700438eeaaa190b38ae'
  'ProtocolLib-Spigot.jar' = '89aa87c43b771fe0e7b469a601ee06f615394ec6aab90864555e59481a88c28b'
}
foreach ($file in $hashes.Keys) {
  $actual = (Get-FileHash (Join-Path $deps $file) -Algorithm SHA256).Hash
  if ($actual -ne $hashes[$file]) { throw "SHA-256 mismatch: $file" }
}

.\mvnw.cmd org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file "-Dfile=$deps/$paperFile.jar" "-DpomFile=$deps/$paperFile.pom" '-DgroupId=io.papermc.paper' '-DartifactId=paper-api' '-Dversion=1.21.11-R0.1-SNAPSHOT' '-Dpackaging=jar' '-DgeneratePom=false'
if ($LASTEXITCODE -ne 0) { throw 'Paper Maven installation failed' }
.\mvnw.cmd org.apache.maven.plugins:maven-install-plugin:3.1.3:install-file "-Dfile=$deps/ProtocolLib-Spigot.jar" '-DgroupId=net.dmulloy2' '-DartifactId=ProtocolLib' '-Dversion=5.5.0-dev-20261124' '-Dpackaging=jar' '-DgeneratePom=true'
if ($LASTEXITCODE -ne 0) { throw 'ProtocolLib Maven installation failed' }
```

安装后按[跨电脑开发指南](development.zh-CN.md#按改动范围构建)选择相关模块。Paper 的 canonical 坐标仍是 SNAPSHOT；在线 Maven 可能刷新快照。需要保持本页的 API 固定件时，构建加 `-nsu` 禁止快照更新，保留原 JAR/POM 和校验记录。`-o` 仅适用于全部传递依赖、Maven 插件及本仓库模块都已缓存的机器，不是首次联网构建的替代品。

开服时安装上述完整 **ProtocolLib-Spigot.jar**，不是 Paper API JAR，也不是把依赖包内容解压到核心插件。它应与本次配套 **MobPlatform**、MobCore/MobWardrobe 一起放入服务器 `plugins/`。独立核心的最小组合是 `MobPlatform + MobCore + ProtocolLib`；时装同样硬依赖 MobPlatform，MobShop 则可独立安装。服务器本体请从 Paper 官方渠道选取 1.21.11 构建；本页未锁定或测试任何 Paper 服务端构建号。

## 验证边界与接续

本次已完成三个依赖文件的下载、官方 SHA-256 对照、Maven 本地安装和 Paper API 传递依赖解析，以及 ProtocolLib Actions ZIP 与 Release JAR 的来源/逐字节核对。Java 21 定向编译了 `NoSlowUse.java` 与 `NoSlowUseTest.java`；协议策略测试 **5/5 通过，0 跳过，0 失败**。测试覆盖协议 774/后续稳定协议策略、旧协议、未知协议及快照协议拒绝。这不是整套插件编译，也不包含 Paper API 的实时物品序列化或真实网络输入。

本次没有接受 Minecraft EULA、没有创建/启动临时 Paper 服，也没有连接 Minecraft 客户端。继续验收需服主授权后另行进行：确认 1.21.11 原版客户端的持续右键无使用减速、可疾跑、按住切格/松手/取消顺序、旧客户端门禁、ProtocolLib 在目标 Paper 构建的实际加载，以及职业普通/强化循环模型。客户端 E 背包和聊天界面不是服务器全局按键事件，不应把静态组件检查等同于这些场景通过。

[最新普攻与输入交接](handoff-basic-v3.zh-CN.md) · [玩家与服主操作手册](operations.zh-CN.md) · [NoSlowUse 实现](../mob-core/src/main/java/dev/mobarena/core/NoSlowUse.java) · [释放包入口](../mob-core/src/main/java/dev/mobarena/core/RightUsePackets.java)
