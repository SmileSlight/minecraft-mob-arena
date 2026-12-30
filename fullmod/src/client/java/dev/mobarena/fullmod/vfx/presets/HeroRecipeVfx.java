package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.vfx.core.VfxInstance;
import dev.mobarena.fullmod.vfx.core.VfxLayer;
import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.core.VfxRamp;
import dev.mobarena.fullmod.vfx.core.VfxRecipe;
import dev.mobarena.fullmod.vfx.core.VfxRecipe.Bindings;
import dev.mobarena.fullmod.vfx.core.VfxRecipe.CastSpec;
import dev.mobarena.fullmod.vfx.render.VfxRenderer.LayerSnapshot;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Universal layer-by-layer handcrafted {@link VfxRecipe} runtime for heroes migrated to
 * bespoke multi-ramp, multi-layer JSON configurations under {@code assets/mobarena/vfx/recipes/<hero>.json}.
 * Supports zero-restart hot-reloading (F3+T / F3+A), live server combat bindings ($radius, $length, $angle, $hole, $tile),
 * continuous real-time spin, lingering projectile wakes, per-skill impact flashes, and direct targeted casts.
 */
public final class HeroRecipeVfx {
    public static final Set<String> AUTHORED_HEROES = Set.of(
            "witch",
            "iron_golem",
            "guardian",
            "stray",
            "zombified_piglin",
            "enderman"
    );

    private record VariantKey(String hero, String effect, Bindings bindings) {}
    private record WakeState(Vec3 lastPos, float lastFlown) {}

    private static final LinkedHashMap<VariantKey, List<VfxLayer>> LAYER_CACHE = new LinkedHashMap<>(256, 0.75f, true);
    private static final Map<Integer, WakeState> WAKES = new HashMap<>();
    private static volatile Map<String, VfxRecipe> recipes;
    private static volatile Map<String, RosterVfx.Route> customRoutes;

    private HeroRecipeVfx() {}

    private static String canonical(String hero) {
        return "ender_dragon_grounded".equals(hero) ? "ender_dragon" : hero;
    }

    public static boolean owns(String hero) {
        if (hero == null || hero.isEmpty() || "wither_skeleton".equals(hero)) return false;
        String id = canonical(hero);
        return ensureLoaded().containsKey(id);
    }

    public static Set<String> discoveredHeroes() {
        return ensureLoaded().keySet();
    }

    public static VfxRecipe recipe(String hero) {
        return hero == null ? null : ensureLoaded().get(canonical(hero));
    }

    public static RosterVfx.Route route(String kind) {
        if (kind == null) return null;
        ensureLoaded();
        String id = kind.startsWith("visual:") ? kind.substring(7) : kind;
        return customRoutes == null ? null : customRoutes.get(id);
    }

    public static int bodyColor(String hero) {
        VfxRecipe r = recipe(hero);
        if (r == null || r.ramps().isEmpty()) return 0;
        VfxRamp primary = r.ramps().get("primary");
        if (primary == null) primary = r.ramps().values().iterator().next();
        return primary.body();
    }

    public static void invalidate() {
        recipes = null;
        customRoutes = null;
        clear();
    }

    public static void clear() {
        LAYER_CACHE.clear();
        WAKES.clear();
    }

    public static void endActor(int actor) {
        WAKES.remove(actor);
    }

    /** Asynchronously pre-parses all 51 hero VFX recipe JSONs & compiles base surface meshes off the render thread. */
    public static void preloadAsync() {
        if (recipes != null) return;
        Thread t = new Thread(HeroRecipeVfx::ensureLoaded, "MobArena-VfxRecipe-Preload");
        t.setDaemon(true);
        t.start();
    }

    /** Pre-warms cached layer instances for a specific hero right when selected so the first Q/W/E/R press is 0ms. */
    public static void warmupHero(String hero) {
        if (hero == null || hero.isEmpty() || "wither_skeleton".equals(hero)) return;
        String id = canonical(hero);
        VfxRecipe rec = recipe(id);
        if (rec == null) return;
        Bindings std = new Bindings(1f, 1f, 0.14f);
        Bindings area = new Bindings(3.0f, 3.0f, 0.5f);
        for (String effId : rec.effectIds()) {
            cachedLayers(id, rec, effId, effId.endsWith("Hit") || effId.endsWith("_hit") ? std : area);
        }
    }

