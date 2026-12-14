package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Close-up material details. Submit after all silhouettes, live projectiles and range warnings. */
final class HeroMotionFx {
    private static final int DETAIL_BUDGET = 1024;
    private static final int PER_CAST_BUDGET = 104;

    private HeroMotionFx() {}

    static boolean hasRigAccent(String hero) {
        return switch (hero) {
            case "stray", "spider", "wither_skeleton", "skeleton", "zombie", "drowned",
                 "zombified_piglin", "enderman", "pillager" -> true;
            default -> false;
        };
    }

    /** Positions are world-space samples. Age is relative to this stage in 50 ms units. */
    record Frame(String hero, String skill, String stage, JsonObject area, Vec3 at, Vec3 heading,
                 Entity actor, double age, double progress, double alpha, float partial, int serial, int flags) {
        Vec3 socket(String name) {
            return actor == null ? null : RigSocketRegistry.position(actor.getId(), name, partial);
        }
    }

    static void submit(GpuSkillFx.Geometry g, String hero, String skill, String stage, JsonObject area,
                       Vec3 at, Vec3 heading, Entity actor, double age, double progress, double alpha,
                       float partial, int serial, int flags) {
        if (alpha < .025 || at.distanceToSqr(g.eye) > 40 * 40 || g.details.size() >= 128
                || BeeStingVisuals.matches(hero, skill) || skill.equals("anger_hit")) return;
        if (hasRigAccent(hero) && !(stage.equals("windup") || stage.equals("cast")
                || stage.equals("projectile") && (hero.equals("stray") || hero.equals("enderman")))) return;
        g.details.add(new Frame(hero, skill, stage, area, at, heading, actor, Math.max(0, age),
                unit(progress), unit(alpha), partial, serial, flags));
    }

    static void drawDetails(GpuSkillFx.Geometry g) {
        if (g.details.isEmpty()) return;
        int previousLimit = g.limit;
        int budget = Math.min(previousLimit, g.quads.size() + DETAIL_BUDGET);
        g.details.sort(Comparator.comparingDouble(frame -> frame.at.distanceToSqr(g.eye)));
        for (Frame f : g.details) {
            if (g.quads.size() + 8 >= budget) break;
            g.limit = Math.min(budget, g.quads.size() + PER_CAST_BUDGET);
            // This pass is distance-sorted independently of the original scene submission.
            SkinEffects.source(f.stage.equals("warning") || f.stage.equals("windup") ? null : f.actor);
            switch (f.hero) {
                case "piglin", "piglin_brute", "iron_golem", "mutant_zombie", "warden", "ravager",
                     "skeleton_horse_rider", "spider_jockey", "cave_spider", "silverfish", "panda",
                     "killer_rabbit" -> BeastHeroVisuals.draw(g, f);
                case "ender_dragon", "wither", "phantom", "blaze", "ghast", "bee", "slime", "magma_cube",
                     "creeper", "charged_creeper", "guardian", "elder_guardian" -> MagicHeroVisuals.draw(g, f);
                default -> drawRigAccents(g, f);
            }
            if (SkinEffects.active() && f.stage.equals("projectile"))
                SkinEffects.wake(g, f.at, f.heading, f.age, GpuSkillFx.palette(f.hero), f.alpha);
        }
        SkinEffects.clear();
        g.limit = previousLimit;
    }

