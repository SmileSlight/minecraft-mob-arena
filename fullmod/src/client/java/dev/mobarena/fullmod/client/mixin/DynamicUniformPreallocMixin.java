package dev.mobarena.fullmod.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.DynamicUniformStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Pre-allocates MC 1.21.11 {@link DynamicUniformStorage} GPU ring buffers to gameplay-realistic
 * capacities at startup instead of vanilla's tiny initial capacity of {@code 2}, preventing
 * mid-spin {@code glBufferStorage} reallocations ("Resizing Chunk Sections UBO / Dynamic Transforms UBO")
 * when rapidly sweeping the first-person camera across the horizon.
 */
@Mixin(DynamicUniformStorage.class)
public abstract class DynamicUniformPreallocMixin {
    @ModifyArg(
            method = "<init>(Ljava/lang/String;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;smallestEncompassingPowerOfTwo(I)I"),
            index = 0
    )
    private int mobarena$preallocateUboCapacity(int initialCapacity, @Local(argsOnly = true) String label) {
        if ("Chunk Sections UBO".equals(label)) return Math.max(initialCapacity, 2048);
        if ("Dynamic Transforms UBO".equals(label)) return Math.max(initialCapacity, 256);
        return Math.max(initialCapacity, 64);
    }
}
