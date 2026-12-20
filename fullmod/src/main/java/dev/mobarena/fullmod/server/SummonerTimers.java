package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Per-account spell clocks, in paused match engine ticks. Substitutions never rewrite the real slot's clock. */
final class SummonerTimers {
    private record Cooldown(long end, int total) {}
    private final Map<String, Cooldown> timers = new HashMap<>();
    private final Set<String> used = new HashSet<>();
    private int charges = SummonerBook.SMITE_CHARGES;
    private int swapped = -1;
    private String temporary;
    private int swaps;
    private long swapAt;

    static int delay(int seconds, double haste) {
        return Math.max(1, EngineClock.secondsToTicks(seconds * 100d / (100 + Math.max(0, haste))));
    }

    static int swapDelay(int swaps) { return Math.max(150, 300 - 25 * Math.min(6, swaps)); }

    void recharge(long now, double haste) {
        while (charges < SummonerBook.SMITE_CHARGES && left("smite", now) == 0) {
            long due = timers.get("smite").end;
            charges++;
            if (charges == SummonerBook.SMITE_CHARGES) timers.remove("smite");
            else start("smite", due, delay(15, haste));
        }
    }

    private void start(String id, long now, int duration) {
        timers.put(id, new Cooldown(now + duration, duration));
    }

    int left(String id, long now) {
        Cooldown cd = timers.get(id);
        return cd == null ? 0 : Math.clamp(cd.end - now, 0, cd.total);
    }

    int total(String id, long now, int seconds, double haste) {
        return left(id, now) > 0 ? timers.get(id).total : delay(seconds, haste);
    }

    int charges() { return charges; }
    int swapped() { return swapped; }

    int swapLeft(int elapsedSeconds, long now) {
        if (swaps == 0) return EngineClock.secondsToTicks(Math.max(0, 360 - elapsedSeconds));
        return Math.clamp(swapAt - now, 0, Integer.MAX_VALUE);
    }

    List<String> choices(List<String> pair) {
        return SummonerBook.IDS.stream().filter(s -> !pair.contains(s) && !used.contains(s)).toList();
    }

    boolean swap(List<String> pair, int index, String id, int elapsedSeconds, long now) {
        if (index < 0 || index >= 2 || swapped >= 0 || swapLeft(elapsedSeconds, now) != 0
                || !choices(pair).contains(id)) return false;
        swapped = index;
        temporary = id;
        used.add(id);
        if (choices(pair).isEmpty()) used.clear();
        swapAt = now + EngineClock.secondsToTicks(swapDelay(++swaps));
        return true;
    }

    String spell(List<String> pair, int index, boolean hexflash, long now) {
        if (index == swapped) return temporary;
        String id = pair.get(index);
        return id.equals("blink") && hexflash && left("blink", now) > 0 ? "hexflash" : id;
    }

    int remaining(String id, long now, long lastCombat) {
        if (id.equals("smite") && charges > 0) return 0;
        int left = left(id, now);
        if (!id.equals("hexflash")) return left;
        int lock = EngineClock.secondsToTicks(10);
        return Math.max(left, Math.clamp(lastCombat + lock - now, 0, lock));
    }

    /** Called exactly once after accepting the spell or beginning its interruptible channel. */
    void cast(int index, String id, int seconds, double haste, long now) {
        boolean smite = "smite".equals(id);
        if (!smite || charges == SummonerBook.SMITE_CHARGES) start(id, now, delay(seconds, haste));
        if (smite) charges--;
        if (swapped == index) {
            swapped = -1;
            temporary = null;
        }
    }
}
