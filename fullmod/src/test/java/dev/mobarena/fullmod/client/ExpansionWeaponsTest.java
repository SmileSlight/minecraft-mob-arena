package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

/** Checks the same selector names that BowCycle emits and their paired display transforms. */
public class ExpansionWeaponsTest {
    private static final Map<String, String> REWORK = Map.of(
            "stray", "ice_lance", "bogged", "blowgun", "parched", "twin_flintlocks",
            "illusioner", "prism_blade", "creeper", "phosphor_beam", "charged_creeper", "lightning_claw");
    private static final List<String> ARMED = List.of("stray","bogged","parched","illusioner","creeper",
            "charged_creeper","vindicator","vex",
            "shulker","breeze","zombie_nautilus","witch","evoker","zombie_villager");

    private static JsonObject resource(String key) throws IOException {
        try (var stream = ExpansionWeaponsTest.class.getResourceAsStream("/assets/mobarena/" + key + ".json")) {
            assertNotNull(key, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static JsonObject model(JsonObject ref, String hero) throws IOException {
        String name = ref.get("model").getAsString();
        assertTrue(name.startsWith("mobarena:item/"));
        var data = resource("models/" + name.substring("mobarena:".length()));
        assertEquals(name, "mobarena:item/weapon/" + hero, data.getAsJsonObject("textures").get("surface").getAsString());
        assertNotNull(ExpansionWeaponsTest.class.getResource("/assets/mobarena/textures/item/weapon/" + hero + ".png"));
        int count = data.getAsJsonArray("elements").size();
        assertTrue(name, count > 0 && count <= 64);
        return data;
    }

    @Test public void everyHeldFrameKeepsMovingPartsAndGripInTheSameSpace() throws IOException {
        for (String hero : ARMED) {
            for (boolean charged : new boolean[]{false,true}) {
                for (int frame = -1; frame <= 5; frame++) {
                    String variant = frame < 0 ? (charged ? "charged" : "idle") : (charged ? "charged_" : "") + "attack_" + frame;
                    String path = "weapon/" + hero + "/" + variant;
                    JsonObject item = resource("items/" + path);
                    assertFalse(path, item.get("hand_animation_on_swap").getAsBoolean());
                    var layers = item.getAsJsonObject("model").getAsJsonArray("models");
                    assertEquals(path, 2, layers.size());
                    var body = model(layers.get(0).getAsJsonObject(), hero);
                    var mechanism = model(layers.get(1).getAsJsonObject(), hero);
                    assertEquals(path, body.get("display"), mechanism.get("display"));
                    if (hero.equals("vindicator") || REWORK.containsKey(hero)) {
                        var held = body.getAsJsonObject("display");
                        for (String hand : List.of("left","right")) {
                            var rotation = held.getAsJsonObject("thirdperson_" + hand + "hand").getAsJsonArray("rotation");
                            int yaw = hero.equals("vindicator") ? (hand.equals("right") ? 90 : -90) : 0;
                            assertEquals(path, yaw, rotation.get(1).getAsInt());
                            assertEquals(0, rotation.get(2).getAsInt());
                        }
                    }
                }
            }
        }
    }

    @Test public void rangedHeroesHaveNormalAndEmpoweredProjectileMeshes() throws IOException {
        for (String hero : ARMED) {
            if (hero.equals("vex") || hero.equals("vindicator") || hero.equals("charged_creeper")) continue;
            for (String variant : List.of("normal", "charged")) {
                String path = "basic_projectile/" + hero + "/" + variant;
                var item = resource("items/" + path).getAsJsonObject("model");
                assertEquals("mobarena:item/" + path, item.get("model").getAsString());
                assertFalse(model(item, hero).has("display"));
            }
        }
    }

    @Test public void reworkedSlotsShareOneHeldWeaponAndKeepTheirOwnGuiArt() throws IOException {
        var art = resource("arena_art");
        for (var entry : REWORK.entrySet()) {
            String hero = entry.getKey();
            var info = art.getAsJsonObject("weapons").getAsJsonObject(hero);
            assertEquals(hero, entry.getValue(), info.get("family").getAsString());
            assertEquals(hero, entry.getValue(), info.get("empoweredFamily").getAsString());
            assertTrue(hero, info.get("basicIcon").getAsBoolean());
            var projectile = info.getAsJsonObject("projectile");
            assertEquals(hero, hero.equals("charged_creeper") ? "none" : entry.getValue(),
                    projectile.get("kind").getAsString());
            var idle = resource("items/weapon/" + hero + "/idle").getAsJsonObject("model");
            for (String slot : List.of("basic", "passive", "q", "w", "e", "r")) {
                String path = "items/kit/" + hero + "/" + slot;
                var selector = resource(path).getAsJsonObject("model");
                assertEquals(path, "minecraft:display_context", selector.get("property").getAsString());
                var held = selector.getAsJsonArray("cases").get(0).getAsJsonObject();
                assertEquals(path, 4, held.getAsJsonArray("when").size());
                assertEquals(path, idle, held.get("model"));
                String id = slot.equals("basic") ? "basic/" + hero : "skill/" + hero + "/"
                        + art.getAsJsonObject("skillSlots").getAsJsonObject(hero).get(slot).getAsString();
                assertEquals(path, "mobarena:item/" + id, selector.getAsJsonObject("fallback").get("model").getAsString());
                resource("models/item/" + id);
            }
        }
    }

    @Test public void monsterWeaponsStayAttachedToTheAnimatedCostume() throws IOException {
        for (var mount : Map.of("phosphor_nozzle", "body", "storm_talons_left", "left_front_leg_pad",
                "storm_talons_right", "right_front_leg_pad").entrySet()) {
            String name = mount.getKey();
            String hero = name.startsWith("storm") ? "charged_creeper" : "creeper";
            var costume = resource("costume_extensions/" + hero);
            var bone = costume.getAsJsonObject("bones").getAsJsonObject(name);
            assertEquals(name, mount.getValue(), bone.get("parent").getAsString());
            var seen = new java.util.HashSet<Integer>();
            for (var pass : costume.getAsJsonArray("renderPasses")) {
                var indices = pass.getAsJsonObject().getAsJsonObject("boxes").getAsJsonArray(name);
                if (indices == null) continue;
                for (var index : indices) assertTrue(name, seen.add(index.getAsInt()));
            }
            for (int i = 0; i < bone.getAsJsonArray("boxes").size(); i++) assertTrue(name, seen.contains(i));
        }
    }
}
