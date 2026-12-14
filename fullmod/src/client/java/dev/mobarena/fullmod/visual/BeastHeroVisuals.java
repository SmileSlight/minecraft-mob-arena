package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/**
 * Motion accents for the bastion, colossus, cavalry and beast families.
 * Position a launch on a posed socket, but keep fields, airborne payloads and hits on the
 * server's samples. A trailing accent is a function of time, never a second hit event.
 */
final class BeastHeroVisuals {
    private static final int BONE = 0xF7EDD0, BRASS = 0xE3A044, SUN = 0xFFF1A7;
    private static final int SCULK = 0x28CBCA, MINT = 0xB2F8E5, SOUL = 0x58DEC0;
    private static final int SILK = 0xC79DF1, VENOM = 0x79E566, JADE = 0x27754B;
    private static final int STEEL = 0x7D939F, SILVER = 0xD2E1E4, VERMILION = 0xE04A38;
    private static final int INK = 0x344153, BLOOD = 0xB92E43, PEACH = 0xFFB08B;
    private static final int[] BOTH = {-1, 1};

    private final HeroMotionFx.Frame frame;
    private final GpuSkillFx.Geometry mesh;
    private final Vec3 forward, side, point, ground;
    private final double age, progress, opacity;
    private final boolean preparing, hit, projectile, after;

    static void draw(GpuSkillFx.Geometry mesh, HeroMotionFx.Frame frame) {
        if (frame.alpha() < .025 || mesh.limit - mesh.quads.size() < 16) return;
        BeastHeroVisuals fx = new BeastHeroVisuals(mesh, frame);
        switch (frame.hero()) {
            case "piglin" -> fx.piglin();
            case "piglin_brute" -> fx.brute();
            case "iron_golem" -> fx.golem();
            case "mutant_zombie" -> fx.mutant();
            case "warden" -> fx.warden();
            case "ravager" -> fx.ravager();
            case "skeleton_horse_rider" -> fx.cavalry();
            case "spider_jockey" -> fx.jockey();
            case "cave_spider" -> fx.caveSpider();
            case "silverfish" -> fx.silverfish();
            case "panda" -> fx.panda();
            case "killer_rabbit" -> fx.rabbit();
        }
    }

    private BeastHeroVisuals(GpuSkillFx.Geometry mesh, HeroMotionFx.Frame frame) {
        this.mesh = mesh;
        this.frame = frame;
        point = frame.at();
        forward = SkillShapeGeometry.footprintHeading(frame.area(), flatDir(frame.heading()));
        side = rightOf(forward);
        age = Math.max(0, frame.age());
        progress = unit(frame.progress());
        preparing = frame.stage().equals("windup") || frame.stage().equals("warning");
        hit = frame.stage().equals("impact");
        after = frame.stage().equals("residue");
        projectile = frame.stage().equals("projectile");
        String anchor = ClientRoster.string(frame.area(), "anchor", "fixed");
        double offset = hit || anchor.equals("ground") || anchor.equals("lock") ? 0 : number("originHeight", 0);
        ground = point.add(0, .09 - offset, 0);
        opacity = unit(frame.alpha()) * (preparing ? .36 + .6 * ease(progress) : .93);
    }

    private double number(String field, double fallback) {
        return ClientRoster.number(frame.area(), field, fallback);
    }

    private Vec3 actor() {
        return frame.actor() != null ? frame.actor().getPosition(frame.partial()) : ground;
    }

    private Vec3 socket(String id, Vec3 fallback) {
        if (hit || after) return fallback;
        Vec3 p = frame.socket(id);
        return p == null ? fallback : p;
    }

    private Vec3 hand() {
        return socket(RigSocketRegistry.RIGHT_HAND, actor().add(side.scale(.4)).add(0, 1.14, 0));
    }

    /** Keep local emission short even on slow channels. Ground afterglow has its own phase. */
    private double burst() {
        return after ? 1 - progress : 1 - ease((age - 1.8) / 6.2);
    }

    /** Small folded three dimensional facets, flat on the underside and bright along the spine. */
    private void facet(Vec3 start, Vec3 end, Vec3 span, int base, int accent, double alpha) {
        if (alpha < .02 || mesh.quads.size() + 4 > mesh.limit) return;
        Vec3 middle = start.lerp(end, .42);
        Vec3 left = middle.subtract(span);
        Vec3 right = middle.add(span);
        Vec3 ridge = middle.add(end.subtract(start).cross(span).normalize().scale(span.length() * .65));
        int dark = tint(base, opacity * alpha * .82);
        int light = tint(accent, opacity * alpha);
        mesh.surfaceGradient(start, left, end, ridge, dark, dark, light, light, 0);
        mesh.surfaceGradient(start, ridge, end, right, dark, light, light, dark, 0);
        mesh.surface(start, right, end, left, dark, 0);
        mesh.line(ridge, end, Math.min(.034, span.length() * .23), light);
    }

