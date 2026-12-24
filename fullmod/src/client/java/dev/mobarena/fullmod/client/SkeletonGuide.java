package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.AutoAimToken;
import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillValues;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

/** Inventory, selection and combat all describe the validated server catalog. */
final class SkeletonGuide {
    private static final int TITLE = 0xedcd8c, CATEGORY = 0x8ea8ae, DESCRIPTION = 0xe6e5d9;
    private static final int STAT = 0x90c8dc, DETAIL = 0xc7d0c9, HINT = 0x9c967f;
    static final int NUMBER = 0xf3cf7b, BUFF = 0x7edab3, DEBUFF = 0xf39999;
    private static final String SIGNED_NUMBER = "[+−-]?\\d+(?:\\.\\d+)?";
    private static final String NUMBER_PATTERN = SIGNED_NUMBER + "(?:[/／]" + SIGNED_NUMBER + ")*%?";
    private static final Pattern RANK_VALUES = Pattern.compile("(?<![0-9.+−/／-])" + SIGNED_NUMBER
            + "(?:[/／]" + SIGNED_NUMBER + ")+(?![0-9./／])");
    private static final DecimalFormat VALUE = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final Pattern WRAP_TOKEN = Pattern.compile(
            "[（(「『【《“]*(?:" + SIGNED_NUMBER + "(?:[/／]" + SIGNED_NUMBER + ")*"
            + "(?:\\s*(?:%攻击力|%法术强度|%|次/秒|格/秒|点职业资源|点资源|点生命|点护盾|秒|格|层|级|点|次|°))?"
            + "|[A-Za-z]+|\\s+|\\X)[，。！？、；：）)」』】》”]*");
    private static final String[] ROLES = {"basic", "q", "w", "e", "r", "passive"};
    private static final String[] LABELS = {"普通攻击", "Q", "W", "E", "R", "被动"};
    private static final String ULTIMATE_HINT = "   ·   " + java.util.stream.IntStream
            .rangeClosed(1, Progression.maxRank(Progression.ULTIMATE))
            .mapToObj(rank -> Integer.toString(Progression.requiredLevel(Progression.ULTIMATE, rank)))
            .collect(java.util.stream.Collectors.joining("/")) + " 级升阶";
    private record Card(String hero, int slot, String skill, int rank, boolean perched) {}
    private static final Map<Card, Entry> CACHE = new HashMap<>();
    private static ArenaCatalog.Snapshot cachedCatalog;
    private static ArenaCatalog.Snapshot colorCatalog;
    private static Map<String, Integer> statusColors = Map.of();
    private static Pattern coloredTokens = Pattern.compile(NUMBER_PATTERN);
    static String value(double number) { return VALUE.format(number); }
    record Entry(String title, String kind, String summary, String description, String stats,
                 List<String> effects, List<SkillTooltipDetails.Term> glossary) {}

    private static Entry entry(Card card) {
        var catalog = ArenaCatalog.clientSnapshot();
        if (cachedCatalog != catalog) {
            CACHE.clear();
            cachedCatalog = catalog;
        }
        return CACHE.computeIfAbsent(card, key -> {
            JsonObject definition = ClientRoster.hero(key.hero());
            if (key.slot() == 1) return basic(key.hero(), definition, key.perched());
            var skill = ClientRoster.skill(key.hero(), key.skill());
            String role = LABELS[key.slot() - 1];
            var details = SkillTooltipDetails.lines(key.hero(), definition, key.skill(), skill, catalog.buffs(), key.rank());
            String body = selectRank(ClientRoster.string(skill, "description", ""), key.rank());
            String summary = selectRank(ClientRoster.string(skill, "summary", ""), key.rank());
            String title = ClientRoster.string(skill, "name", role + "技能");
            if ("ender_dragon".equals(key.hero()) && key.skill().equals("glide")) {
                title = key.perched() ? "振翼升天" : "天陨扑杀";
                summary = key.perched() ? "震退3.3格内的敌人，向准星腾飞3.6格并解除减速，切换为远程龙火弹。"
                        : "向准星俯冲至多5.2格，震飞落点3.6格内带裂晶的敌人并获得护盾，切换为近战龙爪。";
            }
            return new Entry(title, role,
                    summary.isBlank() ? body : summary, body, selectRank(SkillTooltipDetails.stats(skill, definition), key.rank()),
                    details, SkillTooltipDetails.glossary(skill, catalog.buffs()));
        });
    }

