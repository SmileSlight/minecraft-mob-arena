package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Vector2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static dev.mobarena.fullmod.client.ClientRoster.string;

/** One dwell timer for the visible HUD, regardless of the drawing order of its different panels. */
final class BuffHover {
    enum Panel { STRIP, MATCH, TARGET, TAB, INVENTORY, OVERHEAD }
    record Key(Panel panel, String owner, int slot, String effect) {}
    private record Request(Key key, int x, int y, Supplier<List<Component>> lines) {}

    static final long DELAY_NS = 450_000_000L;
    private static final Dwell hud = new Dwell(), inventory = new Dwell();
    private static Request pending;

    private BuffHover() {}

    static final class Dwell {
        private Key current;
        private long since;

        boolean ready(Key key, long now) {
            if (key == null || !key.equals(current) || now < since) {
                current = key;
                since = now;
                return false;
            }
            return now - since >= DELAY_NS;
        }
    }

    static void init() {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("mobarena", "buff_hover"), (g, tick) -> {
            var mc = Minecraft.getInstance();
            var hover = pending;
            pending = null;
            if (hover == null && !mc.options.hideGui && mc.player != null && mc.screen == null && mc.getOverlay() == null
                    && mc.isWindowActive() && !mc.mouseHandler.isMouseGrabbed() && !SkeletonClient.skillInputHeld()
                    && !MatchScoreboard.visible()) {
                double mx = mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, mc.getWindow().getScreenWidth());
                double my = mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, mc.getWindow().getScreenHeight());
                var over = dev.mobarena.fullmod.visual.NativeSkillScenes.hoveredOverhead(mx, my);
                if (over != null) {
                    hover = new Request(
                            new Key(Panel.OVERHEAD, "ent:" + over.entityId(), 0, over.statusKey()),
                            (int) Math.round(mx), (int) Math.round(my),
                            () -> BuffDetails.linesForOverhead(over.statusKey(), over.stacks(), over.remainingTicks()));
                }
            }
            if (mc.options.hideGui || mc.player == null || mc.screen != null || mc.getOverlay() != null
                    || !mc.isWindowActive() || mc.mouseHandler.isMouseGrabbed() || SkeletonClient.skillInputHeld()
                    || hover != null && MatchScoreboard.visible() != (hover.key.panel == Panel.TAB)) hover = null;
            long now = System.nanoTime();
            if (mc.screen == null) inventory.ready(null, now);
            if (hud.ready(hover == null ? null : hover.key, now))
                draw(g, hover.x, hover.y, hover.lines.get());
        });
    }

    static void clear() {
        pending = null;
        hud.ready(null, 0);
        inventory.ready(null, 0);
    }

    // Do not key by row identity, time remaining, shield amount or stack count. A fresh server
    // snapshot can replace all of them several times while the cursor rests on the same icon.
    static String identity(JsonObject row) {
        return string(row, "id", "") + "/" + string(row, "hero", "") + "/" + string(row, "skill", "")
                + "/" + string(row, "name", "") + "/" + string(row, "shieldType", "");
    }

    static void effect(Panel panel, String owner, int index, JsonObject row, int x, int y) {
        offer(new Key(panel, owner, index, identity(row)), x, y, () -> BuffDetails.lines(row));
    }

    static void offer(Key key, int x, int y, Supplier<List<Component>> lines) {
        pending = new Request(key, x, y, lines);
    }

    static boolean inventoryReady(Key key) {
        return inventory.ready(key, System.nanoTime());
    }

    private static void draw(GuiGraphics g, int x, int y, List<Component> lines) {
        if (lines.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        var tooltip = HeroResourceBars.components(lines, font, Math.min(g.guiWidth(), 252));
        int max = Math.max(2, (g.guiHeight() - 28) / (font.lineHeight + 1));
        if (tooltip.size() > max) tooltip = tooltip.subList(0, max);
        g.nextStratum();
        g.renderTooltip(font, tooltip, x, y, BuffHover::position, null);
    }

    static Vector2i position(int width, int height, int x, int y, int w, int h) {
        // The top-left HUD has icons only a few pixels from the edge. Place the card
        // on the open side first, then above/below the pointer on narrow windows.
        int left = x + 18, top = y - 12;
        if (left + w + 8 > width) {
            left = x - w - 18;
            if (left < 8) {
                left = x - w / 2;
                top = y + h + 30 <= height ? y + 22 : y - h - 22;
            }
        }
        return new Vector2i(Math.clamp(left, 8, Math.max(8, width - w - 8)),
                Math.clamp(top, 8, Math.max(8, height - h - 8)));
    }
}
