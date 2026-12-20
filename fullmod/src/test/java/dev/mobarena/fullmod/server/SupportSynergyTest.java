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

    @Test public void dustGrantsHasteOnlyOnHitAndFlowerHealsAtTheLanding() throws IOException {
        var dust = skill("bee", "dust");
        var haste = effect(dust, "buff", "self");
        oneOnHit(dust, haste);
        assertEquals("haste", str(haste, "key", ""));
        assertEquals(.2, num(haste, "amount", 0), .001);
        assertEquals(4.5, num(haste, "allyRadius", 0), .001);
        assertEquals(3, integer(haste, "allyCount", 0));
        assertEquals(2, integer(obj(dust, "charges"), "max", 0));
        assertEquals(8, num(obj(dust, "charges"), "rechargeSeconds", 0), .001);
        assertEquals(210, at200(effect(dust, "damage", "enemy")), .001);
        assertEquals("duelist_focus_v18", str(effect(dust, "buff", "enemy"), "key", ""));
        var field = skill("bee", "flower");
        var area = obj(field, "area");
        int pulses = integer(area, "duration", 0) / integer(area, "every", 1);
        assertEquals(8, pulses);
        var heal = effect(field, "heal", "self");
        assertTrue(bool(heal, "useCenter", false));
        assertEquals(num(area, "radius", 0), num(heal, "allyRadius", -1), .001);
        assertEquals(4, integer(heal, "allyCount", 0));
        assertEquals(1120, pulses * at200(heal), .001);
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

    @Test public void repairNeedsHeroContactButPoppyProtectsTheWeakestAlly() throws IOException {
        var repair = skill("iron_golem", "repair");
        var heal = effect(repair, "heal", "self");
        oneOnHit(repair, heal);
        assertEquals("level_at_least", str(obj(heal, "condition"), "type", ""));
        assertEquals("target", str(obj(heal, "condition"), "subject", ""));
        assertEquals(1, integer(obj(heal, "condition"), "value", 0));
        var poppy = skill("iron_golem", "poppy");
        var speed = effect(poppy, "buff", "self");
        assertEquals("haste", str(speed, "key", ""));
        assertEquals(.22, at200(speed), .001);
        assertEquals(45, integer(speed, "duration", 0));
        assertEquals("lowest_health", str(speed, "allyOrder", ""));
        assertEquals(1, integer(speed, "allyCount", 0));
        var bond = effect(poppy, "bodyguard_bond", "self");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("bodyguard_bond"));
        assertEquals(6.5, num(bond, "radius", 0), .001);
        assertEquals(num(bond, "radius", 0), num(speed, "allyRadius", 0), .001);
        assertEquals(.38, num(bond, "redirectRatio", 0), .001);
        assertEquals(80, integer(bond, "duration", 0));
        assertEquals("iron_golem_bond_v19", str(bond, "statusKey", ""));
        assertEquals(325, at200(bond) + num(obj(bond, "scaling"), "ownerMaxHealth", 0) * 2000, .001);
    }

    @Test public void tideGatesTheDashButShoreCleansesAndProtectsOneAllyWithoutIt() throws IOException {
        var dash = skill("drowned", "riptide");
        var shore = skill("drowned", "shore");
        var shield = effect(shore, "shield", "self");
        assertEquals("black", str(shield, "shieldType", ""));
        assertEquals(1, integer(shield, "allyCount", 0));
        assertFalse(shield.has("condition"));
        var condition = obj(effect(dash, "buff", "self"), "condition");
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
        var rescue = arr(shore, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> "cleanse".equals(str(e, "type", "")) && e.has("allyRadius")).findFirst().orElseThrow();
        assertEquals("control", str(rescue, "key", ""));
        assertEquals("lowest_health", str(rescue, "allyOrder", ""));
        for (var key : new String[]{"allyRadius", "allyOrder", "allyCount"}) assertEquals(shield.get(key), rescue.get(key));
        assertEquals(365, at200(shield), .001);
        assertEquals(255.5, at200(shield) * num(shield, "soloShieldScale", 0), .001);
    }

    @Test public void twoTunnelChargesSpawnInsectsAndAnyDrainCanEnableTheLaunch() throws IOException {
        var sidetrack = skill("silverfish", "sidetrack");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("burrow_tunnel"));
        assertEquals(800, integer(effect(sidetrack, "burrow_tunnel", "self"), "duration", 0));
        assertEquals(2, integer(obj(sidetrack, "charges"), "max", 0));
        assertEquals(14.5, num(obj(sidetrack, "charges"), "rechargeSeconds", 0), .001);
        var insects = effect(sidetrack, "summon", "self");
        var options = obj(insects, "summon");
        assertEquals(2, integer(insects, "count", 0));
        assertEquals(120, integer(insects, "duration", 0));
        assertEquals(18, integer(options, "intervalTicks", 0));
        assertEquals(6, integer(options, "hitResourceDrain", 0));
        assertEquals("magic", str(options, "damageType", ""));
        assertEquals(62, at200(insects), .001);
        var quake = skill("silverfish", "masonry");
        var refund = effect(quake, "resource", "self");
        oneOnHit(quake, refund);
        assertEquals(16, integer(refund, "amount", 0));
        assertFalse(refund.has("condition"));
        var launch = effect(quake, "buff", "enemy");
        assertEquals("airborne", str(launch, "key", ""));
        assertEquals(14, integer(launch, "duration", 0));
        assertTrue(bool(launch, "requireHit", false));
        var check = obj(launch, "condition");
        assertEquals("buff", str(check, "type", ""));
        assertEquals("target", str(check, "subject", ""));
        assertEquals("silverfish_resource_drain_v8", str(check, "key", ""));
    }
}
