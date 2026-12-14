package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroSkinPreview;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draw-only projection of the current team's public unit list. No proxy ever enters the world. */
public final class MatchDistantUnits {
    private static final RenderStateDataKey<Integer> NATIVE_ID = RenderStateDataKey.create();
    private static final RenderStateDataKey<List<Draw>> FRAME = RenderStateDataKey.create();
    private static final Map<Key, MatchStructureMesh> MESHES = new HashMap<>();
    private static Map<Integer, Track> tracks = new HashMap<>();
    private static JsonObject snapshot;
    private static double received;
    private static int room = -1;
    private static boolean registered;

    private record Key(String model, int side) {}
    private record Unit(int id, String model, int side, String hero, String skin, String label,
                        Vec3 at, float yaw, float health) {}
    private record Track(Unit unit, Vec3 from, float yaw, double duration, float stride, float speed) {
        double progress(double elapsed) { return Math.clamp(elapsed / duration, 0, 1); }
        Vec3 position(double elapsed) { return from.lerp(unit.at, progress(elapsed)); }
        float facing(double elapsed) { return Mth.rotLerp((float) progress(elapsed), yaw, unit.yaw); }
        float phase(double elapsed) { return stride + speed * (float) Math.clamp(elapsed, 0, duration); }
    }
    private record Draw(Unit unit, Vec3 at, float yaw, double ticks, float stride, float speed, boolean bar) {}

    private MatchDistantUnits() {}

