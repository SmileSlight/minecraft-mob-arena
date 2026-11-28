package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Exercise the production frame reader and the server's post-release input gate on shipped data. */
public final class PageFrameProfileFixture {
    private static final Set<String> HEROES = Set.of("bee", "blaze", "cave_spider", "charged_creeper", "creeper",
            "drowned", "elder_guardian", "ender_dragon", "enderman", "ghast", "guardian", "iron_golem",
            "killer_rabbit", "magma_cube", "mutant_zombie", "panda");
    private static final long ACTIVE = 12_345;
    private static int assertions;

    private static void check(String id, boolean condition, String reason) {
        assertions++;
        if (!condition) throw new AssertionError(id + ": " + reason);
    }

    private static void begin(CastRecovery recovery, String id, FrameProfile profile, int serial) {
        recovery.begin(id, ACTIVE, serial, profile.activeTicks(), profile.recoveryTicks(),
                profile.cancelableTicks(), profile.bufferTicks(), profile.earlyDash());
    }

    private static void recoveryWindows(String id, FrameProfile profile) {
        var recovery = new CastRecovery();
        begin(recovery, id, profile, 7);
        long tail = ACTIVE + profile.activeTicks() + profile.recoveryTicks();
        long end = tail + profile.cancelableTicks();
        long dashReady = profile.earlyDash() ? ACTIVE + profile.activeTicks() : tail;
        for (long now = ACTIVE; now <= end + 1; now++) {
            check(id, recovery.movementLocked(now) == (now < tail), "movement at tick " + now);
            check(id, recovery.canFollow(now, false) == (now >= tail), "ordinary action at tick " + now);
            check(id, recovery.canFollow(now, true) == (now >= dashReady), "dash at tick " + now);
            check(id, recovery.expired(now) == (now >= end), "expiry at tick " + now);
        }
        // An input may land at any tick, not just the illustrated last frame.
        // Check both pre-read windows, any gap between them, and the accelerated dash gate.
        for (boolean dash : new boolean[]{false, true}) {
            long ready = dash ? dashReady : tail;
            long activeEnd = ACTIVE + profile.activeTicks();
            for (long press = ACTIVE - 1; press < ready; press++) {
                var window = new CastRecovery();
                begin(window, id, profile, 12);
                var seen = new StringBuilder();
                check(id, window.intercept(press, 1, dash, () -> seen.append('P'), () -> seen.append('R')),
                        "closed gate missed press " + press);
                boolean accepted = press >= ACTIVE && ((ready - press <= profile.bufferTicks())
                        || (press < activeEnd && activeEnd - press <= profile.bufferTicks()));
                check(id, seen.toString().equals(accepted ? "" : "R"), "wrong pre-read at " + press);
                window.tick(ready - 1);
                window.tick(ready);
                window.tick(ready + 1);
                check(id, seen.toString().equals(accepted ? "P" : "R"), "queued action at " + press);
            }
        }

        // Replacing a queued input rejects it once, and replay cannot release the new one twice.
        var callbacks = new StringBuilder();
        check(id, recovery.intercept(tail - 1, 0, false, () -> callbacks.append('A'), () -> callbacks.append('a')),
                "last locked tick did not accept an input for buffering");
        check(id, recovery.intercept(tail - 1, -1, false, () -> callbacks.append('B'), () -> callbacks.append('b')),
                "last locked tick did not accept basic attack for buffering");
        check(id, callbacks.toString().equals("a"), "replaced input callbacks: " + callbacks);
        recovery.tick(tail - 1);
        check(id, callbacks.toString().equals("a"), "queued input escaped hard recovery");
        recovery.tick(tail);
        recovery.tick(tail);
        check(id, callbacks.toString().equals("aB"), "buffered input execution: " + callbacks);
        check(id, !recovery.intercept(tail, 0, false, () -> callbacks.append('C'), () -> callbacks.append('c')),
                "open gate swallowed a direct input");

        begin(recovery, id, profile, 8);
        recovery.intercept(tail - 1, 2, false, () -> callbacks.append('D'), () -> callbacks.append('d'));
        recovery.cancelBuffered(1);
        recovery.cancelBuffered(2);
        recovery.tick(end);
        check(id, callbacks.toString().equals("aBd"), "slot cancellation lost or executed wrong input");
        begin(recovery, id, profile, 9);
        recovery.intercept(tail - 1, 0, false, () -> callbacks.append('E'), () -> callbacks.append('e'));
        begin(recovery, id, profile, 10);
        recovery.tick(tail);
        check(id, callbacks.toString().equals("aBde"), "old input survived a new cast");
        begin(recovery, id, profile, 11);
        recovery.intercept(tail - 1, 1, false, () -> callbacks.append('F'), () -> callbacks.append('f'));
        recovery.end();
        recovery.tick(end + 1);
        check(id, callbacks.toString().equals("aBdef"), "owner reset leaked a pending input");
        check(id, !recovery.movementLocked(ACTIVE) && recovery.canFollow(ACTIVE, false),
                "owner reset left action gates closed");
    }

