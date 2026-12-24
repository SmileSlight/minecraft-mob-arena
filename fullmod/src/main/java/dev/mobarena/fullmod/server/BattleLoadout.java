package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.BattleKeys;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Active game mode owns the equipment, summoner spells and economy for each player. */
public final class BattleLoadout {
    public record Slot(String id, String name, boolean enabled, int cooldownTicks, int totalCooldownTicks) {
        public Slot {
            id = Objects.requireNonNullElse(id, "");
            name = Objects.requireNonNullElse(name, "未接入");
            cooldownTicks = Math.max(0, cooldownTicks);
            totalCooldownTicks = Math.max(cooldownTicks, totalCooldownTicks);
        }
        public static Slot empty() { return new Slot("", "未接入", false, 0, 0); }
    }
    public record Snapshot(List<Slot> equipment, List<Slot> summoners, long gold, boolean goldAvailable,
                           boolean equipmentAvailable, boolean summonersAvailable) {
        public Snapshot {
            equipment = fit(equipment, 6);
            summoners = fit(summoners, 2);
            gold = Math.max(0, gold);
        }
    }
    public interface Provider {
        Snapshot snapshot(ServerPlayer player);
        boolean useEquipment(ServerPlayer player, int slot);
        boolean useSummoner(ServerPlayer player, int slot);
        default boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch) {
            return useSummoner(player, slot);
        }
        default boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch, Vec3 cursor) {
            return cursor == null && useSummoner(player, slot, yaw, pitch);
        }
        default boolean useTeleport(ServerPlayer player, int slot, int anchor) { return false; }
    }
    private static final Snapshot EMPTY = new Snapshot(List.of(), List.of(), 0, false, false, false);
    private static final Provider DISABLED = new Provider() {
        @Override public Snapshot snapshot(ServerPlayer player) { return EMPTY; }
        @Override public boolean useEquipment(ServerPlayer player, int slot) { return false; }
        @Override public boolean useSummoner(ServerPlayer player, int slot) { return false; }
    };
    private static Provider provider = DISABLED;
    private record Aim(UUID owner, Vec3 point) {}
    private static final ThreadLocal<Aim> AIM = new ThreadLocal<>();
    private BattleLoadout() {}

    public static void install(Provider replacement) { provider = Objects.requireNonNull(replacement); }
    public static void reset() { provider = DISABLED; }
    public static Snapshot snapshot(ServerPlayer player) {
        var snapshot = provider.snapshot(player);
        return snapshot == null ? EMPTY : snapshot;
    }
    public static boolean useEquipment(ServerPlayer player, int slot) {
        return useEquipment(player, slot, null);
    }

    /** Only the owner of this synchronous activation may use its cursor. No aim survives a cast. */
    public static Vec3 gearAim(ServerPlayer player) {
        return player == null ? null : currentAim(player.getUUID());
    }

    static Vec3 currentAim(UUID owner) {
        var aim = AIM.get();
        return aim != null && aim.owner().equals(owner) ? aim.point() : null;
    }

    static boolean withAim(UUID owner, Vec3 cursor, BooleanSupplier activation) {
        var previous = AIM.get();
        AIM.set(new Aim(owner, cursor));
        try { return activation.getAsBoolean(); }
        finally {
            if (previous == null) AIM.remove();
            else AIM.set(previous);
        }
    }

    /** A pointer supplies only horizontal coordinates. The match supplies the terrain plane. */
    static Vec3 mapGround(MatchMap map, Vec3 cursor) {
        if (cursor == null || !Double.isFinite(cursor.lengthSqr())) return null;
        var point = new Vec3(cursor.x, map.groundY(), cursor.z);
        return map.inside(point) ? point : null;
    }

    private static Vec3 ground(ServerPlayer player, Vec3 cursor, BattleKeys.GearAim kind) {
        var room = MatchRooms.room(player);
        if (kind == BattleKeys.GearAim.NONE || room == null || !room.active() || room.paused()
                || room.level() != player.level() || room.side(player) < 0) return null;
        Vec3 point = mapGround(room.map(), cursor);
        if (point == null || !player.level().hasChunkAt(BlockPos.containing(point))) return null;
        // Directional items may aim through fog. Their movement and collision are still server-owned.
        if (kind != BattleKeys.GearAim.DIRECTION && room.map().wall(point)) return null;
        if (kind == BattleKeys.GearAim.ALLY && !CombatVision.region(player, point)) return null;
        return point;
    }

    static boolean canActivate(Slot item, boolean canCast, boolean splitting) {
        // Item identity comes from the server slot. Quicksilver may remove suppression, not a rebirth.
        return item.enabled() && item.cooldownTicks() == 0 && !splitting
                && (canCast || "scimitar".equals(item.id()));
    }

    static boolean useEquipment(ServerPlayer player, int slot, Vec3 cursor) {
        if (!ready(player) || slot < 0 || slot >= 6) return false;
        var state = snapshot(player);
        var item = state.equipment().get(slot);
        if (!state.equipmentAvailable() || !item.enabled()) {
            ArenaServer.tip(player, "装备栏尚未接入装备系统");
            return false;
        }
        if (!canActivate(item, ArenaStatuses.canCast(player), V19SignatureMechanics.splitting(player))) return false;
        Vec3 point = cursor == null ? null : ground(player, cursor, BattleKeys.gearAim(item.id()));
        if (cursor != null && point == null) return false;
        return withAim(player.getUUID(), point, () -> provider.useEquipment(player, slot));
    }
    public static boolean useSummoner(ServerPlayer player, int slot) {
        return useSummoner(player, slot, player.getYRot(), player.getXRot());
    }
    public static boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch) {
        return useSummoner(player, slot, yaw, pitch, null);
    }
    static boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch, Vec3 cursor) {
        return useSummoner(player, slot, yaw, pitch, cursor, -1);
    }
    static boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch, Vec3 cursor, int anchor) {
        if (!ready(player) || slot < 0 || slot >= 2
                || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return false;
        var state = snapshot(player);
        var spell = state.summoners().get(slot);
        if (!state.summonersAvailable() || !spell.enabled()) {
            ArenaServer.tip(player, "召唤师技能尚未配置");
            return false;
        }
        boolean unbreakable = V19SignatureMechanics.splitting(player) || SeasonGear.stasis(player)
                || ArenaStatuses.has(player, "airborne") || ArenaStatuses.has(player, "suppression")
                || ArenaStatuses.has(player, "grab");
        if (anchor >= 0 && !"teleport".equals(spell.id())) return false;
        if (!canSummon(spell, ArenaStatuses.canCast(player), unbreakable)) {
            if (anchor >= 0) teleportHint(player, spell.cooldownTicks() > 0 ? "传送冷却中" : "受控期间无法传送");
            return false;
        }
        if (anchor >= 0) return provider.useTeleport(player, slot, anchor);
        if (cursor == null) return provider.useSummoner(player, slot, yaw, pitch, null);
        var room = MatchRooms.room(player);
        if (room == null || !room.active() || room.level() != player.level() || room.side(player) < 0) return false;
        var point = spellPoint(room.map(), spell.id(), cursor);
        if (point == null) return false;
        // Keep the requested distance. A direction alone cannot distinguish two targets on one ray.
        float heading = smiteYaw(player.position(), point);
        return provider.useSummoner(player, slot, Float.isFinite(heading) ? heading : yaw, 0, point);
    }

    static void teleportHint(ServerPlayer player, String text) {
        if (!MatchBot.isBot(player))
            player.displayClientMessage(dev.mobarena.fullmod.CombatFeedback.TELEPORT.message(text), true);
    }

    static boolean canSummon(Slot spell, boolean canCast, boolean unbreakable) {
        return spell.enabled() && spell.cooldownTicks() == 0 && !unbreakable
                && (canCast || "cleanse".equals(spell.id()));
    }

    static Vec3 spellPoint(MatchMap map, String id, Vec3 cursor) {
        if (cursor == null || !Double.isFinite(cursor.lengthSqr())) return null;
        // Flash can point beyond the map. Its runtime will clamp range and validate the landing.
        // Heal uses the cursor as a hint only and may fall back to the weakest nearby ally.
        return switch (id) {
            case "blink", "hexflash", "heal" -> new Vec3(cursor.x, map.groundY(), cursor.z);
            case "ignite", "smite", "exhaust", "teleport" -> mapGround(map, cursor);
            default -> null;
        };
    }
    static float smiteYaw(Vec3 feet, Vec3 cursor) {
        Vec3 aim = TargetCastRules.cursorHeading(feet, cursor);
        return aim == null ? Float.NaN : (float)Math.toDegrees(Math.atan2(-aim.x, aim.z));
    }
    public static void write(JsonObject target, ServerPlayer player) {
        var state = snapshot(player);
        target.add("equipment", json(state.equipment()));
        target.add("summoners", json(state.summoners()));
        target.addProperty("gold", state.gold());
        target.addProperty("goldAvailable", state.goldAvailable());
        target.addProperty("equipmentAvailable", state.equipmentAvailable());
        target.addProperty("summonersAvailable", state.summonersAvailable());
    }
    private static boolean ready(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && ArenaServer.active(player)
                && !MatchParticipant.waiting(player) && !MatchRooms.paused(player)
                && player.containerMenu == player.inventoryMenu;
    }
    private static List<Slot> fit(List<Slot> input, int count) {
        var result = new java.util.ArrayList<Slot>(count);
        for (int i = 0; i < count; i++) result.add(input != null && i < input.size() && input.get(i) != null
                ? input.get(i) : Slot.empty());
        return List.copyOf(result);
    }
    private static JsonArray json(List<Slot> slots) {
        var out = new JsonArray();
        for (var slot : slots) {
            var row = new JsonObject();
            row.addProperty("id", slot.id()); row.addProperty("name", slot.name());
            row.addProperty("enabled", slot.enabled()); row.addProperty("cooldownTicks", slot.cooldownTicks());
            row.addProperty("totalCooldownTicks", slot.totalCooldownTicks());
            out.add(row);
        }
        return out;
    }
}
