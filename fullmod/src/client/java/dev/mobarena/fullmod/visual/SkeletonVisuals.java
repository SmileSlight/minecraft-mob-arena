package dev.mobarena.fullmod.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientObjects;
import dev.mobarena.fullmod.movement.MotionCurve;
import dev.mobarena.fullmod.client.SkeletonClient;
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
import java.util.HashMap;
import java.util.Map;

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

    private record Timed(Wire.Fx fx, String kind, long start, long updated, Vec3 origin, Vec3 previous, Vec3 direction) {}
    private record Piece(ItemStackRenderState model, Vec3 at, Quaternionf rotation,
                         float width, float height, float depth) {}
    private static final RenderStateDataKey<List<Piece>> FRAME = RenderStateDataKey.create();
    private static final List<Timed> active = new ArrayList<>();
    private static ClientLevel timeline;
    private static final Map<String, ItemStack> ITEM_CACHE = new HashMap<>();
    private static RangeCache range;
    private static long lastRangeQueryTick = Long.MIN_VALUE;
    private record RangeCache(Vec3 origin, float radius, long tick, List<Vec3> points) {}

    public static void init() {
        WorldRenderEvents.END_EXTRACTION.register(SkeletonVisuals::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(SkeletonVisuals::render);
    }
    public static void clear() {
        active.clear(); range = null; lastRangeQueryTick = Long.MIN_VALUE; timeline = Minecraft.getInstance().level;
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
        } else kind = cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_WINDUP ? "skill:" + hero + "|" + skill : "";
        if (!kind.isEmpty()) effect(new Wire.Fx(kind, cue.actor(), cue.x(), cue.y(), cue.z(), cue.dx(), cue.dy(), cue.dz(), cue.duration()));
    }

    private static void world(ClientLevel level) {
        if (timeline == level) return;
        active.clear();
        range = null;
        lastRangeQueryTick = Long.MIN_VALUE;
        timeline = level;
    }

    public static void effect(Wire.Fx fx) {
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
        active.add(new Timed(fx,kind,previous == null ? tick : previous.start,tick,origin,previous == null ? origin : previous.origin,dir));
        if (kind.equals("w") || kind.equals("e"))
            active.add(new Timed(fx,"ward",tick,tick,origin,origin,dir));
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
        final Map<String,ItemStackRenderState> catalogModels = new HashMap<>();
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
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z));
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
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z));
        }
        void ring(Mesh mesh, Vec3 center, float radius) {
            piece(mesh, center, new Quaternionf(), radius*2, .4f, radius*2);
        }
        void line(Vec3 a, Vec3 b, boolean head) {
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
                    || !ClientRoster.basic(SkeletonClient.model(player.getMainHandItem())) || SkeletonClient.previewSlot() != 0) {
                range = null;
                return;
            }
            float radius = Math.clamp(SkeletonClient.attackRange(), .1f, 64);
            Vec3 base = player.getPosition(partial);
            long now = level.getGameTime();
            // Terrain/occlusion queries are capped at 10 Hz; rendering reuses their immutable points.
            if (range == null || now - range.tick >= 2) {
                if (lastRangeQueryTick != Long.MIN_VALUE && now - lastRangeQueryTick < 2) return;
                lastRangeQueryTick = now;
                List<Vec3> points = new ArrayList<>();
                int samples = 64;
                for (int i = 0; i <= samples; i++) {
                    double theta = Math.PI * 2 * i / samples;
                    Vec3 edge = base.add(Math.sin(theta) * radius, 0, Math.cos(theta) * radius);
                    var ground = level.clip(new ClipContext(edge.add(0,2.5,0), edge.add(0,-3.5,0),
                            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                    Vec3 point = null;
                    if (ground.getType() != HitResult.Type.MISS && ground.getDirection() == Direction.UP
                            && Math.abs(ground.getLocation().y - base.y) <= 2.5) {
                        Vec3 floor = ground.getLocation().add(0,.035,0);
                        var obstruction = clip(player, player.getEyePosition(partial), floor.add(0,.12,0));
                        if (obstruction.getType() == HitResult.Type.MISS) point = floor;
                    }
                    points.add(point);
                }
                range = new RangeCache(base, radius, now, points);
            }
            for (int i = 1; i < range.points.size(); i++) {
                Vec3 from = range.points.get(i - 1), to = range.points.get(i);
                if (from != null && to != null && Math.abs(from.y - to.y) < .75) line(from, to, false);
            }
        }
        private Vec3 ground(Player player, Vec3 point) {
            var hit = level.clip(new ClipContext(point.add(0,2.5,0), point.add(0,-8,0),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            return hit.getType() != HitResult.Type.MISS && hit.getDirection() == Direction.UP ? hit.getLocation().add(0,.04,0) : null;
        }
        private Vec3 aim(Player player, double distance, boolean floor) {
            Vec3 from = player.getEyePosition(partial);
            Vec3 endpoint = clip(player, from, from.add(player.getViewVector(partial).scale(distance))).getLocation();
            return floor ? ground(player, endpoint) : endpoint;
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
            int count = 40;
            for (int i=0;i<count;i++) {
                double a=Math.PI*2*i/count, b=Math.PI*2*(i+1)/count;
                line(center.add(Math.sin(a)*radius,0,Math.cos(a)*radius),center.add(Math.sin(b)*radius,0,Math.cos(b)*radius),false);
            }
        }
        private void rectangle(Vec3 center, Vec3 forward, double start, double end, double width) {
            Vec3 side = new Vec3(-forward.z,0,forward.x).scale(width);
            Vec3 a=center.add(forward.scale(start)), b=center.add(forward.scale(end));
            line(a.add(side),b.add(side),false); line(a.subtract(side),b.subtract(side),false);
            line(a.add(side),a.subtract(side),false); line(b.add(side),b.subtract(side),false);
        }
        private void outline(JsonObject area, Vec3 center, Vec3 look) {
            Vec3 direction=horizontal(look);
            String shape=ClientRoster.string(area,"shape","sphere");
            double radius=ClientRoster.number(area,"radius",.8), length=ClientRoster.number(area,"length",3);
            if (shape.equals("cross")) {
                rectangle(center,direction,-length,length,radius);
                rectangle(center,new Vec3(-direction.z,0,direction.x),-length,length,radius);
            } else if (shape.equals("line") || shape.equals("box")) {
                rectangle(center,direction,0,length,shape.equals("box")?ClientRoster.number(area,"width",radius*2)/2:radius);
            } else if (shape.equals("cone")) {
                double half=Math.toRadians(ClientRoster.number(area,"angle",70)/2), heading=Math.atan2(direction.x,direction.z);
                Vec3 previous=center.add(Math.sin(heading-half)*length,0,Math.cos(heading-half)*length);
                line(center,previous,false);
                for (int i=1;i<=24;i++) {
                    double angle=heading-half+2*half*i/24;
                    Vec3 point=center.add(Math.sin(angle)*length,0,Math.cos(angle)*length);
                    line(previous,point,false); previous=point;
                }
                line(center,previous,false);
            } else {
                circle(center,radius);
                if (shape.equals("ring")) {
                    double inner=ClientRoster.number(area,"innerRadius",0), core=ClientRoster.number(area,"centerRadius",0);
                    if (inner>0) circle(center,inner);
                    if (core>0) circle(center,core);
                }
            }
        }
        private void genericPreview(Player player, int slot) {
            String hero=SkeletonClient.hero(), id=ClientRoster.skillId(hero,slot,true);
            JsonObject skill=ClientRoster.skill(hero,id), area=ClientRoster.object(skill,"area");
            Vec3 base=player.getPosition(partial), look=player.getViewVector(partial), direction=horizontal(look);
            if (area.size()==0) {
                boolean targeted=false;
                if (skill.has("effects")) for (var element:skill.getAsJsonArray("effects")) {
                    var effect=element.getAsJsonObject();
                    String type=ClientRoster.string(effect,"type","");
                    if (type.equals("dash") || type.equals("recoil")) {
                        double amount=ClientRoster.number(effect,"amount",.5);
                        Vec3 delta=direction.scale(MotionCurve.dashDistance(amount)*(type.equals("recoil")?-1:1));
                        line(base.add(0,.12,0),clip(player,base.add(0,.12,0),base.add(delta).add(0,.12,0)).getLocation(),true);
                        return;
                    }
                    targeted |= ClientRoster.string(effect,"target","self").equals("enemy");
                }
                if (targeted) line(player.getEyePosition(partial),aim(player,Math.max(4,SkeletonClient.attackRange()),false),true);
                else circle(base.add(0,.06,0),.72);
                return;
            }
            String anchor=ClientRoster.string(area,"anchor","fixed");
            Vec3 origin=base.add(0,ClientRoster.number(area,"originHeight",.045),0);
            if (anchor.equals("ground") || anchor.equals("lock")) {
                Vec3 center=aim(player,ClientRoster.number(area,"range",12),true);
                if (anchor.equals("lock") && Minecraft.getInstance().hitResult instanceof net.minecraft.world.phys.EntityHitResult target
                        && player.distanceToSqr(target.getEntity())<=Math.pow(ClientRoster.number(area,"range",12),2))
                    center=target.getEntity().position().add(0,.04,0);
                if (center!=null) outline(area,center,direction);
            } else if (anchor.equals("projectile")) {
                double distance=ClientRoster.number(area,"speed",.8)*ClientRoster.number(area,"duration",20);
                Vec3 end=clip(player,origin,origin.add(look.scale(distance))).getLocation();
                Vec3 side=new Vec3(-direction.z,0,direction.x).scale(ClientRoster.number(area,"radius",.7));
                line(origin,end,true); line(origin.add(side),end.add(side),false); line(origin.subtract(side),end.subtract(side),false);
            } else if (anchor.equals("path") && area.has("path")) {
                Vec3 previous=null;
                for (var raw:area.getAsJsonArray("path")) {
                    Vec3 point=offset(origin,direction,raw.getAsJsonObject());
                    if (previous!=null) line(previous,clip(player,previous,point).getLocation(),true);
                    circle(point,ClientRoster.number(area,"radius",.7));
                    previous=point;
                }
            } else outline(area,origin,direction);
        }
        void preview(Player player, int slot) {
            var client = Minecraft.getInstance();
            if (slot < 2 || slot > 5 || !SkeletonClient.active() || !player.isAlive() || player.isSpectator()
                    || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return;
            if (ClientRoster.hero(SkeletonClient.hero()).size()>0) { genericPreview(player,slot); return; }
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
            Vec3 at = sample.center(), dir = sample.direction();
            var fx = new Wire.Fx("region", sample.actor(), at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z, sample.remaining());
            Timed timed = new Timed(fx, "region", level.getGameTime(), level.getGameTime(), at, at, dir);
            cast(timed, sample.hero(), sample.skill(), at, (float)sample.age(), false);
        }
        void semanticObject(ClientObjects.Sample sample) {
            boolean pad = sample.kind().equals("pad");
            float scale = pad ? 1.8f : sample.kind().contains("blob") ? .45f : .72f;
            piece("fx/object/" + sample.kind(), sample.center(), pad ? new Quaternionf()
                    : facing(sample.direction()).rotateY((float)sample.age() * .12f), scale, pad ? .55f : scale, scale);
        }
        void effect(Timed t, float age) {
            Vec3 pos = t.origin;
            Entity owner = level.getEntity(t.fx.owner());
            Vec3 feet = owner == null ? pos : owner.getPosition(partial);
            if(t.kind.startsWith("zone:")) {
                String[] tag=t.kind.split(":",3);
                var skill=tag.length==3?ClientRoster.parseHeroSkill(tag[2]):null;
                if(skill==null) return;
                float blend=(float)Math.clamp((level.getGameTime()-t.updated+partial)/2,0,1);
                cast(t,skill.hero(),skill.skill(),t.previous.lerp(pos,blend),age,true);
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
                JsonObject area=ClientRoster.object(ClientRoster.skill(skill.hero(),skill.skill()),"area");
                // Moving and persistent regions come from their authoritative zone updates.
                if(area.size()==0 || age<=Math.min(6,ClientRoster.number(area,"delay",0))) cast(t,skill.hero(),skill.skill(),pos,age,false);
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
        private void cast(Timed t,String hero,String skill,Vec3 center,float age,boolean positioned) {
            JsonObject definition=ClientRoster.skill(hero,skill), area=ClientRoster.object(definition,"area");
            JsonObject profile=ClientRoster.castProfile(hero,skill);
            String motion=ClientRoster.string(profile,"motion","pulse");
            float x=1,y=1,z=1;
            if(profile.has("scale")) {
                var scale=profile.getAsJsonArray("scale");
                if(scale.size()==3) {x=scale.get(0).getAsFloat();y=scale.get(1).getAsFloat();z=scale.get(2).getAsFloat();}
            }
            float rise=Math.max(.06f,Math.min(1,age/4));
            Quaternionf rotation=facing(horizontal(t.direction));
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
            center=center.add(0,ClientRoster.number(profile,"lift",0),0);
            if(ClientRoster.castModel(hero,skill)) piece("fx/cast/"+ClientRoster.assetKey(hero)+"/"+ClientRoster.assetKey(skill),center,rotation,x,y,z);
            else {
                String custom=ClientRoster.string(definition,"itemModel","");
                if(!custom.isEmpty()) piece(custom,center,rotation,x,y,z);
            }
            if(positioned) outline(area,center,t.direction);
        }
    }
}
