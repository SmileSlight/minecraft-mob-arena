package dev.mobarena.fullmod;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Versioned play channels shared by the dedicated server and the client. Slots are one-based. */
public final class Wire {
    public static final int CAST = 1, UPGRADE = 2, BASIC_START = 3, BASIC_STOP = 4,
            SELECT = 5, LEAVE = 6, LEVEL_UP = 7, TEST_COOLDOWN = 8, TEST_LEVEL = 9;

    private Wire() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> channel(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("mobarena", "v1/" + name));
    }

    public record Input(int action, int slot) implements CustomPacketPayload {
        public static final Type<Input> TYPE = channel("input");
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC =
                StreamCodec.ofMember(Input::write, b -> new Input(b.readVarInt(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(action);
            b.writeVarInt(slot);
        }
        @Override public Type<Input> type() { return TYPE; }
    }

    public record State(boolean active, int level, int xp, int xpNeeded, int points,
                        float hp, float maxHp, float energy, float maxEnergy, float shield,
                        int q, int w, int e, int r, int qCd, int wCd, int eCd, int rCd,
                        int strideTicks, int hasteTicks, int shieldTicks) implements CustomPacketPayload {
        public static final Type<State> TYPE = channel("state");
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
                StreamCodec.ofMember(State::write, State::read);

        private static State read(RegistryFriendlyByteBuf b) {
            return new State(b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                    b.readVarInt(), b.readVarInt(), b.readVarInt());
        }
        private void write(RegistryFriendlyByteBuf b) {
            b.writeBoolean(active);
            b.writeVarInt(level); b.writeVarInt(xp); b.writeVarInt(xpNeeded); b.writeVarInt(points);
            b.writeFloat(hp); b.writeFloat(maxHp); b.writeFloat(energy); b.writeFloat(maxEnergy); b.writeFloat(shield);
            b.writeVarInt(q); b.writeVarInt(w); b.writeVarInt(e); b.writeVarInt(r);
            b.writeVarInt(qCd); b.writeVarInt(wCd); b.writeVarInt(eCd); b.writeVarInt(rCd);
            b.writeVarInt(strideTicks); b.writeVarInt(hasteTicks); b.writeVarInt(shieldTicks);
        }
        @Override public Type<State> type() { return TYPE; }
    }

    public record Guards(float w, int wTicks, float e, int eTicks) implements CustomPacketPayload {
        public static final Type<Guards> TYPE = channel("guards");
        public static final StreamCodec<RegistryFriendlyByteBuf, Guards> CODEC =
                StreamCodec.ofMember(Guards::write, b -> new Guards(b.readFloat(), b.readVarInt(),
                        b.readFloat(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeFloat(w); b.writeVarInt(wTicks);
            b.writeFloat(e); b.writeVarInt(eTicks);
        }
        @Override public Type<Guards> type() { return TYPE; }
    }

    public record Debuffs(int markTicks, int rootTicks, int breakTicks, int slowTicks) implements CustomPacketPayload {
        public static final Type<Debuffs> TYPE = channel("debuffs");
        public static final StreamCodec<RegistryFriendlyByteBuf, Debuffs> CODEC =
                StreamCodec.ofMember(Debuffs::write, b -> new Debuffs(b.readVarInt(), b.readVarInt(),
                        b.readVarInt(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(markTicks);
            b.writeVarInt(rootTicks);
            b.writeVarInt(breakTicks);
            b.writeVarInt(slowTicks);
        }
        @Override public Type<Debuffs> type() { return TYPE; }
    }

    public record Fx(String kind, int owner, double x, double y, double z, float dx, float dy, float dz,
                     int duration) implements CustomPacketPayload {
        public static final Type<Fx> TYPE = channel("fx");
        public static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC =
                StreamCodec.ofMember(Fx::write, b -> new Fx(b.readUtf(32), b.readVarInt(),
                        b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(),
                        b.readFloat(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeUtf(kind, 32); b.writeVarInt(owner);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeFloat(dx); b.writeFloat(dy); b.writeFloat(dz);
            b.writeVarInt(duration);
        }
        @Override public Type<Fx> type() { return TYPE; }
    }

    public static void init() {
        PayloadTypeRegistry.playC2S().register(Input.TYPE, Input.CODEC);
        PayloadTypeRegistry.playS2C().register(State.TYPE, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Debuffs.TYPE, Debuffs.CODEC);
        PayloadTypeRegistry.playS2C().register(Guards.TYPE, Guards.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.TYPE, Fx.CODEC);
    }
}
