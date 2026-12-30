package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.core.VfxManager;
import dev.mobarena.fullmod.vfx.presets.HeroVfxBridge;
import dev.mobarena.fullmod.vfx.presets.RosterFields;
import dev.mobarena.fullmod.vfx.presets.RosterVfx;
import dev.mobarena.fullmod.vfx.presets.WitherSoot;
import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientObjects;
import dev.mobarena.fullmod.client.ClientTerrain;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import net.fabricmc.fabric.api.client.rendering.v1.InvalidateRenderStateCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Semantic cues become local-frame geometry; there are no world entities or per-frame network packets. */
public final class GpuSkillFx {
    static final int MAX_QUADS = 8192;
    private static final int MAX_CUES = 128;
    private static final int MAX_GROUND_QUERIES = 100;
    private static final double MAX_DISTANCE_SQUARED = 96 * 96;
    private static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create();
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final Map<Long, Effect> FIELDS = new LinkedHashMap<>();
    // Cosmetic snapshots only: these never enter ClientRegions or the damage/terrain pipeline.
    private static final List<Residue> RESIDUES = new ArrayList<>();
    private static final int MAX_RESIDUES = 96;
    private static ClientLevel world;
    private static boolean registered;
    private static volatile boolean gpuWarmedUp;

    private GpuSkillFx() {}

    public static void requestWarmup() { gpuWarmedUp = false; }

    public static long visualTimeNanos() { return CombatVisualClock.now(); }
    public static long hitStopUntilNanos() { return CombatVisualClock.frozenUntil(); }

    public static void init() {
        if (registered) return;
        registered = true;
        SkillRenderPipelines.init();
        TexturedVfxRenderer.init();
        WorldRenderEvents.END_EXTRACTION.register(GpuSkillFx::extract);
        WorldRenderEvents.END_MAIN.register(GpuSkillFx::render);
        // Register stylized 3D VFX engine AFTER GpuSkillFx so TexturedVfxRenderer's extracted quads
        // are guaranteed to be captured by VfxManager's END_EXTRACTION snapshot on the exact same frame.
        VfxManager.init();
        InvalidateRenderStateCallback.EVENT.register(() -> {
            // A resource/chunk renderer reload does not end server-owned ongoing fields.
            SkillGpuRenderer.invalidate();
            requestWarmup();
            NativeSkillScenes.reload();
            dev.mobarena.fullmod.client.rig.AnimationClipLibrary.reload();
            dev.mobarena.fullmod.anim.model.BedrockGeoLoader.clearCache();
            dev.mobarena.fullmod.anim.clip.BedrockAnimLoader.clearCache();
            for (Effect effect : EFFECTS) { effect.ground = null; effect.trail.clear(); }
            for (Effect effect : FIELDS.values()) effect.ground = null;
        });
    }

    public static void cue(Wire.Cue cue) {
        sameWorld();
        var snapshot = ArenaCatalog.clientSnapshot();
        if (world == null || !CueIds.valid(cue, snapshot)) return;
        String hero = CueIds.hero(snapshot, cue.hero());
        String skillId = CueIds.skill(snapshot, hero, cue.skill());
        boolean authored = RosterVfx.enabled(hero);
        if (cue.phase() == Wire.CUE_CANCEL) {
            if (authored) RosterFields.cue(cue);
            HeroVfxBridge.onCue(cue, hero, skillId, null);
            if (cue.serial() == 0) end(cue.actor());
            else {
                // Only cancel interrupted windups; movement-cancelling post-cast recovery must NEVER
                // wipe already-released CUE_CAST / CUE_FIELD_START VFX (e.g. Blaze E, Creeper E, etc.).
                EFFECTS.removeIf(effect -> effect.cue.actor() == cue.actor() && effect.cue.serial() == cue.serial()
                        && (effect.cue.phase() == Wire.CUE_WINDUP || effect.cue.phase() == Wire.CUE_CAST
                            && effect.hero.equals("drowned") && effect.skillId.equals("surge"))
                        && !(effect.sting != null && effect.sting.released));
                FIELDS.remove(series(cue.actor(), cue.serial()));
                SkillEnvironmentFx.retire(cue.actor(), cue.serial());
            }
            return;
        }
        if (cue.phase() == Wire.CUE_FIELD_END) {
            if (authored) RosterFields.cue(cue);
            // Ending a one-tick hit region must not truncate its longer skeletal follow-through.
            EFFECTS.removeIf(effect -> effect.cue.actor() == cue.actor() && effect.cue.serial() == cue.serial()
                    && effect.cue.phase() == Wire.CUE_PROJECTILE);
            retireField(series(cue.actor(), cue.serial()), cue.serverTick());
            SkillEnvironmentFx.retire(cue.actor(), cue.serial());
            return;
        }
        if (!authored && BeeStingVisuals.matches(hero,skillId)) {
            if (cue.phase()==Wire.CUE_FIELD_START || cue.phase()==Wire.CUE_PROJECTILE) return;
            if (cue.phase()==Wire.CUE_CAST && EFFECTS.stream().anyMatch(e -> e.sting!=null && e.sting.released
                    && e.cue.actor()==cue.actor() && e.cue.serial()==cue.serial())) return;
        }
        JsonObject runtime = ClientRegions.definition(cue.actor(), cue.serial());
        JsonObject skill = runtime != null ? runtime : skillId.isEmpty() ? new JsonObject() : ClientRoster.skill(hero, skillId);
        if (cue.phase() == Wire.CUE_PROJECTILE && runtime != null && ClientRoster.flag(runtime, "_regionProjectile")) return;
        if (cue.phase() == Wire.CUE_IMPACT) {
            // Wing contact carries its own terminal cue, including whether the target was marked.
            // Ignore the coincident raw damage spark before it can suppress the richer cue.
            if (hero.equals("ender_dragon") && skillId.equals("sweep") && (cue.flags() & Wire.CUE_TERMINAL) == 0) return;
            int target = ClientStatusCounts.cueTarget(cue.actor(), cue.serial(), -1);
            if (target >= 0 && EFFECTS.stream().anyMatch(effect -> effect.impact()
                    && effect.cue.actor() == cue.actor() && effect.cue.hero() == cue.hero() && effect.cue.skill() == cue.skill()
                    && effect.cue.serverTick() == cue.serverTick() && effect.target == target
                    && effect.origin.distanceToSqr(new Vec3(cue.x(), cue.y(), cue.z())) < .0001)) return;
        }
        CameraImpact.cue(cue, skill);
        if (hero.equals("ravager") && skillId.equals("watch")
                && (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_FIELD_START)) {
            double len = ClientRoster.number(ClientRoster.object(skill, "area"), "length", 12.0);
            dev.mobarena.fullmod.client.DefaultCostumes.spawnRavagerCompanion(
                    cue.actor(), cue.serial(), new Vec3(cue.x(), cue.y(), cue.z()),
                    new Vec3(cue.dx(), cue.dy(), cue.dz()), len);
        }
        // Keep gameplay-facing model cues above this split. Do not replay field effects at cast origin.
        ArmChainHookVisuals.onCue(cue, hero, skillId);
        boolean fieldHandled = authored && RosterFields.cue(cue);
        if (!fieldHandled) HeroVfxBridge.onCue(cue, hero, skillId, skill);
        if (hero.equals("wither_skeleton")) {
            // The bridge owns attack and hit accents, parry and dash launch. Only the actual
            // combat regions can release Q, land E or place R on the locked opponent.
            if (cue.phase() == Wire.CUE_FIELD_START && cue.duration() > 0 && witherField(skillId)) {
                trackField(cue, hero, skill);
            }
            return;
        }
        // Environmental terrain scars, 3D rubble/foliage props, and floor-sampled block debris run for all 52 heroes!
        if (!SkillEnvironmentFx.waitsForField(hero, skillId)) {
            SkillEnvironmentFx.onCue(cue, hero, skillId, skill, visualTimeNanos());
        }
        if (cue.skill() >= 0 && (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_FIELD_START
                || (cue.phase() == Wire.CUE_IMPACT && (cue.flags() & Wire.CUE_CRITICAL) != 0))) {
            HeroVfxParticles.emitEnvironmentImpact(world, hero, skillId, skill, cue.phase(),
                    new Vec3(cue.x(), cue.y(), cue.z()), new Vec3(cue.dx(), cue.dy(), cue.dz()));
        }
        if (!authored) {
            if (cue.phase() != Wire.CUE_WINDUP && !skillId.isEmpty()) SkinEffects.detached(cue.actor());
            try {
                if (motionDelay(cue, skill) == 0)
                    NativeSkillScenes.particles(hero, skillId,
                            cue.phase() == Wire.CUE_CAST && (cue.flags() & Wire.CUE_TERMINAL) != 0
                                    ? Wire.CUE_IMPACT : cue.phase(), cue.actor(), cue.serial(),
                            new Vec3(cue.x(), cue.y(), cue.z()), new Vec3(cue.dx(), cue.dy(), cue.dz()));
            } finally {
                SkinEffects.clear();
            }
        } else if (cue.phase() == Wire.CUE_IMPACT) {
            // Impact sparks for authored heroes are owned by HeroRecipeVfx; keep 3D solid props for casts/windups/fields!
            return;
        }
        if (cue.duration() <= 0) return;
        // Pillager salvo/magazine missiles always move via their Wire.Region; skip static CUE_PROJECTILE fallback even if packets reorder.
        if (cue.phase() == Wire.CUE_PROJECTILE && hero.equals("pillager")
                && (skillId.equals("curtain_salvo") || skillId.equals("magazine"))) return;
        // PlayerActions animates the actual weapon and SkeletonVisuals draws the species' projectile.
        // The only extra light for a basic attack belongs at its confirmed point of contact.
        if (cue.skill() < 0 && cue.phase() != Wire.CUE_IMPACT) return;
        boolean runtimeWorldFx = runtime != null && runtime.has("area")
                && (ClientRoster.flag(runtime, "_dragged") || Math.abs(ClientRoster.number(runtime, "_castScale", 1) - 1) > .0001)
                || runtime != null && hero.equals("pillager") && skillId.equals("curtain_salvo")
                && !ClientRoster.flag(runtime, "_regionProjectile");
        // Runtime regions own world-space range geometry; action cues still drive bones, sound and camera feedback.
        if (cue.phase() == Wire.CUE_CAST) EFFECTS.removeIf(effect -> effect.cue.actor() == cue.actor()
                && effect.cue.serial() == cue.serial() && effect.cue.phase() == Wire.CUE_WINDUP);
        if (cue.phase() == Wire.CUE_CAST && runtimeWorldFx && (cue.flags() & Wire.CUE_TERMINAL) == 0
                && !NativeSkillScenes.layered(hero, skillId)) return;
        if (cue.phase() != Wire.CUE_IMPACT && !NativeSkillScenes.has(hero, skillId, skill)
                && SkeletonVisuals.isPalisade(hero, skillId, ClientRoster.object(skill, "area"))) return;
        if (cue.phase() == Wire.CUE_FIELD_START) {
            trackField(cue, hero, skill);
            return;
        }
        EFFECTS.removeIf(effect -> effect.cue.actor() == cue.actor() && effect.cue.serial() == cue.serial()
                && effect.cue.phase() == cue.phase()
                && (cue.phase() != Wire.CUE_IMPACT || effect.origin.distanceToSqr(new Vec3(cue.x(), cue.y(), cue.z())) < .0001));
        if (EFFECTS.size() >= MAX_CUES) EFFECTS.removeFirst();
        EFFECTS.add(new Effect(cue, hero, skill, visualTimeNanos()));
    }

