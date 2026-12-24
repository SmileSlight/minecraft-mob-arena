package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import static dev.mobarena.fullmod.client.ClientRoster.flag;
import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Replaces the player list for a live round, including while the local player is down. */
final class MatchScoreboard {
    private static final int WIDTH = 576, HEIGHT = 406, ROW = 30;
    private static final int GOLD = 0xfff5d493, LIGHT = 0xffeff7fa, DIM = 0xff99b3c2;
    private static final int BLUE = 0xff80daff, RED = 0xffff9b96, GREEN = 0xff84f1c4;
    private static final List<String> LANES = List.of("top", "jungle", "mid", "bot", "support");
    private static final Map<String, Identifier> PORTRAITS = new HashMap<>();
    private static final Map<String, Identifier> SYMBOLS = new HashMap<>();

    static void init() {
        HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, vanilla -> (g, tick) -> {
            if (!MatchClient.playing()) vanilla.render(g, tick);
            else if (visible()) new MatchScoreboard(g).draw();
        });
    }

    static boolean visible() {
        var mc = Minecraft.getInstance();
        return MatchClient.playing() && mc.player != null && mc.screen == null && mc.getOverlay() == null
                && !mc.options.hideGui && mc.options.keyPlayerList.isDown();
    }

    private final GuiGraphics g;
    private final Minecraft mc = Minecraft.getInstance();
    private final Font font = mc.font;
    private final JsonObject state = MatchClient.state();
    private final MatchPreview map = MatchPreview.read(state);
    private final JsonObject[][] teams = new JsonObject[2][LANES.size()];
    private final List<Component> tip = new ArrayList<>();
    private final int screenX, screenY, left, top, mx, my;
    private final float scale;

    private MatchScoreboard(GuiGraphics graphics) {
        g = graphics;
        scale = Math.min(1.50f, Math.min((g.guiWidth() - 12f) / WIDTH, (g.guiHeight() - 12f) / HEIGHT));
        left = Math.round((g.guiWidth() - WIDTH * scale) * .5f);
        top = Math.round((g.guiHeight() - HEIGHT * scale) * .5f);
        var window = mc.getWindow();
        boolean hover = !mc.mouseHandler.isMouseGrabbed();
        screenX = hover ? (int)(mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, window.getScreenWidth())) : -1;
        screenY = hover ? (int)(mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, window.getScreenHeight())) : -1;
        mx = (int)((screenX - left) / scale);
        my = (int)((screenY - top) / scale);
        for (var raw : state.getAsJsonArray("players")) {
            var seat = raw.getAsJsonObject();
            int lane = LANES.indexOf(string(seat, "lane", ""));
            int side = value(seat, "side");
            if (lane >= 0 && (side == 0 || side == 1)) teams[side][lane] = seat;
        }
    }

    private void draw() {
        g.nextStratum();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x68030914);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        MatchScreen.plate(g, 0, 0, WIDTH, HEIGHT, 0xfc102331, 0xfc07121e, 0xff968459);
        g.fillGradient(7, 3, WIDTH - 7, 33, 0xff1b3040, 0xff0a1825);
        text(fit(map.displayName(state), 123), 18, 13, GOLD);
        int center = WIDTH / 2;
        for (int side = 0; side < 2; side++) {
            int direction = side == 0 ? -1 : 1;
            int color = side == 0 ? BLUE : RED;
            int kills = value(state, side == 0 ? "blueKills" : "redKills");
            MatchArt.icon(g, side == 0 ? "blue" : "red", center + direction * 83 - 13, 4, 26);
            g.pose().pushMatrix();
            g.pose().translate(center + direction * 52, 10);
            g.pose().scale(1.45f, 1.45f);
            center(String.valueOf(kills), 0, 0, color);
            g.pose().popMatrix();
            MatchScreen.diamond(g, center + direction * 28, 17, 2, 0xff907a50);
        }
        center(clock(value(state, "time")), center, 13, LIGHT);
        String mode = !flag(state, "bots") ? "玩家对战" : "人机 · " + switch (string(state, "difficulty", "")) {
            case "hard" -> "困难";
            case "easy" -> "简单";
            default -> "普通";
        };
        text(mode, WIDTH - 18 - font.width(mode), 13, DIM);
        int mine = value(state, "side");
        team(mine, 35, true);
        team(1 - mine, 210, false);
        g.fill(16, 386, WIDTH - 16, 387, 0xff455260);
        center("悬停查看装备和状态   ·   雾中仅保留上次可见的等级和装备", center, 392, DIM);
        g.pose().popMatrix();
        if (!tip.isEmpty()) {
            g.nextStratum();
            var lines = HeroResourceBars.components(tip, font, g.guiWidth());
            g.renderTooltip(font, lines, screenX, screenY, DefaultTooltipPositioner.INSTANCE, null);
        }
    }

    private void team(int side, int y, boolean allied) {
        int color = side == 0 ? BLUE : RED;
        int stripe = side == 0 ? 0xff183c51 : 0xff452e40;
        g.fillGradient(8, y, WIDTH - 8, y + 21, stripe, side == 0 ? 0xff132c40 : 0xff362535);
        g.fill(8, y, 10, y + 21, color);
        text((side == 0 ? "蓝方" : "红方") + (allied ? "  ·  我方" : "  ·  敌方"), 17, y + 6, color);
        int objective = allied ? value(state, "objectiveBounty") : 0;
        if (objective > 0) {
            text(fit("战略点 +" + objective, 70), 78, y + 6, GOLD);
            if (over(78, y, 70, 21)) {
                tip.add(SkeletonGuide.text("战略点赏金  +" + objective + " 金", GOLD));
                tip.add(SkeletonGuide.text("摧毁敌方防御塔或击杀史诗野怪时，全队平分额外金币。", LIGHT));
            }
        }
        center("击杀 / 阵亡 / 助攻", 192, y + 6, LIGHT);
        center("基石符文", 263, y + 6, LIGHT);
        center("装备", 370, y + 6, LIGHT);
        center("状态", 506, y + 6, LIGHT);
        for (int lane = 0; lane < LANES.size(); lane++) {
            var seat = teams[side][lane];
            int rowY = y + 22 + lane * ROW;
            boolean self = isSelf(seat, state);
            boolean hover = over(8, rowY, WIDTH - 16, ROW - 1);
            g.fill(8, rowY, WIDTH - 8, rowY + ROW - 1,
                    self ? 0xff343528 : hover ? stripe : lane % 2 == 0 ? 0xff132332 : 0xff0e1d2b);
            if (self) g.fill(8, rowY, 10, rowY + ROW - 1, GOLD);
            if (!map.singleLane()) MatchArt.icon(g, LANES.get(lane), 12, rowY + 6, 17);
            else if (seat != null) MatchArt.icon(g, flag(seat, "bot") ? "bot_ai" : "human", 12, rowY + 6, 17);
            if (seat == null) {
                text("空位", 67, rowY + 10, DIM);
                continue;
            }
            row(seat, rowY, side, self);
        }
    }

    private void row(JsonObject seat, int y, int side, boolean self) {
        String hero = string(seat, "hero", "");
        String name = string(seat, "name", "");
        String rune = string(seat, "keystone", "");
        boolean offline = flag(seat, "offline");
        int revival = value(seat, "respawn");
        var data = seat.has("score") && seat.get("score").isJsonObject() ? seat.getAsJsonObject("score") : null;
        boolean stale = data != null && data.has("seen");
        portrait(g, hero, self ? "ring_gold" : side == 0 ? "ring_blue" : "ring_red", 33, y + 1, 27);
        if (data == null || stale || revival > 0) g.fill(33, y + 1, 60, y + 28, 0x74040c14);
        g.fill(49, y + 16, 65, y + 29, 0xff09121c);
        center(data == null ? "?" : String.valueOf(value(data, "level")), 57, y + 18, stale ? DIM : GOLD);
        text(fit(ClientRoster.name(hero), 80), 69, y + 4, self ? GOLD : LIGHT);
        String detail = offline ? "已离线" : revival > 0 ? "复活  " + revival + " 秒" : data == null ? "未发现"
                : stale ? "上次  " + clock(value(data, "seen")) : name;
        text(fit(detail, 80), 69, y + 17, revival > 0 ? RED : DIM);
        if (over(8, y, 142, ROW)) {
            tip.add(SkeletonGuide.text(name + (self ? " · 自己" : flag(seat, "bot") ? " · 电脑" : " · 玩家"), GOLD));
            String lane = map.singleLane() ? "" : HeroRoles.laneName(string(seat, "lane", "")) + " · ";
            tip.add(SkeletonGuide.text(ClientRoster.name(hero) + " · " + lane + HeroRoles.role(hero), LIGHT));
            if (data == null || stale) tip.add(SkeletonGuide.text(data == null ? "未获得该英雄的视野"
                    : "最后可见于 " + clock(value(data, "seen")), DIM));
            else if (self) {
                String task = ClientStats.gear(state).laneTask();
                if (!task.isBlank()) tip.add(SkeletonGuide.colored(task, GREEN));
            }
        }
        String kda = value(seat, "kills") + " / " + value(seat, "deaths") + " / " + value(seat, "assists");
        int bounty = value(seat, "bounty");
        center(kda, 192, y + (bounty > 0 ? 4 : 10), self ? GOLD : LIGHT);
        if (bounty > 0) {
            center("赏金 +" + bounty, 192, y + 17, GOLD);
            if (over(151, y, 78, ROW)) tip.add(SkeletonGuide.text("击杀该英雄时额外获得  " + bounty + " 金币", GOLD));
        }
        int path = (int)number(seat, "runePath", -1), key = (int)number(seat, "runeKey", -1);
        if (path >= 0 && key >= 0) RunePanel.keystone(g, path, key, 231, y + 5, 19);
        text(fit(rune, 46), 253, y + 10, 0xffe3ceff);
        if (over(230, y, 70, ROW) && RuneAtlas.key(path, key) >= 0) {
            var tree = RuneBook.PATHS.get(path);
            tip.add(SkeletonGuide.text(tree.name() + " · " + rune, tree.color()));
            tip.add(SkeletonGuide.colored(tree.keys().get(key).description(), LIGHT));
        }
        if (data == null) {
            center("未知", 370, y + 10, DIM);
            center("未知", 506, y + 10, DIM);
            return;
        }
        int count = slotCount(data), size = count > MatchItems.SLOTS ? 18 : 21;
        int start = 370 - (count * (size + 1) - 1) / 2, rowY = y + (ROW - size) / 2;
        for (int i = 0; i < count; i++) {
            int x = start + i * (size + 1);
            boolean hover = over(x, rowY, size, size);
            drawSlot(g, font, data, i, x, rowY, size, hover);
            if (hover) gearTooltip(tip, data, i, self, state);
        }
        if (stale) center("视野外", 506, y + 10, DIM);
        else effects(data.has("effects") && data.get("effects").isJsonArray() ? data.getAsJsonArray("effects") : null,
                y, string(seat, "id", name));
    }

    static boolean isSelf(JsonObject seat, JsonObject state) {
        String id = string(seat, "id", "");
        return !id.isBlank() && id.equals(string(state, "self", ""));
    }

    static int slotCount(JsonObject data) {
        return MatchItems.SLOTS + (data != null && ClientStats.gear(data).bootSlot() ? 1 : 0);
    }

    // This slot is separate even when the six regular slots contain empty entries.
    static String equipmentId(JsonObject data, int slot) {
        if (data == null || slot < 0 || slot > MatchItems.SLOTS) return "";
        if (slot == MatchItems.SLOTS) return ClientStats.gear(data).boots();
        if (!data.has("equipment") || !data.get("equipment").isJsonArray()) return "";
        var slots = data.getAsJsonArray("equipment");
        return slot < slots.size() && slots.get(slot).isJsonPrimitive() && slots.get(slot).getAsJsonPrimitive().isString()
                ? slots.get(slot).getAsString() : "";
    }

    static void drawSlot(GuiGraphics g, Font font, JsonObject data, int slot, int x, int y, int size, boolean hover) {
        boolean shoes = slot == MatchItems.SLOTS;
        var item = MatchItems.find(equipmentId(data, slot));
        int rim = shoes ? BLUE : item == null ? 0xff283847 : 0xff766947;
        g.fill(x, y, x + size, y + size, hover && (shoes || item != null) ? GOLD : rim);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, shoes ? 0xff102537 : 0xff08121b);
        int pad = size > 19 ? 2 : 1;
        if (item != null) MatchItemArt.icon(g, item, x + pad, y + pad, size - pad * 2);
        else if (shoes) g.drawCenteredString(font, "鞋", x + size / 2, y + (size - 9) / 2, BLUE);
        if (data.has("seen")) g.fill(x, y, x + size, y + size, 0x63030b16);
    }

    static String privateGearInfo(JsonObject data, int slot, boolean self, JsonObject state) {
        if (!self || data == null || data.has("seen")) return "";
        String id = equipmentId(data, slot);
        // The local economy snapshot can arrive one update before the inspection response.
        if (id.isBlank() || !id.equals(equipmentId(state, slot))) return "";
        return ClientStats.gear(state).detail(id);
    }

    static void gearTooltip(List<Component> tip, JsonObject data, int slot, boolean self, JsonObject state) {
        if (data == null || slot < 0 || slot >= slotCount(data)) return;
        var item = MatchItems.find(equipmentId(data, slot));
        boolean shoes = slot == MatchItems.SLOTS;
        if (item == null && !shoes) return;
        if (shoes) tip.add(SkeletonGuide.text("独立鞋格 · 下路任务奖励", BLUE));
        if (item != null) {
            tip.add(SkeletonGuide.text(item.name() + "   " + item.price() + " 金", GOLD));
            MatchItemArt.details(tip, item, privateGearInfo(data, slot, self, state));
        }
        if (data.has("seen")) tip.add(SkeletonGuide.text("记录于 " + clock(value(data, "seen")), DIM));
    }

    static void portrait(GuiGraphics g, String hero, String rim, int x, int y, int size) {
        var portrait = PORTRAITS.computeIfAbsent(hero, id -> {
            var texture = CostumePortrait.texture(ClientRoster.assetKey(id));
            return Minecraft.getInstance().getResourceManager().getResource(texture).isPresent()
                    ? texture : CostumePortrait.texture(ClientRoster.artHero(id));
        });
        g.blit(RenderPipelines.GUI_TEXTURED, portrait, x, y, 0, 0, size, size, 192, 192, 192, 192);
        MatchArt.icon(g, rim, x, y, size);
    }

    private void effects(JsonArray effects, int y, String owner) {
        if (effects == null || effects.isEmpty()) {
            center("—", 506, y + 10, 0xff526779);
            return;
        }
        int count = effects.size();
        for (int i = 0; i < Math.min(5, count); i++) {
            var raw = effects.get(i).getAsJsonObject();
            var id = string(raw, "id", "");
            var def = ArenaCatalog.clientSnapshot().buffs().get(id);
            String kind = string(def, "kind", "");
            int color = kind.equals("debuff") || kind.equals("mark") ? RED : GREEN;
            int seconds = value(raw, "seconds");
            String time = effectTime(seconds);
            int x = 506 - Math.min(5, count) * 12 + 24 * i;
            if (over(x, y, 24, ROW)) {
                g.renderOutline(x, y + 1, 23, ROW - 2, GOLD);
                if (count > 5 && i == 4) {
                    var more = new BuffHover.Key(BuffHover.Panel.TAB, owner, i, "+" + BuffHover.identity(raw));
                    BuffHover.offer(more, screenX, screenY, () -> effects.asList().stream().skip(4)
                            .flatMap(e -> BuffDetails.lines(e.getAsJsonObject()).stream()).toList());
                } else BuffHover.effect(BuffHover.Panel.TAB, owner, i, raw, screenX, screenY);
            }
            if (count > 5 && i == 4) {
                center("+" + (count - 4), x + 12, y + 10, GOLD);
                continue;
            }
            effectIcon(g, raw, x + 4, y + 2);
            String shortTime = seconds >= 100 ? (seconds / 60) + "m" : time;
            center(shortTime, x + 12, y + 19, color);
        }
    }

    static String effectTime(int seconds) {
        return seconds <= 0 ? "∞" : seconds + "s";
    }

    /** Match HUD, Tab and detailed inspection share the same server-supplied icon. */
    static void effectIcon(GuiGraphics g, JsonObject row, int x, int y) {
        String id = string(row, "id", "");
        if (id.startsWith("rune_")) {
            int icon = RuneAtlas.icon(string(row, "runeIcon", ""));
            if (icon >= 0) {
                RuneAtlas.draw(g, icon, x, y, 16, -1);
                return;
            }
        }
        String item = switch (id) {
            case "blue" -> "minecraft:heart_of_the_sea";
            case "red" -> "minecraft:magma_cream";
            case "dragon", "dragon1", "dragon2", "dragon3" -> "minecraft:dragon_breath";
            case "dragonSoul" -> "minecraft:end_crystal";
            case "scuttle" -> "minecraft:turtle_scute";
            case "ancient" -> "minecraft:dragon_egg";
            case "shield" -> "minecraft:shield";
            default -> null;
        };
        if (item != null) MatchItemArt.icon(g, item, x, y, 16);
        else if (id.startsWith("rune_") && id.length() == 6 && id.charAt(5) >= '0' && id.charAt(5) <= '4')
            RunePanel.pathIcon(g, id.charAt(5) - '0', x, y, 16);
        else {
            var icon = SYMBOLS.computeIfAbsent(id, key -> {
                var asset = Identifier.tryParse("mobarena:status/" + ClientRoster.assetKey(key));
                return asset != null && Minecraft.getInstance().getResourceManager().getResource(
                        asset.withPath("textures/gui/sprites/" + asset.getPath() + ".png")).isPresent()
                        ? asset : Identifier.fromNamespaceAndPath("mobarena", "status/mark");
            });
            g.blitSprite(RenderPipelines.GUI_TEXTURED, icon, x, y, 16, 16);
        }
    }

    private static int value(JsonObject object, String field) { return (int)number(object, field, 0); }
    private static String clock(int seconds) {
        return (seconds / 60 < 10 ? "0" : "") + seconds / 60 + (seconds % 60 < 10 ? ":0" : ":") + seconds % 60;
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }

    private String fit(String value, int width) {
        return font.width(value) <= width ? value : font.plainSubstrByWidth(value, width - font.width("…")) + "…";
    }

    private void text(String value, int x, int y, int color) { g.drawString(font, value, x, y, color, false); }
    private void center(String value, int x, int y, int color) { text(value, x - font.width(value) / 2, y, color); }
}
