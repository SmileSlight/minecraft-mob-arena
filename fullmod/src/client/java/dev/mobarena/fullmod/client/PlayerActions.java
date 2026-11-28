package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.FrameProfile;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import dev.mobarena.fullmod.visual.SkeletonVisuals;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Semantic cues start local frame-clock clips; animation cannot create attacks or movement. */
public final class PlayerActions {
    /** Authoritative clip view: elapsed phase 0..1, before windup pose remapping. */
    public record ActionView(String hero, String skill, float phase, boolean windup, float weight, int serial,
                             FrameProfile frames, float exitWeight) {}
    /** One server-accepted ordinary attack; released is latched only by its matching CAST/PROJECTILE cue. */
    public record BasicView(String hero, int serial, float windupProgress, boolean released,
                            float recoveryProgress, float impulse, float weight, float authoredPhase) {}
    private record Clip(String hero, String skill, String profile, double start, int duration,
                        int serial, float power, boolean windup, boolean empowered, boolean staged, boolean contactRelease, long cueTick,
                        List<Keyframe> keyframes, BonePose entry, Vec3 direction, LivingEntity owner, FrameProfile frames) {}
    private record Keyframe(float time, BonePose pose) {}
    private record BasicCycle(Clip clip, BasicAttackTiming timing, double releasedAt) {}
    private record PoseExit(Clip clip, BonePose pose, ActionView frame, double began) {}
    private record Shot(String hero, String skill, int serial, double start, float duration, boolean empowered, Vec3 direction, LivingEntity owner) {}
    private record Brace(double start, double until, boolean closing, int serial, LivingEntity owner, float amplitude) {}
    private record Prediction(String hero, String skill, int sequence, double expires, Clip clip) {}
    private static final Map<Integer, Clip> CLIPS = new HashMap<>();
    private static final Map<Integer, PoseExit> EXITS = new HashMap<>();
    private static final Map<Integer, BasicCycle> BASICS = new HashMap<>();
    private static final Map<Integer, Shot> SHOTS = new HashMap<>();
    private static final Map<Integer, Brace> BRACES = new HashMap<>();
    private static final int MAX_ACTORS = 1024;
    private static final Set<String> ARM_ORIGINS = Set.of("hand", "forelimb", "weapon", "claw");
    private static final JsonObject DEFAULTS = readDefaults();
    private static ClientLevel world;
    private static ArenaCatalog.Snapshot generation;
    private static boolean initialized;
    private static Prediction prediction;

