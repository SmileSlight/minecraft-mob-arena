package dev.mobarena.fullmod;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.EnumSet;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;

/** Optional visual snapshots. Neither payload creates, moves or prolongs a world entity. */
public final class CorpsePackets {
    public static final int MAX_NATIVE_BYTES = 32 * 1024;
    public static final int MAX_PACKET_BYTES = 70 * 1024;
    private static boolean registered;

    private CorpsePackets() {}

    /** age is the frozen native tickCount; elapsedTicks is the lease age at this send. */
    public record Add(long serial, long revision, UUID subject, int entity, Identifier entityType,
                      Identifier dimension, String publicPlayerName, boolean player, String hero,
                      boolean dragonHover, boolean mountDismounted, double x, double y, double z, double groundY,
                      float yaw, float pitch, float bodyYaw, float headYaw, long deathTick, int age,
                      int holdTicks, int sinkTicks, int elapsedTicks, ClientboundSetEntityDataPacket metadata,
                      ClientboundSetEquipmentPacket equipment, GameProfile profile) implements CustomPacketPayload {
        public Add {
            Objects.requireNonNull(subject); Objects.requireNonNull(entityType); Objects.requireNonNull(dimension);
            Objects.requireNonNull(publicPlayerName); Objects.requireNonNull(hero);
            Objects.requireNonNull(metadata); Objects.requireNonNull(equipment);
            if (serial <= 0 || revision < 0 || entity <= 0 || deathTick < 0 || age < 0 || elapsedTicks < 0
                    || holdTicks < 0 || holdTicks > 1200 || sinkTicks < 1 || sinkTicks > 200
                    || publicPlayerName.length() > 16 || hero.length() > 96
                    || entityType.toString().length() > 128 || dimension.toString().length() > 128
                    || !coordinate(x) || !coordinate(y) || !coordinate(z) || !coordinate(groundY)
                    || !Float.isFinite(yaw) || !Float.isFinite(pitch) || !Float.isFinite(bodyYaw) || !Float.isFinite(headYaw)
                    || metadata.id() != entity || equipment.getEntity() != entity
                    || metadata.packedItems().size() > 255 || equipment.getSlots().isEmpty()
                    || equipment.getSlots().size() > EquipmentSlot.VALUES.size()
                    || player && (profile == null || !subject.equals(profile.id()) || !publicPlayerName.equals(profile.name()))
                    || !player && profile != null)
                throw new IllegalArgumentException("Invalid corpse presentation snapshot");
            var slots = EnumSet.noneOf(EquipmentSlot.class);
            for (var slot : equipment.getSlots())
                if (!slots.add(slot.getFirst())) throw new IllegalArgumentException("Duplicate corpse equipment slot");
        }

        public Add withElapsedTicks(int elapsed) {
            return new Add(serial, revision, subject, entity, entityType, dimension, publicPlayerName, player, hero,
                    dragonHover, mountDismounted, x, y, z, groundY, yaw, pitch, bodyYaw, headYaw,
                    deathTick, age, holdTicks, sinkTicks, elapsed, metadata, equipment, profile);
        }

        public static final Type<Add> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "corpse_add_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Add> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarLong(value.serial); buffer.writeVarLong(value.revision); buffer.writeUUID(value.subject);
                    buffer.writeVarInt(value.entity); buffer.writeUtf(value.entityType.toString(), 128);
                    buffer.writeUtf(value.dimension.toString(), 128); buffer.writeUtf(value.publicPlayerName, 16);
                    buffer.writeBoolean(value.player); buffer.writeUtf(value.hero, 96);
                    buffer.writeBoolean(value.dragonHover); buffer.writeBoolean(value.mountDismounted);
                    buffer.writeDouble(value.x); buffer.writeDouble(value.y); buffer.writeDouble(value.z); buffer.writeDouble(value.groundY);
                    buffer.writeFloat(value.yaw); buffer.writeFloat(value.pitch); buffer.writeFloat(value.bodyYaw); buffer.writeFloat(value.headYaw);
                    buffer.writeVarLong(value.deathTick); buffer.writeVarInt(value.age);
                    buffer.writeVarInt(value.holdTicks); buffer.writeVarInt(value.sinkTicks); buffer.writeVarInt(value.elapsedTicks);
                    writeNative(buffer, ClientboundSetEntityDataPacket.STREAM_CODEC, value.metadata);
                    writeNative(buffer, ClientboundSetEquipmentPacket.STREAM_CODEC, value.equipment);
                    if (value.player) writeNative(buffer, ByteBufCodecs.GAME_PROFILE, value.profile);
                }, CorpsePackets::readAdd);

        @Override public Type<Add> type() { return TYPE; }
    }

    public record Remove(UUID subject, long serial) implements CustomPacketPayload {
        public Remove {
            Objects.requireNonNull(subject);
            if (serial <= 0) throw new IllegalArgumentException("Invalid corpse presentation serial");
        }
        public static final Type<Remove> TYPE = new Type<>(Identifier.fromNamespaceAndPath("mobarena", "corpse_remove_v1"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Remove> CODEC = StreamCodec.ofMember(
                (value, buffer) -> { buffer.writeUUID(value.subject); buffer.writeVarLong(value.serial); },
                buffer -> new Remove(buffer.readUUID(), buffer.readVarLong()));
        @Override public Type<Remove> type() { return TYPE; }
    }

    /** Preflight the exact codecs before publishing a lease; oversized visuals fail locally. */
    public static boolean fits(Add value, RegistryAccess registries) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_PACKET_BYTES), registries);
        try {
            Add.CODEC.encode(buffer, value);
            return buffer.readableBytes() <= MAX_PACKET_BYTES;
        } catch (RuntimeException failure) {
            return false;
        } finally {
            buffer.release();
        }
    }

    private static boolean coordinate(double value) { return Double.isFinite(value) && Math.abs(value) <= 30_000_000; }

    private static Add readAdd(RegistryFriendlyByteBuf buffer) {
        long serial = buffer.readVarLong(), revision = buffer.readVarLong();
        UUID subject = buffer.readUUID(); int entity = buffer.readVarInt();
        Identifier entityType = Identifier.parse(buffer.readUtf(128)), dimension = Identifier.parse(buffer.readUtf(128));
        String name = buffer.readUtf(16); boolean player = buffer.readBoolean(); String hero = buffer.readUtf(96);
        boolean hover = buffer.readBoolean(), dismounted = buffer.readBoolean();
        double x = buffer.readDouble(), y = buffer.readDouble(), z = buffer.readDouble(), ground = buffer.readDouble();
        float yaw = buffer.readFloat(), pitch = buffer.readFloat(), body = buffer.readFloat(), head = buffer.readFloat();
        long deathTick = buffer.readVarLong(); int age = buffer.readVarInt(), hold = buffer.readVarInt();
        int sink = buffer.readVarInt(), elapsed = buffer.readVarInt();
        var metadata = readNative(buffer, ClientboundSetEntityDataPacket.STREAM_CODEC);
        var equipment = readNative(buffer, ClientboundSetEquipmentPacket.STREAM_CODEC);
        GameProfile profile = player ? readNative(buffer, ByteBufCodecs.GAME_PROFILE) : null;
        return new Add(serial, revision, subject, entity, entityType, dimension, name, player, hero, hover, dismounted,
                x, y, z, ground, yaw, pitch, body, head, deathTick, age, hold, sink, elapsed, metadata, equipment, profile);
    }

    private static <T> void writeNative(RegistryFriendlyByteBuf destination, StreamCodec<? super RegistryFriendlyByteBuf, T> codec, T packet) {
        var nested = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_NATIVE_BYTES), destination.registryAccess());
        try {
            codec.encode(nested, packet);
            destination.writeVarInt(nested.readableBytes());
            destination.writeBytes(nested);
        } finally {
            nested.release();
        }
    }

    private static <T> T readNative(RegistryFriendlyByteBuf source, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
        int length = source.readVarInt();
        if (length < 1 || length > MAX_NATIVE_BYTES || length > source.readableBytes())
            throw new IllegalArgumentException("Invalid corpse native snapshot length");
        var nested = new RegistryFriendlyByteBuf(source.readSlice(length), source.registryAccess());
        T packet = codec.decode(nested);
        if (nested.isReadable()) throw new IllegalArgumentException("Trailing corpse native snapshot data");
        return packet;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.playS2C().register(Add.TYPE, Add.CODEC);
        PayloadTypeRegistry.playS2C().register(Remove.TYPE, Remove.CODEC);
    }
}
