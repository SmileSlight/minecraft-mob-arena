package dev.mobarena.fullmod.server;

import org.junit.Test;
import static org.junit.Assert.*;

/** No running world or renderer needed to verify proc selection and the contact fence. */
public class PassiveVisualsTest {
    @Test public void sourceAndStatusAreBothRequired() {
        assertTrue(PassiveVisuals.indicator("guardian", "guardian_prism_brand_v23"));
        assertTrue(PassiveVisuals.indicator("elder_guardian", "elder_mining_fatigue_v23"));
        assertTrue(PassiveVisuals.indicator("magma_cube", "magma_split_stasis_v19"));
        assertTrue(PassiveVisuals.indicator("stray", "stray_blight_v20"));
        assertTrue(PassiveVisuals.indicator("zombie_nautilus", "root"));
        assertFalse(PassiveVisuals.indicator("stray", "root"));
        assertFalse(PassiveVisuals.indicator("blaze", "ignite"));
        assertFalse(PassiveVisuals.indicator("wither_skeleton", "wither"));
        assertFalse(PassiveVisuals.indicator("ghast", "mr_break"));
    }

    @Test public void privateMarksAndAmbushReadinessStayWithTheirOwner() {
        assertTrue(PassiveVisuals.indicator("illusioner", "illusion_spear_v20"));
        assertTrue(PassiveVisuals.indicator("enderman", "enderman_offended_060"));
        assertTrue(PassiveVisuals.indicator("spider", "spider_ambush_v6"));
        assertTrue(PassiveVisuals.ownerOnly("enderman_offended_060", true));
        assertTrue(PassiveVisuals.ownerOnly("illusion_spear_v20", true));
        assertTrue(PassiveVisuals.ownerOnly("spider_ambush_v6", false));
        assertFalse(PassiveVisuals.ownerOnly("bogged_venom_v20", false));
        assertTrue(PassiveVisuals.statusOwnsProc("enderman", "gaze"));
        assertFalse(PassiveVisuals.statusOwnsProc("enderman", "rift_return"));
    }

    @Test public void activeSkillsCanAddRealStacksWithoutNotifyingUnrelatedPoisons() {
        assertTrue(PassiveVisuals.eligibleLayer("poison", false));
        assertTrue(PassiveVisuals.eligibleLayer("illusion_spear_v20", false));
        assertFalse(PassiveVisuals.eligibleLayer("root", false));
        assertTrue(PassiveVisuals.indicator("cave_spider", "poison"));
        assertFalse(PassiveVisuals.indicator("witch", "poison"));
        assertTrue(PassiveVisuals.indicator("bogged", "bogged_venom_v20"));
        assertTrue(PassiveVisuals.statusOwnsProc("cave_spider", "poison"));
    }

    @Test public void sensorAndCombatStacksUseOneConfirmedSource() {
        assertTrue(PassiveVisuals.indicator("warden", "sculk_echo"));
        assertTrue(PassiveVisuals.statusOwnsProc("warden", "vibration"));
        assertTrue(PassiveVisuals.indicator("charged_creeper", "volicreeper_storm_v20"));
        assertTrue(PassiveVisuals.statusOwnsProc("charged_creeper", "relentless_storm"));
        assertTrue(PassiveVisuals.indicator("skeleton_horse_rider", "skeleton_horse_rider_fracture"));
        assertTrue(PassiveVisuals.indicator("phantom", "phantom_blood_mark_v23"));
        assertTrue(PassiveVisuals.indicator("panda", "panda_tai_chi_v6"));
        assertTrue(PassiveVisuals.eligibleLayer("panda_tai_chi_v6", false));
        assertFalse(PassiveVisuals.eligibleLayer("panda_tai_chi_v6", true));
    }

    @Test public void wallAndTrailBuffsDoNotDuplicateCompanionStrikes() {
        assertTrue(PassiveVisuals.indicator("wither", "wither"));
        assertFalse(PassiveVisuals.indicator("wither_skeleton", "wither"));
        assertTrue(PassiveVisuals.eligibleLayer("wither", false));
        assertTrue(PassiveVisuals.indicator("zombie_horse", "haste"));
        assertTrue(PassiveVisuals.indicator("vex", "silence"));
        assertFalse(PassiveVisuals.showDamageProc("evoker", "passive", "passive", false));
        assertFalse(PassiveVisuals.showDamageProc("wither", "armor", "armor", false));
    }

    @Test public void silverfishStanceUsesActualBurrowAndNeverAPeriodicHasteRefresh() {
        assertTrue(PassiveVisuals.statusOwnsProc("silverfish", "hide"));
        assertFalse(PassiveVisuals.statusOwnsProc("silverfish", "gnaw"));
        assertFalse(PassiveVisuals.indicator("silverfish", "haste"));
    }

    @Test public void finaleReadinessIsPrivateAndNotSharedWithOtherHaste() {
        assertTrue(PassiveVisuals.indicator("pillager", "pillager_finale_stride"));
        assertTrue(PassiveVisuals.ownerOnly("pillager_finale_stride", false));
        assertFalse(PassiveVisuals.indicator("pillager", "haste"));
        assertFalse(PassiveVisuals.indicator("zombie_horse", "pillager_finale_stride"));
        assertTrue(PassiveVisuals.showDamageProc("ravager", "cracks", "cracks", false));
    }

