package dev.mobarena.fullmod;

import java.util.Objects;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Optional appearance leases bound to existing server-owned, damageable decoys. */
public final class DecoyPackets {
    public static final int MAX_LEGACY_TICKS = 1200;
    // Match the 60-second summon limit at the highest supported engine rate (120 TPS).
    // The client advances this lease in engine ticks, including on late joins.
    public static final int MAX_ENGINE_TICKS = MAX_LEGACY_TICKS * 6;
    private static boolean registered;
    private DecoyPackets() {}

    /** The nested recipe describes the caster, never a second world entity. */
    public record Add(UUID subject, int entity, int remainingTicks, CorpsePackets.Add appearance)
            implements CustomPacketPayload {
        public Add {
            Objects.requireNonNull(subject);
            Objects.requireNonNull(appearance);
            if (entity <= 0 || remainingTicks < 1 || remainingTicks > MAX_ENGINE_TICKS || !appearance.player()
                    || appearance.hero().isEmpty() || appearance.profile() == null
                    || subject.equals(appearance.subject()) || entity == appearance.entity())
                throw new IllegalArgumentException("Invalid costume decoy lease");
        }
        public Add withRemainingTicks(int ticks) { return new Add(subject, entity, ticks, appearance); }
        public static final Type<Add> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "decoy_add_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Add> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeUUID(value.subject); buffer.writeVarInt(value.entity); buffer.writeVarInt(value.remainingTicks);
                    CorpsePackets.Add.CODEC.encode(buffer, value.appearance);
                }, buffer -> new Add(buffer.readUUID(), buffer.readVarInt(), buffer.readVarInt(), CorpsePackets.Add.CODEC.decode(buffer)));
        @Override public Type<Add> type() { return TYPE; }
    }

    public record Remove(UUID subject, long serial) implements CustomPacketPayload {
        public Remove {
            Objects.requireNonNull(subject);
            if (serial <= 0) throw new IllegalArgumentException("Invalid costume decoy serial");
        }
        public static final Type<Remove> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "decoy_remove_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.ofMember(
                (value, buffer) -> { buffer.writeUUID(value.subject); buffer.writeVarLong(value.serial); },
                buffer -> new Remove(buffer.readUUID(), buffer.readVarLong()));
        @Override public Type<Remove> type() { return TYPE; }
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Add.TYPE, Add.CODEC);
        PayloadTypeRegistry.playS2C().register(Remove.TYPE, Remove.CODEC);
    }
}
