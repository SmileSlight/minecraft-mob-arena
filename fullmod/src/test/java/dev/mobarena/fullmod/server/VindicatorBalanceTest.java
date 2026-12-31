package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.DataJson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class VindicatorBalanceTest {
    private static JsonObject data(String path) throws IOException {
        try (var stream = VindicatorBalanceTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void onlyDirectAttacksAndTheOuterBladeAddBleed() throws IOException {
        var q = obj(obj(data("professions/vindicator"), "skills"), "q");
        assertFalse(VindicatorRules.appliesBleed(false, null, q, 9)); // damagePulse
        assertFalse(VindicatorRules.appliesBleed(false, "summoner", q, 9));
        assertFalse(VindicatorRules.appliesBleed(false, "e", q, 9));
        assertTrue(VindicatorRules.appliesBleed(true, null, q, 0));
        assertTrue(VindicatorRules.appliesBleed(false, "w", q, 0));
        assertTrue(VindicatorRules.appliesBleed(false, "r", q, 0));
        assertFalse(VindicatorRules.appliesBleed(false, "q", q, Math.nextDown(2.2 * 2.2)));
        assertTrue(VindicatorRules.appliesBleed(false, "q", q, 2.2 * 2.2));
    }

    @Test public void innerAndOuterDamageAreExclusiveWithOneMissingHealthReward() throws IOException {
        var q = obj(obj(data("professions/vindicator"), "skills"), "q");
        var rows = arr(q, "effects");
        assertEquals(3, rows.size());
        var inner = rows.get(0).getAsJsonObject();
        var outer = rows.get(1).getAsJsonObject();
        var heal = rows.get(2).getAsJsonObject();
        var inverse = obj(inner, "condition");
        assertEquals("not", str(inverse, "type", ""));
        assertEquals(1, arr(inverse, "children").size());
        assertEquals(obj(outer, "condition"), arr(inverse, "children").get(0));
        assertEquals(164.3, DataJson.ranked(outer, 1, 66, 0), 1e-6);
        assertEquals(381.055, DataJson.ranked(outer, 5, 139.1, 0), 1e-6);
        for (int rank = 1; rank <= 5; rank++)
            assertEquals(DataJson.ranked(outer, rank, 127, 0) * .35, DataJson.ranked(inner, rank, 127, 0), 1e-6);
        assertEquals(obj(outer, "condition"), obj(heal, "condition"));
        assertTrue(bool(heal, "requireHit", false));
        assertTrue(bool(heal, "oncePerCast", false));
        assertEquals(0, DataJson.ranked(heal, 5, 250, 250), 0);
        assertEquals(.10, num(obj(heal, "scaling"), "ownerMissingHealth", 0), 0);
    }

    @Test public void aSingleUnrefreshedBleedEndsAfterFivePulses() throws IOException {
        var bleed = data("statuses/vindicator_bleed_v23");
        int duration = integer(bleed, "duration", 0);
        var pulse = new StatusPulse(0, integer(bleed, "interval", 0));
        int hits = 0;
        for (int tick = 0; tick <= duration + 100; tick++) if (pulse.claim(tick, duration)) hits++;
        assertEquals(5, hits);
        assertEquals(20, hits * num(bleed, "strength", 0), 1e-6);
        double high = hits * (num(bleed, "strength", 0) + 17 * num(bleed, "perLevel", 0));
        assertEquals(54, high, 1e-6);
        assertEquals(VindicatorRules.MAX_BLEED, integer(bleed, "maxStacks", 0));
        assertEquals(270, high * VindicatorRules.MAX_BLEED, 1e-6);
    }

    @Test public void guillotineUsesBonusAttackDamageAndCapsAtFiveStacks() throws IOException {
        var skill = obj(obj(data("professions/vindicator"), "skills"), "r");
        var effect = arr(skill, "effects").get(0).getAsJsonObject();
        assertEquals(16, VindicatorRules.furyAttackDamage(1));
        assertEquals(67, VindicatorRules.furyAttackDamage(18));
        assertEquals(100, VindicatorRules.guillotineDamage(effect, 1, 0, 0), 1e-6);
        assertEquals(165 * 1.15, VindicatorRules.guillotineDamage(effect, 2, 0, 1), 1e-6);
        assertEquals(472.85, VindicatorRules.guillotineDamage(effect, 3, 67, 5), 1e-6);
        assertEquals(472.85, VindicatorRules.guillotineDamage(effect, 3, 67, 10), 1e-6);
    }
}
