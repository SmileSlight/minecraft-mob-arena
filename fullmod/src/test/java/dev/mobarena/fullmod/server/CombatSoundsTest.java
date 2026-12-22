package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.*;

public final class CombatSoundsTest {
    private static JsonObject read(String file) throws IOException {
        try (var stream = CombatSoundsTest.class.getResourceAsStream("/" + file + ".json")) {
            assertNotNull(file, stream);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void everyConfiguredStageResolvesToItsOwnRegisteredVorbisClip() throws IOException {
        var names = read("data/mobarena/mobarena/catalog/default").getAsJsonObject("professions").keySet();
        var registry = read("assets/mobarena/sounds");
        Set<String> events = new HashSet<>(), files = new HashSet<>();
        int active = 0, passive = 0;
        for (String hero : names) {
            var data = read("data/mobarena/mobarena/professions/" + hero);
            var sounds = data.getAsJsonObject("sounds");
            assertTrue(hero, sounds.keySet().containsAll(Set.of("windup", "release", "hit", "crit", "cancel", "kill", "hurt")));
            if (sounds.has("passive_proc")) passive++;
            for (String phase : sounds.keySet()) {
                var cue = CombatSounds.resolve(data, null, phase);
                assertNotNull(hero + "/" + phase, cue);
                assertEquals(sounds.get(phase).getAsString(), cue.sound());
                assertTrue(cue.sound(), cue.sound().startsWith("mobarena:" + hero + "."));
                assertTrue(cue.sound(), events.add(cue.sound()));
            }
            for (var entry : data.getAsJsonObject("skills").entrySet()) {
                var action = entry.getValue().getAsJsonObject();
                if (!action.has("sounds")) continue;
                var bindings = action.getAsJsonObject("sounds");
                String id = hero + "/" + entry.getKey();
                assertTrue(id, CombatSounds.custom(action, "release"));
                active++;
                for (String phase : bindings.keySet()) {
                    assertTrue(id, Set.of("windup", "release", "loop", "impact", "hit", "end").contains(phase));
                    var cue = CombatSounds.resolve(data, action, phase);
                    assertNotNull(id + "/" + phase, cue);
                    assertEquals(bindings.get(phase).getAsString(), cue.sound());
                    assertTrue(cue.sound(), cue.sound().startsWith("mobarena:" + hero + "."));
                    assertTrue(cue.sound(), events.add(cue.sound()));
                }
                assertEquals(sounds.get("cancel").getAsString(), CombatSounds.resolve(data, action, "cancel").sound());
                if (!bindings.has("loop")) assertNull(id, CombatSounds.resolve(data, action, "loop"));
                if (!bindings.has("windup")) assertNull(id, CombatSounds.resolve(data, action, "windup"));
            }
        }
        assertEquals(52, names.size());
        assertEquals(218, active);
        assertEquals(7, passive);
        assertEquals(1153, events.size());
        var aliases = Set.of("cast.bee_wing_frenzy_hiss", "hit.stinger_pierce_snap",
                "sub.honeycomb_warm_chord", "cue.honeycomb_ward_chime");
        // A removed skill must not leave its old sound event in the bank.
        for (String event : registry.keySet()) {
            if (!aliases.contains(event)) assertTrue(event, events.contains("mobarena:" + event));
        }
        for (String event : events) {
            String key = event.substring("mobarena:".length());
            var registered = registry.getAsJsonObject(key);
            assertNotNull(key, registered);
            var variants = registered.getAsJsonArray("sounds");
            assertEquals(key, key.endsWith(".basic.release") || key.endsWith(".basic.hit") ? 2 : 1, variants.size());
            for (var variant : variants) {
                String path = variant.getAsString();
                assertTrue(key, path.startsWith("mobarena:hero/" + key.substring(0, key.indexOf('.')) + "/"));
                assertTrue(path, files.add(path));
                String file = "/assets/mobarena/sounds/" + path.substring("mobarena:".length()) + ".ogg";
                try (var in = CombatSoundsTest.class.getResourceAsStream(file)) {
                    assertNotNull(file, in);
                    byte[] header = in.readNBytes(48);
                    assertEquals(file, 48, header.length);
                    assertEquals(file, "OggS", new String(header, 0, 4, StandardCharsets.US_ASCII));
                    int packet = 27 + Byte.toUnsignedInt(header[26]);
                    assertEquals(file, "vorbis", new String(header, packet + 1, 6, StandardCharsets.US_ASCII));
                    assertEquals(file, 1, header[packet + 11]); // Positional playback requires mono.
                    assertEquals(file, 44100, ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(packet + 12));
                }
            }
        }
        assertEquals(1257, files.size());
    }

    @Test public void roomClockDeduplicatesAreaHitsWithoutMutingOtherVoices() {
        CombatSounds.reset();
        try {
            assertTrue(CombatSounds.allow(12, "skill", "hit", 1));
            assertFalse(CombatSounds.allow(12, "skill", "hit", 1));
            assertTrue(CombatSounds.allow(13, "skill", "hit", 1));
            assertTrue(CombatSounds.allow(12, "other", "hit", 1));
            assertTrue(CombatSounds.allow(12, "skill", "hit", 1 + EngineClock.msToTicks(65)));
            assertTrue(CombatSounds.allow(12, "bed", "loop", 31));
            assertFalse(CombatSounds.allow(12, "bed", "loop", 30 + EngineClock.msToTicks(650)));
            assertTrue(CombatSounds.allow(12, "bed", "loop", 31 + EngineClock.msToTicks(650)));
            assertTrue(CombatSounds.allow(12, "bed", "loop", 0)); // Fresh room clock.
        } finally {
            CombatSounds.reset();
        }
    }

    @Test public void legacySoundObjectsAndExplicitSilenceStillWork() {
        JsonObject hero = JsonParser.parseString("""
                {"sounds":{"release":{"sound":"minecraft:entity.arrow.shoot","volume":0.3,"pitch":1.25}}}
                """).getAsJsonObject();
        var cue = CombatSounds.resolve(hero, null, "release");
        assertEquals("minecraft:entity.arrow.shoot", cue.sound());
        assertEquals(.3f, cue.volume(), .001);
        assertEquals(1.25f, cue.pitch(), .001);
        var action = JsonParser.parseString("""
                {"sounds":{"windup":"","cast":"minecraft:block.beacon.power_select"}}
                """).getAsJsonObject();
        assertNull(CombatSounds.resolve(hero, action, "windup"));
        assertEquals("minecraft:block.beacon.power_select", CombatSounds.resolve(hero, action, "release").sound());
        assertNull(CombatSounds.resolve(hero, action, "end"));
    }
}
