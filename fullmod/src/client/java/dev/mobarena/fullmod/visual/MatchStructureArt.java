package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HealthBarStyle;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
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
    private record Draw(Site site, MatchStructureMesh fixed, MatchStructureMesh animated, HealthBarStyle remoteBar) {}
    private static final Map<Key, MatchStructureMesh> MODELS = new HashMap<>();
    private static JsonObject previous;
    private static MatchMap map;
    private static List<Site> sites = List.of();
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

    private static void update(JsonObject root) {
        if (root == previous) return;
        previous = root;
        sites = List.of();
        if (!root.has("phase") || !root.get("phase").getAsString().equals("playing") || !root.has("units")
                || !root.has("fog") || !root.has("groundY") || !root.has("centerX") || !root.has("centerZ")) return;
        int x = root.get("centerX").getAsInt(), y = root.get("groundY").getAsInt(), z = root.get("centerZ").getAsInt();
        if (map == null || x != map.centerX() || z != map.centerZ() || y != map.groundY()) map = new MatchMap(x, y, z);
        var current = new ArrayList<Site>();
        var units = root.getAsJsonObject("units");
        collect(current, units, y, false);
        collect(current, units, y, true);
        for (int side = 0; side < 2; side++) {
            Vec3 at = map.fountain(side);
            current.add(new Site(-1, side, "fountain", at, new AABB(at, at.add(0, 2.4, 0)).inflate(7, 0, 7), 1, false));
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
            if (!kind.equals("tower") && !kind.equals("nexus") && !kind.equals("inhibitor")) continue;
            Vec3 at = new Vec3(row.get("x").getAsDouble(), y, row.get("z").getAsDouble());
            sites.add(new Site(landmark ? -1 : row.get("id").getAsInt(), row.get("side").getAsInt(), kind, at,
                    new AABB(at, at.add(0, 4.4, 0)).inflate(2, 0, 2), landmark ? 0 : row.get("hp").getAsDouble(),
                    !landmark && row.has("aggro") && row.get("aggro").getAsBoolean()));
        }
    }

    private static MatchStructureMesh build(Key key) {
        MatchStructureMesh mesh = new MatchStructureMesh();
        if (key.kind.equals("tower")) MatchTowerArt.build(mesh, key.red, key.near);
        else MatchCrystalArt.build(mesh, key.kind, key.red, key.near);
        return mesh;
    }

    private static void extract(WorldExtractionContext context) {
        var root = MatchClient.state();
        update(root);
        var client = Minecraft.getInstance();
        var player = client.player;
        if (sites.isEmpty() || player == null) {
            context.worldState().setData(FRAME, List.of());
            return;
        }
        var world = context.world();
        double tick = MatchClient.gameTime(world.getGameTime()) + (MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false));
        double seconds = EngineClock.engineTicksToLegacy(tick, world) / 20.0;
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
            MatchStructureMesh fx = null;
            if (near && live) {
                fx = new MatchStructureMesh();
                double time = seconds + (site.id & 63) * .11;
                if (site.kind.equals("tower")) {
                    double angle = Math.atan2(player.getZ() - at.z, player.getX() - at.x);
                    MatchTowerArt.animate(fx, red, time, site.health, site.aggro, angle);
                } else MatchCrystalArt.animate(fx, site.kind, red, time, site.health);
            }
            boolean remoteBar = live && MobaCamera.active() && site.id >= 0 && (body == null
                    || body.position().distanceToSqr(eye) > 64 * 64 || !player.hasLineOfSight(body));
            draws.add(new Draw(site, mesh, fx, remoteBar ? HealthBarStyle.forUnit(viewerSide, site.side) : null));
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
            context.commandQueue().submitCustomGeometry(matrices, RenderTypes.entityCutoutNoCull(ATLAS, false), (pose, out) -> {
                draw.fixed.emit(pose, out, false);
                if (draw.animated != null) draw.animated.emit(pose, out, false);
            });
            if (draw.animated != null && draw.animated.hasGlow()) {
                context.commandQueue().submitCustomGeometry(matrices, RenderTypes.entityTranslucent(ATLAS, false),
                        (pose, out) -> draw.animated.emit(pose, out, true));
            }
            if (draw.remoteBar != null) {
                double height = switch (draw.site.kind) {
                    case "tower" -> 4.3;
                    case "nexus" -> 3.75;
                    default -> 2.96;
                };
                MatchDistantUnits.bar(context, height, draw.remoteBar, (float) draw.site.health, "", 1.4F);
            }
            matrices.popPose();
        }
    }
}
