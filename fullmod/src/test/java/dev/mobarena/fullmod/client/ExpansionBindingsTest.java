package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.*;

/** Resolve the same kit -> model -> texture edges as a resource reload, without a running game. */
public final class ExpansionBindingsTest {
    private static final String ROOT = "/assets/mobarena/";
    private static final List<String> KEYS = List.of("passive", "q", "w", "e", "r");

    private static JsonObject json(String path) throws IOException {
        try (var in = ExpansionBindingsTest.class.getResourceAsStream(path + ".json")) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static List<String> heroes(JsonObject art) {
        var weapons = art.getAsJsonObject("weapons");
        var ids = weapons.keySet().stream().filter(id -> weapons.getAsJsonObject(id).has("basicIcon")
                && weapons.getAsJsonObject(id).get("basicIcon").getAsBoolean()).toList();
        assertEquals(22, ids.size());
        return ids;
    }

    private static JsonObject item(String path) throws IOException {
        return json(ROOT + "items/" + path).getAsJsonObject("model");
    }

    private static void texture(String path, int size) throws IOException {
        try (var stream = ExpansionBindingsTest.class.getResourceAsStream(ROOT + "textures/" + path + ".png")) {
            assertNotNull(path, stream);
            var data = new DataInputStream(stream);
            assertEquals(path, 0x89504e470d0a1a0aL, data.readLong());
            data.skipNBytes(8);
            assertEquals(path, size, data.readInt());
            assertEquals(path, size, data.readInt());
        }
    }

    private static void icon(JsonObject selector, String path, int size) throws IOException {
        assertEquals(path, "minecraft:model", selector.get("type").getAsString());
        String name = selector.get("model").getAsString();
        assertTrue(name, name.startsWith("mobarena:item/"));
        var model = json(ROOT + "models/" + name.substring("mobarena:".length()));
        assertEquals("minecraft:item/generated", model.get("parent").getAsString());
        assertEquals("mobarena:item/" + path, model.getAsJsonObject("textures").get("layer0").getAsString());
        texture("item/" + path, size);
    }

    @Test public void handNeverRevealsTheSelectedSpellAndEachSlotHasItsOwnGuiTexture() throws IOException {
        var art = json(ROOT + "arena_art");
        for (String hero : heroes(art)) {
            var weapon = json("/data/mobarena/mobarena/professions/" + hero).getAsJsonObject("weapon");
            var idle = item("weapon/" + hero + "/idle");
            if (weapon.has("unarmed") && weapon.get("unarmed").getAsBoolean())
                assertEquals(hero, "minecraft:empty", idle.get("type").getAsString());
            for (String slot : List.of("basic", "passive", "q", "w", "e", "r")) {
                String id = hero + "/" + slot;
                var kit = item("kit/" + id);
                assertEquals(id, "minecraft:display_context", kit.get("property").getAsString());
                var hands = kit.getAsJsonArray("cases").get(0).getAsJsonObject();
                assertEquals(id, Set.of("firstperson_lefthand", "firstperson_righthand",
                        "thirdperson_lefthand", "thirdperson_righthand"),
                        hands.getAsJsonArray("when").asList().stream()
                                .map(v -> v.getAsString()).collect(Collectors.toSet()));
                assertEquals(id, idle, hands.getAsJsonObject("model"));
                var gui = kit.getAsJsonObject("fallback");
                if (slot.equals("basic")) {
                    icon(gui, "basic/" + hero, 256);
                } else {
                    String skill = art.getAsJsonObject("skillSlots").getAsJsonObject(hero).get(slot).getAsString();
                    String skillPath = hero + "/" + skill;
                    assertEquals(id, item("skill_icon/" + skillPath), gui);
                    icon(gui, "skill/" + skillPath, 256);
                }
            }
            icon(item("portrait/" + hero), "portrait/" + hero, 192);
            texture("gui/costume_portrait/" + hero, 192);
        }
    }

    @Test public void fallbackGeometryAndMaterialAreBoundForEverySkillAndImpact() throws IOException {
        var art = json(ROOT + "arena_art");
        var fx = json(ROOT + "v6_skill_effects");
        for (String hero : heroes(art)) {
            var skills = fx.getAsJsonObject("skills").getAsJsonObject(hero);
            var slots = art.getAsJsonObject("skillSlots").getAsJsonObject(hero);
            assertEquals(hero, Set.copyOf(KEYS), slots.keySet());
            var ids = KEYS.stream().map(slot -> slots.get(slot).getAsString()).collect(Collectors.toSet());
            assertEquals(hero, KEYS.size(), ids.size());
            assertEquals(hero, ids, skills.keySet());
            for (String key : ids) {
                String id = hero + "/" + key;
                String binding = art.getAsJsonObject("castBindings").getAsJsonObject(hero).get(key).getAsString();
                var cast = art.getAsJsonObject("castProfiles").getAsJsonObject(binding);
                var effect = skills.getAsJsonObject(key);
                assertEquals(id, cast.get("bounds"), effect.get("bounds"));
                var path = effect.get("selector").getAsString();
                assertEquals("fx/v6/" + id, path);
                assertEquals(id, item("fx/cast/" + id), item(path));
                var model = json(ROOT + "models/item/" + path);
                assertEquals("mobarena:item/" + path, item(path).get("model").getAsString());
                assertEquals("mobarena:item/fx/v6/" + hero, model.getAsJsonObject("textures").get("mat").getAsString());
                int boxes = model.getAsJsonArray("elements").size();
                assertTrue(id, boxes > 0 && boxes <= 64);
                if (effect.has("terminal")) item(effect.get("terminal").getAsString());
            }
            assertNotNull(ExpansionBindingsTest.class.getResource(ROOT + "textures/item/fx/v6/" + hero + ".png"));
            item("fx/v6/" + hero + "/chip");
            for (String part : List.of("body", "left", "right")) item("outfit/" + hero + "/" + part);
        }
    }
}
