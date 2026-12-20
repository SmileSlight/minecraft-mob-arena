package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A cast's heal and haste must select the same allies even when healing changes their order. */
final class AllyPulse {
    enum Scope { ALLIES, ALSO_CASTER }

    record Candidate<T>(T target, int id, double health, double distanceSqr) {}

    static Scope scope(String hero, String skill) {
        if (hero.equals("zombie_horse") && skill.equals("e"))
            return Scope.ALSO_CASTER;
        return Scope.ALLIES;
    }

    static <T> List<Candidate<T>> order(List<Candidate<T>> allies, Candidate<T> caster, Scope scope, boolean nearest) {
        var sorted = new ArrayList<>(allies);
        sorted.sort(Comparator.<Candidate<T>>comparingDouble(a -> nearest ? a.distanceSqr : a.health)
                .thenComparingInt(Candidate::id));
        if (scope == Scope.ALSO_CASTER) sorted.addFirst(caster);
        return sorted;
    }

    static int limit(Scope scope, int count) {
        return scope == Scope.ALSO_CASTER ? count + 1 : count;
    }

    private final Vec3 center;
    private final double radius;
    private final boolean nearest;
    final List<Candidate<ServerPlayer>> ordered;
    final boolean solo;
    final Scope scope;

    private static Candidate<ServerPlayer> candidate(ServerPlayer player, Vec3 center, boolean planar) {
        return new Candidate<>(player, player.getId(), player.getHealth() / player.getMaxHealth(),
                planar ? player.position().subtract(center).horizontalDistanceSqr() : player.distanceToSqr(center));
    }

    AllyPulse(ServerPlayer owner, Scope scope, Vec3 center, double radius, double surface,
              boolean crossLayers, boolean nearest) {
        this.center = center;
        this.radius = radius;
        this.nearest = nearest;
        this.scope = scope;
        boolean planar = ArenaGeometry.usePlanar(owner);
        var allies = owner.level().getEntitiesOfClass(ServerPlayer.class, ArenaGeometry.searchBox(owner, center, center, radius),
                ally -> ArenaFields.recipient(owner, ally, "ally") && (planar
                        ? (crossLayers || ArenaCombatLayers.same(surface, ally)) && ally.position().subtract(center).horizontalDistanceSqr() <= radius * radius
                        : ally.distanceToSqr(center) <= radius * radius));
        solo = allies.isEmpty();
        var team = new ArrayList<Candidate<ServerPlayer>>(allies.size());
        for (var ally : allies) team.add(candidate(ally, center, planar));
        ordered = order(team, candidate(owner, center, planar), scope, nearest);
    }

    boolean reusable(Vec3 point, double distance, boolean byProximity) {
        return radius == distance && nearest == byProximity && center.equals(point);
    }
}
