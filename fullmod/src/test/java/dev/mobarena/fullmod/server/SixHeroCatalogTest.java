package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.List;
import java.util.Set;
import org.junit.Test;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static org.junit.Assert.*;

/** Independent roster contract for the six replacements, including IDs used by saves and clips. */
public final class SixHeroCatalogTest {
    private record Kit(String hero, double range, int release, String passive,
                       String[] skills, int[] windup, int[] cost) {}

    private static final List<Kit> KITS = List.of(
            new Kit("stray", 7.5, 145, "frost_blight",
                    new String[]{"pierce_lance", "frost_overcharge", "icicle_hail", "permafrost_chain"},
                    new int[]{220, 110, 250, 280}, new int[]{24, 0, 22, 40}),
            new Kit("bogged", 7.2, 125, "bog_venom",
                    new String[]{"bog_ambush", "mire_flask", "toxic_expunge", "piercing_barrage"},
                    new int[]{140, 150, 180, 180}, new int[]{16, 20, 22, 38}),
            new Kit("parched", 7.4, 135, "solar_tap",
                    new String[]{"ricochet_slug", "mirage_strut", "vitrified_rain", "solar_barrage"},
                    new int[]{160, 100, 100, 200}, new int[]{20, 18, 24, 42}),
            new Kit("illusioner", 7, 120, "martial_poise",
                    new String[]{"pierce_prism", "mirror_sentinel", "phantom_rend", "magic_box_call"},
                    new int[]{180, 160, 160, 280}, new int[]{22, 16, 24, 45}),
            new Kit("creeper", 6.4, 160, "harmless_effigy",
                    new String[]{"terrify_hiss", "gunpowder_siphon", "phosphor_reap", "creeper_crowstorm"},
                    new int[]{260, 180, 250, 1350}, new int[]{22, 24, 20, 48}),
            new Kit("charged_creeper", 2.45, 165, "relentless_storm",
                    new String[]{"thundering_smash", "frenzied_maul", "sky_splitter", "stormbringer_leap"},
                    new int[]{120, 180, 240, 320}, new int[]{20, 16, 22, 45}));

    static JsonObject skill(String hero, String id) {
        var spell = ArenaCatalog.snapshot().skill(hero, id);
        assertNotNull(hero + "/" + id, spell);
        assertFalse(hero + "/" + id, spell.isEmpty());
        return spell;
    }

    static JsonObject payload(String hero, String id, String type) {
        var entries = arr(skill(hero, id), "effects").asList().stream().map(row -> row.getAsJsonObject())
                .filter(row -> type.equals(str(row, "type", "")) || type.equals(str(row, "key", ""))).toList();
        assertEquals(hero + "/" + id + "/" + type, 1, entries.size());
        return entries.getFirst();
    }

    @Test public void everyKitReplacesExactlyOnePassiveAndFourKeys() {
        var catalog = ArenaCatalog.snapshot();
        for (var kit : KITS) {
            var hero = catalog.hero(kit.hero);
            var weapon = obj(hero, "weapon");
            var resource = obj(hero, "resource");
            assertEquals(kit.hero, kit.range, catalog.stat(kit.hero, "attack_range", 1), 1e-6);
            assertEquals(kit.hero, kit.hero.equals("charged_creeper") ? "melee" : "ranged", str(weapon, "mode", ""));
            assertEquals(kit.hero, kit.release, FrameProfile.of(weapon).windupMs());
            assertEquals(kit.hero, "mana", str(resource, "type", ""));
            int expectedMax = switch (kit.hero) {
                case "creeper" -> 130;
                case "stray", "illusioner", "charged_creeper" -> 125;
                default -> 120;
            };
            assertEquals(kit.hero, expectedMax, integer(resource, "max", 0));
            assertEquals(kit.hero, integer(resource, "max", 0), integer(resource, "initial", -1));
            assertEquals(kit.hero, 5, obj(hero, "skills").size());
            assertEquals(kit.hero, kit.passive, str(hero, "passiveId", ""));
            var passive = skill(kit.hero, kit.passive);
            assertEquals(kit.hero, 0, integer(passive, "slot", -1));
            assertEquals(kit.hero, 4, integer(passive, "maxRank", 0));
            assertEquals(kit.hero, kit.hero.equals("creeper") ? "pulse" : "attack", str(passive, "trigger", ""));
            if (!kit.hero.equals("creeper")) assertTrue(kit.hero, bool(passive, "hostileTrigger", false));
            assertEquals(kit.hero, 0, integer(passive, "cost", -1));
            for (int slot = 0; slot < 4; slot++) {
                var id = kit.skills[slot];
                var spell = skill(kit.hero, id);
                var frame = FrameProfile.of(spell);
                assertEquals(id, "cast", str(spell, "trigger", ""));
                assertEquals(id, slot + 1, integer(spell, "slot", -1));
                assertEquals(id, kit.cost[slot], num(spell, "cost", -1), 0);
                int ranks = slot == 3 ? 3 : 5;
                assertEquals(id, ranks, SkillValues.learnedMaxRank(slot, spell));
                assertTrue(id, SkillValues.cooldownSeconds(spell, ranks) > 0);
                assertTrue(id, SkillValues.cooldownSeconds(spell, ranks) < SkillValues.cooldownSeconds(spell, 1));
                assertFalse(id, arr(spell, "effects").isEmpty());
                assertNotNull(id, frame);
                assertEquals(id, kit.windup[slot], frame.windupMs());
                assertEquals(id, EngineClock.msToTicks(kit.windup[slot]), frame.windupEngineTicks());
                assertTrue(id, frame.activeMs() > 0 && frame.animRecoveryMs() > frame.logicRecoveryMs());
                assertTrue(id, frame.logicRecoveryMs() > 0);
                if (Set.of("area", "charge").contains(frame.windupSource())) {
                    assertEquals(id, 0, SkillPresentation.castWindup(spell));
                }
                if (integer(obj(spell, "area"), "delay", 0) > 0)
                    assertEquals(id, 0, SkillPresentation.castWindup(spell));
            }
        }
    }

    @Test public void activeCooldownStartsFromBaseInsteadOfLegacyFreeRecasts() {
        for (var kit : KITS) {
            for (var id : kit.skills) {
                var spell = skill(kit.hero, id);
                assertEquals(id, id.equals("magic_box_call"), spell.has("recast"));
                assertEquals(id, id.equals("mirror_sentinel") || id.equals("mirage_strut") || id.equals("bog_ambush") ? 2 : 1,
                        SkillLifecycle.maxCharges(spell, 1));
                assertEquals(id, id.equals("pierce_lance"), spell.has("charge"));
            }
        }
    }
}
