package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.data.DataJson.*;

/** Pure shape resolution shared by accepted casts and their local aiming prediction. */
public final class SkillShapeGeometry {
    // The live parry counter uses a swept capsule independent of the initial aiming guide.
    public static final double WITHER_RIPOSTE_RADIUS = 1.35;
    private static final double EPSILON = 1.0e-7;
    private static final int MAX_CANDIDATES = 512;
    private static final double DIAGONAL = Math.sqrt(.5);
    private SkillShapeGeometry() {}

    /** Convert a caster origin once. Hit tests and region packets always use the resolved center. */
    public static Vec3 fixedCenter(JsonObject area, Vec3 origin, Vec3 heading) {
        double offset = num(area, "forwardOffset", 0);
        if (offset == 0) return origin;
        Vec3 flat = heading.multiply(1, 0, 1).normalize();
        if (flat.lengthSqr() < EPSILON) flat = new Vec3(0, 0, 1);
        return origin.add(flat.scale(offset));
    }

    public static double forwardEllipseReach(JsonObject area) {
        return num(area, "forwardOffset", 0) + num(area, "length", 0) * .5;
    }

    /** A delayed melee swing follows its wielder only until contact. A landing owns its own centre. */
    public static boolean followsMeleeWindup(JsonObject skill, JsonObject area) {
        if (skill.has("travel") || area.has("advance") || !str(area, "anchor", "fixed").equals("fixed")
                || num(area, "delay", 0) <= 0) return false;
        return num(area, "startSweepRadius", 0) > 0
                || "ring".equals(str(area, "shape", "")) && num(area, "innerRadius", -1) == 0;
    }

    /** Round once, after applying the whole rank bonus. */
    public static int wallWidth(JsonObject terrainEffect, int rank) {
        int base = integer(terrainEffect, "wallWidth", 3);
        double growth = Math.max(0, num(terrainEffect, "wallWidthPerRank", 0));
        return Math.clamp(Math.round(base + Math.max(0, rank - 1) * growth), 1, 11);
    }

    /** Follow updates store the caster's facing. Rotate only when resolving the footprint. */
    public static Vec3 footprintHeading(JsonObject area, Vec3 facing) {
        return bool(area, "diagonalCross", false) ? diagonalTurn(facing, 1) : facing;
    }

    /** Face so the first arm of an automatically aimed field passes through the chosen target. */
    public static Vec3 facingForArm(JsonObject area, Vec3 arm) {
        return bool(area, "diagonalCross", false) ? diagonalTurn(arm, -1) : arm;
    }

    private static Vec3 diagonalTurn(Vec3 vector, int sign) {
        return new Vec3((vector.x + sign * vector.z) * DIAGONAL, vector.y,
                (vector.z - sign * vector.x) * DIAGONAL);
    }

    /** Returns a detached area; a cast's strength must be the accepted, clamped strength. */
    public static JsonObject resolveArea(JsonObject skill, double strength) {
        JsonObject area = obj(skill, "area").deepCopy(), charge = obj(skill, "charge");
        if (bool(charge, "scaleRadius", true)) {
            double scale = Double.isFinite(strength) ? Math.clamp(strength, .1, 8) : 1;
            for (String key : List.of("radius", "length", "width", "innerRadius", "centerRadius", "forwardOffset"))
                if (area.has(key)) area.addProperty(key, Math.min(128, num(area, key, 0) * scale));
        }
        JsonObject geometry = obj(area, "chargeGeometry");
        if (geometry.size() > 0) {
            double progress = chargeProgress(skill, strength);
            for (String key : List.of("Length", "Width")) {
                String output = key.toLowerCase(java.util.Locale.ROOT);
                if (geometry.has("min" + key) && geometry.has("max" + key))
                    area.addProperty(output, interpolate(geometry, key, progress, num(area, output, 0)));
            }
            // Existing line adjudication uses radius as half width.
            if (area.has("width")) area.addProperty("radius", num(area, "width", 0) * .5);
        }
        return area;
    }

    /** The launch heading and origin stay fixed for the entire ground-field lease, including late replay. */
    public static Vec3 advanceCenter(JsonObject area, Vec3 origin, Vec3 heading, double age) {
        JsonObject advance = obj(area, "advance");
        double elapsed = age - num(area, "delay", 0);
        double fraction = Math.clamp(elapsed / Math.max(1, num(advance, "ticks", 1)), 0, 1);
        return origin.add(heading.multiply(1, 0, 1).normalize().scale(num(advance, "distance", 0) * fraction));
    }

