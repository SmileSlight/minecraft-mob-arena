package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroCatalogTest.*;
import static org.junit.Assert.*;

public final class CreeperReworkTest {
    @Test public void fearAndDrainUseCurrentAndMissingHealthAtDifferentMoments() {
        var hiss = skill("creeper", "terrify_hiss");
        assertTrue(TargetCastRules.pointTarget(hiss));
        assertEquals(7.2, num(hiss, "targetRange", 0), .001);
        var strike = payload("creeper", "terrify_hiss", "terrify_hiss_strike");
        double base = DataJson.ranked(strike, 5, 0, 100);
        assertEquals(172, base, .001);
        assertEquals(237, TerrorStormRework.hissDamage(base, 1000, false), .001);
        assertEquals(414.75, TerrorStormRework.hissDamage(base, 1000, true), .001);

        var drain = skill("creeper", "gunpowder_siphon");
        assertEquals(2000, FrameProfile.of(drain).activeMs());
        assertTrue(TargetCastRules.previewSelf(drain));
        var siphon = payload("creeper", "gunpowder_siphon", "gunpowder_siphon_drain");
        assertEquals(5.5, num(siphon, "radius", 0), .001);
        double tick = DataJson.ranked(siphon, 5, 0, 100);
        for (int pulse = 1; pulse <= 5; pulse++)
            assertEquals(pulse == 5 ? 182 : 82, TerrorStormRework.drainDamage(tick, 1000, pulse), .001);
    }

    @Test public void reapingSilencesOnlyTheCoreAndCreatesOneEffigy() {
        var spell = skill("creeper", "phosphor_reap");
        var area = obj(spell, "area");
        assertEquals("once", str(area, "hit", ""));
        assertEquals("ellipse", str(area, "shape", ""));
        assertEquals(7.5, num(area, "range", 0), .001);
        var dir = new Vec3(1, 0, 0);
        var edge = new Vec3(0, 0, 2.6);
        assertTrue(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, edge, .65));
        assertFalse(PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, dir, edge.add(0, 0, .01), .65));
        assertFalse(TerrorStormRework.inReapCore(edge, Vec3.ZERO));
        assertTrue(TerrorStormRework.inReapCore(dir.scale(1.25), Vec3.ZERO));
        assertEquals(.30, num(payload("creeper", "phosphor_reap", "slow"), "amount", 0), .001);
        var silence = payload("creeper", "phosphor_reap", "silence");
        assertEquals("creeper_reap_core", str(silence, "type", ""));
        assertEquals(17, integer(silence, "duration", 0));
        var effigy = payload("creeper", "phosphor_reap", "creeper_effigy_fear");
        assertEquals("self", str(effigy, "target", ""));
    }

    private static JsonObject groundCast(String hero, String id, String type, double range, double radius) {
        var spell = skill(hero, id);
        assertTrue(id, TerrorStormRework.ownsField(id));
        assertTrue(id, TargetCastRules.groundPoint(spell));
        var area = obj(spell, "area");
        assertEquals(id, range, num(area, "range", 0), .001);
        assertEquals(id, radius, num(area, "radius", 0), .001);
        var effect = payload(hero, id, type);
        assertEquals(id, "self", str(effect, "target", ""));
        assertEquals(id, radius, num(effect, "radius", 0), .001);
        assertFalse(id, spell.has("travel"));
        return effect;
    }

    @Test public void channelAndLeapKeepTheirOwnLandingClocksAndCrossWallsOnlyOnUltimates() {
        var storm = groundCast("creeper", "creeper_crowstorm", "creeper_crowstorm_ambush", 7.5, 4.8);
        var leap = groundCast("charged_creeper", "stormbringer_leap", "stormbringer_leap", 6.8, 5);
        assertEquals(112, DataJson.ranked(storm, 3, 100, 100), .001);
        assertEquals(390, DataJson.ranked(leap, 3, 100, 100), .001);
        var channel = skill("creeper", "creeper_crowstorm");
        assertTrue(TargetCastRules.groundVault(channel));
        assertEquals(27, SkillPresentation.castWindup(channel));
        assertTrue(TargetCastRules.groundVault(skill("charged_creeper", "stormbringer_leap")));
        var bolt = groundCast("charged_creeper", "sky_splitter", "sky_splitter_bolt", 8.5, 3.4);
        var sky = skill("charged_creeper", "sky_splitter");
        assertFalse(TargetCastRules.groundVault(sky));
        assertEquals(28, integer(obj(sky, "area"), "delay", 0));
        assertEquals(0, SkillPresentation.castWindup(sky));
        assertEquals(188, DataJson.ranked(bolt, 5, 100, 100), .001);
    }

    @Test public void maulNeedsAnEnemyButStormRushDoesNot() {
        assertTrue(TargetCastRules.instantSelf(skill("charged_creeper", "thundering_smash")));
        var bite = skill("charged_creeper", "frenzied_maul");
        assertTrue(TargetCastRules.pointTarget(bite));
        assertEquals(3.6, num(bite, "targetRange", 0), .001);
        var hit = payload("charged_creeper", "frenzied_maul", "frenzied_thunder_maul");
        assertEquals("enemy", str(hit, "target", ""));
        assertEquals(194, DataJson.ranked(hit, 5, 100, 0), .001);
        assertEquals(.035, num(obj(hit, "scaling"), "ownerMaxHealth", 0), .0001);
        var passive = payload("charged_creeper", "relentless_storm", "volicreeper_storm_v20");
        assertEquals(.05, num(passive, "amount", 0), .001);
        assertEquals(110, integer(passive, "duration", 0));
    }
}
