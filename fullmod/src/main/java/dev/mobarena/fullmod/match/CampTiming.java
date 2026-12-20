package dev.mobarena.fullmod.match;

/** Public camp rules in seconds. Actual kill times are never sent by this table. */
public record CampTiming(int firstSpawn, int respawn) {
    private static final CampTiming PACK = new CampTiming(90, 110);
    private static final CampTiming OUTER = new CampTiming(102, 135);
    private static final CampTiming BUFF = new CampTiming(90, 135);
    private static final CampTiming CRAB = new CampTiming(210, 150);
    private static final CampTiming DRAGON = new CampTiming(300, 300);
    private static final CampTiming HERALD = new CampTiming(14 * 60, 0);
    private static final CampTiming BARON = new CampTiming(1200, 360);

    /** Herald is a single spawn in the upper pit. Baron owns it from 20:00 onward. */
    public static String pitKind(int elapsedSeconds) {
        return elapsedSeconds < BARON.firstSpawn ? "herald" : "baron";
    }

    public static CampTiming of(String kind) {
        return switch (kind) {
            case "wolves", "raptors" -> PACK;
            case "gromp", "krugs" -> OUTER;
            case "blue", "red" -> BUFF;
            case "scuttle" -> CRAB;
            case "dragon" -> DRAGON;
            case "herald" -> HERALD;
            case "baron" -> BARON;
            default -> throw new IllegalArgumentException("Unknown camp " + kind);
        };
    }
}
