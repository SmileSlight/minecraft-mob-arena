package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.ArenaGeometryPackets;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Light deposited on exposed collision surfaces, with the accepted field's XZ footprint. */
final class PageSkillDecals {
    private static final double LAYER = ArenaGeometryPackets.LAYER_TOLERANCE;
    private static final double BIAS = .035;
    private static final double EPS = 1e-6;
    private static final int MAX_BLOCK_READS = 768;
    private static final int MAX_SIGHT_RAYS = 256;
    private static final Map<BlockPos, List<AABB>> blockShapes = new HashMap<>();
    private static final Map<ColumnKey, List<Tile>> supports = new HashMap<>();
    private static final Map<SightKey, Boolean> sightSamples = new HashMap<>();
    private static WeakReference<ClientLevel> cacheWorld = new WeakReference<>(null);
    private static WeakReference<GpuSkillFx.Geometry> lastFrame = new WeakReference<>(null);
    private static long cacheTick;
    private static int blockReads, sightRays, emitted;

    private enum Ink { FILL, EDGE, SHADOW }
    private record Point(double x, double z, double across) {
        Point(double x, double z) { this(x,z,0); }
        Point mix(Point b, double t) {
            return new Point(x + (b.x-x)*t, z + (b.z-z)*t, across + (b.across-across)*t);
        }
    }
    private record Tile(double x0, double z0, double x1, double z1, double y) {}
    private record ColumnKey(int x, int z, double minY, double maxY) {}
    private record SightKey(Vec3 from, Vec3 to) {}

    static void draw(GpuSkillFx.Geometry out, JsonObject style, JsonObject area, String stage,
                     Vec3 at, Vec3 heading, Entity actor, int targetId, double age, double progress,
                     ClientRegions.Sample region, float partial) {
        boolean shadow = stage.equals("projectile"), impact = stage.equals("impact");
        boolean warning = stage.equals("warning") || stage.equals("windup");
        boolean residue = stage.equals("residue"), field = stage.equals("field") || residue;
        if (!shadow && !impact && !warning && !field || field && (age < 0 || age >= 12)) return;
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        if (world == null || client.player == null || !CombatVisibility.region(client, at)
                || at.distanceToSqr(out.eye) > 48 * 48 || out.quads.size() >= out.limit) return;
        if (!shadow && !impact) {
            if (area.isEmpty() || !area.has("shape")) return;
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            if (anchor.equals("projectile") || anchor.equals("path")) return;
            // Before a selected point is accepted, an actor-centred cue cannot
            // locate a remote impact. Actual support/temporary walls have their own art.
            if (region == null && !residue && (anchor.equals("ground") || anchor.equals("lock"))) return;
            if (area.has("advance") || region != null && terrain(region.definition().get("effects"))) return;
        }
        begin(world, out);
        if (emitted >= 1024) return;
        double wave = field ? Math.clamp(age / 3, 0, 1) : progress;
        var ink = new PageSkillDecals(world, out, style, area, stage, at, heading, actor, wave);
        if (shadow) {
            double r = Math.clamp(ClientRoster.number(area, "radius", .4) * .6, .20, .72);
            ink.uvWidth = ink.uvLength = r;
            ink.rect(-r, r, -r, r, Ink.SHADOW, 0x780C1215);
        } else if (impact) {
            // The caller supplies the confirmed contact's fixed foot position.
            // Never re-anchor to a target that has already moved or jumped.
            if (age < 0 || age > 7) return;
            double rise = 1 - Math.pow(1 - Math.clamp(age / 2.8, 0, 1), 2);
            double remaining = 1 - Math.clamp(age / 7, 0, 1);
            ink.ring(.22 + .59 * rise, .055 * (.55 + .45 * remaining), ink.color(190 * remaining * remaining));
        } else {
            double afterglow = Math.pow(1 - Math.clamp((age-3)/9,0,1),2);
            ink.footprint(area, 1, true, ink.color(warning ? 220 : 230 * afterglow));
            if (!ink.full()) {
                double fill = warning ? Math.clamp(progress, 0, 1) : 1;
                ink.footprint(area, fill, false, ink.color(warning ? 68 + 86 * fill : 168 * afterglow));
            }
        }
    }

