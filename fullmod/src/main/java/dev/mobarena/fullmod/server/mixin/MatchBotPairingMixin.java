package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.MatchBot;
import dev.mobarena.fullmod.server.TrainingBot;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerEntity.class)
abstract class MatchBotPairingMixin {
    @Shadow @Final private Entity entity;

    // The vanilla client discards a player spawn without the associated profile. START_TRACKING is too late.
    @Inject(method = "addPairing", at = @At("HEAD"))
    private void mobarena$pairBot(ServerPlayer viewer, CallbackInfo ci) {
        if (MatchBot.isBot(viewer)) return;
        if (entity instanceof MatchBot bot) bot.introduce(viewer);
        else if (entity instanceof TrainingBot trainingBot) trainingBot.introduce(viewer);
    }
}
