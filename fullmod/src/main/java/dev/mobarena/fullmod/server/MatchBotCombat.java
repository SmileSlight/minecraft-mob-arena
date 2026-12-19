package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillValues;
import dev.mobarena.fullmod.data.TargetCastRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** One match seat. Decisions use room ticks, every action and its lifetime use the combat clock. */
final class MatchBotCombat {
    private static final double DISCHARGE_FRACTION = .6; // 1.24x strength unlocks the leap refund.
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
        build = buildOrder(hero, support);
    }

    static int[] buildOrder(String hero) {
        return buildOrder(hero, false);
    }

    static int[] buildOrder(String hero, boolean support) {
        if (support) switch (hero) {
            case "witch", "zombie_villager", "zombie_nautilus", "camel_husk" -> { return new int[]{1, 0, 2}; }
            case "shulker" -> { return new int[]{2, 0, 1}; }
        }
        return switch (hero) {
            case "bee", "drowned", "iron_golem", "skeleton", "cave_spider", "piglin", "ravager",
                    "magma_cube", "endermite", "breeze", "illusioner", "parched", "giant", "vindicator" ->
                    new int[]{0, 2, 1};
            case "phantom", "mutant_zombie", "slime", "skeleton_horse_rider", "enderman", "warden",
                    "spider", "piglin_brute", "charged_creeper" ->
                    new int[]{1, 0, 2};
            case "zombified_piglin" -> new int[]{2, 0, 1}; // An unmarked target starts a pursuit now.
            case "silverfish" -> new int[]{2, 1, 0};
            case "vex" -> new int[]{2, 0, 1};
            case "creaking" -> new int[]{1, 0, 2};
            default -> new int[]{0, 1, 2};
        };
    }

    static int openingSlot(String hero, int preferred) {
        // Start with a poke or engage even when the support's first max is a heal or shield.
        return switch (hero) {
            case "witch", "zombie_villager", "zombie_nautilus", "camel_husk", "shulker" -> 0;
            default -> preferred;
        };
    }

    private void learn() {
        var profile = HeroProfile.get(player);
        var original = profile;
        while (profile.points() > 0) {
            var next = profile.learn(3);
            if (next == profile && profile.rank(0) + profile.rank(1) + profile.rank(2) == 0)
                next = profile.learn(openingSlot(hero, build[0]));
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
        long t = ArenaServer.now(player);
        for (int slot = 0; slot < 4; slot++) if (skills.hasQueuedCharge(slot)) return true;
        return charging >= 0 || combat.windingBasic() || ServerMotion.active(player)
                || combat.pillager() != null && combat.pillager().salvo()
                || skills.castBlocksBasic(t) || skills.frameMoveSpeed(t) <= 0
                || skills.hasJumpChainWaiting() || skills.progressSnapshot(t) != null;
    }

    void stop() {
        var combat = ArenaServer.combat(player);
        if (combat != null && hero.equals(combat.heroId)) {
            long t = ArenaServer.now(player);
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
        long t = ArenaServer.now(player);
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
            else if (now >= thinkAt) {
                thinkAt = now + interval;
                var salvo = obj(obj(combat.hero, "skills"), "curtain_salvo");
                double range = num(obj(salvo, "area"), "length", 16);
                if (visible(target) && distance(target) <= range)
                    combat.pillager().fire(t, face(predict(target,
                            distance(target) / Math.max(.1, num(obj(salvo, "salvo"), "speed", 2.2)))));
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
        // Deliver the armed claw before committing to the half-second grave telegraph.
        if (!retreating && target != null && hero.equals("zombie") && ArenaStatuses.canAttack(player)
                && combat.basicReady(t) && ArenaStatuses.hasFrom(player, "zombie_rush", player)
                && ArenaGeometry.basicInRange(player, target, combat.stat("attack_range"))) noSpells = true;
        if (!noSpells && now >= spellAt) {
            var choice = choose(combat, target, retreating, t);
            if (choice != null && cast(combat, choice, now, t)) {
                if (!retreating && ordered != null && ordered == target) combat.pauseForSkill();
                else {
                    ordered = null;
                    combat.stop();
                }
                // Let short priming effects such as ethereal lead into the next action before expiry.
                if (hero.equals("creeper") && choice.slot == 1 && !retreating) {
                    // Let the first smoke pulse land before choosing between the tap and the ultimate.
                    thinkAt = now + smokeFollowTicks(choice.skill, interval);
                    spellAt = thinkAt;
                } else spellAt = now + (MatchBotCombos.quickFollow(hero, choice.slot) ? interval : interval * 2);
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

    // Melee withdrawals do not carry a covering-fire order. Never turn a threat into an attack order.
    private ServerPlayer pursuer(MatchRoom room) {
        ServerPlayer closest = null;
        double nearest = 10;
        for (var other : room.players()) {
            if (room.side(other) == room.side(player)) continue;
            double gap = distance(other);
            if (gap <= nearest && visible(other)) {
                closest = other;
                nearest = gap;
            }
        }
        return closest;
    }

    static boolean forwardEscape(String key) {
        return switch (key) {
            case "creeper/leap", "phantom/climb", "enderman/afterimage", "piglin/bargain_pearl", "pillager/quick_slide",
                    "bee/wingbeat", "spider_jockey/draw", "ender_dragon/sweep", "drowned/riptide",
                    "charged_creeper/leap", "magma_cube/spring", "killer_rabbit/sneeze", "piglin_brute/stride",
                    "endermite/w", "breeze/e", "creaking/e", "vex/q", "hoglin/e", "zoglin/e",
                    "camel_husk/q", "zombie_horse/w" -> true;
            default -> false;
        };
    }

    private Choice choose(ArenaCombat combat, LivingEntity enemy, boolean retreating, long t) {
        var room = MatchRooms.room(player);
        if (room == null || !room.active()) return null;
        if (retreating && enemy == null) enemy = pursuer(room);
        boolean structure = MatchUnits.building(enemy);
        boolean duel = enemy instanceof ServerPlayer;
        boolean camp = enemy != null && room.units().jungle(enemy);
        double distance = enemy == null ? Double.POSITIVE_INFINITY : distance(enemy);
        double hp = health(player);
        boolean danger = player.hurtTime > 0 || duel && (retreating || distance <= 6);
        boolean prime = !retreating && (duel || camp) && ordered != enemy && MatchBotCombos.primesWithBasic(hero)
                && combat.basicReady(t) && ArenaStatuses.canAttack(player)
                && ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range"));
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
            if (!ArenaStatuses.canDash(player) && movesCaster(skill) && !ArenaStatuses.canCleanseCast(player, skill)) continue;
            String key = hero + "/" + id;
            if (key.equals("zombie_villager/w") && player.getHealth() - num(skill, "healthCost", 0)
                    < player.getMaxHealth() * .15) continue;
            if (!retreating && key.equals("vex/w")) {
                // Phasing disables basics. Do not open with it when the empowered slash isn't affordable.
                var slash = obj(obj(combat.hero, "skills"), "e");
                if (profile.rank(2) == 0 || skills.cooldownTicks(2, t) > 0
                        || combat.resource() < num(skill, "cost", 0) + num(slash, "cost", 0)) continue;
            }
            double range = key.equals("drowned/riptide")
                    ? DrownedTideRules.reach(skill, skills.tideReady(t)) : reach(skill, combat.stat("attack_range"));
            ServerPlayer ally = aidTarget(room, key, skill, range, danger);
            if (ally != null && (!retreating || !skill.has("travel"))) {
                int priority = health(ally) < .4 ? 145 : support ? 110 : 90;
                if (best == null || priority > best.priority) best = new Choice(slot, skill, ally, false, priority);
                continue;
            }
            boolean flee = retreating && enemy != null && forwardEscape(key);
            boolean guard = switch (key) {
                case "skeleton/shove", "wither/ward", "zombie/ironhide", "piglin/bargain_ward", "iron_golem/poppy",
                        "elder_guardian/warding_tide", "drowned/shore", "blaze/stoke", "ghast/updraft",
                        "stray/iceblind", "wither_skeleton/sidestep", "spider/molt" -> danger && (duel || hp < .72);
                case "creeper/defuse", "charged_creeper/defuse" -> danger && (duel || hp < .72)
                        && (retreating || hp < .4 || profile.rank(3) == 0 || skills.cooldownTicks(3, t) > 0
                            || fuseReady(skill, combat.resource()));
                case "guardian/flick" -> retreating && danger && enemy != null && !structure
                        && distance <= num(obj(skill, "area"), "radius", 0);
                case "mutant_zombie/ironhide" -> danger && hp < .6;
                case "cave_spider/burrow" -> retreating && danger;
                case "shulker/e" -> ArenaStatuses.has(player, "slow") || danger && (retreating || hp < .65);
                case "camel_husk/w", "parched/e", "vex/w", "zombie_horse/e" -> retreating && danger;
                case "illusioner/w" -> danger && (retreating || hp < .5);
                case "breeze/w", "bogged/e", "husk/e", "vindicator/e", "giant/w", "evoker/e", "witch/e",
                        "illusioner/e", "zombie_villager/e", "zombie_nautilus/e", "creaking/w" ->
                        retreating && duel && distance <= range;
                default -> false;
            };
            int priority;
            if (guard || flee) priority = guard ? 125 : 100;
            else {
                if (retreating || enemy == null || structure || slot == 3 && !duel) continue;
                if (!duel && !camp && (support || slot != build[0] || num(skill, "cost", 0) > 0
                        && combat.resource() < combat.maximumResource() * .45)) continue;
                priority = offense(key, slot, skill, enemy, distance, range, combat);
                if (priority == 0 || prime && priority < MatchBotCombos.OPENER) continue;
            }
            if (best == null || priority > best.priority)
                best = new Choice(slot, skill, enemy == null ? player : enemy, flee, priority);
        }
        return best;
    }

    static boolean movesCaster(JsonObject skill) {
        if (skill.has("travel") || obj(skill, "v9").has("jumpChain") || obj(skill, "v9").has("splitSlam")) return true;
        for (var row : arr(skill, "effects")) {
            switch (str(row.getAsJsonObject(), "type", "")) {
                case "dash", "blink", "blink_strike", "recoil" -> { return true; }
            }
        }
        return false;
    }

    static boolean fuseReady(JsonObject skill, double resource) {
        for (var row : arr(skill, "effects")) {
            var condition = obj(row.getAsJsonObject(), "condition");
            if ("cast_resource_at_least".equals(str(condition, "type", "")))
                return resource >= num(condition, "value", 0);
        }
        return true;
    }

    enum Aid { NONE, HEAL, PROTECT }

    static Aid aid(String key) {
        return switch (key) {
            case "bee/dust", "bee/flower", "drowned/shore", "elder_guardian/sanctum", "witch/w", "witch/r",
                    "zombie_villager/w", "zombie_villager/r", "zombie_nautilus/w" -> Aid.HEAL;
            case "bee/wingbeat", "elder_guardian/warding_tide", "iron_golem/poppy",
                    "silverfish/sidetrack", "slime/springboard", "shulker/e", "camel_husk/w",
                    "zombie_villager/e" -> Aid.PROTECT;
            default -> Aid.NONE;
        };
    }

    static double aidRange(JsonObject skill, double reach) {
        // A summon can hunt farther than its caster's shield. Ground-targeted pads instead use cast reach.
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if (effect.has("allyRadius") && !bool(effect, "useCenter", false))
                return Math.min(reach, num(effect, "allyRadius", reach));
        }
        return reach;
    }

    private ServerPlayer aidTarget(MatchRoom room, String key, JsonObject skill, double reach, boolean danger) {
        Aid aid = aid(key);
        if (aid == Aid.NONE) return null;
        boolean heal = aid == Aid.HEAL;
        reach = aidRange(skill, reach);
        double limit = aidThreshold(key, heal);
        ServerPlayer best = null;
        for (var ally : room.players()) {
            boolean cleanse = key.equals("shulker/e") && ArenaStatuses.has(ally, "slow");
            if (ally == player || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                    || MatchParticipant.waiting(ally) || (health(ally) >= limit && (!cleanse || best != null))
                    || !heal && !cleanse && !danger && ally.hurtTime == 0
                    || !ArenaGeometry.centerInRange(player, ally, reach, false)) continue;
            best = ally;
            limit = health(ally);
        }
        if (best == null && danger && health(player) < .55 && canHealSelf(key, skill)) return player;
        return best;
    }

    static double aidThreshold(String key, boolean heal) {
        return switch (key) {
            case "elder_guardian/sanctum", "witch/r", "zombie_villager/r" -> .35;
            default -> heal ? .8 : .65;
        };
    }

    static boolean canHealSelf(String key, JsonObject skill) {
        if (!key.equals("witch/w")) return false;
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if ("heal".equals(str(effect, "type", "")) && "self".equals(str(effect, "target", ""))
                    && !effect.has("allyRadius")) return true;
        }
        return false;
    }

    static boolean markReady(JsonObject skill, int stacks) {
        var condition = obj(skill, "condition");
        return !"buff".equals(str(condition, "type", "")) || stacks >= integer(condition, "value", 1);
    }

    static int chainPriority(double distance, boolean marked) {
        // In melee, mark with the shout or sword first. At range the chain itself can start the chase.
        return distance > 4 || marked && distance > 2 ? 87 : 38;
    }

    private int offense(String key, int slot, JsonObject skill, LivingEntity enemy, double distance,
                        double range, ArenaCombat combat) {
        var area = obj(skill, "area");
        if (key.equals("guardian/flick")) range = reach(obj(obj(combat.hero, "skills"), "thread"), combat.stat("attack_range"));
        if (key.equals("zombie/ironhide")) return zombieRushPriority(distance, ArenaStatuses.hasFrom(player, "zombie_rush", player));
        // Sprint into smoke range before charging Q. The enemy contact radius
        // belongs to the moving field, not to the self cast's activation range.
        if (key.equals("creeper/leap")) return smokePriority(distance, range, ArenaStatuses.hasFrom(enemy, "blind", player));
        if (distance > range || distance < minimumReach(skill)) return 0;
        if (area.has("advance") && !SkillShapeGeometry.advanceCanHit(area, player.position(), enemy.position())) return 0;
        if (MatchBotCombos.supports(hero)) {
            boolean inReach = ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range"));
            return MatchBotCombos.priority(key, distance, inReach, enemy instanceof ServerPlayer, health(player),
                    health(enemy), MatchBotCombos.primed(skill, player, enemy));
        }
        switch (key) {
            case "skeleton/shove", "wither/ward", "iron_golem/poppy", "elder_guardian/warding_tide",
                    "mutant_zombie/ironhide", "killer_rabbit/sneeze", "piglin/bargain_ward", "piglin/bargain_pearl",
                    "enderman/return_image", "pillager/quick_slide", "stray/iceblind", "blaze/stoke", "ghast/updraft",
                    "wither_skeleton/sidestep", "spider/molt", "creeper/defuse", "charged_creeper/defuse",
                    "spider_jockey/draw", "bee/wingbeat" -> { return 0; }
            case "killer_rabbit/grove", "wither_skeleton/sentence" -> { return health(enemy) < .35 ? 120 : 0; }
            case "enderman/ambush", "enderman/frenzy_step", "warden/pursue" -> {
                String mark = str(obj(skill, "condition"), "key", "");
                return markReady(skill, ArenaStatuses.stacks(enemy, mark)) ? 88 : 0;
            }
            case "piglin/payout" -> { return ArenaStatuses.stacks(enemy, "piglin_wanted_060") > 0 ? 90 : 0; }
            case "zombified_piglin/drag" -> {
                return chainPriority(distance, ArenaStatuses.hasFrom(enemy, "zombified_piglin_grudge", player));
            }
            case "guardian/flick" -> {
                if (distance <= num(area, "radius", 0) && !ArenaStatuses.has(enemy, "slow")) return 86;
                var beam = obj(obj(combat.hero, "skills"), "thread");
                return ArenaServer.rank(player, 0) > 0 && combat.skills().cooldownTicks(0, ArenaServer.now(player)) == 0
                        && combat.resource() >= num(skill, "cost", 0) + num(beam, "cost", 0) ? 85 : 0;
            }
            case "creeper/spark" -> { return smokeTap(skill, distance, ArenaStatuses.hasFrom(enemy, "blind", player)) ? 98 : 60; }
            case "charged_creeper/leap" -> { return distance > 2.8 && !ArenaStatuses.hasFrom(enemy, "charged_static_v6", player) ? 82 : 42; }
            case "charged_creeper/spark" -> { return ArenaStatuses.hasFrom(enemy, "charged_static_v6", player) ? 92 : 54; }
            case "magma_cube/vent" -> { return ArenaStatuses.has(enemy, "ignite") ? 48 : 82; }
            case "magma_cube/splash" -> { return ArenaStatuses.has(enemy, "ignite") ? 90 : 60; }
            case "wither/brand" -> { return ArenaStatuses.hasFrom(enemy, "wither", player) ? 86 : 45; }
            case "ender_dragon/glide" -> { return ArenaStatuses.stacks(player, "dragon_grounded") > 0
                    ? (distance > 5 ? 75 : 0) : (distance <= 4 ? 75 : 0); }
            case "skeleton/draw", "slime/bank_shot" -> { return ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range")) ? 65 : 0; }
            case "piglin/warrant", "enderman/borrow", "zombified_piglin/rally", "phantom/bank",
                    "elder_guardian/reef", "spider/spool", "cave_spider/sac" -> { return 81; }
            case "zombie/rend" -> {
                if (ArenaStatuses.hasFrom(enemy, "slow", player) || ArenaStatuses.hasFrom(enemy, "armor_break", player)) return 91;
                if (ArenaStatuses.hasFrom(player, "zombie_rush", player) && distance <= 5) return 0;
                return 50;
            }
            case "piglin_brute/stride", "phantom/climb", "enderman/afterimage",
                    "slime/springboard", "ender_dragon/sweep" -> { return distance > 3 ? 40 : 0; }
            case "cave_spider/burrow" -> {
                return fangPriority(distance, ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range")),
                        ArenaStatuses.hasFrom(player, V9RoleCRuntime.FANG, player));
            }
        }
        return slot == 3 ? 77 : slot == build[0] ? 60 : 50;
    }

    static int zombieRushPriority(double distance, boolean armed) {
        return !armed && distance > 3 && distance <= 7.5 ? 82 : 0;
    }

    static int smokePriority(double distance, double radius, boolean blinded) {
        if (distance > 8) return 0;
        if (!blinded && distance <= radius + 2) return 84;
        return distance > radius ? 40 : 0;
    }

    static int smokeFollowTicks(JsonObject smoke, int interval) {
        return Math.max(interval, integer(obj(smoke, "area"), "delay", 0) + 1);
    }

    static boolean smokeTap(JsonObject spark, double distance, boolean ownBlind) {
        return ownBlind && distance <= num(obj(spark, "area"), "radius", 0);
    }

    // Set down the sac first (81), then prime a bite in melee before Q. Avoid refreshing an armed fang.
    static int fangPriority(double distance, boolean inMelee, boolean armed) {
        if (armed) return 0;
        return inMelee ? 78 : distance <= 6 ? 65 : 40;
    }

    static double minimumReach(JsonObject skill) {
        if (TargetCastRules.groundPoint(skill) || TargetCastRules.cursorLanding(skill)) return 0;
        return num(obj(skill, "area"), "innerRadius", 0);
    }

    static double reach(JsonObject skill, double attackRange) {
        var area = obj(skill, "area");
        var drag = obj(skill, "drag");
        if (!drag.isEmpty()) return num(drag, "startRange", 10) + num(drag, "maxLength", 12);
        if (TargetCastRules.pointTarget(skill)) return num(area, "range", num(skill, "targetRange", Math.max(8, attackRange)));
        if (TargetCastRules.groundPoint(skill)) return num(area, "range", 10);
        if (area.has("advance")) return SkillShapeGeometry.advancePulseReach(area);
        if (area.has("forwardOffset")) return SkillShapeGeometry.forwardEllipseReach(area);
        double radius = num(area, "radius", 0);
        var charge = obj(skill, "charge");
        if (bool(charge, "scaleRadius", true)) radius *= num(charge, "maxMultiplier", 1);
        double length = num(obj(area, "chargeGeometry"), "maxLength", num(area, "length", 0));
        var movement = obj(skill, "travel");
        // A line dash uses length as its endpoint. Its radius is lateral half-width only.
        if ("line".equals(str(movement, "impact", "")) && length > 0) return length;
        double travel = num(movement, "distance", 0) * SkillValues.movementScale(skill);
        boolean landing = "landing".equals(str(movement, "impact", ""));
        double range = Math.max(length + (landing ? travel : 0), radius + travel);
        if (str(area, "anchor", "").equals("projectile"))
            range = Math.min(num(area, "range", Double.POSITIVE_INFINITY),
                    num(area, "speed", .8) * (num(area, "duration", 1) - 1) + radius);
        for (var row : arr(area, "path")) {
            var node = row.getAsJsonObject();
            range = Math.max(range, Math.hypot(num(node, "x", 0), num(node, "z", 0)) + radius);
        }
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            range = Math.max(range, num(obj(effect, "object"), "range", 0));
            // Zombie's wave must hit the line. Its minions' later aggro radius is not a cast range.
            if (area.isEmpty()) range = Math.max(range, num(obj(effect, "summon"), "range", 0));
        }
        if (range < .5) return Math.max(8, attackRange);
        return range;
    }

    static int chargeTicks(String key, JsonObject skill, double distance, double prediction) {
        var area = obj(skill, "area");
        var charge = obj(skill, "charge");
        var geometry = obj(area, "chargeGeometry");
        int ticks = integer(charge, "maxTicks", 40);
        if ("silverfish/gnaw".equals(key)) return ticks; // Silence requires the last frame.
        double min = num(geometry, "minLength", 0), max = num(geometry, "maxLength", 0);
        double fraction = max > min ? Math.clamp((distance + .6 - min) / (max - min), .2, 1)
                : Math.clamp(.4 + prediction * .25, .4, .8);
        if ("mutant_zombie/lunge".equals(key) || "panda/roll".equals(key)) fraction = Math.max(.5, fraction);
        if ("charged_creeper/spark".equals(key)) fraction = Math.max(DISCHARGE_FRACTION, fraction);
        double radius = num(area, "radius", 0), scale = num(charge, "maxMultiplier", 1);
        if (radius > 0 && scale > 1 && bool(charge, "scaleRadius", true))
            fraction = Math.max(fraction, Math.clamp((distance / radius - 1) / (scale - 1), 0, 1));
        return (int)Math.ceil(fraction * ticks);
    }

    static Vec3 aimHeading(Vec3 from, Vec3 point, Vec3 fallback, boolean away) {
        Vec3 heading = point.subtract(from).multiply(1, 0, 1).normalize();
        if (heading.lengthSqr() < .00001) heading = fallback.multiply(1, 0, 1).normalize();
        return away ? heading.scale(-1) : heading;
    }

    private boolean cast(ArenaCombat combat, Choice choice, int now, long t) {
        var skills = combat.skills();
        var skill = choice.skill;
        var area = obj(skill, "area");
        var charge = obj(skill, "charge");
        int slot = choice.slot;
        double speed = num(area, "speed", 0);
        double lead = speed > 0 ? distance(choice.aim) / speed : num(area, "delay", 0);
        Vec3 point = choice.away ? choice.aim.position() : predict(choice.aim, lead);
        Vec3 heading = aimHeading(player.position(), point, player.getLookAngle(), choice.away);
        Vec3 direction = SkillShapeGeometry.facingForArm(area, heading);
        face(player.position().add(direction));
        if (!charge.isEmpty()) {
            if (!skills.beginCast(slot, t, 0)) return false;
            // Use the normal sneak trigger and its cooldown only for an unprimed bite.
            if (hero.equals("silverfish") && "gnaw".equals(skills.activeSkill(slot))
                    && !ArenaStatuses.hasFrom(choice.aim, SilverfishEffects.DRAIN, player)
                    && !ArenaStatuses.has(player, "camouflage"))
                skills.trigger("sneak", null, t);
            charging = slot;
            chargeTarget = choice.aim;
            releaseAt = now + chargeTicks(hero + "/" + skills.activeSkill(slot), skill, distance(chargeTarget), prediction);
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
        else if (TargetCastRules.cursorLanding(skill)) {
            Vec3 pick = choice.away ? player.position().add(heading.scale(TargetCastRules.landingDistance(skill))) : point;
            accepted = skills.castGround(slot, t, pick, Wire.CAST_RELEASE_MANUAL);
        } else if (TargetCastRules.groundPoint(skill)) {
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
                if (now < releaseAt && !(hero.equals("creeper") && slot == 0
                        && smokeTap(obj(obj(combat.hero, "skills"), "spark"), distance(chargeTarget),
                        ArenaStatuses.hasFrom(chargeTarget, "blind", player)))) return;
                // The recovery buffer can start the actual charge after the room's planned start.
                if (hero.equals("charged_creeper") && slot == 0 && !dischargeReady(progress, t)) return;
                if (skills.releaseCast(slot, t)) skills.finishStingAction();
            }
        }
        charging = -1;
        chargeTarget = null;
        spellAt = now + interval;
    }

    static boolean dischargeReady(JsonObject progress, long t) {
        long start = progress.get("startedTick").getAsLong();
        return t - start >= DISCHARGE_FRACTION * (progress.get("endTick").getAsLong() - start);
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
