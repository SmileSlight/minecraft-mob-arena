package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One team's original human roster. Offline seats stay absent even after their reconnect lease expires. */
final class MatchBallot {
    enum Result { OPENED, RECORDED, PASSED, FAILED, EXPIRED, REJECTED }
    private static final int SECOND = 20, DURATION = 30 * SECOND, RETRY = 60 * SECOND;
    private final Set<UUID> roster;
    private final Set<UUID> offline = new HashSet<>();
    private final HashMap<UUID, Boolean> ballots = new HashMap<>();
    private Set<UUID> electorate = Set.of();
    private int end, retryAt;
    private boolean passed;

    MatchBallot(Set<UUID> humans) { roster = Set.copyOf(humans); }

    boolean disconnect(UUID id) {
        if (roster.contains(id)) offline.add(id);
        return offline.size() > 3;
    }

    void reconnect(UUID id) { offline.remove(id); }

    private boolean voting() { return end != 0; }
    private int voters() { return voting() ? electorate.size() : roster.size() - offline.size(); }
    private int needed() { return (4 * voters() + 4) / 5; }
    private int yes() { return (int)ballots.values().stream().filter(Boolean::booleanValue).count(); }

    Result tick(int now) {
        return voting() && now >= end ? fail(end, Result.EXPIRED) : null;
    }

    private Result fail(int now, Result result) {
        end = 0;
        retryAt = now + RETRY;
        ballots.clear();
        electorate = Set.of();
        return result;
    }

    Result cast(UUID player, boolean agree, int now) {
        if (passed || !roster.contains(player) || offline.contains(player)) return Result.REJECTED;
        if (tick(now) != null) return Result.EXPIRED;
        if (now < retryAt) return Result.REJECTED;
        boolean first = !voting();
        if (first) {
            if (!agree) return Result.REJECTED;
            // Freeze eligibility until this vote closes. Disconnects cannot lower the threshold.
            electorate = new HashSet<>(roster);
            electorate.removeAll(offline);
            end = now + DURATION;
        }
        if (!electorate.contains(player) || ballots.putIfAbsent(player, agree) != null) return Result.REJECTED;
        int yes = yes();
        if (yes >= needed()) {
            passed = true;
            end = 0;
            return Result.PASSED;
        }
        if (voters() - ballots.size() + yes < needed()) return fail(now, Result.FAILED);
        return first ? Result.OPENED : Result.RECORDED;
    }

    void write(JsonObject view, UUID player, int now) {
        if (!roster.contains(player)) return;
        view.addProperty("voteCooldown", Math.max(0, (retryAt - now + SECOND - 1) / SECOND));
        var vote = new JsonObject();
        vote.addProperty("needed", needed());
        vote.addProperty("voters", voters());
        vote.addProperty("seconds", Math.max(0, (end - now + SECOND - 1) / SECOND));
        vote.addProperty("yes", yes());
        vote.addProperty("no", ballots.size() - yes());
        var answer = ballots.get(player);
        vote.addProperty("mine", voting() && !electorate.contains(player) ? "absent"
                : answer == null ? "" : answer ? "yes" : "no");
        view.add("vote", vote);
    }
}
