package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.vfx.presets.AuthoredVfx;
import dev.mobarena.fullmod.visual.ExpansionVisualsA.Shot;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** Bee-R-caliber world-scale procedural 3D VFX for Roster Page 1 (Bee Q/W/E through Ender Dragon). */
public final class Page1HeroVisuals {
    private record VictimFx(int victimId, int casterId, String hero, String skill, long startNanos, long endNanos) {}
    private static final java.util.Map<String, VictimFx> VICTIM_FX = new java.util.concurrent.ConcurrentHashMap<>();

    private Page1HeroVisuals() {}

    private static final int COAL = 0x33261E, COPPER = 0xBA4819, FIRE = 0xFF8720, GOLD = 0xFFE594;
    private static final int BLUE = 0x219EFF, ICE = 0xD8FAFF, STORM = 0x213C72;
    private static final int OBSIDIAN = 0x180F29, AMETHYST = 0x732DC4, ACID = 0xD946FF, PEARL = 0xFFD8FE;

    /** The event owner is already visibility-checked. Follow only the supplied
     * points and server-confirmed displacements, never search for nearby actors. */
    static void signature(Shot s, String id, Vec3 data) {
        if (s.full() || s.a <= 0 || s.t >= 1) return;
        switch (id) {
            case "tnt_throw" -> {
                Vec3 p = s.at.add(data.scale(s.t)).add(0, 3.2 * s.t * (1 - s.t), 0);
                powderPack(s.g, p, s.dir(s.t * Math.TAU), s.age, 0, s.a, false);
                s.g.line(p, p.subtract(data.scale(Math.min(.14, s.t))), .045, tint(GOLD, s.a * .81));
            }
            case "tnt_ground", "tnt_stuck", "pressure", "mega", "martyr" -> countdown(s, id, data.y > .5);
            case "blast" -> blast(s, (int) Math.round(data.y));
            case "arc" -> {
                Vec3 end = s.at.add(data);
                bolt(s.g, s.at, end, 7, .26, .10, BLUE, ICE, s.a, s.age);
                bolt(s.g, s.at, end, 6, .37, .032, ICE, ICE, s.a * .69, 1.3 * s.age + 2);
                Vec3 orb = s.at.lerp(end, s.rise(3));
                crystal(s.g, orb, .23, .25, ICE, s.a, 2);
                s.g.ring(orb, s.f, .34, .044, tint(BLUE, s.a), 12);
            }
            case "ion", "storm" -> storm(s, id.equals("storm"));
            case "thunder" -> thunder(s, (int) Math.round(data.y));
            case "dragon_orb" -> dragonOrb(s, data);
            case "dragon_pool" -> acidPool(s, data.y > .5);
            case "dragon_crystal" -> endCrystal(s);
            case "dragon_beam" -> {
                Vec3 end = s.at.add(data);
                s.g.line(s.at, end, .11, tint(AMETHYST, s.a * .68));
                s.g.line(s.at, end, .033, tint(PEARL, s.a));
                for (int i = 0; i < 3; i++) {
                    Vec3 shard = s.at.lerp(end, (s.t + i / 3d) % 1);
                    crystal(s.g, shard, .105, .147, ACID, s.a, 2);
                }
            }
            case "dragon_shatter" -> {
                // Destroying a crystal by standing on it produces debris only.
                if (data.x > 0) shockRing(s.g, s.floor, s.r * s.rise(4), .19, PEARL, ACID, s.a, 24);
                s.chips(s.at.add(0, .63, 0), 13, data.x > 0 ? s.r : .93, AMETHYST, PEARL);
            }
            case "dragon_shift" -> shift(s, data.y > .5);
        }
    }

    private static void powderPack(GpuSkillFx.Geometry g, Vec3 p, Vec3 dir, double age, double phase,
                                   double alpha, boolean hot) {
        Vec3 side = rightOf(dir);
        int casing = hot ? 0xFF490D : 0xC73317;
        for (int j = -1; j <= 1; j++) {
            Vec3 cartridge = p.add(side.scale(.145 * j));
            fistBox(g, cartridge, dir, side, UP, .125, .065, .225, COAL, casing, FIRE, alpha);
        }
        for (int sign = -1; sign <= 1; sign += 2)
            fistBox(g, p.add(0, .124 * sign, 0), dir, side, UP, .133, .226, .026, COAL, 0x4A3123, COPPER, alpha);
        Vec3 wick = p.add(0, .22, 0);
        Vec3 spark = wick.add(side.scale(.15 * (1 - phase))).add(0, .08 + .31 * (1 - phase), 0);
        g.line(wick, spark, .028, tint(COAL, alpha));
        crystal(g, spark, .066 + .03 * Math.cos(age * 2), .097, GOLD, alpha, 2);
        g.line(spark, spark.add(dir.scale(.1)).add(0, .12, 0), .024, tint(FIRE, alpha));
    }

    private static void countdown(Shot s, String id, boolean hot) {
        boolean sticky = id.equals("tnt_stuck"), planted = id.equals("tnt_ground");
        boolean pressure = id.equals("pressure");
        int hue = pressure ? 0x7CFDB1 : hot || id.equals("martyr") ? 0xFF4026 : FIRE;
        // The server starts the fuse with the six-tick toss. Keep the marker,
        // but don't draw a second physical pack at the destination mid-flight.
        if ((sticky || planted) && s.age < 6) {
            s.g.ring(s.floor, UP, s.r, .024, tint(hue, s.a * .32), 24);
            return;
        }
        // A stable blast boundary and a shrinking gap in its second, lit fuse.
        s.g.ring(s.floor, UP, s.r, .031, tint(hue, .63 * s.a), 32);
        if (s.t > .005) {
            Vec3 mid = s.dir(Math.PI * s.t);
            shockArc(s.g, s.floor.add(0, .023, 0), mid, rightOf(mid), s.r - .07, Math.PI * s.t,
                    .104, GOLD, hue, s.a, 24);
        }
        if (sticky || planted) {
            Vec3 center = planted ? s.floor.add(0, .24, 0) : s.point(.42, .18, 1.09);
            powderPack(s.g, center, s.f, s.age, s.t, s.a, hot);
            if (planted) {
                // Short notches show the proximity trigger, inside the blast radius.
                for (int i = 0; i < 12 && !s.full(); i++) {
                    Vec3 dir = s.dir(i * Math.PI / 6);
                    Vec3 mark = s.floor.add(dir.scale(1.65));
                    Vec3 dash = rightOf(dir).scale(.15);
                    s.g.line(mark.subtract(dash), mark.add(dash), .04, tint(GOLD, s.a * .81));
                }
            }
        } else {
            double expand = .74 + .31 * s.t;
            for (int i = 0; i < 4 && !s.full(); i++) {
                Vec3 axis = s.dir(i * Math.PI / 2 + .18 * s.age);
                Vec3 base = s.floor.add(axis.scale(expand)).add(0, .66, 0);
                Vec3 wick = base.add(0, .65, 0);
                s.spine(base, wick, .115, .074, COAL, pressure ? 0x20776D : COPPER, hue, s.a);
                crystal(s.g, wick, .087, .12 + .073 * Math.cos(i + s.age), GOLD, s.a, 2);
            }
            if (id.equals("mega")) s.g.ring(s.floor, UP, 2.5, .045, tint(hue, .73 * s.a), 24);
        }
    }

