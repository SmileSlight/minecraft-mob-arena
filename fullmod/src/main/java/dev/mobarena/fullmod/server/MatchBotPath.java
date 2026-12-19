package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.MatchPath;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Server-authoritative footprint and vision for the shared basin pathfinder. */
final class MatchBotPath {
    private final MatchPath path;

    MatchBotPath(MatchMap map) {
        path = new MatchPath(map);
    }

    void reset() {
        path.reset();
    }

    Vec3 next(ServerPlayer player, Vec3 destination, int now) {
        var profile = ArenaRadii.configured(player);
        path.towers(MatchUnits.towerCenters(player));
        return path.next(player, destination, now, profile == null ? 0 : profile.push(),
                unit -> MatchUnits.building(unit) && CombatVision.entity(player, unit));
    }
}
