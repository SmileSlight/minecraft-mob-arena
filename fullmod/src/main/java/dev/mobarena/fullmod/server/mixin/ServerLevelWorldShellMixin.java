package dev.mobarena.fullmod.server.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.server.MatchRooms;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 20Hz world-maintenance shell inside the 60Hz server loop.
 *
 * <p>Keeps daylight cycle, weather cycle, custom spawners, and random block/precipitation ticks
 * running at 1x real time ({@code gameTime % 3 == 0}) while entities, players, skills, and combat
 * advance at full 60Hz.</p>
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelWorldShellMixin {
    // Stop vanilla physics, mob AI and effect timers for this room only. ServerPlayer.doTick
    // also runs via the packet listener, which has its own guard in ControlPacketsMixin.
    @Inject(method = "tickNonPassenger(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$pauseEntity(Entity entity, CallbackInfo ci) {
        if (MatchRooms.paused(entity)) ci.cancel();
    }

    @Inject(method = "tickPassenger(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true)
    private void mobarena$pauseRider(Entity vehicle, Entity rider, CallbackInfo ci) {
        // Keep vanilla's stopRiding cleanup for removed or already detached passengers.
        if (!rider.isRemoved() && rider.getVehicle() == vehicle && MatchRooms.paused(rider)) ci.cancel();
    }

    @WrapWithCondition(
            method = "tickTime()V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V")
    )
    private boolean mobarena$worldShellDayTime(ServerLevel self, long dayTime) {
        return EngineClock.isWorldShellTick(self);
    }

    @Inject(method = "advanceWeatherCycle()V", at = @At("HEAD"), cancellable = true)
    private void mobarena$worldShellWeather(CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!EngineClock.isWorldShellTick(self)) ci.cancel();
    }

    @Inject(method = "tickCustomSpawners(Z)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$worldShellSpawners(boolean spawnEnemies, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!EngineClock.isWorldShellTick(self)) ci.cancel();
    }

    @Inject(method = "tickChunk(Lnet/minecraft/world/level/chunk/LevelChunk;I)V", at = @At("HEAD"), cancellable = true)
    private void mobarena$worldShellChunkRandomTicks(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!EngineClock.isWorldShellTick(self)) ci.cancel();
    }
}