    private static void blast(Shot s, int type) {
        boolean mushroom = type == 4 || type == 5;
        int rim = type == 3 ? 0x8EFFBD : type == 5 ? 0xFF4026 : FIRE;
        double expansion = .24 + .76 * s.rise(mushroom ? 5 : 3);
        shockRing(s.g, s.floor, s.r * expansion, .18, GOLD, rim, s.a, 26);
        if (type == 4) shockRing(s.g, s.floor, 2.5 * expansion, .24, GOLD, FIRE, s.a, 18);
        Vec3 root = s.floor.add(0, .23, 0);
        int count = mushroom ? 12 : 8;
        for (int i = 0; i < count && !s.full(); i++) {
            Vec3 axis = s.dir(i * Math.TAU / count);
            double height = switch (type) {
                case 1 -> 1.65;
                case 2 -> .32;
                default -> .52 + (i % 3) * .22;
            };
            Vec3 tip = s.floor.add(axis.scale(.97 * s.r * expansion))
                    .add(0, .12 + Math.sin(s.t * Math.PI) * height, 0);
            s.leaf(root, tip, rightOf(axis), .28, COPPER, rim, GOLD, s.a * (1 - s.t));
            if (i % 2 == 0) {
                Vec3 smoke = tip.subtract(axis.scale(.34));
                roundSmokePuff3D(s.g, smoke, .19 + .29 * s.t, .16 + .30 * s.t, 0x342622, 0x5E463B, s.a * .65);
            }
        }
        s.chips(root, 7, s.r, COAL, GOLD);
        if (!mushroom) return;

        // A narrow stem flares into the underside of the rising smoke cap.
        double lift = s.rise(9);
        Vec3 core = s.floor.add(0, .58 + 2.17 * lift + .63 * s.t, 0);
        Vec3 crown = core.add(0, .61 + .74 * lift, 0);
        int ash = tint(0x342629, s.a * .84), smoke = tint(0x725247, s.a * .69);
        int fire = tint(rim, s.a * .95), hot = tint(GOLD, s.a);
        for (int i = 0; i < 16 && !s.full(); i++) {
            Vec3 d0 = s.dir(i * Math.PI / 8), d1 = s.dir((i + 1) * Math.PI / 8);
            Vec3 a = root.add(d0.scale(.49)), b = root.add(d1.scale(.49));
            Vec3 c = core.add(d0.scale(.67)), d = core.add(d1.scale(.67));
            double cap = expansion * s.r * .56;
            Vec3 l = core.add(d0.scale(cap)).add(0, .28 * (i % 2), 0);
            Vec3 r = core.add(d1.scale(cap)).add(0, .28 * ((i + 1) % 2), 0);
            s.g.surfaceGradient(a, b, d, c, fire, fire, hot, hot, 2);
            s.g.surfaceGradient(c, d, r, l, hot, hot, fire, fire, 2);
            s.g.surfaceGradient(l, r, crown, crown, ash, ash, smoke, smoke, 3);
            s.g.line(l, r, .078, tint(rim, s.a));
        }
    }

    private static void storm(Shot s, boolean ult) {
        double pull = s.rise(6);
        if (ult || pull < 1) s.g.ring(s.floor, UP, s.r, .055, tint(ICE, s.a * .73), 32);
        if (pull < 1) {
            for (int i = 0; i < 8 && !s.full(); i++) {
                Vec3 dir = s.dir(i * Math.PI / 4);
                Vec3 tip = s.floor.add(dir.scale(s.r * (1 - .86 * pull))).add(0, .21, 0);
                Vec3 tail = tip.add(dir.scale(.39 * pull * s.r));
                s.leaf(tail, tip, rightOf(dir), .18, STORM, BLUE, ICE, s.a);
            }
        }
        if (ult) {
            double charge = (s.age % 13) / 13;
            Vec3 core = s.floor.add(0, 3.33, 0);
            for (int i = 0; i < 6 && !s.full(); i++) {
                Vec3 dir = s.dir(i * Math.PI / 3 + .048 * s.age);
                Vec3 cloud = core.add(dir.scale(.98)).add(0, (i % 2) * .27, 0);
                roundSmokePuff3D(s.g, cloud, .84, .44, 0x142446, STORM, .66 * s.a);
                bolt(s.g, core, cloud, 4, .16, .041, BLUE, ICE, s.a * (.42 + .58 * charge), s.age + i);
            }
        } else {
            for (int i = 0; i < 3 && !s.full(); i++) {
                Vec3 axis = s.dir(i * Math.TAU / 3 + s.age * .12);
                Vec3 plate = s.floor.add(axis.scale(.78)).add(0, 1.02, 0);
                s.spine(plate.add(0, -.4, 0), plate.add(0, .45, 0), .15, .054, STORM, BLUE, ICE, s.a);
                bolt(s.g, plate, plate.add(rightOf(axis).scale(.71)).add(0, .27, 0), 3, .14, .034, BLUE, ICE, s.a, s.age);
            }
        }
    }

    private static void thunder(Shot s, int type) {
        if (type == 3) {
            shockRing(s.g, s.floor, s.r * (.22 + .78 * s.rise(3)), .16, ICE, BLUE, s.a, 28);
        } else {
            PowderCastVisuals.lightning(s.g, s.at, s.age, s.a);
            if (type == 1 || type == 2) {
                Vec3 head = s.at.add(0, 1.84, 0);
                s.g.ring(head, UP, .46, .056, tint(GOLD, s.a), 12);
                for (int i = 0; i < 3; i++) {
                    Vec3 spark = head.add(s.dir(s.age * .31 + i * Math.TAU / 3).scale(.46));
                    crystal(s.g, spark, .08, .125, ICE, s.a, 2);
                }
            }
        }
    }

