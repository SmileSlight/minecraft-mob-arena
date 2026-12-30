package dev.mobarena.fullmod;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import dev.mobarena.fullmod.data.CatalogLimits;

/** Versioned play channels shared by the dedicated server and the client. Slots are one-based. */
public final class Wire {
    // The 52-hero catalog exceeds the v8 client's decoder limit. Reject a mismatched
    // client during channel negotiation, before the first catalog or appearance packet.
    public static final int PROTOCOL = 9;
    public static final int BASIC_TAP = 11;
    public static final int CAST = 1, UPGRADE = 2, BASIC_START = 3, BASIC_STOP = 4,
            SELECT = 5, LEAVE = 6, LEVEL_UP = 7, TEST_COOLDOWN = 8, TEST_LEVEL = 9, BASIC_CANCEL = 10;
    public static final int TOGGLE_AUTO_AIM = 12;
    public static final int EQUIPMENT = 13, SUMMONER = 14, TOGGLE_LEAGUE = 15,
            TOGGLE_CAMERA_UNLOCK = 16, TOGGLE_DETAILS = 17,
            CAST_BEGIN = 18, CAST_RELEASE = 19, CAST_CANCEL = 20;
    public static final int TOGGLE_CAMERA_SIDE = 21, AIM_UPDATE = 22, CAST_RELEASE_MANUAL = 23;
    /** One manually aimed Pillager cannon round; normal basic input never fires the deployed cannon. */
    public static final int PILLAGER_FIRE = 24;
    /** OP-only inventory training switch. It never changes HP, charge counts or the Pillager magazine. */
    public static final int TEST_RESOURCE = 25;
    public static final int CUE_BASIC = 1, CUE_WINDUP = 2, CUE_CAST = 3, CUE_IMPACT = 4,
            CUE_FIELD_START = 5, CUE_FIELD_END = 6, CUE_PROJECTILE = 7, CUE_CANCEL = 8;
    public static final int CUE_EMPOWERED = 1 << 8, CUE_CRITICAL = 1 << 9, CUE_TERMINAL = 1 << 10;
    public static final int CUE_CONSUMED = 1 << 11;
    // Bits 12..27 carry SurgeCue's lightning segment length on impact packets.
    /** First real area scan, independent of whether a victim was damaged. Never drives animation. */
    public static final int CUE_FIELD_CONTACT = 1 << 28;
    /** Confirmed non-damage passive proc at the recipient's feet. Cosmetic only, never an attack or cast. */
    public static final int CUE_PASSIVE_FX = 1 << 29;
    public static final int CONTROL_MOVE = 1, CONTROL_JUMP = 2, CONTROL_ATTACK = 4, CONTROL_CAST = 8;
    /** Qualifies the existing cast lock; old clients retain the same four low-bit locks. */
    public static final int CONTROL_SUPPRESSION = 1 << 4;
    /** The caster's own ethereal state pauses an attack order without permitting a shot. */
    public static final int CONTROL_KEEP_TARGET = 1 << 5;
    public static final int MOTION_DASH = 1, MOTION_BLINK = 2, MOTION_LAUNCH = 3,
            MOTION_ACK = 4, MOTION_REJECT = 5, MOTION_CANCEL = 6;
    /** Rabbit vault and Phantom flight use the same Motion payload with an elevated crossing. */
    public static final int MOTION_VAULT = 7;
    public static final int REGION_START = 1, REGION_REDIRECT = 2, REGION_END = 3, REGION_REFRESH = 4;
    public static final int REGION_RETURNING = 1 << 8, REGION_REFLECTED = 1 << 9;
    public static final int REGION_DRAGGED = 1 << 3;
    public static final int REGION_CONSUMED = 1 << 4;
    /** A server-owned moving missile using a skill's registered projectile configuration. */
    public static final int REGION_PROJECTILE = 1 << 5, REGION_EMPOWERED = 1 << 6;

