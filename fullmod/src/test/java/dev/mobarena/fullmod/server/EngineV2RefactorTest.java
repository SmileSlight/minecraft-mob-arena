package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.data.CatalogValidator;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

/** Verification suite for the 0.23.0 A+ 52-Hero Diversity Refactor & Engine V2 subsystems. */
public final class EngineV2RefactorTest {
    private static JsonObject catalog;

    @BeforeClass public static void loadCatalog() throws IOException {
        try (var stream = EngineV2RefactorTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull("catalog/default.json", stream);
            catalog = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        CatalogValidator.validate(catalog);
    }

    @Test public void allEngineV2EffectRegistriesAreDisjointAndBoundInCatalog() {
        assertEquals(102, EngineV2Mechanics.EFFECT_TYPES.size());
        assertTrue(Collections.disjoint(EngineV2Mechanics.EFFECT_TYPES, V19SignatureMechanics.EFFECT_TYPES));
        assertTrue(Collections.disjoint(EngineV2Mechanics.EFFECT_TYPES, SixHeroReworkMechanics.EFFECT_TYPES));
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.containsAll(EngineV2Mechanics.MOBILITY_EFFECTS));

        Set<String> used = new HashSet<>();
        for (var hero : obj(catalog, "professions").entrySet()) {
            for (var skill : obj(hero.getValue().getAsJsonObject(), "skills").entrySet()) {
                for (JsonElement el : arr(skill.getValue().getAsJsonObject(), "effects")) {
                    String type = str(el.getAsJsonObject(), "type", "");
                    if (EngineV2Mechanics.EFFECT_TYPES.contains(type)) used.add(type);
                }
            }
        }
        assertEquals("Every Engine V2 effect type must be wired to at least one hero skill",
                EngineV2Mechanics.EFFECT_TYPES, used);
    }

    @Test public void allNineteenEngineV2StatusesExistWithExpectedMechanicsAndSprites() {
        var buffs = obj(catalog, "buffs");
        Map<String, String> expectedMechanics = Map.ofEntries(
                Map.entry(EngineV2Mechanics.STATUS_PRISM_BRAND, "mark"),
                Map.entry(EngineV2Mechanics.STATUS_BLAZE_OVERHEAT, "none"),
                Map.entry(EngineV2Mechanics.STATUS_GHAST_ARTILLERY, "none"),
                Map.entry(EngineV2Mechanics.STATUS_SILVERFISH_BURROW, "haste"),
                Map.entry(EngineV2Mechanics.STATUS_VEX_WALL_PHASE, "wall_phase"),
                Map.entry(EngineV2Mechanics.STATUS_PHANTOM_MARK, "mark"),
                Map.entry(EngineV2Mechanics.STATUS_NEARSIGHT, "nearsight"),
                Map.entry(EngineV2Mechanics.STATUS_HUSK_GRIEVOUS, "grievous"),
                Map.entry(EngineV2Mechanics.STATUS_BEE_BERSERK, "berserk"),
                Map.entry(EngineV2Mechanics.STATUS_JOCKEY_DISMOUNT, "none"),
                Map.entry(EngineV2Mechanics.STATUS_ELDER_FATIGUE, "mining_fatigue"),
                Map.entry(EngineV2Mechanics.STATUS_BAILOUT, "bailout"),
                Map.entry(EngineV2Mechanics.STATUS_BAILOUT_BURN, "none"),
                Map.entry(EngineV2Mechanics.STATUS_ZOGLIN_FRENZY, "none"),
                Map.entry(EngineV2Mechanics.STATUS_ZOGLIN_UNDYING, "undying_rage"),
                Map.entry(EngineV2Mechanics.STATUS_VIND_BLEED, "ignite"),
                Map.entry(EngineV2Mechanics.STATUS_VIND_FURY, "none"),
                Map.entry(EngineV2Mechanics.STATUS_MUTANT_REVENGE, "none"),
                Map.entry(EngineV2Mechanics.STATUS_MASTERWORK, "none")
        );
        assertEquals(19, expectedMechanics.size());
        for (var entry : expectedMechanics.entrySet()) {
            String key = entry.getKey();
            assertTrue("Missing Engine V2 status: " + key, buffs.has(key));
            var status = obj(buffs, key);
            assertEquals(key, entry.getValue(), str(status, "mechanic", ""));
            String sprite = "/assets/mobarena/textures/gui/sprites/status/" + key + ".png";
            assertNotNull("Missing status sprite: " + sprite, getClass().getResource(sprite));
        }
    }

