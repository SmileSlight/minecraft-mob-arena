package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientMatchMap;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HealthBarStyle;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.StructureProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Client-side masonry and lens animation. The server owns selection, vision and destruction. */
public final class MatchStructureArt {
    static final Identifier ATLAS = Identifier.fromNamespaceAndPath("mobarena", "textures/entity/arena/structure.png");
    private static final RenderStateDataKey<List<Draw>> FRAME = RenderStateDataKey.create();
    private record Key(String kind, boolean red, boolean near) {}
    private record Site(int id, int side, String kind, Vec3 pos, AABB bounds, double health, boolean aggro) {}
    private record Draw(Site site, MatchStructureMesh fixed, MatchStructureMesh animated,
                        HealthBarStyle remoteBar, MatchTowerFall.Pose collapse, int plates,
                        MatchStructureMesh lens, double time) {}
    private record Fall(Site site, double start) {}
    private static final Map<Key, MatchStructureMesh> MODELS = new HashMap<>();
    private static JsonObject previous;
    private static List<Site> sites = List.of();
    private static List<Fall> falls = List.of();
    private static boolean registered;

    private MatchStructureArt() {}

    public static void init() {
        if (registered) return;
        registered = true;
        WorldRenderEvents.END_EXTRACTION.register(MatchStructureArt::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchStructureArt::render);
    }

    public static boolean anchor(Entity entity) {
        var name = entity.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents text
                && text.getKey().equals("mobarena.object.structure");
    }

    private static void update(JsonObject root, double seconds) {
        if (root == previous) return;
        var prior = previous != null && root.has("room") && root.get("room").equals(previous.get("room"))
                ? falls : List.<Fall>of();
        previous = root;
        sites = List.of();
        falls = List.of();
        if (!root.has("phase") || !root.get("phase").getAsString().equals("playing") || !root.has("units")
                || !root.has("fog") || !root.has("groundY") || !root.has("centerX") || !root.has("centerZ")) return;
        var map = ClientMatchMap.from(root);
        var current = new ArrayList<Site>();
        var units = root.getAsJsonObject("units");
        collect(current, units, map.groundY(), false);
        collect(current, units, map.groundY(), true);
        // Only a server-confirmed break may animate. Missing landmarks can also mean lost sight.
        var events = units.getAsJsonArray("towerFalls");
        if (events != null && !events.isEmpty()) {
            var falling = new ArrayList<Fall>();
            for (var e : events) {
                var row = e.getAsJsonObject();
                int id = row.get("id").getAsInt(), side = row.get("side").getAsInt();
                Vec3 at = new Vec3(row.get("x").getAsDouble(), map.groundY(), row.get("z").getAsDouble());
                double start = seconds - row.get("age").getAsDouble() / 20.0;
                for (Fall old : prior) {
                    if (old.site.id == id && old.site.pos.equals(at) && Math.abs(start - old.start) < .25) {
                        start = old.start;
                        break;
                    }
                }
                falling.add(new Fall(new Site(id, side, "tower", at,
                        new AABB(at, at.add(0, 8, 0)).inflate(8, .3, 8), 0, false), start));
            }
            falls = List.copyOf(falling);
        }
        for (int side = 0; side < 2; side++) {
            Vec3 at = map.fountain(side);
            current.add(new Site(-1, side, "fountain", at, new AABB(at, at.add(0, 3.4, 0)).inflate(7, 0, 7), 1, false));
        }
        sites = List.copyOf(current);
    }

    private static void collect(List<Site> sites, JsonObject units, int y, boolean landmark) {
        // Never infer a destroyed building from its lane slot. The server issues static
        // landmarks separately, without entity IDs, health, combat state or targeting.
        var points = units.getAsJsonArray(landmark ? "landmarks" : "points");
        if (points == null) return;
        for (var element : points) {
            var row = element.getAsJsonObject();
            String kind = row.get("k").getAsString();
            var profile = StructureProfile.of(kind);
            if (profile == null) continue;
            Vec3 at = new Vec3(row.get("x").getAsDouble(), y, row.get("z").getAsDouble());
            sites.add(new Site(landmark ? -1 : row.get("id").getAsInt(), row.get("side").getAsInt(), kind, at,
                    new AABB(at, at.add(0, profile.barY() + .55, 0)).inflate(2.3, 0, 2.3), landmark ? 0 : row.get("hp").getAsDouble(),
                    !landmark && row.has("aggro") && row.get("aggro").getAsBoolean()));
        }
    }

    private static MatchStructureMesh build(Key key) {
        MatchStructureMesh mesh = new MatchStructureMesh();
        if (key.kind.equals("tower")) MatchTowerArt.build(mesh, key.red, key.near);
        else if (key.kind.equals("lens")) MatchTowerArt.lens(mesh, key.red, key.near);
        else MatchCrystalArt.build(mesh, key.kind, key.red, key.near);
        return mesh;
    }

