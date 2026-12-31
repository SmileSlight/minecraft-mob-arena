package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.DataJson;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.EngineV2Mechanics.*;

/**
 * Engine V2 Module 3: Blade Soldiers, Graves, Tripwires, Grey Health, Healing Theft, Flowers/Berserk & Alchemy.
 * Covers: evoker, zombie, cave_spider, drowned, husk, bee, witch.
 */
final class EngineV2SquadsBiomes {
    private static final double FLOWER_RADIUS = 1.8;
    private static final double HIVE_RADIUS = 1.5;
    private static final double WATERWAY_RADIUS = 1.85;
    private static final double VENOM_TRIGGER = 2.4;
    // ---- Evoker ----
    private static final class BladeSoldier {
        Vec3 pos;
        long until;
        BladeSoldier(Vec3 pos, long until) { this.pos = pos; this.until = until; }
    }
    private record PendingJaw(List<Vec3> targets, double dmg, String skillId, long fireAt) {}

    /** Overlapping jaws share the attempted targets, including those blocked by a spell shield. */
    static <T> void strikeJawLine(List<T> contacts, Set<T> attempted, Predicate<T> hit, Consumer<T> root) {
        boolean first = true;
        for (T contact : contacts) {
            if (!attempted.add(contact) || !hit.test(contact)) continue;
            if (first) root.accept(contact);
            first = false;
        }
    }
    private static final Map<UUID, List<BladeSoldier>> SOLDIERS = new HashMap<>();
    private static final Map<UUID, List<PendingJaw>> JAWS = new HashMap<>();

    // ---- Zombie ----
    private record GraveCage(Vec3 center, double radius, long until) {}
    static final class GraveTally {
        private int units;

        boolean record(boolean hero, boolean killingBite) {
            if (hero) return true;
            // A bite still counts toward the third unit but never creates two graves.
            units = (units + 1) % 3;
            return killingBite || units == 0;
        }
    }
    private static final class ZombieState {
        final List<Vec3> graves = new ArrayList<>();
        final GraveTally tally = new GraveTally();
        long abominationUntil;
        GraveCage cage;
    }
    private static final Map<UUID, ZombieState> ZOMBIES = new HashMap<>();

    // ---- Cave Spider ----
    private static final class VenomWebTrap {
        final Vec3 pos;
        final long armedAt;
        final long until;
        final double dmg;
        final String skillId;
        boolean triggered;
        int shotsLeft;
        long nextShotAt;
        long nextRefreshAt;

        VenomWebTrap(Vec3 pos, long armedAt, long until, double dmg, String skillId) {
            this.pos = pos;
            this.armedAt = armedAt;
            this.until = until;
            this.dmg = dmg;
            this.skillId = skillId;
            this.shotsLeft = 3;
        }
    }
    // Landing and subsequent contact checks share one per-field poison clock.
    record ToxicMire(Vec3 center, double radius, long until, StatusPulse poison) {
        ToxicMire(Vec3 center, double radius, long landing, int hz) {
            this(center, radius, landing + 7L * hz / 2, new StatusPulse(landing, hz, true));
        }
        boolean dose(long now) { return poison.claim(now, until); }
    }
    private static final Map<UUID, List<VenomWebTrap>> VENOM_TRAPS = new HashMap<>();
    private static final Map<UUID, List<ToxicMire>> TOXIC_MIRES = new HashMap<>();

    // ---- Drowned ----
    private record WaterwayNode(Vec3 pos, long until) {}
    enum SurgeResult {
        MISS, HIT, EXECUTION;

