package dev.mobarena.fullmod.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.SummonerBook;
import org.junit.Test;
import static org.junit.Assert.*;

public class SummonerDraftTest {
    private static JsonObject data(String q, String e) {
        var page = new JsonObject();
        var pair = new JsonArray();
        pair.add(q);
        pair.add(e);
        page.add("spells", pair);
        return page;
    }

    @Test public void eachSpellCanBePlacedOnEitherKeyAndSwappingDoesNotDuplicateIt() {
        var page = new SummonerDraft();
        assertEquals(9, SummonerBook.IDS.size());
        for (String id : SummonerBook.IDS) for (int key = 0; key < 2; key++) {
            page.update(data("blink", "heal"), true, false);
            page.focus(key);
            page.choose(id);
            assertEquals(id, page.id(key));
            assertEquals(1 - key, page.slot());
            assertNotEquals(page.id(0), page.id(1));
            assertFalse(page.swap().isEmpty());
            assertEquals(id, page.id(1 - key));
        }
    }

    @Test public void snapshotAcknowledgingAnOlderClickDoesNotEraseANewerClick() {
        var page = new SummonerDraft();
        page.update(data("blink", "smite"), true, false);
        assertEquals("ignite,smite", page.choose("ignite"));
        assertEquals("ignite,ghost", page.choose("ghost"));
        page.update(data("ignite", "smite"), false, false);
        assertEquals("ghost", page.id(1));
        page.update(data("ignite", "ghost"), false, false);
        assertEquals("ghost,ignite", page.swap());
        page.update(data("blink", "heal"), false, true);
        assertEquals("blink", page.id(0));
        assertEquals("heal", page.id(1));
    }

    @Test public void chineseCaptionsDoNotSplitRangesOrLeaveLeadingPunctuation() {
        var lines = RunePanel.Caption.split("英雄回复 10.5～30%，持续 1 秒。", 10,
                (text, width) -> text.substring(0, Math.min(text.length(), width)));
        assertTrue(lines.stream().anyMatch(s -> s.contains("10.5～30%")));
        assertTrue(lines.stream().noneMatch(s -> s.startsWith("，") || s.startsWith("。")));
    }

    @Test public void hexflashAndMalformedSnapshotsAreNeverAcceptedAsLoadouts() {
        var page = new SummonerDraft();
        page.update(data("blink", "blink"), true, false);
        assertFalse(page.ready());
        page.update(new JsonObject(), true, false);
        assertTrue(page.swap().isEmpty());
        page.update(data("blink", "heal"), true, false);
        assertTrue(page.choose("hexflash").isEmpty());
        assertEquals("blink", page.id(0));
        assertEquals(0, page.slot());
    }
}
