package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.client.MotionLibrary.Clip;
import dev.mobarena.fullmod.client.MotionLibrary.Rig;
import dev.mobarena.fullmod.client.rig.ActorAnimatorStore;
import dev.mobarena.fullmod.client.rig.HeroGait;
import dev.mobarena.fullmod.client.rig.HeroMovementSpeed;
import dev.mobarena.fullmod.visual.CreeperVeil;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Client-only presentation driven by the same paused, per-actor clock as combat. */
final class MotionLocomotion {
    record Sample(Clip clip, float time) {}
    record State(Sample base, Sample layer, float weight, boolean priority) {}
    record Input(float speed, float ratio, float yaw, float forward, float right, boolean dead,
                 boolean climbing, boolean concealed, boolean attack, boolean aiming, float recall,
                 ClientHitFeedback.Reaction reaction) {}

    private static final int MAX_ACTORS = 512;
    private static final Map<Integer, Player> PLAYERS = new LinkedHashMap<>();
    private static final Map<UUID, Double> REVIVALS = new LinkedHashMap<>();
    private static final String[] READY = {"ready", "combat", "alert", "guard"};
    private static final String[] INSPECT = {"inspect", "scan", "look", "gesture", "flourish", "weigh", "quirk", "watch", "snarl"};
    private static final String[] REVIVE = {"revive", "respawn", "rise"};

    private MotionLocomotion() {}

    static void clear() { PLAYERS.clear(); REVIVALS.clear(); }
    static void clear(int actor) { PLAYERS.remove(actor); }

    /** Received only on a confirmed life transition. Numeric IDs can change at respawn. */
    static void revive(int actor, UUID uuid) {
        if (uuid == null) return;
        if (REVIVALS.size() >= MAX_ACTORS) REVIVALS.remove(REVIVALS.keySet().iterator().next());
        REVIVALS.put(uuid, ActorAnimatorStore.nowMs(actor));
    }

    static Sample death(Rig rig, float seconds) {
        var clip = rig.clips().get("death");
        return new Sample(clip, unit(seconds * 1000.0 / duration(clip)));
    }

