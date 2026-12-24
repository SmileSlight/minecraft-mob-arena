package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;

public final class StatusStrip {
    private record Badge(Identifier sprite, String clock, List<Component> description, ItemStack item,
                         int remaining, int duration, int color, int stacks, String identity) {
        Badge(Identifier sprite, String clock, List<Component> description) { this(sprite,clock,description,null,0,0,GOOD,0,sprite.toString()); }
    }

    private static final int CELL = 24;
    private static final int ICON = 16;
    private static final int ROW = 26;
    private static final int GOOD = 0x9ddbc2;
    private static final int BAD = 0xf3b7a4;
    private static Wire.Guards guards;
    private static Wire.State lastState;
    private static long guardTime, stateTime, lastTick = Long.MIN_VALUE;
    private static List<Badge> current = List.of();
    private static JsonArray statuses;
    private static long statusTime;
    private static final Map<Identifier, Integer> nativeDurations = new HashMap<>();
    record HudBounds(int left, int bottom, int cell, int row, int columns, int count) {
        boolean contains(double mouseX, double mouseY) {
            if (mouseX < left || mouseY < 0 || mouseY >= bottom) return false;
            // GUI coordinates are fractional. The last pixel of each badge belongs to that same row.
            int column = (int)Math.floor((mouseX - left) / cell);
            int line = (int)Math.ceil((bottom - mouseY) / row) - 1;
            return column < columns && line >= 0 && (long)line * columns + column < count;
        }
    }
    private static HudBounds hudBounds;

    private StatusStrip() {}

