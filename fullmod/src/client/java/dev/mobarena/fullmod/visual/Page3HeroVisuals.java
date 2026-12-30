package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** v2.0 procedural 3D physical & shader VFX for Roster Page 3 (Phantom through Skeleton Horse Rider). */
final class Page3HeroVisuals {
    private Page3HeroVisuals() {}

    static boolean handles(String hero) {
        return switch (hero) {
            case "phantom", "piglin", "piglin_brute", "pillager",
                 "ravager", "silverfish", "skeleton", "skeleton_horse_rider" -> true;
            default -> false;
        };
    }

    /** Single-frame hit regions need enough time to finish their mesh animation after the server closes them. */
    static int releaseTail(String hero, String skill) {
        return switch (hero) {
            case "phantom" -> skill.equals("dive") || skill.equals("bank") ? 11 : 0;
            case "piglin_brute" -> switch (skill) {
                case "axe", "stamp" -> 11;
                case "fervor" -> 15;
                default -> 0;
            };
            case "ravager" -> skill.equals("uppercut") || skill.equals("poppy") ? 11 : 0;
            // A purpose-built tail suppresses the legacy circular prison mesh on the last pulse.
            case "skeleton" -> skill.equals("palisade") ? 8 : 0;
            case "silverfish" -> switch (skill) {
                case "gnaw" -> 10;
                case "masonry" -> 12;
                case "fault" -> 16;
                default -> 0;
            };
            case "skeleton_horse_rider" -> skill.equals("edge") || skill.equals("sidestep") ? 12 : 0;
            default -> 0;
        };
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, float partial) {
        draw(g, hero, skill, area, phase, warning, at, heading, actor, age, progress, alpha, region, flags, 0, partial);
    }

    static void draw(GpuSkillFx.Geometry g, String hero, String skill, JsonObject area, int phase,
                     boolean warning, Vec3 at, Vec3 heading, Entity actor, double age, double progress,
                     float alpha, ClientRegions.Sample region, int flags, int serial, float partial) {
        if (!handles(hero) || alpha < 0.01 || g.quads.size() >= g.limit) return;
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 side = rightOf(fwd);
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        double originH = (phase == Wire.CUE_IMPACT || anchor.equals("ground") || anchor.equals("lock"))
                ? 0 : ClientRoster.number(area, "originHeight", 0);
        double floorY = region != null || (flags & Wire.CUE_TERMINAL) != 0 ? at.y - originH
                : (actor != null && !anchor.equals("ground") && !anchor.equals("lock") && phase != Wire.CUE_IMPACT
                        ? Math.min(at.y, actor.getPosition(partial).y) : at.y - originH);
        Vec3 floor = new Vec3(at.x, floorY + 0.06, at.z);
        double a = Math.clamp(alpha, 0, 1);

        if (phase == Wire.CUE_IMPACT) {
            // A single terminal cue owns the area, even when there are no victims.
            // Per-victim sparks below must never replay the entire burst.
            if ((flags & Wire.CUE_TERMINAL) != 0) {
                double delay = ClientRoster.number(area, "delay", 0);
                double releaseAge = age - delay;
                if (area.has("tail") && releaseAge >= ClientRoster.number(area, "tail", 0)) return;
                if (hero.equals("phantom") && skill.equals("climb")) {
                    nightPlumes(g, floor, fwd, side, ClientRoster.number(area, "radius", 2.35),
                            age, releaseAge, a);
                    return;
                }
                if (hero.equals("piglin") && skill.equals("bargain_pearl")) {
                    pearlBurst(g, floor, fwd, side, ClientRoster.number(area, "radius", 2.25),
                            age, releaseAge, a);
                    return;
                }
                if (hero.equals("piglin_brute") && skill.equals("stride")) {
                    splinterArmor(g, floor, fwd, side, ClientRoster.number(area, "radius", 2.1), age, a);
                    return;
                }
            }
            drawImpact(g, hero, skill, floor, fwd, side, actor, age, a, flags, partial);
            return;
        }
        // A CAST can outlive its one-tick region. Leave the release at the recorded contact point.
        if (phase == Wire.CUE_CAST && releaseTail(hero, skill) > 0 && (flags & Wire.CUE_TERMINAL) == 0) return;
        long trailBase = (((long) (actor != null ? actor.getId() : 0)) << 32) | (serial & 0xFFFFFFFFL);
        switch (hero) {
            case "phantom" -> drawPhantom(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, flags, trailBase, partial);
            case "piglin" -> {
                Vec3 origin = actor != null && skill.equals("bargain_ward") ? actor.getPosition(partial) : floor;
                drawPiglin(g, skill, area, phase, warning, origin, fwd, side, actor, age, progress, a, region, trailBase, partial);
            }
            case "piglin_brute" -> drawPiglinBrute(g, skill, area, phase, warning, floor, fwd, side, age, progress, a, actor, region, trailBase, partial);
            case "pillager" -> drawPillager(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, flags, region, trailBase, partial);
            case "ravager" -> drawRavager(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, flags, partial);
            case "silverfish" -> {
                if (!warning && skill.equals("gnaw") && ((flags & Wire.CUE_CONSUMED) != 0
                        || "camouflage".equals(ClientRoster.string(area, "_consumedBuff", ""))))
                    SilverfishVisuals.ambush(g, floor, fwd, side, ClientRoster.number(area, "radius", 2.8), age, a);
                drawSilverfish(g, skill, area, warning, floor, fwd, side, age, progress, a);
            }
            case "skeleton" -> drawSkeleton(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, region, trailBase, serial, partial);
            case "skeleton_horse_rider" -> drawHorseRider(g, skill, area, phase, warning, floor, fwd, side, actor, age, progress, a, flags, trailBase, partial);
        }
    }

    private static Vec3 phantomTailPos(Entity actor, Vec3 fallbackFloor, Vec3 fwd, float partial) {
        if (actor != null) {
            Vec3 pos = actor.getPosition(partial);
            Vec3 look = flatDir(actor.getViewVector(partial));
            return pos.add(0, 0.72, 0).subtract(look.scale(0.62));
        }
        return fallbackFloor.add(0, 0.85, 0).subtract(fwd.scale(0.55));
    }

