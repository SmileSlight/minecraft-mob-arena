package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class PiglinPillagerReworkTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = PiglinPillagerReworkTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void payoutChargesOnlyReleasedBoltsAndPreservesChange() throws IOException {
        var skill = obj(obj(hero("piglin"), "skills"), "payout");
        double price = num(skill, "cost", 0);
        assertEquals(20, price, 0);
        for (int cents = 2000; cents <= 10000; cents += 25) {
            double opening = cents / 100.0;
            var volley = new PiglinPayout(opening, price, false);
            double balance = opening - price; // The first active frame already paid the skill cost.
            int count = (int) (opening / price);
            for (int shot = 1; shot <= count; shot++) {
                assertFalse(volley.finished());
                double debit = volley.release(balance, false);
                assertEquals(shot == 1 ? 0 : price, debit, 0);
                balance -= debit;
                // An interrupt at any of these points needs no refund.
                assertEquals(opening - price * shot, balance, 0);
            }
            assertTrue(volley.finished());
            assertTrue(volley.release(100, false) < 0); // Regeneration cannot extend the original volley.
        }
    }

    @Test public void payoutHonorsOtherSpendingAndFreeTraining() {
        var paid = new PiglinPayout(60, 20, false);
        assertEquals(0, paid.release(40, false), 0);
        assertEquals(20, paid.release(20, false), 0);
        assertTrue(paid.release(19.99, false) < 0);
        var free = new PiglinPayout(0, 20, true);
        for (int i = 0; i < 5; i++) assertEquals(0, free.release(0, true), 0);
        assertTrue(free.finished());
        assertTrue(free.release(0, true) < 0);
    }

    @Test public void payoutHasFiveDamagePulsesAndOneThirdBoltDisarm() throws IOException {
        var skill = obj(obj(hero("piglin"), "skills"), "payout");
        var area = obj(skill, "area");
        assertEquals("lock", str(area, "anchor", ""));
        assertTrue(bool(area, "lockedTargetOnly", false));
        assertEquals("area", str(obj(obj(skill, "presentation"), "frameProfile"), "windupSource", ""));
        assertEquals(0, integer(obj(skill, "presentation"), "castWindup", -1));
        int first = integer(area, "delay", -1), every = integer(area, "every", -1);
        assertEquals(5, first);
        assertEquals(3, every);
        assertEquals(5, 1 + (integer(area, "duration", -1) - first - 1) / every);
        var effects = arr(skill, "effects");
        assertEquals(4, effects.size());
        var damage = effects.get(0).getAsJsonObject();
        assertEquals("damage", str(damage, "type", ""));
        assertFalse(bool(damage, "oncePerCast", false));
        assertEquals(30, num(damage, "amount", 0), 0);
        assertEquals(15, num(damage, "perRank", 0), 0);
        assertEquals(.2, num(damage, "adRatio", 0), 0);
        var disarm = effects.get(1).getAsJsonObject();
        assertEquals("disarm", str(disarm, "key", ""));
        assertTrue(bool(disarm, "requireHit", false));
        assertTrue(bool(disarm, "oncePerCast", false));
        assertEquals(15, integer(disarm, "duration", 0));
        var window = arr(obj(disarm, "condition"), "children");
        assertEquals(first + 2 * every, integer(window.get(0).getAsJsonObject(), "value", 0));
        assertEquals(first + 2 * every + 1, integer(arr(window.get(1).getAsJsonObject(), "children")
                .get(0).getAsJsonObject(), "value", 0));
    }

    @Test public void scatterFinaleAndReloadUseTheSameMagazineAsTheServer() throws IOException {
        var hero = hero("pillager");
        var rules = obj(hero, "pillager");
        var data = obj(rules, "magazine");
        var magazine = new PillagerMagazine(new PillagerMagazine.Rules(integer(data, "capacity", 0),
                integer(data, "shotPeriodTicks", 0), integer(data, "reloadTicks", 0), integer(data, "idleRefillTicks", 0),
                num(data, "scatterRange", 0), num(data, "finaleRange", 0), num(data, "slideBoost", 0),
                num(data, "slideBoostPerRank", 0)), 0);
        assertEquals(7.5, magazine.currentRange(0), 0);
        assertEquals(magazine.currentRange(0), num(obj(hero, "stats"), "attack_range", 0), 0);
        var scatter = obj(rules, "scatter");
        assertEquals(.95, num(scatter, "firstHitRatio", 0), 0);
        assertEquals(1.35, num(scatter, "firstHitRatio", 0)
                + (integer(scatter, "pellets", 0) - 1) * num(scatter, "additionalHitRatio", 0), 1e-9);
        for (int shot = 0; shot < 3; shot++) assertEquals(7.5, magazine.release(shot * 15).range(), 0);
        assertEquals(8.5, magazine.release(45).range(), 0);
        assertFalse(magazine.canFire(45 + 37));
        assertTrue(magazine.canFire(45 + 38));
        assertEquals(.07, num(obj(rules, "finale"), "missingHealthRatio", 0), 0);
        assertEquals(.35, num(obj(rules, "finale"), "splashRatio", 0), 0);
        var skills = obj(hero, "skills");
        var impact = obj(obj(skills, "smokescreen"), "smokeImpact");
        assertEquals("physical", str(impact, "key", ""));
        assertEquals(.3, num(impact, "adRatio", 0), 0);
        assertEquals(0, num(impact, "apRatio", 0), 0);
        assertEquals(16, integer(obj(obj(skills, "curtain_salvo"), "area"), "length", 0));
    }
}
