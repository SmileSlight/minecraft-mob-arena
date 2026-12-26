package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.match.MatchItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.joml.Vector2i;
import org.lwjgl.glfw.GLFW;

/** Optional horizontal combat panel. Empty equipment/summoner slots confer no gameplay capability. */
public final class CombatPanels {
    private static final int WIDTH = 588, HEIGHT = 125;
    // Keep all combat controls in one coordinate space. Only the left edge moves in overhead view.
    private static final int QUICK_LEFT = 72, STATS_END = 178, SHEET_WIDTH = 194, SHEET_HEIGHT = 151;
    private static final int SHEET_TOP = -SHEET_HEIGHT - 2;
    private static final Identifier STAT_ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/match/combat_stats.png");
    private static final String[] QUICK_STATS = {"attack_damage", "ability_power", "armor", "magic_resist",
            "attack_speed", "ability_haste", "crit_chance", "move_speed"};
    private static String expandedHero;
    private static final int SKILLS_X = 275, SKILLS_Y = 35, SKILL_SIZE = 33, SKILL_STEP = 37;
    private static final int UPGRADE_Y = 17, UPGRADE_WIDTH = 23, UPGRADE_HEIGHT = 15;
    private static final int RANK_SIZE = 5, RANK_GAP = 1;
    private static final int PASSIVE_X = SKILLS_X - 25, SUMMONERS_X = SKILLS_X + 152, EQUIPMENT_X = 486;
    private static final int EQUIPMENT_WIDTH = 91, BOOT_SIZE = 22, BOOT_X = EQUIPMENT_X + EQUIPMENT_WIDTH - BOOT_SIZE, BOOT_Y = 92;
    private static final int PORTRAIT_CX = 215, PORTRAIT_CY = 55;
    record PortraitLayer(int size) {
        int x() { return PORTRAIT_CX - size / 2; }
        int y() { return PORTRAIT_CY - size / 2; }
    }
    static final PortraitLayer HEAD = new PortraitLayer(CostumePortrait.SIZE), RIM = new PortraitLayer(60),
            XP_RING = new PortraitLayer(68);
    private static final PortraitLayer FALLBACK = new PortraitLayer(44);
    private static final int FRAME = 0xff73694b, INK = 0xf5111e22, TITLE = 0xffedcd8c, TEXT = 0xe6e5d9;
    private static final long RESOURCE_FLASH_STEP = 140_000_000L;
    private static final long RESOURCE_FLASH_DURATION = 4 * RESOURCE_FLASH_STEP;
    private static final long LOCK_FLASH_DURATION = 420_000_000L;
    private static final long[] LOCK_FLASH_UNTIL = new long[4];
    private static double pointerX = -1, pointerY = -1;
    private static int draggingSkill;
    private static long resourceFlashUntil;
    private static long walkFlashUntil;

    private static final int GRIP = 12, STRIP_WIDTH = 198;
    private static CombatPanelSize.Drag resize;

    record Layout(float left, float top, float scale, int height, int start, boolean expanded,
                  float original, int percent, int limit, int stripCeiling) {
        double x(double screenX) { return (screenX - left) / scale; }
        double y(double screenY) { return (screenY - top) / scale; }
        boolean compact() { return start == QUICK_LEFT; }
        boolean summary(double x, double y) {
            return compact() && inside(x, y, start, 0, STATS_END - start, height);
        }
        boolean sheet(double x, double y) {
            return expanded && inside(x, y, start, SHEET_TOP, SHEET_WIDTH, SHEET_HEIGHT);
        }
        int gripX() { return Math.round(left + WIDTH * scale) + 2 - GRIP; }
        int gripY() { return Math.round(top) + Math.min(GRIP, Math.round(20 * scale)) - GRIP; }
        boolean grip(double screenX, double screenY) {
            return compact() && inside(screenX, screenY, gripX(), gripY(), GRIP, GRIP);
        }
        boolean contains(double screenX, double screenY) {
            double x = x(screenX), y = y(screenY);
            return inside(x, y, start, 0, WIDTH - start, height) || sheet(x, y) || grip(screenX, screenY);
        }
        CombatPanelSize.Drag drag(double x, double y, int width, int screenHeight) {
            return new CombatPanelSize.Drag(x, y, width, screenHeight, percent, limit,
                    (WIDTH - start) * original / 2, height * original);
        }
        int stripLeft() { return Math.round(left + SKILLS_X * scale); }
        int stripBottom() { return Math.round(top - 3 * scale); }
        int stripWidth() { return Math.round(STRIP_WIDTH * scale); }
    }

    private CombatPanels() {}

    private static Layout layout(int width, int height) {
        int panelHeight = HEIGHT + Math.max(0, HeroResourceBars.extraHeight(ClientStats.current(), 11) - 11);
        boolean compact = MobaCamera.active();
        int percent = !compact ? 100 : resize == null ? CombatPanelSize.percent() : resize.percent(pointerX, pointerY);
        return layout(width, height, panelHeight, compact,
                compact && expandedHero != null && expandedHero.equals(SkeletonClient.hero()), percent,
                compact && MatchHud.playing() ? MatchHud.Layout.of(width, height) : null);
    }

