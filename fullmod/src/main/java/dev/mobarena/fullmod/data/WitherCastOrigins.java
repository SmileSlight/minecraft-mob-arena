package dev.mobarena.fullmod.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** Shared head formation and actual authored mouth anchors. Coordinates are right/up/forward from feet. */
public final class WitherCastOrigins {
    public static final String CHORUS = "wither_chorus_050";
    public static final int CHORUS_TICKS = 120, INTRO_TICKS = 6;
    public static final float SIDE_SPREAD_PIXELS = 4, SIDE_RISE_PIXELS = 5, BODY_LIFT_PIXELS = 2;
    private static final JsonObject BONES = load();
    private static final String[] HEADS = {"head_left","head","head_right"};
    private static final String[] MOUTHS = {"mouth_origin_left","mouth_origin","mouth_origin_right"};
    private WitherCastOrigins() {}

    public static float intro(double ageTicks) {
        float x = (float)Math.clamp(ageTicks/INTRO_TICKS,0,1);
        return x*x*(3-2*x);
    }
    public static float headPitch(int index,double ticks) {
        return (float)(index==0 ? Math.sin(ticks*.061+1)*.045
                : index==2 ? Math.sin(ticks*.058+3)*.045 : Math.sin(ticks*.047)*.015);
    }
    public static float headYaw(int index,double ticks) {
        return (float)(index==0 ? Math.sin(ticks*.053)*.12
                : index==2 ? Math.sin(ticks*.047+2)*.14 : Math.sin(ticks*.035)*.03);
    }
    public static double hover(HeroHover definition,double worldTicks,int actor) {
        if (!definition.enabled()) return 0;
        double phase = worldTicks/definition.bobPeriodTicks()*Math.PI*2+actor*.618;
        return definition.height()+Math.sin(phase)*definition.bobAmplitude();
    }

