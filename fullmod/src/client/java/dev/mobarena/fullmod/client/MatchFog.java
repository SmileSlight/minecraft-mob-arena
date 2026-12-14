package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mobarena.fullmod.match.SightMask;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** The minimap, targeting and ground veil read the same server-issued map. */
public final class MatchFog {
    public record Ward(double x, double z, boolean ally, boolean control, int hp, int seconds, boolean disabled) {}
    private record Strip(int left, int right, int z, int nw, int sw, int se, int ne) {}
    private record Field(int x, int y, int z, String encoded, BitSet visible, List<Strip> strips) {}
    private static Field field;
    private static List<Ward> wards = List.of();
    private static Set<Integer> wardIds = Set.of();
    private static Set<Integer> exposed = Set.of();
    private static final int WIDTH = SightMask.WIDTH;

    private MatchFog() {}

    static void init() {
        CombatVisibility.install(new CombatVisibility.Provider() {
            @Override public boolean entityVisible(Minecraft mc, LivingEntity entity) {
                if (field == null || mc.player == entity) return true;
                if (!inside(entity.position())) return false;
                return mc.player != null && mc.player.isAlliedTo(entity) || wardIds.contains(entity.getId())
                        || exposed.contains(entity.getId()) || visible(entity.getX(), entity.getZ());
            }
            @Override public boolean regionVisible(Minecraft mc, Vec3 point) {
                return field == null || inside(point) && visible(point.x, point.z);
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (field == null || !(entity instanceof LivingEntity living)) return;
            var client = Minecraft.getInstance();
            if (client.level == level && client.player != null && client.player != entity
                    && !client.player.isAlliedTo(entity) && living.getHealth() > 0)
                SkeletonClient.lostSight(entity.getId());
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(MatchFog::render);
    }

    static void clear() {
        field = null;
        wards = List.of();
        wardIds = Set.of();
        exposed = Set.of();
    }

    static void update(JsonObject root) {
        var fog = root.getAsJsonObject("fog");
        if (fog == null) { clear(); return; }
        String encoded = fog.get("mask").getAsString();
        int x = fog.get("x").getAsInt(), y = fog.get("y").getAsInt(), z = fog.get("z").getAsInt();
        if (field == null || x != field.x || y != field.y || z != field.z || !encoded.equals(field.encoded)) {
            var bits = SightMask.decode(encoded);
            field = new Field(x, y, z, encoded, bits, mesh(bits));
        }
        var eyes = new ArrayList<Ward>();
        var ids = new HashSet<Integer>();
        for (var item : fog.getAsJsonArray("wards")) {
            var row = item.getAsJsonObject();
            ids.add(row.get("id").getAsInt());
            eyes.add(new Ward(row.get("x").getAsDouble(), row.get("z").getAsDouble(),
                    row.get("ally").getAsBoolean(), row.get("control").getAsBoolean(),
                    row.get("hp").getAsInt(), row.get("seconds").getAsInt(), row.get("disabled").getAsBoolean()));
        }
        wards = List.copyOf(eyes);
        wardIds = Set.copyOf(ids);
        var revealed = new HashSet<Integer>();
        for (var item : fog.getAsJsonArray("revealed")) revealed.add(item.getAsInt());
        exposed = Set.copyOf(revealed);
    }

    public static boolean visible(double x, double z) {
        if (field == null) return true;
        int index = SightMask.index((int) Math.floor(x) - field.x, (int) Math.floor(z) - field.z);
        return index >= 0 && field.visible.get(index);
    }

    private static boolean inside(Vec3 at) {
        return at.y >= field.y - 5 && at.x > field.x + .5 && at.x < field.x + WIDTH - .5
                && at.z > field.z + .5 && at.z < field.z + WIDTH - .5;
    }

    public static List<Ward> wards() { return wards; }

    public static boolean wardBody(Entity entity) {
        if (field == null) return false;
        if (wardIds.contains(entity.getId())) return true;
        var name = entity.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents text
                && text.getKey().equals("mobarena.object.ward");
    }

    static boolean revealed(LivingEntity entity) {
        return entity != null && exposed.contains(entity.getId());
    }

    // Boundaries get per-vertex alpha. Collapse flat rows into strips once per changed mask.
    private static List<Strip> mesh(BitSet bits) {
        int[] near = new int[WIDTH + 1], far = new int[WIDTH + 1];
        var strips = new ArrayList<Strip>();
        shade(bits, 0, near);
        for (int z = 0; z < WIDTH; z++) {
            shade(bits, z + 1, far);
            for (int left = 0; left < WIDTH;) {
                int right = left + 1;
                if (near[left] == near[right] && far[left] == far[right]) {
                    while (right < WIDTH && near[right + 1] == near[left] && far[right + 1] == far[left]) right++;
                }
                if ((near[left] | near[right] | far[left] | far[right]) != 0)
                    strips.add(new Strip(left, right, z, near[left], far[left], far[right], near[right]));
                left = right;
            }
            int[] tmp = near;
            near = far;
            far = tmp;
        }
        return List.copyOf(strips);
    }

    private static void shade(BitSet bits, int z, int[] row) {
        for (int x = 0; x <= WIDTH; x++) {
            int cover = 0;
            for (int dz = -1; dz <= 0; dz++) {
                for (int dx = -1; dx <= 0; dx++) {
                    int index = SightMask.index(x + dx, z + dz);
                    if (index < 0 || !bits.get(index)) cover++;
                }
            }
            row[x] = cover * 45;
        }
    }

    private static void render(WorldRenderContext context) {
        Field current = field;
        if (current == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var poses = context.matrices();
        int limit = MobaCamera.active() ? 68 : WIDTH;
        int cx = (int) Math.floor(eye.x) - current.x, cz = (int) Math.floor(eye.z) - current.z;
        poses.pushPose();
        poses.translate(current.x - eye.x, current.y - eye.y + .026, current.z - eye.z);
        context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
            for (var strip : current.strips) {
                if (Math.abs(strip.z - cz) > limit || strip.left > cx + limit || strip.right < cx - limit) continue;
                fogVertex(pose, buffer, strip.left, strip.z, strip.nw);
                fogVertex(pose, buffer, strip.left, strip.z + 1, strip.sw);
                fogVertex(pose, buffer, strip.right, strip.z + 1, strip.se);
                fogVertex(pose, buffer, strip.right, strip.z, strip.ne);
            }
        });
        poses.popPose();
        double phase = (System.nanoTime() / 1_000_000L % 6000) * Math.PI / 3000;
        for (var ward : wards) {
            if (Math.abs(ward.x - eye.x) > 72 || Math.abs(ward.z - eye.z) > 72) continue;
            poses.pushPose();
            poses.translate(ward.x - eye.x, current.y - eye.y + .04, ward.z - eye.z);
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(),
                    (pose, buffer) -> prism(pose, buffer, ward, phase));
            poses.popPose();
        }
    }

    private static void fogVertex(PoseStack.Pose pose, VertexConsumer out, int x, int z, int alpha) {
        out.addVertex(pose, x, 0, z).setColor(alpha << 24 | 0x071529);
    }

    /** Split brass crown with a suspended lens and a faceted, team-coloured plinth. */
    private static void prism(PoseStack.Pose pose, VertexConsumer out, Ward ward, double phase) {
        int side = ward.ally ? 0xff70e4ff : 0xffff625c;
        int lens = ward.disabled ? 0xff666d79 : ward.control ? 0xfffe508e : 0xfffbdb65;
        int shine = ward.disabled ? 0xff939aaa : ward.control ? 0xffffc0c8 : 0xfffff3be;
        float bob = ward.disabled ? 0 : (float) Math.sin(phase * 2) * .055f;
        ring(pose, out, .04f, .36f, .14f, .29f, 0xff263040, 0);
        ring(pose, out, .14f, .29f, .19f, .26f, side, 0);
        ring(pose, out, .19f, .26f, .32f, .12f, 0xffc4a065, 0);
        ring(pose, out, .32f, .12f, .51f, .09f, 0xff49576b, 0);
        ring(pose, out, .51f, .09f, .57f, .22f, 0xfff2cd82, 0);
        ring(pose, out, .57f, .22f, .6f, .001f, 0xff493b32, 0);
        ring(pose, out, .64f + bob, .015f, .9f + bob, .235f, lens, phase);
        ring(pose, out, .9f + bob, .235f, 1.12f + bob, .015f, shine, phase);
        for (int i = 0; i < 4; i++) {
            double a = Math.PI * .5 * i;
            float x = (float) Math.cos(a), z = (float) Math.sin(a);
            float dx = -z * .065f, dz = x * .065f;
            out.addVertex(pose, x * .16f - dx, .44f, z * .16f - dz).setColor(0xff705231);
            out.addVertex(pose, x * .32f - dx, .91f, z * .32f - dz).setColor(lens);
            out.addVertex(pose, x * .32f + dx, .91f, z * .32f + dz).setColor(shine);
            out.addVertex(pose, x * .16f + dx, .44f, z * .16f + dz).setColor(0xff9a723c);
        }
    }

    private static void ring(PoseStack.Pose pose, VertexConsumer out, float y0, float r0,
                             float y1, float r1, int color, double angle) {
        for (int i = 0; i < 6; i++) {
            double a = angle + i * Math.PI / 3, b = a + Math.PI / 3;
            float ax = (float) Math.cos(a), az = (float) Math.sin(a);
            float bx = (float) Math.cos(b), bz = (float) Math.sin(b);
            int shade = (i & 1) == 0 ? color : color - ((color & 0xfcfcfc) >>> 2);
            out.addVertex(pose, ax * r0, y0, az * r0).setColor(shade);
            out.addVertex(pose, ax * r1, y1, az * r1).setColor(shade);
            out.addVertex(pose, bx * r1, y1, bz * r1).setColor(shade);
            out.addVertex(pose, bx * r0, y0, bz * r0).setColor(shade);
        }
    }
}
