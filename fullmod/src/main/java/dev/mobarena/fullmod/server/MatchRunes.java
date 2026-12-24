package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.RuneBook;
import dev.mobarena.fullmod.match.SummonerBook;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** Personal templates persist in player data. Choices and effects live in just this room's round. */
final class MatchRunes {
    private static AttachmentType<RuneTemplates> templates;
    private final Map<UUID, Page> pages = new HashMap<>();

    private static final class Page {
        final boolean bot;
        final String recommended;
        final List<String> recommendedSpells;
        List<String> spells;
        boolean locked;
        String code;
        RuneEffects effects;

        Page(MatchDraft.Seat seat, String lane, RuneTemplates saved) {
            locked = bot = seat.bot;
            recommended = RuneBook.recommend(seat.hero, lane);
            spells = recommendedSpells = SummonerBook.recommend(seat.hero, lane);
            choose(saved.select(recommended));
        }

        void choose(String value) {
            if (value.equals(code)) return;
            code = value;
            effects = new RuneEffects(code);
        }
    }

    static void register() {
        if (templates == null) templates = AttachmentRegistry.create(HeroKit.id("rune_templates"),
                b -> b.persistent(RuneTemplates.CODEC).copyOnDeath());
    }

    private static RuneTemplates saved(ServerPlayer player) {
        return player.getAttachedOrElse(templates, RuneTemplates.EMPTY);
    }

    void prepare(MatchDraft draft, List<ServerPlayer> players) {
        pages.clear();
        var personal = new HashMap<UUID, RuneTemplates>();
        for (var player : players) personal.put(player.getUUID(), saved(player));
        for (var seat : draft.seats.values()) {
            var settings = seat.bot ? RuneTemplates.EMPTY : personal.getOrDefault(seat.id, RuneTemplates.EMPTY);
            pages.put(seat.id, new Page(seat, draft.recommendedLane(seat), settings));
        }
    }

    boolean ready() {
        return !pages.isEmpty() && pages.values().stream().allMatch(page -> page.locked);
    }

    String act(ServerPlayer player, String action, String value) {
        var page = pages.get(player.getUUID());
        if (page == null || page.bot) return "没有可编辑的符文页";
        if (page.locked) return "本局符文和召唤师技能已锁定";
        switch (action) {
            case "spells" -> {
                var pair = SummonerBook.parse(value);
                if (pair.isEmpty()) return "请选择两个不同的召唤师技能";
                page.spells = pair;
            }
            case "rune_edit", "rune_lock" -> {
                if (!RuneBook.valid(value)) return "符文组合无效";
                page.choose(value);
                page.locked = action.equals("rune_lock");
            }
            case "rune_save", "rune_default" -> {
                var edit = editTemplates(player, action, value);
                if (!edit.savedCode().isEmpty()) page.choose(edit.savedCode());
                return edit.notice();
            }
            default -> { }
        }
        return "";
    }

    /** Changing a personal template does not replace the page of a round in progress. */
    static RuneTemplates.Edit editTemplates(ServerPlayer player, String action, String value) {
        var current = saved(player);
        var edit = current.edit(action, value);
        if (!current.equals(edit.updated())) player.setAttached(templates, edit.updated());
        return edit;
    }

    static void writeLobby(ServerPlayer player, JsonObject json) {
        var settings = saved(player);
        String hero = "skeleton";
        String recommended = RuneBook.recommend(hero, "bot");
        var data = settings.view(settings.select(recommended), recommended);
        data.addProperty("hero", hero);
        data.addProperty("locked", false);
        json.add("runes", data);
    }

    void write(ServerPlayer player, JsonObject json) {
        var page = pages.get(player.getUUID());
        if (page == null || page.bot) return;
        var data = saved(player).view(page.code, page.recommended);
        data.addProperty("locked", page.locked);
        data.add("spells", spellPair(page.spells));
        data.add("recommendedSpells", spellPair(page.recommendedSpells));
        int ready = 0, total = 0;
        for (var other : pages.values()) if (!other.bot) {
            if (other.locked) ready++;
            total++;
        }
        data.addProperty("ready", ready);
        data.addProperty("total", total);
        json.add("runes", data);
    }

    private static JsonArray spellPair(List<String> spells) {
        var pair = new JsonArray(2);
        spells.forEach(pair::add);
        return pair;
    }

    /** Immutable Q/E choices for this round, retained through reconnects. */
    List<String> spells(UUID id) {
        var page = pages.get(id);
        return page == null ? List.of("blink", "heal") : page.spells;
    }

    String keystone(UUID id) {
        var page = pages.get(id);
        return page == null ? "" : page.effects.stone.name();
    }

    int path(UUID id) {
        var page = pages.get(id);
        return page == null ? -1 : page.code.charAt(0) - '0';
    }

    int key(UUID id) {
        var page = pages.get(id);
        return page == null ? -1 : page.code.charAt(1) - '0';
    }

    JsonObject buff(UUID id, int now) {
        var page = pages.get(id);
        if (page == null || page.effects.layers(now) == 0) return null;
        var effect = page.effects;
        var row = new JsonObject();
        row.addProperty("runeIcon", effect.stone.id());
        row.addProperty("id", "rune_" + path(id));
        row.addProperty("name", effect.stone.name() + (effect.layers(now) > 1 ? " ×" + effect.layers(now) : ""));
        row.addProperty("description", effect.stone.description());
        int remaining = effect.remaining(now);
        row.addProperty("seconds", (remaining + 19) / 20);
        row.addProperty("remaining", remaining == 0 ? -1 : EngineClock.legacyTicksToEngine(remaining));
        row.addProperty("duration", EngineClock.legacyTicksToEngine(effect.duration()));
        return row;
    }

    void writeBuff(ServerPlayer player, JsonObject json, int now) {
        JsonObject active = buff(player.getUUID(), now);
        if (active == null) return;
        if (!json.has("buffs")) json.add("buffs", new JsonArray());
        json.getAsJsonArray("buffs").add(active);
    }

    RuneEffects effects(UUID id) {
        var page = pages.get(id);
        return page == null ? new RuneEffects("") : page.effects;
    }
}
