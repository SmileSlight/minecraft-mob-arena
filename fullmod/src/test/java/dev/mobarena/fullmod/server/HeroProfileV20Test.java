package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.server.HeroProfile.Entry;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

public class HeroProfileV20Test {
    private static final Progression BUILD = new Progression(11, 123, List.of(4, 3, 2, 2));

    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static HeroProfile load(HeroProfile profile, boolean legacy) {
        var encoded = HeroProfile.CODEC.encodeStart(JsonOps.INSTANCE, profile).getOrThrow().getAsJsonObject();
        if (legacy) encoded.remove("v20_skills");
        return HeroProfile.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
    }

    @Test public void oldBuildsAndTrainingSnapshotKeepEachSlotsProgressAcrossHeroSwitches() {
        var entries = new HashMap<String, Entry>();
        var old = new Entry(BUILD, 0, List.of(100L, 200L, 300L, 400L),
                Map.of("spark", 101L, "@windup/defuse", 305L, "fuse", 500L));
        entries.put("creeper", old);
        entries.put("charged_creeper", old);
        entries.put("stray", new Entry(BUILD, 20, HeroProfile.READY, Map.of("thaw", 450L)));
        entries.put("parched", new Entry(BUILD, 10, List.of(0L, 0L, 305L, 0L)));
        entries.put("skeleton", old);
        var loaded = load(new HeroProfile("creeper", entries, List.of(), 6, Optional.of(old), true), true);
        assertEquals("creeper", loaded.hero());
        assertEquals(6, loaded.originalSlot());
        assertTrue(loaded.skillTonic());
        assertEquals(BUILD, loaded.reconcile().build());
        assertEquals(loaded.entry(), loaded.beforeTraining().orElseThrow());
        assertEquals(BUILD, loaded.restoreTraining().build());
        assertEquals(Map.of("terrify_hiss", 101L, "gunpowder_siphon", 200L, "phosphor_reap", 300L,
                "creeper_crowstorm", 400L, "@windup/phosphor_reap", 305L), loaded.entry().skillCooldowns());
        assertEquals(List.of(101L, 200L, 300L, 400L), loaded.entry().cooldowns());
        assertEquals(old, loaded.entries().get("skeleton"));
        assertEquals(Long.valueOf(101), loaded.entries().get("charged_creeper").skillCooldowns().get("thundering_smash"));
        assertEquals(Map.of("permafrost_chain", 450L), loaded.choose("stray").entry().skillCooldowns());
        assertEquals(Map.of("vitrified_rain", 305L), loaded.choose("parched").entry().skillCooldowns());
        assertTrue(loaded.entry().energy() > 0);
        var spent = loaded.restoreTraining().combat(12, loaded.entry().cooldowns(), loaded.entry().skillCooldowns());
        assertEquals(spent, load(spent, false));
    }

    @Test public void changingChargeModelsDoesNotBypassLocksOrLoseAvailableCasts() {
        var spent = new Entry(BUILD, 0, HeroProfile.READY,
                Map.of("@charge/w/0", 300L, "@charge/w/1", 600L, "@charge/w/2", 900L));
        var partial = new Entry(BUILD, 0, HeroProfile.READY, Map.of("@charge/w/0", 300L, "@charge/w/1", 600L));
        var illusioner = new Entry(BUILD, 25, HeroProfile.READY, Map.of("w", 210L, "e", 320L));
        var loaded = load(new HeroProfile("bogged", Map.of("bogged", spent, "illusioner", illusioner),
                List.of(), 0, Optional.of(partial)), true);
        assertEquals(Map.of("mire_flask", 300L), loaded.entry().skillCooldowns());
        assertEquals(Long.valueOf(300), loaded.entry().cooldowns().get(1));
        assertTrue(loaded.restoreTraining().entry().skillCooldowns().isEmpty());
        var mirror = loaded.choose("illusioner").entry();
        assertEquals(25, mirror.energy(), 0);
        assertEquals(Long.valueOf(320), mirror.skillCooldowns().get("phantom_rend"));
        var skills = ArenaCatalog.snapshot().skills("illusioner");
        var saved = new JsonObject();
        mirror.skillCooldowns().forEach(saved::addProperty);
        var lifecycle = new SkillLifecycle();
        lifecycle.restore(saved, skills);
        var sentinel = skills.getAsJsonObject("mirror_sentinel");
        assertEquals(0, lifecycle.charges("mirror_sentinel", sentinel, 3, 209));
        assertEquals(2, lifecycle.charges("mirror_sentinel", sentinel, 3, 210));
        assertEquals(loaded, load(loaded, false));
    }
}