    static Layout layout(int width, int height, int panelHeight, boolean compact, boolean expanded, int requested,
                         MatchHud.Layout map) {
        float original = Math.max(.25f, Math.min(1.15f, Math.min((width - 12f) / WIDTH, (height - 12f) / (panelHeight + 30))));
        int start = compact ? QUICK_LEFT : 0;
        int percent = 100, limit = 100, ceiling = 2;
        if (compact) {
            // Reserve the open sheet even while closed. Expanding stats must not move the controls.
            float fit = Math.min((width - 12f) / (WIDTH - start), (height - 12f) / (panelHeight - SHEET_TOP));
            original = Math.min(.84f * original, fit);
            if (map != null) {
                // Either fit to the left of the map controls, or below them, including the resize grip.
                float gap = Math.min(map.left() - 2, map.decisionX()) - width / 2f - 4;
                int bottom = Math.max(map.row() + map.buttonHeight(), map.decisionY() + MatchHud.Layout.DECISION_HEIGHT);
                fit = Math.min(fit, Math.max(gap * 2 / (WIDTH - start), (height - bottom - GRIP - 8f) / panelHeight));
                // Leave room for two rows of statuses and a charge bar directly above the skills.
                int stripRight = SKILLS_X + STRIP_WIDTH - (WIDTH + start) / 2;
                fit = Math.min(fit, Math.max(gap / stripRight, (height - bottom - 32f) / (panelHeight + 55)));
                ceiling = bottom + 3;
            }
            limit = Math.clamp((int)Math.floor(100 * fit / original), CombatPanelSize.MIN, CombatPanelSize.MAX);
            percent = Math.clamp(requested, CombatPanelSize.MIN, limit);
        }
        float scale = original * (percent / 100f);
        float left = (width - (WIDTH + start) * scale) / 2;
        if (map != null && left + (SKILLS_X + STRIP_WIDTH) * scale < Math.min(map.left() - 2, map.decisionX()) - 3)
            ceiling = 2;
        return new Layout(left, height - panelHeight * scale - 4, scale, panelHeight, start,
                compact && expanded, original, percent, limit, ceiling);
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

    /** Native chat reserves space above the actual buff rows and current cast meter. */
    public static int chatBottom() {
        var bounds = layout();
        int top = StatusStrip.hudTop(bounds.stripBottom());
        top -= CastProgressBar.reserved(bounds.scale());
        if (bounds.expanded()) top = Math.min(top, Math.round(bounds.top() + SHEET_TOP * bounds.scale()));
        return Math.max(48, top - 8);
    }

    static boolean cursorAvailable() {
        var mc = Minecraft.getInstance();
        return MobaCamera.active() && mc.screen == null && mc.getOverlay() == null && mc.isWindowActive()
                && !mc.mouseHandler.isMouseGrabbed();
    }

    public static void pointerMoved(double guiX, double guiY) {
        pointerX = guiX;
        pointerY = guiY;
        if (resize != null && !draggingAllowed(Minecraft.getInstance())) resize = null;
    }

    public static boolean pointerOverPanel() {
        if (resize != null) return true;
        if (MatchHud.contains(pointerX, pointerY) || TrainingHeroPanel.contains(pointerX, pointerY)
                || TrainingCourtPanel.contains(pointerX, pointerY)
                || HeroInspection.contains(pointerX, pointerY)
                || StatusStrip.hudContains(pointerX, pointerY) || CastProgressBar.contains(pointerX, pointerY)) return true;
        if (!visible()) return HeroResourceBars.hudContains(pointerX, pointerY);
        var bounds = layout();
        return bounds.contains(pointerX, pointerY);
    }

    static int hoverSpell() {
        if (resize != null || !visible() || !cursorAvailable() || SkeletonClient.skillInputHeld()) return -1;
        var bounds = layout();
        return summonerAt(bounds.x(pointerX), bounds.y(pointerY));
    }

    public static int hoverSkill() {
        if (resize != null || !visible() || !cursorAvailable()) return 0;
        var bounds = layout();
        return skillAt(bounds.x(pointerX), bounds.y(pointerY));
    }

    static int skillAt(double x, double y) {
        for (int slot = 2; slot <= 5; slot++)
            if (inside(x, y, skillX(slot), SKILLS_Y, SKILL_SIZE, SKILL_SIZE)) return slot;
        return 0;
    }

    private static int skillX(int slot) { return SKILLS_X + (slot - 2) * SKILL_STEP; }

    private static int summonerX(int index) { return SUMMONERS_X + index * 25; }
    private static int equipmentX(int index) { return EQUIPMENT_X + index % 3 * 31; }
    private static int equipmentY(int index) { return 26 + index / 3 * 32; }

    private static int summonerAt(double x, double y) {
        for (int i = 0; i < 2; i++)
            if (inside(x, y, summonerX(i), SKILLS_Y, 23, 34)) return i;
        return -1;
    }

    static int equipmentAt(double x, double y) {
        for (int i = 0; i < 6; i++)
            if (inside(x, y, equipmentX(i), equipmentY(i), 29, 29)) return i;
        return -1;
    }

    // Boots are a passive reward slot and never change the six active key bindings.
    static boolean bootAt(double x, double y, boolean unlocked) {
        return unlocked && inside(x, y, BOOT_X, BOOT_Y, BOOT_SIZE, BOOT_SIZE);
    }

    private static int goldWidth(boolean unlocked) {
        return unlocked ? EQUIPMENT_WIDTH - BOOT_SIZE - 4 : EQUIPMENT_WIDTH;
    }

    static boolean goldAt(double x, double y, boolean unlocked) {
        return inside(x, y, EQUIPMENT_X, 95, goldWidth(unlocked), 19);
    }

    private static int upgradeX(int slot) { return skillX(slot) + (SKILL_SIZE - UPGRADE_WIDTH) / 2; }

    private static int upgradeAt(Wire.State state, double x, double y) {
        if (state == null || y < UPGRADE_Y || y >= UPGRADE_Y + UPGRADE_HEIGHT) return 0;
        for (int slot = 2; slot <= 5; slot++)
            if (inside(x, y, upgradeX(slot), UPGRADE_Y, UPGRADE_WIDTH, UPGRADE_HEIGHT)
                    && SkeletonGuide.canLearn(state, slot)) return slot;
        return 0;
    }

    static void collapseSheet() { expandedHero = null; }

    static void clearSkillDrag() { draggingSkill = 0; }

    private static boolean draggingAllowed(Minecraft mc) {
        var window = mc.getWindow();
        return visible() && cursorAvailable() && mc.player.isAlive() && !MatchClient.paused() && !MatchScoreboard.visible()
                && resize.width() == window.getGuiScaledWidth() && resize.height() == window.getGuiScaledHeight();
    }

    public static boolean onClick(double guiX, double guiY, int button) {
        pointerMoved(guiX, guiY);
        if (resize != null) return true;
        if (button == 1 && draggingSkill != 0) {
            draggingSkill = 0;
            SkeletonClient.cancelSkillDrag();
            return true;
        }
        if (TrainingHeroPanel.click(guiX, guiY, button) || TrainingCourtPanel.click(guiX, guiY, button)
                || HeroInspection.click(guiX, guiY, button)) return true;
        if (!pointerOverPanel()) return false;
        if (!visible()) return true;
        if ((button == 0 || button == 1) && cursorAvailable() && SkeletonClient.previewSlot() == 0) {
            var bounds = layout();
            if (bounds.grip(guiX, guiY)) {
                var window = Minecraft.getInstance().getWindow();
                if (button == 1) CombatPanelSize.save(CombatPanelSize.DEFAULT);
                else resize = bounds.drag(guiX, guiY, window.getGuiScaledWidth(), window.getGuiScaledHeight());
                return true;
            }
        }
        if (button == 1) {
            if (draggingSkill != 0 || SkeletonClient.previewSlot() != 0) SkeletonClient.cancelSkillDrag();
            else if (cursorAvailable() && SummonerHud.hasBook()) {
                var bounds = layout();
                int slot = summonerAt(bounds.x(guiX), bounds.y(guiY));
                if (slot >= 0) SpellSwapScreen.open(slot);
            }
            draggingSkill = 0;
        } else if (button == 0 && cursorAvailable()) {
            var bounds = layout();
            double x = bounds.x(guiX), y = bounds.y(guiY);
            if (bounds.summary(x, y) || bounds.sheet(x, y) && y < SHEET_TOP + 21) {
                if (!bounds.expanded()) {
                    TrainingHeroPanel.collapse();
                    TrainingCourtPanel.collapse();
                    HeroInspection.clear();
                }
                expandedHero = bounds.expanded() ? null : SkeletonClient.hero();
                return true;
            }
            var state = SkeletonClient.state();
            if (MatchHud.playing()) {
                if (goldAt(x, y, ClientStats.gear().bootSlot())) {
                    MatchHud.openShop();
                    return true;
                }
                int itemIndex = equipmentAt(x, y);
                int spellIndex = summonerAt(x, y);
                var inventory = ClientStats.current();
                if (inventory != null && (itemIndex >= 0 || spellIndex >= 0)) {
                    boolean spell = spellIndex >= 0;
                    int index = spell ? spellIndex : itemIndex;
                    var slot = slotAt(spell ? inventory.summoners() : inventory.equipment(), index);
                    if (equipped(slot) && slot.cooldownTicks() == 0) {
                        var definition = MatchItems.find(slot.id());
                        if (spell) SummonerHud.click(index + 1, slot.id());
                        else if (definition != null && definition.cooldownSeconds() > 0)
                            SkeletonClient.send(Wire.EQUIPMENT, index + 1);
                    }
                    return true;
                }
            }
            int upgrade = upgradeAt(state, x, y);
            if (upgrade != 0) {
                SkeletonClient.send(Wire.UPGRADE, upgrade);
                return true;
            }
            int slot = skillAt(x, y);
            if (slot != 0 && state != null) {
                boolean upgradeHeld = SkeletonClient.ctrl();
                if (!upgradeHeld && SkeletonGuide.rank(state, slot) == 0) unlearnedSkill(slot);
                else if (upgradeHeld || SkillBadges.remainingTicks(state, slot) <= 0
                        || slot == PillagerClient.SALVO_SLOT && PillagerClient.deployed()) {
                    SkeletonClient.beginSkillDrag(slot);
                    draggingSkill = slot;
                }
            }
        }
        return true;
    }

    public static boolean onRelease(double guiX, double guiY, int button) {
        pointerMoved(guiX, guiY);
        if (resize != null) {
            if (button == 0) {
                int percent = resize.percent(guiX, guiY);
                if (percent != resize.start()) CombatPanelSize.save(percent);
                resize = null;
            }
            return true;
        }
        if (button == 0 && draggingSkill != 0) {
            draggingSkill = 0;
            if (visible()) SkeletonClient.releaseSkillDrag();
            else SkeletonClient.cancelSkillDrag();
            return true;
        }
        return pointerOverPanel();
    }

    static void hidden() {
        SummonerHud.cancelAim();
        resize = null;
        expandedHero = null;
        CastProgressBar.clearBounds();
        pointerX = pointerY = -1;
        draggingSkill = 0;
        resourceFlashUntil = 0;
        walkFlashUntil = 0;
        Arrays.fill(LOCK_FLASH_UNTIL, 0);
    }

    static void unlearnedSkill(int slot) {
        int index = slot - 2;
        long now = System.nanoTime();
        if (LOCK_FLASH_UNTIL[index] == 0 || now - LOCK_FLASH_UNTIL[index] >= 0)
            LOCK_FLASH_UNTIL[index] = now + LOCK_FLASH_DURATION;
    }

    static void resourceShortage() {
        long now = System.nanoTime();
        if (resourceFlashUntil == 0 || now - resourceFlashUntil >= 0)
            resourceFlashUntil = now + RESOURCE_FLASH_DURATION;
    }

    static void walkingAttack() { walkFlashUntil = System.nanoTime() + 280_000_000L; }

    static void draw(GuiGraphics graphics, Minecraft mc, Wire.State wire, ClientStats.Snapshot state) {
        boolean overhead = CombatPreferences.configured(ControlTokens.LEAGUE);
        if (resize != null && (!draggingAllowed(mc) ||
                GLFW.glfwGetMouseButton(mc.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS))
            resize = null;
        var bounds = layout(graphics.guiWidth(), graphics.guiHeight());
        if (!bounds.expanded() || mc.screen != null) expandedHero = null;
        double mx = bounds.x(pointerX), my = bounds.y(pointerY);
        // previewSlot() also includes ordinary hover. Suppress hints only during actual aiming.
        boolean canHover = wire.active() && resize == null && cursorAvailable() && !SkeletonClient.skillInputHeld();
        int hoveredSkill = canHover ? skillAt(mx, my) : 0;
        int hoveredUpgrade = canHover ? upgradeAt(wire, mx, my) : 0;
        graphics.pose().pushMatrix();
        graphics.pose().translate(bounds.left(), bounds.top());
        graphics.pose().scale(bounds.scale(), bounds.scale());
        frame(graphics, bounds.start(), 0, WIDTH - bounds.start(), bounds.height(), INK);
        graphics.fillGradient(bounds.start() + 2, 2, WIDTH - 2, 18, 0xff263a3a, 0xff18292e);
        graphics.fill(178, 2, 180, bounds.height() - 2, 0xff465548);
        graphics.fill(EQUIPMENT_X - 9, 2, EQUIPMENT_X - 7, bounds.height() - 2, 0xff465548);
        if (bounds.compact()) {
            drawSummary(graphics, mc.font, state, bounds, canHover, mx, my);
            if (bounds.expanded()) drawSheet(graphics, mc.font, state, canHover && bounds.sheet(mx, my) && my < SHEET_TOP + 21);
        } else drawAttributes(graphics, mc.font, state);
        drawPortrait(graphics, mc, state, wire);
        for (int slot = 2; slot <= 5; slot++) {
            int x = skillX(slot);
            boolean hovered = hoveredSkill == slot;
            frame(graphics, x - 1, SKILLS_Y - 1, SKILL_SIZE + 2, SKILL_SIZE + 2,
                    hovered || SkeletonClient.previewSlot() == slot ? 0xff395448 : 0xff172b30);
            drawSkill(graphics, wire, slot, x);
            if (wire.active() && SkeletonGuide.canLearn(wire, slot)) drawUpgrade(graphics, slot, hoveredUpgrade == slot);
            drawRanks(graphics, mc.font, wire, slot, x, SKILLS_Y + SKILL_SIZE + 2);
        }
        frame(graphics, PASSIVE_X, SKILLS_Y, 22, 22, 0xff172b30);
        if (wire.active()) icon(graphics, kitItem(6), PASSIVE_X + 2, SKILLS_Y + 2, 18, true);
        else RespawnIcons.skill(graphics, kitItem(6), PASSIVE_X + 2, SKILLS_Y + 2, 18);
        fittedLabel(graphics, mc.font, "被动", PASSIVE_X + 11, SKILLS_Y + 30, 22, 1.25f, 0xffbfd0c8);
        for (int i = 0; i < 2; i++) {
            int x = summonerX(i);
            var spell = state == null ? null : slotAt(state.summoners(), i);
            boolean enabled = state != null && state.summonersAvailable() && equipped(spell);
            frame(graphics, x, SKILLS_Y, 23, 23, 0xff17262b);
            drawReserved(graphics, mc.font, spell, x + 1, SKILLS_Y + 1, 21, enabled, "", !wire.active());
            if (enabled && wire.active()) SummonerHud.draw(graphics, mc.font, spell, i, x, SKILLS_Y);
            fittedLabel(graphics, mc.font, BattleKeys.summonerLabel(i, overhead), x + 11, SKILLS_Y + 30,
                    21, 1.35f, enabled ? TITLE : 0xffc5b99a);
        }
        drawBars(graphics, mc.font, state, wire);
        for (int i = 0; i < 6; i++) {
            int x = equipmentX(i), y = equipmentY(i);
            var item = state == null ? null : slotAt(state.equipment(), i);
            boolean enabled = state != null && state.equipmentAvailable() && equipped(item);
            frame(graphics, x, y, 29, 29, 0xff162a2c);
            drawReserved(graphics, mc.font, item, x + 2, y + 2, 25, enabled,
                    overhead ? BattleKeys.equipmentLabel(i) : "", false);
        }
        var gear = ClientStats.gear();
        drawEquipmentSummary(graphics, mc.font, state, bounds, gear);
        graphics.pose().popMatrix();
        if (!wire.active()) return;
        int progressHeight = CastProgressBar.reserved(bounds.scale());
        StatusStrip.drawHud(graphics, bounds.stripLeft(), bounds.stripBottom(), bounds.stripWidth(), bounds.scale(),
                canHover ? (int)pointerX : -1, canHover ? (int)pointerY : -1, bounds.stripCeiling() + progressHeight);
        int progressBottom = StatusStrip.hudTop(bounds.stripBottom()) - 3;
        // At low UI scales the cast bar has a 64-pixel minimum. Keep it clear of the open sheet.
        CastProgressBar.draw(graphics, mc, bounds.stripLeft() + Math.max(32, bounds.stripWidth() / 2),
                progressBottom, bounds.stripWidth(), bounds.scale());
        boolean overGrip = canHover && bounds.grip(pointerX, pointerY);
        if (bounds.compact()) drawGrip(graphics, mc.font, bounds, overGrip);
        if (canHover && !overGrip) tooltip(graphics, mc, state, wire, bounds, mx, my, hoveredSkill, hoveredUpgrade, gear);
    }

    private static void drawEquipmentSummary(GuiGraphics g, Font font, ClientStats.Snapshot state,
                                             Layout bounds, ClientStats.Gear gear) {
        int headingWidth = bounds.compact()
                ? Math.clamp((int)bounds.x(bounds.gripX()) - EQUIPMENT_X - 2, 1, EQUIPMENT_WIDTH)
                : EQUIPMENT_WIDTH;
        String title = gear.laneTask().isBlank() ? "装备" : gear.laneTask();
        if (font.width(title) > headingWidth)
            title = font.plainSubstrByWidth(title, Math.max(0, headingWidth - font.width("…"))) + "…";
        fittedLabel(g, font, title, EQUIPMENT_X + headingWidth / 2, 13, headingWidth, 2f, 0xffbfd0c8);
        int width = goldWidth(gear.bootSlot());
        g.fill(EQUIPMENT_X, 95, EQUIPMENT_X + width, 114, 0xff172729);
        String gold = state != null && state.goldAvailable() ? "金币 " + SkeletonGuide.value(state.gold()) : "金币 --";
        fittedLabel(g, font, gold, EQUIPMENT_X + width / 2, 105, width - 4, 1.65f, 0xfff2d58d);
        if (gear.bootSlot()) {
            frame(g, BOOT_X, BOOT_Y, BOOT_SIZE, BOOT_SIZE, 0xff1a4041);
            var item = MatchItems.find(gear.boots());
            if (item == null) fittedLabel(g, font, "鞋", BOOT_X + BOOT_SIZE / 2, BOOT_Y + BOOT_SIZE / 2,
                    BOOT_SIZE - 4, 1.55f, 0xff94cfbd);
            else MatchItemArt.icon(g, item, BOOT_X + 2, BOOT_Y + 2, BOOT_SIZE - 4);
        }
    }

    private static void drawGrip(GuiGraphics g, Font font, Layout bounds, boolean hovered) {
        int x = bounds.gripX(), y = bounds.gripY();
        boolean active = hovered || resize != null;
        frame(g, x, y, GRIP, GRIP, active ? 0xff435352 : 0xff203439);
        int color = active ? 0xffffe4a4 : 0xffc1ac79;
        for (int line : new int[]{4, 8})
            for (int i = 0; i < line; i++)
                g.fill(x + GRIP - line - 2 + i, y + 2 + i, x + GRIP - line + i, y + 3 + i, color);
        if (!active) return;
        String hint = bounds.percent() + "%" + (hovered ? "  拖动缩放 · 右键恢复 " + CombatPanelSize.DEFAULT + "%" : "");
        int width = font.width(hint) + 10;
        int left = Math.max(2, x + GRIP - width);
        frame(g, left, y - 18, width, 16, INK);
        g.drawString(font, hint, left + 5, y - 14, 0xffffe4a4, false);
    }

    private static void drawSkill(GuiGraphics graphics, Wire.State wire, int slot, int x) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, SKILLS_Y);
        graphics.pose().scale(SKILL_SIZE / 16f, SKILL_SIZE / 16f);
        if (wire.active()) graphics.renderItem(kitItem(slot), 0, 0);
        else RespawnIcons.skill(graphics, kitItem(slot), 0, 0, 16);
        long flashUntil = LOCK_FLASH_UNTIL[slot - 2];
        SkillBadges.drawDetailed(graphics, wire, slot, flashUntil != 0 && System.nanoTime() - flashUntil < 0);
        graphics.pose().popMatrix();
        SkillBadges.drawCost(graphics, slot, x, SKILLS_Y, SKILL_SIZE, false);
    }

