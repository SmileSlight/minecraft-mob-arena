package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.client.LivingHealthBars;
import dev.mobarena.fullmod.client.SkeletonClient;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry;
import dev.mobarena.fullmod.client.rig.RigSocketRegistry.SocketTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * 1) Real-time 60 FPS 3D Left-Arm Coiled Chain + Gravity/Inertia Pendulum Barbed Hook Rig
 *    for Zombified Piglin (Slot 3 索命金链) and Stray (Slot 4 永冬锁链), including seamless
 *    left-hand unspooling throw, 3D interlocking link payout, target latch, and reel-back re-wrap.
 * 2) High-craft 3D Void-Rift Slit-Eye Assassin Mark UI above enemies marked by Enderman (enderman_offended_060).
 */
public final class ArmChainHookVisuals {
    private static final double CHAIN_REST_LEN = 0.56;
    private static final double GRAVITY = 18.5;
    private static final double DAMPING = 5.6;

    private static final class ChainRigState {
        Vec3 hookPos;
        Vec3 hookVel = Vec3.ZERO;
        long lastNanos;
        // Active throw / latch / retract state
        long throwStartNanos;
        long throwOutEndNanos;
        long holdEndNanos;
        long retractEndNanos;
        Vec3 aimDir = new Vec3(0, 0, 1);
        double maxReach = 8.5;
        Vec3 latchedWorld;
        int latchedEntityId = -1;
        boolean latchLocked;
    }

    private static final Map<Integer, ChainRigState> STATES = new HashMap<>();

    private ArmChainHookVisuals() {}

    public static void clear() {
        STATES.clear();
    }

    public static void endActor(int actorId) {
        STATES.remove(actorId);
    }

    private static boolean ownsArmChain(String hero) {
        return "zombified_piglin".equals(hero);
    }

    public static void onCue(Wire.Cue cue, String hero, String skill) {
        if (!ownsArmChain(hero) || skill == null) return;
        boolean piglinChain = "zombified_piglin".equals(hero) && "drag".equals(skill);
        boolean strayChain = "stray".equals(hero) && "permafrost_chain".equals(skill);
        if (!piglinChain && !strayChain) return;
        if (cue.phase() != Wire.CUE_WINDUP && cue.phase() != Wire.CUE_CAST) return;

        long now = GpuSkillFx.visualTimeNanos();
        ChainRigState st = STATES.computeIfAbsent(cue.actor(), ignored -> new ChainRigState());
        Vec3 d = new Vec3(cue.dx(), cue.dy(), cue.dz());
        if (d.lengthSqr() > 1e-4) st.aimDir = d.normalize();
        st.maxReach = strayChain ? 10.5 : 8.5;
        st.latchedWorld = null;
        st.latchedEntityId = -1;
        st.latchLocked = false;
        if (cue.phase() == Wire.CUE_WINDUP) {
            // Cock left arm slightly without launching yet
            if (st.hookVel != null) st.hookVel = st.hookVel.add(0, 1.8, 0);
            return;
        }
        if ((cue.flags() & Wire.CUE_TERMINAL) != 0) return;
        st.throwStartNanos = now;
        st.throwOutEndNanos = now + 150_000_000L;
        st.holdEndNanos = now + 210_000_000L;
        st.retractEndNanos = now + 420_000_000L;
    }

