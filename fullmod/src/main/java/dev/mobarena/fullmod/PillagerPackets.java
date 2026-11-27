package dev.mobarena.fullmod;

import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional authoritative ammunition/form metadata for the owner and current tracking viewers. */
public final class PillagerPackets {
    private static boolean registered;
    private PillagerPackets() {}

    public record State(long revision, long tick, int entity, UUID uuid, boolean active,
                        int remaining, int capacity, int reloadTicksLeft, int reloadTicks, float nextShotBoost,
                        boolean salvo, int salvoRounds, int salvoCapacity, int salvoTicksLeft) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "v6/pillager_state_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarLong(value.revision); buffer.writeVarLong(value.tick); buffer.writeVarInt(value.entity);
                    buffer.writeUUID(value.uuid); buffer.writeBoolean(value.active);
                    buffer.writeVarInt(value.remaining); buffer.writeVarInt(value.capacity);
                    buffer.writeVarInt(value.reloadTicksLeft); buffer.writeVarInt(value.reloadTicks); buffer.writeFloat(value.nextShotBoost);
                    buffer.writeBoolean(value.salvo); buffer.writeVarInt(value.salvoRounds); buffer.writeVarInt(value.salvoCapacity);
                    buffer.writeVarInt(value.salvoTicksLeft);
                }, buffer -> new State(buffer.readVarLong(), buffer.readVarLong(), buffer.readVarInt(), buffer.readUUID(), buffer.readBoolean(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readFloat(),
                        buffer.readBoolean(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));
        @Override public Type<State> type() { return TYPE; }
    }

    public record Mask(int actor, int serial, double x, double y, double z, float radius, int remainingTicks) {}

    /** Complete private snapshot of the clouds that actually constrain this viewer, after spell blocks. */
    public record Smoke(long revision, long tick, int viewer, UUID uuid, List<Mask> masks) implements CustomPacketPayload {
        public Smoke { masks = List.copyOf(masks); }
        public static final Type<Smoke> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "v6/pillager_smoke_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Smoke> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarLong(value.revision); buffer.writeVarLong(value.tick); buffer.writeVarInt(value.viewer); buffer.writeUUID(value.uuid);
                    if (value.masks.size() > 256) throw new IllegalArgumentException("Too many smoke masks");
                    buffer.writeVarInt(value.masks.size());
                    for (var mask : value.masks) {
                        buffer.writeVarInt(mask.actor); buffer.writeVarInt(mask.serial);
                        buffer.writeDouble(mask.x); buffer.writeDouble(mask.y); buffer.writeDouble(mask.z);
                        buffer.writeFloat(mask.radius); buffer.writeVarInt(mask.remainingTicks);
                    }
                }, buffer -> {
                    long revision = buffer.readVarLong(), tick = buffer.readVarLong();
                    int viewer = buffer.readVarInt(); UUID uuid = buffer.readUUID(); int count = buffer.readVarInt();
                    if (count < 0 || count > 256) throw new IllegalArgumentException("Invalid smoke mask count");
                    var masks = new ArrayList<Mask>(count);
                    for (int i = 0; i < count; i++) masks.add(new Mask(buffer.readVarInt(), buffer.readVarInt(), buffer.readDouble(),
                            buffer.readDouble(), buffer.readDouble(), buffer.readFloat(), buffer.readVarInt()));
                    return new Smoke(revision, tick, viewer, uuid, masks);
                });
        @Override public Type<Smoke> type() { return TYPE; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(State.TYPE, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Smoke.TYPE, Smoke.CODEC);
    }
}
