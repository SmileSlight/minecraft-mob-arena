package dev.mobarena.fullmod.client;

/** The center lights first, then one additional pair per stack. Full marks match E's violet preview. */
final class WardenEchoGlyph {
    private WardenEchoGlyph() {}

    static int color(int stacks) {
        return stacks >= 3 ? 0xffc39aff : stacks == 2 ? 0xff7effe3 : 0xff55c9db;
    }

    /** One short beat after the five-second mark refreshes, independent of frame rate. */
    static float pulse(double remainingTicks) {
        double age = 100 - remainingTicks;
        return age <= 0 || age >= 7 ? 0 : (float) Math.sin(age * Math.PI / 7);
    }

    static float halfHeight(int stacks, int column, float pulse) {
        int distance = Math.abs(column);
        if (distance >= stacks) return .8f;
        return (4.8f - distance * 1.2f) * (1 + pulse * .4f);
    }
}
