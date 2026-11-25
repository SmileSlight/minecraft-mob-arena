package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

/** Inventory, selection and combat all describe the validated server catalog. */
final class SkeletonGuide {
    private static final DecimalFormat VALUE = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static final String[] ROLES = {"basic", "q", "w", "e", "r", "passive"};
    private static final String[] LABELS = {"普通攻击", "Q", "W", "E", "R", "被动"};
    private static final Map<String,List<Entry>> CACHE=new HashMap<>();
    private static long cacheRevision=Long.MIN_VALUE;
    static String value(double number) { return VALUE.format(number); }
    record Entry(String model, String title, String kind, String summary, String stats, List<String> effects) {}

    static List<Entry> entries(String hero) {
        long revision=dev.mobarena.fullmod.data.ArenaCatalog.clientSnapshot().revision();
        if(cacheRevision!=revision) {CACHE.clear();cacheRevision=revision;}
        String cacheKey=hero;
        for(int slot=2;slot<=5;slot++) cacheKey+="|"+ClientRoster.skillId(hero,slot,true);
        List<Entry> cached=CACHE.get(cacheKey);
        if(cached!=null) return cached;
        JsonObject definition = ClientRoster.hero(hero);
        List<Entry> result = new ArrayList<>();
        JsonObject weapon = ClientRoster.object(definition, "weapon");
        JsonObject stats = ClientRoster.object(definition, "stats");
        result.add(new Entry("kit/" + ClientRoster.assetKey(hero) + "/basic", ClientRoster.string(weapon, "name", "普通攻击"),
                "普通攻击  ·  " + (ClientRoster.ranged(hero) ? "远程" : "近战"),
                ClientRoster.ranged(hero) ? "右键发射生物专属弹体，按住按当前攻速连续攻击。" : "右键挥动生物专属武器，按住按当前攻速连续攻击。",
                "射程 " + value(ClientRoster.number(stats, "attack_range", 3)) + " 格  ·  攻速 " + value(ClientRoster.number(stats, "attack_speed", 1)) + " 次/秒",
                List.of("基础攻击力 " + value(ClientRoster.number(stats, "attack_damage", 0)) + "，每级增长 "
                        + value(ClientRoster.number(ClientRoster.object(definition, "growth"), "attack_damage", 0)) + "。",
                        "拿取武器时显示仅自己可见的地面射程，墙后目标仍受碰撞与视线限制。")));
        for (int slot = 2; slot <= 6; slot++) {
            String id = ClientRoster.skillId(hero, slot, hero.equals(SkeletonClient.hero()));
            JsonObject skill = ClientRoster.skill(hero, id);
            JsonObject area = ClientRoster.object(skill, "area");
            List<String> detail = new ArrayList<>();
            if (skill.has("effects")) for (var effect : skill.getAsJsonArray("effects")) {
                JsonObject e = effect.getAsJsonObject();
                String type = ClientRoster.string(e, "type", "");
                if (type.equals("visual") || type.equals("sound")) continue;
                String line = type + "  " + ClientRoster.string(e, "target", "self");
                String key = ClientRoster.string(e, "key", "");
                if (!key.isEmpty()) line += "  " + key;
                if (e.has("amount")) {
                    double base = ClientRoster.number(e, "amount", 0), growth = ClientRoster.number(e, "perRank", 0);
                    line += "  " + value(base);
                    int ranks = Math.max(1, (int)ClientRoster.number(skill,"maxRank",slot==6?1:4));
                    if (growth != 0) {
                        for (int rank = 1; rank < Math.min(ranks,8); rank++) line += " / " + value(base + growth * rank);
                        if (ranks > 8) line += " … 至 " + value(base + growth * (ranks - 1)) + " (" + ranks + " 阶)";
                    }
                }
                double ad = ClientRoster.number(e, "adRatio", 0), ap = ClientRoster.number(e, "apRatio", 0);
                if (ad != 0) line += " + " + value(ad * 100) + "% AD";
                if (ap != 0) line += " + " + value(ap * 100) + "% AP";
                if (e.has("duration")) line += "  持续 " + value(ClientRoster.number(e, "duration", 0) / 20) + " 秒";
                detail.add(line);
            }
            String range = area.has("range") ? "射程 " + value(ClientRoster.number(area, "range", 0)) + " 格"
                    : area.has("radius") ? "半径 " + value(ClientRoster.number(area, "radius", 0)) + " 格" : "自身 / 条件范围";
            result.add(new Entry("kit/" + ClientRoster.assetKey(hero) + "/" + ROLES[slot - 1], ClientRoster.string(skill, "name", id), LABELS[slot - 1],
                    ClientRoster.string(skill, "description", ""),
                    "消耗 " + value(ClientRoster.number(skill, "cost", 0)) + "  ·  冷却 " + value(ClientRoster.number(skill, "cooldown", 0)) + " 秒  ·  " + range,
                    List.copyOf(detail)));
        }
        List<Entry> built=List.copyOf(result);
        if(CACHE.size()>=256) CACHE.clear();
        CACHE.put(cacheKey,built);
        return built;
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
        return switch (ClientRoster.role(model)) { case "q" -> 2; case "w" -> 3; case "e" -> 4;
            case "r" -> 5; case "passive" -> 6; default -> 0; };
    }
    static boolean canLearn(Wire.State s, int slot) {
        if (slot < 2 || slot > 5 || s.points() < 1) return false;
        JsonObject skill=ClientRoster.skill(SkeletonClient.hero(),ClientRoster.skillId(SkeletonClient.hero(),slot,false));
        if (rank(s,slot)>=(int)ClientRoster.number(skill,"maxRank",4)) return false;
        return s.level()>=requiredLevel(slot,rank(s,slot)+1);
    }
    private static int requiredLevel(int slot,int rank) {
        JsonObject skill=ClientRoster.skill(SkeletonClient.hero(),ClientRoster.skillId(SkeletonClient.hero(),slot,false));
        return (int)ClientRoster.number(skill,"requiredLevel",slot==5?6:1)+(rank-1)*(int)ClientRoster.number(skill,"levelStep",slot==5?3:2);
    }
    static String learningHint(Wire.State s, int slot) {
        int current = rank(s, slot);
        if (slot == 6) return "被动随英雄等级自动生效";
        JsonObject skill=ClientRoster.skill(SkeletonClient.hero(),ClientRoster.skillId(SkeletonClient.hero(),slot,false));
        if (current >= (int)ClientRoster.number(skill,"maxRank",4)) return "已满阶";
        String verb = current == 0 ? "学习" : "升级";
        int required = requiredLevel(slot,current+1);
        if (s.level() < required) return "英雄 " + required + " 级可" + verb;
        if (s.points() == 0) return verb + "需要 1 个技能点";
        return "Ctrl + " + slot + " " + verb + "   ·   消耗 1 技能点";
    }
    static int cooldown(Wire.State s, int slot) {
        return switch (slot) { case 2 -> s.qCd(); case 3 -> s.wCd(); case 4 -> s.eCd(); case 5 -> s.rCd(); default -> 0; };
    }
    static Component text(String text, int color) {
        return Component.literal(text).withStyle(style -> style.withColor(color).withItalic(false));
    }
    static void tooltip(String model, List<Component> lines) {
        if(!model.startsWith("kit/") && !model.startsWith("skill_icon/")
                && java.util.Arrays.stream(ROLES).noneMatch(model::equals)) return;
        String hero = ClientRoster.heroOfModel(model);
        List<Entry> entries = entries(hero);
        int index = -1;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).model().equals(model) || ROLES[i].equals(model)) { index = i; break; }
        }
        if (model.startsWith("skill_icon/")) {
            String id = ClientRoster.skillOfModel(model,hero);
            for (int i = 1; i < entries.size(); i++) if (ClientRoster.skillId(hero, i + 1, true).equals(id)) { index = i; break; }
        }
        if (index < 0) return;
        Entry entry = entries.get(index);
        lines.clear();
        lines.add(text(entry.title(), 0xedcd8c));
        Wire.State s = SkeletonClient.state();
        boolean equipped = s != null && s.active() && hero.equals(SkeletonClient.hero());
        int slot = index + 1;
        String rankText = equipped && index > 0 ? rank(s, slot) == 0 ? "    未学习" : "    " + rank(s, slot) + " 阶" : "";
        lines.add(text(entry.kind() + rankText, 0x8ea8ae));
        if (equipped && index > 0) lines.add(text(learningHint(s, slot), canLearn(s, slot) ? 0xffdc87 : 0xbab296));
        wrap(lines, entry.summary(), 0xe6e5d9);
        if (SkeletonClient.ctrl()) {
            lines.add(Component.empty());
            wrap(lines, entry.stats(), 0x90c8dc);
            if (equipped && index == 0 && SkeletonClient.heroState() != null) {
                lines.add(text("当前攻速 " + value(SkeletonClient.heroState().attackSpeed()) + " 次/秒 · 射程 " + value(SkeletonClient.attackRange()) + " 格", 0x90c8dc));
            }
            for (String line : entry.effects()) wrap(lines, line, 0xc7d0c9);
        } else lines.add(text("按住 Ctrl 查看详细数据", 0x9c967f));
    }
    private static void wrap(List<Component> lines, String value, int color) {
        var font = net.minecraft.client.Minecraft.getInstance().font;
        for (var part : font.getSplitter().splitLines(text(value, color), 235, net.minecraft.network.chat.Style.EMPTY))
            lines.add(text(part.getString(), color));
    }
}