    /** Actual mouth positions, including head motion and chorus intro, before body-facing rotation. */
    public static List<Vec3> origins(double animationTicks,double formation,double hover) {
        return List.of(anchor(0,animationTicks,formation,hover,true),anchor(1,animationTicks,formation,hover,true),
                anchor(2,animationTicks,formation,hover,true));
    }
    /** Exact bind-only values for authored previews and rules inspection. */
    public static List<Vec3> bindOrigins(double formation,double hover) {
        return List.of(anchor(0,0,formation,hover,false),anchor(1,0,formation,hover,false),anchor(2,0,formation,hover,false));
    }
    /** Shared feet/yaw transform; sampled offsets already include absolute feet height and hover. */
    public static List<Vec3> worldOrigins(Vec3 feet,Vec3 flatDirection,double worldTicks,double formation,
                                          double hover,String preset) {
        Vec3 forward = flatDirection.multiply(1,0,1).normalize();
        if (forward.lengthSqr()<1.0e-10) forward = new Vec3(0,0,1);
        Vec3 right = new Vec3(-forward.z,0,forward.x);
        List<Vec3> local = origins(worldTicks,formation,hover);
        var points = new java.util.ArrayList<Vec3>(3);
        for (Vec3 point:local) points.add(feet.add(right.scale(point.x)).add(0,point.y,0).add(forward.scale(point.z)));
        return preset.equals("wither_heads") ? List.copyOf(points) : List.of(points.get(1));
    }
    /**
     * Farthest shared endpoint on the requested ray inside every head's travel sphere.
     * Callers next clip the reference ray with the native COLLIDER, then let each
     * individual shot clip its own real mouth-to-endpoint path.
     */
    public static Vec3 convergeEndpoint(Vec3 referenceOrigin,Vec3 aimDirection,double range,
                                        List<Vec3> starts,double pathLimit) {
        Vec3 direction = aimDirection.normalize();
        if (direction.lengthSqr()<1.0e-10 || !Double.isFinite(range) || range<=0
                || !Double.isFinite(pathLimit) || pathLimit<=0 || starts.isEmpty()) return referenceOrigin;
        double near=0,far=Math.min(128,range),radiusSquared=pathLimit*pathLimit;
        for (Vec3 start:starts) {
            Vec3 offset=referenceOrigin.subtract(start);
            double along=offset.dot(direction);
            double discriminant=along*along-offset.lengthSqr()+radiusSquared;
            if (discriminant<0) return referenceOrigin;
            double root=Math.sqrt(Math.max(0,discriminant));
            near=Math.max(near,-along-root);far=Math.min(far,-along+root);
        }
        return far+1.0e-9<near ? referenceOrigin : referenceOrigin.add(direction.scale(Math.max(0,far)));
    }
    private static Vec3 anchor(int index,double ticks,double formation,double hover,boolean idle) {
        double blend = Math.clamp(formation,0,1);
        String name = MOUTHS[index];
        Vec3 point = Vec3.ZERO;
        if (!BONES.has(name)) {
            // Exact child offsets from the retained author, for older checkpoints without the empty anchor bone.
            point = index==1 ? new Vec3(0,2.0909,-3.8316) : new Vec3(0,1.7458,-3.1992);
            name = HEADS[index];
        }
        for (int depth=0;depth<32;depth++) {
            JsonObject bone = BONES.has(name) ? BONES.getAsJsonObject(name) : null;
            if (bone==null) throw new IllegalStateException("Missing Wither mouth parent: "+name);
            Vec3 offset = vector(bone.getAsJsonArray("offset"));
            Vec3 rotation = vector(bone.getAsJsonArray("rotation")).scale(Math.PI/180);
            if (name.equals(HEADS[index])) {
                if (index!=1) offset = offset.add((index==0?1:-1)*SIDE_SPREAD_PIXELS*blend,-SIDE_RISE_PIXELS*blend,0);
                if (idle) rotation = rotation.add(headPitch(index,ticks),headYaw(index,ticks),0);
            }
            if (name.equals("body")) offset = offset.add(0,-BODY_LIFT_PIXELS*blend,0);
            point = rotate(point,rotation).add(offset);
            var parent = bone.get("parent");
            if (parent==null || parent.isJsonNull()) return new Vec3(-point.x/16,(24-point.y)/16+hover,-point.z/16);
            name = parent.getAsString();
        }
        throw new IllegalStateException("Wither mouth hierarchy exceeds 32 parents");
    }
    private static Vec3 vector(JsonArray array) {
        if (array==null || array.size()!=3) throw new IllegalStateException("Invalid Wither transform vector");
        return new Vec3(array.get(0).getAsDouble(),array.get(1).getAsDouble(),array.get(2).getAsDouble());
    }
    private static Vec3 rotate(Vec3 point,Vec3 r) {
        double cx=Math.cos(r.x),sx=Math.sin(r.x),cy=Math.cos(r.y),sy=Math.sin(r.y),cz=Math.cos(r.z),sz=Math.sin(r.z);
        double x=point.x,y=point.y*cx-point.z*sx,z=point.y*sx+point.z*cx;
        double rx=x*cy+z*sy,rz=-x*sy+z*cy;
        return new Vec3(rx*cz-y*sz,rx*sz+y*cz,rz);
    }
    private static JsonObject load() {
        try (var stream=WitherCastOrigins.class.getResourceAsStream("/assets/mobarena/costume_meshes.json")) {
            if (stream==null) throw new IllegalStateException("Missing Wither authored mesh");
            try (var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
                JsonObject root=JsonParser.parseReader(reader).getAsJsonObject();
                JsonObject bones=root.getAsJsonObject("wither").getAsJsonObject("bones");
                if (bones.size()>2048) throw new IllegalStateException("Wither bone budget exceeded");
                return bones;
            }
        } catch (java.io.IOException failure) { throw new IllegalStateException("Cannot read Wither mouths",failure); }
    }
}
