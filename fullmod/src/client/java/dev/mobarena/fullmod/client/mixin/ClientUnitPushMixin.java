package dev.mobarena.fullmod.client.mixin;

import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.ClientBodyPhases;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CombatRadii;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class ClientUnitPushMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$useServerPush(Entity other, CallbackInfo callback) {
        Entity self = (Entity) (Object) this;
        if (!self.level().isClientSide()) return;
        var player = Minecraft.getInstance().player;
        if (player == null || (self != player && other != player)) return;
        Entity counterpart = self == player ? other : self;
        if (ClientBodyPhases.has(player.getId(), "unit_phase")
                || ClientBodyPhases.has(counterpart.getId(), "unit_phase")
                || dev.mobarena.fullmod.client.ClientDecoys.isAlliedDecoy(player, counterpart.getId())) {
            callback.cancel(); return;
        }
        if (!mobarena$enrolled(player) && !mobarena$enrolled(counterpart)) return;
        if (counterpart instanceof LivingEntity && !(counterpart instanceof ArmorStand)
                && !player.noPhysics && !counterpart.noPhysics && !player.isPassengerOfSameVehicle(counterpart)
                && player.isPushable() && counterpart.isPushable()
                // On the client the predicate only admits the local player as its
                // tested entity; it still applies both participants' team rules.
                && EntitySelector.pushableBy(counterpart).test(player)) {
            callback.cancel();
        }
    }

    @Unique private static boolean mobarena$enrolled(Entity entity) {
        if (!(entity instanceof Player)) return false;
        String hero = HeroAppearance.all().get(entity.getId());
        return hero != null && CombatRadii.of(ArenaCatalog.clientSnapshot().hero(hero)) != null;
    }
}
