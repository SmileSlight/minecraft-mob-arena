package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.SummonerBook;
import dev.mobarena.fullmod.movement.ArenaLanding;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One room participant. Lifetimes use the room's paused engine clock, not server uptime.
 * Offensive effects are stored on the victim, so cleanse and death invalidate pending pulses. */
final class SummonerRuntime {
    private static final String IGNITE = "summoner_ignite", EXHAUST = "summoner_exhaust";
    private final SummonerTimers timers = new SummonerTimers();
    private record Channel(String spell, int base, Vec3 origin, Vec3 cursor, LivingEntity anchor,
                           long began, long end, boolean unleashed) {}
    private record Fire(UUID owner, int side, int damage, long start) {}
    private Channel channel;
    private Fire fire;
    private int pulses;
    long ghostUntil, exhaustUntil;

    private static int seconds(Gear g) { return g.room.age() / MatchPhaseClock.SECOND; }
    private static double haste(Gear g) { return g.stat("summoner_haste"); }
    private static List<String> pair(Gear g) { return g.room.runes().spells(g.p.getUUID()); }

    private BattleLoadout.Slot slot(Gear g, List<String> pair, int index, double haste) {
        String id = timers.spell(pair, index, g.runes.has("hexflash"), g.now);
        int remaining = timers.remaining(id, g.now, g.lastCombat);
        int total = timers.total(id, g.now, SummonerBook.cooldown(id, seconds(g)), haste);
        return new BattleLoadout.Slot(id, MatchItems.find(id).name(), true, remaining, total);
    }

    List<BattleLoadout.Slot> slots(Gear g) {
        var pair = pair(g);
        if (!SummonerBook.valid(pair)) return List.of();
        double haste = haste(g);
        timers.recharge(g.now, haste);
        return List.of(slot(g, pair, 0, haste), slot(g, pair, 1, haste));
    }

    int charges(Gear g) {
        timers.recharge(g.now, haste(g));
        return timers.charges();
    }

    void write(Gear g, JsonObject root) {
        var pair = pair(g);
        root.addProperty("smiteCharges", charges(g));
        root.addProperty("smiteRecharge", timers.left("smite", g.now));
        root.addProperty("smiteTotal", timers.total("smite", g.now, 15, haste(g)));
        root.addProperty("smiteDamage", g.quest().smiteDamage(g));
        root.addProperty("flashRecharge", timers.left("blink", g.now));
        root.addProperty("flashTotal", timers.total("blink", g.now, 300, haste(g)));
        root.addProperty("spellbook", g.runes.has("spellbook"));
        if (g.runes.has("spellbook")) {
            root.addProperty("spellbookCd", timers.swapLeft(seconds(g), g.now));
            root.addProperty("spellbookSlot", timers.swapped());
            var options = new JsonArray();
            for (String id : timers.choices(pair)) options.add(id);
            root.add("spellbookUnused", options);
        }
        if (channel != null) {
            root.addProperty("spellChannel", channel.spell);
            root.addProperty("spellRemain", Math.max(0, channel.end - g.now));
            root.addProperty("spellTotal", channel.end - channel.began);
        }
    }

    String swap(Gear g, String request) {
        if (!g.runes.has("spellbook") || request == null || request.length() < 3 || request.length() > 16
                || request.charAt(1) != ':' || !SummonerBook.valid(pair(g))) return "未启用启封的秘籍";
        if (channeling() || timers.swapped() >= 0) return "请先使用当前的临时技能";
        if (timers.swapLeft(seconds(g), g.now) > 0) return "启封的秘籍尚未就绪";
        String id = request.substring(2);
        return timers.swap(pair(g), request.charAt(0) - '0', id, seconds(g), g.now) ? "" : "本轮无法替换为该技能";
    }

    static boolean survivesKnockout(String lease) { return IGNITE.equals(lease) || EXHAUST.equals(lease); }

    boolean channeling() { return channel != null; }
    void interrupt(MatchRoom room) {
        if (channel != null && channel.anchor != null) room.teleportChanged();
        channel = null;
    }

