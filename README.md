# 生物职业大乱斗 · 战斗核心、商店与时装工坊

适用于 **Minecraft Java 版、Paper 1.21.4、Java 21**。原版客户端即可加入。玩家用商店金币解锁职业，装备生物外观，在有掩体、地形高差与可破临时墙的地图上对战。当前开发版 0.9.0 提供 **26 个可玩职业、140 项技能**，每个职业有一个被动和四个主动，另有十个同槽变招。

**换电脑继续开发**　先读 [状态、光环与实体特效交接](docs/handoff-status-v2.zh-CN.md)；[此前 0.9.0 交接](docs/handoff-0.9.0.zh-CN.md)保留历史验证记录。续开发在 `codex/continue-20261124`，PR 合入前请检出该分支，不要只拉 `main`。本次提交保存开发进度，当前可安装的正式版是 [v0.8.0](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.8.0)。

**直接试玩开发版**　仓库带有 [Mac 和 Windows 双端启动文件、试玩服存档和使用说明](playtest/README.md)。首次开服会恢复原试玩世界与角色、商店进度，并使用随库的开发版插件和资源包。

## 施法在场上是什么样

切到任一主动技能后，右键才会释放，成功后立即回到第 1 格。瞄准时只有施法者能看见低饱和虚线，本人和对手手中看到的都是第 1 格武器。确认释放后，附近玩家能看到同一段施法动作。骷髅 Q 从胸前 1.25 格高度飞出，最远飞 8 格，去程碰到岩壁、冰墙或海晶墙会提前折回，回程再撞墙会消散。R 升起一圈骨桩和一根中央骨柱。中央 0.65 格和外环会触发伤害，中间可以站人，玩家可穿过桩体。流浪者和远古守卫者造出的临时掩体能挡人、挡弹道，到期恢复地形。

![骷髅折返骨镖与骨桩围猎，使用发行资源包中的模型和贴图绘制](docs/images/skeleton-cast-models.png)

## 全职业状态重做

26 个职业保持 140 个稳定技能 ID，按 v2 灵感重新设计。骷髅、僵尸、苦力怕仍负责入门；进阶职业围绕凝视、晶巢、声纹、原版生态、地形与光路、姿态和同槽变招展开。当前目录定义 72 项共享或职业状态，统一名称、规则、受术者周身特效与剩余时间，包含控制、伤害/恢复修正、持续伤害、免疫、标记、隐蔽和连招窗口。[重设计与反制](docs/status-roster-v2.zh-CN.md) · [实际数值手册](docs/roster-guide.md) · [状态与光环作者指南](docs/status-effects.zh-CN.md)

光环不依赖攻击或受击触发。固定地形、选地范围和随身移动区域可配置等强、线性或阶梯递减，离开立即解除或保留尾效。同名效果按来源管理，移出一个圈不会删掉另一个圈的效果。蜜蜂花圃展示线性回春/减速，熊猫仰卧展示三档随身虚弱。

