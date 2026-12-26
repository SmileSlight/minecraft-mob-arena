package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Server-effective attributes; catalog base values are not presented as current combat stats. */
public final class ClientStats {
    public record Slot(String id, String name, boolean enabled, int cooldownTicks, int totalCooldownTicks) {}
    /** Private match data is separate from the six active slots in a combat stats packet. */
    record Gear(boolean bootSlot, String boots, String laneTask, JsonObject info) {
        private static final Gear EMPTY = new Gear(false, "", "", null);
        String detail(String id) { return string(info, id); }

        private static String string(JsonObject row, String key) {
            var value = row == null ? null : row.get(key);
            return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                    ? value.getAsString() : "";
        }
    }

    static Gear gear() {
        return MatchClient.playing() ? gear(MatchClient.state()) : Gear.EMPTY;
    }

    static Gear gear(JsonObject row) {
        var unlocked = row.get("bootSlot");
        boolean bootSlot = unlocked != null && unlocked.isJsonPrimitive()
                && unlocked.getAsJsonPrimitive().isBoolean() && unlocked.getAsBoolean();
        // MatchClient replaces its snapshot wholesale, so read this table without copying it every frame.
        var info = row.get("gearInfo");
        return new Gear(bootSlot, bootSlot ? Gear.string(row, "boots") : "", Gear.string(row, "laneTask"),
                info != null && info.isJsonObject() ? info.getAsJsonObject() : null);
    }

    public record SkillState(int charges, int maxCharges, long nextChargeAt, int recasts, long recastUntil, int swapEntity) {
        public SkillState(int charges, int maxCharges, long nextChargeAt, int recasts, long recastUntil) {
            this(charges, maxCharges, nextChargeAt, recasts, recastUntil, -1);
        }
        int rechargeTicks(long matchTime) {
            if (charges >= maxCharges || nextChargeAt <= 0) return 0;
            return (int)Math.clamp(nextChargeAt - Math.max(0, matchTime), 0L, Integer.MAX_VALUE);
        }
        int recastTicks(long matchTime) {
            if (recasts <= 0 || recastUntil <= 0) return 0;
            return (int)Math.clamp(recastUntil - Math.max(0, matchTime), 0L, Integer.MAX_VALUE);
        }
    }
    public record CastProgress(String kind, String skill, int serial, long startedTick, long endTick,
                               long serverTick, long receivedGameTime) {}
    public record Snapshot(boolean active, String hero, String name, int level, int maxLevel,
                           long xp, long xpNeeded, int skillPoints, double hp, double maxHp, double shield,
                           double resource, double maxResource, String resourceType,
                           double healthRegenPer5, double resourceRegenPer5, Map<String, Double> stats,
                           Map<String, SkillState> skillStates,
                           List<Slot> equipment, List<Slot> summoners, double gold,
                           boolean goldAvailable, boolean equipmentAvailable, boolean summonersAvailable,
                           List<HeroResourceBars.Entry> heroResources, CastProgress castProgress, boolean trainingFreeResource) {
        public double stat(String id) { return stats.getOrDefault(id, 0.0); }
        public SkillState skillState(String id) { return skillStates.get(id); }
        public boolean synced() { return !stats.isEmpty(); }
    }

    private static Snapshot snapshot;
    private static net.minecraft.client.player.LocalPlayer progressOwner;
    private static net.minecraft.client.multiplayer.ClientLevel progressWorld;
    private static boolean initialized;

    private ClientStats() {}

