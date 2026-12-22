package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.mobarena.fullmod.server.ServerControl;
import dev.mobarena.fullmod.server.ServerMotion;
import dev.mobarena.fullmod.server.ArenaStatuses;
import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.MatchRooms;
import dev.mobarena.fullmod.server.MatchVision;
import dev.mobarena.fullmod.movement.NativeAttackItems;
import dev.mobarena.fullmod.Wire;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ControlPacketsMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "tickPlayer()Z", at = @At("HEAD"), cancellable = true)
    private void mobarena$pausePlayerTick(CallbackInfoReturnable<Boolean> cir) {
        if (!MatchRooms.paused(player)) return;
        player.connection.resetFlyingTicks();
        player.connection.resetPosition();
        // false lets tick() continue with connection keepalives and chat throttling.
        cir.setReturnValue(false);
    }

    // Check room membership only after PacketUtils has handed off to the server thread.
    @Inject(method = {"handleMovePlayer", "handlePlayerInput", "handleMoveVehicle", "handlePaddleBoat",
            "handlePlayerCommand", "handlePlayerAbilities", "handleAnimate"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void mobarena$pauseMovement(CallbackInfo ci) {
        if (MatchRooms.paused(player)) ci.cancel();
    }

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void mobarena$pauseAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (!MatchRooms.paused(player)) return;
        if (packet.getSequence() > 0) player.connection.ackBlockChangesUpTo(packet.getSequence());
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> player.inventoryMenu.sendAllDataToRemote();
            default -> { }
        }
        ci.cancel();
    }

    @Inject(method = {"handleTeleportToEntityPacket", "handleInteract"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), cancellable = true)
    private void mobarena$lockMatchSpectator(CallbackInfo ci) {
        if (MatchRooms.paused(player) || MatchVision.viewingMatch(player)) ci.cancel();
    }

    @Inject(method = "handleAcceptPlayerLoad(Lnet/minecraft/network/protocol/game/ServerboundPlayerLoadedPacket;)V", at = @At("RETURN"))
    private void mobarena$replayReadyAppearance(ServerboundPlayerLoadedPacket packet, CallbackInfo ci) {
        ArenaServer.replayReadyAppearance((ServerGamePacketListenerImpl) (Object) this);
    }

    @ModifyVariable(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), argsOnly = true)
    private ServerboundMovePlayerPacket mobarena$controlPosition(ServerboundMovePlayerPacket packet) {
        return ServerControl.clamp(player, packet);
    }

    @ModifyVariable(method = "handlePlayerInput", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",
            shift = At.Shift.AFTER), argsOnly = true)
    private ServerboundPlayerInputPacket mobarena$controlInput(ServerboundPlayerInputPacket packet) {
        return new ServerboundPlayerInputPacket(ServerControl.clamp(player, packet.input()));
    }

    // Vanilla also processes sprint commands separately from the input bitset,
    // and infers a jump from a change in ground contact in the movement packet.
    @ModifyArg(method = "handlePlayerCommand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setSprinting(Z)V"), index = 0)
    private boolean mobarena$heroSprint(boolean requested) {
        return requested && !ServerControl.heroMovement(player);
    }

    @WrapWithCondition(method = "handleMovePlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;jumpFromGround()V"))
    private boolean mobarena$heroGroundImpulse(ServerPlayer actor) {
        return !ServerControl.heroMovement(actor);
    }

    @Inject(method = "teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V", at = @At("HEAD"))
    private void mobarena$externalTeleportStopsMotion(CallbackInfo ci) { ServerMotion.cancel(player); }

    @Inject(method = "teleport(Lnet/minecraft/world/entity/PositionMoveRotation;Ljava/util/Set;)V", at = @At("TAIL"))
    private void mobarena$externalTeleportReanchorsControl(CallbackInfo ci) { ServerControl.reanchor(player); }

    @Inject(method = "handleUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;ackBlockChangesUpTo(I)V", shift = At.Shift.AFTER), cancellable = true)
    private void mobarena$disarmNativeRangedUse(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (MatchRooms.paused(player)) { ci.cancel(); return; }
        if (((ServerControl.flags(player) & Wire.CONTROL_ATTACK) != 0 || !ArenaStatuses.canAttack(player))
                && NativeAttackItems.offensive(player.getItemInHand(packet.getHand()))) ci.cancel();
    }

    @Inject(method = "handleUseItemOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;ackBlockChangesUpTo(I)V", shift = At.Shift.AFTER), cancellable = true)
    private void mobarena$disarmNativeRangedUseOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (MatchRooms.paused(player)) { ci.cancel(); return; }
        if (((ServerControl.flags(player) & Wire.CONTROL_ATTACK) != 0 || !ArenaStatuses.canAttack(player))
                && NativeAttackItems.offensive(player.getItemInHand(packet.getHand()))) ci.cancel();
    }

    @Inject(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;releaseUsingItem()V"), cancellable = true)
    private void mobarena$disarmNativeRangedRelease(CallbackInfo ci) {
        if (((ServerControl.flags(player) & Wire.CONTROL_ATTACK) != 0 || !ArenaStatuses.canAttack(player))
                && NativeAttackItems.offensive(player.getUseItem())) {
            player.stopUsingItem();
            ci.cancel();
        }
    }
}
