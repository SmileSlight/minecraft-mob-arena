package dev.mobarena.fullmod;

import java.util.ArrayList;
import java.util.List;

/** Match progression shared by the server and its skill-learning interface. */
public record Progression(int level, int xp, List<Integer> ranks) {
    public static final int MAX_LEVEL = 18;
    public static final int MAX_RANK = 5;
    public static final int ULTIMATE = 3; // zero-based Q, W, E, R
    private static final List<Integer> ULTIMATE_LEVELS = List.of(6, 11, 16);
    private static final List<Integer> FULL = List.of(MAX_RANK, MAX_RANK, MAX_RANK, ULTIMATE_LEVELS.size());
    private static final List<Integer> EMPTY = List.of(0, 0, 0, 0);
    /** Level zero is reserved for the practice reset. A match starts at one. */
    public static int xpToNext(int level) {
        if (level <= 0) return 12;
        return level < MAX_LEVEL ? 280 + 100 * (level - 1) : 0;
    }

    public Progression {
        ranks = List.copyOf(ranks);
        // Old builds, including inactive heroes and the pre-training snapshot, may
        // have learned R at levels 3/6/9/12/15. Unspent points follow the new budget.
        int old = ranks.get(ULTIMATE);
        int legal = Math.min(old, maxRank(ULTIMATE));
        while (legal > 0 && level < requiredLevel(ULTIMATE, legal)) legal--;
        if (legal != old) ranks = List.of(ranks.get(0), ranks.get(1), ranks.get(2), legal);
    }

    public static Progression fresh() { return new Progression(1, 0, EMPTY); }
    public static Progression trainingZero() { return new Progression(0, 0, EMPTY); }
    public static Progression trainingFull() { return new Progression(MAX_LEVEL, 0, FULL); }

    public static int maxRank(int skill) { return FULL.get(skill); }

    public static int requiredLevel(int skill, int nextRank) {
        if (nextRank < 1 || nextRank > maxRank(skill)) return Integer.MAX_VALUE;
        return skill == ULTIMATE ? ULTIMATE_LEVELS.get(nextRank - 1) : 1 + 2 * (nextRank - 1);
    }

    public int points() {
        return Math.max(0, Math.min(level, MAX_LEVEL) - ranks.get(0) - ranks.get(1) - ranks.get(2) - ranks.get(3));
    }

    public int xpNeeded() { return xpToNext(level); }

    /** Old level 17 builds could fill every basic rank. Preserve a legal R and
     * trim the highest basic rank first if an older grant exceeded this budget. */
    public Progression fitBudget(int available) {
        int spent = ranks.stream().mapToInt(Integer::intValue).sum();
        if (spent <= available) return this;
        var kept = new ArrayList<>(ranks);
        while (spent > Math.max(0, available)) {
            int slot = 2;
            for (int i = 1; i >= 0; i--) if (kept.get(i) > kept.get(slot)) slot = i;
            if (kept.get(slot) == 0) slot = ULTIMATE;
            kept.set(slot, kept.get(slot) - 1);
            spent--;
        }
        return new Progression(level, xp, kept);
    }

    public Progression gain(int amount) {
        if (amount <= 0 || level >= MAX_LEVEL) return this;
        int next = level;
        long accumulated = (long)xp + amount;
        while (next < MAX_LEVEL && accumulated >= xpToNext(next)) accumulated -= xpToNext(next++);
        return new Progression(next, next == MAX_LEVEL ? 0 : (int)accumulated, ranks);
    }

    public Progression learn(int skill) {
        int next = ranks.get(skill) + 1;
        if (points() < 1 || next > maxRank(skill) || level < requiredLevel(skill, next)) return this;
        var updated = new ArrayList<>(ranks);
        updated.set(skill, next);
        return new Progression(level, xp, updated);
    }

    /** 0.1.1 supplied free rank-one skills. Preserve legal investments before free starters. */
    public static Progression fromLegacy(int level, int xp, List<Integer> previous) {
        int budget = Math.min(level, MAX_LEVEL);
        var kept = new ArrayList<>(EMPTY);
        int[] legal = new int[4];
        int total = 0;
        for (int i = 0; i < 4; i++) {
            while (legal[i] < Math.min(previous.get(i), maxRank(i)) && level >= requiredLevel(i, legal[i] + 1)) legal[i]++;
            total += legal[i];
        }
        if (total <= budget && level > 1) {
            for (int i = 0; i < 4; i++) kept.set(i, legal[i]);
        } else {
            for (int priority = MAX_RANK; priority >= 2; priority--) {
                for (int i = 0; i < 4; i++) {
                    if (previous.get(i) != priority) continue;
                    int ranksToKeep = Math.min(budget, legal[i]);
                    kept.set(i, ranksToKeep);
                    budget -= ranksToKeep;
                }
            }
        }
        return new Progression(level, xp, kept);
    }
}
