package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.movement.MotionCurve;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntToDoubleFunction;
import java.util.regex.Pattern;

import static dev.mobarena.fullmod.data.DataJson.*;
import static dev.mobarena.fullmod.client.SkeletonGuide.value;

/** Spellbook text describes observable outcomes; effect IDs are only used for catalog lookups. */
final class SkillTooltipDetails {
    private SkillTooltipDetails() {}

    record Term(String name, String explanation) {}

    // These mechanics change what the affected player can do or how they can counter the effect.
    private static final Set<String> TERMS = Set.of("slow", "root", "tether", "grounded", "stun", "silence",
            "disarm", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind",
            "attack_slow", "break_passive", "cc_immune", "magic_immune", "invulnerable", "ethereal",
            "poison", "wither", "ignite", "grievous", "camouflage", "invisible", "slow_immune", "unit_phase");

    static boolean authored(JsonObject skill) {
        return !str(skill, "summary", "").isBlank() && !str(skill, "description", "").isBlank();
    }

    static List<Term> glossary(JsonObject skill, Map<String, JsonObject> statuses) {
        Map<String, Term> terms = new LinkedHashMap<>();
        String body = str(skill, "description", "").replaceAll("\\s+", "");
        addTerm(terms, statuses, str(obj(skill, "startBuff"), "key", ""), body);
        for (var item : array(skill, "effects")) {
            var effect = item.getAsJsonObject();
            String key = str(effect, "key", "");
            switch (str(effect, "type", "")) {
                // Scripted effects apply the same controls as catalog buffs, without a public buff key.
                case "slow", "sky_splitter_bolt", "frost_overcharge_buff", "phantom_rend_rip" ->
                        addTerm(terms, statuses, "slow", body);
                case "frost_tendril_spread" -> addTerm(terms, statuses, "root", body);
                case "ambush_stealth_steroid" -> addTerm(terms, statuses, "camouflage", body);
                case "ricochet_slug_shot" -> addTerm(terms, statuses, "ignite", body);
                case "mirror_sentinel_patrol" -> addTerm(terms, statuses, "blind", body);
                case "magic_box_fate_call" -> addTerm(terms, statuses, "airborne", body);
                case "creeper_effigy_fear", "terrify_hiss_strike", "creeper_crowstorm_ambush" ->
                        addTerm(terms, statuses, "fear", body);
                case "creeper_reap_core" -> addTerm(terms, statuses, "silence", body);
                case "thundering_smash_rush" -> addTerm(terms, statuses, "stun", body);
                case "stormbringer_leap" -> {
                    addTerm(terms, statuses, "disarm", body);
                    addTerm(terms, statuses, "silence", body);
                    addTerm(terms, statuses, "slow", body);
                }
                case "buff", "toggle_buff", "summon_buff" -> addTerm(terms, statuses, key, body);
                case "object" -> {
                    for (var impact : SkillValues.objectStatuses(key, obj(effect, "object")))
                        addTerm(terms, statuses, str(impact, "key", ""), body);
                }
            }
        }
        return List.copyOf(terms.values());
    }

    private static void addTerm(Map<String, Term> terms, Map<String, JsonObject> statuses, String id, String body) {
        var rule = statuses.get(id);
        String mechanic = str(rule, "mechanic", "");
        if (terms.containsKey(id) || !TERMS.contains(mechanic)) return;
        var standard = statuses.get(mechanic);
        String name = str(rule, "name", "");
        if (name.isBlank()) name = str(standard, "name", "");
        String definition = str(rule, "description", "");
        if (definition.isBlank()) definition = str(standard, "description", "");
        StringBuilder missing = new StringBuilder();
        for (String sentence : definition.split("(?<=[。！？；])")) {
            if (!sentence.isBlank() && !body.contains(sentence.strip().replaceAll("\\s+", ""))) missing.append(sentence);
        }
        if (!name.isBlank() && !missing.isEmpty()) terms.put(id, new Term(name, missing.toString()));
    }

