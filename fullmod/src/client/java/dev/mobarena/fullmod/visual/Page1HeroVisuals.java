package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Bee-R-caliber world-scale procedural 3D VFX for Roster Page 1 (Bee Q/W/E through Ender Dragon). */
public final class Page1HeroVisuals {
    private record VictimFx(int victimId, int casterId, String hero, String skill, long startNanos, long endNanos) {}
    private static final java.util.Map<String, VictimFx> VICTIM_FX = new java.util.concurrent.ConcurrentHashMap<>();

    private Page1HeroVisuals() {}

    static void clear() {
        VICTIM_FX.clear();
    }

    /** Records confirmed on-victim skill hit/control VFX matching the Batch-1 reference sheets (Ref Fig 1-3, 2-3, 3-3, 3-4). */
    public static void onConfirmedFeedback(dev.mobarena.fullmod.FeedbackPackets.Event event, long nowNanos) {
        if (event == null || event.basic() || event.target() < 0 || event.skill() == null || event.skill().isEmpty()) return;
        if (!event.kind().equals("hit") && !event.kind().equals("control")) return;
        String hero = event.hero();
        String skill = event.skill();
        long durationMs = switch (hero + ":" + skill) {
            case "drowned:tines" -> 900L;      // Q: 0.8s water-chain tether & splash rings on enemy
            case "drowned:riptide" -> 900L;    // W: 0.8s crashing wave splash & tidal slow ring on enemy
            case "drowned:shore" -> 750L;      // E: foaming radial knockback splash on pushed enemy
            case "drowned:surge" -> 1500L;     // R: 1.5s crackling electric arcs + ionized puddle + storm mark on enemy
            case "zombie:lunge" -> 2800L;      // Q: 3.0s corrosive green splatter + broken-armor mark on enemy
            case "skeleton:shaft" -> 1200L;    // Q: bone-shackle wraps & bone splinters on enemy
            case "skeleton:palisade" -> 1100L; // R: Pale-jade bone root chains on enemy
            default -> 0L;
        };
        if (durationMs <= 0L) return;
        if (VICTIM_FX.size() > 128) VICTIM_FX.clear();
        VICTIM_FX.put(event.target() + ":" + hero + ":" + skill,
                new VictimFx(event.target(), event.actor(), hero, skill, nowNanos, nowNanos + durationMs * 1_000_000L));
    }

