package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.DrownedTideRules;
import dev.mobarena.fullmod.data.SkillShapeGeometry;
import dev.mobarena.fullmod.data.SkillAimProfile;
import dev.mobarena.fullmod.data.TargetCastRules;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;
import static dev.mobarena.fullmod.server.SixHeroReworkMechanics.*;

/** One match seat. Decisions use room ticks, every action and its lifetime use the combat clock. */
final class MatchBotCombat {
    private final ServerPlayer player;
    private final String hero;
    private final boolean support;
    private final int interval;
    private final double prediction;
    private final int[] build;
    private int thinkAt, spellAt, nextLevelCheck, charging = -1, plannedHold;
    private long concealingUntil;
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
            case "witch", "zombie_villager", "camel_husk", "iron_golem" -> { return new int[]{1, 0, 2}; }
            case "creeper" -> { return new int[]{0, 2, 1}; }
            case "shulker", "drowned" -> { return new int[]{2, 0, 1}; }
            case "zombie_horse" -> { return new int[]{1, 2, 0}; }
        }
        return switch (hero) {
            case "bee", "drowned", "iron_golem", "skeleton", "cave_spider", "piglin", "ravager",
                    "magma_cube", "endermite", "breeze", "stray", "parched", "ender_dragon", "giant", "vindicator" ->
                    new int[]{0, 2, 1};
            case "phantom", "mutant_zombie", "slime", "skeleton_horse_rider", "enderman", "warden",
                    "spider", "piglin_brute", "charged_creeper" ->
                    new int[]{1, 0, 2};
            case "zombified_piglin" -> new int[]{2, 0, 1}; // An unmarked target starts a pursuit now.
            case "silverfish" -> new int[]{2, 1, 0};
            case "vex", "illusioner" -> new int[]{2, 0, 1};
            case "bogged" -> new int[]{2, 1, 0};
            case "creeper", "creaking" -> new int[]{1, 0, 2};
            default -> new int[]{0, 1, 2};
        };
    }

    static int openingSlot(String hero, int preferred) {
        // Start with a poke or engage even when the support's first max is a heal or shield.
        return switch (hero) {
            case "witch", "zombie_villager", "zombie_nautilus", "camel_husk", "shulker", "iron_golem", "drowned" -> 0;
            case "bogged" -> 1; // Apply the first two doses before learning the detonation.
            case "illusioner" -> 0;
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

    static boolean channeling(ServerPlayer player) {
        return SunPrismRework.channeling(player) || TerrorStormRework.channeling(player);
    }

    boolean ambushing() {
        return hero.equals("bogged") && (ArenaServer.now(player) < concealingUntil
                || ArenaStatuses.hasFrom(player, "camouflage", player));
    }

    boolean holding() {
        var combat = ArenaServer.combat(player);
        if (combat == null) return false;
        if (V19SignatureMechanics.beingCarried(player) || SunPrismRework.boxed(player) || channeling(player)) return true;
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
        concealingUntil = 0;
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
        if (SunPrismRework.boxed(player) || channeling(player) || t < concealingUntil) return;
        boolean hidden = hero.equals("bogged") && ArenaStatuses.hasFrom(player, "camouflage", player);
        if (hidden && (retreating || !(target instanceof ServerPlayer))) {
            combat.stop();
            ordered = null;
            return;
        }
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
        // Cash in the stun or empowered claw before committing to another spell.
        boolean armed = hero.equals("zombie") && ArenaStatuses.hasFrom(player, "zombie_rush", player)
                || hero.equals("charged_creeper") && ArenaStatuses.hasFrom(player, VOLI_RUSH, player);
        if (!retreating && target != null && armed && ArenaStatuses.canAttack(player)
                && combat.basicReady(t)
                && ArenaGeometry.basicInRange(player, target, combat.stat("attack_range"))) noSpells = true;
        if (!noSpells && now >= spellAt) {
            if (hero.equals("creeper") && retreating && player.hurtTime > 0 && ArenaStatuses.canCast(player))
                skills.trigger("sneak", null, t);
            var choice = choose(combat, target, retreating, t);
            if (choice != null && cast(combat, choice, t)) {
                if (hero.equals("bogged") && choice.slot == 0) concealingUntil = t + EngineClock.legacyTicksToEngine(15);
                if (!retreating && ordered != null && ordered == target && t >= concealingUntil
                        && !channeling(player)) combat.pauseForSkill();
                else {
                    ordered = null;
                    combat.stop();
                }
                // A brief setup window needs a follow-up as soon as the action lock expires.
                spellAt = now + (MatchBotCombos.quickFollow(hero, choice.slot) ? interval : interval * 2);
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
            case "phantom/climb", "enderman/afterimage", "piglin/bargain_pearl", "pillager/quick_slide",
                    "bee/wingbeat", "spider_jockey/draw", "ender_dragon/sweep", "drowned/riptide",
                    "magma_cube/spring", "killer_rabbit/sneeze", "piglin_brute/stride",
                    "breeze/e", "creaking/e", "vex/q", "hoglin/e", "zoglin/e",
                    "camel_husk/q", "zombie_horse/w" -> true;
            default -> false;
        };
    }

    static boolean useEscape(String key, boolean recast) {
        // The first parasite cast latches onto an enemy. Only its second cast ejects away.
        return forwardEscape(key) || recast && key.equals("endermite/w");
    }

    static boolean swapReady(boolean recast, long remaining, int window, double gap, double blast) {
        return !recast || remaining <= EngineClock.legacyTicksToEngine(window - 20) && gap <= blast;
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
        boolean mounted = V19SignatureMechanics.beingCarried(player);
        boolean witch = hero.equals("witch");
        boolean nectar = witch && ArenaStatuses.stacks(player, V19SignatureMechanics.BREW_NECTAR) > 0;
        boolean frost = witch && ArenaStatuses.stacks(player, V19SignatureMechanics.BREW_FROST) > 0;
        var flask = witch ? obj(obj(combat.hero, "skills"), "q") : null;
        double flaskRange = witch ? reach(flask, combat.stat("attack_range")) : 0;
        ServerPlayer potionTarget = witch && profile.rank(0) > 0 ?
                aidTarget(room, "witch/q", flask, flaskRange, danger, true) : null;
        for (int slot = 0; slot < 4; slot++) {
            if (profile.rank(slot) == 0 || skills.cooldownTicks(slot, t) > 0) continue;
            String id = skills.activeSkill(slot);
            if (id == null) continue;
            var skill = obj(obj(combat.hero, "skills"), id);
            var lease = skills.recastState(id, t);
            boolean recast = lease != null;
            if (!affordable(skill, recast, combat.resource(), player.getHealth())
                    || !ArenaStatuses.canCast(player) && !ArenaStatuses.canCleanseCast(player, skill)) continue;
            String key = hero + "/" + id;
            if (movesCaster(skill) && (mounted && !(recast && key.equals("endermite/w"))
                    || !ArenaStatuses.canDash(player) && !ArenaStatuses.canCleanseCast(player, skill))) continue;
            if ((key.equals("zombie_villager/w") || key.equals("zoglin/w"))
                    && player.getHealth() - num(skill, "healthCost", 0) < player.getMaxHealth() * .15) continue;
            if (!retreating && key.equals("vex/w")) {
                // Phasing disables basics. Do not open with it when the empowered slash isn't affordable.
                var slash = obj(obj(combat.hero, "skills"), "e");
                if (profile.rank(2) == 0 || skills.cooldownTicks(2, t) > 0
                        || combat.resource() < num(skill, "cost", 0) + num(slash, "cost", 0)) continue;
            }
            double range = key.equals("drowned/riptide")
                    ? DrownedTideRules.reach(skill, skills.tideReady(t)) : reach(skill, combat.stat("attack_range"));
            if (key.equals("endermite/w")) {
                if (recast ? !retreating || !duel : retreating || distance > range
                        || !V19SignatureMechanics.canAttach(player, enemy, range)) continue;
            }
            if (key.equals("spider/molt")
                    && !swapReady(recast, recast ? lease.until() - t : 0, integer(obj(skill, "recast"), "windowTicks", 0),
                    distance, range)) continue;
            ServerPlayer ally = nectar && key.equals("witch/q") ? potionTarget
                    : aidTarget(room, key, skill, range, danger, false);
            if (ally != null && (!retreating || !skill.has("travel"))) {
                int priority = health(ally) < .4 ? 145 : support ? 110 : 90;
                // The totem protects the weakest nearby hero regardless of where its fang field lands.
                LivingEntity aim = key.equals("evoker/r") && !structure && enemy != null && distance <= range ? enemy : ally;
                if (best == null || priority > best.priority) best = new Choice(slot, skill, aim, false, priority);
                continue;
            }
            boolean soar = key.equals("ender_dragon/glide") && DragonRework.perched(player);
            boolean flee = enemy != null && (retreating && useEscape(key, recast)
                    || soar && (retreating || hp < .38));
            boolean guard = switch (key) {
                case "zombie/ironhide" -> danger && (retreating || hp < .55 || distance <= range);
                case "silverfish/sidetrack" -> retreating && danger && !ArenaStatuses.has(player, "camouflage");
                case "skeleton/shove", "wither/ward", "piglin/bargain_ward", "iron_golem/poppy",
                        "elder_guardian/warding_tide", "drowned/shore", "blaze/stoke", "ghast/updraft",
                        "wither_skeleton/sidestep", "spider/molt" -> danger && (duel || hp < .72);
                case "stray/icicle_hail", "bogged/mire_flask", "parched/vitrified_rain",
                        "illusioner/mirror_sentinel", "creeper/terrify_hiss", "creeper/phosphor_reap",
                        "charged_creeper/sky_splitter" -> retreating && duel && distance <= range;
                case "bogged/bog_ambush" -> retreating && danger && !ArenaStatuses.has(player, "camouflage");
                case "parched/mirage_strut", "charged_creeper/thundering_smash" -> retreating && danger;
                case "charged_creeper/frenzied_maul" -> retreating && duel && distance <= range
                        && ArenaStatuses.hasFrom(enemy, VOLI_WOUND, player);
                case "bogged/toxic_expunge", "illusioner/phantom_rend" -> retreating && duel && distance <= range
                        && ArenaStatuses.stacksFrom(player, enemy, hero.equals("bogged") ? BOGGED_VENOM : ILLUSION_SPEAR) > 0;
                case "guardian/flick" -> retreating && danger && enemy != null && !structure
                        && distance <= num(obj(skill, "area"), "radius", 0);
                case "mutant_zombie/ironhide" -> danger && hp < .6;
                case "cave_spider/burrow" -> retreating && danger;
                case "shulker/e" -> ArenaStatuses.has(player, "slow") || danger && (retreating || hp < .65);
                case "vex/w", "zombie_horse/e" -> retreating && danger;
                case "breeze/w" -> duel && (retreating && distance <= range || player.hurtTime > 0
                        && distance <= 11 && ArenaServer.stat((ServerPlayer) enemy, "attack_range") > 6);
                case "husk/e", "vindicator/e", "giant/w", "evoker/e",
                        "zombie_villager/e", "zombie_nautilus/e", "creaking/w" ->
                        retreating && duel && distance <= range;
                default -> false;
            };
            int priority;
            if (guard || flee) priority = guard ? 125 : 100;
            else {
                if (retreating || enemy == null || structure || slot == 3 && !duel) continue;
                if (!duel && !camp && (support || !recast && (slot != build[0] || num(skill, "cost", 0) > 0
                        && combat.resource() < combat.maximumResource() * .45))) continue;
                priority = offense(key, slot, skill, enemy, distance, range, combat);
                if (priority == 0) continue;
                if (recast) priority = Math.max(priority, 94);
                if (prime && priority < MatchBotCombos.OPENER) continue;
            }
            if (best == null || priority > best.priority)
                best = new Choice(slot, skill, enemy == null ? player : enemy, flee, priority);
        }
        return best;
    }

    static boolean affordable(JsonObject skill, boolean recast, double resource, double health) {
        return resource >= SkillLifecycle.cost(skill, "cost", recast)
                && health > SkillLifecycle.cost(skill, "healthCost", recast);
    }

    static boolean movesCaster(JsonObject skill) {
        if (skill.has("travel") || obj(skill, "v9").has("jumpChain") || obj(skill, "v9").has("splitSlam")) return true;
        for (var row : arr(skill, "effects")) {
            String type = str(row.getAsJsonObject(), "type", "");
            if (EngineV2Mechanics.MOBILITY_EFFECTS.contains(type)) return true;
            switch (type) {
                case "dash", "blink", "blink_strike", "recoil", "parasite_attach", "swap_decoy",
                        "creeper_crowstorm_ambush", "stormbringer_leap", "dragon_form_shift" -> { return true; }
            }
        }
        return false;
    }

    enum Aid { NONE, HEAL, PROTECT }

    static Aid aid(String key) {
        return switch (key) {
            case "bee/wingbeat", "witch/e", "witch/r" -> Aid.HEAL;
            case "bee/flower", "iron_golem/poppy", "iron_golem/watch",
                    "zombie_villager/w", "zombie_horse/w", "zombie_horse/r",
                    "evoker/r", "slime/springboard", "shulker/e", "camel_husk/w" -> Aid.PROTECT;
            default -> Aid.NONE;
        };
    }

    static double aidRange(JsonObject skill, double reach) {
        // A summon can hunt farther than its caster's shield. Ground-targeted pads instead use cast reach.
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            switch (str(effect, "type", "")) {
                case "caravan_mount", "bodyguard_bond", "undying_pact",
                        "shulker_teleport_box", "bee_ripening_hive", "bee_pollen_shield",
                        "villager_golden_apple", "horse_phantom_saddle", "horse_cavalry_highway",
                        "golem_hero_drop", "elder_bullet_time",
                        "witch_alch_puddle", "witch_cauldron_brew" -> { return num(effect, "radius", reach); }
            }
            if (effect.has("allyRadius") && ("shield".equals(str(effect, "type", ""))
                    || "heal".equals(str(effect, "type", ""))))
                return bool(effect, "useCenter", false) ? reach : num(effect, "allyRadius", reach);
        }
        return reach;
    }

    static int brewPriority(boolean frost, boolean nectar, boolean aid, boolean inDuel, double distance) {
        // With no active brew the flask is already acid. Keep frost for divers, nectar for a wounded party.
        if (aid) return nectar ? 0 : frost ? 118 : 76;
        if (!inDuel) return 0;
        if (nectar) return 91;
        return !frost && distance < 5 ? 92 : 0;
    }

    private ServerPlayer aidTarget(MatchRoom room, String key, JsonObject skill, double reach, boolean danger, boolean nectar) {
        Aid aid = nectar && key.equals("witch/q") ? Aid.HEAL : aid(key);
        if (aid == Aid.NONE) return null;
        boolean heal = aid == Aid.HEAL;
        reach = aidRange(skill, reach);
        double limit = aidThreshold(key, heal);
        ServerPlayer best = null;
        boolean caravan = key.equals("camel_husk/w"), solo = true;
        for (var ally : room.players()) {
            boolean cleanse = (key.equals("shulker/e") || key.equals("drowned/shore") || key.equals("elder_guardian/warding_tide"))
                    && ArenaStatuses.has(ally, "slow");
            if (ally == player || room.side(ally) != room.side(player) || !ally.isAlive() || ally.isSpectator()
                    || MatchParticipant.waiting(ally) || !ArenaGeometry.centerInRange(player, ally, reach, false)) continue;
            solo = false;
            if (health(ally) >= limit && (!cleanse || best != null)
                    || !heal && !cleanse && !danger && ally.hurtTime == 0 && !caravan && !key.equals("evoker/r")) continue;
            best = ally;
            limit = health(ally);
        }
        if (best == null && danger && health(player) < Math.min(.55, limit)
                && (canHealSelf(key, skill) || caravan && solo || nectar && key.equals("witch/q"))) return player;
        return best;
    }

    static double aidThreshold(String key, boolean heal) {
        return switch (key) {
            case "camel_husk/w" -> .4;
            case "evoker/r", "witch/r", "zombie_horse/r", "zombie_villager/r" -> .35;
            default -> heal ? .8 : .65;
        };
    }

    static boolean canHealSelf(String key, JsonObject skill) {
        if (key.equals("evoker/r")) return true;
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
        if (key.equals("zombie/ironhide")) return distance <= range ? 83
                : zombieRushPriority(distance, ArenaStatuses.hasFrom(player, "zombie_rush", player));
        if (key.equals("ender_dragon/glide")) return dragonShiftPriority(DragonRework.perched(player),
                ArenaStatuses.stacks(enemy, "dragon_crack") > 0, distance, health(player));
        if (key.equals("evoker/e")) {
            // Vex detonations are centered on the summons, independent of the caster's inner fang ring.
            double blast = detonationRadius(skill);
            for (var minion : combat.skills().summons().liveEntities("", false, ArenaServer.now(player)))
                if (minion.position().distanceToSqr(enemy.position()) <= blast * blast
                        && ArenaFields.sight(player, minion.position().add(0, .7, 0), enemy.getBoundingBox().getCenter())) return 98;
        }
        if (key.equals("illusioner/magic_box_call")) {
            ServerPlayer ally = SunPrismRework.boxAlly(player);
            boolean safe = ally == null || health(ally) >= .55 && ArenaServer.stat(ally, "attack_range") <= 5;
            return enemy instanceof ServerPlayer ? MatchBotCombos.boxPriority(distance, safe) : 0;
        }
        if (distance > range || distance < minimumReach(skill)) return 0;
        if (area.has("advance") && !SkillShapeGeometry.advanceCanHit(area, player.position(), enemy.position(), ArenaRadii.hit(enemy))) return 0;
        if (MatchBotCombos.supports(hero)) {
            boolean inReach = ArenaGeometry.basicInRange(player, enemy, combat.stat("attack_range"));
            if (key.equals("bogged/toxic_expunge") || key.equals("illusioner/phantom_rend")) {
                boolean toxin = hero.equals("bogged");
                int stacks = ArenaStatuses.stacksFrom(player, enemy, toxin ? BOGGED_VENOM : ILLUSION_SPEAR);
                return MatchBotCombos.detonate(stacks, toxin ? 5 : 4, health(enemy), distance, range);
            }
            boolean primed = switch (key) {
                case "stray/frost_overcharge" -> ArenaServer.rank(player, 0) > 0
                        && combat.skills().cooldownTicks(0, ArenaServer.now(player)) == 0
                        && affordable(obj(obj(combat.hero, "skills"), "pierce_lance"), false, combat.resource(), player.getHealth());
                case "stray/permafrost_chain" -> ArenaStatuses.stacksFrom(player, enemy, STRAY_BLIGHT) >= 3;
                case "stray/pierce_lance" -> ArenaStatuses.stacksFrom(player, enemy, STRAY_BLIGHT) >= 2
                        || ArenaStatuses.hasFrom(player, STRAY_OVERCHARGE, player);
                case "stray/icicle_hail" -> ArenaStatuses.stacksFrom(player, enemy, STRAY_BLIGHT) >= 3;
                case "bogged/bog_ambush" -> ArenaStatuses.has(player, "camouflage")
                        || ArenaStatuses.hasFrom(player, BOGGED_AMBUSH_AS, player);
                case "parched/vitrified_rain", "parched/solar_barrage" -> ArenaStatuses.has(enemy, "slow")
                        || ArenaStatuses.has(enemy, "root") || ArenaStatuses.has(enemy, "stun")
                        || ArenaStatuses.hasFrom(enemy, "armor_break", player);
                case "creeper/creeper_crowstorm" -> ArenaStatuses.hasFrom(player, CREEPER_LURK, player);
                case "creeper/terrify_hiss", "creeper/gunpowder_siphon" -> ArenaStatuses.hasFrom(enemy, "fear", player);
                case "charged_creeper/frenzied_maul" -> ArenaStatuses.hasFrom(enemy, VOLI_WOUND, player);
                case "charged_creeper/thundering_smash", "charged_creeper/sky_splitter" ->
                        ArenaStatuses.hasFrom(player, VOLI_RUSH, player);
                default -> MatchBotCombos.primed(skill, combat.skills(), player, enemy, ArenaServer.now(player));
            };
            return MatchBotCombos.priority(key, distance, inReach, enemy instanceof ServerPlayer, health(player),
                    health(enemy), primed);
        }
        switch (key) {
            case "skeleton/shove", "wither/ward", "iron_golem/poppy", "elder_guardian/warding_tide",
                    "mutant_zombie/ironhide", "killer_rabbit/sneeze", "piglin/bargain_ward", "piglin/bargain_pearl",
                    "enderman/return_image", "pillager/quick_slide", "ghast/updraft",
                    "wither_skeleton/sidestep", "spider/molt",
                    "spider_jockey/draw", "bee/wingbeat", "bee/flower" -> { return 0; }
            case "killer_rabbit/grove" -> { return health(enemy) < .35 ? 120 : 0; }
            case "wither_skeleton/sentence" -> { return health(enemy) < .35 ? 120 : 80; }
            case "blaze/stoke" -> { return ArenaStatuses.has(enemy, "ignite") ? 86 : 55; }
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
            case "magma_cube/vent" -> { return ArenaStatuses.has(enemy, "ignite") ? 48 : 82; }
            case "magma_cube/splash" -> { return ArenaStatuses.has(enemy, "ignite") ? 90 : 60; }
            case "wither/brand" -> { return enemy instanceof ServerPlayer ? 86 : 45; }
            case "ender_dragon/breath" -> { return 86; }
            case "ender_dragon/landed_jaws" -> { return ArenaStatuses.stacks(enemy, "dragon_crack") > 0 ? 93 : 64; }
            case "ender_dragon/seam" -> { return 85; }
            case "ender_dragon/perch_cataclysm" -> { return health(player) < .55 ? 111 : 81; }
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

    static double detonationRadius(JsonObject skill) {
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            if ("consume_summon_blast".equals(str(effect, "type", ""))) return num(effect, "radius", 0);
        }
        return 0;
    }

    static int zombieRushPriority(double distance, boolean armed) {
        return !armed && distance > 3 && distance <= 7.5 ? 82 : 0;
    }

    static int dragonShiftPriority(boolean perched, boolean cracked, double distance, double hp) {
        if (perched) return distance > 4.6 || hp < .38 ? 90 : 0;
        return cracked && hp >= .38 && distance <= 5.6 ? 89 : 0;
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
        if (skill.has("charge")) area = SkillAimProfile.chargedArea(skill, Integer.MAX_VALUE);
        double range = switch (str(area, "anchor", "fixed")) {
            case "projectile" -> Math.min(num(area, "range", Double.POSITIVE_INFINITY),
                    num(area, "speed", .8) * (num(area, "duration", 1) - 1) + num(area, "radius", 0));
            case "path" -> SkillAimProfile.pathReach(area);
            default -> area.isEmpty() ? 0 : SkillAimProfile.fieldReach(skill, area);
        };
        for (var row : arr(skill, "effects")) {
            var effect = row.getAsJsonObject();
            range = Math.max(range, num(obj(effect, "object"), "range", 0));
            if (area.isEmpty()) range = Math.max(range, SkillAimProfile.signatureReach(effect));
            switch (str(effect, "type", "")) {
                case "frost_overcharge_buff" -> range = 16.5; // Prepare the next lance outside basic range.
                case "piercing_barrage_buff" -> range = 10.4;
                case "ambush_stealth_steroid" -> range = 12;
                case "thundering_smash_rush" -> range = 9;
                case "damage_store_release" -> range = Math.max(range, SkillAimProfile.punchReach(effect));
                case "caravan_mount", "bodyguard_bond", "swap_decoy", "consume_summon_blast" -> {
                    if (area.isEmpty()) range = Math.max(range, num(effect, "radius", 0));
                }
                case "ghast_artillery_ritual" -> range = Math.max(range, 26);
                case "golem_hero_drop" -> range = Math.max(range, 22);
                case "horse_cavalry_highway" -> range = Math.max(range, 24);
                case "horse_phantom_saddle" -> range = Math.max(range, 11.5);
                case "shulker_teleport_box" -> range = Math.max(range, 11);
                case "nautilus_anchor_hook" -> range = Math.max(range, 11.5);
                case "villager_warning_bell" -> range = Math.max(range, 11);
            }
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

    static Vec3 boltCenter(Vec3 origin, Vec3 target, double radius) {
        // Share the bolt with the target if both can stand in it. Otherwise place it along the approach.
        double distance = target.subtract(origin).horizontalDistance();
        double margin = Math.max(0, radius - .45);
        if (distance <= 2 * margin) return origin.lerp(target, .5);
        return target.lerp(origin, margin / distance);
    }

    private boolean cast(ArenaCombat combat, Choice choice, long t) {
        var skills = combat.skills();
        var skill = choice.skill;
        var area = obj(skill, "area");
        var charge = obj(skill, "charge");
        int slot = choice.slot;
        double speed = num(area, "speed", 0);
        double lead = speed > 0 ? distance(choice.aim) / speed : num(area, "delay", 0);
        // The custom pistol and prism shots travel along a fixed line over their authored lifetime.
        if (hero.equals("parched") && slot == 0 || hero.equals("illusioner") && slot < 2)
            lead = num(area, "duration", 1) * Math.clamp(distance(choice.aim) / num(area, "length", 1), 0, 1);
        if (hero.equals("creeper") && slot == 3) lead = 27;
        if (hero.equals("ender_dragon") && slot == 0 && TargetCastRules.groundPoint(skill))
            lead = DragonRework.flightTicks(distance(choice.aim)) / (double)EngineClock.scale();
        Vec3 point = choice.away ? choice.aim.position() : predict(choice.aim, lead);
        if (hero.equals("charged_creeper") && slot == 2)
            point = boltCenter(player.position(), point, num(area, "radius", 3.4));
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
            plannedHold = chargeTicks(hero + "/" + skills.activeSkill(slot), skill, distance(chargeTarget), prediction);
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
            if (choice.away) point = player.position().add(heading.scale(num(area, "range", 5)));
            else point = point.subtract(heading.scale(TargetCastRules.groundAimOffset(area)));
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
                if (hero.equals("stray") && slot == 0)
                    plannedHold = chargeTicks("stray/pierce_lance", obj(obj(combat.hero, "skills"), "pierce_lance"),
                            distance(chargeTarget), prediction);
                if (!chargeReady(progress, t, plannedHold)) return;
                if (skills.releaseCast(slot, t)) skills.finishStingAction();
            }
        }
        charging = -1;
        chargeTarget = null;
        spellAt = now + interval;
    }

    static boolean chargeReady(JsonObject progress, long t, int holdTicks) {
        // A buffered cast starts after recovery. Count from the server's live charge, not from the button press.
        long start = progress.get("startedTick").getAsLong();
        long end = progress.get("endTick").getAsLong();
        return t >= Math.min(end, start + EngineClock.legacyTicksToEngine(holdTicks));
    }

    private Vec3 predict(LivingEntity target, double ticks) {
        Vec3 drift = target.getDeltaMovement().multiply(1, 0, 1).scale(Math.clamp(ticks, 0, 12) * prediction);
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