    static String stats(JsonObject skill, JsonObject hero) {
        List<String> stats = new ArrayList<>();
        String body = str(skill, "description", "").replaceAll("\\s+", "");
        double cost = num(skill, "cost", 0), healthCost = num(skill, "healthCost", 0), cooldown = num(skill, "cooldown", 0);
        if (integer(skill, "slot", 0) != 0 || cost > 0 || healthCost > 0 || cooldown > 0) {
            if (cost <= 0 && healthCost <= 0) stats.add("无消耗");
            String costLabel = skill.has("recast") ? "首段消耗 " : "消耗 ";
            if (cost > 0) stats.add(costLabel + value(cost) + " " + resource(hero));
            if (healthCost > 0) stats.add(costLabel + value(healthCost) + " 生命");
            if (skill.has("charges")) {
                var stock = obj(skill, "charges");
                String recharge = value(num(stock, "rechargeSeconds", 1));
                if (!body.contains("每" + recharge + "秒恢复1次充能")) stats.add("充能 " + recharge + " 秒/次");
                var maximum = array(stock, "maxByRank");
                if (!maximum.isEmpty()) {
                    String caps = maximum.asList().stream().map(v -> Integer.toString(v.getAsInt()))
                            .collect(java.util.stream.Collectors.joining("/"));
                    stats.add("储存上限 " + caps + " 次");
                } else if (integer(stock, "max", 0) > 0 && !body.contains("最多储存" + integer(stock, "max", 0) + "次")) {
                    stats.add("储存上限 " + integer(stock, "max", 0) + " 次");
                }
            } else {
                int slot = integer(skill, "slot", 0);
                int ranks = slot > 0 && num(skill, "cooldownPerRank", 0) != 0
                        ? SkillValues.learnedMaxRank(slot - 1, skill) : 1;
                String values = java.util.stream.IntStream.rangeClosed(1, ranks)
                        .mapToObj(rank -> value(SkillValues.cooldownSeconds(skill, rank)))
                        .collect(java.util.stream.Collectors.joining("/"));
                stats.add("冷却 " + values + " 秒");
            }
        }
        // The catalog area is the dive footprint. The same button takes off from the ground
        // with a shorter reach and an initial burst. The stance descriptions cover both.
        if ("ender_dragon".equals(str(hero, "id", "")) && array(skill, "effects").asList().stream()
                .anyMatch(effect -> effect.isJsonObject()
                        && "dragon_form_shift".equals(str(effect.getAsJsonObject(), "type", ""))))
            return String.join("  ·  ", stats);
        var area = obj(skill, "area");
        String shape = str(area, "shape", "sphere");
        if (area.has("range") || skill.has("targetRange")) {
            addDistance(stats, "射程", num(area, "range", num(skill, "targetRange", 0)), body,
                    "(?:射程|锁定?|选取|瞄准|准星|最远)(?:为|最多)?#格|(?:^|[。，；]|朝|向|对|撕咬)(?:在)?#格(?:内|选)");
        }
        // Read the same endpoints as the live aim preview. The raw area can be an unused authoring default.
        var tap = skill.has("charge") ? SkillAimProfile.chargedArea(skill, 0) : area;
        var held = skill.has("charge") ? SkillAimProfile.chargedArea(skill, Integer.MAX_VALUE) : area;
        if (tap.has("length")) addSpan(stats, "长度", num(tap, "length", 0), num(held, "length", 0), body,
                "(?:长度?|臂长|前方|前|四臂|四臂伸展|射程|巡逻)#(?:格|半宽)|#格(?:长|火线|扇形|锥形|[0-9.]+°)");
        if (shape.equals("cone") || shape.equals("line_fan")) {
            boolean fan = shape.equals("line_fan");
            if (fan) addDistance(stats, "末端扇形", num(area, "endLength", 4), body,
                    "(?:长|前方|展开为)#格|#格(?:、[0-9.]+°)?扇形");
            double angle = fan ? num(area, "endAngle", 110) : num(area, "angle", 70);
            if (!describesDistance(body, angle, "#[°度]")) stats.add((fan ? "末端角度 " : "角度 ") + value(angle) + "°");
        }
        if (Set.of("line_fan", "ellipse", "box").contains(shape) || shape.equals("line") && area.has("chargeGeometry")) {
            addSpan(stats, "宽度", num(tap, "width", num(tap, "radius", 0) * 2),
                    num(held, "width", num(held, "radius", 0) * 2), body, "(?:宽度?|×)#格");
        } else if (shape.equals("ring")) {
            double outer = num(area, "radius", 2.5);
            double inner = num(area, "innerRadius", outer * .5);
            if (inner > 0) addSpan(stats, "环形范围", inner, outer, body, "");
            else addDistance(stats, "半径", outer, body, "(?:周围|身边|半径)#格");
        } else if (tap.has("radius") && !shape.equals("cone")) {
            boolean halfWidth = shape.equals("cross") || shape.equals("line");
            String role = halfWidth ? "半宽" : "半径";
            String context = halfWidth ? "半宽#(?:格)?"
                    : "半径#|(?:身边|身旁|周围|附近|脚下|贴身|落点|至)#格|#格(?:内(?:敌人|造成|逆鳞|移动|的敌人|队友)|同队|队友|范围|随身|落点|翼尘|落影|裂缝|黏团|棱光)";
            double radius = num(tap, "radius", 0);
            boolean projectile = shape.equals("sphere") && Set.of("path", "projectile").contains(str(area, "anchor", ""));
            if (!projectile || !describesDistance(body, radius * 2, "(?:弹体宽|重矢宽|直径)#格"))
                addSpan(stats, role, radius, num(held, "radius", 0), body, context);
        }
        if (area.has("startSweepRadius"))
            addDistance(stats, "贴身半径", num(area, "startSweepRadius", 0), body, "(?:起步|贴身|周围)#格");
        if (skill.has("blinkRadius")) addDistance(stats, "落点半径", num(skill, "blinkRadius", 0), body,
                "落点(?:半径|周围)?#格");
        return String.join("  ·  ", stats);
    }

