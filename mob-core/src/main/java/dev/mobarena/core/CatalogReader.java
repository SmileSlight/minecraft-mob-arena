package dev.mobarena.core;

import static dev.mobarena.core.Model.*;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Convert the disk format to concrete defaults and validate all internal references before
 * publishing.
 */
final class CatalogReader {
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,47}");
    private static final Pattern RESOURCE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private final JsonObject obj;
    private final String path;

    private CatalogReader(JsonElement element, String path) {
        if (element == null || !element.isJsonObject()) throw error(path, "需要 JSON 对象");
        this.obj = element.getAsJsonObject();
        this.path = path;
    }

    static Catalog read(Path file) throws IOException {
        return readRoot(object(file));
    }

    static JsonObject object(Path file) throws IOException {
        if (Files.size(file) > MAX_BYTES) throw error(file.toString(), "配置超过 8 MiB");
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return object(reader, file.toString());
        }
    }

    static JsonObject object(Reader reader, String name) throws IOException {
        JsonReader in = new JsonReader(reader);
        in.setStrictness(Strictness.STRICT);
        var root = new CatalogReader(readValue(in, 0), name);
        if (in.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT)
            throw error(name, "根对象后存在多余内容");
        return root.obj;
    }

    static Catalog readRoot(JsonObject tree) {
        CatalogReader root = new CatalogReader(tree, "$");
        root.keys("version professions buffs visuals models");
        if (!root.obj.has("version") || root.i("version", 0, 1, 1) != 1)
            throw error("version", "只支持格式 1");
        if (!root.obj.has("professions")) throw error("professions", "缺少职业映射");
        var c =
                new Catalog(
                        1,
                        root.map("professions", 256, CatalogReader::profession),
                        root.map("buffs", 512, CatalogReader::buff),
                        root.map("visuals", 512, CatalogReader::visual),
                        root.map("models", 256, CatalogReader::model));
        for (var row : c.buffs().entrySet())
            ref(c.visuals(), row.getValue().visual(), "buffs." + row.getKey() + ".visual", true);
        for (var row : c.professions().entrySet()) {
            var p = row.getValue();
            String label = "professions." + row.getKey();
            ref(c.visuals(), p.attackVisual(), label + ".attackVisual", true);
            for (var sk : p.skills().entrySet()) {
                String s = label + ".skills." + sk.getKey();
                checkCondition(c, sk.getValue().condition(), s);
                if (sk.getValue().area() != null)
                    ref(
                            c.visuals(),
                            sk.getValue().area().castVisual(),
                            s + ".area.castVisual",
                            true);
                if (sk.getValue().area() != null && sk.getValue().area().aura() != null) {
                    ref(c.buffs(), sk.getValue().area().aura().requiresBuff(), s + ".area.aura.requiresBuff", true);
                    if (sk.getValue().effects().stream().anyMatch(e -> !e.type().equals("buff")))
                        throw error(s + ".effects", "光环区域只接收持续 buff 效果；伤害/治疗请使用独立区域或 DOT 状态");
                    if (!sk.getValue().area().aura().falloff().equals("none")) {
                        Set<String> numeric = Set.of("slow", "weaken", "grievous", "attack_slow", "ignite", "poison", "wither",
                                "armor_break", "mr_break", "resource_drain", "haste", "attack_haste", "lifesteal", "spellvamp", "damage_boost", "exposed");
                        for (Effect effect : sk.getValue().effects()) {
                            Buff buff = c.buffs().get(effect.key());
                            if (buff != null && !(numeric.contains(buff.mechanic()) || buff.mechanic().equals("none") && !buff.stats().isEmpty()))
                                throw error(s + ".area.aura.falloff", "渐变光环只支持数值状态或含属性的 none；硬控/标记/免疫须用恒强光环");
                        }
                    }
                }
                if (sk.getValue().trigger().equals("variant"))
                    ref(
                            c.buffs(),
                            sk.getValue().activationBuff(),
                            s + ".activationBuff",
                            false);
                for (Effect e : sk.getValue().effects()) {
                    checkCondition(c, e.condition(), s + ".effects");
                    if (Set.of("buff", "remove_buff", "toggle_buff").contains(e.type()))
                        ref(c.buffs(), e.key(), s, false);
                    if (e.type().equals("visual")) ref(c.visuals(), e.key(), s, false);
                }
            }
        }
        return c;
    }

    private static JsonElement readValue(JsonReader in, int depth) throws IOException {
        if (depth > 48) throw error(in.getPath(), "嵌套过深");
        return switch (in.peek()) {
            case BEGIN_OBJECT -> {
                var object = new JsonObject();
                in.beginObject();
                while (in.hasNext()) {
                    String name = in.nextName();
                    if (object.has(name)) throw error(in.getPath(), "重复的键 " + name);
                    object.add(name, readValue(in, depth + 1));
                }
                in.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                var list = new JsonArray();
                in.beginArray();
                while (in.hasNext()) list.add(readValue(in, depth + 1));
                in.endArray();
                yield list;
            }
            case STRING -> new JsonPrimitive(in.nextString());
            case NUMBER -> new JsonPrimitive(in.nextDouble());
            case BOOLEAN -> new JsonPrimitive(in.nextBoolean());
            case NULL -> {
                in.nextNull();
                yield JsonNull.INSTANCE;
            }
            default -> throw error(in.getPath(), "无效的 JSON 值");
        };
    }

    private Profession profession() {
        keys(
                "name description icon hidden skins stats growth resource progression skills"
                        + " attackVisual weapon");
        List<String> skins = new ArrayList<>();
        for (JsonElement e : list("skins", 96)) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString())
                throw fail("skins", "模型 ID 必须为字符串");
            String id = id(e.getAsString(), path + ".skins");
            if (skins.contains(id)) throw fail("skins", "重复模型 " + id);
            skins.add(id);
        }
        CatalogReader r = sub("resource"), g = sub("progression");
        r.keys("type max regen");
        g.keys("maxLevel xpBase xpStep xpToNext pointsPerLevel killXp");
        var resource =
                new Resource(
                        r.choice("type", "mana", "mana energy rage none"),
                        r.n("max", 100, 0, 1e6),
                        r.n("regen", 2, 0, 1e6));
        int maxLevel = g.i("maxLevel", 20, 1, 1000);
        var thresholds = new ArrayList<Integer>();
        if (g.obj.has("xpToNext")) {
            var values = g.list("xpToNext", 999);
            if (values.size() != maxLevel - 1)
                throw g.fail("xpToNext", "需逐级填写 maxLevel − 1 项升级所需经验");
            for (var entry : values) {
                double value = number(entry, g.path + ".xpToNext[" + thresholds.size() + "]", 1, 1000000);
                if (value != Math.rint(value)) throw g.fail("xpToNext", "每级经验必须为整数");
                thresholds.add((int) value);
            }
        }
        var progress =
                new Progression(
                        maxLevel,
                        g.i("xpBase", 60, 1, 1000000),
                        g.i("xpStep", 20, 0, 100000),
                        List.copyOf(thresholds),
                        g.i("pointsPerLevel", 1, 0, 100),
                        g.i("killXp", 12, 0, 1000000));
        var skills = map("skills", 64, CatalogReader::skill);
        Set<Integer> slots = new HashSet<>();
        for (var skill : skills.values()) {
            if (skill.trigger().equals("cast") && !slots.add(skill.slot()))
                throw fail("skills", "主动技能槽位重复 " + skill.slot());
            if (skill.requiredLevel() > progress.maxLevel()) throw fail("skills", "解锁等级高于职业等级上限");
        }
        var variants = new HashSet<String>();
        for (var skill : skills.values()) {
            if (!skill.trigger().equals("variant")) continue;
            if (!slots.contains(skill.slot())) throw fail("skills", "变招缺少同槽位的基础主动技能");
            if (!variants.add(skill.slot() + "/" + skill.activationBuff()))
                throw fail("skills", "同一技能槽与状态重复绑定变招");
        }
        return new Profession(
                required("name"),
                text("description", ""),
                text("icon", "NAME_TAG"),
                bool("hidden", false),
                List.copyOf(skins),
                stats("stats"),
                stats("growth"),
                resource,
                progress,
                skills,
                text("attackVisual", ""), obj.has("weapon") ? sub("weapon").weapon() : null);
    }

    private Weapon weapon() {
        keys("model name mode projectile projectileSpeed damageType empoweredProjectile");
        String model = required("model");
        if (!model.matches("[a-z0-9_]+")) throw fail("model", "请输入原版物品 ID");
        String kinds = "arrow fireball wither_skull prismarine dragon_breath snowball slime ink";
        String projectile = choice("projectile", "arrow", kinds);
        String empowered = text("empoweredProjectile", "");
        if (!empowered.isEmpty() && !Set.of(kinds.split(" ")).contains(empowered))
            throw fail("empoweredProjectile", "未知强化弹体类型");
        return new Weapon(required("name"), model, choice("mode", "melee", "melee ranged arrow"),
                projectile, n("projectileSpeed", 3, .25, 4),
                choice("damageType", "physical", "physical magic"), empowered);
    }

    private Skill skill() {
        keys(
                "name description trigger slot maxRank requiredLevel levelStep cooldown cost"
                        + " interval area condition effects activationBuff input");
        String trigger = choice("trigger", "cast", "cast attack hurt pulse area sneak variant");
        int slot =
                (trigger.equals("cast") || trigger.equals("variant"))
                        ? i("slot", 1, 1, 4)
                        : i("slot", 0, 0, 0);
        String activationBuff = text("activationBuff", "");
        if (trigger.equals("variant")) id(activationBuff, path + ".activationBuff");
        else if (!activationBuff.isEmpty()) throw fail("activationBuff", "仅变招可指定启用状态");
        Area area = obj.has("area") && !obj.get("area").isJsonNull() ? sub("area").area() : null;
        if (area != null
                && area.anchor().equals("lock")
                && !Set.of("cast", "variant").contains(trigger)) throw fail("area", "锁定区域限主动技能或变招");
        if (trigger.equals("area") && area == null) throw fail("area", "自动范围需要区域");
        var effects = new ArrayList<Effect>();
        for (var e : list("effects", 32))
            effects.add(new CatalogReader(e, path + ".effects[" + effects.size() + "]").effect());
        if (area != null && effects.stream().anyMatch(e -> e.type().equals("chain_damage")))
            throw fail("effects", "连锁伤害需要准星单目标起点");
        if (area != null && effects.stream().anyMatch(e -> e.type().equals("blink_strike")))
            throw fail("effects", "闪袭需要准星单目标");
        if (effects.isEmpty()) throw fail("effects", "需要至少一个效果");
        if (trigger.equals("hurt") && effects.stream().anyMatch(e -> e.type().equals("fabled")))
            throw fail("effects", "受击触发不能调用外部 Fabled 技能，以免外部伤害反复触发");
        return new Skill(
                required("name"),
                text("description", ""),
                trigger,
                slot,
                i("maxRank", 5, 1, 100),
                i("requiredLevel", 1, 1, 1000),
                i("levelStep", 1, 0, 1000),
                n("cooldown", 0, 0, 86400),
                n("cost", 0, 0, 1e6),
                i("interval", 20, 1, 72000),
                area,
                sub("condition").condition(0),
                List.copyOf(effects),
                activationBuff,
                choice("input", "aimed", "instant_buff aimed instant_area"));
    }

    private Area area() {
        keys(
                "shape anchor radius length angle speed duration every hit path outline delay"
                        + " castVisual innerRadius centerRadius range obstacle originHeight aura");
        String anchor = choice("anchor", "fixed", "fixed follow projectile path ground lock");
        double originHeight = n("originHeight", -1, 0, 4);
        if (originHeight >= 0 && (anchor.equals("ground") || anchor.equals("lock")))
            throw fail("originHeight", "脚底上方的施法高度只适用于从施法者起手的区域");
        int duration = i("duration", 1, 1, 1200);
        if (obj.has("aura") && duration < 2) throw fail("duration", "持续光环至少需要 2 tick");
        List<Waypoint> points = new ArrayList<>();
        int previous = -1;
        for (var raw : list("path", 24)) {
            var p = new CatalogReader(raw, path + ".path[" + points.size() + "]");
            p.keys("tick x y z");
            int tick = p.i("tick", 0, 0, duration - 1);
            var point =
                    new Waypoint(
                            tick, p.n("x", 0, -32, 32), p.n("y", 0, -32, 32), p.n("z", 0, -32, 32));
            if (tick <= previous) throw fail("path", "关键帧时间必须递增");
            if (points.isEmpty()
                    && (tick != 0 || point.x() != 0 || point.y() != 0 || point.z() != 0))
                throw fail("path", "第一帧必须是 tick 0 的原点");
            points.add(point);
            previous = tick;
        }
        if (anchor.equals("path") && points.size() < 2) throw fail("path", "自定义轨迹至少需要两个关键帧");
        String obstacle = choice("obstacle", "stop", "stop return");
        if (obstacle.equals("return")) {
            if (!anchor.equals("path") || points.size() != 3)
                throw fail("obstacle", "遇墙折返需要起点、折返点、起点三帧");
            var turn = points.get(1);
            var last = points.get(2);
            if ((turn.x() == 0 && turn.y() == 0 && turn.z() == 0)
                    || last.x() != 0 || last.y() != 0 || last.z() != 0)
                throw fail("path", "遇墙折返的第二帧须离开原点，第三帧须返回原点");
        }
        String outline = text("outline", "");
        if (!outline.isEmpty() && !outline.matches("#[a-fA-F0-9]{6}"))
            throw fail("outline", "需要 #RRGGBB 或空字符串");
        String shape = choice("shape", "sphere", "sphere cone line ring cross");
        double radius = n("radius", 3, 0.05, 32);
        if (shape.equals("cross") && n("length", 6, .05, 48) < radius)
            throw fail("length", "十字臂长须不小于半宽");
        double innerRadius = n("innerRadius", radius * .5, 0, 32);
        if (shape.equals("ring") && (innerRadius <= 0 || innerRadius >= radius))
            throw fail("innerRadius", "圆环内半径须大于 0 且小于外半径");
        double centerRadius = n("centerRadius", 0, 0, 32);
        if (centerRadius > 0 && (!shape.equals("ring") || centerRadius >= innerRadius))
            throw fail("centerRadius", "中央柱半径须小于环带内半径，且只适用于圆环");
        if (text("hit", "once").equals("per_leg") && !anchor.equals("path"))
            throw fail("hit", "分段命中仅适用于关键帧路径");
        return new Area(
                shape,
                anchor,
                radius,
                n("length", 6, 0.05, 48),
                n("angle", 75, 1, 360),
                n("speed", .35, 0, 4),
                duration,
                i("every", 1, 1, 1200),
                choice("hit", "once", "once repeat per_leg"),
                obstacle,
                List.copyOf(points),
                outline,
                i("delay", 0, 0, duration - 1),
                text("castVisual", ""),
                innerRadius,
                n("range", 12, .5, 32),
                originHeight, centerRadius, obj.has("aura") ? sub("aura").aura() : null);
    }

    private Aura aura() {
        keys("falloff minMultiplier steps linger requiresBuff");
        String required = text("requiresBuff", "");
        if (!required.isEmpty()) id(required, path + ".requiresBuff");
        return new Aura(choice("falloff", "none", "none linear steps"),
                n("minMultiplier", 0, 0, 1), i("steps", 3, 1, 8), i("linger", 0, 0, 1200), required);
    }

    private Condition condition(int depth) {
        if (depth > 10) throw fail("children", "条件最多嵌套 10 层");
        keys("type subject key value children");
        String type =
                choice(
                        "type",
                        "always",
                        "always all any not buff effect health_below resource_at_least"
                                + " level_at_least chance sprinting looking_at distance_at_least surface_tag");
        List<Condition> children = new ArrayList<>();
        for (var e : list("children", 32))
            children.add(
                    new CatalogReader(e, path + ".children[" + children.size() + "]")
                            .condition(depth + 1));
        if (type.equals("not") && children.size() != 1) throw fail("children", "not 必须有一个子条件");
        if (Set.of("all", "any").contains(type) && children.isEmpty())
            throw fail("children", "组合条件不能留空");
        if (!Set.of("all", "any", "not").contains(type) && !children.isEmpty())
            throw fail("children", "只有逻辑节点支持子条件");
        String key = text("key", "");
        if (Set.of("buff", "effect").contains(type)) id(key, path + ".key");
        if (type.equals("surface_tag")) resourceId(key);
        boolean ratio = type.equals("health_below") || type.equals("chance");
        double value = n("value", 1, 0, ratio ? 1 : 1e7);
        if (Set.of("effect", "buff").contains(type) && (value != Math.rint(value) || value < 1))
            throw fail("value", "层数和记录窗口必须为正整数");
        if (type.equals("looking_at") && (value < 1 || value > 90)) throw fail("value", "凝视半角为 1 到 90 度");
        String subject = choice("subject", "self", "self target");
        if (type.equals("distance_at_least") && !subject.equals("target"))
            throw fail("subject", "距离条件需要目标");
        return new Condition(type, subject, key, value, List.copyOf(children));
    }

    private Effect effect() {
        keys("type target key tag amount perRank adRatio apRatio duration stacks condition shieldMode decayPerSecond");
        String type =
                choice(
                        "type",
                        "damage",
                        "damage heal shield buff remove_buff dash knockback resource visual slow blink blink_strike"
                                + " fabled terrain break_wall break_shield toggle_buff pull recoil chain_damage function cleanse");
        String key = text("key", Set.of("damage", "chain_damage", "blink_strike").contains(type) ? "physical" : "");
        if (Set.of("damage", "chain_damage", "blink_strike").contains(type)
                && !Set.of("physical", "magic", "true").contains(key)) throw fail("key", "无效伤害类型");
        if (type.equals("function")) resourceId(key);
        if (type.equals("cleanse") && !Set.of("all", "soft", "control", "debuff").contains(key))
            throw fail("key", "净化类型可选 all、soft、control、debuff");
        if (type.equals("fabled") && key.isBlank()) throw fail("key", "请填写 Fabled 技能名");
        String target = choice("target", "target", "self target enemy ally");
        if (type.equals("break_shield") && !target.equals("enemy"))
            throw fail("target", "击破护盾需要敌方目标");
        if (type.equals("chain_damage") && !target.equals("enemy"))
            throw fail("target", "连锁伤害需要敌方目标");
        if ((type.equals("terrain") || type.equals("toggle_buff")) && !target.equals("self"))
            throw fail("target", "地形与姿态效果须以自身为目标");
        if (type.equals("break_wall") && !target.equals("self")) throw fail("target", "拆墙需要自身施法");
        if (type.equals("recoil") && !target.equals("self")) throw fail("target", "后坐力目标须为自身");
        if (type.equals("blink_strike") && !target.equals("enemy"))
            throw fail("target", "闪袭需要直接的敌方目标");
        if (type.equals("blink")) {
            if (!target.equals("self") || !Set.of("forward", "depart", "return").contains(key))
                throw fail("key", "闪现目标为自身，key 可用 forward、depart 或 return");
            if (key.equals("depart") && i("duration", 0, 0, 72000) < 1)
                throw fail("duration", "留下返程锚点须填写正数持续时间");
        }
        if (type.equals("pull") && target.equals("self")) throw fail("target", "牵引目标须为其他实体");
        if (type.equals("terrain")) {
            if (!Set.of("prismarine", "dark_prismarine", "packed_ice", "obsidian").contains(key))
                throw fail("key", "地形材质可选 prismarine、dark_prismarine、packed_ice、obsidian");
            if (!obj.has("duration")) throw fail("duration", "临时地形需要时长");
            i("duration", 0, 1, 1200);
        }
        String mode = choice("shieldMode", "timed", "timed decaying charges");
        if (!type.equals("shield") && (obj.has("shieldMode") || obj.has("decayPerSecond")))
            throw fail("shieldMode", "护盾模式只适用于 shield");
        double decay = n("decayPerSecond", 0, 0, 1e6);
        if (mode.equals("decaying") != (decay > 0))
            throw fail("decayPerSecond", "仅衰减盾需要每秒正数流失值");
        if (!mode.equals("timed") && i("duration", 0, 0, 72000) != 0)
            throw fail("duration", "灰盾和金盾无固定时长，请移除 duration");
        String tag = text("tag", "");
        if (!tag.isEmpty()) id(tag, path + ".tag");
        return new Effect(
                type,
                target,
                key,
                tag,
                n("amount", 0, -1e6, 1e6),
                n("perRank", 0, -1e6, 1e6),
                n("adRatio", 0, -1000, 1000),
                n("apRatio", 0, -1000, 1000),
                i("duration", 0, 0, 72000),
                i("stacks", 1, 1, 100), mode, decay, sub("condition").condition(0));
    }

    private Buff buff() {
        keys("name maxStacks duration stats description kind mechanic strength visual color icon priority tenacity interval");
        String mechanic = choice("mechanic", "none", SkillStatus.MECHANICS);
        Map<String, Double> modifiers = stats("stats");
        String kind = choice("kind", modifiers.values().stream().anyMatch(value -> value < 0) ? "debuff" : "buff",
                "buff debuff form mark");
        String color = text("color", kind.equals("debuff") ? "#DB716D" : "#86D5B2");
        if (!color.matches("#[A-Fa-f0-9]{6}")) throw fail("color", "需要 #RRGGBB");
        String icon = text("icon", "PAPER");
        // Pre-copper-chain catalogs use the former name of the iron chain.
        if (icon.equalsIgnoreCase("CHAIN") || icon.equalsIgnoreCase("minecraft:chain")) icon = "IRON_CHAIN";
        var material = org.bukkit.Material.matchMaterial(icon);
        if (material == null || !material.isItem() || material.isAir()) throw fail("icon", "无效物品类型：" + icon);
        return new Buff(
                required("name"),
                i("maxStacks", 1, 1, 100),
                i("duration", 80, 1, 72000),
                modifiers, text("description", ""), kind, mechanic,
                n("strength", 0, 0, 1e6), text("visual", ""), color, icon,
                i("priority", 20, 0, 100), bool("tenacity", SkillStatus.isControl(mechanic)),
                i("interval", 20, 1, 1200));
    }

    private Visual visual() {
        keys("name particle color sound pattern count size duration");
        String color = text("color", "#BD78FB");
        if (!color.matches("#[A-Fa-f0-9]{6}")) throw fail("color", "需要 #RRGGBB");
        return new Visual(
                required("name"),
                text("particle", "dust"),
                color,
                text("sound", ""),
                choice("pattern", "burst", "burst ring beam"),
                i("count", 12, 1, 64),
                n("size", 1, .05, 4),
                i("duration", 8, 1, 200));
    }

    private JsonObject model() {
        keys("parts");
        CatalogReader parts = sub("parts");
        if (parts.obj.isEmpty()) throw fail("parts", "至少一个部件");
        int total = 0;
        for (String key : parts.obj.keySet()) {
            id(key, parts.path);
            var part = parts.sub(key);
            part.keys("pivot motion voxels");
            if (part.obj.has("pivot")) part.point("pivot");
            var motion = part.sub("motion");
            motion.keys("axis degrees period phase");
            motion.choice("axis", "y", "x y z");
            motion.n("degrees", 0, -180, 180);
            motion.i("period", 40, 4, 1200);
            motion.n("phase", 0, -360, 360);
            var rows = part.list("voxels", 96);
            if (rows.isEmpty()) throw part.fail("voxels", "部件不能为空");
            total += rows.size();
            if (total > 96) throw fail("parts", "一个模型最多 96 块");
            for (int i = 0; i < rows.size(); i++) {
                var row = new CatalogReader(rows.get(i), part.path + ".voxels[" + i + "]");
                row.keys("at size block");
                row.point("at");
                row.required("block");
                row.n("size", .125, .015625, 4);
            }
        }
        return obj.deepCopy();
    }

    private void point(String key) {
        var arr = list(key, 3);
        if (arr.size() != 3) throw fail(key, "需要三个坐标");
        for (var e : arr) number(e, path + "." + key, -12, 12);
    }

    private Map<String, Double> stats(String key) {
        var s = sub(key);
        Map<String, Double> result = new LinkedHashMap<>();
        if (s.obj.size() > 96) throw fail(key, "属性超过 96 项");
        for (var e : s.obj.entrySet())
            result.put(
                    id(e.getKey(), s.path),
                    number(e.getValue(), s.path + "." + e.getKey(), -1e6, 1e6));
        return Collections.unmodifiableMap(result);
    }

    private static void checkCondition(Catalog c, Condition condition, String label) {
        if (condition.type().equals("buff"))
            ref(c.buffs(), condition.key(), label + ".condition", false);
        for (var child : condition.children()) checkCondition(c, child, label);
    }

    private static void ref(Map<String, ?> values, String key, String path, boolean optional) {
        if (!(optional && key.isEmpty()) && !values.containsKey(key))
            throw error(path, "引用不存在 " + key);
    }

    private <T> Map<String, T> map(String key, int limit, Function<CatalogReader, T> parse) {
        CatalogReader s = sub(key);
        Map<String, T> result = new LinkedHashMap<>();
        if (s.obj.size() > limit) throw fail(key, "定义过多，上限 " + limit);
        for (String name : s.obj.keySet()) result.put(id(name, s.path), parse.apply(s.sub(name)));
        return Collections.unmodifiableMap(result);
    }

    private CatalogReader sub(String key) {
        return new CatalogReader(obj.has(key) ? obj.get(key) : new JsonObject(), path + "." + key);
    }

    private JsonArray list(String key, int max) {
        if (!obj.has(key)) return new JsonArray();
        var e = obj.get(key);
        if (!e.isJsonArray() || e.getAsJsonArray().size() > max)
            throw fail(key, "需要长度不超过 " + max + " 的数组");
        return e.getAsJsonArray();
    }

    private String required(String key) {
        String value = text(key, "");
        if (value.isBlank()) throw fail(key, "不能为空");
        return value;
    }

    private String text(String key, String def) {
        if (!obj.has(key)) return def;
        var e = obj.get(key);
        if (!e.isJsonPrimitive()
                || !e.getAsJsonPrimitive().isString()
                || e.getAsString().length() > 2048) throw fail(key, "需要字符串，最多 2048 字符");
        return e.getAsString();
    }

    private String choice(String key, String def, String choices) {
        String result = text(key, def);
        if (!List.of(choices.split(" ")).contains(result)) throw fail(key, "可选项 " + choices);
        return result;
    }

    private boolean bool(String key, boolean def) {
        if (!obj.has(key)) return def;
        var e = obj.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) throw fail(key, "期待布尔值");
        return e.getAsBoolean();
    }

    private int i(String key, int def, int min, int max) {
        double d = n(key, def, min, max);
        if (Math.rint(d) != d) throw fail(key, "期待整数");
        return (int) d;
    }

    private double n(String key, double def, double min, double max) {
        return obj.has(key) ? number(obj.get(key), path + "." + key, min, max) : def;
    }

    private static double number(JsonElement e, String path, double min, double max) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) throw error(path, "期待数字");
        double d = e.getAsDouble();
        if (!Double.isFinite(d) || d < min || d > max)
            throw error(path, "允许范围 " + min + " 到 " + max);
        return d;
    }

    private void keys(String allowed) {
        var names = List.of(allowed.split(" "));
        for (String k : obj.keySet()) if (!names.contains(k)) throw fail(k, "未知字段");
    }

    private static String id(String key, String path) {
        if (!ID.matcher(key).matches()) throw error(path, "不合法的 ID " + key);
        return key;
    }

    private void resourceId(String value) {
        if (value.length() > 256 || !RESOURCE.matcher(value).matches())
            throw fail("key", "请填写静态命名空间资源 ID，例如 mobarena:skills/crystal_pulse");
    }

    private IllegalArgumentException fail(String key, String msg) {
        return error(path + "." + key, msg);
    }

    private static IllegalArgumentException error(String path, String msg) {
        return new IllegalArgumentException(path + " — " + msg);
    }
}
