package dev.mobarena.fullmod.data;

import com.google.gson.GsonBuilder;
import dev.mobarena.fullmod.Wire;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.Test;

import static org.junit.Assert.*;

public final class CatalogSyncTest {
    private static String roundTrip(String json) {
        int bytes = CatalogLimits.requireSyncBudget(json);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            Wire.Catalog.CODEC.encode(buffer, new Wire.Catalog(json));
            assertTrue(buffer.readableBytes() > bytes); // VarInt length prefix
            assertTrue(buffer.readableBytes() < 1_048_576);
            var result = Wire.Catalog.CODEC.decode(buffer);
            assertFalse(buffer.isReadable());
            assertEquals(json, result.json());
            return result.json();
        } finally {
            buffer.release();
        }
    }

    @Test public void completeGenerationPreservesAllHeroAndCueIds() {
        var server = ArenaCatalog.snapshot();
        var full = server.extensions();
        full.addProperty("revision", Long.MAX_VALUE);
        String json = new GsonBuilder().disableHtmlEscaping().create().toJson(full);
        try {
            ArenaCatalog.installClientJson(roundTrip(json));
            var client = ArenaCatalog.clientSnapshot();
            assertEquals(Long.MAX_VALUE, client.revision());
            assertEquals(full, client.extensions());
            assertEquals(server.heroIds(), client.heroIds());
            for (String hero : server.heroIds()) assertEquals(server.skillIds(hero), client.skillIds(hero));
            assertSame(server, ArenaCatalog.snapshot());
        } finally {
            ArenaCatalog.clearClient();
        }
    }

    @Test public void originalStringEncodingAcceptsExpandedRosterAndMultibyteBoundaries() {
        assertTrue(CatalogLimits.MAX_SYNC_CHARACTERS > 524288);
        String ascii = "a".repeat(CatalogLimits.MAX_SYNC_CHARACTERS);
        String wide = "螺".repeat(CatalogLimits.MAX_SYNC_BYTES / 3);
        roundTrip(ascii);
        roundTrip(wide);
        assertThrows(IllegalArgumentException.class, () -> CatalogLimits.requireSyncBudget(ascii + "a"));
        assertThrows(IllegalArgumentException.class, () -> CatalogLimits.requireSyncBudget(wide + "螺"));
    }

    @Test public void failedUpdateLeavesInstalledGenerationIntact() {
        try {
            ArenaCatalog.installClientJson(ArenaCatalog.snapshot().json());
            var original = ArenaCatalog.clientSnapshot();
            String oversized = "药".repeat(CatalogLimits.MAX_SYNC_BYTES / 3 + 1);
            assertThrows(IllegalArgumentException.class, () -> ArenaCatalog.installClientJson(oversized));
            assertThrows(IllegalArgumentException.class, () -> ArenaCatalog.installClientJson("{}"));
            assertSame(original, ArenaCatalog.clientSnapshot());
        } finally {
            ArenaCatalog.clearClient();
        }
    }

    @Test public void respawnReusesOnlyAnIdenticalCatalog() {
        var server = ArenaCatalog.snapshot();
        try {
            ArenaCatalog.installClientJson(server.json());
            var first = ArenaCatalog.clientSnapshot();
            ArenaCatalog.installClientJson(roundTrip(server.json()));
            assertSame(first, ArenaCatalog.clientSnapshot());
            var changed = server.extensions();
            changed.addProperty("extension", "same revision, different server");
            ArenaCatalog.installClientJson(changed.toString());
            assertNotSame(first, ArenaCatalog.clientSnapshot());
            assertEquals(changed, ArenaCatalog.clientSnapshot().extensions());
        } finally {
            ArenaCatalog.clearClient();
        }
    }
}
