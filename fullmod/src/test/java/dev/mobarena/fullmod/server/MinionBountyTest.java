package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.MinionBountyPacket;
import io.netty.buffer.Unpooled;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.*;

public class MinionBountyTest {
    private static final UUID KILLER = new UUID(0, 1), FIRST = new UUID(0, 2), SECOND = new UUID(0, 3);

    @Test public void lastHitterCannotAlsoGetTheAssistAndMerelyStandingNearbyPaysNothing() {
        var contacts = new CannonAssists();
        contacts.hit(KILLER, 200);
        assertTrue(contacts.split(200, 60, KILLER, id -> true).isEmpty());
        contacts.hit(FIRST, 200);
        contacts.hit(SECOND, 200);
        assertEquals(Map.of(FIRST, 15, SECOND, 15), contacts.split(200, 60, KILLER, id -> true));
    }

    @Test public void aSupportExecuteCannotCollectAnotherShareOfTheSameCannon() {
        var contacts = new CannonAssists();
        contacts.hit(KILLER, 100);
        contacts.hit(FIRST, 103);
        contacts.hit(SECOND, 105);
        contacts.remove(SECOND);
        assertEquals(Map.of(FIRST, 25), contacts.split(105, 50, KILLER, id -> true));
    }

    @Test public void repeatedHitsRefreshOneContributionAndUseTheTwentyHzRoomClock() {
        var contacts = new CannonAssists();
        contacts.hit(FIRST, 0);
        contacts.hit(FIRST, 150);
        contacts.hit(SECOND, 149);
        assertEquals(Map.of(FIRST, 30), contacts.split(350, 60, KILLER, id -> true));
        assertTrue(contacts.split(351, 60, KILLER, id -> true).isEmpty());
    }

    @Test public void friendlyMinionOrTowerCanFinishWithoutPayingAbsentOrIneligibleHeroes() {
        var contacts = new CannonAssists();
        contacts.hit(FIRST, 90);
        contacts.hit(SECOND, 91);
        assertEquals(Map.of(FIRST, 30), contacts.split(100, 60, null, Set.of(FIRST)::contains));
        assertTrue(contacts.split(100, 60, null, id -> false).isEmpty());
        assertTrue(new CannonAssists().split(100, 60, null, id -> true).isEmpty());
    }

    @Test public void fourContributorsShareExactlyThirtyGold() {
        var contacts = new CannonAssists();
        for (int i = 0; i < 4; i++) contacts.hit(new UUID(1, i), 180 + i);
        var awards = contacts.split(185, 60, KILLER, id -> true);
        assertEquals(4, awards.size());
        assertEquals(30, awards.values().stream().mapToInt(Integer::intValue).sum());
        assertTrue(awards.values().stream().allMatch(value -> value == 7 || value == 8));
    }

    @Test public void reportOnlyTheActualWalletDeltaAtTheCap() {
        assertEquals(21, MatchEconomy.credit(500, 21));
        assertEquals(14, MatchEconomy.credit(500, 14));
        assertEquals(6, MatchEconomy.credit(999_994, 60));
        assertEquals(0, MatchEconomy.credit(1_000_000, 90));
        assertEquals(0, MatchEconomy.credit(60, -1));
    }

    @Test public void receiptCarriesRoomAndHeadPositionAfterTheMinionIsRemoved() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            for (boolean assist : new boolean[]{true, false}) {
                var award = new MinionBountyPacket(3, 7, 294, new Vec3(8992.5, 277.61, 8123.97),
                        assist ? 15 : 60, assist);
                MinionBountyPacket.CODEC.encode(buffer, award);
                assertEquals(award, MinionBountyPacket.CODEC.decode(buffer));
                assertFalse(buffer.isReadable());
            }
        } finally {
            buffer.release();
        }
    }
}