    /** Smaller than the Q fireball; the server's locked projectile supplies the live position. */
    static void dragonBasic(GpuSkillFx.Geometry geometry, Vec3 core, Vec3 heading, double age) {
        Vec3 forward = heading.normalize();
        if (forward.lengthSqr() < .001 || geometry.quads.size() >= geometry.limit) return;
        Vec3 side = rightOf(flatDir(forward));
        Vec3 up = forward.cross(side).normalize();
        crystal(geometry, core, .215, .205, ACID, .62, 2);
        for (int i = 0; i < 3; i++) {
            Vec3 d = sweep(side, up, age * .68 + i * Math.TAU / 3);
            Vec3 point = core.add(d.scale(.145));
            Vec3 tail = core.subtract(forward.scale(Math.min(.82, age * 3.4))).add(d.scale(.07));
            geometry.ribbon(point.add(up.scale(.047)), point.subtract(up.scale(.047)), tail, tail, tint(PEARL, .88));
            geometry.ribbon(point.add(side.scale(.055)), point.subtract(side.scale(.055)), tail, tail, tint(AMETHYST, .8));
        }
    }

    private static void dragonOrb(Shot s, Vec3 travel) {
        Vec3 core = s.at.add(travel.scale(s.t));
        crystal(s.g, core, .37, .38, ACID, s.a, 2);
        crystal(s.g, core, .22, .23, PEARL, s.a, 2);
        for (int i = 0; i < 5 && !s.full(); i++) {
            Vec3 d = sweep(s.side, UP, s.age * .45 + i * Math.TAU / 5);
            Vec3 front = core.add(d.scale(.33));
            Vec3 back = front.subtract(travel.scale(Math.min(s.t, .13 + .04 * (i % 2))));
            s.leaf(back, front, d, .14, OBSIDIAN, AMETHYST, PEARL, s.a);
        }
        s.g.ring(core, s.f, .44, .052, tint(ACID, .92 * s.a), 14);
    }

    private static void acidPool(Shot s, boolean altar) {
        // The orb impact is a single splash. Perched R has its own larger roar.
        if (!altar && s.age < 8) {
            shockRing(s.g, s.floor.add(0, .12, 0), s.r * (.3 + .7 * s.rise(3)),
                    .17, PEARL, ACID, s.a * (1 - ease(s.age / 8)), 20);
            s.chips(s.floor, 8, s.r, AMETHYST, ACID);
        }
        int center = tint(0x613395, .29 * s.a), edge = tint(ACID, .49 * s.a);
        for (int i = 0; i < 24 && !s.full(); i++) {
            Vec3 d = s.dir(i * Math.PI / 12), n = s.dir((i + 1) * Math.PI / 12);
            Vec3 p = s.floor.add(d.scale(s.r)), q = s.floor.add(n.scale(s.r));
            s.g.surfaceGradient(s.floor, p, q, s.floor, center, edge, edge, center, 2);
            s.g.line(p, q, .045, tint(ACID, s.a));
            if (altar && i % 3 == 0) {
                Vec3 top = p.add(0, .74 * s.rise(5), 0).subtract(d.scale(.21));
                s.spine(p.subtract(d.scale(.25)), top, .19, .02, OBSIDIAN, AMETHYST, PEARL, s.a);
            }
            if (i % 4 == 0) {
                double phase = (s.age / 12 + i * .115) % 1;
                Vec3 fizz = s.floor.add(d.scale(s.r * (.39 + .07 * (i % 7)))).add(0, .12 + .58 * phase, 0);
                crystal(s.g, fizz, .099, .123, PEARL, s.a * Math.sin(Math.PI * phase), 2);
            }
        }
    }

    private static void endCrystal(Shot s) {
        double rise = .25 + .75 * s.rise(4);
        Vec3 base = s.floor.add(0, .75 * rise, 0);
        s.spine(s.floor, base, .58, .34, OBSIDIAN, 0x453263, AMETHYST, s.a);
        Vec3 core = base.add(0, .61 + .095 * Math.sin(s.age * .17), 0);
        crystal(s.g, core, .26, .4, ACID, s.a, 2);
        crystal(s.g, core, .15, .27, PEARL, s.a, 2);
        Vec3 top = core.add(0, .59, 0), bottom = core.add(0, -.59, 0);
        for (int i = 0; i < 4 && !s.full(); i++) {
            Vec3 dir = s.dir(i * Math.PI / 2 + s.age * .113);
            Vec3 corner = core.add(dir.scale(.48));
            s.spine(bottom, corner, .041, .032, OBSIDIAN, AMETHYST, ACID, s.a);
            s.spine(corner, top, .032, .037, OBSIDIAN, ACID, PEARL, s.a);
            s.g.line(corner, core.add(rightOf(dir).scale(.48)), .027, tint(PEARL, s.a * .77));
        }
        s.g.ring(s.floor, UP, .72, .052, tint(ACID, s.a), 16);
    }

    private static void shift(Shot s, boolean takeoff) {
        double r = takeoff ? 3.3 : 3.6;
        double spread = .31 + .69 * s.rise(4);
        shockRing(s.g, s.floor, r * spread, .16, PEARL, ACID, s.a, 26);
        for (int i = 0; i < 10 && !s.full(); i++) {
            Vec3 axis = s.dir(i * Math.PI / 5);
            Vec3 tip = s.floor.add(axis.scale(r * spread * .91));
            if (takeoff) {
                Vec3 feather = tip.subtract(axis.scale(.46)).subtract(s.f.scale(.44)).add(0, 1.64 * s.rise(6), 0);
                s.leaf(tip, feather, rightOf(axis), .18, AMETHYST, ACID, PEARL, s.a);
            } else {
                s.g.line(s.floor, tip, .043, tint(ACID, s.a));
                Vec3 shard = tip.add(0, .21 + .79 * Math.sin(s.t * Math.PI), 0);
                s.spine(shard, shard.add(axis.scale(.27)).add(0, .26, 0), .16, .02,
                        OBSIDIAN, AMETHYST, ACID, s.a);
            }
        }
    }

    static void clear() {
        VICTIM_FX.clear();
    }

