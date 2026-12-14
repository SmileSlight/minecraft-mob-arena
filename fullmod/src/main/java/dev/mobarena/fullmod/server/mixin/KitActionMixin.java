package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.HeroKit;
import dev.mobarena.fullmod.AutoAimToken;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.HubToken;
import dev.mobarena.fullmod.server.HubItems;
import dev.mobarena.fullmod.server.CombatSettings;
import dev.mobarena.fullmod.server.ArenaServer;

import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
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
    @Inject(method="handleSetCreativeModeSlot", at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerPlayer;hasInfiniteMaterials()Z"), cancellable=true)
    private void mobarena$lockCreativeAimToken(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        if (HubItems.locked(player) || HubToken.of(packet.itemStack()) != null
                || ArenaServer.active(player) && (packet.slotNum() == AutoAimToken.SLOT || AutoAimToken.matches(packet.itemStack())
                || CombatSettings.ownsSlot(player, packet.slotNum()) || ControlTokens.of(packet.itemStack()) != null)) {
            ci.cancel();
            player.inventoryMenu.sendAllDataToRemote();
        }
    }

    @Inject(method="handlePlayerAction",at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket;getAction()Lnet/minecraft/network/protocol/game/ServerboundPlayerActionPacket$Action;",ordinal=0),cancellable=true)
    private void mobarena$lockAction(ServerboundPlayerActionPacket packet,CallbackInfo ci) {
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> {
                if (!HubItems.locked(player) && (!ArenaServer.active(player) || !HeroKit.isKit(player.getMainHandItem()))) return;
                ci.cancel();
                player.inventoryMenu.sendAllDataToRemote();
            }
            default -> { }
        }
    }
}
