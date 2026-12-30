package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.util.List;

/** Small cached projections of actual synchronized statuses, with no invented visual timers. */
public final class ClientBodyPhases {
    private static Object generation;
    private static List<String> ethereal = List.of(), unitPhase = List.of(), wallPhase = List.of(),
            invisible = List.of(), camouflage = List.of(), airborne = List.of(),
            grab = List.of(), invulnerable = List.of();
    private ClientBodyPhases() {}
    public static boolean has(int actor, String mechanic) {
        var current = ArenaCatalog.clientSnapshot();
        if (generation != current) {
            generation = current;
            ethereal = filterMechanic(current, "ethereal");
            unitPhase = filterMechanic(current, "unit_phase");
            wallPhase = filterMechanic(current, "wall_phase");
            invisible = filterMechanic(current, "invisible");
            camouflage = filterMechanic(current, "camouflage");
            airborne = filterMechanic(current, "airborne");
            grab = filterMechanic(current, "grab");
            invulnerable = filterMechanic(current, "invulnerable");
        }
        List<String> keys = switch (mechanic) {
            case "ethereal" -> ethereal;
            case "unit_phase" -> unitPhase;
            case "wall_phase" -> wallPhase;
            case "invisible" -> invisible;
            case "camouflage" -> camouflage;
            case "airborne" -> airborne;
            case "grab" -> grab;
            case "invulnerable" -> invulnerable;
            default -> List.of();
        };
        return keys.stream().anyMatch(id -> SkeletonVisuals.hasStatus(actor, id));
    }
    private static List<String> filterMechanic(ArenaCatalog.Snapshot snapshot, String target) {
        return snapshot.buffs().entrySet().stream()
                .filter(e -> mechanic(e.getValue()).equals(target))
                .map(java.util.Map.Entry::getKey)
                .toList();
    }
    private static String mechanic(com.google.gson.JsonObject value) {
        return value.has("mechanic") ? value.get("mechanic").getAsString() : "none";
    }
}