    /** A confirmed center is usable even if the whole release frame fell between two renders. */
    public static void fieldContact(Wire.Cue cue) {
        sameWorld();
        var catalog = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(catalog, cue.hero());
        String id = CueIds.skill(catalog, hero, cue.skill());
        if (world == null || RosterFields.cue(cue)) return;
        if (!hero.equals("wither_skeleton") || !witherField(id)) return;
        Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
        if (!CombatVisibility.region(Minecraft.getInstance(), at)) return;
        var definition = ClientRegions.definition(cue.actor(), cue.serial());
        if (definition == null) definition = ClientRoster.skill(hero, id);
        var field = FIELDS.get(series(cue.actor(), cue.serial()));
        if (field != null) field.contactAt = at;
        Page4HeroVisuals.witherContact(id, ClientRoster.object(definition, "area"), cue.actor(), cue.serial(),
                at, new Vec3(cue.dx(), cue.dy(), cue.dz()));
    }

    private static boolean witherField(String skill) {
        return skill.equals("edge") || skill.equals("scabbard") || skill.equals("sentence");
    }

    private static void trackField(Wire.Cue cue, String hero, JsonObject skill) {
        long key = series(cue.actor(), cue.serial());
        if (!FIELDS.containsKey(key) && FIELDS.size() >= MAX_CUES) FIELDS.remove(FIELDS.keySet().iterator().next());
        FIELDS.put(key, new Effect(cue, hero, skill, visualTimeNanos()));
    }

    public static void end(int actor) {
        EFFECTS.removeIf(effect -> effect.cue.actor() == actor);
        FIELDS.values().removeIf(effect -> effect.cue.actor() == actor);
        RESIDUES.removeIf(value -> value.actor == actor);
        NativeSkillScenes.end(actor);
        SkillEnvironmentFx.endActor(actor);
        DynamicWeaponTrail.clear(actor);
        RosterFields.endActor(actor);
        RosterVfx.endActor(actor);
        ArmChainHookVisuals.endActor(actor);
        dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.endActor(actor);
        VfxManager.getInstance().cancelByOwner(actor);
    }

    public static void tick() {
        sameWorld();
        if (MatchClient.paused()) return;
        long now = visualTimeNanos();
        BeeStingVisuals.tick(now);
        HeroVfxParticles.tickAmbient(world);
        VfxManager.getInstance().tick();
        WitherSoot.tick();
        EFFECTS.removeIf(effect -> !effect.field() && now >= effect.end);
        RESIDUES.removeIf(value -> now >= value.end);
    }

    /** Returns true when this actor currently has an active Q/W/E/R skill cue or field running. */
    public static boolean hasActiveSkill(int actorId) {
        // Authored casts do not populate the legacy effect queue. Keep idle costume accents
        // suppressed for the duration of their actual animation or active region.
        if (RosterFields.active(actorId)) return true;
        var action = PlayerActions.actionView(actorId);
        if (action != null && RosterVfx.enabled(action.hero()) && !isPassiveSkill(action.skill())) return true;
        for (Effect e : EFFECTS) {
            if (e.cue.actor() == actorId && !e.basic && !isPassiveSkill(e.skillId)) return true;
        }
        for (Effect e : FIELDS.values()) {
            if (e.cue.actor() == actorId && !e.basic && !isPassiveSkill(e.skillId)) return true;
        }
        return false;
    }

    private static boolean isPassiveSkill(String skillId) {
        return skillId == null || skillId.isEmpty() || skillId.equals("passive") || skillId.equals("anger_hit") || skillId.equals("anger_hurt")
                || skillId.equals("fuse") || skillId.equals("cage") || skillId.equals("nectar") || skillId.equals("poison");
    }

    public static void clear() {
        EFFECTS.clear();
        FIELDS.clear();
        RESIDUES.clear();
        NativeSkillScenes.clear();
        SkillEnvironmentFx.clear();
        HeroVfxPrimitives.clearTrails();
        DynamicWeaponTrail.clear();
        RosterFields.clear();
        RosterVfx.clear();
        ArmChainHookVisuals.clear();
        TexturedVfxRenderer.clear();
        Page1HeroVisuals.clear();
        PageCombatFeedback.clear();
        TeleportArt.clear();
        CameraImpact.clear();
        CombatVisualClock.clear();
        SkillGpuRenderer.clear();
        dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.clear();
        VfxManager.getInstance().clear();
        world = Minecraft.getInstance().level;
    }

    public static void close() {
        clear();
        SkillGpuRenderer.close();
        VfxManager.getInstance().close();
    }

    static void sameWorld() {
        ClientLevel next = Minecraft.getInstance().level;
        if (world == next) return;
        clear();
        world = next;
    }

    private static void extract(WorldExtractionContext context) {
        sameWorld();
        TexturedVfxRenderer.beginFrame(context);
        try {
            if (world != null) extractVisible(context);
        } finally {
            SkinEffects.clear();
            TexturedVfxRenderer.finishFrame(context);
        }
    }

