package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Named UI resources projected only from the current authoritative actor, statuses and owned summons. */
public final class HeroResourceView {
    private static final int MAX_TARGETS = 8;
    private HeroResourceView() {}

    static void write(JsonObject out, ServerPlayer player) {
        var resources = new JsonArray();
        var actor = ArenaServer.combat(player);
        if (actor != null && ArenaServer.active(player)) {
            var skills = actor.skills();
            long now = ArenaServer.now();
            switch (actor.heroId) {
                case "pillager" -> {
                    var magazine = actor.pillager().view(now);
                    var row = item("pillager_magazine", "四膛灾厄弹仓", "segments", magazine.remaining(), magazine.capacity(),
                            magazine.remaining() == 1, "#C7D5DE", "PillagerRuntime.magazine");
                    row.addProperty("primary", true);
                    row.addProperty("segmentCount", magazine.capacity());
                    row.addProperty("state", magazine.reloadTicksLeft() > 0 ? "reload" : magazine.remaining() == 1 ? "finale" : "loaded");
                    row.addProperty("remainingTicks", magazine.reloadTicksLeft());
                    row.addProperty("durationTicks", magazine.reloadTicks());
                    row.addProperty("bonusPercent", magazine.nextShotBoost() * 100);
                    text(row, "前三发散矢，最后一发终章礼炮；空仓后自动换弹。",
                            "银色槽为散矢，红金槽为最后一发礼炮。换弹期间可以移动和施法。"
                                    + (magazine.nextShotBoost() > 0 ? "下一发受到「滑步快装」强化。" : ""));
                    resources.add(row);
                    if (magazine.salvo()) {
                        var salvo = item("pillager_salvo", "灾厄谢幕礼炮", "segments", magazine.salvoRounds(), magazine.salvoCapacity(),
                                magazine.salvoRounds() == 1, "#E87252", "PillagerRuntime.salvo");
                        salvo.addProperty("segmentCount", magazine.salvoCapacity());
                        salvo.addProperty("state", "deployed");
                        salvo.addProperty("remainingTicks", magazine.salvoTicksLeft());
                        text(salvo, "左键每次发射一炮，再按大招键收炮。", "架炮时无法移动。硬控制会打断架炮。");
                        resources.add(salvo);
                    }
                }
                case "creeper", "charged_creeper", "piglin_brute" -> {
                    double value = actor.resource();
                    double empower = actor.heroId.equals("piglin_brute") ? threshold(actor.hero, "full_anger", 85)
                            : effectResourceThreshold(obj(obj(actor.hero, "skills"), "defuse"), 85);
                    String resLabel = actor.heroId.equals("charged_creeper") ? "电能"
                            : actor.heroId.equals("creeper") ? "火药" : "怒气";
                    String resColor = actor.heroId.equals("charged_creeper") ? "#1B56FF"
                            : actor.heroId.equals("creeper") ? "#4A4F57" : "#EFAC62";
                    var row = item(actor.heroId + "_rage", resLabel, "bar", value, actor.maximumResource(), value >= empower,
                            resColor, "ArenaCombat.resource:rage");
                    row.addProperty("groundRing", true);
                    primary(row, actor, now);
                    row.add("thresholds", thresholds(empower));
                    if (actor.heroId.equals("creeper")) row.add("tickSeparators", thresholds(50));
                    String shortDesc = actor.heroId.equals("charged_creeper") ? "攻击或受击积攒电能，电能增长时伴随雷击，达到阈值强化技能。"
                            : actor.heroId.equals("creeper") ? "攻击、受击或突进积攒火药，达到阈值强化技能。"
                            : "攻击或受击积攒怒气，达到阈值强化技能。";
                    String detailDesc = "达到" + rounded(empower) + "点" + resLabel + "后，"
                            + (actor.heroId.equals("piglin_brute") ? "获得赤金狂呼。" : "此时施放" + (actor.heroId.equals("creeper") ? "「增压气壳」" : "「泄压雷障」") + "可强化下一次大招。");
                    text(row, shortDesc, detailDesc);
                    resources.add(row);
                }
                case "ravager" -> {
                    double momentum = skills.roleE().ravagerMomentum();
                    double rate = skills.roleE().ravagerMomentumRate();
                    var row = item("ravager_momentum", "摧城冲势", "bar", momentum, 100,
                            momentum >= 100, momentum >= 100 ? "#FF9A36" : "#D89A48", "V8RoleERuntime.ravagerMomentum");
                    row.addProperty("groundRing", true);
                    row.add("thresholds", thresholds(25, 50, 75));
                    row.addProperty("enabled", skills.resourceSkillEnabled("cracks"));
                    row.addProperty("regenPer5", Math.max(0, rate) * 5);
                    row.addProperty("decayPer5", Math.max(0, -rate) * 5);
                    text(row, "奔行、挑击与冲撞积势，满势强化下一次普攻或撞击。", "冲势上限100；纯移动每秒积攒10点，停步2秒后每秒衰减10点。挑击每命中一名敌方英雄获得25点，重蹄冲撞每命中一人获得20点，呼朋唤友自身每命中一人获得25点。满势普攻或撞击消耗全部冲势，附加伤害与小幅击退。");
                    resources.add(row);
                }
                case "skeleton_horse_rider" -> {
                    double momentum = skills.riderMomentum();
                    var row = item("rider_inertia", "驰骋势能", "bar", momentum * 100, 100,
                            momentum >= 1, "#D2F9FF", "V8RoleERuntime.riderMomentum");
                    row.addProperty("groundRing", true);
                    row.addProperty("primary", false);
                    row.addProperty("mounted", true);
                    row.addProperty("bonusPercent", finite((skills.riderAttackMultiplier() - 1) * 100));
                    row.add("thresholds", thresholds(50, 100));
                    text(row, "技能与奔跑积势，势能提供0至35%攻击力。", "纯移动每秒积攒8点，最多到50；「燎原旋矛」「幽冥掷矛」与「亡骑震蹄」命中可突破至100。满势首次普攻或技能命中附加14点破甲，受到硬控时势能立即清零。当前攻击力增幅为" + rounded((skills.riderAttackMultiplier() - 1) * 100) + "%。势能与能量分别结算。");
                    resources.add(row);
                }
                case "blaze" -> {
                    double heat = actor.resource();
                    double hot = threshold(actor.hero, "heat_indicator_v6", 50), overheat = threshold(actor.hero, "cage", 90);
                    var row = item("blaze_heat", "热量", "bar", heat, actor.maximumResource(), heat >= overheat,
                            heat >= overheat ? "#FF5A3F" : heat >= hot ? "#FF9C44" : "#F8CF79", "ArenaCombat.resource:heat");
                    row.addProperty("groundRing", true);
                    primary(row, actor, now);
                    row.add("thresholds", thresholds(hot, overheat));
                    row.addProperty("state", heat >= overheat ? "overheat" : heat >= hot ? "hot" : "cool");
                    text(row, "施法升温，散热后再战；高热有反噬风险。", "达到" + rounded(hot) + "点热量时技能伤害提高。达到" + rounded(overheat) + "点时灼伤自身并排出热量。");
                    resources.add(row);
                }
                case "piglin" -> {
                    double gold = actor.resource(), step = 20;
                    var row = item("piglin_battle_gold", "战斗金粒", "bar", gold, actor.maximumResource(), gold >= step,
                            "#F1CB56", "ArenaCombat.resource:piglin_battle_gold");
                    row.addProperty("groundRing", true);
                    primary(row, actor, now);
                    row.addProperty("segmentCount", 5);
                    row.addProperty("stacks", Math.clamp((int)Math.floor(gold / step), 0, 5));
                    row.add("thresholds", thresholds(20, 40, 60, 80, 100));
                    text(row, "普攻击杀赚金粒，易物或清算支付金粒。", "战斗金粒与商店金币完全独立。每满20点对应一档「堡垒大清算」；对黄金悬赏的目标发动清算时，会消耗全部金粒。");
                    resources.add(row);
                }
                case "panda" -> {
                    String key = "panda_tai_chi_v6";
                    int maximum = maximumStacks(key, 3), count = ArenaStatuses.stacks(player, key);
                    var row = item("panda_tai_chi", "太极劲", "segments", count, maximum, count >= maximum,
                            statusColor(key, "#E1CE9C"), "status:panda_tai_chi_v6");
                    row.addProperty("groundRing", true);
                    status(row, player, key, count, maximum);
                    text(row, "受近敌攻击积劲，满劲后反手出拳。", "当前" + count + "/" + maximum + "层；满层后下一次普攻释放太极重拳并消耗全部层数。");
                    resources.add(row);
                }
                case "chicken_jockey" -> {
                    var passive = obj(obj(actor.hero, "skills"), "frenzy");
                    JsonObject summon = new JsonObject();
                    for (var entry : arr(passive, "effects")) if (entry.getAsJsonObject().has("summonStacks")) {
                        summon = obj(entry.getAsJsonObject(), "summonStacks"); break;
                    }
                    double radius = num(summon, "radius", 14);
                    int maximum = Math.clamp(integer(summon, "max", 5), 1, 8);
                    int actual = skills.ownedSummonCount(str(summon, "type", "minecraft:chicken"), radius, now);
                    var row = item("chicken_flock", "疾羽风行", "counter", Math.min(actual, maximum), maximum,
                            actual >= maximum, "#EABE6F", "ArenaSummons.count:owned_chickens");
                    row.addProperty("actualCount", actual); row.addProperty("radius", radius);
                    row.addProperty("segmentCount", maximum); row.addProperty("statusKey", "chicken_flock_v6");
                    text(row, "自己的近距战鸡强化移速与攻速。", "周围" + rounded(radius) + "格内，每只自己召唤的存活战鸡提供一层加成，最多" + maximum + "层。当前范围内共有" + actual + "只。");
                    resources.add(row);
                }
                case "stray" -> {
                    int every = Math.clamp(integer(obj(obj(actor.hero, "skills"), "frost_third_hit"), "attackEvery", 3), 1, 16);
                    int progress = (int)Math.floorMod(skills.basicHitCount(), every);
                    boolean enabled = ArenaServer.level(player) > 0 && !ArenaStatuses.has(player, "break_passive");
                    var row = item("stray_frost_cycle", "凛霜吐息", "segments", progress, every,
                            enabled && progress == every - 1, "#A6E7F6", "ArenaSkills.basicHits%attackEvery");
                    row.addProperty("segmentCount", every); row.addProperty("hitsUntilProc", every - progress);
                    row.addProperty("enabled", enabled);
                    text(row, "每第三次有效普攻命中附加寒霜减速。", "当前有效普攻周期" + progress + "/" + every + "，再命中" + (every - progress) + "次触发寒霜。");
                    resources.add(row);
                }
                case "mutant_zombie" -> {
                    String key = "mutant_zombie_frenzy_v6";
                    int maximum = maximumStacks(key, 2), count = ArenaStatuses.stacks(player, key);
                    var row = item("mutant_frenzy", "巨躯狂化", "segments", count, maximum, count >= maximum,
                            statusColor(key, "#A5C66B"), "status:mutant_zombie_frenzy_v6");
                    status(row, player, key, count, maximum);
                    text(row, "付出生命积累狂化，层数独立计时。", "当前" + count + "/" + maximum + "层。每层提高韧性，并根据已损失的生命持续回复。");
                    resources.add(row);
                }
                case "iron_golem" -> {
                    int steps = skills.healthResistanceSteps();
                    var row = item("golem_damage_stage", "百炼裂躯", "segments", steps, 4, steps >= 4,
                            "#BBD3BC", "ArenaSkills.healthResistanceSteps");
                    row.addProperty("segmentCount", 4);
                    row.addProperty("bonusArmor", finite(skills.healthResistance("armor")));
                    row.addProperty("bonusMagicResist", finite(skills.healthResistance("magicResist")));
                    row.add("thresholds", thresholds(20, 40, 60, 80));
                    text(row, "每损失20%生命增加一阶耐久裂纹。", "当前" + steps + "/4阶。护甲加成" + rounded(skills.healthResistance("armor")) + "，魔抗加成" + rounded(skills.healthResistance("magicResist")) + "。");
                    resources.add(row);
                }
                case "warden" -> targets(resources, player, actor.hero, "sculk_echo", "声纹", 3,
                        "叠满声纹后可触发强化追猎或音爆。", "敌人身上有两层声纹时可被「循声索命」拉回，三层时可被「贯岩灭世音爆」锁定。净化负面状态可清除声纹。");
                case "cave_spider" -> targets(resources, player, actor.hero, "poison", "毒伤", 4,
                        "敌方毒层越高，毒爆联动越强。", "毒伤最多叠加四层。叠满后使敌人受到破坏和重伤，净化负面状态可清除毒伤。");
                default -> { }
            }
        }
        out.addProperty("heroResourcesVersion", 1);
        out.add("heroResources", resources);
    }

