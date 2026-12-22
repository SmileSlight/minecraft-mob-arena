package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.SunPrismRework.*;
import static org.junit.Assert.*;

public final class SunPrismReworkTest {
    private static JsonObject skill(String hero, String id) throws IOException {
        String path = "/data/mobarena/mobarena/professions/" + hero + ".json";
        try (var stream = SunPrismReworkTest.class.getResourceAsStream(path)) {
            assertNotNull(stream);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            return root.getAsJsonObject().getAsJsonObject("skills").getAsJsonObject(id);
        }
    }

    @Test public void changingTargetsScalesLinearlyAndRicochetUsesPreHitHealth() {
        assertEquals(.32, tapRatio(1), 1e-8);
        assertEquals(.64, tapRatio(18), 1e-8);
        assertEquals(.64, tapRatio(25), 1e-8);
        assertFalse(guaranteedRicochet(false, 35, 100));
        assertTrue(guaranteedRicochet(false, 34, 100));
        assertTrue(guaranteedRicochet(true, 95, 100));
        Vec3 heading = new Vec3(0, 0, 1);
        assertTrue(behind(new Vec3(1, 4, 3), heading));
        assertFalse(behind(new Vec3(.01, 0, -3), heading));
        assertFalse(behind(new Vec3(3, 0, 1), heading));
    }

    @Test public void barrageIncludesItsTelegraphAndAllTenWavesInsideOneChannel() throws IOException {
        JsonObject r = skill("parched", "solar_barrage");
        JsonObject area = r.getAsJsonObject("area");
        assertEquals(0, r.getAsJsonObject("presentation").get("castWindup").getAsInt());
        assertEquals(EngineClock.legacyTicksToEngine(area.get("duration").getAsInt()), channelDuration());
        assertEquals(EngineClock.legacyTicksToEngine(area.get("delay").getAsInt()), waveAt(0));
        for (int i = 1; i < 10; i++) assertTrue(waveAt(i) > waveAt(i - 1));
        assertTrue(waveAt(9) < channelDuration());
        assertTrue(waveAt(9) + EngineClock.legacyTicksToEngine(2) > channelDuration());
        Vec3 dir = new Vec3(0, 0, 1);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(3, 0, 10), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, new Vec3(4, 0, 10), 0));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, dir.scale(11.6), 0));
    }

    @Test public void hopUsesCameraRelativeKeysAndNormalizedDiagonal() {
        assertEquals(0, movement(0, 0, 90).length(), 1e-6);
        assertEquals(-1, movement(1, 0, 180).z, 1e-5);
        assertEquals(1, movement(0, -1, 180).x, 1e-5);
        assertEquals(-1, movement(1, 0, 90).x, 1e-5);
        assertEquals(1, movement(1, 0, -90).x, 1e-5);
        assertEquals(1, movement(1, -1, -90).length(), 1e-5);
    }

    @Test public void piercingSeveralCorpsesTransfersOneNewBladeAndAllExistingStacks() {
        int carry = bladeCount(bladeCount(1, 4), 6);
        assertEquals(11, carry);
        assertEquals(20, bladeCount(15, carry));
        assertEquals(0, rendDamage(94, 0, 100), 0);
        assertEquals(94, rendDamage(94, 1, 100), 0);
        assertEquals(94 + 10 * 37, rendDamage(94, carry, 100), 1e-8);
    }

    @Test public void eitherPartnerCanOpenAWindowButRepeatedSoloHitsNeverProc() {
        var mark = new Resonance();
        int window = EngineClock.legacyTicksToEngine(50);
        int cooldown = EngineClock.legacyTicksToEngine(120);
        assertFalse(mark.strike(true, 0));
        assertFalse(mark.strike(true, window - 1));
        assertTrue(mark.strike(false, window));
        assertFalse(mark.strike(true, window + 1));
        mark.unprime();
        assertFalse(mark.strike(false, window + cooldown - 1));
        assertTrue(mark.expired(window + cooldown));
        assertFalse(mark.strike(false, window + cooldown));
        assertTrue(mark.strike(true, window + cooldown + 1));
    }

    @Test public void expiredOrReboundPactsCannotTriggerFromAnOldHit() {
        var mark = new Resonance();
        assertFalse(mark.strike(false, 0));
        int window = EngineClock.legacyTicksToEngine(50);
        assertFalse(mark.strike(true, window));
        mark.unprime();
        assertFalse(mark.strike(false, window + 1));
        assertTrue(mark.strike(true, window + 2));
    }

    @Test public void shotsAndMirrorUseMatchingVisualTravelAndGameplayGeometry() throws IOException {
        var q = skill("illusioner", "pierce_prism").getAsJsonObject("area");
        var slug = skill("parched", "ricochet_slug").getAsJsonObject("area");
        var w = skill("illusioner", "mirror_sentinel");
        assertEquals(8, q.get("duration").getAsInt());
        assertEquals(.45, q.get("radius").getAsDouble(), 1e-8);
        assertEquals(6, slug.get("duration").getAsInt());
        assertEquals(.475, slug.get("radius").getAsDouble(), 1e-8);
        assertEquals("mirror_sentinel_patrol", w.getAsJsonArray("effects").get(0).getAsJsonObject().get("type").getAsString());
        var patrol = w.getAsJsonObject("area");
        assertEquals(36, patrol.get("duration").getAsInt());
        assertEquals(1.2, patrol.get("radius").getAsDouble(), 1e-8);
        assertEquals(14, patrol.get("length").getAsDouble(), 1e-8);
    }
}
