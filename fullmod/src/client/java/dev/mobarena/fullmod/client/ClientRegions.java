package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Both model and shader renderers reconstruct the same authoritative area at frame time. */
public final class ClientRegions {
    public record Sample(int actor, int serial, String hero, String skill, Vec3 center, Vec3 direction,
                         double age, int remaining) {}
    private record Key(int actor, int serial) {}
    private static final class Area {
        final String hero, skill;
        final Vec3 origin, heading;
        final long serverBorn;
        final double clientBorn;
        Wire.Region checkpoint;
        double until;
        Vec3 reflectionPoint, reflectionNormal;
        Area(Wire.Region message, String hero, String skill, double now) {
            this.hero = hero; this.skill = skill;
            origin = point(message); heading = direction(message);
            serverBorn = message.serverTick() - message.age(); clientBorn = now - message.age();
            checkpoint = message; until = now + message.duration();
        }
    }
    private static final Map<Key, Area> AREAS = new LinkedHashMap<>();
    private ClientRegions() {}

    public static void receive(Wire.Region message) {
        var client = Minecraft.getInstance();
        var snapshot = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(snapshot, message.hero()), skill = CueIds.skill(snapshot, hero, message.skill());
        if (client.level == null || message.revision() != snapshot.revision() || hero.isEmpty() || skill.isEmpty()
                || message.duration() < 0 || message.duration() > 12000 || message.age() < 0
                || !finite(point(message)) || !finite(direction(message)) || !Float.isFinite(message.speed())) return;
        Key key = new Key(message.actor(), message.serial());
        if (message.mode() == Wire.REGION_END) { AREAS.remove(key); return; }
        double now = client.level.getGameTime();
        Area area = AREAS.get(key);
        if (message.mode() == Wire.REGION_START) {
            if (AREAS.size() >= 256 && area == null) AREAS.remove(AREAS.keySet().iterator().next());
            AREAS.put(key, new Area(message, hero, skill, now));
        } else if (area != null && message.serverTick() >= area.checkpoint.serverTick()) {
            area.until = now + message.duration();
            if (message.mode() == Wire.REGION_REDIRECT) {
                area.checkpoint = message;
                if ((message.flags() & Wire.REGION_REFLECTED) != 0) {
                    area.reflectionPoint = point(message);
                    area.reflectionNormal = direction(message).normalize();
                }
            }
        }
    }
    public static void clear() { AREAS.clear(); }
    public static void clear(int actor) { AREAS.keySet().removeIf(key -> key.actor == actor); }
    public static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) { clear(); return; }
        AREAS.values().removeIf(area -> area.until <= level.getGameTime());
    }
    public static List<Sample> sample(double frameTick) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Double.isFinite(frameTick)) return List.of();
        List<Sample> result = new ArrayList<>(AREAS.size());
        for (var entry : AREAS.entrySet()) {
            Area state = entry.getValue();
            if (frameTick >= state.until) continue;
            JsonObject area = ClientRoster.object(ClientRoster.skill(state.hero, state.skill), "area");
            double age = Math.max(0, frameTick - state.clientBorn);
            Wire.Region checkpoint = state.checkpoint;
            // START retains the original launch point even when replayed to a late viewer.
            double since = Math.max(0, age - (checkpoint.mode() == Wire.REGION_START ? 0 : checkpoint.age()));
            Vec3 center = state.origin, direction = state.heading;
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            if ((checkpoint.flags() & Wire.REGION_RETURNING) != 0) {
                Vec3 from = point(checkpoint), delta = state.origin.subtract(from);
                center = from.add(delta.normalize().scale(Math.min(delta.length(), since * Math.max(.01, checkpoint.speed()))));
                direction = delta.normalize();
            } else if (anchor.equals("follow")) {
                Entity actor = level.getEntity(entry.getKey().actor);
                if (actor != null) {
                    float partial = (float)Math.clamp(frameTick - level.getGameTime(), 0, 1);
                    center = actor.getPosition(partial).add(0, ClientRoster.number(area, "originHeight", 0), 0);
                    Vec3 look = actor.getViewVector(partial);
                    direction = ClientRoster.number(area, "originHeight", -1) >= 0 ? look
                            : look.multiply(1, 0, 1).normalize();
                }
            } else if (anchor.equals("lock")) {
                Entity target = level.getEntity(checkpoint.target());
                if (target != null) center = target.getPosition((float)Math.clamp(frameTick - level.getGameTime(), 0, 1));
            } else if (anchor.equals("projectile")) {
                Vec3 heading = direction(checkpoint);
                if ((checkpoint.flags() & Wire.REGION_REFLECTED) != 0 && state.reflectionNormal != null)
                    heading = reflect(state.heading, state.reflectionNormal).normalize();
                center = point(checkpoint).add(heading.scale(since * ClientRoster.number(area, "speed", .8)));
                if ((checkpoint.flags() & Wire.REGION_REFLECTED) != 0 && state.reflectionNormal != null)
                    center = center.add(state.reflectionNormal.scale(.06));
                direction = heading;
            } else if (anchor.equals("path")) {
                var path = area.has("path") && area.get("path").isJsonArray() ? area.getAsJsonArray("path") : new JsonArray();
                if (path.size() >= 2) {
                    JsonObject a = path.get(0).getAsJsonObject(), b = path.get(path.size() - 1).getAsJsonObject();
                    for (int i = 1; i < path.size(); i++) if (age <= ClientRoster.number(path.get(i).getAsJsonObject(), "tick", 0)) {
                        a = path.get(i - 1).getAsJsonObject(); b = path.get(i).getAsJsonObject(); break;
                    }
                    double t = Math.clamp((age - ClientRoster.number(a, "tick", 0))
                            / Math.max(1, ClientRoster.number(b, "tick", 0) - ClientRoster.number(a, "tick", 0)), 0, 1);
                    center = offset(state.origin, state.heading, a).lerp(offset(state.origin, state.heading, b), t);
                    if (state.reflectionNormal != null) {
                        center = state.reflectionPoint.add(reflect(center.subtract(state.reflectionPoint), state.reflectionNormal))
                                .add(state.reflectionNormal.scale(.06));
                        direction = reflect(state.heading, state.reflectionNormal).normalize();
                    }
                }
            }
            if (finite(center)) result.add(new Sample(entry.getKey().actor, entry.getKey().serial, state.hero, state.skill,
                    center, direction, age, (int)Math.clamp(Math.ceil(state.until - frameTick), 0, Integer.MAX_VALUE)));
        }
        return result;
    }
    private static Vec3 offset(Vec3 origin, Vec3 direction, JsonObject point) {
        Vec3 front = direction.multiply(1, 0, 1).normalize(), right = new Vec3(-front.z, 0, front.x);
        return origin.add(right.scale(ClientRoster.number(point, "x", 0))).add(0, ClientRoster.number(point, "y", 0), 0)
                .add(front.scale(ClientRoster.number(point, "z", 0)));
    }
    private static Vec3 reflect(Vec3 value, Vec3 normal) { return value.subtract(normal.scale(2 * value.dot(normal))); }
    private static Vec3 point(Wire.Region value) { return new Vec3(value.x(), value.y(), value.z()); }
    private static Vec3 direction(Wire.Region value) { return new Vec3(value.dx(), value.dy(), value.dz()).normalize(); }
    private static boolean finite(Vec3 value) { return Double.isFinite(value.x) && Double.isFinite(value.y) && Double.isFinite(value.z); }
}