    private static void drawRanks(GuiGraphics graphics, Font font, Wire.State wire, int slot, int x, int y) {
        int maximum = SkillBadges.maxRank(slot);
        int rank = SkeletonGuide.rank(wire, slot);
        int rankWidth = maximum * (RANK_SIZE + RANK_GAP) - RANK_GAP;
        int start = x + (SKILL_SIZE - rankWidth) / 2;
        for (int i = 0; i < maximum; i++) {
            int left = start + i * (RANK_SIZE + RANK_GAP);
            graphics.fill(left, y, left + RANK_SIZE, y + RANK_SIZE, 0xff74664e);
            graphics.fill(left + 1, y + 1, left + RANK_SIZE - 1, y + RANK_SIZE - 1,
                    i < rank ? 0xffffd477 : 0xff11171b);
        }
        String key = Integer.toString(BattleKeys.skillNumber(slot, CombatPreferences.configured(ControlTokens.LEAGUE)));
        float keyScale = MobaCamera.active() && pixelsPerUnit(graphics) < 1.5f ? .84f : .65f;
        int keyX = x + (SKILL_SIZE - Math.round(font.width(key) * keyScale)) / 2;
        smallText(graphics, font, key, keyX, y + RANK_SIZE + (keyScale > .65f ? 0 : 1), 0xffffe8bf, 8, keyScale);
    }

