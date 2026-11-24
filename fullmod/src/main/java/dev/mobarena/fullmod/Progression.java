package dev.mobarena.fullmod;

import java.util.ArrayList;
import java.util.List;

/** Match progression shared by the server and its skill-learning interface. */
public record Progression(int level, int xp, List<Integer> ranks) {
    public static final int MAX_LEVEL = 18;
    public static final int MAX_RANK = 4;
    private static final List<Integer> EMPTY = List.of(0, 0, 0, 0);
    private static final int[] XP = {12,280,340,460,640,880,1180,1150,1270,1350,1425,1495,1565,1685,1705,1775,1870,1915};

    public Progression {
        ranks = List.copyOf(ranks);
    }

    public static Progression fresh() { return new Progression(1, 0, EMPTY); }
    public static Progression trainingZero() { return new Progression(0, 0, EMPTY); }
    public static Progression trainingFull() { return new Progression(MAX_LEVEL, 0, List.of(4, 4, 4, 4)); }

    public static int requiredLevel(int skill, int nextRank) {
        return skill == 3 ? 6 + 3 * (nextRank - 1) : 1 + 2 * (nextRank - 1);
    }

    public int points() {
        return Math.min(level, 4 * MAX_RANK) - ranks.get(0) - ranks.get(1) - ranks.get(2) - ranks.get(3);
    }

    public int xpNeeded() { return level < MAX_LEVEL ? XP[level] : 0; }

    public Progression gain(int amount) {
        if (amount <= 0 || level >= MAX_LEVEL) return this;
        int next = level;
        long accumulated = (long)xp + amount;
        while (next < MAX_LEVEL && accumulated >= XP[next]) accumulated -= XP[next++];
        return new Progression(next, next == MAX_LEVEL ? 0 : (int)accumulated, ranks);
    }

    public Progression learn(int skill) {
        int next = ranks.get(skill) + 1;
        if (points() < 1 || next > MAX_RANK || level < requiredLevel(skill, next)) return this;
        var updated = new ArrayList<>(ranks);
        updated.set(skill, next);
        return new Progression(level, xp, updated);
    }

    /** 0.1.1 supplied free rank-one skills. Preserve legal investments before free starters. */
    public static Progression fromLegacy(int level, int xp, List<Integer> previous) {
        int budget = Math.min(level, 16);
        var kept = new ArrayList<>(EMPTY);
        int[] legal = new int[4];
        int total = 0;
        for (int i = 0; i < 4; i++) {
            while (legal[i] < previous.get(i) && level >= requiredLevel(i, legal[i] + 1)) legal[i]++;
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
