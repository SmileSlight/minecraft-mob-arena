package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.AutoTargetRules;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Every shot resolves against current server entities, visibility, teams, obstruction and effective range. */
public final class ServerAutoTarget {
    private ServerAutoTarget() {}

    public static boolean hostile(ServerPlayer owner, LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy") && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, target))
                && (target instanceof ServerPlayer || AutoTargetRules.monsterOrDummy(target)
                || target instanceof Mob mob && mob.getTarget() == owner || ArenaStatuses.hasFrom(target, "enderman_offended_060", owner)
                || MatchUnits.objective(target) || ArenaSummons.owner(target) != null);
    }

    public static boolean visible(ServerPlayer owner, LivingEntity target) {
        return visible(owner, target, false);
    }
    private static boolean visible(ServerPlayer owner, LivingEntity target, boolean crossLayers) {
        return target != null && hostile(owner, target) && visibleUnit(owner, target, crossLayers);
    }

    /** A manually clicked combat target may be a neutral mob. Nearby neutral mobs are never auto-acquired. */
    static boolean selectableForBasic(ServerPlayer owner, LivingEntity target) {
        return target != null && ArenaCombat.target(owner, target)
                && (!target.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, target))
                && visibleUnit(owner, target, false);
    }

    private static boolean visibleUnit(ServerPlayer owner, LivingEntity target, boolean crossLayers) {
        return target.level() == owner.level()
                && owner.level().hasChunkAt(target.blockPosition())
                && (!ArenaGeometry.usePlanar(owner) || crossLayers || ArenaCombatLayers.same(owner, target))
                && CombatVision.entity(owner, target)
                && hasSight(owner, target);
    }
    private static boolean hasSight(ServerPlayer owner, LivingEntity target) {
        Vec3 from = owner.getEyePosition(), to = ArenaGeometry.actorCenter(owner, target);
        return loadedLine(owner, from, to) && ArenaFields.sight(owner, from, to);
    }

    private static boolean loadedLine(ServerPlayer owner, Vec3 from, Vec3 to) {
        int steps = Math.max(1, (int)Math.ceil(from.distanceTo(to) / 4));
        for (int i = 0; i <= steps; i++) if (!owner.level().hasChunkAt(BlockPos.containing(from.lerp(to, i / (double)steps)))) return false;
        return true;
    }

    private static List<LivingEntity> candidates(ServerPlayer owner, double range, boolean crossLayers) {
        var position = owner.position();
        var box = ArenaGeometry.usePlanar(owner) ? ArenaGeometry.searchBox(owner, position, position, Math.clamp(range, 0, 64))
                : owner.getBoundingBox().inflate(Math.clamp(range, 0, 64));
        var found = owner.level().getEntitiesOfClass(LivingEntity.class, box,
                target -> ArenaGeometry.centerInRange(owner, target, range, crossLayers) && visible(owner, target, crossLayers));
        found.sort(Comparator.<LivingEntity, Boolean>comparing(target -> !(target instanceof ServerPlayer))
                .thenComparingDouble(target -> ArenaGeometry.centerDistanceSqr(owner, target)).thenComparingInt(LivingEntity::getId));
        return found.size() <= 64 ? found : found.subList(0, 64);
    }

    public static LivingEntity nearest(ServerPlayer owner, double range) {
        return candidates(owner, range, false).stream().findFirst().orElse(null);
    }

    /** Legacy held attacks track the player's aim while the button stays pressed. */
    public static Vec3 direction(ServerPlayer owner) {
        return face(owner, ServerAimIntent.direction(owner));
    }

    private static Vec3 face(ServerPlayer owner, Vec3 direction) {
        if (direction != null && direction.lengthSqr() > .00001) {
            owner.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
            owner.setXRot((float)-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
        }
        return direction;
    }

    public static Vec3 skillDirection(ServerPlayer owner, int index) {
        if (!AutoAimControl.enabled(owner)) return ServerAimIntent.direction(owner);
        var combat = ArenaServer.combat(owner);
        if (combat == null || index < 0 || index > 3) return null;
        String id = combat.skills().activeSkill(index);
        if (id == null) return ServerAimIntent.direction(owner);
        var skill = obj(obj(combat.hero, "skills"), id);
        if (skill.size() == 0) return ServerAimIntent.direction(owner);
        if (!offensive(skill) || TargetCastRules.freeTakeoff(skill)) return ServerAimIntent.direction(owner);
        var area = skill.has("charge") ? SkillAimProfile.chargedArea(skill, 0) : obj(skill, "area");
        boolean crossLayers = bool(area, "crossLayers", false);
        String anchor = str(area, "anchor", "lock");
        double range = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
        if (anchor.equals("projectile")) range = num(area, "speed", .8) * Math.max(0, num(area, "duration", 1) - 1) + num(area, "radius", 0);
        double landingDistance = TargetCastRules.landingDistance(skill);
        if (anchor.equals("follow") || anchor.equals("fixed"))
            range = SkillAimProfile.fieldReach(skill, area);
        var movement = obj(skill, "travel");
        double sweep = movement.has("tideDistance")
                ? DrownedTideRules.distance(skill, combat.skills().tideReady(ArenaServer.now(owner)))
                : SkillAimProfile.sweepDistance(skill, area);
        if (sweep > 0) range = sweep + num(area, "radius", 0);
        if (anchor.equals("path")) range = SkillAimProfile.pathReach(area);
        for (var row : arr(skill, "effects")) {
            if (str(row.getAsJsonObject(), "type", "").equals("ball_lightning_arc")) {
                anchor = "lightning";
                range = SkillAimProfile.signatureReach(row.getAsJsonObject());
                break;
            }
            double punch = SkillAimProfile.punchReach(row.getAsJsonObject());
            if (punch > 0) {
                anchor = "punch";
                range = punch;
                break;
            }
            double reach = TargetCastRules.missileRange(row.getAsJsonObject());
            if (reach > 0 && !anchor.equals("ground")) {
                anchor = "projectile";
                range = reach;
                break;
            }
        }
        double allowance = anchor.equals("lightning")
                ? SkillAimProfile.LIGHTNING_RADIUS + dev.mobarena.fullmod.data.CombatRadii.MAX_RADIUS : 1;
        for (var target : candidates(owner, Math.clamp(range + allowance, .1, 64), crossLayers)) {
            if (!condition(owner, target, obj(skill, "condition"))) continue;
            Vec3 center = ArenaGeometry.actorCenter(owner, target);
            if (anchor.equals("ground")) {
                Vec3 direction = groundDirection(owner, target, area, range);
                if (direction != null) return direction;
            } else {
                double height = anchor.equals("lightning") ? .9 : SkillAimProfile.rayHeight(area, owner.getEyeHeight());
                Vec3 from = owner.position().add(0, height, 0), delta = center.subtract(from);
                if (delta.lengthSqr() < .000001 || !ArenaFields.sight(owner, from, center)) continue;
                if (anchor.equals("path")) {
                    Vec3 direction = pathDirection(owner, target, area, from);
                    if (direction != null) return direction;
                    continue;
                }
                if (anchor.equals("lightning")) {
                    if (SkillAimProfile.lightningContact(range, ArenaRadii.hit(target), delta.horizontalDistanceSqr()))
                        return delta.multiply(1, 0, 1).normalize();
                } else if (anchor.equals("punch")) {
                    if (delta.horizontalDistanceSqr() <= range * range) return delta.multiply(1, 0, 1).normalize();
                } else if (area.has("advance")) {
                    if (SkillShapeGeometry.advanceCanHit(area, owner.position(), target.position(), ArenaRadii.hit(target))) return delta.multiply(1, 0, 1).normalize();
                } else if (anchor.equals("follow") || anchor.equals("fixed")) {
                    Vec3 facing = SkillShapeGeometry.facingForArm(area, delta.multiply(1, 0, 1).normalize());
                    if (sweep > 0) {
                        Vec3 end = ServerMotion.previewTravel(owner, facing, sweep, (float)num(movement, "arc", .45));
                        if (DrownedTideRules.canReach(owner.position(), end, target.position(), num(area, "radius", 0))) return facing;
                        continue;
                    }
                    double surface = ArenaCombatLayers.surface(owner);
                    if (area.has("forwardOffset")) {
                        from = ArenaFields.origin(owner, area, target, facing);
                        if (from == null || !ArenaFields.sight(owner, from.add(0, .15, 0), center)) continue;
                    }
                    if (landingDistance > 0) {
                        boolean bite = CaveSpiderBite.matches(combat.heroId, id);
                        double travel = bite ? V9RoleCRuntime.biteDistance(owner, facing, landingDistance) : landingDistance;
                        float arc = (float)num(obj(skill, "travel"), "arc", .45);
                        from = TargetCastRules.cursorLanding(skill)
                                ? ServerMotion.landingPoint(owner, TargetCastRules.landingPoint(skill, owner.position(), target.position()), arc)
                                : ServerMotion.previewTravel(owner, facing, travel, arc);
                        if (from == null && bite) from = owner.position();
                        if (from == null || !ArenaFields.sight(owner, from.add(0, .35, 0), center)) continue;
                        surface = ArenaCombatLayers.floor(owner, from);
                    }
                    if (ArenaFields.inside(owner, area, from, from, facing, target, surface))
                        return facing;
                } else {
                    boolean lock = anchor.equals("lock");
                    boolean inRange = ArenaGeometry.usePlanar(owner) && lock
                            ? ArenaGeometry.centerInRange(owner, target, range, crossLayers) : delta.length() <= range + .7;
                    if (inRange && (!lock || firstActor(owner, target, owner.getEyePosition(), center, .15, crossLayers)))
                        return ArenaGeometry.usePlanar(owner) ? delta.multiply(1, 0, 1).normalize() : delta.normalize();
                }
            }
        }
        return ServerAimIntent.direction(owner);
    }

    private static boolean offensive(JsonObject skill) {
        return arr(skill, "effects").asList().stream().anyMatch(row -> {
            var effect = row.getAsJsonObject();
            return List.of("enemy", "target").contains(str(effect, "target", "self")) && !str(effect, "type", "").equals("visual")
                    || str(effect, "type", "").equals("object") || SkillAimProfile.punchReach(effect) > 0
                    || str(effect, "type", "").equals("ball_lightning_arc") || SkillAimProfile.offensiveField(effect);
        });
    }

    /** Quick auto-cast competes only with a real legal target. An empty search leaves the cursor intact. */
    static Vec3 groundPoint(ServerPlayer owner, JsonObject skill) {
        if (!offensive(skill)) return null;
        JsonObject area = obj(skill, "area");
        boolean landing = TargetCastRules.cursorLanding(skill);
        double range = landing ? TargetCastRules.landingDistance(skill) + num(area, "radius", 0) : num(area, "range", 10);
        for (var target : candidates(owner, range + 1, bool(area, "crossLayers", false))) {
            if (!condition(owner, target, obj(skill, "condition"))) continue;
            Vec3 foot = groundAimFoot(owner, new Vec3(target.getX(), ArenaCombatLayers.surface(target), target.getZ()), area);
            Vec3 ground = landing ? ServerMotion.landingPoint(owner, TargetCastRules.landingPoint(skill, owner.position(), foot),
                    (float)num(obj(skill, "travel"), "arc", .45))
                    : ArenaFields.cursorGround(owner, foot, range, ArenaCombatLayers.surface(owner), bool(area, "crossLayers", false));
            if (ground != null && CombatVision.region(owner, ground)
                    && ArenaFields.inside(owner, area, ground, ground, foot.subtract(owner.position()), target, ArenaCombatLayers.floor(owner, ground)))
                return ground;
        }
        return null;
    }

    private static boolean firstActor(ServerPlayer owner, LivingEntity target, Vec3 from, Vec3 to, double radius, boolean crossLayers) {
        boolean planar = ArenaGeometry.usePlanar(owner);
        double margin = planar ? 0 : radius;
        double targetHit = ArenaGeometry.contactFraction(owner, target, from, to, margin, true);
        return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, to, margin),
                entity -> entity != target && ArenaFields.recipient(owner, entity, "enemy")
                        && (!planar || (!entity.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, entity)) && CombatVision.entity(owner, entity)
                                && (crossLayers || ArenaCombatLayers.same(owner, entity)) && hasSight(owner, entity)))
                .stream().noneMatch(entity -> {
                    double early = ArenaGeometry.contactFraction(owner, entity, from, to, margin, true);
                    return early < targetHit || planar && early == targetHit && entity.getId() < target.getId();
                });
    }

    private static Vec3 groundAimFoot(ServerPlayer owner, Vec3 foot, JsonObject area) {
        Vec3 flat = foot.subtract(owner.position()).multiply(1, 0, 1).normalize();
        double offset = TargetCastRules.groundAimOffset(area);
        if (offset > 0) {
            if (flat.lengthSqr() < .0001) flat = new Vec3(0, 0, 1);
            foot = foot.subtract(flat.scale(offset));
        }
        return foot;
    }

    private static Vec3 groundDirection(ServerPlayer owner, LivingEntity target, JsonObject area, double range) {
        Vec3 foot = groundAimFoot(owner, target.position(), area), eye = owner.getEyePosition();
        if (!owner.level().hasChunkAt(BlockPos.containing(foot))) return null;
        var surface = ArenaFields.clip(owner, foot.add(0, .15, 0), foot.add(0, -8, 0));
        if (surface.getType() == HitResult.Type.MISS || surface.getDirection() != Direction.UP) return null;
        Vec3 dir = surface.getLocation().add(0, -.012, 0).subtract(eye).normalize();
        Vec3 end = eye.add(dir.scale(range));
        if (!loadedLine(owner, eye, surface.getLocation())) return null;
        var cast = ArenaFields.clip(owner, eye, end);
        if (cast.getType() != HitResult.Type.MISS) end = cast.getLocation().subtract(dir.scale(.02));
        if (!owner.level().hasChunkAt(BlockPos.containing(end))) return null;
        var floor = ArenaFields.clip(owner, end.add(0, .05, 0), end.add(0, -8, 0));
        if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP) return null;
        Vec3 center = floor.getLocation().add(0, .015, 0);
        return ArenaFields.inside(owner, area, center, center, dir, target, floor.getLocation().y)
                && ArenaFields.sight(owner, center.add(0, .15, 0), ArenaGeometry.actorCenter(owner, target)) ? dir : null;
    }

    private static Vec3 pathDirection(ServerPlayer owner, LivingEntity target, JsonObject area, Vec3 origin) {
        var nodes = arr(area, "path");
        Vec3 delta = ArenaGeometry.actorCenter(owner, target).subtract(origin);
        double targetYaw = Math.atan2(-delta.x, delta.z), distance = delta.horizontalDistance();
        double line = num(area, "length", 0);
        for (int i = 1; i < nodes.size(); i++) {
            var a = nodes.get(i - 1).getAsJsonObject(); var b = nodes.get(i).getAsJsonObject();
            int steps = Math.clamp((int)(num(b, "tick", 1) - num(a, "tick", 0)), 1, 128);
            for (int step = 0; step <= steps; step++) {
                double fraction = step / (double)steps;
                double x = coordinate(a, b, "x", fraction), z = coordinate(a, b, "z", fraction);
                double along = Math.clamp(Math.sqrt(Math.max(0, distance * distance - x * x)) - z, 0, line);
                double yaw = targetYaw - Math.atan2(x, z + along);
                Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(-forward.z, 0, forward.x);
                Vec3 center = origin.add(forward.scale(z)).add(right.scale(x)).add(0, coordinate(a, b, "y", fraction), 0);
                if (ArenaFields.inside(owner, area, center, center, forward, target, ArenaCombatLayers.surface(owner))
                        && loadedLine(owner, origin, center) && ArenaFields.sight(owner, origin.add(0, .15, 0), center.add(0, .15, 0))) return forward;
            }
        }
        return null;
    }

    private static double coordinate(JsonObject a, JsonObject b, String axis, double fraction) {
        return num(a, axis, 0) + (num(b, axis, 0) - num(a, axis, 0)) * fraction;
    }

    private static boolean condition(ServerPlayer owner, LivingEntity target, JsonObject condition) {
        String type = str(condition, "type", "always");
        if (type.equals("all")) return arr(condition, "children").asList().stream().allMatch(row -> condition(owner, target, row.getAsJsonObject()));
        if (type.equals("any")) return arr(condition, "children").asList().stream().anyMatch(row -> condition(owner, target, row.getAsJsonObject()));
        if (type.equals("not")) return arr(condition, "children").size() == 1 && !condition(owner, target, arr(condition, "children").get(0).getAsJsonObject());
        double value = num(condition, "value", 1);
        LivingEntity subject = str(condition, "subject", "self").equals("target") ? target : owner;
        return switch (type) {
            case "owned_buff" -> ArenaStatuses.hasFrom(subject, str(condition, "key", ""), owner);
            case "buff" -> ArenaStatuses.stacks(subject, str(condition, "key", "")) >= value;
            case "effect" -> ArenaStatuses.recent(subject, str(condition, "key", ""), value, ArenaServer.now(subject));
            case "distance_at_least" -> ArenaGeometry.centerDistanceSqr(owner, target) >= value * value;
            case "distance_at_most" -> ArenaGeometry.centerDistanceSqr(owner, target) <= value * value;
            case "health_below" -> subject.getHealth() < subject.getMaxHealth() * value;
            case "surface_tag" -> ArenaFields.onSurface(subject, str(condition, "key", ""));
            case "resource_at_least" -> subject instanceof ServerPlayer player && ArenaServer.resource(player) >= value;
            case "level_at_least" -> subject instanceof ServerPlayer player && ArenaServer.level(player) >= value;
            case "sprinting" -> subject.isSprinting() && !subject.isShiftKeyDown();
            case "moving" -> !subject.isShiftKeyDown() && subject.getDeltaMovement().horizontalDistanceSqr() > .0004;
            case "looking_at" -> SkillContactRules.lookingAt(owner, subject, subject == owner ? target : owner, condition);
            case "solid_wall_nearby" -> ArenaFields.nearSolidWall(subject, value);
            default -> true;
        };
    }
}
