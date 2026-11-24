package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.HeroRoster;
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
    private final boolean training;
    private final List<ItemStack> icons = new ArrayList<>();
    private int left, top;
    private Button levelButton;
    private int requestedAtLevel;
    private long retryAfter;

    SkeletonScreen(boolean training) {
        super(Component.literal(training ? "骷髅训练" : "选择英雄"));
        this.training = training;
        for (SkeletonGuide.Entry entry : SkeletonGuide.ENTRIES) {
            ItemStack icon = new ItemStack(Items.PAPER);
            icon.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", entry.model()));
            icons.add(icon);
        }
    }

    @Override
    protected void init() {
        left = (width - 296) / 2;
        top = (height - 185) / 2;
        int y = top + 155;
        if (training) {
            levelButton = addRenderableWidget(Button.builder(Component.literal("升一级"), b -> requestLevel())
                    .bounds(left + 10, y, 87, 20).build());
            updateLevelButton();
            addRenderableWidget(Button.builder(Component.literal("召唤木桩"), b -> {
                if (minecraft.getConnection() != null) minecraft.getConnection().sendCommand("mobarena dummy");
                onClose();
            }).bounds(left + 104, y, 86, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("选择骷髅"), b -> {
                SkeletonClient.send(Wire.SELECT, 0);
                onClose();
            }).bounds(left + 10, y, 180, 20).build());
        }
        addRenderableWidget(Button.builder(Component.literal("返回"), b -> onClose()).bounds(left + 199, y, 86, 20).build());
    }

    private void requestLevel() {
        Wire.State state = SkeletonClient.state();
        if (state == null || !state.active() || state.xpNeeded() <= 0 || requestedAtLevel == state.level()) return;
        requestedAtLevel = state.level();
        retryAfter = System.nanoTime() + 2_000_000_000L;
        updateLevelButton();
        SkeletonClient.send(Wire.LEVEL_UP, 8);
    }

    private void updateLevelButton() {
        Wire.State state = SkeletonClient.state();
        boolean available = state != null && state.active();
        if (available && (requestedAtLevel < state.level() || System.nanoTime() >= retryAfter)) requestedAtLevel = 0;
        boolean full = available && state.xpNeeded() <= 0;
        levelButton.active = available && !full && requestedAtLevel == 0;
        String label = full ? "已满级" : requestedAtLevel > 0 ? "升级中…" : "升一级";
        if (!levelButton.getMessage().getString().equals(label)) levelButton.setMessage(Component.literal(label));
    }

    @Override
    public void tick() {
        super.tick();
        if (levelButton != null) updateLevelButton();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(left, top, left + 296, top + 185, 0xff928062);
        g.fillGradient(left + 1, top + 1, left + 295, top + 184, 0xff263333, 0xff141a20);
        g.fill(left + 12, top + 14, left + 14, top + 49, 0xffd0ae74);
        g.drawString(font, training ? "骷髅  /  训练场" : "骷髅", left + 21, top + 16, 0xffffdf9d);
        g.drawString(font, "游射射手  ·  物理伤害", left + 21, top + 33, 0xffa8c1bb);
        Wire.State s = SkeletonClient.state();
        String statline = training && s != null && s.active() ? "等级 " + s.level() + "    技能点 " + s.points()
                + "    生命上限 " + Math.round(s.maxHp()) : "初始生命 294    能量 80    普攻射程 " + SkeletonGuide.value(HeroRoster.SKELETON.attackRange()) + " 格";
        g.drawString(font, statline, left + 12, top + 59, 0xffe4dac3);
        int hovered = -1;
        for (int i = 0; i < icons.size(); i++) {
            int x = left + 12 + i * 46, y = top + 78;
            boolean over = mouseX >= x && mouseX < x + 42 && mouseY >= y && mouseY < y + 35;
            if (over) hovered = i;
            g.fill(x, y, x + 42, y + 35, over ? 0xffd7b77c : 0xff52605d);
            g.fill(x + 1, y + 1, x + 41, y + 34, 0xff1a2428);
            g.renderItem(icons.get(i), x + 13, y + 3);
            if (training && s != null && s.active() && i > 0) SkillBadges.draw(g, s, i + 1, x + 13, y + 3);
            String label = SkeletonGuide.ENTRIES.get(i).title();
            g.drawString(font, label, x + 21 - font.width(label) / 2, y + 22, 0xffdfd4ae, false);
        }
        g.drawString(font, "悬停查看技能，按住 Ctrl 展开详细数据。", left + 12, top + 121, 0xffb5c8bf);
        g.drawString(font, training ? "Ctrl + 数字键学习或升阶，6 级可学习大招。" : "初始 1 技能点，Ctrl + 2 / 3 / 4 学习首个技能。",
                left + 12, top + 136, 0xffaaadb0);
        super.render(g, mouseX, mouseY, partialTick);
        if (hovered >= 0) g.setTooltipForNextFrame(font, icons.get(hovered), mouseX, mouseY);
    }

    @Override public boolean isPauseScreen() { return false; }
}