    private static void extract(WorldExtractionContext context) {
        var root = MatchClient.state();
        var world = context.world();
        double tick = MatchClient.gameTime(world.getGameTime()) + (MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false));
        double seconds = EngineClock.engineTicksToLegacy(tick, world) / 20.0;
        update(root, seconds);
        var client = Minecraft.getInstance();
        var player = client.player;
        if (sites.isEmpty() || player == null) {
            context.worldState().setData(FRAME, List.of());
            return;
        }
        Vec3 eye = context.camera().position();
        int viewerSide = (int) ClientRoster.number(root, "side", -1);
        var draws = new ArrayList<Draw>();
        for (Site site : sites) {
            Vec3 at = site.pos;
            double distance = at.distanceToSqr(eye);
            if (distance > 108 * 108 || !context.frustum().isVisible(site.bounds)) continue;
            boolean visible = MobaCamera.active() ? CombatVisibility.overviewVisible(client, at)
                    : CombatVisibility.region(client, at);
            if (!visible && !MobaCamera.active()) continue;
            boolean live = visible && (site.id >= 0 || site.kind.equals("fountain"));
            Entity body = site.id < 0 ? null : world.getEntity(site.id);
            if (body != null && (!body.isAlive() || !anchor(body))) continue;
            boolean near = distance < 39 * 39, red = site.side == 1;
            var mesh = MODELS.computeIfAbsent(new Key(site.kind, red, near), MatchStructureArt::build);
            var lens = site.kind.equals("tower")
                    ? MODELS.computeIfAbsent(new Key("lens", red, near), MatchStructureArt::build) : null;
            double time = live ? seconds + (site.id & 63) * .11 : 0;
            MatchStructureMesh fx = null;
            if (near && live) {
                fx = new MatchStructureMesh();
                if (site.kind.equals("tower")) {
                    double angle = Math.atan2(player.getZ() - at.z, player.getX() - at.x);
                    MatchTowerArt.animate(fx, red, time, site.health, site.aggro, angle);
                } else MatchCrystalArt.animate(fx, site.kind, red, time, site.health);
            }
            int plates = live && site.kind.equals("tower") ? MatchTowerBar.plates(root, site.id) : -1;
            boolean local = live && body != null && body.position().distanceToSqr(eye) <= 64 * 64 && player.hasLineOfSight(body);
            boolean remoteBar = live && site.id >= 0 && (plates >= 0 ? local || MobaCamera.active() : !local && MobaCamera.active());
            draws.add(new Draw(site, mesh, fx, remoteBar ? HealthBarStyle.forUnit(viewerSide, site.side) : null,
                    null, plates, lens, time));
        }
        for (Fall fall : falls) {
            var site = fall.site;
            double age = Math.max(0, seconds - fall.start), distance = eye.distanceToSqr(site.pos);
            if (age >= 2.4 || distance > 108 * 108 || !context.frustum().isVisible(site.bounds)) continue;
            // The tower can itself be its team's final source of sight. Keep its authorised
            // masonry under the fog, without disclosing any attacker or projectile.
            if (MobaCamera.active()) {
                if (site.side != viewerSide && !CombatVisibility.overviewVisible(client, site.pos)) continue;
            } else if (!CombatVisibility.region(client, site.pos)) continue;
            boolean near = distance < 39 * 39, red = site.side == 1;
            var tower = MODELS.computeIfAbsent(new Key("tower", red, near), MatchStructureArt::build);
            var debris = new MatchStructureMesh();
            var collapse = MatchTowerFall.animate(debris, red, near, age, site.id);
            draws.add(new Draw(site, tower, debris, null, collapse, -1, null, 0));
        }
        context.worldState().setData(FRAME, List.copyOf(draws));
    }

    private static void render(WorldRenderContext context) {
        var draws = context.worldState().getData(FRAME);
        if (draws == null || draws.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var matrices = context.matrices();
        for (Draw draw : draws) {
            Vec3 pos = draw.site.pos;
            matrices.pushPose();
            matrices.translate(pos.x - eye.x, pos.y - eye.y, pos.z - eye.z);
            var rock = RenderTypes.entityCutoutNoCull(ATLAS, false);
            if (draw.collapse == null) {
                context.commandQueue().submitCustomGeometry(matrices, rock, (pose, out) -> {
                    draw.fixed.emit(pose, out, false);
                    if (draw.animated != null) draw.animated.emit(pose, out, false);
                });
                if (draw.fixed.hasGlow())
                    context.commandQueue().submitCustomGeometry(matrices, RenderTypes.entityTranslucent(ATLAS, false),
                            (pose, out) -> draw.fixed.emit(pose, out, true));
                if (draw.lens != null) {
                    matrices.pushPose();
                    matrices.translate(0, MatchTowerArt.LENS + .052 * Math.sin(2.2 * draw.time), 0);
                    matrices.mulPose(new org.joml.Quaternionf().rotationY((float)(.39 * draw.time)));
                    context.commandQueue().submitCustomGeometry(matrices, rock, (pose, out) -> draw.lens.emit(pose, out, false));
                    context.commandQueue().submitCustomGeometry(matrices, RenderTypes.entityTranslucent(ATLAS, false),
                            (pose, out) -> draw.lens.emit(pose, out, true));
                    matrices.popPose();
                }
            } else {
                if (draw.collapse.visible()) {
                    matrices.pushPose();
                    draw.collapse.apply(matrices);
                    context.commandQueue().submitCustomGeometry(matrices, rock, (pose, out) -> draw.fixed.emit(pose, out, false));
                    matrices.popPose();
                }
                context.commandQueue().submitCustomGeometry(matrices, rock, (pose, out) -> draw.animated.emit(pose, out, false));
            }
            if (draw.animated != null && draw.animated.hasGlow()) {
                context.commandQueue().submitCustomGeometry(matrices, RenderTypes.entityTranslucent(ATLAS, false),
                        (pose, out) -> draw.animated.emit(pose, out, true));
            }
            if (draw.remoteBar != null) {
                if (draw.plates >= 0) MatchTowerBar.draw(context, draw.remoteBar, (float) draw.site.health, draw.plates);
                else MatchDistantUnits.bar(context, StructureProfile.of(draw.site.kind).barY(), draw.remoteBar,
                        (float) draw.site.health, "", 1.4F);
            }
            matrices.popPose();
        }
    }
}
