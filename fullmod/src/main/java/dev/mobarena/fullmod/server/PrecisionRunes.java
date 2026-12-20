package dev.mobarena.fullmod.server;

import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One participant's Precision page. Temporary effects follow the paused combat clock. */
final class PrecisionRunes implements GearEffect {
    private static final String PTA = "pta", TEMPO = "tempo", FLEET = "fleet", CONQUEROR = "conqueror";
    private final Pressure pressure = new Pressure();
    private final Momentum momentum = new Momentum();
    private int legendPoints;
    private Vec3 previous;
    private double charge;

    /** Switching basic-attack targets discards the old mark. Further hits cannot trigger it twice. */
    static final class Pressure {
        private UUID victim;
        private int count;
        private long until;

        boolean marked(UUID id) { return id.equals(victim); }

        boolean active(UUID id, long now) {
            return count == 3 && now < until && marked(id);
        }

        boolean basic(UUID id, long now, long duration) {
            if (!id.equals(victim) || now >= until) count = 0;
            victim = id;
            until = now + duration;
            if (count == 3) return false;
            count++;
            return count == 3;
        }

        boolean extend(UUID id, long now, long duration) {
            if (!active(id, now)) return false;
            until = now + duration;
            return true;
        }

        int stacks(long now) { return now < until ? count : 0; }
        void clear() { count = 0; until = 0; victim = null; }
    }

    /** Lethal Tempo and Conqueror are mutually exclusive. Only a hit *after* reaching cap is empowered. */
    static final class Momentum {
        private int count;
        private long until;

        int stacks(long now) { return now < until ? count : 0; }

        boolean gain(long now, long duration, int added, int cap) {
            int before = stacks(now);
            count = Math.min(cap, before + added);
            until = now + duration;
            return before == cap;
        }

        boolean expired(long now) {
            if (count == 0 || now < until) return false;
            clear();
            return true;
        }

        void clear() { count = 0; until = 0; }
    }

    @Override public void tick(Gear g) {
        if (momentum.expired(g.now)) g.refresh();
        if (!g.runes.has(FLEET)) return;
        Vec3 at = g.p.position();
        if (previous != null && charge < 100)
            energize(g, at.subtract(previous).horizontalDistance(), false);
        previous = at;
    }

    private void energize(Gear g, double distance, boolean attack) {
        int old = (int) charge;
        charge = MarksmanGear.energized(charge, distance, attack);
        if ((int) charge != old) g.runes.display(g, FLEET, (int) charge, 0);
    }

    static double fleetHeal(double base, double bonusAd, double ap, boolean rangedMinion) {
        return (base + .10 * Math.max(0, bonusAd) + .05 * Math.max(0, ap)) * (rangedMinion ? .1 : 1);
    }

    private void fleet(Gear g, LivingEntity target) {
        if (charge < 100) {
            energize(g, 0, true);
            return;
        }
        charge = 0;
        g.runes.clear(FLEET);
        boolean reduced = g.ranged() && StarterGear.minion(target);
        g.heal(fleetHeal(RuneEffects.scale(g, 10, 130), g.bonus("attack_damage"), g.ap(), reduced));
        g.bonus(FLEET, "move_speed", .15, 1);
    }

    static double tempoDamage(double base, double attackSpeed, double naturalSpeed) {
        // Each 1% bonus attack speed raises the on-hit damage by 1%.
        return base * (naturalSpeed > 0 ? Math.max(1, attackSpeed / naturalSpeed) : 1);
    }

