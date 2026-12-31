package dev.mobarena.fullmod.server;

import java.util.List;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static dev.mobarena.fullmod.server.EngineV2SpatialAnchors.BeamHit.*;
import static org.junit.Assert.*;

public final class SpatialAnchorSettlementTest {
    private static final UUID FIRST = new UUID(0, 1);
    private static final UUID SECOND = new UUID(0, 2);

    @Test public void ordinarySplitArmsCannotDuplicateAnImpactAtTheirSharedPivot() {
        var hits = new EngineV2SpatialAnchors.BeamHits();
        hits.primary(FIRST, true);
        assertEquals(SKIP, hits.branch(FIRST, false));
        assertEquals(SKIP, hits.branch(FIRST, false));
        assertEquals(NORMAL, hits.branch(SECOND, false));
        assertEquals(SKIP, hits.branch(SECOND, false));
    }

    @Test public void failedMainHitCannotBecomeTrueDamageOnAReflectedBranch() {
        var hits = new EngineV2SpatialAnchors.BeamHits();
        hits.primary(FIRST, false);
        assertEquals(SKIP, hits.branch(FIRST, true));
        assertEquals(SKIP, hits.branch(FIRST, false));
        assertEquals(SKIP, hits.branch(FIRST, true));
    }

    @Test public void onlyOneRealCrossingCountsPerTargetAndPerPulse() {
        for (int pulse = 0; pulse < 10; pulse++) {
            var hits = new EngineV2SpatialAnchors.BeamHits();
            hits.primary(FIRST, true);
            hits.primary(SECOND, true);
            assertEquals(SKIP, hits.branch(FIRST, false));
            assertEquals(CROSS, hits.branch(FIRST, true));
            assertEquals(SKIP, hits.branch(FIRST, true));
            assertEquals(CROSS, hits.branch(SECOND, true));
            assertEquals(SKIP, hits.branch(SECOND, true));
        }
    }

    @Test public void twoReflectionsWithoutMainBeamDoNotEarnCrossingDamage() {
        var hits = new EngineV2SpatialAnchors.BeamHits();
        assertEquals(NORMAL, hits.branch(FIRST, true));
        assertEquals(SKIP, hits.branch(FIRST, true));
    }

    @Test public void carryingOneShellDoesNotAddASecondFieldAndResonanceLink() {
        var shell = new EngineV2SpatialAnchors.ShellNode(new Vec3(1, 0, 2));
        Vec3 carried = new Vec3(1, .15, 2);
        assertEquals(List.of(carried), EngineV2SpatialAnchors.shellCastPositions(List.of(shell), shell, carried, Vec3.ZERO));
        assertEquals(List.of(shell.pos), EngineV2SpatialAnchors.shellCastPositions(List.of(shell), shell, null, Vec3.ZERO));
    }

    @Test public void aShellStaysIdentifiableWhenQReordersTheThreeShells() {
        var first = new EngineV2SpatialAnchors.ShellNode(new Vec3(1, 0, 1));
        var second = new EngineV2SpatialAnchors.ShellNode(new Vec3(2, 0, 2));
        var third = new EngineV2SpatialAnchors.ShellNode(new Vec3(3, 0, 3));
        Vec3 ally = new Vec3(10, 0, 10);
        assertEquals(List.of(second.pos, third.pos, ally), EngineV2SpatialAnchors.shellCastPositions(
                List.of(second, third, first), first, ally, Vec3.ZERO));
    }
}