    static void init() {
        BuffHover.init();
        ClientPlayNetworking.registerGlobalReceiver(Wire.Statuses.TYPE, (value, context) -> {
            try {
                var parsed = JsonParser.parseString(value.json());
                if (!parsed.isJsonArray()) return;
                statuses = parsed.getAsJsonArray();
                statusTime = context.client().level == null ? 0 : MatchClient.gameTime(context.client().level.getGameTime());
                lastTick = Long.MIN_VALUE;
            } catch (RuntimeException ignored) {
                // A malformed optional snapshot must not discard the last complete status list.
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(Wire.Guards.TYPE, (value, context) -> {
            guards = value;
            guardTime = context.client().level == null ? 0 : MatchClient.gameTime(context.client().level.getGameTime());
            lastTick = Long.MIN_VALUE;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> reset());
    }

    private static void reset() {
        BuffHover.clear();
        lastTick = Long.MIN_VALUE;
        guards = null;
        lastState = null;
        current = List.of();
        statuses = null;
        nativeDurations.clear();
        hudBounds = null;
    }

    private static String clock(int ticks) {
        if (ticks < 0) return "∞";
        double sec = EngineClock.ticksToSeconds(ticks, Minecraft.getInstance().level);
        long tenths = (long) Math.ceil(sec * 10.0 - 1e-6);
        if (tenths < 100) return (tenths / 10) + "." + (tenths % 10) + "s";
        long seconds = (long) Math.ceil(sec - 1e-6);
        return seconds < 60 ? seconds + "s" : (seconds / 60) + "m";
    }

    private static void hero(List<Badge> result, String id, String name, int ticks, int color, String effect) {
        if (ticks <= 0) return;
        String remaining = clock(ticks);
        result.add(new Badge(Identifier.fromNamespaceAndPath("mobarena", "status/" + id), remaining,
                List.of(Component.literal(name).withColor(color), SkeletonGuide.colored(effect, 0xe6e5d9),
                        SkeletonGuide.colored("剩余 " + remaining, 0xa7b6bc))));
    }

    private static Badge fromJson(JsonObject row, int elapsed, Minecraft mc) {
        String id = ClientRoster.string(row, "id", "mark");
        double shield = ClientRoster.number(row, "shield", 0);
        int remaining = (int)Math.clamp(ClientRoster.number(row, "remaining", 0), -1, Integer.MAX_VALUE);
        if (remaining == 0 && shield > 0 && ClientRoster.number(row, "duration", 1) == 0) remaining = -1;
        if (remaining >= 0) {
            remaining -= elapsed;
            if (remaining <= 0) return null;
        }
        JsonObject definition = ArenaCatalog.clientSnapshot().buffs().get(id);
        String hero = ClientRoster.string(row, "hero", "");
        String skillId = ClientRoster.string(row, "skill", id);
        JsonObject source = hero.isEmpty() ? new JsonObject() : ClientRoster.skill(hero, skillId);
        String kind = ClientRoster.string(row, "kind", ClientRoster.string(definition, "kind", "buff"));
        String category = kind.toLowerCase(java.util.Locale.ROOT);
        int color = category.contains("debuff") || category.equals("mark") ? BAD : GOOD;
        int stacks = (int)Math.clamp(ClientRoster.number(row, "stacks", 1), 1, Integer.MAX_VALUE);
        boolean stackable = stacks > 1 || ClientRoster.number(definition, "maxStacks", 1) > 1;
        Identifier sprite = Identifier.fromNamespaceAndPath("mobarena", "status/" + ClientRoster.assetKey(id));
        ItemStack item = null;
        if (mc.getResourceManager().getResource(sprite.withPath("textures/gui/sprites/" + sprite.getPath() + ".png")).isEmpty()) {
            sprite = Identifier.fromNamespaceAndPath("mobarena", "status/mark");
            String selector = ClientRoster.statusIcon(id);
            if (!selector.isEmpty()) {
                item = new ItemStack(Items.PAPER);
                item.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", selector));
            }
        }
        if ((shield > 0 || row.has("shieldType")) && !hero.isEmpty() && !source.isEmpty()) {
            item = new ItemStack(Items.PAPER);
            int slot = (int)ClientRoster.number(source, "slot", 0) + 1;
            item.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", ClientRoster.skillSelector(hero, skillId, slot)));
        }
        int duration = Math.max(remaining, (int)Math.clamp(ClientRoster.number(row, "duration", remaining), 0, Integer.MAX_VALUE));
        return new Badge(sprite, clock(remaining), BuffDetails.lines(row, remaining, duration), item,
                remaining, duration, color, stackable ? stacks : 0, BuffHover.identity(row));
    }

    private static List<Badge> entries(Minecraft mc) {
        Wire.State s = SkeletonClient.state();
        if (mc.player == null || mc.level == null) return List.of();
        long now = MatchClient.gameTime(mc.level.getGameTime());
        if (lastState != s) {
            stateTime = now;
            lastState = s;
            lastTick = Long.MIN_VALUE;
        }
        if (now == lastTick) return current;
        lastTick = now;
        List<Badge> result = new ArrayList<>();
        if (statuses != null) {
            int elapsed = (int)Math.clamp(now - statusTime, 0, Integer.MAX_VALUE);
            for (var raw : statuses) {
                if (!raw.isJsonObject()) continue;
                try {
                    Badge badge = fromJson(raw.getAsJsonObject(), elapsed, mc);
                    if (badge != null) result.add(badge);
                } catch (RuntimeException ignored) {
                    // One extension-provided row must not hide valid badges from other sources.
                }
            }
        } else if (s != null && s.active()) {
            // Until the full status snapshot arrives only show information present in the legacy packets.
            int age = (int)Math.clamp(now - stateTime, 0, Integer.MAX_VALUE);
            hero(result, "skeleton_stride_040", "游射", s.strideTicks() - age, GOOD, "远射命中后暂时加速。");
            hero(result, "attack_haste", "攻速提升", s.hasteTicks() - age, GOOD, "缩短两次普攻之间的间隔。");
            if (guards != null && s.shield() > 0) {
                int shieldAge = (int)Math.clamp(now - guardTime, 0, Integer.MAX_VALUE);
                if (guards.w() > 0) hero(result, "retreat_guard", "护盾", guards.wTicks() - shieldAge, 0x9bdcff,
                        "还可吸收 " + (int)Math.ceil(guards.w()) + " 点伤害。");
                if (guards.e() > 0) hero(result, "volley_guard", "护盾", guards.eTicks() - shieldAge, 0x9eeadd,
                        "还可吸收 " + (int)Math.ceil(guards.e()) + " 点伤害。");
            }
            Wire.Debuffs d = SkeletonClient.debuffs();
            if (d != null) {
                int elapsed = SkeletonClient.debuffAge(now);
                hero(result, "bone_notch", "骨刺", d.markTicks() - elapsed, BAD, "身上附有骨刺标记。");
                hero(result, "root", "禁锢", d.rootTicks() - elapsed, BAD, "无法移动或使用位移技能。");
                hero(result, "armor_break", "破甲", d.breakTicks() - elapsed, BAD, "护甲降低，受到的物理伤害提高。");
                hero(result, "slow", "减速", d.slowTicks() - elapsed, BAD, "移动速度降低，可用净化解除。");
            }
        }
        Set<Identifier> nativeIds = new HashSet<>();
        mc.player.getActiveEffects().stream().filter(MobEffectInstance::showIcon)
                .sorted(Comparator.comparing(effect -> BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value())))
                .forEach(effect -> {
                    Identifier id = BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
                    nativeIds.add(id);
                    int ticks = effect.isInfiniteDuration() ? -1 : effect.getDuration();
                    int duration = ticks < 0 ? 0 : nativeDurations.merge(id, ticks, Math::max);
                    var lines = new ArrayList<Component>();
                    PotionContents.addPotionTooltip(List.of(effect), lines::add, 1f, mc.level.tickRateManager().tickrate());
                    result.add(new Badge(id.withPrefix("mob_effect/"), clock(ticks), lines, null, ticks, duration,
                            effect.getEffect().value().isBeneficial() ? GOOD : BAD, 0, id.toString()));
                });
        nativeDurations.keySet().retainAll(nativeIds);
        current = result;
        return current;
    }

    static void drawHud(GuiGraphics g, int left, int bottom) {
        drawHud(g, left, bottom, g.guiWidth() - 8, 1);
    }

    static void drawHud(GuiGraphics g, int left, int bottom, int availableWidth, float scale) {
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        boolean active = CombatPanels.cursorAvailable() && !SkeletonClient.skillInputHeld();
        int x = active ? (int)(mc.mouseHandler.xpos() * g.guiWidth() / Math.max(1, window.getScreenWidth())) : -1;
        int y = active ? (int)(mc.mouseHandler.ypos() * g.guiHeight() / Math.max(1, window.getScreenHeight())) : -1;
        drawHud(g, left, bottom, availableWidth, scale, x, y, 2 + CastProgressBar.reserved(scale));
    }

    static void drawHud(GuiGraphics g, int left, int bottom, int availableWidth, float scale, int mouseX, int mouseY, int ceiling) {
        hudBounds = null;
        List<Badge> badges = entries(Minecraft.getInstance());
        if (badges.isEmpty()) return;
        int cell = Math.max(1, Math.round(CELL * scale)), row = Math.max(1, Math.round(ROW * scale));
        int columns = Math.min(badges.size(), Math.max(1, Math.min(availableWidth, g.guiWidth() - 8) / cell));
        int start = Math.clamp(left, 4, Math.max(4, g.guiWidth() - columns * cell - 4));
        int maximum = Math.max(0, (bottom - ceiling) / row) * columns;
        if (maximum == 0) return;
        boolean overflow = badges.size() > maximum;
        hudBounds = new HudBounds(start, bottom, cell, row, columns, Math.min(badges.size(), maximum));
        int visible = Math.min(badges.size(), maximum) - (overflow ? 1 : 0);
        for (int i = 0; i < visible; i++) {
            int x = start + i % columns * cell, y = bottom - row * (1 + i / columns);
            boolean hover = mouseX >= x && mouseX < x + cell && mouseY >= y && mouseY < y + row;
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().scale(scale, scale);
            var badge = badges.get(i);
            draw(g, badge, 0, 0, hover);
            if (hover) BuffHover.offer(new BuffHover.Key(BuffHover.Panel.STRIP, "self", i, badge.identity),
                    mouseX, mouseY, badge::description);
            g.pose().popMatrix();
        }
        if (overflow) {
            int x = start + visible % columns * cell, y = bottom - row * (1 + visible / columns);
            boolean hover = mouseX >= x && mouseX < x + cell && mouseY >= y && mouseY < y + row;
            if (hover) {
                int first = visible;
                BuffHover.offer(new BuffHover.Key(BuffHover.Panel.STRIP, "self", first, "+" + badges.get(first).identity),
                        mouseX, mouseY, () -> badges.stream().skip(first).flatMap(b -> b.description.stream()).toList());
            }
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().scale(scale, scale);
            g.fill(0, 0, CELL - 2, ROW - 2, hover ? 0xec675534 : 0xec292a2a);
            String more = "+" + (badges.size() - visible);
            var font = Minecraft.getInstance().font;
            g.drawString(font, more, (CELL - font.width(more)) / 2, (ROW - 9) / 2, 0xfff7efe4, true);
            g.pose().popMatrix();
        }
    }

    static boolean hudContains(double mouseX, double mouseY) {
        return hudBounds != null && hudBounds.contains(mouseX, mouseY);
    }

    static int hudTop(int fallback) {
        var bounds = hudBounds;
        return bounds == null || bounds.count() == 0 ? fallback
                : bounds.bottom() - ((bounds.count() + bounds.columns() - 1) / bounds.columns()) * bounds.row();
    }

    public static void inventory(Screen screen, GuiGraphics g, int mouseX, int mouseY) {
        if (!(screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen)) return;
        var mc = Minecraft.getInstance();
        var badges = entries(mc);
        if (badges.isEmpty()) { BuffHover.inventoryReady(null); return; }
        int bottom = (g.guiHeight() - 166) / 2 - 2;
        // Creative tabs occupy both edges of the panel. Use its left gutter;
        // survival keeps the row above the panel even with the recipe book expanded.
        boolean creative = screen instanceof CreativeModeInventoryScreen;
        int available = creative ? (g.guiWidth() - 195) / 2 - 4 : g.guiWidth() - 8;
        int columns = Math.min(badges.size(), Math.max(1, available / CELL));
        int left = creative ? Math.max(1, available - columns * CELL) : (g.guiWidth() - columns * CELL) / 2;
        int selected = -1;
        for (int i = 0; i < badges.size(); i++) {
            int x = left + (i % columns) * CELL;
            int y = creative ? Math.max(2, bottom) + i / columns * ROW : Math.max(1, bottom - ROW) - i / columns * ROW;
            if (y < 0) y = bottom + 170 + (i / columns - 1) * ROW;
            boolean hover = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + ROW;
            var badge = badges.get(i);
            draw(g, badge, x, y, hover);
            if (hover) selected = i;
        }
        var key = selected < 0 ? null : new BuffHover.Key(BuffHover.Panel.INVENTORY,
                "self", selected, badges.get(selected).identity);
        if (BuffHover.inventoryReady(key))
            g.setComponentTooltipForNextFrame(mc.font, badges.get(selected).description(), mouseX, mouseY);
    }

    private static void draw(GuiGraphics g, Badge badge, int x, int y, boolean hover) {
        int cx = x + CELL / 2;
        g.fill(cx - 9, y, cx + 9, y + 18, hover ? 0xfff2cf8f : 0xec292a2a);
        g.fill(cx - 9, y, cx + 9, y + 1, 0xff000000 | badge.color());
        if (badge.item()!=null) g.renderItem(badge.item(),cx-ICON/2,y+1);
        else g.blitSprite(RenderPipelines.GUI_TEXTURED, badge.sprite(), cx - ICON / 2, y + 1, ICON, ICON);
        if (badge.remaining() > 0 && badge.duration() > 0) {
            float partial = MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            RadialCooldown.draw(g, cx - ICON / 2, y + 1, ICON, (badge.remaining() - partial) / badge.duration(), 0xb10a1019);
        }
        var font = Minecraft.getInstance().font;
        if (badge.stacks() > 0) {
            String count = badge.stacks() > 99 ? "99+" : Integer.toString(badge.stacks());
            int right = cx + ICON / 2, left = right - font.width(count);
            // Draw after the radial mask so layers stay readable throughout the countdown.
            g.fill(left - 1, y + 8, right + 1, y + 17, 0xf011151b);
            g.drawString(font, count, left, y + 8, 0xffffe1ad, false);
        }
        g.drawString(font, badge.clock(), cx - font.width(badge.clock()) / 2, y + 17, 0xfff7efe4, true);
    }
}
