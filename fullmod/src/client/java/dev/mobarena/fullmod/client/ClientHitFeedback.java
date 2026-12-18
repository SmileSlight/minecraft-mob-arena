package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.FeedbackProfile;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.visual.CameraImpact;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Private, bounded presentation of settled server facts. It never predicts or grants a combat result. */
public final class ClientHitFeedback {
    public record Reaction(String hurtProfile, String kind, String shield, String detail,
                           double strength, double progress, double dx, double dz) {}
    public record Visual(FeedbackPackets.Event event, FeedbackProfile profile, long start, long end, double pausedAtStart) {
        public double progress(long now) {
            boolean contact = event.kind().equals("hit") || event.kind().equals("shield_break") || event.kind().equals("block");
            double paused = contact ? Math.max(0, clockOffset(event.target(), event.targetUuid(), now) - pausedAtStart) : 0;
            return Math.clamp((now - start - paused * 50_000_000.0) / Math.max(1, end - start), 0, 1);
        }
    }
    private record Response(FeedbackPackets.Event event, FeedbackProfile profile, long start, long end, double pausedAtStart) {
        double progress(long now) {
            double paused = event.kind().equals("control") ? 0
                    : Math.max(0, clockOffset(event.target(), event.targetUuid(), now) - pausedAtStart);
            return Math.clamp((now - start - paused * 50_000_000.0) / Math.max(1, end - start), 0, 1);
        }
    }
    private record Flash(UUID uuid, long start, long end, int color, double scaleBump) {}
    private record NumberFrame(Vec3 at, Quaternionf facing, FormattedCharSequence text, int width, int color, float scale) {}
    private static final class NumberEntry {
        final FeedbackPackets.Event event; final long start; final int lane; float amount;
        NumberEntry(FeedbackPackets.Event event, long start, int lane) {
            this.event = event; this.start = start; this.lane = lane; this.amount = event.amount();
        }
    }
    // Vanilla keeps incrementing entity age in multiplayer. Store only the paused portion
    // of each currently loaded model's lifetime, including actors loaded partway through a pause.
    private static final Map<Integer, ModelTime> MODEL_TIMES = new HashMap<>();
    private static boolean modelsFrozen;
    private record ModelTime(int offset, int frozenAge, float stride, float speed) {
        float age(float raw) { return modelsFrozen ? frozenAge : raw - offset; }
    }

    private static void freezeModel(Entity entity) {
        if (!(entity instanceof LivingEntity living)) return;
        int id = entity.getId();
        ModelTime prior = MODEL_TIMES.get(id);
        int offset = prior == null ? 0 : prior.offset;
        MODEL_TIMES.put(id, new ModelTime(offset, Math.max(0, living.tickCount - offset),
                living.walkAnimation.position(0), living.walkAnimation.speed(0)));
    }

    private static void updateModelTime(ClientLevel level) {
        if (level == null || !MatchClient.playing()) {
            modelsFrozen = false;
            if (!MODEL_TIMES.isEmpty()) MODEL_TIMES.clear();
            return;
        }
        if (modelsFrozen == MatchClient.paused()) return;
        modelsFrozen = MatchClient.paused();
        if (modelsFrozen) {
            for (Entity entity : level.entitiesForRendering()) freezeModel(entity);
        } else {
            MODEL_TIMES.replaceAll((id, prior) -> {
                Entity entity = level.getEntity(id);
                return entity == null ? prior : new ModelTime(Math.max(0, entity.tickCount - prior.frozenAge), 0, 0, 0);
            });
        }
    }

    public static float modelAge(int actor, float age) {
        ModelTime time = MODEL_TIMES.get(actor);
        return time == null ? age : time.age(age);
    }

    public static void applyModelTime(LivingEntityRenderState state, int actor) {
        ModelTime time = MODEL_TIMES.get(actor);
        if (time == null) return;
        state.ageInTicks = time.age(state.ageInTicks);
        if (modelsFrozen) {
            state.walkAnimationPos = time.stride;
            state.walkAnimationSpeed = time.speed;
        }
    }

