package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.server.ArenaStatuses.SourceStacks;
import dev.mobarena.fullmod.server.EngineV2SquadsBiomes.ToxicMire;
import dev.mobarena.fullmod.server.V9RoleCRuntime.BiteReward;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class CaveSpiderSettlementTest {
    private static final double EPS = 1e-6;

    private static JsonObject resource(String path) throws IOException {
        try (var in = CaveSpiderSettlementTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject skill(String id) throws IOException {
        return obj(obj(resource("professions/cave_spider"), "skills"), id);
    }

    @Test public void mireDosesOnLandingAndEachElapsedSecondRegardlessOfTheWorldClock() {
        for (int hz : new int[]{20, 60}) {
            long landing = 7L * hz + 3;
            var mire = new ToxicMire(Vec3.ZERO, 3, landing, hz);
            assertEquals(landing + 7L * hz / 2, mire.until());
            var doses = new ArrayList<Long>();
            for (long tick = landing - 1; tick <= landing + 5L * hz; tick++) {
                if (mire.dose(tick)) doses.add(tick - landing);
                assertFalse("A second scan must not repeat the dose", mire.dose(tick));
            }
            assertEquals(List.of(0L, (long) hz, 2L * hz, 3L * hz), doses);
        }
    }

    @Test public void standingInMireForItsLifetimePaysSevenPoisonPulsesIncludingTheTail() throws IOException {
        var rule = resource("statuses/poison");
        int cap = integer(rule, "maxStacks", 0);
        assertEquals(4, cap);
        for (int hz : new int[]{20, 60}) {
            long landing = 4L * hz + 7;
            var mire = new ToxicMire(Vec3.ZERO, 3, landing, hz);
            int lifetime = integer(rule, "duration", 0) * hz / 20;
            var clock = new StatusPulse(landing, integer(rule, "interval", 0) * hz / 20);
            var layers = new ArrayList<SourceStacks<Object>>();
            var caster = new Object();
            var stacksPaid = new ArrayList<Integer>();
            double damage = 0;
            for (long now = landing; now <= landing + 9L * hz; now++) {
                if (mire.dose(now)) {
                    int count = ArenaStatuses.reserveStacks(layers, caster, 1, cap, true);
                    layers.add(new SourceStacks<>(caster, EngineV2SquadsBiomes.venomPower(18), count, "", now + lifetime));
                }
                assertEquals(1, layers.size());
                var layer = layers.getFirst();
                if (clock.claim(now, layer.until)) {
                    stacksPaid.add(layer.stacks);
                    damage += layer.pulseDamage(rule, 0, 0, 1000 - damage, 1000, true);
                }
            }
            assertEquals(landing + 7L * hz, layers.getFirst().until);
            assertEquals(List.of(1, 2, 3, 4, 4, 4, 4), stacksPaid);
            assertEquals(176, damage, EPS); // 22 stack pulses at the 8 HP cap, before resistance.
        }
    }

    @Test public void basicAttacksAndSpellDosesShareFourStacksAndUseTheLatestPower() throws IOException {
        var passive = skill("poison");
        var rule = resource("statuses/poison");
        int cap = integer(rule, "maxStacks", 0);
        assertEquals("attack", str(passive, "trigger", ""));
        assertEquals(1, arr(passive, "effects").asList().stream()
                .filter(e -> "poison".equals(str(e.getAsJsonObject(), "key", ""))).count());
        var caster = new Object();
        var layers = new ArrayList<SourceStacks<Object>>();
        for (int i = 1; i <= 5; i++) {
            double power = i == 1 ? EngineV2SquadsBiomes.venomPower(18)
                    : V9RoleCRuntime.poisonPower(passive, 1, 50);
            int count = ArenaStatuses.reserveStacks(layers, caster, 1, cap, true);
            var layer = new SourceStacks<>(caster, power, count, "", 80 + i);
            layers.add(layer);
            assertEquals(1, layers.size());
            assertEquals(Math.min(i, 4), count);
            assertEquals(i == 1 ? 21 : 6 * count, layer.pulseDamage(rule, 0, 0, 3000, 3000, true), EPS);
        }
        for (int rank = 1; rank <= 4; rank++) {
            double power = V9RoleCRuntime.poisonPower(passive, rank, 100);
            assertEquals(4.8 + (rank - 1) * 1.2 + 2.4,
                    new SourceStacks<>(caster, power, 1, "", 80).pulseDamage(rule, 0, 0, 3000, 3000, true), EPS);
        }
        assertEquals(9.5, EngineV2SquadsBiomes.venomPower(1), EPS);
        assertEquals(35, EngineV2SquadsBiomes.venomPower(18), EPS);
    }

    @Test public void onlyOneBiteInAPaidPairCanRefundEnergyAndShortenCooldown() throws IOException {
        var bite = skill("pinch");
        var chain = new SkillLifecycle();
        var reward = new BiteReward();
        long now = 121;
        assertFalse(reward.claim());
        assertEquals(16, SkillLifecycle.cost(bite, "cost", false), EPS);
        chain.accepted("pinch", bite, now, false);
        reward.begin(false);
        assertTrue(reward.claim());
        assertTrue(chain.recast("pinch", now + 1));
        assertEquals(0, SkillLifecycle.cost(bite, "cost", true), EPS);
        chain.accepted("pinch", bite, now + 1, false);
        reward.begin(true);
        assertFalse(reward.claim());
        assertFalse(chain.recast("pinch", now + 2));

        // A first bite against a clean target leaves the one reward for the follow-up.
        reward.begin(false);
        reward.begin(true);
        assertTrue(reward.claim());
        assertFalse(reward.claim());
        long floor = EngineClock.secondsToTicks(.65);
        for (long remaining : new long[]{0, floor - 1, floor, floor + 1, EngineClock.secondsToTicks(4.5)}) {
            assertEquals(Math.min(remaining, floor), remaining - BiteReward.reduction(remaining));
        }
    }

    @Test public void poisonedBiteAndPetrifyUseTheirAuthoredBonuses() throws IOException {
        var bite = arr(skill("pinch"), "effects").get(0).getAsJsonObject();
        for (int rank = 1; rank <= 5; rank++) {
            double plain = 42 + 14 * (rank - 1) + .25 * 80 + .35 * 100;
            assertEquals(plain, EngineV2SquadsBiomes.biteDamage(bite, rank, 80, 100, false), EPS);
            assertEquals(plain + 22 + 10 * (rank - 1) + .28 * 100,
                    EngineV2SquadsBiomes.biteDamage(bite, rank, 80, 100, true), EPS);
        }
        var petrify = arr(skill("mine"), "effects").get(0).getAsJsonObject();
        for (int stacks = 0; stacks <= 5; stacks++) {
            assertEquals(35 * Math.min(4, stacks), EngineV2SquadsBiomes.petrifyBonus(petrify, stacks, 1000), EPS);
        }
        assertEquals(0, EngineV2SquadsBiomes.petrifyBonus(petrify, 4, 0), EPS);
    }
}
