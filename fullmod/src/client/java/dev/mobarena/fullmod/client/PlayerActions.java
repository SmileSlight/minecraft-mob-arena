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
import dev.mobarena.fullmod.engine.EngineClock;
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
    private static final class TurnState {
        int serial;
        float yaw;
        long lastNanos;
        TurnState(int serial, float yaw, long lastNanos) { this.serial = serial; this.yaw = yaw; this.lastNanos = lastNanos; }
    }
    private static final Map<Integer, Clip> CLIPS = new HashMap<>();
    private static final Map<Integer, PoseExit> EXITS = new HashMap<>();
    private static final Map<Integer, BasicCycle> BASICS = new HashMap<>();
    private static final Map<Integer, Shot> SHOTS = new HashMap<>();
    private static final Map<Integer, Brace> BRACES = new HashMap<>();
    private static final Map<Integer, TurnState> CHARGE_TURNS = new HashMap<>();
    private static final Map<Integer, Double> WITHER_PARRY_UNTIL = new HashMap<>();
    private static final Map<Integer, Double> WITHER_PARRY_START = new HashMap<>();
    private static final int MAX_ACTORS = 1024;
    private static final Set<String> ARM_ORIGINS = Set.of("hand", "forelimb", "weapon", "claw");
    private static final JsonObject DEFAULTS = readDefaults();
    private static ClientLevel world;
    private static ArenaCatalog.Snapshot generation;
    private static boolean initialized;
    private static Prediction prediction;

    private PlayerActions() {}

    /** Shared by the avatar and multi-joint paths. CUE_CAST includes the post-travel
     * recovery. The actual roll or gallop must finish when the charge arrives. */
    public static int chargedTravelTicks(JsonObject definition, JsonObject release, FrameProfile frames, double cueMs) {
        if (frames == null || !definition.has("charge") || !definition.has("travel")
                || !"line".equals(ClientRoster.string(ClientRoster.object(definition, "travel"), "impact", ""))) return 0;
        JsonObject geometry = ClientRoster.object(ClientRoster.object(definition, "area"), "chargeGeometry");
        if (!geometry.has("minTravelTicks") || !geometry.has("maxTravelTicks")) return 0;
        if (release != null && release.has("_castScale"))
            return dev.mobarena.fullmod.data.SkillShapeGeometry.travelTicks(definition,
                    ClientRoster.number(release, "_castScale", 1), frames.activeTicks());
        // A late viewer may have missed FIELD_START. The cast packet still carries its duration.
        int tap = (int) ClientRoster.number(geometry, "minTravelTicks", frames.activeTicks());
        int held = (int) ClientRoster.number(geometry, "maxTravelTicks", frames.activeTicks());
        long ticks = Math.round((cueMs - frames.animRecoveryMs()) / EngineClock.LEGACY_MS_PER_TICK);
        return ticks >= Math.min(tap, held) && ticks <= Math.max(tap, held) ? (int) ticks : tap;
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        DefaultCostumes.init();
        MotionPreviewCommand.init();
    }

    public static void cue(Wire.Cue cue) {
        var mc = Minecraft.getInstance();
        var snapshot = ArenaCatalog.clientSnapshot();
        if (mc.level == null || !CueIds.valid(cue, snapshot)) return;
        checkWorld();
        dev.mobarena.fullmod.client.rig.ActorAnimatorStore.onCue(cue);
        MotionActions.cue(cue);
        if (cue.phase() == Wire.CUE_CANCEL) {
            Clip previous = CLIPS.get(cue.actor());
            if (previous != null && (cue.serial() == 0 || previous.serial == cue.serial())) {
                if ((previous.hero.equals("zombified_piglin") && previous.skill.equals("warrant")
                        || previous.hero.equals("wither_skeleton") && previous.skill.equals("sidestep") && witherParryActive(cue.actor()))
                        && !previous.windup && cue.serial() != 0) {
                    return;
                }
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
        double legacyCueDuration = EngineClock.engineTicksToLegacy(cue.duration(), mc.level);
        if (cannon && cue.phase() == Wire.CUE_CAST) {
            if (BRACES.size() >= MAX_ACTORS && !BRACES.containsKey(cue.actor())) BRACES.remove(BRACES.keySet().iterator().next());
            BRACES.put(cue.actor(), new Brace(now(cue.actor()), now(cue.actor()) + Math.clamp(legacyCueDuration, 1.0, 1200.0), false, cue.serial(), owner, 1));
        }
        JsonObject binding = basic ? basicBinding(hero, (cue.flags() & 256) != 0) : binding(hero, skill);
        String profile = ClientRoster.string(binding, "profile", basic ? "punch" : "cast");
        if (!knownProfile(profile)) profile = "cast";
        int acceptedDuration = Math.clamp((int) Math.round(legacyCueDuration), 1, 1200);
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
        if (cue.phase() == Wire.CUE_CAST) {
            if (definition.has("charge") && definition.has("travel")) {
                JsonObject release = ClientRegions.definition(cue.actor(), cue.serial());
                int travel = chargedTravelTicks(definition, release, frames, legacyCueDuration * EngineClock.LEGACY_MS_PER_TICK);
                if (travel > 0) duration = travel;
            }
            if (hero.equals("drowned") && skill.equals("surge") && definition.has("channel")) {
                JsonObject channel = ClientRoster.object(definition,"channel");
                duration = (int) Math.clamp(ClientRoster.number(channel,"durationTicks",40)
                        - ClientRoster.number(channel,"intervalTicks",10) + 5, 1, 80);
            }
            if (hero.equals("zombified_piglin") && skill.equals("warrant"))
                duration = (int)ClientRoster.number(ClientRoster.object(definition, "area"), "duration", 80);
            else if (hero.equals("wither_skeleton") && skill.equals("sidestep")) duration = 25;
            else if (hero.equals("zombified_piglin") && skill.equals("drag")) duration = Math.max(duration, 14);
            else if (hero.equals("slime") && skill.equals("body_slam")) duration = Math.max(duration, 15);
            else if (hero.equals("slime") && skill.equals("quiver")) duration = Math.max(duration, 18);
            else if (hero.equals("spider") && skill.equals("pounce")) duration = Math.max(duration, 12);
            else if (hero.equals("spider") && skill.equals("spool")) duration = Math.max(duration, 12);
            else if (hero.equals("spider_jockey") && skill.equals("draw")) duration = Math.max(duration, 12);
        }
        float power = (float) bounded(binding, "power", 1, .1, 2);
        Clip previous = CLIPS.get(cue.actor());
        if (frames != null && previous != null && previous.serial == cue.serial() && previous.skill.equals(skill)
                && !previous.windup && cue.phase() == Wire.CUE_WINDUP && previous.cueTick >= cue.serverTick()) return;
        BonePose entry = previous == null && !EXITS.containsKey(cue.actor()) ? BonePose.REST : actionSample(cue.actor());
        if (previous != null && previous.serial == cue.serial() && previous.skill.equals(skill)
                && previous.windup == (cue.phase() == Wire.CUE_WINDUP)
                && !((staged || skill.equals("carrion")) && cue.serverTick() > previous.cueTick)) return;
        // The server already accepted this attack: a previous skill's visual recovery cannot hide it.
        double start = now(cue.actor());
        if (frames != null && mc.level != null) {
            // The render clock can pause locally for hit feedback. Only the network transit age is subtracted.
            start -= Math.clamp(EngineClock.engineTicksToLegacy(MatchClient.gameTime(mc.level.getGameTime()) - cue.serverTick(), mc.level), 0.0, (double) duration);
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
            if (owner instanceof net.minecraft.world.entity.player.Player)
                CastAudio.cue(owner, cue, frames, previous != null && previous.serial == cue.serial() && previous.skill.equals(skill));
        }
        if (basic && cue.phase() == Wire.CUE_BASIC) {
            if (BASICS.size() >= MAX_ACTORS) BASICS.remove(BASICS.keySet().iterator().next());
            BASICS.put(cue.actor(), new BasicCycle(accepted, BasicAttackTiming.of(duration, ClientRoster.ranged(hero, cue.actor()),
                    ClientRoster.object(ClientRoster.hero(hero), "weapon"), accepted.empowered), -1));
        }
    }

    public static void tick() {
        checkWorld();
        if (MatchClient.paused()) return;
        BeeStingAudio.tick();
        CastAudio.tick();
        MountedRiderMotion.tick();
        double now = now();
        CLIPS.entrySet().removeIf(entry -> !valid(entry.getKey(), entry.getValue())
                || clipExpired(entry.getKey(), entry.getValue()));
        EXITS.entrySet().removeIf(entry -> !valid(entry.getKey(), entry.getValue().clip)
                || now(entry.getKey()) - entry.getValue().began >= 2.4);
        BASICS.entrySet().removeIf(entry -> CLIPS.get(entry.getKey()) != entry.getValue().clip);
        SHOTS.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner
                || now(entry.getKey()) >= entry.getValue().start + entry.getValue().duration);
        BRACES.entrySet().removeIf(entry -> owner(entry.getKey()) != entry.getValue().owner || now(entry.getKey()) >= entry.getValue().until);
        if (prediction != null && now >= prediction.expires) rejectMobility(prediction.sequence);
    }

    public static void fx(Wire.Fx fx) {
        if (fx == null) return;
        checkWorld();
        MotionActions.fx(fx);
        String kind = fx.kind();
        if (kind.equals("clear")) {
            WITHER_PARRY_UNTIL.remove(fx.owner());
            WITHER_PARRY_START.remove(fx.owner());
            dev.mobarena.fullmod.client.rig.ActorAnimatorStore.setWitherParry(fx.owner(), false);
            return;
        }
        if (kind.equals("shield_style:damage_block:wither_skeleton")) {
            double t = now(fx.owner());
            WITHER_PARRY_START.putIfAbsent(fx.owner(), t);
            WITHER_PARRY_UNTIL.put(fx.owner(), t + Math.clamp(EngineClock.engineTicksToLegacy(fx.duration(), Minecraft.getInstance().level), 1.0, 1200.0));
            dev.mobarena.fullmod.client.rig.ActorAnimatorStore.setWitherParry(fx.owner(), true);
        } else if (kind.equals("shield_style_end:damage_block:wither_skeleton")
                || kind.equals("shield_end:damage_block") && WITHER_PARRY_UNTIL.containsKey(fx.owner())) {
            dev.mobarena.fullmod.client.rig.ActorAnimatorStore.setWitherParry(fx.owner(), false);
            if (WITHER_PARRY_UNTIL.remove(fx.owner()) != null) {
                Double start = WITHER_PARRY_START.remove(fx.owner());
                if (!CLIPS.containsKey(fx.owner()) && owner(fx.owner()) != null) {
                    double elapsed = start == null ? 10 : Math.max(0, now(fx.owner()) - start);
                    Clip dummy = new Clip("wither_skeleton", "sidestep", "guard", start == null ? now(fx.owner()) - 10 : start,
                            25, 0, 1, false, false, false, false, 0, List.of(), BonePose.REST, Vec3.ZERO, owner(fx.owner()), null);
                    if (EXITS.size() >= MAX_ACTORS) EXITS.remove(EXITS.keySet().iterator().next());
                    EXITS.put(fx.owner(), new PoseExit(dummy, witherParryPose(elapsed, 1.0F),
                            new ActionView("wither_skeleton", "sidestep", 0.5F, false, 1.0F, 0, null, 1.0F), now(fx.owner())));
                }
            }
        }
    }

    public static boolean witherParryActive(int actor) {
        if (!"wither_skeleton".equals(HeroAppearance.all().get(actor)) || owner(actor) == null) return false;
        return WITHER_PARRY_UNTIL.getOrDefault(actor, -1.0) > now(actor);
    }

    private static BonePose witherParryPose(double elapsed, float w) {
        float enter = smooth(Math.clamp((float) elapsed / 2.5F, 0, 1));
        float breath = (float) Math.sin(elapsed * 0.24) * 0.025F * enter;
        float recoil = (float) Math.sin(Math.min(1.0F, (float) elapsed / 6.0F) * Math.PI);
        return new BonePose(
                rotation(0.06F * enter, 0.22F * enter, 0),
                rotation(0.14F * enter + breath, -0.28F * enter, 0.04F * enter),
                // Right arm across chest holding greatsword diagonally low-right -> high-left
                joint(1.5F * enter, 0.2F * enter, -1.9F * enter,
                        -1.24F * enter + breath, 0.68F * enter, -0.54F * enter),
                // Left arm reaching across to grip hilt/blade together in two-handed defensive guard
                joint(-1.8F * enter, 0.3F * enter, -2.5F * enter,
                        -1.18F * enter + breath, -0.78F * enter, 0.38F * enter),
                BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                0, -0.04F * enter, 0.06F * recoil, 0.05F * recoil, 0, 0, w);
    }

    public static void clear() { MotionActions.clear(); MotionPreviewCommand.clear(); MotionLocomotion.clear(); CLIPS.clear(); EXITS.clear(); BASICS.clear(); SHOTS.clear(); BRACES.clear(); CHARGE_TURNS.clear(); WITHER_PARRY_UNTIL.clear(); WITHER_PARRY_START.clear(); BeeStingAudio.clear(); CastAudio.clear(); MountedRiderMotion.clear(); MonsterCostumePose.clear(); dev.mobarena.fullmod.client.rig.ActorAnimatorStore.clear(); dev.mobarena.fullmod.client.rig.RigSocketRegistry.clear(); prediction = null; world = Minecraft.getInstance().level; generation = ArenaCatalog.clientSnapshot(); }
    public static void clear(int actor) {
        MotionActions.clear(actor);
        MotionLocomotion.clear(actor);
        CLIPS.remove(actor);
        EXITS.remove(actor);
        CHARGE_TURNS.remove(actor);
        WITHER_PARRY_UNTIL.remove(actor);
        WITHER_PARRY_START.remove(actor);
        BeeStingAudio.clear(actor);
        CastAudio.clear(actor);
        BASICS.remove(actor);
        SHOTS.remove(actor);
        BRACES.remove(actor);
        MountedRiderMotion.clear(actor);
        MonsterCostumePose.clear(actor);
        dev.mobarena.fullmod.client.rig.ActorAnimatorStore.clear(actor);
        dev.mobarena.fullmod.client.rig.RigSocketRegistry.clear(actor);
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
        MotionActions.clear();
        MotionLocomotion.clear();
        MotionPreviewCommand.clear();
        BeeStingAudio.clear();
        CastAudio.clear();
        BASICS.clear();
        SHOTS.clear();
        BRACES.clear();
        WITHER_PARRY_UNTIL.clear();
        WITHER_PARRY_START.clear();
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
            if (witherParryActive(actor)) return new ActionView("wither_skeleton", "sidestep", 0.5F, false, 1.0F, 0, null, 1.0F);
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
        if (clipExpired(actor,clip)) return witherParryActive(actor) ? new ActionView("wither_skeleton", "sidestep", 0.5F, false, 1.0F, 0, null, 1.0F) : null;
        if (beeSting(clip)) return new ActionView(clip.hero, clip.skill, stingTick(clip, elapsed) / 18,
                clip.windup, 1, clip.serial, null, 1);
        if (clip.hero.equals("panda") && clip.skill.equals("roll") && !clip.windup && clip.frames != null) {
            // A movement skill spins over the travel time, not over its short recovery.
            float travel = (float)Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            return new ActionView(clip.hero, clip.skill, .45F + .55F * travel, false,
                    1 - smooth(Math.clamp((travel - .76F) / .24F, 0, 1)), clip.serial, clip.frames, 1);
        }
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
        return 1 - smooth((float)Math.clamp((now(actor) - exit.began) / 2.4, 0, 1));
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
        String hero = HeroAppearance.all().getOrDefault(actor, ClientDecoys.decoyHero(actor));
        action = FeedbackActionAdapters.action(actor, hero, actionView(actor), action);
        return FeedbackActionAdapters.add(action, FeedbackActionAdapters.receive(actor));
    }

    private static BonePose actionSample(int actor) {
        checkWorld();
        Clip clip = CLIPS.get(actor);
        if (!valid(actor, clip)) {
            if (witherParryActive(actor)) {
                double pStart = WITHER_PARRY_START.getOrDefault(actor, now(actor));
                return witherParryPose(Math.max(0, now(actor) - pStart), 1.0F);
            }
            PoseExit exit = EXITS.get(actor);
            float fade = exitWeight(actor, exit);
            return fade > 0 ? blend(BonePose.REST, exit.pose, fade) : BonePose.REST;
        }
        BasicCycle cycle = BASICS.get(actor);
        if (cycle != null && cycle.clip == clip) {
            BasicView view = basicView(actor);
            return view == null ? BonePose.REST : basicPose(clip, cycle.timing, view);
        }
        double elapsed = now(actor) - clip.start;
        if (clipExpired(actor,clip)) {
            if (witherParryActive(actor)) {
                double pStart = WITHER_PARRY_START.getOrDefault(actor, now(actor));
                return witherParryPose(Math.max(0, now(actor) - pStart), 1.0F);
            }
            return BonePose.REST;
        }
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
        // The trident remains planted overhead until the last server-timed discharge.
        if (clip.hero.equals("drowned") && clip.skill.equals("surge")
                && ClientRoster.skill(clip.hero, clip.skill).has("channel")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            float raise = clip.windup ? smooth(Math.min(1,rawPhase*1.4F)) : 1F;
            float pulse = clip.windup ? 0 : 1-smooth((float)Math.min(1,(elapsed%10)/3.5));
            float weight = clip.windup ? 1 : smooth((float)Math.clamp((clip.duration-elapsed)/5,0,1));
            return new BonePose(
                    rotation(-.34F*raise,0,0),
                    rotation(-.16F*raise-.08F*pulse,0,0),
                    joint(1.2F*raise,-1.5F*raise,-.5F*raise,-2.81F*raise-.15F*pulse,.24F*raise,.16F*raise),
                    joint(-.3F*raise,-.8F*raise,-.5F*raise,-1.34F*raise-.20F*pulse,-.38F*raise,-.47F*raise),
                    rotation(.12F*raise,0,.08F*raise),rotation(-.12F*raise,0,-.08F*raise),
                    0,0,0,0,0,0,weight);
        }
        // Iron Golem R (watch): stretch arms forward & clamp/envelop target with massive iron hands!
        if (clip.hero.equals("iron_golem") && clip.skill.equals("watch")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            float reach = smooth(Math.min(1, rawPhase / 0.22F));
            float clamp = clip.windup ? 0.15F * reach : smooth(Math.clamp((rawPhase - 0.12F) / 0.28F, 0, 1));
            float squeeze = 0.5F + 0.5F * (float) Math.sin(elapsed * 0.55);
            return new BonePose(
                    rotation(0.16F * reach, 0, 0),
                    rotation(0.22F * reach, 0, 0),
                    joint(2.2F * clamp, 0.4F * reach, -5.8F * reach, -1.58F * reach, 0.56F * clamp + 0.08F * squeeze * clamp, -0.22F * clamp),
                    joint(-2.2F * clamp, 0.4F * reach, -5.8F * reach, -1.58F * reach, -0.56F * clamp - 0.08F * squeeze * clamp, 0.22F * clamp),
                    rotation(-0.22F * reach, 0, 0.14F * reach),
                    rotation(0.22F * reach, 0, -0.14F * reach),
                    0, -0.05F * reach, -0.08F * reach, 0.06F * reach, 0, 0, w);
        }
        // Skeleton Horse Rider custom cavalry skill animations (30/15/55 curve: clear windup, active, recovery!)
        if (clip.hero.equals("skeleton_horse_rider")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("edge")) {
                // Full 360° spinning lance sweep: coil back -> full 2*PI horse+rider spin -> follow-through settle
                if (clip.windup) {
                    float coil = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.08F * coil, -0.35F * coil, 0),
                            rotation(0.10F * coil, -0.58F * coil, -0.10F * coil),
                            joint(0.8F * coil, -0.4F * coil, 1.4F * coil, -1.25F * coil, -0.92F * coil, -0.45F * coil),
                            joint(0, 0, -0.6F * coil, -0.82F * coil, 0.34F * coil, 0.12F * coil),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.06F * coil, 0, -0.10F * coil, 0.42F * coil, 0, w);
                } else {
                    float spin = smooth(Math.clamp(rawPhase / 0.58F, 0, 1));
                    float settle = smooth(Math.clamp((rawPhase - 0.58F) / 0.42F, 0, 1));
                    float activeEnv = (float) Math.sin(spin * Math.PI);
                    float rootYaw = 0.42F * (1 - spin) - (float) (Math.PI * 2.0) * spin;
                    // Smoothly wrap back to 0 during recovery without snapping
                    if (settle > 0) rootYaw = (float) Math.IEEEremainder(rootYaw, Math.PI * 2.0) * (1 - settle);
                    return new BonePose(
                            rotation(-0.10F * activeEnv, 0.25F * activeEnv, 0),
                            rotation(0.18F * activeEnv, 0.45F * activeEnv, 0.12F * activeEnv),
                            joint(-1.2F * activeEnv, 0.2F * activeEnv, -2.6F * activeEnv, -1.52F * activeEnv, 0.52F * activeEnv, -1.18F * activeEnv),
                            joint(0, 0, -0.8F * activeEnv, -0.95F * activeEnv, 0.36F * activeEnv, 0.10F * activeEnv),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.10F * activeEnv, 0, -0.14F * activeEnv, rootYaw, 0.08F * activeEnv, w);
                }
            }
            if (clip.skill.equals("scabbard")) {
                // Spectral Lance Throw: draw weapon arm high & far back -> snap forward hurl -> recovery
                if (clip.windup) {
                    float draw = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.08F * draw, -0.20F * draw, 0),
                            rotation(-0.14F * draw, -0.46F * draw, -0.08F * draw),
                            joint(0.8F * draw, -1.8F * draw, 2.2F * draw, -2.65F * draw, -0.28F * draw, -0.22F * draw),
                            joint(0, -0.4F * draw, -1.8F * draw, -1.25F * draw, 0.22F * draw, 0.10F * draw),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0, 0.06F * draw, -0.06F * draw, 0.18F * draw, 0, w);
                } else {
                    float hurl = smooth(Math.clamp(rawPhase / 0.28F, 0, 1));
                    float follow = 1.0F - smooth(Math.clamp((rawPhase - 0.28F) / 0.72F, 0, 1));
                    float thrust = hurl * follow;
                    return new BonePose(
                            rotation(0.10F * thrust, 0.18F * thrust, 0),
                            rotation(0.24F * thrust, 0.38F * thrust, 0.08F * thrust),
                            joint(-0.6F * thrust, 0.4F * thrust, -3.4F * thrust, -2.65F * (1 - hurl) - 0.68F * hurl, 0.25F * thrust, -0.12F * thrust),
                            joint(0, 0, -0.4F * thrust, -0.78F * thrust, 0.30F * thrust, 0.10F * thrust),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0, -0.08F * thrust, 0.08F * thrust, -0.14F * thrust, 0, w);
                }
            }
            if (clip.skill.equals("sidestep")) {
                // Phantom Hoof Stomp: horse rears up while rider raises lance skyward -> violent slam down
                if (clip.windup) {
                    float rear = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.18F * rear, 0, 0),
                            rotation(-0.22F * rear, 0, 0),
                            joint(0.4F * rear, -1.6F * rear, 0.5F * rear, -2.55F * rear, -0.15F * rear, -0.25F * rear),
                            joint(0, -0.8F * rear, -1.2F * rear, -1.35F * rear, 0.30F * rear, 0.10F * rear),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.18F * rear, 0.06F * rear, -0.26F * rear, 0, 0, w);
                } else {
                    float slam = (float) Math.sin(Math.min(1.0F, rawPhase * 2.4F) * Math.PI);
                    return new BonePose(
                            rotation(0.16F * slam, 0, 0),
                            rotation(0.24F * slam, 0, 0),
                            joint(-0.4F * slam, 0.6F * slam, -2.2F * slam, -0.78F * slam, 0.18F * slam, -0.14F * slam),
                            joint(0, 0.3F * slam, -0.8F * slam, -0.85F * slam, 0.28F * slam, 0.08F * slam),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, -0.04F * slam, -0.06F * slam, 0.16F * slam, 0, 0, w);
                }
            }
        }
        // Spider Jockey custom mounted archer skill animations (synced with spider mount in DefaultCostumes!)
        if (clip.hero.equals("spider_jockey")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("shaft")) {
                // Skill 1: Deep two-handed bow draw -> snappy boomerang arrow release!
                if (clip.windup) {
                    float draw = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.06F * draw, 0.24F * draw, 0),
                            rotation(0.05F * draw, -0.44F * draw, 0),
                            joint(-0.8F * draw, -0.4F * draw, 1.8F * draw, -1.52F * draw, -0.62F * draw, -0.18F * draw),
                            joint(0.6F * draw, -0.2F * draw, -2.2F * draw, -1.48F * draw, 0.38F * draw, 0.10F * draw),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0, 0.04F * draw, -0.04F * draw, 0.20F * draw, 0, w);
                } else {
                    float snap = (float) Math.sin(Math.min(1.0F, rawPhase * 2.5F) * Math.PI);
                    float hold = 1.0F - smooth(Math.clamp((rawPhase - 0.25F) / 0.75F, 0, 1));
                    return new BonePose(
                            rotation(0.08F * snap, -0.14F * snap, 0),
                            rotation(0.14F * snap, 0.28F * snap, 0),
                            joint(0.5F * snap, 0.2F * snap, 2.4F * snap, -1.35F * hold - 0.45F * snap, -0.78F * snap, -0.26F * snap),
                            joint(0, 0, -2.0F * hold, -1.45F * hold, 0.32F * hold, 0.08F * hold),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0, -0.05F * snap, 0.06F * snap, -0.12F * snap, 0, w);
                }
            }
            if (clip.skill.equals("shove")) {
                // Skill 2: Rider braces back & points forward while spider mount curls & spits web trap!
                if (clip.windup) {
                    float brace = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.12F * brace, 0, 0),
                            rotation(-0.18F * brace, -0.18F * brace, 0),
                            joint(0.4F * brace, -0.8F * brace, -1.2F * brace, -1.40F * brace, -0.24F * brace, -0.14F * brace),
                            joint(0, 0.4F * brace, -0.8F * brace, -0.75F * brace, 0.22F * brace, 0.10F * brace),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.06F * brace, 0.04F * brace, -0.14F * brace, 0, 0, w);
                } else {
                    float command = (float) Math.sin(Math.min(1.0F, rawPhase * 2.2F) * Math.PI);
                    return new BonePose(
                            rotation(0.12F * command, 0, 0),
                            rotation(0.20F * command, 0.18F * command, 0),
                            joint(-0.4F * command, 0.2F * command, -2.6F * command, -1.55F * command, 0.18F * command, -0.12F * command),
                            joint(0, 0.2F * command, -0.6F * command, -0.68F * command, 0.22F * command, 0.08F * command),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, -0.02F * command, -0.05F * command, 0.12F * command, 0, 0, w);
                }
            }
            if (clip.skill.equals("draw")) {
                // Skill 3: Rider crouches low over saddle -> airborne leap arch with bow raised!
                if (clip.windup) {
                    float crouch = smooth(rawPhase);
                    return new BonePose(
                            rotation(0.16F * crouch, 0, 0),
                            rotation(0.26F * crouch, 0, 0),
                            joint(0.4F * crouch, 0.4F * crouch, -1.0F * crouch, -0.88F * crouch, -0.20F * crouch, -0.12F * crouch),
                            joint(-0.4F * crouch, 0.4F * crouch, -1.0F * crouch, -0.88F * crouch, 0.20F * crouch, 0.12F * crouch),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, -0.08F * crouch, -0.04F * crouch, 0.14F * crouch, 0, 0, w);
                } else {
                    float arc = (float) Math.sin(Math.min(1.0F, rawPhase * 1.35F) * Math.PI);
                    return new BonePose(
                            rotation(-0.14F * arc, 0, 0),
                            rotation(-0.16F * arc, 0, 0),
                            joint(0.4F * arc, -1.0F * arc, -1.6F * arc, -1.78F * arc, -0.22F * arc, -0.16F * arc),
                            joint(-0.4F * arc, -0.6F * arc, -1.4F * arc, -1.35F * arc, 0.24F * arc, 0.14F * arc),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.10F * arc, 0, -0.14F * arc, 0, 0, w);
                }
            }
            if (clip.skill.equals("palisade")) {
                // Skill 4: Rider draws bow high & taut as spider rears -> sweeping corridor volley release!
                if (clip.windup) {
                    float rear = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.20F * rear, 0.16F * rear, 0),
                            rotation(-0.22F * rear, -0.36F * rear, 0),
                            joint(-0.6F * rear, -1.6F * rear, 1.4F * rear, -2.28F * rear, -0.45F * rear, -0.20F * rear),
                            joint(0.6F * rear, -1.4F * rear, -2.0F * rear, -2.12F * rear, 0.34F * rear, 0.14F * rear),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, 0.16F * rear, 0.06F * rear, -0.24F * rear, 0.16F * rear, 0, w);
                } else {
                    float volley = (float) Math.sin(Math.min(1.0F, rawPhase * 2.2F) * Math.PI);
                    return new BonePose(
                            rotation(0.16F * volley, -0.14F * volley, 0),
                            rotation(0.24F * volley, 0.28F * volley, 0),
                            joint(0.6F * volley, 0.4F * volley, -2.4F * volley, -1.12F * volley, 0.28F * volley, -0.18F * volley),
                            joint(-0.4F * volley, 0.2F * volley, -2.2F * volley, -1.38F * volley, 0.26F * volley, 0.12F * volley),
                            BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                            0, -0.04F * volley, -0.06F * volley, 0.16F * volley, -0.12F * volley, 0, w);
                }
            }
        }
        if (clip.hero.equals("skeleton_horse_rider")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("sentence")) {
                // Spectral Lance Charge: crouched low over warhorse neck with couched lance forward
                float crouch = clip.windup ? smooth(Math.min(1.0F, rawPhase * 2.0F)) : 1.0F;
                float slash = !clip.windup && rawPhase > 0.72F ? smooth((rawPhase - 0.72F) / 0.28F) : 0.0F;
                return new BonePose(
                        rotation(-0.22F * crouch, 0, 0),
                        rotation(0.38F * crouch, -0.18F * crouch + 0.75F * slash, 0),
                        joint(-0.4F * crouch, 0.2F * crouch, -3.4F * crouch, -1.56F * crouch, 0.14F * crouch + 0.95F * slash, -0.10F - 0.85F * slash),
                        joint(0, 0.2F * crouch, -1.2F * crouch, -1.05F * crouch, 0.35F * crouch, 0.10F * crouch),
                        BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                        0, -0.05F * crouch, -0.10F * crouch, 0.10F * crouch, -0.35F * slash, 0, w);
            }
        }
        if (clip.hero.equals("piglin_brute") && !clip.skill.isEmpty()) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("axe")) {
                // Skill 1 (裂盾金斧): wide right-shoulder coil -> violent diagonal shield-splitting cleave
                if (clip.windup) {
                    float coil = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.08F * coil, 0.22F * coil, 0),
                            rotation(-0.14F * coil, 0.58F * coil, -0.08F * coil),
                            joint(0.8F * coil, -1.4F * coil, 1.8F * coil, -2.15F * coil, 1.05F * coil, -0.55F * coil),
                            joint(0, -0.4F * coil, -1.2F * coil, -1.10F * coil, 0.52F * coil, 0.18F * coil),
                            rotation(0.24F * coil, 0, 0.12F * coil),
                            rotation(-0.30F * coil, 0, -0.10F * coil),
                            0, 0, 0.06F * coil, 0, 0.32F * coil, 0, w);
                } else {
                    float snap = smooth(Math.clamp(rawPhase / 0.26F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.36F) / 0.64F, 0, 1));
                    float turn = (1.0F - 2.0F * snap) * rec;
                    float drive = (float) Math.sin(Math.min(1.0F, rawPhase * 2.2F) * Math.PI);
                    return new BonePose(
                            rotation(0.10F * drive, -0.25F * turn, 0),
                            rotation(0.22F * drive, 0.64F * turn, 0.10F * drive),
                            joint(-2.4F * snap * rec, 0.4F * drive, -2.8F * drive, -1.58F * rec + 0.35F * snap * rec, 1.28F * turn, -0.42F * turn),
                            joint(0, 0, -1.0F * drive, -0.85F * rec, 0.45F * turn, 0.32F * drive),
                            rotation(0.22F * drive, 0, 0.14F * drive),
                            rotation(-0.28F * drive, 0, -0.12F * drive),
                            0, -0.04F * drive, -0.10F * drive, 0.08F * drive, 0.34F * turn, 0, w);
                }
            }
            if (clip.skill.equals("stamp")) {
                // Skill 2 (震岳十字踏): high right-leg knee lift + axe braced across chest -> thunderous seismic stomp
                if (clip.windup) {
                    float lift = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.18F * lift, 0, 0),
                            rotation(-0.24F * lift, 0, 0),
                            joint(-0.6F * lift, -0.8F * lift, -1.2F * lift, -1.45F * lift, -0.78F * lift, -0.35F * lift),
                            joint(0.6F * lift, -0.6F * lift, -1.0F * lift, -1.35F * lift, 0.72F * lift, 0.28F * lift),
                            joint(0, -2.6F * lift, -2.2F * lift, -1.32F * lift, 0, 0.14F * lift),
                            rotation(0.22F * lift, 0, -0.08F * lift),
                            0, 0.08F * lift, 0.05F * lift, -0.14F * lift, 0, 0, w);
                } else {
                    float stomp = (float) Math.sin(Math.min(1.0F, rawPhase * 2.5F) * Math.PI);
                    float settle = 1.0F - smooth(Math.clamp((rawPhase - 0.32F) / 0.68F, 0, 1));
                    return new BonePose(
                            rotation(0.26F * stomp, 0, 0),
                            rotation(0.36F * stomp, 0, 0),
                            joint(0.8F * stomp, 0.6F * stomp, -0.8F * stomp, -0.95F * settle, -0.45F * settle, -0.58F * stomp),
                            joint(-0.8F * stomp, 0.6F * stomp, -0.8F * stomp, -0.95F * settle, 0.45F * settle, 0.58F * stomp),
                            joint(0, 0.5F * stomp, -1.8F * stomp, 0.42F * stomp, 0, 0.16F * stomp),
                            rotation(-0.46F * stomp, 0, -0.14F * stomp),
                            0, -0.11F * stomp, -0.08F * stomp, 0.16F * stomp, 0, 0, w);
                }
            }
            if (clip.skill.equals("stride")) {
                // Skill 3 (无畏蛮行): explosive chain-shattering double-arm shrug -> low aggressive forward sprint lean
                float snap = smooth(Math.clamp(rawPhase / 0.24F, 0, 1));
                float fling = (float) Math.sin(Math.min(1.0F, rawPhase * 2.6F) * Math.PI);
                float lean = smooth(Math.clamp((rawPhase - 0.22F) / 0.35F, 0, 1)) * (1.0F - smooth(Math.clamp((rawPhase - 0.72F) / 0.28F, 0, 1)));
                return new BonePose(
                        rotation(-0.34F * fling + 0.14F * lean, 0, 0),
                        rotation(-0.22F * fling + 0.30F * lean, 0, 0),
                        rotation(-0.85F * fling + 0.55F * lean, -0.35F * fling, -1.32F * fling - 0.28F * lean),
                        rotation(-0.85F * fling - 0.75F * lean, 0.35F * fling, 1.32F * fling + 0.24F * lean),
                        rotation(-0.35F * lean, 0, 0.18F * fling),
                        rotation(0.45F * lean, 0, -0.18F * fling),
                        0, 0.04F * fling - 0.04F * lean, -0.12F * snap * (1 - rawPhase * 0.6F), 0.12F * lean, 0, 0, w);
            }
            if (clip.skill.equals("fervor")) {
                // Skill 4 (赤金狂战吼): primal rage crouch -> explosive skyward axe war-roar with head thrown back
                if (clip.windup) {
                    float gather = smooth(rawPhase);
                    return new BonePose(
                            rotation(0.28F * gather, 0, 0),
                            rotation(0.32F * gather, 0, 0),
                            rotation(-0.95F * gather, -0.65F * gather, 0.32F * gather),
                            rotation(-0.95F * gather, 0.65F * gather, -0.32F * gather),
                            rotation(-0.28F * gather, 0, 0.16F * gather),
                            rotation(-0.28F * gather, 0, -0.16F * gather),
                            0, -0.09F * gather, 0.04F * gather, 0.14F * gather, 0, 0, w);
                } else {
                    float roar = (float) Math.sin(Math.min(1.0F, rawPhase * 1.65F) * Math.PI);
                    float tremble = (float) Math.sin(rawPhase * Math.PI * 10.0F) * 0.05F * roar;
                    return new BonePose(
                            rotation(-0.48F * roar, tremble, 0),
                            rotation(-0.26F * roar, 0, tremble),
                            rotation(-2.68F * roar, -0.45F * roar, -0.58F * roar + tremble),
                            rotation(-2.18F * roar, 0.45F * roar, 0.62F * roar - tremble),
                            rotation(0.18F * roar, 0, 0.22F * roar),
                            rotation(0.18F * roar, 0, -0.22F * roar),
                            0, 0.06F * roar, 0, -0.16F * roar, 0, 0, w);
                }
            }
        }
        if (clip.hero.equals("zombified_piglin") && !clip.skill.isEmpty()) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("warrant")) {
                // Skill 4 (血债屠营阵): crouch-coil windup -> continuous 360° whirlwind body spin -> decelerating outward cleave!
                if (clip.windup) {
                    float coil = smooth(rawPhase);
                    return new BonePose(
                            rotation(0.14F * coil, 0.38F * coil, 0),
                            rotation(0.28F * coil, 0.58F * coil, 0.10F * coil),
                            joint(1.2F * coil, 0.4F * coil, 1.8F * coil, -1.18F * coil, 0.92F * coil, 0.62F * coil),
                            joint(-0.6F * coil, 0.1F * coil, -1.4F * coil, -0.95F * coil, -0.58F * coil, -0.38F * coil),
                            rotation(-0.26F * coil, 0, 0.16F * coil),
                            rotation(0.28F * coil, 0, -0.16F * coil),
                            0, -0.07F * coil, 0.04F * coil, 0.10F * coil, 0.48F * coil, 0, w);
                } else {
                    float rampIn = smooth(Math.clamp((float) elapsed / 3.5F, 0, 1));
                    float decel = smooth(Math.clamp((rawPhase - 0.82F) / 0.18F, 0, 1));
                    float spinEnv = rampIn * (1.0F - decel);
                    // Decelerate angular velocity smoothly near the end and finish with an outward follow-through cleave
                    double spinTicks = Math.min(elapsed, clip.duration * 0.82)
                            + Math.max(0.0, elapsed - clip.duration * 0.82) * (1.0 - 0.55 * decel);
                    float rootYaw = (float) Math.IEEEremainder(0.48F * (1.0F - rampIn) - spinTicks * 0.62, Math.PI * 2.0);
                    if (decel > 0) rootYaw *= (1.0F - decel);
                    float cleave = (float) Math.sin(decel * Math.PI);
                    float bob = (float) Math.sin(elapsed * 0.72) * 0.03F * spinEnv;
                    return new BonePose(
                            rotation(0.08F * spinEnv + 0.06F * cleave, 0.22F * spinEnv - 0.24F * cleave, 0),
                            rotation(0.18F * spinEnv + 0.22F * cleave, 0.28F * spinEnv + 0.46F * cleave, 0.08F * spinEnv),
                            // Right arm extended straight out horizontally with golden sword sweeping outward
                            joint(-1.8F * spinEnv - 1.6F * cleave, -0.2F * spinEnv, -1.4F * spinEnv - 1.8F * cleave,
                                    -1.52F * spinEnv - 1.15F * cleave, 0.22F * spinEnv - 0.95F * cleave, -1.32F * spinEnv + 0.42F * cleave),
                            // Left arm outstretched opposite for whirlwind counterbalance
                            joint(1.4F * spinEnv, 0, 0.8F * spinEnv, -1.25F * spinEnv - 0.65F * cleave,
                                    -0.38F * spinEnv + 0.30F * cleave, 1.24F * spinEnv + 0.35F * cleave),
                            rotation(-0.24F * spinEnv, 0, 0.22F * spinEnv),
                            rotation(0.24F * spinEnv, 0, -0.22F * spinEnv),
                            0, bob - 0.03F * spinEnv, -0.05F * cleave, 0.06F * spinEnv, rootYaw, 0.06F * spinEnv, w);
                }
            }
            if (clip.skill.equals("drag")) {
                // Skill 3 (索命金链): windup draw back -> fling chain forward -> heavy two-hand reel-in yank leaning back!
                if (clip.windup) {
                    float draw = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.06F * draw, 0.25F * draw, 0),
                            rotation(-0.14F * draw, 0.45F * draw, 0),
                            joint(0.6F * draw, -0.8F * draw, 2.0F * draw, -2.05F * draw, 0.42F * draw, -0.35F * draw),
                            joint(0, 0, -1.4F * draw, -1.25F * draw, -0.25F * draw, 0.20F * draw),
                            rotation(0.20F * draw, 0, 0.12F * draw),
                            rotation(-0.22F * draw, 0, -0.12F * draw),
                            0, 0, 0.05F * draw, -0.05F * draw, 0.20F * draw, 0, w);
                } else {
                    float fling = smooth(Math.clamp(rawPhase / 0.24F, 0, 1));
                    float yank = smooth(Math.clamp((rawPhase - 0.28F) / 0.42F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.78F) / 0.22F, 0, 1));
                    float reach = fling * (1.0F - yank * 0.75F) * rec;
                    float pullBack = yank * rec;
                    return new BonePose(
                            rotation(0.08F * reach - 0.18F * pullBack, -0.18F * pullBack, 0),
                            rotation(0.22F * reach - 0.32F * pullBack, -0.24F * reach + 0.36F * pullBack, 0),
                            joint(0, 0.2F * pullBack, -4.2F * reach + 2.4F * pullBack, -1.55F * reach - 0.85F * pullBack, -0.22F * reach + 0.45F * pullBack, -0.20F * pullBack),
                            joint(0, 0.2F * pullBack, -3.0F * reach + 2.0F * pullBack, -1.42F * reach - 0.92F * pullBack, 0.30F * reach - 0.38F * pullBack, 0.18F * pullBack),
                            rotation(-0.28F * pullBack, 0, 0.14F * pullBack),
                            rotation(0.32F * pullBack, 0, -0.14F * pullBack),
                            0, -0.04F * pullBack, -0.08F * reach + 0.12F * pullBack, -0.12F * pullBack, -0.15F * reach + 0.22F * pullBack, 0, w);
                }
            }
        }
        if (clip.hero.equals("zombie") && !clip.skill.isEmpty()) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("lunge")) {
                // Skill 1 (破障尸噬 - door-breaking): converge both claws in front -> violent outward tearing/ripping motion!
                if (clip.windup) {
                    float grip = smooth(rawPhase);
                    return new BonePose(
                            rotation(0.18F * grip, 0, 0),
                            rotation(0.26F * grip, 0, 0),
                            joint(-1.8F * grip, 0.3F * grip, -3.6F * grip, -1.58F * grip, 0.58F * grip, 0.22F * grip),
                            joint(1.8F * grip, 0.3F * grip, -3.6F * grip, -1.58F * grip, -0.58F * grip, -0.22F * grip),
                            rotation(-0.20F * grip, 0, 0.12F * grip),
                            rotation(0.20F * grip, 0, -0.12F * grip),
                            0, -0.05F * grip, -0.06F * grip, 0.08F * grip, 0, 0, w);
                } else {
                    float rip = smooth(Math.clamp(rawPhase / 0.30F, 0, 1));
                    float hold = 1.0F - smooth(Math.clamp((rawPhase - 0.45F) / 0.55F, 0, 1));
                    float spread = rip * hold;
                    float close = (1.0F - rip) * hold;
                    return new BonePose(
                            rotation(-0.28F * spread + 0.16F * close, 0, 0),
                            rotation(-0.18F * spread + 0.24F * close, 0, 0),
                            joint(3.2F * spread - 1.6F * close, -0.4F * spread, -2.8F * hold,
                                    -1.58F * close - 1.32F * spread, 0.56F * close - 1.08F * spread, 0.20F * close - 0.72F * spread),
                            joint(-3.2F * spread + 1.6F * close, -0.4F * spread, -2.8F * hold,
                                    -1.58F * close - 1.32F * spread, -0.56F * close + 1.08F * spread, -0.20F * close + 0.72F * spread),
                            rotation(0.24F * spread, 0, 0.18F * spread),
                            rotation(-0.24F * spread, 0, -0.18F * spread),
                            0, 0.04F * spread - 0.04F * close, -0.10F * spread, -0.08F * spread, 0, 0, w);
                }
            }
            if (clip.skill.equals("rend")) {
                // Skill 2 (掘墓鬼爪 - blood sacrifice):
                // Windup 0..0.42: cuts own left forearm with right claws;
                // Windup 0.42..0.72: head dips as blood drips to feet, raises both arms;
                // Windup 0.72..1.0 + active: violent double-hand ground slam to summon blood hands!
                if (clip.windup) {
                    if (rawPhase < 0.44F) {
                        float t = smooth(rawPhase / 0.44F);
                        float slash = smooth(Math.clamp((rawPhase - 0.14F) / 0.26F, 0, 1));
                        return new BonePose(
                                rotation(0.32F * t, -0.18F * t, 0),
                                rotation(0.16F * t, -0.14F * t, 0),
                                // Right claw slashes diagonally across left forearm
                                joint(-2.2F * slash, 0.6F * t, -3.2F * t, -1.35F * t, 0.85F * (1.0F - 1.4F * slash), -0.45F * slash),
                                // Left forearm held horizontally across chest to be cut
                                joint(2.4F * t, 0.5F * t, -3.4F * t, -1.28F * t, -0.92F * t, 0.55F * t),
                                rotation(-0.12F * t, 0, 0.10F * t),
                                rotation(0.12F * t, 0, -0.10F * t),
                                0, -0.03F * t, 0, 0.05F * t, 0, 0, w);
                    } else if (rawPhase < 0.74F) {
                        float lift = smooth((rawPhase - 0.44F) / 0.30F);
                        return new BonePose(
                                rotation(0.36F * (1.0F - lift) - 0.22F * lift, 0, 0),
                                rotation(0.14F * (1.0F - lift) - 0.20F * lift, 0, 0),
                                joint(0.8F * lift, -1.4F * lift, -1.2F * (1.0F - lift), -1.35F - 1.45F * lift, -0.28F * lift, -0.30F * lift),
                                joint(-0.8F * lift, -1.4F * lift, -1.2F * (1.0F - lift), -1.28F - 1.50F * lift, 0.28F * lift, 0.30F * lift),
                                rotation(-0.18F * lift, 0, 0.14F * lift),
                                rotation(0.18F * lift, 0, -0.14F * lift),
                                0, 0.06F * lift, 0.04F * lift, -0.10F * lift, 0, 0, w);
                    } else {
                        float slam = smooth((rawPhase - 0.74F) / 0.26F);
                        return new BonePose(
                                rotation(-0.22F * (1.0F - slam) + 0.46F * slam, 0, 0),
                                rotation(-0.20F * (1.0F - slam) + 0.68F * slam, 0, 0),
                                joint(0, 1.8F * slam, -3.4F * slam, -2.80F * (1.0F - slam) - 0.45F * slam, -0.22F * slam, -0.28F * slam),
                                joint(0, 1.8F * slam, -3.4F * slam, -2.78F * (1.0F - slam) - 0.45F * slam, 0.22F * slam, 0.28F * slam),
                                rotation(-0.42F * slam, 0, 0.20F * slam),
                                rotation(0.36F * slam, 0, -0.20F * slam),
                                0, -0.15F * slam, -0.08F * slam, 0.18F * slam, 0, 0, w);
                    }
                } else {
                    float rec = 1.0F - smooth(rawPhase);
                    return new BonePose(
                            rotation(0.42F * rec, 0, 0),
                            rotation(0.62F * rec, 0, 0),
                            joint(0, 1.6F * rec, -3.0F * rec, -0.52F * rec, -0.20F * rec, -0.26F * rec),
                            joint(0, 1.6F * rec, -3.0F * rec, -0.52F * rec, 0.20F * rec, 0.26F * rec),
                            rotation(-0.36F * rec, 0, 0.18F * rec),
                            rotation(0.30F * rec, 0, -0.18F * rec),
                            0, -0.13F * rec, -0.06F * rec, 0.16F * rec, 0, 0, w);
                }
            }
        }
        // Wither Skeleton custom duel-swordsman poses: synced windup/swing, horizontal dash thrust, and ground-plunge ult!
        if (clip.hero.equals("wither_skeleton") && !clip.skill.isEmpty()) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("sidestep")) {
                float hold = witherParryActive(clip.owner.getId()) ? 1.0F : w;
                return witherParryPose(elapsed, hold);
            }
            if (clip.skill.equals("parry_counter")) {
                // Explosive diagonal greatsword counter-cleave sweeping out from the chest guard
                float sweep = smooth(Math.clamp(rawPhase / 0.38F, 0, 1));
                float settle = smooth(Math.clamp((rawPhase - 0.50F) / 0.50F, 0, 1));
                float env = 1.0F - settle;
                return new BonePose(
                        rotation(0.06F * env, -0.18F * sweep * env, 0),
                        rotation(0.18F * sweep * env, -0.45F * (1 - sweep) + 0.62F * sweep * env, 0.08F * sweep * env),
                        joint(-1.8F * sweep * env, 0, -3.2F * sweep * env,
                                (-1.24F * (1 - sweep) - 1.38F * sweep) * env, (0.68F - 1.78F * sweep) * env, (-0.54F + 0.96F * sweep) * env),
                        joint(0.8F * sweep * env, 0, -1.0F * env, -0.95F * env, 0.35F * sweep * env, 0.25F * env),
                        rotation(-0.24F * sweep * env, 0, 0.14F * env),
                        rotation(0.24F * sweep * env, 0, -0.14F * env),
                        0, -0.04F * sweep * env, -0.07F * sweep * env, 0.06F * sweep * env, (0.28F * sweep - 0.12F) * env, 0, w);
            }
            if (clip.skill.equals("edge")) {
                // Skill 1 (残月炭斩): deep right-shoulder coil during 7-tick windup -> explosive 360° whirlwind cleave!
                if (clip.windup) {
                    float coil = smooth(rawPhase);
                    return new BonePose(
                            rotation(0.06F * coil, -0.32F * coil, 0),
                            rotation(0.16F * coil, -0.68F * coil, -0.08F * coil),
                            joint(1.2F * coil, 0.2F * coil, 1.8F * coil, -1.28F * coil, -1.05F * coil, -0.68F * coil),
                            joint(-0.8F * coil, 0.2F * coil, -1.2F * coil, -1.05F * coil, 0.72F * coil, 0.35F * coil),
                            rotation(-0.24F * coil, 0, 0.16F * coil),
                            rotation(0.28F * coil, 0, -0.16F * coil),
                            0, -0.06F * coil, 0.05F * coil, 0.08F * coil, 0.42F * coil, 0, w);
                } else {
                    float spin = smooth(Math.clamp(rawPhase / 0.56F, 0, 1));
                    float settle = smooth(Math.clamp((rawPhase - 0.56F) / 0.44F, 0, 1));
                    float active = (float) Math.sin(spin * Math.PI);
                    float hold = 1.0F - settle;
                    float rootYaw = 0.42F * (1.0F - spin) - (float) (Math.PI * 2.0) * spin;
                    if (settle > 0) rootYaw = (float) Math.IEEEremainder(rootYaw, Math.PI * 2.0) * (1.0F - settle);
                    return new BonePose(
                            rotation(0.08F * active, 0.24F * active, 0),
                            rotation(0.20F * active, 0.52F * active, 0.10F * active),
                            // Extended horizontal sweeping greatsword arc
                            joint(-1.8F * active, 0, -2.4F * active, -1.48F * hold, 0.65F * active, -1.22F * active),
                            joint(0.8F * active, 0, -0.8F * active, -1.05F * hold, -0.42F * active, 0.95F * active),
                            rotation(-0.22F * active, 0, 0.20F * active),
                            rotation(0.26F * active, 0, -0.20F * active),
                            0, -0.04F * active, -0.05F * active, 0.06F * active, rootYaw, 0.06F * active, w);
                }
            }
            if (clip.skill.equals("scabbard")) {
                // Skill 3 (烬锋突刺): low forward lunge with sword blade pointed DEAD-LEVEL along the dash direction!
                // Note: vanilla handheld sword is angled ~35° upward at arm.xRot=0, so arm.xRot=+0.38F + forward torso lean
                // points the blade horizontally straight forward along the dash vector instead of upright!
                if (clip.windup) {
                    float crouch = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.14F * crouch, 0, 0),
                            rotation(0.32F * crouch, -0.24F * crouch, 0),
                            joint(0.4F * crouch, 0.4F * crouch, 2.0F * crouch, 0.58F * crouch, -0.18F * crouch, -0.12F * crouch),
                            joint(0, 0.2F * crouch, -1.4F * crouch, -0.85F * crouch, 0.35F * crouch, 0.22F * crouch),
                            rotation(-0.34F * crouch, 0, 0.12F * crouch),
                            rotation(0.38F * crouch, 0, -0.12F * crouch),
                            0, -0.09F * crouch, 0.06F * crouch, 0.12F * crouch, 0.14F * crouch, 0, w);
                } else {
                    float lunge = smooth(Math.clamp(rawPhase / 0.22F, 0, 1));
                    float slash = smooth(Math.clamp((rawPhase - 0.68F) / 0.22F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.82F) / 0.18F, 0, 1));
                    float dashHold = lunge * (1.0F - slash) * rec;
                    float sweep = slash * rec;
                    return new BonePose(
                            rotation(-0.22F * dashHold + 0.08F * sweep, -0.18F * sweep, 0),
                            rotation(0.42F * dashHold + 0.16F * sweep, -0.14F * dashHold + 0.56F * sweep, 0.06F * sweep),
                            // During dash: shoulder thrust forward (z=-3.8), arm pitched +0.36F so sword points straight forward!
                            // At landing: snaps into horizontal follow-through cleave
                            joint(-0.6F * dashHold - 1.8F * sweep, -0.8F * dashHold, -3.8F * dashHold - 2.2F * sweep,
                                    0.36F * dashHold - 1.42F * sweep, -0.06F * dashHold - 1.15F * sweep, -0.10F * dashHold + 0.48F * sweep),
                            joint(0.6F * dashHold, 0.4F * dashHold, 1.8F * dashHold,
                                    0.42F * dashHold - 0.75F * sweep, -0.22F * dashHold + 0.35F * sweep, 0.45F * dashHold + 0.30F * sweep),
                            rotation(-0.48F * dashHold + 0.20F * sweep, 0, 0.14F * dashHold),
                            rotation(0.56F * dashHold - 0.22F * sweep, 0, -0.14F * dashHold),
                            0, -0.09F * dashHold - 0.03F * sweep, -0.14F * dashHold - 0.06F * sweep,
                            0.18F * dashHold + 0.05F * sweep, 0.08F * dashHold - 0.26F * sweep, 0, w);
                }
            }
            if (clip.skill.equals("sentence")) {
                // Skill 4 (丧钟裁决): raise greatsword overhead with both hands -> forcefully plunge sword into the ground!
                // Then wrench it back up as the giant executioner blade slams down on the locked target!
                if (clip.windup) {
                    if (rawPhase < 0.42F) {
                        float lift = smooth(rawPhase / 0.42F);
                        return new BonePose(
                                rotation(-0.20F * lift, 0.14F * lift, 0),
                                rotation(-0.18F * lift, 0.24F * lift, 0),
                                joint(-0.4F * lift, -1.4F * lift, -0.6F * lift, -2.35F * lift, 0.28F * lift, -0.32F * lift),
                                joint(0.8F * lift, -1.2F * lift, -1.2F * lift, -2.18F * lift, -0.36F * lift, 0.24F * lift),
                                rotation(-0.18F * lift, 0, 0.14F * lift),
                                rotation(0.22F * lift, 0, -0.14F * lift),
                                0, 0.05F * lift, 0.04F * lift, -0.10F * lift, 0, 0, w);
                    } else {
                        float plunge = smooth(Math.clamp((rawPhase - 0.42F) / 0.32F, 0, 1));
                        float brace = smooth(Math.clamp((rawPhase - 0.74F) / 0.26F, 0, 1));
                        // Forceful downward plunge: torso bows deep, both hands drive sword straight into the earth!
                        return new BonePose(
                                rotation(-0.20F * (1 - plunge) + 0.42F * plunge, 0.14F * (1 - plunge), 0),
                                rotation(-0.18F * (1 - plunge) + 0.56F * plunge, 0.24F * (1 - plunge), 0),
                                joint(-0.4F * (1 - plunge) - 0.9F * plunge, -1.4F * (1 - plunge) + 1.4F * plunge,
                                        -0.6F * (1 - plunge) - 2.6F * plunge,
                                        -2.35F * (1 - plunge) - 0.22F * plunge + 0.12F * brace,
                                        0.28F * (1 - plunge) - 0.26F * plunge, -0.32F * (1 - plunge) + 0.08F * plunge),
                                joint(0.8F * (1 - plunge) + 0.9F * plunge, -1.2F * (1 - plunge) + 1.4F * plunge,
                                        -1.2F * (1 - plunge) - 2.6F * plunge,
                                        -2.18F * (1 - plunge) - 0.26F * plunge + 0.10F * brace,
                                        -0.36F * (1 - plunge) + 0.28F * plunge, 0.24F * (1 - plunge) - 0.08F * plunge),
                                rotation(-0.18F * (1 - plunge) - 0.46F * plunge, 0, 0.18F * plunge),
                                rotation(0.22F * (1 - plunge) + 0.42F * plunge, 0, -0.18F * plunge),
                                0, 0.05F * (1 - plunge) - 0.14F * plunge, -0.06F * plunge,
                                -0.10F * (1 - plunge) + 0.16F * plunge, 0, 0, w);
                    }
                } else {
                    // Wrench sword back up out of the cracked earth during recovery
                    float rec = 1.0F - smooth(rawPhase);
                    float pull = (float) Math.sin(Math.min(1.0F, rawPhase * 2.2F) * Math.PI);
                    return new BonePose(
                            rotation(0.38F * rec - 0.14F * pull, 0, 0),
                            rotation(0.52F * rec - 0.16F * pull, 0, 0),
                            joint(-0.8F * rec, 1.2F * rec - 0.8F * pull, -2.2F * rec,
                                    -0.25F * rec - 0.85F * pull, -0.22F * rec, 0),
                            joint(0.8F * rec, 1.2F * rec - 0.6F * pull, -2.2F * rec,
                                    -0.28F * rec - 0.65F * pull, 0.24F * rec, 0),
                            rotation(-0.40F * rec, 0, 0.16F * rec),
                            rotation(0.36F * rec, 0, -0.16F * rec),
                            0, -0.12F * rec + 0.03F * pull, -0.04F * rec, 0.14F * rec, 0, 0, w);
                }
            }
        }
        // Warden custom heavyweight deep-dark poses: stomp slam, listening crouch, chest-charge roar & yank, sonic charge!
        if (clip.hero.equals("warden") && !clip.skill.isEmpty()) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            float w = envelope(rawPhase, clip.windup);
            if (clip.skill.equals("tap")) {
                // Skill 1 (撼地盲叩): heavy rear-up + right-leg lift -> thunderous double-fist & foot stomp slam!
                if (clip.windup) {
                    float lift = smooth(rawPhase);
                    return new BonePose(
                            rotation(-0.26F * lift, 0, 0),
                            rotation(-0.22F * lift, 0, 0),
                            joint(0, -1.2F * lift, 0.6F * lift, -2.45F * lift, -0.28F * lift, -0.34F * lift),
                            joint(0, -1.2F * lift, 0.6F * lift, -2.45F * lift, 0.28F * lift, 0.34F * lift),
                            joint(0, -2.2F * lift, -1.8F * lift, -0.95F * lift, 0, 0.12F * lift),
                            rotation(0.20F * lift, 0, -0.10F * lift),
                            0, 0.07F * lift, 0.04F * lift, -0.12F * lift, 0, 0, w);
                } else {
                    float slam = smooth(Math.clamp(rawPhase / 0.24F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.36F) / 0.64F, 0, 1));
                    float hold = slam * rec;
                    float pre = (1.0F - slam) * rec;
                    return new BonePose(
                            rotation(-0.26F * pre + 0.32F * hold, 0, 0),
                            rotation(-0.22F * pre + 0.44F * hold, 0, 0),
                            joint(0, 1.4F * hold, -2.8F * hold, -2.45F * pre - 0.38F * hold, -0.24F * hold, -0.28F * hold),
                            joint(0, 1.4F * hold, -2.8F * hold, -2.45F * pre - 0.38F * hold, 0.24F * hold, 0.28F * hold),
                            joint(0, -2.2F * pre + 0.4F * hold, -1.8F * pre, -0.95F * pre + 0.35F * hold, 0, 0.14F * hold),
                            rotation(-0.34F * hold, 0, -0.12F * hold),
                            0, 0.07F * pre - 0.13F * hold, -0.06F * hold, -0.12F * pre + 0.16F * hold, 0, 0, w);
                }
            }
            if (clip.skill.equals("listen")) {
                // Skill 2 (幽匿听井): predatory listening crouch with head cocked sideways -> palm press to ground!
                if (clip.windup) {
                    float crouch = smooth(rawPhase);
                    float twitch = (float) Math.sin(elapsed * 1.45) * 0.07F * crouch;
                    return new BonePose(
                            rotation(0.24F * crouch, -0.28F * crouch + twitch, 0.26F * crouch),
                            rotation(0.34F * crouch, -0.14F * crouch, 0.06F * crouch),
                            joint(0, 0.8F * crouch, -1.6F * crouch, -0.95F * crouch, -0.24F * crouch, -0.20F * crouch),
                            joint(0, 0.6F * crouch, -0.8F * crouch, -0.58F * crouch, 0.28F * crouch, 0.24F * crouch),
                            rotation(-0.28F * crouch, 0, 0.14F * crouch),
                            rotation(0.24F * crouch, 0, -0.14F * crouch),
                            0, -0.11F * crouch, -0.04F * crouch, 0.12F * crouch, 0, 0, w);
                } else {
                    float press = (float) Math.sin(Math.min(1.0F, rawPhase * 2.2F) * Math.PI);
                    float rec = 1.0F - smooth(rawPhase);
                    return new BonePose(
                            rotation(0.18F * rec - 0.12F * press, -0.18F * rec, 0.18F * rec),
                            rotation(0.28F * rec + 0.16F * press, 0.18F * press, 0),
                            joint(0, 1.2F * press, -3.2F * press, -1.25F * press - 0.55F * rec, 0.16F * press, -0.18F * press),
                            joint(0, 0.4F * rec, -0.6F * rec, -0.45F * rec, 0.22F * rec, 0.20F * rec),
                            rotation(-0.24F * rec, 0, 0.14F * rec),
                            rotation(0.20F * rec, 0, -0.14F * rec),
                            0, -0.10F * rec - 0.04F * press, -0.06F * press, 0.10F * rec, 0, 0, w);
                }
            }
            if (clip.skill.equals("pursue")) {
                // Skill 3 (循声索命): windup reaches both giant arms forward toward marked prey -> violent two-handed backward YANK!
                if (clip.windup) {
                    float reach = smooth(rawPhase);
                    float tremble = (float) Math.sin(elapsed * 1.5) * 0.04F * reach;
                    return new BonePose(
                            rotation(0.16F * reach, tremble, 0),
                            rotation(0.24F * reach, 0, tremble * 0.5F),
                            joint(-0.6F * reach, 0.2F * reach, -4.2F * reach, -1.56F * reach, -0.18F * reach, -0.12F * reach),
                            joint(0.6F * reach, 0.2F * reach, -4.2F * reach, -1.56F * reach, 0.18F * reach, 0.12F * reach),
                            rotation(-0.18F * reach, 0, 0.14F * reach),
                            rotation(0.22F * reach, 0, -0.14F * reach),
                            0, -0.04F * reach, -0.08F * reach, 0.08F * reach, 0, 0, w);
                } else {
                    // Instant explosive snap backward right as chains snap taut (0 -> 0.22), hold taut haul (0.22 -> 0.58), heavy recovery settle!
                    float snap = smooth(Math.clamp(rawPhase / 0.22F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.56F) / 0.44F, 0, 1));
                    float pre = (1.0F - snap) * rec;
                    float yank = snap * rec;
                    return new BonePose(
                            rotation(0.16F * pre - 0.34F * yank, 0, 0),
                            rotation(0.24F * pre - 0.44F * yank, 0, 0),
                            joint(-0.6F * pre - 1.2F * yank, 0.2F * pre - 0.6F * yank, -4.2F * pre + 2.8F * yank,
                                    -1.56F * pre - 0.68F * yank, -0.18F * pre - 0.48F * yank, -0.12F * pre + 0.26F * yank),
                            joint(0.6F * pre + 1.2F * yank, 0.2F * pre - 0.6F * yank, -4.2F * pre + 2.8F * yank,
                                    -1.56F * pre - 0.68F * yank, 0.18F * pre + 0.48F * yank, 0.12F * pre - 0.26F * yank),
                            rotation(-0.36F * yank, 0, 0.18F * yank),
                            rotation(0.34F * yank, 0, -0.18F * yank),
                            0, -0.06F * yank, -0.08F * pre + 0.16F * yank, 0.08F * pre - 0.16F * yank, 0, 0, w);
                }
            }
            if (clip.skill.equals("sonic")) {
                // Skill 4 (贯岩灭世音爆): iconic Warden ribcage-opening chest charge -> explosive forward sonic roar recoil!
                if (clip.windup) {
                    float charge = smooth(Math.min(1.0F, rawPhase * 1.4F));
                    float tremble = (float) Math.sin(elapsed * 1.85) * (0.04F + 0.08F * rawPhase) * charge;
                    return new BonePose(
                            rotation(-0.46F * charge, tremble, 0),
                            rotation(-0.24F * charge, 0, tremble * 0.6F),
                            joint(1.2F * charge, -0.4F * charge, 1.8F * charge, -1.05F * charge, -0.65F * charge, -0.88F * charge + tremble),
                            joint(-1.2F * charge, -0.4F * charge, 1.8F * charge, -1.05F * charge, 0.65F * charge, 0.88F * charge - tremble),
                            rotation(0.20F * charge, 0, 0.20F * charge),
                            rotation(-0.18F * charge, 0, -0.20F * charge),
                            0, 0.03F * charge, 0.06F * charge, -0.14F * charge, 0, 0, w);
                } else {
                    float blast = smooth(Math.clamp(rawPhase / 0.20F, 0, 1));
                    float rec = 1.0F - smooth(Math.clamp((rawPhase - 0.30F) / 0.70F, 0, 1));
                    float snap = blast * rec;
                    return new BonePose(
                            rotation(0.28F * snap, 0, 0),
                            rotation(0.32F * snap, 0, 0),
                            joint(0.8F * snap, 0.4F * snap, -2.4F * snap, -1.42F * snap, -0.45F * snap, -0.58F * snap),
                            joint(-0.8F * snap, 0.4F * snap, -2.4F * snap, -1.42F * snap, 0.45F * snap, 0.58F * snap),
                            rotation(-0.22F * snap, 0, 0.18F * snap),
                            rotation(0.22F * snap, 0, -0.18F * snap),
                            0, -0.05F * snap, -0.08F * snap, 0.14F * snap, 0, 0, w);
                }
            }
        }
        // Pillager W (smokescreen): steady crossbow at waist with right hand, overhand grenade wind-up & snap throw with left hand!
        if (clip.hero.equals("pillager") && clip.skill.equals("smokescreen")) {
            float rawPhase = (float) Math.clamp(elapsed / Math.max(1.0, clip.duration), 0, 1);
            if (clip.windup) {
                float coil = smooth(Math.clamp(rawPhase / 0.34F, 0, 1));
                float snap = smooth(Math.clamp((rawPhase - 0.34F) / 0.30F, 0, 1));
                float follow = smooth(Math.clamp((rawPhase - 0.64F) / 0.36F, 0, 1));
                float back = coil * (1.0F - snap);
                float throwFwd = snap * (1.0F - 0.15F * follow);
                return new BonePose(
                        rotation(-0.08F * back + 0.08F * throwFwd, 0.24F * back - 0.22F * throwFwd, 0),
                        rotation(-0.08F * back + 0.22F * throwFwd, -0.34F * back + 0.38F * throwFwd, 0.06F * throwFwd),
                        // Right arm braces crossbow calmly at hip/waist
                        rotation(-0.56F - 0.06F * throwFwd, -0.12F - 0.10F * throwFwd, -0.05F),
                        // Left arm winds high back holding canister -> whips overhand forward to fling canister
                        joint(0.8F * back - 0.4F * throwFwd, -1.6F * back + 0.8F * throwFwd, 1.4F * back - 3.6F * throwFwd,
                                -0.16F - 2.38F * back - 0.48F * throwFwd, 0.12F + 0.32F * back - 0.28F * throwFwd, 0.06F - 0.36F * back + 0.16F * throwFwd),
                        rotation(0.18F * throwFwd - 0.12F * back, 0, 0.08F * throwFwd),
                        rotation(-0.20F * throwFwd + 0.14F * back, 0, -0.08F * throwFwd),
                        0, -0.04F * throwFwd, -0.05F * throwFwd, 0.06F * throwFwd, 0.22F * back - 0.18F * throwFwd, 0, 1.0F);
            } else {
                float rec = 1.0F - smooth(rawPhase);
                return new BonePose(
                        rotation(0.06F * rec, -0.18F * rec, 0),
                        rotation(0.18F * rec, 0.32F * rec, 0.05F * rec),
                        rotation(-0.58F - 0.04F * rec, -0.10F - 0.08F * rec, -0.045F),
                        joint(-0.3F * rec, 0.6F * rec, -2.8F * rec, -0.52F * rec - 0.16F * (1 - rec), -0.20F * rec + 0.12F * (1 - rec), 0.18F * rec),
                        rotation(0.14F * rec, 0, 0.06F * rec),
                        rotation(-0.16F * rec, 0, -0.06F * rec),
                        0, -0.03F * rec, -0.04F * rec, 0.05F * rec, -0.15F * rec, 0, 1.0F);
            }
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

    static boolean isTurnableChannelActive(int actor) {
        Clip clip = CLIPS.get(actor);
        if (!valid(actor, clip) || clipExpired(actor, clip) || !clip.windup || clip.skill.isEmpty()) return false;
        JsonObject def = ClientRoster.skill(clip.hero, clip.skill);
        return ClientRoster.flag(ClientRoster.object(def, "charge"), "allowTurn")
                || ClientRoster.flag(ClientRoster.object(def, "channel"), "allowTurn");
    }

    private static boolean isMovableNonTurningWindup(Clip clip) {
        if (clip == null || !clip.windup || clip.skill.isEmpty()) return false;
        JsonObject def = ClientRoster.skill(clip.hero, clip.skill);
        boolean hasChargeOrChannel = def.has("charge") || def.has("channel");
        if (!hasChargeOrChannel) return false;
        boolean allowTurn = ClientRoster.flag(ClientRoster.object(def, "charge"), "allowTurn")
                || ClientRoster.flag(ClientRoster.object(def, "channel"), "allowTurn");
        if (allowTurn) return false;
        JsonObject fp = ClientRoster.object(ClientRoster.object(def, "presentation"), "frameProfile");
        double moveMult = ClientRoster.number(fp, "windupMoveSpeedMult", 0);
        boolean moveWhileBuff = !ClientRoster.string(ClientRoster.object(def, "channel"), "moveWhileBuff", "").isEmpty();
        return moveMult > 0.01 || moveWhileBuff;
    }

    private record Facing(Vec3 direction,float weight) {}
    private static Facing facing(int actor) {
        checkWorld();
        Clip clip = CLIPS.get(actor);
        if (valid(actor,clip) && !clipExpired(actor,clip)
                && (clip.skill.isEmpty() || offensive(ClientRoster.skill(clip.hero,clip.skill)))) {
            // Turnable charge/channel: face live aim direction continuously so there is no snap at release.
            if (clip.windup && isTurnableChannelActive(actor)) {
                var mc = Minecraft.getInstance();
                LivingEntity entity = owner(actor);
                Vec3 live = mc.player != null && mc.player.getId() == actor
                        ? SkeletonClient.previewDirection()
                        : entity != null ? entity.getViewVector(1f) : clip.direction;
                return finiteDirection(live) ? new Facing(live, 1f) : null;
            }
            // Movable charge/channel that cannot redirect skill aim: face walking direction while charging/channeling,
            // then snap cleanly to the skill direction at the exact moment of release (clip.windup == false)!
            if (isMovableNonTurningWindup(clip)) return null;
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
        String actualHero = HeroAppearance.all().getOrDefault(actor, ClientDecoys.decoyHero(actor));
        if (living == null || !hero.equals(actualHero) || !CombatVisibility.entity(client, living)) return null;
        if (socket.equals("feet")) return feet;
        boolean right = living.getMainArm() == HumanoidArm.RIGHT;
        Vec3 posed = MotionSockets.offset(actor,right,true,partial,socket);
        if (posed != null) return feet.add(posed);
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
        Clip clip = CLIPS.get(actor);
        var mc = Minecraft.getInstance();
        boolean localTurnCharge = mc.player != null && mc.player.getId() == actor && SkeletonClient.isTurnableChargeHeld();
        boolean clipTurnCharge = isTurnableChannelActive(actor);
        if (localTurnCharge || clipTurnCharge) {
            LivingEntity living = owner(actor);
            if (living != null) {
                float partial = MatchClient.paused() ? 0 : mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
                float targetYaw = Mth.rotLerp(partial, living.yHeadRotO, living.yHeadRot);
                if (mc.player != null && mc.player.getId() == actor) {
                    Vec3 aim = MobaCamera.active() ? SkeletonClient.previewDirection() : living.getViewVector(partial);
                    if (aim != null && aim.horizontalDistanceSqr() > 1e-5) {
                        targetYaw = (float) Math.toDegrees(Math.atan2(-aim.x, aim.z));
                    }
                }
                CHARGE_TURNS.remove(actor);
                return targetYaw;
            }
        } else {
            CHARGE_TURNS.remove(actor);
        }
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
            float partial = MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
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
        BasicView basic = basicView(state.id);
        ActionView view = actionView(state.id);
        float limbAmbient = Math.clamp(1F - (basic != null ? basic.weight : view != null ? view.weight : 0F), 0F, 1F);
        ambient.head().apply(model.head,ambient.weight()); ambient.body().apply(model.body,ambient.weight());
        if (limbAmbient > 0.01F && !"pillager".equals(HeroAppearance.all().get(state.id))) {
            ambient.rightArm().apply(model.rightArm, ambient.weight() * limbAmbient);
            ambient.leftArm().apply(model.leftArm, ambient.weight() * limbAmbient);
            ambient.rightLeg().apply(model.rightLeg, ambient.weight() * limbAmbient);
            ambient.leftLeg().apply(model.leftLeg, ambient.weight() * limbAmbient);
        }
        model.head.xRot = renderPitch(state.id,model.head.xRot*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        model.head.yRot = renderHeadYaw(state.id,model.head.yRot*Mth.RAD_TO_DEG)*Mth.DEG_TO_RAD;
        BonePose pose = sample(state.id);
        if (!pose.active() && !MountedRiderMotion.layeredActor(state.id) && !ambient.active()) return;
        pose.head().apply(model.head, pose.weight());
        pose.body().apply(model.body, pose.weight());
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
            boolean aimed = ClientRoster.ranged(HeroAppearance.all().get(state.id), state.id);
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
        // The review pose already includes the full weight shift and recoil.
        if (MotionRenderer.equipped(hero,actor)) return FeedbackActionAdapters.receive(actor);
        if (dev.mobarena.fullmod.client.rig.MultiJointHumanoidRig.ownsFullRootPose(hero)) {
            return FeedbackActionAdapters.receive(actor);
        }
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
        return weaponOffset(actor, right, tip, (MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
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
        Vec3 posed = MotionSockets.offset(actor,right,tip,partialTick,"");
        if (posed != null) return posed;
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
        if (clip.hero.equals("wither_skeleton")) {
            // Fluid 3-hit connected greatsword combo (C0-continuous windup -> swing arc -> follow-through -> recovery!):
            // Step 0: High-right -> low-left diagonal forehand cleave
            // Step 1: Low-left -> high-right rising backhand sweep (flows directly from Step 0's finish!)
            // Step 2: Two-handed overhead execution chop (flows directly from Step 1's high finish!)
            int step = Math.floorMod(clip.serial, 3);
            float swing = view.released ? smooth(Math.clamp(view.recoveryProgress / 0.36F, 0, 1)) : 0F;
            float settle = view.released ? smooth(Math.clamp((view.recoveryProgress - 0.54F) / 0.46F, 0, 1)) : 0F;
            float env = view.released ? (1.0F - settle) : load;
            BonePose.Joint h, b, r, l;
            float rPitch, rYaw, rZ;
            if (step == 0) {
                // Windup: coil right shoulder high-back -> Release: diagonal cleave across to low-left
                float rPitchA = lerp(-2.12F, -0.58F, swing) * env;
                float rYawA = lerp(0.88F, -1.06F, swing) * env;
                float rRollA = lerp(-0.56F, 0.42F, swing) * env;
                float rZA = lerp(1.6F, -3.4F, swing) * env;
                float rXA = lerp(0.8F, -2.0F, swing) * env;
                r = joint(rXA, lerp(-0.8F, 0.6F, swing) * env, rZA, rPitchA, rYawA, rRollA);
                l = rotation(lerp(-0.95F, -0.52F, swing) * env, lerp(0.45F, -0.25F, swing) * env, lerp(0.28F, 0.18F, swing) * env);
                b = rotation(lerp(-0.10F, 0.22F, swing) * env, lerp(-0.46F, 0.48F, swing) * env, lerp(-0.06F, 0.08F, swing) * env);
                h = rotation(lerp(-0.06F, 0.08F, swing) * env, lerp(0.24F, -0.22F, swing) * env, 0);
                rYaw = lerp(-0.18F, 0.22F, swing) * env;
                rPitch = lerp(-0.03F, 0.06F, swing) * env;
                rZ = -0.06F * swing * env;
            } else if (step == 1) {
                // Windup: coil low-left -> Release: rising backhand slash sweeping up-right
                float rPitchA = lerp(-0.62F, -2.18F, swing) * env;
                float rYawA = lerp(-1.08F, 0.96F, swing) * env;
                float rRollA = lerp(0.52F, -0.58F, swing) * env;
                float rZA = lerp(-2.2F, -2.6F, swing) * env;
                float rXA = lerp(-2.2F, 1.4F, swing) * env;
                r = joint(rXA, lerp(0.8F, -1.0F, swing) * env, rZA, rPitchA, rYawA, rRollA);
                l = rotation(lerp(-0.55F, -1.10F, swing) * env, lerp(-0.30F, 0.42F, swing) * env, lerp(0.18F, 0.32F, swing) * env);
                b = rotation(lerp(0.18F, -0.14F, swing) * env, lerp(0.48F, -0.46F, swing) * env, lerp(0.08F, -0.08F, swing) * env);
                h = rotation(lerp(0.08F, -0.10F, swing) * env, lerp(-0.22F, 0.24F, swing) * env, 0);
                rYaw = lerp(0.20F, -0.20F, swing) * env;
                rPitch = lerp(0.04F, -0.05F, swing) * env;
                rZ = -0.05F * swing * env;
            } else {
                // Windup: lift overhead two-handed -> Release: heavy vertical execution chop downward
                float rPitchA = lerp(-2.68F, -0.34F, swing) * env;
                float rYawA = lerp(-0.18F, -0.22F, swing) * env;
                float rRollA = lerp(-0.18F, 0.14F, swing) * env;
                float rZA = lerp(0.4F, -3.6F, swing) * env;
                r = joint(lerp(-0.4F, -0.8F, swing) * env, lerp(-1.4F, 1.2F, swing) * env, rZA, rPitchA, rYawA, rRollA);
                l = joint(lerp(0.5F, 0.6F, swing) * env, lerp(-1.2F, 1.0F, swing) * env, lerp(-0.4F, -2.8F, swing) * env,
                        lerp(-2.42F, -0.42F, swing) * env, lerp(0.26F, 0.22F, swing) * env, lerp(0.16F, -0.10F, swing) * env);
                b = rotation(lerp(-0.22F, 0.36F, swing) * env, lerp(-0.08F, 0.12F, swing) * env, 0);
                h = rotation(lerp(-0.18F, 0.20F, swing) * env, 0, 0);
                rYaw = lerp(-0.06F, 0.08F, swing) * env;
                rPitch = lerp(-0.07F, 0.11F, swing) * env;
                rZ = -0.08F * swing * env;
            }
            return new BonePose(h, b, r, l, BonePose.Joint.ZERO, BonePose.Joint.ZERO,
                    0, -0.04F * swing * env, rZ, rPitch, rYaw, 0, view.weight);
        }
        if (clip.hero.equals("zombie")) {
            // Bare-handed undead alternating claw rakes (no weapon held!)
            boolean rightLead = (clip.serial & 1) == 0;
            float swipe = view.released ? contact : 0;
            BonePose.Joint lead = joint(rightLead ? -1.4F * swipe : 1.4F * swipe, 0,
                    view.released ? -4.2F * swipe : 1.0F * load,
                    view.released ? -1.65F * recover + 0.45F * (1 - recover) : -2.05F * load,
                    rightLead ? (view.released ? -0.95F * swipe : 0.62F * load) : (view.released ? 0.95F * swipe : -0.62F * load),
                    rightLead ? (view.released ? 0.42F * swipe : -0.52F * load) : (view.released ? -0.42F * swipe : 0.52F * load));
            BonePose.Joint off = rotation(-1.32F * (view.released ? recover : load),
                    rightLead ? -0.25F * load : 0.25F * load, rightLead ? 0.24F * load : -0.24F * load);
            BonePose.Joint b = rotation(0.16F * swipe,
                    (rightLead ? 1 : -1) * (view.released ? 0.36F * swipe : -0.28F * load), 0);
            BonePose.Joint h = rotation(0.08F * load - 0.10F * swipe, 0, 0);
            float rYaw = (rightLead ? 1 : -1) * (view.released ? 0.14F * swipe : -0.10F * load);
            return new BonePose(h, b, rightLead ? lead : off, rightLead ? off : lead,
                    BonePose.Joint.ZERO, BonePose.Joint.ZERO, 0, 0, -0.05F * view.impulse, 0.04F * swipe, rYaw, 0, view.weight);
        }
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
