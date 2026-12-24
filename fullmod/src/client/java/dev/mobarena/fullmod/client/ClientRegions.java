package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import com.google.gson.JsonArray;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Both model and shader renderers reconstruct the same authoritative area at frame time. */
public final class ClientRegions {
    public record Sample(int actor, int serial, String hero, String skill, int target, Vec3 center, Vec3 direction,
                         double age, int remaining, JsonObject definition) {
        public JsonObject area() { return ClientRoster.object(definition, "area"); }
    }
    public record Release(JsonObject definition, Vec3 center, Vec3 direction) {}
    private record Key(int actor, int serial) {}
    private record Recent(Release release, double until) {}
    private static final class Area {
        final String hero, skill;
        final Vec3 origin, heading;
        final boolean serverTimed;
        final double born;
        double lastFlightAge;
        Vec3 lastSwingCenter;
        JsonObject definition;
        Release release;
        float castScale, lengthOverride;
        boolean dragged;
        Wire.Region checkpoint;
        double until;
        Vec3 reflectionPoint, reflectionNormal;
        Area(Wire.Region message, String hero, String skill, double now) {
            this.hero = hero; this.skill = skill;
            origin = point(message); heading = direction(message);
            definition = runtimeDefinition(message, hero, skill);
            serverTimed = ClientRoster.object(definition, "presentation").has("frameProfile");
            born = packetTime(message, now) - message.age();
            checkpoint = message; until = packetTime(message, now) + message.duration();
            castScale = message.castScale(); lengthOverride = message.lengthOverride();
            dragged = (message.flags() & Wire.REGION_DRAGGED) != 0;
            release = new Release(definition, origin, heading);
        }
        double packetTime(Wire.Region message, double receipt) {
            return serverTimed ? message.serverTick() : receipt;
        }
    }
    private static final Map<Key, Area> AREAS = new LinkedHashMap<>();
    private static final Map<Key, Recent> RECENT = new LinkedHashMap<>();
    private ClientRegions() {}

