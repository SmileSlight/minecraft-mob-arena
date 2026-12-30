package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.server.EngineV2Mechanics;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.GZIPInputStream;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

/** End-to-end 0.24.0 verification for skill purity, Engine V2 GPU VFX, motion library, and refreshed HUD icons. */
public final class V24RefactorPolishTest {
    private static final Vec3 ORIGIN = new Vec3(12, 64, -8);
    private static final Vec3 CAMERA = ORIGIN.add(6, 8, 9);

    private static JsonObject resource(String path) throws IOException {
        try (var stream = V24RefactorPolishTest.class.getResourceAsStream(path)) {
            assertNotNull(path, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void skillPurityRemovesLegacyDoubleSpacesAndStaleNonDashTravel() throws IOException {
        var catalog = resource("/data/mobarena/mobarena/catalog/default.json").getAsJsonObject("professions");
        assertEquals(52, catalog.size());
        for (var heroEntry : catalog.entrySet()) {
            var skills = heroEntry.getValue().getAsJsonObject().getAsJsonObject("skills");
            for (var skillEntry : skills.entrySet()) {
                String id = heroEntry.getKey() + "/" + skillEntry.getKey();
                var skill = skillEntry.getValue().getAsJsonObject();
                String name = skill.has("name") ? skill.get("name").getAsString() : "";
                assertFalse("Stale double space in " + id + ": " + name, name.contains("  "));
                assertFalse("Legacy dot in " + id + ": " + name, name.contains("·"));
                assertFalse("Exclamation in " + id + ": " + name, name.contains("!") || name.contains("！"));
            }
        }
        for (String[] pair : new String[][]{
                {"drowned", "riptide"}, {"bee", "wingbeat"}, {"zoglin", "e"},
                {"zombie_horse", "w"}, {"cave_spider", "pinch"}}) {
            var skill = catalog.getAsJsonObject(pair[0]).getAsJsonObject("skills").getAsJsonObject(pair[1]);
            assertFalse(pair[0] + "/" + pair[1] + " must not keep stale travel", skill.has("travel"));
        }
        assertFalse(EngineV2Mechanics.MOBILITY_EFFECTS.contains("cave_twin_fang"));
        assertTrue(EngineV2Mechanics.ownsMotion(
                catalog.getAsJsonObject("drowned").getAsJsonObject("skills").getAsJsonObject("shore")));
        assertFalse(EngineV2Mechanics.ownsMotion(
                catalog.getAsJsonObject("cave_spider").getAsJsonObject("skills").getAsJsonObject("pinch")));
    }

    @Test public void engineV2SignaturesRenderBespokeMultiLayerGeometryAcrossAllFourModules() {
        List<String> events = List.of(
                // Module 1: Spatial Anchors & Geometry
                "visual:v23_shulker_core", "visual:v23_shulker_levitate", "visual:v23_shulker_singularity",
                "visual:v23_guardian_prism", "visual:v23_guardian_refract", "visual:v23_guardian_slice",
                "visual:v23_guardian_fusion", "visual:v23_blaze_overheat", "visual:v23_blaze_salvo",
                "visual:v23_blaze_wire", "visual:v23_blaze_carpet", "visual:v23_creaking_heart",
                // Module 2: Artillery & Planes
                "visual:v23_wither_eclipse", "visual:v23_wither_eclipse_pulse", "visual:v23_wither_eclipse_nova",
                "visual:v23_wither_blue_skull", "visual:v23_ghast_bell",
                "visual:v23_ghast_mortar_warn", "visual:v23_ghast_mortar_boom", "visual:v23_silverfish_unburrow",
                "visual:v23_silverfish_fault", "visual:v23_silverfish_mana_void", "visual:v23_vex_perch",
                "visual:v23_vex_infest", "visual:v23_phantom_raid", "visual:v23_phantom_darkness",
                "visual:v23_phantom_sleep_mist", "visual:v23_phantom_nightmare_pop", "visual:v23_warden_sonic",
                // Module 3: Squads & Biomes
                "visual:v23_evoker_soldier", "visual:v23_evoker_jaw", "visual:v23_zombie_grave",
                "visual:v23_cave_mire_lob", "visual:v23_cave_tripwire", "visual:v23_cave_petrify", "visual:v23_drowned_harpoon",
                "visual:v23_drowned_phantom", "visual:v23_drowned_phantom_return", "visual:v23_drowned_x_execute",
                "visual:v23_husk_quicksand", "visual:v23_husk_sandstorm",
                "visual:v23_bee_flower", "visual:v23_bee_hive", "visual:v23_bee_berserk_cloud",
                "visual:v23_witch_puddle_toxic", "visual:v23_witch_cauldron",
                "visual:v23_jockey_web_line", "visual:v23_jockey_hunt_field",
                // Module 4: Physics & Bailout
                "visual:v23_giant_ridge", "visual:v23_giant_door", "visual:v23_giant_clap",
                "visual:v23_breeze_windwall", "visual:v23_breeze_corridor", "visual:v23_elder_bullet_time",
                "visual:v23_golem_anti_dash", "visual:v23_golem_drop_boom", "visual:v23_villager_bailout",
                "visual:v23_villager_bell", "visual:v23_horse_saddle", "visual:v23_horse_highway",
                "visual:v23_horse_hoofprint", "visual:v23_zoglin_roar", "visual:v23_zoglin_frenzy",
                "visual:v23_camel_sandstorm", "visual:v23_nautilus_roll", "visual:v23_nautilus_geyser",
                "visual:v23_brute_ragnarok",
                // V24.2 Sculpted Props, Redesigned Kits & Organic Effects
                "visual:v23_cave_venom_box", "visual:v23_cave_venom_box_pop",
                "visual:v23_shulker_resonance", "visual:v23_creaking_nightmare",
                "visual:v23_vex_spin_slash", "visual:v23_vex_crimson_rift",
                "visual:v23_illusioner_mirror_clone", "visual:v23_witch_vial_toxic",
                "visual:v23_bogged_shroom", "visual:v23_bogged_giant_canopy",
                "visual:v23_parched_obelisk", "visual:v23_parched_glass_trench");
        for (String id : events) {
            assertTrue(id, EngineV2Signatures.handles(id));
            var g = new GpuSkillFx.Geometry(CAMERA);
            Vec3 data = EngineV2Signatures.beam(id) ? new Vec3(5.5, 0, 2.5) : new Vec3(3.6, 0, 0);
            EngineV2Signatures.draw(g, id, ORIGIN, data, 12.0, 0.45, 0.92);
            assertTrue("Expected rich multi-layer geometry for " + id + ", got " + g.quads.size(),
                    g.quads.size() >= 12);
            assertTrue("Geometry should stay well under GPU budget for " + id, g.quads.size() <= 900);
        }
    }

    @Test public void riposteIsAOneShotTexturedBeamAndSeparateHit() {
        var manager = dev.mobarena.fullmod.vfx.core.VfxManager.getInstance();
        manager.clear();
        try {
            Vec3 line = new Vec3(2.52, 0, 3.36);
            dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.release("visual:v23_wither_riposte", 17, ORIGIN, line);
            var launch = manager.activeInstances().getFirst();
            assertEquals(17, launch.ownerActorId());
            assertEquals(5, launch.layers().size());
            assertEquals(4.2, launch.layers().getFirst().scaleZ().evaluate(.45f), .0001);
            assertEquals(4.2, launch.layers().getLast().positionAt(.45f).z, .0001);
            dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.release("visual:v23_wither_riposte_hit", 17, ORIGIN.add(line), line);
            assertEquals(2, manager.activeCount());
            assertEquals(ORIGIN.add(line), manager.activeInstances().getLast().origin());
            manager.tick(.33f);
            assertEquals(0, manager.activeCount());
        } finally {
            manager.clear();
        }
    }

    @Test public void refreshedV24SkillIconsDecodeAtFull256Resolution() throws IOException {
        for (String[] pair : new String[][]{
                {"drowned", "tines"}, {"drowned", "riptide"}, {"drowned", "shore"}, {"drowned", "surge"},
                {"shulker", "passive"}, {"shulker", "q"}, {"shulker", "e"}, {"shulker", "r"},
                {"guardian", "flick"}, {"guardian", "scale"}, {"guardian", "prism"},
                {"blaze", "cage"}, {"blaze", "updraft"}, {"blaze", "furnace"},
                {"ghast", "feint"}, {"ghast", "salvo"},
                {"bee", "nectar"}, {"bee", "wingbeat"}, {"bee", "sting"},
                {"witch", "r"}, {"evoker", "q"}, {"vex", "r"}, {"husk", "r"},
                {"giant", "w"}, {"iron_golem", "poppy"}, {"iron_golem", "watch"},
                {"zombie_villager", "w"}, {"cave_spider", "pinch"}, {"cave_spider", "mine"},
                {"silverfish", "fault"}, {"spider_jockey", "shaft"}, {"zombie_nautilus", "w"},
                {"breeze", "w"}, {"zoglin", "e"}, {"zombie_horse", "w"},
                {"skeleton_horse_rider", "edge"}, {"elder_guardian", "warding_tide"},
                {"wither", "skull"}, {"wither", "brand"}, {"wither", "ward"}, {"wither", "storm"},
                {"phantom", "bank"}, {"phantom", "flyby"}}) {
            String path = "/assets/mobarena/textures/item/skill/" + pair[0] + "/" + pair[1] + ".png";
            try (var stream = getClass().getResourceAsStream(path)) {
                assertNotNull("Missing v24 icon: " + path, stream);
                var img = ImageIO.read(stream);
                assertNotNull("Corrupt PNG: " + path, img);
                assertEquals(path, 256, img.getWidth());
                assertEquals(path, 256, img.getHeight());
            }
        }
    }

    @Test public void overheadStatusBadgeTexturesDecodeAt64Px() throws IOException {
        for (String badge : List.of(
                "airborne", "armor_break", "attack_haste", "blind", "cc_immune", "charm", "disarm",
                "exposed", "fear", "grievous", "grounded", "haste", "ignite", "invulnerable", "mark",
                "mr_break", "nightfall_nearsight_v23", "phantom_blood_mark_v23", "piglin_wanted_060",
                "poison", "root", "silence", "silverfish_resource_drain_v8", "sleep", "slow", "stun",
                "suppression", "taunt", "tether", "weaken", "wither", "zombified_piglin_grudge")) {
            String path = "/assets/mobarena/textures/vfx/status_badge/" + badge + ".png";
            try (var stream = getClass().getResourceAsStream(path)) {
                assertNotNull("Missing overhead status badge PNG: " + path, stream);
                var img = ImageIO.read(stream);
                assertNotNull("Corrupt status badge PNG: " + path, img);
                assertEquals(path, 64, img.getWidth());
                assertEquals(path, 64, img.getHeight());
            }
        }
    }

    @Test public void refactoredMotionTracksPackValidMtnHeadersAndClipCounts() throws IOException {
        for (String hero : List.of("drowned", "shulker", "guardian", "blaze", "ghast", "bee",
                "witch", "evoker", "vex", "husk", "giant", "iron_golem", "cave_spider",
                "silverfish", "spider_jockey", "zombie_nautilus", "breeze", "zoglin", "zombie_horse")) {
            String path = "/assets/mobarena/motion/" + hero + ".mtn";
            try (var raw = getClass().getResourceAsStream(path)) {
                assertNotNull("Missing mtn: " + path, raw);
                try (var gz = new GZIPInputStream(raw)) {
                    byte[] header = gz.readNBytes(5 + hero.length() + 4);
                    assertEquals('M', header[0]);
                    assertEquals('T', header[1]);
                    assertEquals('N', header[2]);
                    assertEquals('1', header[3]);
                    int nameLen = header[4] & 0xFF;
                    assertEquals(hero, new String(header, 5, nameLen, StandardCharsets.US_ASCII));
                    int off = 5 + nameLen;
                    int joints = ((header[off] & 0xFF) << 8) | (header[off + 1] & 0xFF);
                    int clips = ((header[off + 2] & 0xFF) << 8) | (header[off + 3] & 0xFF);
                    assertTrue(hero + " joints=" + joints, joints >= 6);
                    assertTrue(hero + " clips=" + clips, clips >= 18);
                }
            }
        }
    }
}
