package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.MotionAnimBridge;
import dev.mobarena.fullmod.client.PlayerActions;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.LayeredAnimator;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Real-time 60+ FPS skeletal-socket melee basic-attack & weapon trail renderer.
 *
 * <p>Replaces fake pre-baked spinning floor discs with authentic LoL-grade bone-following arcs
 * sampled directly from {@link RigSocketRegistry} across four melee archetypes:</p>
 * <ul>
 *   <li><b>Blade / Axe / Scythe / Halberd</b>: {@code WEAPON_BASE -> WEAPON_TIP} swept edge ribbon.</li>
 *   <li><b>Spear / Trident Thrust</b> ({@code drowned}, {@code camel_husk}, {@code zombie_nautilus}):
 *       tight forward spearhead wake tracking {@code WEAPON_TIP} straight along the thrust axis (zero spinning claw rings).</li>
 *   <li><b>Unarmed Fist / Claw / Gauntlet</b> ({@code zombie}, {@code iron_golem}, {@code enderman}, {@code warden}, etc.):
 *       automatically locks onto whichever hand ({@code LEFT_HAND} or {@code RIGHT_HAND}) is actively swinging!</li>
 *   <li><b>Fang / Tusk / Jaw Bite</b> ({@code spider}, {@code cave_spider}, {@code hoglin}, {@code zoglin}, etc.):
 *       twin chelicerae/tusk bite arcs snapping inward from {@code LEFT_FANG} & {@code RIGHT_FANG} / {@code MOUTH}.</li>
 * </ul>
 */
public final class DynamicWeaponTrail {
    public static final int MAX_SAMPLES = 15;
    public static final double LIFETIME_MS = 145.0;
    private static final long LIFETIME_NANOS = (long) (LIFETIME_MS * 1_000_000.0);
    private static final int SUBDIVISIONS = 4;
    private static final int MAX_TRACKED_ACTORS = 192;
    private static final int SECONDARY_FANG_MASK = 0x4000_0000;
    private static final double MIN_SAMPLE_DIST_SQ = 0.000225; // 1.5cm tip motion threshold
    private static final long MIN_SAMPLE_INTERVAL_NANOS = 7_000_000L; // ~140Hz cap

    private enum MeleeMode { NONE, BLADE, THRUST, FIST, FANGS }

    private record Sample(Vec3 base, Vec3 tip, long timeNanos, int coreRgb, int rimRgb, float width) {}

    private static final class TrailBuffer {
        final ArrayDeque<Sample> samples = new ArrayDeque<>(MAX_SAMPLES);
        long lastTouchedNanos;
        boolean wasActive;
    }

    private static final class HandTracker {
        Vec3 prevLeft;
        Vec3 prevRight;
        long lastNanos;
        boolean useLeftHand;
        boolean handLockedForSwing;
    }

    private static final Map<Integer, TrailBuffer> TRAILS = new LinkedHashMap<>();
    private static final Map<Integer, HandTracker> HAND_TRACKERS = new HashMap<>();

    private DynamicWeaponTrail() {}

    public static void recordSample(int trailKey, Vec3 base, Vec3 tip, long nowNanos,
                                    int coreRgb, int rimRgb, float width) {
        if (MatchClient.paused() || base == null || tip == null || !Double.isFinite(base.x) || !Double.isFinite(tip.x)) return;
        TrailBuffer buf = TRAILS.get(trailKey);
        if (buf == null) {
            if (TRAILS.size() >= MAX_TRACKED_ACTORS) {
                TRAILS.remove(TRAILS.keySet().iterator().next());
            }
            buf = new TrailBuffer();
            TRAILS.put(trailKey, buf);
        }
        buf.lastTouchedNanos = nowNanos;
        buf.wasActive = true;
        Sample last = buf.samples.peekLast();
        if (last != null) {
            double distSq = last.tip.distanceToSqr(tip);
            long dt = nowNanos - last.timeNanos;
            if (distSq < MIN_SAMPLE_DIST_SQ && dt < MIN_SAMPLE_INTERVAL_NANOS) {
                return;
            }
            if (distSq > 25.0) {
                buf.samples.clear();
            }
        }
        buf.samples.addLast(new Sample(base, tip, nowNanos, coreRgb & 0x00FFFFFF, rimRgb & 0x00FFFFFF,
                Math.clamp(width, 0.30F, 2.2F)));
        while (buf.samples.size() > MAX_SAMPLES) {
            buf.samples.removeFirst();
        }
    }

