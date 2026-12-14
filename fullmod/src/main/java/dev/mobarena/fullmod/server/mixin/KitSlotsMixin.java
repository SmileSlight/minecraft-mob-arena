package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.HeroKit;
import dev.mobarena.fullmod.server.HubItems;
import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.Wardrobe;
import dev.mobarena.fullmod.server.OpTraining;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.AutoAimToken;
import dev.mobarena.fullmod.ControlTokens;
import dev.mobarena.fullmod.server.CombatSettings;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
abstract class KitSlotsMixin {
    @Inject(method="clicked",at=@At("HEAD"),cancellable=true)
    private void mobarena$lockKit(int slotId,int button,ClickType type,Player player,CallbackInfo ci) {
        if (!(player instanceof ServerPlayer p)) return;
        AbstractContainerMenu menu=(AbstractContainerMenu)(Object)this;
        if (HubItems.locked(p)) {
            ci.cancel();
            menu.sendAllDataToRemote();
            return;
        }
        if (!ArenaServer.active(p)) return;
        int count=HeroKit.reservedSlots(p);
        boolean lock=type==ClickType.SWAP && button>=0 && button<count;
        if (slotId>=0 && slotId<menu.slots.size()) {
            var slot=menu.getSlot(slotId);
            var token = TrainingTokens.of(slot.getItem());
            if (token != null) {
                if (type == ClickType.PICKUP && menu == p.inventoryMenu && menu.getCarried().isEmpty()
                        && slot.container == p.getInventory() && slot.getContainerSlot() == token.index)
                    OpTraining.use(p, token);
                lock = true;
            }
            lock |= slot.container==p.getInventory() && slot.getContainerSlot()<count;
            lock |= slot.container==p.getInventory() && slot.getContainerSlot()==AutoAimToken.SLOT;
            lock |= slot.container==p.getInventory() && CombatSettings.ownsSlot(p, slot.getContainerSlot());
            lock |= ControlTokens.of(slot.getItem()) != null;
            lock |= Wardrobe.isCostume(slot.getItem());
        }
        if (lock) {
            ci.cancel();
            menu.sendAllDataToRemote();
        }
    }
}
