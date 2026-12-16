package dev.mobarena.fullmod.match;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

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

    /** One visible segment per missile per room step. No source or target identity is sent. */
    public record Flight(int id, int kind, int side, Vec3 from, Vec3 to, boolean hit) {}

    public record Volley(int room, int round, List<Flight> flights) implements CustomPacketPayload {
        public static final int LIMIT = 96;
        public static final Type<Volley> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "room_volley_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Volley> CODEC = StreamCodec.ofMember((value, buf) -> {
            buf.writeVarInt(value.room);
            buf.writeVarInt(value.round);
            buf.writeVarInt(value.flights.size());
            for (Flight shot : value.flights) {
                buf.writeVarInt(shot.id);
                buf.writeByte(shot.kind | shot.side << 2 | (shot.hit ? 8 : 0));
                buf.writeVec3(shot.from);
                Vec3 step = shot.to.subtract(shot.from);
                buf.writeFloat((float)step.x);
                buf.writeFloat((float)step.y);
                buf.writeFloat((float)step.z);
            }
        }, buf -> {
            int room = buf.readVarInt(), round = buf.readVarInt(), size = buf.readVarInt();
            if (size < 0 || size > LIMIT) throw new IllegalArgumentException("Invalid volley length");
            List<Flight> shots = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                int id = buf.readVarInt(), flags = buf.readUnsignedByte();
                Vec3 from = buf.readVec3(), to = from.add(buf.readFloat(), buf.readFloat(), buf.readFloat());
                shots.add(new Flight(id, flags & 3, (flags >> 2) & 1, from, to, (flags & 8) != 0));
            }
            return new Volley(room, round, shots);
        });
        @Override public Type<Volley> type() { return TYPE; }
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(Volley.TYPE, Volley.CODEC);
        PayloadTypeRegistry.playC2S().register(Action.TYPE, Action.CODEC);
        PayloadTypeRegistry.playS2C().register(View.TYPE, View.CODEC);
    }
}