    static State select(int actor, Rig rig, String style, double nowMs, float age, float stride, float speed) {
        var level = actor < 0 ? null : Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(actor) instanceof LivingEntity entity)) {
            // Detached inventory portraits, distant proxies and static copies have no action history.
            var clip = rig.clips().get(speed > .01F ? "move" : "idle");
            return new State(new Sample(clip, cycle(nowMs / duration(clip))), null, 0, false);
        }
        var uuid = entity.getUUID();
        Player player = PLAYERS.get(actor);
        if (player == null || player.rig != rig || !player.owner.equals(uuid)
                || nowMs < player.time || nowMs - player.time > 750) {
            if (PLAYERS.size() >= MAX_ACTORS) PLAYERS.remove(PLAYERS.keySet().iterator().next());
            player = new Player(rig, uuid);
            PLAYERS.put(actor, player);
        }
        Double born = REVIVALS.remove(uuid);
        if (born != null) player.reviveAt = born;
        if (player.time == nowMs && born == null) return player.state;

        float yaw = entity.yBodyRot;
        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
        double distance = Math.hypot(dx, dz);
        float fwd = 1, right = 0;
        if (distance > .0001) {
            double a = Math.toRadians(yaw);
            fwd = (float)((dz * Math.cos(a) - dx * Math.sin(a)) / distance);
            right = (float)((-dx * Math.cos(a) - dz * Math.sin(a)) / distance);
        }
        boolean climbing = rig.clips().containsKey("climb_wall") && MonsterCostumePose.climbingSpider(entity);
        boolean concealed = switch (style) {
            case "silverfish" -> ClientStatusCounts.count(actor, "silverfish_burrowed_v23") > 0
                    || dev.mobarena.fullmod.visual.SkeletonVisuals.hasStatus(actor, "silverfish_burrowed_v23");
            case "creeper" -> CreeperVeil.active(actor);
            default -> false;
        };
        boolean attacking = PlayerActions.actionView(actor) != null || PlayerActions.basicView(actor) != null;
        boolean aiming = entity == Minecraft.getInstance().player && SkeletonClient.lockedBasicTarget() >= 0;
        return player.update(nowMs, new Input(speed, HeroMovementSpeed.ratio(entity), yaw, fwd, right,
                !entity.isAlive() || entity.deathTime > 0, climbing, concealed, attacking, aiming,
                RecallVisuals.progress(actor), ClientHitFeedback.reaction(actor)));
    }

    private static double duration(Clip clip) { return (clip.frames() - 1) * 1000.0 / clip.fps(); }
    private static float cycle(double phase) { return (float)(phase - Math.floor(phase)); }
    private static float unit(double value) { return (float)Math.clamp(value, 0.0, 1.0); }
    private static Clip first(Rig rig, String... names) {
        for (var name : names) {
            var c = rig.clips().get(name);
            if (c != null) return c;
        }
        return null;
    }

    private static boolean hardControl(ClientHitFeedback.Reaction event) {
        if (event == null || !event.kind().equals("control")) return false;
        return switch (event.detail()) {
            case "stun", "sleep", "suppression", "airborne", "grab", "fear", "charm" -> true;
            default -> false;
        };
    }

    /** The caller owns one player per visible entity. Pose selection never drives entity physics. */
    static final class Player {
        final UUID owner;
        final Rig rig;
        final Clip idle, ready, inspect, walk, move, sprint, revive, hit;
        final HeroGait gait = new HeroGait();
        private State state;
        private Sample current, previous;
        private double time = Double.NaN, blendStart, blendLength, idleStart, movementPhase, stoppedAt = Double.NEGATIVE_INFINITY;
        private double combatEnd, turnEnd, startledEnd, inspectAt;
        private double deadAt = Double.NaN, reviveAt = Double.NaN, hurtAt = Double.NEGATIVE_INFINITY;
        private double hitProgress = 1;
        private float lastYaw, turnDistance;
        private double turnWindow;
        private boolean moving;
        private Clip impact, gesture, turn;
        private int idleCount;

        Player(Rig rig, UUID owner) {
            this.owner = owner;
            this.rig = rig;
            idle = rig.clips().get("idle");
            ready = first(rig, READY);
            inspect = first(rig, INSPECT);
            move = rig.clips().get("move");
            walk = first(rig, "walk", "glide_slow");
            sprint = first(rig, "sprint", "sprint_dive", "sprint_prowl");
            revive = first(rig, REVIVE);
            hit = first(rig, "hurt", "hit");
        }

        State update(double now, Input in) {
            if (time == now && state != null) return state;
            double dt = Double.isNaN(time) ? 0 : Math.max(0, now - time);
            if (Double.isNaN(time)) {
                lastYaw = in.yaw;
                turnWindow = now;
                idleStart = now;
                inspectAt = now + 7300 + Math.floorMod(owner.hashCode(), 3700);
            }
            time = now;
            gait.advance(now, in.ratio, in.speed);
            boolean wasMoving = moving;
            moving = in.speed > (moving ? .015F : .05F) || in.climbing;
            if (!moving && wasMoving) {
                stoppedAt = now;
                if (rig.clips().containsKey("watch")) startledEnd = now + 1300;
            }
            updateTurn(now, dt, in.yaw);
            if (in.dead) {
                if (Double.isNaN(deadAt)) deadAt = now;
                reviveAt = Double.NaN;
                return blend(death(rig, (float)((now - deadAt) / 1000.)), 60, true);
            }
            if (!Double.isNaN(deadAt)) {
                deadAt = Double.NaN;
                if (Double.isNaN(reviveAt)) reviveAt = now;
            }
            if (in.attack || in.reaction != null) combatEnd = now + 2600;
            if (in.aiming) combatEnd = Math.max(combatEnd, now + 600);
            if (moving || in.attack || in.reaction != null || in.recall >= 0 || in.concealed) {
                inspectAt = now + 8500;
                gesture = null;
                reviveAt = Double.NaN;
            }
            if (hardControl(in.reaction)) {
                Clip stun = rig.clips().get("stun");
                // The skeleton's hit recoil includes a crouched, dazed contact pose.
                if (stun == null) return blend(new Sample(hit, unit((double)hit.contact() / (hit.frames() - 1))), 65, true);
                double phase = in.reaction.progress();
                if (stun.loop()) phase = cycle((now - idleStart) / duration(stun));
                return blend(new Sample(stun, unit(phase)), 65, true);
            }
            if (in.recall >= 0) return blend(new Sample(rig.clips().get("recall"), unit(in.recall)), 110, true);
            if (!Double.isNaN(reviveAt)) {
                double elapsed = now - reviveAt;
                if (elapsed >= 0 && elapsed < duration(revive))
                    return blend(new Sample(revive, unit(elapsed / duration(revive))), 50, false);
                reviveAt = Double.NaN;
            }
            updateImpact(in);
            if (impact != null && now - hurtAt < duration(impact))
                return blend(new Sample(impact, unit((now - hurtAt) / duration(impact))), 42, false);

            if (in.concealed && !moving && rig.clips().containsKey("burrow_idle"))
                return blend(loop(rig.clips().get("burrow_idle")), 160, false);
            if (in.concealed && !moving && rig.clips().containsKey("lurk"))
                return blend(loop(rig.clips().get("lurk")), 120, false);
            if (moving || turn != null) {
                Clip locomotion = locomotion(in, turn);
                // Continuous velocity-proportional stride cadence scaling for deep slows & high haste
                // (preserving exact 1.0x authored cadence inside the normal tier and retaining foot phase across switches).
                double speedMult = 1.0;
                if (locomotion == walk && in.ratio < 0.78) {
                    speedMult = Math.clamp(Math.max(0.45, in.ratio) / 0.78, 0.65, 1.0);
                } else if (locomotion == sprint && in.ratio > 1.32) {
                    speedMult = Math.clamp(in.ratio / 1.32, 1.0, 1.85);
                }
                if (!wasMoving && moving && now - stoppedAt > 280) movementPhase = 0;
                else movementPhase = cycle(movementPhase + (dt * speedMult) / duration(locomotion));
                float phase = (float)movementPhase;
                if (!locomotion.loop()) {
                    if (current == null || current.clip != locomotion) phase = 0;
                    else phase = unit(current.time + dt / duration(locomotion));
                }
                // Keep rapid sprint-entry & lurk-exit responsive (120ms), while giving
                // speed-buff-end / deceleration transitions (sprint -> move -> walk) a fluid 260ms ease-out.
                boolean decelerating = current != null && current.clip != locomotion
                        && (current.clip == sprint || (current.clip == move && locomotion == walk));
                return blend(new Sample(locomotion, phase), decelerating ? 260 : 120, false);
            }
            if (now < startledEnd) return blend(loop(rig.clips().get("watch")), 180, false);
            if (now < combatEnd) return blend(loop(ready), current != null && current.clip == sprint ? 260 : 195, false);
            if (now >= inspectAt) {
                idleStart = now;
                boolean taunt = (idleCount++ & 1) == 1 && rig.clips().containsKey("taunt");
                gesture = taunt ? rig.clips().get("taunt") : inspect;
                if (idleCount == 1 && rig.clips().containsKey("draw")) gesture = rig.clips().get("draw");
                inspectAt = now + 13500;
            }
            if (gesture != null && now - idleStart < duration(gesture))
                return blend(loop(gesture), 200, false);
            return blend(loop(idle), current != null && current.clip == sprint ? 260 : 210, false);
        }

        private static boolean isGait(Clip c) {
            if (c == null) return false;
            return switch (c.id()) {
                case "walk", "glide_slow", "move", "sprint", "sprint_dive", "sprint_prowl",
                        "strafe", "strafe_l", "strafe_r", "strafe_left", "strafe_right", "retreat", "back", "sidestep" -> true;
                default -> false;
            };
        }

        private void updateImpact(Input in) {
            var event = in.reaction;
            if (event == null || event.kind().equals("control")) {
                hitProgress = 1;
                return;
            }
            if (event.progress() < hitProgress) {
                double a = Math.toRadians(in.yaw);
                double lateral = event.dx() * Math.cos(a) + event.dz() * Math.sin(a);
                impact = Math.abs(lateral) > .6 ? rig.clips().getOrDefault("hit_side", hit) : hit;
                double window = event.kind().equals("hit") || event.kind().equals("shield_break") ? 300 : 250;
                hurtAt = time - event.progress() * window;
            }
            hitProgress = event.progress();
        }

        private Sample loop(Clip clip) {
            return new Sample(clip, cycle((time - idleStart) / duration(clip)));
        }

        private void updateTurn(double now, double dt, float yaw) {
            float d = (yaw - lastYaw) % 360;
            if (d > 180) d -= 360;
            if (d < -180) d += 360;
            lastYaw = yaw;
            // Banks are moving cycles. A planted pivot needs a full shot, but
            // it must yield to forward motion as soon as the player steps off.
            if (turn != null && (now >= turnEnd || moving != turn.loop())) turn = null;
            if (now - turnWindow > 135) {
                turnWindow = now;
                turnDistance = 0;
            }
            if (dt > 135) return; // A stale off-screen yaw is not a sudden turn.
            turnDistance += d;
            if (Math.abs(turnDistance) >= 30) {
                Clip c = turnDistance < 0 ? first(rig, "turn_l", "bank_l", "turn")
                        : first(rig, "turn_r", "bank_r", "turn");
                turnDistance = 0;
                if (c != null && c.loop() == moving && (c.loop() || turn == null)) {
                    turn = c;
                    turnEnd = now + (c.loop() ? 330 : duration(c));
                }
            }
        }

        private Clip locomotion(Input in, Clip turn) {
            if (in.climbing && rig.clips().containsKey("climb_wall")) return rig.clips().get("climb_wall");
            if (turn != null) return turn;
            if (gait.tier() == HeroGait.Tier.FAST) return sprint;
            if (gait.tier() == HeroGait.Tier.SLOW) return walk;
            if (in.forward < -.65F) {
                Clip back = first(rig, "retreat", "back");
                if (back != null) return back;
            }
            if (Math.abs(in.right) > .67F) {
                Clip side = in.right < 0 ? first(rig, "strafe_left", "strafe_l", "strafe", "sidestep")
                        : first(rig, "strafe_right", "strafe_r", "strafe", "sidestep");
                if (side != null) return side;
            }
            return move;
        }

        private State blend(Sample target, double ms, boolean priority) {
            if (current != null && current.clip != target.clip) {
                // Keep advancing the outgoing gait phase if returning mid-blend to prevent pose popping.
                if (previous != null && previous.clip == target.clip && state != null && state.layer != null) {
                    float rem = Math.clamp(1f - state.weight, 0f, 1f);
                    previous = current;
                    blendLength = ms;
                    blendStart = time - ms * rem;
                } else {
                    previous = state != null && state.layer != null && state.weight < .35F ? state.base : current;
                    blendStart = time;
                    blendLength = ms;
                }
            }
            current = target;
            if (previous == null || previous.clip == target.clip || time - blendStart >= blendLength) {
                previous = null;
                return state = new State(target, null, 0, priority);
            }
            // Keep outgoing looping clip advancing smoothly during cross-fade so legs never freeze mid-transition!
            Sample from = previous;
            if (from.clip.loop() && isGait(from.clip) && isGait(target.clip)) {
                from = new Sample(from.clip, target.time);
            }
            float t = unit((time - blendStart) / blendLength);
            return state = new State(from, target, t * t * (3 - 2 * t), priority);
        }
    }
}
