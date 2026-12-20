package dev.mobarena.fullmod.client.rig;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientDecoys;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.ClientHover;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.PillagerClient;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.DataJson;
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
    private static final Map<Integer, Double> WARRANT_UNTIL_MS = new HashMap<>();
    private static final Map<Integer, Double> SKELETON_SHOVE_UNTIL_MS = new HashMap<>();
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
     * Starts or cleanly fades out Wither Skeleton's timed two-handed parry guard on L3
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

    public static void clearSkeletonShove(int actorId) {
        if (SKELETON_SHOVE_UNTIL_MS.remove(actorId) != null) {
            LayeredAnimator anim = ANIMATORS.get(actorId);
            if (anim != null) {
                anim.stopClip("skeleton/shove", nowMs(actorId), 55.0);
            }
        }
    }

    /**
     * Binds {@code targetActorId}'s outstretched wrists together in front of their chest on L5
     * (used by Zombified Piglin's E {@code drag} on a confirmed pull).
     */
    public static void setBoundHands(int targetActorId, double durationMs) {
        if (targetActorId < 0) return;
        checkWorld();
        LayeredAnimator anim = ANIMATORS.get(targetActorId);
        if (anim == null) {
            String targetHero = HeroAppearance.all().getOrDefault(targetActorId, ClientDecoys.decoyHero(targetActorId));
            if (MultiJointHumanoidRig.enabled(targetHero)) {
                anim = getOrCreate(targetActorId, RigSkeleton.Archetype.HUMANOID);
            } else {
                return;
            }
        }
        if (anim.archetype() != RigSkeleton.Archetype.HUMANOID) return;
        double now = nowMs(targetActorId);
        if (durationMs <= 0.0) {
            anim.clearForcedState();
        } else {
            anim.setForcedState(LayeredAnimator.ForcedState.BOUND_HANDS, now, durationMs);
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
            if (cue.serial() == 0) {
                WARRANT_UNTIL_MS.remove(actorId);
                SKELETON_SHOVE_UNTIL_MS.remove(actorId);
            }
            LayeredAnimator anim = ANIMATORS.get(actorId);
            if (anim != null) {
                double now = nowMs(actorId);
                // Preserve the remaining parry guard when the brief cast recovery ends.
                if (PlayerActions.witherParryActive(actorId) && anim.isPlayingClip("wither_skeleton/sidestep")) {
                    return;
                }
                // The blood field continues after the opening cast recovery.
                if (cue.serial() != 0 && anim.isPlayingClip("zombified_piglin/warrant")
                        && now < WARRANT_UNTIL_MS.getOrDefault(actorId, 0.0)) {
                    return;
                }
                // The initial cast recovery can end while Skeleton's block is still armed.
                if (cue.serial() != 0 && anim.isPlayingClip("skeleton/shove")
                        && now < SKELETON_SHOVE_UNTIL_MS.getOrDefault(actorId, 0.0)) {
                    return;
                }
                anim.cancelSerial(cue.serial(), now);
            }
            return;
        }
        if (cue.phase() == Wire.CUE_IMPACT) {
            // Windup only extends the arm. Switch to a braced haul exactly once, on a confirmed pull.
            LayeredAnimator actor = ANIMATORS.get(actorId);
            if (actor == null || cue.skill() < 0) return;
            String owner = CueIds.hero(snapshot, cue.hero());
            if (!"warden".equals(owner) && !"zombified_piglin".equals(owner)) return;
            String id = CueIds.skill(snapshot, owner, cue.skill());
            boolean chain = "zombified_piglin".equals(owner) && "drag".equals(id) && (cue.flags() & Wire.CUE_EMPOWERED) != 0;
            boolean echo = "warden".equals(owner) && "pursue".equals(id) && ((cue.flags() >>> 3) & 3) >= 2;
            if ((!echo && !chain) || !actor.isPlayingClip(owner + "/" + id)) return;
            AnimationClip pull = AnimationClipLibrary.get(owner + "/" + id + "_pull");
            if (pull != null) {
                int[] colors = heroTrailColors(owner);
                double start = nowMs(actorId);
                actor.playClip(pull, null, start, pull.durationMs(), start + 180,
                        cue.serial(), colors[0], colors[1]);
            }
            return;
        }
        if (cue.phase() != Wire.CUE_BASIC && cue.phase() != Wire.CUE_WINDUP
                && cue.phase() != Wire.CUE_CAST && cue.phase() != Wire.CUE_PROJECTILE
                && cue.phase() != Wire.CUE_FIELD_END && cue.phase() != Wire.CUE_FIELD_START) {
            return;
        }

        String hero = CueIds.hero(snapshot, cue.hero());
        if (hero == null || hero.isEmpty()) return;
        RigSkeleton.Archetype archetype = RigSkeleton.archetypeFor(hero);
        if (archetype == null) return;

        String skill = cue.skill() < 0 ? "" : CueIds.skill(snapshot, hero, cue.skill());
        if (skill == null) return;
        if (cue.phase() == Wire.CUE_FIELD_START) {
            // This automatic vent has no cast cue. Use L3 so the active furnace channel on L4
            // keeps its four pulses, even when the heat cap is reached during a breath.
            if ("blaze".equals(hero) && "cage".equals(skill)) {
                AnimationClip vent = AnimationClipLibrary.get("blaze/cage");
                if (vent != null) {
                    LayeredAnimator actor = getOrCreate(actorId, archetype);
                    actor.setHero(hero);
                    actor.playClip(vent, null, nowMs(actorId), vent.durationMs(), Double.POSITIVE_INFINITY,
                            cue.serial(), 0xFF7516, 0xFFE880);
                }
                return;
            }
            // A released charge may immediately telegraph a delayed impact with a second WINDUP.
            // FIELD_START precedes that cue even for a viewer rejoining mid-telegraph.
            if (ClientRoster.skill(hero, skill).has("charge")) {
                LayeredAnimator actor = getOrCreate(actorId, archetype);
                actor.setHero(hero);
                actor.markDeployed(cue.serial());
            }
            return;
        }
        if (cue.phase() == Wire.CUE_FIELD_END) {
            LayeredAnimator actor = ANIMATORS.get(actorId);
            // The server closes this lock after the last paid shot or on interruption.
            if (actor != null && "piglin".equals(hero) && "payout".equals(skill)
                    && actor.isPlayingSerial(cue.serial())) {
                actor.stopClip("piglin/payout", nowMs(actorId), 90.0);
            }
            if (actor != null && ClientRoster.skill(hero, skill).has("channel")) {
                actor.endChannel(cue.serial(), nowMs(actorId));
            }
            if ("zombified_piglin".equals(hero) && "warrant".equals(skill)) {
                WARRANT_UNTIL_MS.remove(actorId);
                LayeredAnimator anim = ANIMATORS.get(actorId);
                if (anim != null) {
                    anim.stopClip("zombified_piglin/warrant", nowMs(actorId), LayeredAnimator.DEFAULT_L3_FADE_OUT_MS);
                }
            }
            // An uninterrupted Riptide finishes its knee plant after the travelling field closes.
            return;
        }
        if ((cue.flags() & Wire.CUE_TERMINAL) != 0) {
            if ("drowned".equals(hero) && "riptide".equals(skill)) {
                LayeredAnimator anim = ANIMATORS.get(actorId);
                if (anim != null && anim.isPlayingSerial(cue.serial())) {
                    anim.stopClip("drowned/riptide", nowMs(actorId), 120.0);
                }
            }
            return;
        }

        boolean basic = cue.skill() < 0;
        boolean parryCounter = "wither_skeleton".equals(hero) && "parry_counter".equals(skill);
        boolean skeletonCounter = "skeleton".equals(hero) && "skeleton_counter_v9".equals(skill);
        boolean pillagerSalvo = "pillager".equals(hero) && "curtain_salvo".equals(skill);
        var definition = basic
                ? ClientRoster.object(ClientRoster.hero(hero), "weapon")
                : ClientRoster.skill(hero, skill);
        FrameProfile frames = FrameProfile.of(definition);
        if (frames != null && "trigger".equals(frames.windupSource()) && !parryCounter && !skeletonCounter) return;

        LayeredAnimator anim = getOrCreate(actorId, archetype);
        anim.setHero("ender_dragon".equals(hero) && !ClientHover.active(actorId) ? "ender_dragon_grounded" : hero);
        double nowMs = nowMs(actorId);

        // Basic attack release cues (CUE_CAST / CUE_PROJECTILE) confirm the already-running CUE_BASIC swing;
        // resync gently to the clip-local windup->strike boundary instead of restarting or snapping!
        if (basic && (cue.phase() == Wire.CUE_CAST || cue.phase() == Wire.CUE_PROJECTILE)) {
            if (anim.isPlayingSerial(cue.serial())) {
                anim.resyncBasicStrike(cue.serial(), nowMs);
            }
            return;
        }
        // Pillager R (curtain_salvo): L1 enters crouched mortar brace on deploy (CUE_CAST),
        // and each fired shell (CUE_PROJECTILE) plays a crisp 480ms breech recoil on L3!
        if (pillagerSalvo) {
            if (cue.phase() != Wire.CUE_PROJECTILE) return;
            AnimationClip salvoShot = AnimationClipLibrary.get("pillager/curtain_salvo");
            if (salvoShot != null) {
                int[] colors = heroTrailColors("pillager");
                anim.playClip(salvoShot, BoneMask.UPPER_BODY, nowMs, 480.0, Double.POSITIVE_INFINITY,
                        cue.serial(), colors[0], colors[1]);
            }
            return;
        }
        // Ignore projectile release cue for skills that already started on CUE_WINDUP / CUE_CAST
        if (!basic && cue.phase() == Wire.CUE_PROJECTILE) return;

        // The actual shield start/end packets own the parry guard.
        if ("wither_skeleton".equals(hero) && "sidestep".equals(skill)) {
            if (cue.phase() == Wire.CUE_CAST && PlayerActions.witherParryActive(actorId))
                setWitherParry(actorId, true);
            return;
        }
        // Wither Skeleton W riposte (parry_counter): drop parry guard immediately into explosive counter cleave!
        if (parryCounter) {
            anim.stopClip("wither_skeleton/sidestep", nowMs, 40.0);
        }
        // Skeleton W counter-arrow (skeleton_counter_v9): snap out of bow shield into instant counter shot!
        if (skeletonCounter) {
            SKELETON_SHOVE_UNTIL_MS.remove(actorId);
            anim.stopClip("skeleton/shove", nowMs, 35.0);
        }

        double transitMs = Math.clamp(
                (MatchClient.gameTime(mc.level.getGameTime()) - cue.serverTick()) * EngineClock.msPerTick(mc.level),
                0.0, 180.0);
        double startMs = nowMs - transitMs;
        double cueDurationMs = Math.max(1.0, cue.duration() * EngineClock.msPerTick(mc.level));
        boolean chargedSkill = !basic && definition.has("charge");
        String chargingId = chargedSkill ? hero + "/" + skill + "_charge" : "";
        if (chargedSkill && cue.phase() == Wire.CUE_WINDUP && !anim.alreadyDeployed(cue.serial())) {
            AnimationClip charging = AnimationClipLibrary.get(chargingId);
            if (charging != null) {
                int[] colors = heroTrailColors(hero);
                double fullMs = ClientRoster.number(ClientRoster.object(definition, "charge"), "maxTicks", 40)
                        * EngineClock.LEGACY_MS_PER_TICK;
                double began = startMs - Math.max(0, fullMs - cueDurationMs);
                anim.playClip(charging, null, began, fullMs, Double.POSITIVE_INFINITY,
                        cue.serial(), colors[0], colors[1]);
            }
            return;
        }
        boolean releasingCharge = chargedSkill && anim.isPlayingClip(chargingId);
        if (releasingCharge) anim.stopClip(chargingId, nowMs, 80.0);

        // The coil and the spin share a serial, but their durations and loop modes differ.
        if ("zombified_piglin".equals(hero) && "warrant".equals(skill)) {
            boolean coil = cue.phase() == Wire.CUE_WINDUP;
            AnimationClip motion = AnimationClipLibrary.get(coil ? "zombified_piglin/warrant_coil" : "zombified_piglin/warrant");
            if (motion != null) {
                int[] colors = heroTrailColors(hero);
                if (!coil) {
                    double duration = ClientRoster.number(ClientRoster.object(definition, "area"), "duration", 80);
                    WARRANT_UNTIL_MS.put(actorId, startMs + duration * EngineClock.LEGACY_MS_PER_TICK);
                }
                anim.playClip(motion, BoneMask.UPPER_BODY, startMs, coil ? cueDurationMs : 0.0, Double.POSITIVE_INFINITY,
                        cue.serial(), colors[0], colors[1]);
            }
            return;
        }

        // If CUE_CAST arrives for a skill whose CUE_WINDUP already started playing this serial,
        // keep the seamless windup->release->recovery timeline flowing instead of restarting from t=0!
        if (!basic && !releasingCharge && cue.phase() == Wire.CUE_CAST && anim.isPlayingSerial(cue.serial())) {
            // This cast marks an actual landing. The ordinary 50 ms command windup
            // is unrelated to the half-second flight and must not rewind the jump.
            if ("mutant_zombie".equals(hero) && "carrion".equals(skill)) {
                var chain = ClientRoster.object(ClientRoster.object(definition, "v9"), "jumpChain");
                anim.resyncSerial(cue.serial(), nowMs, ClientRoster.number(chain, "jumpTicks", 10) * EngineClock.LEGACY_MS_PER_TICK);
                return;
            }
            if ("slime".equals(hero) && "quiver".equals(skill)) {
                var split = ClientRoster.object(ClientRoster.object(definition, "v9"), "splitSlam");
                anim.resyncSerial(cue.serial(), nowMs, ClientRoster.number(split, "jumpTicks", 10) * EngineClock.LEGACY_MS_PER_TICK);
                return;
            }
            if (frames != null && frames.windupMs() > 0 && !definition.has("channel")) {
                anim.resyncSerial(cue.serial(), nowMs, frames.windupMs());
            }
            return;
        }

        // Shield durations are authored at 20 Hz, independent of the engine tick rate.
        if ("skeleton".equals(hero) && "shove".equals(skill)) {
            AnimationClip shove = AnimationClipLibrary.get("skeleton/shove");
            if (shove != null) {
                int guardTicks = 18;
                for (var row : DataJson.array(definition, "effects")) {
                    var effect = row.getAsJsonObject();
                    if ("damage_block".equals(DataJson.str(effect, "shieldType", ""))) {
                        guardTicks = DataJson.integer(effect, "duration", guardTicks);
                        break;
                    }
                }
                double guardMs = guardTicks * EngineClock.LEGACY_MS_PER_TICK;
                int[] colors = heroTrailColors("skeleton");
                SKELETON_SHOVE_UNTIL_MS.put(actorId, startMs + guardMs);
                anim.playClip(shove, BoneMask.UPPER_BODY, startMs, guardMs, Double.POSITIVE_INFINITY,
                        cue.serial(), colors[0], colors[1]);
            }
            return;
        }

        ClipChoice choice = resolveClip(actorId, hero, skill, cue.flags(), nowMs);
        if (choice == null || choice.clip == null) return;
        ActionProfile profile = choice.clip.profile();
        if (basic && frames != null) {
            var timing = BasicAttackTiming.ofEngine(cue.duration(), ClientRoster.ranged(hero, cue.actor()), definition,
                    (cue.flags() & Wire.CUE_EMPOWERED) != 0);
            double step = EngineClock.msPerTick(mc.level);
            double strike = timing.windupTicks() * step;
            double duration = strike + timing.visualRecoveryTicks() * step;
            double unlocked = Math.min(duration, strike + frames.activeMs() + frames.logicRecoveryMs());
            anim.playBasic(choice.clip, choice.maskOverride, startMs, strike, duration,
                    startMs + unlocked, cue.serial(), choice.coreRgb, choice.rimRgb);
            return;
        }
        if (profile != null && !profile.eventDriven()) {
            // This pose is already authored on the server's reaction clock. The area delay
            // and its dash run concurrently. Scaling it by their sum delays the landing.
            // Do not replay the draw on a held shot. The charge already ended on its braced pose.
            if (releasingCharge && "parched/q".equals(choice.clip.id())) startMs -= profile.contactMs();
            anim.playClip(choice.clip, choice.maskOverride, startMs, choice.clip.durationMs(),
                    startMs + profile.logicFreeAtMs(), cue.serial(), choice.coreRgb, choice.rimRgb);
            return;
        }

        cueDurationMs = Math.max(120.0, cueDurationMs);
        double targetDurationMs;
        double logicFreeAtMs;
        if (frames != null) {
            double windupMs = frames.windupMs();
            // Delayed area skills (edge, sentence, thaw, snare, palisade, carrion, rend) carry telegraph delay in CUE_WINDUP duration
            if (cue.phase() == Wire.CUE_WINDUP && "area".equals(frames.windupSource())) {
                windupMs = Math.max(windupMs, cueDurationMs);
            }
            double totalVisualMs = windupMs + frames.activeMs() + frames.animRecoveryMs();
            targetDurationMs = totalVisualMs > 80.0 ? Math.max(totalVisualMs, 580.0) : Math.max(cueDurationMs, 580.0);
            logicFreeAtMs = startMs + windupMs + frames.activeMs() + frames.logicRecoveryMs();
        } else {
            targetDurationMs = cueDurationMs;
            logicFreeAtMs = startMs + cueDurationMs * 0.55;
        }

        // Native channels, loops and compound animations follow their own stop events.
        // Unprofiled resource packs also retain their original playback rules.
        if (basic && choice.clip.layer() == LayeredAnimator.L3_UPPER_SKILL) {
            // A stride may blend the legs back to locomotion without truncating the upper-body swing.
            logicFreeAtMs = Double.POSITIVE_INFINITY;
        } else if ("cave_spider/burrow".equals(choice.clip.id()) || "zombie/ironhide".equals(choice.clip.id())) {
            // Sprinting is expected here. A real attack can still replace this L3 clip.
            targetDurationMs = choice.clip.durationMs();
            logicFreeAtMs = Double.POSITIVE_INFINITY;
        } else if ("creeper/leap".equals(choice.clip.id())) {
            // Let the powder tank open through the first pulse even while running.
            targetDurationMs = choice.clip.durationMs();
            logicFreeAtMs = startMs + 370;
        } else if (travelClip(choice.clip.id())) {
            // Held movement keys may resume before the authored landing. Keep the takeoff,
            // strike and landing aligned to world motion without extending the input lock.
            targetDurationMs = choice.clip.durationMs();
            logicFreeAtMs = startMs + targetDurationMs - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS;
        } else if ("piglin".equals(hero) && "payout".equals(skill)) {
            // Muzzle pulses are authored at 250, 400, 550, 700 and 850 ms.
            targetDurationMs = choice.clip.durationMs();
            logicFreeAtMs = Double.POSITIVE_INFINITY;
        } else if (chargedSkill) {
            targetDurationMs = choice.clip.durationMs();
            var runtime = dev.mobarena.fullmod.client.ClientRegions.definition(actorId, cue.serial());
            int ticks = PlayerActions.chargedTravelTicks(definition, runtime, frames, cueDurationMs);
            if (ticks > 0) targetDurationMs = ticks * EngineClock.LEGACY_MS_PER_TICK;
            logicFreeAtMs = startMs + (ticks > 0 ? targetDurationMs
                    : Math.max(0.0, targetDurationMs - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS));
        } else if (!basic && definition.has("channel")) {
            var channel = ClientRoster.object(definition, "channel");
            double durationMs = ClientRoster.number(channel, "durationTicks", 0) * EngineClock.LEGACY_MS_PER_TICK;
            targetDurationMs = Math.max(durationMs, choice.clip.durationMs());
            logicFreeAtMs = startMs + durationMs;
        } else if (("magma_cube".equals(hero) && ("splash".equals(skill) || "spring".equals(skill)))
                || ("mutant_zombie".equals(hero) && "carrion".equals(skill))) {
            // Two alternating blows and jump landings extend beyond the input lock.
            // Only the visual layer tracks this longer recovery.
            targetDurationMs = choice.clip.durationMs();
            logicFreeAtMs = startMs + targetDurationMs - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS;
        } else if ("bee".equals(hero) && "sting".equals(skill)) {
            targetDurationMs = 900.0;
            logicFreeAtMs = startMs + 550.0;
        } else if ((("iron_golem".equals(hero) || "ravager".equals(hero)) && "watch".equals(skill))
                || ("blaze".equals(hero) && "salvo".equals(skill))
                || ("wither".equals(hero) && "storm".equals(skill))) {
            targetDurationMs = Math.max(targetDurationMs, choice.clip.durationMs());
            logicFreeAtMs = startMs + targetDurationMs - LayeredAnimator.DEFAULT_L4_FADE_OUT_MS;
        }

        anim.playClip(choice.clip, choice.maskOverride, startMs, targetDurationMs,
                logicFreeAtMs, cue.serial(), choice.coreRgb, choice.rimRgb);
    }

    private static boolean travelClip(String id) {
        return switch (id) {
            case "drowned/riptide", "drowned/shore",
                 "slime/body_slam", "slime/quiver", "spider/pounce", "spider_jockey/draw",
                 "piglin/bargain_pearl", "piglin_brute/stride",
                 "phantom/climb", "bee/wingbeat", "ender_dragon/sweep",
                 "camel_husk/q", "camel_husk/r", "zombie_horse/w", "hoglin/e", "zoglin/e",
                 "vex/q", "vex/r", "creaking/e", "endermite/r", "endermite/w",
                 "breeze/w", "breeze/e", "illusioner/e" -> true;
            default -> false;
        };
    }

    /** Triggers an L2 directional hit-recoil flinch on {@code targetActorId}. */
    public static void onHitRecoil(int targetActorId, double worldDx, double worldDz, float strength) {
        LayeredAnimator anim = ANIMATORS.get(targetActorId);
        if (anim == null) {
            String targetHero = HeroAppearance.all().getOrDefault(targetActorId, ClientDecoys.decoyHero(targetActorId));
            RigSkeleton.Archetype type = RigSkeleton.archetypeFor(targetHero);
            if (type == null) return;
            anim = getOrCreate(targetActorId, type);
            anim.setHero(targetHero);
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
        if (level == null || ANIMATORS.isEmpty() || MatchClient.paused()) return;
        ANIMATORS.keySet().removeIf(id -> {
            Entity entity = level.getEntity(id);
            return entity == null || entity.isRemoved();
        });
        COMBOS.keySet().removeIf(id -> !ANIMATORS.containsKey(id));
        WARRANT_UNTIL_MS.entrySet().removeIf(entry -> {
            int id = entry.getKey();
            LayeredAnimator anim = ANIMATORS.get(id);
            if (anim == null) return true;
            double now = nowMs(id);
            if (now >= entry.getValue()) {
                anim.stopClip("zombified_piglin/warrant", now, LayeredAnimator.DEFAULT_L3_FADE_OUT_MS);
                return true;
            }
            return false;
        });
        SKELETON_SHOVE_UNTIL_MS.entrySet().removeIf(entry -> {
            int id = entry.getKey();
            LayeredAnimator anim = ANIMATORS.get(id);
            if (anim == null) return true;
            double now = nowMs(id);
            if (now >= entry.getValue()) {
                anim.stopClip("skeleton/shove", now, LayeredAnimator.DEFAULT_L3_FADE_OUT_MS);
                return true;
            }
            return false;
        });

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
        WARRANT_UNTIL_MS.clear();
        SKELETON_SHOVE_UNTIL_MS.clear();
        world = Minecraft.getInstance().level;
    }

    public static void clear(int actorId) {
        ANIMATORS.remove(actorId);
        COMBOS.remove(actorId);
        WARRANT_UNTIL_MS.remove(actorId);
        SKELETON_SHOVE_UNTIL_MS.remove(actorId);
    }

    private static void checkWorld() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != world) {
            ANIMATORS.clear();
            COMBOS.clear();
            WARRANT_UNTIL_MS.clear();
            SKELETON_SHOVE_UNTIL_MS.clear();
            world = current;
        }
    }

    private record ClipChoice(AnimationClip clip, BoneMask maskOverride, int coreRgb, int rimRgb) {}

    private static ClipChoice resolveClip(int actorId, String hero, String skill, int cueFlags, double nowMs) {
        int[] colors = heroTrailColors(hero);

        // 1. Check dedicated hero/skill clip first (e.g. wither_skeleton/edge, skeleton/shaft, pillager/quick_slide)
        if (!skill.isEmpty()) {
            // The glide cue precedes the form switch. An airborne dragon is about to land.
            if ("ender_dragon".equals(hero) && "glide".equals(skill) && ClientHover.active(actorId)) {
                AnimationClip landing = AnimationClipLibrary.get("ender_dragon/landing");
                if (landing != null) return new ClipChoice(landing, null, colors[0], colors[1]);
            }
            AnimationClip exact = AnimationClipLibrary.get(hero + "/" + skill);
            if (exact != null) {
                return new ClipChoice(exact, null, colors[0], colors[1]);
            }
        }

        // 2. Hero basic attacks (combos for melee fighters, 4th-chamber finale for pillager, dedicated clips for archers/spider)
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
            if ("ender_dragon".equals(hero) && !ClientHover.active(actorId)) {
                AnimationClip grounded = AnimationClipLibrary.get("ender_dragon/landed_attack");
                if (grounded != null) return new ClipChoice(grounded, null, colors[0], colors[1]);
            }
            if (AnimationClipLibrary.all().containsKey(hero + "/attack_1")) {
                ComboState combo = COMBOS.computeIfAbsent(actorId, ignored -> new ComboState());
                if (nowMs - combo.lastSwingMs > COMBO_RESET_MS) {
                    combo.step = 0;
                }
                int idx = combo.step;
                combo.step = (combo.step + 1) % 2;
                combo.lastSwingMs = nowMs;
                AnimationClip comboClip = AnimationClipLibrary.get(hero + "/attack_" + (idx + 1));
                if (comboClip != null) {
                    return new ClipChoice(comboClip, null, colors[0], colors[1]);
                }
            }
            if ("pillager".equals(hero)) {
                PillagerClient.AmmoView ammo = PillagerClient.ammoView(actorId);
                boolean finale = (cueFlags & (Wire.CUE_EMPOWERED | 256)) != 0
                        || PlayerActions.shotEmpowered(actorId)
                        || (ammo != null && !ammo.salvo() && ammo.remaining() <= 1);
                AnimationClip pillagerBasic = AnimationClipLibrary.get(finale ? "pillager/attack_finale" : "pillager/attack");
                if (pillagerBasic != null) {
                    return new ClipChoice(pillagerBasic, null, colors[0], colors[1]);
                }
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
        if (!MultiJointHumanoidRig.enabled(hero)) return null;
        return new ClipChoice(AnimationClipLibrary.get("templates/one_hand_cast"), null, colors[0], colors[1]);
    }

    private static int[] heroTrailColors(String hero) {
        return switch (hero) {
            case "wither_skeleton" -> new int[]{0xFFD898, 0xFF5A2A};   // Molten ember-orange core & rim
            case "stray" -> new int[]{0xE8FCFF, 0x48C8FF};             // Frost cyan-ice core & rim
            case "spider" -> new int[]{0xFFE8EE, 0xD62848};            // Crimson web core & rim
            case "skeleton" -> new int[]{0xE8FFF8, 0x72F0D2};          // Pale bone-white & soul-emerald
            case "zombie" -> new int[]{0x8CFF4A, 0xB81822};            // Toxic rot-green & dried blood-red
            case "drowned" -> new int[]{0xE6FFFF, 0x1CE8FF};           // Seafoam white & abyssal prismarine cyan
            case "zombified_piglin" -> new int[]{0xFFE6A8, 0xE83238};  // Molten gold & Nether blood-crimson
            case "enderman" -> new int[]{0xF7B8FF, 0xD038FF};          // Bright violet & deep void magenta
            case "pillager" -> new int[]{0xFFE6A4, 0xE63848};          // Gunpowder brass-gold & ominous crimson
            case "piglin", "piglin_brute" -> new int[]{0xFFECB1, 0xC66522};
            case "warden" -> new int[]{0xB6FFF3, 0x09888C};
            case "mutant_zombie" -> new int[]{0xFFF5C0, 0x82973A};
            case "skeleton_horse_rider" -> new int[]{0xD8FCFF, 0x438BCC};
            case "spider_jockey" -> new int[]{0xFFF2FF, 0xA64CEB};
            case "iron_golem" -> new int[]{0xFFF4D7, 0x908275};
            case "vindicator" -> new int[]{0xDCEDF4, 0xBB2639};
            case "vex" -> new int[]{0xB3E9FF, 0xD43959};
            default -> new int[]{0xFFFFFF, 0xA8C8FF};
        };
    }

    /** Executes lightweight client presentation cues from clip notifies (never gameplay logic!). */
    private static void onClientNotify(int actorId, AnimationClip clip, AnimationNotify notify) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity entity = mc.level.getEntity(actorId);
        if (entity == null || entity.isSpectator()) return;
        // Socket particles and sounds have the same visibility as the actor, including
        // allied reveal rules. Recheck on emission because sight can change mid-clip.
        if (entity instanceof LivingEntity living) {
            if (!CombatVisibility.entity(mc, living)) return;
        } else if (entity.isInvisible() || !CombatVisibility.region(mc, entity.position())) return;
        float partial = MatchClient.paused() ? 0 : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        String clipId = clip != null ? clip.id() : "";

        switch (notify.type()) {
            case AnimationNotify.DUST_PUFF -> {
                RigSocketRegistry.SocketTransform ground = RigSocketRegistry.get(actorId, RigSocketRegistry.GROUND, partial);
                Vec3 pos = ground != null ? ground.position() : entity.getPosition(partial);
                var particle = clipId.startsWith("stray/") ? ParticleTypes.SNOWFLAKE
                        : clipId.startsWith("zombie_horse/") ? ParticleTypes.SOUL
                        : clipId.startsWith("zoglin/") ? ParticleTypes.ASH
                        : clipId.startsWith("creaking/") ? ParticleTypes.PALE_OAK_LEAVES
                        : clipId.startsWith("drowned/") ? ParticleTypes.SPLASH
                        : clipId.startsWith("enderman/") ? ParticleTypes.PORTAL
                        : clipId.startsWith("pillager/") ? ParticleTypes.CAMPFIRE_COSY_SMOKE
                        : ParticleTypes.CLOUD;
                for (int i = 0; i < 4; i++) {
                    double angle = i * (Math.PI * 0.5) + (actorId & 7) * 0.3;
                    mc.level.addParticle(particle,
                            pos.x + Math.cos(angle) * 0.25, pos.y + 0.08, pos.z + Math.sin(angle) * 0.25,
                            Math.cos(angle) * 0.04, 0.025, Math.sin(angle) * 0.04);
                }
                if (clipId.startsWith("pillager/quick_slide")) {
                    mc.level.addParticle(ParticleTypes.LAVA, pos.x, pos.y + 0.12, pos.z, 0.0, 0.03, 0.0);
                }
            }
            case AnimationNotify.MUZZLE_FLASH, AnimationNotify.SOCKET_VFX -> {
                String socketName = notify.param("socket", RigSocketRegistry.WEAPON_TIP);
                RigSocketRegistry.SocketTransform sock = RigSocketRegistry.get(actorId, socketName, partial);
                Vec3 pos = sock != null ? sock.position() : entity.getPosition(partial).add(0, 1.1, 0);
                if (clipId.startsWith("wither_skeleton/") || clipId.startsWith("zombified_piglin/")) {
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
                } else if (clipId.startsWith("skeleton/")) {
                    for (int i = 0; i < 3; i++) {
                        double ang = i * (Math.PI * 2.0 / 3.0);
                        mc.level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.035, 0.025, Math.sin(ang) * 0.035);
                    }
                } else if (clipId.startsWith("drowned/")) {
                    for (int i = 0; i < 4; i++) {
                        double ang = i * (Math.PI * 0.5);
                        mc.level.addParticle(ParticleTypes.SPLASH, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.06, 0.04, Math.sin(ang) * 0.06);
                    }
                } else if (clipId.startsWith("enderman/")) {
                    for (int i = 0; i < 4; i++) {
                        double ang = i * (Math.PI * 0.5);
                        mc.level.addParticle(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.05, 0.03, Math.sin(ang) * 0.05);
                    }
                } else if (clipId.startsWith("pillager/")) {
                    for (int i = 0; i < 3; i++) {
                        double ang = i * (Math.PI * 2.0 / 3.0);
                        mc.level.addParticle(ParticleTypes.SMOKE, pos.x, pos.y, pos.z,
                                Math.cos(ang) * 0.05, 0.035, Math.sin(ang) * 0.05);
                    }
                    mc.level.addParticle(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 0.0, 0.02, 0.0);
                } else if (clipId.equals("cave_spider/burrow")) {
                    mc.level.addParticle(ParticleTypes.ITEM_SLIME, pos.x, pos.y, pos.z, 0, .02, 0);
                } else if (clipId.startsWith("spider/")) {
                    mc.level.addParticle(ParticleTypes.WHITE_ASH, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
                } else {
                    var mote = clipId.startsWith("endermite/") ? ParticleTypes.PORTAL
                            : clipId.startsWith("witch/") ? ParticleTypes.WITCH
                            : clipId.startsWith("bogged/") ? ParticleTypes.SPORE_BLOSSOM_AIR
                            : clipId.startsWith("ender_dragon/") ? ParticleTypes.REVERSE_PORTAL
                            : clipId.startsWith("charged_creeper/") ? ParticleTypes.ELECTRIC_SPARK
                            : clipId.startsWith("creeper/") ? ParticleTypes.SMOKE
                            : clipId.startsWith("parched/") ? ParticleTypes.WAX_ON
                            : clipId.startsWith("breeze/") ? ParticleTypes.CLOUD
                            : clipId.startsWith("illusioner/") ? ParticleTypes.ENCHANT
                            : clipId.startsWith("zombie_villager/") ? ParticleTypes.HAPPY_VILLAGER
                            : clipId.startsWith("zombie_nautilus/") ? ParticleTypes.SPLASH
                            : clipId.startsWith("shulker/") ? ParticleTypes.END_ROD
                            : clipId.startsWith("creaking/") ? ParticleTypes.PALE_OAK_LEAVES
                            : ParticleTypes.CRIT;
                    mc.level.addParticle(mote, pos.x, pos.y, pos.z, 0.0, 0.03, 0.0);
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
