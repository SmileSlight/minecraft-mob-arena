package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.LivingHealthBars;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.BasicVisualRange;
import dev.mobarena.fullmod.data.CaveSpiderBite;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.data.HeroHover;
import dev.mobarena.fullmod.data.WitherCastOrigins;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.vfx.presets.WitherSoot;
import dev.mobarena.fullmod.vfx.presets.BlazeOrbit;
import dev.mobarena.fullmod.vfx.presets.RosterPaths;
import dev.mobarena.fullmod.vfx.presets.RosterVfx;
import dev.mobarena.fullmod.client.ClientRegions;
import dev.mobarena.fullmod.client.ClientObjects;
import dev.mobarena.fullmod.client.ClientControl;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.ClientArenaGeometry;
import dev.mobarena.fullmod.client.ClientMotion;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.MobaCamera;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.BowCycle;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/** Client-owned artwork. No displays, colliders, particles or blocks are created in the world. */
public final class SkeletonVisuals {
    private SkeletonVisuals() {}

    private enum Mesh {
        BOOMERANG("boomerang"), ARROW("arrow"), KICK("bone_kick"), DRAW("bone_draw"),
        STAKES("palisade"), CORE("palisade_core"), LINE("edge_12"), AIM_ARROW("arrow_12"),
        RING("fine_circle"), WARD("ward"), STRIDE("stride"), TELEGRAPH("telegraph"), SEGMENT("segment");

