package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** One match seat. Decisions use room ticks, every action and its lifetime use the combat clock. */
final class MatchBotCombat {
    private final ServerPlayer player;
    private final String hero;
    private final boolean support;
    private final int interval;
    private final double prediction;
    private final int[] build;
    private int thinkAt, spellAt, nextLevelCheck, charging = -1, releaseAt;
    private LivingEntity ordered, chargeTarget;

    MatchBotCombat(ServerPlayer player, String hero, String lane, String difficulty) {
        this.player = player;
        this.hero = hero;
        support = "support".equals(lane);
        interval = switch (difficulty) { case "easy" -> 10; case "hard" -> 3; default -> 6; };
        prediction = switch (difficulty) { case "easy" -> 0; case "hard" -> .85; default -> .4; };
        build = switch (hero) {
            case "bee", "drowned", "iron_golem", "skeleton", "cave_spider", "piglin", "ravager",
                    "zombified_piglin", "magma_cube" ->
                    new int[]{0, 2, 1};
            case "phantom", "mutant_zombie", "slime", "skeleton_horse_rider", "enderman", "warden",
                    "spider", "piglin_brute" ->
                    new int[]{1, 0, 2};
            default -> new int[]{0, 1, 2};
        };
    }

    private void learn() {
        var profile = HeroProfile.get(player);
        var original = profile;
        while (profile.points() > 0) {
            var next = profile.learn(3);
            for (int slot : build) if (next == profile && profile.rank(slot) == 0) next = profile.learn(slot);
            for (int slot : build) if (next == profile) next = profile.learn(slot);
            if (next == profile) break;
            profile = next;
        }
        if (profile != original) profile.save(player);
    }

    boolean holding() {
        var combat = ArenaServer.combat(player);
        if (combat == null) return false;
        var skills = combat.skills();
        long t = ArenaServer.now();
        for (int slot = 0; slot < 4; slot++) if (skills.hasQueuedCharge(slot)) return true;
        return charging >= 0 || combat.windingBasic() || ServerMotion.active(player)
                || combat.pillager() != null && combat.pillager().salvo()
                || skills.castBlocksBasic(t) || skills.frameMoveSpeed(t) <= 0
                || skills.hasJumpChainWaiting() || skills.progressSnapshot(t) != null;
    }

    void stop() {
        var combat = ArenaServer.combat(player);
        if (combat != null && hero.equals(combat.heroId)) {
            long t = ArenaServer.now();
            if (charging >= 0) combat.skills().cancelCast(charging, t);
            if (combat.pillager() != null && combat.pillager().salvo()) combat.pillager().finishSalvo(t);
            combat.skills().interruptChannelByAction(t);
            combat.stop();
        }
        charging = -1;
        ordered = chargeTarget = null;
    }

    void tick(int now, LivingEntity target, boolean retreating, boolean basicOnly) {
        var combat = ArenaServer.combat(player);
        if (combat == null || !hero.equals(combat.heroId) || !player.isAlive() || player.isSpectator()
                || MatchParticipant.waiting(player) || !ArenaServer.active(player)) {
            stop();
            return;
        }
        if (now >= nextLevelCheck) {
            nextLevelCheck = now + 10;
            learn();
            if (player.getInventory().getSelectedSlot() != 0) HeroKit.selectWeapon(player, 0);
        }
        long t = ArenaServer.now();
        var skills = combat.skills();
        // Tactics passes a pursuing enemy only when a ranged retreat has room for a covering shot.
        if (ordered != null && (target != ordered || !ordered.isAlive())) {
            combat.stop();
            ordered = null;
        }
        boolean noSpells = basicOnly || MatchVision.isWard(target);
        if (charging >= 0) {
            chargeTick(combat, now, t, retreating || noSpells);
            return;
        }
        if (combat.pillager() != null && combat.pillager().salvo()) {
            if (retreating || noSpells) combat.pillager().finishSalvo(t);
            else if (now >= thinkAt && visible(target)) {
                thinkAt = now + interval;
                combat.pillager().fire(t, face(predict(target, 3)));
            }
            return;
        }
        if (skills.hasJumpChainWaiting()) {
            if (!noSpells && !retreating && visible(target)) skills.jumpChainClick(predict(target, 6), t);
            return;
        }
        if (now < thinkAt || combat.windingBasic() || ServerMotion.active(player)
                || skills.castBlocksBasic(t) || skills.progressSnapshot(t) != null) return;
        thinkAt = now + interval;
        if (!visible(target)) {
            if (ordered != null) combat.stop();
            ordered = target = null;
        }
        if (!noSpells && now >= spellAt) {
            var choice = choose(combat, target, retreating, t);
            if (choice != null && cast(combat, choice, now, t)) {
                ordered = null;
                combat.stop();
                spellAt = now + interval * 2;
                return;
            }
        }
        if (target == null || !ArenaStatuses.canAttack(player)) return;
        if (ArenaGeometry.basicInRange(player, target, combat.stat("attack_range"))) {
            combat.tapTarget(t, target, face(target.position()));
            ordered = target;
        }
    }

