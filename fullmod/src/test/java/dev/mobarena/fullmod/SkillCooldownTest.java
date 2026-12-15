package dev.mobarena.fullmod;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.SkillValues;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SkillCooldownTest {
    @Test public void ranksResolveBeforeHasteAndNeverExceedTheLearnableCap() {
        var spell = new JsonObject();
        spell.addProperty("slot", 4);
        spell.addProperty("maxRank", 5);
        spell.addProperty("cooldown", 60);
        spell.addProperty("cooldownPerRank", -7);
        assertEquals(60, SkillValues.cooldownSeconds(spell, 0), 0);
        assertEquals(53, SkillValues.cooldownSeconds(spell, 2), 0);
        assertEquals(46, SkillValues.cooldownSeconds(spell, 5), 0);
        assertEquals(46 * 40, SkillValues.cooldownTicks(spell, 3, 50, 60));
        assertEquals(60 * 20, SkillValues.cooldownTicks(spell, 1, -10, 20));
    }

    @Test public void basicSkillAndUnrankedReactionKeepTheirOwnTimers() {
        var spell = new JsonObject();
        spell.addProperty("slot", 2);
        spell.addProperty("maxRank", 5);
        spell.addProperty("cooldown", 7.25);
        spell.addProperty("cooldownPerRank", -.5);
        assertEquals(315, SkillValues.cooldownTicks(spell, 5, 0, 60));
        spell.remove("cooldownPerRank");
        spell.addProperty("slot", 0);
        assertEquals(435, SkillValues.cooldownTicks(spell, 4, 0, 60));
    }
}