    private static void addDistance(List<String> stats, String label, double distance, String body, String context) {
        if (!describesDistance(body, distance, context)) stats.add(label + " " + value(distance) + " 格");
    }

    private static void addSpan(List<String> stats, String label, double low, double high, String body, String context) {
        if (low <= 0 || high <= 0) return;
        if (value(low).equals(value(high))) addDistance(stats, label, low, body, context);
        else if (!describesDistance(body, low, "#(?:格|至|→|～)") || !describesDistance(body, high, "#格"))
            stats.add(label + " " + value(low) + (label.equals("环形范围") ? " 至 " : " → ") + value(high) + " 格");
    }

    private static boolean describesDistance(String body, double distance, String context) {
        // A different measurement can have the same value. Match both the number and its spatial role.
        String token = "(?<![0-9.])" + Pattern.quote(value(distance)) + "(?![0-9.])";
        return !body.isEmpty() && Pattern.compile(context.replace("#", token)).matcher(body).find();
    }

    static List<String> lines(String heroId, JsonObject hero, String id, JsonObject skill,
                              Map<String, JsonObject> statuses) {
        return lines(heroId, hero, id, skill, statuses, 0);
    }

    static List<String> lines(String heroId, JsonObject hero, String id, JsonObject skill,
                              Map<String, JsonObject> statuses, int selectedRank) {
        if (authored(skill)) return List.of();
        var lines = new LinkedHashSet<String>();
        var start = obj(skill, "startBuff");
        var startRule = statuses.get(str(start, "key", ""));
        if (startRule != null) lines.add(statusLine("施法时自身", start, startRule, statuses,
                r -> num(start, "amount", 0), 1, duration(integer(start, "duration", 20)), false));
        boolean passive = id.equals(str(hero, "passiveId", ""));
        int slot = integer(skill, "slot", 0);
        int ranks = slot > 0 ? SkillValues.learnedMaxRank(slot - 1, skill)
                : passive && !obj(hero, "passiveValues").isEmpty() ? 4 : Math.max(1, integer(skill, "maxRank", 1));
        if (selectedRank > 0) ranks = 1;
        for (var item : array(skill, "effects")) {
            var effect = item.getAsJsonObject();
            String type = str(effect, "type", ""), key = str(effect, "key", "");
            String who = recipient(effect);
            String lead = condition(obj(effect, "condition"), skill, statuses);
            IntToDoubleFunction base = rank -> SkillValues.baseMagnitude(hero, heroId, id, effect,
                    selectedRank > 0 ? selectedRank : rank);
            if (type.equals("buff") || type.equals("toggle_buff") || type.equals("slow")) {
                String statusId = type.equals("slow") ? "slow" : key;
                var rule = statuses.get(statusId);
                if (rule == null) continue;
                String timing = type.equals("toggle_buff") ? "切换姿态" : statusTime(effect, rule, obj(skill, "area"));
                lines.add(statusLine(lead + who, effect, rule, statuses, base, ranks, timing, !obj(obj(skill, "area"), "aura").isEmpty()));
            } else if (type.equals("object")) {
                String label = switch (key) {
                    case "bank", "tear", "feint", "salvo" -> "弹体基础" + damageType(str(obj(effect, "object"), "damageType", "magic"), type);
                    case "blob", "hop_blob" -> "胶团治疗量";
                    default -> "";
                };
                if (!label.isEmpty()) lines.add(lead + label + " " + formula(base, ranks, effect, false));
                for (var impact : SkillValues.objectStatuses(key, obj(effect, "object"))) {
                    var rule = statuses.get(str(impact, "key", ""));
                    if (rule == null) continue;
                    String scope = switch (str(impact, "scope", "hit")) {
                        case "direct" -> "直接命中";
                        case "bank" -> "折射命中";
                        case "fooled" -> "误拍假弹";
                        case "return" -> "反弹击中原施法者";
                        default -> "命中敌人";
                    };
                    String timing = duration(integer(impact, "duration", 20));
                    lines.add(statusLine(scope, impact, rule, statuses, r -> num(impact, "strength", 0), 1, timing, false));
                }
            } else {
                String amounts = formula(base, ranks, effect, false);
                String line = switch (type) {
                    case "damage", "blink_strike", "chain_damage" -> {
                        double centerBonus = num(effect, "centerDamageBonus", 0);
                        String extra = centerBonus > 0
                                ? "（越靠近中心越高，中心最高提升 " + value(centerBonus * 100) + "%）"
                                : "";
                        yield who + (type.equals("blink_strike") ? " · 背袭" : type.equals("chain_damage") ? " · 连锁" : " · ")
                                + damageType(key, type) + " " + amounts + extra;
                    }
                    case "heal" -> who + " · 回复 " + amounts + " 生命";
                    case "resource" -> who + " · " + (base.applyAsDouble(1) < 0 ? "消耗 " : "回复 ")
                            + formula(r -> Math.abs(base.applyAsDouble(r)), ranks, effect, false) + " " + resource(hero);
                    case "break_shield" -> base.applyAsDouble(1) == 0 && !effect.has("perRank")
                            ? who + " · 击破全部护盾" : who + " · 最多击破 " + amounts + " 点护盾";
                    case "shield" -> who + " · 获得 " + amounts + " 点护盾" + shieldTime(effect);
                    case "remove_buff" -> {
                        String name = str(statuses.get(key), "name", "");
                        yield name.isBlank() ? "" : who + " · 移除「" + name + "」";
                    }
                    case "cleanse" -> who + " · " + switch (key) {
                        case "soft" -> "净化软控制";
                        case "control" -> "净化可解除的控制";
                        default -> "净化可解除的负面效果";
                    };
                    case "pull", "knockback", "dash", "recoil" -> {
                        String action = switch (type) {
                            case "pull" -> "被拉向中心";
                            case "knockback" -> "被击退";
                            case "recoil" -> "后跃";
                            default -> "突进";
                        };
                        boolean scaled = num(effect, "adRatio", 0) != 0 || num(effect, "apRatio", 0) != 0;
                        if (scaled) yield who + " · " + action;
                        String distance = formula(r -> MotionCurve.dashDistance(base.applyAsDouble(r)), ranks, effect, false);
                        yield who + " · " + action + (who.equals("自身") ? "，最多移动 " : "，对玩家最多移动 ") + distance + " 格";
                    }
                    case "blink" -> key.equals("return") ? "自身 · 瞬移回锚点"
                            : "自身 · 向前瞬移至多 " + amounts + " 格";
                    case "break_wall" -> "拆除前方技能生成的掩体";
                    default -> ""; // Function calls, visuals and bookkeeping do not have standalone tooltip rows.
                };
                if (!line.isEmpty()) lines.add(lead + line);
            }
        }
        // Older packs may have only one authored paragraph. Keep unspecified numeric details; drop literal repeats.
        String written = str(skill, "description", "").replaceAll("\\s+", "");
        return lines.stream().filter(line -> !written.contains(line.replaceAll("\\s+", ""))).toList();
    }

