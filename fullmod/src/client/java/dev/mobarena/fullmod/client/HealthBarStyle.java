package dev.mobarena.fullmod.client;

/** Health follows the viewer's relationship, independently of model and minimap colors. */
public enum HealthBarStyle {
    SELF(0, CombatHud.HEALTH_LIGHT, CombatHud.HEALTH_DARK),
    ALLY(1, 0xff45c8ff, 0xff237bb1),
    ENEMY(2, 0xffff5750, 0xff9d3136);

    final int textureRow;
    public final int light;
    final int dark;

    HealthBarStyle(int textureRow, int light, int dark) {
        this.textureRow = textureRow;
        this.light = light;
        this.dark = dark;
    }

    static HealthBarStyle relation(boolean self, boolean ally) {
        return self ? SELF : ally ? ALLY : ENEMY;
    }

    /** The local hero has a native bar. Neutral camps and missing sides never count as allies. */
    public static HealthBarStyle forUnit(int viewerSide, int unitSide) {
        return (unitSide == 0 || unitSide == 1) && viewerSide == unitSide ? ALLY : ENEMY;
    }
}