    /** A tapered foil following a quadratic path. Each end fades independently. */
    private void stroke(Vec3 start, Vec3 bend, Vec3 end, double width, int body, int edge, double alpha) {
        if (alpha < .015) return;
        Vec3 last = start, lastEdge = start;
        for (int i = 1; i <= 6 && mesh.quads.size() + 2 <= mesh.limit; i++) {
            double t = i / 6.0;
            Vec3 next = start.lerp(bend, t).lerp(bend.lerp(end, t), t);
            Vec3 normal = next.subtract(last).cross(mesh.eye.subtract(next)).normalize();
            Vec3 rim = next.add(normal.scale(width * Math.sin(t * Math.PI)));
            double power = alpha * opacity * Math.sin((t - 1.0 / 12) * Math.PI);
            int halo = tint(body, power * .24), core = tint(edge, power * .93);
            mesh.surfaceGradient(lastEdge, last, next, rim, halo, core, core, halo, 2);
            mesh.line(last, next, width * .12, core);
            last = next;
            lastEdge = rim;
        }
    }

    /** One event's flying flakes keep their offsets independent of framerate and draw order. */
    private void flakes(Vec3 center, double reach, double lift, int body, int edge, int count) {
        double t = after ? .55 + .45 * progress : unit(age / 8);
        double fade = 1 - ease((t - .42) / .58);
        if (fade < .015) return;
        for (int i = 0; i < count; i++) {
            double angle = frame.serial() * .29 + i * 2.39996;
            Vec3 radial = sweep(forward, side, angle);
            Vec3 tangent = rightOf(radial);
            double distance = reach * (.34 + .63 * easeOut(t)) * (.68 + .16 * (i % 3));
            Vec3 p = center.add(radial.scale(distance))
                    .add(0, .07 + Math.sin(Math.PI * t) * lift * (.6 + (i % 4) * .12), 0);
            Vec3 tip = p.add(radial.scale(.13 + .05 * (i % 3))).add(0, .18 * Math.cos(Math.PI * t), 0);
            facet(p, tip, tangent.scale(.06 + .035 * (i % 2)), body, edge, fade);
        }
    }

    /** Fin-shaped highlights make bolt direction and the returning web arrow legible from above. */
    private void vanes(int body, int edge, double span) {
        for (int sign : BOTH) {
            double rotation = age * .48;
            Vec3 wing = side.scale(Math.cos(rotation)).add(UP.scale(Math.sin(rotation))).scale(sign);
            Vec3 start = point.subtract(forward.scale(.1));
            Vec3 tip = point.subtract(forward.scale(.74)).add(wing.scale(span));
            facet(start, tip, wing.scale(span * .27), body, edge, .95);
            stroke(tip, tip.subtract(forward.scale(.55)).add(wing.scale(.14)),
                    point.subtract(forward.scale(1.75)), .09, body, edge, .68);
        }
    }

    private void piglin() {
        switch (frame.skill()) {
            case "bolt", "bargain_bolt" -> {
                boolean gilded = frame.skill().equals("bargain_bolt");
                if (projectile) vanes(gilded ? BRASS : INK, gilded ? SUN : BRASS, gilded ? .48 : .29);
                else if (hit || after) flakes(point, .84, .48, INK, gilded ? SUN : BRASS, 6);
                else {
                    Vec3 catchPoint = hand().add(forward.scale(.27));
                    for (int sign : BOTH) {
                        Vec3 tip = catchPoint.add(side.scale(sign * (.19 + .15 * progress)));
                        facet(tip, catchPoint.add(forward.scale(.52)), UP.scale(.065), INK, SUN, preparing ? .85 : burst());
                    }
                }
            }
            case "barter", "nugget", "credit_return" -> {
                if (after) return;
                Vec3 destination = hit ? point : hand();
                double t = preparing ? progress * .5 : easeOut(age / 7);
                for (int i = 0; i < 3 && t < 1; i++) {
                    Vec3 p = destination.add(side.scale((i - 1) * .46 * (1 - t)))
                            .add(0, .16 + (.42 + .16 * i) * Math.sin(t * Math.PI), 0);
                    goldCoin(mesh, p, .105, age * .71 + i, opacity * (1 - t * t));
                }
            }
            case "warrant", "payout" -> {
                if (preparing) {
                    goldCoin(mesh, hand().add(0, .3, 0), .14, age * .38, opacity);
                } else if (hit || after) {
                    flakes(point, .74, .66, BRASS, SUN, 5);
                } else {
                    // A split signet encloses the marked target. Never infer their location by scanning entities.
                    double close = .52 - .22 * easeOut(age / 4);
                    Vec3 center = point.add(0, .82, 0);
                    for (int sign : BOTH) {
                        Vec3 corner = center.add(side.scale(sign * close));
                        for (int v : BOTH) {
                            facet(corner, center.add(0, v * .38, 0), side.scale(.083), BRASS, SUN, burst());
                        }
                    }
                }
            }
            case "bargain_ward" -> {
                for (int sign : BOTH) {
                    Vec3 flank = actor().add(side.scale(sign * .5)).add(0, .65, 0);
                    facet(flank, flank.add(0, .88, 0).add(forward.scale(.25)), forward.scale(.21), 0x9F5824, SUN, burst());
                }
            }
            case "bargain_pearl" -> {
                Vec3 apex = point.add(0, 1.7, 0);
                for (int s : BOTH) stroke(point, point.add(side.scale(s * .9)).add(0, 1.1, 0), apex,
                        .14, 0x7542BC, 0xF6BF80, burst());
            }
        }
    }