    private static void drawPhantom(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                    Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a,
                                    int flags, long trailBase, float partial) {
        int night = 0x101E36, star = 0x3E74B8, moon = 0xE8ECE4, jade = 0x28EA7C;
        switch (skill) {
            case "climb" -> { // Skill 1: Tail-attached nocturnal starlight trail stretching and fading behind the phantom
                Vec3 tailPos = phantomTailPos(actor, floor, fwd, partial);
                long key = trailBase ^ 0x434C494DL;
                // On a fast blink, seed from takeoff tail toward live tail so the ribbon stretches cleanly behind the phantom
                if (phase == Wire.CUE_CAST && age < 1.2 && actor != null) {
                    Vec3 takeoffTail = floor.add(0, 0.72, 0).subtract(fwd.scale(0.55));
                    if (takeoffTail.distanceToSqr(tailPos) > 0.36) {
                        for (int s = 0; s < 3; s++) {
                            recordTrail(key, takeoffTail.lerp(tailPos, s / 3.0), 0.34, moon, star, a * 0.90, 0.44);
                        }
                    }
                }
                if (phase == Wire.CUE_CAST && age < 6)
                    recordTrail(key, tailPos, 0.34, moon, star, a * 0.90, 0.44);
                // Split the takeoff wisp from the stationary feathers at the true destination.
                double puffFade = Math.max(0.0, 1.0 - age / 4.2);
                if (puffFade > 0.02) {
                    Vec3 mid = floor.add(0, 0.95, 0);
                    for (int s : new int[]{-1, 1}) {
                        Vec3 wing = mid.add(side.scale(s * (0.45 + 0.45 * (1.0 - puffFade))));
                        g.line(mid, wing.subtract(fwd.scale(0.55)), 0.09 * puffFade, tint(star, a * puffFade * 0.85));
                    }
                }
            }
            case "bank" -> { // Skill 2: Wing-shake sleep dust drifting down -> dreamy starlight sleep zone
                double r = ClientRoster.number(area, "radius", 2.6);
                if (warning) {
                    shockRing(g, floor.add(0, .10, 0), r, .15, star, night, a * .82, 26);
                    shockRing(g, floor.add(0, .12, 0), r * Math.max(0.12, 1.0 - progress), .13, moon, star, a * .88, 22);
                    // Swirling sleep-powder motes drifting gently downward into the target zone
                    for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                        double ang = age * 0.24 + i * (Math.PI * 0.25);
                        double fall = (progress + i * 0.13) % 1.0;
                        double rad = r * (0.28 + 0.52 * (1.0 - fall * 0.35));
                        Vec3 mote = floor.add(Math.cos(ang) * rad, 1.95 * (1.0 - fall) + 0.18, Math.sin(ang) * rad);
                        crystal(g, mote, 0.09, 0.11, i % 2 == 0 ? moon : 0xB8C6FF, a * 0.88 * Math.sin(fall * Math.PI), 2);
                    }
                } else {
                    // At the sleep tick the drifting dust folds into a feathered crescent.
                    double fold = easeOut(age / 6);
                    Vec3 crescent = floor.add(0, .26 + .55 * fold, 0);
                    for (int j = -3; j <= 3; j++) {
                        Vec3 d = sweep(fwd, side, .50 * j);
                        feather(g, crescent.add(d.scale(.35 + .32 * fold)), d, .80 - .12 * Math.abs(j), a);
                    }
                    shockRing(g, floor.add(0, .10, 0), r, .13, moon, star, a * .62, 28);
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = age * .22 + i * Math.PI / 3;
                        double h = .45 + .75 * ((age * .12 + i * .21) % 1.0);
                        Vec3 p = floor.add(Math.cos(ang) * (r * .58), h, Math.sin(ang) * (r * .58));
                        crystal(g, p, .13, .17, i % 2 == 0 ? moon : star, a * .90, 2);
                    }
                }
            }
            case "dive" -> { // Skill 3: Tail-following dive trail during flight; dream-shatter impact ONLY on landing
                double r = ClientRoster.number(area, "radius", 2.2);
                boolean landed = !warning && (phase == Wire.CUE_FIELD_START || phase == Wire.CUE_IMPACT || (flags & Wire.CUE_TERMINAL) != 0);
                if (!landed) {
                    // Attach live trail to phantom's tail while airborne — never spawn trail at destination!
                    Vec3 tailPos = phantomTailPos(actor, floor, fwd, partial);
                    recordTrail(trailBase ^ 0x44495645L, tailPos, 0.42, jade, star, a * 0.92, 0.46);
                    if (warning) {
                        // Crisp contracting landing telegraph ring on the ground
                        shockRing(g, floor.add(0, .10, 0), r, .15, star, night, a * .82, 26);
                        shockRing(g, floor.add(0, .12, 0), r * Math.max(0.15, 1.0 - progress), .12, moon, jade, a * .86, 22);
                    }
                } else {
                    // Dream-shatter landing burst only on actual touchdown
                    double wave = easeOut(Math.min(1.0, 0.25 + age / 4.5));
                    shockRing(g, floor.add(0, .12, 0), r * wave, .28 * (1.0 - 0.35 * wave), moon, jade, a * .94, 28);
                    shockRing(g, floor.add(0, .18, 0), r * 0.58 * wave, .16, star, night, a * .82, 20);
                    mirrorShards(g, floor.add(0, .85, 0), age, a * .86);
                }
            }
            case "flyby" -> { // Skill 4: Organic dark-night windwake + 3-Phantom squadron wingtip ribbons (NO box+arrow floor rails!)
                double len = ClientRoster.number(area, "length", 14.0);
                double halfW = ClientRoster.number(area, "radius", 2.2);
                double ext = warning ? .22 + .78 * progress : 1.0;
                energyLane(g, floor, fwd, side, len * ext, halfW * 0.85, 0.16, night, star, moon, a * (warning ? 0.58 : 0.72));
                if (!warning && actor != null) {
                    // Lead Phantom tail + wingtip ribbons + left/right mini-Phantom outer wingtip & tail ribbons
                    Vec3 tailPos = phantomTailPos(actor, floor, fwd, partial);
                    Vec3 look = flatDir(actor.getViewVector(partial));
                    Vec3 wingSide = rightOf(look);
                    recordTrail(trailBase ^ 0x464C5930L, tailPos, 0.42, moon, star, a * 0.92, 0.46);
                    recordTrail(trailBase ^ 0x464C5931L, tailPos.add(wingSide.scale(0.95)).add(0, 0.12, 0), 0.16, jade, star, a * 0.74, 0.34);
                    recordTrail(trailBase ^ 0x464C5932L, tailPos.add(wingSide.scale(-0.95)).add(0, 0.12, 0), 0.16, jade, star, a * 0.74, 0.34);
                    // Left & right wingmen (offset ±1.88 lateral, -1.45 rear; outer wingtips at ±2.50 = ±halfW!)
                    double wingOuter = Math.max(2.0, halfW);
                    double wingCenter = Math.max(1.2, wingOuter - 0.62);
                    Vec3 leftWingPos = tailPos.add(wingSide.scale(-wingOuter)).subtract(look.scale(1.45)).add(0, 0.08, 0);
                    Vec3 rightWingPos = tailPos.add(wingSide.scale(wingOuter)).subtract(look.scale(1.45)).add(0, 0.08, 0);
                    Vec3 leftWingTail = tailPos.add(wingSide.scale(-wingCenter)).subtract(look.scale(1.85)).add(0, 0.04, 0);
                    Vec3 rightWingTail = tailPos.add(wingSide.scale(wingCenter)).subtract(look.scale(1.85)).add(0, 0.04, 0);
                    recordTrail(trailBase ^ 0x464C5933L, leftWingPos, 0.22, moon, star, a * 0.86, 0.42);
                    recordTrail(trailBase ^ 0x464C5934L, rightWingPos, 0.22, moon, star, a * 0.86, 0.42);
                    recordTrail(trailBase ^ 0x464C5935L, leftWingTail, 0.26, jade, night, a * 0.78, 0.38);
                    recordTrail(trailBase ^ 0x464C5936L, rightWingTail, 0.26, jade, night, a * 0.78, 0.38);
                }
            }
        }
    }

    private static Vec3 weaponMuzzle(Entity actor, Vec3 fallbackFloor, Vec3 fwd, float partial) {
        if (actor != null) {
            Vec3 tip = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.WEAPON_TIP, partial);
            if (tip != null) return tip;
            Vec3 rh = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.RIGHT_HAND, partial);
            if (rh != null) return rh.add(fwd.scale(0.28));
            return actor.getPosition(partial).add(0, 1.08, 0).add(fwd.scale(0.62));
        }
        return fallbackFloor.add(0, 1.08, 0).add(fwd.scale(0.62));
    }

    private static void drawPiglin(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                   Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a,
                                   ClientRegions.Sample region, long trailBase, float partial) {
        int gold = 0xF5B82E, bright = 0xFFF39C, crimson = 0xD83838, blackstone = 0x262024;
        boolean isProjectile = ProjectilePresentation.flight(phase, area, warning);
        switch (skill) {
            case "bolt", "bargain_bolt" -> { // Skill 1 & W-empowered Skill 1: Crossbow-muzzle-launched 3D gilded bolt!
                boolean wide = skill.equals("bargain_bolt");
                Vec3 muzzle = weaponMuzzle(actor, floor, fwd, partial);
                if (isProjectile) {
                    Vec3 rawPos = region != null ? region.center() : muzzle;
                    double blend = Math.clamp(age / 3.0, 0.0, 1.0);
                    double smooth = blend * blend * (3.0 - 2.0 * blend);
                    Vec3 pos = (actor != null && muzzle.distanceToSqr(rawPos) <= 9.0)
                            ? muzzle.lerp(rawPos, smooth) : rawPos;
                    gildedBolt3D(g, pos, fwd, wide, age, a);
                    double streakLen = wide ? 1.15 : 0.85;
                    g.line(pos.subtract(fwd.scale(streakLen)), pos.subtract(fwd.scale(0.18)), wide ? 0.12 : 0.08,
                            tint(wide ? crimson : gold, a * 0.85));
                    g.line(pos.subtract(fwd.scale(streakLen * 0.55)), pos, wide ? 0.065 : 0.042, tint(bright, a * 0.96));
                    recordTrail(trailBase ^ 0x50424F4CL, pos.subtract(fwd.scale(0.24)), wide ? 0.26 : 0.18,
                            bright, wide ? crimson : gold, a * 0.90, wide ? 0.40 : 0.32);
                } else if (phase == Wire.CUE_CAST) {
                    double flash = Math.max(0.0, 1.0 - age / 2.6);
                    if (flash > 0.02) {
                        g.line(muzzle, muzzle.add(fwd.scale((wide ? 0.90 : 0.60) * flash)), 0.13 * flash, tint(wide ? crimson : gold, a * flash));
                        crystal(g, muzzle.add(fwd.scale(0.12)), 0.16 * flash, 0.16 * flash, bright, a * flash, 2);
                    }
                } else if (warning) {
                    crystal(g, muzzle, 0.10 + 0.06 * progress, 0.12 + 0.06 * progress, gold, a * 0.85, 2);
                }
            }
            case "barter" -> { // Skill 2 base: Orbiting 3D matte gold bullion coins + bastion trade ring
                for (int i = 0; i < 4; i++) {
                    double ang = age * .30 + i * Math.PI * 0.5;
                    Vec3 p = floor.add(Math.cos(ang) * 1.05, .88 + .28 * Math.sin(age * .35 + i), Math.sin(ang) * 1.05);
                    goldCoin(g, p, .20, age * .48 + i, a);
                }
                shockRing(g, floor.add(0, .10, 0), 1.45, .16, bright, gold, a * .90, 24);
            }
            case "bargain_ward" -> {
                double snap = warning ? .5 * ease(progress) : .5 + .5 * easeOut(age / 5);
                double rad = 1.83 - .43 * snap;
                Vec3 crest = floor.add(0, .54 + .59 * snap, 0);
                for (int i = 0; i < 4; i++) {
                    Vec3 ray = sweep(fwd, side, i * Math.PI * .5 + snap * 1.13);
                    wardWisp(g, crest, ray, rad, .75, .36, gold, bright, a * .82);
                    goldCoin(g, crest.add(ray.scale(rad)), .145, age * .55 + i, a * (1 - .35 * snap));
                }
                shockRing(g, floor.add(0, .10, 0), .82 + .55 * snap, .14 * (1 - .4 * snap), bright, gold, a * .85, 22);
            }
            case "warrant" -> { // Golden bounty crown & target seal
                // Only the confirmed impact can place a seal on the victim.
                goldCoin(g, floor.add(fwd.scale(.64)).add(0, 1.05 + .18 * Math.sin(age * .4), 0), .18, age * .35, a);
            }
            case "bargain_pearl" -> {
                // Part the portal at takeoff. The server anchors its pearl independently.
                double t = easeOut(age / 5), fade = a * (1 - ease((age - 2) / 4));
                if (fade <= .01) return;
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 seam = floor.add(side.scale(sign * (.12 + .72 * t))).add(0, .95, 0);
                    Vec3 bend = seam.add(side.scale(sign * .16));
                    g.line(seam.add(0, -.76, 0), bend, .06, tint(0xB838FF, fade));
                    g.line(bend, seam.add(0, .8, 0), .06, tint(0x90EBCD, fade));
                    recordTrail(trailBase ^ (sign < 0 ? 0x50454131L : 0x50454132L), seam, .16, gold, 0xB838FF, fade, .26);
                }
            }
            case "payout" -> {
                // R (大清算): Lock-on winding brackets + 5 rapid-fire 3D Golden Heavy Crossbow Bolts flying from Piglin's crossbow into the victim!
                if (phase != Wire.CUE_FIELD_START) return;
                double span = warning ? 1.24 - .65 * unit(progress) : .59;
                for (int i = 0; i < 3; i++) {
                    Vec3 d = sweep(fwd, side, age * .10 + i * Math.PI * 2 / 3);
                    Vec3 p = floor.add(d.scale(span)).add(0, .18, 0);
                    Vec3 notch = p.subtract(d.scale(.16));
                    g.line(p.add(rightOf(d).scale(.14)), notch, .034, tint(bright, a));
                    g.line(p.subtract(rightOf(d).scale(.14)), notch, .034, tint(gold, a));
                }
                Vec3 targetChest = floor.add(0, 1.02, 0);
                Vec3 muzzle = weaponMuzzle(actor, floor.subtract(fwd.scale(5.5)), fwd, partial);
                Vec3 shotVec = targetChest.subtract(muzzle);
                double shotDist = shotVec.length();
                Vec3 shotDir = shotDist > 1e-4 ? shotVec.scale(1.0 / shotDist) : fwd;
                Vec3 shotSide = rightOf(flatDir(shotDir));
                if (warning) {
                    // Subtle golden laser-sight lock thread from crossbow barrel to target chest during 0.2s windup
                    g.line(muzzle, targetChest, 0.022, tint(gold, a * 0.55 * progress));
                } else if (shotDist > 0.35) {
                    double interval = Math.max(1.0, ClientRoster.number(area, "every", 3.0));
                    for (int shot = 0; shot < 5 && g.quads.size() + 18 < g.limit; shot++) {
                        double localAge = age - shot * interval;
                        double flightTicks = 2.7;
                        if (localAge < 0.0 || localAge > flightTicks + 1.4) continue;
                        if (localAge <= flightTicks) {
                            double u = easeOut(Math.clamp(localAge / flightTicks, 0.0, 1.0));
                            double spread = ((shot % 3) - 1) * 0.14 * Math.sin(u * Math.PI);
                            Vec3 boltPos = muzzle.lerp(targetChest, u)
                                    .add(shotSide.scale(spread))
                                    .add(0, 0.12 * Math.sin(u * Math.PI), 0);
                            gildedBolt3D(g, boltPos, shotDir, true, age + shot * 1.7, a * 0.98);
                            Vec3 tailPos = muzzle.lerp(targetChest, Math.max(0.0, u - 0.34));
                            g.line(tailPos, boltPos, 0.095, tint(shot == 4 ? crimson : gold, a * 0.90));
                            g.line(muzzle.lerp(boltPos, 0.45), boltPos, 0.045, tint(bright, a * 0.96));
                            if (localAge < 1.1) {
                                double mf = 1.0 - localAge / 1.1;
                                crystal(g, muzzle.add(shotDir.scale(0.15)), 0.16 * mf, 0.18 * mf, bright, a * mf, 2);
                            }
                        } else {
                            // Crisp golden coin-shatter impact burst on victim chest!
                            double imp = (localAge - flightTicks) / 1.4;
                            double impFade = 1.0 - imp;
                            for (int c = 0; c < 3; c++) {
                                double cAng = shot * 1.3 + c * (Math.TAU / 3.0);
                                Vec3 coinPos = targetChest.add(Math.cos(cAng) * (0.25 + 0.55 * imp),
                                        0.18 * Math.sin(imp * Math.PI), Math.sin(cAng) * (0.25 + 0.55 * imp));
                                goldCoin(g, coinPos, 0.13 * impFade, age * 0.7 + c, a * impFade * 0.95);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void drawPiglinBrute(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                        Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a,
                                        Entity actor, ClientRegions.Sample region, long trailBase, float partial) {
        int gold = 0xF5A824, ember = 0xFF5618, bright = 0xFFE890, obsidian = 0x1E181A, iron = 0x5C5E66;
        switch (skill) {
            case "axe" -> { // Skill 1 (裂盾金斧): Progressive single gilded war-axe cleave + shattering shield-prism shards
                double len = ClientRoster.number(area, "length", 3.8);
                double halfAng = Math.toRadians(ClientRoster.number(area, "angle", 75) * .5);
                if (warning) {
                    shockArc(g, floor.add(0, .10, 0), fwd, side, len * (.35 + .65 * progress), halfAng, .16, gold, ember, a * .84, 18);
                } else {
                    double sweep = easeOut(Math.min(1.0, 0.28 + age / 4.2));
                    double curEnd = -halfAng + (halfAng * 2.0) * sweep;
                    Vec3 mid = floor.add(0, 1.12, 0);
                    // Single crisp progressive metallic-gold axe cleave arc (no stacked duplicate ribbons)
                    slashRibbon(g, mid, fwd, side, len * .90, .66, -halfAng * 1.05, curEnd, .18, gold, bright, a * .95, 18);
                    // Shattering hexagonal shield-prism fragments bursting outward along the cleave!
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double frac = (i + 0.5) / 6.0;
                        if (frac > sweep + 0.15) continue;
                        double sAng = -halfAng + halfAng * 2.0 * frac;
                        Vec3 dir = fwd.scale(Math.cos(sAng)).add(side.scale(Math.sin(sAng)));
                        double dist = len * (0.42 + 0.52 * sweep);
                        double lift = 0.85 + 0.55 * Math.sin(sweep * Math.PI + i * 0.7);
                        Vec3 shardPos = floor.add(dir.scale(dist)).add(0, lift, 0);
                        crystal(g, shardPos, 0.14, 0.26, i % 2 == 0 ? 0x9EE8FF : bright, a * (1.0 - 0.35 * sweep), 2);
                        g.line(shardPos.subtract(dir.scale(0.18)), shardPos.add(dir.scale(0.24)), 0.045, tint(ember, a * 0.85));
                    }
                }
            }
            case "stamp" -> { // Skill 2 (震岳十字踏):
                // 1) At Piglin Brute's own feet (phase != CUE_FIELD_START — note GpuSkillFx attaches region != null even on CUE_WINDUP!):
                //    NEVER draw a cross or 4 arrows at caster's feet! Render ONLY heavy boot-stomp subsidence slabs & dust clouds!
                if (phase != Wire.CUE_FIELD_START && actor != null) {
                    Vec3 bootFloor = actor.getPosition(partial).add(0, 0.05, 0);
                    double stompT = warning ? unit(progress) : easeOut(Math.min(1.0, 0.35 + age / 4.5));
                    for (int i = 0; i < 7 && g.quads.size() + 14 < g.limit; i++) {
                        double ang = i * 2.39996 + 0.28;
                        double distJitter = 0.78 + 0.28 * ((i * 3) % 4) / 3.0;
                        Vec3 d = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 r = rightOf(d);
                        Vec3 slabAt = bootFloor.add(d.scale((0.38 + 0.32 * stompT) * distJitter));
                        stoneSlab(g, slabAt, d.scale(-1), r, 0.28 + 0.08 * (i % 3), 0.18 + 0.06 * (i % 2), 0.15, 0x262220, 0x6E5E52, a * 0.90);
                        Vec3 dustAt = bootFloor.add(d.scale((0.48 + 0.78 * stompT) * distJitter))
                                .add(0, 0.13 + 0.20 * Math.sin(stompT * Math.PI) + 0.04 * (i % 3), 0);
                        double puffR = (0.20 + 0.07 * (i % 3)) + 0.14 * stompT;
                        roundSmokePuff3D(g, dustAt, puffR, puffR * 0.70, 0x433A33, 0x8C7B6B, a * Math.max(0.0, 0.68 - 0.38 * stompT));
                    }
                    return;
                }
                // 2) Strictly at Target Cross Location (phase == CUE_FIELD_START): Staggered erupting 3D obsidian-basalt slabs + molten-gold cross fissures!
                double len = ClientRoster.number(area, "length", 3.0);
                double halfW = ClientRoster.number(area, "radius", .75);
                double ext = warning ? .22 + .78 * progress : easeOut(Math.min(1.0, .28 + age / 4.5));
                Vec3[] dirs = {fwd, fwd.scale(-1), side, side.scale(-1)};
                if (warning) {
                    for (Vec3 d : dirs) {
                        Vec3 r = rightOf(d);
                        Vec3 armEnd = floor.add(d.scale(len * ext)).add(0, 0.08, 0);
                        g.line(floor.add(0, 0.08, 0), armEnd, 0.10, tint(gold, a * 0.78));
                        g.line(armEnd.subtract(d.scale(0.48)).add(r.scale(halfW * 0.65)), armEnd, 0.07, tint(bright, a * 0.85));
                        g.line(armEnd.subtract(d.scale(0.48)).add(r.scale(-halfW * 0.65)), armEnd, 0.07, tint(bright, a * 0.85));
                    }
                } else {
                    for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                        Vec3 d = dirs[i], r = rightOf(d);
                        Vec3 armEnd = floor.add(d.scale(len * ext)).add(0, 0.10, 0);
                        g.line(floor.add(0, 0.10, 0), armEnd, 0.22, tint(ember, a * 0.85));
                        g.line(floor.add(0, 0.12, 0), armEnd, 0.09, tint(bright, a * 0.95));
                        stoneSlab(g, floor.add(d.scale(len * 0.36 * ext)), d, r, 0.80, 1.02 * ext, 0.22, 0x2A2226, gold, a * 0.94);
                        if (ext > 0.45) {
                            stoneSlab(g, floor.add(d.scale(len * 0.76 * ext)), d, r, 0.66, 0.86 * ext, 0.20, 0x3A2E28, ember, a * 0.90);
                        }
                    }
                }
            }
            case "stride" -> { // Skill 3 (无畏突袭): 3D Gilded-Blackstone Bastion Ram-Shield Aegis in front of chest + snapping CC chains + hoof dust!
                Vec3 liveFeet = actor != null ? actor.getPosition(partial) : floor;
                double burst = easeOut(Math.min(1.0, age / 5.5));
                double shieldFade = Math.max(0.0, 1.0 - Math.max(0.0, age - 4.0) / 4.5);
                // 1) 3-Panel 3D Sculpted Gilded-Blackstone Bastion Shield braced right in front of Piglin Brute's chest & shoulders!
                if (shieldFade > 0.02) {
                    Vec3 chest = liveFeet.add(0, 1.05, 0).add(fwd.scale(0.68));
                    // Center heavy bastion tower-shield plate (obsidian core + golden trim)
                    fistBox(g, chest, fwd, side, UP, 0.09, 0.38, 0.52, obsidian, 0x2F262A, gold, a * shieldFade * 0.96);
                    g.line(chest.add(fwd.scale(0.10)).add(0, -0.44, 0), chest.add(fwd.scale(0.10)).add(0, 0.44, 0),
                            0.055, tint(bright, a * shieldFade * 0.95));
                    // Left & right angled flank shield wings wrapping around shoulders
                    for (int s : new int[]{-1, 1}) {
                        Vec3 wingFwd = sweep(fwd, side, s * 0.48);
                        Vec3 wingSide = rightOf(wingFwd);
                        Vec3 wingPos = chest.add(side.scale(s * 0.46)).subtract(fwd.scale(0.14));
                        fistBox(g, wingPos, wingFwd, wingSide, UP, 0.08, 0.24, 0.44, obsidian, 0x382C26, gold, a * shieldFade * 0.94);
                        g.line(wingPos.add(0, -0.38, 0), wingPos.add(0, 0.38, 0), 0.038, tint(gold, a * shieldFade * 0.92));
                    }
                }
                // 2) 6 snapping 3D iron shackle-chain links flying off shoulders as CC is cleansed
                double chainFade = Math.max(0.0, 1.0 - age / 6.5);
                if (chainFade > 0.02) {
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * (Math.PI / 3.0) + 0.25;
                        Vec3 outDir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        double dist = 0.58 + 1.25 * burst;
                        double yOff = 1.05 + 0.30 * Math.sin(burst * Math.PI) - 0.42 * burst * burst;
                        Vec3 p0 = liveFeet.add(outDir.scale(dist)).add(0, Math.max(0.15, yOff), 0);
                        Vec3 p1 = p0.add(outDir.scale(0.24)).add(0, 0.10 * (1.0 - burst), 0);
                        g.line(p0, p1, 0.075, tint(iron, a * chainFade * 0.92));
                    }
                }
                // 3) Kicked-up hoof dust clouds low on the ground behind Piglin Brute's charge (ZERO twin orange cape lasers!)
                if (shieldFade > 0.05) {
                    for (int d = 1; d <= 3 && g.quads.size() + 28 < g.limit; d++) {
                        Vec3 dustPos = liveFeet.subtract(fwd.scale(0.45 * d)).add(side.scale((d % 2 == 0 ? 1 : -1) * 0.22)).add(0, 0.16, 0);
                        roundSmokePuff3D(g, dustPos, 0.28 + 0.06 * d, 0.20, 0x3D3530, 0x7A6A5E, a * shieldFade * 0.52);
                    }
                }
            }
            case "fervor" -> { // Skill 4 (赤金狂战吼): Triple acoustic war-roar shockwaves + 8 orbiting obsidian-gold crown spikes (NO pillar!)
                double r = ClientRoster.number(area, "radius", 3.6);
                double wave = easeOut(Math.min(1.0, .22 + age / 5.5));
                // Triple concentric acoustic shockwaves expanding outward from the war-roar
                shockRing(g, floor.add(0, .14, 0), r * wave, .30 * (1.0 - 0.3 * wave), bright, ember, a * .95, 32);
                shockRing(g, floor.add(0, .55 + 0.45 * wave, 0), r * 0.72 * wave, .20, gold, ember, a * .82, 26);
                shockRing(g, floor.add(0, 1.15 + 0.55 * wave, 0), r * 0.48 * wave, .14, bright, gold, a * .72, 22);
                // 8 jagged floating matte obsidian-gold bastion crown spikes orbiting at shoulder height
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    double ang = i * (Math.PI * 0.25) + age * 0.16;
                    double rad = 1.15 + 0.45 * wave;
                    double h = 1.18 + 0.22 * Math.sin(age * 0.35 + i * 1.1);
                    Vec3 base = floor.add(Math.cos(ang) * rad, h, Math.sin(ang) * rad);
                    crystal(g, base, 0.12, 0.38, i % 2 == 0 ? obsidian : gold, a * 0.92, 0);
                    g.line(base.add(0, -0.18, 0), base.add(0, 0.34, 0), 0.045, tint(i % 2 == 0 ? ember : bright, a * 0.92));
                }
            }
        }
    }

    private static void drawPillager(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a,
                                     int flags, ClientRegions.Sample region, long trailBase, float partial) {
        int crimson = 0xE63848, gold = 0xFFCC58, ember = 0xFF6B24, smokeDark = 0x222028, smokeMid = 0x383642, ash = 0x56525E;
        boolean terminal = (flags & Wire.CUE_TERMINAL) != 0;
        boolean empowered = (flags & Wire.CUE_EMPOWERED) != 0 || (flags & Wire.CUE_CRITICAL) != 0
                || ClientRoster.flag(area, "_empowered")
                || (region != null && ClientRoster.flag(region.definition(), "_empowered"));
        boolean isProjectile = !terminal && ProjectilePresentation.flight(phase, area, warning);
        switch (skill) {
            case "magazine" -> { // Basic attack crossbow shots (3 scatter pellets or 4th finale bolt)
                if (!isProjectile) return;
                Vec3 pos = region != null ? region.center() : floor.add(0, 1.05, 0);
                pillagerBolt3D(g, pos, fwd, empowered, a);
                // Crisp immediate gunpowder tracer streak + fading trail
                double streakLen = empowered ? 1.10 : 0.72;
                g.line(pos.subtract(fwd.scale(streakLen)), pos.subtract(fwd.scale(0.15)), empowered ? 0.13 : 0.072,
                        tint(empowered ? crimson : ember, a * 0.80));
                g.line(pos.subtract(fwd.scale(streakLen * 0.55)), pos, empowered ? 0.062 : 0.035,
                        tint(empowered ? gold : 0xFFE6A4, a * 0.94));
                recordTrail(trailBase ^ 0x4D414730L, pos.subtract(fwd.scale(0.24)), empowered ? 0.20 : 0.11,
                        empowered ? gold : 0xFFE29E, empowered ? crimson : ember, a * 0.86, empowered ? 0.32 : 0.22);
                // Organic irregular blackpowder muzzle smoke wisps & asymmetric sparks (ZERO square crystals!)
                if (age < 2.2 && actor != null) {
                    double mf = 1.0 - age / 2.2;
                    Vec3 muzzle = weaponMuzzle(actor, floor, fwd, partial);
                    roundSmokePuff3D(g, muzzle.add(fwd.scale(0.14)).add(side.scale(0.06)),
                            (empowered ? 0.19 : 0.13) * (1.25 - 0.35 * mf), 0.12, smokeDark, ash, a * mf * 0.62);
                    roundSmokePuff3D(g, muzzle.add(fwd.scale(0.08)).subtract(side.scale(0.09)).add(0, 0.05, 0),
                            0.11 * mf, 0.09 * mf, ember, gold, a * mf * 0.78);
                }
            }
            case "powder_bolt" -> {
                if (phase == Wire.CUE_FIELD_START && region != null && ClientRoster.flag(region.definition(), "_dragged")) {
                    // The server sends this second, clipped segment only after the bolt stops.
                    double blastRadius = ClientRoster.number(ClientRoster.object(region.definition(), "powderTrail"), "blastRadius", 2);
                    powderFuse(g, floor, region.direction().normalize(), side, ClientRoster.number(area, "length", 0),
                            ClientRoster.number(area, "width", 1) * .5, blastRadius, warning, age, progress, a);
                } else if (isProjectile) {
                    // Heavy 3D blackpowder rocket exiting crossbow barrel with organic churning exhaust puffs (ZERO square crystals!)
                    Vec3 muzzle = weaponMuzzle(actor, floor, fwd, partial);
                    Vec3 rawPos = region != null ? region.center() : muzzle;
                    double blend = Math.clamp(age / 2.6, 0.0, 1.0);
                    Vec3 pos = (actor != null && muzzle.distanceToSqr(rawPos) <= 9.0)
                            ? muzzle.lerp(rawPos, blend * blend * (3.0 - 2.0 * blend)) : rawPos;
                    pillagerBolt3D(g, pos, fwd, true, a);
                    Vec3 nozzle = pos.subtract(fwd.scale(0.30));
                    double flicker = 0.86 + 0.18 * Math.sin(age * 2.7);
                    roundSmokePuff3D(g, nozzle, 0.17 * flicker, 0.14 * flicker, ember, 0xFFF2BC, a * 0.92);
                    roundSmokePuff3D(g, nozzle.subtract(fwd.scale(0.18)).add(side.scale(0.04 * Math.sin(age * 1.9))),
                            0.22 * flicker, 0.17, 0x8A2810, ember, a * 0.78);
                    Vec3 tail = nozzle.subtract(fwd.scale(1.25));
                    g.line(tail, nozzle, 0.13, tint(ember, a * .85));
                    g.line(nozzle.subtract(fwd.scale(0.58)), nozzle, 0.068, tint(0xFFF4CE, a * .96));
                    recordTrail(trailBase ^ 0x50574430L, nozzle.subtract(fwd.scale(0.22)), 0.25, 0x363C46, 0x1D2028, a * 0.80, 0.45);
                    recordTrail(trailBase ^ 0x50574431L, nozzle.subtract(fwd.scale(0.14)), 0.10, gold, ember, a * 0.90, 0.28);
                    for (int i = 1; i <= 6 && g.quads.size() + 28 < g.limit; i++) {
                        double t = i / 6.0;
                        double latJit = Math.sin(age * 1.15 + i * 2.3) * (0.06 + 0.13 * t);
                        double vertJit = 0.035 * i + Math.cos(age * 0.9 + i * 1.7) * 0.045;
                        Vec3 puff = nozzle.subtract(fwd.scale(0.28 + i * 0.36 + 0.07 * (i % 2)))
                                .add(side.scale(latJit)).add(0, vertJit, 0);
                        double pr = (0.16 + 0.05 * (i % 3)) + 0.13 * t;
                        roundSmokePuff3D(g, puff, pr, pr * (0.68 + 0.12 * (i % 2)), 0x1A1E26, 0x3E4654, a * (0.64 - 0.09 * i));
                    }
                } else if (terminal) {
                    // Organic turbulent blackpowder cloud detonation (like W smokescreen — ZERO square crystals or neat rings!)
                    double blastR = ClientRoster.number(area, "radius", 2.0);
                    organicBlackpowderBlast3D(g, floor, fwd, side, blastR, age, a, false);
                } else if (phase == Wire.CUE_CAST) {
                    // Asymmetric muzzle blast + drifting gunshot smoke wisps at barrel
                    double fade = Math.max(0.0, 1.0 - age / 4.8);
                    if (fade > 0.02) {
                        Vec3 muzzle = weaponMuzzle(actor, floor, fwd, partial);
                        double flash = Math.max(0.0, 1.0 - age / 2.2);
                        if (flash > 0.02) {
                            roundSmokePuff3D(g, muzzle.add(fwd.scale(0.18)), 0.21 * flash, 0.16 * flash, ember, 0xFFF2C2, a * flash * 0.92);
                            for (int k = 0; k < 3; k++) {
                                Vec3 spDir = sweep(fwd, side, (k - 0.85) * 0.42).add(0, (k % 2 == 0 ? 0.18 : -0.08), 0).normalize();
                                g.line(muzzle, muzzle.add(spDir.scale((0.45 + 0.24 * k) * flash)), 0.055 * flash, tint(gold, a * flash));
                            }
                        }
                        double drift = easeOut(Math.min(1.0, age / 4.8));
                        for (int i = 0; i < 4 && g.quads.size() + 28 < g.limit; i++) {
                            double ang = i * 2.39996 + 0.4;
                            Vec3 p = muzzle.add(fwd.scale(0.28 + drift * (0.55 + 0.22 * i)))
                                    .add(side.scale(Math.cos(ang) * 0.28 * drift))
                                    .add(0, 0.08 + 0.16 * drift + 0.05 * (i % 2), 0);
                            double pr = (0.15 + 0.05 * (i % 3)) + 0.14 * drift;
                            roundSmokePuff3D(g, p, pr, pr * 0.72, smokeDark, smokeMid, a * fade * 0.56);
                        }
                    }
                }
            }
            case "smokescreen" -> {
                // The field owns both the toss and the smoke. Its simultaneous WINDUP drives the arms only.
                if (phase != Wire.CUE_FIELD_START || region == null) return;
                double r = ClientRoster.number(area, "radius", 3.0);
                if (warning) {
                    // Ground landing warning + 3D brass smoke canister thrown directly from LeftHandSocket along parabolic arc!
                    shockRing(g, floor.add(0, 0.08, 0), r, 0.10, crimson, smokeDark, a * .72, 28);
                    shockRing(g, floor.add(0, 0.10, 0), Math.max(0.25, r * (1.0 - progress)), 0.09, ash, smokeDark, a * .68, 22);
                    Vec3 handPos = floor.add(0, 1.35, 0);
                    if (actor != null) {
                        Vec3 lh = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.LEFT_HAND, partial);
                        handPos = lh != null ? lh : actor.getPosition(partial).add(side.scale(-0.34)).add(0, 1.18, 0);
                    }
                    Vec3 targetPos = floor.add(0, 0.14, 0);
                    if (progress < 0.30) {
                        smokeCanister3D(g, handPos, targetPos.subtract(handPos), age, a);
                    } else {
                        double t = Math.clamp((progress - 0.30) / 0.70, 0.0, 1.0);
                        Vec3 launchBase = actor != null ? handPos : floor.add(0, 1.48, 0);
                        double dist = launchBase.multiply(1, 0, 1).distanceTo(targetPos.multiply(1, 0, 1));
                        double arcH = Math.clamp(dist * 0.26, 0.90, 2.35);
                        Vec3 canisterPos = launchBase.lerp(targetPos, t).add(0, 4.0 * arcH * t * (1.0 - t), 0);
                        Vec3 velDir = targetPos.subtract(launchBase).add(0, 4.0 * arcH * (1.0 - 2.0 * t), 0);
                        smokeCanister3D(g, canisterPos, velDir, age, a);
                        recordTrail(trailBase ^ 0x534D4B30L, canisterPos, 0.095, 0xFFE08C, ash, a * 0.78, 0.30);
                    }
                } else {
                    // Dense 3D volumetric charcoal-slate blackpowder smoke cloud using smooth 14-sided round cloud lobes (ZERO squares!)
                    double expand = easeOut(Math.min(1.0, 0.25 + age / 5.5));
                    int charDeep = 0x171A22, charMid = 0x282E3A, charHigh = 0x424B5C;
                    for (int i = 0; i < 14 && g.quads.size() + 28 < g.limit; i++) {
                        double ringFrac = (i < 4) ? 0.20 : (i < 9 ? 0.52 : 0.74);
                        double ang = (i * 2.39996) + age * (i % 2 == 0 ? 0.028 : -0.024);
                        double dist = r * ringFrac * expand * (0.88 + 0.12 * Math.sin(i * 1.7 + age * 0.10));
                        double tierLift = (i < 4) ? 0.88 : (i < 9 ? 0.56 : 0.34);
                        double lift = tierLift * expand + 0.14 * Math.sin(age * 0.15 + i * 1.3);
                        double puffR = ((i < 4) ? 1.02 : (i < 9 ? 0.84 : 0.68)) * expand;
                        int coreCol = (i % 2 == 0) ? charDeep : charMid;
                        int rimCol = (i % 3 == 0) ? charHigh : charMid;
                        Vec3 c = floor.add(Math.cos(ang) * dist, lift, Math.sin(ang) * dist);
                        roundSmokePuff3D(g, c, puffR, puffR * 0.68, coreCol, rimCol, a * 0.76);
                    }
                    smokeCanister3D(g, floor.add(0, 0.14, 0), fwd, 0, a * 0.92);
                }
            }
            case "quick_slide" -> {
                // Tactical low ground slide: strictly ground boot-skid track, kicked-up dust puffs & 2 ejected brass shell casings (NO circle around body!)
                double fade = Math.max(0.0, 1.0 - age / 6.5);
                if (fade > 0.02) {
                    Vec3 liveFeet = actor != null ? actor.getPosition(partial) : floor;
                    energyLane(g, liveFeet.subtract(fwd.scale(2.2)), fwd, side, 2.3, 0.36, 0.08, smokeDark, ash, 0x7A8290, a * 0.64 * fade);
                    for (int d = 0; d < 4 && g.quads.size() + 28 < g.limit; d++) {
                        double back = 0.35 + d * 0.55;
                        Vec3 dustAt = liveFeet.subtract(fwd.scale(back)).add(side.scale((d % 2 == 0 ? 1 : -1) * 0.22)).add(0, 0.14 + 0.04 * d, 0);
                        roundSmokePuff3D(g, dustAt, 0.24 + 0.06 * d, 0.16, smokeDark, ash, a * fade * 0.55);
                    }
                    double shellT = Math.clamp(age / 6.0, 0.0, 1.0);
                    for (int i = 0; i < 2; i++) {
                        double lat = (0.45 + 0.85 * shellT) * (i == 0 ? 1.0 : 0.72);
                        double h = Math.max(0.08, 0.85 + 0.75 * shellT - 1.55 * shellT * shellT + i * 0.12);
                        Vec3 casing = liveFeet.add(side.scale(lat)).subtract(fwd.scale(0.35 + i * 0.28)).add(0, h, 0);
                        Vec3 casingAxis = new Vec3(Math.cos(age * 1.4 + i), 0.5, Math.sin(age * 1.4 + i)).normalize();
                        g.line(casing.subtract(casingAxis.scale(0.09)), casing.add(casingAxis.scale(0.09)), 0.055, tint(gold, a * fade * 0.96));
                    }
                }
            }
            case "curtain_salvo" -> {
                if (isProjectile) {
                    Vec3 muzzle = weaponMuzzle(actor, floor, fwd, partial);
                    Vec3 rawPos = region != null ? region.center() : muzzle;
                    double blend = Math.clamp(age / 2.2, 0.0, 1.0);
                    Vec3 pos = (actor != null && muzzle.distanceToSqr(rawPos) <= 9.0)
                            ? muzzle.lerp(rawPos, blend * blend * (3.0 - 2.0 * blend)) : rawPos;
                    pillagerCannonShell3D(g, pos, fwd, empowered, a);
                    int coreCol = empowered ? 0xFFF6D0 : gold;
                    int rimCol = empowered ? crimson : ember;
                    Vec3 nozzle = pos.subtract(fwd.scale(0.32));
                    double pulse = 0.88 + 0.16 * Math.sin(age * 2.9);
                    roundSmokePuff3D(g, nozzle, (empowered ? 0.23 : 0.17) * pulse, (empowered ? 0.18 : 0.14) * pulse,
                            rimCol, coreCol, a * 0.92);
                    double tailLen = empowered ? 1.85 : 1.32;
                    g.line(nozzle.subtract(fwd.scale(tailLen)), nozzle, empowered ? 0.19 : 0.13, tint(rimCol, a * 0.86));
                    g.line(nozzle.subtract(fwd.scale(tailLen * 0.55)), nozzle, empowered ? 0.09 : 0.06, tint(coreCol, a * 0.96));
                    recordTrail(trailBase ^ 0x53414C56L, nozzle.subtract(fwd.scale(0.18)), empowered ? 0.28 : 0.19,
                            coreCol, rimCol, a * 0.90, empowered ? 0.42 : 0.32);
                    for (int i = 1; i <= 5 && g.quads.size() + 28 < g.limit; i++) {
                        double t = i / 5.0;
                        double jitter = Math.sin(age * 1.3 + i * 2.1) * (0.07 + 0.12 * t);
                        Vec3 puff = nozzle.subtract(fwd.scale(0.30 + i * 0.42 + 0.06 * (i % 2)))
                                .add(side.scale(jitter)).add(0, 0.04 * i + 0.03 * (i % 2), 0);
                        double pr = (empowered ? 0.20 : 0.15) + 0.05 * (i % 3) + 0.11 * t;
                        roundSmokePuff3D(g, puff, pr, pr * 0.72, 0x1A1E26, 0x3C4452, a * (0.60 - 0.09 * i));
                    }
                } else if (terminal || phase == Wire.CUE_IMPACT) {
                    // Organic asymmetric artillery smoke-and-fireball cloud detonation (ZERO geometric spire or hexagon puffs!)
                    JsonObject salvo = ClientRoster.object(ClientRoster.skill("pillager", "curtain_salvo"), "salvo");
                    double blastR = ClientRoster.number(salvo, empowered ? "finaleRadius" : "radius", empowered ? 2.25 : 1.5);
                    organicBlackpowderBlast3D(g, floor, fwd, side, blastR, age, a, empowered);
                } else {
                    double len = ClientRoster.number(area, "length", 16.0);
                    double ang = Math.toRadians(ClientRoster.number(area, "angle", 55.0) * 0.5);
                    Vec3 leftDir = sweep(fwd, side, -ang);
                    Vec3 rightDir = sweep(fwd, side, ang);
                    g.line(floor.add(0, 0.08, 0), floor.add(leftDir.scale(len)).add(0, 0.08, 0), 0.095, tint(crimson, a * .92));
                    g.line(floor.add(0, 0.08, 0), floor.add(rightDir.scale(len)).add(0, 0.08, 0), 0.095, tint(crimson, a * .92));
                    // Draw outer closing 16m boundary arc with g.line segments so it remains crisp even under propsOnly(true)!
                    int arcSegs = 16;
                    Vec3 prevArc = floor.add(leftDir.scale(len)).add(0, 0.085, 0);
                    for (int k = 1; k <= arcSegs; k++) {
                        double theta = -ang + (2.0 * ang * k) / arcSegs;
                        Vec3 curArc = floor.add(sweep(fwd, side, theta).scale(len)).add(0, 0.085, 0);
                        g.line(prevArc, curArc, 0.088, tint(k % 2 == 0 ? gold : crimson, a * 0.90));
                        prevArc = curArc;
                    }
                    shockArc(g, floor.add(0, 0.09, 0), fwd, side, len, ang, 0.18, gold, crimson, a * .94, 30);
                    shockArc(g, floor.add(0, 0.07, 0), fwd, side, len * 0.66, ang, 0.09, crimson, smokeDark, a * .60, 22);
                    shockArc(g, floor.add(0, 0.07, 0), fwd, side, len * 0.33, ang, 0.08, crimson, smokeDark, a * .50, 18);
                    // Tall planted ominous illager war-banner beside braced Pillager!
                    Vec3 postBase = floor.add(side.scale(-0.82)).subtract(fwd.scale(0.32));
                    Vec3 postTop = postBase.add(0, 2.75, 0);
                    g.line(postBase, postTop, 0.075, tint(0x3B2D22, a * .96));
                    g.line(postTop.subtract(side.scale(0.32)), postTop.add(side.scale(0.32)), 0.065, tint(gold, a * .95));
                    double wave = Math.sin(age * 0.32) * 0.14;
                    Vec3 bTopL = postTop.subtract(side.scale(0.28)).add(0, -0.06, 0);
                    Vec3 bTopR = postTop.add(side.scale(0.28)).add(0, -0.06, 0);
                    Vec3 bBotR = postTop.add(side.scale(0.26 + wave)).add(0, -1.35, 0).subtract(fwd.scale(0.18));
                    Vec3 bBotL = postTop.subtract(side.scale(0.26 - wave)).add(0, -1.35, 0).subtract(fwd.scale(0.18));
                    g.surface(bTopL, bTopR, bBotR, bBotL, tint(0x282026, a * 0.94), 0);
                    Vec3 runeCenter = bTopL.lerp(bBotR, 0.45).add(fwd.scale(0.02));
                    g.line(runeCenter.add(0, -0.22, 0), runeCenter.add(0, 0.22, 0), 0.055, tint(crimson, a * 0.92));
                    g.line(runeCenter.subtract(side.scale(0.14)), runeCenter.add(side.scale(0.14)), 0.045, tint(gold, a * 0.94));
                }
            }
        }
    }

    /**
     * Organic, non-symmetrical blackpowder fireball & billowing smoke cloud detonation for Pillager Q & R
     * (modeled after W smokescreen's Golden-Angle irregular cloud lobes — ZERO square crystals, ZERO neat rings/hexagons!).
     */
    private static void organicBlackpowderBlast3D(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side,
                                                  double blastR, double age, double a, boolean finale) {
        double maxTicks = finale ? 8.5 : 6.8;
        double wave = easeOut(Math.min(1.0, 0.18 + age / (finale ? 6.0 : 4.8)));
        double fade = Math.max(0.0, 1.0 - age / maxTicks);
        if (fade < 0.02) return;

        int charDeep = 0x161920, charMid = 0x2A303C, charHigh = 0x464F60;
        int fireCore = 0xFFF0B5, fireMid = 0xFF7024, fireDeep = 0x9E2614;

        // 1) Irregular multi-lobed fiery blackpowder core (asymmetric boiling flame clouds, fading into dark smoke)
        double fireFade = Math.max(0.0, 1.0 - age / (finale ? 5.2 : 4.0));
        if (fireFade > 0.03) {
            int fireLobes = finale ? 7 : 5;
            for (int i = 0; i < fireLobes && g.quads.size() + 24 < g.limit; i++) {
                double ang = i * 2.39996 + 0.35;
                double radFrac = (i == 0 ? 0.08 : (0.18 + 0.28 * ((i * 5) % 4) / 3.0)) * wave;
                double fwdBias = (i % 2 == 0 ? 0.14 : -0.06) * blastR * wave;
                double lift = (0.28 + 0.36 * ((i * 3) % 4) / 3.0 + (finale ? 0.45 * (i / (double) fireLobes) : 0.15)) * (0.55 + 0.65 * wave);
                Vec3 lobePos = floor.add(Math.cos(ang) * blastR * radFrac, lift, Math.sin(ang) * blastR * radFrac)
                        .add(fwd.scale(fwdBias));
                double lobeR = blastR * (i == 0 ? 0.36 : (0.22 + 0.07 * (i % 3))) * (0.65 + 0.45 * wave);
                int cCore = (i % 2 == 0) ? fireMid : fireDeep;
                int cRim = (i < 2) ? fireCore : fireMid;
                roundSmokePuff3D(g, lobePos, lobeR, lobeR * (0.72 + 0.14 * (i % 2)), cCore, cRim, a * fireFade * 0.88);
            }
        }

        // 2) Billowing irregular Golden-Angle charcoal-slate smoke cloud cluster (strictly bounded within blastR so clouds never spill outside the cone!)
        int smokeCount = finale ? 14 : 10;
        for (int i = 0; i < smokeCount && g.quads.size() + 24 < g.limit; i++) {
            double ang = i * 2.39996 + age * ((i & 1) == 0 ? 0.035 : -0.028);
            double puffR = blastR * (0.20 + 0.07 * ((i * 3) % 4)) * (0.68 + 0.34 * wave);
            double maxCenterDist = Math.max(0.08, blastR * 0.96 - puffR);
            double jitter = 0.62 + 0.36 * Math.sin(i * 3.17 + 0.9);
            double dist = Math.min(maxCenterDist, maxCenterDist * (0.22 + 0.76 * (i / (double) smokeCount)) * wave * jitter);
            double lift = (0.18 + (finale ? 1.15 : 0.72) * ((smokeCount - i) / (double) smokeCount) * wave)
                    + 0.10 * Math.sin(i * 2.1 + age * 0.25);
            int c0 = (i % 2 == 0) ? charDeep : charMid;
            int c1 = (i % 3 == 0) ? charHigh : (fireFade > 0.25 && i < 4 ? 0x7A3B24 : charMid);
            Vec3 c = floor.add(Math.cos(ang) * dist, Math.max(0.12, lift), Math.sin(ang) * dist);
            roundSmokePuff3D(g, c, puffR, puffR * (0.64 + 0.14 * (i % 3)), c0, c1, a * fade * 0.74);
        }

        // 3) Asymmetric ballistic shrapnel & hot-cinder streaks flying along irregular trajectories (strictly <= blastR)
        if (fireFade > 0.05) {
            int sparks = finale ? 9 : 6;
            for (int i = 0; i < sparks && g.quads.size() + 4 < g.limit; i++) {
                double ang = i * 2.39996 + 0.62 * Math.sin(i * 2.7);
                double lenScale = 0.50 + 0.46 * ((i * 5 + 1) % 4) / 3.0;
                double r0 = blastR * 0.18 * wave * lenScale;
                double r1 = Math.min(blastR * 0.96, blastR * (0.58 + 0.36 * wave) * lenScale);
                double h0 = 0.24 + 0.18 * (i % 3);
                double h1 = h0 + (0.35 + 0.42 * ((i * 3) % 4) / 3.0) * wave - 0.28 * wave * wave;
                Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                Vec3 p0 = floor.add(dir.scale(r0)).add(0, h0, 0);
                Vec3 p1 = floor.add(dir.scale(r1)).add(0, Math.max(0.08, h1), 0);
                g.line(p0, p1, (finale ? 0.052 : 0.038) * fireFade,
                        tint(i % 3 == 0 ? fireCore : fireMid, a * fireFade * 0.92));
            }
        }
    }

    private static void powderFuse(GpuSkillFx.Geometry g, Vec3 from, Vec3 axis, Vec3 side, double length,
                                   double radius, double blastRadius, boolean warning, double age, double progress, double a) {
        double p = unit(progress);
        double fade = warning ? a : a * (1 - p);
        if (fade < .01) return;
        Vec3 end = from.add(axis.scale(length));
        // This is powder already on the ground. Warm the same scattered grains in place,
        // including the short wall fuse. Only the terminal cue creates a blast at the endpoint.
        double heat = warning ? .28 + .72 * p * p : unit(1 - age / 5);
        int grains = Math.clamp((int)Math.ceil(length * 2.3), 0, 26);
        for (int i = 0; i < grains && g.quads.size() < g.limit; i++) {
            double t = (i + .5 + .17 * Math.sin(3.72 * i)) / grains;
            double lateral = Math.sin(i * 4.3 + .8) * radius * .72;
            Vec3 c = from.lerp(end, t).add(side.scale(lateral));
            double size = Math.min(.085 + .023 * (i % 4), length * Math.min(t, 1 - t));
            powderPatch(g, c, axis, side, size, i, heat, fade);
        }
        if (!warning) return;
        for (int i = 0; i < 10 && g.quads.size() < g.limit; i++) {
            double angle = i * 2.39996;
            double r = blastRadius * (.13 + .78 * i / 9.);
            Vec3 c = end.add(r * Math.cos(angle), .035, r * Math.sin(angle));
            powderPatch(g, c, axis, side, .14 + .018 * (i % 2), i, heat, fade);
        }
    }

    private static void powderPatch(GpuSkillFx.Geometry g, Vec3 c, Vec3 axis, Vec3 side, double size,
                                    int seed, double heat, double fade) {
        Vec3 along = axis.scale(size), across = side.scale(size * (.38 + .22 * Math.cos(seed)));
        Vec3 edge = c.add(across);
        g.surface(c.subtract(along), edge, c.add(along), c.subtract(across).add(along.scale(.4)),
                tint(0x302B29, fade * .74), 0);
        g.surface(edge, edge.add(across.scale(.5)), edge.add(along.scale(.46)), c,
                tint(0x563725, fade * .66), 0);
        if (heat <= .01) return;
        double glow = heat * (.84 + .15 * Math.sin(seed * 7.1));
        Vec3 ember = c.add(0, .024, 0);
        g.line(ember.subtract(along.scale(.58)), ember.add(along.scale(.46)), .039, tint(0xFF6925, fade * glow));
        g.line(ember, ember.add(across).add(0, .06 + .17 * glow, 0), .021, tint(0xFFE18A, fade * glow));
    }

    private static void drawRavager(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                    Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress,
                                    double a, int flags, float partial) {
        int iron = 0x8A949E, dark = 0x2C3036, dust = 0xD8CFC2, gold = 0xF5B848, crimson = 0xC83C52, bronze = 0xD4823A;
        Vec3 livePos = actor != null ? actor.getPosition(partial) : floor;
        long actorKey = actor != null ? ((long) actor.getId() << 8) : 0L;
        switch (skill) {
            case "uppercut" -> { // Skill 1: Twin sculpted matte iron horns sweeping upward + upturned jagged stone slab
                double len = ClientRoster.number(area, "length", 3.6);
                double ang = Math.toRadians(ClientRoster.number(area, "angle", 80) * .5);
                if (warning) {
                    shockArc(g, floor.add(0, .12, 0), fwd, side, len * (.35 + .65 * progress), ang, .16, dust, iron, a * .85, 18);
                } else {
                    for (int s : new int[]{-1, 1}) {
                        Vec3 hBase = floor.add(0, .55, 0).add(side.scale(s * .65)).add(fwd.scale(.5));
                        matteBoneStake(g, hBase, fwd.add(side.scale(s * .35)), 1.95, .26, 0xC8D0D8, dark, a);
                    }
                    stoneSlab(g, floor.add(fwd.scale(len * .55)), fwd, side, 1.45, 1.55, .28, 0x525860, dust, a * .95);
                    slashRibbon(g, floor.add(0, 1.1, 0), fwd, side, len * .90, .58, -ang, ang, .26, iron, dust, a * .90, 18);
                }
            }
            case "poppy" -> { // Skill 2: Crimson-charcoal fear sonic roar shockwaves expanding from the jaws (no stone slabs!)
                double r = ClientRoster.number(area, "radius", 5.0);
                double ext = warning ? .20 + .80 * progress : easeOut(Math.min(1, .20 + age / 5.5));
                if (warning) {
                    shockRing(g, floor.add(0, .95, 0), 0.75 + 0.55 * progress, .14, crimson, dark, a * .85, 22);
                } else {
                    // Triple layered sonic roar pressure waves radiating from jaw height
                    shockRing(g, floor.add(0, 1.05, 0), r * ext, .28, crimson, dark, a * .92, 32);
                    shockRing(g, floor.add(0, .65, 0), r * ext * .76, .20, 0xFF7088, crimson, a * .80, 28);
                    shockRing(g, floor.add(0, .16, 0), r * ext * .52, .16, dust, 0x4A262E, a * .65, 24);
                    // Rising dread sound-bars around the roar perimeter
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4 + age * .08;
                        Vec3 p = floor.add(Math.cos(ang) * (r * ext * .82), .18, Math.sin(ang) * (r * ext * .82));
                        g.line(p, p.add(0, 1.15 * (1 - ext * .45), 0), .08, tint(crimson, a * .82));
                    }
                }
            }
            case "repair" -> { // Skill 3: Accelerating battering ram — wind-cone around lowered horns + fading hoof-scorch trail
                if (warning) {
                    Vec3 headAt = livePos.add(0, .95, 0).add(fwd.scale(1.1));
                    shockArc(g, headAt, fwd, side, 1.35, .85, .14, gold, iron, a * .85, 14);
                } else {
                    double accel = Math.clamp(age / 12.0, 0, 1);
                    Vec3 hornFront = livePos.add(0, 1.05, 0).add(fwd.scale(1.35));
                    // Tapered aerodynamic impact wind-cone wrapping the lowered horns, intensifying with speed
                    for (int s : new int[]{-1, 1}) {
                        Vec3 wingBack = livePos.add(0, .85, 0).add(side.scale(s * (1.05 + .35 * accel))).subtract(fwd.scale(.65));
                        g.ribbon(hornFront, hornFront.subtract(fwd.scale(.35)), wingBack.add(fwd.scale(.45)), wingBack,
                                tint(accel > 0.55 ? gold : dust, a * (.55 + .35 * accel)));
                        g.line(hornFront, wingBack, .07 + .04 * accel, tint(gold, a * (.70 + .25 * accel)));
                    }
                    // Dynamic fading hoof-scorch trail attached to the moving ravager (never a full-lane rectangle)
                    recordTrail(actorKey | 0x31L, livePos.add(0, .18, 0), .58 + .24 * accel, gold, 0x58524C, a * .88, 0.36);
                    recordTrail(actorKey | 0x32L, livePos.add(0, .95, 0), .28 + .16 * accel, dust, iron, a * .62, 0.28);
                }
            }
            case "watch" -> { // Contact and pincer are confirmed independently of the two charge paths.
                double len = ClientRoster.number(area, "length", 12.0);
                double halfW = ClientRoster.number(area, "radius", 1.0);
                Vec3 farEnd = floor.add(fwd.scale(len));
                // Subtle narrow dust-track side rails (no solid filled rectangle!)
                for (int s : new int[]{-1, 1}) {
                    Vec3 railA = floor.add(side.scale(s * halfW)).add(0, .08, 0);
                    Vec3 railB = farEnd.add(side.scale(s * halfW)).add(0, .08, 0);
                    g.line(railA, railB, .055, tint(bronze, a * .52));
                }
                // Companion ravager charges all the way from farEnd back to the skill's cast start origin (ticks 0..16)!
                if (!warning) {
                    if (actor != null) recordTrail(actorKey | 0x41L, livePos.add(0, .22, 0), .57, gold, bronze, a * .90, 0.42);
                    double compT = Math.clamp(age / 16.0, 0.0, 1.0);
                    if (age <= 16.5) {
                        Vec3 compPos = farEnd.subtract(fwd.scale(len * compT));
                        if (actor != null && CombatVisibility.region(Minecraft.getInstance(), compPos)) {
                            recordTrail(actorKey | 0x42L, compPos.add(0, .24, 0), .48, dust, bronze, a * .85 * (1 - 0.25 * compT), 0.38);
                            for (int s : new int[]{-1, 1}) {
                                Vec3 hoof = compPos.add(side.scale(s * .49)).add(0, .13, 0);
                                Vec3 wake = hoof.add(fwd.scale(.45 + .1 * Math.cos(age * 2.1 + s)));
                                g.line(hoof, wake, .05, tint(gold, a * .74));
                                crystal(g, wake, .09, .13, dust, a * .72, 0);
                            }
                        }
                    }
                }
            }
        }
    }

    private static void drawSilverfish(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                       Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int chitinDark = 0x3C434A, chitinLight = 0x9AA6B2, stoneDark = 0x484E54, stoneLight = 0x7A828A;
        int dustOchre = 0xA8A092, manaCyan = 0x3CC8FF, manaViolet = 0x7B68EE, leyBright = 0xD8F6FF;
        switch (skill) {
            case "gnaw" -> {
                // Skill 1 (蚀灵碎颚): Sculpted curved chitin mandibles snapping shut + inward-spiraling mana-siphon tendrils
                double r = ClientRoster.number(area, "radius", 2.8);
                if (warning) {
                    // Charge-up: widening serrated pincer arcs + inward mana filaments pulling toward jaws
                    double open = 0.48 + 0.52 * progress;
                    JsonObject charge = ClientRoster.object(ClientRoster.skill("silverfish","gnaw"), "charge");
                    r *= 1 + (ClientRoster.number(charge, "maxMultiplier", 1.35) - 1) * unit(progress);
                    for (int s : new int[]{-1, 1}) {
                        Vec3 base = floor.add(0, 0.35, 0).add(side.scale(s * 0.42));
                        Vec3 mid = base.add(fwd.scale(r * 0.42 * open)).add(side.scale(s * r * 0.36 * open));
                        Vec3 tip = base.add(fwd.scale(r * 0.85 * open)).add(side.scale(s * r * 0.14 * open));
                        g.line(base, mid, 0.16, tint(chitinDark, a * .88));
                        g.line(mid, tip, 0.11, tint(chitinLight, a * .92));
                    }
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * Math.PI / 3.0 + age * 0.22;
                        double dist = r * (1.0 - 0.55 * ((age * 0.14 + i * 0.17) % 1.0));
                        Vec3 p0 = floor.add(Math.cos(ang) * dist, 0.28, Math.sin(ang) * dist);
                        Vec3 p1 = floor.add(Math.cos(ang + 0.35) * (dist * 0.55), 0.38, Math.sin(ang + 0.35) * (dist * 0.55));
                        g.line(p0, p1, 0.055, tint(manaCyan, a * (0.45 + 0.5 * progress)));
                    }
                } else {
                    // Snap release: twin articulated matte chitin jaws clamping shut + 6 arcane mana-siphon arcs
                    double snap = easeOut(Math.min(1.0, age / 4.5));
                    double clampAngle = 0.72 * (1.0 - snap * 0.78);
                    for (int s : new int[]{-1, 1}) {
                        Vec3 root = floor.add(0, 0.38, 0).add(side.scale(s * 0.32)).subtract(fwd.scale(0.15));
                        Vec3 elbow = root.add(sweep(fwd, side, s * clampAngle).scale(r * 0.54));
                        Vec3 fang = root.add(sweep(fwd, side, s * (clampAngle * 0.22)).scale(r * 0.94));
                        // Articulate the mandibles in the horizontal bite plane.
                        Vec3 arm = flatDir(elbow.subtract(root)), tip = flatDir(fang.subtract(elbow));
                        fistBox(g, root.lerp(elbow,.5), arm, rightOf(arm), UP, root.distanceTo(elbow) * .5,
                                .15, .12, chitinDark, stoneLight, chitinLight, a);
                        fistBox(g, elbow.lerp(fang,.5), tip, rightOf(tip), UP, elbow.distanceTo(fang) * .5,
                                .11, .09, chitinDark, chitinLight, leyBright, a);
                        for (int tooth = 1; tooth <= 3; tooth++) {
                            Vec3 base = elbow.lerp(fang, tooth / 4.0);
                            Vec3 point = base.add(side.scale(-s * .29)).add(fwd.scale(.09));
                            g.surface(base.add(fwd.scale(-.12)), base.add(fwd.scale(.12)), point, point,
                                    tint(leyBright, a), 0);
                        }
                        g.line(elbow.add(0, 0.04, 0), fang.add(0, 0.04, 0), 0.065, tint(manaCyan, a * .90));
                    }
                    // Inward-coiling mana siphon tendrils draining from surrounding targets
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * Math.PI / 3.0 - age * 0.18;
                        double outerR = r * (0.95 - 0.35 * snap);
                        Vec3 out = floor.add(Math.cos(ang) * outerR, 0.26 + 0.22 * Math.sin(i + age * 0.3), Math.sin(ang) * outerR);
                        Vec3 mid = floor.add(Math.cos(ang + 0.55) * (outerR * 0.52), 0.42, Math.sin(ang + 0.55) * (outerR * 0.52));
                        Vec3 mouth = floor.add(0, 0.32, 0).add(fwd.scale(0.25));
                        g.line(out, mid, 0.075, tint(manaViolet, a * (1.0 - 0.35 * snap)));
                        g.line(mid, mouth, 0.065, tint(manaCyan, a * (1.0 - 0.25 * snap)));
                        crystal(g, mid, 0.09, 0.12, leyBright, a * (1.0 - 0.4 * snap), 2);
                    }
                }
            }
            case "sidetrack" -> {
                // #1d: Handled exclusively by sculptedBurrowMaw (v19_tunnel) — silence legacy twin rubber-tire holes!
            }
            case "masonry" -> {
                // Skill 3 (掀砖地陷): Authentic 3D tilting stone-brick floor heave & earthy sinkhole collapse
                double r = ClientRoster.number(area, "radius", 2.4);
                if (warning) {
                    // Cracking stone-mortar perimeter + 6 matte floor tiles rattling upward before eruption
                    shockRing(g, floor.add(0, 0.07, 0), r, 0.11, dustOchre, stoneDark, a * .84, 26);
                    double rattle = Math.sin(age * 1.8) * 0.06 * progress;
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * Math.PI / 3.0;
                        Vec3 rad = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        Vec3 tilePos = floor.add(rad.scale(r * 0.68)).add(0, 0.05 + 0.14 * progress + rattle, 0);
                        stoneSlab(g, tilePos, rad.scale(-1), rightOf(rad), 0.56, 0.22 + 0.28 * progress, 0.18, stoneDark, stoneLight, a * .88);
                    }
                } else {
                    // Violent inward-heaving masonry blocks + earthy dust implosion vortex (NO neon pillar!)
                    double t = Math.clamp(age / 9.0, 0.0, 1.0);
                    double heaveArc = Math.sin(Math.min(1.0, t * 1.15) * Math.PI); // pops up then settles
                    for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                        double ang = i * Math.PI * 0.25 + 0.18;
                        Vec3 rad = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        double pullDist = r * (0.86 - 0.34 * easeOut(t));
                        double lift = 0.12 + heaveArc * (0.95 + 0.35 * (i % 3));
                        Vec3 blockPos = floor.add(rad.scale(pullDist)).add(0, lift, 0);
                        stoneSlab(g, blockPos, rad.scale(-1), rightOf(rad), 0.62, 0.78, 0.22,
                                i % 2 == 0 ? stoneDark : 0x5A626A, stoneLight, a * .95);
                    }
                    // Inward-pulling ochre-gray dust streams converging to launch targets airborne
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double ang = i * Math.PI / 3.0 + age * 0.24;
                        Vec3 outer = floor.add(Math.cos(ang) * r * 0.92, 0.18, Math.sin(ang) * r * 0.92);
                        Vec3 inner = floor.add(Math.cos(ang + 0.5) * r * 0.22, 0.65 + 0.85 * heaveArc, Math.sin(ang + 0.5) * r * 0.22);
                        g.line(outer, inner, 0.11, tint(dustOchre, a * 0.72 * (1.0 - 0.35 * t)));
                    }
                    // Central upward dust-geyser burst
                    crystal(g, floor.add(0, 0.45 + 0.95 * heaveArc, 0), 0.48 * (1.0 - 0.3 * t), 0.72 * heaveArc, dustOchre, a * 0.58, 0);
                }
            }
            case "fault" -> {
                // The lock defines the center of the ellipse, including its two short end caps.
                double len = ClientRoster.number(area, "length", 12.0);
                double halfL = len * 0.5;
                double halfW = ClientRoster.number(area, "width", 2.2) * 0.5;
                double open = warning ? (0.25 + 0.75 * progress) : easeOut(Math.min(1.0, 0.20 + age / 5.0));
                // 1. Organic zigzagging central tectonic crack spine running the full 12-block major axis
                int segs = 12;
                Vec3 prev = floor.subtract(fwd.scale(halfL * 0.94)).add(0, 0.08, 0);
                for (int i = 1; i <= segs && g.quads.size() < g.limit; i++) {
                    double u = -1.0 + 2.0 * (i / (double) segs); // -1 .. +1 along major axis
                    double env = Math.sqrt(Math.max(0.0, 1.0 - u * u));
                    double zig = Math.sin(i * 2.35) * halfW * 0.28 * env;
                    Vec3 next = floor.add(fwd.scale(u * halfL * 0.94)).add(side.scale(zig)).add(0, 0.08, 0);
                    g.line(prev, next, (0.26 * env + 0.06) * open, tint(0x141A24, a * .95));
                    g.line(prev.add(0, 0.03, 0), next.add(0, 0.03, 0), (0.14 * env + 0.04) * open, tint(manaCyan, a * .92));
                    g.line(prev.add(0, 0.05, 0), next.add(0, 0.05, 0), (0.06 * env + 0.02) * open, tint(leyBright, a * .88));
                    prev = next;
                }
                // 2. True elliptical perimeter rim trace
                int rimSegs = 28;
                Vec3 prevRim = null;
                for (int i = 0; i <= rimSegs && g.quads.size() < g.limit; i++) {
                    double theta = 2.0 * Math.PI * i / rimSegs;
                    Vec3 pt = floor.add(fwd.scale(Math.cos(theta) * halfL)).add(side.scale(Math.sin(theta) * halfW)).add(0, 0.07, 0);
                    if (prevRim != null) g.line(prevRim, pt, 0.085, tint(manaViolet, a * .78));
                    prevRim = pt;
                }
                // 3. Upturned jagged bedrock plates + rising mana-drain crystals along both elliptical edges
                if (!warning) {
                    for (int i = -4; i <= 4 && g.quads.size() < g.limit; i++) {
                        double u = i / 4.5;
                        double env = Math.sqrt(Math.max(0.08, 1.0 - u * u));
                        double sideSign = (i & 1) == 0 ? 1.0 : -1.0;
                        Vec3 rim = floor.add(fwd.scale(u * halfL * 0.88)).add(side.scale(sideSign * halfW * env * 0.95));
                        stoneSlab(g, rim, side.scale(-sideSign), fwd, 0.42 + 0.34 * env, (0.45 + 0.72 * env) * open,
                                0.18, stoneDark, stoneLight, a * .94);
                        if ((i & 1) == 0) {
                            double rise = 0.25 + 0.85 * ((age * 0.10 + (i + 5) * 0.19) % 1.0);
                            crystal(g, floor.add(fwd.scale(u * halfL * 0.82)).add(0, rise, 0),
                                    0.11 * env + 0.05, 0.22 * env + 0.08, i % 4 == 0 ? leyBright : manaCyan, a * .86, 2);
                        }
                    }
                }
            }
        }
    }

    private static void drawSkeleton(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                     Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a,
                                     ClientRegions.Sample region, long trailBase, int serial, float partial) {
        int ivory = 0xEBE8D4, boneShadow = 0x8E8B78, soul = 0x72F0D2, soulBright = 0xB8FFF0, gold = 0xFFE8A4;
        switch (skill) {
            case "notch", "draw_impact" -> { // Passive soul-bone return wisp + spiral wind ring!
                Vec3 chest = actor != null
                        ? java.util.Objects.requireNonNullElse(RigSocketRegistry.position(actor.getId(), RigSocketRegistry.CHEST, partial),
                                actor.getPosition(partial).add(0, 1.15, 0))
                        : floor.add(0, 1.15, 0);
                double t = Math.clamp(age / 5.0, 0.0, 1.0);
                Vec3 start = floor.add(0, 0.95, 0);
                if (start.distanceToSqr(chest) > 0.35) {
                    Vec3 wisp = start.lerp(chest, easeOut(t)).add(0, Math.sin(t * Math.PI) * 0.38, 0);
                    crystal(g, wisp, 0.12, 0.16, soulBright, a * (1.0 - 0.3 * t), 2);
                    recordTrail(trailBase ^ 0x4E544348L, wisp, 0.08, soulBright, soul, a * 0.85, 0.25);
                }
                shockRing(g, floor.add(0, 0.95, 0), 0.45 + 0.55 * easeOut(t), 0.09, soulBright, ivory, a * (1.0 - t * 0.6), 16);
            }
            case "shaft" -> { // Q (回旋骨镖): Spinning twin-bladed bone boomerang + bone-white & soul-emerald double-helix ribbon wake!
                if (!ProjectilePresentation.flight(phase, area, warning)) return;
                Vec3 pos = region != null ? region.center() : floor.add(0, phase == Wire.CUE_PROJECTILE ? .20 : 1.18, 0);
                double spin = age * 1.35;
                Vec3 b1 = new Vec3(Math.cos(spin), 0.05, Math.sin(spin));
                Vec3 b2 = new Vec3(Math.cos(spin + Math.PI), -0.05, Math.sin(spin + Math.PI));
                matteBoneStake(g, pos.subtract(b1.scale(0.18)), b1, 0.82, 0.13, ivory, boneShadow, a * .98);
                matteBoneStake(g, pos.subtract(b2.scale(0.18)), b2, 0.82, 0.13, ivory, boneShadow, a * .98);
                shockRing(g, pos, 0.82, 0.11, soulBright, soul, a * .90, 20);
                // Double-helix bone-white & pale soul-emerald ribbon wake!
                Vec3 hA = pos.add(side.scale(Math.cos(spin * 0.7) * 0.36)).add(0, Math.sin(spin * 0.7) * 0.22, 0);
                Vec3 hB = pos.add(side.scale(-Math.cos(spin * 0.7) * 0.36)).add(0, -Math.sin(spin * 0.7) * 0.22, 0);
                recordTrail(trailBase ^ 0x53484631L, hA, 0.11, ivory, boneShadow, a * 0.88, 0.34);
                recordTrail(trailBase ^ 0x53484632L, hB, 0.11, soulBright, soul, a * 0.90, 0.34);
            }
            case "shove", "skeleton_counter_v9" -> { // Parry flash and counter shot.
                Vec3 mid = actor != null
                        ? java.util.Objects.requireNonNullElse(RigSocketRegistry.position(actor.getId(), RigSocketRegistry.LEFT_HAND, partial),
                                actor.getPosition(partial).add(0, 1.15, 0).add(fwd.scale(0.45)))
                        : floor.add(0, 1.15, 0);
                if (skill.equals("shove")) {
                    // The guard itself follows the live shield. Only flash the cross brace on entry.
                    double snap = easeOut(age / 2.5);
                    double flash = a * (1 - unit(age / 6));
                    if (flash < .01) return;
                    Vec3 brace = mid.add(fwd.scale(.2));
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 diagonal = side.scale(.24 + .32 * snap).add(0, sign * (.18 + .25 * snap), 0);
                        Vec3 from = brace.subtract(diagonal), to = brace.add(diagonal);
                        g.line(from, to, .057, tint(soul, flash * .62));
                        g.line(from, to, .021, tint(ivory, flash));
                    }
                } else {
                    crystal(g, mid, .12, .22, soulBright, a * (1 - unit(age / 4)), 2);
                }
            }
            case "draw" -> {
                Vec3 base = actor != null ? actor.getPosition(partial) : floor;
                // Recoil can stop short against terrain. Trail the actual feet instead of predicting a landing.
                if (!warning && actor != null) {
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 ankle = base.add(side.scale(.23 * sign)).add(0, .18, 0);
                        recordTrail(trailBase ^ (sign < 0 ? 0x4511L : 0x4512L), ankle, .105, soulBright, soul, a * .72, .24);
                    }
                }
                Vec3 bow = actor != null ? RigSocketRegistry.position(actor.getId(), RigSocketRegistry.LEFT_HAND, partial) : null;
                Vec3 quiver = actor != null ? RigSocketRegistry.position(actor.getId(), RigSocketRegistry.BACK, partial) : null;
                if (bow != null) crystal(g, bow, 0.18, 0.32, soulBright, a * 0.94, 2);
                if (quiver != null) crystal(g, quiver.add(0, 0.25, 0), 0.16, 0.28, soul, a * 0.90, 2);
            }
            case "palisade" -> {
                if (phase == Wire.CUE_FIELD_START)
                    boneVolley(g, area, floor, fwd, side, actor, partial, warning, age, progress, a, ivory, boneShadow, soul, soulBright);
            }
        }
    }

    /** Pulse-synchronized Varus-E-grade Sky-Arcing Slanted Bone Arrow Downpour (箭雨) + Curved Erupting Bone Palisade (骨林)! */
    private static void boneVolley(GpuSkillFx.Geometry g, JsonObject area, Vec3 rear, Vec3 fwd, Vec3 side,
                                   Entity actor, float partial, boolean warning, double age, double progress, double a,
                                   int ivory, int boneShadow, int soul, int bright) {
        double length = ClientRoster.number(area, "length", 4.2);
        double half = ClientRoster.number(area, "width", 3.6) * .5;
        double every = Math.max(1, ClientRoster.number(area, "every", 12));
        double active = Math.max(1, ClientRoster.number(area, "duration", 46) - ClientRoster.number(area, "delay", 8));
        double last = Math.floor((active - 1) / every) * every;
        double cycle = warning ? 0 : age - Math.min(last, Math.floor(age / every) * every);
        boolean next = !warning && age < last && cycle > every * .45;
        double drop = warning ? unit(progress) : next ? unit((cycle / every - .45) / .55) : 1;
        double fade = warning || next ? .3 + .7 * drop : 1 - ease(unit(cycle / (every * .45)));
        double flash = warning ? 0 : 1 - unit(cycle / 3);
        Vec3 front = rear.add(fwd.scale(length));

        // Headless geometry unit-test fast path (AdvancingVolleyTest requires <320 quads & y<1.8 at exact pulse tick 0)
        if (!g.propsOnly()) {
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 offset = side.scale(sign * half);
                Vec3 corner = front.add(offset);
                g.line(rear.add(offset), corner, .024, tint(ivory, a * (warning ? .48 : .32)));
                g.line(corner.subtract(fwd.scale(.48)).subtract(offset.scale(.16)), corner,
                        .042, tint(bright, a * (.52 + .42 * flash)));
            }
            g.line(front.subtract(side.scale(half)), front.add(side.scale(half)), .036, tint(ivory, a * (.52 + .40 * flash)));
            if (fade < .01) return;
            double stakeGrow = (warning || next) ? 0.35 * drop : (0.35 + 0.65 * easeOut(Math.min(1.0, cycle / 2.2))) * fade;
            for (int s = 0; s < 8 && g.quads.size() < g.limit; s++) {
                int sRow = s / 4, sCol = s % 4;
                double x = length * (0.22 + sRow * 0.46 + (sCol & 1) * 0.05);
                double z = half * ((sCol - 1.5) * 0.48 + (sRow - 0.5) * 0.10);
                Vec3 base = rear.add(fwd.scale(x)).add(side.scale(z));
                double stakeH = (0.90 + (s % 3) * 0.24) * stakeGrow;
                if (stakeH > 0.08) {
                    Vec3 stakeAxis = UP.add(side.scale(((s & 1) == 0 ? 1 : -1) * 0.15)).add(fwd.scale(0.11)).normalize();
                    matteBoneStake(g, base, stakeAxis, stakeH, 0.125, ivory, boneShadow, a * fade * 0.94);
                }
            }
            for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
                int row = i / 4, col = i % 4;
                double x = length * (0.22 + row * 0.28 + 0.03 * (col & 1));
                double z = half * ((col - 1.5) * 0.50 + ((row & 1) == 0 ? -0.07 : 0.07));
                Vec3 landing = rear.add(fwd.scale(x)).add(side.scale(z));
                double h = (1 - drop * drop) * (2.25 + (row % 2) * 0.36 + (col % 3) * 0.15);
                Vec3 tip = landing.subtract(fwd.scale(h * .16)).add(0, .03 + h, 0);
                Vec3 axis = UP.subtract(fwd.scale(.20)).normalize();
                Vec3 cross = axis.cross(side).normalize();
                Vec3 head = tip.add(axis.scale(.28)), nock = tip.add(axis.scale(1.10));
                double light = a * fade;
                fistBox(g, head.lerp(nock, .5), axis, side, cross, .41, .034, .034, boneShadow, ivory, bright, light);
                for (int sign = -1; sign <= 1; sign += 2) {
                    g.surface(tip, head.add(side.scale(.13 * sign)), head.add(cross.scale(.08)), tip,
                            tint(sign > 0 ? ivory : boneShadow, light), 0);
                    g.surface(nock, nock.add(side.scale(.11 * sign)), nock.subtract(axis.scale(.25)), nock,
                            tint(soul, light * .93), 0);
                }
            }
            return;
        }

        // ==================== LIVE GAMEPLAY: CONTINUOUS VARUS-E PARABOLIC BALLISTIC ARROW RAIN + BONE FOREST ====================
        // Reconstruct the invariant cast origin across all 4 advancing pulses so no arrow ever vanishes in mid-air
        // and no wave blinks out every 12 ticks!
        JsonObject advance = ClientRoster.object(area, "advance");
        double advTicks = Math.max(1.0, ClientRoster.number(advance, "ticks", 36.0));
        double advDist = ClientRoster.number(advance, "distance", 12.6);
        double delayTicks = Math.max(1.0, ClientRoster.number(area, "delay", 8.0));
        double totalActive = Math.max(1.0, ClientRoster.number(area, "duration", 56.0) - delayTicks);
        double advFrac = warning ? 0.0 : Math.clamp(age / advTicks, 0.0, 1.0);
        Vec3 castOrigin = rear.subtract(fwd.scale(advDist * advFrac));
        double totalTick = warning ? (unit(progress) * delayTicks) : (delayTicks + age);
        double totalEnd = delayTicks + totalActive;
        if (totalTick >= totalEnd + 3.0) return;

        double globalEndFade = Math.clamp((totalEnd + 2.5 - totalTick) / 7.5, 0.0, 1.0);
        if (globalEndFade < 0.02) return;

        // Bow release anchor: follows live bow socket only during initial windup release, then locks in world space
        // so walking away never drags already-airborne parabolic arrows sideways!
        Vec3 worldBow = castOrigin.add(0, 1.38, 0).add(fwd.scale(0.45));
        if (warning && actor != null && totalTick < delayTicks * 0.85) {
            Vec3 liveBow = RigSocketRegistry.position(actor.getId(), RigSocketRegistry.LEFT_HAND, partial);
            if (liveBow != null && liveBow.distanceToSqr(worldBow) < 9.0) {
                double lockMix = Math.clamp(totalTick / (delayTicks * 0.85), 0.0, 1.0);
                worldBow = liveBow.lerp(worldBow, lockMix * lockMix);
            }
        }

        double corridorTotalLen = advDist + length;
        int totalArrows = 38;

        // 1. Continuous Unbroken Parabolic Ballistic Arrows: Bow -> High Sky Apex -> Slanted Plunge -> Embedded Ground Quiver!
        for (int i = 0; i < totalArrows && g.quads.size() + 18 < g.limit; i++) {
            // Stratified along corridor depth [0.05..0.96] & organic Golden-Angle lateral width [-0.88..+0.88]
            double depthFrac = (i + 0.35 + 0.28 * (((i * 7) % 5) / 4.0 - 0.5)) / (totalArrows + 0.4);
            depthFrac = Math.clamp(depthFrac, 0.04, 0.96);
            double uLat = (((i * 0.618034 * 1.9) + 0.17 * (i % 5)) % 1.0) * 2.0 - 1.0;
            double x = corridorTotalLen * depthFrac;
            double z = half * 0.88 * uLat;
            Vec3 landing = castOrigin.add(fwd.scale(x)).add(side.scale(z)).add(0, 0.02, 0);

            // Tight Varus-E skyward fan release during windup -> lands right as the advancing damage front sweeps depthFrac!
            double tLaunch = 0.15 + depthFrac * (delayTicks * 0.58) + (i % 4) * 0.38;
            double tLand = delayTicks + Math.max(0.0, (x - length * 0.45) / Math.max(0.1, advDist)) * advTicks
                    + ((i * 5 + 2) % 7) * 0.48;
            if (totalTick < tLaunch) continue;

            // High arching quadratic Bezier apex P1 between bow and landing cell
            double apexHeight = 4.5 + depthFrac * 2.35 + (i % 3) * 0.36;
            Vec3 apex = worldBow.lerp(landing, 0.54).add(side.scale(uLat * 0.24)).add(0, apexHeight, 0);

            double flightSpan = Math.max(3.5, tLand - tLaunch);
            double u = (totalTick - tLaunch) / flightSpan;

            if (u < 1.0) {
                // IN-FLIGHT PARABOLIC ARC: Semi-transparent ghostly bone arrows while airborne before embedding!
                double om = 1.0 - u;
                Vec3 tip = worldBow.scale(om * om).add(apex.scale(2.0 * om * u)).add(landing.scale(u * u));
                Vec3 vel = apex.subtract(worldBow).scale(2.0 * om).add(landing.subtract(apex).scale(2.0 * u));
                Vec3 flightDir = vel.lengthSqr() > 1e-5 ? vel.normalize() : UP;
                Vec3 axisToNock = flightDir.scale(-1.0);
                double flightAlpha = a * globalEndFade * Math.min(1.0, u * 5.0) * (0.34 + 0.16 * u);

                drawVarusBoneArrow3D(g, tip, axisToNock, side, 1.24, ivory, boneShadow, soul, bright, flightAlpha, false);

                // Semi-transparent curved parabolic comet ribbon trailing along the Bezier curve
                int trailSegs = 4;
                double trailSpanU = Math.min(u, 0.26);
                Vec3 prevPt = tip.add(axisToNock.scale(0.32));
                for (int ts = 1; ts <= trailSegs && g.quads.size() + 2 < g.limit; ts++) {
                    double tu = Math.max(0.0, u - trailSpanU * (ts / (double) trailSegs));
                    double tom = 1.0 - tu;
                    Vec3 curPt = worldBow.scale(tom * tom).add(apex.scale(2.0 * tom * tu)).add(landing.scale(tu * tu));
                    double segFade = (1.0 - (ts - 0.5) / trailSegs) * flightAlpha;
                    g.line(prevPt, curPt, 0.052 * (1.05 - 0.45 * ts / trailSegs), tint(soul, segFade * 0.65));
                    if (ts <= 2) {
                        g.line(prevPt, curPt, 0.022, tint(bright, segFade * 0.85));
                    }
                    prevPt = curPt;
                }
            } else {
                // EMBEDDED ON GROUND: Solidifies immediately to full opaque bone geometry on touchdown!
                double impactAge = totalTick - tLand;
                double arrowHoldFade = globalEndFade * Math.clamp(1.0 - Math.max(0.0, impactAge - 24.0) / 12.0, 0.0, 1.0);
                if (arrowHoldFade < 0.03) continue;

                Vec3 finalDive = landing.subtract(apex);
                Vec3 axisToNock = finalDive.lengthSqr() > 1e-5 ? finalDive.normalize().scale(-1.0)
                        : new Vec3(-fwd.x * 0.48, 0.877, -fwd.z * 0.48).normalize();
                double quiver = impactAge < 3.6
                        ? Math.sin(impactAge * 3.9 + i * 1.7) * 0.045 * Math.exp(-impactAge * 0.62) : 0.0;
                if (quiver != 0.0) axisToNock = axisToNock.add(side.scale(quiver)).normalize();

                double groundedAlpha = Math.min(1.0, a * arrowHoldFade);
                drawVarusBoneArrow3D(g, landing, axisToNock, side, 1.28, ivory, boneShadow, soul, bright,
                        groundedAlpha, groundedAlpha >= 0.945);

                // Crisp expanding Varus ring splash & bone sparks on touchdown!
                if (impactAge < 3.0) {
                    double impU = impactAge / 3.0;
                    double impFade = (1.0 - impU) * a * globalEndFade;
                    double ringR = 0.14 + 0.52 * easeOut(impU);
                    int segs = 6;
                    for (int rIdx = 0; rIdx < segs && g.quads.size() + 2 < g.limit; rIdx++) {
                        double a0 = rIdx * (Math.TAU / segs), a1 = (rIdx + 1) * (Math.TAU / segs);
                        Vec3 d0 = new Vec3(Math.cos(a0), 0, Math.sin(a0)), d1 = new Vec3(Math.cos(a1), 0, Math.sin(a1));
                        g.surface(landing.add(d0.scale(ringR * 0.74)).add(0, 0.015, 0),
                                landing.add(d0.scale(ringR)).add(0, 0.015, 0),
                                landing.add(d1.scale(ringR)).add(0, 0.015, 0),
                                landing.add(d1.scale(ringR * 0.74)).add(0, 0.015, 0),
                                tint((i & 1) == 0 ? soul : bright, impFade * 0.80), 1);
                    }
                    for (int sp = -1; sp <= 1; sp += 2) {
                        Vec3 sparkTip = landing.add(side.scale(sp * (0.14 + 0.28 * impU)))
                                .add(fwd.scale(0.10 * sp)).add(0, 0.08 + 0.32 * impU * (1.0 - 0.5 * impU), 0);
                        g.line(landing.add(0, 0.02, 0), sparkTip, 0.024, tint(bright, impFade * 0.92));
                    }
                }
            }
        }

        // 2. Progressive Curved 3D Bone-Rib Palisade Spikes (破土白骨荆棘林): erupt seamlessly as the arrow rain sweeps forward, ZERO blinking!
        int totalStakes = 20;
        for (int s = 0; s < totalStakes && g.quads.size() + 18 < g.limit; s++) {
            boolean leftEdge = (s & 1) == 0;
            double alongFrac = (s + 0.5) / totalStakes;
            double sx = corridorTotalLen * Math.clamp(0.05 + 0.90 * alongFrac, 0.04, 0.96);
            boolean interior = (s % 5 == 2);
            double sz = interior
                    ? half * (leftEdge ? -0.34 : 0.34)
                    : half * (leftEdge ? -1.0 : 1.0) * (0.72 + 0.16 * ((s * 3) % 3) / 2.0);
            double tErupt = delayTicks + Math.max(0.0, (sx - length * 0.55) / Math.max(0.1, advDist)) * advTicks + 0.6;
            double stakeAge = totalTick - tErupt;
            if (stakeAge <= 0.0) continue;

            double grow = easeOut(Math.min(1.0, stakeAge / 3.2));
            double stakeFade = globalEndFade * Math.clamp(1.0 - Math.max(0.0, stakeAge - 24.0) / 14.0, 0.0, 1.0);
            if (stakeFade < 0.03) continue;

            Vec3 base = castOrigin.add(fwd.scale(sx)).add(side.scale(sz));
            double totalH = (1.06 + (s % 4) * 0.19) * grow * (0.45 + 0.55 * stakeFade);
            if (totalH > 0.12) {
                double outSign = sz >= 0 ? 1.0 : -1.0;
                Vec3 lowerAxis = UP.add(side.scale(outSign * 0.26)).add(fwd.scale(0.16)).normalize();
                Vec3 knee = base.add(lowerAxis.scale(totalH * 0.54));
                Vec3 upperAxis = UP.add(side.scale(-outSign * 0.16)).add(fwd.scale(0.28)).normalize();
                matteBoneStake(g, base, lowerAxis, totalH * 0.58, 0.14, boneShadow, ivory, a * stakeFade * 0.96);
                matteBoneStake(g, knee.subtract(lowerAxis.scale(0.05)), upperAxis, totalH * 0.52, 0.10, ivory, bright, a * stakeFade * 0.98);
                g.line(base.add(0, 0.08, 0), knee.add(upperAxis.scale(totalH * 0.42)), 0.020, tint(soul, a * stakeFade * 0.68));
            }
        }
    }

    /** Sculpted 3D slanted bone-and-soul arrow (semi-transparent while airborne, depth-writing solid once embedded!). */
    private static void drawVarusBoneArrow3D(GpuSkillFx.Geometry g, Vec3 tip, Vec3 axisToNock, Vec3 refSide,
                                             double len, int ivory, int boneShadow, int soul, int bright,
                                             double light, boolean solidGrounded) {
        if (light < 0.02 || g.quads.size() + 10 >= g.limit) return;
        Vec3 s = axisToNock.cross(UP);
        if (s.lengthSqr() < 1e-4) s = refSide;
        else s = s.normalize();
        Vec3 cross = axisToNock.cross(s).normalize();
        Vec3 head = tip.add(axisToNock.scale(len * 0.24));
        Vec3 nock = tip.add(axisToNock.scale(len));
        if (solidGrounded) {
            Vec3 center = head.lerp(nock, 0.5);
            Vec3 df = axisToNock.scale(len * 0.38), dr = s.scale(0.033), du = cross.scale(0.033);
            Vec3 p001 = center.subtract(df).subtract(dr).add(du), p101 = center.add(df).subtract(dr).add(du);
            Vec3 p111 = center.add(df).add(dr).add(du), p011 = center.subtract(df).add(dr).add(du);
            Vec3 p000 = center.subtract(df).subtract(dr).subtract(du), p100 = center.add(df).subtract(dr).subtract(du);
            Vec3 p110 = center.add(df).add(dr).subtract(du), p010 = center.subtract(df).add(dr).subtract(du);
            solidBoneQuad(g, p001, p101, p111, p011, 0xFF000000 | bright);
            solidBoneQuad(g, p100, p110, p111, p101, 0xFF000000 | ivory);
            solidBoneQuad(g, p010, p011, p111, p110, 0xFF000000 | ivory);
            solidBoneQuad(g, p100, p101, p001, p000, 0xFF000000 | boneShadow);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 barb = head.add(s.scale(0.135 * sign)).subtract(axisToNock.scale(0.05));
                Vec3 ridge = head.add(cross.scale(0.075 * sign));
                solidBoneQuad(g, tip, barb, ridge, tip, 0xFF000000 | (sign > 0 ? bright : ivory));
            }
            for (int v = 0; v < 3; v++) {
                double ang = v * (Math.TAU / 3.0) + 0.35;
                Vec3 vaneDir = s.scale(Math.cos(ang)).add(cross.scale(Math.sin(ang)));
                Vec3 quillOut = nock.subtract(axisToNock.scale(0.04)).add(vaneDir.scale(0.135));
                Vec3 quillBase = nock.subtract(axisToNock.scale(0.32));
                solidBoneQuad(g, nock, quillOut, quillBase, nock, 0xFF000000 | (v == 0 ? bright : soul));
            }
            return;
        }
        // Airborne semi-transparent translucent pass
        fistBox(g, head.lerp(nock, 0.5), axisToNock, s, cross, len * 0.38, 0.032, 0.032, boneShadow, ivory, bright, light);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 barb = head.add(s.scale(0.135 * sign)).subtract(axisToNock.scale(0.05));
            Vec3 ridge = head.add(cross.scale(0.075 * sign));
            g.surface(tip, barb, ridge, tip, tint(sign > 0 ? bright : ivory, light), 0);
        }
        for (int v = 0; v < 3; v++) {
            double ang = v * (Math.TAU / 3.0) + 0.35;
            Vec3 vaneDir = s.scale(Math.cos(ang)).add(cross.scale(Math.sin(ang)));
            Vec3 quillOut = nock.subtract(axisToNock.scale(0.04)).add(vaneDir.scale(0.135));
            Vec3 quillBase = nock.subtract(axisToNock.scale(0.32));
            g.surface(nock, quillOut, quillBase, nock, tint(v == 0 ? bright : soul, light * 0.92), 0);
        }
    }

    private static void solidBoneQuad(GpuSkillFx.Geometry g, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int opaqueArgb) {
        if (g.quads.size() >= g.limit) return;
        g.quads.add(new GpuSkillFx.Quad(
                g.vertex(a, 0f, 40f, opaqueArgb),
                g.vertex(b, 1f, 40f, opaqueArgb),
                g.vertex(c, 1f, 41f, opaqueArgb),
                g.vertex(d, 0f, 41f, opaqueArgb)));
    }

    private static void drawHorseRider(GpuSkillFx.Geometry g, String skill, JsonObject area, int phase, boolean warning,
                                       Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress,
                                       double a, int flags, long trailBase, float partial) {
        // Distinct Thunder-Cavalry Royal Indigo-Sapphire + Pale Bone-Gold Lightning palette (ZERO Warden sculk-teal overlap!)
        int teal = 0x7A94FF, ivory = 0xF0ECDC, storm = 0x181F4C, bright = 0xEEF2FF, steel = 0xC8D4F8;
        Vec3 livePos = actor != null ? actor.getPosition(partial) : floor;
        long actorKey = actor != null ? ((long) actor.getId() << 8) : 0L;
        switch (skill) {
            case "edge" -> {
                // In live gameplay (g.propsOnly() == true), the rider's real 3D Two-Handed Long War-Halberd + DynamicWeaponTrail
                // + skeleton_horse_rider.json's LoL Hecarim Q crescent slash layers own 100% of the visual (ZERO protruding cyan cones!).
                if (g.propsOnly()) return;
                double r = ClientRoster.number(area, "radius", 3.9);
                double inner = ClientRoster.number(area, "innerRadius", 0);
                double span = r - inner;
                if (span <= .01) return;
                Vec3 center = (actor != null ? actor.getPosition(partial) : floor).add(0, .06, 0);
                Vec3 track = center.add(0, .04, 0);
                if (warning) {
                    shockRing(g, track, r - .015, .030, bright, teal, a * (.22 + .24 * progress), 32);
                    if (inner > 0) {
                        shockRing(g, track, inner + .015, .030, teal, storm, a * (.18 + .20 * progress), 28);
                    } else if (g.quads.size() < g.limit) {
                        Vec3 p = track.add(fwd.scale(.01));
                        g.surface(track, p, p.add(side.scale(.01)), track, tint(teal, a * .18), 2);
                    }
                    Vec3 tipPos = actor != null ? RigSocketRegistry.position(actor.getId(), RigSocketRegistry.WEAPON_TIP, partial) : null;
                    Vec3 lanceReady = tipPos != null ? tipPos : center.add(0, 1.45, 0).add(side.scale(1.15)).subtract(fwd.scale(.65));
                    crystal(g, lanceReady, .14 + .08 * progress, .22, bright, a * .92, 2);
                } else {
                    Vec3 mid = center.add(0, 1.32, 0);
                    double spinProg = Math.clamp(age / 7.2, 0.0, 1.0);
                    double headAng = -Math.PI * 0.85 + spinProg * (Math.PI * 2.15);
                    double arcSpan = Math.min(2.15, 0.75 + spinProg * 1.85) * (1.0 - 0.35 * Math.max(0.0, (spinProg - 0.75) / 0.25));
                    double tailAng = headAng - arcSpan;
                    double outerRibW = Math.min(0.62, span * 0.30);
                    double innerRibW = Math.min(0.42, span * 0.22);
                    slashRibbon(g, mid, fwd, side, r - outerRibW * 0.52, outerRibW, -tailAng, -headAng, .05, ivory, bright, a * .96, 22);
                    slashRibbon(g, mid.add(0, -.04, 0), fwd, side, inner + Math.max(innerRibW * 0.55, span * 0.55), innerRibW,
                            -tailAng * 0.92 - headAng * 0.08, -headAng, -.03, teal, bright, a * .80, 18);
                    Vec3 direction = sweep(fwd, side, headAng);
                    spear(g, mid.add(direction.scale(inner)), mid.add(direction.scale(r)), .68, steel, ivory, teal, bright, a * 0.96);
                }
            }
            case "scabbard" -> { // Skill 2 (天雷马阵): only render thrown projectile if a legacy projectile cue ever fires
                if (!warning && ProjectilePresentation.flight(phase, area, false)) {
                    Vec3 pos = floor.add(0, phase == Wire.CUE_PROJECTILE ? .12 : 1.45, 0);
                    spear(g, pos.subtract(fwd.scale(1.65)), pos.add(fwd.scale(.75)), 1.05, storm, ivory, teal, bright, a * .96);
                    Vec3 guard = pos.subtract(fwd.scale(.15));
                    g.line(guard.subtract(side.scale(.38)), guard.add(side.scale(.38)), .085, tint(ivory, a * .95));
                    recordTrail(trailBase ^ 0x4C414E43L, pos, .24, bright, teal, a * .84, 0.38);
                }
            }
            case "sidestep" -> { // Skill 3: Phantom Hoof Stomp — hoof-rune windup -> radiating bone-rib spikes & fear ripple
                double r = ClientRoster.number(area, "radius", 3.8);
                if (warning) {
                    // Converging spectral hoof-runes under the rearing warhorse
                    double shrink = Math.max(0.20, 1.0 - progress * 0.75);
                    shockRing(g, floor.add(0, .10, 0), r * shrink, .14, bright, teal, a * .82, 26);
                    shockRing(g, floor.add(0, .10, 0), r, .08, teal, storm, a * .42, 28);
                } else {
                    double ext = easeOut(Math.min(1.0, .25 + age / 4.5));
                    shockRing(g, floor.add(0, .12, 0), r * ext, .26, bright, teal, a * .92, 30);
                    // 8 sculpted 3D matte ivory bone-rib spikes erupting around the stomp perimeter
                    for (int i = 0; i < 8; i++) {
                        double ang = i * Math.PI / 4 + 0.2;
                        Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        matteBoneStake(g, floor.add(radial.scale(r * .86 * ext)), radial, 1.35 * (1 - age * .04), .17, ivory, storm, a * .94);
                    }
                }
            }
            case "sentence" -> { // Skill 4: NO giant filled rectangle! Sleek tactical rails + moving trail + wide 140°/3.9m terminal fan
                JsonObject charge = ClientRoster.object(area, "chargeGeometry");
                double len = ClientRoster.number(area, "length", 4);
                double halfW = ClientRoster.number(area, "radius", .9);
                double endLen = ClientRoster.number(area, "endLength", 3.9);
                double endAng = Math.toRadians(ClientRoster.number(area, "endAngle", 140) * .5);
                double endSweep = ClientRoster.number(area, "endSweepRadius", 0);
                boolean terminal = (flags & Wire.CUE_TERMINAL) != 0;
                if (terminal) {
                    Vec3 mid = floor.add(0, 1.35, 0);
                    if (endSweep > 0) {
                        // The shorter return arc covers the rider's flanks and back, not the whole lane.
                        shockArc(g, floor.add(0, .14, 0), fwd.reverse(), side.reverse(), endSweep - .07,
                                Math.PI - endAng, .2, bright, teal, a * .88, 24);
                        slashRibbon(g, mid, fwd, side, endSweep * .88, Math.min(.52, endSweep * .28), endAng, Math.TAU - endAng,
                                -.12, teal, bright, a * .72, 20);
                    }
                    slashRibbon(g, mid, fwd, side, endLen, .86, -endAng, endAng, .10, ivory, bright, a, 28);
                    slashRibbon(g, mid.add(0, -.02, 0), fwd, side, endLen * .97, .60, -endAng, endAng, .08, teal, bright, a * .88, 26);
                    shockArc(g, floor.add(0, .14, 0), fwd, side, endLen, endAng, .30, bright, teal, a * .95, 28);
                } else if (warning) {
                    // Organic spectral gallop wind-wake + terminal crescent arc (NO box rails or chevron arrows!)
                    double min = ClientRoster.number(charge, "minLength", 4);
                    double curLen = min + (ClientRoster.number(charge, "maxLength", 14) - min) * unit(progress);
                    Vec3 endAt = floor.add(fwd.scale(curLen));
                    energyLane(g, floor, fwd, side, curLen, halfW * 0.85, 0.12, storm, teal, bright, a * 0.68);
                    shockArc(g, endAt.add(0, .10, 0), fwd, side, endLen, endAng, .15, bright, teal, a * .85, 22);
                } else {
                    // Active gallop charge: fading spectral hoof-fire & couched lance spearhead moving WITH the rider!
                    Vec3 lancePos = livePos.add(0, 1.35, 0).add(fwd.scale(1.15));
                    spear(g, lancePos.subtract(fwd.scale(1.5)), lancePos.add(fwd.scale(1.35)), 1.25, storm, teal, bright, 0xFFFFFF, a * .95);
                    recordTrail(actorKey | 0x45L, livePos.add(0, .20, 0), .68, bright, teal, a * .88, 0.45);
                    recordTrail(actorKey | 0x46L, livePos.add(0, 1.30, 0), .30, ivory, teal, a * .68, 0.34);
                }
            }
        }
    }

    /** Night feathers mark the perimeter during the warning, then sweep down from the wings. */
    private static void nightPlumes(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double radius,
                                    double age, double releaseAge, double a) {
        if (releaseAge < 0) {
            double gather = ease(age / (age - releaseAge));
            for (int i = 0; i < 10 && g.quads.size() < g.limit; i++) {
                Vec3 axis = sweep(fwd, side, i * Math.PI / 5);
                Vec3 tip = floor.add(axis.scale(radius));
                Vec3 base = tip.subtract(axis.scale(.2 + gather * .33)).add(0, .42 - gather * .33, 0);
                Vec3 half = rightOf(axis).scale(.14);
                g.surfaceGradient(base.subtract(half), base.add(half), tip, tip,
                        tint(0x465192, .35 * a), tint(0x9AA3FF, .53 * a),
                        tint(0xE6FED2, a), tint(0xE6FED2, a), 2);
                g.line(base, tip, .026, tint(0xC3DBFF, a));
            }
            return;
        }

        double open = easeOut(releaseAge / 3.6), settle = ease((releaseAge - 3) / 7);
        double glow = a * (1 - settle);
        for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
            double spin = .42 * open + settle * .23;
            Vec3 d = sweep(fwd, side, i * Math.PI / 6 + spin);
            double length = (.52 + .15 * (i % 2)) * (1 - .53 * settle);
            double span = (radius - .04 - length) * (.40 + .60 * open);
            double lift = (.92 - open * .78) * (1 - settle) + .12 * Math.sin(i * 1.91 + age * .65);
            Vec3 root = floor.add(d.scale(span)).add(0, Math.max(.04, lift), 0);
            Vec3 tip = root.add(d.scale(length)).add(0, length * (.19 - .44 * settle), 0);
            Vec3 spine = root.lerp(tip, .47).add(0, .09, 0);
            Vec3 vane = rightOf(d).scale(.23 * length);
            // A lifted central ridge keeps the feather readable in profile and from above.
            g.surface(root, spine.add(vane).add(0, -.06, 0), tip, spine, tint(0x414B87, a), 0);
            g.surface(root, spine, tip, spine.subtract(vane).add(0, -.06, 0), tint(0xAAC0FF, a), 0);
            g.line(root, tip, .023, tint(0xFFF2AE, a));
            Vec3 wake = floor.add(d.scale(.35 + open * .6));
            g.surfaceGradient(wake, root.add(vane), tip, root.subtract(vane),
                    tint(0x425BA5, 0), tint(0x8196FF, .48 * glow),
                    tint(0xB9D8FF, .72 * glow), tint(0x8196FF, .48 * glow), 2);
            if ((i & 1) == 0) {
                Vec3 fleck = root.add(d.scale(.21)).add(0, .26 + .43 * settle, 0);
                g.line(fleck, fleck.add(0, .11, 0), .027, tint(0xA0FFE2, glow));
            }
        }
    }

    /** A faceted green pearl suspended in a gold clasp, thrown upward and pulled to ground. */
    private static void pearlBurst(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double radius,
                                   double age, double releaseAge, double a) {
        int teal = 0x58F2C9, gold = 0xFFA430, bright = 0xFFED9C, violet = 0x9C58E7;
        if (releaseAge < 0) {
            double t = unit(age / (age - releaseAge));
            Vec3 pearl = floor.add(0, 1.05 + 1.35 * t - 2.03 * t * t, 0);
            double r = .245 + t * .085 + .05 * Math.sin(2 * Math.PI * t);
            Vec3 pole = UP.scale(.94 * r);
            for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                double angle = i * Math.PI / 4 + .17 * age;
                Vec3 edge = sweep(fwd, side, angle).scale(r);
                Vec3 next = sweep(fwd, side, angle + Math.PI / 4).scale(r);
                Vec3 rimA = pearl.add(edge), rimB = pearl.add(next);
                Vec3 capA = pearl.add(edge.scale(.72)).add(pole.scale(.72));
                Vec3 capB = pearl.add(next.scale(.72)).add(pole.scale(.72));
                g.surface(pearl.subtract(pole), rimB, rimA, rimA, tint(0x11425D, a), 0);
                g.surface(rimA, rimB, capB, capA, tint(i % 3 == 0 ? 0x298A83 : 0x18596C, a), 0);
                g.surface(capA, capB, pearl.add(pole), pearl.add(pole), tint(i == 2 ? 0xBFFFE0 : teal, a), 0);
                g.line(rimA, rimB, .029, tint(gold, a));
                // Fixed footprint with eight warning marks and a contracting fuse.
                Vec3 dir = sweep(fwd, side, i * Math.PI / 4);
                Vec3 base = floor.add(dir.scale(radius));
                Vec3 notch = base.subtract(dir.scale(.22));
                Vec3 wing = rightOf(dir).scale(.19);
                g.line(base.subtract(wing), notch, .031, tint(violet, a));
                g.line(notch, base.add(wing), .031, tint(bright, a));
                Vec3 ember = floor.add(dir.scale(radius * (1 - t)));
                g.line(ember, ember.add(dir.scale(.28 * t)), .028, tint(teal, a * .89));
            }
            for (int i = 0; i < 3; i++) {
                Vec3 d = sweep(fwd, side, age * .37 + i * 2 * Math.PI / 3);
                goldCoin(g, pearl.add(d.scale(.67 - t * .24)), .134, age * .48 + i, a);
            }
            return;
        }
        double t = unit(releaseAge / 10), open = easeOut(releaseAge / 4.3);
        double flash = a * (1 - ease(releaseAge / 4.5));
        crystal(g, floor.add(0, .31, 0), .47 + .23 * open, .68 - .42 * open, teal, flash, 2);
        for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
            Vec3 d = sweep(fwd, side, i * Math.PI / 6 + .26 * t);
            double reach = (radius - .17) * (.44 + .56 * open) * (1 - .085 * (i % 3));
            Vec3 fragment = floor.add(d.scale(reach)).add(0, .10 + (.61 + .21 * (i % 2)) * 4 * t * (1 - t), 0);
            Vec3 tail = fragment.subtract(d.scale(.68 * (1 - t))).add(0, .17 * t, 0);
            g.line(tail, fragment, .054, tint(i % 2 == 0 ? violet : gold, a * .72));
            if (i % 2 == 0) {
                goldCoin(g, fragment, .148, i + age * .60, a);
            } else {
                Vec3 flank = rightOf(d).scale(.13);
                Vec3 tip = fragment.add(0, .26 * (1 - t), 0);
                g.surface(fragment.add(flank), tip, fragment.subtract(flank), tail, tint(0x216D7B, a), 0);
                g.line(tip, fragment.add(flank), .026, tint(teal, a));
            }
        }
    }

    /** Armor flakes roll away from a low axe cut. The metal and its fissures outlast the flash. */
    private static void splinterArmor(GpuSkillFx.Geometry g, Vec3 floor, Vec3 fwd, Vec3 side, double radius,
                                      double age, double a) {
        double open = easeOut(age / 3.9), t = unit(age / 11);
        double glint = a * (1 - ease((age - 2) / 6));
        Vec3 pivot = floor.add(0, .69 - .34 * open, 0);
        slashRibbon(g, pivot, fwd, side, (radius - .12) * (.61 + .39 * open), .36,
                -.55 - open * 1.47, 1.63, -.23, 0xCE461C, 0xFFE098, glint, 16);
        for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
            Vec3 d = sweep(fwd, side, i * Math.PI / 4 + .21);
            Vec3 tangent = rightOf(d);
            Vec3 root = floor.add(d.scale(.36));
            Vec3 split = floor.add(d.scale(.55 + .51 * open)).add(tangent.scale(.18));
            Vec3 edge = floor.add(d.scale(radius - .04));
            g.line(root, split, .061 * (1 - t), tint(0xF7671E, glint));
            g.line(split, edge, .039 * (1 - t), tint(0xFFC764, glint));
            double spin = i * .77 + t * 4.2;
            Vec3 normal = UP.scale(Math.cos(spin)).add(d.scale(Math.sin(spin)));
            Vec3 face = d.scale(Math.cos(spin)).subtract(UP.scale(Math.sin(spin)));
            Vec3 chip = floor.add(d.scale((radius - .22) * (.35 + .65 * open) * (1 - .13 * (i % 3))))
                    .add(0, .17 + (.65 + .29 * (i % 2)) * 4 * t * (1 - t), 0);
            fistBox(g, chip, face, tangent, normal, .13, .14, .045, 0x302C39, 0x70636B, 0xC9986D, a);
            Vec3 ridge = chip.add(normal.scale(.056));
            g.line(ridge.subtract(tangent.scale(.135)), ridge.add(tangent.scale(.135)), .024, tint(0xFFE498, a));
            g.line(chip, chip.add(d.scale(-.3)).add(0, .19, 0), .038, tint(0xFF7727, glint));
        }
    }

    private static void feather(GpuSkillFx.Geometry g, Vec3 root, Vec3 dir, double length, double a) {
        Vec3 tip = root.add(dir.scale(length)).add(0, .24 * length, 0);
        Vec3 edge = root.lerp(tip, .38), spread = rightOf(dir).scale(.20 * length);
        g.surface(root, edge.add(spread), tip, edge, tint(0x566AAF, a), 0);
        g.surface(root, edge, tip, edge.subtract(spread), tint(0xBDD7FF, a), 0);
        g.line(root, tip, .027, tint(0xFFF2AE, a));
    }

    static boolean attached(GpuSkillFx.Geometry g, String kind, Entity actor, double age, double progress,
                            double a, float partial) {
        // Attached status accents retire on the corresponding server status event.
        switch (kind) {
            case "status:piglin_trade_060" -> {
                Vec3 chest = actor.getPosition(partial).add(0, .93, 0);
                int left = Math.clamp((int)Math.ceil((1 - progress) * 4), 1, 4);
                for (int i = 0; i < left; i++) {
                    double angle = i * Math.PI / 2 + age * .095;
                    Vec3 coin = chest.add(Math.cos(angle) * .70, .09 * Math.sin(angle * 2), Math.sin(angle) * .70);
                    goldCoin(g, coin, .103, angle + .4, a);
                }
            }
            case "status:piglin_brute_fury" -> {
                // Steady golden-crimson battle aura around feet and weapon hand (no flickering shoulder spikes!).
                Vec3 feet = actor.getPosition(partial);
                double pulse = .82 + .18 * Math.sin(age * .16);
                shockRing(g, feet.add(0, .08, 0), .84, .085, 0xFFD565, 0xD3531B, a * .72 * pulse, 22);
                Vec3 hand = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial);
                if (hand != null) {
                    Vec3 hilt = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                            actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_BASE, partial);
                    if (hilt != null) g.line(hilt, hand, .052, tint(0xFFD565, a * .78 * pulse));
                }
            }
            case "status:skeleton_horse_rider_slow_immunity_v8" -> {
                Vec3 forward = flatDir(actor.getViewVector(partial)), side = rightOf(forward);
                for (int sign : new int[]{-1, 1}) {
                    double beat = (.14 * age + (sign < 0 ? .5 : 0)) % 1;
                    Vec3 hoof = actor.getPosition(partial).add(side.scale(sign * .43)).add(0, .19 + .09 * beat, 0);
                    Vec3 tip = hoof.subtract(forward.scale(.71 + .51 * beat));
                    g.line(hoof, tip, .039, tint(0x889EFF, a));
                    feather(g, tip, forward.scale(-1), .38, a * (1 - beat));
                }
            }
            default -> { return false; }
        }
        return true;
    }

    private static void chargeContact(GpuSkillFx.Geometry g, Vec3 at, Vec3 fwd, Vec3 side,
                                      boolean pincer, double age, double a) {
        double contraction = easeOut(age / 3.4);
        if (!pincer) {
            // A single hit slows. Drag a pair of low hoof grooves behind the victim.
            for (int sign : new int[]{-1, 1}) {
                Vec3 p = at.add(side.scale(sign * .26)).subtract(fwd.scale(.18 + contraction * .31));
                g.line(p, p.add(fwd.scale(.36)), .045, tint(0xBF884F, a));
                crystal(g, p, .105, .07, 0x90877F, a, 0);
            }
            return;
        }
        // Only the authoritative two-beast hit can close the iron jaws and split the armor plates.
        for (int sign : new int[]{-1, 1}) {
            Vec3 inward = side.scale(-sign);
            Vec3 heel = at.add(side.scale(sign * (1.34 - .65 * contraction))).add(0, .43, 0);
            Vec3 tip = heel.add(inward.scale(.57)).add(0, .38, 0);
            fistBox(g, heel, inward, fwd, UP, .23, .17, .15, 0x352F31, 0x87858A, 0xD4B482, a);
            spear(g, heel, tip, 1.15, 0x514340, 0x8D755A, 0xFFA343, 0xFFF1BD, a);
            Vec3 chip = at.add(fwd.scale(sign * .68 * contraction)).add(0, .85 + .34 * Math.sin(contraction * Math.PI), 0);
            fistBox(g, chip, fwd, side, UP, .12, .085, .1, 0x4A4440, 0x7A7877, 0xCEB795, a);
        }
        if (age > 1) crystal(g, at.add(0, .76, 0), .23, .48, 0xFFD56D, a * (1 - unit((age - 1) / 5)), 2);
    }

    private static void confirmedShot(GpuSkillFx.Geometry g, Entity actor, Vec3 hit, boolean bone,
                                      double age, double a, float partial) {
        // A visible impact does not grant vision of its shooter. Use only a visible rig.
        if (actor == null || age >= 3.5) return;
        Vec3 source = RigSocketRegistry.position(actor.getId(),
                bone ? RigSocketRegistry.LEFT_HAND : RigSocketRegistry.WEAPON_TIP, partial);
        if (source == null) source = actor.getPosition(partial).add(0, 1.17, 0);
        if (!CombatVisibility.region(Minecraft.getInstance(), source) || source.distanceToSqr(hit) > 13 * 13) return;
        Vec3 dir = hit.subtract(source).normalize();
        double fade = a * (1 - unit(age / 3.5));
        Vec3 start = source.lerp(hit, .75 * easeOut(age / 3.5));
        g.line(start, hit, bone ? .055 : .041, tint(bone ? 0x75DCC2 : 0xFFA621, fade));
        g.line(start.lerp(hit, .34), hit, .018, tint(0xFFFAE6, fade));
        if (bone) spear(g, hit.subtract(dir.scale(.85)), hit, .78, 0x756550, 0xD8CEAD, 0xDAF6E3, 0xF4FFF5, fade);
        else gildedBolt3D(g, hit.subtract(dir.scale(.18)), dir, false, age, fade);
    }

    private static void drawImpact(GpuSkillFx.Geometry g, String hero, String skill, Vec3 at, Vec3 fwd, Vec3 side,
                                   Entity actor, double age, double a, int flags, float partial) {
        double t = easeOut(age / 5.0);
        switch (hero) {
            case "ravager" -> {
                boolean terminal = (flags & Wire.CUE_TERMINAL) != 0;
                if (skill.equals("watch")) {
                    chargeContact(g, at, fwd, side, terminal, age, a);
                } else if (skill.equals("repair") && terminal) {
                    for (int i = -1; i <= 1; i++) {
                        Vec3 slab = at.add(side.scale(i * .36));
                        stoneSlab(g, slab, fwd, side, .4, (.92 - .27 * Math.abs(i)) * t, .24, 0x6D5E50, 0xFFD074, a);
                    }
                } else {
                    crystal(g, at, .18, .27, 0xF7B771, a * .8, 2);
                }
            }
            case "silverfish" -> {
                if (skill.equals("gnaw") && (flags & Wire.CUE_EMPOWERED) != 0) {
                    SilverfishVisuals.rupture(g, at, fwd, side, age, a);
                } else if (skill.equals("sidetrack") && (flags & Wire.CUE_EMPOWERED) != 0) {
                    if (actor != null) {
                        Vec3 center = actor.getPosition(partial).add(0, .81, 0);
                        for (int i = 0; i < 6; i++) {
                            Vec3 d = sweep(fwd, side, i * Math.PI / 3);
                            Vec3 p = center.add(d.scale(1.18 - .68 * t));
                            g.line(p, p.add(d.scale(.31)), .05, tint(0xC3F7FF, a * (1 - t)));
                        }
                    }
                } else if (skill.equals("fault")) {
                    for (int sign : new int[]{-1, 1}) {
                        Vec3 foot = at.add(side.scale(sign * (.76 - .39 * t))).add(0, -.57, 0);
                        stoneSlab(g, foot, side.scale(-sign), fwd, .55, .57 * t, .34, 0x525564, 0x8BE8FF, a);
                        g.line(foot, foot.add(fwd.scale(.18)).add(0, .58, 0), .033, tint(0xB19AFF, a));
                    }
                } else {
                    for (int i = 0; i < 3; i++) {
                        Vec3 d = sweep(fwd, side, i * Math.PI * 2 / 3 + t);
                        Vec3 p = at.add(d.scale(.26 + t * .25)).add(0, -.54 * t, 0);
                        g.line(p, p.add(0, .4, 0), .033, tint(0xB9A2FE, a));
                        crystal(g, p, .077, .112, 0x60C1EF, a, 0);
                    }
                }
            }
            case "piglin" -> {
                if (skill.equals("payout")) {
                    confirmedShot(g, actor, at, false, age, a, partial);
                    goldCoin(g, at.add(side.scale(t * .31)).add(0, .54 * t, 0), .112, age * .78, a);
                } else if (skill.equals("warrant")) {
                    targetBullseye(g, at, age, 0xEDA83C, 0xFFF3AE, a);
                    goldCoin(g, at.add(0, .54 + .33 * t, 0), .23, age * .38, a);
                } else {
                    crystal(g, at, .15, .23, skill.equals("bargain_bolt") ? 0xF05239 : 0xEDBE51, a, 2);
                }
            }
            case "phantom" -> {
                for (int i = -1; i <= 1; i++) {
                    Vec3 out = sweep(fwd.scale(-1), side, i * .98);
                    feather(g, at.add(out.scale(.52 * t)).add(0, .39 * t, 0), out, .35, a);
                }
            }
            case "piglin_brute" -> {
                for (int s : new int[]{-1, 1}) {
                    Vec3 plate = at.add(side.scale(s * .52 * t)).add(0, .21 * Math.sin(t * Math.PI), 0);
                    fistBox(g, plate, fwd, side, UP, .08, .09, .14, 0x241D20, 0xC07029, 0xFED585, a);
                    g.line(at, plate, .034, tint(0xFF6C26, a * .78));
                }
            }
            case "pillager" -> {
                // Organic irregular blackpowder gunshot smoke puffs & uneven hot-cinder streaks (ZERO symmetrical 3-crystal fan!)
                for (int i = 0; i < 4 && g.quads.size() + 18 < g.limit; i++) {
                    double ang = i * 2.39996 + 0.55;
                    double reach = (0.22 + 0.38 * t) * (0.72 + 0.18 * ((i * 3) % 4));
                    Vec3 puffDir = sweep(fwd.scale(-1), side, Math.sin(ang) * 1.15);
                    Vec3 puffPos = at.add(puffDir.scale(reach)).add(0, (0.10 + 0.24 * t) * (0.75 + 0.25 * (i % 2)), 0);
                    double pr = (0.12 + 0.04 * (i % 3)) * (1.15 - 0.35 * t);
                    roundSmokePuff3D(g, puffPos, pr, pr * 0.72, i == 0 ? 0x6E2A14 : 0x1E222A,
                            i == 0 ? 0xFFB04C : 0x485060, a * (0.74 - 0.35 * t));
                    if (i < 3) {
                        Vec3 sparkEnd = puffPos.add(puffDir.scale(0.18 + 0.11 * i)).add(0, 0.09 - 0.07 * i, 0);
                        g.line(at, sparkEnd, 0.024 * (1.0 - 0.4 * t), tint(i == 0 ? 0xFFE69A : 0xFF7828, a * (1.0 - 0.45 * t)));
                    }
                }
            }
            case "skeleton", "skeleton_horse_rider" -> {
                if (skill.equals("skeleton_counter_v9")) confirmedShot(g, actor, at, true, age, a, partial);
                for (int i = -1; i <= 1; i++) {
                    Vec3 d = sweep(fwd, side, i * 1.33);
                    Vec3 fragment = at.add(d.scale(.22 + .28 * t)).add(0, t * .27, 0);
                    fistBox(g, fragment, d, rightOf(d), UP, .104, .034, .035, 0x776652, 0xE6DEBD, 0xF0F1DF, a);
                    g.line(fragment, fragment.subtract(d.scale(.24)), .021, tint(0xACFFE9, a));
                }
            }
        }
    }
}