114 项主动与变招都有实体美术绑定：保留骨镖与骨桩的专用动作，其余 112 项使用不同语义网格，例如凋零的三首肋骨、坚守者的口部声环、蜜蜂的蜂巢与倒刺、末影人的折门。整体动画包括翼展、旋动压缩、升起、碎裂和绽放，不只换色；网页与客户端 ZIP 共用模型和运动配置。实体轮廓是装饰，不能替代真实范围与命中。[制作配方与轮廓表](docs/cast-art-v2.zh-CN.md) · [美术入口](art/README.md#公共施法模型)

自己的增益、减益各有一条原版 BossBar，显示实际剩余时间；`/mobcore effects [页码]` 可查看完整规则，`/mobcore effects toggle` 切换个人面板。没有装备英雄的受术者也能看状态。数字生命/资源面板保留原位置。多态变猪、可战斗幻象、濒死分裂复活、矮缝碰撞箱和实心墙内钻行尚未实现，不能把灵感原文当作已完成清单。

## 在游戏里选英雄

`/mobcore selector` 领取英雄名册。右键打开，在单人界面点英雄肖像，可以查看属性成长、被动、Q/W/E/R 和变招。普通玩家可装备已解锁英雄，OP 可试用全部英雄。第 8 格晋阶徽印右键打开当前英雄的面板，可在里面升一级。OP 第 9 格右键退出，所有玩家也可以用 `/mobcore leave` 卸下英雄并取回原物品。

OP 试用不等于永久解锁。在线撤 OP 或离线撤 OP 后重登，会收回未解锁英雄和 OP 道具；已购英雄、职业成长及独立模式管理员明确分配的当前英雄保留。同英雄重选保留自定义皮肤，卸职只清该英雄关联的外观。[资格与旧版迁移](docs/operations.zh-CN.md#职业资格与-op-试用)

## 第一次接手这个仓库

开发用源码在私有仓库。新电脑先用有访问权的 GitHub 账号登录，然后克隆并检出本轮开发分支。PR 合入后才改用 `main`。以下是使用 GitHub CLI 的方式，也可以用开发指南里的 Git HTTPS 或 SSH 方式。

```sh
gh auth login
gh repo clone SmileSlight/minecraft-mob-arena
cd minecraft-mob-arena
git switch --track origin/codex/continue-20261124
git status -sb
```

| 你要做什么 | 从这里开始 |
| --- | --- |
| 在第二台电脑开发 | [开发与构建指南](docs/development.zh-CN.md)包括环境版本、Windows 与 macOS/Linux 命令、定向编译、生成发行包，以及两台电脑如何接力同一个分支。 |
| 让新开发者或编程助手接手 | 先读项目约定与设计取舍，再从一次购买和施法追到具体 Java 类。[开发交接](AGENTS.md) · [源码导读](docs/architecture.zh-CN.md) |
| 安装服务器并教玩家上手 | [玩家与服主操作手册](docs/operations.zh-CN.md)覆盖安装、购买、升级、开店、自制服装、资源包诊断和旧服迁移。 |
| 浏览技能或设计新职业 | [26 职业手册](docs/roster-guide.md)从配置生成实际技能数值。[状态重做](docs/status-roster-v2.zh-CN.md)和[状态作者指南](docs/status-effects.zh-CN.md)说明当前实现。克隆后打开[离线编辑器](mob-core/src/main/resources/editor.html)，查看同源模型、武器、状态和技能演练。原始灵感稿保留候选方案，不是实现清单。 |

开发进度通过 Git 分支和提交同步。如果还要把正在运营的服一起迁走，商店数据库、玩家存档和世界需要单独备份。[跨机恢复步骤](docs/operations.zh-CN.md#六升级备份与跨电脑恢复)

## 选择职业

| 职业 | 上手时可以试的一招 |
| --- | --- |
| 骷髅、僵尸、苦力怕 | 三个起始职业免费。骷髅用环桩标记敌人，配合折返骨镖减速。僵尸拆掉临时敌墙后给队友加盾。苦力怕满怒结壳，再用十字爆区的外缘把敌人卷回来。 |
| 末影龙、凋零、远古守卫者、坚守者 | 末影龙在晶巢栖落恢复。凋零用骨甲抵挡箭矢并可提前换盾。远古守卫者靠掩体组织激光交战。坚守者追听脚步，对手可以借羊毛安静通过。 |
| 末影人、猪灵 | 末影人等对手回头直视再瞬移背袭。猪灵用战斗钱袋开易物窗口，在强化弩箭、抗火与珍珠脱身之间选一件。 |
| 恶魂、史莱姆 | 恶魂用假弹诱导挥手，再瞄墙脚发真弹。史莱姆用墙面折射胶弹，也能铺一张双方都踩得动的弹床。 |
| 流浪者、凋零骷髅、溺尸、僵尸猪灵、蜘蛛、洞穴蜘蛛、蠹虫、蜜蜂、岩浆怪、烈焰人、守卫者、猪灵蛮兵、幻翼、铁傀儡、熊猫 | 可以从地图选职业。在水岸试溺尸，在窄门守铁傀儡，或让蜘蛛利用可攀表面制造高低差。 |

进阶职业在示例大厅购买。OP 可以调整价格和上架方式。当前玩法以[26 职业总手册](docs/roster-guide.md)和[状态重设计](docs/status-roster-v2.zh-CN.md)为准。原四份职业专题保留历史设计，不再作为当前技能数值来源；[设计背景](docs/skill-design-brief.zh-CN.md)可用于继续构思。

## 安装

| 放入服务端 `plugins/` 的文件 | 用途 |
| --- | --- |
| `MobCore-0.9.0.jar` | 属性、技能触发与效果、职业成长、配置校验与编辑器。 |
| `MobShop-0.9.0.jar` | 商店、余额、道具发放、职业和外观解锁。可以单独运行。 |
| `MobWardrobe-0.9.0.jar` | 游戏内方块建模、动画、预览和职业外观。 |
| `ProtocolLib.jar` **5.4.0** | 时装工坊的服务端依赖。请使用发行页的完整插件包。[ProtocolLib 下载](https://github.com/dmulloy2/ProtocolLib/releases/tag/5.4.0) |

将三个插件和 ProtocolLib 放进 `plugins/`，并将 **`MobArena-Gameplay-1.21.4.zip` 原样放进主世界的 `<level-name>/datapacks/`**（默认 `world/datapacks/`），然后启动服务器。

| 安装后的检查 | 在哪里操作 |
| --- | --- |
| 确认玩法包已启用 | OP 执行 `/minecraft:datapack list enabled`。若包只出现在 available 列表，执行 `/minecraft:datapack enable "file/MobArena-Gameplay-1.21.4.zip"`。 |
| 检查职业引用的函数和方块标签 | 执行 `/mobcore datapack`。更新世界包后用 `/minecraft:reload`，单独修改本地职业 JSON 时用 `/mobcore reload`。 |
| 看见像素图标、倒计时数字与新生命显示 | 向客户端分发第二份 ZIP `MobArena-SkillIcons-1.21.4.zip`。下载设置见下文。 |

玩法包采用 Java 1.21.4 的数据格式 61，客户端资源包格式为 46。商店命令见 `/mobshop help`，时装命令见 `/wardrobe help`，管理权限分别为 `mobshop.admin` 和 `mobwardrobe.admin`。[玩法数据包安装与扩展示例](docs/datapack.md)

### 从旧服升级

停服备份三个插件目录、世界数据包与玩家存档，再更新 JAR、两个包和客户端资源包 SHA-1。0.7.0 会把仍使用旧版默认经验曲线的内置职业迁至 18 级分段表，保留职业 ID、购买记录和已投入的技能点。自定义职业可以继续使用线性经验公式。

职业与技能 ID 继续关联既有解锁和成长。升级会向默认大厅补入新版职业的空缺商品，同 ID 商品使用原有价格。是否对玩家出售，仍由职业的隐藏状态、商店发布状态和货架配置决定。

状态重做有独立迁移标记 `roster-0.9.0-status-v2.applied`。仍匹配旧默认且引用的共享 Buff 未自定义的职业才会自动更新，保留名称、皮肤和隐藏状态；改过的套装留在原配置。首次改写前保存 `professions.before-0.9.0-status-v2.json`，完整新示例放在 `examples/professions-0.9.0-status-v2.json`。不要删除迁移标记来强制覆盖。隐身与潜行使用本轮配套 MobWardrobe/ProtocolLib；三个插件应停服一起更新，不支持热禁用/热插拔。

## 战斗界面与移动

生存和冒险模式下，接受资源包后，自己的生命和职业资源显示在快捷栏两侧原来的红心、饥饿条位置，可直接读取当前值和上限。附近玩家和生物头顶只显示血量比例。资源的显示独立于真实饱食度。原版经验条位置显示当前职业等级及本级升级进度。已选职的创造模式也能看到三条面板，方便 OP 测试。26 个职业的一级生命为 280–434，18 级裸生命为 565.6–898.1。

装备职业后，地面行走与疾跑使用相同的职业移速，职业加速和减速仍然生效。普攻用职业面板的 `attack_range` 计算距离，单位为格。近战量到目标碰撞箱，远程从出手位置沿准星直射，在射程末端消失，遇墙提前停止。流浪者 10.67、骷髅 9.33、猪灵 8、守卫者 7.33、烈焰人 6.67；近战从蠹虫的 2.1 格到铁傀儡和末影龙的 3.8 格。武器说明和 `/mobcore stats` 可查当前值。

## 固定职业栏与施法

| 物品栏位置 | 玩家操作 |
| --- | --- |
| **1 · 普攻武器** | 骷髅、流浪者、烈焰人、守卫者、猪灵右键发射职业箭矢，其他职业左键近战。技能操作结束后会回到此格。 |
| **2–5 · Q / W / E / R** | 切格准备，右键释放，成功后立即回到第 1 格。瞄准技能显示自己可见的虚线范围，切开可取消。 |
| **6 · 被动** | 按 E 打开背包并悬停，查看被动触发方式、效果和当前阶数。 |
| **7–9** | 普通玩家自由使用。已装备职业的 OP 第 8 格打开训练与选择面板，第 9 格退出英雄。 |

装备职业后插件会暂存原先 1–6 格的物品，卸下职业或正常停服时归还。死亡时暂存物品也遵循 `keepInventory` 规则。玩家可用 `/mobcore hotbar` 检查并恢复固定栏布局。

技能冷却时，图案切为剩余整秒的数字材质，物品数量始终为 1。就绪图标和倒计时右上都有三枚方块。主动技能首阶免费解锁，显示三个黑格；按住疾跑键（默认左 Ctrl）切到要升级的技能格，本次切格只尝试加点。随后每次投入一点，依次变成一、二、三个金格。变招继承同槽的基础技能等级，各自计算冷却。

![折返骨镖的三次升阶、三秒倒计时与就绪状态](docs/images/skill-states.png)

[查看离线编辑器的六格战斗栏演练](docs/images/hotbar.png)

## 物品栏技能图标

26 个职业共有 140 枚独立的 32 × 32 像素图标，覆盖 26 个被动、104 个基础主动和 10 个变招。每张技能卡展示当前招式、数值和施法方式。末影龙切换形态或凋零开启合唱时，相应槽位会显示当前可用招式。打开离线编辑器后点「技能图标总览」可逐个浏览。

![26 个职业的技能图标总览](docs/images/skill-icons.png)

### 让加入服务器的玩家显示图标

1. 下载发行附件 `MobArena-SkillIcons-1.21.4.zip`（完整安装包也附有同一份 ZIP）。将**原样的 ZIP** 放在客户端可以直接访问的 HTTPS 文件地址。项目的 GitHub 仓库为私有，游戏客户端需要能匿名下载该文件。
2. 将以下设置写入 Paper 的 `server.properties`，第一行换成自己的实际下载地址，第三行填入实际分发 ZIP 的 SHA-1。若已有服务器资源包，合并本包的 `assets/`，保留物品模型、字体及 HUD 贴图，并保留其他资源，设置下方 UUID，按合并后的 ZIP 重算 SHA-1。如果服务器其他插件也依赖原包 UUID，可用客户端本地启用方式或由服主通过单独资源包下发相同 UUID。

   ```properties
   resource-pack=https://static.example.org/minecraft/MobArena-SkillIcons-1.21.4.zip
   resource-pack-id=07299f6b-110b-4c50-8f66-46bfa01c04ac
   resource-pack-sha1=<实际分发的ZIP的40位SHA-1>
   ```

3. 重启后玩家进服接受资源包并装备职业。装备职业后直接使用固定六栏。`/mobcore icons` 打开当前职业的物品栏图鉴，可悬停查看被动、主动和变招说明。
4. 手动体验时，也可以把 ZIP 放入**客户端**的 `resourcepacks/`，在「选项 → 资源包」启用后执行 `/mobcore icons local`。恢复自动识别使用 `/mobcore icons auto`。使用原版外观时，技能卡仍能照常施法。原有施法杖继续支持 F 切槽、右键施法。

## 战斗与离线职业编辑器

![骷髅骨桩模型升起过程的资源包同源网页截图，非 Minecraft 客户端截图](docs/images/editor-game-preview.jpg)

[史莱姆的胶弹折射](docs/images/slime-bank-shot.png) · [末影龙的路径关键帧](docs/images/mobcore-path-editor.png) · [远古守卫者的海晶墙预览](docs/images/mobcore-terrain.png)

战场预览使用本项目 1.21.4 客户端资源包同源的时装网格、四状态武器、施法与机关模型、面 UV、PNG 和动态纹理帧；方块与粒子素材来自经校验的 Mojang 客户端子集。素材与 WebGL 渲染器都内嵌在单个 `editor.html` 中，不需要 CDN、联网、Minecraft 客户端或本地 Web 服务。设备未启用 WebGL、外部模型未载入或缺少内嵌材质时，状态栏会提示降级，不把示意模型当作真实素材。

画面展示的是插件旁观者视角的展示实体造型，不是 Mojang 原版生物实体模型、穿戴者本地 F5 或 Minecraft 截图。光照、粒子运动与特殊裁切、移动路线、命中数字和 Buff/护盾状态仍由浏览器模拟；真实碰撞、区域保护、安全传送、伤害结算、数据包/Fabled 动作、声音与多人性能需进服确认。网页只读取用户授权的配置，不会凭模型 ID 自动访问服务器工坊 YAML 或第三方素材。[预览操作与限制](docs/operations.zh-CN.md#查看资源包同源的战场预览) · [素材来源与同步流程](art/README.md#离线战场预览与同步)

编辑器可编辑状态的类型、机制、强度、属性、特效和显示优先级；沙盘可给本人或靶标施加状态并读倒计时，也可移动靶标进出固定/跟随光环，观察强度衰减与尾效。受术者身体特效及技能实体动画用同源配置演示，状态门禁与机关碰撞是独立浏览器模拟，不表示原版函数已执行或真实伤害已获服务器许可。

1. 用 Chrome 或 Edge 打开安装包中的 `editor.html`，可离线浏览完整示例。从源码阅览时打开 `mob-core/src/main/resources/editor.html`。插件启动后也会将随该版本交付的编辑器放在 `plugins/MobCore/`。
2. 点击「打开目录」，选择本地服务端目录或 `plugins/MobCore`，也可以直接打开 `professions.json`。远端主机可以先下载配置，在本地编辑后再传回。浏览器不支持直接写盘时使用「导出 JSON」。
3. 在「技能图鉴」切换职业和技能，选择阶数播放预览；也可切到普通攻击或模型外观，查看站立、移动演示、潜行、自动或指定武器状态，并选择敌方模型。拖动旋转、滚轮缩放，点击「放大预览」扩展画面。辅助范围与命中标签默认关闭，中央受击框默认开启。在「技能」修改触发条件、范围和效果顺序，在「素材」调整粒子与内联皮肤。六格演练栏可操作姿态、限时换招及战斗资源，史莱姆折射与恶魂火球反弹仍使用固定演练场景。
4. 「导出数据包」可选择当前职业及引用的 Buff、动效与内联模型，或导出整套职业配置。将 ZIP 放进世界的 datapacks 目录，在基础玩法包之后启用。自定义函数与方块标签由管理员在配套的服务器包中维护。
5. 保存本地职业 JSON 后由 OP 执行 `/mobcore reload`。通过校验才替换生效目录；无效的字段、引用或路径会返回错误位置。隐藏职业会从公开货架移除，持有者可继续使用；删除职业会停用该职业的装备和技能。购买记录与进度随稳定 ID 保存，恢复相同 ID 可继续使用。
6. 玩家从商店装备职业后，使用 `/mobcore skills` 看被动与主动技能，`/mobcore cast 1` 直接施放。也可用 `/mobcore focus` 领取施法杖，主手持杖时按 F 切换槽位，潜行加 F 反向切换，右键施放。
7. 击杀获得职业经验；达到解锁等级即获得技能首阶。通过 `/mobcore status` 查看经验、资源和技能点，`/mobcore upgrade <技能ID>` 消耗点数升阶。管理员可用 `/mobcore xp Alex 60` 发放经验，`/mobcore visual ender_ring` 查看自己的游戏内特效。

MobCore 可独立运行，管理员使用 `/mobcore assign Alex ender_dragon` 分配职业。接入 MobShop 后，职业选择统一从已购职业进入。新增职业在编辑器发布后，OP 可以在商店以职业商品上架。编辑器创建的附加皮肤同样可以作为职业皮肤售卖。

Fabled 是可选的服务端施法引擎。配置效果 `type=fabled`，`target=self`，`key` 填 Fabled 中的技能名称，将调用玩家的 Fabled 施法接口。玩家需要已学该技能且满足 Fabled 自身的资源、冷却和目标要求；若资源和冷却由 Fabled 统一管理，可把外层技能的 cost、cooldown 配为 0。内置 26 个职业通过 MobCore 和配套 Mojang 数据包运行。与外部版本的联机兼容性需按所装构建验证。[Fabled 项目](https://github.com/magemonkeystudio/fabled)

- [编辑器](mob-core/src/main/resources/editor.html) · [默认配置](mob-core/src/main/resources/professions.json)
- [配置字段、单位与属性键](mob-core/CONTRACT.md) · [触发、范围与效果规则](mob-core/SKILL-RULES.md)

## 第一次进服

1. 玩家输入 `/mobshop mine`，在骷髅、僵尸、苦力怕中任选一个免费装备。以僵尸为例，同场的其他玩家能看到僵尸模型。本人可在 `/mobshop skins zombie` 中点望远镜预览，自己的第一人称与 F5 保留原版人物视角。
2. OP 在控制台运行 `mobshop credit Alex 200`，其中 `Alex` 换成在线玩家的名字。
3. 玩家输入 `/mobshop open lobby` 打开示例商店，选末影龙，查看预览后重新打开商品确认支付。其余进阶职业同样可在大厅购买。
4. 购买完成后输入 `/mobshop equip ender_dragon`，或者在「我的职业」中点击末影龙。使用 `/mobshop balance` 查看交易后的余额。

若玩法使用同队技能，OP 可以用原版记分板给玩家分队，例如 `/team add reef`、`/team join reef Alex`、`/team join reef Steve`。同队识别依据施法者看到的记分板。自由混战中没有队伍的玩家互为敌方。

## 管理员开一家自己的店

以 `arena` 为新商店 ID。商品命令读取主手物品，执行前先拿好相应的图标或道具。

| 操作 | 游戏内命令 |
| --- | --- |
| 新建商店 | `/mobshop create arena 竞技场商店` |
| 手持龙首，把永久末影龙职业上架为 200 金币 | `/mobshop stock arena dragon profession 200 ender_dragon 末影龙职业` |
| 手持准备发放的整组物品，将其上架 | `/mobshop stock arena supply item 20 补给包` |
| 打开图形编辑器，改图标、调价或下架 | `/mobshop edit arena` |
| 对玩家开放商店 | `/mobshop publish arena` |
| 看向六格以内的大厅方块，将其设为右键入口 | `/mobshop bind arena` |

普通物品按上架时主手的数量与数据发放。背包满时，物品进入待领取队列，玩家腾出空格后可用 `/mobshop claim` 领取。职业或外观是永久解锁，重复购买会检查已有所有权。

## 自制一对能振动的龙翼

1. 在空地搭好模型，让正面朝世界 **+Z**。在模型的脚底位置用 `/wardrobe mark origin here` 标记原点。身体和双翼要共用这个原点。
2. 分别看向身体选区的两个对角方块，执行 `/wardrobe mark 1` 和 `/wardrobe mark 2`。再执行 `/wardrobe save crystal_dragon body 0.125` 保存身体。原建筑会保留，建模区的 8 格会缩放为对战时的 1 格。
3. 同样标记左翼的两个对角，再看向左翼与身体的连接处，运行 `/wardrobe mark pivot`。执行 `/wardrobe save crystal_dragon left_wing 0.125`。右翼使用部件名 `right_wing`，重新标记右翼选区与转轴。
4. 执行下面两条指令，让双翼围绕各自转轴反向振动。最后一项周期以服务器 tick 计。

   ```text
   /wardrobe animate crystal_dragon left_wing z 25 32
   /wardrobe animate crystal_dragon right_wing z -25 32
   ```

5. 输入 `/wardrobe preview crystal_dragon`，模型会在自己前方展示 10 秒。满意后用 `/wardrobe addskin ender_dragon crystal_dragon` 添加可选皮肤。若希望所有末影龙玩家默认穿着它，使用 `/wardrobe bind ender_dragon crystal_dragon`。
6. 要单独出售可选皮肤，手持展示图标，执行 `/mobshop stock arena crystal skin 80 ender_dragon crystal_dragon 紫晶龙外观`。玩家先拥有末影龙职业，再购买皮肤，通过 `/mobshop skins ender_dragon` 切换。

每个模型最多 96 个非空气方块。每次框选一个部件，每边上限 32 格，选区体积最多 4096 格。展示实体只改变外观，PvP 继续使用玩家原有的命中盒。

## 文件导入与插件对接

| 服务端文件 | 内容 |
| --- | --- |
| `plugins/MobWardrobe/models/<模型ID>.yml` | 一个模型一份文件，保存部件、转轴、动作和方块。可复制示例修改，也可从其他服务器拷入。 |
| `plugins/MobWardrobe/config.yml` | 每个职业对应一个模型列表，第一项为默认外观。修改后运行 `/wardrobe reload`。 |
| `plugins/MobWardrobe/equipped.yml` | 玩家当前使用的职业外观。 |
| `plugins/MobShop/config.yml` | 职业名称、图标、描述和初始解锁列表。修改后运行 `/mobshop reload`。 |
| `plugins/MobShop/shop.db` | 商店、商品、方块入口、玩家余额、解锁记录和待领物品。停服备份时请连同玩家存档一起保存。 |

职业 ID 连接两个插件。两边统一使用如 `ender_dragon` 的小写 ID，展示名称可以独立修改。时装导入使用本插件 YAML 格式。方块状态可以随模型保存；箱内物品、告示牌文字等方块实体数据不包含在模型中。

战斗插件在主线程使用 `MobShopPlugin#getPermittedEquippedProfession(Player)` 恢复职业，并监听 `dev.mobarena.shop.ProfessionEquipEvent` 响应职业切换。该恢复接口重新检查购买或 OP 资格；`getEquippedProfession(UUID)` 仅返回保存值，不能当作当前使用权限。MobCore 已接入资格检查和装备事件。战斗进度和资源余额随玩家存档保存，商店货币由 MobShop 单独管理。

## 从源码构建

安装 JDK 21 和 Python 3.9+，在仓库根目录依次运行。Windows 使用 `mvnw.cmd`。

```sh
python3 tools/build_datapack.py
python3 tools/build_skill_pack.py
python3 tools/sync-editor-icons.py
python3 tools/build_roster_guide.py
./mvnw -pl mob-core -am -Dmaven.test.skip=true package
python3 tools/build_release.py --source-ref codex/continue-20261124
python3 tools/build_release.py --source-ref codex/continue-20261124 --check
```

三个 JAR 分别位于各模块的 `target/` 目录下。发布构建核对插件内置资源、数据包条目、技能图标和手册，生成完整安装包、独立附件与 SHA-256 清单，输出到 `target/release-0.9.0/`；`--check` 只做核验，不覆盖文件。本开发阶段使用分支作为源码链接目标，不指向尚未发布的 `v0.9.0` 标签；固定复现时可把 `--source-ref` 换成对应完整提交 SHA。