    private void brute() {
        if (hit || after) {
            flakes(point, 1.05, .53, 0x663C2B, BRASS, 7);
            return;
        }
        switch (frame.skill()) {
            case "axe", "breach" -> {
                Vec3 edge = socket(RigSocketRegistry.WEAPON_TIP, hand().add(forward.scale(.86)));
                double t = preparing ? progress : 1 - burst();
                for (int i = 0; i < 3; i++) {
                    Vec3 lip = edge.add(side.scale((i - 1) * .14));
                    Vec3 hot = lip.add(forward.scale(.27 + .25 * t)).add(0, .15 - .1 * i, 0);
                    facet(lip, hot, UP.scale(.065), VERMILION, SUN, preparing ? .8 : burst());
                }
            }
            case "stamp" -> {
                if (frame.stage().equals("windup")) return;
                double reach = number("length", 4) * (preparing ? .75 * progress : easeOut(.18 + age * .24));
                for (int i = 0; i < 4; i++) {
                    Vec3 ray = sweep(forward, side, i * Math.PI / 2);
                    Vec3 tip = ground.add(ray.scale(reach * .91));
                    facet(tip.subtract(ray.scale(.37)), tip.add(0, preparing ? .06 : .32, 0),
                            rightOf(ray).scale(.19), 0x7A4324, SUN, preparing ? .58 : burst());
                }
            }
            case "stride" -> {
                for (int s : BOTH) {
                    Vec3 wrist = socket(s > 0 ? RigSocketRegistry.RIGHT_HAND : RigSocketRegistry.LEFT_HAND,
                            actor().add(side.scale(.44 * s)).add(0, .92, 0));
                    stroke(wrist, wrist.add(side.scale(.32 * s)).add(0, .12, 0),
                            wrist.subtract(forward.scale(1.18)), .12, VERMILION, BRASS, burst());
                }
            }
            case "fervor", "full_anger", "anger_hurt" -> {
                Vec3 chest = socket(RigSocketRegistry.CHEST, actor().add(0, 1.4, 0));
                for (int s : BOTH) {
                    Vec3 jaw = chest.add(side.scale(.45 * s)).add(0, .08, 0);
                    facet(jaw, jaw.add(side.scale(.35 * s)).add(0, .62, 0), side.scale(.13), BLOOD, BRASS, burst());
                    stroke(jaw, jaw.add(forward.scale(.4)).add(0, .24, 0), chest.add(0, -.29, 0), .12, BLOOD, SUN, burst());
                }
            }
        }
    }

    private void golem() {
        if (hit || after) {
            flakes(point, .9, .62, STEEL, frame.skill().equals("poppy") ? 0xF18E77 : SUN, 6);
            return;
        }
        switch (frame.skill()) {
            case "uppercut" -> {
                if (frame.stage().equals("windup")) return;
                double reach = number("length", 5.5);
                for (int i = 0; i < 5; i++) {
                    double t = (i + .45) / 5;
                    double height = preparing ? .05 : .56 * unit(1 + age * .6 - t);
                    Vec3 p = ground.add(forward.scale(reach * t));
                    for (int s : BOTH) {
                        Vec3 root = p.add(side.scale(.14 * s));
                        facet(root, root.add(side.scale(s * .58)).add(0, height, 0),
                                forward.scale(.13), STEEL, SUN, preparing ? unit(progress * 2 - t) : burst());
                    }
                }
            }
            case "poppy" -> {
                Vec3 bloom = socket(RigSocketRegistry.LEFT_HAND, actor().add(0, 1.12, 0)).add(0, .17, 0);
                double open = preparing ? .3 + .42 * progress : .72 + .28 * easeOut(age / 3);
                for (int i = 0; i < 5; i++) {
                    Vec3 petal = sweep(forward, side, 1.257 * i);
                    facet(bloom, bloom.add(petal.scale(open * .43)).add(0, .18, 0),
                            rightOf(petal).scale(.145 * open), 0x942339, 0xFF8162, preparing ? .8 : burst());
                }
            }
            case "repair", "cracks" -> {
                Vec3 chest = socket(RigSocketRegistry.CHEST, actor().add(0, 1.23, 0));
                for (int i = 0; i < 4; i++) {
                    Vec3 direction = sweep(forward, side, Math.PI * i / 2 + .38);
                    Vec3 base = actor().add(direction.scale(.89)).add(0, .21, 0);
                    stroke(base, base.add(0, .83, 0), chest, .105, JADE, MINT, burst());
                }
            }
            case "watch" -> {
                double gap = preparing ? .66 : .42 + .03 * Math.sin(age * .86);
                for (int s : BOTH) {
                    Vec3 clamp = point.add(side.scale(s * gap)).add(0, .65, 0);
                    for (int tooth = 0; tooth < 3; tooth++) {
                        Vec3 root = clamp.add(forward.scale((tooth - 1) * .21));
                        facet(root, root.subtract(side.scale(.24 * s)).add(0, .35, 0), forward.scale(.09),
                                STEEL, SILVER, .82);
                    }
                }
            }
        }
    }

