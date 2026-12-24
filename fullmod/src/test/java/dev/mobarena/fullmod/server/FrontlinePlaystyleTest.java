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
        assertEquals("self", str(rule, "target", ""));
        assertTrue(bool(rule, "oncePerCast", false));
        // applyScoped resolves self to the owner even during another unit's contact.
        assertEquals(new ArenaSkills.EffectTarget(1, caster), ArenaSkills.EffectTarget.once(rule, 1, caster, caster));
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

    @Test public void summonedZombiesFollowInfectedBiteAndCanBeDevoured() throws IOException {
        assertEquals("zombie_flesh_abomination", str(effect(spell("zombie", "carrion"), "zombie_flesh_abomination"), "type", ""));
        var lunge = spell("zombie", "lunge");
        var bite = effect(lunge, "corpse_infect");
        var armorBreak = effect(lunge, "buff");
        var rows = arr(lunge, "effects").asList();
        assertTrue(rows.stream().noneMatch(e -> "damage".equals(str(e.getAsJsonObject(), "type", ""))));
        assertTrue(rows.indexOf(bite) < rows.indexOf(armorBreak));
        assertTrue(bool(armorBreak, "requireHit", false));
        assertEquals("armor_break", str(armorBreak, "key", ""));
        assertEquals(70, integer(armorBreak, "duration", 0));
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("corpse_infect"));
        assertEquals("zombie_grave_raise", str(effect(lunge, "zombie_grave_raise"), "type", ""));
        var devour = effect(spell("zombie", "ironhide"), "consume_summon_blast");
        assertEquals("devour", str(devour, "mode", ""));
    }

    @Test public void mutantTradesBothStacksOnChargedContactAndCanChooseThreeDifferentLandings() throws IOException {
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
        assertEquals("cast_time_at_least", str(charge, "type", ""));
        assertEquals(11, integer(charge, "value", -1));
        assertEquals(obj(effect(hammer, "buff"), "condition"), charge);
        assertEquals(.08, num(obj(heal, "scaling"), "ownerMissingHealth", 0), 0);
        assertTrue(bool(spend, "onceAcrossTargets", false));
        var stacks = parts.get(1).getAsJsonObject();
        assertEquals(str(spend, "key", ""), str(stacks, "key", "-"));
        assertEquals(2, integer(stacks, "value", 0));

        assertEquals("mutant_unstoppable_rush", str(effect(spell("mutant_zombie", "carrion"), "mutant_unstoppable_rush"), "type", ""));
        assertEquals("mutant_live_throw", str(effect(spell("mutant_zombie", "rend"), "mutant_live_throw"), "type", ""));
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

    @Test public void golemBondsOneTeammateButRepairsItselfOnlyOnHeroContact() throws IOException {
        var poppy = spell("iron_golem", "poppy");
        var dome = effect(poppy, "golem_anti_dash_dome");
        assertEquals(4.2, num(dome, "radius", 0), 0);
        var bond = effect(poppy, "bodyguard_bond");
        assertTrue(V19SignatureMechanics.EFFECT_TYPES.contains("bodyguard_bond"));
        assertEquals(8.0, num(bond, "radius", 0), 0);
        var smash = spell("iron_golem", "repair");
        var heal = effect(smash, "heal");
        onceOnContact(heal);
        assertEquals(.06, num(obj(heal, "scaling"), "ownerMissingHealth", 0), 0);
        assertEquals("level_at_least", str(obj(heal, "condition"), "type", ""));
        assertEquals("target", str(obj(heal, "condition"), "subject", ""));
        assertEquals(1, integer(obj(heal, "condition"), "value", 0));
    }

    @Test public void roarWeakensOnContactAndFearsAtTheWall() throws IOException {
        var effects = arr(spell("ravager", "poppy"), "effects");
        var weaken = effects.get(1).getAsJsonObject();
        var fear = effects.get(2).getAsJsonObject();
        assertEquals("weaken", str(weaken, "key", ""));
        assertEquals("fear", str(fear, "key", ""));
        assertEquals(.18, num(weaken, "amount", 0), 0);
        assertEquals(36, integer(weaken, "duration", 0));
        assertEquals(14, integer(fear, "duration", 0));
        assertTrue(bool(weaken, "requireHit", false));
        assertTrue(bool(fear, "requireHit", false));
        var wall = obj(fear, "condition");
        assertEquals("solid_wall_nearby", str(wall, "type", ""));
        assertEquals("target", str(wall, "subject", ""));
        assertEquals(.85, num(wall, "value", 0), 0);
    }

    @Test public void wardenChecksPreHitEchoesForShieldAndSilenceButRefundsOnAnyHit() throws IOException {
        var tap = spell("warden", "tap");
        var effects = arr(tap, "effects").asList();
        assertEquals("sculk_echo", str(effects.getLast().getAsJsonObject(), "key", ""));
        var shield = effect(tap, "shield");
        onceOnContact(shield);
        assertTrue(ArenaSkills.EffectTarget.impactMark(shield));
        assertEquals(2, integer(obj(shield, "condition"), "value", 0));
        var silence = effect(tap, "buff");
        assertEquals("silence", str(silence, "key", ""));
        assertEquals(20, integer(silence, "duration", -1));
        assertEquals(obj(shield, "condition"), obj(silence, "condition"));
        var energy = effect(tap, "resource");
        onceOnContact(energy);
        assertFalse(ArenaSkills.EffectTarget.impactMark(energy));
        assertFalse(energy.has("condition"));
        assertEquals("none", str(obj(read("professions/warden"), "resource"), "type", ""));
        assertEquals(0, num(spell("warden", "tap"), "cost", 0), 0);
    }

    @Test public void giantsFootprintStopsLateEntrantsOnceAndAttackSlowWorksIndependently() throws IOException {
        var field = obj(spell("giant", "e"), "area");
        assertEquals("ground", str(field, "anchor", ""));
        assertEquals("once", str(field, "hit", ""));
        assertEquals(40, integer(field, "duration", 0) - integer(field, "delay", 0));
        assertEquals("giant_rock_ridge", str(effect(spell("giant", "q"), "giant_rock_ridge"), "type", ""));
        assertEquals("giant_rock_door", str(effect(spell("giant", "w"), "giant_rock_door"), "type", ""));
        assertEquals("giant_titan_clap", str(effect(spell("giant", "e"), "giant_titan_clap"), "type", ""));
        var fwd = new Vec3(0, 0, 1);
        double radius = num(field, "radius", 0);
        assertTrue(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, fwd, fwd.scale(radius), .8));
        assertFalse(PlanarGeometry.inside(field, Vec3.ZERO, Vec3.ZERO, fwd, fwd.scale(radius + .01), .8));
    }
}
