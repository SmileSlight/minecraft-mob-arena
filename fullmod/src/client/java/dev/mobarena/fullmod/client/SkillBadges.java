package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Icon-local overlays scale with both the native inventory and the enlarged combat bar. */
public final class SkillBadges {
    private static final Identifier[][][] DIGITS = new Identifier[6][5][10];
    static {
        for (int count = 1; count <= 5; count++) for (int position = 0; position < count; position++)
            for (int digit = 0; digit <= 9; digit++)
                DIGITS[count][position][digit] = Identifier.fromNamespaceAndPath("mobarena",
                        "textures/item/hud/digits/" + count + "_" + position + "_" + digit + ".png");
    }
    private SkillBadges() {}

    public static void inventory(GuiGraphics g, ItemStack stack, int x, int y) {
        if (!SkeletonClient.active()) return;
        int slot = SkeletonGuide.skillSlot(SkeletonClient.model(stack));
        if (slot != 0) draw(g, SkeletonClient.state(), slot, x, y);
    }

    static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y) {
        if (s == null) return;
        int rank = SkeletonGuide.rank(s, slot);
        int cooldown = SkeletonGuide.cooldown(s, slot);
        if (rank > 0 && cooldown > 0) {
            g.fill(x, y, x + 16, y + 16, 0xb10a1019);
            String seconds = Long.toString(Math.min(99_999L, (cooldown + 19L) / 20L));
            for (int i = 0; i < seconds.length(); i++)
                g.blit(RenderPipelines.GUI_TEXTURED, DIGITS[seconds.length()][i][seconds.charAt(i) - '0'],
                        x, y, 0, 0, 16, 16, 32, 32, 32, 32);
        }
        if (rank == 0) {
            g.fill(x, y, x + 16, y + 16, 0xa10a1019);
            // A closed padlock in the lower corner remains visible in grayscale.
            g.fill(x + 9, y + 8, x + 15, y + 14, 0xff191f2a);
            g.fill(x + 10, y + 7, x + 14, y + 11, 0xffc4c9cd);
            g.fill(x + 11, y + 8, x + 13, y + 10, 0xff242e39);
            g.fill(x + 9, y + 10, x + 15, y + 14, 0xffb1b9bf);
            g.fill(x + 11, y + 11, x + 13, y + 13, 0xff39414a);
        }
        var skill = ClientRoster.skill(SkeletonClient.hero(), ClientRoster.skillId(SkeletonClient.hero(), slot, false));
        int markers = Math.clamp((int) ClientRoster.number(skill, "maxRank", 4) - 1, 0, 3);
        for (int i = 0; i < markers; i++) {
            int start = x + 16 - markers * 3 + i * 3;
            boolean upgraded = rank > i + 1;
            g.fill(start, y, start + 3, y + 3, 0xff171b20);
            g.fill(start, y, start + 2, y + 2, upgraded ? 0xffffdd82 : 0xff151a1d);
            g.fill(start, y + 2, start + 2, y + 3, upgraded ? 0xff9c7531 : 0xff06090c);
        }
        if (SkeletonGuide.canLearn(s, slot)) {
            g.fill(x, y, x + 7, y + 7, 0xff3c3023);
            g.fill(x + 3, y + 1, x + 4, y + 6, 0xffffde8a);
            g.fill(x + 1, y + 3, x + 6, y + 4, 0xffffde8a);
        }
    }
}