    private static String statusTime(JsonObject effect, JsonObject rule, JsonObject area) {
        if (area.has("aura")) {
            int linger = integer(obj(area, "aura"), "linger", 0);
            return linger == 0 ? "光环范围内生效" : "离开光环后保留 " + value(linger / 20.0) + " 秒";
        }
        int ticks = integer(effect, "duration", 0);
        return duration(ticks > 0 ? ticks : integer(rule, "duration", 20));
    }

    private static String duration(int ticks) {
        return "持续 " + value(ticks / 20.0) + " 秒";
    }

    private static String shieldTime(JsonObject effect) {
        return switch (str(effect, "shieldMode", "timed")) {
            case "decay" -> "，每秒衰减 " + value(num(effect, "decayPerSecond", 0)) + " 点";
            case "charges" -> "，可抵挡 " + integer(effect, "stacks", 1) + " 次攻击";
            default -> effect.has("duration") ? "，" + duration(integer(effect, "duration", 0)) : "";
        };
    }

    private static String statusLine(String who, JsonObject effect, JsonObject rule, Map<String, JsonObject> statuses,
                                     IntToDoubleFunction base, int ranks, String timing, boolean aura) {
        String mechanic = str(rule, "mechanic", "");
        var standard = statuses.get(mechanic);
        String name = str(rule, "name", "");
        if (name.isBlank()) name = str(standard, "name", "");
        if (name.isBlank()) name = "状态效果";
        boolean percent = switch (mechanic) {
            case "slow", "haste", "grievous", "weaken", "exposed", "damage_boost", "grounded", "attack_haste",
                    "attack_slow", "lifesteal", "spellvamp" -> true;
            default -> false;
        };
        IntToDoubleFunction power = r -> {
            double amount = base.applyAsDouble(r);
            return amount > 0 ? amount : num(rule, "strength", 0);
        };
        boolean damagePulse = switch (mechanic) {
            case "ignite", "poison", "wither" -> true;
            default -> false;
        };
        boolean tuned = damagePulse && (rule.has("pulseScale") || rule.has("heroMaxHealthCapRatio"));
        double scale = tuned ? num(rule, "pulseScale", 1) : 1;
        // The ignite floor competes with the complete spell formula, including AD/AP.
        String strength = formula(tuned && mechanic.equals("ignite") ? base : power, ranks, effect, percent, scale);
        double hpPct = tuned || mechanic.equals("ignite") ? num(rule, "targetMaxHealthRatio", 0) * 100 * scale : 0;
        String pctPart = hpPct > 0 ? " + " + value(hpPct) + "%目标最大生命值" : "";
        String measure = switch (mechanic) {
            case "resource_drain" -> pulseInterval(rule) + "流失 " + strength + " 点职业资源";
            case "armor_break" -> "护甲降低 " + strength + " 点";
            case "mr_break" -> "魔抗降低 " + strength + " 点";
            case "ignite" -> {
                double minFloor = num(rule, "strength", tuned ? 0 : 20);
                double perLvl = num(rule, "perLevel", 0) * scale;
                String floorPart = "最低 " + value(minFloor * scale) + (perLvl > 0 ? "（+" + value(perLvl) + "/级）" : "");
                boolean customScale = num(effect, "apRatio", 0) != 0 || num(effect, "adRatio", 0) != 0 || base.applyAsDouble(ranks) > minFloor;
                String basePart = tuned && minFloor == 0 && perLvl == 0 ? strength
                        : customScale ? "max(" + floorPart + ", " + strength + ")" : floorPart;
                yield pulseInterval(rule) + "造成 " + basePart + pctPart + " 魔法伤害";
            }
            case "wither" -> pulseInterval(rule) + "造成 " + strength + pctPart + " 魔法伤害";
            case "poison" -> "每层" + pulseInterval(rule) + "造成 " + strength + pctPart + " 魔法伤害";
            default -> percent && !aura ? strength : "";
        };
        int stacks = integer(rule, "maxStacks", 1);
        StringBuilder line = new StringBuilder(who).append(" · ").append(name);
        if (!measure.isEmpty()) line.append(" ").append(measure);
        double cap = damagePulse ? num(rule, "heroMaxHealthCapRatio", 0) : 0;
        if (cap > 0) line.append("，对英雄每层每跳的基础伤害上限为目标最大生命值的 ").append(value(cap * 100)).append("%");
        if (stacks > 1) line.append("（").append(Math.clamp(integer(effect, "stacks", 1), 1, stacks)).append(" 层，最多 ").append(stacks).append(" 层）");
        line.append("，").append(timing).append("。");
        if (!TERMS.contains(mechanic)) {
            String description = str(rule, "description", "");
            if (description.isBlank()) description = str(standard, "description", "");
            line.append(description);
        }
        return line.toString();
    }