    private static Set<String> candidateHeroes(Minecraft mc) {
        Set<String> ids = new LinkedHashSet<>(AUTHORED_HEROES);
        Identifier rosterId = Identifier.fromNamespaceAndPath("mobarena", "vfx/roster.json");
        try {
            InputStream in = null;
            if (mc != null && mc.getResourceManager() != null) {
                var res = mc.getResourceManager().getResource(rosterId);
                if (res.isPresent()) in = res.get().open();
            }
            if (in == null) {
                in = HeroRecipeVfx.class.getResourceAsStream("/assets/mobarena/vfx/roster.json");
            }
            if (in != null) {
                try (InputStream s = in) {
                    JsonObject manifest = JsonParser.parseReader(new InputStreamReader(s, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (var el : manifest.getAsJsonArray("heroes")) {
                        String hero = el.getAsString();
                        if (!"wither_skeleton".equals(hero)) ids.add(hero);
                    }
                }
            }
        } catch (IOException | RuntimeException err) {
            org.slf4j.LoggerFactory.getLogger(HeroRecipeVfx.class)
                    .warn("Failed to enumerate roster heroes for dynamic VFX recipes", err);
        }
        return ids;
    }

    private static Map<String, VfxRecipe> ensureLoaded() {
        var map = recipes;
        if (map != null) return map;
        synchronized (HeroRecipeVfx.class) {
            if (recipes != null) return recipes;
            Map<String, VfxRecipe> loaded = new LinkedHashMap<>();
            Map<String, RosterVfx.Route> routes = new LinkedHashMap<>();
            Minecraft mc = null;
            try {
                mc = Minecraft.getInstance();
            } catch (Throwable ignored) {
                // Headless JUnit environment where Minecraft client singleton is not bootstrapped
            }
            for (String hero : candidateHeroes(mc)) {
                VfxRecipe rec = loadSingle(hero, mc);
                if (rec != null) {
                    loaded.put(hero, rec);
                    rec.routes().forEach((ev, spec) ->
                            routes.put(ev, new RosterVfx.Route(hero, spec.effect(), spec.mode(), spec.size())));
                }
            }
            customRoutes = Map.copyOf(routes);
            recipes = Map.copyOf(loaded);
            return recipes;
        }
    }

    private static Path findDevSourceRecipe(String rel) {
        for (String prefix : List.of(
                "../../src/client/resources/assets/mobarena/",
                "src/client/resources/assets/mobarena/"
        )) {
            Path p = Path.of(prefix + rel);
            if (Files.isRegularFile(p)) return p;
        }
        return null;
    }

    private static VfxRecipe loadSingle(String hero, Minecraft mc) {
        String rel = "vfx/recipes/" + hero + ".json";
        Path devPath = findDevSourceRecipe(rel);
        if (devPath != null) {
            try (InputStream in = Files.newInputStream(devPath)) {
                return VfxRecipe.load(in);
            } catch (IOException | RuntimeException err) {
                org.slf4j.LoggerFactory.getLogger(HeroRecipeVfx.class)
                        .warn("Invalid dev source VFX recipe {}, falling back", devPath, err);
            }
        }
        Identifier id = Identifier.fromNamespaceAndPath("mobarena", rel);
        if (mc != null && mc.getResourceManager() != null) {
            try {
                var res = mc.getResourceManager().getResource(id);
                if (res.isPresent()) {
                    try (InputStream in = res.get().open()) {
                        return VfxRecipe.load(in);
                    }
                }
            } catch (IOException | RuntimeException err) {
                org.slf4j.LoggerFactory.getLogger(HeroRecipeVfx.class)
                        .warn("Invalid resource override for {}, falling back to bundled recipe", id, err);
            }
        }
        try (InputStream in = HeroRecipeVfx.class.getResourceAsStream("/assets/mobarena/" + rel)) {
            return in == null ? null : VfxRecipe.load(in);
        } catch (IOException | RuntimeException err) {
            org.slf4j.LoggerFactory.getLogger(HeroRecipeVfx.class)
                    .error("Failed to load bundled VFX recipe {}", rel, err);
            return null;
        }
    }

    private static List<VfxLayer> cachedLayers(String hero, VfxRecipe rec, String effect, Bindings b) {
        // Quantize float bindings slightly to maximize cache hits during smooth flight/charge growth
        Bindings q = new Bindings(
                Math.round(b.radius() * 100f) / 100f,
                Math.round(b.length() * 100f) / 100f,
                Math.round(b.duration() * 100f) / 100f,
                Math.round(b.angle() * 10f) / 10f,
                Math.round(b.hole() * 100f) / 100f
        );
        VariantKey key = new VariantKey(hero, effect, q);
        synchronized (LAYER_CACHE) {
            List<VfxLayer> hit = LAYER_CACHE.get(key);
            if (hit != null) return hit;
            List<VfxLayer> built = rec.layers(effect, q);
            if (LAYER_CACHE.size() >= 384) LAYER_CACHE.pollFirstEntry();
            LAYER_CACHE.put(key, built);
            return built;
        }
    }

    private static float computePhase(VfxRecipe rec, double age, double remaining, boolean persistent) {
        if (remaining <= 0) return 1.0f;
        if (!persistent) {
            return (float) Math.clamp(age / Math.max(0.001, age + remaining), 0.0, 1.0);
        }
        float rise = rec.secondsOrDefault("rise", 0.22f);
        float collapse = rec.secondsOrDefault("collapse", 0.34f);
        if (remaining < collapse) {
            return 1.0f - 0.5f * (float) Math.clamp(remaining / collapse, 0.0, 1.0);
        }
        return 0.5f * (float) Math.clamp(age / Math.max(0.04f, rise), 0.0, 1.0);
    }

    private static void submitLayers(List<VfxLayer> layers, Vec3 at, float yaw, float pitch,
                                     double age, double remaining, float basePhase, boolean persistent) {
        float ageSec = (float) Math.max(0.0, age);
        double totalWindow = Math.max(0.05, age + remaining);
        for (VfxLayer layer : layers) {
            float layerPhase = basePhase;
            if (!persistent && (Math.abs(layer.duration() - 1.0f) > 1e-3f || layer.startDelay() > 1e-4f)) {
                // Allow multi-tempo sub-layers inside a one-shot field (e.g. 0.18s flash + 0.42s ground scar)
                if (ageSec < layer.startDelay() || ageSec > layer.endTime()) continue;
                layerPhase = layer.normalizedAge(ageSec);
            } else if (!persistent && totalWindow > 0.05) {
                layerPhase = basePhase;
            }
            VfxManager.getInstance().submitFrame(new LayerSnapshot(layer, at, yaw, pitch, ageSec, layerPhase));
        }
    }

    private static String resolveEffect(VfxRecipe rec, String requested, String suffix) {
        if (requested != null && !requested.isEmpty()) {
            if (suffix != null && rec.hasEffect(requested + suffix)) return requested + suffix;
            if (rec.hasEffect(requested)) return requested;
        }
        return null;
    }

    public static void swing(String hero, int actor, Vec3 at, Vec3 dir, float radius) {
        // Melee basic attacks use real 60 FPS skeletal bone-following trails via DynamicWeaponTrail
        // (weapon tip, thrusting trident head, active swinging fist/claw, or snapping fangs)
        // instead of pre-baked horizontal spinning slash discs!
    }

    public static void eyeBeam(String hero, int actor, Vec3 eye, Vec3 tip, float age) {
        VfxRecipe rec = recipe(hero);
        if (rec == null) return;
        String eff = rec.hasEffect("basicBeam") ? "basicBeam" : (rec.hasEffect("basic") ? "basic" : null);
        if (eff == null) return;
        Vec3 seg = tip.subtract(eye);
        double len = seg.length();
        if (len < 1e-5) return;
        Vec3 dir = seg.scale(1.0 / len);
        float yaw = VfxInstance.yawFromDirection(dir);
        float pitch = VfxInstance.pitchFromDirection(dir);
        List<VfxLayer> layers = cachedLayers(canonical(hero), rec, eff, new Bindings(0.44f, (float) len, 1f));
        submitLayers(layers, eye, yaw, pitch, age, 0.5, 0.45f, true);
    }

    public static void missile(String hero, int actor, Vec3 at, Vec3 dir, float flown, float age) {
        VfxRecipe rec = recipe(hero);
        if (rec == null) return;
        String id = canonical(hero);
        String eff = rec.hasEffect("basicMissile") ? "basicMissile" : (rec.hasEffect("basic") ? "basic" : null);
        if (eff != null) {
            // Keep ranged basic accents compact so the tangible 3D projectile item/arrow/orb remains the visual focal point!
            float tailLen = Math.clamp(Math.max(0.32f, flown * 0.42f), 0.32f, 0.92f);
            float yaw = VfxInstance.yawFromDirection(dir);
            float pitch = VfxInstance.pitchFromDirection(dir);
            List<VfxLayer> layers = cachedLayers(id, rec, eff, new Bindings(0.20f, tailLen, 1f));
            submitLayers(layers, at, yaw, pitch, age, 0.5, 0.42f, true);
        }
        if (rec.hasEffect("basicWake")) {
            WakeState prev = WAKES.get(actor);
            if (prev == null || flown < prev.lastFlown - 0.05f || prev.lastPos.distanceToSqr(at) > 25.0) {
                WAKES.put(actor, new WakeState(at, flown));
            } else {
                Vec3 delta = at.subtract(prev.lastPos);
                double dist = delta.length();
                if (dist >= 0.52) {
                    WAKES.put(actor, new WakeState(at, flown));
                    List<VfxLayer> wake = cachedLayers(id, rec, "basicWake", new Bindings(0.16f, (float) dist, 0.11f));
                    VfxManager.getInstance().spawn(new VfxInstance(id + "/wake", prev.lastPos,
                            VfxInstance.yawFromDirection(delta), VfxInstance.pitchFromDirection(delta), wake)
                            .withOwner(actor));
                }
            }
        }
    }

    private static boolean usesWeaponMuzzle(String hero) {
        return switch (hero) {
            case "piglin", "pillager", "skeleton", "stray", "bogged", "illusioner", "spider_jockey" -> true;
            default -> false;
        };
    }

    private static Vec3 blendFromWeaponMuzzle(String hero, int actor, Vec3 serverPos, float flown) {
        if (actor < 0 || flown >= 2.1f || !usesWeaponMuzzle(hero)) return serverPos;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return serverPos;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 muzzle = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                actor, dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial);
        if (muzzle == null) {
            muzzle = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                    actor, dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_HAND, partial);
        }
        if (muzzle == null || muzzle.distanceToSqr(serverPos) > 9.0) return serverPos;
        double u = Math.clamp(flown / 2.1, 0.0, 1.0);
        double smooth = u * u * (3.0 - 2.0 * u);
        return muzzle.lerp(serverPos, smooth);
    }

