package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.mobarena.fullmod.movement.HeroInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class ClickMovementTest {
    @Test public void onlyAcceptedClassicOrdersConfirmTheirGroundPosition() {
        Vec3 goal = new Vec3(4.125, 71.5, -9.5);
        assertNull(MoveMarker.forOrder(false, goal, 0));
        assertNull(MoveMarker.forOrder(true, null, 0));
        var marker = MoveMarker.forOrder(true, goal, 0);
        assertEquals(goal, marker.point());
        assertTrue(MatchWalk.arrived(goal, goal));
        assertNotNull(marker.frame(120_000_000L));
    }

    @Test public void clickArrowsConvergeAsTheRingExpandsThenBothFadeAway() {
        long start = 10_000_000_000L;
        var marker = MoveMarker.forOrder(true, Vec3.ZERO, start);
        var initial = marker.frame(start);
        var main = marker.frame(start + 140_000_000);
        var end = marker.frame(start + 320_000_000);
        assertTrue(initial.tip() > main.tip() && main.tip() > end.tip());
        assertTrue(initial.radius() < main.radius() && main.radius() < end.radius());
        assertEquals(1, main.opacity(), .001);
        assertTrue(end.opacity() > 0 && end.opacity() < .25);
        assertEquals(0, end.ripple(), 0);
        assertNull(marker.frame(start + 380_000_000));
    }

    @Test public void markerQuadsFaceUpAndStayOnTheGroundThroughoutThePulse() {
        var marker = MoveMarker.forOrder(true, Vec3.ZERO, 0);
        var format = DefaultVertexFormat.POSITION_COLOR_LIGHTMAP;
        int stride = format.getVertexSize();
        try (var buffer = new ByteBufferBuilder(32768)) {
            for (long ms : new long[]{0, 90, 190, 330}) {
                var out = new BufferBuilder(buffer, VertexFormat.Mode.QUADS, format);
                MoveMarker.emit(new PoseStack().last(), out, marker.frame(ms * 1_000_000));
                try (var mesh = out.buildOrThrow()) {
                    var vertices = mesh.vertexBuffer().order(java.nio.ByteOrder.nativeOrder());
                    assertTrue(vertices.remaining() >= 4 * 10 * stride);
                    for (int i = 0; i < vertices.limit(); i += 4 * stride) {
                        float x = vertices.getFloat(i), z = vertices.getFloat(i + 8);
                        for (int j = 0; j < 4; j++) assertEquals(0, vertices.getFloat(i + j * stride + 4), 0);
                        for (int j = 1; j <= 2; j++) {
                            int a = i + j * stride, b = a + stride;
                            double up = (vertices.getFloat(a+8) - z) * (vertices.getFloat(b) - x)
                                    - (vertices.getFloat(a) - x) * (vertices.getFloat(b+8) - z);
                            assertTrue(up > 0);
                        }
                    }
                }
            }
        }
    }

    @Test public void practiceFacesRightAndMatchesRemainNorthUp() {
        assertEquals(-90f, HeroInput.overheadYaw(false, 0), 0);
        assertEquals(180f, HeroInput.overheadYaw(true, 0), 0);
        assertEquals(90f, HeroInput.overheadYaw(true, 1), 0);
        assertEquals(-90f, HeroInput.overheadYaw(true, 2), 0);
    }

    @Test public void lockedCameraAllowsOnlyClassicMovementAndPanelsAlwaysOwnClicks() {
        assertFalse(MobaCamera.acceptsWalkClick(false, false, false));
        assertTrue(MobaCamera.acceptsWalkClick(true, false, false));
        for (boolean classic : new boolean[]{false, true}) {
            assertTrue(MobaCamera.acceptsWalkClick(classic, true, false));
            assertFalse(MobaCamera.acceptsWalkClick(classic, true, true));
            assertFalse(MobaCamera.acceptsWalkClick(classic, false, true));
        }
    }

    @Test public void heldCastKeysAndVanillaMovementCannotLeakIntoClickOrders() {
        var heldWD = new Input(true, false, false, true, false, false, false);
        assertEquals(Input.EMPTY, MatchWalk.withoutDirections(heldWD));
        var heldAS = new Input(false, true, true, false, true, true, true);
        assertEquals(new Input(false, false, false, false, true, true, true), MatchWalk.withoutDirections(heldAS));
        assertSame(Input.EMPTY, MatchWalk.withoutDirections(Input.EMPTY));
    }

    @Test public void targetElevationDoesNotAffectArrivalOrMovementSpeed() {
        Vec3 from = new Vec3(-278.2, 68.5, 201.3);
        assertTrue(MatchWalk.arrived(from, from.add(.14, 3, .19)));
        assertFalse(MatchWalk.arrived(from, from.add(.24, 0, .24)));
        assertNull(MatchWalk.screenInput(new Vec3(0, 5, 0), 90));
        for (int yaw : new int[]{180, 90, -90}) {
            Vec3 forward = Vec3.directionFromRotation(0, yaw);
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            var screen = MatchWalk.screenInput(forward.scale(4).add(right.scale(3)).add(0, -5, 0), yaw);
            assertNotNull(screen);
            assertEquals(-.6, screen.x, .001);
            assertEquals(.8, screen.y, .001);
            assertEquals(1, screen.lengthSquared(), .001);
            assertEquals(new Input(true, false, false, true, false, false, false),
                    MatchWalk.directionKeys(screen, false));
            var sideways = MatchWalk.screenInput(right, yaw);
            assertEquals(new Input(false, false, false, true, false, true, false),
                    MatchWalk.directionKeys(sideways, true));
        }
    }
}
