# 生物职业大乱斗 · 战斗核心、商店与时装工坊

面向 **Minecraft Java 版、Paper 1.21.4、Java 21**。玩家使用原版客户端即可加入。商店提供职业所有权和自有金币，时装工坊把管理员搭建的模型展示给其他玩家。内置七个原版生物职业及各自的体素模型。每个职业有一个被动与四个主动槽，末影龙与凋零另有状态变招。

完整安装包、三个独立插件、技能资源包和离线编辑器可在 [GitHub Releases](https://github.com/SmileSlight/minecraft-mob-arena/releases/tag/v0.5.0) 下载。

## 选择职业

| 职业 | 适合的玩法 | 初始解锁 |
| --- | --- | --- |
| 骷髅 | 远距命中补能量，用回旋骨镖打出去和回来两次 | 免费 |
| 僵尸 | 残血靠咬敌续命，地面尸手留人，整排尸潮横扫街口 | 免费 |
| 苦力怕 | 在脚下留雷区、带着十字引信起跳，爆风外的斜角安全 | 免费 |
| 末影龙 | 盘旋吐息封路，栖落回蓝守巢，用翼风把敌人推回龙息 | 200 金币 |
| 凋零 | 三首合唱让黑颅在敌人间跳跃，摄魂只对血量低于 60% 的敌人有效 | 160 金币 |
| 远古守卫者 | 锁定光束可被掩体打断，造墙截路，远投潮眼牵敌与治疗队友 | 180 金币 |
| 坚守者 | 听取敌人冲刺的振动，累积声纹后发动攻击 | 180 金币 |

金币价格是示例商店的初始设置，OP 可以调整。查看七个职业的面板、各阶技能数值和连招，或把设计背景整份交给其他模型构思新职业。[玩家技能手册](docs/hero-skills.md) · [可转发的技能设计背景](docs/skill-design-brief.zh-CN.md)

## 安装

| 放入服务端 `plugins/` 的文件 | 用途 |
| --- | --- |
| `MobCore-0.5.0.jar` | 属性、技能触发与效果、职业成长、配置校验与编辑器。 |
| `MobShop-0.5.0.jar` | 商店、余额、道具发放、职业和外观解锁。可以单独运行。 |
| `MobWardrobe-0.5.0.jar` | 游戏内方块建模、动画、预览和职业外观。 |
| `ProtocolLib.jar` **5.4.0** | 时装工坊的服务端依赖。请使用发行页的完整插件包。[ProtocolLib 下载](https://github.com/dmulloy2/ProtocolLib/releases/tag/5.4.0) |

将配套的三个 JAR 放入插件目录并重启 Paper。OP 可运行 `/mobshop help` 和 `/wardrobe help`，商店和时装管理权限分别为 `mobshop.admin`、`mobwardrobe.admin`。

### 从旧服升级

停服备份三个插件目录与玩家存档，替换旧 JAR，并更新客户端资源包及 SHA-1。保留原有 `professions.json`，0.5.0 首次启动时会把与旧版默认值匹配的职业升级为大数值版本。改过技能或属性的职业保留原有数值。若这些职业与新版职业同场对战，管理员可以对照 `plugins/MobCore/examples/professions-0.5.0.json` 调整其生命、输出与续航。原职业、技能 ID、角色成长与购买记录沿用。合并前的原件保存在 `plugins/MobCore/professions.before-0.5.0.json`。旧自定义主动技能未写 `input` 时默认按「瞄准后右键」处理。

旧服仍用默认单僵尸开局时，插件会将初始职业扩为三个。自定义初始名单继续生效。现有示例商店会补上守卫者和坚守者的空缺货位，管理员可以在店中改价和下架。

## 数字生命条

在生存或冒险模式，MobCore 会在屏幕上方显示每位玩家自己的「生命 当前 / 上限」。红条的长度随实际剩余生命变化，额外的技能护盾与原版伤害吸收分别列在旁边，例如「生命 278 / 386.4　护盾 42」。施法提示继续使用快捷栏上方的消息区。

0.5.0 的七个职业将生命、攻击力、法强、职业生命恢复，以及技能的伤害、治疗和护盾点数提高到旧版的 14 倍。一级生命为 294–434，20 级为 626.5–952.7。普攻或技能命中后直接扣除这套生命值，生命比例触发门槛、技能冷却和作用距离沿用原值。原版怪物、摔落、饥饿回血及药水继续使用原版数值，两种数值尺度在 PvE 中的相对强度会改变。

加载本版资源包后，原版玩家红心由数字条取代。玩家仍能看见坐骑生命、饥饿和护甲。客户端拒绝或沿用旧包时仍有数字血条，职业的基础红心压缩为最多一排。本地手动启用的资源包会在单人或其他服务器中继续隐藏心形，离开竞技服后请在客户端停用它。卸载 MobCore 时也要从服务器资源包中移除心形覆盖。

## 固定职业栏与施法

| 物品栏位置 | 玩家操作 |
| --- | --- |
| **1 · 普攻武器** | 骷髅右键骨弓发射箭矢，其余职业用主手近战。技能操作结束后会回到此格。 |
| **2–5 · Q / W / E / R** | 增益与即时范围技能在选中时触发。瞄准技能先显示自己可见的范围，右键确认，也可切开取消。 |
| **6 · 被动** | 按 E 打开背包并悬停，查看被动触发方式、效果和当前阶数。 |
| **7–9** | 玩家自由使用。 |

装备职业后插件会暂存原先 1–6 格的物品，卸下职业或正常停服时归还。死亡时暂存物品也遵循 `keepInventory` 规则。玩家可用 `/mobcore hotbar` 检查并恢复固定栏布局。

技能冷却时，图案切为剩余整秒的数字材质，物品数量始终为 1。就绪图标和倒计时右上都有三枚方块。主动技能首阶免费解锁，显示三个黑格；随后每次投入一点，依次变成一、二、三个金格。末影龙和凋零的变招继承同槽等级，各自计算冷却。

![折返骨镖的三次升阶、三秒倒计时与就绪状态](docs/images/skill-states.png)

[查看离线编辑器的六格战斗栏演练](docs/images/hotbar.png)

## 物品栏技能图标

七个职业共有 39 枚 32 × 32 像素图标，包含被动、Q/W/E/R 及四个变招。每张技能卡展示当前招式、数值和施法方式。末影龙切换形态或凋零开启合唱时，相应槽位会显示当前可用招式。打开离线编辑器后点「技能图标总览」可逐个浏览。

![七职业技能图标](docs/images/skill-icons.png)

### 让加入服务器的玩家显示图标

1. 下载发行附件 `MobArena-SkillIcons-1.21.4.zip`（完整安装包也附有同一份 ZIP）。将**原样的 ZIP** 放在客户端可以直接访问的 HTTPS 文件地址。项目的 GitHub 仓库为私有，游戏客户端需要能匿名下载该文件。
2. 将以下设置写入 Paper 的 `server.properties`，第一行换成自己的实际下载地址。若已有服务器资源包，合并本包的 `assets/mobarena/` 与 `assets/minecraft/textures/gui/sprites/hud/heart/`，确保最终提供的是本包的玩家心形材质，并保留其他资源，设置下方 UUID，按合并后的 ZIP 重算 SHA-1。如果服务器其他插件也依赖原包 UUID，可用客户端本地启用方式或由服主通过单独资源包下发相同 UUID。

   ```properties
   resource-pack=https://static.example.org/minecraft/MobArena-SkillIcons-1.21.4.zip
   resource-pack-id=07299f6b-110b-4c50-8f66-46bfa01c04ac
   resource-pack-sha1=860b5344425e7eac299acacc1b0d9de19bb3e67e
   ```

3. 重启后玩家进服接受资源包并装备职业。装备职业后直接使用固定六栏。`/mobcore icons` 打开当前职业的物品栏图鉴，可悬停查看被动、主动和变招说明。
4. 手动体验时，也可以把 ZIP 放入**客户端**的 `resourcepacks/`，在「选项 → 资源包」启用后执行 `/mobcore icons local`。恢复自动识别使用 `/mobcore icons auto`。使用原版外观时，技能卡仍能照常施法。原有施法杖继续支持 F 切槽、右键施法。

## 战斗与离线职业编辑器

![末影龙盘旋形态的技能图鉴和竞技场预览](docs/images/mobcore-editor.png)

[末影龙的路径关键帧](docs/images/mobcore-path-editor.png) · [远古守卫者的海晶墙预览](docs/images/mobcore-terrain.png)

1. 用 Chrome 或 Edge 打开安装包中的 `editor.html`，可离线浏览完整示例。插件启动后也会将编辑器放在 `plugins/MobCore/`。
2. 点击「打开目录」，选择本地服务端目录或 `plugins/MobCore`，也可以直接打开 `professions.json`。远端主机可以先下载配置，在本地编辑后再传回。浏览器不支持直接写盘时使用「导出 JSON」。
3. 在「技能图鉴」切换职业和技能，选择阶数播放范围预览。在「技能」修改触发条件、范围和效果顺序，在「素材」调整粒子与皮肤。演练技能栏支持预览末影龙姿态和凋零强化窗口。游戏内命中还会受到地形、目标状态与抗性的影响。
4. 保存后由 OP 执行 `/mobcore reload`。通过校验才替换生效目录；无效的字段、引用或路径会返回错误位置。隐藏职业会从公开货架移除，持有者可继续使用；删除职业会停用该职业的装备和技能。购买记录与进度随稳定 ID 保存，恢复相同 ID 可继续使用。
5. 玩家从商店装备职业后，使用 `/mobcore skills` 看被动与主动技能，`/mobcore cast 1` 直接施放。也可用 `/mobcore focus` 领取施法杖，主手持杖时按 F 切换槽位，潜行加 F 反向切换，右键施放。
6. 击杀获得职业经验；达到解锁等级即获得技能首阶。通过 `/mobcore status` 查看经验、资源和技能点，`/mobcore upgrade <技能ID>` 消耗点数升阶。管理员可用 `/mobcore xp Alex 60` 发放经验，`/mobcore visual ender_ring` 查看自己的游戏内特效。

MobCore 可独立运行，管理员使用 `/mobcore assign Alex ender_dragon` 分配职业。接入 MobShop 后，职业选择统一从已购职业进入。新增职业在编辑器发布后，OP 可以在商店以职业商品上架。编辑器创建的附加皮肤同样可以作为职业皮肤售卖。

Fabled 是可选的服务端施法引擎。配置效果 `type=fabled`，`target=self`，`key` 填 Fabled 中的技能名称，将调用玩家的 Fabled 施法接口。玩家需要已学该技能且满足 Fabled 自身的资源、冷却和目标要求；若资源和冷却由 Fabled 统一管理，可把外层技能的 cost、cooldown 配为 0。内置七个职业使用 MobCore 原生技能。与外部版本的联机兼容性需按所装构建验证。[Fabled 项目](https://github.com/magemonkeystudio/fabled)

- [编辑器](mob-core/src/main/resources/editor.html) · [默认配置](mob-core/src/main/resources/professions.json)
- [配置字段、单位与属性键](mob-core/CONTRACT.md) · [触发、范围与效果规则](mob-core/SKILL-RULES.md)

## 第一次进服

1. 玩家输入 `/mobshop mine`，在骷髅、僵尸、苦力怕中任选一个免费装备。以僵尸为例，同场的其他玩家能看到僵尸模型。本人可在 `/mobshop skins zombie` 中点望远镜预览，自己的第一人称与 F5 保留原版人物视角。
2. OP 在控制台运行 `mobshop credit Alex 200`，其中 `Alex` 换成在线玩家的名字。
3. 玩家输入 `/mobshop open lobby` 打开示例商店，选末影龙，查看预览后重新打开商品确认支付。其余三个进阶职业同样可在大厅购买。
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

战斗插件可以在主线程读取 `MobShopPlugin#getEquippedProfession(UUID)`，并监听 `dev.mobarena.shop.ProfessionEquipEvent` 响应职业切换。MobCore 已通过此接口读取职业并监听装备变更。战斗进度和资源余额随玩家存档保存，商店货币由 MobShop 单独管理。

## 从源码构建

安装 JDK 21 后，在仓库根目录运行。Windows 使用 `mvnw.cmd`。

```sh
./mvnw -pl mob-core -am -Dmaven.test.skip=true package
```

三个 JAR 分别生成在 mob-core、mob-shop 和 mob-wardrobe 的 target 目录下。
