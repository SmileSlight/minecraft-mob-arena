package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.match.HeroRoles;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

/** Baseline stats without items, runes or temporary bonuses. */
public class HeroBalanceEnvelopeTest {
    private record Band(double min, double max) {
        void check(String key, double value) {
            assertTrue(key + " = " + value + " outside " + this, value >= min && value <= max);
        }
    }
    private record Role(Band hp, Band hp18, Band ad, Band ad18, Band speed, Band speed18) {}
    private static final Map<String, Role> ROLES = Map.of(
            "射手", new Role(new Band(610,690), new Band(1150,1320), new Band(55,64), new Band(115,130), new Band(.78,.89), new Band(1.15,1.31)),
            "刺客", new Role(new Band(650,715), new Band(1300,1440), new Band(55,66), new Band(110,130), new Band(.76,.86), new Band(1.15,1.29)),
            "战士", new Role(new Band(700,820), new Band(1480,1700), new Band(60,70), new Band(123,140), new Band(.67,.78), new Band(.96,1.10)),
            "坦克", new Role(new Band(775,900), new Band(1610,1880), new Band(54,67), new Band(100,123), new Band(.58,.70), new Band(.80,.96)),
            "法师", new Role(new Band(630,770), new Band(1250,1510), new Band(46,60), new Band(84,110), new Band(.65,.78), new Band(.89,1.05)),
            "辅助", new Role(new Band(640,765), new Band(1300,1510), new Band(45,58), new Band(85,109), new Band(.61,.77), new Band(.85,1.06)));

    @Test public void panelAndServerShareTheSameWeaponAndGrowth() throws IOException {
        var catalog = ArenaCatalog.snapshot();
        assertEquals(52, catalog.heroIds().size());
        for (String id : catalog.heroIds()) {
            try (var stream = getClass().getResourceAsStream("/data/mobarena/mobarena/professions/" + id + ".json")) {
                assertNotNull(id, stream);
                var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
                for (String key : Set.of("weapon", "stats", "growth", "combatRadii"))
                    assertEquals(id + "/" + key, data.get(key), catalog.hero(id).get(key));
            }
            Role role = ROLES.get(HeroRoles.profession(id));
            assertNotNull(id, role);
            checkLevels(catalog, id, "health", role.hp, role.hp18);
            checkLevels(catalog, id, "attack_damage", role.ad, role.ad18);
            if (!id.equals("pillager")) checkLevels(catalog, id, "attack_speed", role.speed, role.speed18);
        }
    }

    private static void checkLevels(ArenaCatalog.Snapshot catalog, String id, String stat, Band first, Band last) {
        String key = id + "/" + stat;
        double base = catalog.stat(id, stat, 1);
        double step = num(obj(catalog.hero(id), "growth"), stat, 0);
        first.check(key, base);
        last.check(key, catalog.stat(id, stat, 18));
        assertTrue(key, step > 0);
        for (int level = 1; level <= 18; level++)
            assertEquals(key + "@" + level, base + (level - 1) * step, catalog.stat(id, stat, level), 1e-8);
    }

    @Test public void rangeIsMeasuredEdgeToEdgeAndOnlyTheSniperExceedsEightAndAHalf() {
        var catalog = ArenaCatalog.snapshot();
        Set<String> longRange = new HashSet<>();
        int ranged = 0;
        for (String id : catalog.heroIds()) {
            JsonObject weapon = obj(catalog.hero(id), "weapon");
            double range = catalog.stat(id, "attack_range", 1);
            assertEquals(id, range, catalog.stat(id, "attack_range", 18), 0);
            if (weapon.has("range")) assertEquals(id, range, num(weapon, "range", -1), 0);
            if ("ranged".equals(str(weapon, "mode", ""))) {
                ranged++;
                assertTrue(id, num(weapon, "projectileSpeed", 0) > 0);
                if (range > 8.5) longRange.add(id);
                if (id.equals("parched")) assertEquals(id, 8.8, range, 0);
                else new Band(6.3, 8.25).check(id, range);
            } else {
                assertEquals(id, "melee", str(weapon, "mode", ""));
                new Band(1.9, 3.15).check(id, range);
            }
            double hit = num(obj(catalog.hero(id), "combatRadii"), "hit", 0);
            new Band(.55, .80).check(id, hit);
            double travel = range + hit;
            for (double target : new double[]{.55, .65, .80}) {
                double center = travel + target;
                assertEquals(id, 1, PlanarGeometry.segmentContact(0, 0, travel, 0, center, 0, target), 1e-8);
                assertFalse(id, Double.isFinite(PlanarGeometry.segmentContact(0, 0, travel, 0, center + .01, 0, target)));
            }
        }
        assertEquals(20, ranged);
        assertEquals(Set.of("parched"), longRange);
    }

    @Test public void magazineUsesItsOwnClockAndExtendsOnlyTheFinalShot() {
        var catalog = ArenaCatalog.snapshot();
        var m = obj(obj(catalog.hero("pillager"), "pillager"), "magazine");
        var gun = new PillagerMagazine(new PillagerMagazine.Rules(integer(m, "capacity", 0),
                integer(m, "shotPeriodTicks", 0), integer(m, "reloadTicks", 0), integer(m, "idleRefillTicks", 0),
                num(m, "scatterRange", 0), num(m, "finaleRange", 0), num(m, "slideBoost", 0),
                num(m, "slideBoostPerRank", 0)), 0);
        assertEquals(15, gun.shotPeriodTicks());
        for (int level = 1; level <= 18; level++) {
            assertEquals(20.0 / gun.shotPeriodTicks(), catalog.stat("pillager", "attack_speed", level), .0001);
            assertEquals(gun.currentRange(0), catalog.stat("pillager", "attack_range", level), 0);
        }
        for (int i = 0; i < 4; i++)
            assertEquals(i == 3 ? 8 : 6.5, gun.release(i * gun.shotPeriodTicks()).range(), 0);
    }

    @Test public void allFourLearnableSkillsUseTheCurrentRankGates() {
        var catalog = ArenaCatalog.snapshot();
        for (String id : catalog.heroIds()) {
            Set<Integer> slots = new HashSet<>();
            for (String key : catalog.skillIds(id)) {
                var skill = catalog.skill(id, key);
                if (!"cast".equals(str(skill, "trigger", ""))) continue;
                int slot = integer(skill, "slot", 0) - 1;
                assertTrue(id + "/" + key, slots.add(slot));
                int[] gates = slot == 3 ? new int[]{6, 11, 16} : new int[]{1, 3, 5, 7, 9};
                assertEquals(id, gates.length, SkillValues.learnedMaxRank(slot, skill));
                for (int i = 0; i < gates.length; i++)
                    assertEquals(id + "/" + key, gates[i], SkillValues.requiredLevel(slot, i + 1, skill));
                assertEquals(id, Integer.MAX_VALUE, SkillValues.requiredLevel(slot, gates.length + 1, skill));
            }
            assertEquals(id, Set.of(0, 1, 2, 3), slots);
        }
    }
}
