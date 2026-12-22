package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.match.CampTiming;
import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** One bot's decisions, in 20 Hz room time. Only the movement and combat controllers execute them. */
final class MatchBotTactics {
    record Plan(Vec3 goal, LivingEntity target, boolean retreating, boolean recall, boolean basicOnly) {
        Plan(Vec3 goal, LivingEntity target, boolean retreating, boolean recall) {
            this(goal, target, retreating, recall, false);
        }
    }
    private static final int SECOND = 20;
    private final MatchRoom room;
    private final ServerPlayer player;
    private final MatchMap map;
    private final MatchUnits units;
    private final MatchBotRecovery recovery;
    private final boolean easy, hard, support, jungle, carry, frontline, assassin, artillery, twinGuns;
    private final double contactRadius;
    private final MatchBotFormation formation;
    private Road road;
    private final List<Vec3> towerSites = new ArrayList<>();
    private final Map<String, Integer> revisit = new HashMap<>();
    private final List<ServerPlayer> allies = new ArrayList<>(), enemies = new ArrayList<>();
    private final List<Mob> friends = new ArrayList<>(), creeps = new ArrayList<>(), neutrals = new ArrayList<>();
    private final List<Mob> towers = new ArrayList<>(), structures = new ArrayList<>(), ownTowers = new ArrayList<>();
    private ServerPlayer partner;
    private MatchMap.Camp camp;
    private int side = -1, now, woundedUntil, nextShop, nextGank, gankUntil, lastTarget = -1;
    private int pitWaitUntil;
    private Vec3 here, home, riverGuard, redGuard;
    private double range, damage, hp;
    private float previousHealth;

    MatchBotTactics(MatchRoom room, ServerPlayer player, String hero, String lane, String difficulty) {
        this.room = room;
        this.player = player;
        map = room.map();
        units = room.units();
        recovery = new MatchBotRecovery(difficulty);
        formation = MatchBotFormation.of(map.singleLane(), lane);
        jungle = formation.jungle();
        carry = "bot".equals(lane);
        support = "support".equals(lane);
        easy = "easy".equals(difficulty);
        hard = "hard".equals(difficulty);
        String role = HeroRoles.profession(hero);
        contactRadius = MatchBotCombos.contactRadius(hero, ArenaCatalog.snapshot().skills(hero));
        frontline = role.equals("坦克") || role.equals("战士")
                || HeroRoles.role(hero).endsWith("开团") || HeroRoles.role(hero).endsWith("游走");
        assassin = role.equals("刺客");
        artillery = hero.equals("stray");
        twinGuns = hero.equals("parched");
    }

    Vec3 spawn(int team) {
        Vec3 fountain = map.fountain(team);
        if (!map.singleLane()) return fountain;
        Vec3 start = formation.bridgeSpawn(fountain, map.nexus(team));
        return map.inside(start) && !map.wall(start) ? start : fountain;
    }

    void resetLife() {
        recovery.reset();
        previousHealth = 0;
        woundedUntil = gankUntil = pitWaitUntil = 0;
        lastTarget = -1;
        camp = null;
    }

    void recallInterrupted(int now) {
        recovery.interrupted(now);
    }

