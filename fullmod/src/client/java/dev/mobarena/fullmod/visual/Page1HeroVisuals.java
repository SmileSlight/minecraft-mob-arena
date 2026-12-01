package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Bee-R-caliber world-scale procedural 3D VFX for Roster Page 1 (Bee Q/W/E through Ender Dragon). */
final class Page1HeroVisuals {
    private Page1HeroVisuals() {}

    /** Ambient hero body VFX: Blaze furnace embers & Mutant Zombie Frenzy 0/1/2 exclusive body-mounted auras! */
    static void drawAmbient(GpuSkillFx.Geometry g, net.minecraft.client.multiplayer.ClientLevel world,
                            double ageTicks, float partial) {
        if (world == null || g.quads.size() >= g.limit) return;
        var client = net.minecraft.client.Minecraft.getInstance();
        for (var entry : dev.mobarena.fullmod.client.HeroAppearance.all().entrySet()) {
            String hero = entry.getValue();
            if (!hero.equals("blaze") && !hero.equals("mutant_zombie")
                    && !hero.equals("drowned") && !hero.equals("zombified_piglin")) continue;
            Entity entity = world.getEntity(entry.getKey());
            if (!(entity instanceof net.minecraft.world.entity.LivingEntity living) || !living.isAlive()
                    || living.isSpectator() || living.isInvisible()
                    || !dev.mobarena.fullmod.client.CombatVisibility.entity(client, living)) continue;
            Vec3 pos = living.getPosition(partial);
            if (pos.distanceToSqr(g.eye) > 48 * 48 || g.quads.size() >= g.limit) continue;
            if (hero.equals("drowned")) {
                if (living.isInWater() || SkeletonVisuals.hasStatus(living.getId(), "drowned_tide_haste_v6")
                        || SkeletonVisuals.hasStatus(living.getId(), "haste")) {
                    shockRing(g, pos.add(0, 0.08, 0), 0.72, 0.10, 0xE6FFFF, 0x1CE8FF, 0.68, 16);
                    double bLift = ((ageTicks * 0.07 + (living.getId() & 3) * 0.25) % 1.0) * 1.15 + 0.15;
                    crystal(g, pos.add(Math.cos(ageTicks * 0.2) * 0.32, bLift, Math.sin(ageTicks * 0.2) * 0.32),
                            0.07, 0.09, 0x58FFB2, 0.78, 2);
                }
                continue;
            }
            if (hero.equals("zombified_piglin")) {
                if (living.getDeltaMovement().horizontalDistanceSqr() > 0.004 && SkeletonVisuals.hasStatus(living.getId(), "haste")) {
                    Vec3 v = living.getDeltaMovement().multiply(1, 0, 1);
                    Vec3 back = v.lengthSqr() > 1.0e-5 ? v.normalize().scale(-1.0) : new Vec3(0, 0, -1);
                    Vec3 lat = rightOf(back);
                    for (int s : new int[]{-1, 1}) {
                        Vec3 p0 = pos.add(lat.scale(s * 0.34)).add(0, 0.72 + (s > 0 ? 0.18 : 0.0), 0);
                        g.line(p0, p0.add(back.scale(0.95)), 0.048, tint(s > 0 ? 0xF5B82E : 0xE83238, 0.76));
                    }
                }
                continue;
            }
            if (hero.equals("blaze")) {
                boolean moving = living.getDeltaMovement().horizontalDistanceSqr() > 0.0025;
                double pulse = .78 + .22 * Math.sin(ageTicks * .22);
                crystal(g, pos.add(0, 1.02, 0), .24 * pulse, .34 * pulse, 0xFF6A14, .48, 2);
                crystal(g, pos.add(0, 1.02, 0), .13 * pulse, .19 * pulse, 0xFFF2B2, .72, 2);
                int sparks = moving ? 6 : 4;
                for (int i = 0; i < sparks && g.quads.size() < g.limit; i++) {
                    double ang = ageTicks * (moving ? .26 : .15) + i * Math.PI * 2 / sparks;
                    double rad = .52 + .18 * Math.sin(ageTicks * .18 + i * 1.7);
                    double lift = .35 + ((ageTicks * .06 + i * .27) % 1.0) * 1.35;
                    Vec3 sp = pos.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                    crystal(g, sp, .065, .095, (i % 2 == 0) ? 0xFFD84A : 0xFF5A12, .85, 2);
                }
                if (moving && g.quads.size() < g.limit) {
                    shockRing(g, pos.add(0, .18, 0), .78, .12, 0xFFD84A, 0xFF5A12, .52, 16);
                }
            } else {
                // Mutant Zombie 巨躯狂化 (Frenzy) Tier 0, Tier 1, Tier 2 exclusive body-attached VFX!
                int frenzy = dev.mobarena.fullmod.client.ClientStatusCounts.count(living.getId(), "mutant_zombie_frenzy_v6");
                drawMutantFrenzyBody(g, pos, ageTicks, frenzy);
            }
        }
    }

