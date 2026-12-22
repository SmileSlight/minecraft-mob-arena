package dev.mobarena.fullmod.match;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Shared draft catalogue. The wire page contains exactly one character per selector. */
public final class RuneBook {
    private RuneBook() {}

    public static final int SLOTS = 4;
    public record Rune(String id, String name, String description, Map<String, Double> stats) {}
    public record Path(String name, int color, List<Rune> keys, List<List<Rune>> rows) {}

    private static Rune rune(String id, String name, String text) {
        return new Rune(id, name, text, Map.of());
    }

    private static final String LEGEND = "每 100 点叠一层。参与击杀英雄或击杀史诗野怪得 100 点，大型野怪 25 点，小兵 4 点。";

    public static final List<Path> PATHS = List.of(
        new Path("精密", 0xffffbf48, List.of(
            rune("pta", "强攻", "连续 3 次普攻命中同一英雄，造成 40–160 额外自适应伤害。之后对其伤害提高 8%，脱战 6 秒后结束。切换目标重置连击。"),
            rune("tempo", "致命节奏", "普攻命中英雄叠 1 层，持续 6 秒，最多 6 层。每层加 5% 攻速，远程 4%。满层后普攻附带 10–30 自适应伤害，远程 9–24。每 1% 额外攻速提升 1% 附伤。"),
            rune("fleet", "迅捷步法", "每移动 0.24 格充能 1 点，普攻充能 6 点。满 100 后，下次普攻回复 10–130 生命，另加 10% 额外攻击力和 5% 法强，并加速 15% 持续 1 秒。远程英雄攻击小兵时仅获得 10% 治疗。"),
            rune("conqueror", "征服者", "普攻或技能命中英雄叠 2 层，远程普攻叠 1 层。每层提供 1.8–4 适应之力，持续 5 秒，最多 12 层。叠满后将 8% 对英雄伤害转化为治疗，远程为 5%。")
        ), List.of(
            List.of(rune("absorb", "吸收生命", "击杀小兵、野怪或英雄时回复 1–23 生命，随等级提升。"),
                    rune("triumph", "凯旋", "在敌方英雄阵亡前 3 秒内参与击杀，回复 5% 已损失生命和 2.5% 最大生命，额外获得 20 金币。"),
                    rune("presence", "气定神闲", "伤害英雄回复 6–50 法力，远程为该值的 80%。能量英雄改为回复 6 能量。冷却 8 秒。参与击杀另回复 15% 最大法力或能量。")),
            List.of(rune("alacrity", "传说·欢欣", "攻速提高 3%。每层传说额外提高 1.5%，最多 10 层，满层共 18%。" + LEGEND),
                    rune("bloodline", "传说·血统", "每层传说提供 0.35% 生命偷取，最多 15 层。满层共 5.25%，额外获得 85 最大生命。" + LEGEND),
                    rune("legend_haste", "传说·急速", "每层传说提供 1.5 基础技能急速，最多 10 层。满层共 15 点，不影响终极技能。" + LEGEND)),
            List.of(rune("coup", "致命一击", "对生命值低于 40% 的敌方英雄造成的伤害提高 8%。"),
                    rune("cut_down", "砍倒", "对生命值高于 60% 的敌方英雄造成的伤害提高 8%。"),
                    rune("last_stand", "坚毅不倒", "自身生命低于 60% 时，伤害提高 5%。生命越低，加成越高，在 30% 生命时达到 11%。"))
        )),
        new Path("主宰", 0xfff96b71, List.of(
            rune("electrocute", "电刑", "3 秒内以 3 次独立的普攻或技能命中同一英雄，造成 50–190 自适应伤害，另加 10% 额外攻击力和 5% 法强。冷却 20 秒。"),
            rune("harvest", "黑暗收割", "伤害生命低于 50% 的英雄时，造成 20 加每层灵魂 9 点的自适应伤害，另加 10% 额外攻击力和 5% 法强，永久收集 1 层灵魂。冷却 35 秒，参与击杀后降至 1.5 秒。"),
            rune("hail", "丛刃", "对英雄的前 3 次普攻获得 110% 攻速，远程为 80%。相邻两击间隔不能超过 3 秒。冷却 10 秒，脱战刷新。")
        ), List.of(
            List.of(rune("cheap_shot", "恶意中伤", "伤害受到减速、定身等移动限制的英雄时，额外造成 10–45 真实伤害。冷却 4 秒。"),
                    rune("taste", "血之滋味", "伤害英雄时回复 16–40 生命，另加 10% 额外攻击力和 5% 法强。冷却 20 秒。"),
                    rune("sudden", "猛然冲击", "突进、跃击、闪烁、传送或退出潜行后的 4 秒内，伤害英雄时额外造成 20–80 真实伤害。冷却 10 秒。")),
            List.of(rune("zombie_ward", "僵尸守卫", "排除敌方守卫获得 1 层，每层提供 1.2 攻击力或 2 法强。10 层时额外获得 6 攻击力或 10 法强，共 18 攻击力或 30 法强。"),
                    rune("ghost_poro", "幽灵魄罗", "自己放置的守卫自然到期获得 1 层，每层提供 1.2 攻击力或 2 法强。10 层时额外获得 6 攻击力或 10 法强，共 18 攻击力或 30 法强。"),
                    rune("eyeball", "眼球收集器", "参与击杀英雄获得 1 层，每层提供 1.2 攻击力或 2 法强。10 层时额外获得 6 攻击力或 10 法强，共 18 攻击力或 30 法强。")),
            List.of(rune("treasure", "寻宝猎人", "首次参与击杀每名不同的敌方英雄时，依次获得 50、70、90、110、130 金币。最多共 450 金币。"),
                    rune("relentless", "无情猎手", "首次参与击杀每名不同的敌方英雄时，脱战移速提高 8 点。最多 5 层，共 40 点。"),
                    rune("ultimate_hunter", "终极猎人", "获得 6 终极技能急速。首次参与击杀每名不同的敌方英雄时再加 5 点，最多 5 层，共 31 点。"))
        )),
        new Path("巫术", 0xffa397ff, List.of(
            rune("aery", "召唤·艾黎", "艾黎飞向敌人造成 10–50 自适应伤害，或保护友军提供 30–100 护盾。两者均另加 10% 额外攻击力和 5% 法强。艾黎飞回后可再次触发，约需 2–5 秒。"),
            rune("comet", "奥术彗星", "技能命中英雄召唤彗星，造成 30–130 自适应伤害，另加 10% 额外攻击力和 5% 法强。冷却 20–8 秒。单体、范围、持续伤害分别缩短剩余冷却 20%、10%、5%。"),
            rune("phase", "相位猛冲", "3 秒内以 3 次独立的普攻或技能命中同一英雄，获得 25%–50% 移速，远程为 15%–40%，并获得 75% 减速抗性。持续 3 秒，冷却 30–10 秒。")
        ), List.of(
            // Both entries paired in the reference's first cell are independent choices.
            List.of(rune("null_orb", "无效化之法球", "魔法伤害将使生命低于 30% 时，获得 40–120 魔法护盾，另加 15% 额外攻击力和 10% 法强。冷却 60 秒。"),
                    rune("axiom", "公理秘术", "终极技能的单体伤害、治疗和护盾提高 14%，范围效果提高 9%。参与击杀返还 7% 终极技能剩余冷却。"),
                    rune("manaflow", "法力流系带", "技能命中英雄时永久增加 25 最大法力，冷却 15 秒。叠满 10 层共 250 法力，此后每 5 秒回复 1% 已损失法力。"),
                    rune("nimbus", "灵光披风", "施放召唤师技能后加速并无视单位碰撞，持续 2 秒。基础冷却低于 100 秒时加速 12%，100–249 秒时 22%，250 秒及以上时 32%。")),
            List.of(rune("transcendence", "超然", "5 级和 8 级时各获得 5 技能急速。11 级起，参与击杀返还 20% 基础技能剩余冷却。"),
                    rune("celerity", "迅捷", "获得 1% 移速，并使所有移速加成的效果提高 7%。"),
                    rune("focus", "绝对专注", "生命值高于 70% 时，获得 1.8–18 攻击力或 3–30 法强，随等级提升。")),
            List.of(rune("scorch", "焦灼", "伤害技能命中英雄后，延迟 1 秒额外造成 20–40 魔法伤害。冷却 10 秒。"),
                    rune("waterwalking", "水上行走", "在河道中获得 10 点移速和 10–30 适应之力，随等级提升。"),
                    rune("gathering", "风暴聚集", "每 10 分钟获得永久、递增的适应之力。10、20、30、40 分钟时，累计获得 5、14、29、48 攻击力或 8、24、48、80 法强。"))
        )),
        new Path("坚决", 0xff65d999, List.of(
            rune("grasp", "不灭之握", "战斗中每 4 秒强化下一次对英雄的普攻。造成自身最大生命 3.5% 的魔法伤害，回复 1.3% 最大生命，并永久增加 7 最大生命。远程分别为 2.1%、0.78% 和 4 点。"),
            rune("aftershock", "余震", "定身英雄后，护甲与魔抗各增加 35 加对应额外抗性的 80%，上限 80–150。2.5 秒后爆炸，造成 25–120 加 8% 额外生命的魔法伤害。冷却 20 秒。"),
            rune("guardian", "守护者", "守护 3.5 格内队友。任一方在 2.5 秒内受到 90–250 点伤害或即将受致命伤时，双方获得 45–120 护盾，另加 12.5% 法强和 8% 额外生命。持续 1.5 秒，冷却 90–40 秒。")
        ), List.of(
            List.of(rune("demolish", "爆破", "在敌方防御塔 6 格内蓄力 3 秒，下次对塔普攻额外造成 100 加自身最大生命 35% 的物理伤害。冷却 45 秒。"),
                    rune("font", "生命源泉", "减速或定身英雄后，为自身和附近生命最低的队友回复 10–50 生命，远程为该值的 70%。冷却 20 秒。"),
                    rune("shield_bash", "护盾猛击", "获得新护盾时增加 1–10 护甲与魔抗。护盾存在时，下次普攻额外造成 5–30 自适应伤害，另加 1.5% 额外生命和 8.5% 新护盾量。")),
            List.of(rune("conditioning", "调节", "12 分钟时永久获得 8 护甲和 8 魔抗，并使总护甲与总魔抗各提升 3%。"),
                    rune("second_wind", "复苏之风", "受到英雄伤害后，在 10 秒内共回复 3 加 4% 已损失生命。"),
                    rune("bone_plating", "骸骨镀层", "受到英雄伤害后，1.5 秒内来自该英雄的后续 3 次普攻或技能伤害各减少 30–60 点。冷却 55 秒。")),
            List.of(rune("overgrowth", "过度生长", "附近每有 8 个小兵或野怪阵亡，永久增加 3 最大生命。累计 120 个后额外提高 3.5% 最大生命。"),
                    rune("revitalize", "复苏", "治疗与护盾效果提高 5%。目标生命低于 40% 时，效果额外提高 10%。"),
                    rune("unflinching", "坚定", "受到控制期间及控制结束后的 2 秒内，获得 2–10 护甲和魔抗，随等级提升。"))
        )),
        new Path("启迪", 0xff59d7fa, List.of(
            rune("glacial", "冰川增幅", "定身英雄后生成冰域，持续 3 秒加控制时长。减速 20%，每 100 法强、100 额外攻击力、10% 治疗护盾强度分别增加 9%、6%、9%。冰域内敌人对队友伤害降低 15%。冷却 25 秒。"),
            rune("spellbook", "启封的秘籍", "6 分钟后可将一个召唤师技能临时替换成未使用的另一个技能，使用一次后恢复。初始冷却 300 秒，每次更换减少 25 秒，最低 150 秒。"),
            rune("first_strike", "先攻", "进战 0.25 秒内先手命中英雄获得 10 金币。接下来 3 秒对其造成 7% 额外真实伤害，并将额外伤害的 50% 转化为金币，远程为 35%。冷却 25–15 秒。")
        ), List.of(
            List.of(rune("hexflash", "海克斯科技闪现罗网", "闪现冷却期间替换为海克斯闪现，引导 2 秒后传送至多 4.25 格。冷却 20 秒，进入战斗时进入 10 秒冷却。"),
                    rune("footwear", "神奇之鞋", "12 分钟时免费获得一双额外提供 10 点移速的鞋子。每次参与击杀英雄，提前 45 秒获得。"),
                    rune("cashback", "返现", "每购买一件传说装备，立即返还其售价的 6% 金币。")),
            List.of(rune("tonic", "三重补品", "3 级获得贪婪药剂，60 秒内补刀额外获得 5 金币，结束时再得 40 金币。6 级获得力量药剂，提供 20 适应之力持续 60 秒。9 级获得技艺药剂，立即增加 1 技能点。"),
                    rune("timewarp", "时间扭曲补药", "使用生命药水或复用型药水时，立即恢复总回复量的 40%。后续回复时长不变。"),
                    rune("biscuit", "饼干配送", "2、4、6 分钟各获得一块饼干。使用或出售后，永久增加 30 最大生命并回复 12% 已损失生命。")),
            List.of(rune("cosmic", "星界洞悉", "获得 18 召唤师技能急速和 10 装备急速。仅该符文即可让闪现冷却缩短至约 254 秒。"),
                    rune("approach", "行近速率", "向移动受损的敌方英雄移动时加速 7.5%。若由自己施加减速或控制，加速提高至 15%。"),
                    rune("jack", "万用瞄准镜", "装备每提供一种不同属性，获得 1.5 攻击力或 2.5 法强。达到 5 种属性时额外获得 10 适应之力，达到 10 种时该加成提高至 25。"))
        ))
    );

