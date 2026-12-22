package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import org.junit.Test;
import static org.junit.Assert.*;

/** These tests read the same compressed motion data as a live player. */
public final class MotionPillagerTest {
    private final MotionLibrary.Rig rig = MotionLibrary.get("pillager");
    private final MotionPillager gun = new MotionPillager();
    private static final String R = "curtain_salvo";

    private static PillagerClient.AmmoView rounds(int n) {
        return new PillagerClient.AmmoView(n, 4, false, 0, false, false);
    }

    private static PlayerActions.BasicView basic(int serial, boolean released) {
        return new PlayerActions.BasicView("pillager", serial, 1, released, 0, 0, 1, -1);
    }

    @Test public void fourShotsRespectReleaseAndReloadClock() {
        String[] ids = {"attack", "hip", "attack", "last"};
        for (int i = 0; i < 4; i++) {
            int serial = 22+i, now = i*750;
            gun.event(Wire.CUE_BASIC, serial, "", i==3, now);
            var raised = gun.choose(rig, now+140, null, basic(serial, false), rounds(4-i), false);
            assertEquals(ids[i], raised.clip().id());
            assertEquals(raised.clip().contact(), raised.time() * (raised.clip().frames()-1), .001);
            gun.event(Wire.CUE_PROJECTILE, serial, "", i==3, now+180);
            var fired = gun.choose(rig, now+180, null, basic(serial, true), rounds(3-i), false);
            assertEquals(raised, fired);
        }
        var reload = gun.choose(rig, 3550, null, null,
                new PillagerClient.AmmoView(0, 4, true, .6F, false, false), false);
        assertEquals("reload", reload.clip().id());
        assertEquals(.5F, reload.time(), .001F);
        assertNull(gun.choose(rig, 4500, null, null, rounds(4), false));
    }

    @Test public void slideDoesNotFireUntilBasicCue() {
        gun.event(Wire.CUE_CAST, 7, "quick_slide", false, 100);
        assertNull(gun.choose(rig, 200, null, null, rounds(2), true));
        gun.event(Wire.CUE_BASIC, 8, "", false, 400);
        assertEquals("slide_attack", gun.choose(rig, 500, null, basic(8, false), rounds(2), true).clip().id());
    }

    private String at(int ms, boolean moving) {
        var clip = gun.choose(rig, ms, null, null, null, moving);
        return clip == null ? "" : clip.clip().id();
    }

    @Test public void onlySalvoEndClosesCannonAndFinalRecoilSurvivesSameTickEnd() {
        gun.event(Wire.CUE_CAST, 41, R, false, 0);
        assertEquals("deploy", at(300, false));
        gun.event(Wire.CUE_CAST, 39, "smokescreen", false, 450);
        assertEquals("aim", at(1000, false));
        gun.event(Wire.CUE_PROJECTILE, 42, R, false, 1300);
        gun.event(Wire.CUE_FIELD_END, 42, R, false, 1350);
        assertEquals("fire", at(1580, false));
        assertEquals("aim", at(1940, false));
        gun.event(Wire.CUE_PROJECTILE, 45, R, true, 3500);
        gun.event(Wire.CUE_FIELD_END, 41, R, false, 3500);
        assertEquals("finale", at(4000, false));
        assertEquals("stow", at(4100, false));
        assertEquals("", at(5200, false));
    }

    @Test public void cancelSkipsInstallationAndLateObserversStartAiming() {
        var snapshot = new PillagerClient.AmmoView(3, 4, false, 0, true, false);
        assertEquals("aim", gun.choose(rig, 2000, null, null, snapshot, false).clip().id());
        gun.event(Wire.CUE_CANCEL, 0, R, false, 2300);
        assertEquals("cancel", at(2340, false));
        assertEquals("to_run", at(2400, true));
        gun.event(Wire.CUE_CAST, 54, "powder_bolt", false, 2600);
        assertEquals("", at(2610, false));
    }

    private float scale(MotionLibrary.Clip clip, String name, float time) {
        float[] pose = new float[10];
        for (int i = 0; i < rig.bones().size(); i++) {
            if (!name.equals(rig.bones().get(i).name())) continue;
            clip.sample(i, time, pose);
            return pose[7];
        }
        throw new AssertionError(name);
    }

    @Test public void indexedMagazineUsesSplitDartsThenHeavyRoundAndStaysEmpty() {
        for (boolean cannon : new boolean[]{false, true}) {
            var clip = rig.clips().get(cannon ? "r" : "barrage");
            for (int spent = 0; spent <= 4; spent++) {
                float time = MotionPillager.magazineTime(clip, cannon, spent, 5000);
                for (int cell = 1; cell <= 4; cell++)
                    assertEquals(cell > spent, scale(clip, "chamber_"+cell, time) > .5F);
                assertEquals(spent == 3, scale(clip, "bolt_heavy", time) > .5F);
                assertEquals(spent < 3, scale(clip, "arrow", time) > .5F);
                assertEquals(!cannon && spent < 3, scale(clip, "bolt_left", time) > .5F);
                assertEquals(!cannon && spent < 3, scale(clip, "bolt_right", time) > .5F);
            }
        }
    }
}
