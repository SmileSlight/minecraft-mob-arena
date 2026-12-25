package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.EngineV2Mechanics.*;

/**
 * Engine V2 Module 3: Blade Soldiers, Graves, Tripwires, Grey Health, Healing Theft, Flowers/Berserk & Alchemy.
 * Covers: evoker, zombie, cave_spider, drowned, husk, bee, witch.
 */
final class EngineV2SquadsBiomes {
    // ---- Evoker ----
    private static final class BladeSoldier {
        Vec3 pos;
        long until;
        BladeSoldier(Vec3 pos, long until) { this.pos = pos; this.until = until; }
    }
    private record PendingJaw(List<Vec3> targets, double dmg, String skillId, long fireAt) {}
    private static final Map<UUID, List<BladeSoldier>> SOLDIERS = new HashMap<>();
    private static final Map<UUID, List<PendingJaw>> JAWS = new HashMap<>();

    // ---- Zombie ----
    private static final class ZombieState {
        final List<Vec3> graves = new ArrayList<>();
        int minionCounter;
        long abominationUntil;
    }
    private static final Map<UUID, ZombieState> ZOMBIES = new HashMap<>();

    // ---- Cave Spider ----
    private record SilkWire(Vec3 a, Vec3 b, double dmg, String skillId, long until) {}
    private static final Map<UUID, List<SilkWire>> SILK_WIRES = new HashMap<>();

    // ---- Drowned ----
    private static final class DrownedState {
        double greyHealth;
        long swimUntil;
        long phantomReturnAt;
        Vec3 phantomOrigin;
        double phantomDmg;
        long pendingXAt;
        Vec3 pendingXPos;
        double pendingXExec;
        long recastUntil;
        int ultRank;
    }
    private static final Map<UUID, DrownedState> DROWNEDS = new HashMap<>();

    // ---- Husk ----
    private static final class SandVortex {
        Vec3 pos;
        long born;
        long until;
        long nextTick;
        double tickDmg;
        String skillId;
    }
    private record Sandstorm(Vec3 pos, long until, long nextTick, double tickDmg, int rank, String skillId) {}
    private static final Map<UUID, List<SandVortex>> VORTICES = new HashMap<>();
    private static final Map<UUID, Sandstorm> SANDSTORMS = new HashMap<>();

    // ---- Bee ----
    private static final class BeeState {
        int pollenStacks;
        final List<Vec3> flowers = new ArrayList<>();
        long nextFlowerAt;
        final List<BeeHive> hives = new ArrayList<>();
        final Map<UUID, Integer> empowerHits = new HashMap<>();
    }
    private static final class BeeHive {
        final Vec3 pos;
        final long born;
        final double minHeal;
        final double maxHeal;
        BeeHive(Vec3 pos, long born, double minHeal, double maxHeal) {
            this.pos = pos; this.born = born; this.minHeal = minHeal; this.maxHeal = maxHeal;
        }
    }
    private static final Map<UUID, BeeState> BEES = new HashMap<>();

    // ---- Witch ----
    private record AlchPuddle(String element, Vec3 pos, long until, long nextTick, double power, String skillId) {}
    private record Cauldron(Vec3 pos, long until, long nextTick, double dmg, double heal, String skillId) {}
    private static final Map<UUID, List<AlchPuddle>> PUDDLES = new HashMap<>();
    private static final Map<UUID, Cauldron> CAULDRONS = new HashMap<>();

