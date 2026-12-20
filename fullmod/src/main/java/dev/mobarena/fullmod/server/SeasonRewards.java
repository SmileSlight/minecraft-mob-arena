package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Progression;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-match income and experience residues. All times are from the active 20 Hz room clock. */
final class SeasonRewards {
    private static final int SECOND = MatchPhaseClock.SECOND;
    static final int ASSIST = 10 * SECOND;
    private static final int BUFFER = 100, MAX_SHUTDOWN = 700, MIN_KILL = 100;
    private static final int SUPPRESS_FROM = 360 * SECOND, OBJECTIVES_FROM = 840 * SECOND;
    // Tuning for thresholds not specified by the season rules. Compare earned team gold, not wallets.
    private static final int CLOSE_LEAD = 500, FULL_LEAD = 2_500;
    private static final int OBJECTIVE_GAP = 3_000, MAX_GAP = 9_000;
    private final Map<UUID, Account> accounts = new HashMap<>();

    private static final class Account {
        double bounty;
        double xp;
        final Map<UUID, Integer> helpers = new HashMap<>();
        final Map<UUID, Integer> controllers = new HashMap<>();
    }

    private Account account(UUID player) { return accounts.computeIfAbsent(player, ignored -> new Account()); }

    // Control and aid count towards assists only. Only actual damage can claim an execution.
    void aid(UUID source, UUID target, int tick) {
        if (!source.equals(target)) account(target).helpers.put(source, tick);
    }

    void control(UUID source, UUID target, int tick) {
        if (!source.equals(target)) account(target).controllers.put(source, tick);
    }

    private static void collect(Map<UUID, Integer> participants, Map<UUID, Integer> events, int tick) {
        events.forEach((actor, when) -> {
            if (when <= tick && tick - when <= ASSIST) participants.merge(actor, when, Math::max);
        });
    }

    Map<UUID, Integer> assistTicks(UUID victim, UUID killer, Map<UUID, Integer> hits, int tick) {
        Account fallen = account(victim);
        var direct = new HashMap<UUID, Integer>();
        if (killer != null) {
            direct.put(killer, tick);
            collect(direct, hits, tick);
            collect(direct, fallen.controllers, tick);
        }
        fallen.helpers.clear();
        fallen.controllers.clear();
        // Take a single step from each direct participant. Aiding a helper cannot chain to the team.
        var assists = new HashMap<>(direct);
        for (UUID id : direct.keySet()) {
            Account participant = accounts.get(id);
            if (participant != null) collect(assists, participant.helpers, tick);
        }
        assists.remove(killer);
        assists.remove(victim);
        return assists;
    }

    static int base(int level) {
        return 300 + 10 * Math.clamp(level - 6, 0, 12);
    }

    static double killXp(int victimLevel, int recipientLevel) {
        int level = Math.clamp(victimLevel, 1, Progression.MAX_LEVEL);
        int difference = level - Math.clamp(recipientLevel, 1, Progression.MAX_LEVEL);
        // At max level the final step (17 -> 18) supplies the victim's XP value.
        int step = Progression.xpToNext(Math.min(level, Progression.MAX_LEVEL - 1));
        double scale = difference > 0 ? 1 + .18 * difference : Math.max(.10, 1 + .07 * difference);
        return .42 * step * scale;
    }

    /** Retain fractional minion and shared XP across level-ups, deaths and reconnects. */
    int xp(UUID player, double amount) {
        if (!Double.isFinite(amount) || amount <= 0) return 0;
        var account = account(player);
        double sum = account.xp + amount;
        int whole = (int) Math.floor(sum + 1e-9);
        account.xp = Math.max(0, sum - whole);
        return whole;
    }

    void farm(UUID player, int paid) {
        farm(player, paid, false);
    }

    void farm(UUID player, int paid, boolean behind) {
        if (paid <= 0) return;
        var account = account(player);
        if (behind) {
            account.bounty += paid / 7d;
            return;
        }
        // A single camp can erase a debt. Its remaining gold accrues at the normal rate.
        if (account.bounty < 0) {
            double debtGold = -account.bounty * 7;
            if (paid <= debtGold) {
                account.bounty += paid / 7d;
                return;
            }
            account.bounty = (paid - debtGold) / 20;
        } else account.bounty += paid / 20d;
    }

    void takedown(UUID player, int paid) {
        if (paid > 0) account(player).bounty += paid / 3d;
    }

    private static int exposed(double balance) {
        return Math.max(0, (int) Math.floor(balance + 1e-9) - BUFFER);
    }

    /** Incomplete points never round up into a visible positive or negative bounty. */
    int bonus(UUID player, int tick, int teamLead) {
        var account = accounts.get(player);
        if (account == null) return 0;
        int bonus = Math.min(MAX_SHUTDOWN, exposed(account.bounty));
        if (tick < SUPPRESS_FROM || teamLead <= 0 || teamLead >= FULL_LEAD) return bonus;
        return bonus * Math.max(0, teamLead - CLOSE_LEAD) / (FULL_LEAD - CLOSE_LEAD);
    }

    record Price(int value, int bonus) {
        int assistPool(int tick) {
            // 25% at 0:55, 50% at 2:55. First blood, quest rewards and shutdowns never inflate this.
            int ramp = 120 * SECOND;
            return value * (ramp + Math.clamp(tick - 55 * SECOND, 0, ramp)) / (4 * ramp);
        }
    }

    Price price(UUID player, int level, int tick, int teamLead) {
        double points = account(player).bounty;
        int depreciation = (int) Math.floor(Math.max(0, -points) + 1e-9);
        return new Price(Math.max(MIN_KILL, base(level) - depreciation), bonus(player, tick, teamLead));
    }

    void death(UUID player, int level, int paid) {
        if (paid <= 0) return;
        var account = account(player);
        // Deduct the death from the pre-kill balance. A large shutdown must not create a second
        // penalty by wiping the positive balance before the deduction. Keep only cap overflow.
        if (exposed(account.bounty) > MAX_SHUTDOWN) account.bounty -= MAX_SHUTDOWN;
        else account.bounty = Math.clamp(account.bounty - paid / 3.5, MIN_KILL - base(level), 0);
    }

    static int objective(int tick, int deficit) {
        if (tick < OBJECTIVES_FROM || deficit < OBJECTIVE_GAP) return 0;
        return 500 + 300 * (Math.min(deficit, MAX_GAP) - OBJECTIVE_GAP) / (MAX_GAP - OBJECTIVE_GAP);
    }

    /** Distribute every whole coin, with at most one coin between teammates. */
    static int share(int pool, int count, int index) {
        return count <= 0 || index < 0 || index >= count ? 0 : pool / count + (index < pool % count ? 1 : 0);
    }
}