    void collectTeleport(Gear g, TeleportMarkers markers) {
        var cast = channel;
        if (cast != null && cast.anchor != null && SummonerTargets.live(g.p)
                && SummonerTargets.validAnchor(g, cast.anchor))
            markers.add(cast.anchor.getId(), cast.began, cast.end);
    }
    boolean ignited(long now) { return fire != null && now - fire.start < EngineClock.secondsToTicks(5); }
    boolean trueSight(int side, long now) { return ignited(now) && fire.side == side; }

    boolean cast(Gear g, int index, float yaw, float pitch, Vec3 point, int anchorId) {
        if (index < 0 || index > 1 || !Float.isFinite(yaw) || !Float.isFinite(pitch) || channel != null
                || !SummonerTargets.live(g.p) || !SummonerBook.valid(pair(g))
                || point != null && !Double.isFinite(point.lengthSqr())) return false;
        var slot = slots(g).get(index);
        if (slot.cooldownTicks() != 0) return false;
        String id = slot.id();
        if (anchorId >= 0 && !"teleport".equals(id)) return false;
        int base = SummonerBook.cooldown(id, seconds(g));
        double haste = haste(g);
        Vec3 direction = point == null ? ArenaGeometry.basicHeading(g.p, Vec3.directionFromRotation(pitch, yaw))
                : TargetCastRules.cursorHeading(g.p.position(), point);
        boolean accepted = switch (id) {
            case "blink" -> blink(g, direction, point, id);
            case "hexflash", "teleport" -> begin(g, id, base, direction, point, anchorId);
            case "ignite", "exhaust", "smite" -> attack(g, id, SummonerTargets.hostile(g, id, direction, point));
            case "heal" -> {
                ArenaStatuses.remove(g.p, "grievous");
                ServerPlayer ally = SummonerTargets.patient(g, point);
                restore(g, g.p);
                if (ally != null) restore(g, ally);
                yield true;
            }
            case "barrier" -> {
                boolean shielded = g.shield(g.p, "summoner_barrier", SummonerBook.barrier(g.level()), 2.5);
                if (shielded) burst(g.room, g.p, ParticleTypes.WAX_ON);
                yield shielded;
            }
            case "cleanse" -> cleanse(g);
            case "ghost" -> {
                ghostUntil = g.now + g.ticks(10);
                g.bonus("summoner_ghost", "move_speed", SummonerBook.ghost(g.level()), 10);
                burst(g.room, g.p, ParticleTypes.CLOUD);
                yield true;
            }
            default -> false;
        };
        if (!accepted) return false;
        timers.cast(index, id, base, haste, g.now);
        MatchRooms.cancelRecall(g.p);
        if (channel == null) g.runes.summoned(g, id, base);
        if (g.dirty) MatchEconomy.refresh(g.p);
        if (channel != null && channel.anchor == null && !MatchBot.isBot(g.p)) MatchRooms.sendView(g.p, g.room, "", false);
        return true;
    }

    private static void restore(Gear g, ServerPlayer receiver) {
        ArenaServer.heal(g.p, receiver, SummonerBook.heal(g.level()));
        g.buff(receiver, "haste", .30, 1);
        burst(g.room, receiver, ParticleTypes.HEART);
    }

    private boolean cleanse(Gear g) {
        if (ArenaStatuses.has(g.p, "airborne") || ArenaStatuses.has(g.p, "suppression")) return false;
        fire = null;
        exhaustUntil = 0;
        ArenaStatuses.releaseLease(g.p, IGNITE, 0, g.now);
        ArenaStatuses.releaseLease(g.p, EXHAUST, 0, g.now);
        ArenaStatuses.cleanse(g.p, "control");
        g.bonus("summoner_cleanse", "tenacity", .65, 3);
        burst(g.room, g.p, ParticleTypes.END_ROD);
        return true;
    }

