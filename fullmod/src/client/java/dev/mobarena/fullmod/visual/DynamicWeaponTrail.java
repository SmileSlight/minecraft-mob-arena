package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MatchClient;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamic world-space weapon trail ribbon rendered into {@link GpuSkillFx.Geometry}.
 *
 * <p>Maintains a per-actor ring buffer (up to {@value #MAX_SAMPLES} samples, ~{@value #LIFETIME_MS}ms
 * lifetime) of {@code (WeaponBase, WeaponTip, timestamp, coreRgb, rimRgb)} sampled every render frame
 * while an actor's {@link LayeredAnimator} has an active weapon trail notify ({@code TRAIL_ON} ..
 * {@code TRAIL_OFF}).</p>
 *
 * <p>Emits a smooth dual-layer ribbon mesh using Catmull-Rom spline subdivision between consecutive
 * samples on both base and tip rails: a saturated glowing blade-swept outer ribbon plus a bright
 * white-hot inner core strip near the weapon tip, fading quadratically with age.</p>
 */
public final class DynamicWeaponTrail {
    public static final int MAX_SAMPLES = 16;
    public static final double LIFETIME_MS = 160.0;
    private static final long LIFETIME_NANOS = (long) (LIFETIME_MS * 1_000_000.0);
    private static final int SUBDIVISIONS = 4;
    private static final int MAX_TRACKED_ACTORS = 128;
    private static final double MIN_SAMPLE_DIST_SQ = 0.000225; // 1.5cm tip motion threshold
    private static final long MIN_SAMPLE_INTERVAL_NANOS = 7_000_000L; // ~140Hz cap

    private record Sample(Vec3 base, Vec3 tip, long timeNanos, int coreRgb, int rimRgb, float width) {}

    private static final class TrailBuffer {
        final ArrayDeque<Sample> samples = new ArrayDeque<>(MAX_SAMPLES);
        long lastTouchedNanos;
        boolean wasActive;
        boolean witherCharred;
    }

    private static final Map<Integer, TrailBuffer> TRAILS = new LinkedHashMap<>();

    private DynamicWeaponTrail() {}

    /**
     * Programmatically appends a {@code (WeaponBase, WeaponTip)} sample for {@code actorId}.
     * Reusable by MobArena heroes and future modes (For Honor sword arcs, etc.).
     */
    public static void recordSample(int actorId, Vec3 base, Vec3 tip, long nowNanos,
                                    int coreRgb, int rimRgb, float width) {
        if (MatchClient.paused() || base == null || tip == null || !Double.isFinite(base.x) || !Double.isFinite(tip.x)) return;
        TrailBuffer buf = TRAILS.get(actorId);
        if (buf == null) {
            if (TRAILS.size() >= MAX_TRACKED_ACTORS) {
                TRAILS.remove(TRAILS.keySet().iterator().next());
            }
            buf = new TrailBuffer();
            TRAILS.put(actorId, buf);
        }
        buf.lastTouchedNanos = nowNanos;
        buf.wasActive = true;
        Sample last = buf.samples.peekLast();
        if (last != null) {
            double distSq = last.tip.distanceToSqr(tip);
            long dt = nowNanos - last.timeNanos;
            if (distSq < MIN_SAMPLE_DIST_SQ && dt < MIN_SAMPLE_INTERVAL_NANOS) {
                return;
            }
            // Prevent teleport / huge discontinuity streaks across frames
            if (distSq > 25.0) {
                buf.samples.clear();
            }
        }
        buf.samples.addLast(new Sample(base, tip, nowNanos, coreRgb & 0x00FFFFFF, rimRgb & 0x00FFFFFF,
                Math.clamp(width, 0.35F, 2.5F)));
        while (buf.samples.size() > MAX_SAMPLES) {
            buf.samples.removeFirst();
        }
    }

