package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.endFx;
import static dev.mobarena.fullmod.server.V19SignatureMechanics.fx;

/** Mirror shots, planted fields and frost contacts. Timers run on the owner's paused match clock. */
final class MarksmanRework {
    static final String FROST = "stray_frost_v19";
    private static final Map<UUID, List<Spore>> SPORES = new HashMap<>();
    private static final Map<UUID, Field> MIASMA = new HashMap<>(), LENSES = new HashMap<>();
    private static final Map<UUID, Map<UUID, Long>> FREEZES = new HashMap<>();

    private MarksmanRework() {}

    static boolean ownsField(JsonObject skill) {
        if (!"ground".equals(str(obj(skill, "area"), "anchor", ""))) return false;
        var effects = arr(skill, "effects");
        return effects.size() == 1 && switch (str(effects.get(0).getAsJsonObject(), "type", "")) {
            case "mirror_volley", "spore_mushroom_trap", "miasma_bog_domain", "solar_lens_beacon" -> true;
            default -> false;
        };
    }

    static void reset() {
        SPORES.clear();
        MIASMA.clear();
        LENSES.clear();
        FREEZES.clear();
    }

    static void clear(ServerPlayer owner) {
        UUID id = owner.getUUID();
        var spores = SPORES.remove(id);
        if (spores != null) for (Spore spore : spores) sporeVisual(owner, spore.pos, 0);
        var fog = MIASMA.remove(id);
        if (fog != null) endFx(owner, "miasma", fog.pos);
        var lens = LENSES.remove(id);
        if (lens != null) endFx(owner, "lens", lens.pos);
        FREEZES.remove(id);
        for (var gate : FREEZES.values()) gate.remove(id);
    }

    private static List<LivingEntity> targets(ServerPlayer owner, Vec3 center, double radius) {
        var box = ArenaGeometry.searchBox(owner, center, center, radius);
        Vec3 origin = center.add(0, .75, 0);
        return owner.level().getEntitiesOfClass(LivingEntity.class, box,
                t -> ArenaFields.recipient(owner, t, "enemy")
                        && t.position().subtract(center).horizontalDistanceSqr() <= radius * radius
                        && ArenaCombatLayers.same(center.y, t)
                        && ArenaFields.sight(owner, origin, ArenaGeometry.actorCenter(owner, t)));
    }

    private static boolean damage(ServerPlayer owner, LivingEntity enemy, String id, Vec3 origin,
                                  double amount, String type) {
        return !ArenaStatuses.blockSpell(owner, enemy)
                && ArenaServer.damage(owner, enemy, amount, type, false, id, false, origin);
    }

    private static void status(ServerPlayer owner, LivingEntity target, String key, double amount, int ticks, long now) {
        ArenaStatuses.apply(owner, target, key, amount, ticks, 1, "", 1, false, now);
    }

    static double volleyMultiplier(int hits) {
        return hits <= 0 ? 0 : 1 + .35 * Math.min(hits - 1, 3);
    }

    static Vec3 beamDirection(Vec3 from, Vec3 focus, Vec3 fallback) {
        Vec3 flat = focus.subtract(from).multiply(1, 0, 1);
        return flat.lengthSqr() <= 1e-6 ? fallback : flat.normalize();
    }