    /** Follow the hand while gathering power. After release the projectiles own their transforms. */
    private static void drawRigAccents(GpuSkillFx.Geometry g, Frame f) {
        boolean gathering = f.stage.equals("windup");
        boolean release = f.stage.equals("cast");
        if (!gathering && !release && !f.stage.equals("projectile")) return;
        double strength = f.alpha * (gathering ? .12 + .88 * ease(f.progress) : 1 - ease(f.age / 6));
        Vec3 forward = flatDir(f.heading);
        Vec3 side = rightOf(forward);
        if (f.stage.equals("projectile")) {
            // Existing projectiles already carry a full wake. Ice and void need only a broken edge.
            if (f.hero.equals("stray") && f.skill.equals("fletch")) {
                frostBarbs(g, f.at, forward, side, .84, f.alpha);
            } else if (f.hero.equals("enderman") && f.skill.equals("hurl")) {
                voidSplinters(g, f.at, forward, side, f.age, f.alpha);
            }
            return;
        }
        if (f.actor == null || strength < .03) return;
        Vec3 hand = f.socket(switch (f.hero) {
            case "skeleton", "stray", "zombified_piglin" -> RigSocketRegistry.LEFT_HAND;
            case "spider" -> f.skill.equals("spool") || f.skill.equals("snare")
                    ? RigSocketRegistry.SPINNERET : RigSocketRegistry.MOUTH;
            default -> RigSocketRegistry.RIGHT_HAND;
        });
        if (hand == null) return;
        switch (f.hero) {
            case "skeleton", "stray" -> {
                // Two nocks converge as the string is drawn, then slide past the bow at release.
                boolean frozen = f.hero.equals("stray");
                Vec3 nock = hand.add(forward.scale(gathering ? -.18 * f.progress : .34 * easeOut(f.age / 4)));
                if (frozen) frostBarbs(g, nock, forward, side, gathering ? f.progress : 1, strength);
                else {
                    double open = gathering ? .24 - .15 * ease(f.progress) : .08 + .16 * easeOut(f.age / 4);
                    for (int sign = -1; sign <= 1; sign += 2) {
                        Vec3 edge = nock.add(side.scale(open * sign)).add(0, .09 * sign, 0);
                        Vec3 taper = edge.subtract(forward.scale(.25)).add(0, .06 * sign, 0);
                        g.surfaceGradient(nock, edge, taper, nock.subtract(forward.scale(.14)),
                                tint(0xE9E2CA, strength), tint(0xF4F1DE, strength), tint(0x8C917E, strength),
                                tint(0xC8C1A9, strength), 0);
                        g.line(edge, nock.add(forward.scale(.12)), .012, tint(0xA8E5CF, strength));
                    }
                }
            }
            case "spider" -> {
                boolean silk = f.skill.equals("spool") || f.skill.equals("snare");
                Vec3 root = hand;
                Vec3 dir = silk ? forward.scale(-1) : forward;
                double reach = .08 + .28 * (gathering ? ease(f.progress) : 1);
                for (int i = -1; i <= 1; i++) {
                    Vec3 bead = root.add(dir.scale(reach)).add(side.scale(i * .14)).add(0, -.06, 0);
                    g.line(root, bead, .013, tint(0xF5DDE3, strength * .78));
                    crystal(g, bead, .027, .06, 0xC82D42, strength, 2);
                }
            }
            case "wither_skeleton" -> {
                Vec3 tip = f.socket(RigSocketRegistry.WEAPON_TIP);
                if (tip == null) return;
                for (int i = 0; i < 3; i++) {
                    double u = (f.age * .13 + i * .27) % 1;
                    Vec3 coal = hand.lerp(tip, .22 + .74 * u).add(side.scale(.055 * (i - 1)));
                    g.line(coal, coal.add(0, .15 * u, 0), .026, tint(0xFF7723, strength * (1 - u)));
                    crystal(g, coal, .029, .041, 0xFFE8AD, strength, 2);
                }
            }
            case "zombified_piglin" -> {
                Vec3 wrist = hand;
                double sag = gathering ? .17 * (1 - ease(f.progress)) : .13 * ease(f.age / 5);
                Vec3 seam = wrist.add(forward.scale(.36)).add(0, -.08, 0);
                chainLinkLine(g, wrist, seam, 3, .042, 0x8E551E, 0xFFD276, strength);
                g.line(seam, seam.add(0, -.08 - sag, 0), .015, tint(0xF08D48, strength));
            }
            case "zombie" -> {
                int hue = f.skill.equals("rend") || f.skill.equals("carrion") ? 0xCC2937 : 0xA0D448;
                for (int i = 0; i < 3; i++) {
                    double fall = (f.age * .12 + i / 3.0) % 1;
                    Vec3 claw = hand.add(side.scale((i - 1) * .073)).add(forward.scale(.12));
                    Vec3 drip = claw.add(0, -.06 - fall * fall * .31, 0);
                    g.line(claw, claw.add(0, -.08, 0), .012, tint(hue, strength * .7));
                    crystal(g, drip, .026, .059, hue, strength * (1 - fall), 2);
                }
            }
            case "drowned" -> {
                Vec3 tip = f.socket(RigSocketRegistry.WEAPON_TIP);
                if (tip == null) return;
                if (f.skill.equals("surge")) {
                    bolt(g, hand, tip, 6, .08, .025, 0x6BACDD, 0xD2FDFF, strength, f.age);
                } else {
                    for (int i = -1; i <= 1; i++) {
                        Vec3 tine = tip.add(side.scale(i * .105));
                        Vec3 drop = tine.add(0, -.34 * ((f.age * .12 + (i + 1) * .33) % 1), 0);
                        g.line(tine, drop, .012, tint(0x69C6C3, strength * .65));
                        crystal(g, drop, .03, .054, 0xB0F7EC, strength, 2);
                    }
                }
            }
            case "pillager" -> {
                if (!release || f.skill.equals("smokescreen") || f.skill.equals("quick_slide")) return;
                double t = unit(f.age / 6);
                Vec3 casing = hand.add(side.scale(.22 + .4 * t)).add(0, .14 + .28 * Math.sin(t * Math.PI) - .46 * t * t, 0);
                Vec3 tangent = sweep(forward, side, t * 4.5);
                fistBox(g, casing, tangent, rightOf(tangent), UP, .079, .038, .033, 0x6A341F, 0xC08244, 0xF2CD82, strength);
                g.line(casing, casing.add(0, .08, 0), .014, tint(0xF8BE6B, strength * .82));
            }
            case "enderman" -> voidSplinters(g, hand, forward, side, f.age, strength);
        }
    }

    private static void frostBarbs(GpuSkillFx.Geometry g, Vec3 at, Vec3 forward, Vec3 side, double t, double alpha) {
        double span = .07 + .16 * ease(t);
        for (int i = -1; i <= 1; i += 2) {
            Vec3 base = at.add(side.scale(.035 * i));
            Vec3 edge = at.add(side.scale(i * span)).subtract(forward.scale(.19));
            Vec3 back = at.subtract(forward.scale(.28));
            g.surfaceGradient(base, edge, back, base.add(0, .054, 0),
                    tint(0xCAEDFF, alpha), tint(0xB3E1EA, alpha), tint(0x6B93AF, alpha * .25), tint(0x70B4D3, alpha), 1);
            g.line(base, edge, .012, tint(0xD3F7FA, alpha));
        }
    }

    private static void voidSplinters(GpuSkillFx.Geometry g, Vec3 at, Vec3 forward, Vec3 side, double age, double alpha) {
        for (int i = 0; i < 4; i++) {
            double u = (age * .11 + i * .25) % 1;
            Vec3 radial = sweep(forward, side, i * 1.57 + age * .14);
            Vec3 chip = at.add(radial.scale(.16 + .21 * u)).add(0, .45 * u - .21, 0);
            double opacity = alpha * Math.sin(u * Math.PI);
            fistBox(g, chip, radial, rightOf(radial), UP, .052, .037, .058,
                    0x241535, 0x663880, 0xB778C9, opacity);
            g.line(chip, chip.add(0, .12, 0), .013, tint(0xDF93F6, opacity));
        }
    }
}