    public static void bolt(String hero, String skillOrEffect, int actor, Vec3 at, Vec3 dir,
                            float flown, float age, float radius) {
        VfxRecipe rec = recipe(hero);
        if (rec == null || radius <= 0) return;
        String id = canonical(hero);
        // Never fall back to a non-_bolt ground/line effect (whose offset.z == 0 would project +Z ahead of the missile head)!
        String eff = null;
        if (skillOrEffect != null && !skillOrEffect.isEmpty()) {
            if (rec.hasEffect(skillOrEffect + "_bolt")) eff = skillOrEffect + "_bolt";
            else if (skillOrEffect.endsWith("_bolt") && rec.hasEffect(skillOrEffect)) eff = skillOrEffect;
        }
        if (eff == null) eff = resolveEffect(rec, "basicMissile", null);
        if (eff == null) eff = resolveEffect(rec, "basic", null);
        if (eff == null) return;
        Vec3 visualAt = blendFromWeaponMuzzle(id, actor, at, flown);
        float tail = flown > 0.05f ? Math.clamp(flown, 0.25f, 2.85f) : 0.85f;
        float yaw = VfxInstance.yawFromDirection(dir);
        float pitch = VfxInstance.pitchFromDirection(dir);
        List<VfxLayer> layers = cachedLayers(id, rec, eff, new Bindings(radius, tail, 1f));
        submitLayers(layers, visualAt, yaw, pitch, age, 0.5, 0.42f, true);
    }

