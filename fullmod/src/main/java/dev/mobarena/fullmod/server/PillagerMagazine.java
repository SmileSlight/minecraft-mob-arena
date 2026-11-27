package dev.mobarena.fullmod.server;

/** Server-side ammunition state. A round is consumed on release and never during aim or windup. */
final class PillagerMagazine {
    record Rules(int capacity, int shotPeriodTicks, int reloadTicks, int idleRefillTicks,
                 double scatterRange, double finaleRange, double slideBoost, double slideBoostPerRank) {
        Rules {
            if (capacity != 4 || shotPeriodTicks < 1 || reloadTicks < 1 || idleRefillTicks <= reloadTicks)
                throw new IllegalArgumentException("Invalid magazine capacity or timing");
            if (!Double.isFinite(scatterRange) || !Double.isFinite(finaleRange) || scatterRange <= 0
                    || finaleRange < scatterRange || finaleRange > 64)
                throw new IllegalArgumentException("Invalid magazine range");
            if (!Double.isFinite(slideBoost) || !Double.isFinite(slideBoostPerRank) || slideBoost < 0
                    || slideBoostPerRank < 0 || slideBoost + 4 * slideBoostPerRank > 1)
                throw new IllegalArgumentException("Invalid magazine slide bonus");
        }
    }

    record Shot(boolean finale, double range, double damageMultiplier) {}
    record View(int remaining, int capacity, int reloadTicksLeft, int reloadTicks, double nextShotBoost) {}

    private final Rules rules;
    private int remaining;
    private long reloadUntil;
    private long refillAt;
    private double nextShotBoost;

    PillagerMagazine(Rules rules, long now) {
        this(rules, rules.capacity(), now);
    }

    PillagerMagazine(Rules rules, int savedRounds, long now) {
        this.rules = rules;
        if (savedRounds < 0 || savedRounds > rules.capacity()) throw new IllegalArgumentException("Invalid saved ammunition");
        remaining = savedRounds;
        recordCombat(now);
        if (savedRounds == 0) reloadUntil = now + rules.reloadTicks();
    }

    int shotPeriodTicks() {
        return rules.shotPeriodTicks();
    }

    void recordCombat(long now) {
        refillAt = now + rules.idleRefillTicks();
    }

    boolean canFire(long now) {
        tick(now);
        return remaining > 0;
    }

    double currentRange(long now) {
        tick(now);
        if (remaining == 0) return 0;
        return remaining == 1 ? rules.finaleRange() : rules.scatterRange();
    }

    Shot release(long now) {
        if (!canFire(now)) return null;
        boolean finale = remaining == 1;
        double range = finale ? rules.finaleRange() : rules.scatterRange();
        Shot shot = new Shot(finale, range, 1 + nextShotBoost);
        remaining--;
        nextShotBoost = 0;
        recordCombat(now);
        if (remaining == 0) reloadUntil = now + rules.reloadTicks();
        return shot;
    }

    void slide(int rank, long now) {
        if (rank < 1 || rank > 5) throw new IllegalArgumentException("Invalid Quick Slide rank");
        tick(now);
        if (remaining == 0) {
            remaining = 2;
            reloadUntil = 0;
        } else if (remaining > 1 && remaining < rules.capacity()) {
            remaining++;
        } else {
            double bonus = rules.slideBoost() + (rank - 1) * rules.slideBoostPerRank();
            nextShotBoost = Math.max(nextShotBoost, bonus);
        }
    }

    void finishSalvo() {
        refill();
    }

    View view(long now) {
        tick(now);
        return new View(remaining, rules.capacity(), remaining == 0 ? (int) (reloadUntil - now) : 0,
                rules.reloadTicks(), nextShotBoost);
    }

    private void tick(long now) {
        if (remaining == 0 ? now >= reloadUntil : remaining < rules.capacity() && now >= refillAt) refill();
    }

    private void refill() {
        remaining = rules.capacity();
        reloadUntil = 0;
    }
}