    private void mutant() {
        if (hit || after) {
            flakes(point, 1.25, .78, 0x67513C, 0xC3B87A, 8);
            return;
        }
        switch (frame.skill()) {
            case "lunge" -> {
                if (preparing) {
                    flakes(hand(), .48, .25, 0x5A6638, 0xDECA76, 5);
                    return;
                }
                for (int s : BOTH) {
                    Vec3 tip = ground.add(forward.scale(number("length", 4.5) * easeOut(.2 + age / 4.1)));
                    Vec3 edge = tip.add(side.scale(.76 * s));
                    stroke(ground.add(side.scale(.53 * s)), edge.add(0, .44, 0), edge, .16,
                            0x754428, 0xDAB65C, burst());
                }
            }
            case "rend" -> {
                if (preparing) {
                    Vec3 launch = actor().add(forward.scale(.55)).add(0, .12, 0);
                    flakes(launch, 1.2, .82, 0x625948, 0xBEA879, 7);
                } else if (frame.stage().equals("field")) flakes(ground, number("radius", 2.4) * .77, 1.1, INK, BRASS, 8);
            }
            case "ironhide", "frenzy" -> {
                Vec3 chest = socket(RigSocketRegistry.CHEST, actor().add(0, 1.53, 0));
                for (int i = 0; i < 4; i++) {
                    Vec3 pull = sweep(forward, side, i * Math.PI * .5 + age * .14);
                    Vec3 stem = actor().add(pull.scale(1.12)).add(0, .08, 0);
                    stroke(stem, stem.add(0, 1.28, 0), chest, .16, 0x732135, 0xBCCC62, .68);
                }
            }
            case "carrion" -> {
                if (preparing || frame.stage().equals("cast")) return;
                double radius = number("radius", 2.6);
                for (int i = 0; i < 6; i++) {
                    Vec3 dir = sweep(forward, side, i * Math.PI / 3 + frame.serial() * .7);
                    Vec3 root = ground.add(dir.scale(radius * .38));
                    Vec3 tip = ground.add(dir.scale(radius * .86));
                    facet(root, tip.add(0, .6 * burst(), 0), rightOf(dir).scale(.19), 0x4E4738, 0xCFA869, burst());
                }
            }
        }
    }

