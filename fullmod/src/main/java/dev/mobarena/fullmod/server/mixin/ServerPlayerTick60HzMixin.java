package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps vanilla player invulnerability ticks decaying at 20Hz while {@link ServerPlayer}
 * ticks at 60Hz, preserving exact 0.5s environmental damage i-frames and {@code <= 10} checks.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerTick60HzMixin {
    @WrapOperation(
            method = "tick()V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ServerPlayer;invulnerableTime:I", opcode = Opcodes.PUTFIELD)
    )
    private void mobarena$worldShellPlayerInvulnerableTick(ServerPlayer instance, int nextValue, Operation<Void> original) {
        if (EngineClock.is60Hz(instance.level()) && !EngineClock.isWorldShellTick(instance.level())
                && nextValue == instance.invulnerableTime - 1) {
            return;
        }
        original.call(instance, nextValue);
    }
}
