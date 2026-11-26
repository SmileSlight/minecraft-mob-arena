package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientObjects;
import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.BowCycle;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Client-owned artwork. No displays, colliders, particles or blocks are created in the world. */
public final class SkeletonVisuals {
    private SkeletonVisuals() {}

    private enum Mesh {
        BOOMERANG("boomerang"), ARROW("arrow"), KICK("bone_kick"), DRAW("bone_draw"),
        STAKES("palisade"), CORE("palisade_core"), LINE("edge_12"), AIM_ARROW("arrow_12"),
        RING("fine_circle"), WARD("ward"), STRIDE("stride"), TELEGRAPH("telegraph"), SEGMENT("segment");

        final ItemStack stack;
        Mesh(String name) {
            stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", "fx/" + name));
        }
    }

    private record Timed(Wire.Fx fx, String kind, long start, long updated, Vec3 origin, Vec3 previous, Vec3 direction, int serial) {}
    private enum CastSource { CUE, REGION, LEGACY_ZONE }

    static boolean isPalisade(String hero, String skill, JsonObject area) {
        return "skeleton".equals(hero) && "palisade".equals(skill)
                && "ring".equals(ClientRoster.string(area, "shape", ""))
                && "ground".equals(ClientRoster.string(area, "anchor", ""));
    }

    private record Piece(ItemStackRenderState model, Vec3 at, Quaternionf rotation,
                         float width, float height, float depth, int packedLight, boolean softenNearCamera) {}
    private static boolean renderingOwnCloseEffect;

    public static boolean renderingOwnCloseEffect() { return renderingOwnCloseEffect; }
    private static final RenderStateDataKey<List<Piece>> FRAME = RenderStateDataKey.create();
    private static final RenderStateDataKey<List<GroundSkillGuide.Quad>> GUIDE = RenderStateDataKey.create();
    private static final List<Timed> active = new ArrayList<>();
    private static ClientLevel timeline;
    public static final String RIFT_MARK = "enderman_offended_060";
    private static final String RIFT_STATUS = "status:" + RIFT_MARK;

    public static boolean hasRiftMark(Entity target) {
        if (target.level() != timeline) return false;
        long now = timeline.getGameTime();
        for (Timed t : active) {
            if (t.fx.owner() == target.getId() && RIFT_STATUS.equals(t.kind)
                    && now - t.updated < t.fx.duration()) return true;
        }
        return false;
    }
    private static final Map<String, ItemStack> ITEM_CACHE = new HashMap<>();
    private static RangeCache range;
    private static GuideCache skillGuide;
    private static long lastRangeQueryTick = Long.MIN_VALUE;
    private record GuideCache(long tick, JsonObject skill, boolean projected, List<GroundSkillGuide.Quad> quads) {}
    private record RangeCache(long tick, List<GroundSkillGuide.Quad> quads) {}