    public static int lastFieldPulse(JsonObject area) {
        int start = integer(area, "delay", 0), every = Math.max(1, integer(area, "every", 1));
        int active = integer(area, "duration", 1) - 1 - start;
        return start + active / every * every;
    }

    /** Broad phase for auto-aim only. The web remains visible between damage pulses. */
    public static double advancePulseReach(JsonObject area) {
        Vec3 end = advanceCenter(area, Vec3.ZERO, new Vec3(0, 0, 1), lastFieldPulse(area));
        return end.z + num(area, str(area, "shape", "").equals("box") ? "length" : "radius", 0);
    }

    public static boolean advanceCanHit(JsonObject area, Vec3 origin, Vec3 target) {
        return advanceCanHit(area, origin, target, 0);
    }

    /** Bone waves use the forward rectangle. Web contact also requires the tile under the target. */
    public static boolean advanceCanHit(JsonObject area, Vec3 origin, Vec3 target, double hitRadius) {
        boolean box = str(area, "shape", "").equals("box");
        Vec3 direction = target.subtract(origin).multiply(1, 0, 1).normalize();
        double radius = num(area, "radius", 0);
        double tileX = Math.floor(target.x) + .5, tileZ = Math.floor(target.z) + .5;
        int start = integer(area, "delay", 0), step = Math.max(1, integer(area, "every", 1));
        int finish = start + integer(obj(area, "advance"), "ticks", 1);
        for (int age = start, last = lastFieldPulse(area); age <= last; age += step) {
            Vec3 center = advanceCenter(area, origin, direction, age);
            if (box ? PlanarGeometry.inside(area, center, center, direction, target, hitRadius)
                    : target.subtract(center).horizontalDistanceSqr() <= radius * radius
                    && Math.hypot(tileX - center.x, tileZ - center.z) <= radius) return true;
            if (age >= finish) break;
        }
        return false;
    }

    public static double chargeProgress(JsonObject skill, double strength) {
        JsonObject charge = obj(skill, "charge");
        double low = num(charge, "minMultiplier", 1), high = num(charge, "maxMultiplier", low);
        return !Double.isFinite(strength) || high <= low ? 0 : Math.clamp((strength - low) / (high - low), 0, 1);
    }

    public static int travelTicks(JsonObject skill, double strength, int fallback) {
        JsonObject geometry = obj(obj(skill, "area"), "chargeGeometry");
        return Math.clamp((int)Math.round(interpolate(geometry, "TravelTicks", chargeProgress(skill, strength), fallback)), 1, 1200);
    }

    private static double interpolate(JsonObject geometry, String key, double progress, double fallback) {
        double low = num(geometry, "min" + key, fallback), high = num(geometry, "max" + key, low);
        return low + (high - low) * progress;
    }

    public record Candidate(int id, Vec3 center, double hitRadius) {}
    public record Segment(Vec3 from, Vec3 to, int target) {}
    public record Clip(Vec3 point, Vec3 normal, boolean blocked) {
        public static Clip miss(Vec3 end) { return new Clip(end, Vec3.ZERO, false); }
    }
    @FunctionalInterface public interface Clipper { Clip clip(Vec3 from, Vec3 to); }
    public record Path(List<Segment> segments) {
        public Path { segments = List.copyOf(segments); }
        public double length() { return segments.stream().mapToDouble(s -> s.from.distanceTo(s.to)).sum(); }
    }

    /**
     * First ray follows aim. An enemy contact redirects to the nearest unobstructed unvisited enemy;
     * a wall contact reflects the current ray. All segments share one optical-length budget.
     * Callers supply only legal visible enemies on the permitted support layer, and native COLLIDER clips.
     */
    public static Path ricochet(Vec3 origin, Vec3 direction, double totalLength, int maxBounces,
                                double halfWidth, List<Candidate> candidates, Clipper clipper) {
        return ricochet(origin, direction, totalLength, totalLength, maxBounces, halfWidth, candidates, clipper);
    }

    /** Spare length beyond the first ray is reserved for enemy-to-enemy chains. */
    public static boolean chainsOnlyOnContact(JsonObject area) {
        double total = num(obj(area, "ricochet"), "totalLength", 14);
        return num(area, "length", total) + EPSILON < total;
    }

    public static Path ricochet(Vec3 origin, Vec3 direction, JsonObject area,
                                List<Candidate> candidates, Clipper clipper) {
        var options = obj(area, "ricochet");
        double total = num(options, "totalLength", 14);
        return ricochet(origin, direction, num(area, "length", total), total, integer(options, "maxBounces", 3),
                num(area, "width", 1.4) * .5, candidates, clipper);
    }

