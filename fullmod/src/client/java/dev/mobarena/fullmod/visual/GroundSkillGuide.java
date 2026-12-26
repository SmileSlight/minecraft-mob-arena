package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Depth-tested local aiming geometry. Ground projection is used only for top-down aiming and basic range. */
final class GroundSkillGuide {
    static final int ICE = 0xcef6ff;
    static final int CYAN = 0x56dfff;
    static final int RETICLE = 0xa0f2ff;
    private static final int MAX_SKILL_SAMPLES = 144;
    private static final int MAX_BASIC_SAMPLES = 64;
    private static final int MAX_QUADS = 640;
    private static final double EDGE_WIDTH = .062;
    private static final double TERRAIN_STEP = .75;

    record Quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int startColor, int endColor) {}
    private final ClientLevel level;
    private final Player player;
    private final boolean project;
    private final boolean basic;
    private final Map<Vec3, Vec3> heights = new HashMap<>();
    private final Map<Vec3, Boolean> visibility = new HashMap<>();
    private final List<Quad> quads = new ArrayList<>();
    private int sightChecks;
    private Vec3 sightOrigin;

    GroundSkillGuide(ClientLevel level, Player player, boolean project, boolean basic) {
        this.level = level;
        this.player = player;
        this.project = project || basic;
        this.basic = basic;
    }

    List<Quad> geometry() { return quads; }

    void sightFrom(Vec3 origin) {
        if (!java.util.Objects.equals(sightOrigin, origin)) {
            sightOrigin = origin;
            visibility.clear();
        }
    }

    void attackRange(Vec3 center, double radius) {
        // Two 32-point rings fit the existing 64-sample terrain budget. The center stays clear.
        ring(center, radius, .56 * radius, 32, ICE, 184, 32, .056, 1);
    }

    void castRange(Vec3 center, double radius) {
        Vec3 origin = sightOrigin;
        sightFrom(null);
        if (radius >= 20) {
            artilleryRange(center, radius);
        } else {
            ring(center, radius, 0, arcSamples(radius, 32), CYAN, 102, 0, .041, 2);
        }
        sightFrom(origin);
    }

    /**
     * Planar long-range circular bombardment envelope (e.g. Ghast R 20.0m).
     * Never drops vertices over empty air outside floating platforms or blows the terrain-clip sample budget;
     * draws a single crisp outer circle matching the exact 1:1 clickable server range!
     */
    void artilleryRange(Vec3 center, double radius) {
        if (radius <= 0) return;
        double y = center.y + 0.06;
        drawPlanarRing(center, y, radius, 64, CYAN, 205, 0.14, 1);
    }

    private void drawPlanarRing(Vec3 center, double y, double radius, int samples, int rgb, int alpha, double width, int stride) {
        Vec3[] rim = new Vec3[samples];
        for (int i = 0; i < samples; i++) {
            double ang = Math.TAU * i / samples;
            Vec3 raw = new Vec3(center.x + Math.sin(ang) * radius, y, center.z + Math.cos(ang) * radius);
            rim[i] = raw;
        }
        int col = argb(rgb, alpha);
        for (int i = 0; i < samples; i += stride) {
            int next = (i + 1) % samples;
            Vec3 a = rim[i], b = rim[next];
            Vec3 offA = a.subtract(center).multiply(1, 0, 1).normalize().scale(width * 0.5);
            Vec3 offB = b.subtract(center).multiply(1, 0, 1).normalize().scale(width * 0.5);
            if (quads.size() < MAX_QUADS) {
                quads.add(new Quad(a.subtract(offA), a.add(offA), b.add(offB), b.subtract(offB), col, col));
            }
        }
    }

    void circle(Vec3 center, double radius) { disc(center, radius, 0, 0); }

    void allyRange(Vec3 center, double radius) {
        Vec3 origin = sightOrigin;
        sightFrom(null);
        ring(center, radius, 0, 32, 0x83ffd2, 205, 0, .058, 2);
        sightFrom(origin);
    }

    void squareWall(Vec3 center, int width) {
        for (int inset = 0; inset < 2; inset++) {
            double radius = width * .5 - inset;
            if (radius <= 0) break;
            Vec3 a = center.add(-radius, 0, -radius), b = center.add(radius, 0, -radius);
            Vec3 c = center.add(radius, 0, radius), d = center.add(-radius, 0, radius);
            line(a, b, false);
            line(b, c, false);
            line(c, d, false);
            line(d, a, false);
        }
    }

    void echoTarget(Vec3 caster, Vec3 center, double radius, int stacks) {
        // Eight targets fit the same projection budget as a single ordinary skill.
        ring(center, radius, 0, 8, stacks >= 3 ? 0xb995ff : CYAN, 230, 0, .072, 1);
        if (stacks >= 2) {
            Vec3 pull = caster.subtract(center).multiply(1, 0, 1);
            if (pull.lengthSqr() > .25) line(center, center.add(pull.normalize().scale(Math.min(.8, pull.length()))), true);
        }
    }

    void disc(Vec3 center, double radius, double inner, double core) {
        ring(center, radius, Math.clamp(inner, 0, radius), arcSamples(radius, 36), CYAN, 222, 53, EDGE_WIDTH, 1);
        if (inner > 0) ring(center, inner, 0, arcSamples(inner, 30), CYAN, 187, 0, EDGE_WIDTH, 1);
        if (core > 0) ring(center, core, 0, arcSamples(core, 28), CYAN, 222, 64, EDGE_WIDTH, 1);
    }

    private static int arcSamples(double radius, int limit) {
        return Math.clamp((int) Math.ceil(2 * Math.PI * radius / .68), 14, limit);
    }

    private void ring(Vec3 center, double radius, double inner, int samples, int rgb, int edgeAlpha,
                      int fillAlpha, double width, int strokeStride) {
        if (radius <= 0) return;
        Vec3[] rim = new Vec3[samples], innerRim = new Vec3[samples];
        for (int i = 0; i < samples; i++) {
            double angle = 2 * Math.PI * i / samples;
            rim[i] = surface(at(center, radius, angle));
        }
        if (fillAlpha > 0) {
            for (int i = 0; i < samples; i++) {
                double angle = 2 * Math.PI * i / samples;
                innerRim[i] = rim[i] == null ? null : surface(at(center, inner, angle));
            }
        }
        for (int i = 0; i < samples; i++) {
            int next = (i + 1) % samples;
            if (fillAlpha > 0) {
                int near = argb(rgb, basic ? 0 : (inner > 0 ? fillAlpha / 3 : fillAlpha / 5));
                area(innerRim[i], innerRim[next], rim[next], rim[i], near, argb(rgb, fillAlpha));
            }
            if (i % strokeStride == 0 && rim[i] != null && rim[next] != null) {
                Vec3 a = rim[i], b = rim[next];
                // Use the same radial width at either side of a join so a solid ring cannot split into dashes.
                Vec3 offsetA = a.subtract(center).multiply(1, 0, 1).normalize().scale(width / 2);
                Vec3 offsetB = b.subtract(center).multiply(1, 0, 1).normalize().scale(width / 2);
                int edge = argb(rgb, edgeAlpha);
                area(a.subtract(offsetA), a.add(offsetA), b.add(offsetB), b.subtract(offsetB), edge, edge);
            }
        }
    }

    void cone(Vec3 center, Vec3 direction, double radius, double halfAngle) {
        cone(center, direction, radius, halfAngle, 0);
    }

    /** Join the rear contact arc directly to the two sides, without drawing a false inner boundary. */
    private void sweepCap(Vec3 center, Vec3 direction, double radius, double halfAngle) {
        double heading = Math.atan2(direction.x, direction.z);
        Vec3 start = surface(center), previous = null;
        for (int i = 0; i <= 16; i++) {
            double angle = heading + halfAngle + (Math.TAU - 2 * halfAngle) * i / 16;
            Vec3 point = surface(at(center, radius, angle));
            if (i > 0) {
                area(start, start, previous, point, argb(CYAN, 12), argb(CYAN, 45));
                outline(previous, point);
            }
            previous = point;
        }
    }

    void cone(Vec3 center, Vec3 direction, double radius, double halfAngle, double sweep) {
        int samples = 24;
        Vec3 start = surface(center), lastRim = null, lastMid = null, firstRim = null;
        double heading = Math.atan2(direction.x, direction.z);
        for (int i = 0; i <= samples; i++) {
            double angle = heading - halfAngle + 2 * halfAngle * i / samples;
            Vec3 rim = surface(at(center, radius, angle)), mid = surface(at(center, radius * .56, angle));
            if (i == 0) firstRim = rim;
            if (i > 0) {
                area(start, start, mid, lastMid, argb(CYAN, 0), argb(CYAN, 16));
                area(lastMid, mid, rim, lastRim, argb(CYAN, 16), argb(CYAN, 60));
                stroke(lastRim, rim, EDGE_WIDTH, argb(CYAN, 225));
            }
            lastRim = rim;
            lastMid = mid;
        }
        if (sweep > 0) sweepCap(center, direction, sweep, halfAngle);
        outline(sweep > 0 ? surface(at(center, sweep, heading - halfAngle)) : start, firstRim);
        outline(sweep > 0 ? surface(at(center, sweep, heading + halfAngle)) : start, lastRim);
    }

    void ellipse(Vec3 center, Vec3 direction, double length, double width) {
        Vec3 right = side(direction), start = surface(center), previous = null, first = null;
        int samples = 36;
        for (int i = 0; i <= samples; i++) {
            double angle = 2 * Math.PI * i / samples;
            Vec3 point = surface(center.add(direction.scale(Math.cos(angle) * length * .5))
                    .add(right.scale(Math.sin(angle) * width * .5)));
            if (i == 0) first = point;
            else {
                area(start, start, previous, point, argb(CYAN, 10), argb(CYAN, 57));
                outline(previous, point);
            }
            previous = point;
        }
        outline(previous, first);
    }

    /** From the caster, trace the outer envelope of the forward oval and the close hit circle. */
    void meleeEllipse(Vec3 center, Vec3 direction, double length, double width, double offset, double sweep) {
        Vec3 foot = center.subtract(direction.scale(offset));
        Vec3 start = surface(foot), previous = null;
        double heading = Math.atan2(direction.x, direction.z);
        double axial = 4 / (length * length), lateral = 4 / (width * width);
        for (int i = 0; i <= 60; i++) {
            double angle = Math.TAU * i / 60, c = Math.cos(angle), s = Math.sin(angle);
            double a = axial * c * c + lateral * s * s, b = axial * offset * c;
            double far = (b + Math.sqrt(Math.max(0, b * b - a * (axial * offset * offset - 1)))) / a;
            Vec3 rim = surface(at(foot, Math.max(sweep, far), heading + angle));
            if (i > 0) {
                area(start, start, previous, rim, argb(CYAN, 10), argb(CYAN, 57));
                outline(previous, rim);
            }
            previous = rim;
        }
    }

    /** Internal strands decorate an unchanged full disc/rectangle damage footprint. */
    void web(Vec3 center, Vec3 direction, double radius, double length, double width, boolean stacked) {
        if (stacked) {
            Vec3 right = side(direction);
            for (int i = 0; i <= 5; i++) {
                Vec3 along = center.add(direction.scale(length * i / 5));
                line(along.add(right.scale(width * .5)), along.subtract(right.scale(width * .5)), false);
            }
            line(center, center.add(direction.scale(length)), true);
        } else {
            for (int i = 0; i < 8; i++) {
                double angle = 2 * Math.PI * i / 8;
                line(center, center.add(Math.sin(angle) * radius, 0, Math.cos(angle) * radius), false);
            }
            // One interior web ring keeps terrain and draw budgets bounded.
            ring(center, radius * .52, 0, 16, CYAN, 130, 0, .028, 1);
        }
    }

    void cross(Vec3 center, Vec3 direction, double halfLength, double halfWidth) {
        double inner = Math.min(halfWidth, halfLength);
        Vec3 side = side(direction);
        strip(center.add(direction.scale(-halfLength)), center.add(direction.scale(halfLength)), side, inner);
        strip(center.add(side.scale(-halfLength)), center.add(side.scale(-inner)), direction, inner);
        strip(center.add(side.scale(inner)), center.add(side.scale(halfLength)), direction, inner);
        double[][] corners = {
                {-inner, -halfLength}, {inner, -halfLength}, {inner, -inner},
                {halfLength, -inner}, {halfLength, inner}, {inner, inner},
                {inner, halfLength}, {-inner, halfLength}, {-inner, inner},
                {-halfLength, inner}, {-halfLength, -inner}, {-inner, -inner}
        };
        Vec3 previous = center.add(direction.scale(-inner)).add(side.scale(-inner));
        for (double[] corner : corners) {
            Vec3 point = center.add(direction.scale(corner[0])).add(side.scale(corner[1]));
            line(previous, point, false);
            previous = point;
        }
    }

    void channel(Vec3 start, Vec3 end, double halfWidth, Vec3 direction, boolean arrow) {
        channel(start, end, halfWidth, direction, arrow, 0);
    }

    void channel(Vec3 start, Vec3 end, double halfWidth, Vec3 direction, boolean arrow, double sweep) {
        double distance = end.subtract(start).horizontalDistance();
        if (distance < .02) return;
        Vec3 side = side(direction);
        if (!arrow) {
            Vec3 offset = side.scale(halfWidth);
            // Reuse each pair of terrain samples for the fill and both rails. A full-length
            // charge must still fit its launch sweep and terminal fan in the projection budget.
            strip(start, end, side, halfWidth, true);
            if (sweep > 0) {
                sweepCap(start, direction, sweep, Math.PI * .5);
                Vec3 contact = side.scale(sweep);
                line(start.add(offset), start.add(contact), false);
                line(start.subtract(offset), start.subtract(contact), false);
            } else line(start.add(offset), start.subtract(offset), false);
            line(end.add(offset), end.subtract(offset), false);
            return;
        }
        // LOL-style sleek pointed arrowhead tip (ZERO blunt flat rectangular cap at the far end!)
        double arrowLength = Math.min(distance * .32, Math.clamp(halfWidth * 1.75, .65, 1.65));
        Vec3 shoulders = end.subtract(direction.scale(arrowLength));
        Vec3 offset = side.scale(halfWidth);
        Vec3 wingOffset = side.scale(halfWidth * 1.18);
        // Tapered translucent shaft from start -> shoulders
        strip(start, shoulders, side, halfWidth);
        line(start.add(offset), shoulders.add(offset), false);
        line(start.subtract(offset), shoulders.subtract(offset), false);
        // Sleek LOL chevron flare + pointed tip at end!
        Vec3 leftWing = shoulders.add(wingOffset), rightWing = shoulders.subtract(wingOffset);
        Vec3 sLeft = surface(shoulders.add(offset)), sRight = surface(shoulders.subtract(offset));
        Vec3 wLeft = surface(leftWing), wRight = surface(rightWing), tip = surface(end);
        area(wLeft, wRight, tip, tip, argb(CYAN, 78), argb(RETICLE, 224));
        outline(sLeft, wLeft);
        outline(sRight, wRight);
        outline(wLeft, tip);
        outline(wRight, tip);
        // Inner glowing center directional chevrons inside the shaft
        if (distance > 1.8) {
            Vec3 c1 = end.subtract(direction.scale(arrowLength * 1.65));
            Vec3 c2 = end.subtract(direction.scale(arrowLength * .82));
            Vec3 inner = side.scale(halfWidth * .55);
            stroke(surface(c1.add(inner)), surface(c2), .030, argb(RETICLE, 165));
            stroke(surface(c1.subtract(inner)), surface(c2), .030, argb(RETICLE, 165));
        }
    }

    private void strip(Vec3 start, Vec3 end, Vec3 unitSide, double halfWidth) {
        strip(start, end, unitSide, halfWidth, false);
    }

    private void strip(Vec3 start, Vec3 end, Vec3 unitSide, double halfWidth, boolean rails) {
        Vec3 offset = unitSide.scale(halfWidth);
        int steps = Math.clamp((int) Math.ceil(start.distanceTo(end) / (rails ? .85 : 1.05)), 1, rails ? 48 : 30);
        Vec3 a = surface(start.add(offset)), b = surface(start.subtract(offset));
        for (int i = 1; i <= steps; i++) {
            Vec3 sample = i == steps ? end : start.lerp(end, (double) i / steps);
            Vec3 c = surface(sample.subtract(offset)), d = surface(sample.add(offset));
            area(a, b, c, d, argb(CYAN, 27 + 30 * (i - 1) / steps), argb(CYAN, 27 + 30 * i / steps));
            if (rails) {
                outline(a, d);
                outline(b, c);
            }
            a = d;
            b = c;
        }
    }

    void line(Vec3 from, Vec3 to, boolean arrow) {
        Vec3 delta = to.subtract(from);
        double distance = delta.horizontalDistance();
        if (delta.lengthSqr() < .0004) return;
        int samples = Math.clamp((int) Math.ceil(distance / .85), 1, 48);
        Vec3 previous = surface(from);
        for (int i = 1; i <= samples; i++) {
            Vec3 current = surface(i == samples ? to : from.lerp(to, (double) i / samples));
            outline(previous, current);
            previous = current;
        }
        if (arrow && distance > .45) {
            Vec3 heading = delta.multiply(1, 0, 1).normalize();
            Vec3 neck = to.subtract(heading.scale(Math.min(.68, distance * .25)));
            Vec3 wing = side(heading).scale(.28);
            outline(surface(neck.add(wing)), previous);
            outline(surface(neck.subtract(wing)), previous);
        }
    }

    void mobility(Vec3 destination, double radius, boolean available) {
        ring(destination, radius, 0, 24, available ? CYAN : 0xfebc85, available ? 223 : 161, 0, .049, 1);
    }

    /** U-turn return arc + reverse chevron inside the tip of returning boomerang skillshots (e.g. Skeleton Q {@code shaft}). */
    void boomerangReturnTip(Vec3 end, double halfWidth, Vec3 direction) {
        Vec3 side = side(direction);
        double turnR = Math.clamp(halfWidth * 0.62, 0.28, 0.62);
        Vec3 turnCenter = end.subtract(direction.scale(turnR + 0.36));
        double heading = Math.atan2(direction.x, direction.z);
        Vec3 prev = null;
        for (int i = 0; i <= 10; i++) {
            double ang = heading - Math.PI * 0.5 + Math.PI * i / 10.0;
            Vec3 pt = surface(at(turnCenter, turnR, ang));
            if (prev != null) stroke(prev, pt, 0.044, argb(RETICLE, 215));
            prev = pt;
        }
        // Return leg + reverse chevron pointing back toward caster!
        Vec3 retStart = turnCenter.subtract(side.scale(turnR));
        Vec3 retEnd = retStart.subtract(direction.scale(1.15));
        stroke(surface(retStart), surface(retEnd), 0.044, argb(RETICLE, 215));
        Vec3 chevBase = retEnd.add(direction.scale(0.38));
        stroke(surface(chevBase.add(side.scale(0.24))), surface(retEnd), 0.044, argb(RETICLE, 232));
        stroke(surface(chevBase.subtract(side.scale(0.24))), surface(retEnd), 0.044, argb(RETICLE, 232));
    }

    /** Flat-capped rectangular wave lane with internal forward surge chevrons (e.g. Zombie R {@code carrion} 6.5m x 1.6m). */
    void rectWaveLane(Vec3 start, Vec3 end, double halfWidth, Vec3 direction) {
        double distance = end.subtract(start).horizontalDistance();
        if (distance < 0.05) return;
        Vec3 side = side(direction);
        channel(start, end, halfWidth, direction, false);
        for (int i = 1; i <= 3; i++) {
            double frac = i * 0.25;
            Vec3 mid = start.lerp(end, frac);
            Vec3 back = mid.subtract(direction.scale(Math.min(0.45, distance * 0.08)));
            Vec3 inner = side.scale(halfWidth * 0.72);
            stroke(surface(back.add(inner)), surface(mid), 0.036, argb(RETICLE, 185));
            stroke(surface(back.subtract(inner)), surface(mid), 0.036, argb(RETICLE, 185));
        }
    }

    /** Jhin-style long-range artillery sector reticle with range-calibration arcs and central aiming spine (Pillager R {@code curtain_salvo}). */
    void artillerySector(Vec3 center, Vec3 direction, double radius, double halfAngle) {
        cone(center, direction, radius, halfAngle);
        double heading = Math.atan2(direction.x, direction.z);
        for (double frac : new double[]{0.50, 0.75}) {
            double r = radius * frac;
            Vec3 prev = null;
            for (int i = 0; i <= 16; i++) {
                double ang = heading - halfAngle + 2.0 * halfAngle * i / 16.0;
                Vec3 pt = surface(at(center, r, ang));
                if (prev != null && (i % 2 == 1)) stroke(prev, pt, 0.032, argb(RETICLE, 155));
                prev = pt;
            }
        }
        line(center.add(direction.scale(1.2)), center.add(direction.scale(radius)), true);
    }

    private void outline(Vec3 a, Vec3 b) { stroke(a, b, EDGE_WIDTH, argb(CYAN, 224)); }

    private void stroke(Vec3 a, Vec3 b, double width, int color) {
        if (a == null || b == null) return;
        Vec3 direction = b.subtract(a);
        if (direction.lengthSqr() < .000004) return;
        Vec3 flat = direction.multiply(1, 0, 1).normalize();
        Vec3 offset = flat.lengthSqr() < .001 ? new Vec3(width, 0, 0) : side(flat).scale(width / 2);
        area(a.add(offset), a.subtract(offset), b.subtract(offset), b.add(offset), color, color);
    }

    private void area(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int startColor, int endColor) {
        if (a == null || b == null || c == null || d == null || quads.size() >= MAX_QUADS) return;
        if (project) {
            double top = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
            double bottom = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
            if (top - bottom >= TERRAIN_STEP) return;
        }
        quads.add(new Quad(a, b, c, d, startColor, endColor));
    }

    private static Vec3 at(Vec3 center, double radius, double angle) {
        return radius == 0 ? center : center.add(Math.sin(angle) * radius, 0, Math.cos(angle) * radius);
    }

    private static Vec3 side(Vec3 forward) { return new Vec3(-forward.z, 0, forward.x); }
    private static int argb(int rgb, int alpha) { return alpha << 24 | rgb; }

    private Vec3 surface(Vec3 point) {
        if (!project) return point;
        Vec3 floor;
        if (heights.containsKey(point)) floor = heights.get(point);
        else {
            if (heights.size() >= (basic ? MAX_BASIC_SAMPLES : MAX_SKILL_SAMPLES)
                    || !level.hasChunkAt(BlockPos.containing(point))) return null;
            boolean layerBound = basic && ClientArenaGeometry.actor(player) != null;
            double above = layerBound ? ArenaGeometryPackets.LAYER_TOLERANCE + .01 : basic ? 2.5 : 1.25;
            double below = layerBound ? ArenaGeometryPackets.LAYER_TOLERANCE + .01 : basic ? 3.5 : 8;
            double verticalTolerance = layerBound ? ArenaGeometryPackets.LAYER_TOLERANCE : 2.5;
            var hit = level.clip(new ClipContext(point.add(0, above, 0), point.add(0, -below, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            floor = hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP
                    || basic && Math.abs(hit.getLocation().y - point.y) > verticalTolerance
                    ? null : hit.getLocation().add(0, .042, 0);
            heights.put(point, floor);
        }
        if (floor == null || sightOrigin == null) return floor;
        if (!visibility.containsKey(floor)) {
            if (sightChecks >= (basic ? MAX_BASIC_SAMPLES : MAX_SKILL_SAMPLES)) return null;
            sightChecks++;
            visibility.put(floor, level.clip(new ClipContext(sightOrigin, floor.add(0, .17, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS);
        }
        return visibility.get(floor) ? floor : null;
    }
}
