package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** v2.0 procedural 3D physical & shader VFX for Roster Pages 4 & 5 (Slime through Zombified Piglin). */
final class Page4HeroVisuals {
    private static final Map<Long, Set<Integer>> PURSUE_TARGETS = new LinkedHashMap<>();
    private static ClientLevel pursueWorld;
    private record SnareLaunch(Vec3 abdomenPos, double lastElapsed) {}
    private static final Map<Long, SnareLaunch> SNARE_LAUNCH = new LinkedHashMap<>();
    private static ClientLevel snareWorld;
    private static final Map<Integer, Long> WRIST_SHACKLED_UNTIL_NANOS = new LinkedHashMap<>();
    private static ClientLevel wristWorld;
    private Page4HeroVisuals() {}

    /** Marks {@code targetId} as wrist-shackled by Zombified Piglin's E ({@code drag}) for {@code durationMs}. */
    static void markWristShackled(int targetId, double durationMs) {
        if (targetId < 0 || durationMs <= 0.0) return;
        ClientLevel cur = Minecraft.getInstance().level;
        if (cur != wristWorld) {
            WRIST_SHACKLED_UNTIL_NANOS.clear();
            wristWorld = cur;
        }
        long until = GpuSkillFx.visualTimeNanos() + (long) (durationMs * 1_000_000.0);
        Long prev = WRIST_SHACKLED_UNTIL_NANOS.get(targetId);
        if (prev == null || until > prev + 120_000_000L) {
            WRIST_SHACKLED_UNTIL_NANOS.put(targetId, until);
            ActorAnimatorStore.setBoundHands(targetId, durationMs);
        }
        if (WRIST_SHACKLED_UNTIL_NANOS.size() > 128) {
            WRIST_SHACKLED_UNTIL_NANOS.remove(WRIST_SHACKLED_UNTIL_NANOS.keySet().iterator().next());
        }
    }

    /** Returns true while {@code actorId}'s wrists are bound by Zombified Piglin's molten gold chain (suppresses foot rings). */
    static boolean isWristShackled(int actorId) {
        ClientLevel cur = Minecraft.getInstance().level;
        if (cur != wristWorld) {
            WRIST_SHACKLED_UNTIL_NANOS.clear();
            wristWorld = cur;
            return false;
        }
        Long until = WRIST_SHACKLED_UNTIL_NANOS.get(actorId);
        if (until == null) return false;
        if (GpuSkillFx.visualTimeNanos() >= until) {
            WRIST_SHACKLED_UNTIL_NANOS.remove(actorId);
            return false;
        }
        return true;
    }

    /** Resolves the bound-wrists world anchor in front of {@code targetEntity}'s chest (never at their feet!). */
    static Vec3 boundWristsAnchor(Entity targetEntity, float partial) {
        if (targetEntity == null) return null;
        Vec3 lh = RigSocketRegistry.position(targetEntity.getId(), RigSocketRegistry.LEFT_HAND, partial);
        Vec3 rh = RigSocketRegistry.position(targetEntity.getId(), RigSocketRegistry.RIGHT_HAND, partial);
        if (lh != null && rh != null && lh.distanceToSqr(rh) < 0.75 * 0.75) {
            return lh.lerp(rh, 0.5);
        }
        Vec3 look = targetEntity.getViewVector(partial);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        Vec3 fwd = flat.lengthSqr() > 1.0e-5 ? flat.normalize() : new Vec3(0, 0, 1);
        return targetEntity.getPosition(partial).add(fwd.scale(0.42)).add(0, Math.max(0.75, targetEntity.getBbHeight() * 0.62), 0);
    }

