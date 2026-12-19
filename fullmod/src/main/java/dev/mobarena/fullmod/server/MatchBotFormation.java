package dev.mobarena.fullmod.server;

import net.minecraft.world.phys.Vec3;

/** Draft roles survive on the bridge, but every seat marches along the one real road. */
record MatchBotFormation(int lane, boolean jungle, double lateral) {
    static MatchBotFormation of(boolean bridge, String role) {
        if (bridge) return new MatchBotFormation(1, false, switch (role) {
            case "jungle" -> 4.8;
            case "top" -> 2.4;
            case "bot" -> -2.4;
            case "support" -> -4.8;
            default -> 0;
        });
        return switch (role) {
            case "top" -> new MatchBotFormation(0, false, 0);
            case "jungle" -> new MatchBotFormation(1, true, 0);
            case "bot" -> new MatchBotFormation(2, false, -1.3);
            case "support" -> new MatchBotFormation(2, false, 2.3);
            default -> new MatchBotFormation(1, false, 0);
        };
    }

    Vec3 bridgeSpawn(Vec3 home, Vec3 nexus) {
        Vec3 forward = nexus.subtract(home).multiply(1, 0, 1).normalize();
        return home.add(forward.scale(1.8)).add(-forward.z * lateral, 0, forward.x * lateral);
    }

    // Use a fan, not a parallel translation: all positions stay inside the same attack radius.
    Vec3 approach(Vec3 target, Vec3 forward, double reach) {
        double across = lateral * Math.min(1, .82 * reach / 4.8);
        double back = Math.sqrt(reach * reach - across * across);
        return target.add(-forward.x * back - forward.z * across, 0, -forward.z * back + forward.x * across);
    }
}
