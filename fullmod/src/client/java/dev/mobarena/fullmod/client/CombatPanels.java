package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Optional horizontal combat panel. Empty equipment/summoner slots confer no gameplay capability. */
public final class CombatPanels {
    private static final int WIDTH = 588, HEIGHT = 125;
    private static final int SKILLS_X = 275, SKILLS_Y = 35, SKILL_SIZE = 33, SKILL_STEP = 37;
    private static final int PASSIVE_X = SKILLS_X - 25, SUMMONERS_X = SKILLS_X + 152, EQUIPMENT_X = 486;
    private static final int FRAME = 0xff73694b, INK = 0xf5111e22, TITLE = 0xffedcd8c, TEXT = 0xe6e5d9;
    private static double pointerX = -1, pointerY = -1;
    private static int draggingSkill;

    private record Layout(float left, float top, float scale) {
        double x(double screenX) { return (screenX - left) / scale; }
        double y(double screenY) { return (screenY - top) / scale; }
    }

    private CombatPanels() {}

    private static Layout layout(int width, int height) {
        float scale = Math.max(.25f, Math.min(1.15f, Math.min((width - 12f) / WIDTH, (height - 12f) / (HEIGHT + 20))));
        return new Layout((width - WIDTH * scale) / 2, height - HEIGHT * scale - 4, scale);
    }

