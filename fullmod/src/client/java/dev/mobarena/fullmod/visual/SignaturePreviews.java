package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Local previews for casts that resolve a second footprint inside the server effect. */
final class SignaturePreviews {
    private SignaturePreviews() {}

    static boolean effect(GroundSkillGuide guide, JsonObject effect, Vec3 caster, Vec3 direction) {
        double reach = SkillAimProfile.signatureReach(effect);
        if (reach <= 0) return false;
        String type = string(effect, "type", "");
        if (type.equals("magic_box_fate_call")) {
            // The ally is chosen automatically. Even in solo play the phantom follows the cast heading.
            Vec3 end = caster.add(direction.scale(reach));
            guide.sightFrom(null);
            guide.allyRange(caster, 10);
            guide.line(caster, end, true);
            guide.circle(end, number(effect, "radius", 3.6));
        } else {
            guide.circle(caster, reach);
            if (type.equals("dragon_perch_cataclysm")) guide.castRange(caster, 4.2);
        }
        return true;
    }

    /** A secondary hit can only be predicted after a visible, valid first contact. */
    static void secondary(GroundSkillGuide guide, Player player, JsonObject area, JsonObject effect,
                          Vec3 caster, Vec3 direction) {
        boolean frost = string(effect, "type", "").equals("frost_tendril_spread");
        var end = caster.add(direction.scale(number(area, "length", 0)));
        var path = ClientArenaGeometry.contactPath(player, end, 1, number(area, "radius", 0), frost);
        if (path.segments().isEmpty() || path.segments().getFirst().target() < 0) return;
        var target = player.level().getEntity(path.segments().getFirst().target());
        if (target == null) return;
        Vec3 impact = ClientArenaGeometry.groundAnchor(target, target.position()).add(0, .045, 0);
        guide.sightFrom(impact.add(0, .95, 0));
        if (frost) guide.castRange(impact, number(effect, "radius", 4.8));
        else guide.cone(impact, direction, number(effect, "radius", 5), Math.acos(.42));
    }

    static boolean ground(GroundSkillGuide guide, Player player, JsonObject skill, Vec3 caster,
                          Vec3 point, Vec3 direction, double reach) {
        if (!skill.has("effects")) return false;
        for (var entry : skill.getAsJsonArray("effects")) {
            var effect = entry.getAsJsonObject();
            switch (string(effect, "type", "")) {
                case "dragon_fireball_pool" -> {
                    var path = ClientArenaGeometry.contactPath(player, point, 1, .65, false);
                    Vec3 impact = path.segments().isEmpty() ? point : path.segments().getFirst().to().add(0, -.955, 0);
                    guide.sightFrom(null);
                    guide.channel(caster, impact, .65, impact.subtract(caster).multiply(1, 0, 1).normalize(), true);
                    guide.circle(impact, number(effect, "radius", 3.2));
                }
                case "dragon_form_shift" -> {
                    boolean airborne = ClientRoster.ranged("ender_dragon", player.getId());
                    Vec3 end = point;
                    if (!airborne) {
                        reach = 3.6;
                        Vec3 heading = TargetCastRules.cursorHeading(caster, point);
                        end = ClientMotion.previewBlink(player, heading == null ? direction : heading, reach, true);
                    }
                    guide.sightFrom(null);
                    if (!airborne) guide.castRange(caster, 3.3);
                    if (end == null || !ClientMotion.canLand(player, end, airborne ? .54f : .51f, true)) {
                        guide.mobility(end == null ? point : end, .44, false);
                    } else {
                        guide.line(caster, end, true);
                        if (airborne) guide.circle(end, number(effect, "radius", 3.6));
                        guide.mobility(end, .35, true);
                    }
                }
                default -> { continue; }
            }
            guide.castRange(caster, reach);
            return true;
        }
        return false;
    }
}
