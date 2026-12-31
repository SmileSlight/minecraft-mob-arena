package dev.mobarena.fullmod;

import dev.mobarena.fullmod.server.ArenaServer;
import dev.mobarena.fullmod.server.mixin.AttributeLimits;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;

public final class MobArena implements ModInitializer {
    /** Personal input layout is available before the draft and during the respawn countdown. */
    public static final AttachmentType<Boolean> CLASSIC_CONTROLS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("mobarena", "classic_controls"),
            builder -> builder.persistent(com.mojang.serialization.Codec.BOOL).copyOnDeath()
                    .syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));
    /** Tracking clients can resolve a temporary summon's side even when its owner is offscreen. */
    public static final AttachmentType<String> SUMMON_OWNER = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("mobarena", "summon_owner"),
            builder -> builder.syncWith(ByteBufCodecs.stringUtf8(16), AttachmentSyncPredicate.all()));
    /** The client receives a vanilla snow golem for a server-side training dummy. */
    public static final AttachmentType<Boolean> TRAINING_DUMMY = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("mobarena", "training_dummy"),
            builder -> builder.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

    @Override
    public void onInitialize() {
        // Expand both peers' caps before native player-save loading; ordinary base HP stays unchanged.
        ((AttributeLimits) (Object) Attributes.MAX_HEALTH.value()).mobarena$setMaximum(1_000_000);
        ((AttributeLimits) (Object) Attributes.MAX_ABSORPTION.value()).mobarena$setMaximum(1_000_000);
        Wire.init();
        dev.mobarena.fullmod.match.MatchPackets.register();
        SceneStatusPackets.register();
        ArenaGeometryPackets.register();
        FeedbackPackets.register();
        PillagerPackets.register();
        ArenaServer.init();
    }
}