    private static boolean attack(Gear g, String id, LivingEntity target) {
        if (target == null) return false;
        boolean hero = target instanceof ServerPlayer;
        if ("smite".equals(id)) {
            double damage = hero ? 40 : g.quest().smiteDamage(g);
            if (!ArenaServer.damage(g.p, target, damage, "true_execute", false, "summoner")) return false;
            if (hero && SummonerTargets.live(target)) g.buff(target, "slow", .2, 2);
            burst(g.room, target, ParticleTypes.ELECTRIC_SPARK);
            return true;
        }
        if (!(target instanceof ServerPlayer enemy) || ArenaStatuses.immune(enemy, "true")) return false;
        SummonerRuntime victim = MatchEconomy.spells(enemy);
        if (victim == null) return false;
        if ("ignite".equals(id)) {
            // One shared burn per target. Reapplication refreshes instead of stacking damage.
            victim.fire = new Fire(g.p.getUUID(), g.room.side(g.p), SummonerBook.ignite(g.level()), g.now);
            victim.pulses = 0;
            ArenaStatuses.apply(g.p, enemy, "grievous", .40, 100, 1, IGNITE, 1, false, g.now);
            burst(g.room, enemy, ParticleTypes.FLAME);
        } else {
            // A leased layer keeps the full duration and can be removed without touching another spell's weaken.
            boolean slow = ArenaStatuses.apply(g.p, enemy, "slow", .4, 60, 1, EXHAUST, 1, false, g.now);
            boolean weak = ArenaStatuses.apply(g.p, enemy, "weaken", .35, 60, 1, EXHAUST, 1, false, g.now);
            if (!slow && !weak) return false;
            victim.exhaustUntil = g.now + g.ticks(3);
            burst(g.room, enemy, ParticleTypes.SMOKE);
        }
        return true;
    }

    private void igniteTick(Gear victim) {
        Fire burn = fire;
        if (burn == null || victim.now < burn.start + victim.ticks(pulses + 1)) return;
        var source = victim.room.players().stream().filter(p -> burn.owner.equals(p.getUUID())
                && victim.room.side(p) == burn.side && p.level() == victim.p.level()).findFirst().orElse(null);
        if (source == null) {
            fire = null;
            ArenaStatuses.releaseLease(victim.p, IGNITE, 0, victim.now);
            return;
        }
        // Advance before damage callbacks, which can synchronously remove or replace the effect.
        while (fire == burn && pulses < 5 && victim.now >= burn.start + victim.ticks(pulses + 1)) {
            if (++pulses == 5) fire = null;
            if (!SummonerTargets.live(victim.p)) break;
            if (ArenaServer.damage(source, victim.p, burn.damage / 5.0, "true_execute_periodic", false, "summoner"))
                burst(victim.room, victim.p, ParticleTypes.SMALL_FLAME);
        }
    }

    private boolean begin(Gear g, String id, int base, Vec3 direction, Vec3 cursor, int anchorId) {
        boolean teleport = id.equals("teleport");
        if (!ArenaStatuses.canDash(g.p) || ServerMotion.active(g.p)) {
            if (teleport) BattleLoadout.teleportHint(g.p, "当前无法传送，请在位移或控制结束后重试");
            return false;
        }
        LivingEntity anchor = null;
        if (teleport) {
            // Never substitute another nearby unit when the selected minion or ward has died.
            if (anchorId < 0) anchor = SummonerTargets.anchor(g, cursor);
            else if (g.p.level().getEntity(anchorId) instanceof LivingEntity target
                    && SummonerTargets.validAnchor(g, target)) anchor = target;
            if (anchor == null) {
                BattleLoadout.teleportHint(g.p, "目标已失效，请重新选择友方防御塔、小兵或守卫");
                return false;
            }
        } else {
            if (blinkDestination(g.room, g.p, direction, cursor, id) == null) return false;
            if (cursor == null) cursor = g.p.position().add(direction.scale(SummonerBook.range(id)));
        }
        var combat = ArenaServer.combat(g.p);
        if (combat != null) combat.stop();
        channel = new Channel(id, base, g.p.position(), cursor, anchor, g.now, g.now + g.ticks(teleport ? 4 : 2),
                teleport && seconds(g) >= SummonerBook.UNLEASHED_SECONDS);
        if (teleport) g.room.teleportChanged();
        return true;
    }