    public static void field(String hero, String skillOrEffect, int actor, CombatFootprint part,
                             double age, double remaining, boolean persistent, boolean moving) {
        VfxRecipe rec = recipe(hero);
        if (rec == null || part == null || remaining <= 0) return;
        String id = canonical(hero);
        String eff = resolveEffect(rec, skillOrEffect, "_field");
        if (eff == null) eff = resolveEffect(rec, skillOrEffect, null);
        if (eff == null) return;
        Bindings b = new Bindings(part.radius(), part.length(), (float) Math.max(0.1, age + remaining),
                part.angle(), part.innerRatio());
        List<VfxLayer> layers = cachedLayers(id, rec, eff, b);
        float yaw = VfxInstance.yawFromDirection(part.direction());
        float pitch = "line".equals(part.shape()) ? VfxInstance.pitchFromDirection(part.direction()) : 0f;
        float phase = computePhase(rec, age, remaining, persistent);
        submitLayers(layers, part.origin(), yaw, pitch, age, remaining, phase, persistent);
    }

    public static void aura(String hero, String skillOrEffect, int actor, Vec3 at, float size,
                            double age, double remaining, boolean persistent) {
        VfxRecipe rec = recipe(hero);
        if (rec == null || size <= 0 || remaining <= 0) return;
        String id = canonical(hero);
        String eff = resolveEffect(rec, skillOrEffect, "_aura");
        // Never fall back to "basic" for an aura: "basic" is a directional swing/missile, not a radial aura!
        if (eff == null && !"basic".equals(skillOrEffect)) eff = resolveEffect(rec, skillOrEffect, null);
        if (eff == null) eff = resolveEffect(rec, "passive", null);
        if (eff == null) return;
        Bindings b = new Bindings(size, size, (float) Math.max(0.1, age + remaining));
        List<VfxLayer> layers = cachedLayers(id, rec, eff, b);
        float phase = computePhase(rec, age, remaining, persistent);
        submitLayers(layers, at, 0f, 0f, age, remaining, phase, persistent);
    }

