package dev.mobarena.fullmod.match;

import java.util.List;

/** Shared draft validation and spell values. Ranges are blocks and cooldowns are seconds before haste. */
public final class SummonerBook {
    private SummonerBook() {}

    public static final List<String> IDS = MatchItems.SPELLS.stream()
            .filter(spell -> spell != MatchItems.HEXFLASH).map(MatchItems.Item::id).toList();
    public static final int UNLEASHED_SECONDS = 600;
    public static final int FIRST_EVOLUTION = 20, FINAL_EVOLUTION = 35;
    public static final int SMITE_CHARGES = 2;

    public static boolean valid(List<String> pair) {
        return pair != null && pair.size() == 2 && pair.get(0) != null && pair.get(1) != null
                && !pair.get(0).equals(pair.get(1)) && IDS.containsAll(pair);
    }

    /** A malformed or stale packet must never force a selection back to defaults. */
    public static List<String> parse(String value) {
        if (value == null || value.length() > 32) return List.of();
        var pair = List.of(value.split(",", -1));
        return valid(pair) ? pair : List.of();
    }

    /** Picking the other slot's spell swaps both bindings, preserving the two-distinct-spells invariant. */
    public static List<String> pick(List<String> pair, int index, String id) {
        if (!valid(pair) || index < 0 || index > 1 || id == null || !IDS.contains(id)) return pair;
        if (pair.get(1 - index).equals(id)) return List.of(pair.get(1), pair.get(0));
        return index == 0 ? List.of(id, pair.get(1)) : List.of(pair.get(0), id);
    }

    public static List<String> recommend(String hero, String lane) {
        String secondary = switch (lane == null ? "" : lane) {
            case "jungle" -> "smite";
            case "top" -> switch (hero == null ? "" : hero) {
                case "giant", "husk", "iron_golem", "zombie", "mutant_zombie" -> "ghost";
                default -> "teleport";
            };
            case "support" -> "exhaust";
            case "bot" -> "parched".equals(hero) || "stray".equals(hero) ? "cleanse" : "heal";
            default -> "法师".equals(HeroRoles.profession(hero)) ? "barrier" : "ignite";
        };
        return List.of("blink", secondary);
    }

    public static double range(String id) {
        return switch (id) {
            case "blink" -> 4;
            case "hexflash" -> 4.25;
            case "ignite", "smite" -> 6;
            case "exhaust" -> 6.5;
            case "heal" -> 8.5;
            case "teleport" -> Double.POSITIVE_INFINITY;
            default -> 0;
        };
    }

    public static int cooldown(String id, int elapsedSeconds) {
        if ("teleport".equals(id) && elapsedSeconds >= UNLEASHED_SECONDS) return 240;
        var spell = MatchItems.find(id);
        return spell != null && MatchItems.SPELLS.contains(spell) ? spell.cooldownSeconds() : 0;
    }

    private static int growth(int level) { return Math.clamp(level, 1, 18) - 1; }
    public static int ignite(int level) { return 70 + 20 * growth(level); }
    public static int heal(int level) { return 80 + 14 * growth(level); }
    public static int barrier(int level) { return 120 + (int) Math.round(360d * growth(level) / 17); }
    public static double ghost(int level) { return .24 + .24 * growth(level) / 17; }
    public static int smite(int camps) { return camps >= FINAL_EVOLUTION ? 1200 : camps >= FIRST_EVOLUTION ? 900 : 600; }
}
