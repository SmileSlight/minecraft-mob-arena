package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.SkillValues;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static dev.mobarena.fullmod.data.DataJson.*;
import static org.junit.Assert.*;

public final class FrostStepTest {
    private static final String STATUS = "stray_frost_step";
    private static final Vec3 EYE = new Vec3(0, 11, 0);

    private static JsonObject json(String path) throws IOException {
        try (var in = FrostStepTest.class.getResourceAsStream(path)) {
            assertNotNull(path, in);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test public void preexistingControlOrOwnFrostGrantsEnergyAndStrideOnAnyGround() throws IOException {
        var hero = json("/data/mobarena/mobarena/professions/stray.json");
        var skills = obj(hero, "skills");
        var passive = obj(skills, "rime");
        assertTrue(bool(hero, "earlyOffensiveHit", false));
        assertEquals("offensive_hit", str(passive, "trigger", ""));
        assertTrue(bool(passive, "hostileTrigger", false));
        assertFalse(skills.toString().contains("surface_tag"));
        var gate = obj(passive, "condition");
        assertEquals("any", str(gate, "type", ""));
        var allowed = new HashSet<String>();
        for (var entry : array(gate, "children")) {
            var rule = entry.getAsJsonObject();
            boolean ownFrost = str(rule, "key", "").equals("stray_frost_v19");
            assertEquals(ownFrost ? "owned_buff" : "buff", str(rule, "type", ""));
            assertEquals("target", str(rule, "subject", ""));
            allowed.add(str(rule, "key", ""));
        }
        assertEquals(Set.of("slow", "grounded", "root", "stray_frost_v19"), allowed);
        for (var id : List.of("fletch", "snowshoe", "thaw")) {
            // The offensive hit runs at the first damaging effect, before adding new control.
            var skill = obj(skills, id);
            if (id.equals("snowshoe")) {
                assertEquals("dash", str(array(skill, "effects").get(0).getAsJsonObject(), "type", ""));
                skill = obj(skill, "motionEffect");
                assertEquals("path", str(skill, "anchor", ""));
            }
            var first = array(skill, "effects").get(0).getAsJsonObject();
            assertEquals(id, "damage", str(first, "type", ""));
            var mark = array(skill, "effects").get(1).getAsJsonObject();
            assertEquals("stray_frost_v19", str(mark, "key", ""));
            assertEquals(id.equals("fletch") ? 2 : 1, integer(mark, "stacks", 1));
        }
        var rewards = array(passive, "effects");
        assertEquals(2, rewards.size());
        var energy = rewards.get(0).getAsJsonObject();
        var step = rewards.get(1).getAsJsonObject();
        assertEquals("resource", str(energy, "type", ""));
        assertEquals(STATUS, str(step, "key", ""));
        assertEquals(25, integer(step, "duration", 0));
        for (int rank = 1; rank <= 4; rank++) {
            assertEquals(7 + rank, SkillValues.baseMagnitude(hero, "stray", "rime", energy, rank), 1e-6);
            assertEquals(.18 + .02 * rank, SkillValues.baseMagnitude(hero, "stray", "rime", step, rank), 1e-6);
            assertEquals(2, SkillValues.cooldownSeconds(passive, rank), 0);
        }
    }

    @Test public void separateSpeedLeaseHasAnIconAndFollowsTheArchersFeet() throws IOException {
        var buff = json("/data/mobarena/mobarena/statuses/" + STATUS + ".json");
        assertEquals("haste", str(buff, "mechanic", ""));
        assertEquals(1, integer(buff, "maxStacks", 0));
        String assets = "/assets/mobarena/";
        var scenes = json(assets + "native_skill_scenes.json");
        assertEquals("ground", str(obj(obj(scenes, "statuses"), STATUS), "placement", ""));
        var item = json(assets + "items/status_icon/" + STATUS + ".json");
        assertEquals("mobarena:item/skill/stray/rime", str(obj(item, "model"), "model", ""));
        assertNotNull(getClass().getResource(assets + "textures/item/skill/stray/rime.png"));
    }

    @Test public void frostFollowsRetreatEvenWhileAimingForwardAndFadesWithTheBuff() {
        var g = new GpuSkillFx.Geometry(EYE);
        var forward = new Vec3(0, 0, 1);
        for (var movement : List.of(Vec3.ZERO, new Vec3(0, 0, -.07))) {
            g.quads.clear();
            FrostStepVisuals.draw(g, Vec3.ZERO, forward, movement, 8, 1);
            assertTrue(g.quads.size() >= 24 && g.quads.size() <= 40);
            double min = 0, max = 0;
            for (var q : g.quads) for (var v : List.of(q.a(), q.b(), q.c(), q.d())) {
                Vec3 point = EYE.add(v.x(), v.y(), v.z());
                assertTrue(point.y >= 0 && point.y < .8);
                min = Math.min(min, point.z);
                max = Math.max(max, point.z);
            }
            if (movement.lengthSqr() == 0) assertTrue(min < -.3 && min > -.7);
            else assertTrue(min >= -.15 && max > 1);
        }
        g.quads.clear();
        FrostStepVisuals.draw(g, Vec3.ZERO, forward, forward, 25, 0);
        assertTrue(g.quads.isEmpty());
        g.limit = 4;
        FrostStepVisuals.draw(g, Vec3.ZERO, forward, forward, 3, 1);
        assertEquals(4, g.quads.size());
    }
}
