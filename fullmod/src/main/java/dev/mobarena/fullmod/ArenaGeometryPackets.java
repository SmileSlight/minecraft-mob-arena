package dev.mobarena.fullmod;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional projection of an actor's effective arena footprint. */
public final class ArenaGeometryPackets {
    public static final double LAYER_TOLERANCE = 1.25;

    private ArenaGeometryPackets() {}

    public record Actor(int entity, double surfaceY, float hitRadius, float selectionRadius) implements CustomPacketPayload {
        public static final Type<Actor> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "arena_geometry_actor_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Actor> CODEC = StreamCodec.ofMember((value, buffer) -> {
            buffer.writeVarInt(value.entity);
            buffer.writeDouble(value.surfaceY);
            buffer.writeFloat(value.hitRadius);
            buffer.writeFloat(value.selectionRadius);
        }, buffer -> new Actor(buffer.readVarInt(), buffer.readDouble(), buffer.readFloat(), buffer.readFloat()));

        @Override public Type<Actor> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Actor.TYPE, Actor.CODEC);
    }
}
