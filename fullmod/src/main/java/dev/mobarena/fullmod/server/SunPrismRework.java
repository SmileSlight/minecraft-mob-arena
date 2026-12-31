package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.movement.HeroInput;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroReworkMechanics.*;

/** The dual-flintlock and prism-blade kits. All deadlines belong to the caster's room clock. */
final class SunPrismRework {
    private static final String STRUT = "mirage_strut";
    private static final String BARRAGE = "solar_barrage";
    private static final String BOX = "magic_box_call";
    private static final String SENTINEL = "mirror_sentinel";
    private static final int MAX_BLADES = 20;
    private static final int WAVES = 10;
    private static final int PATROL_TICKS = 36;
    private static final int BOX_WAIT = 18;
    private static final int BOX_FLIGHT = 9;
    private static final Map<ServerPlayer, State> ACTIVE = new IdentityHashMap<>();

    private SunPrismRework() {}

    private static final class MirrorClone {
        Vec3 pos;
        final long until;
        long nextRefresh;
        MirrorClone(Vec3 pos, long until) { this.pos = pos; this.until = until; }
    }

    private static final class GlassObelisk {
        final Vec3 pos;
        final long until;
        long nextRefresh;
        GlassObelisk(Vec3 pos, long until) { this.pos = pos; this.until = until; }
    }

    private static final class MoltenTrench {
        final Vec3 start, end;
        final double tickDmg;
        long nextTick;
        final long until;
        MoltenTrench(Vec3 start, Vec3 end, double tickDmg, long nextTick, long until) {
            this.start = start; this.end = end; this.tickDmg = tickDmg; this.nextTick = nextTick; this.until = until;
        }
    }

    private static final class State {
        LivingEntity lastTap;
        long unhurtSince, renewStrutAt, seekAt;
        double kilnHeat; // Parched Solar-Glass Kiln Heat 0..100
        long nextHeatDecay;
        Barrage barrage;
        ServerPlayer partner;
        final Map<LivingEntity, Resonance> marks = new IdentityHashMap<>();
        final List<Patrol> patrols = new ArrayList<>();
        final List<Box> boxes = new ArrayList<>();
        final List<MirrorClone> clones = new ArrayList<>();
        final List<GlassObelisk> obelisks = new ArrayList<>();
        final List<MoltenTrench> trenches = new ArrayList<>();
        final List<Shot> shots = new ArrayList<>();
        State(long now) { unhurtSince = now; }
    }

    private static final class Barrage {
        final Vec3 origin, direction;
        final JsonObject area;
        final double amount, reach;
        final long started;
        final Map<LivingEntity, Integer> hits = new IdentityHashMap<>();
        int fired, serial;
        Barrage(Vec3 origin, Vec3 direction, JsonObject effect, double amount, long started) {
            this.origin = origin;
            this.direction = direction;
            this.reach = num(effect, "length", 11.5);
            this.amount = amount;
            this.started = started;
            this.area = new JsonObject();
            area.addProperty("shape", "cone");
            area.addProperty("length", reach);
            area.addProperty("angle", num(effect, "angle", 38));
        }
    }

    private static final class Shot {
        final String id;
        final Vec3 direction;
        final double reach, amount, bounce;
        final boolean prism;
        final int duration;
        final long started;
        final Set<Integer> hit = new HashSet<>();
        int carry = 1;
        final Vec3 from;
        Vec3 point, lastPierce;
        Shot(String id, Vec3 origin, Vec3 direction, JsonObject effect, double amount, boolean prism, long now) {
            this.id = id;
            this.prism = prism;
            this.duration = prism ? 8 : 6;
            this.direction = direction;
            this.reach = num(effect, "length", prism ? 11.5 : 8);
            this.bounce = num(effect, "radius", 5);
            this.amount = amount;
            this.started = now;
            this.from = this.point = origin;
        }

        void present(ServerPlayer owner, int ticks) {
            SixHeroVisualEvents.beam(owner, prism ? "prism_cast" : "sun_cast", from,
                    from.add(direction.scale(reach)), ticks);
        }
    }

    private static final class Patrol {
        final Vec3 origin, direction;
        final double amount;
        final long started;
        final Set<Integer> hit = new HashSet<>();
        Vec3 point;
        Patrol(Vec3 origin, Vec3 direction, double amount, long now) {
            this.point = this.origin = origin;
            this.direction = direction;
            this.amount = amount;
            this.started = now;
        }
    }

    private static final class Box {
        final Vec3 direction;
        final double amount;
        final long launch;
        ServerPlayer ally;
        Vec3 land;
        Box(ServerPlayer ally, Vec3 direction, double amount, long now) {
            this.ally = ally;
            this.direction = direction;
            this.amount = amount;
            this.launch = ally == null ? now : now + ticks(BOX_WAIT);
        }
    }