    public static final List<List<Rune>> SHARDS = List.of(
        List.of(rune("adaptive1", "适应", "+9 适应之力，提供 5.4 攻击力或 9 法强。"),
                new Rune("attack_speed", "攻速", "+10% 攻击速度。", Map.of("attack_speed", .10)),
                new Rune("haste", "急速", "+8 技能急速。", Map.of("ability_haste", 8d))),
        List.of(rune("adaptive2", "适应", "+9 适应之力，提供 5.4 攻击力或 9 法强。"),
                new Rune("move_speed", "移速", "+2.5% 移动速度。", Map.of("move_speed", .025)),
                rune("scaling2", "成长", "+10–180 最大生命，每级增加 10 点。")),
        List.of(new Rune("health", "生命", "+65 最大生命。", Map.of("health", 65d)),
                new Rune("tenacity", "韧性", "+15% 韧性和减速抗性，不缩短击飞和压制。", Map.of("tenacity", .15, "slow_resist", .15)),
                rune("scaling3", "成长", "+10–180 最大生命，每级增加 10 点。"))
    );

    // 0 path, 1 keystone, 2..4 primary rows, 5 path, 6..8 secondary rows, 9..11 shards.
    // Secondary choices start at 1. Exactly one secondary row must be omitted (digit 0).
    private static int maxChoice(int index, Path primary, Path secondary) {
        return switch (index) {
            case 0, 5 -> PATHS.size() - 1;
            case 1 -> primary.keys().size() - 1;
            case 2, 3, 4 -> primary.rows().get(index - 2).size() - 1;
            case 6, 7, 8 -> secondary.rows().get(index - 6).size();
            default -> SHARDS.get(index - 9).size() - 1;
        };
    }