    private static void prepareBufferForSwing(int trailKey, long nowNanos) {
        TrailBuffer existing = TRAILS.get(trailKey);
        if (existing != null && !existing.wasActive && !existing.samples.isEmpty()) {
            long gap = nowNanos - existing.samples.peekLast().timeNanos;
            if (gap > 32_000_000L) existing.samples.clear();
        }
    }

    private static void markInactive(int actorId) {
        TrailBuffer primary = TRAILS.get(actorId);
        if (primary != null) primary.wasActive = false;
        TrailBuffer secondary = TRAILS.get(actorId ^ SECONDARY_FANG_MASK);
        if (secondary != null) secondary.wasActive = false;
        HandTracker ht = HAND_TRACKERS.get(actorId);
        if (ht != null) ht.handLockedForSwing = false;
    }

    public static void render(GpuSkillFx.Geometry geometry, float partial) {
        render(geometry, GpuSkillFx.visualTimeNanos(), partial);
    }

    public static void render(GpuSkillFx.Geometry geometry, long nowNanos, float partial) {
        if (geometry == null || geometry.quads.size() >= geometry.limit) return;
        var client = Minecraft.getInstance();
        if (client.level == null) return;

        var heroes = HeroAppearance.all();
        Set<Integer> sampledThisFrame = new HashSet<>();

        // 1. Sample active melee swings across all visible non-benchmark melee heroes
        for (var entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity actor) || !actor.isAlive() || actor.isSpectator()) continue;
            int actorId = actor.getId();
            if (actor.position().distanceToSqr(geometry.eye) > 56 * 56 || !CombatVisibility.entity(client, actor)) {
                TRAILS.remove(actorId);
                TRAILS.remove(actorId ^ SECONDARY_FANG_MASK);
                HAND_TRACKERS.remove(actorId);
                continue;
            }
            String hero = heroes.get(actorId);
            if (hero == null) continue;
            MeleeMode mode = meleeMode(hero);
            if (mode == MeleeMode.NONE) continue;

            // Keep continuous hand velocity tracking up-to-date for fist/claw brawlers even between swings
            Vec3 lh = (mode == MeleeMode.FIST) ? RigSocketRegistry.position(actorId, RigSocketRegistry.LEFT_HAND, partial) : null;
            Vec3 rh = (mode == MeleeMode.FIST) ? RigSocketRegistry.position(actorId, RigSocketRegistry.RIGHT_HAND, partial) : null;
            HandTracker ht = null;
            double leftMoveSq = 0.0, rightMoveSq = 0.0;
            if (mode == MeleeMode.FIST) {
                ht = HAND_TRACKERS.computeIfAbsent(actorId, ignored -> new HandTracker());
                if (ht.prevLeft != null && lh != null && nowNanos - ht.lastNanos < 120_000_000L) {
                    leftMoveSq = lh.distanceToSqr(ht.prevLeft);
                }
                if (ht.prevRight != null && rh != null && nowNanos - ht.lastNanos < 120_000_000L) {
                    rightMoveSq = rh.distanceToSqr(ht.prevRight);
                }
                if (lh != null) ht.prevLeft = lh;
                if (rh != null) ht.prevRight = rh;
                ht.lastNanos = nowNanos;
            }

            // Determine whether the actor is currently in an active basic-attack or melee-skill strike window
            boolean swinging = false;
            float widthScale = 0.85F;
            int[] palette = heroBladeColors(hero);

            LayeredAnimator anim = ActorAnimatorStore.all().get(actorId);
            if (anim != null && anim.weaponTrail().active) {
                swinging = true;
                LayeredAnimator.WeaponTrailState st = anim.weaponTrail();
                if ((st.coreRgb & 0xFFFFFF) != 0) palette = new int[]{st.coreRgb, st.rimRgb};
                widthScale = Math.clamp(st.width * 0.85F, 0.45F, 1.35F);
            }
            if (!swinging && MotionAnimBridge.isWeaponTrailActive(actorId)) {
                swinging = true;
                widthScale = Math.clamp(MotionAnimBridge.weaponTrailWidth(actorId) * 0.85F, 0.45F, 1.35F);
            }
            if (!swinging) {
                var basic = PlayerActions.basicView(actorId);
                if (basic != null && basic.authoredPhase() >= 0.14F && basic.authoredPhase() <= 0.78F) {
                    swinging = true;
                } else if (mode == MeleeMode.BLADE || mode == MeleeMode.THRUST) {
                    var action = PlayerActions.actionView(actorId);
                    if (action != null && action.phase() >= 0.16F && action.phase() <= 0.76F && isWeaponSkillSwing(hero, action.skill())) {
                        swinging = true;
                        widthScale = 1.05F;
                    }
                }
            }

