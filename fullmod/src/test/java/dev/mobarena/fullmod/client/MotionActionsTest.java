package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MotionActionsTest {
    @Test public void everyActiveSkillRoutesToItsActualSlotOrVariant() throws Exception {
        int skills = 0, actors = 0;
        try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(stream);
            var heroes = JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            for (var hero : heroes.entrySet()) {
                var rig = MotionLibrary.get(hero.getKey());
                actors++;
                for (var entry : hero.getValue().getAsJsonObject().getAsJsonObject("skills").entrySet()) {
                    var definition = entry.getValue().getAsJsonObject();
                    if (!definition.has("slot") || definition.get("slot").getAsInt() < 1) continue;
                    var clip = MotionActions.skillClip(rig,entry.getKey());
                    if (clip == null && hero.getKey().equals("ender_dragon"))
                        clip = MotionActions.skillClip(MotionLibrary.get("ender_dragon_grounded"),entry.getKey());
                    assertNotNull(hero.getKey()+"/"+entry.getKey(),clip);
                    assertEquals(entry.getKey(),clip.skillId());
                    skills++;
                }
                for (String id : List.of("q","w","e","r")) {
                    var clip = rig.clips().get(id);
                    assertSame(clip, MotionActions.skillClip(rig,clip.skillId()));
                }
                for (int flags=0;flags<8;flags++) {
                    var clip = rig.clips().get(MotionActions.attackName(rig,(flags&1)>0,(flags&2)>0,(flags&4)>0));
                    assertNotNull(hero.getKey(),clip);
                    var held = MotionActions.basicSample(clip,new PlayerActions.BasicView(hero.getKey(),2,1,false,1,0,1,-1),0);
                    var confirmed = MotionActions.basicSample(clip,new PlayerActions.BasicView(hero.getKey(),2,1,true,0,1,1,-1),0);
                    assertEquals(held.time(),confirmed.time(),.00001F);
                    assertTrue(held.time() > 0 && held.time() < 1);
                }
            }
        }
        assertEquals(52,actors);
        assertEquals(218,skills);
    }

    @Test public void multishotReviewClipsFireJustOneBeatPerAttack() {
        for (String pair : List.of("skeleton/rapid/3","piglin_brute/flurry/3","bogged/r_loop/2","parched/duet/2")) {
            var key = pair.split("/");
            var clip = MotionLibrary.get(key[0]).clips().get(key[1]);
            float previous = 0;
            for (int i = 0; i < Integer.parseInt(key[2]); i++) {
                var start = MotionActions.basicSample(clip,new PlayerActions.BasicView(key[0],i,0,false,0,0,0,-1),i);
                var hit = MotionActions.basicSample(clip,new PlayerActions.BasicView(key[0],i,1,true,0,1,1,-1),i);
                var end = MotionActions.basicSample(clip,new PlayerActions.BasicView(key[0],i,1,true,1,0,0,-1),i);
                assertEquals(previous,start.time(),.00001F);
                assertTrue(start.time() < hit.time() && hit.time() < end.time());
                previous = end.time();
            }
            assertEquals(1,previous,.00001F);
        }
    }

    @Test public void recoveryStartsExactlyAtAuthoredContactEvenAfterFullWindup() {
        var clip = MotionLibrary.get("skeleton").clips().get("r");
        var frames = new FrameProfile(6,3,14,2,0,1,"",0,false,"","","","");
        var windup = new PlayerActions.ActionView("skeleton","palisade",.40F,true,1,8,frames,1);
        var cast = new PlayerActions.ActionView("skeleton","palisade",.45F,false,1,8,frames,1);
        var end = new PlayerActions.ActionView("skeleton","palisade",1,false,0,8,frames,0);
        assertEquals(clip.contact(),MotionActions.castSample(clip,windup,true).time()*(clip.frames()-1),.0001F);
        assertEquals(MotionActions.castSample(clip,windup,true).time(),MotionActions.castSample(clip,cast,true).time(),.00001F);
        assertEquals(1,MotionActions.castSample(clip,end,true).time(),.0001F);
        assertEquals(0,MotionActions.castSample(clip,end,true).weight(),.0001F);
        assertEquals("counter",MotionActions.skillClip(MotionLibrary.get("skeleton"),"skeleton_counter_v9").id());
        assertEquals("counter",MotionActions.skillClip(MotionLibrary.get("wither_skeleton"),"parry_counter").id());
    }

    @Test public void chargeCancelAndRecastOnlyUseActionsOnTheirOwnRigAndButton() {
        for (var pair : List.of("stray/q","mutant_zombie/q","skeleton_horse_rider/r","panda/q","hoglin/r")) {
            var key = pair.split("/");
            var rig = MotionLibrary.get(key[0]);
            assertTrue(pair,rig.clips().get(MotionActions.charge(key[0],key[1])).loop());
            assertNull(MotionActions.charge(key[0],"w"));
        }
        for (var pair : List.of("stray/q","mutant_zombie/q","skeleton_horse_rider/r","giant/r","ghast/r","breeze/r","piglin/r")) {
            var key = pair.split("/");
            var rig = MotionLibrary.get(key[0]);
            assertNotNull(pair,rig.clips().get(MotionActions.cancel(rig,key[0],key[1])));
        }
        for (var pair : List.of("spider/e","cave_spider/q","zoglin/e","endermite/w","magma_cube/w","killer_rabbit/q")) {
            var key = pair.split("/");
            var rig = MotionLibrary.get(key[0]);
            assertNotNull(pair,rig.clips().get(MotionActions.secondCast(key[0],key[1])));
            assertNull(MotionActions.secondCast(key[0],"r"));
        }
    }
}
