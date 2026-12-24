package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.LivingHealthBars;
import dev.mobarena.fullmod.client.ClientMatchMap;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HealthBarStyle;
import dev.mobarena.fullmod.client.HeroSkinPreview;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchMap;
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
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draw-only projection of the current team's public unit list. No proxy ever enters the world. */
public final class MatchDistantUnits {
    private static final RenderStateDataKey<Integer> NATIVE_ID = RenderStateDataKey.create();
    private static final RenderStateDataKey<List<Draw>> FRAME = RenderStateDataKey.create();
    private static final String UNIT_PREFIX = "mobarena.object.unit.";
    private static final Map<Appearance, MatchUnitRig> MESHES = new HashMap<>();
    private static Map<Integer, Track> tracks = new HashMap<>();
    private static JsonObject snapshot;
    private static MatchMap map;
    private static double received;
    private static int room = -1;
    private static boolean registered;

    public record Appearance(String model, int side) {
        private MatchUnitRig rig() {
            return MESHES.computeIfAbsent(this, key -> new MatchUnitRig(key.model, key.side));
        }
    }
    private record Unit(int id, String model, int side, String hero, String skin, String label, String uuid,
                        Vec3 at, float yaw, float health, float swing) {
        boolean monster() { return side < 0 || model.equals("herald"); }
    }
    private record Track(Unit unit, Vec3 from, float yaw, double duration, float stride, float speed) {
        double progress(double elapsed) { return Math.clamp(elapsed / duration, 0, 1); }
        Vec3 position(double elapsed) { return from.lerp(unit.at, progress(elapsed)); }
        float facing(double elapsed) { return Mth.rotLerp((float) progress(elapsed), yaw, unit.yaw); }
        float phase(double elapsed) { return stride + speed * (float) Math.clamp(elapsed, 0, duration); }
    }
    private record Draw(Unit unit, Vec3 at, float yaw, double ticks, float stride, float speed,
                        float swing, float hurt, float hp, HealthBarStyle bar) {}

    private MatchDistantUnits() {}

    /** Synced in the spawn metadata, even before the next team's list of visible units arrives. */
    public static boolean anchor(Entity entity) {
        var name = entity.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents text
                && text.getKey().startsWith(UNIT_PREFIX);
    }

    /** Death snapshots outlive the entry in the minimap. Only cache the finite set of match models. */
    public static Appearance appearance(Entity entity) {
        if (!anchor(entity)) return null;
        var text = (TranslatableContents) entity.getCustomName().getContents();
        return appearance(text.getKey());
    }

