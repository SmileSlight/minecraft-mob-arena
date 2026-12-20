package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.ArrayList;
import java.util.List;

/** Immutable user settings, deliberately separate from the temporary match hero and wallet. */
record RuneTemplates(List<String> pages, int defaultSlot) {
    static final Codec<RuneTemplates> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("pages").forGetter(RuneTemplates::pages),
            Codec.INT.optionalFieldOf("default_slot", -1).forGetter(RuneTemplates::defaultSlot),
            Codec.INT.optionalFieldOf("rune_version", 0).forGetter(page -> 1)
    ).apply(i, (pages, slot, version) -> new RuneTemplates(version == 0
            ? pages.stream().limit(RuneBook.SLOTS).map(RuneTemplates::migrate).toList() : pages, slot)));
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

    // The old 12-digit page overlaps the new encoding. Only unversioned attachments are migrated.
    // Rows below map old left/right choices to the nearest available play style in the new tree.
    private static final String[] OLD_KEYS = {"12", "01", "10", "10"};
    private static final String[][] OLD_ROWS = {
        {"12", "02", "01"}, // attack speed and sustained attacks
        {"02", "02", "10"}, // burst and pursuit
        {"12", "02", "02"}, // spell power or mana
        {"01", "20", "02"}  // durability and tenacity
    };

    private static String migrate(String old) {
        if (!RuneBook.valid(old)) return "";
        String limits = "411114222222";
        for (int i = 0; i < old.length(); i++) if (old.charAt(i) > limits.charAt(i)) return "";
        int primary = old.charAt(0) - '0', secondary = old.charAt(5) - '0';
        int key = old.charAt(1) - '0';
        char[] next = old.toCharArray();
        // Spring heals map to Aery. Paired shields map to Guardian. Avoid colliding with the other path.
        int p = primary == 4 ? 2 + key : primary;
        int s = secondary == 4 ? (p == 3 ? 2 : 3) : secondary;
        if (p == s) s = p == 3 ? 2 : 3;
        next[0] = (char) ('0' + p);
        next[1] = primary == 4 ? (key == 0 ? '0' : '2') : OLD_KEYS[p].charAt(key);
        next[5] = (char) ('0' + s);
        for (int row = 0; row < 3; row++) {
            next[2 + row] = remap(p, row, old.charAt(2 + row) - '0', primary == 4);
            int slot = old.charAt(6 + row) - '1';
            if (slot >= 0) next[6 + row] = (char) (1 + remap(s, row, slot, secondary == 4));
        }
        next[9] = old.charAt(9) == '2' ? '1' : old.charAt(10) == '0' ? '2' : '0';
        return new String(next);
    }

    private static char remap(int path, int row, int choice, boolean support) {
        if (!support) return OLD_ROWS[path][row].charAt(choice);
        return (path == 2 ? "200" : "121").charAt(row);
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

    /** Both the lobby and draft must validate the exact same wire values. */
    record Edit(RuneTemplates updated, String savedCode, String notice) {}

    Edit edit(String action, String value) {
        if (action.equals("rune_save")) {
            if (value.isEmpty()) return new Edit(this, "", "请选择模板位置");
            int slot = value.charAt(0) - '0';
            String code = value.substring(1);
            var updated = save(slot, code);
            return updated == this ? new Edit(this, "", "无法保存此符文组合")
                    : new Edit(updated, code, "已保存到模板 " + (slot + 1));
        }
        if (action.equals("rune_default")) {
            int slot = value.equals("-1") ? -1
                    : value.length() == 1 && value.charAt(0) >= '0' ? value.charAt(0) - '0' : -2;
            var updated = use(slot);
            if (updated == this) return new Edit(this, "", "请先保存模板");
            return new Edit(updated, "", slot == -1 ? "以后默认使用推荐符文" : "以后默认使用模板 " + (slot + 1));
        }
        return new Edit(this, "", "不支持的符文操作");
    }

    JsonObject view(String code, String recommendation) {
        var data = new JsonObject();
        var slots = new JsonArray();
        pages.forEach(slots::add);
        data.add("templates", slots);
        data.addProperty("defaultSlot", defaultSlot);
        data.addProperty("code", code);
        data.addProperty("recommended", recommendation);
        return data;
    }
}