    private boolean visible(LivingEntity target) {
        return target != null && target.isAlive() && !target.isRemoved()
                && (!(target instanceof ServerPlayer p) || !MatchParticipant.waiting(p))
                && ServerAutoTarget.selectableForBasic(player, target);
    }

    private record Choice(int slot, JsonObject skill, LivingEntity aim, boolean away, int priority) {}

    private Choice choose(ArenaCombat combat, LivingEntity enemy, boolean retreating, long t) {
        var room = MatchRooms.room(player);
        if (room == null || !room.active()) return null;
        boolean structure = MatchUnits.building(enemy);
        boolean duel = enemy instanceof ServerPlayer;
        boolean camp = enemy != null && room.units().jungle(enemy);
        double distance = enemy == null ? Double.POSITIVE_INFINITY : distance(enemy);
        double hp = health(player);
        boolean danger = player.hurtTime > 0 || duel && (retreating || distance <= 6);
        var skills = combat.skills();
        var profile = HeroProfile.get(player);
        Choice best = null;
        for (int slot = 0; slot < 4; slot++) {
            if (profile.rank(slot) == 0 || skills.cooldownTicks(slot, t) > 0) continue;
            String id = skills.activeSkill(slot);
            if (id == null) continue;
            var skill = obj(obj(combat.hero, "skills"), id);
            if (combat.resource() < num(skill, "cost", 0) || player.getHealth() <= num(skill, "healthCost", 0)
                    || !ArenaStatuses.canCast(player) && !ArenaStatuses.canCleanseCast(player, skill)) continue;
            String key = hero + "/" + id;
            double range = reach(combat, skill);
            ServerPlayer ally = aidTarget(room, key, range, danger);
            if (ally != null && (!retreating || !skill.has("travel"))) {
                int priority = health(ally) < .4 ? 145 : support ? 110 : 90;
                if (best == null || priority > best.priority) best = new Choice(slot, skill, ally, false, priority);
                continue;
            }
            boolean flee = switch (key) {
                case "creeper/leap", "phantom/climb", "enderman/afterimage", "piglin/bargain_pearl", "pillager/quick_slide",
                        "bee/wingbeat", "spider_jockey/draw", "ender_dragon/sweep", "drowned/riptide",
                        "charged_creeper/leap", "magma_cube/spring" -> retreating && enemy != null;
                default -> false;
            };
            boolean guard = switch (key) {
                case "skeleton/shove", "wither/ward", "zombie/ironhide", "piglin/bargain_ward", "iron_golem/poppy",
                        "elder_guardian/warding_tide", "drowned/shore", "blaze/stoke", "ghast/updraft",
                        "stray/iceblind", "creeper/defuse", "charged_creeper/defuse", "piglin_brute/stride",
                        "wither_skeleton/sidestep", "spider/molt" -> danger && (duel || hp < .72);
                case "mutant_zombie/ironhide" -> danger && hp < .6;
                case "killer_rabbit/sneeze" -> retreating && distance <= range;
                case "cave_spider/burrow" -> retreating && danger;
                default -> false;
            };
            int priority;
            if (guard || flee) priority = guard ? 125 : 100;
            else {
                if (retreating || enemy == null || structure || slot == 3 && !duel) continue;
                if (!duel && !camp && (support || slot != build[0] || num(skill, "cost", 0) > 0
                        && combat.resource() < combat.maximumResource() * .45)) continue;
                priority = offense(key, slot, skill, enemy, distance, range, combat);
                if (priority == 0) continue;
            }
            if (best == null || priority > best.priority)
                best = new Choice(slot, skill, enemy == null ? player : enemy, flee, priority);
        }
        return best;
    }