    private static JsonObject item(String id, String name, String kind, double value, double maximum,
                                   boolean ready, String color, String source) {
        var row = new JsonObject();
        row.addProperty("id", id); row.addProperty("name", name); row.addProperty("kind", kind);
        row.addProperty("value", finite(value)); row.addProperty("max", finite(maximum));
        row.addProperty("ready", ready); row.addProperty("color", color); row.addProperty("source", source);
        row.addProperty("primary", false); row.addProperty("regenPer5", 0); row.addProperty("decayPer5", 0);
        row.addProperty("remainingTicks", 0);
        return row;
    }

    private static void primary(JsonObject row, ArenaCombat actor, long now) {
        double rate = actor.resourceRegeneration(now);
        row.addProperty("primary", true);
        row.addProperty("regenPer5", finite(Math.max(0, rate) * 5));
        row.addProperty("decayPer5", finite(Math.max(0, -rate) * 5));
    }

    private static void status(JsonObject row, LivingEntity target, String key, int count, int maximum) {
        row.addProperty("statusKey", key); row.addProperty("stacks", count);
        row.addProperty("maxStacks", maximum); row.addProperty("segmentCount", maximum);
        row.addProperty("remainingTicks", ArenaStatuses.remainingTicks(target, key));
    }

    private static void text(JsonObject row, String summary, String details) {
        row.addProperty("summary", summary); row.addProperty("details", details);
    }

