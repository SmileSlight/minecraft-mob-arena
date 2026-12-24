package dev.mobarena.fullmod.client;

import com.google.gson.JsonParser;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import org.junit.Test;

import static org.junit.Assert.*;

public final class BuffDetailsTest {
    private static String hover(String row) {
        return BuffDetails.lines(JsonParser.parseString(row).getAsJsonObject()).stream()
                .map(Component::getString).collect(Collectors.joining("\n"));
    }

    @Test public void everyCatalogStatusCanDescribeAnAuthorizedScoreboardRow() {
        var definitions = ArenaCatalog.clientSnapshot().buffs();
        assertFalse(definitions.isEmpty());
        definitions.forEach((id, definition) -> {
            String tip = hover("{'id':'" + id + "','seconds':2}");
            assertTrue(id, tip.contains(definition.get("name").getAsString()));
            assertTrue(id, tip.contains(definition.get("description").getAsString()));
        });
    }

    @Test public void scoreUsesPublicDefinitionsAndVisibleStacksOnly() {
        String tip = hover("{'id':'slow','seconds':3,'stacks':2}");
        assertTrue(tip.contains("减速 ×2"));
        assertTrue(tip.contains("净化"));
        assertTrue(tip.endsWith("剩余 3 秒"));
        assertFalse(tip.contains("总时长"));
    }

    @Test public void detailedTimersFollowEngineClockAndIgnoreGenericCatalogDuration() {
        int rate = EngineClock.targetTps();
        String tip = hover("{'id':'root','remaining':" + rate / 2 + ",'duration':" + rate * 3 + "}");
        assertTrue(tip.contains("剩余 0.5 秒"));
        assertTrue(tip.endsWith("总时长 3 秒"));
        assertEquals("1 分 4 秒", BuffDetails.time(64));
        assertEquals("0.85 秒", BuffDetails.time(.85));
    }

    @Test public void permanentBlessingsAndShieldCapacityComeFromSnapshot() {
        String blessing = hover("{'id':'dragonSoul','name':'龙魂','description':'攻击力 +16。','seconds':0}");
        assertTrue(blessing.contains("攻击力 +16。"));
        assertTrue(blessing.endsWith("常驻"));
        String shield = hover("{'id':'shield','shield':36.5,'remaining':-1,'duration':0,'description':'仅吸收魔法伤害。'}");
        assertTrue(shield.contains("仅吸收魔法伤害。"));
        assertTrue(shield.contains("还可吸收 37 点伤害"));
        assertTrue(shield.endsWith("常驻"));
    }

    @Test public void internalNamesNeverShowAndKeystoneFallbackUsesRuneIcon() {
        String tip = hover("{'id':'private_status','name':'private_status','description':'status:internal_tag','seconds':12}");
        assertFalse(tip.contains("private_status"));
        assertFalse(tip.contains("internal_tag"));
        String rune = hover("{'id':'rune_0','runeIcon':'conqueror','seconds':5}");
        assertTrue(rune.contains("征服者"));
        assertTrue(rune.contains("层"));
    }
}