    /**
     * Samples all active {@link LayeredAnimator} weapon trails from {@link RigSocketRegistry} and
     * emits smooth Catmull-Rom subdivided dual-layer ribbon quads into {@code geometry}.
     */
    public static void render(GpuSkillFx.Geometry geometry, float partial) {
        render(geometry, GpuSkillFx.visualTimeNanos(), partial);
    }

    public static void render(GpuSkillFx.Geometry geometry, long nowNanos, float partial) {
        if (geometry == null || geometry.quads.size() >= geometry.limit) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;

        // 1. Sample every actor whose LayeredAnimator has TRAIL_ON OR whose .geo/.mtn melee rig is mid-swing!
        java.util.Set<Integer> sampledThisFrame = new java.util.HashSet<>();
        for (var entry : ActorAnimatorStore.all().entrySet()) {
            int actorId = entry.getKey();
            if (!(client.level.getEntity(actorId) instanceof LivingEntity actor)
                    || actor.position().distanceToSqr(geometry.eye) > 56 * 56 || !CombatVisibility.entity(client, actor)) {
                TRAILS.remove(actorId);
                continue;
            }
            LayeredAnimator anim = entry.getValue();
            LayeredAnimator.WeaponTrailState state = anim.weaponTrail();
            if (!state.active) continue;
            RigSocketRegistry.SocketTransform baseSock = RigSocketRegistry.get(actorId, RigSocketRegistry.WEAPON_BASE, partial);
            RigSocketRegistry.SocketTransform tipSock = RigSocketRegistry.get(actorId, RigSocketRegistry.WEAPON_TIP, partial);
            if (baseSock == null || tipSock == null || baseSock.position().distanceToSqr(tipSock.position()) < 0.04) continue;
            TrailBuffer existing = TRAILS.get(actorId);
            if (existing != null && !existing.wasActive && !existing.samples.isEmpty()) {
                long gap = nowNanos - existing.samples.peekLast().timeNanos;
                if (gap > 35_000_000L) existing.samples.clear();
            }
            recordSample(actorId, baseSock.position(), tipSock.position(), nowNanos,
                    state.coreRgb, state.rimRgb, state.width);
            sampledThisFrame.add(actorId);
        }

        // 1b. Revive live weapon swing trails for ALL .geo/.mtn melee heroes during basic attacks & melee skill swings!
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity actor) || !actor.isAlive() || actor.isSpectator()) continue;
            int actorId = actor.getId();
            if (sampledThisFrame.contains(actorId)) continue;
            if (actor.position().distanceToSqr(geometry.eye) > 56 * 56 || !CombatVisibility.entity(client, actor)) continue;
            String hero = dev.mobarena.fullmod.client.HeroAppearance.all().get(actorId);
            if (hero == null || !hasMeleeBladeTrail(hero)) continue;
            boolean swinging = dev.mobarena.fullmod.client.MotionAnimBridge.isWeaponTrailActive(actorId);
            float widthScale = swinging ? dev.mobarena.fullmod.client.MotionAnimBridge.weaponTrailWidth(actorId) : 1.0F;
            if (!swinging) {
                var basic = dev.mobarena.fullmod.client.PlayerActions.basicView(actorId);
                var action = dev.mobarena.fullmod.client.PlayerActions.actionView(actorId);
                if (basic != null && basic.authoredPhase() >= 0.16F && basic.authoredPhase() <= 0.78F) {
                    swinging = true;
                } else if (action != null && action.phase() >= 0.14F && action.phase() <= 0.82F) {
                    swinging = true;
                    widthScale = 1.32F;
                }
            }
            if (!swinging) {
                TrailBuffer existing = TRAILS.get(actorId);
                if (existing != null) existing.wasActive = false;
                continue;
            }
            Vec3 base = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_BASE, partial);
            Vec3 tip = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_TIP, partial);
            if (base == null || tip == null || base.distanceToSqr(tip) < 0.06) {
                // Unarmed heavy melee fallback: forearm -> hand swing arc
                base = RigSocketRegistry.position(actorId, RigSocketRegistry.CHEST, partial);
                tip = RigSocketRegistry.position(actorId, RigSocketRegistry.RIGHT_HAND, partial);
                if (base == null || tip == null || base.distanceToSqr(tip) < 0.06) continue;
                base = base.lerp(tip, 0.55);
            }
            TrailBuffer existing = TRAILS.get(actorId);
            if (existing != null && !existing.wasActive && !existing.samples.isEmpty()) {
                long gap = nowNanos - existing.samples.peekLast().timeNanos;
                if (gap > 35_000_000L) existing.samples.clear();
            }
            int[] palette = heroBladeColors(hero);
            if ("wither_skeleton".equals(hero)) {
                // Elongated, sharpened melee blade trail for Wither Skeleton (dark-red base + bright molten orange edge)
                Vec3 dir = tip.subtract(base);
                Vec3 extendedTip = base.add(dir.scale(1.36));
                recordSample(actorId, base, extendedTip, nowNanos, palette[0], palette[1], Math.max(widthScale, 1.12F));
                TrailBuffer tb = TRAILS.get(actorId);
                if (tb != null) tb.witherCharred = true;
            } else {
                recordSample(actorId, base, tip, nowNanos, palette[0], palette[1], widthScale);
            }
            sampledThisFrame.add(actorId);
        }

        if (TRAILS.isEmpty()) return;

        // 2. Expire aged samples & render smooth Catmull-Rom dual-layer ribbons
        var it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            var trail = it.next();
            TrailBuffer buf = trail.getValue();
            if (!(client.level.getEntity(trail.getKey()) instanceof LivingEntity actor) || !CombatVisibility.entity(client, actor)) {
                it.remove();
                continue;
            }
            long lifeLimit = buf.witherCharred ? 195_000_000L : LIFETIME_NANOS;
            while (!buf.samples.isEmpty() && (nowNanos - buf.samples.peekFirst().timeNanos) > lifeLimit) {
                buf.samples.removeFirst();
            }
            if (buf.samples.size() < 2) {
                if ((nowNanos - buf.lastTouchedNanos) > lifeLimit) it.remove();
                continue;
            }
            if (geometry.quads.size() >= geometry.limit) break;
            SkinEffects.source(actor);
            emitRibbon(geometry, buf.samples, nowNanos, buf.witherCharred);
        }
        SkinEffects.clear();
    }

    private static void emitRibbon(GpuSkillFx.Geometry g, ArrayDeque<Sample> queue, long nowNanos, boolean witherCharred) {
        List<Sample> pts = new ArrayList<>(queue);
        int n = pts.size();
        if (n < 2) return;
        double lifeNanos = witherCharred ? 195_000_000.0 : (double) LIFETIME_NANOS;

        Vec3 prevBase = null;
        Vec3 prevTip = null;
        Vec3 prevCoreInner = null;
        Vec3 prevMidEdge = null;
        double prevAlpha = 0.0;
        double prevProgress = 0.0;
        int prevRimRgb = pts.get(0).rimRgb;
        int prevCoreRgb = pts.get(0).coreRgb;

        // Pick textured blade ribbon based on color temperature (frost cyan vs molten ember)
        int sampleRim = pts.get(n - 1).rimRgb;
        int rimR = (sampleRim >>> 16) & 0xFF;
        int rimB = sampleRim & 0xFF;
        var trailTex = rimB > rimR + 30
                ? TexturedVfxRenderer.STRAY_FROST_RIBBON
                : TexturedVfxRenderer.WITHER_BLADE_TRAIL;

        for (int i = 0; i < n - 1; i++) {
            Sample p0 = pts.get(Math.max(0, i - 1));
            Sample p1 = pts.get(i);
            Sample p2 = pts.get(i + 1);
            Sample p3 = pts.get(Math.min(n - 1, i + 2));

            for (int step = (i == 0 ? 0 : 1); step <= SUBDIVISIONS; step++) {
                double u = (double) step / SUBDIVISIONS;
                Vec3 base = catmullRom(p0.base, p1.base, p2.base, p3.base, u);
                Vec3 tip = catmullRom(p0.tip, p1.tip, p2.tip, p3.tip, u);

                double sampleTime = p1.timeNanos + (p2.timeNanos - p1.timeNanos) * u;
                double lifeFrac = Math.clamp(1.0 - (nowNanos - sampleTime) / lifeNanos, 0.0, 1.0);
                // Quadratic age decay for crisp luminous head and silky evaporating tail
                double quadFade = lifeFrac * lifeFrac;

                // Soft tip taper along the very oldest tail segment
                double progress = (i + u) / (n - 1.0);
                double tailTaper = progress < 0.22 ? (progress / 0.22) : 1.0;
                double alpha = quadFade * tailTaper;

                float widthScale = p1.width + (p2.width - p1.width) * (float) u;
                // Expand outer edge subtly along blade direction when widthScale != 1
                Vec3 bladeDir = tip.subtract(base);
                Vec3 adjBase = base;
                Vec3 adjTip = tip;
                if (Math.abs(widthScale - 1.0F) > 0.02F && bladeDir.lengthSqr() > 1.0e-6) {
                    Vec3 mid = base.add(tip).scale(0.5);
                    Vec3 half = bladeDir.scale(0.5 * widthScale);
                    adjBase = mid.subtract(half);
                    adjTip = mid.add(half);
                }
                Vec3 midEdge = adjBase.lerp(adjTip, 0.54);
                // Wither Skeleton keeps warm gold-white highlight strictly razor-thin (<9% outer edge!)
                Vec3 coreInner = adjBase.lerp(adjTip, witherCharred ? 0.91 : 0.58);

                int rimRgb = p2.rimRgb;
                int coreRgb = p2.coreRgb;

                if (prevBase != null && (prevAlpha > 0.015 || alpha > 0.015) && g.quads.size() + 3 <= g.limit) {
                    if (witherCharred) {
                        // Charred dark-red / charcoal base (inner 0%..68% of blade, material=0 non-additive dark contrast)
                        g.surfaceGradient(prevBase, prevMidEdge, midEdge, adjBase,
                                argb(0x1A0E0E, prevAlpha * 0.28), argb(0x5C1108, prevAlpha * 0.86),
                                argb(0x5C1108, alpha * 0.86), argb(0x1A0E0E, alpha * 0.28), 0);
                        // High-saturation molten orange-red cutting edge (54%..100%)
                        g.surfaceGradient(prevMidEdge, prevTip, adjTip, midEdge,
                                argb(0xFF4500, prevAlpha * 0.72), argb(0xFF7B00, prevAlpha * 0.94),
                                argb(0xFF7B00, alpha * 0.94), argb(0xFF4500, alpha * 0.72), 2);
                        // Razor-thin (<9% area) warm gold-white specular outer tip
                        g.surfaceGradient(prevCoreInner, prevTip, adjTip, coreInner,
                                argb(0xFF7B00, prevAlpha * 0.55), argb(0xFFF3CC, Math.min(1.0, prevAlpha * 0.96)),
                                argb(0xFFF3CC, Math.min(1.0, alpha * 0.96)), argb(0xFF7B00, alpha * 0.55), 2);
                    } else {
                        // Layer 1: Wide glowing blade-swept outer ribbon (translucent near hilt -> vivid at outer edge)
                        int outerBase0 = argb(prevRimRgb, prevAlpha * 0.16);
                        int outerTip0 = argb(prevRimRgb, prevAlpha * 0.86);
                        int outerTip1 = argb(rimRgb, alpha * 0.86);
                        int outerBase1 = argb(rimRgb, alpha * 0.16);
                        g.surfaceGradient(prevBase, prevTip, adjTip, adjBase,
                                outerBase0, outerTip0, outerTip1, outerBase1, 2);

                        // Layer 2: Bright white-hot inner core streak near tip (bloom-emissive!)
                        int coreBase0 = argb(prevCoreRgb, prevAlpha * 0.28);
                        int coreTip0 = argb(prevCoreRgb, Math.min(1.0, prevAlpha * 0.98));
                        int coreTip1 = argb(coreRgb, Math.min(1.0, alpha * 0.98));
                        int coreBase1 = argb(coreRgb, alpha * 0.28);
                        g.surfaceGradient(prevCoreInner, prevTip, adjTip, coreInner,
                                coreBase0, coreTip0, coreTip1, coreBase1, 2);
                    }

                    // Layer 3: High-detail transparent slash energy texture mapped along the swing!
                    double segAlpha = Math.max(prevAlpha, alpha);
                    if (segAlpha > 0.04) {
                        int texTint = witherCharred ? 0xFF6A1A : 0xFFFFFF;
                        TexturedVfxRenderer.addQuad(trailTex,
                                prevBase, adjBase, adjTip, prevTip,
                                (float) prevProgress, 0.0F, (float) progress, 1.0F,
                                TexturedVfxRenderer.tint(texTint, Math.min(1.0, segAlpha * (witherCharred ? 0.80 : 0.96))),
                                true, true);
                    }
                }

                prevBase = adjBase;
                prevTip = adjTip;
                prevMidEdge = midEdge;
                prevCoreInner = coreInner;
                prevAlpha = alpha;
                prevProgress = progress;
                prevRimRgb = rimRgb;
                prevCoreRgb = coreRgb;
            }
        }
    }

    /** Standard centripetal-like uniform Catmull-Rom interpolation for smooth curved swing arcs. */
    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        double x = 0.5 * ((2.0 * p1.x)
                + (-p0.x + p2.x) * t
                + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2
                + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2.0 * p1.y)
                + (-p0.y + p2.y) * t
                + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2
                + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2.0 * p1.z)
                + (-p0.z + p2.z) * t
                + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2
                + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
        return new Vec3(x, y, z);
    }

    private static int argb(int rgb, double alpha) {
        int a = (int) Math.clamp(Math.round(alpha * 255.0), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private static boolean hasMeleeBladeTrail(String hero) {
        return switch (hero) {
            case "wither_skeleton", "drowned", "vindicator", "skeleton_horse_rider", "zombified_piglin",
                 "piglin_brute", "vex", "iron_golem", "warden", "mutant_zombie", "giant",
                 "zombie", "husk", "enderman", "creaking", "ravager", "zoglin", "hoglin", "killer_rabbit" -> true;
            default -> false;
        };
    }

    private static int[] heroBladeColors(String hero) {
        return switch (hero) {
            case "wither_skeleton" -> new int[]{0xFFF3CC, 0xFF4500};
            case "drowned" -> new int[]{0xE8FFFF, 0x2CE0D8};
            case "vindicator", "zoglin", "killer_rabbit" -> new int[]{0xFFE6D4, 0xE62E3E};
            case "skeleton_horse_rider" -> new int[]{0xF2FFFF, 0x56D0FF};
            case "zombified_piglin" -> new int[]{0xFFF4B8, 0xE8A824};
            case "piglin_brute" -> new int[]{0xFFF0B4, 0xFF7B1C};
            case "vex" -> new int[]{0xECFFFF, 0x62C8FF};
            case "warden" -> new int[]{0xD8FFFF, 0x26B8B8};
            case "enderman" -> new int[]{0xF8DCFF, 0xB84EFF};
            case "iron_golem", "giant" -> new int[]{0xFFF4C8, 0xC8A25A};
            case "husk", "creaking" -> new int[]{0xFFF0C2, 0xE09A3E};
            default -> new int[]{0xF4FAFF, 0x8CE0FF};
        };
    }

    public static void clear() {
        TRAILS.clear();
    }

    public static void clear(int actorId) {
        TRAILS.remove(actorId);
    }
}
