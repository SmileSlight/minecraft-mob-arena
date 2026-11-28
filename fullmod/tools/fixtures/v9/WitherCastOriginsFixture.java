import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.WitherCastOrigins;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** Pure generated-model and public geometry checks. No renderer, world or server is started. */
public final class WitherCastOriginsFixture {
    private static int checks;
    private static void check(boolean value,String name) { checks++; if(!value)throw new AssertionError(name); }
    private static void close(double a,double b,String name) { check(Math.abs(a-b)<1e-7,name+": "+a+" vs "+b); }
    private static void vector(Vec3 a,Vec3 b,String name) { close(a.distanceTo(b),0,name); }
    private static boolean finite(Vec3 p) { return Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z); }
    private static double component(JsonArray values,int index) { return values.get(index).getAsDouble(); }
    private static Vec3 authored(JsonObject bones,String mouth,double formation) {
        List<String> chain=new ArrayList<>();
        for(String name=mouth; name!=null;) {
            chain.add(name);
            JsonObject bone=bones.getAsJsonObject(name);
            name=bone.has("parent")&&!bone.get("parent").isJsonNull()?bone.get("parent").getAsString():null;
            check(chain.size()<=32,"generated hierarchy bounded");
        }
        // Independent matrix composition follows actual ModelPart parent -> child transforms.
        Matrix4d matrix=new Matrix4d();
        for(int i=chain.size()-1;i>=0;i--) {
            String name=chain.get(i); JsonObject bone=bones.getAsJsonObject(name);
            JsonArray offset=bone.getAsJsonArray("offset"),rotation=bone.getAsJsonArray("rotation");
            double x=component(offset,0),y=component(offset,1),z=component(offset,2);
            if(name.equals("head_left")){x+=4*formation;y-=5*formation;}
            if(name.equals("head_right")){x-=4*formation;y-=5*formation;}
            if(name.equals("body"))y-=2*formation;
            matrix.translate(x,y,z).rotateZYX(Math.toRadians(component(rotation,2)),
                    Math.toRadians(component(rotation,1)),Math.toRadians(component(rotation,0)));
        }
        Vector3d point=matrix.transformPosition(new Vector3d());
        return new Vec3(-point.x/16,(24-point.y)/16,-point.z/16);
    }
    public static void main(String[] args)throws Exception {
        JsonObject bones;
        try(var stream=WitherCastOriginsFixture.class.getResourceAsStream("/assets/mobarena/costume_meshes.json")) {
            check(stream!=null,"actual generated model is on current runtime classpath");
            bones=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("wither").getAsJsonObject("bones");
        }
        String[] names={"mouth_origin_left","mouth_origin","mouth_origin_right"};
        for(String name:names)check(bones.has(name),"generated mouth exists: "+name);
        for(double formation:new double[]{0,.5,1}) {
            var bind=WitherCastOrigins.bindOrigins(formation,0);
            check(bind.size()==3,"three real bind mouths");
            for(int i=0;i<3;i++)vector(bind.get(i),authored(bones,names[i],formation),"independent generated parent matrix "+i);
        }
        close(WitherCastOrigins.intro(-1),0,"intro lower bound");
        close(WitherCastOrigins.intro(3),.5,"intro midpoint");
        close(WitherCastOrigins.intro(6),1,"six-tick intro complete");
        close(WitherCastOrigins.intro(100),1,"intro upper bound");
        Vec3 feet=new Vec3(40,70,-20);
        for(double time:new double[]{0,137,200000}) {
            var local=WitherCastOrigins.origins(time,.7,.35);
            var forward=WitherCastOrigins.worldOrigins(feet,new Vec3(0,0,1),time,.7,.35,"wither_heads");
            var right=WitherCastOrigins.worldOrigins(feet,new Vec3(1,0,0),time,.7,.35,"wither_heads");
            check(forward.size()==3,"chorus three real mouths");
            for(int i=0;i<3;i++) {
                check(finite(forward.get(i)),"animated world mouth finite");
                vector(forward.get(i),feet.add(-local.get(i).x,local.get(i).y,local.get(i).z),"Z-facing authored yaw transform");
                vector(right.get(i),feet.add(local.get(i).z,local.get(i).y,local.get(i).x),"X-facing authored yaw transform");
            }
            var center=WitherCastOrigins.worldOrigins(feet,new Vec3(0,0,1),time,.7,.35,"wither_center");
            check(center.size()==1,"ordinary Q one real center mouth");
            vector(center.getFirst(),forward.get(1),"normal and chorus share center mouth");
            Vec3 reference=forward.get(1),direction=new Vec3(.2,-.1,1).normalize();
            Vec3 end=WitherCastOrigins.convergeEndpoint(reference,direction,14,forward,14);
            check(end.subtract(reference).cross(direction).length()<1e-7,"common endpoint remains on requested ray");
            check(end.distanceTo(reference)<=14.000001,"profile range bounded");
            for(Vec3 start:forward)check(start.distanceTo(end)<=14.000001,"every real mouth can reach common endpoint");
            Vec3 beyond=end.add(direction.scale(.00001));
            check(beyond.distanceTo(reference)>14 || forward.stream().anyMatch(start->start.distanceTo(beyond)>14),
                    "shared endpoint is maximal, not an arbitrary short ray");
        }
        var ground=WitherCastOrigins.bindOrigins(0,0);
        var hovered=WitherCastOrigins.bindOrigins(0,.35);
        for(int i=0;i<3;i++)vector(hovered.get(i),ground.get(i).add(0,.35,0),"hover counted once");
        var spread=WitherCastOrigins.bindOrigins(1,0);
        check(spread.get(0).distanceTo(spread.get(2))>ground.get(0).distanceTo(ground.get(2)),"chorus side heads really spread");
        vector(WitherCastOrigins.convergeEndpoint(feet,Vec3.ZERO,14,ground,14),feet,"zero aim bounded");
        System.out.println("WitherCastOriginsFixture checks="+checks+" PASS");
    }
}
