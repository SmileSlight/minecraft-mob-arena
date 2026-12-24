package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Authored variations for the first motion batch. One instance per actor/hero incarnation.
 * No animation can initiate a cast, spend a charge, or infer a target from proximity.
 */
final class MotionVariantsOne {
    private static final double NEVER = Double.NEGATIVE_INFINITY;

    private int basicSerial = Integer.MIN_VALUE, actionSerial = Integer.MIN_VALUE;
    private String basicClip, actionClip, actionSkill;
    private boolean actionWindup, ambushUsed, parrying, countered, sandEntered, rescued;
    private double parryEnd = NEVER, graceEnd = NEVER, sandEnterEnd = NEVER;
    private int fieldSerial, jumpSerial, flagsSerial, flags, payoutSerial;
    private double fieldEnd = NEVER, fieldX, fieldZ, veilEnd = NEVER;
    private boolean jumpInPlace, shortSalvo;
    private double toxicAt = NEVER, spreadEnd = NEVER, stormEnd = NEVER, guardEnd = NEVER;
    private double ragnarokEnd = NEVER, drownedSwimEnd = NEVER, breezeWallEnd = NEVER, huskStormEnd = NEVER;
    private boolean lightPop;
    private int guardActor, wallSerial = Integer.MIN_VALUE, controlSerial = Integer.MIN_VALUE;
    private int healedAlly = Integer.MIN_VALUE, struckEnemy = Integer.MIN_VALUE, markedHit = Integer.MIN_VALUE;
    private double coinEnd = NEVER, harvestEnd = NEVER, checkedFeedback = NEVER;
    private int executeSerial = Integer.MIN_VALUE;
    private long lastFeedback;
    private int ironTarget = -1;
    private double lockEnd = NEVER;
    private double stepGap = Double.POSITIVE_INFINITY, previousStep = NEVER;
    private double summonBlast = NEVER;
    private final Sequence q = new Sequence(), e = new Sequence(), salvo = new Sequence();
    private String chargeId;
    private long chargeTick;
    private int chargeDuration, releasedSerial;
    private String chargeClip;

    /** Count distinct server casts, never frames or repeated packets from the same cast. */
    static final class Sequence {
        private int serial = Integer.MIN_VALUE, count, ordinal;
        private double last = NEVER;
        void accept(int id, double now, double window, int max) {
            if (id == serial) return;
            serial = id;
            ordinal++;
            count = now >= last && now - last <= window && count < max ? count + 1 : 1;
            last = now;
        }
        int count(int id) { return id == serial ? count : 0; }
        boolean alternate(int id) { return id == serial && (ordinal & 1) == 0; }
    }