    private Wire() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> channel(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("mobarena", "v" + PROTOCOL + "/" + name));
    }

    public record Input(int action, int slot, int sequence) implements CustomPacketPayload {
        public static final Type<Input> TYPE = channel("input");
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC =
                StreamCodec.ofMember(Input::write, b -> new Input(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(action);
            b.writeVarInt(slot);
            b.writeVarInt(sequence);
        }
        @Override public Type<Input> type() { return TYPE; }
    }

    public record Choose(String hero) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = channel("choose");
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeUtf(v.hero, 128), b -> new Choose(b.readUtf(128)));
        @Override public Type<Choose> type() { return TYPE; }
    }

    public record Catalog(String json) implements CustomPacketPayload {
        public static final Type<Catalog> TYPE = channel("catalog");
        public static final StreamCodec<RegistryFriendlyByteBuf, Catalog> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeUtf(v.json, CatalogLimits.MAX_SYNC_CHARACTERS),
                        b -> new Catalog(b.readUtf(CatalogLimits.MAX_SYNC_CHARACTERS)));
        @Override public Type<Catalog> type() { return TYPE; }
    }

    public record Stats(String json) implements CustomPacketPayload {
        public static final Type<Stats> TYPE = channel("stats");
        public static final StreamCodec<RegistryFriendlyByteBuf, Stats> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeUtf(v.json, 32768), b -> new Stats(b.readUtf(32768)));
        @Override public Type<Stats> type() { return TYPE; }
    }

    /** Optional read-only query. It cannot change a basic attack, cast or movement order. */
    public record Inspect(int entityId) implements CustomPacketPayload {
        public static final Type<Inspect> TYPE = channel("inspect");
        public static final StreamCodec<RegistryFriendlyByteBuf, Inspect> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeVarInt(v.entityId), b -> new Inspect(b.readVarInt()));
        @Override public Type<Inspect> type() { return TYPE; }
    }

    /** A fresh public hero snapshot, or just the requested id if the target is unavailable. */
    public record Inspected(String json) implements CustomPacketPayload {
        public static final int MAX_LENGTH = 65536;
        public static final Type<Inspected> TYPE = channel("inspected");
        public static final StreamCodec<RegistryFriendlyByteBuf, Inspected> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeUtf(v.json, MAX_LENGTH), b -> new Inspected(b.readUtf(MAX_LENGTH)));
        @Override public Type<Inspected> type() { return TYPE; }
    }

    /** A server-completed charge releases only the preview opened by the same press. */
    public record ChargeEnd(int press) implements CustomPacketPayload {
        public static final Type<ChargeEnd> TYPE = channel("charge_end");
        public static final StreamCodec<RegistryFriendlyByteBuf, ChargeEnd> CODEC = StreamCodec.ofMember(
                (v, b) -> b.writeVarInt(v.press), b -> new ChargeEnd(b.readVarInt()));
        @Override public Type<ChargeEnd> type() { return TYPE; }
    }

    /** Cursor intent never contains a position to apply to the player. */
    public record Aim(int sequence, float dx, float dy, float dz) implements CustomPacketPayload {
        public static final Type<Aim> TYPE = channel("aim");
        public static final StreamCodec<RegistryFriendlyByteBuf, Aim> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.sequence); b.writeFloat(v.dx); b.writeFloat(v.dy); b.writeFloat(v.dz); },
                b -> new Aim(b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat()));
        @Override public Type<Aim> type() { return TYPE; }
    }

    /** An explicit click on one hovered entity. The server chooses whether it is a legal lock. */
    public record BasicTarget(int sequence, int entity, boolean manualFallback, float dx, float dy, float dz)
            implements CustomPacketPayload {
        public static final Type<BasicTarget> TYPE = channel("basic_target");
        public static final StreamCodec<RegistryFriendlyByteBuf, BasicTarget> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.sequence); b.writeVarInt(v.entity); b.writeBoolean(v.manualFallback);
                    b.writeFloat(v.dx); b.writeFloat(v.dy); b.writeFloat(v.dz); },
                b -> new BasicTarget(b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readFloat(), b.readFloat(), b.readFloat()));
        @Override public Type<BasicTarget> type() { return TYPE; }
    }

    /** Optional point-cast sibling channel; existing Input and CastIntent bytes stay unchanged. */
    public record TargetCast(int sequence, int slot, int phase, int entity, float dx, float dy, float dz)
            implements CustomPacketPayload {
        public static final Type<TargetCast> TYPE = channel("target_cast_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, TargetCast> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarInt(value.sequence); buffer.writeVarInt(value.slot);
                    buffer.writeVarInt(value.phase); buffer.writeVarInt(value.entity);
                    buffer.writeFloat(value.dx); buffer.writeFloat(value.dy); buffer.writeFloat(value.dz);
                }, buffer -> new TargetCast(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readFloat(), buffer.readFloat(), buffer.readFloat()));
        @Override public Type<TargetCast> type() { return TYPE; }
    }

    /** Optional identity target. A minion can leave its last map position between two snapshots. */
    public record TeleportAnchor(int sequence, int slot, int entity) implements CustomPacketPayload {
        public static final Type<TeleportAnchor> TYPE = channel("teleport_anchor_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, TeleportAnchor> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.sequence); b.writeVarInt(v.slot); b.writeVarInt(v.entity); },
                b -> new TeleportAnchor(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        public boolean valid() { return slot >= 1 && slot <= 2 && entity >= 0; }
        @Override public Type<TeleportAnchor> type() { return TYPE; }
    }

    /** Exact cursor at release. gearAim extends cursorAim to equipment and Smite without changing the codec. */
    public record GroundCast(int sequence, int slot, int phase, double x, double y, double z) implements CustomPacketPayload {
        public boolean loadout() {
            return phase == SUMMONER && slot >= 1 && slot <= 2
                    || phase == EQUIPMENT && slot >= 1 && slot <= 6;
        }

        public static final Type<GroundCast> TYPE = channel("ground_cast_v1");
        public static final StreamCodec<RegistryFriendlyByteBuf, GroundCast> CODEC = StreamCodec.ofMember(
                (value, buffer) -> {
                    buffer.writeVarInt(value.sequence); buffer.writeVarInt(value.slot); buffer.writeVarInt(value.phase);
                    buffer.writeDouble(value.x); buffer.writeDouble(value.y); buffer.writeDouble(value.z);
                }, buffer -> new GroundCast(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        @Override public Type<GroundCast> type() { return TYPE; }
    }

    /** One optional tracking record accompanying the normal basic projectile release cue. */
    public record BasicLock(int actor, int serial, int target) implements CustomPacketPayload {
        public static final Type<BasicLock> TYPE = channel("basic_lock");
        public static final StreamCodec<RegistryFriendlyByteBuf, BasicLock> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.actor); b.writeVarInt(v.serial); b.writeVarInt(v.target); },
                b -> new BasicLock(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<BasicLock> type() { return TYPE; }
    }

    /** BEGIN time is server-owned; RELEASE coordinates are validated against the skill definition. */
    public record CastIntent(int sequence, int slot, int phase, double x, double y, double z,
                             double tx, double ty, double tz) implements CustomPacketPayload {
        public static final Type<CastIntent> TYPE = channel("cast_intent");
        public static final StreamCodec<RegistryFriendlyByteBuf, CastIntent> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.sequence); b.writeVarInt(v.slot); b.writeVarInt(v.phase);
                    b.writeDouble(v.x); b.writeDouble(v.y); b.writeDouble(v.z);
                    b.writeDouble(v.tx); b.writeDouble(v.ty); b.writeDouble(v.tz); },
                b -> new CastIntent(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readDouble(), b.readDouble(),
                        b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble()));
        @Override public Type<CastIntent> type() { return TYPE; }
    }

    public record HeroState(String hero, float attackRange, float attackSpeed, String resourceType,
                            String activeQ, String activeW, String activeE, String activeR) implements CustomPacketPayload {
        public static final Type<HeroState> TYPE = channel("hero_state");
        public static final StreamCodec<RegistryFriendlyByteBuf, HeroState> CODEC = StreamCodec.ofMember(
                HeroState::write, b -> new HeroState(b.readUtf(128), b.readFloat(), b.readFloat(), b.readUtf(32),
                        b.readUtf(128), b.readUtf(128), b.readUtf(128), b.readUtf(128)));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeUtf(hero, 128); b.writeFloat(attackRange); b.writeFloat(attackSpeed); b.writeUtf(resourceType, 32);
            b.writeUtf(activeQ, 128); b.writeUtf(activeW, 128); b.writeUtf(activeE, 128); b.writeUtf(activeR, 128);
        }
        @Override public Type<HeroState> type() { return TYPE; }
    }

    public record Statuses(String json) implements CustomPacketPayload {
        public static final Type<Statuses> TYPE = channel("statuses");
        public static final StreamCodec<RegistryFriendlyByteBuf, Statuses> CODEC =
                StreamCodec.ofMember((v, b) -> b.writeUtf(v.json, 65536), b -> new Statuses(b.readUtf(65536)));
        @Override public Type<Statuses> type() { return TYPE; }
    }

    public record Appearance(int entity, String hero) implements CustomPacketPayload {
        public static final Type<Appearance> TYPE = channel("appearance");
        public static final StreamCodec<RegistryFriendlyByteBuf, Appearance> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.entity); b.writeUtf(v.hero, 128); },
                b -> new Appearance(b.readVarInt(), b.readUtf(128)));
        @Override public Type<Appearance> type() { return TYPE; }
    }

    /** Form changes do not create a skill or movement lease. */
    public record HoverState(long revision, int entity, String hero, boolean active) implements CustomPacketPayload {
        public static final Type<HoverState> TYPE = channel("hover_state");
        public static final StreamCodec<RegistryFriendlyByteBuf, HoverState> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarLong(v.revision); b.writeVarInt(v.entity); b.writeUtf(v.hero, 128); b.writeBoolean(v.active); },
                b -> new HoverState(b.readVarLong(), b.readVarInt(), b.readUtf(128), b.readBoolean()));
        @Override public Type<HoverState> type() { return TYPE; }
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
        /** Only status: messages use dx as a presentation flag. */
        public static final float AUTHORED_STATUS = 1;
        public boolean authoredStatus() { return kind.startsWith("status:") && dx == AUTHORED_STATUS; }
        public static final Type<Fx> TYPE = channel("fx");
        public static final StreamCodec<RegistryFriendlyByteBuf, Fx> CODEC =
                StreamCodec.ofMember(Fx::write, b -> new Fx(b.readUtf(256), b.readVarInt(),
                        b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(),
                        b.readFloat(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeUtf(kind, 256); b.writeVarInt(owner);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeFloat(dx); b.writeFloat(dy); b.writeFloat(dz);
            b.writeVarInt(duration);
        }
        @Override public Type<Fx> type() { return TYPE; }
    }

    /** Catalog-indexed event, not a stream of per-frame entity transforms. */
    public record Cue(long revision, int actor, int hero, int skill, int phase, int serial, long serverTick,
                      double x, double y, double z, float dx, float dy, float dz, int duration, int flags)
            implements CustomPacketPayload {
        public static final Type<Cue> TYPE = channel("cue");
        public static final StreamCodec<RegistryFriendlyByteBuf, Cue> CODEC = StreamCodec.ofMember(Cue::write,
                b -> new Cue(b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readVarInt() - 1,
                        b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readDouble(), b.readDouble(), b.readDouble(),
                        b.readShort() / 32767f, b.readShort() / 32767f, b.readShort() / 32767f,
                        b.readVarInt(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarLong(revision); b.writeVarInt(actor); b.writeVarInt(hero); b.writeVarInt(skill + 1);
            b.writeVarInt(phase); b.writeVarInt(serial); b.writeVarLong(serverTick);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeShort(Math.round(Math.clamp(dx, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dy, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dz, -1, 1) * 32767));
            b.writeVarInt(duration); b.writeVarInt(flags);
        }
        @Override public Type<Cue> type() { return TYPE; }
    }

    /** Ordered, short-lived input lease, sent only to the controlled player. */
    public record Control(int actor, int serial, int flags, int duration) implements CustomPacketPayload {
        public static final Type<Control> TYPE = channel("control");
        public static final StreamCodec<RegistryFriendlyByteBuf, Control> CODEC = StreamCodec.ofMember(
                (v, b) -> { b.writeVarInt(v.actor); b.writeVarInt(v.serial); b.writeVarInt(v.flags); b.writeVarInt(v.duration); },
                b -> new Control(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Control> type() { return TYPE; }
    }

    /** Authoritative motion plan/ack; prediction never grants a hit or bypasses server collision. */
    public record Motion(int actor, int sequence, int mode, long serverTick, int duration,
                         double x, double y, double z, double tx, double ty, double tz, float arc)
            implements CustomPacketPayload {
        public static final Type<Motion> TYPE = channel("motion");
        public static final StreamCodec<RegistryFriendlyByteBuf, Motion> CODEC = StreamCodec.ofMember(Motion::write,
                b -> new Motion(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt(),
                        b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(actor); b.writeVarInt(sequence); b.writeVarInt(mode); b.writeVarLong(serverTick); b.writeVarInt(duration);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z); b.writeDouble(tx); b.writeDouble(ty); b.writeDouble(tz); b.writeFloat(arc);
        }
        @Override public Type<Motion> type() { return TYPE; }
    }

    /** One persistent-area definition plus exceptional collision/redirect/expiry checkpoints. */
    public record Region(long revision, int actor, int hero, int skill, int serial, long serverTick, int mode,
                         double x, double y, double z, float dx, float dy, float dz,
                         int duration, int target, int flags, int age, float speed, float castScale, float lengthOverride) implements CustomPacketPayload {
        public static final Type<Region> TYPE = channel("region");
        public static final StreamCodec<RegistryFriendlyByteBuf, Region> CODEC = StreamCodec.ofMember(Region::write,
                b -> new Region(b.readVarLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                        b.readVarLong(), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(),
                        b.readShort() / 32767f, b.readShort() / 32767f, b.readShort() / 32767f,
                        b.readVarInt(), b.readVarInt() - 1, b.readVarInt(), b.readVarInt(), b.readFloat(), b.readFloat(), b.readFloat()));
        public Region(long revision, int actor, int hero, int skill, int serial, long serverTick, int mode,
                      double x, double y, double z, float dx, float dy, float dz,
                      int duration, int target, int flags, int age, float speed) {
            this(revision, actor, hero, skill, serial, serverTick, mode, x, y, z, dx, dy, dz,
                    duration, target, flags, age, speed, 1, -1);
        }
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarLong(revision); b.writeVarInt(actor); b.writeVarInt(hero); b.writeVarInt(skill); b.writeVarInt(serial);
            b.writeVarLong(serverTick); b.writeVarInt(mode); b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeShort(Math.round(Math.clamp(dx, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dy, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dz, -1, 1) * 32767));
            b.writeVarInt(duration); b.writeVarInt(target + 1); b.writeVarInt(flags); b.writeVarInt(age); b.writeFloat(speed);
            b.writeFloat(castScale); b.writeFloat(lengthOverride);
        }
        @Override public Type<Region> type() { return TYPE; }
    }

    /** A missile or pickup's straight-motion segment; bounce/deflection creates a new segment. */
    public record ObjectCue(int actor, int serial, int kind, int mode, long serverTick,
                            double x, double y, double z, float dx, float dy, float dz,
                            float speed, float distance, int duration, int delay, int age) implements CustomPacketPayload {
        public static final Type<ObjectCue> TYPE = channel("object_cue");
        public static final StreamCodec<RegistryFriendlyByteBuf, ObjectCue> CODEC = StreamCodec.ofMember(ObjectCue::write,
                b -> new ObjectCue(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(),
                        b.readDouble(), b.readDouble(), b.readDouble(), b.readShort() / 32767f, b.readShort() / 32767f,
                        b.readShort() / 32767f, b.readFloat(), b.readFloat(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(actor); b.writeVarInt(serial); b.writeVarInt(kind); b.writeVarInt(mode); b.writeVarLong(serverTick);
            b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
            b.writeShort(Math.round(Math.clamp(dx, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dy, -1, 1) * 32767));
            b.writeShort(Math.round(Math.clamp(dz, -1, 1) * 32767));
            b.writeFloat(speed); b.writeFloat(distance); b.writeVarInt(duration); b.writeVarInt(delay); b.writeVarInt(age);
        }
        @Override public Type<ObjectCue> type() { return TYPE; }
    }

    public static void init() {
        DecoyPackets.register();
        CorpsePackets.register();
        PayloadTypeRegistry.playC2S().register(Input.TYPE, Input.CODEC);
        PayloadTypeRegistry.playC2S().register(Choose.TYPE, Choose.CODEC);
        PayloadTypeRegistry.playC2S().register(Aim.TYPE, Aim.CODEC);
        PayloadTypeRegistry.playC2S().register(BasicTarget.TYPE, BasicTarget.CODEC);
        PayloadTypeRegistry.playC2S().register(Inspect.TYPE, Inspect.CODEC);
        PayloadTypeRegistry.playC2S().register(TargetCast.TYPE, TargetCast.CODEC);
        PayloadTypeRegistry.playC2S().register(GroundCast.TYPE, GroundCast.CODEC);
        PayloadTypeRegistry.playC2S().register(TeleportAnchor.TYPE, TeleportAnchor.CODEC);
        PayloadTypeRegistry.playC2S().register(CastIntent.TYPE, CastIntent.CODEC);
        PayloadTypeRegistry.playS2C().register(Catalog.TYPE, Catalog.CODEC);
        PayloadTypeRegistry.playS2C().register(HeroState.TYPE, HeroState.CODEC);
        PayloadTypeRegistry.playS2C().register(Statuses.TYPE, Statuses.CODEC);
        PayloadTypeRegistry.playS2C().register(Appearance.TYPE, Appearance.CODEC);
        PayloadTypeRegistry.playS2C().register(HoverState.TYPE, HoverState.CODEC);
        PayloadTypeRegistry.playS2C().register(State.TYPE, State.CODEC);
        PayloadTypeRegistry.playS2C().register(Stats.TYPE, Stats.CODEC);
        PayloadTypeRegistry.playS2C().register(Inspected.TYPE, Inspected.CODEC);
        PayloadTypeRegistry.playS2C().register(Debuffs.TYPE, Debuffs.CODEC);
        PayloadTypeRegistry.playS2C().register(Guards.TYPE, Guards.CODEC);
        PayloadTypeRegistry.playS2C().register(Fx.TYPE, Fx.CODEC);
        PayloadTypeRegistry.playS2C().register(Cue.TYPE, Cue.CODEC);
        PayloadTypeRegistry.playS2C().register(ChargeEnd.TYPE, ChargeEnd.CODEC);
        PayloadTypeRegistry.playS2C().register(BasicLock.TYPE, BasicLock.CODEC);
        PayloadTypeRegistry.playS2C().register(Control.TYPE, Control.CODEC);
        PayloadTypeRegistry.playS2C().register(Motion.TYPE, Motion.CODEC);
        PayloadTypeRegistry.playS2C().register(Region.TYPE, Region.CODEC);
        PayloadTypeRegistry.playS2C().register(ObjectCue.TYPE, ObjectCue.CODEC);
    }
}
