package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One participant's starting gear, evolved jungle pet and travel boots. All deadlines use the room clock. */
final class StarterGear implements GearEffect {
    private static final String RING = "doran_ring", SHIELD = "doran_shield", SEAL = "dark_seal",
            TEAR = "tear", CULL = "cull", BOOTS = "symbiotic",
            RED = "pet_red", GREEN = "pet_green", BLUE = "pet_blue";
    private int sealStacks, harvested;
    private final Tear tear = new Tear();
    private final Recovery recovery = new Recovery();
    private final List<LivingEntity> burning = new ArrayList<>();
    private long nextBurn;
    private int pulses;
    private long greenReady = -1, greenRenew, blueCampUntil, blueTrailUntil, blueRenew;
    private boolean protectedByPet, inBrush;
    private double greenCapacity;
    private Vec3 previous;
    private double distance;
    private boolean roaming;
    private long travelRenew;

    static final class Tear {
        private int charges = 4, mana;
        private long next = -1, last = -1;
        private String previousSkill = "";
        private boolean hitHero;

        int charges(long now, long interval) {
            if (next >= 0 && now >= next) {
                int gained = (int) Math.min(4 - charges, 1 + (now - next) / interval);
                charges += gained;
                next = charges == 4 ? -1 : next + interval * gained;
            }
            return charges;
        }

        boolean hit(long now, long interval, String skill, boolean hero) {
            if (mana >= 360) return false;
            String id = skill == null ? "" : skill;
            // An area impact costs one charge and earns the hero bonus regardless of target order.
            if (now == last && previousSkill.equals(id)) {
                if (hitHero || !hero) return false;
                hitHero = true;
                mana = Math.min(360, mana + 3);
                return true;
            }
            if (charges(now, interval) == 0) return false;
            if (charges == 4) next = now + interval;
            charges--;
            last = now;
            previousSkill = id;
            hitHero = hero;
            mana = Math.min(360, mana + (hero ? 6 : 3));
            return true;
        }

        int mana() { return mana; }
    }

    /** A subsequent hit replaces the remaining recovery instead of stacking eight-second heals. */
    static final class Recovery {
        private double perSecond;
        private long next;
        private int remaining;

        void start(long now, long second, double fractionMissing, boolean rangedOrArea) {
            perSecond = 5 * Math.clamp(fractionMissing, 0, 1) * (rangedOrArea ? .66 : 1);
            if (remaining == 0) next = now + second;
            remaining = 8;
        }

        double tick(long now, long second) {
            if (remaining == 0 || now < next) return 0;
            int due = (int) Math.min(remaining, 1 + (now - next) / second);
            remaining -= due;
            next += due * second;
            return perSecond * due;
        }
    }

    static boolean laneUnit(String key) {
        return key.startsWith("mobarena.object.unit.FRONT.") || key.startsWith("mobarena.object.unit.BACK.")
                || key.startsWith("mobarena.object.unit.CANNON.") || key.startsWith("mobarena.object.unit.SUPER.");
    }

    // The unit is already detached from MatchUnits when the last-hit callback runs.
    static boolean minion(LivingEntity entity) {
        return MatchUnits.objective(entity) && entity.getCustomName() != null
                && entity.getCustomName().getContents() instanceof TranslatableContents name && laneUnit(name.getKey());
    }

    static boolean area(JsonObject skill) {
        var area = ArenaJson.obj(skill, "area");
        if (area.isEmpty() || ArenaJson.integer(area, "maxTargets", 2) == 1) return false;
        return !ArenaJson.bool(ArenaJson.obj(area, "projectile"), "blockByActors", false);
    }

    static double shell(int level) { return 180 + 120 * (Math.clamp(level, 1, 18) - 1) / 17d; }
    static double burnTick(double maxHealth) { return maxHealth * .01; }
    static double blueSpeed(boolean brush, boolean camp, double trail) {
        return camp ? .45 : brush ? .30 : .30 * Math.clamp(trail, 0, 1);
    }
    static double walked(double prior, double step) {
        return step > 0 && step <= 2 ? Math.min(1500, prior + step) : prior;
    }
    static double steelcaps(double amount, boolean basic, boolean heroAttack) {
        return basic && heroAttack ? amount * .9 : amount;
    }