    void cue(Wire.Cue cue, String skill, double nowMs) {
        if (skill == null || skill.isEmpty()) return;
        int phase = cue.phase(), id = cue.serial();
        if (phase == Wire.CUE_CANCEL) {
            if (skill.equals(chargeId)) chargeId = null;
            if (id == fieldSerial) fieldEnd = NEVER;
            if (skill.equals("sidestep")) countered = true;
            return;
        }
        if (phase == Wire.CUE_FIELD_END) {
            if (id == fieldSerial) fieldEnd = NEVER;
            return;
        }
        if (phase == Wire.CUE_FIELD_START && (skill.equals("warrant") || skill.equals("w"))) {
            fieldSerial = id;
            fieldX = cue.x();
            fieldZ = cue.z();
            fieldEnd = nowMs + ms(cue.duration(), cue.actor());
            sandEntered = false;
        }
        if (phase == Wire.CUE_WINDUP || phase == Wire.CUE_CAST || phase == Wire.CUE_FIELD_START) {
            if (flagsSerial != id) flags = 0;
            flagsSerial = id;
            flags |= cue.flags();
        }
        if (phase == Wire.CUE_WINDUP) {
            if (skill.equals("pierce_lance") || skill.equals("lunge")) {
                if (chargeId == null || !chargeId.equals(skill) || cue.duration() >= chargeDuration) {
                    chargeId = skill;
                    chargeTick = cue.serverTick();
                    chargeDuration = cue.duration();
                }
            }
            if (skill.equals("carrion")) {
                jumpSerial = id;
                jumpInPlace = near(cue.actor(), cue.x(), cue.z(), .55);
            }
            if (skill.equals("payout")) {
                payoutSerial = id;
                float available = resource(cue.actor());
                shortSalvo = available >= 40 && available < 60;
            }
        }
        if ((phase == Wire.CUE_CAST || phase == Wire.CUE_FIELD_START || phase == Wire.CUE_PROJECTILE)
                && skill.equals(chargeId)) {
            releasedSerial = id;
            chargeClip = chargeRelease(skill, cue.serverTick() - chargeTick, chargeDuration);
            chargeId = null;
        }
        if (skill.equals("parry_counter")) {
            countered = true;
            parryEnd = NEVER;
        }
        if (phase == Wire.CUE_CAST) {
            switch (skill) {
                case "q" -> q.accept(id, nowMs, 1200, 2);
                case "salvo" -> salvo.accept(id, nowMs, 1500, 3);
                case "e" -> {
                    if (e.count(id) == 0) {
                        stepGap = nowMs - previousStep;
                        previousStep = nowMs;
                    }
                    e.accept(id, nowMs, 3000, 2);
                    veilEnd = nowMs + 2500;
                }
                case "sidestep" -> countered = false;
            }
        }
        if (skill.equals("watch") && (phase == Wire.CUE_CAST || phase == Wire.CUE_IMPACT)
                && cue.actor() >= 0) {
            ironTarget = ClientStatusCounts.cueTarget(cue.actor(), id, -1);
            lockEnd = nowMs + 1200;
        }
    }

    static String chargeRelease(String id, long elapsed, int duration) {
        if (elapsed < 0 || duration <= 0 || elapsed >= duration) return null;
        return switch (id) {
            case "pierce_lance" -> "q_short";
            case "lunge" -> elapsed * 26 < (long)duration * 11 ? "q_tap" : null;
            default -> null;
        };
    }

    void returning(Wire.Region message, double nowMs) {
        // ArenaSkills marks only actual obstacle redirects; a normal turnaround is part of the path.
        if (message.mode() == Wire.REGION_REDIRECT && (message.flags() & Wire.REGION_RETURNING) != 0
                && ms(message.age(), message.actor()) <= 400) wallSerial = message.serial();
    }

    void fx(Wire.Fx fx, double nowMs) {
        switch (fx.kind()) {
            case "visual:v19_ricochet" -> coinEnd = nowMs + 1550;
            case "visual:v19_summon_blast" -> {
                if (fx.dy() > .5F) summonBlast = nowMs;
            }
            case "visual:v20_frost_chain" -> {
                // First tether is 10 legacy ticks. The later wave is a separate 12-tick beam per victim.
                if (Math.abs(ms(fx.duration(), fx.owner()) - 600) < 25 && nowMs >= spreadEnd)
                    spreadEnd = nowMs + 800;
            }
            case "visual:v20_toxic_pop" -> {
                if (nowMs - toxicAt > 120) lightPop = true;
                lightPop &= fx.dx() > 0 && fx.dx() < 2;
                toxicAt = nowMs;
            }
            case "visual:v20_crowstorm" -> stormEnd = nowMs + ms(fx.duration(), fx.owner());
            case "visual:v20_sky_strike" -> {
                guardActor = fx.owner();
                guardEnd = near(guardActor, fx.x(), fx.z(), fx.dx()) ? nowMs + 800 : NEVER;
            }
            case "visual:v23_brute_ragnarok" -> ragnarokEnd = fx.duration() > 0 ? nowMs + ms(fx.duration(), fx.owner()) : NEVER;
            case "visual:v23_drowned_swim" -> drownedSwimEnd = fx.duration() > 0 ? nowMs + ms(fx.duration(), fx.owner()) : NEVER;
            case "visual:v23_breeze_windwall" -> breezeWallEnd = fx.duration() > 0 ? nowMs + Math.min(900, ms(fx.duration(), fx.owner())) : NEVER;
            case "visual:v23_husk_quicksand" -> {
                fieldX = fx.x();
                fieldZ = fx.z();
                fieldEnd = fx.duration() > 0 ? nowMs + ms(fx.duration(), fx.owner()) : NEVER;
                sandEntered = false;
            }
            case "visual:v23_husk_sandstorm" -> huskStormEnd = fx.duration() > 0 ? nowMs + ms(fx.duration(), fx.owner()) : NEVER;
        }
    }

