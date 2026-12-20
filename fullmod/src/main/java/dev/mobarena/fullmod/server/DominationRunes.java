package dev.mobarena.fullmod.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Each seat owns its combo windows, souls, vision stacks and unique kills for one match. */
final class DominationRunes implements GearEffect {
    private static final String ELECTROCUTE = "electrocute", HARVEST = "harvest", HAIL = "hail";
    private static final String CHEAP = "cheap_shot", TASTE = "taste", SUDDEN = "sudden";
    private static final Set<String> IMPAIRED = Set.of("slow", "grounded", "root", "tether", "stun",
            "airborne", "grab", "suppression", "charm", "fear", "taunt", "sleep");
    private final Combo combo = new Combo();
    private final Hail hail = new Hail();
    private final Harvest harvest = new Harvest();
    private final Hunters hunters = new Hunters();
    private int eyes;
    private long suddenUntil;
    private boolean roaming, harvestReadyShown;

    /** Sliding three-hit window per enemy. Inputs already represent independent casts or attacks. */
    static final class Combo {
        private record Pair(long first, long second) {}
        private final Map<UUID, Pair> hits = new HashMap<>();

        int add(UUID victim, long now, long window) {
            var old = hits.get(victim);
            if (old == null || now - old.second > window) {
                hits.put(victim, new Pair(-1, now));
                return 1;
            }
            if (old.first >= 0 && now - old.first <= window) {
                hits.clear();
                return 3;
            }
            hits.put(victim, new Pair(old.second, now));
            return 2;
        }

        void forget(UUID victim) { hits.remove(victim); }
        void clear() { hits.clear(); }
    }

    /** The opener itself receives the bonus. A missed or cancelled launch still spends that swing. */
    static final class Hail {
        private int swings;
        private long lastSwing = -1;

        void expire(long now, long gap) {
            if (swings > 0 && now - lastSwing > gap) swings = 0;
        }

        int attack(long now, long lastCombat, long gap, long cooldown) {
            expire(now, gap);
            if (swings == 0 && lastSwing >= 0 && now - Math.max(lastSwing, lastCombat) < cooldown) return 0;
            lastSwing = now;
            if (++swings < 3) return swings;
            swings = 0;
            return 3;
        }

        void stop() { swings = 0; }
    }

    static final class Harvest {
        private int souls;
        private long readyAt;

        boolean available(long now, double health, double max) {
            return now >= readyAt && health > 0 && health < max * .5;
        }

        double consume(long now, long cooldown, double scaling) {
            readyAt = now + cooldown;
            return 20 + 9d * souls++ + scaling;
        }

        boolean takedown(long now, long refund) {
            if (readyAt <= now + refund) return false;
            readyAt = now + refund;
            return true;
        }
    }

    static final class Hunters {
        private final Set<UUID> opponents = new HashSet<>();

        int distinct() { return opponents.size(); }
        int acquire(UUID victim) {
            return distinct() < 5 && opponents.add(victim) ? distinct() : 0;
        }
    }

    static double ratio(double bonusAd, double ap) {
        return .10 * Math.max(0, bonusAd) + .05 * Math.max(0, ap);
    }

    static int visionForce(int stacks) { return 2 * Math.clamp(stacks, 0, 10) + (stacks >= 10 ? 10 : 0); }
    static int treasure(int distinct) { return distinct > 0 && distinct <= 5 ? 30 + 20 * distinct : 0; }
    static int ultimateHaste(int distinct) { return 6 + 5 * Math.clamp(distinct, 0, 5); }
    static double attackSpeed(boolean ranged) { return ranged ? .80 : 1.10; }

    private static double scaling(Gear g) { return ratio(g.bonus("attack_damage"), g.ap()); }

    // The attack clock is fixed at draw time, before any damage callbacks. Do not speed up
    // attacks on lane units, wards or towers. Free-aim shots check the first visible contact.
    static double hailBonus(ServerPlayer owner, LivingEntity target, Vec3 direction) {
        Gear g = SeasonGear.get(owner);
        if (g == null || !g.runes.has(HAIL)) return 0;
        if (target == null) target = firstContact(g, direction);
        if (!(target instanceof ServerPlayer enemy) || g.room.side(enemy) != 1 - g.room.side(owner)) return 0;
        var state = g.effect(DominationRunes.class);
        int count = state.hail.attack(g.now, g.lastCombat, g.ticks(3), g.ticks(10));
        if (count == 0) return 0;
        if (count == 1) burst(g, owner, ParticleTypes.CRIT);
        if (count == 3) g.runes.clear(HAIL);
        else g.runes.display(g, HAIL, 3 - count, 3);
        return attackSpeed(g.ranged());
    }