    public static void onCue(Wire.Cue cue, String hero, String skill, JsonObject definition) {
        VfxRecipe rec = recipe(hero);
        if (rec == null) return;
        String id = canonical(hero);
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null) return;
        Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
        Vec3 dir = new Vec3(cue.dx(), cue.dy(), cue.dz());
        float yaw = VfxInstance.yawFromDirection(dir);

        // 1. Impact hit confirmation: per-skill hit spark -> skillHit -> critHit / basicHit
        if (cue.phase() == Wire.CUE_IMPACT) {
            if (!CombatVisibility.region(client, at)) return;
            boolean crit = (cue.flags() & Wire.CUE_CRITICAL) != 0;
            String hitEff = null;
            if (cue.skill() >= 0 && skill != null && !skill.isEmpty()) {
                hitEff = resolveEffect(rec, skill + "_hit", null);
                if (hitEff == null) hitEff = resolveEffect(rec, "skillHit", null);
            }
            if (hitEff == null && crit) hitEff = resolveEffect(rec, "critHit", null);
            if (hitEff == null) hitEff = resolveEffect(rec, "basicHit", null);
            if (hitEff != null) {
                List<VfxLayer> layers = cachedLayers(id, rec, hitEff, new Bindings(1f, 1f, 0.14f));
                float hitYaw = yaw != 0f ? yaw : (float) ((cue.serial() * 2.17) % Math.TAU);
                VfxManager.getInstance().spawn(new VfxInstance(id + "/hit", at, hitYaw, 0f, layers)
                        .withOwner(cue.actor()));
            }
            return;
        }

        if (cue.skill() < 0 || skill == null || skill.isEmpty()) return;
        if (RosterVfx.dedicatedGuard(id, skill)) return;

        LivingEntity entity = client.level.getEntity(cue.actor()) instanceof LivingEntity le ? le : null;