    String basic(int actor, String style, PlayerActions.BasicView basic, double nowMs) {
        if (basicSerial == basic.serial()) return basicClip;
        basicSerial = basic.serial();
        basicClip = switch (style) {
            case "stray" -> has(actor, "stray_overcharge_v20") ? "w_attack" : null;
            case "bogged" -> {
                boolean ambush = has(actor, "bogged_ambush_as_v20");
                boolean first = ambush && !ambushUsed;
                ambushUsed = ambush;
                if (first) yield "q_exit";
                if (has(actor, "bogged_barrage_v20")) yield "r_loop";
                yield has(actor, "camouflage") ? "low_attack" : null;
            }
            case "illusioner" -> !moving(actor) ? "stationary" : null;
            case "parched" -> has(actor, "parched_as_v20") ? "duet" : null;
            case "piglin_brute" -> furious(actor) ? "flurry" : null;
            default -> null;
        };
        return basicClip;
    }

    String variant(int actor, String style, String base, PlayerActions.ActionView action, double nowMs) {
        int id = action.serial();
        String skill = action.skill();
        if (actionSerial != id || actionWindup != action.windup() || !skill.equals(actionSkill)) {
            actionSerial = id;
            actionSkill = skill;
            actionWindup = action.windup();
            actionClip = choose(actor, style, base, id, nowMs);
        }
        // These decisions can arrive after windup. Keep the resolved choice through recovery.
        if (style.equals("breeze") && base.equals("q") && id == wallSerial) actionClip = "q_wall";
        if (style.equals("piglin") && base.equals("e") && nowMs < coinEnd) actionClip = "ricochet";
        if (style.equals("creaking") && base.equals("q")) {
            feedback(actor, style, nowMs);
            if (id == controlSerial) actionClip = "root_bind";
        }
        if (style.equals("zombie_villager") && base.equals("w")) {
            feedback(actor, style, nowMs);
            if (id == healedAlly) actionClip = id == struckEnemy ? null : "rescue";
        }
        if (style.equals("zombified_piglin") && base.equals("q")) {
            feedback(actor, style, nowMs);
            if (id == markedHit) actionClip = "marked";
        }
        if (style.equals("evoker") && base.equals("e") && !action.windup() && action.phase() > .5F && local(actor))
            actionClip = nowMs - summonBlast > 1000 ? "e_solo" : null;
        if (base.equals("r") && (style.equals("vindicator") || style.equals("wither_skeleton"))) {
            feedback(actor, style, nowMs);
            if (id == executeSerial) actionClip = "execute";
        }
        if (style.equals("bogged") && base.equals("e") && nowMs - toxicAt <= 300)
            actionClip = lightPop ? "e_light" : null;
        if (style.equals("wither_skeleton") && base.equals("w") && parry(actor)) {
            parrying = true;
            return "parry";
        }
        if (style.equals("warden") && base.equals("e") && actor >= 0) {
            int count = ClientStatusCounts.impactCount(actor, id, "sculk_echo");
            if (count >= 3) actionClip = "terror";
            else if (count == 1) actionClip = "trace";
        }
        if (style.equals("iron_golem") && base.equals("r") && actor >= 0 && nowMs < lockEnd) {
            if (ironTarget < 0) ironTarget = ClientStatusCounts.cueTarget(actor, id, -1);
            if (has(ironTarget, "suppression")) return "lock";
        }
        return actionClip;
    }