    private EngineV2SquadsBiomes() {}

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons, String id,
                                 JsonObject e, LivingEntity target, double amount, int rank,
                                 Vec3 center, boolean passive, long now, Vec3 origin) {
        String type = str(e, "type", "");
        return switch (type) {
            case "evoker_summon_soldier" -> castEvokerW(owner, id, rank, center, now);
            case "evoker_command_charge" -> castEvokerQ(owner, id, rank, center, now);
            case "evoker_jaw_intersect" -> castEvokerE(owner, id, rank, center, now);
            case "zombie_grave_raise" -> castZombieQRaise(owner, summons, id, rank, now);
            case "zombie_flesh_abomination" -> castZombieR(owner, summons, id, rank, center, now);
            case "cave_twin_fang" -> castCaveQ(owner, skills, id, rank, target, center, now);
            case "cave_wall_tripwire" -> castCaveE(owner, id, rank, center, now);
            case "cave_petrify_cone" -> castCaveR(owner, id, rank, center, now);
            case "drowned_harpoon_pull" -> castDrownedQ(owner, id, rank, center, now);
            case "drowned_tidal_swim" -> castDrownedW(owner, id, now);
            case "drowned_phantom_dash" -> castDrownedE(owner, id, rank, center, now);
            case "drowned_x_execute" -> castDrownedR(owner, id, rank, center, now);
            case "husk_quicksand_vortex" -> castHuskW(owner, id, rank, center, now);
            case "husk_sand_pool" -> castHuskE(owner, id, rank, center, now);
            case "husk_sandstorm_domain" -> castHuskR(owner, id, rank, now);
            case "bee_binding_sting" -> castBeeQ(owner, id, rank, center, now);
            case "bee_ripening_hive" -> castBeeW(owner, id, rank, center, now);
            case "bee_pollen_shield" -> castBeeE(owner, id, rank, center, now);
            case "bee_berserk_cloud" -> castBeeR(owner, id, rank, center, now);
            case "witch_alch_puddle" -> castWitchVial(owner, id, str(e, "element", "toxic"), rank, center, now);
            case "witch_cauldron_brew" -> castWitchR(owner, id, rank, center, now);
            default -> false;
        };
    }

    // =========================================================================
    // 1. EVOKER: Azir-style Untargetable Vex Blade Soldiers
    // =========================================================================
    private static boolean castEvokerW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 8.0)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        at = findFloorSpot(owner, at, at);
        var list = SOLDIERS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(s -> s.until <= now);
        while (list.size() >= 3) list.remove(0);
        list.add(new BladeSoldier(at, now + sec(9.0)));
        double dmg = 40 + (rank - 1) * 15 + ap(owner) * 0.30;
        EngineV2VisualEvents.area(owner, "evoker_soldier", at, 1.8, 180);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 1.8)) {
            ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
        }
        return true;
    }

    private static boolean castEvokerQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        var list = SOLDIERS.get(owner.getUUID());
        if (list == null) return false;
        list.removeIf(s -> s.until <= now);
        if (list.isEmpty()) return false;
        Vec3 dest = center != null ? clampReach(owner.position(), center, 10.5)
                : owner.position().add(aimDir(owner, null).scale(8.0));
        dest = findFloorSpot(owner, dest, dest);
        double dmg = 70 + (rank - 1) * 25 + ap(owner) * 0.58;
        Set<UUID> hit = new HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            BladeSoldier s = list.get(i);
            Vec3 end = dest.add((i - (list.size() - 1) * 0.5) * 1.1, 0, 0);
            EngineV2VisualEvents.beam(owner, "evoker_charge", s.pos.add(0, 0.7, 0), end.add(0, 0.7, 0), 12);
            for (LivingEntity enemy : enemiesOnLine(owner, s.pos, end, 1.25)) {
                double scale = hit.add(enemy.getUUID()) ? 1.0 : 0.30;
                ArenaServer.damage(owner, enemy, dmg * scale, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "slow", 0.28, 30, 1, "", 1, false, now);
            }
            s.pos = end;
        }
        return true;
    }

    private static boolean castEvokerE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        var list = SOLDIERS.getOrDefault(owner.getUUID(), List.of()).stream().filter(s -> s.until > now).toList();
        List<Vec3> targets = new ArrayList<>();
        if (list.isEmpty()) {
            targets.add(owner.position().add(aimDir(owner, center).scale(6.5)));
        } else {
            for (BladeSoldier s : list) targets.add(s.pos);
        }
        double dmg = 75 + (rank - 1) * 30 + ap(owner) * 0.65;
        JAWS.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>())
                .add(new PendingJaw(targets, dmg, id, now + sec(0.30)));
        for (Vec3 t : targets) EngineV2VisualEvents.beam(owner, "evoker_jaw_warn", owner.position().add(0, 0.2, 0), t.add(0, 0.2, 0), 6);
        return true;
    }

    // =========================================================================
    // 2. ZOMBIE: Yorick Graves & Flesh Abomination
    // =========================================================================
    private static ZombieState zombie(ServerPlayer owner) {
        return ZOMBIES.computeIfAbsent(owner.getUUID(), k -> new ZombieState());
    }

    private static boolean castZombieQRaise(ServerPlayer owner, ArenaSummons summons, String id, int rank, long now) {
        ZombieState z = zombie(owner);
        int count = Math.min(4, z.graves.size());
        if (count <= 0) return false;
        JsonObject spec = new JsonObject();
        spec.addProperty("behavior", "guard");
        spec.addProperty("damageType", "physical");
        spec.addProperty("health", 85 + lv(owner) * 14);
        spec.addProperty("range", 8);
        spec.addProperty("intervalTicks", 18);
        for (int i = 0; i < count; i++) {
            Vec3 pos = z.graves.remove(0);
            summons.create("minecraft:zombie", "zombie_ghoul", spec, pos, 22 + rank * 6 + ad(owner) * 0.25, 1, 240, now);
            EngineV2VisualEvents.area(owner, "zombie_grave_raise", pos, 1.4, 12);
        }
        return true;
    }

    private static boolean castZombieR(ServerPlayer owner, ArenaSummons summons, String id, int rank, Vec3 center, long now) {
        ZombieState z = zombie(owner);
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(4.5));
        double dmg = 130 + (rank - 1) * 65 + bonusAd(owner) * 0.80;
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.8)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
        }
        int ghouls = summons.consumeUnits("zombie_ghoul", 4, now).size();
        int graves = z.graves.size();
        z.graves.clear();
        int fused = ghouls + graves;
        JsonObject spec = new JsonObject();
        spec.addProperty("behavior", "guard");
        spec.addProperty("damageType", "magic");
        spec.addProperty("health", (380 + rank * 140) * (1.0 + fused * 0.15));
        spec.addProperty("range", 9);
        spec.addProperty("intervalTicks", 16);
        summons.create("minecraft:husk", "flesh_abomination", spec, owner.position().add(dir.scale(2.0)),
                38 + rank * 18 + ad(owner) * 0.35, 1, 320, now);
        z.abominationUntil = now + sec(16.0);
        EngineV2VisualEvents.area(owner, "zombie_abomination", owner.position().add(dir.scale(2.0)), 2.8, 24);
        return true;
    }

    // =========================================================================
    // 3. CAVE SPIDER: Cassiopeia Twin Fang, Wall Tripwire & Petrify Gaze Cone
    // =========================================================================
    private static boolean castCaveQ(ServerPlayer owner, ArenaSkills skills, String id, int rank,
                                     LivingEntity target, Vec3 center, long now) {
        LivingEntity victim = (target != null && ArenaFields.recipient(owner, target, "enemy")
                && distSqr(owner, owner.position(), target.position()) <= 4.0 * 4.0)
                ? target : nearestEnemy(owner, center != null ? center : owner.position(), 3.6);
        if (victim == null) return false;
        boolean poisoned = ArenaStatuses.stacks(victim, "poison") > 0;
        double dmg = 42 + (rank - 1) * 14 + ap(owner) * 0.35 + bonusAd(owner) * 0.25;
        if (poisoned) dmg += 28 + (rank - 1) * 12 + ap(owner) * 0.30;
        ArenaServer.damage(owner, victim, dmg, "magic", false, id);
        ArenaStatuses.apply(owner, victim, "poison", 8 + lv(owner) * 1.5, 80, 1, "", 1, false, now);
        if (poisoned) {
            if (skills != null) skills.reduceCooldown(id, 3.85, 0, now);
            ArenaServer.resource(owner, 8);
            ArenaStatuses.apply(owner, owner, "haste", 0.22, 30, 1, "", 1, false, now);
        }
        EngineV2VisualEvents.beam(owner, "cave_fang", owner.position().add(0, 0.5, 0), victim.getBoundingBox().getCenter(), 8);
        return true;
    }

    private static boolean castCaveE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 perp = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 anchor = center != null ? clampReach(owner.position(), center, 6.5) : owner.position().add(dir.scale(3.0));
        Vec3 a = anchor.add(perp.scale(-4.5));
        Vec3 b = anchor.add(perp.scale(4.5));
        var clipA = ArenaFields.clip(owner, anchor.add(0, 0.8, 0), a.add(0, 0.8, 0));
        if (clipA.getType() != HitResult.Type.MISS) a = clipA.getLocation();
        var clipB = ArenaFields.clip(owner, anchor.add(0, 0.8, 0), b.add(0, 0.8, 0));
        if (clipB.getType() != HitResult.Type.MISS) b = clipB.getLocation();
        var list = SILK_WIRES.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(w -> w.until <= now);
        while (list.size() >= 3) list.remove(0);
        double dmg = 70 + (rank - 1) * 25 + ap(owner) * 0.55;
        list.add(new SilkWire(a, b, dmg, id, now + sec(45.0)));
        EngineV2VisualEvents.beam(owner, "cave_tripwire", a.add(0, 0.5, 0), b.add(0, 0.5, 0), 900);
        return true;
    }

    private static boolean castCaveR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        double dmg = 120 + (rank - 1) * 60 + ap(owner) * 0.65;
        EngineV2VisualEvents.areaDir(owner, "cave_petrify_cone", owner.position(), dir.scale(6.5), 14);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 6.5)) {
            Vec3 to = enemy.position().subtract(owner.position()).multiply(1, 0, 1);
            if (to.lengthSqr() > 0.01 && to.normalize().dot(dir) < 0.72) continue;
            int stacks = ArenaStatuses.stacks(enemy, "poison");
            double bonus = stacks > 0 ? Math.max(0, enemy.getMaxHealth() - enemy.getHealth()) * (0.04 * stacks) : 0;
            ArenaServer.damage(owner, enemy, dmg + bonus, "magic", false, id);
            if (isFacing(enemy, owner.position())) {
                ArenaStatuses.apply(owner, enemy, "stun", 1, 24, 1, "", 1, false, now);
            } else {
                ArenaStatuses.apply(owner, enemy, "slow", 0.50, 30, 1, "", 1, false, now);
            }
        }
        return true;
    }

    // =========================================================================
    // 4. DROWNED: Pyke Grey Health, Harpoon, Phantom Stun & X-Execute
    // =========================================================================
    private static DrownedState drowned(ServerPlayer owner) {
        return DROWNEDS.computeIfAbsent(owner.getUUID(), k -> new DrownedState());
    }

    private static boolean castDrownedQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        double dist = center != null ? Math.sqrt(distSqr(owner, owner.position(), center)) : 7.5;
        double base = 75 + (rank - 1) * 30 + bonusAd(owner) * 0.65;
        if (dist <= 3.6) {
            // Tap stab (+15% dmg + 45% slow)
            Vec3 end = owner.position().add(dir.scale(3.8));
            EngineV2VisualEvents.beam(owner, "drowned_stab", owner.position().add(0, 0.8, 0), end.add(0, 0.8, 0), 8);
            for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.1)) {
                ArenaServer.damage(owner, enemy, base * 1.15, "physical", false, id);
                ArenaStatuses.apply(owner, enemy, "slow", 0.45, 24, 1, "", 1, false, now);
            }
            return true;
        }
        // Harpoon pull (10.5m)
        Vec3 start = owner.position().add(0, 0.8, 0);
        Vec3 end = start.add(dir.scale(10.5));
        List<LivingEntity> hits = enemiesOnLine(owner, start, end, 0.85);
        EngineV2VisualEvents.beam(owner, "drowned_harpoon", start, hits.isEmpty() ? end : hits.get(0).getBoundingBox().getCenter(), 10);
        if (!hits.isEmpty()) {
            LivingEntity first = hits.get(0);
            ArenaServer.damage(owner, first, base, "physical_projectile", false, id);
            Vec3 pullTo = first.position().add(owner.position().subtract(first.position()).multiply(1, 0, 1).normalize().scale(4.5));
            ServerMotion.grab(owner, first, pullTo, 8);
        }
        return true;
    }

    private static boolean castDrownedW(ServerPlayer owner, String id, long now) {
        DrownedState d = drowned(owner);
        d.swimUntil = now + sec(3.5);
        ArenaStatuses.apply(owner, owner, "camouflage", 1, 70, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "haste", 0.42, 70, 1, "", 1, false, now);
        EngineV2VisualEvents.on(owner, owner, "drowned_swim", owner.position(), Vec3.ZERO, 70);
        return true;
    }

    private static boolean castDrownedE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        DrownedState d = drowned(owner);
        Vec3 origin = owner.position();
        Vec3 dir = aimDir(owner, center);
        d.phantomOrigin = origin;
        d.phantomDmg = 80 + (rank - 1) * 30 + bonusAd(owner) * 0.80;
        d.phantomReturnAt = now + sec(1.0);
        ServerMotion.arenaDash(owner, dir, 5.2, 8, 0.12f, null);
        EngineV2VisualEvents.area(owner, "drowned_phantom", origin, 1.0, 20);
        return true;
    }

    private static boolean castDrownedR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        DrownedState d = drowned(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 7.5)
                : owner.position().add(aimDir(owner, null).scale(6.0));
        at = findFloorSpot(owner, at, at);
        int r = d.recastUntil > now ? Math.max(1, d.ultRank) : Math.clamp(rank, 1, 3);
        d.ultRank = r;
        d.pendingXPos = at;
        d.pendingXExec = 190 + (r - 1) * 100 + bonusAd(owner) * 0.80;
        d.pendingXAt = now + sec(0.42);
        EngineV2VisualEvents.area(owner, "drowned_x_warn", at, 2.8, 9);
        return true;
    }

    // =========================================================================
    // 5. HUSK: Healing Theft Aura, Expanding Quicksand, Sand Pool & Sandstorm
    // =========================================================================
    private static boolean castHuskW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 7.5)
                : owner.position().add(aimDir(owner, null).scale(5.0));
        at = findFloorSpot(owner, at, at);
        SandVortex v = new SandVortex();
        v.pos = at;
        v.born = now;
        v.until = now + sec(3.0);
        v.nextTick = now;
        v.tickDmg = 30 + (rank - 1) * 12 + bonusAd(owner) * 0.32;
        v.skillId = id;
        VORTICES.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>()).add(v);
        EngineV2VisualEvents.area(owner, "husk_quicksand", at, 3.6, 60);
        return true;
    }

    private static boolean castHuskE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(3.8)), from);
        ArenaStatuses.apply(owner, owner, "invulnerable", 1, 11, 1, "", 1, false, now);
        ServerMotion.arenaDash(owner, dir, 3.8, 11, 0f, null);
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.50;
        EngineV2VisualEvents.beam(owner, "husk_pool", from.add(0, 0.15, 0), dest.add(0, 0.15, 0), 12);
        for (LivingEntity enemy : enemiesOnLine(owner, from, dest, 1.35)) {
            if (ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) {
                ArenaServer.heal(owner, owner, dmg * 0.60);
            }
        }
        return true;
    }

    private static boolean castHuskR(ServerPlayer owner, String id, int rank, long now) {
        double tickDmg = 42 + (rank - 1) * 22 + bonusAd(owner) * 0.35;
        SANDSTORMS.put(owner.getUUID(), new Sandstorm(owner.position(), now + sec(5.0), now, tickDmg, Math.clamp(rank, 1, 3), id));
        EngineV2VisualEvents.area(owner, "husk_sandstorm", owner.position(), 6.5, 100);
        return true;
    }

    static void onPreventedHeal(LivingEntity victim, double prevented) {
        if (prevented <= 0 || !Double.isFinite(prevented)) return;
        for (var pl : victim.level().players()) {
            if (!(pl instanceof ServerPlayer husk)) continue;
            if (!"husk".equals(ArenaServer.heroId(husk)) || !available(husk)
                    || ArenaStatuses.has(husk, "break_passive")
                    || !ArenaServer.hostilePair(husk, victim)) continue;
            if (distSqr(husk, husk.position(), victim.position()) > 6.5 * 6.5) continue;
            float before = husk.getHealth();
            float missing = Math.max(0, husk.getMaxHealth() - before);
            double toHeal = Math.min(missing, prevented);
            double overflow = Math.max(0, prevented - toHeal);
            if (toHeal > 0) husk.heal((float) toHeal);
            if (overflow > 0) {
                double cap = husk.getMaxHealth() * 0.18;
                ArenaStatuses.shield(husk, husk, Math.min(cap, overflow), 80, "timed", 0, 1,
                        ArenaServer.now(husk), "passive", "husk_sand_shield", "universal", "stack", true, false);
            }
            EngineV2VisualEvents.beam(husk, "husk_siphon", victim.getBoundingBox().getCenter(), husk.getBoundingBox().getCenter(), 8);
            break;
        }
    }

    // =========================================================================
    // 6. BEE: Wildflowers, Binding Sting, Ripening Hives & Renata Berserk Cloud
    // =========================================================================
    private static BeeState bee(ServerPlayer owner) {
        return BEES.computeIfAbsent(owner.getUUID(), k -> new BeeState());
    }

    private static boolean castBeeQ(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(8.5));
        double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.55;
        List<LivingEntity> hits = enemiesOnLine(owner, start, end, 0.85);
        EngineV2VisualEvents.beam(owner, "bee_sting", start, hits.isEmpty() ? end : hits.get(0).getBoundingBox().getCenter(), 10);
        if (hits.isEmpty()) return true;
        LivingEntity first = hits.get(0);
        ArenaServer.damage(owner, first, dmg, "magic_projectile", false, id);
        ArenaStatuses.apply(owner, first, "slow", 0.45, 30, 1, "", 1, false, now);
        // Splash 4.2m behind first target: pin against 2nd enemy OR wall!
        Vec3 splashStart = first.position().add(0, 0.7, 0);
        Vec3 splashEnd = splashStart.add(dir.scale(4.2));
        var wall = ArenaFields.clip(owner, splashStart, splashEnd);
        LivingEntity second = enemiesOnLine(owner, splashStart, splashEnd, 0.95).stream()
                .filter(e -> e != first).findFirst().orElse(null);
        if (second != null) {
            ArenaServer.damage(owner, second, dmg, "magic", false, id);
            ArenaStatuses.apply(owner, first, "stun", 1, 23, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, second, "stun", 1, 23, 1, "", 1, false, now);
            EngineV2VisualEvents.beam(owner, "bee_bind", first.getBoundingBox().getCenter(), second.getBoundingBox().getCenter(), 20);
        } else if (wall.getType() != HitResult.Type.MISS) {
            ArenaStatuses.apply(owner, first, "stun", 1, 23, 1, "", 1, false, now);
            EngineV2VisualEvents.beam(owner, "bee_bind", first.getBoundingBox().getCenter(), wall.getLocation(), 20);
        }
        return true;
    }

    private static boolean castBeeW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BeeState b = bee(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 8.5)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        at = findFloorSpot(owner, at, at);
        while (b.hives.size() >= 3) b.hives.remove(0);
        double minH = 45 + (rank - 1) * 20 + ap(owner) * 0.30;
        double maxH = 95 + (rank - 1) * 40 + ap(owner) * 0.60;
        b.hives.add(new BeeHive(at, now, minH, maxH));
        EngineV2VisualEvents.area(owner, "bee_hive", at, 1.3, 600);
        return true;
    }

    private static boolean castBeeE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BeeState b = bee(owner);
        Vec3 pick = center != null ? center : owner.position();
        ServerPlayer ally = alliesInRadius(owner, owner.position(), 6.0, false).stream()
                .min(Comparator.comparingDouble(a -> distSqr(owner, a.position(), pick))).orElse(owner);
        if (ally != owner) {
            Vec3 stop = ally.position().add(owner.position().subtract(ally.position()).multiply(1, 0, 1).normalize().scale(1.1));
            ServerMotion.wallFlight(owner, findFloorSpot(owner, stop, ally.position()), 7, 0.4f);
        }
        double sh = 60 + (rank - 1) * 25 + ap(owner) * 0.38;
        ArenaStatuses.shield(owner, owner, sh, 50, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        if (ally != owner) ArenaStatuses.shield(owner, ally, sh, 50, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
        b.empowerHits.put(ally.getUUID(), 3);
        EngineV2VisualEvents.area(owner, "bee_pollen", ally.position(), 2.2, 16);
        return true;
    }

    private static boolean castBeeR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 end = owner.position().add(dir.scale(11.5));
        int durLegacy = 27 + (Math.clamp(rank, 1, 3) - 1) * 4; // 1.35 / 1.55 / 1.75s
        EngineV2VisualEvents.beam(owner, "bee_berserk_cloud", owner.position().add(0, 0.8, 0), end.add(0, 0.8, 0), 28);
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 3.1)) {
            ArenaStatuses.apply(owner, enemy, STATUS_BEE_BERSERK, 0.60, durLegacy, 1, "", 1, false, now);
        }
        return true;
    }

    // =========================================================================
    // 7. WITCH: Elemental Puddles, 3 Chemical Reactions & Amplifying Cauldron
    // =========================================================================
    private static boolean castWitchVial(ServerPlayer owner, String id, String element, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 9.2)
                : owner.position().add(aimDir(owner, null).scale(6.5));
        at = findFloorSpot(owner, at, at);
        double apVal = ap(owner);
        double power = switch (element) {
            case "frost" -> 50 + (rank - 1) * 20 + apVal * 0.42;
            case "nectar" -> 65 + (rank - 1) * 25 + apVal * 0.45;
            default -> 55 + (rank - 1) * 23 + apVal * 0.48;
        };
        // Direct impact
        if (element.equals("nectar")) {
            for (ServerPlayer ally : alliesInRadius(owner, at, 2.7, true)) {
                ArenaServer.heal(owner, ally, power);
                ArenaStatuses.apply(owner, ally, "haste", 0.22, 40, 1, "", 1, false, now);
            }
            for (LivingEntity enemy : enemiesInRadius(owner, at, 2.7)) {
                ArenaServer.damage(owner, enemy, power * 0.65, "magic", false, id);
            }
        } else {
            for (LivingEntity enemy : enemiesInRadius(owner, at, 2.7)) {
                ArenaServer.damage(owner, enemy, power, "magic", false, id);
                if (element.equals("toxic")) ArenaStatuses.apply(owner, enemy, "mr_break", 10 + rank * 2, 60, 1, "", 1, false, now);
                else ArenaStatuses.apply(owner, enemy, "slow", 0.36, 40, 1, "", 1, false, now);
            }
        }
        // Check Elemental Reaction against existing different-element puddle!
        var list = PUDDLES.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>());
        list.removeIf(p -> p.until <= now);
        AlchPuddle reacted = null;
        for (AlchPuddle p : list) {
            if (!p.element.equals(element) && distSqr(owner, p.pos, at) <= 3.6 * 3.6) {
                reacted = p;
                break;
            }
        }
        Cauldron cauldron = CAULDRONS.get(owner.getUUID());
        boolean inCauldron = cauldron != null && cauldron.until > now && distSqr(owner, cauldron.pos, at) <= 3.8 * 3.8;
        if (reacted != null) {
            list.remove(reacted);
            ArenaServer.resource(owner, 14);
            triggerAlchemyReaction(owner, element, reacted.element, inCauldron ? cauldron.pos : at,
                    inCauldron ? 3.8 : 2.9, inCauldron ? 1.5 : 1.0, id, now);
        } else {
            list.add(new AlchPuddle(element, at, now + sec(3.5), now + sec(1.0), power * 0.35, id));
            EngineV2VisualEvents.area(owner, "witch_puddle_" + element, at, 2.7, 70);
        }
        return true;
    }

    private static void triggerAlchemyReaction(ServerPlayer owner, String a, String b, Vec3 at,
                                               double radius, double mult, String id, long now) {
        Set<String> pair = Set.of(a, b);
        if (pair.contains("toxic") && pair.contains("nectar")) {
            // Swamp Gas Explosion + 50% Grievous
            double dmg = (95 + lv(owner) * 10 + ap(owner) * 0.65) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_swamp", at, radius, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, at, radius)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "grievous", 0.50, 70, 1, "", 1, false, now);
            }
        } else if (pair.contains("frost") && pair.contains("toxic")) {
            // Shatter Freeze 1.1s Stun + Magic Burst
            double dmg = (85 + lv(owner) * 8 + ap(owner) * 0.55) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_shatter", at, radius, 16);
            for (LivingEntity enemy : enemiesInRadius(owner, at, radius)) {
                ArenaServer.damage(owner, enemy, dmg, "magic", false, id);
                ArenaStatuses.apply(owner, enemy, "stun", 1, 22, 1, "", 1, false, now);
            }
        } else {
            // Frost + Nectar: Cleanse Soft CC + Shield Allies
            double shield = (95 + lv(owner) * 9 + ap(owner) * 0.55) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_balm", at, radius, 16);
            for (ServerPlayer ally : alliesInRadius(owner, at, radius, true)) {
                ArenaStatuses.cleanse(ally, "soft");
                ArenaStatuses.shield(owner, ally, shield, 60, "timed", 0, 1, now, id, "", "universal", "replace", false, false);
            }
        }
    }

    private static boolean castWitchR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 9.0)
                : owner.position().add(aimDir(owner, null).scale(6.0));
        at = findFloorSpot(owner, at, at);
        double dmg = 48 + (rank - 1) * 24 + ap(owner) * 0.32;
        double heal = 45 + (rank - 1) * 23 + ap(owner) * 0.30;
        CAULDRONS.put(owner.getUUID(), new Cauldron(at, now + sec(4.0), now, dmg, heal, id));
        EngineV2VisualEvents.area(owner, "witch_cauldron", at, 3.8, 80);
        return true;
    }

    // =========================================================================
    // Tick & Hooks
    // =========================================================================
    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        switch (ArenaServer.heroId(owner)) {
            case "evoker" -> tickEvoker(owner, now);
            case "cave_spider" -> tickCaveSpider(owner, now);
            case "drowned" -> tickDrowned(owner, now);
            case "husk" -> tickHusk(owner, now);
            case "bee" -> tickBee(owner, now);
            case "witch" -> tickWitch(owner, now);
        }
    }

    static void tickGlobalPlayer(ServerPlayer player, long now) {
        // Bee ripening hives & flowers check for allies/enemies
        if (BEES.isEmpty()) return;
        for (var entry : BEES.entrySet()) {
            var beeOwner = player.level().getServer().getPlayerList().getPlayer(entry.getKey());
            if (beeOwner == null || !available(beeOwner) || beeOwner.level() != player.level()) continue;
            BeeState b = entry.getValue();
            for (var it = b.hives.iterator(); it.hasNext();) {
                BeeHive h = it.next();
                if (distSqr(beeOwner, player.position(), h.pos) > 1.5 * 1.5) continue;
                if (alliedHero(beeOwner, player)) {
                    double mature = Math.clamp((now - h.born) / (double) sec(5.0), 0.0, 1.0);
                    ArenaServer.heal(beeOwner, player, h.minHeal + (h.maxHeal - h.minHeal) * mature);
                    ArenaStatuses.apply(beeOwner, player, "haste", 0.30, 36, 1, "", 1, false, now);
                    EngineV2VisualEvents.end(beeOwner, "bee_hive", h.pos);
                    it.remove();
                } else if (ArenaServer.hostilePair(beeOwner, player)) {
                    EngineV2VisualEvents.end(beeOwner, "bee_hive", h.pos);
                    it.remove();
                }
            }
        }
    }

    private static void tickEvoker(ServerPlayer owner, long now) {
        var list = SOLDIERS.get(owner.getUUID());
        if (list != null) list.removeIf(s -> s.until <= now || distSqr(owner, owner.position(), s.pos) > 14.5 * 14.5);
        var jaws = JAWS.get(owner.getUUID());
        if (jaws != null && !jaws.isEmpty()) {
            for (var it = jaws.iterator(); it.hasNext();) {
                PendingJaw j = it.next();
                if (now < j.fireAt) continue;
                it.remove();
                Set<UUID> rooted = new HashSet<>();
                for (Vec3 target : j.targets) {
                    EngineV2VisualEvents.beam(owner, "evoker_jaw", owner.position().add(0, 0.3, 0), target.add(0, 0.3, 0), 12);
                    CombatSounds.skillById(owner, j.skillId, "impact", target);
                    for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), target, 1.0)) {
                        ArenaServer.damage(owner, enemy, j.dmg, "magic", false, j.skillId);
                        if (rooted.add(enemy.getUUID())) ArenaStatuses.apply(owner, enemy, "root", 1, 17, 1, "", 1, false, now);
                    }
                }
            }
        }
    }

    private static void tickCaveSpider(ServerPlayer owner, long now) {
        var wires = SILK_WIRES.get(owner.getUUID());
        if (wires == null || wires.isEmpty()) return;
        for (var it = wires.iterator(); it.hasNext();) {
            SilkWire w = it.next();
            if (w.until <= now) { it.remove(); continue; }
            if (EngineV2SpatialAnchors.pointSegmentDistSqr(owner.position(), w.a, w.b) <= 1.0) {
                ArenaStatuses.apply(owner, owner, "camouflage", 1, 40, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, owner, "haste", 0.50, 40, 1, "", 1, false, now);
            }
            List<LivingEntity> snapped = enemiesOnLine(owner, w.a, w.b, 0.75);
            if (!snapped.isEmpty()) {
                LivingEntity victim = snapped.get(0);
                ArenaServer.damage(owner, victim, w.dmg, "magic", false, w.skillId);
                ArenaStatuses.apply(owner, victim, "stun", 1, 17, 1, "", 1, false, now);
                ArenaStatuses.apply(owner, victim, "poison", 8 + lv(owner) * 1.5, 80, 2, "", 1, false, now);
                ArenaStatuses.apply(owner, victim, RevealMark.KEY, 1, 80, 1, "", 1, false, now);
                EngineV2VisualEvents.area(owner, "cave_wire_snap", victim.position(), 1.8, 12);
                CombatSounds.skillById(owner, w.skillId, "impact", victim.position());
                it.remove();
            }
        }
    }

    private static void tickDrowned(ServerPlayer owner, long now) {
        DrownedState d = drowned(owner);
        // Grey health heal when unseen or swimming
        if (d.greyHealth > 0 && now % sec(0.25) == 0) {
            boolean unseen = d.swimUntil > now || owner.isInvisible();
            if (unseen) {
                double step = Math.min(d.greyHealth, owner.getMaxHealth() * 0.06);
                d.greyHealth -= step;
                ArenaServer.heal(owner, owner, step);
            }
        }
        // E phantom return line
        if (d.phantomReturnAt > 0 && now >= d.phantomReturnAt) {
            Vec3 from = d.phantomOrigin;
            double dmg = d.phantomDmg;
            d.phantomReturnAt = 0;
            EngineV2VisualEvents.beam(owner, "drowned_phantom_return", from.add(0, 0.7, 0), owner.position().add(0, 0.7, 0), 12);
            CombatSounds.skillById(owner, "shore", "impact", owner.position());
            for (LivingEntity enemy : enemiesOnLine(owner, from, owner.position(), 1.35)) {
                ArenaServer.damage(owner, enemy, dmg, "physical", false, "shore");
                ArenaStatuses.apply(owner, enemy, "stun", 1, 21, 1, "", 1, false, now);
            }
        }
        // R X-execute resolution
        if (d.pendingXAt > 0 && now >= d.pendingXAt) {
            Vec3 at = d.pendingXPos;
            double threshold = d.pendingXExec;
            d.pendingXAt = 0;
            EngineV2VisualEvents.area(owner, "drowned_x_strike", at, 2.8, 16);
            CombatSounds.skillById(owner, "surge", "impact", at);
            boolean hitHero = false;
            boolean executedHero = false;
            for (LivingEntity enemy : enemiesInRadius(owner, at, 2.8)) {
                if (enemy instanceof ServerPlayer) hitHero = true;
                if (enemy.getHealth() <= threshold) {
                    ArenaServer.damage(owner, enemy, enemy.getHealth() + enemy.getAbsorptionAmount() + 50,
                            "true_execute", false, "surge", true);
                    if (enemy instanceof ServerPlayer) executedHero = true;
                } else {
                    ArenaServer.damage(owner, enemy, threshold * 0.5, "physical", false, "surge");
                }
            }
            if (hitHero && ServerMotion.canPlace(owner, at)) ServerMotion.commitWallBlink(owner, at, 0);
            if (executedHero) {
                d.recastUntil = now + sec(20.0);
                var c = ArenaServer.combat(owner);
                if (c != null) c.skills().refundCooldown("surge", 1.0, now);
                CombatSounds.basic(owner, "kill");
            }
        }
    }

    private static void tickHusk(ServerPlayer owner, long now) {
        Sandstorm storm = SANDSTORMS.get(owner.getUUID());
        boolean inStorm = storm != null && storm.until > now;
        if (storm != null && !inStorm) SANDSTORMS.remove(owner.getUUID());
        // Passive 6m healing-theft grievous aura (40% base, 60% in sandstorm)
        if (!ArenaStatuses.has(owner, "break_passive") && now % sec(0.5) == 0) {
            double grievous = inStorm ? 0.60 : 0.40;
            for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 6.0)) {
                ArenaStatuses.apply(owner, enemy, STATUS_HUSK_GRIEVOUS, grievous, 24, 1, "husk_aura", 1, true, now);
            }
        }
        // Expanding quicksand vortices
        var vortices = VORTICES.get(owner.getUUID());
        if (vortices != null) {
            for (var it = vortices.iterator(); it.hasNext();) {
                SandVortex v = it.next();
                if (now >= v.until) { it.remove(); continue; }
                double t = Math.clamp((now - v.born) / (double) Math.max(1, v.until - v.born), 0, 1);
                double radius = 2.2 + 1.4 * t;
                if (now >= v.nextTick) {
                    v.nextTick = now + sec(1.0);
                    for (LivingEntity enemy : enemiesInRadius(owner, v.pos, radius)) {
                        ArenaServer.damage(owner, enemy, v.tickDmg, "magic", false, v.skillId);
                        ArenaStatuses.apply(owner, enemy, "slow", 0.35, 24, 1, "", 1, false, now);
                        Vec3 pull = v.pos.subtract(enemy.position()).multiply(1, 0, 1);
                        if (pull.length() > 1.4 && ArenaStatuses.canDisplace(enemy)) {
                            ServerMotion.grab(owner, enemy, enemy.position().add(pull.normalize().scale(0.9)), 6);
                        } else if (pull.length() <= 1.4) {
                            ArenaStatuses.apply(owner, enemy, "root", 1, 15, 1, "", 1, false, now);
                        }
                    }
                }
            }
        }
        // R Sandstorm ticks
        if (inStorm && now >= storm.nextTick) {
            SANDSTORMS.put(owner.getUUID(), new Sandstorm(storm.pos, storm.until, now + sec(1.0), storm.tickDmg, storm.rank, storm.skillId));
            for (LivingEntity enemy : enemiesInRadius(owner, storm.pos, 6.5)) {
                ArenaServer.damage(owner, enemy, storm.tickDmg, "magic", false, storm.skillId);
                ArenaStatuses.apply(owner, enemy, "slow", 0.30, 24, 1, "", 1, false, now);
            }
        }
    }

    private static void tickBee(ServerPlayer owner, long now) {
        BeeState b = bee(owner);
        if (!ArenaStatuses.has(owner, "break_passive") && now >= b.nextFlowerAt && b.flowers.size() < 4) {
            b.nextFlowerAt = now + sec(12.0);
            double ang = owner.getRandom().nextDouble() * Math.PI * 2;
            double dist = 5.0 + owner.getRandom().nextDouble() * 7.0;
            Vec3 spot = findFloorSpot(owner, owner.position().add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist), owner.position());
            b.flowers.add(spot);
            EngineV2VisualEvents.area(owner, "bee_flower", spot, 0.9, 600);
        }
        for (var it = b.flowers.iterator(); it.hasNext();) {
            Vec3 f = it.next();
            if (distSqr(owner, owner.position(), f) <= 1.8 * 1.8) {
                b.pollenStacks++;
                ArenaServer.resource(owner, 18);
                ArenaStatuses.apply(owner, owner, "haste", 0.35, 70, 1, "", 1, true, now);
                EngineV2VisualEvents.end(owner, "bee_flower", f);
                CombatSounds.heroAt(owner, "passive_proc", f);
                it.remove();
            }
        }
    }

    private static void tickWitch(ServerPlayer owner, long now) {
        var puddles = PUDDLES.get(owner.getUUID());
        if (puddles != null) {
            for (int i = puddles.size() - 1; i >= 0; i--) {
                AlchPuddle p = puddles.get(i);
                if (now >= p.until) { puddles.remove(i); continue; }
                if (now >= p.nextTick) {
                    puddles.set(i, new AlchPuddle(p.element, p.pos, p.until, now + sec(1.0), p.power, p.skillId));
                    if (p.element.equals("toxic")) {
                        for (LivingEntity e : enemiesInRadius(owner, p.pos, 2.7)) ArenaServer.damage(owner, e, p.power, "magic", false, p.skillId);
                    } else if (p.element.equals("frost")) {
                        for (LivingEntity e : enemiesInRadius(owner, p.pos, 2.7)) ArenaStatuses.apply(owner, e, "slow", 0.36, 24, 1, "", 1, false, now);
                    }
                }
            }
        }
        Cauldron c = CAULDRONS.get(owner.getUUID());
        if (c != null) {
            if (now >= c.until) CAULDRONS.remove(owner.getUUID());
            else if (now >= c.nextTick) {
                CAULDRONS.put(owner.getUUID(), new Cauldron(c.pos, c.until, now + sec(1.0), c.dmg, c.heal, c.skillId));
                for (LivingEntity e : enemiesInRadius(owner, c.pos, 3.8)) ArenaServer.damage(owner, e, c.dmg, "magic", false, c.skillId);
                for (ServerPlayer a : alliesInRadius(owner, c.pos, 3.8, true)) ArenaServer.heal(owner, a, c.heal);
            }
        }
    }

    static double modifyIncomingDamage(LivingEntity source, LivingEntity target, double amount,
                                       String kind, boolean projectile, boolean periodic, String skill) {
        if (target instanceof ServerPlayer defender && "drowned".equals(ArenaServer.heroId(defender))
                && source instanceof ServerPlayer && !ArenaStatuses.has(defender, "break_passive")) {
            DrownedState d = drowned(defender);
            d.greyHealth = Math.min(defender.getMaxHealth() * 0.55, d.greyHealth + amount * 0.42);
        }
        return amount;
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double dealt, double hpLoss,
                              String kind, boolean basic, boolean critical, String skill) {
        long now = ArenaServer.now(source);
        // Evoker synchronized soldier strikes on basic attack
        if (basic && "evoker".equals(ArenaServer.heroId(source))) {
            var list = SOLDIERS.get(source.getUUID());
            if (list != null) {
                int strikes = 0;
                double base = 36 + 7.0 * lv(source) + ap(source) * 0.42;
                for (BladeSoldier s : list) {
                    if (s.until <= now || distSqr(source, s.pos, target.position()) > 3.4 * 3.4) continue;
                    double mult = strikes == 0 ? 1.0 : 0.35;
                    strikes++;
                    ArenaServer.damage(source, target, base * mult, "magic", false, "passive");
                    EngineV2VisualEvents.beam(source, "evoker_slash", s.pos.add(0, 0.7, 0), target.getBoundingBox().getCenter(), 6);
                }
            }
        }
        // Bee E empowered ally basic attacks
        if (basic && !BEES.isEmpty()) {
            for (var entry : BEES.entrySet()) {
                BeeState b = entry.getValue();
                int left = b.empowerHits.getOrDefault(source.getUUID(), 0);
                if (left > 0) {
                    if (left == 1) b.empowerHits.remove(source.getUUID());
                    else b.empowerHits.put(source.getUUID(), left - 1);
                    ArenaServer.damage(source, target, 24 + 5.0 * lv(source) + b.pollenStacks * 2.0, "magic", false, "flower");
                }
            }
        }
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        // Zombie passive graves on nearby minion/hero death
        for (var pl : dead.level().players()) {
            if (!(pl instanceof ServerPlayer p)) continue;
            if (!"zombie".equals(ArenaServer.heroId(p)) || !available(p)) continue;
            if (distSqr(p, p.position(), dead.position()) > 12.0 * 12.0) continue;
            ZombieState z = zombie(p);
            boolean spawn = dead instanceof ServerPlayer || ++z.minionCounter % 3 == 0;
            if (spawn) {
                while (z.graves.size() >= 6) z.graves.remove(0);
                z.graves.add(dead.position());
                EngineV2VisualEvents.area(p, "zombie_grave", dead.position(), 0.7, 400);
            }
        }
    }

    static double statBonus(ServerPlayer owner, String key) {
        String hero = ArenaServer.heroId(owner);
        if ("husk".equals(hero) && "health".equals(key)) {
            Sandstorm s = SANDSTORMS.get(owner.getUUID());
            if (s != null && s.until > ArenaServer.now(owner)) return 180 + (s.rank - 1) * 100;
        }
        if ("drowned".equals(hero) && "attack_damage".equals(key)) {
            // Convert bonus HP from items/runes into AD (14 HP -> 1 AD)
            var gear = SeasonGear.get(owner);
            if (gear != null) return Math.max(0, (owner.getMaxHealth() - 620 - (lv(owner) - 1) * 35.0) / 14.0);
        }
        return 0;
    }

    static boolean canSee(ServerPlayer viewer, LivingEntity target) {
        if (viewer == target || viewer.isAlliedTo(target) || SANDSTORMS.isEmpty()) return true;
        for (var entry : SANDSTORMS.entrySet()) {
            Sandstorm s = entry.getValue();
            if (s.until <= ArenaServer.now(viewer)) continue;
            boolean viewerIn = viewer.position().subtract(s.pos).horizontalDistanceSqr() <= 6.5 * 6.5;
            boolean targetIn = target.position().subtract(s.pos).horizontalDistanceSqr() <= 6.5 * 6.5;
            if (viewerIn != targetIn) return false;
        }
        return true;
    }

    static boolean recastAvailable(ServerPlayer owner, String skillId, long now) {
        if ("zombie".equals(ArenaServer.heroId(owner)) && "lunge".equals(skillId)) {
            ZombieState z = ZOMBIES.get(owner.getUUID());
            return z != null && !z.graves.isEmpty();
        }
        return true;
    }

    static void writeHud(JsonArray resources, ServerPlayer player, ArenaCombat actor, long now) {
        switch (actor.heroId) {
            case "evoker" -> {
                long live = SOLDIERS.getOrDefault(player.getUUID(), List.of()).stream().filter(s -> s.until > now).count();
                resources.add(hudItem("evoker_soldiers", "恼鬼剑侍", "segments", live, 3, live > 0,
                        "#7AD0FF", "EngineV2.evoker", "当前统御" + live + "/3名剑侍。", "普攻与Q/E技能均与在场剑侍联动。"));
            }
            case "zombie" -> {
                int graves = zombie(player).graves.size();
                resources.add(hudItem("zombie_graves", "腐墓", "segments", graves, 6, graves > 0,
                        "#6EA861", "EngineV2.zombie", "场上存在" + graves + "/6座腐墓。", "再次施放「尸瘟撕咬」唤出喰尸鬼，施放「缝合尸王」融合全场尸群。"));
            }
            case "drowned" -> {
                double grey = drowned(player).greyHealth;
                resources.add(hudItem("drowned_grey", "溺水灰血", "bar", grey, Math.max(1, player.getMaxHealth() * 0.55),
                        grey > 20, "#68C4B6", "EngineV2.drowned", "脱战隐匿或开启W时急速转化为真实生命。",
                        "当前储存灰血：" + Math.round(grey) + "点。"));
            }
            case "bee" -> {
                int pollen = bee(player).pollenStacks;
                resources.add(hudItem("bee_pollen", "百花蜜层", "segments", pollen % 5, 5, pollen >= 5,
                        "#F7CA48", "EngineV2.bee", "已采集" + pollen + "朵野花。", "每5层永久强化普攻与E花风传粉附加伤害。"));
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID id = owner.getUUID();
        SOLDIERS.remove(id);
        JAWS.remove(id);
        ZOMBIES.remove(id);
        SILK_WIRES.remove(id);
        DROWNEDS.remove(id);
        VORTICES.remove(id);
        SANDSTORMS.remove(id);
        BEES.remove(id);
        PUDDLES.remove(id);
        CAULDRONS.remove(id);
    }

    static void reset() {
        SOLDIERS.clear();
        JAWS.clear();
        ZOMBIES.clear();
        SILK_WIRES.clear();
        DROWNEDS.clear();
        VORTICES.clear();
        SANDSTORMS.clear();
        BEES.clear();
        PUDDLES.clear();
        CAULDRONS.clear();
    }
}
