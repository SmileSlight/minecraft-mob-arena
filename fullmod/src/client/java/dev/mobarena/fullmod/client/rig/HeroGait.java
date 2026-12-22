package dev.mobarena.fullmod.client.rig;

/** Per-actor stride clock. Only the combat speed multiplier chooses a pose.
 * Movement magnitude blends idle and movement but cannot select a faster gait. */
public final class HeroGait {
    public enum Tier { SLOW, NORMAL, FAST }

    private Tier tier = Tier.NORMAL;
    private double stamp = Double.NaN;
    private float slow, fast, cycle;

    // Exclude boots and permanent item speed even when several bonuses stack.
    static float ratio(double heroBase, double burst, double statusFlat, double statusMultiplier) {
        if (!Double.isFinite(heroBase) || heroBase <= 0) return 1;
        double value = (1 + (burst + statusFlat) / heroBase) * (1 + statusMultiplier);
        return Double.isFinite(value) ? (float)Math.clamp(value, 0, 10) : 1;
    }

    private Tier select(float ratio) {
        if (!Float.isFinite(ratio) || ratio <= 0) return Tier.NORMAL;
        if (ratio <= .85F || tier == Tier.SLOW && ratio < .90F) return Tier.SLOW;
        if (ratio >= 1.20F || tier == Tier.FAST && ratio > 1.15F) return Tier.FAST;
        return Tier.NORMAL;
    }

    public void advance(double timeMs, float ratio, float moving) {
        double elapsed = timeMs - stamp;
        boolean start = !Double.isFinite(elapsed) || elapsed < 0 || elapsed > 500;
        if (start) reset();
        stamp = timeMs;
        tier = select(ratio);
        // 95% of the blend completes in 140 ms. Frames shared by armour and
        // held items must not advance the clock twice.
        float blend = start || moving <= .01F ? 1 : (float)-Math.expm1(-elapsed / 46);
        slow += ((tier == Tier.SLOW ? 1 : 0) - slow) * blend;
        fast += ((tier == Tier.FAST ? 1 : 0) - fast) * blend;
        if (moving <= .01F) cycle = 0;
        else if (!start) {
            double frequency = slow / 1100 + (1 - slow - fast) / 725 + fast / 575;
            cycle = (float)((cycle + elapsed * frequency) % 1);
        }
    }

    void reset() {
        tier = Tier.NORMAL;
        stamp = Double.NaN;
        slow = fast = cycle = 0;
    }

    public Tier tier() { return tier; }
    float slow() { return slow; }
    float fast() { return fast; }
    float cycle() { return cycle; }
    float drive() { return fast - slow; }
    float amplitude(float speed) {
        return Math.clamp(speed * (1 - .28F * slow + .20F * fast), 0, 1);
    }
}