    private void warden() {
        if (frame.skill().equals("vibration")) return; // Passive detection must not reveal a hidden unit.
        if (hit || after) {
            // Damp the sound into the actual point of contact.
            double separation = .66 * burst();
            for (int s : BOTH) {
                Vec3 ear = point.add(side.scale(separation * s));
                stroke(ear.add(0, -.44, 0), ear.add(side.scale(.36 * s)), ear.add(0, .48, 0),
                        .105, SCULK, MINT, burst());
            }
            return;
        }
        switch (frame.skill()) {
            case "tap" -> {
                for (int i = 0; i < 5; i++) {
                    Vec3 dir = sweep(forward, side, i * 1.257);
                    double length = number("radius", 3.2) * (preparing ? .2 : easeOut(.12 + age * .23));
                    Vec3 root = ground.add(dir.scale(length * .44));
                    Vec3 end = ground.add(dir.scale(length * .89));
                    stroke(root, root.lerp(end, .56).add(0, .22, 0), end, .12, 0x174653, SCULK, burst());
                }
            }
            case "listen" -> {
                if (frame.stage().equals("windup")) return;
                // Three small, uneven tuning forks echo in succession inside the listening zone.
                for (int i = 0; i < 3; i++) {
                    Vec3 ray = sweep(forward, side, i * Math.PI * 2 / 3);
                    Vec3 root = ground.add(ray.scale(number("radius", 3) * .69));
                    double response = preparing ? progress : .68 + .28 * Math.cos(age * .43 - i * 2.1);
                    for (int s : BOTH) {
                        Vec3 peak = root.add(rightOf(ray).scale(.15 * s)).add(0, response * .74, 0);
                        facet(root, peak, ray.scale(.09), 0x144457, SCULK, response);
                    }
                }
            }
            case "pursue" -> {
                for (int s : BOTH) {
                    Vec3 palm = socket(s > 0 ? RigSocketRegistry.RIGHT_HAND : RigSocketRegistry.LEFT_HAND,
                            actor().add(side.scale(s * .45)).add(0, 1.18, 0));
                    double pull = preparing ? .15 + .36 * progress : .82 * burst();
                    Vec3 claw = palm.add(forward.scale(pull)).add(side.scale(.24 * s));
                    stroke(palm, claw.add(0, .28, 0), claw.subtract(side.scale(s * .16)),
                            .1, 0x1B617B, MINT, preparing ? .9 : burst());
                }
            }
            case "sonic" -> {
                Vec3 core = socket(RigSocketRegistry.CHEST, actor().add(0, 1.43, 0)).add(forward.scale(.25));
                if (preparing) {
                    for (int i = 0; i < 6; i++) {
                        Vec3 spoke = sweep(UP, side, i * Math.PI / 3 + age * .036);
                        Vec3 ray = spoke.scale(.24 + .62 * (1 - progress));
                        facet(core.add(ray), core.add(ray.scale(.32)), forward.scale(.13), 0x266C74, MINT, .83);
                    }
                } else {
                    double length = number("length", 12) * easeOut(.2 + age / 4);
                    double half = Math.toRadians(number("angle", 55) / 2);
                    for (int i = -2; i <= 2; i++) {
                        Vec3 tip = ground.add(sweep(forward, side, i * half * .46).scale(length)).add(0, .72, 0);
                        stroke(core, core.lerp(tip, .65).add(0, .27 * Math.sin(i + age), 0), tip,
                                .14, 0x206482, MINT, burst() * .78);
                    }
                }
            }
        }
    }

    private void ravager() {
        if (hit || after) {
            flakes(point, 1.14, .69, 0x73695C, 0xCE9C68, 7);
            return;
        }
        Vec3 jaw = socket(RigSocketRegistry.MOUTH, actor().add(forward.scale(.94)).add(0, .95, 0));
        switch (frame.skill()) {
            case "uppercut", "cracks" -> {
                double rise = preparing ? .18 * progress : easeOut(.22 + age / 4.3);
                for (int s : BOTH) {
                    Vec3 base = jaw.add(side.scale(s * .42));
                    Vec3 tip = base.add(forward.scale(.36 + 1.1 * rise)).add(0, .95 * rise, 0);
                    stroke(base, tip.add(0, -.62, 0), tip, .21, STEEL, BONE, preparing ? .8 : burst());
                    facet(tip.subtract(forward.scale(.19)), tip.add(0, .22, 0), side.scale(.08), STEEL, SUN, burst());
                }
            }
            case "poppy" -> {
                double width = preparing ? .58 : .58 + 1.31 * easeOut(age * .22);
                for (int s : BOTH) {
                    for (int i = 0; i < 2; i++) {
                        Vec3 end = jaw.add(side.scale(s * width)).add(forward.scale(.6 + i * .48));
                        stroke(jaw, end.add(0, .5 - .83 * i, 0), end.add(0, -.14, 0), .16, BLOOD, PEACH,
                                preparing ? .54 : burst());
                    }
                }
            }
            case "repair", "watch" -> {
                if (preparing) {
                    for (int s : BOTH) {
                        Vec3 brace = jaw.add(side.scale(.42 * s)).add(0, .28, 0);
                        facet(brace, brace.add(forward.scale(.41)), side.scale(.09), STEEL, SUN, .82);
                    }
                    return;
                }
                double run = unit(age / 10);
                for (int i = 0; i < 4; i++) {
                    int sign = (i & 1) == 0 ? 1 : -1;
                    double step = (age * .21 + i * .25) % 1;
                    Vec3 heel = actor().add(side.scale(.44 * sign)).add(0, .13, 0);
                    Vec3 grit = heel.subtract(forward.scale((.64 + run) * step))
                            .add(0, .31 * Math.sin(step * Math.PI), 0);
                    facet(grit, grit.subtract(forward.scale(.33)), side.scale(.085), 0x88613C, 0xEAC392,
                            Math.sin(step * Math.PI) * .74);
                }
            }
        }
    }

