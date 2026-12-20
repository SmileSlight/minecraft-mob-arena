package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.AutoTargetRules;
import dev.mobarena.fullmod.data.CombatRadii;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.visual.DrownedTide;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.server.ArenaFields;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.Comparator;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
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

    private enum Kind { LOCK, MISSILE, GROUND, FIELD, PATH, BITE, SWEEP, PUNCH, LIGHTNING }
    private record Shot(Kind kind, JsonObject skill, JsonObject area, double range, double height) {}

    static Vec3 aimPoint(Minecraft client, int slot) {
        LocalPlayer owner = client.player;
        if (owner == null || client.level == null) return null;
        Shot shot = profile(owner, slot);
        if (shot == null || shot.range <= 0) return null;
        var ownerGeometry = ClientArenaGeometry.actor(owner);
        double allowance = shot.kind == Kind.LIGHTNING ? SkillAimProfile.LIGHTNING_RADIUS + CombatRadii.MAX_RADIUS
                : ownerGeometry == null ? 1 : CombatRadii.MAX_RADIUS;
        double scan = Math.min(shot.range + allowance,
                (client.options.getEffectiveRenderDistance() + 2) * 16.0);
        var nearby = owner.getBoundingBox().inflate(scan);
        if (ownerGeometry != null) nearby = new AABB(nearby.minX, client.level.getMinY(), nearby.minZ,
                nearby.maxX, client.level.getMinY() + client.level.getHeight(), nearby.maxZ);
        boolean crossLayers = ClientRoster.flag(shot.area, "crossLayers") || ClientRoster.flag(shot.skill, "crossLayers");
        boolean riftStrike = shot.kind == Kind.LOCK && "enderman".equals(SkeletonClient.hero());
        var candidates = client.level.getEntitiesOfClass(LivingEntity.class, nearby, entity -> eligible(client, owner, entity, riftStrike)
                && eligibleLayer(ownerGeometry, entity, crossLayers));
        candidates.sort(Comparator.<LivingEntity, Boolean>comparing(e -> !(e instanceof Player))
                .thenComparingDouble(target -> ClientArenaGeometry.centerDistanceSquared(owner, target)).thenComparingInt(LivingEntity::getId));
        for (LivingEntity candidate : candidates) {
            if (Boolean.FALSE.equals(condition(owner, candidate, object(shot.skill, "condition")))) continue;
            if (shot.kind == Kind.GROUND && MobaCamera.active() && ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)) {
                Vec3 foot = groundFoot(owner, candidate, shot);
                Vec3 center = ClientArenaGeometry.groundCastPoint(owner, foot, shot.range, ClientRoster.flag(shot.area,"crossLayers"));
                if (center != null && ClientArenaGeometry.inside(shot.area, center, center, foot.subtract(owner.position()), candidate))
                    return center;
                continue;
            }
            Vec3 direction = direction(owner, candidate, shot);
            if (direction == null || direction.lengthSqr() < 1e-8) continue;
            return owner.getEyePosition().add(direction);
        }
        return null;
    }

    private static boolean eligibleLayer(ArenaGeometryPackets.Actor owner, LivingEntity target, boolean crossLayers) {
        if (owner == null) return true;
        var projection = ClientArenaGeometry.actor(target);
        return projection != null && (crossLayers || ClientArenaGeometry.sameLayer(owner, projection));
    }

    static boolean eligible(Minecraft client, Player owner, LivingEntity target, boolean riftStrike) {
        if (!ClientArenaGeometry.hostileAimCandidate(owner, target) || !CombatVisibility.entity(client, target)) return false;
        if (target instanceof Player other) {
            var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(other.getUUID());
            return info == null || (info.getGameMode() != GameType.CREATIVE && info.getGameMode() != GameType.SPECTATOR);
        }
        return AutoTargetRules.monsterOrDummy(target)
                || visibleNeutral(target.getId())
                || riftStrike && SkeletonVisuals.hasRiftMark(target);
    }

    // Some camps use normally passive mobs. Only the current team's visible camp units qualify.
    private static boolean visibleNeutral(int entityId) {
        if (!MatchClient.playing()) return false;
        var points = object(MatchClient.state(), "units").getAsJsonArray("points");
        if (points == null) return false;
        for (var entry : points) {
            var point = entry.getAsJsonObject();
            if (number(point, "side", 0) == -1 && number(point, "id", -1) == entityId) return true;
        }
        return false;
    }

    private static Shot profile(LocalPlayer owner, int slot) {
        double eye = owner.getEyePosition().y - owner.getY();
        if (slot < 2 || slot > 5) return null;
        String hero = SkeletonClient.hero();
        String id = ClientRoster.skillId(hero, slot, true);
        JsonObject skill = ClientRoster.skill(hero, id);
        if (!skill.has("effects") || TargetCastRules.freeTakeoff(skill)) return null;
        JsonObject area = skill.has("charge") ? SkillAimProfile.chargedArea(skill, 0) : object(skill, "area");
        boolean offensive = false;
        for (var row : skill.getAsJsonArray("effects")) {
            var effect = row.getAsJsonObject();
            String type = string(effect, "type", ""), target = string(effect, "target", "self");
            if (type.equals("ball_lightning_arc"))
                return new Shot(Kind.LIGHTNING, skill, area, SkillAimProfile.signatureReach(effect), .9);
            if (SkillAimProfile.offensiveField(effect)) offensive = true;
            double punch = SkillAimProfile.punchReach(effect);
            if (punch > 0) return new Shot(Kind.PUNCH, skill, area, punch, eye);
            if (type.equals("object")) {
                double range = TargetCastRules.missileRange(effect);
                if (string(area, "anchor", "").equals("ground")) offensive = true;
                else if (range > 0) return new Shot(Kind.MISSILE, skill, area, range, eye);
            }
            if (!type.equals("visual") && (target.equals("enemy") || target.equals("target"))) offensive = true;
        }
        if (!offensive) return null;
        String anchor = string(area, "anchor", "fixed");
        double height = SkillAimProfile.rayHeight(area, 0);
        if (!skill.has("area") || anchor.equals("lock"))
            return new Shot(Kind.LOCK, skill, area, ClientRoster.targetRange(skill, area), eye);
        double sweep = object(skill, "travel").has("tideDistance")
                ? DrownedTideRules.distance(skill, DrownedTide.active(owner)) : SkillAimProfile.sweepDistance(skill, area);
        if (sweep > 0) return new Shot(Kind.SWEEP, skill, area, sweep + number(area, "radius", 0), height);
        if (anchor.equals("ground")) return new Shot(Kind.GROUND, skill, area, number(area, "range", 10), eye);
        if (anchor.equals("projectile")) return new Shot(Kind.MISSILE, skill, area,
                number(area, "speed", .8) * (number(area, "duration", 1) - 1) + number(area, "radius", 0), height);
        if (anchor.equals("path") && area.has("path"))
            return new Shot(Kind.PATH, skill, area, SkillAimProfile.pathReach(area), height);
        return new Shot(CaveSpiderBite.matches(hero, id) ? Kind.BITE : Kind.FIELD, skill, area,
                SkillAimProfile.fieldReach(skill, area), height);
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
            case "buff", "owned_buff" -> !other ? null : switch (string(condition, "key", "")) {
                case SkeletonVisuals.RIFT_MARK -> value == 1 ? SkeletonVisuals.hasRiftMark(target) : null;
                case "piglin_wanted_060" -> value == 1 ? SkeletonVisuals.hasStatus(target.getId(), "piglin_wanted_060") : null;
                case "sculk_echo" -> ClientStatusCounts.privateCount(target.getId(), "sculk_echo") >= value;
                default -> null;
            };
            case "distance_at_least" -> ClientArenaGeometry.centerDistanceSquared(owner, target) >= value * value;
            case "distance_at_most" -> ClientArenaGeometry.centerDistanceSquared(owner, target) <= value * value;
            case "health_below" -> subject.getHealth() < subject.getMaxHealth() * value;
            case "surface_tag" -> ArenaFields.onSurface(subject, string(condition, "key", ""));
            default -> null;
        };
    }

    private static Vec3 direction(LocalPlayer owner, LivingEntity target, Shot shot) {
        Vec3 center = ClientArenaGeometry.aimPoint(target), origin = owner.position().add(0, shot.area.has("ricochet") ? shot.height : Math.max(shot.height, .9), 0);
        if (clip(owner, owner.getEyePosition(), center).getType() != HitResult.Type.MISS) return null;
        if (shot.kind == Kind.GROUND) return ground(owner, target, shot);
        if (shot.kind == Kind.PATH) return path(owner, target, shot, origin);
        Vec3 delta = center.subtract(origin);
        if (shot.kind == Kind.SWEEP) {
            double radius = number(shot.area, "radius", 0);
            Vec3 facing = delta.multiply(1, 0, 1).normalize();
            Vec3 end = ClientArenaGeometry.previewTravel(owner, facing, shot.range - radius,
                    number(object(shot.skill, "travel"), "arc", .45));
            return DrownedTideRules.canReach(owner.position(), end, target.position(), radius) ? facing : null;
        }
        if (shot.kind == Kind.LIGHTNING) {
            var actor = ClientArenaGeometry.actor(target);
            double radius = actor == null ? target.getBbWidth() * .5 : actor.hitRadius();
            return SkillAimProfile.lightningContact(shot.range, radius, delta.horizontalDistanceSqr())
                    && clip(owner, origin, center).getType() == HitResult.Type.MISS ? delta.multiply(1, 0, 1) : null;
        }
        if (shot.kind == Kind.PUNCH)
            return delta.horizontalDistanceSqr() <= shot.range * shot.range ? delta.multiply(1, 0, 1) : null;
        if (shot.kind == Kind.FIELD && shot.area.has("advance")) {
            var actor = ClientArenaGeometry.actor(target);
            double radius = actor == null ? target.getBbWidth() * .5 : actor.hitRadius();
            return SkillShapeGeometry.advanceCanHit(shot.area, origin, target.position(), radius)
                    ? delta.multiply(1, 0, 1) : null;
        }
        if (shot.kind == Kind.FIELD || shot.kind == Kind.BITE) {
            Vec3 facing = SkillShapeGeometry.facingForArm(shot.area, delta.multiply(1, 0, 1));
            if (shot.area.has("forwardOffset")) {
                Vec3 base = owner.position().add(0, shot.height, 0);
                origin = SkillShapeGeometry.fixedCenter(shot.area, base, facing);
                if (clip(owner, base, origin).getType() != HitResult.Type.MISS
                        || clip(owner, origin.add(0, .15, 0), center).getType() != HitResult.Type.MISS) return null;
            }
            if (TargetCastRules.landingDistance(shot.skill) > 0) {
                origin = TargetCastRules.cursorLanding(shot.skill)
                        ? ClientArenaGeometry.pickedLanding(owner, shot.skill, target.position())
                        : ClientArenaGeometry.previewLanding(owner, facing, shot.skill, shot.kind == Kind.BITE);
                if (origin == null || clip(owner, origin.add(0, .35, 0), center).getType() != HitResult.Type.MISS)
                    return null;
            }
            return ClientArenaGeometry.inside(shot.area, origin, origin, facing, target) ? facing : null;
        }
        if (clip(owner, origin, center).getType() != HitResult.Type.MISS) return null;
        var ownerGeometry = ClientArenaGeometry.actor(owner);
        var targetGeometry = ClientArenaGeometry.actor(target);
        if (ownerGeometry != null && targetGeometry != null) {
            double distance = ClientArenaGeometry.centerDistanceSquared(owner, target);
            if (shot.kind == Kind.LOCK) {
                if (distance > shot.range * shot.range) return null;
                Vec3 start = owner.position(), end = start.add(delta.multiply(1, 0, 1).normalize().scale(shot.range));
                boolean crossLayers = ClientRoster.flag(shot.area, "crossLayers") || ClientRoster.flag(shot.skill, "crossLayers");
                return ClientArenaGeometry.pickThroughAim(Minecraft.getInstance(), start, end, shot.range, crossLayers) == target ? delta : null;
            }
            Vec3 end = origin.add(delta.multiply(1, 0, 1).normalize().scale(shot.range));
            return Double.isFinite(PlanarGeometry.segmentContact(origin.x, origin.z, end.x, end.z,
                    center.x, center.z, targetGeometry.hitRadius())) ? delta.multiply(1, 0, 1) : null;
        }
        Vec3 end = origin.add(delta.normalize().scale(shot.range));
        AABB hitbox = target.getBoundingBox();
        if (!hitbox.contains(origin) && hitbox.clip(origin, end).isEmpty()) return null;
        if (shot.kind == Kind.LOCK) {
            if (!firstOnRay(owner, target, origin, center)) return null;
            if (string(shot.area, "anchor", "").equals("lock")
                    && clip(owner, origin, target.getEyePosition()).getType() != HitResult.Type.MISS) return null;
        }
        return delta;
    }

    private static boolean firstOnRay(LocalPlayer owner, LivingEntity target, Vec3 from, Vec3 to) {
        double padding = .15;
        double targetHit = intercept(target, from, to, padding);
        var blockers = owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(padding),
                e -> e != target && ClientArenaGeometry.hostileAimCandidate(owner, e));
        for (LivingEntity blocker : blockers)
            if (intercept(blocker, from, to, padding) < targetHit) return false;
        return true;
    }

    private static double intercept(LivingEntity entity, Vec3 from, Vec3 to, double padding) {
        var box = entity.getBoundingBox().inflate(padding);
        return box.contains(from) ? 0 : box.clip(from, to).map(from::distanceToSqr).orElse(Double.POSITIVE_INFINITY);
    }

    private static Vec3 groundFoot(LocalPlayer owner, LivingEntity target, Shot shot) {
        Vec3 foot = ClientArenaGeometry.groundAnchor(target, target.position());
        Vec3 flat = foot.subtract(owner.position()).multiply(1, 0, 1).normalize();
        double offset = TargetCastRules.groundAimOffset(shot.area);
        if (offset > 0) {
            if (flat.lengthSqr() == 0) flat = new Vec3(0, 0, 1);
            foot = foot.subtract(flat.scale(offset));
        }
        return foot;
    }

    private static Vec3 ground(LocalPlayer owner, LivingEntity target, Shot shot) {
        Vec3 foot = groundFoot(owner, target, shot), eye = owner.getEyePosition();
        var surface = clip(owner, foot.add(0, .15, 0), foot.add(0, -8, 0));
        if (surface.getType() == HitResult.Type.MISS || surface.getDirection() != Direction.UP) return null;
        Vec3 dir = surface.getLocation().add(0, -.012, 0).subtract(eye).normalize();
        Vec3 end = eye.add(dir.scale(shot.range));
        var cast = clip(owner, eye, end);
        if (cast.getType() != HitResult.Type.MISS) end = cast.getLocation().subtract(dir.scale(.02));
        var floor = clip(owner, end.add(0, .05, 0), end.add(0, -8, 0));
        if (floor.getType() == HitResult.Type.MISS || floor.getDirection() != Direction.UP) return null;
        Vec3 center = floor.getLocation().add(0, .015, 0);
        return ClientArenaGeometry.inside(shot.area, center, center, dir, target)
                && clip(owner, center.add(0, .15, 0), ClientArenaGeometry.aimPoint(target)).getType() == HitResult.Type.MISS ? dir : null;
    }

    private static Vec3 path(LocalPlayer owner, LivingEntity target, Shot shot, Vec3 origin) {
        var nodes = shot.area.getAsJsonArray("path");
        Vec3 delta = ClientArenaGeometry.aimPoint(target).subtract(origin);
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
                if (ClientArenaGeometry.inside(shot.area, center, center, forward, target)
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
