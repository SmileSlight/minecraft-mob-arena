package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientTerrain;
import net.minecraft.world.phys.Vec3;
import java.util.Arrays;

/** Drape one continuous web over the authoritative support tiles, including slabs and holes. */
final class CaveWebSurface {
    private final int x0, z0, side;
    private final double[] heights;
    private final double centerX, centerZ, rightX, rightZ;
    private final Vec3[] first = new Vec3[10], second = new Vec3[10];

    CaveWebSurface(ClientTerrain.Sample terrain) {
        double radius = terrain.radius();
        centerX = terrain.origin().x;
        centerZ = terrain.origin().z;
        x0 = (int)Math.floor(centerX - radius) - 1;
        z0 = (int)Math.floor(centerZ - radius) - 1;
        side = (int)Math.ceil(radius * 2) + 4;
        heights = new double[side * side];
        Arrays.fill(heights, Double.NaN);
        for (Vec3 cell : terrain.cells()) {
            int x = (int)Math.floor(cell.x) - x0, z = (int)Math.floor(cell.z) - z0;
            if (x >= 0 && z >= 0 && x < side && z < side) heights[z * side + x] = cell.y;
        }
        // A cast has one stable orientation throughout its advance, even over a chunk boundary.
        double yaw = Math.atan2(terrain.direction().x, terrain.direction().z) + Math.floorMod(terrain.serial(), 17) * .19;
        rightX = Math.cos(yaw) * radius;
        rightZ = -Math.sin(yaw) * radius;
    }

    Vec3 framePoint(Vec3 p) {
        return new Vec3(centerX + p.x * rightX - p.z * rightZ, p.y, centerZ + p.x * rightZ + p.z * rightX);
    }

    void draw(GpuSkillFx.Geometry out, int stop, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material) {
        int left = Math.max(x0, (int)Math.floor(Math.min(Math.min(a.x, b.x), Math.min(c.x, d.x))));
        int right = Math.min(x0 + side - 1, (int)Math.floor(Math.max(Math.max(a.x, b.x), Math.max(c.x, d.x))));
        int near = Math.max(z0, (int)Math.floor(Math.min(Math.min(a.z, b.z), Math.min(c.z, d.z))));
        int far = Math.min(z0 + side - 1, (int)Math.floor(Math.max(Math.max(a.z, b.z), Math.max(c.z, d.z))));
        if (left > right || near > far) return;
        double height = heights[(near - z0) * side + left - x0];
        boolean flat = true;
        for (int z = near; z <= far && flat; z++) for (int x = left; x <= right; x++) {
            if (Double.compare(height, heights[(z - z0) * side + x - x0]) != 0) { flat = false; break; }
        }
        if (flat) {
            if (Double.isFinite(height)) out.surface(a.add(0,height,0), b.add(0,height,0), c.add(0,height,0), d.add(0,height,0), color, material);
            return;
        }
        // Clip only faces that actually cross a hole, height step or the leading edge.
        for (int z = near; z <= far && out.quads.size() < stop; z++) for (int x = left; x <= right && out.quads.size() < stop; x++) {
            height = heights[(z - z0) * side + x - x0];
            if (!Double.isFinite(height)) continue;
            first[0] = a; first[1] = b; first[2] = c; first[3] = d;
            int count = clip(first, second, 4, true, x, 1);
            count = clip(second, first, count, true, x + 1, -1);
            count = clip(first, second, count, false, z, 1);
            count = clip(second, first, count, false, z + 1, -1);
            if (count < 3) continue;
            for (int i = 0; i < count; i++) first[i] = first[i].add(0, height, 0);
            for (int i = 1; i + 1 < count && out.quads.size() < stop; i += 2) {
                out.surface(first[0], first[i], first[i+1], first[Math.min(i+2, count-1)], color, material);
            }
        }
    }

