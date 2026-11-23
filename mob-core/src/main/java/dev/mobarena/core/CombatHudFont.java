package dev.mobarena.core;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;

final class CombatHudFont {
    private static final Key HUD = Key.key("mobarena:combat_hud");
    private static final Key HINT = Key.key("mobarena:combat_hint");
    private static final String NUMBERS = "0123456789/.+-";

    // Every panel returns the pen to the screen centre. The client's width calculation therefore
    // stays at zero regardless of the number of digits, GUI scale, or current skill hint.
    static Component display(int hpStep, String hp, int resourcePalette, int resourceStep,
                             String resource, String hint, int mountRows, int creativeLevel, int xpStep) {
        StringBuilder row = new StringBuilder();
        panel(row, -91, 0, hpStep, hp);
        if (creativeLevel > 0) {
            move(row, -91);
            row.append((char)(0xea00 + xpStep)); // 182 visible pixels and one glyph advance.
            move(row, -92);
            String level = Integer.toString(creativeLevel);
            move(row, -2 * level.length());
            for (char digit : level.toCharArray()) row.append((char)(0xe550 + digit - '0'));
            move(row, -2 * level.length());
        }
        Component result = Component.text(row.toString()).font(HUD);
        row.setLength(0);
        panel(row, 10, resourcePalette, resourceStep, resource);
        Key rowFont = mountRows == 0 ? HUD : Key.key("mobarena:combat_hud_mounted_" + mountRows);
        result = result.append(Component.text(row.toString()).font(rowFont));
        if (hint.isEmpty()) return result;
        int width = hint.codePoints().map(c -> c == ' ' ? 4 : c >= '!' && c <= '~' ? 5 : 9).sum();
        var left = new StringBuilder();
        var right = new StringBuilder();
        move(left, -(width / 2));
        move(right, -(width - width / 2));
        return result.append(Component.text(left.toString()).font(HUD))
                .append(Component.text(hint).font(HINT))
                .append(Component.text(right.toString()).font(HUD));
    }

    private static void panel(StringBuilder row, int start, int palette, int step, String label) {
        move(row, start);
        row.append((char) (0xe400 + 64 * palette + step));
        int width = 0;
        StringBuilder digits = new StringBuilder();
        for (char c : label.toCharArray()) {
            int index = NUMBERS.indexOf(c);
            if (index < 0) continue;
            digits.append((char) (0xe550 + index));
            width += c == '.' ? 2 : 4;
        }
        int labelStart = (81 - width) / 2;
        move(row, labelStart - 82);
        row.append(digits);
        move(row, -start - labelStart - width);
    }

    private static void move(StringBuilder out, int amount) {
        while (amount != 0) {
            int step = Math.clamp(amount, -256, 256);
            out.append((char) (step > 0 ? 0xe600 + step : 0xe710 - step));
            amount -= step;
        }
    }
}
