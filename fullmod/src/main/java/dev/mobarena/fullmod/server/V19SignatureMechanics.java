package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.movement.MotionCurve;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-hero effects share the match clock and combat callbacks. */
public final class V19SignatureMechanics {
    public static final Set<String> EFFECT_TYPES = Set.of(
            "parasite_attach",
            "caravan_mount",
            "burrow_tunnel",
            "corpse_infect",
            "consume_summon_blast",
            "bodyguard_bond",
            "undying_pact",
            "split_rebirth",
            "swap_decoy",
            "skewer_toss",
            "sky_abduct",
            "damage_store_release",
            "soul_tether_duel",
            "coin_toss",
            "dragon_fireball_pool", "dragon_form_shift",
            "dragon_perch_cataclysm"
    );

    public static final String BREW_ACID = "witch_brew_acid_v19";
    public static final String BREW_FROST = "witch_brew_frost_v19";
    public static final String BREW_NECTAR = "witch_brew_nectar_v19";

    private record ParasiteAttach(ServerPlayer rider, LivingEntity host, String skillId, double tickDamage,
                                  String statusKey, int statusTicks, StatusPulse bites, long until) {}
    private record CaravanRide(ServerPlayer carrier, ServerPlayer passenger, String skillId, double dismountShield,
                               long until) {}
    private static final class TunnelNode {
        final ServerPlayer owner;
        final Vec3 pos;
        final long until;
        long enemyStandTicks;
        TunnelNode(ServerPlayer owner, Vec3 pos, long until) {
            this.owner = owner;
            this.pos = pos;
            this.until = until;
        }
    }
    private record CorpsePlague(ServerPlayer caster, String skillId, long until) {}
    private record BodyguardBond(ServerPlayer guardian, ServerPlayer ward, double redirectRatio, long until) {}
    private record UndyingPact(ServerPlayer caster, String skillId, double healAmount, String invulnStatus,
                               int invulnLegacyTicks, long until) {}
    private record SplitRebirthState(ServerPlayer owner, DamageSource cause, long resolveAt) {}
    static final class GritPool {
        double stored;
        long lastUpdated;

        boolean expired(long now) {
            return now - lastUpdated >= EngineClock.secondsToTicks(6);
        }

        void receive(double healthDealt, double maxHealth, long now) {
            if (!Double.isFinite(healthDealt) || healthDealt <= 0) return;
            stored = Math.min(maxHealth * .35, (expired(now) ? 0 : stored) + healthDealt * .48);
            lastUpdated = now;
        }
    }
    private record SoulDuel(ServerPlayer challenger, LivingEntity opponent, Vec3 center, double radius,
                            double outsideReduction, String witherStatus, long nextSnap, long until,
                            String skillId, long started) {}
    private record ReflectCurtain(ServerPlayer owner, String skillId, double reflectDamage, double allyRadius,
                                  long until) {}
    private record GoldCoin(ServerPlayer owner, String skillId, Vec3 pos, double damage, double radius,
                            String armorBreakStatus, long until) {}

    private static final Map<UUID, ParasiteAttach> PARASITES = new HashMap<>();
    private static final Map<UUID, CaravanRide> CARAVANS = new HashMap<>();
    private record TunnelChannel(ServerPlayer owner, Vec3 entryPos, Vec3 dest, long finishAt) {}
    private static final double TUNNEL_RADIUS = 2.35;
    private static final Map<UUID, List<TunnelNode>> TUNNELS = new HashMap<>();
    private static final Map<UUID, Long> TUNNEL_COOLDOWN = new HashMap<>();
    private static final Map<UUID, TunnelChannel> TUNNEL_CHANNELS = new HashMap<>();
    private static final Map<UUID, Long> TUNNEL_PROMPT_AT = new HashMap<>();
    private static final Map<UUID, CorpsePlague> PLAGUE_MARKS = new HashMap<>();
    private static final Map<UUID, BodyguardBond> BODYGUARDS_BY_WARD = new HashMap<>();
    private static final Map<UUID, UndyingPact> UNDYING_BY_TARGET = new HashMap<>();
    private static final Map<UUID, SplitRebirthState> SPLIT_STASIS = new HashMap<>();
    private static final Map<UUID, Long> SPLIT_COOLDOWN = new HashMap<>();
    private static final Map<UUID, GritPool> PANDA_GRIT = new HashMap<>();
    private static final Map<UUID, SoulDuel> SOUL_DUELS = new HashMap<>();
    private static final Map<UUID, ReflectCurtain> REFLECT_CURTAINS = new HashMap<>();
    // The deadline lives in the curtain owner's room clock, never another match's tick.
    private static final Map<UUID, Map<UUID, Long>> REFLECT_ICD = new HashMap<>();
    private static final Map<UUID, GoldCoin> GOLD_COINS = new HashMap<>();
    private static int interceptDepth;

    private V19SignatureMechanics() {}

    static void fx(ServerPlayer owner, String key, Vec3 pos, Vec3 data, int logicalTicks) {
        ArenaServer.fx(owner, "visual:v19_" + key, pos, data, EngineClock.legacyTicksToEngine(logicalTicks));
    }

    private static int remainingTicks(long until, long now) {
        return Math.max(1, (int) Math.ceil((until - now) * 20.0 / EngineClock.secondsToTicks(1)));
    }

    static void endFx(ServerPlayer owner, String key, Vec3 pos) {
        ArenaServer.fx(owner, "visual:v19_" + key, pos, Vec3.ZERO, 0);
    }

    // Owner-only HUD projections. Reading a resource must not refresh or allocate a combat lease.
    static double storedGrit(ServerPlayer owner, long now) {
        GritPool pool = PANDA_GRIT.get(owner.getUUID());
        if (pool == null || pool.expired(now)) return 0;
        return Math.min(pool.stored, owner.getMaxHealth() * .35);
    }

    static int splitCooldownSeconds(ServerPlayer owner, long now) {
        long remaining = SPLIT_COOLDOWN.getOrDefault(owner.getUUID(), 0L) - now;
        return remaining <= 0 ? 0 : (int)Math.ceil(remaining / (double)EngineClock.targetTps());
    }

    static boolean splitting(ServerPlayer owner) {
        return SPLIT_STASIS.containsKey(owner.getUUID());
    }

    public static void reset() {
        PARASITES.clear();
        CARAVANS.clear();
        TUNNELS.clear();
        TUNNEL_COOLDOWN.clear();
        TUNNEL_CHANNELS.clear();
        TUNNEL_PROMPT_AT.clear();
        PLAGUE_MARKS.clear();
        BODYGUARDS_BY_WARD.clear();
        UNDYING_BY_TARGET.clear();
        SPLIT_STASIS.clear();
        SPLIT_COOLDOWN.clear();
        PANDA_GRIT.clear();
        SOUL_DUELS.clear();
        REFLECT_CURTAINS.clear();
        REFLECT_ICD.clear();
        GOLD_COINS.clear();
        DragonRework.reset();
        interceptDepth = 0;
    }

    static void forgetMatch(UUID id) {
        SPLIT_COOLDOWN.remove(id);
    }

    public static void clearPlayer(ServerPlayer player) {
        if (player == null) return;
        UUID id = player.getUUID();
        DragonRework.clear(player);
        PARASITES.remove(id);
        PARASITES.entrySet().removeIf(e -> e.getValue().host.getUUID().equals(id));
        CARAVANS.remove(id);
        CARAVANS.entrySet().removeIf(e -> e.getValue().passenger.getUUID().equals(id));
        List<TunnelNode> oldTunnels = TUNNELS.remove(id);
        if (oldTunnels != null) for (TunnelNode node : oldTunnels) endFx(player, "tunnel", node.pos);
        TUNNEL_COOLDOWN.remove(id);
        TUNNEL_CHANNELS.remove(id);
        TUNNEL_PROMPT_AT.remove(id);
        PLAGUE_MARKS.remove(id);
        PLAGUE_MARKS.entrySet().removeIf(e -> e.getValue().caster.getUUID().equals(id));
        for (BodyguardBond bond : List.copyOf(BODYGUARDS_BY_WARD.values()))
            if (bond.guardian == player || bond.ward == player) breakBond(bond);
        UndyingPact pact = UNDYING_BY_TARGET.remove(id);
        if (pact != null) ArenaStatuses.consumeStacksFrom(pact.caster, player, "evoker_undying_totem_v19", 1);
        // ArenaSkills.close calls clearSource(player) for all of the caster's surviving buffs.
        UNDYING_BY_TARGET.entrySet().removeIf(e -> e.getValue().caster.getUUID().equals(id));
        SPLIT_STASIS.remove(id);
        // Match deaths and disconnects dispose of the kit but not its passive clock.
        if (MatchRooms.arena(player) == null) forgetMatch(id);
        PANDA_GRIT.remove(id);
        for (SoulDuel duel : List.copyOf(SOUL_DUELS.values())) {
            if (duel.challenger.getUUID().equals(id) || duel.opponent.getUUID().equals(id)) finishDuel(duel);
        }
        REFLECT_CURTAINS.remove(id);
        REFLECT_ICD.remove(id);
        for (var shooters : REFLECT_ICD.values()) shooters.remove(id);
        GoldCoin coin = GOLD_COINS.remove(id);
        if (coin != null) endFx(player, "coin", coin.pos);
    }

