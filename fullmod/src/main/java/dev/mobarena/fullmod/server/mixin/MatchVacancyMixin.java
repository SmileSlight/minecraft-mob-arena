package dev.mobarena.fullmod.server.mixin;

import dev.mobarena.fullmod.server.MatchRooms;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MatchVacancyMixin {
    @Unique private long mobarena$lastVacancySweep;

    // Vanilla's empty-server branch returns before Fabric's tick events. Normal
    // connection ticking happens inside tickChildren and never reaches this hook.
    @Inject(method = "tickServer(Ljava/util/function/BooleanSupplier;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;tickConnection()V"))
    private void mobarena$sweepSleepingRooms(BooleanSupplier keepTicking, CallbackInfo ci) {
        long now = System.nanoTime();
        if (mobarena$lastVacancySweep != 0 && now - mobarena$lastVacancySweep < TimeUnit.SECONDS.toNanos(1)) return;
        mobarena$lastVacancySweep = now;
        MatchRooms.sweepVacant();
    }
}
