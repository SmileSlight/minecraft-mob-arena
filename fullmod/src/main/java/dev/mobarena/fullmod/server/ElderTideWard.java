package dev.mobarena.fullmod.server;

/** One cast of Warding Tide. The caster has a separate, unconditional black shield. */
final class ElderTideWard {
    private int protectedId;
    private double lowest = Double.POSITIVE_INFINITY;

    void consider(int id, double health, double maximum) {
        if (!(health > 0 && maximum > 0)) return;
        double ratio = health / maximum;
        if (ratio < lowest || ratio == lowest && id < protectedId) {
            lowest = ratio;
            protectedId = id;
        }
    }

    boolean accepts(int id, String shieldType) {
        boolean protectedAlly = lowest != Double.POSITIVE_INFINITY && id == protectedId;
        return protectedAlly ? "black".equals(shieldType) : "universal".equals(shieldType);
    }
}