    private static void drawUpgrade(GuiGraphics graphics, int slot, boolean hovered) {
        int x = upgradeX(slot);
        frame(graphics, x, UPGRADE_Y, UPGRADE_WIDTH, UPGRADE_HEIGHT, hovered ? 0xff5e5841 : 0xff3e3c2e);
        int cx = x + UPGRADE_WIDTH / 2, cy = UPGRADE_Y + UPGRADE_HEIGHT / 2;
        int color = hovered ? 0xffffefd0 : 0xffffd477;
        graphics.fill(cx - 4, cy - 1, cx + 5, cy + 2, color);
        graphics.fill(cx - 1, cy - 4, cx + 2, cy + 5, color);
    }

    private static int quickStatAt(double x, double y) {
        if (!inside(x, y, QUICK_LEFT + 3, 23, 100, 96)) return -1;
        return 2 * (int)((y - 23) / 24) + (int)((x - QUICK_LEFT - 3) / 50);
    }

    private static void drawSummary(GuiGraphics g, Font font, ClientStats.Snapshot state, Layout bounds,
                                    boolean canHover, double mx, double my) {
        boolean hover = canHover && bounds.summary(mx, my);
        int selected = hover ? quickStatAt(mx, my) : -1;
        int gold = hover ? 0xffffe9a7 : TITLE;
        g.fillGradient(QUICK_LEFT + 2, 2, STATS_END, 20, hover ? 0xff45504b : 0xff283e42, 0xff192c31);
        g.fill(QUICK_LEFT + 4, 20, STATS_END - 3, 21, hover ? gold : FRAME);
        if (MobaCamera.observing()) {
            fittedLabel(g, font, "阵亡时属性", QUICK_LEFT + 53, 11, 90, 1.9f, 0xffc4c9cd);
        } else {
            fittedLabel(g, font, bounds.expanded() ? "收起属性" : "展开属性", QUICK_LEFT + 46, 11, 76, 1.9f, gold);
            int arrowX = STATS_END - 15;
            for (int i = -4; i <= 4; i++) {
                int y = bounds.expanded() ? 12 - Math.abs(i) : 8 + Math.abs(i);
                g.fill(arrowX + i, y, arrowX + i + 1, y + 2, gold);
            }
        }
        for (int i = 0; i < QUICK_STATS.length; i++) {
            int x = QUICK_LEFT + 3 + (i % 2) * 50, y = 23 + (i / 2) * 24;
            if (selected == i) g.fill(x, y, x + 50, y + 24, 0x80425b5c);
            if (i >= 2) g.fill(x + 2, y, x + 47, y + 1, 0x603b5355);
            drawQuickStat(g, font, state, i, x + 1, y + 5);
            if (i == 0 && !MobaCamera.observing()) drawAttackTiming(g, x + 2, y + 20);
        }
    }