    private static State state(ServerPlayer owner, long now) {
        return ACTIVE.computeIfAbsent(owner, ignored -> new State(now));
    }

    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }

    private static boolean live(LivingEntity target) {
        return target != null && !target.isRemoved() && target.isAlive() && !target.isSpectator()
                && !(target instanceof ServerPlayer player && MatchParticipant.waiting(player));
    }

    private static boolean ally(ServerPlayer owner, ServerPlayer other) {
        return live(other) && owner != other && owner.level() == other.level()
                && MatchRooms.arena(owner) == MatchRooms.arena(other) && ArenaServer.active(other)
                && ArenaFields.recipient(owner, other, "ally");
    }

    private static Vec3 direction(ServerPlayer owner, Vec3 from, Vec3 center) {
        Vec3 delta = center == null ? Vec3.ZERO : center.subtract(from).multiply(1, 0, 1);
        return delta.horizontalDistanceSqr() > .0001 ? delta.normalize() : aimDir(owner, center);
    }

    static boolean executeEffect(ArenaSkills skills, ServerPlayer owner, ArenaSummons summons,
                                 String skillId, JsonObject effect, LivingEntity target, double amount,
                                 int rank, Vec3 center, boolean passive, long now, Vec3 origin) {
        Vec3 from = origin != null ? origin : owner.position();
        switch (str(effect, "type", "")) {
            case "ricochet_slug_shot" -> {
                // Parched Q (棱砂折射弹): Superheated flintlock glass-slug; hitting a Mirage Obelisk (W) or wall refracts into an extended blazing solar-glass beam!
                Vec3 dir = direction(owner, from, center);
                castParchedQ(owner, skillId, from, dir, amount, now);
            }
            case "pierce_stack_transfer" -> {
                Vec3 dir = direction(owner, from, center);
                Shot shot = new Shot(skillId, from.add(0, 1, 0), dir, effect, amount, true, now);
                state(owner, now).shots.add(shot);
                shot.present(owner, shot.duration);
                mirrorClonesFire(owner, state(owner, now), null, from.add(dir.scale(9.0)), amount * 0.35, now);
                hop(owner);
            }
            case "mirage_strut_boost" -> {
                // Parched W (蜃楼琉璃柱): Raises a translucent Desert-Glass Prism Obelisk (max 2, 4.5s) out of the sand!
                castParchedW(owner, skillId, from, center, amount, now);
            }
            case "solar_cone_barrage" -> {
                // Parched R (炽阳琉璃劫): Brief 0.4s brace -> sweeping 13m Sun-Kiln Laser Beam + molten glass trench + shatters W Obelisks into 360° Blinding Novas!
                castParchedR(owner, skillId, from, direction(owner, from, center), amount, now);
            }
            case "mirror_sentinel_patrol" -> {
                Vec3 dir = direction(owner, from, center);
                state(owner, now).patrols.add(new Patrol(from, dir, amount, now));
                SixHeroVisualEvents.beam(owner, "mirror_sentinel", from, from.add(dir.scale(14)), PATROL_TICKS);
            }
            case "phantom_rend_rip" -> rend(skills, owner, skillId, num(effect, "radius", 9.5), amount, now);
            case "magic_box_fate_call" -> castIllusionerHallOfMirrors(owner, from, center, direction(owner, from, center),
                    amount, now, skills.recastState(BOX, now));
            default -> { return false; }
        }
        return true;
    }

    static LivingEntity lastTap(ServerPlayer owner) {
        State s = ACTIVE.get(owner);
        return s != null && live(s.lastTap) ? s.lastTap : null;
    }

    static double tapRatio(int level) { return .32 + .32 * Math.clamp(level - 1, 0, 17) / 17; }

    // ---- Parched: Solar-Glass Kiln & Mirage Obelisk Kit (#28 Redesign) ----
    private static void addKilnHeat(ServerPlayer owner, State s, double delta, long now) {
        s.kilnHeat = Math.clamp(s.kilnHeat + delta, 0, 100);
        s.nextHeatDecay = now + ticks(60);
    }

    /** The slug stops at its first enemy. A prism farther down the predicted path was never struck. */
    static boolean refracts(boolean hitEnemy, boolean hitWall, boolean livePrism) {
        return !hitEnemy && (hitWall || livePrism);
    }

    private static void castParchedQ(ServerPlayer owner, String id, Vec3 from, Vec3 dir, double dmg, long now) {
        State s = state(owner, now);
        addKilnHeat(owner, s, 18, now);
        Vec3 start = from.add(0, 1.05, 0);
        Vec3 maxEnd = start.add(dir.scale(9.5));
        var wall = ArenaFields.clip(owner, start, maxEnd);
        Vec3 stop = wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS ? wall.getLocation() : maxEnd;
        double maxDist = start.distanceTo(stop);
        // Check if slug intersects a Mirage Glass Obelisk (W)
        GlassObelisk hitObelisk = null;
        double obeliskDist = maxDist;
        for (GlassObelisk ob : s.obelisks) {
            if (ob.until <= now) continue;
            Vec3 toOb = ob.pos.subtract(from).multiply(1, 0, 1);
            double proj = toOb.dot(dir);
            if (proj > 0.4 && proj < obeliskDist) {
                Vec3 closest = from.add(dir.scale(proj));
                if (closest.subtract(ob.pos).horizontalDistanceSqr() <= 1.35 * 1.35) {
                    obeliskDist = proj;
                    hitObelisk = ob;
                }
            }
        }
        Vec3 launchEnd = start.add(dir.scale(obeliskDist));
        SixHeroVisualEvents.beam(owner, "sun_cast", start, launchEnd, 8);
        GlassObelisk refractor = hitObelisk;
        boolean hitWall = wall.getType() != net.minecraft.world.phys.HitResult.Type.MISS && refractor == null;
        EngineV2Projectile.launch(owner, start, dir, obeliskDist, 1.55, 0.75, true, (enemy, pt, hitNow) -> {
            if (ArenaServer.damage(owner, enemy, dmg, "physical_projectile", false, id))
                CombatSounds.skillById(owner, id, "hit", pt);
            return true;
        }, (endPt, hitEnemy, wallHit, finNow) -> {
            // Retire only this slug; keep the independently keyed refracted beam.
            if (hitEnemy || wallHit) SixHeroVisualEvents.beam(owner, "sun_cast", start, launchEnd, 0);
            boolean livePrism = !wallHit && refractor != null && refractor.until > finNow && s.obelisks.contains(refractor);
            if (refracts(hitEnemy, wallHit || hitWall, livePrism)) {
                // Refract into a blazing 11.5m solar-glass crit beam!
                Vec3 refOrigin = livePrism ? refractor.pos.add(0, 1.1, 0) : endPt;
                LivingEntity focus = EngineV2Mechanics.nearestEnemy(owner, refOrigin, 11.5);
                Vec3 refDir = focus != null
                        ? focus.position().subtract(refOrigin).multiply(1, 0, 1).normalize()
                        : (livePrism ? dir : new Vec3(-dir.x, 0, dir.z).normalize());
                Vec3 refEnd = refOrigin.add(refDir.scale(11.5));
                SixHeroVisualEvents.beam(owner, "ricochet", refOrigin, refEnd, 12);
                CombatSounds.skillById(owner, id, "impact", refOrigin);
                for (LivingEntity e : EngineV2Mechanics.enemiesOnLine(owner, refOrigin, refEnd, 1.15)) {
                    if (!hitSurvivor(owner, e, dmg * 1.55, "physical_critical_fixed_projectile", id)) continue;
                    ArenaStatuses.apply(owner, e, "armor_break", 18, 60, 1, "", 1, false, finNow);
                    ArenaStatuses.apply(owner, e, "ignite", 16, 50, 1, "", 1, false, finNow);
                }
            }
        });
    }

    private static void castParchedW(ServerPlayer owner, String id, Vec3 from, Vec3 center, double amount, long now) {
        State s = state(owner, now);
        addKilnHeat(owner, s, 14, now);
        Vec3 targetAt = center != null ? EngineV2Mechanics.clampReach(from, center, 8.5)
                : from.add(direction(owner, from, null).scale(5.5));
        Vec3 spot = findFloorSpot(owner, targetAt, from);
        s.obelisks.removeIf(o -> o.until <= now);
        while (s.obelisks.size() >= 2) {
            GlassObelisk old = s.obelisks.remove(0);
            EngineV2VisualEvents.end(owner, "parched_obelisk", old.pos);
        }
        GlassObelisk ob = new GlassObelisk(spot, now + ticks(90));
        ob.nextRefresh = now + ticks(30);
        s.obelisks.add(ob);
        EngineV2VisualEvents.beam(owner, "parched_sand_wave", from.add(0, 0.35, 0), spot.add(0, 0.35, 0), 8);
        // X is the marker size. Y is the one-time impact radius and stays zero on later refreshes.
        double popRadius = 2.2;
        EngineV2VisualEvents.areaDir(owner, "parched_obelisk", spot, new Vec3(1.6, popRadius, 0), 90);
        CombatSounds.skillById(owner, id, "release", spot);
        double popDmg = 38 + ArenaServer.level(owner) * 5.0 + ArenaServer.stat(owner, "attack_damage") * 0.35;
        for (LivingEntity e : enemiesInRadius(owner, spot, popRadius)) {
            if (!hitSurvivor(owner, e, popDmg, "magic", id)) continue;
            ArenaStatuses.apply(owner, e, "slow", 0.35, 30, 1, "", 1, false, now);
            Vec3 away = e.position().subtract(spot).multiply(1, 0, 1);
            if (away.lengthSqr() > 0.04) ServerMotion.grab(owner, e, e.position().add(away.normalize().scale(1.4)), 5);
        }
    }

    static boolean castParchedE(ServerPlayer owner, String id, Vec3 from, Vec3 dir, double dmg, long now) {
        State s = state(owner, now);
        // Fast 4.2m sand-slide + takeoff molten-sand blinding scatter + vents 25 Heat into AS boost!
        s.kilnHeat = Math.max(0, s.kilnHeat - 25);
        ArenaStatuses.clearSlows(owner);
        ArenaStatuses.apply(owner, owner, PARCHED_STRUT, .26, 60, 1, "", 1, false, now);
        ArenaStatuses.apply(owner, owner, "parched_as_v20", 0.42, 60, 1, "", 1, false, now);
        EngineV2VisualEvents.area(owner, "parched_dust_fan", from, 3.6, 14);
        for (LivingEntity e : enemiesInRadius(owner, from, 3.6)) {
            if (!hitSurvivor(owner, e, dmg, "magic", id)) continue;
            ArenaStatuses.apply(owner, e, "blind", 0, 13, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, e, "slow", 0.36, 30, 1, "", 1, false, now);
        }
        EngineV2Mechanics.dash(owner, dir, 4.2, 6, 0.14f);
        return true;
    }

    private static void castParchedR(ServerPlayer owner, String id, Vec3 from, Vec3 dir, double amount, long now) {
        State s = state(owner, now);
        addKilnHeat(owner, s, 35, now);
        Vec3 start = from.add(0, 1.0, 0);
        Vec3 end = start.add(dir.scale(13.0));
        double beamDmg = amount * 3.8 + ArenaServer.stat(owner, "attack_damage") * 0.65;
        SixHeroVisualEvents.beam(owner, "solar_wave", start, end, 18);
        EngineV2VisualEvents.beam(owner, "parched_glass_trench", from.add(0, 0.08, 0), from.add(dir.scale(13.0)).add(0, 0.08, 0), 80);
        CombatSounds.skillById(owner, id, "impact", end);
        for (LivingEntity e : EngineV2Mechanics.enemiesOnLine(owner, from, from.add(dir.scale(13.0)), 1.65)) {
            if (!hitSurvivor(owner, e, beamDmg, "physical_projectile", id)) continue;
            ArenaStatuses.apply(owner, e, "armor_break", 22, 70, 1, "", 1, false, now);
            ArenaStatuses.apply(owner, e, "ignite", 22, 60, 1, "", 1, false, now);
        }
        s.trenches.add(new MoltenTrench(from, from.add(dir.scale(13.0)), beamDmg * 0.16, now + ticks(16), now + ticks(80)));
        // Shatter every Mirage Glass Obelisk swept by the Sun-Kiln Beam into a 360° Blinding Solar-Glass Nova!
        for (var it = s.obelisks.iterator(); it.hasNext();) {
            GlassObelisk ob = it.next();
            if (ob.until <= now) { it.remove(); continue; }
            if (EngineV2SpatialAnchors.pointSegmentDistSqr(ob.pos, from, from.add(dir.scale(13.0))) <= 2.4 * 2.4) {
                EngineV2VisualEvents.end(owner, "parched_obelisk", ob.pos);
                EngineV2VisualEvents.area(owner, "parched_glass_nova", ob.pos, 4.2, 18);
                CombatSounds.skillById(owner, id, "hit", ob.pos);
                for (LivingEntity e : enemiesInRadius(owner, ob.pos, 4.2)) {
                    if (!hitSurvivor(owner, e, beamDmg * 0.62, "magic", id)) continue;
                    ArenaStatuses.apply(owner, e, "blind", 0, 22, 1, "", 1, false, now);
                }
                it.remove();
            }
        }
    }

    // ---- Illusioner R: 「万镜终幕」 Hall of Mirrors (#26 Solo Carry Redesign) ----
    enum MirrorAction { SUMMON, SWAP, EXPIRED }

    /** ArenaSkills commits before dispatch. Only the paid R1 opens a new recast window. */
    static MirrorAction mirrorAction(SkillLifecycle.Recast afterCommit, boolean liveClones) {
        if (liveClones) return MirrorAction.SWAP;
        return afterCommit == null ? MirrorAction.EXPIRED : MirrorAction.SUMMON;
    }

    private static void castIllusionerHallOfMirrors(ServerPlayer owner, Vec3 from, Vec3 center, Vec3 dir, double amount,
                                                    long now, SkillLifecycle.Recast afterCommit) {
        State s = state(owner, now);
        s.clones.removeIf(c -> c.until <= now);
        MirrorAction action = mirrorAction(afterCommit, !s.clones.isEmpty());
        if (action == MirrorAction.EXPIRED) return;
        if (action == MirrorAction.SWAP) {
            // R2 Recast: Swap positions with the Mirror Clone nearest the cursor!
            Vec3 pick = center != null ? center : from.add(dir.scale(5.0));
            MirrorClone chosen = s.clones.stream()
                    .min(Comparator.comparingDouble(c -> c.pos.distanceToSqr(pick))).orElse(s.clones.get(0));
            Vec3 oldPos = owner.position();
            Vec3 dest = findFloorSpot(owner, chosen.pos, oldPos);
            if (ServerMotion.canPlace(owner, dest)) {
                ServerMotion.commitWallBlink(owner, dest, ArenaServer.inputSequence(owner));
                chosen.pos = oldPos;
                SixHeroVisualEvents.beam(owner, "mirror_hop", oldPos, dest, 10);
                SixHeroVisualEvents.area(owner, "box_burst", dest, 2.2, 12);
                CombatSounds.skillById(owner, BOX, "impact", dest);
            }
            return;
        }
        // R1 Cast: Brief 0.25s untargetable + 0.85s Blindness wave + 3 shimmering Mirror Clones around cursor firing converging Prism Spears!
        ArenaStatuses.apply(owner, owner, "invulnerable", 0, 5, 1, "", 1, false, now);
        Vec3 hub = center != null ? EngineV2Mechanics.clampReach(from, center, 7.5) : from.add(dir.scale(5.5));
        hub = findFloorSpot(owner, hub, from);
        SixHeroVisualEvents.area(owner, "box_burst", from, 3.8, 12);
        for (LivingEntity enemy : enemiesInRadius(owner, from, 3.8)) {
            ArenaStatuses.apply(owner, enemy, "blind", 0, 17, 1, "", 1, false, now);
        }
        long cloneUntil = now + ticks(90);
        for (int i = 0; i < 3; i++) {
            double ang = i * (Math.PI * 2.0 / 3.0) + Math.atan2(dir.z, dir.x);
            Vec3 cPos = findFloorSpot(owner, hub.add(Math.cos(ang) * 3.2, 0, Math.sin(ang) * 3.2), hub);
            MirrorClone clone = new MirrorClone(cPos, cloneUntil);
            clone.nextRefresh = now + ticks(30);
            s.clones.add(clone);
            EngineV2VisualEvents.area(owner, "illusioner_mirror_clone", cPos, 0.9, 44);
            SixHeroVisualEvents.beam(owner, "prism_cast", cPos.add(0, 1.1, 0), hub.add(0, 0.9, 0), 10);
        }
        CombatSounds.skillById(owner, BOX, "impact", hub);
        for (LivingEntity victim : enemiesInRadius(owner, hub, 3.6)) {
            if (ArenaServer.damage(owner, victim, amount, "magic_area", false, BOX, false, hub) && live(victim)) {
                insert(owner, victim, 2, now);
            }
        }
    }

    private static void mirrorClonesFire(ServerPlayer owner, State s, LivingEntity target, Vec3 fallbackPoint, double dmg, long now) {
        s.clones.removeIf(c -> c.until <= now);
        if (s.clones.isEmpty()) return;
        for (MirrorClone c : s.clones) {
            LivingEntity victim = (target != null && live(target)) ? target : EngineV2Mechanics.nearestEnemy(owner, c.pos, 9.5);
            Vec3 aimAt = victim != null ? victim.getBoundingBox().getCenter() : fallbackPoint;
            SixHeroVisualEvents.beam(owner, "prism_cast", c.pos.add(0, 1.1, 0), aimAt, 8);
            if (victim != null && live(victim)) {
                if (ArenaServer.riderDamage(owner, victim, dmg, "physical_projectile", BOX) && live(victim)) {
                    insert(owner, victim, 1, now);
                }
            }
        }
    }

    private static void tap(ServerPlayer owner, LivingEntity target, long now) {
        State s = state(owner, now);
        addKilnHeat(owner, s, 16, now);
        // Vitrified Passive (>= 60 Kiln Heat): basic attacks shatter into a 3.6m molten-glass cone behind target!
        if (s.kilnHeat >= 60 && live(target)) {
            Vec3 dir = target.position().subtract(owner.position()).multiply(1, 0, 1);
            if (dir.lengthSqr() > 0.04) {
                dir = dir.normalize();
                Vec3 coneEnd = target.position().add(dir.scale(3.6));
                SixHeroVisualEvents.beam(owner, "ricochet", target.getBoundingBox().getCenter(), coneEnd.add(0, 0.7, 0), 8);
                CombatSounds.heroAt(owner, "passive_proc", target.position());
                double splash = ArenaServer.stat(owner, "attack_damage") * (0.36 + 0.02 * ArenaServer.level(owner));
                for (LivingEntity e : EngineV2Mechanics.enemiesOnLine(owner, target.position(), coneEnd, 1.65)) {
                    // The sweep begins at the primary victim's centre and would otherwise hit it again.
                    if (e == target || !ArenaServer.riderDamage(owner, e, splash, "magic", "solar_tap") || !live(e)) continue;
                    ArenaStatuses.apply(owner, e, "ignite", 12, 40, 1, "", 1, false, now);
                }
            }
        }
    }

    private static String strutLease(ServerPlayer owner) { return "mirage_strut:" + owner.getUUID(); }

    static void onHurt(ServerPlayer owner, long now) {
        if (!"parched".equals(ArenaServer.heroId(owner))) return;
        State s = state(owner, now);
        s.unhurtSince = now;
        if (s.renewStrutAt != 0) {
            // A hit ends only the out-of-combat lease. The 3.6-second active cast keeps its full timer.
            ArenaStatuses.releaseLease(owner, strutLease(owner), 0, now);
            s.renewStrutAt = 0;
        }
    }

    private static void tickStrut(ServerPlayer owner, ArenaSkills skills, State s, long now) {
        if (!skills.resourceSkillEnabled(STRUT)) {
            if (s.renewStrutAt != 0) onHurt(owner, now);
            return;
        }
        if (now - s.unhurtSince >= ticks(70) && now >= s.renewStrutAt) {
            ArenaStatuses.apply(owner, owner, PARCHED_STRUT, .22, 30, 1, strutLease(owner), 1, true, now);
            s.renewStrutAt = now + ticks(20);
        }
    }

    static void bindChannel(ServerPlayer owner, int serial) {
        State s = ACTIVE.get(owner);
        if (s != null && s.barrage != null) s.barrage.serial = serial;
    }
    static boolean channeling(ServerPlayer owner) { return channelStart(owner) >= 0; }
    static long channelStart(ServerPlayer owner) {
        State s = ACTIVE.get(owner);
        return s == null || s.barrage == null ? -1 : s.barrage.started;
    }
    static int channelDuration() { return ticks(56); }

    // The first volley follows the four-tick cue. Schedule from the start to avoid accumulating rounding error.
    static int waveAt(int index) { return ticks(4) + Math.round(ticks(51) * (index / (float) (WAVES - 1))); }

    private static void tickBarrage(ServerPlayer owner, State s, long now) {
        Barrage b = s.barrage;
        if (b == null) return;
        long elapsed = now - b.started;
        var input = owner.getLastClientInput();
        if (!ArenaStatuses.canChannel(owner, true) || owner.position().subtract(b.origin).horizontalDistanceSqr() > .04
                || input.forward() != input.backward() || input.left() != input.right()) {
            s.barrage = null;
            if (b.serial > 0) ArenaServer.cue(owner, BARRAGE, Wire.CUE_CANCEL, b.serial, owner.position(), Vec3.ZERO, 0, 0);
            CombatSounds.skillById(owner, BARRAGE, "end", owner.position());
            return;
        }
        while (b.fired < WAVES && elapsed >= waveAt(b.fired) && live(owner)) {
            ++b.fired;
            for (LivingEntity target : enemiesInRadius(owner, b.origin, b.reach + 2)) {
                if (!ArenaGeometry.inside(b.area, b.origin, b.origin, b.direction, target)) continue;
                if (ArenaServer.damage(owner, target, b.amount, "physical_projectile", false, BARRAGE, false, b.origin)
                        && live(target)) {
                    int count = b.hits.merge(target, 1, Integer::sum);
                    ArenaStatuses.apply(owner, target, "armor_break", 6 * Math.min(3, count), 50, 1, "", 1, false, now);
                }
            }
            SixHeroVisualEvents.beam(owner, "solar_wave", b.origin, b.origin.add(b.direction.scale(b.reach)), 8);
            CombatSounds.skillById(owner, BARRAGE, "loop", b.origin);
        }
        if (elapsed >= channelDuration()) {
            s.barrage = null;
            CombatSounds.skillById(owner, BARRAGE, "end", b.origin);
        }
    }

    static boolean guaranteedRicochet(boolean killed, float before, float maximum) {
        return killed || before < .35 * Math.max(1, maximum);
    }

    static boolean behind(Vec3 offset, Vec3 direction) {
        Vec3 flat = offset.multiply(1, 0, 1);
        return flat.horizontalDistanceSqr() > .0001 && flat.normalize().dot(direction) >= .42;
    }

    private static void ricochet(ServerPlayer owner, Shot shot, LivingEntity first, Vec3 point,
                                 boolean critical, long now) {
        LivingEntity next = enemiesInRadius(owner, point, shot.bounce).stream()
                .filter(c -> c != first && behind(c.position().subtract(point), shot.direction))
                .min(Comparator.<LivingEntity, Boolean>comparing(c -> !(c instanceof ServerPlayer))
                        .thenComparingDouble(c -> distanceSqr(owner, point, c.position())))
                .orElse(null);
        if (next == null) return;
        Vec3 destination = next.position();
        SixHeroVisualEvents.beam(owner, "ricochet", point, destination, 10);
        if (ArenaServer.damage(owner, next, shot.amount * (critical ? 1.65 : 1),
                critical ? "physical_critical_fixed_projectile" : "physical_projectile", false, shot.id, false, point)) {
            if (critical && live(next)) ArenaStatuses.apply(owner, next, "ignite", 16, 50, 1, "", 1, false, now);
            CombatSounds.skillById(owner, shot.id, "impact", destination);
        }
    }

    // Sweep exactly this tick's travel, so an enemy can still sidestep and an ally never blocks the projectile.
    private static boolean finishedShot(ServerPlayer owner, Shot shot, long now) {
        double progress = Math.clamp((now - shot.started) / (double) ticks(shot.duration), 0, 1);
        Vec3 end = shot.from.add(shot.direction.scale(shot.reach * progress));
        double length = end.distanceTo(shot.point);
        if (length <= 1e-6) return false;
        for (LivingEntity victim : allEnemiesOnLine(owner, shot.point, shot.direction, length, shot.prism ? .45 : .475)) {
            if (!shot.hit.add(victim.getId())) continue;
            // A kill may clear the victim's statuses and move the body to the fountain inside damage().
            Vec3 point = victim.position();
            float hp = victim.getHealth(), max = victim.getMaxHealth();
            int blades = shot.prism ? ArenaStatuses.stacksFrom(owner, victim, ILLUSION_SPEAR) : 0;
            boolean landed = ArenaServer.damage(owner, victim, shot.amount, "physical_projectile", false, shot.id,
                    false, shot.from);
            if (!landed || !live(owner)) return true;
            CombatSounds.skillById(owner, shot.id, "impact", point);
            if (!shot.prism) {
                ricochet(owner, shot, victim, point, guaranteedRicochet(!live(victim), hp, max), now);
                return true;
            }
            if (shot.lastPierce != null) SixHeroVisualEvents.beam(owner, "prism_transfer", shot.lastPierce, point, 10);
            if (live(victim)) {
                insert(owner, victim, shot.carry, now);
                return true;
            }
            shot.carry = bladeCount(shot.carry, blades);
            shot.lastPierce = point;
        }
        shot.point = end;
        return progress >= 1;
    }

    static int bladeCount(int active, int additional) { return Math.min(MAX_BLADES, active + additional); }

    private static void insert(ServerPlayer owner, LivingEntity victim, int count, long now) {
        int total = bladeCount(ArenaStatuses.stacksFrom(owner, victim, ILLUSION_SPEAR), count);
        // One lease per caster refreshes all their blades. Another illusioner's E cannot steal those stacks.
        ArenaStatuses.apply(owner, victim, ILLUSION_SPEAR, 0, 90, total,
                "prism:" + owner.getUUID(), 1, false, now);
    }

    static double rendDamage(double base, int blades, double ad) {
        return blades <= 0 ? 0 : base + (Math.min(MAX_BLADES, blades) - 1) * (13 + .24 * ad);
    }

    static double rendRefund(JsonObject skill, boolean freeResource) {
        return freeResource ? 0 : Math.max(0, num(skill, "cost", 0));
    }

    private static void rend(ArenaSkills skills, ServerPlayer owner, String id, double radius, double amount, long now) {
        double ad = ArenaServer.stat(owner, "attack_damage");
        boolean killed = false;
        for (LivingEntity victim : enemiesInRadius(owner, owner.position(), radius)) {
            if (!live(owner)) return;
            int count = ArenaStatuses.stacksFrom(owner, victim, ILLUSION_SPEAR);
            if (count == 0 || !ArenaStatuses.consumeStacksFrom(owner, victim, ILLUSION_SPEAR, count)) continue;
            Vec3 at = victim.position();
            SixHeroVisualEvents.area(owner, "phantom_rend", at, 1.25, 12);
            if (!ArenaServer.damage(owner, victim, rendDamage(amount, count, ad), "physical", false, id)) continue;
            CombatSounds.skillById(owner, id, "impact", at);
            if (!live(victim)) killed = true;
            else ArenaStatuses.apply(owner, victim, "slow", .35, 32, 1, "", 1, false, now);
        }
        if (killed && live(owner)) {
            skills.refundCooldown(id, 1, now);
            JsonObject skill = obj(obj(ArenaServer.definition(owner), "skills"), id);
            ArenaServer.resource(owner, rendRefund(skill, OpTraining.freeResource(owner)));
        }
    }

    static void onBasicRelease(ServerPlayer owner, Vec3 attackDir, long now) {
        if ("illusioner".equals(ArenaServer.heroId(owner))) hop(owner);
    }

    static Vec3 movement(int forward, int left, float yaw) {
        return new Vec3(left, 0, forward).yRot((float) Math.toRadians(-yaw)).normalize();
    }

    private static float movementYaw(ServerPlayer owner) {
        if (!ArenaServer.active(owner)) return owner.getYRot();
        var room = MatchRooms.arena(owner);
        return HeroInput.overheadYaw(room != null, room == null ? 0 : room.viewAngle(owner));
    }

    private static void hop(ServerPlayer owner) {
        if (!live(owner) || !ArenaStatuses.canDash(owner) || ServerMotion.active(owner)
                || MatchRooms.paused(owner) || ArenaStatuses.has(owner, "break_passive")) return;
        var keys = owner.getLastClientInput();
        int forward = Boolean.compare(keys.forward(), keys.backward());
        int left = Boolean.compare(keys.left(), keys.right());
        Vec3 dir = owner instanceof MatchBot bot ? bot.hopDirection() : movement(forward, left, movementYaw(owner));
        if (dir.horizontalDistanceSqr() < .1) return;
        Vec3 from = owner.position();
        boolean moved = MatchRooms.arena(owner) != null
                ? ServerMotion.arenaDash(owner, dir, 1.85, 5, .14f, null)
                : ServerMotion.travel(owner, dir, 1.85, 5, .14f) != null;
        if (moved) {
            SixHeroVisualEvents.beam(owner, "mirror_hop", from, from.add(dir), 8);
            CombatSounds.heroAt(owner, "passive_proc", from);
        }
    }

    static void vision(ServerPlayer owner, MatchSightField field) {
        State s = ACTIVE.get(owner);
        if (s != null) for (Patrol p : s.patrols) field.add(p.point, 3, true);
    }

    private static boolean finishedPatrol(ServerPlayer owner, Patrol p, long now) {
        double progress = Math.clamp((now - p.started) / (double) ticks(PATROL_TICKS), 0, 1);
        Vec3 end = p.origin.add(p.direction.scale(14 * progress));
        double distance = p.point.distanceTo(end);
        if (distance <= 1e-6) return false;
        for (LivingEntity target : allEnemiesOnLine(owner, p.point, p.direction, distance, 1.2)) {
            if (!p.hit.add(target.getId())) continue;
            ArenaStatuses.breakConceal(target);
            ArenaStatuses.apply(owner, target, RevealMark.KEY, 0, 17, 1, "", 1, false, now);
            if (!ArenaServer.damage(owner, target, p.amount, "magic", false, SENTINEL)) continue;
            if (live(target)) ArenaStatuses.apply(owner, target, "blind", 0, 17, 1, "", 1, false, now);
        }
        p.point = end;
        return progress >= 1;
    }


    static ServerPlayer boxAlly(ServerPlayer owner) {
        return owner.level().getEntitiesOfClass(ServerPlayer.class,
                        ArenaGeometry.searchBox(owner, owner.position(), owner.position(), 10),
                        p -> ally(owner, p) && ArenaGeometry.centerInRange(owner, p, 10, false)
                                && !p.isPassenger() && !boxed(p))
                .stream().min(Comparator.comparingDouble(p -> p.getHealth() / Math.max(1, p.getMaxHealth())))
                .orElse(null);
    }

    private static final Map<ServerPlayer, Box> HELD = new IdentityHashMap<>();

    static boolean boxed(LivingEntity target) { return HELD.containsKey(target); }

    private static void release(Box box) {
        if (box.ally != null && HELD.remove(box.ally, box) && live(box.ally))
            ArenaStatuses.refreshControl(box.ally);
    }

    private static void carry(ServerPlayer owner, Box box) {
        Vec3 at = owner.position();
        if (box.ally.distanceToSqr(at) > .09 && ServerMotion.canPlace(box.ally, at)) {
            ServerMotion.commitCarried(box.ally, at, Vec3.ZERO);
            ServerControl.reanchor(box.ally);
        }
    }

    private static void startBox(ServerPlayer owner, Vec3 dir, double amount, long now) {
        State s = state(owner, now);
        ServerPlayer partner = boxAlly(owner);
        Box box = new Box(partner, dir, amount, now);
        s.boxes.add(box);
        if (partner != null) {
            bond(s, partner);
            HELD.put(partner, box);
            ServerMotion.cancel(partner);
            ArenaStatuses.cleanse(partner, "debuff");
            ArenaStatuses.remove(partner, "suppression");
            ArenaStatuses.apply(owner, partner, "invulnerable", 0, 34, 1, "", 1, false, now);
            ArenaStatuses.refreshControl(partner);
            carry(owner, box);
        } else launchBox(owner, box);
    }

    private static void launchBox(ServerPlayer owner, Box box) {
        release(box);
        Vec3 from = owner.position();
        Vec3 aim = from.add(box.direction.scale(6.5));
        // Resolve a safe landing in this map first. The blast follows the actual passenger, not a point in rock.
        if (box.ally != null) {
            Vec3 landing = ServerMotion.landingPoint(box.ally, aim, .95f);
            if (landing == null || !ServerMotion.wallFlight(box.ally, landing, BOX_FLIGHT, .95f, 0, null)) {
                landing = ServerMotion.travel(box.ally, box.direction, 6.5, BOX_FLIGHT, .75f);
            }
            box.land = landing == null ? box.ally.position() : landing;
        } else {
            box.land = findFloorSpot(owner, aim, aim);
        }
        SixHeroVisualEvents.beam(owner, "box_throw", from, box.land, BOX_FLIGHT);
    }

    private static boolean finishedBox(ServerPlayer owner, Box box, long now) {
        if (box.ally != null && !ally(owner, box.ally)) {
            release(box);
            box.ally = null;
        }
        if (now < box.launch) {
            if (box.ally != null) carry(owner, box);
            return false;
        }
        if (box.land == null) launchBox(owner, box);
        if (now < box.launch + ticks(BOX_FLIGHT)) return false;
        Vec3 land = box.ally != null && box.ally.distanceToSqr(box.land) > 1 ? box.ally.position() : box.land;
        SixHeroVisualEvents.area(owner, "box_burst", land, 3.6, 14);
        CombatSounds.skillById(owner, BOX, "impact", land);
        for (LivingEntity victim : enemiesInRadius(owner, land, 3.6)) {
            if (ArenaServer.damage(owner, victim, box.amount, "magic_area", false, BOX, false, land) && live(victim))
                ArenaStatuses.apply(owner, victim, "airborne", 0, 22, 1, "", 1, false, now);
        }
        return true;
    }

    /** Either partner can open the 2.5 s window. A second hit by the same actor only refreshes it. */
    static final class Resonance {
        private boolean primed, byOwner;
        private long until, ready;

        boolean strike(boolean caster, long now) {
            if (now < ready) return false;
            if (primed && byOwner != caster && now < until) {
                primed = false;
                ready = now + ticks(120);
                return true;
            }
            primed = true;
            byOwner = caster;
            until = now + ticks(50);
            return false;
        }

        boolean expired(long now) { return now >= until && now >= ready; }
        void unprime() { primed = false; }
    }

    private static void bond(State s, ServerPlayer partner) {
        if (s.partner == partner) return;
        s.partner = partner;
        // Rebinding cannot detonate the previous partner's attack or reset a victim's cooldown.
        s.marks.values().forEach(Resonance::unprime);
    }

    private static void pact(ServerPlayer owner, State s, ServerPlayer source, LivingEntity target, long now) {
        if (!live(owner) || !ally(owner, s.partner) || !live(target) || ArenaStatuses.has(owner, "break_passive")
                || !ArenaFields.recipient(owner, target, "enemy")) return;
        if (!s.marks.computeIfAbsent(target, ignored -> new Resonance()).strike(source == owner, now)) return;
        double amount = target.getMaxHealth() * .055;
        if (!(target instanceof ServerPlayer)) amount = Math.min(amount, 150);
        Vec3 point = target.position();
        if (ArenaServer.riderDamage(owner, target, amount, "magic", "martial_poise")) {
            SixHeroVisualEvents.beam(owner, "prism_transfer", source.position(), point, 9);
            CombatSounds.heroAt(owner, "passive_proc", point);
        }
    }

    static void onDamageDealt(ServerPlayer source, LivingEntity target, double healthDealt, String kind,
                              boolean basic, String skill) {
        if (healthDealt <= 0 || !live(source) || MatchRooms.paused(source) || MatchUnits.building(target)) return;
        long now = ArenaServer.now(source);
        if (basic && !ArenaStatuses.has(source, "break_passive")) {
            if ("parched".equals(ArenaServer.heroId(source))) tap(source, target, now);
            if ("illusioner".equals(ArenaServer.heroId(source)) && live(target)) {
                insert(source, target, 1, now);
                State is = ACTIVE.get(source);
                if (is != null && !is.clones.isEmpty()) {
                    mirrorClonesFire(source, is, target, target.getBoundingBox().getCenter(),
                            ArenaServer.stat(source, "attack_damage") * 0.35, now);
                }
            }
        }
        if (!live(target) || ACTIVE.isEmpty()) return;
        // A pact detonation may synchronously down a hero and remove their state.
        for (ServerPlayer owner : List.copyOf(ACTIVE.keySet())) {
            State s = ACTIVE.get(owner);
            if (s != null && s.partner != null && (owner == source || s.partner == source))
                pact(owner, s, source, target, now);
        }
    }

    static void tickPlayer(ServerPlayer owner, ArenaSkills skills, long now) {
        if (MatchRooms.paused(owner)) return;
        if (!live(owner)) {
            if (ACTIVE.containsKey(owner)) clearPlayer(owner);
            return;
        }
        State s = state(owner, now);
        if ("parched".equals(ArenaServer.heroId(owner))) {
            tickStrut(owner, skills, s, now);
            tickBarrage(owner, s, now);
            // Decay Kiln Heat OOC + vent Heat near own Mirage Glass Obelisks for MS/AS surge!
            if (s.kilnHeat > 0 && now >= s.nextHeatDecay) {
                s.kilnHeat = Math.max(0, s.kilnHeat - 10);
                s.nextHeatDecay = now + ticks(16);
            }
            for (var it = s.obelisks.iterator(); it.hasNext();) {
                GlassObelisk ob = it.next();
                if (ob.until <= now) {
                    EngineV2VisualEvents.end(owner, "parched_obelisk", ob.pos);
                    it.remove();
                    continue;
                }
                if (now >= ob.nextRefresh) {
                    ob.nextRefresh = now + ticks(30);
                    EngineV2VisualEvents.area(owner, "parched_obelisk", ob.pos, 1.6, 40);
                }
                if (owner.position().subtract(ob.pos).horizontalDistanceSqr() <= 3.2 * 3.2 && s.kilnHeat >= 20) {
                    s.kilnHeat = Math.max(0, s.kilnHeat - 20);
                    ArenaStatuses.apply(owner, owner, PARCHED_STRUT, .26, 40, 1, "", 1, false, now);
                    ArenaStatuses.apply(owner, owner, "parched_as_v20", .35, 40, 1, "", 1, false, now);
                }
            }
            for (var it = s.trenches.iterator(); it.hasNext();) {
                MoltenTrench tr = it.next();
                if (tr.until <= now) { it.remove(); continue; }
                if (now >= tr.nextTick) {
                    tr.nextTick = now + ticks(16);
                    for (LivingEntity e : EngineV2Mechanics.enemiesOnLine(owner, tr.start, tr.end, 1.55)) {
                        if (!hitSurvivor(owner, e, tr.tickDmg, "magic_area_periodic", BARRAGE)) continue;
                        ArenaStatuses.apply(owner, e, "slow", 0.30, 20, 1, "", 1, false, now);
                    }
                }
            }
        } else {
            if (s.partner != null && !ally(owner, s.partner)) bond(s, null);
            if (s.partner == null && now >= s.seekAt) {
                bond(s, boxAlly(owner));
                s.seekAt = now + ticks(10);
            }
            s.marks.entrySet().removeIf(entry -> !live(entry.getKey()) || entry.getValue().expired(now));
            s.patrols.removeIf(p -> finishedPatrol(owner, p, now));
            s.boxes.removeIf(b -> finishedBox(owner, b, now));
            for (var it = s.clones.iterator(); it.hasNext();) {
                MirrorClone c = it.next();
                if (c.until <= now) {
                    EngineV2VisualEvents.end(owner, "illusioner_mirror_clone", c.pos);
                    it.remove();
                } else if (now >= c.nextRefresh) {
                    c.nextRefresh = now + ticks(30);
                    EngineV2VisualEvents.area(owner, "illusioner_mirror_clone", c.pos, 0.9, 40);
                }
            }
        }
        s.shots.removeIf(shot -> {
            if (!finishedShot(owner, shot, now)) return false;
            if (now - shot.started < ticks(shot.duration)) shot.present(owner, 0);
            return true;
        });
    }

    static void onEntityDeath(LivingEntity dead, DamageSource source) {
        if (dead instanceof ServerPlayer p) clearPlayer(p);
        else forget(dead);
    }

    private static void forget(LivingEntity dead) {
        for (State s : ACTIVE.values()) {
            if (s.lastTap == dead) s.lastTap = null;
            if (s.partner == dead) bond(s, null);
            s.marks.remove(dead);
            if (s.barrage != null) s.barrage.hits.remove(dead);
            for (Box b : s.boxes) if (b.ally == dead) {
                release(b);
                b.ally = null;
            }
        }
    }

    static void clearPlayer(ServerPlayer owner) {
        State s = ACTIVE.remove(owner);
        if (s != null) {
            s.boxes.forEach(SunPrismRework::release);
            if (s.renewStrutAt != 0 && live(owner)) ArenaStatuses.releaseLease(owner, strutLease(owner), 0, ArenaServer.now(owner));
        }
        forget(owner);
    }

    static void reset() {
        HELD.clear();
        ACTIVE.clear();
    }
}
