package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/** The practice character stays saved across any number of matches launched from the hub. */
final class HubProfile {
    private static AttachmentType<MatchParticipant.ReturnState> practice;

    private HubProfile() {}

    static void register() {
        practice = AttachmentRegistry.create(HeroKit.id("hub_return"),
                builder -> builder.persistent(MatchParticipant.ReturnState.CODEC).copyOnDeath());
    }

    static boolean saved(ServerPlayer player) {
        return practice != null && player.hasAttached(practice);
    }

    static boolean enter(ServerPlayer player, ServerLevel level, Vec3 spawn) {
        if (!player.isAlive() || MatchParticipant.saved(player)) return false;
        if (saved(player)) {
            reset(player, level, spawn);
            return true;
        }
        // Capture flushes the combat profile and unpacks the kit escrows before the first wipe.
        player.setAttached(practice, MatchParticipant.ReturnState.capture(player));
        try {
            prepareHub(player, level, spawn);
            return true;
        } catch (RuntimeException failure) {
            try {
                restore(player);
            } catch (RuntimeException recoveryFailure) {
                failure.addSuppressed(recoveryFailure);
            }
            throw failure;
        }
    }

    /** Never snapshot a reconnect, temporary training hero or match inventory over the original. */
    static void reset(ServerPlayer player, ServerLevel level, Vec3 spawn) {
        if (!saved(player) || MatchParticipant.saved(player)) return;
        player.closeContainer();
        player.stopRiding();
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        ArenaServer.clear(player);
        if (ArenaServer.active(player)) {
            // These are temporary items. Discard them before unpacking the temporary escrows
            // so a full training inventory cannot eject items into the hub.
            player.getInventory().clearContent();
            HeroKit.restore(player);
        }
        prepareHub(player, level, spawn);
    }

    private static void prepareHub(ServerPlayer player, ServerLevel level, Vec3 spawn) {
        ArenaStatuses.clearSource(player);
        MatchParticipant.resetBody(player);
        OpTraining.restore(player);
        new HeroProfile("", Map.of(), List.of(), 0, Optional.empty()).save(player);
        player.getInventory().clearContent();
        HeroKit.selectWeapon(player, 0);
        // A regular match immediately equips a new hero. The hub has no replacement hero
        // to overwrite the old permanent health modifier or transient combat attributes.
        ArenaServer.modifier(player, Attributes.MAX_HEALTH, "health", 0);
        ArenaServer.modifier(player, Attributes.MOVEMENT_SPEED, "speed", 0);
        ArenaServer.modifier(player, Attributes.STEP_HEIGHT, "step_height", 0);
        ArenaServer.modifier(player, Attributes.ARMOR, "native_armor", 0);
        ArenaServer.modifier(player, Attributes.MAX_ABSORPTION, "shields", 0);
        level.getServer().getScoreboard().removePlayerFromTeam(player.getScoreboardName());
        // Preserve a creative visitor's native flight permission through /hub and reconnects.
        // The inventory lock and protected court blocks apply independently of game mode.
        if (player.gameMode() != GameType.CREATIVE) player.setGameMode(GameType.ADVENTURE);
        player.setSprinting(false);
        player.stopFallFlying();
        player.setAirSupply(player.getMaxAirSupply());
        player.setTicksFrozen(0);
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        MatchParticipant.setExperience(player, 0, 0, 0);

        // Same-dimension moves can keep existing trackers and their cached hero costume.
        var appearance = new Wire.Appearance(player.getId(), "");
        if (ServerPlayNetworking.canSend(player, Wire.Appearance.TYPE)) ServerPlayNetworking.send(player, appearance);
        for (var viewer : PlayerLookup.tracking(player)) {
            if (ServerPlayNetworking.canSend(viewer, Wire.Appearance.TYPE)) ServerPlayNetworking.send(viewer, appearance);
        }
        MatchParticipant.move(player, level, spawn, player.getYRot(), 0);
        MatchParticipant.sync(player);
    }

    /** A nested match must return to the hub first. Only an explicit hub exit consumes this save. */
    static void restore(ServerPlayer player) {
        if (!saved(player) || MatchParticipant.saved(player)) return;
        MatchParticipant.restore(player, practice);
    }
}
