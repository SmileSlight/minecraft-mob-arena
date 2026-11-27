package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;

/** Horizontal world distances; these values are independent of the actor's rendered model. */
public record CombatRadii(double hit, double selection, double push) {
    public static final double MAX_RADIUS = 4;
    public static final double MIN_RADIUS = .05;

    public static CombatRadii of(JsonObject hero) {
        if (hero == null || !hero.has("combatRadii")) return null;
        JsonObject radii = DataJson.obj(hero, "combatRadii");
        return new CombatRadii(DataJson.num(radii, "hit", .65),
                DataJson.num(radii, "selection", 1), DataJson.num(radii, "push", .35));
    }
}