    @Test public void bleedFuryAndExtraResourceTracksRespectTheOwningHero() {
        assertTrue(PassiveVisuals.indicator("vindicator", "vindicator_bleed_v23"));
        assertTrue(PassiveVisuals.indicator("vindicator", "vindicator_blood_fury_v23"));
        assertFalse(PassiveVisuals.indicator("hoglin", "vindicator_bleed_v23"));
        assertTrue(PassiveVisuals.auxiliary("piglin_brute", "anger_hurt"));
        assertTrue(PassiveVisuals.auxiliary("piglin_brute", "full_anger"));
        assertTrue(PassiveVisuals.auxiliary("piglin", "credit_return"));
        assertFalse(PassiveVisuals.auxiliary("piglin", "full_anger"));
        assertFalse(PassiveVisuals.showDamageProc("killer_rabbit", "belly", "belly", false));
        assertTrue(PassiveVisuals.showDamageProc("hoglin", "passive", "passive", false));
    }

    @Test public void undeadGrudgesRemainPrivateAndPulseOnlyOnConfirmedEffects() {
        assertTrue(PassiveVisuals.auxiliary("zombie", "rot_resilience"));
        assertFalse(PassiveVisuals.auxiliary("mutant_zombie", "rot_resilience"));
        assertTrue(PassiveVisuals.indicator("zoglin", "zoglin_bleed_v23"));
        assertFalse(PassiveVisuals.indicator("hoglin", "zoglin_bleed_v23"));
        String mark = "zombified_piglin_grudge";
        assertTrue(PassiveVisuals.indicator("zombified_piglin", mark));
        assertTrue(PassiveVisuals.ownerOnly(mark, true));
        assertTrue(PassiveVisuals.eligibleLayer(mark, false));
        assertFalse(PassiveVisuals.rose(mark, 1, 1));
        assertTrue(PassiveVisuals.statusOwnsProc("zombified_piglin", "feud"));
        assertTrue(PassiveVisuals.auxiliary("zombified_piglin", "feud_return"));
        assertTrue(PassiveVisuals.auxiliary("zombified_piglin", "feud_pursuit"));
    }

    @Test public void onlyLiveStackIncreasesCanPulse() {
        assertTrue(PassiveVisuals.rose("stray_blight_v20", 0, 1));
        assertTrue(PassiveVisuals.rose("stray_blight_v20", 2, 3));
        assertFalse(PassiveVisuals.rose("stray_blight_v20", 3, 3));
        assertFalse(PassiveVisuals.rose("elder_mining_fatigue_v23", 1, 1));
        assertFalse(PassiveVisuals.rose("elder_mining_fatigue_v23", 1, 0));
        assertTrue(PassiveVisuals.rose("guardian_prism_brand_v23", 1, 2));
        assertFalse(PassiveVisuals.rose("guardian_prism_brand_v23", 2, 3));
    }

    @Test public void onlyMissingLegacyAliasIsCanonicalized() {
        assertEquals("hearth", PassiveVisuals.impactId("magma_cube", "hearth", "passive", false));
        assertEquals("passive", PassiveVisuals.impactId("magma_cube", "hearth", "passive", true));
        assertEquals("passive", PassiveVisuals.impactId("wither_skeleton", "soot", "passive", false));
        assertEquals("splash", PassiveVisuals.impactId("magma_cube", "hearth", "splash", true));
        assertNull(PassiveVisuals.impactId("ghast", "return_to_sender", null, false));
    }

    @Test public void confirmedDamageKeepsDedicatedBurstsExclusive() {
        assertTrue(PassiveVisuals.showDamageProc("zombie_nautilus", "passive", "passive", false));
        assertTrue(PassiveVisuals.showDamageProc("ghast", "return_to_sender", "return_to_sender", false));
        assertFalse(PassiveVisuals.showDamageProc("ghast", "return_to_sender", "salvo", false));
        assertFalse(PassiveVisuals.showDamageProc("magma_cube", "hearth", "hearth", true));
        assertFalse(PassiveVisuals.showDamageProc("blaze", "cage", "cage", true));
        assertFalse(PassiveVisuals.showDamageProc("parched", "solar_tap", "solar_tap", false));
        assertFalse(PassiveVisuals.showDamageProc("stray", "frost_blight", "frost_blight", false));
        assertFalse(PassiveVisuals.showDamageProc("wither_skeleton", "soot", "soot", false));
    }

    @Test public void coalescesDamageAndRootButNeverTwoTargetsOrCasters() {
        for (int rate : new int[]{20,60,120}) {
            var first = new PassiveVisuals();
            int interval = rate / 5;
            assertTrue(first.admit("passive", 7, 100, interval));
            assertTrue(first.alreadySent("passive", 7, 100));
            assertFalse(first.alreadySent("passive", 8, 100));
            assertFalse(first.alreadySent("passive", 7, 101));
            assertFalse(first.admit("passive", 7, 100, interval));
            assertTrue(first.admit("passive", 8, 100, interval));
            assertTrue(new PassiveVisuals().admit("passive", 7, 100, interval));
            assertFalse(first.admit("passive", 7, 99 + interval, interval));
            assertTrue(first.admit("passive", 7, 100 + interval, interval));
            assertTrue(first.admit("passive", 7, 2, interval));
        }
    }
}
