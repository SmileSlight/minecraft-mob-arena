package dev.mobarena.fullmod.visual;

import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * High-precision multi-faceted 3D sculpted VFX prop library (#3):
 * replaces repetitive flat cubes, lone octahedra, and bare wireframes with rich sculpted silhouettes
 * (layered flowers, hexagonal beehives, wrought-iron bubbling cauldrons, phantom war saddles,
 * pale-oak Creaking heart shrines, crying-obsidian fortresses, Shaco venom boxes, faceted amethyst
 * Shulker turrets, spinning 3D funnel tornadoes, swamp glow-mushrooms, desert-glass prism obelisks,
 * curved barbed sea anchors, and translucent deep-sea water meniscus domes).
 */
final class SculptedVfxProps {
    private SculptedVfxProps() {}

    /** Helper: tapered N-sided 3D frustum/cylinder band between y0 (radius r0) and y1 (radius r1). */
    static void frustumBand(GpuSkillFx.Geometry g, Vec3 base, int sides,
                            double y0, double r0, double y1, double r1,
                            double rotOffset, int botRgb, int topRgb, double alpha, int mat) {
        if (sides < 3 || alpha < 0.01 || g.quads.size() + sides >= g.limit) return;
        for (int i = 0; i < sides; i++) {
            double a0 = rotOffset + Math.TAU * i / sides;
            double a1 = rotOffset + Math.TAU * (i + 1) / sides;
            // Subtle directional shading around the cylinder for 3D sculptural depth
            double shade = 0.78 + 0.22 * Math.cos(a0 - 0.7);
            int cBot = tint(scaleRgb(botRgb, shade), alpha);
            int cTop = tint(scaleRgb(topRgb, shade), alpha);
            Vec3 p0 = base.add(Math.cos(a0) * r0, y0, Math.sin(a0) * r0);
            Vec3 p1 = base.add(Math.cos(a1) * r0, y0, Math.sin(a1) * r0);
            Vec3 p2 = base.add(Math.cos(a1) * r1, y1, Math.sin(a1) * r1);
            Vec3 p3 = base.add(Math.cos(a0) * r1, y1, Math.sin(a0) * r1);
            g.surfaceGradient(p0, p1, p2, p3, cBot, cBot, cTop, cTop, mat);
        }
    }

    /** Helper: filled N-sided horizontal cap disc at height y. */
    static void capDisc(GpuSkillFx.Geometry g, Vec3 base, int sides, double y, double r,
                        double rotOffset, int centerRgb, int rimRgb, double alpha, int mat) {
        if (sides < 3 || r < 0.01 || alpha < 0.01 || g.quads.size() + sides >= g.limit) return;
        Vec3 c = base.add(0, y, 0);
        int cCenter = tint(centerRgb, alpha);
        int cRim = tint(rimRgb, alpha);
        for (int i = 0; i < sides; i++) {
            double a0 = rotOffset + Math.TAU * i / sides;
            double a1 = rotOffset + Math.TAU * (i + 1) / sides;
            Vec3 p0 = c.add(Math.cos(a0) * r, 0, Math.sin(a0) * r);
            Vec3 p1 = c.add(Math.cos(a1) * r, 0, Math.sin(a1) * r);
            g.surfaceGradient(c, p0, p1, c, cCenter, cRim, cRim, cCenter, mat);
        }
    }

    private static int scaleRgb(int rgb, double factor) {
        int r = (int) Math.clamp(((rgb >> 16) & 0xFF) * factor, 0, 255);
        int gr = (int) Math.clamp(((rgb >> 8) & 0xFF) * factor, 0, 255);
        int b = (int) Math.clamp((rgb & 0xFF) * factor, 0, 255);
        return (r << 16) | (gr << 8) | b;
    }

    /** #14b High-precision sculpted 3D wildflower (curved stem, twin leaves, double-ring curved petals, golden stamen). */
    static void sculptedFlower(GpuSkillFx.Geometry g, Vec3 floor, double age, double alpha) {
        double sway = 0.06 * Math.sin(age * 0.16);
        Vec3 stemMid = floor.add(sway * 0.4, 0.34, sway * 0.25);
        Vec3 bloom = floor.add(sway, 0.66, sway * 0.5);
        // Curved emerald stem + twin angled leaves
        g.line(floor, stemMid, 0.065, tint(0x286E2E, alpha * 0.96));
        g.line(stemMid, bloom, 0.055, tint(0x46A844, alpha * 0.96));
        for (int s : new int[]{-1, 1}) {
            Vec3 lBase = floor.lerp(stemMid, 0.65);
            Vec3 lMid = lBase.add(s * 0.24, 0.12, s * 0.08);
            Vec3 lTip = lBase.add(s * 0.42, 0.06, s * 0.14);
            Vec3 lW = new Vec3(0, 0.08, s * -0.10);
            g.surfaceGradient(lBase, lMid.add(lW), lTip, lMid.subtract(lW),
                    tint(0x1E5E24, alpha), tint(0x4CC244, alpha), tint(0x88EC68, alpha), tint(0x2A7A30, alpha), 0);
        }
        // 8 curved outer petals + 4 inner upright petals
        int petals = 8;
        for (int i = 0; i < petals; i++) {
            double ang = i * Math.TAU / petals + age * 0.03;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            Vec3 pMid = bloom.add(dir.scale(0.24)).add(0, 0.06, 0);
            Vec3 pTip = bloom.add(dir.scale(0.42)).add(0, -0.02, 0);
            int baseCol = (i % 2 == 0) ? 0xFFB830 : 0xFFE05A;
            int tipCol = (i % 2 == 0) ? 0xFFF29C : 0xFFFDF0;
            g.surfaceGradient(bloom, pMid.add(side.scale(0.11)), pTip, pMid.subtract(side.scale(0.11)),
                    tint(baseCol, alpha * 0.96), tint(tipCol, alpha * 0.96), tint(tipCol, alpha * 0.92), tint(baseCol, alpha * 0.96), 0);
        }
        // Raised golden pollen stamen dome + floating pollen glow
        capDisc(g, bloom, 6, 0.04, 0.14, age * 0.08, 0xFF8C14, 0xFFD848, alpha * 0.96, 2);
        crystal(g, bloom.add(0, 0.18 + 0.06 * Math.sin(age * 0.25), 0), 0.085, 0.12, 0xFFF6AA, alpha * 0.92, 2);
        shockRing(g, floor.add(0, 0.03, 0), 0.72, 0.045, 0xFFE878, 0x76C44E, alpha * 0.65, 18);
    }

    /** #14b High-precision 6-sided tiered hexagonal honeycomb Beehive Lantern with dripping honey. */
    static void sculptedBeehive(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        double ripen = Math.clamp(age / 100.0, 0.35, 1.0);
        double scale = 0.75 + 0.35 * ripen;
        double rot = age * 0.04;
        // 3 sculpted hexagonal tiers creating a rounded tapered golden beehive silhouette
        frustumBand(g, floor, 6, 0.08, 0.30 * scale, 0.36 * scale, 0.44 * scale, rot, 0x78440E, 0xC87A18, alpha * 0.96, 0);
        frustumBand(g, floor, 6, 0.36 * scale, 0.44 * scale, 0.68 * scale, 0.46 * scale, rot, 0xC87A18, 0xF2B228, alpha * 0.96, 0);
        frustumBand(g, floor, 6, 0.68 * scale, 0.46 * scale, 0.94 * scale, 0.24 * scale, rot, 0xE8A420, 0xFFE46A, alpha * 0.96, 0);
        capDisc(g, floor, 6, 0.94 * scale, 0.24 * scale, rot, 0xFFF4A8, 0xF0AC24, alpha * 0.96, 0);
        // Glowing golden honey seam bands + dark entrance arch + dripping amber drops
        g.ring(floor.add(0, 0.36 * scale, 0), UP, 0.45 * scale, 0.045, tint(0xFFF098, alpha * 0.88), 12);
        g.ring(floor.add(0, 0.68 * scale, 0), UP, 0.47 * scale, 0.045, tint(0xFFF6B8, alpha * 0.92), 12);
        for (int i = 0; i < 3; i++) {
            double ang = rot + i * Math.TAU / 3.0;
            double drop = (age * 0.07 + i * 0.33) % 1.0;
            Vec3 drip = floor.add(Math.cos(ang) * 0.36 * scale, 0.50 * scale * (1.0 - drop), Math.sin(ang) * 0.36 * scale);
            crystal(g, drip, 0.065, 0.11, 0xFFE052, alpha * Math.sin(drop * Math.PI), 2);
        }
        shockRing(g, floor.add(0, 0.04, 0), radius * (0.72 + 0.28 * ripen), 0.065, 0xFFF4A6, 0xE69E22, alpha * 0.82, 24);
    }

    /** #27b High-precision 8-sided wrought-iron Witch's Cauldron with legs, fire embers & swirling bubbling brew. */
    static void sculptedCauldron(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        // 1. Glowing firewood & crimson-orange hearth fire directly under cauldron
        capDisc(g, floor, 8, 0.05, 0.66, age * 0.08, 0xFF6B18, 0x5A1608, alpha * 0.90, 2);
        for (int f = 0; f < 4; f++) {
            double ang = f * Math.PI / 2.0 + 0.4;
            Vec3 legTop = floor.add(Math.cos(ang) * 0.56, 0.32, Math.sin(ang) * 0.56);
            Vec3 legBot = floor.add(Math.cos(ang) * 0.72, 0.02, Math.sin(ang) * 0.72);
            g.line(legTop, legBot, 0.11, tint(0x1B1822, alpha * 0.98));
        }
        // 2. Sculpted 8-sided curved iron kettle belly + neck + thick flared lip rim
        frustumBand(g, floor, 8, 0.18, 0.52, 0.56, 0.82, 0.2, 0x16141C, 0x2A2536, alpha * 0.98, 0);
        frustumBand(g, floor, 8, 0.56, 0.82, 0.94, 0.70, 0.2, 0x2A2536, 0x3D344E, alpha * 0.98, 0);
        frustumBand(g, floor, 8, 0.94, 0.70, 1.08, 0.80, 0.2, 0x3A3248, 0x62507C, alpha * 0.98, 0);
        g.ring(floor.add(0, 1.08, 0), UP, 0.78, 0.085, tint(0x7E64A8, alpha * 0.95), 16);
        // 3. Swirling glowing emerald-violet bubbling cauldron brew surface + rising popping bubbles!
        capDisc(g, floor, 8, 0.98, 0.72, age * 0.15, 0xB8FF70, 0x48D858, alpha * 0.96, 2);
        g.ring(floor.add(0, 1.00, 0), UP, 0.45 + 0.08 * Math.sin(age * 0.3), 0.055, tint(0xE8FFA8, alpha * 0.90), 16);
        for (int b = 0; b < 6; b++) {
            double k = (age * 0.075 + b * 0.17) % 1.0;
            double ang = b * Math.TAU / 6.0 + age * 0.12;
            double br = 0.22 + 0.38 * ((b * 0.41) % 1.0);
            Vec3 bp = floor.add(Math.cos(ang) * br, 0.98 + k * 1.15, Math.sin(ang) * br);
            double sz = (0.09 + 0.06 * (b % 2)) * Math.sin(k * Math.PI);
            crystal(g, bp, sz, sz, b % 2 == 0 ? 0xA8FF72 : 0xD488FF, alpha * 0.92, 2);
        }
        // 4. Alchemical cauldron AoE zone runes & concentric simmering waves
        shockRing(g, floor.add(0, 0.05, 0), radius, 0.12, 0xD8A2FF, 0x6A32CC, alpha * 0.78, 36);
        g.ring(floor.add(0, 0.08, 0), UP, radius * (0.28 + 0.72 * ((age * 0.035) % 1.0)), 0.065,
                tint(0x88F274, alpha * 0.56), 28);
    }

    /** #36c High-precision sculpted 3D Phantom War Saddle (curved seat, pommel, cantle, twin stirrups, soul lantern). */
    static void sculptedPhantomSaddle(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        double bob = 0.12 * Math.sin(age * 0.22);
        double yaw = age * 0.05;
        Vec3 fwd = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
        Vec3 seat = floor.add(0, 0.74 + bob, 0);
        // Sculpted curved dark leather & spectral bone saddle tree (seat + raised pommel + swept rear cantle)
        fistBox(g, seat, fwd, side, UP, 0.42, 0.34, 0.12, 0x1A2226, 0x3C2C24, 0x66FFE0, alpha * 0.96);
        fistBox(g, seat.add(fwd.scale(0.36)).add(0, 0.16, 0), fwd, side, UP, 0.14, 0.26, 0.22, 0x142628, 0x36645E, 0x8CFFF0, alpha * 0.96);
        fistBox(g, seat.subtract(fwd.scale(0.38)).add(0, 0.22, 0), fwd, side, UP, 0.15, 0.32, 0.26, 0x142628, 0x2C5452, 0x76F6DE, alpha * 0.96);
        // Twin hanging forged-iron stirrup straps & rings on left & right sides
        for (int s : new int[]{-1, 1}) {
            Vec3 strapTop = seat.add(side.scale(s * 0.34));
            Vec3 stirrup = strapTop.add(side.scale(s * 0.08)).add(0, -0.44, 0);
            g.line(strapTop, stirrup, 0.048, tint(0x4ADBC4, alpha * 0.94));
            g.ring(stirrup, side, 0.13, 0.036, tint(0xC6FFF6, alpha * 0.95), 10);
        }
        // Hovering Soul-Flame Lantern Crystal above front pommel + rotating pickup halo
        Vec3 lantern = seat.add(fwd.scale(0.36)).add(0, 0.56, 0);
        crystal(g, lantern, 0.18, 0.28, 0x72FFE6, alpha * 0.98, 2);
        g.ring(lantern, UP, 0.28, 0.038, tint(0xE0FFFA, alpha * 0.90), 14);
        shockRing(g, floor.add(0, 0.05, 0), radius, 0.08, 0x9CFFF0, 0x2AA89A, alpha * 0.80, 32);
        g.ring(floor.add(0, 0.08, 0), UP, radius * 0.48, 0.045, tint(0xC8FFF8, alpha * 0.68), 22);
    }

    /** #23a High-precision sculpted 3D Pale Oak Creaking Heart Shrine (4 grooved bark ribs, glowing resin eye, gnarled roots). */
    static void sculptedCreakingHeart(GpuSkillFx.Geometry g, Vec3 floor, double age, double alpha) {
        double beat = 0.20 + 0.08 * Math.sin(age * 0.42);
        Vec3 core = floor.add(0, 0.68, 0);
        // 4 splayed gnarled pale-oak root claws gripping the ground + 4 vertical bark ribs framing an open hollow cavity
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2.0 + 0.785;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            // Bark pillar rib
            Vec3 ribPos = floor.add(dir.scale(0.26)).add(0, 0.64, 0);
            fistBox(g, ribPos, dir, side, UP, 0.13, 0.13, 0.62, 0x2C2A28, 0x5C5852, 0x948E84, alpha * 0.98);
            // Splayed gnarled root claw
            Vec3 rootKnee = floor.add(dir.scale(0.56)).add(0, 0.22, 0);
            Vec3 rootTip = floor.add(dir.scale(0.95)).add(0, 0.02, 0);
            g.line(floor.add(dir.scale(0.24)).add(0, 0.26, 0), rootKnee, 0.10, tint(0x4E4A44, alpha * 0.96));
            g.line(rootKnee, rootTip, 0.075, tint(0x36322E, alpha * 0.94));
        }
        // Top pale-oak crown cap
        capDisc(g, floor, 8, 1.28, 0.36, 0.39, 0x6A645C, 0x3A3632, alpha * 0.96, 0);
        // Blazing pulsing amber-orange resin heart crystal + glowing vertical fissure slit inside the hollow cavity!
        crystal(g, core, beat, beat * 1.65, 0xFF8C1E, alpha, 2);
        crystal(g, core, beat * 0.55, beat * 1.15, 0xFFF2AA, alpha, 2);
        g.line(core.add(0, -0.30, 0), core.add(0, 0.30, 0), 0.055, tint(0xFFF8D0, alpha));
        shockRing(g, floor.add(0, 0.04, 0), 1.05, 0.065, 0xFFA842, 0x4A3A28, alpha * 0.78, 22);
    }

    /** #33b High-precision earth-emerging beveled Crying Obsidian Tower Wall (Giant W — single center rear grip held one-handed!). */
    static void sculptedObsidianGate(GpuSkillFx.Geometry g, Vec3 feet, Vec3 fwd, Vec3 side,
                                     double halfW, double age, double alpha) {
        double emerge = easeOut(unit(age / 5.0));
        double h = 2.45 * emerge;
        // Positioned at 1.06m so rear face sits at 0.84m (clean clearance, ZERO hand clipping through front face!)
        Vec3 center = feet.add(fwd.scale(1.06));
        // Single prominent forged golden-iron center grip handle ("握手") bolted onto the Giant-facing rear center!
        Vec3 rearCenter = center.subtract(fwd.scale(0.24));
        Vec3 gripTop = rearCenter.subtract(fwd.scale(0.18)).add(0, 1.56 * emerge, 0);
        Vec3 gripBot = rearCenter.subtract(fwd.scale(0.18)).add(0, 1.04 * emerge, 0);
        g.line(gripBot, gripTop, 0.095, tint(0xF0C258, alpha * 0.98));
        g.line(gripTop, rearCenter.add(0, 1.56 * emerge, 0), 0.085, tint(0x3B2852, alpha * 0.98));
        g.line(gripBot, rearCenter.add(0, 1.04 * emerge, 0), 0.085, tint(0x3B2852, alpha * 0.98));
        fistBox(g, rearCenter.add(0, 1.30 * emerge, 0), fwd, side, UP, 0.06, 0.16, 0.34 * emerge,
                0x1A1228, 0x3E2C56, 0xD8A84C, alpha * 0.96);
        // 5 sculpted beveled obsidian monolith panels with glowing purple crying-obsidian veins!
        for (int i = -2; i <= 2; i++) {
            double frac = i / 2.0;
            double colH = h * (1.0 - 0.14 * Math.abs(frac));
            Vec3 base = center.add(side.scale(frac * halfW * 0.82)).add(0, colH * 0.5, 0);
            fistBox(g, base, fwd, side, UP, 0.24, halfW * 0.21, colH * 0.5,
                    0x100B1C, 0x221638, 0x9E5CFF, alpha * 0.95);
            // Glowing crying-obsidian amethyst vein zigzagging down each obsidian pillar
            Vec3 top = base.add(0, colH * 0.42, 0).add(fwd.scale(0.26));
            Vec3 mid = base.add(side.scale(0.08 * (i % 2 == 0 ? 1 : -1))).add(fwd.scale(0.26));
            Vec3 bot = base.add(0, -colH * 0.38, 0).add(fwd.scale(0.26));
            g.line(top, mid, 0.055, tint(0xBA72FF, alpha * 0.92));
            g.line(mid, bot, 0.045, tint(0xE8C4FF, alpha * 0.90));
        }
        // Forged golden-iron crest brace along top & base
        Vec3 l0 = center.subtract(side.scale(halfW)), r0 = center.add(side.scale(halfW));
        g.line(l0.add(0, 0.08, 0), r0.add(0, 0.08, 0), 0.09, tint(0x9C5EFF, alpha * 0.88));
        g.line(l0.add(0, h, 0), r0.add(0, h, 0), 0.10, tint(0xF6C86A, alpha * 0.94));
        if (age < 8) {
            shockRing(g, center.add(0, 0.06, 0), halfW * 1.1 * emerge, 0.16, 0xD8A8FF, 0x281844, alpha * (1.0 - age / 8.0), 22);
        }
    }

    /**
     * #12b Multi-material intricate 3D Bio-Alchemical Venom Gland Contraption (多组件精巧毒囊机关匣):
     * - 4 articulated dark-obsidian chitin anchor legs with bronze-bone pins gripping cracked stone,
     * - Faceted obsidian-slate lower calyx shell with amber-gold warning runes,
     * - Translucent pulsing emerald-jade bio-venom sac cradled inside 4 curved ivory-bone ribs,
     * - Articulated dorsal spinneret turret head with 4 ruby/amber spider ocelli & micro-chelicerae,
     * - Realistic 3-shot compression/recoil & pressurized venom-spit firing animation when popped!
     */
    static void sculptedVenomBox(GpuSkillFx.Geometry g, Vec3 floor, double triggerRadius, boolean popped,
                                 boolean stealth, double age, double alpha) {
        double a = stealth ? alpha * 0.44 : alpha * 0.96;
        int obsidianDark = 0x161A22, obsidianMid = 0x28303D, bronzePin = 0xC8A86B;
        int boneIvory = 0xE2DAC4, boneShadow = 0x8C826E;
        int venomDeep = 0x0E5E2C, venomBright = 0x38F27E, amberEye = 0xFFB838, rubyEye = 0xFF3E58;

        // 1. 4 Articulated Chitin Anchor Claws & Bronze Joint Pins gripping the ground
        for (int i = 0; i < 4 && g.quads.size() + 18 < g.limit; i++) {
            double ang = i * (Math.PI * 0.5) + 0.785 + (popped ? 0.0 : age * 0.012);
            Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 side = rightOf(radial);
            Vec3 hip = floor.add(radial.scale(0.30)).add(0, 0.14, 0);
            Vec3 knee = floor.add(radial.scale(0.48)).add(0, 0.28, 0);
            Vec3 clawTip = floor.add(radial.scale(0.62)).add(0, 0.02, 0);
            fistBox(g, hip.lerp(knee, 0.5), radial, side, UP, 0.12, 0.048, 0.052, obsidianDark, obsidianMid, bronzePin, a);
            spear(g, knee, clawTip, 0.42, obsidianDark, obsidianMid, boneIvory, bronzePin, a);
            crystal(g, knee, 0.042, 0.048, bronzePin, a * 0.95, 1);
        }

        // 2. Faceted Obsidian-Slate Armored Base Calyx + Amber Bio-Hazard Trim Ring
        frustumBand(g, floor, 8, 0.03, 0.28, 0.22, 0.38, 0.2, obsidianDark, obsidianMid, a, 0);
        g.ring(floor.add(0, 0.22, 0), UP, 0.39, 0.032, tint(bronzePin, a * 0.92), 16);

        if (!popped) {
            // Armed / Dormant state: Breathing translucent emerald venom sac inside 4 closed ivory-bone ribs + iris cap!
            double breath = 1.0 + 0.09 * Math.sin(age * 0.24);
            frustumBand(g, floor, 8, 0.20, 0.32 * breath, 0.42, 0.22 * breath, -age * 0.03, venomDeep, venomBright, a * 0.86, 2);
            for (int rIdx = 0; rIdx < 4 && g.quads.size() + 14 < g.limit; rIdx++) {
                double ang = rIdx * (Math.PI * 0.5) + 0.39;
                Vec3 rDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                matteBoneStake(g, floor.add(rDir.scale(0.36)).add(0, 0.18, 0),
                        UP.subtract(rDir.scale(0.46)).normalize(), 0.34, 0.052, boneIvory, boneShadow, a);
            }
            capDisc(g, floor, 8, 0.45, 0.24, age * 0.02, obsidianMid, bronzePin, a, 0);
            for (int s : new int[]{-1, 1}) {
                crystal(g, floor.add(s * 0.10, 0.47, 0.18), 0.045, 0.045, rubyEye, a, 2);
                crystal(g, floor.add(s * 0.16, 0.45, 0.12), 0.035, 0.035, amberEye, a, 2);
            }
            if (!stealth) {
                g.ring(floor.add(0, 0.035, 0), UP, triggerRadius, 0.038, tint(amberEye, a * 0.48), 28);
            }
        } else {
            // 3. Popped Active Turret State: Synchronized 9-tick (0.45s) Venom-Sac Compression & Nozzle Recoil Spit Animation!
            double shotCycle = (age % 9.0) / 9.0; // 0..1 every 0.45s matching server 3-dart cadence!
            // Swells 0..0.22 -> violently compresses & recoils at 0.22..0.45 -> recovers 0.45..1.0
            double swell = shotCycle < 0.22 ? (shotCycle / 0.22) : 0.0;
            double fireSnap = (shotCycle >= 0.22 && shotCycle < 0.52)
                    ? Math.sin(((shotCycle - 0.22) / 0.30) * Math.PI) : 0.0;

            // Open splayed ivory-bone rib petals around the pumping emerald venom gland
            double sacSquashXZ = 1.0 + 0.18 * swell + 0.26 * fireSnap;
            double sacHeight = 0.52 + 0.10 * swell - 0.16 * fireSnap;
            frustumBand(g, floor, 8, 0.20, 0.34 * sacSquashXZ, sacHeight, 0.24 * sacSquashXZ, age * 0.08, venomDeep, venomBright, alpha * 0.92, 2);
            for (int rIdx = 0; rIdx < 4 && g.quads.size() + 14 < g.limit; rIdx++) {
                double ang = rIdx * (Math.PI * 0.5) + 0.39;
                Vec3 rDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                matteBoneStake(g, floor.add(rDir.scale(0.36)).add(0, 0.20, 0),
                        UP.add(rDir.scale(0.42 + 0.18 * fireSnap)).normalize(), 0.42, 0.055, boneIvory, boneShadow, alpha);
            }

            // Articulated Spinneret Turret Head & Recoiling Barrel Nozzle
            double yaw = age * 0.22;
            Vec3 aimFwd = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
            Vec3 aimSide = rightOf(aimFwd);
            Vec3 turretPos = floor.add(0, sacHeight + 0.24 - 0.10 * fireSnap, 0).subtract(aimFwd.scale(0.11 * fireSnap));
            g.line(floor.add(0, 0.24, 0), turretPos, 0.095, tint(obsidianMid, alpha * 0.96));
            fistBox(g, turretPos, aimFwd, aimSide, UP, 0.20, 0.18, 0.14, obsidianDark, obsidianMid, bronzePin, alpha);
            // Pressurized spinneret nozzle barrel + twin snapping micro-chelicerae
            Vec3 nozzleTip = turretPos.add(aimFwd.scale(0.34 - 0.08 * fireSnap)).add(0, 0.03, 0);
            spear(g, turretPos.add(aimFwd.scale(0.10)), nozzleTip, 0.48, obsidianDark, boneShadow, boneIvory, venomBright, alpha);
            for (int s : new int[]{-1, 1}) {
                Vec3 fangBase = turretPos.add(aimFwd.scale(0.16)).add(aimSide.scale(s * (0.15 + 0.06 * fireSnap)));
                Vec3 fangTip = nozzleTip.add(aimSide.scale(s * (0.05 + 0.08 * fireSnap))).add(aimFwd.scale(0.08));
                spear(g, fangBase, fangTip, 0.30, obsidianDark, boneIvory, venomBright, 0xECFFD8, alpha);
                crystal(g, turretPos.add(aimFwd.scale(0.12)).add(aimSide.scale(s * 0.12)).add(0, 0.12, 0), 0.052, 0.052, rubyEye, alpha, 2);
                crystal(g, turretPos.add(aimFwd.scale(0.05)).add(aimSide.scale(s * 0.16)).add(0, 0.09, 0), 0.038, 0.038, amberEye, alpha, 2);
            }
            // Muzzle venom-spit burst & pressurized aerosol ring on every shot!
            if (fireSnap > 0.08) {
                g.ring(nozzleTip, aimFwd, 0.14 + 0.26 * (1.0 - fireSnap), 0.038, tint(0xB8FF7C, alpha * fireSnap), 12);
                for (int d = -1; d <= 1; d++) {
                    Vec3 spray = nozzleTip.add(aimFwd.scale(0.45 * fireSnap)).add(aimSide.scale(d * 0.12 * fireSnap));
                    g.line(nozzleTip, spray, 0.034, tint(venomBright, alpha * fireSnap * 0.94));
                }
            }
            g.ring(floor.add(0, 0.05, 0), UP, triggerRadius * (0.88 + 0.12 * fireSnap), 0.055, tint(venomBright, alpha * 0.62), 26);
        }
    }

    /** #21 High-precision faceted 3D Purpur & Amethyst Shulker Turret Shell (bowl, hovering lid, spinning amethyst prism). */
    static void sculptedShulkerTurret(GpuSkillFx.Geometry g, Vec3 at, double radius, double age, double alpha) {
        double hover = 0.14 * Math.sin(age * 0.22);
        double rot = age * 0.08;
        Vec3 base = at.add(0, -0.35 + hover, 0);
        // Sculpted lower Purpur shell bowl + hovering open upper Purpur cap
        frustumBand(g, base, 6, 0.0, 0.38, 0.26, 0.44, rot, 0x4A266A, 0x8A52B8, alpha * 0.96, 0);
        capDisc(g, base, 6, 0.0, 0.38, rot, 0x3A1C54, 0x6A3A94, alpha * 0.94, 0);
        double lidY = 0.46 + 0.08 * Math.sin(age * 0.32);
        frustumBand(g, base, 6, lidY, 0.44, lidY + 0.26, 0.32, -rot * 1.3, 0x7A44AC, 0xB87CF0, alpha * 0.96, 0);
        capDisc(g, base, 6, lidY + 0.26, 0.32, -rot * 1.3, 0xE2BAFF, 0x9A5EE0, alpha * 0.96, 0);
        // Blazing internal faceted Amethyst Core crystal + orbiting crystal motes
        Vec3 core = base.add(0, 0.38, 0);
        crystal(g, core, 0.20, 0.30, 0xF4D6FF, alpha, 2);
        g.ring(core, new Vec3(Math.sin(age * 0.16), 0.72, Math.cos(age * 0.16)).normalize(), 0.62, 0.042, tint(0xD896FF, alpha * 0.88), 20);
        shockRing(g, at.add(0, -0.82, 0), Math.max(0.85, radius), 0.055, 0xE6BFFF, 0x8A42D8, alpha * 0.68, 24);
    }

    /** #22b High-precision advancing 3D Funnel Tornado for Breeze R (stacked widening spiral eddies + helical gale ribbons). */
    static void sculptedFunnelTornado(GpuSkillFx.Geometry g, Vec3 start, Vec3 fwd, Vec3 side,
                                      double len, double age, double alpha) {
        // Advancing funnel travels 0 -> len over ~0.65s (13 ticks), then lingering miniature whirlwinds drift down corridor
        double funnelFrac = unit(age / 13.0);
        Vec3 funnelBase = start.add(fwd.scale(len * funnelFrac));
        // 1. Subtle wind-streak slipstream lines along the 3.8m gale corridor (NO rectangular highlight box!)
        for (int st = -1; st <= 1; st++) {
            double shift = ((age * 0.09 + (st + 1) * 0.33) % 1.0);
            Vec3 p0 = start.add(fwd.scale(len * Math.max(0, shift - 0.28))).add(side.scale(st * 1.25)).add(0, 0.28 + Math.abs(st) * 0.22, 0);
            Vec3 p1 = start.add(fwd.scale(len * shift)).add(side.scale(st * 1.25)).add(0, 0.34 + Math.abs(st) * 0.22, 0);
            g.line(p0, p1, 0.085, tint(0xA6F4FF, alpha * 0.62));
        }
        // 2. Towering spinning 3D Funnel Tornado (7 widening tilted rings + 3 helical wind ribbons!)
        double funnelAlpha = alpha * (age < 26 ? 1.0 : Math.max(0.25, 1.0 - (age - 26) / 34.0));
        for (int tier = 0; tier < 7; tier++) {
            double hf = tier / 6.0;
            double r = 0.42 + 1.55 * Math.pow(hf, 1.25);
            double wobble = 0.22 * hf;
            Vec3 ringCenter = funnelBase.add(Math.cos(age * 0.45 + tier * 0.9) * wobble, 0.14 + hf * 3.1, Math.sin(age * 0.45 + tier * 0.9) * wobble);
            Vec3 tiltAxis = new Vec3(Math.sin(age * 0.3 + tier) * 0.18, 1.0, Math.cos(age * 0.3 + tier) * 0.18).normalize();
            g.ring(ringCenter, tiltAxis, r, 0.095 + 0.06 * hf, tint(tier % 2 == 0 ? 0xE6FFFF : 0x76E8FF, funnelAlpha * (0.90 - 0.18 * hf)), 18);
        }
        for (int helix = 0; helix < 3; helix++) {
            Vec3 prev = null;
            for (int k = 0; k <= 8; k++) {
                double hf = k / 8.0;
                double ang = helix * Math.TAU / 3.0 + hf * 4.8 + age * 0.48;
                double r = 0.38 + 1.50 * Math.pow(hf, 1.2);
                Vec3 pt = funnelBase.add(Math.cos(ang) * r, 0.12 + hf * 3.2, Math.sin(ang) * r);
                if (prev != null) g.line(prev, pt, 0.085, tint(0xF0FFFF, funnelAlpha * 0.88));
                prev = pt;
            }
        }
        shockRing(g, funnelBase.add(0, 0.08, 0), 1.85, 0.16, 0xECFFFF, 0x5CE0FF, funnelAlpha * 0.88, 24);
    }

    /** #20a High-precision translucent Deep-Sea High-Pressure Water Meniscus Dome (Elder Guardian E — NO wireframe spiderweb!). */
    static void sculptedDeepSeaDome(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        // Layered curved translucent abyssal-teal water dome skirt + shimmering caustic surface rings + rising sea bubbles!
        frustumBand(g, floor, 16, 0.04, radius, radius * 0.28, radius * 0.92, age * 0.025, 0x0E5262, 0x26A8B8, alpha * 0.30, 2);
        frustumBand(g, floor, 16, radius * 0.28, radius * 0.92, radius * 0.52, radius * 0.64, -age * 0.02, 0x26A8B8, 0x76F4F0, alpha * 0.22, 2);
        capDisc(g, floor, 16, radius * 0.52, radius * 0.64, age * 0.02, 0x9EFFF8, 0x36BCC8, alpha * 0.16, 2);
        // Rippling water-pressure floor caustics
        shockRing(g, floor.add(0, 0.06, 0), radius, 0.14, 0xC8FFF8, 0x1E8C9E, alpha * 0.86, 36);
        double pulse = (age * 0.035) % 1.0;
        g.ring(floor.add(0, 0.08, 0), UP, radius * (0.25 + 0.72 * pulse), 0.07, tint(0x98FFF4, alpha * (1.0 - pulse) * 0.75), 28);
        // Slow-rising underwater bubbles suspended in high-pressure stasis
        for (int b = 0; b < 8; b++) {
            double k = (age * 0.03 + b * 0.125) % 1.0;
            double ang = b * Math.TAU / 8.0 + age * 0.04;
            double br = radius * (0.32 + 0.52 * ((b * 0.37) % 1.0));
            Vec3 bp = floor.add(Math.cos(ang) * br, 0.12 + k * radius * 0.45, Math.sin(ang) * br);
            crystal(g, bp, 0.095, 0.095, 0xD8FFFC, alpha * Math.sin(k * Math.PI) * 0.88, 2);
        }
    }

    /** #28 Bogged: High-precision 3D MC Swamp Glow-Mushroom (curved pale stalk, spotted glowing dome cap, underside gills). */
    static void sculptedGlowMushroom(GpuSkillFx.Geometry g, Vec3 floor, double scale, double age, double alpha) {
        double bob = 0.04 * Math.sin(age * 0.18);
        // Pale-olive mushroom stalk
        frustumBand(g, floor, 6, 0.0, 0.14 * scale, 0.46 * scale, 0.11 * scale, 0.2, 0x54644A, 0xA8C294, alpha * 0.96, 0);
        // Bioluminescent spotted mushroom cap dome (2 sculpted tiers + cap disc + glowing lime underside gills)
        frustumBand(g, floor, 8, 0.44 * scale + bob, 0.52 * scale, 0.66 * scale + bob, 0.38 * scale, age * 0.03,
                0x2A7836, 0x62DE4E, alpha * 0.96, 0);
        frustumBand(g, floor, 8, 0.66 * scale + bob, 0.38 * scale, 0.78 * scale + bob, 0.14 * scale, age * 0.03,
                0x62DE4E, 0xB8FF78, alpha * 0.96, 0);
        capDisc(g, floor, 8, 0.78 * scale + bob, 0.14 * scale, age * 0.03, 0xE6FFB4, 0x8CF260, alpha * 0.96, 2);
        g.ring(floor.add(0, 0.44 * scale + bob, 0), UP, 0.48 * scale, 0.06, tint(0xB4FF82, alpha * 0.85), 16);
        // Glowing bioluminescent spore spots & floating spores
        for (int i = 0; i < 4; i++) {
            double ang = i * Math.PI / 2.0 + 0.4 + age * 0.03;
            Vec3 spot = floor.add(Math.cos(ang) * 0.34 * scale, 0.62 * scale + bob, Math.sin(ang) * 0.34 * scale);
            crystal(g, spot, 0.075 * scale, 0.055 * scale, 0xEEFFC4, alpha, 2);
        }
    }

    /** #28 Parched W: Translucent 6-sided faceted Desert-Glass Prism Obelisk rising out of the sand! */
    static void sculptedGlassObelisk(GpuSkillFx.Geometry g, Vec3 floor, double age, double alpha) {
        double emerge = easeOut(unit(age / 5.0));
        double h = 2.15 * emerge;
        double rot = age * 0.03;
        // Faceted golden-amber translucent glass prism tower + pointed pyramid apex + glowing solar core!
        frustumBand(g, floor, 6, 0.0, 0.56, h * 0.76, 0.38, rot, 0xC46818, 0xFFB842, alpha * 0.68, 2);
        frustumBand(g, floor, 6, h * 0.76, 0.38, h, 0.03, rot, 0xFFD262, 0xFFF8C4, alpha * 0.86, 2);
        // Internal blazing solar prism core
        crystal(g, floor.add(0, h * 0.46, 0), 0.18, h * 0.34, 0xFFF4B0, alpha * 0.96, 2);
        // Golden refraction edge ribs + mirage heat-haze ground rings
        for (int i = 0; i < 6; i++) {
            double ang = rot + Math.TAU * i / 6.0;
            g.line(floor.add(Math.cos(ang) * 0.56, 0.04, Math.sin(ang) * 0.56),
                    floor.add(Math.cos(ang) * 0.38, h * 0.76, Math.sin(ang) * 0.38), 0.038, tint(0xFFF09A, alpha * 0.90));
        }
        shockRing(g, floor.add(0, 0.05, 0), 1.65, 0.08, 0xFFE88C, 0xE67E22, alpha * 0.76, 26);
    }

    /** #37a High-precision sculpted curved Barbed Sea Anchor Head (Zombie Nautilus Q). */
    static void sculptedAnchorHead(GpuSkillFx.Geometry g, Vec3 tip, Vec3 fwd, Vec3 side, double alpha) {
        Vec3 stock = tip.subtract(fwd.scale(0.62));
        Vec3 crown = tip.subtract(fwd.scale(0.14));
        // Heavy central anchor shank + iron crossbar stock
        g.line(stock, tip, 0.11, tint(0x22444C, alpha * 0.96));
        g.line(stock, tip, 0.045, tint(0x9EFFF5, alpha * 0.92));
        g.line(stock.subtract(side.scale(0.36)), stock.add(side.scale(0.36)), 0.075, tint(0x6E5640, alpha * 0.96));
        // Twin curved hooked anchor flukes with sharp glowing barbs
        for (int s : new int[]{-1, 1}) {
            Vec3 elbow = crown.add(side.scale(s * 0.42)).subtract(fwd.scale(0.12));
            Vec3 barb = tip.add(side.scale(s * 0.52)).subtract(fwd.scale(0.46));
            g.line(crown, elbow, 0.09, tint(0x28626C, alpha * 0.96));
            g.line(elbow, barb, 0.075, tint(0x6CECE4, alpha * 0.96));
            crystal(g, barb, 0.085, 0.14, 0xD2FFFA, alpha, 2);
        }
    }

    /**
     * Drowned E: High-precision sculpted 3D Abyssal Sea-Wraith Phantom (swirling hydro-cloak skirt,
     * layered coral-armored ribcage & spiked pauldrons, hooded skull with luminous eyes & gill fins,
     * pulsing turquoise core heart, and outstretched arms brandishing a glowing 3-pronged phantom trident).
     */
    static void sculptedDrownedWraith(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double alpha) {
        double bob = 0.09 * Math.sin(age * 0.24);
        Vec3 base = floor.add(0, bob, 0);
        // 1. Swirling 2-tier abyssal tidal pedestal + outer foam wake ring
        frustumBand(g, floor, 12, 0.02, 1.05, 0.28, 0.52, age * 0.18, 0x0A343C, 0x2CE0D6, alpha * 0.62, 2);
        shockRing(g, floor.add(0, 0.04, 0), 1.24, 0.09, 0xB8FFF8, 0x1A8C8E, alpha * 0.84, 26);

        // 2. Undulating 8-ribbon tattered sea-kelp spectral lower cloak rising to waist
        frustumBand(g, base, 8, 0.16, 0.56, 0.78, 0.30, -age * 0.08, 0x093B42, 0x1E9FA0, alpha * 0.74, 2);
        for (int i = 0; i < 8; i++) {
            double ang = -age * 0.10 + Math.TAU * i / 8.0;
            double sway = 0.08 * Math.sin(age * 0.32 + i * 1.4);
            Vec3 rDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 perp = rightOf(rDir).scale(0.085);
            Vec3 top = base.add(rDir.scale(0.28)).add(0, 0.80, 0);
            Vec3 bot = base.add(rDir.scale(0.58 + sway)).add(0, 0.08 + 0.06 * Math.cos(age * 0.28 + i), 0);
            int stripCol = (i % 2 == 0) ? tint(0x16686C, alpha * 0.84) : tint(0x46F0E4, alpha * 0.68);
            g.surface(top.subtract(perp), top.add(perp), bot.add(perp.scale(0.45)), bot.subtract(perp.scale(0.45)), stripCol, 2);
        }

        // 3. Layered armored spectral torso + ribcage facets + pulsing drowned heart crystal
        frustumBand(g, base, 8, 0.76, 0.28, 1.34, 0.36, Math.atan2(fwd.z, fwd.x), 0x0D484E, 0x2FD2CA, alpha * 0.86, 0);
        frustumBand(g, base, 8, 0.82, 0.31, 1.30, 0.39, Math.atan2(fwd.z, fwd.x) + 0.22, 0x1C7C7E, 0x86FFF6, alpha * 0.48, 2);
        // Glowing sternum core & 3 horizontal ghostly rib bands across the chest
        Vec3 chest = base.add(0, 1.08, 0).add(fwd.scale(0.26));
        crystal(g, chest, 0.12, 0.18, 0xB8FFF8, alpha, 2);
        for (int r = 0; r < 3; r++) {
            double ry = 0.88 + r * 0.14;
            Vec3 rc = base.add(0, ry, 0).add(fwd.scale(0.29));
            g.line(rc.subtract(side.scale(0.22)), rc.add(side.scale(0.22)), 0.032, tint(0xA4FFF4, alpha * 0.88));
        }

        // 4. Sculpted spiky coral-encrusted shoulder pauldrons & jagged dorsal kelp collar
        for (int s : new int[]{-1, 1}) {
            Vec3 sh = base.add(side.scale(s * 0.42)).add(0, 1.32, 0);
            frustumBand(g, sh.add(0, -0.10, 0), 6, 0.0, 0.22, 0.18, 0.08, s * 0.4, 0x12545A, 0x5CEAE0, alpha * 0.90, 0);
            Vec3 spike = sh.add(side.scale(s * 0.22)).add(0, 0.26, 0).subtract(fwd.scale(0.08));
            g.line(sh, spike, 0.048, tint(0x8EFFF4, alpha * 0.92));
            // Outstretched forearm + clawed phantom hand
            Vec3 elbow = sh.add(fwd.scale(0.26)).add(side.scale(s * 0.08)).add(0, -0.22, 0);
            Vec3 hand = elbow.add(fwd.scale(0.42)).add(side.scale(-s * 0.08)).add(0, 0.06, 0);
            g.line(sh, elbow, 0.085, tint(0x135E64, alpha * 0.90));
            g.line(elbow, hand, 0.070, tint(0x3EE6DC, alpha * 0.92));
            crystal(g, hand, 0.065, 0.09, 0xC6FFFA, alpha * 0.92, 2);
        }

        // 5. Sculpted hooded abyssal skull + dorsal fin crest + gill flares + twin recessed glowing eyes
        Vec3 headBase = base.add(0, 1.40, 0);
        frustumBand(g, headBase, 8, 0.0, 0.23, 0.22, 0.26, 0.2, 0x104A50, 0x2AB8B2, alpha * 0.92, 0);
        frustumBand(g, headBase, 8, 0.22, 0.26, 0.42, 0.14, 0.2, 0x1B7276, 0x74FAF0, alpha * 0.92, 0);
        capDisc(g, headBase, 8, 0.42, 0.14, 0.2, 0x98FFF6, 0x269A98, alpha * 0.90, 2);
        // Swept-back sea-hood cowl & sharp gill-fin flares
        Vec3 hoodPeak = headBase.add(0, 0.52, 0).subtract(fwd.scale(0.26));
        g.surface(headBase.add(side.scale(-0.24)).add(0, 0.34, 0), headBase.add(side.scale(0.24)).add(0, 0.34, 0),
                hoodPeak, hoodPeak, tint(0x0B363C, alpha * 0.92), 0);
        for (int s : new int[]{-1, 1}) {
            Vec3 cheek = headBase.add(side.scale(s * 0.22)).add(0, 0.18, 0);
            Vec3 finTip = cheek.add(side.scale(s * 0.24)).subtract(fwd.scale(0.16)).add(0, 0.14, 0);
            g.surface(cheek.add(0, -0.07, 0), cheek.add(0, 0.09, 0), finTip, finTip, tint(0x4AF2E6, alpha * 0.85), 2);
            // Luminous gold-cyan eyes + glowing eye trail
            Vec3 eye = headBase.add(0, 0.21, 0).add(fwd.scale(0.25)).add(side.scale(s * 0.09));
            crystal(g, eye, 0.052, 0.044, 0xFFF6B8, alpha, 2);
            g.line(eye, eye.subtract(fwd.scale(0.14)).add(side.scale(s * 0.06)).add(0, 0.04, 0), 0.024, tint(0x7CFFF4, alpha * 0.82));
        }

        // 6. Sculpted spectral 3-pronged Sea-Trident held forward in the wraith's right hand!
        Vec3 grip = base.add(0, 1.14, 0).add(fwd.scale(0.56)).add(side.scale(0.22));
        Vec3 shaftRear = grip.subtract(fwd.scale(0.85)).add(0, -0.18, 0);
        Vec3 shaftHead = grip.add(fwd.scale(0.95)).add(0, 0.22, 0);
        g.line(shaftRear, shaftHead, 0.052, tint(0x165E64, alpha * 0.94));
        g.line(shaftRear, shaftHead, 0.022, tint(0xB8FFF8, alpha * 0.95));
        Vec3 crossL = shaftHead.subtract(side.scale(0.24));
        Vec3 crossR = shaftHead.add(side.scale(0.24));
        g.line(crossL, crossR, 0.048, tint(0x52F6EC, alpha * 0.94));
        // 3 razor-pointed glowing prongs
        Vec3 prongDir = shaftHead.subtract(shaftRear).normalize();
        g.line(shaftHead, shaftHead.add(prongDir.scale(0.46)), 0.044, tint(0xE8FFFE, alpha));
        g.line(crossL, crossL.add(prongDir.scale(0.34)), 0.036, tint(0x78FFF4, alpha * 0.95));
        g.line(crossR, crossR.add(prongDir.scale(0.34)), 0.036, tint(0x78FFF4, alpha * 0.95));

        // 7. Rising bioluminescent abyssal bubbles around the wraith
        for (int i = 0; i < 5; i++) {
            double k = (age * 0.055 + i * 0.21) % 1.0;
            double ang = age * 0.14 + i * Math.TAU / 5.0;
            Vec3 bp = floor.add(Math.cos(ang) * (0.68 - 0.18 * k), 0.15 + k * 1.75, Math.sin(ang) * (0.68 - 0.18 * k));
            crystal(g, bp, 0.052, 0.052, 0xB8FFF8, alpha * Math.sin(k * Math.PI) * 0.90, 2);
        }
    }

    /**
     * Silverfish W (#1b): High-craft 3D Subterranean Fractured Stone Burrow Maw (ZERO rubber-tire ring or flat grey squares!).
     * Deep pitch-black descending bedrock sinkhole rimmed with overlapping tilted deepslate/stone slabs,
     * jagged radiating hairline cracks, faint glowing mineral dust veins, and rising cave-grit motes.
     */
    static void sculptedBurrowMaw(GpuSkillFx.Geometry g, Vec3 floor, double age, double alpha) {
        // #13b/c Step-on Earth-Cavern Sinkhole Maw: churning soil berm + 11 jagged sandstone/basalt crags + orbiting pebbles!
        capDisc(g, floor, 12, 0.016, 0.72, 0.15, 0x1A1510, 0x3D3124, alpha * 0.96, 0);
        frustumBand(g, floor, 12, 0.018, 0.68, 0.22, 0.96, 0.25, 0x2E251B, 0x6E5B44, alpha * 0.95, 0);
        for (int i = 0; i < 11 && g.quads.size() + 18 < g.limit; i++) {
            double ang = i * Math.TAU / 11.0 + (i % 3) * 0.12;
            Vec3 out = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tan = rightOf(out);
            double dist = 0.78 + 0.16 * ((i * 5) % 3);
            double h = 0.36 + 0.24 * ((i * 7) % 3) / 2.0;
            double w = 0.38 + 0.12 * (i % 2);
            Vec3 slabBase = floor.add(out.scale(dist));
            stoneSlab(g, slabBase, out.scale(-1), tan, w, h, 0.32 + 0.08 * (i % 2),
                    i % 2 == 0 ? 0x665644 : 0x4A5056, i % 3 == 0 ? 0xD2BC9A : 0x9BB4C4, alpha * 0.96);
            Vec3 crackEnd = floor.add(out.scale(dist + 0.52 + 0.18 * (i % 2))).add(tan.scale(((i % 2 == 0) ? 1 : -1) * 0.18)).add(0, 0.018, 0);
            g.line(slabBase.add(0, 0.022, 0), crackEnd, 0.048, tint(0x2B2219, alpha * 0.88));
        }
        double pulse = 0.55 + 0.45 * Math.sin(age * 0.22);
        g.ring(floor.add(0, 0.06, 0), UP, 0.64, 0.045, tint(0xD8C2A0, alpha * 0.65 * pulse), 22);
        for (int i = 0; i < 5; i++) {
            double k = (age * 0.052 + i * 0.20) % 1.0;
            double ang = age * 0.10 + i * (Math.TAU / 5.0);
            Vec3 pebble = floor.add(Math.cos(ang) * (0.58 - 0.20 * k), 0.10 + k * 0.68, Math.sin(ang) * (0.58 - 0.20 * k));
            stoneBoulder(g, pebble, 0.075 * (1 - 0.35 * k), age * 0.4 + i, alpha * Math.sin(k * Math.PI) * 0.85);
        }
    }

    /**
     * Blaze W (#4a): Ornate 3D Nether-Fortress Brazier Pylons & Roaring Multi-Layer Flame Curtain Wall!
     * Replaces two bare rectangles + line with sculpted stepped dark-brick pedestals, forged iron furnace cages,
     * hovering spinning golden blaze cores, arched ember crowns, and an undulating wall of Nether fire.
     */
    static void sculptedBlazeTripwire(GpuSkillFx.Geometry g, Vec3 postA, Vec3 postB, Vec3 fwd, Vec3 side, double age, double alpha) {
        Vec3 span = postB.subtract(postA);
        double len = Math.max(0.5, span.horizontalDistance());
        Vec3 along = span.multiply(1, 0, 1).normalize();
        Vec3 normal = rightOf(along);

        // 1. Two ornate 3D Nether-Fortress Brazier Pylons anchored at postA and postB
        for (Vec3 rawPost : new Vec3[]{postA, postB}) {
            Vec3 base = new Vec3(rawPost.x, Math.min(postA.y, postB.y) - 0.45, rawPost.z);
            // Stepped dark Nether-brick plinth + basalt collar
            frustumBand(g, base, 6, 0.0, 0.36, 0.22, 0.26, 0.3, 0x261214, 0x5A2422, alpha * 0.96, 0);
            frustumBand(g, base, 6, 0.22, 0.22, 0.82, 0.16, 0.3, 0x321614, 0x8A3218, alpha * 0.96, 0);
            // Flaring forged-iron brazier bowl at top
            frustumBand(g, base, 8, 0.80, 0.16, 1.08, 0.34, age * 0.05, 0x1E1418, 0xB84E18, alpha * 0.96, 0);
            capDisc(g, base, 8, 1.06, 0.30, age * 0.05, 0xFFF2A4, 0xFF5614, alpha * 0.95, 2);
            // 4 wrought-iron arched furnace ribs cradling a spinning floating golden Blaze-Rod core
            for (int r = 0; r < 4; r++) {
                double ang = age * 0.12 + r * Math.PI * 0.5;
                Vec3 rd = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                Vec3 ribBot = base.add(rd.scale(0.30)).add(0, 1.04, 0);
                Vec3 ribMid = base.add(rd.scale(0.36)).add(0, 1.38, 0);
                Vec3 ribTop = base.add(rd.scale(0.10)).add(0, 1.66, 0);
                g.line(ribBot, ribMid, 0.044, tint(0x281A1C, alpha * 0.96));
                g.line(ribMid, ribTop, 0.038, tint(0xE86820, alpha * 0.92));
            }
            double bob = 0.07 * Math.sin(age * 0.34);
            crystal(g, base.add(0, 1.34 + bob, 0), 0.16, 0.30, 0xFFF4A8, alpha, 2);
            crystal(g, base.add(0, 1.34 + bob, 0), 0.24, 0.38, 0xFF721C, alpha * 0.65, 2);
            shockRing(g, base.add(0, 0.06, 0), 0.52, 0.06, 0xFFE680, 0xD84814, alpha * 0.78, 16);
        }

        // 2. Roaring multi-layer Nether Flame Curtain & taut incandescent lava-chain core between pylons
        Vec3 baseA = new Vec3(postA.x, Math.min(postA.y, postB.y) - 0.40, postA.z);
        Vec3 baseB = new Vec3(postB.x, Math.min(postA.y, postB.y) - 0.40, postB.z);
        int segs = 10;
        for (int i = 0; i < segs; i++) {
            double f0 = i / (double) segs, f1 = (i + 1) / (double) segs;
            Vec3 p0 = baseA.lerp(baseB, f0), p1 = baseA.lerp(baseB, f1);
            double wave0 = 0.88 + 0.36 * Math.sin(age * 0.42 + i * 1.15);
            double wave1 = 0.88 + 0.36 * Math.sin(age * 0.42 + (i + 1) * 1.15);
            Vec3 sway0 = normal.scale(0.10 * Math.sin(age * 0.36 + i * 0.9));
            Vec3 sway1 = normal.scale(0.10 * Math.sin(age * 0.36 + (i + 1) * 0.9));
            // Lower blazing orange flame curtain + upper translucent golden licking fire tips
            g.surfaceGradient(p0.add(0, 0.08, 0), p1.add(0, 0.08, 0),
                    p1.add(sway1).add(0, wave1, 0), p0.add(sway0).add(0, wave0, 0),
                    tint(0xFF4C10, alpha * 0.78), tint(0xFF4C10, alpha * 0.78),
                    tint(0xFFF08C, alpha * 0.14), tint(0xFFF08C, alpha * 0.14), 2);
            // Individual licking ember tongues rising along the fire wall
            if (i % 2 == 0) {
                Vec3 mid = p0.lerp(p1, 0.5);
                double k = (age * 0.09 + i * 0.19) % 1.0;
                Vec3 ember = mid.add(sway0.scale(1.4)).add(0, 0.25 + k * 1.35, 0);
                crystal(g, ember, 0.09 * (1 - 0.4 * k), 0.16 * (1 - 0.3 * k), 0xFFF4A4, alpha * Math.sin(k * Math.PI), 2);
            }
        }
        // Taut molten-gold tripwire energy core & crackling solar arc connecting the two braziers
        Vec3 beamA = baseA.add(0, 0.92, 0), beamB = baseB.add(0, 0.92, 0);
        g.line(beamA, beamB, 0.11, tint(0xFF6614, alpha * 0.84));
        g.line(beamA, beamB, 0.042, tint(0xFFF8C6, alpha));
        bolt(g, beamA, beamB, 8, 0.14, 0.048, 0xFF8C1E, 0xFFFCE0, alpha * 0.90, age * 0.55);
    }

    /**
     * Ghast W (#6b): Ornate Sculpted 3D Spectral Nether Soul-Bell!
     * Tiered flared obsidian-bronze dome with glowing cyan soul-rune collars, sculpted yoke & chains,
     * swinging crimson-cyan soul-fire clapper, and drifting ethereal resonance rings.
     */
    static void sculptedSoulBell(GpuSkillFx.Geometry g, Vec3 floor, double radius, double age, double alpha) {
        double swing = 0.22 * Math.sin(age * 0.28);
        Vec3 pivot = floor.add(0, 2.38, 0);
        Vec3 bellTop = pivot.add(swing * 0.35, -0.34, 0);
        Vec3 bellMid = pivot.add(swing * 0.72, -0.88, 0);
        Vec3 bellLip = pivot.add(swing * 1.05, -1.28, 0);

        // 1. Overhead ornate suspension yoke arch & hanging spectral chains
        Vec3 yokeL = pivot.add(-0.56, 0.16, 0), yokeR = pivot.add(0.56, 0.16, 0);
        g.line(yokeL, yokeR, 0.075, tint(0x2B2434, alpha * 0.96));
        g.line(yokeL, yokeR, 0.028, tint(0x88E2FF, alpha * 0.82));
        g.line(yokeL, yokeL.add(0, 0.42, 0), 0.042, tint(0x52647C, alpha * 0.85));
        g.line(yokeR, yokeR.add(0, 0.42, 0), 0.042, tint(0x52647C, alpha * 0.85));
        g.line(pivot.add(0, 0.16, 0), bellTop, 0.068, tint(0x4E5C72, alpha * 0.95));
        crystal(g, pivot.add(0, 0.28, 0), 0.13, 0.18, 0x9EEBFF, alpha * 0.94, 2);

        // 2. Sculpted 3-tier flared antique bronze/obsidian spectral bell silhouette
        capDisc(g, bellTop, 10, 0.08, 0.26, age * 0.04, 0x262234, 0x62789A, alpha * 0.96, 0);
        frustumBand(g, bellMid, 12, 0.0, 0.42, 0.56, 0.26, age * 0.04, 0x221E30, 0x6A82A8, alpha * 0.95, 0);
        frustumBand(g, bellLip, 12, 0.0, 0.64, 0.42, 0.42, age * 0.04, 0x1A1828, 0x7A9CC4, alpha * 0.96, 0);
        // Glowing engraved cyan soul-rune collars around the bell waist & flared lip
        g.ring(bellMid.add(0, 0.22, 0), UP, 0.36, 0.044, tint(0x76EBFF, alpha * 0.92), 20);
        g.ring(bellLip.add(0, 0.04, 0), UP, 0.65, 0.062, tint(0xB8F6FF, alpha * 0.95), 24);
        // Translucent ghostly inner glow cavity
        capDisc(g, bellLip, 10, 0.03, 0.58, 0, 0xFF7B5A, 0x3CAEE8, alpha * 0.52, 2);

        // 3. Swinging incandescent crimson-cyan soul-fire clapper pendulum
        Vec3 clapper = bellLip.add(swing * 0.72, -0.22, 0);
        g.line(bellMid, clapper, 0.042, tint(0x8AC8EE, alpha * 0.90));
        crystal(g, clapper, 0.19, 0.24, 0xFF6B48, alpha, 2);
        crystal(g, clapper, 0.11, 0.14, 0xFFF4B8, alpha, 2);

        // 4. Expanding concentric acoustic resonance sound-waves & ground zone outline
        double wavePhase = (age * 0.045) % 1.0;
        shockRing(g, bellLip.add(0, -0.05, 0), 0.75 + wavePhase * (radius * 0.78), 0.07,
                0xC8F4FF, 0xFF6E52, alpha * (1.0 - wavePhase) * 0.78, 28);
        shockRing(g, floor.add(0, 0.05, 0), radius, 0.085, 0xC6ECFF, 0x5C8AC8, alpha * 0.74, 34);
    }

    /**
     * Creeper R (#8b): Articulated 3D Swooping Shadow-Crow!
     * Sculpted dark-feathered avian torso, distinct head + sharp hooked beak + glowing phosphor-green eyes,
     * fanned tail feathers, and 2-segment inner + outer flapping pinion wings.
     */
    static void sculptedSpectralCrow(GpuSkillFx.Geometry g, Vec3 pos, Vec3 fwd, Vec3 wingAxis, double flapPhase, double alpha) {
        Vec3 head = pos.add(fwd.scale(0.24)).add(0, 0.06, 0);
        Vec3 beakTip = head.add(fwd.scale(0.18)).add(0, -0.03, 0);
        Vec3 tailBase = pos.subtract(fwd.scale(0.22));
        Vec3 tailTip = tailBase.subtract(fwd.scale(0.26)).add(0, 0.03, 0);

        int darkFeather = tint(0x090D0B, alpha * 0.96);
        int midFeather = tint(0x162A20, alpha * 0.94);
        int emeraldRim = tint(0x4EF07A, alpha * 0.92);

        // Sculpted 3D tapered avian torso (top + bottom hull)
        Vec3 torsoW = wingAxis.scale(0.11), torsoH = new Vec3(0, 0.09, 0);
        g.surface(tailBase.subtract(torsoW), tailBase.add(torsoW), head.add(torsoW.scale(0.65)).add(torsoH), head.subtract(torsoW.scale(0.65)).add(torsoH), midFeather, 0);
        g.surface(tailBase.subtract(torsoW), head.subtract(torsoW.scale(0.65)).subtract(torsoH), head.add(torsoW.scale(0.65)).subtract(torsoH), tailBase.add(torsoW), darkFeather, 0);
        // Sculpted head + sharp curved dark beak + twin glowing phosphor-green eyes
        crystal(g, head, 0.085, 0.08, 0x0B120E, alpha * 0.96, 0);
        g.line(head, beakTip, 0.034, tint(0x32423A, alpha * 0.96));
        for (int s : new int[]{-1, 1}) {
            crystal(g, head.add(fwd.scale(0.05)).add(wingAxis.scale(s * 0.055)).add(0, 0.02, 0), 0.028, 0.024, 0x7EFF98, alpha, 2);
        }
        // Fanned dark raven tail feathers
        g.surface(tailBase.subtract(torsoW.scale(0.6)), tailBase.add(torsoW.scale(0.6)),
                tailTip.add(wingAxis.scale(0.19)), tailTip.subtract(wingAxis.scale(0.19)), darkFeather, 0);
        g.line(tailBase, tailTip, 0.024, emeraldRim);

        // Articulated 2-segment flapping wings (inner wing + swept-back outer primary feathers)
        double flapInner = 0.24 * Math.sin(flapPhase);
        double flapOuter = 0.34 * Math.sin(flapPhase - 0.65);
        for (int s : new int[]{-1, 1}) {
            Vec3 rootF = pos.add(fwd.scale(0.10)).add(wingAxis.scale(s * 0.08));
            Vec3 rootB = pos.subtract(fwd.scale(0.14)).add(wingAxis.scale(s * 0.08));
            Vec3 elbowF = pos.add(fwd.scale(0.06)).add(wingAxis.scale(s * 0.34)).add(0, flapInner, 0);
            Vec3 elbowB = pos.subtract(fwd.scale(0.18)).add(wingAxis.scale(s * 0.32)).add(0, flapInner - 0.04, 0);
            Vec3 tip = pos.subtract(fwd.scale(0.12)).add(wingAxis.scale(s * 0.64)).add(0, flapInner + flapOuter, 0);
            g.surface(rootF, elbowF, elbowB, rootB, midFeather, 0);
            g.surface(elbowF, tip, tip.subtract(fwd.scale(0.10)), elbowB, darkFeather, 0);
            // Glowing spectral feather leading edge
            g.line(rootF, elbowF, 0.026, emeraldRim);
            g.line(elbowF, tip, 0.022, tint(0x9EFFAE, alpha * 0.88));
        }
    }

    /**
     * Zombie Nautilus W (#12b): Bespoke Rotating 3D Chambered Nautilus Armor Shell & Coral-Spike Shield!
     * 100% distinct from Drowned's ocean wave: armored spiral-ribbed ivory-copper shell plates orbiting Nautilus
     * with glowing sea-anemone spines and dark abyssal eddy trails.
     */
    static void sculptedNautilusShellShield(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double age, double alpha) {
        Vec3 center = floor.add(0, 0.92, 0);
        // 1. 4 curved chambered nautilus shell-armor plates orbiting around Nautilus
        for (int i = 0; i < 4; i++) {
            double ang = age * 0.26 + i * Math.PI * 0.5;
            Vec3 rDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 tan = rightOf(rDir);
            double r = 1.24 + 0.06 * Math.sin(age * 0.35 + i);
            Vec3 plate = center.add(rDir.scale(r));
            // Curved multi-ribbed ivory-bone & verdigris copper shell segment
            Vec3 p0 = plate.subtract(tan.scale(0.42)).add(0, -0.34, 0);
            Vec3 p1 = plate.add(tan.scale(0.42)).add(0, -0.26, 0);
            Vec3 p2 = plate.add(tan.scale(0.36)).add(0, 0.36, 0).subtract(rDir.scale(0.12));
            Vec3 p3 = plate.subtract(tan.scale(0.36)).add(0, 0.30, 0).subtract(rDir.scale(0.12));
            g.surfaceGradient(p0, p1, p2, p3,
                    tint(0x20484C, alpha * 0.92), tint(0x3E7B78, alpha * 0.92),
                    tint(0xD8CCB0, alpha * 0.96), tint(0xB8A682, alpha * 0.94), 0);
            // Raised spiral shell rib ridges + bioluminescent coral barb
            g.line(p0, p3, 0.044, tint(0x98FFF2, alpha * 0.90));
            g.line(p1, p2, 0.044, tint(0xE8DCC0, alpha * 0.92));
            Vec3 barb = plate.add(rDir.scale(0.36)).add(0, 0.16, 0);
            g.line(plate, barb, 0.055, tint(0x3CE0CC, alpha * 0.95));
            crystal(g, barb, 0.075, 0.12, 0xD2FFFA, alpha, 2);
        }
        // 2. Sculpted glowing chambered spiral crest ring & pressurized abyssal floor vortex
        shockRing(g, floor.add(0, 0.08, 0), 1.48, 0.12, 0xB8FFF4, 0x1E6C74, alpha * 0.85, 28);
        g.ring(center.add(0, 0.32, 0), UP, 1.12, 0.045, tint(0xE6D8B8, alpha * 0.72), 22);
    }

    /**
     * Zombie Nautilus R (#12c): Sculpted 3D Abyssal Brass-Coral Depth Charge Mine & Leviathan Seabed Eruption!
     */
    static void sculptedDepthCharge(GpuSkillFx.Geometry g, Vec3 floor, double radius, double u, double t, double age, double alpha, boolean isTrail) {
        double scale = isTrail ? 0.62 : 1.0;
        double lift = isTrail ? 0.45 + 0.85 * Math.sin(u * Math.PI) : 0.75 + 2.85 * (1.0 - 0.32 * t);

        // 1. Fractured heaving seabed stone plates tilting outward around the eruption crater
        int plates = isTrail ? 5 : 8;
        for (int i = 0; i < plates; i++) {
            double ang = i * Math.TAU / plates + (isTrail ? 0.3 : 0.0);
            Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            stoneSlab(g, floor.add(d.scale(radius * (0.42 + 0.38 * u) * scale)), d, rightOf(d),
                    0.56 * scale, (0.85 + 0.65 * (1 - t)) * scale, 0.34, 0x143844, 0x5CECE6, alpha * 0.94);
        }

        // 2. Sculpted riveted brass-iron Abyssal Depth-Mine sphere bristling with 6 glowing sonar contact horns
        Vec3 mineCenter = floor.add(0, Math.min(1.65, 0.42 + 1.15 * u) * scale, 0);
        double mr = 0.46 * scale * (1.0 - 0.25 * t);
        frustumBand(g, mineCenter.add(0, -mr, 0), 8, 0.0, mr * 0.55, mr, mr, age * 0.15, 0x1A2E36, 0x3D6E76, alpha * 0.96, 0);
        frustumBand(g, mineCenter, 8, 0.0, mr, mr, mr * 0.55, age * 0.15, 0x3D6E76, 0x9C7848, alpha * 0.96, 0);
        g.ring(mineCenter, UP, mr * 1.06, 0.055 * scale, tint(0xD8A858, alpha * 0.95), 16);
        for (int h = 0; h < 6; h++) {
            double ang = age * 0.18 + h * Math.TAU / 6.0;
            Vec3 hornDir = new Vec3(Math.cos(ang), (h % 2 == 0) ? 0.35 : -0.35, Math.sin(ang)).normalize();
            Vec3 hornTip = mineCenter.add(hornDir.scale(mr * 1.72));
            g.line(mineCenter.add(hornDir.scale(mr * 0.8)), hornTip, 0.055 * scale, tint(0x284C54, alpha * 0.95));
            crystal(g, hornTip, 0.08 * scale, 0.08 * scale, 0x8CFFF6, alpha, 2);
        }

        // 3. Towering spiraled deep-sea vortex spire & double foaming blast rings
        frustumBand(g, floor, 12, 0.08, radius * 0.34 * scale, lift, radius * 0.62 * scale,
                age * 0.32, 0x0C3A4C, 0x4CE4EE, alpha * 0.68, 2);
        frustumBand(g, floor, 10, 0.12, radius * 0.18 * scale, lift * 1.15, radius * 0.28 * scale,
                -age * 0.40, 0x62F4FA, 0xF0FFFF, alpha * 0.82, 2);
        shockRing(g, floor.add(0, 0.08, 0), radius * u * scale, 0.24 * scale, 0xECFFFF, 0x1EAAC4, alpha, 32);
        if (!isTrail) {
            shockRing(g, floor.add(0, 1.15 * u, 0), radius * 0.72 * u, 0.16, 0xFFFFFF, 0x5CECF6, alpha * 0.88, 26);
        }
    }

    /**
     * Witch Q/W/E: High-craft 3D Alchemy Puddles using chronological Y-layering supplied by NativeSkillScenes
     * so the most recently cast puddle ALWAYS renders cleanly on top with its true, unstained pigment!
     * kind: 0 = Toxic Bubbling Cauldron Ooze, 1 = Crystalline Frost Sheet & Ice Clusters, 2 = Rose-Gold Healing Elixir Pool.
     */
    static void sculptedWitchPuddle(GpuSkillFx.Geometry g, Vec3 floor, double radius, int kind, double age, double alpha) {
        if (kind == 0) {
            // TOXIC: Rich opaque-tinted emerald cauldron sludge + bright chartreuse perimeter + 7 popping bubbles + glass shards
            capDisc(g, floor, 18, 0.015, radius * 0.96, age * 0.05, 0x164414, 0x348824, alpha * 0.88, 0);
            capDisc(g, floor, 14, 0.019, radius * 0.66, -age * 0.08, 0x2E9822, 0x66EE3E, alpha * 0.82, 0);
            shockRing(g, floor.add(0, 0.023, 0), radius * 0.96, 0.14, 0xA8FF6E, 0x1A5216, alpha * 0.92, 32);
            for (int i = 0; i < 7; i++) {
                double k = (age * 0.068 + i * 0.143) % 1.0;
                double ang = i * 2.39996 + age * 0.04;
                double dist = radius * (0.18 + 0.64 * ((i * 5) % 7) / 6.0);
                Vec3 bp = floor.add(Math.cos(ang) * dist, 0.026, Math.sin(ang) * dist);
                double br = (0.14 + 0.18 * k) * (k < 0.82 ? 1.0 : 1.0 - (k - 0.82) / 0.18);
                if (k < 0.82) {
                    crystal(g, bp.add(0, br * 0.65, 0), br, br * 0.82, 0x52E236, alpha * 0.92, 0);
                    crystal(g, bp.add(0, br * 0.92, 0), br * 0.42, br * 0.35, 0xDCFFA8, alpha * 0.95, 0);
                } else {
                    double pop = (k - 0.82) / 0.18;
                    shockRing(g, bp.add(0, 0.04, 0), 0.16 + 0.32 * pop, 0.06, 0xD8FF96, 0x4CE038, alpha * (1 - pop), 12);
                }
            }
            for (int s = 0; s < 3; s++) {
                double ang = s * Math.TAU / 3.0 + 0.6;
                Vec3 sp = floor.add(Math.cos(ang) * radius * 0.44, 0.03, Math.sin(ang) * radius * 0.44);
                crystal(g, sp, 0.14, 0.24, 0x8CF588, alpha * 0.94, 0);
                double vk = (age * 0.045 + s * 0.33) % 1.0;
                Vec3 v0 = sp.add(0, 0.10 + vk * 0.5, 0), v1 = v0.add(Math.cos(age * 0.2 + s) * 0.22, 0.65, Math.sin(age * 0.2 + s) * 0.22);
                g.line(v0, v1, 0.11 * (1 - vk), tint(0x74EE4A, alpha * Math.sin(vk * Math.PI) * 0.72));
            }
        } else if (kind == 1) {
            // FROST: Clean sapphire-glacial ice sheet + bright frost rim + 6 angled crystal clusters + snowflakes!
            capDisc(g, floor, 12, 0.015, radius * 0.95, 0.25, 0x165488, 0x42B8F8, alpha * 0.88, 0);
            capDisc(g, floor, 6, 0.019, radius * 0.68, age * 0.03, 0x84EAFF, 0x2EA2EE, alpha * 0.82, 0);
            shockRing(g, floor.add(0, 0.023, 0), radius * 0.95, 0.14, 0xECFFFF, 0x2692DC, alpha * 0.92, 24);
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.TAU / 6.0 + (i % 2) * 0.22;
                double dist = radius * (0.34 + 0.44 * (i % 3) / 2.0);
                Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                Vec3 base = floor.add(d.scale(dist)).add(0, 0.02, 0);
                double h = 0.52 + 0.32 * (i % 3) / 2.0;
                iceSpire(g, base, 0.18, h, ang, alpha * 0.95);
                iceSpire(g, base.add(rightOf(d).scale(0.18)), 0.11, h * 0.62, ang + 0.7, alpha * 0.90);
                g.line(floor.add(0, 0.026, 0), base.add(0, 0.02, 0), 0.042, tint(0xB8F4FF, alpha * 0.68));
            }
            for (int i = 0; i < 5; i++) {
                double k = (age * 0.042 + i * 0.20) % 1.0;
                double ang = i * 1.26 - age * 0.07;
                Vec3 fp = floor.add(Math.cos(ang) * radius * 0.65, 1.35 * (1.0 - k) + 0.12, Math.sin(ang) * radius * 0.65);
                crystal(g, fp, 0.09, 0.09, 0xECFFFF, alpha * Math.sin(k * Math.PI) * 0.95, 0);
            }
        } else {
            // NECTAR: Vibrant rose-crimson & warm gold healing pool + 5 blooming 3D roses + golden healing dew!
            capDisc(g, floor, 18, 0.015, radius * 0.95, -age * 0.04, 0x8C224E, 0xF25C96, alpha * 0.88, 0);
            capDisc(g, floor, 12, 0.019, radius * 0.62, age * 0.06, 0xFFD476, 0xFF8EB8, alpha * 0.82, 0);
            shockRing(g, floor.add(0, 0.023, 0), radius * 0.95, 0.14, 0xFFEEB0, 0xF05692, alpha * 0.92, 32);
            for (int i = 0; i < 5; i++) {
                double ang = i * Math.TAU / 5.0 + age * 0.045;
                double dist = radius * (i == 0 ? 0.18 : 0.58);
                Vec3 fp = floor.add(Math.cos(ang) * dist, 0.045 + 0.04 * Math.sin(age * 0.25 + i), Math.sin(ang) * dist);
                for (int p = 0; p < 5; p++) {
                    double pa = p * Math.TAU / 5.0 + age * 0.08 + i;
                    Vec3 pd = new Vec3(Math.cos(pa), 0, Math.sin(pa));
                    Vec3 pt = rightOf(pd).scale(0.11);
                    Vec3 tip = fp.add(pd.scale(0.28)).add(0, 0.14, 0);
                    g.surface(fp, fp.add(pd.scale(0.14)).add(pt).add(0, 0.06, 0), tip,
                            fp.add(pd.scale(0.14)).subtract(pt).add(0, 0.06, 0), tint(0xFF72A8, alpha * 0.95), 0);
                }
                crystal(g, fp.add(0, 0.08, 0), 0.09, 0.10, 0xFFF29C, alpha, 0);
            }
            for (int i = 0; i < 6; i++) {
                double k = (age * 0.055 + i * 0.166) % 1.0;
                double ang = age * 0.14 + i * Math.TAU / 6.0;
                Vec3 dp = floor.add(Math.cos(ang) * radius * (0.68 - 0.22 * k), 0.14 + k * 1.45, Math.sin(ang) * radius * (0.68 - 0.22 * k));
                crystal(g, dp, 0.075, 0.11, i % 2 == 0 ? 0xFFF4A8 : 0xFFA4C8, alpha * Math.sin(k * Math.PI) * 0.95, 0);
            }
        }
    }
}