    private static String pulseInterval(JsonObject rule) {
        int ticks = Math.max(1, integer(rule, "interval", 20));
        return ticks == 20 ? "每秒" : "每 " + value(ticks / 20.0) + " 秒";
    }

    private static String formula(IntToDoubleFunction base, int ranks, JsonObject effect, boolean percent) {
        return formula(base, ranks, effect, percent, 1);
    }

    private static String formula(IntToDoubleFunction base, int ranks, JsonObject effect, boolean percent, double scale) {
        double multiplier = (percent ? 100 : 1) * scale;
        List<String> numbers = new ArrayList<>();
        // The catalog permits long custom progressions; keep these readable at inventory width.
        for (int r = 1; r <= Math.min(8, ranks); r++) numbers.add(value(base.applyAsDouble(r) * multiplier));
        if (ranks > 8) {
            String last = value(base.applyAsDouble(ranks) * multiplier);
            if (numbers.stream().anyMatch(n -> !n.equals(last))) numbers.add("… " + last);
        }
        String result = numbers.stream().distinct().count() == 1 ? numbers.getFirst() : String.join("/", numbers);
        if (percent) result += "%";
        double ad = num(effect, "adRatio", 0) * scale, ap = num(effect, "apRatio", 0) * scale;
        if (ad != 0) result += (ad > 0 ? " +" : " −") + value(Math.abs(ad) * 100) + "%攻击力";
        if (ap != 0) result += (ap > 0 ? " +" : " −") + value(Math.abs(ap) * 100) + "%法术强度";
        return result;
    }