    private static Path ricochet(Vec3 origin, Vec3 direction, double firstLength, double totalLength, int maxBounces,
                                 double halfWidth, List<Candidate> candidates, Clipper clipper) {
        if (!finite(origin) || !finite(direction) || !Double.isFinite(totalLength) || totalLength <= 0)
            return new Path(List.of());
        if (!Double.isFinite(firstLength) || firstLength <= 0) return new Path(List.of());
        boolean enemyChain = firstLength + EPSILON < totalLength;
        List<Candidate> available = candidates.stream().filter(c -> c.id > 0 && finite(c.center)
                        && Double.isFinite(c.hitRadius) && c.hitRadius >= 0)
                .sorted(Comparator.comparingDouble((Candidate c) -> c.center.distanceToSqr(origin)).thenComparingInt(Candidate::id))
                .limit(MAX_CANDIDATES).toList();
        Vec3 point = origin, heading = direction.normalize();
        if (heading.lengthSqr() < EPSILON) return new Path(List.of());
        double remaining = Math.min(128, totalLength), width = Math.clamp(halfWidth, 0, 16);
        int redirects = Math.clamp(maxBounces, 0, 3);
        var visited = new HashSet<Integer>();
        List<Segment> result = new ArrayList<>(redirects + 1);
        boolean seekEnemy = false;
        for (int part = 0; part <= redirects && remaining > EPSILON; part++) {
            if (seekEnemy) {
                Candidate next = nearestVisible(point, remaining, available, visited, clipper);
                if (next != null) heading = next.center.subtract(point).normalize();
                else if (enemyChain) break;
            }
            double reach = part == 0 ? Math.min(firstLength, remaining) : remaining;
            Vec3 end = point.add(heading.scale(reach));
            Clip wall = safeClip(clipper, point, end);
            double wallDistance = wall.point.distanceTo(point);
            Candidate first = null;
            double firstDistance = wallDistance + EPSILON;
            for (Candidate candidate : available) {
                if (visited.contains(candidate.id)) continue;
                // Support-layer eligibility is separate; contact itself is planar like other hero beams.
                double time = PlanarGeometry.segmentContact(point.x, point.z, end.x, end.z,
                        candidate.center.x, candidate.center.z, candidate.hitRadius + width);
                if (!Double.isFinite(time)) continue;
                double distance = reach * time;
                if (distance > wallDistance + EPSILON || wall.blocked && distance >= wallDistance - EPSILON) continue;
                if (distance < firstDistance - EPSILON || Math.abs(distance - firstDistance) <= EPSILON
                        && (first == null || candidate.id < first.id)) {
                    first = candidate;
                    firstDistance = distance;
                }
            }
            Vec3 finish = first == null ? wall.point : point.add(heading.scale(firstDistance));
            result.add(new Segment(point, finish, first == null ? -1 : first.id));
            remaining -= point.distanceTo(finish);
            point = finish;
            if (first != null) {
                visited.add(first.id);
                seekEnemy = true;
            } else if (!enemyChain && wall.blocked && wall.normal.lengthSqr() > EPSILON) {
                Vec3 normal = wall.normal.normalize();
                heading = heading.subtract(normal.scale(2 * heading.dot(normal))).normalize();
                // Move strictly outside the contacted face; count this numerical escape in the budget.
                double escape = Math.min(.002, remaining);
                point = point.add(heading.scale(escape));
                remaining -= escape;
                seekEnemy = false;
            } else break;
        }
        return new Path(result);
    }

    /** These missiles stop at first contact. Lightning alone may then jump to three nearby units.
     * Distances after contact are centre-to-centre per hop, with no wall bounces or revisits. */
    public static Path contactPath(Vec3 start, Vec3 end, double halfWidth, double chainRadius,
                                   List<Candidate> candidates, Clipper clipper) {
        Vec3 heading = end.subtract(start).multiply(1, 0, 1);
        Path first = ricochet(start, heading, heading.length(), 0, halfWidth, candidates, clipper);
        if (chainRadius <= 0 || first.segments.isEmpty()) return first;
        int target = first.segments.getFirst().target;
        if (target < 0) return first;
        Candidate hit = candidates.stream().filter(c -> c.id == target).findFirst().orElseThrow();
        List<Segment> result = new ArrayList<>(first.segments);
        var used = new HashSet<Integer>();
        used.add(hit.id);
        while (used.size() < 4) {
            Candidate next = nearestVisible(hit.center, chainRadius, candidates, used, clipper);
            if (next == null) break;
            result.add(new Segment(hit.center, next.center, next.id));
            used.add(next.id);
            hit = next;
        }
        return new Path(result);
    }

