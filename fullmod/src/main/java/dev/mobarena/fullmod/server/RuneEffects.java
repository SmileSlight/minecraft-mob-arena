package dev.mobarena.fullmod.server;

import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatModifier;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.List;

/** One match participant. All timers are on the 20 Hz match clock, including hit throttles.
 * Combat callbacks only record hits. Effects that touch entities are drained on the next match tick.
 */
final class RuneEffects {
    static final SourceKey SOURCE = new SourceKey("match/runes");
    final List<RuneBook.Rune> page;
    final RuneBook.Rune stone;
    private int stacks, expiresAt, readyAt, nextStack, count, comboDeadline;
    private boolean pending;

    RuneEffects(String code) {
        page = RuneBook.chosen(code);
        stone = page.getFirst();
    }

    void hit(int now, boolean attacking, boolean lowVictim) {
        if (now < readyAt) return;
        if (attacking) {
            switch (stone.id()) {
                case "flurry" -> stack(now, 8, 5, 80);
                case "spark" -> stack(now, 10, 4, 100);
                case "echo" -> {
                    if (now >= comboDeadline) {
                        count = 0;
                        comboDeadline = now + 80;
                    }
                    if (++count == 3) {
                        count = 0;
                        trigger(now, 40, 160);
                    }
                }
                case "rift" -> trigger(now, 60, 200);
                case "pursuit" -> { if (lowVictim) trigger(now, 60, 160); }
                case "tide" -> trigger(now, 80, 200);
            }
        } else {
            switch (stone.id()) {
                case "bastion" -> trigger(now, 80, 240);
                case "renewal" -> { if (lowVictim) trigger(now, 100, 360); }
                case "resonance" -> trigger(now, 60, 240);
            }
        }
    }

    private void stack(int now, int delay, int maximum, int duration) {
        if (now < nextStack) return;
        nextStack = now + delay;
        int previous = stacks;
        stacks = Math.min(maximum, (now >= expiresAt ? 0 : stacks) + 1);
        pending |= previous != stacks;
        expiresAt = now + duration;
    }

    private void trigger(int now, int duration, int cooldown) {
        readyAt = now + cooldown;
        expiresAt = now + duration;
        stacks = 1;
        pending = true;
    }

    boolean canHeal(int now) {
        return stone.id().equals("shower") && now >= readyAt;
    }

    void healed(int now) { readyAt = now + 200; }

    boolean consume() {
        boolean result = pending;
        pending = false;
        return result;
    }

    int remaining(int now) { return Math.max(0, expiresAt - now); }
    int layers(int now) { return remaining(now) > 0 ? stacks : 0; }

    boolean expire(int now) {
        if (stacks == 0 || now < expiresAt) return false;
        pending = false;
        stacks = 0;
        return true;
    }

    void died() {
        pending = false;
        expiresAt = nextStack = stacks = comboDeadline = count = 0;
        // The original cooldown keeps running through death.
    }

    void apply(StatBlock stats, int now) {
        for (var rune : page) {
            rune.stats().forEach((stat, amount) -> add(stats, rune.id(), stat, amount));
        }
        if (layers(now) == 0) return;
        switch (stone.id()) {
            case "flurry" -> add(stats, stone.id(), "attack_speed", .04 * stacks);
            case "echo" -> add(stats, stone.id(), "move_speed", .12);
            case "rift" -> {
                add(stats, stone.id(), "armor_penetration", 12);
                add(stats, stone.id(), "magic_penetration", 12);
            }
            case "pursuit" -> {
                add(stats, stone.id(), "attack_damage", 12);
                add(stats, stone.id(), "move_speed", .16);
            }
            case "spark" -> add(stats, stone.id(), "ability_power", 6 * stacks);
            case "tide" -> add(stats, stone.id(), "ability_haste", 20);
            case "bastion" -> {
                add(stats, stone.id(), "armor", 18);
                add(stats, stone.id(), "magic_resist", 18);
            }
            case "renewal" -> add(stats, stone.id(), "tenacity", .2);
        }
    }

    private static void add(StatBlock stats, String id, String stat, double value) {
        var operation = stat.equals("attack_speed") || stat.equals("move_speed")
                ? StatModifier.Operation.ADD_PERCENT : StatModifier.Operation.FLAT;
        stats.put(new StatModifier(new SourceKey(SOURCE.value() + "/" + id), new StatKey(stat), operation, value));
    }
}