    private static String resource(JsonObject hero) {
        if ("piglin".equals(str(hero, "id", ""))) return "金粒";
        return switch (str(obj(hero, "resource"), "type", "")) {
            case "rage" -> "怒气";
            case "mana" -> "法力";
            case "energy" -> "能量";
            case "heat" -> "热量";
            default -> "职业资源";
        };
    }

    private static String recipient(JsonObject effect) {
        return switch (str(effect, "target", "self")) {
            case "self" -> "自身";
            case "enemy" -> "敌人";
            case "ally" -> "队友";
            default -> "目标";
        };
    }

    private static String damageType(String key, String type) {
        if ("true".equals(key)) return "真实伤害";
        if ("magic".equals(key) || key.isEmpty() && "chain_damage".equals(type)) return "魔法伤害";
        return "物理伤害";
    }

    private static String condition(JsonObject cond, JsonObject skill, Map<String, JsonObject> statuses) {
        String subject = "target".equals(str(cond, "subject", "self")) ? "目标" : "自身";
        double threshold = num(cond, "value", 1);
        return switch (str(cond, "type", "always")) {
            case "always" -> "";
            case "buff" -> {
                String name = str(statuses.get(str(cond, "key", "")), "name", "");
                if (name.isEmpty()) yield "附加效果  ";
                yield subject + "带有" + (threshold > 1 ? value(threshold) + "层" : "") + "「" + name + "」时，";
            }
            case "health_below" -> subject + "生命低于 " + value(threshold * 100) + "% 时，";
            case "resource_at_least" -> subject + "资源达到 " + value(threshold) + " 时，";
            case "distance_at_least" -> "目标距离至少 " + value(threshold) + " 格时，";
            case "distance_at_most" -> "目标距离不超过 " + value(threshold) + " 格时，";
            case "effect" -> {
                String key = str(cond, "key", ""), label = "附加效果  ";
                for (var candidate : array(skill, "effects")) {
                    var cause = candidate.getAsJsonObject();
                    if (key.isEmpty() || !key.equals(str(cause, "tag", ""))) continue;
                    label = switch (str(cause, "type", "")) {
                        case "blink_strike" -> "背袭命中后，";
                        case "damage", "chain_damage" -> "造成伤害后，";
                        case "blink" -> "瞬移成功后，";
                        case "break_wall" -> "拆除掩体后，";
                        default -> label;
                    };
                    break;
                }
                yield label;
            }
            default -> "附加效果  ";
        };
    }
}
