package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.CombatFeedback;
import dev.mobarena.fullmod.CombatLayoutToken;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.TrainingTokens;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;

public class CombatLayoutTest {
    @BeforeClass public static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test public void hotkeysAndHudUseTheSameDisjointSlotsInBothModes() {
        for (boolean classic : new boolean[]{false, true}) {
            String skills = classic ? "QWER" : "1234";
            String summoners = classic ? "DF" : "QE";
            String items = classic ? "123456" : "RTFGVB";
            for (int code = 32; code <= 126; code++) {
                int index = skills.indexOf(code);
                assertEquals(index < 0 ? 0 : index + 2, BattleKeys.skillSlot(code, classic));
                assertEquals(summoners.indexOf(code) + 1, BattleKeys.summonerSlot(code, classic));
                assertEquals(items.indexOf(code) + 1, BattleKeys.equipmentSlot(code, classic));
                assertEquals((skills + summoners + items).indexOf(code) >= 0, BattleKeys.actionKey(code, classic));
            }
            for (int i = 0; i < 4; i++) {
                String key = String.valueOf(skills.charAt(i));
                assertEquals(key, BattleKeys.skillLabel(i + 2, classic));
                assertTrue(CombatFeedback.unlearnedSkill(i + 2, classic).getString().contains("Ctrl + " + key));
            }
            for (int i = 0; i < 2; i++) assertEquals(""+summoners.charAt(i), BattleKeys.summonerLabel(i, classic));
            for (int i = 0; i < 6; i++) assertEquals(""+items.charAt(i), BattleKeys.equipmentLabel(i, classic));
            assertEquals('M', BattleKeys.inventoryKey(true));
        }
    }

    @Test public void threeTrainingButtonsAndLastCellRemainDistinct() {
        Set<Integer> slots = new HashSet<>();
        for (TrainingTokens token : TrainingTokens.values()) {
            assertTrue(slots.add(token.index));
            for (boolean on : new boolean[]{false, true}) {
                var stack = new ItemStack(Items.PAPER);
                stack.set(DataComponents.ITEM_MODEL, token.modelId(on));
                token.mark(stack);
                assertSame(token, TrainingTokens.of(stack));
                assertFalse(CombatLayoutToken.reserved(stack));
            }
        }
        assertEquals(Set.of(9, 10, 11), slots);
        assertEquals(35, CombatLayoutToken.SLOT);
        for (boolean classic : new boolean[]{true, false}) {
            var item = CombatSettings.layoutItem(classic);
            assertEquals(classic ? CombatLayoutToken.ON : CombatLayoutToken.OFF, item.get(DataComponents.ITEM_MODEL));
            assertTrue(CombatLayoutToken.matches(item));
            assertNull(TrainingTokens.of(item));
            assertNull(ControlTokens.of(item));
        }
    }

    @Test public void retiredButtonsAreRecognizedWithoutClaimingNormalPlayerItems() {
        for (String suffix : new String[]{"on", "off"}) {
            var old = new ItemStack(Items.PAPER);
            old.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena","controls/auto_aim_" + suffix));
            assertTrue(CombatLayoutToken.reserved(old));
            assertFalse(CombatLayoutToken.matches(old));
        }
        for (var item : new ItemStack[]{new ItemStack(Items.BOOK), new ItemStack(Items.DIAMOND),
                new ItemStack(Items.ENDER_PEARL), new ItemStack(Items.PAPER)}) {
            assertNull(ControlTokens.of(item));
            assertNull(TrainingTokens.of(item));
            assertFalse(CombatLayoutToken.reserved(item));
        }
    }
}