    static void init() {
        if (initialized) return;
        initialized = true;
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, level) -> reset());
    }

    public static void reset() {
        snapshot = null; progressOwner = null; progressWorld = null;
        SkillBadges.resetClocks(); HeroResourceBars.resetHudBounds();
    }

    public static void accept(String json) {
        try {
            var parsed = JsonParser.parseString(json);
            if (!parsed.isJsonObject()) return;
            var row = parsed.getAsJsonObject();
            if (!flag(row, "active")) {
                reset();
                return;
            }
            snapshot = decode(row);
            var client = net.minecraft.client.Minecraft.getInstance();
            progressOwner = client.player;
            progressWorld = client.level;
        } catch (RuntimeException ignored) {
            // Keep the last complete snapshot when an optional provider sends malformed data.
        }
    }

    /** Decoding a selected hero must never replace our HUD or progress owner. */
    static Snapshot decode(JsonObject row) {
        var stats = new LinkedHashMap<String, Double>();
        for (var entry : ClientRoster.object(row, "stats").entrySet()) {
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isNumber()) continue;
            double value = entry.getValue().getAsDouble();
            if (Double.isFinite(value)) stats.put(entry.getKey(), value);
        }
        return new Snapshot(true, text(row, "hero", ""), text(row, "name", ""),
                integer(row, "level", 0), integer(row, "maxLevel", 18),
                (long)number(row, "xp", 0), (long)number(row, "xpNeeded", 0), integer(row, "skillPoints", 0),
                number(row, "hp", 0), number(row, "maxHp", 0), number(row, "shield", 0),
                number(row, "resource", 0), number(row, "maxResource", 0), text(row, "resourceType", "none"),
                number(row, "healthRegenPer5", 0), number(row, "resourceRegenPer5", 0),
                Map.copyOf(stats), skillStates(row), slots(row, "equipment", 6), slots(row, "summoners", 2),
                number(row, "gold", 0), flag(row, "goldAvailable"), flag(row, "equipmentAvailable"), flag(row, "summonersAvailable"),
                HeroResourceBars.parse(row), progress(row), flag(row, "trainingFreeResource"));
    }

    public static Snapshot current() {
        Wire.State state = SkeletonClient.state();
        String hero = SkeletonClient.hero();
        if (snapshot != null && state != null && state.active() && snapshot.hero().equals(hero)) return snapshot;
        if (state == null) return null;
        var meta = SkeletonClient.heroState();
        return new Snapshot(state.active(), hero, ClientRoster.name(hero), state.level(),
                (int)ClientRoster.number(ClientRoster.object(ClientRoster.hero(hero), "progression"), "maxLevel", 18),
                state.xp(), state.xpNeeded(), state.points(), state.hp(), state.maxHp(), state.shield(),
                state.energy(), state.maxEnergy(), meta == null ? "none" : meta.resourceType(),
                0, 0, Map.of(), Map.of(), List.of(), List.of(), 0, false, false, false, List.of(), null, false);
    }

    private static CastProgress progress(JsonObject row) {
        var value = ClientRoster.object(row, "castProgress");
        String kind = text(value, "kind", ""), skill = text(value, "skill", "");
        if (!java.util.Set.of("charge", "channel", "windup", "recast").contains(kind) || skill.isEmpty()) return null;
        for (String key : java.util.List.of("serial", "startedTick", "endTick", "serverTick"))
            if (!value.has(key) || !value.get(key).isJsonPrimitive() || !value.getAsJsonPrimitive(key).isNumber()) return null;
        int serial = value.get("serial").getAsInt();
        long start = value.get("startedTick").getAsLong(), end = value.get("endTick").getAsLong(), now = value.get("serverTick").getAsLong();
        var client = net.minecraft.client.Minecraft.getInstance();
        if (serial <= 0 || end <= start || end - start > 72000L * dev.mobarena.fullmod.engine.EngineClock.scale(client.level) || now < start || client.level == null
                || ClientRoster.skill(text(row, "hero", ""), skill).isEmpty()) return null;
        if (!kind.equals("charge") && now >= end) return null;
        return new CastProgress(kind, skill, serial, start, end, now, MatchClient.gameTime(client.level.getGameTime()));
    }

    /** Only the current actual player/world and a recent owner-private server lease can produce a bar. */
    static CastProgress currentProgress() {
        var client = net.minecraft.client.Minecraft.getInstance();
        Snapshot value = current();
        if (value == null || !value.synced() || client.player != progressOwner || client.level != progressWorld
                || client.player == null || !client.player.isAlive() || client.player.isSpectator()) return null;
        CastProgress progress = value.castProgress();
        if (progress == null) return null;
        if (progress.kind().equals("charge")) {
            int slot = (int)ClientRoster.number(ClientRoster.skill(value.hero(), progress.skill()), "slot", 0) + 1;
            if (SkillBadges.remainingTicks(SkeletonClient.state(), slot) > 0) return null;
        }
        long elapsed = MatchClient.gameTime(client.level.getGameTime()) - progress.receivedGameTime();
        long staleLimit = ("recast".equals(progress.kind()) || "channel".equals(progress.kind()))
                ? Math.max(dev.mobarena.fullmod.engine.EngineClock.legacyTicksToEngine(40, client.level),
                progress.endTick() - progress.startedTick() + 10)
                : dev.mobarena.fullmod.engine.EngineClock.legacyTicksToEngine(40, client.level);
        if (elapsed < 0 || elapsed > staleLimit || !progress.kind().equals("charge") && progress.serverTick() + elapsed >= progress.endTick()) return null;
        return progress;
    }

    private static Map<String, SkillState> skillStates(JsonObject row) {
        Map<String, SkillState> result = new LinkedHashMap<>();
        for (var entry : ClientRoster.object(row, "skillStates").entrySet()) {
            if (!entry.getValue().isJsonObject()) continue;
            var skill = entry.getValue().getAsJsonObject();
            int maximum = Math.max(0, integer(skill, "maxCharges", 0));
            int charges = Math.clamp(integer(skill, "charges", 0), 0, maximum);
            long next = charges < maximum ? deadline(skill, "nextChargeAt") : 0;
            long until = deadline(skill, "recastUntil");
            int recasts = until > 0 ? Math.max(0, integer(skill, "recasts", 0)) : 0;
            if (maximum > 0 || recasts > 0)
                result.put(entry.getKey(), new SkillState(charges, maximum, next, recasts, until,
                        recasts > 0 ? integer(skill, "swapEntity", -1) : -1));
        }
        return Map.copyOf(result);
    }

    private static long deadline(JsonObject row, String key) {
        var value = row.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                ? Math.max(0, value.getAsLong()) : 0;
    }

    private static List<Slot> slots(JsonObject row, String key, int limit) {
        List<Slot> result = new ArrayList<>();
        if (!row.has(key) || !row.get(key).isJsonArray()) return List.of();
        for (var raw : row.getAsJsonArray(key)) {
            if (result.size() >= limit) break;
            if (!raw.isJsonObject()) continue;
            var item = raw.getAsJsonObject();
            result.add(new Slot(text(item, "id", ""), text(item, "name", ""), flag(item, "enabled"),
                    Math.max(0, integer(item, "cooldownTicks", 0)), Math.max(0, integer(item, "totalCooldownTicks", 0))));
        }
        return List.copyOf(result);
    }

    private static String text(JsonObject row, String key, String fallback) { return ClientRoster.string(row, key, fallback); }
    private static boolean flag(JsonObject row, String key) { return ClientRoster.flag(row, key); }
    private static double number(JsonObject row, String key, double fallback) {
        double value = ClientRoster.number(row, key, fallback);
        return Double.isFinite(value) ? value : fallback;
    }
    private static int integer(JsonObject row, String key, int fallback) {
        return (int)Math.clamp(number(row, key, fallback), Integer.MIN_VALUE, Integer.MAX_VALUE);
    }
}