    private String choose(int actor, String style, String base, int id, double nowMs) {
        int cueFlags = flagsSerial == id ? flags : 0;
        return switch (style) {
            case "stray" -> base.equals("q") && id == releasedSerial ? chargeClip : null;
            case "illusioner" -> base.equals("r") && solo(actor, 10) ? "r_solo" : null;
            case "piglin" -> base.equals("r") && shortSalvo && payoutSerial == id ? "short_salvo" : null;
            case "piglin_brute" -> base.equals("q") && furious(actor) ? "rupture" : null;
            case "zombified_piglin" -> base.equals("q") && marked(actor, id, "zombified_piglin_grudge") ? "marked" : null;
            case "husk" -> base.equals("q") && inSand(actor, nowMs) ? "boost" : null;
            case "mutant_zombie" -> {
                if (base.equals("q") && id == releasedSerial) yield chargeClip;
                yield base.equals("r") && jumpSerial == id && jumpInPlace ? "r_place" : null;
            }
            case "iron_golem" -> base.equals("w") && solo(actor, 6.5) ? "self" : null;
            case "giant" -> {
                if (base.equals("q") && q.alternate(id)) yield "q_left";
                yield base.equals("e") && moving(actor) ? "e_step" : null;
            }
            case "drowned" -> {
                if (base.equals("w") && ((cueFlags & Wire.CUE_EMPOWERED) != 0 || has(actor, "drowned_surge_v13")))
                    yield "longrush";
                yield base.equals("e") && solo(actor, 3.5) ? "self" : null;
            }
            case "witch" -> {
                if (base.equals("e") && moving(actor)) yield "mix";
                if (!base.equals("q")) yield null;
                if (has(actor, "witch_brew_frost_v19")) yield "ice";
                if (has(actor, "witch_brew_nectar_v19")) yield "rose";
                yield q.count(id) == 2 ? "double" : null;
            }
            case "zombie_villager" -> base.equals("e") && solo(actor, 4.2) ? "guard" : null;
            case "charged_creeper" -> base.equals("w") && marked(actor, id, "volicreeper_wound_v20") ? "w_return" : null;
            case "vex" -> {
                if (base.equals("w") && moving(actor)) yield "w_glide";
                boolean phase = has(actor, "void_phase_v18") || has(actor, "ethereal") || has(actor, "vex_wall_phase_v23");
                if (base.equals("e") && (phase || (cueFlags & Wire.CUE_CONSUMED) != 0)) yield "e_phase";
                yield base.equals("q") && phase ? "q_phase" : null;
            }
            case "blaze" -> {
                if (base.equals("w") && moving(actor)) yield "vent_move";
                if (!base.equals("q")) yield null;
                yield switch (salvo.count(id)) {
                    case 2 -> "q_pair";
                    case 3 -> "q_fan";
                    default -> null;
                };
            }
            case "breeze" -> base.equals("e") && e.count(id) == 2 ? (stepGap <= 650 ? "e_pair" : "e_second") : null;
            default -> null;
        };
    }

