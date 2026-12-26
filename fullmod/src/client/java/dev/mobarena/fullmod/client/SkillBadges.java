package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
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
                // PNGs number their places from the units digit, strings index from the left.
                DIGITS[count][count - 1 - position][digit] = Identifier.fromNamespaceAndPath("mobarena",
                        "textures/item/hud/digits/" + count + "_" + position + "_" + digit + ".png");
    }
    private SkillBadges() {}
    static Identifier cooldownDigit(String seconds, int index) {
        return DIGITS[seconds.length()][index][seconds.charAt(index) - '0'];
    }
    private record Clock(int rawRemaining, int total) {}
    private static final Map<String, Clock> CLOCKS = new HashMap<>();
    private static Wire.State timedState;
    private static long stateAt;

    static void resetClocks() { CLOCKS.clear(); timedState = null; stateAt = 0; }

    /** Start the countdown at packet reception, including when the panel is hidden. */
    static void observeState(Wire.State state) {
        var level = Minecraft.getInstance().level;
        timedState = state;
        stateAt = level == null ? 0 : MatchClient.gameTime(level.getGameTime());
    }

    static int remainingTicks(Wire.State state, int slot) {
        if (state == null) return 0;
        if (state != timedState) observeState(state);
        var level = Minecraft.getInstance().level;
        long now = level == null ? 0 : MatchClient.gameTime(level.getGameTime());
        return Math.max(0, SkeletonGuide.cooldown(state, slot) - (int)Math.clamp(now - stateAt, 0, Integer.MAX_VALUE));
    }

    static ClientStats.SkillState skillState(int slot) {
        if (slot < 2 || slot > 5 || !SkeletonClient.active()) return null;
        if (SkeletonGuide.rank(SkeletonClient.state(), slot) == 0) return null;
        var stats = ClientStats.current();
        return stats == null ? null : stats.skillState(ClientRoster.skillId(SkeletonClient.hero(), slot, true));
    }

    static int recastTicks(ClientStats.SkillState state) {
        if (state == null || state.recasts() == 0) return 0;
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : state.recastTicks(MatchClient.gameTime(level.getGameTime()));
    }

    static int rechargeTicks(ClientStats.SkillState charge) {
        var level = Minecraft.getInstance().level;
        return charge == null || level == null ? 0 : charge.rechargeTicks(MatchClient.gameTime(level.getGameTime()));
    }

    static String rechargeLabel(ClientStats.SkillState charge, int ticks, int cooldown, double tickRate) {
        // At zero stock the central cooldown already counts down to the next use.
        if (ticks <= 0 || charge.charges() == 0 && cooldown > 0) return "";
        return (int)Math.ceil(ticks / tickRate) + "s";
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
            int configured = SkillValues.cooldownTicks(skill, SkeletonGuide.rank(state, slot), haste,
                    EngineClock.tickRate(Minecraft.getInstance().level));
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
        return SkillValues.learnedMaxRank(slot - 2, skill);
    }

    private static void draw(GuiGraphics g, Wire.State s, int slot, int x, int y, boolean compact, boolean flashLock) {
        if (s == null) return;
        int rank = SkeletonGuide.rank(s, slot);
        int cooldown = remainingTicks(s, slot);
        if (cooldown == 0 || rank == 0) CLOCKS.remove(SkeletonClient.hero() + "/" + slot);
        if (rank > 0 && cooldown > 0) {
            var mc = Minecraft.getInstance();
            float partial = MatchClient.paused() ? 0 : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            RadialCooldown.draw(g, x, y, 16, (cooldown - partial) / totalTicks(s, slot), 0xb10a1019);
            String seconds = Long.toString(Math.min(99_999L, Math.max(1L, (long) Math.ceil(EngineClock.ticksToSeconds(cooldown, mc.level)))));
            boolean spritesReady = seconds.length() <= 5;
            if (spritesReady) {
                var rm = mc.getResourceManager();
                for (int i = 0; i < seconds.length(); i++) {
                    if (rm.getResource(cooldownDigit(seconds, i)).isEmpty()) {
                        spritesReady = false;
                        break;
                    }
                }
            }
            if (spritesReady) {
                g.pose().pushMatrix();
                g.pose().translate(x + 8, y + 8);
                g.pose().scale(COOLDOWN_NUMBER_SCALE, COOLDOWN_NUMBER_SCALE);
                for (int i = 0; i < seconds.length(); i++)
                    g.blit(RenderPipelines.GUI_TEXTURED, cooldownDigit(seconds, i),
                            -8, -8, 0, 0, 16, 16, 32, 32, 32, 32);
                g.pose().popMatrix();
            } else {
                var font = mc.font;
                float textScale = Math.min(0.68f, 14f / Math.max(1, font.width(seconds)));
                g.pose().pushMatrix();
                g.pose().translate(x + 8f, y + 8f);
                g.pose().scale(textScale, textScale);
                g.drawString(font, seconds, -font.width(seconds) / 2, -4, 0xffffffff, true);
                g.pose().popMatrix();
            }
        }
        if (rank == 0) {
            g.fill(x, y, x + 16, y + 16, 0xa10a1019);
            // Centered closed padlock scaled to 50% so the skill icon stays readable.
            g.pose().pushMatrix();
            g.pose().translate(x + 8f, y + 8f);
            g.pose().scale(.5f, .5f);
            g.fill(-3, -1, 3, 4, 0xff191f2a);
            g.fill(-2, -3, 2, 1, flashLock ? 0xffffefbb : 0xffc4c9cd);
            g.fill(-1, -2, 1, 0, 0xff242e39);
            g.fill(-3, 0, 3, 4, flashLock ? 0xffffbd56 : 0xffb1b9bf);
            g.fill(-1, 1, 1, 3, flashLock ? 0xff54311d : 0xff39414a);
            g.pose().popMatrix();
        }
        var charge = skillState(slot);
        int recast = recastTicks(charge);
        if (recast > 0) {
            double rate = EngineClock.tickRate(Minecraft.getInstance().level);
            String remaining = SkeletonGuide.value(Math.ceil(recast * 10.0 / rate) / 10) + "s";
            g.fill(x, y + 10, x + 16, y + 15, 0xec122d27);
            g.fill(x, y, x + 16, y + 1, 0xff84f5b2);
            chargeLabel(g, "×" + charge.recasts(), x, y, 6, 0xff95ffc0);
            chargeLabel(g, remaining, x + 6, y, 10, 0xffffdf97);
        } else if (charge != null && charge.maxCharges() > 0) {
            String count = charge.charges() + "/" + charge.maxCharges();
            String timer = rechargeLabel(charge, rechargeTicks(charge), cooldown, EngineClock.tickRate(Minecraft.getInstance().level));
            int split = timer.isEmpty() ? 10 : 9;
            g.fill(x, y + 10, x + (timer.isEmpty() ? split : 16), y + 15, 0xe0101b25);
            chargeLabel(g, count, x, y, split, charge.charges() > 0 ? 0xfff1d48a : 0xffeb9b83);
            if (!timer.isEmpty()) chargeLabel(g, timer, x + split, y, 16 - split, 0xff7ff2e0);
        }
        if (compact && slot >= 2 && slot <= 5) {
            drawCost(g, slot, x, y, 16, true);
            int maximum = maxRank(slot);
            for (int i = 0; i < maximum; i++) {
                int left = x + (charge == null || charge.maxCharges() == 0 && recast == 0 ? 8 - maximum : 16 - 2 * maximum) + 2 * i;
                g.fill(left, y + 15, left + 1, y + 16, i < rank ? 0xffffdd82 : 0xff73644e);
            }
        }
        if (compact && s.active() && SkeletonGuide.canLearn(s, slot)) {
            g.fill(x, y, x + 7, y + 7, 0xff3c3023);
            g.fill(x + 3, y + 1, x + 4, y + 6, 0xffffde8a);
            g.fill(x + 1, y + 3, x + 6, y + 4, 0xffffde8a);
        }
    }

    private static void chargeLabel(GuiGraphics g, String label, int x, int y, int width, int color) {
        var font = Minecraft.getInstance().font;
        int textWidth = Math.max(1, font.width(label));
        float scale = Math.min(.5f, (width - 1f) / textWidth);
        g.pose().pushMatrix();
        g.pose().translate(x + (width - textWidth * scale) / 2f, y + 10.5f);
        g.pose().scale(scale, scale);
        g.drawString(font, label, 0, 0, color, false);
        g.pose().popMatrix();
    }

    static void drawCost(GuiGraphics graphics, int slot, int x, int y, int width, boolean compact) {
        drawCostForHero(graphics, SkeletonClient.hero(), slot, x, y, width, compact, true);
    }

    static void drawCostForHero(GuiGraphics graphics, String hero, int slot, int x, int y,
                                int width, boolean compact, boolean activeVariant) {
        if (hero == null || hero.isEmpty() || slot < 2 || slot > 5) return;
        var skill = ClientRoster.skill(hero, ClientRoster.skillId(hero, slot, activeVariant));
        if (activeVariant && skill.has("recast") && hero.equals(SkeletonClient.hero())
                && recastTicks(skillState(slot)) > 0) return;
        double resource = ClientRoster.number(skill, "cost", 0);
        double health = ClientRoster.number(skill, "healthCost", 0);
        if (resource <= 0 && health <= 0) return;
        float maxScale = compact ? .52f : .68f;
        float availWidth = compact ? 8.5f : Math.max(8f, width - 9f);
        int resHeight = 0;
        if (resource > 0) {
            resHeight = costLabel(graphics, SkeletonGuide.value(resource), x + width - 1, y + 1,
                    availWidth, maxScale, resourceCostColor(hero));
        }
        if (health > 0) {
            costLabel(graphics, SkeletonGuide.value(health), x + width - 1,
                    y + 1 + (resHeight > 0 ? resHeight + 1 : 0),
                    availWidth, maxScale, 0xffff5c5c);
        }
    }

    static int resourceCostColor(String hero) {
        if ("piglin".equals(hero)) return 0xffffb82e;
        var definition = ClientRoster.hero(hero);
        String type = ClientRoster.string(ClientRoster.object(definition, "resource"), "type", "none");
        return switch (type) {
            case "mana" -> 0xff78d4ff;
            case "energy" -> 0xffffe066;
            case "rage" -> 0xffff9248;
            case "heat" -> 0xffff9c44;
            default -> 0xff78d4ff;
        };
    }

    private static int costLabel(GuiGraphics graphics, String amount, int right, int y,
                                 float availWidth, float maximumScale, int color) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(maximumScale, availWidth / Math.max(1, font.width(amount)));
        int labelWidth = (int)Math.ceil(font.width(amount) * scale);
        int height = Math.max(4, (int)Math.ceil(8 * scale));
        graphics.fill(right - labelWidth - 1, y, right + 1, y + height, 0xe60c1520);
        graphics.pose().pushMatrix();
        graphics.pose().translate(right - labelWidth, y + .3f);
        graphics.pose().scale(scale, scale);
        graphics.drawString(font, amount, 0, 0, color, false);
        graphics.pose().popMatrix();
        return height;
    }
}