        SurgeResult include(boolean hero, boolean landed, boolean execute, boolean defeated) {
            if (!hero || !landed || this == EXECUTION) return this;
            return execute && defeated ? EXECUTION : HIT;
        }
    }
    private static final class DrownedState {
        double greyHealth;
        long lastGreyHeal = Long.MIN_VALUE;
        long swimUntil;
        long nextWaterwayAt;
        final List<WaterwayNode> waterways = new ArrayList<>();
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
            case "zombie_grave_cage" -> castZombieW(owner, id, rank, center, now);
            case "zombie_flesh_abomination" -> castZombieR(owner, summons, id, rank, center, now);
            case "cave_twin_fang" -> castCaveQ(owner, skills, id, e, rank, target, center, now);
            case "cave_toxic_mire" -> castCaveW(owner, id, rank, center, now);
            case "cave_wall_tripwire" -> castCaveE(owner, id, rank, center, now);
            case "cave_petrify_cone" -> castCaveR(owner, id, e, amount, center, now);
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
            Vec3 from = s.pos;
            Vec3 end = dest.add((i - (list.size() - 1) * 0.5) * 1.1, 0, 0);
            EngineV2VisualEvents.end(owner, "evoker_soldier", from);
            EngineV2VisualEvents.beam(owner, "evoker_charge", from.add(0, 0.7, 0), end.add(0, 0.7, 0), 12);
            Vec3 delta = end.subtract(from).multiply(1, 0, 1);
            double dist = delta.length();
            if (dist > 0.3) {
                EngineV2Projectile.launch(owner, from, delta.normalize(), dist, 1.45, 1.25, false, (enemy, pt, hitNow) -> {
                    double scale = hit.contains(enemy.getUUID()) ? 0.30 : 1.0;
                    if (!ArenaServer.damage(owner, enemy, dmg * scale, "magic", false, id)) return false;
                    hit.add(enemy.getUUID());
                    ArenaStatuses.apply(owner, enemy, "slow", 0.28, 30, 1, "", 1, false, hitNow);
                    return false;
                }, (endPt, hitE, hitW, finNow) -> {
                    s.pos = end;
                    int remLegacy = (int) Math.max(10, (s.until - finNow) * 20 / Math.max(1, dev.mobarena.fullmod.engine.EngineClock.targetTps()));
                    EngineV2VisualEvents.area(owner, "evoker_soldier", end, 1.8, remLegacy);
                });
            } else {
                s.pos = end;
            }
        }
        return true;
    }

    private static boolean castEvokerE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        var list = SOLDIERS.getOrDefault(owner.getUUID(), List.of()).stream().filter(s -> s.until > now).toList();
        List<Vec3> targets = new ArrayList<>();
        if (list.isEmpty()) {
            targets.add(owner.position().add(aimDir(owner, center).scale(10.0)));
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

    // Gameplay graves have no timer. Short renewable visual leases let a new observer see
    // existing graves without replaying their spawn, and bound stale visuals after vision loss.
    private static void showGrave(ServerPlayer owner, Vec3 at) {
        EngineV2VisualEvents.area(owner, "zombie_grave", at, 0.7, 60);
    }

    private static Vec3 retireOldestGrave(ServerPlayer owner, ZombieState z) {
        Vec3 pos = z.graves.remove(0);
        // Co-located graves share one visual. Retire it only after the last one is consumed.
        if (!z.graves.contains(pos)) EngineV2VisualEvents.end(owner, "zombie_grave", pos);
        return pos;
    }

    static boolean canRaise(int graves) { return graves >= 2; }

    private static boolean castZombieQRaise(ServerPlayer owner, ArenaSummons summons, String id, int rank, long now) {
        ZombieState z = zombie(owner);
        if (!canRaise(z.graves.size())) return false;
        int count = Math.min(4, z.graves.size());
        JsonObject spec = new JsonObject();
        spec.addProperty("behavior", "guard");
        spec.addProperty("damageType", "physical");
        spec.addProperty("health", 85 + lv(owner) * 14);
        spec.addProperty("range", 8);
        spec.addProperty("intervalTicks", 18);
        for (int i = 0; i < count; i++) {
            Vec3 pos = retireOldestGrave(owner, z);
            summons.create("minecraft:zombie", "zombie_ghoul", spec, pos, 22 + rank * 6 + ad(owner) * 0.25, 1, 240, now);
            EngineV2VisualEvents.area(owner, "zombie_grave_raise", pos, 1.4, 12);
        }
        return true;
    }

    private static boolean castZombieW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 8.0)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        at = findFloorSpot(owner, at, at);
        ZombieState z = zombie(owner);
        z.cage = new GraveCage(at, 2.15, now + sec(2.5));
        EngineV2VisualEvents.area(owner, "zombie_grave_cage", at, 2.15, 50);
        EngineV2VisualEvents.area(owner,"zombie_grave_pull",at,2.35,8);
        for (LivingEntity enemy : enemiesInRadius(owner, at, 2.35)) {
            if (distSqr(owner, enemy.position(), at) > 1.3 * 1.3 && ArenaStatuses.canDisplace(enemy)) {
                Vec3 pull = at.subtract(enemy.position()).multiply(1, 0, 1);
                if (pull.lengthSqr() > 0.04) ServerMotion.grab(owner, enemy, at.subtract(pull.normalize().scale(0.9)), 4);
            }
        }
        return true;
    }

    private static boolean castZombieR(ServerPlayer owner, ArenaSummons summons, String id, int rank, Vec3 center, long now) {
        ZombieState z = zombie(owner);
        Vec3 dir = aimDir(owner, center);
        // Align 1:1 with professions/zombie.json carrion indicator (6.5m length x 2.2m width -> 1.1m half-width)!
        Vec3 end = owner.position().add(dir.scale(6.5));
        EngineV2VisualEvents.beam(owner, "zombie_flesh_strike", owner.position(), end, 14);
        double dmg = 130 + (rank - 1) * 65 + bonusAd(owner) * 0.80;
        for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.1)) {
            ArenaServer.damage(owner, enemy, dmg, "physical", false, id);
        }
        int ghouls = summons.consumeUnits("zombie_ghoul", 4, now).size();
        int graves = z.graves.size();
        while (!z.graves.isEmpty()) retireOldestGrave(owner, z);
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
        // Compact 1.15m emergence sigil right under the summoned Flesh King (never a huge 5.6m circle hiding the 6.5m line!)
        EngineV2VisualEvents.area(owner, "zombie_abomination", owner.position().add(dir.scale(2.0)), 1.15, 16);
        return true;
    }

    static boolean canCast(ServerPlayer owner, String id, JsonObject skill, LivingEntity target, Vec3 center, long now) {
        if ("evoker".equals(ArenaServer.heroId(owner))) {
            for (var elem : skill.getAsJsonArray("effects")) {
                if (elem.isJsonObject() && "evoker_command_charge".equals(str(elem.getAsJsonObject(), "type", ""))) {
                    var list = SOLDIERS.get(owner.getUUID());
                    boolean hasLive = list != null && list.stream().anyMatch(s -> s.until > now);
                    if (!hasLive) {
                        owner.displayClientMessage(net.minecraft.network.chat.Component.literal("敕令穿刺：场上需要至少 1 名恼鬼剑侍"), true);
                        return false;
                    }
                }
            }
        }
        return true;
    }

    // =========================================================================
    // 3. CAVE SPIDER: Cassiopeia Twin Fang, Shaco-Box Venom Trap & Petrify Gaze Cone
    // =========================================================================
    static double venomPower(int level) { return 8 + Math.clamp(level, 1, 18) * 1.5; }

    private static void applyVenom(ServerPlayer owner, LivingEntity target, long now) {
        ArenaStatuses.apply(owner, target, "poison", venomPower(lv(owner)), 80, 1, "", 1, false, now);
    }

    static double biteDamage(JsonObject effect, int rank, double bonusAd, double ap, boolean poisoned) {
        return DataJson.ranked(effect, rank, bonusAd, ap)
                + (poisoned ? DataJson.ranked(obj(effect, "poisonBonus"), rank, 0, ap) : 0);
    }

    private static boolean castCaveQ(ServerPlayer owner, ArenaSkills skills, String id, JsonObject effect, int rank,
                                     LivingEntity target, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        // Publish the actual cone even when there is no victim for the two fangs.
        EngineV2VisualEvents.areaDir(owner, "cave_bite_cone", owner.position(), dir.scale(3.55), 8);
        double cosHalf = Math.cos(Math.toRadians(38.0));
        LivingEntity victim = null;
        if (target != null && ArenaFields.recipient(owner, target, "enemy")
                && distSqr(owner, owner.position(), target.position()) <= 3.55 * 3.55) {
            Vec3 toT = target.position().subtract(owner.position()).multiply(1, 0, 1);
            if (toT.lengthSqr() < 0.8 || toT.normalize().dot(dir) >= cosHalf) victim = target;
        }
        if (victim == null) {
            double bestSq = Double.POSITIVE_INFINITY;
            for (LivingEntity e : enemiesInRadius(owner, owner.position(), 3.55)) {
                Vec3 to = e.position().subtract(owner.position()).multiply(1, 0, 1);
                if (to.lengthSqr() >= 0.64 && to.normalize().dot(dir) < cosHalf) continue;
                double d2 = distSqr(owner, owner.position(), e.position());
                if (d2 < bestSq) { bestSq = d2; victim = e; }
            }
        }
        if (victim == null) return true;
        boolean poisoned = ArenaStatuses.stacks(victim, "poison") > 0;
        double dmg = biteDamage(effect, rank, bonusAd(owner), ap(owner), poisoned);
        if (!ArenaServer.damage(owner, victim, dmg, "magic", false, id)) return true;
        applyVenom(owner, victim, now);
        if (poisoned) {
            if (skills != null) skills.rewardVenomBite(id, now);
            ArenaStatuses.apply(owner, owner, "haste", 0.22, 30, 1, "", 1, false, now);
        }
        return true;
    }

    private static boolean castCaveW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 at = center != null ? clampReach(owner.position(), center, 8.5)
                : owner.position().add(dir.scale(6.0));
        at = findFloorSpot(owner, at, at);
        EngineV2VisualEvents.beam(owner, "cave_mire_lob", owner.getEyePosition().add(0, -0.25, 0), at.add(0, 0.2, 0), 6);
        Vec3 landAt = at;
        EngineV2Projectile.schedule(owner, now + toEngine(6), (caster, landNow) -> {
            var mires = TOXIC_MIRES.computeIfAbsent(caster.getUUID(), k -> new ArrayList<>());
            mires.removeIf(m -> m.until <= landNow);
            double radius = 3.0;
            ToxicMire mire = new ToxicMire(landAt, radius, landNow, sec(1));
            mires.add(mire);
            EngineV2VisualEvents.area(caster, "cave_toxic_mire", landAt, radius, 70);
            CombatSounds.skillById(caster, id, "impact", landAt);
            applyMire(caster, mire, landNow, true);
        });
        return true;
    }

    private static void applyMire(ServerPlayer owner, ToxicMire mire, long now, boolean landing) {
        boolean poison = mire.dose(now);
        if (!poison && now % sec(.25) != 0) return;
        int duration = landing ? 24 : 12;
        for (LivingEntity enemy : enemiesInRadius(owner, mire.center, mire.radius)) {
            ArenaStatuses.apply(owner, enemy, "slow", .34, duration, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, enemy, "grounded", 1, duration, 1, "", 1, false, now);
            if (poison) applyVenom(owner, enemy, now);
        }
    }

    private static boolean castCaveE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        // Stealth Venom Web Box: lobbed to ground (6.5m), arms in 1.0s & lasts 18s (max 2 on field), applies poison & fires 3 light venom darts on trigger (no fear)!
        Vec3 dir = aimDir(owner, center);
        Vec3 targetAt = center != null ? clampReach(owner.position(), center, 6.5) : owner.position().add(dir.scale(4.0));
        Vec3 at = findFloorSpot(owner, targetAt, targetAt);
        EngineV2VisualEvents.beam(owner, "cave_mire_lob", owner.position().add(0, 0.45, 0), at.add(0, 0.2, 0), 5);
        double dmg = 18 + (rank - 1) * 6 + ap(owner) * 0.12;
        EngineV2Projectile.schedule(owner, now + toEngine(5), (caster, landNow) -> {
            var list = VENOM_TRAPS.computeIfAbsent(caster.getUUID(), k -> new ArrayList<>());
            list.removeIf(w -> w.until <= landNow || w.shotsLeft <= 0);
            while (list.size() >= 2) {
                VenomWebTrap old = list.remove(0);
                EngineV2VisualEvents.end(caster, "cave_venom_box", old.pos);
                EngineV2VisualEvents.end(caster, "cave_venom_box_stealth", old.pos);
                EngineV2VisualEvents.end(caster, "cave_venom_box_pop", old.pos);
            }
            VenomWebTrap trap = new VenomWebTrap(at, landNow + sec(1.0), landNow + sec(18.0), dmg, id);
            list.add(trap);
            // Visible briefly while arming (1.0s), then stealths cleanly!
            EngineV2VisualEvents.area(caster, "cave_venom_box", at, VENOM_TRIGGER, 20);
        });
        return true;
    }

    static double petrifyBonus(JsonObject effect, int stacks, double missingHealth) {
        return Math.max(0, missingHealth) * Math.clamp(stacks, 0, 4) * num(effect, "missingHealthPerPoison", .035);
    }

    private static boolean castCaveR(ServerPlayer owner, String id, JsonObject effect, double dmg, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        EngineV2VisualEvents.areaDir(owner, "cave_petrify_cone", owner.position(), dir.scale(6.5), 14);
        for (LivingEntity enemy : enemiesInRadius(owner, owner.position(), 6.5)) {
            Vec3 to = enemy.position().subtract(owner.position()).multiply(1, 0, 1);
            if (to.lengthSqr() > 0.01 && to.normalize().dot(dir) < 0.72) continue;
            int stacks = ArenaStatuses.stacks(enemy, "poison");
            double bonus = petrifyBonus(effect, stacks, enemy.getMaxHealth() - enemy.getHealth());
            if (!ArenaServer.damage(owner, enemy, dmg + bonus, "magic", false, id)) continue;
            boolean petrified = isFacing(enemy, owner.position());
            if (petrified) {
                ArenaStatuses.apply(owner, enemy, "stun", 1, 24, 1, "", 1, false, now);
            } else {
                ArenaStatuses.apply(owner, enemy, "slow", 0.50, 30, 1, "", 1, false, now);
            }
            // Attach 3D Petrified Stone Crust Overlay directly onto every victim hit by Petrifying Gaze!
            EngineV2VisualEvents.on(owner, enemy, "cave_petrify_target", enemy.position(),
                    new Vec3(Math.max(0.55, enemy.getBbWidth()), Math.max(0.85, enemy.getBbHeight()), petrified ? 1.0 : 0.6),
                    petrified ? 26 : 30);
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
        double scale = castScale();
        double base = 75 + (rank - 1) * 30 + bonusAd(owner) * 0.65;
        if (scale <= 0.25) {
            // Tap stab: 3.8-block immediate lunge (+15% dmg + 45% slow) + crisp water-splash hit confirmation
            Vec3 end = owner.position().add(dir.scale(3.8));
            EngineV2VisualEvents.beam(owner, "drowned_stab", owner.position().add(0, 0.85, 0), end.add(0, 0.85, 0), 8);
            for (LivingEntity enemy : enemiesOnLine(owner, owner.position(), end, 1.15)) {
                if (!ArenaServer.damage(owner, enemy, base * 1.15, "physical", false, id)) continue;
                ArenaStatuses.apply(owner, enemy, "slow", 0.45, 24, 1, "", 1, false, now);
                EngineV2VisualEvents.area(owner, "drowned_harpoon_hit", enemy.position(), 1.15, 8);
            }
            return true;
        }
        // Held charge harpoon pull: travelling EngineV2Projectile (pulls ONLY on visual contact!)
        double frac = Math.clamp((scale - 0.1) / 0.9, 0.0, 1.0);
        double reach = 3.8 + (9.8 - 3.8) * frac;
        Vec3 start = owner.position().add(0, 0.85, 0);
        Vec3 end = start.add(dir.scale(reach));
        int flightTicks = Math.max(4, (int) Math.ceil(reach / 1.25));
        EngineV2VisualEvents.beam(owner, "drowned_harpoon", start, end, flightTicks);
        EngineV2Projectile.launch(owner, start, dir, reach, 1.25, 0.85, true, (first, pt, hitNow) -> {
            if (!ArenaServer.damage(owner, first, base, "physical_projectile", false, id)) return true;
            EngineV2VisualEvents.area(owner, "drowned_harpoon_hit", first.position(), 1.45, 11);
            Vec3 toOwner = owner.position().subtract(first.position()).multiply(1, 0, 1);
            double dist = toOwner.length();
            if (dist > 0.4) {
                double pullDist = Math.min(3.6, Math.max(0.5, dist - 0.8));
                Vec3 pullTo = first.position().add(toOwner.scale(pullDist / dist));
                ServerMotion.grab(owner, first, pullTo, 8);
            }
            CombatSounds.skillById(owner, id, "hit", first.position());
            return true;
        }, (point, hitEnemy, hitWall, finNow) -> {
            if (hitEnemy || hitWall) EngineV2VisualEvents.beam(owner, "drowned_harpoon", start, end, 0);
        });
        return true;
    }

    private static boolean castDrownedW(ServerPlayer owner, String id, long now) {
        DrownedState d = drowned(owner);
        d.swimUntil = now + sec(3.5);
        d.nextWaterwayAt = now;
        double bonusHaste = Math.min(0.18, bonusAd(owner) * 0.0015);
        ArenaStatuses.apply(owner, owner, "camouflage", 1, 70, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "haste", 0.42 + bonusHaste, 70, 1, "", 1, false, now);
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
        dash(owner, dir, 5.2, 8, 0.12f);
        EngineV2VisualEvents.areaDir(owner, "drowned_phantom", origin, dir, 20);
        return true;
    }

    private static boolean castDrownedR(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        DrownedState d = drowned(owner);
        Vec3 at = center != null ? clampReach(owner.position(), center, 7.5)
                : owner.position().add(aimDir(owner, null).scale(5.5));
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
        Vec3 land = findFloorSpot(owner, at, at);
        EngineV2VisualEvents.beam(owner, "husk_sand_lob", owner.position().add(0, 0.8, 0), land.add(0, 0.2, 0), 6);
        SandVortex v = new SandVortex();
        v.pos = land;
        v.born = now;
        v.until = now + sec(3.0);
        v.nextTick = now;
        v.tickDmg = 30 + (rank - 1) * 12 + bonusAd(owner) * 0.32;
        v.skillId = id;
        VORTICES.computeIfAbsent(owner.getUUID(), k -> new ArrayList<>()).add(v);
        EngineV2VisualEvents.area(owner, "husk_quicksand", land, 3.6, 60);
        return true;
    }

    private static boolean castHuskE(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        Vec3 dir = aimDir(owner, center);
        Vec3 from = owner.position();
        Vec3 dest = findFloorSpot(owner, from.add(dir.scale(3.8)), from);
        ArenaStatuses.apply(owner, owner, "invulnerable", 1, 11, 1, "", 1, false, now);
        double dmg = 55 + (rank - 1) * 20 + bonusAd(owner) * 0.50;
        EngineV2VisualEvents.on(owner, owner, "husk_sand_dive", from, dir.scale(3.8), 12);
        Set<UUID> hit = new HashSet<>();
        Vec3[] prev = {from};
        ServerMotion.DashStep step = (to, arrived) -> {
            for (LivingEntity enemy : enemiesOnLine(owner, prev[0], to, 1.35)) {
                if (!hit.add(enemy.getUUID())) continue;
                if (ArenaServer.damage(owner, enemy, dmg, "physical", false, id)) {
                    ArenaServer.heal(owner, owner, dmg * 0.60);
                }
            }
            prev[0] = to;
        };
        if (!dash(owner, dir, 3.8, 11, 0f, step)) step.moved(dest, true);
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
            if (toHeal > 0) {
                husk.heal((float) toHeal);
                ArenaHitFeedback.heal(husk, husk, before);
            }
            if (overflow > 0) {
                double cap = husk.getMaxHealth() * 0.18;
                ArenaStatuses.shield(husk, husk, Math.min(cap, overflow), 80, "timed", 0, 1,
                        ArenaServer.now(husk), "passive", "husk_sand_shield", "universal", "stack", true, false);
            }
            EngineV2VisualEvents.beam(husk, "husk_siphon", victim.getBoundingBox().getCenter(), husk.getBoundingBox().getCenter(), 14);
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
        BeeState b = bee(owner);
        int tier = b.pollenStacks / 5;
        Vec3 dir = aimDir(owner, center);
        Vec3 start = owner.getEyePosition().add(0, -0.2, 0);
        Vec3 end = start.add(dir.scale(8.5));
        double dmg = 60 + (rank - 1) * 25 + ap(owner) * 0.55 + tier * 14.0;
        EngineV2VisualEvents.beam(owner, "bee_sting", start, end, 10);
        EngineV2Projectile.launch(owner, start, dir, 8.5, 1.35, 0.85, true, (first, contact, hitNow) -> {
            if (!ArenaServer.damage(owner, first, dmg, "magic_projectile", false, id)) return true;
            ArenaStatuses.apply(owner, first, "slow", 0.45, 30, 1, "", 1, false, hitNow);
            CombatSounds.skillById(owner, id, "hit", contact);
            // Splash behind first target (grows with 5-stack tiers): pin against 2nd enemy OR wall!
            double splashLen = 4.2 + Math.min(2, tier) * 0.6;
            Vec3 splashStart = first.position().add(0, 0.7, 0);
            Vec3 splashEnd = splashStart.add(dir.scale(splashLen));
            var wall = ArenaFields.clip(owner, splashStart, splashEnd);
            LivingEntity second = enemiesOnLine(owner, splashStart, splashEnd, 0.95).stream()
                    .filter(e -> e != first).findFirst().orElse(null);
            if (second != null) {
                if (!ArenaServer.damage(owner, second, dmg, "magic", false, id)) return true;
                ArenaStatuses.apply(owner, first, "stun", 1, 23, 1, "", 1, false, hitNow);
                ArenaStatuses.apply(owner, second, "stun", 1, 23, 1, "", 1, false, hitNow);
                EngineV2VisualEvents.beam(owner, "bee_bind", first.getBoundingBox().getCenter(), second.getBoundingBox().getCenter(), 20);
            } else if (wall.getType() != HitResult.Type.MISS) {
                ArenaStatuses.apply(owner, first, "stun", 1, 23, 1, "", 1, false, hitNow);
                EngineV2VisualEvents.beam(owner, "bee_bind", first.getBoundingBox().getCenter(), wall.getLocation(), 20);
            }
            return true;
        }, (point, hitEnemy, hitWall, finNow) -> {
            if (hitEnemy || hitWall) EngineV2VisualEvents.beam(owner,"bee_sting",start,end,0);
        });
        return true;
    }

    private static boolean castBeeW(ServerPlayer owner, String id, int rank, Vec3 center, long now) {
        BeeState b = bee(owner);
        int tier = b.pollenStacks / 5;
        int maxHives = Math.min(5, 3 + (tier >= 2 ? 1 : 0) + (tier >= 3 ? 1 : 0));
        Vec3 at = center != null ? clampReach(owner.position(), center, 8.5)
                : owner.position().add(aimDir(owner, null).scale(5.5));
        Vec3 land = findFloorSpot(owner, at, at);
        double minH = 45 + (rank - 1) * 20 + ap(owner) * 0.30 + tier * 8.0;
        double maxH = 95 + (rank - 1) * 40 + ap(owner) * 0.60 + tier * 16.0;
        EngineV2VisualEvents.beam(owner, "bee_hive_lob", owner.position().add(0, 0.85, 0), land.add(0, 0.35, 0), 6);
        EngineV2Projectile.schedule(owner, now + toEngine(6), (caster, landNow) -> {
            b.hives.removeIf(h -> landNow - h.born > sec(30.0));
            while (b.hives.size() >= maxHives) {
                BeeHive old = b.hives.remove(0);
                EngineV2VisualEvents.end(caster, "bee_hive", old.pos);
            }
            b.hives.add(new BeeHive(land, landNow, minH, maxH));
            // X carries the pickup radius. Only the model in Y grows with hive evolution.
            EngineV2VisualEvents.areaDir(caster, "bee_hive", land,
                    new Vec3(HIVE_RADIUS, 1.3 + Math.min(2, tier) * 0.15, 0), 600);
            CombatSounds.skillById(caster, id, "impact", land);
        });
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
        Vec3 start = owner.position().add(0, 0.8, 0);
        Vec3 end = start.add(dir.scale(11.5));
        int durLegacy = 27 + (Math.clamp(rank, 1, 3) - 1) * 4; // 1.35 / 1.55 / 1.75s
        EngineV2VisualEvents.beam(owner, "bee_berserk_cloud", start, end, 28);
        // Travelling cloud wave applies berserk as the golden mist sweeps across enemies!
        EngineV2Projectile.launch(owner, start, dir, 11.5, 0.95, 3.1, false, (enemy, pt, hitNow) -> {
            ArenaStatuses.apply(owner, enemy, STATUS_BEE_BERSERK, 0.60, durLegacy, 1, "", 1, false, hitNow);
            return false;
        }, null);
        return true;
    }

    // =========================================================================
    // 7. WITCH: Arcing Potion Bottle Lobs, Elemental Puddles, 3 Reactions & Cauldron
    // =========================================================================
    private static boolean castWitchVial(ServerPlayer owner, String id, String element, int rank, Vec3 center, long now) {
        Vec3 at = center != null ? clampReach(owner.position(), center, 9.2)
                : owner.position().add(aimDir(owner, null).scale(6.5));
        Vec3 land = findFloorSpot(owner, at, at);
        double apVal = ap(owner);
        double power = switch (element) {
            case "frost" -> 50 + (rank - 1) * 20 + apVal * 0.42;
            case "nectar" -> 65 + (rank - 1) * 25 + apVal * 0.45;
            default -> 55 + (rank - 1) * 23 + apVal * 0.48;
        };
        double throwDist = owner.position().distanceTo(land);
        int flightLegacy = Math.clamp((int) Math.round(4 + throwDist * 0.32), 4, 7);
        EngineV2VisualEvents.beam(owner, "witch_vial_" + element,
                owner.getEyePosition().add(0, -0.25, 0), land.add(0, 0.25, 0), flightLegacy);
        EngineV2Projectile.schedule(owner, now + toEngine(flightLegacy), (caster, hitNow) -> {
            CombatSounds.skillById(caster, id, "impact", land);
            Cauldron cauldron = CAULDRONS.get(caster.getUUID());
            boolean inCauldron = cauldron != null && cauldron.until > hitNow && distSqr(caster, cauldron.pos, land) <= 3.8 * 3.8;
            Vec3 impactCenter = inCauldron ? cauldron.pos : land;
            double impactRadius = inCauldron ? 3.8 : 2.7;
            // Direct shatter impact
            if (element.equals("nectar")) {
                for (ServerPlayer ally : alliesInRadius(caster, impactCenter, impactRadius, true)) {
                    ArenaServer.heal(caster, ally, power);
                    ArenaStatuses.apply(caster, ally, "haste", 0.22, 40, 1, "", 1, false, hitNow);
                }
                for (LivingEntity enemy : enemiesInRadius(caster, impactCenter, impactRadius)) {
                    ArenaServer.damage(caster, enemy, power * 0.65, "magic", false, id);
                }
            } else {
                for (LivingEntity enemy : enemiesInRadius(caster, impactCenter, impactRadius)) {
                    if (!ArenaServer.damage(caster, enemy, power, "magic", false, id)) continue;
                    if (element.equals("toxic")) ArenaStatuses.apply(caster, enemy, "mr_break", 10 + rank * 2, 60, 1, "", 1, false, hitNow);
                    else ArenaStatuses.apply(caster, enemy, "slow", 0.36, 40, 1, "", 1, false, hitNow);
                }
            }
            // Check Elemental Reaction against existing different-element puddle!
            var list = PUDDLES.computeIfAbsent(caster.getUUID(), k -> new ArrayList<>());
            list.removeIf(p -> p.until <= hitNow);
            AlchPuddle reacted = null;
            for (AlchPuddle p : list) {
                if (!p.element.equals(element) && distSqr(caster, p.pos, impactCenter) <= (inCauldron ? 4.2 : 3.6) * (inCauldron ? 4.2 : 3.6)) {
                    reacted = p;
                    break;
                }
            }
            if (reacted != null) {
                list.remove(reacted);
                // Retire the consumed old puddle cleanly, trigger the 1.2s elemental reaction burst,
                // AND place the newly thrown element's 3.5s puddle so casting Q/W/E on the same spot NEVER wipes all VFX!
                EngineV2VisualEvents.end(caster, "witch_puddle_" + reacted.element, reacted.pos);
                ArenaServer.resource(caster, 14);
                String otherEl = reacted.element;
                double mult = inCauldron ? 1.5 : 1.0;
                triggerAlchemyReaction(caster, element, otherEl, impactCenter, inCauldron ? 3.8 : 2.9, mult, id, hitNow);
                if (inCauldron) {
                    // Cauldron overflows a 2nd consecutive 150% reaction wave 0.65s later!
                    EngineV2Projectile.schedule(caster, hitNow + sec(0.65),
                            (c2, wNow) -> triggerAlchemyReaction(c2, element, otherEl, impactCenter, 3.8, 1.5, id, wNow));
                }
            }
            list.add(new AlchPuddle(element, impactCenter, hitNow + sec(3.5), hitNow + sec(1.0), power * 0.35, id));
            EngineV2VisualEvents.area(caster, "witch_puddle_" + element, impactCenter, impactRadius, 70);
        });
        return true;
    }

    private static void triggerAlchemyReaction(ServerPlayer owner, String a, String b, Vec3 at,
                                               double radius, double mult, String id, long now) {
        Set<String> pair = Set.of(a, b);
        if (pair.contains("toxic") && pair.contains("nectar")) {
            // Swamp Gas Explosion + 50% Grievous
            double dmg = (95 + lv(owner) * 10 + ap(owner) * 0.65) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_swamp", at, radius, 24);
            for (LivingEntity enemy : enemiesInRadius(owner, at, radius)) {
                if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
                ArenaStatuses.apply(owner, enemy, "grievous", 0.50, 70, 1, "", 1, false, now);
            }
        } else if (pair.contains("frost") && pair.contains("toxic")) {
            // Shatter Freeze 1.1s Stun + Magic Burst
            double dmg = (85 + lv(owner) * 8 + ap(owner) * 0.55) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_shatter", at, radius, 24);
            for (LivingEntity enemy : enemiesInRadius(owner, at, radius)) {
                if (!ArenaServer.damage(owner, enemy, dmg, "magic", false, id)) continue;
                ArenaStatuses.apply(owner, enemy, "stun", 1, 22, 1, "", 1, false, now);
            }
        } else {
            // Frost + Nectar: Cleanse Soft CC + Shield Allies
            double shield = (95 + lv(owner) * 9 + ap(owner) * 0.55) * mult;
            EngineV2VisualEvents.area(owner, "witch_react_balm", at, radius, 24);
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
            case "zombie" -> tickZombie(owner, now);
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
                if (now - h.born > sec(30.0)) {
                    EngineV2VisualEvents.end(beeOwner, "bee_hive", h.pos);
                    it.remove();
                    continue;
                }
                if (distSqr(beeOwner, player.position(), h.pos) > HIVE_RADIUS * HIVE_RADIUS) continue;
                if (alliedHero(beeOwner, player)) {
                    double mature = Math.clamp((now - h.born) / (double) sec(5.0), 0.0, 1.0);
                    ArenaServer.heal(beeOwner, player, h.minHeal + (h.maxHeal - h.minHeal) * mature);
                    ArenaStatuses.apply(beeOwner, player, "haste", 0.30, 36, 1, "", 1, false, now);
                    EngineV2VisualEvents.end(beeOwner, "bee_hive", h.pos);
                    it.remove();
                } else if (ArenaServer.hostilePair(beeOwner, player)) {
                    ArenaStatuses.apply(beeOwner, player, "slow", 0.25, 24, 1, "", 1, false, now);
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
                Set<LivingEntity> attempted = new HashSet<>();
                for (Vec3 target : j.targets) {
                    EngineV2VisualEvents.beam(owner, "evoker_jaw", owner.position().add(0, 0.3, 0), target.add(0, 0.3, 0), 12);
                    CombatSounds.skillById(owner, j.skillId, "impact", target);
                    strikeJawLine(enemiesOnLine(owner, owner.position(), target, 1.0), attempted,
                            enemy -> ArenaServer.damage(owner, enemy, j.dmg, "magic", false, j.skillId),
                            enemy -> ArenaStatuses.apply(owner, enemy, "root", 1, 17, 1, "", 1, false, now));
                }
            }
        }
    }

    private static void tickZombie(ServerPlayer owner, long now) {
        ZombieState z = ZOMBIES.get(owner.getUUID());
        if (z == null) return;
        if (now % sec(2.0) == 0) for (Vec3 pos : z.graves) showGrave(owner, pos);
        if (z.cage == null) return;
        if (now >= z.cage.until) { z.cage = null; return; }
        if (now % sec(0.15) != 0) return;
        Vec3 c = z.cage.center;
        double r = z.cage.radius;
        for (LivingEntity enemy : enemiesInRadius(owner, c, r + 0.75)) {
            double d = Math.sqrt(distSqr(owner, enemy.position(), c));
            if (d >= r - 0.45 && d <= r + 0.55 && ArenaStatuses.canDisplace(enemy)) {
                Vec3 inward = c.subtract(enemy.position()).multiply(1, 0, 1);
                if (inward.lengthSqr() > 0.04) {
                    ServerMotion.grab(owner, enemy, c.subtract(inward.normalize().scale(Math.max(0.5, r - 0.7))), 3);
                }
            }
        }
    }

    private static void tickCaveSpider(ServerPlayer owner, long now) {
        var mires = TOXIC_MIRES.get(owner.getUUID());
        if (mires != null && !mires.isEmpty()) {
            for (int i = mires.size() - 1; i >= 0; i--) {
                ToxicMire m = mires.get(i);
                if (now >= m.until) { mires.remove(i); continue; }
                applyMire(owner, m, now, false);
            }
        }
        var traps = VENOM_TRAPS.get(owner.getUUID());
        if (traps == null || traps.isEmpty()) return;
        for (var it = traps.iterator(); it.hasNext();) {
            VenomWebTrap t = it.next();
            if (t.until <= now || t.shotsLeft <= 0) {
                EngineV2VisualEvents.end(owner, "cave_venom_box", t.pos);
                it.remove();
                continue;
            }
            if (!t.triggered) {
                if (now >= t.armedAt) {
                    // Refresh subtle armed stealth cocoon for owner/allies (enemy vision hides stealth box via subtle low-profile cue)
                    if (now >= t.nextRefreshAt) {
                        t.nextRefreshAt = now + sec(2.0);
                        EngineV2VisualEvents.area(owner, "cave_venom_box_stealth", t.pos, 0.85, 44);
                    }
                    List<LivingEntity> victims = enemiesInRadius(owner, t.pos, VENOM_TRIGGER);
                    if (!victims.isEmpty()) {
                        t.triggered = true;
                        t.nextShotAt = now;
                        EngineV2VisualEvents.end(owner, "cave_venom_box_stealth", t.pos);
                        EngineV2VisualEvents.area(owner, "cave_venom_box_pop", t.pos, VENOM_TRIGGER, 46);
                        CombatSounds.skillById(owner, t.skillId, "impact", t.pos);
                        for (LivingEntity v : victims) {
                            applyVenom(owner, v, now);
                            ArenaStatuses.apply(owner, v, RevealMark.KEY, 1, 80, 1, "", 1, false, now);
                        }
                    }
                }
            } else if (now >= t.nextShotAt) {
                t.nextShotAt = now + sec(0.45);
                t.shotsLeft--;
                LivingEntity target = nearestEnemy(owner, t.pos, 4.4);
                if (target != null) {
                    EngineV2VisualEvents.beam(owner, "cave_fang", t.pos.add(0, 0.65, 0), target.getBoundingBox().getCenter(), 6);
                    if (ArenaServer.damage(owner, target, t.dmg, "magic", false, t.skillId)) {
                        applyVenom(owner, target, now);
                        CombatSounds.skillById(owner, t.skillId, "hit", target.position());
                    }
                }
                if (t.shotsLeft <= 0) {
                    EngineV2VisualEvents.end(owner, "cave_venom_box_pop", t.pos);
                    it.remove();
                }
            }
        }
    }

    private static void tickDrowned(ServerPlayer owner, long now) {
        DrownedState d = drowned(owner);
        // W tidal waterway trail for allies (4s lifetime, +18% move speed)
        d.waterways.removeIf(w -> w.until <= now);
        if (d.swimUntil > now && now >= d.nextWaterwayAt) {
            d.nextWaterwayAt = now + sec(0.35);
            Vec3 spot = owner.position();
            if (d.waterways.isEmpty() || d.waterways.get(d.waterways.size() - 1).pos.subtract(spot).horizontalDistanceSqr() >= 1.2) {
                d.waterways.add(new WaterwayNode(spot, now + sec(4.0)));
                EngineV2VisualEvents.area(owner, "drowned_waterway", spot, WATERWAY_RADIUS, 80);
            }
        }
        if (!d.waterways.isEmpty() && now % sec(0.25) == 0) {
            for (WaterwayNode node : d.waterways) {
                for (ServerPlayer ally : alliesInRadius(owner, node.pos, WATERWAY_RADIUS, false)) {
                    ArenaStatuses.apply(owner, ally, "haste", 0.18, 20, 1, "", 1, false, now);
                }
            }
        }
        // Grey health heal when unseen or swimming
        if (d.greyHealth > 0 && now % sec(0.25) == 0) {
            boolean unseen = d.swimUntil > now || owner.isInvisible();
            if (unseen) {
                double step = Math.min(d.greyHealth, owner.getMaxHealth() * 0.06);
                d.greyHealth -= step;
                float before = owner.getHealth();
                ArenaServer.heal(owner, owner, step);
                // Reveal only the first successful heal of a continuous recovery, never the
                // private reserve, a full-health tick or every quarter-second of regeneration.
                if (owner.getHealth() > before) {
                    if (d.lastGreyHeal > now || d.lastGreyHeal < now - sec(0.25))
                        ArenaSkills.confirmedPassive(owner, owner, now, true);
                    d.lastGreyHeal = now;
                }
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
                if (!ArenaServer.damage(owner, enemy, dmg, "physical", false, "shore")) continue;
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
            SurgeResult result = SurgeResult.MISS;
            for (LivingEntity enemy : enemiesInRadius(owner, at, 2.8)) {
                boolean execute = enemy.getHealth() <= threshold;
                boolean landed = execute
                        ? ArenaServer.damage(owner, enemy, enemy.getHealth() + enemy.getAbsorptionAmount() + 50,
                                "true_execute", false, "surge", true)
                        : ArenaServer.damage(owner, enemy, threshold * 0.5, "physical", false, "surge");
                // A saved hero is still alive. Match deaths keep a live vanilla body while awaiting respawn.
                boolean defeated = !enemy.isAlive() || enemy instanceof ServerPlayer player && MatchParticipant.waiting(player);
                result = result.include(heroTarget(enemy), landed, execute, defeated);
            }
            if (result != SurgeResult.MISS && ServerMotion.canPlace(owner, at)) ServerMotion.commitWallBlink(owner, at, 0);
            if (result == SurgeResult.EXECUTION) {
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
        // Passive 6m healing-theft grievous aura (40% base, 60% in sandstorm) + visible subtle aura ring!
        if (!ArenaStatuses.has(owner, "break_passive") && now % sec(0.5) == 0) {
            if (now % sec(2.0) == 0) {
                EngineV2VisualEvents.on(owner, owner, "husk_aura", owner.position(), new Vec3(6.0, 0, 0), 44);
            }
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
                        if (!ArenaServer.damage(owner, enemy, v.tickDmg, "magic_area_periodic", false, v.skillId)) continue;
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
                if (!ArenaServer.damage(owner, enemy, storm.tickDmg, "magic_area_periodic", false, storm.skillId)) continue;
                ArenaStatuses.apply(owner, enemy, "slow", 0.30, 24, 1, "", 1, false, now);
            }
        }
    }

    private static void publishPollen(ServerPlayer owner, int total, long now) {
        // The status mirrors a running total. Pickups and aura refreshes replace the same layer.
        ArenaStatuses.apply(owner, owner, "bee_pollen_stacks_v23", total, 1200,
                Math.min(50, total), "bee_pollen_total", 50, true, now);
    }

    private static void tickBee(ServerPlayer owner, long now) {
        BeeState b = bee(owner);
        if (!ArenaStatuses.has(owner, "break_passive") && now >= b.nextFlowerAt && b.flowers.size() < 4) {
            b.nextFlowerAt = now + sec(12.0);
            double ang = owner.getRandom().nextDouble() * Math.PI * 2;
            double dist = 5.0 + owner.getRandom().nextDouble() * 7.0;
            Vec3 spot = findFloorSpot(owner, owner.position().add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist), owner.position());
            b.flowers.add(spot);
            EngineV2VisualEvents.area(owner, "bee_flower", spot, FLOWER_RADIUS, 600);
        }
        for (var it = b.flowers.iterator(); it.hasNext();) {
            Vec3 f = it.next();
            if (distSqr(owner, owner.position(), f) <= FLOWER_RADIUS * FLOWER_RADIUS) {
                int oldTier = b.pollenStacks / 5;
                b.pollenStacks++;
                int newTier = b.pollenStacks / 5;
                ArenaServer.resource(owner, 18);
                ArenaStatuses.apply(owner, owner, "haste", 0.35, 70, 1, "", 1, true, now);
                publishPollen(owner, b.pollenStacks, now);
                EngineV2VisualEvents.end(owner, "bee_flower", f);
                EngineV2VisualEvents.area(owner, "bee_pollen_pickup", f.add(0, 0.35, 0), 1.45, 14);
                CombatSounds.heroAt(owner, "passive_proc", f);
                if (newTier > oldTier) {
                    EngineV2VisualEvents.on(owner, owner, "bee_evolution", owner.position(), new Vec3(newTier, 0, 0), 40);
                    owner.displayClientMessage(net.minecraft.network.chat.Component.literal(
                            "花粉质变（" + b.pollenStacks + " 层）：第 " + newTier + " 阶花蜜强化已激活！"), true);
                }
                it.remove();
            }
        }
        // Keep persistent pollen stack buff & golden evolution aura refreshed when >= 5 stacks!
        if (b.pollenStacks > 0 && now % sec(2.0) == 0) {
            publishPollen(owner, b.pollenStacks, now);
            int tier = b.pollenStacks / 5;
            if (tier >= 1) {
                EngineV2VisualEvents.on(owner, owner, "bee_evolution_aura", owner.position(), new Vec3(tier, 0, 0), 44);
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
                        for (LivingEntity e : enemiesInRadius(owner, p.pos, 2.7))
                            ArenaServer.damage(owner, e, p.power, "magic_area_periodic", false, p.skillId);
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
                for (LivingEntity e : enemiesInRadius(owner, c.pos, 3.8))
                    ArenaServer.damage(owner, e, c.dmg, "magic_area_periodic", false, c.skillId);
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
                    ArenaServer.riderDamage(source, target, base * mult, "magic", "passive");
                    EngineV2VisualEvents.beam(source, "evoker_slash", s.pos.add(0, 0.7, 0), target.getBoundingBox().getCenter(), 6);
                }
            }
        }
        // Bee passive 5-stack evolution pollen splash on basic attacks!
        if (basic && "bee".equals(ArenaServer.heroId(source))) {
            BeeState b = BEES.get(source.getUUID());
            if (b != null && b.pollenStacks >= 5) {
                int tier = b.pollenStacks / 5;
                double splashDmg = 14 + 4.0 * lv(source) + tier * 10.0 + ap(source) * 0.18;
                EngineV2VisualEvents.area(source, "bee_pollen_pickup", target.position().add(0, 0.5, 0), 2.2, 10);
                for (LivingEntity splash : enemiesInRadius(source, target.position(), 2.4)) {
                    if (splash != target) ArenaServer.riderDamage(source, splash, splashDmg, "magic", "nectar");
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
                    ArenaServer.riderDamage(source, target, 24 + 5.0 * lv(source) + b.pollenStacks * 2.0, "magic", "flower");
                }
            }
        }
    }

    static boolean graveSide(int ownerSide, int deadSide, boolean jungle) {
        return (ownerSide == 0 || ownerSide == 1) && (jungle ? deadSide == -1 : deadSide == 1 - ownerSide);
    }

    static boolean graveInReach(boolean sameLayer, boolean hostile, double distanceSquared) {
        return sameLayer && hostile && distanceSquared <= 12.0 * 12.0;
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (dead == null || !(dead.level() instanceof ServerLevel level) || MatchUnits.building(dead)
                || MatchVision.isWard(dead) || ArenaSummons.temporary(dead)) return;
        MatchRoom room = MatchRooms.arena(dead);
        boolean hero = dead instanceof ServerPlayer;
        boolean jungle = room != null && room.units().jungle(dead);
        int side = -1;
        if (room != null) {
            if (room.paused() || (!hero && !jungle && !room.units().laneMinion(dead))) return;
            side = dead instanceof ServerPlayer victim ? room.side(victim) : room.units().side(dead);
        } else if (dead instanceof ServerPlayer victim) {
            if (!ArenaServer.active(victim) || MatchRooms.room(victim) != null) return;
        } else if (!(dead instanceof Enemy) && dead.getType().getCategory() != MobCategory.MONSTER) return;

        // Resolve before MatchRooms.death drops unit ownership. Room players include bots.
        boolean bite = !hero && "lunge".equals(ArenaServer.killingSkill(dead, source));
        for (ServerPlayer p : room == null ? level.players() : room.players()) {
            if (!"zombie".equals(ArenaServer.heroId(p)) || !available(p) || ArenaStatuses.has(p, "break_passive")) continue;
            if (MatchRooms.room(p) != room || room != null && !graveSide(room.side(p), side, jungle)) continue;
            if (!graveInReach(sameLayer(p, dead), ArenaServer.hostilePair(p, dead),
                    distSqr(p, p.position(), dead.position()))) continue;
            ZombieState z = zombie(p);
            if (!z.tally.record(hero, bite && source.getEntity() == p)) continue;
            while (z.graves.size() >= 6) retireOldestGrave(p, z);
            z.graves.add(dead.position());
            showGrave(p, dead.position());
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
        String hero = ArenaServer.heroId(owner);
        if ("zombie".equals(hero) && "lunge".equals(skillId)) {
            ZombieState z = ZOMBIES.get(owner.getUUID());
            return z != null && canRaise(z.graves.size());
        }
        if ("drowned".equals(hero) && "surge".equals(skillId)) {
            DrownedState d = DROWNEDS.get(owner.getUUID());
            return d != null && d.recastUntil > now;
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
                int tier = pollen / 5;
                resources.add(hudItem("bee_pollen", "百花蜜层", "segments", pollen % 5, 5, pollen >= 5,
                        "#F7CA48", "EngineV2.bee", "已采集" + pollen + "朵野花（第" + tier + "阶质变）。",
                        "每5层触发质变：5层普攻花粉溅射，10/15层增加蜂巢上限并强化技能。"));
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        UUID id = owner.getUUID();
        SOLDIERS.remove(id);
        JAWS.remove(id);
        ZombieState z = ZOMBIES.remove(id);
        if (z != null) while (!z.graves.isEmpty()) retireOldestGrave(owner, z);
        VENOM_TRAPS.remove(id);
        TOXIC_MIRES.remove(id);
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
        VENOM_TRAPS.clear();
        TOXIC_MIRES.clear();
        DROWNEDS.clear();
        VORTICES.clear();
        SANDSTORMS.clear();
        BEES.clear();
        PUDDLES.clear();
        CAULDRONS.clear();
    }
}