    String sustained(int actor, String style, double nowMs) {
        return switch (style) {
            case "stray" -> nowMs < spreadEnd ? "r_spread" : null;
            case "bogged" -> {
                if (!has(actor, "bogged_ambush_as_v20")) ambushUsed = false;
                yield has(actor, "camouflage") && moving(actor) ? "q_move" : null;
            }
            case "piglin_brute" -> (furious(actor) || nowMs < ragnarokEnd) ? (moving(actor) ? "rush" : "seethe") : null;
            case "wither_skeleton" -> {
                boolean active = parry(actor);
                if (parrying && !active && !countered) parryEnd = nowMs + 550;
                parrying = active;
                yield active ? "parry" : nowMs < parryEnd ? "w_miss" : null;
            }
            case "zombified_piglin" -> {
                if (nowMs < fieldEnd || has(actor, "zombified_piglin_revenge_lifesteal_v8")) yield "spin";
                yield moving(actor) && hunting(actor) ? "hunt" : null;
            }
            case "zombie" -> has(actor, "zombie_resilience_v6") && !moving(actor) ? "frenzy" : null;
            case "husk" -> {
                boolean regen = has(actor, "famine_regen_v18") || nowMs < huskStormEnd;
                if (!sandEntered && inSand(actor, nowMs) && regen) {
                    sandEntered = true;
                    sandEnterEnd = nowMs + 700;
                }
                if (nowMs < sandEnterEnd) yield "enter";
                yield (nowMs < veilEnd && regen || nowMs < huskStormEnd) && moving(actor) ? "veil" : null;
            }
            case "iron_golem" -> nowMs < lockEnd && has(ironTarget, "suppression") ? "lock" : null;
            case "creaking" -> has(actor, "creaking_heartwood_v18") ? "shell" : null;
            case "piglin" -> nowMs < coinEnd ? "ricochet" : null;
            case "enderman" -> {
                feedback(actor, style, nowMs);
                yield nowMs < harvestEnd ? "harvest" : has(actor, "enderman_cargo_060") ? "carry" : null;
            }
            case "drowned" -> (has(actor, "drowned_surge_v13") || nowMs < drownedSwimEnd) && moving(actor) ? "shoal" : null;
            case "vex" -> has(actor, "vex_wall_phase_v23") && moving(actor) ? "w_glide" : null;
            case "evoker" -> {
                boolean active = has(actor, "evoker_totem_grace_v19");
                if (active && !rescued) graceEnd = nowMs + 850;
                rescued = active;
                yield nowMs < graceEnd ? "r_save" : null;
            }
            // Stationary concealment belongs to the gait selector. A full-body
            // hold here would freeze all four legs even when the caster moves.
            case "creeper" -> nowMs < stormEnd ? "tempest" : null;
            case "charged_creeper" -> {
                if (actor == guardActor && nowMs < guardEnd) yield "e_guard";
                if (has(actor, "volicreeper_rush_v20")) yield "charge";
                yield has(actor, "volicreeper_stormform_v20") ? "giant" : null;
            }
            case "blaze" -> {
                float heat = resource(actor);
                yield heat >= 50 && heat < 100 || has(actor, "blaze_overheat_v23")
                        || heat < 0 && has(actor, "blaze_hot_v6") ? "hot" : null;
            }
            case "breeze" -> has(actor, "breeze_wind_curtain_v19") || nowMs < breezeWallEnd ? "counter" : null;
            default -> null;
        };
    }

    private void feedback(int actor, String style, double nowMs) {
        if (actor < 0 || nowMs - checkedFeedback < 50) return;
        checkedFeedback = nowMs;
        var events = ClientHitFeedback.visuals();
        long previous = lastFeedback;
        for (int i = events.size() - 1; i >= 0; i--) {
            var event = events.get(i).event();
            if (event.id() <= previous) break;
            lastFeedback = Math.max(lastFeedback, event.id());
            if (event.actor() != actor || !event.hero().equals(style) || event.amount() <= 0) continue;
            if (event.serial() > 0) {
                if (style.equals("creaking") && event.skill().equals("q")
                        && event.kind().equals("control") && event.detail().equals("root"))
                    controlSerial = event.serial();
                if (style.equals("zombie_villager") && event.skill().equals("w")) {
                    if (event.kind().equals("heal") && event.beneficiary() != actor) healedAlly = event.serial();
                    if (event.kind().equals("hit")) struckEnemy = event.serial();
                }
                if (style.equals("zombified_piglin") && event.skill().equals("sword") && event.kind().equals("hit")
                        && local(actor) && ClientStatusCounts.privateCount(event.target(), "zombified_piglin_grudge") > 0)
                    markedHit = event.serial();
            }
            if (style.equals("enderman") && event.kind().equals("cooldown") && event.skill().equals("rift_return"))
                harvestEnd = nowMs + 1100;
            if (event.kind().equals("hit") && event.serial() > 0 &&
                    (style.equals("vindicator") && event.skill().equals("r") && event.damageKind().equals("true")
                    || style.equals("wither_skeleton") && event.skill().equals("sentence") && event.tier().equals("execute")))
                executeSerial = event.serial();
        }
    }

