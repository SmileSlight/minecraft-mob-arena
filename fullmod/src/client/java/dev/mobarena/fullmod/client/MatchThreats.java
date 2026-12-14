package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.FeedbackPackets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Ground indicators for the local player's active target and immediately relevant towers. */
final class MatchThreats {
    private record Unit(int id, int side, float radius, boolean tower, boolean aggro, double siegeLimit) {}
    private static final Map<Integer, Unit> UNITS = new HashMap<>();
    private static final List<Unit> TOWERS = new ArrayList<>();
    private static final int SEGMENTS = 112;
    private static final float[] X = new float[SEGMENTS + 1], Z = new float[SEGMENTS + 1];
    private static final long CLICK_NS = 3_200_000_000L, HIT_NS = 1_650_000_000L;
    private static JsonObject snapshot;
    private static int room, side, floor;
    private static int inspected = -1, attacked = -1;
    private static long clickTime, hitTime;

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = 2 * Math.PI * i / SEGMENTS;
            X[i] = (float)Math.cos(angle);
            Z[i] = (float)Math.sin(angle);
        }
    }

    private MatchThreats() {}

    static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (snapshot != null && !MatchClient.playing()) clear();
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity.getId() == inspected) inspected = -1;
            if (entity.getId() == attacked) attacked = -1;
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchThreats::render);
    }

    private static void clear() {
        snapshot = null;
        inspected = attacked = -1;
        UNITS.clear();
        TOWERS.clear();
    }

    /** The server omits hidden units and supplies the exact reach against this viewer. */
    private static boolean ready(Minecraft client) {
        if (!MatchClient.playing() || client.level == null || client.player == null
                || client.player.isSpectator() || !client.player.isAlive()) return false;
        var state = MatchClient.state();
        if (state == snapshot) return true;
        int nextRoom = (int)ClientRoster.number(state, "room", -1);
        if (room != nextRoom) clear();
        room = nextRoom;
        side = (int)ClientRoster.number(state, "side", -1);
        floor = (int)ClientRoster.number(state, "groundY", 0);
        snapshot = state;
        UNITS.clear();
        TOWERS.clear();
        var data = ClientRoster.object(state, "units").getAsJsonArray("points");
        if (data != null) for (var entry : data) {
            if (!entry.isJsonObject()) continue;
            var point = entry.getAsJsonObject();
            int id = (int)ClientRoster.number(point, "id", -1);
            double radius = ClientRoster.number(point, "range", 0);
            if (id < 0 || !(radius > 0 && radius <= 64)) continue;
            String kind = ClientRoster.string(point, "k", "");
            if (kind.equals("hero") || kind.equals("nexus") || kind.equals("inhibitor")) continue;
            Unit unit = new Unit(id, (int)ClientRoster.number(point, "side", -1), (float)radius,
                    kind.equals("tower"), ClientRoster.flag(point, "aggro"),
                    ClientRoster.number(point, "siegeLimit", Double.POSITIVE_INFINITY));
            UNITS.put(id, unit);
            if (unit.tower) TOWERS.add(unit);
        }
        if (!UNITS.containsKey(inspected)) inspected = -1;
        if (!UNITS.containsKey(attacked)) attacked = -1;
        return true;
    }

    /** The server supplies a center-to-center cap. Never extend it with cursor or repeat assistance. */
    static double basicReach(Minecraft client, LivingEntity target, double assistedReach) {
        if (!ready(client)) return assistedReach;
        var unit = UNITS.get(target.getId());
        return unit != null && unit.tower ? Math.min(assistedReach, unit.siegeLimit) : assistedReach;
    }

    private static LivingEntity visible(Minecraft client, Unit unit) {
        if (unit == null || !(client.level.getEntity(unit.id) instanceof LivingEntity living)
                || !CombatVisibility.entity(client, living)) return null;
        return living;
    }

    /** Called after the usual combat HUD, shop, ward placement and cast-preview handlers. */
    static void click(Minecraft client, MobaCamera.CursorTarget cursor) {
        if (!ready(client)) return;
        inspected = -1;
        int picked;
        Vec3 from, to;
        if (cursor != null) {
            if (CombatPanels.pointerOverPanel()) return;
            picked = cursor.entity();
            from = client.gameRenderer.getMainCamera().position();
            to = cursor.ground();
        } else {
            picked = client.crosshairPickEntity instanceof LivingEntity living ? living.getId() : -1;
            from = client.player.getEyePosition();
            to = client.level.clip(new ClipContext(from, from.add(client.player.getLookAngle().scale(48)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, client.player)).getLocation();
        }
        if (picked >= 0) {
            Unit direct = UNITS.get(picked);
            if (direct != null && direct.tower && visible(client, direct) != null) inspected = picked;
        } else if (to != null) {
            // The non-colliding plinth and crystal crown extend beyond the living tower anchor.
            double nearest = Double.POSITIVE_INFINITY;
            for (Unit unit : TOWERS) {
                var tower = visible(client, unit);
                if (tower == null) continue;
                double x = tower.getX(), z = tower.getZ();
                var base = new AABB(x - 1.225, floor, z - 1.225, x + 1.225, floor + .7, z + 1.225);
                var body = new AABB(x - 1.06, floor + .7, z - 1.06, x + 1.06, floor + 3.94, z + 1.06);
                var point = body.clip(from, to).or(() -> base.clip(from, to));
                if (point.isPresent() && from.distanceToSqr(point.get()) < nearest) {
                    nearest = from.distanceToSqr(point.get());
                    inspected = unit.id;
                }
            }
        }
        if (inspected >= 0) clickTime = System.nanoTime();
    }

    /** Only a confirmed local hit can reveal a skill target's range. Grouped hits keep one focus. */
    static void hit(FeedbackPackets.Event event, Minecraft client) {
        if (client.player == null || event.actor() != client.player.getId() || !event.kind().equals("hit")
                || event.amount() <= 0 || !ready(client)) return;
        Unit unit = UNITS.get(event.target());
        if (unit == null || unit.side == side || visible(client, unit) == null) return;
        long now = System.nanoTime();
        if (attacked != unit.id && !event.basic() && now - hitTime < 280_000_000L
                && visible(client, UNITS.get(attacked)) != null) return;
        attacked = unit.id;
        hitTime = now;
    }

    private static void render(WorldRenderContext context) {
        var client = Minecraft.getInstance();
        if (client.options.hideGui || !ready(client)) return;
        long now = System.nanoTime();
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 self = client.player.getPosition(partial);
        Unit locked = UNITS.get(SkeletonClient.lockedBasicTarget());
        Unit focus = locked != null ? locked : now - hitTime < HIT_NS ? UNITS.get(attacked) : null;
        if (focus != null && visible(client, focus) == null) focus = null;
        Unit pinned = now - clickTime < CLICK_NS ? UNITS.get(inspected) : null;
        if (pinned == null && focus != null && focus.tower) pinned = focus;
        if (focus != null && !focus.tower && focus.side != side)
            draw(context, client, focus, self, partial, locked == focus ? 1 : fade(hitTime + HIT_NS - now));

        // Show one ambient radius, prioritising a tower firing on us over nearby friendly towers.
        Unit danger = null;
        double best = Double.NEGATIVE_INFINITY;
        for (Unit tower : TOWERS) {
            var entity = visible(client, tower);
            if (entity == null) continue;
            double dx = self.x - entity.getX(), dz = self.z - entity.getZ();
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > tower.radius) continue;
            double score = (tower.aggro ? 1000 : tower.side != side ? 100 : 0)
                    + (tower == pinned ? 40 : 0) - distance;
            if (score > best) { danger = tower; best = score; }
        }
        if (danger != null) draw(context, client, danger, self, partial, 1);
        if (pinned != null && pinned != danger) {
            float alpha = pinned == locked ? 1 : pinned.id == inspected && now - clickTime < CLICK_NS
                    ? fade(clickTime + CLICK_NS - now) : fade(hitTime + HIT_NS - now);
            draw(context, client, pinned, self, partial, alpha);
        }
    }

    private static float fade(long remaining) { return Math.clamp(remaining / 240_000_000f, 0f, 1f); }

    private static void draw(WorldRenderContext context, Minecraft client, Unit unit, Vec3 self,
                             float partial, float alpha) {
        var entity = visible(client, unit);
        if (entity == null || alpha <= 0) return;
        Vec3 at = entity.getPosition(partial), eye = context.worldState().cameraRenderState.pos;
        if (eye.distanceToSqr(at) > 100 * 100) return;
        boolean ally = unit.side == side;
        boolean targeted = unit.tower && unit.aggro && !ally;
        int color = ally ? 0x68d9ec : targeted ? 0xff514c : unit.side < 0 ? 0xf4d18b
                : unit.tower ? 0xffaa70 : 0xf59484;
        float thickness = (float)Math.clamp(eye.distanceTo(at) * .0035, .044, .115);
        if (targeted) thickness *= 1.33f;
        float pulse = targeted ? (float)(.92 + .08 * Math.sin(System.nanoTime() / 180_000_000.0)) : 1;
        float opacity = alpha * pulse * (ally ? .67f : 1);
        float width = thickness;
        double towardsPlayer = Math.atan2(self.z - at.z, self.x - at.x);
        var matrices = context.matrices();
        matrices.pushPose();
        matrices.translate(at.x - eye.x, floor + (unit.tower ? .045 : .059) - eye.y, at.z - eye.z);
        context.commandQueue().submitCustomGeometry(matrices, RenderTypes.debugQuads(), (pose, out) -> {
            float r = unit.radius;
            int step = r > 8 ? 1 : 2;
            int edge = tint(color, opacity, targeted ? 53 : 30);
            int faint = tint(color, opacity, targeted ? 13 : 6);
            int rim = tint(color, opacity, targeted ? 238 : 189);
            int highlight = tint(0xffe6cc, opacity, 228);
            for (int i = 0; i < SEGMENTS; i += step) {
                int j = i + step;
                band(pose, out, i, j, r * .21f, r * .79f, color, faint);
                band(pose, out, i, j, r * .79f, r - width, faint, edge);
                band(pose, out, i, j, r - width, r, rim, rim);
                band(pose, out, i, j, r, r + width * 1.7f, edge, color);
                if (targeted && Math.cos((i + .5) * 2 * Math.PI / SEGMENTS - towardsPlayer) > .982)
                    band(pose, out, i, j, r - 2.6f * width, r - 2f * width, highlight, highlight);
            }
        });
        matrices.popPose();
    }

    private static int tint(int rgb, float opacity, int alpha) {
        return Math.round(alpha * opacity) << 24 | rgb;
    }

    private static void band(PoseStack.Pose pose, VertexConsumer out, int i, int j,
                             float inner, float outer, int inside, int outside) {
        out.addVertex(pose, X[i] * inner, 0, Z[i] * inner).setColor(inside);
        out.addVertex(pose, X[j] * inner, 0, Z[j] * inner).setColor(inside);
        out.addVertex(pose, X[j] * outer, 0, Z[j] * outer).setColor(outside);
        out.addVertex(pose, X[i] * outer, 0, Z[i] * outer).setColor(outside);
    }
}
