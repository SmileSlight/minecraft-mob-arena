package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.engine.EngineClock;
import org.junit.Test;

import static dev.mobarena.fullmod.server.SixHeroCatalogTest.skill;
import static dev.mobarena.fullmod.server.SunPrismRework.MirrorAction.*;
import static org.junit.Assert.*;

public final class SixHeroSettlementTest {
    @Test public void anInterceptedSlugCannotAlsoHitAPlannedPrismOrWall() {
        assertFalse(SunPrismRework.refracts(true, false, true));
        assertFalse(SunPrismRework.refracts(true, true, false));
        assertFalse(SunPrismRework.refracts(false, false, false));
        assertTrue(SunPrismRework.refracts(false, false, true));
        assertTrue(SunPrismRework.refracts(false, true, false));
    }

    @Test public void mirrorSwapCannotReplayTheOpenerWhenItsWindupOutlastsTheClones() {
        String id = "magic_box_call";
        var spell = skill("illusioner", id);
        var lifecycle = new SkillLifecycle();
        long start = 3_000_000_000L;
        lifecycle.accepted(id, spell, start, false, false);
        var window = lifecycle.recastState(id, start);
        assertNotNull(window);
        assertEquals(SUMMON, SunPrismRework.mirrorAction(window, false));
        long press = window.until() - 1;
        assertTrue(lifecycle.recast(id, press));
        long release = press + EngineClock.legacyTicksToEngine(6);
        lifecycle.accepted(id, spell, release, false, true);
        assertFalse(lifecycle.recast(id, release));
        assertEquals(EXPIRED, SunPrismRework.mirrorAction(lifecycle.recastState(id, release), false));
        assertEquals(SWAP, SunPrismRework.mirrorAction(null, true));
    }

    @Test public void rendCanOnlyReimburseTheConfiguredManaCost() {
        var spell = skill("illusioner", "phantom_rend").deepCopy();
        assertEquals(24, SunPrismRework.rendRefund(spell, false), 0);
        assertEquals(0, SunPrismRework.rendRefund(spell, true), 0);
        spell.addProperty("cost", 12);
        assertEquals(12, SunPrismRework.rendRefund(spell, false), 0);
    }
}
