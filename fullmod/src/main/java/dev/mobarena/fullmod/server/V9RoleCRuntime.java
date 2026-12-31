package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-skill-scope cave-spider stride. The caller supplies authoritative web contact. */
public final class V9RoleCRuntime implements AutoCloseable {
    static final String FANG = "cave_spider_fang";
    static final int ROOT_TICKS = 11;
    public static final String STRIDE = "cave_spider_stride_v9";
    public static final String WEB_STRIDE = "cave_spider_web_stride_v9";
    private final ServerPlayer owner;
    private final ServerLevel world;
    private final ArenaSkills skills;
    private final ArenaCatalog.Snapshot generation;
    private boolean closed;
    private long lastTick = Long.MIN_VALUE;
    final BiteReward biteReward = new BiteReward();

    /** Two bites share one energy payment and one opportunity to shorten its cooldown. */
    static final class BiteReward {
        private boolean available;
        void begin(boolean recast) {
            if (!recast) available = true;
        }
        boolean claim() {
            if (!available) return false;
            available = false;
            return true;
        }
        static long reduction(long remaining) {
            return Math.max(0, remaining - EngineClock.secondsToTicks(.65));
        }
    }

    public V9RoleCRuntime(ServerPlayer owner, ArenaSkills skills) {
        this.owner = owner;
        this.world = owner.level();
        this.skills = skills;
        this.generation = ArenaCatalog.snapshot();
    }

    private boolean valid() {
        var combat = ArenaServer.combat(owner);
        return !closed && owner.isAlive() && !owner.isRemoved() && !owner.hasDisconnected()
                && owner.level() == world && ArenaCatalog.snapshot() == generation
                && combat != null && combat.skills() == skills && combat.heroId.equals("cave_spider");
    }

    static double biteDistance(ServerPlayer owner, Vec3 heading, double distance) {
        Vec3 origin = owner.position();
        double range = distance + 1.5;
        var box = ArenaGeometry.searchBox(owner, origin, origin, range);
        for (LivingEntity enemy : owner.level().getEntitiesOfClass(LivingEntity.class, box,
                target -> ArenaGeometry.centerInRange(owner, target, range, false) && ServerAutoTarget.visible(owner, target))) {
            distance = CaveSpiderBite.limit(origin, heading, distance, enemy.position(), ArenaRadii.hit(enemy));
            if (distance == 0) break;
        }
        return distance;
    }

    static double poisonPower(JsonObject passive, int rank, double abilityPower) {
        for (var entry : arr(passive, "effects")) {
            JsonObject effect = entry.getAsJsonObject();
            if (str(effect, "key", "").equals("poison"))
                return num(effect, "amount", 0) + num(effect, "perRank", 0) * Math.max(0, rank - 1)
                        + num(effect, "apRatio", 0) * abilityPower;
        }
        return 0;
    }

    /** Only called for the first confirmed weapon hit, independent of the normal poison passive. */
    void fangHit(LivingEntity target, JsonObject passive, int rank, boolean onOwnWeb, long now) {
        if (!valid()) return;
        double power = poisonPower(passive, rank, ArenaServer.stat(owner, "ability_power"));
        boolean poisoned = ArenaStatuses.apply(owner, target, "poison", power, 80, 1, "", 1, false, now);
        boolean snared = onOwnWeb && ArenaStatuses.apply(owner, target, "root", 0, ROOT_TICKS, 1, "", 1, false, now);
        if (poisoned || snared)
            ArenaServer.cue(owner, "burrow", Wire.CUE_IMPACT, ArenaServer.nextCueSerial(), target.position(),
                    target.position().subtract(owner.position()), EngineClock.legacyTicksToEngine(snared ? ROOT_TICKS : 8),
                    Wire.CUE_TERMINAL | (snared ? Wire.CUE_EMPOWERED : 0));
    }

    /** Only a live, deployed sac or advancing web cast by this spider on this floor counts. */
    public void tick(long now, boolean onOwnWeb) {
        if (lastTick == now) return;
        lastTick = now;
        if (!valid()) return;
        int remaining = (int) ArenaStatuses.remainingTicks(owner, STRIDE);
        if (onOwnWeb && remaining > 0) {
            // Match the real W expiry so clients receive a continuous status; leaving the web ends it immediately.
            if (ArenaStatuses.remainingTicks(owner, WEB_STRIDE) != remaining)
                ArenaStatuses.applyEngineTicks(owner, owner, WEB_STRIDE, 0, remaining, 1, "v9_web_stride", 1, false, now);
        } else ArenaStatuses.remove(owner, WEB_STRIDE);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        // Only cave-spider instances may remove these exact, hero-owned keys.
        if (ArenaServer.heroId(owner).equals("cave_spider")) {
            ArenaStatuses.remove(owner, STRIDE);
            ArenaStatuses.remove(owner, FANG);
            ArenaStatuses.remove(owner, WEB_STRIDE);
        }
    }
}
