package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

public class FrontlinePlaystyleTest {
    private static JsonObject read(String path) throws IOException {
        try (var in = FrontlinePlaystyleTest.class.getResourceAsStream("/data/mobarena/mobarena/" + path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject spell(String hero, String id) throws IOException {
        return obj(obj(read("professions/" + hero), "skills"), id);
    }

    private static JsonObject effect(JsonObject spell, String type) {
        return arr(spell, "effects").asList().stream().map(e -> e.getAsJsonObject())
                .filter(e -> type.equals(str(e, "type", ""))).findFirst().orElseThrow();
    }

    // Visiting the caster before the enemy must neither grant nor suppress the reward.
    private static void onceOnContact(JsonObject rule) {
        assertFalse(ArenaSkills.EffectTarget.eligible(rule, true, false));
        assertTrue(ArenaSkills.EffectTarget.eligible(rule, false, true));
        UUID caster = new UUID(0, 1);
        assertEquals(ArenaSkills.EffectTarget.once(rule, 1, caster, new UUID(0, 2)),
                     ArenaSkills.EffectTarget.once(rule, 1, caster, new UUID(0, 3)));
    }

    @Test public void frontlineCatalogUsesTheSameRanksAndTelegraphsAsCombat() throws IOException {
        var root = read("catalog/default");
        for (String id : List.of("zombie", "mutant_zombie", "iron_golem", "ravager", "warden", "giant")) {
            var hero = read("professions/" + id);
            obj(root, "professions").add(id, hero);
            for (var entry : obj(hero, "skills").entrySet()) {
                var rule = entry.getValue().getAsJsonObject();
                int slot = integer(rule, "slot", 0);
                if (slot == 0) continue;
                int cap = slot == 4 ? 3 : 5;
                assertEquals(cap, SkillValues.learnedMaxRank(slot - 1, rule));
                assertTrue(SkillValues.cooldownSeconds(rule, cap) > 0);
                var frame = FrameProfile.of(rule);
                int warning = switch (frame.windupSource()) {
                    case "area" -> integer(obj(rule, "area"), "delay", 0);
                    case "channel" -> integer(obj(rule, "channel"), "durationTicks", 0);
                    default -> integer(obj(rule, "presentation"), "castWindup", 0);
                };
                assertEquals(id + "/" + entry.getKey(), warning, frame.windupTicks());
            }
        }
        CatalogValidator.validate(root);
    }

    @Test public void summonedZombiesListenForTheBiteMarkAndTheRush() throws IOException {
        var form = effect(spell("zombie", "carrion"), "summon");
        var pack = obj(form, "summon");
        assertTrue(bool(pack, "fireImmune", false));
        assertEquals(2, integer(form, "count", 0));
        String focus = str(pack, "targetPriorityBuff", "");
        assertEquals("armor_break", focus);
        assertTrue(arr(spell("zombie", "lunge"), "effects").asList().stream()
                .anyMatch(e -> focus.equals(str(e.getAsJsonObject(), "key", ""))));
        var rush = effect(spell("zombie", "ironhide"), "summon_buff");
        assertEquals("haste", str(rush, "key", ""));
        assertTrue(integer(rush, "duration", 0) >= 2 * integer(pack, "intervalTicks", 0));
    }

    @Test public void mutantTradesBothStacksOnFullContactAndCanChooseThreeDifferentLandings() throws IOException {
        var hammer = spell("mutant_zombie", "lunge");
        var heal = effect(hammer, "heal");
        var spend = effect(hammer, "remove_buff");
        onceOnContact(heal);
        onceOnContact(spend);
        var rows = arr(hammer, "effects").asList();
        assertTrue(rows.indexOf(heal) < rows.indexOf(spend));
        assertEquals(obj(heal, "condition"), obj(spend, "condition"));
        var gate = obj(heal, "condition");
        assertEquals("all", str(gate, "type", ""));
        var parts = arr(gate, "children");
        var charge = parts.get(0).getAsJsonObject();
        assertEquals("cast_strength_at_least", str(charge, "type", ""));
        assertEquals(num(obj(hammer, "charge"), "maxMultiplier", 0), num(charge, "value", -1), 1e-8);
        var stacks = parts.get(1).getAsJsonObject();
        assertEquals(str(spend, "key", ""), str(stacks, "key", "-"));
        assertEquals(2, integer(stacks, "value", 0));

        var rule = obj(obj(spell("mutant_zombie", "carrion"), "v9"), "jumpChain");
        var jump = new V9RoleBRuntime.JumpChain(new Vec3(1, 0, 0), rule, 0);
        int pause = EngineClock.legacyTicksToEngine(integer(rule, "landingPauseTicks", 0));
        int flight = EngineClock.legacyTicksToEngine(integer(rule, "jumpTicks", 0));
        int now = 0;
        for (int index = 1; index <= 3; index++) {
            Vec3 point = new Vec3(index, 0, 0);
            if (index > 1) {
                assertTrue(jump.queueClick(point, now));
                assertNull(jump.poll(Vec3.ZERO, now + pause - 1));
                now += pause;
            }
            assertEquals(point, jump.poll(Vec3.ZERO, now));
            now += flight;
            jump.landed(now);
        }
        assertTrue(jump.done());
        assertFalse(jump.queueClick(Vec3.ZERO, now));
    }

    @Test public void hitGatedConsumptionMustBeScopedToOneCastOnTheOwner() throws IOException {
        var root = read("catalog/default");
        var mutant = read("professions/mutant_zombie");
        obj(root, "professions").add("mutant_zombie", mutant);
        var spend = effect(obj(obj(mutant, "skills"), "lunge"), "remove_buff");
        CatalogValidator.validate(root);
        spend.remove("onceAcrossTargets");
        spend.addProperty("oncePerCast", false);
        var repeated = assertThrows(IllegalArgumentException.class, () -> CatalogValidator.validate(root));
        assertTrue(repeated.getMessage().contains("requireHit"));
        spend.addProperty("oncePerCast", true);
        spend.addProperty("target", "enemy");
        var hostile = assertThrows(IllegalArgumentException.class, () -> CatalogValidator.validate(root));
        assertTrue(hostile.getMessage().contains("requireHit"));
    }

    @Test public void golemSharesOneShieldBeforeRepairingItsCracks() throws IOException {
        var smash = spell("iron_golem", "repair");
        var shield = effect(smash, "shield");
        onceOnContact(shield);
        var effects = arr(smash, "effects").asList();
        assertTrue(effects.indexOf(shield) < effects.indexOf(effect(smash, "heal")));
        assertEquals("lowest_health", str(shield, "allyOrder", ""));
        assertEquals(1, integer(shield, "allyCount", 0));
        var low = obj(shield, "condition");
        assertEquals("health_below", str(low, "type", ""));
        assertEquals("self", str(low, "subject", ""));
        assertEquals(.6, num(low, "value", 0), 1e-8);
    }

    @Test public void roarChoosesOneControlByDistanceOrContactWithCover() throws IOException {
        var effects = arr(spell("ravager", "poppy"), "effects");
        var fear = effects.get(1).getAsJsonObject();
        var slow = effects.get(2).getAsJsonObject();
        assertEquals("fear", str(fear, "key", ""));
        assertEquals("slow", str(slow, "key", ""));
        var gate = obj(fear, "condition");
        var inverse = obj(slow, "condition");
        assertEquals("not", str(inverse, "type", ""));
        assertEquals(gate, arr(inverse, "children").get(0));
        assertEquals("any", str(gate, "type", ""));
        var parts = arr(gate, "children");
        assertEquals("distance_at_most", str(parts.get(0).getAsJsonObject(), "type", ""));
        var wall = parts.get(1).getAsJsonObject();
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals("target", str(wall, "subject", ""));
    }

    @Test public void wardenUsesThePreHitEchoCountForBothRewards() throws IOException {
        var tap = spell("warden", "tap");
        var effects = arr(tap, "effects").asList();
        assertEquals("sculk_echo", str(effects.getLast().getAsJsonObject(), "key", ""));
        for (String kind : List.of("shield", "resource")) {
            var reward = effect(tap, kind);
            onceOnContact(reward);
            assertTrue(ArenaSkills.EffectTarget.impactMark(reward));
            assertEquals(2, integer(obj(reward, "condition"), "value", 0));
        }
        double cost = 0;
        for (String id : List.of("tap", "listen", "pursue", "sonic"))
            cost += num(spell("warden", id), "cost", 0);
        double pool = num(obj(read("professions/warden"), "resource"), "max", 0);
        double refund = num(effect(tap, "resource"), "amount", 0);
        assertTrue(cost > pool && cost - refund <= pool && refund < num(tap, "cost", 0));
    }

    @Test public void giantsFootprintStopsLateEntrantsOnceAndRewardsFightingInside() throws IOException {
        var field = obj(spell("giant", "e"), "area");
        assertEquals("ground", str(field, "anchor", ""));
        assertEquals("once", str(field, "hit", ""));
        assertEquals(40, integer(field, "duration", 0) - integer(field, "delay", 0));
        var debuff = effect(spell("giant", "q"), "buff");
        var gate = obj(debuff, "condition");
        assertEquals("attack_slow", str(debuff, "key", ""));
        assertEquals("own_area", str(gate, "type", ""));
        assertEquals("e", str(gate, "key", ""));
        var fwd = new Vec3(0, 0, 1);
        double radius = num(field, "radius", 0);
        assertTrue(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, fwd, fwd.scale(radius), .8));
        assertFalse(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, fwd, fwd.scale(radius + .01), .8));
    }
}
