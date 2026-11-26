package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Every shot resolves against current server entities, visibility, teams, obstruction and effective range. */
public final class ServerAutoTarget {
    private ServerAutoTarget() {}

    public static boolean hostile(ServerPlayer owner, LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy") && !target.isInvisibleTo(owner)
                && (target instanceof ServerPlayer || target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER
                || target instanceof Mob mob && mob.getTarget() == owner || ArenaStatuses.has(target, "enderman_offended_060")
                || ArenaSummons.owner(target) != null);
    }

    public static boolean visible(ServerPlayer owner, LivingEntity target) {
        return target != null && hostile(owner, target) && target.level() == owner.level()
                && owner.level().hasChunkAt(target.blockPosition())
                && CombatVision.entity(owner, target)
                && loadedLine(owner, owner.getEyePosition(), target.getBoundingBox().getCenter())
                && ArenaFields.sight(owner, owner.getEyePosition(), target.getBoundingBox().getCenter());
    }

    private static boolean loadedLine(ServerPlayer owner, Vec3 from, Vec3 to) {
        int steps = Math.max(1, (int)Math.ceil(from.distanceTo(to) / 4));
        for (int i = 0; i <= steps; i++) if (!owner.level().hasChunkAt(BlockPos.containing(from.lerp(to, i / (double)steps)))) return false;
        return true;
    }

