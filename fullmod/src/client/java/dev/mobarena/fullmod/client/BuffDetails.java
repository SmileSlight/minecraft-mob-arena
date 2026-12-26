package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** All panels use the viewer's own status snapshot. Never look up an inspected actor's private stacks. */
final class BuffDetails {
    private BuffDetails() {}

    static List<Component> linesForOverhead(String statusKey, int stacks, int remainingTicks) {
        JsonObject row = new JsonObject();
        row.addProperty("id", statusKey);
        row.addProperty("stacks", Math.max(1, stacks));
        return lines(row, remainingTicks, 0);
    }

    static List<Component> lines(JsonObject row) {
        if (row.has("remaining")) {
            int remaining = (int)number(row, "remaining", -1);
            int duration = (int)number(row, "duration", number(row, "maxDuration", 0));
            return lines(row, remaining, duration);
        }
        // The scoreboard sends whole seconds. Persistent blessings use 0, shields use -1.
        double seconds = number(row, "seconds", -1);
        return describe(row, seconds == 0 ? -1 : seconds, 0);
    }

    static List<Component> lines(JsonObject row, int remaining, int duration) {
        var client = Minecraft.getInstance();
        var level = client == null ? null : client.level;
        return describe(row, EngineClock.ticksToSeconds(remaining, level), EngineClock.ticksToSeconds(duration, level));
    }

    private static List<Component> describe(JsonObject row, double remaining, double duration) {
        String id = string(row, "id", "");
        double shield = number(row, "shield", 0);
        boolean barrier = shield > 0 || id.equals("shield") || row.has("shieldType");
        JsonObject definition = barrier ? null : ArenaCatalog.clientSnapshot().buff(id);
        String kind = string(row, "kind", string(definition, "kind", "buff"));
        boolean harmful = "debuff".equals(kind) || "mark".equals(kind);
        String name = display(row, "name", display(definition, "name", ""));
        String body = display(row, "description", display(definition, "description", ""));
        if (body.isBlank() && row.has("runeIcon")) {
            String icon = string(row, "runeIcon", "");
            for (var path : RuneBook.PATHS) for (var key : path.keys()) {
                if (!key.id().equals(icon)) continue;
                if (name.isBlank()) name = key.name();
                body = key.description();
            }
        }
        if (barrier) {
            if (name.isBlank()) {
                String hero = string(row, "hero", "");
                if (!hero.isEmpty()) name = display(ClientRoster.skill(hero, string(row, "skill", id)), "name", "");
                if (!name.endsWith("护盾")) name += "护盾";
            }
            if (body.isBlank()) body = "抵挡符合条件的伤害或技能。";
        }
        if (name.isBlank()) name = harmful ? "负面状态" : "增益效果";
        int stacks = Math.max(1, (int)number(row, "stacks", 1));
        if (stacks > 1 || number(definition, "maxStacks", 1) > 1) name += " ×" + stacks;
        var lines = new ArrayList<Component>(4);
        lines.add(Component.literal(name).withColor(harmful ? 0xf3b7a4 : 0x9ddbc2));
        if (!body.isBlank()) lines.add(SkeletonGuide.colored(body, 0xe6e5d9));
        if (shield > 0) lines.add(SkeletonGuide.colored("还可吸收 " + (int)Math.ceil(shield) + " 点伤害", 0x9bdcff));
        String clock = remaining < 0 ? "常驻" : "剩余 " + time(remaining);
        if (remaining > 0 && duration >= remaining) clock += "   ·   总时长 " + time(duration);
        lines.add(SkeletonGuide.colored(clock, 0xa7b6bc));
        return List.copyOf(lines);
    }

    // Missing custom names sometimes fall back to an internal identifier.
    private static String display(JsonObject row, String field, String fallback) {
        String text = string(row, field, "").strip();
        return text.isBlank() || text.indexOf('_') >= 0 || text.codePoints().noneMatch(Character::isIdeographic) ? fallback : text;
    }

    static String time(double seconds) {
        long hundredths = (long)Math.ceil(seconds * 100 - 1e-6);
        long minutes = hundredths / 6000;
        long rest = hundredths % 6000;
        String prefix = minutes > 0 ? minutes + " 分" : "";
        if (minutes > 0 && rest == 0) return prefix;
        return prefix + (minutes > 0 ? " " : "") + SkeletonGuide.value(rest / 100.0) + " 秒";
    }
}
