package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

final class SkeletonScreen extends Screen {
    private static String lastSelected = "";
    private final boolean training;
    private final List<ItemStack> icons = new ArrayList<>();
    private ItemStack portrait;
    private String selected;
    private int page, pages, rows, left, top, panelWidth, panelHeight, details;
    private int gridTop, cellWidth, cellHeight, cardWidth, cardHeight, iconSize, helpRows;
    private boolean showSkillLabels;
    private Button levelButton;
    private int requestedAtLevel = -1;
    private long retryAfter;
    private Wire.HeroState renderedMeta;

    SkeletonScreen(boolean training) {
        super(Component.literal(training ? "英雄训练" : "选择英雄"));
        this.training = training;
        if (training) {
            selected = SkeletonClient.hero();
        } else {
            List<String> heroes = ClientRoster.visibleHeroes();
            selected = (!lastSelected.isEmpty() && heroes.contains(lastSelected))
                    ? lastSelected
                    : heroes.stream().findFirst().orElse("skeleton");
        }
        rebuildIcons();
    }
    private static ItemStack icon(String model) {
        var icon = new ItemStack(Items.PAPER);
        icon.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", model));
        return icon;
    }
    private void rebuildIcons() {
        icons.clear();
        portrait = icon(ClientRoster.portrait(selected));
        icons.add(icon("kit/" + ClientRoster.assetKey(selected) + "/basic"));
        for (int slot = 2; slot <= 6; slot++) {
            icons.add(icon("skill_icon/" + ClientRoster.assetKey(selected) + "/" + ClientRoster.assetKey(ClientRoster.skillId(selected, slot, training))));
        }
        renderedMeta = SkeletonClient.heroState();
    }
    @Override
    protected void init() {
        panelWidth = Math.min(480, width - 12);
        panelHeight = Math.min(274, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        details = training ? left + 12 : left + 122;
        int bottom = top + panelHeight - 29;
        int contentWidth = left + panelWidth - 12 - details;
        int returnWidth = Math.min(69, training ? Math.max(32, (panelWidth - 38) / 3)
                : Math.max(24, (contentWidth - 8) / 2));
        gridTop = top + Math.min(panelHeight >= 210 ? 75 : 60, Math.max(29, panelHeight / 3));
        helpRows = panelHeight >= 258 ? 2 : panelHeight >= 205 ? 1 : 0;
        cellWidth = Math.max(1, Math.min(104, (left + panelWidth - details - 12) / 3));
        cellHeight = Math.max(10, Math.min(60, (bottom - gridTop - helpRows * 14 - 8) / 2));
        cardWidth = Math.max(1, cellWidth - 4);
        cardHeight = Math.max(1, cellHeight - 4);
        showSkillLabels = cardHeight >= font.lineHeight + 14
                && cardWidth >= Math.max(font.width("普攻"), font.width("被动")) + 4;
        int labelSpace = showSkillLabels ? font.lineHeight + 2 : 0;
        iconSize = Math.max(1, Math.min(28, Math.min(Math.max(1, cardWidth - 4), Math.max(1, cardHeight - 4 - labelSpace))));
        if (!training) {
            List<String> heroes = ClientRoster.visibleHeroes();
            rows = Math.max(1, (panelHeight - 65) / 24);
            pages = ClientRoster.pageCount(heroes.size(), rows);
            page = Math.max(0, heroes.indexOf(selected)) / rows;
            for (int i = page * rows; i < Math.min(heroes.size(), (page + 1) * rows); i++) {
                String hero = heroes.get(i);
                addRenderableWidget(Button.builder(Component.literal(ClientRoster.name(hero)), b -> select(hero))
                        .bounds(left + 8, top + 29 + (i % rows) * 24, 102, 20).build());
            }
            Button previous = addRenderableWidget(Button.builder(Component.literal("<"), b -> turnPage(-1))
                    .bounds(left + 8, bottom, 25, 20).build());
            previous.active = page > 0;
            Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> turnPage(1))
                    .bounds(left + 84, bottom, 26, 20).build());
            next.active = page + 1 < pages;
            addRenderableWidget(Button.builder(Component.literal("选择"), b -> {
                SkeletonClient.choose(selected);
                onClose();
            }).bounds(details, bottom, Math.max(24, Math.min(168, contentWidth - returnWidth - 8)), 20).build());
        } else {
            boolean court = SkeletonGuide.inCourt();
            int cols = court ? 4 : 3;
            int trainingWidth = Math.min(court ? 74 : 87, Math.max(32, (panelWidth - 24 - (cols - 1) * 6) / cols));
            levelButton = addRenderableWidget(Button.builder(Component.literal("升一级"), b -> requestLevel())
                    .bounds(details, bottom, trainingWidth, 20).build());
            updateLevelButton();
            addRenderableWidget(Button.builder(Component.literal(court ? "切换英雄" : "召唤木桩"), b -> {
                onClose();
                if (court) TrainingHeroPanel.open(minecraft);
                else if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand("mobarena dummy");
            }).bounds(details + trainingWidth + 6, bottom, trainingWidth, 20).build());
            if (court) {
                addRenderableWidget(Button.builder(Component.literal("回到大厅"), b -> {
                    onClose();
                    SkeletonClient.interrupt();
                    MatchClient.send("hub", "home");
                }).bounds(details + (trainingWidth + 6) * 2, bottom, trainingWidth, 20).build());
            }
        }
        addRenderableWidget(Button.builder(Component.literal("返回"), b -> onClose())
                .bounds(left + panelWidth - 12 - returnWidth, bottom, returnWidth, 20).build());
    }

    private void select(String hero) {
        lastSelected = selected = hero;
        rebuildIcons();
    }
    private void turnPage(int delta) {
        int next = page + delta;
        if (next < 0 || next >= pages) return;
        List<String> heroes = ClientRoster.visibleHeroes();
        if (next * rows >= heroes.size()) return;
        select(heroes.get(next * rows));
        clearWidgets();
        init();
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (training || pages <= 1 || vertical == 0) return super.mouseScrolled(x, y, horizontal, vertical);
        turnPage(vertical > 0 ? -1 : 1);
        return true;
    }
    private void requestLevel() {
        Wire.State state = SkeletonClient.state();
        if (state == null || !state.active() || state.xpNeeded() <= 0 || requestedAtLevel >= 0) return;
        requestedAtLevel = state.level();
        retryAfter = System.nanoTime() + 2_000_000_000L;
        updateLevelButton();
        SkeletonClient.send(Wire.LEVEL_UP, 8);
    }
    private void updateLevelButton() {
        Wire.State state = SkeletonClient.state();
        boolean available = state != null && state.active();
        // Level zero is a real level, not the sentinel for an idle request.
        if (requestedAtLevel >= 0 && (!available || state.level() != requestedAtLevel || System.nanoTime() >= retryAfter))
            requestedAtLevel = -1;
        boolean full = available && state.xpNeeded() <= 0;
        levelButton.active = available && !full && requestedAtLevel < 0;
        String label = full ? "已满级" : requestedAtLevel >= 0 ? "升级中…" : "升一级";
        if (!levelButton.getMessage().getString().equals(label)) levelButton.setMessage(Component.literal(label));
    }
    @Override
    public void tick() {
        super.tick();
        if (levelButton != null) updateLevelButton();
        if (training && renderedMeta != SkeletonClient.heroState()) rebuildIcons();
    }
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left, top, left + panelWidth, top + panelHeight, 0xff928062);
        g.fillGradient(left + 1, top + 1, left + panelWidth - 1, top + panelHeight - 1, 0xff263333, 0xff141a20);
        if (!training) {
            g.drawString(font, "英雄名册", left + 12, top + 12, 0xffd0ae74);
            g.drawCenteredString(font, (page + 1) + " / " + pages, left + 58, top + panelHeight - 23, 0xffe4dac3);
            g.fill(left + 115, top + 8, left + 116, top + panelHeight - 8, 0xff52605d);
        }
        drawIcon(g, portrait, details, top + 9, 22, null, 0, selected, training);
        g.drawString(font, ClientRoster.name(selected) + (training ? " / 训练场" : ""), details + 29, top + 16, 0xffffdf9d);
        var definition = ClientRoster.hero(selected);
        var stats = ClientRoster.object(definition, "stats");
        Wire.State state = SkeletonClient.state();
        boolean dragon = "ender_dragon".equals(selected);
        boolean playing = training && state != null && state.active();
        String range = dragon ? "7.4 / 3.1" : SkeletonGuide.value(ClientRoster.number(stats, "attack_range", 3));
        String statsLine = playing ? "等级 " + state.level() + "    技能点 " + state.points()
                + "    生命 " + Math.round(state.maxHp()) : "生命 " + Math.round(ClientRoster.number(stats, "health", 0))
                + "   射程 " + range + " 格";
        if (gridTop - top >= 60) g.drawString(font, statsLine, details, top + 40, 0xffe4dac3);
        if (gridTop - top >= 75) {
            String mode = ClientRoster.ranged(selected) ? "远程普攻 · 原版生物专属弹体" : "近战普攻 · 原版生物专属武器";
            if (dragon) mode = playing
                    ? ("landed_jaws".equals(ClientRoster.skillId(selected, 2, true)) ? "栖落近战" : "翱翔远程")
                            + " · 射程 " + SkeletonGuide.value(SkeletonClient.attackRange()) + " 格"
                    : "翱翔远程 · 栖落近战";
            g.drawString(font, mode, details, top + 54, 0xffa8c1bb);
        }
        int hovered = -1;
        for (int i = 0; i < icons.size(); i++) {
            int x = details + i % 3 * cellWidth, y = gridTop + i / 3 * cellHeight;
            boolean over = mouseX >= x && mouseX < x + cardWidth && mouseY >= y && mouseY < y + cardHeight;
            if (over) hovered = i;
            g.fill(x, y, x + cardWidth, y + cardHeight, over ? 0xffd7b77c : 0xff52605d);
            if (cardWidth > 2 && cardHeight > 2)
                g.fillGradient(x + 1, y + 1, x + cardWidth - 1, y + cardHeight - 1, 0xff263739, 0xff152025);
            int iconX = x + (cardWidth - iconSize) / 2;
            int contentHeight = iconSize + (showSkillLabels ? font.lineHeight + 2 : 0);
            int iconY = y + (cardHeight - contentHeight) / 2;
            drawIcon(g, icons.get(i), iconX, iconY, iconSize,
                    training && state != null && state.active() && i > 0 ? state : null, i + 1, selected, training);
            String label = switch (i) { case 0 -> "普攻"; case 1 -> "Q"; case 2 -> "W"; case 3 -> "E"; case 4 -> "R"; default -> "被动"; };
            if (showSkillLabels)
                g.drawString(font, label, x + (cardWidth - font.width(label)) / 2, iconY + iconSize + 2, 0xffdfd4ae, false);
        }
        if (helpRows > 0) {
            int helpY = top + panelHeight - 34 - helpRows * 14;
            g.drawString(font, "按住 Ctrl 查看详细数值。", details, helpY, 0xffb5c8bf);
            if (helpRows > 1) g.drawString(font, training && SkeletonGuide.inCourt()
                    ? "击中草人显示个人伤害，停手 5 秒重置。"
                    : "按住技能键预览，松键施法。", details, helpY + 14, 0xffaaadb0);
        }
        super.render(g, mouseX, mouseY, partialTick);
        if (hovered >= 0) g.setTooltipForNextFrame(font, icons.get(hovered), mouseX, mouseY);
    }
    private static void drawIcon(GuiGraphics g, ItemStack icon, int x, int y, int size, Wire.State state, int slot,
                                 String hero, boolean activeVariant) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 16f, size / 16f);
        g.renderItem(icon, 0, 0);
        if (state != null) SkillBadges.draw(g, state, slot, 0, 0);
        else if (slot >= 2 && slot <= 5) SkillBadges.drawCostForHero(g, hero, slot, 0, 0, 16, true, activeVariant);
        g.pose().popMatrix();
    }
    @Override public boolean isPauseScreen() { return false; }
}
