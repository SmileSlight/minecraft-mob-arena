package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One player's spell items, scoped to one match. All timestamps use the paused room clock. */
final class MageGear implements GearEffect {
    private static final double SPLASH = 4.5;
    private static final double ROCKET_RANGE = 6;
    private static final int ROCKETS = 7;

    /** Each target has an independent rolling window. Coalesce multiple impacts on the same tick. */
    static final class StormWindow {
        private record Hit(long time, double amount) {}
        private final ArrayDeque<Hit> hits = new ArrayDeque<>();
        private double total;

        boolean record(long now, long duration, double amount, double hp) {
            while (!hits.isEmpty() && now - hits.getFirst().time > duration) total -= hits.removeFirst().amount;
            if (hits.isEmpty()) total = 0;
            total += amount;
            if (!hits.isEmpty() && hits.getLast().time == now) amount += hits.removeLast().amount;
            hits.addLast(new Hit(now, amount));
            return total >= hp * .25;
        }

        boolean expired(long now, long duration) {
            return hits.isEmpty() || now - hits.getLast().time > duration;
        }
    }

    /** Refreshing the burn extends its lifetime without restarting or stacking its half-second pulses. */
    static final class Burn {
        private long next, until;
        void refresh(long now, long step) {
            if (next == 0 || now > until && next > until) next = now + step;
            until = now + 6 * step;
        }
        int pulses(long now, long step) {
            if (next > now || next > until) return 0;
            int n = 1 + (int)((Math.min(until, now) - next) / step);
            next += n * step;
            return n;
        }
        boolean expired(long now) { return now >= until; }
    }

    static final class Growth {
        private long purchased = -1;
        private int stacks;
        private boolean awarded;
        void equip(boolean worn, long now) {
            purchased = worn ? now : -1;
            stacks = 0;
        }
        boolean update(long now, long minute) {
            int value = purchased < 0 ? 0 : Math.clamp((now - purchased) / minute, 0, 10);
            if (stacks == value) return false;
            stacks = value;
            return true;
        }
        int stacks() { return stacks; }
        boolean claimLevel() {
            if (awarded || stacks < 10) return false;
            awarded = true;
            return true;
        }
    }

    private record Storm(ServerPlayer target, long detonation, double amount) {}
    private final Growth growth = new Growth();
    private final Map<LivingEntity, Burn> burns = new LinkedHashMap<>();
    private final Map<ServerPlayer, StormWindow> windows = new LinkedHashMap<>();
    private final Map<ServerPlayer, Long> revealed = new LinkedHashMap<>();
    private Storm storm;
    private int torched;
    private long fightingSince = -1;
    private boolean lichReady;

