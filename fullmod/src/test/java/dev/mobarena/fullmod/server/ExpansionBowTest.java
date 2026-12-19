package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class ExpansionBowTest {
    private static JsonObject hero(String id) throws IOException {
        try (var stream = ExpansionBowTest.class.getResourceAsStream(
                "/data/mobarena/mobarena/professions/" + id + ".json")) {
            assertNotNull(id, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String key) {
        return arr(skill, "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> str(row, "type", "").equals(type) && str(row, "key", "").equals(key))
                .findFirst().orElseThrow();
    }

    private static void reward(JsonObject effect, String key) {
        assertEquals("self", str(effect, "target", ""));
        assertTrue(bool(effect, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(effect, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(effect, false, true));
        assertTrue(ArenaSkills.EffectTarget.impactMark(effect));
        assertEquals(key, str(obj(effect, "condition"), "key", ""));
    }

    @Test public void castFramesAndTelegraphsUseOneWindup() throws IOException {
        for (String id : List.of("bogged", "parched", "vindicator", "husk")) {
            var h = hero(id);
            var skills = obj(h, "skills");
            assertEquals(5, skills.size());
            var passive = obj(skills, "passive");
            assertEquals("attack", str(passive, "trigger", ""));
            assertTrue(bool(passive, "hostileTrigger", false));
            assertEquals(4, integer(passive, "maxRank", 0));
            double cost = 0;
            for (String name : List.of("q", "w", "e", "r")) {
                var skill = obj(skills, name);
                var frame = FrameProfile.of(skill);
                assertNotNull(id + "/" + name, frame);
                int delay = integer(obj(skill, "area"), "delay", 0);
                assertEquals(frame.windupMs(), 50 * (delay + SkillPresentation.castWindup(skill)));
                assertEquals(delay > 0 ? "area" : "cast", frame.windupSource());
                assertTrue(frame.animRecoveryMs() > frame.logicRecoveryMs());
                cost += num(skill, "cost", 0);
            }
            assertTrue(cost <= num(obj(h, "resource"), "max", 0));
            for (int rank = 1; rank <= 3; rank++)
                assertEquals(1 + rank * 5, SkillValues.requiredLevel(3, rank, obj(skills, "r")));
        }
    }

    @Test public void theTwoBowsHaveDifferentPenetrationAndExactReach() throws IOException {
        for (String id : List.of("bogged", "parched")) {
            var h = hero(id);
            var q = obj(obj(h, "skills"), "q");
            var area = obj(q, "area");
            boolean swamp = id.equals("bogged");
            var projectile = ProjectileRules.of(area, false);
            assertTrue(projectile.blockByWalls());
            assertEquals(swamp ? 2 : 0, projectile.penetration());
            assertTrue(projectile.stopsAfter(projectile.penetration()));
            for (int scale : new int[]{1, 3, 6}) {
                int ticks = ProjectileRules.flightTicks(integer(area, "duration", 0), scale);
                double flight = (ticks - 1) * num(area, "speed", 0) / scale;
                assertEquals(swamp ? 12 : 14, flight, 1e-6);
                assertEquals(flight + num(area, "radius", 0), MatchBotCombat.reach(q, 0), 1e-6);
            }
        }
    }

    @Test public void boggedNeedsOwnPoisonAndOnlyRootsOncePerPool() throws IOException {
        var h = hero("bogged");
        var s = obj(h, "skills");
        var poison = effect(obj(s, "passive"), "buff", "poison");
        double perStack = SkillValues.baseMagnitude(h, "bogged", "passive", poison, 4)
                + 200 * num(poison, "adRatio", 0);
        assertEquals(10, perStack, 1e-6);
        var layer = new ArenaStatuses.SourceStacks<>("archer", perStack, 4, "", 60);
        assertEquals(40, layer.poisonDamage(100, 0), 0);
        assertEquals(3, layer.poisonDamage(4, 0), 0);
        var root = effect(obj(s, "w"), "buff", "root");
        assertTrue(bool(root, "oncePerCast", false));
        assertFalse(bool(root, "onceAcrossTargets", false));
        var energy = effect(obj(s, "q"), "resource", "");
        reward(energy, "poison");
        for (var e : List.of(energy, root, effect(obj(s, "q"), "damage", "magic")))
            assertEquals("owned_buff", str(obj(e, "condition"), "type", ""));
    }

    @Test public void boggedExtendsItsOwnLiveDoseAndNeedsThreeTotalStacksForTheSecondBloom() throws IOException {
        var skills = obj(hero("bogged"), "skills");
        var refresh = effect(obj(skills, "q"), "buff", "poison");
        assertTrue(bool(refresh, "refreshOnly", false));
        assertTrue(bool(refresh, "requireHit", false));
        assertEquals("owned_buff", str(obj(refresh, "condition"), "type", ""));
        var dose = new ArenaStatuses.SourceStacks<>("owner", 7, 3, "", 60);
        int duration = integer(refresh, "duration", 0);
        assertEquals(80, duration);
        assertFalse(dose.refreshFrom("other", 20, duration));
        assertEquals(60, dose.until);
        assertTrue(dose.refreshFrom("owner", 20, duration));
        assertEquals(100, dose.until);
        assertEquals(21, dose.poisonDamage(100, 0), 0);
        assertFalse(dose.refreshFrom("owner", dose.until, duration));
        var bloom = arr(obj(skills, "r"), "effects").get(3).getAsJsonObject();
        assertEquals("damage", str(bloom, "type", ""));
        assertTrue(bool(bloom, "requireHit", false));
        assertEquals("all", str(obj(bloom, "condition"), "type", ""));
        var gates = arr(obj(bloom, "condition"), "children");
        assertEquals(obj(refresh, "condition"), gates.get(0));
        var total = gates.get(1).getAsJsonObject();
        assertEquals("buff", str(total, "type", ""));
        assertEquals("target", str(total, "subject", ""));
        assertEquals("poison", str(total, "key", ""));
        assertEquals(3, integer(total, "value", 0));
    }

    @Test public void parchedHasThreeWaysToSetUpTheDisarm() throws IOException {
        var s = obj(hero("parched"), "skills");
        assertEquals(2, integer(obj(s, "passive"), "attackEvery", 0));
        for (String name : List.of("passive", "w", "q"))
            assertTrue(integer(effect(obj(s, name), "buff", "weaken"), "duration", 0)
                    > integer(obj(obj(s, "r"), "area"), "delay", 0));
        var disarm = effect(obj(s, "r"), "buff", "disarm");
        assertEquals("weaken", str(obj(disarm, "condition"), "key", ""));
        assertEquals(16, integer(disarm, "duration", 0));
        var shot = obj(s, "q");
        var refund = effect(shot, "cooldown", "q");
        var slow = effect(shot, "buff", "slow");
        reward(refund, "weaken");
        assertEquals("owned_buff", str(obj(disarm, "condition"), "type", ""));
        assertEquals(obj(disarm, "condition"), obj(refund, "condition"));
        assertEquals(obj(disarm, "condition"), obj(slow, "condition"));
        var weaken = effect(shot, "buff", "weaken");
        var gate = obj(weaken, "condition");
        assertEquals("distance_at_least", str(gate, "type", ""));
        assertEquals(9, num(gate, "value", 0), 0);
        var order = arr(shot, "effects").asList();
        assertTrue(order.indexOf(refund) < order.indexOf(weaken));
        assertTrue(order.indexOf(slow) < order.indexOf(weaken));
    }

    @Test public void vindicatorChasesOnlyAfterArmorBreakAndCapsMonsterDamage() throws IOException {
        var s = obj(hero("vindicator"), "skills");
        var passive = obj(s, "passive");
        // The first axe must not proc its own chase bonus.
        assertEquals("haste", str(arr(passive, "effects").get(0).getAsJsonObject(), "key", ""));
        assertEquals("armor_break", str(obj(effect(passive, "buff", "haste"), "condition"), "key", ""));
        assertEquals("armor_break", str(arr(passive, "effects").get(1).getAsJsonObject(), "key", ""));
        reward(effect(obj(s, "q"), "cooldown", "q"), "armor_break");
        reward(effect(obj(s, "q"), "resource", ""), "armor_break");
        var damage = effect(obj(s, "r"), "damage", "physical");
        double missing = 2000 * num(obj(damage, "scaling"), "targetMissingHealth", 0);
        assertEquals(125, ArenaSkills.capMonsterScaling(damage, false, missing), 0);
        assertEquals(300, ArenaSkills.capMonsterScaling(damage, true, missing), 0);
    }

    @Test public void huskGatesSustainAndChecksWoundsBeforeRefreshingThem() throws IOException {
        var h = hero("husk");
        assertTrue(bool(obj(h, "weapon"), "unarmed", false));
        var s = obj(h, "skills");
        reward(effect(obj(s, "q"), "heal", ""), "grievous");
        var storm = obj(s, "r");
        var refund = effect(storm, "cooldown", "q");
        reward(refund, "grievous");
        assertTrue(arr(storm, "effects").asList().indexOf(refund)
                < arr(storm, "effects").asList().indexOf(effect(storm, "buff", "grievous")));
        assertEquals("follow", str(obj(storm, "area"), "anchor", ""));
    }

    @Test public void swampAndSandstormResolveExactlyFourPulsesInsideTheirVisibleBounds() throws IOException {
        for (var spell : List.of(obj(obj(hero("bogged"), "skills"), "w"), obj(obj(hero("husk"), "skills"), "r"))) {
            var area = obj(spell, "area");
            assertEquals("repeat", str(area, "hit", ""));
            int duration = integer(area, "duration", 0) - integer(area, "delay", 0);
            assertEquals(4 * integer(area, "every", -1), duration);
            double r = num(area, "radius", 0);
            Vec3 forward = new Vec3(0, 0, 1);
            assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(r), .65));
            assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, forward, forward.scale(r + .01), .65));
        }
    }
}