    @Test public void officialLolProseAndRoleMetadataHoldAcrossAllFiftyTwoHeroes() {
        var heroes = obj(catalog, "professions");
        assertEquals(52, heroes.size());
        for (var entry : heroes.entrySet()) {
            String id = entry.getKey();
            var hero = entry.getValue().getAsJsonObject();
            String desc = str(hero, "description", "");
            assertFalse(id + " description blank", desc.isBlank());
            assertFalse(id + " exclamation in hero description: " + desc, desc.contains("!") || desc.contains("！"));
            assertFalse(id + " missing HeroRoles profession", HeroRoles.profession(id).isBlank());
            String specialty = HeroRoles.specialty(id);
            assertFalse(id + " specialty blank", specialty.isBlank());
            assertTrue(id + " specialty > 21 chars: " + specialty, specialty.length() <= 21);

            for (var skillEntry : obj(hero, "skills").entrySet()) {
                var skill = skillEntry.getValue().getAsJsonObject();
                String trig = str(skill, "trigger", "");
                if (!skill.has("slot") && !"cast".equals(trig) && !"variant".equals(trig)) continue;
                String name = str(skill, "name", "");
                String summary = str(skill, "summary", "");
                String skillDesc = str(skill, "description", "");
                String key = id + "/" + skillEntry.getKey();
                assertFalse(key + " chuuni middle-dot in skill name: " + name, name.contains("·"));
                for (String text : List.of(name, summary, skillDesc)) {
                    assertFalse(key + " exclamation mark in prose: " + text, text.contains("!") || text.contains("！"));
                }
            }
        }
    }

    @Test public void spatialAnchorSegmentGeometryHandlesPerpendicularEndpointsAndDegenerateCases() {
        Vec3 a = new Vec3(0, 0, 0);
        Vec3 b = new Vec3(10, 0, 0);
        // Perpendicular point 3 blocks off the midpoint (5, 0, 3) -> distSqr = 9
        assertEquals(9.0, EngineV2SpatialAnchors.pointSegmentDistSqr(new Vec3(5, 0, 3), a, b), 1e-6);
        // Point past endpoint B (14, 0, 3) -> distSqr to (10, 0, 0) = 16 + 9 = 25
        assertEquals(25.0, EngineV2SpatialAnchors.pointSegmentDistSqr(new Vec3(14, 0, 3), a, b), 1e-6);
        // Point before endpoint A (-3, 0, 4) -> distSqr to (0, 0, 0) = 25
        assertEquals(25.0, EngineV2SpatialAnchors.pointSegmentDistSqr(new Vec3(-3, 0, 4), a, b), 1e-6);
        // Degenerate zero-length segment -> distance squared to point A
        assertEquals(25.0, EngineV2SpatialAnchors.pointSegmentDistSqr(new Vec3(3, 0, 4), a, a), 1e-6);
    }

    @Test public void enderDragonSkyAndGroundUltimatesShareCooldownAndCost() {
        var skills = obj(obj(obj(catalog, "professions"), "ender_dragon"), "skills");
        var cloud = obj(skills, "cloud");
        var perch = obj(skills, "perch_cataclysm");
        assertEquals(num(cloud, "cooldown", -1), num(perch, "cooldown", -2), 1e-6);
        assertEquals(num(cloud, "cooldownPerRank", -1), num(perch, "cooldownPerRank", -2), 1e-6);
        assertEquals(num(cloud, "cost", -1), num(perch, "cost", -2), 1e-6);
    }
}
