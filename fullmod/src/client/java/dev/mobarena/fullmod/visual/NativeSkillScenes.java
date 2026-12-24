package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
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
    private record Attached(Wire.Fx fx, long start, long updated) {}
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/SkillScenes");
    private static JsonObject ART = new JsonObject();
    private static boolean loaded;
    private static final Map<String, Attached> ATTACHED = new LinkedHashMap<>();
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
        if (kind.startsWith("visual:")) return SignatureVisuals.handles(kind) || ClientRoster.object(ART, "visuals").has(kind.substring(7));
        return false;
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
        if (fx.duration() <= 0) { ATTACHED.remove(key); return; }
        long now = GpuSkillFx.visualTimeNanos();
        Attached previous = ATTACHED.get(key);
        if (previous == null && ATTACHED.size() >= MAX_ATTACHED) ATTACHED.remove(ATTACHED.keySet().iterator().next());
        boolean restart = previous == null || kind.startsWith("visual:") && !SignatureVisuals.persistent(kind);
        ATTACHED.put(key, new Attached(fx, restart ? now : previous.start, now));
    }

    public static void clear() {
        ATTACHED.clear();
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
        ATTACHED.values().removeIf(value -> value.fx.owner() == actor);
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
                SixHeroVisuals.field(out, skill, region.area(), at, direction, ageTicks, alpha, false);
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
        boolean gallop = ExpansionScenes.gallop(hero, skill);
        boolean suppressDecal = gallop || Page1HeroVisuals.ownsFootprint(hero, skill)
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
        if (!suppressDecal && !Page2HeroVisuals.ownsGround(hero, skill)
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
        if (pageCustom && !skipDupCast) {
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
        boolean suppressLegacy = arrival || customFootprint(hero, skill)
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

    static boolean object(GpuSkillFx.Geometry out, ClientObjects.Sample sample, Entity actor, float partial) {
        ensureLoaded();
        if (!CombatVisibility.region(Minecraft.getInstance(), sample.center())) return true;
        String kind = sample.kind();
        JsonObject binding = ClientRoster.object(ClientRoster.object(ART, "objects"), kind);
        if (binding.isEmpty()) return false;
        JsonObject scene = profile(ClientRoster.string(binding, "hero", ""), ClientRoster.string(binding, "skill", ""));
        String stage = sample.windupRemaining() > 0 ? ClientRoster.string(binding, "windup", "windup")
                : ClientRoster.string(binding, "stage", "field");
        JsonArray selected = layers(scene, stage);
        if (selected.isEmpty()) selected = layers(scene, "cast");
        JsonObject area = new JsonObject();
        String hero = ClientRoster.string(binding,"hero",""), skill = ClientRoster.string(binding,"skill","");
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
        // Stray W (iceblind): stepped jagged translucent glacier-ice pillar wall encasing packed_ice cells!
        if (sample.material().equals("packed_ice")) {
            drawStrayGlacierWall(out, sample);
            return;
        }
        // Elder Guardian W: glowing blue cracks overlaid on stone_brick_wall / cracked_stone_bricks!
        if (sample.material().equals("stone_brick_wall") || sample.material().equals("cracked_stone_bricks")) {
            boolean wallProfile = sample.material().equals("stone_brick_wall");
            float wallAlpha = (float)Math.min(1, sample.remaining() / 5.0);
            for (Vec3 cell : sample.cells()) {
                if (out.quads.size() >= out.limit) break;
                HeroVfxPrimitives.crackedBrickGlow(out, cell, sample.age(), wallAlpha, wallProfile);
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
                // Strictly bound particles INSIDE the actual web footprint (never emit around an outer-edge cell!)
                JsonObject webArea = new JsonObject();
                webArea.addProperty("radius", Math.max(0.8, sample.radius() * 0.84));
                double groundY = sample.cells().getFirst().y;
                Vec3 webCenter = new Vec3(sample.origin().x, groundY, sample.origin().z);
                HeroVfxParticles.emitSkill("cave_spider", "mine", webArea, Wire.CUE_FIELD_START, webCenter, sample.direction(), true);
            }
            return;
        }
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
        if (!MatchClient.paused() && level != null && MatchClient.gameTime(level.getGameTime()) % terrainInterval == 0) {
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

    static void attached(GpuSkillFx.Geometry out, long now, float partial) {
        ensureLoaded();
        var client = Minecraft.getInstance();
        if (client.level == null) return;
        long tickNanos = EngineClock.nanosPerTick(client.level);
        int maxAttachedTicks = 12000 * EngineClock.scale(client.level);
        ATTACHED.values().removeIf(value -> now - value.updated >= Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos);
        List<Attached> visible = new ArrayList<>(ATTACHED.values());
        SixHeroVisuals.marks(out, client, now, partial);
        CreeperVeil.draw(out, client, now, partial);
        visible.sort((a, b) -> Double.compare(point(a, partial).distanceToSqr(out.eye), point(b, partial).distanceToSqr(out.eye)));
        // Group the type and caster leases before drawing. A parry is a stance, not absorption.
        Map<LivingEntity, ShieldSurface> shields = new LinkedHashMap<>();
        for (var it = visible.iterator(); it.hasNext();) {
            Attached value = it.next();
            String kind = value.fx.kind();
            if (!kind.startsWith("shield:") && !kind.startsWith("shield_style:")) continue;
            if (kind.startsWith("shield_style:damage_block:") || kind.startsWith("shield_style:physical_block:")) continue;
            it.remove();
            if (!(client.level.getEntity(value.fx.owner()) instanceof LivingEntity actor)
                    || !actor.isAlive() || actor.isSpectator() || actor.position().distanceToSqr(out.eye) > 64 * 64
                    || (actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson())
                    || !CombatVisibility.feedback(client, actor)) continue;
            long end = value.updated + Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
            shields.computeIfAbsent(actor, ignored -> new ShieldSurface()).add(kind, value.start, end);
        }
        SkinEffects.clear();
        int remaining = shields.size();
        int budget = (out.limit - out.quads.size()) * 3 / 4;
        for (var entry : shields.entrySet()) {
            int allowance = budget / Math.min(10, remaining--);
            int before = out.shieldBudget;
            entry.getValue().prepare(out, entry.getKey(), partial, now, allowance);
            budget -= out.shieldBudget - before;
            if (budget < ShieldSurface.MIN_QUADS) break;
        }
        out.limit -= out.shieldBudget;
        int rendered = 0;
        for (Attached value : visible) {
            if (rendered >= 48 || out.quads.size() >= out.limit) break;
            Entity actor = client.level.getEntity(value.fx.owner());
            String kind = value.fx.kind();
            boolean visual = kind.startsWith("visual:");
            if (!visual && (actor == null || actor.isSpectator()
                    || actor instanceof LivingEntity living && !living.isAlive())) continue;
            if (!visual && actor instanceof LivingEntity living && !CombatVisibility.feedback(client, living)) continue;
            if (visual && actor instanceof LivingEntity living && !CombatVisibility.entity(client, living)) actor = null;
            if (visual && SignatureVisuals.handles(kind)) {
                Vec3 at = point(value, partial);
                Vec3 data = new Vec3(value.fx.dx(), value.fx.dy(), value.fx.dz());
                if (!finite(data)) continue;
                if (SignatureVisuals.followsActor(kind)) {
                    if (!(actor instanceof LivingEntity victim) || !victim.isAlive() || victim.isSpectator()) continue;
                    at = victim.getPosition(partial);
                }
                long length = Math.clamp(value.fx.duration(), 1, maxAttachedTicks) * tickNanos;
                double age = (now - value.start) / 50_000_000.0;
                double progress = (double) (now - value.updated) / length;
                Vec3 center = SignatureVisuals.travels(kind) ? at.add(data.scale(progress)) : at;
                if (center.distanceToSqr(out.eye) > 64 * 64 || !CombatVisibility.region(client, center)) continue;
                if (SignatureVisuals.beam(kind) && !CombatVisibility.region(client, at.add(data))) {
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
                SignatureVisuals.draw(out, kind, at, data, age, progress);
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
            if (kind.startsWith("status:") && SixHeroVisuals.status(kind.substring(7))) {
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
            if (kind.startsWith("status:") && BiomeStatusVisuals.handles(kind.substring(7))) {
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
            else if (kind.equals("shield_style:damage_block:wither_skeleton")) scene = profile("wither_skeleton", "sidestep");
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
            if (kind.equals("shield_style:damage_block:wither_skeleton") && actor != null) {
                Vec3 fwd = actor.getViewVector(partial).multiply(1, 0, 1);
                if (fwd.lengthSqr() < 1e-6) fwd = new Vec3(0, 0, 1);
                else fwd = fwd.normalize();
                Vec3 side = HeroVfxPrimitives.rightOf(fwd);
                Vec3 chest = actor.getPosition(partial).add(0, 1.14, 0).add(fwd.scale(0.46));
                Vec3 pA = chest.add(side.scale(-0.56)).add(0, -0.44, 0);
                Vec3 pB = chest.add(side.scale(0.56)).add(0, 0.44, 0);
                double pulse = 0.80 + 0.20 * Math.sin(age * 0.25);
                out.line(pA, pB, 0.085, HeroVfxPrimitives.tint(0x28222E, alpha * 0.86));
                out.line(pA.add(fwd.scale(0.02)), pB.add(fwd.scale(0.02)), 0.036, HeroVfxPrimitives.tint(0xFF6A32, alpha * pulse));
                out.line(pA.add(fwd.scale(0.03)), pB.add(fwd.scale(0.03)), 0.016, HeroVfxPrimitives.tint(0xFFD6B0, alpha * 0.92));
                Vec3 pC = chest.add(side.scale(-.56)).add(0, .44, 0);
                Vec3 pD = chest.add(side.scale(.56)).add(0, -.44, 0);
                out.line(pC, pD, .07, HeroVfxPrimitives.tint(0x593884, alpha * .86));
                out.line(pC, pD, .032, HeroVfxPrimitives.tint(0xA8EDFF, alpha * pulse));
                HeroVfxPrimitives.shockArc(out, actor.getPosition(partial).add(0, 0.08, 0), fwd, side,
                        0.72, 1.05, 0.09, 0xFFD0A8, 0xFF5A2A, alpha * 0.68, 12);
                rendered++;
                continue;
            }
            if (actor != null && drawBatch1Attachment(out, kind, statusKey, actor, age, alpha, partial)) {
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
                int debuffInterval = EngineClock.legacyTicksToEngine(privateStacks ? 8 : 10, client.level);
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
            case "skeleton_draw" -> { // 01 Skeleton E (draw): Blazing soul-emerald flame wisps on bow & quiver!
                Vec3 bow = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.LEFT_HAND, partial);
                Vec3 quiver = dev.mobarena.fullmod.client.rig.RigSocketRegistry.position(
                        actor.getId(), dev.mobarena.fullmod.client.rig.RigSocketRegistry.BACK, partial);
                if (bow != null) HeroVfxPrimitives.crystal(g, bow, 0.14, 0.24, 0x72F0D2, alpha * 0.85, 2);
                if (quiver != null) HeroVfxPrimitives.crystal(g, quiver.add(0, 0.22, 0), 0.12, 0.22, 0x9EFFEA, alpha * 0.80, 2);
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
            case "zombified_piglin_grudge" -> { // 04 Zombified Piglin Passive (feud): Crimson-gold coin & crossed-swords emblem overhead!
                Vec3 mark = base.add(0, headY, 0);
                double bob = Math.sin(age * 0.22) * 0.05;
                Vec3 c = mark.add(0, bob, 0);
                // Golden coin disc + crossed crimson-gold blades!
                g.ring(c, fwd, 0.22, 0.055, HeroVfxPrimitives.tint(0xFFD85E, alpha * 0.96), 16);
                HeroVfxPrimitives.crystal(g, c, 0.12, 0.12, 0xE83238, alpha * 0.92, 2);
                for (int s : new int[]{-1, 1}) {
                    Vec3 b0 = c.add(side.scale(-s * 0.28)).add(0, -0.24, 0);
                    Vec3 b1 = c.add(side.scale(s * 0.28)).add(0, 0.24, 0);
                    g.line(b0, b1, 0.046, HeroVfxPrimitives.tint(0xFFE6A8, alpha * 0.96));
                    g.line(b0, b0.lerp(b1, 0.35), 0.068, HeroVfxPrimitives.tint(0xE83238, alpha * 0.92));
                }
                yield true;
            }
            case "zombified_piglin_red_eye_guard_v8" -> { // 04 Zombified Piglin W (rally): Overhead red-eye war emblem & dark-gold plates!
                Vec3 eyeMark = base.add(0, headY, 0);
                g.line(eyeMark.subtract(side.scale(0.32)), eyeMark.add(side.scale(0.32)), 0.11, HeroVfxPrimitives.tint(0xE8222E, alpha * 0.94));
                HeroVfxPrimitives.crystal(g, eyeMark, 0.11, 0.18, 0xFFF0A8, alpha * 0.96, 2);
                HeroVfxPrimitives.shockRing(g, base.add(0, 0.95, 0), 0.68, 0.09, 0xF5B82E, 0x3A1014, alpha * 0.80, 16);
                yield true;
            }
            case "enderman_offended_060" -> { // 05 Enderman Passive (gaze): Sharp violet-magenta vertical slit-eye rift mark overhead!
                Vec3 mark = base.add(0, headY, 0);
                // Horizontal magenta eye sclera + razor vertical dark-violet pupil slit!
                g.line(mark.subtract(side.scale(0.30)), mark.add(side.scale(0.30)), 0.12, HeroVfxPrimitives.tint(0xD038FF, alpha * 0.94));
                g.line(mark.subtract(side.scale(0.20)), mark.add(side.scale(0.20)), 0.06, HeroVfxPrimitives.tint(0xF7B8FF, alpha * 0.96));
                g.line(mark.add(0, -0.22, 0), mark.add(0, 0.22, 0), 0.052, HeroVfxPrimitives.tint(0x180628, alpha * 0.98));
                yield true;
            }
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
            case "pillager_omen" -> { // 06 Pillager W/R Omen: Crimson illager skull-banner mark overhead!
                Vec3 mark = base.add(0, headY + 0.06, 0);
                // Vertical banner pennant + crimson illager crossbars + glowing gold brow!
                g.line(mark.add(0, 0.24, 0), mark.add(0, -0.22, 0), 0.22, HeroVfxPrimitives.tint(0x30262C, alpha * 0.92));
                g.line(mark.add(0, 0.20, 0), mark.add(0, -0.18, 0), 0.16, HeroVfxPrimitives.tint(0xE63848, alpha * 0.95));
                g.line(mark.subtract(side.scale(0.18)).add(0, 0.22, 0), mark.add(side.scale(0.18)).add(0, 0.22, 0),
                        0.052, HeroVfxPrimitives.tint(0xFFCC58, alpha * 0.96));
                HeroVfxPrimitives.crystal(g, mark.add(0, 0.04, 0), 0.09, 0.11, 0xFFE8A4, alpha * 0.95, 2);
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
            case "pillager_finale_stride" -> { // 06 Pillager Passive 4th-shot haste: Crimson-gold gunpowder wind rings!
                HeroVfxPrimitives.shockRing(g, base.add(0, 0.08, 0), 0.72, 0.10, 0xFFCC58, 0xE63848, alpha * 0.82, 18);
                yield true;
            }
            default -> false;
        };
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