    private static Candidate nearestVisible(Vec3 point, double remaining, List<Candidate> candidates,
                                            HashSet<Integer> visited, Clipper clipper) {
        Candidate winner = null;
        double best = Double.POSITIVE_INFINITY;
        for (Candidate candidate : candidates) {
            if (visited.contains(candidate.id)) continue;
            double distance = candidate.center.distanceTo(point);
            if (distance > remaining + EPSILON || distance < EPSILON || distance > best + EPSILON) continue;
            Clip clip = safeClip(clipper, point, candidate.center);
            if (clip.blocked && clip.point.distanceTo(point) < distance - EPSILON) continue;
            if (distance < best - EPSILON || winner == null || candidate.id < winner.id) {
                winner = candidate;
                best = distance;
            }
        }
        return winner;
    }

    private static Clip safeClip(Clipper clipper, Vec3 from, Vec3 to) {
        Clip clip = clipper.clip(from, to);
        if (clip == null || !finite(clip.point) || !finite(clip.normal)) return new Clip(from, Vec3.ZERO, true);
        // A callback must not extend a ray or introduce a remote endpoint.
        if (clip.point.distanceToSqr(from) > to.distanceToSqr(from) + EPSILON) return new Clip(from, Vec3.ZERO, true);
        return clip;
    }

    /**
     * Exact 2D physical Snell's Law refraction (plus Total Internal Reflection) of an incident planar ray
     * passing through a 3-sided equilateral crystal prism (refractive index n = 1.42) oriented at {@code prismYaw}.
     * Shared 1:1 between server beam resolution and client aim preview.
     */
    public static Vec3 refractEquilateralPrism(Vec3 inDir, double prismYaw) {
        if (inDir == null) return new Vec3(0, 0, 1);
        Vec3 d = inDir.multiply(1, 0, 1);
        if (d.lengthSqr() < 1e-6) return new Vec3(0, 0, 1);
        d = d.normalize();
        // 3 outward unit normals of the equilateral crystal prism spaced 120° apart
        Vec3[] normals = new Vec3[3];
        for (int k = 0; k < 3; k++) {
            double ang = prismYaw + k * (Math.PI * 2.0 / 3.0);
            normals[k] = new Vec3(Math.cos(ang), 0, Math.sin(ang));
        }
        // 1. Entry interface: face whose outward normal points most directly against the incoming ray
        int entryIdx = 0;
        double minDot = Double.POSITIVE_INFINITY;
        for (int k = 0; k < 3; k++) {
            double dot = d.dot(normals[k]);
            if (dot < minDot) { minDot = dot; entryIdx = k; }
        }
        Vec3 nIn = normals[entryIdx];
        double etaEnter = 1.0 / 1.42; // air -> prismarine crystal
        double sinI1 = d.x * nIn.z - d.z * nIn.x;
        double sinT1 = Math.clamp(sinI1 * etaEnter, -0.94, 0.94);
        double cosT1 = Math.sqrt(Math.max(0.0, 1.0 - sinT1 * sinT1));
        Vec3 tanIn = new Vec3(nIn.z, 0, -nIn.x);
        Vec3 internal = nIn.scale(-cosT1).add(tanIn.scale(sinT1)).normalize();

        // 2. Exit interface: whichever of the remaining 2 crystal faces the internal ray exits through
        int exitIdx = (entryIdx + 1) % 3;
        double maxDot = Double.NEGATIVE_INFINITY;
        for (int k = 0; k < 3; k++) {
            if (k == entryIdx) continue;
            double dot = internal.dot(normals[k]);
            if (dot > maxDot) { maxDot = dot; exitIdx = k; }
        }
        Vec3 nOut = normals[exitIdx];
        double etaExit = 1.42; // prismarine crystal -> air
        double sinI2 = internal.x * nOut.z - internal.z * nOut.x;
        double sinT2 = sinI2 * etaExit;
        if (Math.abs(sinT2) >= 0.96) {
            // Total Internal Reflection across exit face
            Vec3 refl = internal.subtract(nOut.scale(2.0 * internal.dot(nOut)));
            return refl.lengthSqr() > 1e-6 ? refl.normalize() : d;
        }
        double cosT2 = Math.sqrt(Math.max(0.0, 1.0 - sinT2 * sinT2));
        Vec3 tanOut = new Vec3(nOut.z, 0, -nOut.x);
        Vec3 out = nOut.scale(cosT2).add(tanOut.scale(sinT2));
        return out.lengthSqr() > 1e-6 ? out.normalize() : d;
    }

    private static boolean finite(Vec3 value) {
        return value != null && Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z);
    }
}