    private static void extractVisible(WorldExtractionContext context) {
        long now = visualTimeNanos();
        EFFECTS.removeIf(effect -> !effect.field() && now >= effect.end);
        Vec3 eye = context.camera().position();
        long gameTick = MatchClient.gameTime(world.getGameTime());
        float partial = MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false);
        Map<Long, ClientRegions.Sample> regions = new HashMap<>();
        List<ClientRegions.Sample> samples = ClientRegions.sample(gameTick + partial);
        RosterFields.frame(samples, gameTick + partial, eye);
        RosterVfx.frame();
        for (ClientRegions.Sample sample : samples) {
            if (BeeStingVisuals.matches(sample.hero(),sample.skill())) continue;
            if (sample.hero().equals("wither_skeleton") && !witherField(sample.skill())) continue;
            // Replayed regions can reach this renderer without ever receiving their original cast cue.
            if (!NativeSkillScenes.has(sample.hero(), sample.skill(), sample.definition())
                    && sample.skill().equals("palisade") && SkeletonVisuals.isPalisade(sample.hero(), sample.skill(),
                    sample.area())) continue;
            regions.put(series(sample.actor(), sample.serial()), sample);
        }
        for (long key : new ArrayList<>(FIELDS.keySet())) if (!regions.containsKey(key)) retireField(key, gameTick);
        RESIDUES.removeIf(value -> now >= value.end);
        List<ClientRegions.Sample> nearestFields = new ArrayList<>(regions.values());
        nearestFields.sort((a, b) -> Double.compare(a.center().distanceToSqr(eye), b.center().distanceToSqr(eye)));
        List<Effect> visible = new ArrayList<>(EFFECTS);
        for (int i = 0; i < Math.min(64, nearestFields.size()); i++) {
            ClientRegions.Sample sample = nearestFields.get(i);
            if (sample.center().distanceToSqr(eye) > MAX_DISTANCE_SQUARED) break;
            long key = series(sample.actor(), sample.serial());
            Effect effect = FIELDS.get(key);
            if (effect == null || effect.definition != sample.definition()) {
                var catalog = ArenaCatalog.clientSnapshot();
                Vec3 at = sample.center(), direction = sample.direction();
                Wire.Cue field = new Wire.Cue(catalog.revision(), sample.actor(), CueIds.hero(catalog, sample.hero()),
                        CueIds.skill(catalog, sample.hero(), sample.skill()), Wire.CUE_FIELD_START, sample.serial(), gameTick,
                        at.x, at.y, at.z, (float)direction.x, (float)direction.y, (float)direction.z,
                        EngineClock.legacyTicksToEngine(Math.min(12000, sample.remaining()), world), 0);
                var previous = effect;
                effect = new Effect(field, sample.hero(), sample.definition(), effect == null ? now : effect.start);
                if (previous != null && sample.hero().equals("wither_skeleton")) {
                    effect.contactAt = previous.contactAt;
                }
                if (!FIELDS.containsKey(key) && FIELDS.size() >= MAX_CUES) FIELDS.remove(FIELDS.keySet().iterator().next());
                FIELDS.put(key, effect);
            }
            visible.add(effect);
        }
        Geometry geometry = new Geometry(eye);
        // Leave room for local signals and marks even with many projectiles crossing at once.
        boolean busy = visible.size() >= 8;
        if (SkillGpuRenderer.available()) {
            drawHeroResourceRing(geometry, now, partial);
            drawLockedTargetReticle(geometry, now, partial);
            geometry.limit = busy ? 680 : 1024;
            HeroVfxPrimitives.renderTrails(geometry, now);
            geometry.limit += busy ? 280 : 448;
            DynamicWeaponTrail.render(geometry, now, partial);
            geometry.limit = 2304;
            ArmChainHookVisuals.extract(geometry, context.camera().rotation(), now, partial);
            NativeSkillScenes.attached(geometry, now, partial);
        }
        int frameLimit = MAX_QUADS - geometry.shieldBudget;
        geometry.limit = Math.min(frameLimit - 512, geometry.quads.size() + 512);
        if (SkillGpuRenderer.available()) GpuHitFeedback.draw(geometry, now, partial);
        if (SkillGpuRenderer.available()) {
            // Incoming lane damage takes priority over shadows and terrain decorations.
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + 1024);
            SkinEffects.clear();
            MatchProjectiles.extract(geometry);
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + (busy ? 544 : 1024));
            TeleportArt.extract(geometry, gameTick + partial, partial);
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + (busy ? 632 : 1056));
            RecallArt.extract(geometry, partial);
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + 512);
            SkeletonVisuals.basicShadows(geometry,world,partial);
            // Scale the decorative pass down before sacrificing live cues in team fights.
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + (busy ? 672 : 1536));
            SkillEnvironmentFx.extract(geometry, now, eye);
            geometry.limit = Math.min(frameLimit - 3072, geometry.quads.size() + (busy ? 512 : 1024));
            SilverfishVisuals.drawLocal(geometry, partial);
            Page1HeroVisuals.drawAmbient(geometry, world, EngineClock.engineTicksToLegacy(gameTick + partial, world), partial);
            geometry.limit = frameLimit - (busy ? 2944 : 2048);
            List<ClientTerrain.Sample> terrain = new ArrayList<>(ClientTerrain.sample(gameTick + partial));
            terrain.sort((a, b) -> Double.compare(a.origin().distanceToSqr(eye), b.origin().distanceToSqr(eye)));
            for (ClientTerrain.Sample sample : terrain) {
                if (geometry.quads.size() >= geometry.limit) break;
                if (sample.origin().distanceToSqr(eye) > MAX_DISTANCE_SQUARED) continue;
                Entity actor = visibleActor(sample.actor());
                SkinEffects.source(actor);
                NativeSkillScenes.terrain(geometry, sample, actor, partial);
            }
        }
        geometry.limit = frameLimit - 512;
        visible.sort((a, b) -> Double.compare(visualDistance(a, regions, eye, partial), visualDistance(b, regions, eye, partial)));
        int groundQueries = 0;
        for (Effect effect : visible) {
            Entity actor = visibleActor(effect.cue.actor());
            if (effect.sting!=null) {
                if ((actor != null || effect.sting.released) && effect.sting.near(eye) && geometry.quads.size()<geometry.limit) {
                    SkinEffects.source(effect.sting.released ? actor : null);
                    effect.sting.draw(geometry,actor,Math.max(0,now-effect.start)/50_000_000.0,partial);
                }
                continue;
            }
            boolean terminal = (effect.cue.flags() & Wire.CUE_TERMINAL) != 0;
            boolean followsRig = !effect.field() && !effect.projectile() && !effect.impact() && !terminal;
            if (followsRig && actor == null) continue;
            Vec3 actorAt = actor == null ? effect.origin : actor.getPosition(partial);
            ClientRegions.Sample region = regions.get(series(effect.cue.actor(), effect.cue.serial()));
            if (effect.field() && region != null) {
                String anchor = ClientRoster.string(region.area(), "anchor", "");
                if (actor == null && (anchor.equals("follow") || ExpansionScenes.gallop(effect.hero, effect.skillId))) continue;
                if (anchor.equals("lock") && region.target() >= 0 && visibleActor(region.target()) == null) continue;
            }
            boolean windup = effect.cue.phase() == Wire.CUE_WINDUP;
            boolean pageWindup = effect.page && windup;
            boolean turnable = allowsTurn(effect.definition);
            boolean windupFollows = windup && (effect.definition.has("charge") || turnable
                    || ClientRoster.string(ClientRoster.object(effect.definition, "area"), "anchor", "").equals("follow"));
            Vec3 at = effect.field() && region != null ? region.center()
                    : effect.cue.phase() == Wire.CUE_CAST && (effect.definition.has("motionEffect")
                            || effect.hero.equals("ender_dragon") && effect.skillId.equals("perch_cataclysm")
                            || Page1HeroVisuals.powderBurst(effect.hero, effect.skillId)) ? effect.origin
                    : windupFollows ? actorAt
                    : pageWindup ? effect.origin
                    : effect.projectile() || effect.impact() || terminal ? effect.origin : actorAt;
            if (at.distanceToSqr(eye) > MAX_DISTANCE_SQUARED || geometry.quads.size() >= geometry.limit
                    || !CombatVisibility.region(Minecraft.getInstance(), at)) continue;
            double age = Math.max(0, now - effect.start) / 1_000_000_000.0;
            double progress = Math.clamp((double)(now - effect.start) / Math.max(1, effect.end - effect.start), 0, 1);
            float alpha = (float)Math.min(1, Math.min(progress * 9 + 0.12, (1 - progress) * 6));
            Vec3 heading = region == null ? effect.direction : region.direction();
            boolean fieldFollows = effect.field() && "follow".equals(
                    ClientRoster.string(ClientRoster.object(effect.definition, "area"), "anchor", ""));
            if (turnable && (windup || fieldFollows) && actor != null) {
                Vec3 live = dev.mobarena.fullmod.client.SkeletonClient.liveAimDirection(actor, partial);
                if (live != null && live.horizontalDistanceSqr() > 1e-6) {
                    heading = new Vec3(live.x, 0, live.z).normalize();
                    if (windup) effect.direction = heading;
                } else if (live != null && live.lengthSqr() > 1e-6) {
                    heading = live.normalize();
                    if (windup) effect.direction = heading;
                }
            }
            // Only the field inherits its lease age. A detonation may share its serial with a long fuse.
            double stageAge = effect.field() && region != null ? region.age() : age * 20;
            if (pageWindup || effect.motionDelay > 0) {
                // A late windup packet has already used part of its authority clock. Local hit stop
                // can pause bones, but it must not move the warning or its fill behind the hit tick.
                double elapsed = Math.clamp(gameTick + partial - effect.cue.serverTick(), 0, effect.cue.duration());
                stageAge = EngineClock.engineTicksToLegacy(elapsed, world);
                progress = elapsed / Math.max(1, effect.cue.duration());
                if (effect.motionDelay > 0) {
                    // Arrival warnings continue through local hit stop. Emit debris only at the true release.
                    if (progress >= 1) continue;
                    alpha = (float)Math.min(1, (1 - progress) * 4);
                    if (effect.lastAge < effect.motionDelay && stageAge >= effect.motionDelay && stageAge < effect.motionDelay + 3) {
                        SkinEffects.source(actor);
                        NativeSkillScenes.particles(effect.hero, effect.skillId, Wire.CUE_IMPACT,
                                effect.cue.actor(), effect.cue.serial(), at, heading);
                    }
                    effect.lastAge = Math.max(stageAge, effect.lastAge);
                    stageAge = effect.lastAge;
                }
            }
            double delay = effect.field() && region != null ? ClientRoster.number(region.area(), "delay", 0) : 0;
            if (effect.hero.equals("wither_skeleton")) {
                if (region == null) continue;
                SkinEffects.clear();
                if (effect.contactAt != null) {
                    if (effect.skillId.equals("sentence") && CombatVisibility.region(Minecraft.getInstance(), effect.contactAt))
                        Page4HeroVisuals.sentenceBlade(geometry, effect.contactAt, heading, 1, 1);
                    continue;
                }
                // Prediction controls only the windup. An interrupted dash must never explode.
                Page4HeroVisuals.draw(geometry, effect.hero, effect.skillId, region.area(), Wire.CUE_FIELD_START,
                        true, at, heading, actor, stageAge, Math.min(1, stageAge / Math.max(.001, delay)), 1, region,
                        effect.cue.flags(), region.target(), region.serial(), partial);
                continue;
            }
            SkinEffects.source(windup || stageAge < delay ? null : actor);
            if (effect.field() && region != null) {
                if (effect.lastAge < delay && stageAge >= delay) {
                    if (SkillEnvironmentFx.waitsForField(effect.hero, effect.skillId))
                        SkillEnvironmentFx.onCue(effect.cue, effect.hero, effect.skillId, region.definition(), now);
                    if (delay > 0 && stageAge < delay + 2
                            && !ProjectilePresentation.powderTrail(effect.hero, effect.skillId, region.definition()))
                        HeroVfxParticles.emitSkill(effect.hero, effect.skillId, region.area(), Wire.CUE_FIELD_START, at, heading, false);
                }
                effect.lastAt = actor != null && ExpansionScenes.gallop(effect.hero, effect.skillId) ? actorAt : at;
                effect.lastDirection = heading; effect.lastAge = stageAge;
                // Runtime areas are replaced, never mutated in place. Copy only when retiring.
                effect.lastArea = region.area();
            }
            if (effect.field()) alpha = region == null ? 0 : NativeSkillScenes.fieldAlpha(effect.hero, effect.skillId, region.remaining());
            if (RosterVfx.enabled(effect.hero)) {
                if (!effect.basic && !effect.impact()) {
                    geometry.propsOnly(true);
                    try {
                        NativeSkillScenes.draw(geometry, effect.hero, effect.skillId, effect.definition,
                                effect.cue.phase(), at, heading, actor, stageAge, progress, alpha, region,
                                effect.cue.serial(), effect.cue.flags(), partial);
                    } finally {
                        geometry.propsOnly(false);
                    }
                }
                continue;
            }
            if (effect.basic && effect.impact() && SixHeroVisuals.hero(effect.hero)) {
                SixHeroVisuals.impact(geometry, effect.hero, at, heading, stageAge, progress, alpha, true);
                continue;
            }
            if (!effect.basic && NativeSkillScenes.draw(geometry, effect.hero, effect.skillId, effect.definition,
                    effect.cue.phase(), at, heading, actor, stageAge, progress, alpha, region,
                    effect.cue.serial(), effect.cue.flags(), partial)) continue;
            if (effect.field()) {
                Vec3 direction = heading;
                alpha = region == null ? 0 : (float)Math.min(1, region.remaining() / 5.0);
                if (effect.mobile) {
                    // Record moving projectile/path position into the dynamic fading ribbon trail (~0.40s fade).
                    double trailW = Math.clamp(effect.radius * .16, .06, .28);
                    HeroVfxPrimitives.recordTrail(series(effect.cue.actor(), effect.cue.serial()), at,
                            trailW, effect.color, effect.color, alpha * .75, 0.40);
                    continue;
                }
                boolean moved = effect.groundAt == null || effect.groundAt.distanceToSqr(at) > 0.36;
                boolean refreshGround = effect.ground == null || moved && gameTick - effect.groundTick >= EngineClock.legacyTicksToEngine(4, world);
                if (effect.groundPaint && refreshGround && groundQueries + 25 <= MAX_GROUND_QUERIES) {
                    Entity contextActor = actor == null ? Minecraft.getInstance().player : actor;
                    effect.ground = contextActor == null ? List.of() : ground(effect, at, contextActor);
                    effect.groundAt = at;
                    effect.groundTick = gameTick;
                    groundQueries += 25;
                }
                field(geometry, effect, at, direction, alpha);
            } else if (effect.projectile()) projectile(geometry, effect, age, alpha);
            else if (effect.impact()) impact(geometry, effect, progress, alpha);
            else action(geometry, effect, actorAt, now, age, progress, alpha, partial,
                    !(actor instanceof LivingEntity living) || living.getMainArm() == HumanoidArm.RIGHT);
        }
        if (SkillGpuRenderer.available()) {
            geometry.limit = frameLimit;
            List<ClientObjects.Sample> objects = new ArrayList<>(ClientObjects.sample(gameTick + partial));
            objects.sort((a, b) -> Double.compare(a.center().distanceToSqr(eye), b.center().distanceToSqr(eye)));
            for (ClientObjects.Sample sample : objects) {
                if (geometry.quads.size() >= frameLimit) break;
                if (sample.center().distanceToSqr(eye) > MAX_DISTANCE_SQUARED) continue;
                Entity actor = visibleActor(sample.actor());
                SkinEffects.source(sample.windupRemaining() > 0 ? null : actor);
                NativeSkillScenes.object(geometry, sample, actor, partial);
            }
            // Live objects/fields keep priority. A short terminal hold/fade retains only the last
            // visible material footprint; it cannot keep a projectile or collision wall alive.
            List<Residue> residues = new ArrayList<>(RESIDUES);
            residues.sort((a, b) -> Double.compare(a.at.distanceToSqr(eye), b.at.distanceToSqr(eye)));
            for (Residue residue : residues) {
                if (geometry.quads.size() >= frameLimit) break;
                if (regions.containsKey(series(residue.actor, residue.serial))) continue;
                if (residue.at.distanceToSqr(eye) > MAX_DISTANCE_SQUARED) continue;
                double progress = Math.clamp((double)(now - residue.start) / Math.max(1, residue.end - residue.start), 0, 1);
                if (residue.hero.equals("wither_skeleton")) {
                    if (CombatVisibility.region(Minecraft.getInstance(), residue.at)) {
                        SkinEffects.clear();
                        Page4HeroVisuals.sentenceBlade(geometry, residue.at, residue.direction, 1, (1 - progress) * (1 - progress));
                    }
                    continue;
                }
                Entity actor = visibleActor(residue.actor);
                SkinEffects.source(actor);
                NativeSkillScenes.residue(geometry, residue.hero, residue.skill, residue.area, residue.at,
                        residue.direction, actor, residue.age, (now-residue.start)/50_000_000.0,
                        NativeSkillScenes.residueAlpha(residue.hero, residue.skill, progress),
                        residue.serial, residue.flags, partial);
            }
        }
        HeroMotionFx.drawDetails(geometry);
        // Visibility and materials are fixed at extraction. Only the prepared pose samples
        // can still change, when the visible model animates before END_MAIN.
        if (geometry.shields.isEmpty()) sortBackToFront(geometry.quads);
        float warp = Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        context.worldState().setData(FRAME, new Frame(List.copyOf(geometry.quads), (float)(now / 1_000_000_000.0 % 4096),
                warp, eye, List.copyOf(geometry.shields)));
    }

    /** Detached fields and shots can remain in sight after a caster hides. Never resolve a socket through fog. */
    static Entity visibleActor(int id) {
        if (world == null) return null;
        Entity actor = world.getEntity(id);
        if (actor == null || actor.isSpectator()) return null;
        return actor instanceof LivingEntity living && !CombatVisibility.entity(Minecraft.getInstance(), living)
                ? null : actor;
    }

    private static long series(int actor, int serial) { return ((long)actor << 32) | (serial & 0xffffffffL); }

    private static void retireWitherField(Effect effect) {
        Wire.Cue cue = effect.cue;
        if (effect.skillId.equals("scabbard"))
            dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.trail(cue.actor(), cue.serial(), null, true);
        if (!effect.skillId.equals("sentence") || effect.contactAt == null) return;
        Vec3 at = effect.contactAt;
        JsonObject area = ClientRoster.object(effect.definition, "area");
        int ticks = NativeSkillScenes.residueTicks(effect.hero, effect.skillId);
        long now = visualTimeNanos();
        if (RESIDUES.size() >= MAX_RESIDUES) RESIDUES.removeFirst();
        RESIDUES.add(new Residue(effect.hero, effect.skillId, cue.actor(), cue.serial(), cue.flags(),
                area, at, effect.direction, ClientRoster.number(area, "delay", 0), now, now + ticks * 50_000_000L));
    }

    private static void retireField(long key, long endTick) {
        Effect effect = FIELDS.remove(key);
        if (effect == null || effect.basic) return;
        if (effect.hero.equals("wither_skeleton")) {
            retireWitherField(effect);
            return;
        }
        int ticks = NativeSkillScenes.residueTicks(effect.hero, effect.skillId);
        JsonObject area = (effect.lastArea == null ? ClientRoster.object(effect.definition, "area") : effect.lastArea).deepCopy();
        String anchor = ClientRoster.string(area, "anchor", "");
        // Expired/collided projectiles disappear at their true contact. No frozen duplicate ball.
        if (ProjectilePresentation.mobile(area)
                || ProjectilePresentation.powderTrail(effect.hero, effect.skillId, effect.definition)) return;
        // Never create a tail at a hidden caster/target's unobserved network spawn point.
        if (effect.lastAt == null && (anchor.equals("follow") && visibleActor(effect.cue.actor()) == null
                || anchor.equals("lock") && visibleActor(effect.target) == null)) return;
        long now = visualTimeNanos();
        double age = effect.lastAge < 0 ? Math.max(0, now - effect.start) / 50_000_000.0 : effect.lastAge;
        double delay = ClientRoster.number(area, "delay", 0);
        double activeAge = age - delay;
        boolean deferred = SkillEnvironmentFx.waitsForField(effect.hero, effect.skillId);
        boolean landing = deferred && "landing".equals(ClientRoster.string(
                ClientRoster.object(effect.definition, "travel"), "impact", ""));
        boolean expired = endTick - effect.cue.serverTick() >= effect.cue.duration();
        // A single-tick impact may sit entirely between two frames. Preserve its release only
        // on natural expiry, never if the server closed the warning early.
        boolean expansion = ticks > 0 && ExpansionScenes.handles(effect.hero);
        boolean gallop = ExpansionScenes.gallop(effect.hero, effect.skillId);
        if (expansion) {
            if (gallop && effect.lastAt == null) return;
            age = ExpansionScenes.releasedAge(effect.lastAge, delay, expired);
            activeAge = age - delay;
        } else if (activeAge < 0 && expired && (landing || Page3HeroVisuals.releaseTail(effect.hero, effect.skillId) > 0
                || Page4HeroVisuals.landingTail(effect.hero, effect.skillId) > 0)) {
            age = delay;
            activeAge = 0;
        }
        if (activeAge < 0) return;
        if (deferred) {
            if (effect.lastAge < delay && !expired) return;
            if (effect.lastAge < delay && landing)
                SkillEnvironmentFx.onCue(effect.cue, effect.hero, effect.skillId, effect.definition, now);
            SkillEnvironmentFx.retire(effect.cue.actor(), effect.cue.serial());
        }
        if (effect.page && !gallop && activeAge < 12 && PageSkillDecals.allowsAfterglow(effect.definition,area)) {
            area.addProperty("_pageGroundTail",true);
            ticks = Math.max(ticks,(int)Math.ceil(12-activeAge));
        }
        if (ticks <= 0) return;
        Vec3 at = effect.lastAt == null ? effect.origin : effect.lastAt;
        Vec3 direction = effect.lastDirection == null ? effect.direction : effect.lastDirection;
        if (expansion && delay > 0 && effect.lastAge < delay && expired)
            HeroVfxParticles.emitSkill(effect.hero, effect.skillId, area, Wire.CUE_FIELD_START, at, direction, false);
        if (expansion || Page1HeroVisuals.ownsFootprint(effect.hero, effect.skillId)) {
            // The short release cue is a fallback when a one-tick field wasn't seen. Once the
            // field has a tail of its own it must not also detonate back at the cast origin.
            EFFECTS.removeIf(e -> e.cue.phase() == Wire.CUE_CAST && e.cue.actor() == effect.cue.actor()
                    && e.cue.serial() == effect.cue.serial() && e.skillId.equals(effect.skillId));
        }
        // A one-tick bite or slash can retire between frames. Carry the confirmed payment into
        // the tail even if the field was reconstructed from a region without its original cue.
        String spent = ClientRoster.string(effect.definition, "_consumedBuff", "");
        if (!spent.isEmpty()) area.addProperty("_consumedBuff", spent);
        if (RESIDUES.size() >= MAX_RESIDUES) RESIDUES.removeFirst();
        RESIDUES.add(new Residue(effect.hero, effect.skillId, effect.cue.actor(), effect.cue.serial(),
                effect.cue.flags(), area, at, direction, age, now, now + ticks * 50_000_000L));
        NativeSkillScenes.particles(effect.hero, effect.skillId, Wire.CUE_FIELD_END, effect.cue.actor(),
                effect.cue.serial(), at, direction);
    }

    private static double visualDistance(Effect effect, Map<Long, ClientRegions.Sample> regions, Vec3 eye, float partial) {
        Entity actor = world.getEntity(effect.cue.actor());
        if (actor == Minecraft.getInstance().player) return -1;
        ClientRegions.Sample region = regions.get(series(effect.cue.actor(), effect.cue.serial()));
        Vec3 at = region != null ? region.center() : effect.field() || effect.impact() || effect.projectile()
                || actor == null ? effect.origin : actor.getPosition(partial);
        return at.distanceToSqr(eye);
    }

    private static double quadDistance(Quad quad) {
        double x = quad.a.x + quad.b.x + quad.c.x + quad.d.x;
        double y = quad.a.y + quad.b.y + quad.c.y + quad.d.y;
        double z = quad.a.z + quad.b.z + quad.c.z + quad.d.z;
        return x * x + y * y + z * z;
    }

    private static void sortBackToFront(List<Quad> quads) {
        quads.sort((a, b) -> Double.compare(quadDistance(b), quadDistance(a)));
    }

    private static void render(WorldRenderContext context) {
        if (!gpuWarmedUp && world != null) {
            NativeSkillScenes.warmup();
            RosterVfx.warmup();
            dev.mobarena.fullmod.vfx.render.VfxRenderer.warmup();
            dev.mobarena.fullmod.client.CameraOcclusion.warmup();
            String activeHero = dev.mobarena.fullmod.client.SkeletonClient.hero();
            dev.mobarena.fullmod.vfx.presets.HeroRecipeVfx.warmupHero(activeHero);
            dev.mobarena.fullmod.client.MotionRenderer.warmup(activeHero);
            if (SkillGpuRenderer.warmup()) {
                gpuWarmedUp = true;
            }
        }
        Frame frame = context.worldState().getData(FRAME);
        if (frame != null && !frame.shields.isEmpty()) {
            Geometry drawn = new Geometry(frame.eye);
            drawn.quads.addAll(frame.quads);
            SkinEffects.clear();
            for (var shield : frame.shields) ShieldSurface.draw(drawn, shield.pose().resolve(), shield.appearance());
            sortBackToFront(drawn.quads);
            frame = new Frame(drawn.quads, frame.time, frame.warp, frame.eye, List.of());
        }
        SkillGpuRenderer.render(frame, context);
    }

    /** Crisp MOBA auto-attack target-lock reticle under the currently locked enemy's feet. */
    private static void drawLockedTargetReticle(Geometry g, long nowNanos, float partial) {
        if (world == null || g.quads.size() + 24 >= g.limit) return;
        int lockedId = dev.mobarena.fullmod.client.SkeletonClient.lockedBasicTarget();
        if (lockedId < 0) return;
        if (!(visibleActor(lockedId) instanceof LivingEntity living)) return;
        Vec3 pos = living.getPosition(partial).add(0, 0.055, 0);
        double r = Math.max(0.55, living.getBbWidth() * 0.68);
        double t = (nowNanos / 1_000_000_000.0);
        double pulse = 1.0 + 0.06 * Math.sin(t * 7.0);
        g.ring(pos, new Vec3(0, 1, 0), r * pulse, 0.055, HeroVfxPrimitives.tint(0xFF4242, 0.86), 24);
        for (int i = 0; i < 4; i++) {
            double ang = t * 1.6 + i * (Math.PI * 0.5);
            Vec3 inner = pos.add(Math.cos(ang) * (r * pulse - 0.16), 0.01, Math.sin(ang) * (r * pulse - 0.16));
            Vec3 outer = pos.add(Math.cos(ang) * (r * pulse + 0.14), 0.01, Math.sin(ang) * (r * pulse + 0.14));
            g.line(inner, outer, 0.045, HeroVfxPrimitives.tint(0xFFD6A0, 0.92));
        }
    }

    private static List<GroundTile> ground(Effect effect, Vec3 center, Entity actor) {
        List<GroundTile> result = new ArrayList<>();
        double radius = Math.clamp(effect.radius, 0.15, 24);
        Vec3[][] vertices = new Vec3[5][5];
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            Vec3 point = center.add((x / 4.0 * 2 - 1) * radius, 0, (z / 4.0 * 2 - 1) * radius);
            var hit = world.clip(new ClipContext(point.add(0, 2.5, 0), point.add(0, -4, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor));
            if (hit.getType() != HitResult.Type.MISS && hit.getDirection() == Direction.UP)
                vertices[x][z] = hit.getLocation().add(0, 0.018, 0);
        }
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            Vec3 a = vertices[x][z], b = vertices[x + 1][z], c = vertices[x + 1][z + 1], d = vertices[x][z + 1];
            if (a == null || b == null || c == null || d == null) continue;
            double low = Math.min(Math.min(a.y, b.y), Math.min(c.y, d.y));
            double high = Math.max(Math.max(a.y, b.y), Math.max(c.y, d.y));
            if (high - low > 0.6) continue;
            result.add(new GroundTile(a, b, c, d, 2 + x * 0.5f, 2 + z * 0.5f));
        }
        return List.copyOf(result);
    }

    private static void field(Geometry g, Effect effect, Vec3 origin, Vec3 direction, float alpha) {
        int color = withAlpha(effect.color, alpha * 0.54f);
        Vec3 center = origin.add(0, 0.03, 0);
        Vec3 forward = SkillShapeGeometry.footprintHeading(ClientRoster.object(effect.definition, "area"), horizontal(direction));
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        double width = effect.radius;
        switch (effect.shape) {
            case "line", "box" -> {
                double hw = effect.shape.equals("box") ? effect.boxWidth * 0.5 : width;
                HeroVfxPrimitives.energyLane(g, center, forward, side, effect.length, hw, 0.05,
                        effect.color, effect.color, 0xFFFFFF, alpha * 0.65);
            }
            case "cross" -> {
                HeroVfxPrimitives.energyLane(g, center.add(forward.scale(-effect.length)), forward, side,
                        effect.length * 2.0, width * 0.8, 0.05, effect.color, effect.color, 0xFFFFFF, alpha * 0.55);
                HeroVfxPrimitives.energyLane(g, center.add(side.scale(-effect.length)), side, forward,
                        effect.length * 2.0, width * 0.8, 0.05, effect.color, effect.color, 0xFFFFFF, alpha * 0.55);
            }
            case "cone" -> {
                double angle = effect.angle * Math.PI / 180;
                Vec3 previous = null;
                for (int i = 0; i <= 32; i++) {
                    double theta = -angle / 2 + angle * i / 32;
                    Vec3 point = center.add(forward.scale(Math.cos(theta) * effect.length)).add(side.scale(Math.sin(theta) * effect.length));
                    if (previous != null) g.line(previous, point, 0.045, color);
                    previous = point;
                    if (i == 0 || i == 32) g.line(center, point, 0.045, color);
                }
            }
            default -> {
                if (effect.ground != null && effect.groundAt != null && effect.groundAt.distanceToSqr(origin) <= 0.36)
                    for (GroundTile tile : effect.ground) g.decal(tile, color);
                g.ring(center, new Vec3(0, 1, 0), width, 0.045, color, 64);
                if (effect.shape.equals("ring")) g.ring(center, new Vec3(0, 1, 0), effect.innerRadius, 0.035, color, 48);
                if (effect.shape.equals("ring") && effect.coreRadius > 0)
                    g.ring(center, new Vec3(0, 1, 0), effect.coreRadius, 0.035, color, 32);
                if (effect.shape.equals("sphere") && !effect.groundAnchored) {
                    g.ring(center, new Vec3(1, 0, 0), width, 0.022, withAlpha(effect.color, alpha * 0.2f), 48);
                    g.ring(center, new Vec3(0, 0, 1), width, 0.022, withAlpha(effect.color, alpha * 0.2f), 48);
                }
            }
        }
    }

    private static void action(Geometry g, Effect effect, Vec3 actorAt, long now, double age, double progress, float alpha, float partial,
                               boolean rightHand) {
        Vec3 front = horizontal(effect.direction), side = new Vec3(-front.z, 0, front.x);
        Vec3 pivot = actorAt.add(0, 1.18, 0).add(front.scale(0.28));
        int color = withAlpha(effect.color, alpha * (effect.empowered ? 0.85f : 0.62f));
        if (effect.cue.phase() == Wire.CUE_WINDUP) {
            g.ring(actorAt.add(0, 0.045, 0), new Vec3(0, 1, 0), 0.75 + progress * 0.55, 0.035, color, 48);
            return;
        }
        if (effect.profile.equals("ribbon") || effect.profile.equals("thrust") || effect.profile.equals("wing")) {
            // DynamicWeaponTrail renders the live blade-locked WeaponBase..WeaponTip ribbon for multi-joint melee heroes!
            if (dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.enabled(effect.hero)) return;
            double swipe = Math.sin(progress * Math.PI);
            double angle = -1.5 + progress * 3.0;
            double reach = Math.min(3.3, effect.length);
            Vec3 ray = front.scale(Math.cos(angle)).add(side.scale(Math.sin(angle)));
            Vec3 inner = pivot.add(ray.scale(0.25));
            Vec3 outer = pivot.add(ray.scale(0.65 + reach * swipe));
            if (effect.profile.equals("thrust") || effect.family.equals("spear")) {
                inner = pivot.add(front.scale(0.15 + swipe * 0.4));
                outer = pivot.add(front.scale(0.5 + reach * swipe));
                inner = inner.add(side.scale(-0.12));
                outer = outer.add(side.scale(0.12));
            } else if (effect.family.contains("fist") || effect.family.contains("combo")) {
                inner = pivot.add(front.scale(0.1 + swipe * 0.3)).add(side.scale(-0.18));
                outer = pivot.add(front.scale(0.35 + swipe * 1.3)).add(side.scale(0.22));
            }
            // The same interpolated six-bone rig drives the hand, weapon and trail endpoints.
            if (PlayerActions.active(effect.cue.actor())) {
                inner = actorAt.add(PlayerActions.weaponOffset(effect.cue.actor(), rightHand, false, partial));
                outer = actorAt.add(PlayerActions.weaponOffset(effect.cue.actor(), rightHand, true, partial));
            }
            TrailPoint current = new TrailPoint(inner, outer, now);
            if (effect.trail.isEmpty() || now - effect.trail.getLast().time > 2_000_000L) effect.trail.addLast(current);
            while (effect.trail.size() > 48 || !effect.trail.isEmpty() && now - effect.trail.getFirst().time > 240_000_000L)
                effect.trail.removeFirst();
            TrailPoint previous = null;
            for (TrailPoint point : effect.trail) {
                if (previous != null) {
                    float freshness = (float)Math.clamp(1 - (now - previous.time) / 240_000_000.0, 0, 1);
                    g.ribbon(previous.inner, previous.outer, point.outer, point.inner, withAlpha(effect.color, alpha * freshness * 0.7f));
                }
                previous = point;
            }
        }
        switch (effect.profile) {
            case "beam" -> {
                Vec3 end = pivot.add(effect.direction.normalize().scale(Math.min(24, effect.length)));
                g.line(pivot, end, 0.045 + Math.sin(progress * Math.PI) * 0.07, color);
                for (int i = 1; i <= 5; i++) g.ring(pivot.lerp(end, i / 6.0), effect.direction, 0.18 + i * 0.07, 0.028, color, 24);
            }
            case "coil", "orbit" -> {
                double radius = 0.65 + Math.sin(progress * Math.PI) * 0.65;
                for (int n = 0; n < 2; n++) {
                    Vec3 old = null;
                    for (int i = 0; i <= 24; i++) {
                        double angle = i / 24.0 * Math.PI * 1.5 + age * 4 + n * Math.PI;
                        Vec3 p = actorAt.add(Math.cos(angle) * radius, 0.3 + i / 24.0 * 1.8, Math.sin(angle) * radius);
                        if (old != null) g.line(old, p, 0.038, color);
                        old = p;
                    }
                }
            }
            case "burst", "rise", "decal" -> {
                g.ring(actorAt.add(0, 0.045, 0), new Vec3(0, 1, 0), 0.25 + progress * Math.min(3.5, effect.radius), 0.065, color, 48);
                if (effect.profile.equals("rise")) for (int i = 0; i < 6; i++) {
                    double angle = i * Math.PI / 3;
                    Vec3 from = actorAt.add(Math.cos(angle) * 0.9, 0.05, Math.sin(angle) * 0.9);
                    g.line(from, from.add(0, Math.sin(progress * Math.PI) * 1.4, 0), 0.065, color);
                }
            }
            default -> {
                if (effect.profile.equals("wing")) {
                    g.line(pivot.add(side.scale(-2.0 * Math.sin(progress * Math.PI))), pivot.add(front.scale(0.4)), 0.085, color);
                    g.line(pivot.add(side.scale(2.0 * Math.sin(progress * Math.PI))), pivot.add(front.scale(0.4)), 0.085, color);
                }
            }
        }
    }

    private static void projectile(Geometry g, Effect effect, double age, float alpha) {
        Vec3 velocity = effect.direction;
        if (velocity.lengthSqr() < 1.01) velocity = velocity.normalize().scale(effect.projectileSpeed);
        Vec3 at = effect.origin.add(velocity.scale(age * 20));
        Vec3 tail = at.subtract(velocity.scale(Math.min(0.7, age * 20)));
        int color = withAlpha(effect.color, alpha * 0.7f);
        g.line(tail, at, 0.07, color);
        g.ring(at, velocity, 0.14, 0.035, color, 16);
    }

    private static void impact(Geometry g, Effect effect, double progress, float alpha) {
        if (effect.basic) {
            int color = withAlpha(effect.color, alpha * (effect.critical ? 0.48f : 0.32f));
            double travel = 0.06 + progress * (effect.critical ? 0.32 : 0.20);
            int count = effect.critical ? 4 : 2;
            for (int i = 0; i < count; i++) {
                double angle = effect.cue.serial() * 0.71 + i * 2.4;
                Vec3 ray = new Vec3(Math.cos(angle), 0.4 + 0.18 * i, Math.sin(angle)).normalize();
                Vec3 tip = effect.origin.add(ray.scale(travel)).add(0, -0.09 * progress * progress, 0);
                g.line(tip.subtract(ray.scale(0.065)), tip, 0.012, color);
            }
            return;
        }
        int color = withAlpha(effect.color, alpha * (effect.authoredModel ? .36f : .75f));
        // Authored scenes already drew above. The generic compatibility fallback stays contact-sized;
        // authoritative damage/shield/gain presentation belongs to GpuHitFeedback.
        double radius = .025 + progress * (effect.critical ? .32 : .22);
        for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
            double angle = i * 2.39996 + effect.cue.serial() * .71;
            Vec3 delta = new Vec3(Math.cos(angle), .35 + i * .12, Math.sin(angle)).normalize();
            Vec3 at = effect.origin.add(delta.scale(radius)).add(0, -.12 * progress * progress, 0);
            g.line(at.subtract(delta.scale(.045)), at, .013, color);
        }
    }

    private static Vec3 horizontal(Vec3 value) {
        Vec3 result = new Vec3(value.x, 0, value.z);
        return result.lengthSqr() < 0.00001 ? new Vec3(0, 0, 1) : result.normalize();
    }

    private static int withAlpha(int color, float alpha) {
        return (Math.clamp((int)(alpha * 255), 0, 255) << 24) | (color & 0x00ffffff);
    }

    static int palette(String hero) {
        int authored = intrinsicPalette(hero);
        if (authored != 0) return authored;
        if (ExpansionScenes.handles(hero))
            return 0xff000000 | PageSkillMaterials.roleColor(PageCombatFeedback.basicStyle(hero), "attack", 0xbac3ca);
        int inherited = intrinsicPalette(ClientRoster.artHero(hero));
        return inherited == 0 ? 0xffbac3ca : inherited;
    }

    private static int intrinsicPalette(String hero) {
        return switch (hero) {
            case "skeleton" -> 0xffc5c7c4;
            case "stray" -> 0xff95bac4;
            case "wither_skeleton" -> 0xffff4500;
            case "iron_golem" -> 0xffb4b7aa;
            case "zombie" -> 0xff96a56f;
            case "slime" -> 0xff89b66c;
            case "creeper" -> 0xffa0b96e;
            case "ender_dragon" -> 0xffaf89c3;
            case "enderman" -> 0xffaa80bc;
            case "wither" -> 0xff97a8b5;
            case "elder_guardian" -> 0xff9ab7b0;
            case "guardian" -> 0xff75af9e;
            case "drowned" -> 0xff70a99c;
            case "warden" -> 0xff67b9ac;
            case "phantom" -> 0xff899bc9;
            case "zombified_piglin" -> 0xffbc9787;
            case "piglin" -> 0xffc8a26b;
            case "piglin_brute" -> 0xffba945e;
            case "bee" -> 0xffd0b15e;
            case "magma_cube" -> 0xffd48c60;
            case "blaze" -> 0xffdfb06a;
            case "ghast" -> 0xffcbbac1;
            case "spider" -> 0xffb76f66;
            case "cave_spider" -> 0xff7fa39a;
            case "panda" -> 0xffc6c8bc;
            case "silverfish" -> 0xffa9a9a0;
            case "charged_creeper" -> 0xff76bdeb;
            case "killer_rabbit" -> 0xffde7263;
            case "mutant_zombie" -> 0xffb2ba69;
            case "pillager" -> 0xffeda758;
            case "ravager" -> 0xffcab695;
            case "skeleton_horse_rider" -> 0xff869eff;
            case "spider_jockey" -> 0xffc6a0e2;
            default -> 0;
        };
    }

    private static int color(String value, int fallback) {
        try {
            if (value.matches("#[0-9a-fA-F]{6}")) return 0xff000000 | Integer.parseInt(value.substring(1), 16);
        } catch (NumberFormatException ignored) { }
        return fallback;
    }

    private static double bounded(JsonObject definition, String key, double fallback, double min, double max) {
        double value = ClientRoster.number(definition, key, fallback);
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }

    private static double motionDelay(Wire.Cue cue, JsonObject skill) {
        if (cue.phase() != Wire.CUE_IMPACT || (cue.flags() & Wire.CUE_TERMINAL) == 0 || !skill.has("motionEffect")) return 0;
        return ClientRoster.number(ClientRoster.object(skill, "motionEffect"), "delay", 0);
    }

    private static final class Effect {
        final Wire.Cue cue;
        final JsonObject definition;
        final String hero, skillId, family, profile, shape;
        final long start, end;
        final Vec3 origin;
        Vec3 direction;
        final int color, target;
        final BeeStingVisuals.Cast sting;
        final boolean page;
        final double motionDelay;
        final double radius, innerRadius, coreRadius, boxWidth, length, angle, projectileSpeed;
        final boolean basic, empowered, critical, groundAnchored, groundPaint, mobile, authoredModel;
        final ArrayDeque<TrailPoint> trail = new ArrayDeque<>();
        List<GroundTile> ground;
        Vec3 groundAt;
        long groundTick;
        Vec3 lastAt, lastDirection, contactAt;
        JsonObject lastArea;
        double lastAge = -1;

        Effect(Wire.Cue cue, String hero, JsonObject skill, long start) {
            this.cue = cue;
            this.definition = skill;
            this.hero = hero;
            this.start = start;
            this.origin = new Vec3(cue.x(), cue.y(), cue.z());
            this.direction = new Vec3(cue.dx(), cue.dy(), cue.dz());
            this.target = ClientStatusCounts.cueTarget(cue.actor(), cue.serial(), -1);
            this.basic = cue.skill() < 0;
            this.empowered = (cue.flags() & Wire.CUE_EMPOWERED) != 0;
            this.critical = (cue.flags() & Wire.CUE_CRITICAL) != 0;
            this.family = ClientRoster.weaponFamily(hero, empowered);
            JsonObject area = ClientRoster.object(skill, "area"), fx = ClientRoster.object(skill, "clientFx");
            this.skillId = CueIds.skill(ArenaCatalog.clientSnapshot(), hero, cue.skill());
            this.page = !basic && !NativeSkillScenes.groundStyle(NativeSkillScenes.profile(hero,skillId)).isEmpty();
            this.sting = BeeStingVisuals.matches(hero,skillId) && (cue.phase()==Wire.CUE_CAST || cue.phase()==Wire.CUE_WINDUP)
                    ? new BeeStingVisuals.Cast(cue,skill) : null;
            long cueNanos = Math.clamp((long) cue.duration(), 1L, 12000L * EngineClock.scale(world)) * EngineClock.nanosPerTick(world);
            this.motionDelay = motionDelay(cue, skill);
            // Arrival cues include their complete warning and fade, independent of generic victim sparks.
            int authoredVisual = basic || NativeSkillScenes.motionImpact(hero, skillId, skill, cue.phase(), cue.flags())
                    ? -1 : NativeSkillScenes.visualTicks(hero, skillId, cue.phase(), -1);
            this.end = start + (authoredVisual > 0 ? Math.clamp((long) authoredVisual, 1L, 12000L) * 50_000_000L : cueNanos);
            JsonObject authored = V6SkillArt.profile(hero, skillId);
            this.authoredModel = !authored.isEmpty();
            String motion = ClientRoster.string(ClientRoster.castProfile(hero, skillId), "motion", "burst");
            if (ClientRoster.string(area, "shape", "").equals("line") && !basic) motion = "beam";
            this.profile = ClientRoster.string(fx, "profile", motion);
            this.shape = ClientRoster.string(area, "shape", "sphere");
            this.color = color(ClientRoster.string(fx, "color", ClientRoster.string(authored, "color",
                    ClientRoster.string(area, "outline", ""))), palette(hero));
            this.radius = bounded(area, "radius", basic ? bounded(ClientRoster.object(ClientRoster.hero(hero), "stats"), "attack_range", 2, 0.15, 4) : 2.5, 0.15, 64);
            this.innerRadius = bounded(area, "innerRadius", radius * 0.5, 0, radius);
            this.coreRadius = bounded(area, "centerRadius", 0, 0, radius);
            this.boxWidth = bounded(area, "width", radius * 2, 0.1, 128);
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            this.groundAnchored = anchor.equals("ground");
            this.mobile = this.shape.equals("sphere") && (anchor.equals("projectile") || anchor.equals("path"));
            this.groundPaint = (groundAnchored || ClientRoster.flag(authored, "grounded"))
                    && !mobile && (this.shape.equals("sphere") || this.shape.equals("ring"));
            this.length = bounded(area, "length", basic ? radius : 5, 0.1, 64);
            this.angle = bounded(area, "angle", 80, 1, 360);
            this.projectileSpeed = bounded(ClientRoster.object(ClientRoster.hero(hero), "weapon"), "projectileSpeed", 2.5, 0.05, 8);
        }

        boolean field() { return cue.phase() == Wire.CUE_FIELD_START; }
        boolean projectile() { return cue.phase() == Wire.CUE_PROJECTILE; }
        boolean impact() { return cue.phase() == Wire.CUE_IMPACT; }
    }

    record Frame(List<Quad> quads, float time, float warp, Vec3 eye, List<ShieldSurface.Pending> shields) {}
    record Vertex(float x, float y, float z, float u, float v, int color) {}
    record Quad(Vertex a, Vertex b, Vertex c, Vertex d) {}
    private record TrailPoint(Vec3 inner, Vec3 outer, long time) {}
    private record Residue(String hero, String skill, int actor, int serial, int flags, JsonObject area,
                           Vec3 at, Vec3 direction, double age, long start, long end) {}
    private record GroundTile(Vec3 a, Vec3 b, Vec3 c, Vec3 d, float u, float v) {}

    static final class Geometry {
        final Vec3 eye;
        final List<Quad> quads = new ArrayList<>();
        final List<HeroMotionFx.Frame> details = new ArrayList<>();
        final List<ShieldSurface.Pending> shields = new ArrayList<>();
        int shieldBudget;
        int limit = MAX_QUADS;
        private boolean propsOnly;
        private int propBody, propPeak;
        Geometry(Vec3 eye) { this.eye = eye; }

        /** Signature props keep their solid faces. Textured effects supply the other layers. */
        void propsOnly(boolean value) { propsOnly(value, null); }
        void propsOnly(boolean value, String hero) {
            propsOnly = value;
            propBody = value && hero != null ? RosterVfx.body(hero) & 0xFFFFFF : 0;
            propPeak = Math.max(propBody >>> 16, Math.max(propBody >>> 8 & 255, propBody & 255));
        }
        boolean propsOnly() { return propsOnly; }

        private int propColor(int color, float v) {
            // Material 0 (V=8..9) carries the actual metal, bone or char albedo.
            if (propPeak == 0 || v < 10 || v > 17) return color;
            int r = color >>> 16 & 255, g = color >>> 8 & 255, b = color & 255;
            int peak = Math.max(r, Math.max(g, b)), floor = Math.min(r, Math.min(g, b));
            // Preserve dark bevels, neutral reflections, face shading and vertex alpha.
            if (peak < 120 || (peak - floor) * 3 < peak) return color;
            int red = (propBody >>> 16) * peak / propPeak;
            int green = (propBody >>> 8 & 255) * peak / propPeak;
            int blue = (propBody & 255) * peak / propPeak;
            return (color & 0xFF000000) | (red << 16) | (green << 8) | blue;
        }

        Vertex vertex(Vec3 p, float u, float v, int color) {
            return new Vertex((float)(p.x - eye.x), (float)(p.y - eye.y), (float)(p.z - eye.z), u, v,
                    propsOnly ? propColor(color, v) : SkinEffects.vertex(color, v));
        }

        void ribbon(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
            if (propsOnly) return;
            if (quads.size() < limit) quads.add(new Quad(vertex(a, 0, 0, color), vertex(b, 0, 1, color),
                    vertex(c, 1, 1, color), vertex(d, 1, 0, color)));
        }

        void surface(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material) {
            float tag = 8 + Math.clamp(material, 0, 4) * 2;
            if (quads.size() < limit) quads.add(new Quad(vertex(a, 0, tag, color), vertex(b, 1, tag, color),
                    vertex(c, 1, tag + 1, color), vertex(d, 0, tag + 1, color)));
        }

        void surfaceGradient(Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             int colorA, int colorB, int colorC, int colorD, int material) {
            float tag = 8 + Math.clamp(material, 0, 4) * 2;
            if (quads.size() < limit) quads.add(new Quad(
                    vertex(a, 0, tag, colorA), vertex(b, 1, tag, colorB),
                    vertex(c, 1, tag + 1, colorC), vertex(d, 0, tag + 1, colorD)));
        }

        private static float lolBaseV(int lolMode) {
            return lolMode < 5 ? (20f + Math.clamp(lolMode, 0, 4) * 2f)
                    : (120f + Math.clamp(lolMode - 5, 0, 22) * 2f);
        }

        /** LOL-grade procedural shader quad (lolMode 0..11 across distinct MOBA shader grammars). */
        void lolSurface(Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                        float u0, float v0, float u1, float v1, int color, int lolMode) {
            if (propsOnly) return;
            float vBase = lolBaseV(lolMode);
            if (quads.size() < limit) quads.add(new Quad(
                    vertex(a, u0, vBase + Math.clamp(v0, 0f, 0.999f), color),
                    vertex(b, u1, vBase + Math.clamp(v0, 0f, 0.999f), color),
                    vertex(c, u1, vBase + Math.clamp(v1, 0f, 0.999f), color),
                    vertex(d, u0, vBase + Math.clamp(v1, 0f, 0.999f), color)));
        }

        /** LOL-grade quad with independent per-vertex (u,v) in [0,1] for planar/radial ground projection. */
        void lolQuad(Vec3 a, float ua, float va, Vec3 b, float ub, float vb,
                     Vec3 c, float uc, float vc, Vec3 d, float ud, float vd, int color, int lolMode) {
            if (propsOnly) return;
            float vBase = lolBaseV(lolMode);
            if (quads.size() < limit) quads.add(new Quad(
                    vertex(a, ua, vBase + Math.clamp(va, 0f, 0.999f), color),
                    vertex(b, ub, vBase + Math.clamp(vb, 0f, 0.999f), color),
                    vertex(c, uc, vBase + Math.clamp(vc, 0f, 0.999f), color),
                    vertex(d, ud, vBase + Math.clamp(vd, 0f, 0.999f), color)));
        }

        void decal(GroundTile tile, int color) {
            if (propsOnly) return;
            if (quads.size() < limit) quads.add(new Quad(vertex(tile.a, tile.u, tile.v, color),
                    vertex(tile.b, tile.u + 0.5f, tile.v, color), vertex(tile.c, tile.u + 0.5f, tile.v + 0.5f, color),
                    vertex(tile.d, tile.u, tile.v + 0.5f, color)));
        }

        void line(Vec3 a, Vec3 b, double width, int color) {
            if (quads.size() >= limit) return;
            Vec3 delta = b.subtract(a);
            if (delta.lengthSqr() < 0.000001) return;
            Vec3 midpoint = a.add(b).scale(0.5);
            Vec3 side = delta.cross(eye.subtract(midpoint)).normalize().scale(width);
            if (side.lengthSqr() < 0.000001) side = new Vec3(width, 0, 0);
            if (propsOnly) {
                surface(a.subtract(side), a.add(side), b.add(side), b.subtract(side), color, 1);
            } else {
                ribbon(a.subtract(side), a.add(side), b.add(side), b.subtract(side), color);
            }
        }

        void ring(Vec3 center, Vec3 normal, double radius, double width, int color, int segments) {
            if (propsOnly) return;
            if (radius <= 0 || quads.size() >= limit) return;
            Vec3 n = normal.lengthSqr() < 0.000001 ? new Vec3(0, 1, 0) : normal.normalize();
            Vec3 a = n.cross(Math.abs(n.y) > 0.8 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            Vec3 b = n.cross(a).normalize();
            for (int i = 0; i < segments && quads.size() < limit; i++) {
                double angle1 = i * Math.PI * 2 / segments, angle2 = (i + 1) * Math.PI * 2 / segments;
                Vec3 direction1 = a.scale(Math.cos(angle1)).add(b.scale(Math.sin(angle1)));
                Vec3 direction2 = a.scale(Math.cos(angle2)).add(b.scale(Math.sin(angle2)));
                ribbon(center.add(direction1.scale(radius - width)), center.add(direction1.scale(radius + width)),
                        center.add(direction2.scale(radius + width)), center.add(direction2.scale(radius - width)), color);
            }
        }

        void arcRing(Vec3 center, Vec3 normal, double radius, double width, double startAngle, double sweepAngle,
                     int color, int segments, int material) {
            if (propsOnly) return;
            if (radius <= 0 || Math.abs(sweepAngle) < 1e-4 || segments < 1) return;
            Vec3 n = normal.lengthSqr() < 0.000001 ? new Vec3(0, 1, 0) : normal.normalize();
            Vec3 a = n.cross(Math.abs(n.y) > 0.8 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            Vec3 b = n.cross(a).normalize();
            for (int i = 0; i < segments; i++) {
                double angle1 = startAngle + sweepAngle * i / segments;
                double angle2 = startAngle + sweepAngle * (i + 1) / segments;
                Vec3 d1 = a.scale(Math.cos(angle1)).add(b.scale(Math.sin(angle1)));
                Vec3 d2 = a.scale(Math.cos(angle2)).add(b.scale(Math.sin(angle2)));
                surface(center.add(d1.scale(radius - width)), center.add(d1.scale(radius + width)),
                        center.add(d2.scale(radius + width)), center.add(d2.scale(radius - width)), color, material);
            }
        }

        void rectangle(Vec3 a, Vec3 b, Vec3 halfWidth, int color) {
            if (propsOnly) return;
            Vec3 aLeft = a.subtract(halfWidth), aRight = a.add(halfWidth), bLeft = b.subtract(halfWidth), bRight = b.add(halfWidth);
            line(aLeft, aRight, 0.04, color); line(aRight, bRight, 0.04, color);
            line(bRight, bLeft, 0.04, color); line(bLeft, aLeft, 0.04, color);
        }
    }

    private static boolean allowsTurn(JsonObject definition) {
        return ClientRoster.flag(ClientRoster.object(definition, "charge"), "allowTurn")
                || ClientRoster.flag(ClientRoster.object(definition, "channel"), "allowTurn");
    }

    /**
     * Thin hollow ground ring hugging the player model's feet that fills via arc sweep as
     * movement/action-built hero resources (e.g. Ravager momentum, Rider inertia, Creeper powder, etc.) grow.
     */
    private static void drawHeroResourceRing(Geometry out, long now, float partial) {
        var client = Minecraft.getInstance();
        if (client.player == null || !client.player.isAlive() || client.player.isSpectator()) return;
        if (client.options.hideGui || !dev.mobarena.fullmod.client.SkeletonClient.active()) return;
        var snapshot = dev.mobarena.fullmod.client.ClientStats.current();
        var entry = dev.mobarena.fullmod.client.HeroResourceBars.groundRingEntry(snapshot);
        if (entry == null) return;
        double ratio = Math.clamp(entry.value() / entry.max(), 0, 1);
        double radius = dev.mobarena.fullmod.client.HeroResourceBars.groundRingRadius(
                snapshot.hero(), client.player.getBbWidth());
        Vec3 center = client.player.getPosition(partial).add(0, 0.032, 0);
        Vec3 up = new Vec3(0, 1, 0);
        int rgb = entry.color() & 0x00FFFFFF;
        // Subtle hollow base track + thin outer hairline
        out.arcRing(center, up, radius, 0.030, 0, Math.PI * 2, 0x5212181E, 36, 0);
        out.arcRing(center.add(0, 0.002, 0), up, radius + 0.034, 0.007, 0, Math.PI * 2, (0x44 << 24) | rgb, 36, 0);
        // Arc-sweep resource fill
        if (ratio > 0.004) {
            int segs = Math.max(4, (int)Math.ceil(36 * ratio));
            double pulse = entry.ready() ? (0.82 + 0.14 * Math.sin(now * 6e-9)) : 0.76;
            int alpha = (int)Math.clamp(Math.round(pulse * 255), 32, 245);
            out.arcRing(center.add(0, 0.004, 0), up, radius, 0.032, -Math.PI / 2, Math.PI * 2 * ratio,
                    (alpha << 24) | rgb, segs, entry.ready() ? 2 : 1);
        }
    }
}
