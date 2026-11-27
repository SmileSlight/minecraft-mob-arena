package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.List;

/** Small cached projections of actual synchronized statuses, with no invented visual timers. */
public final class ClientBodyPhases {
    private static Object generation;
    private static List<String> ethereal = List.of(), unitPhase = List.of();
    private ClientBodyPhases() {}
    public static boolean has(int actor, String mechanic) {
        var current = ArenaCatalog.clientSnapshot();
        if (generation != current) {
            generation = current;
            ethereal = current.buffs().entrySet().stream().filter(e -> mechanic(e.getValue()).equals("ethereal"))
                    .map(java.util.Map.Entry::getKey).toList();
            unitPhase = current.buffs().entrySet().stream().filter(e -> mechanic(e.getValue()).equals("unit_phase"))
                    .map(java.util.Map.Entry::getKey).toList();
        }
        return (mechanic.equals("ethereal") ? ethereal : mechanic.equals("unit_phase") ? unitPhase : List.<String>of())
                .stream().anyMatch(id -> SkeletonVisuals.hasStatus(actor, id));
    }
    private static String mechanic(com.google.gson.JsonObject value) {
        return value.has("mechanic") ? value.get("mechanic").getAsString() : "none";
    }
}