            if (!swinging) {
                markInactive(actorId);
                continue;
            }

            switch (mode) {
                case THRUST -> {
                    // Spear / Trident forward jab (Drowned, Camel Husk, Zombie Nautilus):
                    // Track ONLY the spearhead tip wake along its true linear thrust trajectory — zero spinning rings!
                    Vec3 base = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_BASE, partial);
                    Vec3 tip = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_TIP, partial);
                    if (tip == null) tip = RigSocketRegistry.position(actorId, RigSocketRegistry.RIGHT_HAND, partial);
                    if (base == null && tip != null) {
                        Vec3 chest = RigSocketRegistry.position(actorId, RigSocketRegistry.CHEST, partial);
                        if (chest != null) base = chest.lerp(tip, 0.72);
                    }
                    if (base != null && tip != null && base.distanceToSqr(tip) > 0.02) {
                        Vec3 spearNeck = base.lerp(tip, 0.72);
                        prepareBufferForSwing(actorId, nowNanos);
                        recordSample(actorId, spearNeck, tip, nowNanos, palette[0], palette[1], 0.54F);
                        sampledThisFrame.add(actorId);
                    }
                }
                case BLADE -> {
                    Vec3 base = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_BASE, partial);
                    Vec3 tip = RigSocketRegistry.position(actorId, RigSocketRegistry.WEAPON_TIP, partial);
                    if (base != null && tip != null && base.distanceToSqr(tip) >= 0.04) {
                        Vec3 bladeInner = base.lerp(tip, 0.22);
                        prepareBufferForSwing(actorId, nowNanos);
                        recordSample(actorId, bladeInner, tip, nowNanos, palette[0], palette[1], widthScale);
                        sampledThisFrame.add(actorId);
                    }
                }
                case FIST -> {
                    if (lh == null && rh == null) break;
                    if (ht != null && !ht.handLockedForSwing && (leftMoveSq > 0.0001 || rightMoveSq > 0.0001)) {
                        ht.useLeftHand = leftMoveSq > rightMoveSq * 1.15;
                        ht.handLockedForSwing = true;
                    }
                    boolean pickLeft = (ht != null && ht.useLeftHand && lh != null) || rh == null;
                    Vec3 hand = pickLeft ? lh : rh;
                    if (hand == null) break;
                    Vec3 chest = RigSocketRegistry.position(actorId, RigSocketRegistry.CHEST, partial);
                    if (chest == null) chest = actor.getPosition(partial).add(0, actor.getBbHeight() * 0.62, 0);
                    Vec3 armDir = hand.subtract(chest);
                    double len = armDir.length();
                    Vec3 outDir = len > 0.05 ? armDir.scale(1.0 / len) : actor.getViewVector(partial);
                    // Tight gauntlet/claw ribbon right around the striking fist/claws (~0.26m span)
                    Vec3 wristBase = hand.subtract(outDir.scale(0.16));
                    Vec3 knuckleTip = hand.add(outDir.scale(0.12));
                    prepareBufferForSwing(actorId, nowNanos);
                    recordSample(actorId, wristBase, knuckleTip, nowNanos, palette[0], palette[1], 0.68F);
                    sampledThisFrame.add(actorId);
                }
                case FANGS -> {
                    Vec3 lf = RigSocketRegistry.position(actorId, RigSocketRegistry.LEFT_FANG, partial);
                    Vec3 rf = RigSocketRegistry.position(actorId, RigSocketRegistry.RIGHT_FANG, partial);
                    Vec3 mouth = RigSocketRegistry.position(actorId, RigSocketRegistry.MOUTH, partial);
                    if (mouth == null) mouth = RigSocketRegistry.position(actorId, RigSocketRegistry.HEAD, partial);
                    Vec3 look = actor.getViewVector(partial).multiply(1, 0, 1);
                    Vec3 fwd = look.lengthSqr() > 1e-4 ? look.normalize() : new Vec3(0, 0, 1);
                    Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
                    if (mouth == null) {
                        mouth = actor.getPosition(partial).add(fwd.scale(actor.getBbWidth() * 0.48))
                                .add(0, actor.getBbHeight() * 0.48, 0);
                    }
                    var basic = PlayerActions.basicView(actorId);
                    float bitePhase = basic != null ? basic.authoredPhase() : 0.45F;
                    // Synthesize brisk inward fang-pincer snap even on creature rigs whose fangs only lunge linearly!
                    double snap = Math.clamp((bitePhase - 0.14) / 0.52, 0.0, 1.0);
                    double spread = 0.34 * (1.0 - 0.72 * snap);
                    double lunge = 0.22 + 0.34 * Math.sin(snap * Math.PI);
                    Vec3 leftTip = lf != null ? lf : mouth.subtract(side.scale(spread)).add(fwd.scale(lunge));
                    Vec3 rightTip = rf != null ? rf : mouth.add(side.scale(spread)).add(fwd.scale(lunge));
                    Vec3 leftBase = mouth.subtract(side.scale(spread * 0.45)).add(fwd.scale(lunge * 0.35));
                    Vec3 rightBase = mouth.add(side.scale(spread * 0.45)).add(fwd.scale(lunge * 0.35));

                    prepareBufferForSwing(actorId, nowNanos);
                    prepareBufferForSwing(actorId ^ SECONDARY_FANG_MASK, nowNanos);
                    recordSample(actorId, leftBase, leftTip, nowNanos, palette[0], palette[1], 0.58F);
                    recordSample(actorId ^ SECONDARY_FANG_MASK, rightBase, rightTip, nowNanos, palette[0], palette[1], 0.58F);
                    sampledThisFrame.add(actorId);
                }
                default -> { }
            }
        }

        if (TRAILS.isEmpty()) return;

        // 2. Expire aged samples & render smooth Catmull-Rom dual-layer ribbons
        var it = TRAILS.entrySet().iterator();
        while (it.hasNext()) {
            var trail = it.next();
            int rawKey = trail.getKey();
            int actorId = rawKey & ~SECONDARY_FANG_MASK;
            TrailBuffer buf = trail.getValue();
            String hero = heroes.get(actorId);
            if (hero == null
                    || !(client.level.getEntity(actorId) instanceof LivingEntity actor)
                    || !CombatVisibility.entity(client, actor)) {
                it.remove();
                continue;
            }
            while (!buf.samples.isEmpty() && (nowNanos - buf.samples.peekFirst().timeNanos) > LIFETIME_NANOS) {
                buf.samples.removeFirst();
            }
            if (buf.samples.size() < 2) {
                if ((nowNanos - buf.lastTouchedNanos) > LIFETIME_NANOS) it.remove();
                continue;
            }
            if (geometry.quads.size() >= geometry.limit) break;
            SkinEffects.source(actor);
            emitRibbon(geometry, buf.samples, nowNanos);
        }
        SkinEffects.clear();
    }

    private static boolean isWeaponSkillSwing(String hero, String skill) {
        if (skill == null || skill.isEmpty()) return false;
        return switch (hero + "/" + skill) {
            case "zombified_piglin/sword", "piglin_brute/axe", "vindicator/q", "vex/e",
                 "skeleton_horse_rider/edge", "creeper/phosphor_reap" -> true;
            default -> false;
        };
    }

    private static void emitRibbon(GpuSkillFx.Geometry g, ArrayDeque<Sample> queue, long nowNanos) {
        List<Sample> pts = new ArrayList<>(queue);
        int n = pts.size();
        if (n < 2) return;

        Vec3 prevBase = null;
        Vec3 prevTip = null;
        Vec3 prevCoreInner = null;
        double prevAlpha = 0.0;
        double prevProgress = 0.0;
        int prevRimRgb = pts.get(0).rimRgb;
        int prevCoreRgb = pts.get(0).coreRgb;

        int sampleRim = pts.get(n - 1).rimRgb;
        int rimR = (sampleRim >>> 16) & 0xFF;
        int rimB = sampleRim & 0xFF;
        var trailTex = rimB > rimR + 30
                ? TexturedVfxRenderer.STRAY_FROST_RIBBON
                : TexturedVfxRenderer.WITHER_BLADE_TRAIL;

        for (int i = 0; i < n - 1; i++) {
            Sample p0 = pts.get(Math.max(0, i - 1));
            Sample p1 = pts.get(i);
            Sample p2 = pts.get(i + 1);
            Sample p3 = pts.get(Math.min(n - 1, i + 2));

            for (int step = (i == 0 ? 0 : 1); step <= SUBDIVISIONS; step++) {
                double u = (double) step / SUBDIVISIONS;
                Vec3 base = catmullRom(p0.base, p1.base, p2.base, p3.base, u);
                Vec3 tip = catmullRom(p0.tip, p1.tip, p2.tip, p3.tip, u);

                double sampleTime = p1.timeNanos + (p2.timeNanos - p1.timeNanos) * u;
                double lifeFrac = Math.clamp(1.0 - (nowNanos - sampleTime) / LIFETIME_NANOS, 0.0, 1.0);
                double quadFade = lifeFrac * lifeFrac;

                double progress = (i + u) / (n - 1.0);
                double tailTaper = progress < 0.24 ? (progress / 0.24) : 1.0;
                double alpha = quadFade * tailTaper;

                float widthScale = p1.width + (p2.width - p1.width) * (float) u;
                Vec3 bladeDir = tip.subtract(base);
                Vec3 adjBase = base;
                Vec3 adjTip = tip;
                if (Math.abs(widthScale - 1.0F) > 0.02F && bladeDir.lengthSqr() > 1.0e-6) {
                    Vec3 mid = base.add(tip).scale(0.5);
                    Vec3 half = bladeDir.scale(0.5 * widthScale);
                    adjBase = mid.subtract(half);
                    adjTip = mid.add(half);
                }
                Vec3 coreInner = adjBase.lerp(adjTip, 0.62);

                int rimRgb = p2.rimRgb;
                int coreRgb = p2.coreRgb;

                if (prevBase != null && (prevAlpha > 0.015 || alpha > 0.015) && g.quads.size() + 3 <= g.limit) {
                    // Restrained LoL-grade dual-layer blade/gauntlet/fang ribbon
                    int outerBase0 = argb(prevRimRgb, prevAlpha * 0.10);
                    int outerTip0 = argb(prevRimRgb, prevAlpha * 0.66);
                    int outerTip1 = argb(rimRgb, alpha * 0.66);
                    int outerBase1 = argb(rimRgb, alpha * 0.10);
                    g.surfaceGradient(prevBase, prevTip, adjTip, adjBase,
                            outerBase0, outerTip0, outerTip1, outerBase1, 2);

                    int coreBase0 = argb(prevCoreRgb, prevAlpha * 0.18);
                    int coreTip0 = argb(prevCoreRgb, Math.min(1.0, prevAlpha * 0.86));
                    int coreTip1 = argb(coreRgb, Math.min(1.0, alpha * 0.86));
                    int coreBase1 = argb(coreRgb, alpha * 0.18);
                    g.surfaceGradient(prevCoreInner, prevTip, adjTip, coreInner,
                            coreBase0, coreTip0, coreTip1, coreBase1, 2);

                    double segAlpha = Math.max(prevAlpha, alpha);
                    if (segAlpha > 0.05) {
                        TexturedVfxRenderer.addQuad(trailTex,
                                prevBase, adjBase, adjTip, prevTip,
                                (float) prevProgress, 0.0F, (float) progress, 1.0F,
                                TexturedVfxRenderer.tint(0xFFFFFF, Math.min(1.0, segAlpha * 0.72)),
                                true, true);
                    }
                }

                prevBase = adjBase;
                prevTip = adjTip;
                prevCoreInner = coreInner;
                prevAlpha = alpha;
                prevProgress = progress;
                prevRimRgb = rimRgb;
                prevCoreRgb = coreRgb;
            }
        }
    }

    private static Vec3 catmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double t2 = t * t;
        double t3 = t2 * t;
        double x = 0.5 * ((2.0 * p1.x)
                + (-p0.x + p2.x) * t
                + (2.0 * p0.x - 5.0 * p1.x + 4.0 * p2.x - p3.x) * t2
                + (-p0.x + 3.0 * p1.x - 3.0 * p2.x + p3.x) * t3);
        double y = 0.5 * ((2.0 * p1.y)
                + (-p0.y + p2.y) * t
                + (2.0 * p0.y - 5.0 * p1.y + 4.0 * p2.y - p3.y) * t2
                + (-p0.y + 3.0 * p1.y - 3.0 * p2.y + p3.y) * t3);
        double z = 0.5 * ((2.0 * p1.z)
                + (-p0.z + p2.z) * t
                + (2.0 * p0.z - 5.0 * p1.z + 4.0 * p2.z - p3.z) * t2
                + (-p0.z + 3.0 * p1.z - 3.0 * p2.z + p3.z) * t3);
        return new Vec3(x, y, z);
    }

    private static int argb(int rgb, double alpha) {
        int a = (int) Math.clamp(Math.round(alpha * 255.0), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    private static MeleeMode meleeMode(String hero) {
        return switch (hero) {
            case "drowned", "camel_husk", "zombie_nautilus" -> MeleeMode.THRUST;
            case "wither_skeleton", "zombified_piglin", "piglin_brute", "vindicator", "vex", "creeper",
                 "skeleton_horse_rider", "zombie_horse" -> MeleeMode.BLADE;
            case "zombie", "husk", "mutant_zombie", "iron_golem", "giant", "enderman",
                 "warden", "panda", "charged_creeper", "creaking", "slime", "magma_cube" -> MeleeMode.FIST;
            case "spider", "cave_spider", "hoglin", "zoglin", "ravager", "killer_rabbit",
                 "endermite", "silverfish", "chicken_jockey", "ender_dragon_grounded" -> MeleeMode.FANGS;
            default -> MeleeMode.NONE;
        };
    }

    private static int[] heroBladeColors(String hero) {
        return switch (hero) {
            case "wither_skeleton" -> new int[]{0xFFF3CC, 0xFF5500};
            case "drowned", "zombie_nautilus" -> new int[]{0xE8FFFF, 0x2CE0D8};
            case "vindicator", "zoglin", "killer_rabbit" -> new int[]{0xFFE6D4, 0xE62E3E};
            case "spider" -> new int[]{0xFFE2E6, 0xC82838};
            case "cave_spider" -> new int[]{0xEAFFD0, 0x56D844};
            case "hoglin", "ravager" -> new int[]{0xFFF0D4, 0xE07A32};
            case "endermite", "ender_dragon_grounded" -> new int[]{0xFFE0FA, 0xD642EC};
            case "silverfish" -> new int[]{0xE8F6FA, 0x7AA4B4};
            case "chicken_jockey" -> new int[]{0xFFF8D6, 0xF0B840};
            case "skeleton_horse_rider" -> new int[]{0xFFF6DC, 0x6E8CFF};
            case "zombie_horse" -> new int[]{0xE2FFF4, 0x36DC9C};
            case "zombified_piglin", "camel_husk" -> new int[]{0xFFF4B8, 0xE8A824};
            case "piglin_brute", "magma_cube" -> new int[]{0xFFF0B4, 0xFF7B1C};
            case "creeper" -> new int[]{0xEEFFD0, 0x8CE038};
            case "slime" -> new int[]{0xE6FFD8, 0x4CE454};
            case "mutant_zombie", "zombie" -> new int[]{0xF6DCD4, 0xB83C34};
            case "panda" -> new int[]{0xFFFFF4, 0x8FE0C4};
            case "charged_creeper" -> new int[]{0xEEFFFF, 0x4EE2FF};
            case "vex" -> new int[]{0xECFFFF, 0x62C8FF};
            case "warden" -> new int[]{0xD8FFFF, 0x26B8B8};
            case "enderman" -> new int[]{0xF8DCFF, 0xB84EFF};
            case "iron_golem", "giant" -> new int[]{0xFFF4C8, 0xC8A25A};
            case "husk", "creaking" -> new int[]{0xFFF0C2, 0xE09A3E};
            default -> new int[]{0xF4FAFF, 0x8CE0FF};
        };
    }

    public static void clear() {
        TRAILS.clear();
        HAND_TRACKERS.clear();
    }

    public static void clear(int actorId) {
        TRAILS.remove(actorId);
        TRAILS.remove(actorId ^ SECONDARY_FANG_MASK);
        HAND_TRACKERS.remove(actorId);
    }
}
