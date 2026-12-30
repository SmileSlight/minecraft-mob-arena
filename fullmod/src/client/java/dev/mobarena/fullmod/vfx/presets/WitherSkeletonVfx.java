package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.core.VfxRecipe;
import dev.mobarena.fullmod.vfx.core.VfxRecipe.Bindings;
import dev.mobarena.fullmod.vfx.render.VfxRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** Event routing only. All surface, texture, palette and animation choices live in the recipe. */
public final class WitherSkeletonVfx {
    private static final Identifier FILE = Identifier.fromNamespaceAndPath("mobarena", "vfx/wither_skeleton.json");
    private static final LinkedHashSet<String> SEEN = new LinkedHashSet<>();
    private static final Map<Integer,VfxInstance> PARRY = new HashMap<>();
    private record Trail(int serial, Vec3 last, double remaining) {}
    private static final Map<Integer,Trail> TRAILS = new HashMap<>();
    private record Variant(String key, Bindings params) {}
    private static final LinkedHashMap<Variant,List<VfxLayer>> CACHE = new LinkedHashMap<>();
    private static final Bindings UNIT = new Bindings(1,1,1);
    private static VfxRecipe recipe;

    private WitherSkeletonVfx() {}

    public static void invalidate() {
        recipe = null;
        CACHE.clear();
    }

