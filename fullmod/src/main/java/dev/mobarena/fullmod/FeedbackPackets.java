package dev.mobarena.fullmod;

import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional, server-confirmed presentation facts. This packet never changes combat state. */
public final class FeedbackPackets {
    private static boolean registered;
    private FeedbackPackets() {}

    public record Event(long id, long tick, long revision, int actor, int target, int beneficiary, int serial,
                        UUID actorUuid, UUID targetUuid, UUID beneficiaryUuid, String dimension,
                        String kind, String tier, String damageKind, String shield, String detail,
                        String hero, String skill, float amount, double x, double y, double z,
                        float dx, float dz, boolean basic) implements CustomPacketPayload {
        public static final Type<Event> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "feedback_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Event> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarLong(value.id); buffer.writeVarLong(value.tick); buffer.writeVarLong(value.revision);
                    buffer.writeVarInt(value.actor); buffer.writeVarInt(value.target); buffer.writeVarInt(value.beneficiary);
                    buffer.writeVarInt(value.serial); buffer.writeUUID(value.actorUuid); buffer.writeUUID(value.targetUuid);
                    buffer.writeUUID(value.beneficiaryUuid); buffer.writeUtf(value.dimension, 128);
                    buffer.writeUtf(value.kind, 32); buffer.writeUtf(value.tier, 16); buffer.writeUtf(value.damageKind, 16);
                    buffer.writeUtf(value.shield, 24); buffer.writeUtf(value.detail, 128);
                    buffer.writeUtf(value.hero, 96); buffer.writeUtf(value.skill, 96); buffer.writeFloat(value.amount);
                    buffer.writeDouble(value.x); buffer.writeDouble(value.y); buffer.writeDouble(value.z);
                    buffer.writeFloat(value.dx); buffer.writeFloat(value.dz); buffer.writeBoolean(value.basic);
                }, buffer -> new Event(buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readUUID(), buffer.readUUID(), buffer.readUUID(), buffer.readUtf(128),
                        buffer.readUtf(32), buffer.readUtf(16), buffer.readUtf(16), buffer.readUtf(24), buffer.readUtf(128),
                        buffer.readUtf(96), buffer.readUtf(96), buffer.readFloat(), buffer.readDouble(), buffer.readDouble(),
                        buffer.readDouble(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()));
        @Override public Type<Event> type() { return TYPE; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Event.TYPE, Event.CODEC);
        PayloadTypeRegistry.playS2C().register(MinionBountyPacket.TYPE, MinionBountyPacket.CODEC);
    }
}
