package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.server.ArenaFields;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.client.ClientRoster.number;
import static dev.mobarena.fullmod.client.ClientRoster.object;
import static dev.mobarena.fullmod.client.ClientRoster.string;

/** Local aim feedback; the server resolves targets again for every authoritative release. */
final class AutoCastTarget {
    private AutoCastTarget() {}

    private enum Kind { BASIC, LOCK, MISSILE, GROUND, FIELD, PATH }
    private record Shot(Kind kind, JsonObject skill, JsonObject area, double range, double height) {}

    static boolean aim(Minecraft client, int action, int slot) {
        LocalPlayer owner = client.player;
        if (owner == null || client.level == null) return false;
        Shot shot = profile(owner, action, slot);
        if (shot == null || shot.range <= 0) return false;
        double scan = Math.min(shot.range + 1, (client.options.getEffectiveRenderDistance() + 2) * 16.0);
        boolean riftStrike = shot.kind == Kind.LOCK && "enderman".equals(SkeletonClient.hero());
        var candidates = client.level.getEntitiesOfClass(LivingEntity.class,
                owner.getBoundingBox().inflate(scan), entity -> eligible(client, owner, entity, riftStrike));
        candidates.sort(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof Player))
                .thenComparingDouble(owner::distanceToSqr).thenComparingInt(LivingEntity::getId));
        for (LivingEntity candidate : candidates) {
            if (Boolean.FALSE.equals(condition(owner, candidate, object(shot.skill, "condition")))) continue;
            Vec3 direction = direction(owner, candidate, shot);
            if (direction == null || direction.lengthSqr() < 1e-8) continue;
            owner.setYRot((float)Math.toDegrees(Math.atan2(-direction.x, direction.z)));
            owner.setXRot((float)-Math.toDegrees(Math.atan2(direction.y, direction.horizontalDistance())));
            return true;
        }
        return false;
    }

    private static boolean eligible(Minecraft client, LocalPlayer owner, LivingEntity target, boolean riftStrike) {
        if (target == owner || !target.isAlive() || target.isRemoved() || target.isSpectator()
                || !CombatVisibility.entity(client, target) || owner.isAlliedTo(target)) return false;
        if (target instanceof Player other) {
            var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(other.getUUID());
            return !other.getAbilities().invulnerable && owner.canHarmPlayer(other)
                    && (info == null || (info.getGameMode() != GameType.CREATIVE && info.getGameMode() != GameType.SPECTATOR));
        }
        return target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER
                || riftStrike && SkeletonVisuals.hasRiftMark(target);
    }

    private static Shot profile(LocalPlayer owner, int action, int slot) {
        double eye = owner.getEyePosition().y - owner.getY();
        double basic = SkeletonClient.attackRange();
        if (action == Wire.BASIC_START)
            return new Shot(Kind.BASIC, null, null, Math.clamp(basic, .1, 64), eye - .18);
        if (action != Wire.CAST || slot < 2 || slot > 5) return null;
        String hero = SkeletonClient.hero();
        JsonObject skill = ClientRoster.skill(hero, ClientRoster.skillId(hero, slot, true));
        if (!skill.has("effects")) return null;
        JsonObject area = object(skill, "area");
        boolean offensive = false;
        for (var row : skill.getAsJsonArray("effects")) {
            var effect = row.getAsJsonObject();
            String type = string(effect, "type", ""), target = string(effect, "target", "self");
            if (type.equals("object")) {
                double range = switch (string(effect, "key", "")) {
                    case "bank" -> 12; case "feint" -> 18; case "tear", "salvo" -> 24; default -> 0;
                };
                if (range > 0) return new Shot(Kind.MISSILE, skill, area, number(object(effect, "object"), "range", range), eye);
            }
            if (!type.equals("visual") && (target.equals("enemy") || target.equals("target"))) offensive = true;
        }
        if (!offensive) return null;
        String anchor = string(area, "anchor", "fixed");
        double height = number(area, "originHeight", 0);
        double extent = Math.max(number(area, "radius", 2.5), number(area, "length", 0));
        if (!skill.has("area") || anchor.equals("lock"))
            return new Shot(Kind.LOCK, skill, area, ClientRoster.targetRange(skill, area), eye);
        if (anchor.equals("ground")) return new Shot(Kind.GROUND, skill, area, number(area, "range", 10), eye);
        if (anchor.equals("projectile")) return new Shot(Kind.MISSILE, skill, area,
                number(area, "speed", .8) * (number(area, "duration", 1) - 1) + extent, height);
        if (anchor.equals("path") && area.has("path")) {
            double travel = 0;
            for (var node : area.getAsJsonArray("path")) {
                var pos = node.getAsJsonObject();
                travel = Math.max(travel, Math.hypot(number(pos, "x", 0), number(pos, "z", 0)));
            }
            return new Shot(Kind.PATH, skill, area, travel + extent, height);
        }
        return new Shot(Kind.FIELD, skill, area, extent, height);
    }

    // A remote unit's status stacks are authoritative on the server. Only reject known failures.
    private static Boolean condition(LocalPlayer owner, LivingEntity target, JsonObject condition) {
        String type = string(condition, "type", "always");
        double value = number(condition, "value", 1);
        if (type.equals("all") || type.equals("any") || type.equals("not")) {
            Boolean result = type.equals("all");
            for (var child : condition.getAsJsonArray("children")) {
                Boolean childResult = condition(owner, target, child.getAsJsonObject());
                if (type.equals("not")) return childResult == null ? null : !childResult;
                if (childResult == null) result = null;
                else if (childResult == type.equals("any")) return childResult;
            }
            return result;
        }
        boolean other = string(condition, "subject", "self").equals("target");
        LivingEntity subject = other ? target : owner;
        return switch (type) {
            case "always" -> true;
            case "buff" -> other && value == 1 && SkeletonVisuals.RIFT_MARK.equals(string(condition, "key", ""))
                    ? SkeletonVisuals.hasRiftMark(target) : null;
            case "distance_at_least" -> owner.distanceToSqr(target) >= value * value;
            case "distance_at_most" -> owner.distanceToSqr(target) <= value * value;
            case "health_below" -> subject.getHealth() < subject.getMaxHealth() * value;
            case "surface_tag" -> ArenaFields.onSurface(subject, string(condition, "key", ""));
            default -> null;
        };
    }

    private static Vec3 direction(LocalPlayer owner, LivingEntity target, Shot shot) {
        Vec3 center = target.getBoundingBox().getCenter(), origin = owner.position().add(0, shot.height, 0);
        if (clip(owner, owner.getEyePosition(), center).getType() != HitResult.Type.MISS) return null;
        if (shot.kind == Kind.GROUND) return ground(owner, target, shot);
        if (shot.kind == Kind.PATH) return path(owner, target, shot, origin);
        Vec3 delta = center.subtract(origin);
        if (shot.kind == Kind.FIELD)
            return ArenaFields.inside(shot.area, origin, origin, delta, target) ? delta : null;
        if (clip(owner, origin, center).getType() != HitResult.Type.MISS) return null;
        Vec3 end = origin.add(delta.normalize().scale(shot.range));
        AABB hitbox = target.getBoundingBox();
        if (!hitbox.contains(origin) && hitbox.clip(origin, end).isEmpty()) return null;
        if (shot.kind == Kind.LOCK || shot.kind == Kind.BASIC) {
            if (!firstOnRay(owner, target, origin, center, shot.kind)) return null;
            if (shot.kind == Kind.LOCK && string(shot.area, "anchor", "").equals("lock")
                    && clip(owner, origin, target.getEyePosition()).getType() != HitResult.Type.MISS) return null;
        }
        return delta;
    }

    private static boolean firstOnRay(LocalPlayer owner, LivingEntity target, Vec3 from, Vec3 to, Kind kind) {
        boolean ranged = string(object(ClientRoster.hero(SkeletonClient.hero()), "weapon"), "mode", "melee").equals("ranged");
        double padding = kind == Kind.LOCK ? .15 : ranged ? .12 : .28;
        double targetHit = intercept(target, from, to, padding);
        var blockers = owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(padding),
                e -> e != owner && e != target && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand));
        for (LivingEntity blocker : blockers) {
            if (kind == Kind.BASIC && blocker instanceof Player p && (p.getAbilities().invulnerable || !owner.canHarmPlayer(p))) continue;
            if (intercept(blocker, from, to, padding) < targetHit) return false;
        }
        return true;
    }

    private static double intercept(LivingEntity entity, Vec3 from, Vec3 to, double padding) {
        var box = entity.getBoundingBox().inflate(padding);
        return box.contains(from) ? 0 : box.clip(from, to).map(from::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
    }

    private static Vec3 ground(LocalPlayer owner, LivingEntity target, Shot shot) {
        Vec3 foot = target.position(), eye = owner.getEyePosition();
        Vec3 flat = foot.subtract(owner.position()).multiply(1, 0, 1).normalize();
        // A ring without a central pillar only hits in its annulus.
        if (string(shot.area, "shape", "").equals("ring") && number(shot.area, "centerRadius", 0) == 0) {
            double radius = number(shot.area, "radius", 2.5);
            if (flat.lengthSqr() == 0) flat = new Vec3(0, 0, 1);
            foot = foot.subtract(flat.scale((radius + number(shot.area, "innerRadius", radius / 2)) / 2));
        }
        var surface = clip(owner, foot.add(0, .15, 0), foot.add(0, -8, 0));
        if (surface.getType() == HitResult.Type.MISS || surface.getDirection() != Direction.UP) return null;
        Vec3 dir = surface.getLocation().add(0, -.012, 0).subtract(eye).normalize();
        Vec3 end = eye.add(dir.scale(shot.range));
        var cast = clip(owner, eye, end);
        if (cast.getType() != HitResult.Type.MISS) end = cast.getLocation().subtract(dir.scale(.02));
        var floor = clip(owner, end.add(0, .05, 0), end.add(0, -8, 0));
        if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP) return null;
        Vec3 center = floor.getLocation().add(0, .015, 0);
        return ArenaFields.inside(shot.area, center, center, dir, target)
                && clip(owner, center.add(0, .15, 0), target.getBoundingBox().getCenter()).getType() == HitResult.Type.MISS ? dir : null;
    }

    private static Vec3 path(LocalPlayer owner, LivingEntity target, Shot shot, Vec3 origin) {
        var nodes = shot.area.getAsJsonArray("path");
        Vec3 delta = target.getBoundingBox().getCenter().subtract(origin);
        double targetYaw = Math.atan2(-delta.x, delta.z), distance = delta.horizontalDistance();
        // Rotate the authored path towards the target, including curved projectiles and moving lines.
        double line = number(shot.area, "length", 0);
        for (int i = 1; i < nodes.size(); i++) {
            var a = nodes.get(i - 1).getAsJsonObject();
            var b = nodes.get(i).getAsJsonObject();
            int steps = Math.clamp((int)(number(b, "tick", 1) - number(a, "tick", 0)), 1, 128);
            for (int step = 0; step <= steps; step++) {
                double fraction = (double)step / steps;
                double x = coordinate(a, b, "x", fraction), z = coordinate(a, b, "z", fraction);
                double along = Math.clamp(Math.sqrt(Math.max(0, distance * distance - x * x)) - z, 0, line);
                double yaw = targetYaw - Math.atan2(x, z + along);
                Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
                Vec3 right = new Vec3(-forward.z, 0, forward.x);
                Vec3 center = origin.add(forward.scale(z)).add(right.scale(x)).add(0, coordinate(a, b, "y", fraction), 0);
                if (ArenaFields.inside(shot.area, center, center, forward, target)
                        && clip(owner, origin.add(0, .15, 0), center.add(0, .15, 0)).getType() == HitResult.Type.MISS) return forward;
            }
        }
        return null;
    }

    private static double coordinate(JsonObject a, JsonObject b, String axis, double fraction) {
        double start = number(a, axis, 0);
        return start + (number(b, axis, 0) - start) * fraction;
    }

    private static BlockHitResult clip(LocalPlayer player, Vec3 from, Vec3 to) {
        return player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    }
}
