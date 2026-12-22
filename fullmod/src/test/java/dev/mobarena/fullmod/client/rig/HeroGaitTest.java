package dev.mobarena.fullmod.client.rig;

import java.util.Map;
import org.junit.Test;

import static dev.mobarena.fullmod.client.rig.HeroGait.Tier.*;
import static org.junit.Assert.*;

public class HeroGaitTest {
    @Test public void thresholdsAreRelativeToHeroBaseAndCombineOpposingEffects() {
        for (double base : new double[]{.0935, .10, .1095}) {
            HeroGait gait = new HeroGait();
            gait.advance(0, HeroGait.ratio(base, 0, 0, -.15), .5F);
            assertEquals(SLOW, gait.tier());
            gait.advance(50, HeroGait.ratio(base, .24*base, 0, -.20), .5F);
            assertEquals(NORMAL, gait.tier());
            gait.advance(100, HeroGait.ratio(base, .20*base, 0, 0), .5F);
            assertEquals(FAST, gait.tier());
            gait.advance(150, HeroGait.ratio(base, 0, .24*base, -.40), .5F);
            assertEquals(SLOW, gait.tier());
        }
    }

    @Test public void displacementAndStackedBootsCannotTriggerSprint() {
        var gait = new HeroGait();
        for (float raw : new float[]{0, .08F, .6F, 1, 3}) {
            gait.advance(100, HeroGait.ratio(.0935, 0, 0, 0), raw);
            assertEquals(NORMAL, gait.tier());
        }
        assertEquals(1, HeroGait.ratio(0, 1, 1, 1), 0);
        assertEquals(1, HeroGait.ratio(.1, Double.NaN, 0, 1), 0);
    }

    @Test public void boundaryNoiseAndRepeatedRenderPassesPreserveFootPhase() {
        var g = new HeroGait();
        g.advance(0, 1, .5F);
        g.advance(20, 1.2F, .5F);
        assertTrue(g.fast()>0 && g.fast()<1);
        float before = g.cycle();
        float weight = g.fast();
        g.advance(20, 1.18F, .5F);
        assertEquals(FAST, g.tier());
        assertEquals(before, g.cycle(), 0);
        assertEquals(weight, g.fast(), 0);
        g.advance(50, 1.15F, .5F);
        assertEquals(NORMAL, g.tier());
        g.advance(70, .80F, .5F);
        g.advance(80, .88F, .5F);
        assertEquals(SLOW, g.tier());
        g.advance(90, .90F, .5F);
        assertEquals(NORMAL, g.tier());
        g.advance(100, 1.3F, 0);
        assertEquals(0, g.cycle(), 0);
    }

    @Test public void oneFootCycleMatchesEachApprovedClip() {
        float[] ratio = {.7F,1F,1.4F};
        double[] duration = {1100,725,575};
        for (int i=0; i<3; i++) {
            var g = new HeroGait();
            for (int f=0; f<=3; f++) g.advance(duration[i]*f/4,ratio[i],.4F);
            assertEquals(.75F,g.cycle(),.0001F);
        }
    }

    private static Map<String,BoneTransform> sample(String hero, float speed, float ratio) {
        var rig = new LayeredAnimator(RigSkeleton.archetypeFor(hero));
        rig.setHero(hero);
        var input = new LayeredAnimator.LocomotionInput(0, .54F, speed, 1,0,0,0,
                false,false,false,false,false,false,0,ratio);
        return Map.copyOf(rig.evaluate(0,input));
    }

    @Test public void stationaryHasteDoesNotPlayWalkAndMovingHeroesChangePose() {
        assertNotNull(SkeletonGaits.class.getResource("/assets/mobarena/animations/skeleton.gaits"));
        for (var hero : new String[]{"skeleton","zombie","panda","spider","slime","bee"}) {
            assertEquals(hero,sample(hero,0,1),sample(hero,0,1.5F));
            var normal = sample(hero,.5F,1);
            assertNotEquals(hero,normal,sample(hero,.5F,.75F));
            assertNotEquals(hero,normal,sample(hero,.5F,1.30F));
        }
        assertNotEquals(sample("skeleton",.5F,1).get(RigSkeleton.UPPER_ARM_L),
                        sample("skeleton",.5F,1.3F).get(RigSkeleton.UPPER_ARM_L));
    }
}