    private static final class Clock {
        final UUID uuid; long freezeUntil, nextFreeze, accounted = MatchClient.visualNanos(System.nanoTime()); double offset;
        Clock(UUID uuid) { this.uuid = uuid; }
        void account(long now) {
            offset += Math.max(0, Math.min(now, freezeUntil) - accounted) / 50_000_000.0;
            accounted = now;
        }
    }
    private static final Set<String> KINDS = Set.of("basic", "cast", "hit", "shield_absorb", "shield_break", "block",
            "heal", "resource", "cooldown", "control", "landing", "wall_slam");
    private static final Set<String> CONTROL_IDS = Set.of("slow", "root", "tether", "grounded", "stun", "silence", "disarm",
            "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private static final Map<Long, Boolean> SEEN = new LinkedHashMap<>();
    private static final Map<Integer, Clock> CLOCKS = new LinkedHashMap<>();
    private static final Map<Integer, Response> REACTIONS = new HashMap<>();
    private static final Map<Integer, Map<String, Response>> CONTROLS = new LinkedHashMap<>();
    private static final Map<Integer, Flash> FLASHES = new HashMap<>();
    private static final Map<String, FeedbackProfile> PROFILES = new LinkedHashMap<>();
    private static final List<Visual> VISUALS = new ArrayList<>();
    private static final List<NumberEntry> NUMBERS = new ArrayList<>();
    private static final RenderStateDataKey<List<NumberFrame>> NUMBER_FRAME = RenderStateDataKey.create();
    private static ClientLevel world;
    private static long revision = -1;
    private static boolean initialized;

    private ClientHitFeedback() {}

    public static void init() {
        if (initialized) return;
        initialized = true;
        MinionBountyFeedback.init();
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (modelsFrozen && level == world) freezeModel(entity);
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            if (level == world) MODEL_TIMES.remove(entity.getId());
        });
        WorldRenderEvents.END_EXTRACTION.register(ClientHitFeedback::extractNumbers);
        WorldRenderEvents.BEFORE_ENTITIES.register(ClientHitFeedback::renderNumbers);
    }

    public static void receive(FeedbackPackets.Event event, Minecraft client) {
        sameWorld(client);
        if (client.level == null || client.player == null || event.revision() != revision
                || !event.dimension().equals(client.level.dimension().identifier().toString())
                || !KINDS.contains(event.kind()) || SEEN.containsKey(event.id())
                || !Double.isFinite(event.x()) || !Double.isFinite(event.y()) || !Double.isFinite(event.z())
                || !Float.isFinite(event.dx()) || !Float.isFinite(event.dz()) || !Float.isFinite(event.amount())
                || event.amount() < 0 && !event.kind().equals("resource")
                || !CombatVisibility.region(client, new Vec3(event.x(), event.y(), event.z()))) return;
        String currentHero = HeroAppearance.all().get(event.actor());
        if (currentHero != null && !event.hero().isEmpty() && !currentHero.equals(event.hero())) return;
        // Do not retain unseen or absent targets waiting to reveal them later.
        if (!visible(event, client)) return;
        if (gain(event) && event.amount() == 0) return;
        MatchThreats.hit(event, client);
        SEEN.put(event.id(), Boolean.TRUE);
        trim(SEEN, 2048);
        long now = MatchClient.visualNanos(System.nanoTime());
        if (event.kind().equals("control") && event.amount() == 0) {
            Map<String, Response> current = CONTROLS.get(event.target());
            if (current != null) { current.remove(event.detail()); if (current.isEmpty()) CONTROLS.remove(event.target()); }
            dev.mobarena.fullmod.client.rig.ActorAnimatorStore.onControl(event.target(), event.detail(), 0.0);
            return;
        }
        if (event.kind().equals("control") && !CONTROL_IDS.contains(event.detail())) return;
        FeedbackProfile profile = confirmedRoundProfile(event, profile(event));
        var target = entity(client, event.target(), event.targetUuid());
        if (event.kind().equals("hit") && event.amount() > 0 || event.kind().equals("shield_break")
                || event.kind().equals("block")) {
            int duration = event.kind().equals("shield_break") ? profile.shieldOverride().breakHitstopMs()
                    : event.kind().equals("block") ? profile.shieldOverride().parryHitstopMs()
                    : event.basic() && event.tier().equals("light") ? Math.min(20, profile.hitstopMs()) : profile.hitstopMs();
            if (event.kind().equals("hit") && event.basic() && !event.tier().equals("light") && duration > 0)
                duration = Math.clamp(duration, 35, 65);
            duration = (int)(duration * client.options.screenEffectScale().get());
            freeze(client, event.target(), event.targetUuid(), duration, now);
            freeze(client, event.actor(), event.actorUuid(), duration, now);
        }
        if (target != null && (event.kind().equals("hit") && event.amount() > 0
                || event.kind().equals("shield_break") || event.kind().equals("control") || event.kind().equals("landing") || event.kind().equals("wall_slam"))) {
            String targetHero = HeroAppearance.all().getOrDefault(target.getId(), "");
            if (targetHero.isEmpty()) targetHero = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
            FeedbackProfile hurt = hurtProfile(targetHero);
            long duration = event.kind().equals("control")
                    ? (long)(Math.clamp(event.amount(), 1, 1200 * EngineClock.scale(client.level)) * EngineClock.nanosPerTick(client.level))
                    : event.kind().equals("landing") || event.kind().equals("wall_slam") ? 250_000_000L : 300_000_000L;
            Response old = REACTIONS.get(event.target());
            Response response = new Response(event, hurt, now, now + duration, clockOffset(event.target(), event.targetUuid(), now));
            if (event.kind().equals("control")) {
                // Different confirmed mechanics retain independent leases, so one cleanse/end cannot erase another.
                CONTROLS.computeIfAbsent(event.target(), unused -> new HashMap<>()).put(event.detail(), response);
                trim(CONTROLS, 256);
                dev.mobarena.fullmod.client.rig.ActorAnimatorStore.onControl(event.target(), event.detail(), duration / 1_000_000.0);
            } else if (old == null || old.progress(now) >= 1 || event.kind().equals("landing") || event.kind().equals("wall_slam")
                    || !old.event.kind().equals("landing") && !old.event.kind().equals("wall_slam"))
                REACTIONS.put(event.target(), response);
            trim(REACTIONS, 256);
            if (event.kind().equals("hit") || event.kind().equals("shield_break")) {
                dev.mobarena.fullmod.client.rig.ActorAnimatorStore.onHitRecoil(
                        event.target(), event.dx(), event.dz(), (float) strength(event));
            }
            if (event.kind().equals("hit")) {
                int flashMs = profile.hitFlash().durationMs();
                FLASHES.put(event.target(), new Flash(event.targetUuid(), now, now + flashMs * 1_000_000L,
                        color(profile.hitFlash().color()), profile.hitFlash().scaleBump()));
                trim(FLASHES, 256);
            }
        }
        if (VISUALS.size() >= 128) VISUALS.removeFirst();
        int life = gain(event) ? 650 : Math.max(220, profile.groundAnchor().decalDurationMs());
        if (!event.kind().equals("cast") && !event.kind().equals("basic")) {
            VISUALS.add(new Visual(event, profile, now, now + life * 1_000_000L, clockOffset(event.target(), event.targetUuid(), now)));
            dev.mobarena.fullmod.visual.Page1HeroVisuals.onConfirmedFeedback(event, now);
        }
        addNumber(event, client, now);
        sound(event, profile, client);
        CameraImpact.confirmed(event, profile);
    }

    private static FeedbackProfile profile(FeedbackPackets.Event event) {
        String key = event.hero() + "/" + (event.basic() ? "$weapon" : event.skill());
        FeedbackProfile cached = PROFILES.get(key);
        if (cached != null) return cached;
        JsonObject hero = ClientRoster.hero(event.hero());
        FeedbackProfile profile = FeedbackProfile.read(hero, event.basic() ? ClientRoster.object(hero, "weapon") : ClientRoster.skill(event.hero(), event.skill()));
        PROFILES.put(key, profile); trim(PROFILES, 512);
        return profile;
    }

    private static FeedbackProfile hurtProfile(String hero) {
        String key = hero + "/$hurt";
        FeedbackProfile cached = PROFILES.get(key);
        if (cached != null) return cached;
        FeedbackProfile profile = FeedbackProfile.read(ClientRoster.hero(hero));
        PROFILES.put(key, profile); trim(PROFILES, 512);
        return profile;
    }

    private static FeedbackProfile confirmedRoundProfile(FeedbackPackets.Event event, FeedbackProfile profile) {
        // The server marks only Pillager's actual fourth rounds fixed-critical. Never infer ammunition locally.
        if (!event.hero().equals("pillager") || !event.kind().equals("hit") || !event.tier().equals("heavy")
                || !event.detail().equals("critical") || !event.basic() && !event.skill().equals("curtain_salvo")) return profile;
        int stop = event.basic() ? 65 : 110, shakeMs = event.basic() ? 120 : 230;
        var camera = profile.cameraShake();
        var finalCamera = new FeedbackProfile.CameraShake(camera.amplitude(), camera.decay(), camera.frequency(),
                camera.durationMs() == 0 ? 0 : Math.max(camera.durationMs(), shakeMs), camera.falloffBlocks());
        return new FeedbackProfile(profile.archetype(), profile.hurtProfile(), profile.hurtMaterialSound(),
                profile.hitstopMs() == 0 ? 0 : Math.max(profile.hitstopMs(), stop), finalCamera, profile.groundAnchor(), profile.hitFlash(),
                profile.benefitReturnVfx(), profile.shieldOverride(), profile.soundLayers());
    }

    public static boolean gain(FeedbackPackets.Event event) {
        return event.kind().equals("heal") || event.kind().equals("resource") || event.kind().equals("cooldown");
    }

    public static boolean visible(FeedbackPackets.Event event, Minecraft client) {
        if (client.level == null || client.player == null) return false;
        Entity target = entity(client, event.target(), event.targetUuid());
        Entity actor = entity(client, event.actor(), event.actorUuid());
        if (event.target() >= 0 && !eligible(client, target)) return false;
        if (event.actor() >= 0 && !eligible(client, actor)) return false;
        if (gain(event)) {
            Entity beneficiary = entity(client, event.beneficiary(), event.beneficiaryUuid());
            return eligible(client, beneficiary) && (event.actor() == client.player.getId() || beneficiary == client.player);
        }
        return event.target() < 0 ? eligible(client, actor) : target != null;
    }

    private static boolean eligible(Minecraft client, Entity entity) {
        return entity instanceof LivingEntity living && CombatVisibility.feedback(client, living);
    }

    public static Entity entity(Minecraft client, int id, UUID uuid) {
        Entity entity = client.level == null || id < 0 ? null : client.level.getEntity(id);
        return entity != null && entity.getUUID().equals(uuid) ? entity : null;
    }

    private static void freeze(Minecraft client, int id, UUID uuid, int duration, long now) {
        if (duration <= 0 || entity(client, id, uuid) == null) return;
        Clock clock = CLOCKS.get(id);
        if (clock == null || !clock.uuid.equals(uuid)) { clock = new Clock(uuid); CLOCKS.put(id, clock); trim(CLOCKS, 256); }
        clock.account(now);
        // Repeated shotgun pellets and DoT cannot hold an animator indefinitely.
        if (now >= clock.nextFreeze) {
            clock.freezeUntil = now + Math.clamp(duration, 0, 120) * 1_000_000L;
            clock.nextFreeze = now + 180_000_000L;
        }
    }

    public static double animationTicks(int actor, double originalTicks) {
        Clock clock = CLOCKS.get(actor);
        if (clock == null) return originalTicks;
        clock.account(MatchClient.visualNanos(System.nanoTime()));
        return originalTicks - clock.offset;
    }

    private static double clockOffset(int actor, UUID uuid, long now) {
        Clock clock = CLOCKS.get(actor);
        if (clock == null || !clock.uuid.equals(uuid)) return 0;
        clock.account(now);
        return clock.offset;
    }

    public static Reaction reaction(int actor) {
        Response response = REACTIONS.get(actor);
        long now = MatchClient.visualNanos(System.nanoTime());
        if (response != null && (response.progress(now) >= 1 || !visible(response.event, Minecraft.getInstance()))) response = null;
        boolean landing = response != null && (response.event.kind().equals("landing") || response.event.kind().equals("wall_slam"));
        if (!landing) {
            Map<String, Response> controls = CONTROLS.get(actor);
            if (controls != null) for (Response control : controls.values())
                if (now < control.end && visible(control.event, Minecraft.getInstance())
                        && (response == null || !response.event.kind().equals("control")
                        || controlPriority(control.event.detail()) > controlPriority(response.event.detail()))) response = control;
        }
        if (response == null) return null;
        FeedbackPackets.Event event = response.event;
        return new Reaction(response.profile.hurtProfile(), event.kind(), event.shield(),
                event.kind().equals("hit") ? event.basic() ? "basic" : "skill" : event.detail(), strength(event),
                response.progress(now), event.dx(), event.dz());
    }

    private static int controlPriority(String mechanic) {
        return switch (mechanic) { case "airborne" -> 100; case "suppression" -> 90; case "grab" -> 80;
            case "stun" -> 70; case "sleep" -> 60; case "fear" -> 55; case "charm" -> 50; case "taunt" -> 45;
            case "root" -> 40; case "tether" -> 35; case "grounded" -> 30; case "silence" -> 20; case "disarm" -> 15;
            case "blind" -> 10; default -> 5; };
    }

    public static int flashColor(int actor) {
        Flash flash = FLASHES.get(actor);
        if (flash == null || !eligible(Minecraft.getInstance(), entity(Minecraft.getInstance(), actor, flash.uuid))) return 0;
        long now = MatchClient.visualNanos(System.nanoTime());
        if (now >= flash.end) return 0;
        int alpha = (int)(180 * (double)(flash.end - now) / Math.max(1, flash.end - flash.start));
        return alpha << 24 | flash.color & 0xffffff;
    }

    public static float flashScale(int actor) {
        Flash flash = FLASHES.get(actor);
        if (flash == null || !eligible(Minecraft.getInstance(), entity(Minecraft.getInstance(), actor, flash.uuid))) return 1;
        long now = MatchClient.visualNanos(System.nanoTime());
        if (now >= flash.end) return 1;
        return (float)(1 + flash.scaleBump * (double)(flash.end - now) / Math.max(1, flash.end - flash.start));
    }

    public static double strength(FeedbackPackets.Event event) {
        return switch (event.tier()) { case "execute" -> 1; case "heavy" -> .85; case "medium" -> .6; default -> .35; };
    }

    public static List<Visual> visuals() { return List.copyOf(VISUALS); }

    public static void tick(Minecraft client) {
        sameWorld(client);
        updateModelTime(client.level);
        long now = MatchClient.visualNanos(System.nanoTime());
        VISUALS.removeIf(value -> value.progress(now) >= 1 || !visible(value.event, client));
        NUMBERS.removeIf(value -> now - value.start >= 850_000_000L || !visible(value.event, client));
        REACTIONS.values().removeIf(value -> value.progress(now) >= 1 || !visible(value.event, client));
        CONTROLS.values().removeIf(values -> { values.values().removeIf(value -> now >= value.end || !visible(value.event, client)); return values.isEmpty(); });
        FLASHES.entrySet().removeIf(entry -> now >= entry.getValue().end || entity(client, entry.getKey(), entry.getValue().uuid) == null);
        CLOCKS.entrySet().removeIf(entry -> entity(client, entry.getKey(), entry.getValue().uuid) == null);
    }

    public static void clear(int actor) {
        CLOCKS.remove(actor); REACTIONS.remove(actor); CONTROLS.remove(actor); FLASHES.remove(actor);
        VISUALS.removeIf(value -> involves(value.event, actor)); NUMBERS.removeIf(value -> involves(value.event, actor));
    }

    private static boolean involves(FeedbackPackets.Event event, int actor) {
        return event.actor() == actor || event.target() == actor || event.beneficiary() == actor;
    }

    public static void clear() {
        modelsFrozen = false; MODEL_TIMES.clear();
        SEEN.clear(); CLOCKS.clear(); REACTIONS.clear(); CONTROLS.clear(); FLASHES.clear(); PROFILES.clear(); VISUALS.clear(); NUMBERS.clear(); CameraImpact.clear();
        world = Minecraft.getInstance().level; revision = ArenaCatalog.clientSnapshot().revision();
    }

    private static void sameWorld(Minecraft client) {
        if (world != client.level || revision != ArenaCatalog.clientSnapshot().revision()) clear();
    }

    private static <K, V> void trim(Map<K, V> map, int limit) {
        while (map.size() > limit) map.remove(map.keySet().iterator().next());
    }

    private static void addNumber(FeedbackPackets.Event event, Minecraft client, long now) {
        if (event.amount() == 0 || !(event.kind().equals("hit") || event.kind().equals("shield_absorb") || gain(event))
                || event.actor() != client.player.getId() && event.target() != client.player.getId()
                && event.beneficiary() != client.player.getId()) return;
        int owner = gain(event) ? event.beneficiary() : event.target();
        boolean[] used = new boolean[12];
        for (NumberEntry entry : NUMBERS) if ((gain(entry.event) ? entry.event.beneficiary() : entry.event.target()) == owner)
            used[entry.lane] = true;
        int lane = 0;
        while (lane < used.length && used[lane]) lane++;
        if (lane == used.length) {
            for (int i = NUMBERS.size() - 1; i >= 0; i--) {
                NumberEntry entry = NUMBERS.get(i);
                if (entry.event.target() == event.target() && entry.event.beneficiary() == event.beneficiary()
                        && entry.event.kind().equals(event.kind()) && entry.event.damageKind().equals(event.damageKind())) {
                    entry.amount += event.amount(); return;
                }
            }
            return;
        }
        if (NUMBERS.size() >= 64) NUMBERS.removeFirst();
        NUMBERS.add(new NumberEntry(event, now, lane));
    }

    private static void extractNumbers(WorldExtractionContext context) {
        var client = Minecraft.getInstance();
        List<NumberFrame> frame = new ArrayList<>();
        if (client.options.hideGui || client.player == null) { context.worldState().setData(NUMBER_FRAME, List.of()); return; }
        long now = MatchClient.visualNanos(System.nanoTime());
        List<double[]> occupied = new ArrayList<>();
        for (NumberEntry entry : NUMBERS) {
            if (!visible(entry.event, client)) continue;
            double progress = (now - entry.start) / 850_000_000.0;
            if (progress < 0 || progress >= 1) continue;
            Entity owner = entity(client, gain(entry.event) ? entry.event.beneficiary() : entry.event.target(),
                    gain(entry.event) ? entry.event.beneficiaryUuid() : entry.event.targetUuid());
            if (owner == null || owner.distanceToSqr(context.camera().position()) > 48 * 48) continue;
            // Fixed independent lanes occupy a billboard grid; successive pellets never reuse an active lane.
            double side = (entry.lane % 3 - 1) * .88;
            double rise = entry.lane / 3 * .34 + progress * .42;
            Vector3f offset = new Vector3f((float)side, (float)rise, 0).rotate(context.camera().rotation());
            Vec3 at = owner.getPosition((MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false)))
                    .add(0, owner.getBbHeight() + .35, 0).add(offset.x, offset.y, offset.z);
            boolean critical = entry.event.tier().equals("execute") || entry.event.detail().equals("critical");
            String prefix = gain(entry.event) ? entry.event.kind().equals("cooldown") ? "CD −" : entry.amount < 0 ? "−" : "+"
                    : entry.event.kind().equals("shield_absorb") ? "◇ " : critical ? "✦ " : "";
            float amount = Math.abs(entry.amount);
            String text = prefix + (amount >= 100 || amount == Math.rint(amount)
                    ? String.format(Locale.ROOT, "%.0f", amount) : String.format(Locale.ROOT, "%.1f", amount))
                    + (entry.event.kind().equals("cooldown") ? "s" : "");
            var component = Component.literal(text);
            String benHero = gain(entry.event) ? HeroAppearance.all().getOrDefault(entry.event.beneficiary(), entry.event.hero()) : "";
            boolean creeperGunpowder = entry.event.kind().equals("resource") && "creeper".equals(benHero);
            if (entry.event.damageKind().equals("true") || critical || creeperGunpowder) component.withStyle(ChatFormatting.BOLD);
            int width = client.font.width(component);
            float scale = critical ? .023f * 1.35f : .023f;
            Quaternionf facing = new Quaternionf(context.camera().rotation());
            Quaternionf inverse = new Quaternionf(facing).conjugate();
            boolean placed = false;
            for (int attempt = 0; attempt < 12; attempt++) {
                Vec3 delta = at.subtract(context.camera().position());
                Vector3f local = new Vector3f((float)delta.x, (float)delta.y, (float)delta.z).rotate(inverse);
                var forward = context.camera().forwardVector();
                double facingDepth = delta.x * forward.x() + delta.y * forward.y() + delta.z * forward.z();
                if (facingDepth <= .05) break;
                double depth = Math.max(.25, facingDepth);
                double halfWidth = (width * scale * .5 + .045) / depth, height = .29 / depth;
                double sx = local.x / depth, sy = local.y / depth;
                double[] rectangle = {sx - halfWidth, sy - height, sx + halfWidth, sy + height};
                boolean collision = false;
                for (double[] existing : occupied)
                    if (rectangle[0] < existing[2] && rectangle[2] > existing[0] && rectangle[1] < existing[3] && rectangle[3] > existing[1]) {
                        collision = true; break;
                    }
                if (!collision) { occupied.add(rectangle); placed = true; break; }
                Vector3f up = new Vector3f(0, .62f, 0).rotate(facing);
                at = at.add(up.x, up.y, up.z);
            }
            if (!placed) continue;
            int rgb = gain(entry.event) ? entry.event.kind().equals("heal") ? 0x75ffa3
                    : entry.event.kind().equals("cooldown") ? 0xffe18a
                    : creeperGunpowder ? 0x353940
                    : (entry.event.kind().equals("resource") && "charged_creeper".equals(benHero)) ? 0x2B7CFF
                    : 0x75d7ff
                    : entry.event.kind().equals("shield_absorb") ? shieldColor(entry.event.shield()) & 0xffffff
                    : switch (entry.event.damageKind()) { case "magic" -> 0xc4a9ff; case "true" -> 0xffffff; default -> 0xffd3a2; };
            int alpha = (int)(255 * Math.min(1, (1 - progress) * 4));
            frame.add(new NumberFrame(at, facing, component.getVisualOrderText(), width, alpha << 24 | rgb, scale));
        }
        context.worldState().setData(NUMBER_FRAME, List.copyOf(frame));
    }

    private static void renderNumbers(WorldRenderContext context) {
        List<NumberFrame> frame = context.worldState().getData(NUMBER_FRAME);
        if (frame == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        for (NumberFrame number : frame) {
            poses.pushPose(); poses.translate(number.at.x - eye.x, number.at.y - eye.y, number.at.z - eye.z);
            poses.mulPose(number.facing); poses.scale(number.scale, -number.scale, number.scale);
            context.commandQueue().submitText(poses, -number.width / 2f, 0, number.text, true,
                    Font.DisplayMode.NORMAL, LightTexture.FULL_BRIGHT, number.color, 0, 0);
            poses.popPose();
        }
    }

    private static void sound(FeedbackPackets.Event event, FeedbackProfile profile, Minecraft client) {
        // Use the standard sound manager/category; the user's master=0 remains authoritative.
        if (client.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return;
        if (CastAudio.feedback(event, client)) return;
        float pitch = (float)(profile.soundLayers().pitchMin() + client.level.random.nextDouble()
                * (profile.soundLayers().pitchMax() - profile.soundLayers().pitchMin()));
        // WINDUP/CAST already play the wings and release at the bee. Contact adds weight only at a real target.
        if (event.hero().equals("bee") && event.skill().equals("sting") && !event.basic()) {
            if (event.kind().equals("cast")) return;
            if (event.kind().equals("hit")) {
                play("", "minecraft:entity.player.attack.knockback", event, client, .30F, .88F * pitch);
                return;
            }
        }
        if (event.kind().equals("basic") || event.kind().equals("cast")) {
            play(profile.soundLayers().cast(), "minecraft:entity.player.attack.sweep", event, client, .32f, pitch); return;
        }
        if (gain(event)) {
            play(event.amount() < 0 ? "" : profile.benefitReturnVfx().audioCue(),
                    event.amount() < 0 ? "minecraft:block.respawn_anchor.deplete" : "minecraft:block.amethyst_block.chime", event, client, .28f, pitch); return;
        }
        if (event.kind().equals("control")) {
            String sound = switch (event.detail()) {
                case "stun", "sleep" -> "minecraft:block.bell.resonate";
                case "silence" -> "minecraft:block.fire.extinguish";
                case "disarm" -> "minecraft:entity.item.break";
                case "fear" -> "minecraft:entity.enderman.stare";
                default -> "minecraft:block.chain.hit";
            };
            play("", sound, event, client, .22f, pitch); return;
        }
        if (event.kind().equals("block")) {
            play(profile.shieldOverride().parrySound(), "minecraft:item.shield.block", event, client, .6f, pitch); return;
        }
        if (event.kind().equals("shield_absorb")) {
            play("", "minecraft:block.amethyst_block.hit", event, client, .28f, pitch); return;
        }
        if (!(event.kind().equals("hit") || event.kind().equals("shield_break") || event.kind().equals("landing") || event.kind().equals("wall_slam"))) return;
        String material = profile.hurtMaterialSound();
        Entity target = entity(client, event.target(), event.targetUuid());
        if (target != null) {
            String hero = HeroAppearance.all().getOrDefault(target.getId(), BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath());
            material = hurtProfile(hero).hurtMaterialSound();
        }
        play(event.kind().equals("shield_break") ? "minecraft:item.shield.break" : profile.soundLayers().transientSound(),
                material.isEmpty() ? "minecraft:entity.player.attack.strong" : material, event, client, .48f, pitch);
        if (!event.basic() || !event.tier().equals("light"))
            play(profile.soundLayers().sub(), "minecraft:block.note_block.basedrum", event, client, .22f, Math.max(.5f, pitch * .65f));
        if (event.tier().equals("execute"))
            play("", "minecraft:block.bell.use", event, client, .32f, Math.min(1.6f, pitch * 1.3f));
    }

    private static void play(String id, String fallback, FeedbackPackets.Event event, Minecraft client, float volume, float pitch) {
        Identifier key = Identifier.tryParse(id.isEmpty() ? fallback : id);
        if (key == null || !BuiltInRegistries.SOUND_EVENT.containsKey(key)) return;
        Vec3 origin = gain(event) && client.player.getId() == event.beneficiary() ? client.player.position().add(0, .7, 0)
                : new Vec3(event.x(), event.y() + .6, event.z());
        client.level.playLocalSound(origin.x, origin.y, origin.z, BuiltInRegistries.SOUND_EVENT.getValue(key),
                SoundSource.PLAYERS, volume, pitch, false);
    }

    public static int color(String text) { return 0xff000000 | Integer.parseUnsignedInt(text.substring(1), 16); }
    public static int shieldColor(String shield) {
        return switch (shield) { case "physical" -> 0xffffa453; case "magic" -> 0xffc998ff; case "black" -> 0xff716989;
            case "spell" -> 0xffffda6a; case "projectile" -> 0xff75caff; default -> 0xffe6f5f0; };
    }
}