    public static void init() {
        WorldRenderEvents.END_EXTRACTION.register(SkeletonVisuals::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(SkeletonVisuals::render);
    }
    public static void clear() {
        active.clear(); range = null; skillGuide = null; lastRangeQueryTick = Long.MIN_VALUE; timeline = Minecraft.getInstance().level;
    }
    public static void cue(Wire.Cue cue) {
        var snapshot = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(snapshot, cue.hero());
        String skill = CueIds.skill(snapshot, hero, cue.skill());
        String kind;
        if (cue.skill() == -1) {
            kind = switch (cue.phase()) {
                case Wire.CUE_CAST, Wire.CUE_PROJECTILE -> "basic:" + hero + "|" + cue.serial()
                        + ((cue.flags() & Wire.CUE_EMPOWERED) != 0 ? "|charged" : "");
                case Wire.CUE_FIELD_END -> "basic_end:" + hero + "|" + cue.serial();
                default -> "";
            };
        } else {
            if (cue.phase() != Wire.CUE_CAST) return;
            var runtime = ClientRegions.release(cue.actor(), cue.serial());
            JsonObject definition = runtime == null ? ClientRoster.skill(hero, skill) : runtime.definition();
            JsonObject area = ClientRoster.object(definition, "area");
            // Persistent casts have a region. Instant strikes use the release cue so their mesh
            // remains visible after the one-tick gameplay region ends.
            if (!area.isEmpty() && !instantRelease(area)) return;
            kind = "skill:" + hero + "|" + skill;
        }
        if (!kind.isEmpty()) effect(new Wire.Fx(kind, cue.actor(), cue.x(), cue.y(), cue.z(), cue.dx(), cue.dy(), cue.dz(), cue.duration()), cue.serial());
    }

    private static void world(ClientLevel level) {
        if (timeline == level) return;
        active.clear();
        range = null;
        skillGuide = null;
        lastRangeQueryTick = Long.MIN_VALUE;
        timeline = level;
    }

    private static boolean instantRelease(JsonObject area) {
        return ClientRoster.number(area, "duration", 1) - ClientRoster.number(area, "delay", 0) <= 1;
    }

    public static void effect(Wire.Fx fx) {
        effect(fx, -1);
    }
    public static boolean hasStatus(int actor, String id) {
        var level = Minecraft.getInstance().level;
        if (level == null || level != timeline) return false;
        String kind = "status:" + id;
        long tick = level.getGameTime();
        return active.stream().anyMatch(t -> t.fx.owner() == actor && t.kind.equals(kind) && tick - t.updated < t.fx.duration());
    }
    private static void effect(Wire.Fx fx, int cueSerial) {
        var level = Minecraft.getInstance().level;
        world(level);
        if (level == null) return;
        String kind = fx.kind();
        if (kind.startsWith("zone_end:")) {
            String serial = kind.substring("zone_end:".length());
            active.removeIf(t -> t.kind.startsWith("zone:" + serial + ":"));
            return;
        }
        if (kind.startsWith("object_end:")) {
            String serial = kind.substring("object_end:".length());
            active.removeIf(t -> t.kind.startsWith("object:") && t.kind.endsWith(":" + serial));
            return;
        }
        if (kind.startsWith("status_end:")) {
            String id = kind.substring("status_end:".length());
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("status:" + id));
            return;
        }
        if (kind.equals("clear")) {
            active.removeIf(t -> t.fx.owner() == fx.owner());
            return;
        }
        boolean positioned = kind.startsWith("zone:") || kind.startsWith("object:") || kind.startsWith("status:");
        Timed previous = positioned ? active.stream().filter(t -> t.fx.owner() == fx.owner() && t.kind.equals(kind)).findFirst().orElse(null) : null;
        if (positioned) active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals(kind));
        if (kind.startsWith("basic_end:")) {
            var ended = ClientRoster.parseBasic(kind);
            active.removeIf(t -> {
                if (t.fx.owner() != fx.owner() || !t.kind.startsWith("basic:")) return false;
                var attack = ClientRoster.parseBasic(t.kind);
                return attack.hero().equals(ended.hero()) && attack.serial().equals(ended.serial());
            });
            return;
        }
        if (kind.startsWith("q_")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.startsWith("q_"));
            if (kind.equals("q_end")) return;
        } else if (kind.equals("basic_end")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("basic"));
            return;
        } else if (kind.equals("shield_end")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("ward"));
            return;
        } else if (kind.equals("r")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("r_warn"));
        }
        Vec3 origin = new Vec3(fx.x(),fx.y(),fx.z());
        Vec3 dir = new Vec3(fx.dx(),fx.dy(),fx.dz());
        long tick = level.getGameTime();
        if (active.size() >= 1024) active.removeFirst();
        active.add(new Timed(fx,kind,previous == null ? tick : previous.start,tick,origin,previous == null ? origin : previous.origin,dir,cueSerial));
        if (kind.equals("w") || kind.equals("e"))
            active.add(new Timed(fx,"ward",tick,tick,origin,origin,dir,cueSerial));
    }

    private static void extract(WorldExtractionContext context) {
        ClientLevel level = context.world();
        world(level);
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        long tick = level.getGameTime();
        var frame = new Frame(level, partial, context.camera().position());
        active.removeIf(t -> tick - t.updated >= t.fx.duration());
        var client = Minecraft.getInstance();
        if (client.player != null) {
            frame.basicRange(client.player);
            frame.preview(client.player, SkeletonClient.previewSlot());
        }
        double frameTick = tick + partial;
        for (var area : ClientRegions.sample(frameTick)) if (area.center().distanceToSqr(frame.eye) < 100 * 100) frame.semanticRegion(area);
        for (var object : ClientObjects.sample(frameTick)) if (object.center().distanceToSqr(frame.eye) < 100 * 100) frame.semanticObject(object);
        for (Timed t : active) {
            Entity subject=t.kind.startsWith("status:")?level.getEntity(t.fx.owner()):null;
            Vec3 visibleAt=subject==null?t.origin:subject.position();
            if (visibleAt.distanceToSqr(frame.eye) < 100 * 100) frame.effect(t, (float)(tick - t.start) + partial);
        }
        context.worldState().setData(FRAME, frame.pieces);
        context.worldState().setData(GUIDE, frame.guides);
    }

    private static void render(WorldRenderContext context) {
        List<Piece> pieces = context.worldState().getData(FRAME);
        if (pieces == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        var guides = context.worldState().getData(GUIDE);
        if (guides != null && !guides.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                for (GroundSkillGuide.Quad quad : guides) {
                    guideVertex(pose, buffer, quad.a(), eye, quad.startColor());
                    guideVertex(pose, buffer, quad.b(), eye, quad.startColor());
                    guideVertex(pose, buffer, quad.c(), eye, quad.endColor());
                    guideVertex(pose, buffer, quad.d(), eye, quad.endColor());
                }
            });
        }
        for (Piece piece : pieces) {
            poses.pushPose();
            poses.translate(piece.at.x - eye.x, piece.at.y - eye.y, piece.at.z - eye.z);
            poses.mulPose(piece.rotation);
            poses.scale(piece.width, piece.height, piece.depth);
            renderingOwnCloseEffect = piece.softenNearCamera;
            try {
                piece.model.submit(poses, context.commandQueue(), piece.packedLight, OverlayTexture.NO_OVERLAY, 0);
            } finally {
                renderingOwnCloseEffect = false;
                poses.popPose();
            }
        }
    }

    private static void guideVertex(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer,
                                    Vec3 point, Vec3 eye, int color) {
        buffer.addVertex(pose, (float) (point.x - eye.x), (float) (point.y - eye.y), (float) (point.z - eye.z)).setColor(color);
    }

    private static final class Frame {
        final ClientLevel level;
        final float partial;
        final Vec3 eye;
        final int firstPersonActor;
        int effectOwner = -1;
        final List<Piece> pieces = new ArrayList<>();
        final List<GroundSkillGuide.Quad> guides = new ArrayList<>();
        final EnumMap<Mesh,ItemStackRenderState> models = new EnumMap<>(Mesh.class);
        final Map<String,ItemStackRenderState> catalogModels = new HashMap<>();
        GroundSkillGuide projection;
        Frame(ClientLevel level, float partial, Vec3 eye) {
            this.level = level;
            this.partial = partial;
            this.eye = eye;
            Minecraft mc = Minecraft.getInstance();
            firstPersonActor = mc.player != null && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()
                    ? mc.player.getId() : -1;
        }
        private boolean closeToCamera(Vec3 at, float x, float y, float z) {
            if (firstPersonActor < 0 || firstPersonActor != effectOwner) return false;
            // Vanilla item elements fit in [-16, 32] model units. Only inspect individual
            // faces when the posed item could intersect the first-person clearance sphere.
            double reach = 1.5 + 3 * Math.max(x, Math.max(y, z));
            return at.distanceToSqr(eye) < reach * reach;
        }
        void piece(Mesh mesh, Vec3 at, Quaternionf rotation, float x, float y, float z) {
            piece(mesh, at, rotation, x, y, z, LightTexture.FULL_BRIGHT);
        }
        void piece(Mesh mesh, Vec3 at, Quaternionf rotation, float x, float y, float z, int packedLight) {
            var model = models.computeIfAbsent(mesh, key -> {
                var state = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, key.stack,
                        ItemDisplayContext.NONE, level, null, 0);
                return state;
            });
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z, packedLight, closeToCamera(at,x,y,z)));
        }
        void piece(String selector, Vec3 at, Quaternionf rotation, float x, float y, float z) {
            var model = catalogModels.computeIfAbsent(selector, key -> {
                ItemStack stack = ITEM_CACHE.computeIfAbsent(key, item -> {
                    ItemStack value = new ItemStack(Items.PAPER);
                    value.set(DataComponents.ITEM_MODEL, item.contains(":")?Identifier.parse(item):Identifier.fromNamespaceAndPath("mobarena", item));
                    return value;
                });
                var state = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, level, null, 0);
                return state;
            });
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z, LightTexture.FULL_BRIGHT, closeToCamera(at,x,y,z)));
        }
        void ring(Mesh mesh, Vec3 center, float radius) {
            piece(mesh, center, new Quaternionf(), radius*2, .4f, radius*2);
        }
        void line(Vec3 a, Vec3 b, boolean head) {
            if (projection != null) {
                projection.line(a, b, head);
                return;
            }
            var d = b.subtract(a);
            if (d.lengthSqr() < .000001) return;
            if (head) piece(Mesh.AIM_ARROW, a.add(b).scale(.5), facing(d), .075f,.032f,(float)d.length()/12);
            else piece(Mesh.SEGMENT, a.add(b).scale(.5), facing(d), .64f,1,(float)d.length());
        }
        private Quaternionf facing(Vec3 d) {
            if(d.lengthSqr()<.000001) return new Quaternionf();
            Vec3 n = d.normalize();
            return new Quaternionf().rotationTo(0,0,1,(float)n.x,(float)n.y,(float)n.z);
        }
        private HitResult clip(Player player, Vec3 from, Vec3 to) {
            return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        }
        void basicRange(Player player) {
            var client = Minecraft.getInstance();
            if (!SkeletonClient.active() || !player.isAlive() || player.isSpectator() || client.screen != null
                    || client.getOverlay() != null || !client.isWindowActive() || player.getInventory().getSelectedSlot() != 0
                    || !ClientRoster.basic(SkeletonClient.model(player.getMainHandItem())) || SkeletonClient.previewSlot() != 0
                    || !SkeletonClient.attackRangeVisible()) {
                range = null;
                return;
            }
            long now = level.getGameTime();
            // The query clock survives loss of focus, skill previews and weapon swaps.
            if (range == null || now - range.tick >= 2) {
                if (lastRangeQueryTick != Long.MIN_VALUE && now - lastRangeQueryTick < 2) return;
                lastRangeQueryTick = now;
                float radius = Math.clamp(SkeletonClient.attackRange(), .1f, 64);
                var guide = new GroundSkillGuide(level, player, true, true);
                guide.sightFrom(player.getEyePosition(partial));
                guide.attackRange(player.getPosition(partial), radius);
                range = new RangeCache(now, guide.geometry());
            }
            guides.addAll(range.quads);
        }
        private Vec3 aim(Player player, double distance, boolean floor) {
            Vec3 from = player.getEyePosition(), look = MobaCamera.active()
                    ? SkeletonClient.previewDirection() : player.getLookAngle();
            var hit = clip(player, from, from.add(look.scale(distance)));
            Vec3 end = hit.getLocation();
            if (!floor) return end;
            if (hit.getType() != HitResult.Type.MISS) end = end.subtract(look.scale(.02));
            var surface = level.clip(new ClipContext(end.add(0,.05,0), end.add(0,-8,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return surface.getType() != HitResult.Type.MISS && surface.getDirection() == Direction.UP
                    ? surface.getLocation().add(0,.035,0) : null;
        }
        private Entity aimedEnemy(Player player, double distance) {
            Vec3 from = player.getEyePosition(), end = aim(player, distance, false);
            var hit = ProjectileUtil.getEntityHitResult(level, player, from, end, new AABB(from, end).inflate(.35),
                    e -> e instanceof LivingEntity && e != player && e.isAlive() && !e.isSpectator() && !(e instanceof ArmorStand), .15f);
            if (hit == null || player.isAlliedTo(hit.getEntity()) || hit.getEntity() instanceof Player other
                    && (other.getAbilities().invulnerable || !player.canHarmPlayer(other))) return null;
            return hit.getEntity();
        }
        private Vec3 horizontal(Vec3 direction) {
            Vec3 flat = new Vec3(direction.x,0,direction.z);
            return flat.lengthSqr() < .001 ? new Vec3(0,0,1) : flat.normalize();
        }
        private Vec3 offset(Vec3 origin, Vec3 direction, JsonObject point) {
            double x = ClientRoster.number(point,"x",0), y = ClientRoster.number(point,"y",0), z = ClientRoster.number(point,"z",0);
            return origin.add(direction.x*z-direction.z*x,y,direction.z*z+direction.x*x);
        }
        private void circle(Vec3 center, double radius) {
            if (projection != null) {
                projection.circle(center, radius);
                return;
            }
            int count = 40;
            for (int i=0;i<count;i++) {
                double a=Math.PI*2*i/count, b=Math.PI*2*(i+1)/count;
                line(center.add(Math.sin(a)*radius,0,Math.cos(a)*radius),center.add(Math.sin(b)*radius,0,Math.cos(b)*radius),false);
            }
        }
        private void rectangle(Vec3 center, Vec3 forward, double start, double end, double width) {
            if (projection != null) {
                projection.channel(center.add(forward.scale(start)), center.add(forward.scale(end)), width, forward, false);
                return;
            }
            Vec3 side = new Vec3(-forward.z,0,forward.x).scale(width);
            Vec3 a=center.add(forward.scale(start)), b=center.add(forward.scale(end));
            line(a.add(side),b.add(side),false); line(a.subtract(side),b.subtract(side),false);
            line(a.add(side),a.subtract(side),false); line(b.add(side),b.subtract(side),false);
        }
        private void outline(JsonObject area, Vec3 center, Vec3 look) {
            Vec3 direction=horizontal(look);
            String shape=ClientRoster.string(area,"shape","sphere");
            double radius=ClientRoster.number(area,"radius",2.5), length=ClientRoster.number(area,"length",5);
            if (shape.equals("cross")) {
                if (projection != null) {
                    projection.cross(center, direction, length, radius);
                    return;
                }
                rectangle(center,direction,-length,length,radius);
                rectangle(center,new Vec3(-direction.z,0,direction.x),-length,length,radius);
            } else if (shape.equals("line") || shape.equals("box")) {
                rectangle(center,direction,0,length,shape.equals("box")?ClientRoster.number(area,"width",radius*2)/2:radius);
            } else if (shape.equals("cone")) {
                double half=Math.toRadians(ClientRoster.number(area,"angle",70)/2), heading=Math.atan2(direction.x,direction.z);
                if (projection != null) {
                    projection.cone(center, direction, length, half);
                    return;
                }
                Vec3 previous=center.add(Math.sin(heading-half)*length,0,Math.cos(heading-half)*length);
                line(center,previous,false);
                for (int i=1;i<=24;i++) {
                    double angle=heading-half+2*half*i/24;
                    Vec3 point=center.add(Math.sin(angle)*length,0,Math.cos(angle)*length);
                    line(previous,point,false); previous=point;
                }
                line(center,previous,false);
            } else {
                if (projection != null && shape.equals("ring")) {
                    projection.disc(center, radius, ClientRoster.number(area,"innerRadius",radius*.5),
                            ClientRoster.number(area,"centerRadius",0));
                    return;
                }
                circle(center,radius);
                if (shape.equals("ring")) {
                    double inner=ClientRoster.number(area,"innerRadius",radius*.5), core=ClientRoster.number(area,"centerRadius",0);
                    if (inner>0) circle(center,inner);
                    if (core>0) circle(center,core);
                }
            }
        }
        private void genericPreview(Player player, int slot, JsonObject skill) {
            JsonObject area = ClientRoster.object(skill, "area");
            JsonObject charge = ClientRoster.object(skill, "charge");
            if (!charge.isEmpty() && (!charge.has("scaleRadius") || ClientRoster.flag(charge, "scaleRadius"))) {
                double low = ClientRoster.number(charge, "minMultiplier", 1);
                double high = ClientRoster.number(charge, "maxMultiplier", low);
                double fraction = Math.clamp(SkeletonClient.previewChargeTicks()
                        / Math.max(1, ClientRoster.number(charge, "maxTicks", 1)), 0, 1);
                double scale = Math.clamp(low + (high - low) * fraction, .1, 8);
                area = area.deepCopy();
                for (String key : List.of("radius", "length", "width", "innerRadius", "centerRadius"))
                    if (area.has(key)) area.addProperty(key, Math.min(128, ClientRoster.number(area, key, 0) * scale));
            }
            Vec3 base=player.position(), look=MobaCamera.active()
                    ? SkeletonClient.previewDirection() : player.getLookAngle(), direction=horizontal(look);
            boolean sight = !ClientRoster.string(area, "occlusion", "sight").equals("ignore");
            if (sight) projection.sightFrom(player.getEyePosition());
            var drag = ClientRoster.object(skill, "drag");
            var travel = ClientRoster.object(skill, "travel");
            String travelImpact = ClientRoster.string(travel, "impact", "");
            if (travelImpact.equals("landing")) {
                mobility(base, ClientRoster.number(travel, "distance", 5) * SkillValues.movementScale(skill));
                return;
            }
            if (skill.has("drag") && SkeletonClient.previewOrigin() != null) {
                var lineArea = area.deepCopy();
                Vec3 start = SkeletonClient.previewOrigin(), end = MobaCamera.aimPoint();
                double maximum = ClientRoster.number(drag, "maxLength", 12);
                Vec3 delta = end.subtract(start).multiply(1, 0, 1);
                Vec3 heading = horizontal(delta);
                Vec3 finish = start.add(heading.scale(Math.min(maximum, delta.length())));
                lane(start.add(0, .045, 0), finish.add(0, .045, 0),
                        ClientRoster.number(lineArea, "radius", 2.5), heading);
                projection.castRange(base.add(0, .045, 0), ClientRoster.number(drag, "startRange", 10));
                return;
            }
            if (area.size()==0) {
                boolean targeted=false;
                if (skill.has("effects")) for (var element:skill.getAsJsonArray("effects")) {
                    var effect=element.getAsJsonObject();
                    String type=ClientRoster.string(effect,"type","");
                    if (type.equals("dash") || type.equals("recoil") || type.equals("blink") && !ClientRoster.string(effect,"key","forward").equals("return")) {
                        var state = SkeletonClient.state();
                        int rank = switch(slot) { case 2 -> state.q(); case 3 -> state.w(); case 4 -> state.e(); default -> state.r(); };
                        double amount = (ClientRoster.number(effect, "amount", .5)
                                + ClientRoster.number(effect, "perRank", 0) * Math.max(0, rank - 1))
                                * SkillValues.movementScale(skill);
                        double distance = type.equals("blink") ? amount : MotionCurve.dashDistance(amount);
                        mobility(base, distance);
                        return;
                    }
                    if (type.equals("terrain")) {
                        var foot = player.position().add(direction.scale(3));
                        rectangle(foot, direction, -.5, .5, 1.5);
                        return;
                    }
                    if (type.equals("object") && Set.of("bank","tear","feint","salvo").contains(ClientRoster.string(effect,"key",""))) {
                        var opts = ClientRoster.object(effect, "object");
                        String key = ClientRoster.string(effect,"key","");
                        double range = ClientRoster.number(opts,"range",key.equals("bank") ? 12 : key.equals("feint") ? 18 : 24);
                        lane(player.getEyePosition(), aim(player,range,false), ClientRoster.number(opts,"collisionRadius",key.equals("bank") ? .28 : .5),direction);
                        return;
                    }
                    targeted |= ClientRoster.string(effect,"target","self").equals("enemy");
                }
                if (targeted) {
                    double reach = ClientRoster.targetRange(skill, area);
                    var target = aimedEnemy(player, reach);
                    if (target != null) circle(target.position(),target.getBbWidth()*.5+.1);
                    projection.castRange(base.add(0, .045, 0), reach);
                }
                else circle(base.add(0,.06,0),.72);
                return;
            }
            String anchor=ClientRoster.string(area,"anchor","fixed");
            Vec3 origin=base.add(0,ClientRoster.number(area,"originHeight",.045),0);
            if (anchor.equals("ground") || anchor.equals("lock")) {
                double reach = anchor.equals("lock") ? ClientRoster.targetRange(skill, area)
                        : ClientRoster.number(drag, "startRange", ClientRoster.number(area, "range", 10));
                Vec3 center;
                if (anchor.equals("lock")) {
                    Entity target=aimedEnemy(player,reach);
                    center=target == null ? null : target.position();
                } else center=aim(player,reach,true);
                if (center!=null) {
                    if (sight) projection.sightFrom(center.add(0,.35,0));
                    outline(area,center,direction);
                }
                projection.castRange(base.add(0, .045, 0), reach);
            } else if (anchor.equals("projectile")) {
                // Age zero is at the origin; the server retires a zone before advancing at duration.
                double distance=ClientRoster.number(area,"speed",.8)*Math.max(0,ClientRoster.number(area,"duration",1)-1);
                Vec3 heading=ClientRoster.number(area,"originHeight",-1)>=0 ? look : direction;
                Vec3 end=travelEnd(player,area,origin,origin.add(heading.scale(distance)));
                lane(origin,end,ClientRoster.number(area,"radius",2.5),direction);
            } else if (anchor.equals("path") && area.has("path")) {
                Vec3 previous=origin;
                double radius=ClientRoster.number(area,"radius",2.5);
                boolean movingLine = ClientRoster.string(area,"shape","sphere").equals("line");
                Vec3 reach = direction.scale(ClientRoster.number(area,"length",5));
                if (movingLine) outline(area,origin,direction);
                for (var raw:area.getAsJsonArray("path")) {
                    Vec3 point=offset(origin,direction,raw.getAsJsonObject());
                    if (previous.distanceToSqr(point)<.0001) continue;
                    // A returning path retraces its outgoing lane. Draw that footprint once.
                    if (point.distanceToSqr(origin)<.0001 && ClientRoster.string(area,"obstacle","stop").equals("return")) break;
                    Vec3 end=travelEnd(player,area,previous,point);
                    if (movingLine) {
                        outline(area,end,direction);
                        line(previous,end,false);
                        line(previous.add(reach),end.add(reach),false);
                    } else lane(previous,end,radius,horizontal(point.subtract(previous)));
                    if (end.distanceToSqr(point)>.000001) break;
                    previous=point;
                }
            } else outline(area,origin,direction);
            if (travelImpact.equals("field"))
                mobility(base, ClientRoster.number(travel, "distance", 5) * SkillValues.movementScale(skill));
        }

        private void mobility(Vec3 origin, double distance) {
            projection.mobility(origin.add(0, .048, 0), Math.clamp(distance, 0, 32),
                    ClientControl.allowsCast() && !ClientControl.locksMove());
        }
        private Vec3 travelEnd(Player player, JsonObject area, Vec3 from, Vec3 to) {
            if (ClientRoster.string(area, "obstacle", "stop").equals("ignore")) return to;
            double height = ClientRoster.number(area, "originHeight", -1) < 0 ? .5 : 0;
            return clip(player, from.add(0,height,0), to.add(0,height,0)).getLocation().add(0,-height,0);
        }
        private void lane(Vec3 from, Vec3 to, double radius, Vec3 heading) {
            if (projection != null) {
                projection.channel(from, to, radius, heading, true);
                return;
            }
            Vec3 side=new Vec3(-heading.z,0,heading.x).scale(radius);
            line(from,to,true);
            line(from.add(side),to.add(side),false);
            line(from.subtract(side),to.subtract(side),false);
        }
        void preview(Player player, int slot) {
            var client = Minecraft.getInstance();
            if (slot < 2 || slot > 5 || !SkeletonClient.active() || !player.isAlive() || player.isSpectator()
                    || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return;
            if (ClientRoster.hero(SkeletonClient.hero()).size()>0) {
                String hero = SkeletonClient.hero();
                JsonObject skill = ClientRoster.skill(hero, ClientRoster.skillId(hero,slot,true));
                boolean projected = MobaCamera.active();
                long tick = level.getGameTime();
                if (skillGuide == null || skillGuide.tick != tick) {
                    projection = new GroundSkillGuide(level, player, projected, false);
                    genericPreview(player, slot, skill);
                    skillGuide = new GuideCache(tick, skill, projected, projection.geometry());
                    projection = null;
                }
                if (skillGuide.skill == skill && skillGuide.projected == projected) guides.addAll(skillGuide.quads);
                return;
            }
            Vec3 base = player.getPosition(partial), look = player.getViewVector(partial);
            if (slot == 2) {
                Vec3 from = base.add(0,1.25,0), to = clip(player,from,from.add(look.scale(8))).getLocation();
                Vec3 side = new Vec3(look.z,0,-look.x).normalize().scale(.8);
                line(from,to,true);
                line(from.add(side),to.add(side),false);
                line(from.subtract(side),to.subtract(side),false);
            } else if (slot == 3) {
                double yaw = Math.toRadians(player.getYRot());
                Vec3 from = base.add(0,.16,0);
                var state = SkeletonClient.state();
                double rank = state == null ? 1 : Math.max(1,state.w());
                // Show the takeoff impulse. The landing spot depends on terrain and mid-air movement.
                Vec3 to = from.add(new Vec3(Math.sin(yaw),.13,-Math.cos(yaw)).scale(2.5+rank*.25));
                line(from,clip(player,from,to).getLocation(), true);
            } else if (slot == 4) {
                ring(Mesh.RING,base.add(0,.06,0),.68f);
            } else {
                Vec3 from = player.getEyePosition(partial), to = from.add(look.scale(12));
                HitResult hit = clip(player,from,to);
                if (hit.getType() != HitResult.Type.MISS) to = hit.getLocation().subtract(look.scale(.02));
                var ground = level.clip(new ClipContext(to,to.add(0,-8,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
                if (ground.getType() != HitResult.Type.MISS && ground.getDirection() == Direction.UP)
                    zone(Mesh.RING,ground.getLocation().add(0,.035,0));
            }
        }
        void zone(Mesh mesh, Vec3 center) {
            ring(mesh,center,3.4f);
            ring(mesh,center,2);
            ring(mesh,center,.65f);
        }
        void semanticRegion(ClientRegions.Sample sample) {
            effectOwner = sample.actor();
            cast(sample.hero(), sample.skill(), sample.center(), sample.direction(), (float)sample.age(),
                    sample.remaining(), CastSource.REGION, sample.definition());
        }
        void semanticObject(ClientObjects.Sample sample) {
            effectOwner = sample.actor();
            boolean pad = sample.kind().equals("pad");
            float scale = pad ? 1.8f : sample.kind().contains("blob") ? .45f : .72f;
            piece("fx/object/" + sample.kind(), sample.center(), pad ? new Quaternionf()
                    : facing(sample.direction()).rotateY((float)sample.age() * .12f), scale, pad ? .55f : scale, scale);
        }
        void effect(Timed t, float age) {
            effectOwner = t.fx.owner();
            Vec3 pos = t.origin;
            Entity owner = level.getEntity(t.fx.owner());
            Vec3 feet = owner == null ? pos : owner.getPosition(partial);
            if(t.kind.startsWith("zone:")) {
                String[] tag=t.kind.split(":",3);
                var skill=tag.length==3?ClientRoster.parseHeroSkill(tag[2]):null;
                if(skill==null) return;
                float blend=(float)Math.clamp((level.getGameTime()-t.updated+partial)/2,0,1);
                cast(skill.hero(),skill.skill(),t.previous.lerp(pos,blend),t.direction,age,
                        t.fx.duration() - (level.getGameTime() - t.updated + partial), CastSource.LEGACY_ZONE);
                return;
            }
            if(t.kind.startsWith("object:")) {
                String[] tag=t.kind.split(":",3);
                if(tag.length!=3) return;
                float blend=(float)Math.clamp((level.getGameTime()-t.updated+partial)/2,0,1);
                boolean pad=tag[1].equals("pad");
                float scale=pad?1.8f:tag[1].contains("blob")?.45f:.72f;
                piece("fx/object/"+tag[1],t.previous.lerp(pos,blend),pad?new Quaternionf():facing(t.direction).rotateY(age*.12f),scale,pad?.55f:scale,scale);
                return;
            }
            if(t.kind.startsWith("status:")) {
                if(owner==null || !owner.isAlive() || owner.isInvisible()) return;
                String requested=t.kind.substring("status:".length());
                String id=ClientRoster.statusModel(requested)?requested:"mark";
                if (RIFT_MARK.equals(requested)) {
                    var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
                    piece("fx/status/" + ClientRoster.assetKey(id), feet.add(0, owner.getBbHeight() + .36, 0),
                            new Quaternionf(camera.rotation()), .85f, .85f, .85f);
                    return;
                }
                var status=dev.mobarena.fullmod.data.ArenaCatalog.clientSnapshot().buffs().get(requested);
                String mechanic=ClientRoster.string(status,"mechanic","");
                boolean fixed=List.of("root","grounded","grab","tether","silence","stun","sleep","suppression").contains(mechanic);
                Quaternionf rotation=fixed?Axis.YP.rotationDegrees(owner==null?0:180-owner.getYRot()):Axis.YP.rotation(age*.045f);
                piece("fx/status/"+ClientRoster.assetKey(id),feet.add(0,.85,0),rotation,.8f,.8f,.8f);
                return;
            }
            if(t.kind.startsWith("skill:")) {
                var skill=ClientRoster.parseHeroSkill(t.kind.substring("skill:".length()));
                if(skill==null) return;
                var runtime = t.serial < 0 ? null : ClientRegions.release(t.fx.owner(), t.serial);
                JsonObject definition = runtime == null ? ClientRoster.skill(skill.hero(),skill.skill()) : runtime.definition();
                JsonObject area=ClientRoster.object(definition,"area");
                if(area.isEmpty() || age < 8)
                    cast(skill.hero(),skill.skill(),runtime == null ? pos : runtime.center(),
                            runtime == null ? t.direction : runtime.direction(), age,t.fx.duration()-age,CastSource.CUE,definition);
                return;
            }
            if(t.kind.startsWith("basic:")) {
                var basic=ClientRoster.parseBasic(t.kind);
                if(ClientRoster.ranged(basic.hero())) {
                    JsonObject weapon=ClientRoster.object(ClientRoster.hero(basic.hero()),"weapon");
                    float speed=(float)ClientRoster.number(weapon,"projectileSpeed",3);
                    piece(ClientRoster.projectileSelector(basic.hero(),basic.charged()),pos.add(t.direction.scale(age*speed)),facing(t.direction),1,1,1);
                }
                return;
            }
            if(t.kind.startsWith("hit:") || t.kind.startsWith("crit:")) {
                String hero=t.kind.substring(t.kind.indexOf(':')+1);
                float size=.24f+.15f*age/Math.max(1,t.fx.duration());
                if(t.kind.startsWith("crit:")) size*=1.6f;
                piece(ClientRoster.weaponSelector(hero,true,-1),pos,Axis.YP.rotation(age*.2f),size,size,size);
                return;
            }
            switch (t.kind) {
                case "q_out", "q_back" -> {
                    Vec3 at = pos.add(t.direction.scale(.8 * age));
                    Quaternionf spin = facing(t.direction).rotateZ(.16f).rotateY(age*.72f);
                    piece(Mesh.BOOMERANG,at,spin,.96f,.96f,.96f);
                }
                case "basic" -> piece(Mesh.ARROW,pos.add(t.direction.scale(Math.min(dev.mobarena.fullmod.HeroRoster.SKELETON.attackRange(),age*3))),
                        facing(t.direction),1.15f,1.15f,1.15f);
                case "w" -> {
                    if (age < 8) piece(Mesh.KICK,pos.add(0,.29,0),facing(t.direction),1.3f,1,1);
                }
                case "ward" -> ring(Mesh.WARD,feet.add(0,.09,0),t.fx.kind().equals("e")?.67f:.6f);
                case "e" -> {
                    for (int i=0;i<3;i++) {
                        double theta=age*.095+i*Math.PI*2/3;
                        var at=feet.add(Math.cos(theta)*.64,.78+.10*Math.sin(theta*2),Math.sin(theta)*.64);
                        piece(Mesh.DRAW,at,Axis.YP.rotation((float)-theta),.5f,.60f,.5f);
                    }
                }
                case "r_warn" -> zone(Mesh.TELEGRAPH,pos.add(0,.025,0));
                case "r" -> {
                    palisade(pos, 3.4f, 2f, .65f, age, t.fx.duration()-age);
                }
                case "stride" -> {
                    var ring = .67f+.1f*(float)Math.sin(age*.36);
                    ring(Mesh.STRIDE,feet.add(0,.14,0),ring+.08f);
                }
                case "hit" -> {
                    float scale=.32f+.38f*age/t.fx.duration();
                    piece(Mesh.KICK,pos,Axis.YP.rotation(age*.3f),scale,scale,scale);
                }
            }
        }
        private void palisade(Vec3 center, float outer, float inner, float core, float activeAge, float remaining) {
            if (activeAge < 0) {
                // The public warning marks the two damaging bands even for late observers.
                Vec3 ground = center.add(0, .025, 0);
                ring(Mesh.RING, ground, outer);
                if (inner > 0) ring(Mesh.RING, ground, inner);
                if (core > 0) ring(Mesh.RING, ground, core);
                return;
            }
            float rise = Math.clamp(Math.min(activeAge / 3, remaining / 5), .04f, 1f);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(center.add(0, 1, 0)));
            // The authored ring's stake centers are 21 model units from its origin (16 units/block).
            float ringScale = (outer + inner) * .5f * 16f / 21f;
            piece(Mesh.STAKES, center, new Quaternionf(), ringScale, 1.55f * rise, ringScale, light);
            if (core > 0) {
                // The central plinth is 15 model units wide; its base shares the ring's ground anchor.
                float coreScale = core * 2f * 16f / 15f;
                piece(Mesh.CORE, center, new Quaternionf(), coreScale, 1.70f * rise, coreScale, light);
            }
        }
        private void cast(String hero,String skill,Vec3 center,Vec3 direction,float age,float remaining,CastSource source) {
            cast(hero, skill, center, direction, age, remaining, source, ClientRoster.skill(hero, skill));
        }
        private void cast(String hero,String skill,Vec3 center,Vec3 direction,float age,float remaining,CastSource source,
                          JsonObject definition) {
            Vec3 areaCenter = center;
            JsonObject area=ClientRoster.object(definition,"area");
            if (isPalisade(hero, skill, area)) {
                // START carries the target point and elapsed age. Cast/windup cues play only the actor animation.
                if (source != CastSource.CUE) {
                    float outer = (float) ClientRoster.number(area, "radius", 3.4);
                    palisade(center, outer, (float) ClientRoster.number(area, "innerRadius", outer * .5),
                            (float) ClientRoster.number(area, "centerRadius", 0),
                            age - (float) ClientRoster.number(area, "delay", 0), remaining);
                }
                return;
            }
            if (source != CastSource.CUE) {
                // The field warning follows the configured shape during windup. Manual instant
                // hits have their own short release mesh, including attacks with zero windup.
                age -= (float) ClientRoster.number(area, "delay", 0);
                String trigger = ClientRoster.string(definition, "trigger", "cast");
                if (age < 0 || instantRelease(area) && ("cast".equals(trigger) || "variant".equals(trigger))) return;
            }
            JsonObject profile=ClientRoster.castProfile(hero,skill);
            String motion=ClientRoster.string(profile,"motion","pulse");
            float x=1,y=1,z=1;
            if(profile.has("scale")) {
                var scale=profile.getAsJsonArray("scale");
                if(scale.size()==3) {x=scale.get(0).getAsFloat();y=scale.get(1).getAsFloat();z=scale.get(2).getAsFloat();}
            }
            float rise=Math.max(.06f,Math.min(1,age/4));
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            boolean projectile = anchor.equals("projectile"), mobile = projectile || anchor.equals("path");
            boolean grounded = !mobile && (ClientRoster.flag(profile, "grounded") || anchor.equals("ground"));
            Vec3 forward = projectile ? direction.normalize() : horizontal(direction);
            Quaternionf rotation=facing(forward);
            switch(motion) {
                case "rise"->{y*=rise;}
                case "orbit"->rotation.rotateY(age*.45f);
                case "wing"->rotation.rotateZ((float)Math.sin(age*.19)*.22f);
                case "coil"->rotation.rotateY(age*.15f);
                case "shatter"->{float pulse=1+.14f*(float)Math.sin(age*.45);x*=pulse;z*=pulse;}
                case "bloom"->{x*=rise;z*=rise;}
                case "thrust"->{z*=.78f+.22f*rise;}
                default->{float pulse=.94f+.06f*(float)Math.sin(age*.22);x*=pulse;y*=pulse;z*=pulse;}
            }
            float radius = (float) ClientRoster.number(area, "radius", 1);
            float span = mobile ? Math.clamp(radius * 1.6f, .85f, 2.5f)
                    : grounded && !area.isEmpty() ? Math.clamp(radius * 1.8f, 1.3f, 8f) : 1.35f;
            if (hero.equals("skeleton") && skill.equals("shaft")) span *= .75f;
            x *= span; z *= span; y *= grounded ? 1.15f : span;
            String shape = ClientRoster.string(area, "shape", "");
            float length = (float) ClientRoster.number(area, "length", 0);
            var bounds = profile.getAsJsonArray("bounds");
            int copies = 1;
            Vec3 step = Vec3.ZERO;
            double lift = ClientRoster.number(profile, "lift", 0);
            if (bounds != null && bounds.size() == 6) {
                float x0 = bounds.get(0).getAsFloat(), z0 = bounds.get(2).getAsFloat();
                float x1 = bounds.get(3).getAsFloat(), z1 = bounds.get(5).getAsFloat();
                float extent = Math.max(Math.max(-x0, x1), Math.max(-z0, z1));
                if ((shape.equals("ring") || shape.equals("cross")) && extent > .01f) {
                    // Keep the authored open center/corners at the actual terrain footprint.
                    x = z = (shape.equals("cross") ? length : radius) / extent;
                    rotation = facing(forward);
                } else if (shape.equals("line") && length > 0 && z1 > z0 && x1 > x0) {
                    // Tile down a long line so hands, arrows and sonic ribs retain their silhouette.
                    x = 2 * radius / (x1 - x0);
                    copies = Math.clamp((int) Math.ceil(length / Math.max(.8f, (z1-z0)*x)), 1, 8);
                    z = length / copies / (z1 - z0);
                    step = forward.scale(length / copies);
                    center = center.add(forward.scale(-z0 * z));
                    rotation = facing(forward);
                } else if (shape.equals("cone")) center = center.add(forward.scale(length * .45));
                if (!area.has("originHeight") && !mobile) {
                    lift += area.isEmpty() && !grounded ? 1.1 : .035 - bounds.get(1).getAsFloat() * y;
                }
            }
            center = center.add(0, lift, 0);
            String selector = ClientRoster.castModel(hero,skill) ? "fx/cast/"+ClientRoster.assetKey(hero)+"/"+ClientRoster.assetKey(skill)
                    : ClientRoster.string(definition,"itemModel","");
            if (!selector.isEmpty()) for (int i = 0; i < copies; i++)
                piece(selector, center.add(step.scale(i)), rotation, x, y, z);
            if(source == CastSource.LEGACY_ZONE) outline(area,areaCenter,direction);
        }
    }
}
