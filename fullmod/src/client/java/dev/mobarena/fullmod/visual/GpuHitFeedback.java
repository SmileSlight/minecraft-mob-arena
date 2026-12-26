package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.ShieldFit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Confirmed fragments, shields and benefit streams share the native 8192-face frame budget. */
final class GpuHitFeedback {
    private record CooldownPulse(int actor, int beneficiary, String skill, long tick) {}
    private GpuHitFeedback() {}

    static void draw(GpuSkillFx.Geometry geometry, long ignoredVisualTime, float partial) {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null) return;
        long now = MatchClient.visualNanos(System.nanoTime());
        int budget = Math.min(geometry.limit, geometry.quads.size() + 512);
        int previousLimit = geometry.limit;
        geometry.limit = budget;
        var refunds = new java.util.HashSet<CooldownPulse>();
        for (var visual : ClientHitFeedback.visuals()) {
            if (geometry.quads.size() >= budget) break; // Do not transform CPU vertices beyond the shared limit.
            FeedbackPackets.Event event = visual.event();
            if (BeeStingVisuals.matches(event.hero(),event.skill()) && (event.kind().equals("hit")
                    || event.kind().equals("resource") || event.kind().equals("control"))) continue;
            double progress = visual.progress(now);
            if (progress >= 1 || !ClientHitFeedback.visible(event, client)) continue;
            Vec3 floor = new Vec3(event.x(), event.y() + .024, event.z());
            if (floor.distanceToSqr(geometry.eye) > 64 * 64 || !CombatVisibility.region(client, floor)) continue;
            boolean strike = event.kind().equals("hit") || event.kind().equals("landing") || event.kind().equals("wall_slam");
            // ClientHitFeedback.visible has already checked the UUID and visibility of both actors.
            SkinEffects.source(strike ? ClientHitFeedback.entity(client, event.actor(), event.actorUuid()) : null);
            float alpha = (float)Math.min(1, (1 - progress) * 2.3);
            Entity target = ClientHitFeedback.entity(client, event.target(), event.targetUuid());
            Vec3 contact = target == null ? floor.add(0, .65, 0)
                    : target.getPosition(partial).add(0, Math.min(1.5, target.getBbHeight() * .55), 0);
            var style = PageCombatFeedback.style(visual);
            if (!style.isEmpty()) PageCombatFeedback.contact(geometry,visual,style,floor,progress,partial);
            if (ClientHitFeedback.gain(event)) {
                if (!style.isEmpty() && event.kind().equals("cooldown")
                        && !refunds.add(new CooldownPulse(event.actor(),event.beneficiary(),event.skill(),event.tick()))) continue;
                if (event.amount() > 0 && visual.profile().benefitReturnVfx().enabled()) benefit(geometry, visual, floor, progress, alpha, partial);
                else if (event.amount() < 0) drain(geometry, floor, progress, alpha);
                continue;
            }
            if (event.kind().equals("shield_absorb") || event.kind().equals("shield_break") || event.kind().equals("block")) {
                if (event.kind().equals("block")) parry(geometry, event, contact, progress, alpha);
                else if (target instanceof LivingEntity living && living.isAlive())
                    shield(geometry, event, living, partial, progress, alpha);
                continue;
            }
            if (strike) {
                int color = "wither_skeleton".equals(event.hero())
                        ? alpha(0xFFFF4500, alpha)
                        : alpha(ClientHitFeedback.color(visual.profile().groundAnchor().color()), alpha);
                hit(geometry, visual, contact, progress, color);
                if (style.isEmpty() && (!event.basic() || !event.tier().equals("light"))) anchor(geometry, visual, floor, progress, color);
            }
            if (style.isEmpty() && event.kind().equals("control")) {
                int color = alpha(0xffb9d9ee, alpha * .65f);
                // A bounded floor glyph uses the packet's actual floor anchor, without guessing a status.
                double width = .22 + Math.sin(progress * Math.PI) * .12;
                Vec3 side = new Vec3(width, 0, 0), forward = new Vec3(0, 0, width);
                geometry.line(floor.subtract(side), floor.add(side), .018, color);
                geometry.line(floor.subtract(forward), floor.add(forward), .018, color);
            }
        }
        SkinEffects.clear();
        geometry.limit = previousLimit;
    }

    private static void hit(GpuSkillFx.Geometry g, ClientHitFeedback.Visual visual, Vec3 at, double p, int color) {
        var event = visual.event();
        String material = visual.profile().archetype();
        double strength = ClientHitFeedback.strength(event);
        int count = event.basic() ? 3 : 5 + (int)(strength * 3);
        double spread = .16 + strength * .24;
        Vec3 incoming = new Vec3(event.dx(), 0, event.dz());
        if (incoming.lengthSqr() < .0001) incoming = new Vec3(0, 0, 1);
        Vec3 forward = incoming.normalize(), side = new Vec3(-forward.z, 0, forward.x);
        if (event.basic() && event.kind().equals("hit") && p < .76 && g.eye.distanceToSqr(at) < 36 * 36) {
            basicContact(g, event, at, forward, side, p / .76, strength);
        }
        if (event.kind().equals("hit")) SkinEffects.contact(g, at, forward, side, p, color);
        for (int i = 0; i < count && g.quads.size() < g.limit; i++) {
            double angle = event.id() * .73 + i * 2.39996;
            Vec3 ray = forward.scale(.35 + Math.cos(angle) * .42).add(side.scale(Math.sin(angle)))
                    .add(0, .28 + (i % 3) * .21, 0).normalize();
            Vec3 tip = at.add(ray.scale(.025 + p * spread)).add(0, -.20 * p * p, 0);
            switch (material) {
                case "heavy" -> chip(g, tip, ray, .045 * (1 - p) + .012, color);
                case "tidal" -> {
                    Vec3 a = tip.subtract(ray.scale(.035)), b = tip.add(ray.scale(.035));
                    g.line(a, b, .022 * (1 - p) + .006, color);
                }
                case "elastic" -> {
                    Vec3 a = tip.subtract(ray.scale(.06 * (1 - p)));
                    g.line(a, tip, .026 * (1 - p) + .007, color);
                }
                case "explosive" -> g.line(tip.subtract(ray.scale(.055 + strength * .05)), tip, .013, color);
                case "shooter" -> g.line(tip.subtract(ray.scale(.055)), tip, .009, color);
                default -> {
                    // A narrow cut and small fragments keep a sword impact distinct from a large area ring.
                    g.line(tip.subtract(side.scale(.045)), tip.add(side.scale(.045)), .012, color);
                }
            }
        }
    }

    /** Only a confirmed hit receives a material response. No screen-centred flash on an ordinary swing. */
    private static void basicContact(GpuSkillFx.Geometry g, FeedbackPackets.Event event, Vec3 at,
                                     Vec3 forward, Vec3 side, double time, double strength) {
        double reach = (.11 + .16 * strength) * HeroVfxPrimitives.easeOut(time);
        double opacity = (1 - time * time) * .84;
        int color = HeroVfxPrimitives.tint(GpuSkillFx.palette(event.hero()), opacity);
        Vec3 center = at.subtract(forward.scale(.17 - reach * .55));
        double slope = (event.serial() & 1) == 0 ? 1 : -1;
        switch (event.hero()) {
            case "skeleton", "stray", "pillager", "piglin", "spider_jockey", "bee" -> {
                // A brief pin and two split vanes retain the incoming projectile's actual heading.
                Vec3 head = center.add(forward.scale(reach));
                Vec3 tail = center.subtract(forward.scale(.13 * (1 - time)));
                g.line(tail, head, .014, color);
                for (int sign = -1; sign <= 1; sign += 2) {
                    Vec3 fin = head.subtract(forward.scale(reach * .7)).add(side.scale(reach * sign * .55));
                    g.surface(head, tail, fin.add(0, .052, 0), fin, color, 1);
                }
            }
            case "spider", "cave_spider", "zombie", "killer_rabbit", "enderman", "phantom" -> {
                // Claw marks alternate their tilt on successive swipes.
                Vec3 slopeAxis = side.scale(.86).add(0, slope * .5, 0);
                for (int i = -1; i <= 1; i++) {
                    Vec3 origin = center.add(0, i * .067, 0);
                    Vec3 cut = slopeAxis.scale(reach * (i == 0 ? 1.12 : .85));
                    g.line(origin.subtract(cut), origin.add(cut), .008 + .011 * (1 - time), color);
                }
            }
            case "slime", "magma_cube", "drowned", "guardian", "elder_guardian", "ghast", "blaze",
                 "wither", "ender_dragon", "creeper", "charged_creeper" -> {
                for (int i = 0; i < 3; i++) {
                    Vec3 ray = side.scale(i - 1).add(forward.scale(.55)).add(0, i == 1 ? 1 : .42, 0);
                    Vec3 drop = center.add(ray.scale(reach)).add(0, .11 * Math.sin(time * Math.PI) - .11 * time * time, 0);
                    g.line(drop.subtract(ray.scale(.045)), drop, .013 + .011 * (1 - time), color);
                }
            }
            case "wither_skeleton" -> {
                // Crisp 0.12s (2-3 frame) diagonal molten orange-red X-cross spark + 3 tiny flying sparks at target hit point!
                if (time > 0.68) return;
                double k = time / 0.68;
                double fade = (1.0 - k * k) * 0.98;
                double cutLen = (.34 + .36 * strength) * HeroVfxPrimitives.easeOut(k);
                double crossLen = cutLen * 0.68;
                Vec3 slashAxis = side.scale(.74).add(0, slope * .67, 0).normalize();
                Vec3 crossAxis = side.scale(.67).add(0, -slope * .74, 0).normalize();
                // Primary diagonal slash
                Vec3 heel = center.subtract(slashAxis.scale(cutLen));
                Vec3 tip = center.add(slashAxis.scale(cutLen));
                g.line(heel, tip, 0.062 * (1.0 - 0.55 * k), HeroVfxPrimitives.tint(0x5C1108, fade * 0.88));
                g.line(heel, tip, 0.032 * (1.0 - 0.50 * k), HeroVfxPrimitives.tint(0xFF4500, fade * 0.98));
                g.line(heel.lerp(tip, 0.16), tip.lerp(heel, 0.16), 0.012 * (1.0 - 0.45 * k),
                        HeroVfxPrimitives.tint(0xFFF3CC, fade * 0.95));
                // Shorter perpendicular cross spark
                Vec3 cHeel = center.subtract(crossAxis.scale(crossLen));
                Vec3 cTip = center.add(crossAxis.scale(crossLen));
                g.line(cHeel, cTip, 0.044 * (1.0 - 0.55 * k), HeroVfxPrimitives.tint(0x5C1108, fade * 0.80));
                g.line(cHeel, cTip, 0.024 * (1.0 - 0.50 * k), HeroVfxPrimitives.tint(0xFF7B00, fade * 0.96));
                // 3 crisp tiny fast-flying orange-gold sparks
                for (int i = 0; i < 3; i++) {
                    double spreadA = (i - 1) * 0.55;
                    Vec3 ray = slashAxis.scale(slope > 0 ? 0.95 : -0.95)
                            .add(forward.scale(0.40 + 0.18 * i)).add(0, 0.22 + spreadA * 0.55, 0).normalize();
                    Vec3 spTip = center.add(ray.scale(0.18 + cutLen * (0.88 + 0.22 * i)));
                    g.line(spTip.subtract(ray.scale(0.20 * (1.0 - 0.45 * k))), spTip,
                            0.018, HeroVfxPrimitives.tint(i == 1 ? 0xFF7B00 : 0xFF4500, fade * 0.95));
                    g.line(spTip.subtract(ray.scale(0.05)), spTip,
                            0.010, HeroVfxPrimitives.tint(0xFFF3CC, fade * 0.90));
                }
            }
            default -> {
                Vec3 edge = side.scale(.75).add(0, slope * .66, 0);
                Vec3 tip = center.add(edge.scale(reach));
                Vec3 heel = center.subtract(edge.scale(reach));
                g.surface(heel, center.add(0, .045, 0), tip, center.add(0, -.045, 0), color, 2);
                g.line(heel, tip, .014, HeroVfxPrimitives.tint(0xFFF3D5, opacity * .86));
            }
        }
    }

    private static void anchor(GpuSkillFx.Geometry g, ClientHitFeedback.Visual visual, Vec3 floor, double p, int color) {
        var anchor = visual.profile().groundAnchor();
        if (anchor.type().equals("none") || anchor.decalDurationMs() == 0) return;
        double radius = Math.min(.8, (.16 + p * .31) * anchor.radiusScale());
        Vec3 front = new Vec3(visual.event().dx(), 0, visual.event().dz());
        if (front.lengthSqr() < .001) front = new Vec3(0, 0, 1);
        front = front.normalize();
        Vec3 side = new Vec3(-front.z, 0, front.x);
        if (!visual.event().kind().equals("wall_slam") && (anchor.type().equals("shockwave_ring") || anchor.type().equals("control_ring"))) {
            // This is a contact-size broken footprint, bounded well below one block.
            for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
                double a = i * Math.PI / 4, b = a + .40;
                Vec3 from = floor.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
                Vec3 to = floor.add(Math.cos(b) * radius, 0, Math.sin(b) * radius);
                g.line(from, to, .013, alpha(color, .3f));
            }
            return;
        }
        if (!visual.event().kind().equals("wall_slam") && anchor.type().equals("dust")) {
            for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                double a = i * 2.39996;
                Vec3 ray = new Vec3(Math.cos(a), .18, Math.sin(a));
                chip(g, floor.add(ray.scale(radius)), ray, .025 * (1 - p) + .006, alpha(color, .35f));
            }
            return;
        }
        // Three interrupted contact streaks make a floor anchor without obscuring aim or range geometry.
        for (int i = -1; i <= 1 && g.quads.size() < g.limit; i++) {
            Vec3 end = floor.add(front.scale(radius * (.7 + i * .12))).add(side.scale(i * radius * .62));
            g.line(floor.add(front.scale(.06)).add(side.scale(i * .06)), end, anchor.type().equals("crack") ? .014 : .023,
                    alpha(color, .4f));
        }
    }

    // Feedback follows the struck side as the recipient moves. Work in the same local
    // sphere as the shield so the ripple stays on long mounts and tilted bodies.
    private static void shield(GpuSkillFx.Geometry g, FeedbackPackets.Event event, LivingEntity target,
                               float partial, double p, float opacity) {
        var fit = ShieldFit.of(target, partial);
        Vec3 eye = ShieldSurface.local(fit, g.eye.subtract(fit.center()));
        if (eye.lengthSqr() < 1.2) return;
        Vec3 incoming = new Vec3(-event.dx(), 0, -event.dz());
        Vec3 normal = incoming.lengthSqr() < .001 ? eye.normalize() : ShieldSurface.local(fit, incoming).normalize();
        Vec3 side = (Math.abs(normal.y) < .97 ? new Vec3(0,1,0) : new Vec3(1,0,0)).cross(normal).normalize();
        Vec3 up = normal.cross(side);
        int rgb = ClientHitFeedback.shieldColor(event.shield());
        if (event.kind().equals("shield_break")) {
            for (int i = 0; i < 12 && g.quads.size() < g.limit; i++) {
                double a = i * 2.39996;
                Vec3 n = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                Vec3 ray = ShieldSurface.world(fit, n.add(normal.scale(.58))).normalize();
                Vec3 at = fit.center().add(ShieldSurface.world(fit, normal.add(n.scale(.22)).normalize().scale(1.06)))
                        .add(ray.scale(p * (.58 + .12 * (i % 4)))).add(0, -.22 * p * p, 0);
                g.line(at, at.add(ray.scale(.025 + .14 * (1 - p))), .006 + .018 * (1 - p),
                        alpha(i % 3 == 0 ? 0xffffffff : rgb, opacity));
            }
            return;
        }
        if (g.limit - g.quads.size() < 20) return;
        double arc = .06 + .64 * (1 - (1-p)*(1-p));
        Vec3 center = fit.center().add(ShieldSurface.world(fit, normal).scale(1.04 * Math.cos(arc)));
        Vec3 x = ShieldSurface.world(fit, side).scale(1.04 * Math.sin(arc));
        Vec3 y = ShieldSurface.world(fit, up).scale(1.04 * Math.sin(arc));
        Vec3 prev = center.add(x);
        for (int i = 1; i <= 20; i++) {
            double a = i * Math.PI / 10;
            Vec3 point = center.add(x.scale(Math.cos(a))).add(y.scale(Math.sin(a)));
            g.line(prev, point, .01 + .032 * (1-p), alpha(rgb, (float)(opacity * (1-p))));
            prev = point;
        }
    }

    private static void parry(GpuSkillFx.Geometry g, FeedbackPackets.Event event, Vec3 center, double p, float opacity) {
        Vec3 incoming = new Vec3(event.dx(), 0, event.dz());
        if (incoming.lengthSqr() < .001) incoming = new Vec3(0, 0, 1);
        incoming = incoming.normalize();
        Vec3 side = new Vec3(-incoming.z, 0, incoming.x);
        Vec3 surface = center.subtract(incoming.scale(.34));
        int sparkCore = alpha(0xfffff2b8, opacity);
        int sparkRim = alpha(0xff8effda, opacity * 0.92f);
        double rad = 0.36 + p * 0.58;
        Vec3 up = new Vec3(0, rad * 0.95, 0), horizontal = side.scale(rad * 0.88);
        g.line(surface.add(up), surface.add(horizontal), .048 * (1 - 0.4 * p), sparkRim);
        g.line(surface.add(horizontal), surface.subtract(up), .048 * (1 - 0.4 * p), sparkRim);
        g.line(surface.subtract(up), surface.subtract(horizontal), .048 * (1 - 0.4 * p), sparkRim);
        g.line(surface.subtract(horizontal), surface.add(up), .048 * (1 - 0.4 * p), sparkRim);
        for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
            double ang = i * (Math.PI * 0.25) + 0.22;
            Vec3 ray = side.scale(Math.cos(ang)).add(0, Math.sin(ang), 0).subtract(incoming.scale(0.32)).normalize();
            Vec3 from = surface.add(ray.scale(0.08 + p * 0.28));
            Vec3 to = surface.add(ray.scale(0.34 + p * 0.82));
            g.line(from, to, .034 * (1 - p) + .010, (i & 1) == 0 ? sparkCore : sparkRim);
        }
    }

    private static void benefit(GpuSkillFx.Geometry g, ClientHitFeedback.Visual visual, Vec3 floor, double p, float opacity, float partial) {
        var client = Minecraft.getInstance(); var event = visual.event();
        Entity beneficiary = ClientHitFeedback.entity(client, event.beneficiary(), event.beneficiaryUuid());
        if (beneficiary == null) return;
        Vec3 chest = beneficiary.getPosition(partial).add(0, Math.min(1.4, beneficiary.getBbHeight() * .68), 0);
        Vec3 from = floor.add(0, .5, 0);
        int rgb = event.kind().equals("resource") ? 0xff83cfff : event.kind().equals("cooldown") ? 0xffffda75
                : ClientHitFeedback.color(visual.profile().benefitReturnVfx().color());
        var style = PageCombatFeedback.style(visual);
        if (!style.isEmpty()) rgb = 0xff000000 | PageSkillMaterials.roleColor(style,"benefit",rgb);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double phase = Math.clamp(p * 1.32 - i * .085, 0, 1);
            Vec3 at = from.lerp(chest, phase).add(0, Math.sin(phase * Math.PI) * .42, 0);
            Vec3 tail = from.lerp(chest, Math.max(0, phase - .06)).add(0, Math.sin(Math.max(0, phase - .06) * Math.PI) * .42, 0);
            g.line(tail, at, .023 - i * .003, alpha(rgb, opacity));
        }
    }

    private static void drain(GpuSkillFx.Geometry g, Vec3 floor, double p, float opacity) {
        for (int i = 0; i < 5 && g.quads.size() < g.limit; i++) {
            double angle = i * 2.39996;
            Vec3 ray = new Vec3(Math.cos(angle), .7, Math.sin(angle));
            chip(g, floor.add(0, .6, 0).add(ray.scale(p * .35)), ray, .028, alpha(0xff8c86e8, opacity));
        }
    }

    private static void chip(GpuSkillFx.Geometry g, Vec3 at, Vec3 direction, double size, int color) {
        Vec3 side = direction.cross(g.eye.subtract(at)).normalize().scale(size);
        if (side.lengthSqr() < .00001) side = new Vec3(size, 0, 0);
        Vec3 up = direction.normalize().scale(size * 1.4);
        g.ribbon(at.subtract(side), at.add(up), at.add(side), at.subtract(up), color);
    }

    private static int alpha(int color, float opacity) {
        return Math.clamp((int)(((color >>> 24) & 255) * opacity), 0, 255) << 24 | color & 0xffffff;
    }
}