    /** Ambient hero body VFX + confirmed on-victim status/hit VFX! */
    static void drawAmbient(GpuSkillFx.Geometry g, net.minecraft.client.multiplayer.ClientLevel world,
                            double ageTicks, float partial) {
        if (world == null || g.quads.size() >= g.limit) return;
        var client = net.minecraft.client.Minecraft.getInstance();
        long nowNanos = System.nanoTime();
        drawConfirmedVictimFx(g, world, client, nowNanos, ageTicks, partial);
        for (var entry : dev.mobarena.fullmod.client.HeroAppearance.all().entrySet()) {
            String hero = entry.getValue();
            if (!hero.equals("blaze") && !hero.equals("mutant_zombie") && !hero.equals("creeper")
                    && !hero.equals("charged_creeper") && !hero.equals("cave_spider")
                    && !hero.equals("drowned") && !hero.equals("zombified_piglin")) continue;
            Entity entity = world.getEntity(entry.getKey());
            if (!(entity instanceof net.minecraft.world.entity.LivingEntity living) || !living.isAlive()
                    || living.isSpectator() || living.isInvisible()
                    || !dev.mobarena.fullmod.client.CombatVisibility.entity(client, living)) continue;
            Vec3 pos = living.getPosition(partial);
            if (pos.distanceToSqr(g.eye) > 48 * 48 || g.quads.size() >= g.limit) continue;
            SkinEffects.source(living);
            if (hero.equals("creeper") || hero.equals("charged_creeper")) {
                PowderCastVisuals.body(g, living, pos, ageTicks, hero.equals("charged_creeper"));
                continue;
            }
            if (hero.equals("cave_spider")) {
                boolean silk = SkeletonVisuals.hasStatus(living.getId(), "cave_spider_web_stride_v9");
                if (silk || SkeletonVisuals.hasStatus(living.getId(), "cave_spider_stride_v9")) {
                    Vec3 run = flatDir(living.getDeltaMovement().horizontalDistanceSqr() > .001
                            ? living.getDeltaMovement() : living.getLookAngle());
                    Vec3 across = rightOf(run);
                    for (int s = -1; s <= 1; s += 2) {
                        Vec3 foot = pos.add(across.scale(.48 * s)).add(0, .23, 0);
                        Vec3 tail = foot.subtract(run.scale(silk ? 1.52 : .8)).add(0, .08 * Math.sin(ageTicks * .6), 0);
                        g.line(foot, tail, .036, tint(silk ? 0xACFF86 : 0x59AA47, .82));
                        if (silk) {
                            silkStrand3D(g, foot.add(0, .16, 0), tail, .10, .029, .025, ageTicks, 0x167828, 0x9DFF69, .8, 3);
                            crystal(g, foot.lerp(tail, (ageTicks * .13) % 1), .082, .11, 0xADFF4F, .86, 2);
                        }
                    }
                }
                continue;
            }
            if (hero.equals("drowned")) {
                if (living.isInWater() || SkeletonVisuals.hasStatus(living.getId(), "drowned_tide_haste_v6")
                        || SkeletonVisuals.hasStatus(living.getId(), "haste")) {
                    shockRing(g, pos.add(0, 0.08, 0), 0.82, 0.13, 0xE6FFFF, 0x1CE8FF, 0.78, 18);
                    for (int b = 0; b < 3 && g.quads.size() < g.limit; b++) {
                        double bLift = ((ageTicks * 0.07 + b * 0.33 + (living.getId() & 3) * 0.25) % 1.0) * 1.25 + 0.15;
                        double bang = ageTicks * 0.22 + b * 2.09;
                        crystal(g, pos.add(Math.cos(bang) * 0.42, bLift, Math.sin(bang) * 0.42),
                                0.075, 0.10, b == 0 ? 0x58FFB2 : 0x1CE8FF, 0.84, 2);
                    }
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
                boolean hot = SkeletonVisuals.hasStatus(living.getId(), "blaze_hot_v6");
                if (SkeletonVisuals.hasStatus(living.getId(), "blaze_rods")) {
                    furnacePlates(g, pos, ageTicks, hot);
                }
                double pulse = hot ? 1.28 + .18 * Math.sin(ageTicks * .55) : .78 + .22 * Math.sin(ageTicks * .22);
                crystal(g, pos.add(0, 1.02, 0), .24 * pulse, .34 * pulse, 0xFF6A14, .48, 2);
                crystal(g, pos.add(0, 1.02, 0), .13 * pulse, .19 * pulse, 0xFFF2B2, .72, 2);
                int sparks = hot ? 8 : moving ? 6 : 4;
                for (int i = 0; i < sparks && g.quads.size() < g.limit; i++) {
                    double ang = ageTicks * (moving ? .26 : .15) + i * Math.PI * 2 / sparks;
                    double rad = .52 + .18 * Math.sin(ageTicks * .18 + i * 1.7);
                    double lift = .35 + ((ageTicks * .06 + i * .27) % 1.0) * 1.35;
                    Vec3 sp = pos.add(Math.cos(ang) * rad, lift, Math.sin(ang) * rad);
                    crystal(g, sp, .065, .095, (i % 2 == 0) ? 0xFFD84A : 0xFF5A12, .85, 2);
                }
                if (hot && g.quads.size() < g.limit) {
                    for (int i = 0; i < 3; i++) {
                        double ang = ageTicks * .21 + i * 2.0944;
                        Vec3 vent = pos.add(.5 * Math.cos(ang), .18, .5 * Math.sin(ang));
                        g.line(vent, vent.add(0, .46 + .1 * Math.sin(ang), 0), .052, tint(0xFFCE68, .85));
                    }
                }
            } else {
                // Mutant Zombie 巨躯狂化 (Frenzy) Tier 0, Tier 1, Tier 2 exclusive body-attached VFX!
                int frenzy = dev.mobarena.fullmod.client.ClientStatusCounts.count(living.getId(), "mutant_zombie_frenzy_v6");
                drawMutantFrenzyBody(g, pos, ageTicks, frenzy);
            }
        }
        SkinEffects.clear();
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

    static boolean powderBurst(String hero, String skill) {
        return (hero.equals("creeper") || hero.equals("charged_creeper"))
                && (skill.equals("spark") || skill.equals("overload"));
    }

    static boolean ownsFootprint(String hero, String skill) {
        return switch (hero) {
            case "bee" -> skill.equals("wingbeat");
            case "drowned" -> skill.equals("tines") || skill.equals("riptide") || skill.equals("shore")
                    || skill.equals("surge") || skill.equals("drowned_tide_v6");
            case "elder_guardian" -> skill.equals("ray") || skill.equals("warding_tide") || skill.equals("sanctum");
            case "ender_dragon" -> skill.equals("breath") || skill.equals("glide");
            case "blaze" -> skill.equals("cage") || skill.equals("stoke") || skill.equals("furnace") || skill.equals("salvo");
            case "cave_spider" -> skill.equals("pinch") || skill.equals("sac") || skill.equals("mine");
            case "charged_creeper", "creeper" -> skill.equals("spark") || skill.equals("leap")
                    || skill.equals("defuse") || skill.equals("overload") || skill.equals("anger_hit");
            default -> false;
        };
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
        if (warning && region != null && phase == Wire.CUE_WINDUP && ownsFootprint(hero, skill)) return;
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
            case "creeper", "charged_creeper" -> PowderCastVisuals.draw(g, hero.equals("charged_creeper"),
                    skill, area, phase, warning, region != null, floor, fwd, side, actor, age, progress, a, flags, partial);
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
                // The comb plates are attached only to the ally who receives the actual ward.
                for (int i=0; i<4; i++) {
                    Vec3 ray = sweep(fwd, side, i*Math.PI*.5);
                    double fly = easeOut(age/6);
                    crystal(g, floor.add(ray.scale(.45+2.35*fly)).add(0,.15+.51*Math.sin(Math.PI*fly),0),
                            .068, .105, (i&1)==0 ? gold : mint, a, 2);
                }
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

    private static void furnacePlates(GpuSkillFx.Geometry g, Vec3 pos, double age, boolean hot) {
        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
            double ang = age * .135 + i * Math.PI / 3;
            Vec3 normal = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 center = pos.add(normal.scale(.92)).add(0, .93 + .14 * Math.sin(ang * 2), 0);
            fistBox(g, center, normal, rightOf(normal), new Vec3(0, 1, 0),
                    .07, .22, .41, 0x39190D, 0x993609, 0xF87A17, .93);
            Vec3 seam = center.add(normal.scale(.079));
            g.line(seam.add(0, -.36, 0), seam.add(0, .36, 0), .04, tint(hot ? 0xFFF3C7 : 0xFFBA34, .98));
        }
    }

    private static void drawBlaze(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                  Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int fire = 0xFF5A12, gold = 0xFFD84A, white = 0xFFF7D6, spine = 0x26120A;
        switch (skill) {
            case "cage" -> {
                // Overpressure ejects the furnace slag outwards along the knockback vectors.
                double radius = ClientRoster.number(area, "radius", 3.5);
                double t = unit(age / 9), out = easeOut(age / 5);
                Vec3 core = floor.add(0, 1.08, 0);
                for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
                    Vec3 ray = sweep(fwd, side, Math.PI * i / 6);
                    Vec3 slag = floor.add(ray.scale((.16 + .84 * out) * radius))
                            .add(0, .16 + (1 - t) * .59 + (.24 + i % 3 * .18) * Math.sin(Math.PI * t), 0);
                    Vec3 ember = slag.subtract(ray.scale(.25 + .31 * out));
                    fistBox(g, slag, ray, rightOf(ray), new Vec3(0, 1, 0), .15, .108, .083, spine, 0x952806, fire, a);
                    g.line(core.lerp(ember, .22 + .76 * t), ember, .157 - .09 * t, tint(fire, a * .78));
                    g.line(ember, slag, .067, tint(white, a));
                    crystal(g, ember.add(0, .18 + t * .9, 0), .064, .11, gold, a, 2);
                }
                shockRing(g, floor.add(0, .1, 0), radius * (.16 + .84 * out), .21 * (1 - .7 * t), gold, fire, a, 28);
            }
            case "salvo" -> { // Blazing twin-helix fireballs & roaring flame stream along live-origin -> locked endpoint
                double len = ClientRoster.number(area, "length", 10);
                double every = Math.max(1, ClientRoster.number(area, "every", 7));
                double wavePhase = unit((age - Math.min(2, Math.floor(age / every)) * every) / every);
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
                double r = ClientRoster.number(area, "radius", 3.4);
                double wave = warning ? .30 * progress : easeOut(Math.min(1, age / 6.0));
                steamCloud(g, floor, r, wave, age, a);
                if (!warning) for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    Vec3 dir = sweep(fwd, side, Math.PI * i / 4);
                    Vec3 tip = floor.add(dir.scale(r * wave)).add(0, .33 + wave * .4, 0);
                    g.line(tip.subtract(dir.scale(.82 * wave)), tip, .057, tint(0xDAF8FF, a * .8));
                    crystal(g, tip, .11, .15, 0xB8D9E1, a * .9, 0);
                }
            }
            case "stoke" -> {
                double seal = easeOut(age / 6);
                for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                    Vec3 dir = sweep(fwd, side, Math.PI * i / 3 + age * .15);
                    Vec3 latch = floor.add(dir.scale(1.32 - .4 * seal)).add(0, .22 + seal * .58, 0);
                    crystal(g, latch, .12, .38, gold, a, 2);
                    g.line(latch, latch.add(0, .76, 0), .052, tint(white, a));
                }
            }
            case "furnace" -> {
                double len = ClientRoster.number(area, "length", 10.5);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 75) * 0.5);
                if (warning) {
                    shockArc(g, floor.add(0, .08, 0), fwd, side, len, half, .22, white, fire, a * .85, 24);
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len * Math.max(.08, progress), half, .28, gold, fire, a * .95, 24);
                    crystal(g, floor.add(0, 1.2, 0), .32 + .28 * progress, .38 + .28 * progress, gold, a, 2);
                } else {
                    double every = Math.max(1, ClientRoster.number(area, "every", 10));
                    double pulse = unit((age - Math.min(3, Math.floor(age / every)) * every) / every);
                    breathPlume(g, floor.add(0, 1.25, 0), floor, fwd, side, len, half, age, 0xCC2A00, fire, gold, a * (1 - .34 * pulse));
                    shockArc(g, floor.add(0, .11, 0), fwd, side, len * (.16 + .84 * easeOut(pulse)), half,
                            .19, gold, fire, a * (1 - pulse), 20);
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
                if (warning) {
                    // The region is the landing point. Follow the visible caster in flight, never
                    // subtract a nominal dash length from a wall-clipped landing.
                    if (actor != null) {
                        Vec3 chest = actor.getPosition(partial).add(0, .42, 0);
                        for (int s = -1; s <= 1; s += 2) {
                            Vec3 fang = chest.add(side.scale(.34 * s)).add(fwd.scale(.23));
                            Vec3 trail = fang.subtract(fwd.scale(.43 + .88 * progress)).add(0, .09, 0);
                            silkStrand3D(g, fang, trail, .08, .047, .038, age, midVenom, rimBright, a, 4);
                            crystal(g, fang, .113, .22, rimBright, a, 2);
                        }
                    }
                    shockArc(g, floor.add(0, .07, 0), fwd, side, reach, half, .072, rimBright, darkVenom, a * .67, 15);
                    return;
                }
                double snap = easeOut(.34 + age / 3.5);
                dragonJaws(g, floor, fwd, side, reach, half, snap, chitin, midVenom, rimBright, a);
                for (int i = -3; i <= 3 && g.quads.size() < g.limit; i++) {
                    Vec3 dir = sweep(fwd, side, half * i / 3);
                    double t = unit(age / 7);
                    Vec3 drop = floor.add(dir.scale(reach * (.35 + .58 * easeOut(t))))
                            .add(0, .12 + (.33 + .08 * (i + 3)) * Math.sin(t * Math.PI), 0);
                    crystal(g, drop, .087, .14, i % 2 == 0 ? midVenom : rimBright, a, i % 2 == 0 ? 0 : 2);
                }
            }
            case "burrow" -> { // Deep toxic-green stealth silk speed ribbons with bright neon rim
                shockRing(g, floor.add(0, .06, 0), 1.45, .18, rimBright, darkVenom, a * .92, 22);
                for (int s : new int[]{-1, 1}) {
                    Vec3 p0 = floor.add(side.scale(s * .55)).add(0, .35, 0);
                    g.line(p0, p0.add(fwd.scale(-2.2)).add(side.scale(s * .35)), .07, tint(darkVenom, a * .95));
                    g.line(p0, p0.add(fwd.scale(-1.8)), .03, tint(rimBright, a));
                }
            }
            case "sac" -> { // A launched venom sac wets the silk that grants stride.
                double r = ClientRoster.number(area, "radius", 2.4);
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
                    // The acid and silk stop at the same gameplay boundary.
                    double puddleGrow = easeOut(Math.min(1, age / 4.0));
                    double pr = r * (0.35 + 0.65 * puddleGrow);
                    double py = floor.y + 0.055;
                    g.lolSurface(
                            new Vec3(floor.x - pr, py, floor.z - pr),
                            new Vec3(floor.x + pr, py, floor.z - pr),
                            new Vec3(floor.x + pr, py, floor.z + pr),
                            new Vec3(floor.x - pr, py, floor.z + pr),
                            0f, 0f, 1f, 1f, tint(0x147826, a * 0.75), 8);
                    orbWeaverWeb3D(g, floor.add(0, .05, 0), r / 1.06, 8, 3,
                            easeOut(age / 8), age, 0x8AC260, rimBright, false, a * .68);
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
                // The advancing silk belongs to CaveWebSurface. Pulse only at its live center.
                if (warning) {
                    double r = ClientRoster.number(area, "radius", 5.0);
                    for (int i = -2; i <= 2; i++) {
                        Vec3 tip = floor.add(sweep(fwd, side, i * .53).scale(r * easeOut(progress)));
                        silkStrand3D(g, floor.add(0, .53, 0), tip, .1, .041, .06, age, darkVenom, rimBright, a, 4);
                    }
                } else {
                    double every = Math.max(1, ClientRoster.number(area, "every", 16));
                    double pulse = age % every / every;
                    if (pulse < .55) {
                        for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                            Vec3 dir = sweep(fwd, side, i * Math.PI / 3 + .25);
                            Vec3 bead = floor.add(dir.scale(.21 + 1.12 * pulse)).add(0, .19 + .24 * Math.sin(pulse * 5.7), 0);
                            crystal(g, bead, .115, .17, rimBright, a * (1 - pulse / .55), 2);
                        }
                    }
                }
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
                // The five-tick telegraph is the throw. The head arrives on the server hit.
                double ext = warning ? .10 + .90 * ease(progress) : 1;
                double curLen = len * ext;
                Vec3 root = floor.add(0, .88, 0);
                Vec3 tip = root.add(fwd.scale(curLen)).add(0, warning ? .33*Math.sin(progress*Math.PI) : 0, 0);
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
                spear(g, shaftTail, tip, 1.9, deep, 0x0F9BB5, aqua, foam, a);
                for (int s : new int[]{-1, 1}) {
                    Vec3 shoulder = tip.subtract(fwd.scale(0.95)).add(side.scale(s * .58));
                    g.line(tip.subtract(fwd.scale(0.95)), shoulder, .07, tint(aqua, a));
                    spear(g, shoulder, tip.add(side.scale(s * .62)).subtract(fwd.scale(.16)), 1.2, deep, aqua, mint, foam, a);
                }
            }
            case "drowned_tide_v6" -> {
                // Q/E Tide Pool (Ref Fig 3-3 P-1/Q-3 & Fig 3-4 E-2): Rich deep-ocean bioluminescent whirlpool water decal
                // + counter-swirling cyan currents & seafoam bubbles, 100% synchronized across its 4.0s lifetime (ZERO pinwheel lines!)
                double r = ClientRoster.number(area, "radius", 2.5);
                Vec3 decalCenter = floor.add(0, -0.02, 0);
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_WHIRLPOOL,
                        decalCenter, r * 1.06, age * 0.048,
                        TexturedVfxRenderer.tint(0xFFFFFF, a * 0.94), false);
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_WHIRLPOOL,
                        decalCenter.add(0, 0.012, 0), r * 0.76, age * 0.088 + 1.35,
                        TexturedVfxRenderer.tint(0x48F5FF, a * 0.50), true);
                // Rising bioluminescent mana bubbles synchronized with pool alpha `a`
                for (int b = 0; b < 5 && g.quads.size() < g.limit; b++) {
                    double bt = (age * 0.06 + b * 0.20) % 1.0;
                    double bang = b * 1.256 + age * 0.05;
                    double brad = r * (0.24 + 0.48 * ((b & 1) == 0 ? 1 : 0.65));
                    Vec3 bubble = floor.add(Math.cos(bang) * brad, 0.06 + 0.92 * bt, Math.sin(bang) * brad);
                    crystal(g, bubble, 0.075, 0.075, b % 2 == 0 ? aqua : foam, a * (0.85 - 0.65 * bt), 2);
                }
            }
            case "riptide" -> { // W (激流破浪 — Ref Fig 3-3 W-2/W-3): Large surging annular water rings & spiraling hydro-streams flowing forward along trident!
                Vec3 livePos = actor != null ? actor.getPosition(partial) : floor;
                Vec3 liveCenter = livePos.add(0, 0.88, 0);
                Vec3 tipSocket = actor != null
                        ? dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                                actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial)
                        : null;
                Vec3 spearAxis = fwd;
                if (tipSocket != null) {
                    Vec3 toTip = tipSocket.subtract(liveCenter);
                    if (toTip.lengthSqr() > 0.08) spearAxis = toTip.normalize();
                }
                Vec3 ringSide = spearAxis.cross(UP);
                if (ringSide.lengthSqr() < 1e-4) ringSide = side;
                else ringSide = ringSide.normalize();
                Vec3 ringUp = ringSide.cross(spearAxis).normalize();

                // 4 thick, forward-surging annular water-wave rings ("大股旋转环形向前的水流") wrapping Drowned & streaming toward trident tip!
                for (int k = 0; k < 4 && g.quads.size() + 28 < g.limit; k++) {
                    double flow = ((age * 0.28) + k * 0.25) % 1.0; // 0 = rear wake -> 1 = trident tip!
                    double zAlong = -1.25 + flow * 2.95;
                    double funnelR = 1.28 * (1.0 - 0.52 * flow) * (0.88 + 0.12 * Math.sin(age * 0.9 + k));
                    double bandW = 0.28 * (1.10 - 0.35 * flow);
                    double ringAlpha = a * Math.sin(Math.clamp(flow * 1.12, 0.05, 0.98) * Math.PI) * 0.95;
                    Vec3 ringCenter = liveCenter.add(spearAxis.scale(zAlong));
                    int segs = 16;
                    double spin = age * 1.35 + k * 1.1;
                    for (int s = 0; s < segs && g.quads.size() + 2 < g.limit; s++) {
                        double a0 = spin + s * (Math.PI * 2.0 / segs);
                        double a1 = spin + (s + 1) * (Math.PI * 2.0 / segs);
                        Vec3 r0 = ringSide.scale(Math.cos(a0)).add(ringUp.scale(Math.sin(a0) * 0.86));
                        Vec3 r1 = ringSide.scale(Math.cos(a1)).add(ringUp.scale(Math.sin(a1) * 0.86));
                        Vec3 in0 = ringCenter.add(r0.scale(Math.max(0.12, funnelR - bandW))).subtract(spearAxis.scale(bandW * 0.65));
                        Vec3 out0 = ringCenter.add(r0.scale(funnelR + bandW * 0.25)).add(spearAxis.scale(bandW * 0.45));
                        Vec3 out1 = ringCenter.add(r1.scale(funnelR + bandW * 0.25)).add(spearAxis.scale(bandW * 0.45));
                        Vec3 in1 = ringCenter.add(r1.scale(Math.max(0.12, funnelR - bandW))).subtract(spearAxis.scale(bandW * 0.65));
                        g.surface(in0, out0, out1, in1, tint((s & 1) == 0 ? deep : aqua, ringAlpha * 0.78), 2);
                        g.line(out0, out1, 0.068, tint((s % 3 == 0) ? foam : aqua, ringAlpha * 0.96));
                    }
                }
                // 3 thick spiraling forward water-ribbon currents converging directly onto the trident tines!
                for (int h = 0; h < 3 && g.quads.size() + 16 < g.limit; h++) {
                    double phaseOff = h * (Math.PI * 2.0 / 3.0) - age * 1.45;
                    Vec3 prev = null;
                    for (int s = 0; s <= 10; s++) {
                        double f = s / 10.0; // 0 = rear -> 1 = forward trident tip
                        double zOff = -1.45 + f * 3.25;
                        double coneR = (1.18 - 0.88 * f) * (0.85 + 0.15 * Math.sin(f * Math.PI));
                        double theta = phaseOff + f * 4.8;
                        Vec3 pt = liveCenter.add(spearAxis.scale(zOff))
                                .add(ringSide.scale(Math.cos(theta) * coneR))
                                .add(ringUp.scale(Math.sin(theta) * coneR * 0.85));
                        if (prev != null) {
                            g.line(prev, pt, 0.18 * (1.10 - 0.50 * f), tint(h == 0 ? foam : (h == 1 ? aqua : 0x0F9BB5), a * 0.94));
                            g.line(prev, pt, 0.075 * (1.10 - 0.50 * f), tint(foam, a * 0.96));
                        }
                        prev = pt;
                    }
                }
                // Flying seafoam water droplets orbiting the corkscrew surge
                for (int d = 0; d < 8 && g.quads.size() < g.limit; d++) {
                    double ang = d * 0.785 + age * 1.1;
                    double rad = 0.85 + (d % 3) * 0.24;
                    Vec3 drop = liveCenter.add(spearAxis.scale(-0.6 + (d % 4) * 0.55))
                            .add(ringSide.scale(Math.cos(ang) * rad)).add(ringUp.scale(Math.sin(ang) * rad * 0.8));
                    crystal(g, drop, 0.075, 0.095, (d & 1) == 0 ? foam : aqua, a * 0.92, 2);
                }
                oceanWaveCrest(g, new Vec3(livePos.x, floor.y, livePos.z), fwd, side, age, deep, aqua, foam, a * 0.92);
            }
            case "shore" -> { // The 3.2-block cleanse wave is independent of the ally's black ward.
                double r = ClientRoster.number(area, "radius", 3.2);
                double wave = easeOut(Math.min(1, age / 6.0));
                shockRing(g, floor.add(0, .10, 0), .6 + (r - .6) * wave, .42, foam, aqua, a, 32);
                shockRing(g, floor.add(0, .14, 0), .4 + (r * .78) * wave, .26, abyss, aqua, a * .92, 26);
                // The tips of the breaking wave stop at the knockback perimeter.
                for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
                    double ang = i * (Math.PI / 6.0) + 0.15;
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 crestBase = floor.add(radial.scale(0.45 + (r - .8) * wave)).add(0, 0.08, 0);
                    Vec3 crestTip = crestBase.add(radial.scale(0.35)).add(0, 0.75 * (1.0 - 0.45 * wave), 0);
                    g.line(crestBase, crestTip, 0.14 * (1.0 - 0.35 * wave), tint(aqua, a * 0.88));
                    g.line(crestBase, crestTip, 0.06, tint(foam, a * 0.96));
                }
            }
            case "surge" -> { // The storm gathers at the weapon socket, away from the target.
                Vec3 liveBase = actor != null ? actor.getPosition(partial) : floor;
                Vec3 tipPos = actor != null
                        ? java.util.Objects.requireNonNullElse(
                                dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(actor.getId(),
                                        dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial),
                                liveBase.add(0, 2.35, 0))
                        : floor.add(0, 2.35, 0);
                // Keep the caster and ground indicators readable through the stacked cloud layers.
                boolean overhead = dev.mobarena.fullmod.client.MobaCamera.active();
                double cloudSize = overhead ? .39 : 1;
                double opacity = overhead ? a * .45 : a;
                // In the overhead view the cloud must stay above the health bar even as the
                // hand swings down. Keep the lightning endpoint on the animated trident.
                Vec3 cloudCenter = overhead ? liveBase.add(0, 4.85, 0) : tipPos.add(0, 1.48, 0);

                // 3 counter-rotating volumetric storm-cloud vortex layers + 4 billowing 3D cloud rim puffs (DROWNED_STORM_CLOUD PNG)!
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_STORM_CLOUD,
                        cloudCenter.add(0, 0.16, 0), 2.85 * cloudSize, age * 0.055,
                        TexturedVfxRenderer.tint(0xD8E8FF, opacity * 0.96), false);
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_STORM_CLOUD,
                        cloudCenter, 2.25 * cloudSize, -age * 0.085 + 1.1,
                        TexturedVfxRenderer.tint(0xFFFFFF, opacity * 0.94), false);
                TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_STORM_CLOUD,
                        cloudCenter.add(0, -0.10, 0), 1.65 * cloudSize, age * 0.14,
                        TexturedVfxRenderer.tint(0x68D8FF, opacity * 0.72), true);
                for (int c = 0; c < 4; c++) {
                    double ang = c * (Math.PI * 0.5) + age * 0.06;
                    Vec3 billow = cloudCenter.add(Math.cos(ang) * 1.18 * cloudSize, 0.08 * ((c & 1) == 0 ? 1 : -1), Math.sin(ang) * 1.18 * cloudSize);
                    TexturedVfxRenderer.addBillboard(TexturedVfxRenderer.DROWNED_STORM_CLOUD,
                            billow, 0.95 * cloudSize, (float) (age * 0.04 + c * 1.2),
                            TexturedVfxRenderer.tint(0xBACCE8, opacity * 0.76), false);
                }
                // Internal cloud-to-cloud branching electric veins + vertical lightning conduit into raised trident!
                for (int v = 0; v < 3; v++) {
                    double vang = v * 2.09 + age * 0.35;
                    Vec3 rimPt = cloudCenter.add(Math.cos(vang) * 1.65 * cloudSize, -0.06, Math.sin(vang) * 1.65 * cloudSize);
                    bolt(g, cloudCenter, rimPt, 4, 0.22, 0.045, stormViolet, aqua, opacity * 0.86, age * 1.9 + v * 2.7);
                }
                bolt(g, cloudCenter, tipPos, 5, 0.18, 0.075, aqua, 0xFFFFFF, a * 0.98, age * 1.8);
                // Prismarine storm-rune circle & rising rain/mist shafts around Drowned (Ref Fig 3-4 R-1)!
                shockRing(g, liveBase.add(0, 0.08, 0), 2.15, 0.16, aqua, deep, a * 0.88, 28);
                shockRing(g, liveBase.add(0, 0.09, 0), 1.55, 0.09, foam, stormViolet, a * 0.78, 22);
                for (int rIdx = 0; rIdx < 6 && g.quads.size() < g.limit; rIdx++) {
                    double rang = rIdx * (Math.PI / 3.0) + age * 0.05;
                    Vec3 p0 = liveBase.add(Math.cos(rang) * 1.85, 0.10, Math.sin(rang) * 1.85);
                    g.line(p0, p0.add(0, 1.35, 0), 0.028, tint(aqua, a * 0.52));
                }
                // Only the server's confirmed impact chain may point to actual victims.
                double voltage = warning ? unit(progress) : Math.pow(1 - (age % 10) / 10, 3);
                crystal(g, tipPos, .12 + .12*voltage, .18 + .13*voltage, foam, a*.9, 2);
            }
        }
    }

    /** Source + type identify the ward even on an ally using a different costume.
     * The caller checks visibility and ends this drawing on shield expiry or consumption. */
    static boolean drawSourceShield(GpuSkillFx.Geometry g, String kind, Entity actor, double age, double a, float partial) {
        boolean black, tide;
        switch (kind) {
            case "shield_style:universal:ender_dragon" -> {
                Vec3 chest = actor.getPosition(partial).add(0,1.3,0);
                Vec3 front = flatDir(actor.getViewVector(partial)), side = rightOf(front);
                for (int i=0; i<5 && g.quads.size()<g.limit; i++) {
                    Vec3 normal = sweep(front,side,(i-2)*.6);
                    Vec3 scale = chest.add(normal.scale(.88+.38*easeOut(age/5)))
                            .add(0,.12*Math.cos(i*2+age*.21),0);
                    Vec3 top = scale.add(0,.29,0), tip = scale.add(0,-.36,0);
                    Vec3 rim = rightOf(normal).scale(.24), ridge = scale.add(normal.scale(.17));
                    g.surface(top, scale.add(rim), tip, ridge, tint(0x402867,a*.76),0);
                    g.surface(top, ridge, tip, scale.subtract(rim), tint(0x8958A9,a*.82),0);
                    g.line(top, ridge, .028, tint(0xF7CDFF,a));
                    g.line(ridge, tip, .018, tint(0xC07EFF,a));
                }
                return true;
            }
            case "shield_style:black:drowned" -> { black = true; tide = true; }
            case "shield_style:black:elder_guardian" -> { black = true; tide = false; }
            case "shield_style:universal:drowned" -> { black = false; tide = true; }
            case "shield_style:universal:elder_guardian" -> { black = false; tide = false; }
            default -> { return false; }
        }
        Vec3 base = actor.getPosition(partial);
        double spread = Math.clamp(actor.getBbWidth()*.8+.30,.72,1.32) + .1*(1-ease(age/5));
        double high = Math.clamp(actor.getBbHeight(),1.35,2.4);
        int rim = black ? (tide ? 0x21DDF9 : 0x51EDCD) : 0xEFFCFF;
        int body = black ? 0x0D2038 : 0xA7D5D8;
        // Immunity has a closed dark shell and vertical glyphs. Ordinary absorption
        // leaves wide gaps between white fins so both layers can coexist and read.
        if (black) hexDome(g, base, spread, high, 6, age*.041, body, rim, a*.86);
        for (int i=0; i<4 && g.quads.size()<g.limit; i++) {
            double angle = i*Math.PI*.5 + (black ? -.042 : .085)*age;
            Vec3 radial = new Vec3(Math.cos(angle),0,Math.sin(angle));
            Vec3 center = base.add(radial.scale(spread+(black?.04:.14)))
                    .add(0,high*(black?.52:.35)+.09*Math.sin(i+age*.25),0);
            Vec3 tangent = rightOf(radial);
            if (tide) {
                Vec3 crest = center.add(0,black?.43:.24,0);
                Vec3 spray = center.add(tangent.scale(.39)).add(0,-.21,0);
                g.surface(crest,center.add(tangent.scale(.19)),spray,center.add(0,-.24,0),tint(body,a*.78),1);
                g.line(crest,spray,.038,tint(rim,a));
                crystal(g,crest.add(0,.12,0),.055,.09,black ? 0x5CF2AD : rim,a,2);
            } else {
                fistBox(g,center,radial,tangent,UP,.055,.16,black?.28:.14,black ? 0x071122 : 0x5DA4AA,body,rim,a*.86);
                Vec3 ridge = center.add(radial.scale(.06));
                g.line(ridge.subtract(tangent.scale(.16)),ridge.add(tangent.scale(.16)),.022,tint(rim,a));
                if (black) g.line(ridge.add(0,-.27,0),ridge.add(0,.27,0),.026,tint(rim,a));
            }
        }
        return true;
    }

    /** Never restart a pulse when the last hit is already fading into the field's afterimage. */
    private static double pulseAge(JsonObject area, double age, int hitCount, double defaultEvery) {
        double every = Math.max(1, ClientRoster.number(area, "every", defaultEvery));
        return age - Math.min(hitCount-1, Math.floor(age/every))*every;
    }

    private static void drawElderGuardian(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                          Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int laser = 0xFF6B2B, gold = 0xFFE885, teal = 0x2DE2D0, foam = 0xE8FFFF, spine = 0x162629;
        switch (skill) {
            case "ray" -> { // LOL Viktor Death-Ray style 12-block volumetric plasma beam + seared molten ground cut!
                double len = ClientRoster.number(area, "length", 12);
                Vec3 eye = floor.add(0, 1.05, 0);
                Vec3 beamEnd = eye.add(fwd.scale(len));
                if (warning) {
                    lolPlasmaLaser(g, eye, beamEnd, 0.08 + 0.08 * progress, age, teal, gold, a * 0.72, false);
                    for (int sign=-1; sign<=1; sign+=2) {
                        Vec3 rail = floor.add(side.scale(sign*ClientRoster.number(area,"radius",1)));
                        g.line(rail, rail.add(fwd.scale(len)), .018, tint(teal,a*(.33+.37*progress)));
                    }
                    shockRing(g, floor.add(0, .10, 0), 1.35 * (1.15 - 0.35 * progress), .10, 0xFFFFFF, teal, a * 0.85, 20);
                } else {
                    double pulse = 1-ease(pulseAge(area,age,3,10)/4);
                    lolPlasmaLaser(g, eye, beamEnd, .20+.16*pulse, age, teal, laser, a*(.66+.34*pulse), true);
                    crystal(g,eye,.14+.12*pulse,.19+.12*pulse,gold,a,2);
                }
            }
            case "reef" -> { // The reef occupies the outer 16 blocks of a 5x5 grid.
                Vec3 center = new Vec3(Math.floor(floor.x)+.5, floor.y+.08, Math.floor(floor.z)+.5);
                double rise = warning ? .22*progress : .22+.50*easeOut(age/4);
                for (int i=0; i<4; i++) {
                    Vec3 outward = new Vec3(Math.cos(i*Math.PI*.5),0, Math.sin(i*Math.PI*.5));
                    Vec3 edge = center.add(outward.scale(2)), along = rightOf(outward);
                    Vec3 a0 = edge.subtract(along.scale(2)), a1 = edge.add(along.scale(2));
                    g.line(a0,a1,.055,tint(teal,a*.88));
                    g.line(a0.add(0,rise,0),a1.add(0,rise,0),.035,tint(foam,a*.77));
                    crystal(g,a0.add(0,rise,0),.11,rise*.73,teal,a,2);
                }
            }
            case "warding_tide" -> { // The field cleanses. Only resolved recipients get the ward.
                double r = ClientRoster.number(area, "radius", 5.0);
                double wave = easeOut(Math.min(1, age / 7.0));
                shockRing(g, floor.add(0, .10, 0), .8 + (r - .8) * wave, .36, foam, teal, a, 36);
                // Low ancient stone-brick parapet wall wrapping the base of the dome (matching warding_tide.png icon!)
                int segs = 10;
                double pr = .8 + (r-.8)*wave;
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
                double beat = pulseAge(area,age,3,20)/8;
                whirlpoolEye(g, floor, r, age, 0x0A242E, teal, foam, a * (.82 + .18*(1-ease(beat))));
                if (beat < 1) {
                    for (int i=0; i<5; i++) {
                        Vec3 dir = sweep(fwd,side,i*Math.PI*.4+beat);
                        Vec3 p = floor.add(dir.scale(r*(.9-.8*easeOut(beat)))).add(0,.18+.28*Math.sin(beat*Math.PI),0);
                        crystal(g,p,.095,.17,foam,a*(1-beat),2);
                    }
                }
            }
        }
    }

    private static void drawEnderDragon(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                        Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, float partial) {
        int mag = 0xD946FF, pink = 0xFFB5FF, violet = 0x7B2CBF, spine = 0x160824;
        Vec3 bodyCenter = actor != null ? actor.getPosition(partial).add(0, 1.45, 0) : floor.add(0, 1.45, 0);
        switch (skill) {
            case "breath" -> {
                double len = ClientRoster.number(area, "length", 9.5);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 60) * 0.5);
                if (warning) {
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len, half, .22, pink, violet, a * .85, 24);
                    shockArc(g, floor.add(0, .12, 0), fwd, side, len * Math.max(.1, progress), half, .28, pink, mag, a * .95, 24);
                    return;
                }
                // The mouth moves with the neck. The field edges stay on the accepted heading.
                Vec3 mouth = NativeSkillScenes.dragonMouth(actor, partial);
                if (mouth == null || mouth.distanceToSqr(floor) > 25) mouth = floor.add(0,1.55,0);
                double interval = Math.max(1,ClientRoster.number(area,"every",9));
                double beat = unit(pulseAge(area,age,4,9)/interval);
                double pulse = 1-ease(beat*2.8);
                breathPlume(g, mouth, floor, fwd, side, len, half, age, violet, mag, pink, a*(.72+.28*pulse));
                crystal(g,mouth,.15+.13*pulse,.11+.09*pulse,pink,a,2);
                if (beat < .8) shockArc(g, floor.add(0,.18,0), fwd,side,len*(.19+.81*easeOut(beat/.8)),
                        half,.15,pink,mag,a*(1-beat),18);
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
            case "glide" -> {
                // At wind-up hover is still the old form. The server switches it on release.
                boolean landing = actor != null && (warning == ClientHover.active(actor.getId()));
                double step = warning ? 0 : easeOut(age/6);
                for (int sign=-1; sign<=1; sign+=2) {
                    Vec3 flank = side.scale(sign);
                    Vec3 wing = bodyCenter.add(flank.scale(1.4+1.45*(landing ? 1-step : step)));
                    Vec3 wingTip = wing.add(0,landing ? 1-1.55*step : -.64+1.6*step,0);
                    Vec3 shoulder = bodyCenter.add(flank.scale(.52));
                    g.line(shoulder,wingTip,.11,tint(mag,a*.76));
                    g.line(shoulder,wingTip,.037,tint(pink,a));
                    if (warning) continue;
                    for (int j=0; j<4 && g.quads.size()<g.limit; j++) {
                        double flutter = easeOut((age-j*.42)/6);
                        Vec3 base = floor.add(flank.scale(.8+j*.31)).add(fwd.scale(.64-j*.44));
                        if (landing) {
                            Vec3 chip = base.add(flank.scale(.68*flutter)).add(0,.10+.47*Math.sin(flutter*Math.PI),0);
                            crystal(g,chip,.13,.25-.16*flutter,j%2==0 ? violet : mag,a,0);
                            g.line(base,chip,.032,tint(pink,a*.88));
                        } else {
                            Vec3 plume = base.add(flank.scale(.46*flutter)).add(0,.22+1.58*flutter,0);
                            g.line(base,plume,.044,tint(violet,a*.78));
                            crystal(g,plume,.082,.16,pink,a,2);
                        }
                    }
                }
                // The landing shield has an independent cooldown. Its scales are rendered only
                // by drawSourceShield while the authoritative shield is still active.
            }
            case "cloud" -> { // 13-block jagged dark obsidian ground chasm + undulating dimensional void plasma curtain!
                double len = ClientRoster.number(area, "length", 13);
                double halfW = ClientRoster.number(area, "radius", .7);
                if (warning) {
                    energyLane(g, floor, fwd, side, len, halfW * (.5 + .4 * progress), .12, spine, mag, pink, a * .88);
                    bolt(g, floor.add(0, .16, 0), floor.add(fwd.scale(len)).add(0, .16, 0),
                            10, .32, .08, mag, pink, a * .92, age * .4);
                } else {
                    double pulse = 1-ease(pulseAge(area,age,4,10)/5);
                    voidCurtain(g, floor, fwd, side, len, halfW, 2.35+.75*pulse, age, spine, mag, pink, a*(.74+.26*pulse));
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
        if (hero.equals("charged_creeper") && skill.equals("anger_hit")) {
            PowderCastVisuals.lightning(g, rawAt, age, a);
            return;
        }
        if (hero.equals("charged_creeper") && skill.equals("spark") && (flags & Wire.CUE_EMPOWERED) != 0
                && rawHeading.lengthSqr() > .01) {
            Vec3 to = rawAt.add(rawHeading.scale(dev.mobarena.fullmod.data.SurgeCue.distance(flags)));
            if (CombatVisibility.region(net.minecraft.client.Minecraft.getInstance(), to)) {
                bolt(g, rawAt, to, 7, .2, .059, 0x2163ED, 0xE6FBFF, a, age * 1.7);
                crystal(g, to, .16, .25, 0x87F9FF, a, 2);
            }
            return;
        }
        if (hero.equals("elder_guardian") && skill.equals("ray")) {
            targetBullseye(g, floor, age, 0xFF6B2B, 0x2DE2D0, a);
            return;
        }
        if (hero.equals("drowned") && skill.equals("surge")) {
            boolean chain = (flags & Wire.CUE_EMPOWERED) != 0;
            // Zero direction identifies the confirmed first strike. Ordinary hit feedback is
            // already handled by the on-victim effect and must not fire another bolt.
            if (!chain && rawHeading.lengthSqr() > 1e-6) return;
            Vec3 to = chain ? rawAt.add(rawHeading.scale(dev.mobarena.fullmod.data.SurgeCue.distance(flags)))
                    : rawAt.add(0,.88,0);
            if (!CombatVisibility.region(net.minecraft.client.Minecraft.getInstance(),to)) return;
            Vec3 from = chain ? rawAt : to.add(0,4.4,0);
            double flash = a * (1-ease((age-1)/5));
            if (flash <= .01) return;
            bolt(g, from, to, 7, .34, chain ? .074 : .122, 0x1CE8FF, 0xFFFFFF, flash, age * 1.5);
            bolt(g, from, to, 6, .40, .042, 0x9B5CFF, 0xE6FFFF, flash * .92, age * 1.8 + 3.1);
            if (!chain) shockRing(g, floor, .25+1.05*easeOut(age/5), .20, 0xFFFFFF, 0x1CE8FF, flash, 18);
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

    /** Renders active on-victim body & ground VFX for Drowned Q/W/E/R, Zombie Q, and Skeleton Q/R (Ref Fig 1-3, 2-3, 3-3, 3-4). */
    private static void drawConfirmedVictimFx(GpuSkillFx.Geometry g, net.minecraft.client.multiplayer.ClientLevel world,
                                              net.minecraft.client.Minecraft client, long nowNanos,
                                              double ageTicks, float partial) {
        VICTIM_FX.entrySet().removeIf(e -> nowNanos >= e.getValue().endNanos());
        for (VictimFx fx : VICTIM_FX.values()) {
            if (g.quads.size() + 24 >= g.limit) break;
            Entity rawVictim = world.getEntity(fx.victimId());
            if (!(rawVictim instanceof net.minecraft.world.entity.LivingEntity victim) || !victim.isAlive()
                    || victim.isSpectator() || !dev.mobarena.fullmod.client.CombatVisibility.feedback(client, victim)) continue;
            Vec3 vPos = victim.getPosition(partial);
            if (vPos.distanceToSqr(g.eye) > 56 * 56) continue;
            double p = Math.clamp((double) (nowNanos - fx.startNanos()) / Math.max(1L, fx.endNanos() - fx.startNanos()), 0.0, 1.0);
            double a = Math.min(1.0, (1.0 - p) * 2.4);
            double h = victim.getBbHeight();
            Vec3 chest = vPos.add(0, h * 0.56, 0);
            Vec3 feet = vPos.add(0, 0.06, 0);
            Entity caster = fx.casterId() >= 0 ? GpuSkillFx.visibleActor(fx.casterId()) : null;
            SkinEffects.source(caster);

            switch (fx.hero() + ":" + fx.skill()) {
                case "drowned:tines" -> { // Ref Fig 3-3 Q-3: Twin glowing cyan water-chains from Drowned + swirling water wraps & splash on enemy!
                    if (caster instanceof net.minecraft.world.entity.LivingEntity && caster.distanceToSqr(victim) < 16 * 16) {
                        Vec3 hand = java.util.Objects.requireNonNullElse(
                                dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                                        caster.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial),
                                caster.getPosition(partial).add(0, 1.05, 0));
                        Vec3 cDir = chest.subtract(hand);
                        Vec3 cSide = cDir.horizontalDistanceSqr() > 1e-4 ? rightOf(cDir) : new Vec3(1, 0, 0);
                        metalChain3D(g, hand.add(cSide.scale(0.14)), chest.add(cSide.scale(0.16)), 0.34, 0.08, 0x0B5878, 0x1CE8FF, 0xE6FFFF, a * 0.96);
                        metalChain3D(g, hand.subtract(cSide.scale(0.14)), chest.subtract(cSide.scale(0.16)), 0.34, 0.08, 0x0B5878, 0x1CE8FF, 0xE6FFFF, a * 0.96);
                    }
                    shockRing(g, chest, 0.62, 0.11, 0xE6FFFF, 0x1CE8FF, a * 0.94, 18);
                    shockRing(g, vPos.add(0, h * 0.32, 0), 0.56, 0.09, 0x1CE8FF, 0x0B4F6C, a * 0.88, 16);
                    for (int d = 0; d < 6 && g.quads.size() < g.limit; d++) {
                        double ang = d * 1.047 + ageTicks * 0.35;
                        Vec3 drop = chest.add(Math.cos(ang) * (0.45 + 0.35 * p), 0.35 * Math.sin(p * Math.PI) + (d % 2) * 0.22 - 0.12, Math.sin(ang) * (0.45 + 0.35 * p));
                        crystal(g, drop, 0.075, 0.10, (d & 1) == 0 ? 0xE6FFFF : 0x1CE8FF, a * 0.92, 2);
                    }
                }
                case "drowned:riptide" -> { // Ref Fig 3-3 W-3: Crashing seafoam splash burst on enemy + swirling tidal slow ring around feet!
                    shockRing(g, feet, 0.82, 0.16, 0xE6FFFF, 0x1CE8FF, a * 0.94, 20);
                    shockRing(g, chest, 0.52 + 0.35 * easeOut(p), 0.12 * (1.0 - 0.4 * p), 0x1CE8FF, 0x0B4F6C, a * 0.88, 16);
                    for (int d = 0; d < 6 && g.quads.size() < g.limit; d++) {
                        double ang = d * 1.047 + ageTicks * 0.28;
                        Vec3 drop = feet.add(Math.cos(ang) * 0.68, 0.25 + ((ageTicks * 0.09 + d * 0.17) % 1.0) * 0.85, Math.sin(ang) * 0.68);
                        crystal(g, drop, 0.07, 0.095, (d & 1) == 0 ? 0xE6FFFF : 0x1CE8FF, a * 0.90, 2);
                    }
                }
                case "drowned:shore" -> { // Ref Fig 3-4 E-2: Foaming ocean knockback splash on pushed enemy!
                    double burst = easeOut(p);
                    shockRing(g, feet, 0.45 + 0.75 * burst, 0.18 * (1.0 - 0.4 * p), 0xE6FFFF, 0x1CE8FF, a * 0.94, 18);
                    for (int d = 0; d < 5 && g.quads.size() < g.limit; d++) {
                        double ang = d * 1.256 + 0.3;
                        Vec3 spray = chest.add(Math.cos(ang) * (0.35 + 0.55 * burst), 0.25 * (1.0 - p), Math.sin(ang) * (0.35 + 0.55 * burst));
                        crystal(g, spray, 0.08, 0.11, 0xE6FFFF, a * 0.90, 2);
                    }
                }
                case "drowned:surge" -> { // Ref Fig 3-4 R-2/R-3: Crackling cyan-violet body arcs + ionized electric water puddle + overhead storm mark!
                    TexturedVfxRenderer.addGroundDecal(TexturedVfxRenderer.DROWNED_WHIRLPOOL,
                            vPos.add(0, 0.035, 0), 1.08, ageTicks * 0.09,
                            TexturedVfxRenderer.tint(0x48E8FF, a * 0.72), true);
                    shockRing(g, feet, 0.92, 0.14, 0x1CE8FF, 0x9B5CFF, a * 0.92, 20);
                    // Jumping cyan & storm-violet lightning arcs across the enemy's body and floor!
                    for (int b = 0; b < 3 && g.quads.size() + 8 < g.limit; b++) {
                        double a0 = b * 2.09 + ageTicks * 0.45;
                        Vec3 p0 = feet.add(Math.cos(a0) * 0.58, 0.08, Math.sin(a0) * 0.58);
                        Vec3 p1 = chest.add(Math.cos(a0 + 1.4) * 0.42, 0.32 * ((b & 1) == 0 ? 1 : -1), Math.sin(a0 + 1.4) * 0.42);
                        bolt(g, p0, p1, 4, 0.16, 0.048, b == 0 ? 0x9B5CFF : 0x1CE8FF, 0xFFFFFF, a * 0.96, ageTicks * 1.9 + b * 2.3);
                    }
                    // Overhead swirling cyan storm-slow vortex mark (Ref Fig 3-4 R-3)
                    SkinEffects.clear();
                    Vec3 headMark = vPos.add(0, h + 0.55, 0);
                    g.ring(headMark, UP, 0.24, 0.048, tint(0x1CE8FF, a * 0.95), 14);
                    g.ring(headMark.add(0, 0.02, 0), UP, 0.13, 0.036, tint(0xE6FFFF, a * 0.95), 12);
                }
                case "zombie:lunge" -> { // Ref Fig 2-3 Q-3: Toxic-green corrosive acid puddle + overhead crimson broken-shield armor-break icon!
                    shockRing(g, feet, 0.78, 0.15, 0x8CFF4A, 0x3E6822, a * 0.88, 18);
                    for (int s = 0; s < 4 && g.quads.size() < g.limit; s++) {
                        double ang = s * 1.57 + ageTicks * 0.18;
                        double lift = ((ageTicks * 0.08 + s * 0.25) % 1.0) * 0.95;
                        crystal(g, feet.add(Math.cos(ang) * 0.48, 0.10 + lift, Math.sin(ang) * 0.48),
                                0.068, 0.10, 0x8CFF4A, a * (0.90 - 0.55 * (lift / 0.95)), 2);
                    }
                    SkinEffects.clear();
                    Vec3 shieldAt = vPos.add(0, h + 0.58, 0);
                    Vec3 camSide = rightOf(g.eye.subtract(shieldAt));
                    g.line(shieldAt.subtract(camSide.scale(0.20)).add(0, 0.20, 0), shieldAt.add(camSide.scale(0.20)).add(0, 0.20, 0), 0.042, tint(0xFF3838, a * 0.96));
                    g.line(shieldAt.subtract(camSide.scale(0.20)).add(0, 0.20, 0), shieldAt.add(0, -0.22, 0), 0.042, tint(0xFF3838, a * 0.96));
                    g.line(shieldAt.add(camSide.scale(0.20)).add(0, 0.20, 0), shieldAt.add(0, -0.22, 0), 0.042, tint(0xFF3838, a * 0.96));
                    // Jagged crack splitting the shield icon!
                    g.line(shieldAt.add(camSide.scale(0.08)).add(0, 0.22, 0), shieldAt.subtract(camSide.scale(0.08)).add(0, -0.20, 0), 0.032, tint(0xFFF0B8, a * 0.98));
                }
                case "skeleton:shaft", "skeleton:palisade" -> { // Ref Fig 1-3 Q-3 & Fig 1-4 R-3: Pale-jade bone-chain shackles & bone splinters!
                    shockRing(g, chest, 0.58, 0.095, 0xF2EFE0, 0x72F0D2, a * 0.92, 16);
                    shockRing(g, feet.add(0, 0.18, 0), 0.62, 0.10, 0x9EFFEA, 0x4ED8B4, a * 0.90, 16);
                    for (int b = 0; b < 4 && g.quads.size() < g.limit; b++) {
                        double ang = b * 1.57 + ageTicks * 0.25;
                        Vec3 bonePt = chest.add(Math.cos(ang) * 0.54, ((b & 1) == 0 ? 0.18 : -0.18), Math.sin(ang) * 0.54);
                        crystal(g, bonePt, 0.065, 0.11, 0xF2EFE0, a * 0.92, 0);
                    }
                }
            }
        }
    }
}
