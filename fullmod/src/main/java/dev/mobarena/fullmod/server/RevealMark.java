package dev.mobarena.fullmod.server;

/** Only these marks grant vision. Other mark mechanics are combo keys or private counters. */
final class RevealMark {
    static final String KEY = "mark";

    private RevealMark() {}

    static boolean shared(String key, boolean privateMark, String sourceHero, int sourceSide, int viewerSide) {
        return KEY.equals(key) && !privateMark && viewerSide >= 0 && sourceSide == viewerSide
                && switch (sourceHero) {
                    case "spider_jockey", "spider", "phantom", "bogged", "illusioner" -> true;
                    default -> false;
                };
    }

    static boolean concealed(boolean invisible, boolean camouflage, boolean nearbyEnemy, boolean practiceReveal) {
        return invisible || camouflage && !nearbyEnemy && !practiceReveal;
    }
}
