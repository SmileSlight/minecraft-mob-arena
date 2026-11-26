package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.platform.NativeCombatActor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Exact form gates are authoritative; the client alone applies the low-altitude render offset. */
public final class ServerHeroHover {
    private record Cached(ServerPlayer owner, ServerLevel world, NativeCombatActor actor, long actorRevision,
                          HeroHover definition, Wire.HoverState state) {}
    private static final Map<UUID, Cached> STATES = new HashMap<>();

    private ServerHeroHover() {}

    public static void refresh(ServerPlayer player) {
        if (!ArenaServer.hoverReady(player) || player.isRemoved() || player.hasDisconnected()) { forget(player); return; }
        var actor = NativeCombatActor.peek(player);
        if (actor == null || actor.actorScope().closed() || actor.classScope().closed()) { forget(player); return; }
        var snapshot = ArenaCatalog.snapshot();
        String hero = ArenaServer.heroId(player);
        var combat = actor.combat();
        if (combat == null || combat.owner != player || combat.world != player.level() || !combat.heroId.equals(hero)) {
            forget(player); return;
        }
        var before = STATES.get(player.getUUID());
        boolean same = before != null && before.owner == player && before.world == player.level()
                && before.actor == actor && before.actorRevision == actor.revision()
                && before.state.revision() == snapshot.revision() && before.state.hero().equals(hero);
        HeroHover definition = same ? before.definition : HeroHover.read(snapshot.hero(hero));
        boolean active = definition.enabled()
                && (definition.requiredBuff().isEmpty() || ArenaStatuses.stacks(player, definition.requiredBuff()) > 0)
                && (definition.disabledBuff().isEmpty() || ArenaStatuses.stacks(player, definition.disabledBuff()) == 0);
        var state = new Wire.HoverState(snapshot.revision(), player.getId(), hero, active);
        if (same && state.equals(before.state)) return;
        if (before != null && !same && (before.owner != player || before.world != player.level()))
            broadcast(before.owner, new Wire.HoverState(before.state.revision(), before.state.entity(), before.state.hero(), false));
        STATES.put(player.getUUID(), new Cached(player, player.level(), actor, actor.revision(), definition, state));
        if (before == null || !state.equals(before.state)) broadcast(player, state);
    }

    public static void replay(ServerPlayer viewer, ServerPlayer owner) {
        refresh(owner);
        var cached = STATES.get(owner.getUUID());
        var state = cached != null && cached.owner == owner && cached.world == owner.level() ? cached.state
                : new Wire.HoverState(ArenaCatalog.snapshot().revision(), owner.getId(),
                        ArenaServer.active(owner) ? ArenaServer.heroId(owner) : "", false);
        send(viewer, state);
    }

    public static void forget(ServerPlayer player) {
        var cached = STATES.get(player.getUUID());
        if (cached == null || cached.owner != player) return;
        STATES.remove(player.getUUID(), cached);
        if (cached.state.active()) broadcast(player,
                new Wire.HoverState(cached.state.revision(), cached.state.entity(), cached.state.hero(), false));
    }

    public static void clear() {
        for (var cached : List.copyOf(STATES.values())) forget(cached.owner);
        STATES.clear();
    }

    private static void broadcast(ServerPlayer owner, Wire.HoverState state) {
        send(owner, state);
        for (var viewer : PlayerLookup.tracking(owner)) if (viewer != owner) send(viewer, state);
    }

    private static void send(ServerPlayer viewer, Wire.HoverState state) {
        if (!viewer.isRemoved() && !viewer.hasDisconnected() && ServerPlayNetworking.canSend(viewer, Wire.HoverState.TYPE))
            ServerPlayNetworking.send(viewer, state);
    }
}