    private static int maximumStacks(String key, int fallback) {
        return Math.clamp(integer(ArenaCatalog.snapshot().buff(key), "maxStacks", fallback), 1, 64);
    }

    private static String statusColor(String key, String fallback) {
        return str(ArenaCatalog.snapshot().buff(key), "color", fallback);
    }

    private static JsonArray thresholds(double... values) {
        var out = new JsonArray(); for (double value : values) out.add(finite(value)); return out;
    }

    private static double threshold(JsonObject hero, String skillId, double fallback) {
        return minimumResourceCondition(obj(obj(obj(hero, "skills"), skillId), "condition"), fallback);
    }

    private static double minimumResourceCondition(JsonObject condition, double fallback) {
        if (str(condition, "type", "").equals("resource_at_least")) return num(condition, "value", fallback);
        if (!str(condition, "type", "").equals("all")) return fallback;
        for (var child : arr(condition, "children")) {
            var rule = child.getAsJsonObject();
            if (str(rule, "type", "").equals("resource_at_least")) return num(rule, "value", fallback);
        }
        return fallback;
    }

    private static double effectResourceThreshold(JsonObject skill, double fallback) {
        for (var entry : arr(skill, "effects")) {
            var condition = obj(entry.getAsJsonObject(), "condition");
            if (str(condition, "type", "").equals("cast_resource_at_least")) return num(condition, "value", fallback);
        }
        return fallback;
    }