    public static boolean valid(String code) {
        if (code == null || code.length() != 12) return false;
        int p = code.charAt(0) - '0', s = code.charAt(5) - '0';
        if (p < 0 || p >= PATHS.size() || s < 0 || s >= PATHS.size() || p == s) return false;
        int skipped = 0;
        for (int i = 1; i < code.length(); i++) {
            int choice = code.charAt(i) - '0';
            if (choice < 0 || choice > maxChoice(i, PATHS.get(p), PATHS.get(s))) return false;
            if (i >= 6 && i <= 8 && choice == 0) skipped++;
        }
        return skipped == 1;
    }

    /** Swapping paths preserves valid row choices. Only out-of-range selections need replacing. */
    public static String pick(String code, int index, int value) {
        if (!valid(code) || index < 0 || index >= 12 || value < 0
                || value > maxChoice(index, PATHS.get(code.charAt(0)-'0'), PATHS.get(code.charAt(5)-'0'))) return code;
        char[] digits = code.toCharArray();
        char next = (char) ('0' + value);
        if (digits[index] == next) return code;
        if (index == 0 || index == 5) {
            if (digits[5 - index] == next) digits[5 - index] = digits[index];
            digits[index] = next;
            var primary = PATHS.get(digits[0] - '0');
            var secondary = PATHS.get(digits[5] - '0');
            for (int i = 1; i <= 8; i++) {
                if (digits[i] - '0' > maxChoice(i, primary, secondary)) digits[i] = i >= 6 ? '1' : '0';
            }
        } else if (index >= 6 && index <= 8) {
            if (digits[index] == '0') digits[index == 8 ? 6 : index + 1] = '0';
            else if (next == '0') {
                for (int i = 6; i <= 8; i++) if (digits[i] == '0') digits[i] = '1';
            }
        }
        digits[index] = next;
        return new String(digits);
    }