    private static Layout layout() {
        var window = Minecraft.getInstance().getWindow();
        return layout(window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }

    public static boolean visible() {
        var mc = Minecraft.getInstance();
        return SkeletonClient.active() && CombatPreferences.details() && mc.player != null
                && !mc.player.isSpectator() && !mc.options.hideGui;
    }

    static boolean cursorAvailable() {
        var mc = Minecraft.getInstance();
        return MobaCamera.active() && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()
                && !mc.mouseHandler.isMouseGrabbed();
    }

    public static void pointerMoved(double guiX, double guiY) { pointerX = guiX; pointerY = guiY; }

    public static boolean pointerOverPanel() {
        if (!visible()) return false;
        var bounds = layout();
        return inside(bounds.x(pointerX), bounds.y(pointerY), 0, 0, WIDTH, HEIGHT)
                || StatusStrip.hudContains(pointerX, pointerY);
    }

    public static int hoverSkill() {
        if (!visible() || !cursorAvailable()) return 0;
        var bounds = layout();
        double x = bounds.x(pointerX), y = bounds.y(pointerY);
        for (int slot = 2; slot <= 5; slot++)
            if (inside(x, y, SKILLS_X + (slot - 2) * SKILL_STEP, SKILLS_Y, SKILL_SIZE, SKILL_SIZE)) return slot;
        return 0;
    }

    public static boolean onClick(double guiX, double guiY, int button) {
        pointerMoved(guiX, guiY);
        if (button == 1 && draggingSkill != 0) {
            draggingSkill = 0;
            SkeletonClient.cancelSkillDrag();
            return true;
        }
        if (!pointerOverPanel()) return false;
        if (button == 1) {
            if (draggingSkill != 0 || SkeletonClient.previewSlot() != 0) SkeletonClient.cancelSkillDrag();
            draggingSkill = 0;
        } else if (button == 0 && hoverSkill() != 0) {
            int slot = hoverSkill();
            var state = SkeletonClient.state();
            if (state != null && (SkeletonClient.ctrl() || SkeletonGuide.rank(state, slot) > 0 && SkillBadges.remainingTicks(state, slot) <= 0)) {
                draggingSkill = slot;
                SkeletonClient.beginSkillDrag(draggingSkill);
            }
        }
        return true;
    }

    public static boolean onRelease(double guiX, double guiY, int button) {
        pointerMoved(guiX, guiY);
        if (button == 0 && draggingSkill != 0) {
            draggingSkill = 0;
            if (visible()) SkeletonClient.releaseSkillDrag();
            else SkeletonClient.cancelSkillDrag();
            return true;
        }
        return pointerOverPanel();
    }

    static void hidden() { pointerX = pointerY = -1; draggingSkill = 0; }

    static void draw(GuiGraphics graphics, Minecraft mc, Wire.State wire) {
        var state = ClientStats.current();
        var bounds = layout(graphics.guiWidth(), graphics.guiHeight());
        double mx = bounds.x(pointerX), my = bounds.y(pointerY);
        boolean canHover = cursorAvailable();
        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.left(), bounds.top());
        graphics.pose().scale(bounds.scale(), bounds.scale());
        frame(graphics, 0, 0, WIDTH, HEIGHT, INK);
        graphics.fillGradient(2, 2, WIDTH - 2, 18, 0xff263a3a, 0xff18292e);
        graphics.fill(178, 2, 180, HEIGHT - 2, 0xff465548);
        graphics.fill(EQUIPMENT_X - 9, 2, EQUIPMENT_X - 7, HEIGHT - 2, 0xff465548);
        drawAttributes(graphics, mc.font, state);
        drawPortrait(graphics, mc, state, wire);
        for (int slot = 2; slot <= 5; slot++) {
            int x = SKILLS_X + (slot - 2) * SKILL_STEP;
            boolean hovered = canHover && hoverSkill() == slot;
            frame(graphics, x - 1, SKILLS_Y - 1, SKILL_SIZE + 2, SKILL_SIZE + 2,
                    hovered || SkeletonClient.previewSlot() == slot ? 0xff395448 : 0xff172b30);
            icon(graphics, kitItem(slot), x, SKILLS_Y, SKILL_SIZE, true);
            String key = List.of("Q", "W", "E", "R").get(slot - 2);
            textCenter(graphics, mc.font, key, x + SKILL_SIZE / 2, SKILLS_Y + SKILL_SIZE + 2, 0xffd8cda8);
        }
        frame(graphics, PASSIVE_X, SKILLS_Y, 22, 22, 0xff172b30);
        icon(graphics, kitItem(6), PASSIVE_X + 2, SKILLS_Y + 2, 18, true);
        textCenter(graphics, mc.font, "被动", PASSIVE_X + 11, SKILLS_Y + 27, 0xff9eaca6);
        for (int i = 0; i < 2; i++) {
            int x = SUMMONERS_X + i * 25;
            frame(graphics, x, SKILLS_Y, 23, 23, 0xff17262b);
            var placeholder = state != null && state.summoners().size() > i ? state.summoners().get(i) : null;
            drawReserved(graphics, mc.font, placeholder, x + 1, SKILLS_Y + 1, 21, state != null && state.summonersAvailable());
            textCenter(graphics, mc.font, i == 0 ? "D" : "F", x + 11, SKILLS_Y + 25, 0xff998e71);
        }
        drawBars(graphics, mc.font, state, wire);
        for (int i = 0; i < 6; i++) {
            int x = EQUIPMENT_X + i % 3 * 31, y = 26 + i / 3 * 32;
            frame(graphics, x, y, 29, 29, 0xff162a2c);
            var placeholder = state != null && state.equipment().size() > i ? state.equipment().get(i) : null;
            drawReserved(graphics, mc.font, placeholder, x + 2, y + 2, 25, state != null && state.equipmentAvailable());
        }
        textCenter(graphics, mc.font, "装备", EQUIPMENT_X + 45, 12, 0xff9eaca6);
        graphics.fill(EQUIPMENT_X, 95, EQUIPMENT_X + 91, 114, 0xff172729);
        String gold = state != null && state.goldAvailable() ? "金币 " + SkeletonGuide.value(state.gold()) : "金币 --";
        textCenter(graphics, mc.font, gold, EQUIPMENT_X + 45, 101, 0xffe3c269);
        graphics.pose().popMatrix();
        StatusStrip.drawHud(graphics, Math.round(bounds.left() + SKILLS_X * bounds.scale()),
                Math.round(bounds.top() + 33 * bounds.scale()), Math.round(198 * bounds.scale()), bounds.scale(),
                canHover ? (int)pointerX : -1, canHover ? (int)pointerY : -1);
        if (canHover) tooltip(graphics, mc, state, mx, my);
    }