    @Override public void equip(Gear g, String id, boolean worn) {
        switch (id) {
            case "roa" -> growth.equip(worn, g.now);
            case "lich_bane" -> lichReady = false;
            case "rocketbelt" -> clearRockets();
            case "stormsurge" -> { storm = null; windows.clear(); }
            case "horizon" -> revealed.clear();
            case "liandry", "blackfire" -> {
                burns.clear();
                updateTorch(g);
            }
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        fightingSince = -1;
        clearRockets();
        lichReady = false;
        storm = null;
        windows.clear();
        burns.clear();
        revealed.clear();
        updateTorch(g);
    }

    @Override public void tick(Gear g) {
        if (g.has("roa") && growth.update(g.now, g.ticks(60))) {
            g.refresh();
            if (growth.claimLevel()) {
                HeroProfile profile = HeroProfile.get(g.p);
                if (profile.need() > 0) ArenaServer.gain(g.p, Math.max(1, profile.need() - profile.xp()));
            }
        }
        if (!g.has("liandry") && !g.has("riftmaker") || !g.inCombat(4)) fightingSince = -1;
        else if (fightingSince < 0) fightingSince = g.now;
        if (!revealed.isEmpty()) revealed.entrySet().removeIf(e -> e.getValue() <= g.now || !valid(g, e.getKey()));
        if (!windows.isEmpty()) windows.entrySet().removeIf(e -> e.getValue().expired(g.now, g.ticks(2.5)) || !valid(g, e.getKey()));
        if (storm != null) {
            ServerPlayer victim = storm.target;
            if (victim.isRemoved() || victim.level() != g.p.level() || g.room.side(victim) < 0) storm = null;
            else if (!victim.isAlive() || MatchParticipant.waiting(victim)) detonate(g, true);
            else if (g.now >= storm.detonation) detonate(g, false);
        }
        if (!burns.isEmpty()) burnTick(g);
        if (rocketOrigin != null) rocketTick(g);
    }

    private static boolean valid(Gear g, LivingEntity target) {
        return !target.isRemoved() && target.isAlive() && target.level() == g.p.level() && !target.isSpectator()
                && (!(target instanceof ServerPlayer p) || g.room.side(p) >= 0 && g.room.side(p) != g.room.side(g.p)
                && !MatchParticipant.waiting(p));
    }

    private int fightSeconds(Gear g) {
        return fightingSince < 0 || !g.inCombat(4) ? 0 : Math.clamp((g.now - fightingSince) / g.ticks(1), 0, 4);
    }

    static double ramp(int seconds, boolean liandry, boolean riftmaker) {
        return 1 + .02 * ((liandry ? Math.min(3, seconds) : 0) + (riftmaker ? Math.min(4, seconds) : 0));
    }

    static double shadow(String kind, double health, double max) {
        return ("magic".equals(kind) || "true".equals(kind)) && health < max * .40 ? 1.2 : 1;
    }

    private boolean focus(Gear g, GearHit h) {
        if (h.proc() || !h.hero() || !h.spell() || h.skill() == null || ArenaGeometry.centerDistanceSqr(g.p, h.target()) < 36)
            return false;
        var definition = ArenaCatalog.snapshot().skill(ArenaServer.heroId(g.p), h.skill());
        return definition != null && !TargetCastRules.pointTarget(definition);
    }

    void vision(Gear g, MatchSightField field) {
        for (var e : revealed.entrySet()) if (e.getValue() > g.now && valid(g, e.getKey()))
            field.add(e.getKey().position(), 4);
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (h.siege()) return amount;
        if (g.has("shadowflame")) amount *= shadow(h.kind(), h.target().getHealth(), h.target().getMaxHealth());
        if (g.has("horizon") && h.target() instanceof ServerPlayer hero
                && (revealed.getOrDefault(hero, 0L) > g.now || focus(g, h))) amount *= 1.10;
        boolean mask = g.has("liandry"), rift = g.has("riftmaker");
        return mask || rift ? amount * ramp(fightSeconds(g), mask, rift) : amount;
    }

    @Override public void cast(Gear g, String skill, int slot) {
        if (g.has("lich_bane") && g.ready("lich_bane")) lichReady = true;
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (!(dealt > 0) || h.siege()) return;
        LivingEntity target = h.target();
        if (h.hero() && fightingSince < 0 && (g.has("liandry") || g.has("riftmaker"))) fightingSince = g.now;
        boolean living = valid(g, target);
        if (g.has("riftmaker") && fightSeconds(g) >= 4) g.heal(dealt * (g.ranged() ? .06 : .10));
        if (living && g.has("morello") && "magic".equals(h.kind())) g.buff(target, "grievous", .40, 3);
        if (h.hero() && g.has("stormsurge") && g.ready("stormsurge")) accumulate(g, (ServerPlayer)target, dealt);
        if (h.proc()) return;
        if (h.basic() && lichReady && g.has("lich_bane") && g.ready("lich_bane")) {
            lichReady = false;
            g.cd("lich_bane", 1.5);
            if (living) magic(g, target, lich(g.base("attack_damage"), g.ap()), false);
        }
        if (!h.spell()) return;
        if (g.has("cosmic") && h.hero()) g.bonus("cosmic", "move_speed", 20d / 340, 4);
        if (living) {
            if (g.has("horizon") && focus(g, h)) revealed.put((ServerPlayer)target, g.now + g.ticks(6));
            if (g.has("rylai")) g.buff(target, "slow", .30, 1);
            if (g.has("liandry") || g.has("blackfire")) {
                burns.computeIfAbsent(target, ignored -> new Burn()).refresh(g.now, g.ticks(.5));
                updateTorch(g);
            }
        }
        if (g.has("luden") && g.ready("luden")) barrage(g, target);
    }

    static double lich(double baseAttack, double ap) { return .75 * baseAttack + .4 * ap; }

    /** Fire one full missile at each nearby unit, then return spare missiles to the primary victim. */
    static double barrageDamage(double ap, int missiles) {
        return missiles < 1 ? 0 : (75 + .05 * ap) * (1 + (missiles - 1) * .5);
    }

    private void barrage(Gear g, LivingEntity primary) {
        g.cd("luden", 12);
        var targets = new ArrayList<LivingEntity>(6);
        if (valid(g, primary)) targets.add(primary);
        Vec3 center = primary.position();
        g.enemies(center, SPLASH).stream().filter(e -> e != primary && valid(g, e))
                .filter(e -> CombatVision.entity(g.p, e) && ArenaFields.sight(g.p, primary.getEyePosition(), e.getEyePosition()))
                .sorted(Comparator.comparingDouble((LivingEntity e) -> e.position().distanceToSqr(center))
                        .thenComparingInt(LivingEntity::getId))
                .limit(6 - targets.size()).forEach(targets::add);
        double ap = g.ap();
        for (int i = 0; i < targets.size(); i++) {
            LivingEntity target = targets.get(i);
            if (magic(g, target, barrageDamage(ap, i == 0 ? 7 - targets.size() : 1), false))
                burst(g, target, ParticleTypes.ELECTRIC_SPARK);
        }
    }

    static double burnPulse(boolean liandry, boolean torch, double maxHealth, double ap) {
        return (liandry ? .01 * maxHealth : 0) + (torch ? 10 + .01 * ap : 0);
    }

    private void burnTick(Gear g) {
        long step = g.ticks(.5);
        // Damage may synchronously kill this unit and invoke takedown. Never retain live map iterators over damage.
        for (LivingEntity target : List.copyOf(burns.keySet())) {
            Burn burn = burns.get(target);
            if (burn == null) continue;
            int n = burn.pulses(g.now, step);
            while (n-- > 0 && valid(g, target)) {
                double amount = burnPulse(g.has("liandry"), g.has("blackfire"), target.getMaxHealth(), g.ap());
                magic(g, target, amount, true);
            }
            if (burn.expired(g.now) || !valid(g, target)) burns.remove(target);
        }
        updateTorch(g);
    }

    private void updateTorch(Gear g) {
        int count = 0;
        if (g.has("blackfire")) for (LivingEntity e : burns.keySet()) if (e instanceof ServerPlayer) count++;
        if (count == torched) return;
        torched = count;
        g.refresh();
    }

    private void accumulate(Gear g, ServerPlayer target, double dealt) {
        StormWindow w = windows.computeIfAbsent(target, ignored -> new StormWindow());
        if (!w.record(g.now, g.ticks(2.5), dealt, target.getMaxHealth())) return;
        windows.clear();
        g.cd("stormsurge", 30);
        storm = new Storm(target, g.now + g.ticks(2), 125 + .10 * g.ap());
        if (MatchParticipant.waiting(target) || !target.isAlive()) detonate(g, true);
        else burst(g, target, ParticleTypes.ENCHANT);
    }

    private void detonate(Gear g, boolean early) {
        Storm strike = storm;
        storm = null;
        if (!early) {
            if (valid(g, strike.target) && magic(g, strike.target, strike.amount, false))
                burst(g, strike.target, ParticleTypes.ELECTRIC_SPARK);
            return;
        }
        g.gold(30);
        for (LivingEntity other : g.enemies(strike.target.position(), SPLASH))
            if (other != strike.target && valid(g, other) && magic(g, other, strike.amount, false))
                burst(g, other, ParticleTypes.ELECTRIC_SPARK);
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (storm != null && storm.target == victim) detonate(g, true);
        revealed.remove(victim);
        if (burns.remove(victim) != null) updateTorch(g);
    }

    @Override public void kill(Gear g, LivingEntity victim) {
        burns.remove(victim);
    }

    static double lifeline(double health, double maximum, double damage, double currentMana) {
        return damage > 0 && health - damage < maximum * .30 ? 200 + .20 * Math.max(0, currentMana) : 0;
    }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        if (g.has("seraph") && g.ready("seraph") && amount > 0) {
            double mana = "mana".equals(ArenaJson.str(ArenaJson.obj(ArenaServer.definition(g.p), "resource"), "type", ""))
                    ? ArenaServer.resource(g.p) : 0;
            // Existing shields and resistance may absorb the hit before it reaches the low-health threshold.
            double shield = lifeline(g.p.getHealth(), g.hp(), FighterGear.projectedLoss(g, h, amount), mana);
            if (shield > 0 && g.shield(g.p, "seraph", shield, 3)) g.cd("seraph", 90);
        }
        return amount;
    }