    private void cavalry() {
        if (hit || after) {
            for (int i = 0; i < 3; i++) {
                Vec3 end = point.add(sweep(forward, side, i * 2.094).scale(.4 + .72 * easeOut(age / 5)));
                bolt(mesh, point, end.add(0, .39, 0), 4, .15, .033, SOUL, BONE, burst() * opacity, i + frame.serial());
            }
            return;
        }
        switch (frame.skill()) {
            case "edge" -> {
                double radius = number("radius", 3.6);
                double phi = -Math.PI + unit(age / 7.5) * Math.PI * 2.15;
                Vec3 tip = actor().add(sweep(forward, side, phi).scale(radius * .94)).add(0, 1.39, 0);
                if (preparing) tip = socket(RigSocketRegistry.WEAPON_TIP, hand());
                Vec3 fin = sweep(forward, side, phi - .65);
                stroke(tip, tip.subtract(fin.scale(.62)).add(0, .35, 0),
                        tip.subtract(fin.scale(.92)), .18, SOUL, BONE, preparing ? .46 : burst());
            }
            case "sidestep", "soot" -> {
                for (int s : BOTH) {
                    Vec3 hoof = actor().add(forward.scale(.58)).add(side.scale(.38 * s)).add(0, .13, 0);
                    for (int i = 0; i < 3; i++) {
                        Vec3 tip = hoof.add(forward.scale(.22 + i * .22)).add(0, .16 + .08 * (i & 1), 0);
                        facet(hoof, tip, side.scale(.12), INK, MINT, preparing ? .55 : burst());
                        hoof = tip;
                    }
                }
            }
            case "scabbard" -> {
                if (projectile) vanes(SOUL, BONE, .31);
                else {
                    Vec3 grip = socket(RigSocketRegistry.WEAPON_BASE, hand());
                    Vec3 head = socket(RigSocketRegistry.WEAPON_TIP, grip.add(forward.scale(1.35)));
                    bolt(mesh, grip, head, 6, .17, .029, SOUL, MINT, opacity * burst(), frame.serial());
                }
            }
            case "sentence" -> {
                double speed = preparing ? progress : unit(.42 + age * .09);
                for (int s : BOTH) {
                    Vec3 front = actor().add(side.scale(.39 * s)).add(0, .86, 0);
                    Vec3 back = front.subtract(forward.scale(.4 + speed * 1.46)).add(side.scale(.21 * s));
                    stroke(front, back.add(0, .54, 0), back, .17, INK, SOUL, .78);
                    bolt(mesh, front, back, 6, .14, .021, SOUL, BONE, opacity * .76, frame.serial() + s + Math.floor(age * .5));
                }
            }
        }
    }

    /** A silk filament has a heavy knot and a drifting highlight that travels along its sag. */
    private void filament(Vec3 from, Vec3 to, double sag, int thread, int glint, double alpha) {
        if (alpha < .035) return;
        Vec3 last = from;
        for (int i = 1; i <= 6; i++) {
            double u = i / 6.0;
            Vec3 p = from.lerp(to, u).add(0, -4 * sag * u * (1 - u), 0);
            double light = .5 + .5 * Math.sin(u * 6.28 - age * .55);
            mesh.line(last, p, .018 + .007 * light, tint(thread, opacity * alpha * .68));
            if (light > .78) mesh.line(last, p, .011, tint(glint, opacity * alpha));
            last = p;
        }
        facet(to.add(0, -.06, 0), to.add(0, .08, 0), side.scale(.05), thread, glint, alpha);
    }

    private void jockey() {
        if (hit || after) {
            for (int s : BOTH) {
                Vec3 left = point.add(side.scale(.42 * s)).add(0, .45, 0);
                Vec3 right = point.subtract(side.scale(.42 * s)).add(0, -.14, 0);
                filament(left, right, .12, SILK, BONE, burst());
            }
            return;
        }
        switch (frame.skill()) {
            case "shaft", "notch" -> {
                if (projectile) vanes(SILK, BONE, .38);
                else {
                    Vec3 bow = socket(RigSocketRegistry.LEFT_HAND, actor().add(0, 1.47, 0));
                    for (int s : BOTH) filament(bow.add(0, .42 * s, 0), bow.subtract(forward.scale(.49)),
                            .04, SILK, BONE, preparing ? progress : burst());
                }
            }
            case "draw", "shove" -> {
                if (preparing || frame.stage().equals("cast")) {
                    Vec3 spout = socket(RigSocketRegistry.SPINNERET, actor().add(0, .61, 0));
                    for (int s : BOTH) {
                        filament(spout.add(side.scale(.28 * s)), spout.add(forward.scale(.66)),
                                .14, SILK, BONE, preparing ? .66 : burst());
                    }
                } else if (frame.skill().equals("draw")) {
                    // The other skill places a hidden trap. Give only the visible takeoff web this sheen.
                    double reach = number("radius", 1.8) * .73;
                    for (int s : BOTH) {
                        filament(ground.add(side.scale(reach * s)).add(0, .16, 0),
                                ground.add(forward.scale(reach * s)).add(0, .16, 0), .1, SILK, BONE, .73);
                    }
                }
            }
            case "palisade" -> {
                if (frame.stage().equals("windup")) return;
                double half = number("width", 1.8) * .44;
                double length = number("length", 12);
                double reach = preparing ? easeOut(progress) : 1;
                for (int i = 0; i < 5 && (i + .86) / 5 < reach; i++) {
                    Vec3 joint = ground.add(forward.scale(length * (i + .18) / 5)).add(0, .57, 0);
                    Vec3 end = joint.add(forward.scale(length * .13)).add(0, -.27, 0);
                    double offset = (i % 2 == 0 ? 1 : -1) * half;
                    filament(joint.add(side.scale(offset)), end.subtract(side.scale(offset)), .16,
                            SILK, 0xF7DEFF, .62 + .21 * Math.cos(age * .39 - i));
                }
            }
        }
    }