    private static LivingEntity firstContact(Gear g, Vec3 direction) {
        ServerPlayer owner = g.p;
        var forced = ArenaStatuses.forcedTarget(owner);
        if (forced != null && ServerAutoTarget.selectableForBasic(owner, forced)) return forced;
        if (direction == null) direction = ServerAimIntent.direction(owner);
        var heading = ArenaGeometry.basicHeading(owner, direction == null ? owner.getLookAngle() : direction.normalize());
        double range = Math.clamp(g.stat("attack_range"), .1, 64);
        Vec3 from = owner.getEyePosition().add(0, -.18, 0);
        Vec3 to = from.add(heading.scale(ArenaGeometry.basicTravel(owner, range)));
        LivingEntity nearest = null;
        double first = Double.POSITIVE_INFINITY;
        var box = ArenaGeometry.searchBox(owner, from, to, .34);
        for (var target : owner.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != owner)) {
            double contact = ArenaGeometry.contactFraction(owner, target, from, to, .34, false);
            if (contact < first && ArenaGeometry.basicInRange(owner, target, range)
                    && ServerAutoTarget.selectableForBasic(owner, target)) {
                nearest = target;
                first = contact;
            }
        }
        return nearest;
    }

    void dash(Gear g) {
        if (g.runes.has(SUDDEN)) suddenUntil = g.now + g.ticks(4);
    }

    private static void burst(Gear g, ServerPlayer target, SimpleParticleType type) {
        Vec3 at = target.getBoundingBox().getCenter();
        for (var viewer : g.room.humans()) {
            if (viewer.distanceToSqr(at) > 32 * 32 || !MatchVision.allowEffect(viewer, target.getId(), at)) continue;
            g.room.level().sendParticles(viewer, type, false, false, at.x, at.y, at.z, 6, .25, .35, .25, .035);
        }
    }

    @Override public void tick(Gear g) {
        if (g.runes.has(HAIL)) hail.expire(g.now, g.ticks(3));
        if (harvest.souls > 0 && !harvestReadyShown && g.now >= harvest.readyAt) {
            g.runes.display(g, HARVEST, harvest.souls, 0);
            harvestReadyShown = true;
        }
        if (g.runes.has("relentless") && hunters.distinct() > 0) {
            boolean active = !g.inCombat(5);
            if (active != roaming) {
                roaming = active;
                g.refresh();
            }
        }
    }

    private static boolean alive(ServerPlayer target) {
        return target.isAlive() && !target.isRemoved() && !target.isSpectator() && !MatchParticipant.waiting(target);
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.proc() || !(h.target() instanceof ServerPlayer enemy)
                || g.room.side(enemy) != 1 - g.room.side(g.p)) return;
        if (g.runes.has(TASTE) && g.ready(TASTE)) {
            g.cd(TASTE, 20);
            g.heal(RuneEffects.scale(g, 16, 40) + scaling(g));
        }
        if (!alive(enemy)) return;
        if (g.runes.has(ELECTROCUTE) && g.ready(ELECTROCUTE)
                && (h.basic() && !h.periodic() || h.spell()) && g.runes.independent(g, h)) {
            int hits = combo.add(enemy.getUUID(), g.now, g.ticks(3));
            if (hits < 3) g.runes.display(g, ELECTROCUTE, hits, 3);
            else {
                g.runes.clear(ELECTROCUTE);
                g.cd(ELECTROCUTE, 20);
                if (g.runes.adaptive(g, enemy, RuneEffects.scale(g, 50, 190) + scaling(g)))
                    burst(g, enemy, ParticleTypes.ELECTRIC_SPARK);
            }
        } else if (g.runes.has(HARVEST) && harvest.available(g.now, enemy.getHealth(), enemy.getMaxHealth())) {
            // Arm before damage so a takedown caused by this proc shortens the new cooldown.
            double damage = harvest.consume(g.now, g.ticks(35), scaling(g));
            harvestReadyShown = false;
            g.runes.display(g, HARVEST, harvest.souls, 35);
            if (g.runes.adaptive(g, enemy, damage)) burst(g, enemy, ParticleTypes.SOUL);
        }
        if (!alive(enemy)) return;
        if (g.runes.has(CHEAP) && g.ready(CHEAP) && IMPAIRED.stream().anyMatch(key -> ArenaStatuses.has(enemy, key))) {
            g.cd(CHEAP, 4);
            g.damage(enemy, RuneEffects.scale(g, 10, 45), "true");
        }
        if (g.runes.has(SUDDEN)) {
            g.runes.tick(g); // Account for a stealth exit between room ticks.
            // Melee attacks can remove concealment immediately after their damage resolves.
            if (h.basic() && (ArenaStatuses.has(g.p, "invisible") || ArenaStatuses.has(g.p, "camouflage"))) dash(g);
            if (g.now < suddenUntil && g.ready(SUDDEN)) {
                suddenUntil = 0;
                g.cd(SUDDEN, 10);
                g.damage(enemy, RuneEffects.scale(g, 20, 80), "true");
            }
        }
    }

    private void collect(Gear g) {
        if (eyes == 10) return;
        eyes++;
        g.refresh();
    }

    void ward(Gear g, boolean cleared) {
        if (g.runes.has(cleared ? "zombie_ward" : "ghost_poro")) collect(g);
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        combo.forget(victim.getUUID());
        if (g.runes.has(HARVEST) && harvest.takedown(g.now, g.ticks(1.5))) {
            g.runes.display(g, HARVEST, harvest.souls, 1.5);
        }
        if (g.runes.has("eyeball")) collect(g);
        if (!g.runes.has("treasure") && !g.runes.has("relentless") && !g.runes.has("ultimate_hunter")) return;
        int distinct = hunters.acquire(victim.getUUID());
        if (distinct == 0) return;
        if (g.runes.has("treasure")) g.room.reward(g.p, treasure(distinct), 0);
        else g.refresh();
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (eyes > 0) g.runes.adaptive(g, extra, visionForce(eyes));
        if (g.runes.has("ultimate_hunter"))
            extra.merge("ultimate_haste", (double) ultimateHaste(hunters.distinct()), Double::sum);
        if (g.runes.has("relentless") && hunters.distinct() > 0 && !g.inCombat(5))
            extra.merge("flat_move_speed", 8d * hunters.distinct(), Double::sum);
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        combo.clear();
        hail.stop();
        suddenUntil = 0;
        roaming = false;
        g.runes.clear(HAIL);
        g.runes.clear(ELECTROCUTE);
    }
}
