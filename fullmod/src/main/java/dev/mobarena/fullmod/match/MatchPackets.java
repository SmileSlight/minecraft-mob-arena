package dev.mobarena.fullmod.match;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Clients send short intents. Rosters, turns, purchases and visibility are computed on the server. */
public final class MatchPackets {
    private MatchPackets() {}

    public record Action(String name, String value, int room, int round) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "room_action_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.ofMember((value, buf) -> {
            buf.writeUtf(value.name, 20);
            buf.writeUtf(value.value, 96);
            buf.writeVarInt(value.room);
            buf.writeVarInt(value.round);
        }, buf -> new Action(buf.readUtf(20), buf.readUtf(96), buf.readVarInt(), buf.readVarInt()));
        @Override public Type<Action> type() { return TYPE; }
    }

    public record View(String json) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "room_view_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.ofMember(
                (value, buf) -> buf.writeUtf(value.json, 131072), buf -> new View(buf.readUtf(131072)));
        @Override public Type<View> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(View.TYPE, View.CODEC);
    }
}
