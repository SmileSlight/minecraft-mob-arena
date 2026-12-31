package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.MatchMap;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public final class BattleLoadoutAimTest {
    private static final Vec3 FEET = new Vec3(15000.5, 93, -16000.5);

    private static Wire.GroundCast packet(int phase, int slot, Vec3 target) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var sent = new Wire.GroundCast(123, slot, phase, target.x, target.y, target.z);
            Wire.GroundCast.CODEC.encode(buffer, sent);
            var received = Wire.GroundCast.CODEC.decode(buffer);
            assertEquals(sent, received);
            assertFalse(buffer.isReadable());
            return received;
        } finally {
            buffer.release();
        }
    }

    @Test public void teleportSendsTheMovingUnitIdAndOnlyAcceptsSummonerSlots() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for (int slot = 0; slot <= 3; slot++) {
                var request = new Wire.TeleportAnchor(971, slot, 18942);
                Wire.TeleportAnchor.CODEC.encode(buffer, request);
                var received = Wire.TeleportAnchor.CODEC.decode(buffer);
                assertEquals(request, received);
                assertEquals(slot == 1 || slot == 2, received.valid());
                assertFalse(buffer.isReadable());
            }
            assertFalse(new Wire.TeleportAnchor(972, 1, -1).valid());
        } finally {
            buffer.release();
        }
    }

    @Test public void loadoutKeysKeepOneBasedSlotsAndDoNotInterceptOrdinarySkillReleases() {
        for (int slot = 1; slot <= 6; slot++) {
            int code = "RTFGVB".charAt(slot - 1);
            assertEquals(slot, BattleKeys.equipmentSlot(code, false));
            assertTrue(packet(Wire.EQUIPMENT, slot, FEET).loadout());
            assertFalse(packet(Wire.CAST_RELEASE, slot, FEET).loadout());
        }
        for (int slot = 1; slot <= 2; slot++) {
            assertEquals(slot, BattleKeys.summonerSlot("QE".charAt(slot - 1), false));
            assertTrue(packet(Wire.SUMMONER, slot, FEET).loadout());
        }
        assertFalse(packet(Wire.EQUIPMENT, 0, FEET).loadout());
        assertFalse(packet(Wire.EQUIPMENT, 7, FEET).loadout());
        assertFalse(packet(Wire.SUMMONER, -1, FEET).loadout());
        assertFalse(packet(Wire.SUMMONER, 3, FEET).loadout());
    }

    @Test public void onlyManualAimedEquipmentAcceptsGroundCoordinates() {
        var aimed = MatchItems.ALL.stream().filter(i -> BattleKeys.gearAim(i.id()) != BattleKeys.GearAim.NONE).toList();
        assertEquals(4, aimed.size());
        assertTrue(aimed.stream().allMatch(i -> i.cooldownSeconds() > 0));
        assertEquals(BattleKeys.GearAim.DIRECTION, BattleKeys.gearAim("rocketbelt"));
        assertEquals(BattleKeys.GearAim.AREA, BattleKeys.gearAim("redemption"));
        for (String id : List.of("vow", "mikael")) assertEquals(BattleKeys.GearAim.ALLY, BattleKeys.gearAim(id));
    }

    @Test public void authoritativeMapRejectsOutsidePointsAndReplacesClientHeight() {
        var map = new MatchMap(15000, 93, -16001);
        Vec3 expected = FEET.add(3.25, 0, -4.75);
        var request = packet(Wire.EQUIPMENT, 4, expected.add(0, 144, 0));
        assertEquals(expected, BattleLoadout.mapGround(map, new Vec3(request.x(), request.y(), request.z())));
        assertNull(BattleLoadout.mapGround(map, null));
        assertNull(BattleLoadout.mapGround(map, FEET.add(0, 0, MatchMap.HALF)));
        assertNull(BattleLoadout.mapGround(map, FEET.add(Double.NaN, 0, 0)));
        assertNull(BattleLoadout.mapGround(map, FEET.add(0, Double.POSITIVE_INFINITY, 0)));
        assertNull(BattleLoadout.mapGround(map, FEET.add(0, 0, Double.MAX_VALUE)));
    }

    @Test public void smiteUsesHorizontalPointerFromPlayerInEveryQuadrant() {
        for (int x : new int[]{-1, 0, 1}) for (int z : new int[]{-1, 0, 1}) {
            var packet = packet(Wire.SUMMONER, 2, FEET.add(x, -4, z));
            float yaw = BattleLoadout.smiteYaw(FEET, new Vec3(packet.x(), packet.y(), packet.z()));
            if (x == 0 && z == 0) assertTrue(Float.isNaN(yaw));
            else assertEquals(1, Vec3.directionFromRotation(0, yaw).normalize().dot(new Vec3(x, 0, z).normalize()), 1e-6);
        }
        assertTrue(Float.isNaN(BattleLoadout.smiteYaw(FEET, null)));
    }

    @Test public void summonersKeepCursorDistanceInEitherSlotWithoutTrustingClientElevation() {
        var map = new MatchMap(15000, 93, -16001);
        Vec3 hint = FEET.add(2, 30, 1);
        for (int slot : new int[]{1, 2}) {
            var cast = packet(Wire.SUMMONER, slot, hint);
            Vec3 point = new Vec3(cast.x(), cast.y(), cast.z());
            for (var id : List.of("blink", "hexflash", "heal", "smite", "exhaust", "ignite", "teleport"))
                assertEquals(FEET.add(2, 0, 1), BattleLoadout.spellPoint(map, id, point));
            for (var id : List.of("ghost", "cleanse", "barrier"))
                assertNull(BattleLoadout.spellPoint(map, id, point));
        }
        var outside = FEET.add(MatchMap.HALF + 4, 0, 0);
        assertEquals(outside, BattleLoadout.spellPoint(map, "blink", outside));
        assertNull(BattleLoadout.spellPoint(map, "teleport", outside));
        assertNull(BattleLoadout.spellPoint(map, "blink", new Vec3(0, Double.NaN, 0)));
    }

    @Test public void cleanseIsTheOnlySpellAllowedUnderRemovableControl() {
        for (var id : List.of("blink", "hexflash", "heal", "smite", "exhaust", "ignite", "teleport", "ghost", "cleanse", "barrier")) {
            var slot = new BattleLoadout.Slot(id, id, true, 0, 100);
            assertEquals(id, "cleanse".equals(id), BattleLoadout.canSummon(slot, false, false));
            assertTrue(BattleLoadout.canSummon(slot, true, false));
            assertFalse(BattleLoadout.canSummon(slot, true, true));
            assertFalse(BattleLoadout.canSummon(new BattleLoadout.Slot(id, id, true, 1, 100), true, false));
            assertFalse(BattleLoadout.canSummon(new BattleLoadout.Slot(id, id, false, 0, 100), true, false));
        }
    }

    @Test public void aimCannotLeakAcrossNestedActivationsFailuresOrOwners() {
        UUID owner = new UUID(0, 1), other = new UUID(0, 2);
        assertNull(BattleLoadout.currentAim(owner));
        assertTrue(BattleLoadout.withAim(owner, FEET, () -> {
            assertEquals(FEET, BattleLoadout.currentAim(owner));
            assertNull(BattleLoadout.currentAim(other));
            assertFalse(BattleLoadout.withAim(owner, null, () -> BattleLoadout.currentAim(owner) != null));
            assertThrows(IllegalStateException.class, () -> BattleLoadout.withAim(other, Vec3.ZERO, () -> {
                assertNull(BattleLoadout.currentAim(owner));
                assertEquals(Vec3.ZERO, BattleLoadout.currentAim(other));
                throw new IllegalStateException("interrupted");
            }));
            return FEET.equals(BattleLoadout.currentAim(owner));
        }));
        assertNull(BattleLoadout.currentAim(owner));
        assertNull(BattleLoadout.currentAim(other));
    }

    @Test public void onlyQuicksilverCanBypassNormalControlButNeverCooldownOrRebirth() {
        for (var item : MatchItems.ALL) {
            if (item.cooldownSeconds() == 0) continue;
            var slot = new BattleLoadout.Slot(item.id(), item.name(), true, 0, 100);
            assertEquals(item.id(), "scimitar".equals(item.id()), BattleLoadout.canActivate(slot, false, false));
            assertTrue(item.id(), BattleLoadout.canActivate(slot, true, false));
            assertFalse(item.id(), BattleLoadout.canActivate(slot, false, true));
            assertFalse(BattleLoadout.canActivate(new BattleLoadout.Slot(item.id(), item.name(), true, 1, 100), false, false));
            assertFalse(BattleLoadout.canActivate(new BattleLoadout.Slot(item.id(), item.name(), false, 0, 100), false, false));
        }
    }
}
