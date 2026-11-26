package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.mixin.CreativeInventorySlotAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

import java.util.List;

/** Inventory-only presentation. The backing armor slots and their server indices remain untouched. */
public final class ClientStatsPanel {
    private static final int WIDTH = 144, HEIGHT = 248;
    private static Screen positionedScreen;
    private static int inventoryLeft, inventoryTop, inventoryWidth;
    private static float panelLeft, panelTop, panelScale, panelHeight = HEIGHT;

    private ClientStatsPanel() {}

    public static void position(Screen screen, int left, int top, int width) {
        if (positionedScreen != screen) panelScale = 0;
        positionedScreen = screen;
        inventoryLeft = left; inventoryTop = top; inventoryWidth = width;
    }

    public static boolean inventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen;
    }

    public static boolean armorSlot(Screen screen, Slot slot) {
        var player = Minecraft.getInstance().player;
        if (!SkeletonClient.active() || !inventory(screen) || slot == null || player == null) return false;
        if (slot instanceof CreativeInventorySlotAccess wrapper) slot = wrapper.mobarena$target();
        return slot.container == player.getInventory() && slot.getContainerSlot() >= 36 && slot.getContainerSlot() <= 39;
    }

    public static boolean consumesClick(Screen screen, double x, double y) {
        if (!SkeletonClient.active() || !inventory(screen) || positionedScreen != screen) return false;
        if (x >= panelLeft && x < panelLeft + WIDTH * panelScale && y >= panelTop && y < panelTop + panelHeight * panelScale) return true;
        var container = (AbstractContainerScreen<?>)screen;
        for (Slot slot : container.getMenu().slots) if (armorSlot(screen, slot)) {
            int left = inventoryLeft + slot.x - 1, top = inventoryTop + slot.y - 1;
            if (x >= left && x < left + 18 && y >= top && y < top + 18) return true;
        }
        return false;
    }

    public static void draw(Screen screen, GuiGraphics graphics, int mouseX, int mouseY) {
        if (!SkeletonClient.active() || !inventory(screen) || positionedScreen != screen) return;
        var container = (AbstractContainerScreen<?>)screen;
        for (Slot slot : container.getMenu().slots) if (armorSlot(screen, slot)) {
            int x = inventoryLeft + slot.x - 1, y = inventoryTop + slot.y - 1;
            graphics.fill(x, y, x + 18, y + 18, 0xffc6c6c6);
        }
        var state = ClientStats.current();
        List<StatPresentation.Row> rows = StatPresentation.rows(state);
        panelHeight = Math.max(HEIGHT, 87 + rows.size() * 8.4f);
        int leftSpace = Math.max(0, inventoryLeft - 9);
        int rightSpace = Math.max(0, graphics.guiWidth() - inventoryLeft - inventoryWidth - 9);
        int freeWidth = Math.max(leftSpace, rightSpace);
        panelScale = Math.max(0, Math.min(1, Math.min((graphics.guiHeight() - 12f) / panelHeight, freeWidth / (float)WIDTH)));
        if (panelScale <= 0) return;
        float width = WIDTH * panelScale, height = panelHeight * panelScale;
        panelLeft = leftSpace >= rightSpace ? inventoryLeft - width - 6 : inventoryLeft + inventoryWidth + 6;
        panelLeft = Math.clamp(panelLeft, 3, Math.max(3, graphics.guiWidth() - width - 3));
        panelTop = Math.clamp((graphics.guiHeight() - height) / 2, 3, Math.max(3, graphics.guiHeight() - height - 3));
        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft, panelTop);
        graphics.pose().scale(panelScale, panelScale);
        graphics.fill(0, 0, WIDTH, (int)Math.ceil(panelHeight), 0xff7a7152);
        graphics.fillGradient(1, 1, WIDTH - 1, (int)Math.ceil(panelHeight) - 1, 0xf5233737, 0xf5111e25);
        Font font = Minecraft.getInstance().font;
        write(graphics, font, state == null ? "职业属性" : state.name() + " · 当前属性", 7, 7, 0xedcd8c, WIDTH - 14);
        if (state != null) {
            write(graphics, font, "等级 " + state.level() + "/" + state.maxLevel(), 7, 22, 0xa9b9b6, WIDTH - 14);
            write(graphics, font, "生命 " + StatPresentation.health(state), 7, 34, 0x7edab3, WIDTH - 14);
            write(graphics, font, StatPresentation.resourceName(state) + " " + StatPresentation.resource(state), 7, 46, 0x90c8dc, WIDTH - 14);
            write(graphics, font, state.xpNeeded() > 0 ? "经验 " + state.xp() + "/" + state.xpNeeded() : "经验 满级", 7, 58, 0xa9b9b6, WIDTH - 14);
            graphics.fill(6, 72, WIDTH - 6, 73, 0xff5e6854);
        }
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.get(i);
            int y = Math.round(79 + i * 8.4f);
            write(graphics, font, row.label(), 7, y, 0xa9b9b6, 75);
            float scale = Math.min(.8f, 53f / Math.max(1, font.width(row.value())));
            write(graphics, font, row.value(), WIDTH - 7 - Math.round(font.width(row.value()) * scale), y, 0xf3cf7b, 53);
        }
        graphics.pose().popMatrix();
        if (mouseX >= panelLeft && mouseX < panelLeft + width && mouseY >= panelTop && mouseY < panelTop + height) {
            var lines = new java.util.ArrayList<>(StatPresentation.tooltip(state));
            lines.add(SkeletonGuide.text("当前有效属性由服务端同步，包含 Buff/Debuff。", 0xa9b9b6));
            lines.add(SkeletonGuide.text("护甲槽只隐藏显示，原版装备数据并未删除。", 0xa9b9b6));
            graphics.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
        }
    }

    private static void write(GuiGraphics graphics, Font font, String value, int x, int y, int color, int maximumWidth) {
        float scale = Math.min(.8f, maximumWidth / (float)Math.max(1, font.width(value)));
        Component text = SkeletonGuide.colored(value, color);
        graphics.pose().pushMatrix(); graphics.pose().translate(x, y); graphics.pose().scale(scale, scale);
        graphics.drawString(font, text, 0, 0, 0xffffffff, false); graphics.pose().popMatrix();
    }
}