    private void caveSpider() {
        if (hit || after) {
            flakes(point, .57, .39, JADE, VENOM, 5);
            return;
        }
        switch (frame.skill()) {
            case "pinch", "poison" -> {
                Vec3 mouth = socket(RigSocketRegistry.MOUTH, actor().add(forward.scale(.63)).add(0, .47, 0));
                double open = preparing ? .2 + .18 * progress : .38 - .29 * easeOut(age * .44);
                for (int s : BOTH) {
                    Vec3 fang = mouth.add(side.scale(s * open)).add(forward.scale(.19));
                    facet(fang, fang.add(forward.scale(.41)).add(0, -.17, 0), side.scale(.1), JADE, VENOM,
                            preparing ? .81 : burst());
                }
            }
            case "burrow" -> {
                for (int s : BOTH) {
                    Vec3 toe = actor().add(side.scale(s * .53)).add(0, .15, 0);
                    for (int i = 0; i < 2; i++) {
                        Vec3 tip = toe.subtract(forward.scale(.63 + i * .4)).add(side.scale(s * .22 * i));
                        filament(toe, tip, .07, JADE, VENOM, burst());
                    }
                }
            }
            case "mine", "sac" -> {
                // The creeping carpet is drawn per actual support cell by CaveWebSurface.
                if (!frame.stage().equals("windup") && !frame.stage().equals("cast")) return;
                Vec3 gland = socket(RigSocketRegistry.SPINNERET, actor().add(0, .43, 0));
                double spread = frame.skill().equals("mine") ? .91 : .43;
                for (int s : BOTH) {
                    Vec3 lip = gland.add(side.scale(s * spread)).add(0, .16, 0);
                    filament(gland, lip, .19, JADE, VENOM, preparing ? .63 : burst());
                    facet(lip, lip.add(forward.scale(.25)), side.scale(.07), JADE, VENOM, burst());
                }
            }
        }
    }

    private void silverfish() {
        if (hit || after) {
            flakes(point, .79, .48, STEEL, 0x95DAFB, 6);
            return;
        }
        int ore = 0x62C5DE;
        switch (frame.skill()) {
            case "gnaw" -> {
                Vec3 jaw = socket(RigSocketRegistry.MOUTH, actor().add(0, .43, 0));
                for (int s : BOTH) {
                    for (int i = 0; i < 3; i++) {
                        Vec3 root = jaw.add(side.scale(s * (.21 + i * .1))).subtract(forward.scale(.28 * i));
                        Vec3 tip = root.add(forward.scale(.42)).subtract(side.scale(s * .15));
                        facet(root, tip, UP.scale(.13), STEEL, ore, preparing ? .76 : burst());
                    }
                }
            }
            case "sidetrack" -> {
                for (int s : BOTH) {
                    Vec3 split = actor().add(side.scale(s * .63)).add(0, .13, 0);
                    flakes(split, .58, .45, INK, ore, 4);
                }
            }
            case "masonry" -> {
                if (frame.stage().equals("windup")) return;
                double size = number("radius", 2.2);
                for (int i = 0; i < 5; i++) {
                    Vec3 direction = sweep(forward, side, 1.25664 * i + .4);
                    Vec3 edge = ground.add(direction.scale(size * .87));
                    double pull = preparing ? progress * .4 : .42 + easeOut(age / 4.1) * .52;
                    Vec3 tip = edge.lerp(ground, pull).add(0, preparing ? .06 : .55, 0);
                    facet(edge, tip, rightOf(direction).scale(.13), STEEL, ore, preparing ? .62 : burst());
                }
            }
            case "fault" -> {
                if (frame.stage().equals("windup")) return;
                double half = number("length", 12) / 2;
                for (int s : BOTH) {
                    for (int i = 0; i < 3; i++) {
                        Vec3 a = ground.add(forward.scale(s * half * (.9 - i * .28)));
                        Vec3 b = a.subtract(forward.scale(s * half * .22)).add(0, .14, 0);
                        double charge = .6 + .37 * Math.cos(age * .68 - i * 1.4);
                        stroke(a, a.lerp(b, .52).add(0, .37, 0), b, .1, 0x714FB6, ore, charge * burst());
                    }
                }
            }
        }
    }

