package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Objects;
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
    }
    private static final Snapshot EMPTY = new Snapshot(List.of(), List.of(), 0, false, false, false);
    private static final Provider DISABLED = new Provider() {
        @Override public Snapshot snapshot(ServerPlayer player) { return EMPTY; }
        @Override public boolean useEquipment(ServerPlayer player, int slot) { return false; }
        @Override public boolean useSummoner(ServerPlayer player, int slot) { return false; }
    };
    private static Provider provider = DISABLED;
    private BattleLoadout() {}

    public static void install(Provider replacement) { provider = Objects.requireNonNull(replacement); }
    public static void reset() { provider = DISABLED; }
    public static Snapshot snapshot(ServerPlayer player) {
        var snapshot = provider.snapshot(player);
        return snapshot == null ? EMPTY : snapshot;
    }
    public static boolean useEquipment(ServerPlayer player, int slot) {
        if (!ready(player) || slot < 0 || slot >= 6) return false;
        var state = snapshot(player);
        var item = state.equipment().get(slot);
        if (!state.equipmentAvailable() || !item.enabled()) {
            ArenaServer.tip(player, "装备栏尚未接入装备系统");
            return false;
        }
        return item.cooldownTicks() == 0 && provider.useEquipment(player, slot);
    }
    public static boolean useSummoner(ServerPlayer player, int slot) {
        return useSummoner(player, slot, player.getYRot(), player.getXRot());
    }
    public static boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch) {
        return useSummoner(player, slot, yaw, pitch, null);
    }
    static boolean useSummoner(ServerPlayer player, int slot, float yaw, float pitch, Vec3 cursor) {
        if (!ready(player) || slot < 0 || slot >= 2) return false;
        var state = snapshot(player);
        var spell = state.summoners().get(slot);
        if (!state.summonersAvailable() || !spell.enabled()) {
            ArenaServer.tip(player, "召唤师技能尚未配置");
            return false;
        }
        return spell.cooldownTicks() == 0 && provider.useSummoner(player, slot, yaw, pitch, cursor);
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
                && player.containerMenu == player.inventoryMenu && ArenaStatuses.canCast(player);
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
