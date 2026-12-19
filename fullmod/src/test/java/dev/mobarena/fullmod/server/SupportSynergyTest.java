package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillValues;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public final class SupportSynergyTest {
    private static JsonObject skill(String hero, String skill) throws IOException {
        try (var in = SupportSynergyTest.class.getResourceAsStream("/data/mobarena/mobarena/professions/" + hero + ".json")) {
            assertNotNull(in);
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return obj(obj(root, "skills"), skill);
        }
    }

    private static JsonObject effect(JsonObject skill, String type, String target) {
        return arr(skill, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", "")) && target.equals(str(e, "target", "")))
                .findFirst().orElseThrow();
    }

    private static void oneOnHit(JsonObject skill, JsonObject reward) {
        assertTrue(arr(skill, "effects").asList().indexOf(effect(skill, "damage", "enemy"))
                < arr(skill, "effects").asList().indexOf(reward));
        assertTrue(bool(reward, "oncePerCast", false));
        assertFalse(ArenaSkills.EffectTarget.eligible(reward, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, true, true));
        assertTrue(ArenaSkills.EffectTarget.eligible(reward, false, true));
        UUID owner = new UUID(0, 1);
        assertEquals(owner, ArenaSkills.EffectTarget.once(reward, 1, owner, owner).target());
    }

    private static double at200(JsonObject effect) {
        return SkillValues.baseMagnitude(new JsonObject(), "", "", effect, 5) + 200 * num(effect, "apRatio", 0);
    }

    @Test public void flowerHealsTheCasterOnlyThroughAConfirmedDustHit() throws IOException {
        var dust = skill("bee", "dust");
        var heal = effect(dust, "heal", "self");
        oneOnHit(dust, heal);
        assertEquals("own_area", str(obj(heal, "condition"), "type", ""));
        assertEquals("flower", str(obj(heal, "condition"), "key", ""));
        assertEquals(80, at200(heal), .001);
        var field = skill("bee", "flower");
        var area = obj(field, "area");
        int pulses = integer(area, "duration", 0) / integer(area, "every", 1);
        assertEquals(240, pulses * at200(effect(field, "heal", "ally")), .001);
    }

    @Test public void wingbeatDeliversTheFlowerHealWithTheLandingShield() throws IOException {
        var hop = skill("bee", "wingbeat");
        var travel = obj(hop, "travel");
        var area = obj(hop, "area");
        assertEquals(5, num(travel, "distance", 0), .001);
        assertEquals(5, num(area, "range", 0), .001);
        assertEquals(6, integer(travel, "ticks", 0));
        assertEquals(6, integer(area, "delay", 0));
        var shield = effect(hop, "shield", "self");
        assertEquals(184, at200(shield), .001);
        assertEquals(92, at200(shield) * num(shield, "soloShieldScale", 0), .001);
        var heal = effect(hop, "heal", "self");
        assertEquals("own_area", str(obj(heal, "condition"), "type", ""));
        assertEquals("flower", str(obj(heal, "condition"), "key", ""));
        assertEquals(108, at200(heal), .001);
    }

    @Test public void repairNeedsContactButPoppyProvidesMovementAgainstMelee() throws IOException {
        var repair = skill("iron_golem", "repair");
        oneOnHit(repair, effect(repair, "heal", "self"));
        var poppy = skill("iron_golem", "poppy");
        var speed = effect(poppy, "buff", "self");
        assertEquals("haste", str(speed, "key", ""));
        assertEquals(.26, at200(speed), .001);
        assertEquals(30, integer(speed, "duration", 0));
        assertEquals(.03, num(obj(effect(poppy, "shield", "ally"), "scaling"), "ownerMaxHealth", 0), .001);
        assertEquals(2, integer(effect(poppy, "shield", "self"), "stacks", 0));
    }

    @Test public void shoreSharesTheSurgeOrPoolGateOnlyForItsSingleBlackShield() throws IOException {
        var dash = skill("drowned", "riptide");
        var shore = skill("drowned", "shore");
        var shield = effect(shore, "shield", "self");
        assertEquals("black", str(shield, "shieldType", ""));
        assertEquals(1, integer(shield, "allyCount", 0));
        var condition = obj(shield, "condition");
        assertEquals(obj(effect(dash, "buff", "self"), "condition"), condition);
        assertEquals("any", str(condition, "type", ""));
        var checks = arr(condition, "children");
        assertEquals(2, checks.size());
        var buff = checks.get(0).getAsJsonObject();
        assertEquals("buff", str(buff, "type", ""));
        assertEquals("self", str(buff, "subject", ""));
        assertEquals("drowned_surge_v13", str(buff, "key", ""));
        var zone = checks.get(1).getAsJsonObject();
        assertEquals("own_area", str(zone, "type", ""));
        assertEquals(str(skill("drowned", "tines"), "linkedPassive", ""), str(zone, "key", ""));
        assertFalse(effect(shore, "cleanse", "self").has("condition"));
        assertFalse(effect(shore, "heal", "ally").has("condition"));
    }

    @Test public void insectsLoseSustainedDamageAndUpheavalRewardsPriorOwnerDrain() throws IOException {
        var insects = effect(skill("silverfish", "sidetrack"), "summon", "self");
        var options = obj(insects, "summon");
        double bites = integer(insects, "count", 0) * integer(insects, "duration", 0)
                / (double) integer(options, "intervalTicks", 1);
        assertEquals(10, bites, 0);
        assertEquals(360, bites * at200(insects), .001);
        var quake = skill("silverfish", "masonry");
        var refund = effect(quake, "resource", "self");
        oneOnHit(quake, refund);
        assertEquals(8, integer(refund, "amount", 0));
        var check = obj(refund, "condition");
        assertEquals("owned_buff", str(check, "type", ""));
        assertEquals("target", str(check, "subject", ""));
        assertEquals(str(options, "targetPriorityBuff", ""), str(check, "key", ""));
    }
}
