package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.client.rig.AnimationClipLibrary;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.Test;

import static org.junit.Assert.*;

/** Checks the same selector names that BowCycle emits and their paired display transforms. */
public class ExpansionWeaponsTest {
    private static final List<String> BOWS = List.of("bogged", "parched", "illusioner");
    private static final List<String> ARMED = List.of("bogged","parched","illusioner","vindicator","vex",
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
                    if (BOWS.contains(hero) || hero.equals("vindicator")) {
                        var held = body.getAsJsonObject("display");
                        for (String hand : List.of("left","right")) {
                            var rotation = held.getAsJsonObject("thirdperson_" + hand + "hand").getAsJsonArray("rotation");
                            assertEquals(hand.equals("right") ? 90 : -90, rotation.get(1).getAsInt());
                            assertEquals(0, rotation.get(2).getAsInt());
                        }
                    }
                }
            }
        }
    }

    @Test public void rangedHeroesHaveNormalAndEmpoweredProjectileMeshes() throws IOException {
        for (String hero : ARMED) {
            if (hero.equals("vex") || hero.equals("vindicator")) continue;
            for (String variant : List.of("normal", "charged")) {
                String path = "basic_projectile/" + hero + "/" + variant;
                var item = resource("items/" + path).getAsJsonObject("model");
                assertEquals("mobarena:item/" + path, item.get("model").getAsString());
                assertFalse(model(item, hero).has("display"));
            }
        }
    }

    @Test public void heldShotKeepsTheArrowOnTheStringUntilRelease() {
        var charge = AnimationClipLibrary.get("parched/q_charge");
        assertNotNull(charge);
        int[] samples = {0, 156, 408, 806};
        for (int i = 0; i < samples.length; i++) assertEquals(i, BowCycle.skillFrame(charge, samples[i]));
        assertEquals(3, BowCycle.skillFrame(charge, 1300));
        assertEquals(3, BowCycle.skillFrame(charge, 1800));
        assertEquals(-1, BowCycle.skillFrame(charge, -1));
    }

    @Test public void archerReleasesRemoveTheArrowOnlyAtTheAuthoredContact() throws IOException {
        var shots = Set.of("bogged/q", "parched/q", "parched/r", "illusioner/q");
        for (String hero : BOWS) for (String slot : List.of("q","w","e","r")) {
            String name = hero + "/" + slot;
            var first = resource("animations/" + name).getAsJsonArray("notifies").get(0).getAsJsonObject();
            boolean bow = "SOCKET_VFX".equals(first.get("type").getAsString())
                    && "socket=LeftHandSocket".equals(first.get("payload").getAsString());
            assertEquals(name, shots.contains(name), bow);
            var clip = AnimationClipLibrary.get(name);
            assertNotNull(name, clip);
            if (!bow) {
                assertEquals(name, -1, BowCycle.skillFrame(clip, clip.durationMs() * .5));
                assertTrue(name, clip.notifies().stream().noneMatch(n -> n.payload().equals("socket=LeftHandSocket")));
                continue;
            }
            double release = resource("action_profiles/" + hero).getAsJsonObject(slot).get("contactMs").getAsDouble();
            assertEquals(name, release, clip.notifies().getFirst().timeMs(), 0);
            assertEquals(name, 3, BowCycle.skillFrame(clip, release - .01));
            assertEquals(name, 4, BowCycle.skillFrame(clip, release));
            assertEquals(-1, BowCycle.castFrame(-1, release));
            assertEquals(1, BowCycle.castFrame(release*.25, release));
            assertEquals(2, BowCycle.castFrame(release*.54, release));
            assertEquals(3, BowCycle.castFrame(release*.82, release));
            assertEquals(3, BowCycle.castFrame(release-.01, release));
            assertEquals(4, BowCycle.castFrame(release, release));
            assertEquals(5, BowCycle.castFrame(release+100, release));
            assertEquals(-1, BowCycle.castFrame(release+140, release));
        }
    }
}
