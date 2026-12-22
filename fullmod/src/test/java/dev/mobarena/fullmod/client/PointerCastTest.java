package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.TargetCastRules;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.junit.Test;

import static org.junit.Assert.*;

public final class PointerCastTest {
    private static final Vec3 HERO = new Vec3(-19034.5, 276, 26807.5);

    private static Vec3 packet(int phase, int slot, Vec3 point) {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var request = new Wire.GroundCast(17, slot, phase, point.x, point.y, point.z);
            Wire.GroundCast.CODEC.encode(buf, request);
            var decoded = Wire.GroundCast.CODEC.decode(buf);
            assertEquals(request, decoded);
            assertFalse(buf.isReadable());
            return new Vec3(decoded.x(), decoded.y(), decoded.z());
        } finally {
            buf.release();
        }
    }

    @Test public void bottomPanelPointerSurvivesThePacketAndCannotBlinkTowardsTheTop() {
        for (int yaw : new int[]{180, 90, -90}) {
            Vec3 up = Vec3.directionFromRotation(0, yaw);
            var rotation = new Quaternionf().rotationYXZ((float)Math.toRadians(180 - yaw), (float)Math.toRadians(-56), 0);
            for (int width : new int[]{1440, 1920, 2560}) for (int distance : new int[]{6, 12, 24})
                for (float fov : new float[]{40, 42, 45}) {
                    var lens = new Matrix4f().perspective((float)Math.toRadians(fov), width / 1080f, .05F, 1024F);
                    Vec3 eye = HERO.add(0, 1.5, 0).subtract(Vec3.directionFromRotation(56, yaw).scale(distance));
                    for (double x : new double[]{.4, .5, .6}) {
                        Vec3 ray = MobaPointer.ray(width, 1080, width * x, 1030, lens, rotation);
                        Vec3 point = MobaPointer.ground(eye, ray, HERO.y);
                        var blink = TargetCastRules.blinkPoint(HERO, packet(Wire.SUMMONER, 1, point));
                        var aim = TargetCastRules.cursorHeading(HERO, packet(Wire.CAST_RELEASE_MANUAL, 3, point));
                        assertNotNull(blink);
                        assertNotNull(aim);
                        assertTrue(aim.dot(up) < 0);
                        assertEquals(1, blink.subtract(HERO).normalize().dot(aim), 1e-7);
                        assertEquals(Math.min(4, HERO.distanceTo(point)), HERO.distanceTo(blink), 1e-7);
                    }
                }
        }
    }

    @Test public void onlyAnActiveRecastCarriesThePrivateDecoyAnchor() {
        var owner = JsonParser.parseString("""
                {"hero":"spider","skillStates":{"molt":{"recasts":1,"recastUntil":200,"swapEntity":93},
                  "other":{"charges":1,"maxCharges":3,"swapEntity":11}}}
                """).getAsJsonObject();
        var snapshot = ClientStats.decode(owner);
        assertEquals(93, snapshot.skillState("molt").swapEntity());
        assertEquals(0, snapshot.skillState("molt").recastTicks(200));
        assertEquals(-1, snapshot.skillState("other").swapEntity());
        owner.getAsJsonObject("skillStates").getAsJsonObject("molt").remove("swapEntity");
        assertEquals(-1, ClientStats.decode(owner).skillState("molt").swapEntity());
    }

    @Test public void shortBlinkKeepsExactPointAndRejectsZeroOrInvalidAim() {
        assertEquals(HERO.add(.125, 0, -.375), TargetCastRules.blinkPoint(HERO, HERO.add(.125, 72, -.375)));
        assertEquals(0, HERO.add(2.4, 0, 3.2).distanceTo(TargetCastRules.blinkPoint(HERO, HERO.add(30, -42, 40))), 1e-8);
        assertNull(TargetCastRules.blinkPoint(HERO, HERO.add(0, -1, 0)));
        assertNull(TargetCastRules.blinkPoint(HERO, null));
        assertNull(TargetCastRules.blinkPoint(HERO, HERO.add(Double.NaN, 0, 0)));
        assertNull(TargetCastRules.cursorHeading(HERO, HERO.add(Double.POSITIVE_INFINITY, 0, 0)));
    }

    @Test public void directionalReleaseNeverStealsAnAreaLockDragOrStationaryCast() throws IOException {
        try (var in = getClass().getResourceAsStream("/data/mobarena/mobarena/catalog/default.json")) {
            assertNotNull(in);
            var heroes = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("professions");
            int directed = 0;
            for (var hero : heroes.entrySet()) {
                for (var row : hero.getValue().getAsJsonObject().getAsJsonObject("skills").entrySet()) {
                    var skill = row.getValue().getAsJsonObject();
                    if (!TargetCastRules.directionalCursor(skill)) continue;
                    directed++;
                    assertFalse(skill.has("drag"));
                    assertFalse(TargetCastRules.cursorLanding(skill));
                    assertFalse(TargetCastRules.groundPoint(skill));
                    assertFalse(TargetCastRules.pointTarget(skill));
                    assertFalse(TargetCastRules.instantSelf(skill));
                }
            }
            assertTrue(directed > 50);
            var archer = heroes.getAsJsonObject("skeleton").getAsJsonObject("skills");
            assertTrue(TargetCastRules.directionalCursor(archer.getAsJsonObject("shaft")));
            // The advancing bone wave is aimed from the caster, never placed at the picked point.
            var wave = archer.getAsJsonObject("palisade");
            assertTrue(wave.getAsJsonObject("area").has("advance"));
            assertTrue(TargetCastRules.directionalCursor(wave));
            assertFalse(TargetCastRules.groundPoint(wave));
            var ghast = heroes.getAsJsonObject("ghast").getAsJsonObject("skills");
            assertFalse(TargetCastRules.directionalCursor(ghast.getAsJsonObject("updraft")));
            var zombie = heroes.getAsJsonObject("zombie").getAsJsonObject("skills");
            assertFalse(TargetCastRules.directionalCursor(zombie.getAsJsonObject("lunge")));
            assertTrue(TargetCastRules.directionalCursor(zombie.getAsJsonObject("carrion")));
        }
    }
}
