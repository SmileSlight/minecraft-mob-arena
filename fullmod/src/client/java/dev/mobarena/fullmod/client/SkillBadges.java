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
    private static final float NUMBER_SCALE = .75f;
    private static final float COOLDOWN_NUMBER_SCALE = NUMBER_SCALE * .5f;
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
        String model = SkeletonClient.model(stack);
        int slot = SkeletonGuide.skillSlot(model);
        if (!SkeletonClient.hero().equals(ClientRoster.heroOfModel(model))) return;
        if (slot != 0) draw(g, SkeletonClient.state(), slot, x, y);
    }

    static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y) {
        draw(g, s, slot, x, y, true, false);
    }

    static void drawDetailed(GuiGraphics g, Wire.State s, int slot, boolean flashLock) {
        draw(g, s, slot, 0, 0, false, flashLock);
    }

    static int maxRank(int slot) {
        var skill = ClientRoster.skill(SkeletonClient.hero(), ClientRoster.skillId(SkeletonClient.hero(), slot, false));
        return Math.max(1, (int) ClientRoster.number(skill, "maxRank", 5));
    }

    private static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y, boolean compact, boolean flashLock) {
        if (s == null) return;
        int rank = SkeletonGuide.rank(s, slot);
        int cooldown = remainingTicks(s, slot);
        if (cooldown == 0 || rank == 0) CLOCKS.remove(SkeletonClient.hero() + "/" + slot);
        if (rank > 0 && cooldown > 0) {
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            RadialCooldown.draw(g, x, y, 16, (cooldown - partial) / totalTicks(s, slot), 0xb10a1019);
            String seconds = Long.toString(Math.min(99_999L, (cooldown + 19L) / 20L));
            g.pose().pushMatrix();
            g.pose().translate(x + 8, y + 8);
            g.pose().scale(COOLDOWN_NUMBER_SCALE, COOLDOWN_NUMBER_SCALE);
            for (int i = 0; i < seconds.length(); i++)
                g.blit(RenderPipelines.GUI_TEXTURED, DIGITS[seconds.length()][i][seconds.charAt(i) - '0'],
                        -8, -8, 0, 0, 16, 16, 32, 32, 32, 32);
            g.pose().popMatrix();
        }
        if (rank == 0) {
            g.fill(x, y, x + 16, y + 16, 0xa10a1019);
            // A closed padlock in the lower corner remains visible in grayscale.
            g.fill(x + 9, y + 8, x + 15, y + 14, 0xff191f2a);
            g.fill(x + 10, y + 7, x + 14, y + 11, flashLock ? 0xffffefbb : 0xffc4c9cd);
            g.fill(x + 11, y + 8, x + 13, y + 10, 0xff242e39);
            g.fill(x + 9, y + 10, x + 15, y + 14, flashLock ? 0xffffbd56 : 0xffb1b9bf);
            g.fill(x + 11, y + 11, x + 13, y + 13, flashLock ? 0xff54311d : 0xff39414a);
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
        if (compact && slot >= 2 && slot <= 5) {
            drawCost(g, slot, x, y, 16, true);
            int maximum = maxRank(slot);
            for (int i = 0; i < maximum; i++) {
                int left = x + 16 - 2 * maximum + 2 * i;
                g.fill(left, y + 15, left + 1, y + 16, i < rank ? 0xffffdd82 : 0xff73644e);
            }
        }
        if (compact && SkeletonGuide.canLearn(s, slot)) {
            g.fill(x, y, x + 7, y + 7, 0xff3c3023);
            g.fill(x + 3, y + 1, x + 4, y + 6, 0xffffde8a);
            g.fill(x + 1, y + 3, x + 6, y + 4, 0xffffde8a);
        }
    }

    static void drawCost(GuiGraphics graphics, int slot, int x, int y, int width, boolean compact) {
        var skill = ClientRoster.skill(SkeletonClient.hero(), ClientRoster.skillId(SkeletonClient.hero(), slot, true));
        double resource = ClientRoster.number(skill, "cost", 0);
        var actual = ClientStats.current();
        if (actual != null && actual.trainingFreeResource()) resource = 0;
        double health = ClientRoster.number(skill, "healthCost", 0);
        if (resource <= 0 && health <= 0) return;
        float scale = compact ? .57f : .85f;
        if (resource > 0)
            costLabel(graphics, SkeletonGuide.value(resource), x + width - 1, y + 1, width - 9, scale, 0xffb5eaff);
        if (health > 0)
            costLabel(graphics, SkeletonGuide.value(health), x + width - 1,
                    y + 1 + (resource > 0 ? Math.max(5, (int)Math.ceil(9 * scale * NUMBER_SCALE)) : 0),
                    width - 9, scale, 0xffffaaad);
    }

    private static void costLabel(GuiGraphics graphics, String amount, int right, int y,
                                  int width, float maximumScale, int color) {
        var font = Minecraft.getInstance().font;
        float scale = NUMBER_SCALE * Math.min(maximumScale, (width - 2f) / Math.max(1, font.width(amount)));
        int labelWidth = (int)Math.ceil(font.width(amount) * scale);
        int height = (int)Math.ceil(8 * scale);
        graphics.fill(right - labelWidth - 1, y, right + 1, y + height, 0xde111f2f);
        graphics.pose().pushMatrix();
        graphics.pose().translate(right - labelWidth, y);
        graphics.pose().scale(scale, scale);
        graphics.drawString(font, amount, 0, 0, color, false);
        graphics.pose().popMatrix();
    }
}
