package dev.mobarena.fullmod;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Settled reward. Positive keys identify a minion, negative keys identify individual tower receipts. */
public record MinionBountyPacket(int room, int round, int entity, Vec3 head, int amount, boolean assist)
        implements CustomPacketPayload {
    public static final Type<MinionBountyPacket> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("mobarena", "minion_bounty_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MinionBountyPacket> CODEC = StreamCodec.ofMember(
            (value, buf) -> {
                buf.writeVarInt(value.room);
                buf.writeVarInt(value.round);
                buf.writeVarInt(value.entity);
                buf.writeVec3(value.head);
                buf.writeVarInt(value.amount);
                buf.writeBoolean(value.assist);
            }, buf -> new MinionBountyPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVec3(), buf.readVarInt(), buf.readBoolean()));

    @Override public Type<MinionBountyPacket> type() { return TYPE; }
}