    private static void drawAttributes(GuiGraphics graphics, Font font, ClientStats.Snapshot state) {
        graphics.drawString(font, "当前属性", 8, 6, TITLE, false);
        var rows = StatPresentation.rows(state);
        int perColumn = Math.max(10, (rows.size() + 1) / 2);
        float rowHeight = Math.min(10, 100f / perColumn);
        float textScale = Math.min(.75f, rowHeight / 9);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int x = 7 + i / perColumn * 85;
            int y = Math.round(22 + i % perColumn * rowHeight);
            smallText(graphics, font, row.label(), x, y, 0xffa9b9b6, 48, textScale);
            smallRight(graphics, font, row.value(), x + 80, y, 0xffe2c981, 32, textScale);
        }
    }

    private static void drawPortrait(GuiGraphics graphics, Minecraft mc, ClientStats.Snapshot state, Wire.State wire) {
        frame(graphics, 187, 24, 58, 58, 0xff2d4338);
        ItemStack portrait = new ItemStack(Items.PAPER);
        portrait.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", ClientRoster.portrait(SkeletonClient.hero())));
        icon(graphics, portrait, 190, 27, 52, false);
        textCenter(graphics, mc.font, ClientRoster.name(SkeletonClient.hero()), 215, 10, TITLE);
        frame(graphics, 202, 87, 27, 17, 0xff16282a);
        textCenter(graphics, mc.font, Integer.toString(state == null ? wire.level() : state.level()), 215, 91, 0xffead5a6);
        smallText(graphics, mc.font, "技能点 " + (state == null ? wire.points() : state.skillPoints()), 186, 109, 0xffd7be85, 59);
    }

    private static void drawBars(GuiGraphics graphics, Font font, ClientStats.Snapshot state, Wire.State wire) {
        int x = SKILLS_X, width = 198;
        double hp = state == null ? wire.hp() : state.hp(), maxHp = state == null ? wire.maxHp() : state.maxHp();
        double shield = state == null ? wire.shield() : state.shield();
        double capacity = Math.max(1, Math.max(maxHp, hp + shield));
        bar(graphics, x, 82, width, 13, hp / capacity, 0xff37725d, 0xff67b487);
        if (shield > 0) {
            int start = (int)Math.round((width - 2) * hp / capacity);
            int end = Math.min(width - 2, (int)Math.round((width - 2) * (hp + shield) / capacity));
            graphics.fillGradient(x + 1 + start, 83, x + 1 + end, 94, 0xffbfdde9, 0xff6095b2);
        }
        textCenter(graphics, font, StatPresentation.health(state), x + width / 2, 85, 0xffeff7ec);
        String resource = state == null ? "none" : state.resourceType();
        int dark = resource.equals("rage") ? 0xff872e25 : resource.equals("energy") ? 0xff807030 : 0xff245687;
        int light = resource.equals("rage") ? 0xffdc6647 : resource.equals("energy") ? 0xffd4bd5c : 0xff589abb;
        double energy = state == null ? wire.energy() : state.resource(), maxEnergy = state == null ? wire.maxEnergy() : state.maxResource();
        bar(graphics, x, 97, width, 12, maxEnergy > 0 ? energy / maxEnergy : 0, dark, light);
        textCenter(graphics, font, StatPresentation.resource(state), x + width / 2, 99, 0xffeef2eb);
        long experience = state == null ? wire.xp() : state.xp(), required = state == null ? wire.xpNeeded() : state.xpNeeded();
        bar(graphics, x, 112, width, 9, required > 0 ? experience / (double)required : 1, 0xff806229, 0xffb59d4c);
        String xp = required > 0 ? experience + "/" + required : "满级";
        smallCenter(graphics, font, xp, x + width / 2, 112, 0xfff1e7cd);
    }

    private static void drawReserved(GuiGraphics graphics, Font font, ClientStats.Slot slot,
                                     int x, int y, int size, boolean available) {
        if (!available || slot == null || !slot.enabled()) {
            textCenter(graphics, font, "--", x + size / 2, y + (size - 9) / 2, 0xff596b66);
            return;
        }
        var selector = Identifier.tryParse(slot.id());
        if (selector != null && Minecraft.getInstance().getResourceManager().getResource(
                Identifier.fromNamespaceAndPath(selector.getNamespace(), "items/" + selector.getPath() + ".json")).isPresent()) {
            ItemStack stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL, selector);
            icon(graphics, stack, x, y, size, false);
        }
        if (slot.cooldownTicks() > 0 && slot.totalCooldownTicks() > 0)
            RadialCooldown.draw(graphics, x, y, size, slot.cooldownTicks() / (double)slot.totalCooldownTicks(), 0xb10a1019);
    }

    private static void tooltip(GuiGraphics graphics, Minecraft mc, ClientStats.Snapshot state, double x, double y) {
        List<Component> lines = new ArrayList<>();
        int slot = hoverSkill();
        if (slot != 0 || inside(x, y, PASSIVE_X, SKILLS_Y, 22, 22)) {
            if (slot == 0) slot = 6;
            SkeletonGuide.tooltip(SkeletonClient.model(kitItem(slot)), lines);
            int cooldown = SkillBadges.remainingTicks(SkeletonClient.state(), slot);
            if (cooldown > 0) lines.add(SkeletonGuide.colored("剩余冷却 " + SkeletonGuide.value(cooldown / 20.0) + " 秒", TEXT));
            if (slot >= 2 && slot <= 5) lines.add(SkeletonGuide.text("左键按住拖到地面选取方向/落点，松开施放；右键取消。", 0x9caaa9));
        } else if (inside(x, y, 2, 2, 177, HEIGHT - 4)) {
            lines.addAll(StatPresentation.tooltip(state));
        } else if (inside(x, y, SUMMONERS_X, SKILLS_Y, 49, 23)) {
            lines.add(SkeletonGuide.text("召唤师技能 D / F", 0xedcd8c));
            lines.add(SkeletonGuide.text("扩展栏位预留，尚未接入；点击不会施法。", 0x9caaa9));
        } else if (inside(x, y, EQUIPMENT_X, 24, 93, 65)) {
            lines.add(SkeletonGuide.text("六格装备栏", 0xedcd8c));
            lines.add(SkeletonGuide.text("装备模块预留，尚未接入；不改变原版装备或战斗数值。", 0x9caaa9));
        } else if (inside(x, y, EQUIPMENT_X, 95, 93, 19)) {
            lines.add(SkeletonGuide.text("金币", 0xedcd8c));
            lines.add(SkeletonGuide.text(state != null && state.goldAvailable() ? "余额由战斗平台提供。" : "货币模块尚未接入，-- 不是实际余额。", 0x9caaa9));
        } else if (inside(x, y, SKILLS_X, 81, 198, 41)) {
            lines.add(SkeletonGuide.colored("生命 " + StatPresentation.health(state), TEXT));
            if (state != null && state.shield() > 0) lines.add(SkeletonGuide.colored("护盾 " + SkeletonGuide.value(state.shield()), 0x90c8dc));
            lines.add(SkeletonGuide.colored(StatPresentation.resourceName(state) + " " + StatPresentation.resource(state), TEXT));
            if (state != null) lines.add(SkeletonGuide.colored("等级 " + state.level() + "/" + state.maxLevel() + "  经验 " + state.xp() + "/" + state.xpNeeded(), TEXT));
        }
        if (!lines.isEmpty()) graphics.setComponentTooltipForNextFrame(mc.font, lines, (int)pointerX, (int)pointerY);
    }

    private static ItemStack kitItem(int slot) {
        var player = Minecraft.getInstance().player;
        return player == null ? ItemStack.EMPTY : player.getInventory().getItem(slot - 1);
    }

    private static void icon(GuiGraphics graphics, ItemStack stack, int x, int y, int size, boolean badges) {
        if (stack.isEmpty()) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(size / 16f, size / 16f);
        graphics.renderItem(stack, 0, 0);
        if (badges) graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0);
        graphics.pose().popMatrix();
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private static void frame(GuiGraphics graphics, int x, int y, int width, int height, int fill) {
        graphics.fill(x, y, x + width, y + height, FRAME);
        graphics.fillGradient(x + 1, y + 1, x + width - 1, y + height - 1, fill, 0xff101b20);
    }

    private static void bar(GuiGraphics graphics, int x, int y, int width, int height, double fraction, int dark, int light) {
        graphics.fill(x, y, x + width, y + height, 0xff6a6d50);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xff102229);
        int fill = (int)Math.round((width - 2) * Math.clamp(fraction, 0, 1));
        if (fill > 0) graphics.fillGradient(x + 1, y + 1, x + fill + 1, y + height - 1, light, dark);
    }

    private static void textCenter(GuiGraphics graphics, Font font, String value, int x, int y, int color) {
        graphics.drawString(font, value, x - font.width(value) / 2, y, color, true);
    }

    private static void smallText(GuiGraphics graphics, Font font, String value, int x, int y, int color, int maximumWidth) {
        smallText(graphics, font, value, x, y, color, maximumWidth, .75f);
    }

    private static void smallText(GuiGraphics graphics, Font font, String value, int x, int y, int color, int maximumWidth, float maximumScale) {
        float scale = Math.min(maximumScale, maximumWidth / (float)Math.max(1, font.width(value)));
        graphics.pose().pushMatrix(); graphics.pose().translate(x, y); graphics.pose().scale(scale, scale);
        graphics.drawString(font, value, 0, 0, color, false); graphics.pose().popMatrix();
    }

    private static void smallRight(GuiGraphics graphics, Font font, String value, int right, int y, int color, int maximumWidth, float maximumScale) {
        float scale = Math.min(maximumScale, maximumWidth / (float)Math.max(1, font.width(value)));
        smallText(graphics, font, value, right - Math.round(font.width(value) * scale), y, color, maximumWidth, maximumScale);
    }

    private static void smallCenter(GuiGraphics graphics, Font font, String value, int center, int y, int color) {
        smallText(graphics, font, value, center - Math.round(font.width(value) * .75f / 2), y, color, WIDTH);
    }
}
