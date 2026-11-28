package dev.mobarena.fullmod.data;

import com.google.gson.JsonObject;

/** Empty hands are a presentation choice, never permission for vanilla damage. */
public final class BasicAttackRules {
    private BasicAttackRules() {}
    public static boolean unarmed(JsonObject hero) {
        return DataJson.bool(DataJson.obj(hero,"weapon"),"unarmed",false);
    }
}