        final ItemStack stack;
        Mesh(String name) {
            stack = new ItemStack(Items.PAPER);
            stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("mobarena", "fx/" + name));
        }
    }

    private record Timed(Wire.Fx fx, String kind, long start, long updated, Vec3 origin, Vec3 previous, Vec3 direction,
                         int serial, LockTrail lock) {}

    /** One path per released basic attack, shared by the mesh, its shadow and the trail. */
    static final class LockTrail {
        int target = -1;
        Vec3 position, direction;
        double lastAge, distanceFlown;
        double reach = Double.POSITIVE_INFINITY;
        double rate = 1;

        LockTrail(Vec3 origin, Vec3 direction) {
            position = origin;
            this.direction = direction;
        }

        Vec3 advance(double age, double speed, Vec3 center) {
            // Partial ticks can drop on pause, server time correction or a second render pass.
            // Do not integrate that interval twice or back up toward the shooter.
            if (age <= lastAge) return position;
            double travel = Math.min((age - lastAge) * speed * rate, Math.max(0, reach - distanceFlown));
            Vec3 move = step(center, travel);
            position = position.add(move);
            distanceFlown += move.length();
            lastAge = age;
            return position;
        }

        private Vec3 step(Vec3 center, double distance) {
            if (center == null) return direction.scale(distance);
            var delta = center.subtract(position);
            double left = delta.length();
            if (left < .0001) return Vec3.ZERO;
            direction = delta.scale(1 / left);
            return direction.scale(Math.min(left, distance));
        }
    }
    private enum CastSource { CUE, REGION, LEGACY_ZONE }

    static boolean isPalisade(String hero, String skill, JsonObject area) {
        return "skeleton".equals(hero) && "palisade".equals(skill)
                && "ring".equals(ClientRoster.string(area, "shape", ""))
                && "ground".equals(ClientRoster.string(area, "anchor", ""));
    }

    private record Piece(ItemStackRenderState model, Vec3 at, Quaternionf rotation,
                         float width, float height, float depth, int packedLight, boolean softenNearCamera) {}
    private static boolean renderingOwnCloseEffect;

    public static boolean renderingOwnCloseEffect() { return renderingOwnCloseEffect; }
    private static final RenderStateDataKey<List<Piece>> FRAME = RenderStateDataKey.create();
    private static final RenderStateDataKey<List<GroundSkillGuide.Quad>> GUIDE = RenderStateDataKey.create();
    private static final List<Timed> active = new ArrayList<>();
    private static ClientLevel timeline;
    public static final String RIFT_MARK = "enderman_offended_060";

    public static boolean hasRiftMark(Entity target) {
        return target.level() == Minecraft.getInstance().level && ClientStatusCounts.privateCount(target.getId(), RIFT_MARK) > 0;
    }
    private static final Map<String, ItemStack> ITEM_CACHE = new HashMap<>();
    private static RangeCache range;
    private static GuideCache skillGuide;
    private static long lastRangeQueryTick = Long.MIN_VALUE;
    private record GuideCache(long tick, JsonObject skill, boolean projected, Vec3 pos, Vec3 dir, int chargeTicks,
                              List<GroundSkillGuide.Quad> quads) {}
    private record RangeCache(long tick, double x, double y, double z, double radius,
                              List<GroundSkillGuide.Quad> quads) {}

    public static void init() {
        WorldRenderEvents.END_EXTRACTION.register(SkeletonVisuals::extract);
        WorldRenderEvents.BEFORE_ENTITIES.register(SkeletonVisuals::render);
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
            active.removeIf(t -> t.fx.owner() == entity.getId() && attached(t.kind));
            V6SkillArt.clear(entity.getId());
            WitherSoot.endActor(entity.getId());
            BlazeOrbit.endActor(entity.getId());
            RosterPaths.endActor(entity.getId());
            NativeSkillScenes.end(entity.getId());
        });
    }
    public static void clear() {
        BlazeOrbit.clear();
        RosterPaths.clear();
        V6SkillArt.clear();
        active.clear(); range = null; skillGuide = null; lastRangeQueryTick = Long.MIN_VALUE; timeline = Minecraft.getInstance().level;
    }
    public static void clearActor(int actor) {
        BlazeOrbit.endActor(actor);
        RosterPaths.endActor(actor);
        V6SkillArt.clear(actor);
        active.removeIf(t -> t.fx.owner() == actor);
    }
    public static void cue(Wire.Cue cue) {
        var snapshot = ArenaCatalog.clientSnapshot();
        String hero = CueIds.hero(snapshot, cue.hero());
        String skill = CueIds.skill(snapshot, hero, cue.skill());
        String kind;
        double missileReach = 0;
        if (cue.skill() == -1) {
            // Pillager pellets have their own magazine regions. The wither sword has no projectile.
            if (hero.equals("pillager") || hero.equals("wither_skeleton")) return;
            if (RosterVfx.enabled(hero)) {
                if (cue.phase() == Wire.CUE_CAST) {
                    Vec3 at = new Vec3(cue.x(), cue.y(), cue.z());
                    if (cue.duration() > 0 && CombatVisibility.region(Minecraft.getInstance(), at)) {
                        double reach = BasicVisualRange.blocks(cue);
                        if (reach <= 0) reach = ClientRoster.number(ClientRoster.object(ClientRoster.hero(hero), "stats"), "attack_range", 0);
                        if (reach > 0) RosterVfx.swing(hero, cue.actor(), at,
                                new Vec3(cue.dx(), cue.dy(), cue.dz()).normalize(), (float) reach);
                    }
                    return;
                }
                if (cue.phase() == Wire.CUE_PROJECTILE) missileReach = BasicVisualRange.blocks(cue);
            }
            kind = switch (cue.phase()) {
                case Wire.CUE_CAST, Wire.CUE_PROJECTILE -> "basic:" + hero + "|" + cue.serial()
                        + ((cue.flags() & Wire.CUE_EMPOWERED) != 0 ? "|charged" : "");
                case Wire.CUE_FIELD_END -> "basic_end:" + hero + "|" + cue.serial();
                default -> "";
            };
        } else {
            var level = Minecraft.getInstance().level;
            world(level);
            V6SkillArt.cue(cue, hero, skill, level);
            if (cue.phase() == Wire.CUE_CANCEL || cue.phase() == Wire.CUE_CAST)
                active.removeIf(t -> t.fx.owner() == cue.actor() && t.serial == cue.serial() && t.kind.startsWith("skill_windup:"));
            // The cue has already reached the dedicated renderer. Keep the pose, skip V6 item meshes.
            if ("wither_skeleton".equals(hero)) return;
            if (RosterVfx.enabled(hero)) {
                RosterPaths.cue(cue, hero, skill);
                return;
            }
            JsonObject runtimeDefinition = ClientRegions.definition(cue.actor(), cue.serial());
            if (NativeSkillScenes.has(hero, skill, runtimeDefinition == null ? ClientRoster.skill(hero, skill) : runtimeDefinition)) return;
            if (cue.phase() == Wire.CUE_IMPACT) {
                if (!V6SkillArt.hasHero(hero)) return;
                kind = "skill_impact:" + hero;
            } else if (cue.phase() == Wire.CUE_WINDUP) {
                if (V6SkillArt.profile(hero, skill).isEmpty()) return;
                kind = "skill_windup:" + hero;
            } else if (cue.phase() == Wire.CUE_CAST) {
                if ((cue.flags() & Wire.CUE_TERMINAL) != 0) {
                    effect(new Wire.Fx("skill_finish:" + hero + "|" + skill, cue.actor(), cue.x(), cue.y(), cue.z(),
                            cue.dx(), cue.dy(), cue.dz(), Math.min(EngineClock.legacyTicksToEngine(14, level), cue.duration())), cue.serial());
                    return;
                }
                var runtime = ClientRegions.release(cue.actor(), cue.serial());
                JsonObject definition = runtime == null ? ClientRoster.skill(hero, skill) : runtime.definition();
                JsonObject area = ClientRoster.object(definition, "area");
                // Persistent casts already travel with their region. A one-tick impact needs a brief release mesh.
                if (ProjectilePresentation.mobile(area) || !area.isEmpty() && !instantRelease(area)) return;
                kind = "skill:" + hero + "|" + skill;
            } else return;
        }
        if (!kind.isEmpty()) effect(new Wire.Fx(kind, cue.actor(), cue.x(), cue.y(), cue.z(), cue.dx(), cue.dy(), cue.dz(), cue.duration()), cue.serial(), missileReach);
    }

    private static void world(ClientLevel level) {
        if (timeline == level) return;
        BlazeOrbit.clear();
        RosterPaths.clear();
        active.clear();
        range = null;
        skillGuide = null;
        lastRangeQueryTick = Long.MIN_VALUE;
        timeline = level;
    }

    private static boolean instantRelease(JsonObject area) {
        return ClientRoster.number(area, "duration", 1) - ClientRoster.number(area, "delay", 0) <= 1;
    }

    public static void effect(Wire.Fx fx) {
        effect(fx, -1);
    }
    public static void basicLock(Wire.BasicLock lock) {
        var level = Minecraft.getInstance().level;
        if (level == null || timeline != level) return;
        for (int i = active.size() - 1; i >= 0; i--) {
            var effect = active.get(i);
            if (effect.serial != lock.serial() || effect.fx.owner() != lock.actor()
                    || !effect.kind.startsWith("basic:")) continue;
            if (effect.lock != null) effect.lock.target = lock.target();
            return;
        }
    }
    public static boolean hasStatus(int actor, String id) {
        var corpse = dev.mobarena.fullmod.client.CorpseCaptureScope.actor(actor);
        if (corpse != null) return id.equals("horse_dismounted_v6") && corpse.mountDismounted();
        var level = Minecraft.getInstance().level;
        if (level == null || level != timeline) return false;
        String kind = "status:" + id;
        long tick = MatchClient.gameTime(level.getGameTime());
        return active.stream().anyMatch(t -> t.fx.owner() == actor && t.kind.equals(kind) && tick - t.updated < t.fx.duration());
    }

    /** Use the same flight sample as the thrown model, including the confirmed target correction. */
    static void basicShadows(GpuSkillFx.Geometry geometry, ClientLevel level, float partial) {
        if (timeline != level) return;
        long tick = MatchClient.gameTime(level.getGameTime());
        for (Timed effect : active) {
            if (geometry.quads.size() >= geometry.limit) return;
            if (!effect.kind.startsWith("basic:") || tick-effect.updated >= effect.fx.duration()) continue;
            var basic = ClientRoster.parseBasic(effect.kind);
            // Roster trails are submitted alongside the missile mesh, independent of this legacy pass's budget.
            if (effect.lock == null || RosterVfx.enabled(basic.hero())) continue;
            JsonObject style = PageCombatFeedback.basicStyle(basic.hero());
            boolean enhanced = dev.mobarena.fullmod.client.HeroSkins.enhanced(effect.fx.owner());
            boolean dragon = basic.hero().equals("ender_dragon");
            boolean guardianBeam = basic.hero().equals("guardian");
            boolean reworked = SixHeroVisuals.hero(basic.hero());
            if ((!enhanced && style.isEmpty() && !dragon && !guardianBeam && !reworked)
                    || !CombatVisibility.region(Minecraft.getInstance(), effect.origin)) continue;
            JsonObject weapon = ClientRoster.object(ClientRoster.hero(basic.hero()), "weapon");
            double age = EngineClock.engineTicksToLegacy(tick - effect.start + partial, level);
            Vec3 at = basicPosition(effect,level,partial,age,ClientRoster.number(weapon,"projectileSpeed",3));
            if (guardianBeam) {
                // Guardian basic attack: razor-thin luminous cyan-white & gold eye laser beam (NO flying prismarine shard!)
                Entity caster = level.getEntity(effect.fx.owner());
                Vec3 eye = caster != null
                        ? SocketOrigins.resolve(caster, "visual:v23_guardian_laser", partial,
                                caster.getEyePosition(partial).add(0, -0.18, 0))
                        : effect.origin;
                Vec3 tip = at;
                if (effect.lock.target >= 0) {
                    Entity tgt = level.getEntity(effect.lock.target);
                    if (tgt != null && tgt.isAlive() && !tgt.isInvisible()) {
                        Vec3 tgtCenter = tgt.getBoundingBox().getCenter()
                                .add(tgt.getPosition(partial).subtract(tgt.position()));
                        tip = eye.lerp(tgtCenter, Math.min(1.0, 0.45 + age * 0.45));
                    }
                }
                double durLegacy = Math.max(1.5, EngineClock.engineTicksToLegacy(effect.fx.duration(), level));
                double a = Math.clamp(1.0 - Math.max(0.0, (age - 0.5) / durLegacy) * 0.72, 0.2, 1.0);
                if (CombatVisibility.region(Minecraft.getInstance(), tip)) {
                    geometry.line(eye, tip, 0.088, HeroVfxPrimitives.tint(0x28ECE2, a * 0.72));
                    geometry.line(eye, tip, 0.030, HeroVfxPrimitives.tint(0xF6FFFF, a));
                    HeroVfxPrimitives.crystal(geometry, eye, 0.09, 0.09, 0xFFF4B8, a * 0.92, 2);
                    HeroVfxPrimitives.crystal(geometry, tip, 0.11, 0.11, 0xB8FFF8, a * 0.94, 2);
                }
                continue;
            }
            if (dragon && CombatVisibility.region(Minecraft.getInstance(), at))
                Page1HeroVisuals.dragonBasic(geometry, at, effect.lock.direction, age);
            if (basic.hero().equals("bee") && CombatVisibility.region(Minecraft.getInstance(), at)) {
                BeeStingVisuals.flight(geometry, at, effect.lock.direction, age);
            }
            if (reworked) {
                if (!CombatVisibility.region(Minecraft.getInstance(), at)) continue;
                long key = ((long)effect.fx.owner() << 32 ^ (effect.serial & 0xffffffffL)) ^ Long.MIN_VALUE;
                SkinEffects.source(GpuSkillFx.visibleActor(effect.fx.owner()));
                SixHeroVisuals.basic(geometry, basic.hero(), key, at, effect.lock.direction, age);
                SkinEffects.clear();
            } else if (ExpansionScenes.handles(basic.hero()) && CombatVisibility.region(Minecraft.getInstance(), at)) {
                // Sample the same corrected trajectory as the item model. No streak ahead of the missile.
                long key = ((long)effect.fx.owner() << 32 ^ (effect.serial & 0xffffffffL)) ^ Long.MIN_VALUE;
                int core = PageSkillMaterials.roleColor(style, "attack", 0xD2DFE0);
                int edge = PageSkillMaterials.roleColor(style, "control", core);
                boolean arrow = ClientRoster.weaponFamily(basic.hero(), basic.charged()).equals("bow");
                SkinEffects.source(GpuSkillFx.visibleActor(effect.fx.owner()));
                HeroVfxPrimitives.recordSmoothTrail(key, at, arrow ? .04 : .067, core, edge, .44, .25);
                SkinEffects.clear();
            }
            if (enhanced) {
                SkinEffects.source(GpuSkillFx.visibleActor(effect.fx.owner()));
                Vec3 heading = effect.lock.direction;
                SkinEffects.wake(geometry, at, heading, age, GpuSkillFx.palette(basic.hero()), 1);
                SkinEffects.clear();
            }
            if (!reworked && !style.isEmpty()) PageSkillDecals.draw(geometry,style,weapon,"projectile",at,effect.direction,
                    level.getEntity(effect.fx.owner()),-1,age,0,null,partial);
        }
    }

    private static Vec3 basicPosition(Timed effect, ClientLevel level, float partial, double age, double speed) {
        LockTrail path = effect.lock;
        Vec3 center = null;
        if (path.target >= 0) {
            Entity entity = level.getEntity(path.target);
            if (entity == null || !entity.isAlive() || entity.isInvisible()) path.target = -1;
            else {
                center = entity.getBoundingBox().getCenter().add(entity.getPosition(partial).subtract(entity.position()));
                if (Double.isFinite(path.reach) && ClientArenaGeometry.actor(level.getEntity(effect.fx.owner())) != null)
                    center = new Vec3(center.x, path.position.y, center.z);
            }
        }
        return path.advance(age, speed, center);
    }
    /** Remaining ticks from the actual tracked status lease, including late tracking refreshes. */
    public static int statusRemainingTicks(int actor,String id) {
        var level = Minecraft.getInstance().level;
        if (level==null || level!=timeline) return 0;
        long tick = MatchClient.gameTime(level.getGameTime());
        return active.stream().filter(t -> t.fx.owner()==actor && t.kind.equals("status:"+id))
                .mapToInt(t -> (int)Math.clamp(t.fx.duration()-(tick-t.updated),0,Integer.MAX_VALUE)).max().orElse(0);
    }
    private static void updateBasicRate(Wire.Fx correction, ClientLevel level) {
        if (!(correction.dx() > 0) || !Float.isFinite(correction.dx()) || correction.duration() <= 0) return;
        int serial;
        try {
            serial = Integer.parseInt(correction.kind().substring(BasicVisualRange.RATE_CHANGE.length()));
        } catch (NumberFormatException ignored) { return; }
        long tick = MatchClient.gameTime(level.getGameTime());
        for (int i = active.size() - 1; i >= 0; i--) {
            Timed shot = active.get(i);
            if (shot.serial != serial || shot.fx.owner() != correction.owner() || shot.lock == null) continue;
            LockTrail path = shot.lock;
            if (!Double.isFinite(path.reach)) return;
            double travel = path.reach - correction.dy();
            if (travel >= path.distanceFlown && travel <= path.reach) {
                path.position = new Vec3(correction.x(), correction.y(), correction.z());
                path.distanceFlown = travel;
            }
            path.rate = correction.dx();
            path.lastAge = Math.max(path.lastAge, EngineClock.engineTicksToLegacy(tick - shot.start, level));
            var fx = shot.fx;
            var adjusted = new Wire.Fx(fx.kind(), fx.owner(), fx.x(), fx.y(), fx.z(),
                    fx.dx(), fx.dy(), fx.dz(), Math.min(12000, correction.duration()));
            active.set(i, new Timed(adjusted, shot.kind, shot.start, tick, shot.origin, shot.previous,
                    shot.direction, shot.serial, path));
            return;
        }
    }

    private static void effect(Wire.Fx fx, int cueSerial) {
        effect(fx, cueSerial, 0);
    }
    private static void effect(Wire.Fx fx, int cueSerial, double missileReach) {
        var level = Minecraft.getInstance().level;
        world(level);
        if (level == null) return;
        if (fx.kind().startsWith(BasicVisualRange.RATE_CHANGE)) {
            updateBasicRate(fx, level);
            return;
        }
        GpuSkillFx.sameWorld();
        if (WitherSoot.fx(fx) || BlazeOrbit.fx(fx)) return;
        if (fx.kind().equals("visual:v23_wither_swing") || fx.kind().equals("visual:v23_wither_riposte")
                || fx.kind().equals("visual:v23_wither_riposte_hit")) {
            // The wire notification is already a single release, not a lease to replay every frame.
            dev.mobarena.fullmod.client.PlayerActions.fx(fx);
            Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
            if (fx.duration() > 0 && CombatVisibility.region(Minecraft.getInstance(), at))
                dev.mobarena.fullmod.vfx.presets.WitherSkeletonVfx.release(fx.kind(), fx.owner(), at,
                        new Vec3(fx.dx(), fx.dy(), fx.dz()));
            return;
        }
        NativeSkillScenes.fx(fx);
        dev.mobarena.fullmod.client.PlayerActions.fx(fx);
        String kind = fx.kind();
        // Damage ticks also send hit:<hero>. Never stamp a rotating weapon on top of the effect.
        if (kind.equals("hit:wither_skeleton") || kind.equals("crit:wither_skeleton")) return;
        if ((kind.startsWith("hit:") || kind.startsWith("crit:"))
                && RosterVfx.enabled(kind.substring(kind.indexOf(':') + 1))) return;
        if (SignatureVisuals.handles(kind) || RosterVfx.route(kind)!=null) return;
        // Shield leases live only in NativeSkillScenes. Never queue a second item-model shell.
        if (kind.equals("bee_sting_ward") || kind.startsWith("shield:") || kind.startsWith("shield_end:")
                || kind.startsWith("shield_style:") || kind.startsWith("shield_style_end:")) return;
        if (kind.startsWith("zone_end:")) {
            String serial = kind.substring("zone_end:".length());
            active.removeIf(t -> t.kind.startsWith("zone:" + serial + ":"));
            return;
        }
        if (kind.startsWith("object_end:")) {
            String serial = kind.substring("object_end:".length());
            active.removeIf(t -> t.kind.startsWith("object:") && t.kind.endsWith(":" + serial));
            return;
        }
        if (kind.startsWith("status_end:")) {
            String id = kind.substring("status_end:".length());
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("status:" + id));
            return;
        }
        if (kind.startsWith("summon_end:")) {
            String start = kind.replace("_end:", ":");
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals(start));
            return;
        }
        if (kind.equals("clear")) {
            clearActor(fx.owner());
            return;
        }
        boolean positioned = kind.startsWith("zone:") || kind.startsWith("object:")
                || attached(kind) && !kind.startsWith("skill_windup:");
        Timed previous = positioned ? active.stream().filter(t -> t.fx.owner() == fx.owner() && t.kind.equals(kind)).findFirst().orElse(null) : null;
        if (positioned) active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals(kind));
        if (kind.startsWith("basic_end:")) {
            var ended = ClientRoster.parseBasic(kind);
            active.removeIf(t -> {
                if (t.fx.owner() != fx.owner() || !t.kind.startsWith("basic:")) return false;
                var attack = ClientRoster.parseBasic(t.kind);
                return attack.hero().equals(ended.hero()) && attack.serial().equals(ended.serial());
            });
            return;
        }
        if (kind.startsWith("q_")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.startsWith("q_"));
            if (kind.equals("q_end")) return;
        } else if (kind.equals("basic_end")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("basic"));
            return;
        } else if (kind.equals("shield_end")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("ward"));
            return;
        } else if (kind.equals("r")) {
            active.removeIf(t -> t.fx.owner() == fx.owner() && t.kind.equals("r_warn"));
        }
        if (fx.duration() <= 0) return;
        Vec3 origin = new Vec3(fx.x(),fx.y(),fx.z());
        Vec3 dir = new Vec3(fx.dx(),fx.dy(),fx.dz());
        long tick = MatchClient.gameTime(level.getGameTime());
        if (active.size() >= 1024) active.removeFirst();
        // A dragon changing stance must not despawn a fireball already in flight.
        boolean ranged = missileReach > 0 || kind.startsWith("basic:") && ClientRoster.ranged(ClientRoster.parseBasic(kind).hero(), fx.owner());
        LockTrail path = ranged ? new LockTrail(origin, dir.normalize()) : null;
        if (missileReach > 0) path.reach = missileReach;
        active.add(new Timed(fx,kind,previous == null ? tick : previous.start,tick,origin,
                previous == null ? origin : previous.origin,dir,cueSerial,path));
        if (kind.equals("w") || kind.equals("e"))
            active.add(new Timed(fx,"ward",tick,tick,origin,origin,dir,cueSerial,null));
    }

    private static void extract(WorldExtractionContext context) {
        ClientLevel level = context.world();
        world(level);
        float partial = MatchClient.paused() ? 0 : context.tickCounter().getGameTimeDeltaPartialTick(false);
        long tick = MatchClient.gameTime(level.getGameTime());
        var frame = new Frame(level, partial, context.camera().position());
        BlazeOrbit.frame(level, partial);
        RosterPaths.frame(level, partial);
        V6SkillArt.tick(level, tick);
        active.removeIf(t -> tick - t.updated >= t.fx.duration());
        var client = Minecraft.getInstance();
        if (client.player != null) {
            // Private marks never arrive through the shared status FX stream. Render only live, visible authorizations.
            String mark = switch (SkeletonClient.hero()) {
                case "enderman" -> RIFT_MARK;
                case "pillager" -> "pillager_omen";
                default -> "";
            };
            if (!mark.isEmpty() && !client.options.hideGui && !SkeletonClient.ctrl()) for (int id : ClientStatusCounts.privateEntities()) {
                if (ClientStatusCounts.privateCount(id, mark) <= 0) continue;
                // Unified square overhead HUD medallions (matching Piglin's mark) are rendered by NativeSkillScenes when GPU renderer is active!
                if (SkillGpuRenderer.available()) continue;
                if (!(level.getEntity(id) instanceof LivingEntity target) || target.position().distanceToSqr(frame.eye) > 64 * 64) continue;
                String model = RIFT_MARK.equals(mark) ? "fx/status/" + mark : "status_icon/" + mark;
                float size = RIFT_MARK.equals(mark) ? .64f : .46f;
                var rotation = new Quaternionf(context.camera().rotation());
                frame.piece(model, LivingHealthBars.markPosition(client, target, partial, rotation),
                        rotation, size, size, size);
            }
            var summoner = dev.mobarena.fullmod.client.SummonerHud.preview();
            if (summoner.isEmpty()) {
                frame.basicRange(client.player);
                frame.preview(client.player, SkeletonClient.previewSlot());
            } else {
                var guide = new GroundSkillGuide(level, client.player, true, false);
                Vec3 center = ClientArenaGeometry.groundAnchor(client.player, client.player.getPosition(partial));
                double radius = dev.mobarena.fullmod.match.SummonerBook.range(summoner);
                if (summoner.equals("heal")) guide.allyRange(center, radius);
                else guide.castRange(center, radius);
                frame.guides.addAll(guide.geometry());
            }
        }
        double frameTick = tick + partial;
        for (var area : ClientRegions.sample(frameTick)) if (area.center().distanceToSqr(frame.eye) < 100 * 100) frame.semanticRegion(area);
        for (var object : ClientObjects.sample(frameTick)) if (object.center().distanceToSqr(frame.eye) < 100 * 100) frame.semanticObject(object);
        for (Timed t : active) {
            Entity subject = attached(t.kind) ? level.getEntity(t.fx.owner()) : null;
            Vec3 visibleAt=subject==null?t.origin:subject.position();
            if (visibleAt.distanceToSqr(frame.eye) < 100 * 100) frame.effect(t, (float) EngineClock.engineTicksToLegacy((tick - t.start) + partial, level));
        }
        context.worldState().setData(FRAME, frame.pieces);
        context.worldState().setData(GUIDE, frame.guides);
    }

    private static boolean attached(String kind) {
        return kind.startsWith("status:") || kind.startsWith("summon:") || kind.startsWith("skill_windup:");
    }

    private static void render(WorldRenderContext context) {
        List<Piece> pieces = context.worldState().getData(FRAME);
        if (pieces == null) return;
        Vec3 eye = context.worldState().cameraRenderState.pos;
        PoseStack poses = context.matrices();
        var guides = context.worldState().getData(GUIDE);
        if (guides != null && !guides.isEmpty()) {
            context.commandQueue().submitCustomGeometry(poses, RenderTypes.debugQuads(), (pose, buffer) -> {
                for (GroundSkillGuide.Quad quad : guides) {
                    guideVertex(pose, buffer, quad.a(), eye, quad.startColor());
                    guideVertex(pose, buffer, quad.b(), eye, quad.startColor());
                    guideVertex(pose, buffer, quad.c(), eye, quad.endColor());
                    guideVertex(pose, buffer, quad.d(), eye, quad.endColor());
                }
            });
        }
        for (Piece piece : pieces) {
            poses.pushPose();
            poses.translate(piece.at.x - eye.x, piece.at.y - eye.y, piece.at.z - eye.z);
            poses.mulPose(piece.rotation);
            poses.scale(piece.width, piece.height, piece.depth);
            renderingOwnCloseEffect = piece.softenNearCamera;
            try {
                piece.model.submit(poses, context.commandQueue(), piece.packedLight, OverlayTexture.NO_OVERLAY, 0);
            } finally {
                renderingOwnCloseEffect = false;
                poses.popPose();
            }
        }
    }

    private static void guideVertex(PoseStack.Pose pose, com.mojang.blaze3d.vertex.VertexConsumer buffer,
                                    Vec3 point, Vec3 eye, int color) {
        buffer.addVertex(pose, (float) (point.x - eye.x), (float) (point.y - eye.y), (float) (point.z - eye.z)).setColor(color);
    }

    /** Local cast-time information only. A target hit or a later pulse is still possible while aiming. */
    record PreviewState(double healthFraction, ToIntFunction<String> stacks, Predicate<String> inOwnField, int heldTicks) {
        PreviewState(double healthFraction, ToIntFunction<String> stacks, Predicate<String> inOwnField) {
            this(healthFraction, stacks, inOwnField, 0);
        }
        private boolean available(JsonObject condition) {
            if ("target".equals(ClientRoster.string(condition, "subject", "self"))) return true;
            String key = ClientRoster.string(condition, "key", "");
            double value = ClientRoster.number(condition, "value", 1);
            return switch (ClientRoster.string(condition, "type", "")) {
                case "all" -> condition.getAsJsonArray("children").asList().stream().allMatch(c -> available(c.getAsJsonObject()));
                case "any" -> condition.getAsJsonArray("children").asList().stream().anyMatch(c -> available(c.getAsJsonObject()));
                case "buff", "consumed_buff" -> stacks.applyAsInt(key) >= value;
                case "own_area" -> inOwnField.test(key);
                case "health_below" -> healthFraction < value;
                case "cast_time_at_least" -> heldTicks >= value;
                default -> true;
            };
        }

        private static double supportRadius(JsonObject effect) {
            return switch (ClientRoster.string(effect, "type", "")) {
                case "caravan_mount", "bodyguard_bond", "undying_pact", "breeze_wind_wall",
                        "shulker_teleport_box", "bee_ripening_hive", "bee_pollen_shield",
                        "villager_golden_apple", "horse_phantom_saddle",
                        "golem_hero_drop", "elder_bullet_time", "witch_cauldron_brew" ->
                        ClientRoster.number(effect, "radius", 0);
                default -> ClientRoster.number(effect, "allyRadius", 0);
            };
        }

        void allyRange(GroundSkillGuide guide, JsonObject effect, Vec3 caster, Vec3 center, double radius) {
            double allies = supportRadius(effect);
            boolean separate = !effect.has("allyRadius") || allies > radius;
            if (allies > 0 && separate && available(ClientRoster.object(effect, "condition")))
                guide.allyRange(ClientRoster.flag(effect, "useCenter") ? center : caster, allies);
        }

        static void advancingBox(GroundSkillGuide guide, JsonObject area, Vec3 start, Vec3 direction) {
            double width = ClientRoster.number(area, "width", 0) * .5;
            Vec3 side = new Vec3(-direction.z, 0, direction.x).scale(width);
            Vec3 end = start.add(direction.scale(SkillShapeGeometry.advancePulseReach(area)));
            guide.rectWaveLane(start, end, width, direction);
            int delay = (int) ClientRoster.number(area, "delay", 0);
            int step = Math.max(1, (int) ClientRoster.number(area, "every", 1));
            int last = SkillShapeGeometry.lastFieldPulse(area);
            double length = ClientRoster.number(area, "length", 0);
            for (int tick = delay; tick < last; tick += step) {
                Vec3 front = SkillShapeGeometry.advanceCenter(area, start, direction, tick).add(direction.scale(length));
                if (front.distanceToSqr(end) < .0001) break;
                guide.line(front.add(side), front.subtract(side), false);
            }
        }

        static void punch(GroundSkillGuide guide, JsonObject effect, Vec3 origin, Vec3 direction) {
            double width = SkillAimProfile.punchWidth(effect);
            Vec3 start = origin;
            Vec3 end = origin.add(direction.scale(SkillAimProfile.punchReach(effect)));
            guide.channel(start, end, width * .5, direction, false, ClientRoster.number(effect,"startSweepRadius",0));
            // The inner strip deals true damage; outer contacts use physical damage.
            Vec3 edge = new Vec3(-direction.z, 0, direction.x).scale(width * .24);
            guide.line(start.add(edge), end.add(edge), false);
            guide.line(start.subtract(edge), end.subtract(edge), false);
            guide.line(origin, end, true);
        }

        void linkedAllyField(GroundSkillGuide guide, JsonObject skill, JsonObject linked, Vec3 center) {
            if (stacks.applyAsInt("break_passive") > 0 || !linked.has("effects")) return;
            for (var row : linked.getAsJsonArray("effects")) {
                if (!"ally".equals(ClientRoster.string(row.getAsJsonObject(), "target", ""))) continue;
                var field = SkillShapeGeometry.resolveArea(linked, ClientRoster.number(skill, "linkedAreaScale", 1));
                if ("sphere".equals(ClientRoster.string(field, "shape", "sphere")))
                    guide.allyRange(center, ClientRoster.number(field, "radius", 0));
                return;
            }
        }

        void pointRanges(GroundSkillGuide guide, JsonObject skill, Vec3 caster, double reach) {
            boolean allySkill = false;
            if (skill.has("effects")) for (var row : skill.getAsJsonArray("effects")) {
                var effect = row.getAsJsonObject();
                if (supportRadius(effect) <= 0) continue;
                allySkill = true;
                allyRange(guide, effect, caster, caster, 0);
            }
            if (reach > 0) guide.castRange(caster, reach);
            else if (!allySkill) guide.circle(caster, .72);
        }

        // Several effects can share one distance split. Draw it once, including nested positive branches.
        double boundary(JsonObject skill) {
            if (skill.has("effects")) for (var row : skill.getAsJsonArray("effects")) {
                if (!row.getAsJsonObject().has("condition")) continue;
                var condition = row.getAsJsonObject().getAsJsonObject("condition");
                double distance = distance(condition);
                if (distance > 0 && available(condition)) return distance;
            }
            return 0;
        }

        private static double distance(JsonObject condition) {
            String type = ClientRoster.string(condition, "type", "");
            if (type.equals("distance_at_least") || type.equals("distance_at_most"))
                return ClientRoster.number(condition, "value", 0);
            if (type.equals("all") || type.equals("any")) for (var child : condition.getAsJsonArray("children")) {
                double distance = distance(child.getAsJsonObject());
                if (distance > 0) return distance;
            }
            return 0;
        }

        void divide(GroundSkillGuide guide, JsonObject skill, JsonObject area, Vec3 origin, Vec3 look) {
            double distance = boundary(skill);
            if (distance <= 0) return;
            double radius = ClientRoster.number(area, "radius", 0);
            String shape = ClientRoster.string(area, "shape", "sphere");
            if (shape.equals("sphere") || shape.equals("ring")) {
                if (distance > ClientRoster.number(area, "innerRadius", 0) && distance < radius)
                    guide.castRange(origin, distance);
                return;
            }
            if (distance >= ClientRoster.number(area, "length", 0)) return;
            Vec3 direction = SkillShapeGeometry.footprintHeading(area, look);
            double heading = Math.atan2(direction.x, direction.z);
            if (shape.equals("cone")) {
                arc(guide, origin, distance, heading, Math.toRadians(ClientRoster.number(area, "angle", 70) / 2));
            } else if (shape.equals("line")) {
                arc(guide, origin, distance, heading, Math.asin(Math.min(1, radius / distance)));
            } else if (shape.equals("cross")) {
                double half = Math.min(Math.PI / 4, Math.asin(Math.min(1, radius / distance)));
                for (int i = 0; i < 4; i++) arc(guide, origin, distance, heading + i * Math.PI / 2, half);
            }
        }

        private static void arc(GroundSkillGuide guide, Vec3 origin, double radius, double heading, double half) {
            int steps = Math.clamp((int)Math.ceil(2 * radius * half / .45), 2, 16);
            Vec3 last = null;
            for (int i = 0; i <= steps; i++) {
                double angle = heading - half + 2 * half * i / steps;
                Vec3 point = origin.add(Math.sin(angle) * radius, 0, Math.cos(angle) * radius);
                if (last != null) guide.line(last, point, false);
                last = point;
            }
        }

        static Vec3 pullEnd(JsonObject effect, Vec3 caster, Vec3 target) {
            double distance = target.subtract(caster).horizontalDistance();
            if (distance < .0001) return target;
            double front = ClientRoster.number(effect, "toCasterFront", 1.2);
            if (!effect.has("maxPullDistance")) return caster.lerp(target, front / distance);
            double pull = Math.min(distance - front, Math.max(.5, ClientRoster.number(effect, "maxPullDistance", 4)));
            return pull < .15 ? target : target.lerp(caster, pull / distance);
        }
    }

    private static final class Frame {
        final ClientLevel level;
        final float partial;
        final Vec3 eye;
        final int firstPersonActor;
        int effectOwner = -1;
        final List<Piece> pieces = new ArrayList<>();
        final List<GroundSkillGuide.Quad> guides = new ArrayList<>();
        final EnumMap<Mesh,ItemStackRenderState> models = new EnumMap<>(Mesh.class);
        final Map<String,ItemStackRenderState> catalogModels = new HashMap<>();
        GroundSkillGuide projection;
        String previewHero = "";
        String previewSkillId = "";
        Frame(ClientLevel level, float partial, Vec3 eye) {
            this.level = level;
            this.partial = partial;
            this.eye = eye;
            Minecraft mc = Minecraft.getInstance();
            firstPersonActor = mc.player != null && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson()
                    ? mc.player.getId() : -1;
        }
        private boolean closeToCamera(Vec3 at, float x, float y, float z) {
            if (firstPersonActor < 0 || firstPersonActor != effectOwner) return false;
            // Vanilla item elements fit in [-16, 32] model units. Only inspect individual
            // faces when the posed item could intersect the first-person clearance sphere.
            double reach = 1.5 + 3 * Math.max(x, Math.max(y, z));
            return at.distanceToSqr(eye) < reach * reach;
        }
        void piece(Mesh mesh, Vec3 at, Quaternionf rotation, float x, float y, float z) {
            piece(mesh, at, rotation, x, y, z, LightTexture.FULL_BRIGHT);
        }
        void piece(Mesh mesh, Vec3 at, Quaternionf rotation, float x, float y, float z, int packedLight) {
            var model = models.computeIfAbsent(mesh, key -> {
                var state = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, key.stack,
                        ItemDisplayContext.NONE, level, null, 0);
                return state;
            });
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z, packedLight, closeToCamera(at,x,y,z)));
        }
        void piece(String selector, Vec3 at, Quaternionf rotation, float x, float y, float z) {
            if (selector != null && selector.startsWith("skill_icon/")) {
                // Never stretch a 2D skill icon onto an oversized or elongated quad.
                float s = Math.clamp(Math.min(x, z), 0.15f, 1.85f);
                x = s; y = Math.min(y, s); z = s;
            }
            var model = catalogModels.computeIfAbsent(selector, key -> {
                ItemStack stack = ITEM_CACHE.computeIfAbsent(key, item -> {
                    ItemStack value = new ItemStack(Items.PAPER);
                    value.set(DataComponents.ITEM_MODEL, item.contains(":")?Identifier.parse(item):Identifier.fromNamespaceAndPath("mobarena", item));
                    return value;
                });
                var state = new ItemStackRenderState();
                Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.NONE, level, null, 0);
                return state;
            });
            if (pieces.size()<2048) pieces.add(new Piece(model, at, rotation, x, y, z, LightTexture.FULL_BRIGHT, closeToCamera(at,x,y,z)));
        }
        void ring(Mesh mesh, Vec3 center, float radius) {
            piece(mesh, center, new Quaternionf(), radius*2, .4f, radius*2);
        }
        void line(Vec3 a, Vec3 b, boolean head) {
            if (projection != null) {
                projection.line(a, b, head);
                return;
            }
            var d = b.subtract(a);
            if (d.lengthSqr() < .000001) return;
            if (head) piece(Mesh.AIM_ARROW, a.add(b).scale(.5), facing(d), .075f,.032f,(float)d.length()/12);
            else piece(Mesh.SEGMENT, a.add(b).scale(.5), facing(d), .64f,1,(float)d.length());
        }
        private Quaternionf facing(Vec3 d) {
            if(d.lengthSqr()<.000001) return new Quaternionf();
            Vec3 n = d.normalize();
            return new Quaternionf().rotationTo(0,0,1,(float)n.x,(float)n.y,(float)n.z);
        }
        private HitResult clip(Player player, Vec3 from, Vec3 to) {
            return level.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        }
        void basicRange(Player player) {
            var client = Minecraft.getInstance();
            if (!SkeletonClient.active() || !player.isAlive() || player.isSpectator() || client.screen != null
                    || client.getOverlay() != null || !client.isWindowActive() || player.getInventory().getSelectedSlot() != 0
                    || !ClientRoster.basic(SkeletonClient.model(player.getMainHandItem())) || SkeletonClient.previewSlot() != 0
                    || !SkeletonClient.attackRangeVisible()) {
                range = null;
                return;
            }
            long now = MatchClient.gameTime(level.getGameTime());
            int clockScale = EngineClock.scale(level);
            long minStep = 2L * clockScale;
            var actor = ClientArenaGeometry.actor(player);
            double radius = Math.clamp(SkeletonClient.attackRange(), .1f, 64) + (actor == null ? 0 : actor.hitRadius());
            Vec3 pPos = player.getPosition(partial);
            // Attack range is a 360° circle around (x, y, z) — completely independent of camera yaw/pitch!
            // While standing still and rapidly spinning the first-person camera, reuse cached quads for ~800ms with ZERO raycasts!
            boolean stationaryReuse = range != null
                    && Math.abs(radius - range.radius) < 0.002
                    && (pPos.x - range.x) * (pPos.x - range.x)
                       + (pPos.y - range.y) * (pPos.y - range.y)
                       + (pPos.z - range.z) * (pPos.z - range.z) < 0.0009
                    && now - range.tick < 16L * clockScale;
            if (!stationaryReuse && (range == null || now - range.tick >= minStep)) {
                if (lastRangeQueryTick != Long.MIN_VALUE && now - lastRangeQueryTick < minStep) {
                    if (range != null) guides.addAll(range.quads);
                    return;
                }
                lastRangeQueryTick = now;
                var guide = new GroundSkillGuide(level, player, true, true);
                guide.sightFrom(player.getEyePosition(partial));
                guide.attackRange(ClientArenaGeometry.groundAnchor(player, pPos), radius);
                range = new RangeCache(now, pPos.x, pPos.y, pPos.z, radius, guide.geometry());
            }
            if (range != null) guides.addAll(range.quads);
        }
        private Vec3 aim(Player player, double distance, boolean floor) {
            Vec3 from = player.getEyePosition(), look = MobaCamera.active()
                    ? SkeletonClient.previewDirection() : player.getLookAngle();
            if (floor && MobaCamera.active()) {
                Vec3 ground = MobaCamera.cursorGround();
                if (ground == null) return null;
                look = ground.add(0, -.012, 0).subtract(from).normalize();
            }
            var hit = clip(player, from, from.add(look.scale(distance)));
            Vec3 end = hit.getLocation();
            if (!floor) return end;
            if (hit.getType() != HitResult.Type.MISS) end = end.subtract(look.scale(.02));
            var surface = level.clip(new ClipContext(end.add(0,.05,0), end.add(0,-8,0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            return surface.getType() != HitResult.Type.MISS && surface.getDirection() == Direction.UP
                    ? surface.getLocation().add(0,.015,0) : null;
        }
        private Entity aimedEnemy(Player player, double distance, boolean crossLayers) {
            Entity target;
            var cursor=MobaCamera.active() && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(Wire.TargetCast.TYPE)
                    ? MobaCamera.hostileSkillTarget() : null;
            if(cursor!=null && cursor.valid() && cursor.entity()>=0) {
                target=level.getEntity(cursor.entity());
                if(!(target instanceof LivingEntity living) || !CombatVisibility.entity(Minecraft.getInstance(),living)
                        || ClientArenaGeometry.centerDistanceSquared(player,target)>distance*distance
                        || !crossLayers && ClientArenaGeometry.actor(player)!=null
                        && !ClientArenaGeometry.sameLayer(ClientArenaGeometry.actor(player),ClientArenaGeometry.actor(target))
                        || clip(player,player.getEyePosition(),ClientArenaGeometry.aimPoint(target)).getType()!=HitResult.Type.MISS)return null;
            } else if (ClientArenaGeometry.actor(player) != null) {
                Vec3 from = player.position();
                Vec3 look = MobaCamera.active() ? SkeletonClient.previewDirection() : player.getLookAngle();
                Vec3 direction = look.multiply(1, 0, 1).normalize();
                if (direction.lengthSqr() < .000001) return null;
                target = ClientArenaGeometry.pickThroughAim(Minecraft.getInstance(), from, from.add(direction.scale(distance)), distance, crossLayers);
            } else {
                Vec3 from = player.getEyePosition(), end = aim(player, distance, false);
                var hit = ProjectileUtil.getEntityHitResult(level, player, from, end, new AABB(from, end).inflate(.35),
                        e -> e instanceof LivingEntity living && ClientArenaGeometry.hostileAimCandidate(player, living), .15f);
                target = hit == null ? null : hit.getEntity();
            }
            return target instanceof LivingEntity living && ClientArenaGeometry.hostileAimCandidate(player, living) ? living : null;
        }
        private Vec3 horizontal(Vec3 direction) {
            Vec3 flat = new Vec3(direction.x,0,direction.z);
            return flat.lengthSqr() < .001 ? new Vec3(0,0,1) : flat.normalize();
        }
        private Vec3 offset(Vec3 origin, Vec3 direction, JsonObject point) {
            double x = ClientRoster.number(point,"x",0), y = ClientRoster.number(point,"y",0), z = ClientRoster.number(point,"z",0);
            return origin.add(direction.x*z-direction.z*x,y,direction.z*z+direction.x*x);
        }
        private void circle(Vec3 center, double radius) {
            if (projection != null) {
                projection.circle(center, radius);
                return;
            }
            int count = 40;
            for (int i=0;i<count;i++) {
                double a=Math.PI*2*i/count, b=Math.PI*2*(i+1)/count;
                line(center.add(Math.sin(a)*radius,0,Math.cos(a)*radius),center.add(Math.sin(b)*radius,0,Math.cos(b)*radius),false);
            }
        }
        private void rectangle(Vec3 center, Vec3 forward, double start, double end, double width) {
            if (projection != null) {
                projection.channel(center.add(forward.scale(start)), center.add(forward.scale(end)), width, forward, false);
                return;
            }
            Vec3 side = new Vec3(-forward.z,0,forward.x).scale(width);
            Vec3 a=center.add(forward.scale(start)), b=center.add(forward.scale(end));
            line(a.add(side),b.add(side),false); line(a.subtract(side),b.subtract(side),false);
            line(a.add(side),a.subtract(side),false); line(b.add(side),b.subtract(side),false);
        }
        private void outline(JsonObject area, Vec3 center, Vec3 look) {
            Vec3 direction=SkillShapeGeometry.footprintHeading(area, horizontal(look));
            String shape=ClientRoster.string(area,"shape","sphere");
            double radius=ClientRoster.number(area,"radius",2.5), length=ClientRoster.number(area,"length",5);
            double contact=ClientRoster.number(area,"startSweepRadius",0);
            if (projection == null && contact > 0 && length > 0)
                circle(center.subtract(direction.scale(ClientRoster.number(area,"forwardOffset",0))),contact);
            if (shape.equals("cross")) {
                if (projection != null) {
                    projection.cross(center, direction, length, radius);
                    return;
                }
                rectangle(center,direction,-length,length,radius);
                rectangle(center,new Vec3(-direction.z,0,direction.x),-length,length,radius);
            } else if (shape.equals("ellipse")) {
                double width=ClientRoster.number(area,"width",radius*2);
                if (projection != null && contact > 0 && length > 0 && width > 0)
                    projection.meleeEllipse(center,direction,length,width,ClientRoster.number(area,"forwardOffset",0),contact);
                else if (projection != null) projection.ellipse(center,direction,length,width);
                else {
                    Vec3 side=new Vec3(-direction.z,0,direction.x),previous=null;
                    for(int i=0;i<=36;i++) {
                        double angle=2*Math.PI*i/36;
                        Vec3 point=center.add(direction.scale(Math.cos(angle)*length*.5)).add(side.scale(Math.sin(angle)*width*.5));
                        if(previous!=null)line(previous,point,false);
                        previous=point;
                    }
                }
            } else if (shape.equals("line_fan")) {
                if (length < .001) return;
                double halfWidth=ClientRoster.number(area,"width",radius*2)/2;
                double endSweep=ClientRoster.number(area,"endSweepRadius",0);
                Vec3 end=center.add(direction.scale(length));
                if (projection != null) projection.channel(center,end,halfWidth,direction,false,contact);
                else rectangle(center,direction,0,length,halfWidth);
                JsonObject fan=area.deepCopy();
                fan.addProperty("startSweepRadius",endSweep);
                fan.addProperty("shape","cone");fan.addProperty("length",ClientRoster.number(area,"endLength",4));
                fan.addProperty("angle",ClientRoster.number(area,"endAngle",110));
                outline(fan,end,direction);
            } else if (shape.equals("line") || shape.equals("box")) {
                if (projection != null && "zombie".equals(previewHero) && "carrion".equals(previewSkillId)) {
                    double halfW = ClientRoster.number(area, "width", radius * 2) * 0.5;
                    projection.rectWaveLane(center, center.add(direction.scale(length)), halfW, direction);
                    return;
                }
                double halfWidth=shape.equals("box")?ClientRoster.number(area,"width",radius*2)/2:radius;
                if (projection != null) projection.channel(center,center.add(direction.scale(length)),halfWidth,direction,false,contact);
                else rectangle(center,direction,0,length,halfWidth);
            } else if (shape.equals("cone")) {
                double half=Math.toRadians(ClientRoster.number(area,"angle",70)/2), heading=Math.atan2(direction.x,direction.z);
                if (projection != null) {
                    if ("pillager".equals(previewHero) && "curtain_salvo".equals(previewSkillId)) {
                        projection.artillerySector(center, direction, length, half);
                    } else {
                        projection.cone(center, direction, length, half, contact);
                    }
                    return;
                }
                Vec3 previous=center.add(Math.sin(heading-half)*length,0,Math.cos(heading-half)*length);
                line(center,previous,false);
                for (int i=1;i<=24;i++) {
                    double angle=heading-half+2*half*i/24;
                    Vec3 point=center.add(Math.sin(angle)*length,0,Math.cos(angle)*length);
                    line(previous,point,false); previous=point;
                }
                line(center,previous,false);
            } else {
                if (projection != null && shape.equals("ring")) {
                    projection.disc(center, radius, ClientRoster.number(area,"innerRadius",radius*.5),
                            ClientRoster.number(area,"centerRadius",0));
                    return;
                }
                circle(center,radius);
                if (shape.equals("ring")) {
                    double inner=ClientRoster.number(area,"innerRadius",radius*.5), core=ClientRoster.number(area,"centerRadius",0);
                    if (inner>0) circle(center,inner);
                    if (core>0) circle(center,core);
                }
            }
            String pattern=ClientRoster.string(area,"previewPattern","");
            if(projection!=null && (pattern.equals("radial_web") || pattern.equals("stacked_web")))
                projection.web(center,direction,radius,length,ClientRoster.number(area,"width",radius*2),pattern.equals("stacked_web"));
        }
        private void genericPreview(Player player, int slot, JsonObject skill) {
            JsonObject area = SkillAimProfile.chargedArea(skill, SkeletonClient.previewChargeTicks());
            Vec3 base=player.position(), look=MobaCamera.active()
                    ? SkeletonClient.previewDirection() : player.getLookAngle(), direction=horizontal(look);
            double movement = SkeletonClient.stageMovement(slot, skill);
            if (MobaCamera.active() && look.horizontalDistanceSqr() < 1e-6 && (movement != 0 || TargetCastRules.directionalCursor(skill))) return;
            boolean crossLayers = ClientRoster.flag(area, "crossLayers") || ClientRoster.flag(skill, "crossLayers");
            Vec3 rangeAnchor = ClientArenaGeometry.groundAnchor(player, base).add(0, .045, 0);
            boolean sight = !ClientRoster.string(area, "occlusion", "sight").equals("ignore");
            if (sight) projection.sightFrom(player.getEyePosition());
            if (movement != 0) {
                projection.sightFrom(null);
                movementGuide(rangeAnchor, ClientMotion.previewStageMovement(player, direction, movement));
                return;
            }
            if ("spider_jockey".equals(previewHero) && "shaft".equals(previewSkillId)) {
                projection.sightFrom(null);
                if (dev.mobarena.fullmod.client.MountedRiderMotion.isDismounted("spider_jockey", player.getId())) {
                    // Dismounted Q (散射骨矢): 3-arrow 26° fan volley preview out to 7.8m!
                    Vec3 right = new Vec3(-direction.z, 0, direction.x);
                    for (int k = -1; k <= 1; k++) {
                        double ang = Math.toRadians(k * 13.0);
                        Vec3 ray = direction.scale(Math.cos(ang)).add(right.scale(Math.sin(ang))).normalize();
                        line(rangeAnchor, rangeAnchor.add(ray.scale(7.8)), true);
                    }
                } else {
                    // Mounted Q (蛛丝摆荡): bone-silk grapple tether to wall or cursor ground stake + orbital swing path preview!
                    Vec3 eyePos = player.getEyePosition();
                    var wallHit = clip(player, eyePos, eyePos.add(direction.scale(8.5)));
                    Vec3 cursorGround = MobaCamera.active() ? MobaCamera.cursorGround() : null;
                    Vec3 anchorRaw;
                    if (wallHit.getType() != HitResult.Type.MISS) {
                        anchorRaw = wallHit.getLocation();
                    } else if (cursorGround != null) {
                        Vec3 toCur = cursorGround.subtract(base).multiply(1, 0, 1);
                        double d = Math.clamp(toCur.length(), 2.8, 6.6);
                        Vec3 cDir = toCur.lengthSqr() > 1e-4 ? toCur.normalize() : direction;
                        anchorRaw = base.add(cDir.scale(d));
                    } else {
                        anchorRaw = base.add(direction.scale(5.2));
                    }
                    Vec3 anchorGround = ClientArenaGeometry.groundAnchor(player, anchorRaw).add(0, .045, 0);
                    double swingR = Math.clamp(base.subtract(anchorRaw).horizontalDistance(), 2.6, 6.8);
                    projection.castRange(rangeAnchor, 8.5);
                    line(rangeAnchor, anchorGround, true);
                    projection.circle(anchorGround, 0.48);
                    projection.circle(anchorGround, swingR);
                    double ang0 = Math.atan2(rangeAnchor.z - anchorGround.z, rangeAnchor.x - anchorGround.x);
                    Vec3 arcPrev = rangeAnchor;
                    for (int i = 1; i <= 14; i++) {
                        double a = ang0 + i * (Math.PI * 0.09);
                        Vec3 pt = new Vec3(anchorGround.x + Math.cos(a) * swingR, rangeAnchor.y, anchorGround.z + Math.sin(a) * swingR);
                        projection.line(arcPrev, pt, i == 14);
                        arcPrev = pt;
                    }
                }
                return;
            }
            if ("iron_golem".equals(previewHero) && "watch".equals(previewSkillId)) {
                // Iron Golem R (守护天降): ally-only 22m drop range (never targets enemy dummies!).
                projection.sightFrom(null);
                projection.allyRange(rangeAnchor, 22.0);
                Vec3 cursor = MobaCamera.active() ? ClientArenaGeometry.groundCursor(skill) : aim(player, 22.0, true);
                Vec3 pick = cursor != null ? cursor : rangeAnchor;
                Player bestAlly = null;
                double bestD2 = Double.MAX_VALUE;
                for (Player candidate : level.players()) {
                    if (candidate == player || !candidate.isAlive() || candidate.isSpectator()
                            || !ClientArenaGeometry.allied(player, candidate)) continue;
                    if (ClientArenaGeometry.centerDistanceSquared(player, candidate) > 22.0 * 22.0) continue;
                    double d2 = candidate.position().subtract(pick).horizontalDistanceSqr();
                    if (d2 < bestD2) { bestD2 = d2; bestAlly = candidate; }
                }
                if (bestAlly != null) {
                    Vec3 allyGround = ClientArenaGeometry.groundAnchor(bestAlly, bestAlly.position()).add(0, .045, 0);
                    projection.allyRange(allyGround, 4.0);
                    projection.circle(allyGround, 4.5);
                    line(rangeAnchor, allyGround, true);
                }
                return;
            }
            if (area.has("advance")) {
                if ("box".equals(ClientRoster.string(area, "shape", ""))) {
                    PreviewState.advancingBox(projection, area, rangeAnchor, direction);
                    return;
                }
                double radius = ClientRoster.number(area, "radius", 0);
                Vec3 finish = SkillShapeGeometry.advanceCenter(area, rangeAnchor, direction, ClientRoster.number(area,"duration",1));
                Vec3 edge = new Vec3(-direction.z, 0, direction.x).scale(radius);
                projection.castRange(rangeAnchor, radius);
                projection.line(rangeAnchor.add(edge), finish.add(edge), false);
                projection.line(rangeAnchor.subtract(edge), finish.subtract(edge), false);
                projection.line(rangeAnchor, finish, true);
                projection.circle(finish, radius);
                projection.web(finish, direction, radius, 0, 0, false);
                return;
            }
            if (!ClientRoster.object(area,"ricochet").isEmpty()) {
                var path=ClientArenaGeometry.ricochet(player,area,direction);
                // Every bend is planned by the same bounded solver used by authoritative fields.
                projection.sightFrom(null);
                for(var segment:path.segments())
                    lane(segment.from(),segment.to(),ClientRoster.number(area,"width",1.4)*.5,
                            horizontal(segment.to().subtract(segment.from())));
                return;
            }
            var drag = ClientRoster.object(skill, "drag");
            var travel = ClientRoster.object(skill, "travel");
            String travelImpact = ClientRoster.string(travel, "impact", "");
            String anchor=ClientRoster.string(area,"anchor","fixed");
            if (travelImpact.equals("line") && !skill.has("drag")) {
                double maximum=ClientRoster.number(area,"length",ClientRoster.number(travel,"distance",5));
                Vec3 destination=ClientArenaGeometry.previewTravel(player,direction,maximum,ClientRoster.number(travel,"arc",.1));
                double actual=destination.subtract(base).horizontalDistance();
                area.addProperty("length",actual);
                // No accepted movement means no remote endpoint fan may be advertised.
                if(actual<.001 && ClientRoster.string(area,"shape","").equals("line_fan"))area.addProperty("endLength",0);
            }
            if (TargetCastRules.freeTakeoff(skill)) {
                outline(area, rangeAnchor, direction);
                double reach = ClientRoster.number(travel, "distance", 5) * SkillValues.movementScale(skill);
                float arc = (float) ClientRoster.number(travel, "arc", .45);
                boolean vault = ClientRoster.flag(skill, "blinkOverWall") || ClientArenaGeometry.arenaVault(skill);
                Vec3 destination = vault ? ClientMotion.previewBlink(player, direction, reach, true)
                        : ClientArenaGeometry.previewTravel(player, direction, reach, arc);
                if (vault) {
                    projection.sightFrom(null);
                    if (!ClientMotion.canLand(player, destination, arc, true))
                        destination = ClientArenaGeometry.previewTravel(player, direction, reach, arc);
                }
                movementGuide(rangeAnchor, destination);
                return;
            }
            double sweep = travel.has("tideDistance")
                    ? dev.mobarena.fullmod.data.DrownedTideRules.distance(skill, DrownedTide.active(player))
                    : SkillAimProfile.sweepDistance(skill, area);
            if (sweep > 0) {
                Vec3 dest = ClientArenaGeometry.previewTravel(player, direction, sweep, ClientRoster.number(travel, "arc", .45));
                Vec3 endAnchor = ClientArenaGeometry.groundAnchor(player, dest).add(0, .045, 0);
                double hitR = ClientRoster.number(area, "radius", 1.5);
                projection.channel(rangeAnchor, endAnchor, hitR, direction, false);
                if (hitR > 0.2) circle(endAnchor, hitR);
                return;
            }
            if (TargetCastRules.landingDistance(skill) > 0) {
                boolean pick = TargetCastRules.cursorLanding(skill);
                if (pick) projection.castRange(rangeAnchor, TargetCastRules.landingDistance(skill));
                Vec3 dest = pick ? ClientArenaGeometry.pickedLanding(player, skill, ClientArenaGeometry.landingCursor(player, skill))
                        : ClientArenaGeometry.previewLanding(player, direction, skill, CaveSpiderBite.matches(previewHero, previewSkillId));
                if (dest == null) {
                    projection.mobility(rangeAnchor, .44, false);
                    return;
                }
                Vec3 endAnchor = dest.add(0, .045, 0);
                projection.sightFrom(null);
                line(rangeAnchor, endAnchor, true);
                if (sight) projection.sightFrom(dest.add(0, .35, 0));
                if ("bee".equals(previewHero) && "wingbeat".equals(previewSkillId))
                    projection.allyRange(endAnchor, ClientRoster.number(area, "radius", 3));
                else outline(area, endAnchor, direction);
                return;
            }
            if (skill.has("drag") && SkeletonClient.previewOrigin() != null) {
                projection.castRange(base.add(0, .045, 0), ClientRoster.number(drag, "startRange", 10));
                var segment = ClientArenaGeometry.drag(player, skill, SkeletonClient.previewOrigin(), ClientArenaGeometry.groundCursor(skill));
                if (ClientRoster.flag(skill, "blinkOverWall")) projection.sightFrom(null);
                if (segment != null) lane(segment.start().add(0, .045, 0), segment.end().add(0, .045, 0),
                        ClientRoster.number(area, "radius", 2.5), horizontal(segment.end().subtract(segment.start())));
                return;
            }
            var state = SkeletonClient.state();
            int rank = state == null ? 1 : switch(slot) { case 2 -> state.q(); case 3 -> state.w(); case 4 -> state.e(); default -> state.r(); };
            var preview = new PreviewState(player.getHealth() / (double)player.getMaxHealth(),
                    key -> ClientStatusCounts.count(player.getId(), key),
                    key -> ClientRegions.insideOwnFixedField(player, previewHero, key), SkeletonClient.previewChargeTicks());
            if (area.size()==0) {
                if ("warden".equals(previewHero) && "pursue".equals(previewSkillId)) {
                    echoPreview(player, skill, rangeAnchor, ClientRoster.targetRange(skill, area), crossLayers);
                    return;
                }
                if ("pillager".equals(previewHero) && "quick_slide".equals(previewSkillId)) {
                    var slide = ClientRoster.object(ClientRoster.object(ClientRoster.hero(previewHero), "pillager"), "slide");
                    double distance = ClientRoster.number(slide, "distance", 3.4) * SkillValues.movementScale(skill);
                    projection.sightFrom(null);
                    movementGuide(rangeAnchor, ClientMotion.previewDash(player, direction, distance, (float) ClientRoster.number(slide, "arc", .08)));
                    return;
                }
                boolean targeted = TargetCastRules.pointTarget(skill);
                JsonObject pullSkill = null;
                boolean blinkStrikeSkill=false;
                boolean breakWallSkill=false;
                if (skill.has("effects")) for (var element:skill.getAsJsonArray("effects")) {
                    var effect=element.getAsJsonObject();
                    String type=ClientRoster.string(effect,"type","");
                    if (SignaturePreviews.effect(projection, effect, rangeAnchor, direction)) return;
                    if (type.equals("damage_store_release")) {
                        PreviewState.punch(projection, effect, rangeAnchor, direction);
                        return;
                    }
                    if (type.equals("consume_summon_blast") && "devour".equals(ClientRoster.string(effect, "mode", ""))) {
                        projection.circle(rangeAnchor, ClientRoster.number(effect, "radius", 3));
                        return;
                    }
                    if (type.equals("swap_decoy")) {
                        if (SkeletonClient.recastTime(slot) <= 0) {
                            projection.mobility(rangeAnchor, .44, true);
                            return;
                        }
                        Vec3 clone = dev.mobarena.fullmod.client.ClientDecoys.swapPosition(player.getUUID(), previewSkillId, partial);
                        if (clone == null) {
                            projection.mobility(rangeAnchor, .44, false);
                            return;
                        }
                        double radius = ClientRoster.number(effect, "radius", 2.8);
                        projection.sightFrom(null);
                        Vec3 end = clone.add(0, .045, 0);
                        projection.line(rangeAnchor, end, true);
                        projection.circle(rangeAnchor, radius);
                        projection.circle(end, radius);
                        return;
                    }
                    if (type.equals("burrow_tunnel")) {
                        projection.allyRange(rangeAnchor, 1.5);
                        return;
                    }
                    if (movementEffect(player, skill, effect, rank, rangeAnchor, look)) return;
                    if (type.equals("terrain")) {
                        // Match the server's cardinal grid and its one-extra-column bias for even widths.
                        int width = SkillShapeGeometry.wallWidth(effect, rank);
                        Direction front = Direction.fromYRot(Math.toDegrees(Math.atan2(-direction.x, direction.z)));
                        Vec3 heading = front.getUnitVec3();
                        Vec3 foot = Vec3.atBottomCenterOf(player.blockPosition().relative(front, 3)).add(0, .045, 0);
                        if (width % 2 == 0) foot = foot.subtract(front.getClockWise().getUnitVec3().scale(.5));
                        rectangle(foot, heading, -.5, .5, width * .5);
                        return;
                    }
                    if (type.equals("object") && missileGuide(player, effect, look, direction)) return;
                    if (type.equals("summon")) {
                        double distance = TargetCastRules.rushDistance(previewHero, effect);
                        if (distance > 0) {
                            Vec3 from = rangeAnchor.add(0, .6, 0);
                            Vec3 end = clip(player, from, from.add(direction.scale(distance))).getLocation();
                            line(rangeAnchor, end.add(0, -.6, 0), true);
                            return;
                        }
                    }
                    if (type.equals("pull")) pullSkill = effect;
                    if (type.equals("blink_strike")) blinkStrikeSkill = true;
                    if (type.equals("break_wall")) breakWallSkill = true;
                }
                if (pullSkill != null) {
                    // A direct pull does not need a pre-existing mark unless the effect declares one.
                    double reach = ClientRoster.targetRange(skill, area);
                    var target = aimedEnemy(player, reach, crossLayers);
                    Vec3 hookDir = target != null ? horizontal(target.position().subtract(base)) : direction;
                    Vec3 hookEnd;
                    if (target != null) {
                        var actor = ClientArenaGeometry.actor(target);
                        hookEnd = ClientArenaGeometry.groundAnchor(target, target.position()).add(0, .045, 0);
                        circle(hookEnd, actor == null ? target.getBbWidth() * .5 + .1 : actor.hitRadius());
                    } else {
                        Vec3 rawEnd = clip(player, base.add(0, 1.0, 0), base.add(0, 1.0, 0).add(hookDir.scale(reach))).getLocation();
                        hookEnd = ClientArenaGeometry.groundAnchor(player, rawEnd).add(0, .045, 0);
                    }
                    lane(rangeAnchor, hookEnd, .38, hookDir);
                    if (target != null && ClientRoster.flag(pullSkill, "pullToCaster")) {
                        var required = ClientRoster.object(pullSkill, "condition");
                        String mark = ClientRoster.string(required, "key", "");
                        if (required.isEmpty() || !mark.isEmpty() && ClientStatusCounts.privateCount(target.getId(), mark)
                                >= ClientRoster.number(required, "value", 1)) {
                            Vec3 stop = PreviewState.pullEnd(pullSkill, rangeAnchor, hookEnd);
                            line(hookEnd, stop, true);
                            projection.mobility(stop, .32, true);
                        }
                    }
                    projection.castRange(rangeAnchor, reach);
                    return;
                }
                if (blinkStrikeSkill) {
                    // Only the Enderman's strike needs a pre-existing rift mark.
                    double reach = ClientRoster.targetRange(skill, area);
                    var target = aimedEnemy(player, reach, crossLayers);
                    if (target != null && (!"enderman".equals(previewHero) || hasRiftMark(target))) {
                        var actor = ClientArenaGeometry.actor(target);
                        double hitR = actor == null ? target.getBbWidth() * .5 + .1 : actor.hitRadius();
                        Vec3 targetAnchor = ClientArenaGeometry.groundAnchor(target, target.position());
                        circle(targetAnchor, hitR);
                        Vec3 behindRaw = ClientMotion.previewRear(player, targetAnchor, horizontal(target.getLookAngle()));
                        if (behindRaw == null) {
                            projection.mobility(targetAnchor, .44, false);
                            projection.castRange(rangeAnchor, reach);
                            return;
                        }
                        Vec3 behindAnchor = ClientArenaGeometry.groundAnchor(target, behindRaw).add(0, .045, 0);
                        circle(behindAnchor, 0.50);
                        line(behindAnchor, targetAnchor.add(0, .045, 0), true);
                        if ("enderman".equals(previewHero)) {
                            Vec3 backstabDir = horizontal(target.position().subtract(behindRaw));
                            float yawDeg = (float) Math.toDegrees(Math.atan2(-backstabDir.x, backstabDir.z));
                            dev.mobarena.fullmod.client.DefaultCostumes.setEndermanPreviewSilhouette(
                                    behindAnchor.subtract(0, .045, 0), yawDeg, MatchClient.gameTime(level.getGameTime()));
                        }
                    }
                    projection.castRange(rangeAnchor, reach);
                    return;
                }
                if (breakWallSkill && !targeted) {
                    // Enderman W1 (borrow): self circle + forward temporary-wall breaker arrow!
                    circle(base.add(0, .06, 0), 0.82);
                    line(rangeAnchor, rangeAnchor.add(direction.scale(3.5)), true);
                    return;
                }
                double reach = targeted ? ClientRoster.targetRange(skill, area) : 0;
                if (targeted) {
                    var target = aimedEnemy(player, reach, crossLayers);
                    if (target != null) {
                        var actor = ClientArenaGeometry.actor(target);
                        Vec3 targetFoot = ClientArenaGeometry.groundAnchor(target, target.position());
                        circle(targetFoot, actor == null ? target.getBbWidth() * .5 + .1 : actor.hitRadius());
                        for (var row : skill.getAsJsonArray("effects")) {
                            var effect = row.getAsJsonObject();
                            if (!"coin_toss".equals(ClientRoster.string(effect, "type", ""))) continue;
                            Vec3 start = base.add(0, 1.15, 0);
                            Vec3 aim = horizontal(targetFoot.subtract(rangeAnchor));
                            var wall = clip(player, start, start.add(aim.scale(4.4)));
                            double distance = wall.getLocation().distanceTo(start);
                            if (wall.getType() != HitResult.Type.MISS) distance = Math.max(0, distance - .002);
                            Vec3 coin = rangeAnchor.add(aim.scale(distance));
                            projection.line(rangeAnchor, coin, true);
                            projection.castRange(coin, ClientRoster.number(effect, "radius", 6.5));
                        }
                    }
                }
                preview.pointRanges(projection, skill, rangeAnchor, reach);
                return;
            }
            Vec3 origin=base.add(0,ClientRoster.number(area,"originHeight",.045),0);
            if (anchor.equals("ground") || anchor.equals("lock")) {
                double baseRange = ClientRoster.number(drag, "startRange", ClientRoster.number(area, "range", 10));
                double reach = anchor.equals("lock") ? ClientRoster.targetRange(skill, area)
                        : (baseRange + Math.max(0, rank - 1) * ClientRoster.number(area, "rangePerRank", 0));
                Vec3 center;
                Vec3 outlineDir = direction;
                boolean vectorEllipse = anchor.equals("lock") && ClientRoster.string(area, "shape", "").equals("ellipse");
                if (anchor.equals("lock")) {
                    Entity target = null;
                    int lockedId = vectorEllipse ? SkeletonClient.vectorTargetEntity() : -1;
                    if (lockedId >= 0) {
                        Entity candidate = level.getEntity(lockedId);
                        if (candidate instanceof LivingEntity living && ClientArenaGeometry.hostileAimCandidate(player, living)
                                && CombatVisibility.entity(Minecraft.getInstance(), living)
                                && ClientArenaGeometry.centerDistanceSquared(player, living) <= reach * reach) {
                            target = living;
                        }
                    }
                    if (target == null) target = aimedEnemy(player, reach, crossLayers);
                    if (target != null && "piglin".equals(previewHero) && "payout".equals(previewSkillId)
                            && !hasStatus(target.getId(), "piglin_wanted_060")) target = null;
                    center = target == null ? null : ClientArenaGeometry.groundAnchor(target, target.position());
                    if (vectorEllipse && target != null) {
                        outlineDir = SkeletonClient.vectorEllipseDirection(player, target);
                    }
                } else if (MobaCamera.active() && net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.canSend(Wire.GroundCast.TYPE)) {
                    center = ClientArenaGeometry.groundSkillPreview(player, skill, reach, ClientRoster.flag(area, "crossLayers"));
                } else center=aim(player,reach,true);
                if (center == null && "ghast".equals(previewHero) && "salvo".equals(previewSkillId)) {
                    // Ghast R: ALWAYS draw the centered 30/36/42m bombardment circle even when cursor hovers over void air!
                    Vec3 fallback = MobaCamera.active() ? MobaCamera.skillGround() : null;
                    if (SignaturePreviews.ground(projection, player, skill, rangeAnchor, fallback, direction, reach)) return;
                }
                if (center!=null) {
                    if (anchor.equals("ground") && SignaturePreviews.ground(projection, player, skill,
                            rangeAnchor, center, direction, reach)) return;
                    if (ClientRoster.flag(travel, "targetGround") || ClientArenaGeometry.arenaVault(skill)) {
                        projection.sightFrom(null);
                        if (!ClientMotion.canLand(player, center, (float) ClientRoster.number(travel, "arc", .45), ClientArenaGeometry.arenaVault(skill))) {
                            projection.mobility(center, .44, false);
                            projection.castRange(rangeAnchor, reach);
                            return;
                        }
                        line(rangeAnchor, center, true);
                    }
                    if (sight) projection.sightFrom(center.add(0,.35,0));
                    outline(area, center, outlineDir);
                    if (skill.has("effects")) for (var row : skill.getAsJsonArray("effects")) {
                        var effect = row.getAsJsonObject();
                        preview.allyRange(projection, effect, rangeAnchor, center, ClientRoster.number(area, "radius", 0));
                        if ("creeper_reap_core".equals(ClientRoster.string(effect, "type", "")))
                            projection.circle(center, 1.25);
                        if ("soul_tether_duel".equals(ClientRoster.string(effect, "type", ""))) {
                            projection.castRange(rangeAnchor.lerp(center, .5), ClientRoster.number(effect, "radius", 4.6));
                        }
                        if (ClientRoster.string(effect, "wallShape", "").equals("square")) {
                            Vec3 pivot = Vec3.atBottomCenterOf(BlockPos.containing(center)).add(0, .045, 0);
                            projection.squareWall(pivot, SkillShapeGeometry.wallWidth(effect, rank));
                        }
                    }
                    if (vectorEllipse) {
                        // Vector-cast pivot ring + major-axis direction arrow around the locked target center
                        circle(center, 0.52);
                        double arrowLen = Math.min(ClientRoster.number(area, "length", 12) * 0.5, 4.5);
                        line(center, center.add(outlineDir.scale(arrowLen)), true);
                    }
                }
                projection.castRange(rangeAnchor, reach);
            } else if (anchor.equals("projectile")) {
                if (witherPreview(player,area,look)) return;
                // Age zero is at the origin; the server retires a zone before advancing at duration.
                double distance=ClientRoster.number(area,"speed",.8)*Math.max(0,ClientRoster.number(area,"duration",1)-1);
                Vec3 heading=ClientArenaGeometry.actor(player)==null && ClientRoster.number(area,"originHeight",-1)>=0 ? look : direction;
                Vec3 end=travelEnd(player,area,origin,origin.add(heading.scale(distance)));
                var projectile=ClientRoster.object(area,"projectile");
                if(ClientRoster.string(projectile,"volleyPattern","").equals("converge") && projectile.has("volleyOrigins")) {
                    int count=0;
                    for(var raw:projectile.getAsJsonArray("volleyOrigins")) {
                        if(++count>3 || !raw.isJsonObject())break;
                        Vec3 start=offset(origin,direction,raw.getAsJsonObject());
                        if(clip(player,origin.add(0,.15,0),start.add(0,.15,0)).getType()!=HitResult.Type.MISS)start=origin;
                        Vec3 clipped=travelEnd(player,area,start,end);
                        lane(start,clipped,ClientRoster.number(area,"radius",2.5),horizontal(clipped.subtract(start)));
                    }
                } else {
                    boolean powderBolt = skill.has("powderTrail");
                    double laneRadius = ClientRoster.number(area,"radius",2.5);
                    lane(origin,end,laneRadius,horizontal(end.subtract(origin)));
                    double split = preview.boundary(skill), flight = end.subtract(origin).horizontalDistance();
                    if (split > 0 && split < flight) {
                        Vec3 point = origin.lerp(end, split / flight);
                        Vec3 side = new Vec3(-direction.z, 0, direction.x).scale(laneRadius);
                        projection.line(point.subtract(side), point.add(side), false);
                    }
                    if (powderBolt) {
                        // Pillager Q (powder_bolt): 2.0m circular blast indicator ONLY at the terminal endpoint!
                        double blastRadius = ClientRoster.number(ClientRoster.object(skill, "powderTrail"), "blastRadius", 2.0);
                        circle(ClientArenaGeometry.groundAnchor(player, end).add(0, .045, 0), blastRadius);
                    }
                }
            } else if (anchor.equals("path") && area.has("path")) {
                Vec3 previous=origin;
                double radius=ClientRoster.number(area,"radius",2.5);
                boolean movingLine = ClientRoster.string(area,"shape","sphere").equals("line");
                boolean returning = ClientRoster.string(area,"obstacle","stop").equals("return");
                Vec3 reach = direction.scale(ClientRoster.number(area,"length",5));
                if (movingLine) outline(area,origin,direction);
                for (var raw:area.getAsJsonArray("path")) {
                    Vec3 point=offset(origin,direction,raw.getAsJsonObject());
                    if (previous.distanceToSqr(point)<.0001) continue;
                    // A returning path retraces the lane. Vertical offsets are launch height, not a second leg.
                    if (returning && point.subtract(origin).horizontalDistanceSqr() < .0001) {
                        if (previous.subtract(origin).horizontalDistanceSqr() > .0001) break;
                        previous = point;
                        continue;
                    }
                    Vec3 end=travelEnd(player,area,previous,point);
                    Vec3 legHeading = horizontal(point.subtract(previous));
                    if (movingLine) {
                        outline(area,end,direction);
                        line(previous,end,false);
                        line(previous.add(reach),end.add(reach),false);
                    } else {
                        lane(previous,end,radius,legHeading);
                        if (returning && projection != null && end.subtract(previous).horizontalDistance() > 2.2) {
                            projection.boomerangReturnTip(end, radius, legHeading);
                        }
                    }
                    if (end.distanceToSqr(point)>.000001) break;
                    previous=point;
                }
            } else {
                if ("silverfish".equals(previewHero) && "gnaw".equals(previewSkillId)) {
                    // #1a Silverfish Q dual-form indicator: Burrowed = 3.2m unburrow chomp circle; Surface = 10.5m straight stone bolt line!
                    boolean burrowed = hasStatus(player.getId(), "silverfish_burrowed_v23")
                            || ClientStatusCounts.count(player.getId(), "silverfish_burrowed_v23") > 0;
                    projection.sightFrom(null);
                    if (burrowed) {
                        projection.circle(rangeAnchor, 3.2);
                    } else {
                        lane(rangeAnchor, rangeAnchor.add(direction.scale(10.5)), 0.75, direction);
                    }
                    return;
                }
                if ("guardian".equals(previewHero) && "scale".equals(previewSkillId)) {
                    // Guardian E preview: flies to 10.5m split point (or direct hit prism), checks 5.0m around split point
                    // independently for left/right prism -> chains 5.0m to unvisited prisms -> exits via Snell's Law!
                    projection.sightFrom(null);
                    var prisms = NativeSkillScenes.attachedPrisms(player.getId());
                    Vec3 stemEnd = rangeAnchor.add(direction.scale(10.5));
                    // Check direct hit on a prism along the 10.5m flight stem
                    int directIdx = -1;
                    double bestDirectSq = Double.POSITIVE_INFINITY;
                    for (int i = 0; i < prisms.size(); i++) {
                        Vec3 p = new Vec3(prisms.get(i)[0], rangeAnchor.y, prisms.get(i)[2]);
                        Vec3 ab = stemEnd.subtract(rangeAnchor);
                        double tProj = Math.clamp(p.subtract(rangeAnchor).dot(ab) / Math.max(1e-5, ab.lengthSqr()), 0, 1);
                        Vec3 closest = rangeAnchor.add(ab.scale(tProj));
                        if (p.subtract(closest).horizontalDistanceSqr() <= 1.25 * 1.25) {
                            double d2 = p.subtract(rangeAnchor).horizontalDistanceSqr();
                            if (d2 < bestDirectSq) { bestDirectSq = d2; directIdx = i; }
                        }
                    }
                    if (directIdx >= 0) {
                        Vec3 hitP = new Vec3(prisms.get(directIdx)[0], rangeAnchor.y, prisms.get(directIdx)[2]);
                        projection.channel(rangeAnchor, hitP, 0.52, direction, true);
                        previewPrismChain(projection, prisms, directIdx, direction, 6.5, rangeAnchor.y);
                        return;
                    }
                    projection.channel(rangeAnchor, stemEnd, 0.52, direction, true);
                    projection.circle(stemEnd, 0.65);
                    double chainR = guardianPrismChainRadius();
                    double chainR2 = chainR * chainR;
                    Vec3 left = new Vec3(-direction.z, 0, direction.x).normalize();
                    Vec3 right = left.scale(-1);
                    int leftIdx = -1, rightIdx = -1;
                    double bestL = chainR2, bestR = chainR2;
                    for (int i = 0; i < prisms.size(); i++) {
                        Vec3 p = new Vec3(prisms.get(i)[0], rangeAnchor.y, prisms.get(i)[2]);
                        Vec3 toP = p.subtract(stemEnd).multiply(1, 0, 1);
                        double d2 = toP.lengthSqr();
                        if (d2 > chainR2 || d2 < 0.04) continue;
                        if (toP.dot(left) >= 0) { if (d2 < bestL) { bestL = d2; leftIdx = i; } }
                        else { if (d2 < bestR) { bestR = d2; rightIdx = i; } }
                    }
                    int[] sideIdxs = {leftIdx, rightIdx};
                    Vec3[] defDirs = {left, right};
                    for (int s = 0; s < 2; s++) {
                        if (sideIdxs[s] >= 0) {
                            Vec3 p = new Vec3(prisms.get(sideIdxs[s])[0], rangeAnchor.y, prisms.get(sideIdxs[s])[2]);
                            Vec3 toP = p.subtract(stemEnd).multiply(1, 0, 1);
                            Vec3 inD = toP.lengthSqr() > 1e-4 ? toP.normalize() : defDirs[s];
                            projection.channel(stemEnd, p, 0.44, inD, true);
                            previewPrismChain(projection, prisms, sideIdxs[s], inD, 6.5, rangeAnchor.y);
                        } else {
                            projection.channel(stemEnd, stemEnd.add(defDirs[s].scale(6.8)), 0.44, defDirs[s], true);
                        }
                    }
                    return;
                }
                if ("guardian".equals(previewHero) && "prism".equals(previewSkillId)) {
                    // Guardian R preview: 15.5m sweeping fusion beam; ONLY refracts when directly hitting a W Prism!
                    projection.sightFrom(null);
                    var prisms = NativeSkillScenes.attachedPrisms(player.getId());
                    Vec3 fullEnd = rangeAnchor.add(direction.scale(15.5));
                    int hitIdx = -1;
                    double bestHitSq = Double.POSITIVE_INFINITY;
                    for (int i = 0; i < prisms.size(); i++) {
                        Vec3 p = new Vec3(prisms.get(i)[0], rangeAnchor.y, prisms.get(i)[2]);
                        Vec3 ab = fullEnd.subtract(rangeAnchor);
                        double tProj = Math.clamp(p.subtract(rangeAnchor).dot(ab) / Math.max(1e-5, ab.lengthSqr()), 0, 1);
                        Vec3 closest = rangeAnchor.add(ab.scale(tProj));
                        if (p.subtract(closest).horizontalDistanceSqr() <= 1.25 * 1.25) {
                            double d2 = p.subtract(rangeAnchor).horizontalDistanceSqr();
                            if (d2 < bestHitSq) { bestHitSq = d2; hitIdx = i; }
                        }
                    }
                    if (hitIdx >= 0) {
                        Vec3 hitP = new Vec3(prisms.get(hitIdx)[0], rangeAnchor.y, prisms.get(hitIdx)[2]);
                        projection.channel(rangeAnchor, hitP, 0.70, direction, true);
                        previewPrismChain(projection, prisms, hitIdx, direction, 10.0, rangeAnchor.y);
                    } else {
                        projection.channel(rangeAnchor, fullEnd, 0.70, direction, true);
                    }
                    return;
                }
                if ("phantom".equals(previewHero) && "flyby".equals(previewSkillId) && SkeletonClient.recastTime(slot) <= 0) {
                    // Phantom R Stage 1: global Darkness cast aura + 18m Nightmare Mark radius (Stage 2 recast shows 14m swoop line!)
                    projection.sightFrom(null);
                    projection.circle(rangeAnchor, 6.0);
                    projection.castRange(rangeAnchor, 18.0);
                    return;
                }
                if ("spider_jockey".equals(previewHero) && "draw".equals(previewSkillId)) {
                    // Spider Jockey E (Forward Pounce Net): directional 4.5m x 1.8m forward lunge arrow!
                    projection.sightFrom(null);
                    lane(rangeAnchor, rangeAnchor.add(direction.scale(4.5)), 0.9, direction);
                    return;
                }
                if ("zombie_horse".equals(previewHero) && "r".equals(previewSkillId)) {
                    // Zombie Horse R (Cavalry Highway): directional 24m x 3.6m lane!
                    projection.sightFrom(null);
                    lane(rangeAnchor, rangeAnchor.add(direction.scale(24.0)), 1.8, direction);
                    return;
                }
                if (("breeze".equals(previewHero) && "w".equals(previewSkillId))
                        || ("giant".equals(previewHero) && "w".equals(previewSkillId))) {
                    double halfW = "giant".equals(previewHero) ? 2.1 : 1.8;
                    double fwdDist = "giant".equals(previewHero) ? 1.8 : 2.3;
                    Vec3 wallMid = rangeAnchor.add(direction.scale(fwdDist));
                    Vec3 perp = new Vec3(-direction.z, 0, direction.x).normalize();
                    projection.sightFrom(null);
                    projection.channel(wallMid.subtract(perp.scale(halfW)), wallMid.add(perp.scale(halfW)), 0.35, perp, false);
                    projection.line(rangeAnchor, wallMid, true);
                    return;
                }
                Vec3 center = SkillShapeGeometry.fixedCenter(area, origin, direction);
                if (sight && area.has("forwardOffset")) {
                    if (clip(player, origin, center).getType() != HitResult.Type.MISS) return;
                    projection.sightFrom(center.add(0, .15, 0));
                }
                outline(area,center,direction);
                preview.divide(projection, skill, area, rangeAnchor, direction);
                if (skill.has("linkedPassive"))
                    preview.linkedAllyField(projection, skill, ClientRoster.skill(previewHero, skill.get("linkedPassive").getAsString()),
                            area.has("forwardOffset") ? center : rangeAnchor);
                if (skill.has("effects")) {
                    for (var el : skill.getAsJsonArray("effects")) {
                        var effect = el.getAsJsonObject();
                        String type = ClientRoster.string(effect, "type", "");
                        if (type.equals("frost_tendril_spread") || type.equals("ricochet_slug_shot"))
                            SignaturePreviews.secondary(projection, player, area, effect, rangeAnchor, direction);
                        if (type.equals("break_wall")) line(rangeAnchor, rangeAnchor.add(direction.scale(4.0)), true);
                        if (type.equals("object")) missileGuide(player, effect, look, direction);
                        preview.allyRange(projection, effect, rangeAnchor, center, ClientRoster.number(area, "radius", 0));
                        movementEffect(player, skill, effect, rank, rangeAnchor, look);
                    }
                }
            }
            if (travelImpact.equals("field"))
                mobility(base, ClientRoster.number(travel, "distance", 5) * SkillValues.movementScale(skill));
        }

        private void movementGuide(Vec3 start, Vec3 destination) {
            movementGuide(start, destination, null);
        }

        // A motion effect uses the collision-shortened movement. Never search the destination
        // for targets, including when a blink can cross a wall into fog.
        private void movementGuide(Vec3 start, Vec3 destination, JsonObject motion) {
            boolean available = destination != null && destination.subtract(start).horizontalDistanceSqr() > .0001;
            if (!available) {
                projection.mobility(start, .44, false);
                return;
            }
            Vec3 end = destination.add(0, .045, 0);
            double radius = motion == null ? 0 : ClientRoster.number(motion, "radius", 0);
            String anchor = motion == null ? "" : ClientRoster.string(motion, "anchor", "");
            if (radius > 0) {
                Vec3 center = anchor.equals("arrival") ? end : start;
                projection.sightFrom(center.add(0, .65 - .045, 0));
                if (anchor.equals("path")) {
                    projection.rectWaveLane(start, end, radius, horizontal(end.subtract(start)));
                    projection.mobility(end, .44, true);
                    return;
                }
                if (anchor.equals("departure") || anchor.equals("arrival")) projection.circle(center, radius);
                // The pulse respects cover from its center, but the movement arrow can cross it.
                projection.sightFrom(null);
            }
            line(start, end, true);
            projection.mobility(end, .44, true);
        }

        private boolean movementEffect(Player player, JsonObject skill, JsonObject effect, int rank, Vec3 start, Vec3 look) {
            if (!ClientRoster.string(effect, "target", "self").equals("self")) return false;
            String type = ClientRoster.string(effect, "type", "");
            boolean blink = type.equals("blink");
            if (!blink && !type.equals("dash") && !type.equals("recoil")) return false;
            if (blink && ClientRoster.string(effect, "key", "").equals("return")) return false;
            double power = (ClientRoster.number(effect, "amount", 0)
                    + ClientRoster.number(effect, "perRank", 0) * Math.max(0, rank - 1)) * SkillValues.movementScale(skill);
            // Match ClientMotion.predict, including a vertical look with no usable ground direction.
            Vec3 direction = look.multiply(1, 0, 1).normalize();
            if (player.isPassenger() || direction.lengthSqr() < .0001 || !Double.isFinite(power) || power <= 0) {
                movementGuide(start, null);
                return true;
            }
            if (type.equals("recoil")) direction = direction.scale(-1);
            boolean crossWall = blink && ClientRoster.flag(skill, "blinkOverWall");
            if (crossWall || type.equals("dash")) projection.sightFrom(null);
            Vec3 destination = blink ? ClientMotion.previewBlink(player, direction, power, crossWall)
                    : type.equals("dash") ? ClientMotion.previewDash(player, direction,
                            dev.mobarena.fullmod.movement.MotionCurve.dashDistance(power), ClientMotion.impulseArc(effect))
                    : ClientMotion.previewImpulse(player, direction, power, ClientMotion.impulseArc(effect));
            movementGuide(start, destination, ClientRoster.object(skill, "motionEffect"));
            return true;
        }

        private boolean missileGuide(Player player, JsonObject effect, Vec3 look, Vec3 direction) {
            String key = ClientRoster.string(effect, "key", "");
            double range = TargetCastRules.missileRange(effect);
            if (range <= 0) return false;
            JsonObject options = ClientRoster.object(effect, "object");
            boolean planar = ClientArenaGeometry.actor(player) != null;
            Vec3 start = planar ? ClientArenaGeometry.groundAnchor(player, player.position()).add(0, 1, 0) : player.getEyePosition();
            Vec3 heading = planar ? direction : look;
            Vec3 end = clip(player, start, start.add(heading.scale(range))).getLocation();
            // Keep room in the projection budget for the self pulse and impact of the long-range salvo.
            if (key.equals("salvo")) line(start, end, true);
            else lane(start, end, ClientRoster.number(options, "collisionRadius", key.equals("bank") ? .28 : .5), direction);
            if (key.equals("salvo") || key.equals("tear")) {
                projection.sightFrom(end.subtract(heading.scale(.1)));
                circle(end, ClientRoster.number(options, "radius", key.equals("salvo") ? 2 : 2.6));
            }
            return true;
        }

        private void echoPreview(Player player, JsonObject skill, Vec3 origin, double reach, boolean crossLayers) {
            projection.castRange(origin, reach);
            int minimum = (int) ClientRoster.number(ClientRoster.object(skill, "condition"), "value", 1);
            var owner = ClientArenaGeometry.actor(player);
            Entity focus = aimedEnemy(player, reach, crossLayers);
            ClientStatusCounts.privateEntities().stream()
                    .filter(id -> ClientStatusCounts.privateCount(id, "sculk_echo") >= minimum)
                    .map(level::getEntity)
                    .filter(entity -> entity instanceof LivingEntity living && ClientArenaGeometry.hostileAimCandidate(player, living)
                            && ClientArenaGeometry.centerDistanceSquared(player, living) <= reach * reach
                            && (crossLayers || owner == null || ClientArenaGeometry.sameLayer(owner, ClientArenaGeometry.actor(living)))
                            && clip(player, player.getEyePosition(), ClientArenaGeometry.aimPoint(living)).getType() == HitResult.Type.MISS)
                    .sorted(Comparator.<Entity, Boolean>comparing(entity -> entity != focus)
                            .thenComparingDouble(entity -> ClientArenaGeometry.centerDistanceSquared(player, entity))
                            .thenComparingInt(Entity::getId))
                    .limit(8).forEach(entity -> {
                        var actor = ClientArenaGeometry.actor(entity);
                        Vec3 center = ClientArenaGeometry.groundAnchor(entity, entity.position()).add(0, .045, 0);
                        projection.echoTarget(origin, center, actor == null ? entity.getBbWidth() / 2 + .1 : actor.hitRadius(),
                                ClientStatusCounts.privateCount(entity.getId(), "sculk_echo"));
                    });
        }

        private static double guardianPrismChainRadius() {
            var st = SkeletonClient.state();
            int wRank = st == null ? 1 : Math.clamp(st.w(), 1, 5);
            return 5.0 + wRank; // W Rank 1..5 -> 6 / 7 / 8 / 9 / 10 blocks!
        }

        private void previewPrismChain(GroundSkillGuide guide, List<double[]> prisms, int startIdx,
                                       Vec3 incidentDir, double exitLen, double floorY) {
            java.util.Set<Integer> visited = new java.util.HashSet<>();
            double chainR = guardianPrismChainRadius();
            double chainR2 = chainR * chainR;
            int curIdx = startIdx;
            Vec3 inDir = incidentDir.multiply(1, 0, 1);
            inDir = inDir.lengthSqr() > 1e-4 ? inDir.normalize() : new Vec3(0, 0, 1);
            int hops = 0;
            while (curIdx >= 0 && curIdx < prisms.size() && hops++ < 4) {
                visited.add(curIdx);
                double[] curRaw = prisms.get(curIdx);
                Vec3 curPos = new Vec3(curRaw[0], floorY, curRaw[2]);
                guide.circle(curPos, 0.72);
                int nextIdx = -1;
                double bestSq = chainR2;
                for (int i = 0; i < prisms.size(); i++) {
                    if (visited.contains(i)) continue;
                    Vec3 cand = new Vec3(prisms.get(i)[0], floorY, prisms.get(i)[2]);
                    double d2 = cand.subtract(curPos).horizontalDistanceSqr();
                    if (d2 <= bestSq && d2 > 0.04) { bestSq = d2; nextIdx = i; }
                }
                if (nextIdx >= 0) {
                    Vec3 nextPos = new Vec3(prisms.get(nextIdx)[0], floorY, prisms.get(nextIdx)[2]);
                    Vec3 step = nextPos.subtract(curPos).multiply(1, 0, 1);
                    Vec3 stepDir = step.lengthSqr() > 1e-4 ? step.normalize() : inDir;
                    guide.channel(curPos, nextPos, 0.44, stepDir, true);
                    inDir = stepDir;
                    curIdx = nextIdx;
                } else {
                    Vec3 outDir = SkillShapeGeometry.refractEquilateralPrism(inDir, curRaw[3]);
                    guide.channel(curPos, curPos.add(outDir.scale(exitLen)), 0.44, outDir, true);
                    break;
                }
            }
        }

        private void mobility(Vec3 origin, double distance) {
            projection.mobility(origin.add(0, .048, 0), Math.clamp(distance, 0, 32),
                    ClientControl.allowsCast() && !ClientControl.locksMove());
        }
        private boolean witherPreview(Player player, JsonObject area, Vec3 look) {
            var projectile=ClientRoster.object(area,"projectile");
            String preset=ClientRoster.string(projectile,"originPreset","");
            if(!preset.equals("wither_center") && !preset.equals("wither_heads"))return false;
            double ticks=MatchClient.gameTime(level.getGameTime());
            int remaining=statusRemainingTicks(player.getId(),WitherCastOrigins.CHORUS);
            double formation=remaining>0 ? WitherCastOrigins.intro(WitherCastOrigins.CHORUS_TICKS-remaining) : 0;
            HeroHover hover=HeroHover.read(ClientRoster.hero("wither"));
            boolean hovering=hover.enabled() && (hover.requiredBuff().isEmpty() || hasStatus(player.getId(),hover.requiredBuff()))
                    && (hover.disabledBuff().isEmpty() || !hasStatus(player.getId(),hover.disabledBuff()));
            double lift=hovering ? WitherCastOrigins.hover(hover,ticks,player.getId()) : 0;
            Vec3 facing=look.multiply(1,0,1);
            if(facing.lengthSqr()<.000001)facing=Vec3.directionFromRotation(0,player.getYRot());
            else facing=facing.normalize();
            var starts=WitherCastOrigins.worldOrigins(player.position(),facing,ticks,formation,lift,preset);
            Vec3 reference=starts.get(starts.size()==3 ? 1 : 0);
            double pathLimit=ClientRoster.number(area,"speed",.7)*Math.max(1,ClientRoster.number(area,"duration",21)-1);
            Vec3 desired=WitherCastOrigins.convergeEndpoint(reference,facing,ClientRoster.number(area,"range",10.0),starts,pathLimit);
            Vec3 end=clip(player,reference,desired).getLocation();
            projection.sightFrom(null);
            // #17a Align floor-projected aiming lane origin with Wither's hovering 3D skull under angled MOBA camera!
            Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().position();
            double floorY = player.getY();
            for(Vec3 start:starts) {
                if(clip(player,player.getEyePosition(),start).getType()!=HitResult.Type.MISS)continue;
                Vec3 finish=clip(player,start,end).getLocation();
                Vec3 visualStart = start.add(facing.scale(0.32));
                if (MobaCamera.active() && camPos.y > visualStart.y + 0.5 && visualStart.y > floorY + 0.05) {
                    double rayT = (floorY - camPos.y) / (visualStart.y - camPos.y);
                    Vec3 groundProj = camPos.add(visualStart.subtract(camPos).scale(rayT));
                    Vec3 shift = new Vec3(groundProj.x - start.x, 0, groundProj.z - start.z);
                    if (shift.horizontalDistance() > 1.75) shift = shift.normalize().scale(1.75);
                    visualStart = new Vec3(start.x + shift.x, start.y, start.z + shift.z);
                }
                Vec3 laneDir = horizontal(finish.subtract(visualStart));
                if (laneDir.lengthSqr() < 1e-4) laneDir = facing;
                lane(visualStart,finish,ClientRoster.number(area,"radius",.28),laneDir);
            }
            return true;
        }
        private Vec3 travelEnd(Player player, JsonObject area, Vec3 from, Vec3 to) {
            if (ClientRoster.string(area, "obstacle", "stop").equals("ignore")) return to;
            double height = ClientRoster.number(area, "originHeight", -1) < 0 ? .5 : 0;
            return clip(player, from.add(0,height,0), to.add(0,height,0)).getLocation().add(0,-height,0);
        }
        private void lane(Vec3 from, Vec3 to, double radius, Vec3 heading) {
            if (projection != null) {
                projection.channel(from, to, radius, heading, true);
                return;
            }
            Vec3 side=new Vec3(-heading.z,0,heading.x).scale(radius);
            line(from,to,true);
            line(from.add(side),to.add(side),false);
            line(from.subtract(side),to.subtract(side),false);
        }
        void preview(Player player, int slot) {
            var client = Minecraft.getInstance();
            if (slot < 2 || slot > 5 || !SkeletonClient.active() || !player.isAlive() || player.isSpectator()
                    || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return;
            if (ClientRoster.hero(SkeletonClient.hero()).size()>0) {
                String hero = SkeletonClient.hero();
                String skillId = ClientRoster.skillId(hero, slot, true);
                JsonObject skill = ClientRoster.skill(hero, skillId);
                boolean projected = MobaCamera.active();
                long tick = MatchClient.gameTime(level.getGameTime());
                long minGuideStep = projected ? 1L : Math.max(1L, EngineClock.scale(level) / 2L);
                Vec3 curPos = player.position();
                Vec3 curDir = projected ? SkeletonClient.previewDirection() : player.getLookAngle();
                int charge = SkeletonClient.previewChargeTicks();
                boolean poseUnchanged = skillGuide != null && skillGuide.skill == skill && skillGuide.projected == projected
                        && skillGuide.chargeTicks == charge
                        && curPos.distanceToSqr(skillGuide.pos) < 0.0004
                        && curDir.normalize().dot(skillGuide.dir) > 0.99995
                        && tick - skillGuide.tick < 10L * EngineClock.scale(level);
                if (!poseUnchanged && (skillGuide == null || tick - skillGuide.tick >= minGuideStep
                        || skillGuide.skill != skill || skillGuide.projected != projected)) {
                    previewHero = hero;
                    previewSkillId = skillId;
                    projection = new GroundSkillGuide(level, player, projected, false);
                    genericPreview(player, slot, skill);
                    skillGuide = new GuideCache(tick, skill, projected, curPos,
                            curDir.lengthSqr() > 1e-6 ? curDir.normalize() : new Vec3(0, 0, 1),
                            charge, projection.geometry());
                    projection = null;
                }
                if (skillGuide.skill == skill && skillGuide.projected == projected) guides.addAll(skillGuide.quads);
                return;
            }
            Vec3 base = player.getPosition(partial), look = player.getViewVector(partial);
            if (slot == 2) {
                Vec3 from = base.add(0,1.25,0), to = clip(player,from,from.add(look.scale(8))).getLocation();
                Vec3 side = new Vec3(look.z,0,-look.x).normalize().scale(.8);
                line(from,to,true);
                line(from.add(side),to.add(side),false);
                line(from.subtract(side),to.subtract(side),false);
            } else if (slot == 3) {
                double yaw = Math.toRadians(player.getYRot());
                Vec3 from = base.add(0,.16,0);
                var state = SkeletonClient.state();
                double rank = state == null ? 1 : Math.max(1,state.w());
                // Show the takeoff impulse. The landing spot depends on terrain and mid-air movement.
                Vec3 to = from.add(new Vec3(Math.sin(yaw),.13,-Math.cos(yaw)).scale(2.5+rank*.25));
                line(from,clip(player,from,to).getLocation(), true);
            } else if (slot == 4) {
                ring(Mesh.RING,base.add(0,.06,0),.68f);
            } else {
                Vec3 from = player.getEyePosition(partial), to = from.add(look.scale(12));
                HitResult hit = clip(player,from,to);
                if (hit.getType() != HitResult.Type.MISS) to = hit.getLocation().subtract(look.scale(.02));
                var ground = level.clip(new ClipContext(to,to.add(0,-8,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
                if (ground.getType() != HitResult.Type.MISS && ground.getDirection() == Direction.UP)
                    zone(Mesh.RING,ground.getLocation().add(0,.035,0));
            }
        }
        void zone(Mesh mesh, Vec3 center) {
            ring(mesh,center,3.4f);
            ring(mesh,center,2);
            ring(mesh,center,.65f);
        }
        void semanticRegion(ClientRegions.Sample sample) {
            effectOwner = sample.actor();
            if ("zombified_piglin".equals(sample.hero()) && "warrant".equals(sample.skill())) {
                Entity caster = level.getEntity(sample.actor());
                Vec3 hub = caster != null ? caster.getPosition(partial) : sample.center();
                if (CombatVisibility.region(Minecraft.getInstance(), hub)) {
                    float r = (float) ClientRoster.number(sample.area(), "radius", 3.5);
                    float fade = (float) Math.clamp(sample.remaining() / 5.0, 0.18, 1.0);
                    float ageTicks = (float) sample.age();
                    String swordModel = ClientRoster.weaponSelector("zombified_piglin", true, -1);
                    // 6 tangible 3D Golden Swords whirling horizontally in a ferocious blade storm!
                    for (int i = 0; i < 6; i++) {
                        double ang = -ageTicks * 0.46 + i * (Math.TAU / 6.0);
                        double orbitR = r * ((i & 1) == 0 ? 0.78 : 0.60) * (0.65 + 0.35 * fade);
                        double bobY = 0.88 + ((i & 1) * 0.20) + 0.08 * Math.sin(ageTicks * 0.35 + i);
                        Vec3 swordPos = hub.add(Math.cos(ang) * orbitR, bobY, Math.sin(ang) * orbitR);
                        // Orient sword flat in horizontal plane with blade slicing tangentially along -ang spin!
                        Quaternionf q = new Quaternionf()
                                .rotateY((float) (-ang + Math.PI * 0.5))
                                .rotateX((float) (Math.PI * 0.5))
                                .rotateZ(-0.62f);
                        float sc = 1.18f * fade;
                        piece(swordModel, swordPos, q, sc, sc, sc);
                    }
                }
            }
            cast(sample.hero(), sample.skill(), sample.center(), sample.direction(), (float)sample.age(),
                    sample.remaining(), CastSource.REGION, sample.definition());
        }
        void semanticObject(ClientObjects.Sample sample) {
            if (!CombatVisibility.region(Minecraft.getInstance(), sample.center())) return;
            if (NativeSkillScenes.hasObject(sample.kind())) return;
            effectOwner = sample.actor();
            boolean pad = sample.kind().equals("pad");
            float scale = pad ? 1.8f : sample.kind().contains("blob") ? .45f : .72f;
            piece(V6SkillArt.object(sample.kind()), sample.center(), pad ? new Quaternionf()
                    : facing(sample.direction()).rotateY((float)sample.age() * .12f), scale, pad ? .55f : scale, scale);
        }
        void effect(Timed t, float age) {
            effectOwner = t.fx.owner();
            float duration = (float) EngineClock.engineTicksToLegacy(t.fx.duration(), level);
            Vec3 pos = t.origin;
            Entity owner = level.getEntity(t.fx.owner());
            if (attached(t.kind)) {
                if (owner instanceof LivingEntity living && !CombatVisibility.feedback(Minecraft.getInstance(), living)) return;
            } else if (!CombatVisibility.region(Minecraft.getInstance(), pos)) return;
            Vec3 feet = owner == null ? pos : owner.getPosition(partial);
            if(t.kind.startsWith("zone:")) {
                String[] tag=t.kind.split(":",3);
                var skill=tag.length==3?ClientRoster.parseHeroSkill(tag[2]):null;
                if(skill==null) return;
                float blend=(float)Math.clamp((MatchClient.gameTime(level.getGameTime())-t.updated+partial)/2,0,1);
                cast(skill.hero(),skill.skill(),t.previous.lerp(pos,blend),t.direction,age,
                        (float) EngineClock.engineTicksToLegacy(t.fx.duration() - (MatchClient.gameTime(level.getGameTime()) - t.updated + partial), level), CastSource.LEGACY_ZONE);
                return;
            }
            if(t.kind.startsWith("object:")) {
                String[] tag=t.kind.split(":",3);
                if(tag.length!=3) return;
                if (NativeSkillScenes.hasObject(tag[1])) return;
                float blend=(float)Math.clamp((MatchClient.gameTime(level.getGameTime())-t.updated+partial)/2,0,1);
                boolean pad=tag[1].equals("pad");
                float scale=pad?1.8f:tag[1].contains("blob")?.45f:.72f;
                piece(V6SkillArt.object(tag[1]),t.previous.lerp(pos,blend),pad?new Quaternionf():facing(t.direction).rotateY(age*.12f),scale,pad?.55f:scale,scale);
                return;
            }
            if (t.kind.startsWith("summon:")) {
                if (owner == null || !owner.isAlive()) return;
                String hero = t.kind.substring("summon:".length());
                if (!V6SkillArt.summon(hero)) return;
                float width = Math.max(.52f, owner.getBbWidth());
                float scale = width * (1.1f + .27f * Math.max(0, 1 - age / 8));
                piece("fx/v6/" + hero + "/summon", feet.add(0, .09, 0), Axis.YP.rotation(age * .055f), scale, .6f, scale);
                return;
            }
            if(t.kind.startsWith("status:")) {
                if (t.fx.authoredStatus() || NativeSkillScenes.hasAttached(t.kind)) return;
                if(owner==null || !owner.isAlive()) return;
                String requested=t.kind.substring("status:".length());
                // Poison droplets on the actual fangs replace the generic orbiting status mesh.
                if ("cave_spider_fang".equals(requested) && SkillGpuRenderer.available()) return;
                if (NativeSkillScenes.privateStackStatus(requested) && (owner == Minecraft.getInstance().player
                        || dev.mobarena.fullmod.client.ClientStatusCounts.privateCount(owner.getId(), requested) <= 0)) return;
                String id=ClientRoster.statusModel(requested)?requested:"mark";
                var status=dev.mobarena.fullmod.data.ArenaCatalog.clientSnapshot().buffs().get(requested);
                String mechanic=ClientRoster.string(status,"mechanic","");
                if ("form".equals(ClientRoster.string(status, "kind", "")) || mechanic.equals("invisible") || mechanic.equals("camouflage")) return;
                boolean fixed=List.of("root","grounded","grab","tether","silence","stun","sleep","suppression").contains(mechanic);
                Quaternionf rotation = fixed ? Axis.YP.rotationDegrees(180 - owner.getYRot())
                        : Axis.YP.rotation(age * .045f + (requested.hashCode() & 31) * .2f);
                String placement = V6SkillArt.statusPlacement(requested);
                if (!placement.isEmpty()) {
                    float height = owner.getBbHeight(), width = Math.max(.6f, owner.getBbWidth());
                    double lift = switch (placement) { case "ground" -> .045; case "head" -> height + .85; default -> height * .45; };
                    float scale = width * (placement.equals("ground") ? .65f : 1.0f);
                    piece("fx/v6/status/" + ClientRoster.assetKey(requested), feet.add(0, lift, 0), rotation,
                            scale, placement.equals("ground") ? .5f : scale, scale);
                } else piece("fx/status/" + ClientRoster.assetKey(id), feet.add(0, .85, 0), rotation, .8f, .8f, .8f);
                return;
            }
            if(t.kind.startsWith("skill:")) {
                var skill=ClientRoster.parseHeroSkill(t.kind.substring("skill:".length()));
                if(skill==null) return;
                var runtime = t.serial < 0 ? null : ClientRegions.release(t.fx.owner(), t.serial);
                JsonObject definition = runtime == null ? ClientRoster.skill(skill.hero(),skill.skill()) : runtime.definition();
                JsonObject area=ClientRoster.object(definition,"area");
                if(area.isEmpty() || age < 8)
                    cast(skill.hero(),skill.skill(),runtime == null ? pos : runtime.center(),
                            runtime == null ? t.direction : runtime.direction(), age, duration - age, CastSource.CUE, definition);
                return;
            }
            if (t.kind.startsWith("skill_impact:")) {
                String hero = t.kind.substring("skill_impact:".length());
                float progress = Math.clamp(age / Math.max(0.5f, Math.min(8f, duration)), 0, 1);
                if (progress >= 1) return;
                for (int i = 0; i < 4; i++) {
                    double angle = i * Math.PI / 2 + (t.serial & 7) * .26;
                    double reach = .12 + progress * .74;
                    Vec3 at = pos.add(Math.cos(angle) * reach, progress * (.65 - progress * .45), Math.sin(angle) * reach);
                    float size = (1 - progress) * 1.15f;
                    piece("fx/v6/" + hero + "/chip", at, Axis.YP.rotation((float)angle + age * .25f), size, size, size);
                }
                return;
            }
            if (t.kind.startsWith("skill_finish:")) {
                var skill = ClientRoster.parseHeroSkill(t.kind.substring("skill_finish:".length()));
                if (skill == null) return;
                JsonObject rule = ClientRoster.object(ClientRoster.skill(skill.hero(), skill.skill()), "travel");
                JsonObject style = V6SkillArt.profile(skill.hero(), skill.skill());
                String selector = ClientRoster.string(style, "terminal", "");
                if (selector.isEmpty()) return;
                float radius = (float)ClientRoster.number(rule, "finishRadius", 0);
                float rise = Math.clamp(Math.min((age + 1) / 3, (duration - age) / 5), .08f, 1);
                piece(selector, pos.add(0, .035, 0), facing(horizontal(t.direction)), radius * 1.88f, rise, radius * 1.88f);
                return;
            }
            if (t.kind.startsWith("skill_windup:")) {
                if (owner == null || !owner.isAlive() || owner.isInvisible() || duration < 3) return;
                String hero = t.kind.substring("skill_windup:".length());
                float charge = Math.clamp(age / Math.max(1f, duration), 0, 1);
                for (int i = 0; i < 3; i++) {
                    double angle = age * .15 + i * Math.PI * 2 / 3;
                    double radius = .62 - charge * .30;
                    Vec3 at = feet.add(Math.cos(angle) * radius, owner.getBbHeight() * (.45 + charge * .22), Math.sin(angle) * radius);
                    float size = .53f + charge * .28f;
                    piece("fx/v6/" + hero + "/chip", at, Axis.YP.rotation((float)angle), size, size, size);
                }
                return;
            }
            if (t.kind.startsWith("visual:")) {
                if (NativeSkillScenes.hasAttached(t.kind)) return;
                JsonObject visual = V6SkillArt.visual(t.kind.substring("visual:".length()));
                String selector = ClientRoster.string(visual, "selector", "");
                if (selector.isEmpty()) return;
                boolean onGround = ClientRoster.flag(visual, "grounded");
                float progress = Math.clamp(age / Math.max(1f, duration), 0, 1);
                float fade = Math.min(1, (1 - progress) * 3);
                float scale = (.6f + progress * 1.15f) * fade;
                Quaternionf rotation = facing(horizontal(t.direction));
                if (ClientRoster.string(visual, "motion", "").equals("orbit")) rotation.rotateY(age * .13f);
                piece(selector, onGround ? pos.add(0, .045, 0) : pos.add(0, .60 + progress * .38, 0),
                        rotation, scale, (onGround ? .72f : scale) * fade, scale);
                return;
            }
            if(t.kind.startsWith("basic:")) {
                var basic=ClientRoster.parseBasic(t.kind);
                if (t.lock != null) {
                    JsonObject weapon=ClientRoster.object(ClientRoster.hero(basic.hero()),"weapon");
                    double speed=ClientRoster.number(weapon,"projectileSpeed",3);
                    Vec3 at = basicPosition(t,level,partial,age,speed);
                    if (!CombatVisibility.region(Minecraft.getInstance(), at)) return;
                    Vec3 direction = t.lock.direction;
                    if (basic.hero().equals("guardian") && RosterVfx.enabled(basic.hero())) {
                        Entity source=level.getEntity(t.fx.owner());
                        if (!(source instanceof LivingEntity living) || !CombatVisibility.entity(Minecraft.getInstance(),living)) return;
                        Vec3 eye=SocketOrigins.resolve(source,"visual:v23_guardian_laser",partial,source.getEyePosition(partial));
                        RosterVfx.eyeBeam(t.fx.owner(),eye,at,(float)(t.lock.lastAge/20));
                        return;
                    }
                    if (RosterVfx.enabled(basic.hero()))
                        RosterVfx.missile(basic.hero(), t.fx.owner(), at, direction,
                                (float)t.lock.distanceFlown, (float)(t.lock.lastAge / 20));
                    if (basic.hero().equals("guardian")) {
                        // Guardian basic attack renders as a razor-thin eye laser beam in basicShadows(), never a flying shard item!
                        return;
                    }
                    if (basic.hero().equals("ender_dragon")) {
                        piece("fx/cast/ender_dragon/crystal", at, facing(direction).rotateZ((float)(age * .68)),
                                .37f, .37f, .37f);
                    } else piece(ClientRoster.projectileSelector(basic.hero(),basic.charged()),at,facing(direction),1,1,1);
                }
                return;
            }
            if(t.kind.startsWith("hit:") || t.kind.startsWith("crit:")) {
                String hero=t.kind.substring(t.kind.indexOf(':')+1);
                float size=.24f+.15f*age/Math.max(1f,duration);
                if(t.kind.startsWith("crit:")) size*=1.6f;
                piece(ClientRoster.weaponSelector(hero,true,-1),pos,Axis.YP.rotation(age*.2f),size,size,size);
                return;
            }
            switch (t.kind) {
                case "q_out", "q_back" -> {
                    Vec3 at = pos.add(t.direction.scale(.8 * age));
                    Quaternionf spin = facing(t.direction).rotateZ(.16f).rotateY(age*.72f);
                    piece(Mesh.BOOMERANG,at,spin,.96f,.96f,.96f);
                }
                case "basic" -> piece(Mesh.ARROW,pos.add(t.direction.scale(Math.min(dev.mobarena.fullmod.HeroRoster.SKELETON.attackRange(),age*3))),
                        facing(t.direction),1.15f,1.15f,1.15f);
                case "w" -> {
                    if (age < 8) piece(Mesh.KICK,pos.add(0,.29,0),facing(t.direction),1.3f,1,1);
                }
                case "ward" -> ring(Mesh.WARD,feet.add(0,.09,0),t.fx.kind().equals("e")?.67f:.6f);
                case "e" -> {
                    for (int i=0;i<3;i++) {
                        double theta=age*.095+i*Math.PI*2/3;
                        var at=feet.add(Math.cos(theta)*.64,.78+.10*Math.sin(theta*2),Math.sin(theta)*.64);
                        piece(Mesh.DRAW,at,Axis.YP.rotation((float)-theta),.5f,.60f,.5f);
                    }
                }
                case "r_warn" -> zone(Mesh.TELEGRAPH,pos.add(0,.025,0));
                case "r" -> {
                    palisade(pos, 3.4f, 2f, .65f, age, duration - age);
                }
                case "stride" -> {
                    var ring = .67f+.1f*(float)Math.sin(age*.36);
                    ring(Mesh.STRIDE,feet.add(0,.14,0),ring+.08f);
                }
                case "hit" -> {
                    float scale=.32f+.38f*age/Math.max(1f,duration);
                    piece(Mesh.KICK,pos,Axis.YP.rotation(age*.3f),scale,scale,scale);
                }
            }
        }
        private void palisade(Vec3 center, float outer, float inner, float core, float activeAge, float remaining) {
            if (activeAge < 0) {
                // The public warning marks the two damaging bands even for late observers.
                Vec3 ground = center.add(0, .025, 0);
                ring(Mesh.RING, ground, outer);
                if (inner > 0) ring(Mesh.RING, ground, inner);
                if (core > 0) ring(Mesh.RING, ground, core);
                return;
            }
            float rise = Math.clamp(Math.min(activeAge / 3, remaining / 5), .04f, 1f);
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(center.add(0, 1, 0)));
            // The authored ring's stake centers are 21 model units from its origin (16 units/block).
            float ringScale = (outer + inner) * .5f * 16f / 21f;
            piece(Mesh.STAKES, center, new Quaternionf(), ringScale, 1.55f * rise, ringScale, light);
            if (core > 0) {
                // The central plinth is 15 model units wide; its base shares the ring's ground anchor.
                float coreScale = core * 2f * 16f / 15f;
                piece(Mesh.CORE, center, new Quaternionf(), coreScale, 1.70f * rise, coreScale, light);
            }
        }
        private void cast(String hero,String skill,Vec3 center,Vec3 direction,float age,float remaining,CastSource source) {
            cast(hero, skill, center, direction, age, remaining, source, ClientRoster.skill(hero, skill));
        }
        private void cast(String hero,String skill,Vec3 center,Vec3 direction,float age,float remaining,CastSource source,
                          JsonObject definition) {
            if ("wither_skeleton".equals(hero)) return;
            if (!CombatVisibility.region(Minecraft.getInstance(), center)) return;
            Vec3 areaCenter = center;
            JsonObject area=ClientRoster.object(definition,"area");
            if (NativeSkillScenes.has(hero, skill, definition)) return;
            if (isPalisade(hero, skill, area)) {
                // START carries the target point and elapsed age. Cast/windup cues play only the actor animation.
                if (source != CastSource.CUE) {
                    float outer = (float) ClientRoster.number(area, "radius", 3.4);
                    palisade(center, outer, (float) ClientRoster.number(area, "innerRadius", outer * .5),
                            (float) ClientRoster.number(area, "centerRadius", 0),
                            age - (float) ClientRoster.number(area, "delay", 0), remaining);
                }
                return;
            }
            if (source != CastSource.CUE) {
                // The field warning follows the configured shape during windup. Manual instant
                // hits have their own short release mesh, including attacks with zero windup.
                age -= (float) ClientRoster.number(area, "delay", 0);
                String trigger = ClientRoster.string(definition, "trigger", "cast");
                if (age < 0 || instantRelease(area) && ("cast".equals(trigger) || "variant".equals(trigger))) return;
            }
            JsonObject profile = V6SkillArt.profile(hero, skill);
            if (profile.isEmpty()) profile = ClientRoster.castProfile(hero, skill);
            String motion=ClientRoster.string(profile,"motion","pulse");
            float x=1,y=1,z=1;
            if(profile.has("scale")) {
                var scale=profile.getAsJsonArray("scale");
                if(scale.size()==3) {x=scale.get(0).getAsFloat();y=scale.get(1).getAsFloat();z=scale.get(2).getAsFloat();}
            }
            float rise=Math.max(.06f,Math.min(1,age/4));
            String anchor = ClientRoster.string(area, "anchor", "fixed");
            boolean projectile = anchor.equals("projectile"), mobile = projectile || anchor.equals("path");
            boolean grounded = !mobile && (anchor.equals("ground")
                    || !area.has("originHeight") && ClientRoster.flag(profile, "grounded"));
            Vec3 forward = projectile ? direction.normalize() : SkillShapeGeometry.footprintHeading(area, horizontal(direction));
            Quaternionf rotation=facing(forward);
            switch(motion) {
                case "rise"->{y*=rise;}
                case "orbit"->rotation.rotateY(age*.45f);
                case "wing"->rotation.rotateZ((float)Math.sin(age*.19)*.22f);
                case "coil"->rotation.rotateY(age*.15f);
                case "shatter"->{float pulse=1+.14f*(float)Math.sin(age*.45);x*=pulse;z*=pulse;}
                case "bloom"->{x*=rise;z*=rise;}
                case "thrust"->{z*=.78f+.22f*rise;}
                default->{float pulse=.94f+.06f*(float)Math.sin(age*.22);x*=pulse;y*=pulse;z*=pulse;}
            }
            float radius = (float) ClientRoster.number(area, "radius", 1);
            float span = mobile ? Math.clamp(radius * 1.6f, .85f, 2.5f)
                    : grounded && !area.isEmpty() ? Math.clamp(radius * 1.8f, 1.3f, 8f) : 1.35f;
            if (hero.equals("skeleton") && skill.equals("shaft")) span *= .75f;
            x *= span; z *= span; y *= grounded ? 1.15f : span;
            String shape = ClientRoster.string(area, "shape", "");
            float length = (float) ClientRoster.number(area, "length", 0);
            var bounds = profile.getAsJsonArray("bounds");
            String selector = ClientRoster.string(definition, "itemModel", ClientRoster.string(profile, "selector", ""));
            if (selector.isEmpty() && ClientRoster.castModel(hero, skill))
                selector = "fx/cast/" + ClientRoster.assetKey(hero) + "/" + ClientRoster.assetKey(skill);
            if (shape.equals("ring") && ClientRoster.flag(profile, "ringPiece") && !definition.has("itemModel")) {
                float inner = (float) ClientRoster.number(area, "innerRadius", radius * .5);
                float core = (float) ClientRoster.number(area, "centerRadius", 0);
                ringModels(selector, center, radius, inner, core, y, rise, remaining);
                return;
            }
            int copies = 1;
            Vec3 step = Vec3.ZERO;
            double lift = ClientRoster.number(profile, "lift", 0);
            if (bounds != null && bounds.size() == 6) {
                float x0 = bounds.get(0).getAsFloat(), z0 = bounds.get(2).getAsFloat();
                float x1 = bounds.get(3).getAsFloat(), z1 = bounds.get(5).getAsFloat();
                float extent = Math.max(Math.max(-x0, x1), Math.max(-z0, z1));
                if ((shape.equals("ring") || shape.equals("cross")) && extent > .01f) {
                    // Keep the authored open center/corners at the actual terrain footprint.
                    x = z = (shape.equals("cross") ? length : radius) / extent;
                    rotation = facing(forward);
                } else if ((shape.equals("line") || shape.equals("box")) && length > 0 && z1 > z0 && x1 > x0) {
                    // Tile down a long line/box so hands, arrows and sonic ribs retain their aspect ratio.
                    x = (float)ClientRoster.number(area, "width", 2 * radius) / (x1 - x0);
                    copies = Math.clamp((int) Math.ceil(length / Math.max(.8f, (z1-z0)*x)), 1, 8);
                    z = Math.min(length / copies / (z1 - z0), Math.max(x * 1.8f, 0.5f));
                    step = forward.scale(length / copies);
                    center = center.add(forward.scale(-z0 * z));
                    rotation = facing(forward);
                } else if (shape.equals("cone") && length > 0 && x1 > x0 && z1 > z0) {
                    double angle = Math.toRadians(ClientRoster.number(area, "angle", 70) * .5);
                    float middle = length * .64f;
                    x = Math.min(x * 2.5f, middle * (float)Math.sin(angle) * 1.48f / (x1 - x0));
                    z = length * .42f / (z1 - z0);
                    center = center.add(forward.scale(middle - .5 * (z1 + z0) * z));
                } else if (shape.equals("sphere") && grounded && source != CastSource.CUE && extent > .01f) {
                    // The 3D silhouette stays inside the actual field circumference.
                    x = z = radius * .85f / extent;
                }
                if (!area.has("originHeight") && !mobile) {
                    lift += area.isEmpty() && !grounded ? 1.1 : .035 - bounds.get(1).getAsFloat() * y;
                }
            }
            center = center.add(0, lift, 0);
            if (!selector.isEmpty()) for (int i = 0; i < copies; i++)
                piece(selector, center.add(step.scale(i)), rotation, x, y, z);
            if(source == CastSource.LEGACY_ZONE) outline(area,areaCenter,direction);
        }

        private void ringModels(String selector, Vec3 center, float outer, float inner, float core, float height,
                                float rise, float remaining) {
            float radius = (outer + inner) * .5f;
            float swell = Math.clamp(Math.min(rise, (remaining + .1f) / 4), .15f, 1);
            float depth = Math.min(1.55f, Math.max(.16f, outer - inner) * 2.2f);
            float tangential = Math.clamp(radius * .72f, .58f, 1.9f);
            int count = Math.clamp((int)Math.ceil(radius * 4), 6, 16);
            for (int i = 0; i < count; i++) {
                double angle = Math.PI * 2 * i / count;
                Vec3 at = center.add(Math.sin(angle) * radius, .04, Math.cos(angle) * radius);
                piece(selector, at, Axis.YP.rotation((float)angle), tangential, height * swell, depth);
            }
            if (core > 0) piece(selector, center.add(0, .045, 0), new Quaternionf(), core * 2, height * swell, core * 2);
        }
    }
}
