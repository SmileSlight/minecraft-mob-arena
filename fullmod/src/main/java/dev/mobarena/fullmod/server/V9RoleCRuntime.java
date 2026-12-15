package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Per-skill-scope cave-spider stride. The caller supplies authoritative web contact. */
public final class V9RoleCRuntime implements AutoCloseable {
    public static final String STRIDE = "cave_spider_stride_v9";
    public static final String WEB_STRIDE = "cave_spider_web_stride_v9";
    private final ServerPlayer owner;
    private final ServerLevel world;
    private final ArenaSkills skills;
    private final ArenaCatalog.Snapshot generation;
    private boolean closed;
    private long lastTick = Long.MIN_VALUE;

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

    /** Only a live, deployed friendly sac or advancing web on this floor counts. */
    public void tick(long now, boolean onFriendlyWeb) {
        if (lastTick == now) return;
        lastTick = now;
        if (!valid()) return;
        int remaining = (int) ArenaStatuses.remainingTicks(owner, STRIDE);
        if (onFriendlyWeb && remaining > 0) {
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
            ArenaStatuses.remove(owner, WEB_STRIDE);
        }
    }
}