    static Entry basic(String hero, JsonObject definition, boolean perched) {
        JsonObject weapon = ClientRoster.object(definition, "weapon");
        JsonObject stats = ClientRoster.object(definition, "stats");
        if ("ender_dragon".equals(hero)) {
            return new Entry(perched ? "黑曜龙爪" : "终界龙火弹",
                    "普通攻击  ·  " + (perched ? "栖落近战" : "翱翔远程"),
                    perched ? "撕咬敌人并留下裂晶，周期性追加魔法伤害并治疗自己。"
                            : "发射龙火弹，留下裂晶并溅射附近敌人。",
                    perched ? "每0.8秒可追加魔法伤害并回复生命。两种形态的普攻都会留下4秒裂晶。"
                            : "普攻造成魔法伤害。命中点1.9格内的其他敌人承受34%实际伤害，最低10点。目标带有裂晶4秒。",
                    "", List.of(), List.of());
        }
        return new Entry(ClientRoster.string(weapon, "name", "普通攻击"),
                "普通攻击  ·  " + ("ranged".equals(ClientRoster.string(weapon, "mode", "melee")) ? "远程" : "近战"),
                "俯视时左键锁定敌人连续攻击，右键查看英雄。第一人称可按住右键连续攻击。",
                "",
                "基础射程 " + value(ClientRoster.number(stats, "attack_range", ClientRoster.number(weapon, "range", 3)))
                        + " 格  ·  基础攻速 " + value(ClientRoster.number(stats, "attack_speed", 1)) + " 次/秒",
                List.of("基础攻击力 " + value(ClientRoster.number(stats, "attack_damage", 0)) + "，每级增长 "
                        + value(ClientRoster.number(ClientRoster.object(definition, "growth"), "attack_damage", 0)) + "。",
                        "拿取武器时显示仅自己可见的地面射程，墙后目标仍受碰撞与视线限制。"), List.of());
    }
    static int rank(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.q(); case 3 -> s.w(); case 4 -> s.e(); case 5 -> s.r();
            case 6 -> passiveRank(s.level());
            default -> 1; };
    }
    private static int passiveRank(int level) {
        JsonObject hero=ClientRoster.hero(SkeletonClient.hero());
        JsonObject skill=ClientRoster.skill(SkeletonClient.hero(),ClientRoster.skillId(SkeletonClient.hero(),6,false));
        int required=(int)ClientRoster.number(skill,"requiredLevel",1);
        if(level<required) return 0;
        if(ClientRoster.object(hero,"passiveValues").size()>0) return Math.min(4,1+(level-1)/5);
        return Math.min((int)ClientRoster.number(skill,"maxRank",1),1+(level-required)/Math.max(1,(int)ClientRoster.number(skill,"levelStep",5)));
    }
    static int skillSlot(String model) {
        if (model != null && model.startsWith("skill_icon/")) {
            String hero = ClientRoster.heroOfModel(model);
            String id = ClientRoster.skillOfModel(model, hero);
            if (!id.isEmpty()) {
                int s = (int) ClientRoster.number(ClientRoster.skill(hero, id), "slot", -1);
                if (s >= 1 && s <= 4) return s + 1;
                if (s == 0) return 6;
            }
        }
        return switch (ClientRoster.role(model)) { case "q" -> 2; case "w" -> 3; case "e" -> 4;
            case "r" -> 5; case "passive" -> 6; default -> 0; };
    }
    static boolean canLearn(Wire.State s, int slot) {
        if (slot < 2 || slot > 5 || s.points() < 1) return false;
        return s.level()>=requiredLevel(slot,rank(s,slot)+1);
    }
    private static int requiredLevel(int slot,int rank) {
        JsonObject skill=ClientRoster.skill(SkeletonClient.hero(),ClientRoster.skillId(SkeletonClient.hero(),slot,false));
        return SkillValues.requiredLevel(slot - 2, rank, skill);
    }
    static String learningHint(Wire.State s, int slot) {
        int current = rank(s, slot);
        if (slot == 6) return "被动随英雄等级自动生效";
        if (slot < 2 || slot > 5 || current >= SkillBadges.maxRank(slot)) return "已满阶";
        String verb = current == 0 ? "学习" : "升级";
        int required = requiredLevel(slot,current+1);
        if (s.level() < required) return "英雄 " + required + " 级可" + verb;
        if (s.points() == 0) return verb + "需要 1 个技能点";
        return "Ctrl + " + BattleKeys.skillNumber(slot, CombatPreferences.leagueControls())
                + " " + verb + "   ·   消耗 1 技能点";
    }
    static int cooldown(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.qCd(); case 3 -> s.wCd(); case 4 -> s.eCd(); case 5 -> s.rCd(); default -> 0; };
    }
    static String recastText(ClientStats.SkillState state, int ticks, double tickRate) {
        if (ticks <= 0 || state.recasts() == 0) return "";
        return "还可免费施放 " + state.recasts() + " 次  ·  剩余 " + value(Math.ceil(ticks * 10.0 / tickRate) / 10) + " 秒";
    }
    static String chargeText(ClientStats.SkillState charge, int ticks, double tickRate) {
        String count = "充能 " + charge.charges() + "/" + charge.maxCharges();
        return ticks <= 0 ? count : count + "  ·  " + value(Math.ceil(ticks * 10.0 / tickRate) / 10) + " 秒后恢复 1 次";
    }
    static Component text(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }
    static void tooltip(String model, List<Component> lines) {
        if (controlTooltip(model, lines)) return;
        if(!model.startsWith("kit/") && !model.startsWith("skill_icon/")
                && java.util.Arrays.stream(ROLES).noneMatch(model::equals)) return;
        String hero = ClientRoster.heroOfModel(model);
        String role = ClientRoster.role(model);
        int slot;
        String id;
        if (model.startsWith("skill_icon/")) {
            id = ClientRoster.skillOfModel(model, hero);
            if (id.isEmpty()) return;
            int skillSlot = (int) ClientRoster.number(ClientRoster.skill(hero, id), "slot", -1);
            if (skillSlot < 0 || skillSlot > 4) return;
            slot = skillSlot == 0 ? 6 : skillSlot + 1;
        } else {
            slot = java.util.Arrays.asList(ROLES).indexOf(role) + 1;
            if (slot == 0) return;
            id = slot == 1 ? "" : ClientRoster.skillId(hero, slot, true);
        }
        Wire.State s = SkeletonClient.state();
        boolean equipped = s != null && s.active() && hero.equals(SkeletonClient.hero());
        boolean dragon = equipped && hero.equals("ender_dragon");
        boolean perched = dragon && "landed_jaws".equals(ClientRoster.skillId(hero, 2, true));
        if (dragon && slot >= 2 && slot <= 5) id = ClientRoster.skillId(hero, slot, true);
        Entry entry = entry(new Card(hero, slot, id, equipped && slot > 1 ? rank(s, slot) : 0, perched));
        lines.clear();
        lines.add(text(entry.title(), TITLE));
        int index = slot - 1;
        String rankText = equipped && index > 0 ? rank(s, slot) == 0 ? "    未学习" : "    " + rank(s, slot) + " 阶" : "";
        boolean overhead = CombatPreferences.leagueControls();
        String shortcut = equipped && overhead && slot >= 2 && slot <= 5
                ? " · " + BattleKeys.skillNumber(slot, true) + " 键" : "";
        lines.add(text(entry.kind() + shortcut + rankText + (slot == 5 ? ULTIMATE_HINT : ""), CATEGORY));
        if (equipped && index > 0) lines.add(text(learningHint(s, slot), canLearn(s, slot) ? 0xffdc87 : 0xbab296));
        if (equipped && slot >= 2 && slot <= 5 && id.equals(ClientRoster.skillId(hero, slot, true))) {
            var charges = SkillBadges.skillState(slot);
            if (charges != null) {
                double rate = dev.mobarena.fullmod.engine.EngineClock.tickRate(Minecraft.getInstance().level);
                String recast = recastText(charges, SkillBadges.recastTicks(charges), rate);
                if (!recast.isEmpty()) lines.add(colored(recast, 0x95ffc0));
                if (charges.maxCharges() > 0)
                    lines.add(colored(chargeText(charges, SkillBadges.rechargeTicks(charges), rate), DETAIL));
            }
        }
        boolean expanded = SkeletonClient.ctrl();
        String body = expanded && !entry.description().isBlank() ? entry.description() : entry.summary();
        if (overhead && slot == 1 && !dragon) body = "illusioner".equals(hero)
                ? "左键点选敌人连续攻击。出手时按住方向键触发幻步滑行，移动不会取消普攻。目标离开射程或丢失视野时停止。"
                : "停步后左键点选敌人，保持站定直到出手。施法后自动续打原目标。移动、目标离开射程或丢失视野时停止。";
        if (equipped && slot == 1 && !expanded && SkeletonClient.heroState() != null)
            lines.add(text("当前射程 " + value(SkeletonClient.attackRange()) + " 格", STAT));
        if (!body.isBlank()) wrap(lines, body, DESCRIPTION);
        else if (!expanded && !entry.effects().isEmpty()) wrap(lines, entry.effects().getFirst(), DESCRIPTION);
        if (expanded) {
            if (!entry.stats().isEmpty()) {
                lines.add(Component.empty());
                wrap(lines, entry.stats(), STAT);
            }
            if (equipped && index == 0 && SkeletonClient.heroState() != null) {
                lines.add(text("当前攻速 " + value(SkeletonClient.heroState().attackSpeed()) + " 次/秒 · 射程 " + value(SkeletonClient.attackRange()) + " 格", STAT));
            }
            for (String line : entry.effects()) wrap(lines, line, DETAIL);
            if (!entry.glossary().isEmpty()) {
                lines.add(Component.empty());
                for (var term : entry.glossary()) {
                    lines.add(colored(term.name(), STAT));
                    wrap(lines, term.explanation(), DETAIL);
                }
            }
        } else lines.add(text("按住 Ctrl 查看详细数据", HINT));
    }

    static boolean inCourt() {
        var player = Minecraft.getInstance().player;
        return player != null && TrainingTokens.courtExit(player.getInventory().getItem(8));
    }

    private static String trainingCategory() {
        return inCourt() ? "演武场  ·  训练道具" : "训练道具  ·  仅管理员";
    }

    static void trainingTooltip(net.minecraft.world.item.ItemStack stack, List<Component> lines) {
        if (TrainingTokens.of(stack) != TrainingTokens.RESOURCE) return;
        boolean free = TrainingTokens.RESOURCE.modelId(true).equals(stack.get(net.minecraft.core.component.DataComponents.ITEM_MODEL));
        controlCard(lines, "灵能棱晶", trainingCategory(), free ? "无限资源" : "正常资源",
                free ? "点击恢复主动技能的正常资源消耗。" : "点击使主动技能资源消耗为0。",
                "主动资源消耗为0；生命代价/独立充能仍有效。",
                "怒气、热量、技能触发阈值、弹仓和层数仍按实际状态结算。正式对局禁用。");
    }

    private static boolean controlTooltip(String model, List<Component> lines) {
        for (var token : ControlTokens.values()) if (model.equals(token.on.getPath()) || model.equals(token.off.getPath())) {
            boolean on = model.equals(token.on.getPath());
            switch (token) {
                case DETAILS -> controlCard(lines, token.label, "界面设置", on ? "已开启" : "已关闭",
                        on ? "点击恢复常规战斗栏。" : "点击展开属性、英雄肖像与技能的详细战斗面板。",
                        "详细面板开启时按 M 打开或关闭背包；面板读取服务端当前有效属性，状态位于技能上方。",
                        "召唤师技能、六格装备与金币由战斗模块提供，空槽只显示预留位置。");
                case LEAGUE -> controlCard(lines, token.label, "战斗设置  ·  俯视模式", on ? "已开启" : "已关闭",
                        on ? "点击关闭俯视战斗控制。" : "点击开启俯视战斗控制。",
                        "WASD 移动，停步后左键普攻。施法后续打原目标，移动、超距或丢失视野时停止。" + BattleKeys.inventoryLabel(CombatPreferences.details()) + " 打开背包。",
                        "1–4 施放英雄技能，Q/E 使用召唤师技能，R/T/F/G/V/B 使用装备技能。");
                case CAMERA_UNLOCK -> controlCard(lines, token.label, "战斗设置  ·  俯视模式", on ? "已开启" : "已关闭",
                        on ? "点击恢复镜头跟随英雄。" : "点击开启镜头边缘平移。",
                        "开启俯视战斗控制后显示此开关。",
                        "将鼠标移至屏幕边缘可平移镜头，是否跟随镜头不影响技能栏的鼠标交互。");
                case CAMERA_SIDE -> {
                    if (MatchClient.playing()) {
                        var names = java.util.List.of("正北", "左侧", "右侧");
                        int angle = Math.clamp(MobaCamera.viewAngle(), 0, 2);
                        controlCard(lines, token.label, "对局设置  ·  俯视镜头", names.get(angle),
                                "点击切换到" + names.get((angle + 1) % 3) + "俯视。",
                                "正北时蓝方在左下，红方在右上，与小地图一致。",
                                "仅本局有效。WASD 移动跟随画面方向。");
                    } else controlCard(lines, token.label, "战斗设置  ·  俯视镜头", on ? "右侧" : "左侧",
                            on ? "点击切换到左侧俯视。" : "点击切换到右侧俯视。",
                            "切换侧向会改变镜头观察角色的角度。",
                            "WASD 移动跟随画面方向，装备和技能的按键沿用当前设置。");
                }
            }
            return true;
        }
        if (model.equals(AutoAimToken.ON.getPath()) || model.equals(AutoAimToken.OFF.getPath())) {
            boolean on = model.equals(AutoAimToken.ON.getPath());
            controlCard(lines, AutoAimToken.LABEL, "战斗设置  ·  俯视模式", on ? "已开启" : "已关闭",
                    on ? "点击关闭，技能恢复鼠标瞄准。" : "点击开启，进攻技能会自动瞄准。",
                    "在射程内优先选择可见的最近敌方玩家，其次选择最近的怪物。",
                    "按住技能键可手动选择落点，松开施放。预览中右键取消。");
        } else if (model.equals("upgrade")) {
            controlCard(lines, "训练徽记", trainingCategory(), "训练入口",
                    "右键使用，或在个人背包中点击，打开训练界面。",
                    "点击升一级可逐级练习加点。要从头开始，请先用等级刻盘切到 0 级。",
                    inCourt() ? "点击「切换英雄」原地换人。俯视时也可直接展开左上角面板。" : "管理员可以在训练界面召唤木桩。");
        } else if (model.equals("exit")) {
            if (inCourt()) controlCard(lines, "退出训练", trainingCategory(), "返回大厅",
                    "右键使用或点击即可离开演武场。",
                    "本次训练的加点与成长会清空，原有角色进度会保留。",
                    "想继续试用其他英雄，可在 8 号栏打开训练徽记。");
            else controlCard(lines, "管理员调试退出", "调试道具  ·  仅管理员", "当前职业",
                    "右键使用，或在个人背包中点击，退出当前职业。",
                    "退出后归还原装备，并恢复训练前的职业成长。", "正式对局中不可使用。");
        } else if (model.equals(TrainingTokens.COOLDOWN.model(false)) || model.equals(TrainingTokens.COOLDOWN.model(true))) {
            boolean free = model.equals(TrainingTokens.COOLDOWN.model(true));
            controlCard(lines, "冷却沙漏", trainingCategory(), free ? "主动技能无冷却" : "正常冷却",
                    free ? "点击恢复主动技能的正常冷却。" : "点击跳过主动技能的冷却，可连续试放。",
                    "每次施放仍须满足技能条件，资源是否扣除由灵能棱晶开关决定。",
                    "普攻间隔和被动技能的冷却照常计算。");
        } else if (model.equals(TrainingTokens.LEVEL.model(false)) || model.equals(TrainingTokens.LEVEL.model(true))) {
            boolean maxed = model.equals(TrainingTokens.LEVEL.model(true));
            var state = SkeletonClient.state();
            String level = state != null && state.active() ? state.level() + " 级" : maxed ? "满级" : "未满级";
            controlCard(lines, "等级刻盘", trainingCategory(), level,
                    maxed ? "点击降至 0 级，清空技能加点。" : "点击升至满级，并将四项主动技能升至满阶。",
                    "再次点击可在满级与 0 级之间切换。",
                    "退出英雄后，恢复训练前的等级、经验和技能加点。");
        } else return false;
        return true;
    }

    private static void controlCard(List<Component> lines, String title, String category, String status,
                                    String action, String rule, String detail) {
        lines.clear();
        lines.add(text(title, TITLE));
        lines.add(text(category, CATEGORY));
        lines.add(text("当前  ", CATEGORY).copy().append(text(status, STAT)));
        wrap(lines, action, DESCRIPTION);
        if (SkeletonClient.ctrl()) {
            lines.add(Component.empty());
            wrap(lines, rule, STAT);
            wrap(lines, detail, DETAIL);
        } else lines.add(text("按住 Ctrl 查看详细说明", HINT));
    }
    private static void wrap(List<Component> lines, String value, int color) {
        var client = Minecraft.getInstance();
        int width = Math.max(64, Math.min(280, client.getWindow().getGuiScaledWidth() - 24));
        for (String line : wrapText(value, width, client.font::width)) lines.add(colored(line, color));
    }

    static String selectRank(String body, int rank) {
        if (rank <= 0 || body.isEmpty()) return body;
        return RANK_VALUES.matcher(body).replaceAll(match -> {
            String[] values = match.group().split("[/／]");
            return values[Math.min(values.length - 1, rank - 1)];
        });
    }

    static Component colored(String body, int defaultColor) {
        var catalog = ArenaCatalog.clientSnapshot();
        if (colorCatalog != catalog) {
            var colors = new LinkedHashMap<String, Integer>();
            catalog.buffs().values().stream()
                    .sorted(java.util.Comparator.comparingInt((JsonObject row) -> ClientRoster.string(row, "name", "").length()).reversed())
                    .forEach(row -> {
                        String name = ClientRoster.string(row, "name", "");
                        if (!name.isBlank()) colors.putIfAbsent(name,
                                ClientRoster.string(row, "kind", "buff").toLowerCase(Locale.ROOT).contains("debuff") ? DEBUFF : BUFF);
                    });
            statusColors = Map.copyOf(colors);
            String names = colors.keySet().stream().map(Pattern::quote).collect(java.util.stream.Collectors.joining("|"));
            coloredTokens = Pattern.compile(names.isEmpty() ? NUMBER_PATTERN : names + "|" + NUMBER_PATTERN);
            colorCatalog = catalog;
        }
        var result = Component.empty();
        var matcher = coloredTokens.matcher(body);
        int end = 0;
        while (matcher.find()) {
            if (matcher.start() > end) result.append(text(body.substring(end, matcher.start()), defaultColor));
            String token = matcher.group();
            result.append(text(token, statusColors.getOrDefault(token, NUMBER)));
            end = matcher.end();
        }
        if (end < body.length()) result.append(text(body.substring(end), defaultColor));
        return result;
    }

    static List<String> wrapText(String value, int width, ToIntFunction<String> measure) {
        List<String> lines = new ArrayList<>();
        if (value.contains("  ·  ")) {
            String row = "";
            for (String field : value.split("  ·  ")) {
                String next = row.isEmpty() ? field : row + "  ·  " + field;
                if (!row.isEmpty() && measure.applyAsInt(next) > width) {
                    lines.addAll(wrapText(row.replace("  ·  ", " · "), width, measure));
                    row = field;
                } else row = next;
            }
            if (!row.isEmpty()) lines.addAll(wrapText(row.replace("  ·  ", " · "), width, measure));
            return lines;
        }
        for (String sentence : value.split("\\R|(?<=[。！？；])(?=[^）)」』】》”])")) {
            var matcher = WRAP_TOKEN.matcher(sentence.strip());
            List<String> tokens = new ArrayList<>();
            while (matcher.find()) {
                String token = matcher.group();
                if (measure.applyAsInt(token) > width)
                    tokens.addAll(List.of(token.split("(?<=[/／])(?=\\d)")));
                else tokens.add(token);
            }
            var line = new StringBuilder();
            int used = 0, clauseEnd = 0, clauseWidth = 0;
            for (String token : tokens) {
                if (line.isEmpty() && token.isBlank()) continue;
                int size = measure.applyAsInt(token);
                if (used + size > width && !line.isEmpty()) {
                    if (clauseWidth >= width / 2 && used - clauseWidth + size <= width) {
                        lines.add(line.substring(0, clauseEnd).stripTrailing());
                        line.delete(0, clauseEnd);
                        used -= clauseWidth;
                    } else {
                        lines.add(line.toString().stripTrailing());
                        line.setLength(0);
                        used = 0;
                    }
                    clauseEnd = clauseWidth = 0;
                    if (line.isEmpty() && token.isBlank()) continue;
                }
                line.append(token);
                used += size;
                if (token.endsWith("，") || token.endsWith("：")) {
                    clauseEnd = line.length();
                    clauseWidth = used;
                }
            }
            if (!line.isEmpty()) lines.add(line.toString().stripTrailing());
        }
        return lines;
    }
}
