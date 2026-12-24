package dev.mobarena.fullmod.client;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.junit.Test;
import static org.junit.Assert.*;

/** Sample the shipped clips, including fractional frames and low-weight casts. */
public class MotionProjectilePropsTest {
    private static boolean visible(String hero, String id, String bone, float frame, float weight, boolean preview) {
        var rig = MotionLibrary.get(hero);
        var clip = rig.clips().get(id);
        var base = new MotionLocomotion.Sample(rig.clips().get("idle"), 0);
        var action = new MotionActions.Selection(clip, frame / (clip.frames()-1), weight);
        var pose = new MotionPose(1, hero, 0, 0, rig, base, null, 0, action, preview);
        var part = new ModelPart(List.of(), Map.of());
        pose.apply(name -> name.equals(bone) ? part : null);
        return part.visible;
    }

    @Test public void rocketAndSalvoLeaveTheRailOnlyInPreview() {
        for (String id : List.of("q", "last", "fire", "finale")) {
            var clip = MotionLibrary.get("pillager").clips().get(id);
            String name = id.equals("fire") ? "arrow" : "bolt_heavy";
            int frame = clip.contact();
            assertTrue(id, visible("pillager", id, name, frame, 1, false));
            assertTrue(id, visible("pillager", id, name, frame + 4, 1, true));
            int nextFeed = id.equals("q") ? 14 : 9;
            for (float w : new float[]{1, .5F, .08F}) {
                for (float f = .25F; f < nextFeed; f += .25F)
                    assertFalse(id + " +" + f, visible("pillager", id, name, frame + f, w, false));
            }
        }
        assertTrue(visible("pillager","q","arrow",37,1,false));
        assertFalse(visible("pillager","q","bolt_heavy",37,1,false));
    }

    @Test public void threeDartsStayTogetherAtReleaseAndFeedAfterwards() {
        for (String id : List.of("attack", "hip", "slide_attack")) {
            int frame = MotionLibrary.get("pillager").clips().get(id).contact();
            for (String name : List.of("arrow", "bolt_right", "bolt_left")) {
                assertTrue(visible("pillager", id, name, frame, 1, false));
                assertFalse(visible("pillager", id, name, frame + 1, .15F, false));
                assertFalse(visible("pillager", id, name, frame + 8.5F, 1, false));
                assertTrue(visible("pillager", id, name, frame + 10, 1, false));
                assertTrue(visible("pillager", "reload", name, 66, 1, false));
            }
        }
    }

    @Test public void magazineOverridesCannotReintroduceAnInterpolatedReturn() {
        var rig = MotionLibrary.get("pillager");
        for (boolean cannon : new boolean[]{false, true}) {
            var clip = rig.clips().get(cannon ? "r" : "barrage");
            for (int i=0; i<rig.bones().size(); i++) {
                String name = rig.bones().get(i).name();
                if (!name.equals("arrow") && !name.startsWith("bolt_")) continue;
                for (int spent=1; spent<=4; spent++) {
                    for (int age=206; age<=410; age++) {
                        float t = MotionPillager.magazineTime(clip, cannon, spent, age);
                        float[] p = new float[10];
                        clip.sample(i,t,p);
                        boolean shown = p[7] > .0011F && !MotionProjectileProps.detached("pillager",name,clip,t,p);
                        boolean active = switch (name) {
                            case "arrow" -> spent < 3;
                            case "bolt_heavy" -> spent == 3;
                            default -> !cannon && spent < 3;
                        };
                        // The fourth shot feeds a different mesh, so it never
                        // has to interpolate from the previous round in flight.
                        assertEquals(name + " " + spent + " @" + age,
                                active && (spent == 3 || age >= 225), shown);
                    }
                }
            }
        }
    }

    @Test public void repeatedDrawsAreKeptAndFreeFlightsAreSuppressed() {
        for (int hit : new int[]{13,30,47}) {
            assertTrue(visible("skeleton","rapid","arrow",hit,1,false));
            assertFalse(visible("skeleton","rapid","arrow",hit+4,.1F,false));
        }
        assertTrue(visible("spider_jockey","r","arrow",32,1,false));
        assertFalse(visible("spider_jockey","r","arrow",41,.15F,false));
        assertFalse(visible("piglin","attack","arrow",8,.2F,false));
        assertTrue(visible("piglin","attack","arrow",20,1,false));
    }

    @Test public void independentWorldPropsDoNotOrbitTheCaster() {
        assertTrue(visible("pillager","w","smoke_ball",16,1,true));
        assertFalse(visible("pillager","w","smoke_ball",16,1,false));
        assertFalse(visible("pillager","w","smoke_ball",28,1,false));
        assertTrue(visible("skeleton","q","bone_blade",20,1,false));
        assertFalse(visible("skeleton","q","bone_blade",32,1,false));
        assertTrue(visible("skeleton","q","bone_blade",53,1,false));
        for (String id : List.of("e","ricochet")) {
            assertTrue(visible("piglin",id,"coin",10,1,false));
            assertFalse(visible("piglin",id,"coin",25,1,false));
        }
        assertTrue(visible("piglin","weigh","coin",40,1,false));
    }
}