    /** Records confirmed on-victim skill hit/control VFX matching the Batch-1 reference sheets (Ref Fig 1-3, 2-3, 3-3, 3-4). */
    public static void onConfirmedFeedback(dev.mobarena.fullmod.FeedbackPackets.Event event, long nowNanos) {
        if (event == null || event.basic() || event.target() < 0 || event.skill() == null || event.skill().isEmpty()) return;
        if (!event.kind().equals("hit") && !event.kind().equals("control")) return;
        String hero = event.hero();
        if (AuthoredVfx.owns(hero)) return;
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
        long nowNanos = MatchClient.visualNanos(System.nanoTime());
        drawConfirmedVictimFx(g, world, client, nowNanos, ageTicks, partial);
        for (var entry : dev.mobarena.fullmod.client.HeroAppearance.all().entrySet()) {
            String hero = entry.getValue();
            if (AuthoredVfx.owns(hero)) continue;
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
                if (SkeletonVisuals.hasStatus(living.getId(), "cave_spider_fang"))
                    VenomFangVisuals.armed(g, living, ageTicks, partial, silk);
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
                DrownedTideVisuals.ready(g, living, pos, ageTicks);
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
                boolean open = SkeletonVisuals.hasStatus(living.getId(), "blaze_open");
                if (open) furnacePlates(g, pos, ageTicks, hot);
                double pulse = open ? 1.84 + .25 * Math.sin(ageTicks * .72)
                        : hot ? 1.28 + .18 * Math.sin(ageTicks * .55) : .78 + .22 * Math.sin(ageTicks * .22);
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
            case "ender_dragon" -> skill.equals("breath") || skill.equals("sweep") || skill.equals("glide")
                    || skill.equals("perch_cataclysm");
            case "blaze" -> skill.equals("cage") || skill.equals("stoke") || skill.equals("furnace") || skill.equals("salvo");
            case "cave_spider" -> skill.equals("pinch") || skill.equals("burrow") || skill.equals("sac") || skill.equals("mine");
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
        // Both effects resolve once, at the fixed region. A late cast on the moving
        // character would replay the hit or start it before the warning finishes.
        boolean fixedStrike = hero.equals("drowned") && skill.equals("surge")
                || hero.equals("elder_guardian") && skill.equals("ray");
        if (fixedStrike && phase == Wire.CUE_CAST) return;
        Vec3 fwd = SkillShapeGeometry.footprintHeading(area, flatDir(heading));
        Vec3 side = rightOf(fwd);
        String anchor = ClientRoster.string(area, "anchor", "fixed");
        double originH = (phase == Wire.CUE_IMPACT || anchor.equals("ground") || anchor.equals("lock"))
                ? 0 : ClientRoster.number(area, "originHeight", 0);
        double floorY = region != null || fixedStrike || skill.equals("perch_cataclysm") ? at.y - originH
                : (actor != null && !anchor.equals("ground") && !anchor.equals("lock") && phase != Wire.CUE_IMPACT
                        ? Math.min(at.y, actor.getPosition(partial).y) : at.y - originH);
        Vec3 floor = new Vec3(at.x, floorY + 0.06, at.z);
        double a = Math.clamp(alpha, 0, 1);

        if (hero.equals("cave_spider") && skill.equals("burrow")) {
            if (phase == Wire.CUE_IMPACT && (flags & Wire.CUE_TERMINAL) != 0)
                VenomFangVisuals.contact(g, floor, fwd, side, progress, a, (flags & Wire.CUE_EMPOWERED) != 0);
            else if (phase == Wire.CUE_CAST)
                VenomFangVisuals.drawSilk(g, floor, fwd, side, age, progress, a);
            return;
        }
        if (hero.equals("drowned") && skill.equals("shore") && phase == Wire.CUE_IMPACT
                && (flags & Wire.CUE_TERMINAL) != 0) {
            if ((flags & Wire.CUE_EMPOWERED) != 0 && actor instanceof net.minecraft.world.entity.LivingEntity recipient) {
                DrownedTideVisuals.ward(g, dev.mobarena.fullmod.client.ShieldFit.of(recipient, partial), progress, a);
            }
            return;
        }
        // Only the travelling field owns the wave. A terminal CAST reports an early stop.
        if (hero.equals("drowned") && skill.equals("riptide")
                && phase != Wire.CUE_FIELD_START && phase != Wire.CUE_IMPACT) return;
        if (hero.equals("bee") && skill.equals("wingbeat")) {
            WingMobilityVisuals.wingbeat(g, area, phase, warning, floor, fwd, side,
                    actor, age, progress, a, flags, partial);
            return;
        }
        if (hero.equals("ender_dragon") && skill.equals("sweep")) {
            WingMobilityVisuals.sweepDash(g, phase, at, fwd, side, actor, age, progress, a, flags, partial);
            return;
        }
        if (phase == Wire.CUE_IMPACT) {
            drawImpact(g, hero, skill, at, heading, floor, age, flags, a);
            return;
        }
        switch (hero) {
            case "bee" -> drawBee(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "blaze" -> drawBlaze(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "cave_spider" -> drawCaveSpider(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
            case "creeper", "charged_creeper" -> {
                boolean storm = hero.equals("charged_creeper");
                if (skill.equals("leap") && storm) {
                    // The trail is clipped to the part of the path actually travelled.
                    if (phase == Wire.CUE_FIELD_START)
                        PowderCastVisuals.draw(g, true, skill, area, phase, warning, region != null,
                                floor, fwd, side, actor, age, progress, a, flags, partial);
                } else if (warning) {
                    // The fuse, flying charge, impact and aftershocks each have a
                    // separate server event. Never detonate them at the cast origin.
                    Vec3 cap = floor.add(fwd.scale(.51)).add(0, skill.equals("leap") ? .25 : 1.24, 0);
                    if (storm) {
                        for (int sign = -1; sign <= 1; sign += 2)
                            bolt(g, cap.add(side.scale(sign * .74)), cap, 4, .15, .04, BLUE, ICE, a, age + sign);
                        crystal(g, cap, .12 + .17 * progress, .25, ICE, a, 2);
                    } else if (skill.equals("spark")) {
                        powderPack(g, cap, fwd, age, .0, a, false);
                    } else {
                        for (int i = -1; i <= 1; i++) {
                            Vec3 wick = cap.add(side.scale(.26 * i));
                            crystal(g, wick, .09, .22 + .07 * Math.sin(age + i), FIRE, a, 2);
                            g.line(wick, wick.add(0, .44, 0), .036, tint(GOLD, a));
                        }
                    }
                }
            }
            case "drowned" -> drawDrowned(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, flags, partial);
            case "elder_guardian" -> drawElderGuardian(g, skill, area, warning, floor, fwd, side, age, progress, a);
            case "ender_dragon" -> drawEnderDragon(g, skill, area, warning, floor, fwd, side, actor, age, progress, a, partial);
        }
    }

    private static void drawBee(GpuSkillFx.Geometry g, String skill, JsonObject area, boolean warning,
                                Vec3 floor, Vec3 fwd, Vec3 side, double age, double progress, double a) {
        int gold = 0xFFD447, ivory = 0xFFF8DC, mint = 0x4DFF73;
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
            // The opened shell leaves a clear central gap around the exposed heart.
            Vec3 center = pos.add(normal.scale(1.03)).add(0, .35 + .09 * Math.sin(ang * 2), 0);
            Vec3 slant = normal.add(0, .78, 0).normalize(), tangent = rightOf(normal);
            fistBox(g, center, slant, tangent, slant.cross(tangent),
                    .07, .14, .34, 0x39190D, 0x993609, 0xF87A17, .93);
            Vec3 seam = center.add(slant.scale(.079));
            g.line(seam.subtract(tangent.scale(.135)), seam.add(tangent.scale(.135)), .037,
                    tint(hot ? 0xFFF3C7 : 0xFFBA34, .98));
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
            case "pinch" -> { // Sculpted 3D Twin Curved Venomous Spider Chelicerae / Fangs snapping shut + venom droplet burst (ZERO laser poles!)
                double reach = ClientRoster.number(area, "length", 3.4);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 75) * 0.5);
                Vec3 jawOrigin = (actor != null ? actor.getPosition(partial) : floor).add(0, 0.52, 0).add(fwd.scale(0.18));
                double snap = warning ? (0.18 * unit(progress)) : Math.clamp(0.22 + age / 2.6, 0.0, 1.0);
                double openAngle = half * (1.12 - 0.96 * easeOut(snap));
                Vec3 biteTip = jawOrigin.add(fwd.scale(reach * (0.62 + 0.30 * easeOut(snap)))).add(0, -0.06, 0);
                // Sculpted 4-segment curved 3D chitinous venomous spider fangs clamping inward from left & right mandibles!
                for (int s : new int[]{-1, 1}) {
                    Vec3 root = jawOrigin.add(side.scale(s * (0.38 + 0.24 * (1.0 - snap)))).add(0, 0.14, 0);
                    Vec3 mid1 = jawOrigin.add(sweep(fwd, side, s * openAngle * 1.15).scale(reach * 0.38))
                            .add(side.scale(s * 0.26)).add(0, 0.18, 0);
                    Vec3 mid2 = jawOrigin.add(sweep(fwd, side, s * openAngle * 0.62).scale(reach * 0.68))
                            .add(side.scale(s * 0.12)).add(0, 0.06, 0);
                    Vec3 tip = biteTip.add(side.scale(-s * 0.14 * Math.max(0.0, snap - 0.65)))
                            .add(0, s > 0 ? 0.03 : -0.03, 0);
                    // 3D tapered dark-chitin & toxic-jade fang body + glowing neuro-venom groove
                    spear(g, root, mid1, 1.65, chitin, darkVenom, midVenom, rimBright, a * 0.96);
                    spear(g, mid1, mid2, 1.35, chitin, midVenom, rimBright, 0xEAFFD4, a * 0.98);
                    spear(g, mid2, tip, 0.95, darkVenom, rimBright, 0xEAFFD4, 0xFFFFFF, a);
                    // Inner venomous cutting-edge crescent highlight along the curved fang!
                    g.line(root.lerp(mid1, 0.3), mid2, 0.036, tint(rimBright, a * 0.88));
                    g.line(mid2, tip, 0.028, tint(0xF2FFE0, a * 0.96));
                }
                if (!warning) {
                    // Venomous fang-clamp splash & flying 3D liquid venom globules at the bite focal point!
                    double burstT = unit(age / 5.5);
                    double burstFade = 1.0 - burstT;
                    if (burstFade > 0.05) {
                        roundSmokePuff3D(g, biteTip, 0.28 + 0.32 * easeOut(burstT), 0.22, darkVenom, midVenom, a * burstFade * 0.65);
                        for (int i = -2; i <= 2 && g.quads.size() < g.limit; i++) {
                            Vec3 dir = sweep(fwd, side, i * 0.24);
                            Vec3 drop = biteTip.add(dir.scale((0.22 + 0.88 * easeOut(burstT)) * (1.0 - 0.08 * Math.abs(i))))
                                    .add(0, 0.24 * Math.sin(burstT * Math.PI) - 0.14 * burstT, 0);
                            crystal(g, drop, 0.085 * (1.0 - 0.35 * burstT), 0.13 * (1.0 - 0.3 * burstT),
                                    (i & 1) == 0 ? rimBright : midVenom, a * burstFade * 0.95, 2);
                        }
                    }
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
                // Gorgon Venom-Petrify Gaze (ZERO 5-line rigid sticks!): twin glowing spider-eye flares + expanding petrifying shock arcs!
                if (warning) {
                    double r = ClientRoster.number(area, "radius", 5.0);
                    double p = easeOut(progress);
                    Vec3 eyes = (actor != null ? actor.getPosition(partial) : floor).add(0, 0.56, 0).add(fwd.scale(0.32));
                    for (int s : new int[]{-1, 1}) {
                        Vec3 eyePt = eyes.add(side.scale(s * 0.16));
                        crystal(g, eyePt, 0.08 + 0.06 * p, 0.12 + 0.08 * p, rimBright, a * 0.95, 2);
                    }
                    shockArc(g, floor.add(0, 0.08, 0), fwd, side, r * (0.28 + 0.72 * p), Math.toRadians(38), 0.10, rimBright, darkVenom, a * 0.72, 18);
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
                                    Vec3 floor, Vec3 fwd, Vec3 side, Entity actor, double age, double progress, double a, int flags, float partial) {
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

                // The cue latches the tide at launch, even after the caster has passed the pool edge.
                boolean empowered = (flags & Wire.CUE_EMPOWERED) != 0 || ClientRoster.flag(area, "_empowered");
                double radius = ClientRoster.number(area, "radius", 1.5);
                Vec3 surf = new Vec3(livePos.x, floor.y, livePos.z);
                if (empowered) DrownedTideVisuals.wake(g, surf, fwd, side, radius, age, a);
                int bands = empowered ? 2 : 1;
                for (int k = 0; k < bands && g.quads.size() + 28 < g.limit; k++) {
                    double flow = (age * .17 + k * .5) % 1;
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
                int currents = empowered ? 3 : 2;
                for (int h = 0; h < currents && g.quads.size() + 16 < g.limit; h++) {
                    double phaseOff = h * (Math.PI * 2.0 / currents) - age * .70;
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
                oceanWaveCrest(g, surf, fwd, side, age, radius, empowered, deep, empowered ? mint : aqua, foam, a * .88);
            }
            case "shore" -> { // The 3.2-block cleanse wave is independent of the ally's black ward.
                double r = ClientRoster.number(area, "radius", 3.2);
                double wave = easeOut(Math.min(1, age / 6.0));
                shockRing(g, floor.add(0, .10, 0), .6 + (r - .6) * wave, .42, foam, aqua, a, 32);
                shockRing(g, floor.add(0, .14, 0), .4 + (r * .78 - .40) * wave, .26, abyss, aqua, a * .92, 26);
                // Unfurl a scalloped jade crest below the staff, stopping at the cleanse perimeter.
                Vec3 prevLow = null, prevHigh = null;
                for (int i = 0; i <= 32 && g.quads.size() < g.limit; i++) {
                    double ang = i * Math.PI / 16;
                    Vec3 ray = sweep(fwd, side, ang);
                    Vec3 low = floor.add(ray.scale(.30 + (r - .66) * wave));
                    double height = (.34 + .20 * Math.cos(8 * ang)) * (1 - .65 * wave);
                    Vec3 high = floor.add(ray.scale(.60 + (r - .60) * wave)).add(0, height, 0);
                    if (i > 0) {
                        g.surfaceGradient(prevLow, prevHigh, high, low, tint(deep, a * .14), tint(mint, a * .83),
                                tint(foam, a * .73), tint(aqua, a * .26), 2);
                        g.line(prevHigh, high, .024, tint(mint, a * .86));
                    }
                    prevLow = low;
                    prevHigh = high;
                }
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
            case "surge" -> {
                // The trident gathers lightning during the warning. After release the
                // storm, water and landing bolt all remain at the registered origin.
                double radius = ClientRoster.number(area, "radius", 4.8);
                double charge = unit(progress), flash = warning ? 0 : 1 - ease(age / 5);
                double wave = warning ? 1 - charge : easeOut(age / 4.5);
                shockRing(g, floor, radius, warning ? .075 : .13, foam, aqua,
                        a * (warning ? .48 + .36 * charge : .44 + .56 * flash), 36);
                for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                    Vec3 ray = sweep(fwd, side, i * Math.PI / 4);
                    double r = radius * (.18 + .78 * wave);
                    Vec3 water = floor.add(0, .12 + .54 * Math.sin(wave * Math.PI), 0);
                    Vec3 crest = water.add(ray.scale(r));
                    wardWisp(g, water, ray, r, .63, .1, deep, aqua, a * .82);
                    if (warning) {
                        g.line(crest, crest.add(0, .32 + .55 * charge, 0), .024, tint(aqua, a * .69));
                    } else {
                        crystal(g, crest, .08, .11 + .15 * flash, i % 2 == 0 ? mint : foam, a * .93, 2);
                        Vec3 surge = floor.add(ray.scale(radius * .94)).add(0, .13, 0);
                        bolt(g, floor.add(0, .4, 0), surge, 4, .16, .039, stormViolet, aqua,
                                a * flash, age + i * 1.7);
                    }
                }
                Vec3 tipPos = warning && actor != null
                        ? java.util.Objects.requireNonNullElse(
                                dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(actor.getId(),
                                        dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial),
                                actor.getPosition(partial).add(0, 2.35, 0))
                        : floor.add(0, warning ? 2.35 : .4, 0);
                // Keep the caster and ground indicators readable through the stacked cloud layers.
                boolean overhead = dev.mobarena.fullmod.client.MobaCamera.active();
                double cloudSize = overhead ? .39 : 1;
                double opacity = a * (overhead ? .45 : 1) * (warning ? 1 : .23 + .77 * flash);
                Vec3 cloudCenter = floor.add(0, overhead ? 4.85 : 3.83, 0);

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
                double voltage = warning ? charge : flash;
                bolt(g, cloudCenter, tipPos, 6, .18, warning ? .045 : .14, aqua, foam, a * voltage, age * 1.8);
                crystal(g, tipPos, .12 + .12*voltage, .18 + .13*voltage, foam, a*.9, 2);
            }
        }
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
            case "ray" -> { // Elder Guardian Q (#10a): Bespoke Atlantean Abyssal Prism Beam + rotating lens rings + spiraling helices + sculpted 3D fan wave-blades!
                if (g.quads.size() >= g.limit) return;
                double len = ClientRoster.number(area, "length", 8.2);
                double lane = ClientRoster.number(area, "width", 1.7) * .5;
                double fan = ClientRoster.number(area, "endLength", 3.4);
                double half = Math.toRadians(ClientRoster.number(area, "endAngle", 95) * .5);
                double flash = warning ? 0 : 1 - ease(age / 5);
                Vec3 joint = floor.add(fwd.scale(len));
                Vec3 eye = floor.add(0, 1.08, 0);
                Vec3 beamEnd = joint.add(0, 1.08, 0);
                double alpha = a * (warning ? .48 + .42 * unit(progress) : .58 + .42 * flash);
                // Crisp Atlantean prismarine emitter brackets at caster flanks (keeps exact lane width anchor!)
                for (int s : new int[]{-1, 1}) {
                    if (g.quads.size() + 2 > g.limit) break;
                    Vec3 flank = floor.add(side.scale(s * lane));
                    g.line(flank.add(0, 0.04, 0), flank.add(fwd.scale(0.85)).add(0, 0.35, 0), 0.045, tint(teal, alpha * 0.85));
                }
                // Rotating 3D Atlantean turquoise-gold prismarine focusing lenses hovering before Elder Guardian's eye
                if (g.quads.size() + 36 < g.limit) {
                    Vec3 lens1 = eye.add(fwd.scale(0.85)), lens2 = eye.add(fwd.scale(1.55));
                    g.ring(lens1, fwd, warning ? 0.62 - 0.18 * progress : 0.56, 0.068, tint(gold, alpha * 0.94), 14);
                    g.ring(lens2, fwd, warning ? 0.42 - 0.10 * progress : 0.38, 0.048, tint(teal, alpha * 0.92), 12);
                }
                if (g.quads.size() + 24 < g.limit) {
                    emeraldSeaGem(g, beamEnd, warning ? 0.16 + 0.16 * progress : 0.30 + 0.14 * flash,
                            warning ? 0.28 + 0.24 * progress : 0.52 + 0.22 * flash, age * 1.4, alpha);
                }
                if (g.quads.size() + 24 < g.limit) {
                    shockArc(g, joint.add(0, 0.06, 0), fwd, side, fan, half, warning ? .10 : .22, foam, teal, alpha, 16);
                }
                if (warning) {
                    if (g.quads.size() + 14 < g.limit) {
                        lolPlasmaLaser(g, eye, beamEnd, 0.09 + 0.09 * progress, age, teal, gold, a * 0.78, false);
                    }
                    for (int s : new int[]{-1, 1}) {
                        if (g.quads.size() + 2 > g.limit) break;
                        Vec3 rim = joint.add(sweep(fwd, side, s * half).scale(fan)).add(0, 0.12, 0);
                        g.line(beamEnd, rim, 0.038, tint(teal, alpha * 0.75));
                    }
                } else {
                    double beamWidth = Math.min(.22 + .12 * flash, lane / 2.8);
                    if (g.quads.size() + 18 < g.limit) {
                        lolPlasmaLaser(g, eye, beamEnd, beamWidth, age, teal, laser, alpha, true);
                    }
                    // Twin spiraling turquoise-gold hydro-plasma helices coiling down the main beam!
                    Vec3 prevA = null, prevB = null;
                    for (int k = 0; k <= 10 && g.quads.size() + 4 <= g.limit; k++) {
                        double f = k / 10.0;
                        double ang = f * 9.5 - age * 0.65;
                        double hr = 0.24 + 0.10 * Math.sin(f * Math.PI);
                        Vec3 base = eye.lerp(beamEnd, f);
                        Vec3 off = side.scale(Math.cos(ang) * hr).add(0, Math.sin(ang) * hr, 0);
                        Vec3 pA = base.add(off), pB = base.subtract(off);
                        if (prevA != null) {
                            g.line(prevA, pA, 0.052, tint(foam, alpha * 0.88));
                            g.line(prevB, pB, 0.044, tint(gold, alpha * 0.84));
                        }
                        prevA = pA; prevB = pB;
                    }
                    // Refracting crystal burst at junction + 5 sculpted 3D fan wave-lances strictly bounded inside fan!
                    if (g.quads.size() + 26 < g.limit) {
                        shockRing(g, joint.add(0, 0.10, 0), 1.15 * (0.5 + 0.5 * (1 - flash)), 0.15, gold, teal, alpha, 18);
                    }
                    for (int i = -2; i <= 2 && g.quads.size() + 12 < g.limit; i++) {
                        Vec3 ray = sweep(fwd, side, i * half * .5);
                        Vec3 tip = joint.add(ray.scale(fan * 0.96)).add(0, .24, 0);
                        spear(g, beamEnd, tip, 1.15, spine, teal, (i & 1) == 0 ? gold : foam, 0xFFFFFF, alpha);
                        Vec3 shard = beamEnd.lerp(tip, .28 + .58 * easeOut(age / 4));
                        crystal(g, shard, .12, .22 + .14 * flash, (i & 1) == 0 ? gold : laser, alpha, 2);
                    }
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
                // Charge at the moving mouth only. The server supplies the orb's
                // actual flight segment, then the pool at the resolved impact.
                Vec3 mouth = NativeSkillScenes.dragonMouth(actor, partial);
                if (mouth == null || mouth.distanceToSqr(floor) > 25) mouth = bodyCenter.add(fwd.scale(1.35));
                double glow = warning ? .24 + .76 * unit(progress) : 1 - ease(age / 4);
                crystal(g, mouth, .32 * glow, .31 * glow, pink, a * glow, 2);
                for (int i = 0; i < 4 && glow > .01; i++) {
                    Vec3 bead = mouth.add(sweep(side, UP, age * .32 + i * Math.PI / 2).scale(.6 - .35 * glow));
                    bolt(g, bead.subtract(fwd.scale(.34)), mouth, 3, .08, .038, violet, mag, a * glow, age + i);
                }
            }
            case "landed_jaws" -> {
                // #16a.iii Perched Ender Dragon Skill 1: Heavy Articulated Forelimb Claw Swipe Trajectory + 3 Gouged Obsidian-Amethyst Ground Trenches!
                double len = ClientRoster.number(area, "length", 4.2);
                double half = Math.toRadians(ClientRoster.number(area, "angle", 90) * 0.5);
                double snap = warning ? .22 * progress : easeOut(Math.min(1.0, age / 4.2));
                if (!warning) {
                    Vec3 clawPivot = bodyCenter.add(0, 0.18, 0).add(fwd.scale(0.35));
                    // Massive 3-talon curved 3D dragon-claw trajectory ribbons sweeping right-to-left down across the cone!
                    clawTrajectory3D(g, clawPivot, fwd, side, len * (0.58 + 0.36 * snap), 0.38, -0.32,
                            half * 0.96, -half * 0.96, snap, 0xFFF0FF, mag, spine, a * 0.96);
                    // 3 deep claw-torn obsidian-amethyst ground furrows & erupted crystal crags along the talon tracks!
                    for (int c = -1; c <= 1 && g.quads.size() + 20 < g.limit; c++) {
                        double furrowR = len * (0.52 + c * 0.14);
                        Vec3 gStart = floor.add(sweep(fwd, side, half * 0.78).scale(furrowR)).add(0, 0.04, 0);
                        Vec3 gMid = floor.add(fwd.scale(furrowR * 1.04)).add(0, 0.04, 0);
                        Vec3 gEnd = floor.add(sweep(fwd, side, -half * 0.78 * snap).scale(furrowR)).add(0, 0.04, 0);
                        g.line(gStart, gMid, 0.11, tint(spine, a * 0.90));
                        g.line(gMid, gEnd, 0.11, tint(spine, a * 0.90));
                        g.line(gStart.add(0, 0.02, 0), gMid.add(0, 0.02, 0), 0.045, tint(pink, a * 0.92));
                        g.line(gMid.add(0, 0.02, 0), gEnd.add(0, 0.02, 0), 0.045, tint(mag, a * 0.92));
                        stoneSlab(g, gEnd, fwd, side, 0.42, (0.64 - 0.10 * Math.abs(c)) * snap, 0.28,
                                spine, c == 0 ? pink : mag, a * 0.92);
                    }
                } else {
                    dragonJaws(g, floor, fwd, side, len * 0.75, half, snap, spine, mag, 0xFFF2FF, a * 0.65);
                }
            }
            case "seam" -> {
                double r = ClientRoster.number(area, "radius", 4.0);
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
                // The server grants the landing ward on its own cooldown.
            }
            case "perch_cataclysm" -> {
                // Ender Dragon Grounded R (#3b): Boss-caliber Draconic Cataclysm Dome + 14 jagged amethyst-obsidian spires + twin shockwaves + End-Crystal bursts!
                double radius = ClientRoster.number(area, "radius", 4.8);
                var roar = new Shot(g, floor, fwd, age, progress, a, radius);
                shockRing(g, floor, radius, .14, pink, violet, a * (warning ? .62 : .92), 34);
                if (warning) {
                    shockRing(g, floor.add(0, .06, 0), radius * (1.0 - 0.75 * progress), .16, 0xFFFFFF, mag, a * .88, 28);
                    crystal(g, floor.add(0, 1.45, 0), 0.34 + 0.22 * progress, 0.58 + 0.32 * progress, mag, a, 2);
                } else {
                    double rise = easeOut(age / 3);
                    // Swirling ascending amethyst-obsidian draconic vortex column at epicenter
                    SculptedVfxProps.frustumBand(g, floor, 14, 0.08, radius * 0.36 * rise, 3.8 * (1 - 0.25 * progress),
                            radius * 0.88 * rise, age * 0.28, spine, mag, a * 0.68, 2);
                    SculptedVfxProps.frustumBand(g, floor, 10, 0.14, radius * 0.20 * rise, 4.4 * (1 - 0.25 * progress),
                            radius * 0.42 * rise, -age * 0.36, violet, pink, a * 0.78, 2);
                    for (int i = 0; i < 14 && !roar.full(); i++) {
                        Vec3 d = roar.dir(i * Math.TAU / 14.0);
                        Vec3 base = floor.add(d.scale(.60 * radius * rise));
                        Vec3 point = floor.add(d.scale(.92 * radius * rise)).add(0, (1.15 + .85 * (i % 2)) * rise, 0);
                        roar.spine(base, point, .28, .018, spine, violet, pink, a);
                        g.line(floor.add(0, 0.15, 0), base.add(0, 0.15, 0), .058, tint(mag, a * .92));
                        if (i % 2 == 0) {
                            crystal(g, floor.add(d.scale(.86 * radius * rise)).add(0, 1.45 * rise, 0), 0.16, 0.30, pink, a * 0.94, 2);
                        }
                    }
                    shockRing(g, floor.add(0, .55 + .85 * rise, 0), radius * 0.92 * rise, .28, pink, mag, a, 28);
                    shockRing(g, floor.add(0, 1.45 * rise, 0), radius * 0.68 * rise, .22, 0xFFFFFF, violet, a * 0.90, 26);
                }
            }
            case "cloud" -> {
                // #16b.iii Flying Ender Dragon Skill 4 (终末吐息): Visibly channeled & unleashed from Ender Dragon's
                // articulated forelimbs, clawed hands & jaws into a 3D Void Singularity Orb driving the 13m rift!
                double len = ClientRoster.number(area, "length", 13);
                double halfW = ClientRoster.number(area, "radius", .7);
                Vec3 endAt = floor.add(fwd.scale(len));
                Vec3 dragonBase = actor != null ? actor.getPosition(partial) : floor;
                Vec3 dragonFwd = actor != null ? flatDir(actor.getViewVector(partial)) : fwd;
                Vec3 dragonSide = rightOf(dragonFwd);
                Vec3 rawMouth = actor != null ? dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.MOUTH, partial) : null;
                Vec3 rawLeft = actor != null ? dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial) : null;
                Vec3 rawRight = actor != null ? dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_HAND, partial) : null;
                Vec3 mouthPos = rawMouth != null ? rawMouth : dragonBase.add(dragonFwd.scale(1.35)).add(0, 1.55, 0);
                Vec3 leftClaw = rawLeft != null ? rawLeft : dragonBase.add(dragonFwd.scale(0.95)).subtract(dragonSide.scale(0.68)).add(0, 1.18, 0);
                Vec3 rightClaw = rawRight != null ? rawRight : dragonBase.add(dragonFwd.scale(0.95)).add(dragonSide.scale(0.68)).add(0, 1.18, 0);
                Vec3 clawFocalOrb = leftClaw.lerp(rightClaw, 0.5).add(dragonFwd.scale(0.55)).add(0, -0.08, 0);

                // Always show the dragon gathering & driving void power through both clawed forelimbs into the focal singularity!
                double orbScale = warning ? (0.18 + 0.28 * progress) : (0.42 + 0.08 * Math.sin(age * 0.45));
                crystal(g, clawFocalOrb, orbScale, orbScale * 1.15, spine, a * 0.96, 2);
                crystal(g, clawFocalOrb, orbScale * 0.62, orbScale * 0.72, 0xFFF0FF, a * 0.98, 2);
                g.ring(clawFocalOrb, dragonFwd, orbScale * 1.65, 0.055, tint(pink, a * 0.92), 18);
                for (Vec3 claw : new Vec3[]{leftClaw, rightClaw, mouthPos}) {
                    bolt(g, claw, clawFocalOrb, 4, 0.14, 0.058, mag, 0xFFF4FF, a * 0.95, age * 0.9 + claw.x);
                    crystal(g, claw, 0.11, 0.14, pink, a * 0.92, 2);
                }
                // Slanted draconic torrent beam pouring directly from the claw-held Void Orb down into the rift origin!
                Vec3 riftHead = floor.add(fwd.scale(Math.min(1.6, len * 0.15))).add(0, 0.22, 0);
                g.line(clawFocalOrb, riftHead, warning ? 0.14 * progress + 0.05 : 0.34, tint(mag, a * 0.88));
                g.line(clawFocalOrb, riftHead, warning ? 0.06 : 0.14, tint(0xFFF0FF, a * 0.96));
                bolt(g, clawFocalOrb, riftHead, 5, 0.22, 0.065, violet, pink, a * 0.92, age * 0.75);

                if (warning) {
                    energyLane(g, floor, fwd, side, len, halfW * (.5 + .4 * progress), .14, spine, mag, pink, a * .90);
                    bolt(g, riftHead, endAt.add(0, .24, 0), 10, .38, .10, mag, pink, a * .95, age * .45);
                } else {
                    double pulse = 1 - ease(pulseAge(area, age, 4, 10) / 5);
                    voidCurtain(g, floor, fwd, side, len, halfW, 2.75 + .95 * pulse, age, spine, mag, pink, a * (.78 + .22 * pulse));
                    for (int i = 0; i < 6 && g.quads.size() < g.limit; i++) {
                        double frac = 0.08 + i * 0.168;
                        int s = (i % 2 == 0) ? 1 : -1;
                        Vec3 base = floor.add(fwd.scale(len * frac)).add(side.scale(s * (halfW + 0.28)));
                        double mh = 1.45 + 0.65 * pulse + 0.28 * Math.sin(age * 0.35 + i);
                        stoneSlab(g, base, side.scale(s), fwd, 0.44, mh, 0.24, spine, mag, a * 0.92);
                        crystal(g, base.add(0, mh + 0.28, 0), 0.22, 0.42, i % 2 == 0 ? pink : mag, a * 0.96, 2);
                        if (i < 5) {
                            Vec3 nextBase = floor.add(fwd.scale(len * (frac + 0.168))).add(side.scale(-s * (halfW + 0.28)));
                            bolt(g, base.add(0, mh * 0.8, 0), nextBase.add(0, mh * 0.8, 0),
                                    5, 0.26, 0.068, mag, pink, a * (0.72 + 0.25 * pulse), age * 0.7 + i);
                        }
                    }
                    shockRing(g, endAt.add(0, 0.14, 0), 1.85 + 0.65 * pulse, 0.22, pink, mag, a * 0.88, 24);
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
        if (hero.equals("creeper") && skill.equals("leap")) {
            if ((flags & Wire.CUE_TERMINAL) != 0) PowderCastVisuals.blindPuff(g, rawAt, age, a);
            return;
        }
        if (hero.equals("charged_creeper") && skill.equals("anger_hit")) {
            PowderCastVisuals.lightning(g, rawAt, age, a);
            return;
        }
        // The signature events carry true blast radii and hop endpoints. A
        // regular damage cue for every victim would stack false AoE indicators.
        if (hero.equals("creeper") || hero.equals("charged_creeper") && !skill.equals("leap")
                || hero.equals("ender_dragon") && (skill.equals("breath") || skill.equals("perch_cataclysm")
                || skill.equals("glide"))) return;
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
        VICTIM_FX.entrySet().removeIf(e -> nowNanos >= e.getValue().endNanos() || AuthoredVfx.owns(e.getValue().hero()));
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
