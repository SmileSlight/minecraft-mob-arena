package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ActionTimingTest {
    private static JsonObject hero(String name) throws IOException {
        try (var in = ActionTimingTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + name + ".json")) {
            assertNotNull(name, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String hero, String id) throws IOException {
        return hero(hero).getAsJsonObject("skills").getAsJsonObject(id);
    }

    @Test public void allPlayableCastsUseOneWindupAndSeparateLogicAndAnimationWindows() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var names = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions").keySet();
            assertTrue(names.size() >= 52);
            var reworked = Set.of("stray", "bogged", "parched", "illusioner", "creeper", "charged_creeper");
            for (var name : names) {
                var skills = hero(name).getAsJsonObject("skills");
                int manual = 0;
                for (var row : skills.entrySet()) {
                    var skill = row.getValue().getAsJsonObject();
                    String trigger = skill.get("trigger").getAsString();
                    if (!trigger.equals("cast") && !trigger.equals("variant")) continue;
                    manual++;
                    String id = name + "/" + row.getKey();
                    var frame = FrameProfile.of(skill);
                    assertNotNull(id, frame);
                    assertTrue(id, frame.logicRecoveryMs() > 0);
                    assertTrue(id, frame.animRecoveryMs() > frame.logicRecoveryMs());
                    assertEquals(id, frame.animRecoveryMs() - frame.logicRecoveryMs(), frame.cancelableMs());
                    if (reworked.contains(name)) assertEquals(id, 120, frame.bufferMs());
                    else assertTrue(id, frame.bufferMs() >= 130 && frame.bufferMs() <= 150);
                    switch (frame.windupSource()) {
                        case "cast" -> {
                            if (!SkillPresentation.selfCleanse(skill))
                                assertEquals(id, frame.windupTicks(), SkillPresentation.castWindup(skill));
                        }
                        case "area", "channel" -> {
                            assertEquals(id, 0, SkillPresentation.castWindup(skill));
                            int delay = skill.has("area") ? skill.getAsJsonObject("area").get("delay").getAsInt()
                                    : skill.getAsJsonObject("channel").get("durationTicks").getAsInt();
                            if (id.equals("charged_creeper/sky_splitter")) {
                                // The summon gesture ends before the bolt. Walking out of the area is counterplay.
                                assertEquals(240, frame.windupMs());
                                assertEquals(28, delay);
                                assertTrue(frame.windupMs() + frame.activeMs() + frame.animRecoveryMs() < delay * 50);
                            } else assertEquals(id, delay * 50, frame.windupMs());
                        }
                        case "charge" -> {
                            assertTrue(id, skill.has("charge"));
                            assertEquals(id, 0, SkillPresentation.castWindup(skill));
                        }
                        default -> fail(id + " " + frame.windupSource());
                    }
                }
                assertTrue(name, manual >= 4);
            }
        }
    }

    @Test public void queuedInputsHonorTheAuthoredWindowAndOnlyTheLastOneFires() {
        var recovery = new CastRecovery();
        recovery.beginDual("test", 100, 7, 10, 6, 15, 2, false);
        int[] calls = new int[2];
        Runnable perform = () -> calls[0]++;
        Runnable reject = () -> calls[1]++;
        assertTrue(recovery.intercept(113, 0, false, perform, reject));
        assertArrayEquals(new int[]{0, 1}, calls);
        assertTrue(recovery.intercept(114, 1, false, () -> fail("replaced command"), reject));
        assertTrue(recovery.intercept(115, -1, false, perform, reject));
        assertArrayEquals(new int[]{0, 2}, calls);
        recovery.tick(115);
        assertTrue(recovery.movementLocked(115));
        recovery.tick(116);
        recovery.tick(117);
        assertArrayEquals(new int[]{1, 2}, calls);
        assertFalse(recovery.movementLocked(116));
        assertTrue(recovery.animActive(124));
        assertTrue(recovery.expired(125));
        recovery.beginDual("zero", 130, 8, 3, 3, 5, 0, false);
        assertFalse(recovery.acceptsBuffer(135, false));
        assertTrue(recovery.intercept(135, 3, false, perform, reject));
        recovery.tick(136);
        assertArrayEquals(new int[]{1, 3}, calls);
    }

    @Test public void stingAllowsWingbeatAtContactEndBeforeOrdinaryUnlock() throws IOException {
        var f = FrameProfile.of(skill("bee", "sting"));
        assertNotNull(f);
        var recovery = new CastRecovery();
        long contact = f.windupEngineTicks();
        recovery.beginDual("sting", contact, 42, f.activeEngineTicks(), f.logicRecoveryEngineTicks(),
                f.animRecoveryEngineTicks(), f.bufferEngineTicks(), f.earlyDash());
        long early = contact + f.activeEngineTicks();
        assertFalse(recovery.canFollow(early - 1, true));
        assertTrue(recovery.canFollow(early, true));
        assertFalse(recovery.canFollow(early, false));
        assertTrue(recovery.canFollow(early + f.logicRecoveryEngineTicks(), false));
        assertEquals(EngineClock.msToTicks(150), f.activeEngineTicks());
        assertEquals(EngineClock.msToTicks(150), f.bufferEngineTicks());
        assertTrue(recovery.acceptsBuffer(early - f.bufferEngineTicks(), true));
        assertFalse(recovery.acceptsBuffer(early - f.bufferEngineTicks() - 1, true));
    }

    @Test public void telegraphsWithStartupBuffsWaitForContactButTravelDoesNotWaitTwice() throws IOException {
        for (var key : new String[]{"panda/nap","mutant_zombie/ironhide","zombie/carrion","wither/storm"}) {
            var parts = key.split("/");
            var skill = skill(parts[0], parts[1]);
            assertTrue(key, skill.has("startBuff"));
            assertTrue(key, ArenaSkills.borrowsWindup(FrameProfile.of(skill), skill));
            assertEquals(key, 0, SkillPresentation.castWindup(skill));
        }
        assertFalse(skill("bee", "wingbeat").has("travel"));
        var leap = skill("spider", "pounce");
        assertTrue(leap.has("travel"));
        assertFalse(ArenaSkills.borrowsWindup(FrameProfile.of(leap), leap));
        assertEquals(0, SkillPresentation.castWindup(leap));
    }

    @Test public void dashRecoveryStartsAtTheChargedTravelEnd() throws IOException {
        assertEquals(0, ArenaSkills.chargeMoveSpeed(skill("panda", "roll")), 0);
        assertEquals(.45, ArenaSkills.chargeMoveSpeed(skill("skeleton_horse_rider", "sentence")), 0);
        checkDash(skill("panda", "roll"), 12, 7);
        checkDash(skill("skeleton_horse_rider", "sentence"), 4, 18);
    }

    private static void checkDash(JsonObject skill, int tapTicks, int chargedTicks) {
        var tap = FrameProfile.of(skill);
        assertEquals(tapTicks * 50, tap.activeMs());
        skill.addProperty("_castScale", skill.getAsJsonObject("charge").get("maxMultiplier").getAsDouble());
        var charged = FrameProfile.of(skill);
        assertEquals(chargedTicks, charged.activeTicks());
        assertEquals(EngineClock.legacyTicksToEngine(chargedTicks), charged.activeEngineTicks());
        assertEquals(tap.logicRecoveryMs(), charged.logicRecoveryMs());
        assertEquals(tap.animRecoveryMs(), charged.animRecoveryMs());
        assertEquals(charged.activeEngineTicks() + tap.animRecoveryEngineTicks(), charged.totalAnimEngineTicks());
    }

    @Test public void veryFastAttacksStillLeaveTimeForTheNextBasic() throws IOException {
        var weapon = hero("mutant_zombie").getAsJsonObject("weapon");
        var frame = FrameProfile.of(weapon);
        var timing = BasicAttackTiming.ofEngine(6, false, weapon, true);
        assertEquals(6, timing.periodTicks());
        assertTrue(timing.windupTicks() <= 4);
        var recovery = new CastRecovery();
        recovery.beginBasic(4, timing.windupTicks(), 6, true, frame);
        assertFalse(recovery.logicLocked(6));
        assertTrue(recovery.expired(6));
        assertEquals(6, timing.windupTicks() + timing.visualRecoveryTicks());
    }
}