    private ServerPlayer aidTarget(MatchRoom room, String key, double reach, boolean danger) {
        boolean heal;
        switch (key) {
            case "bee/dust", "bee/flower", "drowned/shore", "elder_guardian/sanctum" -> heal = true;
            case "bee/wingbeat", "elder_guardian/warding_tide", "iron_golem/poppy" -> heal = false;
            default -> { return null; }
        }
        double limit = key.equals("elder_guardian/sanctum") ? .35 : heal ? .8 : .65;
        ServerPlayer best = null;
        for (var ally : room.players()) {
            if (ally == player || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                    || MatchParticipant.waiting(ally) || health(ally) >= limit || !heal && !danger && ally.hurtTime == 0
                    || !ArenaGeometry.centerInRange(player, ally, reach, false)) continue;
            best = ally;
            limit = health(ally);
        }
        return best;
    }

    private int offense(String key, int slot, JsonObject skill, LivingEntity enemy, double distance,
                        double range, ArenaCombat combat) {
        var area = obj(skill, "area");
        if (distance > range || !TargetCastRules.groundPoint(skill) && distance < num(area, "innerRadius", 0)) return 0;
        if (area.has("advance") && !SkillShapeGeometry.advanceCanHit(area, player.position(), enemy.position())) return 0;
        switch (key) {
            case "skeleton/shove", "wither/ward", "iron_golem/poppy", "elder_guardian/warding_tide",
                    "mutant_zombie/ironhide", "killer_rabbit/sneeze", "piglin/bargain_ward", "piglin/bargain_pearl",
                    "enderman/return_image", "pillager/quick_slide", "stray/iceblind", "blaze/stoke", "ghast/updraft",
                    "wither_skeleton/sidestep", "spider/molt", "creeper/defuse", "charged_creeper/defuse" -> { return 0; }
            case "killer_rabbit/grove", "wither_skeleton/sentence" -> { return health(enemy) < .35 ? 120 : 0; }
            case "enderman/ambush", "enderman/frenzy_step" -> { return ArenaStatuses.stacks(enemy, "enderman_offended_060") > 0 ? 88 : 0; }
            case "piglin/payout" -> { return ArenaStatuses.stacks(enemy, "piglin_wanted_060") > 0 ? 90 : 0; }
            case "warden/pursue" -> { return ArenaStatuses.stacks(enemy, "sculk_echo") >= 2 ? 83 : 0; }
            case "guardian/flick" -> { return combat.skills().cooldownTicks(0, ArenaServer.now()) == 0 ? 85 : 0; }
            case "ender_dragon/glide" -> { return ArenaStatuses.stacks(player, "dragon_grounded") > 0
                    ? (distance > 5 ? 75 : 0) : (distance <= 4 ? 75 : 0); }
            case "skeleton/draw", "slime/bank_shot" -> { return ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range")) ? 65 : 0; }
            case "piglin/warrant", "enderman/borrow", "zombified_piglin/rally", "phantom/bank",
                    "elder_guardian/reef", "spider/spool", "cave_spider/sac" -> { return 81; }
            case "piglin_brute/stride", "zombie/ironhide", "phantom/climb", "enderman/afterimage", "creeper/leap",
                    "cave_spider/burrow", "slime/springboard", "ender_dragon/sweep" -> { return distance > 3 ? 40 : 0; }
        }
        return slot == 3 ? 77 : slot == build[0] ? 60 : 50;
    }

    private double reach(ArenaCombat combat, JsonObject skill) {
        var area = obj(skill, "area");
        var drag = obj(skill, "drag");
        if (!drag.isEmpty()) return num(drag, "startRange", 10) + num(drag, "maxLength", 12);
        if (TargetCastRules.pointTarget(skill)) return num(area, "range", num(skill, "targetRange", Math.max(8, combat.stat("attack_range"))));
        if (TargetCastRules.groundPoint(skill)) return num(area, "range", 10);
        if (area.has("advance")) return SkillShapeGeometry.advancePulseReach(area);
        double radius = num(area, "radius", 0);
        double length = num(obj(area, "chargeGeometry"), "maxLength", num(area, "length", 0));
        double travel = num(obj(skill, "travel"), "distance", 0) * SkillValues.movementScale(skill);
        double range = Math.max(length, radius + travel);
        if (str(area, "anchor", "").equals("projectile"))
            range = num(area, "speed", .8) * (num(area, "duration", 1) - 1) + radius;
        for (var row : arr(area, "path")) {
            var node = row.getAsJsonObject();
            range = Math.max(range, Math.hypot(num(node, "x", 0), num(node, "z", 0)) + radius);
        }
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            range = Math.max(range, num(obj(effect, "object"), "range", num(obj(effect, "summon"), "range", 0)));
        }
        if (range < .5) return Math.max(8, combat.stat("attack_range"));
        return range;
    }

