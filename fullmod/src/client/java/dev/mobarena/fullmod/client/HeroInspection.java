package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.ArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;

import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** One explicitly selected target. Never reuse the Tab history as live intel. */
final class HeroInspection {
    private static final int WIDTH = 206, LEFT = 6, PAGE = 7;
    private static final int ALLY = 0xff7ed7ff, ENEMY = 0xffff9388, GOLD = 0xffeed093, INK = 0xff0a171f;
    private static int target = -1, room, round, page;
    private static String uuid = "";
    private record EffectKey(String id, String name, String description) {
        static EffectKey of(JsonObject row) {
            return new EffectKey(string(row, "id", ""), string(row, "name", ""), string(row, "description", ""));
        }
    }
    private static EffectKey detail;
    private static long lastReply, lastRequest;
    private static boolean expanded;
    private static JsonObject data;
    private static ClientStats.Snapshot stats;
    private static JsonArray effects;
    private HeroInspection() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(Wire.Inspected.TYPE,
                (message, context) -> receive(context.client(), message.json()));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((mc, world) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            validate(mc);
            if (target < 0) return;
            // Client world time can jump backwards on a server time sync. Poll at 5 Hz at any TPS.
            long now = System.nanoTime();
            if (now - lastReply > 1_000_000_000L) clear();
            else if (now - lastRequest >= 200_000_000L) request();
        });
    }

    static void clear() {
        target = -1;
        data = null;
        stats = null;
        effects = null;
        uuid = "";
        detail = null;
        expanded = false;
        page = 0;
    }

    private static int match(String key) {
        return MatchClient.playing() ? (int)number(MatchClient.state(), key, -1) : -1;
    }

    static void validate(Minecraft mc) {
        if (target >= 0 && (room != match("room") || round != match("round")
                || !InspectionTarget.visible(mc, target, uuid))) clear();
    }

    /** Return true on a hero, even when toggling off, so this click can never order a walk. */
    static boolean select(Minecraft mc) {
        int picked = InspectionTarget.pick(mc);
        boolean same = picked == target;
        clear();
        if (picked < 0) return false;
        if (!same && ClientPlayNetworking.canSend(Wire.Inspect.TYPE)) {
            target = picked;
            room = match("room");
            round = match("round");
            CombatPanels.collapseSheet();
            lastReply = System.nanoTime();
            request();
        }
        return true;
    }

    private static void request() {
        lastRequest = System.nanoTime();
        ClientPlayNetworking.send(new Wire.Inspect(target));
    }

    private static void receive(Minecraft mc, String json) {
        if (target < 0 || mc.level == null) return;
        var row = JsonParser.parseString(json).getAsJsonObject();
        if (number(row, "id", -1) != target) return;
        String owner = string(row, "uuid", "");
        if (owner.isEmpty() || !uuid.isEmpty() && !uuid.equals(owner)) {
            clear();
            return;
        }
        uuid = owner;
        validate(mc);
        if (target < 0) return;
        stats = ClientStats.decode(row);
        data = row;
        effects = row.has("effects") && row.get("effects").isJsonArray() ? row.getAsJsonArray("effects") : new JsonArray();
        // These counters have already been authorised separately for the local caster.
        // Never request or forward another player's private marks on the public channel.
        for (String key : ClientStatusCounts.privateKeys(target).stream().sorted().toList()) {
            int stacks = ClientStatusCounts.privateCount(target, key);
            double ticks = ClientStatusCounts.privateRemainingTicks(target, key);
            var def = ArenaCatalog.clientSnapshot().buff(key);
            if (stacks <= 0 || ticks <= 0 || def == null || effects.asList().stream()
                    .anyMatch(e -> key.equals(string(e.getAsJsonObject(), "id", "")))) continue;
            var mark = new JsonObject();
            mark.addProperty("id", key);
            mark.addProperty("name", "我的印记 · " + string(def, "name", "标记"));
            mark.addProperty("seconds", (int)Math.ceil(EngineClock.ticksToSeconds(ticks, mc.level)));
            mark.addProperty("stacks", stacks);
            effects.add(mark);
        }
        page = Math.min(page, Math.max(0, effects.size() - 1) / PAGE);
        if (selectedEffect() == null) detail = null;
        lastReply = System.nanoTime();
    }

    private static boolean visible() {
        var mc = Minecraft.getInstance();
        return data != null && MobaCamera.active() && !mc.options.hideGui && mc.screen == null
                && mc.getOverlay() == null && !MatchScoreboard.visible();
    }

    private record Layout(int left, int top, float scale, int body) {
        int height() { return body + (effects.isEmpty() ? 0 : 32); }
        boolean contains(double x, double y) {
            return x >= left && x < left + WIDTH * scale && y >= top && y < top + height() * scale;
        }
    }

    private static Layout layout() {
        var win = Minecraft.getInstance().getWindow();
        int width = win.getGuiScaledWidth(), height = win.getGuiScaledHeight();
        boolean wide = width >= 600 && CombatPanels.visible();
        int top = !MatchClient.playing() || wide ? 6 : 42;
        int left = LEFT;
        var picker = TrainingHeroPanel.hud();
        if (picker != null) {
            if (picker.open()) left = picker.right() + 4;
            else top = picker.bottom() + 4;
        }
        float scale = Math.clamp(Math.min(width / 780f, height / 410f), .59f, 1.05f);
        int body = expanded ? 190 : 109;
        float available = (height * .68f - top) / (body + (effects.isEmpty() ? 0 : 32));
        return new Layout(left, top, Math.min(scale, available), body);
    }

    static int ownBuffTop() {
        if (!visible()) return 42;
        var box = layout();
        return box.top + Math.round(box.height() * box.scale) + 3;
    }

    static boolean contains(double x, double y) {
        return visible() && layout().contains(x, y);
    }

    static boolean click(double mouseX, double mouseY, int button) {
        if (!contains(mouseX, mouseY)) return false;
        var box = layout();
        int x = (int)((mouseX - box.left) / box.scale), y = (int)((mouseY - box.top) / box.scale);
        if (button == 1 && SkeletonClient.previewSlot() != 0) SkeletonClient.cancelSkillDrag();
        else if (button == 1 || button == 0 && x >= WIDTH - 20 && y < 19) clear();
        else if (button == 0 && y >= box.body) {
            if (x >= 174 && effects.size() > PAGE) {
                page = (page + 1) % ((effects.size() + PAGE - 1) / PAGE);
                detail = null;
            } else if (x >= 4 && x < 172) {
                int index = page * PAGE + (x - 4) / 24;
                if (index < effects.size()) {
                    var key = EffectKey.of(effects.get(index).getAsJsonObject());
                    detail = key.equals(detail) ? null : key;
                    expanded = false;
                }
            }
        } else if (button == 0 && y >= 50) {
            if (detail != null) detail = null;
            else if (expanded || equipmentSlot(data, x, y) < 0) expanded = !expanded;
        }
        return true;
    }

    private static JsonObject selectedEffect() {
        if (detail != null) for (var item : effects) {
            var effect = item.getAsJsonObject();
            if (detail.equals(EffectKey.of(effect))) return effect;
        }
        return null;
    }

    static void draw(GuiGraphics g, Minecraft mc) {
        if (!visible()) return;
        var box = layout();
        var font = mc.font;
        boolean ally = ClientRoster.flag(data, "ally");
        int color = ally ? ALLY : ENEMY;
        g.pose().pushMatrix();
        g.pose().translate(box.left, box.top);
        g.pose().scale(box.scale, box.scale);
        g.fill(0, 0, WIDTH, box.height(), 0xff73694b);
        g.fill(1, 1, WIDTH - 1, box.height() - 1, 0xf20b1820);
        g.fillGradient(2, 2, WIDTH - 2, 51, ally ? 0xff204356 : 0xff512e35, INK);
        g.fill(2, 1, WIDTH - 2, 2, color);
        MatchScoreboard.portrait(g, stats.hero(), ally ? "ring_blue" : "ring_red", 5, 5, 42);
        g.fill(30, 35, 48, 48, INK);
        g.drawCenteredString(font, String.valueOf(stats.level()), 39, 37, GOLD);
        String label = (target == mc.player.getId() ? "自己" : ally ? "友方" : "敌方") + "  " + stats.name();
        g.drawString(font, label, 51, 7, color, false);
        int x = 56 + font.width(label);
        g.drawString(font, font.plainSubstrByWidth(string(data, "player", ""), Math.max(0, 185 - x)), x, 7, 0xffcad9da, false);
        g.drawCenteredString(font, "×", WIDTH - 11, 7, GOLD);
        drawBars(g, font, HealthBarStyle.relation(target == mc.player.getId(), ally));
        var effect = selectedEffect();
        int hovered = -1, mouseX = -1, mouseY = -1, buffIndex = -1;
        if (!mc.mouseHandler.isMouseGrabbed()) {
            var window = mc.getWindow();
            double px = mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, window.getScreenWidth());
            double py = mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, window.getScreenHeight());
            mouseX = (int)px;
            mouseY = (int)py;
            double sx = (px - box.left) / box.scale, sy = (py - box.top) / box.scale;
            buffIndex = effectIndex(page, effects.size(), sx, sy - box.body);
            if (buffIndex >= 0) BuffHover.effect(BuffHover.Panel.TARGET, uuid, buffIndex,
                    effects.get(buffIndex).getAsJsonObject(), mouseX, mouseY);
            else if (effect == null && !expanded) hovered = equipmentSlot(data, (int)sx, (int)sy);
        }
        if (effect != null) drawDetail(g, font, effect);
        else if (expanded) {
            g.drawString(font, "详细属性", 9, 54, GOLD, false);
            g.drawString(font, "收起", 174, 54, GOLD, false);
            g.pose().pushMatrix();
            g.pose().translate(8, 41);
            CombatPanels.drawStatRows(g, font, stats, true);
            g.pose().popMatrix();
        } else {
            drawSummary(g, font, hovered);
        }
        if (!effects.isEmpty()) drawEffects(g, font, box.body, buffIndex);
        g.pose().popMatrix();
        if (hovered >= 0) {
            var tip = new ArrayList<Component>();
            boolean self = target == mc.player.getId() && MatchClient.playing();
            MatchScoreboard.gearTooltip(tip, data, hovered, self, self ? MatchClient.state() : null);
            if (!tip.isEmpty()) {
                g.nextStratum();
                g.renderTooltip(font, HeroResourceBars.components(tip, font, g.guiWidth()), mouseX, mouseY,
                        DefaultTooltipPositioner.INSTANCE, null);
            }
        }
    }

    private static void drawBars(GuiGraphics g, Font font, HealthBarStyle health) {
        int start = 52, width = 146;
        double capacity = Math.max(1, Math.max(stats.maxHp(), stats.hp() + stats.shield()));
        int life = start + (int)Math.round(width * stats.hp() / capacity);
        g.fill(start - 1, 19, start + width + 1, 33, 0xff060e12);
        g.fillGradient(start, 20, life, 32, health.light, health.dark);
        String hp = (int)Math.ceil(stats.hp()) + " / " + Math.round(stats.maxHp());
        if (stats.shield() > 0) {
            g.fill(life, 20, life + (int)Math.round(width * stats.shield() / capacity), 32, 0xff85c0ee);
            hp += "  +" + (int)Math.ceil(stats.shield());
        }
        CombatHud.centerFit(g, font, hp, 125, 22, width);
        CombatHud.resourceBar(g, start - 1, 34, width + 2, 14, stats);
        String text = stats.maxResource() > 0 ? StatPresentation.resourceName(stats) + "  "
                + CombatHud.resourceText(stats.resource(), stats.maxResource()) : "无主资源";
        CombatHud.centerFit(g, font, text, 125, 37, width);
    }

    private static int equipmentStep(JsonObject view) {
        return MatchScoreboard.slotCount(view) > MatchItems.SLOTS ? 20 : 22;
    }

    static int equipmentSlot(JsonObject view, int x, int y) {
        if (x < 6 || y < 87 || y >= 106) return -1;
        int step = equipmentStep(view), slot = (x - 6) / step;
        return slot < MatchScoreboard.slotCount(view) && (x - 6) % step < 19 ? slot : -1;
    }

    private static void drawSummary(GuiGraphics g, Font font, int hovered) {
        for (int i = 0; i < 8; i++) CombatPanels.drawQuickStat(g, font, stats, i, 5 + i % 4 * 50, 52 + i / 4 * 17);
        int count = MatchScoreboard.slotCount(data), step = equipmentStep(data);
        for (int i = 0; i < count; i++)
            MatchScoreboard.drawSlot(g, font, data, i, 6 + i * step, 87, 19, hovered == i);
        int button = count > MatchItems.SLOTS ? 150 : 140;
        g.fillGradient(button, 87, 200, 106, 0xff2e4648, 0xff1a2c31);
        g.drawCenteredString(font, "详细属性", (button + 200) / 2, 92, GOLD);
    }

    static int effectIndex(int page, int count, double x, double y) {
        if (x < 4 || x >= 4 + PAGE * 24 || y < 2 || y >= 31) return -1;
        int index = page * PAGE + (int)((x - 4) / 24);
        return index < count ? index : -1;
    }

    private static void drawEffects(GuiGraphics g, Font font, int y, int hover) {
        g.fill(5, y, WIDTH - 5, y + 1, 0xff516362);
        int first = page * PAGE;
        for (int i = first; i < Math.min(first + PAGE, effects.size()); i++) {
            var row = effects.get(i).getAsJsonObject();
            String id = string(row, "id", "");
            int x = 4 + (i - first) * 24;
            String kind = string(row, "kind", string(ArenaCatalog.clientSnapshot().buffs().get(id), "kind", "buff"));
            int color = kind.equals("debuff") || kind.equals("mark") ? ENEMY : 0xff88e4c6;
            if (detail != null && detail.equals(EffectKey.of(row))) g.fill(x, y + 2, x + 23, y + 31, 0xff594b32);
            if (i == hover) g.renderOutline(x, y + 2, 23, 29, GOLD);
            MatchScoreboard.effectIcon(g, row, x + 4, y + 3);
            int stacks = (int)number(row, "stacks", 1);
            if (stacks > 1) g.drawString(font, String.valueOf(stacks), x + 14, y + 11, GOLD, true);
            int seconds = (int)number(row, "seconds", -1);
            CombatHud.centerFit(g, font, MatchScoreboard.effectTime(seconds), x + 12, y + 20, 22);
            g.fill(x + 3, y + 29, x + 21, y + 30, color);
        }
        if (effects.size() > PAGE) g.drawCenteredString(font, (page + 1) + "/" + ((effects.size() + PAGE - 1) / PAGE) + " >", 187, y + 11, GOLD);
    }

    private static void drawDetail(GuiGraphics g, Font font, JsonObject row) {
        var def = ArenaCatalog.clientSnapshot().buffs().get(detail.id());
        String name = string(row, "name", string(def, "name", "状态"));
        String text = string(row, "description", string(def, "description", ""));
        g.drawString(font, font.plainSubstrByWidth(name, 154), 8, 54, GOLD, false);
        g.drawString(font, "收起", 174, 54, GOLD, false);
        var lines = font.split(Component.literal(text), WIDTH - 16);
        float scale = Math.min(1f, 4f / Math.max(1, lines.size()));
        g.pose().pushMatrix();
        g.pose().translate(8, 67);
        g.pose().scale(scale, scale);
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), 0, i * 10, 0xffd6e6e2, false);
        g.pose().popMatrix();
    }
}