    public static void onSignatureLatch(String kind, int ownerId, Vec3 at, Vec3 delta, double remainingSec) {
        boolean piglin = "visual:v23_feud_drag".equals(kind);
        boolean stray = "visual:v20_frost_chain".equals(kind);
        if (!piglin && !stray) return;
        long now = GpuSkillFx.visualTimeNanos();
        ChainRigState st = STATES.computeIfAbsent(ownerId, ignored -> new ChainRigState());
        // Never re-run on subsequent render frames of the same latch event — prevents resetting holdEndNanos or overwriting live victim position!
        if (st.latchLocked && now < st.retractEndNanos + 220_000_000L) return;
        st.latchLocked = true;

        Vec3 tip = at.add(delta);
        st.latchedWorld = tip;
        st.latchedEntityId = -1;
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            double segLenSq = delta.lengthSqr();
            double bestScore = 2.65 * 2.65;
            for (Entity cand : client.level.entitiesForRendering()) {
                if (!(cand instanceof LivingEntity le) || le.getId() == ownerId || !le.isAlive() || le.isSpectator()) continue;
                Vec3 c = le.getBoundingBox().getCenter();
                double dTipSq = c.distanceToSqr(tip);
                // Also match along the pull corridor at..tip in case the server pull impulse already shifted the victim closer!
                double dSegSq = dTipSq;
                if (piglin && segLenSq > 0.04) {
                    double proj = Math.clamp(c.subtract(at).dot(delta) / segLenSq, 0.12, 1.05);
                    dSegSq = c.distanceToSqr(at.add(delta.scale(proj)));
                }
                double score = Math.min(dTipSq, dSegSq);
                if (score < bestScore) {
                    bestScore = score;
                    st.latchedEntityId = le.getId();
                }
            }
        }
        if (delta.lengthSqr() > 1e-4) st.aimDir = delta.normalize();
        long holdNs = piglin
                ? Math.round(Math.clamp(remainingSec * 0.42, 0.10, 0.28) * 1_000_000_000L)
                : Math.round(Math.clamp(remainingSec, 0.16, 1.15) * 1_000_000_000L);
        if (st.throwStartNanos == 0 || now > st.retractEndNanos) {
            st.throwStartNanos = now - 60_000_000L;
            st.throwOutEndNanos = now;
        } else {
            st.throwOutEndNanos = Math.min(st.throwOutEndNanos, now);
        }
        st.holdEndNanos = now + holdNs;
        st.retractEndNanos = st.holdEndNanos + (piglin ? 110_000_000L : 240_000_000L);
    }

    public static void extract(GpuSkillFx.Geometry g, Quaternionf cameraRot, long nowNanos, float partial) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            STATES.clear();
            return;
        }
        STATES.keySet().removeIf(id -> !(client.level.getEntity(id) instanceof LivingEntity le) || !le.isAlive());

        // 1. Render 3D Left-Arm Coiled Chains & Gravity/Throw Hooks:
        //    - Zombified Piglin: default left-arm coiled chain + gravity pendulum hook, throws out on E (drag).
        //    - Stray: NO default idle arm chain! Only renders 3D ice chain during active R (permafrost_chain) throw/latch.
        for (Entity ent : client.level.entitiesForRendering()) {
            if (!(ent instanceof LivingEntity actor) || !actor.isAlive() || actor.isSpectator()) continue;
            if (actor == client.getCameraEntity() && client.options.getCameraType().isFirstPerson()) continue;
            String hero = HeroAppearance.all().get(actor.getId());
            if (!ownsArmChain(hero)) continue;
            if ("stray".equals(hero)) {
                ChainRigState straySt = STATES.get(actor.getId());
                if (straySt == null || straySt.throwStartNanos == 0 || nowNanos >= straySt.retractEndNanos) continue;
            }
            if (actor.position().distanceToSqr(g.eye) > 48 * 48 || !CombatVisibility.entity(client, actor)) continue;
            if (g.quads.size() + 96 >= g.limit) break;
            renderActorChainRig(g, actor, hero, nowNanos, partial);
        }
    }

    private static void renderActorChainRig(GpuSkillFx.Geometry g, LivingEntity actor, String hero,
                                            long nowNanos, float partial) {
        boolean frost = "stray".equals(hero);
        int darkRgb = frost ? 0x0B2D48 : 0x3B1F0A;
        int midRgb = frost ? 0x4CD6FF : 0xE6AD2C;
        int glintRgb = frost ? 0xF2FDFF : 0xFFF4B8;
        int hookBladeRgb = frost ? 0x9CF0FF : 0xFFD24C;

        Vec3 feet = actor.getPosition(partial);
        float yawRad = (float) Math.toRadians(-actor.getViewYRot(partial));
        Vec3 bodyFwd = new Vec3(Math.sin(yawRad), 0, Math.cos(yawRad));
        if (bodyFwd.lengthSqr() < 1e-4) bodyFwd = new Vec3(0, 0, 1);
        else bodyFwd = bodyFwd.normalize();
        Vec3 bodyRight = new Vec3(-bodyFwd.z, 0, bodyFwd.x); // Left arm is on -bodyRight side!

        SocketTransform handSock = RigSocketRegistry.get(actor.getId(), RigSocketRegistry.LEFT_HAND, partial);
        SocketTransform chestSock = RigSocketRegistry.get(actor.getId(), RigSocketRegistry.CHEST, partial);
        Vec3 wrist = handSock != null ? handSock.position()
                : feet.subtract(bodyRight.scale(0.38)).add(bodyFwd.scale(0.14)).add(0, actor.getBbHeight() * 0.56, 0);
        Vec3 shoulder = chestSock != null ? chestSock.position().subtract(bodyRight.scale(0.28)).add(0, 0.14, 0)
                : feet.subtract(bodyRight.scale(0.34)).add(0, actor.getBbHeight() * 0.76, 0);

        Vec3 armAxis = wrist.subtract(shoulder);
        double armLen = armAxis.length();
        Vec3 armDir = armLen > 0.05 ? armAxis.scale(1.0 / armLen) : new Vec3(0, -1, 0);
        Vec3 elbow = wrist.subtract(armDir.scale(Math.min(0.38, Math.max(0.22, armLen * 0.68))));

        ChainRigState st = STATES.computeIfAbsent(actor.getId(), ignored -> new ChainRigState());
        double dt = st.lastNanos == 0 ? 0.016 : Math.clamp((nowNanos - st.lastNanos) * 1e-9, 0.001, 0.08);
        st.lastNanos = nowNanos;

        boolean activeThrow = nowNanos < st.retractEndNanos && st.throwStartNanos > 0;
        double payoutFrac = 0.0;
        Vec3 hookTip;
        Vec3 hookDir;
        double chainSag;

        if (activeThrow) {
            // Track the live pulled victim's chest/wrists every frame so the chain reels back WITH the pulled target!
            if (st.latchedEntityId >= 0) {
                Entity victimEnt = Minecraft.getInstance().level != null
                        ? Minecraft.getInstance().level.getEntity(st.latchedEntityId) : null;
                if (victimEnt instanceof LivingEntity victim && victim.isAlive()) {
                    Vec3 liveTarget = Page4HeroVisuals.isWristShackled(victim.getId())
                            ? Page4HeroVisuals.boundWristsAnchor(victim, partial)
                            : victim.getPosition(partial).add(0, victim.getBbHeight() * 0.58, 0);
                    if (liveTarget != null) {
                        st.latchedWorld = liveTarget;
                        double arriveDist = frost ? 1.65 : 2.38;
                        if (nowNanos >= st.throwOutEndNanos && nowNanos < st.holdEndNanos
                                && liveTarget.distanceToSqr(wrist) <= arriveDist * arriveDist) {
                            // Target has arrived in front of Zombified Piglin — immediately snap-retract chain onto arm!
                            st.holdEndNanos = nowNanos;
                            st.retractEndNanos = Math.min(st.retractEndNanos, nowNanos + (frost ? 140_000_000L : 85_000_000L));
                        }
                    }
                }
            }
            Vec3 targetEnd = st.latchedWorld != null ? st.latchedWorld
                    : wrist.add(st.aimDir.scale(st.maxReach));
            if (nowNanos < st.throwOutEndNanos) {
                double t = (double) (nowNanos - st.throwStartNanos)
                        / Math.max(1L, st.throwOutEndNanos - st.throwStartNanos);
                payoutFrac = 1.0 - Math.pow(1.0 - Math.clamp(t, 0.0, 1.0), 3.0);
                chainSag = 0.06 * (1.0 - payoutFrac);
            } else if (nowNanos < st.holdEndNanos) {
                payoutFrac = 1.0;
                chainSag = st.latchedWorld != null ? 0.015 : 0.08;
            } else {
                double t = (double) (nowNanos - st.holdEndNanos)
                        / Math.max(1L, st.retractEndNanos - st.holdEndNanos);
                payoutFrac = 1.0 - Math.pow(Math.clamp(t, 0.0, 1.0), 2.2);
                chainSag = 0.28 * Math.sin(Math.clamp(t, 0.0, 1.0) * Math.PI);
            }
            hookTip = wrist.lerp(targetEnd, payoutFrac);
            Vec3 seg = hookTip.subtract(wrist);
            hookDir = seg.lengthSqr() > 1e-4 ? seg.normalize() : st.aimDir;
            // Sync pendulum state so re-entry into idle pendulum carries smooth return momentum!
            if (st.hookPos != null && dt > 0.002) {
                st.hookVel = hookTip.subtract(st.hookPos).scale(Math.min(18.0, 0.35 / dt));
            }
            st.hookPos = hookTip;
        } else {
            // Damped 3D gravity + wrist-inertia spherical pendulum hanging from left wrist
            Vec3 restAnchor = wrist.subtract(bodyRight.scale(0.06));
            if (st.hookPos == null || st.hookPos.distanceToSqr(restAnchor) > 9.0) {
                st.hookPos = restAnchor.add(0, -CHAIN_REST_LEN, 0);
                st.hookVel = Vec3.ZERO;
            }
            // Integrate gravity & air damping
            st.hookVel = st.hookVel.add(0, -GRAVITY * dt, 0).scale(Math.exp(-DAMPING * dt));
            Vec3 predicted = st.hookPos.add(st.hookVel.scale(dt));

            // Keep dangling hook outside the character's leg cylinder and above arena floor
            double minFloorY = feet.y + 0.14;
            if (predicted.y < minFloorY) {
                predicted = new Vec3(predicted.x, minFloorY, predicted.z);
            }
            Vec3 fromBody = predicted.subtract(feet);
            Vec3 horiz = new Vec3(fromBody.x, 0, fromBody.z);
            double minClear = 0.30;
            if (horiz.lengthSqr() < minClear * minClear) {
                Vec3 pushOut = horiz.lengthSqr() > 1e-5 ? horiz.normalize() : bodyRight.scale(-1);
                predicted = new Vec3(feet.x + pushOut.x * minClear, predicted.y, feet.z + pushOut.z * minClear);
            }

            // Enforce inextensible chain length constraint (pendulum tension impulse!)
            Vec3 delta = predicted.subtract(restAnchor);
            double dist = delta.length();
            if (dist > CHAIN_REST_LEN && dist > 1e-5) {
                Vec3 dir = delta.scale(1.0 / dist);
                predicted = restAnchor.add(dir.scale(CHAIN_REST_LEN));
                double radialVel = st.hookVel.dot(dir);
                if (radialVel > 0) {
                    st.hookVel = st.hookVel.subtract(dir.scale(radialVel));
                }
            }
            st.hookVel = predicted.subtract(st.hookPos).scale(1.0 / dt);
            st.hookPos = predicted;
            hookTip = st.hookPos;
            Vec3 hang = hookTip.subtract(restAnchor);
            hookDir = hang.lengthSqr() > 1e-5 ? hang.normalize() : new Vec3(0, -1, 0);
            wrist = restAnchor;
            chainSag = 0.04;
        }

        // A) Draw 3D helical chain coils wrapped tightly around the left forearm (unspools during throw!)
        double coils = activeThrow ? (1.1 + 2.4 * (1.0 - payoutFrac)) : 3.5;
        drawForearmCoils3D(g, elbow, wrist, armDir, coils, 0.135, darkRgb, midRgb, glintRgb);

        // B) Draw 3D interlocking chain links from left wrist to dangling/flying hook shank (STRICTLY ZERO circular ring beside hook!)
        HeroVfxPrimitives.metalChain3D(g, wrist, hookTip, activeThrow ? 0.28 : 0.15, chainSag,
                darkRgb, midRgb, glintRgb, 0.96, false);

        // C) Draw sculpted 3D Barbed Meat-Hook / Glacial Anchor-Claw at hookTip
        drawSculptedHook3D(g, hookTip, hookDir, bodyRight, activeThrow ? 1.25 : 0.92,
                darkRgb, midRgb, hookBladeRgb, glintRgb, frost);
    }

    private static void drawForearmCoils3D(GpuSkillFx.Geometry g, Vec3 elbow, Vec3 wrist, Vec3 axis,
                                           double turns, double radius, int darkRgb, int midRgb, int glintRgb) {
        Vec3 ref = Math.abs(axis.y) > 0.85 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = axis.cross(ref).normalize();
        Vec3 v = axis.cross(u).normalize();
        int steps = Math.max(8, (int) Math.round(turns * 8));
        int cDark = HeroVfxPrimitives.tint(darkRgb, 0.96);
        int cMid = HeroVfxPrimitives.tint(midRgb, 0.96);
        int cGlint = HeroVfxPrimitives.tint(glintRgb, 0.88);
        double bandHalf = 0.032;

        Vec3 prev = null;
        for (int i = 0; i <= steps && g.quads.size() + 4 < g.limit; i++) {
            double f = i / (double) steps;
            double ang = f * turns * Math.TAU;
            Vec3 radial = u.scale(Math.cos(ang) * radius).add(v.scale(Math.sin(ang) * radius));
            Vec3 cur = elbow.lerp(wrist, f).add(radial);
            if (prev != null) {
                Vec3 off = axis.scale(bandHalf);
                Vec3 out = radial.normalize().scale(0.022);
                int col = (i % 3 == 0) ? cGlint : ((i & 1) == 0 ? cMid : cDark);
                g.surface(prev.subtract(off).add(out), prev.add(off).add(out),
                        cur.add(off).add(out), cur.subtract(off).add(out), col, 0);
                g.surface(prev.add(off), prev.subtract(off),
                        cur.subtract(off), cur.add(off), cDark, 0);
            }
            prev = cur;
        }
    }

    private static void drawSculptedHook3D(GpuSkillFx.Geometry g, Vec3 base, Vec3 dir, Vec3 sideHint,
                                           double scale, int darkRgb, int midRgb, int bladeRgb,
                                           int glintRgb, boolean frost) {
        if (g.quads.size() + 24 >= g.limit) return;
        Vec3 f = dir.lengthSqr() > 1e-5 ? dir.normalize() : new Vec3(0, -1, 0);
        Vec3 side = f.cross(sideHint);
        if (side.lengthSqr() < 1e-4) side = f.cross(new Vec3(1, 0, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(0, 0, 1);
        else side = side.normalize();
        Vec3 bendPlane = side.cross(f).normalize();

        // 1. Heavy iron/glacial socket collar where chain meets hook shank
        HeroVfxPrimitives.fistBox(g, base.add(f.scale(0.05 * scale)), f, side, bendPlane,
                0.065 * scale, 0.065 * scale, 0.075 * scale, darkRgb, midRgb, glintRgb, 0.98);

        // 2. Curved J-hook spine + wicked inward barb (4 tapered 3D solid segments)
        Vec3 p0 = base.add(f.scale(0.08 * scale));
        Vec3 p1 = p0.add(f.scale(0.24 * scale)).add(bendPlane.scale(0.04 * scale));
        Vec3 p2 = p1.add(f.scale(0.14 * scale)).add(bendPlane.scale(0.18 * scale));
        Vec3 p3 = p2.subtract(f.scale(0.12 * scale)).add(bendPlane.scale(0.14 * scale));
        Vec3 tip = p3.subtract(f.scale(0.20 * scale)).add(bendPlane.scale(0.03 * scale));

        drawTaperedBladeSegment(g, p0, p1, side, 0.052 * scale, 0.048 * scale, darkRgb, midRgb);
        drawTaperedBladeSegment(g, p1, p2, side, 0.048 * scale, 0.042 * scale, midRgb, bladeRgb);
        drawTaperedBladeSegment(g, p2, p3, side, 0.042 * scale, 0.030 * scale, bladeRgb, glintRgb);
        drawTaperedBladeSegment(g, p3, tip, side, 0.030 * scale, 0.005 * scale, glintRgb, glintRgb);

        // For Stray's Permafrost Hook, add an opposing twin cryo-anchor fluke (grappling ice anchor!)
        if (frost) {
            Vec3 q2 = p1.add(f.scale(0.14 * scale)).subtract(bendPlane.scale(0.18 * scale));
            Vec3 q3 = q2.subtract(f.scale(0.16 * scale)).subtract(bendPlane.scale(0.12 * scale));
            drawTaperedBladeSegment(g, p1, q2, side, 0.044 * scale, 0.032 * scale, midRgb, bladeRgb);
            drawTaperedBladeSegment(g, q2, q3, side, 0.032 * scale, 0.005 * scale, bladeRgb, glintRgb);
        }
    }

    private static void drawTaperedBladeSegment(GpuSkillFx.Geometry g, Vec3 a, Vec3 b, Vec3 normalSide,
                                                double r0, double r1, int colBase, int colEdge) {
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1e-6 || g.quads.size() + 4 >= g.limit) return;
        Vec3 f = seg.normalize();
        Vec3 inPlane = normalSide.cross(f).normalize();
        Vec3 s0 = normalSide.scale(r0 * 0.55), s1 = normalSide.scale(r1 * 0.55);
        Vec3 e0 = inPlane.scale(r0), e1 = inPlane.scale(r1);
        int cDark = HeroVfxPrimitives.tint(colBase, 0.96);
        int cBright = HeroVfxPrimitives.tint(colEdge, 0.98);
        // 4-sided diamond-cross-section 3D forged blade segment
        g.surface(a.add(s0), a.add(e0), b.add(e1), b.add(s1), cBright, 0);
        g.surface(a.add(e0), a.subtract(s0), b.subtract(s1), b.add(e1), cBright, 0);
        g.surface(a.subtract(s0), a.subtract(e0), b.subtract(e1), b.subtract(s1), cDark, 0);
        g.surface(a.subtract(e0), a.add(s0), b.add(s1), b.subtract(e1), cDark, 0);
    }

    /**
     * Sculpted 3D Enderman "Void-Rift Slit-Eye" overhead mark UI:
     * - Dark obsidian outer diamond frame + counter-rotating dimensional rune shards
     * - Breathing neon-magenta Enderman vertical slit pupil
     * - Flares electric violet & extends twin inward execution fangs when within 8.25m Q backstab range!
     */
    private static void drawEndermanRiftMark3D(GpuSkillFx.Geometry g, Vec3 center, Quaternionf camRot,
                                               double ageTicks, boolean inExecuteRange, double remTicks) {
        Vector3f rx = new Vector3f(1, 0, 0).rotate(camRot);
        Vector3f uy = new Vector3f(0, 1, 0).rotate(camRot);
        Vector3f fz = new Vector3f(0, 0, 1).rotate(camRot);
        Vec3 right = new Vec3(rx.x, rx.y, rx.z);
        Vec3 up = new Vec3(uy.x, uy.y, uy.z);
        Vec3 towardCam = new Vec3(fz.x, fz.y, fz.z);

        double pulse = 1.0 + (inExecuteRange ? 0.14 * Math.sin(ageTicks * 0.65) : 0.07 * Math.sin(ageTicks * 0.30));
        double fade = remTicks > 0 && remTicks < 10 ? Math.clamp(remTicks / 10.0, 0.25, 1.0) : 1.0;
        double s = (inExecuteRange ? 0.38 : 0.32) * pulse;

        int obsidian = HeroVfxPrimitives.tint(0x140624, 0.96 * fade);
        int rimViolet = HeroVfxPrimitives.tint(inExecuteRange ? 0xD95CFF : 0x9B3BFF, 0.96 * fade);
        int irisPink = HeroVfxPrimitives.tint(inExecuteRange ? 0xFF66F5 : 0xD44CFF, 0.98 * fade);
        int pupilCore = HeroVfxPrimitives.tint(0xFFF0FF, 0.98 * fade);

        // 1. Outer Dark-Obsidian Hollow Diamond Bezel (4 beveled 3D frame bars)
        Vec3 top = center.add(up.scale(s * 1.18));
        Vec3 bot = center.subtract(up.scale(s * 1.18));
        Vec3 lft = center.subtract(right.scale(s * 0.92));
        Vec3 rgt = center.add(right.scale(s * 0.92));

        Vec3 iTop = center.add(up.scale(s * 0.82));
        Vec3 iBot = center.subtract(up.scale(s * 0.82));
        Vec3 iLft = center.subtract(right.scale(s * 0.60));
        Vec3 iRgt = center.add(right.scale(s * 0.60));

        g.surface(top, rgt, iRgt, iTop, obsidian, 0);
        g.surface(rgt, bot, iBot, iRgt, obsidian, 0);
        g.surface(bot, lft, iLft, iBot, obsidian, 0);
        g.surface(lft, top, iTop, iLft, obsidian, 0);

        // Inner luminous violet diamond trim slightly closer to camera
        Vec3 c1 = center.add(towardCam.scale(0.012));
        Vec3 mTop = c1.add(up.scale(s * 0.86)), mBot = c1.subtract(up.scale(s * 0.86));
        Vec3 mLft = c1.subtract(right.scale(s * 0.64)), mRgt = c1.add(right.scale(s * 0.64));
        Vec3 nTop = c1.add(up.scale(s * 0.72)), nBot = c1.subtract(up.scale(s * 0.72));
        Vec3 nLft = c1.subtract(right.scale(s * 0.50)), nRgt = c1.add(right.scale(s * 0.50));
        g.surface(mTop, mRgt, nRgt, nTop, rimViolet, 2);
        g.surface(mRgt, mBot, nBot, nRgt, rimViolet, 2);
        g.surface(mBot, mLft, nLft, nBot, rimViolet, 2);
        g.surface(mLft, mTop, nTop, nLft, rimViolet, 2);

        // 2. Glowing Enderman Vertical Slit-Pupil Eye in the center!
        Vec3 c2 = center.add(towardCam.scale(0.024));
        // Horizontal Enderman Eye Sclera / Iris diamond
        g.surface(c2.add(up.scale(s * 0.24)), c2.add(right.scale(s * 0.44)),
                c2.subtract(up.scale(s * 0.24)), c2.subtract(right.scale(s * 0.44)), irisPink, 2);
        // Razor-sharp vertical glowing white-magenta Slit Pupil
        Vec3 c3 = center.add(towardCam.scale(0.035));
        g.surface(c3.add(up.scale(s * 0.56)), c3.add(right.scale(s * 0.11)),
                c3.subtract(up.scale(s * 0.56)), c3.subtract(right.scale(s * 0.11)), pupilCore, 2);

        // 3. Twin orbiting dimensional shards (snap inward as execution fangs when in Q range!)
        double wingSpin = inExecuteRange ? Math.sin(ageTicks * 0.45) * 0.12 : ageTicks * 0.08;
        for (int sideSign : new int[]{-1, 1}) {
            double ang = wingSpin + (sideSign < 0 ? Math.PI : 0);
            Vec3 orb = inExecuteRange
                    ? center.add(right.scale(sideSign * s * 1.24)).add(up.scale(Math.sin(ageTicks * 0.5) * 0.03))
                    : center.add(right.scale(Math.cos(ang) * s * 1.22)).add(up.scale(Math.sin(ang) * s * 0.55));
            Vec3 tipIn = orb.subtract(right.scale(sideSign * s * 0.34)).add(towardCam.scale(0.02));
            Vec3 backOut = orb.add(right.scale(sideSign * s * 0.18));
            g.surface(backOut.add(up.scale(s * 0.18)), tipIn,
                    backOut.subtract(up.scale(s * 0.18)), orb.subtract(right.scale(sideSign * s * 0.04)),
                    inExecuteRange ? pupilCore : rimViolet, 2);
        }
    }
}
