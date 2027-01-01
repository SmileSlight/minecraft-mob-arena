package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.client.mixin.CombatPipelineAccess;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import dev.mobarena.fullmod.server.BasinPalette;
import dev.mobarena.fullmod.visual.MatchDistantUnits;
import dev.mobarena.fullmod.visual.MatchStructureArt;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** The minimap, targeting and ground veil read the same server-issued map. */
public final class MatchFog {
    public record Ward(int id, double x, double z, boolean ally, boolean control, int hp, int seconds, boolean disabled) {}
    private record Strip(int left, int right, int z, int nw, int sw, int se, int ne) {}
    private record Field(int x, int y, int z, MatchMap map, String encoded, BitSet visible, List<Strip> strips) {}
    private static Field field;
    private static List<Ward> wards = List.of();
    private static Set<Integer> wardIds = Set.of();
    private static Set<Integer> exposed = Set.of();
    private static Set<Integer> marked = Set.of();
    private static Set<Integer> actors = Set.of();
    private static final int WIDTH = SightMask.WIDTH;
    // Visibility stays binary. Only the presentation of the static battlefield is softened.
    private static final int HAZE = 0x1c3653;
    private static final int[] DENSITY = {0, 10, 39, 68, 78};
    private static RenderType ground, veil;

    private MatchFog() {}