    public static void init() {
        if (registered) return;
        registered = true;
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            // Do not bring a just-hidden entity back from an older packet during tracker turnover.
            if (level == Minecraft.getInstance().level) tracks.remove(entity.getId());
        });
        WorldRenderEvents.END_EXTRACTION.register(MatchDistantUnits::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchDistantUnits::render);
    }

    /** Presence in ClientLevel alone does not guarantee that Minecraft submitted a living model. */
    public static void tag(LivingEntityRenderState state, int id) {
        if (registered && MobaCamera.active()) state.setData(NATIVE_ID, id);
    }

    private static void update(JsonObject next, double tick) {
        if (next == snapshot) return;
        int newRoom = (int) ClientRoster.number(next, "room", -1);
        double elapsed = tick - received;
        if (newRoom != room || elapsed < 0 || elapsed > 15) tracks.clear();
        room = newRoom;
        snapshot = next;
        received = tick;
        var points = ClientRoster.object(next, "units").getAsJsonArray("points");
        if (points == null) { tracks.clear(); return; }
        Map<Integer, Track> visible = new HashMap<>();
        Map<String, String> players = new HashMap<>();
        var seats = next.getAsJsonArray("players");
        if (seats != null) for (var raw : seats) {
            JsonObject seat = raw.getAsJsonObject();
            players.put(ClientRoster.string(seat, "id", ""), ClientRoster.string(seat, "name", ""));
        }
        double ground = ClientRoster.number(next, "groundY", 0);
        for (var item : points) {
            JsonObject point = item.getAsJsonObject();
            String kind = ClientRoster.string(point, "k", "");
            String model = ClientRoster.string(point, "m", kind).toLowerCase(Locale.ROOT);
            int id = (int) ClientRoster.number(point, "id", -1);
            int side = (int) ClientRoster.number(point, "side", -1);
            float hp = (float) ClientRoster.number(point, "hp", -1);
            // The server sends living actors only, rounded to the nearest percent.
            if (id < 0 || !(hp >= 0 && hp <= 1) || side < -1 || side > 1) continue;
            String hero = "", skin = "", label = "";
            if (kind.equals("hero")) {
                if (side < 0) continue;
                hero = ClientRoster.string(point, "hero", "");
                if (hero.isEmpty() || ClientRoster.hero(hero).isEmpty()) continue;
                skin = ClientRoster.string(point, "skin", "default");
                String name = players.getOrDefault(ClientRoster.string(point, "uuid", ""), "");
                label = ClientRoster.name(hero) + (name.isBlank() ? "" : " · " + name);
                model = "hero";
            } else if (kind.equals("minion")) {
                if (side < 0) continue;
                model = switch (model) {
                    case "cannon", "back", "super" -> model;
                    default -> "front";
                };
            } else if (side != -1 || MatchCampArt.height(model) <= 0) continue;
            var at = new Vec3(ClientRoster.number(point, "x", Double.NaN), ClientRoster.number(point, "y", ground),
                    ClientRoster.number(point, "z", Double.NaN));
            float yaw = (float) ClientRoster.number(point, "yaw", 0);
            if (!Double.isFinite(at.x + at.y + at.z) || !Float.isFinite(yaw)) continue;
            Unit unit = new Unit(id, model, side, hero, skin, label, at, yaw, hp);
            Track prior = tracks.get(id);
            if (prior == null || !prior.unit.model.equals(model) || !prior.unit.hero.equals(hero)
                    || prior.unit.side != side || prior.unit.at.distanceToSqr(at) > 16) {
                visible.put(id, new Track(unit, at, yaw, 1, id & 7, 0));
            } else {
                Vec3 start = prior.position(elapsed);
                double duration = Math.clamp(elapsed, 1, 5);
                float speed = (float) Math.min(1, start.subtract(at).horizontalDistance() * 3.65 / duration);
                visible.put(id, new Track(unit, start, prior.facing(elapsed), duration, prior.phase(elapsed), speed));
            }
        }
        // Missing IDs disappear immediately, even on an otherwise still-visible tile.
        tracks = visible;
    }

    private static void extract(WorldExtractionContext context) {
        var mc = Minecraft.getInstance();
        var root = MatchClient.state();
        context.worldState().setData(FRAME, List.of());
        if (!MobaCamera.active() || mc.player == null || !ClientRoster.string(root, "phase", "").equals("playing")
                || !ClientRoster.object(root, "fog").has("mask")) {
            snapshot = null;
            tracks.clear();
            return;
        }
        var world = context.world();
        double tick = EngineClock.engineTicksToLegacy(world.getGameTime()
                + context.tickCounter().getGameTimeDeltaPartialTick(false), world);
        update(root, tick);
        double elapsed = Math.max(0, tick - received);
        if (elapsed > 20 || tracks.isEmpty()) return;
        var submitted = new HashSet<Integer>();
        for (var state : context.worldState().entityRenderStates) {
            if (state instanceof LivingEntityRenderState living) {
                Integer id = living.getData(NATIVE_ID);
                if (id != null) submitted.add(id);
            }
        }
        Vec3 eye = context.camera().position();
        var visible = new ArrayList<Draw>();
        for (Track track : tracks.values()) {
            Unit u = track.unit;
            if (submitted.contains(u.id) || mc.player.getId() == u.id || u.at.distanceToSqr(eye) > 80 * 80) continue;
            if (!CombatVisibility.overviewVisible(mc, u.at)) continue;
            var body = world.getEntity(u.id);
            if (body != null && (!(body instanceof LivingEntity living) || !living.isAlive()
                    || living.isSpectator() || living.isInvisibleTo(mc.player))) continue;
            Vec3 at = track.position(elapsed);
            if (!CombatVisibility.overviewVisible(mc, at)) at = u.at;
            double pad = u.side < 0 || !u.hero.isEmpty() ? 3.7 : 1.2;
            if (!context.frustum().isVisible(new AABB(at, at.add(0, 4, 0)).inflate(pad, 0, pad))) continue;
            boolean bar = body == null || body.position().distanceToSqr(eye) > 64 * 64
                    || !mc.player.hasLineOfSight(body);
            visible.add(new Draw(u, at, track.facing(elapsed), tick, track.phase(elapsed),
                    elapsed <= track.duration ? track.speed : 0, bar));
        }
        context.worldState().setData(FRAME, List.copyOf(visible));
    }

    private static MatchStructureMesh mesh(Key key) {
        var m = new MatchStructureMesh();
        if (key.side < 0) MatchCampArt.build(m, key.model);
        else MatchLaneArt.build(m, key.model.equals("hero") ? "super" : key.model, key.side == 1);
        return m;
    }

    private static void render(WorldRenderContext context) {
        var draws = context.worldState().getData(FRAME);
        if (draws == null || draws.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (Draw draw : draws) {
            Unit u = draw.unit;
            boolean hero = !u.hero.isEmpty(), monster = u.side < 0;
            double height = hero ? HeroSkinPreview.height(u.hero) : monster
                    ? MatchCampArt.height(u.model) : MatchLaneArt.height(u.model);
            poses.pushPose();
            poses.translate(draw.at.x - eye.x, draw.at.y - eye.y, draw.at.z - eye.z);
            boolean costumed = hero && HeroSkinPreview.submitDistant(context, u.id, u.hero, u.skin, draw.yaw,
                    draw.ticks * 50, draw.stride, draw.speed);
            if (!costumed) {
                var unitMesh = MESHES.computeIfAbsent(new Key(u.model, u.side), MatchDistantUnits::mesh);
                poses.pushPose();
                poses.mulPose(Axis.YP.rotationDegrees(-draw.yaw));
                poses.translate(0, Math.abs(Math.sin(draw.stride * .69)) * draw.speed * .086, 0);
                float breath = (float) (.012 * Math.sin(draw.ticks * .14 + u.id));
                poses.scale(1, 1 + breath, 1);
                context.commandQueue().submitCustomGeometry(poses,
                        RenderTypes.entityCutoutNoCull(MatchStructureArt.ATLAS, false),
                        (pose, out) -> unitMesh.emit(pose, out, false));
                poses.popPose();
            }
            if (draw.bar) bar(context, height + .28, u.side, u.health, u.label, hero ? 1.18F : monster ? .98F : .72F);
            poses.popPose();
        }
    }

    /** Camera-facing, separated HP slices. The world pose is already translated to the actor's feet. */
    static void bar(WorldRenderContext context, double height, int side, float hp, String label, float size) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        int color = side < 0 ? 0xffeeb857 : side == 0 ? 0xff45c8ff : 0xffff5750;
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(0, height, 0);
        poses.mulPose(context.worldState().cameraRenderState.orientation);
        poses.scale(.025F * size, -.025F * size, .025F * size);
        context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, out) -> {
            rect(pose, out, -28, 28, -3.5F, -2, 0xff0c1119);
            rect(pose, out, -28, 28, 2, 3.5F, 0xff0c1119);
            float fill = -27 + Math.max(1, 54 * Math.clamp(hp, 0, 1));
            for (int i = 0; i < 9; i++) {
                float x = -27 + i * 6, edge = Math.clamp(fill, x, x + 5.45F);
                rect(pose, out, x, edge, -2, 2, color);
                rect(pose, out, edge, x + 6, -2, 2, 0xff10151c);
            }
            rect(pose, out, -28, -27, -2, 2, 0xff0c1119);
            rect(pose, out, 27, 28, -2, 2, 0xff0c1119);
        });
        if (!label.isEmpty()) {
            var text = Component.literal(label).getVisualOrderText();
            poses.scale(.72F, .72F, .72F);
            context.commandQueue().order(1).submitText(poses, -mc.font.width(text) * .5F, -16, text,
                    true, Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, 0xfff7f5e7, 0, 0);
        }
        poses.popPose();
    }

    private static void rect(PoseStack.Pose pose, VertexConsumer out, float x0, float x1, float y0, float y1, int color) {
        if (x1 <= x0) return;
        out.addVertex(pose, x0, y1, 0).setColor(color);
        out.addVertex(pose, x1, y1, 0).setColor(color);
        out.addVertex(pose, x1, y0, 0).setColor(color);
        out.addVertex(pose, x0, y0, 0).setColor(color);
    }
}
