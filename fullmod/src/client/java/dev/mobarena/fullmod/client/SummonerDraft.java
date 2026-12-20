package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.List;

/** A server snapshot acknowledges one draft edit. Never roll back a faster sequence of local clicks. */
final class SummonerDraft {
    private List<String> pair = List.of();
    private List<String> recommended = List.of();
    private int slot;
    private boolean pending;

    void update(JsonObject data, boolean changed, boolean locked) {
        var next = read(data, "spells");
        if (changed || locked || !pending || pair.equals(next)) {
            pair = next;
            pending = false;
        }
        if (changed) slot = 0;
        recommended = read(data, "recommendedSpells");
    }

    private static List<String> read(JsonObject data, String key) {
        if (!data.has(key) || !data.get(key).isJsonArray()) return List.of();
        var a = data.getAsJsonArray(key);
        if (a.size() != 2 || !a.get(0).isJsonPrimitive() || !a.get(1).isJsonPrimitive()) return List.of();
        var ids = List.of(a.get(0).getAsString(), a.get(1).getAsString());
        return SummonerBook.valid(ids) ? ids : List.of();
    }

    boolean ready() { return pair.size() == 2; }
    String id(int index) { return pair.get(index); }
    int slot() { return slot; }
    void focus(int index) { if (index == 0 || index == 1) slot = index; }
    int position(String id) { return pair.indexOf(id); }
    boolean recommended(String id) { return recommended.contains(id); }

    String swap() {
        return ready() ? change(pair.reversed()) : "";
    }

    String choose(String id) {
        if (!ready() || !SummonerBook.IDS.contains(id)) return "";
        String edit = change(SummonerBook.pick(pair, slot, id));
        slot = 1 - slot;
        return edit;
    }

    private String change(List<String> next) {
        if (next.equals(pair) || !SummonerBook.valid(next)) return "";
        pair = List.copyOf(next);
        pending = true;
        return String.join(",", pair);
    }
}
