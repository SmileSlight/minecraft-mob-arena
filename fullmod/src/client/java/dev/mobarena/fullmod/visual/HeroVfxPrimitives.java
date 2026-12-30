package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared 3D energy primitives + reusable Hit-Timing & Projectile Trail infrastructure.
 *
 * <h2>Hit-Timing &amp; Projectile Trail API (for Page1–Page4 hero visuals)</h2>
 * <ul>
 *   <li>{@link #isArrivalPhase(int, int, JsonObject)} — returns {@code true} only when a leap, dash, or projectile
 *       has actually arrived ({@code CUE_IMPACT}, {@code CUE_TERMINAL}, or {@code CUE_FIELD_START} past delay), or
 *       for instant non-travel casts. Use this to guard landing/impact bursts so they never fire at cast time.</li>
 *   <li>{@link #travelTicks(JsonObject)} / {@link #arrivalProgress(double, JsonObject)} — computes travel duration
 *       and post-arrival progress {@code [0..1]} for client-side travel-time delay when no separate terminal cue is sent.</li>
 *   <li>{@link #recordTrail(long, Vec3, double, int, int, double, double)} — records a moving projectile/dash head
 *       position into a world-space fading ribbon trail that stretches behind the moving object and dissipates smoothly
 *       over {@code 0.3–0.6s} even after the projectile ends. Never spawns an instant full-length beam at cast.</li>
 * </ul>
 */
final class HeroVfxPrimitives {
    static final Vec3 UP = new Vec3(0, 1, 0);
    private static final double[] SPEAR_T = {0, .26, .54, .76, 1};
    private static final double[] SPEAR_W = {.012, .072, .098, .064, .002};

    private record TrailSample(Vec3 pos, long timeNanos) {}
    private static final class TrailRibbon {
        final ArrayDeque<TrailSample> samples = new ArrayDeque<>();
        double width, alpha, lifetimeSec;
        int coreRgb, outerRgb;
        long lastTouched;
        boolean smooth;
    }
    private static final Map<Long, TrailRibbon> TRAILS = new LinkedHashMap<>();

    private HeroVfxPrimitives() {}

    /**
     * Returns true when impact/landing VFX should play for a cue.
     * Prevents premature destination/landing bursts on CUE_CAST for leaps, dashes, and projectiles.
     */
    static boolean isArrivalPhase(int phase, int flags, JsonObject definition) {
        if (phase == Wire.CUE_IMPACT || (flags & Wire.CUE_TERMINAL) != 0) return true;
        if (phase == Wire.CUE_WINDUP || phase == Wire.CUE_PROJECTILE) return false;
        if (phase == Wire.CUE_FIELD_START) return true;
        if (definition == null || definition.isEmpty()) return true;
        JsonObject travel = ClientRoster.object(definition, "travel");
        if (!travel.isEmpty() && (ClientRoster.number(travel, "duration", 0) > 1
                || ClientRoster.number(travel, "finishRadius", 0) > 0)) return false;
        JsonObject area = ClientRoster.object(definition, "area");
        String anchor = ClientRoster.string(area, "anchor", "");
        if (anchor.equals("projectile") || anchor.equals("path")) return false;
        return true;
    }

    /** Estimated travel time in ticks from travel.duration or area.delay (0 if instant). */
    static double travelTicks(JsonObject definition) {
        if (definition == null || definition.isEmpty()) return 0;
        double travel = ClientRoster.number(ClientRoster.object(definition, "travel"), "duration", 0);
        if (travel > 0) return travel;
        return Math.max(0, ClientRoster.number(ClientRoster.object(definition, "area"), "delay", 0));
    }

    /** Returns <= 0 before arrival, and (0..1] after arrival over an 8-tick impact window. */
    static double arrivalProgress(double ageTicks, JsonObject definition) {
        double delay = travelTicks(definition);
        if (ageTicks < delay) return 0;
        return Math.clamp((ageTicks - delay) / 8.0, 0, 1);
    }

    /**
     * Appends the current world position of a moving projectile or dash to its dynamic fading trail.
     * Automatically rendered and faded over {@code lifetimeSec} (clamped to 0.30..0.60s) by {@link GpuSkillFx}.
     */
    static void recordTrail(long key, Vec3 headPos, double width, int coreRgb, int outerRgb,
                            double alpha, double lifetimeSec) {
        recordTrail(key, headPos, width, coreRgb, outerRgb, alpha, lifetimeSec, false);
    }

    static void recordSmoothTrail(long key, Vec3 headPos, double width, int coreRgb, int outerRgb,
                                  double alpha, double lifetimeSec) {
        recordTrail(key, headPos, width, coreRgb, outerRgb, alpha, lifetimeSec, true);
    }

    private static void recordTrail(long key, Vec3 headPos, double width, int coreRgb, int outerRgb,
                                    double alpha, double lifetimeSec, boolean smooth) {
        if (headPos == null || !Double.isFinite(headPos.x)) return;
        long now = GpuSkillFx.visualTimeNanos();
        TrailRibbon ribbon = TRAILS.get(key);
        if (ribbon == null) {
            if (TRAILS.size() >= 128) TRAILS.remove(TRAILS.keySet().iterator().next());
            ribbon = new TrailRibbon();
            TRAILS.put(key, ribbon);
        }
        ribbon.width = Math.clamp(width, 0.03, 0.9);
        // This ribbon is replayed in a shared pass after the caster may have left sight.
        ribbon.coreRgb = SkinEffects.tint(coreRgb);
        ribbon.outerRgb = SkinEffects.tint(outerRgb);
        ribbon.alpha = Math.clamp(alpha, 0.05, 1.0);
        ribbon.lifetimeSec = Math.clamp(lifetimeSec, 0.25, 0.65);
        ribbon.lastTouched = now;
        ribbon.smooth = smooth;
        TrailSample last = ribbon.samples.peekLast();
        if (last != null && (last.pos.distanceToSqr(headPos) > 25 || now - last.timeNanos > 180_000_000L)) {
            ribbon.samples.clear();
            last = null;
        }
        if (last == null || last.pos.distanceToSqr(headPos) >= 0.0225) {
            ribbon.samples.addLast(new TrailSample(headPos, now));
            while (ribbon.samples.size() > 28) ribbon.samples.removeFirst();
        }
    }

    static void renderTrails(GpuSkillFx.Geometry g, long nowNanos) {
        if (TRAILS.isEmpty()) return;
        Iterator<TrailRibbon> it = TRAILS.values().iterator();
        while (it.hasNext()) {
            TrailRibbon ribbon = it.next();
            long lifeNanos = (long)(ribbon.lifetimeSec * 1_000_000_000L);
            while (!ribbon.samples.isEmpty() && nowNanos - ribbon.samples.peekFirst().timeNanos > lifeNanos) {
                ribbon.samples.removeFirst();
            }
            if (ribbon.samples.size() < 2) {
                if (nowNanos - ribbon.lastTouched > lifeNanos) it.remove();
                continue;
            }
            TrailSample prev = null;
            for (TrailSample cur : ribbon.samples) {
                if (g.quads.size() >= g.limit) break;
                // A projectile can enter and leave the team's sight during a single shot.
                if (cur.pos.distanceToSqr(g.eye) > 64 * 64 || !CombatVisibility.region(Minecraft.getInstance(), cur.pos)) {
                    prev = null;
                    continue;
                }
                if (prev != null) {
                    double f0 = Math.clamp(1.0 - (double)(nowNanos - prev.timeNanos) / lifeNanos, 0, 1);
                    double f1 = Math.clamp(1.0 - (double)(nowNanos - cur.timeNanos) / lifeNanos, 0, 1);
                    double a0 = f0 * f0 * ribbon.alpha;
                    double a1 = f1 * f1 * ribbon.alpha;
                    if (a1 > 0.01) {
                        Vec3 seg = cur.pos.subtract(prev.pos);
                        if (seg.lengthSqr() > 1e-6) {
                            Vec3 view = g.eye.subtract(cur.pos);
                            Vec3 side = seg.cross(view);
                            if (side.lengthSqr() < 1e-6) side = seg.cross(UP);
                            if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
                            side = side.normalize();
                            double w0 = ribbon.width * f0;
                            double w1 = ribbon.width * f1;
                            int c0 = tint(ribbon.outerRgb, a0 * 0.68);
                            int c1 = tint(ribbon.coreRgb, a1 * 0.88);
                            if (ribbon.smooth) {
                                g.surface(prev.pos.subtract(side.scale(w0)), prev.pos.add(side.scale(w0)),
                                        cur.pos.add(side.scale(w1)), cur.pos.subtract(side.scale(w1)), c0, 2);
                                g.surface(prev.pos.subtract(side.scale(w0 * 0.42)), prev.pos.add(side.scale(w0 * 0.42)),
                                        cur.pos.add(side.scale(w1 * 0.42)), cur.pos.subtract(side.scale(w1 * 0.42)), c1, 2);
                            } else {
                                g.quads.add(new GpuSkillFx.Quad(
                                        g.vertex(prev.pos.subtract(side.scale(w0)), 0, 18f, c0),
                                        g.vertex(prev.pos.add(side.scale(w0)), 1, 18f, c0),
                                        g.vertex(cur.pos.add(side.scale(w1)), 1, 19f, c1),
                                        g.vertex(cur.pos.subtract(side.scale(w1)), 0, 19f, c1)));
                            }
                        }
                    }
                }
                prev = cur;
            }
        }
    }

    static void clearTrails() { TRAILS.clear(); }

    static int tint(int rgb, double opacity) {
        return (rgb & 0xffffff) | ((int) (255 * Math.clamp(opacity, 0, 1)) << 24);
    }

    static double unit(double value) { return Math.clamp(value, 0, 1); }

    static double ease(double value) {
        double p = unit(value);
        return p * p * (3 - 2 * p);
    }

    static double easeOut(double value) {
        double p = 1 - unit(value);
        return 1 - p * p;
    }

    static Vec3 flatDir(Vec3 dir) {
        Vec3 h = new Vec3(dir.x, 0, dir.z);
        return h.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : h.normalize();
    }

    static Vec3 rightOf(Vec3 forward) { return new Vec3(forward.z, 0, -forward.x); }

    static Vec3 sweep(Vec3 forward, Vec3 side, double angleRad) {
        return forward.scale(Math.cos(angleRad)).add(side.scale(Math.sin(angleRad)));
    }

    /** Bee-R-style tapered 4-sided energy spear: dark core spine + radiant gradient shell (v=18..19) + filaments. */
    static void spear(GpuSkillFx.Geometry g, Vec3 root, Vec3 tip, double widthScale,
                      int spineRgb, int baseRgb, int midRgb, int tipRgb, double alpha) {
        Vec3 delta = tip.subtract(root);
        if (delta.lengthSqr() < 0.002 || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 forward = delta.normalize();
        Vec3 side = forward.cross(UP);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(forward).normalize();
        Vec3[] axes = {side, up, side.scale(-1), up.scale(-1)};
        int[] stops = {baseRgb, baseRgb, midRgb, tipRgb, tipRgb};
        for (int i = 1; i < SPEAR_T.length; i++) {
            Vec3 a = root.lerp(tip, SPEAR_T[i - 1]), b = root.lerp(tip, SPEAR_T[i]);
            double w0 = SPEAR_W[i - 1] * widthScale, w1 = SPEAR_W[i] * widthScale;
            for (int f = 0; f < 4 && g.quads.size() < g.limit; f++) {
                Vec3 x = axes[f], y = axes[(f + 1) % 4];
                g.surface(a.add(x.scale(w0 * .15)), a.add(y.scale(w0 * .15)),
                        b.add(y.scale(w1 * .15)), b.add(x.scale(w1 * .15)), tint(spineRgb, alpha * .86), 0);
                if (g.quads.size() >= g.limit) return;
                int c0 = tint(stops[i - 1], alpha * (.44 + .12 * (f % 3)));
                int c1 = tint(stops[i], alpha * (.58 + .12 * (f % 3)));
                float v0 = 18 + (float) SPEAR_T[i - 1], v1 = 18 + (float) SPEAR_T[i];
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(a.add(x.scale(w0)), 0, v0, c0),
                        g.vertex(a.add(y.scale(w0)), 1, v0, c0),
                        g.vertex(b.add(y.scale(w1)), 1, v1, c1),
                        g.vertex(b.add(x.scale(w1)), 0, v1, c1)));
            }
        }
        for (int sign : new int[]{-1, 1}) {
            Vec3 p1 = root.lerp(tip, .20).add(side.scale(sign * .085 * widthScale));
            Vec3 p2 = root.lerp(tip, .62).add(side.scale(sign * .115 * widthScale));
            g.line(p1, p2, .013 * widthScale, tint(midRgb, alpha * .90));
            g.line(p2, tip, .016 * widthScale, tint(tipRgb, alpha * .96));
        }
    }

    /** Glowing flat sweeping shockwave arc with white-hot outer crest and colored inner trail. */
    static void shockArc(GpuSkillFx.Geometry g, Vec3 center, Vec3 forward, Vec3 side,
                         double radius, double halfAngleRad, double width,
                         int coreRgb, int rimRgb, double alpha, int segments) {
        if (g.propsOnly()) return;
        if (radius < 0.08 || alpha < 0.01) return;
        for (int i = 0; i < segments && g.quads.size() < g.limit; i++) {
            double a0 = -halfAngleRad + 2 * halfAngleRad * i / segments;
            double a1 = -halfAngleRad + 2 * halfAngleRad * (i + 1) / segments;
            Vec3 d0 = sweep(forward, side, a0), d1 = sweep(forward, side, a1);
            double edgeFade = Math.sin(Math.PI * (i + 0.5) / segments);
            double a = alpha * (.35 + .65 * edgeFade);
            g.surface(center.add(d0.scale(Math.max(.02, radius - width))), center.add(d0.scale(radius + width * .35)),
                    center.add(d1.scale(radius + width * .35)), center.add(d1.scale(Math.max(.02, radius - width))),
                    tint(rimRgb, a * .85), 2);
            g.surface(center.add(d0.scale(Math.max(.02, radius - width * .28))), center.add(d0.scale(radius + width * .22)),
                    center.add(d1.scale(radius + width * .22)), center.add(d1.scale(Math.max(.02, radius - width * .28))),
                    tint(coreRgb, a), 2);
        }
    }

    /** Full 360-degree expanding shockwave ring with crisp bright crest + soft trailing band. */
    static void shockRing(GpuSkillFx.Geometry g, Vec3 center, double radius, double width,
                          int coreRgb, int rimRgb, double alpha, int segments) {
        if (g.propsOnly()) return;
        if (radius < 0.05 || alpha < 0.01) return;
        for (int i = 0; i < segments && g.quads.size() < g.limit; i++) {
            double a0 = Math.PI * 2 * i / segments, a1 = Math.PI * 2 * (i + 1) / segments;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0)), d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            g.surface(center.add(d0.scale(Math.max(.02, radius - width))), center.add(d0.scale(radius + width * .4)),
                    center.add(d1.scale(radius + width * .4)), center.add(d1.scale(Math.max(.02, radius - width))),
                    tint(rimRgb, alpha * .82), 2);
            g.surface(center.add(d0.scale(Math.max(.02, radius - width * .26))), center.add(d0.scale(radius + width * .18)),
                    center.add(d1.scale(radius + width * .18)), center.add(d1.scale(Math.max(.02, radius - width * .26))),
                    tint(coreRgb, alpha), 2);
        }
    }

    /** Volumetric 3D jagged lightning bolt between two points (thick glowing outer + bright core + side sparks). */
    static void bolt(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, int segments, double jitter,
                     double width, int outerRgb, int coreRgb, double alpha, double seed) {
        if (g.propsOnly()) return;
        Vec3 delta = end.subtract(start);
        if (delta.lengthSqr() < 0.01 || alpha < 0.01) return;
        Vec3 forward = delta.normalize();
        Vec3 side = forward.cross(UP);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(forward).normalize();
        Vec3 prev = start;
        for (int i = 1; i <= segments && g.quads.size() < g.limit; i++) {
            double t = i / (double) segments;
            Vec3 next = start.lerp(end, t);
            if (i < segments) {
                double env = Math.sin(t * Math.PI);
                double sx = Math.sin(seed * 7.13 + i * 3.91) * jitter * env;
                double sy = Math.cos(seed * 5.37 + i * 4.73) * jitter * .55 * env;
                next = next.add(side.scale(sx)).add(up.scale(sy));
            }
            g.line(prev, next, width, tint(outerRgb, alpha * .82));
            g.line(prev, next, width * .38, tint(coreRgb, alpha));
            prev = next;
        }
    }

    /** Razor-tapered crystalline energy spire (Bee-R needle silhouette: obsidian core + shimmering tapered shell). */
    static void pillar(GpuSkillFx.Geometry g, Vec3 base, double radius, double height,
                       int spineRgb, int outerRgb, int coreRgb, double alpha) {
        if (height < 0.05 || radius < 0.02 || alpha < 0.01) return;
        Vec3 mid = base.add(0, height * .26, 0);
        Vec3 top = base.add(0, height, 0);
        int sides = 6;
        for (int i = 0; i < sides && g.quads.size() < g.limit; i++) {
            double a0 = Math.PI * 2 * i / sides, a1 = Math.PI * 2 * (i + 1) / sides;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0)), d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            // Dark obsidian tapered inner core
            g.surface(base.add(d0.scale(radius * .22)), base.add(d1.scale(radius * .22)),
                    top.add(d1.scale(radius * .01)), top.add(d0.scale(radius * .01)), tint(spineRgb, alpha * .84), 0);
            // Lower flared crystalline skirt (base -> mid)
            int cBase = tint(outerRgb, alpha * .86), cMid = tint(coreRgb, alpha * .74), cTip = tint(coreRgb, alpha * .16);
            g.quads.add(new GpuSkillFx.Quad(
                    g.vertex(base.add(d0.scale(radius * .92)), 0, 18f, cBase),
                    g.vertex(base.add(d1.scale(radius * .92)), 1, 18f, cBase),
                    g.vertex(mid.add(d1.scale(radius * 1.04)), 1, 18.4f, cMid),
                    g.vertex(mid.add(d0.scale(radius * 1.04)), 0, 18.4f, cMid)));
            // Upper needle-sharp taper (mid -> apex)
            if (g.quads.size() < g.limit) {
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(mid.add(d0.scale(radius * 1.04)), 0, 18.4f, cMid),
                        g.vertex(mid.add(d1.scale(radius * 1.04)), 1, 18.4f, cMid),
                        g.vertex(top.add(d1.scale(radius * .025)), 1, 19f, cTip),
                        g.vertex(top.add(d0.scale(radius * .025)), 0, 19f, cTip)));
            }
        }
    }

    /** Volumetric 3D diamond/crystal shard or glowing orb droplet. */
    static void crystal(GpuSkillFx.Geometry g, Vec3 center, double r, double h, int rgb, double alpha, int material) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 top = center.add(0, h, 0), bot = center.add(0, -h, 0);
        Vec3[] ring = {
                center.add(r, 0, 0), center.add(0, 0, r),
                center.add(-r, 0, 0), center.add(0, 0, -r)
        };
        int col = tint(rgb, alpha);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            Vec3 a = ring[i], b = ring[(i + 1) % 4];
            g.surface(top, a, b, b, col, material);
            g.surface(bot, b, a, a, col, material);
        }
    }

    /** Translucent glowing curved slash ribbon in 3D space (angled crescent blade). */
    static void slashRibbon(GpuSkillFx.Geometry g, Vec3 center, Vec3 forward, Vec3 side,
                            double radius, double width, double startAngle, double endAngle,
                            double tiltRad, int outerRgb, int coreRgb, double alpha, int segments) {
        if (g.propsOnly()) return;
        if (alpha < 0.01) return;
        Vec3 tiltUp = UP.scale(Math.cos(tiltRad)).add(side.scale(Math.sin(tiltRad)));
        Vec3 tiltSide = forward.cross(tiltUp).normalize();
        for (int i = 0; i < segments && g.quads.size() < g.limit; i++) {
            double t0 = i / (double) segments, t1 = (i + 1) / (double) segments;
            double a0 = startAngle + (endAngle - startAngle) * t0;
            double a1 = startAngle + (endAngle - startAngle) * t1;
            Vec3 d0 = forward.scale(Math.cos(a0)).add(tiltSide.scale(Math.sin(a0)));
            Vec3 d1 = forward.scale(Math.cos(a1)).add(tiltSide.scale(Math.sin(a1)));
            double w0 = width * Math.sin(t0 * Math.PI);
            double w1 = width * Math.sin(t1 * Math.PI);
            g.surface(center.add(d0.scale(radius - w0)), center.add(d0.scale(radius + w0 * .35)),
                    center.add(d1.scale(radius + w1 * .35)), center.add(d1.scale(radius - w1)),
                    tint(outerRgb, alpha * .86), 2);
            g.surface(center.add(d0.scale(radius - w0 * .22)), center.add(d0.scale(radius + w0 * .22)),
                    center.add(d1.scale(radius + w1 * .22)), center.add(d1.scale(radius - w1 * .22)),
                    tint(coreRgb, alpha), 2);
        }
    }

    /**
     * Short cast accent terminating on a spark or glyph. Keep the arc outside the supplied
     * radius and let it fade at the tail. The shield itself follows its recipient separately.
     */
    static void wardWisp(GpuSkillFx.Geometry g, Vec3 center, Vec3 heading, double radius,
                         double span, double rise, int body, int rim, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < .01 || g.quads.size() >= g.limit) return;
        Vec3 side = rightOf(heading);
        Vec3 prev = null, prevEdge = null;
        int clear = tint(body, 0), prevColor = 0;
        for (int i = 0; i <= 8 && g.quads.size() < g.limit; i++) {
            double u = i / 8.0, tail = 1 - u;
            Vec3 ray = sweep(heading, side, -tail * span);
            Vec3 p = center.add(ray.scale(radius + .24 * tail * tail)).add(0, -rise * tail, 0);
            double width = .14 * Math.sin(u * Math.PI);
            Vec3 edge = p.add(ray.scale(width)).add(0, -.64 * width, 0);
            int color = tint(body, alpha * u * .72);
            if (prev != null) {
                g.surfaceGradient(prev, p, edge, prevEdge, prevColor, color, clear, clear, 2);
                g.line(prev, p, .009 + .012 * u, tint(rim, alpha * u * .93));
            }
            prev = p;
            prevEdge = edge;
            prevColor = color;
        }
    }

    /**
     * Organic diegetic directional energy stream (NO rectangular bounding box, NO arrowhead box highlight!).
     * Renders layered weaving energy filaments, soft flowing center wake, and trailing sparks along the path.
     */
    static void energyLane(GpuSkillFx.Geometry g, Vec3 origin, Vec3 forward, Vec3 side,
                           double length, double halfWidth, double height,
                           int spineRgb, int outerRgb, int coreRgb, double alpha) {
        if (g.propsOnly()) return;
        if (length < 0.1 || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 base = origin.add(0, height, 0), end = base.add(forward.scale(length));
        int segs = Math.clamp((int) Math.ceil(length / 1.15), 4, 12);
        // 1. Soft center flow wake (smooth sinusoidal taper at both ends — zero box edges!)
        Vec3 prevCenter = base;
        for (int i = 1; i <= segs && g.quads.size() < g.limit; i++) {
            double t0 = (i - 1) / (double) segs;
            double t1 = i / (double) segs;
            double env = Math.sin(t1 * Math.PI);
            Vec3 cur = base.lerp(end, t1).add(0, 0.04 * env, 0);
            g.line(prevCenter, cur, Math.max(0.045, halfWidth * 0.24 * (0.35 + 0.65 * env)),
                    tint(coreRgb, alpha * (0.45 + 0.40 * env)));
            g.line(prevCenter, cur, Math.max(0.08, halfWidth * 0.42 * env),
                    tint(outerRgb, alpha * 0.34 * env));
            prevCenter = cur;
        }
        // 2. Three organically weaving wind/energy filaments undulating smoothly within halfWidth
        double phaseSeed = (origin.x * 0.7 + origin.z * 1.1) * 0.6;
        for (int strand = -1; strand <= 1 && g.quads.size() < g.limit; strand++) {
            Vec3 prev = null;
            for (int i = 0; i <= segs; i++) {
                double frac = i / (double) segs;
                double env = Math.sin(frac * Math.PI);
                double lateral = (strand * 0.46 + 0.26 * Math.sin(frac * 5.2 + strand * 2.1 + phaseSeed)) * halfWidth * env;
                double lift = (0.06 + 0.18 * Math.abs(Math.sin(frac * 3.8 + strand))) * env;
                Vec3 pt = base.lerp(end, frac).add(side.scale(lateral)).add(0, lift, 0);
                if (prev != null) {
                    int col = strand == 0 ? coreRgb : outerRgb;
                    g.line(prev, pt, Math.max(0.026, halfWidth * 0.085 * (0.4 + 0.6 * env)),
                            tint(col, alpha * (0.42 + 0.42 * env)));
                }
                prev = pt;
            }
        }
    }

    /** Undulating dimensional void plasma curtain rising from a jagged ground chasm (Ender Dragon R). */
    static void voidCurtain(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side,
                            double length, double halfW, double maxHeight, double age,
                            int chasmRgb, int wallRgb, int crestRgb, double alpha) {
        if (length < 0.2 || alpha < 0.01) return;
        int segs = 16;
        // Jagged obsidian-dark ground chasm strip
        for (int i = 0; i < segs && g.quads.size() < g.limit; i++) {
            double t0 = i / (double) segs, t1 = (i + 1) / (double) segs;
            double j0 = Math.sin(i * 2.7 + 0.5) * halfW * .35;
            double j1 = Math.sin((i + 1) * 2.7 + 0.5) * halfW * .35;
            Vec3 b0 = floor.add(fwd.scale(length * t0)).add(side.scale(j0));
            Vec3 b1 = floor.add(fwd.scale(length * t1)).add(side.scale(j1));
            double env0 = Math.sin(t0 * Math.PI), env1 = Math.sin(t1 * Math.PI);
            double w0 = halfW * (.22 + .58 * env0), w1 = halfW * (.22 + .58 * env1);
            // Dark dimensional fissure floor
            g.surface(b0.add(side.scale(-w0)), b0.add(side.scale(w0)),
                    b1.add(side.scale(w1)), b1.add(side.scale(-w1)), tint(chasmRgb, alpha * .92), 0);
            // Undulating vertical translucent plasma curtain (continuous wavy wall, NOT spikes!)
            double h0 = maxHeight * (.42 + .58 * env0) * (.76 + .24 * Math.sin(age * .45 + i * .95));
            double h1 = maxHeight * (.42 + .58 * env1) * (.76 + .24 * Math.sin(age * .45 + (i + 1) * .95));
            double sway0 = Math.sin(age * .35 + i * .7) * .22;
            double sway1 = Math.sin(age * .35 + (i + 1) * .7) * .22;
            Vec3 top0 = b0.add(side.scale(sway0)).add(0, h0, 0);
            Vec3 top1 = b1.add(side.scale(sway1)).add(0, h1, 0);
            if (g.quads.size() < g.limit) {
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(b0, 0, 18f, tint(wallRgb, alpha * .78)),
                        g.vertex(b1, 1, 18f, tint(wallRgb, alpha * .78)),
                        g.vertex(top1, 1, 19f, tint(crestRgb, alpha * .18)),
                        g.vertex(top0, 0, 19f, tint(crestRgb, alpha * .18))));
            }
            // Twin side shimmer veils framing the curtain
            for (int s : new int[]{-1, 1}) {
                if (g.quads.size() >= g.limit) break;
                Vec3 sb0 = b0.add(side.scale(s * w0 * .62)), sb1 = b1.add(side.scale(s * w1 * .62));
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(sb0, 0, 18f, tint(crestRgb, alpha * .42)),
                        g.vertex(sb1, 1, 18f, tint(crestRgb, alpha * .42)),
                        g.vertex(sb1.add(0, h1 * .55, 0), 1, 19f, tint(wallRgb, alpha * .08)),
                        g.vertex(sb0.add(0, h0 * .55, 0), 0, 19f, tint(wallRgb, alpha * .08))));
            }
            // Bright jagged rift edge crack
            g.line(b0.add(0, .06, 0), b1.add(0, .06, 0), .075, tint(crestRgb, alpha));
        }
        // Drifting floating amethyst rift fragments hovering above the curtain
        for (int i = 0; i < 7 && g.quads.size() < g.limit; i++) {
            double frac = (i + .5) / 7.0;
            double lift = .8 + 1.8 * ((age * .06 + i * .23) % 1.0);
            double off = Math.sin(age * .4 + i * 2.1) * halfW * .85;
            Vec3 p = floor.add(fwd.scale(length * frac)).add(side.scale(off)).add(0, lift, 0);
            crystal(g, p, .16, .22, i % 2 == 0 ? crestRgb : wallRgb, alpha * .88, 2);
        }
    }

    /** Volumetric billowing flame/breath plume cone (multi-layered arched vapor waves, NOT needles!). */
    static void breathPlume(GpuSkillFx.Geometry g, Vec3 mouth, Vec3 floor, Vec3 fwd, Vec3 side,
                            double length, double halfAngleRad, double age,
                            int deepRgb, int midRgb, int brightRgb, double alpha) {
        if (g.propsOnly()) return;
        if (length < 0.2 || alpha < 0.01) return;
        // 4 rolling arched vapor waves sweeping down the cone
        for (int waveIdx = 0; waveIdx < 4; waveIdx++) {
            double phase = (age * .13 + waveIdx * .25) % 1.0;
            double dist = Math.max(.6, length * (.12 + .88 * phase));
            double waveAlpha = alpha * Math.sin(phase * Math.PI);
            double yBase = mouth.y * (1 - phase * .78) + floor.y * (phase * .78);
            double thickness = .35 + .65 * phase;
            int segs = 14;
            for (int i = 0; i < segs && g.quads.size() < g.limit; i++) {
                double f0 = (i / (double) segs) * 2 - 1, f1 = ((i + 1) / (double) segs) * 2 - 1;
                double a0 = f0 * halfAngleRad, a1 = f1 * halfAngleRad;
                double arch0 = Math.cos(f0 * Math.PI * .5), arch1 = Math.cos(f1 * Math.PI * .5);
                Vec3 d0 = sweep(fwd, side, a0), d1 = sweep(fwd, side, a1);
                Vec3 p0 = new Vec3(floor.x + d0.x * dist, yBase + .35 * arch0, floor.z + d0.z * dist);
                Vec3 p1 = new Vec3(floor.x + d1.x * dist, yBase + .35 * arch1, floor.z + d1.z * dist);
                double h0 = (.35 + .95 * phase) * (.35 + .65 * arch0);
                double h1 = (.35 + .95 * phase) * (.35 + .65 * arch1);
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(p0.subtract(d0.scale(thickness * .4)), 0, 18f, tint(midRgb, waveAlpha * .82)),
                        g.vertex(p1.subtract(d1.scale(thickness * .4)), 1, 18f, tint(midRgb, waveAlpha * .82)),
                        g.vertex(p1.add(0, h1, 0), 1, 19f, tint(brightRgb, waveAlpha * .28)),
                        g.vertex(p0.add(0, h0, 0), 0, 19f, tint(brightRgb, waveAlpha * .28))));
            }
        }
        // Continuous undulating lateral breath-mist ribbons flowing from mouth to cone rim
        for (int stream = -2; stream <= 2; stream++) {
            double frac = stream / 2.0;
            Vec3 prev = mouth;
            for (int seg = 1; seg <= 6 && g.quads.size() < g.limit; seg++) {
                double t = seg / 6.0;
                double sway = Math.sin(age * .55 + seg * 1.1 + stream * 1.7) * .12 * t;
                Vec3 dir = sweep(fwd, side, frac * halfAngleRad * .86 + sway);
                double y = mouth.y * (1 - t * .75) + (floor.y + .28) * (t * .75) + Math.sin(age * .7 + seg + stream) * .18 * t;
                Vec3 next = new Vec3(floor.x + dir.x * length * t, y, floor.z + dir.z * length * t);
                double w = .14 + .28 * t;
                g.line(prev, next, w, tint(stream == 0 ? brightRgb : midRgb, alpha * (.68 - .32 * t)));
                g.line(prev, next, w * .42, tint(deepRgb, alpha * .52));
                prev = next;
            }
        }
        // Crisp outer cone perimeter floor arc
        shockArc(g, floor.add(0, .10, 0), fwd, side, length, halfAngleRad, .24, brightRgb, midRgb, alpha * .92, 24);
    }

    /** Paired curved interlocking jaws / pincer mandibles snapping shut from both sides (Dragon Q2, Cave Spider Q). */
    static void dragonJaws(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side,
                           double reach, double halfAngleRad, double snap,
                           int boneRgb, int edgeRgb, int fangRgb, double alpha) {
        if (alpha < 0.01) return;
        double close = 1.0 - .58 * Math.clamp(snap, 0, 1);
        for (int s : new int[]{-1, 1}) {
            Vec3 prev = floor.add(side.scale(s * .48)).add(0, .55, 0);
            int segs = 7;
            for (int i = 1; i <= segs && g.quads.size() < g.limit; i++) {
                double t = i / (double) segs;
                // Curved jawbone sweeping outward then curving inward to meet at the bite tip
                double bulge = Math.sin(t * Math.PI) * halfAngleRad * close;
                double ang = s * (bulge * .95 + (1 - t) * .22);
                double r = reach * (.18 + .82 * t);
                Vec3 dir = sweep(fwd, side, ang);
                Vec3 next = floor.add(dir.scale(r)).add(0, .55 - .28 * t + Math.sin(t * Math.PI) * .22, 0);
                double thick = .18 * (1 - .45 * t);
                g.line(prev, next, thick * 1.4, tint(edgeRgb, alpha * .88));
                g.line(prev, next, thick * .62, tint(boneRgb, alpha * .95));
                // Inward-pointing serrated curved fangs along the jaw!
                if (i >= 2 && i <= 6 && g.quads.size() < g.limit) {
                    Vec3 inward = side.scale(-s * (.38 + .25 * (1 - t))).add(fwd.scale(.22));
                    Vec3 fangTip = next.add(inward).add(0, -.14, 0);
                    Vec3 fangBaseA = prev.lerp(next, .55).add(0, .16, 0);
                    Vec3 fangBaseB = next.add(0, -.04, 0);
                    g.surface(fangBaseA, fangBaseB, fangTip, fangTip, tint(fangRgb, alpha), 2);
                    g.line(fangBaseA, fangTip, .03, tint(edgeRgb, alpha * .92));
                }
                prev = next;
            }
        }
        // Crisp crescent bite-impact wave at jaw closure
        shockArc(g, floor.add(0, .20, 0), fwd, side, reach * (.45 + .55 * snap), halfAngleRad * (.6 + .4 * close),
                .34, fangRgb, edgeRgb, alpha * .9, 20);
    }

    /** Sunken swirling abyssal whirlpool funnel (Elder Guardian R — ZERO vertical spike!). */
    static void whirlpoolEye(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age,
                             int deepRgb, int tealRgb, int foamRgb, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < 0.01) return;
        // Outer crisp containment rim
        shockRing(g, floor.add(0, .08, 0), radius, .28, foamRgb, tealRgb, alpha * .95, 36);
        // 3 nested counter-rotating sunken vortex rings descending toward the abyssal eye
        for (int tier = 0; tier < 3; tier++) {
            double r = radius * (.72 - tier * .21);
            double y = .22 - tier * .06;
            shockRing(g, floor.add(0, y, 0), r, .18 - tier * .03, tier == 2 ? 0xFFFFFF : foamRgb, tealRgb, alpha * (.78 + .08 * tier), 28);
        }
        // 5 swirling logarithmic current ribbons spiraling smoothly inward into the dark center eye
        for (int arm = 0; arm < 5; arm++) {
            double baseAng = arm * Math.PI * 2 / 5 + age * .22;
            Vec3 prev = floor.add(Math.cos(baseAng) * radius * .96, .16, Math.sin(baseAng) * radius * .96);
            for (int seg = 1; seg <= 9 && g.quads.size() < g.limit; seg++) {
                double t = seg / 9.0;
                double rad = radius * .96 * Math.pow(1 - t * .88, 1.15);
                double ang = baseAng + t * 2.85;
                double y = .16 + .28 * Math.sin(t * Math.PI) * (1 - t * .5);
                Vec3 next = floor.add(Math.cos(ang) * rad, y, Math.sin(ang) * rad);
                g.line(prev, next, .11 * (1 - t * .5), tint(tealRgb, alpha * .9));
                g.line(prev, next, .045 * (1 - t * .3), tint(foamRgb, alpha));
                prev = next;
            }
        }
        // Flat glowing ancient sea-eye disc at the whirlpool center (NO vertical pillar!)
        int sides = 12;
        double eyeR = Math.min(1.05, radius * .26);
        Vec3 center = floor.add(0, .05, 0);
        for (int i = 0; i < sides && g.quads.size() < g.limit; i++) {
            double a0 = age * .18 + Math.PI * 2 * i / sides, a1 = age * .18 + Math.PI * 2 * (i + 1) / sides;
            Vec3 p0 = center.add(Math.cos(a0) * eyeR, 0, Math.sin(a0) * eyeR);
            Vec3 p1 = center.add(Math.cos(a1) * eyeR, 0, Math.sin(a1) * eyeR);
            g.surface(center, p0, p1, p1, tint(deepRgb, alpha * .88), 0);
            g.line(p0.add(0, .03, 0), p1.add(0, .03, 0), .045, tint(0x88FFF0, alpha));
        }
        // Horizontal spinning cross-slit iris inside the sunken eye
        double irisAng = -age * .14;
        Vec3 irisDir = new Vec3(Math.cos(irisAng), 0, Math.sin(irisAng));
        g.line(center.subtract(irisDir.scale(eyeR * .75)).add(0, .06, 0),
                center.add(irisDir.scale(eyeR * .75)).add(0, .06, 0), .09, tint(0xFF9C42, alpha * .95));
    }

    /** Pressurized billowing white steam clouds expanding outward (Blaze W — authentic vapor plumes!). */
    static void steamCloud(GpuSkillFx.Geometry g, Vec3 floor, double radius, double wave, double age, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < 0.01) return;
        int mistWhite = 0xF4FBFF, steamCyan = 0xCBE8F2, warmVapor = 0xE6EEF2;
        // Soft expanding vapor pressure ring
        shockRing(g, floor.add(0, .18, 0), .5 + (radius - .5) * wave, .48 * (1 - .35 * wave), mistWhite, steamCyan, alpha * .75, 28);
        // 8 billowing 3D translucent vapor puffs expanding radially & rising like steam vents
        for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
            double ang = i * Math.PI / 4 + age * .07;
            double dist = (.45 + (radius - .55) * wave) * (.82 + .18 * Math.sin(i * 2.3));
            double lift = .32 + .95 * wave + .22 * (i % 3);
            double puffR = (.34 + .42 * wave) * (.85 + .15 * (i % 2));
            Vec3 c = floor.add(Math.cos(ang) * dist, lift, Math.sin(ang) * dist);
            // Smooth rounded 3D steam billow clouds (no 4-sided diamond corners)
            roundSmokePuff3D(g, c, puffR, puffR * .72, warmVapor, mistWhite, alpha * .52);
            // Curling pressurized steam jet ring near vent mouth
            if (i % 2 == 0) {
                Vec3 ventDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                Vec3 ventMid = floor.add(ventDir.scale(dist * .52)).add(0, .65 + .25 * wave, 0);
                g.line(floor.add(0, .75, 0), ventMid, .22 * (1 - .4 * wave), tint(mistWhite, alpha * .52));
            }
        }
        // Rising central cooling vent dome
        shockRing(g, floor.add(0, .55 + .75 * wave, 0), .65 + 1.15 * wave, .32, mistWhite, warmVapor, alpha * .62, 22);
    }

    /** Erupting central magma geyser + parabolic molten magma arcs across solid caldera (Magma Cube R). */
    static void lavaFountain(GpuSkillFx.Geometry g, Vec3 floor, double outerR, double innerR, double age,
                             int basaltRgb, int lavaRgb, int goldRgb, double alpha) {
        if (g.propsOnly()) return;
        // Central erupting volcanic core column (shows maximum heat/damage at dead center!)
        double corePulse = .82 + .18 * Math.sin(age * .55);
        Vec3 cTop = floor.add(0, 1.85 * corePulse, 0);
        g.line(floor.add(0, .08, 0), cTop, .34, tint(lavaRgb, alpha * .90));
        g.line(floor.add(0, .10, 0), cTop.add(0, .25, 0), .14, tint(goldRgb, alpha));
        shockRing(g, floor.add(0, .12, 0), .85 * corePulse, .22, goldRgb, lavaRgb, alpha * .88, 20);

        double rimBaseR = innerR > .2 ? (outerR + innerR) * .5 : outerR * .32;
        for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
            double ang = i * Math.PI / 4 + age * .03;
            Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 base = floor.add(radial.scale(rimBaseR));
            // Jagged basalt boulder at outer crater rim
            crystal(g, floor.add(radial.scale(outerR * .95)).add(0, .28, 0), .36, .34, basaltRgb, alpha * .92, 0);
            // Parabolic molten lava fountain arcing from hot inner core outward across the solid caldera
            double cycle = (age * .12 + i * .19) % 1.0;
            Vec3 prev = base.add(0, .22, 0);
            for (int seg = 1; seg <= 5 && g.quads.size() < g.limit; seg++) {
                double t = seg / 5.0;
                double arcH = 1.95 * Math.sin(t * Math.PI) * (.75 + .25 * Math.sin(age * .4 + i));
                double drift = t * (outerR * .58);
                Vec3 next = base.add(radial.scale(drift)).add(0, .22 + arcH, 0);
                g.line(prev, next, .13 * (1 - .35 * t), tint(lavaRgb, alpha * .92));
                g.line(prev, next, .055, tint(goldRgb, alpha));
                prev = next;
            }
            // Glowing magma globule along the arc
            double gH = 1.95 * Math.sin(cycle * Math.PI);
            crystal(g, base.add(radial.scale(cycle * outerR * .58)).add(0, .25 + gH, 0), .16, .16, goldRgb, alpha, 2);
        }
    }

    /**
     * Sculpted multi-faceted 3D fantasy tectonic crag spire + flanking rock splinter.
     * Watertight 4-sided asymmetric tapered rock prism whose front face aligns flush with {@code base}
     * (never overshooting sector boundaries) while keeping quad count compact (8 quads).
     */
    static void stoneSlab(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, Vec3 side,
                          double width, double height, double tiltFwd, int rockRgb, int glowRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 8 >= g.limit) return;
        Vec3 f = flatDir(fwd);
        Vec3 r = rightOf(f);
        int rockLight = darken(rockRgb, 1.22);
        int rockMid = rockRgb;
        int rockDark = darken(rockRgb, 0.64);
        int rockDeep = darken(rockRgb, 0.44);
        double halfW = width * 0.50;
        double depth = Math.max(0.24, width * 0.42);

        // Asymmetric 4-corner rock footprint flush at front (+0 f) and recessed behind (-depth f)
        Vec3 bFL = base.add(r.scale(-halfW * 0.94));
        Vec3 bFR = base.add(r.scale(halfW * 1.02));
        Vec3 bBR = base.add(r.scale(halfW * 0.68)).subtract(f.scale(depth * 0.92));
        Vec3 bBL = base.add(r.scale(-halfW * 0.76)).subtract(f.scale(depth * 1.06));

        double clampedTilt = Math.min(0.0, tiltFwd);
        Vec3 apex = base.add(f.scale(height * clampedTilt - depth * 0.28))
                .add(r.scale(width * 0.06)).add(0, height, 0);
        if (!g.propsOnly()) {
            // Compact 5-quad closed 4-sided asymmetric rock spire preserving headless slot quad budgets (<= 300)
            g.surface(bFL, bFR, apex, apex, tint(rockLight, alpha * 0.97), 0);
            g.surface(bFR, bBR, apex, apex, tint(rockDark, alpha * 0.96), 0);
            g.surface(bBL, bFL, apex, apex, tint(rockMid, alpha * 0.96), 0);
            g.surface(bBR, bBL, apex, apex, tint(rockDeep, alpha * 0.95), 0);
            g.line(bFL.lerp(bFR, 0.42), apex, 0.048, tint(glowRgb, alpha * 0.95));
            return;
        }
        Vec3 shoulderL = bFL.lerp(apex, 0.58).add(r.scale(-halfW * 0.16));
        Vec3 shoulderR = bFR.lerp(apex, 0.64).add(r.scale(halfW * 0.14));

        // 4 watertight multi-shaded crag faces + 1 flanking rock splinter + 2 fracture veins (8 quads total!)
        g.surface(bFL, bFR, shoulderR, shoulderL, tint(rockLight, alpha * 0.97), 0);
        g.surface(shoulderL, shoulderR, apex, apex, tint(rockMid, alpha * 0.98), 0);
        g.surface(bFR, bBR, apex, shoulderR, tint(rockDark, alpha * 0.96), 0);
        g.surface(bBL, bFL, shoulderL, apex, tint(rockMid, alpha * 0.96), 0);
        g.surface(bBR, bBL, apex, apex, tint(rockDeep, alpha * 0.95), 0);
        // Secondary jagged basal splinter crag
        Vec3 spTip = bFL.add(r.scale(-halfW * 0.28)).subtract(f.scale(depth * 0.35)).add(0, height * 0.46, 0);
        g.surface(bFL, bBL, spTip, spTip, tint(rockDark, alpha * 0.94), 0);
        // Glowing elemental fracture seams
        g.line(bFL.lerp(bFR, 0.36), shoulderL, 0.044, tint(glowRgb, alpha * 0.90));
        g.line(shoulderL, apex, 0.050, tint(glowRgb, alpha * 0.96));
    }

    /** Segmented emerald bamboo culm with horizontal node joints & leaf tufts (Panda R). */
    static void bambooStalk(GpuSkillFx.Geometry g, Vec3 base, double height, double age, int seed,
                            int stalkRgb, int nodeRgb, int leafRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double swayX = Math.sin(age * .12 + seed) * .12;
        double swayZ = Math.cos(age * .10 + seed * 1.3) * .12;
        Vec3 prev = base;
        int joints = 4;
        for (int j = 1; j <= joints && g.quads.size() < g.limit; j++) {
            double t = j / (double) joints;
            Vec3 next = base.add(swayX * t * t, height * t, swayZ * t * t);
            g.line(prev, next, .13, tint(stalkRgb, alpha * .94));
            g.line(prev, next, .05, tint(nodeRgb, alpha * .88));
            // Bamboo node joint ring
            shockRing(g, next, .16, .04, 0xFFFDF5, nodeRgb, alpha * .9, 8);
            // Swaying bamboo leaf blades sprouting from upper nodes
            if (j >= 2) {
                for (int s : new int[]{-1, 1}) {
                    double la = seed * 1.7 + j * 2.1 + (s > 0 ? 0 : Math.PI);
                    Vec3 lDir = new Vec3(Math.cos(la), -.18, Math.sin(la));
                    g.line(next, next.add(lDir.scale(.65)), .06, tint(leafRgb, alpha * .9));
                }
            }
            prev = next;
        }
    }

    /** Hollow obsidian-framed End Portal monolith gate (Enderman R Night Court). */
    static void voidGate(GpuSkillFx.Geometry g, Vec3 base, Vec3 tangent, double width, double height,
                         int frameRgb, int portalRgb, int edgeRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 bL = base.add(tangent.scale(-width * .5)), bR = base.add(tangent.scale(width * .5));
        Vec3 tL = bL.add(0, height, 0), tR = bR.add(0, height, 0);
        // Shimmering vertical portal sheet inside the frame
        g.quads.add(new GpuSkillFx.Quad(
                g.vertex(bL, 0, 18f, tint(portalRgb, alpha * .52)),
                g.vertex(bR, 1, 18f, tint(portalRgb, alpha * .52)),
                g.vertex(tR, 1, 19f, tint(edgeRgb, alpha * .22)),
                g.vertex(tL, 0, 19f, tint(edgeRgb, alpha * .22))));
        // Dark obsidian hollow arch border + neon outline
        g.line(bL, tL, .14, tint(frameRgb, alpha * .95));
        g.line(bR, tR, .14, tint(frameRgb, alpha * .95));
        g.line(tL, tR, .14, tint(frameRgb, alpha * .95));
        g.line(bL, tL, .045, tint(edgeRgb, alpha));
        g.line(bR, tR, .045, tint(edgeRgb, alpha));
        g.line(tL, tR, .045, tint(edgeRgb, alpha));
    }

    /** Crisp ground bullseye / targeting reticle under hit enemies (Elder Guardian Q impact). */
    static void targetBullseye(GpuSkillFx.Geometry g, Vec3 floor, double age, int outerRgb, int coreRgb, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < 0.01) return;
        double pulse = .88 + .12 * Math.sin(age * .8);
        double rOuter = 1.15 * pulse, rInner = .58 * pulse;
        shockRing(g, floor.add(0, .08, 0), rOuter, .14, coreRgb, outerRgb, alpha, 24);
        shockRing(g, floor.add(0, .10, 0), rInner, .10, 0xFFFFFF, coreRgb, alpha * .95, 20);
        // 4 cardinal crosshair ticks pointing inward to the target
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double ang = i * Math.PI / 2 + age * .08;
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            g.line(floor.add(d.scale(rInner * .65)).add(0, .11, 0),
                    floor.add(d.scale(rOuter * 1.22)).add(0, .11, 0), .06, tint(coreRgb, alpha));
        }
    }

    /**
     * Ancient weathered stone-brick masonry with glowing cyan mortar fissures, central diamond rune,
     * and churning seafoam base matching elder_guardian/reef.png!
     */
    static void crackedBrickGlow(GpuSkillFx.Geometry g, Vec3 cellCenter, double age, double alpha, boolean wallProfile) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        // stone_brick_wall post half-width = 0.25 (connected panel = 0.1875); 0.275 rides cleanly proud of wall!
        double h = wallProfile ? .275 : .508;
        double span = wallProfile ? .265 : .502;
        double hh = 0.502;
        int col = tint(0x2CE8FF, alpha * 0.98);
        Vec3[] normals = {new Vec3(1, 0, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 0, -1)};
        Vec3[] tangents = {new Vec3(0, 0, 1), new Vec3(0, 0, -1), new Vec3(-1, 0, 0), new Vec3(1, 0, 0)};
        // 4 vertical masonry faces rendered via LOL mode 4 (stone bricks + pulsing cyan cracks + diamond rune!)
        for (int f = 0; f < 4 && g.quads.size() < g.limit; f++) {
            Vec3 fc = cellCenter.add(normals[f].scale(h));
            Vec3 t = tangents[f];
            Vec3 b0 = fc.add(t.scale(-span)).add(0, -hh, 0);
            Vec3 b1 = fc.add(t.scale(span)).add(0, -hh, 0);
            Vec3 t1 = fc.add(t.scale(span)).add(0, hh, 0);
            Vec3 t0 = fc.add(t.scale(-span)).add(0, hh, 0);
            g.lolSurface(b0, b1, t1, t0, 0f, 0f, 1f, 1f, col, 4);
            // Surging turquoise seafoam lapping at the base of the wall (matches reef.png!)
            Vec3 f0 = fc.add(t.scale(-span * 1.15)).add(normals[f].scale(0.06)).add(0, -hh + 0.02, 0);
            Vec3 f1 = fc.add(t.scale(span * 1.15)).add(normals[f].scale(0.06)).add(0, -hh + 0.02, 0);
            Vec3 ft1 = f1.add(normals[f].scale(0.18)).add(0, 0.42 + 0.06 * Math.sin(age * 0.45 + f), 0);
            Vec3 ft0 = f0.add(normals[f].scale(0.18)).add(0, 0.42 + 0.06 * Math.cos(age * 0.45 + f), 0);
            g.lolSurface(f0, f1, ft1, ft0, 0f, 0f, 1f, 1f, tint(0x1AE0E8, alpha * 0.85), 2);
        }
        // Top capstone with glowing rune masonry
        Vec3 top = cellCenter.add(0, hh, 0);
        g.lolSurface(top.add(-span, 0, -span), top.add(span, 0, -span),
                top.add(span, 0, span), top.add(-span, 0, span), 0f, 0f, 1f, 1f, col, 4);
    }

    /**
     * LOL Viktor Death-Ray style volumetric plasma laser beam (crossed 3D ribbons using lolMode 1 +
     * blinding white core + intense eye muzzle star-flare + flying directional impact sparks!).
     */
    static void lolPlasmaLaser(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, double halfWidth, double age,
                               int outerRgb, int midRgb, double alpha, boolean groundCut) {
        if (g.propsOnly()) return;
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 delta = end.subtract(start);
        double len = delta.length();
        if (len < 0.15) return;
        Vec3 dir = delta.scale(1.0 / len);
        Vec3 side = Math.abs(dir.y) < 0.92 ? dir.cross(new Vec3(0, 1, 0)).normalize() : new Vec3(1, 0, 0);
        Vec3 up = side.cross(dir).normalize();
        double pulse = 0.88 + 0.12 * Math.sin(age * 2.1);

        // 3 crossed volumetric beam planes (horizontal, vertical, 45° diagonal) rendered via lolMode 1!
        Vec3[] axes = {side, up, side.add(up).normalize(), side.subtract(up).normalize()};
        int segs = Math.clamp((int) Math.ceil(len / 2.5), 3, 7);
        for (int aIdx = 0; aIdx < axes.length && g.quads.size() < g.limit; aIdx++) {
            Vec3 ax = axes[aIdx];
            double wOuter = halfWidth * (aIdx < 2 ? 1.35 : 0.95) * pulse;
            int col = tint(aIdx < 2 ? outerRgb : midRgb, alpha * (aIdx < 2 ? 0.94 : 0.86));
            for (int s = 0; s < segs && g.quads.size() < g.limit; s++) {
                float v0 = s / (float) segs;
                float v1 = (s + 1) / (float) segs;
                Vec3 p0 = start.lerp(end, v0);
                Vec3 p1 = start.lerp(end, v1);
                g.lolQuad(
                        p0.subtract(ax.scale(wOuter)), 0f, v0,
                        p0.add(ax.scale(wOuter)), 1f, v0,
                        p1.add(ax.scale(wOuter)), 1f, v1,
                        p1.subtract(ax.scale(wOuter)), 0f, v1, col, 1);
                // Double-sided so visible from all MOBA camera angles!
                g.lolQuad(
                        p0.add(ax.scale(wOuter)), 1f, v0,
                        p0.subtract(ax.scale(wOuter)), 0f, v0,
                        p1.subtract(ax.scale(wOuter)), 0f, v1,
                        p1.add(ax.scale(wOuter)), 1f, v1, col, 1);
            }
        }
        // Intense radial starburst muzzle flare at Guardian's eye!
        double flareR = halfWidth * 2.35 * pulse;
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            double ang = i * Math.PI / 3.0 + age * 0.45;
            Vec3 ray = side.scale(Math.cos(ang)).add(up.scale(Math.sin(ang)));
            g.line(start.subtract(ray.scale(flareR)), start.add(ray.scale(flareR)), halfWidth * 0.22, tint(0xFFFFFF, alpha * 0.95));
            g.line(start.subtract(ray.scale(flareR * 1.3)), start.add(ray.scale(flareR * 1.3)), halfWidth * 0.40, tint(outerRgb, alpha * 0.65));
        }
        // Directional flying golden-white sparks shearing off along the beam path (Viktor laser cut feel!)
        int sparks = groundCut ? 12 : 6;
        for (int i = 0; i < sparks && g.quads.size() < g.limit; i++) {
            double frac = ((age * 0.08 + i / (double) sparks) % 1.0);
            double spread = (Math.sin(i * 17.3 + age * 1.4)) * halfWidth * 2.2;
            double lift = Math.abs(Math.cos(i * 11.7 + age * 1.8)) * halfWidth * 2.4;
            Vec3 p = start.lerp(end, frac).add(side.scale(spread)).add(up.scale(lift * 0.5 - (groundCut ? 0.65 : 0)));
            Vec3 tail = p.subtract(dir.scale(0.65 + (i % 3) * 0.25)).add(side.scale(spread * 0.25)).add(0, 0.22, 0);
            g.line(p, tail, 0.036, tint(i % 2 == 0 ? 0xFFF7D6 : midRgb, alpha * 0.92));
        }
        // #6a & #7a: Clean narrow organic seared laser-scorch glint seam + sparkling vapor sparks (ZERO flat rectangular Voronoi box!)
        if (groundCut) {
            Vec3 gStart = new Vec3(start.x, start.y - 0.94, start.z);
            Vec3 gEnd = new Vec3(end.x, end.y - 0.94, end.z);
            Vec3 gSide = flatDir(new Vec3(-dir.z, 0, dir.x));
            double seamW = Math.min(0.16, halfWidth * 0.65);
            g.line(gStart, gEnd, seamW * 1.65, tint(outerRgb, alpha * 0.42));
            g.line(gStart.add(0, 0.02, 0), gEnd.add(0, 0.02, 0), seamW * 0.62, tint(midRgb, alpha * 0.78));
            for (int k = 0; k < 5 && g.quads.size() + 2 <= g.limit; k++) {
                double f = ((age * 0.07 + k * 0.21) % 0.92) + 0.04;
                double zig = Math.sin(k * 3.7 + age * 0.9) * halfWidth * 1.1;
                Vec3 sp = gStart.lerp(gEnd, f).add(gSide.scale(zig));
                g.line(sp, sp.add(0, 0.28 + 0.22 * pulse, 0).subtract(dir.scale(0.35)), 0.032, tint(0xFFFFFF, alpha * 0.78));
            }
        }
    }

    /**
     * Realistic sculpted 3D curling ocean barrel wave carrying Drowned forward (W riptide)
     * powered by LOL lolMode 2 ocean shader (layered water refraction + frothy cresting white seafoam + side curls)!
     */
    static void oceanWaveCrest(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double halfWidth, boolean empowered,
                               int deepRgb, int aquaRgb, int foamRgb, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        int slices = empowered ? 14 : 10;
        // 5 curved profile rings from rear surging trough -> rising face -> curling barrel -> overhanging white foam lip!
        double[] profFwd = {-1.76, -0.72, 0.21, 0.62, 0.77};
        double[] profY   = { 0.04,  0.52, 1.18, 1.62, 1.12};
        double[] profW   = { 1.00,  1.00, 0.94, 0.88, 0.80};
        float[]  profV   = { 0.00f, 0.25f, 0.55f, 0.82f, 0.999f};

        Vec3[][] grid = new Vec3[profFwd.length][slices + 1];
        for (int r = 0; r < profFwd.length; r++) {
            for (int i = 0; i <= slices; i++) {
                double u = (i / (double) slices) * 2.0 - 1.0;
                double arch = 1.0 - 0.48 * u * u;
                double ripple = Math.sin(age * 0.72 + i * 0.65 - r * 0.55) * 0.09 * (r / 4.0);
                double curlAhead = (1.0 - Math.abs(u)) * 0.35 * (r / 4.0);
                double y = (profY[r] * arch + ripple) * (empowered ? 1 : .64);
                double f = (profFwd[r] + curlAhead) * halfWidth;
                double s = u * halfWidth * profW[r];
                grid[r][i] = floor.add(side.scale(s)).add(fwd.scale(f)).add(0, y, 0);
            }
        }
        int waveCol = tint(aquaRgb, alpha * 0.94);
        int deepCol = tint(deepRgb, alpha * 0.90);
        for (int r = 0; r < profFwd.length - 1 && g.quads.size() < g.limit; r++) {
            int col = r == 0 ? deepCol : waveCol;
            for (int i = 0; i < slices && g.quads.size() < g.limit; i++) {
                float u0 = i / (float) slices, u1 = (i + 1) / (float) slices;
                g.lolQuad(grid[r][i], u0, profV[r], grid[r][i + 1], u1, profV[r],
                        grid[r + 1][i + 1], u1, profV[r + 1], grid[r + 1][i], u0, profV[r + 1], col, 2);
                // Underside inside the curling barrel so visible from every camera angle!
                g.lolQuad(grid[r][i + 1], u1, profV[r], grid[r][i], u0, profV[r],
                        grid[r + 1][i], u0, profV[r + 1], grid[r + 1][i + 1], u1, profV[r + 1], deepCol, 2);
            }
        }
        // Frothy rolling white foam spray & splashing water arcs curling off the overhanging crest lip!
        for (int i = 0; i < slices && g.quads.size() < g.limit; i++) {
            Vec3 c0 = grid[3][i], c1 = grid[3][i + 1];
            Vec3 l0 = grid[4][i], l1 = grid[4][i + 1];
            g.line(c0, c1, 0.11, tint(foamRgb, alpha * 0.96));
            g.line(l0, l1, 0.085, tint(0xFFFFFF, alpha * 0.92));
            if ((i & 1) == 0) {
                double sprayPhase = (age * 0.16 + i * 0.19) % 1.0;
                Vec3 drop = l0.add(fwd.scale(0.06 + sprayPhase * 0.12)).add(0, 0.25 * Math.sin(sprayPhase * Math.PI) - sprayPhase * 0.45, 0);
                g.line(drop, drop.subtract(fwd.scale(0.22)).add(0, 0.08, 0), 0.055, tint(0xE8FFFF, alpha * (1 - sprayPhase)));
            }
        }
        // Trailing seafoam carpet spreading out behind the wave on the ground!
        Vec3 gBackL = floor.add(side.scale(-halfWidth)).add(fwd.scale(-2.6)).add(0, 0.04, 0);
        Vec3 gBackR = floor.add(side.scale(halfWidth)).add(fwd.scale(-2.6)).add(0, 0.04, 0);
        Vec3 gMidR  = floor.add(side.scale(halfWidth * .82)).add(fwd.scale(0.8)).add(0, 0.04, 0);
        Vec3 gMidL  = floor.add(side.scale(-halfWidth * .82)).add(fwd.scale(0.8)).add(0, 0.04, 0);
        g.lolSurface(gBackL, gBackR, gMidR, gMidL, 0f, 0f, 1f, 1f, tint(aquaRgb, alpha * 0.78), 2);
    }

    /** Prominent glowing faceted emerald sea-gem for Drowned E (shore, matching skill icon)! */
    static void emeraldSeaGem(GpuSkillFx.Geometry g, Vec3 center, double radius, double height, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double spin = age * 0.14;
        Vec3 top = center.add(0, height * 0.58, 0);
        Vec3 bot = center.add(0, -height * 0.52, 0);
        int faces = 6;
        for (int i = 0; i < faces && g.quads.size() < g.limit; i++) {
            double a0 = spin + i * Math.PI * 2 / faces;
            double a1 = spin + (i + 1) * Math.PI * 2 / faces;
            Vec3 r0 = center.add(Math.cos(a0) * radius, 0, Math.sin(a0) * radius);
            Vec3 r1 = center.add(Math.cos(a1) * radius, 0, Math.sin(a1) * radius);
            int cTop = tint((i & 1) == 0 ? 0x16E875 : 0x52FFA6, alpha * 0.94);
            int cBot = tint((i & 1) == 0 ? 0x098C47 : 0x14C466, alpha * 0.92);
            g.quads.add(new GpuSkillFx.Quad(g.vertex(r0, 0, 12f, cTop), g.vertex(r1, 1, 12f, cTop),
                    g.vertex(top, .5f, 13f, tint(0xD6FFE8, alpha)), g.vertex(top, .5f, 13f, tint(0xD6FFE8, alpha))));
            g.quads.add(new GpuSkillFx.Quad(g.vertex(r1, 0, 12f, cBot), g.vertex(r0, 1, 12f, cBot),
                    g.vertex(bot, .5f, 13f, tint(0x06542B, alpha)), g.vertex(bot, .5f, 13f, tint(0x06542B, alpha))));
            g.line(r0, top, .036, tint(0xD6FFE8, alpha * 0.95));
            g.line(r0, r1, .032, tint(0x88FFBF, alpha * 0.9));
        }
    }

    /** Glowing 3D thrown trident flying from Drowned to target, then dissolving into aqua sparks! */
    static void thrownTrident(GpuSkillFx.Geometry g, Vec3 origin, Vec3 target, double flightFrac, double dissolve, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 delta = target.subtract(origin);
        double dist = Math.max(0.5, delta.length());
        Vec3 dir = delta.scale(1.0 / dist);
        Vec3 right = rightOf(dir);
        double f = Math.clamp(flightFrac, 0, 1);
        // Straight flat harpoon flight (ZERO +2.2m mortar arc lift so the 3D trident and its water wake stay 100% collinear!)
        Vec3 pos = origin.lerp(target, f);
        double fade = alpha * (1.0 - Math.clamp(dissolve, 0, 1));
        if (fade < 0.02) return;
        Vec3 tail = pos.subtract(dir.scale(1.25));
        Vec3 head = pos.add(dir.scale(0.48));
        // Shaft (tail = exact rear shaft butt 柄尾 at pos - 1.25*dir)
        g.line(tail, head, .068, tint(0x16B8C4, fade));
        g.line(tail, head, .028, tint(0xE8FFFF, fade));
        // 3 Trident tines + glowing crossbar
        Vec3 barL = pos.subtract(dir.scale(0.12)).add(right.scale(-0.35));
        Vec3 barR = pos.subtract(dir.scale(0.12)).add(right.scale(0.35));
        g.line(barL, barR, .055, tint(0x52FFA6, fade));
        g.line(pos, head.add(dir.scale(0.32)), .058, tint(0xD8FFFF, fade));
        g.line(barL, barL.add(dir.scale(0.62)), .046, tint(0x38F2FF, fade));
        g.line(barR, barR.add(dir.scale(0.62)), .046, tint(0x38F2FF, fade));
        // Sparkling dissolution shards when embedded on target
        if (dissolve > 0.02) {
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.PI / 3 + dissolve * 2.2;
                Vec3 sp = pos.add(Math.cos(ang) * (0.3 + dissolve * 1.4), dissolve * 0.9, Math.sin(ang) * (0.3 + dissolve * 1.4));
                crystal(g, sp, .10 * (1 - dissolve * 0.6), .16 * (1 - dissolve * 0.6), (i & 1) == 0 ? 0x38F2FF : 0xE6FFFF, fade, 2);
            }
        }
    }

    /** Shimmering shattered mirror-glass reflection fragments (Guardian R prism ricochet & impacts)! */
    static void mirrorShards(GpuSkillFx.Geometry g, Vec3 center, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double expand = easeOut(Math.min(1.0, age / 7.0));
        int count = 8;
        for (int i = 0; i < count && g.quads.size() < g.limit; i++) {
            double ang = i * (Math.PI * 2 / count) + age * 0.09;
            double elev = ((i % 3) - 1) * 0.42;
            Vec3 radial = new Vec3(Math.cos(ang), elev, Math.sin(ang)).normalize();
            Vec3 tan = new Vec3(-Math.sin(ang), 0.25 * ((i & 1) == 0 ? 1 : -1), Math.cos(ang)).normalize();
            Vec3 up = radial.cross(tan).normalize();
            Vec3 p = center.add(radial.scale(0.45 + 0.95 * expand));
            double s = 0.24 + 0.14 * (i % 2);
            Vec3 a = p.subtract(tan.scale(s)).subtract(up.scale(s * 0.6));
            Vec3 b = p.add(tan.scale(s * 1.1)).subtract(up.scale(s * 0.2));
            Vec3 c = p.add(tan.scale(s * 0.2)).add(up.scale(s * 1.25));
            Vec3 d = p.subtract(tan.scale(s * 0.85)).add(up.scale(s * 0.55));
            int mirrorCol = tint((i & 1) == 0 ? 0xD8F8FF : 0x7CEEFF, alpha * 0.82);
            int gleamCol = tint(0xFFFFFF, alpha * 0.95);
            g.quads.add(new GpuSkillFx.Quad(g.vertex(a, 0, 12f, mirrorCol), g.vertex(b, 1, 12f, gleamCol),
                    g.vertex(c, 1, 13f, gleamCol), g.vertex(d, 0, 13f, mirrorCol)));
            g.line(a, b, .024, gleamCol);
            g.line(b, c, .024, gleamCol);
            g.line(c, a, .020, tint(0x28D8E8, alpha * 0.9));
        }
    }

    /** Solid fractured dark stone/earth boulder (Mutant Zombie W rend — NO bright neon diamond)! */
    static void stoneBoulder(GpuSkillFx.Geometry g, Vec3 center, double radius, double spin, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        int sides = 6;
        double cr = Math.cos(spin), sr = Math.sin(spin);
        Vec3 top = center.add(0, radius * 0.88, 0);
        Vec3 bot = center.add(0, -radius * 0.82, 0);
        int[] rockShades = {0x444741, 0x52554D, 0x383B35, 0x5A5648, 0x3E4239, 0x4C4A40};
        for (int i = 0; i < sides && g.quads.size() < g.limit; i++) {
            double a0 = spin + i * Math.PI * 2 / sides;
            double a1 = spin + (i + 1) * Math.PI * 2 / sides;
            double r0 = radius * (0.88 + 0.16 * Math.sin(i * 2.1));
            double r1 = radius * (0.88 + 0.16 * Math.sin((i + 1) * 2.1));
            Vec3 u0 = center.add(Math.cos(a0) * r0, radius * 0.34, Math.sin(a0) * r0);
            Vec3 u1 = center.add(Math.cos(a1) * r1, radius * 0.34, Math.sin(a1) * r1);
            Vec3 l0 = center.add(Math.cos(a0 + 0.18) * r0 * 0.95, -radius * 0.32, Math.sin(a0 + 0.18) * r0 * 0.95);
            Vec3 l1 = center.add(Math.cos(a1 + 0.18) * r1 * 0.95, -radius * 0.32, Math.sin(a1 + 0.18) * r1 * 0.95);
            int col = tint(rockShades[i % rockShades.length], alpha * 0.98);
            int dark = tint(0x282A24, alpha * 0.98);
            // Mid rocky facet
            g.quads.add(new GpuSkillFx.Quad(g.vertex(l0, 0, 8f, dark), g.vertex(l1, 1, 8f, dark),
                    g.vertex(u1, 1, 9f, col), g.vertex(u0, 0, 9f, col)));
            // Upper rocky crown
            g.quads.add(new GpuSkillFx.Quad(g.vertex(u0, 0, 8f, col), g.vertex(u1, 1, 8f, col),
                    g.vertex(top, .5f, 9f, tint(0x63665C, alpha * 0.98)), g.vertex(top, .5f, 9f, tint(0x63665C, alpha * 0.98))));
            // Lower rocky base
            g.quads.add(new GpuSkillFx.Quad(g.vertex(l1, 0, 8f, dark), g.vertex(l0, 1, 8f, dark),
                    g.vertex(bot, .5f, 9f, dark), g.vertex(bot, .5f, 9f, dark)));
            // Subtle earthen moss seam crack
            if ((i & 1) == 0) g.line(l0, u1, .030, tint(0x5B6638, alpha * 0.72));
        }
    }

    /** Massive silver-steel clamping gauntlets wrapping inward around target (Iron Golem R watch)! */
    static void golemClampHands(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double clamp = easeOut(Math.min(1.0, age / 5.0));
        double sep = 1.45 - 0.68 * clamp;
        int steelLight = 0xE2ECF4, steelMid = 0x9AA8B5, steelDark = 0x4E5B66;
        for (int s : new int[]{-1, 1}) {
            Vec3 palm = floor.add(0, 1.15, 0).add(side.scale(s * sep));
            Vec3 inDir = side.scale(-s);
            // Curved armored palm plate + 3 clamping iron fingers
            for (int f = -1; f <= 1; f++) {
                Vec3 knuckle = palm.add(fwd.scale(f * 0.28)).add(0, 0.22 - Math.abs(f) * 0.08, 0);
                Vec3 tip = knuckle.add(inDir.scale(0.52 * clamp + 0.18)).add(0, -0.18, 0);
                Vec3 low = palm.add(fwd.scale(f * 0.28)).add(0, -0.35, 0);
                g.quads.add(new GpuSkillFx.Quad(
                        g.vertex(low, 0, 8f, tint(steelDark, alpha * 0.90)),
                        g.vertex(knuckle, 1, 8f, tint(steelMid, alpha * 0.94)),
                        g.vertex(tip, 1, 9f, tint(steelLight, alpha * 0.96)),
                        g.vertex(low.add(inDir.scale(0.25)), 0, 9f, tint(steelMid, alpha * 0.88))));
                g.line(knuckle, tip, .055, tint(steelLight, alpha));
            }
            // Forearm bridge extending back toward caster
            g.line(palm, palm.subtract(fwd.scale(1.6)).add(side.scale(s * 0.35)), .18, tint(steelMid, alpha * 0.85));
            g.line(palm, palm.subtract(fwd.scale(1.6)).add(side.scale(s * 0.35)), .06, tint(0xFFFFFF, alpha * 0.8));
        }
    }

    /**
     * Sculpted 3D volumetric Giant Fist (used by Iron Golem Q uppercut / E repair & Mutant Zombie Q slam!).
     * upSign > 0 = uppercut / upright planted fist (knuckles & curled fingers at top);
     * upSign < 0 = overhead smashing fist (knuckles slamming downward).
     */
    static void giantFist(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, Vec3 side,
                          double scale, double tiltFwd, double upSign,
                          int dark, int mid, int rim, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 up = new Vec3(0, upSign >= 0 ? 1 : -1, 0).add(fwd.scale(tiltFwd)).normalize();
        Vec3 f = fwd.subtract(up.scale(fwd.dot(up)));
        if (f.lengthSqr() < 1e-6) f = new Vec3(0, 0, 1);
        f = f.normalize();
        Vec3 r = f.cross(up);
        if (r.lengthSqr() < 1e-6) r = side;
        r = r.normalize();

        // 1. Armored wrist / forearm cuff (matte material=0 so 3D form is solid & crisp, zero white bloom!)
        Vec3 wrist = base.add(up.scale(-0.38 * scale));
        fistBox(g, wrist, f, r, up, 0.34 * scale, 0.44 * scale, 0.38 * scale, darken(dark, 0.72), dark, mid, alpha * 0.96);
        // 2. Broad clenched palm & back-of-hand block
        Vec3 palm = base.add(up.scale(0.32 * scale));
        fistBox(g, palm, f, r, up, 0.44 * scale, 0.64 * scale, 0.48 * scale, dark, mid, rim, alpha * 0.98);
        // 3. Four distinct sculpted curled finger segments & prominent knuckle ridge!
        for (int i = 0; i < 4; i++) {
            double lat = (i - 1.5) * 0.31 * scale;
            double arch = (i == 1 || i == 2) ? 0.09 * scale : 0.0;
            // Upper knuckle bridge
            Vec3 knuckle = palm.add(r.scale(lat)).add(up.scale(0.47 * scale + arch)).add(f.scale(0.14 * scale));
            fistBox(g, knuckle, f, r, up, 0.24 * scale, 0.135 * scale, 0.20 * scale, dark, mid, rim, alpha * 0.99);
            // Curled lower finger phalanx tucked into palm front
            Vec3 curled = palm.add(r.scale(lat)).add(up.scale(0.16 * scale + arch * 0.5)).add(f.scale(0.44 * scale));
            fistBox(g, curled, f, r, up, 0.17 * scale, 0.13 * scale, 0.23 * scale, darken(dark, 0.72), dark, mid, alpha * 0.98);
            // Dark shadow crease separating adjacent fingers so every finger reads unmistakably from overhead!
            if (i < 3) {
                double seamLat = (i - 1.0) * 0.31 * scale;
                Vec3 seamTop = palm.add(r.scale(seamLat)).add(up.scale(0.66 * scale)).add(f.scale(0.18 * scale));
                Vec3 seamBot = palm.add(r.scale(seamLat)).add(up.scale(-0.04 * scale)).add(f.scale(0.56 * scale));
                g.line(seamTop, seamBot, 0.042 * scale, tint(darken(dark, 0.42), alpha * 0.96));
            }
            // Subtle metallic knuckle highlight edge (restrained brightness, zero blowout!)
            g.line(knuckle.subtract(r.scale(0.10 * scale)).add(up.scale(0.20 * scale)),
                    knuckle.add(r.scale(0.10 * scale)).add(up.scale(0.20 * scale)),
                    0.036 * scale, tint(rim, alpha * 0.78));
        }
        // 4. Opposing thumb locked tightly across front of curled fingers!
        Vec3 thumbBase = palm.add(r.scale(-0.64 * scale)).add(up.scale(-0.04 * scale)).add(f.scale(0.28 * scale));
        fistBox(g, thumbBase, f, r, up, 0.21 * scale, 0.20 * scale, 0.25 * scale, darken(dark, 0.72), dark, mid, alpha * 0.98);
        Vec3 thumbTip = palm.add(r.scale(-0.18 * scale)).add(up.scale(0.06 * scale)).add(f.scale(0.58 * scale));
        fistBox(g, thumbTip, f, r, up, 0.17 * scale, 0.35 * scale, 0.18 * scale, dark, mid, rim, alpha * 0.99);
        // 5. Restrained kinetic impact halo ring around the striking knuckles
        Vec3 impactCrown = palm.add(up.scale(0.72 * scale));
        g.ring(impactCrown, up, 0.82 * scale, 0.08 * scale, tint(rim, alpha * 0.65), 18);
    }

    /** Renders a shaded 6-face 3D oriented solid block using matte solid material=0 (zero white additive bloom!). */
    static void fistBox(GpuSkillFx.Geometry g, Vec3 center, Vec3 f, Vec3 r, Vec3 u,
                                double hf, double hr, double hu, int dark, int mid, int bright, double alpha) {
        if (g.quads.size() + 6 >= g.limit) return;
        Vec3 df = f.scale(hf), dr = r.scale(hr), du = u.scale(hu);
        Vec3 p000 = center.subtract(df).subtract(dr).subtract(du);
        Vec3 p001 = center.subtract(df).subtract(dr).add(du);
        Vec3 p010 = center.subtract(df).add(dr).subtract(du);
        Vec3 p011 = center.subtract(df).add(dr).add(du);
        Vec3 p100 = center.add(df).subtract(dr).subtract(du);
        Vec3 p101 = center.add(df).subtract(dr).add(du);
        Vec3 p110 = center.add(df).add(dr).subtract(du);
        Vec3 p111 = center.add(df).add(dr).add(du);
        int topCol = tint(bright, alpha * 0.98);
        int sideA = tint(mid, alpha * 0.97);
        int sideB = tint(darken(mid, 0.72), alpha * 0.96);
        int botCol = tint(dark, alpha * 0.96);
        // Top (+u) & Bottom (-u) using material=0 (solid matte metal/flesh, emission=0.06 -> zero white blowout!)
        g.surface(p001, p101, p111, p011, topCol, 0);
        g.surface(p000, p010, p110, p100, botCol, 0);
        // Front (+f) & Back (-f)
        g.surface(p100, p110, p111, p101, sideA, 0);
        g.surface(p010, p000, p001, p011, sideB, 0);
        // Right (+r) & Left (-r)
        g.surface(p010, p011, p111, p110, sideA, 0);
        g.surface(p100, p101, p001, p000, sideB, 0);
    }

    private static int darken(int rgb, double factor) {
        int rr = Math.clamp((int) Math.round(((rgb >> 16) & 0xFF) * factor), 0, 255);
        int gg = Math.clamp((int) Math.round(((rgb >> 8) & 0xFF) * factor), 0, 255);
        int bb = Math.clamp((int) Math.round((rgb & 0xFF) * factor), 0, 255);
        return (rr << 16) | (gg << 8) | bb;
    }

    /**
     * 3D Claw-Tip Trajectory Ribbons (Universal #4):
     * Renders 3 parallel curved tapered 3D claw-slash ribbons swept along the actual 3D arc of the
     * character's swinging claws (works under propsOnly=true, never a flat spinning floor decal!).
     */
    static void clawTrajectory3D(GpuSkillFx.Geometry g, Vec3 pivot, Vec3 fwd, Vec3 side,
                                 double reach, double clawSpan, double tiltRad, double startAng, double endAng,
                                 double progress, int coreRgb, int edgeRgb, int darkRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 24 >= g.limit) return;
        Vec3 f = flatDir(fwd);
        Vec3 r = rightOf(f);
        Vec3 planeSide = r.scale(Math.cos(tiltRad)).add(0, Math.sin(tiltRad), 0);
        Vec3 planeNormal = new Vec3(-r.x * Math.sin(tiltRad), Math.cos(tiltRad), -r.z * Math.sin(tiltRad));
        double sweepHead = startAng + (endAng - startAng) * Math.clamp(0.28 + progress * 0.92, 0.0, 1.0);
        double sweepTail = startAng + (endAng - startAng) * Math.clamp((progress - 0.42) * 1.15, 0.0, 0.78);
        int segs = 9;
        for (int claw = -1; claw <= 1; claw++) {
            double rad = reach + claw * 0.14;
            Vec3 clawOff = planeNormal.scale(claw * clawSpan * 0.42);
            double thickness = (claw == 0 ? 0.14 : 0.105);
            for (int s = 0; s < segs && g.quads.size() + 2 < g.limit; s++) {
                double u0 = s / (double) segs, u1 = (s + 1) / (double) segs;
                double a0 = sweepTail + (sweepHead - sweepTail) * u0;
                double a1 = sweepTail + (sweepHead - sweepTail) * u1;
                double taper0 = Math.sin(u0 * Math.PI), taper1 = Math.sin(u1 * Math.PI);
                Vec3 dir0 = f.scale(Math.cos(a0)).add(planeSide.scale(Math.sin(a0)));
                Vec3 dir1 = f.scale(Math.cos(a1)).add(planeSide.scale(Math.sin(a1)));
                Vec3 p0In = pivot.add(clawOff).add(dir0.scale(rad - thickness * taper0));
                Vec3 p0Out = pivot.add(clawOff).add(dir0.scale(rad + thickness * taper0));
                Vec3 p1In = pivot.add(clawOff).add(dir1.scale(rad - thickness * taper1));
                Vec3 p1Out = pivot.add(clawOff).add(dir1.scale(rad + thickness * taper1));
                int segCol = u1 > 0.72 ? tint(coreRgb, alpha * 0.96)
                        : (u1 > 0.35 ? tint(edgeRgb, alpha * 0.88) : tint(darkRgb, alpha * 0.62));
                g.surface(p0In, p0Out, p1Out, p1In, segCol, 1);
            }
        }
    }

    /** Mathematically exact rotating Black & White Tai Chi Yin-Yang Koi Fish (太极阴阳鱼 — NOT semicircles!). */
    static void yinYangDisc(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double y = floor.y + 0.085;
        double ca = Math.cos(age), sa = Math.sin(age);
        Vec3 rx = new Vec3(ca * radius, 0, sa * radius);
        Vec3 rz = new Vec3(-sa * radius, 0, ca * radius);
        Vec3 center = new Vec3(floor.x, y, floor.z);
        Vec3 a = center.subtract(rx).subtract(rz);
        Vec3 b = center.add(rx).subtract(rz);
        Vec3 c = center.add(rx).add(rz);
        Vec3 d = center.subtract(rx).add(rz);
        // Render directly into quads so live propsOnly mode STILL displays the analytical lolMode=10 Taiji Yin-Yang Fish!
        float m = 10 * 2;
        int col = tint(0xFFFFFF, Math.min(0.96, alpha * 0.94));
        g.quads.add(new GpuSkillFx.Quad(
                g.vertex(a, 0f, m, col),
                g.vertex(b, 1f, m, col),
                g.vertex(c, 1f, m + 1f, col),
                g.vertex(d, 0f, m + 1f, col)));
        // Crisp thin outer jade-gold Tai Chi rim
        g.ring(floor.add(0, 0.10, 0), new Vec3(0, 1, 0), radius, 0.075, tint(0xE6C667, alpha * 0.72), 28);
    }

    /** 3D spinning faceted matte gold bullion coin (Piglin W/E/R & Zombified Piglin R, material=0). */
    static void goldCoin(GpuSkillFx.Geometry g, Vec3 center, double radius, double spin, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 ax = new Vec3(Math.cos(spin), 0, Math.sin(spin)).scale(radius);
        Vec3 thick = new Vec3(-Math.sin(spin), 0, Math.cos(spin)).scale(radius * 0.24);
        Vec3 up = new Vec3(0, radius, 0);
        int face = tint(0xE8AD1E, alpha * 0.96);
        int rim = tint(0xA46C0A, alpha * 0.96);
        int shine = tint(0xFFF39C, alpha * 0.85);
        Vec3 f0 = center.subtract(ax).subtract(up).add(thick);
        Vec3 f1 = center.add(ax).subtract(up).add(thick);
        Vec3 f2 = center.add(ax).add(up).add(thick);
        Vec3 f3 = center.subtract(ax).add(up).add(thick);
        Vec3 b0 = f0.subtract(thick.scale(2)), b1 = f1.subtract(thick.scale(2));
        Vec3 b2 = f2.subtract(thick.scale(2)), b3 = f3.subtract(thick.scale(2));
        g.surface(f0, f1, f2, f3, face, 0);
        g.surface(b1, b0, b3, b2, face, 0);
        g.surface(f3, f2, b2, b3, rim, 0);
        g.surface(f1, b1, b2, f2, rim, 0);
        g.line(center.subtract(up.scale(0.65)), center.add(up.scale(0.65)), radius * 0.26, shine);
    }

    /** 3D sculpted curved fantasy ivory rib-fang monolith (Skeleton R, Spider Jockey Q/W/E/R, Ravager Q). */
    static void matteBoneStake(GpuSkillFx.Geometry g, Vec3 base, Vec3 leanDir, double height, double radius,
                               int ivoryRgb, int shadowRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 14 >= g.limit) return;
        Vec3 f = flatDir(leanDir);
        Vec3 r = rightOf(f);
        // 3-tier organic curved rib arc: rooted base -> outward bow -> inward wicked fang hook!
        Vec3 lower = base.add(f.scale(-height * 0.05)).add(0, height * 0.34, 0);
        Vec3 upper = base.add(f.scale(height * 0.09)).add(0, height * 0.72, 0);
        Vec3 tip = base.add(f.scale(height * 0.28)).add(0, height, 0);
        int cBright = tint(darken(ivoryRgb, 1.08), alpha * 0.98);
        int cMain = tint(ivoryRgb, alpha * 0.97);
        int cDark = tint(shadowRgb, alpha * 0.96);
        int cRoot = tint(darken(shadowRgb, 0.72), alpha * 0.96);
        int sides = 5;
        for (int i = 0; i < sides && g.quads.size() + 3 < g.limit; i++) {
            double a0 = i * Math.PI * 2.0 / sides, a1 = (i + 1) * Math.PI * 2.0 / sides;
            // Slightly elliptical rib cross-section (sharper dorsal/ventral keel)
            Vec3 d0 = f.scale(Math.cos(a0) * 1.18).add(r.scale(Math.sin(a0) * 0.82));
            Vec3 d1 = f.scale(Math.cos(a1) * 1.18).add(r.scale(Math.sin(a1) * 0.82));
            Vec3 b0 = base.add(d0.scale(radius * 1.12)), b1 = base.add(d1.scale(radius * 1.12));
            Vec3 l0 = lower.add(d0.scale(radius * 0.84)), l1 = lower.add(d1.scale(radius * 0.84));
            Vec3 u0 = upper.add(d0.scale(radius * 0.48)), u1 = upper.add(d1.scale(radius * 0.48));
            int colLow = (i % 2 == 0) ? cMain : cRoot;
            int colMid = (i == 0) ? cBright : ((i % 2 == 0) ? cMain : cDark);
            g.surface(b0, b1, l1, l0, colLow, 0);
            g.surface(l0, l1, u1, u0, colMid, 0);
            g.surface(u0, u1, tip, tip, (i == 0 || i == 4) ? cBright : cMain, 0);
        }
        // Basal bone spur & dorsal ridge highlight
        if (g.quads.size() + 2 < g.limit) {
            Vec3 spurBase = base.subtract(f.scale(radius * 1.35));
            Vec3 spurTip = base.subtract(f.scale(radius * 1.85)).add(0, height * 0.26, 0);
            g.surface(spurBase.subtract(r.scale(radius * 0.4)), spurBase.add(r.scale(radius * 0.4)), spurTip, spurTip, cDark, 0);
            g.line(lower.add(f.scale(radius * 0.95)), tip, 0.028, cBright);
        }
    }

    /** 3D faceted glacial ice crystal spire with bright cyan Fresnel edge glow (Stray W/E/R). */
    static void iceSpire(GpuSkillFx.Geometry g, Vec3 base, double radius, double height, double yaw, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 tip = base.add(0, height, 0);
        Vec3 mid = base.add(0, height * 0.35, 0);
        int bodyA = tint(0x42B4F5, alpha * 0.88);
        int bodyB = tint(0x1E6DA8, alpha * 0.88);
        int rim = tint(0xD8FAFF, alpha * 0.95);
        for (int i = 0; i < 5 && g.quads.size() < g.limit; i++) {
            double a0 = yaw + i * Math.PI * 2.0 / 5.0;
            double a1 = yaw + (i + 1) * Math.PI * 2.0 / 5.0;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            Vec3 p0 = base.add(d0.scale(radius * 0.75)), p1 = base.add(d1.scale(radius * 0.75));
            Vec3 m0 = mid.add(d0.scale(radius)), m1 = mid.add(d1.scale(radius));
            int col = (i & 1) == 0 ? bodyA : bodyB;
            g.surface(p0, p1, m1, m0, col, 0);
            g.surface(m0, m1, tip, tip, col, 0);
            if (i % 2 == 0) g.line(m0, tip, 0.032, rim);
        }
    }

    /**
     * Towering jagged multi-shard glacier crystal cluster (Stray R Winter Tomb perimeter spires).
     * Central sharp 6-faceted glacier obelisk flanked by 3 angled secondary crystal splinters.
     */
    static void glacierClusterSpire3D(GpuSkillFx.Geometry g, Vec3 base, double radius, double height, double yaw, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        int deepBlue = tint(0x1C68B4, alpha * 0.86);
        int midCyan = tint(0x52C8FF, alpha * 0.84);
        int paleIce = tint(0xB8F4FF, alpha * 0.90);
        int whiteEdge = tint(0xF0FEFF, alpha * 0.96);

        // Helper for one angled 5-sided shard
        double[][] shards = {
                {0.0, 0.0, 1.0, 1.0},                          // Main central obelisk
                {0.42, 0.26, 0.54, 0.62},                      // Flanking shard 1
                {2.45, 0.30, 0.48, 0.54},                      // Flanking shard 2
                {4.40, 0.24, 0.52, 0.46}                       // Flanking shard 3
        };
        for (double[] sh : shards) {
            if (g.quads.size() + 12 >= g.limit) break;
            double angOff = yaw + sh[0];
            double lean = sh[1];
            double r = radius * sh[2];
            double h = height * sh[3];
            Vec3 leanDir = new Vec3(Math.cos(angOff), 0, Math.sin(angOff));
            Vec3 sBase = base.add(leanDir.scale(sh[0] == 0.0 ? 0.0 : radius * 0.42));
            Vec3 sMid = sBase.add(leanDir.scale(h * lean * 0.52)).add(0, h * 0.56, 0);
            Vec3 sTip = sBase.add(leanDir.scale(h * lean)).add(0, h, 0);
            for (int i = 0; i < 5 && g.quads.size() + 2 < g.limit; i++) {
                double a0 = angOff + i * Math.PI * 2.0 / 5.0;
                double a1 = angOff + (i + 1) * Math.PI * 2.0 / 5.0;
                Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
                Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
                Vec3 b0 = sBase.add(d0.scale(r * 0.88)), b1 = sBase.add(d1.scale(r * 0.88));
                Vec3 m0 = sMid.add(d0.scale(r * 0.72)), m1 = sMid.add(d1.scale(r * 0.72));
                int colLow = (i % 2 == 0) ? midCyan : deepBlue;
                int colTop = (i % 2 == 0) ? paleIce : midCyan;
                g.surface(b0, b1, m1, m0, colLow, 1);
                g.surface(m0, m1, sTip, sTip, colTop, 1);
                if (i % 2 == 0) {
                    g.line(b0, m0, 0.022, whiteEdge);
                    g.line(m0, sTip, 0.026, whiteEdge);
                }
            }
        }
    }

    /**
     * Stepped rectangular translucent glacier-ice barrier column (Stray W Glacial Barrier).
     */
    static void glacierWallPillar3D(GpuSkillFx.Geometry g, Vec3 base, Vec3 fwd, Vec3 side,
                                    double halfW, double halfD, double height, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 8 >= g.limit) return;
        Vec3 w = side.scale(halfW);
        Vec3 d = fwd.scale(halfD);
        Vec3 top = base.add(0, height, 0);
        Vec3 crest = top.add(0, 0.22, 0);
        Vec3 b00 = base.subtract(w).subtract(d), b10 = base.add(w).subtract(d);
        Vec3 b11 = base.add(w).add(d),           b01 = base.subtract(w).add(d);
        Vec3 t00 = top.subtract(w.scale(0.92)).subtract(d.scale(0.92));
        Vec3 t10 = top.add(w.scale(0.92)).subtract(d.scale(0.92));
        Vec3 t11 = top.add(w.scale(0.92)).add(d.scale(0.92));
        Vec3 t01 = top.subtract(w.scale(0.92)).add(d.scale(0.92));

        int frontCol = tint(0x4CC4FF, alpha * 0.56);
        int sideCol = tint(0x2378C8, alpha * 0.62);
        int topCol = tint(0xDDFBFF, alpha * 0.78);
        int edgeCol = tint(0xEEFFFF, alpha * 0.88);

        g.surface(b01, b11, t11, t01, frontCol, 1);
        g.surface(b10, b00, t00, t10, frontCol, 1);
        g.surface(b11, b10, t10, t11, sideCol, 1);
        g.surface(b00, b01, t01, t00, sideCol, 1);
        // Beveled snow-ice crown cap
        g.surface(t00, t10, crest, crest, topCol, 1);
        g.surface(t10, t11, crest, crest, topCol, 1);
        g.surface(t11, t01, crest, crest, topCol, 1);
        g.surface(t01, t00, crest, crest, topCol, 1);
        // Crisp vertical ice facet ridges
        g.line(b01, t01, 0.025, edgeCol);
        g.line(b11, t11, 0.025, edgeCol);
        g.line(t01, t11, 0.024, edgeCol);
    }

    /** 3D linked metal chain tether with scrolling energy sheen (Zombified Piglin E, Warden E). */
    static void chainLinkLine(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, int links, double radius,
                              int metalRgb, int glowRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 delta = end.subtract(start);
        double len = delta.length();
        if (len < 0.05) return;
        Vec3 dir = delta.scale(1.0 / len);
        Vec3 sA = rightOf(dir);
        Vec3 sB = dir.cross(sA).normalize();
        int cMetal = tint(metalRgb, alpha * 0.96);
        int cGlow = tint(glowRgb, alpha * 0.92);
        g.line(start, end, radius * 0.35, cGlow);
        for (int i = 0; i < links && g.quads.size() < g.limit; i++) {
            double t0 = i / (double) links, t1 = (i + 0.85) / (double) links;
            Vec3 a = start.lerp(end, t0), b = start.lerp(end, t1);
            Vec3 side = ((i & 1) == 0 ? sA : sB).scale(radius);
            g.surface(a.subtract(side), a.add(side), b.add(side), b.subtract(side), cMetal, 0);
            g.line(a.add(side), b.add(side), 0.028, cGlow);
            g.line(a.subtract(side), b.subtract(side), 0.028, cGlow);
        }
    }

    /** Obsidian execution sword. The region's normalized windup drives the accelerating drop. */
    static void executionBlade(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double progress, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double t = unit(progress);
        Vec3 tip = floor.add(0, 4.4 * (1.0 - t * t * t), 0);
        Vec3 shoulder = tip.add(0, 0.88, 0);
        Vec3 mid = tip.add(0, 2.25, 0);
        Vec3 hilt = tip.add(0, 3.55, 0);

        Vec3 wTip = side.scale(0.46), wMid = side.scale(0.42), wHilt = side.scale(0.50);
        Vec3 wFull = side.scale(0.11);
        Vec3 tThick = fwd.scale(0.095), tEdge = fwd.scale(0.022), tFull = fwd.scale(0.108);

        int darkIron = tint(0x1A0E0E, alpha * 0.98);
        int midSteel = tint(0x2E1614, alpha * 0.97);
        int bevelLit = tint(0x5C1108, alpha * 0.95);
        int fullerDark = tint(0x120909, alpha * 0.99);
        int ember = tint(0xFF4500, alpha * 0.96);
        int emberHot = tint(0xFF7B00, alpha * 0.94);

        // 1. Sculpted 3D diamond-section broadsword blade (beveled left & right halves, front & back)
        Vec3 sL = shoulder.subtract(wTip), sR = shoulder.add(wTip);
        Vec3 mL = mid.subtract(wMid), mR = mid.add(wMid);
        Vec3 uL = hilt.subtract(wHilt), uR = hilt.add(wHilt);

        // Lower blade (shoulder -> mid) — beveled ridge down center
        g.surface(sL.add(tEdge), shoulder.add(tThick), mid.add(tThick), mL.add(tEdge), darkIron, 0);
        g.surface(shoulder.add(tThick), sR.add(tEdge), mR.add(tEdge), mid.add(tThick), bevelLit, 0);
        g.surface(sR.subtract(tEdge), shoulder.subtract(tThick), mid.subtract(tThick), mR.subtract(tEdge), midSteel, 0);
        g.surface(shoulder.subtract(tThick), sL.subtract(tEdge), mL.subtract(tEdge), mid.subtract(tThick), bevelLit, 0);

        // Upper blade (mid -> hilt) — wider ricasso
        g.surface(mL.add(tEdge), mid.add(tThick), hilt.add(tThick), uL.add(tEdge), midSteel, 0);
        g.surface(mid.add(tThick), mR.add(tEdge), uR.add(tEdge), hilt.add(tThick), bevelLit, 0);
        g.surface(mR.subtract(tEdge), mid.subtract(tThick), hilt.subtract(tThick), uR.subtract(tEdge), darkIron, 0);
        g.surface(mid.subtract(tThick), mL.subtract(tEdge), uL.subtract(tEdge), hilt.subtract(tThick), bevelLit, 0);

        // Sharp 4-faceted diamond point (tip -> shoulder)
        g.surface(tip, shoulder.add(tThick), sL.add(tEdge), tip, darkIron, 0);
        g.surface(tip, sR.add(tEdge), shoulder.add(tThick), tip, bevelLit, 0);
        g.surface(tip, sL.subtract(tEdge), shoulder.subtract(tThick), tip, bevelLit, 0);
        g.surface(tip, shoulder.subtract(tThick), sR.subtract(tEdge), tip, midSteel, 0);

        // 2. Recessed central fuller (blood groove) running from shoulder+0.35 up to hilt-0.15
        Vec3 fBot = shoulder.add(0, 0.35, 0), fTop = hilt.add(0, -0.15, 0);
        g.surface(fBot.subtract(wFull).add(tFull), fBot.add(wFull).add(tFull),
                fTop.add(wFull).add(tFull), fTop.subtract(wFull).add(tFull), fullerDark, 0);
        g.surface(fBot.add(wFull).subtract(tFull), fBot.subtract(wFull).subtract(tFull),
                fTop.subtract(wFull).subtract(tFull), fTop.add(wFull).subtract(tFull), fullerDark, 0);
        // Molten lava core vein glowing deep inside the fuller (pure charred-lava palette, zero cyan)
        g.line(fBot.add(tFull), fTop.add(tFull), 0.036, ember);
        g.line(fBot.subtract(tFull), fTop.subtract(tFull), 0.036, ember);

        // 3. Branching jagged cracks across the blackened steel blade
        for (int i = 0; i < 4; i++) {
            double h = 1.05 + i * 0.58;
            int dir = (i & 1) == 0 ? 1 : -1;
            Vec3 c0 = tip.add(0, h, 0).add(tFull);
            Vec3 c1 = tip.add(0, h + 0.16, 0).add(side.scale(dir * 0.24)).add(tFull);
            Vec3 c2 = tip.add(0, h + 0.28, 0).add(side.scale(dir * 0.40)).add(tEdge);
            g.line(c0, c1, 0.024, ember);
            g.line(c1, c2, 0.016, emberHot);
            Vec3 b0 = tip.add(0, h + 0.08, 0).subtract(tFull);
            Vec3 b1 = tip.add(0, h + 0.22, 0).add(side.scale(-dir * 0.28)).subtract(tFull);
            g.line(b0, b1, 0.022, ember);
        }

        // 4. Razor-hot beveled blade edges
        g.line(tip, sL, 0.042, emberHot);
        g.line(tip, sR, 0.042, emberHot);
        g.line(sL, mL, 0.036, ember);
        g.line(sR, mR, 0.036, ember);
        g.line(mL, uL, 0.032, ember);
        g.line(mR, uR, 0.032, ember);

        // 5. Ornate winged Gothic crossguard + central ember-medallion boss
        fistBox(g, hilt.add(0, 0.14, 0), fwd, side, UP, 0.17, 1.06, 0.15, 0x1A0E0E, 0x2E1614, 0x5C1108, alpha);
        // Upturned Gothic quillions on left & right ends of crossguard
        for (int s : new int[]{-1, 1}) {
            Vec3 qBase = hilt.add(0, 0.20, 0).add(side.scale(s * 0.96));
            fistBox(g, qBase, fwd, side, UP, 0.12, 0.16, 0.24, 0x1A0E0E, 0x351612, 0x5C1108, alpha);
            Vec3 qTip = qBase.add(side.scale(s * 0.22)).add(0, -0.32, 0);
            g.line(qBase, qTip, 0.045, tint(0x5C1108, alpha * 0.96));
            g.line(qBase.add(0, 0.10, 0), qTip, 0.022, ember);
        }
        // Central boss medallion with glowing molten core
        fistBox(g, hilt.add(0, 0.14, 0), fwd, side, UP, 0.22, 0.22, 0.20, 0x1A0E0E, 0x351612, 0x5C1108, alpha);
        crystal(g, hilt.add(0, 0.14, 0).add(fwd.scale(0.18)), 0.09, 0.12, 0xFF4500, alpha * 0.95, 2);
        crystal(g, hilt.add(0, 0.14, 0).subtract(fwd.scale(0.18)), 0.09, 0.12, 0xFF4500, alpha * 0.95, 2);

        // 6. Ribbed wrapped charcoal-crimson grip (5 alternating bands)
        for (int r = 0; r < 5; r++) {
            double gy = 0.34 + r * 0.17;
            boolean wrap = (r & 1) == 0;
            fistBox(g, hilt.add(0, gy, 0), fwd, side, UP,
                    wrap ? 0.12 : 0.10, wrap ? 0.13 : 0.11, 0.09,
                    wrap ? 0x1A0E0E : 0x3A1612, wrap ? 0x2E1614 : 0x5C1108, wrap ? 0x4A1D16 : 0x7A2414, alpha);
        }

        // 7. Heavy faceted pommel + glowing molten ember jewel
        Vec3 pommel = hilt.add(0, 1.24, 0);
        fistBox(g, pommel, fwd, side, UP, 0.19, 0.21, 0.19, 0x1A0E0E, 0x351612, 0x5C1108, alpha);
        crystal(g, pommel.add(0, 0.18, 0), 0.11, 0.20, 0xFF7B00, alpha * 0.92, 2);
    }

    /** Monumental 3-pronged prismarine lightning trident plunging vertically into Drowned R's X-cross. */
    static void giantLightningTrident(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double dropFrac, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double drop = easeOut(unit(dropFrac));
        double baseY = (1.0 - drop) * 4.8;
        Vec3 tip = floor.add(0, baseY + 0.04, 0);
        Vec3 crown = tip.add(0, 1.48, 0);
        Vec3 shaftTop = tip.add(0, 4.45, 0);

        int deepTeal = tint(0x0B4B58, alpha * 0.98);
        int prism = tint(0x28D4CC, alpha * 0.97);
        int aquaBright = tint(0x78FFF6, alpha * 0.96);
        int seaGold = tint(0xF6D268, alpha * 0.96);
        int lightning = tint(0xFFF9D6, alpha);

        // 1. Center sculpted prismarine spear tine (tip -> crown)
        Vec3 wC = side.scale(0.24), tC = fwd.scale(0.11);
        Vec3 cShoulder = tip.add(0, 0.42, 0);
        g.surface(tip, cShoulder.add(tC), cShoulder.subtract(wC), tip, deepTeal, 0);
        g.surface(tip, cShoulder.add(wC), cShoulder.add(tC), tip, prism, 0);
        g.surface(tip, cShoulder.subtract(wC), cShoulder.subtract(tC), tip, prism, 0);
        g.surface(tip, cShoulder.subtract(tC), cShoulder.add(wC), tip, aquaBright, 0);
        g.surface(cShoulder.subtract(wC), cShoulder.add(tC), crown.add(tC), crown.subtract(wC.scale(0.8)), deepTeal, 0);
        g.surface(cShoulder.add(tC), cShoulder.add(wC), crown.add(wC.scale(0.8)), crown.add(tC), prism, 0);
        g.surface(cShoulder.add(wC), cShoulder.subtract(tC), crown.subtract(tC), crown.add(wC.scale(0.8)), deepTeal, 0);
        g.surface(cShoulder.subtract(tC), cShoulder.subtract(wC), crown.subtract(wC.scale(0.8)), crown.subtract(tC), aquaBright, 0);
        g.line(tip, crown, 0.055, lightning);

        // 2. Twin curved barbed outer tines (clearly distinguishing 3-prong trident silhouette from any sword!)
        for (int s : new int[]{-1, 1}) {
            Vec3 armBase = crown.add(side.scale(s * 0.24));
            Vec3 elbow = crown.add(side.scale(s * 0.86)).add(0, -0.14, 0);
            Vec3 outerMid = crown.add(side.scale(s * 0.96)).add(0, -0.78, 0);
            Vec3 outerTip = tip.add(side.scale(s * 0.72)).add(0, 0.24, 0);
            Vec3 barb = outerMid.add(side.scale(s * 0.22)).add(0, 0.16, 0);
            // Crossbar shoulder to elbow
            g.surface(armBase.add(0, 0.14, 0), elbow.add(0, 0.12, 0), elbow.add(0, -0.12, 0), armBase.add(0, -0.14, 0), seaGold, 0);
            g.line(armBase, elbow, 0.09, seaGold);
            // Outer prong blade
            g.surface(elbow.add(tC), outerMid.add(tC), outerTip, elbow.subtract(side.scale(s * 0.18)), prism, 0);
            g.surface(elbow.subtract(tC), outerTip, outerMid.subtract(tC), elbow.subtract(side.scale(s * 0.18)), deepTeal, 0);
            g.line(elbow, outerMid, 0.085, aquaBright);
            g.line(outerMid, outerTip, 0.075, lightning);
            g.line(outerMid, barb, 0.055, seaGold);
            crystal(g, outerTip, 0.09, 0.14, 0x98FFF6, alpha * 0.95, 2);
        }

        // 3. Gilded sea-crown guard + glowing prismarine lantern core
        fistBox(g, crown, fwd, side, UP, 0.24, 0.42, 0.20, 0x7A5C18, 0xC99E36, 0xFFE89A, alpha);
        crystal(g, crown.add(fwd.scale(0.20)), 0.13, 0.18, 0x7EFFF6, alpha, 2);
        crystal(g, crown.subtract(fwd.scale(0.20)), 0.13, 0.18, 0x7EFFF6, alpha, 2);

        // 4. Long fluted ocean-prismarine shaft + storm-cap pommel
        Vec3 sw = side.scale(0.10), sf = fwd.scale(0.10);
        g.surface(crown.subtract(sw), crown.add(sw), shaftTop.add(sw), shaftTop.subtract(sw), prism, 0);
        g.surface(crown.subtract(sf), crown.add(sf), shaftTop.add(sf), shaftTop.subtract(sf), deepTeal, 0);
        g.line(crown, shaftTop, 0.048, aquaBright);
        crystal(g, shaftTop.add(0, 0.16, 0), 0.14, 0.26, 0xFFE88C, alpha * 0.95, 2);

        // 5. Overhead vertical storm lightning conduit & spiraling cyan thunder arcs around shaft
        bolt(g, shaftTop.add(0, 2.8, 0), crown, 6, 0.28, 0.085, 0x42F5EE, 0xFFFBE0, alpha * 0.95, age * 2.1);
        for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
            double ang = age * 0.45 + i * (Math.TAU / 3.0);
            Vec3 p0 = crown.add(Math.cos(ang) * 0.95, 0.1 + i * 0.85, Math.sin(ang) * 0.95);
            Vec3 p1 = crown.add(Math.cos(ang + 1.4) * 0.55, 0.75 + i * 0.85, Math.sin(ang + 1.4) * 0.55);
            bolt(g, p0, p1, 4, 0.16, 0.042, 0x38E8E2, 0xFFF5C4, alpha * 0.9, age * 1.7 + i * 2.3);
        }
    }

    /**
     * Vindicator R (#12a): Monumental crimson-edged iron executioner's axe whose haft butt aligns right to Vindicator's body,
     * dynamically scaling haft length & downward cleave angle based on distance to the target's crown!
     */
    static void giantExecutionAxe(GpuSkillFx.Geometry g, Vec3 casterAnchor, Vec3 targetPos, double dropFrac, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double u = unit(dropFrac);
        double swing;
        if (u < 0.42) {
            swing = 0.06 * (u / 0.42);
        } else {
            double c = unit((u - 0.42) / 0.36);
            swing = 0.06 + 0.94 * (c * c * (3.0 - 2.0 * c));
        }
        Vec3 delta = targetPos.subtract(casterAnchor);
        double horizDist = Math.clamp(delta.horizontalDistance(), 1.25, 5.8);
        Vec3 fwd = delta.horizontalDistanceSqr() > 1e-4 ? delta.multiply(1, 0, 1).normalize() : new Vec3(0, 0, 1);
        Vec3 side = rightOf(fwd);

        // Butt end of haft (pommel) is anchored directly to Vindicator's live body/hands!
        Vec3 pommel = casterAnchor;
        // Dynamic haft length scales smoothly with live distance so the heavy crescent blade reaches target's crown!
        double haftLen = Math.clamp(horizDist + 0.95, 2.35, 5.4);
        // Dynamic strike elevation angle adjusts with distance (closer = steeper 42° chop, farther = longer 30° reach)!
        double strikeDeg = Math.clamp(44.0 - (horizDist - 1.4) * 3.8, 28.0, 44.0);
        double raiseDeg = Math.min(72.0, strikeDeg + 56.0);
        double haftElev = Math.toRadians(raiseDeg - (raiseDeg + strikeDeg * 0.65) * swing);
        Vec3 haftDir = fwd.scale(Math.cos(haftElev)).add(0, Math.sin(haftElev), 0).normalize();
        // Blade-down direction perpendicular to haft in the chop plane, facing DOWNWARD toward target head!
        Vec3 bladeDown = fwd.scale(Math.sin(haftElev)).add(0, -Math.cos(haftElev), 0).normalize();

        Vec3 headMid = pommel.add(haftDir.scale(haftLen * 0.84));
        Vec3 finial = pommel.add(haftDir.scale(haftLen));

        int ironDark = tint(0x201E28, alpha * 0.98);
        int ironMid = tint(0x4C4658, alpha * 0.96);
        int crimson = tint(0xEE2234, alpha * 0.96);
        int bloodGold = tint(0xFFE0A8, alpha * 0.98);

        // Thick 3D forged iron haft rooted right in Vindicator's hands
        Vec3 sw = side.scale(0.085), sd = bladeDown.scale(0.085);
        g.surface(pommel.subtract(sw), pommel.add(sw), finial.add(sw), finial.subtract(sw), ironDark, 0);
        g.surface(pommel.subtract(sd), pommel.add(sd), finial.add(sd), finial.subtract(sd), ironMid, 0);
        fistBox(g, headMid, haftDir, side, bladeDown.scale(-1), 0.24, 0.16, 0.26, 0x181620, 0x3E384A, 0x625B70, alpha);

        // Massive broad crescent guillotine blade facing DOWNWARD (30°~45° angle to horizontal) right over target head!
        double bladeScale = Math.clamp(0.88 + haftLen * 0.08, 0.95, 1.32);
        Vec3 thick = side.scale(0.075);
        Vec3 innerBack = headMid.subtract(haftDir.scale(0.52 * bladeScale));
        Vec3 innerFront = headMid.add(haftDir.scale(0.52 * bladeScale));
        Vec3 edgeBack = headMid.subtract(haftDir.scale(0.78 * bladeScale)).add(bladeDown.scale(1.15 * bladeScale));
        Vec3 edgeMid = headMid.add(bladeDown.scale(1.40 * bladeScale));
        Vec3 edgeFront = headMid.add(haftDir.scale(0.84 * bladeScale)).add(bladeDown.scale(1.12 * bladeScale));

        g.surface(innerBack.add(thick), edgeBack, edgeMid, innerFront.add(thick), ironMid, 0);
        g.surface(innerFront.add(thick), edgeMid, edgeFront, innerFront.add(thick), ironDark, 0);
        g.surface(innerBack.subtract(thick), innerFront.subtract(thick), edgeMid, edgeBack, ironDark, 0);
        g.surface(innerFront.subtract(thick), edgeFront, edgeMid, innerFront.subtract(thick), ironMid, 0);
        g.line(edgeBack, edgeMid, 0.10, crimson);
        g.line(edgeMid, edgeFront, 0.10, crimson);
        g.line(edgeBack, edgeMid, 0.042, bloodGold);
        g.line(edgeMid, edgeFront, 0.042, bloodGold);

        // Top counterweight spike opposite the downward blade
        Vec3 spikeTip = headMid.subtract(bladeDown.scale(0.72 * bladeScale)).add(haftDir.scale(0.08));
        g.surface(innerBack.add(thick), spikeTip, innerFront.add(thick), innerBack.add(thick), ironDark, 0);
        g.surface(innerFront.subtract(thick), spikeTip, innerBack.subtract(thick), innerFront.subtract(thick), ironMid, 0);
        g.line(headMid, spikeTip, 0.05, crimson);

        // Sweeping crimson cleave motion-trail arc rooted from Vindicator's grip!
        if (swing > 0.16) {
            Vec3 prevBlade = null;
            int steps = 7;
            for (int i = 0; i <= steps; i++) {
                double f = i / (double) steps;
                double aElev = Math.toRadians(raiseDeg - (raiseDeg + strikeDeg * 0.65) * (swing * f));
                Vec3 aHaft = fwd.scale(Math.cos(aElev)).add(0, Math.sin(aElev), 0).normalize();
                Vec3 aDown = fwd.scale(Math.sin(aElev)).add(0, -Math.cos(aElev), 0).normalize();
                Vec3 curEdge = pommel.add(aHaft.scale(haftLen * 0.84)).add(aDown.scale(1.36 * bladeScale));
                if (prevBlade != null) {
                    double ta = alpha * f * 0.85;
                    g.line(prevBlade, curEdge, 0.22 * f, tint(0xD81A2C, ta * 0.72));
                    g.line(prevBlade, curEdge, 0.075 * f, tint(0xFFE6A8, ta));
                }
                prevBlade = curEdge;
            }
        }
    }

    /** Sculpted 3D matte frost-bone piercing arrow for Stray Q (fletch, material=0). */
    static void frostPiercingArrow3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 dir = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        Vec3 tail = pos.subtract(dir.scale(0.85));
        Vec3 headBase = pos.add(dir.scale(0.28));
        Vec3 tip = pos.add(dir.scale(0.76));

        int shaftDark = tint(0x1C3B54, alpha * 0.98);
        int shaftLit = tint(0x4692BA, alpha * 0.96);
        int bladeIce = tint(0x7CE8FF, alpha * 0.96);
        int bladeCore = tint(0xE8FDFF, alpha);

        // Matte cylindrical shaft (crossed 3D quads)
        Vec3 sw = side.scale(0.038), su = up.scale(0.038);
        g.surface(tail.subtract(sw), tail.add(sw), headBase.add(sw), headBase.subtract(sw), shaftLit, 0);
        g.surface(tail.subtract(su), tail.add(su), headBase.add(su), headBase.subtract(su), shaftDark, 0);

        // Faceted crystalline glacial arrowhead (4 beveled fins)
        Vec3 aw = side.scale(0.14), au = up.scale(0.12);
        g.surface(headBase.subtract(aw), headBase.add(aw), tip, headBase.subtract(aw), bladeIce, 0);
        g.surface(headBase.subtract(au), headBase.add(au), tip, headBase.subtract(au), shaftLit, 0);
        g.line(headBase.subtract(aw), tip, 0.024, bladeCore);
        g.line(headBase.add(aw), tip, 0.024, bladeCore);

        // 3 pale frost-feather fletching vanes at the tail
        Vec3 fStart = tail.add(dir.scale(0.04)), fEnd = tail.add(dir.scale(0.32));
        for (int i = 0; i < 3; i++) {
            double ang = i * Math.PI * 2.0 / 3.0;
            Vec3 vane = side.scale(Math.cos(ang) * 0.13).add(up.scale(Math.sin(ang) * 0.13));
            g.surface(fStart, fStart.add(vane), fEnd.add(vane.scale(0.45)), fEnd, tint(0xA8ECFF, alpha * 0.88), 0);
        }
    }

    /** Sculpted 3D Wither Skull projectile (matte charred obsidian cranium + glowing eyes/grin, material=0). */
    static void witherSkull3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, boolean blueCharged, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 dir = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        double sz = blueCharged ? 0.25 : 0.21;
        // Charred obsidian cranium + jaw
        fistBox(g, pos, dir, side, up, sz, sz, sz,
                blueCharged ? 0x162436 : 0x141118,
                blueCharged ? 0x243E5C : 0x25202D,
                blueCharged ? 0x3C648C : 0x3A3244, alpha);
        // Jaw lower block
        fistBox(g, pos.subtract(up.scale(sz * 0.88)).add(dir.scale(sz * 0.12)), dir, side, up,
                sz * 0.72, sz * 0.78, sz * 0.36, 0x100E14, 0x1E1A24, 0x2E2836, alpha);
        // Glowing eye sockets & grimacing teeth on the front face
        int glowCol = tint(blueCharged ? 0x8EF0FF : 0xD2A4FF, alpha);
        Vec3 face = pos.add(dir.scale(sz + 0.02));
        for (int s : new int[]{-1, 1}) {
            Vec3 eye = face.add(side.scale(s * sz * 0.44)).add(up.scale(sz * 0.18));
            g.line(eye.subtract(side.scale(0.045)), eye.add(side.scale(0.045)), 0.048, glowCol);
        }
        Vec3 mouth = face.subtract(up.scale(sz * 0.48));
        g.line(mouth.subtract(side.scale(sz * 0.52)), mouth.add(side.scale(sz * 0.52)), 0.036, glowCol);

        // Blue charged wither skull gets a crackling translucent soul-aegis ring shell
        if (blueCharged) {
            double spin = age * 0.45;
            Vec3 n1 = side.scale(Math.cos(spin)).add(up.scale(Math.sin(spin)));
            g.ring(pos, n1, sz * 1.65, 0.032, tint(0x62DCFF, alpha * 0.85), 14);
        }
    }

    /** Charred ribs on Wither's bite. The separate silence seal needs an actual silence status. */
    static void witherRibClamp(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        double clamp = easeOut(unit(age / 4.0));
        double r = 1.25 - 0.52 * clamp;
        int boneDark = 0x1A1620, boneMid = 0x342E3E, boneLit = 0x524A60;
        // 4 curved charred-bone ribs clamping inward around the victim's torso
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double ang = i * Math.PI * 0.5 + Math.PI * 0.25;
            Vec3 radial = fwd.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
            Vec3 tang = new Vec3(-radial.z, 0, radial.x);
            Vec3 base = floor.add(radial.scale(r)).add(0, 0.25, 0);
            Vec3 mid = floor.add(radial.scale(r * 0.88)).add(0, 1.02, 0);
            Vec3 tip = floor.add(radial.scale(r * 0.48)).add(0, 1.62, 0);
            fistBox(g, base.lerp(mid, 0.5), radial, tang, UP, 0.09, 0.13, 0.42, boneDark, boneMid, boneLit, alpha);
            fistBox(g, mid.lerp(tip, 0.5), radial, tang, UP, 0.08, 0.11, 0.36, boneDark, boneMid, boneLit, alpha);
            g.line(mid, tip, 0.032, tint(0x9C62F2, alpha * 0.85));
        }
        // Only the empowered brand impact applies the silence seal.
    }

    /** Orbiting charred-obsidian soul-censers & harmonic chorus wave arcs for Wither R (storm). */
    static void witherChoirVortex(GpuSkillFx.Geometry g, Vec3 floor, double r, double age, double progress, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        int necro = tint(0x9C62F2, alpha * 0.90);
        int soul = tint(0xE2C8FF, alpha * 0.92);
        int blueSoul = tint(0x78E4FF, alpha * 0.84);

        // Single unified body-following perimeter ring just above the ground; tightens inward in final 18% to telegraph blast
        double tighten = progress > 0.82 ? easeOut((progress - 0.82) / 0.18) : 0.0;
        double ringR = r;
        g.ring(floor.add(0, 0.14, 0), UP, ringR, 0.10 + 0.08 * tighten, necro, 36);
        g.ring(floor.add(0, 0.18, 0), UP, ringR * (.94 - .12 * tighten), 0.045, soul, 32);

        // 3 orbiting charred-obsidian soul-censers connected by undulating chorus wave arcs
        Vec3[] censers = new Vec3[3];
        double orbR = r * (0.74 - 0.18 * tighten);
        for (int i = 0; i < 3; i++) {
            double ang = age * 0.24 + i * Math.PI * 2.0 / 3.0;
            double bob = 1.45 + 0.28 * Math.sin(age * 0.36 + i * 2.1);
            censers[i] = floor.add(Math.cos(ang) * orbR, bob, Math.sin(ang) * orbR);
            Vec3 rad = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tang = new Vec3(-rad.z, 0, rad.x);
            fistBox(g, censers[i], rad, tang, UP, 0.16, 0.16, 0.26, 0x14101A, 0x262032, 0x423854, alpha * 0.96);
            crystal(g, censers[i].add(0, 0.30, 0), 0.11, 0.22, 0x78E4FF, alpha * 0.92, 2);
        }
        // Harmonic chorus arcs linking the 3 censers
        for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
            Vec3 a = censers[i], b = censers[(i + 1) % 3];
            Vec3 prev = a;
            for (int s = 1; s <= 6; s++) {
                double t = s / 6.0;
                Vec3 pt = a.lerp(b, t).add(0, 0.26 * Math.sin(t * Math.PI * 2.0 + age * 0.45 + i), 0);
                g.line(prev, pt, 0.038, (s & 1) == 0 ? soul : blueSoul);
                prev = pt;
            }
        }
    }

    /** 3D matte decayed undead grasping hand bursting from grave soil (Zombie W/R, material=0). */
    static void graveHand(GpuSkillFx.Geometry g, Vec3 base, Vec3 inwardDir, double height, double curl, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 f = flatDir(inwardDir), r = rightOf(f);
        Vec3 wrist = base.add(0, height * 0.35, 0);
        Vec3 palm = base.add(f.scale(0.12 * curl)).add(0, height * 0.72, 0);
        fistBox(g, wrist, f, r, UP, 0.14, 0.16, height * 0.35, 0x283620, 0x3E5232, 0x566E44, alpha);
        fistBox(g, palm, f, r, UP, 0.14, 0.24, 0.22, 0x384A2A, 0x526A3E, 0x6E8A54, alpha);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double off = (i - 1.5) * 0.11;
            Vec3 kn = palm.add(r.scale(off)).add(0, 0.18, 0);
            Vec3 tip = kn.add(f.scale(0.28 + 0.24 * curl)).add(0, 0.24 * (1.0 - 0.55 * curl), 0);
            g.line(kn, tip, 0.055, tint(0x6C844E, alpha * 0.95));
        }
    }

    /** Warden iconic piercing concentric sonic-boom shockwave rings along beam/cone (Warden R). */
    static void sonicBoomRings(GpuSkillFx.Geometry g, Vec3 origin, Vec3 fwd, Vec3 side,
                               double length, double progress, double alpha) {
        if (g.propsOnly()) return;
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 end = origin.add(fwd.scale(length));
        int cyan = tint(0x22F4EA, alpha * 0.96);
        int core = tint(0xD8FFFF, alpha);
        int deep = tint(0x063844, alpha * 0.82);
        g.line(origin, end, 0.42, deep);
        g.line(origin, end, 0.24, cyan);
        g.line(origin, end, 0.09, core);
        int rings = 11;
        for (int i = 0; i < rings && g.quads.size() < g.limit; i++) {
            double t = ((i / (double) rings) + progress * 0.35) % 1.0;
            double rad = 0.42 + t * 1.45;
            Vec3 c = origin.lerp(end, t);
            g.ring(c, fwd, rad, 0.085, cyan, 20);
            g.ring(c, fwd, rad * 0.72, 0.042, core, 16);
        }
    }

    /**
     * Smooth 14-sided rounded 3D volumetric cloud/smoke puff (ellipsoidal upper & lower dome),
     * replacing 4-sided diamond {@link #crystal} so smoke clouds NEVER look like rotated squares from top-down!
     */
    static void roundSmokePuff3D(GpuSkillFx.Geometry g, Vec3 center, double radiusX, double radiusY,
                                 int coreRgb, int rimRgb, double alpha) {
        if (alpha < 0.015 || radiusX <= 0.02 || g.quads.size() >= g.limit) return;
        int segs = g.limit <= 360 ? 6 : 10;
        int cTop = tint(rimRgb, alpha * 0.90);
        int cMid = tint(coreRgb, alpha * 0.84);
        int cEdge = tint(coreRgb, alpha * 0.14);
        Vec3 apex = center.add(0, radiusY * 0.88, 0);
        for (int i = 0; i < segs && g.quads.size() + 2 <= g.limit; i++) {
            double a0 = i * (Math.TAU / segs);
            double a1 = (i + 1) * (Math.TAU / segs);
            double c0 = Math.cos(a0), s0 = Math.sin(a0);
            double c1 = Math.cos(a1), s1 = Math.sin(a1);
            Vec3 mid0 = center.add(c0 * radiusX * 0.56, radiusY * 0.46, s0 * radiusX * 0.56);
            Vec3 mid1 = center.add(c1 * radiusX * 0.56, radiusY * 0.46, s1 * radiusX * 0.56);
            Vec3 eq0 = center.add(c0 * radiusX, -radiusY * 0.12, s0 * radiusX);
            Vec3 eq1 = center.add(c1 * radiusX, -radiusY * 0.12, s1 * radiusX);
            g.surfaceGradient(apex, mid0, mid1, apex, cTop, cMid, cMid, cTop, 0);
            g.surfaceGradient(mid0, eq0, eq1, mid1, cMid, cEdge, cEdge, cMid, 0);
        }
    }

    /** Realistic 3D interlocking metal chain from {@code start} to {@code end} with catenary sag.
     * Dynamically scales link count with distance so it shortens cleanly as a pulled target reels in,
     * and uses matte solid metal bars (material=0) rather than pure glowing light strips.
     */
    static void metalChain3D(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, double linkLen, double sag,
                             int darkMetalRgb, int metalRgb, int glintRgb, double alpha) {
        metalChain3D(g, start, end, linkLen, sag, darkMetalRgb, metalRgb, glintRgb, alpha, true);
    }

    static void metalChain3D(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, double linkLen, double sag,
                             int darkMetalRgb, int metalRgb, int glintRgb, double alpha, boolean endShackle) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 delta = end.subtract(start);
        double dist = delta.length();
        if (dist < 0.12) return;
        int links = Math.clamp((int) Math.ceil(dist / Math.max(0.22, linkLen)), 2, 26);
        int cDark = tint(darkMetalRgb, alpha * 0.98);
        int cMid = tint(metalRgb, alpha * 0.96);
        int cGlint = tint(glintRgb, alpha * 0.80);
        double halfW = Math.clamp(linkLen * 0.24, 0.055, 0.11);
        double thick = Math.clamp(linkLen * 0.075, 0.022, 0.040);

        for (int i = 0; i < links && g.quads.size() + 8 < g.limit; i++) {
            double t0 = i / (double) links;
            double t1 = Math.min(1.0, (i + 1.18) / (double) links);
            Vec3 p0 = start.lerp(end, t0).add(0, -sag * 4.0 * t0 * (1.0 - t0), 0);
            Vec3 p1 = start.lerp(end, t1).add(0, -sag * 4.0 * t1 * (1.0 - t1), 0);
            Vec3 seg = p1.subtract(p0);
            double segLen = seg.length();
            if (segLen < 0.02) continue;
            Vec3 f = seg.scale(1.0 / segLen);
            Vec3 r = f.cross(UP);
            if (r.lengthSqr() < 1e-4) r = new Vec3(1, 0, 0);
            else r = r.normalize();
            Vec3 u = r.cross(f).normalize();
            // Alternate 90-degree planes for genuine interlocking chain links
            Vec3 planeSide = (i & 1) == 0 ? r : u;
            Vec3 planeNorm = (i & 1) == 0 ? u : r;

            Vec3 in0 = p0.add(f.scale(segLen * 0.14));
            Vec3 in1 = p1.subtract(f.scale(segLen * 0.14));
            Vec3 w = planeSide.scale(halfW);
            Vec3 th = planeSide.scale(thick);
            Vec3 bn = planeNorm.scale(thick * 0.65);

            // Two long side rails of the hollow link (matte metal, material=0)
            for (int s : new int[]{-1, 1}) {
                Vec3 aOuter = in0.add(w.scale(s));
                Vec3 aInner = in0.add(w.scale(s)).subtract(th.scale(s));
                Vec3 bOuter = in1.add(w.scale(s));
                Vec3 bInner = in1.add(w.scale(s)).subtract(th.scale(s));
                g.surface(aOuter.add(bn), aInner.add(bn), bInner.add(bn), bOuter.add(bn), s > 0 ? cMid : cDark, 0);
                g.surface(aInner.subtract(bn), aOuter.subtract(bn), bOuter.subtract(bn), bInner.subtract(bn), cDark, 0);
            }
            // Front & back curved end-caps closing the hollow loop
            Vec3 capA0 = p0.subtract(w.scale(0.85)), capA1 = p0.add(w.scale(0.85));
            Vec3 capB0 = p1.subtract(w.scale(0.85)), capB1 = p1.add(w.scale(0.85));
            g.surface(capA0, capA1, in0.add(w.scale(0.85)), in0.subtract(w.scale(0.85)), cDark, 0);
            g.surface(in1.subtract(w.scale(0.85)), in1.add(w.scale(0.85)), capB1, capB0, cMid, 0);
            // Subtle metallic rim highlight along one outer rail (restrained, never glowing neon)
            if ((i & 1) == 0) g.line(in0.add(w), in1.add(w), 0.016, cGlint);
        }
        if (endShackle) {
            // Tight iron shackle collar clamping around the target end
            g.ring(end, UP, 0.36, 0.055, cDark, 14);
            g.ring(end.add(0, 0.03, 0), UP, 0.37, 0.022, cGlint, 14);
        }
    }

    /** 3D matte blood-drenched undead grasping hand bursting from cracked earth (Zombie W rend, material=0). */
    static void bloodGraveHand(GpuSkillFx.Geometry g, Vec3 base, Vec3 inwardDir, double height, double curl, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 f = flatDir(inwardDir), r = rightOf(f);
        Vec3 wrist = base.add(0, height * 0.34, 0);
        Vec3 palm = base.add(f.scale(0.14 * curl)).add(0, height * 0.72, 0);
        // Matte dark-crimson / dried-blood flesh forearm & palm (zero green, zero white blowout)
        fistBox(g, wrist, f, r, UP, 0.14, 0.17, height * 0.36, 0x34060A, 0x6A0E14, 0x9E1820, alpha);
        fistBox(g, palm, f, r, UP, 0.15, 0.25, 0.23, 0x4A080E, 0x8A141C, 0xC4222A, alpha);
        // 4 curved blood-soaked skeletal fingers + opposing thumb
        int fingerCol = tint(0xA81A22, alpha * 0.96);
        int clawTip = tint(0xD8383E, alpha * 0.95);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double off = (i - 1.5) * 0.115;
            Vec3 kn = palm.add(r.scale(off)).add(0, 0.19, 0);
            Vec3 mid = kn.add(f.scale(0.14 + 0.14 * curl)).add(0, 0.20 * (1.0 - 0.35 * curl), 0);
            Vec3 tip = mid.add(f.scale(0.18 + 0.16 * curl)).add(0, 0.08 - 0.18 * curl, 0);
            g.line(kn, mid, 0.058, fingerCol);
            g.line(mid, tip, 0.042, clawTip);
        }
        Vec3 thBase = palm.add(r.scale(-0.26)).add(0, 0.02, 0);
        Vec3 thTip = thBase.add(f.scale(0.24 + 0.14 * curl)).add(r.scale(0.12)).add(0, 0.10, 0);
        g.line(thBase, thTip, 0.052, fingerCol);
    }

    /** Glossy 3D translucent slime gel ball with dense inner core cube (Slime E spit & R split chunks). */
    static void slimeBall3D(GpuSkillFx.Geometry g, Vec3 center, double radius, double squashY, double spin,
                            int deepRgb, int outerRgb, int brightRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 12 >= g.limit) return;
        Vec3 f = new Vec3(Math.cos(spin), 0, Math.sin(spin));
        Vec3 r = new Vec3(-Math.sin(spin), 0, Math.cos(spin));
        double hy = radius * squashY;
        double hxz = radius / Math.sqrt(Math.max(0.4, squashY));
        // Dense inner slime nucleus (matte)
        fistBox(g, center, f, r, UP, hxz * 0.56, hxz * 0.56, hy * 0.56, deepRgb, outerRgb, brightRgb, alpha * 0.92);
        // Translucent outer gelatinous cube shell (material=1)
        Vec3 df = f.scale(hxz), dr = r.scale(hxz), du = UP.scale(hy);
        Vec3 p000 = center.subtract(df).subtract(dr).subtract(du);
        Vec3 p001 = center.subtract(df).subtract(dr).add(du);
        Vec3 p010 = center.subtract(df).add(dr).subtract(du);
        Vec3 p011 = center.subtract(df).add(dr).add(du);
        Vec3 p100 = center.add(df).subtract(dr).subtract(du);
        Vec3 p101 = center.add(df).subtract(dr).add(du);
        Vec3 p110 = center.add(df).add(dr).subtract(du);
        Vec3 p111 = center.add(df).add(dr).add(du);
        int shellTop = tint(brightRgb, alpha * 0.52);
        int shellSide = tint(outerRgb, alpha * 0.44);
        g.surface(p001, p101, p111, p011, shellTop, 1);
        g.surface(p100, p110, p111, p101, shellSide, 1);
        g.surface(p010, p000, p001, p011, shellSide, 1);
        g.surface(p010, p011, p111, p110, shellSide, 1);
        g.surface(p100, p101, p001, p000, shellSide, 1);
    }

    /** 3D domed elastic slime springboard pad with pulsing upward launch chevrons (Slime E). */
    static void slimeSpringboard3D(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age,
                                   int deepRgb, int outerRgb, int brightRgb, double alpha) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        // Landing impact wobble settles quickly into gentle elastic breathing
        double settle = age < 5.0 ? 1.0 + Math.sin(age * 1.9) * 0.24 * (1.0 - age / 5.0) : 1.0 + 0.06 * Math.sin(age * 0.35);
        double domeH = 0.36 * settle;
        double baseR = radius * (age < 4.0 ? 0.72 + 0.28 * easeOut(age / 4.0) : 1.0);
        Vec3 apex = floor.add(0, domeH, 0);
        int segs = 10;
        int rimCol = tint(deepRgb, alpha * 0.88);
        int domeCol = tint(outerRgb, alpha * 0.62);
        int crownCol = tint(brightRgb, alpha * 0.78);
        for (int i = 0; i < segs && g.quads.size() + 3 < g.limit; i++) {
            double a0 = Math.PI * 2 * i / segs, a1 = Math.PI * 2 * (i + 1) / segs;
            Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0));
            Vec3 d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
            Vec3 b0 = floor.add(d0.scale(baseR)).add(0, 0.03, 0);
            Vec3 b1 = floor.add(d1.scale(baseR)).add(0, 0.03, 0);
            Vec3 m0 = floor.add(d0.scale(baseR * 0.64)).add(0, domeH * 0.72, 0);
            Vec3 m1 = floor.add(d1.scale(baseR * 0.64)).add(0, domeH * 0.72, 0);
            // Outer beveled rubbery skirt (matte)
            g.surface(b0, b1, m1, m0, rimCol, 0);
            // Glossy translucent dome cap
            g.surface(m0, m1, apex, apex, domeCol, 1);
            // Crisp specular elastic ridge
            g.line(m0, m1, 0.032, crownCol);
        }
        // Coiled elastic ring hovering at the cushion surface + 2 rising bounce chevrons
        g.ring(floor.add(0, domeH * 0.55, 0), UP, baseR * 0.82, 0.045, crownCol, 18);
        for (int k = 0; k < 2 && g.quads.size() < g.limit; k++) {
            double cyc = (age * 0.11 + k * 0.5) % 1.0;
            double lift = domeH + 0.12 + cyc * 0.75;
            double ca = alpha * Math.sin(cyc * Math.PI) * 0.88;
            double cw = baseR * 0.42 * (1.0 - cyc * 0.35);
            Vec3 tip = floor.add(0, lift + 0.20, 0);
            for (int sideIdx = 0; sideIdx < 4; sideIdx++) {
                double ang = sideIdx * Math.PI * 0.5 + Math.PI * 0.25;
                Vec3 wing = floor.add(Math.cos(ang) * cw, lift, Math.sin(ang) * cw);
                g.line(wing, tip, 0.032, tint(brightRgb, ca));
            }
        }
    }

    /** Realistic thin catenary silk strand with subtle glistening highlights & tension vibration (Spider / Spider Jockey). */
    static void silkStrand3D(GpuSkillFx.Geometry g, Vec3 start, Vec3 end, double sag, double width,
                             double waveAmp, double age, int coreRgb, int sheenRgb, double alpha, int segments) {
        if (alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 delta = end.subtract(start);
        double dist = delta.length();
        if (dist < 0.05) return;
        Vec3 dir = delta.scale(1.0 / dist);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        int segs = Math.max(4, segments);
        Vec3 prev = start;
        for (int i = 1; i <= segs && g.quads.size() + 2 < g.limit; i++) {
            double t = (double) i / segs;
            double droop = Math.sin(t * Math.PI);
            double vib = waveAmp > 0 ? Math.sin(t * Math.PI * 3.0 - age * 1.4) * waveAmp * droop : 0;
            Vec3 cur = start.lerp(end, t).add(0, -sag * droop, 0).add(side.scale(vib));
            // Core fine silk fiber + slightly wider soft pearlescent sheen
            g.line(prev, cur, width, tint(coreRgb, alpha * 0.94));
            g.line(prev, cur, width * 2.0, tint(sheenRgb, alpha * 0.34));
            prev = cur;
        }
    }

    /**
     * Believable 3D orb-weaver spiderweb with radial anchor spokes, inward-sagging catenary concentric spiral
     * silk threads, elevated outer anchor guy-wires, and optional crimson dew/anchor nodes.
     */
    static void orbWeaverWeb3D(GpuSkillFx.Geometry g, Vec3 floor, double radius, int spokes, int rings,
                               double weaveProgress, double age, int silkRgb, int nodeRgb,
                               boolean crimsonNodes, double alpha) {
        if (alpha < 0.01 || radius < 0.2 || g.quads.size() >= g.limit) return;
        double wp = Math.clamp(weaveProgress, 0.05, 1.0);
        double spokeExt = Math.min(1.0, wp / 0.45);
        int n = Math.max(6, spokes);
        double baseY = 0.10;
        Vec3 center = floor.add(0, baseY + 0.04, 0);
        // 1) Radial anchor spokes radiating from center to outer perimeter
        for (int i = 0; i < n && g.quads.size() + 4 < g.limit; i++) {
            double ang = i * Math.PI * 2.0 / n + 0.18;
            double rTip = radius * spokeExt;
            Vec3 tip = floor.add(Math.cos(ang) * rTip, baseY + 0.14 * spokeExt, Math.sin(ang) * rTip);
            Vec3 mid = center.lerp(tip, 0.5).add(0, -0.04, 0);
            g.line(center, mid, 0.030, tint(silkRgb, alpha * 0.88));
            g.line(mid, tip, 0.026, tint(silkRgb, alpha * 0.82));
            if (spokeExt > 0.88) {
                // Anchor stake guy-wire dipping cleanly to ground + anchor node bead
                Vec3 stake = floor.add(Math.cos(ang) * (radius * 1.06), 0.02, Math.sin(ang) * (radius * 1.06));
                g.line(tip, stake, 0.022, tint(silkRgb, alpha * 0.65));
                if (crimsonNodes) {
                    crystal(g, tip, 0.095, 0.13, nodeRgb, alpha * 0.92, 1);
                }
            }
        }
        // 2) Concentric inward-sagging catenary spiral threads (woven outward ring-by-ring!)
        if (wp > 0.25) {
            double spiralFrac = Math.clamp((wp - 0.25) / 0.75, 0, 1);
            int activeRings = Math.max(1, (int) Math.ceil(rings * spiralFrac));
            for (int rIdx = 1; rIdx <= activeRings && g.quads.size() + n * 2 < g.limit; rIdx++) {
                double ringFraction = (double) rIdx / rings;
                double ringR = radius * (0.20 + 0.78 * ringFraction);
                double ringAlpha = alpha * Math.clamp((spiralFrac * rings - (rIdx - 1)), 0.15, 1.0)
                        * (0.62 + 0.28 * ringFraction);
                double yOff = baseY + 0.04 + 0.09 * ringFraction;
                double width = 0.018 + 0.010 * ringFraction;
                int col = (rIdx == rings && crimsonNodes) ? tint(nodeRgb, ringAlpha * 0.78) : tint(silkRgb, ringAlpha * 0.86);
                for (int i = 0; i < n && g.quads.size() + 2 < g.limit; i++) {
                    double a0 = i * Math.PI * 2.0 / n + 0.18;
                    double a1 = (i + 1) * Math.PI * 2.0 / n + 0.18;
                    double aMid = 0.5 * (a0 + a1);
                    Vec3 p0 = floor.add(Math.cos(a0) * ringR, yOff, Math.sin(a0) * ringR);
                    Vec3 p1 = floor.add(Math.cos(a1) * ringR, yOff, Math.sin(a1) * ringR);
                    // Characteristic inward catenary sag of a real orb-weaver spiderweb!
                    double sagR = ringR * (0.84 - 0.02 * Math.sin(age * 0.25 + i));
                    Vec3 pm = floor.add(Math.cos(aMid) * sagR, yOff - 0.025, Math.sin(aMid) * sagR);
                    g.line(p0, pm, width, col);
                    g.line(pm, p1, width, col);
                }
            }
        }
    }

    /** 3D heavy iron-brass crossbow bolt for Pillager basic shots (scatter & finale rocket, material=0). */
    static void pillagerBolt3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, boolean finale, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 12 >= g.limit) return;
        Vec3 dir = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        double scale = finale ? 1.38 : 1.0;
        double shaftLen = 0.34 * scale;
        double bodyR = (finale ? 0.088 : 0.055);
        // Matte forged-iron or crimson-lacquered shaft body
        fistBox(g, pos.subtract(dir.scale(0.12 * scale)), dir, side, up, bodyR, bodyR, shaftLen,
                finale ? 0x6E1E1B : 0x26282E, finale ? 0xAE3631 : 0x3E424C, finale ? 0xCE4A3C : 0x5A606E, alpha);
        // Gleaming brass collar band
        fistBox(g, pos.add(dir.scale(0.06 * scale)), dir, side, up, bodyR * 1.24, bodyR * 1.24, 0.045 * scale,
                0x8C621C, 0xD69F38, 0xF5D276, alpha);
        if (finale) {
            fistBox(g, pos.subtract(dir.scale(0.22 * scale)), dir, side, up, bodyR * 1.24, bodyR * 1.24, 0.045 * scale,
                    0x8C621C, 0xD69F38, 0xF5D276, alpha);
        }
        // Tapered steel / gilded arrowhead
        Vec3 headBase = pos.add(dir.scale(0.22 * scale));
        Vec3 tip = pos.add(dir.scale(0.56 * scale));
        double hw = finale ? 0.145 : 0.095;
        int bladeLit = tint(finale ? 0xFFD97A : 0xD4DCE4, alpha * 0.98);
        int bladeDark = tint(finale ? 0xC87A24 : 0x6C7480, alpha * 0.96);
        g.surface(headBase.subtract(side.scale(hw)), headBase.add(side.scale(hw)), tip, tip, bladeLit, 0);
        g.surface(headBase.subtract(up.scale(hw * 0.85)), headBase.add(up.scale(hw * 0.85)), tip, tip, bladeDark, 0);
        g.line(headBase.subtract(side.scale(hw)), tip, 0.020 * scale, tint(finale ? 0xFFF3B8 : 0xFFFFFF, alpha * 0.92));
        g.line(headBase.add(side.scale(hw)), tip, 0.020 * scale, tint(finale ? 0xFFF3B8 : 0xFFFFFF, alpha * 0.92));
        // Crimson-iron stabilizer fletching fins at the tail
        Vec3 tail = pos.subtract(dir.scale(0.46 * scale));
        Vec3 finEnd = tail.add(dir.scale(0.18 * scale));
        int finCol = tint(finale ? 0x2E3036 : 0xB83430, alpha * 0.95);
        for (int s : new int[]{-1, 1}) {
            g.surface(tail, tail.add(side.scale(s * 0.11 * scale)), finEnd.add(side.scale(s * 0.04 * scale)), finEnd, finCol, 0);
            g.surface(tail, tail.add(up.scale(s * 0.09 * scale)), finEnd.add(up.scale(s * 0.03 * scale)), finEnd, finCol, 0);
        }
    }

    /** 3D matte iron-brass smoke canister grenade for Pillager W (smokescreen, material=0). */
    static void smokeCanister3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 velDir, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 14 >= g.limit) return;
        Vec3 baseDir = velDir.lengthSqr() > 1e-5 ? velDir.normalize() : new Vec3(0, 0, 1);
        double spin = age * 0.55;
        Vec3 side = baseDir.cross(UP);
        if (side.lengthSqr() < 1e-5) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 upRaw = side.cross(baseDir).normalize();
        // Tumble forward in flight around side axis
        Vec3 f = baseDir.scale(Math.cos(spin)).add(upRaw.scale(Math.sin(spin))).normalize();
        Vec3 u = side.cross(f).normalize();

        // Main gunmetal iron canister body
        fistBox(g, pos, f, side, u, 0.135, 0.135, 0.20, 0x1E2026, 0x323640, 0x4A505E, alpha);
        // Brass central locking band
        fistBox(g, pos, f, side, u, 0.148, 0.148, 0.055, 0x8F671C, 0xD4A444, 0xF5D274, alpha);
        // Crimson hazard ring near nose
        fistBox(g, pos.add(f.scale(0.11)), f, side, u, 0.142, 0.142, 0.038, 0x7A1C24, 0xC83842, 0xE65A64, alpha);
        // Top brass fuse spoon & glowing ember spark
        Vec3 fuseCap = pos.add(f.scale(0.22));
        fistBox(g, fuseCap, f, side, u, 0.068, 0.068, 0.055, 0x7A5A1A, 0xC8963A, 0xEAD078, alpha);
        crystal(g, fuseCap.add(f.scale(0.06)), 0.075, 0.085, 0xFFAE38, alpha * 0.95, 2);
    }

    /** 3D high-caliber crimson-brass artillery shell for Pillager R (curtain_salvo, material=0). */
    static void pillagerCannonShell3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, boolean empowered, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 18 >= g.limit) return;
        Vec3 dir = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        double sc = empowered ? 1.32 : 1.05;
        double r = 0.135 * sc;
        // Main matte crimson-iron shell casing
        fistBox(g, pos, dir, side, up, r, r, 0.38 * sc, 0x761F1C, 0xAE3631, 0xC84A40, alpha);
        // 3 raised brass pressure bands
        for (double zOff : new double[]{-0.22, 0.0, 0.22}) {
            fistBox(g, pos.add(dir.scale(zOff * sc)), dir, side, up, r * 1.12, r * 1.12, 0.036 * sc,
                    0x8E6820, 0xC89A42, 0xEBD284, alpha);
        }
        // Tapered 4-sided warhead nosecone
        Vec3 noseBase = pos.add(dir.scale(0.38 * sc));
        Vec3 noseTip = pos.add(dir.scale(0.76 * sc));
        double nr = r * 1.05;
        int noseLit = tint(empowered ? 0xE6483E : 0xBA3832, alpha);
        int noseDark = tint(0x7C221E, alpha);
        g.surface(noseBase.subtract(side.scale(nr)).add(up.scale(nr * 0.7)), noseBase.add(side.scale(nr)).add(up.scale(nr * 0.7)), noseTip, noseTip, noseLit, 0);
        g.surface(noseBase.subtract(side.scale(nr)).subtract(up.scale(nr * 0.7)), noseBase.add(side.scale(nr)).subtract(up.scale(nr * 0.7)), noseTip, noseTip, noseDark, 0);
        g.surface(noseBase.add(side.scale(nr * 0.7)).subtract(up.scale(nr)), noseBase.add(side.scale(nr * 0.7)).add(up.scale(nr)), noseTip, noseTip, noseLit, 0);
        g.surface(noseBase.subtract(side.scale(nr * 0.7)).subtract(up.scale(nr)), noseBase.subtract(side.scale(nr * 0.7)).add(up.scale(nr)), noseTip, noseTip, noseDark, 0);
        // Dark iron tail stabilizer fins
        Vec3 finBack = pos.subtract(dir.scale(0.46 * sc));
        Vec3 finFront = pos.subtract(dir.scale(0.24 * sc));
        int finCol = tint(0x36383E, alpha * 0.96);
        for (int s : new int[]{-1, 1}) {
            g.surface(finBack.add(side.scale(s * 0.04 * sc)), finBack.add(side.scale(s * 0.24 * sc)),
                    finFront.add(side.scale(s * 0.10 * sc)), finFront, finCol, 0);
            g.surface(finBack.add(up.scale(s * 0.04 * sc)), finBack.add(up.scale(s * 0.20 * sc)),
                    finFront.add(up.scale(s * 0.08 * sc)), finFront, finCol, 0);
        }
        // Bright thruster nozzle glow at rear
        crystal(g, pos.subtract(dir.scale(0.44 * sc)), 0.11 * sc, 0.16 * sc, empowered ? 0xFFF29C : 0xFFAA3C, alpha * 0.94, 2);
    }

    /** Sculpted 3D matte blackstone & gilded crossbow bolt for Piglin Q (bolt & bargain_bolt, material=0). */
    static void gildedBolt3D(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, boolean wide, double age, double alpha) {
        if (alpha < 0.01 || g.quads.size() + 12 >= g.limit) return;
        Vec3 dir = fwd.lengthSqr() > 1e-6 ? fwd.normalize() : new Vec3(0, 0, 1);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        else side = side.normalize();
        Vec3 up = side.cross(dir).normalize();

        double sc = wide ? 1.35 : 1.05;
        double shaftR = wide ? 0.085 : 0.058;
        // Matte blackstone-iron bolt shaft
        fistBox(g, pos.subtract(dir.scale(0.16 * sc)), dir, side, up, shaftR, shaftR, 0.34 * sc,
                0x1A151B, 0x2A232D, 0x3E3442, alpha);
        // Gilded collar ring
        fistBox(g, pos.add(dir.scale(0.08 * sc)), dir, side, up, shaftR * 1.32, shaftR * 1.32, 0.055 * sc,
                0xA47018, 0xE6AA30, 0xFFE996, alpha);
        // Faceted golden broadhead (crimson-gold core for bargain_bolt)
        Vec3 headBase = pos.add(dir.scale(0.18 * sc));
        Vec3 tip = pos.add(dir.scale(0.54 * sc));
        double hw = wide ? 0.175 : 0.115;
        int headLit = tint(wide ? 0xFFD966 : 0xFFF099, alpha);
        int headMid = tint(wide ? 0xD83838 : 0xE8A828, alpha * 0.98);
        g.surface(headBase.subtract(side.scale(hw)), headBase.add(side.scale(hw)), tip, tip, headLit, 0);
        g.surface(headBase.subtract(up.scale(hw * 0.8)), headBase.add(up.scale(hw * 0.8)), tip, tip, headMid, 0);
        g.line(headBase.subtract(side.scale(hw)), tip, 0.024 * sc, tint(0xFFF6C2, alpha * 0.94));
        g.line(headBase.add(side.scale(hw)), tip, 0.024 * sc, tint(0xFFF6C2, alpha * 0.94));
        // Fletching vanes
        Vec3 tail = pos.subtract(dir.scale(0.48 * sc));
        Vec3 fEnd = tail.add(dir.scale(0.18 * sc));
        int vaneCol = tint(wide ? 0xC83032 : 0xD89A24, alpha * 0.94);
        for (int s : new int[]{-1, 1}) {
            g.surface(tail, tail.add(side.scale(s * 0.12 * sc)), fEnd.add(side.scale(s * 0.04 * sc)), fEnd, vaneCol, 0);
        }
        if (wide) {
            goldCoin(g, pos.subtract(dir.scale(0.24)), 0.21, age * 0.80, alpha);
        }
    }
}
