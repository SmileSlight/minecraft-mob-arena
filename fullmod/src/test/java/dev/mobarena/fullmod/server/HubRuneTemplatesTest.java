package dev.mobarena.fullmod.server;

import com.mojang.serialization.JsonOps;
import dev.mobarena.fullmod.match.RuneBook;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class HubRuneTemplatesTest {
    private static final String MARKSMAN = RuneBook.recommend("skeleton", "bot");
    private static final String TANK = RuneBook.recommend("warden", "top");

    @Test public void lobbyEditsAndDraftEditsSharePagesButDoNotReplaceAnActiveChoice() {
        var preferences = RuneTemplates.EMPTY;
        for (int i = 0; i < RuneBook.SLOTS; i++) {
            String code = i % 2 == 0 ? MARKSMAN : TANK;
            var edit = preferences.edit("rune_save", i + code);
            assertEquals(code, edit.savedCode());
            preferences = edit.updated();
        }
        preferences = preferences.edit("rune_default", "3").updated();
        var encoded = RuneTemplates.CODEC.encodeStart(JsonOps.INSTANCE, preferences).getOrThrow();
        var restored = RuneTemplates.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow();
        assertEquals(TANK, restored.select(MARKSMAN));
        var preview = restored.view(MARKSMAN, MARKSMAN);
        assertEquals(3, preview.get("defaultSlot").getAsInt());
        assertEquals(4, preview.getAsJsonArray("templates").size());
        assertEquals(TANK, preview.getAsJsonArray("templates").get(3).getAsString());
        assertEquals(MARKSMAN, preview.get("code").getAsString());
        var changed = restored.edit("rune_save", "3" + MARKSMAN).updated();
        assertEquals(MARKSMAN, changed.select(TANK));
        assertEquals(TANK, changed.edit("rune_default", "-1").updated().select(TANK));
        assertEquals(TANK, restored.select(MARKSMAN));
    }

    @Test public void legacyTemplatesKeepDefaultsAndMigrateOnlyWhenReadingOldData() {
        var raw = com.google.gson.JsonParser.parseString("""
                {"pages":["000001110212","400103120102","410112110022","bad"],"default_slot":2}
                """);
        var migrated = RuneTemplates.CODEC.parse(JsonOps.INSTANCE, raw).getOrThrow();
        assertEquals("tempo", RuneBook.chosen(migrated.pages().get(0)).getFirst().id());
        assertEquals("aery", RuneBook.chosen(migrated.pages().get(1)).getFirst().id());
        assertEquals("guardian", RuneBook.chosen(migrated.select(MARKSMAN)).getFirst().id());
        assertEquals(2, migrated.defaultSlot());
        assertEquals("", migrated.pages().get(3));
        var saved = RuneTemplates.CODEC.encodeStart(JsonOps.INSTANCE, migrated).getOrThrow();
        assertEquals(1, saved.getAsJsonObject().get("rune_version").getAsInt());
        assertEquals(migrated, RuneTemplates.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
        // Even a new page that looks like an old one must survive the next login unchanged.
        var explicit = RuneTemplates.EMPTY.save(0, "000001110212").use(0);
        var encoded = RuneTemplates.CODEC.encodeStart(JsonOps.INSTANCE, explicit).getOrThrow();
        assertEquals(explicit, RuneTemplates.CODEC.parse(JsonOps.INSTANCE, encoded).getOrThrow());
    }

    @Test public void invalidIntentsCannotOverwritePagesOrUnstarTheDefault() {
        var original = RuneTemplates.EMPTY.save(0, TANK).use(0);
        for (String value : List.of("", "00", "3", "-2", "1", "/", "4", "００")) {
            var change = original.edit("rune_default", value);
            assertSame(original, change.updated());
            assertTrue(change.savedCode().isEmpty());
        }
        for (String value : List.of("", "0", "0bad", "1" + TANK + TANK, "4" + TANK, "/" + TANK)) {
            var change = original.edit("rune_save", value);
            assertSame(original, change.updated());
            assertTrue(change.savedCode().isEmpty());
        }
        assertSame(original, original.edit("rune_lock", MARKSMAN).updated());
        assertSame(original, original.edit("rune_edit", MARKSMAN).updated());
    }
}