    // SeasonGear applies global magic modifiers once, including for non-mage item hits.
    private boolean magic(Gear g, LivingEntity target, double amount, boolean periodic) {
        return valid(g, target) && g.damage(target, amount, periodic ? "magic_periodic" : "magic");
    }

    static double multiplier(boolean cap, int burning) { return 1 + (cap ? .35 : 0) + .04 * burning; }

    double apMultiplier(Gear g) { return multiplier(g.has("deathcap"), g.has("blackfire") ? torched : 0); }

    static double conversion(boolean seraph, boolean rift, double mana, double health) {
        return .02 * ((seraph ? Math.max(0, mana) : 0) + (rift ? Math.max(0, health) : 0));
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (g.has("roa") && growth.stacks() > 0) {
            extra.merge("health", growth.stacks() * 20d, Double::sum);
            extra.merge("mana", growth.stacks() * 20d, Double::sum);
            extra.merge("ability_power", growth.stacks() * 3d, Double::sum);
        }
        boolean seraph = g.has("seraph"), rift = g.has("riftmaker");
        if (seraph || rift) extra.merge("ability_power", conversion(seraph, rift,
                seraph ? g.bonus("mana") : 0, rift ? g.bonus("health") : 0), Double::sum);
    }

    @Override public boolean active(Gear g, String id) {
        if (!g.has(id)) return false;
        if ("zhonya".equals(id)) {
            if (!g.stasis(2.5)) return false;
            burst(g, g.p, ParticleTypes.TOTEM_OF_UNDYING);
            return true;
        }
        if (!"rocketbelt".equals(id) || !ArenaStatuses.canDash(g.p) || ServerMotion.active(g.p)) return false;
        // Clicking the HUD has no ground pick. An explicit ground pick must still pass the cursor checks.
        Vec3 aim = g.aim();
        Vec3 heading = aim == null ? ArenaGeometry.basicHeading(g.p, g.p.getLookAngle())
                : TargetCastRules.cursorHeading(g.p.position(), aim);
        // ServerMotion accepts 20 Hz ticks and performs its own conversion to the engine rate.
        if (heading == null || !ServerMotion.arenaDash(g.p, heading, 2.75, 4, 0, null)) return false;
        rocketOrigin = ArenaGeometry.actorCenter(g.p, g.p);
        rocketHeading = heading;
        rocketStart = g.now;
        rocketAmount = 100 + .10 * g.ap();
        stopMask = 0;
        travelled = 0;
        struck.clear();
        return true;
    }