    static boolean allowsAfterglow(JsonObject definition, JsonObject area) {
        return area.has("shape") && !area.has("advance") && !terrain(definition.get("effects"));
    }

    private static boolean terrain(JsonElement value) {
        if (value == null) return false;
        if (value.isJsonArray()) {
            for (var item : value.getAsJsonArray()) if (terrain(item)) return true;
        } else if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            if ("terrain".equals(ClientRoster.string(object, "type", ""))) return true;
            for (var nested : object.entrySet()) if (terrain(nested.getValue())) return true;
        }
        return false;
    }

    private static void begin(ClientLevel world, GpuSkillFx.Geometry frame) {
        long tick = MatchClient.gameTime(world.getGameTime());
        if (world != cacheWorld.get() || tick != cacheTick) {
            cacheWorld = new WeakReference<>(world);
            cacheTick = tick;
            blockShapes.clear();
            supports.clear();
            sightSamples.clear();
        }
        if (frame != lastFrame.get()) {
            lastFrame = new WeakReference<>(frame);
            blockReads = sightRays = emitted = 0;
        }
    }

    private final ClientLevel world;
    private final GpuSkillFx.Geometry out;
    private final Vec3 origin, forward, side;
    private final Entity clipSource;
    private final boolean shadow, impact, sight;
    private final int rgb, tag, stop;
    private final double progress;
    private final Map<Long, List<Tile>> columns = new HashMap<>();
    private final double floorY;
    private double uvWidth, uvLength, uvCenter;

    private PageSkillDecals(ClientLevel world, GpuSkillFx.Geometry out, JsonObject style, JsonObject area,
                            String stage, Vec3 at, Vec3 heading, Entity actor, double progress) {
        this.world = world;
        this.out = out;
        origin = at;
        Vec3 flat = heading.multiply(1,0,1);
        forward = SkillShapeGeometry.footprintHeading(area, flat.lengthSqr() < EPS ? new Vec3(0,0,1) : flat.normalize());
        side = new Vec3(forward.z, 0, -forward.x);
        this.progress = Math.clamp(progress, 0, 1);
        String role = ClientRoster.string(area, "_groundRole", ClientRoster.string(style, "role", "attack"));
        rgb = PageSkillMaterials.roleColor(style, role, 0x9BCDCD);
        tag = PageSkillMaterials.groundTag(ClientRoster.string(style, "pattern", "ripple"),
                stage.equals("windup") || stage.equals("warning"));
        shadow = stage.equals("projectile");
        impact = stage.equals("impact");
        sight = !shadow && !impact && !"ignore".equals(ClientRoster.string(area,"occlusion","sight"));
        clipSource = actor == null ? Minecraft.getInstance().player : actor;
        floorY = at.y - (shadow || impact ? 0 : ClientRoster.number(area,"originHeight",0));
        stop = Math.min(out.limit, out.quads.size() + (out.eye.distanceToSqr(at) < 25*25 ? 256 : 144));
    }

    private int color(double alpha) { return ((int)Math.clamp(alpha,0,255) << 24) | (rgb & 0xFFFFFF); }
    private boolean full() { return out.quads.size() >= stop || emitted >= 1024; }
    private Point point(double x, double z) {
        return new Point(origin.x + side.x*x + forward.x*z, origin.z + side.z*x + forward.z*z);
    }

    private void footprint(JsonObject area, double scale, boolean edge, int color) {
        if (scale < .005 || (color >>> 24) == 0) return;
        double r = Math.clamp(ClientRoster.number(area,"radius",2.5),.05,64);
        double len = Math.clamp(ClientRoster.number(area,"length",5),.05,128);
        double halfW = Math.clamp(ClientRoster.number(area,"width",r*2)/2,.025,64);
        String shape = ClientRoster.string(area, "shape", "");
        uvWidth = uvLength = r;
        uvCenter = 0;
        switch (shape) {
            case "sphere" -> disc(r*scale, 0, edge, color);
            case "ring" -> {
                double inner = Math.clamp(ClientRoster.number(area,"innerRadius",r*.5),0,r);
                disc(inner + (r-inner)*scale, inner, edge, color);
                double core = Math.clamp(ClientRoster.number(area,"centerRadius",0),0,inner);
                if (core > 0) disc(core*scale,0,edge,color);
            }
            case "ellipse" -> {
                uvWidth = halfW; uvLength = len/2;
                polygon(arc(halfW*scale,len*.5*scale,0,0,Math.PI*2,40),edge,color);
            }
            case "line", "box", "line_fan" -> {
                if (shape.equals("line")) halfW = r;
                double end = shape.equals("line_fan") ? Math.clamp(ClientRoster.number(area,"endLength",4),0,64) : 0;
                double reach = (len+end)*scale;
                double angle = Math.toRadians(Math.clamp(ClientRoster.number(area,"endAngle",110),1,360)*.5);
                uvWidth = Math.max(halfW,end); uvLength = uvCenter = (len+end)*.5;
                // Drowned Q (tines): never pre-extend ahead of the flying trident!
                if ("drowned".equals(ClientRoster.string(area, "_pageHero", ""))
                        && "tines".equals(ClientRoster.string(area, "_pageSkill", ""))) {
                    return;
                }
                double bodyLen = Math.min(reach, len);
                if (shape.equals("line_fan")) {
                    taperedCorridor(halfW, 0, bodyLen, edge, color);
                    if (reach > len) sector(len, reach-len, angle, edge, color);
                } else {
                    // LOL pointed spearhead / chevron arrowhead tip instead of a flat blunt rectangle!
                    spearLane(halfW, 0, bodyLen, edge, color);
                }
            }
            case "cross" -> {
                uvWidth = uvLength = len;
                double w = Math.min(r,len*scale), l = len*scale;
                if (edge) {
                    polygon(List.of(point(-w,-l),point(w,-l),point(w,-w),point(l,-w),point(l,w),point(w,w),
                            point(w,l),point(-w,l),point(-w,w),point(-l,w),point(-l,-w),point(-w,-w)),true,color);
                } else {
                    rect(-w,w,-l,l,Ink.FILL,color);
                    rect(-l,-w,-w,w,Ink.FILL,color); rect(w,l,-w,w,Ink.FILL,color);
                }
            }
            case "cone" -> {
                uvWidth = len; uvLength = uvCenter = len/2;
                sector(0,len*scale,Math.toRadians(Math.clamp(ClientRoster.number(area,"angle",70),1,360)*.5),edge,color);
            }
            default -> { }
        }
    }

    private void rectangle(double width,double start,double end,boolean edge,int color) {
        polygon(List.of(point(-width,start),point(width,start),point(width,end),point(-width,end)),edge,color);
    }

    private void taperedCorridor(double width, double start, double end, boolean edge, int color) {
        if (end - start <= EPS) return;
        polygon(List.of(point(-width * 0.84, start), point(width * 0.84, start),
                point(width, end), point(-width, end)), edge, color);
    }

    /** LOL-style pointed chevron arrowhead corridor (replaces blunt flat-cut rectangular ends!). */
    private void spearLane(double width, double start, double end, boolean edge, int color) {
        double len = end - start;
        if (len <= EPS) return;
        double tipLen = Math.min(len * 0.30, Math.clamp(width * 1.45, 0.55, 1.55));
        double shoulder = end - tipLen;
        double flare = width * 1.14;
        List<Point> poly = List.of(
                point(-width * 0.86, start), point(width * 0.86, start),
                point(width, shoulder), point(flare, shoulder),
                point(0, end),
                point(-flare, shoulder), point(-width, shoulder));
        polygon(poly, edge, color);
    }

    private void rect(double x0,double x1,double z0,double z1,Ink ink,int color) {
        if (x1-x0 > EPS && z1-z0 > EPS) patch(List.of(point(x0,z0),point(x1,z0),point(x1,z1),point(x0,z1)),ink,color);
    }

    private List<Point> arc(double xRadius,double zRadius,double zCenter,double a,double b,int count) {
        List<Point> points = new ArrayList<>(count + 1);
        boolean closed = b - a >= Math.PI*2-EPS;
        for (int i=0;i<(closed ? count : count+1);i++) {
            double angle = a+(b-a)*i/count;
            points.add(point(Math.sin(angle)*xRadius,zCenter+Math.cos(angle)*zRadius));
        }
        return points;
    }

    private void sector(double base,double len,double half,boolean edge,int color) {
        if (len <= EPS) return;
        var boundary = arc(len,len,base,-half,half,Math.clamp((int)Math.ceil(half*len*2/.45),8,48));
        if (half >= Math.PI - EPS) { polygon(boundary,edge,color); return; }
        if (edge) {
            boundary.add(point(0,base)); polygon(boundary,true,color);
        } else {
            for (int i=1;i<boundary.size() && !full();i++)
                patch(List.of(point(0,base),boundary.get(i-1),boundary.get(i)),Ink.FILL,color);
        }
    }

    private void disc(double outer,double inner,boolean edge,int color) {
        if (outer <= EPS) return;
        int n = Math.clamp((int)Math.ceil(Math.PI*2*outer/.55),18,48);
        var rim = arc(outer,outer,0,0,Math.PI*2,n);
        if (edge) {
            polygon(rim,true,color);
            if (inner > .01) polygon(arc(inner,inner,0,0,Math.PI*2,n),true,color);
        } else if (inner <= .01) patch(rim,Ink.FILL,color);
        else {
            var hole = arc(inner,inner,0,0,Math.PI*2,n);
            for (int i=0;i<n && !full();i++) {
                int j=(i+1)%n;
                patch(List.of(hole.get(i),rim.get(i),rim.get(j),hole.get(j)),Ink.FILL,color);
            }
        }
    }

    private void ring(double radius,double width,int color) {
        var rim=arc(radius,radius,0,0,Math.PI*2,24);
        for (int i=0;i<rim.size() && !full();i++) stroke(rim.get(i),rim.get((i+1)%rim.size()),width,color);
    }

    private void polygon(List<Point> points,boolean edge,int color) {
        if (edge) {
            for (int i=0;i<points.size() && !full();i++) stroke(points.get(i), points.get((i+1)%points.size()),.082,color);
        } else patch(points,Ink.FILL,color);
    }

    private void stroke(Point a,Point b,double width,int color) {
        double dx=b.x-a.x, dz=b.z-a.z, d=Math.hypot(dx,dz);
        if (d < EPS) return;
        double sx = dz*width/d, sz = -dx*width/d;
        patch(List.of(new Point(a.x+sx,a.z+sz,0),new Point(b.x+sx,b.z+sz,0),
                new Point(b.x-sx,b.z-sz,1),new Point(a.x-sx,a.z-sz,1)),Ink.EDGE,color);
    }

    private void patch(List<Point> polygon,Ink ink,int color) {
        if (full() || polygon.size()<3) return;
        double x0=polygon.getFirst().x,x1=x0,z0=polygon.getFirst().z,z1=z0;
        for (Point p:polygon) { x0=Math.min(x0,p.x);x1=Math.max(x1,p.x);z0=Math.min(z0,p.z);z1=Math.max(z1,p.z); }
        // Very large areas keep their perimeter. A partial low-budget fill
        // would communicate a false limit well inside the true footprint.
        if (ink==Ink.FILL && (x1-x0)*(z1-z0)>200) return;
        for (int x=(int)Math.floor(x0); x<=Math.floor(x1-EPS) && !full(); x++) {
            // Merge adjacent coplanar full tiles in this column after the
            // support/sight test. A flat field costs rows of faces instead
            // of one face per block, and a hole always breaks the strip.
            Tile strip = null;
            for (int z=(int)Math.floor(z0); z<=Math.floor(z1-EPS) && !full(); z++) {
                long key=((long)x<<32) ^ (z&0xffffffffL);
                List<Tile> tiles=columns.get(key);
                if (tiles==null) {
                    if (columns.size()>=320) tiles=List.of();
                    else { tiles=surfaces(x,z); columns.put(key,tiles); }
                }
                if (tiles.size()==1) {
                    Tile tile=tiles.getFirst();
                    if (tile.x0==x && tile.x1==x+1 && tile.z0==z && tile.z1==z+1) {
                        if (strip!=null && strip.y==tile.y && strip.z1==tile.z0) {
                            strip=new Tile(x,strip.z0,x+1,z+1,strip.y);
                        } else {
                            if (strip!=null) paint(strip,polygon,ink,color);
                            strip=tile;
                        }
                        continue;
                    }
                }
                if (strip!=null) { paint(strip,polygon,ink,color); strip=null; }
                for (var tile:tiles) paint(tile,polygon,ink,color);
            }
            if (strip!=null) paint(strip,polygon,ink,color);
        }
    }

    private void paint(Tile tile,List<Point> polygon,Ink ink,int color) {
        var p=clip(polygon,true,tile.x0,true);
        p=clip(p,true,tile.x1,false); p=clip(p,false,tile.z0,true); p=clip(p,false,tile.z1,false);
        if (p.size()<3 || full()) return;
        var a=vertex(p.getFirst(),tile.y,ink,color);
        var prev=vertex(p.get(1),tile.y,ink,color);
        for (int i=2;i<p.size() && !full();) {
            var c=vertex(p.get(i++),tile.y,ink,color);
            var d=i<p.size() ? vertex(p.get(i++),tile.y,ink,color) : c;
            out.quads.add(new GpuSkillFx.Quad(a,prev,c,d)); prev=d; emitted++;
        }
    }

    private static List<Point> clip(List<Point> source,boolean x,double boundary,boolean greater) {
        if (source.isEmpty()) return source;
        List<Point> result=new ArrayList<>(source.size()+1);
        Point previous=source.getLast();
        double before=(x ? previous.x:previous.z)-boundary;
        for (Point next:source) {
            double after=(x ? next.x:next.z)-boundary;
            if (before*after < 0) result.add(previous.mix(next,before/(before-after)));
            if (greater ? after>=0 : after<=0) result.add(next);
            previous=next;before=after;
        }
        return result;
    }

    private GpuSkillFx.Vertex vertex(Point p,double y,Ink ink,int color) {
        Vec3 pos=new Vec3(p.x,y+BIAS + (ink==Ink.EDGE ? .006:0),p.z);
        if (ink==Ink.EDGE) return PageSkillMaterials.edgeVertex(out,pos,(float)p.across,color);
        double dx=p.x-origin.x,dz=p.z-origin.z;
        // Preserve 1:1 world-space aspect ratio on ground decals so elongated lanes/ellipses never stretch textures.
        double span = ink == Ink.SHADOW ? uvWidth : Math.max(1.5, Math.max(uvWidth, uvLength));
        float u=(float)Math.clamp(.5+(dx*side.x+dz*side.z)/(2*span),0,1);
        float v=(float)Math.clamp(.5+(dx*forward.x+dz*forward.z-uvCenter)/(2*span),0,1);
        if (ink==Ink.SHADOW) {
            int alpha=(int)((color>>>24)*Math.clamp(1-(origin.y-y)/7,.08,1));
            return PageSkillMaterials.shadowVertex(out,pos,u,v,alpha<<24 | color&0xFFFFFF);
        }
        return PageSkillMaterials.groundVertex(out,pos,u,v,color,tag,progress);
    }

    private List<Tile> surfaces(int x,int z) {
        double top=floorY+(shadow ? .05 : LAYER+.01), low=floorY-(shadow ? 6 : impact ? 2.6 : LAYER+.01);
        var key = new ColumnKey(x,z,low,top);
        List<Tile> ground = supports.get(key);
        if (ground == null) {
            ground = findSupports(x,z,low,top);
            // An exhausted budget is temporary; another frame can warm these columns.
            if (blockReads < MAX_BLOCK_READS && supports.size() < 1536) supports.put(key,ground);
        }
        if (ground.isEmpty()) return ground;
        return ground.stream().filter(tile -> visible((tile.x0 + tile.x1)*.5,tile.y,(tile.z0 + tile.z1)*.5)).toList();
    }

    private List<Tile> findSupports(int x,int z,double low,double top) {
        if (!world.hasChunkAt(BlockPos.containing(x,floorY,z))) return List.of();
        var faces=new ArrayList<AABB>();
        var xs=new TreeSet<Double>(); var zs=new TreeSet<Double>();
        xs.add((double)x); xs.add(x+1d); zs.add((double)z); zs.add(z+1d);
        for (int y=(int)Math.floor(top);y>=(int)Math.floor(low)-1;y--) {
            BlockPos pos=new BlockPos(x,y,z);
            List<AABB> boxes=blockShapes.get(pos);
            if (boxes==null) {
                if (blockReads>=MAX_BLOCK_READS || blockShapes.size()>=4096) return List.of();
                boxes=world.getBlockState(pos).getCollisionShape(world,pos).toAabbs();
                blockShapes.put(pos,boxes); blockReads++;
            }
            for (AABB local:boxes) {
                var b=local.move(x,y,z);
                if (b.maxY<low || b.minY>top) continue;
                faces.add(b);
                xs.add(Math.clamp(b.minX,x,x+1));xs.add(Math.clamp(b.maxX,x,x+1));
                zs.add(Math.clamp(b.minZ,z,z+1));zs.add(Math.clamp(b.maxZ,z,z+1));
            }
        }
        if (faces.isEmpty() || xs.size()*zs.size()>100) return List.of();
        var tiles=new ArrayList<Tile>();
        double lastX=xs.first();
        for (double nextX:xs.tailSet(lastX,false)) {
            double lastZ=zs.first();
            for (double nextZ:zs.tailSet(lastZ,false)) {
                double cx=(lastX+nextX)*.5,cz=(lastZ+nextZ)*.5, surface=Double.NEGATIVE_INFINITY;
                for (AABB b:faces)
                    if (cx>b.minX && cx<b.maxX && cz>b.minZ && cz<b.maxZ) surface=Math.max(surface,b.maxY);
                if (surface>=low && surface<=top)
                    tiles.add(new Tile(lastX,lastZ,nextX,nextZ,surface));
                lastZ=nextZ;
            }
            lastX=nextX;
        }
        return tiles;
    }

    private boolean visible(double x,double y,double z) {
        var floor=new Vec3(x,y+.05,z);
        if (!CombatVisibility.region(Minecraft.getInstance(),floor)) return false;
        if (!sight) return true;
        var key = new SightKey(origin,floor);
        Boolean known = sightSamples.get(key);
        if (known != null) return known;
        if (sightRays++ >= MAX_SIGHT_RAYS) return false;
        boolean clear = world.clip(new ClipContext(origin.add(0,.15,0),floor.add(0,.45,0),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,clipSource)).getType()==HitResult.Type.MISS;
        if (sightSamples.size() < 2048) sightSamples.put(key,clear);
        return clear;
    }
}
