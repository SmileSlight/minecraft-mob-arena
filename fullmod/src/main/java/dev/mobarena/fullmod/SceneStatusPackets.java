package dev.mobarena.fullmod;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional semantic metadata; the existing Fx and Cue wire formats remain unchanged. */
public final class SceneStatusPackets {
    private static boolean registered;
    private SceneStatusPackets() {}

    public record Counts(int entity, long tick, String json) implements CustomPacketPayload {
        public static final Type<Counts> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "status_counts_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Counts> CODEC = StreamCodec.ofMember(
                (value, buffer) -> { buffer.writeVarInt(value.entity); buffer.writeVarLong(value.tick); buffer.writeUtf(value.json, 32768); },
                buffer -> new Counts(buffer.readVarInt(), buffer.readVarLong(), buffer.readUtf(32768)));
        @Override public Type<Counts> type() { return TYPE; }
    }

    public record Target(int actor, int serial, int target, long tick, String json) implements CustomPacketPayload {
        public static final Type<Target> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "scene_target_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Target> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarInt(value.actor); buffer.writeVarInt(value.serial); buffer.writeVarInt(value.target);
                    buffer.writeVarLong(value.tick); buffer.writeUtf(value.json, 32768);
                }, buffer -> new Target(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarLong(), buffer.readUtf(32768)));
        @Override public Type<Target> type() { return TYPE; }
    }

    /** Recipient tiers owned by this connection's caster; never broadcast to other viewers. */
    public record PrivateMarks(int entity, long tick, String json) implements CustomPacketPayload {
        public static final Type<PrivateMarks> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "private_marks_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PrivateMarks> CODEC = StreamCodec.ofMember(
                (value, buffer) -> { buffer.writeVarInt(value.entity); buffer.writeVarLong(value.tick); buffer.writeUtf(value.json, 32768); },
                buffer -> new PrivateMarks(buffer.readVarInt(), buffer.readVarLong(), buffer.readUtf(32768)));
        @Override public Type<PrivateMarks> type() { return TYPE; }
    }

    public record Terrain(int actor, long serial, long tick, String json) implements CustomPacketPayload {
        public static final Type<Terrain> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "terrain_scene_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Terrain> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarInt(value.actor); buffer.writeVarLong(value.serial); buffer.writeVarLong(value.tick);
                    buffer.writeUtf(value.json, 32768);
                }, buffer -> new Terrain(buffer.readVarInt(), buffer.readVarLong(), buffer.readVarLong(), buffer.readUtf(32768)));
        @Override public Type<Terrain> type() { return TYPE; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Counts.TYPE, Counts.CODEC);
        PayloadTypeRegistry.playS2C().register(Target.TYPE, Target.CODEC);
        PayloadTypeRegistry.playS2C().register(PrivateMarks.TYPE, PrivateMarks.CODEC);
        PayloadTypeRegistry.playS2C().register(Terrain.TYPE, Terrain.CODEC);
    }
}