    private void channelTick(Gear g) {
        Channel cast = channel;
        if (cast == null) return;
        boolean teleport = cast.anchor != null;
        if (g.p.position().subtract(cast.origin).horizontalDistanceSqr() > .09 || ServerMotion.active(g.p)
                || !ArenaStatuses.canChannel(g.p, true) || !ArenaStatuses.canDash(g.p)
                || teleport && !SummonerTargets.validAnchor(g, cast.anchor)
                || !teleport && g.lastCombat >= cast.began) {
            interrupt(g.room);
            if (teleport) BattleLoadout.teleportHint(g.p, !SummonerTargets.validAnchor(g, cast.anchor)
                    ? "传送中断 · 目标已失效" : "传送中断 · 引导时请保持静止并避免受控");
            return;
        }
        if (g.now < cast.end) {
            if (g.room.age() % 4 == 0)
                burst(g.room, g.p, teleport ? ParticleTypes.PORTAL : ParticleTypes.ELECTRIC_SPARK);
            return;
        }
        interrupt(g.room);
        if (!teleport) {
            if (blink(g, null, cast.cursor, cast.spell)) g.runes.summoned(g, cast.spell, cast.base);
            return;
        }
        Vec3 endpoint = SummonerTargets.landing(g, cast.anchor);
        if (endpoint == null) {
            BattleLoadout.teleportHint(g.p, "传送中断 · 目标附近没有可用落点");
            return;
        }
        if (cast.unleashed && ServerMotion.unleashedTeleport(g.p, endpoint, (step, arrived) -> {
            if (arrived) landed(g.bind(g.p), cast);
        })) return;
        // When a temporary roof obstructs the flight, still use the validated ground anchor.
        if (ServerMotion.tunnel(g.p, endpoint)) landed(g, cast);
    }

    private static void landed(Gear g, Channel cast) {
        if (cast.unleashed) g.buff(g.p, "haste", .50, 3);
        g.runes.dash(g);
        g.runes.summoned(g, cast.spell, cast.base);
        burst(g.room, g.p, ParticleTypes.REVERSE_PORTAL);
    }

    static Vec3 blinkDestination(MatchRoom room, ServerPlayer p, Vec3 direction, Vec3 cursor, String id) {
        if (!ArenaStatuses.canDash(p) || ServerMotion.active(p)) return null;
        double range = SummonerBook.range(id);
        if (cursor == null) {
            if (direction == null || direction.horizontalDistanceSqr() < 1e-6) return null;
            cursor = p.position().add(direction.multiply(1, 0, 1).normalize().scale(range));
        }
        if (TargetCastRules.cursorHeading(p.position(), cursor) == null) return null;
        Vec3 point = TargetCastRules.clampGroundPoint(p.position(), new Vec3(cursor.x, p.getY(), cursor.z), range);
        return point == null ? null : ArenaLanding.resolve(p, room.map(), p.position(), point, range,
                at -> MatchUnits.towerClear(p, at));
    }

    private static boolean blink(Gear g, Vec3 direction, Vec3 cursor, String id) {
        Vec3 endpoint = blinkDestination(g.room, g.p, direction, cursor, id);
        if (endpoint == null || !ServerMotion.commitWallBlink(g.p, endpoint, ArenaServer.inputSequence(g.p))) return false;
        burst(g.room, g.p, ParticleTypes.REVERSE_PORTAL);
        g.runes.dash(g);
        return true;
    }

    void tick(Gear g, boolean down) {
        timers.recharge(g.now, haste(g));
        if (down || !SummonerTargets.live(g.p)) {
            interrupt(g.room);
            fire = null;
            if (ghostUntil > 0) g.bonus("summoner_ghost", "move_speed", 0, 0);
            g.bonus("summoner_cleanse", "tenacity", 0, 0);
            ghostUntil = exhaustUntil = 0;
            return;
        }
        igniteTick(g);
        if (SummonerTargets.live(g.p)) channelTick(g);
        if (ghostUntil > g.now && g.room.age() % 6 == 0
                && g.p.getDeltaMovement().horizontalDistanceSqr() > .001) burst(g.room, g.p, ParticleTypes.CLOUD);
    }

    private static void burst(MatchRoom room, LivingEntity target, SimpleParticleType particle) {
        Vec3 at = target.getBoundingBox().getCenter();
        for (ServerPlayer viewer : room.players()) {
            if (MatchBot.isBot(viewer) || viewer.distanceToSqr(at) > 32 * 32
                    || viewer != target && !CombatVision.entity(viewer, target)) continue;
            room.level().sendParticles(viewer, particle, false, false, at.x, at.y, at.z, 8, .32, .37, .32, .045);
        }
    }
}