    private void panda() {
        if (hit || after) {
            flakes(point, 1, .63, frame.skill().equals("grove") ? JADE : INK, BONE, 6);
            return;
        }
        switch (frame.skill()) {
            case "roll" -> {
                Vec3 center = actor().add(0, .61, 0);
                double rotation = age * (preparing ? .21 : .55);
                for (int s : BOTH) {
                    Vec3 axis = sweep(forward, UP, rotation + s * .8);
                    Vec3 rim = center.add(side.scale(.54 * s));
                    stroke(rim.subtract(axis.scale(.68)), rim.add(sweep(UP, forward, -rotation - s * .8).scale(.92)),
                            rim.add(axis.scale(.68)), .19, INK, s > 0 ? BONE : 0xDDBB65, .83);
                }
            }
            case "nap", "belly", "tai_chi_strike" -> {
                for (int s : BOTH) {
                    Vec3 turn = sweep(forward, side, age * .15).scale(s);
                    Vec3 rise = ground.add(turn.scale(1.19)).add(0, .14, 0);
                    Vec3 tip = ground.add(rightOf(turn).scale(.52)).add(0, .63, 0);
                    stroke(rise, rise.add(rightOf(turn).scale(1.06)), tip, .22,
                            s > 0 ? INK : BONE, 0xD4B366, .69);
                }
            }
            case "sneeze" -> {
                Vec3 snout = socket(RigSocketRegistry.MOUTH, actor().add(0, 1.16, 0));
                double reach = preparing ? .59 : number("length", 4) * easeOut(.2 + age / 4);
                for (int i = -2; i <= 2; i++) {
                    Vec3 gust = sweep(forward, side, i * .28);
                    Vec3 end = snout.add(gust.scale(reach * .79)).add(0, .17 * Math.sin(i) - .26, 0);
                    Vec3 stem = end.subtract(gust.scale(.44));
                    facet(stem, end, rightOf(gust).scale(.083), JADE, 0xB8D669, preparing ? .7 : burst());
                }
            }
            case "grove" -> {
                double radius = number("radius", 3.6);
                for (int i = 0; i < 9; i++) {
                    double life = (age * .042 + i * .378) % 1;
                    Vec3 ray = sweep(forward, side, i * 2.4 + .4 * life);
                    Vec3 leaf = ground.add(ray.scale(radius * (.91 - life * .38))).add(0, 2.12 * (1 - life), 0);
                    Vec3 end = leaf.add(rightOf(ray).scale(.42)).add(0, .11 * Math.sin(14 * life), 0);
                    facet(leaf, end, ray.scale(.084), JADE, 0xC6D575, Math.sin(Math.PI * life));
                }
            }
        }
    }

    private void rabbit() {
        if (hit || after) {
            double reach = .21 + .53 * easeOut(age / 4);
            for (int s : BOTH) {
                Vec3 tip = point.add(side.scale(s * reach)).add(0, -.14, 0);
                stroke(point.add(0, .36, 0), point.add(side.scale(s * .38)), tip, .12, BLOOD, PEACH, burst());
            }
            return;
        }
        switch (frame.skill()) {
            case "roll", "belly", "sneeze" -> {
                boolean retreat = frame.skill().equals("sneeze");
                Vec3 direction = retreat ? forward.scale(-1) : forward;
                for (int s : BOTH) {
                    Vec3 paw = actor().add(side.scale(s * .23)).add(0, .23, 0);
                    Vec3 print = paw.subtract(direction.scale(preparing ? .32 : .93)).add(0, -.105, 0);
                    stroke(paw, paw.lerp(print, .51).add(0, .21, 0), print, .11,
                            retreat ? INK : BLOOD, BONE, preparing ? .51 : burst());
                }
            }
            case "nap" -> {
                Vec3 mouth = socket(RigSocketRegistry.MOUTH, actor().add(0, .58, 0));
                for (int s : BOTH) {
                    Vec3 fang = mouth.add(side.scale(.13 * s)).add(0, .14, 0);
                    facet(fang, fang.add(forward.scale(.45)).add(0, -.29, 0), side.scale(.08), PEACH, BONE,
                            preparing ? .85 : burst());
                }
            }
            case "grove" -> {
                double half = Math.toRadians(number("angle", 65) * .5);
                double extent = preparing ? progress * .75 : number("length", 3.2) * easeOut(.23 + age / 3.1);
                for (int i = -2; i <= 2; i++) {
                    Vec3 axis = sweep(forward, side, half * i * .45);
                    Vec3 pointOfCut = ground.add(axis.scale(extent)).add(0, .53, 0);
                    Vec3 crest = pointOfCut.subtract(axis.scale(.61)).add(0, .39, 0);
                    facet(crest, pointOfCut, rightOf(axis).scale(.099), BLOOD, BONE, preparing ? .58 : burst());
                }
            }
        }
    }
}
