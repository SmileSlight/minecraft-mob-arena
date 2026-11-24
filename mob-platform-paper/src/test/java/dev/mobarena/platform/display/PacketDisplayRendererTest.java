package dev.mobarena.platform.display;

import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.damage.DamageResult;
import dev.mobarena.combat.api.damage.DamageType;
import dev.mobarena.combat.api.geometry.Vec3;
import dev.mobarena.combat.api.stat.SourceKey;
import dev.mobarena.combat.api.vfx.VfxCue;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class PacketDisplayRendererTest {
    @Test void spawnPrecedesFullMetadataAndInitialPositionUsesLatestState() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var label = f.label(viewer);
            label.move(new Location(f.world, 2, 64, 0));
            label.text(Component.text("12000/14000"));
            assertTrue(f.transport.events.isEmpty());
            f.renderer.tick(1);
            assertEquals(List.of("spawn", "metadata"), f.transport.types());
            assertEquals(2, f.transport.events.getFirst().snapshot().at().getX());
            assertNull(f.transport.events.getLast().previous());
            assertEquals(Component.text("12000/14000"), f.transport.events.getLast().snapshot().content());
            assertEquals(0, f.renderer.stats().worldEntityAllocations());
            f.renderer.tick(2);
            assertEquals(2, f.transport.events.size());
            label.move(new Location(f.world, 3, 64, 0));
            f.renderer.tick(3);
            assertEquals(2, f.transport.events.size());
            f.renderer.tick(4);
            assertEquals("move", f.transport.events.getLast().type());
        }
    }

    @Test void unchangedPoseContentAndSettingsDoNotPublishMetadata() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var label = f.label(viewer);
            f.renderer.tick(1);
            label.text(Component.text("health"));
            label.transform(PacketDisplayRenderer.identity(), 0);
            label.settings(PacketDisplayRenderer.Settings.defaults());
            f.renderer.tick(2);
            assertEquals(2, f.transport.events.size());
            label.text(Component.text("health changed"));
            f.renderer.tick(3);
            assertEquals(3, f.transport.events.size());
            assertNotNull(f.transport.events.getLast().previous());
            assertEquals("metadata", f.transport.events.getLast().type());
        }
    }

    @Test void privateMarkersNeverLeakAndChangedAudienceDestroysOldPairFirst() {
        try (var f = new DisplayFixture()) {
            var first = f.person(1);
            var second = f.person(2);
            var label = f.label(first);
            f.renderer.tick(1);
            assertEquals(2, f.transport.forViewer(first).size());
            assertTrue(f.transport.forViewer(second).isEmpty());
            label.viewers(Set.of(second.player));
            f.renderer.tick(2);
            assertEquals(List.of("spawn", "metadata", "destroy", "spawn", "metadata"), f.transport.types());
            assertEquals(Set.of(second.player), label.viewers());
        }
    }

    @Test void leavingRangeDestroysImmediatelyAndReentryRestoresFullMetadata() {
        try (var f = new DisplayFixture()) {
            var owner = f.person(0);
            var viewer = f.person(1);
            var label = f.renderer.text(f.scope, owner.at, Component.text("area"),
                    PacketDisplayRenderer.Audience.nearby(owner.player, false, 48));
            f.renderer.tick(1);
            viewer.at.setX(49);
            f.renderer.tick(2);
            assertEquals(List.of("spawn", "metadata", "destroy"), f.transport.types());
            viewer.at.setX(2);
            f.renderer.tick(4);
            assertEquals(List.of("spawn", "metadata", "destroy", "spawn", "metadata"), f.transport.types());
            assertNull(f.transport.events.getLast().previous());
            assertTrue(label.alive());
        }
    }

    @Test void viewerAndDisplayWorldTransitionsDestroyThenRespawn() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var label = f.label(viewer);
            f.renderer.tick(1);
            viewer.at.setWorld(f.otherWorld);
            f.renderer.tick(2);
            assertEquals("destroy", f.transport.events.getLast().type());
            label.move(new Location(f.otherWorld, 0, 64, 0));
            f.renderer.tick(3);
            assertEquals(List.of("spawn", "metadata", "destroy", "spawn", "metadata"), f.transport.types());
            assertSame(f.otherWorld, f.transport.events.getLast().snapshot().at().getWorld());
        }
    }

    @Test void concealmentNativeInvisibilityAndCanSeeHaveSeparateEnforcement() {
        try (var f = new DisplayFixture()) {
            var owner = f.person(0);
            var viewer = f.person(1);
            var audience = PacketDisplayRenderer.Audience.nearby(owner.player, true, 48);
            var label = f.renderer.text(f.scope, owner.at, Component.text("outfit"), audience);
            f.renderer.tick(1);
            assertEquals(2, label.viewers().size());
            f.renderer.concealed(owner.id, true);
            f.renderer.tick(2);
            assertEquals(Set.of(owner.player), label.viewers());
            f.renderer.concealed(owner.id, false);
            f.renderer.tick(3);
            assertEquals(2, label.viewers().size());
            owner.invisible = true;
            f.renderer.tick(4);
            assertEquals(Set.of(owner.player), label.viewers());
            label.audience(audience.respectInvisibility(false));
            f.renderer.tick(5);
            assertEquals(2, label.viewers().size());
            viewer.canSee = false;
            f.renderer.tick(6);
            assertEquals(Set.of(owner.player), label.viewers());
        }
    }

    @Test void closedScopeBeforeFlushNeverProducesASpawn() {
        try (var f = new DisplayFixture()) {
            var label = f.label(f.person(1));
            f.scope.close();
            f.renderer.tick(1);
            assertFalse(label.alive());
            assertTrue(f.transport.events.isEmpty());
            assertEquals(0, f.renderer.stats().handles());
        }
    }

    @Test void ttlAndScopeCleanupReleaseAllObserverEdgesWithoutExtraTimers() {
        try (var f = new DisplayFixture()) {
            var label = f.label(f.person(1));
            label.expiresAt(3);
            f.renderer.tick(1);
            f.renderer.tick(3);
            assertFalse(label.alive());
            assertEquals(0, f.renderer.stats().handles());
            assertEquals(0, f.renderer.stats().observerEdges());
            assertEquals(List.of("spawn", "metadata", "destroy"), f.transport.types());
            f.scope.close();
            assertEquals(3, f.transport.events.size());
        }
    }

    @Test void synchronousScopeClosureDuringSpawnSuppressesMetadata() {
        try (var f = new DisplayFixture()) {
            f.label(f.person(1));
            f.transport.callback = (type, snapshot) -> { if (type.equals("spawn")) f.scope.close(); };
            assertDoesNotThrow(() -> f.renderer.tick(1));
            assertEquals(List.of("spawn", "destroy"), f.transport.types());
            assertEquals(0, f.renderer.stats().observerEdges());
            assertEquals(0, f.renderer.stats().handles());
        }
    }

    @Test void synchronousRendererClosureDuringSpawnDoesNotInvalidateIteration() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            f.label(viewer); f.label(viewer);
            f.transport.callback = (type, snapshot) -> { if (type.equals("spawn")) f.renderer.close(); };
            assertDoesNotThrow(() -> f.renderer.tick(1));
            assertEquals(List.of("spawn", "destroy"), f.transport.types());
            assertEquals(0, f.renderer.stats().handles());
            assertEquals(0, f.renderer.stats().observerEdges());
            f.renderer.tick(2);
            assertEquals(2, f.transport.events.size());
        }
    }

    @Test void worldChangeInsideSpawnCallbackDoesNotPublishMetadataIntoNewWorld() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            f.label(viewer);
            f.transport.callback = (type, snapshot) -> { if (type.equals("spawn")) viewer.at.setWorld(f.otherWorld); };
            f.renderer.tick(1);
            assertEquals(List.of("spawn", "destroy"), f.transport.types());
            assertEquals(0, f.renderer.stats().observerEdges());
        }
    }

    @Test void transportFailureClosesOnlyItsHandleAndOtherDisplaysContinue() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var first = f.label(viewer);
            var second = f.label(viewer);
            var failed = new AtomicBoolean();
            f.transport.callback = (type, snapshot) -> {
                if (type.equals("metadata") && failed.compareAndSet(false, true)) throw new IllegalStateException("fixture send failure");
            };
            f.renderer.tick(1);
            assertFalse(first.alive());
            assertTrue(second.alive());
            assertEquals(1, f.failures.size());
            assertEquals(1, f.renderer.stats().failed());
            assertEquals(1, f.renderer.stats().observerEdges());
        }
    }

    @Test void metadataCallbackMutationRemainsDirtyForTheFollowingTick() {
        try (var f = new DisplayFixture()) {
            var label = f.label(f.person(1));
            var mutated = new AtomicBoolean();
            f.transport.callback = (type, snapshot) -> {
                if (type.equals("metadata") && mutated.compareAndSet(false, true)) label.text(Component.text("newer"));
            };
            f.renderer.tick(1);
            f.renderer.tick(2);
            assertEquals(List.of("spawn", "metadata", "metadata"), f.transport.types());
            assertEquals(Component.text("newer"), f.transport.events.getLast().snapshot().content());
        }
    }

    @Test void metadataCallbackWorldChangeImmediatelyDestroysTheExistingPair() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var label = f.label(viewer);
            f.renderer.tick(1);
            label.text(Component.text("changed"));
            label.move(new Location(f.world, 3, 64, 0));
            f.transport.callback = (type, snapshot) -> {
                if (type.equals("metadata")) viewer.at.setWorld(f.otherWorld);
            };
            f.renderer.tick(2);
            assertEquals(List.of("spawn", "metadata", "metadata", "destroy"), f.transport.types());
            assertEquals(0, f.renderer.stats().observerEdges());
            assertTrue(label.viewers().isEmpty());
        }
    }

    @Test void extremeFinitePositionCannotOverflowSpatialCellIteration() {
        try (var f = new DisplayFixture()) {
            var label = f.label(f.person(1));
            assertThrows(IllegalArgumentException.class,
                    () -> label.move(new Location(f.world, Double.MAX_VALUE, 64, 0)));
            f.renderer.tick(1);
            assertEquals(0, f.transport.events.getFirst().snapshot().at().getX());
        }
    }

    @Test void clearScopeHandlesSynchronousCreationDuringDestroyWithoutConcurrentMutation() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            f.label(viewer);
            f.renderer.tick(1);
            f.transport.callback = (type, snapshot) -> { if (type.equals("destroy")) f.label(viewer); };
            assertDoesNotThrow(() -> f.renderer.clearScope(f.scope.id()));
            assertEquals(0, f.renderer.stats().handles());
            assertEquals(0, f.renderer.stats().observerEdges());
        }
    }

    @Test void perViewerCapacityDoesNotHideGameplayOrAllocateWorldEntities() {
        try (var f = new DisplayFixture()) {
            var viewer = f.person(1);
            var first = f.label(viewer);
            for (int i = 0; i < 513; i++) f.label(viewer);
            f.renderer.tick(1);
            assertEquals(512, f.renderer.stats().observerEdges());
            assertEquals(2, f.renderer.stats().dropped());
            first.close();
            f.renderer.tick(2);
            assertEquals(512, f.renderer.stats().observerEdges());
            assertEquals(0, f.renderer.stats().worldEntityAllocations());
        }
    }

    @Test void globalHandleCapacityReturnsInertHandlesAndReclaimsClosedScopes() {
        try (var f = new DisplayFixture()) {
            var nobody = PacketDisplayRenderer.Audience.explicit(Set.of());
            for (int i = 0; i < 4096; i++) assertTrue(f.renderer.text(f.scope,
                    new Location(f.world, 0, 64, 0), Component.empty(), nobody).alive());
            assertFalse(f.renderer.text(f.scope, new Location(f.world, 0, 64, 0), Component.empty(), nobody).alive());
            assertEquals(4096, f.renderer.stats().handles());
            f.scope.close();
            assertEquals(0, f.renderer.stats().handles());
            f.renderer.tick(1);
            assertTrue(f.transport.events.isEmpty());
        }
    }

    @Test void packetBudgetIsBoundedAndDeferredObserversCanRecoverNextTick() {
        try (var f = new DisplayFixture()) {
            for (int i = 0; i < 20; i++) f.person(i);
            var audience = PacketDisplayRenderer.Audience.nearby(null, true, 48);
            for (int i = 0; i < 300; i++) f.renderer.text(f.scope,
                    new Location(f.world, 0, 64, 0), Component.empty(), audience);
            f.renderer.tick(1);
            assertEquals(8192, f.transport.events.size());
            assertEquals(4096, f.renderer.stats().observerEdges());
            f.renderer.tick(2);
            assertEquals(6000, f.renderer.stats().observerEdges());
            f.scope.close();
            assertEquals(0, f.renderer.stats().observerEdges());
            assertEquals(6000, f.renderer.stats().destroyed());
        }
    }

    @Test void confirmedCriticalDamageControlsNumberColorScaleAndExpiration() {
        try (var f = new DisplayFixture()) {
            var attacker = f.person(1);
            var target = f.person(2);
            f.renderer.registerSounds("fixture/hit", java.util.Map.of());
            var result = damage(attacker, target, 240, 60, true, null);
            f.renderer.emit(cue(f, attacker, target, VfxCue.Phase.HIT, result), f.scope);
            f.renderer.tick(1);
            var full = f.transport.events.stream().filter(e -> e.type().equals("metadata")).findFirst().orElseThrow().snapshot();
            var component = (Component) full.content();
            assertEquals(0xFFD568, component.color().value());
            assertEquals(TextDecoration.State.TRUE, component.decoration(TextDecoration.BOLD));
            assertTrue(full.transform().getScale().x > .65f);
            assertEquals(0, full.settings().background);
            f.renderer.tick(30);
            assertEquals(0, f.renderer.stats().handles());
        }
    }

    @Test void releaseDoesNotInventDamageNumbersAndCancelClearsConfirmedHitLabels() {
        try (var f = new DisplayFixture()) {
            var attacker = f.person(1);
            var target = f.person(2);
            f.renderer.registerSounds("fixture/hit", java.util.Map.of());
            f.renderer.emit(cue(f, attacker, target, VfxCue.Phase.RELEASE, null), f.scope);
            assertEquals(0, f.renderer.stats().handles());
            f.renderer.emit(cue(f, attacker, target, VfxCue.Phase.HIT,
                    damage(attacker, target, 30, 0, false, null)), f.scope);
            f.renderer.tick(1);
            assertEquals(1, f.renderer.stats().handles());
            f.renderer.emit(cue(f, attacker, target, VfxCue.Phase.CANCEL, null), f.scope);
            assertEquals(0, f.renderer.stats().handles());
            assertEquals(0, f.renderer.stats().observerEdges());
        }
    }

    @Test void invalidDamageCueCannotBeRenderedAndInvalidPoseDoesNotChangeState() {
        try (var f = new DisplayFixture()) {
            var attacker = f.person(1);
            var target = f.person(2);
            assertThrows(IllegalArgumentException.class, () -> cue(f, attacker, target, VfxCue.Phase.HIT,
                    damage(attacker, target, 20, 0, true, "cancelled")));
            var label = f.label(attacker);
            assertThrows(IllegalArgumentException.class, () -> label.transform(new Transformation(
                    new Vector3f(Float.NaN, 0, 0), new Quaternionf(), new Vector3f(1), new Quaternionf()), 0));
            f.renderer.tick(1);
            assertTrue(f.transport.events.getFirst().snapshot().transform().getTranslation().isFinite());
        }
    }

    private static DamageResult damage(DisplayFixture.Person attacker, DisplayFixture.Person target,
                                       double hp, double shield, boolean critical, String cancellation) {
        return new DamageResult(new ActorId(attacker.id), new ActorId(target.id), new SourceKey("fixture/hit"),
                DamageType.PHYSICAL, 0, hp + shield, hp, shield, 12000 - hp, critical, cancellation);
    }

    private static VfxCue cue(DisplayFixture f, DisplayFixture.Person attacker, DisplayFixture.Person target,
                              VfxCue.Phase phase, DamageResult result) {
        return new VfxCue(phase, f.scope.id(), new ActorId(attacker.id), new ActorId(target.id), f.world.getUID(),
                new Vec3(2, 64, 0), new Vec3(0, 0, 1), "fixture/hit", 0, 24, result);
    }
}