    private Vec3 rocketOrigin, rocketHeading;
    private long rocketStart;
    private double rocketAmount, travelled;
    private int stopMask;
    private final List<LivingEntity> struck = new ArrayList<>();

    static Vec3 rocketVector(Vec3 forward, int i) {
        return forward.yRot((float)Math.toRadians((i - ROCKETS / 2) * 10));
    }

    private void rocketTick(Gear g) {
        double reach = ROCKET_RANGE * Math.clamp((double)(g.now - rocketStart) / g.ticks(.30), 0, 1);
        if (reach <= travelled) return;
        var enemies = g.enemies(rocketOrigin, reach + 2);
        for (int i = 0; i < ROCKETS; i++) {
            if ((stopMask & (1 << i)) != 0) continue;
            Vec3 direction = rocketVector(rocketHeading, i);
            Vec3 from = rocketOrigin.add(direction.scale(travelled));
            Vec3 to = rocketOrigin.add(direction.scale(reach));
            var wall = ArenaFields.clip(g.p, from, to);
            if (wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
                stopMask |= 1 << i;
                to = wall.getLocation();
            }
            LivingEntity first = null;
            double nearest = Double.POSITIVE_INFINITY;
            for (var enemy : enemies) {
                if (!valid(g, enemy)) continue;
                double hit = ArenaGeometry.contactFraction(g.p, enemy, from, to, .16, false);
                if (hit < nearest) {
                    nearest = hit;
                    first = enemy;
                }
            }
            if (first != null) {
                to = from.lerp(to, nearest);
                stopMask |= 1 << i;
                if (!struck.contains(first)) {
                    struck.add(first);
                    magic(g, first, rocketAmount, false);
                }
            }
            particles(g, g.p, to, ParticleTypes.FLAME, 2, .055);
        }
        travelled = reach;
        if (reach >= ROCKET_RANGE || stopMask == (1 << ROCKETS) - 1) clearRockets();
    }