    private static void turn(Mob clone, Vec3 dir) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
        clone.setYRot(yaw);
        clone.setYHeadRot(yaw);
        clone.yBodyRot = yaw;
    }

    private record Beams(int hits, Vec3 origin) {}

    static boolean castMirrorVolley(ServerPlayer owner, ArenaSummons summons, String skillId,
                                     JsonObject e, double amount, Vec3 center, long now) {
        if (center == null) return false;
        double reach = Math.clamp(num(e, "length", 9.5), 4, 15);
        double halfWidth = Math.clamp(num(e, "width", 1.3), .6, 2.5) * .5;
        Vec3 fallback = Vec3.directionFromRotation(0, owner.getYRot()).normalize();
        var shooters = new ArrayList<LivingEntity>();
        shooters.add(owner);
        for (Mob clone : summons.liveEntities("", true, now))
            if (clone.level() == owner.level() && clone.position().subtract(owner.position()).horizontalDistanceSqr() <= 484)
                shooters.add(clone);

        // Resolve every ray before applying damage so crossing beams never roll separate spell shields.
        Map<LivingEntity, Beams> hits = new LinkedHashMap<>();
        for (LivingEntity shooter : shooters) {
            Vec3 from = shooter.position().add(0, 1.15, 0);
            Vec3 dir = beamDirection(from, center, fallback);
            if (shooter instanceof Mob clone) turn(clone, dir);
            Vec3 end = from.add(dir.scale(reach));
            var wall = ArenaFields.clip(owner, from, end);
            if (wall.getType() != HitResult.Type.MISS) end = ArenaGeometry.beforeWall(from, wall.getLocation());
            fx(owner, "mirror_ray", from, end.subtract(from), 8);
            if (shooter == owner) {
                // One focus sound for the volley, bounded by the real ray even on a miss.
                double distance = Math.min(center.subtract(from).horizontalDistance(), end.distanceTo(from));
                CombatSounds.skillById(owner, skillId, "impact", from.add(dir.scale(distance)));
            }
            var box = ArenaGeometry.searchBox(owner, from, end, halfWidth);
            for (LivingEntity enemy : owner.level().getEntitiesOfClass(LivingEntity.class, box,
                    t -> ArenaFields.recipient(owner, t, "enemy") && ArenaCombatLayers.same(shooter, t))) {
                if (ArenaGeometry.contactFraction(owner, enemy, from, end, halfWidth, false) > 1
                        || !ArenaFields.sight(owner, from, ArenaGeometry.actorCenter(owner, enemy))) continue;
                hits.compute(enemy, (t, old) -> old == null ? new Beams(1, from) : new Beams(old.hits + 1, old.origin));
            }
        }
        hits.forEach((enemy, beams) -> {
            if (damage(owner, enemy, skillId, beams.origin, amount * volleyMultiplier(beams.hits), "magic")
                    && beams.hits >= 2 && ArenaFields.recipient(owner, enemy, "enemy"))
                status(owner, enemy, "blind", 0, 20, now);
        });
        return true;
    }

    static Vec3 armyPoint(Vec3 pivot, int vertex, int attempt) {
        double angle = (vertex + (attempt % 2 == 0 ? 1 : -1) * ((attempt + 1) / 2) / 10d) * Math.PI * 2 / 3;
        return pivot.add(Math.cos(angle) * 3.4, 0, Math.sin(angle) * 3.4);
    }

    static boolean castHallucinationArmy(ServerPlayer owner, ArenaSummons summons, String skillId,
                                          JsonObject e, LivingEntity target, double amount, Vec3 center, long now) {
        if (!ArenaFields.recipient(owner, target, "enemy")
                || !ArenaGeometry.centerInRange(owner, target, num(e, "radius", 8.5), false)) return false;
        Vec3 pivot = new Vec3(target.getX(), ArenaCombatLayers.surface(target), target.getZ());
        int duration = Math.clamp(integer(e, "duration", 120), 40, 240);
        var spec = new JsonObject();
        spec.addProperty("behavior", "decoy");
        spec.addProperty("appearance", "owner_costume");
        spec.addProperty("health", Math.max(115, owner.getMaxHealth() * .32));
        spec.addProperty("range", 10);
        spec.addProperty("rushTicks", 0);
        spec.addProperty("fireImmune", true);
        for (int i = 0; i < 3; i++) {
            for (int attempt = 0; attempt < 9; attempt++) {
                Vec3 spot = V19SignatureMechanics.findFloorSpot(owner, armyPoint(pivot, i, attempt), null);
                if (spot == null || !ArenaCombatLayers.same(pivot.y, spot.y)
                        || !ArenaFields.sight(owner, pivot.add(0, 1, 0), spot.add(0, 1, 0))) continue;
                if (summons.create("minecraft:zombie", skillId, spec, spot, 0, 1, duration, now)) break;
            }
        }
        fx(owner, "mirror_army", pivot, new Vec3(3.8, 0, 0), 16);
        for (LivingEntity enemy : targets(owner, pivot, 3.8)) {
            // The point target has already passed the cast's spell shield check.
            if (enemy != target && ArenaStatuses.blockSpell(owner, enemy)) continue;
            if (!ArenaServer.damage(owner, enemy, amount, "magic", false, skillId, false, pivot)
                    || !ArenaFields.recipient(owner, enemy, "enemy")) continue;
            status(owner, enemy, "blind", 0, 22, now);
            status(owner, enemy, "slow", .34, 34, now);
        }
        return true;
    }

    private static void mirrorBasics(ServerPlayer owner, LivingEntity target, double healthDealt, long now) {
        var combat = ArenaServer.combat(owner);
        if (combat == null || ArenaStatuses.has(owner, "break_passive")) return;
        Vec3 aim = ArenaGeometry.actorCenter(owner, target);
        double damage = healthDealt * .28 + ArenaServer.stat(owner, "ability_power") * .14;
        int fired = 0;
        var clones = combat.skills().summons().liveEntities("", true, now);
        if (clones.isEmpty()) return;
        clones.sort(Comparator.comparingDouble(t -> t.position().subtract(aim).horizontalDistanceSqr()));
        for (Mob clone : clones) {
            if (fired >= 3 || !ArenaFields.recipient(owner, target, "enemy")) break;
            Vec3 from = clone.position().add(0, 1.15, 0);
            if (!ArenaCombatLayers.same(clone, target) || from.subtract(aim).horizontalDistanceSqr() > 14 * 14
                    || !ArenaFields.sight(owner, from, aim)) continue;
            turn(clone, beamDirection(from, aim, owner.getLookAngle()));
            fx(owner, "mirror_bolt", from, aim.subtract(from), 6);
            if (fired == 0) CombatSounds.heroAt(owner, "passive_proc", from);
            fired++;
            if (!ArenaStatuses.interceptProjectile(owner, target, from))
                ArenaServer.damage(owner, target, damage, "magic_projectile", false, "passive", false, from);
        }
    }

    static List<Spore> traps(ServerPlayer owner) {
        return SPORES.getOrDefault(owner.getUUID(), List.of());
    }

    record Spore(String id, Vec3 pos, double amount, double radius, long armedAt, long until) implements MatchVision.Trap {
        boolean armed(long now) { return now >= armedAt && now < until; }
        @Override public Vec3 point() { return pos; }
        @Override public boolean live(ServerPlayer owner) {
            if (until > ArenaServer.now(owner)) for (var spore : traps(owner)) if (spore == this) return true;
            return false;
        }
        @Override public void disarm(ServerPlayer owner) {
            var bed = SPORES.get(owner.getUUID());
            if (bed != null && bed.removeIf(spore -> spore == this)) {
                sporeVisual(owner, pos, 0);
                if (bed.isEmpty()) SPORES.remove(owner.getUUID());
            }
        }
    }

    // Hidden traps are not public room effects, even if an enemy can see their owner.
    private static void sporeVisual(ServerPlayer owner, Vec3 pos, int ticks) {
        if (owner.hasDisconnected() || !ServerPlayNetworking.canSend(owner, Wire.Fx.TYPE)) return;
        ServerPlayNetworking.send(owner, new Wire.Fx("visual:v19_spore", owner.getId(),
                pos.x, pos.y, pos.z, 1.8f, 0, 0, EngineClock.legacyTicksToEngine(ticks)));
    }

    static Spore plant(List<Spore> bed, Spore spore, long now) {
        bed.removeIf(m -> m.until <= now);
        Spore removed = bed.size() >= 5 ? bed.removeFirst() : null;
        bed.add(spore);
        return removed;
    }

    static boolean nearSpore(ServerPlayer owner, Vec3 point, long now) {
        for (Spore spore : SPORES.getOrDefault(owner.getUUID(), List.of()))
            if (spore.until > now && spore.pos.subtract(point).horizontalDistanceSqr() < 2.6 * 2.6) return true;
        return false;
    }

    static boolean castSporeMushroomTrap(ServerPlayer owner, String skillId, JsonObject e,
                                          double amount, Vec3 center, long now) {
        if (center == null) return false;
        int duration = Math.clamp(integer(e, "duration", 700), 100, 1800);
        var spore = new Spore(skillId, center, amount, Math.clamp(num(e, "radius", 2.8), 1.5, 5),
                now + EngineClock.legacyTicksToEngine(12), now + EngineClock.legacyTicksToEngine(duration));
        Spore old = plant(SPORES.computeIfAbsent(owner.getUUID(), ignored -> new ArrayList<>()), spore, now);
        if (old != null) sporeVisual(owner, old.pos, 0);
        sporeVisual(owner, center, duration);
        return true;
    }

    private static void tickSpores(ServerPlayer owner, List<Spore> spores, long now) {
        // Scan at 20 Hz even when the simulation runs at 60/120 Hz.
        for (var it = spores.iterator(); it.hasNext();) {
            var spore = it.next();
            if (now >= spore.until) { it.remove(); continue; }
            if (!spore.armed(now) || (now - spore.armedAt) % EngineClock.scale() != 0
                    || targets(owner, spore.pos, 1.8).isEmpty()) continue;
            it.remove();
            sporeVisual(owner, spore.pos, 0);
            fx(owner, "spore_blast", spore.pos, new Vec3(spore.radius, 0, 0), 14);
            CombatSounds.skillById(owner, spore.id, "impact", spore.pos);
            for (LivingEntity enemy : targets(owner, spore.pos, spore.radius)) {
                if (!damage(owner, enemy, spore.id, spore.pos, spore.amount, "magic")
                        || !ArenaFields.recipient(owner, enemy, "enemy")) continue;
                ArenaStatuses.apply(owner, enemy, "poison", 9 + ArenaServer.level(owner) * 2, 80, 2, "", 1, false, now);
                status(owner, enemy, "slow", .35, 36, now);
                status(owner, enemy, RevealMark.KEY, 0, 60, now);
            }
        }
        if (spores.isEmpty()) SPORES.remove(owner.getUUID());
    }

    static double venomMultiplier(int stacks) {
        return stacks <= 0 ? 0 : 1 + .45 * Math.min(3, stacks - 1);
    }

    static boolean castVenomExpunge(ServerPlayer owner, String skillId, JsonObject e, double amount, long now) {
        int full = 0;
        boolean hit = false;
        for (LivingEntity enemy : targets(owner, owner.position(), Math.clamp(num(e, "radius", 8.5), 3, 14))) {
            int stacks = ArenaStatuses.stacksFrom(owner, enemy, "poison");
            if (stacks <= 0 || !damage(owner, enemy, skillId, owner.position(),
                    amount * venomMultiplier(stacks), str(e, "damageKey", "physical"))) continue;
            hit = true;
            ArenaStatuses.consumeStacksFrom(owner, enemy, "poison", stacks);
            if (stacks >= 4) {
                full++;
                if (ArenaFields.recipient(owner, enemy, "enemy")) status(owner, enemy, "root", 0, 18, now);
            }
            fx(owner, "expunge", ArenaGeometry.actorCenter(owner, enemy), new Vec3(stacks, 0, 0), 12);
        }
        if (full > 0) {
            ArenaServer.heal(owner, owner, (36 + ArenaServer.level(owner) * 6) * Math.min(2, full));
            ArenaServer.resource(owner, 15);
        }
        return hit;
    }

    /** Pulses are anchored to deployment, including an immediate first pulse. */
    static final class Field {
        final String id;
        final Vec3 pos;
        final double amount, radius;
        final long until;
        final int interval;
        long next;
        int pulses;
        Field(String id, Vec3 pos, double amount, double radius, long now, int duration, int period) {
            this.id = id;
            this.pos = pos;
            this.amount = amount;
            this.radius = radius;
            this.next = now;
            this.until = now + EngineClock.legacyTicksToEngine(duration);
            this.interval = EngineClock.legacyTicksToEngine(period);
        }
        boolean due(long now) {
            if (now < next || now >= until) return false;
            next += interval;
            pulses++;
            return true;
        }
    }

    static boolean castMiasmaBogDomain(ServerPlayer owner, String skillId, JsonObject e,
                                        double amount, Vec3 center, long now) {
        if (center == null) return false;
        int duration = Math.clamp(integer(e, "duration", 90), 40, 180);
        Field fog = new Field(skillId, center, amount, Math.clamp(num(e, "radius", 4.4), 2.5, 7), now, duration, 15);
        Field old = MIASMA.put(owner.getUUID(), fog);
        if (old != null) endFx(owner, "miasma", old.pos);
        fx(owner, "miasma", center, new Vec3(fog.radius, 0, 0), duration);
        tickFog(owner, fog, now);
        return true;
    }

    private static void tickFog(ServerPlayer owner, Field fog, long now) {
        if (now >= fog.until) {
            MIASMA.remove(owner.getUUID());
            CombatSounds.skillById(owner, fog.id, "end", fog.pos);
            return;
        }
        if (!fog.due(now)) return;
        CombatSounds.skillById(owner, fog.id, "loop", fog.pos);
        for (LivingEntity enemy : targets(owner, fog.pos, fog.radius)) {
            if (!damage(owner, enemy, fog.id, fog.pos, fog.amount, "magic")
                    || !ArenaFields.recipient(owner, enemy, "enemy")) continue;
            status(owner, enemy, "poison", 10 + ArenaServer.level(owner) * 2.2, 80, now);
            status(owner, enemy, "grievous", .5, 45, now);
            if ((fog.pulses & 1) == 1) status(owner, enemy, "blind", 0, 12, now);
        }
        if (owner.position().subtract(fog.pos).horizontalDistanceSqr() <= fog.radius * fog.radius
                && ArenaCombatLayers.same(fog.pos.y, owner)
                && ArenaFields.sight(owner, fog.pos.add(0, .75, 0), ArenaGeometry.actorCenter(owner, owner))) {
            status(owner, owner, "camouflage", 0, 22, now);
            status(owner, owner, "attack_haste", .38, 25, now);
        }
    }

    static boolean castSolarLensBeacon(ServerPlayer owner, String skillId, JsonObject e,
                                        double amount, Vec3 center, long now) {
        if (center == null) return false;
        int duration = Math.clamp(integer(e, "duration", 120), 40, 240);
        Field lens = new Field(skillId, center, amount, Math.clamp(num(e, "radius", 3), 1.8, 5), now, duration, 20);
        Field old = LENSES.put(owner.getUUID(), lens);
        if (old != null) endFx(owner, "lens", old.pos);
        fx(owner, "lens", center, new Vec3(lens.radius, 0, 0), duration);
        tickLens(owner, lens, now);
        return true;
    }

    private static void tickLens(ServerPlayer owner, Field lens, long now) {
        if (now >= lens.until) { LENSES.remove(owner.getUUID()); return; }
        if (!lens.due(now)) return;
        for (LivingEntity enemy : targets(owner, lens.pos, lens.radius)) {
            if (ArenaStatuses.blockSpell(owner, enemy)) continue;
            status(owner, enemy, "armor_break", 14, 50, now);
            status(owner, enemy, RevealMark.KEY, 0, 40, now);
        }
    }

    static boolean refracts(boolean basic, String skill) {
        return basic || "q".equals(skill) || "r".equals(skill);
    }

    private static void flare(ServerPlayer owner, LivingEntity target, long now) {
        Field lens = LENSES.get(owner.getUUID());
        if (lens == null || now >= lens.until
                || target.position().subtract(lens.pos).horizontalDistance() > lens.radius + 1.2
                || !ArenaCombatLayers.same(lens.pos.y, target)
                || !ArenaFields.sight(owner, lens.pos.add(0,.75,0), ArenaGeometry.actorCenter(owner, target))) return;
        LENSES.remove(owner.getUUID());
        endFx(owner, "lens", lens.pos);
        fx(owner, "flare", lens.pos, new Vec3(lens.radius, 0, 0), 14);
        CombatSounds.skillById(owner, lens.id, "impact", lens.pos);
        for (LivingEntity enemy : targets(owner, lens.pos, lens.radius)) {
            if (!damage(owner, enemy, lens.id, lens.pos, lens.amount, "physical")
                    || !ArenaFields.recipient(owner, enemy, "enemy")) continue;
            status(owner, enemy, "blind", 0, 20, now);
            status(owner, enemy, "armor_break", 16, 60, now);
        }
    }

    static double sniperScale(double distanceSqr) {
        return distanceSqr >= 7.5 * 7.5 ? 1.18 : distanceSqr <= 3.2 * 3.2 ? .82 : 1;
    }

    static double modify(LivingEntity source, LivingEntity target, double amount, boolean periodic, String skill) {
        if (periodic || !(source instanceof ServerPlayer owner) || !"parched".equals(ArenaServer.heroId(owner))
                || !ArenaServer.hostilePair(owner, target) || ArenaStatuses.has(owner, "break_passive")) return amount;
        return amount * sniperScale(owner.position().subtract(target.position()).horizontalDistanceSqr());
    }

    static boolean canShatter(int stacks, long now, long ready) {
        return stacks >= 4 && now >= ready;
    }

    static boolean frost(ServerPlayer owner, LivingEntity target, int added, int duration, long now) {
        if (!ArenaFields.recipient(owner, target, "enemy") || ArenaStatuses.has(owner, "break_passive")) return false;
        int count = Math.min(4, ArenaStatuses.stacksFrom(owner, target, FROST) + added);
        // Lease each hunter separately. Other players cannot steal stacks or trigger the freeze.
        if (!ArenaStatuses.apply(owner, target, FROST, .08, duration, count,
                FROST + "/" + owner.getUUID(), 1, true, now)) return false;
        if (count < 4) return true;
        var gate = FREEZES.computeIfAbsent(owner.getUUID(), id -> new HashMap<>());
        if (!canShatter(count, now, gate.getOrDefault(target.getUUID(), 0L))) return true;
        gate.put(target.getUUID(), now + EngineClock.secondsToTicks(5));
        // Resolve Frost Step while the mark is still visible to the configured reaction.
        var combat = ArenaServer.combat(owner);
        if (combat != null) combat.skills().offensiveHit(target, now);
        if (!ArenaStatuses.consumeStacksFrom(owner, target, FROST, 4)) return true;
        double amount = 34 + 6 * ArenaServer.level(owner) + .35 * ArenaServer.stat(owner, "attack_damage");
        Vec3 center = ArenaGeometry.actorCenter(owner, target);
        if (ArenaServer.damage(owner, target, amount, "magic", false, "rime")) {
            if (ArenaFields.recipient(owner, target, "enemy")) status(owner, target, "stun", 0, 15, now);
            fx(owner, "shatter", center, Vec3.ZERO, 12);
            CombatSounds.heroAt(owner, "passive_proc", center);
        }
        return true;
    }

    static void tick(ServerPlayer owner, long now) {
        UUID id = owner.getUUID();
        var bed = SPORES.get(id);
        if (bed != null) tickSpores(owner, bed, now);
        var fog = MIASMA.get(id);
        if (fog != null) tickFog(owner, fog, now);
        var lens = LENSES.get(id);
        if (lens != null) tickLens(owner, lens, now);
        var gate = FREEZES.get(id);
        if (gate != null && now % EngineClock.targetTps() == 0) {
            gate.values().removeIf(until -> now >= until);
            if (gate.isEmpty()) FREEZES.remove(id);
        }
    }

    static void hit(ServerPlayer source, LivingEntity target, double healthDealt,
                    String kind, boolean basic, String skill) {
        if (healthDealt <= 0 || !ArenaServer.hostilePair(source, target)) return;
        switch (ArenaServer.heroId(source)) {
            case "illusioner" -> {
                if (basic && ArenaFields.recipient(source, target, "enemy"))
                    mirrorBasics(source, target, healthDealt, ArenaServer.now(source));
            }
            case "parched" -> {
                if (refracts(basic, skill)) flare(source, target, ArenaServer.now(source));
            }
            // Q/E/R apply their own configured stacks. Damage callbacks include Q's wall
            // bonus and the shatter itself and must never add another stack for those.
            case "stray" -> {
                if (basic) frost(source, target, 1, 75, ArenaServer.now(source));
            }
            default -> {}
        }
    }
}
