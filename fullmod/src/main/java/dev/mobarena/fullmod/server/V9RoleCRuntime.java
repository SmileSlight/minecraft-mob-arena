package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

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

    /**
     * onOwnWeb must come from this ArenaSkills instance's live sac/mine regions,
     * including delay, terrain layer, real moving center and until time. It must
     * not be inferred from decorative scene nodes or somebody else's web.
     */
    public void tick(long now, boolean onOwnWeb) {
        if (lastTick == now) return;
        lastTick = now;
        if (!valid()) return;
        int remaining = (int) ArenaStatuses.remainingTicks(owner, STRIDE);
        if (onOwnWeb && remaining > 0) {
            // Match the real W expiry so clients receive a continuous status; leaving the web ends it immediately.
            if (ArenaStatuses.remainingTicks(owner, WEB_STRIDE) != remaining)
                ArenaStatuses.applyEngineTicks(owner, owner, WEB_STRIDE, .50, remaining, 1, "v9_web_stride", 1, false, now);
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