    private void clearRockets() {
        rocketOrigin = null;
        struck.clear();
    }

    private static void burst(Gear g, LivingEntity at, SimpleParticleType type) {
        particles(g, at, at.getBoundingBox().getCenter(), type, 11, .28);
    }

    private static void particles(Gear g, LivingEntity actor, Vec3 point, SimpleParticleType type, int count, double spread) {
        for (var viewer : g.room.humans()) {
            if (viewer.distanceToSqr(point) > 32 * 32 || !MatchVision.allowEffect(viewer, actor.getId(), point)) continue;
            g.room.level().sendParticles(viewer, type, false, false, point.x, point.y, point.z,
                    count, spread, spread, spread, .025);
        }
    }

    private static long seconds(Gear g, String key) { return Math.ceilDiv(g.left(key), g.ticks(1)); }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has("luden")) out.addProperty("luden", g.ready("luden") ? "弹药已满 · 6 发" : "装填还需 " + seconds(g, "luden") + " 秒");
        if (g.has("deathcap")) out.addProperty("deathcap", "总法强 +35%");
        if (g.has("lich_bane")) out.addProperty("lich_bane", lichReady ? "下次普攻附带 " + Math.round(lich(g.base("attack_damage"), g.ap())) + " 魔法伤害"
                : g.ready("lich_bane") ? "施法后强化下次普攻" : "咒刃冷却 " + seconds(g, "lich_bane") + " 秒");
        if (g.has("stormsurge")) out.addProperty("stormsurge", storm != null ? "风暴即将引爆"
                : g.ready("stormsurge") ? "风暴就绪" : "风暴冷却 " + seconds(g, "stormsurge") + " 秒");
        if (g.has("seraph")) out.addProperty("seraph", g.ready("seraph") ? "救主灵刃就绪" : "护盾冷却 " + seconds(g, "seraph") + " 秒");
        if (g.has("roa")) out.addProperty("roa", "成长 " + growth.stacks() + "/10 层 · +" + 20 * growth.stacks()
                + " 生命与法力 · +" + 3 * growth.stacks() + " 法强");
        if (g.has("blackfire")) out.addProperty("blackfire", "灼烧 " + torched + " 名英雄 · 法强 +" + 4 * torched + "%");
        if (g.has("liandry")) out.addProperty("liandry", "战斗增伤 +" + Math.min(3, fightSeconds(g)) * 2 + "%");
        if (g.has("riftmaker")) out.addProperty("riftmaker", "战斗增伤 +" + fightSeconds(g) * 2 + "%"
                + (fightSeconds(g) >= 4 ? " · 全能吸血 +" + (g.ranged() ? 6 : 10) + "%" : ""));
    }
}
