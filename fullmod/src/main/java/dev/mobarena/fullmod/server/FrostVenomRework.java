package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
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
    private static final int VENOM_TICKS = 110;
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

    /** Reapplication extends the deadline without delaying the next tick or paying it twice. */
    static final class Dose {
        private final StatusPulse pulse;
        long until;

        Dose(long now) {
            pulse = new StatusPulse(now, ticks(20));
            refresh(now);
        }

        void refresh(long now) { until = now + ticks(VENOM_TICKS); }
        boolean ready(long now) { return pulse.claim(now, until); }
    }

    private static final class State {
        final Map<Integer, Lance> lances = new HashMap<>();
        final Map<Integer, Ice> ice = new HashMap<>();
        final List<Chain> chains = new ArrayList<>();
        final Map<LivingEntity, Dose> poison = new IdentityHashMap<>();
        Lance activeLance;
        int chargedShots;
        double chargedDamage;
        long concealAt = Long.MAX_VALUE;
        boolean concealed;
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
                if (!(target instanceof ServerPlayer) || !enemy(owner, target)) return false;
                Vec3 contact = ArenaGeometry.actorCenter(owner, target);
                if (!freeze(owner, target, amount, 25, now)) return false;
                // A consumed line can expire between frames. Keep the confirmed contact, even on a kill.
                SixHeroVisualEvents.beam(owner, "frost_chain",
                        (origin == null ? owner.position() : origin).add(0, .85, 0), contact, 10);
                if (enemy(owner, target) && live(owner)) {
                    state(owner).chains.add(new Chain(target, amount * .85, num(effect, "radius", 4.8), now + ticks(22)));
                }
                return true;
            }
            case "ambush_stealth_steroid" -> {
                state(owner).concealAt = now + ticks(15);
                return true;
            }
            case "toxic_expunge_v20" -> {
                // The generic magnitude already includes one AD ratio. Here it belongs
                // to each stack, not once to the cast plus once to each stack.
                double ad = ArenaServer.stat(owner, "attack_damage");
                return expunge(owner, skillId, amount - ad * num(effect, "adRatio", 0),
                        ad, ArenaServer.stat(owner, "ability_power"), num(effect, "radius", 9), now);
            }
            case "piercing_barrage_buff" -> {
                // The status supplies flat AD through its stat table (26 at rank one).
                return ArenaStatuses.apply(owner, owner, BOGGED_BARRAGE, amount, integer(effect, "duration", 110),
                        1, "", amount / 26, false, now);
            }
            default -> { return false; }
        }
    }

    /** The initial landing pays the burst. Later pulses reapply the slow and spores only. */
    static boolean skipPulse(String id, JsonObject effect, long now, long born, JsonObject area) {
        if (!HAIL.equals(id) && !FLASK.equals(id)) return false;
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
        if (amount <= 0 || !ArenaServer.damage(owner, target, amount, kind, false, skill)) return false;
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
                    boosted, ArenaServer.level(owner), target instanceof ServerPlayer);
            ArenaServer.damage(owner, target, damage, "magic", false, "frost_blight");
        }
        if (!live(owner)) return true;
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
        if (!ArenaStatuses.apply(owner, target, BOGGED_VENOM, 0, VENOM_TICKS, stacks,
                BOGGED_VENOM + "/" + owner.getUUID(), 1, true, now)) return false;
        State s = state(owner);
        Dose dose = s.poison.get(target);
        if (old == 0 || dose == null || now >= dose.until) s.poison.put(target, new Dose(now));
        else dose.refresh(now);
        if (stacks >= MAX_VENOM) {
            // Only the source team gets brush / camouflage vision. True invisibility
            // keeps the same rule as the other reveal effects.
            ArenaStatuses.apply(owner, target, RevealMark.KEY, 0, VENOM_TICKS, 1, crown(owner), 1, true, now);
            if (old < MAX_VENOM) CombatSounds.heroAt(owner, "passive_proc", target.position());
        }
        return true;
    }

    static double expungePhysical(double base, int stacks, double ad) { return base + stacks * (19 + .24 * ad); }
    static double expungeMagic(int stacks, double ap) { return stacks * .20 * ap; }
    static double poisonDamage(int stacks, int level) { return stacks * (3 + Math.max(1, level) * 1.15); }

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

    static boolean firePiercingDart(ServerPlayer owner, Vec3 start, Vec3 dir, double range, double damage, long now) {
        if (!"bogged".equals(ArenaServer.heroId(owner))
                || ArenaStatuses.stacksFrom(owner, owner, BOGGED_BARRAGE) == 0) return false;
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
            if (!live(owner)) return true;
        }
        if (!stopped) ArenaObjects.strike(owner, cursor, end, damage * dartScale(hits), thickness, true, surface);
        ArenaStatuses.breakConceal(owner);
        SixHeroVisualEvents.beam(owner, "toxic_dart", start, end, 8);
        return true;
    }

    static void onDamageDealt(ServerPlayer owner, LivingEntity target, double healthDealt,
                              String kind, boolean basic, String skill) {
        if (healthDealt <= 0 || !basic && !FLASK.equals(skill)) return;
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
                    if (alive) ArenaServer.damage(owner, target, s.chargedDamage, "magic", false, "frost_overcharge");
                }
            }
        } else {
            // The flask's own buff effect supplies its second landing dose, then
            // one per second. The DoT and both expunge damage packets are excluded.
            dose(owner, target, 1, now);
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
            tickAmbush(owner, s, now);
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

    private static void tickAmbush(ServerPlayer owner, State s, long now) {
        if (s.concealed && !ArenaStatuses.hasFrom(owner, "camouflage", owner)) {
            s.concealed = false;
            ArenaStatuses.releaseLease(owner, AMBUSH, 0, now);
            ArenaStatuses.apply(owner, owner, BOGGED_AMBUSH_AS, .48, 90, 1, "", 1, false, now);
            CombatSounds.skillById(owner, AMBUSH, "impact", owner.position());
        }
        if (now >= s.concealAt) {
            s.concealAt = Long.MAX_VALUE;
            s.concealed = ArenaStatuses.apply(owner, owner, "camouflage", 0, 110, 1, AMBUSH, 1, false, now);
            if (s.concealed) ArenaStatuses.apply(owner, owner, "haste", .26, 110, 1, AMBUSH, 1, false, now);
        }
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
            state.chains.removeIf(chain -> chain.anchor == dead);
        }
    }

    static void clearPlayer(ServerPlayer player) { ACTIVE.remove(player); }
    static void reset() { ACTIVE.clear(); }
}