        // 2. Windup anticipation anchored to bone locator
        if (cue.phase() == Wire.CUE_WINDUP) {
            if (entity == null || !CombatVisibility.entity(client, entity)) return;
            String windEff = resolveEffect(rec, skill + "_windup", null);
            if (windEff == null) windEff = resolveEffect(rec, "windup", null);
            if (windEff == null) return;
            float dur = (float) Math.clamp(EngineClock.ticksToSeconds(cue.duration(), client.level), 0.12, 1.6);
            Vec3 socket = HeroVfxBridge.resolveLocator(cue.actor(), id, skill, entity.getBoundingBox().getCenter());
            List<VfxLayer> layers = cachedLayers(id, rec, windEff, new Bindings(0.95f, 0.95f, dur));
            VfxInstance inst = new VfxInstance(id + "/prime/" + cue.serial(), socket, yaw, 0f, layers)
                    .withOwner(cue.actor());
            inst.withDynamicAnchor(() -> {
                if (!entity.isAlive() || !CombatVisibility.entity(client, entity)) {
                    inst.cancel();
                    return null;
                }
                return new VfxInstance.AnchorPose(
                        HeroVfxBridge.resolveLocator(cue.actor(), id, skill, entity.getBoundingBox().getCenter()),
                        yaw, 0f);
            });
            VfxManager.getInstance().spawn(inst);
            return;
        }

        // 3. Terminal artillery shell explosion (Pillager R curtain_salvo)
        if (cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) != 0) {
            if ("pillager".equals(id) && "curtain_salvo".equals(skill) && CombatVisibility.region(client, at)) {
                boolean finale = (cue.flags() & Wire.CUE_CRITICAL) != 0 || (cue.flags() & Wire.CUE_EMPOWERED) != 0;
                float blastR = (float) dev.mobarena.fullmod.client.ClientRoster.number(
                        dev.mobarena.fullmod.client.ClientRoster.object(definition, "salvo"),
                        finale ? "finaleRadius" : "radius", finale ? 2.25 : 1.5);
                String blastEff = resolveEffect(rec, "curtain_salvo_blast", null);
                if (blastEff != null) {
                    List<VfxLayer> layers = cachedLayers(id, rec, blastEff, new Bindings(blastR, blastR, finale ? 0.68f : 0.52f));
                    VfxManager.getInstance().spawn(new VfxInstance(id + "/salvo_blast", at, yaw, 0f, layers)
                            .withOwner(cue.actor()));
                }
            }
            return;
        }

        // 4. Direct / Targeted / Blink casts (skills without ground area, e.g. Enderman Q/W/E, Stray W)
        if (cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) == 0) {
            CastSpec spec = rec.cast(skill);
            if (spec != null) {
                Vec3 origin = switch (spec.anchor() == null ? "ground" : spec.anchor()) {
                    case "cue" -> at;
                    case "socket" -> entity != null
                            ? HeroVfxBridge.resolveLocator(cue.actor(), id, skill, at) : at;
                    case "caster" -> entity != null ? entity.position() : at;
                    default -> entity != null ? ClientArenaGeometry.groundAnchor(entity, at) : at;
                };
                if (!CombatVisibility.region(client, origin)) return;
                float r = spec.radius() > 0 ? spec.radius() : 1.8f;
                float l = spec.length() > 0 ? spec.length() : r;
                float d = spec.duration() > 0 ? spec.duration() : 0.36f;
                List<VfxLayer> layers = cachedLayers(id, rec, spec.effect(), new Bindings(r, l, d));
                VfxInstance inst = new VfxInstance(id + "/cast/" + cue.serial(), origin, yaw, 0f, layers)
                        .withOwner(cue.actor());
                if ("caster_follow".equals(spec.anchor()) && entity != null) {
                    inst.withDynamicAnchor(() -> {
                        if (!entity.isAlive() || !CombatVisibility.entity(client, entity)) {
                            inst.cancel();
                            return null;
                        }
                        float pt = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                        return new VfxInstance.AnchorPose(entity.getPosition(pt), yaw, 0f);
                    });
                }
                VfxManager.getInstance().spawn(inst);
                return;
            }
            String castEff = resolveEffect(rec, skill + "_cast", null);
            if (castEff != null && entity != null && CombatVisibility.entity(client, entity)) {
                Vec3 socket = HeroVfxBridge.resolveLocator(cue.actor(), id, skill, entity.getBoundingBox().getCenter());
                List<VfxLayer> layers = cachedLayers(id, rec, castEff, new Bindings(1.1f, 1.1f, 0.28f));
                VfxManager.getInstance().spawn(new VfxInstance(id + "/cast/" + cue.serial(), socket, yaw, 0f, layers)
                        .withOwner(cue.actor()));
            }
        }
    }
}
