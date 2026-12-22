package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.DataJson;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.PlanarGeometry;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroCatalogTest.*;
import static org.junit.Assert.*;

public final class MarksmanReworkTest {
    private static boolean contact(JsonObject area, double along, double side) {
        return PlanarGeometry.inside(area, Vec3.ZERO, Vec3.ZERO, new Vec3(1,0,0), new Vec3(along,0,side), 0);
    }

    @Test public void iceLanceGainsRangeAndWidthWithoutScalingItsDamageTwice() {
        var lance = skill("stray", "pierce_lance");
        var charge = obj(lance, "charge");
        assertEquals(23, integer(charge, "maxTicks", 0));
        assertEquals(4, integer(charge, "minTicks", 0));
        assertFalse(bool(charge, "scaleDamage", true));
        assertFalse(bool(charge, "scaleRadius", true));
        double low = num(charge, "minMultiplier", 1), high = num(charge, "maxMultiplier", 1);
        assertTrue(high > low);
        for (double progress : new double[]{0, .5, 1}) {
            double strength = low + progress * (high - low);
            var area = SkillShapeGeometry.resolveArea(lance, strength);
            double length = 7.2 + progress * 9.3, width = .95 + progress * .30;
            assertEquals(length, num(area, "length", 0), .001);
            assertEquals(width, num(area, "width", 0), .001);
            assertEquals(width / 2, num(area, "radius", 0), .001);
            assertTrue(contact(area, length, width / 2));
            assertFalse(contact(area, length + .01, 0));
            assertFalse(contact(area, length / 2, width / 2 + .01));
            assertEquals(4 + (int)(6 * progress), SkillShapeGeometry.travelTicks(lance, strength, -1));
        }
        var hit = payload("stray", "pierce_lance", "physical");
        assertEquals(316, DataJson.ranked(hit, 5, 100, 100), 1e-6);
        var chain = payload("stray", "permafrost_chain", "frost_tendril_spread");
        assertEquals(10.5, num(chain, "length", 0), 0);
        assertEquals(4.8, num(chain, "radius", 0), 0);
        assertEquals(372, DataJson.ranked(chain, 3, 100, 100), 1e-6);
        assertTrue(bool(obj(skill("stray", "permafrost_chain"), "area"), "consumeOnHit", false));
    }

    @Test public void frostAndPoisonFieldsDoNotRepayTheirLandingBurstOnEachPulse() {
        for (var name : new String[]{"stray", "bogged"}) {
            String id = name.equals("stray") ? "icicle_hail" : "mire_flask";
            var area = obj(skill(name, id), "area");
            var damage = payload(name, id, "damage");
            var slow = payload(name, id, "slow");
            assertEquals("ground", str(area, "anchor", ""));
            assertEquals("repeat", str(area, "hit", ""));
            assertEquals(20, integer(area, "every", 0));
            assertEquals(name.equals("stray") ? .32 : .36, num(slow, "amount", 0), .001);
            long born = 3_000_000_000L;
            long first = born + EngineClock.legacyTicksToEngine(integer(area, "delay", 0));
            long last = born + EngineClock.legacyTicksToEngine(SkillShapeGeometry.lastFieldPulse(area));
            assertEquals(EngineClock.legacyTicksToEngine(60), last - first);
            assertFalse(FrostVenomRework.skipPulse(id, damage, first, born, area));
            assertTrue(FrostVenomRework.skipPulse(id, damage, last, born, area));
            assertFalse(FrostVenomRework.skipPulse(id, slow, last, born, area));
        }
        var overcharge = payload("stray", "frost_overcharge", "frost_overcharge_buff");
        assertEquals(34, DataJson.ranked(overcharge, 5, 0, 0), .001);
        assertEquals(70, integer(payload("stray", "icicle_hail", "grievous"), "duration", 0));
        assertEquals(.48, num(payload("bogged", "bog_ambush", "ambush_stealth_steroid"), "amount", 0), .001);
        assertEquals(9, num(payload("bogged", "toxic_expunge", "toxic_expunge_v20"), "radius", 0), 0);
        var barrage = payload("bogged", "piercing_barrage", "piercing_barrage_buff");
        assertEquals(110, integer(barrage, "duration", 0));
        assertEquals(54, DataJson.ranked(barrage, 3, 0, 0), 0);
    }

    @Test public void pairedPistolsHaveSeparateRicochetRainAndBarrageGeometry() {
        var slug = payload("parched", "ricochet_slug", "ricochet_slug_shot");
        assertEquals(8, num(slug, "length", 0), 0);
        assertEquals(5, num(slug, "radius", 0), 0);
        assertEquals(261, DataJson.ranked(slug, 5, 100, 0), .001);
        assertEquals(.48, num(payload("parched", "mirage_strut", "mirage_strut_boost"), "amount", 0), .001);
        var rain = obj(skill("parched", "vitrified_rain"), "area");
        assertEquals(12, integer(rain, "every", 0));
        assertEquals(40, SkillShapeGeometry.lastFieldPulse(rain));
        assertEquals(.38, num(payload("parched", "vitrified_rain", "slow"), "amount", 0), .001);
        assertEquals(11, num(payload("parched", "vitrified_rain", "armor_break"), "amount", 0), .001);
        var burst = skill("parched", "solar_barrage");
        var timing = FrameProfile.of(burst);
        assertEquals(2800, timing.windupMs() + timing.activeMs());
        assertEquals(200, timing.windupMs());
        assertEquals(2600, timing.activeMs());
        var area = obj(burst, "area");
        assertTrue(contact(area, 11.5, 0));
        assertFalse(contact(area, 11.51, 0));
        assertTrue(contact(area, 5, 5 * Math.tan(Math.toRadians(18.99))));
        assertFalse(contact(area, 5, 5 * Math.tan(Math.toRadians(19.01))));
        var wave = payload("parched", "solar_barrage", "solar_cone_barrage");
        assertEquals(38, num(wave, "angle", 0), 0);
        assertEquals(108, DataJson.ranked(wave, 3, 100, 0), .001);
    }

    @Test public void prismSentinelsRechargeInOrderInsteadOfSwappingTheCaster() {
        var strike = payload("illusioner", "pierce_prism", "pierce_stack_transfer");
        assertEquals(11.5, num(strike, "length", 0), 0);
        assertEquals(293, DataJson.ranked(strike, 5, 100, 0), .001);
        String id = "mirror_sentinel";
        var sentinel = skill("illusioner", id);
        assertFalse(SkillLifecycle.prepareLinkedRecast(sentinel.deepCopy()));
        assertEquals(14, num(obj(sentinel, "area"), "length", 0), 0);
        var life = new SkillLifecycle();
        long start = 3_000_000_000L, period = EngineClock.secondsToTicks(17);
        life.accepted(id, sentinel, start, false);
        life.accepted(id, sentinel, start + 1, false);
        assertEquals(0, life.charges(id, sentinel, start + period - 1));
        assertEquals(1, life.charges(id, sentinel, start + period));
        assertEquals(2, life.charges(id, sentinel, start + 2 * period));
        var rend = payload("illusioner", "phantom_rend", "phantom_rend_rip");
        assertEquals(9.5, num(rend, "radius", 0), 0);
        assertEquals(150, DataJson.ranked(rend, 5, 100, 0), .001);
        var box = payload("illusioner", "magic_box_call", "magic_box_fate_call");
        assertEquals(342, DataJson.ranked(box, 3, 100, 100), .001);
        assertEquals("self", str(box, "target", ""));
    }
}