    private static VfxRecipe recipe() {
        if (recipe != null) return recipe;
        Minecraft client = Minecraft.getInstance();
        if (client != null && client.getResourceManager() != null) {
            try {
                var resource = client.getResourceManager().getResource(FILE);
                if (resource.isPresent()) return recipe = VfxRecipe.load(resource.get().open());
            } catch (IOException | RuntimeException invalid) {
                org.slf4j.LoggerFactory.getLogger(WitherSkeletonVfx.class)
                        .warn("Invalid resource pack recipe {}, using bundled defaults", FILE, invalid);
            }
        }
        try {
            var stream = WitherSkeletonVfx.class.getResourceAsStream("/assets/mobarena/" + FILE.getPath());
            if (stream == null) throw new IllegalStateException("Missing " + FILE);
            return recipe = VfxRecipe.load(stream);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + FILE, e);
        }
    }

    public static float seconds(String id) { return recipe().seconds(id); }

    private static List<VfxLayer> layers(String key, Bindings args) {
        var variant = new Variant(key, args);
        var cached = CACHE.get(variant);
        if (cached != null) return cached;
        var layers = recipe().layers(key, args);
        if (CACHE.size() >= 96) CACHE.pollFirstEntry();
        CACHE.put(variant, layers);
        return layers;
    }

    private static VfxInstance spawn(String key, int owner, Vec3 origin, float yaw, Bindings args) {
        return VfxManager.getInstance().spawn(new VfxInstance("wither_skeleton/" + key, origin, yaw, 0,
                layers(key, args)).withOwner(owner));
    }

    public static void clear() {
        SEEN.clear();
        PARRY.values().forEach(VfxInstance::cancel);
        PARRY.clear();
        TRAILS.clear();
        WitherSoot.clear();
    }

    public static void endActor(int id) {
        endParryArc(id);
        TRAILS.remove(id);
        WitherSoot.endActor(id);
    }

    // A field can be reported by both the region renderer and its retirement path.
    private static boolean first(String phase, int owner, int serial) {
        if (!SEEN.add(phase + ":" + owner + ":" + serial)) return false;
        if (SEEN.size() > 256) SEEN.removeFirst();
        return true;
    }

    public static void onCue(Wire.Cue cue, String skillId, JsonObject skill) {
        int actor = cue.actor();
        Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
        if (cue.phase() == Wire.CUE_IMPACT && cue.skill() == -1) {
            spawnCompactBasicSpark(actor, at, cue.serial());
        }
        if (cue.skill() < 0) return;
        if (cue.phase() == Wire.CUE_CAST && "sidestep".equals(skillId)) {
            float yaw = VfxInstance.yawFromDirection(new Vec3(cue.dx(),cue.dy(),cue.dz()));
            startParryArc(actor, at, yaw, seconds("guard"));
        } else if (cue.phase() == Wire.CUE_FIELD_START && "scabbard".equals(skillId)) {
            // The cast position is the destination, never the origin of a detached trail.
            var entity = visible(actor);
            if (entity == null) return;
            double reach = ClientRoster.number(ClientRoster.object(skill, "travel"), "distance", 0);
            if (reach > 0) TRAILS.put(actor, new Trail(cue.serial(),
                    ClientArenaGeometry.groundAnchor(entity, entity.position()), reach));
        }
    }

    /** The release packet carries the exact swept line, including the attacking actor's gameplay radius. */
    public static void release(String kind, int actor, Vec3 at, Vec3 data) {
        switch (kind) {
            // Basic attack blade arc is rendered at 60+ FPS directly from WEAPON_BASE -> WEAPON_TIP by DynamicWeaponTrail!
            case "visual:v23_wither_swing" -> { }
            case "visual:v23_wither_riposte" -> spawnRiposteLance(actor, at, data, (float) data.horizontalDistance());
            case "visual:v23_wither_riposte_hit" -> spawnRiposteCrossSpark(actor, at);
        }
    }

    private static void spawnCompactBasicSpark(int actor, Vec3 at, int serial) {
        if (first("hit", actor, serial)) {
            String key = recipe().hasEffect("basicHitCompact") ? "basicHitCompact" : "basicHit";
            spawn(key, actor, at, (float) (serial * 2.4 % Math.TAU), UNIT);
        }
    }

    public static void spawnBasicSlashSpark(int actor, Vec3 at, int serial, boolean critical) {
        if (first("hit", actor, serial)) spawn("basicHit", actor, at, (float)(serial * 2.4 % Math.TAU), UNIT);
    }

    static VfxLayer sootWisp(float seconds, int index) {
        return layers("soot", new Bindings(1,1,seconds)).getFirst();
    }

    public static void spawnCleaveCrescent(int actor, int serial, Vec3 at, float yaw, float radius) {
        if (first("edge", actor, serial)) spawn("edge", actor, at, yaw, new Bindings(radius,1,1));
    }

    private static LivingEntity visible(int actor) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null || !(client.level.getEntity(actor) instanceof LivingEntity living)
                || !living.isAlive() || !CombatVisibility.entity(client, living)) return null;
        return living;
    }

    public static void startParryArc(int actor, Vec3 at, float yaw, float duration) {
        var prior = PARRY.get(actor);
        if (prior != null && prior.isAlive()) return;
        PARRY.values().removeIf(v -> !v.isAlive());
        float time = Math.min(duration, seconds("guard"));
        VfxInstance arc = spawn("guard", actor, at, yaw, new Bindings(1,1,time));
        PARRY.put(actor, arc);
        arc.withDynamicAnchor(() -> {
            var e = visible(actor);
            if (e == null) {
                arc.cancel();
                return null;
            }
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            return new VfxInstance.AnchorPose(e.getPosition(partial), VfxInstance.yawFromDirection(e.getLookAngle()), 0);
        });
    }

    public static void endParryArc(int actor) {
        var arc = PARRY.remove(actor);
        if (arc != null) arc.cancel();
    }

    public static void spawnRiposteLance(int actor, Vec3 start, Vec3 dir, float length) {
        endParryArc(actor);
        if (length > 0) spawn("riposte", actor, start, VfxInstance.yawFromDirection(dir),
                new Bindings((float) SkillShapeGeometry.WITHER_RIPOSTE_RADIUS, length, 1));
    }

    public static void spawnRiposteCrossSpark(int actor, Vec3 hitPos) {
        spawn("riposteHit", actor, hitPos, 0, UNIT);
    }

    /** Join consecutive visible, ground-projected dash samples. No strip is projected past a wall. */
    public static void trail(int actor, int serial, Vec3 next, boolean landing) {
        Trail trail = TRAILS.get(actor);
        if (trail == null || trail.serial != serial) return;
        if (landing || next == null) TRAILS.remove(actor);
        if (next == null) return;
        Vec3 delta = next.subtract(trail.last);
        double distance = delta.horizontalDistance();
        if (distance < (landing ? .001 : .18)) return;
        double step = Math.min(distance, trail.remaining);
        if (step <= 0 || Math.abs(delta.y) > 1.6) return;
        Vec3 end = trail.last.add(delta.scale(step / distance));
        Vec3 segment = end.subtract(trail.last);
        if (!landing) TRAILS.put(actor, new Trail(serial, end, trail.remaining - step));
        var binding = new Bindings(1, (float)segment.length(), 1);
        VfxManager.getInstance().spawn(new VfxInstance("wither_skeleton/trail", trail.last,
                VfxInstance.yawFromDirection(segment), VfxInstance.pitchFromDirection(segment),
                recipe().layers("trail", binding)).withOwner(actor));
    }

    public static void spawnDashLandingRing(int actor, int serial, Vec3 at, float radius) {
        if (!first("landing", actor, serial)) return;
        trail(actor, serial, at, true);
        spawn("landing", actor, at, (float)(serial * 1.7 % Math.TAU), new Bindings(radius,1,1));
    }

    public static void spawnSentenceImpact(int actor, int serial, Vec3 at, float yaw, float radius) {
        if (first("sentence", actor, serial)) spawn("sentence", actor, at, yaw, new Bindings(radius,1,1));
    }

    /** Sample the two halves of the curve against the server lease. Reannouncements never restart UVs. */
    public static void duelFrame(Vec3 floor, float radius, float ageSeconds, float collapse) {
        if (collapse >= 1 || radius <= 0) return;
        float t = collapse > 0 ? .5f + .5f * collapse : .5f * Math.clamp(ageSeconds / seconds("duelRise"), 0f, 1f);
        for (var layer : layers("duel", new Bindings(radius,1,1))) {
            VfxManager.getInstance().submitFrame(new VfxRenderer.LayerSnapshot(layer, floor, 0, 0, ageSeconds, t));
        }
    }
}
