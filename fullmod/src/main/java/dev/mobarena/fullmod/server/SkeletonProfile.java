package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.HeroRoster;
import dev.mobarena.fullmod.Progression;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;

/** Inventory escrow and progression are committed together in the player save. */
record SkeletonProfile(Progression build, List<ItemStack> escrow, int originalSlot, float energy,
                       List<Long> cooldownEnds, Optional<Progression> beforeTraining) {
    private static final List<Long> READY = List.of(0L, 0L, 0L, 0L);
    private static final SkeletonProfile NEW = new SkeletonProfile(Progression.fresh(), List.of(), 0, 80f, READY, Optional.empty());
    private static final Codec<Integer> LEVEL = Codec.intRange(0, Progression.MAX_LEVEL);
    private static final Codec<List<Integer>> RANKS = Codec.intRange(0, Progression.MAX_RANK).listOf(4,4);
    private static final Codec<Progression> BUILD = RecordCodecBuilder.create(i -> i.group(
            LEVEL.fieldOf("level").forGetter(Progression::level),
            Codec.INT.fieldOf("xp").forGetter(Progression::xp),
            RANKS.fieldOf("ranks").forGetter(Progression::ranks)
    ).apply(i, Progression::new));
    private static final Codec<SkeletonProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            LEVEL.fieldOf("level").forGetter(SkeletonProfile::level),
            Codec.INT.fieldOf("xp").forGetter(SkeletonProfile::xp),
            RANKS.fieldOf("ranks").forGetter(p -> p.build().ranks()),
            ItemStack.OPTIONAL_CODEC.listOf(0,9).fieldOf("escrow").forGetter(SkeletonProfile::escrow),
            Codec.intRange(0,8).fieldOf("selected").forGetter(SkeletonProfile::originalSlot),
            Codec.FLOAT.fieldOf("energy").forGetter(SkeletonProfile::energy),
            Codec.LONG.listOf(4,4).fieldOf("cooldowns").forGetter(SkeletonProfile::cooldownEnds),
            Codec.INT.optionalFieldOf("learning_version", 0).forGetter(p -> 1),
            BUILD.optionalFieldOf("before_training").forGetter(SkeletonProfile::beforeTraining)
    ).apply(i, SkeletonProfile::decode));
    private static AttachmentType<SkeletonProfile> data;

    private static SkeletonProfile decode(int level, int xp, List<Integer> ranks, List<ItemStack> escrow, int slot,
                                          float energy, List<Long> cooldowns, int version, Optional<Progression> original) {
        Progression progress = version == 0 ? Progression.fromLegacy(level, xp, ranks) : new Progression(level, xp, ranks);
        return new SkeletonProfile(progress, escrow, slot, energy, cooldowns, original);
    }

    static void register() {
        data = AttachmentRegistry.create(Identifier.fromNamespaceAndPath("mobarena", "skeleton"),
                builder -> builder.persistent(CODEC).copyOnDeath());
    }
    static SkeletonProfile get(ServerPlayer p) { return p.getAttachedOrElse(data, NEW); }
    void save(ServerPlayer p) { p.setAttached(data, this); }
    boolean active() { return escrow.size() == 9; }
    int rank(int i) { return build.ranks().get(i); }
    int level() { return build.level(); }
    int xp() { return build.xp(); }
    int points() { return build.points(); }
    int need() { return build.xpNeeded(); }
    double ad() { return 67.2 + 4.48 * Math.max(0, level() - 1); }
    double hp() { return 294 + 17.5 * Math.max(0, level() - 1); }
    double speed() { return HeroRoster.SKELETON.attackSpeed(level()); }

    SkeletonProfile equip(List<ItemStack> originals, int slot) {
        return new SkeletonProfile(build,List.copyOf(originals),slot,energy,cooldownEnds,beforeTraining);
    }
    SkeletonProfile combat(float resource, List<Long> until) {
        return new SkeletonProfile(build,escrow,originalSlot,resource,List.copyOf(until),beforeTraining);
    }
    SkeletonProfile progress(Progression next) {
        return new SkeletonProfile(next,escrow,originalSlot,energy,cooldownEnds,beforeTraining);
    }
    SkeletonProfile toggleTraining() {
        var origin = beforeTraining.isPresent() ? beforeTraining : Optional.of(build);
        var next = level() == Progression.MAX_LEVEL ? Progression.trainingZero() : Progression.trainingFull();
        return new SkeletonProfile(next,escrow,originalSlot,80f,READY,origin);
    }
    SkeletonProfile restoreTraining() {
        if (beforeTraining.isEmpty()) return this;
        return new SkeletonProfile(beforeTraining.get(),escrow,originalSlot,80f,READY,Optional.empty());
    }
}