    private PlayerActions() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        DefaultCostumes.init();
    }

    public static void cue(Wire.Cue cue) {
        var mc = Minecraft.getInstance();
        var snapshot = ArenaCatalog.clientSnapshot();
        if (mc.level == null || !CueIds.valid(cue, snapshot)) return;
        checkWorld();
        if (cue.phase() == Wire.CUE_CANCEL) {
            Clip previous = CLIPS.get(cue.actor());
            if (previous != null && (cue.serial() == 0 || previous.serial == cue.serial())) {
                if (previous.frames != null && !previous.windup && !previous.skill.isEmpty()) {
                    var frame = actionView(cue.actor());
                    if (frame != null) {
                        if (EXITS.size() >= MAX_ACTORS && !EXITS.containsKey(cue.actor())) EXITS.remove(EXITS.keySet().iterator().next());
                        EXITS.put(cue.actor(), new PoseExit(previous, actionSample(cue.actor()), frame, now(cue.actor())));
                    }
                }
                CLIPS.remove(cue.actor());
                if (beeSting(previous) || previous.frames != null) DefaultCostumes.invalidateAnatomy(previous.owner);
            }
            BasicCycle basic = BASICS.get(cue.actor());
            if (basic != null && (cue.serial() == 0 || basic.clip.serial == cue.serial())) BASICS.remove(cue.actor());
            Shot shot = SHOTS.get(cue.actor());
            if (shot != null && (cue.serial() == 0 || shot.serial == cue.serial())) SHOTS.remove(cue.actor());
            Brace brace = BRACES.get(cue.actor());
            if (brace != null && (cue.serial() == 0 || brace.serial == cue.serial())) closeBrace(cue.actor(), brace);
            return;
        }
        if (cue.phase() != Wire.CUE_BASIC && cue.phase() != Wire.CUE_WINDUP && cue.phase() != Wire.CUE_CAST
                && cue.phase() != Wire.CUE_PROJECTILE && cue.phase() != Wire.CUE_FIELD_END) return;
        String hero = CueIds.hero(snapshot, cue.hero());
        if (hero == null || hero.isEmpty()) return;
        String skill = cue.skill() < 0 ? "" : CueIds.skill(snapshot, hero, cue.skill());
        if (skill == null || cue.skill() >= 0 && skill.isEmpty()) return;
        // A remote shell explosion is contact VFX, not another shoulder release or a renewed cannon brace.
        if (hero.equals("pillager") && cue.phase()==Wire.CUE_CAST && (cue.flags()&Wire.CUE_TERMINAL)!=0
                && (skill.equals("powder_bolt") || skill.equals("curtain_salvo"))) return;
        LivingEntity owner = owner(cue.actor());
        if (owner == null) return;
        boolean basic = cue.skill() < 0;
        boolean cannon = hero.equals("pillager") && skill.equals("curtain_salvo");
        if (cue.phase() == Wire.CUE_FIELD_END) {
            Brace brace = BRACES.get(cue.actor());
            if (cannon && brace != null && brace.serial == cue.serial()) closeBrace(cue.actor(), brace);
            return;
        }
        if (basic && cue.phase() == Wire.CUE_CAST) {
            confirmBasic(cue.actor(), hero, cue.serial(),new Vec3(cue.dx(),cue.dy(),cue.dz()));
            return;
        }
        if (cue.phase() == Wire.CUE_PROJECTILE) {
            if (basic) confirmBasic(cue.actor(), hero, cue.serial(),new Vec3(cue.dx(),cue.dy(),cue.dz()));
            if (basic || cannon) {
                Shot previous = SHOTS.get(cue.actor());
                if (previous == null || previous.serial != cue.serial() || !previous.skill.equals(skill)) {
                    if (SHOTS.size() >= MAX_ACTORS && previous == null) SHOTS.remove(SHOTS.keySet().iterator().next());
                    float ticks = FeedbackActionAdapters.recoilTicks(hero);
                    SHOTS.put(cue.actor(), new Shot(hero, skill, cue.serial(), now(cue.actor()), ticks,
                            (cue.flags() & Wire.CUE_EMPOWERED) != 0,new Vec3(cue.dx(),cue.dy(),cue.dz()), owner));
                }
                Clip aimed = CLIPS.get(cue.actor());
                if (cannon && aimed != null && aimed.skill.equals(skill)) redirect(cue.actor(),aimed,new Vec3(cue.dx(),cue.dy(),cue.dz()));
            }
            return;
        }
        if (cannon && cue.phase() == Wire.CUE_CAST) {
            if (BRACES.size() >= MAX_ACTORS && !BRACES.containsKey(cue.actor())) BRACES.remove(BRACES.keySet().iterator().next());
            BRACES.put(cue.actor(), new Brace(now(cue.actor()), now(cue.actor()) + Math.clamp(cue.duration(), 1, 1200), false, cue.serial(), owner, 1));
        }
        JsonObject binding = basic ? basicBinding(hero, (cue.flags() & 256) != 0) : binding(hero, skill);
        String profile = ClientRoster.string(binding, "profile", basic ? "punch" : "cast");
        if (!knownProfile(profile)) profile = "cast";
        int acceptedDuration = Math.clamp(cue.duration(), 1, 1200);
        JsonObject definition = basic ? ClientRoster.object(ClientRoster.hero(hero), "weapon") : ClientRoster.skill(hero,skill);
        FrameProfile frames = FrameProfile.of(definition);
        // Passive contacts and terminal travel bursts are located at the impact, not a second actor swing.
        if (frames != null && (frames.windupSource().equals("trigger") || (cue.flags() & Wire.CUE_TERMINAL) != 0)) return;
        boolean staged = !basic && SkillPresentation.castTiming(definition);
        boolean contactRelease = staged && offensive(definition) && contactPhase(profile)>0;
        int authoredTicks = (int)bounded(binding,"duration",18,10,60);
        int duration = basic ? acceptedDuration : cue.phase()==Wire.CUE_WINDUP
                ? Math.max(acceptedDuration,Math.round(authoredTicks*contactPhase(profile)))
                : contactRelease ? Math.max(8,Math.round(authoredTicks*(1-contactPhase(profile)))) : authoredTicks;
        boolean sting = hero.equals("bee") && skill.equals("sting");
        if (sting) duration = cue.phase() == Wire.CUE_WINDUP ? acceptedDuration : 13;
        if (frames != null) duration = acceptedDuration;
        float power = (float) bounded(binding, "power", 1, .1, 2);
        Clip previous = CLIPS.get(cue.actor());
        if (frames != null && previous != null && previous.serial == cue.serial() && previous.skill.equals(skill)
                && !previous.windup && cue.phase() == Wire.CUE_WINDUP && previous.cueTick >= cue.serverTick()) return;
        BonePose entry = previous == null && !EXITS.containsKey(cue.actor()) ? BonePose.REST : actionSample(cue.actor());
        if (previous != null && previous.serial == cue.serial() && previous.skill.equals(skill)
                && previous.windup == (cue.phase() == Wire.CUE_WINDUP)
                && !(staged && cue.serverTick()>previous.cueTick)) return;
        // The server already accepted this attack: a previous skill's visual recovery cannot hide it.
        double start = now(cue.actor());
        if (frames != null && mc.level != null) {
            // The render clock can pause locally for hit feedback. Only the network transit age is subtracted.
            start -= Math.clamp(mc.level.getGameTime() - cue.serverTick(), 0L, (long) duration);
        }
        if (cue.phase() == Wire.CUE_CAST && mc.player != null && cue.actor() == mc.player.getId()
                && prediction != null && prediction.hero.equals(hero) && prediction.skill.equals(skill)
                && now() < prediction.expires) {
            if (frames == null) start = prediction.clip.start;
            prediction = null;
        }
        if (CLIPS.size() >= MAX_ACTORS && previous == null) CLIPS.remove(CLIPS.keySet().iterator().next());
        Clip accepted = new Clip(hero, skill, profile, start, duration, cue.serial(), power,
                cue.phase() == Wire.CUE_WINDUP, (cue.flags() & 256) != 0, staged,contactRelease,cue.serverTick(),
                keyframes(binding), entry,new Vec3(cue.dx(),cue.dy(),cue.dz()), owner, frames);
        CLIPS.put(cue.actor(), accepted);
        EXITS.remove(cue.actor());
        BASICS.remove(cue.actor());
        if (sting) {
            DefaultCostumes.invalidateAnatomy(owner);
            BeeStingAudio.cue(cue, owner);
        }
        if (frames != null) {
            DefaultCostumes.invalidateAnatomy(owner);
            CastAudio.cue(owner, cue, frames, previous != null && previous.serial == cue.serial() && previous.skill.equals(skill));
        }
        if (basic && cue.phase() == Wire.CUE_BASIC) {
            if (BASICS.size() >= MAX_ACTORS) BASICS.remove(BASICS.keySet().iterator().next());
            BASICS.put(cue.actor(), new BasicCycle(accepted, BasicAttackTiming.of(duration, ClientRoster.ranged(hero),
                    ClientRoster.object(ClientRoster.hero(hero), "weapon"), accepted.empowered), -1));
        }
    }

    public static void tick() {
        checkWorld();
        BeeStingAudio.tick();
        CastAudio.tick();
        MountedRiderMotion.tick();
        double now = now();
        CLIPS.entrySet().removeIf(entry -> !valid(entry.getKey(), entry.getValue())
                || clipExpired(entry.getKey(), entry.getValue()));
        EXITS.entrySet().removeIf(entry -> !valid(entry.getKey(), entry.getValue().clip)
                || now(entry.getKey()) - entry.getValue().began >= 1.5);
        BASICS.entrySet().removeIf(entry -> CLIPS.get(entry.getKey()) != entry.getValue().clip);
        SHOTS.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner
                || now(entry.getKey()) >= entry.getValue().start + entry.getValue().duration);
        BRACES.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner || now(entry.getKey()) >= entry.getValue().until);
        if (prediction != null && now >= prediction.expires) rejectMobility(prediction.sequence);
    }

    public static void clear() { CLIPS.clear(); EXITS.clear(); BASICS.clear(); SHOTS.clear(); BRACES.clear(); BeeStingAudio.clear(); CastAudio.clear(); MountedRiderMotion.clear(); MonsterCostumePose.clear(); prediction = null; world = Minecraft.getInstance().level; generation = ArenaCatalog.clientSnapshot(); }
    public static void clear(int actor) {
        CLIPS.remove(actor);
        EXITS.remove(actor);
        BeeStingAudio.clear(actor);
        CastAudio.clear(actor);
        BASICS.remove(actor);
        SHOTS.remove(actor);
        BRACES.remove(actor);
        MountedRiderMotion.clear(actor);
        MonsterCostumePose.clear(actor);
        var player = Minecraft.getInstance().player;
        if (player != null && player.getId() == actor) prediction = null;
    }

    public static void predictMobility(String hero, String skill, int sequence) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.player.isSpectator() || mc.level == null
                || !hero.equals(HeroAppearance.all().get(mc.player.getId()))) return;
        checkWorld();
        JsonObject binding = binding(hero, skill);
        String profile = ClientRoster.string(binding, "profile", "blink");
        if (!knownProfile(profile)) profile = "blink";
        int duration = (int) bounded(binding, "duration", 18, 2, 120);
        double start = now(mc.player.getId());
        Clip clip = new Clip(hero, skill, profile, start, duration, -sequence,
                (float) bounded(binding, "power", 1, .1, 2), false, false,
                SkillPresentation.castTiming(ClientRoster.skill(hero,skill)),false,-1,keyframes(binding),
                actionSample(mc.player.getId()),mc.player.getLookAngle(),mc.player, FrameProfile.of(ClientRoster.skill(hero, skill)));
        prediction = new Prediction(hero, skill, sequence, now() + 20, clip);
        BASICS.remove(mc.player.getId());
        if (CLIPS.size() >= MAX_ACTORS && !CLIPS.containsKey(mc.player.getId())) CLIPS.remove(CLIPS.keySet().iterator().next());
        CLIPS.put(mc.player.getId(), clip);
    }

    public static void rejectMobility(int sequence) {
        if (prediction == null || prediction.sequence != sequence) return;
        var player = Minecraft.getInstance().player;
        if (player != null && CLIPS.get(player.getId()) == prediction.clip) CLIPS.remove(player.getId());
        prediction = null;
    }

    private static void checkWorld() {
        var current = Minecraft.getInstance().level;
        var snapshot = ArenaCatalog.clientSnapshot();
        if (current == world && generation == snapshot) return;
        CLIPS.clear();
        EXITS.clear();
        BeeStingAudio.clear();
        CastAudio.clear();
        BASICS.clear();
        SHOTS.clear();
        BRACES.clear();
        MountedRiderMotion.clear();
        MonsterCostumePose.clear();
        generation = snapshot;
        prediction = null;
        world = current;
    }

    private static double now() { return GpuSkillFx.visualTimeNanos() / 50_000_000.0; }

    private static void confirmBasic(int actor, String hero, int serial, Vec3 direction) {
        BasicCycle cycle = BASICS.get(actor);
        if (cycle == null || cycle.clip.serial != serial || !cycle.clip.hero.equals(hero)
                || CLIPS.get(actor) != cycle.clip || !valid(actor, cycle.clip) || cycle.releasedAt >= 0) return;
        Clip clip = redirect(actor,cycle.clip,direction);
        BASICS.put(actor, new BasicCycle(clip, cycle.timing, now(actor)));
        if (clip.frames != null) {
            DefaultCostumes.invalidateAnatomy(clip.owner);
            CastAudio.release(clip.owner, serial, clip.frames, clip.empowered);
        }
    }

    private static Clip redirect(int actor,Clip clip,Vec3 direction) {
        if (!Double.isFinite(direction.lengthSqr()) || direction.lengthSqr()<.0001) return clip;
        Clip aimed = new Clip(clip.hero,clip.skill,clip.profile,clip.start,clip.duration,clip.serial,clip.power,clip.windup,
                clip.empowered,clip.staged,clip.contactRelease,clip.cueTick,clip.keyframes,clip.entry,direction,clip.owner,clip.frames);
        CLIPS.put(actor,aimed);
        BasicCycle basic = BASICS.get(actor);
        if (basic != null && basic.clip==clip) BASICS.put(actor,new BasicCycle(aimed,basic.timing,basic.releasedAt));
        return aimed;
    }

    private static boolean offensive(JsonObject skill) {
        return skill.has("travel") || ClientRoster.object(skill,"area").get("anchor") != null
                && Set.of("projectile","path","lock").contains(ClientRoster.string(ClientRoster.object(skill,"area"),"anchor",""))
                || skill.has("effects") && skill.getAsJsonArray("effects").asList().stream().anyMatch(row -> row.isJsonObject()
                    && Set.of("enemy","target").contains(ClientRoster.string(row.getAsJsonObject(),"target","self"))
                    && !ClientRoster.string(row.getAsJsonObject(),"type","").equals("visual"));
    }

    /** Cosmetic body/trail duration. This never changes an accepted cast, a region, or control lease. */
    public static int visualTicks(String hero,String skill) {
        return (int)bounded(binding(hero,skill),"duration",18,10,60);
    }

    private static boolean clipExpired(int actor, Clip clip) {
        BasicCycle basic = BASICS.get(actor);
        double now = now(actor);
        if (basic != null && basic.clip == clip) {
            double end = basic.releasedAt >= 0 ? basic.releasedAt + basic.timing.visualRecoveryTicks()
                    : clip.start + basic.timing.windupTicks() + 8;
            return now >= end;
        }
        if (clip.windup && !ClientRoster.object(ClientRoster.skill(clip.hero,clip.skill),"charge").isEmpty())
            return now >= clip.start+400;
        return now >= clip.start + clip.duration + (clip.windup ? 8 : 0);
    }

    public static BasicView basicView(int actor) {
        checkWorld();
        BasicCycle cycle = BASICS.get(actor);
        if (cycle == null || CLIPS.get(actor) != cycle.clip || !valid(actor, cycle.clip) || clipExpired(actor, cycle.clip)) return null;
        double age = now(actor) - cycle.clip.start;
        float load = (float)Math.clamp(age / cycle.timing.windupTicks(), 0, 1);
        boolean released = cycle.releasedAt >= 0;
        float recovery = released ? (float)Math.clamp((now(actor)-cycle.releasedAt) / cycle.timing.visualRecoveryTicks(),0,1) : 0;
        float impulse = released ? 1-smooth((float)Math.clamp((now(actor)-cycle.releasedAt)
                / Math.min(2.5,cycle.timing.visualRecoveryTicks()),0,1)) : 0;
        float weight = released ? 1-smooth(recovery) : smooth(Math.min(1,load/.18F));
        float authored = -1;
        if (cycle.clip.frames != null) {
            authored = CastFrames.phase(cycle.clip.frames, !released, released ? now(actor) - cycle.releasedAt : age,
                    released ? cycle.timing.visualRecoveryTicks() : cycle.timing.windupTicks());
            weight = CastFrames.weight(authored);
        }
        return new BasicView(cycle.clip.hero,cycle.clip.serial,load,released,recovery,impulse,weight,authored);
    }

    public static ActionView actionView(int actor) {
        checkWorld();
        Clip clip = CLIPS.get(actor);
        if (!valid(actor, clip)) {
            PoseExit exit = EXITS.get(actor);
            float fade = exitWeight(actor, exit);
            if (fade <= 0) return null;
            ActionView frame = exit.frame;
            return new ActionView(frame.hero, frame.skill, frame.phase, frame.windup,
                    frame.weight * fade, frame.serial, frame.frames, fade);
        }
        BasicCycle cycle = BASICS.get(actor);
        if (cycle != null && cycle.clip == clip) {
            BasicView basic = basicView(actor);
            if (basic == null) return null;
            float phase = basic.released ? (cycle.timing.windupTicks()+basic.recoveryProgress*cycle.timing.recoveryTicks())/cycle.timing.periodTicks()
                    : basic.windupProgress*cycle.timing.windupTicks()/cycle.timing.periodTicks();
            if (basic.authoredPhase >= 0) phase = basic.authoredPhase;
            return new ActionView(clip.hero,"",phase,false,basic.weight,clip.serial,clip.frames,1);
        }
        double elapsed = now(actor) - clip.start;
        if (clipExpired(actor,clip)) return null;
        if (beeSting(clip)) return new ActionView(clip.hero, clip.skill, stingTick(clip, elapsed) / 18,
                clip.windup, 1, clip.serial, null, 1);
        if (clip.frames != null) {
            float phase = CastFrames.phase(clip.frames, clip.windup, elapsed, clip.duration);
            return new ActionView(clip.hero, clip.skill, phase, clip.windup, CastFrames.weight(phase), clip.serial, clip.frames, 1);
        }
        float phase = (float) Math.clamp(elapsed / clip.duration, 0, 1);
        float weight = clip.staged ? clip.windup ? smooth(Math.min(1,phase/.16F)) : clip.contactRelease ? 1-smooth(phase) : envelope(phase,false)
                : envelope(phase, clip.windup);
        float visiblePhase = clip.contactRelease && !clip.windup ? lerp(contactPhase(clip.profile),1,phase) : phase;
        return new ActionView(clip.hero, clip.skill, visiblePhase, clip.windup, weight, clip.serial, null, 1);
    }

    private static float exitWeight(int actor, PoseExit exit) {
        if (exit == null || !valid(actor, exit.clip)) return 0;
        return 1 - smooth((float)Math.clamp((now(actor) - exit.began) / 1.5, 0, 1));
    }

    private static float envelope(float phase, boolean windup) {
        return smooth(Math.min(1, phase / .12F)) * (windup ? 1 : 1 - smooth(Math.max(0, (phase - .78F) / .22F)));
    }

    private static double now(int actor) { return ClientHitFeedback.animationTicks(actor, now()); }

    private static LivingEntity owner(int actor) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getEntity(actor) instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    private static boolean valid(int actor, Clip clip) {
        if (clip == null || owner(actor) != clip.owner) return false;
        String appearance = HeroAppearance.all().get(actor);
        return appearance == null || appearance.equals(clip.hero);
    }

    private static boolean beeSting(Clip clip) { return clip.hero.equals("bee") && clip.skill.equals("sting"); }

    // Cue receipt is the phase boundary. A delayed release can hold the final coiled pose, but never predicts a strike.
    private static float stingTick(Clip clip, double elapsed) {
        return clip.windup ? (float)Math.clamp(elapsed / clip.duration, 0, 1) * 5
                : 5 + (float)Math.clamp(elapsed, 0, 13);
    }

    private static void closeBrace(int actor, Brace brace) {
        double now = now(actor);
        float phase = smooth((float)Math.clamp((now - brace.start) / 4, 0, 1));
        float amplitude = brace.amplitude * (brace.closing ? 1 - phase : phase);
        BRACES.put(actor, new Brace(now, now + 4, true, brace.serial, brace.owner, amplitude));
    }

    /** Normalized confirmed projectile recoil over 2..4 ticks; -1 outside its local render lease. */
    public static float shotPhase(int actor) {
        checkWorld();
        Shot shot = SHOTS.get(actor);
        if (shot == null || owner(actor) != shot.owner) return -1;
        double age = now(actor) - shot.start;
        return age >= 0 && age < shot.duration ? (float)(age / shot.duration) : -1;
    }

    public static boolean shotEmpowered(int actor) { return shotPhase(actor) >= 0 && SHOTS.get(actor).empowered; }
    public static boolean shotCannon(int actor) { return shotPhase(actor) >= 0 && SHOTS.get(actor).skill.equals("curtain_salvo"); }

    public static float braceWeight(int actor) {
        checkWorld();
        Brace brace = BRACES.get(actor);
        boolean confirmed = "pillager".equals(HeroAppearance.all().get(actor))
                && SkeletonVisuals.hasStatus(actor, "pillager_curtain_salvo");
        LivingEntity living = owner(actor);
        // Status replay also reaches a late tracker who never observed the original CAST cue.
        if (brace == null && confirmed && living != null) {
            if (BRACES.size() >= MAX_ACTORS) BRACES.remove(BRACES.keySet().iterator().next());
            double now = now(actor);
            brace = new Brace(now, now + 1200, false, 0, living, 1);
            BRACES.put(actor, brace);
        } else if (brace != null && brace.serial == 0 && !brace.closing && !confirmed) {
            closeBrace(actor, brace);
            brace = BRACES.get(actor);
        }
        if (brace == null || living != brace.owner || now(actor) >= brace.until) return 0;
        float blend = smooth((float)Math.clamp((now(actor) - brace.start) / 4, 0, 1));
        return brace.amplitude * (brace.closing ? 1 - blend : blend);
    }

    public static BonePose sample(int actor) {
        if (owner(actor) == null) return BonePose.REST;
        BonePose action = actionSample(actor);
        String hero = HeroAppearance.all().get(actor);
        action = FeedbackActionAdapters.action(actor, hero, actionView(actor), action);
        return FeedbackActionAdapters.add(action, FeedbackActionAdapters.receive(actor));
    }

    private static BonePose actionSample(int actor) {
        checkWorld();
        Clip clip = CLIPS.get(actor);
        if (!valid(actor, clip)) {
            PoseExit exit = EXITS.get(actor);
            float fade = exitWeight(actor, exit);
            return fade > 0 ? blend(BonePose.REST, exit.pose, fade) : BonePose.REST;
        }
        BasicCycle basic = BASICS.get(actor);
        if (basic != null && basic.clip == clip) {
            BasicView view = basicView(actor);
            return view == null ? BonePose.REST : basicPose(clip, basic.timing, view);
        }
        double elapsed = now(actor) - clip.start;
        if (clipExpired(actor,clip)) return BonePose.REST;
        if (beeSting(clip) && !clip.keyframes.isEmpty()) {
            float tick = stingTick(clip, elapsed);
            float poseTick = clip.windup ? Math.min(4, tick) : tick;
            BonePose pose = keyedPose(clip.keyframes, poseTick / 18, 1, 1);
            if (clip.windup && tick > 4) {
                float settle = smooth(tick - 4);
                return new BonePose(pose.head(), pose.body(), pose.rightArm(), pose.leftArm(), pose.rightLeg(),
                        pose.leftLeg(), pose.x(), pose.y(), pose.z(), pose.pitch(),
                        Mth.lerp(settle, pose.yaw(), (float)Math.PI), pose.roll(), 1);
            }
            return pose;
        }
        if (clip.frames != null) {
            float phase = CastFrames.phase(clip.frames, clip.windup, elapsed, clip.duration);
            float weight = CastFrames.weight(phase);
            BonePose result = clip.keyframes.isEmpty() ? pose(clip.profile, phase, weight, clip.power)
                    : keyedPose(clip.keyframes, phase, weight, clip.power);
            float drive = CastFrames.stroke(phase);
            boolean arm = ARM_ORIGINS.contains(clip.frames.origin());
            BonePose.Joint reach = arm ? joint(0, .65F * drive, -1.5F * drive,
                    -.20F * drive, .08F * drive, 0) : BonePose.Joint.ZERO;
            BonePose motion = new BonePose(rotation(-.045F * drive, 0, 0), rotation(.11F * drive, arm ? -.13F * drive : 0, 0),
                    reach, BonePose.Joint.ZERO, BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                    0, 0, -.040F * drive, .022F * drive, 0, 0, 1);
            result = FeedbackActionAdapters.add(result, motion);
            if (clip.entry.active() && clip.windup && elapsed < 1) return blend(clip.entry, result, smooth((float)Math.clamp(elapsed, 0, 1)));
            return result;
        }
        float phase = (float) Math.clamp(elapsed / clip.duration, 0, 1);
        float weight = clip.staged ? clip.windup ? smooth(Math.min(1,phase/.16F)) : clip.contactRelease ? 1-smooth(phase) : envelope(phase,false)
                : envelope(phase, clip.windup);
        float blend = smooth(Math.min(1, phase / .12F));
        if (clip.staged) phase = clip.windup ? contactPhase(clip.profile)*phase
                : clip.contactRelease ? lerp(contactPhase(clip.profile),1,phase) : phase;
        else if (clip.windup) phase = Math.min(.3F, phase * .3F);
        BonePose result = clip.keyframes.isEmpty() ? pose(clip.profile, phase, weight, clip.power)
                : keyedPose(clip.keyframes, phase, weight, clip.power);
        return (!clip.contactRelease || clip.windup) && clip.entry.active() && blend < 1 ? blend(clip.entry, result, blend) : result;
    }

    private static float contactPhase(String profile) {
        return switch (profile) {
            case "punch","claw","thrust","uppercut" -> .375F;
            case "bow","crossbow" -> .66F;
            case "backflip","roll","blink","shield_charge" -> 0;
            case "cast","channel","breath","roar","levitate","wingbeat" -> .5F;
            default -> .45F;
        };
    }

    private record Facing(Vec3 direction,float weight) {}
    private static Facing facing(int actor) {
        checkWorld();
        Clip clip = CLIPS.get(actor);
        if (valid(actor,clip) && !clipExpired(actor,clip)
                && (clip.skill.isEmpty() || offensive(ClientRoster.skill(clip.hero,clip.skill)))) {
            float progress = clip.windup ? 0 : (float)Math.clamp((now(actor)-clip.start)/clip.duration,0,1);
            BasicView basic = basicView(actor);
            if (basic != null) progress = basic.released ? basic.recoveryProgress : 0;
            float weight = 1-smooth(Math.clamp((progress-.78F)/.22F,0,1));
            return finiteDirection(clip.direction) ? new Facing(clip.direction,weight) : null;
        }
        Shot shot = SHOTS.get(actor);
        float phase = shotPhase(actor);
        return phase>=0 && shot!=null && finiteDirection(shot.direction)
                ? new Facing(shot.direction,1-smooth(Math.clamp((phase-.75F)/.25F,0,1))) : null;
    }
    private static boolean finiteDirection(Vec3 direction) {
        return direction!=null && Double.isFinite(direction.lengthSqr()) && direction.lengthSqr()>.0001;
    }

    /** Actual posed emitter for caster-bound VFX. World-space hitboxes keep their own anchor. */
    public static Vec3 castOrigin(int actor, String hero, String skill, String socket, Vec3 feet, float partial) {
        var client = Minecraft.getInstance();
        LivingEntity living = owner(actor);
        if (living == null || !hero.equals(HeroAppearance.all().get(actor)) || !CombatVisibility.entity(client, living)) return null;
        if (socket.equals("feet")) return feet;
        boolean right = living.getMainArm() == HumanoidArm.RIGHT;
        if (DefaultCostumes.isMonster(hero)) {
            boolean tip = !(socket.equals("body") || socket.equals("core") || socket.equals("wing"));
            Vec3 part = DefaultCostumes.anatomyOffset(actor, right, tip, partial, socket);
            return part == null ? null : feet.add(part);
        }
        return switch (socket) {
            case "weapon", "forelimb", "claw", "hand" -> feet.add(weaponOffset(actor, right, socket.equals("weapon"), partial))
                    .add(ClientMotion.visualOffset(actor));
            case "mouth", "eye" -> living.getEyePosition(partial).add(ClientMotion.visualOffset(actor));
            case "body", "core" -> feet.add(0, living.getBbHeight() * .57, 0).add(ClientMotion.visualOffset(actor));
            default -> null;
        };
    }

    /** Render-only heading. Input, walking direction, selection and collision continue on their own clocks. */
    public static float renderYaw(int actor,float nativeYaw) {
        Facing facing = facing(actor);
        if (facing==null || facing.direction.horizontalDistanceSqr()<.0001) return nativeYaw;
        float attackYaw = (float)Math.toDegrees(Math.atan2(-facing.direction.x,facing.direction.z));
        return Mth.rotLerp(facing.weight,nativeYaw,attackYaw);
    }
    public static float renderPitch(int actor,float nativePitch) {
        Facing facing = facing(actor);
        if (facing==null) return nativePitch;
        float pitch = (float)-Math.toDegrees(Math.atan2(facing.direction.y,facing.direction.horizontalDistance()));
        return Mth.lerp(facing.weight,nativePitch,Math.clamp(pitch,-70,70));
    }
    public static float renderHeadYaw(int actor,float nativeRelativeYaw) {
        Facing facing = facing(actor);
        if (facing==null) return nativeRelativeYaw;
        LivingEntity living = owner(actor);
        if (living!=null) {
            float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            nativeRelativeYaw = Mth.wrapDegrees(Mth.rotLerp(partial,living.yHeadRotO,living.yHeadRot)
                    -Mth.rotLerp(partial,living.yBodyRotO,living.yBodyRot));
        }
        return nativeRelativeYaw*(1-facing.weight);
    }

    public static BonePose rigSample(int actor) {
        BonePose pose = sample(actor);
        return new BonePose(pose.head(), pose.body(), armJoint(actor, HumanoidArm.RIGHT, pose),
                armJoint(actor, HumanoidArm.LEFT, pose), pose.rightLeg(), pose.leftLeg(),
                pose.x(), pose.y(), pose.z(), pose.pitch(), pose.yaw(), pose.roll(), pose.weight());
    }

    public static void apply(PlayerModel model, AvatarRenderState state) {
        if (HeroAppearance.inventoryState(state) || state.isSpectator || state.deathTime > 0) return;
        if (DefaultCostumes.isMonster(HeroAppearance.all().get(state.id))) return;
        BonePose ambient = FeedbackActionAdapters.ambient(state.id,state.ageInTicks,state.walkAnimationPos,state.walkAnimationSpeed);
        ambient.head().apply(model.head,ambient.weight()); ambient.body().apply(model.body,ambient.weight());
        model.head.xRot = renderPitch(state.id,model.head.xRot*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        model.head.yRot = renderHeadYaw(state.id,model.head.yRot*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        BonePose pose = sample(state.id);
        if (!pose.active() && !MountedRiderMotion.layeredActor(state.id) && !ambient.active()) return;
        pose.head().apply(model.head, pose.weight());
        pose.body().apply(model.body, pose.weight());
        BasicView basic = basicView(state.id);
        ActionView view = actionView(state.id);
        if ("pillager".equals(HeroAppearance.all().get(state.id))) {
            float aim = FeedbackActionAdapters.pillagerAimWeight(state.id);
            // Idle never follows free head turns. Bound only the weapon's sight cone during accepted aim,
            // so a stale body-facing snapshot cannot twist the gun behind the actor; the head and real aim remain free.
            float headPitch = Mth.clamp(model.head.xRot, -.7853982F, .7853982F) * aim;
            float headYaw = Mth.clamp(model.head.yRot, -1.0471976F, 1.0471976F) * aim;
            if (state.mainArm == HumanoidArm.LEFT) {
                targetArm(model.leftArm, mirror(pose.rightArm()), pose.weight(), headPitch, headYaw);
                targetArm(model.rightArm, mirror(pose.leftArm()), pose.weight(), headPitch, headYaw);
            } else {
                targetArm(model.rightArm, pose.rightArm(), pose.weight(), headPitch, headYaw);
                targetArm(model.leftArm, pose.leftArm(), pose.weight(), headPitch, headYaw);
            }
        } else if (basic != null || view != null) {
            float actionWeight = basic!=null ? basic.weight : view.weight;
            boolean aimed = ClientRoster.ranged(HeroAppearance.all().get(state.id));
            float headPitch = aimed ? model.head.xRot : 0, headYaw = aimed ? model.head.yRot : 0;
            if (state.mainArm == HumanoidArm.LEFT) {
                basicArm(model.leftArm,mirror(pose.rightArm()),pose.weight(),actionWeight,headPitch,headYaw);
                basicArm(model.rightArm,mirror(pose.leftArm()),pose.weight(),actionWeight,headPitch,headYaw);
            } else {
                basicArm(model.rightArm,pose.rightArm(),pose.weight(),actionWeight,headPitch,headYaw);
                basicArm(model.leftArm,pose.leftArm(),pose.weight(),actionWeight,headPitch,headYaw);
            }
        } else if (state.mainArm == HumanoidArm.LEFT) {
            mirror(pose.rightArm()).apply(model.leftArm, pose.weight());
            mirror(pose.leftArm()).apply(model.rightArm, pose.weight());
        } else {
            pose.rightArm().apply(model.rightArm, pose.weight());
            pose.leftArm().apply(model.leftArm, pose.weight());
        }
        pose.rightLeg().apply(model.rightLeg, pose.weight());
        pose.leftLeg().apply(model.leftLeg, pose.weight());
        MountedRiderMotion.avatar(model, state);
        // Overlay meshes share the animated joints instead of lagging behind the base skin.
        model.hat.loadPose(model.head.storePose());
        model.jacket.loadPose(model.body.storePose());
        model.rightSleeve.loadPose(model.rightArm.storePose());
        model.leftSleeve.loadPose(model.leftArm.storePose());
        model.rightPants.loadPose(model.rightLeg.storePose());
        model.leftPants.loadPose(model.leftLeg.storePose());
    }

    private static void targetArm(ModelPart part, BonePose.Joint joint, float weight, float headPitch, float headYaw) {
        part.x += joint.x() * weight; part.y += joint.y() * weight; part.z += joint.z() * weight;
        // PAPER kit items already add vanilla ArmPose.ITEM; replace that shoulder angle for an upright two-hand grip.
        part.xRot = lerp(part.xRot, joint.pitch() + headPitch, weight);
        part.yRot = lerp(part.yRot, joint.yaw() + headYaw, weight);
        part.zRot = lerp(part.zRot, joint.roll(), weight);
    }

    private static void basicArm(ModelPart part, BonePose.Joint joint, float poseWeight, float actionWeight,
                                 float headPitch, float headYaw) {
        part.x += joint.x()*poseWeight; part.y += joint.y()*poseWeight; part.z += joint.z()*poseWeight;
        // Blend away the native ITEM shoulder only for this attack; an independent receive pose stays additive.
        part.xRot = part.xRot*(1-actionWeight)+joint.pitch()*poseWeight+headPitch*actionWeight;
        part.yRot = part.yRot*(1-actionWeight)+joint.yaw()*poseWeight+headYaw*actionWeight;
        part.zRot = part.zRot*(1-actionWeight)+joint.roll()*poseWeight;
    }

    public static void root(AvatarRenderState state, PoseStack stack) {
        if (HeroAppearance.inventoryState(state) || state.isSpectator || state.deathTime > 0) return;
        // Vanilla already rotated by 180-nativeYaw. Correct only the rendered root to the confirmed release ray.
        stack.mulPose(Axis.YP.rotationDegrees(Mth.wrapDegrees(state.bodyRot-renderYaw(state.id,state.bodyRot))));
        BonePose pose = rootSample(state.id);
        if (!pose.active()) return;
        float weight = pose.weight();
        stack.translate(pose.x() * weight, pose.y() * weight, pose.z() * weight);
        stack.translate(0, .9, 0);
        stack.mulPose(Axis.XP.rotation(pose.pitch() * weight));
        stack.mulPose(Axis.YP.rotation(pose.yaw() * weight));
        stack.mulPose(Axis.ZP.rotation(pose.roll() * weight));
        stack.translate(0, -.9, 0);
    }

    /** Whole-body render pose, shared by costume roots, authored weapon endpoints and visual culling. */
    public static BonePose rootSample(int actor) {
        String hero = HeroAppearance.all().get(actor);
        if (!DefaultCostumes.isMonster(hero)) return sample(actor);
        BonePose motion = FeedbackActionAdapters.basicRoot(actor);
        Clip clip = CLIPS.get(actor);
        if ("bee".equals(hero) && valid(actor, clip) && beeSting(clip) && !clip.keyframes.isEmpty())
            motion = actionSample(actor);
        return FeedbackActionAdapters.add(FeedbackActionAdapters.receive(actor), motion);
    }

    public static boolean hand(int actor, HumanoidArm arm, PoseStack stack) {
        BonePose pose = sample(actor);
        if (!pose.active()) return false;
        if (FeedbackActionAdapters.firstPerson(actor, arm, stack, pose)) return true;
        BonePose.Joint joint = armJoint(actor, arm, pose);
        float side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float weight = pose.weight();
        if ("pillager".equals(HeroAppearance.all().get(actor))) {
            LivingEntity living = owner(actor);
            boolean primary = living == null || arm == living.getMainArm();
            float mirror = living != null && living.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
            float steadyPitch = primary ? -1.553F : -1.431F;
            float steadyYaw = (primary ? -.157F : .506F) * mirror;
            float steadyRoll = (primary ? -.035F : .14F) * mirror;
            // The native first-person aiming display is level; the lowered shoulder supplies its idle carry delta.
            stack.translate(joint.x() * weight / 32, -joint.y() * weight / 32 + pose.y() * .2F,
                    -joint.z() * weight / 32 + pose.z() * .2F);
            stack.mulPose(Axis.XP.rotation((joint.pitch() - steadyPitch) * weight * .22F));
            stack.mulPose(Axis.YP.rotation((joint.yaw() - steadyYaw) * weight * .30F));
            stack.mulPose(Axis.ZP.rotation((joint.roll() - steadyRoll) * weight * .28F));
            return true;
        }
        // First-person exaggeration is deliberately smaller than the third-person body pose.
        float depth = (basicView(actor) == null ? -joint.z() : joint.z()) * weight / 24;
        stack.translate(joint.x() * weight / 32 + side * -.05F * weight,
                -joint.y() * weight / 32 + .055F * weight, depth - .08F * weight);
        stack.mulPose(Axis.XP.rotation(joint.pitch() * weight * .28F));
        stack.mulPose(Axis.YP.rotation(joint.yaw() * weight * .48F));
        stack.mulPose(Axis.ZP.rotation(joint.roll() * weight * .4F));
        return true;
    }

    /** Correct the native third-person hand basis, then articulate low carry about the actual authored grip. */
    public static void pillagerCarry(int actor, PoseStack stack) {
        if (!"pillager".equals(HeroAppearance.all().get(actor))) return;
        float carry = 1 - FeedbackActionAdapters.pillagerAimWeight(actor);
        String selector = PillagerWeaponVisuals.selector(actor);
        float scale = selector.contains("/cannon") ? .70F : .78F;
        float recoil = selector.endsWith("attack_0") ? 1 : selector.endsWith("attack_1") ? .52F
                : selector.endsWith("attack_2") ? .14F : 0;
        // D(grip-center) includes the selected frame's authored display. Both rotations preserve this point.
        float gripY = (6.16F / 16 - .5F) * scale + 1.7F / 16;
        float gripZ = (5.60F / 16 - .5F) * scale + (.9F - .85F * recoil) / 16;
        stack.translate(0, gripY, gripZ);
        // Cancel vanilla's Ry(180) so +Z points toward body-forward, while the original item's Y-up stays upright.
        // A small carry-only wrist pitch retains the reference waist grip / knee muzzle without reversing its horizontal axis.
        stack.mulPose(Axis.YP.rotationDegrees(180));
        stack.mulPose(Axis.XP.rotationDegrees(-3.0217484F * carry));
        stack.translate(0, -gripY, -gripZ);
    }

    public static boolean active(int actor) { return sample(actor).active(); }
    public static boolean empowered(int actor) { checkWorld(); Clip clip = CLIPS.get(actor); return valid(actor, clip) && actionView(actor) != null && clip.empowered; }

    /** Render-only weapon endpoints, relative to the avatar's feet in world axes. */
    public static Vec3 weaponOffset(int actor, boolean right, boolean tip) {
        return weaponOffset(actor, right, tip, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    public static Vec3 weaponOffset(int actor, boolean right, boolean tip, float partialTick) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(actor) instanceof LivingEntity entity)) return Vec3.ZERO;
        if (DefaultCostumes.isMonster(HeroAppearance.all().get(actor))) {
            BasicCycle ordinary = BASICS.get(actor);
            if (ordinary != null && CLIPS.get(actor) == ordinary.clip && ordinary.clip.frames != null) {
                String socket = ordinary.clip.frames.origin();
                if (socket.equals("feet")) return Vec3.ZERO;
                Vec3 endpoint = DefaultCostumes.anatomyOffset(actor, right, tip, partialTick, socket);
                if (endpoint != null) return endpoint;
            }
            Vec3 endpoint = DefaultCostumes.anatomyOffset(actor, right, tip, partialTick);
            if (endpoint != null) return endpoint;
        }
        BonePose pose = sample(actor);
        JointView joint = new JointView(armJoint(actor, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT, pose), pose.weight());
        Vector3f hand = new Vector3f(0, tip ? 13 : 9, tip ? -8 : 0);
        new Quaternionf().rotationZYX(joint.roll(), joint.yaw(), joint.pitch()).transform(hand);
        hand.add((right ? -5 : 5) + joint.x(), 2 + joint.y(), joint.z());
        MountedRiderMotion.point(actor, partialTick, hand);
        // ModelPart Y points down; avatar rendering flips X/Y before its body-yaw transform.
        hand.set(-hand.x / 16, 1.5F - hand.y / 16, hand.z / 16);
        hand.y -= .9F;
        new Quaternionf().rotationXYZ(pose.pitch() * pose.weight(), pose.yaw() * pose.weight(), pose.roll() * pose.weight()).transform(hand);
        hand.y += .9F + pose.y() * pose.weight();
        hand.x += pose.x() * pose.weight();
        hand.z += pose.z() * pose.weight();
        float bodyYaw = renderYaw(actor,Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot));
        new Quaternionf().rotationY((float) Math.toRadians(180 - bodyYaw)).transform(hand);
        return new Vec3(hand.x, hand.y + ClientHover.offset(actor), hand.z);
    }

    private record JointView(BonePose.Joint source, float weight) {
        float x() { return source.x() * weight; } float y() { return source.y() * weight; }
        float z() { return source.z() * weight; } float pitch() { return source.pitch() * weight; }
        float yaw() { return source.yaw() * weight; } float roll() { return source.roll() * weight; }
    }

    private static BonePose.Joint armJoint(int actor, HumanoidArm arm, BonePose pose) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(actor) instanceof LivingEntity living && living.getMainArm() == HumanoidArm.LEFT)
            return mirror(arm == HumanoidArm.LEFT ? pose.rightArm() : pose.leftArm());
        return arm == HumanoidArm.RIGHT ? pose.rightArm() : pose.leftArm();
    }

    private static BonePose.Joint mirror(BonePose.Joint joint) {
        return new BonePose.Joint(-joint.x(), joint.y(), joint.z(), joint.pitch(), -joint.yaw(), -joint.roll());
    }

    private static JsonObject binding(String hero, String skill) {
        JsonObject definition = ClientRoster.skill(hero, skill);
        JsonObject configured = ClientRoster.object(ClientRoster.object(definition, "presentation"), "animation");
        JsonObject defaults = ClientRoster.object(ClientRoster.object(ClientRoster.object(DEFAULTS, "skills"), hero), skill);
        JsonObject result = mergeBinding(defaults, configured, "cast");
        // Use the server's exact legacy-field/override/builtin precedence, including prediction clips.
        result.addProperty("duration", SkillPresentation.duration(hero, skill, definition));
        return result;
    }

    private static JsonObject basicBinding(String hero, boolean empowered) {
        JsonObject presentation = ClientRoster.object(ClientRoster.object(ClientRoster.hero(hero), "weapon"), "presentation");
        JsonObject configured = ClientRoster.object(presentation, empowered ? "empoweredAnimation" : "animation");
        String family = ClientRoster.weaponFamily(hero, empowered);
        JsonObject defaults = ClientRoster.object(ClientRoster.object(DEFAULTS, "basic"), family);
        JsonObject result = mergeBinding(defaults, configured, "punch");
        result.remove("duration");
        return result;
    }

    private static JsonObject mergeBinding(JsonObject defaults, JsonObject configured, String fallback) {
        JsonObject result = defaults.deepCopy();
        for (var entry : configured.entrySet()) result.add(entry.getKey(), entry.getValue().deepCopy());
        String builtin = ClientRoster.string(defaults, "profile", fallback);
        if (!knownProfile(builtin)) builtin = fallback;
        String requested = ClientRoster.string(result, "profile", builtin);
        result.addProperty("profile", knownProfile(requested) ? requested : builtin);
        return result;
    }

    private static double bounded(JsonObject object, String key, double fallback, double min, double max) {
        try {
            double value = ClientRoster.number(object, key, fallback);
            return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
        } catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean knownProfile(String id) {
        return switch (id) {
            case "punch", "claw", "slash", "great_slash", "thrust", "bow", "crossbow", "throw", "cast", "breath",
                 "backflip", "shield_charge", "levitate", "slam", "uppercut", "roar", "guard", "pull", "spin",
                 "roll", "burrow", "plant", "sweep", "sneeze", "sleep", "blink", "wingbeat", "channel" -> true;
            default -> false;
        };
    }

    private static List<Keyframe> keyframes(JsonObject binding) {
        if (!binding.has("keyframes") || !binding.get("keyframes").isJsonArray()) return List.of();
        var values = binding.getAsJsonArray("keyframes");
        if (values.size() < 2 || values.size() > 64) return List.of();
        float unit = ClientRoster.string(binding, "angleUnit", "degrees").equals("radians") ? 1 : (float) (Math.PI / 180);
        var sorted = new TreeMap<Float, BonePose>();
        try {
            for (int i = 0; i < values.size(); i++) {
                if (!values.get(i).isJsonObject()) return List.of();
                JsonObject frame = values.get(i).getAsJsonObject();
                JsonObject root = ClientRoster.object(frame, "root");
                float time = (float) bounded(frame, "time", (double) i / (values.size() - 1), 0, 1);
                BonePose pose = new BonePose(keyJoint(frame, "head", unit), keyJoint(frame, "body", unit),
                        keyJoint(frame, "rightArm", unit), keyJoint(frame, "leftArm", unit),
                        keyJoint(frame, "rightLeg", unit), keyJoint(frame, "leftLeg", unit),
                        (float) bounded(root, "x", 0, -3, 3), (float) bounded(root, "y", 0, -3, 3),
                        (float) bounded(root, "z", 0, -3, 3), angle(root, "pitch", unit),
                        angle(root, "yaw", unit), angle(root, "roll", unit), 1);
                sorted.put(time, pose);
            }
        } catch (RuntimeException ignored) { return List.of(); }
        if (sorted.size() < 2) return List.of();
        List<Keyframe> result = new ArrayList<>();
        sorted.forEach((time, pose) -> result.add(new Keyframe(time, pose)));
        return List.copyOf(result);
    }

    private static BonePose.Joint keyJoint(JsonObject frame, String name, float unit) {
        JsonObject joint = ClientRoster.object(frame, name);
        return new BonePose.Joint((float) bounded(joint, "x", 0, -32, 32),
                (float) bounded(joint, "y", 0, -32, 32), (float) bounded(joint, "z", 0, -32, 32),
                angle(joint, "pitch", unit), angle(joint, "yaw", unit), angle(joint, "roll", unit));
    }
    private static float angle(JsonObject joint, String key, float unit) {
        double limit = Math.PI * 4 / unit;
        return (float) bounded(joint, key, 0, -limit, limit) * unit;
    }

    private static BonePose keyedPose(List<Keyframe> frames, float phase, float weight, float power) {
        Keyframe first = frames.getFirst(), last = frames.getLast();
        for (int i = 1; i < frames.size(); i++) {
            if (phase <= frames.get(i).time) { first = frames.get(i - 1); last = frames.get(i); break; }
        }
        float amount = smooth(Math.clamp((phase - first.time) / Math.max(.0001F, last.time - first.time), 0, 1));
        BonePose a = first.pose, b = last.pose;
        return new BonePose(mix(a.head(), b.head(), amount, power), mix(a.body(), b.body(), amount, power),
                mix(a.rightArm(), b.rightArm(), amount, power), mix(a.leftArm(), b.leftArm(), amount, power),
                mix(a.rightLeg(), b.rightLeg(), amount, power), mix(a.leftLeg(), b.leftLeg(), amount, power),
                lerp(a.x(), b.x(), amount), lerp(a.y(), b.y(), amount), lerp(a.z(), b.z(), amount),
                wrap(lerp(a.pitch(), b.pitch(), amount)), wrap(lerp(a.yaw(), b.yaw(), amount)),
                wrap(lerp(a.roll(), b.roll(), amount)), weight);
    }

    private static BonePose.Joint mix(BonePose.Joint a, BonePose.Joint b, float amount, float power) {
        return new BonePose.Joint(lerp(a.x(), b.x(), amount) * power, lerp(a.y(), b.y(), amount) * power,
                lerp(a.z(), b.z(), amount) * power, lerp(a.pitch(), b.pitch(), amount) * power,
                lerp(a.yaw(), b.yaw(), amount) * power, lerp(a.roll(), b.roll(), amount) * power);
    }
    private static float wrap(float angle) { return (float) Math.IEEEremainder(angle, Math.PI * 2); }
    private static float lerp(float a, float b, float amount) { return a + (b - a) * amount; }

    private static BonePose blend(BonePose a, BonePose b, float amount) {
        return new BonePose(mix(scale(a.head(), a.weight()), scale(b.head(), b.weight()), amount, 1),
                mix(scale(a.body(), a.weight()), scale(b.body(), b.weight()), amount, 1),
                mix(scale(a.rightArm(), a.weight()), scale(b.rightArm(), b.weight()), amount, 1),
                mix(scale(a.leftArm(), a.weight()), scale(b.leftArm(), b.weight()), amount, 1),
                mix(scale(a.rightLeg(), a.weight()), scale(b.rightLeg(), b.weight()), amount, 1),
                mix(scale(a.leftLeg(), a.weight()), scale(b.leftLeg(), b.weight()), amount, 1),
                lerp(a.x() * a.weight(), b.x() * b.weight(), amount), lerp(a.y() * a.weight(), b.y() * b.weight(), amount),
                lerp(a.z() * a.weight(), b.z() * b.weight(), amount), lerp(a.pitch() * a.weight(), b.pitch() * b.weight(), amount),
                lerp(a.yaw() * a.weight(), b.yaw() * b.weight(), amount), lerp(a.roll() * a.weight(), b.roll() * b.weight(), amount), 1);
    }

    private static BonePose basicPose(Clip clip, BasicAttackTiming timing, BasicView view) {
        float load = smooth(view.windupProgress), recover = 1-smooth(view.recoveryProgress);
        float contact = view.released ? recover : 0, power = clip.power;
        if (!clip.keyframes.isEmpty() && !clip.hero.equals("pillager")) {
            float split = (float)timing.windupTicks()/timing.periodTicks();
            float phase = view.released ? split+(1-split)*view.recoveryProgress : split*view.windupProgress;
            return keyedPose(clip.keyframes,phase,view.weight,power);
        }
        BonePose.Joint head=BonePose.Joint.ZERO,body=BonePose.Joint.ZERO,right=BonePose.Joint.ZERO,left=BonePose.Joint.ZERO;
        float rootPitch=0,rootYaw=0,rootZ=0;
        switch (clip.profile) {
            case "bow", "crossbow" -> {
                float raise=view.released?1:smooth(Math.min(1,(view.windupProgress+.03F)/.52F));
                float draw=view.released?1-smooth(Math.min(1,view.recoveryProgress*3))
                        :smooth(Math.clamp((view.windupProgress-.14F)/.75F,0,1));
                right=rotation(-1.55F*raise-.14F*view.impulse,-.12F,0);
                left=joint(0,0,2.2F*draw,-1.42F*raise-.12F*draw,.90F-.47F*draw,0);
                if (clip.profile.equals("crossbow")) left=rotation(-1.40F*raise,.46F,.10F);
                body=rotation(0,-.14F*raise,0);head=rotation(-.025F*view.impulse,0,0);
            }
            case "slash", "great_slash", "sweep", "spin" -> {
                float heavy=clip.profile.equals("great_slash")?1.28F:1;
                right=joint(0,0,-2.4F*contact,-1.45F*(view.released?1:load),
                        (view.released?-.9F*contact:.72F*load)*heavy,(view.released?.28F*contact:-.42F*load));
                left=rotation(-.75F*(view.released?recover:load),view.released?.22F*contact:-.24F*load,.20F*load);
                body=rotation(.08F*contact,(view.released?.30F*contact:-.30F*load)*heavy,0);
                rootYaw=(view.released?.12F*contact:-.10F*load)*heavy;
            }
            case "throw", "cast", "breath", "channel", "roar", "wingbeat", "levitate" -> {
                right=joint(0,0,-2.8F*contact,-1.2F*load-.35F*contact,-.24F*load,-.10F*load);
                left=rotation(-1.0F*load,.30F*load,.14F*load);
                head=rotation(view.released?-.12F*contact:.06F*load,0,0);
                body=rotation(view.released?.10F*contact:-.07F*load,0,0);
            }
            default -> {
                right=joint(0,0,view.released?-4.8F*contact:1.2F*load,
                        view.released?-1.55F*recover:-1.0F*load,view.released?-.18F*contact:.26F*load,-.10F*load);
                left=rotation(-.65F*(view.released?recover:load),.25F*load,.23F*load);
                body=rotation(.11F*contact,view.released?-.18F*contact:.16F*load,0);
                head=rotation(-.055F*contact,0,0);rootPitch=-.045F*contact;rootZ=-.04F*view.impulse;
            }
        }
        if (view.authoredPhase >= 0) {
            float drive = CastFrames.stroke(view.authoredPhase);
            right = new BonePose.Joint(right.x(), right.y(), right.z() - 1.4F * drive,
                    right.pitch() - .24F * drive, right.yaw() - .09F * drive, right.roll());
            body = new BonePose.Joint(body.x(), body.y(), body.z(), body.pitch() + .09F * drive,
                    body.yaw() + .12F * drive, body.roll());
        }
        return new BonePose(scale(head,power),scale(body,power),scale(right,power),scale(left,power),
                BonePose.Joint.ZERO,BonePose.Joint.ZERO,0,0,rootZ,rootPitch,rootYaw,0,view.weight);
    }

    private static BonePose pose(String kind, float phase, float weight, float power) {
        boolean ranged = kind.equals("bow") || kind.equals("crossbow");
        float strike = smooth(Math.clamp((phase - (ranged ? .25F : .30F)) / (ranged ? .32F : .15F), 0, 1));
        float wave = (float) Math.sin(Math.PI * phase);
        float wind = smooth(Math.min(1, phase / .28F));
        float recovery = 1 - smooth(Math.max(0, (phase - .6F) / .4F));
        float turn = (1 - 2 * strike) * recovery;
        BonePose.Joint head = BonePose.Joint.ZERO, body = BonePose.Joint.ZERO;
        BonePose.Joint right = BonePose.Joint.ZERO, left = BonePose.Joint.ZERO;
        BonePose.Joint rightLeg = BonePose.Joint.ZERO, leftLeg = BonePose.Joint.ZERO;
        float x = 0, y = 0, z = 0, pitch = 0, yaw = 0, roll = 0;
        switch (kind) {
            case "slash", "great_slash" -> {
                float size = kind.equals("great_slash") ? 1.35F : 1;
                right = joint(-1.8F * strike, 0, -2 * strike, -1.65F * wind, 1.15F * turn * size, -.45F * turn);
                left = joint(0, 0, -1, -.95F * wind, .55F * turn, .25F * wave);
                body = rotation(.12F * wave, -.48F * turn * size, 0);
                rightLeg = rotation(.22F * wave, 0, .12F * wave);
                leftLeg = rotation(-.28F * wave, 0, -.1F * wave);
                yaw = -.25F * turn * size;
            }
            case "punch", "claw", "thrust", "uppercut" -> {
                float drive = (float) Math.sin(Math.PI * strike) * recovery;
                right = joint(0, 0, -5.5F * drive, -1.5F * wind + (kind.equals("uppercut") ? -1.15F * strike : .25F * strike),
                        -.35F * turn, kind.equals("claw") ? -.65F * turn : -.1F * wave);
                left = rotation(-1.05F * wave, .35F * wave, .3F * wave);
                body = rotation(.16F * drive, -.4F * turn, -.1F * drive);
                head = rotation(-.08F * drive, .18F * turn, 0);
                rightLeg = rotation(.32F * wave, 0, 0);
                leftLeg = rotation(-.18F * wave, 0, 0);
            }
            case "bow", "crossbow" -> {
                float draw = smooth(Math.clamp((phase - .13F) / .52F, 0, 1));
                right = rotation(-1.5F * wind, -.12F, 0);
                left = joint(0, 0, 2.4F * draw, -1.42F * wind, .9F - .46F * draw, 0);
                body = rotation(0, -.15F * wave, 0);
                if (kind.equals("crossbow")) left = rotation(-1.32F * wind, .45F * wave, .13F * wave);
            }
            case "throw" -> {
                right = joint(0, 0, -3 * strike, -2.55F * wind + 1.45F * strike, -.5F * turn, -.24F * wave);
                left = rotation(-.4F * wave, .45F * wave, .35F * wave);
                body = rotation(.16F * strike, -.5F * turn, 0);
            }
            case "backflip" -> {
                pitch = (float) Math.IEEEremainder(Math.PI * 2 * smooth(phase), Math.PI * 2);
                y = .16F * wave;
                right = rotation(-1.7F * wave, -.35F * wave, -.6F * wave);
                left = rotation(-1.7F * wave, .35F * wave, .6F * wave);
                rightLeg = rotation(-1.2F * wave, 0, .12F * wave);
                leftLeg = rotation(-1.2F * wave, 0, -.12F * wave);
                head = rotation(.4F * wave, 0, 0);
            }
            case "shield_charge" -> {
                right = rotation(-1.3F * wave, -.3F * wave, -.15F * wave);
                left = joint(0, 0, -2 * wave, -1.4F * wave, .75F * wave, .18F * wave);
                body = rotation(.3F * wave, -.18F * wave, 0);
                rightLeg = rotation(-.7F * wave, 0, 0);
                leftLeg = rotation(.7F * wave, 0, 0);
                pitch = .12F * wave;
            }
            case "levitate", "wingbeat", "sweep" -> {
                float flap = kind.equals("wingbeat") ? (float) Math.sin(phase * Math.PI * 4) : wave;
                right = rotation(-.45F * wave, -.3F * wave, -1.3F * wave + .3F * flap);
                left = rotation(-.45F * wave, .3F * wave, 1.3F * wave - .3F * flap);
                body = rotation(-.15F * wave, kind.equals("sweep") ? .65F * turn : 0, 0);
                rightLeg = rotation(.35F * wave, 0, .12F * wave);
                leftLeg = rotation(.35F * wave, 0, -.12F * wave);
                y = .12F * wave;
                roll = kind.equals("sweep") ? .3F * turn : 0;
            }
            case "slam", "plant" -> {
                float lift = -2.8F * wind + 2.35F * strike;
                right = rotation(lift, -.2F * wave, -.2F * wave);
                left = rotation(lift, .2F * wave, .2F * wave);
                body = rotation(.55F * strike - .18F * wind, 0, 0);
                rightLeg = rotation(-.3F * wave, 0, .2F * wave);
                leftLeg = rotation(-.3F * wave, 0, -.2F * wave);
                y = -.06F * (float) Math.sin(Math.PI * strike);
                if (kind.equals("plant")) { right = rotation(-1.25F * wave, -.5F * wave, 0); left = rotation(-1.1F * wave, .5F * wave, 0); }
            }
            case "breath", "channel", "roar", "sneeze" -> {
                float bend = kind.equals("sneeze") ? .65F * strike - .3F * wind : -.18F * wind;
                body = rotation(bend, 0, 0);
                head = rotation(-.35F * wind + .45F * strike, 0, 0);
                right = rotation(-.85F * wave, -.7F * wave, -.7F * wave);
                left = rotation(-.85F * wave, .7F * wave, .7F * wave);
                if (kind.equals("channel")) { right = rotation(-1.6F * wind, -.2F * wave, -.12F * wave); left = rotation(-1.6F * wind, .2F * wave, .12F * wave); }
                if (kind.equals("roar")) { right = rotation(-2.25F * wave, -.55F * wave, -.55F * wave); left = rotation(-2.25F * wave, .55F * wave, .55F * wave); }
            }
            case "guard" -> {
                right = rotation(-1.35F * wave, -.75F * wave, -.28F * wave);
                left = rotation(-1.35F * wave, .75F * wave, .28F * wave);
                body = rotation(.2F * wave, 0, 0);
                head = rotation(.12F * wave, 0, 0);
            }
            case "pull" -> {
                right = joint(0, 0, -3 * (1 - strike), -1.5F * wind + .7F * strike, -.35F * wave, -.15F * wave);
                left = rotation(-.8F * wave, .4F * wave, .3F * wave);
                body = rotation(-.2F * strike, -.35F * turn, 0);
            }
            case "spin", "roll" -> {
                float full = (float) Math.IEEEremainder(Math.PI * 2 * smooth(phase), Math.PI * 2);
                if (kind.equals("spin")) yaw = full;
                else { pitch = -full; y = -.06F * wave; }
                right = rotation(-1.3F * wave, -.4F * wave, -.9F * wave);
                left = rotation(-1.3F * wave, .4F * wave, .9F * wave);
                rightLeg = rotation(-.95F * wave, 0, .15F * wave);
                leftLeg = rotation(-.95F * wave, 0, -.15F * wave);
            }
            case "burrow", "sleep" -> {
                right = rotation(-.5F * wave, -.3F * wave, -.2F * wave);
                left = rotation(-.5F * wave, .3F * wave, .2F * wave);
                rightLeg = rotation(-.7F * wave, 0, .3F * wave);
                leftLeg = rotation(-.7F * wave, 0, -.3F * wave);
                body = rotation(.5F * wave, 0, 0);
                pitch = kind.equals("sleep") ? -1.35F * wave : .55F * wave;
                y = -.16F * wave;
            }
            case "blink" -> {
                right = rotation(-1.3F * wave, -.6F * turn, -.35F * wave);
                left = rotation(-.6F * wave, .3F * wave, .2F * wave);
                body = rotation(.15F * wave, -.65F * turn, 0);
                roll = -.1F * turn;
            }
            default -> {
                right = rotation(-1.65F * wave, -.55F * wave, -.25F * wave);
                left = rotation(-1.35F * wave, .6F * wave, .3F * wave);
                body = rotation(-.12F * wave, -.18F * turn, 0);
                head = rotation(-.12F * wave, 0, 0);
            }
        }
        return new BonePose(scale(head, power), scale(body, power), scale(right, power), scale(left, power),
                scale(rightLeg, power), scale(leftLeg, power), x, y, z, pitch, yaw, roll, weight);
    }

    private static BonePose.Joint scale(BonePose.Joint joint, float scale) {
        return new BonePose.Joint(joint.x() * scale, joint.y() * scale, joint.z() * scale,
                joint.pitch() * scale, joint.yaw() * scale, joint.roll() * scale);
    }

    private static BonePose.Joint rotation(float pitch, float yaw, float roll) { return BonePose.Joint.rotation(pitch, yaw, roll); }
    private static BonePose.Joint joint(float x, float y, float z, float pitch, float yaw, float roll) {
        return new BonePose.Joint(x, y, z, pitch, yaw, roll);
    }
    private static float smooth(float value) { return value * value * (3 - 2 * value); }

    private static JsonObject readDefaults() {
        var stream = PlayerActions.class.getResourceAsStream("/assets/mobarena/player_actions.json");
        if (stream == null) return new JsonObject();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException exception) { throw new IllegalStateException("Cannot load player actions", exception); }
    }
}
