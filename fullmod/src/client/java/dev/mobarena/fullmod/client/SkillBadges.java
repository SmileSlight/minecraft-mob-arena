package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

/** Overlays a 16 × 16 icon, preserving enough of its silhouette to identify an unlearned ability. */
public final class SkillBadges {
    private SkillBadges() {}

    public static void inventory(GuiGraphics g, ItemStack stack, int x, int y) {
        if (!SkeletonClient.active()) return;
        int slot = SkeletonGuide.skillSlot(SkeletonClient.model(stack));
        if (slot != 0) draw(g, SkeletonClient.state(), slot, x, y);
    }

    static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y) {
        int rank = SkeletonGuide.rank(s, slot);
        if (rank == 0) {
            g.fill(x, y, x + 16, y + 16, 0xa10a1019);
            // A closed padlock in the lower corner remains visible in grayscale.
            g.fill(x + 9, y + 8, x + 15, y + 14, 0xff191f2a);
            g.fill(x + 10, y + 7, x + 14, y + 11, 0xffc4c9cd);
            g.fill(x + 11, y + 8, x + 13, y + 10, 0xff242e39);
            g.fill(x + 9, y + 10, x + 15, y + 14, 0xffb1b9bf);
            g.fill(x + 11, y + 11, x + 13, y + 13, 0xff39414a);
        } else {
            g.fill(x, y + 14, x + 16, y + 16, 0xff192025);
            for (int i = 0; i < 4; i++) {
                g.fill(x + i * 4, y + 15, x + i * 4 + 3, y + 16, i < rank ? 0xffe4bc6e : 0xff50545c);
            }
        }
        if (SkeletonGuide.canLearn(s, slot)) {
            g.fill(x, y, x + 7, y + 7, 0xff3c3023);
            g.fill(x + 3, y + 1, x + 4, y + 6, 0xffffde8a);
            g.fill(x + 1, y + 3, x + 6, y + 4, 0xffffde8a);
        }
    }
}
