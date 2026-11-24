package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.HeroKit;
import dev.mobarena.fullmod.server.SkeletonServer;

import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class KitActionMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="handlePlayerAction",at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket;getAction()Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;",ordinal=0),cancellable=true)
    private void mobarena$lockAction(ServerboundPlayerActionPacket packet,CallbackInfo ci) {
        if (!SkeletonServer.active(player) || !HeroKit.isKit(player.getMainHandItem())) return;
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> {
                ci.cancel();
                player.inventoryMenu.sendAllDataToRemote();
            }
            default -> { }
        }
    }
}