    public static void receive(Wire.Region message) {
        var client = Minecraft.getInstance();
        var snapshot = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(snapshot, message.hero()), skill = CueIds.skill(snapshot, hero, message.skill());
        if (client.level == null || message.revision() != snapshot.revision() || hero.isEmpty() || skill.isEmpty()
                || message.duration() < 0 || message.duration() > 12000 * EngineClock.scale(client.level) || message.age() < 0
                || !finite(point(message)) || !finite(direction(message)) || !Float.isFinite(message.speed())) return;
        if (!Float.isFinite(message.castScale()) || message.castScale() < .1f || message.castScale() > 8
                || !Float.isFinite(message.lengthOverride()) || message.lengthOverride() < -1 || message.lengthOverride() > 128) return;
        Key key = new Key(message.actor(), message.serial());
        double now = MatchClient.gameTime(client.level.getGameTime());
        if (message.mode() == Wire.REGION_END) {
            Area ended = AREAS.remove(key);
            if (ended != null) remember(key, ended.release, now);
            return;
        }
        Area area = AREAS.get(key);
        if ((message.flags() & Wire.REGION_RETURNING) != 0 && (message.mode()==Wire.REGION_START
                || area!=null && message.serverTick()>=area.checkpoint.serverTick())) MotionActions.returning(message);
        if (message.mode() == Wire.REGION_START) {
            if (AREAS.size() >= 256 && area == null) AREAS.remove(AREAS.keySet().iterator().next());
            var created = new Area(message, hero, skill, now);
            AREAS.put(key, created); remember(key, created.release, now);
        } else if (area != null && message.serverTick() >= area.checkpoint.serverTick()) {
            area.until = area.packetTime(message, now) + message.duration();
            boolean dragged = (message.flags() & Wire.REGION_DRAGGED) != 0;
            if (message.castScale() != area.castScale || message.lengthOverride() != area.lengthOverride || dragged != area.dragged) {
                area.definition = runtimeDefinition(message, hero, skill);
                area.castScale = message.castScale(); area.lengthOverride = message.lengthOverride(); area.dragged = dragged;
                area.release = new Release(area.definition, area.origin, area.heading);
                remember(key, area.release, now);
            }
            if (message.mode() == Wire.REGION_REFRESH && SkillShapeGeometry.followsMeleeWindup(
                    area.definition, ClientRoster.object(area.definition, "area"))) {
                area.checkpoint = message;
                area.release = new Release(area.definition, point(message), area.heading);
                remember(key, area.release, now);
            }
            if (message.mode() == Wire.REGION_REDIRECT) {
                area.checkpoint = message;
                if ((message.flags() & Wire.REGION_REFLECTED) != 0) {
                    area.reflectionPoint = point(message);
                    area.reflectionNormal = direction(message).normalize();
                }
            }
        }
    }
    private static void remember(Key key, Release release, double now) {
        if (!RECENT.containsKey(key) && RECENT.size() >= 256) RECENT.remove(RECENT.keySet().iterator().next());
        RECENT.put(key, new Recent(release, now + EngineClock.legacyTicksToEngine(60, Minecraft.getInstance().level)));
    }
    public static Release release(int actor, int serial) {
        var key = new Key(actor, serial); var area = AREAS.get(key);
        if (area != null) return area.release;
        var recent = RECENT.get(key); var level = Minecraft.getInstance().level;
        return recent != null && level != null && recent.until > MatchClient.gameTime(level.getGameTime()) ? recent.release : null;
    }
    public static JsonObject definition(int actor, int serial) {
        var release = release(actor, serial);
        return release == null ? null : release.definition();
    }
    public static void clear() { AREAS.clear(); RECENT.clear(); }
    public static void clear(int actor) { AREAS.keySet().removeIf(key -> key.actor == actor); RECENT.keySet().removeIf(key -> key.actor == actor); }
    public static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) { clear(); return; }
        AREAS.entrySet().removeIf(entry -> {
            if (entry.getValue().until > MatchClient.gameTime(level.getGameTime())) return false;
            remember(entry.getKey(), entry.getValue().release, MatchClient.gameTime(level.getGameTime()));
            return true;
        });
        RECENT.values().removeIf(recent -> recent.until <= MatchClient.gameTime(level.getGameTime()));
    }
    /** Read the original, scaled field directly without resampling unrelated projectiles every frame. */
    public static boolean insideOwnFixedField(LivingEntity actor, String hero, String skill) {
        var projection = ClientArenaGeometry.actor(actor);
        long now = MatchClient.gameTime(actor.level().getGameTime());
        for (Area field : AREAS.values()) {
            if (field.checkpoint.actor() != actor.getId() || now >= field.until
                    || !field.hero.equals(hero) || !field.skill.equals(skill)) continue;
            var shape = ClientRoster.object(field.definition, "area");
            if (!"fixed".equals(ClientRoster.string(shape, "anchor", "fixed"))) continue;
            if (projection != null && Math.abs(projection.surfaceY() - field.origin.y)
                    > dev.mobarena.fullmod.ArenaGeometryPackets.LAYER_TOLERANCE) continue;
            if (ClientArenaGeometry.inside(shape, field.origin, field.origin, field.heading, actor)) return true;
        }
        return false;
    }

    public static List<Sample> sample(double frameTick) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Double.isFinite(frameTick)) return List.of();
        List<Sample> result = new ArrayList<>(AREAS.size());
        for (var entry : AREAS.entrySet()) {
            Area state = entry.getValue();
            if (frameTick >= state.until) continue;
            JsonObject area = ClientRoster.object(state.definition, "area");
            double age = Math.max(0, frameTick - state.born);
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            // Clamp the clock only. Authored turns, reflections and returns still change direction.
            if (anchor.equals("projectile") || anchor.equals("path"))
                age = state.lastFlightAge = Math.max(age, state.lastFlightAge);
            double legacyAge = EngineClock.engineTicksToLegacy(age, level);
            Wire.Region checkpoint = state.checkpoint;
            // START retains the original launch point even when replayed to a late viewer.
            double since = Math.max(0, age - (checkpoint.mode() == Wire.REGION_START ? 0 : checkpoint.age()));
            double legacySince = EngineClock.engineTicksToLegacy(since, level);
            Vec3 center = state.origin, direction = state.heading;
            if ((checkpoint.flags() & Wire.REGION_RETURNING) != 0) {
                Vec3 from = point(checkpoint), delta = state.origin.subtract(from);
                center = from.add(delta.normalize().scale(Math.min(delta.length(), legacySince * Math.max(.01, checkpoint.speed()))));
                direction = delta.normalize();
            } else if (ClientRoster.flag(area, "trackOriginToEnd")) {
                Vec3 lockedEnd = state.origin.add(state.heading.multiply(1, 0, 1).normalize().scale(ClientRoster.number(area, "length", 9)));
                Entity actor = level.getEntity(entry.getKey().actor);
                if (actor != null) {
                    float partial = (float)Math.clamp(frameTick - MatchClient.gameTime(level.getGameTime()), 0, 1);
                    center = actor.getPosition(partial).add(0, ClientRoster.number(area, "originHeight", 0), 0);
                }
                Vec3 toEnd = lockedEnd.subtract(center).multiply(1, 0, 1);
                if (toEnd.lengthSqr() > 1e-4) direction = toEnd.normalize();
            } else if (SkillShapeGeometry.followsMeleeWindup(state.definition, area)) {
                // Hold the final preview while the server contact packet is in flight.
                if (checkpoint.mode() == Wire.REGION_REFRESH) center = state.release.center();
                else {
                    if (state.lastSwingCenter != null) center = state.lastSwingCenter;
                    if (legacyAge < ClientRoster.number(area, "delay", 0)) {
                        Entity actor = level.getEntity(entry.getKey().actor);
                        if (actor != null) {
                            float partial = (float)Math.clamp(frameTick - MatchClient.gameTime(level.getGameTime()), 0, 1);
                            var base = actor.getPosition(partial).add(0, ClientRoster.number(area, "originHeight", 0), 0);
                            state.lastSwingCenter = center = SkillShapeGeometry.fixedCenter(area, base, direction);
                        }
                    }
                }
            } else if (anchor.equals("follow")) {
                Entity actor = level.getEntity(entry.getKey().actor);
                if (actor != null) {
                    float partial = (float)Math.clamp(frameTick - MatchClient.gameTime(level.getGameTime()), 0, 1);
                    center = actor.getPosition(partial).add(0, ClientRoster.number(area, "originHeight", 0), 0);
                    boolean turnable = allowsTurn(state.definition)
                            || actor == Minecraft.getInstance().player && SkeletonClient.isTurnableChargeHeld();
                    Vec3 look = turnable ? SkeletonClient.liveAimDirection(actor, partial) : actor.getViewVector(partial);
                    if (look != null && look.lengthSqr() > 1e-6) {
                        Vec3 flat = look.multiply(1, 0, 1);
                        direction = ClientRoster.number(area, "originHeight", -1) >= 0 && !MobaCamera.active()
                                ? look.normalize()
                                : (flat.lengthSqr() > 1e-6 ? flat.normalize() : direction);
                    }
                }
            } else if (allowsTurn(state.definition) && anchor.equals("fixed")
                    && (legacyAge < ClientRoster.number(area, "delay", 0) || state.definition.has("channel"))) {
                Entity actor = level.getEntity(entry.getKey().actor);
                if (actor != null) {
                    float partial = (float)Math.clamp(frameTick - MatchClient.gameTime(level.getGameTime()), 0, 1);
                    center = actor.getPosition(partial).add(0, ClientRoster.number(area, "originHeight", 0), 0);
                    Vec3 look = SkeletonClient.liveAimDirection(actor, partial);
                    if (look != null && look.horizontalDistanceSqr() > 1e-6) {
                        direction = new Vec3(look.x, 0, look.z).normalize();
                    }
                }
            } else if (area.has("advance")) {
                center = SkillShapeGeometry.advanceCenter(area, state.origin, state.heading, legacyAge);
            } else if (anchor.equals("lock")) {
                Entity target = level.getEntity(checkpoint.target());
                if (target != null) center = target.getPosition((float)Math.clamp(frameTick - MatchClient.gameTime(level.getGameTime()), 0, 1));
            } else if (anchor.equals("projectile")) {
                Vec3 heading = direction(checkpoint);
                if ((checkpoint.flags() & Wire.REGION_REFLECTED) != 0 && state.reflectionNormal != null)
                    heading = reflect(state.heading, state.reflectionNormal).normalize();
                double travel = legacySince * ClientRoster.number(area, "speed", .8);
                if (ClientRoster.flag(state.definition, "_regionProjectile"))
                    travel = Math.min(travel, ClientRoster.number(area, "length", travel));
                center = point(checkpoint).add(heading.scale(travel));
                if ((checkpoint.flags() & Wire.REGION_REFLECTED) != 0 && state.reflectionNormal != null)
                    center = center.add(state.reflectionNormal.scale(.06));
                direction = heading;
                // Only the server's cosmetic split-gel flight has this authored arc.
                // Its separate fixed landing region owns damage; a flight cannot hit.
                JsonObject visualFlight = ClientRoster.object(ClientRoster.object(state.definition, "v9"), "visualFlight");
                if (state.hero.equals("slime") && state.skill.equals("quiver_fragment")
                        && (checkpoint.flags() & Wire.REGION_PROJECTILE) != 0 && !visualFlight.isEmpty()) {
                    double ticks = Math.max(1, checkpoint.duration() + checkpoint.age());
                    double legacyTicks = Math.max(1, EngineClock.engineTicksToLegacy(ticks, level));
                    double t = Math.clamp(age / ticks, 0, 1);
                    double arc = Math.clamp(ClientRoster.number(visualFlight, "arc", 0), 0, 4);
                    center = center.add(0, 4 * arc * t * (1 - t), 0);
                    direction = heading.scale(Math.max(.001, checkpoint.speed()))
                            .add(0, 4 * arc * (1 - 2 * t) / legacyTicks, 0).normalize();
                }
            } else if (anchor.equals("path")) {
                var path = area.has("path") && area.get("path").isJsonArray() ? area.getAsJsonArray("path") : new JsonArray();
                if (path.size() >= 2) {
                    JsonObject a = path.get(0).getAsJsonObject(), b = path.get(path.size() - 1).getAsJsonObject();
                    for (int i = 1; i < path.size(); i++) if (legacyAge <= ClientRoster.number(path.get(i).getAsJsonObject(), "tick", 0)) {
                        a = path.get(i - 1).getAsJsonObject(); b = path.get(i).getAsJsonObject(); break;
                    }
                    double t = Math.clamp((legacyAge - ClientRoster.number(a, "tick", 0))
                            / Math.max(1, ClientRoster.number(b, "tick", 0) - ClientRoster.number(a, "tick", 0)), 0, 1);
                    Vec3 from = offset(state.origin, state.heading, a), to = offset(state.origin, state.heading, b);
                    center = from.lerp(to, t);
                    Vec3 tangent = to.subtract(from);
                    if (tangent.lengthSqr() > .000001) direction = tangent.normalize();
                    if (state.reflectionNormal != null) {
                        center = state.reflectionPoint.add(reflect(center.subtract(state.reflectionPoint), state.reflectionNormal))
                                .add(state.reflectionNormal.scale(.06));
                        direction = reflect(direction, state.reflectionNormal).normalize();
                    }
                }
            }
            if (finite(center)) result.add(new Sample(entry.getKey().actor, entry.getKey().serial, state.hero, state.skill,
                    checkpoint.target(), center, direction, legacyAge,
                    (int)Math.clamp(Math.ceil(EngineClock.engineTicksToLegacy(state.until - frameTick, level)), 0, Integer.MAX_VALUE), state.definition));
        }
        return result;
    }
    private static boolean allowsTurn(JsonObject definition) {
        return ClientRoster.flag(ClientRoster.object(definition, "charge"), "allowTurn")
                || ClientRoster.flag(ClientRoster.object(definition, "channel"), "allowTurn");
    }
    private static JsonObject runtimeDefinition(Wire.Region message, String hero, String skill) {
        var definition = ClientRoster.skill(hero, skill).deepCopy();
        var area = SkillShapeGeometry.resolveArea(definition, message.castScale());
        definition.add("area", area);
        if (definition.has("channel")) {
            var channel = ClientRoster.object(definition, "channel");
            int duration = (int)ClientRoster.number(channel, "durationTicks", 20);
            int interval = (int)ClientRoster.number(channel, "intervalTicks", 0);
            // Use the actual lease. Some channels pulse on deployment and stop just before
            // the end tick, others include a final pulse on that tick.
            int lease = (int)Math.round(EngineClock.engineTicksToLegacy(
                    (long)message.age() + message.duration(), Minecraft.getInstance().level));
            area.addProperty("duration", Math.clamp(lease, 1, 12000));
            if (interval == 0) area.addProperty("delay", duration);
            else {
                area.addProperty("every", Math.max(1, interval));
                // An explicit first pulse can precede one full interval, including tick zero.
                if (!area.has("delay")) {
                    boolean firstPulse = definition.has("effects") && definition.getAsJsonArray("effects").asList().stream()
                            .anyMatch(effect -> ClientRoster.flag(effect.getAsJsonObject(), "firstPulse"));
                    area.addProperty("delay", firstPulse ? 1 : interval);
                }
            }
        }
        if ((message.flags() & Wire.REGION_DRAGGED) != 0 && message.lengthOverride() >= 0) {
            area.addProperty("anchor", "fixed");
            if (!ClientRoster.string(area, "shape", "sphere").equals("line_fan")) area.addProperty("shape", "line");
            area.addProperty("length", message.lengthOverride());
            definition.addProperty("_dragged", true);
            if (definition.has("powderTrail")) {
                // This lease begins only after the server has clipped the actual missile segment.
                // Its lifetime includes the actual wall/endpoint fuse and twelve ticks of afterglow.
                int lease = Math.clamp((int)Math.round(EngineClock.engineTicksToLegacy(message.duration() + message.age(), Minecraft.getInstance().level)), 1, 12000);
                area.addProperty("duration", lease);
                area.addProperty("delay", Math.max(0, lease - 12));
                area.addProperty("width", ClientRoster.number(area, "radius", .65) * 2);
            }
        }
        if ((message.flags() & Wire.REGION_PROJECTILE) != 0) {
            var salvo = ClientRoster.object(definition, "salvo");
            boolean basic = skill.equals("magazine") && hero.equals("pillager");
            area.addProperty("anchor", "projectile"); area.addProperty("shape", "sphere");
            area.addProperty("delay", 0);
            area.addProperty("duration", Math.clamp((int)Math.round(EngineClock.engineTicksToLegacy(message.duration() + message.age(), Minecraft.getInstance().level)), 1, 12000));
            area.addProperty("speed", Math.max(.01, message.speed()));
            if (message.lengthOverride() >= 0) area.addProperty("length", message.lengthOverride());
            if (!salvo.isEmpty()) area.addProperty("radius", ClientRoster.number(salvo, "collisionRadius", .9));
            else if (basic) area.addProperty("radius", (message.flags() & Wire.REGION_EMPOWERED) != 0 ? .18 : .12);
            area.addProperty("_regionProjectile", true);
            definition.addProperty("_regionProjectile", true);
        }
        definition.addProperty("_empowered", (message.flags() & Wire.REGION_EMPOWERED) != 0);
        definition.addProperty("_castScale", message.castScale());
        if ((message.flags() & Wire.REGION_CONSUMED) != 0)
            definition.addProperty("_consumedBuff", ClientRoster.string(definition, "consumeBuff", ""));
        return definition;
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