    Plan decide(int now, boolean wantsShop) {
        this.now = now;
        here = player.position();
        int team = room.side(player);
        if (team < 0 || !room.active() || player.level() != room.level() || !player.isAlive()
                || player.isSpectator() || MatchParticipant.waiting(player)) return hold();
        if (side != team) orient(team);
        hp = fraction(player);
        range = Math.clamp(ArenaServer.stat(player, "attack_range"), 1.5, 32);
        damage = Math.max(1, ArenaServer.stat(player, "attack_damage"));
        if (player.getHealth() < previousHealth - .5f) woundedUntil = now + 2 * SECOND;
        previousHealth = player.getHealth();
        double fromHome = here.distanceTo(home); // Match the fountain's 3D healing volume.
        if (fromHome <= 7) {
            nextShop = now + (easy ? 95 : hard ? 45 : 65) * SECOND;
            woundedUntil = 0;
            lastTarget = -1;
        }
        observe();
        if (V19SignatureMechanics.carryingAlly(player)) return withdraw(false);
        int attackers = nearby(enemies, here, 15);
        int backup = nearby(allies, here, 15);
        boolean underTower = towers.stream().anyMatch(t -> distance(here, t.position()) <= towerReach(t) + .6
                && (units.targeting(t, player) || !escorted(t)));
        boolean outnumbered = attackers > backup + 1 && (now < woundedUntil || nearby(enemies, here, 9) >= 2);
        boolean safe = now >= woundedUntil && attackers == 0 && !underTower
                && creeps.stream().noneMatch(m -> units.targeting(m, player) || distance(here, m.position()) < 7)
                && neutrals.stream().noneMatch(m -> units.targeting(m, player));
        LivingEntity finish = recovery.considerFinish(hp) ? finishingBlow(attackers) : null;
        var pressure = new MatchBotRecovery.Threat(underTower, outnumbered, protectedAt(here), safe, finish != null);
        switch (recovery.decide(now, hp, fromHome, pressure)) {
            case REFILL -> { return hold(); }
            case FINISH -> { return new Plan(here, finish, false, false, true); }
            case DEFEND -> { return new Plan(here, defensiveTarget(), false, false, true); }
            case SETTLE -> { return new Plan(here, null, false, false, true); }
            case STEP_BACK -> { return withdraw(false); }
            case GO_HOME -> { return withdraw(true); }
            case RECALL -> { return new Plan(here, null, true, true); }
            case ADVANCE -> {}
        }

        // A siege on our core takes precedence over farming and optional purchases.
        Vec3 core = map.nexus(side);
        LivingEntity intruder = closest(enemies, core, 28);
        if (intruder == null) intruder = closest(creeps, core, 25);
        if (intruder != null && (!easy || jungle || distance(here, core) < 55)) {
            if (safe && recovery.canRecall(now) && distance(here, core) > 68) return new Plan(here, null, false, true);
            if (canFight(intruder)) return fight(intruder, null);
            return move(intruder.position());
        }
        if (wantsShop && now >= nextShop && recovery.canRecall(now) && safe && fromHome > 40
                && structures.stream().noneMatch(s -> distance(here, s.position()) <= 18 && escorted(s)))
            return new Plan(here, null, false, true);

        if ((support || jungle) && !easy && safe && closest(enemies, here, 18) == null) {
            var eyes = room.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(9, 3, 9),
                    mob -> MatchVision.isWard(mob) && MatchVision.hittableWard(player, mob));
            var eye = closest(eyes, here, hard ? 9 : 6);
            if (canFight(eye) && safeToApproach(eye, false)) return fight(eye, null);
        }
        if (map.singleLane()) return holdLane();
        Plan rotation = contestRiver();
        if (rotation != null) return rotation;
        if (!jungle && !easy && hp > .54 && attackers == 0 && nearby(creeps, here, 13) == 0) {
            // The solo mid can rotate first after clearing. A support only leaves a safe carry.
            boolean roam = formation.lane() == 1 || support && hard && partner != null
                    && fraction(partner) > .7 && closest(enemies, partner.position(), 20) == null;
            if (roam) {
                ServerPlayer threat = null;
                double best = hard ? 55 : 34;
                for (var enemy : enemies) {
                    double d = distance(here, enemy.position());
                    if (d < best && protectedAt(enemy.position()) && safeToApproach(enemy, false)) {
                        best = d;
                        threat = enemy;
                    }
                }
                if (threat != null) return move(threat.position());
            }
        }
        return jungle ? clearJungle() : holdLane();
    }

    private void orient(int team) {
        side = team;
        home = map.fountain(side);
        if (jungle && !easy) {
            riverGuard = MatchJungle.guard(map, side, true);
            redGuard = MatchJungle.guard(map, side, false);
        }
        towerSites.clear();
        for (int teamId = 0; teamId < 2; teamId++) {
            for (int i = 0; i < 2; i++) towerSites.add(map.baseTower(teamId, i));
            for (int i : map.activeLanes())
                for (int tier = 0; tier < map.laneTowerCount(); tier++) towerSites.add(map.tower(teamId, i, tier));
        }
        road = new Road(map.lane(side, formation.lane()));
    }

    private void observe() {
        allies.clear(); enemies.clear(); friends.clear(); creeps.clear(); neutrals.clear();
        towers.clear(); structures.clear(); ownTowers.clear();
        partner = null;
        for (var other : room.players()) {
            if (other == player || !other.isAlive() || other.isSpectator() || MatchParticipant.waiting(other)
                    || !room.vision().sees(side, other)) continue;
            if (room.side(other) == side) {
                allies.add(other);
                if (support && "bot".equals(room.role(other)) || carry && "support".equals(room.role(other)))
                    partner = other;
            } else if (room.side(other) == 1 - side && CombatVision.entity(player, other)) enemies.add(other);
        }
        for (var mob : units.visibleUnits(side)) {
            boolean friendly = units.side(mob) == side;
            if (!friendly && !CombatVision.entity(player, mob)) continue;
            if (MatchUnits.building(mob)) {
                if (towerSites.stream().anyMatch(t -> distance(t, mob.position()) < 1))
                    (friendly ? ownTowers : towers).add(mob);
                if (!friendly && units.canSiege(mob)) structures.add(mob);
            } else if (units.jungle(mob)) {
                if (units.canSiege(mob)) neutrals.add(mob);
            } else (friendly ? friends : creeps).add(mob);
        }
    }

    private boolean canFight(LivingEntity target) {
        return target != null && distance(here, target.position()) <= Math.max(18, range + 4)
                && room.vision().sees(side, target) && ServerAutoTarget.selectableForBasic(player, target)
                && (target instanceof ServerPlayer || MatchVision.hittableWard(player, target) || units.canSiege(target));
    }

    private double towerReach(Mob tower) { return MatchUnits.towerReach(tower, player); }

    private boolean escorted(Mob tower) {
        boolean armed = MatchUnits.tower(tower);
        for (Mob ally : friends) {
            // Inhibitors and the nexus still require a nearby wave, but have no attack radius.
            double cover = armed ? MatchUnits.towerReach(tower, ally) : 9 + ArenaRadii.hit(ally);
            if (distance(ally.position(), tower.position()) <= cover
                    && (units.targeting(tower, ally) || ally.getHealth() > 100)) return true;
        }
        return false;
    }

    private boolean protectedAt(Vec3 point) {
        return ownTowers.stream().anyMatch(t -> distance(point, t.position()) <= towerReach(t));
    }

    private boolean inReach(LivingEntity target) {
        return target != null && distance(here, target.position()) <= reach(target) && canFight(target);
    }

    private LivingEntity finishingBlow(int attackers) {
        if (attackers == 1) {
            var enemy = closest(enemies, here, 15);
            if (enemy != null && enemy.getHealth() + enemy.getAbsorptionAmount() <= damage * .7
                    && inReach(enemy) && safeToApproach(enemy, false)) return enemy;
        }
        if (!jungle || attackers != 0) return null;
        Mob last = null;
        for (var unit : neutrals) {
            if (!units.targeting(unit, player)) continue;
            if (last != null || unit.getHealth() > damage * .85 || !inReach(unit)) return null;
            last = unit;
        }
        return last;
    }

    private LivingEntity defensiveTarget() {
        // Hold the new position, never dive right back into the same tower after a covering shot.
        var enemy = closest(enemies, here, range + 3);
        if (inReach(enemy) && safeToApproach(enemy, false)) return enemy;
        var creep = closest(creeps, here, range + 3);
        return inReach(creep) && safeToApproach(creep, false) ? creep : null;
    }

    private Plan withdraw(boolean goingHome) {
        // On the long side lanes a direct path to the fountain can run through the enemy jungle.
        double along = road.progress(here);
        Vec3 goal = !jungle && along > 19 && distance(here, road.at(along)) < 16
                ? road.offset(along - (goingHome ? 18 : 10), map.singleLane() ? formation.lateral() : 0) : home;
        for (var tower : towers) if (distance(here, tower.position()) < towerReach(tower) + 1.5) {
            Vec3 away = flat(here.subtract(tower.position()));
            if (away.lengthSqr() > .1 && goal.subtract(here).dot(away) < 1)
                goal = here.add(away.scale(8));
        }
        LivingEntity cover = null;
        if (!goingHome && hard && hp > .2 && range > 6) {
            var pursuer = closest(enemies, here, range - .5);
            if (canFight(pursuer) && towers.stream().noneMatch(t -> distance(here, t.position()) <= towerReach(t) + 1.5))
                cover = pursuer;
        }
        return new Plan(walkable(goal), cover, true, false);
    }

    private Plan holdLane() {
        double front = -1, defense = 0;
        for (var ally : friends) {
            double step = road.progress(ally.position());
            if (step > front && distance(ally.position(), road.at(step)) < 8) front = step;
        }
        for (var tower : ownTowers) {
            double step = road.progress(tower.position());
            if (step > defense && distance(tower.position(), road.at(step)) < 3) defense = step;
        }
        double line = now < MatchUnits.firstWave(map) ? Math.min(road.length / 2 - 10, defense + (easy ? 6 : 20))
                : Math.max(defense - 2, front - (frontline ? .8 : 4));
        boolean paired = partner != null && distance(partner.position(), home) >= 8
                && distance(here, partner.position()) < 20;
        if (support && paired) line = Math.min(line, road.progress(partner.position()) + (frontline ? 3 : -1));
        Vec3 station = road.offset(line, formation.lateral());
        Mob minion = null;
        double farmScore = Double.NEGATIVE_INFINITY;
        boolean lastHit = false;
        int pressure = nearby(creeps, here, 12);
        LivingEntity previousShot = twinGuns ? SunPrismRework.lastTap(player) : null;
        boolean pushing = !easy && (pressure >= 4 || protectedAt(here) || nearby(friends, here, 12) >= 5);
        for (var m : creeps) {
            double d = distance(here, m.position());
            if (d > Math.max(14, range + 3) || !canFight(m) || !safeToApproach(m, false)) continue;
            if ((support && paired || jungle && nearby(allies, m.position(), 15) > 0)
                    && (!pushing || m.getHealth() <= damage * 3.3)) continue;
            double estimate = m.getHealth();
            if (hard) {
                // Estimate damage during windup only from visible allies already attacking this minion.
                for (var f : friends) if (units.targeting(f, m)) estimate -= 10;
            }
            boolean finish = estimate <= damage * (hard ? .99 : .9);
            double score = -d - fraction(m) * (easy ? 2 : 8) + (finish ? easy ? 3 : 22 : 0)
                    + (m.getMaxHealth() > 650 ? 3 : 0)
                    + (m == previousShot && !finish ? -3 : m.getId() == lastTarget ? 2 : 0);
            if (score > farmScore) {
                minion = m;
                lastHit = finish;
                farmScore = score;
            }
        }
        ServerPlayer enemy = duel();
        boolean peel = support && paired && enemy != null && distance(enemy.position(), partner.position()) < 8;
        if (enemy != null && (peel || fraction(enemy) < .28 || !lastHit
                && (pressure < 4 || protectedAt(here) || nearby(allies, here, 11) > 0))) return fight(enemy, null);

        Mob siege = null;
        double best = Double.NEGATIVE_INFINITY;
        for (Mob structure : structures) {
            if (!canFight(structure) || !escorted(structure) || !safeToApproach(structure, true)) continue;
            double score = -distance(here, structure.position()) - fraction(structure) * 4
                    + (distance(structure.position(), map.nexus(1 - side)) < 1 ? 30 : 0);
            if (score > best) { siege = structure; best = score; }
        }
        if (siege != null && (!lastHit || pressure < 2)) return fight(siege, null);
        if (minion != null) {
            // Wait for the last hit on a contested wave instead of spending the next swing too early.
            var candidate = minion;
            boolean wait = hard && !lastHit && !pushing && minion.getHealth() < damage * 1.65
                    && friends.stream().anyMatch(f -> units.targeting(f, candidate));
            if (!wait) return fight(minion, null);
        }
        if (enemy != null && pressure < 4) return fight(enemy, null);
        double current = road.progress(here);
        // Short waypoints keep the long lanes on the road around the outside of the jungle.
        if (Math.abs(line - current) > 15)
            station = road.offset(current + Math.copySign(13, line - current), formation.lateral());
        if (support && paired && distance(partner.position(), station) > 10)
            station = map.singleLane() ? road.offset(road.progress(partner.position()) + (frontline ? 2 : -2), formation.lateral())
                    : partner.position().add(road.tangent(current).scale(frontline ? 2 : -2));
        return move(station);
    }

    private ServerPlayer duel() {
        ServerPlayer choice = null;
        double best = Double.NEGATIVE_INFINITY;
        for (var other : enemies) {
            double d = distance(here, other.position());
            if (d > Math.max(range + 1, hard ? 17 : artillery ? 16.5 : easy ? 7 : 12) || !canFight(other)
                    || !safeToApproach(other, false)) continue;
            boolean protecting = support && partner != null && distance(partner.position(), other.position()) <= 8;
            double score = -d + (1 - fraction(other)) * (easy ? 3 : assassin ? 19 : 11)
                    + (other.getId() == lastTarget ? 3 : 0) + (protecting ? 15 : 0);
            if (!easy && !protecting && hp < fraction(other) - .22 && !protectedAt(here)
                    && d > range && nearby(allies, other.position(), 12) == 0) continue;
            if (score > best) { best = score; choice = other; }
        }
        return choice;
    }

    private boolean safeToApproach(LivingEntity target, boolean siege) {
        if (distance(target.position(), map.fountain(1 - side)) <= 10) return false;
        Vec3 approach = toward(target.position(), here, Math.min(distance(target.position(), here), approachGap(target, .85)));
        for (var t : towers) {
            if (siege && escorted(t)) continue;
            double towerReach = towerReach(t);
            if (distance(approach, t.position()) <= towerReach + 1
                    || target instanceof ServerPlayer && distance(here, t.position()) < towerReach + .5) return false;
        }
        return true;
    }

    private double reach(LivingEntity target) {
        double basic = MatchUnits.siegeRange(target, range);
        return ArenaGeometry.usePlanar(player)
                ? basic + ArenaGeometry.radius(player, false) + ArenaGeometry.radius(target, false) : basic;
    }

    private double approachGap(LivingEntity target, double fraction) {
        double desired = reach(target) * fraction;
        if (artillery && target instanceof ServerPlayer)
            desired = Math.max(desired, reach(target) - .65);
        // fight() stops walking within half a block of the goal. Keep that margin inside the circle.
        return MatchUnits.building(target) || MatchVision.isWard(target) ? desired : Math.min(desired, contactRadius - .55);
    }

    private Plan fight(LivingEntity target, MatchMap.Camp site) {
        double gap = distance(here, target.position());
        double wanted = approachGap(target, range <= 6 ? .72 : hard ? .88 : easy ? .64 : .8);
        if (site != null) wanted = Math.min(wanted, 6.5);
        Vec3 goal = here;
        if (gap > wanted + .5) {
            goal = toward(target.position(), here, wanted);
            if (map.singleLane()) {
                Vec3 forward = road.tangent(road.progress(target.position()));
                Vec3 flank = formation.approach(target.position(), forward, wanted);
                // Don't run through a flanking enemy or step out over the bridge edge.
                if (target.position().subtract(here).dot(forward) > wanted && map.inside(flank)
                        && !map.wall(flank)) goal = flank;
            }
        } else if ((!easy || artillery) && range > 6 && gap < wanted * (artillery || hard ? .87 : .61)
                && target instanceof ServerPlayer) {
            goal = toward(target.position(), here, wanted);
            if (hard) {
                Vec3 away = flat(here.subtract(target.position()));
                double strafe = (now / 28 + player.getId()) % 2 == 0 ? 1.6 : -1.6;
                goal = goal.add(-away.z * strafe, 0, away.x * strafe);
            }
        }
        if (site != null && distance(goal, site.pos()) > 8) goal = toward(site.pos(), goal, 7.5);
        lastTarget = target.getId();
        return new Plan(safeGoal(goal), target, false, false);
    }

    /** A nearby laner can join a visible river fight, but will not abandon a threatened wave. */
    private Plan contestRiver() {
        if (easy || jungle || now < CampTiming.of("dragon").firstSpawn() * SECOND || hp < .58 || closest(enemies, here, 13) != null
                || nearby(creeps, here, 14) > 2) return null;
        for (var site : map.camps()) {
            if (!boss(site) || distance(here, site.pos()) > (hard ? 67 : 47)) continue;
            if (allies.stream().noneMatch(p -> "jungle".equals(room.lane(p))
                    && distance(p.position(), site.pos()) < 17)) continue;
            Mob monster = visibleMember(site);
            if (monster == null) continue;
            if (canFight(monster)) return fight(monster, site);
            return move(site.pos());
        }
        return null;
    }

    private Plan clearJungle() {
        ServerPlayer enemy = duel();
        boolean clearing = neutrals.stream().anyMatch(m -> units.targeting(m, player));
        if (enemy != null && (!clearing || fraction(enemy) < .4 || distance(here, enemy.position()) <= 6))
            return fight(enemy, null);
        if (!easy && now < 65 * SECOND) {
            return move(hard && now < 36 * SECOND ? riverGuard : redGuard);
        }
        if (!clearing && !easy && hp > .49 && now >= nextGank) {
            ServerPlayer ambush = null;
            double best = 0;
            for (var other : enemies) {
                double gap = distance(here, other.position());
                if (gap > (hard ? 65 : 44) || !safeToApproach(other, false)) continue;
                int alliesNear = nearby(allies, other.position(), 23);
                if (alliesNear == 0 && fraction(other) > .37) continue;
                if (nearby(enemies, other.position(), 18) > alliesNear + 1) continue;
                double score = 20 + (1 - fraction(other)) * 46 + alliesNear * 14 - gap;
                if (score > best) { best = score; ambush = other; }
            }
            if (ambush != null) {
                if (gankUntil <= 0) gankUntil = now + (hard ? 14 : 10) * SECOND;
                if (now < gankUntil) return move(ambush.position());
            }
            if (gankUntil > 0) {
                nextGank = now + (hard ? 9 : 18) * SECOND;
                gankUntil = 0;
            }
        }
        if (camp == null) camp = nextCamp();
        if (camp == null) return holdLane();

        // Check the camp from inside vision. A missing pack beyond a ridge says nothing about its timer.
        Mob monster = null;
        double best = Double.POSITIVE_INFINITY;
        for (var mob : neutrals) {
            if (!units.fromCamp(mob, camp)) continue;
            double score = mob.getHealth() + distance(here, mob.position()) * 16
                    - (mob.getId() == lastTarget ? 130 : 0);
            if (score < best) { best = score; monster = mob; }
        }
        if (monster != null) {
            if (boss(camp)) {
                int required = currentKind(camp).equals("baron") ? 2 : 1;
                if (nearby(allies, camp.pos(), 17) < required && monster.getHealth() > damage * 3) {
                    if (pitWaitUntil == 0) pitWaitUntil = now + 15 * SECOND;
                    if (now < pitWaitUntil && nearby(allies, camp.pos(), 48) >= required)
                        return move(MatchJungle.mouth(map, camp.pos()));
                    pitWaitUntil = 0;
                    revisit.put(camp.id(), now + 35 * SECOND);
                    camp = null;
                    return holdLane();
                }
                pitWaitUntil = 0;
            }
            if (canFight(monster)) return fight(monster, camp);
            return move(monster.position());
        }
        if (distance(here, camp.pos()) <= 5 && now >= firstSpawn(camp)
                && CombatVision.region(player, camp.pos())) {
            // Public respawn durations are estimates from the time this bot found the pit empty.
            int delay = CampTiming.of(currentKind(camp)).respawn();
            pitWaitUntil = 0;
            int next = delay == 0 ? CampTiming.of("baron").firstSpawn() * SECOND : now + delay * SECOND;
            revisit.put(camp.id(), next - (hard ? 10 : 0) * SECOND);
            camp = nextCamp();
            if (camp == null) return holdLane();
        }
        return move(camp.pos());
    }

    private MatchMap.Camp nextCamp() {
        MatchMap.Camp choice = null;
        double best = Double.NEGATIVE_INFINITY;
        for (var site : map.camps()) {
            if (site.side() >= 0 && site.side() != side) continue;
            boolean river = site.kind().equals("scuttle");
            if (site.side() < 0 && now < firstSpawn(site) - 6 * SECOND) continue;
            if (now < revisit.getOrDefault(site.id(), 0)
                    && (boss(site) || visibleMember(site) == null)) continue;
            if (boss(site) && (easy || hp < .64 || nearby(allies, site.pos(), 48)
                    < (currentKind(site).equals("baron") ? 2 : 1))) continue;
            double d = distance(here, site.pos());
            double priority = switch (site.kind()) {
                case "red" -> 34;
                case "blue" -> 30;
                case "dragon", "baron" -> hard ? 92 : 67;
                default -> river ? hard ? 72 : 42 : 0;
            };
            double score = priority - d;
            if (best < score) { best = score; choice = site; }
        }
        return choice;
    }

    private static boolean boss(MatchMap.Camp site) {
        return site.kind().equals("dragon") || site.kind().equals("baron");
    }

    private String currentKind(MatchMap.Camp site) {
        return "baron".equals(site.kind()) ? CampTiming.pitKind(now / SECOND) : site.kind();
    }

    private int firstSpawn(MatchMap.Camp site) {
        return SECOND * CampTiming.of(currentKind(site)).firstSpawn();
    }

    private Mob visibleMember(MatchMap.Camp site) {
        for (var mob : neutrals) if (units.fromCamp(mob, site)) return mob;
        return null;
    }

    Vec3 hopDirection(Plan action) {
        Vec3 origin = player.position();
        LivingEntity target = action.target();
        if (target == null || !target.isAlive() || MatchUnits.building(target) || MatchVision.isWard(target))
            return Vec3.ZERO;
        Vec3 toward = target instanceof ServerPlayer && !action.retreating() && canFight(target)
                ? target.position().subtract(origin) : Vec3.ZERO;
        Vec3 dir = releaseStep(action.goal().subtract(origin), toward, (now / 25 + player.getId()) % 2 == 0);
        if (dir.horizontalDistanceSqr() < .01) return Vec3.ZERO;
        Vec3 landing = origin.add(dir.scale(1.85));
        return safeGoal(landing).subtract(landing).horizontalDistanceSqr() < .01 ? dir : Vec3.ZERO;
    }

    static Vec3 releaseStep(Vec3 movement, Vec3 toEnemy, boolean left) {
        if (movement.horizontalDistanceSqr() >= 1) return flat(movement);
        // At comfortable range sidestep instead of leaping straight through the opponent.
        if (toEnemy.horizontalDistanceSqr() < .01) return Vec3.ZERO;
        if (toEnemy.horizontalDistanceSqr() < 16) return flat(toEnemy).scale(-1);
        Vec3 across = new Vec3(-toEnemy.z, 0, toEnemy.x).normalize();
        return left ? across : across.scale(-1);
    }

    private Plan hold() { return new Plan(here, null, false, false); }
    private Plan move(Vec3 goal) { return new Plan(safeGoal(goal), null, false, false); }

    private Vec3 safeGoal(Vec3 goal) {
        for (var t : towers) {
            double towerReach = towerReach(t);
            if (distance(goal, t.position()) < towerReach + 1.7 && !escorted(t))
                goal = toward(t.position(), here, towerReach + 1.8);
        }
        Vec3 fountain = map.fountain(1 - side);
        if (distance(goal, fountain) < 10) goal = toward(fountain, here, 10.5);
        return walkable(goal);
    }

    private Vec3 walkable(Vec3 goal) {
        Vec3 at = new Vec3(goal.x, map.groundY(), goal.z);
        if (map.inside(at) && !map.wall(at)) return at;
        for (int r = 1; r <= 6; r++) for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            Vec3 point = at.add(Math.cos(angle) * r, 0, Math.sin(angle) * r);
            if (map.inside(point) && !map.wall(point)) return point;
        }
        return here;
    }

    private static Vec3 flat(Vec3 delta) { return delta.multiply(1, 0, 1).normalize(); }
    private static Vec3 toward(Vec3 from, Vec3 to, double length) {
        return from.add(flat(to.subtract(from)).scale(length));
    }
    private static double distance(Vec3 a, Vec3 b) {
        double x = a.x - b.x, z = a.z - b.z;
        return Math.sqrt(x * x + z * z);
    }
    private static double fraction(LivingEntity entity) { return (double)entity.getHealth() / Math.max(1, entity.getMaxHealth()); }
    private static int nearby(List<? extends LivingEntity> entities, Vec3 at, double radius) {
        int count = 0;
        for (var entity : entities) if (distance(entity.position(), at) <= radius) count++;
        return count;
    }
    private static <T extends LivingEntity> T closest(List<T> entities, Vec3 at, double radius) {
        T result = null;
        for (T entity : entities) {
            double d = distance(entity.position(), at);
            if (d <= radius) { result = entity; radius = d; }
        }
        return result;
    }

    /** Distance along the polyline lets the same wave and retreat logic work for both sides and bends. */
    private static final class Road {
        final List<Vec3> points;
        final double[] steps;
        final Vec3[] forward;
        final double length;
        Road(List<Vec3> points) {
            this.points = points;
            steps = new double[points.size()];
            forward = new Vec3[points.size() - 1];
            for (int i = 0; i < forward.length; i++) {
                Vec3 delta = points.get(i + 1).subtract(points.get(i));
                forward[i] = flat(delta);
                steps[i + 1] = steps[i] + delta.horizontalDistance();
            }
            length = steps[steps.length - 1];
        }
        double progress(Vec3 p) {
            double nearest = Double.POSITIVE_INFINITY, along = 0;
            for (int i = 0; i < forward.length; i++) {
                Vec3 a = points.get(i), f = forward[i];
                double dx = p.x - a.x, dz = p.z - a.z;
                double t = Math.clamp(dx * f.x + dz * f.z, 0, steps[i + 1] - steps[i]);
                dx -= f.x * t;
                dz -= f.z * t;
                double d2 = dx * dx + dz * dz;
                if (d2 < nearest) { nearest = d2; along = steps[i] + t; }
            }
            return along;
        }
        private int segment(double along) {
            int index = 0;
            while (index + 1 < forward.length && steps[index + 1] < along) index++;
            return index;
        }
        Vec3 tangent(double along) { return forward[segment(along)]; }
        Vec3 at(double along) {
            int i = segment(along);
            return points.get(i).add(forward[i].scale(Math.clamp(along, 0, length) - steps[i]));
        }
        Vec3 offset(double along, double lateral) {
            Vec3 direction = tangent(along);
            return at(along).add(-direction.z * lateral, 0, direction.x * lateral);
        }
    }
}
