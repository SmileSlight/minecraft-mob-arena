package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.server.HeroProfile.Entry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Decode once, including profiles nested in match/hub return states. Ranks already use Q/W/E/R order. */
final class HeroProfileV20 {
    private HeroProfileV20() {}

    static HeroProfile decode(String hero, Map<String, Entry> entries, List<ItemStack> escrow, int selected,
                              Optional<Entry> beforeTraining, boolean tonic, boolean migrated) {
        if (!migrated) {
            entries = new HashMap<>(entries);
            entries.replaceAll(HeroProfileV20::upgrade);
            beforeTraining = beforeTraining.map(entry -> upgrade(hero, entry));
        }
        return new HeroProfile(hero, entries, escrow, selected, beforeTraining, tonic);
    }

    private static Entry upgrade(String hero, Entry entry) {
        var oldIds = switch (hero) {
            case "stray" -> List.of("fletch", "iceblind", "snowshoe", "thaw");
            case "bogged", "parched", "illusioner" -> List.of("q", "w", "e", "r");
            case "creeper", "charged_creeper" -> List.of("spark", "leap", "defuse", "overload");
            default -> null;
        };
        if (oldIds == null) return entry;
        var definition = ArenaCatalog.snapshot().hero(hero);
        var skills = obj(definition, "skills");
        var resource = obj(definition, "resource");
        if (skills.has(oldIds.getFirst()) || !str(resource, "type", "").equals("mana")) return entry;

        var old = entry.skillCooldowns();
        var ends = new ArrayList<>(entry.cooldowns());
        var saved = new HashMap<String, Long>();
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject();
            int slot = integer(skill, "slot", 0) - 1;
            if (slot < 0 || slot >= 4 || !str(skill, "trigger", "cast").equals("cast")) continue;
            String previous = oldIds.get(slot), id = row.getKey();
            long ready = old.getOrDefault(previous, ends.get(slot));
            if (hero.equals("bogged") && slot == 1 && old.containsKey("@charge/w/0")) {
                // Old W had 2/3 stores. A partially spent queue still allowed an immediate cast.
                int last = entry.build().ranks().get(slot) >= 3 ? 2 : 1;
                ready = old.containsKey("@charge/w/" + last) ? old.get("@charge/w/0") : 0L;
            }
            if (ready > 0 && skill.has("charges")) {
                // Illusioner's new stores become available together when the previous lock expires.
                int count = SkillLifecycle.maxCharges(skill, entry.build().ranks().get(slot));
                for (int n = 0; n < count; n++) saved.put("@charge/" + id + "/" + n, ready);
                ready = 0;
            }
            ends.set(slot, ready);
            if (ready > 0) saved.put(id, ready);
            var windup = old.get("@windup/" + previous);
            if (windup != null) saved.put("@windup/" + id, windup);
        }
        // Rage and energy have no mana-equivalent. Preserve the one hero already using mana.
        float mana = hero.equals("illusioner") ? entry.energy()
                : (float)num(resource, "initial", num(resource, "max", 0));
        return new Entry(entry.build(), mana, ends, saved, entry.riderV6Slots());
    }
}