    public static List<Rune> chosen(String code) {
        if (!valid(code)) return List.of();
        Path primary = PATHS.get(code.charAt(0) - '0');
        Path secondary = PATHS.get(code.charAt(5) - '0');
        var runes = new ArrayList<Rune>(9);
        runes.add(primary.keys().get(code.charAt(1) - '0'));
        for (int i = 0; i < 3; i++) runes.add(primary.rows().get(i).get(code.charAt(i + 2) - '0'));
        for (int i = 0; i < 3; i++) {
            int choice = code.charAt(i + 6) - '1';
            if (choice >= 0) runes.add(secondary.rows().get(i).get(choice));
        }
        for (int i = 0; i < 3; i++) runes.add(SHARDS.get(i).get(code.charAt(i + 9) - '0'));
        return List.copyOf(runes);
    }

    /** Presets name their runes so a row reordering can't silently change a build. */
    private static String preset(String names) {
        String[] selected = names.split(" ");
        char[] page = "000000000000".toCharArray();
        for (int path = 0; path < PATHS.size(); path++) {
            Path tree = PATHS.get(path);
            for (int k = 0; k < tree.keys().size(); k++) {
                if (tree.keys().get(k).id().equals(selected[0])) {
                    page[0] = (char) ('0' + path);
                    page[1] = (char) ('0' + k);
                }
            }
            for (int row = 0; row < 3; row++) {
                var runes = tree.rows().get(row);
                for (int col = 0; col < runes.size(); col++) {
                    String id = runes.get(col).id();
                    if (id.equals(selected[row + 1])) page[row + 2] = (char) ('0' + col);
                    if (id.equals(selected[4]) || id.equals(selected[5])) {
                        page[5] = (char) ('0' + path);
                        page[6 + row] = (char) ('1' + col);
                    }
                }
            }
        }
        for (int row = 0; row < 3; row++) {
            var shards = SHARDS.get(row);
            for (int col = 0; col < shards.size(); col++)
                if (shards.get(col).id().equals(selected[row + 6])) page[row + 9] = (char) ('0' + col);
        }
        String code = new String(page);
        if (!chosen(code).stream().map(Rune::id).toList().equals(List.of(selected)))
            throw new IllegalStateException("Invalid rune preset " + names);
        return code;
    }

