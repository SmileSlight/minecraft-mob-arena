package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Owner-only spell data. The server has final say on targets, swaps and channel completion. */
public final class SummonerHud {
    private static final int GOLD = 0xffffd780, MINT = 0xff77e4da, INK = 0xee0d1a20;
    private static long received;
    private static int armed;
    private static String armedSpell = "";

    private SummonerHud() {}

    static void update(JsonObject state, Minecraft mc) {
        received = mc.level == null ? 0 : MatchClient.gameTime(mc.level.getGameTime());
        if (!MatchClient.playing() || MatchClient.paused() || mc.screen != null || mc.player == null
                || mc.player.isSpectator() || ClientRoster.number(state, "respawn", 0) != 0) cancelAim();
    }

    private static int field(String key) {
        return (int) ClientRoster.number(MatchClient.state(), key, 0);
    }

    private static int age() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : Math.clamp(MatchClient.gameTime(level.getGameTime()) - received, 0, Integer.MAX_VALUE);
    }

    private static int seconds(int ticks) {
        return (int) Math.ceil(EngineClock.ticksToSeconds(Math.max(0, ticks), Minecraft.getInstance().level));
    }

    static ClientStats.CastProgress progress() {
        if (!MatchClient.playing()) return null;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) return null;
        return progress(MatchClient.state(), received, age());
    }

    static ClientStats.CastProgress progress(JsonObject state, long time, int age) {
        String id = ClientRoster.string(state, "spellChannel", "");
        if (!id.equals("teleport") && !id.equals("hexflash")) return null;
        int total = (int) ClientRoster.number(state, "spellTotal", 0);
        int left = (int) ClientRoster.number(state, "spellRemain", 0);
        if (left <= age || left > total || total > 1200) return null;
        return new ClientStats.CastProgress("summoner", id, 1, 0, total, total - left, time);
    }

    static boolean hasBook() {
        return MatchClient.playing() && ClientRoster.flag(MatchClient.state(), "spellbook");
    }

    static int bookSlot() { return (int) ClientRoster.number(MatchClient.state(), "spellbookSlot", -1); }
    static int bookCooldown() { return seconds(field("spellbookCd") - age()); }

    static List<String> options(JsonObject state) {
        var array = state.get("spellbookUnused");
        if (array == null || !array.isJsonArray()) return List.of();
        var result = new ArrayList<String>();
        for (var value : array.getAsJsonArray()) {
            if (!value.isJsonPrimitive()) continue;
            String id = value.getAsString();
            if (SummonerBook.IDS.contains(id) && !result.contains(id)) result.add(id);
        }
        return List.copyOf(result);
    }

    static String name(String id) {
        if ("teleport".equals(id) && field("time") >= SummonerBook.UNLEASHED_SECONDS) return "解封传送";
        var item = MatchItems.find(id);
        return item == null ? "" : item.name();
    }

    static String id(int slot) {
        var state = ClientStats.current();
        if (state == null || !state.summonersAvailable() || slot < 1 || slot > state.summoners().size()) return "";
        return state.summoners().get(slot - 1).id();
    }

    static boolean directional(String id) { return "blink".equals(id) || "hexflash".equals(id); }
    static boolean targeted(String id) { return SummonerBook.range(id) > 0; }

    /** A teleport pointer over the minimap uses the same north-up transform as the map camera. */
    static Vec3 mapPoint(MatchHud.Layout layout, MatchMap map, double x, double y) {
        if (!layout.map(x, y)) return null;
        double u = Math.clamp((x - layout.left()) / (layout.size() - 1), 0, 1);
        double v = Math.clamp((y - layout.top()) / (layout.size() - 1), 0, 1);
        return new Vec3(ClientMatchMap.world(u, map.centerX()), map.groundY(), ClientMatchMap.world(v, map.centerZ()));
    }

    /** Minimap dots cover several blocks. Only snap to live, friendly markers in the owner's snapshot. */
    static Vec3 snapAnchor(Vec3 raw, int size, JsonObject state, List<MatchFog.Ward> wards) {
        int side = (int) ClientRoster.number(state, "side", -1);
        if (side < 0 || side > 1 || size < 2) return raw;
        Vec3 closest = raw;
        double radius = 1.7 * (2 * MatchMap.HALF) / (size - 1);
        double best = radius * radius;
        var points = ClientRoster.object(state, "units").getAsJsonArray("points");
        if (points != null) for (var entry : points) {
            if (!entry.isJsonObject()) continue;
            var p = entry.getAsJsonObject();
            String type = ClientRoster.string(p, "k", "");
            if (!type.equals("tower") && !type.equals("minion") || ClientRoster.flag(p, "herald")
                    || ClientRoster.number(p, "side", -1) != side) continue;
            double x = ClientRoster.number(p, "x", Double.NaN), z = ClientRoster.number(p, "z", Double.NaN);
            double dx = raw.x - x, dz = raw.z - z, distance = dx * dx + dz * dz;
            if (distance <= best) {
                closest = new Vec3(x, raw.y, z);
                best = distance;
            }
        }
        for (var ward : wards) {
            if (!ward.ally() || ward.hp() <= 0) continue;
            double dx = raw.x - ward.x(), dz = raw.z - ward.z(), distance = dx * dx + dz * dz;
            if (distance <= best) {
                closest = new Vec3(ward.x(), raw.y, ward.z());
                best = distance;
            }
        }
        return closest;
    }

    static Vec3 point(String id) {
        if (!targeted(id)) return null;
        if (directional(id)) return MobaCamera.skillGround();
        if ("teleport".equals(id)) {
            var mc = Minecraft.getInstance();
            var window = mc.getWindow();
            int w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight();
            var layout = MatchHud.Layout.of(w, h);
            Vec3 map = mapPoint(layout, ClientMatchMap.from(MatchClient.state()),
                    mc.mouseHandler.xpos() * w / Math.max(1, window.getScreenWidth()),
                    mc.mouseHandler.ypos() * h / Math.max(1, window.getScreenHeight()));
            if (map != null) return snapAnchor(map, layout.size(), MatchClient.state(), MatchFog.wards());
        }
        var hovered = "heal".equals(id) || "teleport".equals(id)
                ? MobaCamera.skillTarget() : MobaCamera.hostileSkillTarget();
        return hovered.valid() && hovered.entity() >= 0 && hovered.ground() != null
                ? hovered.ground() : MobaCamera.skillGround();
    }

    static void click(int slot, String id) {
        if (!targeted(id)) {
            SkeletonClient.loadoutKey(Wire.SUMMONER, slot);
            return;
        }
        SkeletonClient.cancelSkillDrag();
        armed = slot;
        armedSpell = id;
        MatchHud.spellAim(name(id) + ("teleport".equals(id) ? " · 左键选择地图或场中友方目标" : " · 左键确认") + " · 右键取消");
    }

    static boolean cancelAim() {
        boolean active = armed != 0;
        armed = 0;
        armedSpell = "";
        return active;
    }

    static boolean press(int button, double x, double y) {
        if (armed == 0) return false;
        if (button == 1) return cancelAim();
        if (button != 0) return false;
        int slot = armed;
        if (!armedSpell.equals(id(slot))) return cancelAim();
        if (CombatPanels.pointerOverPanel()) {
            var window = Minecraft.getInstance().getWindow();
            if (!"teleport".equals(armedSpell)
                    || !MatchHud.Layout.of(window.getGuiScaledWidth(), window.getGuiScaledHeight()).map(x, y)) {
                cancelAim();
                return false;
            }
        }
        SkeletonClient.loadoutKey(Wire.SUMMONER, slot);
        return true;
    }

    /** A finite range may be rendered locally. It reveals no information about unseen targets. */
    public static String preview() {
        if (!MatchClient.playing() || MatchClient.paused() || !MobaCamera.active()
                || !CombatPanels.cursorAvailable()) return "";
        int slot = armed != 0 ? armed : CombatPanels.hoverSpell() + 1;
        if (slot == 0) return "";
        String id = id(slot);
        if (armed != 0 && !armedSpell.equals(id)) return "";
        double range = SummonerBook.range(id);
        return range > 0 && Double.isFinite(range) ? id : "";
    }

    static void draw(GuiGraphics g, Font font, ClientStats.Slot slot, int index, int x, int y) {
        boolean temporary = hasBook() && bookSlot() == index;
        if (temporary || armed == index + 1) {
            int shade = temporary ? GOLD : MINT;
            g.fill(x, y, x + 23, y + 1, shade);
            g.fill(x, y + 22, x + 23, y + 23, shade);
            g.fill(x, y, x + 1, y + 23, shade);
            g.fill(x + 22, y, x + 23, y + 23, shade);
        }
        if (hasBook() && bookCooldown() == 0 && bookSlot() < 0)
            g.fill(x + 4, y - 2, x + 19, y, MINT);
        String id = slot.id();
        boolean smite = "smite".equals(id);
        if (!smite && !"hexflash".equals(id)) return;
        int charges = Math.clamp(field("smiteCharges"), 0, 2);
        if (smite) {
            g.fill(x + 14, y + 13, x + 23, y + 23, INK);
            g.drawString(font, Integer.toString(charges), x + 16, y + 14, charges > 0 ? GOLD : 0xff9eb1ba, false);
        }
        int left = field(smite ? "smiteRecharge" : "flashRecharge") - age();
        int total = field(smite ? "smiteTotal" : "flashTotal");
        if (left <= 0 || total <= 0 || smite && (charges == 0 || charges == 2)) return;
        String number = Integer.toString(seconds(left));
        g.fill(x, y - 14, x + 23, y - 2, INK);
        g.fill(x, y - 4, x + (int) Math.round(23 * Math.clamp(1 - left / (double) total, 0, 1)), y - 2, MINT);
        g.drawString(font, number, x + (23 - font.width(number)) / 2, y - 13, MINT, false);
    }

    static void tooltip(List<Component> lines, ClientStats.Slot slot, int index, int level) {
        if (slot == null || !slot.enabled()) return;
        String id = slot.id();
        String current = switch (id) {
            case "smite" -> "当前 " + field("smiteDamage") + " 伤害 · 充能 " + field("smiteCharges") + "/2"
                    + (field("smiteCharges") < 2 ? " · 下层 " + seconds(field("smiteRecharge") - age()) + " 秒" : "");
            case "hexflash" -> "闪现将在 " + seconds(field("flashRecharge") - age()) + " 秒后恢复";
            case "teleport" -> name(id) + " · 可指向小地图上的友方目标";
            case "ignite" -> "当前共造成 " + SummonerBook.ignite(level) + " 真实伤害";
            case "barrier" -> "当前护盾 " + SummonerBook.barrier(level);
            case "ghost" -> "当前移速 +" + SkeletonGuide.value(100 * SummonerBook.ghost(level)) + "%";
            case "heal" -> "当前每人回复 " + SummonerBook.heal(level) + " 生命";
            default -> "";
        };
        if (!current.isBlank()) lines.add(SkeletonGuide.colored(current, MINT));
        var spell = MatchItems.find(id);
        if (spell != null && slot.totalCooldownTicks() > 0) {
            double actual = EngineClock.ticksToSeconds(slot.totalCooldownTicks(), Minecraft.getInstance().level);
            if (Math.abs(actual - spell.cooldownSeconds()) > .01)
                lines.add(SkeletonGuide.colored(("smite".equals(id) ? "实际充能 " : "实际冷却 ")
                        + SkeletonGuide.value(actual) + " 秒", MINT));
        }
        if (!hasBook()) return;
        String book = bookSlot() == index ? "临时技能 · 使用一次后恢复原技能"
                : bookSlot() >= 0 ? "另一栏正持有临时技能"
                : bookCooldown() > 0 ? "启封的秘籍 · " + bookCooldown() + " 秒后可换"
                : "启封的秘籍 · 右击或 Ctrl + " + BattleKeys.summonerLabel(index, true) + " 换技能";
        lines.add(SkeletonGuide.colored(book, GOLD));
    }
}
