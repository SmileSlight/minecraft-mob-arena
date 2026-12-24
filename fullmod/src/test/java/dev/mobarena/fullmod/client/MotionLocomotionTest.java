package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class MotionLocomotionTest {
    private static final UUID ACTOR = new UUID(4, 17);

    private static MotionLocomotion.Input walk(float ratio) {
        return new MotionLocomotion.Input(.4F, ratio, 0, 1, 0, false, false, false, false, false, -1, null);
    }

    private static MotionLocomotion.Input still(boolean dead, boolean recentAttack, float recall,
                                                ClientHitFeedback.Reaction reaction) {
        return new MotionLocomotion.Input(0, 1, 0, 1, 0, dead, false, false, recentAttack, false, recall, reaction);
    }

    private static MotionLocomotion.Sample target(MotionLocomotion.State state) {
        return state.layer() != null ? state.layer() : state.base();
    }

    @Test public void lurkOnlyFreezesAStationaryCreeperAndDoesNotOverrideItsGait() {
        var p = new MotionLocomotion.Player(MotionLibrary.get("creeper"), ACTOR);
        var waiting = new MotionLocomotion.Input(0, 1, 0, 1, 0, false, false, true, false, false, -1, null);
        var concealed = new MotionLocomotion.Input(.5F, 1, 0, 1, 0, false, false, true, false, false, -1, null);
        check(p.update(0, waiting), "lurk");
        check(p.update(90, concealed), "move");
        var first = p.update(250, concealed);
        var second = p.update(350, concealed);
        assertNull(first.layer());
        assertEquals("move", first.base().clip().id());
        assertNotEquals(first.base().time(), second.base().time(), .001);
        check(p.update(500, waiting), "lurk");
        check(p.update(710, still(false, false, -1, null)), "idle");
    }

    private static void check(MotionLocomotion.State state, String... names) {
        var value = target(state);
        assertTrue(value.time() >= 0 && value.time() <= 1);
        assertTrue(value.clip().id(), List.of(names).contains(value.clip().id()));
    }

    private static Set<String> forms() throws IOException {
        try (var input = MotionLocomotionTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            var profiles = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            var names = new HashSet<>(profiles.keySet());
            names.add("ender_dragon_grounded");
            return names;
        }
    }

    @Test public void allFormsSelectMovementTiersCombatResponsesAndCompleteLifeCycle() throws IOException {
        var styles = forms();
        assertEquals(53, styles.size());
        var hurt = new ClientHitFeedback.Reaction("light","hit","","basic",1,.1,1,0);
        var stun = new ClientHitFeedback.Reaction("light","control","","stun",1,.4,0,1);
        for (var style : styles) {
            var rig = MotionLibrary.get(style);
            var p = new MotionLocomotion.Player(rig, ACTOR);
            check(p.update(0, still(false, false, -1, null)), "idle");
            check(p.update(50, walk(.72F)), "walk", "glide_slow");
            check(p.update(250, walk(1)), "move");
            check(p.update(450, walk(1.32F)), "sprint", "sprint_dive", "sprint_prowl");
            check(p.update(650, still(false, true, -1, null)), "ready", "guard", "combat", "alert", "watch");
            check(p.update(1000, still(false, false, -1, hurt)), "hit", "hit_side", "hurt");
            var stunned = p.update(1200, still(false, false, -1, stun));
            check(stunned, "stun", "hit");
            assertTrue(stunned.priority());
            var recall = p.update(1990, still(false, false, .62F, null));
            check(recall, "recall");
            assertEquals(.62F, target(recall).time(), .0001F);
            assertTrue(recall.priority());
            var death = p.update(2040, still(true, false, -1, null));
            check(death, "death");
            assertTrue(death.priority());
            assertEquals(0F, target(death).time(), .0001F);
            assertEquals(1F, MotionLocomotion.death(rig, 3F).time(), .0001F);
            check(p.update(5050, still(false, false, -1, null)), "revive", "respawn", "rise");
            check(p.update(5100, walk(1)), "move");
            check(p.update(5150, still(false, false, -1, null)), "idle", "watch");
        }
    }

    @Test public void sameTickDoesNotDoubleStepAcrossPassesAndOrdinaryMovementDoesNotSprint() {
        var p = new MotionLocomotion.Player(MotionLibrary.get("skeleton"), ACTOR);
        var first = p.update(100, walk(1));
        assertSame(first, p.update(100, walk(1.5F)));
        assertEquals(0, first.base().time(), .0001);
        var moving = p.update(300, walk(1.17F));
        assertEquals(200. / 725., moving.base().time(), .0001);
        var transition = p.update(350, walk(1.25F));
        assertEquals("move", transition.base().clip().id());
        assertEquals("sprint", transition.layer().clip().id());
        assertEquals(0, transition.weight(), .0001);
        var blended = p.update(410, walk(1.17F));
        assertEquals(.5F, blended.weight(), .0001F);
        check(blended, "sprint");
        assertNull(p.update(490, walk(1.17F)).layer());
        check(p.update(550, walk(1.12F)), "move");
    }

    @Test public void yawWrapIsNotABankAndOrdinarySlowIsNotAStun() {
        var dragon = new MotionLocomotion.Player(MotionLibrary.get("ender_dragon"), ACTOR);
        var slow = new ClientHitFeedback.Reaction("light","control","","slow",1,.2,0,1);
        for (int i = 0; i < 3; i++) {
            float yaw = new float[]{179,-179,-125}[i];
            var s = dragon.update(i * 50., new MotionLocomotion.Input(.4F, .75F, yaw, 1, 0,
                    false, false, false, false, false, -1, slow));
            assertFalse(s.priority());
            check(s, i == 2 ? "bank_r" : "glide_slow");
        }
        var s = dragon.update(600, walk(.75F));
        check(s, "glide_slow");
    }

    @Test public void plantedTurnPlaysPastContactAndYieldsToWalking() {
        var p = new MotionLocomotion.Player(MotionLibrary.get("stray"), ACTOR);
        var turned = new MotionLocomotion.Input(0, 1, 90, 1, 0, false, false, false, false, false, -1, null);
        p.update(0, still(false, false, -1, null));
        check(p.update(50, turned), "turn");
        var pivot = p.update(800, turned);
        check(pivot, "turn");
        assertTrue(target(pivot).time() > .5F);
        check(p.update(850, walk(1)), "move");
        check(p.update(900, still(false, false, -1, null)), "idle");
    }

    @Test public void roleSpecificMovementAndCalmIdleAreReachable() throws IOException {
        for (var style : forms()) {
            var rig = MotionLibrary.get(style);
            var p = new MotionLocomotion.Player(rig, ACTOR);
            var rest = still(false, false, -1, null);
            p.update(0, rest);
            check(p.update(8000, rest), "inspect", "scan", "look", "gesture", "flourish", "weigh",
                    "quirk", "watch", "snarl", "draw");
            if (rig.clips().containsKey("taunt")) check(p.update(22000, rest), "taunt");
        }
        var side = new MotionLocomotion.Input(.5F, 1, 0, 0, -1, false, false, false, false, false, -1, null);
        check(new MotionLocomotion.Player(MotionLibrary.get("pillager"), ACTOR).update(0, side), "strafe_l");
        check(new MotionLocomotion.Player(MotionLibrary.get("skeleton"), ACTOR).update(0, side), "strafe_left");
        var climbing = new MotionLocomotion.Input(0, 1, 0, 1, 0, false, true, false, false, false, -1, null);
        check(new MotionLocomotion.Player(MotionLibrary.get("spider"), ACTOR).update(0, climbing), "climb_wall");
        var buried = new MotionLocomotion.Input(0, 1, 0, 1, 0, false, false, true, false, false, -1, null);
        check(new MotionLocomotion.Player(MotionLibrary.get("silverfish"), ACTOR).update(0, buried), "burrow_idle");
    }
}