    private static final String CARRY = preset("tempo presence alacrity coup taste treasure attack_speed adaptive2 health");
    private static final String ON_HIT = preset("pta presence alacrity cut_down cheap_shot ultimate_hunter attack_speed adaptive2 health");
    private static final String SNIPER = preset("fleet absorb bloodline coup focus gathering adaptive1 adaptive2 health");
    private static final String BOUNTY = preset("first_strike cashback biscuit cosmic taste treasure adaptive1 adaptive2 health");
    private static final String ASSASSIN = preset("electrocute sudden eyeball ultimate_hunter triumph coup adaptive1 adaptive2 health");
    private static final String AMBUSH = preset("harvest sudden eyeball relentless triumph coup adaptive1 adaptive2 scaling3");
    private static final String VENOM = preset("hail sudden eyeball relentless presence alacrity attack_speed adaptive2 scaling3");
    private static final String ARTILLERY = preset("comet manaflow transcendence scorch biscuit cosmic adaptive1 adaptive2 health");
    private static final String ROAM = preset("phase nimbus celerity waterwalking sudden relentless haste move_speed scaling3");
    private static final String BATTLE_MAGE = preset("phase axiom transcendence gathering second_wind overgrowth haste adaptive2 scaling3");
    private static final String ENCHANTER = preset("aery manaflow transcendence scorch font revitalize haste adaptive2 health");
    private static final String PROTECT = preset("guardian font bone_plating revitalize biscuit cosmic haste scaling2 health");
    private static final String ENGAGE = preset("glacial hexflash biscuit cosmic font unflinching haste scaling2 health");
    private static final String FRONTLINE = preset("grasp demolish second_wind overgrowth triumph last_stand attack_speed scaling2 scaling3");
    private static final String INITIATOR = preset("aftershock font conditioning unflinching celerity waterwalking haste scaling2 tenacity");
    private static final String BRUISER = preset("conqueror triumph alacrity last_stand bone_plating overgrowth attack_speed adaptive2 scaling3");
    private static final String DIVER = preset("conqueror triumph legend_haste last_stand sudden relentless attack_speed adaptive2 scaling3");

