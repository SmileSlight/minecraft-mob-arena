package dev.mobarena.fullmod.client.rig;

import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientDecoys;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Per-actor {@link LayeredAnimator} registry keyed by entity ID.
 *
 * <p>Synchronizes playback timestamps cleanly with {@link EngineClock#msPerTick(net.minecraft.world.level.Level)}
 * and {@link ClientHitFeedback} hitstop offsets, automatically prunes departed entities, and
 * bridges server cues/reactions into the generic L1-L5 animation layers.</p>
 */
public final class ActorAnimatorStore {
    private static final int MAX_ACTORS = 512;
    private static final double COMBO_RESET_MS = 2500.0;
    private static final Map<Integer, LayeredAnimator> ANIMATORS = new HashMap<>();
    private static final Map<Integer, ComboState> COMBOS = new HashMap<>();
    private static ClientLevel world;

    private static final class ComboState {
        int step;
        double lastSwingMs = -10_000.0;
    }

    private ActorAnimatorStore() {}

    /** Returns an existing animator or creates one with the given archetype. */
    public static LayeredAnimator getOrCreate(int actorId, RigSkeleton.Archetype archetype) {
        checkWorld();
        LayeredAnimator existing = ANIMATORS.get(actorId);
        if (existing != null && existing.archetype() == archetype) return existing;
        if (ANIMATORS.size() >= MAX_ACTORS && existing == null) {
            ANIMATORS.remove(ANIMATORS.keySet().iterator().next());
        }
        LayeredAnimator created = new LayeredAnimator(archetype);
        created.setNotifyListener((clip, notify, nowMs) -> onClientNotify(actorId, clip, notify));
        ANIMATORS.put(actorId, created);
        return created;
    }

    /** Returns an existing animator for {@code actorId}, or null if none is tracked. */
    public static LayeredAnimator get(int actorId) {
        checkWorld();
        return ANIMATORS.get(actorId);
    }

    public static Map<Integer, LayeredAnimator> all() {
        checkWorld();
        return Collections.unmodifiableMap(ANIMATORS);
    }

    public static Collection<Integer> trackedActorIds() {
        checkWorld();
        return ANIMATORS.keySet();
    }

    /**
     * Actor-local animation clock in milliseconds (pauses crisply during hitstop freeze windows
     * via {@link ClientHitFeedback#animationTicks(int, double)}).
     */
    public static double nowMs(int actorId) {
        double rawTicks = GpuSkillFx.visualTimeNanos() / 50_000_000.0;
        double adjustedTicks = actorId >= 0 ? ClientHitFeedback.animationTicks(actorId, rawTicks) : rawTicks;
        return adjustedTicks * 50.0;
    }

    /**
     * Starts or cleanly fades out Wither Skeleton's sustained 3s two-handed parry guard on L3
     * ({@code wither_skeleton/sidestep}) without locking L1 leg movement.
     */
    public static void setWitherParry(int actorId, boolean active) {
        if (actorId < 0) return;
        checkWorld();
        if (active) {
            LayeredAnimator anim = getOrCreate(actorId, RigSkeleton.Archetype.HUMANOID);
            AnimationClip guard = AnimationClipLibrary.get("wither_skeleton/sidestep");
            if (guard != null && !anim.isPlayingClip(guard.id())) {
                int[] colors = heroTrailColors("wither_skeleton");
                double now = nowMs(actorId);
                anim.playClip(guard, BoneMask.UPPER_BODY, now, 0.0, Double.POSITIVE_INFINITY,
                        0, colors[0], colors[1]);
            }
        } else {
            LayeredAnimator anim = ANIMATORS.get(actorId);
            if (anim != null) {
                anim.stopClip("wither_skeleton/sidestep", nowMs(actorId), LayeredAnimator.DEFAULT_L3_FADE_OUT_MS);
            }
        }
    }

    /**
     * Bridges an incoming server {@link Wire.Cue} onto the actor's {@link LayeredAnimator}
     * using exact server-tick millisecond sync and hero-appropriate clip resolution.
     */
    public static void onCue(Wire.Cue cue) {
        Minecraft mc = Minecraft.getInstance();
        ArenaCatalog.Snapshot snapshot = ArenaCatalog.clientSnapshot();
        if (mc.level == null || cue == null || !CueIds.valid(cue, snapshot)) return;
        checkWorld();

        int actorId = cue.actor();
        if (cue.phase() == Wire.CUE_CANCEL) {
            LayeredAnimator anim = ANIMATORS.get(actorId);
            if (anim != null) {
                // Keep Wither Skeleton's 3s sustained parry guard alive when its brief initial cast recovery ends!
                if (PlayerActions.witherParryActive(actorId) && anim.isPlayingClip("wither_skeleton/sidestep")) {
                    return;
                }
                anim.cancelSerial(cue.serial(), nowMs(actorId));
            }
            return;
        }
        if (cue.phase() != Wire.CUE_BASIC && cue.phase() != Wire.CUE_WINDUP
                && cue.phase() != Wire.CUE_CAST && cue.phase() != Wire.CUE_PROJECTILE) {
            return;
        }

        String hero = CueIds.hero(snapshot, cue.hero());
        if (hero == null || hero.isEmpty()) return;
        // Only auto-drive multi-joint opted-in humanoids and articulated spider rigs in P0;
        // other heroes keep their legacy animations untouched until opted in during P1!
        boolean multiHumanoid = MultiJointHumanoidRig.enabled(hero);
        boolean articulatedArachnid = "spider".equals(hero);
        if (!multiHumanoid && !articulatedArachnid) return;

        String skill = cue.skill() < 0 ? "" : CueIds.skill(snapshot, hero, cue.skill());
        if (skill == null) return;
        if ((cue.flags() & Wire.CUE_TERMINAL) != 0) return;

        boolean basic = cue.skill() < 0;
        boolean parryCounter = "wither_skeleton".equals(hero) && "parry_counter".equals(skill);
        var definition = basic
                ? ClientRoster.object(ClientRoster.hero(hero), "weapon")
                : ClientRoster.skill(hero, skill);
        FrameProfile frames = FrameProfile.of(definition);
        if (frames != null && "trigger".equals(frames.windupSource()) && !parryCounter) return;

        RigSkeleton.Archetype archetype = articulatedArachnid
                ? RigSkeleton.Archetype.ARACHNID
                : RigSkeleton.Archetype.HUMANOID;
        LayeredAnimator anim = getOrCreate(actorId, archetype);
        double nowMs = nowMs(actorId);

        // Basic attack release cues (CUE_CAST / CUE_PROJECTILE) confirm the already-running CUE_BASIC swing;
        // resync gently to the windup->strike boundary instead of restarting the swing from t=0!
        if (basic && (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_PROJECTILE)) {
            if (anim.isPlayingSerial(cue.serial()) && frames != null && frames.windupMs() > 0) {
                anim.resyncSerial(cue.serial(), nowMs, frames.windupMs());
            }
            return;
        }
        // Ignore projectile release cue for skills that already started on CUE_WINDUP / CUE_CAST
        if (!basic && cue.phase() == Wire.CUE_PROJECTILE) return;

        // Wither Skeleton W (sidestep): sustained 3s L3 parry guard driven via setWitherParry!
        if ("wither_skeleton".equals(hero) && "sidestep".equals(skill)) {
            setWitherParry(actorId, true);
            return;
        }
        // Wither Skeleton W riposte (parry_counter): drop parry guard immediately into explosive counter cleave!
        if (parryCounter) {
            anim.stopClip("wither_skeleton/sidestep", nowMs, 40.0);
        }

        // If CUE_CAST arrives for a skill whose CUE_WINDUP already started playing this serial,
        // keep the seamless windup->release->recovery timeline flowing instead of restarting from t=0!
        if (!basic && cue.phase() == Wire.CUE_CAST && anim.isPlayingSerial(cue.serial())) {
            if (frames != null && frames.windupMs() > 0) {
                anim.resyncSerial(cue.serial(), nowMs, frames.windupMs());
            }
            return;
        }

        // Compute exact millisecond start synchronized with serverTick & EngineClock.msPerTick(level)!
        double transitMs = Math.clamp(
                (mc.level.getGameTime() - cue.serverTick()) * EngineClock.msPerTick(mc.level),
                0.0, 180.0);
        double startMs = nowMs - transitMs;

        double cueDurationMs = Math.max(120.0, cue.duration() * EngineClock.msPerTick(mc.level));
        double targetDurationMs;
        double logicFreeAtMs;
        if (frames != null) {
            double windupMs = frames.windupMs();
            // Delayed area skills (edge, sentence, thaw, snare) carry their telegraph delay in CUE_WINDUP duration
            if (cue.phase() == Wire.CUE_WINDUP && "area".equals(frames.windupSource())) {
                windupMs = Math.max(windupMs, cueDurationMs);
            }
            double totalVisualMs = windupMs + frames.activeMs() + frames.animRecoveryMs();
            if (basic) {
                // Keep basic swings weighty and readable (clear windup -> strike -> follow-through)
                targetDurationMs = Math.min(Math.max(totalVisualMs, 520.0), Math.max(480.0, cueDurationMs * 1.15));
            } else {
                targetDurationMs = totalVisualMs > 80.0 ? Math.max(totalVisualMs, 580.0) : Math.max(cueDurationMs, 580.0);
            }
            logicFreeAtMs = startMs + windupMs + frames.activeMs() + frames.logicRecoveryMs();
        } else {
            targetDurationMs = cueDurationMs;
            logicFreeAtMs = startMs + cueDurationMs * 0.55;
        }

        // Resolve dedicated hero/skill clip (falling back cleanly to reusable templates)
        ClipChoice choice = resolveClip(actorId, hero, skill, nowMs);
        if (choice == null || choice.clip == null) return;

        anim.playClip(choice.clip, choice.maskOverride, startMs, targetDurationMs,
                logicFreeAtMs, cue.serial(), choice.coreRgb, choice.rimRgb);
    }

    /** Triggers an L2 directional hit-recoil flinch on {@code targetActorId}. */
    public static void onHitRecoil(int targetActorId, double worldDx, double worldDz, float strength) {
        LayeredAnimator anim = ANIMATORS.get(targetActorId);
        if (anim == null) {
            String targetHero = HeroAppearance.all().getOrDefault(targetActorId, ClientDecoys.decoyHero(targetActorId));
            if (MultiJointHumanoidRig.enabled(targetHero)) {
                anim = getOrCreate(targetActorId, RigSkeleton.Archetype.HUMANOID);
            } else if ("spider".equals(targetHero)) {
                anim = getOrCreate(targetActorId, RigSkeleton.Archetype.ARACHNID);
            } else {
                return;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        float localDx = (float) worldDx;
        float localDz = (float) worldDz;
        if (mc.level != null && mc.level.getEntity(targetActorId) instanceof LivingEntity living) {
            double yawRad = Math.toRadians(living.yBodyRot);
            double cos = Math.cos(yawRad);
            double sin = Math.sin(yawRad);
            // Project world hit vector into entity-local frame
            localDx = (float) (worldDx * cos + worldDz * sin);
            localDz = (float) (-worldDx * sin + worldDz * cos);
        }
        anim.triggerHitRecoil(localDx, localDz, strength, nowMs(targetActorId));
    }

    /** Drives L5 forced states (stun, knockup/airborne) from server control feedback. */
    public static void onControl(int targetActorId, String mechanic, double durationMs) {
        LayeredAnimator anim = ANIMATORS.get(targetActorId);
        if (anim == null || mechanic == null) return;
        double now = nowMs(targetActorId);
        if (durationMs <= 0.0) {
            anim.clearForcedState();
            return;
        }
        switch (mechanic) {
            case "stun", "suppression", "sleep" -> anim.setForcedState(LayeredAnimator.ForcedState.STUN, now, durationMs);
            case "airborne", "grab" -> anim.setForcedState(LayeredAnimator.ForcedState.KNOCKUP, now, durationMs);
            default -> { }
        }
    }

    /** Auto-prunes animators and handles zero-latency local movement cancel after {@code logicRecoveryMs}. */
    public static void tick(ClientLevel level) {
        if (level != world) {
            clear();
            world = level;
            return;
        }
        if (level == null || ANIMATORS.isEmpty()) return;
        ANIMATORS.keySet().removeIf(id -> {
            Entity entity = level.getEntity(id);
            return entity == null || entity.isRemoved();
        });
        COMBOS.keySet().removeIf(id -> !ANIMATORS.containsKey(id));

        // Zero-latency client-side 120ms cross-fade cancel when local player moves after logicRecoveryMs!
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            int localId = mc.player.getId();
            LayeredAnimator localAnim = ANIMATORS.get(localId);
            if (localAnim != null && localAnim.hasActiveSkillClip()) {
                boolean movingInput = mc.options.keyUp.isDown() || mc.options.keyDown.isDown()
                        || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                        || mc.options.keyJump.isDown();
                if (movingInput) {
                    localAnim.cancelForMovement(nowMs(localId));
                }
            }
        }
    }

    public static void clear() {
        ANIMATORS.clear();
        COMBOS.clear();
        world = Minecraft.getInstance().level;
    }

    public static void clear(int actorId) {
        ANIMATORS.remove(actorId);
        COMBOS.remove(actorId);
    }

    private static void checkWorld() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != world) {
            ANIMATORS.clear();
            COMBOS.clear();
            world = current;
        }
    }

    private record ClipChoice(AnimationClip clip, BoneMask maskOverride, int coreRgb, int rimRgb) {}

    private static ClipChoice resolveClip(int actorId, String hero, String skill, double nowMs) {
        int[] colors = heroTrailColors(hero);

        // 1. Check dedicated hero/skill clip first (e.g. wither_skeleton/edge, stray/fletch, spider/spool)
        if (!skill.isEmpty()) {
            AnimationClip exact = AnimationClipLibrary.get(hero + "/" + skill);
            if (exact != null) {
                return new ClipChoice(exact, null, colors[0], colors[1]);
            }
        }

        // 2. Hero basic attacks (3-hit flowing combo for wither_skeleton, dedicated attack clips for stray & spider)
        if (skill.isEmpty()) {
            if ("wither_skeleton".equals(hero)) {
                ComboState combo = COMBOS.computeIfAbsent(actorId, ignored -> new ComboState());
                if (nowMs - combo.lastSwingMs > COMBO_RESET_MS) {
                    combo.step = 0;
                }
                int idx = combo.step;
                combo.step = (combo.step + 1) % 3;
                combo.lastSwingMs = nowMs;
                AnimationClip comboClip = AnimationClipLibrary.get("wither_skeleton/attack_" + (idx + 1));
                if (comboClip != null) {
                    return new ClipChoice(comboClip, null, colors[0], colors[1]);
                }
                String tpl = idx == 2 ? "templates/overhead_slam" : "templates/sweep";
                return new ClipChoice(AnimationClipLibrary.get(tpl), BoneMask.FULL_BODY, colors[0], colors[1]);
            }
            AnimationClip heroBasic = AnimationClipLibrary.get(hero + "/attack");
            if (heroBasic != null) {
                return new ClipChoice(heroBasic, null, colors[0], colors[1]);
            }
        }

        // 3. Reusable template fallbacks
        if ("wither_skeleton".equals(hero)) {
            return switch (skill) {
                case "edge", "parry_counter" -> new ClipChoice(AnimationClipLibrary.get("templates/sweep"), BoneMask.FULL_BODY, colors[0], colors[1]);
                case "scabbard" -> new ClipChoice(AnimationClipLibrary.get("templates/thrust_charge"), BoneMask.FULL_BODY, colors[0], colors[1]);
                case "sentence" -> new ClipChoice(AnimationClipLibrary.get("templates/overhead_slam"), BoneMask.FULL_BODY, 0xFFF4C8, 0xFF3E18);
                case "sidestep" -> new ClipChoice(AnimationClipLibrary.get("templates/two_hand_channel"), BoneMask.UPPER_BODY, colors[0], colors[1]);
                default -> new ClipChoice(AnimationClipLibrary.get("templates/sweep"), BoneMask.FULL_BODY, colors[0], colors[1]);
            };
        }
        if ("stray".equals(hero)) {
            if (skill.isEmpty() || "fletch".equals(skill) || "snowshoe".equals(skill)) {
                return new ClipChoice(AnimationClipLibrary.get("templates/one_hand_cast"), BoneMask.UPPER_BODY, colors[0], colors[1]);
            }
            if ("iceblind".equals(skill) || "thaw".equals(skill)) {
                return new ClipChoice(AnimationClipLibrary.get("templates/two_hand_channel"), BoneMask.FULL_BODY, colors[0], colors[1]);
            }
            return new ClipChoice(AnimationClipLibrary.get("templates/one_hand_cast"), BoneMask.UPPER_BODY, colors[0], colors[1]);
        }
        if ("spider".equals(hero)) {
            if ("spool".equals(skill)) {
                return new ClipChoice(AnimationClipLibrary.get("templates/squash_flap"), BoneMask.ARACHNID_ABDOMEN, colors[0], colors[1]);
            }
            return new ClipChoice(AnimationClipLibrary.get("templates/quadruped_pounce"), BoneMask.FULL_BODY, colors[0], colors[1]);
        }
        return new ClipChoice(AnimationClipLibrary.get("templates/one_hand_cast"), null, colors[0], colors[1]);
    }

    private static int[] heroTrailColors(String hero) {
        return switch (hero) {
            case "wither_skeleton" -> new int[]{0xFFD898, 0xFF5A2A}; // Molten ember-orange core & rim
            case "stray" -> new int[]{0xE8FCFF, 0x48C8FF};           // Frost cyan-ice core & rim
            case "spider" -> new int[]{0xFFE8EE, 0xD62848};          // Crimson web core & rim
            default -> new int[]{0xFFFFFF, 0xA8C8FF};
        };
    }

    /** Executes lightweight client presentation cues from clip notifies (never gameplay logic!). */
    private static void onClientNotify(int actorId, AnimationClip clip, AnimationNotify notify) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(actorId);
        if (entity == null || entity.isInvisible() || entity.isSpectator()) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        String clipId = clip != null ? clip.id() : "";

        switch (notify.type()) {
            case AnimationNotify.DUST_PUFF -> {
                RigSocketRegistry.SocketTransform ground = RigSocketRegistry.get(actorId, RigSocketRegistry.GROUND, partial);
                Vec3 pos = ground != null ? ground.position() : entity.getPosition(partial);
                var particle = clipId.startsWith("stray/") ? ParticleTypes.SNOWFLAKE : ParticleTypes.CLOUD;
                for (int i = 0; i < 4; i++) {
                    double angle = i * (Math.PI * 0.5) + (actorId & 7) * 0.3;
                    mc.level.addParticle(particle,
                            pos.x + Math.cos(angle) * 0.25, pos.y + 0.08, pos.z + Math.sin(angle) * 0.25,
                            Math.cos(angle) * 0.04, 0.025, Math.sin(angle) * 0.04);
                }
            }
            case AnimationNotify.MUZZLE_FLASH, AnimationNotify.SOCKET_VFX -> {
                String socketName = notify.param("socket", RigSocketRegistry.WEAPON_TIP);
                RigSocketRegistry.SocketTransform sock = RigSocketRegistry.get(actorId, socketName, partial);
                Vec3 pos = sock != null ? sock.position() : entity.getPosition(partial).add(0, 1.1, 0);
                if (clipId.startsWith("wither_skeleton/")) {
                    for (int i = 0; i < 3; i++) {
                        double ang = i * (Math.PI * 2.0 / 3.0) + (actorId & 7);
                        mc.level.addParticle(ParticleTypes.FLAME, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.05, 0.04, Math.sin(ang) * 0.05);
                    }
                } else if (clipId.startsWith("stray/")) {
                    for (int i = 0; i < 3; i++) {
                        double ang = i * (Math.PI * 2.0 / 3.0);
                        mc.level.addParticle(ParticleTypes.SNOWFLAKE, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.04, 0.03, Math.sin(ang) * 0.04);
                    }
                } else if (clipId.startsWith("spider/")) {
                    mc.level.addParticle(ParticleTypes.WHITE_ASH, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
                } else {
                    mc.level.addParticle(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
                }
            }
            case AnimationNotify.SOUND_CUE -> {
                String cueName = notify.param("sound", "whoosh");
                if ("whoosh".equalsIgnoreCase(cueName)) {
                    mc.level.playLocalSound(entity.getX(), entity.getY(), entity.getZ(),
                            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.45F, 0.92F, false);
                }
            }
            default -> { }
        }
    }
}
