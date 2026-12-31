package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoublePredicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroReworkMechanics.*;

/** Room-clock effects for the ice-lance and blowgun kits. One state per live body, not per account. */
final class FrostVenomRework {
    private static final Map<ServerPlayer, State> ACTIVE = new IdentityHashMap<>();
    private static final String AMBUSH = "bog_ambush";
    private static final String LANCE = "pierce_lance";
    private static final String HAIL = "icicle_hail";
    private static final String CHAIN = "permafrost_chain";
    private static final String FLASK = "mire_flask";
    private static final int MAX_VENOM = 5;
    private static final int MAX_BLIGHT = 3;
    static final double BARRAGE_RANGE_BONUS = 3.2;

    private FrostVenomRework() {}

    private record Chain(LivingEntity anchor, double damage, double radius, long spreadAt) {}
    private record Ice(Vec3 center, double radius, double surface, long until) {}
    private record Victim(LivingEntity target, Vec3 at, int stacks) {}
    static final class Lance {
        final long until;
        final boolean boosted;
        private boolean refunded;

        Lance(long until, boolean boosted) {
            this.until = until;
            this.boosted = boosted;
        }

        boolean claimRefund(int stacks) {
            if (refunded || stacks < MAX_BLIGHT) return false;
            refunded = true;
            return true;
        }
    }

    private static JsonObject venom() { return ArenaCatalog.snapshot().buff(BOGGED_VENOM); }
    private static int venomDuration() { return integer(venom(), "duration", 60); }

    /** Reapplication extends the deadline without delaying the next tick or paying it twice. */
    static final class Dose {
        private final StatusPulse pulse;
        long until;

        Dose(long now) {
            pulse = new StatusPulse(now, ticks(integer(venom(), "interval", 20)));
            refresh(now);
        }

        void refresh(long now) { until = now + ticks(venomDuration()); }
        boolean ready(long now) { return pulse.claim(now, until); }
    }

    /** One caster/target pair, shared by W, E and R. Only a landed blast advances the fixed window. */
    static final class BlastWindow {
        private long until;
        private int hits;

        boolean land(long now, DoublePredicate damage) {
            int previous = now >= until ? 0 : hits;
            double scale = switch (previous) {
                case 0 -> 1;
                case 1 -> .35;
                case 2 -> .15;
                default -> 0;
            };
            if (scale == 0 || !damage.test(scale)) return false;
            if (previous == 0) until = now + ticks(20);
            hits = previous + 1;
            return true;
        }
    }

    private static final class GlowShroom {
        final Vec3 pos;
        final long until;
        long nextRefresh;
        int tier; // 0 = freshly planted, 1 = mature (+15% radius/dmg), 2 = bloated (+30% radius/dmg)
        GlowShroom(Vec3 pos, long until, int tier) { this.pos = pos; this.until = until; this.tier = tier; }
    }

    private record PendingDetonation(GlowShroom shroom, double dmg, String skillId, long fireAt, boolean blindCloud) {}

    static final class Canopy {
        final Vec3 pos;
        final double radius;
        final double tickDmg;
        final double burstDmg;
        long nextTick;
        final int interval;
        final long bloomAt;
        boolean bloomed;
        final long until;
        Canopy(Vec3 pos, JsonObject effect, int rank, double ap, double burstDmg, long now) {
            JsonObject pulse = obj(effect, "pulse");
            this.pos = pos;
            radius = 4.5;
            this.burstDmg = burstDmg;
            tickDmg = DataJson.ranked(pulse, rank, 0, ap);
            nextTick = now + ticks(integer(pulse, "delay", 12));
            interval = ticks(integer(pulse, "interval", 16));
            bloomAt = now + ticks(17);
            until = now + ticks(integer(effect, "duration", 90));
        }

        boolean claimPulse(long now) {
            if (now < nextTick || now >= until) return false;
            nextTick = now + interval;
            return true;
        }
    }