    /** Under the damage stat: gold until the server confirms contact, amber when walking rejects a click. */
    private static void drawAttackTiming(GuiGraphics g, int x, int y) {
        var player = Minecraft.getInstance().player;
        if (player == null || !MobaCamera.active()) return;
        var swing = PlayerActions.basicView(player.getId());
        if (swing == null || swing.released()) {
            if (walkFlashUntil - System.nanoTime() > 0) g.fill(x, y, x + 44, y + 2, 0xfff08554);
            return;
        }
        walkFlashUntil = 0;
        g.fill(x, y, x + 44, y + 2, 0xff493f31);
        g.fill(x, y, x + Math.round(44 * swing.windupProgress()), y + 2, TITLE);
    }

    static void drawQuickStat(GuiGraphics g, Font font, ClientStats.Snapshot state, int i, int x, int y) {
        g.blit(RenderPipelines.GUI_TEXTURED, STAT_ATLAS, x, y, i * 32, 0, 14, 14, 32, 32, 256, 32);
        String value = StatPresentation.format(state, QUICK_STATS[i]);
        if (value.endsWith("/s")) value = value.substring(0, value.length() - 2);
        float scale = MobaCamera.active() && pixelsPerUnit(g) < 1.4f ? 1.25f : 1f;
        smallText(g, font, value, x + 16, y + (scale > 1 ? 2 : 3), 0xfff1ebda, 32, scale);
    }