    private boolean cast(ArenaCombat combat, Choice choice, int now, long t) {
        var skills = combat.skills();
        var skill = choice.skill;
        var area = obj(skill, "area");
        var charge = obj(skill, "charge");
        int slot = choice.slot;
        double speed = num(area, "speed", 0);
        double lead = speed > 0 ? distance(choice.aim) / speed : num(area, "delay", 0);
        Vec3 point = predict(choice.aim, lead);
        Vec3 heading = point.subtract(player.position()).multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() < .00001) heading = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (choice.away) heading = heading.scale(-1);
        Vec3 direction = SkillShapeGeometry.facingForArm(area, heading);
        face(player.position().add(direction));
        if (!charge.isEmpty()) {
            if (!skills.beginCast(slot, t, 0)) return false;
            charging = slot;
            chargeTarget = choice.aim;
            var geometry = obj(area, "chargeGeometry");
            double min = num(geometry, "minLength", 0), max = num(geometry, "maxLength", 0);
            double fraction = max > min ? Math.clamp((distance(chargeTarget) + .6 - min) / (max - min), .2, 1)
                    : Math.clamp(.4 + prediction * .25, .4, .8);
            releaseAt = now + (int)Math.ceil(fraction * integer(charge, "maxTicks", 40));
            return true;
        }
        boolean accepted;
        if (skill.has("drag")) {
            var drag = obj(skill, "drag");
            double length = num(drag, "maxLength", 12);
            double distance = point.subtract(player.position()).horizontalDistance();
            double start = Math.clamp(distance - length * .45, 0, num(drag, "startRange", 10));
            accepted = skills.castAt(slot, t, player.position().add(heading.scale(start)),
                    heading.scale(Math.min(length, distance - start + 2)));
        } else if (TargetCastRules.pointTarget(skill)) accepted = skills.castTarget(slot, t, choice.aim);
        else if (TargetCastRules.groundPoint(skill)) {
            if ("ring".equals(str(area, "shape", "")) && num(area, "centerRadius", 0) == 0)
                point = point.subtract(heading.scale((num(area, "radius", 0) + num(area, "innerRadius", 0)) * .5));
            accepted = skills.castGround(slot, t, point, Wire.CAST_RELEASE_MANUAL);
        } else accepted = skills.cast(slot, t);
        if (accepted) skills.finishStingAction();
        return accepted;
    }

    private void chargeTick(ArenaCombat combat, int now, long t, boolean retreating) {
        var skills = combat.skills();
        int slot = charging;
        if (retreating || !visible(chargeTarget)) {
            skills.cancelCast(slot, t);
        } else if (skills.hasQueuedCharge(slot)) return;
        else {
            var progress = skills.progressSnapshot(t);
            if (progress != null && "charge".equals(str(progress, "kind", ""))) {
                face(predict(chargeTarget, 2));
                if (now < releaseAt) return;
                if (skills.releaseCast(slot, t)) skills.finishStingAction();
            }
        }
        charging = -1;
        chargeTarget = null;
        spellAt = now + interval;
    }

    private Vec3 predict(LivingEntity target, double ticks) {
        Vec3 drift = target.getDeltaMovement().multiply(1, 0, 1).scale(Math.clamp(ticks, 0, 9) * prediction);
        return target.position().add(drift.lengthSqr() > 4 ? drift.normalize().scale(2) : drift);
    }

    private Vec3 face(Vec3 point) {
        Vec3 heading = point.subtract(player.position()).multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() < .00001) return player.getLookAngle();
        float yaw = (float)Math.toDegrees(Math.atan2(-heading.x, heading.z));
        player.setYRot(yaw);
        player.yBodyRot = yaw;
        player.setYHeadRot(yaw);
        player.setXRot(0);
        return heading;
    }

    private double distance(LivingEntity target) { return Math.sqrt(ArenaGeometry.centerDistanceSqr(player, target)); }
    private static double health(LivingEntity entity) { return entity.getHealth() / Math.max(1f, entity.getMaxHealth()); }
}
