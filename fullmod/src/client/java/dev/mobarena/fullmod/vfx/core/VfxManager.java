package dev.mobarena.fullmod.vfx.core;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.vfx.render.VfxRenderer;
import dev.mobarena.fullmod.vfx.render.VfxShaders;
import dev.mobarena.fullmod.vfx.render.VfxTextures;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client-side singleton managing all active 3D stylized {@link VfxInstance}s and frame-scoped
 * stylized textured quad batches. Hooks into MC 1.21.11 {@link WorldRenderEvents#END_EXTRACTION}
 * and {@link WorldRenderEvents#END_MAIN}.
 */
public final class VfxManager {
    private static final int MAX_INSTANCES = 512;
    private static final double MAX_RENDER_DIST_SQ = 112.0 * 112.0;
    private static final RenderStateDataKey<VfxRenderer.RenderSnapshot> SNAPSHOT_KEY = RenderStateDataKey.create();
    private static final VfxManager INSTANCE = new VfxManager();

    private final List<VfxRenderer.LayerSnapshot> submitted = new ArrayList<>();
    private final List<VfxInstance> active = new ArrayList<>(64);
    private final List<VfxRenderer.StylizedQuad> externalQuads = new ArrayList<>(128);
    private long lastTickNanos = -1L;
    private float elapsedSeconds = 0.0F;
    private boolean registered = false;

    private VfxManager() {}

    public static VfxManager getInstance() {
        return INSTANCE;
    }

    public static void init() {
        INSTANCE.registerHooks();
    }

    private void registerHooks() {
        if (registered) return;
        registered = true;
        VfxShaders.init();
        WorldRenderEvents.END_EXTRACTION.register(this::extract);
        WorldRenderEvents.END_MAIN.register(this::render);
        InvalidateRenderStateCallback.EVENT.register(() -> {
            dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.invalidate();
            dev.mobarena.fullmod.vfx.presets.RosterVfx.invalidate();
            VfxRenderer.clear();
            VfxTextures.invalidate();
        });
    }

    public VfxInstance spawn(VfxInstance instance) {
        if (instance == null) return null;
        if (active.size() >= MAX_INSTANCES) {
            active.removeFirst();
        }
        active.add(instance);
        return instance;
    }

    /** Submits a stylized textured quad during {@code END_EXTRACTION} to be drawn in {@code END_MAIN} via {@code vfx_stylized}. */
    public void submitExternalQuad(VfxRenderer.StylizedQuad quad) {
        if (quad != null && externalQuads.size() < 2048) {
            externalQuads.add(quad);
        }
    }

    /** Frame-local geometry with an authoritative external clock, e.g. a refreshed arena. */
    public void submitFrame(VfxRenderer.LayerSnapshot layer) {
        // Admit whole effects once the renderer knows the camera and the cost of all layers.
        submitted.add(layer);
    }

    public List<VfxInstance> activeInstances() { return List.copyOf(active); }

    public void clearExternalQuads() {
        externalQuads.clear();
    }

    public void cancelByOwner(int actorId) {
        for (VfxInstance inst : active) {
            if (inst.ownerActorId() == actorId) inst.cancel();
        }
        active.removeIf(i -> !i.isAlive());
    }

    public void tick() {
        if (MatchClient.paused()) {
            lastTickNanos = System.nanoTime();
            return;
        }
        long now = System.nanoTime();
        float dt = lastTickNanos < 0 ? 0.05F : (float) Math.clamp((now - lastTickNanos) * 1.0e-9, 0.0, 0.10);
        lastTickNanos = now;
        tick(dt);
    }

    public void tick(float deltaSeconds) {
        elapsedSeconds = (elapsedSeconds + Math.max(0.0F, deltaSeconds)) % 4096.0F;
        Iterator<VfxInstance> it = active.iterator();
        while (it.hasNext()) {
            VfxInstance inst = it.next();
            inst.tick(deltaSeconds);
            if (!inst.isAlive()) {
                it.remove();
            }
        }
    }

    public void extract(WorldExtractionContext context) {
        Vec3 eye = context.camera().position();
        Quaternionf camRot = new Quaternionf(context.camera().rotation());
        List<VfxRenderer.LayerSnapshot> layerSnapshots = new ArrayList<>(submitted);
        submitted.clear();
        // Sub-tick visual smoothness using partial tick advance without mutating tick state
        float partialSec = MatchClient.paused() ? 0 : (float) dev.mobarena.fullmod.engine.EngineClock.ticksToSeconds(
                context.tickCounter().getGameTimeDeltaPartialTick(false), net.minecraft.client.Minecraft.getInstance().level);
        int instance = 0;
        for (VfxInstance inst : active) {
            if (!inst.isAlive()) continue;
            inst.refreshAnchor();
            if (!inst.isAlive()) continue;
            if (inst.origin().distanceToSqr(eye) > MAX_RENDER_DIST_SQ) continue;
            float age = inst.ageSeconds() + partialSec;
            instance++;
            for (VfxLayer layer : inst.layers()) {
                if (layer.activeAt(age)) {
                    layerSnapshots.add(new VfxRenderer.LayerSnapshot(
                            layer,
                            inst.origin(),
                            inst.yawRad(),
                            inst.pitchRad(),
                            age - layer.startDelay(),
                            layer.normalizedAge(age),
                            instance
                    ));
                }
            }
        }
        List<VfxRenderer.StylizedQuad> quadsCopy = externalQuads.isEmpty() ? List.of() : List.copyOf(externalQuads);
        externalQuads.clear();
        if (layerSnapshots.isEmpty() && quadsCopy.isEmpty()) {
            context.worldState().setData(SNAPSHOT_KEY, null);
        } else {
            context.worldState().setData(SNAPSHOT_KEY, new VfxRenderer.RenderSnapshot(
                    eye, camRot, (elapsedSeconds + partialSec) % 4096.0F, layerSnapshots, quadsCopy));
        }
    }

    public void render(WorldRenderContext context) {
        VfxRenderer.RenderSnapshot snapshot = context.worldState().getData(SNAPSHOT_KEY);
        if (snapshot != null) {
            VfxRenderer.render(snapshot, context);
        }
    }

    public int activeCount() { return active.size(); }
    public float elapsedSeconds() { return elapsedSeconds; }

    public void clear() {
        active.clear();
        submitted.clear();
        externalQuads.clear();
        lastTickNanos = -1L;
    }

    public void close() {
        clear();
        VfxRenderer.close();
    }
}
