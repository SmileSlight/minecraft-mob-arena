package dev.mobarena.fullmod.match;

/** Public camp rules in seconds. Actual kill times are never sent by this table. */
public record CampTiming(int firstSpawn, int respawn) {
    private static final CampTiming PACK = new CampTiming(90, 135);
    private static final CampTiming OUTER = new CampTiming(102, 135);
    private static final CampTiming BUFF = new CampTiming(90, 300);
    private static final CampTiming CRAB = new CampTiming(210, 150);
    private static final CampTiming DRAGON = new CampTiming(300, 300);
    private static final CampTiming BARON = new CampTiming(1200, 360);

    public static CampTiming of(String kind) {
        return switch (kind) {
            case "wolves", "raptors" -> PACK;
            case "gromp", "krugs" -> OUTER;
            case "blue", "red" -> BUFF;
            case "scuttle" -> CRAB;
            case "dragon" -> DRAGON;
            case "baron" -> BARON;
            default -> throw new IllegalArgumentException("Unknown camp " + kind);
        };
    }
}
