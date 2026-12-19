package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.AnimationClip;
import dev.mobarena.fullmod.client.rig.AnimationNotify;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSkeleton;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class RavagerChargePoseTest {
    private static JsonObject read(String file) throws IOException {
        try (var stream = RavagerChargePoseTest.class.getResourceAsStream("/" + file + ".json")) {
            assertNotNull(file, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void chargeCallsThenDropsItsHornsAtReleaseAndThrowsDustAtMidpointAndEnd() throws IOException {
        var skill = read("data/mobarena/mobarena/professions/ravager").getAsJsonObject("skills").getAsJsonObject("watch");
        var clip = AnimationClip.fromJson("ravager/watch", read("assets/mobarena/animations/ravager/watch"));
        var frame = FrameProfile.of(skill);
        int start = frame.windupMs();
        int travel = skill.getAsJsonObject("travel").get("ticks").getAsInt() * (int)EngineClock.LEGACY_MS_PER_TICK;
        assertEquals(travel, frame.activeMs());
        assertEquals(start + travel + frame.animRecoveryMs(), clip.durationMs(), .0001);
        assertTrue(clip.sampleBone("head", start - 120).rx() < 0);
        assertTrue(clip.sampleBone("jaw", start - 200).rx() > clip.sampleBone("jaw", start).rx());
        assertTrue(clip.sampleBone("neck", start).rx() > 0);
        for (String bone : clip.tracks().keySet()) assertTrue(bone, clip.sampleBone(bone, clip.durationMs()).isIdentity());
        var animator = new LayeredAnimator(RigSkeleton.Archetype.QUADRUPED);
        var dust = new ArrayList<Integer>();
        animator.setNotifyListener((animation, event, now) -> {
            if (event.type().equals(AnimationNotify.DUST_PUFF)) dust.add((int)event.timeMs());
        });
        animator.playClip(clip, null, 0, clip.durationMs(),
                clip.durationMs() - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS, 7, 0, 0);
        for (int t = 0; t <= start + travel; t += 10) {
            if (t == start) animator.resyncSerial(7, t, start);
            animator.cancelForMovement(t);
            animator.evaluate(t, LayeredAnimator.LocomotionInput.REST);
            assertTrue(animator.isPlayingSerial(7));
        }
        animator.evaluate(clip.durationMs() + 1, LayeredAnimator.LocomotionInput.REST);
        assertFalse(animator.hasActiveSkillClip());
        assertEquals(List.of(start, start + travel / 2, start + travel), dust);
    }

    @Test public void interruptingTheCallCancelsAllThreeFootfalls() throws IOException {
        var clip = AnimationClip.fromJson("ravager/watch", read("assets/mobarena/animations/ravager/watch"));
        var animator = new LayeredAnimator(RigSkeleton.Archetype.QUADRUPED);
        var fired = new ArrayList<AnimationNotify>();
        animator.setNotifyListener((c, event, now) -> fired.add(event));
        animator.playClip(clip, null, 0, clip.durationMs(), 9, 0, 0);
        double stop = clip.notifies().getFirst().timeMs() - 10;
        animator.evaluate(stop, LayeredAnimator.LocomotionInput.REST);
        assertTrue(animator.isPlayingSerial(9));
        animator.cancelSerial(9, stop);
        for (double t = stop; t < clip.durationMs(); t += 10)
            animator.evaluate(t, LayeredAnimator.LocomotionInput.REST);
        assertTrue(fired.isEmpty());
        assertFalse(animator.hasActiveSkillClip());
    }
}