    int cullGold() {
        if (harvested >= 100) return 0;
        return ++harvested == 100 ? 351 : 1;
    }
    int sealChange(int delta) {
        sealStacks = Math.clamp(sealStacks + delta, 0, 10);
        return sealStacks;
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        if (worn) return;
        switch (id) {
            case SEAL -> sealStacks = 0;
            case SHIELD -> recovery.remaining = 0;
            case TEAR -> {
                tear.mana = 0;
                tear.last = -1; // Rebuying cannot refill charges.
            }
            case RING -> g.bonus(RING, "mana_regen", 0, 0);
            case BOOTS -> {
                distance = 0;
                previous = null;
                roaming = false;
                g.bonus(BOOTS, "move_speed", 0, 0);
            }
            default -> {}
        }
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (g.has(SEAL)) extra.merge("ability_power", sealStacks * 4d, Double::sum);
        if (g.has(TEAR)) extra.merge("mana", (double) tear.mana(), Double::sum);
    }

    @Override public void kill(Gear g, LivingEntity target) {
        if (g.has(CULL) && harvested < 100 && minion(target)) g.gold(cullGold());
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (g.has(SEAL) && sealStacks < 10) {
            sealChange(assist ? 1 : 2);
            g.refresh();
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        if (g.has(SEAL) && sealStacks > 0) {
            sealChange(-5);
            g.refresh();
        }
        recovery.remaining = 0;
        burning.clear();
        pulses = 0;
        protectedByPet = inBrush = roaming = false;
        greenReady = -1;
        blueTrailUntil = blueCampUntil = blueRenew = 0;
        previous = null;
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (h.basic() && !h.siege() && !h.proc() && "physical".equals(h.kind()) && minion(h.target()))
            return amount + doranBonus(g);
        return amount;
    }

    private static int doranBonus(Gear g) { return (g.has(RING) ? 5 : 0) + (g.has(SHIELD) ? 5 : 0); }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        if (!g.has("steelcaps") || h.siege() || h.proc()) return amount;
        return steelcaps(amount, h.basic(), h.source() != null && h.source() != g.p);
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.source() == null || h.source() == g.p || !g.has(SHIELD)) return;
        boolean reduced = g.ranged() || h.periodic() || (h.spell() && h.skill() != null
                && area(ArenaCatalog.snapshot().skill(ArenaServer.heroId(h.source()), h.skill())));
        recovery.start(g.now, g.ticks(1), 1 - g.p.getHealth() / Math.max(1, g.hp()), reduced);
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.siege() || h.proc() || h.target() == null || h.target() == g.p) return;
        if (g.has(RING) && h.hero()) g.bonus(RING, "mana_regen", .5, 10);
        if (g.has(TEAR) && h.spell() && !h.periodic() && tear.hit(g.now, g.ticks(8), h.skill(), h.hero())) g.refresh();
        if (!h.basic()) return;
        if (g.has(CULL)) g.heal(3);
        if (!"physical".equals(h.kind()) && doranBonus(g) > 0 && minion(h.target()))
            g.damage(h.target(), doranBonus(g), "physical");
        if (MatchEconomy.petDone(g.p) && RED.equals(MatchEconomy.pet(g.p)) && g.ready(RED)) {
            g.cd(RED, 10);
            burning.clear();
            burning.addAll(g.enemies(h.target().position(), 3.5));
            if (h.target().isAlive() && !burning.contains(h.target())) burning.add(h.target());
            for (var enemy : burning) g.buff(enemy, "slow", .3, 2);
            pulses = 4;
            nextBurn = g.now + g.ticks(1);
        }
    }

    @Override public void tick(Gear g) {
        if (recovery.remaining > 0) {
            double heal = recovery.tick(g.now, g.ticks(1));
            if (heal > 0) g.heal(heal);
        }
        if (g.has(BOOTS)) travel(g);
        if (!MatchEconomy.petDone(g.p)) return;
        String pet = MatchEconomy.pet(g.p);
        if (RED.equals(pet)) burn(g);
        else if (GREEN.equals(pet)) guard(g);
        else if (BLUE.equals(pet)) sprint(g);
    }

    /** Fired for large monsters only. Passive pet effects remain after the inventory item evolves. */
    void camp(Gear g) {
        if (!MatchEconomy.petDone(g.p)) return;
        String pet = MatchEconomy.pet(g.p);
        if (GREEN.equals(pet)) shield(g);
        if (BLUE.equals(pet)) {
            blueCampUntil = g.now + g.ticks(2);
            blueRenew = blueCampUntil;
            g.bonus(BLUE, "move_speed", blueSpeed(inBrush, true, 0), 2);
        }
    }

    private void burn(Gear g) {
        if (pulses <= 0 || g.now < nextBurn) return;
        nextBurn += g.ticks(1);
        var targets = List.copyOf(burning);
        if (--pulses == 0) burning.clear();
        for (var enemy : targets) {
            if (enemy.isAlive() && enemy.level() == g.p.level())
                g.damage(enemy, burnTick(enemy.getMaxHealth()), "true_periodic");
        }
    }

    private void shield(Gear g) {
        greenReady = g.now + g.ticks(10);
        if (g.shield(g.p, GREEN, shell(g.level()), 3600)) {
            protectedByPet = true;
            greenCapacity = Double.POSITIVE_INFINITY;
            resilience(g);
        }
    }

    private void resilience(Gear g) {
        g.bonus(GREEN, "tenacity", .20, 1.5);
        g.bonus(GREEN, "slow_resist", .20, 1.5);
        greenRenew = g.now + g.ticks(1);
    }

    private void guard(Gear g) {
        if (protectedByPet) {
            for (var layer : ArenaShields.layers(g.p)) {
                if (layer.source != g.p || !GREEN.equals(layer.key)) continue;
                // A partially depleted shield also refills after ten quiet seconds.
                if (layer.amount < greenCapacity) greenReady = g.now + g.ticks(10);
                greenCapacity = layer.amount;
                if (layer.amount < layer.maximum && g.now >= greenReady && !g.inCombat(10)) {
                    shield(g);
                    return;
                }
                if (g.now >= greenRenew) resilience(g);
                return;
            }
            protectedByPet = false;
            resilience(g); // Retain both resistances for 1.5 seconds after the pet's own shield breaks.
            greenReady = g.now + g.ticks(10);
        }
        if (greenReady < 0) greenReady = g.now + g.ticks(10);
        if (g.now >= greenReady && !g.inCombat(10)) shield(g);
    }

    private void sprint(Gear g) {
        boolean brush = g.room.map().brush(g.p.position());
        if (inBrush && !brush) blueTrailUntil = g.now + g.ticks(1.5);
        inBrush = brush;
        if (g.now < blueCampUntil || brush && g.now < blueRenew) return;
        double speed = blueSpeed(brush, false, (double) (blueTrailUntil - g.now) / g.ticks(1.5));
        if (speed > 0 || blueRenew > 0) {
            g.bonus(BLUE, "move_speed", speed, speed > 0 ? .3 : 0);
            blueRenew = brush ? g.now + g.ticks(.2) : speed > 0 ? g.now : 0;
        }
    }

    private void travel(Gear g) {
        var at = g.p.position();
        if (previous != null) distance = walked(distance, at.subtract(previous).horizontalDistance());
        previous = at;
        boolean active = distance >= 1500 && !g.inCombat(5);
        if (active != roaming || active && g.now >= travelRenew) {
            g.bonus(BOOTS, "move_speed", active ? 45d / 340 : 0, active ? 1.25 : 0);
            travelRenew = g.now + g.ticks(1);
        }
        roaming = active;
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has(CULL)) out.addProperty(CULL, harvested == 100 ? "额外奖励已领取" : "补刀 " + harvested + "/100");
        if (g.has(SEAL)) out.addProperty(SEAL, sealStacks + "/10 层 · 法强 +" + sealStacks * 4);
        if (g.has(TEAR)) out.addProperty(TEAR, "法力 +" + tear.mana() + "/360 · 充能 " + tear.charges(g.now, g.ticks(8)) + "/4");
        if (g.has(BOOTS)) out.addProperty(BOOTS, distance < 1500 ? "行进 " + (int) distance + "/1500 格"
                : roaming ? "已升级 · 移速 +45" : "已升级 · 战斗中");
    }
}