    private static void basicWindows(String hero, JsonObject weapon, FrameProfile profile) {
        for (int period : new int[]{1, 2, 4, 9, 31, 1200}) {
            for (boolean empowered : new boolean[]{false, true}) {
                boolean ranged = weapon.has("mode") && weapon.get("mode").getAsString().equals("ranged");
                var timing = BasicAttackTiming.of(period, ranged, weapon, empowered);
                if (profile == null) {
                    check(hero, timing.equals(BasicAttackTiming.of(period, ranged)), "legacy attack period changed");
                    continue;
                }
                boolean heavy = empowered || profile.feedbackTier().equals("heavy");
                int expectedWindup = Math.min(period, Math.clamp(profile.windupTicks(), heavy ? 4 : 2, heavy ? 5 : 3));
                check(hero, timing.windupTicks() == expectedWindup, "attack contact differs from authored windup");
                check(hero, timing.windupTicks() + timing.recoveryTicks() == period && timing.visualRecoveryTicks() >= 2,
                        "ordinary attack lost its period or recoil");
            }
        }
    }

    private static void windupClock(String id, JsonObject skill, FrameProfile frame) {
        String source = frame.windupSource();
        if (source.equals("cast")) {
            check(id, SkillPresentation.castWindup(skill) == frame.windupTicks(),
                    "server cast gate bypasses the authored windup");
            return;
        }
        check(id, SkillPresentation.castWindup(skill) == 0, "duplicate cast windup");
        int delay = integer(obj(skill, "area"), "delay", 0);
        if (source.equals("channel")) {
            var channel = obj(skill, "channel");
            check(id, !channel.isEmpty(), "missing channel clock");
            boolean startEffect = !obj(skill, "startBuff").isEmpty() || array(skill, "effects").asList().stream()
                    .anyMatch(effect -> bool(effect.getAsJsonObject(), "firstPulse", false));
            int interval = integer(channel, "intervalTicks", 0);
            // A channel's initial gameplay effect may precede its first regular damage pulse.
            int first = interval > 0 ? Math.max(delay, interval) : integer(channel, "durationTicks", 20);
            check(id, frame.windupTicks() == (startEffect ? 0 : first),
                    "channel onset differs from its published windup");
        } else {
            check(id, (source.equals("area") && skill.has("area")) || (source.equals("charge") && skill.has("charge")),
                    "missing area / charge timing owner");
            check(id, frame.windupTicks() == delay, "release fuse differs from its published windup");
        }
    }

    public static void main(String[] args) throws Exception {
        var stream = PageFrameProfileFixture.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json");
        if (stream == null) throw new IllegalStateException("Missing built catalog");
        JsonObject heroes;
        try (var in = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            heroes = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("professions");
        }
        int casts = 0, variants = 0, passives = 0, basics = 0, legacy = 0;
        for (var entry : heroes.entrySet()) {
            String hero = entry.getKey();
            var row = entry.getValue().getAsJsonObject();
            boolean revised = HEROES.contains(hero);
            JsonObject weaponData = row.getAsJsonObject("weapon");
            var weapon = FrameProfile.of(weaponData);
            check(hero, (weapon != null) == revised, "basic attack profile scope");
            basicWindows(hero, weaponData, weapon);
            if (revised) basics++;
            for (var entry2 : row.getAsJsonObject("skills").entrySet()) {
                String id = hero + "/" + entry2.getKey();
                JsonObject skill = entry2.getValue().getAsJsonObject();
                var profile = FrameProfile.of(skill);
                boolean sting = id.equals("bee/sting");
                check(id, (profile != null) == (revised && !sting), "skill profile scope");
                if (!revised) { legacy++; continue; }
                String trigger = skill.get("trigger").getAsString();
                if (!trigger.equals("cast") && !trigger.equals("variant")) { passives++; continue; }
                if (trigger.equals("variant")) variants++; else casts++;
                if (sting) {
                    var presentation = skill.getAsJsonObject("presentation");
                    check(id, presentation.get("castWindup").getAsInt() == 5 && presentation.get("castRecovery").getAsInt() == 13,
                            "protected sting's cue windows differ");
                } else {
                    windupClock(id, skill, profile);
                    recoveryWindows(id, profile);
                }
            }
        }
        check("catalog", basics == 16 && casts == 64 && variants == 5, "unexpected revised roster");
        System.out.printf("PageFrameProfileFixture PASS: %d casts, %d variants, %d triggered rows, "
                        + "%d basics, %d legacy skills, %d assertions%n",
                casts, variants, passives, basics, legacy, assertions);
    }
}
