package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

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
    private record Clock(int rawRemaining, int total) {}
    private static final Map<String, Clock> CLOCKS = new HashMap<>();
    private static Wire.State timedState;
    private static long stateAt;

    static void resetClocks() { CLOCKS.clear(); timedState = null; stateAt = 0; }

    static int remainingTicks(Wire.State state, int slot) {
        if (state == null) return 0;
        var level = Minecraft.getInstance().level;
        long now = level == null ? 0 : level.getGameTime();
        if (timedState != state) { timedState = state; stateAt = now; }
        return Math.max(0, SkeletonGuide.cooldown(state, slot) - (int)Math.clamp(now - stateAt, 0, Integer.MAX_VALUE));
    }

    static ClientStats.SkillState chargeState(int slot) {
        if (slot < 2 || slot > 5 || !SkeletonClient.active()) return null;
        var stats = ClientStats.current();
        return stats == null ? null : stats.skillState(ClientRoster.skillId(SkeletonClient.hero(), slot, true));
    }

    private static int totalTicks(Wire.State state, int slot) {
        int raw = SkeletonGuide.cooldown(state, slot);
        String key = SkeletonClient.hero() + "/" + slot;
        if (raw <= 0) { CLOCKS.remove(key); return 1; }
        var previous = CLOCKS.get(key);
        if (previous == null || raw > previous.rawRemaining()) {
            var skill = ClientRoster.skill(SkeletonClient.hero(), ClientRoster.skillId(SkeletonClient.hero(), slot, true));
            var stats = ClientStats.current();
            double haste = stats == null ? 0 : stats.stat("ability_haste");
            int configured = (int)Math.min(Integer.MAX_VALUE, Math.ceil(ClientRoster.number(skill, "cooldown", 0) * 20 / Math.max(.1, 1 + haste / 100)));
            previous = new Clock(raw, Math.max(1, Math.max(raw, configured)));
        }
        CLOCKS.put(key, new Clock(raw, previous.total()));
        return previous.total();
    }

    public static void inventory(GuiGraphics g, ItemStack stack, int x, int y) {
        if (!SkeletonClient.active()) return;
        int slot = SkeletonGuide.skillSlot(SkeletonClient.model(stack));
        if (slot != 0) draw(g, SkeletonClient.state(), slot, x, y);
    }

    static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y) {
        if (s == null) return;
        int rank = SkeletonGuide.rank(s, slot);
        int cooldown = remainingTicks(s, slot);
        if (cooldown == 0 || rank == 0) CLOCKS.remove(SkeletonClient.hero() + "/" + slot);
        if (rank > 0 && cooldown > 0) {
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            RadialCooldown.draw(g, x, y, 16, (cooldown - partial) / totalTicks(s, slot), 0xb10a1019);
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
        var charge = chargeState(slot);
        if (charge != null) {
            String count = charge.charges() + "/" + charge.maxCharges();
            var font = Minecraft.getInstance().font;
            float scale = Math.min(.5f, 8f / Math.max(1, font.width(count)));
            int width = (int)Math.ceil(font.width(count) * scale);
            g.fill(x, y + 10, x + width + 2, y + 16, 0xe0101b25);
            g.pose().pushMatrix();
            g.pose().translate(x + 1, y + 10.5f);
            g.pose().scale(scale, scale);
            g.drawString(font, count, 0, 0, charge.charges() > 0 ? 0xfff1d48a : 0xffeb9b83, false);
            g.pose().popMatrix();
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
