package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.ArrayList;
import java.util.List;

/** Immutable user settings, deliberately separate from the temporary match hero and wallet. */
record RuneTemplates(List<String> pages, int defaultSlot) {
    static final Codec<RuneTemplates> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("pages").forGetter(RuneTemplates::pages),
            Codec.INT.optionalFieldOf("default_slot", -1).forGetter(RuneTemplates::defaultSlot)
    ).apply(i, RuneTemplates::new));
    static final RuneTemplates EMPTY = new RuneTemplates(List.of(), -1);

    RuneTemplates {
        var safe = new ArrayList<String>(RuneBook.SLOTS);
        for (int i = 0; i < RuneBook.SLOTS; i++) {
            String value = i < pages.size() ? pages.get(i) : "";
            safe.add(RuneBook.valid(value) ? value : "");
        }
        pages = List.copyOf(safe);
        if (defaultSlot < 0 || defaultSlot >= pages.size() || pages.get(defaultSlot).isEmpty()) defaultSlot = -1;
    }

    String select(String recommendation) {
        return defaultSlot < 0 ? recommendation : pages.get(defaultSlot);
    }

    RuneTemplates save(int slot, String code) {
        if (slot < 0 || slot >= pages.size() || !RuneBook.valid(code)) return this;
        var updated = new ArrayList<>(pages);
        updated.set(slot, code);
        return new RuneTemplates(updated, defaultSlot);
    }

    RuneTemplates use(int slot) {
        return slot == -1 || slot >= 0 && slot < pages.size() && !pages.get(slot).isEmpty()
                ? new RuneTemplates(pages, slot) : this;
    }
}
