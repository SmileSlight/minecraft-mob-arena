package dev.mobarena.fullmod.client.mixin;

import java.util.List;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read-only geometry access for detached corpse snapshots. */
@Mixin(ModelPart.class)
public interface ModelPartSnapshotAccess {
    @Accessor("cubes")
    List<ModelPart.Cube> mobarena$corpseCubes();

    @Accessor("children")
    Map<String, ModelPart> mobarena$corpseChildren();
}
