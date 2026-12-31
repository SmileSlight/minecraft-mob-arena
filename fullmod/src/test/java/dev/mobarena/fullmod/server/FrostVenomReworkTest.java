package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.FrostVenomRework.*;
import static org.junit.Assert.*;

public final class FrostVenomReworkTest {
    private static final double EPSILON = 1.0e-8;
    private static int ticks(int legacy) { return EngineClock.legacyTicksToEngine(legacy); }

    private static JsonObject data(String path) throws IOException {
        try (var input = FrostVenomReworkTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, input);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void statusTablesDoNotApplyASecondPoisonOrAttackSpeedBonus() throws IOException {
        JsonObject venom = data("statuses/bogged_venom_v20");
        assertEquals(5, integer(venom, "maxStacks", 0));
        assertEquals("mark", str(venom, "mechanic", ""));
        assertEquals(3, integer(data("statuses/stray_blight_v20"), "maxStacks", 0));
        for (String id : new String[] {"stray_tempo_v20", "bogged_ambush_as_v20"}) {
            JsonObject status = data("statuses/" + id);
            assertEquals("attack_haste", str(status, "mechanic", ""));
            assertFalse(obj(status, "stats").has("attack_speed"));
        }
    }

    @Test public void barrageSuppressesOnlyTheGenericDartFlight() {
        double speed = EngineClock.perLegacyTickToEngine(1.7);
        assertEquals(0, ArenaCombat.basicReleaseTicks(true, true, 10.4, speed));
        assertEquals((int)Math.ceil(7.2 / speed), ArenaCombat.basicReleaseTicks(true, false, 7.2, speed));
        assertEquals(ticks(4), ArenaCombat.basicReleaseTicks(false, false, 2, speed));
    }

    @Test public void legacyBarrageKeepsBaseRangeAndUsesOneFlatAttackModifier() throws IOException {
        JsonObject hero = data("professions/bogged");
        JsonObject status = data("statuses/bogged_barrage_v20");
        JsonObject stats = obj(status, "stats");
        assertFalse(stats.has("attack_range"));
        assertFalse(bool(status, "percentStats", false));
        assertEquals(10.4, num(obj(hero, "stats"), "attack_range", 0) + BARRAGE_RANGE_BONUS, EPSILON);
        assertEquals(26, num(stats, "attack_damage", 0), EPSILON);
    }

    @Test public void canopyHasOneBurstAndFiveSeparatelyScaledPulses() throws IOException {
        JsonObject skill = obj(obj(data("professions/bogged"), "skills"), "piercing_barrage");
        JsonObject effect = arr(skill, "effects").get(0).getAsJsonObject();
        JsonObject haste = data("statuses/bogged_ambush_as_v20");
        assertEquals(.30, num(haste, "strength", 0), EPSILON);
        assertEquals(80, integer(haste, "duration", 0));
        long start = 3_000_000_000L;
        Canopy field = new Canopy(Vec3.ZERO, effect, 3, 100, DataJson.ranked(effect, 3, 0, 100), start);
        assertEquals(220, field.burstDmg, EPSILON);
        assertEquals(52, field.tickDmg, EPSILON);
        assertEquals(start + ticks(17), field.bloomAt);
        assertEquals(start + ticks(90), field.until);
        int paid = 0;
        for (long now = start; now < field.until; now++) {
            if (!field.claimPulse(now)) continue;
            assertEquals(start + ticks(12 + 16 * paid), now);
            paid++;
            assertFalse(field.claimPulse(now));
        }
        assertEquals(5, paid);
        assertFalse(field.claimPulse(field.until));
        assertFalse(field.claimPulse(field.until + ticks(20)));
    }

    @Test public void bothGroundFieldsUseTheFullLifetimeAfterWarning() throws IOException {
        JsonObject skill = obj(obj(data("professions/stray"), "skills"), "icicle_hail");
        JsonObject area = obj(skill, "area");
        assertEquals("repeat", str(area, "hit", ""));
        assertEquals(20, integer(area, "every", 0));
        assertEquals(70, integer(area, "duration", 0) - integer(area, "delay", 0));
        for (var effect : arr(skill, "effects")) assertFalse(bool(effect.getAsJsonObject(), "firstPulse", false));
        // Bogged Q plants mushrooms on ground (2 charges), W fires an 11m piercing spore-breaker dart!
        JsonObject bogQ = obj(obj(data("professions/bogged"), "skills"), "bog_ambush");
        JsonObject bogW = obj(obj(data("professions/bogged"), "skills"), "mire_flask");
        assertEquals("ground", str(obj(bogQ, "area"), "anchor", ""));
        assertEquals(2, integer(obj(bogQ, "charges"), "max", 0));
        assertEquals("line", str(obj(bogW, "area"), "shape", ""));
        assertEquals(11.0, num(obj(bogW, "area"), "length", 0), EPSILON);
    }

    @Test public void lanceRefundIsPerCastNotPerVictim() {
        Lance first = new Lance(100, true);
        Lance second = new Lance(200, false);
        assertFalse(first.claimRefund(2));
        assertTrue(first.claimRefund(3));
        assertFalse(first.claimRefund(3));
        assertTrue(second.claimRefund(3));
        assertTrue(first.boosted);
        assertFalse(second.boosted);
    }

    @Test public void overchargedLanceAddsMissingHealthAndSeparatelyCapsBothMonsterBonuses() {
        assertEquals(120, burstDamage(3, 1000, 500, false, 18, true), EPSILON);
        assertEquals(160, burstDamage(3, 1000, 500, true, 1, true), EPSILON);
        assertEquals(185, burstDamage(3, 1000, 500, true, 18, true), EPSILON);
        assertEquals(185, burstDamage(3, 1000, 500, true, 25, true), EPSILON);
        assertEquals(230, burstDamage(3, 10000, 0, true, 18, false), EPSILON);
        assertEquals(490, burstDamage(3, 10000, 5000, true, 18, false), EPSILON);
    }

    @Test public void poisonExpiresAfterThreeFullPulses() {
        Dose dose = new Dose(37);
        assertEquals(37 + ticks(60), dose.until);
        int paid = 0;
        for (long i = 37; i <= dose.until; i++) {
            if (dose.ready(i)) paid++;
        }
        assertEquals(3, paid);
        assertEquals(105, paid * poisonDamage(5, 18), EPSILON);
        assertFalse(dose.ready(dose.until + ticks(20)));
    }

    @Test public void refreshingPoisonPreservesEachCastersTickPhase() {
        Dose first = new Dose(0);
        Dose second = new Dose(ticks(10));
        first.refresh(ticks(15));
        assertEquals(ticks(75), first.until);
        assertFalse(first.ready(ticks(20) - 2));
        assertTrue(first.ready(ticks(20) - 1));
        first.refresh(ticks(20) - 1);
        assertFalse(first.ready(ticks(20) - 1));
        assertFalse(second.ready(ticks(20) - 1));
        assertTrue(second.ready(ticks(30) - 1));
        assertTrue(first.ready(ticks(40) - 1));
    }

    @Test public void poisonClampsStacksAndLevelWithoutChangingPulseCount() {
        assertEquals(0, poisonDamage(-1, 1), EPSILON);
        assertEquals(1.9, poisonDamage(1, 1), EPSILON);
        assertEquals(9.5, poisonDamage(5, 1), EPSILON);
        assertEquals(17, poisonDamage(5, 6), EPSILON);
        assertEquals(35, poisonDamage(5, 18), EPSILON);
        assertEquals(35, poisonDamage(7, 25), EPSILON);
    }

    @Test public void onlyBasicsAndThePhysicalDartApplyOnHitPoison() {
        assertTrue(appliesOnHit(true, "physical", ""));
        assertTrue(appliesOnHit(false, "physical", "mire_flask"));
        assertFalse(appliesOnHit(false, "magic", "mire_flask"));
        assertFalse(appliesOnHit(false, "magic_periodic", "piercing_barrage"));
        assertFalse(appliesOnHit(false, "true_periodic", "bogged_venom_v20"));
    }

    @Test public void blastDiminishingReturnsStartOnFirstLandedHitAndResetAfterOneSecond() {
        long start = 3_000_000_000L;
        BlastWindow first = new BlastWindow(), other = new BlastWindow();
        assertFalse(first.land(start - 1, scale -> false));
        assertTrue(first.land(start, scale -> scale == 1));
        assertFalse(first.land(start, scale -> false));
        assertTrue(first.land(start, scale -> scale == .35));
        assertTrue(first.land(start + ticks(4), scale -> scale == .15));
        assertFalse(first.land(start + ticks(20) - 1, scale -> {
            fail("A fourth overlapping blast must not enter the damage path");
            return true;
        }));
        assertTrue(other.land(start + ticks(20) - 1, scale -> scale == 1));
        assertTrue(first.land(start + ticks(20), scale -> scale == 1));
        assertTrue(other.land(start + ticks(20), scale -> scale == .35));
    }

    @Test public void fiveDoseFinisherScalesEachDamageTypeOncePerStack() {
        assertEquals(77, expungePhysical(34, 1, 100), EPSILON);
        assertEquals(249, expungePhysical(34, 5, 100), EPSILON);
        assertEquals(40, expungeMagic(1, 200), EPSILON);
        assertEquals(200, expungeMagic(5, 200), EPSILON);
    }

    @Test public void barrageDropsTenPercentPerTargetDownToSixty() {
        double[] expected = {1, .9, .8, .7, .6, .6, .6};
        for (int i = 0; i < expected.length; i++) assertEquals(expected[i], dartScale(i), EPSILON);
    }

    @Test public void hailSustainsEveryWaveWhileFlaskOnlyBurstsOnLanding() {
        JsonObject area = new JsonObject();
        area.addProperty("delay", 7);
        long born = 31;
        long landing = born + ticks(7);
        JsonObject effect = new JsonObject();
        effect.addProperty("type", "damage");
        assertFalse(skipPulse("icicle_hail", effect, landing, born, area));
        assertFalse(skipPulse("icicle_hail", effect, landing + ticks(20), born, area));
        assertFalse(skipPulse("mire_flask", effect, landing, born, area));
        assertTrue(skipPulse("mire_flask", effect, landing + ticks(20), born, area));
        assertFalse(skipPulse("other", effect, landing + ticks(20), born, area));
        effect.addProperty("type", "buff");
        effect.addProperty("key", "grievous");
        assertFalse(skipPulse("icicle_hail", effect, landing + ticks(20), born, area));
        assertFalse(skipPulse("mire_flask", effect, landing, born, area));
        assertTrue(skipPulse("mire_flask", effect, landing + ticks(20), born, area));
        effect.addProperty("key", "slow");
        assertFalse(skipPulse("icicle_hail", effect, landing + ticks(20), born, area));
        assertFalse(skipPulse("mire_flask", effect, landing + ticks(20), born, area));
    }
}
