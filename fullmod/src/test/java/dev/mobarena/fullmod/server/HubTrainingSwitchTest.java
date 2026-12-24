package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.*;

public class HubTrainingSwitchTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static HeroProfile practice() {
        return new HeroProfile("", Map.of(), List.of(), 0, Optional.empty())
                .choose("skeleton").toggleTraining().equip(Collections.nCopies(9, ItemStack.EMPTY), 6);
    }

    @Test public void rosterSwapsKeepOneEscrowAndFreshHeroesUseTheCurrentMaxLevelSetting() {
        var original = practice();
        var current = original;
        for (String hero : ArenaCatalog.snapshot().heroIds()) {
            current = current.switchInCourt(hero);
            assertEquals(hero, current.hero());
            assertTrue(current.active());
            assertEquals(original.escrow(), current.escrow());
            assertEquals(original.originalSlot(), current.originalSlot());
            assertEquals(current.maxLevel(), current.level());
            for (int slot = 0; slot < 4; slot++) assertEquals(current.maxRank(slot), current.rank(slot));
        }
        assertEquals(ArenaCatalog.snapshot().heroIds().size(), current.entries().size());
    }

    @Test public void manualBuildAndCooldownStayWithTheirHeroAndRepeatedSelectionIsIdempotent() {
        var previous = practice().toggleTraining()
                .progress(new Progression(8, 51, List.of(2, 3, 1, 1)))
                .combat(38, List.of(0L, 42L, 0L, 0L), Map.of("bow", 42L));
        assertSame(previous, previous.switchInCourt("skeleton"));
        var novice = previous.switchInCourt("wither_skeleton");
        assertEquals(8, novice.level());
        assertEquals(0, novice.xp());
        assertEquals(8, novice.points());
        assertTrue(novice.entry().skillCooldowns().isEmpty());
        var back = novice.toggleTraining().switchInCourt("skeleton");
        assertEquals(previous.entry(), back.entry());
        assertEquals(novice.maxLevel(), back.switchInCourt("wither_skeleton").level());
    }

    @Test public void levelZeroFollowsToNewHeroesAndNormalSelectionStillRestoresTheRealBuild() {
        var zero = practice().toggleTraining();
        assertEquals(Progression.trainingZero(), zero.switchInCourt("bee").build());
        assertEquals(Progression.trainingZero(), zero.switchInCourt("bee").toggleTraining().switchInCourt("skeleton").build());
        assertEquals(Progression.fresh(), zero.choose("bee").choose("skeleton").build());
    }
}