    public static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                        String skillId, JsonObject e, LivingEntity target, double amount,
                                        int rank, Vec3 center, boolean passive, long now, LivingEntity origin) {
        if (owner == null || !owner.isAlive() || MatchRooms.paused(owner)) return false;
        String type = str(e, "type", "");
        return switch (type) {
            case "parasite_attach" -> castParasiteAttach(owner, skillId, e, target, amount, now);
            case "caravan_mount" -> castCaravanMount(owner, skillId, e, amount, now);
            case "burrow_tunnel" -> castBurrowTunnel(owner, skillId, e, center, now);
            case "corpse_infect" -> castCorpseInfect(owner, skillId, e, target, amount, now);
            case "consume_summon_blast" -> castConsumeSummonBlast(skills, owner, summons, skillId, e, amount, now);
            case "bodyguard_bond" -> castBodyguardBond(owner, skillId, e, amount, now);
            case "undying_pact" -> castUndyingPact(owner, skillId, e, amount, now);
            case "split_rebirth" -> armSplitRebirth(owner, now);
            case "swap_decoy" -> castSwapDecoy(skills, owner, summons, skillId, e, amount, now);
            case "skewer_toss" -> castSkewerToss(owner, skillId, e, target, amount, now);
            case "sky_abduct" -> abduct(owner, skillId, e, target, amount, owner.getLookAngle()).hit();
            case "damage_store_release" -> castDamageStoreRelease(owner, skillId, e, rank, amount, now);
            case "soul_tether_duel" -> castSoulTetherDuel(owner, skillId, e, target, amount, now);
            case "brew_cycle" -> castBrewCycle(owner, e, amount, now);
            case "alchemical_splash" -> castAlchemicalSplash(owner, skillId, e, amount, center, now);
            case "projectile_reflect_field" -> castProjectileReflectField(owner, skillId, e, amount, now);
            case "coin_toss" -> castCoinToss(owner, skillId, e, amount, now);
            case "dragon_fireball_pool" -> DragonRework.castDragonFireballPool(owner, skillId, e, amount, center, now);
            case "dragon_form_shift" -> DragonRework.castDragonFormShift(owner, skillId, e, amount, center, now);
            case "dragon_perch_cataclysm" -> DragonRework.castDragonPerchCataclysm(owner, skillId, e, amount, now);
            default -> false;
        };
    }

    // -------------------------------------------------------------------------
    // 1. Endermite: Parasite Attach
    // -------------------------------------------------------------------------
    static boolean recastAvailable(ServerPlayer owner, ArenaSummons summons, String skillId, JsonObject skill, long now) {
        for (var row : arr(skill, "effects")) {
            String type = str(row.getAsJsonObject(), "type", "");
            if (type.equals("parasite_attach")) {
                var ride = PARASITES.get(owner.getUUID());
                return ride != null && ride.rider == owner && ride.until > now && ride.skillId.equals(skillId)
                        && liveHost(owner, ride.host);
            }
            if (type.equals("swap_decoy")) return summons.swapDecoy(skillId, now) != null;
        }
        return true;
    }

    private static boolean heroInRoom(ServerPlayer owner, ServerPlayer player) {
        return owner.level() == player.level() && available(player) && MatchRooms.room(owner) == MatchRooms.room(player);
    }

    private static boolean carried(ServerPlayer player) {
        return player.isPassenger() || player.isChangingDimension() || carryingAlly(player) || beingCarried(player);
    }

    static boolean carryingAlly(ServerPlayer player) {
        return CARAVANS.containsKey(player.getUUID());
    }

    /** Only the passenger's movement belongs to the ride. The rescuer still needs to walk. */
    static boolean beingCarried(ServerPlayer player) {
        if (PARASITES.containsKey(player.getUUID())) return true;
        if (CARAVANS.isEmpty()) return false;
        for (var ride : CARAVANS.values()) if (ride.passenger == player) return true;
        return false;
    }

    private static boolean liveHost(ServerPlayer owner, LivingEntity host) {
        return host != null && !host.isRemoved() && ArenaFields.recipient(owner, host, "enemy")
                && (!(host instanceof ServerPlayer p) || heroInRoom(owner, p))
                && !ArenaStatuses.immune(host, "magic");
    }

    private static Vec3 perch(LivingEntity host) {
        return host.position().add(0, Math.min(1.4, host.getBbHeight() * .65), 0);
    }

    static boolean canAttach(ServerPlayer owner, LivingEntity host, double radius) {
        return !carried(owner) && liveHost(owner, host)
                && !(host instanceof ServerPlayer p && PARASITES.containsKey(p.getUUID()))
                && ArenaGeometry.centerInRange(owner, host, radius, false)
                && ServerMotion.canPlace(owner, perch(host));
    }

    static StatusPulse parasiteBites(long now) {
        // The initial hit is separate. Four complete half-seconds fit before the ride expires.
        return new StatusPulse(now, EngineClock.legacyTicksToEngine(10));
    }

    private static boolean castParasiteAttach(ServerPlayer owner, String skillId, JsonObject e,
                                              LivingEntity target, double amount, long now) {
        if (str(e, "mode", "attach").equals("detach")) {
            ParasiteAttach existing = PARASITES.remove(owner.getUUID());
            if (existing == null || existing.until <= now || !existing.skillId.equals(skillId)) return false;
            dismountParasite(owner, existing.host);
            return true;
        }
        LivingEntity host = target;
        if (!canAttach(owner, host, num(e, "radius", 4.5))) return false;
        int legacyTicks = Math.clamp(integer(e, "duration", 40), 10, 120);
        int engineTicks = EngineClock.legacyTicksToEngine(legacyTicks);
        String statusKey = str(e, "statusKey", "");
        ParasiteAttach ride = new ParasiteAttach(
                owner, host, skillId, Math.max(4, amount * 0.35), statusKey,
                Math.clamp(integer(e, "statusDuration", 50), 10, 200),
                parasiteBites(now), now + engineTicks);
        // Keep the host damage reduction during synchronous retaliation, but only move on contact.
        PARASITES.put(owner.getUUID(), ride);
        boolean hit = ArenaServer.damage(owner, host, Math.max(1, amount * 0.45),
                str(e, "damageKey", "magic"), false, skillId);
        if (!hit || PARASITES.get(owner.getUUID()) != ride || !liveHost(owner, host)) {
            PARASITES.remove(owner.getUUID(), ride);
            return hit;
        }
        Vec3 perch = perch(host);
        ServerMotion.commitCarried(owner, perch, Vec3.ZERO);
        if (!statusKey.isEmpty()) {
            ArenaStatuses.apply(owner, host, statusKey, 0, ride.statusTicks, 1, "", 1, false, now);
        }
        ArenaServer.fxOn(owner, host, "hit:endermite", perch, Vec3.ZERO, EngineClock.legacyTicksToEngine(10));
        return true;
    }

    private static void dismountParasite(ServerPlayer rider, LivingEntity host) {
        Vec3 dir = rider.getLookAngle().multiply(1, 0, 1);
        if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
        dir = dir.normalize();
        Vec3 base = host != null && host.level() == rider.level() && host.distanceToSqr(rider) < 9
                ? host.position() : rider.position();
        for (int step = 7; step >= 0; step--) {
            Vec3 safe = findFloorSpot(rider, base.add(dir.scale(step * .3)), null);
            if (ServerMotion.canPlace(rider, safe) && ServerMotion.commitWallBlink(rider, safe, ArenaServer.inputSequence(rider))) break;
        }
    }

    // -------------------------------------------------------------------------
    // 2. Camel Husk: Caravan Mount (Ally Rescue Carry)
    // -------------------------------------------------------------------------
    private static boolean castCaravanMount(ServerPlayer owner, String skillId, JsonObject e,
                                            double amount, long now) {
        double radius = Math.clamp(num(e, "radius", 4.5), 1.5, 10.0);
        int legacyDuration = Math.clamp(integer(e, "duration", 44), 10, 120);
        ServerPlayer ally = carried(owner) ? null : owner.level().players().stream()
                .filter(p -> p != owner && alliedHero(owner, p) && !carried(p)
                        && ArenaGeometry.centerInRange(owner, p, radius, false)
                        && ServerMotion.canPlace(p, owner.position().add(0, 1.35, 0)))
                .min(Comparator.<ServerPlayer>comparingDouble(p -> p.getHealth() / Math.max(1f, p.getMaxHealth()))
                        .thenComparingDouble(p -> ArenaGeometry.centerDistanceSqr(owner, p)).thenComparingInt(ServerPlayer::getId))
                .orElse(null);
        String shelterStatus = str(e, "statusKey", "");
        if (ally != null) {
            CARAVANS.put(owner.getUUID(), new CaravanRide(
                    owner, ally, skillId, Math.max(20, amount),
                    now + EngineClock.legacyTicksToEngine(legacyDuration)));
            if (!shelterStatus.isEmpty()) {
                ArenaStatuses.apply(owner, ally, shelterStatus, 0, legacyDuration, 1, "", 1, false, now);
            }
            ArenaStatuses.clearSlows(ally);
            ServerMotion.commitCarried(ally, owner.position().add(0, 1.35, 0), Vec3.ZERO);
            ArenaStatuses.shield(owner, owner, Math.max(20, amount * 0.65), legacyDuration + 20,
                    "timed", 0, 1, now, skillId, "", "universal", "replace", false, false);
            ArenaServer.fxOn(owner, ally, "hit:camel_husk", owner.position().add(0, 1.3, 0), Vec3.ZERO,
                    EngineClock.legacyTicksToEngine(12));
            return true;
        }
        // Solo fallback: desert palanquin barrier on Camel Husk itself.
        return ArenaStatuses.shield(owner, owner, Math.max(30, amount * 1.15), legacyDuration + 30,
                "timed", 0, 1, now, skillId, "", "universal", "replace", false, false);
    }

    /**
     * Explicit tunnel entry interaction: standing near either mouth of a paired Silverfish tunnel
     * and clicking starts a crisp 0.45s burrow channel before emerging at the linked exit!
     */
    public static boolean tryInteractTunnel(ServerPlayer player, long now) {
        if (player == null || !available(player) || carried(player)) return false;
        if (TUNNEL_CHANNELS.containsKey(player.getUUID())) return true;
        if (now < TUNNEL_COOLDOWN.getOrDefault(player.getUUID(), 0L)) {
            double remMs = Math.max(100.0, EngineClock.ticksToMs(TUNNEL_COOLDOWN.get(player.getUUID()) - now));
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    String.format("暗道冷却中（剩余 %.1f 秒）", remMs / 1000.0)), true);
            return false;
        }
        for (List<TunnelNode> tunnels : TUNNELS.values()) {
            if (tunnels.size() != 2) continue;
            TunnelNode a = tunnels.get(0), b = tunnels.get(1);
            if (a.until <= now || b.until <= now || !alliedHero(a.owner, player)) continue;
            double da = player.position().distanceToSqr(a.pos);
            double db = player.position().distanceToSqr(b.pos);
            if (Math.min(da, db) <= TUNNEL_RADIUS * TUNNEL_RADIUS) {
                Vec3 entry = da <= db ? a.pos : b.pos;
                Vec3 dest = da <= db ? b.pos : a.pos;
                long finishAt = now + EngineClock.legacyTicksToEngine(9); // 0.45s smooth burrow channel!
                TUNNEL_CHANNELS.put(player.getUUID(), new TunnelChannel(a.owner, entry, dest, finishAt));
                EngineV2VisualEvents.area(a.owner, "silverfish_burrow", entry, 1.5, 9);
                player.level().playSound(null, entry.x, entry.y, entry.z,
                        net.minecraft.sounds.SoundEvents.WARDEN_DIG, net.minecraft.sounds.SoundSource.PLAYERS, 0.95f, 1.35f);
                player.level().playSound(null, entry.x, entry.y, entry.z,
                        net.minecraft.sounds.SoundEvents.GRAVEL_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 0.85f, 0.78f);
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("正在潜入蛀石暗道..."), true);
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // 3. Silverfish: Paired Stone Burrow Tunnels
    // -------------------------------------------------------------------------
    private static boolean castBurrowTunnel(ServerPlayer owner, String skillId, JsonObject e,
                                            Vec3 center, long now) {
        Vec3 spot = findFloorSpot(owner, owner.position(), null);
        if (!ServerMotion.canPlace(owner, spot)) return false;
        int legacyDuration = Math.clamp(integer(e, "duration", 800), 60, 2400);
        List<TunnelNode> list = TUNNELS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(node -> {
            if (node.until > now && node.pos.distanceToSqr(spot) >= 1.5 * 1.5) return false;
            endFx(owner, "tunnel", node.pos);
            return true;
        });
        if (list.size() >= 2) endFx(owner, "tunnel", list.remove(0).pos);
        fx(owner, "tunnel", spot, new Vec3(TUNNEL_RADIUS, 0, 0), legacyDuration);
        owner.level().playSound(null, spot.x, spot.y, spot.z,
                net.minecraft.sounds.SoundEvents.STONE_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.68f);
        owner.level().playSound(null, spot.x, spot.y, spot.z,
                net.minecraft.sounds.SoundEvents.GRAVEL_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 0.95f, 0.72f);
        owner.level().playSound(null, spot.x, spot.y, spot.z,
                net.minecraft.sounds.SoundEvents.WARDEN_DIG, net.minecraft.sounds.SoundSource.PLAYERS, 0.78f, 1.25f);
        list.add(new TunnelNode(owner, spot, now + EngineClock.legacyTicksToEngine(legacyDuration)));
        TUNNEL_COOLDOWN.merge(owner.getUUID(), now + EngineClock.legacyTicksToEngine(16), Math::max);
        ArenaServer.fx(owner, "hit:silverfish", spot.add(0, 0.2, 0), Vec3.ZERO, EngineClock.legacyTicksToEngine(20));
        return true;
    }

    // -------------------------------------------------------------------------
    // 4. Zombie: Corpse Plague Infection & Rotting Walker Raising
    // -------------------------------------------------------------------------
    private static boolean castCorpseInfect(ServerPlayer owner, String skillId, JsonObject e,
                                            LivingEntity target, double amount, long now) {
        LivingEntity victim = target != null && ArenaFields.recipient(owner, target, "enemy") ? target
                : nearestEnemy(owner, owner.position(), num(e, "radius", 3.6));
        if (victim == null || victim == owner) return false;
        int legacyTicks = Math.clamp(integer(e, "duration", 80), 20, 240);
        // The damage callback can kill synchronously. Publish the pending infection first.
        CorpsePlague mark = new CorpsePlague(owner, skillId, now + EngineClock.legacyTicksToEngine(legacyTicks));
        CorpsePlague previous = PLAGUE_MARKS.put(victim.getUUID(), mark);
        if (amount > 0 && !ArenaServer.damage(owner, victim, amount, str(e, "damageKey", "physical"), false, skillId)) {
            if (PLAGUE_MARKS.remove(victim.getUUID(), mark) && previous != null)
                PLAGUE_MARKS.put(victim.getUUID(), previous);
            return false;
        }
        if (PLAGUE_MARKS.get(victim.getUUID()) != mark) return true;
        String statusKey = str(e, "statusKey", "");
        if (!statusKey.isEmpty()) {
            ArenaStatuses.apply(owner, victim, statusKey, 0, legacyTicks, 1, "", 1, false, now);
        }
        return true;
    }

    static boolean eligiblePlague(boolean active, boolean sameArena, boolean enemy, boolean infected,
                                  double distanceSquared, int summons) {
        return active && sameArena && enemy && summons < 4 && (infected || distanceSquared <= 64);
    }

    static void onDefeat(LivingEntity dead) {
        if (dead == null || MatchUnits.building(dead) || MatchVision.isWard(dead) || ArenaSummons.temporary(dead)) return;
        if (!SOUL_DUELS.isEmpty()) for (var duel : List.copyOf(SOUL_DUELS.values())) {
            if (duel.opponent != dead) continue;
            ServerPlayer winner = duel.challenger;
            if (!finishDuel(duel)) continue;
            if (winner.isAlive() && winner.level() == dead.level()
                    && ArenaServer.now(winner) < duel.until && !MatchRooms.paused(winner)) {
                ArenaServer.heal(winner, winner, winner.getMaxHealth() * 0.18);
                ArenaServer.fx(winner, "kill:wither_skeleton", dead.position(), Vec3.ZERO,
                        EngineClock.legacyTicksToEngine(16));
            }
        }
        CorpsePlague plague = PLAGUE_MARKS.remove(dead.getUUID());
        if (!(dead.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        // A world can contain multiple matches and a practice area.
        MatchRoom deathRoom = MatchRooms.arena(dead);
        List<ServerPlayer> candidates = level.players();
        if (plague != null && candidates.contains(plague.caster)) {
            candidates = new ArrayList<>(candidates);
            candidates.remove(plague.caster);
            candidates.addFirst(plague.caster);
        }
        for (ServerPlayer candidate : candidates) {
            if (candidate == dead || !available(candidate)
                    || !"zombie".equals(ArenaServer.heroId(candidate)) || MatchRooms.paused(candidate)) continue;
            var combat = ArenaServer.combat(candidate);
            if (combat == null) continue;
            long local = ArenaServer.now(candidate);
            boolean infected = plague != null && plague.caster == candidate && local < plague.until;
            var summons = combat.skills().summons();
            if (!eligiblePlague(!ArenaStatuses.has(candidate, "break_passive") || infected,
                    MatchRooms.arena(candidate) == deathRoom, ArenaServer.hostilePair(candidate, dead),
                    infected, candidate.distanceToSqr(dead), summons.totalCount(local))) continue;
            raiseWalker(dead, candidate, infected ? plague.skillId : "lunge", summons, local);
            break;
        }
    }

    private static void raiseWalker(LivingEntity dead, ServerPlayer necromancer, String skillId, ArenaSummons summons, long now) {
        int lv = Math.max(1, ArenaServer.level(necromancer));
        JsonObject spec = new JsonObject();
        spec.addProperty("behavior", "attack");
        spec.addProperty("damageType", "physical");
        spec.addProperty("health", 145 + lv * 22);
        spec.addProperty("range", 11);
        spec.addProperty("intervalTicks", 18);
        spec.addProperty("hitSlow", 0.18);
        spec.addProperty("fireImmune", true);
        summons.create("minecraft:zombie", skillId,
                spec, dead.position(), 16 + lv * 3.2, 1, 160, now);
    }

    // -------------------------------------------------------------------------
    // 5. Zombie / Evoker / Spider: Consume or Detonate Owned Summons
    // -------------------------------------------------------------------------
    static boolean blastAppliesStatus(boolean hit, int previousHits, String statusKey) {
        return hit && previousHits == 0 && !statusKey.isEmpty();
    }

    private static boolean castConsumeSummonBlast(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                                  String skillId, JsonObject e, double amount, long now) {
        String mode = str(e, "mode", "detonate");
        double radius = Math.clamp(num(e, "radius", 3.0), 1.2, 8.0);
        String damageKey = str(e, "damageKey", "magic");
        String statusKey = str(e, "statusKey", "");
        int statusDuration = Math.clamp(integer(e, "statusDuration", 30), 10, 160);
        int maxCount = Math.clamp(integer(e, "maxCount", 4), 1, 6);

        if (mode.equals("devour")) {
            List<Vec3> eaten = summons.consumeUnits("", maxCount, now);
            int count = eaten.size();
            double healTotal = count == 0 ? amount * 0.45 : amount * (1.0 + 0.55 * (count - 1));
            ArenaServer.heal(owner, owner, Math.max(15, healTotal));
            double shockDamage = Math.max(15, amount * (count == 0 ? 0.65 : 0.85 + 0.30 * (count - 1)));
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), radius)) {
                boolean hit = !ArenaStatuses.blockSpell(owner, enemy)
                        && ArenaServer.damage(owner, enemy, shockDamage, damageKey, false, skillId);
                if (blastAppliesStatus(hit, 0, statusKey) && ArenaFields.recipient(owner, enemy, "enemy")) {
                    ArenaStatuses.apply(owner, enemy, statusKey, "mr_break".equals(statusKey) ? 14 : 0, statusDuration, 1, "", 1, false, now);
                }
            }
            if (count == 0) {
                int lv = Math.max(1, ArenaServer.level(owner));
                JsonObject spec = new JsonObject();
                spec.addProperty("behavior", "attack");
                spec.addProperty("damageType", "physical");
                spec.addProperty("health", 140 + lv * 20);
                spec.addProperty("range", 10);
                spec.addProperty("intervalTicks", 18);
                spec.addProperty("fireImmune", true);
                summons.create("minecraft:zombie", skillId, spec, owner.position(), 15 + lv * 3, 1, 140, now);
            }
            fx(owner, "summon_blast", owner.position(), new Vec3(radius, 0, 0), 16);
            ArenaServer.fx(owner, "hit:" + ArenaServer.heroId(owner), owner.position().add(0, 0.8, 0),
                    Vec3.ZERO, EngineClock.legacyTicksToEngine(12));
            return true;
        }

        boolean consume = bool(e, "consume", false);
        List<Vec3> origins = new ArrayList<>();
        if (consume) {
            origins.addAll(summons.consumeUnits("", maxCount, now));
        } else {
            for (Mob mob : summons.liveEntities("", false, now)) {
                if (origins.size() >= maxCount) break;
                origins.add(mob.position());
            }
        }
        if (origins.isEmpty()) return false;
        Map<UUID, Integer> hitCount = new HashMap<>();
        for (Vec3 blastCenter : origins) {
            fx(owner, "summon_blast", blastCenter, new Vec3(radius, 1, 0), 16);
            ArenaServer.fx(owner, "hit:" + ArenaServer.heroId(owner), blastCenter.add(0, 0.6, 0),
                    Vec3.ZERO, EngineClock.legacyTicksToEngine(10));
            for (LivingEntity enemy : enemiesInRadius(owner, blastCenter, radius)) {
                int prev = hitCount.getOrDefault(enemy.getUUID(), 0);
                double scale = prev == 0 ? 1.0 : (prev == 1 ? 0.45 : 0.20);
                hitCount.put(enemy.getUUID(), prev + 1);
                boolean hit = ArenaServer.damage(owner, enemy, Math.max(1, amount * scale), damageKey, false, skillId);
                if (blastAppliesStatus(hit, prev, statusKey) && ArenaFields.recipient(owner, enemy, "enemy")) {
                    ArenaStatuses.apply(owner, enemy, statusKey, "mr_break".equals(statusKey) ? 14 : 0, statusDuration, 1, "", 1, false, now);
                }
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // 6. Iron Golem: Bodyguard Damage-Interception Bond
    // -------------------------------------------------------------------------
    private static boolean castBodyguardBond(ServerPlayer owner, String skillId, JsonObject e,
                                             double amount, long now) {
        double radius = Math.clamp(num(e, "radius", 6.5), 2.0, 12.0);
        int legacyTicks = Math.clamp(integer(e, "duration", 80), 20, 200);
        double ratio = Math.clamp(num(e, "redirectRatio", 0.38), 0.15, 0.65);
        String statusKey = str(e, "statusKey", "");
        // Only one active partner per guardian, even with cooldowns disabled.
        for (BodyguardBond previous : List.copyOf(BODYGUARDS_BY_WARD.values()))
            if (previous.guardian == owner) breakBond(previous);
        ServerPlayer ward = lowestHealthAllyHero(owner, radius, false);
        if (ward != null) {
            BodyguardBond previous = BODYGUARDS_BY_WARD.get(ward.getUUID());
            if (previous != null) breakBond(previous);
            BODYGUARDS_BY_WARD.put(ward.getUUID(), new BodyguardBond(
                    owner, ward, ratio, now + EngineClock.legacyTicksToEngine(legacyTicks)));
            if (!statusKey.isEmpty()) {
                ArenaStatuses.apply(owner, ward, statusKey, 0, legacyTicks, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, owner, statusKey, 0, legacyTicks, 1, "", 1, false, now);
            }
            if (amount > 0) {
                ArenaStatuses.shield(owner, ward, amount, legacyTicks, "timed", 0, 1, now,
                        skillId, "", "universal", "replace", false, false);
            }
            ArenaServer.fxOn(owner, ward, "hit:iron_golem", ward.position().add(0, 1.0, 0), Vec3.ZERO,
                    EngineClock.legacyTicksToEngine(14));
            return true;
        }
        if (!statusKey.isEmpty()) {
            ArenaStatuses.apply(owner, owner, statusKey, 0, legacyTicks, 1, "", 1, false, now);
        }
        return ArenaStatuses.shield(owner, owner, Math.max(35, amount * 1.15), legacyTicks, "timed",
                0, 1, now, skillId, "", "universal", "replace", false, false);
    }

    // -------------------------------------------------------------------------
    // 7. Evoker: Totem of Undying Pact (Lethal Damage Interception)
    // -------------------------------------------------------------------------
    private static boolean castUndyingPact(ServerPlayer owner, String skillId, JsonObject e,
                                           double amount, long now) {
        double radius = Math.clamp(num(e, "radius", 7.5), 1.0, 16.0);
        int legacyTicks = Math.clamp(integer(e, "duration", 80), 20, 200);
        // The self-target in the catalog is the search origin, not a forced beneficiary.
        ServerPlayer beneficiary = lowestHealthAllyHero(owner, radius, true);
        if (beneficiary == null) return false;
        String totemStatus = str(e, "statusKey", "evoker_undying_totem_v19");
        String graceStatus = str(e, "graceStatusKey", "evoker_totem_grace_v19");
        UndyingPact previous = UNDYING_BY_TARGET.remove(beneficiary.getUUID());
        if (previous != null) ArenaStatuses.consumeStacksFrom(previous.caster, beneficiary, totemStatus, 1);
        if (!ArenaStatuses.apply(owner, beneficiary, totemStatus, 0, legacyTicks, 1, "", 1, false, now)) return false;
        UNDYING_BY_TARGET.put(beneficiary.getUUID(), new UndyingPact(
                owner, skillId, Math.max(80, amount), graceStatus, 20,
                now + EngineClock.legacyTicksToEngine(legacyTicks)));
        ArenaServer.fxOn(owner, beneficiary, "hit:evoker", beneficiary.position().add(0, 1.1, 0),
                Vec3.ZERO, EngineClock.legacyTicksToEngine(18));
        return true;
    }

    // -------------------------------------------------------------------------
    // 8. Magma Cube: Split Rebirth Core Passive
    // -------------------------------------------------------------------------
    private static boolean armSplitRebirth(ServerPlayer owner, long now) {
        return owner != null && owner.isAlive() && SPLIT_COOLDOWN.getOrDefault(owner.getUUID(), 0L) <= now;
    }

    // -------------------------------------------------------------------------
    // 9. Spider: Swap Position with Live Decoy + Dual Burst
    // -------------------------------------------------------------------------
    private static boolean castSwapDecoy(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                         String skillId, JsonObject e, double amount, long now) {
        Vec3 oldOwnerPos = owner.position();
        if (!str(e, "mode", "").equals("swap")) {
            boolean spider = ArenaServer.heroId(owner).equals("spider");
            JsonObject spec = new JsonObject();
            spec.addProperty("behavior", "decoy");
            spec.addProperty("fireImmune", true);
            spec.addProperty("appearance", "owner_costume");
            spec.addProperty("health", Math.max(120, owner.getMaxHealth() * .35));
            spec.addProperty("range", 8);
            int ticks = integer(obj(ArenaCatalog.snapshot().skill(ArenaServer.heroId(owner), skillId), "recast"),
                    "windowTicks", spider ? 70 : 80);
            if (spider) spec.addProperty("rushTicks", ticks);
            if (!summons.createSwapDecoy(skillId, spec, oldOwnerPos, ticks, now)) return false;
            if (spider) {
                double retreat = Math.clamp(num(e, "retreatDistance", 3.2), 0, 8);
                Vec3 back = owner.getLookAngle().multiply(1, 0, 1).normalize().scale(-retreat);
                for (int step = 8; step > 0; step--) {
                    Vec3 landing = findFloorSpot(owner, oldOwnerPos.add(back.scale(step / 8d)), null);
                    if (landing != null && skills.blinkTo(landing, now)) break;
                }
            }
            return true;
        }
        Mob decoy = summons.swapDecoy(skillId, now);
        if (decoy == null || decoy.level() != owner.level() || !ArenaStatuses.canDash(owner)
                || !owner.level().noCollision(decoy, decoy.getBoundingBox().move(oldOwnerPos.subtract(decoy.position())))
                || !ServerMotion.commitWallBlink(owner, decoy.position(), ArenaServer.inputSequence(owner))) return false;
        summons.relocateMob(decoy, oldOwnerPos, now);
        if (oldOwnerPos.distanceToSqr(owner.position()) > .0001) skills.trigger("skill_blink", null, now);
        double radius = Math.clamp(num(e, "radius", 2.8), 1.2, 6.0);
        String statusKey = str(e, "statusKey", "");
        Set<UUID> damaged = new HashSet<>();
        for (Vec3 burst : List.of(oldOwnerPos, owner.position())) {
            fx(owner, "swap", burst, new Vec3(radius, 0, 0), 16);
            ArenaServer.fx(owner, "hit:" + ArenaServer.heroId(owner), burst.add(0, .9, 0),
                    Vec3.ZERO, EngineClock.legacyTicksToEngine(10));
            for (LivingEntity enemy : enemiesInRadius(owner, burst, radius)) {
                if (!damaged.add(enemy.getUUID()) || ArenaStatuses.blockSpell(owner, enemy)) continue;
                if (amount > 0 && !ArenaServer.damage(owner, enemy, amount, str(e, "damageKey", "magic"), false, skillId)) continue;
                if (!statusKey.isEmpty() && ArenaFields.recipient(owner, enemy, "enemy")) {
                    ArenaStatuses.apply(owner, enemy, statusKey, statusKey.equals("slow") ? .35 : 0,
                            integer(e, "statusDuration", 30), 1, "", 1, false, now);
                }
            }
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // 10. Hoglin: Tusk Skewer Over-Shoulder Toss
    // -------------------------------------------------------------------------
    private static boolean castSkewerToss(ServerPlayer owner, String skillId, JsonObject e,
                                          LivingEntity victim, double amount, long now) {
        if (!ArenaFields.recipient(owner, victim, "enemy")) return false;
        Vec3 facing = owner.getLookAngle().multiply(1, 0, 1);
        if (facing.lengthSqr() < 1e-4) facing = victim.position().subtract(owner.position()).multiply(1, 0, 1);
        facing = facing.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : facing.normalize();
        double throwBehind = Math.clamp(num(e, "throwDistance", 2.5), 1.2, 4.5);
        Vec3 behind = findFloorSpot(owner, owner.position().subtract(facing.scale(throwBehind)), owner.position());
        if (amount > 0 && !ArenaServer.damage(owner, victim, amount, str(e, "damageKey", "physical"), false, skillId)) return false;
        if (!ArenaFields.recipient(owner, victim, "enemy") || !ArenaStatuses.canDisplace(victim)) return true;
        ServerMotion.grab(owner, victim, behind, Math.clamp(integer(e, "duration", 10), 4, 20), 1.65f);
        String statusKey = str(e, "statusKey", "");
        if (!statusKey.isEmpty()) {
            ArenaStatuses.apply(owner, victim, statusKey, .35, integer(e, "statusDuration", 30), 1, "", 1, false, now);
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // 11. Phantom: Sky Abduct (Nightmare Dive Drag on Sleeping/Isolated Prey)
    // -------------------------------------------------------------------------
    record AbductResult(boolean hit, boolean dragged) {}
    static double abductScale(boolean sleepingOrFeared, boolean isolated) {
        return sleepingOrFeared ? 1.30 : isolated ? 1.15 : 1.0;
    }

    static AbductResult abduct(ServerPlayer owner, String skillId, JsonObject e, LivingEntity target,
                               double amount, Vec3 direction) {
        if (!ArenaFields.recipient(owner, target, "enemy")) return new AbductResult(false, false);
        boolean sleepingOrFeared = ArenaStatuses.has(target, "sleep") || ArenaStatuses.has(target, "fear");
        boolean isolated = owner.level().players().stream().noneMatch(ally -> ally != target
                && heroInRoom(owner, ally) && !ArenaServer.hostilePair(ally, target)
                && ArenaGeometry.centerInRange(ally, target, 4.2, false));
        double scale = abductScale(sleepingOrFeared, isolated);
        if (amount <= 0 || !ArenaServer.damage(owner, target, amount * scale, str(e, "damageKey", "physical"), false, skillId))
            return new AbductResult(false, false);
        if (scale <= 1 || !ArenaFields.recipient(owner, target, "enemy") || !ArenaStatuses.canDisplace(target))
            return new AbductResult(true, false);
        Vec3 dir = direction.multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < 1e-4) return new AbductResult(true, false);
        Vec3 dragDest = findFloorSpot(owner, target.position().add(dir.scale(2.6)), target.position());
        boolean moved = dragDest.distanceToSqr(target.position()) > .01 && ServerMotion.grab(owner, target, dragDest, 9);
        if (moved) ArenaServer.fxOn(owner, target, "visual:v19_abduct", target.position(), dir,
                EngineClock.legacyTicksToEngine(14));
        return new AbductResult(true, moved);
    }

    // -------------------------------------------------------------------------
    // 12. Panda: Grit Damage Store & True-Damage Haymaker Release
    // -------------------------------------------------------------------------
    static void storePandaGrit(LivingEntity source, LivingEntity target, double healthDealt) {
        if (!(target instanceof ServerPlayer panda) || healthDealt <= 0 || source == null
                || !"panda".equals(ArenaServer.heroId(panda)) || !available(panda)
                || !ArenaServer.hostilePair(panda, source) || ArenaStatuses.has(panda, "break_passive")) return;
        GritPool pool = PANDA_GRIT.computeIfAbsent(panda.getUUID(), k -> new GritPool());
        long now = ArenaServer.now(panda);
        double before = pool.expired(now) ? 0 : pool.stored;
        pool.receive(healthDealt, panda.getMaxHealth(), now);
        if (pool.stored > before && pool.stored >= panda.getMaxHealth() * .35)
            ArenaSkills.confirmedPassive(panda, panda, now, true);
    }

    static double gritShield(int rank, double grit) {
        return 50 + (Math.clamp(rank, 1, 5) - 1) * 15 + grit;
    }

    static String punchContact(Vec3 dir, Vec3 rel, double length, double width) {
        return punchContact(dir, rel, length, width, 0, 0);
    }

    static String punchContact(Vec3 dir, Vec3 rel, double length, double width, double contact, double hitRadius) {
        double forward = rel.dot(dir);
        double lateral = Math.abs(rel.x * dir.z - rel.z * dir.x);
        if (forward >= 0 && forward <= length && lateral <= width * .5)
            return lateral <= width * .24 ? "true" : "physical";
        // Only the forward centre stripe converts damage to true damage.
        return dev.mobarena.fullmod.data.PlanarGeometry.sweepContact(rel.horizontalDistanceSqr(), contact, hitRadius)
                ? "physical" : null;
    }

    private static boolean castDamageStoreRelease(ServerPlayer owner, String skillId, JsonObject e,
                                                  int rank, double amount, long now) {
        double grit = storedGrit(owner, now);
        PANDA_GRIT.remove(owner.getUUID());
        double shieldValue = gritShield(rank, grit);
        int ticks = Math.clamp(integer(e, "duration", 60), 20, 120);
        // The shared shield pulse is aligned to room seconds. Reserve the last slice for
        // expiry so a punch just before a pulse cannot lose a full second of protection.
        ArenaStatuses.shield(owner, owner, shieldValue, ticks, "decay", shieldValue * 20 / (ticks + 20),
                1, now, skillId, "", "universal", "replace", false, false);
        Vec3 dir = Vec3.directionFromRotation(0, owner.getYRot()).normalize();
        Vec3 start = owner.position();
        double length = Math.clamp(num(e, "length", 4.8), 2.5, 8.0);
        double width = Math.clamp(num(e, "width", 2.8), 1.4, 5.0);
        double burst = amount + grit * .95;
        double contact = Math.clamp(num(e, "startSweepRadius", 0), 0, width * .5);
        AABB box = ArenaGeometry.searchBox(owner, start, start.add(dir.scale(length)), width * .5);
        for (LivingEntity enemy : owner.level().getEntitiesOfClass(LivingEntity.class, box,
                candidate -> ArenaFields.recipient(owner, candidate, "enemy"))) {
            String kind = punchContact(dir, enemy.position().subtract(start), length, width,
                    contact, ArenaGeometry.radius(enemy, false));
            if (kind == null || !ArenaCombatLayers.same(owner, enemy)
                    || !ArenaFields.sight(owner, start.add(0,.9,0), ArenaGeometry.actorCenter(owner, enemy))
                    || ArenaStatuses.blockSpell(owner, enemy)) continue;
            ArenaServer.damage(owner, enemy, burst, kind, false, skillId);
        }
        fx(owner, "grit", start, dir.scale(length).add(0, width, 0), 16);
        ArenaServer.fx(owner, "hit:panda", start.add(dir.scale(2.0)).add(0, 0.9, 0),
                dir, EngineClock.legacyTicksToEngine(12));
        return true;
    }

    // -------------------------------------------------------------------------
    // 13. Wither Skeleton: Soul Tether Duel Arena
    // -------------------------------------------------------------------------
    private static boolean finishDuel(SoulDuel duel) {
        if (!SOUL_DUELS.remove(duel.challenger.getUUID(), duel)) return false;
        if (available(duel.challenger))
            CombatSounds.skillById(duel.challenger, duel.skillId, "end", duel.center);
        endFx(duel.challenger, "duel", duel.center);
        ArenaStatuses.remove(duel.challenger, "wither_skeleton_duel_v19");
        return true;
    }

    private static boolean castSoulTetherDuel(ServerPlayer owner, String skillId, JsonObject e,
                                              LivingEntity target, double amount, long now) {
        LivingEntity victim = target != null && ArenaFields.recipient(owner, target, "enemy") ? target
                : nearestEnemy(owner, owner.position(), num(e, "radius", 5.2));
        if (victim == null || !victim.isAlive()) return false;
        int legacyTicks = Math.clamp(integer(e, "duration", 80), 30, 140);
        double arenaRadius = Math.clamp(num(e, "radius", 4.6), 3.0, 7.0);
        Vec3 midpoint = owner.position().add(victim.position()).scale(0.5);
        String witherKey = str(e, "statusKey", "");
        String duelStatus = str(e, "selfStatusKey", "");
        SoulDuel prior = SOUL_DUELS.get(owner.getUUID());
        if (prior != null) finishDuel(prior);
        SOUL_DUELS.put(owner.getUUID(), new SoulDuel(
                owner, victim, midpoint, arenaRadius,
                Math.clamp(num(e, "outsideReduction", 0.40), 0.15, 0.65),
                witherKey, now + EngineClock.legacyTicksToEngine(10),
                now + EngineClock.legacyTicksToEngine(legacyTicks), skillId, now));
        // Register before damage so a lethal opening strike counts as a duel victory.
        if (amount > 0 && !ArenaServer.damage(owner, victim, amount, str(e, "damageKey", "physical"), false, skillId)) {
            SOUL_DUELS.remove(owner.getUUID());
            return false;
        }
        if (!SOUL_DUELS.containsKey(owner.getUUID())) return true;
        CombatSounds.skillById(owner, skillId, "loop", midpoint);
        fx(owner, "duel", midpoint, new Vec3(arenaRadius, 0, 0), legacyTicks);
        if (!duelStatus.isEmpty()) {
            ArenaStatuses.apply(owner, owner, duelStatus, 0, legacyTicks, 1, "", 1, false, now);
        }
        if (!witherKey.isEmpty()) {
            ArenaStatuses.apply(owner, victim, witherKey, 0, legacyTicks, 1, "", 1, false, now);
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // 14. Witch: Tri-Potion Brew Cycle & Alchemical Phial Splash
    // -------------------------------------------------------------------------
    static String nextBrew(boolean frost, boolean nectar) {
        // Acid is also the unprimed potion. Pressing E must always switch Q.
        return frost ? BREW_NECTAR : nectar ? BREW_ACID : BREW_FROST;
    }

    private static boolean castBrewCycle(ServerPlayer owner, JsonObject e, double amount, long now) {
        int duration = Math.clamp(integer(e, "duration", 300), 60, 600);
        String next = nextBrew(ArenaStatuses.stacks(owner, BREW_FROST) > 0, ArenaStatuses.stacks(owner, BREW_NECTAR) > 0);
        ArenaStatuses.remove(owner, BREW_ACID);
        ArenaStatuses.remove(owner, BREW_FROST);
        ArenaStatuses.remove(owner, BREW_NECTAR);
        ArenaStatuses.apply(owner, owner, next, amount, duration, 1, "", 1, false, now);
        ArenaServer.fx(owner, "hit:witch", owner.position().add(0, 1.2, 0), Vec3.ZERO,
                EngineClock.legacyTicksToEngine(8));
        return true;
    }

    private static boolean castAlchemicalSplash(ServerPlayer owner, String skillId, JsonObject e,
                                                double amount, Vec3 center, long now) {
        if (center == null) return false;
        Vec3 impact = center;
        double radius = Math.clamp(num(e, "radius", 2.8), 1.4, 6.0);
        boolean frost = ArenaStatuses.stacks(owner, BREW_FROST) > 0;
        boolean nectar = !frost && ArenaStatuses.stacks(owner, BREW_NECTAR) > 0;
        AABB box = ArenaGeometry.searchBox(owner, impact, impact, radius);
        Vec3 origin = impact.add(0, .7, 0);
        double floor = ArenaCombatLayers.floor(owner, impact);
        for (LivingEntity enemy : owner.level().getEntitiesOfClass(LivingEntity.class, box,
                enemy -> ArenaFields.recipient(owner, enemy, "enemy")
                        && inSplash(owner, enemy, origin, floor, radius))) {
            double dmg = nectar ? amount * 0.80 : amount;
            if (ArenaStatuses.blockSpell(owner, enemy)
                    || !ArenaServer.damage(owner, enemy, dmg, "magic", false, skillId, false, origin)
                    || !ArenaFields.recipient(owner, enemy, "enemy")) continue;
            if (frost) {
                ArenaStatuses.apply(owner, enemy, "grounded", 0.35, 34, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, enemy, "slow", 0.36, 40, 1, "", 1, false, now);
            } else if (!nectar) {
                ArenaStatuses.apply(owner, enemy, "poison", Math.max(6, amount * 0.16), 60, 1, "", 1, false, now);
                String shredKey = str(e, "statusKey", "");
                if (!shredKey.isEmpty()) {
                    ArenaStatuses.apply(owner, enemy, shredKey, 16, 70, 1, "", 1, false, now);
                }
            }
        }
        if (nectar) {
            for (ServerPlayer ally : owner.level().getEntitiesOfClass(ServerPlayer.class, box,
                    p -> alliedHero(owner, p) && !splitting(p) && inSplash(owner, p, origin, floor, radius))) {
                ArenaServer.heal(owner, ally, amount * 0.92);
                ArenaStatuses.cleanse(ally, "soft");
            }
        }
        fx(owner, frost ? "brew_frost" : nectar ? "brew_nectar" : "brew_acid", impact, new Vec3(radius, 0, 0), 18);
        return true;
    }

    static boolean inSplash(ServerPlayer owner, LivingEntity target, Vec3 origin, double floor, double radius) {
        return target.position().subtract(origin).horizontalDistanceSqr() <= radius * radius
                && ArenaCombatLayers.same(floor, target)
                && ArenaFields.sight(owner, origin, ArenaGeometry.actorCenter(owner, target));
    }

    // -------------------------------------------------------------------------
    // 15. Breeze: Turbine Projectile-Reflecting Wind Curtain
    // -------------------------------------------------------------------------
    private static boolean castProjectileReflectField(ServerPlayer owner, String skillId, JsonObject e,
                                                      double amount, long now) {
        int legacyTicks = Math.clamp(integer(e, "duration", 36), 15, 100);
        double allyRadius = Math.clamp(num(e, "radius", 2.8), 1.5, 5.5);
        REFLECT_CURTAINS.put(owner.getUUID(), new ReflectCurtain(
                owner, skillId, Math.max(25, amount), allyRadius,
                now + EngineClock.legacyTicksToEngine(legacyTicks)));
        String statusKey = str(e, "statusKey", "");
        if (!statusKey.isEmpty()) {
            ArenaStatuses.apply(owner, owner, statusKey, 0, legacyTicks, 1, "", 1, false, now);
        }
        ArenaServer.fx(owner, "hit:breeze", owner.position().add(0, 1.0, 0), Vec3.ZERO,
                EngineClock.legacyTicksToEngine(legacyTicks));
        return true;
    }

    // -------------------------------------------------------------------------
    // 16. Piglin: Golden Coin Ricochet Anchor
    // -------------------------------------------------------------------------
    private static boolean castCoinToss(ServerPlayer owner, String skillId, JsonObject e,
                                        double amount, long now) {
        String mode = str(e, "mode", "toss");
        if (mode.equals("ricochet")) {
            GoldCoin coin = GOLD_COINS.remove(owner.getUUID());
            if (coin == null || coin.until <= now) return false;
            return triggerCoinRicochet(coin, now);
        }
        Vec3 forward = Vec3.directionFromRotation(0, owner.getYRot()).normalize();
        Vec3 origin = owner.position().add(0, 1.15, 0);
        Vec3 coinPos = origin.add(forward.scale(4.4));
        var wall = ArenaFields.clip(owner, origin, coinPos);
        if (wall.getType() != HitResult.Type.MISS) coinPos = ArenaGeometry.beforeWall(origin, wall.getLocation());
        int legacyTicks = Math.clamp(integer(e, "duration", 70), 20, 160);
        GoldCoin coin = new GoldCoin(owner, skillId, coinPos, amount,
                Math.clamp(num(e, "radius", 6.5), 3.0, 10.0),
                str(e, "statusKey", ""), now + EngineClock.legacyTicksToEngine(legacyTicks));
        GoldCoin previous = GOLD_COINS.put(owner.getUUID(), coin);
        if (previous != null) endFx(owner, "coin", previous.pos);
        fx(owner, "coin", coinPos, forward, legacyTicks);
        CombatSounds.skillById(owner, skillId, "impact", coinPos);
        return true;
    }

    static int coinPriority(boolean wanted, boolean hero) {
        return (wanted ? 0 : 2) + (hero ? 0 : 1);
    }

    static boolean triggersCoin(boolean basic, String skill) {
        return basic || "bolt".equals(skill);
    }

    private static boolean coinHit(GoldCoin coin, LivingEntity target, double scale) {
        return !ArenaStatuses.blockSpell(coin.owner, target)
                && !ArenaStatuses.interceptProjectile(coin.owner, target, coin.pos)
                && ArenaServer.damage(coin.owner, target, coin.damage * scale, "physical_projectile_critical_fixed",
                        false, coin.skillId, false, coin.pos);
    }

    private static boolean triggerCoinRicochet(GoldCoin coin, long now) {
        ServerPlayer owner = coin.owner;
        endFx(owner, "coin", coin.pos);
        if (!available(owner) || MatchRooms.paused(owner)) return false;
        double floor = ArenaCombatLayers.floor(owner, coin.pos);
        AABB box = ArenaGeometry.searchBox(owner, coin.pos, coin.pos, coin.radius);
        List<LivingEntity> candidates = owner.level().getEntitiesOfClass(LivingEntity.class, box,
                t -> ArenaFields.recipient(owner, t, "enemy") && inSplash(owner, t, coin.pos, floor, coin.radius));
        if (candidates.isEmpty()) return false;
        candidates.sort(Comparator.<LivingEntity>comparingInt(e ->
                        coinPriority(ArenaStatuses.hasFrom(e, "piglin_wanted_060", owner), e instanceof ServerPlayer))
                .thenComparingDouble(e -> e.position().subtract(coin.pos).horizontalDistanceSqr())
                .thenComparingInt(LivingEntity::getId));
        LivingEntity primary = candidates.get(0);
        Vec3 first = ArenaGeometry.actorCenter(owner, primary);
        fx(owner, "ricochet", coin.pos, first.subtract(coin.pos), 10);
        if (!coinHit(coin, primary, 1)) return false;
        if (!coin.armorBreakStatus.isEmpty() && ArenaFields.recipient(owner, primary, "enemy")) {
            ArenaStatuses.apply(owner, primary, coin.armorBreakStatus, 16, 70, 1, "", 1, false, now);
        }
        if (candidates.size() > 1) {
            LivingEntity second = candidates.get(1);
            fx(owner, "ricochet", coin.pos, ArenaGeometry.actorCenter(owner, second).subtract(coin.pos), 10);
            coinHit(coin, second, .55);
        }
        ArenaServer.resource(owner, 24);
        return true;
    }

    // -------------------------------------------------------------------------
    // Per-Tick Lifecycle Updates
    // -------------------------------------------------------------------------
    public static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        if (owner == null || !owner.isAlive() || MatchRooms.paused(owner)) return;
        UUID id = owner.getUUID();
        DragonRework.tick(owner, now);
        if (!available(owner)) return;
        boolean pulse = now % EngineClock.secondsToTicks(1) == 0;
        if (pulse && !PLAGUE_MARKS.isEmpty() && "zombie".equals(ArenaServer.heroId(owner)))
            PLAGUE_MARKS.values().removeIf(mark -> mark.caster == owner && now >= mark.until);
        GritPool grit = PANDA_GRIT.get(id);
        if (grit != null && grit.expired(now)) PANDA_GRIT.remove(id);
        GoldCoin coin = GOLD_COINS.get(id);
        if (coin != null && (coin.until <= now || coin.owner != owner)) GOLD_COINS.remove(id);

        // 1. Parasite ride update
        ParasiteAttach parasite = PARASITES.get(id);
        if (parasite != null) {
            LivingEntity host = parasite.host;
            Vec3 seat = perch(host);
            if (now >= parasite.until || !liveHost(owner, host)
                    || !ArenaStatuses.canMove(owner) || !ServerMotion.canPlace(owner, seat)) {
                PARASITES.remove(id);
                if (ArenaStatuses.canDash(owner)) dismountParasite(owner, host);
            } else {
                ServerMotion.commitCarried(owner, seat, Vec3.ZERO);
                if (parasite.bites.claim(now, parasite.until)) {
                    boolean hit = ArenaServer.damage(owner, host, parasite.tickDamage, "magic_periodic", false, parasite.skillId);
                    if (hit && !parasite.statusKey.isEmpty() && PARASITES.get(id) == parasite && liveHost(owner, host)) {
                        ArenaStatuses.apply(owner, host, parasite.statusKey, 0, parasite.statusTicks, 1, "", 1, false, now);
                    }
                }
            }
        }

        // 2. Camel Husk caravan ally carry update
        CaravanRide ride = CARAVANS.get(id);
        if (ride != null) {
            ServerPlayer passenger = ride.passenger;
            Vec3 seat = owner.position().add(0, 1.35, 0);
            boolean validRide = alliedHero(owner, passenger) && !passenger.isPassenger() && !passenger.isChangingDimension();
            if (now >= ride.until || !validRide || !ServerMotion.canPlace(passenger, seat)) {
                CARAVANS.remove(id);
                if (validRide) {
                    Vec3 dismount = findFloorSpot(passenger, owner.position().add(.9, 0, .9), owner.position());
                    if (!ServerMotion.canPlace(passenger, dismount)) dismount = owner.position();
                    if (ServerMotion.canPlace(passenger, dismount)) ServerMotion.commitCarried(passenger, dismount, Vec3.ZERO);
                    ArenaStatuses.shield(owner, passenger, ride.dismountShield, 60, "timed",
                            0, 1, now, ride.skillId, "", "universal", "replace", false, false);
                }
            } else {
                ServerMotion.commitCarried(passenger, seat, Vec3.ZERO);
            }
        }

        // 3. Silverfish paired burrow tunnels
        List<TunnelNode> tunnels = TUNNELS.get(id);
        if (tunnels != null && !tunnels.isEmpty()) {
            tunnels.removeIf(n -> n.until <= now);
            for (var it = tunnels.iterator(); it.hasNext();) {
                TunnelNode node = it.next();
                boolean enemyStanding = !enemiesInRadius(owner, node.pos, 1.45).isEmpty();
                node.enemyStandTicks = enemyStanding ? node.enemyStandTicks + 1 : 0;
                if (node.enemyStandTicks >= EngineClock.legacyTicksToEngine(20)) {
                    ArenaServer.fx(owner, "hit:silverfish", node.pos, Vec3.ZERO, EngineClock.legacyTicksToEngine(10));
                    endFx(owner, "tunnel", node.pos);
                    it.remove();
                } else if (pulse) {
                    fx(owner, "tunnel", node.pos, new Vec3(TUNNEL_RADIUS, 0, 0), remainingTicks(node.until, now));
                }
            }
            if (tunnels.size() == 2) {
                TunnelNode a = tunnels.get(0), b = tunnels.get(1);
                for (ServerPlayer player : owner.level().players()) {
                    if (!alliedHero(owner, player) || carried(player) || !available(player)) continue;
                    if (TUNNEL_CHANNELS.containsKey(player.getUUID())) continue;
                    double nearSq = Math.min(player.position().distanceToSqr(a.pos), player.position().distanceToSqr(b.pos));
                    // Touch / step-on auto-teleport (1.55m mouth contact) — zero LMB/RMB click required!
                    if (nearSq <= 1.55 * 1.55 && now >= TUNNEL_COOLDOWN.getOrDefault(player.getUUID(), 0L)) {
                        tryInteractTunnel(player, now);
                    }
                }
            }
        }

        // 3b. Active Silverfish burrow tunnel 0.45s channel completion
        TunnelChannel chan = TUNNEL_CHANNELS.get(id);
        if (chan != null) {
            if (!available(owner) || owner.position().distanceToSqr(chan.entryPos) > 2.8 * 2.8) {
                TUNNEL_CHANNELS.remove(id);
            } else if (now >= chan.finishAt) {
                TUNNEL_CHANNELS.remove(id);
                if (ServerMotion.tunnel(owner, chan.dest)) {
                    TUNNEL_COOLDOWN.put(id, now + EngineClock.secondsToTicks(6));
                    ArenaStatuses.apply(chan.owner, owner, "haste", 0.28, 30, 1, "", 1, false, now);
                    ArenaStatuses.shield(chan.owner, owner, 75, 40, "timed", 0, 1, now, "sidetrack", "", "universal", "replace", false, false);
                    EngineV2VisualEvents.area(chan.owner, "silverfish_unburrow", chan.dest, 1.8, 10);
                    owner.level().playSound(null, chan.dest.x, chan.dest.y, chan.dest.z,
                            net.minecraft.sounds.SoundEvents.WARDEN_EMERGE, net.minecraft.sounds.SoundSource.PLAYERS, 0.85f, 1.45f);
                    owner.level().playSound(null, chan.dest.x, chan.dest.y, chan.dest.z,
                            net.minecraft.sounds.SoundEvents.STONE_BREAK, net.minecraft.sounds.SoundSource.PLAYERS, 0.95f, 0.82f);
                    ArenaServer.fxOn(chan.owner, owner, "hit:silverfish", chan.dest, Vec3.ZERO,
                            EngineClock.legacyTicksToEngine(10));
                }
            }
        }

        // Every lease expires on its own participant's local clock, even in a quiet lane.
        BodyguardBond bond = BODYGUARDS_BY_WARD.get(id);
        if (bond != null && !bondValid(bond, now)) breakBond(bond);
        UndyingPact pact = UNDYING_BY_TARGET.get(id);
        if (pact != null && (pact.until <= now || !alliedHero(pact.caster, owner)
                || !ArenaStatuses.hasFrom(owner, "evoker_undying_totem_v19", pact.caster))) {
            UNDYING_BY_TARGET.remove(id);
            ArenaStatuses.consumeStacksFrom(pact.caster, owner, "evoker_undying_totem_v19", 1);
        }
        ReflectCurtain curtain = REFLECT_CURTAINS.get(id);
        if (curtain != null && (curtain.until <= now || curtain.owner != owner
                || !ArenaStatuses.hasFrom(owner, "breeze_wind_curtain_v19", owner))) {
            REFLECT_CURTAINS.remove(id);
            REFLECT_ICD.remove(id);
        } else if (curtain != null) {
            var shooters = REFLECT_ICD.get(id);
            if (shooters != null) shooters.values().removeIf(expiry -> expiry <= now);
        }

        // 4. Magma Cube split rebirth resolution
        SplitRebirthState split = SPLIT_STASIS.get(id);
        if (split != null && now < split.resolveAt) {
            owner.setHealth(1);
            return;
        }
        if (split != null && now >= split.resolveAt) {
            SPLIT_STASIS.remove(id);
            ArenaStatuses.remove(owner, "magma_split_stasis_v19");
            ArenaStatuses.refreshControl(owner);
            List<Vec3> surviving = skills.summons().consumeUnits("passive_split", 3, now);
            if (!surviving.isEmpty()) {
                owner.setHealth(rebirthHealth(owner.getMaxHealth(), surviving.size()));
                ArenaHitFeedback.heal(owner, owner, 1);
                for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 3.6)) {
                    ArenaServer.damage(owner, enemy, 55 + ArenaServer.level(owner) * 10, "magic", false, "passive");
                }
                fx(owner, "revive", owner.position(), new Vec3(3.6, 0, 0), 20);
                ArenaServer.fx(owner, "hit:magma_cube", owner.position().add(0, 0.7, 0), Vec3.ZERO,
                        EngineClock.legacyTicksToEngine(16));
            } else {
                // No second attack roll: the original, already mitigated lethal hit resolves
                // even after its shooter dies, leaves the room or was an environmental hazard.
                MatchRoom room = MatchRooms.room(owner);
                if (room == null || !room.down(owner, split.cause)) {
                    owner.setHealth(0);
                    owner.die(split.cause);
                }
                return;
            }
        }

        // 5. Wither Skeleton Soul Duel boundary leash
        SoulDuel duel = SOUL_DUELS.get(id);
        if (duel != null) {
            if (now >= duel.until || !duel.opponent.isAlive() || duel.opponent.level() != owner.level()) {
                finishDuel(duel);
            } else {
                if (pulse) fx(owner, "duel", duel.center, new Vec3(duel.radius, 0, 0), remainingTicks(duel.until, now));
                if (now > duel.started && (now - duel.started) % EngineClock.msToTicks(800) == 0)
                    CombatSounds.skillById(owner, duel.skillId, "loop", duel.center);
                Vec3 offset = duel.opponent.position().subtract(duel.center).multiply(1, 0, 1);
                if (offset.length() > duel.radius && now >= duel.nextSnap && ArenaStatuses.canDisplace(duel.opponent)) {
                    Vec3 pullBack = findFloorSpot(owner,
                            duel.center.add(offset.normalize().scale(duel.radius * 0.72)), duel.center);
                    ServerMotion.grab(owner, duel.opponent, pullBack, 6);
                    if (!duel.witherStatus.isEmpty()) {
                        ArenaStatuses.apply(owner, duel.opponent, duel.witherStatus, 0, 40, 1, "", 1, false, now);
                    }
                    SOUL_DUELS.put(id, new SoulDuel(owner, duel.opponent, duel.center, duel.radius,
                            duel.outsideReduction, duel.witherStatus,
                            now + EngineClock.legacyTicksToEngine(15), duel.until, duel.skillId, duel.started));
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Damage Pipeline Hooks (ArenaServer.resolveDamage)
    // -------------------------------------------------------------------------
    public static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                              String kind, boolean projectile, boolean periodic, String skill) {
        if (amount <= 0 || interceptDepth > 3) return amount;
        long now = ArenaServer.now(target);

        amount = DragonRework.modify(source, target, amount, periodic, skill);
        if (amount <= 0) return 0;

        // A. Endermite Parasite: host cannot swat the latched parasite off directly
        if (target instanceof ServerPlayer defender) {
            ParasiteAttach parasite = PARASITES.get(defender.getUUID());
            if (parasite != null && parasite.until > now && parasite.host == source && !periodic) {
                amount *= 0.25;
            }
        }

        if (projectile && !periodic && reflectProjectile(source, target)) return 0;

        // C. Wither Skeleton Soul Duel: outsider damage reduction
        if (target instanceof ServerPlayer duelist) {
            SoulDuel duel = SOUL_DUELS.get(duelist.getUUID());
            if (duel != null && duel.until > now && source != null && duelOutsider(source == duel.opponent,
                    source.position().subtract(duel.center).horizontalDistanceSqr(), duel.radius)) {
                amount *= (1.0 - duel.outsideReduction);
            }
        }

        // D. Iron Golem Bodyguard Bond: intercepts share of damage for bonded ward
        if (target instanceof ServerPlayer ward) {
            BodyguardBond bond = BODYGUARDS_BY_WARD.get(ward.getUUID());
            if (bond != null) {
                if (!bondValid(bond, now)) {
                    breakBond(bond);
                } else if (ArenaGeometry.centerInRange(bond.guardian, ward, 9, false)) {
                    double redirected = amount * bond.redirectRatio;
                    if (ArenaServer.transferDamage(bond.guardian, source, kind, redirected)) {
                        amount -= redirected;
                        ArenaSkills.confirmedPassive(bond.guardian, ward, now, false);
                    }
                    if (!bondValid(bond, now)) breakBond(bond);
                }
            }
        }
        return amount;
    }

    // Called at projectile contact before any on-hit status or charge shield, and also from
    // the damage adapter for native missiles which have no individual contact callback.
    static boolean reflectProjectile(LivingEntity source, LivingEntity target) {
        if (source == null || source == target || interceptDepth > 3 || REFLECT_CURTAINS.isEmpty()) return false;
        long now = ArenaServer.now(target);
        for (ReflectCurtain curtain : REFLECT_CURTAINS.values()) {
            if (curtain.owner.level() != target.level() || !available(curtain.owner)
                    || curtain.until <= ArenaServer.now(curtain.owner)
                    || !ArenaStatuses.hasFrom(curtain.owner, "breeze_wind_curtain_v19", curtain.owner)
                    || !ArenaServer.hostilePair(curtain.owner, source)
                    || MatchRooms.arena(curtain.owner) != MatchRooms.arena(source)) continue;
            boolean friendly = target instanceof ServerPlayer hero ? alliedHero(curtain.owner, hero)
                    : ArenaFields.recipient(curtain.owner, target, "ally") && MatchRooms.arena(curtain.owner) == MatchRooms.arena(target);
            if (friendly && ArenaGeometry.centerInRange(curtain.owner, target, curtain.allyRadius, false)) {
                if (MatchUnits.building(source) || !source.isAlive() || source.isRemoved()) return true;
                var shooters = REFLECT_ICD.computeIfAbsent(curtain.owner.getUUID(), unused -> new HashMap<>());
                if (reserveReflection(shooters, source.getUUID(), now)) {
                    interceptDepth++;
                    try {
                        ArenaServer.damage(curtain.owner, source, curtain.reflectDamage, "magic", false, curtain.skillId);
                        Vec3 push = source.position().subtract(curtain.owner.position()).multiply(1, 0, 1);
                        if (push.lengthSqr() > 1e-4 && source.isAlive() && ArenaStatuses.canDisplace(source)) {
                            Vec3 direction = push.normalize();
                            if (source instanceof ServerPlayer player) {
                                if (!MatchParticipant.waiting(player)) ServerMotion.impulse(player, direction, 0.38, 0, false);
                            } else {
                                var lane = MatchUnits.laneMotion(curtain.owner, source);
                                if (lane != null) lane.impulse(direction, 0.38, MotionCurve.DASH_ARC);
                                else {
                                    source.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(0.38))
                                            .add(0, EnginePhysics.scaleJumpPower(source.level(), .12f), 0));
                                    source.hurtMarked = true;
                                }
                            }
                        }
                        fx(curtain.owner, "reflect", target.position().add(0, 1.0, 0), push, 12);
                    } finally {
                        interceptDepth--;
                    }
                }
                return true;
            }
        }
        return false;
    }

    static boolean reserveReflection(Map<UUID, Long> shooters, UUID shooter, long now) {
        if (shooters.getOrDefault(shooter, 0L) > now) return false;
        shooters.put(shooter, now + EngineClock.legacyTicksToEngine(7));
        return true;
    }

    static boolean duelOutsider(boolean opponent, double distanceSquared, double radius) {
        return !opponent && distanceSquared > radius * radius;
    }

    static boolean guardHealthy(double current, double maximum) {
        return maximum > 0 && current >= maximum * .15;
    }

    private static boolean bondValid(BodyguardBond bond, long now) {
        return bond.until > now && bond.guardian != bond.ward && alliedHero(bond.guardian, bond.ward)
                && guardHealthy(bond.guardian.getHealth(), bond.guardian.getMaxHealth())
                && ArenaStatuses.hasFrom(bond.ward, "iron_golem_bond_v19", bond.guardian)
                && ArenaStatuses.hasFrom(bond.guardian, "iron_golem_bond_v19", bond.guardian);
    }

    private static void breakBond(BodyguardBond bond) {
        if (!BODYGUARDS_BY_WARD.remove(bond.ward.getUUID(), bond)) return;
        ArenaStatuses.consumeStacksFrom(bond.guardian, bond.ward, "iron_golem_bond_v19", 1);
        ArenaStatuses.consumeStacksFrom(bond.guardian, bond.guardian, "iron_golem_bond_v19", 1);
    }

    static boolean lethal(double damage, float health, float absorption, boolean bypassAbsorption) {
        return health > 0 && Double.isFinite(damage)
                && (float)Math.min(damage, 1_000_000) >= health + (bypassAbsorption ? 0 : absorption);
    }

    static float rebirthHealth(float maxHealth, int survivors) {
        return (float)(Math.max(0, maxHealth) * .16 * Math.clamp(survivors, 0, 3));
    }

    public static boolean interceptFatalDamage(DamageSource cause, LivingEntity target, double postMitigationAmount,
                                               boolean bypassAbsorption) {
        if (!(target instanceof ServerPlayer victim) || !lethal(postMitigationAmount, victim.getHealth(),
                victim.getAbsorptionAmount(), bypassAbsorption) || !available(victim)) return false;
        long now = ArenaServer.now(victim);

        // 1. Evoker Totem of Undying Pact
        UndyingPact pact = UNDYING_BY_TARGET.get(victim.getUUID());
        if (pact != null) {
            UNDYING_BY_TARGET.remove(victim.getUUID());
            if (pact.until > now && alliedHero(pact.caster, victim)
                    && ArenaStatuses.consumeStacksFrom(pact.caster, victim, "evoker_undying_totem_v19", 1)) {
                ArenaStatuses.cleanse(victim, "debuff");
                if (!bypassAbsorption) victim.setAbsorptionAmount(0);
                victim.setHealth(1.0f);
                ArenaServer.heal(pact.caster, victim, pact.healAmount);
                if (!pact.invulnStatus.isEmpty()) {
                    ArenaStatuses.apply(pact.caster, victim, pact.invulnStatus, 0,
                            pact.invulnLegacyTicks, 1, "", 1, false, now);
                }
                ArenaServer.fxOn(pact.caster, victim, "hit:evoker", victim.position().add(0, 1.1, 0),
                        Vec3.ZERO, EngineClock.legacyTicksToEngine(20));
                return true;
            }
        }


        // 2. Magma Cube Split Rebirth Passive
        if ("magma_cube".equals(ArenaServer.heroId(victim))
                && !ArenaStatuses.has(victim, "break_passive")
                && !SPLIT_STASIS.containsKey(victim.getUUID())
                && SPLIT_COOLDOWN.getOrDefault(victim.getUUID(), 0L) <= now) {
            var combat = ArenaServer.combat(victim);
            if (combat != null) {
                int lv = Math.max(1, ArenaServer.level(victim));
                JsonObject spec = new JsonObject();
                spec.addProperty("behavior", "guard");
                spec.addProperty("damageType", "magic");
                spec.addProperty("fireImmune", true);
                spec.addProperty("health", Math.max(95, victim.getMaxHealth() * 0.14));
                spec.addProperty("range", 6);
                spec.addProperty("intervalTicks", 16);
                if (!combat.skills().summons().create("minecraft:magma_cube", "passive_split",
                        spec, victim.position(), 14 + lv * 2.5, 3, 55, now)) return false;
                CombatSounds.heroAt(victim, "passive_proc", victim.position());
                SPLIT_COOLDOWN.put(victim.getUUID(), now + EngineClock.secondsToTicks(150));
                SPLIT_STASIS.put(victim.getUUID(), new SplitRebirthState(
                        victim, cause, now + EngineClock.legacyTicksToEngine(50)));
                victim.setHealth(1.0f);
                if (!bypassAbsorption) victim.setAbsorptionAmount(0);
                ServerMotion.cancel(victim);
                victim.setDeltaMovement(Vec3.ZERO);
                victim.hurtMarked = true;
                combat.stop();
                combat.skills().interruptChannelByAction(now);
                MatchRooms.cancelRecall(victim);
                ArenaStatuses.cleanse(victim, "debuff");
                ArenaStatuses.apply(victim, victim, "magma_split_stasis_v19", 0, 50, 1, "", 1, true, now);
                ArenaServer.fx(victim, "hit:magma_cube", victim.position().add(0, 0.6, 0),
                        Vec3.ZERO, EngineClock.legacyTicksToEngine(20));
                return true;
            }
        }
        return false;
    }

    public static void onDamageDealt(ServerPlayer source, LivingEntity target, double healthDealt,
                                     String kind, boolean basic, String skill) {
        if (healthDealt <= 0) return;
        DragonRework.hit(source, target, healthDealt, kind, basic, skill);
        GoldCoin coin = GOLD_COINS.get(source.getUUID());
        if (coin == null || coin.owner != source || coin.skillId.equals(skill) || !triggersCoin(basic, skill)
                || !"piglin".equals(ArenaServer.heroId(source)) || !ArenaServer.hostilePair(source, target)) return;
        long now = ArenaServer.now(source);
        if (coin.until <= now) {
            GOLD_COINS.remove(source.getUUID());
        } else if (inSplash(source, target, coin.pos, ArenaCombatLayers.floor(source, coin.pos), coin.radius)) {
            // Consume before damage callbacks. Other heroes' shields, redirects and passives remain active.
            GOLD_COINS.remove(source.getUUID());
            triggerCoinRicochet(coin, now);
        }
    }

    // -------------------------------------------------------------------------
    // Spatial & Targeting Helpers
    // -------------------------------------------------------------------------
    static List<LivingEntity> enemiesInRadius(ServerPlayer owner, Vec3 center, double radius) {
        double r2 = radius * radius;
        AABB box = ArenaGeometry.searchBox(owner, center, center, radius);
        return owner.level().getEntitiesOfClass(LivingEntity.class, box,
                candidate -> ArenaFields.recipient(owner, candidate, "enemy")
                        && candidate.position().distanceToSqr(center) <= r2
                        && ArenaFields.sight(owner, center.add(0, 0.7, 0), candidate.getBoundingBox().getCenter()));
    }

    static LivingEntity nearestEnemy(ServerPlayer owner, Vec3 center, double radius) {
        return enemiesInRadius(owner, center, radius).stream()
                .min(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof ServerPlayer))
                        .thenComparingDouble(e -> e.position().distanceToSqr(center)))
                .orElse(null);
    }

    private static ServerPlayer lowestHealthAllyHero(ServerPlayer owner, double radius, boolean includeSelf) {
        return owner.level().getEntitiesOfClass(ServerPlayer.class, ArenaGeometry.searchBox(owner, owner.position(), owner.position(), radius),
                        p -> (includeSelf || p != owner) && alliedHero(owner, p) && !splitting(p)
                                && ArenaGeometry.centerInRange(owner, p, radius, false))
                .stream()
                .min(Comparator.<ServerPlayer>comparingDouble(p -> p.getHealth() / Math.max(1.0f, p.getMaxHealth()))
                        .thenComparingInt(ServerPlayer::getId))
                .orElse(null);
    }

    private static boolean alliedHero(ServerPlayer owner, ServerPlayer partner) {
        if (owner.level() != partner.level() || !available(owner) || !available(partner)) return false;
        if (owner == partner) return true;
        var room = MatchRooms.room(owner);
        if (room != MatchRooms.room(partner)) return false;
        return room != null ? room.active() && room.side(owner) >= 0 && room.side(owner) == room.side(partner)
                : owner.isAlliedTo(partner);
    }

    static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && !player.hasDisconnected()
                && !MatchParticipant.waiting(player) && ArenaServer.active(player);
    }

    static Vec3 tunnelDestination(Vec3 feet, Vec3 a, Vec3 b, long readyAt, long now) {
        if (now < readyAt) return null;
        double first = feet.distanceToSqr(a), second = feet.distanceToSqr(b);
        return Math.min(first, second) <= 1.5 * 1.5 ? (first <= second ? b : a) : null;
    }

    static Vec3 findFloorSpot(ServerPlayer owner, Vec3 guess, Vec3 fallback) {
        if (!MotionCurve.finite(guess) || !owner.level().hasChunkAt(BlockPos.containing(guess))) return fallback;
        var floor = ArenaFields.clip(owner, guess.add(0, 1.4, 0), guess.add(0, -2.6, 0));
        if (floor.getType() != HitResult.Type.MISS && floor.getDirection() == Direction.UP) {
            Vec3 candidate = new Vec3(guess.x, floor.getLocation().y + 0.02, guess.z);
            if (owner.level().noCollision(owner, owner.getBoundingBox().move(candidate.subtract(owner.position())))) {
                return candidate;
            }
        }
        return fallback;
    }
}