    private static void targets(JsonArray resources, ServerPlayer player, JsonObject hero, String key, String name,
                                int fallbackMaximum, String summary, String details) {
        double range = Math.max(12, ArenaServer.stat(player, "attack_range"));
        for (var row : obj(hero, "skills").entrySet()) {
            var skill = row.getValue().getAsJsonObject();
            range = Math.max(range, num(obj(skill, "area"), "range", num(skill, "targetRange", 0)));
            range = Math.max(range, num(obj(skill, "area"), "radius", 0));
        }
        final double radius = Math.clamp(range, 1, 32);
        LivingEntity selected = AutoAimControl.enabled(player) ? ServerAutoTarget.nearest(player, radius) : ArenaFields.aim(player, radius);
        if (!ServerAutoTarget.visible(player, selected)) selected = null;
        final LivingEntity focus = selected;
        var nearby = new ArrayList<>(player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                target -> player.distanceToSqr(target) <= radius * radius && ArenaStatuses.stacks(target, key) > 0
                        && ServerAutoTarget.visible(player, target)));
        var ownProjections = new java.util.HashMap<LivingEntity, JsonObject>();
        nearby.removeIf(target -> {
            JsonObject own = ArenaStatuses.privateMarkProjection(target).get(player);
            if (own == null || !obj(own, "counts").has(key)) return true;
            ownProjections.put(target, own);
            return false;
        });
        if (focus != null && !nearby.contains(focus)) {
            JsonObject own = ArenaStatuses.privateMarkProjection(focus).get(player);
            if (own != null && obj(own, "counts").has(key)) { nearby.add(focus); ownProjections.put(focus, own); }
        }
        nearby.sort(Comparator.<LivingEntity, Boolean>comparing(target -> target != focus)
                .thenComparing(target -> !(target instanceof ServerPlayer)).thenComparingDouble(player::distanceToSqr)
                .thenComparingInt(LivingEntity::getId));
        int maximum = maximumStacks(key, fallbackMaximum);
        for (LivingEntity target : nearby.subList(0, Math.min(MAX_TARGETS, nearby.size()))) {
            JsonObject own = ownProjections.get(target);
            int count = integer(obj(own, "counts"), key, 0);
            var row = item(key, name, "target", count, maximum, count >= maximum,
                    statusColor(key, key.equals("poison") ? "#70BA63" : "#D8C080"), "status:target:" + key);
            status(row, target, key, count, maximum);
            row.addProperty("remainingTicks", Math.max(0, obj(own, "until").get(key).getAsLong() - ArenaServer.now()));
            row.addProperty("private", true);
            row.addProperty("targetEntity", target.getId()); row.addProperty("targetName", target.getDisplayName().getString());
            row.addProperty("targetHero", target instanceof ServerPlayer enemy ? ArenaServer.heroId(enemy)
                    : BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath());
            row.addProperty("selected", target == focus);
            text(row, summary, details + "标记仅展示当前租约中归属于自己的层数和最晚到期，不包含其他来源的独立层数。");
            resources.add(row);
        }
    }

    private static double finite(double value) { return Double.isFinite(value) ? value : 0; }
    private static String rounded(double value) { return String.format(java.util.Locale.ROOT, "%.1f", finite(value)).replaceFirst("\\.0$", ""); }
}
