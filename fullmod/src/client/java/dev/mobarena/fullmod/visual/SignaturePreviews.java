package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.ClientDecoys;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.movement.MotionCurve;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Local previews for casts that resolve a second footprint inside the server effect. */
final class SignaturePreviews {
    private SignaturePreviews() {}

    private static double powder(Player player) {
        var state = SkeletonClient.state();
        return state == null || ClientStatusCounts.count(player.getId(), "break_passive") > 0 ? 0 : state.energy();
    }

    static boolean radial(GroundSkillGuide guide, JsonObject effect, Vec3 caster, double powder) {
        String type = string(effect, "type", "");
        if (SkillAimProfile.signatureReach(effect) <= 0 || type.equals("ball_lightning_arc")) return false;
        guide.circle(caster, SkillAimProfile.blastRadius(effect, powder));
        if (type.equals("mega_creeper_detonate")) guide.castRange(caster, 2.5);
        if (type.equals("dragon_perch_cataclysm")) guide.castRange(caster, 4.2);
        return true;
    }

    static boolean effect(GroundSkillGuide guide, Player player, JsonObject effect, Vec3 caster, Vec3 direction) {
        if (SkillAimProfile.signatureReach(effect) <= 0) return false;
        if (string(effect, "type", "").equals("ball_lightning_arc")) {
            double reach = SkillAimProfile.signatureReach(effect);
            projectile(guide, player, caster, caster.add(direction.scale(reach)), .9, SkillAimProfile.LIGHTNING_RADIUS, number(effect, "radius", 4.6), 0, true);
            return true;
        }
        return radial(guide, effect, caster, powder(player));
    }

    static void army(GroundSkillGuide guide, Vec3 pivot) {
        guide.circle(pivot, 3.8);
        for (int i = 0; i < 3; i++) {
            double angle = i * (2 * Math.PI / 3);
            guide.focus(pivot.add(Math.cos(angle) * 3.4, 0, Math.sin(angle) * 3.4), .25);
        }
    }

    static Vec3 mirrorEnd(Vec3 from, Vec3 focus, Vec3 fallback, double length) {
        var ray = focus.subtract(from).multiply(1, 0, 1);
        return from.add((ray.lengthSqr() > 1e-4 ? ray.normalize() : fallback).scale(length));
    }

    private static void mirror(GroundSkillGuide guide, Player player, Vec3 from, Vec3 focus, Vec3 fallback,
                               double length, double width) {
        Vec3 end = mirrorEnd(from, focus, fallback, length);
        Vec3 hit = player.level().clip(new ClipContext(from.add(0, 1.15, 0), end.add(0, 1.15, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation().add(0, -1.15, 0);
        guide.mirrorBeam(from.add(0, .045, 0), hit.add(0, .045, 0), width * .5, end.subtract(from).normalize());
    }

    static boolean ground(GroundSkillGuide guide, Player player, JsonObject skill, Vec3 caster,
                          Vec3 point, Vec3 direction, double reach, float partial) {
        if (!skill.has("effects")) return false;
        for (var entry : skill.getAsJsonArray("effects")) {
            var effect = entry.getAsJsonObject();
            switch (string(effect, "type", "")) {
                case "dragon_fireball_pool" -> projectile(guide, player, caster, point, 1, .65, 0,
                        number(effect, "radius", 3.2), false);
                case "sticky_tnt_toss" -> projectile(guide, player, caster, point, .9, .7, 0,
                        SkillAimProfile.blastRadius(effect, powder(player)), true);
                case "mirror_volley" -> {
                    double length = number(effect, "length", 9.5), width = number(effect, "width", 1.3);
                    guide.sightFrom(null);
                    guide.focus(point, .3);
                    mirror(guide, player, player.position(), point, direction, length, width);
                    for (var clone : ClientDecoys.volleyOrigins(player.getUUID(), player.position(), partial))
                        mirror(guide, player, clone, point, direction, length, width);
                }
                case "blast_jump_charge", "dragon_form_shift" -> {
                    boolean dragon = string(effect, "type", "").equals("dragon_form_shift");
                    boolean airborne = dragon && ClientRoster.ranged("ender_dragon", player.getId());
                    boolean takeoff = dragon && !airborne;
                    Vec3 end = point;
                    if (takeoff) {
                        reach = 3.6;
                        Vec3 heading = TargetCastRules.cursorHeading(caster, point);
                        end = ClientMotion.previewBlink(player, heading == null ? direction : heading, reach, true);
                    }
                    guide.sightFrom(null);
                    if (!airborne) guide.castRange(caster, dragon ? 3.3 : number(effect, "radius", 2.8));
                    float arc = dragon ? (takeoff ? .51f : .54f) : .42f * MotionCurve.DASH_TICKS / 4;
                    if (end == null || !ClientMotion.canLand(player, end, arc, true)) {
                        guide.mobility(end == null ? point : end, .44, false);
                    } else {
                        guide.line(caster, end, true);
                        if (!takeoff) guide.circle(end, airborne ? number(effect, "radius", 3.6) : 2.6);
                        guide.mobility(end, .35, true);
                    }
                }
                case "spore_mushroom_trap" -> {
                    guide.circle(point, number(effect, "radius", 2.8));
                    guide.castRange(point, 1.8);
                }
                default -> { continue; }
            }
            guide.castRange(caster, reach);
            return true;
        }
        return false;
    }

    private static void projectile(GroundSkillGuide guide, Player player, Vec3 start, Vec3 point,
                                   double height, double halfWidth, double chain, double burst, boolean attachToHost) {
        var segments = ClientArenaGeometry.contactPath(player, point, height, halfWidth, chain).segments();
        guide.sightFrom(null);
        Vec3 impact = point;
        if (!segments.isEmpty()) {
            var first = segments.getFirst();
            impact = first.to().add(0, .045 - height, 0);
            if (first.target() >= 0 && attachToHost) {
                var host = player.level().getEntity(first.target());
                if (host != null) impact = ClientArenaGeometry.groundAnchor(host, host.position()).add(0, .045, 0);
            }
            guide.channel(start, impact, halfWidth, impact.subtract(start).multiply(1, 0, 1).normalize(), true);
            if (chain > 0 && first.target() >= 0) {
                guide.castRange(impact, chain);
                for (int i = 1; i < segments.size(); i++) {
                    var hop = segments.get(i);
                    guide.line(hop.from().add(0, .045 - height, 0), hop.to().add(0, .045 - height, 0), true);
                }
            }
        }
        if (burst > 0) guide.circle(impact, burst);
    }
}