    public static String recommend(String hero, String lane) {
        if (hero == null) hero = "";
        boolean jungle = "jungle".equals(lane);
        if ("support".equals(lane)) {
            return switch (hero) {
                case "bee", "witch", "zombie_villager", "evoker" -> ENCHANTER;
                case "camel_husk", "iron_golem", "giant", "slime" -> PROTECT;
                case "drowned", "elder_guardian", "shulker", "zombie_nautilus", "zombie_horse",
                     "creeper", "charged_creeper", "ravager", "warden", "magma_cube" -> ENGAGE;
                case "silverfish" -> ROAM;
                default -> switch (HeroRoles.profession(hero)) {
                    case "坦克", "战士" -> PROTECT;
                    case "射手" -> CARRY;
                    case "刺客" -> ASSASSIN;
                    default -> ARTILLERY;
                };
            };
        }
        return switch (hero) {
            case "pillager" -> SNIPER;
            case "parched" -> BOUNTY;
            case "stray" -> ARTILLERY;
            case "bogged" -> jungle ? VENOM : CARRY;
            case "illusioner" -> ON_HIT;
            case "piglin" -> BOUNTY;
            case "breeze", "zombie_horse", "skeleton_horse_rider" -> ROAM;
            case "blaze", "wither" -> BATTLE_MAGE;
            case "ender_dragon" -> "mid".equals(lane) ? ARTILLERY : BATTLE_MAGE;
            case "cave_spider", "silverfish", "vex" -> VENOM;
            case "creeper" -> jungle ? AMBUSH : ASSASSIN;
            case "shulker", "elder_guardian", "drowned", "zombie_nautilus" ->
                    "mid".equals(lane) ? ARTILLERY : BATTLE_MAGE;
            default -> switch (HeroRoles.profession(hero)) {
                case "射手" -> CARRY;
                case "刺客" -> jungle ? AMBUSH : ASSASSIN;
                case "法师", "辅助" -> ARTILLERY;
                case "坦克" -> jungle ? INITIATOR : FRONTLINE;
                default -> jungle ? DIVER : BRUISER;
            };
        };
    }
}
