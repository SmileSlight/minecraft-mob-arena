package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import static org.junit.Assert.*;

public final class MatchBroadcastTest {
    private static final long MS = 1_000_000L;

    private static JsonObject row(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static JsonObject view(int room, int round, JsonObject... rows) {
        var state = new JsonObject();
        state.addProperty("room", room);
        state.addProperty("round", round);
        state.addProperty("side", 1);
        var events = new JsonArray();
        for (var row : rows) events.add(row);
        state.add("announcements", events);
        return state;
    }

    @Test public void repeatedAndOverlappingSnapshotsNeverRestartOrRequeueAKill() {
        var feed = new MatchBroadcast();
        var kill = row("""
                {"seq":1,"kind":"kill","side":1,"actor":"phantom","target":"enderman"}
                """);
        var tower = row("""
                {"seq":2,"kind":"tower","side":0,"lane":1,"tier":0}
                """);
        var first = view(4, 7, kill);
        var both = view(4, 7, kill, tower);
        feed.update(first, 0);
        var banner = feed.current(0);
        assertEquals("phantom", banner.actor());
        assertEquals("enderman", banner.target());
        assertTrue(banner.ally());
        feed.update(first, 300 * MS);
        feed.update(both, 700 * MS);
        feed.update(both, 1300 * MS);
        assertSame(banner, feed.current(1899 * MS));
        var second = feed.current(1900 * MS);
        assertTrue(second.tower());
        assertFalse(second.ally());
        assertSame(second, feed.current(4999 * MS));
        assertNull(feed.current(5000 * MS));
        feed.update(both, 5100 * MS);
        feed.update(first, 5200 * MS);
        assertNull(feed.current(5200 * MS));
    }

    @Test public void changingRoomOrRoundDropsOldBannersAndAcceptsFreshSequenceNumbers() {
        var feed = new MatchBroadcast();
        var old = row("""
                {"seq":14,"kind":"kill","side":0,"actor":"bee","target":"phantom"}
                """);
        var next = row("""
                {"seq":1,"kind":"death","side":1,"target":"enderman","victim":true}
                """);
        feed.update(view(4, 7, old), 0);
        feed.update(view(4, 8, next), MS);
        assertTrue(feed.current(MS).victim());
        assertEquals("你已阵亡", feed.current(MS).title());
        old.addProperty("seq", 1);
        feed.update(view(5, 8, old), 2 * MS);
        assertEquals("bee", feed.current(2 * MS).actor());
        feed.clear();
        assertNull(feed.current(3 * MS));
        feed.update(view(5, 8, old), 4 * MS);
        assertEquals("bee", feed.current(4 * MS).actor());
    }

    @Test public void sameKillUsesViewerRelativeTeamColorsAndPersonalRewards() {
        var kill = row("""
                {"kind":"kill","side":1,"actor":"phantom","target":"enderman","first":true,"mine":true,"paid":400}
                """);
        var killer = MatchBroadcast.describe(kill, 1, "幻翼", "末影人");
        assertTrue(killer.ally());
        assertTrue(killer.mine());
        assertTrue(killer.special());
        assertEquals("你 击杀了 末影人", killer.title());
        assertTrue(killer.detail().contains("第一滴血  +100"));
        assertTrue(killer.detail().contains("共得 +400 金"));
        kill.addProperty("mine", false);
        kill.addProperty("paid", 75);
        var ally = MatchBroadcast.describe(kill, 1, "幻翼", "末影人");
        assertTrue(ally.ally());
        assertFalse(ally.mine());
        assertTrue(ally.detail().contains("助攻 +75 金"));
        assertFalse(ally.detail().contains("共得"));
        kill.addProperty("victim", true);
        kill.addProperty("paid", 0);
        var victim = MatchBroadcast.describe(kill, 0, "幻翼", "末影人");
        assertFalse(victim.ally());
        assertTrue(victim.victim());
        assertTrue(victim.special());
        assertEquals("幻翼 击杀了 你", victim.title());
        assertEquals("第一滴血  +100", victim.detail());
    }

    @Test public void shutdownTakesPriorityOverMultiKillAndStreak() {
        var kill = row("""
                {"kind":"kill","side":0,"bonus":150,"streak":8,"combo":5}
                """);
        var shutdown = MatchBroadcast.describe(kill, 0, "幻翼", "末影人");
        assertTrue(shutdown.special());
        assertEquals("幻翼 终结了 末影人", shutdown.title());
        assertEquals("终结赏金  +150", shutdown.detail());
        kill.addProperty("bonus", 0);
        String[] descriptions = {"连续击杀  8", "双杀", "三杀", "四杀", "五杀"};
        for (int i = 0; i < descriptions.length; i++) {
            kill.addProperty("combo", i + 1);
            var banner = MatchBroadcast.describe(kill, 0, "幻翼", "末影人");
            assertFalse(banner.special());
            assertEquals(descriptions[i], banner.detail());
        }
    }

    @Test public void buildingAndUncreditedDeathLabelsFollowTheAffectedTeam() {
        var tower = row("""
                {"kind":"tower","side":1,"lane":2,"tier":1,"paid":60}
                """);
        var attack = MatchBroadcast.describe(tower, 1, "", "");
        assertTrue(attack.tower());
        assertTrue(attack.ally());
        assertEquals("敌方下路内塔已被摧毁", attack.title());
        assertTrue(attack.detail().contains("我方小兵"));
        assertTrue(attack.detail().contains("团队 +60 金"));
        tower.addProperty("paid", 0);
        var defense = MatchBroadcast.describe(tower, 0, "", "");
        assertFalse(defense.ally());
        assertEquals("我方下路内塔已被摧毁", defense.title());
        assertEquals("敌方小兵 拆毁", defense.detail());
        tower.addProperty("kind", "inhibitor");
        var inhibitor = MatchBroadcast.describe(tower, 0, "", "");
        assertEquals("我方下路兵营水晶已被摧毁", inhibitor.title());
        assertEquals("敌方攻城卫士出动", inhibitor.detail());
        var death = row("""
                {"kind":"death","side":1,"target":"enderman"}
                """);
        var lost = MatchBroadcast.describe(death, 0, "", "末影人");
        assertEquals("友方 末影人 已阵亡", lost.title());
        assertEquals("无人获得击杀", lost.detail());
        assertEquals("敌方 末影人 已阵亡", MatchBroadcast.describe(death, 1, "", "末影人").title());
    }
}