    static Appearance appearance(String key) {
        if (!key.startsWith(UNIT_PREFIX)) return null;
        int split = key.lastIndexOf('.');
        if (split < UNIT_PREFIX.length()) return null;
        String kind = key.substring(UNIT_PREFIX.length(), split).toLowerCase(Locale.ROOT);
        return switch (key.substring(split + 1)) {
            case "-1" -> MatchCampArt.height(kind) > 0 ? new Appearance(kind, -1) : null;
            case "0", "1" -> switch (kind) {
                case "front", "back", "cannon", "super" -> new Appearance(kind, key.endsWith("0") ? 0 : 1);
                case "herald" -> new Appearance(kind, -1); // The summoned Herald retains its monster rig.
                default -> null;
            };
            default -> null;
        };
    }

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
        ClientHitFeedback.applyModelTime(state, id);
        if (registered && MobaCamera.active()) state.setData(NATIVE_ID, id);
    }

    private static void update(JsonObject next, double tick) {
        if (next == snapshot) return;
        int newRoom = (int) ClientRoster.number(next, "room", -1);
        var nextMap = ClientMatchMap.from(next);
        double elapsed = tick - received;
        if (newRoom != room || nextMap != map || elapsed < 0 || elapsed > 15) tracks.clear();
        map = nextMap;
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
        double ground = map.groundY();
        for (var item : points) {
            JsonObject point = item.getAsJsonObject();
            String kind = ClientRoster.string(point, "k", "");
            String model = ClientRoster.string(point, "m", kind).toLowerCase(Locale.ROOT);
            int id = (int) ClientRoster.number(point, "id", -1);
            int side = (int) ClientRoster.number(point, "side", -1);
            float hp = (float) ClientRoster.number(point, "hp", -1);
            // The server sends living actors only, rounded to the nearest percent.
            if (id < 0 || !(hp >= 0 && hp <= 1) || side < -1 || side > 1) continue;
            String hero = "", skin = "", label = "", uuid = "";
            if (kind.equals("hero")) {
                if (side < 0) continue;
                hero = ClientRoster.string(point, "hero", "");
                if (hero.isEmpty() || ClientRoster.hero(hero).isEmpty()) continue;
                skin = ClientRoster.string(point, "skin", "default");
                uuid = ClientRoster.string(point, "uuid", "");
                String name = players.getOrDefault(uuid, "");
                label = ClientRoster.name(hero) + (name.isBlank() ? "" : " · " + name);
                model = "hero";
            } else if (kind.equals("minion")) {
                if (side < 0) continue;
                model = switch (model) {
                    case "cannon", "back", "super" -> model;
                    default -> "front";
                };
            } else if (map.singleLane() || MatchCampArt.height(model) <= 0
                    || side != -1 && !model.equals("herald")) continue;
            var at = new Vec3(ClientRoster.number(point, "x", Double.NaN), ClientRoster.number(point, "y", ground),
                    ClientRoster.number(point, "z", Double.NaN));
            float yaw = (float) ClientRoster.number(point, "yaw", 0);
            if (!Double.isFinite(at.x + at.y + at.z) || !Float.isFinite(yaw)) continue;
            if (model.equals("dragon")) label = "小龙 · 风翼龙";
            if (model.equals("herald")) label = "峡谷先锋";
            if (model.equals("baron")) label = "大龙 · 渊脊龙";
            Unit unit = new Unit(id, model, side, hero, skin, label, uuid, at, yaw, hp,
                    (float)ClientRoster.number(point, "swing", -1));
            Track prior = tracks.get(id);
            if (prior == null || !prior.unit.model.equals(model) || !prior.unit.hero.equals(hero)
                    || !prior.unit.uuid.equals(uuid) || prior.unit.side != side || prior.unit.at.distanceToSqr(at) > 16) {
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

    public record HeroPoint(String hero, String uuid, Vec3 feet) {}

    /** Match the moving lane model even when the camera has left the player's loaded chunks. */
    static Vec3 minionFeet(Minecraft mc, int id, float partial) {
        var body = mc.level.getEntity(id);
        if (body != null) return body instanceof LivingEntity living && living.isAlive() && anchor(living)
                ? body.getPosition(partial) : null;
        if (!MobaCamera.active()) return null;
        double tick = EngineClock.engineTicksToLegacy(MatchClient.gameTime(mc.level.getGameTime()) + partial, mc.level);
        update(MatchClient.state(), tick);
        Track track = tracks.get(id);
        if (track == null || !track.unit.hero.isEmpty() || track.unit.monster() || tick - received > 20) return null;
        return track.position(Math.max(0, tick - received));
    }

    /** Read-only target for inspection. Use the exact track drawn in a remote camera, never an old minimap dot. */
    public static HeroPoint heroPoint(Minecraft mc, int id) {
        var root = MatchClient.state();
        if (mc.level == null || mc.player == null || !MobaCamera.active()
                || !"playing".equals(ClientRoster.string(root, "phase", ""))
                || !ClientRoster.object(root, "fog").has("mask")) return null;
        float partial = MatchClient.paused() ? 0 : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double tick = EngineClock.engineTicksToLegacy(MatchClient.gameTime(mc.level.getGameTime()) + partial, mc.level);
        update(root, tick);
        Track track = tracks.get(id);
        if (track == null || track.unit.hero.isEmpty() || track.unit.uuid.isEmpty()
                || tick - received > 20) return null;
        Unit unit = track.unit;
        var nativeEntity = mc.level.getEntity(id);
        if (nativeEntity != null) {
            if (!(nativeEntity instanceof Player player)
                    || !unit.uuid.equals(player.getStringUUID()) || !CombatVisibility.entity(mc, player)) return null;
            return new HeroPoint(unit.hero, unit.uuid, player.getPosition(partial));
        }
        if (!CombatVisibility.overviewVisible(mc, unit.at, id)) return null;
        Vec3 at = track.position(Math.max(0, tick - received));
        return new HeroPoint(unit.hero, unit.uuid, CombatVisibility.overviewVisible(mc, at, id) ? at : unit.at);
    }

    private static void extract(WorldExtractionContext context) {
        var mc = Minecraft.getInstance();
        var root = MatchClient.state();
        context.worldState().setData(FRAME, List.of());
        if (mc.player == null || !ClientRoster.string(root, "phase", "").equals("playing")
                || !ClientRoster.object(root, "fog").has("mask")) {
            snapshot = null;
            map = null;
            tracks.clear();
            return;
        }
        var world = context.world();
        float partial = MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false);
        double tick = EngineClock.engineTicksToLegacy(MatchClient.gameTime(world.getGameTime()) + partial, world);
        update(root, tick);
        double elapsed = Math.max(0, tick - received);
        if (elapsed > 20 || tracks.isEmpty()) return;
        var submitted = new HashSet<Integer>();
        boolean overhead = MobaCamera.active();
        if (overhead) for (var state : context.worldState().entityRenderStates) {
            if (state instanceof LivingEntityRenderState living) {
                Integer id = living.getData(NATIVE_ID);
                if (id != null) submitted.add(id);
            }
        }
        Vec3 eye = context.camera().position();
        int viewerSide = (int) ClientRoster.number(root, "side", -1);
        var visible = new ArrayList<Draw>();
        for (Track track : tracks.values()) {
            Unit u = track.unit;
            boolean hero = !u.hero.isEmpty();
            if (hero && (!overhead || submitted.contains(u.id) || mc.player.getId() == u.id)) continue;
            if (u.at.distanceToSqr(eye) > 80 * 80 || !CombatVisibility.overviewVisible(mc, u.at, u.id)) continue;
            var entity = world.getEntity(u.id);
            if (entity != null && (!(entity instanceof LivingEntity living) || !CombatVisibility.entity(mc, living))) continue;
            if (entity == null && !overhead) continue;
            // Use the native interpolated feet for tracked mobs so aiming and attack rings agree.
            // Unloaded actors use packet interpolation. Both paths share the same pose and materials.
            LivingEntity body = (LivingEntity) entity;
            if (!hero && body != null && !anchor(body)) continue;
            Vec3 at = body == null ? track.position(elapsed) : body.getPosition(partial);
            if (!CombatVisibility.overviewVisible(mc, at, u.id)) at = u.at;
            double pad = u.monster() || !u.hero.isEmpty() ? 3.7 : 1.2;
            if (!context.frustum().isVisible(new AABB(at, at.add(0, 4, 0)).inflate(pad, 0, pad))) continue;
            boolean bar = !hero || body == null || body.position().distanceToSqr(eye) > 64 * 64
                    || !mc.player.hasLineOfSight(body);
            float yaw = body == null ? track.facing(elapsed) : body.getYRot(partial);
            float hurt = body == null ? 0 : Math.clamp((body.hurtTime - partial) / 10f, 0, 1);
            float hp = body == null || hero ? u.health : body.getHealth() / Math.max(1, body.getMaxHealth());
            visible.add(new Draw(u, at, yaw, tick, track.phase(elapsed),
                    elapsed <= track.duration ? track.speed : 0, stroke(u, elapsed), hurt, hp,
                    bar ? HealthBarStyle.forUnit(viewerSide, u.side) : null));
        }
        context.worldState().setData(FRAME, List.copyOf(visible));
    }

    private static float stroke(Unit u, double elapsed) {
        if (!(u.swing >= 0 && u.swing < 1)) return -1;
        int half = switch (u.model) {
            case "front" -> 7;
            case "super" -> 9;
            case "cannon" -> 12;
            default -> 10;
        };
        // Do not predict a hit. The server can still cancel a raised weapon.
        return (float)Math.min(u.swing < .5 ? .49 : 1, u.swing + elapsed / (2 * half));
    }

    private static void render(WorldRenderContext context) {
        var draws = context.worldState().getData(FRAME);
        if (draws == null || draws.isEmpty()) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        Vec3 self = MobaCamera.active() ? LivingHealthBars.selfPosition(context) : null;
        var selfView = self == null ? null : context.worldState().cameraRenderState.orientation
                .transformInverse(self.subtract(eye).toVector3f());
        for (Draw draw : draws) {
            Unit u = draw.unit;
            boolean hero = !u.hero.isEmpty(), monster = u.monster();
            double height = hero ? HeroSkinPreview.height(u.hero) : monster
                    ? MatchCampArt.height(u.model) : MatchLaneArt.height(u.model);
            poses.pushPose();
            poses.translate(draw.at.x - eye.x, draw.at.y - eye.y, draw.at.z - eye.z);
            boolean costumed = hero && HeroSkinPreview.submitDistant(context, u.id, u.hero, u.skin, draw.yaw,
                    draw.ticks * 50, draw.stride, draw.speed);
            if (!costumed) {
                var rig = new Appearance(hero ? "super" : u.model, monster ? -1 : u.side).rig();
                poses.pushPose();
                poses.mulPose(Axis.YP.rotationDegrees(-draw.yaw));
                context.commandQueue().submitCustomGeometry(poses,
                        RenderTypes.entityCutoutNoCull(MatchStructureArt.ATLAS, false),
                        (pose, out) -> rig.emit(pose, out, draw.ticks, u.id, draw.stride,
                                draw.speed, draw.swing, draw.hurt));
                poses.popPose();
            }
            if (costumed) height += dev.mobarena.fullmod.client.rig.RecallPose.barLift(
                    dev.mobarena.fullmod.client.RecallVisuals.progress(u.id));
            if (draw.bar != null && !monster) bar(context, height + .28, draw.bar, draw.hp, u.label, hero ? 1.18F : .72F);
            poses.popPose();
            if (draw.bar != null && monster) campBar(context, draw, eye, selfView);
        }
    }

    private static void campBar(WorldRenderContext context, Draw draw, Vec3 eye, org.joml.Vector3f selfView) {
        var poses = context.matrices();
        var orientation = context.worldState().cameraRenderState.orientation;
        double upY = 1 - 2 * (orientation.x() * orientation.x() + orientation.z() * orientation.z());
        boolean overhead = MobaCamera.active();
        poses.pushPose();
        // Only draw team-visible camps from extract(). Scale both position and size on the
        // same camera ray, so wings and tall horns cannot win the depth test over the HP bar.
        // Preserve ordinary terrain occlusion when the viewer is down at player height.
        if (overhead) poses.scale(.16f, .16f, .16f);
        poses.translate(draw.at.x - eye.x, draw.at.y - eye.y, draw.at.z - eye.z);
        poses.mulPose(orientation);
        double rise = CampBarHeight.rise(draw.unit.model, upY);
        if (selfView != null && selfView.z < -.01f) {
            var unit = orientation.transformInverse(draw.at.subtract(eye).toVector3f());
            double scale = unit.z / selfView.z;
            rise = CampBarHeight.clearSelf(rise, unit.x - selfView.x * scale,
                    unit.y + rise - selfView.y * scale, scale);
        }
        poses.translate(0, rise, 0);
        slices(context, draw.bar, draw.hp, draw.unit.label, .98F, 2);
        poses.popPose();
    }

    public static void fallen(WorldRenderContext context, Appearance appearance, Vec3 position, float yaw,
                              double fall, double sink) {
        var mc = Minecraft.getInstance();
        if (!"playing".equals(ClientRoster.string(MatchClient.state(), "phase", ""))
                || !CombatVisibility.region(mc, position)) return;
        var rig = appearance.rig();
        var poses = context.matrices();
        Vec3 at = position.subtract(context.worldState().cameraRenderState.pos);
        poses.pushPose();
        poses.translate(at.x, at.y + rig.height * (.14 * fall - 2 * sink), at.z);
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.mulPose(Axis.XP.rotationDegrees((float)(-83 * fall)));
        context.commandQueue().submitCustomGeometry(poses, RenderTypes.entityCutoutNoCull(MatchStructureArt.ATLAS, false),
                (pose, out) -> rig.still(pose, out));
        poses.popPose();
    }

    /** Camera-facing, separated HP slices. The world pose is already translated to the actor's feet. */
    static void bar(WorldRenderContext context, double height, HealthBarStyle style, float hp, String label, float size) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        var poses = context.matrices();
        poses.pushPose();
        poses.translate(0, height, 0);
        poses.mulPose(context.worldState().cameraRenderState.orientation);
        slices(context, style, hp, label, size, 0);
        poses.popPose();
    }

    private static void slices(WorldRenderContext context, HealthBarStyle style, float hp, String label, float size, int order) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        var poses = context.matrices();
        poses.scale(.025F * size, -.025F * size, .025F * size);
        context.commandQueue().order(order).submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, out) -> {
            rect(pose, out, -28, 28, -3.5F, -2, 0xff0c1119);
            rect(pose, out, -28, 28, 2, 3.5F, 0xff0c1119);
            float fill = -27 + Math.max(1, 54 * Math.clamp(hp, 0, 1));
            for (int i = 0; i < 9; i++) {
                float x = -27 + i * 6, edge = Math.clamp(fill, x, x + 5.45F);
                rect(pose, out, x, edge, -2, 2, style.light);
                rect(pose, out, edge, x + 6, -2, 2, 0xff10151c);
            }
            rect(pose, out, -28, -27, -2, 2, 0xff0c1119);
            rect(pose, out, 27, 28, -2, 2, 0xff0c1119);
        });
        if (!label.isEmpty()) {
            var text = Component.literal(label).getVisualOrderText();
            poses.scale(.72F, .72F, .72F);
            context.commandQueue().order(order + 1).submitText(poses, -mc.font.width(text) * .5F, -16, text,
                    true, Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, 0xfff7f5e7, 0, 0);
        }
    }

    private static void rect(PoseStack.Pose pose, VertexConsumer out, float x0, float x1, float y0, float y1, int color) {
        if (x1 <= x0) return;
        out.addVertex(pose, x0, y1, 0).setColor(color);
        out.addVertex(pose, x1, y1, 0).setColor(color);
        out.addVertex(pose, x1, y0, 0).setColor(color);
        out.addVertex(pose, x0, y0, 0).setColor(color);
    }
}