    private static final class State {
        final Map<Integer, Lance> lances = new HashMap<>();
        final Map<Integer, Ice> ice = new HashMap<>();
        final List<Chain> chains = new ArrayList<>();
        final Map<LivingEntity, Dose> poison = new IdentityHashMap<>();
        final Map<LivingEntity, BlastWindow> blasts = new IdentityHashMap<>();
        final List<GlowShroom> shrooms = new ArrayList<>();
        final List<PendingDetonation> pendingBlasts = new ArrayList<>();
        Canopy canopy;
        int basicCount;
        Lance activeLance;
        int chargedShots;
        double chargedDamage;
        long rewardedAt = Long.MIN_VALUE;
    }

    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }
    private static State state(ServerPlayer player) { return ACTIVE.computeIfAbsent(player, p -> new State()); }

    private static boolean live(ServerPlayer p) {
        return p != null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !MatchParticipant.waiting(p)
                && ArenaServer.active(p) && !MatchRooms.paused(p);
    }

    private static boolean enemy(ServerPlayer owner, LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy")
                && MatchRooms.arena(target) == MatchRooms.arena(owner) && !MatchRooms.paused(target);
    }

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                 String skillId, JsonObject effect, LivingEntity target, double amount,
                                 int rank, Vec3 center, boolean passive, long now, Vec3 origin) {
        switch (str(effect, "type", "")) {
            case "frost_overcharge_buff" -> {
                if (!ArenaStatuses.apply(owner, owner, STRAY_OVERCHARGE, 0, 100, 1, "", 1, false, now)) return false;
                State state = state(owner);
                state.chargedShots = 3;
                state.chargedDamage = amount;
                return true;
            }
            case "frost_tendril_spread" -> {
                // The engine resolves the first enemy hero once; never acquire a second
                // target past a wall when the first hero dodges or blocks the missile.
                if (!(target instanceof ServerPlayer || target instanceof TrainingDummy) || !enemy(owner, target)) return false;
                Vec3 contact = ArenaGeometry.actorCenter(owner, target);
                if (!freeze(owner, target, amount, 25, now)) return false;
                // A consumed line can expire between frames. Keep the confirmed contact, even on a kill.
                SixHeroVisualEvents.beam(owner, "frost_chain",
                        (origin == null ? owner.position() : origin).add(0, .85, 0), contact, 12);
                if (enemy(owner, target) && live(owner)) {
                    double spreadRadius = num(effect, "radius", 4.8);
                    SixHeroVisualEvents.area(owner, "frost_chain_zone", target.position(), spreadRadius, 22);
                    state(owner).chains.add(new Chain(target, amount * .85, spreadRadius, now + ticks(22)));
                }
                return true;
            }
            case "ambush_stealth_steroid" -> {
                // Bogged Q (栽种萤光蕈): Throw & plant a 3D Glow-Mushroom anywhere within 8.5m (up to 5 on field, 2 charges)!
                castBoggedQ(owner, skillId, center, rank, now);
                return true;
            }
            case "toxic_expunge_v20" -> {
                // Bogged E (菌伞弹跃): Leap 4.2m along aim; stepping on/near a Glow-Mushroom bounces into a 7.2m super-leap + blinding spore pop + 40% CD refund!
                Vec3 dir = center != null && center.subtract(owner.position()).horizontalDistanceSqr() > 0.04
                        ? center.subtract(owner.position()).multiply(1, 0, 1).normalize() : aimDir(owner, center);
                castBoggedE(skills, owner, skillId, dir, rank, now);
                return true;
            }
            case "piercing_barrage_buff" -> {
                // Bogged R (巨蕈菌潮): Erupts a colossal Mother-Mushroom Canopy + sprouts 3 mature mushrooms around it + chain-detonates the whole arena 0.85s later!
                castBoggedR(owner, skillId, center, effect, rank, amount, now);
                return true;
            }
            default -> { return false; }
        }
    }

    /** The initial landing pays the burst. Later pulses reapply the slow and spores only. */
    static boolean skipPulse(String id, JsonObject effect, long now, long born, JsonObject area) {
        // Stray's icicle_hail continuously rains icicles for 3.5s and deals sustained periodic damage on every wave;
        // only Bogged's mire_flask skips repeating its initial landing burst.
        if (!FLASK.equals(id)) return false;
        return now - born > ticks(integer(area, "delay", 0)) &&
                ("damage".equals(str(effect, "type", "")) || "grievous".equals(str(effect, "key", "")));
    }

    static void scan(ServerPlayer owner, String id, int serial, Vec3 center, JsonObject area, long now, long born) {
        if (LANCE.equals(id)) {
            State s = state(owner);
            s.activeLance = s.lances.computeIfAbsent(serial, key -> {
                boolean charged = s.chargedShots > 0 && ArenaStatuses.stacksFrom(owner, owner, STRAY_OVERCHARGE) > 0;
                if (charged) {
                    s.chargedShots = 0;
                    ArenaStatuses.consumeStacksFrom(owner, owner, STRAY_OVERCHARGE, 1);
                }
                return new Lance(born + ticks(integer(area, "duration", 10)), charged);
            });
        } else if (HAIL.equals(id) && now >= born + ticks(integer(area, "delay", 0))) {
            State s = state(owner);
            s.ice.computeIfAbsent(serial, key -> new Ice(center, num(area, "radius", 3.1),
                    ArenaCombatLayers.floor(owner, center), born + ticks(integer(area, "duration", 70))));
        }
    }

    private static boolean freeze(ServerPlayer owner, LivingEntity target, double damage, int duration, long now) {
        if (!iceHit(owner, target, damage, "magic", CHAIN, now)) return false;
        if (enemy(owner, target) && live(owner)) {
            ArenaStatuses.apply(owner, target, "root", 0, duration, 1, "", 1, false, now);
            blight(owner, target, MAX_BLIGHT, now);
        }
        return true;
    }

    private static void blight(ServerPlayer owner, LivingEntity target, int count, long now) {
        int stacks = Math.min(MAX_BLIGHT, count + ArenaStatuses.stacksFrom(owner, target, STRAY_BLIGHT));
        ArenaStatuses.apply(owner, target, STRAY_BLIGHT, 0, 120, stacks, STRAY_BLIGHT + "/" + owner.getUUID(), 1, true, now);
    }

    static double burstDamage(int stacks, double maxHealth, double missingHealth, boolean boosted,
                              int level, boolean hero) {
        double burst = .04 * stacks * maxHealth;
        double execute = boosted ? Math.max(0, missingHealth) * (.08 + .05 * Math.clamp(level - 1, 0, 17) / 17) : 0;
        return hero ? burst + execute : Math.min(230, burst) + Math.min(260, execute);
    }

    static boolean iceHit(ServerPlayer owner, LivingEntity target, double amount, String kind, String skill, long now) {
        // Lethal hits can clear every mark inside damage(), including a match's fake
        // death at 1 HP. Resolve the reward from this caster's pre-contact stack count.
        int stacks = ArenaStatuses.stacksFrom(owner, target, STRAY_BLIGHT);
        if (amount <= 0 || !ArenaServer.damage(owner, target, amount, HAIL.equals(skill) ? "physical_area_periodic" : kind,
                false, skill)) return false;
        if (stacks == 0 || !live(owner)) return true;
        boolean alive = enemy(owner, target);
        if (alive && !ArenaStatuses.consumeStacksFrom(owner, target, STRAY_BLIGHT, stacks)) return true;
        Lance lance = LANCE.equals(skill) ? state(owner).activeLance : null;
        if (lance != null && lance.claimRefund(stacks)) {
            ArenaCombat combat = ArenaServer.combat(owner);
            if (combat != null) combat.skills().refundCooldown(LANCE, .35, now);
        }
        if (alive) {
            boolean boosted = lance != null && lance.boosted;
            if (boosted) ArenaStatuses.apply(owner, target, "slow", .32, 32, 1, "", 1, false, now);
            double damage = burstDamage(stacks, target.getMaxHealth(), target.getMaxHealth() - target.getHealth(),
                    boosted, ArenaServer.level(owner), target instanceof ServerPlayer || target instanceof TrainingDummy);
            ArenaServer.riderDamage(owner, target, damage, "magic", "frost_blight");
        }
        if (!live(owner)) return true;
        if (EngineV2Mechanics.heroTarget(target))
            ArenaStatuses.apply(owner, owner, STRAY_TEMPO, .24, 100, 1, "", 1, true, now);
        SixHeroVisualEvents.area(owner, "frost_pop", target.position(), 1.05, 10);
        CombatSounds.heroAt(owner, "passive_proc", target.position());
        return true;
    }

    /** One lease per caster. Generic direct stacks otherwise replace another archer's mark. */
    static boolean flask(ServerPlayer owner, LivingEntity target, long now) {
        return dose(owner, target, 1, now);
    }

    private static String crown(ServerPlayer owner) { return "venom_reveal/" + owner.getUUID(); }

    private static boolean dose(ServerPlayer owner, LivingEntity target, int count, long now) {
        if (!enemy(owner, target) || ArenaStatuses.has(owner, "break_passive")) return false;
        int old = ArenaStatuses.stacksFrom(owner, target, BOGGED_VENOM);
        int stacks = Math.min(MAX_VENOM, old + count);
        int duration = venomDuration();
        if (!ArenaStatuses.apply(owner, target, BOGGED_VENOM, 0, duration, stacks,
                BOGGED_VENOM + "/" + owner.getUUID(), 1, true, now)) return false;
        State s = state(owner);
        Dose dose = s.poison.get(target);
        if (old == 0 || dose == null || now >= dose.until) s.poison.put(target, new Dose(now));
        else dose.refresh(now);
        if (stacks >= MAX_VENOM) {
            // Only the source team gets brush / camouflage vision. True invisibility
            // keeps the same rule as the other reveal effects.
            ArenaStatuses.apply(owner, target, RevealMark.KEY, 0, duration, 1, crown(owner), 1, true, now);
            if (old < MAX_VENOM) CombatSounds.heroAt(owner, "passive_proc", target.position());
        }
        return true;
    }

    static double expungePhysical(double base, int stacks, double ad) { return base + stacks * (19 + .24 * ad); }
    static double expungeMagic(int stacks, double ap) { return stacks * .20 * ap; }
    static double poisonDamage(int stacks, int level) {
        JsonObject rule = venom();
        double perStack = num(rule, "strength", 1.9) + num(rule, "perLevel", .30) * Math.clamp(level - 1, 0, 17);
        return Math.clamp(stacks, 0, MAX_VENOM) * perStack;
    }

    private static boolean expunge(ServerPlayer owner, String id, double base, double ad, double ap,
                                   double radius, long now) {
        State s = ACTIVE.get(owner);
        if (s == null) return true;
        List<Victim> victims = new ArrayList<>();
        for (LivingEntity enemy : List.copyOf(s.poison.keySet())) {
            if (!enemy(owner, enemy) || !ArenaGeometry.centerInRange(owner, enemy, radius, false)) continue;
            int stacks = ArenaStatuses.stacksFrom(owner, enemy, BOGGED_VENOM);
            if (stacks > 0) victims.add(new Victim(enemy, enemy.position(), stacks));
        }
        victims.sort(java.util.Comparator.comparingInt(v -> v.target.getId()));
        List<Victim> infection = new ArrayList<>();
        for (Victim victim : victims) {
            if (!live(owner)) break;
            LivingEntity target = victim.target;
            if (!enemy(owner, target) || ArenaStatuses.blockSpell(owner, target)) continue;
            if (!ArenaStatuses.consumeStacksFrom(owner, target, BOGGED_VENOM, victim.stacks)) continue;
            s.poison.remove(target);
            boolean full = victim.stacks == MAX_VENOM;
            if (full) ArenaStatuses.releaseLease(target, crown(owner), 0, now);
            boolean hit = ArenaServer.damage(owner, target, expungePhysical(base, victim.stacks, ad), "physical_area", false, id);
            double magic = expungeMagic(victim.stacks, ap);
            if (magic > 0 && enemy(owner, target)) hit |= ArenaServer.damage(owner, target, magic, "magic_area", false, id);
            if (!hit) continue;
            SixHeroVisualEvents.area(owner, "toxic_pop", victim.at, full ? 2.8 : 1, 10);
            if (full) infection.add(victim);
        }
        // Delay secondary infections until all old doses have been resolved. This
        // prevents one cast from re-detonating its own splash in iteration order.
        if (!infection.isEmpty() && live(owner)) {
            ArenaServer.resource(owner, 18);
            ArenaStatuses.apply(owner, owner, "haste", .28, 40, 1, "expunge_haste", 1, false, now);
            CombatSounds.skillById(owner, id, "impact", infection.getFirst().at);
            for (Victim v : infection) {
                for (LivingEntity other : enemiesInRadius(owner, v.at, 2.8)) {
                    if (other != v.target && ArenaCombatLayers.same(owner, other)) dose(owner, other, 2, now);
                }
            }
        }
        return true;
    }

    static double dartScale(int previousHits) { return Math.max(.6, 1 - .1 * previousHits); }

    static void firePiercingDart(ServerPlayer owner, Vec3 start, Vec3 dir, double range, double damage) {
        Vec3 end = start.add(ArenaGeometry.basicHeading(owner, dir.normalize()).scale(range));
        var wall = ArenaFields.clip(owner, start, end);
        if (wall.getType() != HitResult.Type.MISS) end = ArenaGeometry.beforeWall(start, wall.getLocation());
        double surface = ArenaCombatLayers.surface(owner);
        // Use the same sorted planar sweep, object contacts, projectile shields and
        // siege/ward reach checks as a regular basic. weaponHit is the only poison source.
        ProjectileRules rules = new ProjectileRules(false, true, true, true, true, false, 0, 1);
        int hits = 0;
        Vec3 cursor = start;
        boolean stopped = false;
        double thickness = .20;
        for (LivingEntity victim : rules.sweep(owner, start, end, thickness, surface, false, true)) {
            if (!rules.canDamage(owner, victim) || MatchRooms.arena(victim) != MatchRooms.arena(owner)
                    || ArenaGeometry.usePlanar(owner) && !ArenaGeometry.edgeInRange(owner, start, victim, range)) continue;
            Vec3 point = ArenaGeometry.contact(owner, victim, start, end, thickness);
            double amount = damage * dartScale(hits);
            if (ArenaObjects.strike(owner, cursor, point, amount, thickness, true, surface)
                    || ArenaStatuses.interceptProjectile(owner, victim, start)) {
                end = point;
                stopped = true;
                break;
            }
            ArenaServer.weaponHit(owner, victim, amount, "physical_projectile", start);
            hits++;
            cursor = point;
            if (!live(owner)) return;
        }
        if (!stopped) ArenaObjects.strike(owner, cursor, end, damage * dartScale(hits), thickness, true, surface);
        ArenaStatuses.breakConceal(owner);
        SixHeroVisualEvents.beam(owner, "toxic_dart", start, end, 8);
    }

    // ---- Bogged: Mushroom Planter & Chain-Detonator Marksman (Zero Twitch DNA!) ----
    private static GlowShroom plantGlowShroom(ServerPlayer owner, State s, Vec3 at, int tier, long now) {
        Vec3 floor = findFloorSpot(owner, at, owner.position());
        s.shrooms.removeIf(m -> m.until <= now);
        while (s.shrooms.size() >= 5) {
            GlowShroom old = s.shrooms.remove(0);
            EngineV2VisualEvents.end(owner, "bogged_shroom", old.pos);
        }
        GlowShroom m = new GlowShroom(floor, now + ticks(320), Math.clamp(tier, 0, 2));
        m.nextRefresh = now + ticks(28);
        s.shrooms.add(m);
        double visScale = 1.0 + m.tier * 0.28;
        EngineV2VisualEvents.area(owner, "bogged_shroom", floor, visScale, 46);
        // Auto-link mycelium strands to every live mushroom within 7.5m
        for (GlowShroom other : s.shrooms) {
            if (other != m && other.pos.distanceToSqr(floor) <= 7.5 * 7.5) {
                EngineV2VisualEvents.beam(owner, "bogged_mycelium", floor.add(0, 0.14, 0), other.pos.add(0, 0.14, 0), 46);
            }
        }
        return m;
    }

    private static void queueChainBurst(State s, GlowShroom m, double dmg, String id, long fireAt, boolean blindCloud) {
        for (PendingDetonation p : s.pendingBlasts) {
            if (p.shroom == m) return;
        }
        s.pendingBlasts.add(new PendingDetonation(m, dmg, id, fireAt, blindCloud));
    }

    private static void detonateGlowShroom(ServerPlayer owner, State s, GlowShroom m, double baseDmg,
                                           String id, boolean blindCloud, long now) {
        if (!s.shrooms.remove(m)) return;
        EngineV2VisualEvents.end(owner, "bogged_shroom", m.pos);
        double tierMult = 1.0 + m.tier * 0.15;
        double radius = (blindCloud ? 3.5 : 3.4) * (1.0 + m.tier * 0.12);
        double dmg = baseDmg * tierMult;
        EngineV2VisualEvents.area(owner, blindCloud ? "bogged_blind_pop" : "bogged_shroom_burst", m.pos, radius, 16);
        CombatSounds.skillById(owner, id, "impact", m.pos);
        for (LivingEntity e : enemiesInRadius(owner, m.pos, radius)) {
            BlastWindow window = s.blasts.computeIfAbsent(e, ignored -> new BlastWindow());
            if (!window.land(now, scale -> ArenaServer.damage(owner, e, dmg * scale, "magic", false, id))
                    || !enemy(owner, e)) continue;
            ArenaStatuses.apply(owner, e, "armor_break", 15, 60, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, e, "mr_break", 15, 60, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, e, "slow", blindCloud ? 0.40 : 0.30, 36, 1, "", 1, false, now);
            if (blindCloud) ArenaStatuses.apply(owner, e, "blind", 1, 24, 1, "", 1, false, now);
            dose(owner, e, 2, now);
        }
        // Staggered 0.20s mycelium chain detonation to all linked mushrooms within 7.5m!
        if (!blindCloud) {
            for (GlowShroom other : s.shrooms) {
                if (other.until > now && other.pos.distanceToSqr(m.pos) <= 7.5 * 7.5) {
                    EngineV2VisualEvents.beam(owner, "bogged_mycelium_surge", m.pos.add(0, 0.25, 0), other.pos.add(0, 0.25, 0), 8);
                    queueChainBurst(s, other, baseDmg * 0.80, id, now + ticks(4), false);
                }
            }
        }
    }

    private static void castBoggedQ(ServerPlayer owner, String id, Vec3 center, int rank, long now) {
        // Q (栽种萤光蕈): Throw & sprout a Glow-Mushroom at target point (8.5m), splashing slow & light damage!
        State s = state(owner);
        Vec3 target = center != null ? EngineV2Mechanics.clampReach(owner.position(), center, 8.5)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        Vec3 spot = findFloorSpot(owner, target, owner.position());
        double splashDmg = 38 + (rank - 1) * 14 + ArenaServer.stat(owner, "ability_power") * 0.35;
        EngineV2VisualEvents.beam(owner, "bogged_spore_lob", owner.getEyePosition().add(0, -0.15, 0), spot.add(0, 0.3, 0), 4);
        EngineV2Projectile.schedule(owner, now + ticks(4), (caster, landNow) -> {
            plantGlowShroom(caster, s, spot, 0, landNow);
            double radius = 1.65;
            EngineV2VisualEvents.area(caster, "bogged_spore_plant", spot, radius, 12);
            CombatSounds.skillById(caster, id, "impact", spot);
            for (LivingEntity e : enemiesInRadius(caster, spot, radius)) {
                if (!hitSurvivor(caster, e, splashDmg, "magic", id)) continue;
                ArenaStatuses.apply(caster, e, "slow", 0.30, 20, 1, "", 1, false, landNow);
                dose(caster, e, 1, landNow);
            }
        });
    }

    static boolean castBoggedW(ServerPlayer owner, String id, Vec3 from, Vec3 dir, int rank, long now) {
        // W (破蕈毒矢): High-velocity 11m piercing bone dart that triggers 360° spore blasts & 0.2s mycelium chain reactions!
        State s = state(owner);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(11.0));
        double ad = ArenaServer.stat(owner, "attack_damage");
        double ap = ArenaServer.stat(owner, "ability_power");
        double dartDmg = 58 + (rank - 1) * 22 + ad * 0.70;
        double burstDmg = 62 + (rank - 1) * 24 + ap * 0.52 + ad * 0.38;
        EngineV2VisualEvents.beam(owner, "bogged_spore_dart", start, end, 9);
        EngineV2Projectile.launch(owner, start, dir, 11.0, 1.65, 0.85, true, (enemy, pt, hitNow) -> {
            // The dart applies its one spore in the settled hit hook. Explosions own their two separately.
            if (ArenaServer.damage(owner, enemy, dartDmg, "physical_projectile", false, id))
                CombatSounds.skillById(owner, id, "hit", pt);
            return false; // Pierces through all enemies!
        }, null);
        boolean poppedAny = false;
        for (GlowShroom m : List.copyOf(s.shrooms)) {
            if (m.until > now && EngineV2SpatialAnchors.pointSegmentDistSqr(m.pos, owner.position(), owner.position().add(dir.scale(11.0))) <= 1.55 * 1.55) {
                detonateGlowShroom(owner, s, m, burstDmg, id, false, now);
                poppedAny = true;
            }
        }
        // Shooting your own unbloomed R Mother-Mushroom blooms it immediately!
        if (s.canopy != null && !s.canopy.bloomed && now < s.canopy.until
                && EngineV2SpatialAnchors.pointSegmentDistSqr(s.canopy.pos, owner.position(), owner.position().add(dir.scale(11.0))) <= 2.4 * 2.4) {
            triggerCanopyBloom(owner, s, now);
            poppedAny = true;
        }
        if (poppedAny) {
            ArenaStatuses.apply(owner, owner, "haste", 0.25, 36, 1, "bog_detonate_ms", 1, false, now);
        }
        return true;
    }

    private static void castBoggedE(ArenaSkills skills, ServerPlayer owner, String id, Vec3 dir, int rank, long now) {
        // E (菌伞弹跃): Leap 4.2m; stepping over/near a Glow-Mushroom bounces into a 7.2m super-leap + blinding spore cloud + 40% CD refund!
        State s = state(owner);
        Vec3 from = owner.position();
        Vec3 shortEnd = from.add(dir.scale(4.2));
        GlowShroom pad = null;
        double bestSq = 2.4 * 2.4;
        for (GlowShroom m : s.shrooms) {
            if (m.until <= now) continue;
            double dStart = m.pos.distanceToSqr(from);
            double dSeg = EngineV2SpatialAnchors.pointSegmentDistSqr(m.pos, from, shortEnd);
            double d = Math.min(dStart, dSeg);
            if (d <= 2.2 * 2.2 && d < bestSq) { bestSq = d; pad = m; }
        }
        if (pad != null) {
            double popDmg = 54 + (rank - 1) * 20 + ArenaServer.stat(owner, "ability_power") * 0.42;
            detonateGlowShroom(owner, s, pad, popDmg, id, true, now);
            EngineV2Mechanics.dash(owner, dir, 7.2, 9, 0.72f);
            EngineV2VisualEvents.beam(owner, "bogged_bounce_arc", from.add(0, 0.5, 0), from.add(dir.scale(7.2)).add(0, 0.5, 0), 10);
            if (skills != null) skills.refundCooldown(id, 0.40, now);
        } else {
            EngineV2Mechanics.dash(owner, dir, 4.2, 6, 0.34f);
            EngineV2VisualEvents.area(owner, "bogged_spore_plant", from, 1.5, 10);
        }
    }

    private static void castBoggedR(ServerPlayer owner, String id, Vec3 center, JsonObject effect,
                                    int rank, double burstDmg, long now) {
        // R (巨蕈菌潮): Erupts a massive Mother-Mushroom Canopy + 3 mature rim mushrooms, blooming & detonating all mushrooms 0.85s later!
        State s = state(owner);
        Vec3 at = center != null ? EngineV2Mechanics.clampReach(owner.position(), center, 9.5)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        Vec3 spot = findFloorSpot(owner, at, owner.position());
        s.canopy = new Canopy(spot, effect, rank, ArenaServer.stat(owner, "ability_power"), burstDmg, now);
        EngineV2VisualEvents.area(owner, "bogged_giant_canopy", spot, s.canopy.radius, integer(effect, "duration", 90));
        CombatSounds.skillById(owner, id, "release", spot);
        // Immediately sprout 3 mature Glow-Mushrooms around the canopy rim!
        for (int i = 0; i < 3; i++) {
            double ang = i * (Math.PI * 2.0 / 3.0) + 0.35;
            plantGlowShroom(owner, s, spot.add(Math.cos(ang) * 3.1, 0, Math.sin(ang) * 3.1), 1, now);
        }
        ArenaStatuses.apply(owner, owner, "haste", 0.35, 80, 1, "bog_canopy_ms", 1, false, now);
        ArenaStatuses.apply(owner, owner, BOGGED_AMBUSH_AS, 0.30, 80, 1, "bog_canopy_as", 1, false, now);
    }

    private static void triggerCanopyBloom(ServerPlayer owner, State s, long now) {
        if (s.canopy == null || s.canopy.bloomed) return;
        s.canopy.bloomed = true;
        EngineV2VisualEvents.area(owner, "bogged_shroom_burst", s.canopy.pos, s.canopy.radius, 18);
        CombatSounds.skillById(owner, "piercing_barrage", "impact", s.canopy.pos);
        for (GlowShroom m : List.copyOf(s.shrooms)) {
            if (m.until > now) {
                queueChainBurst(s, m, s.canopy.burstDmg, "piercing_barrage", now + ticks(2), false);
            }
        }
    }

    static boolean appliesOnHit(boolean basic, String kind, String skill) {
        return basic || FLASK.equals(skill) && "physical".equals(kind);
    }

    static void onDamageDealt(ServerPlayer owner, LivingEntity target, double healthDealt,
                              String kind, boolean basic, String skill) {
        if (healthDealt <= 0 || !appliesOnHit(basic, kind, skill)) return;
        String hero = ArenaServer.heroId(owner);
        if ((!"stray".equals(hero) && !"bogged".equals(hero)) || !live(owner)) return;
        long now = ArenaServer.now(owner);
        if ("stray".equals(hero)) {
            if (basic) {
                boolean alive = enemy(owner, target);
                if (alive && !ArenaStatuses.has(owner, "break_passive")) blight(owner, target, 1, now);
                State s = ACTIVE.get(owner);
                if (s != null && s.chargedShots > 0 && ArenaStatuses.stacksFrom(owner, owner, STRAY_OVERCHARGE) > 0) {
                    if (--s.chargedShots == 0) ArenaStatuses.consumeStacksFrom(owner, owner, STRAY_OVERCHARGE, 1);
                    if (alive) ArenaServer.riderDamage(owner, target, s.chargedDamage, "magic", "frost_overcharge");
                }
            }
        } else {
            dose(owner, target, 1, now);
            if (basic && !ArenaStatuses.has(owner, "break_passive")) {
                State s = state(owner);
                // Passive Mycelial Maturation: basic attacks near a Glow-Mushroom swell & mature it (+1 tier up to 2)!
                for (GlowShroom m : List.copyOf(s.shrooms)) {
                    if (m.until > now && m.pos.distanceToSqr(target.position()) <= 3.6 * 3.6) {
                        if (m.tier < 2) {
                            m.tier++;
                            EngineV2VisualEvents.area(owner, "bogged_shroom", m.pos, 1.0 + m.tier * 0.28, 46);
                            CombatSounds.heroAt(owner, "passive_proc", m.pos);
                        }
                        break;
                    }
                }
            }
        }
    }

    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        State s = ACTIVE.get(owner);
        if (s == null || MatchRooms.paused(owner)) return;
        if (!live(owner)) {
            clearPlayer(owner);
            return;
        }
        if ("stray".equals(ArenaServer.heroId(owner))) {
            s.lances.values().removeIf(lance -> now >= lance.until);
            if (s.activeLance != null && now >= s.activeLance.until) s.activeLance = null;
            s.ice.values().removeIf(ice -> now >= ice.until);
            for (Ice ice : s.ice.values()) {
                if (ArenaCombatLayers.same(ice.surface, owner)
                        && owner.position().subtract(ice.center).horizontalDistanceSqr() <= ice.radius * ice.radius) {
                    if (now % ticks(2) == 0)
                        ArenaStatuses.apply(owner, owner, "haste", .22, 3, 1, "hail_skate", 1, false, now);
                    break;
                }
            }
            if (!s.chains.isEmpty()) for (Chain chain : List.copyOf(s.chains)) {
                if (now < chain.spreadAt) continue;
                s.chains.remove(chain);
                if (!enemy(owner, chain.anchor)) continue;
                Vec3 at = chain.anchor.position();
                boolean spread = false;
                for (LivingEntity other : enemiesInRadius(owner, at, chain.radius)) {
                    if (!live(owner)) return;
                    if (other == chain.anchor || !enemy(owner, other) || !ArenaCombatLayers.same(chain.anchor, other)
                            || ArenaStatuses.blockSpell(owner, other)) continue;
                    Vec3 contact = ArenaGeometry.actorCenter(owner, other);
                    if (freeze(owner, other, chain.damage, 21, now)) {
                        SixHeroVisualEvents.beam(owner, "frost_chain", at.add(0, .85, 0), contact, 12);
                        spread = true;
                    }
                }
                if (spread) CombatSounds.skillById(owner, CHAIN, "impact", at);
            }
        } else if ("bogged".equals(ArenaServer.heroId(owner))) {
            if (!s.blasts.isEmpty()) s.blasts.values().removeIf(window -> now >= window.until);
            // Keep live Glow-Mushrooms & mycelium links refreshed on client!
            for (var it = s.shrooms.iterator(); it.hasNext();) {
                GlowShroom m = it.next();
                if (now >= m.until) {
                    EngineV2VisualEvents.end(owner, "bogged_shroom", m.pos);
                    it.remove();
                } else if (now >= m.nextRefresh) {
                    m.nextRefresh = now + ticks(28);
                    EngineV2VisualEvents.area(owner, "bogged_shroom", m.pos, 1.0 + m.tier * 0.28, 44);
                    for (GlowShroom other : s.shrooms) {
                        if (other != m && other.pos.distanceToSqr(m.pos) <= 7.5 * 7.5) {
                            EngineV2VisualEvents.beam(owner, "bogged_mycelium", m.pos.add(0, 0.14, 0), other.pos.add(0, 0.14, 0), 44);
                        }
                    }
                }
            }
            // A detonation can append the next link. Retain other queued links for de-duplication.
            if (!s.pendingBlasts.isEmpty()) {
                for (PendingDetonation p : List.copyOf(s.pendingBlasts)) {
                    if (now < p.fireAt) continue;
                    s.pendingBlasts.remove(p);
                    detonateGlowShroom(owner, s, p.shroom, p.dmg, p.skillId, p.blindCloud, now);
                }
            }
            // Tick Giant Mother-Mushroom Canopy (R)
            if (s.canopy != null) {
                if (now >= s.canopy.until) {
                    s.canopy = null;
                } else {
                    if (!s.canopy.bloomed && now >= s.canopy.bloomAt) {
                        triggerCanopyBloom(owner, s, now);
                    }
                    if (s.canopy.claimPulse(now)) {
                        for (LivingEntity e : enemiesInRadius(owner, s.canopy.pos, s.canopy.radius)) {
                            if (!hitSurvivor(owner, e, s.canopy.tickDmg, "magic_area_periodic", "piercing_barrage")) continue;
                            ArenaStatuses.apply(owner, e, "slow", 0.45, 22, 1, "", 1, false, now);
                            dose(owner, e, 1, now);
                        }
                    }
                }
            }
            if (!s.poison.isEmpty()) for (LivingEntity target : List.copyOf(s.poison.keySet())) {
                if (!live(owner)) return;
                Dose dose = s.poison.get(target);
                if (dose == null) continue;
                if (now >= dose.until || !enemy(owner, target)) {
                    s.poison.remove(target);
                    continue;
                }
                if (!dose.ready(now)) continue;
                int stacks = ArenaStatuses.stacksFrom(owner, target, BOGGED_VENOM);
                if (stacks == 0) {
                    if (!ArenaStatuses.has(owner, "break_passive")) {
                        s.poison.remove(target);
                        ArenaStatuses.releaseLease(target, crown(owner), 0, now);
                    }
                    continue;
                }
                ArenaServer.damage(owner, target, poisonDamage(stacks, ArenaServer.level(owner)),
                        "true_periodic", false, "bog_venom");
            }
        } else clearPlayer(owner);
    }

    static void takedown(ServerPlayer player) {
        if (!live(player)) return;
        String hero = ArenaServer.heroId(player);
        if (!"stray".equals(hero) && !"bogged".equals(hero)) return;
        State s = state(player);
        long now = ArenaServer.now(player);
        if (s.rewardedAt == now) return;
        s.rewardedAt = now;
        if ("bogged".equals(hero)) {
            ArenaCombat combat = ArenaServer.combat(player);
            if (combat != null) combat.skills().refundCooldown(AMBUSH, 1, now);
        } else if (!ArenaStatuses.has(player, "break_passive")) {
            ArenaStatuses.apply(player, player, STRAY_TEMPO, .48, 100, 1, "", 1, true, now);
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (dead instanceof ServerPlayer player) {
            clearPlayer(player);
            // MatchRoom settles the killer and assists together, including fake deaths.
            if (MatchRooms.arena(player) == null && source != null && source.getEntity() instanceof ServerPlayer killer
                    && ArenaServer.hostilePair(killer, dead)) takedown(killer);
        }
        for (var state : ACTIVE.values()) {
            state.poison.remove(dead);
            state.blasts.remove(dead);
            state.chains.removeIf(chain -> chain.anchor == dead);
        }
    }

    static void clearPlayer(ServerPlayer player) { ACTIVE.remove(player); }
    static void reset() { ACTIVE.clear(); }
}
