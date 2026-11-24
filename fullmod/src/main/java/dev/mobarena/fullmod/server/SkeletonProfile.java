package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Stored inside the same player save as the inventory. Escrow is empty when unequipped. */
record SkeletonProfile(int level, int xp, int points, List<Integer> ranks, List<ItemStack> escrow,
                       int originalSlot, float energy, List<Long> cooldownEnds) {
    static final int[] XP = {280,340,460,640,880,1180,1150,1270,1350,1425,1495,1565,1685,1705,1775,1870,1915};
    private static final SkeletonProfile NEW = new SkeletonProfile(1,0,0,List.of(1,1,1,1),
            List.of(),0,80f,List.of(0L,0L,0L,0L));
    private static final Codec<SkeletonProfile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.intRange(1,18).fieldOf("level").forGetter(SkeletonProfile::level),
            Codec.INT.fieldOf("xp").forGetter(SkeletonProfile::xp),
            Codec.INT.fieldOf("points").forGetter(SkeletonProfile::points),
            Codec.intRange(1,4).listOf(4,4).fieldOf("ranks").forGetter(SkeletonProfile::ranks),
            ItemStack.OPTIONAL_CODEC.listOf(0,9).fieldOf("escrow").forGetter(SkeletonProfile::escrow),
            Codec.intRange(0,8).fieldOf("selected").forGetter(SkeletonProfile::originalSlot),
            Codec.FLOAT.fieldOf("energy").forGetter(SkeletonProfile::energy),
            Codec.LONG.listOf(4,4).fieldOf("cooldowns").forGetter(SkeletonProfile::cooldownEnds)
    ).apply(instance, SkeletonProfile::new));
    private static AttachmentType<SkeletonProfile> data;

    static void register() {
        // Player NBT is decoded before the JOIN event, including on the first login after a restart.
        data = AttachmentRegistry.create(Identifier.fromNamespaceAndPath("mobarena", "skeleton"),
                builder -> builder.persistent(CODEC).copyOnDeath());
    }

    static SkeletonProfile get(ServerPlayer p) { return p.getAttachedOrElse(data, NEW); }
    void save(ServerPlayer p) { p.setAttached(data, this); }
    boolean active() { return escrow.size() == 9; }
    int rank(int i) { return i == 3 && level < 3 ? 0 : ranks.get(i); }
    int need() { return level < 18 ? XP[level-1] : 0; }
    double ad() { return 67.2 + 4.48 * (level-1); }
    double hp() { return 294 + 17.5 * (level-1); }
    double speed() { return 1.65 + .024 * (level-1); }

    SkeletonProfile equip(List<ItemStack> originals, int slot) {
        return new SkeletonProfile(level,xp,points,ranks,List.copyOf(originals),slot,energy,cooldownEnds);
    }
    SkeletonProfile combat(float resource, List<Long> until) {
        return new SkeletonProfile(level,xp,points,ranks,escrow,originalSlot,resource,List.copyOf(until));
    }
    SkeletonProfile gain(int amount) {
        int next = level, progress = xp + amount;
        while (next < 18 && progress >= XP[next-1]) progress -= XP[next++-1];
        return new SkeletonProfile(next,next == 18 ? 0 : progress,points + next-level,ranks,escrow,originalSlot,energy,cooldownEnds);
    }
    SkeletonProfile improve(int i) {
        var updated = new ArrayList<>(ranks);
        updated.set(i,ranks.get(i)+1);
        return new SkeletonProfile(level,xp,points-1,List.copyOf(updated),escrow,originalSlot,energy,cooldownEnds);
    }
}