    private static RenderType layer(String name, boolean opaque) {
        var builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("mobarena", "pipeline/" + name))
                .withVertexShader("core/position_color").withFragmentShader("core/position_color")
                .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
                .withDepthWrite(opaque).withCull(false);
        if (opaque) builder.withoutBlend();
        else builder.withBlend(BlendFunction.TRANSLUCENT);
        var pipeline = CombatPipelineAccess.mobarena$register(builder.build());
        return RenderType.create("mobarena_" + name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    static void init() {
        // These two layers use unlit colours even at low vanilla render distances.
        ground = layer("map_floor", true);
        veil = layer("map_veil", false);
        CombatVisibility.install(new CombatVisibility.Provider() {
            @Override public boolean entityVisible(Minecraft mc, LivingEntity entity) {
                if (field == null || mc.player == entity) return true;
                if (!inside(entity.position())) return false;
                if (mc.player != null && mc.player.isAlliedTo(entity)) return true;
                if (wardBody(entity)) return wardIds.contains(entity.getId());
                // A revealed brush tile can also contain an unseen enemy. The team mask
                // alone must never re-authorise their old body during packet turnover.
                if ((entity instanceof Player || MatchDistantUnits.anchor(entity) || MatchStructureArt.anchor(entity))
                        && !actors.contains(entity.getId())) return false;
                if (exposed.contains(entity.getId())) return true;
                // Vanilla spectators can see invisible bodies, but a waiting player still
                // needs an explicit reveal from their own team to see camouflage.
                return !entity.isInvisible() && (marked.contains(entity.getId()) || visible(entity.getX(), entity.getZ()));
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

    public static boolean active() { return field != null; }

    static void drawMiniMap(MiniMapSight sight, int minX, int minZ, MiniMapSight.Pixel pixels, Runnable upload) {
        var current = field;
        if (current == null) sight.redraw(null, 0, 0, pixels, upload);
        else sight.redraw(current.visible, minX - current.x, minZ - current.z, pixels, upload);
    }

    /** Phantom may select unseen terrain within the match, never a concealed actor. */
    static boolean flybyPoint(Vec3 point) { return field != null && inside(point); }
    public static RenderType groundPipeline() { return ground; }

    static void clear() {
        field = null;
        wards = List.of();
        wardIds = Set.of();
        exposed = Set.of();
        marked = Set.of();
        actors = Set.of();
    }

    static void update(JsonObject root) {
        var map = ClientMatchMap.from(root);
        var fog = root.getAsJsonObject("fog");
        if (fog == null || !fog.has("mask")) {
            // Missing sight may still show the map, never the units on it.
            clear();
            int x = (int)ClientRoster.number(root, "centerX", 0) - WIDTH / 2;
            int y = (int)ClientRoster.number(root, "groundY", 0);
            int z = (int)ClientRoster.number(root, "centerZ", 0) - WIDTH / 2;
            var dark = new BitSet();
            field = new Field(x, y, z, map, "", dark, mesh(dark));
            return;
        }
        String encoded = fog.get("mask").getAsString();
        int x = fog.get("x").getAsInt(), y = fog.get("y").getAsInt(), z = fog.get("z").getAsInt();
        if (field == null || x != field.x || y != field.y || z != field.z
                || map != field.map || !encoded.equals(field.encoded)) {
            var bits = SightMask.decode(encoded);
            field = new Field(x, y, z, map, encoded, bits, mesh(bits));
        }
        var eyes = new ArrayList<Ward>();
        var ids = new HashSet<Integer>();
        for (var item : fog.getAsJsonArray("wards")) {
            var row = item.getAsJsonObject();
            ids.add(row.get("id").getAsInt());
            eyes.add(new Ward(row.get("id").getAsInt(), row.get("x").getAsDouble(), row.get("z").getAsDouble(),
                    row.get("ally").getAsBoolean(), row.get("control").getAsBoolean(),
                    row.get("hp").getAsInt(), row.get("seconds").getAsInt(), row.get("disabled").getAsBoolean()));
        }
        wards = List.copyOf(eyes);
        wardIds = Set.copyOf(ids);
        var revealed = new HashSet<Integer>();
        for (var item : fog.getAsJsonArray("revealed")) revealed.add(item.getAsInt());
        exposed = Set.copyOf(revealed);
        var markedIds = new HashSet<Integer>();
        if (fog.has("marked")) for (var item : fog.getAsJsonArray("marked")) markedIds.add(item.getAsInt());
        marked = Set.copyOf(markedIds);
        // Static landmarks carry no ID and must never authorise a body or health bar.
        var allowed = new HashSet<Integer>();
        var points = ClientRoster.object(root, "units").getAsJsonArray("points");
        if (points != null) for (var item : points) {
            var point = item.getAsJsonObject();
            if (point.has("id")) allowed.add(point.get("id").getAsInt());
        }
        actors = Set.copyOf(allowed);
    }

    public static boolean visible(double x, double z) {
        if (field == null) return true;
        int index = SightMask.index((int) Math.floor(x) - field.x, (int) Math.floor(z) - field.z);
        return index >= 0 && field.visible.get(index);
    }

    private static boolean inside(Vec3 at) {
        return at.y >= field.y - 5 && field.map.inside(at);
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

    static boolean revealedPoint(int id, Vec3 at) {
        return field != null && inside(at) && actors.contains(id) && (marked.contains(id) || exposed.contains(id));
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
            row[x] = DENSITY[cover];
        }
    }

    /** Bound the far corners of the lens on the ground, even at max zoom or on an ultrawide display. */
    private static int reach(double height) {
        var window = Minecraft.getInstance().getWindow();
        double aspect = window.getWidth() / (double)Math.max(1, window.getHeight());
        double pitch = Math.toRadians(MobaCamera.pitch()), tangent = Math.tan(Math.toRadians(MobaCamera.fov() * .5));
        double down = Math.sin(pitch) - Math.cos(pitch) * tangent;
        if (down < .08) return WIDTH + 64;
        double forward = Math.cos(pitch) + Math.sin(pitch) * tangent;
        return (int)Math.ceil((height + 2) * Math.hypot(forward, aspect * tangent) / down) + 3;
    }

    private static void render(WorldRenderContext context) {
        Field current = field;
        if (current == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        var poses = context.matrices();
        boolean overhead = MobaCamera.active() && eye.y > current.y + .2;
        int limit = overhead ? reach(eye.y - current.y) : WIDTH;
        int cx = (int) Math.floor(eye.x) - current.x, cz = (int) Math.floor(eye.z) - current.z;
        if (overhead) {
            // Always back the entire lens, including the rim, empty chunks and the gap
            // between hasChunkAt becoming true and terrain section upload completing.
            poses.pushPose();
            // Keep the bridge's deep cliff faces visible while the veil stays at foot level.
            double backdrop = (current.map.singleLane() ? BasinPalette.MIN : -2) - .06;
            poses.translate(current.x + WIDTH * .5 - eye.x, current.y - eye.y + backdrop,
                    current.z + WIDTH * .5 - eye.z);
            context.commandQueue().order(-2).submitCustomGeometry(poses, ground, (pose, out) -> {
                float r = WIDTH * .5f;
                int shore = current.map.singleLane() ? 0xff173944 : 0xff386063;
                int outer = current.map.singleLane() ? 0xff102635 : 0xff213e4b;
                out.addVertex(pose, -r, 0, -r).setColor(shore);
                out.addVertex(pose, -r, 0,  r).setColor(shore);
                out.addVertex(pose,  r, 0,  r).setColor(shore);
                out.addVertex(pose,  r, 0, -r).setColor(shore);
                horizon(pose, out, r, r + 20, shore, outer);
                horizon(pose, out, r + 20, WIDTH + 128, outer, 0xff102032);
            });
            poses.popPose();
        }
        poses.pushPose();
        // Scale camera-relative XYZ uniformly. Each fog vertex stays on its exact
        // screen ray but the veil now covers tall grass and ridge tops as well.
        if (overhead) poses.scale(.22f, .22f, .22f);
        poses.translate(current.x - eye.x, current.y - eye.y + .026, current.z - eye.z);
        // Tint after terrain and landmarks. A depth-writing debug quad in front of the
        // remote terrain would otherwise hide it entirely regardless of its alpha.
        context.commandQueue().order(1).submitCustomGeometry(poses, veil, (pose, buffer) -> {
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
            if (Math.abs(ward.x - eye.x) > limit || Math.abs(ward.z - eye.z) > limit) continue;
            poses.pushPose();
            poses.translate(ward.x - eye.x, current.y - eye.y + .04, ward.z - eye.z);
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(),
                    (pose, buffer) -> prism(pose, buffer, ward, phase));
            poses.popPose();
        }
    }

    // Anchor the colour transition to the map rim so it stays still while panning.
    private static void horizon(PoseStack.Pose pose, VertexConsumer out, float inner, float outer, int a, int b) {
        int x = -1, z = -1;
        for (int i = 0; i < 4; i++) {
            out.addVertex(pose, x * inner, 0, z * inner).setColor(a);
            out.addVertex(pose, x * outer, 0, z * outer).setColor(b);
            int nextZ = -x;
            x = z;
            z = nextZ;
            out.addVertex(pose, x * outer, 0, z * outer).setColor(b);
            out.addVertex(pose, x * inner, 0, z * inner).setColor(a);
        }
    }

    private static void fogVertex(PoseStack.Pose pose, VertexConsumer out, int x, int z, int alpha) {
        out.addVertex(pose, x, 0, z).setColor(alpha << 24 | HAZE);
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