    /** Exclusive body-mounted VFX for Mutant Zombie 巨躯狂化 0 / 1 / 2 stacks! */
    private static void drawMutantFrenzyBody(GpuSkillFx.Geometry g, Vec3 pos, double age, int frenzy) {
        if (frenzy <= 0) {
            // Tier 0 (0层 · 蛰伏腐气): Subtle dark-olive spore wisps drifting lazily off Mutant Zombie's broad shoulders
            for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
                double ang = age * 0.08 + i * (Math.PI * 2.0 / 3.0);
                double rad = 0.72 + 0.14 * Math.sin(age * 0.11 + i * 2.1);
                double lift = 0.55 + ((age * 0.028 + i * 0.33) % 1.0) * 1.45;
                Vec3 sp = pos.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                crystal(g, sp, 0.075, 0.095, 0x5E7836, 0.58, 0);
            }
            shockRing(g, pos.add(0, 0.07, 0), 0.88, 0.07, 0x6B8242, 0x2F3B1E, 0.36, 18);
        } else if (frenzy == 1) {
            // Tier 1 (1层 · 血脉涌动): Rising olive-lime & crimson-vein rage helix wrapping torso + glowing shoulder flares!
            double pulse = 0.85 + 0.15 * Math.sin(age * 0.24);
            shockRing(g, pos.add(0, 0.09, 0), 1.08 * pulse, 0.13, 0xA8E84A, 0x9E2A2A, 0.74, 22);
            for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                double ang = age * 0.18 + i * (Math.PI / 3.0);
                double rad = 0.84 + 0.12 * Math.sin(age * 0.22 + i);
                double lift = 0.35 + ((age * 0.055 + i * 0.167) % 1.0) * 1.95;
                Vec3 sp = pos.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                crystal(g, sp, 0.095, 0.14, (i % 2 == 0) ? 0xA2F048 : 0xD63B3B, 0.86, 2);
            }
            // Twin rising blood-olive fury streams flanking Mutant Zombie's shoulders
            for (int s : new int[]{-1, 1}) {
                double a0 = age * 0.16 + (s > 0 ? 0 : Math.PI);
                Vec3 p0 = pos.add(Math.cos(a0) * 0.78, 0.65, Math.sin(a0) * 0.78);
                Vec3 p1 = pos.add(Math.cos(a0 + 0.85) * 0.88, 2.05, Math.sin(a0 + 0.85) * 0.88);
                g.line(p0, p1, 0.065, tint(s > 0 ? 0x9CE846 : 0xD43B3B, 0.78));
            }
        } else {
            // Tier 2 (2层 · 满层狂暴巨躯): Blazing crimson-gold & toxic-neon berserk flames, crackling shoulder arcs & pulsing shock rings!
            double pulse = 0.88 + 0.12 * Math.sin(age * 0.36);
            shockRing(g, pos.add(0, 0.10, 0), 1.32 * pulse, 0.18, 0xFFD44A, 0xE62E2E, 0.90, 26);
            shockRing(g, pos.add(0, 0.14, 0), 0.92 + 0.35 * ((age * 0.08) % 1.0), 0.10, 0x9EFF4A, 0xFF3E30, 0.76, 22);
            // Blazing shoulder berserk flame plumes + orbiting fury crystals
            for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                double ang = age * 0.28 + i * (Math.PI / 4.0);
                double rad = 0.92 + 0.16 * Math.sin(age * 0.32 + i * 1.3);
                double lift = 0.40 + ((age * 0.085 + i * 0.125) % 1.0) * 2.25;
                Vec3 sp = pos.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                int col = (i % 3 == 0) ? 0xFF3828 : ((i % 3 == 1) ? 0xFFD84A : 0x8CFF48);
                crystal(g, sp, 0.125, 0.20, col, 0.94, 2);
            }
            // Crackling crimson-gold berserk lightning veins arching across Mutant Zombie's upper torso & shoulders!
            for (int s : new int[]{-1, 1}) {
                double ang = age * 0.22 + (s > 0 ? 0.0 : Math.PI);
                Vec3 sh = pos.add(Math.cos(ang) * 0.82, 1.85, Math.sin(ang) * 0.82);
                Vec3 hip = pos.add(Math.cos(ang + 1.1) * 0.92, 0.65, Math.sin(ang + 1.1) * 0.92);
                bolt(g, hip, sh, 4, 0.18, 0.048, s > 0 ? 0xFF3B28 : 0xA4FF48, 0xFFF2A8, 0.88, age * 0.7 + s);
            }
        }
    }

    static boolean handles(String hero, String skill) {
        if (hero.equals("bee") && skill.equals("sting")) return false;
        return switch (hero) {
            case "bee", "blaze", "cave_spider", "charged_creeper",
                 "creeper", "drowned", "elder_guardian", "ender_dragon" -> true;
            default -> false;
        };
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, float partial) {
        if (!handles(hero, skill) || alpha < 0.01 || g.quads.size() >= g.limit) return;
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
            drawImpact(g, hero, skill, at, heading, floor, age, flags, a);
            return;
        }
        switch (hero) {
            case "bee" -> drawBee(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "blaze" -> drawBlaze(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "cave_spider" -> drawCaveSpider(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "charged_creeper" -> drawChargedCreeper(g, skill, area, warning, floor, fwd, side, actor, age, progress, a);
            case "creeper" -> drawCreeper(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "drowned" -> drawDrowned(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "elder_guardian" -> drawElderGuardian(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "ender_dragon" -> drawEnderDragon(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
        }
    }

    private static void drawBee(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int gold = 0xFFD447, ivory = 0xFFF8DC, mint = 0x4DFF73, spine = 0x3A2612;
        switch (skill) {
            case "dust" -> { // 7.5-block 65° golden pollen wave + emerald healing sparkles
                double reach = ClientRoster.number(area, "length", 7.5);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 65) * 0.5);
                double ext = warning ? .20 + .35 * progress : .15 + .85 * easeOut(Math.min(1, age / 5.5));
                double fade = warning ? a * .75 : a;
                shockArc(g, floor.add(0, .35, 0), fwd, side, reach * ext, half, .42, ivory, gold, fade, 24);
                shockArc(g, floor.add(0, .28, 0), fwd, side, reach * Math.max(.1, ext - .16), half * .92, .22, mint, gold, fade * .85, 18);
                for (int i = 0; i < 7; i++) {
                    double frac = (i / 6.0) * 2 - 1;
                    Vec3 dir = sweep(fwd, side, frac * half * .92);
                    double dist = reach * (.28 + .68 * ext) * (.85 + .15 * Math.sin(i * 2.1));
                    Vec3 p = floor.add(dir.scale(dist)).add(0, .25 + .45 * Math.sin(age * .45 + i), 0);
                    crystal(g, p, .10, .14, (i % 2 == 0) ? gold : mint, fade, 2);
                }
            }
            case "wingbeat" -> { // Luminous twin golden fairy wing arcs + hex shield crest
                if (warning) {
                    shockRing(g, floor.add(0, .06, 0), 3.0 * (.35 + .65 * progress), .18, ivory, mint, a * .8, 24);
                    hexDome(g, floor, 0.95, 1.4, 4, age * .25, mint, gold, a * .85);
                    return;
                }
                for (int s : new int[]{-1, 1}) {
                    Vec3 wingBase = floor.add(0, .95, 0).add(side.scale(s * .28));
                    Vec3 wingTip = wingBase.add(side.scale(s * 1.35)).add(fwd.scale(-1.2)).add(0, .55, 0);
                    spear(g, wingBase, wingTip, 1.15, spine, gold, ivory, mint, a);
                    g.line(wingBase.add(fwd.scale(-.4)), wingBase.add(fwd.scale(-2.6)).add(side.scale(s * .65)),
                            .06, tint(gold, a * .88));
                }
                shockRing(g, floor.add(0, .06, 0), 0.7 + 2.3 * easeOut(Math.min(1, age / 6)), .24, ivory, mint, a * .9, 24);
                hexDome(g, floor, 0.95, 1.4, 4, age * .18, mint, gold, a * .9);
            }
            case "flower" -> { // Vibrant blooming floral meadow ring + rising emerald healing crosses
                double r = ClientRoster.number(area, "radius", 3.8);
                if (warning) {
                    shockRing(g, floor.add(0, .06, 0), r, .18, ivory, gold, a * .85, 28);
                    shockRing(g, floor.add(0, .08, 0), r * progress, .16, mint, gold, a * .9, 24);
                    return;
                }
                shockRing(g, floor.add(0, .06, 0), r, .22, ivory, gold, a * .92, 32);
                shockRing(g, floor.add(0, .08, 0), r * (.25 + .75 * ((age * .06) % 1.0)), .16, mint, gold, a * .75, 24);
                int[] petals = {0xFF4D6D, 0xFFD447, 0x56B4FF, 0x4DFF73};
                for (int i = 0; i < 10; i++) {
                    double ang = i * Math.PI * 2 / 10 + age * .04;
                    double rad = r * (.35 + .52 * ((i * 7) % 10) / 10.0);
                    double lift = .18 + .65 * ((age * .08 + i * .17) % 1.0);
                    Vec3 p = floor.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                    crystal(g, p, .11, .14, petals[i % petals.length], a * .92, 2);
                    if (i % 2 == 0) { // Green healing cross
                        g.line(p.add(-.14, .22, 0), p.add(.14, .22, 0), .028, tint(mint, a * .92));
                        g.line(p.add(0, .08, 0), p.add(0, .36, 0), .028, tint(mint, a * .92));
                    }
                }
            }
        }
    }

    private static void drawBlaze(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int fire = 0xFF5A12, gold = 0xFFD84A, white = 0xFFF7D6, spine = 0x26120A;
        switch (skill) {
            case "salvo" -> { // Blazing twin-helix fireballs & roaring flame stream along live-origin -> locked endpoint
                double len = ClientRoster.number(area, "length", 9);
                double wavePhase = (age % 7.0) / 7.0;
                double ext = warning ? .22 * progress : Math.min(1, .25 + wavePhase * .95);
                energyLane(g, floor, fwd, side, len, .75, .14, spine, fire, gold, a * .85);
                // Rolling twin-helix flame ribbons + blazing meteor fireballs along the line (NOT spears!)
                for (int h = -1; h <= 1; h += 2) {
                    Vec3 prev = floor.add(0, 1.05, 0);
                    for (int seg = 1; seg <= 9 && g.quads.size() < g.limit; seg++) {
                        double t = seg / 9.0;
                        double spiral = t * Math.PI * 3.5 - age * .85;
                        Vec3 next = floor.add(fwd.scale(len * t))
                                .add(side.scale(Math.cos(spiral) * .42 * h))
                                .add(0, .95 + Math.sin(spiral) * .28 * h, 0);
                        g.line(prev, next, .13 * (1 - .3 * t), tint(fire, a * .92));
                        g.line(prev, next, .055, tint(gold, a));
                        prev = next;
                    }
                }
                Vec3 orb = floor.add(fwd.scale(len * ext)).add(0, .98, 0);
                crystal(g, orb, .34, .34, white, a, 2);
                crystal(g, orb, .52, .52, fire, a * .68, 2);
            }
            case "updraft" -> { // Authentic pressurized billowing white-cyan steam clouds!
                double r = ClientRoster.number(area, "radius", 3);
                double wave = warning ? .30 * progress : easeOut(Math.min(1, age / 6.0));
                steamCloud(g, floor, r, wave, age, a);
            }
            case "stoke" -> { // Vivid orbiting blazing golden furnace rods + radiant amber hex barrier + flame rings
                hexDome(g, floor, 1.55, 2.25, 6, age * .22, fire, gold, a);
                shockRing(g, floor.add(0, .12, 0), 2.15, .34, white, gold, a * .96, 28);
                shockRing(g, floor.add(0, 1.05, 0), 1.65, .24, gold, fire, a * .92, 24);
                for (int i = 0; i < 8; i++) {
                    double ang = age * .28 + i * Math.PI / 4;
                    Vec3 p = floor.add(Math.cos(ang) * 1.48, .28 + .22 * Math.sin(ang * 2), Math.sin(ang) * 1.48);
                    g.line(p, p.add(0, 1.35, 0), .12, tint(gold, a));
                    g.line(p, p.add(0, 1.35, 0), .055, tint(white, a));
                }
            }
            case "furnace" -> { // Volumetric roaring 9-block 75° inferno firestorm plume (NO needles!)
                double len = ClientRoster.number(area, "length", 9);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 75) * 0.5);
                if (warning) {
                    shockArc(g, floor.add(0, .08, 0), fwd, side, len, half, .22, white, fire, a * .85, 24);
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len * Math.max(.08, progress), half, .28, gold, fire, a * .95, 24);
                    crystal(g, floor.add(0, 1.2, 0), .32 + .28 * progress, .38 + .28 * progress, gold, a, 2);
                } else {
                    breathPlume(g, floor.add(0, 1.25, 0), floor, fwd, side, len, half, age, 0xCC2A00, fire, gold, a);
                }
            }
        }
    }

    private static void drawCaveSpider(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                       Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        // Deep dark toxic green matching Cave Spider's skill icons, accented on outer rim with bright venom green!
        int darkVenom = 0x0D4D1A, midVenom = 0x167828, rimBright = 0x4BFF6E, chitin = 0x08240E, purple = 0x6B21A8;
        switch (skill) {
            case "pinch" -> { // Paired curved dark-green venomous pincer mandibles snapping shut (NO needles!)
                double reach = ClientRoster.number(area, "length", 3.4);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 75) * 0.5);
                double snap = warning ? .25 * progress : easeOut(Math.min(1, age / 4.5));
                dragonJaws(g, floor, fwd, side, reach, half, snap, chitin, midVenom, rimBright, a);
            }
            case "burrow" -> { // Deep toxic-green stealth silk speed ribbons with bright neon rim
                shockRing(g, floor.add(0, .06, 0), 1.45, .18, rimBright, darkVenom, a * .92, 22);
                for (int s : new int[]{-1, 1}) {
                    Vec3 p0 = floor.add(side.scale(s * .55)).add(0, .35, 0);
                    g.line(p0, p0.add(fwd.scale(-2.2)).add(side.scale(s * .35)), .07, tint(darkVenom, a * .95));
                    g.line(p0, p0.add(fwd.scale(-1.8)), .03, tint(rimBright, a));
                }
            }
            case "sac" -> { // Cave Spider 3: Plump 3D Venom Sac launched from bent abdomen -> explosive liquid venom burst + bubbling acid puddle (ZERO cobweb rings!)
                double r = ClientRoster.number(area, "radius", 2.0);
                Vec3 casterPos = actor != null ? actor.getPosition(partial) : floor.subtract(fwd.scale(4.5));
                Vec3 abdomenTip = casterPos.subtract(fwd.scale(0.32)).add(0, 0.42, 0);
                if (warning) {
                    // Subtle thin outer landing telegraph ONLY (no concentric web rings!)
                    double t = Math.clamp(progress, 0, 1);
                    shockRing(g, floor.add(0, .06, 0), r, .08, rimBright, darkVenom, a * .48, 24);
                    double arcPeak = Math.max(1.35, Math.min(2.8, abdomenTip.distanceTo(floor) * 0.36));
                    double arcH = Math.sin(t * Math.PI) * arcPeak;
                    Vec3 sacPos = abdomenTip.lerp(floor.add(0, 0.28, 0), t).add(0, arcH, 0);
                    // Sculpted 3D plump bulbous toxic venom sac (matte dark-jade outer sac + pulsing neon venom core!)
                    double pulse = 1.0 + 0.12 * Math.sin(age * 1.4);
                    crystal(g, sacPos, 0.34 * pulse, 0.30 * pulse, darkVenom, a * 0.98, 0);
                    crystal(g, sacPos.add(0, 0.04, 0), 0.24 * pulse, 0.22 * pulse, midVenom, a * 0.94, 0);
                    crystal(g, sacPos.add(0, 0.06, 0), 0.14 * pulse, 0.14 * pulse, rimBright, a * 0.90, 2);
                    // Dripping liquid venom beads trailing along the parabolic flight arc!
                    for (int k = 1; k <= 4; k++) {
                        double kt = Math.max(0, t - k * 0.065);
                        if (kt <= 0.01) continue;
                        Vec3 dropPos = abdomenTip.lerp(floor.add(0, 0.28, 0), kt)
                                .add(0, Math.sin(kt * Math.PI) * arcPeak - k * 0.04, 0);
                        double ds = Math.max(0.06, 0.16 - k * 0.025);
                        crystal(g, dropPos, ds, ds * 1.15, k == 1 ? rimBright : midVenom, a * (0.9 - k * 0.15), k == 1 ? 2 : 0);
                    }
                    // Tiny venom mist puff at spider's abdomen when launching
                    if (t < 0.35) {
                        shockRing(g, abdomenTip, 0.25 + t * 0.65, 0.06, rimBright, darkVenom, a * (1 - t / 0.35) * 0.75, 14);
                    }
                } else {
                    // 1. Bubbling dark-emerald toxic acid puddle (lolMode 8 circular popping acid bog — ZERO cobweb look!)
                    double puddleGrow = easeOut(Math.min(1, age / 4.0));
                    double pr = r * (0.35 + 0.65 * puddleGrow);
                    double py = floor.y + 0.055;
                    g.lolSurface(
                            new Vec3(floor.x - pr, py, floor.z - pr),
                            new Vec3(floor.x + pr, py, floor.z - pr),
                            new Vec3(floor.x + pr, py, floor.z + pr),
                            new Vec3(floor.x - pr, py, floor.z + pr),
                            0f, 0f, 1f, 1f, tint(0x147826, a * 0.92), 8);
                    // 2. Explosive venom sac rupture & flying 3D liquid droplets during burst phase (age 0..10 ticks)!
                    if (age < 11.0) {
                        double burstT = Math.clamp(age / 9.5, 0, 1);
                        double burstFade = 1.0 - burstT * burstT;
                        // Expanding wet splatter edge
                        shockRing(g, floor.add(0, .08, 0), 0.28 + (r - 0.28) * easeOut(burstT),
                                0.18 * burstFade, rimBright, darkVenom, a * burstFade * 0.90, 24);
                        // Central rupturing sac crown splash
                        if (burstT < 0.55) {
                            double crownScale = 0.45 + 0.85 * burstT;
                            double crownFade = 1.0 - burstT / 0.55;
                            crystal(g, floor.add(0, 0.25 + burstT * 0.55, 0), 0.48 * crownScale, 0.65 * crownFade,
                                    darkVenom, a * crownFade * 0.92, 0);
                            crystal(g, floor.add(0, 0.32 + burstT * 0.55, 0), 0.28 * crownScale, 0.45 * crownFade,
                                    rimBright, a * crownFade * 0.85, 2);
                        }
                        // 12 plump 3D liquid venom globules flying in parabolic arcs & splattering onto the pool!
                        for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
                            double ang = i * (Math.PI * 2 / 12) + (i % 3) * 0.17;
                            double reach = r * (0.42 + 0.52 * ((i * 7 + 3) % 5) / 4.0) * easeOut(burstT);
                            double peakH = 0.75 + 0.72 * ((i * 5) % 4) / 3.0;
                            double dy = Math.sin(burstT * Math.PI) * peakH;
                            Vec3 glob = floor.add(Math.cos(ang) * reach, 0.10 + dy, Math.sin(ang) * reach);
                            double gs = (0.14 + 0.06 * (i % 2)) * (1.0 - 0.35 * burstT);
                            crystal(g, glob, gs, gs * 1.15, (i % 3 == 0) ? purple : darkVenom, a * burstFade * 0.96, 0);
                            crystal(g, glob.add(0, 0.04, 0), gs * 0.58, gs * 0.62, rimBright, a * burstFade * 0.88, 2);
                        }
                    }
                    // 3. Continuously rising & popping 3D toxic bubbles across the acid puddle!
                    for (int b = 0; b < 7 && g.quads.size() < g.limit; b++) {
                        double bCycle = ((age * 0.065 + b * 0.173) % 1.0);
                        double bAng = b * 2.39996 + Math.floor(age * 0.065 + b * 0.173) * 1.1;
                        double bDist = r * (0.18 + 0.62 * ((b * 13 + 5) % 7) / 6.0);
                        double bRadius = (0.10 + 0.14 * Math.sin(bCycle * Math.PI)) * puddleGrow;
                        double bAlpha = a * Math.sin(bCycle * Math.PI) * 0.88;
                        Vec3 bPos = floor.add(Math.cos(bAng) * bDist, 0.08 + bCycle * 0.18, Math.sin(bAng) * bDist);
                        crystal(g, bPos, bRadius, bRadius * 0.85, (b % 3 == 0) ? rimBright : midVenom, bAlpha, 0);
                        if (bCycle > 0.72) {
                            shockRing(g, floor.add(Math.cos(bAng) * bDist, 0.075, Math.sin(bAng) * bDist),
                                    0.12 + (bCycle - 0.72) * 0.85, 0.038, rimBright, darkVenom, bAlpha * 0.9, 10);
                        }
                    }
                }
            }
            case "mine" -> {
                // Creeping front-extending / rear-dissolving web is rendered directly on real ground cells
                // by CaveWebSurface! Only draw a brief subtle windup telegraph before release.
                if (warning) {
                    double r = ClientRoster.number(area, "radius", 5.0);
                    shockRing(g, floor.add(0, .08, 0), r * (.35 + .65 * progress), .22, rimBright, darkVenom, a * .88, 28);
                }
            }
        }
    }

    private static void drawChargedCreeper(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                           Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a) {
        int cyan = 0x28D8FF, white = 0xE6FBFF, lime = 0x72FF5E, spine = 0x0C1B28;
        switch (skill) {
            case "spark" -> { // Expanding electric plasma orb + jagged radial lightning bolts (follows caster!)
                double r = ClientRoster.number(area, "radius", 2.2);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), r, .18, white, cyan, a * .88, 24);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(.12, progress), .22, cyan, lime, a * .92, 24);
                    bolt(g, floor.add(0, 1.35, 0), floor.add(Math.cos(age * .8) * r * .7, .2, Math.sin(age * .8) * r * .7),
                            4, .22, .05, cyan, white, a * .9, age);
                    return;
                }
                double wave = easeOut(Math.min(1, age / 5.5));
                shockRing(g, floor.add(0, .12, 0), .4 + (r - .4) * wave, .34, white, cyan, a, 28);
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4 + age * .25;
                    Vec3 tip = floor.add(Math.cos(ang) * r * (0.4 + 0.65 * wave), .35 + .4 * Math.sin(i + age), Math.sin(ang) * r * (0.4 + 0.65 * wave));
                    bolt(g, floor.add(0, .9, 0), tip, 4, .28, .065, cyan, white, a, age + i);
                }
                crystal(g, floor.add(0, 1.0, 0), .42 * (1 - .4 * wave), .48 * (1 - .4 * wave), lime, a * .85, 2);
            }
            case "leap" -> { // Blazing 4.5-block horizontal electric spearhead dash
                double len = ClientRoster.number(area, "length", 4.5);
                Vec3 root = floor.add(0, .95, 0).add(fwd.scale(-.6));
                Vec3 tip = floor.add(0, .95, 0).add(fwd.scale(len * (warning ? .3 : Math.min(1, .35 + age / 4.5))));
                spear(g, root, tip, 1.85, spine, 0x0A78CC, cyan, white, a);
                bolt(g, root.add(side.scale(.45)), tip, 5, .26, .055, cyan, white, a * .92, age * 1.3);
                bolt(g, root.add(side.scale(-.45)), tip, 5, .26, .055, lime, white, a * .85, age * 1.7 + 3);
                energyLane(g, floor, fwd, side, len, .7, .12, spine, cyan, white, a * .72);
            }
            case "defuse" -> { // Faraday-cage glowing cyan hex dome + crackling discharge arcs
                hexDome(g, floor, 1.18, 1.65, 6, age * .25, cyan, white, a * .95);
                shockRing(g, floor.add(0, .10, 0), 1.55, .20, white, cyan, a * .92, 24);
                for (int i = 0; i < 4; i++) {
                    double ang = age * .35 + i * Math.PI / 2;
                    bolt(g, floor.add(Math.cos(ang) * 1.1, .2, Math.sin(ang) * 1.1),
                            floor.add(Math.cos(ang + .9) * 1.1, 1.55, Math.sin(ang + .9) * 1.1),
                            4, .18, .048, cyan, white, a * .9, age + i * 2);
                }
            }
            case "overload" -> { // Diagonal X electric lightning trenches + crackling jagged sky-bolts!
                double len = ClientRoster.number(area, "length", 5.0);
                double halfW = ClientRoster.number(area, "radius", .9);
                double chargeP = Math.max(.08, progress);
                for (int axis = 0; axis < 4; axis++) {
                    double ang = axis * Math.PI / 2;
                    Vec3 armDir = sweep(fwd, side, ang);
                    Vec3 armSide = rightOf(armDir);
                    if (warning) {
                        energyLane(g, floor, armDir, armSide, len * chargeP, halfW * .88, .10, spine, cyan, white, a * (.45 + .5 * chargeP));
                        bolt(g, floor.add(0, .4, 0), floor.add(armDir.scale(len * chargeP)).add(0, .35, 0),
                                5, .22, .055, cyan, white, a * .85, age * .7 + axis);
                    } else {
                        energyLane(g, floor, armDir, armSide, len, halfW, .16, spine, cyan, white, a);
                        for (int step = 1; step <= 3; step++) {
                            Vec3 pos = floor.add(armDir.scale(len * step / 3.0));
                            bolt(g, pos.add(0, 5.8, 0), pos, 6, .42, .095, cyan, white, a, age + axis * 3 + step);
                            bolt(g, floor.add(0, .8, 0), pos.add(0, .4, 0), 4, .28, .065, lime, white, a * .88, age * 1.3 + axis + step);
                        }
                    }
                }
                if (!warning) shockRing(g, floor.add(0, .14, 0), len * easeOut(Math.min(1, age / 8.0)), .36, white, cyan, a, 32);
            }
            case "anger_hit" -> { // Compact attack-range (2.45) electric-blue ring — strictly fits inside attack range!
                if (actor != null && GpuSkillFx.hasActiveSkill(actor.getId())) return;
                shockRing(g, floor.add(0, .07, 0), 2.45, .095, white, 0x1B56FF, a * .62, 28);
            }
        }
    }

    private static void drawCreeper(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                    Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int lime = 0x7CFF3B, fire = 0xFF9B26, white = 0xFFF7D6, spine = 0x222616;
        switch (skill) {
            case "spark" -> { // Pulsing orange-gold fuse core -> vivid lime+fire radial shockwave burst
                double r = ClientRoster.number(area, "radius", 2.1);
                double wave = warning ? Math.max(.08, progress) : easeOut(Math.min(1, age / 5.5));
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), r, .18, white, lime, a * .9, 24);
                    shockRing(g, floor.add(0, .12, 0), r * wave, .22, white, fire, a * .95, 24);
                    crystal(g, floor.add(0, 1.0, 0), .30 + .25 * wave, .36 + .28 * wave, fire, a, 2);
                } else {
                    shockRing(g, floor.add(0, .14, 0), .4 + (r + .5) * wave, .42, white, fire, a, 28);
                    shockRing(g, floor.add(0, .18, 0), .2 + r * wave, .28, lime, fire, a * .9, 24);
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4;
                        Vec3 tip = floor.add(Math.cos(ang) * r * (0.45 + 0.65 * wave), .45 + .35 * (i % 2), Math.sin(ang) * r * (0.45 + 0.65 * wave));
                        spear(g, floor.add(0, .8, 0), tip, 1.15, spine, lime, fire, white, a);
                    }
                }
            }
            case "leap" -> { // Fiery orange-gold gunpowder rocket trail jetting behind Creeper
                Vec3 tail = floor.add(0, .75, 0).add(fwd.scale(-.35));
                spear(g, tail, tail.add(fwd.scale(-2.6)), 1.5, spine, fire, 0xFFD84A, white, a * .95);
                for (int s : new int[]{-1, 1}) {
                    Vec3 p = floor.add(side.scale(s * .35)).add(0, .25, 0);
                    g.line(p, p.add(fwd.scale(-2.4)).add(side.scale(s * .25)), .065, tint(fire, a * .9));
                }
                shockRing(g, floor.add(0, .06, 0), 1.15, .14, white, lime, a * .8, 20);
            }
            case "defuse" -> { // Vivid translucent lime-emerald hex shield dome
                hexDome(g, floor, 1.18, 1.65, 6, age * .20, lime, white, a * .95);
                shockRing(g, floor.add(0, .08, 0), 1.48, .22, white, lime, a * .92, 24);
            }
            case "overload" -> { // Luminous orthogonal + gunpowder cross blast trenches + explosive pillars!
                double len = ClientRoster.number(area, "length", 5.0);
                double halfW = ClientRoster.number(area, "radius", .9);
                double chargeP = Math.max(.08, progress);
                for (int axis = 0; axis < 4; axis++) {
                    Vec3 armDir = sweep(fwd, side, axis * Math.PI / 2);
                    Vec3 armSide = rightOf(armDir);
                    if (warning) {
                        energyLane(g, floor, armDir, armSide, len * chargeP, halfW * .88, .10, spine, lime, fire, a * (.48 + .48 * chargeP));
                    } else {
                        energyLane(g, floor, armDir, armSide, len, halfW, .18, spine, lime, white, a);
                        for (int step = 1; step <= 3; step++) {
                            Vec3 pos = floor.add(armDir.scale(len * step / 3.0));
                            pillar(g, pos, .28, 3.6 - step * .45, spine, fire, lime, a * .92);
                        }
                        spear(g, floor.add(0, .6, 0), floor.add(armDir.scale(len)).add(0, .55, 0),
                                1.65, spine, lime, fire, white, a);
                    }
                }
                if (!warning) shockRing(g, floor.add(0, .14, 0), len * easeOut(Math.min(1, age / 8.0)), .38, white, lime, a, 32);
            }
        }
    }

    private static void drawDrowned(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                    Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int aqua = 0x1CE8FF, deep = 0x0B4F6C, abyss = 0x061E2C, foam = 0xE6FFFF, mint = 0x58FFB2, stormViolet = 0x9B5CFF;
        switch (skill) {
            case "tines" -> { // Q (刺潮三叉戟): Hurled 3-prong prismarine trident + V-shaped foaming wake & cyan current ribbons strictly behind tip!
                double len = ClientRoster.number(area, "length", 10.5);
                double halfW = ClientRoster.number(area, "radius", .85);
                double ext = warning ? .12 + .22 * progress : Math.clamp(.14 + .86 * easeOut(Math.min(1, age / 7.0)), 0.14, 1.0);
                double curLen = len * ext;
                Vec3 root = floor.add(0, .88, 0);
                Vec3 tip = root.add(fwd.scale(curLen));
                if (curLen > 0.6) {
                    Vec3 wakeStart = floor.add(0, 0.04, 0);
                    Vec3 wakeEnd = floor.add(fwd.scale(curLen)).add(0, 0.04, 0);
                    Vec3 wakeMid = floor.add(fwd.scale(curLen * 0.78)).add(0, 0.04, 0);
                    g.lolSurface(wakeStart.subtract(side.scale(halfW * 0.42)), wakeStart.add(side.scale(halfW * 0.42)),
                            wakeMid.add(side.scale(halfW * 0.88)), wakeMid.subtract(side.scale(halfW * 0.88)),
                            0f, 0f, 1f, 0.78f, tint(aqua, a * 0.78), 2);
                    g.lolSurface(wakeMid.subtract(side.scale(halfW * 0.88)), wakeMid.add(side.scale(halfW * 0.88)),
                            wakeEnd, wakeEnd, 0f, 0.78f, 1f, 0.999f, tint(foam, a * 0.88), 2);
                    // V-shaped seafoam chevrons trailing strictly behind trident tip!
                    for (int s : new int[]{-1, 1}) {
                        Vec3 wing = tip.subtract(fwd.scale(Math.min(curLen * 0.55, 2.2))).add(side.scale(s * halfW * 0.82)).add(0, -0.45, 0);
                        g.line(tip, wing, 0.065, tint(foam, a * 0.90));
                    }
                }
                Vec3 shaftTail = tip.subtract(fwd.scale(Math.min(curLen, 2.8)));
                spear(g, shaftTail, tip.add(fwd.scale(.62)), 1.9, deep, 0x0F9BB5, aqua, foam, a);
                for (int s : new int[]{-1, 1}) {
                    Vec3 shoulder = tip.subtract(fwd.scale(0.95)).add(side.scale(s * .58));
                    g.line(tip.subtract(fwd.scale(0.95)), shoulder, .07, tint(aqua, a));
                    spear(g, shoulder, tip.add(side.scale(s * .62)).add(fwd.scale(.18)), 1.2, deep, aqua, mint, foam, a);
                }
            }
            case "drowned_tide_v6" -> {
                // Passive (潮涌潜流): Organic swirling deep-sea bioluminescent vortex & seafoam tendrils (ZERO harsh geometric circle!)
                double r = ClientRoster.number(area, "radius", 2.8);
                for (int arm = 0; arm < 5 && g.quads.size() < g.limit; arm++) {
                    double baseAng = arm * (Math.PI * 2.0 / 5.0) + age * 0.085;
                    Vec3 prev = null;
                    for (int s = 0; s <= 6; s++) {
                        double f = s / 6.0;
                        double rad = r * (0.14 + 0.84 * f) * (0.90 + 0.10 * Math.sin(age * 0.16 + arm + s));
                        double ang = baseAng - f * 1.65;
                        Vec3 pt = floor.add(Math.cos(ang) * rad, 0.04 + 0.02 * (1.0 - f), Math.sin(ang) * rad);
                        if (prev != null) {
                            int col = f > 0.72 ? foam : (arm % 2 == 0 ? aqua : mint);
                            g.line(prev, pt, (0.15 - 0.08 * f), tint(col, a * (0.82 - 0.42 * f)));
                        }
                        prev = pt;
                    }
                }
                // Rising bioluminescent mana bubbles
                for (int b = 0; b < 4 && g.quads.size() < g.limit; b++) {
                    double bt = (age * 0.06 + b * 0.25) % 1.0;
                    double bang = b * 1.57 + age * 0.05;
                    double brad = r * (0.28 + 0.42 * ((b & 1) == 0 ? 1 : 0.6));
                    Vec3 bubble = floor.add(Math.cos(bang) * brad, 0.08 + 0.95 * bt, Math.sin(bang) * brad);
                    crystal(g, bubble, 0.075, 0.075, b % 2 == 0 ? aqua : foam, a * (0.85 - 0.65 * bt), 2);
                }
            }
            case "riptide" -> { // W (激流旋刺): Horizontal corkscrew water-tornado with twin spiraling cyan water ribbons & foam wake!
                Vec3 liveCenter = actor != null ? actor.getPosition(partial).add(0, 0.92, 0) : floor.add(0, 0.92, 0);
                Vec3 up = new Vec3(0, 1, 0);
                for (int h = 0; h < 2 && g.quads.size() < g.limit; h++) {
                    double phaseOff = h * Math.PI + age * 0.95;
                    Vec3 prev = null;
                    for (int s = 0; s <= 8; s++) {
                        double f = s / 8.0; // 0 = ahead tip, 1 = trailing wake
                        double zOff = 1.15 - f * 2.85;
                        double coneR = 0.16 + 0.68 * Math.sin(f * Math.PI * 0.85);
                        double theta = phaseOff + f * 4.6;
                        Vec3 pt = liveCenter.add(fwd.scale(zOff))
                                .add(side.scale(Math.cos(theta) * coneR))
                                .add(up.scale(Math.sin(theta) * coneR * 0.78));
                        if (prev != null) {
                            g.line(prev, pt, 0.12 * (1.05 - 0.45 * f), tint(h == 0 ? aqua : foam, a * (0.94 - 0.35 * f)));
                        }
                        prev = pt;
                    }
                }
                oceanWaveCrest(g, floor, fwd, side, age, deep, aqua, foam, a * 0.88);
            }
            case "shore" -> { // E (渊潮护身): 3.8m seafoam knockback wave + abyssal dark-cyan CC-immune black-water dome & emerald droplets!
                double r = ClientRoster.number(area, "radius", 3.8);
                double wave = easeOut(Math.min(1, age / 6.0));
                shockRing(g, floor.add(0, .10, 0), .6 + (r - .6) * wave, .38, foam, aqua, a, 32);
                shockRing(g, floor.add(0, .14, 0), .4 + (r * .75) * wave, .24, abyss, aqua, a * .92, 26);
                hexDome(g, floor, 1.28, 1.82, 6, age * .22, abyss, aqua, a * .90);
                double gemY = 1.62 + 0.48 * wave + Math.sin(age * 0.35) * 0.10;
                emeraldSeaGem(g, floor.add(0, gemY, 0), 0.42, 0.95, age, a);
            }
            case "surge" -> { // R (海神雷暴): Overhead dark storm-cloud vortex above raised WeaponTip striking cyan-violet chain lightning!
                Vec3 tipPos = actor != null
                        ? java.util.Objects.requireNonNullElse(
                                dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(actor.getId(),
                                        dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial),
                                actor.getPosition(partial).add(0, 2.35, 0))
                        : floor.subtract(fwd.scale(4.5)).add(0, 2.35, 0);
                Vec3 cloudCenter = tipPos.add(0, 1.35, 0);
                // Swirling dark abyssal storm-cloud vortex overhead!
                for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                    double ang = i * Math.PI / 3.0 + age * 0.16;
                    Vec3 puff = cloudCenter.add(Math.cos(ang) * 0.88, 0.12 * (i % 2), Math.sin(ang) * 0.88);
                    crystal(g, puff, 0.56, 0.34, i % 2 == 0 ? 0x141C2A : abyss, a * 0.78, 0);
                }
                bolt(g, cloudCenter, tipPos, 4, 0.18, 0.055, aqua, foam, a * 0.95, age * 1.6);
                if (warning) {
                    shockRing(g, floor.add(0, .12, 0), 2.2 * Math.max(.2, progress), .18, aqua, stormViolet, a * .88, 24);
                    return;
                }
                // Primary sky-lightning strike onto primary target + zigzag chain-bounce across up to 3 nearby enemies!
                Vec3 strikeTarget = floor.add(0, 1.05, 0);
                bolt(g, cloudCenter, strikeTarget, 7, .40, .105, aqua, 0xFFFFFF, a, age * 1.5);
                bolt(g, cloudCenter.add(0.15, 0, -0.15), strikeTarget, 6, .32, .065, stormViolet, aqua, a * 0.88, age * 1.5 + 2.3);
                shockRing(g, floor.add(0, .12, 0), 2.1 * easeOut(Math.min(1, age / 5.0)), .26, foam, aqua, a * 0.92, 24);
                var level = net.minecraft.client.Minecraft.getInstance().level;
                if (level != null && actor != null) {
                    Vec3 prevChain = strikeTarget;
                    int bounces = 0;
                    for (Entity raw : level.getEntities(actor, new net.minecraft.world.phys.AABB(floor, floor).inflate(6.0))) {
                        if (!(raw instanceof net.minecraft.world.entity.LivingEntity enemy) || enemy == actor
                                || !enemy.isAlive() || enemy.isSpectator()
                                || enemy instanceof net.minecraft.world.entity.decoration.ArmorStand
                                || actor.isAlliedTo(enemy)) continue;
                        Vec3 nextPt = enemy.getPosition(partial).add(0, Math.max(0.8, enemy.getBbHeight() * 0.58), 0);
                        if (nextPt.distanceToSqr(prevChain) < 0.65 * 0.65 || nextPt.distanceToSqr(prevChain) > 6.5 * 6.5) continue;
                        bolt(g, prevChain, nextPt, 5, 0.28, 0.072, aqua, stormViolet, a * 0.92, age * 1.7 + bounces * 3.1);
                        prevChain = nextPt;
                        if (++bounces >= 2) break;
                    }
                }
            }
        }
    }

    private static void drawElderGuardian(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                          Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int laser = 0xFF6B2B, gold = 0xFFE885, teal = 0x2DE2D0, foam = 0xE8FFFF, spine = 0x162629;
        switch (skill) {
            case "ray" -> { // LOL Viktor Death-Ray style 12-block volumetric plasma beam + seared molten ground cut!
                double len = ClientRoster.number(area, "length", 12);
                double halfW = ClientRoster.number(area, "radius", 1.0);
                Vec3 eye = floor.add(0, 1.05, 0);
                Vec3 beamEnd = eye.add(fwd.scale(len));
                if (warning) {
                    lolPlasmaLaser(g, eye, beamEnd, 0.08 + 0.08 * progress, age, teal, gold, a * 0.72, false);
                    shockRing(g, floor.add(0, .10, 0), 1.35 * (1.15 - 0.35 * progress), .10, 0xFFFFFF, teal, a * 0.85, 20);
                } else {
                    lolPlasmaLaser(g, eye, beamEnd, 0.34, age, teal, laser, a, true);
                }
            }
            case "reef" -> { // Surging turquoise wave base framing the glowing stone_brick_wall!
                shockRing(g, floor.add(0, .10, 0), 2.8, .26, foam, teal, a * .92, 28);
            }
            case "warding_tide" -> { // Crisp 5-block prismarine cleansing wave + ENLARGED shield sphere + reef stone parapet!
                double r = ClientRoster.number(area, "radius", 5.0);
                double wave = easeOut(Math.min(1, age / 7.0));
                shockRing(g, floor.add(0, .10, 0), .8 + (r - .8) * wave, .36, foam, teal, a, 36);
                largeShieldSphere(g, floor.add(0, 1.35, 0), 2.15, age, teal, foam, a * .95);
                // Low ancient stone-brick parapet wall wrapping the base of the dome (matching warding_tide.png icon!)
                int segs = 10;
                double pr = 2.08;
                for (int i = 0; i < segs && g.quads.size() < g.limit; i++) {
                    double a0 = i * Math.PI * 2 / segs, a1 = (i + 1) * Math.PI * 2 / segs;
                    Vec3 b0 = floor.add(Math.cos(a0) * pr, 0, Math.sin(a0) * pr);
                    Vec3 b1 = floor.add(Math.cos(a1) * pr, 0, Math.sin(a1) * pr);
                    g.lolSurface(b0, b1, b1.add(0, 0.72, 0), b0.add(0, 0.72, 0), 0f, 0f, 1f, 0.75f, tint(teal, a * 0.92), 4);
                    g.lolSurface(b1, b0, b0.add(0, 0.72, 0), b1.add(0, 0.72, 0), 0f, 0f, 1f, 0.75f, tint(teal, a * 0.92), 4);
                }
            }
            case "sanctum" -> { // Sunken spinning abyssal whirlpool funnel + glowing eye disc (NO center spike!)
                double r = ClientRoster.number(area, "radius", 4.0);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), r, .22, foam, teal, a * .85, 32);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(.08, progress), .20, 0x70FFE6, teal, a * .92, 28);
                    return;
                }
                whirlpoolEye(g, floor, r, age, 0x0A242E, teal, foam, a);
            }
        }
    }

    private static void drawEnderDragon(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                        Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int mag = 0xD946FF, pink = 0xFFB5FF, violet = 0x7B2CBF, spine = 0x160824;
        Vec3 bodyCenter = actor != null ? actor.getPosition(partial).add(0, 1.45, 0) : floor.add(0, 1.45, 0);
        switch (skill) {
            case "breath" -> { // Volumetric rolling 11-block 50° dragon-breath vapor cone (NO Bee-R needles!)
                double len = ClientRoster.number(area, "length", 11);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 50) * 0.5);
                if (warning) {
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len, half, .22, pink, violet, a * .85, 24);
                    shockArc(g, floor.add(0, .12, 0), fwd, side, len * Math.max(.1, progress), half, .28, pink, mag, a * .95, 24);
                    return;
                }
                breathPlume(g, floor.add(0, 1.55, 0), floor, fwd, side, len, half, age, violet, mag, pink, a);
            }
            case "landed_jaws" -> { // Paired curved interlocking obsidian-ivory-magenta snapping dragon jaws!
                double len = ClientRoster.number(area, "length", 4.0);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 85) * 0.5);
                double snap = warning ? .25 * progress : easeOut(Math.min(1, age / 4.5));
                dragonJaws(g, floor, fwd, side, len, half, snap, spine, mag, 0xFFF2FF, a);
            }
            case "sweep" -> { // Luminous wing-glow energy ribbons wrapping BOTH wings + slicing shockwave!
                for (int s : new int[]{-1, 1}) {
                    Vec3 shoulder = bodyCenter.add(side.scale(s * 0.55));
                    Vec3 wingTip = bodyCenter.add(side.scale(s * 2.85)).add(fwd.scale(0.35)).add(0, 0.55 * Math.sin(age * 0.8), 0);
                    Vec3 wingBack = bodyCenter.add(side.scale(s * 2.15)).add(fwd.scale(-1.25)).add(0, 0.2, 0);
                    g.line(shoulder, wingTip, .24, tint(mag, a * .92));
                    g.line(shoulder, wingTip, .09, tint(pink, a));
                    g.quads.add(new GpuSkillFx.Quad(g.vertex(shoulder, 0, 12f, tint(violet, a * .65)),
                            g.vertex(wingTip, 1, 12f, tint(pink, a * .92)),
                            g.vertex(wingBack, 1, 13f, tint(mag, a * .55)),
                            g.vertex(shoulder.add(fwd.scale(-.7)), 0, 13f, tint(violet, a * .35))));
                    slashRibbon(g, floor.add(0, 1.25, 0), fwd, side, 2.8, .72,
                            s * .2, s * 1.65, s * .35, mag, pink, a, 16);
                }
                shockArc(g, floor.add(0, .95, 0), fwd, side, 2.9, Math.toRadians(70), .38, pink, mag, a * .9, 20);
            }
            case "seam" -> { // Luminous wing-glow ribbons + 4.2-block purple sonic-wing knockback blast!
                double r = ClientRoster.number(area, "radius", 4.2);
                double wave = warning ? .35 * progress : easeOut(Math.min(1, age / 5.5));
                for (int s : new int[]{-1, 1}) {
                    Vec3 shoulder = bodyCenter.add(side.scale(s * 0.5));
                    Vec3 wingTip = bodyCenter.add(side.scale(s * 2.55)).add(fwd.scale(0.2)).add(0, 0.45, 0);
                    g.line(shoulder, wingTip, .22, tint(mag, a * .92));
                    g.line(shoulder, wingTip, .085, tint(0xFFFFFF, a));
                }
                shockRing(g, floor.add(0, .18, 0), .7 + (r - .7) * wave, .46, pink, mag, a, 32);
                shockRing(g, floor.add(0, .65, 0), .5 + (r * .82) * wave, .32, mag, violet, a * .88, 28);
                if (!warning) {
                    slashRibbon(g, floor.add(0, .85, 0), fwd, side, r * wave, .52, -Math.PI, Math.PI, .18, mag, pink, a * .85, 24);
                }
            }
            case "glide" -> { // Dramatic takeoff wing-beat vortex + twin luminous wing bursts!
                shockRing(g, floor.add(0, .14, 0), 2.8 * easeOut(Math.min(1, age / 6.0)), .34, pink, mag, a * .95, 28);
                for (int s : new int[]{-1, 1}) {
                    Vec3 shoulder = bodyCenter.add(side.scale(s * 0.55));
                    Vec3 wingTip = bodyCenter.add(side.scale(s * 2.95)).add(0, 0.75 * Math.sin(age * 0.9), 0);
                    g.line(shoulder, wingTip, .22, tint(pink, a * .95));
                }
                hexDome(g, floor, 1.85, 2.5, 6, age * .35, mag, pink, a * .9);
            }
            case "cloud" -> { // 13-block jagged dark obsidian ground chasm + undulating dimensional void plasma curtain!
                double len = ClientRoster.number(area, "length", 13);
                double halfW = ClientRoster.number(area, "radius", .7);
                if (warning) {
                    energyLane(g, floor, fwd, side, len, halfW * (.5 + .4 * progress), .12, spine, mag, pink, a * .88);
                    bolt(g, floor.add(0, .16, 0), floor.add(fwd.scale(len)).add(0, .16, 0),
                            10, .32, .08, mag, pink, a * .92, age * .4);
                } else {
                    voidCurtain(g, floor, fwd, side, len, halfW * 1.15, 3.2, age, spine, mag, pink, a);
                }
            }
            case "crystal_followup" -> { // Passive amethyst burst
                shockRing(g, floor.add(0, .14, 0), 1.6 * easeOut(Math.min(1, age / 4.5)), .28, pink, mag, a, 20);
                crystal(g, floor.add(0, 1.1, 0), .35, .48, mag, a, 2);
            }
        }
    }

    private static void drawImpact(GpuSkillFx.Geometry g, String hero, String skill, Vec3 rawAt, Vec3 rawHeading,
                                   Vec3 floor, double age, int flags, double a) {
        if (hero.equals("elder_guardian") && skill.equals("ray")) {
            targetBullseye(g, floor, age, 0xFF6B2B, 0x2DE2D0, a);
            return;
        }
        if (hero.equals("drowned") && skill.equals("surge") && (flags & Wire.CUE_EMPOWERED) != 0 && rawHeading.lengthSqr() > 0.05) {
            // Vivid multi-strand jagged chain-lightning arc jumping between chained enemies!
            Vec3 from = rawAt;
            Vec3 to = rawAt.add(rawHeading);
            bolt(g, from, to, 7, .34, .11, 0x1CE8FF, 0xFFFFFF, a, age * 1.5);
            bolt(g, from, to, 6, .48, .065, 0x58FFB2, 0xE6FFFF, a * .92, age * 1.8 + 3.1);
            shockRing(g, new Vec3(to.x, to.y - 0.65, to.z), 1.25, .20, 0xFFFFFF, 0x1CE8FF, a, 18);
            return;
        }
        int[] pal = switch (hero) {
            case "bee" -> new int[]{0xFFD447, 0x4DFF73};
            case "blaze" -> new int[]{0xFF6E1A, 0xFFF7D6};
            case "cave_spider" -> new int[]{0x167828, 0x4BFF6E};
            case "charged_creeper" -> new int[]{0x1D68FF, 0xE6FBFF};
            case "creeper" -> new int[]{0x7CFF3B, 0xFF9B26};
            case "drowned" -> new int[]{0x1CE8FF, 0xE6FFFF};
            case "elder_guardian" -> new int[]{0xFF6B2B, 0x2DE2D0};
            default -> new int[]{0xD946FF, 0xFFB5FF};
        };
        double wave = easeOut(Math.min(1, age / 5.0));
        shockRing(g, floor.add(0, .12, 0), .35 + 1.15 * wave, .22 * (1 - .5 * wave), pal[1], pal[0], a, 18);
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2 + .4;
            Vec3 tip = floor.add(Math.cos(ang) * (.55 + .85 * wave), .55 + .55 * wave, Math.sin(ang) * (.55 + .85 * wave));
            g.line(floor.add(0, .45, 0), tip, .036, tint(pal[0], a));
        }
    }
}