    private static void drawSheet(GuiGraphics g, Font font, ClientStats.Snapshot state, boolean hover) {
        g.pose().pushMatrix();
        g.pose().translate(QUICK_LEFT, SHEET_TOP);
        frame(g, 0, 0, SHEET_WIDTH, SHEET_HEIGHT, INK);
        g.fillGradient(2, 2, SHEET_WIDTH - 2, 20, hover ? 0xff415052 : 0xff283e42, 0xff192b30);
        g.drawString(font, "详细属性", 8, 7, TITLE, false);
        smallRight(g, font, "收起", SHEET_WIDTH - 8, 7, hover ? 0xffffefbf : TITLE, 34, .9f);
        g.fill(5, 20, SHEET_WIDTH - 5, 21, FRAME);
        g.fill(97, 25, 98, SHEET_HEIGHT - 5, 0xff33484a);
        drawStatRows(g, font, state, true);
        g.pose().popMatrix();
    }

    private static void drawAttributes(GuiGraphics graphics, Font font, ClientStats.Snapshot state) {
        graphics.drawString(font, "当前属性", 8, 6, TITLE, false);
        drawStatRows(graphics, font, state, false);
    }

    static void drawStatRows(GuiGraphics graphics, Font font, ClientStats.Snapshot state, boolean sheet) {
        var rows = StatPresentation.rows(state);
        int perColumn = Math.max(10, (rows.size() + 1) / 2);
        float rowHeight = (sheet ? 120f : 100f) / perColumn;
        float textScale = Math.min(sheet ? .9f : .75f, rowHeight / 9);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int x = 7 + i / perColumn * (sheet ? 96 : 85);
            int y = Math.round((sheet ? 26 : 22) + i % perColumn * rowHeight);
            smallText(graphics, font, row.label(), x, y, 0xffa9b9b6, 48, textScale);
            smallRight(graphics, font, row.value(), x + (sheet ? 85 : 80), y, 0xffe2c981, sheet ? 37 : 32, textScale);
        }
    }

    private static void drawPortrait(GuiGraphics graphics, Minecraft mc, ClientStats.Snapshot state, Wire.State wire) {
        String hero = SkeletonClient.hero();
        var portrait = DefaultCostumes.hudPortrait(hero, mc.player.getId());
        if (portrait == null) {
            CostumePortrait.drawBackground(graphics, HEAD.x(), HEAD.y());
            ItemStack item = new ItemStack(Items.PAPER);
            item.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", ClientRoster.portrait(hero)));
            icon(graphics, item, FALLBACK.x(), FALLBACK.y(), FALLBACK.size(), false);
        } else CostumePortrait.drawHead(graphics, portrait, HEAD.x(), HEAD.y());
        HubFrameArt.draw(graphics, HubFrameArt.frameFor(mc.player.getId()), RIM.x(), RIM.y(), RIM.size());
        // Keep the full progress arc outside the cosmetic rim at every panel scale.
        graphics.pose().pushMatrix();
        graphics.pose().translate(XP_RING.x(), XP_RING.y());
        float scale = XP_RING.size() / (float) CostumePortrait.SIZE;
        graphics.pose().scale(scale, scale);
        CostumePortrait.drawExperience(graphics, 0, 0, CombatHud.experienceProgress(wire));
        graphics.pose().popMatrix();
        fittedLabel(graphics, mc.font, ClientRoster.name(SkeletonClient.hero()), PORTRAIT_CX, 12, 68, 1.9f, TITLE);
        frame(graphics, 202, 89, 27, 17, 0xff16282a);
        fittedLabel(graphics, mc.font, Integer.toString(state == null ? wire.level() : state.level()),
                PORTRAIT_CX, 98, 23, 1.5f, 0xffead5a6);
        fittedLabel(graphics, mc.font, "技能点 " + (state == null ? wire.points() : state.skillPoints()),
                PORTRAIT_CX, 115, 64, 1.45f, 0xffeed393);
    }

    private static void drawBars(GuiGraphics graphics, Font font, ClientStats.Snapshot state, Wire.State wire) {
        int x = SKILLS_X, width = 198;
        double hp = state == null ? wire.hp() : state.hp(), maxHp = state == null ? wire.maxHp() : state.maxHp();
        double shield = state == null ? wire.shield() : state.shield();
        double capacity = Math.max(1, Math.max(maxHp, hp + shield));
        bar(graphics, x, 82, width, 13, hp / capacity, CombatHud.HEALTH_DARK, CombatHud.HEALTH_LIGHT);
        if (shield > 0) {
            int start = (int)Math.round((width - 2) * hp / capacity);
            int end = Math.min(width - 2, (int)Math.round((width - 2) * (hp + shield) / capacity));
            graphics.fillGradient(x + 1 + start, 83, x + 1 + end, 94, 0xffbfdde9, 0xff6095b2);
        }
        fittedLabel(graphics, font, StatPresentation.health(state), x + width / 2, 89, width - 6, 1.25f, 0xfff4ffef);
        drawResourceBar(graphics, font, x, 97, width, 12, state);
        HeroResourceBars.drawExtras(graphics, font, x, 111, width, 10, state);
    }

    private static void drawResourceBar(GuiGraphics graphics, Font font, int x, int y, int width, int height,
                                        ClientStats.Snapshot state) {
        long remaining = resourceFlashUntil - System.nanoTime();
        boolean red = resourceFlashUntil != 0 && remaining > 0
                && ((RESOURCE_FLASH_DURATION - remaining) / RESOURCE_FLASH_STEP & 1) == 0;
        HeroResourceBars.drawPrimary(graphics, font, x, y, width, height, state, red);
    }

    private static ClientStats.Slot slotAt(List<ClientStats.Slot> slots, int index) {
        return index < slots.size() ? slots.get(index) : null;
    }

    private static boolean equipped(ClientStats.Slot slot) {
        return slot != null && slot.enabled();
    }

    private static void drawReserved(GuiGraphics graphics, Font font, ClientStats.Slot slot,
                                     int x, int y, int size, boolean enabled, String key, boolean grey) {
        if (!enabled) {
            fittedLabel(graphics, font, key.isEmpty() ? "--" : key, x + size / 2, y + size / 2,
                    size - 2, 1.55f, key.isEmpty() ? 0xff596b66 : 0xffc5b99a);
            return;
        }
        var definition = MatchItems.find(slot.id());
        var selector = Identifier.tryParse(slot.id());
        if (grey) {
            RespawnIcons.spell(graphics, slot.id(), x, y, size);
        } else if (definition != null) {
            MatchItemArt.icon(graphics, definition, x, y, size);
        } else if (selector != null && Minecraft.getInstance().getResourceManager().getResource(
                Identifier.fromNamespaceAndPath(selector.getNamespace(), "items/" + selector.getPath() + ".json")).isPresent()) {
            ItemStack stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL, selector);
            icon(graphics, stack, x, y, size, false);
        }
        if (slot.cooldownTicks() > 0 && slot.totalCooldownTicks() > 0) {
            RadialCooldown.draw(graphics, x, y, size, slot.cooldownTicks() / (double)slot.totalCooldownTicks(), 0xb10a1019);
            int seconds = (int)Math.ceil(dev.mobarena.fullmod.engine.EngineClock.ticksToSeconds(
                    slot.cooldownTicks(), Minecraft.getInstance().level));
            textCenter(graphics, font, Integer.toString(seconds), x + size / 2, y + 3, 0xfffff4ce);
        }
        if (!key.isEmpty()) {
            int left = x + size - font.width(key) - 4;
            graphics.fill(left, y + size - 10, x + size, y + size, 0xd9111e22);
            graphics.drawString(font, key, left + 2, y + size - 9, TITLE, false);
        }
    }

    private static void loadoutTooltip(List<Component> lines, ClientStats.Slot slot, boolean available,
                                       String label, String key, String absent, String extra) {
        lines.add(SkeletonGuide.text(key.isEmpty() ? label : label + " · " + key, TITLE));
        if (!available) lines.add(SkeletonGuide.text(absent, 0x9caaa9));
        else if (!equipped(slot)) lines.add(SkeletonGuide.text("空栏位", 0x9caaa9));
        else {
            lines.add(SkeletonGuide.text(slot.name(), TEXT));
            var item = MatchItems.find(slot.id());
            if (item != null) MatchItemArt.details(lines, item, extra);
            if (slot.cooldownTicks() > 0)
                lines.add(SkeletonGuide.colored("剩余冷却 " + SkeletonGuide.value(dev.mobarena.fullmod.engine.EngineClock.ticksToSeconds(slot.cooldownTicks(), Minecraft.getInstance().level)) + " 秒", TEXT));
        }
    }

    private static void tooltip(GuiGraphics graphics, Minecraft mc, ClientStats.Snapshot state, Wire.State wire, Layout bounds,
                                double x, double y, int skillSlot, int upgradeSlot, ClientStats.Gear gear) {
        List<Component> lines = new ArrayList<>();
        boolean passive = inside(x, y, PASSIVE_X, SKILLS_Y, 22, 22);
        boolean resourceHover = inside(x, y, SKILLS_X, 97, 198, 13 + HeroResourceBars.extraHeight(state, 11));
        boolean overhead = CombatPreferences.leagueControls();
        int summoner = summonerAt(x, y), equipment = equipmentAt(x, y);
        boolean boots = bootAt(x, y, gear.bootSlot()), gold = goldAt(x, y, gear.bootSlot());
        boolean task = !gear.laneTask().isBlank() && inside(x, y, EQUIPMENT_X, 2, EQUIPMENT_WIDTH, 22);
        if (upgradeSlot != 0) {
            String action = SkeletonGuide.rank(wire, upgradeSlot) == 0 ? "学习" : "升级";
            lines.add(SkeletonGuide.text("点击" + action + " · 消耗 1 技能点", 0xffdc87));
        } else if (skillSlot != 0 || passive) {
            int slot = passive ? 6 : skillSlot;
            SkeletonGuide.tooltip(SkeletonClient.model(kitItem(slot)), lines);
            int cooldown = SkillBadges.remainingTicks(SkeletonClient.state(), slot);
            var charge = SkillBadges.skillState(slot);
            if (cooldown > 0 && (charge == null || charge.charges() > 0 || SkillBadges.rechargeTicks(charge) == 0))
                lines.add(SkeletonGuide.colored("剩余冷却 " + SkeletonGuide.value(dev.mobarena.fullmod.engine.EngineClock.ticksToSeconds(cooldown, mc.level)) + " 秒", TEXT));
        } else if (inside(x, y, HEAD.x(), HEAD.y(), HEAD.size(), HEAD.size())) {
            String experience = wire.xpNeeded() > 0 ? wire.xp() + " / " + wire.xpNeeded() : "满级";
            lines.add(SkeletonGuide.colored("经验 " + experience, 0xbb92ff));
        } else if (bounds.summary(x, y)) {
            int index = quickStatAt(x, y);
            if (index >= 0) lines.add(SkeletonGuide.text(StatPresentation.label(QUICK_STATS[index]) + "  "
                    + StatPresentation.format(state, QUICK_STATS[index]), TITLE));
            if (index == 0) lines.add(SkeletonGuide.text("停步左键普攻，等金条消失后再移动。", TEXT));
        } else if (!bounds.compact() && inside(x, y, 2, 2, 177, HEIGHT - 4)) {
            lines.addAll(StatPresentation.tooltip(state));
        } else if (summoner >= 0) {
            loadoutTooltip(lines, state == null ? null : slotAt(state.summoners(), summoner),
                    state != null && state.summonersAvailable(), "召唤师技能", BattleKeys.summonerLabel(summoner, overhead),
                    "召唤师技能尚未配置", "");
            if (state != null && state.summonersAvailable())
                SummonerHud.tooltip(lines, slotAt(state.summoners(), summoner), summoner, state.level());
        } else if (equipment >= 0) {
            var slot = state == null ? null : slotAt(state.equipment(), equipment);
            loadoutTooltip(lines, slot,
                    state != null && state.equipmentAvailable(), "装备槽", overhead ? BattleKeys.equipmentLabel(equipment) : "",
                    "装备系统尚未接入", slot == null ? "" : gear.detail(slot.id()));
        } else if (boots) {
            var item = MatchItems.find(gear.boots());
            lines.add(SkeletonGuide.text("独立鞋格 · 下路任务奖励", TITLE));
            if (item == null) lines.add(SkeletonGuide.text("购买鞋靴后自动穿戴，不占用常规装备槽。", TEXT));
            else {
                lines.add(SkeletonGuide.text(item.name(), TEXT));
                MatchItemArt.details(lines, item, gear.detail(item.id()));
            }
        } else if (gold || task) {
            if (gold) {
                lines.add(SkeletonGuide.text("金币", 0xedcd8c));
                lines.add(SkeletonGuide.text(MatchHud.playing() ? "点击或按 P 浏览装备，在己方泉水或等待复活时可购买和出售。"
                        : state != null && state.goldAvailable() ? "余额由战斗平台提供。" : "货币模块尚未接入，-- 不是实际余额。", 0x9caaa9));
            }
            if (!gear.laneTask().isBlank()) {
                lines.add(SkeletonGuide.text("分路任务", TITLE));
                lines.add(SkeletonGuide.text(gear.laneTask(), 0x8de5d4));
            }
        } else if (resourceHover) {
            lines.addAll(HeroResourceBars.tooltip(state, y >= 110));
        } else if (inside(x, y, SKILLS_X, 81, 198, 15)) {
            lines.add(SkeletonGuide.colored("生命 " + StatPresentation.health(state), TEXT));
            if (state != null && state.shield() > 0) lines.add(SkeletonGuide.colored("护盾 " + SkeletonGuide.value(state.shield()), 0x90c8dc));
            if (state != null) lines.add(SkeletonGuide.colored("等级 " + state.level() + "/" + state.maxLevel() + "  经验 " + state.xp() + "/" + state.xpNeeded(), TEXT));
        }
        if (lines.isEmpty()) return;
        var tooltip = resourceHover || equipment >= 0 || summoner >= 0 || boots || gold || task
                ? HeroResourceBars.components(lines, mc.font, graphics.guiWidth())
                : lines.stream().map(Component::getVisualOrderText).map(ClientTooltipComponent::create).toList();
        // In-world HUD graphics do not pass through a Screen's deferred tooltip render.
        graphics.nextStratum();
        if (skillSlot != 0 || upgradeSlot != 0 || passive) {
            int slot = upgradeSlot != 0 ? upgradeSlot : skillSlot;
            int iconCenter = passive ? PASSIVE_X + 11 : skillX(slot) + SKILL_SIZE / 2;
            int anchorX = Math.round(bounds.left() + iconCenter * bounds.scale());
            int top = !passive && SkeletonGuide.canLearn(wire, slot) ? UPGRADE_Y : SKILLS_Y;
            int anchorY = Math.round(bounds.top() + top * bounds.scale());
            graphics.renderTooltip(mc.font, tooltip, anchorX, anchorY,
                    (screenWidth, screenHeight, screenX, screenY, tooltipWidth, tooltipHeight) ->
                            new Vector2i(Math.clamp(screenX - tooltipWidth / 2, 10, Math.max(10, screenWidth - tooltipWidth - 10)),
                                    Math.max(10, screenY - tooltipHeight - 10)), null);
        } else graphics.renderTooltip(mc.font, tooltip, (int)pointerX, (int)pointerY, DefaultTooltipPositioner.INSTANCE, null);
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

    private static float pixelsPerUnit(GuiGraphics graphics) {
        return Math.abs(graphics.pose().m00()) * Minecraft.getInstance().getWindow().getGuiScale();
    }

    // Unihex glyphs lose strokes when the panel approaches one physical pixel per GUI unit.
    // Use the vacant header and row padding first. Never enlarge the frame or its hit boxes.
    static float labelScale(float pixels, int textWidth, int room, float maxScale) {
        float desired = Math.clamp(2f / Math.max(.01f, pixels), 1f, maxScale);
        return Math.min(desired, room / (float)Math.max(1, textWidth));
    }

    static void fittedLabel(GuiGraphics g, Font font, String value, int cx, int cy,
                            int room, float maxScale, int color) {
        float pixels = MobaCamera.active() ? pixelsPerUnit(g) : 2f;
        int width = font.width(value);
        float scale = labelScale(pixels, width, room, maxScale);
        g.pose().pushMatrix();
        g.pose().translate(cx - width * scale / 2, cy - 4 * scale);
        g.pose().scale(scale, scale);
        g.drawString(font, value, 0, 0, color, true);
        g.pose().popMatrix();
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

}
