package dev.mobarena.fullmod.match;

import java.util.HashSet;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.*;

public class RuneBookTest {
    @Test public void everyReferenceEntryIsAddressableAndExplained() {
        assertEquals(List.of("精密", "主宰", "巫术", "坚决", "启迪"),
                RuneBook.PATHS.stream().map(RuneBook.Path::name).toList());
        assertEquals(16, RuneBook.PATHS.stream().mapToInt(p -> p.keys().size()).sum());
        // Sorcery's first row has four distinct effects, despite the document's heading.
        assertEquals(46, RuneBook.PATHS.stream().flatMap(p -> p.rows().stream()).mapToInt(List::size).sum());
        var reachable = new HashSet<String>();
        for (int p = 0; p < 5; p++) {
            for (int s = 0; s < 5; s++) {
                if (p == s) continue;
                String initial = RuneBook.pick(RuneBook.pick("300000110020", 0, p), 5, s);
                var primary = RuneBook.PATHS.get(p);
                var secondary = RuneBook.PATHS.get(s);
                for (int index = 1; index < 12; index++) {
                    if (index == 5) continue;
                    List<RuneBook.Rune> row = index == 1 ? primary.keys()
                            : index <= 4 ? primary.rows().get(index - 2)
                            : index <= 8 ? secondary.rows().get(index - 6)
                            : RuneBook.SHARDS.get(index - 9);
                    int shift = index >= 6 && index <= 8 ? 1 : 0;
                    for (int j = 0; j < row.size(); j++) {
                        var rune = row.get(j);
                        String page = RuneBook.pick(initial, index, j + shift);
                        assertTrue(page, RuneBook.valid(page));
                        assertTrue(rune.id(), RuneBook.chosen(page).contains(rune));
                        assertFalse(rune.name().isBlank());
                        assertFalse(rune.description().isBlank());
                        reachable.add(rune.id());
                        for (int path = 0; path < 5; path++) {
                            assertTrue(RuneBook.valid(RuneBook.pick(page, 0, path)));
                            assertTrue(RuneBook.valid(RuneBook.pick(page, 5, path)));
                        }
                    }
                    int bad = row.size() + shift;
                    assertEquals(initial, RuneBook.pick(initial, index, bad));
                    char[] malformed = initial.toCharArray();
                    malformed[index] = (char) ('0' + bad);
                    assertFalse(RuneBook.valid(new String(malformed)));
                }
            }
        }
        assertEquals(71, reachable.size());
    }

    @Test public void fourSorceryChoicesIncludeBothOptionsFromTheCombinedReferenceCell() {
        String page = RuneBook.recommend("ghast", "mid");
        assertEquals('2', page.charAt(0));
        assertEquals(List.of("null_orb", "axiom", "manaflow", "nimbus"),
                RuneBook.PATHS.get(2).rows().getFirst().stream().map(RuneBook.Rune::id).toList());
        assertEquals("nimbus", RuneBook.chosen(RuneBook.pick(page, 2, 3)).get(1).id());
        String swapped = RuneBook.pick(page, 5, 2);
        var result = RuneBook.chosen(RuneBook.pick(swapped, 6, 4));
        assertEquals("nimbus", result.get(4).id());
    }

    @Test public void recommendationsReflectBothRoleAndCombatStyle() {
        assertEquals("tempo", key("skeleton", "bot"));
        assertEquals("first_strike", key("piglin", "bot"));
        assertEquals("grasp", key("warden", "top"));
        assertEquals("aftershock", key("warden", "jungle"));
        assertEquals("glacial", key("warden", "support"));
        assertEquals("guardian", key("iron_golem", "support"));
        assertEquals("aery", key("bee", "support"));
        assertEquals("comet", key("bee", "mid"));
        assertEquals("phase", key("ender_dragon", "top"));
        assertEquals("comet", key("ender_dragon", "mid"));
        assertTrue(RuneBook.valid(RuneBook.recommend(null, null)));
    }

    private static String key(String hero, String lane) {
        return RuneBook.chosen(RuneBook.recommend(hero, lane)).getFirst().id();
    }
}