    private static int clip(Vec3[] in, Vec3[] out, int count, boolean xAxis, int edge, int sign) {
        if (count == 0) return 0;
        int written = 0;
        Vec3 p = in[count-1];
        double before = sign * ((xAxis ? p.x : p.z) - edge);
        for (int i = 0; i < count; i++) {
            Vec3 q = in[i];
            double after = sign * ((xAxis ? q.x : q.z) - edge);
            if (before < 0 && after > 0 || before > 0 && after < 0) out[written++] = p.lerp(q, before / (before-after));
            if (after >= 0) out[written++] = q;
            p = q;
            before = after;
        }
        return written;
    }

    /**
     * World-space creeping orb-weaver toxic spiderweb for Cave Spider 4 (mine):
     * - True recognizable spiderweb geometry: world-anchored multi-hub orb-webs with crisp radiating
     *   spokes and inward-scalloped catenary concentric silk rings (NEVER a jagged square grid!).
     * - Pale ghostly silk-white threads on a subtle dark shadow sheen so the web pops clearly on grass,
     *   laced with dark toxic-green & bright venom-green scalloped borders and poison dew beads.
     * - World-anchored coordinates: leading front spokes & silk rings weave/grow outward while trailing
     *   rear silk strands fray and dissolve smoothly as the web advances!
     */
    static void drawCreepingWeb(GpuSkillFx.Geometry out, ClientTerrain.Sample terrain) {
        if (terrain.cells().isEmpty() || out.quads.size() >= out.limit) return;
        double radius = Math.max(1.5, terrain.radius());
        Vec3 center = terrain.origin();
        Vec3 dir = terrain.direction().multiply(1, 0, 1);
        dir = dir.lengthSqr() > 1e-6 ? dir.normalize() : new Vec3(0, 0, 1);
        double globalFade = Math.min(1.0, terrain.remaining() / 8.0);
        double baseY = terrain.cells().getFirst().y;

        // Build cell height lookup so every silk strand hugs actual terrain elevation cleanly
        java.util.HashMap<Long, Double> heightByCell = new java.util.HashMap<>(terrain.cells().size() * 2);
        for (Vec3 cell : terrain.cells()) {
            long k = ((long) (int) Math.floor(cell.x) << 32) | ((int) Math.floor(cell.z) & 0xffffffffL);
            heightByCell.put(k, cell.y);
        }

        // Authentic spiderweb palette: pale ghostly silver-white silk + dark toxic-green & bright neon-venom borders!
        int silkWhite = 0xE6F4E8;
        int silkPale  = 0xB8D4BE;
        int darkVenom = 0x0A3B14;
        int midVenom  = 0x157226;
        int rimVenom  = 0x45FF64;
        int dewPurple = 0x7A28C4;

        // 1. Subtle dark-emerald shadow backing sheen under the web so pale white silk pops crisply on green grass!
        int shadowCol = HeroVfxPrimitives.tint(0x051809, globalFade * 0.42);
        int bgSegs = 28;
        double bgY = baseY + 0.018;
        for (int i = 0; i < bgSegs && out.quads.size() < out.limit; i++) {
            double a0 = i * (Math.PI * 2.0 / bgSegs);
            double a1 = (i + 1) * (Math.PI * 2.0 / bgSegs);
            Vec3 mDir = new Vec3(Math.cos((a0 + a1) * 0.5), 0, Math.sin((a0 + a1) * 0.5));
            double along = mDir.x * dir.x + mDir.z * dir.z;
            double segFade = globalFade * Math.clamp((along + 1.05) / 0.65, 0.0, 1.0);
            if (segFade < 0.04) continue;
            int cCol = HeroVfxPrimitives.tint(0x051809, segFade * 0.42);
            Vec3 pC = new Vec3(center.x, bgY, center.z);
            Vec3 p0 = new Vec3(center.x + Math.cos(a0) * radius * 0.96, bgY, center.z + Math.sin(a0) * radius * 0.96);
            Vec3 p1 = new Vec3(center.x + Math.cos(a1) * radius * 0.96, bgY, center.z + Math.sin(a1) * radius * 0.96);
            out.surface(pC, p0, p1, pC, cCol, 0);
        }

        // 2. World-space anchored staggered multi-hub orb-webs (stationary in world XZ -> front grows, rear dissolves!)
        double spacing = 4.2;
        int gxMin = (int) Math.floor((center.x - radius - 2.6) / spacing);
        int gxMax = (int) Math.ceil((center.x + radius + 2.6) / spacing);
        int gzMin = (int) Math.floor((center.z - radius - 2.6) / spacing);
        int gzMax = (int) Math.ceil((center.z + radius + 2.6) / spacing);
        double[] ringFracs = {0.20, 0.39, 0.59, 0.79, 0.98};

        for (int gz = gzMin; gz <= gzMax && out.quads.size() < out.limit; gz++) {
            for (int gx = gxMin; gx <= gxMax && out.quads.size() < out.limit; gx++) {
                int h = Math.floorMod(gx * 73856093 ^ gz * 19349663, 4096);
                double hx = (gx + ((gz & 1) != 0 ? 0.5 : 0.0)) * spacing + ((h & 63) / 63.0 - 0.5) * 1.15;
                double hz = gz * spacing + (((h >> 6) & 63) / 63.0 - 0.5) * 1.15;
                double hubDist = Math.hypot(hx - center.x, hz - center.z);
                double webR = 2.55 + ((h % 17) / 17.0) * 0.55;
                if (hubDist > radius + webR * 0.75) continue;

                int spokes = 10 + (h % 3) * 2; // 10, 12, or 14 spokes per orb-web
                double rotOff = (h % 31) * 0.21;
                double[] sx = new double[spokes];
                double[] sz = new double[spokes];
                for (int s = 0; s < spokes; s++) {
                    double ang = rotOff + s * (Math.PI * 2.0 / spokes) + (((h + s * 13) % 11) - 5) * 0.015;
                    sx[s] = Math.cos(ang);
                    sz[s] = Math.sin(ang);
                }

                // A. Draw radiating silk spokes clipped smoothly to the creeping advancing circle!
                for (int s = 0; s < spokes && out.quads.size() < out.limit; s++) {
                    for (int seg = 0; seg < 4 && out.quads.size() < out.limit; seg++) {
                        double r0 = webR * (seg / 4.0);
                        double r1 = webR * ((seg + 1) / 4.0);
                        double x0p = hx + sx[s] * r0, z0p = hz + sz[s] * r0;
                        double x1p = hx + sx[s] * r1, z1p = hz + sz[s] * r1;
                        double w0 = webPointAlpha(x0p, z0p, center, dir, radius, globalFade);
                        double w1 = webPointAlpha(x1p, z1p, center, dir, radius, globalFade);
                        double wa = Math.max(w0, w1);
                        if (wa < 0.04) continue;
                        // At leading creeping edge, front spoke tip visibly stretches out from inner node!
                        double grow = Math.clamp(Math.min(w0, w1) / Math.max(0.05, wa), 0.25, 1.0);
                        double y0 = sampleHeight(heightByCell, x0p, z0p, baseY) + 0.036;
                        double y1 = sampleHeight(heightByCell, x1p, z1p, baseY) + 0.036;
                        Vec3 pA = new Vec3(x0p, y0, z0p);
                        Vec3 pB = new Vec3(x1p, y1, z1p);
                        if (w1 < w0) pB = pA.lerp(pB, grow);
                        else if (w0 < w1) pA = pB.lerp(pA, grow);
                        boolean outer = Math.hypot((x0p + x1p) * 0.5 - center.x, (z0p + z1p) * 0.5 - center.z) > radius * 0.74;
                        // Subtle dark-green venom under-strand + crisp ghostly silk-white spider thread on top!
                        out.line(pA, pB, outer ? 0.046 : 0.032, HeroVfxPrimitives.tint(darkVenom, wa * 0.85));
                        out.line(pA.add(0, 0.008, 0), pB.add(0, 0.008, 0), outer ? 0.022 : 0.020,
                                HeroVfxPrimitives.tint(outer ? rimVenom : silkWhite, wa * 0.94));
                    }
                }

                // B. Draw scalloped catenary concentric silk rings (inward dip between spokes = unmistakable spiderweb!)
                for (int ri = 0; ri < ringFracs.length && out.quads.size() < out.limit; ri++) {
                    double rr = webR * ringFracs[ri];
                    double sag = 0.855; // Inward catenary scallop factor between adjacent spokes!
                    for (int s = 0; s < spokes && out.quads.size() < out.limit; s++) {
                        int sNext = (s + 1) % spokes;
                        double ax = hx + sx[s] * rr, az = hz + sz[s] * rr;
                        double bx = hx + sx[sNext] * rr, bz = hz + sz[sNext] * rr;
                        double mx = hx + (sx[s] + sx[sNext]) * 0.5 * rr * sag;
                        double mz = hz + (sz[s] + sz[sNext]) * 0.5 * rr * sag;
                        double wa = webPointAlpha(mx, mz, center, dir, radius, globalFade);
                        if (wa < 0.05) continue;
                        double yA = sampleHeight(heightByCell, ax, az, baseY) + 0.040;
                        double yM = sampleHeight(heightByCell, mx, mz, baseY) + 0.040;
                        double yB = sampleHeight(heightByCell, bx, bz, baseY) + 0.040;
                        Vec3 pA = new Vec3(ax, yA, az);
                        Vec3 pM = new Vec3(mx, yM, mz);
                        Vec3 pB = new Vec3(bx, yB, bz);
                        double distM = Math.hypot(mx - center.x, mz - center.z);
                        boolean outerRim = distM > radius * 0.72;
                        int threadCol = outerRim ? midVenom : (ri % 2 == 0 ? silkWhite : silkPale);
                        double wSilk = outerRim ? 0.026 : 0.019;
                        out.line(pA, pM, wSilk, HeroVfxPrimitives.tint(threadCol, wa * 0.92));
                        out.line(pM, pB, wSilk, HeroVfxPrimitives.tint(threadCol, wa * 0.92));
                        if (outerRim) {
                            out.line(pA.add(0, 0.008, 0), pM.add(0, 0.008, 0), 0.012, HeroVfxPrimitives.tint(rimVenom, wa * 0.88));
                            out.line(pM.add(0, 0.008, 0), pB.add(0, 0.008, 0), 0.012, HeroVfxPrimitives.tint(rimVenom, wa * 0.88));
                        }
                        // Tiny glistening green/purple venom dew beads at select silk knots
                        if (ri == 2 && (s % 3 == 0) && wa > 0.35 && out.quads.size() < out.limit) {
                            HeroVfxPrimitives.crystal(out, pA.add(0, 0.04, 0), 0.055, 0.075,
                                    (s % 6 == 0) ? dewPurple : rimVenom, wa * 0.85, 2);
                        }
                    }
                }
            }
        }

        // 3. Thick toxic dark-green & bright venom-green scalloped spiderweb outer perimeter border!
        int rimSegs = 24;
        for (int i = 0; i < rimSegs && out.quads.size() < out.limit; i++) {
            double a0 = i * (Math.PI * 2.0 / rimSegs);
            double a1 = (i + 1) * (Math.PI * 2.0 / rimSegs);
            double aMid = (a0 + a1) * 0.5;
            double x0p = center.x + Math.cos(a0) * radius;
            double z0p = center.z + Math.sin(a0) * radius;
            double x1p = center.x + Math.cos(a1) * radius;
            double z1p = center.z + Math.sin(a1) * radius;
            // Inward-scalloped cobweb outer edge (classic spiderweb silhouette, NOT a stiff plain circle!)
            double xm = center.x + Math.cos(aMid) * (radius * 0.925);
            double zm = center.z + Math.sin(aMid) * (radius * 0.925);
            double along = Math.cos(aMid) * dir.x + Math.sin(aMid) * dir.z;
            double rimAlpha = globalFade * Math.clamp((along + 1.05) / 0.58, 0.0, 1.0);
            if (rimAlpha < 0.05) continue;
            Vec3 p0 = new Vec3(x0p, sampleHeight(heightByCell, x0p, z0p, baseY) + 0.044, z0p);
            Vec3 pM = new Vec3(xm, sampleHeight(heightByCell, xm, zm, baseY) + 0.044, zm);
            Vec3 p1 = new Vec3(x1p, sampleHeight(heightByCell, x1p, z1p, baseY) + 0.044, z1p);
            out.line(p0, pM, 0.11, HeroVfxPrimitives.tint(darkVenom, rimAlpha * 0.95));
            out.line(pM, p1, 0.11, HeroVfxPrimitives.tint(darkVenom, rimAlpha * 0.95));
            out.line(p0.add(0, 0.012, 0), pM.add(0, 0.012, 0), 0.042, HeroVfxPrimitives.tint(rimVenom, rimAlpha * 0.94));
            out.line(pM.add(0, 0.012, 0), p1.add(0, 0.012, 0), 0.042, HeroVfxPrimitives.tint(rimVenom, rimAlpha * 0.94));
        }

        // 4. Continuously spawning, scurrying, and dissolving miniature 8-legged cave spiderlings strictly inside the web!
        float ageSec = (float) (terrain.age() * 0.05);
        int spiderCount = 10;
        double groundY = baseY + 0.025;
        double baseYaw = Math.atan2(dir.z, dir.x);
        for (int i = 0; i < spiderCount && out.quads.size() < out.limit; i++) {
            float seed = ((i * 37 + (int) (terrain.serial() & 255)) % 97) / 97.0f;
            float cycle = (ageSec * (0.55f + seed * 0.30f) + seed * 4.3f) % 1.0f;
            float lifeAlpha = (float) globalFade * Math.min(1f, cycle / 0.16f) * Math.min(1f, (1f - cycle) / 0.24f);
            if (lifeAlpha < 0.04f) continue;

            double spawnAng = (i * 2.399963 + terrain.serial() * 0.31) % (Math.PI * 2.0);
            double spawnR = radius * (0.18 + 0.52 * Math.sqrt(((i + 0.5) / spiderCount)));
            double sx = center.x + Math.cos(spawnAng) * spawnR;
            double sz = center.z + Math.sin(spawnAng) * spawnR;
            float crawlYaw = (float) (baseYaw + (seed - 0.5f) * 2.6f + Math.sin(cycle * Math.PI * 2.0 + i) * 0.65);
            double stepDist = (cycle - 0.35) * Math.min(1.6, radius * 0.32);
            double x = sx + Math.cos(crawlYaw) * stepDist;
            double z = sz + Math.sin(crawlYaw) * stepDist;
            double ddx = x - center.x, ddz = z - center.z;
            double d2 = ddx * ddx + ddz * ddz;
            double maxR = radius * 0.86;
            if (d2 > maxR * maxR) {
                double scale = maxR / Math.sqrt(d2);
                x = center.x + ddx * scale;
                z = center.z + ddz * scale;
            }
            SkillEnvironmentFx.drawMiniSpider(out, x, groundY, z, crawlYaw, ageSec + seed * 3f, lifeAlpha, 0x0A3512, 0x45FF64);
        }
    }

    /** Computes creeping front-growth & rear-dissolve alpha for any world XZ point inside the advancing web disc. */
    private static double webPointAlpha(double x, double z, Vec3 center, Vec3 dir, double radius, double globalFade) {
        double dx = x - center.x, dz = z - center.z;
        double dist = Math.hypot(dx, dz);
        if (dist > radius * 1.02) return 0.0;
        double edgeFade = Math.clamp((radius * 1.02 - dist) / 0.55, 0.0, 1.0);
        double along = (dx * dir.x + dz * dir.z) / radius; // -1 (rear) .. +1 (front)
        double frontCreep = Math.clamp((1.02 - along) / 0.34, 0.0, 1.0);
        double rearDissolve = Math.clamp((along + 1.02) / 0.58, 0.0, 1.0);
        return globalFade * edgeFade * Math.min(frontCreep, rearDissolve * rearDissolve);
    }

    private static double sampleHeight(java.util.HashMap<Long, Double> map, double x, double z, double fallback) {
        long k = ((long) (int) Math.floor(x) << 32) | ((int) Math.floor(z) & 0xffffffffL);
        Double y = map.get(k);
        return y != null ? y : fallback;
    }
}