    private static List<LivingEntity> candidates(ServerPlayer owner, double range) {
        var found = owner.level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(Math.clamp(range, 0, 64)),
                target -> owner.distanceToSqr(target) <= range * range && visible(owner, target));
        found.sort(Comparator.<LivingEntity, Boolean>comparing(target -> !(target instanceof ServerPlayer))
                .thenComparingDouble(owner::distanceToSqr).thenComparingInt(LivingEntity::getId));
        return found.size() <= 64 ? found : found.subList(0, 64);
    }

    public static LivingEntity nearest(ServerPlayer owner, double range) {
        return candidates(owner, range).stream().filter(target -> owner.distanceToSqr(target) <= range * range).findFirst().orElse(null);
    }

    public static LivingEntity basicTarget(ServerPlayer owner) {
        double range = Math.clamp(ArenaServer.stat(owner, "attack_range"), .1, 64);
        for (var target : candidates(owner, range + 1)) if (basicDirection(owner, target) != null) return target;
        return null;
    }

    public static Vec3 basicDirection(ServerPlayer owner, LivingEntity target) {
        return basicDirectionFrom(owner, target, owner.position());
    }

    static Vec3 basicDirectionFrom(ServerPlayer owner, LivingEntity target, Vec3 feet) {
        if (!visible(owner, target)) return null;
        var weapon = obj(ArenaServer.definition(owner), "weapon");
        boolean ranged = str(weapon, "mode", "melee").equals("ranged");
        var rules = ProjectileRules.of(weapon, true);
        if (ranged && !rules.canDamage(owner, target)) return null;
        Vec3 origin = feet.add(0, owner.getEyePosition().y - owner.getY() - .18, 0);
        Vec3 delta = target.getBoundingBox().getCenter().subtract(origin);
        if (delta.lengthSqr() < .000001) return null;
        double range = Math.clamp(ArenaServer.stat(owner, "attack_range"), .1, 64);
        Vec3 end = origin.add(delta.normalize().scale(range));
        var box = target.getBoundingBox().inflate(ranged ? .12 : .28);
        if (!box.contains(origin) && box.clip(origin, end).isEmpty()
                || (!ranged || rules.blockByWalls()) && !ArenaFields.sight(owner, origin, target.getBoundingBox().getCenter())) return null;
        // The original facing need not already point at the candidate, so test blockers on the candidate ray explicitly.
        double intercept = box.contains(origin) ? 0 : box.clip(origin, end).map(origin::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
        if (ranged) {
            int passed = 0;
            for (var blocker : rules.sweep(owner, origin, end, .12)) {
                if (blocker == target) return delta.normalize();
                boolean damaging = rules.canDamage(owner, blocker);
                if (!damaging && rules.blockByActors() || damaging && rules.stopsAfter(passed++)) return null;
            }
            return null;
        }
        for (var blocker : owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(origin, end).inflate(.3),
                entity -> entity != target && ArenaCombat.target(owner, entity))) {
            var hit = blocker.getBoundingBox().inflate(.28).clip(origin, end);
            if (hit.isPresent() && origin.distanceToSqr(hit.get()) < intercept) return null;
        }
        return delta.normalize();
    }

    /** Forced control targets remain higher priority in ArenaCombat.attackDirection. */
    public static Vec3 direction(ServerPlayer owner) {
        if (AutoAimControl.enabled(owner)) {
            var target = basicTarget(owner);
            if (target != null) return face(owner, basicDirection(owner, target));
        }
        var target = ServerNavigation.target(owner);
        if (target != null) {
            Vec3 direction = basicDirection(owner, target);
            if (direction != null) return face(owner, direction);
        }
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
        boolean offensive = arr(skill, "effects").asList().stream().anyMatch(row -> {
            var effect = row.getAsJsonObject();
            return List.of("enemy", "target").contains(str(effect, "target", "self")) && !str(effect, "type", "").equals("visual")
                    || str(effect, "type", "").equals("object");
        });
        if (!offensive) return ServerAimIntent.direction(owner);
        var area = obj(skill, "area");
        String anchor = str(area, "anchor", "lock");
        double range = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
        if (anchor.equals("projectile")) range = num(area, "speed", .8) * Math.max(0, num(area, "duration", 1) - 1) + num(area, "radius", 0);
        if (anchor.equals("follow") || anchor.equals("fixed")) range = Math.max(num(area, "radius", 2.5), num(area, "length", 0));
        if (anchor.equals("path")) {
            double travel = 0;
            for (var row : arr(area, "path")) { var node = row.getAsJsonObject(); travel = Math.max(travel, Math.hypot(num(node, "x", 0), num(node, "z", 0))); }
            range = travel + Math.max(num(area, "radius", 0), num(area, "length", 0));
        }
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if (!str(effect, "type", "").equals("object")) continue;
            double fallback = switch (str(effect, "key", "")) { case "bank" -> 12; case "feint" -> 18;
                case "salvo", "tear" -> 24; default -> range; };
            range = Math.max(range, num(obj(effect, "object"), "range", fallback));
        }
        for (var target : candidates(owner, Math.clamp(range + 1, .1, 64))) {
            if (!condition(owner, target, obj(skill, "condition"))) continue;
            Vec3 center = target.getBoundingBox().getCenter();
            if (anchor.equals("ground")) {
                Vec3 direction = groundDirection(owner, target, area, range);
                if (direction != null) return direction;
            } else {
                Vec3 from = owner.position().add(0, num(area, "originHeight", owner.getEyeHeight()), 0), delta = center.subtract(from);
                if (delta.lengthSqr() < .000001 || !ArenaFields.sight(owner, from, center)) continue;
                if (anchor.equals("path")) {
                    Vec3 direction = pathDirection(owner, target, area, from);
                    if (direction != null) return direction;
                    continue;
                }
                if (anchor.equals("follow") || anchor.equals("fixed")) {
                    if (ArenaFields.inside(area, from, from, delta.normalize(), target)) return delta.normalize();
                } else if (delta.length() <= range + .7
                        && (!anchor.equals("lock") || firstActor(owner, target, owner.getEyePosition(), center, .15))) return delta.normalize();
            }
        }
        return ServerAimIntent.direction(owner);
    }

    private static boolean firstActor(ServerPlayer owner, LivingEntity target, Vec3 from, Vec3 to, double radius) {
        double targetHit = intercept(target, from, to, radius);
        return owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius),
                entity -> entity != owner && entity != target && entity.isAlive() && !entity.isSpectator()
                        && !(entity instanceof net.minecraft.world.entity.decoration.ArmorStand))
                .stream().noneMatch(entity -> intercept(entity, from, to, radius) < targetHit);
    }

    private static double intercept(LivingEntity entity, Vec3 from, Vec3 to, double radius) {
        var box = entity.getBoundingBox().inflate(radius);
        return box.contains(from) ? 0 : box.clip(from, to).map(from::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
    }

    private static Vec3 groundDirection(ServerPlayer owner, LivingEntity target, JsonObject area, double range) {
        Vec3 foot = target.position(), eye = owner.getEyePosition();
        Vec3 flat = foot.subtract(owner.position()).multiply(1, 0, 1).normalize();
        if (str(area, "shape", "").equals("ring") && num(area, "centerRadius", 0) == 0) {
            double radius = num(area, "radius", 2.5);
            if (flat.lengthSqr() < .0001) flat = new Vec3(0, 0, 1);
            foot = foot.subtract(flat.scale((radius + num(area, "innerRadius", radius / 2)) / 2));
        }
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
        return ArenaFields.inside(area, center, center, dir, target)
                && ArenaFields.sight(owner, center.add(0, .15, 0), target.getBoundingBox().getCenter()) ? dir : null;
    }

    private static Vec3 pathDirection(ServerPlayer owner, LivingEntity target, JsonObject area, Vec3 origin) {
        var nodes = arr(area, "path");
        Vec3 delta = target.getBoundingBox().getCenter().subtract(origin);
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
                if (ArenaFields.inside(area, center, center, forward, target)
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
            case "buff" -> ArenaStatuses.stacks(subject, str(condition, "key", "")) >= value;
            case "effect" -> ArenaStatuses.recent(subject, str(condition, "key", ""), value, ArenaServer.now());
            case "distance_at_least" -> owner.distanceToSqr(target) >= value * value;
            case "distance_at_most" -> owner.distanceToSqr(target) <= value * value;
            case "health_below" -> subject.getHealth() < subject.getMaxHealth() * value;
            case "surface_tag" -> ArenaFields.onSurface(subject, str(condition, "key", ""));
            case "resource_at_least" -> subject instanceof ServerPlayer player && ArenaServer.resource(player) >= value;
            case "level_at_least" -> subject instanceof ServerPlayer player && ArenaServer.level(player) >= value;
            case "sprinting" -> subject.isSprinting() && !subject.isShiftKeyDown();
            case "moving" -> !subject.isShiftKeyDown() && subject.getDeltaMovement().horizontalDistanceSqr() > .0004;
            case "looking_at" -> subject == owner || subject.getLookAngle().dot(owner.getEyePosition().subtract(subject.getEyePosition()).normalize())
                    >= Math.cos(Math.toRadians(value));
            default -> true;
        };
    }
}