    static double finisher(boolean coup, boolean cut, boolean stand, double targetHealth, double selfHealth) {
        if (coup && targetHealth < .4 || cut && targetHealth > .6) return 1.08;
        if (stand && selfHealth < .6) return 1.05 + .06 * Math.clamp((.6 - selfHealth) / .3, 0, 1);
        return 1;
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (!h.hero()) return amount;
        if (pressure.active(h.target().getUUID(), g.now)) amount *= 1.08;
        return amount * finisher(g.runes.has("coup"), g.runes.has("cut_down"), g.runes.has("last_stand"),
                h.target().getHealth() / (double) h.target().getMaxHealth(), g.p.getHealth() / g.hp());
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (dealt > 0 && h.source() != null && pressure.extend(h.source().getUUID(), g.now, g.ticks(6)))
            g.runes.display(g, PTA, 3, 6);
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.proc()) return;
        boolean basic = h.basic() && !h.periodic();
        if (basic && g.runes.has(FLEET) && !h.siege()) fleet(g, h.target());
        if (basic && !h.hero() && g.runes.has(PTA)) clearMark(g);
        if (!h.hero()) return;
        if (g.runes.has("presence") && g.ready("presence") && presence(g, false)) g.cd("presence", 8);
        if (g.runes.has(PTA)) {
            UUID target = h.target().getUUID();
            if (MatchParticipant.waiting((ServerPlayer) h.target())) {
                if (basic || pressure.marked(target)) clearMark(g);
            } else if (basic) {
                boolean proc = pressure.basic(target, g.now, g.ticks(6));
                g.runes.display(g, PTA, pressure.stacks(g.now), 6);
                if (proc) g.runes.adaptive(g, h.target(), RuneEffects.scale(g, 40, 160));
            } else if (pressure.extend(target, g.now, g.ticks(6))) {
                g.runes.display(g, PTA, 3, 6);
            }
        } else if (g.runes.has(TEMPO) && basic) {
            boolean proc = momentum.gain(g.now, g.ticks(6), 1, 6);
            if (!proc) g.refresh();
            g.runes.display(g, TEMPO, momentum.stacks(g.now), 6);
            if (proc) {
                double base = g.ranged() ? RuneEffects.scale(g, 9, 24) : RuneEffects.scale(g, 10, 30);
                g.runes.adaptive(g, h.target(), tempoDamage(base, g.stat("attack_speed"), g.base("attack_speed")));
            }
        } else if (g.runes.has(CONQUEROR)) {
            if (momentum.stacks(g.now) == 12) g.heal(dealt * (g.ranged() ? .05 : .08));
            if (basic || h.spell() && g.runes.firstContact(g, h)) {
                boolean full = momentum.gain(g.now, g.ticks(5), basic && g.ranged() ? 1 : 2, 12);
                if (!full) g.refresh();
                g.runes.display(g, CONQUEROR, momentum.stacks(g.now), 5);
            }
        }
    }

    private void clearMark(Gear g) {
        pressure.clear();
        g.runes.clear(PTA);
    }

    static double restore(String resource, double max, double mana, boolean ranged, boolean takedown) {
        if (!resource.equals("mana") && !resource.equals("energy")) return 0;
        if (takedown) return max * .15;
        return resource.equals("energy") ? 6 : mana * (ranged ? .8 : 1);
    }

    private static boolean presence(Gear g, boolean takedown) {
        var combat = ArenaServer.combat(g.p);
        if (combat == null) return false;
        String resource = ArenaJson.str(ArenaJson.obj(combat.hero, "resource"), "type", "");
        double amount = restore(resource, combat.maximumResource(), RuneEffects.scale(g, 6, 50), g.ranged(), takedown);
        if (amount <= 0) return false;
        combat.resource(amount);
        return true;
    }

    // The room detaches a defeated unit before dispatching kill credit, but its type key survives.
    private static String unitKey(LivingEntity target) {
        var name = target.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents text ? text.getKey() : "";
    }

    static int points(String key) {
        if (StarterGear.laneUnit(key)) return 4;
        if (!key.startsWith("mobarena.object.unit.")) return 0;
        String kind = key.substring("mobarena.object.unit.".length());
        int suffix = kind.indexOf('.');
        if (suffix < 1) return 0;
        return switch (kind.substring(0, suffix)) {
            case "BARON", "DRAGON", "HERALD" -> 100;
            case "BLUE", "RED", "WOLVES", "RAPTORS", "KRUGS", "GROMP", "SCUTTLE" -> 25;
            default -> 0;
        };
    }

    private void legend(Gear g, int points) {
        if (points <= 0 || !g.runes.has("alacrity") && !g.runes.has("bloodline") && !g.runes.has("legend_haste")) return;
        int before = legendPoints / 100;
        legendPoints = Math.min(g.runes.has("bloodline") ? 1500 : 1000, legendPoints + points);
        if (before != legendPoints / 100) g.refresh();
    }

    @Override public void kill(Gear g, LivingEntity target) {
        if (g.runes.has("absorb")) g.heal(RuneEffects.scale(g, 1, 23));
        legend(g, points(unitKey(target)));
    }

    static double triumph(double health, double max) {
        return .05 * Math.max(0, max - health) + .025 * max;
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (pressure.marked(victim.getUUID())) clearMark(g);
        legend(g, 100);
        if (!assist && g.runes.has("absorb")) g.heal(RuneEffects.scale(g, 1, 23));
        if (g.runes.has("presence")) presence(g, true);
    }

    static void legendStats(Map<String, Double> extra, int points, boolean alacrity, boolean bloodline, boolean haste) {
        int stacks = Math.clamp(points / 100, 0, 15);
        if (alacrity) extra.merge("attack_speed", .03 + .015 * Math.min(10, stacks), Double::sum);
        if (bloodline) {
            extra.merge("life_steal", .0035 * stacks, Double::sum);
            if (stacks == 15) extra.merge("health", 85d, Double::sum);
        }
        if (haste) extra.merge("basic_haste", 1.5 * Math.min(10, stacks), Double::sum);
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        legendStats(extra, legendPoints, g.runes.has("alacrity"), g.runes.has("bloodline"), g.runes.has("legend_haste"));
        int stacks = momentum.stacks(g.now);
        if (stacks <= 0) return;
        if (g.runes.has(TEMPO)) extra.merge("attack_speed", stacks * (g.ranged() ? .04 : .05), Double::sum);
        if (g.runes.has(CONQUEROR)) g.runes.adaptive(g, extra, stacks * RuneEffects.scale(g, 1.8, 4));
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        pressure.clear();
        momentum.clear();
        charge = 0;
        previous = null;
        if (g.runes.has(FLEET)) {
            g.runes.clear(FLEET);
            g.bonus(FLEET, "move_speed", 0, 0);
        }
        g.refresh();
    }
}
