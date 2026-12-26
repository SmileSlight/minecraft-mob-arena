package dev.mobarena.fullmod.server;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.CatalogValidator;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.movement.HeroInput;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import net.minecraft.world.entity.player.Input;
import org.junit.BeforeClass;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

/** Regression suite for the 0.24.0 playtest overhaul & full-roster skill parity fixes. */
public final class V24ParityAndPolishTest {
    private static JsonObject catalog;

    @BeforeClass public static void loadCatalog() throws IOException {
        try (var stream = V24ParityAndPolishTest.class.getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull("catalog/default.json", stream);
            catalog = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        CatalogValidator.validate(catalog);
    }

    private static JsonObject skill(String hero, String id) {
        return obj(obj(obj(obj(catalog, "professions"), hero), "skills"), id);
    }

    @Test public void vanillaSneakIsDisabledForAllHeroesAndProse() {
        var pressed = new Input(true, false, false, false, true, true, true);
        var clamped = HeroInput.clampInput(pressed, 0, false, true);
        assertFalse("Hero input must strip vanilla shift/sneak", clamped.shift());
        assertFalse("Hero input must strip vanilla jump", clamped.jump());
        assertFalse("Hero input must strip vanilla sprint", clamped.sprint());

        for (var heroEntry : obj(catalog, "professions").entrySet()) {
            String hero = heroEntry.getKey();
            for (var skillEntry : obj(heroEntry.getValue().getAsJsonObject(), "skills").entrySet()) {
                var sk = skillEntry.getValue().getAsJsonObject();
                String id = hero + "/" + skillEntry.getKey();
                assertNotEquals("No hero skill may require sneak trigger: " + id, "sneak", str(sk, "trigger", ""));
                String desc = str(sk, "description", "") + " " + str(sk, "summary", "");
                assertFalse("No skill copy should instruct pressing sneak: " + id,
                        desc.contains("潜行键") || desc.contains("按住潜行") || desc.contains("潜行时"));
            }
        }
    }

    @Test public void allFifteenNewEngineV2ParityEffectsAreRegisteredAndBound() {
        Set<String> v24Effects = Set.of(
                "cave_toxic_mire", "zombie_grave_cage", "horse_soul_hook", "horse_bridle_charge",
                "nautilus_riptide_rings", "zoglin_bone_pounce", "vindicator_apprehend", "golem_shoulder_charge",
                "giant_mountain_quake", "magma_slingshot", "magma_caldera_bounce", "ghast_mist_recoil",
                "phantom_dusk_glide", "wither_fiora_parry", "rider_devastating_charge");
        assertTrue(EngineV2Mechanics.EFFECT_TYPES.containsAll(v24Effects));
        for (String effectType : v24Effects) {
            boolean found = false;
            for (var hero : obj(catalog, "professions").entrySet()) {
                for (var sk : obj(hero.getValue().getAsJsonObject(), "skills").entrySet()) {
                    for (JsonElement el : arr(sk.getValue().getAsJsonObject(), "effects")) {
                        if (effectType.equals(str(el.getAsJsonObject(), "type", ""))) found = true;
                    }
                }
            }
            assertTrue("Missing catalog binding for " + effectType, found);
        }
    }

    @Test public void specificHeroPlaytestFixesMatchDescriptionsAndIndicators() {
        // Wither Skeleton: Fiora-style parry, no legacy parry_counter sub-skill
        var witherSkills = obj(obj(obj(catalog, "professions"), "wither_skeleton"), "skills");
        assertFalse(witherSkills.has("parry_counter"));
        assertEquals("wither_fiora_parry", str(arr(obj(witherSkills, "sidestep"), "effects").get(0).getAsJsonObject(), "type", ""));

        // Piglin R movable + Piglin Brute steady anger buff + aligned Q cone
        assertTrue(FrameProfile.of(skill("piglin", "payout")).windupMoveSpeedMult() >= 0.85);
        var bruteAnger = arr(skill("piglin_brute", "full_anger"), "effects").get(0).getAsJsonObject();
        assertTrue("Brute anger buff must not flicker with 0.1s duration", integer(bruteAnger, "duration", 0) >= 30);
        var bruteQArea = obj(skill("piglin_brute", "axe"), "area");
        assertEquals(4.0, num(bruteQArea, "length", 0), 0.01);
        assertEquals(82.0, num(bruteQArea, "angle", 0), 0.01);

        // Iron Golem R strictly ally-only (no enemy lock anchor)
        var golemR = obj(skill("iron_golem", "watch"), "area");
        assertNotEquals("lock", str(golemR, "anchor", ""));
        assertEquals(22.0, num(golemR, "range", 0), 0.01);

        // Mutant Zombie Q/W/R indicators match refactored melee/rush abilities
        var mzQ = obj(skill("mutant_zombie", "lunge"), "area");
        assertEquals(5.8, num(mzQ, "length", 0), 0.01);
        assertEquals(2.4, num(mzQ, "width", 0), 0.01);
        var mzW = obj(skill("mutant_zombie", "rend"), "area");
        assertEquals("fixed", str(mzW, "anchor", ""));
        assertEquals(2.8, num(mzW, "radius", 0), 0.01);
        var mzR = obj(skill("mutant_zombie", "carrion"), "area");
        assertEquals("line", str(mzR, "shape", ""));
        assertEquals(18.0, num(mzR, "length", 0), 0.01);

        // Skeleton Horse Rider: R terminal slash tight rear radius, E ramping charge, Q direct CDR without stack text
        var shrR = skill("skeleton_horse_rider", "sentence");
        assertTrue(num(obj(shrR, "area"), "endSweepRadius", 99) <= 0.90);
        assertEquals("rider_devastating_charge",
                str(arr(skill("skeleton_horse_rider", "sidestep"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertFalse(str(skill("skeleton_horse_rider", "edge"), "description", "").contains("最多叠加 2 层"));

        // Spider Jockey: Q swing recast + W wall perch (not old ground trap)
        var sjQ = skill("spider_jockey", "shaft");
        assertEquals("jockey_web_swing", str(arr(sjQ, "effects").get(0).getAsJsonObject(), "type", ""));
        assertTrue(sjQ.has("recast"));
        var sjW = skill("spider_jockey", "shove");
        assertEquals("jockey_wall_perch", str(arr(sjW, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals(0, integer(obj(sjW, "area"), "delay", -1));
    }

    @Test public void refactoredHeroIconsExistOnClasspath() {
        for (String icon : List.of(
                "mutant_zombie/rend", "mutant_zombie/carrion", "zombie/rend",
                "vindicator/e", "vindicator/r", "piglin_brute/axe", "piglin_brute/breach",
                "magma_cube/spring", "magma_cube/caldera", "iron_golem/repair", "iron_golem/watch",
                "giant/r", "skeleton_horse_rider/sidestep", "zombie_horse/e", "zombie_nautilus/e",
                "zoglin/q", "ghast/updraft", "wither_skeleton/sidestep", "phantom/climb",
                "wither/skull", "wither/brand", "wither/ward", "wither/storm",
                "phantom/bank", "phantom/flyby")) {
            assertNotNull("Missing v24 skill icon PNG: " + icon,
                    getClass().getResource("/assets/mobarena/textures/item/skill/" + icon + ".png"));
        }
    }

    @Test public void secondPassPlaytestParityFixesRecastsIndicatorsAndRedesignedKits() {
        // Every recast block across all 52 heroes must use canonical "count", never legacy "maxUses"
        for (var heroEntry : obj(catalog, "professions").entrySet()) {
            for (var skillEntry : obj(heroEntry.getValue().getAsJsonObject(), "skills").entrySet()) {
                var sk = skillEntry.getValue().getAsJsonObject();
                if (sk.has("recast") && sk.get("recast").isJsonObject()) {
                    var recast = sk.getAsJsonObject("recast");
                    String id = heroEntry.getKey() + "/" + skillEntry.getKey();
                    assertFalse("Legacy recast.maxUses left in " + id, recast.has("maxUses"));
                    assertTrue("recast.count must be >= 2 in " + id, integer(recast, "count", 0) >= 2);
                }
            }
        }

        // Wither R: 2-stage eclipse recast without overriding Q into legacy chorus_skull
        var witherR = skill("wither", "storm");
        assertFalse(witherR.has("startBuff"));
        assertEquals(2, integer(obj(witherR, "recast"), "count", 0));
        assertEquals(5.2, num(obj(witherR, "area"), "radius", 0), 0.01);

        // Phantom: 2-stage Nocturne R + Nightmare Sleep W
        var phantomR = skill("phantom", "flyby");
        assertFalse(phantomR.has("drag"));
        assertFalse(phantomR.has("travel"));
        assertEquals(2, integer(obj(phantomR, "recast"), "count", 0));
        assertEquals(60, integer(obj(phantomR, "recast"), "windowTicks", 0));
        assertEquals(14.0, num(obj(phantomR, "area"), "length", 0), 0.01);
        assertEquals(4.4, num(obj(phantomR, "area"), "width", 0), 0.01);
        var phantomW = skill("phantom", "bank");
        assertEquals("phantom_sleep_mist", str(arr(phantomW, "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals(2.5, num(obj(phantomW, "area"), "radius", 0), 0.01);

        // Silverfish: no legacy summon on W, no camouflage spam on passive
        var sfW = skill("silverfish", "sidetrack");
        assertFalse(arr(sfW, "effects").asList().stream()
                .anyMatch(e -> "summon".equals(str(e.getAsJsonObject(), "type", ""))));
        var sfP = skill("silverfish", "hide");
        assertFalse(arr(sfP, "effects").asList().stream()
                .anyMatch(e -> "camouflage".equals(str(e.getAsJsonObject(), "key", ""))));

        // Ghast Q line indicator, Spider vision ambush passive, Warden R occlusion ignore
        var ghastQ = obj(skill("ghast", "tear"), "area");
        assertEquals("line", str(ghastQ, "shape", ""));
        assertEquals(13.5, num(ghastQ, "length", 0), 0.01);
        assertEquals(1.6, num(ghastQ, "width", 0), 0.01);
        assertEquals("trait", str(skill("spider", "feet"), "trigger", ""));
        assertEquals("ignore", str(obj(skill("warden", "sonic"), "area"), "occlusion", ""));
    }

    @Test public void thirdPassPlaytest37ItemFixesAndRedesignedKitsMatchContracts() {
        // #8 Spider Jockey: no legacy wall_ride_v6
        assertFalse(obj(obj(obj(catalog, "professions"), "spider_jockey"), "skills").has("wall_ride_v6"));

        // #9 Cave Spider E: stealth Venom Web Box (ground sphere, delay 0)
        var caveE = obj(skill("cave_spider", "sac"), "area");
        assertEquals("ground", str(caveE, "anchor", ""));
        assertEquals(0, integer(caveE, "delay", -1));

        // #13 Ghast R: 2.8m mortar radius + long artillery range
        var ghastR = obj(skill("ghast", "salvo"), "area");
        assertEquals(2.8, num(ghastR, "radius", 0), 0.01);

        // #16 Magma Cube: real charge on Q + chargeGeometry INSIDE W area, no split_rebirth on R
        assertTrue(skill("magma_cube", "splash").has("charge"));
        assertTrue(obj(skill("magma_cube", "spring"), "area").has("chargeGeometry"));
        assertFalse(arr(skill("magma_cube", "caldera"), "effects").asList().stream()
                .anyMatch(e -> "split_rebirth".equals(str(e.getAsJsonObject(), "type", ""))));

        // #9 Guardian E 90-degree T-Split bolt (E2 recast, no repetitive drag) & R clean steerable beam (no legacy ricochet)
        assertFalse(skill("guardian", "scale").has("drag"));
        assertEquals(2, integer(obj(skill("guardian", "scale"), "recast"), "count", 0));
        assertFalse(obj(skill("guardian", "prism"), "area").has("ricochet"));
        assertEquals("ground", str(obj(skill("elder_guardian", "warding_tide"), "area"), "anchor", ""));

        // #21 Shulker evolving 3-turret shell + #22 Breeze ground Q
        assertEquals("ground", str(obj(skill("shulker", "q"), "area"), "anchor", ""));
        assertEquals("ground", str(obj(skill("breeze", "q"), "area"), "anchor", ""));
        assertEquals(170, FrameProfile.of(skill("breeze", "q")).cancelableMs());

        // #24 Evoker ground Q + aimed line E; #25 Vex spin Q + ground E + Crimson Wing R2
        assertEquals("ground", str(obj(skill("evoker", "q"), "area"), "anchor", ""));
        assertEquals("line", str(obj(skill("evoker", "e"), "area"), "shape", ""));
        assertEquals("vex_spin_slash", str(arr(skill("vex", "q"), "effects").get(0).getAsJsonObject(), "type", ""));
        assertEquals("ground", str(obj(skill("vex", "e"), "area"), "anchor", ""));
        assertEquals(2, integer(obj(skill("vex", "r"), "recast"), "count", 0));

        // #26 Illusioner Mirror Clones R + #27 Witch unified 150ms vial throws
        assertEquals("ground", str(obj(skill("illusioner", "magic_box_call"), "area"), "anchor", ""));
        assertEquals(2, integer(obj(skill("illusioner", "magic_box_call"), "recast"), "count", 0));
        for (String slot : List.of("q", "w", "e")) {
            assertEquals(150, FrameProfile.of(skill("witch", slot)).windupMs());
        }

        // #15/#16 Original Bogged Mushroom-Planter & Parched Solar-Glass kits + #5 Stray Q hold-to-charge copy
        assertEquals("ground", str(obj(skill("bogged", "bog_ambush"), "area"), "anchor", ""));
        assertEquals(2, integer(obj(skill("bogged", "bog_ambush"), "charges"), "max", 0));
        assertEquals("line", str(obj(skill("bogged", "mire_flask"), "area"), "shape", ""));
        assertEquals("line", str(obj(skill("bogged", "toxic_expunge"), "area"), "shape", ""));
        assertEquals("ground", str(obj(skill("bogged", "piercing_barrage"), "area"), "anchor", ""));
        assertTrue(str(skill("stray", "pierce_lance"), "description", "").contains("按住蓄力"));
        assertEquals(2, integer(obj(skill("parched", "mirage_strut"), "charges"), "max", 0));
        assertEquals("line", str(obj(skill("parched", "vitrified_rain"), "area"), "shape", ""));
        assertEquals(13.0, num(obj(skill("parched", "solar_barrage"), "area"), "length", 0), 0.01);

        // #14/#32/#25/#37 New buff statuses & rebalanced Nautilus passive
        var buffs = obj(catalog, "buffs");
        for (String key : List.of("bee_pollen_stacks_v23", "zoglin_crimson_curse_v23",
                "zoglin_bleed_v23", "vex_crimson_frenzy_v24")) {
            assertTrue("Missing status in catalog: " + key, buffs.has(key));
            assertNotNull("Missing status sprite PNG: " + key,
                    getClass().getResource("/assets/mobarena/textures/gui/sprites/status/" + key + ".png"));
        }
        assertEquals(0, arr(skill("zombie_nautilus", "passive"), "effects").size());
    }
}
