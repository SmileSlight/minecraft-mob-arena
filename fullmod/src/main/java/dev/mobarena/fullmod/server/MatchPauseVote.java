package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** One room-wide motion at a time. Both sides vote, using only connected human seats. */
final class MatchPauseVote {
    enum Result { REJECTED, OPENED, RECORDED, PASSED, FAILED, EXPIRED, ROSTER_CHANGED }
    static final int DURATION = 30 * MatchPhaseClock.SECOND;
    private final Map<UUID, Boolean> answers = new HashMap<>();
    private Set<UUID> voters = Set.of();
    private int ticks;

    static int needed(int voters) { return (2 * voters + 2) / 3; }
    boolean open() { return ticks > 0; }
    private int yes() { return (int) answers.values().stream().filter(Boolean::booleanValue).count(); }

    private Result end(Result result) {
        voters = Set.of();
        answers.clear();
        ticks = 0;
        return result;
    }

    Result tick(Set<UUID> online) {
        if (!open()) return Result.REJECTED;
        // Disconnection cannot silently lower the threshold and pass a vote.
        if (!voters.equals(online)) return end(Result.ROSTER_CHANGED);
        return --ticks == 0 ? end(Result.EXPIRED) : Result.RECORDED;
    }

    Result cast(UUID player, boolean agree, Set<UUID> online) {
        if (!online.contains(player)) return Result.REJECTED;
        if (open() && !voters.equals(online)) return end(Result.ROSTER_CHANGED);
        if (!open()) {
            if (!agree) return Result.REJECTED;
            voters = Set.copyOf(online);
            ticks = DURATION;
        }
        if (answers.putIfAbsent(player, agree) != null) return Result.REJECTED;
        int yes = yes(), needed = needed(voters.size());
        if (yes >= needed) return end(Result.PASSED);
        if (yes + voters.size() - answers.size() < needed) return end(Result.FAILED);
        return answers.size() == 1 ? Result.OPENED : Result.RECORDED;
    }

    JsonObject view(UUID player, int online) {
        var result = new JsonObject();
        int count = open() ? voters.size() : online;
        int yes = yes();
        result.addProperty("voters", count);
        result.addProperty("needed", needed(count));
        result.addProperty("yes", yes);
        result.addProperty("no", answers.size() - yes);
        result.addProperty("mine", !answers.containsKey(player) ? "" : answers.get(player) ? "yes" : "no");
        result.addProperty("seconds", (ticks + MatchPhaseClock.SECOND - 1) / MatchPhaseClock.SECOND);
        return result;
    }
}
