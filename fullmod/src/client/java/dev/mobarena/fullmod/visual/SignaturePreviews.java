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
                case "guardian_prism_slice" -> {
                    // Vel'Koz Q style 90-degree T-Split Prism Bolt preview: forward stem + twin perpendicular split arms at tip!
                    Vec3 stemEnd = caster.add(direction.scale(10.5));
                    Vec3 left = new Vec3(-direction.z, 0, direction.x).normalize();
                    Vec3 right = left.scale(-1);
                    guide.sightFrom(null);
                    guide.channel(caster, stemEnd, 0.52, direction, true);
                    guide.channel(stemEnd, stemEnd.add(left.scale(6.8)), 0.44, left, true);
                    guide.channel(stemEnd, stemEnd.add(right.scale(6.8)), 0.44, right, true);
                    guide.circle(stemEnd, 0.65);
                }
                case "blaze_fire_tripwire" -> {
                    // Blaze W: perpendicular 5.5m twin-pillar fire-fence bar at cursor within 9m!
                    Vec3 aim = point.subtract(caster).multiply(1, 0, 1);
                    Vec3 fwd = aim.lengthSqr() > 1e-4 ? aim.normalize() : direction;
                    Vec3 perp = new Vec3(-fwd.z, 0, fwd.x).normalize();
                    Vec3 postA = point.add(perp.scale(-2.75));
                    Vec3 postB = point.add(perp.scale(2.75));
                    guide.sightFrom(null);
                    guide.channel(postA, postB, 0.36, perp, false);
                    guide.circle(postA, 0.42);
                    guide.circle(postB, 0.42);
                }
                case "cave_wall_tripwire" -> {
                    // Cave Spider E (Venom Web Box): stealth trap trigger zone (2.4m) + inner venom sac!
                    guide.sightFrom(null);
                    guide.circle(point, 2.4);
                    guide.circle(point, 0.55);
                }
                case "ghast_artillery_ritual" -> {
                    // Ghast R: Exact 1:1 planar range circle matching area.range (20.0m) + 2.8m mortar target reticle!
                    double maxRange = reach > 0 ? reach : 20.0;
                    guide.sightFrom(null);
                    guide.artilleryRange(caster, maxRange);
                    if (point != null) {
                        Vec3 delta = point.subtract(caster).multiply(1, 0, 1);
                        Vec3 clamped = delta.length() > maxRange
                                ? caster.add(delta.normalize().scale(maxRange)) : point;
                        guide.circle(clamped, 2.8);
                        guide.circle(clamped, 0.9);
                    }
                    return true;
                }
                case "evoker_command_charge" -> {
                    // Evoker Q: show live soldier-to-cursor charge vectors from every active Vex soldier!
                    guide.sightFrom(null);
                    var soldiers = NativeSkillScenes.attachedPositions(player.getId(), "visual:v23_evoker_soldier");
                    if (soldiers.isEmpty()) {
                        guide.circle(point, 1.4);
                    } else {
                        for (int i = 0; i < soldiers.size(); i++) {
                            Vec3 sPos = soldiers.get(i);
                            Vec3 dest = point.add((i - (soldiers.size() - 1) * 0.5) * 1.1, 0, 0);
                            guide.line(sPos, dest, true);
                            guide.circle(sPos, 0.55);
                        }
                        guide.circle(point, 1.4);
                    }
                }
                case "evoker_jaw_intersect" -> {
                    // Evoker E: show caster-to-soldier fang lines (or 10m solo line if no soldiers)
                    guide.sightFrom(null);
                    var soldiers = NativeSkillScenes.attachedPositions(player.getId(), "visual:v23_evoker_soldier");
                    if (soldiers.isEmpty()) {
                        guide.channel(caster, caster.add(direction.scale(10.0)), 0.75, direction, true);
                    } else {
                        for (Vec3 sPos : soldiers) {
                            Vec3 dir = sPos.subtract(caster).multiply(1, 0, 1);
                            guide.channel(caster, sPos, 0.75, dir.lengthSqr() > 1e-4 ? dir.normalize() : direction, false);
                            guide.circle(sPos, 0.65);
                        }
                    }
                }
                case "bee_pollen_shield" -> {
                    // Bee E: 6.0m ally-dash / self-shield indicator (no misleading 3.4m flower circle!)
                    reach = 6.0;
                    guide.sightFrom(null);
                    net.minecraft.world.entity.player.Player nearestAlly = null;
                    double bestSq = 6.0 * 6.0;
                    for (var other : player.level().players()) {
                        if (other == player || !other.isAlive() || other.isSpectator() || !player.isAlliedTo(other)) continue;
                        double d2 = other.position().distanceToSqr(caster);
                        if (d2 <= 6.0 * 6.0) {
                            double curSq = other.position().distanceToSqr(point);
                            if (nearestAlly == null || curSq < bestSq) { bestSq = curSq; nearestAlly = other; }
                        }
                    }
                    if (nearestAlly != null) {
                        guide.line(caster, nearestAlly.position(), true);
                        guide.circle(nearestAlly.position(), 1.15);
                    } else {
                        guide.circle(caster, 1.35);
                    }
                }
                case "dragon_fireball_pool" -> {
                    var path = ClientArenaGeometry.contactPath(player, point, 1, .65, false);
                    Vec3 impact = path.segments().isEmpty() ? point : path.segments().getFirst().to().add(0, -.955, 0);
                    guide.sightFrom(null);
                    guide.channel(caster, impact, .65, impact.subtract(caster).multiply(1, 0, 1).normalize(), true);
                    guide.circle(impact, number(effect, "radius", 1.6));
                }
                case "dragon_form_shift" -> {
                    boolean airborne = ClientRoster.ranged("ender_dragon", player.getId());
                    var st = dev.mobarena.fullmod.client.SkeletonClient.state();
                    int eRank = Math.clamp(st != null ? st.e() : 1, 1, 5);
                    reach = airborne ? (5.2 + (eRank - 1) * 1.3) : (3.6 + (eRank - 1) * 0.45);
                    Vec3 end = point;
                    if (!airborne) {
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