    private boolean inSand(int actor, double now) {
        return now < fieldEnd && near(actor, fieldX, fieldZ, 2.6);
    }

    private static boolean marked(int actor, int serial, String key) {
        if (actor < 0) return false;
        int target = ClientStatusCounts.cueTarget(actor, serial, -1);
        if (target < 0) return false;
        return ClientStatusCounts.impactCount(actor, serial, key) > 0
                || local(actor) && ClientStatusCounts.privateCount(target, key) > 0;
    }

    private static boolean hunting(int actor) {
        if (!local(actor) || !has(actor, "haste") || !has(actor, "attack_haste")) return false;
        var owner = entity(actor);
        if (owner == null) return false;
        double dx = owner.getX() - owner.xo, dz = owner.getZ() - owner.zo;
        for (int target : ClientStatusCounts.privateEntities()) {
            if (ClientStatusCounts.privateCount(target, "zombified_piglin_grudge") <= 0) continue;
            var enemy = entity(target);
            if (enemy == null) continue;
            double x = enemy.getX() - owner.getX(), z = enemy.getZ() - owner.getZ();
            double dist = Math.hypot(x,z);
            if (dist > 0 && dist <= 10 && x * dx + z * dz >= dist * Math.hypot(dx,dz) * Math.cos(Math.toRadians(55))) return true;
        }
        return false;
    }

    private static boolean parry(int actor) {
        return actor >= 0 && PlayerActions.witherParryActive(actor);
    }

    private static boolean furious(int actor) {
        return resource(actor) >= 70 || has(actor, "piglin_brute_fury");
    }

    private static boolean has(int actor, String key) {
        return actor >= 0 && ClientStatusCounts.count(actor, key) > 0;
    }

    private static boolean local(int actor) {
        if (actor < 0) return false;
        var me = Minecraft.getInstance().player;
        return me != null && me.getId() == actor;
    }

    private static float resource(int actor) {
        if (!local(actor)) return -1;
        Wire.State state = SkeletonClient.state();
        return state == null || !state.active() ? -1 : state.energy();
    }

    private static Entity entity(int actor) {
        if (actor < 0) return null;
        var world = Minecraft.getInstance().level;
        return world == null ? null : world.getEntity(actor);
    }

    private static boolean near(int actor, double x, double z, double radius) {
        var owner = entity(actor);
        if (owner == null || radius <= 0) return false;
        double dx = owner.getX() - x, dz = owner.getZ() - z;
        return dx * dx + dz * dz <= radius * radius;
    }

    private static boolean moving(int actor) {
        var owner = entity(actor);
        if (owner == null) return false;
        double dx = owner.getX() - owner.xo, dz = owner.getZ() - owner.zo;
        return dx * dx + dz * dz > .000001;
    }

    private static boolean solo(int actor, double radius) {
        // Only the local caster has a complete view of nearby allies under fog of war.
        if (!local(actor) || !(entity(actor) instanceof Player caster)) return false;
        for (var other : caster.level().players()) {
            if (other == caster || !other.isAlive() || other.isSpectator()) continue;
            if (ClientArenaGeometry.allied(caster, other) && near(actor, other.getX(), other.getZ(), radius))
                return false;
        }
        return true;
    }

    private static double ms(int ticks, int actor) {
        return ticks * (actor < 0 ? EngineClock.msPerTick() : EngineClock.msPerTick(Minecraft.getInstance().level));
    }
}
