package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.SkeletonClient;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Set;

/** Client-owned artwork. No displays, colliders, particles or blocks are created in the world. */
public final class SkeletonVisuals {
    private SkeletonVisuals() {}

    private enum Mesh {
        BOOMERANG("boomerang"), ARROW("arrow"), KICK("bone_kick"), DRAW("bone_draw"),
        STAKES("palisade"), CORE("palisade_core"), LINE("edge_12"), AIM_ARROW("arrow_12"),
        RING("fine_circle"), WARD("ward"), STRIDE("stride"), TELEGRAPH("telegraph"),
        BODY("outfit_body"), LEFT("outfit_left"), RIGHT("outfit_right");

        final ItemStack stack;
        Mesh(String name) {
            stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", "fx/" + name));
        }
    }

    private record Timed(Wire.Fx fx, String kind, long start, Vec3 origin, Vec3 direction) {}
    private record Piece(ItemStackRenderState model, Vec3 at, Quaternionf rotation,
                         float width, float height, float depth) {}
    private static final RenderStateDataKey<List<Piece>> FRAME = RenderStateDataKey.create();
    private static final List<Timed> active = new ArrayList<>();
    private static final Set<String> HERO_HANDS = Set.of("basic","q","w","e","r","passive","points","upgrade","exit");
    private static ClientLevel timeline;

    public static void init() {
        WorldRenderEvents.END_EXTRACTION.register(SkeletonVisuals::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(SkeletonVisuals::render);
    }

    private static void world(ClientLevel level) {
        if (timeline == level) return;
        active.clear();
        timeline = level;
    }

    public static void effect(Wire.Fx fx) {
        var level = Minecraft.getInstance().level;
        world(level);
        if (level == null) return;
        String kind = fx.kind();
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
        active.add(new Timed(fx,kind,level.getGameTime(),origin,dir));
        if (kind.equals("w") || kind.equals("e"))
            active.add(new Timed(fx,"ward",level.getGameTime(),origin,dir));
    }

    private static void extract(WorldExtractionContext context) {
        ClientLevel level = context.world();
        world(level);
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        long tick = level.getGameTime();
        var frame = new Frame(level, partial, context.camera().position());
        active.removeIf(t -> tick - t.start >= t.fx.duration());
        for (Timed t : active) {
            if (t.origin.distanceToSqr(frame.eye) < 100 * 100) frame.effect(t, (float)(tick - t.start) + partial);
        }
        var client = Minecraft.getInstance();
        if (client.player != null) frame.preview(client.player, SkeletonClient.previewSlot());
        for (Player player : level.players()) {
            if (player == client.player && client.options.getCameraType().isFirstPerson()) continue;
            if (player.isInvisible() || player.isSpectator() || player.distanceToSqr(frame.eye) > 48 * 48) continue;
            Identifier model = player.getMainHandItem().get(DataComponents.ITEM_MODEL);
            if (model != null && model.getNamespace().equals("mobarena") && HERO_HANDS.contains(model.getPath()))
                frame.outfit(player);
        }
        context.worldState().setData(FRAME, frame.pieces);
    }

    private static void render(WorldRenderContext context) {
        List<Piece> pieces = context.worldState().getData(FRAME);
        if (pieces == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (Piece piece : pieces) {
            poses.pushPose();
            poses.translate(piece.at.x - eye.x, piece.at.y - eye.y, piece.at.z - eye.z);
            poses.mulPose(piece.rotation);
            poses.scale(piece.width, piece.height, piece.depth);
            piece.model.submit(poses, context.commandQueue(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            poses.popPose();
        }
    }

    private static final class Frame {
        final ClientLevel level;
        final float partial;
        final Vec3 eye;
        final List<Piece> pieces = new ArrayList<>();
        final EnumMap<Mesh,ItemStackRenderState> models = new EnumMap<>(Mesh.class);
        Frame(ClientLevel level, float partial, Vec3 eye) {
            this.level = level;
            this.partial = partial;
            this.eye = eye;
        }
        void piece(Mesh mesh, Vec3 at, Quaternionf rotation, float x, float y, float z) {
            var model = models.computeIfAbsent(mesh, key -> {
                var state = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, key.stack,
                        ItemDisplayContext.NONE, level, null, 0);
                return state;
            });
            pieces.add(new Piece(model, at, rotation, x, y, z));
        }
        void ring(Mesh mesh, Vec3 center, float radius) {
            piece(mesh, center, new Quaternionf(), radius*2, .4f, radius*2);
        }
        void line(Vec3 a, Vec3 b, boolean head) {
            var d = b.subtract(a);
            if (d.lengthSqr() < .005) return;
            piece(head ? Mesh.AIM_ARROW : Mesh.LINE, a.add(b).scale(.5), facing(d), .075f,.032f,(float)d.length());
        }
        private Quaternionf facing(Vec3 d) {
            Vec3 n = d.normalize();
            return new Quaternionf().rotationTo(0,0,1,(float)n.x,(float)n.y,(float)n.z);
        }
        private HitResult clip(Player player, Vec3 from, Vec3 to) {
            return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        }
        void preview(Player player, int slot) {
            if (slot < 2 || slot > 5) return;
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
        void outfit(Player player) {
            float yaw = net.minecraft.util.Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot);
            var rotation = Axis.YP.rotationDegrees(180 - yaw);
            double chest = player.isCrouching() ? .88 : 1.06;
            Vec3 at = player.getPosition(partial).add(0,chest,0);
            piece(Mesh.BODY,at,rotation,1.17f,1.08f,1.49f);
            piece(Mesh.LEFT,at,rotation,1.2f,1.08f,1.25f);
            piece(Mesh.RIGHT,at,rotation,1.2f,1.08f,1.25f);
        }
        void effect(Timed t, float age) {
            Vec3 pos = t.origin;
            Entity owner = level.getEntity(t.fx.owner());
            Vec3 feet = owner == null ? pos : owner.getPosition(partial);
            switch (t.kind) {
                case "q_out", "q_back" -> {
                    Vec3 at = pos.add(t.direction.scale(.8 * age));
                    Quaternionf spin = facing(t.direction).rotateZ(.16f).rotateY(age*.72f);
                    piece(Mesh.BOOMERANG,at,spin,.96f,.96f,.96f);
                }
                case "basic" -> piece(Mesh.ARROW,pos.add(t.direction.scale(Math.min(9.33,age*3))),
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
                    float rise = Math.max(.04f,Math.min(1,Math.min(age/3,(t.fx.duration()-age)/5)));
                    piece(Mesh.STAKES,pos,new Quaternionf(),2.06f,1.55f*rise,2.06f);
                    piece(Mesh.CORE,pos,new Quaternionf(),1.38f,1.70f*rise,1.38f);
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
    }
}