    /** Renders glowing figure-8 molten-gold wrist shackles on all active {@code drag}-bound targets. */
    static void renderWristShackles(GpuSkillFx.Geometry g, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || WRIST_SHACKLED_UNTIL_NANOS.isEmpty()) return;
        if (level != wristWorld) {
            WRIST_SHACKLED_UNTIL_NANOS.clear();
            wristWorld = level;
            return;
        }
        long now = GpuSkillFx.visualTimeNanos();
        var it = WRIST_SHACKLED_UNTIL_NANOS.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            long leftNanos = entry.getValue() - now;
            if (leftNanos <= 0L) {
                it.remove();
                continue;
            }
            Entity target = level.getEntity(entry.getKey());
            if (!(target instanceof LivingEntity living) || !living.isAlive()) {
                it.remove();
                continue;
            }
            if (!CombatVisibility.entity(Minecraft.getInstance(), living)) continue;
            Vec3 wrists = boundWristsAnchor(living, partial);
            if (wrists == null) continue;
            double fade = Math.min(1.0, leftNanos / 220_000_000.0);
            Vec3 look = living.getViewVector(partial);
            Vec3 flat = new Vec3(look.x, 0, look.z);
            Vec3 fwd = flat.lengthSqr() > 1.0e-5 ? flat.normalize() : new Vec3(0, 0, 1);
            Vec3 side = rightOf(fwd);
            // Twin figure-8 molten-gold wrist cuffs + taut golden binding links around both wrists!
            for (int s : new int[]{-1, 1}) {
                Vec3 cuffCenter = wrists.add(side.scale(s * 0.11));
                shockRing(g, cuffCenter, 0.14, 0.045, 0xFFF0B4, 0xF5B82E, fade * 0.95, 14);
                shockRing(g, cuffCenter.add(0, -0.04, 0), 0.13, 0.035, 0xB88A2C, 0xD92B38, fade * 0.85, 12);
            }
            g.line(wrists.subtract(side.scale(0.18)), wrists.add(side.scale(0.18)), 0.048, tint(0xFFE698, fade * 0.96));
            g.line(wrists.subtract(side.scale(0.16)).add(0, 0.03, 0), wrists.add(side.scale(0.16)).subtract(0, 0.03, 0),
                    0.032, tint(0xD92B38, fade * 0.88));
        }
    }

    /** Resolves a live world-space skeletal socket position with a clean fallback when off-screen or null. */
    private static Vec3 rigSocket(Entity actor, String socketName, float partial, Vec3 fallback) {
        if (actor == null) return fallback;
        Vec3 pos = RigSocketRegistry.position(actor.getId(), socketName, partial);
        return pos != null ? pos : fallback;
    }

    static boolean handles(String hero) {
        return switch (hero) {
            case "slime", "spider", "spider_jockey", "stray", "warden",
                 "wither", "wither_skeleton", "zombie", "zombified_piglin" -> true;
            default -> false;
        };
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, int targetId, int serial, float partial) {
        if (!handles(hero) || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 side = rightOf(fwd);
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        double originH = (phase == Wire.CUE_IMPACT || anchor.equals("ground") || anchor.equals("lock"))
                ? 0 : ClientRoster.number(area, "originHeight", 0);
        double floorY = region != null ? at.y - originH
                : (actor != null && !anchor.equals("ground") && !anchor.equals("lock") && phase != Wire.CUE_IMPACT
                        ? Math.min(at.y, actor.getPosition(partial).y) : at.y - originH);
        Vec3 floor = new Vec3(at.x, floorY + 0.06, at.z);
        double a = Math.clamp(alpha, 0, 1);

        if (phase == Wire.CUE_IMPACT) {
            drawImpact(g, hero, skill, floor, actor, age, a, targetId, serial, partial);
            return;
        }
        switch (hero) {
            case "slime" -> drawSlime(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, serial, partial);
            case "spider" -> drawSpider(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, flags, targetId, serial, partial);
            case "spider_jockey" -> drawSpiderJockey(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, serial, partial);
            case "stray" -> drawStray(g, skill, area, phase, warning, floor, fwd, side, actor, region, age, progress, a, serial, partial);
            case "warden" -> drawWarden(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, targetId, serial, partial);
            case "wither" -> drawWither(g, skill, area, phase, warning, floor, fwd, side, actor, region, age, progress, a, serial, partial);
            case "wither_skeleton" -> drawWitherSkeleton(g, skill, area, phase, warning, floor, fwd, side, actor, region, age, progress, a, flags, targetId, serial, partial);
            case "zombie" -> drawZombie(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "zombified_piglin" -> drawZombifiedPiglin(g, skill, area, phase, warning, floor, fwd, side, actor, region, age, progress, a, flags, targetId, partial);
        }
    }

    private static void drawSlime(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress,
                                  double a, int serial, float partial) {
        int emerald = 0x48E844, bright = 0xB8FF9E, deep = 0x1A6E1E;
        int tealGel = 0x1CE88A, paleCyan = 0xC8FFE2, deepTeal = 0x0E5C42;
        switch (skill) {
            case "bank_shot" -> { // Skill 1 cast pop: persistent aura is rendered for full buff duration by drawSlimeBankShotAura
                double pop = Math.max(0.0, 1.0 - age / 6.0);
                if (pop > 0.02) {
                    Vec3 pos = actor != null ? actor.getPosition(partial) : floor;
                    double expand = easeOut(1.0 - pop);
                    shockRing(g, pos.add(0, 0.12, 0), 0.72 + 0.85 * expand, 0.14 * pop, bright, emerald, a * pop * 0.90, 22);
                    g.ring(pos.add(0, 0.56, 0), UP, 0.82 + 0.52 * expand, 0.08 * pop, tint(bright, a * pop * 0.78), 18);
                }
            }
            case "body_slam" -> { // Skill 2: Compress & leap (trail only in flight) -> gelatinous crater splash ONLY on landing!
                double r = ClientRoster.number(area, "radius", 2.4);
                boolean inFlight = warning || (phase == Wire.CUE_CAST && age < 8.5);
                if (inFlight) {
                    // Clean target-zone landing shadow/ripple ONLY (no premature splash!)
                    double p = warning ? unit(progress) : unit(age / 9.0);
                    shockRing(g, floor.add(0, 0.08, 0), r, 0.12, emerald, deep, a * 0.72, 24);
                    shockRing(g, floor.add(0, 0.10, 0), r * Math.max(0.18, 1.0 - p), 0.10, bright, emerald, a * 0.78, 20);
                    if (actor != null) {
                        long trailKey = ((long) actor.getId() << 32) ^ (serial & 0xffffffffL) ^ 0x511AE2L;
                        recordTrail(trailKey, actor.getPosition(partial).add(0, 0.45, 0), 0.28, bright, emerald, a * 0.78, 0.35);
                    }
                } else {
                    // Explosive gelatinous splash crown + 8 bouncing 3D gel droplets on landing
                    double t = unit(age / 7.5);
                    double expand = easeOut(Math.min(1.0, 0.30 + age / 3.8));
                    shockRing(g, floor.add(0, 0.12, 0), r * expand, 0.34 * (1.0 - 0.35 * t), bright, emerald, a * 0.94, 28);
                    // Angled splash wave fins around the crater rim
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI * 0.25 + 0.2;
                        Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        double arcH = 1.55 * Math.sin(t * Math.PI);
                        Vec3 p = floor.add(dir.scale(r * 0.88 * t)).add(0, 0.18 + arcH, 0);
                        slimeBall3D(g, p, 0.19 * (1.0 - 0.35 * t), 0.75 + 0.55 * Math.cos(t * Math.PI), ang, deep, emerald, bright, a * 0.92);
                    }
                }
            }
            case "springboard" -> { // Skill 3: Spit a 3D slime ball flying in parabola -> morphs into 3D domed springboard on landing!
                double r = ClientRoster.number(area, "radius", 1.1);
                if (warning) {
                    // Parabolic spat slime ball from caster to target ground
                    double p = unit(progress);
                    Vec3 start = actor != null ? actor.getPosition(partial).add(0, 0.72, 0) : floor.subtract(fwd.scale(4.5)).add(0, 0.72, 0);
                    Vec3 end = floor.add(0, 0.22, 0);
                    Vec3 ballPos = start.lerp(end, p).add(0, 2.15 * Math.sin(p * Math.PI), 0);
                    double squash = 0.82 + 0.34 * Math.sin(p * Math.PI);
                    slimeBall3D(g, ballPos, 0.34, squash, age * 0.55, deep, emerald, bright, a * 0.96);
                    long trailKey = (actor != null ? ((long) actor.getId() << 32) : 0L) ^ (serial & 0xffffffffL) ^ 0x511AE3L;
                    recordTrail(trailKey, ballPos, 0.20, bright, emerald, a * 0.75, 0.32);
                    // Minimal landing spot indicator on ground (NO springboard before ball lands!)
                    g.ring(floor.add(0, 0.06, 0), UP, r * (0.45 + 0.55 * p), 0.06, tint(emerald, a * 0.65), 18);
                } else {
                    // Distinct 3D domed elastic bounce-pad cushion with rising launch chevrons
                    slimeSpringboard3D(g, floor, r, age, deep, emerald, bright, a * 0.95);
                }
            }
            case "quiver" -> { // Skill 4: Massive 5-split super-gel slam (teal-emerald palette + 5 radial split streams!)
                double r = ClientRoster.number(area, "radius", 3.2);
                boolean inFlight = warning || (phase == Wire.CUE_CAST && age < 9.5);
                if (inFlight) {
                    double p = warning ? unit(progress) : unit(age / 10.0);
                    shockRing(g, floor.add(0, 0.08, 0), r, 0.16, tealGel, deepTeal, a * 0.76, 30);
                    // 5 outer fragment preview ticks around the main slam circle
                    for (int i = 0; i < 5; i++) {
                        double ang = i * Math.PI * 2.0 / 5.0;
                        Vec3 tip = floor.add(Math.cos(ang) * r * (0.55 + 0.45 * p), 0.12, Math.sin(ang) * r * (0.55 + 0.45 * p));
                        g.ring(tip, UP, 0.36, 0.05, tint(paleCyan, a * 0.72), 12);
                    }
                    if (actor != null) {
                        long trailKey = ((long) actor.getId() << 32) ^ (serial & 0xffffffffL) ^ 0x511AE4L;
                        recordTrail(trailKey, actor.getPosition(partial).add(0, 0.65, 0), 0.38, paleCyan, tealGel, a * 0.82, 0.40);
                    }
                } else {
                    // Massive 5-lobed split detonation ring + 5 thick radial gel split-jets
                    double t = unit(age / 8.0);
                    double expand = easeOut(Math.min(1.0, 0.25 + age / 4.0));
                    shockRing(g, floor.add(0, 0.14, 0), r * expand, 0.38 * (1.0 - 0.3 * t), paleCyan, tealGel, a * 0.95, 32);
                    shockRing(g, floor.add(0, 0.20, 0), r * 0.55 * expand, 0.22, bright, emerald, a * 0.82, 24);
                    for (int i = 0; i < 5; i++) {
                        double ang = i * Math.PI * 2.0 / 5.0;
                        Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 mid = floor.add(dir.scale(r * 0.45 * expand)).add(0, 0.65 * Math.sin(t * Math.PI) + 0.15, 0);
                        Vec3 outer = floor.add(dir.scale(r * 1.05 * expand)).add(0, 0.25, 0);
                        g.line(floor.add(0, 0.20, 0), mid, 0.18 * (1.0 - 0.4 * t), tint(tealGel, a * 0.88));
                        g.line(mid, outer, 0.12 * (1.0 - 0.4 * t), tint(paleCyan, a * 0.85));
                    }
                }
            }
            case "quiver_fragment" -> { // Skill 4 split chunks flying outward and slamming
                double r = ClientRoster.number(area, "radius", 1.7);
                if (phase == Wire.CUE_PROJECTILE || ClientRoster.string(area, "anchor", "").equals("projectile")) {
                    // Tumbling 3D split slime chunk in flight with dynamic trail
                    slimeBall3D(g, floor.add(0, 0.35, 0), 0.42, 0.85 + 0.30 * Math.sin(age * 0.9), age * 0.6, deepTeal, tealGel, paleCyan, a * 0.96);
                    long trailKey = (actor != null ? ((long) actor.getId() << 32) : 0L) ^ (serial & 0xffffffffL) ^ 0x511AE5L;
                    recordTrail(trailKey, floor.add(0, 0.35, 0), 0.22, paleCyan, tealGel, a * 0.78, 0.34);
                } else {
                    // Fragment landing splat
                    double t = unit(age / 6.0);
                    shockRing(g, floor.add(0, 0.12, 0), r * easeOut(Math.min(1.0, 0.35 + age / 3.0)), 0.24, paleCyan, tealGel, a * 0.92, 22);
                    for (int i = 0; i < 3; i++) {
                        double ang = i * Math.PI * 2.0 / 3.0 + serial * 0.7;
                        Vec3 p = floor.add(Math.cos(ang) * r * 0.65 * t, 0.18 + 0.95 * Math.sin(t * Math.PI), Math.sin(ang) * r * 0.65 * t);
                        slimeBall3D(g, p, 0.15, 0.85, ang, deepTeal, tealGel, paleCyan, a * 0.88);
                    }
                }
            }
        }
    }

    /** Continuous empowered elastic emerald gel aura + outer gel shell & orbiting slime droplets for bank_shot duration. */
    static void drawSlimeBankShotAura(GpuSkillFx.Geometry g, Entity actor, double age, double alpha, float partial) {
        if (actor == null || alpha < 0.01 || g.quads.size() >= g.limit) return;
        int emerald = 0x48E844, bright = 0xB8FF9E, deep = 0x1A6E1E;
        double a = Math.clamp(Math.min(1.0, alpha * 2.5) * Math.min(1.0, age / 1.5), 0.0, 1.0);
        if (a < 0.02) return;
        Vec3 feet = actor.getPosition(partial);
        Vec3 center = feet.add(0, 0.58, 0);
        double pulse = 1.0 + 0.08 * Math.sin(age * 0.45);
        double spin = age * 0.055;
        Vec3 f = new Vec3(Math.cos(spin), 0, Math.sin(spin));
        Vec3 r = new Vec3(-Math.sin(spin), 0, Math.cos(spin));
        // 1) Pulsing translucent elastic emerald gel-coated outer shell hugging Slime
        double hw = 0.68 * pulse;
        double hh = 0.56 / Math.sqrt(Math.max(0.5, pulse));
        Vec3 df = f.scale(hw), dr = r.scale(hw), du = UP.scale(hh);
        Vec3 p000 = center.subtract(df).subtract(dr).subtract(du);
        Vec3 p001 = center.subtract(df).subtract(dr).add(du);
        Vec3 p010 = center.subtract(df).add(dr).subtract(du);
        Vec3 p011 = center.subtract(df).add(dr).add(du);
        Vec3 p100 = center.add(df).subtract(dr).subtract(du);
        Vec3 p101 = center.add(df).subtract(dr).add(du);
        Vec3 p110 = center.add(df).add(dr).subtract(du);
        Vec3 p111 = center.add(df).add(dr).add(du);
        int shellTop = tint(bright, a * 0.24);
        int shellSide = tint(emerald, a * 0.20);
        g.surface(p001, p101, p111, p011, shellTop, 1);
        g.surface(p100, p110, p111, p101, shellSide, 1);
        g.surface(p010, p000, p001, p011, shellSide, 1);
        g.surface(p010, p011, p111, p110, shellSide, 1);
        g.surface(p100, p101, p001, p000, shellSide, 1);
        int edgeCol = tint(bright, a * 0.62);
        g.line(p001, p101, 0.022, edgeCol);
        g.line(p101, p111, 0.022, edgeCol);
        g.line(p111, p011, 0.022, edgeCol);
        g.line(p011, p001, 0.022, edgeCol);
        // 2) Elastic force-palm gel ripples around mid-body
        double ringPulse = 1.0 + 0.12 * Math.sin(age * 0.52);
        g.ring(center, UP, 0.88 * ringPulse, 0.065, tint(bright, a * 0.72), 20);
        Vec3 tiltAxis = new Vec3(Math.cos(spin * 2.0) * 0.45, 0.85, Math.sin(spin * 2.0) * 0.45).normalize();
        g.ring(center.add(0, 0.10, 0), tiltAxis, 0.78 * ringPulse, 0.048, tint(emerald, a * 0.68), 18);
        // 3) 4 glossy orbiting 3D slime gel droplets
        for (int i = 0; i < 4; i++) {
            double ang = age * 0.28 + i * Math.PI * 0.5;
            Vec3 orb = center.add(Math.cos(ang) * 0.96, Math.sin(age * 0.42 + i * 1.4) * 0.22, Math.sin(ang) * 0.96);
            slimeBall3D(g, orb, 0.13, 1.0 + 0.18 * Math.sin(age * 0.58 + i), ang, deep, emerald, bright, a * 0.88);
        }
    }

    private static void drawSpider(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                   Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress,
                                   double a, int flags, int targetId, int serial, float partial) {
        int crimson = 0xD8263C, dark = 0x1E0810, silk = 0xF5F6FA, pearl = 0xD4DCE6, chitin = 0x26222A, ruby = 0xFF566E;
        switch (skill) {
            case "pounce" -> { // Skill 1: Crouch windup -> airborne leap streak -> fang-slash burst ONLY on landing!
                double r = ClientRoster.number(area, "radius", 2.0);
                if (phase == Wire.CUE_WINDUP) {
                    // Subtle crouch-tension silk glints anchored to live GroundSocket — NO premature landing zone!
                    Vec3 feet = rigSocket(actor, RigSocketRegistry.GROUND, partial,
                            actor != null ? actor.getPosition(partial) : floor).add(0, 0.08, 0);
                    double p = unit(progress);
                    g.ring(feet, UP, 0.75 * (1.0 - 0.35 * p), 0.045, tint(crimson, a * 0.65), 14);
                    return;
                }
                boolean inFlight = warning || (phase == Wire.CUE_CAST && (flags & Wire.CUE_TERMINAL) == 0 && age < 5.5);
                if (inFlight) {
                    // Subtle shrinking landing shadow ring at destination (NO fangs, NO burst before landing!)
                    double p = warning ? unit(progress) : unit(age / 6.0);
                    g.ring(floor.add(0, 0.07, 0), UP, r, 0.06, tint(crimson, a * 0.50), 22);
                    g.ring(floor.add(0, 0.08, 0), UP, r * Math.max(0.20, 1.0 - p), 0.055, tint(silk, a * 0.58), 18);
                    // Dynamic motion streak attached to the leaping spider's CenterSocket
                    if (actor != null) {
                        long trailKey = ((long) actor.getId() << 32) ^ (serial & 0xffffffffL) ^ 0x591D01L;
                        Vec3 bodyPos = rigSocket(actor, RigSocketRegistry.CENTER, partial,
                                actor.getPosition(partial).add(0, 0.42, 0));
                        recordTrail(trailKey, bodyPos, 0.20, crimson, dark, a * 0.78, 0.32);
                    }
                } else {
                    // Actual landing delivery: twin predator fang-slashes + clawed radial landing impact!
                    double t = unit(age / 6.5);
                    double expand = easeOut(Math.min(1.0, 0.28 + age / 3.2));
                    Vec3 mid = floor.add(0, 0.72, 0);
                    slashRibbon(g, mid, fwd, side, r * 0.96 * expand, 0.44 * (1.0 - 0.3 * t), -1.15, 1.15, 0.34, crimson, silk, a * 0.95, 16);
                    slashRibbon(g, mid, fwd, side, r * 0.96 * expand, 0.44 * (1.0 - 0.3 * t), -1.15, 1.15, -0.34, crimson, silk, a * 0.95, 16);
                    shockRing(g, floor.add(0, 0.10, 0), r * expand, 0.18 * (1.0 - 0.4 * t), crimson, dark, a * 0.88, 24);
                    // Textured crimson predator claw-slash burst decal & impact billboard
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.SPIDER_POUNCE_CLAW,
                            floor.add(0, 0.08, 0), r * 0.95 * expand, age * 0.12,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * (1.0 - 0.45 * t) * 0.94), true);
                    TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.SPIDER_POUNCE_CLAW,
                            mid, r * 0.72 * expand, (float) (t * 0.35),
                            TexturedVfxRenderer.tint(0xFFFFFF, a * (1.0 - 0.55 * t) * 0.88), true);
                }
            }
            case "spool" -> { // Skill 2: Abdomen curls forward -> thin glistening silk strand anchored strictly to SpinneretSocket!
                Vec3 fallbackSpin = actor != null
                        ? actor.getPosition(partial).add(0, 0.52, 0).add(fwd.scale(phase == Wire.CUE_WINDUP ? 0.10 : 0.22))
                        : floor.subtract(fwd.scale(2.5)).add(0, 0.52, 0);
                Vec3 spinneret = rigSocket(actor, RigSocketRegistry.SPINNERET, partial, fallbackSpin);
                if (phase == Wire.CUE_WINDUP) {
                    // Pearlescent silk bead gathering at the curled spinneret + 3 fine tension filaments
                    double p = unit(progress);
                    crystal(g, spinneret, 0.08 + 0.07 * p, 0.12 + 0.08 * p, silk, a * 0.92, 1);
                    for (int i = -1; i <= 1; i++) {
                        Vec3 tip = spinneret.add(fwd.scale(0.32 + 0.28 * p)).add(side.scale(i * 0.16 * (1.0 - 0.4 * p))).add(0, 0.06 * i, 0);
                        g.line(spinneret, tip, 0.018, tint(pearl, a * 0.78));
                    }
                    return;
                }
                // Check if we have a live tethered entity to visualize the taut pull strand!
                Entity targetEnt = visibleTarget(targetId);
                if (targetId >= 0 && targetEnt == null) return;
                if (targetEnt != null) {
                    boolean allyPull = actor != null && actor.isAlliedTo(targetEnt);
                    int sheenCol = allyPull ? 0x9EFFCA : pearl;
                    Vec3 tChest = targetEnt.getPosition(partial).add(0, Math.min(1.0, targetEnt.getBbHeight() * 0.55), 0);
                    // Taut vibrating silk tether strand connecting spider spinneret to the pulled target
                    silkStrand3D(g, spinneret, tChest, 0.10, 0.028, 0.045, age, silk, sheenCol, a * 0.96, 12);
                    // Secondary tension fiber braided around main strand
                    silkStrand3D(g, spinneret.add(0, 0.04, 0), tChest.add(0, -0.04, 0), 0.14, 0.015, 0.06, age + 2.1, sheenCol, silk, a * 0.68, 10);
                    // Tightening silk wrap coils around the tethered target's torso
                    g.ring(tChest, UP, 0.42, 0.032, tint(silk, a * 0.88), 16);
                    g.ring(tChest.add(0, 0.14, 0), fwd.add(UP).normalize(), 0.44, 0.024, tint(sheenCol, a * 0.76), 14);
                    if (!allyPull && age < 6.0) {
                        double snapA = a * Math.max(0.0, 1.0 - age / 6.0);
                        TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.SPIDER_POUNCE_CLAW,
                                tChest, 0.85, (float) (age * 0.25),
                                TexturedVfxRenderer.tint(0xFFFFFF, snapA * 0.85), true);
                    }
                } else {
                    // Flying silk anchor droplet with continuous catenary silk strand attached back to the spider!
                    Vec3 head = floor.add(0, phase == Wire.CUE_PROJECTILE ? 0.12 : 0.85, 0);
                    double dist = spinneret.distanceTo(head);
                    double sag = Math.min(0.42, dist * 0.055);
                    silkStrand3D(g, spinneret, head, sag, 0.026, 0.03, age, silk, pearl, a * 0.95, Math.clamp((int) (dist * 2.2), 6, 16));
                    // Tiny pearlescent silk droplet / anchor knot at the leading tip (NO fire spear!)
                    crystal(g, head, 0.11, 0.15, silk, a * 0.96, 1);
                    g.ring(head, fwd, 0.18, 0.022, tint(pearl, a * 0.74), 12);
                    long trailKey = (actor != null ? ((long) actor.getId() << 32) : 0L) ^ (serial & 0xffffffffL) ^ 0x591D02L;
                    recordTrail(trailKey, head, 0.042, silk, pearl, a * 0.62, 0.28);
                }
            }
            case "molt" -> { // Skill 3: Owner/ally/spectator sees "移形换影" crimson swap streaks + pale exoskeleton ring; all see subtle chitin wisps!
                double t = unit(age / 7.5);
                var localPlayer = Minecraft.getInstance().player;
                boolean viewerSeesSwap = actor != null && localPlayer != null
                        && (actor == localPlayer || localPlayer.isSpectator() || actor.isAlliedTo(localPlayer));
                if (viewerSeesSwap && actor != null) {
                    Vec3 liveSpider = rigSocket(actor, RigSocketRegistry.CENTER, partial,
                            actor.getPosition(partial).add(0, 0.48, 0));
                    Vec3 liveDecoy = dev.mobarena.fullmod.client.ClientDecoys.latestDecoyPosition(actor.getUUID(), partial);
                    Vec3 shedOrigin = liveDecoy != null
                            ? liveDecoy.add(0, 0.48, 0)
                            : liveSpider.add(fwd.scale(2.8));
                    // 5 curved crimson-ruby "移形换影" speed streaks arcing between pale phantom husk and real Spider!
                    for (int s = -2; s <= 2 && g.quads.size() + 12 < g.limit; s++) {
                        Vec3 prev = shedOrigin.add(side.scale(s * 0.16)).add(0, Math.abs(s) * 0.05, 0);
                        int segs = 7;
                        for (int k = 1; k <= segs; k++) {
                            double u = k / (double) segs;
                            double arc = (0.34 + 0.08 * Math.abs(s)) * Math.sin(u * Math.PI);
                            Vec3 cur = shedOrigin.lerp(liveSpider, u)
                                    .add(side.scale(s * 0.18 * Math.sin(u * Math.PI)))
                                    .add(0, arc, 0);
                            double w = (s == 0 ? 0.062 : 0.038) * (1.0 - 0.35 * t);
                            int col = (s == 0) ? tint(ruby, a * (1.0 - 0.30 * t) * 0.98)
                                    : tint(crimson, a * (1.0 - 0.35 * t) * 0.90);
                            g.line(prev, cur, w, col);
                            prev = cur;
                        }
                    }
                    // Shimmering pale exoskeleton phantom aura around the decoy husk
                    g.ring(shedOrigin.add(0, -0.32, 0), UP, 0.72 + 0.25 * easeOut(t), 0.052 * (1.0 - 0.4 * t),
                            tint(0xEEFAFF, a * 0.92), 18);
                }
                // 8 pale-chitin & silk flakes tumbling outward from the shed decoy spot
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    double ang = i * Math.PI * 0.25 + 0.35;
                    double rad = 0.28 + 1.25 * easeOut(t);
                    double lift = 0.22 + 0.95 * Math.sin(t * Math.PI) * (0.7 + 0.3 * (i % 2));
                    Vec3 p = floor.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                    crystal(g, p, 0.11 * (1.0 - 0.35 * t), 0.16 * (1.0 - 0.35 * t), (i & 1) == 0 ? silk : pearl, a * (1.0 - 0.55 * t), 1);
                }
                g.ring(floor.add(0, 0.12 + 0.28 * t, 0), UP, 0.55 + 0.95 * easeOut(t), 0.07 * (1.0 - 0.5 * t), tint(pearl, a * 0.72), 18);
            }
            case "snare" -> { // Skill 4: Stage 1 flat white ground web -> Stage 2 delayed 3D red web shooting from live body/abdomen aligning 1:1 to white outer vertices!
                if (phase == Wire.CUE_CAST) return;
                double r = ClientRoster.number(area, "radius", 6.0);
                double elapsed = warning ? age : 11.0 + age;
                int n = 12;
                double baseAng = 0.18;
                Vec3[] outerV = new Vec3[n];
                for (int i = 0; i < n; i++) {
                    double ang = baseAng + i * Math.PI * 2.0 / n;
                    outerV[i] = floor.add(Math.cos(ang) * r, 0.08, Math.sin(ang) * r);
                }
                // Stage 1 (immediately on cast): erupt and lay down the white ground spiderweb flat at (C0, R)
                double whiteErupt = Math.clamp(elapsed / 2.2, 0.08, 1.0);
                Vec3 whiteCenter = floor.add(0, 0.06, 0);
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.SPIDER_WHITE_WEB_DECAL,
                        floor.add(0, 0.04, 0), r * 1.04 * whiteErupt, baseAng,
                        TexturedVfxRenderer.tint(0xFFFFFF, a * 0.88), false);
                for (int i = 0; i < n && g.quads.size() + 2 < g.limit; i++) {
                    Vec3 tip = whiteCenter.lerp(outerV[i], whiteErupt);
                    g.line(whiteCenter, tip, 0.032, tint(silk, a * 0.86));
                    if (whiteErupt > 0.90) {
                        Vec3 stake = floor.add(Math.cos(baseAng + i * Math.PI * 2.0 / n) * (r * 1.05), 0.02, Math.sin(baseAng + i * Math.PI * 2.0 / n) * (r * 1.05));
                        g.line(outerV[i], stake, 0.022, tint(pearl, a * 0.65));
                    }
                }
                double[] whiteFracs = {0.20, 0.38, 0.56, 0.78, 1.00};
                double whiteSpiralFrac = Math.clamp((whiteErupt - 0.15) / 0.85, 0.0, 1.0);
                for (int rIdx = 0; rIdx < whiteFracs.length; rIdx++) {
                    double f = whiteFracs[rIdx];
                    if (whiteSpiralFrac < (double) rIdx / whiteFracs.length) break;
                    double ringAlpha = a * 0.82 * Math.clamp(whiteSpiralFrac * whiteFracs.length - rIdx, 0.2, 1.0);
                    double width = 0.018 + 0.010 * f;
                    for (int i = 0; i < n && g.quads.size() + 2 < g.limit; i++) {
                        int next = (i + 1) % n;
                        Vec3 p0 = whiteCenter.lerp(outerV[i], f * whiteErupt);
                        Vec3 p1 = whiteCenter.lerp(outerV[next], f * whiteErupt);
                        Vec3 mid = p0.lerp(p1, 0.5);
                        Vec3 sag = whiteCenter.lerp(mid, 0.86);
                        g.line(p0, sag, width, tint(rIdx == whiteFracs.length - 1 ? pearl : silk, ringAlpha));
                        g.line(sag, p1, width, tint(rIdx == whiteFracs.length - 1 ? pearl : silk, ringAlpha));
                    }
                }

                // Stage 2 (after ~7 tick delay): shoot 3D red spiderweb from Spider/decoy's live body/abdomen onto exact outer vertices!
                if (elapsed >= 7.0) {
                    ClientLevel level = Minecraft.getInstance().level;
                    if (snareWorld != level) { SNARE_LAUNCH.clear(); snareWorld = level; }
                    long key = (((long) (actor != null ? actor.getId() : 0)) << 32) | (serial & 0xffffffffL);
                    Vec3 liveAbdomen = null;
                    if (actor != null && actor.isAlive()) {
                        Vec3 look = flatDir(actor.getViewVector(partial));
                        Vec3 fallbackSpin = actor.getPosition(partial).add(0, 0.62, 0).subtract(look.scale(0.30));
                        liveAbdomen = rigSocket(actor, RigSocketRegistry.SPINNERET, partial, fallbackSpin);
                    }
                    SnareLaunch existing = SNARE_LAUNCH.get(key);
                    if (existing == null || elapsed < existing.lastElapsed - 2.0) {
                        if (SNARE_LAUNCH.size() >= 64) SNARE_LAUNCH.remove(SNARE_LAUNCH.keySet().iterator().next());
                        Vec3 initPos = liveAbdomen != null ? liveAbdomen : floor.add(0, 0.65, 0);
                        existing = new SnareLaunch(initPos, elapsed);
                        SNARE_LAUNCH.put(key, existing);
                    } else if (elapsed <= 11.2 && liveAbdomen != null) {
                        existing = new SnareLaunch(liveAbdomen, elapsed);
                        SNARE_LAUNCH.put(key, existing);
                    } else {
                        existing = new SnareLaunch(existing.abdomenPos, elapsed);
                        SNARE_LAUNCH.put(key, existing);
                    }
                    Vec3 launchP1 = (elapsed <= 11.2 && liveAbdomen != null) ? liveAbdomen : existing.abdomenPos;
                    double shootFrac = easeOut(Math.clamp((elapsed - 7.0) / 4.0, 0.0, 1.0));
                    double settleFrac = elapsed <= 11.0 ? 0.0 : smoothStep(Math.clamp((elapsed - 11.0) / 9.0, 0.0, 1.0));
                    Vec3 settledHub = floor.add(0, 0.56 - 0.36 * settleFrac, 0);
                    Vec3 hub = launchP1.lerp(settledHub, settleFrac);
                    double archLift = 0.72 * (1.0 - 0.66 * settleFrac);

                    // Compute 3D outer vertices U[i] that land 1:1 on outerV[i] when shootFrac == 1.0
                    Vec3[] redTips = new Vec3[n];
                    double arcFlight = 0.62 * Math.sin(shootFrac * Math.PI);
                    for (int i = 0; i < n; i++) {
                        redTips[i] = hub.lerp(outerV[i], shootFrac).add(0, arcFlight, 0);
                    }

                    // 12 curved 3D red radial ribs from live body hub to outer perimeter vertices
                    int ribSegs = 6;
                    // Textured crimson silk canopy panels spanning exact 3D vertices from hub -> redTips[i..i+1]
                    for (int i = 0; i < n; i++) {
                        int next = (i + 1) % n;
                        Vec3 midA = hub.lerp(redTips[i], 0.5).add(0, archLift, 0);
                        Vec3 midB = hub.lerp(redTips[next], 0.5).add(0, archLift, 0);
                        TexturedVfxRenderer.addQuad(TexturedVfxRenderer.SPIDER_RED_WEB_CANOPY,
                                hub, midA, redTips[i], redTips[next],
                                0.5F, 0.5F, 1.0F, 0.0F,
                                TexturedVfxRenderer.tint(0xFFFFFF, a * 0.62 * shootFrac), true, true);
                        TexturedVfxRenderer.addQuad(TexturedVfxRenderer.SPIDER_RED_WEB_CANOPY,
                                midA, redTips[i], redTips[next], midB,
                                0.0F, 0.5F, 1.0F, 1.0F,
                                TexturedVfxRenderer.tint(0xFFFFFF, a * 0.54 * shootFrac), true, true);
                    }
                    for (int i = 0; i < n && g.quads.size() + ribSegs * 2 < g.limit; i++) {
                        Vec3 prev = hub;
                        for (int s = 1; s <= ribSegs; s++) {
                            double t = (double) s / ribSegs;
                            Vec3 cur = hub.lerp(redTips[i], t).add(0, archLift * Math.sin(t * Math.PI), 0);
                            g.line(prev, cur, 0.038, tint(crimson, a * 0.94));
                            g.line(prev, cur, 0.016, tint(ruby, a * 0.78));
                            prev = cur;
                        }
                    }

                    // 5 concentric 3D red silk rings stretching between the 3D ribs, outermost locking 1:1 onto outerV[i]!
                    double[] redFracs = {0.22, 0.42, 0.62, 0.82, 1.00};
                    double redRingProgress = Math.clamp((shootFrac - 0.10) / 0.90, 0.0, 1.0);
                    for (int rIdx = 0; rIdx < redFracs.length; rIdx++) {
                        double f = redFracs[rIdx];
                        if (redRingProgress < (double) rIdx / redFracs.length) break;
                        double ringAlpha = a * 0.92 * Math.clamp(redRingProgress * redFracs.length - rIdx, 0.25, 1.0);
                        double width = 0.022 + 0.014 * f;
                        Vec3[] ringPts = new Vec3[n];
                        for (int i = 0; i < n; i++) {
                            ringPts[i] = hub.lerp(redTips[i], f).add(0, archLift * Math.sin(f * Math.PI), 0);
                        }
                        Vec3 ringHubRef = hub.lerp(floor.add(0, 0.12, 0), f);
                        for (int i = 0; i < n && g.quads.size() + 2 < g.limit; i++) {
                            int next = (i + 1) % n;
                            Vec3 p0 = ringPts[i];
                            Vec3 p1 = ringPts[next];
                            Vec3 mid = p0.lerp(p1, 0.5);
                            Vec3 sag = ringHubRef.lerp(mid, 0.88);
                            int col = (rIdx == redFracs.length - 1) ? tint(ruby, ringAlpha) : tint(crimson, ringAlpha);
                            g.line(p0, sag, width, col);
                            g.line(sag, p1, width, col);
                        }
                    }

                    // Crimson anchor crystals at the exact 1:1 outer perimeter vertices + snap shockwave on arrival
                    if (elapsed >= 10.8) {
                        for (int i = 0; i < n && g.quads.size() + 6 < g.limit; i++) {
                            crystal(g, outerV[i], 0.105, 0.145, crimson, a * 0.94, 1);
                        }
                    }
                    if (elapsed >= 11.0 && elapsed < 15.8) {
                        double snap = 1.0 - unit((elapsed - 11.0) / 4.8);
                        shockRing(g, floor.add(0, 0.14, 0), r * (0.45 + 0.55 * easeOut((elapsed - 11.0) / 4.0)),
                                0.20 * snap, crimson, dark, a * snap * 0.88, 32);
                    }
                }
            }
        }
    }

    private static double smoothStep(double t) {
        double c = Math.clamp(t, 0.0, 1.0);
        return c * c * (3.0 - 2.0 * c);
    }

    private static void drawSpiderJockey(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                         Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress,
                                         double a, int serial, float partial) {
        int ivory = 0xEAE4D0, boneShadow = 0x8F8672, silk = 0xF4F3F0, pearl = 0xD2D8E0, crimson = 0xCC2E46;
        switch (skill) {
            case "shaft" -> { // Skill 1: Rider draws bow -> spinning 3D matte bone-web boomerang arrow + silk trail!
                if (phase == Wire.CUE_WINDUP) {
                    // Nocked bone-web arrow gleaming in front of the rider's drawn bow
                    Vec3 bowPos = (actor != null ? actor.getPosition(partial) : floor).add(0, 1.42, 0).add(fwd.scale(0.55));
                    double p = unit(progress);
                    g.line(bowPos.subtract(fwd.scale(0.55)), bowPos.add(fwd.scale(0.45)), 0.036, tint(ivory, a * 0.95));
                    crystal(g, bowPos.add(fwd.scale(0.48)), 0.07 + 0.05 * p, 0.14, silk, a * 0.92, 1);
                    g.ring(bowPos.add(fwd.scale(0.20)), fwd, 0.24 * (1.15 - 0.5 * p), 0.028, tint(crimson, a * 0.72), 14);
                    return;
                }
                Vec3 pos = floor.add(0, phase == Wire.CUE_PROJECTILE ? 0.18 : 1.15, 0);
                // Sculpted matte bone arrow shaft + barbed arrowhead + crimson silk fletching
                Vec3 tail = pos.subtract(fwd.scale(1.15));
                Vec3 head = pos.add(fwd.scale(0.55));
                g.line(tail, head, 0.048, tint(ivory, a * 0.96));
                g.line(tail, head, 0.022, tint(0xFFFFFF, a * 0.88));
                // Barbed bone arrowhead wings + crimson silk wrap
                g.line(head, pos.add(fwd.scale(0.18)).add(side.scale(0.24)), 0.036, tint(ivory, a * 0.95));
                g.line(head, pos.add(fwd.scale(0.18)).add(side.scale(-0.24)), 0.036, tint(ivory, a * 0.95));
                g.line(tail, tail.add(fwd.scale(0.32)).add(side.scale(0.18)), 0.028, tint(crimson, a * 0.90));
                g.line(tail, tail.add(fwd.scale(0.32)).add(side.scale(-0.18)), 0.028, tint(crimson, a * 0.90));
                // Spinning silk snare halo around the boomerang shaft + dynamic silk trail
                g.ring(pos, fwd, 0.44, 0.032, tint(silk, a * 0.78), 16);
                long trailKey = (actor != null ? ((long) actor.getId() << 32) : 0L) ^ (serial & 0xffffffffL) ^ 0x597001L;
                recordTrail(trailKey, pos, 0.085, silk, crimson, a * 0.72, 0.34);
            }
            case "shove" -> { // Skill 2: Spider spits silk glob in parabola -> octagonal crimson-pinned web trap on landing!
                double r = ClientRoster.number(area, "radius", 1.8);
                if (phase == Wire.CUE_WINDUP) {
                    // Gleaming silk glob gathering at the spider mount's spinneret
                    Vec3 spinPos = (actor != null ? actor.getPosition(partial) : floor).add(0, 0.58, 0).add(fwd.scale(0.2));
                    double p = unit(progress);
                    crystal(g, spinPos, 0.12 + 0.08 * p, 0.16 + 0.08 * p, silk, a * 0.92, 1);
                    g.ring(spinPos, UP, 0.30 * (1.0 - 0.35 * p), 0.025, tint(crimson, a * 0.68), 12);
                    return;
                }
                if (warning) {
                    // Parabolic flying silk-web glob from spider mount to target ground — NO trap before arrival!
                    double p = unit(progress);
                    Vec3 start = actor != null ? actor.getPosition(partial).add(0, 0.62, 0) : floor.subtract(fwd.scale(4.5)).add(0, 0.62, 0);
                    Vec3 end = floor.add(0, 0.14, 0);
                    Vec3 globPos = start.lerp(end, p).add(0, 1.45 * Math.sin(p * Math.PI), 0);
                    crystal(g, globPos, 0.22, 0.26, silk, a * 0.95, 1);
                    crystal(g, globPos, 0.13, 0.16, crimson, a * 0.85, 1);
                    long trailKey = (actor != null ? ((long) actor.getId() << 32) : 0L) ^ (serial & 0xffffffffL) ^ 0x597002L;
                    recordTrail(trailKey, globPos, 0.055, silk, pearl, a * 0.70, 0.30);
                    // Minimal landing preview ring (shrinks as glob approaches)
                    g.ring(floor.add(0, 0.06, 0), UP, r * (0.40 + 0.60 * p), 0.048, tint(silk, a * 0.55), 18);
                } else {
                    // Landed octagonal web trap matching shove.png (8 spokes, 3 catenary rings, 8 crimson anchor pins!)
                    double open = Math.min(1.0, 0.45 + age / 3.0);
                    orbWeaverWeb3D(g, floor, r, 8, 3, open, age, silk, crimson, true, a * 0.94);
                }
            }
            case "draw" -> { // Skill 3: Spider leaps forward (silk trail) leaving a sticky white-silver web patch at takeoff!
                double r = ClientRoster.number(area, "radius", 1.8);
                if (phase == Wire.CUE_WINDUP) {
                    Vec3 feet = (actor != null ? actor.getPosition(partial) : floor).add(0, 0.08, 0);
                    g.ring(feet, UP, 0.85 * (1.0 - 0.3 * unit(progress)), 0.045, tint(silk, a * 0.72), 14);
                    return;
                }
                if (actor != null && age < 10.0) {
                    long trailKey = ((long) actor.getId() << 32) ^ (serial & 0xffffffffL) ^ 0x597003L;
                    recordTrail(trailKey, actor.getPosition(partial).add(0, 0.48, 0), 0.14, silk, pearl, a * 0.74, 0.36);
                }
                // Organic sticky white-silver slow web patch left behind at takeoff (distinct from shove's crimson trap)
                double open = Math.min(1.0, 0.35 + age / 3.5);
                orbWeaverWeb3D(g, floor, r, 6, 3, open, age, silk, pearl, false, a * 0.88);
            }
            case "palisade" -> { // Skill 4: Realistic 12-block bone rib-stake & criss-crossing catenary silk hunting corridor!
                double len = ClientRoster.number(area, "length", 12.0);
                double halfW = ClientRoster.number(area, "width", 1.8) * 0.5;
                if (phase == Wire.CUE_WINDUP) {
                    // Spider rears & rider draws bow: converging bone-silk tension guidelines ahead
                    double p = unit(progress);
                    Vec3 start = (actor != null ? actor.getPosition(partial) : floor).add(0, 0.55, 0);
                    for (int s : new int[]{-1, 1}) {
                        Vec3 wing = start.add(side.scale(s * halfW * 0.85)).add(fwd.scale(0.6 + 1.4 * p));
                        g.line(start, wing, 0.030, tint(silk, a * 0.78));
                        g.line(wing, start.add(fwd.scale(1.6 + 2.0 * p)), 0.025, tint(crimson, a * 0.70));
                    }
                    return;
                }
                // Smooth forward rollout from caster to 12m tip during warning/initial active ticks!
                double rollout = warning ? Math.clamp(0.10 + 0.90 * easeOut(progress), 0.10, 1.0)
                        : Math.min(1.0, 0.55 + age / 3.5);
                double activeLen = len * rollout;
                // 1) Pointed LOL chevron spearhead tip at the far end (no flat rectangles!)
                double tipLen = Math.min(1.5, activeLen * 0.22);
                Vec3 farTip = floor.add(fwd.scale(activeLen)).add(0, 0.14, 0);
                Vec3 shoulderL = floor.add(fwd.scale(Math.max(0.2, activeLen - tipLen))).add(side.scale(-halfW)).add(0, 0.14, 0);
                Vec3 shoulderR = floor.add(fwd.scale(Math.max(0.2, activeLen - tipLen))).add(side.scale(halfW)).add(0, 0.14, 0);
                g.line(shoulderL, farTip, 0.052, tint(silk, a * 0.92));
                g.line(shoulderR, farTip, 0.052, tint(silk, a * 0.92));
                g.line(floor.add(side.scale(-halfW)).add(0, 0.12, 0), shoulderL, 0.036, tint(crimson, a * 0.72));
                g.line(floor.add(side.scale(halfW)).add(0, 0.12, 0), shoulderR, 0.036, tint(crimson, a * 0.72));

                // 2) Rows of 3D sculpted matte ivory bone rib-stakes (material=0) lining both flanks + criss-crossing silk!
                int pairs = 7;
                Vec3 prevL = null, prevR = null;
                for (int i = 0; i < pairs && g.quads.size() + 24 < g.limit; i++) {
                    double frac = (i + 0.45) / (pairs + 0.35);
                    double z = len * frac;
                    if (z > activeLen) break;
                    double stakePop = Math.clamp((activeLen - z) / 1.4, 0.15, 1.0);
                    double stakeH = (0.95 + 0.28 * Math.sin(i * 1.15)) * easeOut(stakePop);
                    Vec3 baseL = floor.add(fwd.scale(z)).add(side.scale(-halfW));
                    Vec3 baseR = floor.add(fwd.scale(z)).add(side.scale(halfW));
                    // Curved inward bone rib-stakes (matching palisade.png!)
                    matteBoneStake(g, baseL, side.scale(0.85).add(fwd.scale(0.15)), stakeH, 0.095, ivory, boneShadow, a * 0.96);
                    matteBoneStake(g, baseR, side.scale(-0.85).add(fwd.scale(0.15)), stakeH, 0.095, ivory, boneShadow, a * 0.96);
                    // Crimson anchor dew-knots at the base of each bone stake
                    crystal(g, baseL.add(0, 0.10, 0), 0.075, 0.10, crimson, a * 0.88, 1);
                    crystal(g, baseR.add(0, 0.10, 0), 0.075, 0.10, crimson, a * 0.88, 1);

                    // Criss-crossing catenary silk tripwires spanning across the corridor between opposite stakes!
                    Vec3 midL = baseL.add(0, stakeH * 0.42, 0);
                    Vec3 midR = baseR.add(0, stakeH * 0.42, 0);
                    Vec3 highL = baseL.add(0, stakeH * 0.82, 0);
                    Vec3 highR = baseR.add(0, stakeH * 0.82, 0);
                    silkStrand3D(g, midL, midR, 0.12, 0.024, 0.015, age + i, silk, pearl, a * 0.88, 6);
                    // X-crossed diagonal snare silk between consecutive bone pairs + side rail webbing
                    if (prevL != null) {
                        silkStrand3D(g, prevL, midR, 0.14, 0.020, 0.0, age, silk, pearl, a * 0.78, 5);
                        silkStrand3D(g, prevR, midL, 0.14, 0.020, 0.0, age, silk, pearl, a * 0.78, 5);
                        // Side hammock web strands connecting adjacent bone stakes
                        g.line(prevL.add(0, 0.34, 0), highL, 0.020, tint(silk, a * 0.76));
                        g.line(prevR.add(0, 0.34, 0), highR, 0.020, tint(silk, a * 0.76));
                        g.line(prevL.add(0, -0.18, 0), baseL.add(0, 0.18, 0), 0.018, tint(pearl, a * 0.65));
                        g.line(prevR.add(0, -0.18, 0), baseR.add(0, 0.18, 0), 0.018, tint(pearl, a * 0.65));
                    }
                    prevL = midL;
                    prevR = midR;
                }
                // Terminal converging bone fangs at the spearhead tip
                if (rollout > 0.82 && g.quads.size() + 12 < g.limit) {
                    matteBoneStake(g, farTip.subtract(fwd.scale(0.25)), fwd, 0.82, 0.085, ivory, boneShadow, a * 0.94);
                }
            }
        }
    }

    private static void drawStray(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, ClientRegions.Sample region,
                                  double age, double progress, double a, int serial, float partial) {
        int ice = 0x5CE0FF, deep = 0x165282, frost = 0xE6FDFF;
        switch (skill) {
            case "fletch" -> { // Sculpted 3D frost-bone piercing arrow + dynamic fading icy ribbon trail anchored to live hand sockets!
                if (phase == Wire.CUE_WINDUP) {
                    // Bowstring frost-nock glint anchored strictly to RightHandSocket -> LeftHandSocket during draw!
                    Vec3 fallbackBow = actor != null ? actor.getPosition(partial).add(0, 1.05, 0).add(fwd.scale(0.55)) : floor.add(0, 1.05, 0);
                    Vec3 nock = rigSocket(actor, RigSocketRegistry.RIGHT_HAND, partial, fallbackBow);
                    Vec3 bowGrip = rigSocket(actor, RigSocketRegistry.LEFT_HAND, partial, fallbackBow.add(fwd.scale(0.25)));
                    crystal(g, nock, 0.08 + 0.06 * progress, 0.14 + 0.08 * progress, frost, a * 0.88, 2);
                    g.line(nock, bowGrip, 0.022 + 0.014 * progress, tint(ice, a * 0.80));
                    return;
                }
                if (phase == Wire.CUE_CAST && region == null) {
                    // Crisp muzzle frost launch puff anchored strictly to LeftHandSocket (bow front)!
                    Vec3 fallbackBow = actor != null ? actor.getPosition(partial).add(0, 1.05, 0).add(fwd.scale(0.65)) : floor.add(0, 1.05, 0);
                    Vec3 bow = rigSocket(actor, RigSocketRegistry.LEFT_HAND, partial, fallbackBow);
                    double t = unit(age / 4.0);
                    g.ring(bow, fwd, 0.18 + 0.36 * easeOut(t), 0.04, tint(frost, a * (1.0 - t) * 0.88), 14);
                    return;
                }
                // Live moving arrow: sculpted 3D crystal spearhead + straight core beam + TWO intertwining double-helix frost ribbons!
                Vec3 pos = region != null ? region.center() : floor.add(0, 1.0, 0);
                frostPiercingArrow3D(g, pos, fwd, a);
                Vec3 headTip = pos.add(fwd.scale(0.55));
                Vec3 beamTail = pos.subtract(fwd.scale(2.85));
                // Luminous straight central frost beam
                g.line(beamTail, headTip, 0.068, tint(ice, a * 0.88));
                g.line(beamTail.lerp(headTip, 0.25), headTip, 0.032, tint(0xFFFFFF, a * 0.96));
                // Two 180°-opposed double-helix frost ribbons spiraling around the arrow's tail wake (exact reference sheet!)
                int helixSteps = 16;
                for (int strand = 0; strand < 2; strand++) {
                    double phaseOffset = strand * Math.PI;
                    Vec3 prevPt = null;
                    for (int s = 0; s <= helixSteps && g.quads.size() + 2 < g.limit; s++) {
                        double u = s / (double) helixSteps; // 0 = near arrowhead, 1 = far tail
                        double envelope = Math.sin(Math.pow(1.0 - u, 0.72) * Math.PI * 0.88) * 0.46 + 0.05;
                        double theta = u * Math.PI * 3.4 - age * 0.85 + phaseOffset;
                        Vec3 centerAxis = pos.add(fwd.scale(0.32 - u * 3.4));
                        Vec3 pt = centerAxis
                                .add(side.scale(Math.cos(theta) * envelope))
                                .add(UP.scale(Math.sin(theta) * envelope));
                        if (prevPt != null) {
                            double fade = (1.0 - u * 0.72);
                            g.line(prevPt, pt, 0.058 * fade, tint(strand == 0 ? frost : ice, a * fade * 0.96));
                            g.line(prevPt, pt, 0.026 * fade, tint(0xFFFFFF, a * fade * 0.94));
                        }
                        prevPt = pt;
                    }
                }
                TexturedVfxRenderer.addDirectionalRibbon(TexturedVfxRenderer.STRAY_FROST_RIBBON,
                        beamTail, headTip, side, 0.38,
                        TexturedVfxRenderer.tint(0xFFFFFF, a * 0.84), true);
                long key = ((long) (actor != null ? actor.getId() : 0) << 32) | (serial & 0xffffffffL) ^ 0x57A1L;
                recordTrail(key, pos.subtract(fwd.scale(0.55)), 0.14, frost, ice, a * 0.88, 0.36);
            }
            case "iceblind" -> { // Stomp branching cyan frost ground fractures racing into the stepped 3D glacier wall!
                Vec3 stompOrigin = rigSocket(actor, RigSocketRegistry.GROUND, partial, floor).add(0, 0.06, 0);
                double spread = easeOut(Math.min(1.0, 0.25 + age / 3.2));
                shockRing(g, stompOrigin, 0.95 * spread, 0.12, frost, ice, a * 0.85, 20);
                // 7 jagged branching cyan frost-fracture cracks radiating forward toward the 3m glacier wall
                for (int i = -3; i <= 3 && g.quads.size() + 6 < g.limit; i++) {
                    double fanAng = i * 0.26;
                    Vec3 ray = sweep(fwd, side, fanAng);
                    Vec3 rSide = rightOf(ray);
                    double crackLen = (i == 0 ? 3.1 : 2.5 - Math.abs(i) * 0.22) * spread;
                    Vec3 p0 = stompOrigin;
                    for (int seg = 1; seg <= 3; seg++) {
                        double u = seg / 3.0;
                        double zig = ((seg + i) % 2 == 0 ? 1 : -1) * 0.14 * (1.0 - u * 0.3);
                        Vec3 p1 = stompOrigin.add(ray.scale(crackLen * u)).add(rSide.scale(zig));
                        g.line(p0, p1, 0.042 * (1.1 - 0.3 * u), tint(ice, a * 0.92));
                        g.line(p0, p1, 0.018, tint(frost, a * 0.95));
                        p0 = p1;
                    }
                }
                // Sleek frost spell-shield ring hugging Stray's waist (the 3D stepped glacier wall itself renders via NativeSkillScenes.terrain!)
                if (actor != null) {
                    Vec3 waist = actor.getPosition(partial).add(0, 0.95, 0);
                    g.ring(waist, UP, 0.68, 0.038, tint(frost, a * 0.78), 18);
                }
            }
            case "snowshoe" -> { // World-anchored Polar Blizzard Cone: tail-to-head dissolving radial ice spikes + blue snowflakes!
                double len = ClientRoster.number(area, "length", 4.5);
                double ang = Math.toRadians(ClientRoster.number(area, "angle", 85) * .5);
                if (warning) {
                    // Swirling cyan wind arcs coiling around Stray's bow during windup
                    Vec3 bow = actor != null
                            ? rigSocket(actor, RigSocketRegistry.RIGHT_HAND, partial, actor.getPosition(partial).add(0, 1.15, 0).add(fwd.scale(0.55)))
                            : floor.add(0, 1.15, 0);
                    for (int i = 0; i < 3; i++) {
                        double spin = age * 0.55 + i * (Math.PI * 2.0 / 3.0);
                        Vec3 tilt = new Vec3(Math.cos(spin) * 0.35, 0.85, Math.sin(spin) * 0.35).normalize();
                        g.ring(bow, tilt, 0.52 + 0.22 * (1.0 - progress), 0.036, tint(i == 0 ? frost : ice, a * 0.85), 16);
                    }
                } else {
                    // Strictly anchored at cast-origin in world space (never drags with Stray's backward recoil)!
                    Vec3 castMuzzle = floor.add(0, 1.06, 0).add(fwd.scale(0.32));
                    double headExt = easeOut(Math.min(1.0, 0.32 + age / 2.6));
                    // Dissolve progressively from tail (base) toward tip (head) like a lingering frost wake!
                    double tailClip = Math.clamp((progress - 0.14) / 0.86, 0.0, 0.94);
                    int jets = 7;
                    for (int j = 0; j < jets; j++) {
                        double frac = (j / (double) (jets - 1)) * 2.0 - 1.0;
                        Vec3 dir = sweep(fwd, side, frac * ang * 0.92);
                        Vec3 jSide = rightOf(dir);
                        double yOff = -0.22 + (j % 2 == 0 ? 0.14 : -0.08);
                        Vec3 segStart = castMuzzle.add(dir.scale(len * tailClip)).add(0, yOff * tailClip, 0);
                        Vec3 segEnd = castMuzzle.add(dir.scale(len * headExt)).add(0, yOff * headExt, 0);
                        if (headExt > tailClip + 0.04) {
                            TexturedVfxRenderer.addDirectionalRibbon(TexturedVfxRenderer.STRAY_FROST_RIBBON,
                                    segStart, segEnd, jSide, 0.42 * (1.0 - tailClip * 0.45),
                                    TexturedVfxRenderer.tint(0xD8F4FF, a * 0.88), true);
                            g.line(segStart, segEnd, 0.044 * (1.0 - tailClip * 0.4), tint(j % 2 == 0 ? frost : ice, a * 0.86));
                        }
                    }
                    // 12 crisp procedural blue 6-point crystalline snowflakes drifting through the cone (no square border!)
                    int blueCore = 0xB8F0FF, blueRim = 0x3CA8FF;
                    for (int k = 0; k < 12 && g.quads.size() + 24 < g.limit; k++) {
                        double frac = ((k % 6) / 5.0) * 2.0 - 1.0;
                        double distF = Math.max(tailClip + 0.04, 0.22 + 0.76 * (((k * 0.23) + progress * 0.55) % 1.0));
                        if (distF > headExt) continue;
                        Vec3 dir = sweep(fwd, side, frac * ang * 0.90);
                        Vec3 flakePos = castMuzzle.add(dir.scale(len * distF)).add(0, ((k % 3) - 1) * 0.34 + 0.12 * Math.sin(age * 0.3 + k), 0);
                        double spin = age * 0.28 + k * 0.9;
                        Vec3 u = side.scale(Math.cos(spin)).add(UP.scale(Math.sin(spin)));
                        Vec3 v = UP.scale(Math.cos(spin)).subtract(side.scale(Math.sin(spin)));
                        drawRimlessSnowflake3D(g, flakePos, u, v, 0.20 + (k % 3) * 0.055, blueCore, blueRim, a * 0.92 * (1.0 - tailClip * 0.6));
                    }
                    // Subtle frosted crystalline ground arc fading from base to tip
                    if (tailClip < 0.72) {
                        shockArc(g, floor.add(0, .07, 0), fwd, side, len * headExt, ang, .20, frost, 0x3CA8FF, a * .75 * (1.0 - tailClip), 22);
                    }
                }
            }
            case "thaw" -> { // Rimless 6-point snowflake warning (NO outer magic circle!) -> pure massive dense glacier ice pillar eruption (NO ground circle)!
                double r = ClientRoster.number(area, "radius", 3.8);
                int blueSnow = 0x52C8FF;
                if (warning) {
                    if (actor != null) {
                        Vec3 handFallback = actor.getPosition(partial).add(0, 2.25, 0);
                        Vec3 handStar = rigSocket(actor, RigSocketRegistry.RIGHT_HAND, partial, handFallback).add(0, 0.45, 0);
                        double spin = age * 0.10;
                        Vec3 u = side.scale(Math.cos(spin)).add(UP.scale(Math.sin(spin)));
                        Vec3 v = UP.scale(Math.cos(spin)).subtract(side.scale(Math.sin(spin)));
                        // Pure rimless 6-point snowflake rising overhead (Row R Panel 1: NO outer ring!)
                        drawRimlessSnowflake3D(g, handStar, u, v, 0.56 + 0.20 * progress, frost, blueSnow, a * 0.96);
                        g.line(handStar.subtract(0, 0.9, 0), handStar.add(0, 0.75, 0), 0.032, tint(blueSnow, a * 0.65));
                    }
                    // Pure rimless 6-point crystalline snowflake on the ground (Row R Panel 2: NO outer magic circle!)
                    double rot = age * 0.025;
                    Vec3 gU = fwd.scale(Math.cos(rot)).add(side.scale(Math.sin(rot)));
                    Vec3 gV = side.scale(Math.cos(rot)).subtract(fwd.scale(Math.sin(rot)));
                    double flakeR = r * (0.58 + 0.44 * easeOut(progress));
                    drawRimlessSnowflake3D(g, floor.add(0, 0.08, 0), gU, gV, flakeR, frost, blueSnow, a * (0.65 + 0.32 * progress));
                    // Vertical cyan frost light-beams + levitating 3D ice cubes rising around the snowflake tips
                    for (int i = 0; i < 6 && g.quads.size() + 8 < g.limit; i++) {
                        double ang = rot + i * (Math.PI / 3.0);
                        Vec3 p = floor.add(Math.cos(ang) * (flakeR * 0.85), 0.06, Math.sin(ang) * (flakeR * 0.85));
                        double beamH = (1.8 + (i % 2) * 0.65) * progress;
                        g.line(p, p.add(0, beamH, 0), 0.036, tint(ice, a * 0.78));
                        crystal(g, p.add(0, beamH * 0.72, 0), 0.15, 0.17, frost, a * 0.90, 1);
                    }
                } else {
                    // Row R Panel 3: ZERO ground magic circle! Purely erupt massive, thick, dense jagged glacier ice pillars!
                    double spireRise = easeOut(Math.min(1.0, 0.30 + age / 2.6));
                    // Outer dense ring of 10 massive glacier spire clusters
                    for (int i = 0; i < 10 && g.quads.size() + 36 < g.limit; i++) {
                        double ang = i * (Math.PI * 2.0 / 10.0) + 0.14;
                        double dist = r * (0.82 + (i % 2) * 0.12);
                        Vec3 p = floor.add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist);
                        double thick = 0.62 + (i % 3) * 0.08;
                        double height = (3.45 + (i % 3) * 0.58) * spireRise;
                        glacierClusterSpire3D(g, p, thick, height, ang, a * .98);
                    }
                    // Inner staggered ring of 6 thick glacier spire clusters for rich layered density
                    for (int i = 0; i < 6 && g.quads.size() + 36 < g.limit; i++) {
                        double ang = i * (Math.PI / 3.0) + 0.42;
                        double dist = r * 0.52;
                        Vec3 p = floor.add(Math.cos(ang) * dist, 0, Math.sin(ang) * dist);
                        double thick = 0.50 + (i % 2) * 0.10;
                        double height = (2.35 + (i % 2) * 0.68) * spireRise;
                        glacierClusterSpire3D(g, p, thick, height, ang + 0.5, a * .95);
                    }
                }
            }
        }
    }

    /**
     * Draws a crisp, pure rimless 6-point crystalline snowflake in the plane spanned by {@code (axisU, axisV)}
     * with ZERO outer magic circle ring and ZERO rectangular texture boundary!
     */
    private static void drawRimlessSnowflake3D(GpuSkillFx.Geometry g, Vec3 center, Vec3 axisU, Vec3 axisV,
                                               double radius, int coreRgb, int rimRgb, double alpha) {
        if (radius <= 0.01 || alpha <= 0.02 || g.quads.size() + 30 >= g.limit) return;
        double coreW = Math.max(0.022, radius * 0.042);
        double rimW = coreW * 1.95;
        int cRim = tint(rimRgb, alpha * 0.86);
        int cCore = tint(coreRgb, alpha * 0.96);
        for (int arm = 0; arm < 6; arm++) {
            double ang = arm * (Math.PI / 3.0);
            Vec3 dir = axisU.scale(Math.cos(ang)).add(axisV.scale(Math.sin(ang)));
            Vec3 perp = axisU.scale(-Math.sin(ang)).add(axisV.scale(Math.cos(ang)));
            Vec3 tip = center.add(dir.scale(radius));
            g.line(center, tip, rimW, cRim);
            g.line(center, tip, coreW, cCore);
            // Two pairs of angled herringbone frost needles along each arm
            for (int tier = 0; tier < 2; tier++) {
                double baseFrac = tier == 0 ? 0.46 : 0.72;
                double branchLen = radius * (tier == 0 ? 0.34 : 0.22);
                Vec3 joint = center.add(dir.scale(radius * baseFrac));
                for (int s : new int[]{-1, 1}) {
                    Vec3 bDir = dir.scale(0.58).add(perp.scale(s * 0.81));
                    Vec3 bTip = joint.add(bDir.scale(branchLen));
                    g.line(joint, bTip, rimW * 0.78, cRim);
                    g.line(joint, bTip, coreW * 0.75, cCore);
                }
            }
        }
        // Small crisp inner crystalline hex core (NOT an outer ring!)
        Vec3 prev = center.add(axisU.scale(radius * 0.22));
        for (int i = 1; i <= 6; i++) {
            double ang = i * (Math.PI / 3.0);
            Vec3 cur = center.add(axisU.scale(Math.cos(ang) * radius * 0.22))
                    .add(axisV.scale(Math.sin(ang) * radius * 0.22));
            g.line(prev, cur, coreW * 1.25, cCore);
            prev = cur;
        }
    }

    private static void drawWarden(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                   Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a,
                                   int targetId, int serial, float partial) {
        int sculk = 0x16E8DC, core = 0xCCFFFF, abyss = 0x052830;
        switch (skill) {
            case "vibration" -> { // Subtle deep-dark acoustic sonar pulse (80-90% transparent so it never disturbs play)
                double r = ClientRoster.number(area, "radius", 6.0);
                double wave = (age * .10) % 1.0;
                shockRing(g, floor.add(0, .10, 0), r * wave, .14, sculk, abyss, a * (1.0 - wave) * .16, 32);
            }
            case "tap" -> { // Skill 1: Stomp windup tremor telegraph -> sculk spike eruption & silence sonar slam on impact!
                double r = ClientRoster.number(area, "radius", 3.2);
                if (warning) {
                    // Synced to Warden raising fists/foot: subtle rising tremor ring, NO premature spikes!
                    shockRing(g, floor.add(0, .10, 0), r * (.35 + .65 * progress), .14, sculk, abyss, a * .68, 26);
                    Vec3 chest = actor != null ? actor.getPosition(partial).add(0, 1.45, 0) : floor.add(0, 1.45, 0);
                    g.ring(chest, fwd, 0.35 + 0.35 * (1.0 - progress), 0.045, tint(core, a * 0.72), 14);
                } else {
                    double ext = easeOut(Math.min(1, .35 + age / 4.0));
                    shockRing(g, floor.add(0, .14, 0), r * ext, .30, core, sculk, a * .95, 30);
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3;
                        Vec3 p = floor.add(Math.cos(ang) * (r * .72), 0, Math.sin(ang) * (r * .72));
                        crystal(g, p.add(0, .55, 0), .24, .75, abyss, a * .95, 0);
                        crystal(g, p.add(0, .65, 0), .14, .45, sculk, a * .88, 2);
                    }
                }
            }
            case "listen" -> { // Skill 2: Listening crouch sonar ping at caster during windup -> bioluminescent sculk well!
                double r = ClientRoster.number(area, "radius", 3.0);
                if (warning) {
                    Vec3 caster = actor != null ? actor.getPosition(partial).add(0, 0.14, 0) : floor.add(0, 0.14, 0);
                    shockRing(g, caster, 0.65 + 1.45 * progress, 0.12, sculk, abyss, a * (1.0 - 0.4 * progress) * 0.80, 22);
                } else {
                    shockRing(g, floor.add(0, .12, 0), r, .22, sculk, abyss, a * .92, 30);
                    double pulse = (age * .14) % 1.0;
                    shockRing(g, floor.add(0, .16, 0), r * pulse, .16, core, sculk, a * (1.0 - pulse) * .90, 26);
                }
            }
            case "pursue" -> { // Skill 3: Outstretched-hand tether lock during windup -> 3D abyssal-cyan linked soul chains yanking ALL qualifying targets!
                Vec3 actorPos = actor != null ? actor.getPosition(partial) : floor;
                Vec3 chest = actorPos.add(0, 1.45, 0);
                Vec3 rHand = actor != null
                        ? actorPos.add(PlayerActions.weaponOffset(actor.getId(), true, false, partial))
                        : chest.add(side.scale(0.45)).add(fwd.scale(0.35));
                Vec3 lHand = actor != null
                        ? actorPos.add(PlayerActions.weaponOffset(actor.getId(), false, false, partial))
                        : chest.add(side.scale(-0.45)).add(fwd.scale(0.35));
                double range = ClientRoster.number(area, "range", 8.0);
                List<LivingEntity> targets = collectPursueTargets(actor, targetId, serial, range);
                if (warning) {
                    double chargeR = 1.15 * (1.0 - 0.65 * progress) + 0.25;
                    g.ring(chest, fwd, chargeR, 0.055, tint(core, a * 0.86), 18);
                    g.ring(rHand, fwd, 0.28 + 0.16 * (1.0 - progress), 0.04, tint(sculk, a * 0.84), 12);
                    g.ring(lHand, fwd, 0.28 + 0.16 * (1.0 - progress), 0.04, tint(sculk, a * 0.84), 12);
                    double extend = easeOut(unit(progress));
                    for (int i = 0; i < targets.size(); i++) {
                        LivingEntity tgt = targets.get(i);
                        Vec3 dst = tgt.getPosition(partial).add(0, Math.max(0.65, tgt.getBbHeight() * 0.55), 0);
                        Vec3 hand = i % 2 == 0 ? rHand : lHand;
                        Vec3 tip = hand.lerp(dst, extend);
                        if (hand.distanceToSqr(tip) > 0.16) {
                            chainLinkLine(g, hand, tip, Math.clamp((int) Math.ceil(hand.distanceTo(tip) * 1.6), 3, 10),
                                    0.085, abyss, sculk, a * 0.78);
                        }
                        shockRing(g, tgt.getPosition(partial).add(0, 0.10, 0),
                                0.55 + 0.45 * (1.0 - progress), 0.10, sculk, abyss, a * 0.72, 16);
                    }
                } else {
                    for (int i = 0; i < targets.size(); i++) {
                        LivingEntity tgt = targets.get(i);
                        Vec3 dst = tgt.getPosition(partial).add(0, Math.max(0.65, tgt.getBbHeight() * 0.55), 0);
                        if (targets.size() == 1) {
                            int linksR = Math.clamp((int) Math.ceil(rHand.distanceTo(dst) * 2.2), 5, 16);
                            int linksL = Math.clamp((int) Math.ceil(lHand.distanceTo(dst) * 2.2), 5, 16);
                            if (rHand.distanceToSqr(dst) > 0.20) chainLinkLine(g, rHand, dst, linksR, 0.125, abyss, sculk, a * 0.96);
                            if (lHand.distanceToSqr(dst) > 0.20) chainLinkLine(g, lHand, dst, linksL, 0.125, abyss, sculk, a * 0.96);
                        } else {
                            Vec3 hand = dst.distanceToSqr(rHand) <= dst.distanceToSqr(lHand) ? rHand : lHand;
                            int links = Math.clamp((int) Math.ceil(hand.distanceTo(dst) * 2.2), 5, 16);
                            if (hand.distanceToSqr(dst) > 0.20) chainLinkLine(g, hand, dst, links, 0.13, abyss, sculk, a * 0.96);
                        }
                        g.ring(dst, actorPos.subtract(dst).normalize(), 0.42, 0.045, tint(core, a * 0.88), 14);
                        shockRing(g, tgt.getPosition(partial).add(0, 0.12, 0), 0.75, 0.14, sculk, abyss, a * 0.80, 16);
                    }
                    double yankBurst = easeOut(unit(age / 5.0));
                    shockRing(g, actorPos.add(0, .14, 0), 0.75 + 1.15 * yankBurst, .20, core, sculk, a * (1.0 - 0.35 * yankBurst), 24);
                }
            }
            case "sonic" -> { // Skill 4: Iconic Warden charging chest heart -> piercing concentric sonic-boom blast rings!
                double len = ClientRoster.number(area, "length", 12.0);
                double ang = Math.toRadians(ClientRoster.number(area, "angle", 55) * .5);
                Vec3 chest = floor.add(0, 1.45, 0).add(fwd.scale(.55));
                if (warning) {
                    double chargeR = 1.6 * (1.0 - .7 * progress) + .25;
                    shockRing(g, chest, chargeR, .14, core, sculk, a * .95, 22);
                    g.line(chest, chest.add(fwd.scale(len * (.2 + .8 * progress))), .08, tint(sculk, a * .65));
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len, ang, .18, sculk, abyss, a * .78, 18);
                } else {
                    sonicBoomRings(g, chest, fwd, side, len, progress, a);
                }
            }
        }
    }

    private static void drawWither(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                   Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, ClientRegions.Sample region,
                                   double age, double progress, double a, int serial, float partial) {
        int necro = 0x9C62F2, ash = 0x241E2A, soul = 0xE2C8FF, blueSoul = 0x78E4FF;
        switch (skill) {
            case "skull", "chorus_skull" -> { // Skill 1: Sculpted 3D charred Wither Skull / charged Blue Soul-Skull + smooth fading trail along centerline!
                boolean blue = skill.equals("chorus_skull");
                if (phase == Wire.CUE_WINDUP) {
                    Vec3 mouth = actor != null ? actor.getPosition(partial).add(0, 0.75, 0).add(fwd.scale(0.30)) : floor.add(0, 0.75, 0);
                    g.ring(mouth, fwd, 0.42 * (1.0 - 0.6 * progress) + 0.12, 0.045, tint(blue ? blueSoul : soul, a * 0.85), 14);
                    return;
                }
                if (phase == Wire.CUE_CAST && region == null) return; // Live projectile owns the skull & trail
                Vec3 pos = region != null ? region.center() : floor.add(0, 0.75, 0);
                witherSkull3D(g, pos, fwd, blue, age, a);
                long key = ((long) (actor != null ? actor.getId() : 0) << 32) | (serial & 0xffffffffL) ^ 0x4174L;
                recordSmoothTrail(key, pos.subtract(fwd.scale(0.24)), blue ? 0.22 : 0.16,
                        blue ? blueSoul : soul, blue ? 0x1D4E78 : necro, a * 0.85, 0.36);
            }
            case "brand" -> { // Skill 2: 3D curved charred-bone ribcage clamp + overhead necrotic X-gag silence seal!
                if (warning) {
                    Vec3 mouth = actor != null ? actor.getPosition(partial).add(0, 1.85, 0) : floor.add(0, 1.85, 0);
                    g.ring(mouth, fwd, 0.55 * (1.0 - 0.55 * progress) + 0.15, 0.04, tint(soul, a * 0.82), 16);
                } else {
                    witherRibClamp(g, floor, fwd, side, age, a);
                }
            }
            case "ward" -> { // Skill 3: Interlocking horizontal charred-bone ribcage armor bands + 3 Nether-Star sparks!
                Vec3 center = (actor != null ? actor.getPosition(partial) : floor).add(0, 1.35, 0);
                witherRibShield(g, center, age, a);
            }
            case "storm" -> { // Skill 4: Brief takeoff ground sigil dissipates cleanly -> unified body-following choir vortex -> detonation nova!
                double r = ClientRoster.number(area, "radius", 4.0);
                Vec3 bodyFloor = actor != null ? actor.getPosition(partial).add(0, 0.06, 0) : floor;
                if (warning) {
                    // Phase 1 (0..10 ticks = 0.5s): Takeoff ground sigil expands & completely dissipates BEFORE body choir settles!
                    if (age < 10.0) {
                        double t = unit(age / 10.0);
                        double gAlpha = a * (1.0 - t) * (1.0 - t);
                        if (gAlpha > 0.02) {
                            shockRing(g, bodyFloor.add(0, 0.06, 0), r * (0.35 + 0.65 * easeOut(t)), 0.24 * (1.0 - 0.5 * t), soul, necro, gAlpha, 30);
                        }
                    }
                    // Phase 2 (age >= 7 ticks): Unified body-following choir vortex (everything moves with Wither!)
                    if (age >= 7.0) {
                        double fadeIn = easeOut(unit((age - 7.0) / 5.0));
                        witherChoirVortex(g, bodyFloor, r, age, progress, a * fadeIn);
                    }
                } else {
                    // Phase 3: Terminal Choir Detonation Nova!
                    double t = unit(age / 7.0);
                    double ext = easeOut(t);
                    shockRing(g, bodyFloor.add(0, 0.18, 0), r * (0.25 + 0.85 * ext), 0.38 * (1.0 - 0.4 * t), soul, necro, a * (1.0 - 0.4 * t), 36);
                    shockRing(g, bodyFloor.add(0, 0.85, 0), r * (0.20 + 0.72 * ext), 0.22 * (1.0 - 0.5 * t), blueSoul, necro, a * (1.0 - 0.5 * t), 28);
                    // 8 charred-bone rib shards blasting radially outward
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI * 0.25;
                        Vec3 rad = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tang = new Vec3(-rad.z, 0, rad.x);
                        Vec3 sp = bodyFloor.add(rad.scale(r * (0.25 + 0.75 * ext))).add(0, 0.65 + 0.55 * Math.sin(t * Math.PI), 0);
                        fistBox(g, sp, rad, tang, UP, 0.10, 0.28, 0.12, 0x16121C, 0x2E283A, 0x4E445E, a * (1.0 - 0.6 * t));
                    }
                }
            }
        }
    }

    private static void drawWitherSkeleton(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                           Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, ClientRegions.Sample region,
                                           double age, double progress, double a, int flags, int targetId, int serial, float partial) {
        int ember = 0xFF5A2A, ash = 0x221E24, bright = 0xFFD0A8;
        switch (skill) {
            case "edge" -> { // Skill 1: Telegraph ring during windup -> DynamicWeaponTrail owns blade ribbon, ground shockRing marks AoE!
                double r = ClientRoster.number(area, "radius", 3.5);
                double innerR = ClientRoster.number(area, "innerRadius", 1.5);
                if (warning) {
                    // Subtle outer/inner ring telegraph + emerging charred obsidian magma rune sigil
                    shockRing(g, floor.add(0, .10, 0), r, .14, ember, ash, a * .62, 32);
                    shockRing(g, floor.add(0, .10, 0), innerR, .10, ember, ash, a * .48, 24);
                    shockRing(g, floor.add(0, .12, 0), innerR + (r - innerR) * progress, .12, bright, ember, a * .72, 28);
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.WITHER_GROUND_SIGIL,
                            floor.add(0, 0.04, 0), r * (0.62 + 0.38 * easeOut(progress)), age * 0.05,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * (0.35 + 0.45 * progress)), false);
                } else {
                    // DynamicWeaponTrail draws the live 360° blade-locked molten ribbon; textured charred sigil + burst ground it!
                    Vec3 ground = rigSocket(actor, RigSocketRegistry.GROUND, partial, floor);
                    shockRing(g, ground.add(0, .12, 0), r, .24, bright, ember, a * .92, 32);
                    shockRing(g, ground.add(0, .12, 0), innerR, .14, ember, ash, a * .70, 24);
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.WITHER_GROUND_SIGIL,
                            ground.add(0, 0.05, 0), r * 1.04, age * 0.06,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * 0.94), false);
                    if (age < 5.0) {
                        double bt = 1.0 - unit(age / 5.0);
                        TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.WITHER_IMPACT_BURST,
                                ground.add(0, 1.0, 0), 1.85 * (0.65 + 0.55 * (1.0 - bt)), (float) (age * 0.2),
                                TexturedVfxRenderer.tint(0xFFFFFF, a * bt * 0.85), true);
                    }
                }
            }
            case "sidestep" -> { // Skill 2: Defensive parry stance glint anchored to WeaponBase..WeaponTip (NO fake slash arc!)
                if (actor != null) {
                    Vec3 base = rigSocket(actor, RigSocketRegistry.WEAPON_BASE, partial, floor.add(0, 1.15, 0));
                    Vec3 tip = rigSocket(actor, RigSocketRegistry.WEAPON_TIP, partial, base.add(fwd.scale(1.1)));
                    g.line(base, tip, 0.045, tint(bright, a * 0.85));
                    g.line(base, tip, 0.095, tint(ember, a * 0.45));
                }
                Vec3 ground = rigSocket(actor, RigSocketRegistry.GROUND, partial, floor);
                shockArc(g, ground.add(0, .10, 0), fwd, side, 1.45, 0.95, .14, bright, ember, a * .72, 16);
            }
            case "parry_counter" -> { // Skill 2 counter: DynamicWeaponTrail owns riposte slash ribbon; ground arc marks 3.8-block cone!
                Vec3 ground = rigSocket(actor, RigSocketRegistry.GROUND, partial, floor);
                shockArc(g, ground.add(0, .12, 0), fwd, side, 3.4, 1.1, .24, bright, ember, a * .92, 20);
            }
            case "scabbard" -> { // Skill 3: Forward greatsword lance thrust wrapped in 3D black-flame & molten-amber spear cone!
                Vec3 bodyPos = actor != null ? actor.getPosition(partial) : floor;
                if (warning) {
                    Vec3 fallbackBase = bodyPos.add(0, 1.08, 0).add(fwd.scale(0.35));
                    Vec3 base = rigSocket(actor, RigSocketRegistry.WEAPON_BASE, partial, fallbackBase);
                    Vec3 tip = rigSocket(actor, RigSocketRegistry.WEAPON_TIP, partial, fallbackBase.add(fwd.scale(1.65)));
                    Vec3 spearTip = tip.add(fwd.scale(0.45));
                    Vec3 coneRear = base.subtract(fwd.scale(0.65));
                    // Blazing molten core + forward-pointing 4-faceted black-flame & ember lance cone (Row E Panel 2!)
                    g.line(coneRear, spearTip, 0.065, tint(bright, a * 0.96));
                    g.line(coneRear, spearTip, 0.14, tint(ember, a * 0.78));
                    for (int i = 0; i < 4 && g.quads.size() + 2 < g.limit; i++) {
                        double a0 = age * 0.65 + i * Math.PI * 0.5;
                        double a1 = a0 + Math.PI * 0.5;
                        Vec3 d0 = side.scale(Math.cos(a0) * 0.34).add(UP.scale(Math.sin(a0) * 0.34));
                        Vec3 d1 = side.scale(Math.cos(a1) * 0.34).add(UP.scale(Math.sin(a1) * 0.34));
                        int coneCol = (i % 2 == 0) ? tint(0x16121A, a * 0.82) : tint(ember, a * 0.72);
                        g.surface(coneRear.add(d0), coneRear.add(d1), spearTip, spearTip, coneCol, 0);
                    }
                    TexturedVfxRenderer.addDirectionalRibbon(TexturedVfxRenderer.WITHER_BLADE_TRAIL,
                            bodyPos.add(0, 1.0, 0).subtract(fwd.scale(1.8)), spearTip, side, 0.52,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * 0.92), true);
                    TexturedVfxRenderer.addDirectionalRibbon(TexturedVfxRenderer.WITHER_BLADE_TRAIL,
                            bodyPos.add(0, 1.0, 0).subtract(fwd.scale(1.8)), spearTip, UP, 0.44,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * 0.86), true);
                } else {
                    // Piercing arrival impact burst + scorched shock ring (Row E Panel 3!)
                    double r = ClientRoster.number(area, "radius", 2.6);
                    Vec3 ground = rigSocket(actor, RigSocketRegistry.GROUND, partial, floor);
                    shockRing(g, ground.add(0, .12, 0), r * easeOut(unit(.35 + age / 4.0)), .26, bright, ember, a * .92, 26);
                    if (age < 5.5) {
                        double bt = 1.0 - unit(age / 5.5);
                        TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.WITHER_IMPACT_BURST,
                                ground.add(fwd.scale(0.85)).add(0, 1.05, 0), 1.65 * (0.7 + 0.4 * (1.0 - bt)), (float) (age * 0.25),
                                TexturedVfxRenderer.tint(0xFFFFFF, a * bt * 0.92), true);
                    }
                }
            }
            case "sentence" -> { // Skill 4: Enlarged obsidian-ember held sword on caster -> giant Executioner Greatsword descends at locked enemy target!
                if (phase == Wire.CUE_WINDUP || (phase == Wire.CUE_CAST && region == null)) {
                    // Caster-side ONLY: NEVER draw an overhead execution sword above Wither Skeleton's head!
                    if (actor != null) {
                        double auraAlpha = phase == Wire.CUE_WINDUP ? a * Math.min(1.0, 0.35 + 0.85 * progress) : a * (1.0 - 0.45 * progress);
                        witherSkeletonHeldBladeAura(g, actor, age, auraAlpha, partial);
                        if (!warning || progress >= 0.40) {
                            double p = warning ? unit((progress - 0.40) / 0.60) : 1.0;
                            Vec3 ground = rigSocket(actor, RigSocketRegistry.GROUND, partial, actor.getPosition(partial));
                            Vec3 tipImpact = rigSocket(actor, RigSocketRegistry.WEAPON_TIP, partial, ground.add(fwd.scale(0.55)));
                            Vec3 feet = new Vec3(tipImpact.x, ground.y + 0.08, tipImpact.z);
                            shockRing(g, feet, 0.45 + 1.15 * easeOut(p), 0.16 * (1.0 - 0.4 * p), bright, ember, a * 0.88, 20);
                            Entity tgt = visibleTarget(targetId);
                            if (tgt != null) {
                                Vec3 tgtFeet = tgt.getPosition(partial).add(0, 0.08, 0);
                                Vec3 head = feet.lerp(tgtFeet, easeOut(p));
                                g.line(feet, head, 0.10, tint(ember, a * 0.82));
                                g.line(feet.add(0, 0.02, 0), head.add(0, 0.02, 0), 0.04, tint(0x6EEAE2, a * 0.85));
                            }
                        }
                    }
                    return;
                }
                if (region == null && (flags & Wire.CUE_TERMINAL) == 0) return;
                // Locked target region (or terminal residue at locked target's final impact spot): giant Executioner Greatsword!
                if (warning) {
                    targetBullseye(g, floor, age, ember, bright, a * .95);
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.WITHER_GROUND_SIGIL,
                            floor.add(0, 0.05, 0), 2.55 * (0.55 + 0.45 * easeOut(progress)), age * 0.08,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * (0.50 + 0.45 * progress)), false);
                    if (progress >= 0.38) {
                        double appear = unit((progress - 0.38) / 0.62);
                        executionBlade(g, floor, fwd, side, appear * 0.24, age, a * easeOut(Math.min(1.0, appear * 2.2)));
                    }
                } else {
                    double drop = (flags & Wire.CUE_TERMINAL) != 0 ? 1.0 : Math.min(1.0, 0.24 + age / 3.0);
                    executionBlade(g, floor, fwd, side, drop, age, a);
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.WITHER_GROUND_SIGIL,
                            floor.add(0, 0.06, 0), 2.85, age * 0.03,
                            TexturedVfxRenderer.tint(0xFFFFFF, a * 0.96), false);
                    if ((flags & Wire.CUE_TERMINAL) == 0 || progress < 0.45) {
                        shockRing(g, floor.add(0, .14, 0), 2.5 * easeOut(Math.min(1, .35 + age / 4.0)), .34, bright, ember, a * .96, 28);
                        TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.WITHER_IMPACT_BURST,
                                floor.add(0, 1.25, 0), 2.35, (float) (age * 0.15),
                                TexturedVfxRenderer.tint(0xFFFFFF, a * 0.90), true);
                    }
                }
            }
        }
    }

    private static void witherSkeletonHeldBladeAura(GpuSkillFx.Geometry g, Entity actor, double age, double a, float partial) {
        if (a < 0.02 || g.quads.size() >= g.limit) return;
        boolean right = !(actor instanceof net.minecraft.world.entity.LivingEntity living)
                || living.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        Vec3 pos = actor.getPosition(partial);
        Vec3 hilt = rigSocket(actor, RigSocketRegistry.WEAPON_BASE, partial,
                pos.add(PlayerActions.weaponOffset(actor.getId(), right, false, partial)));
        Vec3 rawTip = rigSocket(actor, RigSocketRegistry.WEAPON_TIP, partial,
                pos.add(PlayerActions.weaponOffset(actor.getId(), right, true, partial)));
        Vec3 bladeDir = rawTip.subtract(hilt);
        if (bladeDir.lengthSqr() < 1e-5) return;
        Vec3 fwd = bladeDir.normalize();
        Vec3 side = fwd.cross(UP);
        if (side.lengthSqr() < 1e-5) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(fwd).normalize();
        // RigSocketRegistry already scales WeaponTip during sentence; ensure minimum enlarged reach cleanly
        double len = Math.max(2.25, bladeDir.length());
        Vec3 tip = hilt.add(fwd.scale(len));
        // Dark-obsidian sheath flanking the enlarged blade (material=0 matte obsidian) + blazing soul-ember aura!
        int obsDark = tint(0x130F18, a * 0.92), obsLit = tint(0x2B2434, a * 0.90);
        Vec3 mid = hilt.lerp(tip, 0.55);
        double wH = 0.095, wM = 0.125;
        g.surface(hilt.subtract(side.scale(wH)), hilt.add(side.scale(wH)),
                mid.add(side.scale(wM)), mid.subtract(side.scale(wM)), obsDark, 0);
        g.surface(mid.subtract(side.scale(wM)), mid.add(side.scale(wM)),
                tip, tip, obsLit, 0);
        g.surface(hilt.subtract(up.scale(wH)), hilt.add(up.scale(wH)),
                mid.add(up.scale(wM)), mid.subtract(up.scale(wM)), obsLit, 0);
        g.surface(mid.subtract(up.scale(wM)), mid.add(up.scale(wM)),
                tip, tip, obsDark, 0);
        // Blazing soul-ember core + cyan soul-fire edge wisps wrapping hilt -> tip
        g.line(hilt, tip, 0.055, tint(0xFF5A2A, a * 0.92));
        g.line(hilt.lerp(tip, 0.12), tip, 0.025, tint(0xFFD0A8, a * 0.95));
        for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
            double ang0 = age * 0.45 + i * Math.PI * 2.0 / 3.0;
            Vec3 prev = null;
            for (int s = 0; s <= 5; s++) {
                double f = s / 5.0;
                double ang = ang0 + f * 3.8;
                double rad = 0.14 * Math.sin(f * Math.PI) + 0.04;
                Vec3 pt = hilt.lerp(tip, f).add(side.scale(Math.cos(ang) * rad)).add(up.scale(Math.sin(ang) * rad));
                if (prev != null) {
                    g.line(prev, pt, 0.026, tint(i == 0 ? 0x6EEAE2 : 0xFF5A2A, a * (0.55 + 0.4 * f)));
                }
                prev = pt;
            }
        }
    }

    private static void drawZombie(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                   Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int rot = 0x5E8A38, toxic = 0x8CFF4A, dark = 0x26341E, bone = 0xC8CCA8;
        int blood = 0xB81822, bloodBright = 0xE63038, bloodDark = 0x42060A;
        switch (skill) {
            case "frenzy" -> { // Passive blood-green life-steal wisp arcing back into Zombie's chest!
                Vec3 chest = actor != null
                        ? rigSocket(actor, RigSocketRegistry.CHEST, partial, actor.getPosition(partial).add(0, 1.05, 0))
                        : floor.add(0, 1.05, 0);
                double t = unit(age / 5.5);
                Vec3 start = floor.add(0, 0.92, 0);
                if (start.distanceToSqr(chest) > 0.25) {
                    Vec3 wisp = start.lerp(chest, easeOut(t)).add(0, Math.sin(t * Math.PI) * 0.34, 0);
                    crystal(g, wisp, 0.13, 0.16, toxic, a * (1.0 - 0.3 * t), 2);
                    g.line(start.lerp(chest, Math.max(0.0, easeOut(t) - 0.22)), wisp, 0.048, tint(bloodBright, a * 0.88));
                }
                shockRing(g, chest, 0.36 * easeOut(t), 0.07, toxic, rot, a * (1.0 - 0.5 * t), 14);
            }
            case "lunge" -> { // Q (破障尸噬 — Ref Fig 2-3 Q-2/Q-3): Ferocious X-crossed toxic-green & blood-red twin claw slashes + exploding grey/mossy stone rubble!
                double r = ClientRoster.number(area, "radius", 2.4);
                Vec3 mid = floor.add(0, 1.05, 0);
                double t = unit(age / 8.5);
                // X-crossed diagonal claw slashes (toxic rot-green & dried blood-red)!
                slashRibbon(g, mid.add(fwd.scale(0.62)), fwd, side, r * 0.92, 0.52, -1.25, 1.12, 0.48, toxic, bloodBright, a * 0.98, 18);
                slashRibbon(g, mid.add(fwd.scale(0.62)), fwd, side, r * 0.92, 0.52, -1.12, 1.25, -0.48, blood, toxic, a * 0.98, 18);
                // Snapping undead jaw bite wave in front!
                shockArc(g, mid.add(fwd.scale(0.42)), fwd, side, r * 0.94, 1.05, 0.24, toxic, bloodBright, a * 0.92, 20);
                // 12 exploding grey cobblestone & mossy-green fractured rock chunks blasting forward & outward (Ref Fig 2-3 Q-2)!
                for (int i = 0; i < 12 && g.quads.size() + 8 < g.limit; i++) {
                    int s = (i & 1) == 0 ? 1 : -1;
                    double seed = i * 1.73 + 0.4;
                    double fwdDist = 0.65 + (0.65 + (i % 4) * 0.42) * easeOut(t);
                    double sideDist = s * (0.22 + (0.35 + (i % 3) * 0.46) * easeOut(t));
                    double arcY = 0.38 + (0.55 + (i % 3) * 0.36) * Math.sin(t * Math.PI * 0.92) - 0.52 * t * t;
                    Vec3 rockPos = floor.add(fwd.scale(fwdDist)).add(side.scale(sideDist)).add(0, Math.max(0.12, arcY), 0);
                    double tumble = seed + t * 2.6 * s;
                    Vec3 rf = sweep(fwd, side, tumble);
                    Vec3 rr = rightOf(rf);
                    double sz = 0.11 + (i % 3) * 0.045;
                    boolean mossy = (i % 3) == 0;
                    fistBox(g, rockPos, rf, rr, UP, sz, sz * 1.15, sz * 0.95,
                            mossy ? 0x2F4624 : 0x484E52,
                            mossy ? 0x5B8638 : 0x7A8288,
                            mossy ? 0x8CFF4A : 0xAEB6BC,
                            a * (1.0 - 0.42 * t));
                    if ((i & 1) == 0) {
                        crystal(g, rockPos.add(0, sz * 0.9, 0), 0.075, 0.11, toxic, a * (0.92 - 0.55 * t), 2);
                    }
                }
                // Ground stone-shatter crater ring + toxic-green plague splatter!
                shockRing(g, floor.add(fwd.scale(0.85)).add(0, 0.08, 0), r * 0.88 * easeOut(Math.min(1.0, 0.35 + age / 4.0)),
                        0.24, toxic, 0x6A7276, a * 0.90, 24);
                shockRing(g, floor.add(0, 0.10, 0), r * easeOut(Math.min(1.0, 0.35 + age / 3.5)), 0.18, toxic, blood, a * 0.86, 22);
            }
            case "rend" -> { // W (掘墓鬼爪): 0.75s readable blood-palm raise & cracked crimson earth -> ONE GIANT 5-FINGER UNDEAD CLAW!
                double r = ClientRoster.number(area, "radius", 1.8);
                if (warning) {
                    double p = unit(progress);
                    if (actor != null) {
                        Vec3 casterFeet = actor.getPosition(partial).add(0, 0.06, 0);
                        Vec3 palmPos = rigSocket(actor, RigSocketRegistry.RIGHT_HAND, partial,
                                casterFeet.add(0, 1.35, 0).add(fwd.scale(0.32)));
                        crystal(g, palmPos, 0.20, 0.28, bloodBright, a * 0.96, 2);
                        // Dripping blood droplets from raised right claw (Ref Fig 2-3 W-1)
                        for (int d = 0; d < 3; d++) {
                            double dropT = (p * 2.4 + d * 0.33) % 1.0;
                            Vec3 drop = palmPos.add((d - 1) * 0.06, -dropT * 0.75, 0);
                            crystal(g, drop, 0.055, 0.095, bloodBright, a * (1.0 - dropT * 0.7), 2);
                        }
                        if (p > 0.62) {
                            double slamT = unit((p - 0.62) / 0.38);
                            shockRing(g, casterFeet, 0.35 + 1.15 * easeOut(slamT), 0.18, bloodBright, blood, a * (1.0 - 0.25 * slamT), 20);
                            Vec3 veinHead = casterFeet.lerp(floor, easeOut(slamT));
                            g.line(casterFeet.add(0, 0.05, 0), veinHead.add(0, 0.05, 0), 0.10, tint(blood, a * 0.90));
                            g.line(casterFeet.add(0, 0.06, 0), veinHead.add(0, 0.06, 0), 0.042, tint(bloodBright, a * 0.96));
                        }
                    }
                    // Crimson blood-cracked fissures + broken dark-stone crust across the 1.8m zone!
                    shockRing(g, floor.add(0, 0.08, 0), r, 0.18, bloodBright, bloodDark, a * 0.92, 26);
                    shockRing(g, floor.add(0, 0.06, 0), r * (0.30 + 0.65 * p), 0.12, bloodBright, blood, a * 0.80, 22);
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI * 0.25 + 0.20;
                        Vec3 crackMid = floor.add(Math.cos(ang + 0.12) * r * 0.45 * p, 0.06, Math.sin(ang + 0.12) * r * 0.45 * p);
                        Vec3 crackEnd = floor.add(Math.cos(ang) * r * (0.35 + 0.65 * p), 0.06, Math.sin(ang) * r * (0.35 + 0.65 * p));
                        g.line(floor.add(0, 0.06, 0), crackMid, 0.085, tint(bloodBright, a * 0.94));
                        g.line(crackMid, crackEnd, 0.062, tint(blood, a * 0.90));
                    }
                } else {
                    // ONE MASSIVE rotting stone-and-flesh undead claw erupting vertically right from the center & clenching 5 fingers inward!
                    double rise = easeOut(Math.min(1.0, 0.28 + age / 3.5));
                    double clench = easeOut(Math.clamp((age - 1.5) / 4.8, 0.0, 1.0));
                    Vec3 wrist = floor.add(0, 0.85 * rise, 0);
                    Vec3 palm = floor.add(0, 1.42 * rise, 0);
                    matteBoneStake(g, floor, new Vec3(0.04, 1.0, -0.02), 1.45 * rise, 0.44, rot, dark, a);
                    fistBox(g, palm, fwd, side, UP, 0.34, 0.38, 0.28 * rise, dark, rot, bone, a * 0.98);
                    for (int f = 0; f < 5 && g.quads.size() < g.limit; f++) {
                        double ang = f * (Math.PI * 2.0 / 5.0) + 0.32;
                        Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        double openSpread = 1.12 * (1.0 - 0.68 * clench) + 0.18;
                        Vec3 knuckle = palm.add(radial.scale(0.38)).add(0, -0.06, 0);
                        Vec3 midJoint = knuckle.add(radial.scale(openSpread * 0.68)).add(0, (0.82 - 0.18 * clench) * rise, 0);
                        Vec3 clawTip = midJoint.subtract(radial.scale(0.15 + 0.68 * clench)).add(0, (0.58 - 0.44 * clench) * rise, 0);
                        matteBoneStake(g, knuckle, midJoint.subtract(knuckle), midJoint.distanceTo(knuckle), 0.19, bone, rot, a);
                        matteBoneStake(g, midJoint, clawTip.subtract(midJoint), clawTip.distanceTo(midJoint), 0.14, bloodBright, bloodDark, a);
                    }
                    // Erupting graveyard soil & rock chunks around the wrist!
                    for (int i = 0; i < 8 && g.quads.size() + 6 < g.limit; i++) {
                        double ang = i * Math.PI * 0.25 + 0.15;
                        double dist = 0.55 + 0.85 * (1.0 - 0.45 * clench);
                        Vec3 clod = floor.add(Math.cos(ang) * dist, 0.18 + 0.28 * Math.sin(rise * Math.PI * 0.7), Math.sin(ang) * dist);
                        Vec3 rf = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        fistBox(g, clod, rf, rightOf(rf), UP, 0.14, 0.16, 0.12, 0x2B2420, 0x4A3E38, 0x6A5C54, a * 0.92);
                        g.line(clod, wrist, 0.058, tint(bloodBright, a * (0.85 - 0.35 * clench)));
                    }
                    shockRing(g, floor.add(0, 0.10, 0), r * (1.0 - 0.25 * clench), 0.22, bloodBright, blood, a * 0.92, 24);
                }
            }
            case "ironhide" -> { // E (腐甲奔袭 — Ref Fig 2-4 E-1): 0.35s chest-pounding windup converging 4 outer iron-moss plates!
                Vec3 liveBase = actor != null ? actor.getPosition(partial) : floor;
                Vec3 center = actor != null
                        ? rigSocket(actor, RigSocketRegistry.CHEST, partial, liveBase.add(0, 1.06, 0))
                        : floor.add(0, 1.06, 0);
                double converge = warning ? (0.98 - 0.28 * easeOut(unit(progress))) : 0.68;
                for (int i = 0; i < 4; i++) {
                    double ang = i * Math.PI * 0.5 + 0.785;
                    Vec3 dir = sweep(fwd, side, ang);
                    Vec3 tangent = rightOf(dir);
                    Vec3 platePos = center.add(dir.scale(converge)).add(0, (i % 2 == 0 ? 0.10 : -0.08), 0);
                    fistBox(g, platePos, dir, tangent, UP, 0.06, 0.25, 0.32, 0x262C24, 0x4A5644, 0x728A62, a * 0.95);
                    crystal(g, platePos.add(dir.scale(0.08)), 0.09, 0.14, toxic, a * 0.88, 2);
                }
                shockRing(g, liveBase.add(0, 0.10, 0), (warning ? 0.65 + 0.55 * progress : 1.25 * easeOut(Math.min(1.0, age / 4.0))),
                        0.18, toxic, dark, a * 0.90, 22);
            }
            case "carrion" -> { // R (不灭尸潮 — Ref Fig 2-4 R-1/R-2):
                // Windup: Blazing toxic-green ghost-fire on Zombie's body + glowing green skull ground sigils!
                // Release: Realistic 3D Gothic cross tombstones, 10+ articulated zombie hands, & violent terrain shatter chunks!
                double len = ClientRoster.number(area, "length", 6.5);
                double halfW = ClientRoster.number(area, "radius", 0.8);
                Vec3 liveBase = actor != null ? actor.getPosition(partial) : floor;
                if (warning) {
                    double p = unit(progress);
                    // 1) Blazing toxic-green ghost-flames swirling up Zombie's body, shoulders, head & claws (Ref Fig 2-4 R-1)!
                    Vec3 chestPos = actor != null
                            ? rigSocket(actor, RigSocketRegistry.CHEST, partial, liveBase.add(0, 0.92, 0))
                            : liveBase.add(0, 0.92, 0);
                    Vec3 headPos = actor != null
                            ? rigSocket(actor, RigSocketRegistry.HEAD, partial, liveBase.add(0, 1.42, 0))
                            : liveBase.add(0, 1.42, 0);
                    for (int f = 0; f < 10 && g.quads.size() + 6 < g.limit; f++) {
                        double cyc = (age * 0.16 + f * 0.13) % 1.0;
                        double ang = f * (Math.PI * 2.0 / 10.0) + age * 0.22;
                        double rad = 0.34 + 0.18 * (f % 2);
                        Vec3 flameBase = chestPos.add(Math.cos(ang) * rad, -0.18 + cyc * 0.78, Math.sin(ang) * rad);
                        Vec3 flameTip = flameBase.add(Math.sin(age * 0.4 + f) * 0.08, 0.38 + 0.28 * (1.0 - cyc), Math.cos(age * 0.4 + f) * 0.08);
                        g.line(flameBase, flameTip, 0.12 * (1.0 - 0.55 * cyc), tint(0x286E22, a * 0.88));
                        g.line(flameBase, flameTip, 0.055 * (1.0 - 0.45 * cyc), tint(toxic, a * 0.98));
                        crystal(g, flameBase.lerp(flameTip, 0.45), 0.10 * (1.0 - 0.4 * cyc), 0.20, toxic, a * 0.92, 2);
                    }
                    crystal(g, headPos.add(0, 0.26, 0), 0.22, 0.36, toxic, a * (0.75 + 0.25 * p), 2);
                    shockRing(g, liveBase.add(0, 0.08, 0), 1.05 + 0.25 * Math.sin(age * 0.6), 0.18, toxic, dark, a * 0.92, 22);

                    // 2) Glowing necrotic-green skull ground sigils under Zombie & sequentially down the 6.5m lane (Ref Fig 2-4 R-1)!
                    double yaw = Math.atan2(fwd.x, fwd.z);
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.ZOMBIE_SKULL_SIGIL,
                            liveBase.add(0, 0.055, 0), 1.15, yaw,
                            TexturedVfxRenderer.tint(0x9EFF58, a * 0.95), true);
                    double laneExt = len * (0.28 + 0.72 * p);
                    energyLane(g, floor, fwd, side, laneExt, halfW, 0.15, dark, rot, toxic, a * 0.86);
                    for (int k = 1; k <= 3; k++) {
                        double skullAppear = unit((p - (k - 1) * 0.24) / 0.32);
                        if (skullAppear > 0.02) {
                            Vec3 skullPt = floor.add(fwd.scale(len * (k * 0.24))).add(0, 0.06, 0);
                            TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.ZOMBIE_SKULL_SIGIL,
                                    skullPt, 0.68 * (0.75 + 0.25 * skullAppear), yaw,
                                    TexturedVfxRenderer.tint(0x9EFF58, a * skullAppear * 0.96), true);
                        }
                    }
                } else {
                    // Release Climax (Ref Fig 2-4 R-2): Erupting Gothic tombstones + 10 rotten zombie hands + exploding terrain clods!
                    double ext = easeOut(Math.min(1.0, 0.35 + age / 4.5));
                    double rise = easeOut(Math.min(1.0, 0.25 + age / 3.2));
                    double burstT = unit(age / 14.0);
                    energyLane(g, floor, fwd, side, len * ext, halfW * 1.08, 0.20, dark, rot, toxic, a * 0.94);

                    // 5 weathered 3D Gothic cross tombstones erupting at staggered angles along the graveyard lane!
                    for (int i = 1; i <= 5 && g.quads.size() + 24 < g.limit; i++) {
                        double d = len * ext * (i / 5.4);
                        int s = (i & 1) == 0 ? 1 : -1;
                        double lat = s * halfW * (i == 3 ? 0.15 : 0.52);
                        Vec3 tombBase = floor.add(fwd.scale(d)).add(side.scale(lat));
                        Vec3 tombFwd = sweep(fwd, side, s * 0.22 + (i - 3) * 0.08);
                        gothicTombstone3D(g, tombBase, tombFwd, (0.88 + (i % 2) * 0.20) * rise, a * 0.98);
                    }

                    // 10 articulated rotten green-grey zombie forearms & 5-fingered hands clawing upward out of torn soil!
                    for (int hIdx = 0; hIdx < 10 && g.quads.size() + 14 < g.limit; hIdx++) {
                        double d = 0.55 + (len * ext - 0.75) * (hIdx / 9.0);
                        double lat = Math.sin(hIdx * 2.35 + 0.6) * (halfW * 0.78);
                        Vec3 handBase = floor.add(fwd.scale(d)).add(side.scale(lat));
                        Vec3 reachDir = sweep(fwd, side, Math.cos(hIdx * 1.9) * 0.85);
                        double clawWave = 0.45 + 0.45 * Math.sin(age * 0.42 + hIdx * 1.3);
                        rottenZombieHand3D(g, handBase, reachDir, (0.72 + (hIdx % 3) * 0.16) * rise, clawWave, a * 0.96);
                        // Necrotic green ghost-fire wisp rising around each erupted grave hand
                        if ((hIdx & 1) == 0) {
                            double wispY = 0.25 + ((age * 0.12 + hIdx * 0.2) % 1.0) * 0.95;
                            crystal(g, handBase.add(0, wispY, 0), 0.085, 0.16, toxic, a * 0.82, 2);
                        }
                    }

                    // 16 explosive terrain-shatter dirt & stone blocks blasting upward along the fissure wave!
                    for (int c = 0; c < 16 && g.quads.size() + 8 < g.limit; c++) {
                        double seed = c * 2.17 + 0.3;
                        double d = 0.4 + (len * ext) * ((c + 0.5) / 16.0);
                        int s = (c & 1) == 0 ? 1 : -1;
                        double lat = s * (0.18 + (c % 4) * 0.26 + 0.55 * burstT);
                        double arcH = 0.22 + (0.65 + (c % 3) * 0.42) * Math.sin(Math.min(1.0, burstT * 1.25) * Math.PI) * (1.0 - 0.25 * burstT);
                        Vec3 clodPos = floor.add(fwd.scale(d)).add(side.scale(lat)).add(0, Math.max(0.08, arcH), 0);
                        Vec3 cf = sweep(fwd, side, seed + burstT * 3.1 * s);
                        double sz = 0.10 + (c % 3) * 0.045;
                        boolean stoneChunk = (c % 3) != 0;
                        fistBox(g, clodPos, cf, rightOf(cf), UP, sz, sz * 1.15, sz * 0.90,
                                stoneChunk ? 0x343A38 : 0x2A2018,
                                stoneChunk ? 0x5E6862 : 0x4C3A2B,
                                stoneChunk ? 0x869288 : 0x688E3E,
                                a * (1.0 - 0.35 * burstT));
                    }
                    shockRing(g, floor.add(fwd.scale(len * ext * 0.85)).add(0, 0.10, 0),
                            halfW * 1.45, 0.24, toxic, rot, a * 0.88, 22);
                }
            }
        }
    }

    /** Multi-part 3D weathered Gothic graveyard tombstone (pedestal + stone stele + stepped arch cap + engraved cross). */
    private static void gothicTombstone3D(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, double scale, double alpha) {
        if (alpha < 0.02 || scale < 0.08) return;
        Vec3 f = flatDir(fwd);
        Vec3 r = rightOf(f);
        // Heavy mossy stone plinth base
        fistBox(g, base.add(0, 0.11 * scale, 0), f, r, UP, 0.14 * scale, 0.30 * scale, 0.11 * scale,
                0x262C28, 0x424C44, 0x5E6E5E, alpha);
        // Main weathered slate tombstone stele
        Vec3 bodyCenter = base.add(0, 0.56 * scale, 0);
        fistBox(g, bodyCenter, f, r, UP, 0.095 * scale, 0.24 * scale, 0.36 * scale,
                0x323A36, 0x56625B, 0x7E8C82, alpha);
        // Stepped Gothic crown cap
        fistBox(g, base.add(0, 0.98 * scale, 0), f, r, UP, 0.085 * scale, 0.16 * scale, 0.08 * scale,
                0x38423C, 0x627066, 0x8FA092, alpha);
        // Engraved dark-green glowing cross on front & back faces
        for (int face : new int[]{-1, 1}) {
            Vec3 front = bodyCenter.add(f.scale(face * 0.102 * scale));
            g.line(front.add(0, -0.20 * scale, 0), front.add(0, 0.22 * scale, 0), 0.036 * scale, tint(0x1E2620, alpha * 0.96));
            g.line(front.subtract(r.scale(0.13 * scale)).add(0, 0.07 * scale, 0),
                    front.add(r.scale(0.13 * scale)).add(0, 0.07 * scale, 0), 0.036 * scale, tint(0x1E2620, alpha * 0.96));
            g.line(front.add(0, -0.18 * scale, 0), front.add(0, 0.20 * scale, 0), 0.015 * scale, tint(0x8CFF4A, alpha * 0.75));
        }
    }

    /** Articulated rotten green-grey undead forearm & 5-fingered hand clawing upward out of torn soil (Ref Fig 2-4 R-2). */
    private static void rottenZombieHand3D(GpuSkillFx.Geometry g, Vec3 base, Vec3 reachDir, double height, double curl, double alpha) {
        if (alpha < 0.02 || height < 0.08) return;
        Vec3 f = flatDir(reachDir);
        Vec3 r = rightOf(f);
        Vec3 forearm = base.add(0, height * 0.34, 0);
        Vec3 palm = base.add(f.scale(0.08 * curl)).add(0, height * 0.72, 0);
        fistBox(g, forearm, f, r, UP, 0.085, 0.095, height * 0.35, 0x24341E, 0x466836, 0x6A9252, alpha);
        fistBox(g, palm, f, r, UP, 0.075, 0.135, 0.12, 0x2C3E24, 0x547A40, 0x7CA662, alpha);
        int fingerCol = tint(0x7BA464, alpha * 0.98);
        int nailCol = tint(0xC8CCA8, alpha * 0.95);
        for (int i = 0; i < 4 && g.quads.size() + 2 < g.limit; i++) {
            double off = (i - 1.5) * 0.068;
            Vec3 kn = palm.add(r.scale(off)).add(0, 0.10, 0);
            Vec3 mid = kn.add(f.scale(0.06 + 0.08 * curl)).add(0, 0.14 * (1.0 - 0.25 * curl), 0);
            Vec3 tip = mid.add(f.scale(0.09 + 0.09 * curl)).add(0, 0.07 - 0.11 * curl, 0);
            g.line(kn, mid, 0.036, fingerCol);
            g.line(mid, tip, 0.026, nailCol);
        }
        Vec3 thBase = palm.add(r.scale(-0.14)).add(0, 0.02, 0);
        Vec3 thTip = thBase.add(f.scale(0.11 + 0.08 * curl)).add(r.scale(0.06)).add(0, 0.08, 0);
        g.line(thBase, thTip, 0.034, fingerCol);
    }

    private static void drawZombifiedPiglin(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                            Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, ClientRegions.Sample region,
                                            double age, double progress, double a, int flags, int targetId, float partial) {
        int blood = 0xE83238, gold = 0xF5B82E, bright = 0xFFE6A8, dark = 0x260A0E;
        switch (skill) {
            case "feud_return" -> { // Passive grudge kill reward: golden coin & molten ember fountain burst!
                double t = unit(age / 7.5);
                shockRing(g, floor.add(0, 0.12, 0), 1.35 * easeOut(t), 0.22 * (1.0 - 0.4 * t), bright, gold, a * 0.95, 22);
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    double ang = i * (Math.PI * 0.25) + 0.2;
                    double rad = 0.28 + 1.15 * easeOut(t);
                    double h = 0.95 + 1.15 * Math.sin(t * Math.PI) - 0.45 * t * t;
                    Vec3 coin = floor.add(Math.cos(ang) * rad, Math.max(0.15, h), Math.sin(ang) * rad);
                    Vec3 normal = new Vec3(Math.cos(age * 0.9 + i), 0.35, Math.sin(age * 0.9 + i)).normalize();
                    g.ring(coin, normal, 0.14, 0.048, tint(gold, a * (1.0 - 0.4 * t)), 12);
                    crystal(g, coin, 0.07, 0.07, bright, a * (1.0 - 0.4 * t), 2);
                }
            }
            case "sword" -> { // Q (讨债重斩): Heavy 80-deg molten-gold & crimson crescent cleave wave + armor-shatter shards!
                double len = ClientRoster.number(area, "length", 3.6);
                double ang = Math.toRadians(ClientRoster.number(area, "angle", 80) * 0.5);
                Vec3 mid = floor.add(0, 1.1, 0);
                slashRibbon(g, mid, fwd, side, len * 0.96, 0.62, -ang, ang, 0.14, gold, bright, a, 20);
                slashRibbon(g, mid.add(0, 0.14, 0), fwd, side, len * 0.86, 0.38, -ang, ang, -0.10, blood, gold, a * 0.88, 18);
                shockArc(g, floor.add(0, 0.12, 0), fwd, side, len, ang, 0.22, bright, blood, a * 0.90, 20);
                for (int i = -1; i <= 1; i++) {
                    Vec3 shardDir = sweep(fwd, side, i * 0.45);
                    Vec3 shardPos = mid.add(shardDir.scale(len * 0.72));
                    crystal(g, shardPos, 0.12, 0.22, i == 0 ? bright : gold, a * 0.88, 2);
                }
            }
            case "rally" -> { // W (赤目怒嚎): Roaring 4.5m crimson-gold taunt shockwave + glowing red-eye war emblem!
                double r = ClientRoster.number(area, "radius", 4.5);
                double ext = easeOut(Math.min(1.0, 0.3 + age / 4.5));
                shockRing(g, floor.add(0, 0.14, 0), r * ext, 0.30, bright, blood, a * 0.94, 34);
                shockRing(g, floor.add(0, 0.95, 0), r * 0.72 * ext, 0.18, gold, blood, a * 0.84, 28);
                Vec3 brow = floor.add(0, 2.28, 0);
                g.line(brow.subtract(side.scale(0.45)), brow.add(side.scale(0.45)), 0.14, tint(blood, a * 0.95));
                crystal(g, brow, 0.15, 0.24, bright, a * 0.96, 2);
            }
            case "drag" -> { // Skill 3 (索命金链): Left-arm 3D interlocking molten-gold chain binding target's outstretched pressed-together wrists!
                Vec3 hand;
                if (actor != null) {
                    hand = rigSocket(actor, RigSocketRegistry.LEFT_HAND, partial,
                            actor.getPosition(partial).add(rightOf(fwd).scale(-0.34)).add(0, 1.12, 0));
                } else {
                    hand = floor.add(rightOf(fwd).scale(-0.34)).add(0, 1.12, 0);
                }
                Entity targetEntity = visibleTarget(targetId);

                Vec3 chainEnd = null;
                if (targetEntity != null) {
                    // Lock target's outstretched wrists together on L5 & attach molten-gold chain directly to bound wrists!
                    if (age < 4.5) {
                        markWristShackled(targetEntity.getId(), 1550.0);
                    }
                    chainEnd = boundWristsAnchor(targetEntity, partial);
                } else if (targetId < 0 && actor != null && floor.distanceToSqr(actor.getPosition(partial)) > 1.2 * 1.2) {
                    double reel = easeOut(unit(age / 12.0));
                    chainEnd = floor.add(0, 0.98, 0).lerp(hand.add(fwd.scale(1.1)), reel);
                }
                if (chainEnd != null && hand.distanceToSqr(chainEnd) > 0.22 * 0.22) {
                    double sag = 0.26 * (1.0 - easeOut(unit(age / 5.0))) + 0.03;
                    metalChain3D(g, hand, chainEnd, 0.34, sag, 0x3A2212, 0xC8962E, 0xFFF0B0, a * 0.98);
                    // Molten gold coil wrap around target's bound wrists
                    shockRing(g, chainEnd, 0.19, 0.055, 0xFFF2B8, 0xE83238, a * 0.95, 16);
                }
            }
            case "warrant" -> { // Skill 4 (血债屠营阵): Windup 0->R grudge runes & rising embers -> live-follow spin ribbons -> decelerating recovery cleave!
                double r = ClientRoster.number(area, "radius", 4.0);
                Vec3 liveFloor = actor != null ? actor.getPosition(partial).add(0, 0.06, 0) : floor;
                if (warning) {
                    // Windup: crimson-gold grudge runes ignite outward (0 -> R) and spiral embers rise into the coiled blade!
                    double grow = easeOut(unit(progress));
                    double growR = Math.max(0.25, r * grow);
                    shockRing(g, liveFloor.add(0, 0.06, 0), growR, 0.16, gold, blood, a * 0.85, 28);
                    for (int i = 0; i < 6; i++) {
                        double ang = i * Math.PI / 3.0 + progress * 0.35;
                        Vec3 ray = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        g.line(liveFloor.add(0, 0.05, 0), liveFloor.add(ray.scale(growR)).add(0, 0.05, 0), 0.045, tint(gold, a * 0.78));
                    }
                    Vec3 bladeTarget = actor != null
                            ? actor.getPosition(partial).add(PlayerActions.weaponOffset(actor.getId(), true, true, partial))
                            : liveFloor.add(0, 1.1, 0);
                    for (int i = 0; i < 8; i++) {
                        double spiralT = (progress * 1.4 + i * 0.125) % 1.0;
                        double ang = i * Math.PI * 0.25 + spiralT * Math.PI * 2.2;
                        double rad = (1.0 - spiralT * 0.72) * Math.max(0.75, growR * 0.78);
                        Vec3 groundPt = liveFloor.add(Math.cos(ang) * rad, 0.06, Math.sin(ang) * rad);
                        Vec3 emberPos = groundPt.lerp(bladeTarget, ease(spiralT));
                        Vec3 prevPos = groundPt.lerp(bladeTarget, Math.max(0.0, ease(spiralT) - 0.12));
                        g.line(prevPos, emberPos, 0.036, tint((i & 1) == 0 ? bright : blood, a * (0.45 + 0.55 * spiralT)));
                    }
                    return;
                }
                if (phase == Wire.CUE_CAST && region == null) return; // Active spin VFX is driven by live follow region / terminal residue
                if ((flags & Wire.CUE_TERMINAL) != 0) {
                    // Recovery tail: decelerating final outward blood-gold cleave shockwave as ground sigil fades smoothly
                    double recT = unit(progress);
                    double expand = easeOut(recT);
                    double decelYaw = -age * 0.62 * (1.0 - 0.55 * expand);
                    Vec3 recFwd = new Vec3(Math.cos(decelYaw), 0, Math.sin(decelYaw));
                    Vec3 recSide = rightOf(recFwd);
                    slashRibbon(g, liveFloor.add(0, 1.06, 0), recFwd, recSide, r * (0.94 + 0.18 * expand), 0.36 * (1.0 - 0.5 * recT),
                            -1.45, 0.35, 0.05, gold, bright, a * 0.85, 16);
                    shockRing(g, liveFloor.add(0, 0.10, 0), r * (0.72 + 0.42 * expand), 0.26 * (1.0 - 0.45 * recT), bright, blood, a * 0.88, 32);
                    return;
                }
                // Active 360° whirlwind spin: live body spin + twin crimson-gold helical blade ribbons connected to ground rim!
                double spin = -age * 0.62;
                Vec3 spinFwd = new Vec3(Math.cos(spin), 0, Math.sin(spin));
                Vec3 spinSide = rightOf(spinFwd);
                double fadeEnv = region != null && region.remaining() <= 8 ? Math.clamp(region.remaining() / 8.0, 0.15, 1.0) : 1.0;
                double va = a * fadeEnv;
                slashRibbon(g, liveFloor.add(0, 1.08, 0), spinFwd, spinSide, r * 0.92, 0.44, -1.35, 0.25, 0.06, gold, bright, va * 0.88, 18);
                slashRibbon(g, liveFloor.add(0, 1.18, 0), spinFwd.scale(-1), spinSide.scale(-1), r * 0.82, 0.32, -1.15, 0.15, -0.06, blood, gold, va * 0.70, 16);
                // Helical ribbons connecting spinning blades cleanly down to the moving ground arena rim
                for (int arm = 0; arm < 2; arm++) {
                    double baseAng = spin + arm * Math.PI;
                    Vec3 prevPt = null;
                    for (int s = 0; s <= 6; s++) {
                        double frac = s / 6.0;
                        double h = 1.12 * (1.0 - frac) + 0.10 * frac;
                        double rad = r * (0.62 + 0.36 * frac);
                        double theta = baseAng - frac * 1.05;
                        Vec3 pt = liveFloor.add(Math.cos(theta) * rad, h, Math.sin(theta) * rad);
                        if (prevPt != null) {
                            g.line(prevPt, pt, 0.055 * (1.0 - 0.35 * frac), tint(arm == 0 ? gold : blood, va * 0.78));
                            g.line(prevPt, pt, 0.022, tint(bright, va * 0.72));
                        }
                        prevPt = pt;
                    }
                }
                shockRing(g, liveFloor.add(0, 0.08, 0), r, 0.20, gold, blood, va * 0.82, 32);
                // Crimson-gold lifesteal ribbons draining from nearby grudge-marked enemies back into Zombified Piglin's chest!
                ClientLevel level = Minecraft.getInstance().level;
                if (level != null && actor != null) {
                    Vec3 selfChest = rigSocket(actor, RigSocketRegistry.CHEST, partial, liveFloor.add(0, 1.12, 0));
                    int drawn = 0;
                    for (Entity raw : level.getEntities(actor, actor.getBoundingBox().inflate(r + 0.6))) {
                        if (!(raw instanceof LivingEntity enemy) || enemy == actor || !enemy.isAlive()
                                || enemy.isSpectator() || enemy instanceof ArmorStand || actor.isAlliedTo(enemy)) continue;
                        if (enemy.position().subtract(actor.position()).horizontalDistanceSqr() > (r + 0.5) * (r + 0.5)) continue;
                        if (!CombatVisibility.entity(Minecraft.getInstance(), enemy)) continue;
                        if (!SkeletonVisuals.hasStatus(enemy.getId(), "zombified_piglin_grudge")
                                && ClientStatusCounts.privateCount(enemy.getId(), "zombified_piglin_grudge") <= 0) continue;
                        Vec3 enemyChest = enemy.getPosition(partial).add(0, Math.max(0.75, enemy.getBbHeight() * 0.58), 0);
                        double drainT = (age * 0.18 + drawn * 0.33) % 1.0;
                        Vec3 midArc = enemyChest.lerp(selfChest, 0.5).add(0, 0.42, 0);
                        g.line(enemyChest, midArc, 0.052, tint(blood, va * 0.88));
                        g.line(midArc, selfChest, 0.048, tint(gold, va * 0.92));
                        Vec3 orb = enemyChest.lerp(midArc, Math.min(1.0, drainT * 2.0));
                        if (drainT > 0.5) orb = midArc.lerp(selfChest, (drainT - 0.5) * 2.0);
                        crystal(g, orb, 0.11, 0.14, bright, va * 0.95, 2);
                        if (++drawn >= 3) break;
                    }
                }
            }
        }
    }

    private static LivingEntity visibleTarget(int targetId) {
        var client = Minecraft.getInstance();
        if (targetId < 0 || client.level == null) return null;
        return client.level.getEntity(targetId) instanceof LivingEntity living
                && CombatVisibility.entity(client, living) ? living : null;
    }

    private static List<LivingEntity> collectPursueTargets(Entity actor, int targetId, int serial, double range) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || actor == null) return List.of();
        if (pursueWorld != level) {
            PURSUE_TARGETS.clear();
            pursueWorld = level;
        }
        long key = ((long) actor.getId() << 32) | (serial & 0xffffffffL);
        Set<Integer> synced = PURSUE_TARGETS.get(key);
        Set<Integer> found = new LinkedHashSet<>();
        List<LivingEntity> result = new ArrayList<>();
        LivingEntity primary = visibleTarget(targetId);
        if (primary != null && primary != actor && !(primary instanceof ArmorStand)
                && !actor.isAlliedTo(primary)) {
            found.add(primary.getId());
            result.add(primary);
        }
        if (synced != null) {
            for (int id : synced) {
                if (found.contains(id)) continue;
                LivingEntity e = visibleTarget(id);
                if (e != null && e != actor && !(e instanceof ArmorStand) && !actor.isAlliedTo(e)) {
                    found.add(id);
                    result.add(e);
                }
            }
        }
        double scanR = Math.max(8.5, range + 1.0);
        for (Entity raw : level.getEntities(actor, actor.getBoundingBox().inflate(scanR))) {
            if (!(raw instanceof LivingEntity e) || e == actor || !e.isAlive() || e.isSpectator()
                    || e instanceof ArmorStand || actor.isAlliedTo(e) || found.contains(e.getId())) continue;
            if (e.position().subtract(actor.position()).horizontalDistanceSqr() > scanR * scanR) continue;
            if (ClientStatusCounts.privateCount(e.getId(), "sculk_echo") >= 2
                    && CombatVisibility.entity(Minecraft.getInstance(), e)) {
                found.add(e.getId());
                result.add(e);
            }
        }
        result.sort(Comparator.comparingDouble(e -> e.distanceToSqr(actor)));
        return result;
    }

    private static void recordPursueImpact(Entity actor, int serial, Vec3 floor) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || actor == null) return;
        if (pursueWorld != level) {
            PURSUE_TARGETS.clear();
            pursueWorld = level;
        }
        LivingEntity best = null;
        double bestDist = 2.0 * 2.0;
        for (Entity raw : level.getEntities(actor, new net.minecraft.world.phys.AABB(floor, floor).inflate(2.0))) {
            if (!(raw instanceof LivingEntity e) || e == actor || !e.isAlive() || e.isSpectator()
                    || e instanceof ArmorStand || actor.isAlliedTo(e)) continue;
            double d = e.position().subtract(floor).horizontalDistanceSqr();
            if (d < bestDist && CombatVisibility.entity(Minecraft.getInstance(), e)) {
                bestDist = d;
                best = e;
            }
        }
        if (best == null) return;
        long key = ((long) actor.getId() << 32) | (serial & 0xffffffffL);
        if (!PURSUE_TARGETS.containsKey(key) && PURSUE_TARGETS.size() >= 64) {
            PURSUE_TARGETS.remove(PURSUE_TARGETS.keySet().iterator().next());
        }
        PURSUE_TARGETS.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(best.getId());
    }

    private static void drawImpact(GpuSkillFx.Geometry g, String hero, String skill, Vec3 floor, Entity actor, double age, double a, int targetId, int serial, float partial) {
        // Small, crisp on-body hit feedback (no oversized ground rings or duplicate skill shapes!)
        if (hero.equals("spider")) {
            double t = unit(age / 6.0);
            Vec3 chest = floor.add(0, 0.90, 0);
            double fade = a * (1.0 - t * 0.65);
            if (skill.equals("spool")) {
                int resolvedTarget = targetId >= 0 ? targetId : (actor != null ? ClientStatusCounts.cueTarget(actor.getId(), serial, -1) : -1);
                Entity targetEnt = visibleTarget(resolvedTarget);
                if (resolvedTarget >= 0 && targetEnt == null) return;
                boolean allyPull = actor != null && targetEnt != null && actor.isAlliedTo(targetEnt);
                int sheenCol = allyPull ? 0x9EFFCA : 0xD4DCE6;
                if (targetEnt != null && targetEnt.isAlive()) {
                    chest = targetEnt.getPosition(partial).add(0, Math.min(1.0, targetEnt.getBbHeight() * 0.55), 0);
                }
                // Visualize the attached silk tether/pull strand anchored strictly to live SpinneretSocket!
                if (actor != null) {
                    Vec3 spin = rigSocket(actor, RigSocketRegistry.SPINNERET, partial, actor.getPosition(partial).add(0, 0.52, 0));
                    silkStrand3D(g, spin, chest, 0.08 * (1.0 - t * 0.5), 0.028, 0.04, age, 0xF5F6FA, sheenCol, fade, 10);
                }
                g.ring(chest, UP, 0.36 + 0.14 * (1.0 - t), 0.032, tint(0xF5F6FA, fade), 14);
                g.ring(chest.add(0, 0.14, 0), new Vec3(0.4, 0.9, 0.1).normalize(), 0.38, 0.024, tint(sheenCol, fade * 0.8), 14);
                return;
            }
            double len = 0.28 + 0.24 * easeOut(t);
            g.line(chest.add(-len, len * 0.5, 0), chest.add(len, -len * 0.5, 0), 0.042, tint(0xD8263C, fade));
            g.ring(chest, UP, 0.22 + 0.26 * easeOut(t), 0.032, tint(0xF5F6FA, fade * 0.82), 14);
            return;
        }
        if (hero.equals("spider_jockey")) {
            double t = unit(age / 5.5);
            Vec3 chest = floor.add(0, 0.92, 0);
            double fade = a * (1.0 - t * 0.70);
            g.ring(chest, UP, 0.24 + 0.26 * easeOut(t), 0.034, tint(0xF4F3F0, fade * 0.88), 14);
            g.ring(chest.add(0, 0.12, 0), UP, 0.18 + 0.20 * easeOut(t), 0.026, tint(0xCC2E46, fade * 0.78), 12);
            return;
        }
        if (hero.equals("zombified_piglin")) {
            double t = unit(age / 5.0);
            Vec3 chest = floor.add(0, 0.95, 0);
            double len = 0.32 + 0.26 * easeOut(t);
            double fade = a * (1.0 - t * 0.75);
            g.line(chest.add(-len, len * 0.65, 0), chest.add(len, -len * 0.65, 0), 0.048 * (1.0 - 0.4 * t), tint(0xFFE6A8, fade));
            g.line(chest.add(0, len * 0.65, -len), chest.add(0, -len * 0.65, len), 0.042 * (1.0 - 0.4 * t), tint(0xE83238, fade));
            g.ring(chest, UP, 0.22 + 0.24 * easeOut(t), 0.035, tint(0xF5B82E, fade * 0.85), 14);
            return;
        }
        if (hero.equals("zombie")) {
            double t = unit(age / 5.0);
            Vec3 chest = floor.add(0, 0.95, 0);
            boolean bloodSkill = skill.equals("rend");
            int cCore = bloodSkill ? 0xE63038 : 0xC8CCA8;
            int cOuter = bloodSkill ? 0x8A1018 : 0x5E8A38;
            double len = 0.28 + 0.24 * easeOut(t);
            double fade = a * (1.0 - t * 0.75);
            g.line(chest.add(-len, len * 0.5, 0), chest.add(len, -len * 0.5, 0), 0.044, tint(cCore, fade));
            g.ring(chest, UP, 0.20 + 0.22 * easeOut(t), 0.032, tint(cOuter, fade * 0.85), 14);
            return;
        }
        if (hero.equals("slime")) {
            double t = unit(age / 5.0);
            Vec3 chest = floor.add(0, 0.85, 0);
            double fade = a * (1.0 - t * 0.75);
            g.ring(chest, UP, 0.22 + 0.28 * easeOut(t), 0.04, tint(0xB8FF9E, fade), 14);
            return;
        }
        if (hero.equals("warden")) {
            if (skill.equals("pursue")) recordPursueImpact(actor, serial, floor);
            // Crisp on-body acoustic shockwave burst (NO triangle/cone range on target model!)
            double t = unit(age / 5.5);
            Vec3 chest = floor.add(0, 0.95, 0);
            double fade = a * (1.0 - t * 0.72);
            g.ring(chest, UP, 0.26 + 0.34 * easeOut(t), 0.042, tint(0x16E8DC, fade), 16);
            g.ring(chest.add(0, 0.14, 0), UP, 0.18 + 0.24 * easeOut(t), 0.026, tint(0xCCFFFF, fade * 0.85), 14);
            return;
        }
        if (hero.equals("stray")) {
            double t = unit(age / 5.0);
            Vec3 chest = floor.add(0, 0.95, 0);
            double len = 0.26 + 0.22 * easeOut(t);
            double fade = a * (1.0 - t * 0.75);
            g.line(chest.add(-len, len * 0.5, 0), chest.add(len, -len * 0.5, 0), 0.036, tint(0xE6FDFF, fade));
            g.ring(chest, UP, 0.20 + 0.24 * easeOut(t), 0.032, tint(0x5CE0FF, fade * 0.85), 14);
            return;
        }
        if (hero.equals("wither")) {
            double t = unit(age / 5.5);
            Vec3 chest = floor.add(0, 0.95, 0);
            double fade = a * (1.0 - t * 0.72);
            int c1 = skill.equals("chorus_skull") ? 0x78E4FF : 0x9C62F2;
            g.ring(chest, UP, 0.24 + 0.32 * easeOut(t), 0.038, tint(c1, fade), 14);
            g.line(chest.add(-0.24, 0.24, 0), chest.add(0.24, -0.24, 0), 0.034, tint(0xE2C8FF, fade * 0.85));
            return;
        }
        if (hero.equals("wither_skeleton")) {
            double t = unit(age / 5.0);
            Vec3 chest = floor.add(0, 0.95, 0);
            double len = 0.30 + 0.26 * easeOut(t);
            double fade = a * (1.0 - t * 0.75);
            g.line(chest.add(-len, len * 0.6, 0), chest.add(len, -len * 0.6, 0), 0.044, tint(0xFFD0A8, fade));
            g.ring(chest, UP, 0.22 + 0.26 * easeOut(t), 0.034, tint(0xFF5A2A, fade * 0.86), 14);
            return;
        }
        int[] cols = switch (hero) {
            case "spider" -> new int[]{0xD8263C, 0xF2E8EC};
            case "spider_jockey" -> new int[]{0xCC2E46, 0xEAE4D0};
            case "stray" -> new int[]{0x5CE0FF, 0xE6FDFF};
            case "warden" -> new int[]{0x16E8DC, 0xCCFFFF};
            case "wither" -> new int[]{0x9C62F2, 0xE2C8FF};
            case "wither_skeleton" -> new int[]{0xFF5A2A, 0xFFD0A8};
            default -> new int[]{0xE83238, 0xF5B82E};
        };
        double rise = easeOut(Math.min(1, age / 4.2));
        shockRing(g, floor.add(0, .14, 0), .45 + 1.55 * rise, .24 * (1 - .45 * rise), cols[1], cols[0], a * .92, 22);
        pillar(g, floor, .26, 1.45 * (1 - .35 * rise), cols[0], cols[1], 0xFFFFFF, a * .72);
    }
}
