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
        assertEquals(Set.of("id", "kind", "stacks", "description", "name", "seconds", "remaining"), slow.keySet());
        assertEquals(2, slow.get("seconds").getAsInt());
        assertEquals(3, slow.get("stacks").getAsInt());
        var shield = detail.get(3).getAsJsonObject();
        assertEquals("shield", shield.get("id").getAsString());
        assertEquals(-1, shield.get("seconds").getAsInt());
        assertEquals("蓝盾", shield.get("name").getAsString());
        var compact = MatchScorebook.effects(blessings, rune, states, false);
        assertEquals(Set.of("id", "stacks", "seconds", "remaining"), compact.get(2).getAsJsonObject().keySet());
        assertEquals("回蓝", compact.get(0).getAsJsonObject().get("description").getAsString());
        assertFalse(compact.get(0).getAsJsonObject().has("gold"));
        assertEquals("phase", compact.get(1).getAsJsonObject().get("runeIcon").getAsString());
        assertEquals("吸收法术伤害", compact.get(3).getAsJsonObject().get("description").getAsString());
    }

    @Test public void publicBuffsKeepExactTimersAndShieldCapacityOnlyWhileVisible() {
        var blessings = JsonParser.parseString("""
                [{"id":"dragon1","seconds":0,"remaining":-1,"duration":0,"name":"亚龙之力","description":"攻击力 +4。"}]
                """).getAsJsonArray();
        var rune = JsonParser.parseString("""
                {"id":"rune_1","runeIcon":"hail","name":"丛刃","description":"提高攻击速度。","seconds":1,"remaining":8,"duration":180}
                """).getAsJsonObject();
        var statuses = JsonParser.parseString("""
                [{"id":"guard","name":"守护","shieldType":"magic","shield":23.5,"description":"仅吸收魔法伤害。",
                  "remaining":11,"duration":120,"started":412,"hero":"secret"}]
                """).getAsJsonArray();
        for (boolean detailed : new boolean[]{true, false}) {
            var data = MatchScorebook.effects(blessings, rune, statuses, detailed);
            assertEquals(-1, data.get(0).getAsJsonObject().get("remaining").getAsInt());
            assertEquals(0, data.get(0).getAsJsonObject().get("duration").getAsInt());
            assertEquals(8, data.get(1).getAsJsonObject().get("remaining").getAsInt());
            assertEquals(180, data.get(1).getAsJsonObject().get("duration").getAsInt());
            var shield = data.get(2).getAsJsonObject();
            assertEquals(23.5, shield.get("shield").getAsDouble(), 0);
            assertEquals(11, shield.get("remaining").getAsInt());
            assertEquals(120, shield.get("duration").getAsInt());
            assertEquals("仅吸收魔法伤害。", shield.get("description").getAsString());
            assertFalse(shield.has("started"));
            assertFalse(shield.has("hero"));
            var view = new JsonObject();
            view.addProperty("level", 3);
            view.add("effects", data);
            var history = new MatchScorebook.History();
            history.update(15, true, view);
            assertSame(data, history.read(false).get("effects"));
            history.update(16, false, view);
            assertFalse(history.read(false).has("effects"));
        }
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
