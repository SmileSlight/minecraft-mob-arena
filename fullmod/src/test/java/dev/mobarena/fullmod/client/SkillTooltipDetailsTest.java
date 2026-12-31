package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public final class SkillTooltipDetailsTest {
    private static String line(String key, String ruleJson, String effectJson, int rank) {
        var rule = JsonParser.parseString(ruleJson).getAsJsonObject();
        rule.addProperty("mechanic", key);
        var effect = JsonParser.parseString(effectJson).getAsJsonObject();
        effect.addProperty("type", "buff");
        effect.addProperty("target", "enemy");
        effect.addProperty("key", key);
        var skill = JsonParser.parseString("""
                {"slot":1,"maxRank":2,"effects":[]}
                """).getAsJsonObject();
        skill.getAsJsonArray("effects").add(effect);
        return SkillTooltipDetails.lines("test", new JsonObject(), "q", skill, Map.of(key, rule), rank).getFirst();
    }

    @Test public void igniteScalesRankAndApButDoesNotScaleTheHeroCap() {
        var text = line("ignite", """
                {"name":"引燃","strength":0,"pulseScale":0.7,"heroMaxHealthCapRatio":0.02}
                """, """
                {"amount":14,"perRank":3,"apRatio":0.05}
                """, 0);
        assertTrue(text, text.contains("每秒造成 9.8/11.9 +3.5%法术强度 魔法伤害"));
        assertTrue(text, text.contains("每层每跳的基础伤害上限为目标最大生命值的 2%"));
        assertFalse(text, text.contains("14/17"));
        assertFalse(text, text.contains("最低 0"));
    }

    @Test public void igniteScalesTheFloorAndHealthBonusAsWellAsTheSpell() {
        var text = line("ignite", """
                {"name":"引燃","strength":10,"perLevel":2,"targetMaxHealthRatio":0.01,"pulseScale":0.7}
                """, """
                {"amount":12,"apRatio":0.2}
                """, 1);
        assertTrue(text, text.contains("最低 7（+1.4/级）"));
        assertTrue(text, text.contains("8.4 +14%法术强度"));
        assertTrue(text, text.contains("+ 0.7%目标最大生命值"));
        assertFalse(text, text.contains("上限"));
    }

    @Test public void poisonScalesFallbackStrengthBeforeStacking() {
        var text = line("poison", """
                {"name":"毒伤","strength":8.4,"maxStacks":4,"pulseScale":0.6,"heroMaxHealthCapRatio":0.008}
                """, """
                {"stacks":2}
                """, 1);
        assertTrue(text, text.contains("每层每秒造成 5.04 魔法伤害"));
        assertTrue(text, text.contains("每层每跳的基础伤害上限为目标最大生命值的 0.8%"));
        assertTrue(text, text.contains("2 层，最多 4 层"));
        assertFalse(text, text.contains("8.4"));
    }

    @Test public void witherScalesSelectedRankAndAd() {
        var text = line("wither", """
                {"name":"凋零","interval":10,"pulseScale":0.75,"heroMaxHealthCapRatio":0.025}
                """, """
                {"amount":7,"perRank":3,"adRatio":0.09}
                """, 2);
        assertTrue(text, text.contains("每 0.5 秒造成 7.5 +6.75%攻击力 魔法伤害"));
        assertTrue(text, text.contains("每层每跳的基础伤害上限为目标最大生命值的 2.5%"));
        assertFalse(text, text.contains("10 +9%"));
    }

    @Test public void legacyRulesKeepTheirExistingText() {
        assertEquals("敌人 · 引燃 每秒造成 最低 10 魔法伤害，持续 1 秒。",
                line("ignite", "{\"name\":\"引燃\",\"strength\":10}", "{}", 1));
        assertEquals("敌人 · 毒伤 每层每秒造成 8.4 魔法伤害，持续 1 秒。",
                line("poison", "{\"name\":\"毒伤\",\"strength\":8.4}", "{}", 1));
        assertEquals("敌人 · 凋零 每秒造成 12 +10%攻击力 魔法伤害，持续 1 秒。",
                line("wither", "{\"name\":\"凋零\"}", "{\"amount\":12,\"adRatio\":0.1}", 1));
    }
}
