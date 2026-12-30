package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.presets.RosterGuards;
import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.vfx.presets.AuthoredVfx;
import dev.mobarena.fullmod.vfx.presets.RosterSignatures;
import dev.mobarena.fullmod.vfx.presets.RosterVfx;
import dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientObjects;
import dev.mobarena.fullmod.client.ClientTerrain;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.DefaultCostumes;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.PowerParticleOption;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.ArrayDeque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Independent skill stages become translucent native GPU geometry at the local frame rate. */
public final class NativeSkillScenes {
    private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material) {}
    private record Attached(Wire.Fx fx, long start, long updated, long accentNanos) {
        long duration(int maxTicks, long tickNanos) {
            return Math.max(accentNanos, Math.clamp(fx.duration(), 1, maxTicks) * tickNanos);
        }
    }
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/SkillScenes");
    private static JsonObject ART = new JsonObject();
    private static boolean loaded;
    private static final Map<String, Attached> ATTACHED = new LinkedHashMap<>();
    private static long duelCollapseNanos() {
        return Math.round(1_000_000_000d * WitherSkeletonVfx.seconds("duelCollapse"));
    }
    private record DyingDuel(Vec3 center, double radius, double ageAtEnd, double startCollapse, long startNanos) {}
    private static final List<DyingDuel> DYING_DUELS = new ArrayList<>();
    private static final Map<JsonArray, List<Face>> MESHES = new IdentityHashMap<>();
    private static final ArrayDeque<JsonArray> MESH_ORDER = new ArrayDeque<>();
    private static final Map<String, Long> PARTICLE_LEASES = new LinkedHashMap<>();
    private static long particleTick = Long.MIN_VALUE;
    private static int particlesThisTick;
    private static final ParticleOptions DRAGON_BREATH = PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, .65f);
    private static final int MAX_ATTACHED = 256, MAX_CACHED_LAYERS = 512, MAX_LAYER_FACES = 1536;

    private NativeSkillScenes() {}

    static boolean has(String hero, String skill) {
        return has(hero, skill, ClientRoster.skill(hero, skill));
    }

    static boolean has(String hero, String skill, JsonObject definition) {
        if (SixHeroVisuals.handles(hero, skill)) return SkillGpuRenderer.available();
        return SkillGpuRenderer.available() && !definition.has("itemModel")
                && !ClientRoster.string(ClientRoster.object(definition, "clientFx"), "scene", "").equals("none")
                && !profile(hero, skill).isEmpty();
    }

    static boolean hasObject(String kind) {
        ensureLoaded();
        return SkillGpuRenderer.available() && ClientRoster.object(ART, "objects").has(kind);
    }

    public static void warmup() {
        ensureLoaded();
    }

    static boolean hasAttached(String kind) {
        return SkillGpuRenderer.available() && supportsAttached(kind);
    }

    private static boolean supportsAttached(String kind) {
        ensureLoaded();
        if (kind.startsWith("status:")) {
            if (SixHeroVisuals.status(kind.substring(7))) return true;
            if (kind.equals("status:stray_frost_v19") || BiomeStatusVisuals.handles(kind.substring(7))) return true;
            JsonObject rule = ClientRoster.object(ClientRoster.object(ART, "statuses"), kind.substring(7));
            return !rule.isEmpty() && !ClientRoster.flag(rule, "hidden");
        }
        if (kind.startsWith("visual:")) return signatureHandled(kind) || ClientRoster.object(ART, "visuals").has(kind.substring(7));
        return false;
    }

    private static boolean signatureHandled(String kind) {
        return SignatureVisuals.handles(kind) || RosterVfx.route(kind) != null;
    }

    public static boolean signatureFollowsActor(String kind) {
        return SignatureVisuals.followsActor(kind);
    }

    static boolean privateStackStatus(String key) {
        JsonObject rule = ArenaCatalog.clientSnapshot().buff(key);
        return ClientRoster.flag(rule, "privateMark") || List.of("mark", "debuff").contains(ClientRoster.string(rule, "kind", ""))
                && ClientRoster.number(rule, "maxStacks", 1) > 1;
    }

    public static void fx(Wire.Fx fx) {
        GpuSkillFx.sameWorld();
        String kind = fx.kind();
        // The owner's private mark packet drives the waveform, including re-entry into team vision.
        if (kind.equals("status:sculk_echo")) return;
        if (kind.equals("bee_sting_ward")) { BeeStingVisuals.ward(fx); return; }
        if (kind.equals("shield_style_end:universal:bee_sting") || kind.equals("shield_end:universal"))
            BeeStingVisuals.endWard(fx.owner());
        if (kind.equals("clear")) { end(fx.owner()); return; }
        if (kind.startsWith("status_end:") || kind.startsWith("shield_end:") || kind.startsWith("shield_style_end:")) {
            if (kind.equals("shield_style_end:damage_block:skeleton") || kind.equals("shield_end:damage_block")) {
                dev.mobarena.fullmod.client.rig.ActorAnimatorStore.clearSkeletonShove(fx.owner());
            }
            if (kind.equals("shield_style_end:damage_block:wither_skeleton") || kind.equals("shield_end:damage_block")) {
                WitherSkeletonVfx.endParryArc(fx.owner());
            }
            String start = kind.replace("_end:", ":");
            ATTACHED.values().removeIf(value -> value.fx.owner() == fx.owner() && value.fx.kind().equals(start));
            if (kind.startsWith("shield_end:")) {
                String prefix = "shield_style:" + kind.substring("shield_end:".length()) + ":";
                ATTACHED.values().removeIf(value -> value.fx.owner() == fx.owner() && value.fx.kind().startsWith(prefix));
            }
            return;
        }
        if (!(kind.startsWith("status:") || kind.startsWith("shield:") || kind.startsWith("shield_style:") || kind.startsWith("visual:"))
                || !finite(new Vec3(fx.x(), fx.y(), fx.z()))) return;
        String key = kind.startsWith("visual:") ? SignatureVisuals.eventKey(fx) : fx.owner() + ":" + kind;
        long now = GpuSkillFx.visualTimeNanos();
        // Ghast has one live ball, bell and stance per caster. Their paired impact or
        // final-ammo event is the authoritative end even if the original lease is longer.
        if ("visual:v23_wither_blue_boom".equals(kind) && fx.duration()>0)
            retireSignatures(fx.owner(),"visual:v23_wither_blue_skull");
        if (kind.startsWith("visual:v23_ghast_") && RosterVfx.enabled("ghast")) {
            switch (kind) {
                case "visual:v23_ghast_fireball_boom", "visual:v23_ghast_double_volley" -> {
                    retireSignatures(fx.owner(), "visual:v23_ghast_fireball");
                    retireSignatures(fx.owner(), "visual:v23_ghast_double_volley");
                }
                case "visual:v23_ghast_bell_boom" -> retireSignatures(fx.owner(), "visual:v23_ghast_bell");
                case "visual:v23_ghast_artillery_orbs" -> {
                    if (fx.duration() <= 0) retireSignatures(fx.owner(), "visual:v23_ghast_ritual_stance");
                }
            }
        }
        if (fx.duration() <= 0) {
            if ("visual:v23_guardian_fusion".equals(kind)) {
                for (var it = ATTACHED.values().iterator(); it.hasNext();) {
                    Attached reflected = it.next();
                    if (reflected.fx.owner() == fx.owner() && SignatureVisuals.fusionRefraction(reflected.fx)) {
                        endSignature(reflected);
                        it.remove();
                    }
                }
            }
            Attached removed = ATTACHED.remove(key);
            if ("visual:v19_duel".equals(kind)) {
                if (removed != null) {
                    enqueueDyingDuel(removed, now);
                } else {
                    for (var it = ATTACHED.values().iterator(); it.hasNext();) {
                        Attached a = it.next();
                        if (a.fx.owner() == fx.owner() && "visual:v19_duel".equals(a.fx.kind())) {
                            enqueueDyingDuel(a, now);
                            it.remove();
                        }
                    }
                }
            } else if (removed != null) endSignature(removed);
            if (SignatureVisuals.beam(kind) && fx.dx() == 0 && fx.dy() == 0 && fx.dz() == 0) {
                retireSignatures(fx.owner(), kind);
            }
            return;
        }
        if (kind.equals("shield_style:damage_block:wither_skeleton")) {
            var mc = Minecraft.getInstance();
            float durSec = (float) EngineClock.ticksToSeconds(fx.duration(), mc.level);
            Entity e = mc.level == null ? null : mc.level.getEntity(fx.owner());
            Vec3 pos = e != null ? e.position() : new Vec3(fx.x(), fx.y(), fx.z());
            float yaw = e != null ? dev.mobarena.fullmod.vfx.core.VfxInstance.yawFromDirection(e.getLookAngle()) : 0.0F;
            WitherSkeletonVfx.startParryArc(fx.owner(), pos, yaw, durSec);
            return;
        }
        Attached previous = ATTACHED.get(key);
        if (previous == null && ATTACHED.size() >= MAX_ATTACHED)
            endSignature(ATTACHED.remove(ATTACHED.keySet().iterator().next()));
        boolean restart = previous == null || kind.startsWith("visual:") && !SignatureVisuals.persistent(fx);
        long accentNanos = 0;
        if (kind.startsWith("visual:") && signatureHandled(kind) && !benchmarkSignature(kind)
                && !SignatureVisuals.persistent(fx) && !SignatureVisuals.travels(kind)) {
            double seconds = EngineClock.ticksToSeconds(fx.duration(), Minecraft.getInstance().level);
            double presentation = RosterSignatures.signatureDuration(kind, seconds);
            if (presentation > seconds) accentNanos = Math.round(presentation * 1e9);
        }
        ATTACHED.put(key, new Attached(fx, restart ? now : previous.start, now, accentNanos));
        if (restart && kind.startsWith("visual:")) {
            SkillEnvironmentFx.onSignatureFx(fx, now);
            HeroVfxParticles.onSignatureFx(fx);
        }
    }

    private static boolean benchmarkSignature(String kind) {
        return "visual:v19_duel".equals(kind) || "visual:v23_wither_riposte".equals(kind)
                || "visual:v23_wither_riposte_hit".equals(kind);
    }

    private static String resolvedSignature(String kind) {
        return switch (kind) {
            case "visual:v23_guardian_laser_live", "visual:v23_guardian_laser_prism" -> "visual:v23_guardian_laser";
            case "visual:v23_villager_tether_live" -> "visual:v23_villager_tether";
            case "visual:v23_horse_hook_live" -> "visual:v23_horse_hook";
            case "visual:v23_nautilus_hook_live" -> "visual:v23_nautilus_hook";
            default -> kind;
        };
    }

    /** All signature visual events keep their 3D solid sculpted meshes (surface/surfaceGradient) alongside stylized shaders. */
    private static boolean signatureProp(String kind) {
        return SignatureVisuals.handles(kind);
    }

    private static void endSignature(Attached value) {
        Wire.Fx fx = value.fx;
        if (!SignatureVisuals.persistent(fx) || "visual:v19_duel".equals(fx.kind())) return;
        RosterVfx.signatureEnd(resolvedSignature(fx.kind()), fx.owner(), new Vec3(fx.x(), fx.y(), fx.z()));
    }

    private static void retireSignatures(int actor, String kind) {
        for (var it = ATTACHED.values().iterator(); it.hasNext();) {
            Attached value = it.next();
            if (value.fx.owner() != actor || kind != null && !kind.equals(value.fx.kind())) continue;
            endSignature(value);
            it.remove();
        }
    }

    private static void enqueueDyingDuel(Attached duel, long now) {
        if (duel == null || DYING_DUELS.size() >= 16) return;
        var client = Minecraft.getInstance();
        long tickNanos = client.level == null ? 50_000_000L : EngineClock.nanosPerTick(client.level);
        int maxAttachedTicks = 12000 * (client.level == null ? 1 : EngineClock.scale(client.level));
        long length = Math.clamp(duel.fx.duration(), 1, maxAttachedTicks) * tickNanos;
        long remaining = length - (now - duel.updated);
        // If already collapsed to near-zero at natural timer expiry, do not double-play the collapse animation.
        if (remaining <= 25_000_000L) return;
        double startCollapse = remaining < duelCollapseNanos()
                ? Math.clamp(1.0 - (remaining / (double) duelCollapseNanos()), 0.0, 0.95)
                : 0.0;
        double age = Math.max(0.0, (now - duel.start) / 50_000_000.0);
        double radius = duel.fx.dx();
        DYING_DUELS.add(new DyingDuel(new Vec3(duel.fx.x(), duel.fx.y(), duel.fx.z()), radius, age, startCollapse, now));
    }

    public static void clear() {
        ATTACHED.clear();
        DYING_DUELS.clear();
        CreeperVeil.clear();
        PARTICLE_LEASES.clear();
        particlesThisTick = 0;
        HeroVfxParticles.reset();
        BeeStingVisuals.clear();
        PageSkillParticle.clear();
    }
    static void reload() { loaded = false; MESHES.clear(); MESH_ORDER.clear(); PARTICLE_LEASES.clear(); PageSkillParticle.clear(); }
    public static void end(int actor) {
        CreeperVeil.end(actor);
        BeeStingVisuals.endWard(actor);
        PageSkillParticle.end(actor);
        retireSignatures(actor, null);
        PARTICLE_LEASES.keySet().removeIf(key -> key.startsWith(actor + ":"));
    }

    static JsonObject profile(String hero, String skill) {
        ensureLoaded();
        return ClientRoster.object(ClientRoster.object(ClientRoster.object(ART, "skills"), hero), skill);
    }

    private static boolean customFootprint(String hero, String skill) {
        return switch (hero) {
            case "pillager" -> true;
            case "witch" -> skill.equals("q") || skill.equals("e");
            case "illusioner", "bogged", "parched", "creeper", "charged_creeper" -> true;
            case "stray" -> skill.equals("snowshoe") || skill.equals("thaw");
            case "ender_dragon" -> skill.equals("breath") || skill.equals("glide") || skill.equals("perch_cataclysm");
            default -> false;
        };
    }

    static JsonObject groundStyle(JsonObject scene) {
        return ClientRoster.object(ClientRoster.object(scene, "visual"), "groundFx");
    }

    private static void bindStyle(JsonObject area, JsonObject scene, String hero, String skill) {
        JsonObject style = groundStyle(scene);
        if (style.isEmpty()) return;
        area.add("_pageStyle", style);
        area.addProperty("_pageHero", hero);
        area.addProperty("_pageSkill", skill);
    }

    private static Vec3 castSocket(Entity actor, String hero, String skill, JsonObject style, float partial) {
        if (actor == null || style.isEmpty()) return null;
        return PlayerActions.castOrigin(actor.getId(), hero, skill, ClientRoster.string(style,"socket","body"),
                actor.getPosition(partial), partial);
    }

    static boolean motionImpact(String hero, String skill, JsonObject definition, int phase, int flags) {
        return phase == Wire.CUE_IMPACT && (flags & Wire.CUE_TERMINAL) != 0
                && (hero.equals("creeper") && skill.equals("leap")
                    || hero.equals("cave_spider") && skill.equals("burrow") || definition.has("motionEffect") || hero.equals("bee") && skill.equals("wingbeat")
                    || hero.equals("drowned") && skill.equals("shore"));
    }

    static int visualTicks(String hero, String skill, int phase, int requested) {
        String key = phase == Wire.CUE_CAST ? "castTicks" : phase == Wire.CUE_IMPACT ? "impactTicks" : "";
        JsonObject visual = ClientRoster.object(profile(hero, skill), "visual");
        return key.isEmpty() || !visual.has(key) ? requested
                : (int)Math.clamp(ClientRoster.number(visual, key, requested), 1, 80);
    }

    static int residueTicks(String hero, String skill) {
        if (SignatureVisuals.placementOnly(hero, skill)) return 0;
        if (hero.equals("drowned") && skill.equals("surge") || hero.equals("elder_guardian") && skill.equals("ray")
                || hero.equals("killer_rabbit") && skill.equals("nap") || hero.equals("ghast") && skill.equals("updraft")) return 10;
        if (hero.equals("guardian") && skill.equals("flick")) return 10;
        if (hero.equals("blaze") && skill.equals("cage")) return 12;
        if (hero.equals("killer_rabbit") && skill.equals("sneeze")) return 10;
        if (hero.equals("iron_golem") && skill.equals("poppy")) return 10;
        int releaseTail = Page3HeroVisuals.releaseTail(hero, skill);
        if (releaseTail > 0) return releaseTail;
        int landingTail = Page4HeroVisuals.landingTail(hero, skill);
        if (landingTail > 0) return landingTail;
        if (hero.equals("zombified_piglin") && skill.equals("warrant")) return 12;
        if (hero.equals("wither_skeleton") && skill.equals("sentence")) return 12;
        if (hero.equals("drowned") && skill.equals("riptide")) return 9;
        if (hero.equals("spider") && skill.equals("snare")) return 18;
        if (hero.equals("zombie") && skill.equals("carrion")) return 32;
        if (hero.equals("zombie") && skill.equals("rend")) return 16;
        if (hero.equals("skeleton") && skill.equals("palisade")) return 18;
        return (int)Math.clamp(ClientRoster.number(ClientRoster.object(profile(hero, skill), "visual"), "fieldTailTicks", 0), 0, 40);
    }

    static void stingSocket(GpuSkillFx.Geometry out, String stage, Vec3 at, Vec3 heading,
                            double age, double progress,float alpha,float partial) {
        renderLayers(out,layers(profile("bee","sting"),stage),new JsonObject(),at,heading,null,age,
                Math.clamp(progress,0,.9999),alpha,false,-1,false,-1,partial);
    }

    static boolean layered(String hero, String skill) {
        return ClientRoster.flag(ClientRoster.object(profile(hero, skill), "visual"), "layered");
    }

    static float fieldAlpha(String hero, String skill, double remaining) {
        return residueTicks(hero, skill) > 0 ? 1 : (float)Math.min(1, remaining / 5.0);
    }

    static float residueAlpha(String hero, String skill, double progress) {
        if (!ExpansionScenes.handles(hero) && !groundStyle(profile(hero,skill)).isEmpty())
            return (float)Math.pow(1-Math.clamp(progress,0,1),2);
        double hold = Math.clamp(ClientRoster.number(ClientRoster.object(profile(hero, skill), "visual"), "tailHold", .35), 0, .8);
        double fade = Math.clamp((progress - hold) / Math.max(.1, 1 - hold), 0, 1);
        return (float)(1 - fade * fade * (3 - 2 * fade));
    }

    static void residue(GpuSkillFx.Geometry out, String hero, String skill, JsonObject area,
                        Vec3 at, Vec3 heading, Entity actor, double ageTicks, double tailAge, float alpha,
                        int serial, int flags, float partial) {
        if (SignatureVisuals.placementOnly(hero, skill) || !CombatVisibility.region(Minecraft.getInstance(), at)) return;
        if (SixHeroVisuals.handles(hero, skill)) {
            SixHeroVisuals.field(out, skill, area, at, heading, ageTicks + tailAge, alpha, true);
            return;
        }
        if (hero.equals("drowned") && skill.equals("riptide")) {
            DrownedTideVisuals.breakWave(out, at, heading, ClientRoster.number(area, "radius", 1.5), tailAge / 9, alpha);
            return;
        }
        // Charged Creeper idle passive ring must never leave an oversized 4-block residue decal!
        if (hero.equals("charged_creeper") && skill.equals("anger_hit")) return;
        // Only a confirmed shot gets a coin. Interruptions must close the lock immediately.
        if (hero.equals("piglin") && skill.equals("payout")) return;
        int landingTail = Page4HeroVisuals.landingTail(hero, skill);
        if (landingTail > 0) {
            double age = Math.max(0, ageTicks - ClientRoster.number(area, "delay", 0)) + tailAge;
            double fade = Math.clamp((tailAge / landingTail - .35) / .65, 0, 1);
            Page4HeroVisuals.draw(out, hero, skill, area, Wire.CUE_FIELD_START, false, at, heading, actor,
                    age, 1, (float)(1 - fade * fade * (3 - 2 * fade)), null, flags, -1, serial, partial);
            return;
        }
        int releaseTail = Page3HeroVisuals.releaseTail(hero, skill);
        if (releaseTail > 0) {
            double age = Math.max(0, ageTicks - ClientRoster.number(area, "delay", 0)) + tailAge;
            double fade = Math.clamp((tailAge - releaseTail * .32) / (releaseTail * .68), 0, 1);
            Page3HeroVisuals.draw(out, hero, skill, area, Wire.CUE_FIELD_START, false, at, heading, actor,
                    age, 1, (float)(1 - fade * fade * (3 - 2 * fade)), null, flags, serial, partial);
            return;
        }
        JsonObject scene = profile(hero, skill);
        if (ClientRoster.flag(area,"_pageGroundTail") && !Page2HeroVisuals.ownsGround(hero, skill)
                && !customFootprint(hero, skill)
                && !Page1HeroVisuals.ownsFootprint(hero, skill))
            PageSkillDecals.draw(out,groundStyle(scene),area,"residue",at,heading,actor,-1,
                    ageTicks - ClientRoster.number(area,"delay",0) + tailAge,0,null,partial);
        int meshTail = residueTicks(hero,skill);
        if (ExpansionScenes.handles(hero)) {
            if (meshTail > 0 && tailAge < meshTail) {
                // A short hit's material keeps moving as the combat volume closes.
                // Never reattach a dying field to the moving player or generate another impact.
                double activeAge = Math.max(0, ageTicks - ClientRoster.number(area, "delay", 0)) + tailAge;
                ExpansionScenes.draw(out, hero, skill, area, Wire.CUE_FIELD_END, false, at, heading, actor,
                        activeAge, tailAge / meshTail, alpha, null, flags, -1, serial, partial);
            }
            return;
        }
        boolean pageCustom = Page1HeroVisuals.handles(hero, skill) || Page2HeroVisuals.handles(hero)
                || Page4HeroVisuals.handles(hero) || hero.equals("skeleton") && skill.equals("palisade");
        double customTail = pageCustom ? Math.max(10.0, meshTail) : meshTail;
        if (pageCustom && tailAge < customTail) {
            double activeAge = Math.max(0, ageTicks - ClientRoster.number(area, "delay", 0)) + tailAge;
            float resAlpha = (float)Math.pow(1 - Math.clamp(tailAge / customTail, 0, 1), 2);
            if (Page1HeroVisuals.handles(hero, skill))
                Page1HeroVisuals.draw(out, hero, skill, area, Wire.CUE_FIELD_START, false, at, heading, actor,
                        activeAge, Math.clamp(activeAge / customTail, 0, 1), resAlpha, null, flags, partial);
            else if (Page2HeroVisuals.handles(hero))
                Page2HeroVisuals.residue(out, hero, skill, area, at, heading, actor,
                        activeAge, tailAge, resAlpha, flags, partial);
            else if ((hero.equals("zombified_piglin") && skill.equals("warrant"))
                    || (hero.equals("wither_skeleton") && skill.equals("sentence"))
                    || (hero.equals("spider") && skill.equals("snare"))
                    || (hero.equals("zombie") && (skill.equals("carrion") || skill.equals("rend"))))
                Page4HeroVisuals.draw(out, hero, skill, area, Wire.CUE_FIELD_START, false, at, heading, actor,
                        activeAge, Math.clamp(tailAge / customTail, 0, 1), resAlpha, null, flags | Wire.CUE_TERMINAL, -1, serial, partial);
            else if (hero.equals("skeleton") && skill.equals("palisade"))
                Page3HeroVisuals.draw(out, hero, skill, area, Wire.CUE_FIELD_START, false, at, heading, actor,
                        activeAge, Math.clamp(tailAge / customTail, 0, 1), resAlpha, null, flags | Wire.CUE_TERMINAL, serial, partial);
        }
        if (meshTail <= 0 || tailAge >= meshTail) return;
        if (!groundStyle(scene).isEmpty()) alpha = (float)Math.pow(1-Math.clamp(tailAge/meshTail,0,1),2);
        HeroMotionFx.submit(out, hero, skill, "residue", area, at, heading, actor, tailAge,
                tailAge / meshTail, alpha, partial, serial, flags);
        if (Page1HeroVisuals.ownsFootprint(hero, skill) || Page2HeroVisuals.ownsGround(hero, skill)) return;
        JsonArray fields = layers(scene, "field");
        if (fields.isEmpty()) return;
        JsonObject frame = area.deepCopy();
        bindStyle(frame, scene, hero, skill);
        frame.addProperty("_visualTail", true);
        frame.addProperty("_empowered", (flags & Wire.CUE_EMPOWERED) != 0);
        renderLayers(out, fields, frame, at, heading, actor, ageTicks, .9999, alpha, false,
                -1, false, serial, partial);
    }

    /** Bounded vanilla accents consume only real cue/object/region positions. */
    static void particles(String hero, String skill, int phase, int actorId, int serial, Vec3 at, Vec3 heading) {
        if (AuthoredVfx.owns(hero)) return;
        if ((phase == Wire.CUE_FIELD_START || phase == Wire.CUE_FIELD_END)
                && SignatureVisuals.placementOnly(hero, skill)) return;
        String stage = phase == Wire.CUE_WINDUP ? "windup" : phase == Wire.CUE_CAST ? "cast" : phase == Wire.CUE_IMPACT ? "impact"
                : phase == Wire.CUE_PROJECTILE ? "projectile" : phase == Wire.CUE_FIELD_START ? "field"
                : phase == Wire.CUE_FIELD_END ? "residue" : "";
        if (stage.isEmpty() || skill.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        Entity actor = level == null ? null : level.getEntity(actorId);
        boolean emitterPhase = phase == Wire.CUE_CAST || phase == Wire.CUE_WINDUP;
        if (emitterPhase && (!(actor instanceof LivingEntity living) || !CombatVisibility.entity(Minecraft.getInstance(),living))) return;
        JsonObject scene = profile(hero, skill);
        // Real cells own the particles on walls and on the creeping cave web.
        if (phase == Wire.CUE_FIELD_START && ClientRoster.flag(ClientRoster.object(scene, "visual"), "layered")
                && usesTerrain(layers(scene, stage))) return;
        String key = actorId + ":" + serial + ":" + phase + ":" + Math.round(at.x * 4) + ":" + Math.round(at.y * 4) + ":" + Math.round(at.z * 4);
        JsonObject style = groundStyle(scene);
        JsonObject runtime = ClientRegions.definition(actorId, serial);
        JsonObject particleArea = ClientRoster.object(runtime == null ? ClientRoster.skill(hero,skill) : runtime,"area");
        boolean delayed = ClientRoster.number(particleArea,"delay",0) > 0;
        if (phase == Wire.CUE_FIELD_START) {
            if ("follow".equals(ClientRoster.string(particleArea, "anchor", ""))
                    && (!(actor instanceof LivingEntity living) || !CombatVisibility.entity(Minecraft.getInstance(),living))) return;
            if (delayed) stage = "warning";
            else if (List.of("projectile","path").contains(ClientRoster.string(particleArea,"anchor",""))) stage = "projectile";
        }
        if (emitterPhase && !style.isEmpty()) {
            Vec3 socket = castSocket(actor,hero,skill,style,(MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
            if (socket != null) at = socket;
        } else if (phase == Wire.CUE_CAST && hero.equals("ender_dragon") && skill.equals("breath")) {
            at = dragonMouth(actor, (MatchClient.paused() ? 0 : Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)));
            if (at == null) return;
        }
        // During a windup keep the authored socket sparks. Full-footprint debris belongs to the
        // release, never the preview. Delayed regions emit it as they actually cross their timer.
        if (phase != Wire.CUE_FIELD_END && phase != Wire.CUE_WINDUP && !stage.equals("warning")
                && !(delayed && phase == Wire.CUE_CAST)) {
            HeroVfxParticles.emitSkill(hero, skill, particleArea, phase, at, heading, false);
        }
        if (stage.equals("warning")) SkinEffects.clear();
        emit(scene, stage, key, actorId, at, heading);
    }

    static Vec3 dragonMouth(Entity actor, float partial) {
        if (!(actor instanceof LivingEntity caster) || !CombatVisibility.entity(Minecraft.getInstance(), caster)
                || !"ender_dragon".equals(HeroAppearance.all().get(caster.getId()))) return null;
        Vec3 socket = DefaultCostumes.anatomyOffset(caster.getId(), true, true, partial);
        return socket == null ? null : caster.getPosition(partial)
                .add(socket.add(ClientMotion.visualOffset(caster.getId())).scale(caster.getScale()));
    }

    private static boolean usesTerrain(JsonArray layers) {
        for (var item : layers) if (ClientRoster.string(item.getAsJsonObject(), "space", "").equals("terrain")) return true;
        return false;
    }

    private static boolean beginEmission(String key, long tick) {
        if (PARTICLE_LEASES.getOrDefault(key, Long.MIN_VALUE) == tick) return false;
        PARTICLE_LEASES.put(key, tick);
        while (PARTICLE_LEASES.size() > 512) PARTICLE_LEASES.remove(PARTICLE_LEASES.keySet().iterator().next());
        return true;
    }

    private static void emit(JsonObject scene, String stage, String key, int actorId, Vec3 at, Vec3 heading) {
        if (MatchClient.paused()) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || client.player == null || !finite(at) || at.distanceToSqr(client.player.position()) > 48 * 48
                || !CombatVisibility.region(client, at)) return;
        long tick = MatchClient.gameTime(level.getGameTime()) / EngineClock.scale(level);
        if (particleTick != tick) { particleTick = tick; particlesThisTick = 0; }
        if (particlesThisTick >= 64) return;
        JsonObject accents = ClientRoster.object(ClientRoster.object(scene, "visual"), "particles");
        JsonObject accent = ClientRoster.object(accents, stage);
        int count = (int)Math.clamp(ClientRoster.number(accent, "count", 0), 0, 12);
        ParticleOptions type = switch (ClientRoster.string(accent, "type", "")) {
            case "ash" -> ParticleTypes.ASH;
            case "smoke" -> ParticleTypes.SMOKE;
            case "flame" -> ParticleTypes.SMALL_FLAME;
            case "electric" -> ParticleTypes.ELECTRIC_SPARK;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "splash" -> ParticleTypes.SPLASH;
            case "crit" -> ParticleTypes.CRIT;
            case "spore" -> ParticleTypes.SPORE_BLOSSOM_AIR;
            case "soul" -> ParticleTypes.SOUL;
            case "cloud" -> ParticleTypes.CLOUD;
            case "wax" -> ParticleTypes.WAX_ON;
            case "honey" -> ParticleTypes.FALLING_HONEY;
            case "slime" -> ParticleTypes.ITEM_SLIME;
            case "bubble_pop" -> ParticleTypes.BUBBLE_POP;
            case "dragon_breath" -> DRAGON_BREATH;
            default -> null;
        };
        if (type == null || count == 0 || !beginEmission(key, tick)) return;
        Vec3 forward = finite(heading) && heading.lengthSqr() > 1e-8 ? heading.normalize() : Vec3.ZERO;
        JsonObject style = groundStyle(scene);
        if (!style.isEmpty()) {
            particlesThisTick += PageSkillParticle.emit(client,actorId,style,accent,
                    Math.min(64-particlesThisTick,count),at,forward);
            return;
        }
        for (int i = 0; i < count && particlesThisTick < 64; i++, particlesThisTick++) {
            double angle = i * 2.399963 + (tick % 17) * .17, radius = .05 + (i % 3) * .045;
            double x = Math.cos(angle), z = Math.sin(angle);
            level.addParticle(type, at.x + x * radius, at.y + .05 + (i % 4) * .035, at.z + z * radius,
                    forward.x * .018 + x * .015, .018 + (i % 3) * .006, forward.z * .018 + z * .015);
        }
    }

    static boolean draw(GpuSkillFx.Geometry out, String hero, String skill, JsonObject definition, int phase,
                        Vec3 at, Vec3 direction, Entity actor, double ageTicks, double progress, float alpha,
                        ClientRegions.Sample region, int serial, int flags, float partial) {
        if (!has(hero, skill, definition)) return false;
        if ((phase == Wire.CUE_FIELD_START || phase == Wire.CUE_FIELD_END)
                && SignatureVisuals.placementOnly(hero, skill)) return true;
        if (!CombatVisibility.region(Minecraft.getInstance(), at)) return true;
        if (SixHeroVisuals.handles(hero, skill)) {
            if (phase == Wire.CUE_FIELD_START && region != null)
                SixHeroVisuals.field(out, skill, region.area(), at, direction, actor, partial, ageTicks, alpha, false);
            else if (phase != Wire.CUE_FIELD_START)
                SixHeroVisuals.action(out, hero, skill, phase, at, direction, ageTicks, progress, alpha);
            return true;
        }
        JsonObject scene = profile(hero, skill);
        if (scene.isEmpty() || definition.has("itemModel")) return false;
        JsonObject fx = ClientRoster.object(definition, "clientFx");
        if (ClientRoster.string(fx, "scene", "").equals("none")) return false;
        JsonObject area = ClientRoster.object(definition, "area");
        String stage = switch (phase) {
            case Wire.CUE_WINDUP -> "windup";
            case Wire.CUE_IMPACT -> "impact";
            case Wire.CUE_PROJECTILE -> "projectile";
            case Wire.CUE_FIELD_START -> ageTicks < ClientRoster.number(area, "delay", 0) ? "warning"
                    : List.of("projectile", "path").contains(ClientRoster.string(area, "anchor", "")) ? "projectile" : "field";
            default -> (flags & Wire.CUE_TERMINAL) != 0 ? "impact" : "cast";
        };
        JsonArray layers = layers(scene, stage);
        if (layers.isEmpty() && stage.equals("field")) layers = layers(scene, "cast");
        if (layers.isEmpty() && stage.equals("projectile")) layers = layers(scene, "cast");
        Vec3 geometryAt = at, heading = direction;
        boolean released = false;
        if (phase == Wire.CUE_CAST && (flags & Wire.CUE_TERMINAL) == 0
                && !definition.has("motionEffect") && !Page1HeroVisuals.powderBurst(hero, skill)
                && !SignatureVisuals.placementOnly(hero, skill)
                && !(hero.equals("ender_dragon") && skill.equals("perch_cataclysm"))) {
            var release = actor == null ? null : ClientRegions.release(actor.getId(), serial);
            if (release != null) { geometryAt = release.center(); heading = release.direction(); released = true; }
        }
        if ((flags & Wire.CUE_TERMINAL) != 0) {
            area = area.deepCopy();
            JsonObject trail = ClientRoster.object(definition, "powderTrail"), salvo = ClientRoster.object(definition, "salvo");
            JsonObject travel = ClientRoster.object(definition, "travel");
            boolean terminalFan = ClientRoster.string(travel, "finishShape", "").equals("cone")
                    || ClientRoster.string(area, "shape", "").equals("line_fan");
            double radius = !trail.isEmpty() ? ClientRoster.number(trail, "blastRadius", 2)
                    : !salvo.isEmpty() ? ClientRoster.number(salvo, (flags & Wire.CUE_EMPOWERED) != 0 ? "finaleRadius" : "radius", 2.2)
                    : ClientRoster.number(travel, "finishRadius", ClientRoster.number(area, "radius", 1));
            area.addProperty("radius", radius);
            if (terminalFan) {
                area.addProperty("shape", "cone");
                area.addProperty("endLength", ClientRoster.number(travel, "finishLength", radius));
                area.addProperty("endAngle", ClientRoster.number(travel, "finishAngle", ClientRoster.number(area, "endAngle", 140)));
            } else {
                area.addProperty("shape", "sphere");
            }
        }
        area = area.deepCopy();
        area.addProperty("_empowered", ClientRoster.flag(definition, "_empowered") || (flags & Wire.CUE_EMPOWERED) != 0);
        if (stage.equals("warning")) area.addProperty("_warning", true);
        area.addProperty("_consumedBuff", (flags & Wire.CUE_CONSUMED) != 0
                ? ClientRoster.string(definition, "consumeBuff", "") : ClientRoster.string(definition, "_consumedBuff", ""));
        double delay = ClientRoster.number(area, "delay", 0);
        double stageAge = stage.equals("field") || stage.equals("projectile") && region != null ? Math.max(0, ageTicks - delay) : ageTicks;
        double duration = Math.max(1, ClientRoster.number(area, "duration", 12) - delay);
        if (phase == Wire.CUE_FIELD_START) progress = stage.equals("warning") ? ageTicks / Math.max(1, delay) : stageAge / duration;
        int target = region == null ? -1 : region.target();
        if (actor != null) target = ClientStatusCounts.cueTarget(actor.getId(), serial, target);
        if ("elder_guardian".equals(hero) && "reef".equals(skill) && phase == Wire.CUE_WINDUP) {
            Entity locked = target < 0 ? null : GpuSkillFx.visibleActor(target);
            if (locked == null) return true;
            geometryAt = locked.getPosition(partial);
            if (!CombatVisibility.region(Minecraft.getInstance(),geometryAt)) return true;
        }
        boolean v2Owned = dev.mobarena.fullmod.server.EngineV2Mechanics.ownsCast(definition);
        boolean gallop = ExpansionScenes.gallop(hero, skill);
        boolean suppressDecal = v2Owned || gallop || Page1HeroVisuals.ownsFootprint(hero, skill)
                || hero.equals("wither") && skill.equals("brand")
                || customFootprint(hero, skill)
                || hero.equals("warden") && skill.equals("vibration")
                || hero.equals("wither_skeleton") && skill.equals("edge")
                || hero.equals("skeleton_horse_rider") && (skill.equals("sentence") || skill.equals("edge"))
                || hero.equals("ravager") && (skill.equals("repair") || skill.equals("watch"))
                || hero.equals("pillager") && (skill.equals("magazine") || skill.equals("powder_bolt") || skill.equals("smokescreen") || skill.equals("quick_slide") || skill.equals("curtain_salvo"))
                || hero.equals("silverfish") && (skill.equals("gnaw") || skill.equals("sidetrack") || skill.equals("masonry") || skill.equals("fault"))
                || hero.equals("phantom") && (skill.equals("climb") || skill.equals("dive") || skill.equals("flyby"))
                || hero.equals("piglin") && (skill.equals("bolt") || skill.equals("bargain_bolt") || skill.equals("bargain_ward"))
                || hero.equals("skeleton") && (skill.equals("shaft") || skill.equals("shove") || skill.equals("draw") || skill.equals("palisade"))
                || hero.equals("enderman") && (skill.equals("ambush") || skill.equals("frenzy_step") || skill.equals("borrow") || skill.equals("hurl") || skill.equals("afterimage") || skill.equals("return_image") || skill.equals("court"))
                || hero.equals("zombified_piglin") && (skill.equals("drag") || skill.equals("warrant"))
                || hero.equals("zombie") && skill.equals("rend")
                || hero.equals("slime") && (skill.equals("body_slam") || skill.equals("springboard") || skill.equals("quiver"))
                || hero.equals("spider") && (skill.equals("pounce") || skill.equals("spool") || skill.equals("molt") || skill.equals("snare"))
                || hero.equals("spider_jockey") && (skill.equals("shove") || skill.equals("draw") || skill.equals("palisade"));
        // Passive thunder is confirmed by the impact on one victim. No idle area is visible.
        if (hero.equals("charged_creeper") && skill.equals("anger_hit") && phase != Wire.CUE_IMPACT) return true;
        bindStyle(area, scene, hero, skill);
        JsonObject pageStyle = groundStyle(scene);
        // Only the live region owns its delayed warning. Confirmed target-foot rings are drawn
        // from FeedbackPackets rather than a generic terminal animation or empty cast.
        // For local player's charged skills (e.g. Mutant Zombie Q), GroundSkillGuide already draws the live aiming range —
        // never overlay a conflicting/expiring windup ground decal on top of it!
        boolean localChargeWindup = phase == Wire.CUE_WINDUP && region == null
                && definition.has("charge") && actor != null && actor == Minecraft.getInstance().player;
        if (!suppressDecal && !localChargeWindup && !Page2HeroVisuals.ownsGround(hero, skill)
                && !pageStyle.isEmpty() && (phase == Wire.CUE_FIELD_START || phase == Wire.CUE_PROJECTILE
                || phase == Wire.CUE_WINDUP && region == null)) {
            PageSkillDecals.draw(out,pageStyle,area,stage,geometryAt,heading,actor,target,stageAge,progress,region,partial);
        }
        boolean arrival = motionImpact(hero, skill, definition, phase, flags);
        if (arrival && definition.has("motionEffect")) area = ClientRoster.object(definition, "motionEffect");
        boolean expansion = ExpansionScenes.handles(hero);
        if (!arrival && !expansion && !pageStyle.isEmpty() && (stage.equals("cast") || stage.equals("impact"))) {
            double ticks = Math.max(1, ClientRoster.number(ClientRoster.object(scene,"visual"),
                    stage.equals("cast") ? "castTicks" : "impactTicks", 10));
            // 100–180 ms expansion, followed by a seven-to-twelve tick photographic afterimage.
            double trailing = 1 - Math.clamp((stageAge-3)/Math.clamp(ticks-3,7,12),0,1);
            alpha = (float)(Math.min(1,.18+stageAge*1.12) * trailing * trailing);
        }
        if (phase == Wire.CUE_FIELD_START && region != null && !stage.equals("warning")
                && !ProjectilePresentation.powderTrail(hero, skill, definition)
                && Minecraft.getInstance().level != null) {
            var level = Minecraft.getInstance().level;
            Vec3 emitter = gallop && actor != null ? actor.getPosition(partial) : at;
            long gt = MatchClient.gameTime(level.getGameTime()) / EngineClock.scale(level);
            if (gt % 3 == Math.floorMod(serial, 3) && beginEmission(region.actor() + ":" + serial + ":hfx", gt)) {
                HeroVfxParticles.emitSkill(hero, skill, area, phase, emitter, heading, true);
            }
            if (ClientRoster.flag(ClientRoster.object(scene, "visual"), "layered")
                    && gt % 5 == Math.floorMod(serial, 5) && !usesTerrain(layers)) {
                emit(scene, stage, region.actor() + ":" + serial + ":live", region.actor(), emitter, heading);
            }
        }
        boolean pageCustom = Page1HeroVisuals.handles(hero, skill) || Page2HeroVisuals.handles(hero)
                || Page3HeroVisuals.handles(hero) || Page4HeroVisuals.handles(hero) || expansion;
        boolean skipDupCast = !SignatureVisuals.placementOnly(hero, skill)
                && ProjectilePresentation.suppressCast(phase, flags, area, region != null, released);
        if (!arrival && (!skipDupCast || HeroMotionFx.hasRigAccent(hero))) {
            HeroMotionFx.submit(out, hero, skill, stage, area, geometryAt, heading, actor, stageAge,
                    progress, alpha, partial, serial, flags);
        }
        if (pageCustom && !skipDupCast && !v2Owned) {
            boolean warning = phase == Wire.CUE_WINDUP || stage.equals("warning");
            if (expansion)
                ExpansionScenes.draw(out, hero, skill, area, ExpansionScenes.phase(phase, stage), warning, geometryAt,
                        heading, actor, stageAge, progress, alpha, region, flags, target, serial, partial);
            else if (Page1HeroVisuals.handles(hero, skill))
                Page1HeroVisuals.draw(out, hero, skill, area, phase, warning, geometryAt, heading, actor,
                        stageAge, progress, alpha, region, flags, partial);
            else if (Page2HeroVisuals.handles(hero))
                Page2HeroVisuals.draw(out, hero, skill, area, phase, warning, geometryAt, heading, actor,
                        stageAge, progress, alpha, region, flags, partial);
            else if (Page3HeroVisuals.handles(hero))
                Page3HeroVisuals.draw(out, hero, skill, area, phase, warning, geometryAt, heading, actor,
                        stageAge, progress, alpha, region, flags, serial, partial);
            else
                Page4HeroVisuals.draw(out, hero, skill, area, phase, warning, geometryAt, heading, actor,
                        stageAge, progress, alpha, region, flags, target, serial, partial);
        }
        // Skip redundant legacy generated layers for fully custom-overhauled VFX so no old yellow rings,
        // floating spheres, neon diamonds, blue corridor rings, or orb-spikes bleed through!
        // Vent replaces only the ground layer. Keep the authored mouth and contact accents.
        boolean suppressLegacy = v2Owned || arrival || customFootprint(hero, skill)
                || (Page2HeroVisuals.ownsGround(hero, skill)
                && (phase == Wire.CUE_FIELD_START || !SkillEnvironmentFx.isLavaRiver(hero, skill)))
                || (hero.equals("ghast") && (skill.equals("salvo") || skill.equals("feint") || skill.equals("tear")))
                || (hero.equals("mutant_zombie") && (skill.equals("rend") || skill.equals("carrion") || skill.equals("lunge")))
                || (hero.equals("guardian") && (skill.equals("prism") || skill.equals("thread")))
                || Page1HeroVisuals.ownsFootprint(hero, skill)
                || (hero.equals("enderman") && (skill.equals("ambush") || skill.equals("frenzy_step") || skill.equals("rift_return") || skill.equals("borrow") || skill.equals("hurl") || skill.equals("afterimage") || skill.equals("return_image") || skill.equals("court")))
                || (hero.equals("magma_cube") && skill.equals("caldera"))
                || (hero.equals("iron_golem") && (skill.equals("uppercut") || skill.equals("watch") || skill.equals("repair")))
                || (hero.equals("panda") && (skill.equals("roll") || skill.equals("nap") || skill.equals("sneeze")))
                || (hero.equals("phantom") && (skill.equals("climb") || skill.equals("bank") || skill.equals("dive") || skill.equals("flyby")))
                || (hero.equals("piglin") && (skill.equals("bolt") || skill.equals("bargain_bolt") || skill.equals("barter")
                    || skill.equals("bargain_ward") || skill.equals("warrant") || skill.equals("bargain_pearl") || skill.equals("payout")))
                || (hero.equals("piglin_brute") && (skill.equals("axe") || skill.equals("stamp") || skill.equals("stride") || skill.equals("fervor")))
                || (hero.equals("pillager") && (skill.equals("magazine") || skill.equals("powder_bolt") || skill.equals("smokescreen") || skill.equals("quick_slide") || skill.equals("curtain_salvo")))
                || (hero.equals("ravager") && (skill.equals("uppercut") || skill.equals("poppy") || skill.equals("repair") || skill.equals("watch")))
                || (hero.equals("silverfish") && (skill.equals("gnaw") || skill.equals("sidetrack") || skill.equals("masonry") || skill.equals("fault")))
                || (hero.equals("skeleton") && (skill.equals("notch") || skill.equals("draw_impact") || skill.equals("shaft") || skill.equals("shove") || skill.equals("skeleton_counter_v9") || skill.equals("draw") || skill.equals("palisade")))
                || (hero.equals("skeleton_horse_rider") && (skill.equals("edge") || skill.equals("scabbard") || skill.equals("sidestep") || skill.equals("sentence")))
                || (hero.equals("slime") && (skill.equals("bank_shot") || skill.equals("body_slam") || skill.equals("quiver") || skill.equals("quiver_fragment") || skill.equals("springboard")))
                || (hero.equals("spider") && (skill.equals("pounce") || skill.equals("spool") || skill.equals("molt") || skill.equals("snare")))
                || (hero.equals("spider_jockey") && (skill.equals("shaft") || skill.equals("shove") || skill.equals("draw") || skill.equals("palisade")))
                || (hero.equals("stray") && (skill.equals("fletch") || skill.equals("snowshoe") || skill.equals("thaw")))
                || (hero.equals("warden") && (skill.equals("vibration") || skill.equals("tap") || skill.equals("listen") || skill.equals("pursue") || skill.equals("sonic")))
                || (hero.equals("wither") && (skill.equals("skull") || skill.equals("chorus_skull") || skill.equals("brand") || skill.equals("ward") || skill.equals("storm")))
                || (hero.equals("wither_skeleton") && (skill.equals("edge") || skill.equals("sidestep") || skill.equals("parry_counter") || skill.equals("scabbard") || skill.equals("sentence")))
                || (hero.equals("zombie") && (skill.equals("frenzy") || skill.equals("lunge") || skill.equals("rend") || skill.equals("ironhide") || skill.equals("carrion")))
                || (hero.equals("zombified_piglin") && (skill.equals("feud_return") || skill.equals("sword") || skill.equals("rally") || skill.equals("drag") || skill.equals("warrant")));
        if (!suppressLegacy && !skipDupCast) {
            renderLayers(out, layers, area, geometryAt, heading, actor, stageAge, progress, alpha, false,
                    target, phase == Wire.CUE_IMPACT, serial, partial);
        }
        return true;
    }

    /** Match ArenaObjects' contact range. A travelling object uses its collision hull,
     * while its independent impact cue owns the eventual blast radius. */
    private static float objectRadius(String hero, String skill, String kind) {
        boolean stationary = kind.equals("pad") || kind.equals("blob") || kind.equals("hop_blob");
        double fallback = stationary ? (kind.equals("pad") ? 1 : .85) : (kind.equals("bank") ? .28 : .5);
        JsonObject definition = ClientRoster.skill(hero, skill);
        if (definition.has("effects")) for (var raw : definition.getAsJsonArray("effects")) {
            JsonObject effect = raw.getAsJsonObject();
            if (kind.equals(ClientRoster.string(effect, "key", "")))
                return (float) ClientRoster.number(ClientRoster.object(effect, "object"),
                        stationary ? "radius" : "collisionRadius", fallback);
        }
        return (float) fallback;
    }

    static boolean object(GpuSkillFx.Geometry out, ClientObjects.Sample sample, Entity actor, float partial) {
        ensureLoaded();
        if (!CombatVisibility.region(Minecraft.getInstance(), sample.center())) return true;
        String kind = sample.kind();
        JsonObject binding = ClientRoster.object(ClientRoster.object(ART, "objects"), kind);
        if (binding.isEmpty()) return false;
        String hero = ClientRoster.string(binding,"hero",""), skill = ClientRoster.string(binding,"skill","");
        if (RosterVfx.enabled(hero)) {
            float radius = objectRadius(hero, skill, kind);
            double age = sample.age() / 20.0, remaining = sample.remaining() / 20.0;
            if ("projectile".equals(ClientRoster.string(binding, "stage", ""))) {
                if (sample.windupRemaining() <= 0)
                    RosterVfx.bolt(hero, skill, sample.actor(), sample.center(), sample.direction(),
                            0, (float) age, radius);
            } else {
                RosterVfx.object(hero, skill, sample.actor(), sample.center(), sample.direction(), radius, age, remaining);
            }
            // Always preserve 3D sculpted solid props (pads, boulders, blocks, mushrooms, canisters) via propsOnly!
            JsonObject area = new JsonObject();
            area.addProperty("radius", radius);
            area.addProperty("shape", "sphere");
            area.addProperty("anchor", kind.equals("pad") || kind.contains("blob") ? "ground" : "projectile");
            double fade = Math.clamp(remaining / .32, 0, 1);
            float propAlpha = (float) (fade * fade * fade);
            double prog = Math.clamp(age / Math.max(.05, age + remaining), 0, .9999);
            out.propsOnly(true);
            try {
                if (Page2HeroVisuals.handles(hero)) {
                    Page2HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                            sample.direction(), actor, sample.age(), prog, propAlpha, null, 0, partial);
                } else if (Page3HeroVisuals.handles(hero)) {
                    Page3HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                            sample.direction(), actor, sample.age(), prog, propAlpha, null, 0, sample.serial(), partial);
                } else if (Page4HeroVisuals.handles(hero)) {
                    Page4HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                            sample.direction(), actor, sample.age(), prog, propAlpha, null, 0, -1, sample.serial(), partial);
                }
            } finally {
                out.propsOnly(false);
            }
            return true;
        }
        JsonObject scene = profile(hero, skill);
        String stage = sample.windupRemaining() > 0 ? ClientRoster.string(binding, "windup", "windup")
                : ClientRoster.string(binding, "stage", "field");
        JsonArray selected = layers(scene, stage);
        if (selected.isEmpty()) selected = layers(scene, "cast");
        JsonObject area = new JsonObject();
        bindStyle(area,scene,hero,skill);
        area.addProperty("radius", ClientRoster.number(binding, "radius", 1));
        area.addProperty("shape", "sphere"); area.addProperty("anchor", kind.equals("pad") || kind.contains("blob") ? "ground" : "projectile");
        float alpha = (float)Math.min(1, sample.remaining() / 5.0);
        double progress = Math.clamp(sample.age() / Math.max(1, sample.age() + sample.remaining()), 0, .9999);
        JsonObject style = groundStyle(scene);
        HeroMotionFx.submit(out, hero, skill, stage, area, sample.center(), sample.direction(), actor,
                sample.age(), progress, alpha, partial, sample.serial(), 0);
        if (!style.isEmpty() && stage.equals("projectile"))
            PageSkillDecals.draw(out,style,area,stage,sample.center(),sample.direction(),actor,-1,sample.age(),progress,null,partial);
        if (Page2HeroVisuals.handles(hero)) {
            Page2HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                    sample.direction(), actor, sample.age(), progress, alpha, null, 0, partial);
        } else if (Page3HeroVisuals.handles(hero)) {
            Page3HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                    sample.direction(), actor, sample.age(), progress, alpha, null, 0, sample.serial(), partial);
        } else if (Page4HeroVisuals.handles(hero)) {
            Page4HeroVisuals.draw(out, hero, skill, area, Wire.CUE_PROJECTILE, false, sample.center(),
                    sample.direction(), actor, sample.age(), progress, alpha, null, 0, -1, sample.serial(), partial);
        }
        boolean suppressObjLegacy = hero.equals("ghast") && (skill.equals("salvo") || skill.equals("tear") || skill.equals("feint"))
                || hero.equals("slime") && skill.equals("springboard");
        if (!suppressObjLegacy) {
            renderLayers(out, selected, area, sample.center(), sample.direction(), actor, sample.age(), progress, alpha, false,
                    -1, false, sample.serial(), partial);
        }
        return true;
    }

    static void terrain(GpuSkillFx.Geometry out, ClientTerrain.Sample sample, Entity actor, float partial) {
        if (!CombatVisibility.region(Minecraft.getInstance(), sample.origin())) return;
        if (RosterVfx.enabled(sample.hero()) && !sample.web()) {
            RosterVfx.terrain(sample);
        }
        // Stray W (iceblind): stepped jagged translucent glacier-ice pillar wall encasing packed_ice cells!
        if (sample.material().equals("packed_ice")) {
            drawStrayGlacierWall(out, sample);
            return;
        }
        // Elder Guardian W / Giant Q: sculpted multi-faceted fantasy rock crags + glowing tectonic fissures!
        if (sample.material().equals("stone_brick_wall") || sample.material().equals("cracked_stone_bricks")) {
            boolean wallProfile = sample.material().equals("stone_brick_wall");
            float wallAlpha = (float)Math.min(1, sample.remaining() / 5.0);
            Vec3 dir = HeroVfxPrimitives.flatDir(sample.direction());
            Vec3 right = HeroVfxPrimitives.rightOf(dir);
            int idx = 0;
            for (Vec3 cell : sample.cells()) {
                if (out.quads.size() + 18 >= out.limit) break;
                HeroVfxPrimitives.crackedBrickGlow(out, cell, sample.age(), wallAlpha, wallProfile);
                double h = (wallProfile ? 1.38 : 1.56) + 0.28 * Math.sin(idx * 2.17 + 0.6);
                double tilt = 0.14 * Math.cos(idx * 1.73);
                int rockCol = wallProfile ? 0x354B5E : 0x52565E;
                int veinCol = wallProfile ? 0x58E2F5 : 0xC8A86B;
                HeroVfxPrimitives.stoneSlab(out, cell.add(0, -0.46, 0), dir, right,
                        0.82, h, tilt, rockCol, veinCol, wallAlpha * 0.94);
                idx++;
            }
            return;
        }
        // Panda R bamboo ring: lush 3D swaying segmented bamboo stalks & mossy stone roots around the ring!
        if (sample.material().equals("bamboo_block")) {
            float bambooAlpha = (float)Math.min(1, sample.remaining() / 5.0);
            int idx = 0;
            for (Vec3 cell : sample.cells()) {
                if (out.quads.size() + 14 >= out.limit) break;
                HeroVfxPrimitives.bambooStalk(out, cell.add(0, -0.42, 0),
                        2.15 + (idx % 3) * 0.35, sample.age(), idx * 7 + 3,
                        0x3E9B4F, 0x9BE870, 0x5AD66F, bambooAlpha * 0.95);
                idx++;
            }
            return;
        }
        // Cave Spider R: world-space creeping front / dissolving rear toxic dark-green spiderweb!
        if (sample.web()) {
            CaveWebSurface.drawCreepingWeb(out, sample);
            var level = Minecraft.getInstance().level;
            long frame = level == null ? -1 : MatchClient.gameTime(level.getGameTime()) / EngineClock.scale(level);
            if (frame >= 0 && frame % 6 == 0 && !sample.cells().isEmpty()
                    && beginEmission(sample.actor() + ":" + sample.serial() + ":web", frame)) {
                JsonObject webArea = new JsonObject();
                webArea.addProperty("radius", Math.max(0.8, sample.radius() * 0.84));
                double groundY = sample.cells().getFirst().y;
                Vec3 webCenter = new Vec3(sample.origin().x, groundY, sample.origin().z);
                HeroVfxParticles.emitSkill("cave_spider", "mine", webArea, Wire.CUE_FIELD_START, webCenter, sample.direction(), true);
            }
            return;
        }
        if (RosterVfx.enabled(sample.hero())) return;
        if (!has(sample.hero(), sample.skill())) return;
        JsonObject scene = profile(sample.hero(), sample.skill());
        JsonArray selected = new JsonArray();
        for (var item : layers(scene, "field")) if (ClientRoster.string(item.getAsJsonObject(), "space", "").equals("terrain")) selected.add(item);
        if (selected.isEmpty()) for (var item : layers(scene, "cast"))
            if (ClientRoster.string(item.getAsJsonObject(), "space", "").equals("terrain")) selected.add(item);
        if (selected.isEmpty()) return;
        JsonObject area = new JsonObject();
        bindStyle(area, scene, sample.hero(), sample.skill());
        double progress = Math.clamp(sample.age() / Math.max(1, sample.age() + sample.remaining()), 0, .9999);
        renderLayers(out, selected, area, sample.origin(), sample.direction(), actor, sample.age(), progress,
                (float)Math.min(1, sample.remaining() / 5), false, -1, false, -1, partial, sample);
        var level = Minecraft.getInstance().level;
        int terrainInterval = EngineClock.legacyTicksToEngine(4, level);
        if (!AuthoredVfx.owns(sample.hero()) && !MatchClient.paused() && level != null
                && MatchClient.gameTime(level.getGameTime()) % terrainInterval == 0) {
            List<Vec3> live = sample.cells();
            if (!live.isEmpty()) {
                Vec3 cell = live.get((int)(MatchClient.gameTime(level.getGameTime()) / terrainInterval % live.size()));
                emit(scene, "field", sample.actor() + ":" + sample.serial() + ":terrain", sample.actor(), cell.add(0,
                        sample.material().equals("cave_web") ? .06 : .36, 0), sample.direction());
            }
        }
    }

    /**
     * Renders Stray W (iceblind) as a stepped row of jagged translucent rectangular glacier-ice columns
     * encasing the packed_ice barrier cells, with glowing cyan base frost and shattering ice shards on expire!
     */
    private static void drawStrayGlacierWall(GpuSkillFx.Geometry g, ClientTerrain.Sample sample) {
        List<Vec3> cells = sample.cells();
        if (cells.isEmpty() || g.quads.size() >= g.limit) return;
        double rise = Math.clamp(sample.age() / 4.0, 0.20, 1.0);
        double fade = Math.clamp(sample.remaining() / 6.0, 0.0, 1.0);
        double alpha = Math.min(1.0, fade);
        if (alpha < 0.02) return;

        Vec3 fwd = HeroVfxPrimitives.flatDir(sample.direction());
        Vec3 side = HeroVfxPrimitives.rightOf(fwd);

        // Group cells by horizontal (x, z) column to find floor Y and max Y per column
        java.util.Map<Long, double[]> cols = new java.util.LinkedHashMap<>();
        for (Vec3 c : cells) {
            int bx = (int) Math.floor(c.x);
            int bz = (int) Math.floor(c.z);
            long key = (((long) bx) << 32) ^ (bz & 0xffffffffL);
            double minY = c.y - 0.5;
            double maxY = c.y + 0.5;
            double[] cur = cols.get(key);
            if (cur == null) {
                cols.put(key, new double[]{bx + 0.5, bz + 0.5, minY, maxY});
            } else {
                cur[2] = Math.min(cur[2], minY);
                cur[3] = Math.max(cur[3], maxY);
            }
        }

        int colIdx = 0;
        int totalCols = Math.max(1, cols.size());
        for (double[] col : cols.values()) {
            if (g.quads.size() + 30 >= g.limit) break;
            Vec3 colBase = new Vec3(col[0], col[2], col[1]);
            double blockH = Math.max(2.0, col[3] - col[2]);
            // 3 stepped sub-pillars per block column matching the jagged glacier ridge in the reference sheet!
            for (int sub = -1; sub <= 1; sub++) {
                double normPos = (colIdx + (sub + 1) / 3.0) / totalCols;
                double stepProfile = 0.62 + 0.56 * Math.sin(normPos * Math.PI * 0.92 + 0.15)
                        + ((colIdx * 3 + sub + 2) % 3 == 0 ? 0.22 : -0.10);
                double h = Math.max(1.35, blockH * stepProfile) * HeroVfxPrimitives.easeOut(rise);
                double zJitter = (sub == 0 ? 0.10 : -0.08);
                Vec3 subBase = colBase.add(side.scale(sub * 0.34)).add(fwd.scale(zJitter));
                HeroVfxPrimitives.glacierWallPillar3D(g, subBase, fwd, side, 0.20, 0.44, h, alpha * 0.96);
            }
            // Glowing cyan frost base trim along front & back of wall
            Vec3 frontFoot = colBase.add(fwd.scale(0.62)).add(0, 0.06, 0);
            Vec3 backFoot = colBase.subtract(fwd.scale(0.62)).add(0, 0.06, 0);
            g.line(frontFoot.subtract(side.scale(0.52)), frontFoot.add(side.scale(0.52)), 0.065,
                    HeroVfxPrimitives.tint(0x70E8FF, alpha * 0.88));
            g.line(backFoot.subtract(side.scale(0.52)), backFoot.add(side.scale(0.52)), 0.065,
                    HeroVfxPrimitives.tint(0x70E8FF, alpha * 0.88));
            colIdx++;
        }

        // Shattering 3D ice cubes & frost mist during the final 10 legacy ticks of wall dissipation (Panel 3!)
        if (sample.remaining() < 12.0) {
            double st = 1.0 - Math.clamp(sample.remaining() / 12.0, 0.0, 1.0);
            int idx = 0;
            for (double[] col : cols.values()) {
                for (int k = 0; k < 2 && g.quads.size() + 8 < g.limit; k++) {
                    double ang = idx * 1.7 + k * 2.4;
                    Vec3 shardPos = new Vec3(col[0] + Math.cos(ang) * (0.4 + 0.9 * st),
                            col[2] + 1.8 - 1.3 * st * st + 0.35 * k,
                            col[1] + Math.sin(ang) * (0.4 + 0.9 * st));
                    HeroVfxPrimitives.crystal(g, shardPos, 0.16 * (1.0 - 0.3 * st), 0.18 * (1.0 - 0.3 * st),
                            0x9CF0FF, (1.0 - st) * 0.92, 1);
                }
                idx++;
            }
        }
    }

    public record OverheadHit(int entityId, String statusKey, int stacks, int remainingTicks,
                              double guiX, double guiY, double halfPx) {}
    private record PendingMedallion(LivingEntity living, String statusKey, double age, float alpha,
                                    int stacks, int remainingTicks, int priority) {}
    private static volatile List<OverheadHit> OVERHEAD_HITS = List.of();

    public static OverheadHit hoveredOverhead(double guiX, double guiY) {
        OverheadHit best = null;
        double bestDist2 = Double.MAX_VALUE;
        for (OverheadHit hit : OVERHEAD_HITS) {
            double dx = guiX - hit.guiX, dy = guiY - hit.guiY;
            double r = Math.max(8.0, hit.halfPx + 3.0);
            if (Math.abs(dx) <= r && Math.abs(dy) <= r) {
                double d2 = dx * dx + dy * dy;
                if (d2 < bestDist2) { bestDist2 = d2; best = hit; }
            }
        }
        return best;
    }

    static void attached(GpuSkillFx.Geometry out, long now, float partial) {
        ensureLoaded();
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        long tickNanos = EngineClock.nanosPerTick(client.level);
        int maxAttachedTicks = 12000 * EngineClock.scale(client.level);
        for (var it = ATTACHED.values().iterator(); it.hasNext();) {
            Attached value = it.next();
            if (now - value.updated >= value.duration(maxAttachedTicks, tickNanos)) {
                if ("visual:v19_duel".equals(value.fx.kind())) enqueueDyingDuel(value, now);
                // A refresh lease advertises connectivity, not the remaining channel time.
                // If the caster stops sending this segment, release its last visible sample.
                else if (SignatureVisuals.fusionRefraction(value.fx)
                        || "visual:v23_guardian_prism_link".equals(value.fx.kind())
                        || "visual:v23_guardian_fusion".equals(value.fx.kind())
                        || "visual:v23_nautilus_hook_flight".equals(value.fx.kind())) endSignature(value);
                it.remove();
            }
        }
        // Render any early-terminated collapsing Wither Skeleton Duel Arenas over their smooth 0.35s collapse + dissolve
        for (var it = DYING_DUELS.iterator(); it.hasNext();) {
            DyingDuel d = it.next();
            double collapseFrac = d.startCollapse + (now - d.startNanos) / (double) duelCollapseNanos();
            if (collapseFrac >= 1.0) {
                it.remove();
                continue;
            }
            if (d.center.distanceToSqr(out.eye) <= 64 * 64 && CombatVisibility.region(client, d.center)) {
                double extraTicks = (now - d.startNanos) / 50_000_000.0;
                SignatureVisuals.drawDuelArena(out, d.center, d.radius, d.ageAtEnd + extraTicks, collapseFrac);
            }
        }
        List<Attached> visible = new ArrayList<>(ATTACHED.values());
        SixHeroVisuals.marks(out, client, now, partial);
        CreeperVeil.draw(out, client, now, partial);
        visible.sort((a, b) -> Double.compare(point(a, partial).distanceToSqr(out.eye), point(b, partial).distanceToSqr(out.eye)));
        // Consume legacy generic shield packets without wrapping characters in a redundant glowing egg/dome;
        // shield values display cleanly on the health bar, while directional parry stances still render.
        for (var it = visible.iterator(); it.hasNext();) {
            Attached value = it.next();
            String kind = value.fx.kind();
            if (!kind.startsWith("shield:") && !kind.startsWith("shield_style:")) continue;
            boolean bow = RosterGuards.parry(kind);
            if (!bow && (kind.startsWith("shield_style:damage_block:") || kind.startsWith("shield_style:physical_block:"))) continue;
            it.remove();
            if (!bow) continue;
            if (!(client.level.getEntity(value.fx.owner()) instanceof LivingEntity actor)
                    || !actor.isAlive() || actor.isSpectator() || actor.position().distanceToSqr(out.eye) > 64 * 64
                    || (actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson())
                    || !CombatVisibility.feedback(client, actor)) continue;
            long end = value.updated + Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
            RosterGuards.bow(actor, partial, (now - value.start) * 1e-9, (end - now) * 1e-9);
        }
        SkinEffects.clear();
        int rendered = 0;
        // Sort attached VFX chronologically (oldest first, newest last) so newer ground pools (e.g. Witch Q/W/E)
        // always layer cleanly on top of older overlapping pools without staining or hiding the newer cast!
        visible.sort(java.util.Comparator.comparingLong(v -> v.start));
        int witchPuddleLayer = 0;
        Map<Integer, Map<String, PendingMedallion>> pendingMedallions = new LinkedHashMap<>();
        for (Attached value : visible) {
            String kind = value.fx.kind();
            boolean visual = kind.startsWith("visual:");
            // The textured pass has its own budget. A full decorative mesh buffer
            // must not hide newer threats or interrupt the lifetime of a field.
            boolean propsFull = rendered >= 48 || out.quads.size() >= out.limit;
            if (propsFull && !(visual && RosterVfx.route(resolvedSignature(kind)) != null)) continue;
            Entity actor = client.level.getEntity(value.fx.owner());
            if (!visual && (actor == null || actor.isSpectator()
                    || actor instanceof LivingEntity living && !living.isAlive())) continue;
            if (!visual && actor instanceof LivingEntity living && !CombatVisibility.feedback(client, living)) continue;
            if (visual && actor instanceof LivingEntity living && !CombatVisibility.entity(client, living)) actor = null;
            if (visual && signatureHandled(kind)) {
                Vec3 at = point(value, partial);
                Vec3 data = new Vec3(value.fx.dx(), value.fx.dy(), value.fx.dz());
                if (!finite(data)) continue;
                // 1. Live 60 FPS entity-tracked tethers (Guardian Q, Zombie Villager E, Zombie Horse Q, Zombie Nautilus Q)!
                boolean liveTether = switch (kind) {
                    case "visual:v23_guardian_laser_live", "visual:v23_villager_tether_live",
                         "visual:v23_horse_hook_live", "visual:v23_nautilus_hook_live" -> true;
                    default -> false;
                };
                if (liveTether) {
                    if (!(actor instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) continue;
                    int targetId = (int) Math.round(data.x);
                    Entity targetEnt = client.level.getEntity(targetId);
                    if (!(targetEnt instanceof LivingEntity targetLiving) || !CombatVisibility.entity(client, targetLiving)) continue;
                    at = SocketOrigins.resolve(caster, kind, partial, caster.getEyePosition(partial).add(0, -0.2, 0));
                    Vec3 targetEnd = targetLiving.getPosition(partial).add(0, targetLiving.getBbHeight() * 0.52, 0);
                    data = targetEnd.subtract(at);
                    kind = resolvedSignature(kind);
                } else if ("visual:v23_guardian_laser_prism".equals(kind)) {
                    if (!(actor instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) continue;
                    at = SocketOrigins.resolve(caster, kind, partial, caster.getEyePosition(partial).add(0, -0.2, 0));
                    data = data.subtract(at);
                    kind = resolvedSignature(kind);
                } else if ("visual:v23_guardian_fusion".equals(kind)) {
                    if (!(actor instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) continue;
                    // Both the start and delta are recomputed by the server on each aim update.
                } else if ("visual:v23_nautilus_hook_flight".equals(kind) || "visual:v23_horse_hook_flight".equals(kind)) {
                    // #8a: Server-authoritative live hook-head coordinate! Chain runs from live hand to exact server tip!
                    if (!(actor instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) continue;
                    Vec3 tipWorld = data;
                    at = SocketOrigins.resolve(caster, kind, partial, caster.getEyePosition(partial).add(0, -0.2, 0));
                    data = tipWorld.subtract(at);
                } else if ("visual:v23_vindicator_guillotine".equals(kind)) {
                    // #12a Vindicator R: anchor axe butt directly to Vindicator's live body/hands & aim to target crown!
                    if (actor instanceof LivingEntity caster && caster.isAlive() && !caster.isSpectator()) {
                        Vec3 targetWorld = data;
                        at = caster.getPosition(partial).add(0, 1.38, 0);
                        data = targetWorld.subtract(at);
                    }
                } else if ("visual:v23_giant_door".equals(kind)) {
                    // Giant W: pass exact feet so sculptedObsidianGate anchors the rear grip handles right into Giant's hands!
                    if (!(actor instanceof LivingEntity victim) || !victim.isAlive() || victim.isSpectator()) continue;
                    // Server locks doorDir on cast. Only the origin follows movement.
                    at = victim.getPosition(partial);
                } else if (kind.startsWith("visual:v23_witch_puddle_")) {
                    // Chronological vertical separation (+0.024 per newer puddle) guarantees zero Z-fighting or color bleed!
                    at = at.add(0, 0.024 * (witchPuddleLayer++), 0);
                } else if ("visual:v23_husk_sand_dive".equals(kind)) {
                    // The dash deals damage along the path behind the caster. Keep the
                    // original start and clip to the distance actually travelled.
                    if (!(actor instanceof LivingEntity caster) || !caster.isAlive() || caster.isSpectator()) continue;
                    data = RosterSignatures.travelled(data, caster.getPosition(partial).subtract(at));
                } else if (SignatureVisuals.followsActor(kind)) {
                    if (!(actor instanceof LivingEntity victim) || !victim.isAlive() || victim.isSpectator()) continue;
                    at = victim.getPosition(partial);
                } else if (actor != null && SignatureVisuals.beam(kind) && SocketOrigins.snapsOrigin(kind)
                        && (benchmarkSignature(kind) || RosterVfx.route(kind) == null)) {
                    // 2. True anatomical emitter socket snapping for outgoing projectiles, beams, webs, breaths & vials!
                    Vec3 endWorld = at.add(data);
                    Vec3 sock = SocketOrigins.resolve(actor, kind, partial, at);
                    if (sock.distanceToSqr(at) <= 6.25) {
                        at = sock;
                        data = endWorld.subtract(at);
                    }
                }
                long length = value.duration(maxAttachedTicks, tickNanos);
                double age = (now - value.start) / 50_000_000.0;
                double progress = (double) (now - value.updated) / length;
                Vec3 center = SignatureVisuals.travels(kind) ? at.add(data.scale(progress)) : at;
                // A bolt is visible at its live head only. RosterSignatures.drawBolt checks
                // the server-speed position and vision; its future endpoint may still be in fog.
                boolean bolt = !benchmarkSignature(kind) && (RosterSignatures.bolt(kind)
                        || SignatureVisuals.travels(kind) && RosterVfx.route(kind) != null);
                if (center.distanceToSqr(out.eye) > 64 * 64 || !bolt && !CombatVisibility.region(client, center)) continue;
                if (!bolt && SignatureVisuals.beam(kind) && !CombatVisibility.region(client, at.add(data))) {
                    if (!kind.equals("visual:v19_mirror_ray") && !kind.equals("visual:v20_solar_wave")
                            && !kind.equals("visual:v20_toxic_dart")) continue;
                    // A wall-clipped ray can still end in fog. Preserve its visible prefix instead
                    // of dropping the entire volley when a clone stands near the edge of vision.
                    double visibleLength = 0;
                    for (int step = 1; step < 16; ++step) {
                        if (!CombatVisibility.region(client, at.add(data.scale(step / 16d)))) break;
                        visibleLength = step / 16d;
                    }
                    if (visibleLength == 0) continue;
                    data = data.scale(visibleLength);
                }
                SkinEffects.clear();
                // The renderer receives the launch point, not the travelling head, so its
                // server-confirmed segment stays anchored when the caster moves after firing.
                if (!benchmarkSignature(kind) && RosterVfx.signature(kind, value.fx.owner(), at, data,
                        age / 20.0, (length - (now - value.updated)) * 1e-9,
                        SignatureVisuals.beam(kind), SignatureVisuals.travels(kind), SignatureVisuals.persistent(value.fx))) {
                    if (!propsFull && signatureProp(kind) && (!bolt || CombatVisibility.region(client, center))) {
                        out.propsOnly(true);
                        try {
                            double propProgress = progress;
                            if (SignatureVisuals.persistent(kind)) {
                                // SignatureVisuals maps the final 1/11 of progress to alpha.
                                // Keep solids visible until the same cubic release as the texture.
                                double fade = Math.clamp((length - (now - value.updated)) / 320_000_000d, 0, 1);
                                propProgress = fade < 1 ? 1 - fade * fade * fade / 11 : Math.min(progress, 10d / 11);
                            }
                            SignatureVisuals.draw(out, kind, at, data, age, propProgress);
                        } finally {
                            out.propsOnly(false);
                        }
                        rendered++;
                    }
                    continue;
                }
                if ("visual:v19_duel".equals(kind)) {
                    // Drive unmistakable 0.35s downward height collapse + Perlin dissolve directly during the final 0.35s!
                    long remainingNanos = length - (now - value.updated);
                    double collapseFrac = remainingNanos < duelCollapseNanos()
                            ? Math.clamp(1.0 - (remainingNanos / (double) duelCollapseNanos()), 0.0, 1.0)
                            : 0.0;
                    double duelRadius = data.x;
                    SignatureVisuals.drawDuelArena(out, at, duelRadius, age, collapseFrac);
                } else {
                    SignatureVisuals.draw(out, kind, at, data, age, progress);
                }
                if (age < 2 && !MatchClient.paused() && client.player != null
                        && center.distanceToSqr(client.player.position()) < 48 * 48) {
                    long tick = MatchClient.gameTime(client.level.getGameTime()) / EngineClock.scale(client.level);
                    if (particleTick != tick) { particleTick = tick; particlesThisTick = 0; }
                    if (particlesThisTick < 64 && beginEmission(SignatureVisuals.eventKey(value.fx), value.start))
                        particlesThisTick += SignatureVisuals.particles(client.level, kind, center, data, 64 - particlesThisTick);
                }
                rendered++;
                continue;
            }
            if (visual && !CombatVisibility.region(client, point(value, partial))) continue;
            if (!value.fx.authoredStatus() && kind.startsWith("status:") && SixHeroVisuals.status(kind.substring(7))) {
                if (actor == null || actor.position().distanceToSqr(out.eye) > 48 * 48
                        || actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) continue;
                long length = Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
                double fade = Math.clamp((length - (now - value.updated)) / 150_000_000.0, 0, 1);
                SkinEffects.clear();
                int before = out.quads.size();
                SixHeroVisuals.buff(out, actor, kind.substring(7), (now - value.start) / 50_000_000.0, fade, partial);
                if (out.quads.size() > before) rendered++;
                continue;
            }
            if (actor != null && (kind.equals("status:stray_frost_v19") || kind.equals("status:poison"))) {
                boolean frost = kind.equals("status:stray_frost_v19");
                if (actor.position().distanceToSqr(out.eye) <= 64 * 64
                        && (actor != client.getCameraEntity() || !client.options.getCameraType().isFirstPerson())) {
                    int stacks = ClientStatusCounts.privateCount(actor.getId(), frost ? "stray_frost_v19" : "poison");
                    if (stacks > 0 && (frost || (client.player != null
                            && "bogged".equals(HeroAppearance.all().get(client.player.getId()))))) {
                        SkinEffects.clear();
                        BiomeStatusVisuals.hunterMark(out, actor.getPosition(partial), actor.getBbHeight(),
                                frost, stacks, (now - value.start) / 50_000_000.0);
                        rendered++;
                        continue;
                    }
                }
                if (frost) continue;
            }
            if (!value.fx.authoredStatus() && kind.startsWith("status:") && BiomeStatusVisuals.handles(kind.substring(7))) {
                if (actor == null || actor.position().distanceToSqr(out.eye) > 64 * 64
                        || actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) continue;
                long length = Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
                double age = (now - value.start) / 50_000_000.0;
                double fade = Math.clamp((length - (now - value.updated)) / 150_000_000.0, 0, 1);
                SkinEffects.clear();
                BiomeStatusVisuals.draw(out, kind.substring(7), actor.getPosition(partial), actor.getViewVector(partial),
                        actor.getBbHeight(), age, fade);
                rendered++;
                continue;
            }
            JsonObject scene;
            String stage = "field";
            if (kind.startsWith("status:")) scene = ClientRoster.object(ClientRoster.object(ART, "statuses"), kind.substring(7));
            else if (kind.equals("shield_style:damage_block:skeleton")) scene = profile("skeleton", "shove");
            else if (kind.startsWith("shield_style:")) continue;
            else {
                JsonObject binding = ClientRoster.object(ClientRoster.object(ART, "visuals"), kind.substring(7));
                JsonObject override = ClientRoster.object(ClientRoster.object(binding, "byHero"), HeroAppearance.all().getOrDefault(value.fx.owner(), ""));
                if (!override.isEmpty()) binding = override;
                scene = profile(ClientRoster.string(binding, "hero", ""), ClientRoster.string(binding, "skill", ""));
                stage = ClientRoster.string(binding, "stage", "impact");
            }
            if (scene.isEmpty() || ClientRoster.flag(scene, "hidden")) continue;
            String statusKey = kind.startsWith("status:") ? kind.substring(7) : "";
            boolean privateStacks = privateStackStatus(statusKey);
            int ownCount = privateStacks && actor != null ? ClientStatusCounts.privateCount(actor.getId(), statusKey) : 0;
            if (privateStacks && (actor == null || actor == client.player || ownCount <= 0)) continue;
            String placement = ClientRoster.string(scene, "placement", "body");
            Vec3 at = point(value, partial);
            if (actor != null && !visual) at = actor.getPosition(partial).add(0, switch (placement) {
                case "head" -> actor.getBbHeight() + (actor instanceof net.minecraft.world.entity.player.Player || actor.hasCustomName() ? 1.08 : .82);
                case "ground" -> .04;
                default -> actor.getBbHeight() * .5;
            }, 0);
            if (at.distanceToSqr(out.eye) > 64 * 64) continue;
            Vec3 direction = actor == null || visual ? new Vec3(value.fx.dx(), value.fx.dy(), value.fx.dz()) : actor.getViewVector(partial);
            long duration = Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
            double age = (now - value.start) / 50_000_000.0;
            double progress = (double)(now - value.updated) / duration;
            float alpha = (float)Math.min(1, (1 - progress) * (visual ? 3 : 5));
            if (value.fx.authoredStatus()) {
                // Preserve 3D sculpted body attachments (Enderman W1 held obsidian block, Pillager shoulder plates,
                // Silverfish burrowed dorsal stone fin, Slime bank-shot gel fists) before skipping legacy 2D status rings!
                if (actor != null) {
                    SkinEffects.source(null);
                    out.propsOnly(true);
                    try {
                        if (!Page3HeroVisuals.attached(out, kind, actor, age, progress, alpha, partial)) {
                            drawBatch1Attachment(out, kind, statusKey, actor, age, alpha, partial);
                        }
                    } finally {
                        out.propsOnly(false);
                    }
                }
                if (actor instanceof LivingEntity living && "head".equals(placement))
                    collectOverheadMedallion(client, living, statusKey, age, alpha, value.fx.duration(),
                            now - value.updated, tickNanos, pendingMedallions);
                continue;
            }
            // Shared status colors identify a mechanic. Their owner may be the victim.
            SkinEffects.source(visual || kind.startsWith("shield_style:") ? actor : null);
            if (actor != null && statusKey.equals("zombie_rush")) {
                if (client.getCameraEntity() != actor || !client.options.getCameraType().isFirstPerson()) {
                    ZombieRushVisuals.armed(out, actor, direction, age, alpha, partial);
                    rendered++;
                }
                continue;
            }
            if (actor != null && statusKey.equals("stray_frost_step")) {
                Vec3 movement = actor.position().subtract(actor.getPosition(0));
                FrostStepVisuals.draw(out, actor.getPosition(partial), direction, movement, age, alpha);
                rendered++;
                continue;
            }
            if (actor != null && Page3HeroVisuals.attached(out, kind, actor, age, progress, alpha, partial)) {
                rendered++;
                continue;
            }
            if (kind.equals("status:slime_bank_shot_knockback_v9") && actor != null) {
                if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actor.getId(), "slime_bank_shot_knockback_v9") > 0
                        || dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actor.getId(), "slime_bank_shot_knockback_v9")) {
                    Page4HeroVisuals.drawSlimeBankShotAura(out, actor, age, alpha, partial);
                    rendered++;
                }
                continue;
            }
            if (actor != null && kind.startsWith("status:")
                    && ("cc_immune".equals(statusKey) || "damage_block".equals(statusKey))
                    && "wither_skeleton".equals(HeroAppearance.all().get(actor.getId()))) {
                // Wither Skeleton's W parry uses its dedicated front Parry Arc; suppress generic foot ring / bow brace!
                continue;
            }
            if (actor != null && drawBatch1Attachment(out, kind, statusKey, actor, age, alpha, partial)) {
                rendered++;
                continue;
            }
            if (kind.startsWith("status:") && actor instanceof LivingEntity living && "head".equals(placement)) {
                collectOverheadMedallion(client, living, statusKey, age, alpha, value.fx.duration(),
                        now - value.updated, tickNanos, pendingMedallions);
                if ("wither".equals(statusKey) && !MatchClient.paused()) {
                    long gt = MatchClient.gameTime(client.level.getGameTime());
                    int witherInterval = EngineClock.legacyTicksToEngine(5, client.level);
                    if ((gt + living.getId()) % witherInterval == 0
                            && beginEmission(living.getId() + ":" + kind + ":wither_smoke", gt)) {
                        HeroVfxParticles.statusBodyParticle(client.level, living, statusKey, "wither", "#461556");
                    }
                }
                rendered++;
                continue;
            }
            int activeInterval = EngineClock.legacyTicksToEngine(6, client.level);
            if (!MatchClient.paused() && !visual && scene.has("visual") && MatchClient.gameTime(client.level.getGameTime()) % activeInterval == Math.floorMod(value.fx.owner(), activeInterval)) {
                emit(scene, stage, value.fx.owner() + ":" + kind + ":active", value.fx.owner(), at, direction);
            }
            JsonObject attachmentRule = new JsonObject();
            bindStyle(attachmentRule,scene,"","");
            attachmentRule.addProperty("_privateStacks", privateStacks);
            if (kind.startsWith("status:") && actor != null) {
                JsonObject rule = ArenaCatalog.clientSnapshot().buff(statusKey);
                String buffKind = ClientRoster.string(rule, "kind", "");
                String mechanic = ClientRoster.string(rule, "mechanic", "");
                // Zombified Piglin E (drag) binds the target's wrists in front of their chest — NEVER draw foot restraint rings!
                if ("grounded".equals(mechanic) && Page4HeroVisuals.isWristShackled(actor.getId())) {
                    continue;
                }
                boolean isDebuff = privateStacks || buffKind.equals("debuff") || buffKind.equals("mark");
                boolean footRestraint = List.of("root", "grounded", "tether", "grab").contains(mechanic);
                attachmentRule.addProperty("_isDebuff", isDebuff);
                attachmentRule.addProperty("_footRestraint", footRestraint);
                attachmentRule.addProperty("_actorWidth", actor.getBbWidth());
                int debuffInterval = EngineClock.legacyTicksToEngine("wither".equals(statusKey) ? 5 : (privateStacks ? 8 : 10), client.level);
                if (!MatchClient.paused() && isDebuff && (MatchClient.gameTime(client.level.getGameTime()) + actor.getId()) % debuffInterval == 0
                        && beginEmission(actor.getId() + ":" + kind + ":body", MatchClient.gameTime(client.level.getGameTime()))) {
                    HeroVfxParticles.statusBodyParticle(client.level, actor, statusKey, mechanic,
                            ClientRoster.string(rule, "color", "#B2DADE"));
                }
            }
            if (visual) {
                JsonObject binding = ClientRoster.object(ClientRoster.object(ART, "visuals"), kind.substring(7));
                attachmentRule.addProperty("_empowered", ClientRoster.flag(binding, "empowered"));
            }
            renderLayers(out, layers(scene, stage), attachmentRule, at, direction, actor, age, progress, alpha, true,
                    actor == null ? -1 : actor.getId(), false, -1, partial);
            rendered++;
        }
        collectPrivateMarkMedallions(client, now, pendingMedallions);
        flushOverheadMedallions(out, client, partial, pendingMedallions);
        drawEmpoweredWeaponAuras(out, client, now, partial);
        SkinEffects.clear();
        Page4HeroVisuals.renderWristShackles(out, partial);
    }

    /**
     * 1:1 Batch-1 reference-sheet shields, overhead combat marks, passive benefit states,
     * and Enderman's dual-view phantom anchor spatial tether thread.
     */
    private static boolean drawBatch1Attachment(GpuSkillFx.Geometry g, String kind, String statusKey,
                                                Entity actor, double age, float alpha, float partial) {
        if (alpha < 0.02F || g.quads.size() + 24 >= g.limit)
            return kind.equals("shield_style:damage_block:skeleton");
        Vec3 base = actor.getPosition(partial);
        Vec3 fwd = actor.getViewVector(partial).multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-6) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = HeroVfxPrimitives.rightOf(fwd);
        double h = actor.getBbHeight();
        double headY = h + (actor instanceof net.minecraft.world.entity.player.Player || actor.hasCustomName() ? 0.62 : 0.42);

        if (kind.equals("shield_style:damage_block:skeleton")) {
            // The parry is directional: hold the curved bone crest in front of the leading hand.
            Vec3 hand = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                    actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial);
            Vec3 anchor = hand == null ? base.add(0, 1.06, 0).add(fwd.scale(.42)) : hand;
            double forward = Math.max(.56, 1.01 - anchor.subtract(base).dot(fwd));
            ShieldSurface.guard(g, anchor.add(fwd.scale(forward)).add(0, .06, 0), fwd, side, alpha);
            return true;
        }
        // 2. Hero Statuses & Overhead Marks
        return switch (statusKey) {
            case "skeleton_stride_040" -> {
                Vec3 travel = new Vec3(actor.getX() - actor.xo, 0, actor.getZ() - actor.zo);
                SkeletonFootwork.draw(g, base, fwd, travel, age, alpha);
                yield true;
            }
            case "skeleton_draw" -> { // 01 Skeleton E (draw): Sustained emerald-cyan wind spirals & luminous bowstring aura!
                Vec3 bow = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial);
                Vec3 quiver = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.BACK, partial);
                double pulse = 0.80 + 0.20 * Math.sin(age * 0.34);
                if (bow != null) {
                    HeroVfxPrimitives.crystal(g, bow, 0.16, 0.28, 0x72F0D2, alpha * 0.90 * pulse, 2);
                    g.line(bow.add(0, -0.38, 0), bow.add(0, 0.38, 0), 0.044, HeroVfxPrimitives.tint(0x72F0D2, alpha * 0.82));
                    g.line(bow.add(0, -0.32, 0), bow.add(0, 0.32, 0), 0.020, HeroVfxPrimitives.tint(0xD8FFF5, alpha * 0.94));
                }
                if (quiver != null) {
                    HeroVfxPrimitives.crystal(g, quiver.add(0, 0.24, 0), 0.14, 0.25, 0x9EFFEA, alpha * 0.85 * pulse, 2);
                }
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.20 + i * Math.TAU / 3.0;
                    double yOff = 0.28 + 0.72 * ((age * 0.06 + i / 3.0) % 1.0);
                    Vec3 p0 = base.add(Math.cos(ang) * 0.68, yOff, Math.sin(ang) * 0.68);
                    Vec3 p1 = base.add(Math.cos(ang + 0.55) * 0.62, yOff + 0.22, Math.sin(ang + 0.55) * 0.62);
                    g.line(p0, p1, 0.036, HeroVfxPrimitives.tint(0x88FFE0, alpha * 0.84));
                }
                HeroVfxPrimitives.shockRing(g, base.add(0, 0.09, 0), 0.74, 0.075, 0xB8FFF0, 0x3FD6B4, alpha * 0.66 * pulse, 20);
                yield true;
            }
            case "zombie_resilience_v6" -> { // 02 Zombie Passive (<40% HP): Glowing green iron-rune shoulder plates!
                Vec3 chest = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.CHEST, partial);
                if (chest == null) chest = base.add(0, 1.18, 0);
                for (int s : new int[]{-1, 1}) {
                    Vec3 sh = chest.add(side.scale(s * 0.40)).add(0, 0.18, 0);
                    HeroVfxPrimitives.stoneSlab(g, sh, side.scale(s), fwd, 0.24, 0.22, 0.18, 0x26341E, 0x8CFF4A, alpha * 0.92);
                }
                yield true;
            }
            case "zombified_piglin_grudge" -> false; // Rendered via painted overhead status medallion above HP bar.
            case "zombified_piglin_red_eye_guard_v8" -> { // 04 Zombified Piglin W (rally): Dark-gold waist war aura ring (no stick-figure eye).
                HeroVfxPrimitives.shockRing(g, base.add(0, 0.95, 0), 0.68, 0.09, 0xF5B82E, 0x3A1014, alpha * 0.80, 16);
                yield false;
            }
            case "enderman_offended_060", "pillager_omen" -> true; // Rendered cleanly by SkeletonVisuals above HP bar via LivingHealthBars.markPosition.
            case "enderman_anchor_060" -> { // 05 Enderman E (afterimage): Owner/ally/spectator-ONLY violet spatial tether thread!
                if (dev.mobarena.fullmod.client.ClientDecoys.canViewerSeePhantomAnchor(actor.getUUID())) {
                    Vec3 anchorPos = dev.mobarena.fullmod.client.ClientDecoys.latestDecoyPosition(actor.getUUID(), partial);
                    if (anchorPos != null) {
                        Vec3 from = anchorPos.add(0, 1.25, 0);
                        Vec3 to = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                                actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.CHEST, partial);
                        if (to == null) to = base.add(0, 1.25, 0);
                        g.line(from, to, 0.028, HeroVfxPrimitives.tint(0xD038FF, alpha * 0.72));
                        g.line(from, to, 0.012, HeroVfxPrimitives.tint(0xF7B8FF, alpha * 0.90));
                        HeroVfxPrimitives.shockRing(g, anchorPos.add(0, 0.06, 0), 0.68, 0.08, 0xF7B8FF, 0x8E24AA, alpha * 0.78, 18);
                    }
                }
                yield true;
            }
            case "pillager_hard_plate" -> { // 06 Pillager E (quick_slide): Dark-iron & brass shoulder plates (1-2 stacks)!
                int stacks = Math.max(1, dev.mobarena.fullmod.client.ClientStatusCounts.count(actor.getId(), "pillager_hard_plate"));
                Vec3 chest = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.CHEST, partial);
                if (chest == null) chest = base.add(0, 1.15, 0);
                int[] sides = stacks >= 2 ? new int[]{-1, 1} : new int[]{1};
                for (int s : sides) {
                    Vec3 sh = chest.add(side.scale(s * 0.38)).add(0, 0.14, 0);
                    HeroVfxPrimitives.stoneSlab(g, sh, side.scale(s), fwd, 0.22, 0.24, 0.14, 0x2C3038, 0xFFCC58, alpha * 0.88);
                }
                yield true;
            }
            case "enderman_cargo_060" -> { // 05 Enderman W (borrow): Sculpted obsidian void-block held steady even during right-claw basic attacks!
                Vec3 lh = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial);
                Vec3 rh = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_HAND, partial);
                Vec3 hold;
                boolean bothHandsClose = lh != null && rh != null && lh.distanceToSqr(rh) < 0.85;
                if (bothHandsClose) {
                    hold = lh.lerp(rh, 0.5).add(fwd.scale(0.14));
                } else if (lh != null) {
                    // During right-hand claw basic attacks, keep block levitating steadily in left hand's void grip!
                    hold = lh.add(fwd.scale(0.20)).subtract(side.scale(0.10)).add(0, 0.06, 0);
                } else {
                    Vec3 chest = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                            actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.CHEST, partial);
                    hold = (chest != null ? chest : base.add(0, 1.55, 0)).add(fwd.scale(0.62)).add(0, -0.04, 0);
                }
                double bob = Math.sin(age * 0.24) * 0.025;
                Vec3 center = hold.add(0, bob, 0);
                // Sculpted 3D obsidian block + luminous violet core fissures + cradle arcs
                HeroVfxPrimitives.fistBox(g, center, fwd, side, HeroVfxPrimitives.UP,
                        0.24, 0.24, 0.24, 0x160D26, 0x3D1F66, 0xD97AFF, alpha * 0.97);
                HeroVfxPrimitives.crystal(g, center, 0.14, 0.16, 0xF0A8FF, alpha * 0.88, 2);
                if (lh != null) {
                    g.line(lh, center.subtract(side.scale(0.20)), 0.028, HeroVfxPrimitives.tint(0xD876FF, alpha * 0.82));
                }
                if (bothHandsClose && rh != null) {
                    g.line(rh, center.add(side.scale(0.20)), 0.028, HeroVfxPrimitives.tint(0xD876FF, alpha * 0.82));
                }
                yield true;
            }
            case "silverfish_burrowed_v23" -> { // #13a Silverfish Burrow: Churning soil & pebble mound framing peeking head & glowing eyes (ZERO head-clipping gray triangle!)
                Vec3 floor = base.add(0, 0.04, 0);
                // Travelling horseshoe collar of churned earth clods & pebbles around the peeking head (clear front view for eyes!)
                for (int i = 0; i < 7; i++) {
                    double frac = (i / 6.0) * 2.0 - 1.0; // -1..+1 around sides & back, leaving front eye-line clear!
                    double ang = Math.PI * 0.36 + ((frac + 1.0) * 0.5) * (Math.TAU - Math.PI * 0.72);
                    Vec3 dir = HeroVfxPrimitives.sweep(fwd, side, ang);
                    double rad = 0.46 + 0.08 * Math.sin(age * 0.25 + i * 1.7);
                    Vec3 clodPos = floor.add(dir.scale(rad)).add(0, 0.09 + 0.04 * Math.abs(Math.sin(age * 0.22 + i)), 0);
                    HeroVfxPrimitives.stoneBoulder(g, clodPos, 0.14 + 0.03 * (i % 2), i * 1.1 + age * 0.15, alpha * 0.92);
                }
                // Subtle warm soil dust puff at rear + two crisp cyan-amber eye glints framing Silverfish's visible eyes!
                HeroVfxPrimitives.roundSmokePuff3D(g, floor.subtract(fwd.scale(0.36)).add(0, 0.12, 0), 0.34, 0.16,
                        0x4A3C2E, 0x8A765E, alpha * 0.42);
                Vec3 eyeCenter = floor.add(fwd.scale(0.34)).add(0, 0.21, 0);
                for (int s : new int[]{-1, 1}) {
                    Vec3 eyePt = eyeCenter.add(side.scale(s * 0.105));
                    HeroVfxPrimitives.crystal(g, eyePt, 0.036, 0.032, 0xB8F6FF, alpha * 0.96, 2);
                }
                double sonar = (age * 0.045) % 1.0;
                g.ring(floor.add(0, 0.025, 0), HeroVfxPrimitives.UP, 0.65 + sonar * 1.25, 0.042,
                        HeroVfxPrimitives.tint(0xB8A68E, alpha * (1.0 - sonar) * 0.58), 22);
                yield true;
            }
            case "dragon_perch_guard_v19" -> {
                // #16a.i Perched Ender Dragon Skill 4 Persistent Body Empowerment VFX throughout the 3.5s buff!
                // 4 orbiting 3D obsidian-amethyst dragon-scale ward plates + ignited dorsal void-flames + crackling horn/wing lightning!
                Vec3 floor = base.add(0, 0.06, 0);
                Vec3 chest = base.add(0, 1.18, 0);
                double pulse = 0.85 + 0.15 * Math.sin(age * 0.34);
                HeroVfxPrimitives.crystal(g, chest.add(fwd.scale(0.32)), 0.18 * pulse, 0.24 * pulse, 0xFF78FF, alpha * 0.96, 2);
                // 4 sculpted 3D obsidian-amethyst draconic scale shields orbiting the dragon's flanks
                for (int i = 0; i < 4 && g.quads.size() + 20 < g.limit; i++) {
                    double ang = age * 0.16 + i * (Math.PI * 0.5);
                    Vec3 radial = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 platePos = floor.add(radial.scale(1.48)).add(0, 0.72 + 0.14 * Math.sin(age * 0.28 + i), 0);
                    HeroVfxPrimitives.stoneSlab(g, platePos, radial, HeroVfxPrimitives.rightOf(radial),
                            0.44, 0.68, -0.18, 0x1E1230, 0xE254FF, alpha * 0.90);
                    HeroVfxPrimitives.crystal(g, platePos.add(0, 0.38, 0), 0.08, 0.14, 0xFFA6FF, alpha * 0.94, 2);
                }
                // Ignited purple-magenta dorsal spine flames & crackling void lightning along neck, back & tail!
                Vec3 prevNode = chest.add(fwd.scale(0.85)).add(0, 0.52, 0);
                for (int s = 1; s <= 5 && g.quads.size() + 10 < g.limit; s++) {
                    double frac = s / 5.0;
                    Vec3 spineNode = chest.add(fwd.scale(0.85 - 2.35 * frac))
                            .add(0, 0.52 - 0.24 * frac + 0.08 * Math.sin(age * 0.4 + s), 0);
                    double flameH = (0.48 - 0.05 * s) * (0.8 + 0.3 * Math.sin(age * 0.55 + s * 1.3));
                    HeroVfxPrimitives.crystal(g, spineNode.add(0, flameH * 0.5, 0), 0.10, flameH,
                            (s & 1) == 0 ? 0xE044FF : 0xFF94FF, alpha * 0.88, 2);
                    HeroVfxPrimitives.bolt(g, prevNode, spineNode, 3, 0.10, 0.042, 0xB832FF, 0xFFE0FF, alpha * 0.85, age * 0.8 + s);
                    prevNode = spineNode;
                }
                g.ring(floor.add(0, 0.04, 0), HeroVfxPrimitives.UP, 1.72 * pulse, 0.085,
                        HeroVfxPrimitives.tint(0xD84CFF, alpha * 0.78), 28);
                yield true;
            }
            case "pillager_finale_stride" -> { // 06 Pillager Passive 4th-shot haste: Crimson-gold gunpowder wind rings!
                HeroVfxPrimitives.shockRing(g, base.add(0, 0.08, 0), 0.72, 0.10, 0xFFCC58, 0xE63848, alpha * 0.82, 18);
                yield true;
            }
            default -> false;
        };
    }

    private static void collectPrivateMarkMedallions(Minecraft client, long nowNanos,
                                                     Map<Integer, Map<String, PendingMedallion>> map) {
        if (client.player == null || client.level == null || client.options.hideGui
                || dev.mobarena.fullmod.client.SkeletonClient.ctrl()) return;
        String mark = switch (dev.mobarena.fullmod.client.SkeletonClient.hero()) {
            case "enderman" -> "enderman_offended_060";
            case "pillager" -> "pillager_omen";
            default -> "";
        };
        if (mark.isEmpty()) return;
        double age = nowNanos / 50_000_000.0;
        Vec3 eye = client.gameRenderer.getMainCamera().position();
        for (int id : ClientStatusCounts.privateEntities()) {
            int stacks = ClientStatusCounts.privateCount(id, mark);
            if (stacks <= 0) continue;
            if (!(client.level.getEntity(id) instanceof LivingEntity target) || !target.isAlive() || target.isSpectator()) continue;
            if (target.position().distanceToSqr(eye) > 64 * 64 || !CombatVisibility.entity(client, target)) continue;
            int remTicks = Math.max(1, (int) Math.round(ClientStatusCounts.remainingTicks(id, mark)));
            map.computeIfAbsent(id, ignored -> new LinkedHashMap<>())
                    .put(mark, new PendingMedallion(target, mark, age, 0.96F, stacks, remTicks, overheadPriority(mark)));
        }
    }

    private static void collectOverheadMedallion(Minecraft client, LivingEntity living, String statusKey,
                                                 double age, float alpha, int durationTicks, long elapsedNanos,
                                                 long tickNanos, Map<Integer, Map<String, PendingMedallion>> map) {
        if (alpha < 0.02F || client.options.hideGui) return;
        // Sculk echo, Enderman & Pillager private marks, and any status already drawn as stack pips by HeroResourceLabels
        // must not duplicate or collide with the overhead medallion row.
        if (statusKey.equals("sculk_echo") || statusKey.equals("enderman_offended_060") || statusKey.equals("pillager_omen")) return;
        if (dev.mobarena.fullmod.client.HeroResourceLabels.rendersKey(living.getId(), statusKey)) return;
        if ("poison".equals(statusKey) && dev.mobarena.fullmod.client.ClientStatusCounts.privateCount(living.getId(), "poison") > 0) return;
        int stacks = Math.max(1, dev.mobarena.fullmod.client.ClientStatusCounts.count(living.getId(), statusKey));
        int remTicks = (int) Math.round(dev.mobarena.fullmod.client.ClientStatusCounts.remainingTicks(living.getId(), statusKey));
        if (remTicks <= 0) {
            remTicks = Math.max(1, durationTicks - (int)(elapsedNanos / Math.max(1L, tickNanos)));
        }
        int prio = overheadPriority(statusKey);
        map.computeIfAbsent(living.getId(), ignored -> new LinkedHashMap<>())
                .merge(statusKey, new PendingMedallion(living, statusKey, age, alpha, stacks, remTicks, prio),
                        (a, b) -> b.alpha >= a.alpha ? b : a);
    }

    private static int overheadPriority(String key) {
        return switch (key) {
            case "stun", "airborne", "suppression", "sleep", "fear", "charm", "taunt", "grab" -> 0;
            case "root", "tether", "grounded", "silence", "disarm", "blind", "nightfall_nearsight_v23" -> 1;
            case "slow", "poison", "ignite", "wither", "grievous", "armor_break", "mr_break", "weaken", "exposed" -> 2;
            case "cc_immune", "invulnerable", "haste", "attack_haste" -> 4;
            default -> 3;
        };
    }

    /**
     * Renders high-clarity painted overhead status badges symmetrically centered cleanly ABOVE
     * both the HP bar and any HeroResourceLabels stack/waveform row, and projects their screen
     * coordinates for mouse-dwell BuffHover tooltips.
     */
    private static void flushOverheadMedallions(GpuSkillFx.Geometry out, Minecraft client, float partial,
                                                Map<Integer, Map<String, PendingMedallion>> pending) {
        if (pending.isEmpty() || client.options.hideGui) {
            OVERHEAD_HITS = List.of();
            return;
        }
        org.joml.Quaternionf camRot = TexturedVfxRenderer.cameraRotation();
        org.joml.Vector3f camRight = new org.joml.Vector3f(1, 0, 0).rotate(camRot);
        org.joml.Vector3f camUp = new org.joml.Vector3f(0, 1, 0).rotate(camRot);
        org.joml.Vector3f camFwd = new org.joml.Vector3f(0, 0, -1).rotate(camRot);
        Vec3 right = new Vec3(camRight.x, camRight.y, camRight.z);
        Vec3 up = new Vec3(camUp.x, camUp.y, camUp.z);
        Vec3 normal = new Vec3(camFwd.x, camFwd.y, camFwd.z);
        List<OverheadHit> hits = new ArrayList<>();

        for (var entry : pending.entrySet()) {
            List<PendingMedallion> list = new ArrayList<>(entry.getValue().values());
            list.sort(java.util.Comparator.comparingInt(PendingMedallion::priority)
                    .thenComparing(PendingMedallion::statusKey));
            if (list.size() > 5) list = list.subList(0, 5);
            LivingEntity living = list.get(0).living;
            int resourceRows = dev.mobarena.fullmod.client.HeroResourceLabels.visibleRows(living.getId());
            // Keep overhead badges cleanly above Warden's sculk waveform & all private stack pips!
            double extraLift = resourceRows > 0 ? (0.38 + (resourceRows - 1) * 0.34) : 0.0;
            Vec3 anchor = dev.mobarena.fullmod.client.LivingHealthBars.markPosition(client, living, partial, camRot)
                    .add(up.scale(extraLift));
            int count = list.size();
            double spacing = 0.40;
            for (int i = 0; i < count; i++) {
                PendingMedallion m = list.get(i);
                double centeredOffset = (i - (count - 1) * 0.5) * spacing;
                double bob = Math.sin(m.age * 0.22 + i * 0.9) * 0.018;
                Vec3 center = anchor.add(right.scale(centeredOffset)).add(up.scale(bob));
                String iconKey = switch (m.statusKey) {
                    case "charged_static_v6" -> "volicreeper_storm_v20";
                    case "killer_rabbit_laceration_v6" -> "grievous";
                    case "zombified_piglin_red_eye_guard_v8" -> "zombified_piglin_grudge";
                    case "duelist_focus_v18" -> "exposed";
                    default -> m.statusKey;
                };
                Identifier iconTex = Identifier.fromNamespaceAndPath("mobarena", "textures/vfx/status_badge/" + iconKey + ".png");
                if (client.getResourceManager().getResource(iconTex).isEmpty()) {
                    iconTex = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/sprites/status/" + iconKey + ".png");
                }
                if (client.getResourceManager().getResource(iconTex).isEmpty()) {
                    iconTex = Identifier.fromNamespaceAndPath("mobarena", "textures/item/status_icon/" + iconKey + ".png");
                }
                if (client.getResourceManager().getResource(iconTex).isEmpty()) {
                    iconTex = Identifier.fromNamespaceAndPath("mobarena", "textures/vfx/status_badge/mark.png");
                }
                JsonObject rule = ArenaCatalog.clientSnapshot().buff(m.statusKey);
                int accentRgb = parseHexRgb(ClientRoster.string(rule, "color", "#F2D479"), 0xF2D479);
                double pulse = 0.88 + 0.12 * Math.sin(m.age * 0.28);
                double rBack = 0.175;
                Vec3 backPos = center.add(normal.scale(0.012));
                Vec3 p0 = backPos.subtract(right.scale(rBack)).add(up.scale(rBack));
                Vec3 p1 = backPos.add(right.scale(rBack)).add(up.scale(rBack));
                Vec3 p2 = backPos.add(right.scale(rBack)).subtract(up.scale(rBack));
                Vec3 p3 = backPos.subtract(right.scale(rBack)).subtract(up.scale(rBack));
                out.surface(p0, p1, p2, p3, HeroVfxPrimitives.tint(0x101520, m.alpha * 0.88), 0);
                out.ring(backPos.subtract(normal.scale(0.004)), normal, 0.184, 0.026,
                        HeroVfxPrimitives.tint(accentRgb, m.alpha * 0.96 * pulse), 16);
                TexturedVfxRenderer.addBillboard(iconTex, center.subtract(normal.scale(0.010)), 0.162, 0.0F,
                        TexturedVfxRenderer.tint(0xFFFFFF, m.alpha), false);
                double[] screen = TexturedVfxRenderer.projectToGui(center);
                if (screen != null) {
                    double[] edge = TexturedVfxRenderer.projectToGui(center.add(right.scale(rBack)));
                    double halfPx = edge != null ? Math.clamp(Math.hypot(edge[0] - screen[0], edge[1] - screen[1]), 7.0, 26.0) : 11.0;
                    hits.add(new OverheadHit(living.getId(), m.statusKey, m.stacks, m.remainingTicks, screen[0], screen[1], halfPx));
                }
            }
        }
        OVERHEAD_HITS = hits.isEmpty() ? List.of() : List.copyOf(hits);
    }

    /** Returns true when a Silverfish burrow tunnel entrance is within {@code range} blocks of the player. */
    public static boolean hasNearbyTunnel(net.minecraft.world.entity.Entity player, double range) {
        if (player == null) return false;
        double r2 = range * range;
        Vec3 pos = player.position();
        for (var entry : ATTACHED.values()) {
            if ("visual:v19_tunnel".equals(entry.fx.kind())) {
                double dx = entry.fx.x() - pos.x, dz = entry.fx.z() - pos.z;
                if (dx * dx + dz * dz <= r2) return true;
            }
        }
        return false;
    }

    /** Returns true when an active attached VFX of the given kind is owned by {@code actorId}. */
    public static boolean hasActorFx(int actorId, String kind) {
        for (var entry : ATTACHED.values()) {
            if (entry.fx.owner() == actorId && kind.equals(entry.fx.kind())) return true;
        }
        return false;
    }

    /** Returns live world positions of all active attached VFX of {@code kind} owned by {@code actorId}. */
    public static List<Vec3> attachedPositions(int actorId, String kind) {
        List<Vec3> list = new ArrayList<>();
        for (var entry : ATTACHED.values()) {
            if (entry.fx.owner() == actorId && kind.equals(entry.fx.kind())) {
                list.add(new Vec3(entry.fx.x(), entry.fx.y(), entry.fx.z()));
            }
        }
        return list;
    }

    /** Returns live Guardian W Prisms ({x, y, z, yaw}) owned by {@code actorId} for 1:1 Snell refraction preview. */
    public static List<double[]> attachedPrisms(int actorId) {
        List<double[]> list = new ArrayList<>();
        for (var entry : ATTACHED.values()) {
            if (entry.fx.owner() == actorId && "visual:v23_guardian_prism".equals(entry.fx.kind())) {
                list.add(new double[]{entry.fx.x(), entry.fx.y(), entry.fx.z(), entry.fx.dy()});
            }
        }
        return list;
    }

    private static final List<String> ARMED_STATUSES = List.of("rider_charge_ms", "skeleton_horse_rider_slow_immunity_v8",
            "spider_ambush_v6", "volicreeper_rush_v20", "stray_overcharge_v20", "vindicator_blood_fury_v23",
            "piglin_brute_fury", "cave_spider_fang", "skeleton_return_shot_v8", "vex_wall_phase_v23");

    private static void armedWeapon(Minecraft client, LivingEntity actor, String hero, long now, float partial) {
        // The live BlazeOrbit already conveys charge, orbit size and overheat.
        if ("blaze".equals(hero)) return;
        int id = actor.getId();
        for (String key : ARMED_STATUSES) {
            double ticks = ClientStatusCounts.remainingTicks(id, key);
            if (ticks <= 0 && "rider_charge_ms".equals(key)) ticks = SkeletonVisuals.statusRemainingTicks(id, key);
            if (ticks <= 0) continue;
            Attached attached = ATTACHED.get(id + ":status:" + key);
            double age = attached == null ? now * 1e-9 : Math.max(0, now - attached.start) * 1e-9;
            double remaining = EngineClock.ticksToSeconds(ticks, client.level);
            boolean fangs = "spider".equals(hero) || "cave_spider".equals(hero);
            Vec3 tip = RigSocketRegistry.position(id, fangs ? RigSocketRegistry.RIGHT_FANG : RigSocketRegistry.WEAPON_TIP, partial);
            if (tip == null) tip = actor.getPosition(partial).add(0, actor.getBbHeight() * .57, 0);
            RosterVfx.aura(hero, "basic", id, tip, fangs ? .36f : .58f, age, remaining, true);
            if (fangs) {
                Vec3 left = RigSocketRegistry.position(id, RigSocketRegistry.LEFT_FANG, partial);
                if (left != null) RosterVfx.aura(hero, "basic", id, left, .36f, age, remaining, true);
            }
            break;
        }
    }

    /**
     * Universal weapon empowerment glow for ALL heroes' next-basic-attack buffs
     * (Skeleton Horse Rider E/momentum, Spider ambush, Charged Creeper Q, Stray W,
     * Piglin Brute Fury, Vindicator Blood Fury, Blaze Overheat, Vex Phase, etc.).
     */
    private static void drawEmpoweredWeaponAuras(GpuSkillFx.Geometry g, Minecraft client, long now, float partial) {
        if (client.level == null) return;
        double age = now / 50_000_000.0;
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity actor) || !actor.isAlive() || actor.isSpectator()) continue;
            if (actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) continue;
            if (actor.position().distanceToSqr(g.eye) > 48 * 48 || !CombatVisibility.entity(client, actor)) continue;
            int id = actor.getId();
            String hero = HeroAppearance.all().get(id);
            int glowRgb = empoweredWeaponColor(id);
            if (glowRgb == 0) continue;
            if ("spider".equals(hero) || "cave_spider".equals(hero)) {
                // Arthropod fang ambush/venom aura: compact glowing beads directly on LEFT_FANG & RIGHT_FANG (never a floating face rod!)
                if (g.quads.size() + 14 >= g.limit) break;
                double pulse = 0.78 + 0.22 * Math.sin(age * 0.42);
                Vec3 lf = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        id, dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_FANG, partial);
                Vec3 rf = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        id, dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_FANG, partial);
                if (lf != null) HeroVfxPrimitives.crystal(g, lf, 0.065 * pulse, 0.095 * pulse, glowRgb, 0.90, 2);
                if (rf != null) HeroVfxPrimitives.crystal(g, rf, 0.065 * pulse, 0.095 * pulse, glowRgb, 0.90, 2);
                continue;
            }
            Vec3 base = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                    id, dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_BASE, partial);
            Vec3 tip = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                    id, dev.mobarena.fullmod.client.rig.RigSocketRegistry.WEAPON_TIP, partial);
            if (base == null || tip == null || base.distanceToSqr(tip) < 0.04) {
                if (hero != null && dev.mobarena.fullmod.client.DefaultCostumes.isMonster(hero)) {
                    // Unarmed monster rigs (e.g. Charged Creeper Q / Blaze): subtle ring around core/hands, never a protruding stick!
                    if (g.quads.size() + 14 >= g.limit) break;
                    double pulse = 0.78 + 0.22 * Math.sin(age * 0.42);
                    HeroVfxPrimitives.shockRing(g, actor.getPosition(partial).add(0, 0.22, 0),
                            0.62 * pulse, 0.065, glowRgb, 0xFFFFFF, 0.65 * pulse, 16);
                    continue;
                }
                Vec3 hand = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        id, dev.mobarena.fullmod.client.rig.RigSocketRegistry.RIGHT_HAND, partial);
                if (hand == null) hand = actor.getPosition(partial).add(0, actor.getBbHeight() * 0.58, 0);
                Vec3 fwd = actor.getViewVector(partial).multiply(1, 0, 1);
                fwd = fwd.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : fwd.normalize();
                base = hand;
                tip = hand.add(fwd.scale(0.88)).add(0, 0.22, 0);
            }
            if (g.quads.size() + 20 >= g.limit) break;
            double pulse = 0.78 + 0.22 * Math.sin(age * 0.42);
            int coreRgb = 0xFFFFFF;
            // Inner white-hot edge + outer vivid hero-colored weapon wrap + traveling energy glint!
            g.line(base, tip, 0.115 * pulse, HeroVfxPrimitives.tint(glowRgb, 0.72 * pulse));
            g.line(base, tip, 0.048, HeroVfxPrimitives.tint(coreRgb, 0.94));
            Vec3 dir = tip.subtract(base);
            Vec3 side = HeroVfxPrimitives.rightOf(dir.lengthSqr() > 1e-5 ? dir.normalize() : new Vec3(0, 0, 1));
            double glintT = (age * 0.14) % 1.0;
            Vec3 glint = base.lerp(tip, glintT);
            HeroVfxPrimitives.crystal(g, glint, 0.095, 0.15, glowRgb, 0.92, 2);
            HeroVfxPrimitives.crystal(g, tip, 0.12 * pulse, 0.20 * pulse, glowRgb, 0.94, 2);
            Vec3 mid = base.lerp(tip, 0.55);
            double ang = age * 0.45;
            Vec3 orbit = mid.add(side.scale(Math.cos(ang) * 0.18)).add(0, Math.sin(ang) * 0.18, 0);
            g.line(base.lerp(tip, 0.25), orbit, 0.036, HeroVfxPrimitives.tint(glowRgb, 0.85));
            g.line(orbit, tip, 0.036, HeroVfxPrimitives.tint(coreRgb, 0.88));
        }
    }

    private static int empoweredWeaponColor(int actorId) {
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "rider_charge_ms") > 0
                || SkeletonVisuals.hasStatus(actorId, "rider_charge_ms")
                || dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "skeleton_horse_rider_slow_immunity_v8") > 0)
            return 0x5CEEFF; // Spectral cyan-gold lance charge
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "spider_ambush_v6") > 0) return 0xFF3E62;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "volicreeper_rush_v20") > 0) return 0x62E6FF;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "stray_overcharge_v20") > 0) return 0x7CE8FF;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "vindicator_blood_fury_v23") > 0) return 0xFF3B30;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "piglin_brute_fury") > 0) return 0xFF9626;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "blaze_overheat_v23") > 0) return 0xFF7B1C;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "cave_spider_fang") > 0) return 0x58F268;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "skeleton_return_shot_v8") > 0) return 0x8CF6FF;
        if (dev.mobarena.fullmod.client.ClientStatusCounts.count(actorId, "vex_wall_phase_v23") > 0) return 0x6CD4FF;
        return 0;
    }

    private static int parseHexRgb(String raw, int fallback) {
        if (raw == null || raw.isEmpty()) return fallback;
        String clean = raw.startsWith("#") ? raw.substring(1) : raw;
        try {
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static Vec3 point(Attached value, float partial) {
        var level = Minecraft.getInstance().level;
        Entity actor = level == null ? null : level.getEntity(value.fx.owner());
        return actor != null && !value.fx.kind().startsWith("visual:") ? actor.getPosition(partial)
                : new Vec3(value.fx.x(), value.fx.y(), value.fx.z());
    }

    private static Vec3 targetPoint(int target, Vec3 fallback, float partial) {
        var level = Minecraft.getInstance().level;
        Entity entity = level == null ? null : level.getEntity(target);
        return !(entity instanceof LivingEntity living) || !CombatVisibility.feedback(Minecraft.getInstance(), living)
                ? fallback : entity.getBoundingBox().getCenter()
                .add(entity.getPosition(partial).subtract(entity.position()));
    }

    private static JsonArray layers(JsonObject scene, String stage) {
        JsonObject stages = ClientRoster.object(scene, "stages");
        return stages.has(stage) && stages.get(stage).isJsonArray() ? stages.getAsJsonArray(stage) : new JsonArray();
    }

    private static void renderLayers(GpuSkillFx.Geometry out, JsonArray layers, JsonObject area, Vec3 at, Vec3 heading,
                                     Entity actor, double age, double progress, float alpha, boolean attachment,
                                     int targetId, boolean impact, int serial, float partial) {
        renderLayers(out, layers, area, at, heading, actor, age, progress, alpha, attachment, targetId, impact, serial, partial, null);
    }

    private static void renderLayers(GpuSkillFx.Geometry out, JsonArray layers, JsonObject area, Vec3 at, Vec3 heading,
                                     Entity actor, double age, double progress, float alpha, boolean attachment,
                                     int targetId, boolean impact, int serial, float partial, ClientTerrain.Sample terrain) {
        if (!finite(at) || !finite(heading) || alpha <= .005f) return;
        double distance = at.distanceToSqr(out.eye);
        int allowance = distance < 24 * 24 ? 2048 : distance < 48 * 48 ? 1024 : 512;
        int stop = Math.min(out.limit, out.quads.size() + allowance);
        JsonObject style = ClientRoster.object(area, "_pageStyle");
        Vec3 socket = null;
        int index = 0;
        for (JsonElement element : layers) {
            if (!element.isJsonObject() || out.quads.size() >= stop) break;
            JsonObject layer = element.getAsJsonObject();
            String semanticRole = ClientRoster.string(layer,"role","");
            if (layer.has("whenEmpowered") && ClientRoster.flag(layer, "whenEmpowered") != ClientRoster.flag(area, "_empowered")) {
                index++; continue;
            }
            String consumed = ClientRoster.string(layer, "whenConsumedBuff", "");
            if (!consumed.isEmpty() && !consumed.equals(ClientRoster.string(area, "_consumedBuff", ""))) { index++; continue; }
            String buff = ClientRoster.string(layer, "whenBuff", "");
            if (!buff.isEmpty()) {
                int subject = ClientRoster.string(layer, "subject", "self").equals("target") ? targetId : actor == null ? -1 : actor.getId();
                int stacks = ClientRoster.flag(area, "_privateStacks") ? ClientStatusCounts.privateCount(subject, buff)
                        : impact && actor != null && ClientRoster.string(layer, "subject", "self").equals("target")
                        ? ClientStatusCounts.impactCount(actor.getId(), serial, buff)
                        : ClientStatusCounts.count(subject, buff);
                if (stacks < ClientRoster.number(layer, "minStacks", 1)
                        || stacks > ClientRoster.number(layer, "maxStacks", 128)) { index++; continue; }
            }
            if (attachment && ClientRoster.flag(area, "_isDebuff")) {
                String layerId = ClientRoster.string(layer, "id", "");
                if (layerId.equals("status-foot-circuit") && !ClientRoster.flag(area, "_footRestraint")) {
                    index++; continue;
                }
            }
            double start = ClientRoster.number(layer, "delay", 0), duration = ClientRoster.number(layer, "duration", 1);
            if (progress < start || duration <= 0 || progress >= start + duration) { index++; continue; }
            double p = Math.clamp((progress - start) / duration, 0, 1);
            Vec3 scale = vector(layer, "scale", new Vec3(1, 1, 1)), offset = vector(layer, "offset", Vec3.ZERO);
            Vec3 origin = at, direction = heading;
            String space = ClientRoster.string(layer, "space", "fit"), shape = ClientRoster.string(area, "shape", "");
            boolean visualTail = ClientRoster.flag(area, "_visualTail");
            if (visualTail && (space.equals("terrain") || space.equals("link") || ClientRoster.flag(layer, "noTail"))) { index++; continue; }
            boolean link = space.equals("link") || space.equals("path") && ClientRoster.string(area, "anchor", "").equals("lock");
            double radius = Math.clamp(ClientRoster.number(area, "radius", 1), .05, 64);
            double length = Math.clamp(ClientRoster.number(area, "length", 1), .05, 128);
            boolean terminalFan = ClientRoster.flag(layer, "terminalFan") && shape.equals("line_fan");
            boolean fromMouth = ClientRoster.flag(layer, "fromDragonMouth");
            boolean fromSocket = !style.isEmpty() && !visualTail && !attachment && ClientRoster.flag(layer, "sourceSocket");
            if (fromSocket && socket == null)
                socket = castSocket(actor, ClientRoster.string(area,"_pageHero",""),ClientRoster.string(area,"_pageSkill",""),style,partial);
            if (fromSocket && socket != null) origin = socket;
            else if (fromMouth) {
                origin = dragonMouth(actor, partial);
                if (origin == null) { index++; continue; }
            }
            if (link && actor != null) {
                if (!fromMouth && !(fromSocket && socket != null)) origin = actor.getEyePosition(partial);
                // Breath ends at the authorized ground pool even if an enemy inside it subsequently moves.
                direction = (fromMouth ? at : targetPoint(targetId, at, partial)).subtract(origin);
                length = Math.max(.01, direction.length());
                scale = scale.multiply(1, 1, length * (ClientRoster.flag(layer, "forward") ? 1 : .5));
            } else if (space.equals("actor") && actor != null && !visualTail && !fromMouth && !fromSocket) {
                origin = actor.getPosition(partial);
            } else if (space.equals("target")) {
                origin = targetPoint(targetId, at, partial);
            } else if (!attachment && List.of("fit", "field", "ground", "path").contains(space)) {
                if (terminalFan) {
                    double reach = Math.clamp(ClientRoster.number(area, "endLength", 4), .05, 64);
                    scale = scale.multiply(reach, 1, reach);
                    Vec3 flat = heading.multiply(1, 0, 1).normalize();
                    origin = origin.add(flat.scale(length));
                } else if (shape.equals("line") || shape.equals("box") || shape.equals("line_fan") || shape.equals("ellipse")) {
                    scale = scale.multiply(Math.max(.05, ClientRoster.number(area, "width", radius * 2)) * .5, 1,
                            length * (ClientRoster.flag(layer, "forward") ? 1 : .5));
                } else if (shape.equals("cone")) scale = scale.multiply(length, 1, length);
                else if (shape.equals("cross")) {
                    Vec3 flat = heading.multiply(1, 0, 1);
                    direction = SkillShapeGeometry.footprintHeading(area, flat.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : flat);
                    scale = scale.multiply(length, 1, length);
                }
                else scale = scale.multiply(radius, 1, radius);
            }
            String anchor = ClientRoster.string(area, "anchor", "");
            if (!link && !ClientRoster.flag(layer, "pitch") && !anchor.equals("projectile") && !anchor.equals("path"))
                direction = direction.multiply(1, 0, 1);
            if (direction.lengthSqr() < 1e-8) direction = new Vec3(0, 0, 1);
            direction = direction.normalize();
            Vec3 right = new Vec3(direction.z, 0, -direction.x).normalize();
            if (right.lengthSqr() < 1e-8) right = new Vec3(1, 0, 0);
            Vec3 up = direction.cross(right).normalize();
            if (up.y < 0) up = up.scale(-1);
            if (space.equals("terrain")) {
                right = new Vec3(1, 0, 0); up = new Vec3(0, 1, 0); direction = new Vec3(0, 0, 1);
            }
            if (link || !attachment && !terminalFan && (shape.equals("line") || shape.equals("box") || shape.equals("line_fan"))
                    && List.of("fit", "field", "ground", "path").contains(space)) {
                if (!ClientRoster.flag(layer, "forward")) origin = origin.add(direction.scale(length * .5));
            }
            origin = origin.add(right.scale(offset.x)).add(up.scale(offset.y)).add(direction.scale(offset.z));
            if (ClientRoster.flag(area, "_visualTail") && (space.equals("terrain") || ClientRoster.flag(layer, "noTail"))) { index++; continue; }
            String motion = visualTail ? "still" : ClientRoster.string(layer, "motion", "still");
            Vec3 stableScale = scale, stableOrigin = origin;
            double time = age * .05 * ClientRoster.number(layer, "speed", 1), turn = 0, roll = 0;
            double visibility = alpha * ClientRoster.number(layer, "alpha", 1);
            switch (motion) {
                case "spin", "orbit", "coil" -> turn = time * (motion.equals("coil") ? 1.8 : 1.1);
                case "pulse" -> scale = scale.scale(.94 + .06 * Math.sin(time * 6));
                case "grow" -> scale = scale.scale(.1 + .9 * Math.min(1, p * 3));
                case "rise" -> origin = origin.add(0, (1 - Math.exp(-p * 7)) * .18, 0);
                case "shatter" -> { scale = scale.scale(.4 + p * 1.2); visibility *= 1 - p; }
                case "sweep" -> turn = (p - .5) * Math.PI * 1.5;
                case "wave" -> origin = origin.add(0, Math.sin(time * 5) * .06, 0);
                case "fall" -> origin = origin.add(0, (1 - p) * 1.8, 0);
                case "flicker" -> visibility *= .7 + .3 * Math.sin(time * 17 + index);
                case "billow" -> { scale = scale.scale(.8 + .2 * Math.sin(time * 2.6)); origin = origin.add(0, p * .2, 0); }
                case "ripple" -> { scale = scale.multiply(.4 + (time * .7 % 1) * .8, 1, .4 + (time * .7 % 1) * .8); }
                case "flutter" -> roll = Math.sin(time * 8) * .15;
                case "recoil" -> origin = origin.subtract(direction.scale(Math.sin(p * Math.PI) * .18));
                default -> { }
            }
            if (link) { scale = new Vec3(scale.x, scale.y, stableScale.z); origin = stableOrigin; }
            if (space.equals("terrain")) {
                scale = stableScale; origin = stableOrigin;
                if (!ClientRoster.flag(layer, "webSurface")) visibility *= .82 + .18 * Math.sin(time * 3);
                turn = roll = 0;
            }
            if ((ClientRoster.flag(area, "_warning") || ClientRoster.flag(layer, "boundary"))
                    && List.of("fit", "field", "ground", "path").contains(space) && !link) {
                scale = stableScale; origin = stableOrigin; turn = roll = 0;
                visibility *= .84 + .16 * Math.sin(time * 4);
            }
            String axis = ClientRoster.string(layer, "axis", link ? "z" : "y");
            Vec3 spin = switch (axis) { case "x" -> new Vec3(Math.toDegrees(turn), 0, Math.toDegrees(roll));
                case "z" -> new Vec3(0, 0, Math.toDegrees(turn + roll)); default -> new Vec3(0, Math.toDegrees(turn), Math.toDegrees(roll)); };
            Vec3 rotation = vector(layer, "rotation", Vec3.ZERO).add(spin);
            boolean billboard = ClientRoster.flag(layer, "billboard");
            if (billboard) {
                Vec3 camera = out.eye.subtract(origin).normalize();
                right = new Vec3(camera.z, 0, -camera.x).normalize();
                if (right.lengthSqr() < 1e-8) right = new Vec3(1, 0, 0);
                up = camera.cross(right).normalize(); direction = camera;
            }
            JsonArray mesh = layer.has("mesh") ? layer.getAsJsonArray("mesh") : new JsonArray();
            boolean onTerrain = space.equals("terrain");
            if (onTerrain && (terrain == null || !terrain.material().equals(ClientRoster.string(layer, "terrain", "prismarine")))) continue;
            if (onTerrain && terrain.web() && ClientRoster.flag(layer, "webSurface")) {
                CaveWebSurface web = new CaveWebSurface(terrain);
                for (Face face : compiled(mesh)) {
                    if (out.quads.size() >= stop) break;
                    double light = visibility;
                    if (face.material == 2) light *= .86 + .14 * Math.sin(time * 2.2 + face.a.x * 5 + face.a.z * 3);
                    web.draw(out, stop, web.framePoint(face.a), web.framePoint(face.b),
                            web.framePoint(face.c), web.framePoint(face.d), alpha(face.color, light), face.material);
                }
                index++;
                continue;
            }
            List<Vec3> origins = onTerrain ? terrain.cells() : List.of(origin);
            cells: for (Vec3 position : origins) {
                if (out.quads.size() >= stop) break;
                Vec3 cell = onTerrain ? position.add(offset) : position;
                Vec3 cellScale = scale;
                if (onTerrain && terrain.web()) {
                    double edge = terrain.radius() - position.subtract(terrain.origin()).horizontalDistance();
                    double growth = .16 + .84 * Math.clamp(edge / .8, 0, 1);
                    cellScale = scale.scale(growth);
                }
                for (Face face : compiled(mesh)) {
                    if (out.quads.size() >= stop) break cells;
                    Vec3 a = world(face.a, cellScale, rotation, cell, right, up, direction);
                    Vec3 b = world(face.b, cellScale, rotation, cell, right, up, direction);
                    Vec3 c = world(face.c, cellScale, rotation, cell, right, up, direction);
                    Vec3 d = world(face.d, cellScale, rotation, cell, right, up, direction);
                    Vec3 middle = a.add(b).add(c).add(d).scale(.25);
                    // Own first-person surfaces fade near the eye instead of covering the entire screen.
                    double clearance = actor != null && actor == Minecraft.getInstance().getCameraEntity()
                            ? Math.clamp((middle.distanceTo(out.eye) - .22) / .48, 0, 1) : 1;
                    int color = alpha(face.color, visibility * clearance);
                    if ((color >>> 24) > 1) PageSkillMaterials.surface(out,a,b,c,d,color,face.material,style,semanticRole);
                }
            }
            index++;
        }
    }

    private static Vec3 world(Vec3 point, Vec3 scale, Vec3 rotation, Vec3 origin, Vec3 right, Vec3 up, Vec3 forward) {
        Vec3 p = rotate(point.multiply(scale), rotation);
        return origin.add(right.scale(p.x)).add(up.scale(p.y)).add(forward.scale(p.z));
    }

    private static Vec3 rotate(Vec3 p, Vec3 angles) {
        double x = Math.toRadians(angles.x), y = Math.toRadians(angles.y), z = Math.toRadians(angles.z);
        double px = p.x, py = p.y * Math.cos(x) - p.z * Math.sin(x), pz = p.y * Math.sin(x) + p.z * Math.cos(x);
        double qx = px * Math.cos(y) + pz * Math.sin(y), qz = -px * Math.sin(y) + pz * Math.cos(y);
        return new Vec3(qx * Math.cos(z) - py * Math.sin(z), qx * Math.sin(z) + py * Math.cos(z), qz);
    }

    private static List<Face> compiled(JsonArray mesh) {
        List<Face> prior = MESHES.get(mesh);
        if (prior != null) return prior;
        List<Face> result = new ArrayList<>();
        for (JsonElement element : mesh) {
            if (!element.isJsonObject() || result.size() >= MAX_LAYER_FACES) break;
            JsonObject part = element.getAsJsonObject();
            String materialName = ClientRoster.string(part, "material", "solid");
            int material = switch (materialName) { case "glass" -> 1; case "energy" -> 2; case "smoke" -> 3; case "rune" -> 4; default -> 0; };
            int color = color(ClientRoster.string(part, "color", "#FFFFFF"), ClientRoster.number(part, "alpha", 1));
            Vec3 center = vector(part, "center", Vec3.ZERO), size = vector(part, "size", new Vec3(1, 1, 1));
            Vec3 rotation = vector(part, "rotation", Vec3.ZERO);
            String kind = ClientRoster.string(part, "kind", "");
            if (kind.equals("box") || kind.equals("shard") || kind.equals("spike")) {
                if (kind.equals("box")) box(result, center, size, rotation, color, material);
                else pyramid(result, center, size, rotation, color, material, kind.equals("shard"));
            } else if (kind.equals("ring") || kind.equals("arc")) {
                int count = (int)Math.clamp(ClientRoster.number(part, "segments", 24), 3, 64);
                double radius = ClientRoster.number(part, "radius", .5), width = ClientRoster.number(part, "width", .03);
                double start = Math.toRadians(ClientRoster.number(part, "start", 0));
                double end = Math.toRadians(ClientRoster.number(part, "end", 360));
                String axis = ClientRoster.string(part, "axis", "y");
                for (int i = 0; i < count; i++) {
                    double a = start + (end - start) * i / count, b = start + (end - start) * (i + 1) / count;
                    add(result, plane(a, radius - width, axis).add(center), plane(a, radius + width, axis).add(center),
                            plane(b, radius + width, axis).add(center), plane(b, radius - width, axis).add(center), color, material);
                }
            } else if (kind.equals("sphere")) {
                int columns = (int)Math.clamp(ClientRoster.number(part, "segments", 12), 4, 24);
                int rows = (int)Math.clamp(ClientRoster.number(part, "rings", 6), 3, 12);
                double radius = ClientRoster.number(part, "radius", .5);
                for (int y = 0; y < rows; y++) for (int x = 0; x < columns; x++) {
                    add(result, sphere(x, y, columns, rows, radius).add(center), sphere(x + 1, y, columns, rows, radius).add(center),
                            sphere(x + 1, y + 1, columns, rows, radius).add(center), sphere(x, y + 1, columns, rows, radius).add(center),
                            shade(color, .72 + .28 * (y + 1) / rows), material);
                }
            } else if (kind.equals("line") || kind.equals("tube")) {
                if (!part.has("points") || !part.get("points").isJsonArray()) continue;
                JsonArray points = part.getAsJsonArray("points");
                double width = ClientRoster.number(part, "width", .025);
                for (int i = 1; i < Math.min(128, points.size()); i++) segment(result, vector(points.get(i - 1)), vector(points.get(i)),
                        width, color, material, kind.equals("tube"));
            }
        }
        List<Face> immutable = List.copyOf(result);
        if (MESHES.size() >= MAX_CACHED_LAYERS) MESHES.remove(MESH_ORDER.removeFirst());
        MESH_ORDER.addLast(mesh);
        MESHES.put(mesh, immutable);
        return immutable;
    }

    private static Vec3 plane(double angle, double radius, String axis) {
        double a = Math.cos(angle) * radius, b = Math.sin(angle) * radius;
        return switch (axis) { case "z" -> new Vec3(a, b, 0); case "x" -> new Vec3(0, a, b); default -> new Vec3(a, 0, b); };
    }

    private static Vec3 sphere(int x, int y, int columns, int rows, double radius) {
        double a = x * Math.PI * 2 / columns, b = y * Math.PI / rows - Math.PI / 2;
        return new Vec3(Math.cos(a) * Math.cos(b) * radius, Math.sin(b) * radius, Math.sin(a) * Math.cos(b) * radius);
    }

    private static void box(List<Face> out, Vec3 center, Vec3 size, Vec3 rotation, int color, int material) {
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) p[i] = rotate(new Vec3((i & 1) == 0 ? -size.x * .5 : size.x * .5,
                (i & 2) == 0 ? -size.y * .5 : size.y * .5, (i & 4) == 0 ? -size.z * .5 : size.z * .5), rotation).add(center);
        int[][] faces = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
        double[] light = {.69, .82, .55, 1, .76, .88};
        for (int i = 0; i < faces.length; i++) { int[] f = faces[i]; add(out, p[f[0]], p[f[1]], p[f[2]], p[f[3]], shade(color, light[i]), material); }
    }

    private static void pyramid(List<Face> out, Vec3 center, Vec3 size, Vec3 rotation, int color, int material, boolean diamond) {
        Vec3[] ring = {new Vec3(-size.x * .5, 0, 0), new Vec3(0, 0, size.z * .5),
                new Vec3(size.x * .5, 0, 0), new Vec3(0, 0, -size.z * .5)};
        Vec3 top = rotate(new Vec3(0, size.y * .5, 0), rotation).add(center);
        Vec3 bottom = rotate(new Vec3(0, -size.y * .5, 0), rotation).add(center);
        for (int i = 0; i < 4; i++) {
            Vec3 a = rotate(ring[i].add(0, diamond ? 0 : -size.y * .5, 0), rotation).add(center);
            Vec3 b = rotate(ring[(i + 1) % 4].add(0, diamond ? 0 : -size.y * .5, 0), rotation).add(center);
            add(out, a, b, top, top, shade(color, .7 + .1 * i), material);
            if (diamond) add(out, b, a, bottom, bottom, shade(color, .55 + .08 * i), material);
        }
    }

    private static void segment(List<Face> out, Vec3 a, Vec3 b, double width, int color, int material, boolean tube) {
        Vec3 delta = b.subtract(a);
        if (delta.lengthSqr() < 1e-9) return;
        Vec3 side = delta.cross(Math.abs(delta.normalize().y) > .8 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(width);
        Vec3 up = delta.normalize().cross(side.normalize()).scale(width);
        add(out, a.subtract(side), a.add(side), b.add(side), b.subtract(side), color, material);
        add(out, a.subtract(up), a.add(up), b.add(up), b.subtract(up), color, material);
        if (tube) {
            add(out, a.add(side).subtract(up), a.add(side).add(up), b.add(side).add(up), b.add(side).subtract(up), shade(color, .8), material);
            add(out, a.subtract(side).add(up), a.subtract(side).subtract(up), b.subtract(side).subtract(up), b.subtract(side).add(up), shade(color, .6), material);
        }
    }

    private static void add(List<Face> out, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material) {
        if (out.size() < MAX_LAYER_FACES && finite(a) && finite(b) && finite(c) && finite(d)) out.add(new Face(a, b, c, d, color, material));
    }

    private static int alpha(int color, double multiplier) {
        return (int)Math.clamp((color >>> 24) * multiplier, 0, 255) << 24 | color & 0xffffff;
    }

    private static int shade(int color, double factor) {
        return color & 0xff000000 | (int)((color >>> 16 & 255) * factor) << 16
                | (int)((color >>> 8 & 255) * factor) << 8 | (int)((color & 255) * factor);
    }

    private static int color(String value, double opacity) {
        int rgb = value.matches("#[0-9a-fA-F]{6}") ? Integer.parseInt(value.substring(1), 16) : 0xffffff;
        return (int)Math.clamp(opacity * 255, 0, 255) << 24 | rgb;
    }

    private static Vec3 vector(JsonObject source, String key, Vec3 fallback) {
        return source.has(key) && source.get(key).isJsonArray() ? vector(source.get(key)) : fallback;
    }

    private static Vec3 vector(JsonElement value) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() != 3) return Vec3.ZERO;
        JsonArray array = value.getAsJsonArray();
        try {
            Vec3 result = new Vec3(array.get(0).getAsDouble(), array.get(1).getAsDouble(), array.get(2).getAsDouble());
            return finite(result) ? result : Vec3.ZERO;
        } catch (RuntimeException invalid) { return Vec3.ZERO; }
    }

    private static boolean finite(Vec3 point) { return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z); }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        ART = load();
    }

    private static JsonObject load() {
        try {
            var resource = Minecraft.getInstance().getResourceManager()
                    .getResource(Identifier.fromNamespaceAndPath("mobarena", "native_skill_scenes.json"));
            var stream = resource.isPresent() ? resource.get().open()
                    : NativeSkillScenes.class.getResourceAsStream("/assets/mobarena/native_skill_scenes.json");
            if (stream == null) throw new IllegalStateException("Missing native skill scenes");
            try (stream) {
                byte[] bytes = stream.readNBytes(8 * 1024 * 1024 + 1);
                if (bytes.length > 8 * 1024 * 1024) throw new IllegalStateException("Native scene file exceeds 8 MiB");
                JsonObject result = new Gson().fromJson(new String(bytes, StandardCharsets.UTF_8), JsonObject.class);
                NativeSceneSchema.check(result);
                return result;
            }
        } catch (java.io.IOException | RuntimeException failure) {
            LOG.error("Cannot load native skill scenes; retaining legacy item effects until resource reload", failure);
            return new JsonObject();
        }
    }
}
