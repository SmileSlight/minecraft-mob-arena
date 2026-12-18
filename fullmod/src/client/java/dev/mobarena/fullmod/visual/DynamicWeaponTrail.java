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

        // 1. Sample every actor whose LayeredAnimator currently has TRAIL_ON active!
        for (var entry : ActorAnimatorStore.all().entrySet()) {
            int actorId = entry.getKey();
            if (!(client.level.getEntity(actorId) instanceof LivingEntity actor)
                    || actor.position().distanceToSqr(geometry.eye) > 56 * 56 || !CombatVisibility.entity(client, actor)) {
                TRAILS.remove(actorId);
                continue;
            }
            LayeredAnimator anim = entry.getValue();
            LayeredAnimator.WeaponTrailState state = anim.weaponTrail();
            if (!state.active) {
                TrailBuffer existing = TRAILS.get(actorId);
                if (existing != null) existing.wasActive = false;
                continue;
            }
            RigSocketRegistry.SocketTransform baseSock = RigSocketRegistry.get(actorId, RigSocketRegistry.WEAPON_BASE, partial);
            RigSocketRegistry.SocketTransform tipSock = RigSocketRegistry.get(actorId, RigSocketRegistry.WEAPON_TIP, partial);
            if (baseSock == null || tipSock == null) continue;
            TrailBuffer existing = TRAILS.get(actorId);
            // When starting a fresh slash after TRAIL_OFF, avoid connecting to an old trail!
            if (existing != null && !existing.wasActive && !existing.samples.isEmpty()) {
                long gap = nowNanos - existing.samples.peekLast().timeNanos;
                if (gap > 35_000_000L) existing.samples.clear();
            }
            recordSample(actorId, baseSock.position(), tipSock.position(), nowNanos,
                    state.coreRgb, state.rimRgb, state.width);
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
            while (!buf.samples.isEmpty() && (nowNanos - buf.samples.peekFirst().timeNanos) > LIFETIME_NANOS) {
                buf.samples.removeFirst();
            }
            if (buf.samples.size() < 2) {
                if ((nowNanos - buf.lastTouchedNanos) > LIFETIME_NANOS) it.remove();
                continue;
            }
            if (geometry.quads.size() >= geometry.limit) break;
            SkinEffects.source(actor);
            emitRibbon(geometry, buf.samples, nowNanos);
        }
        SkinEffects.clear();
    }

    private static void emitRibbon(GpuSkillFx.Geometry g, ArrayDeque<Sample> queue, long nowNanos) {
        List<Sample> pts = new ArrayList<>(queue);
        int n = pts.size();
        if (n < 2) return;

        Vec3 prevBase = null;
        Vec3 prevTip = null;
        Vec3 prevCoreInner = null;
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
                double lifeFrac = Math.clamp(1.0 - (nowNanos - sampleTime) / (double) LIFETIME_NANOS, 0.0, 1.0);
                // Quadratic age decay for crisp luminous head and silky evaporating tail
                double quadFade = lifeFrac * lifeFrac;

                // Soft tip taper along the very oldest tail segment
                double progress = (i + u) / (n - 1.0);
                double tailTaper = progress < 0.20 ? (progress / 0.20) : 1.0;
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
                // Inner white-hot core strip hugs the outer 42% of the blade toward WeaponTip
                Vec3 coreInner = adjBase.lerp(adjTip, 0.58);

                int rimRgb = p2.rimRgb;
                int coreRgb = p2.coreRgb;

                if (prevBase != null && (prevAlpha > 0.015 || alpha > 0.015) && g.quads.size() + 2 <= g.limit) {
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

                    // Layer 3: High-detail GPT-generated transparent slash energy texture mapped along the swing!
                    double segAlpha = Math.max(prevAlpha, alpha);
                    if (segAlpha > 0.04) {
                        TexturedVfxRenderer.addQuad(trailTex,
                                prevBase, adjBase, adjTip, prevTip,
                                (float) prevProgress, 0.0F, (float) progress, 1.0F,
                                TexturedVfxRenderer.tint(0xFFFFFF, Math.min(1.0, segAlpha * 0.96)),
                                true, true);
                    }
                }

                prevBase = adjBase;
                prevTip = adjTip;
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

    public static void clear() {
        TRAILS.clear();
    }

    public static void clear(int actorId) {
        TRAILS.remove(actorId);
    }
}
