package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.*;
import java.util.*;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Authoritative, bounded objects. Their visuals are sent to clients, never world entities. */
public final class ArenaObjects implements AutoCloseable {
    private enum Kind { TEAR, FEINT, SALVO, BANK, BLOB, HOP_BLOB, PAD;
        boolean missile() { return this == TEAR || this == FEINT || this == SALVO || this == BANK; }
    }
    private static final class ObjectState {
        final int id;
        final ServerPlayer caster;
        final ServerLevel world;
        final String casterHero;
        ServerPlayer controller;
        String controllerHero;
        final Kind kind;
        final double power;
        final JsonObject options;
        final List<JsonObject> statuses;
        final long born;
        final Map<UUID, Long> bounced = new HashMap<>();
        Vec3 position, direction;
        double remaining;
        boolean redirected, fooled;
        ObjectState(int id, ServerPlayer owner, Kind kind, double power, Vec3 at, long now, JsonObject options) {
            this.id = id; this.caster = this.controller = owner; this.kind = kind; this.power = power; this.position = at;
            this.world = owner.level(); this.casterHero = this.controllerHero = ArenaServer.heroId(owner);
            this.direction = owner.getLookAngle().normalize(); this.born = now; this.options = options;
            this.remaining = num(options, "range", kind == Kind.BANK ? 12 : kind == Kind.FEINT ? 18 : 24);
            this.statuses = impacts(owner, kind, options);
        }
    }
    private static final Map<Integer, ObjectState> ACTIVE = new LinkedHashMap<>();
    private static int sequence;
    private final ServerPlayer owner;
    private final Set<Integer> owned = new HashSet<>();
    ArenaObjects(ServerPlayer owner) { this.owner = owner; }
    boolean available(String key) { return owner.level().getServer().getFunctions().get(Identifier.parse(key)).isPresent(); }
    boolean function(LivingEntity target, String key, int rank, double amount, Vec3 center, long now) {
        if (!available(key)) return false;
        var server = owner.level().getServer();
        var source = server.createCommandSourceStack().withEntity(target).withLevel(owner.level()).withPosition(center).withSuppressedOutput();
        String args = "{rank:" + rank + ",caster:\"" + owner.getUUID() + "\",target:\"" + target.getUUID() + "\",amount:" + amount + "d,x:" + center.x + "d,y:" + center.y + "d,z:" + center.z + "d,cast_id:\"" + ++sequence + "\"}";
        server.getCommands().performPrefixedCommand(source, "function " + key + " " + args);
        return true;
    }
    boolean create(String key, double amount, Vec3 center, JsonObject options, long now) {
        Kind kind = Kind.valueOf(key.toUpperCase(Locale.ROOT));
        if (ACTIVE.size() >= 256 || owned.size() >= 12) return false;
        Vec3 at = kind.missile() ? owner.getEyePosition() : center.add(0, kind == Kind.PAD ? 0 : .19, 0);
        var object = new ObjectState(ArenaServer.nextCueSerial(), owner, kind, amount, at, now, options); ACTIVE.put(object.id, object); owned.add(object.id);
        if (kind == Kind.HOP_BLOB) ServerMotion.launch(owner, .39, 12);
        show(object, Wire.REGION_START); return true;
    }
    private static Wire.ObjectCue message(ObjectState object, int mode) {
        long now = ArenaServer.now(), age = Math.max(0, now - object.born);
        double speed = !object.kind.missile() ? 0 : object.redirected && object.kind != Kind.BANK
                ? num(object.options, "returnSpeed", 1.1) : num(object.options, "speed", object.kind == Kind.BANK ? .9 : .65);
        int delay = object.redirected || !object.kind.missile() ? 0
                : (int)Math.max(0, integer(object.options, "windup", object.kind == Kind.BANK ? 1 : 6) + 1 - age);
        int lifetime = integer(object.options, "duration", object.kind.missile() ? 100 : object.kind == Kind.PAD ? 100 : 140);
        Vec3 at = object.position, dir = object.direction;
        return new Wire.ObjectCue(object.controller.getId(), object.id, object.kind.ordinal(), mode, now,
                at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z, (float)speed,
                (float)Math.clamp(object.remaining, 0, 256), (int)Math.clamp(lifetime - age, 0, 12000), delay, (int)age);
    }
    private static void show(ObjectState object, int mode) {
        Wire.ObjectCue cue = message(object, mode);
        for (ServerPlayer viewer : object.world.players()) if ((viewer.distanceToSqr(object.position) <= 96 * 96
                || viewer.distanceToSqr(object.controller) <= 96 * 96) && ServerPlayNetworking.canSend(viewer, Wire.ObjectCue.TYPE))
            ServerPlayNetworking.send(viewer, cue);
    }
    private void remove(ObjectState object) {
        if (ACTIVE.remove(object.id) == null) return; owned.remove(object.id);
        show(object, Wire.REGION_END);
    }
    private static boolean valid(ObjectState object) {
        return object.caster.isAlive() && !object.caster.isRemoved() && object.controller.isAlive() && !object.controller.isRemoved()
                && object.caster.level() == object.world && object.controller.level() == object.world
                && object.casterHero.equals(ArenaServer.heroId(object.caster)) && object.controllerHero.equals(ArenaServer.heroId(object.controller));
    }
    void tick(long now) {
        for (int id : List.copyOf(owned)) {
            var object = ACTIVE.get(id); if (object == null) { owned.remove(id); continue; }
            if (!valid(object)) { remove(object); continue; }
            long age = now - object.born;
            if (age >= integer(object.options, "duration", object.kind.missile() ? 100 : object.kind == Kind.PAD ? 100 : 140)) { remove(object); continue; }
            if (object.kind.missile()) fly(object, age, now);
            else if (now % 2 == 0 && (object.kind == Kind.PAD || age >= 12)) contact(object, now);
        }
    }
    private void fly(ObjectState object, long age, long now) {
        if (!object.redirected && age <= integer(object.options, "windup", object.kind == Kind.BANK ? 1 : 6)) return;
        var controller = object.controller;
        double speed = object.redirected && object.kind != Kind.BANK ? num(object.options, "returnSpeed", 1.1) : num(object.options, "speed", object.kind == Kind.BANK ? .9 : .65);
        double distance = Math.min(speed, object.remaining); if (distance <= .001) { remove(object); return; }
        Vec3 from = object.position, to = from.add(object.direction.scale(distance));
        if (!controller.level().hasChunkAt(net.minecraft.core.BlockPos.containing(to))) { remove(object); return; }
        var wall = ArenaFields.clip(controller, from, to); boolean blocked = wall.getType() != HitResult.Type.MISS;
        if (blocked) to = wall.getLocation();
        final Vec3 end = to; double radius = num(object.options, "collisionRadius", object.kind == Kind.BANK ? .28 : .5);
        var target = controller.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(radius), t -> ArenaFields.recipient(controller, t, "enemy"))
                .stream().map(t -> Map.entry(t, t.getBoundingBox().inflate(radius).contains(from) ? Optional.of(from) : t.getBoundingBox().inflate(radius).clip(from, end)))
                .filter(e -> e.getValue().isPresent()).min(Comparator.comparingDouble(e -> from.distanceToSqr(e.getValue().orElseThrow())));
        if (target.isPresent()) { object.position = target.get().getValue().orElseThrow(); impact(object, target.get().getKey(), now); remove(object); return; }
        if (blocked) {
            object.position = to;
            if (object.kind == Kind.BANK && !object.redirected) {
                var normal = switch (wall.getDirection()) { case UP -> new Vec3(0, 1, 0); case DOWN -> new Vec3(0, -1, 0); case EAST -> new Vec3(1, 0, 0); case WEST -> new Vec3(-1, 0, 0); case NORTH -> new Vec3(0, 0, -1); case SOUTH -> new Vec3(0, 0, 1); };
                object.direction = object.direction.subtract(normal.scale(2 * object.direction.dot(normal))).normalize();
                object.position = to.add(normal.scale(.06)); object.remaining = num(object.options, "bounceRange", 8); object.redirected = true; show(object, Wire.REGION_REDIRECT); return;
            }
            if (object.kind != Kind.BANK) burst(object, object.kind == Kind.FEINT ? num(object.options, "feintMultiplier", .4) : object.redirected ? num(object.options, "returnMultiplier", 1.55) : num(object.options, "directMultiplier", 1), now);
            remove(object); return;
        }
        object.position = to; object.remaining -= distance;
    }
    private void impact(ObjectState object, LivingEntity victim, long now) {
        if (object.kind == Kind.BANK) {
            if (ArenaServer.damage(object.controller, victim, object.power * (object.redirected ? num(object.options, "bankMultiplier", 1.35) : num(object.options, "directMultiplier", 1)), damageType(object), false)) {
                statusImpacts(object, victim, now);
            }
        } else burst(object, object.kind == Kind.FEINT ? num(object.options, "feintMultiplier", .4) : object.redirected ? num(object.options, "returnMultiplier", 1.55) : num(object.options, "directMultiplier", 1), now);
    }
    private void burst(ObjectState object, double multiplier, long now) {
        var controller = object.controller; double radius = num(object.options, "radius", object.kind == Kind.SALVO ? 2 : 2.6);
        Vec3 origin = object.position.subtract(object.direction.scale(.1));
        for (var victim : controller.level().getEntitiesOfClass(LivingEntity.class, new AABB(object.position, object.position).inflate(radius), t -> ArenaFields.recipient(controller, t, "enemy"))) {
            if (!valid(object)) break;
            if (victim.getBoundingBox().getCenter().distanceToSqr(object.position) > radius * radius || !ArenaFields.sight(controller, origin, victim.getEyePosition())) continue;
            if (!ArenaServer.damage(controller, victim, object.power * multiplier, damageType(object), false)) continue;
            statusImpacts(object, victim, now);
        }
        ArenaServer.fx(controller, "object_burst:" + object.kind.name().toLowerCase(Locale.ROOT), object.position, Vec3.ZERO, 8);
    }
    private static String damageType(ObjectState object) {
        String type = str(object.options, "damageType", "magic"); return type.equals("true") ? type : type + "_projectile";
    }
    private static void apply(ServerPlayer source, LivingEntity target, String key, double amount, int duration, long now) {
        ArenaStatuses.apply(source, target, key, amount, duration, 1, "", 1, false, now);
    }
    private static JsonObject impact(String scope, String key, double strength, int duration) {
        var row = new JsonObject(); row.addProperty("scope", scope); row.addProperty("key", key); row.addProperty("strength", strength); row.addProperty("duration", duration); return row;
    }
    private static List<JsonObject> impacts(ServerPlayer source, Kind kind, JsonObject options) {
        var out = new ArrayList<JsonObject>();
        if (options.has("statuses")) {
            for (var value : arr(options, "statuses")) {
                var row = value.getAsJsonObject().deepCopy();
                row.addProperty("strength", num(row, "strength", 0) + num(row, "apRatio", 0) * ArenaServer.stat(source, "ability_power") + num(row, "adRatio", 0) * ArenaServer.stat(source, "attack_damage")); out.add(row);
            }
        } else if (kind == Kind.BANK) {
            out.add(impact("direct", "slow", .35, 24)); out.add(impact("bank", "root", 0, 20));
        } else if (kind == Kind.FEINT) {
            out.add(impact("direct", "slow", .2, 20)); out.add(impact("fooled", "blind", 0, 24)); out.add(impact("fooled", "slow", .35, 24));
        } else if (kind == Kind.TEAR || kind == Kind.SALVO) {
            out.add(impact("hit", "ignite", 14 + .1 * ArenaServer.stat(source, "ability_power"), 40)); out.add(impact("return", "stun", 0, 16));
        }
        return List.copyOf(out);
    }
    private static void statusImpacts(ObjectState object, LivingEntity target, long now) {
        for (var row : object.statuses) {
            boolean accepted = switch (str(row, "scope", "hit")) {
                case "hit" -> true; case "direct" -> !object.redirected && !object.fooled;
                case "bank" -> object.kind == Kind.BANK && object.redirected; case "fooled" -> object.fooled;
                case "return" -> object.redirected && target == object.caster; default -> false;
            };
            if (accepted) ArenaStatuses.apply(object.controller, target, str(row, "key", ""), num(row, "strength", 0), integer(row, "duration", 20), integer(row, "stacks", 1), "", 1, false, now);
        }
    }
    private void contact(ObjectState object, long now) {
        double radius = num(object.options, "radius", object.kind == Kind.PAD ? 1 : .85);
        var contacts = object.caster.level().getEntitiesOfClass(ServerPlayer.class, new AABB(object.position, object.position).inflate(radius, .9, radius), p -> p.isAlive() && !p.isSpectator() && ArenaFields.sight(object.caster, object.position.add(0, .22, 0), p.position().add(0, .3, 0)));
        if (object.kind == Kind.PAD) {
            for (var p : contacts) if (!p.isShiftKeyDown() && now - object.bounced.getOrDefault(p.getUUID(), -40L) >= 30) {
                object.bounced.put(p.getUUID(), now); var dir = p.getLookAngle().multiply(1, 0, 1).normalize();
                ServerMotion.launch(p, num(object.options, "bouncePower", .85), 24);
            }
        } else {
            boolean deny = contacts.stream().anyMatch(p -> ArenaFields.recipient(object.caster, p, "enemy"));
            if (deny || contacts.contains(object.caster)) {
                if (!deny) ArenaServer.heal(object.caster, object.caster, object.power);
                remove(object);
            }
        }
    }
    boolean deflect(long now) {
        if (!ArenaStatuses.canAttack(owner)) return false;
        Vec3 from = owner.getEyePosition(), dir = owner.getLookAngle();
        ObjectState selected = null; double best = 3.75;
        for (var object : ACTIVE.values()) {
            if (!valid(object) || object.kind == Kind.BANK || !object.kind.missile() || object.redirected || object.controller.level() != owner.level() || !ArenaFields.recipient(object.controller, owner, "enemy")) continue;
            Vec3 delta = object.position.subtract(from); double along = delta.dot(dir);
            if (along < 0 || along >= best || delta.lengthSqr() - along * along > .64 || !ArenaFields.sight(owner, from, object.position)) continue;
            selected = object; best = along;
        }
        if (selected == null) return false;
        if (selected.kind == Kind.FEINT) { selected.fooled = true; selected.position = from; burst(selected, 1, now); ACTIVE.remove(selected.id); show(selected, Wire.REGION_END); }
        else { selected.controller = owner; selected.controllerHero = ArenaServer.heroId(owner); selected.direction = dir; selected.remaining = num(selected.options, "returnRange", 24); selected.redirected = true; show(selected, Wire.REGION_REDIRECT); }
        return true;
    }
    void replay(ServerPlayer viewer) {
        if (!ServerPlayNetworking.canSend(viewer, Wire.ObjectCue.TYPE)) return;
        for (int id : owned) {
            ObjectState object = ACTIVE.get(id);
            if (object != null && valid(object)) ServerPlayNetworking.send(viewer, message(object, Wire.REGION_START));
        }
    }
    @Override public void close() { for (int id : List.copyOf(owned)) { var object = ACTIVE.get(id); if (object != null) remove(object); } owned.clear(); }
}
