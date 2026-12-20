package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.*;

public class HeroInspectionTest {
    @Test public void queryAndResponseRemainIndependentOfCombatSequences() {
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        try {
            var query = new Wire.Inspect(812);
            var data = new Wire.Inspected("{\"id\":812,\"name\":\"末影人\"}");
            Wire.Inspect.CODEC.encode(buf, query);
            Wire.Inspected.CODEC.encode(buf, data);
            assertEquals(query, Wire.Inspect.CODEC.decode(buf));
            assertEquals(data, Wire.Inspected.CODEC.decode(buf));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    @Test public void burstsAreBoundedWithoutBlockingNormalRefreshes() {
        var budget = new HeroInspection.Budget();
        for (int i = 0; i < 4; i++) assertTrue(budget.take(100));
        assertFalse(budget.take(100));
        for (int tick = 101; tick <= 200; tick++)
            assertEquals(tick % 4 == 0, budget.take(tick));
        for (int i = 0; i < 4; i++) assertTrue(budget.take(1000));
        assertFalse(budget.take(1000));
    }

    @Test public void detailedViewNormalizesTicksButPreservesRuneAndMonsterTimers() {
        var blessings = JsonParser.parseString("""
                [{"id":"blue","seconds":42,"name":"蓝","description":"回蓝","gold":987}]
                """).getAsJsonArray();
        var rune = JsonParser.parseString("""
                {"id":"rune_2","runeIcon":"phase","name":"风","description":"加速","seconds":8}
                """).getAsJsonObject();
        var states = JsonParser.parseString("""
                [{"id":"slow","name":"减速","kind":"debuff","stacks":3,"description":"减速效果","started":1},
                 {"id":"root","remaining":0},
                 {"id":"guard","shieldType":"magic","name":"蓝盾","description":"吸收法术伤害","remaining":-1}]
                """).getAsJsonArray();
        states.get(0).getAsJsonObject().addProperty("remaining", EngineClock.targetTps() + 1);
        var detail = MatchScorebook.effects(blessings, rune, states, true);
        assertEquals(4, detail.size());
        assertEquals(42, detail.get(0).getAsJsonObject().get("seconds").getAsInt());
        assertFalse(detail.get(0).getAsJsonObject().has("gold"));
        assertEquals(8, detail.get(1).getAsJsonObject().get("seconds").getAsInt());
        assertEquals("phase", detail.get(1).getAsJsonObject().get("runeIcon").getAsString());
        assertEquals("加速", detail.get(1).getAsJsonObject().get("description").getAsString());
        var slow = detail.get(2).getAsJsonObject();
        assertEquals(Set.of("id", "kind", "stacks", "description", "name", "seconds"), slow.keySet());
        assertEquals(2, slow.get("seconds").getAsInt());
        assertEquals(3, slow.get("stacks").getAsInt());
        var shield = detail.get(3).getAsJsonObject();
        assertEquals("shield", shield.get("id").getAsString());
        assertEquals(-1, shield.get("seconds").getAsInt());
        assertEquals("蓝盾", shield.get("name").getAsString());
        var compact = MatchScorebook.effects(blessings, rune, states, false);
        assertEquals(Set.of("id", "stacks", "seconds"), compact.get(2).getAsJsonObject().keySet());
        assertFalse(compact.get(0).getAsJsonObject().has("description"));
        assertEquals("phase", compact.get(1).getAsJsonObject().get("runeIcon").getAsString());
    }

    @Test public void inspectionKeepsEffectsBeyondTheTabLimit() {
        var statuses = new JsonArray();
        for (int i = 0; i < 21; i++) {
            var status = new JsonObject();
            status.addProperty("id", "effect_" + i);
            status.addProperty("remaining", 1);
            statuses.add(status);
        }
        assertEquals(16, MatchScorebook.effects(new JsonArray(), null, statuses, false).size());
        assertEquals(21, MatchScorebook.effects(new JsonArray(), null, statuses, true).size());
    }
}
