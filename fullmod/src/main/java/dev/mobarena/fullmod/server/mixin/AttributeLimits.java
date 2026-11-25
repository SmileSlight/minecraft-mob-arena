package dev.mobarena.fullmod.server.mixin;

import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(RangedAttribute.class)
public interface AttributeLimits {
    @Accessor("maxValue")
    @Mutable
    void mobarena$setMaximum(double maximum);
}
