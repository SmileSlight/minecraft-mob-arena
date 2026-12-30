package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.combat.api.stat.StatKey;
import dev.mobarena.combat.api.stat.StatBlock;
import dev.mobarena.combat.engine.stat.DirtyStatBlock;
import dev.mobarena.fullmod.platform.FabricPlatform;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.BasicAttackTiming;
import dev.mobarena.fullmod.data.BasicVisualRange;
import dev.mobarena.fullmod.engine.EngineClock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Server-owned attacks: a model frame never awards a hit. */
public final class ArenaCombat {
    private record Flight(int serial, Vec3 position, Vec3 direction, double left, double speed, double damage,
                          String kind, String hero, ProjectileRules rules, Set<UUID> hit, LivingEntity lock,
                          double surface, Vec3 origin, double reach, double rate) {}
    private record ManualPress(long tick, int previousSerial, Vec3 direction, LivingEntity target) {}
    public final ServerPlayer owner;
    public final ServerLevel world;
    public final String heroId;
    public final JsonObject hero;
    private final ArenaSkills skills;
    private final PillagerRuntime pillager;
    private final List<Flight> flights = new ArrayList<>();
    private DirtyStatBlock stats;
    private double resource;
    private long keepResourceUntil;
    private boolean held, closed, sneaking;
    private Vec3 tapDirection;
    private LivingEntity lockedTarget;
    private final BasicAttackOrder<LivingEntity> order = new BasicAttackOrder<>();
    private long nextAttack, releaseAt = -1, actionUntil = -1;
    private BasicAttackTiming attackTiming;
    private ManualPress duePress;
    private double remainder;
    private String series = "";
    private int attackSerial;

    ArenaCombat(ServerPlayer owner, String heroId, JsonObject hero) {
        this.owner = owner; this.world = owner.level(); this.heroId = heroId; this.hero = hero;
        sneaking = owner.isShiftKeyDown();
        resource = HeroProfile.get(owner).entry().energy();
        rebuildStats();
        resource = Math.clamp(resource, 0, maximumResource());
        skills = new ArenaSkills(owner, heroId, hero);
        pillager = heroId.equals("pillager") && hero.has("pillager") ? new PillagerRuntime(this, ArenaServer.now(owner)) : null;
        var profile = HeroProfile.get(owner).entry();
        if (profile.skillCooldowns().isEmpty()) skills.restoreCooldowns(profile.cooldowns());
        else {
            var saved = new JsonObject(); profile.skillCooldowns().forEach(saved::addProperty); skills.restoreCooldowns(saved);
        }
    }
    public ArenaSkills skills() { return skills; }
    public PillagerRuntime pillager() { return pillager; }
    public StatBlock statBlock() { return stats; }
    public double resource() { return resource; }
    double resourceRegeneration(long now) {
        double rate = str(obj(hero, "resource"), "type", "none").equals("mana")
                ? stat("mana_regen") : num(obj(hero, "resource"), "regen", 0);
        return rate < 0 && now < keepResourceUntil ? 0 : rate;
    }
    public double maximumResource() {
        var config = obj(hero, "resource");
        return str(config, "type", "none").equals("mana")
                ? Math.max(num(config, "max", 0), base("mana")) : Math.max(0, num(config, "max", 0));
    }
    public void resource(double delta) { if (Double.isFinite(delta)) resource = Math.clamp(resource + delta, 0, maximumResource()); }
    void recordCombat(long now) {
        if (pillager != null) pillager.recordCombat(now);
        int grace = integer(obj(hero, "resource"), "decayAfterCombatTicks", 0);
        if (grace > 0) keepResourceUntil = now + EngineClock.legacyTicksToEngine(grace);
    }
    public void rebuildStats() {
        var values = new HashMap<String, Double>();
        int growth = Math.max(0, HeroProfile.get(owner).level() - 1);
        obj(hero, "stats").entrySet().forEach(e -> values.put(e.getKey(), e.getValue().getAsDouble()
                + num(obj(hero, "growth"), e.getKey(), 0) * growth));
        obj(hero, "growth").entrySet().forEach(e -> values.putIfAbsent(e.getKey(), e.getValue().getAsDouble() * growth));
        stats = FabricPlatform.get().stats(values);
        MatchEconomy.applyStats(owner, stats);
    }
    public double base(String key) { return stats.value(new StatKey(key)); }
    boolean rangedWeapon() {
        return heroId.equals("ender_dragon") ? !DragonRework.perched(owner)
                : str(obj(hero, "weapon"), "mode", "melee").equals("ranged");
    }
    public double stat(String key) {
        double resistance = skills == null ? 0 : switch (key) {
            case "armor" -> skills.healthResistance("armor");
            case "magic_resist" -> skills.healthResistance("magicResist");
            default -> 0;
        };
        double value = (base(key) + resistance + ArenaStatuses.bonus(owner, key) + EngineV2Mechanics.statBonus(owner, key))
                * ArenaStatuses.multiplier(owner, key) * EngineV2Mechanics.statMultiplier(owner, key);
        if (key.equals("ability_power")) {
            var gear = SeasonGear.get(owner);
            if (gear != null) value *= gear.effect(MageGear.class).apMultiplier(gear);
        }
        if (key.equals("attack_range") && heroId.equals("ender_dragon"))
            return DragonRework.basicRange(value, rangedWeapon());
        if (key.equals("attack_range") && heroId.equals("bogged")
                && ArenaStatuses.stacks(owner, SixHeroReworkMechanics.BOGGED_BARRAGE) > 0)
            return value + FrostVenomRework.BARRAGE_RANGE_BONUS;
        if (key.equals("attack_range") && heroId.equals("spider_jockey"))
            return value + EngineV2PhysicsBailout.jockeyBonusRange(owner, ArenaServer.now(owner));
        if (pillager != null && key.equals("attack_speed")) return (double) EngineClock.targetTps() / pillager.shotPeriodTicks();
        if (pillager != null && key.equals("attack_range")) {
            double range = pillager.range(ArenaServer.now(owner));
            if (range > 0) return range;
        }
        return key.equals("attack_damage") && skills != null ? value * skills.riderAttackMultiplier()
                * (pillager == null ? 1 : pillager.attackMultiplier()) : value;
    }
    void start(long now) {
        if (skills.castBlocksBasic(now) && skills.bufferCastInput(now,-2,() -> start(ArenaServer.now(owner)),() -> {})) return;
        order.clear();
        if (!attackOwnerValid() || pillager != null && pillager.salvo()) return;
        skills.interruptAttackCharges(now);
        held = true;
        if (releaseAt < 0 && now >= nextAttack) draw(now, null, null);
    }
    void tap(long now, Vec3 direction) {
        if (skills.castBlocksBasic(now) && skills.bufferCastInput(now,-1,() -> tap(ArenaServer.now(owner),direction),() -> {})) return;
        order.clear();
        // A manual press is one action even if it arrives after an older legacy held gesture.
        held = false;
        if (!attackOwnerValid() || pillager != null && pillager.salvo()) return;
        skills.interruptAttackCharges(now);
        manualPress(now, direction, null);
    }
    void tapTarget(long now, LivingEntity target, Vec3 fallback) {
        if (skills.castBlocksBasic(now) && skills.bufferCastInput(now,-1,
                () -> tapTarget(ArenaServer.now(owner),target,fallback),() -> {})) return;
        held = false;
        if (!attackOwnerValid() || pillager != null && pillager.salvo()) return;
        skills.interruptAttackCharges(now);
        Vec3 direction = lockedDirection(target);
        order.select(direction != null ? target : null, now, walking());
        if (now < nextAttack || releaseAt >= 0 && now < releaseAt) return;
        if (direction != null) manualPress(now, direction, target);
        else if (fallback != null && !MatchUnits.tower(target)) manualPress(now, fallback.normalize(), null);
    }
    private void manualPress(long now, Vec3 direction, LivingEntity target) {
        if (now < nextAttack) return;
        if (releaseAt >= 0) {
            // Only the contact-tick next press needs a same-tick handoff. Resolve contact in PROJECTILE,
            // after STATUS motion/control, and never retain or retry this manual press on a later tick.
            if (now >= releaseAt && (duePress == null || duePress.tick != now))
                duePress = new ManualPress(now, attackSerial, direction, target);
            return;
        }
        draw(now, direction, target);
    }
    boolean windingBasic() { return releaseAt >= 0; }
    boolean basicReady(long now) { return !windingBasic() && now >= nextAttack; }
    void stop() { order.clear(); pauseForSkill(); }
    /** Discard inputs the client can release while paused, without undoing a committed swing or shot. */
    void pauseInput() {
        if (MatchBot.isBot(owner)) return; // The bot and its input state freeze on the same clock.
        held = false;
        order.clear();
        duePress = null;
        skills.pauseInput(ArenaServer.now(owner));
    }
    /** Interrupt the pending swing, keeping only the exact unit deliberately clicked by this player. */
    void pauseForSkill() { held = false; skills.cancelBufferedBasic(false); cancelDraw(); }
    void releaseHold() { held = false; skills.cancelBufferedBasic(true); }
    void finishBasicTail(int serial) {
        if (serial == attackSerial && releaseAt < 0) cancelDraw();
    }
    void cancelDraw() {
        boolean pending = releaseAt >= 0;
        if (!pending && skills.protectBasicRecovery(attackSerial,ArenaServer.now(owner))) return;
        if (pending || actionUntil > ArenaServer.now(owner)) {
            ArenaServer.cue(owner, null, Wire.CUE_CANCEL, attackSerial, owner.position(), Vec3.ZERO, 0, 0);
            if (pending) CombatSounds.basic(owner, "cancel");
        }
        // Cancelling never refunds the attack period and never removes an already released projectile.
        releaseAt = -1; actionUntil = -1; duePress = null;
        attackTiming = null;
        tapDirection = null;
        lockedTarget = null;
    }
    private boolean actorValid() {
        return !closed && owner.isAlive() && !owner.isRemoved() && !owner.isSpectator() && owner.level() == world
                && ArenaServer.combat(owner) == this && ArenaServer.active(owner);
    }
    private boolean attackOwnerValid() {
        return actorValid() && owner.containerMenu == owner.inventoryMenu && owner.getInventory().getSelectedSlot() == 0;
    }
    private void settleDueRelease(long now) {
        // Only the PROJECTILE phase settles contact, after this tick's status/motion processing.
        if (releaseAt < 0 || now < releaseAt) return;
        if (!attackOwnerValid() || !canAttack() || pillager != null && !pillager.canFireBasic(now)) cancelDraw();
        else release(now);
    }
    private boolean mobileWindup() {
        return (heroId.equals("illusioner") && !ArenaStatuses.has(owner, "break_passive") && ArenaStatuses.canDash(owner))
                || EngineV2Mechanics.mobileBasicWindup(owner);
    }
    private boolean walking() {
        if (MatchBot.isBot(owner) || (ServerControl.flags(owner) & Wire.CONTROL_MOVE) != 0 || mobileWindup()) return false;
        var keys = owner.getLastClientInput();
        return keys.forward() != keys.backward() || keys.left() != keys.right() || keys.jump();
    }
    private void draw(long now, Vec3 direction, LivingEntity target) {
        if (!attackOwnerValid() || !canAttack() || ServerMotion.active(owner) || walking()) return;
        if (pillager != null && !pillager.canFireBasic(now)) return;
        boolean ranged = rangedWeapon();
        if (ranged && flights.size() >= 64) return;
        skills.deflect();
        double hail = DominationRunes.hailBonus(owner, target, direction);
        double cycle = (pillager == null ? EngineClock.targetTps() / Math.clamp(stat("attack_speed"), .1, 20)
                : pillager.shotPeriodTicks()) / (1 + hail);
        double ticks = cycle + (now == nextAttack ? remainder : 0);
        int period = Math.max(1, (int) Math.floor(ticks));
        remainder = ticks - period;
        boolean charged = pillager != null ? pillager.view(now).remaining() == 1
                : ArenaStatuses.has(owner, "attack_haste") || ArenaStatuses.has(owner, "damage_boost")
                || ArenaStatuses.bonus(owner, "attack_damage") > 0 || ArenaStatuses.bonus(owner, "attack_speed") > 0;
        attackTiming = BasicAttackTiming.ofEngine(period, ranged, obj(hero, "weapon"), charged);
        nextAttack = now + attackTiming.periodTicks();
        int scaledWindup = Math.clamp((int) Math.round(attackTiming.windupTicks() * EngineV2Mechanics.windupScale(owner)),
                1, Math.max(1, attackTiming.periodTicks() - 1));
        releaseAt = now + scaledWindup;
        order.plant(owner.getX(), owner.getZ());
        actionUntil = releaseAt + attackTiming.visualRecoveryTicks();
        series = heroId + (charged ? "|charged" : "");
        attackSerial = ArenaServer.nextCueSerial();
        tapDirection = direction;
        lockedTarget = target;
        ArenaServer.cue(owner, null, Wire.CUE_BASIC, attackSerial, owner.getEyePosition(), attackDirection(), period,
                charged ? Wire.CUE_EMPOWERED : 0);
        CombatSounds.basic(owner, "windup");
    }
    public void tickAttack(long now) {
        if (!actorValid()) { stop(); return; }
        boolean travelling = ServerMotion.active(owner);
        LivingEntity repeatTarget = order.target();
        if (repeatTarget != null) {
            boolean melee = !rangedWeapon();
            // Range and the direct ray apply from the landing point, not the middle of a vault.
            // While moving the target must still exist, be hostile and be visible to the team.
            boolean legal = travelling
                    ? world.getEntity(repeatTarget.getId()) == repeatTarget && target(owner, repeatTarget)
                        && (!repeatTarget.isInvisibleTo(owner) || PillagerRuntime.revealed(owner, repeatTarget))
                        && CombatVision.entity(owner, repeatTarget)
                    : inLockRange(repeatTarget, order.reachAllowance(lockedTarget, melee));
            if (!legal) stop();
        }
        ManualPress press = duePress;
        duePress = null;
        // The illusionist's stride accepts WASD through release. Ignore that walk's
        // accumulated drift, but retain normal interruptions for motion, CC and loss of range.
        if (windingBasic() && !travelling && mobileWindup()) order.plant(owner.getX(), owner.getZ());
        var step = order.step(now, windingBasic(), walking(), travelling, owner.getX(), owner.getZ());
        if (!attackOwnerValid()) stop();
        else if (!canAttackByStatus()) {
            if (ArenaStatuses.suspendsOwnAttack(owner)) pauseForSkill();
            else stop();
        } else if (step == BasicAttackOrder.Step.CANCEL) {
            skills.cancelBufferedBasic(false);
            cancelDraw();
        } else if (step == BasicAttackOrder.Step.WAIT || skills.castBlocksBasic(now)) cancelDraw();
        else {
            boolean manual = press != null && press.tick == now && press.previousSerial == attackSerial;
            settleDueRelease(now);
            if (releaseAt < 0 && now >= nextAttack) {
                if (manual) {
                    Vec3 direction = press.target == null ? press.direction : lockedDirection(press.target);
                    // A target accepted for this press cannot fall back to a different victim after STATUS.
                    if (press.target == null || direction != null) draw(now, direction, press.target);
                } else if (order.target() != null) {
                    if (!skills.holdsAttackOrder(now)) {
                        Vec3 direction = lockedDirection(order.target());
                        if (direction != null) draw(now, direction, order.target());
                        else stop();
                    }
                } else if (held || forcedTarget() != null) draw(now, null, null);
            }
        }
        if (flights.isEmpty()) return;
        var next = new ArrayList<Flight>();
        for (Flight flight : List.copyOf(flights)) {
            if (owner.level() != ArenaServer.world(owner)) break;
            var updated = step(flight);
            if (updated != null) next.add(updated);
        }
        flights.clear(); flights.addAll(next);
    }
    static int basicReleaseTicks(boolean ranged, boolean piercingDart, double range, double speed) {
        // The release still confirms recoil. The clipped toxic_dart event owns the entire flight.
        if (piercingDart) return 0;
        return ranged ? (int)Math.ceil(range / speed) : EngineClock.legacyTicksToEngine(4);
    }
    private void release(long now) {
        if (!attackOwnerValid() || !canAttack() || pillager != null && !pillager.canFireBasic(now)) { cancelDraw(); return; }
        var weapon = obj(hero, "weapon");
        boolean ranged = rangedWeapon();
        boolean dragonSkyShot = ranged && heroId.equals("ender_dragon");
        LivingEntity target = forcedTarget() == null ? lockedTarget : null;
        // Melee swings granted windup lock get a 0.75-block MOBA strike-leash tolerance so minor movement mid-swing doesn't self-cancel!
        Vec3 direction = target == null
                ? ArenaGeometry.basicHeading(owner, attackDirection())
                : lockedDirection(target, ranged ? 0.0 : 0.75);
        if (direction == null) { cancelDraw(); return; }
        releaseAt = -1;
        // Cosmetic follow-through can overlap a very fast next cycle; it never extends nextAttack.
        if (attackTiming != null) actionUntil = Math.max(actionUntil, now + attackTiming.visualRecoveryTicks());
        double attack = Math.max(0, stat("attack_damage"));
        double damage = dragonSkyShot ? DragonRework.skyAttackDamage(attack, stat("ability_power")) : attack;
        Vec3 start = attackOrigin();
        tapDirection = null;
        lockedTarget = null;
        int serial = attackSerial;
        double range = ArenaGeometry.basicTravel(owner, Math.clamp(pillager == null ? stat("attack_range") : pillager.range(now), .1, 64));
        double speed = EngineClock.perLegacyTickToEngine(Math.clamp(num(weapon, "projectileSpeed", 3), .05, 10));
        String suffix = (pillager != null ? pillager.view(now).remaining() == 1 : series.contains("|charged")) ? "|charged" : "";
        skills.beginBasicRecovery(serial,now,nextAttack,!suffix.isEmpty(),weapon);
        WardenEcho.released(owner, now);
        CombatSounds.basic(owner, "release");
        boolean piercingDart = heroId.equals("bogged")
                && ArenaStatuses.stacksFrom(owner, owner, SixHeroReworkMechanics.BOGGED_BARRAGE) > 0;
        int flags = suffix.isEmpty() ? 0 : Wire.CUE_EMPOWERED;
        // Regions and the wither blade already carry their own endpoints. Other releases
        // share this snapshot of actual range, including buffs, equipment and planar radius.
        if (pillager == null && !piercingDart && !"wither_skeleton".equals(heroId))
            flags = BasicVisualRange.encode(flags, range);
        ArenaServer.cue(owner, null, ranged ? Wire.CUE_PROJECTILE : Wire.CUE_CAST, serial, start, direction,
                basicReleaseTicks(ranged, piercingDart, range, speed), flags);
        if (piercingDart) {
            try (var feedback = ArenaHitFeedback.scope(owner, null, serial)) {
                FrostVenomRework.firePiercingDart(owner, start, direction, range, damage);
            }
            return;
        }
        if (pillager != null) { pillager.releaseBasic(serial, start, direction, now); return; }
        if (ranged) {
            flights.add(new Flight(serial, start, direction, range, speed, damage,
                    dragonSkyShot ? "magic" : str(weapon, "damageType", "physical"),
                    heroId, ProjectileRules.of(weapon, true), new HashSet<>(), target,
                    ArenaCombatLayers.surface(owner), start, range, 1));
            if (target != null) ArenaServer.basicLock(owner, serial, target);
            // Commit the shot at the pre-hop origin, even if the stride starts on this tick.
            if (heroId.equals("illusioner")) SunPrismRework.onBasicRelease(owner, direction, now);
        } else {
            Vec3 end = start.add(direction.scale(range));
            // CUE_CAST only transports a unit vector. Send the actual free-swing extent after
            // equipment, buffs and planar body radius, even if nothing was hit.
            if ("wither_skeleton".equals(heroId))
                EngineV2VisualEvents.beam(owner, "wither_swing", start, end, 4);
            java.util.Optional<LivingEntity> hit = (target != null && inLockRange(target, 0.75)
                    && ArenaFields.sight(owner, start, ArenaGeometry.actorCenter(owner, target)))
                    ? java.util.Optional.of(target)
                    : swept(start, end, .34).stream().findFirst();
            Vec3 objectEnd = hit.map(victim -> ArenaGeometry.contact(owner, victim, start, end, .34)).orElse(end);
            if (ArenaObjects.strike(owner, start, objectEnd, damage, .34)) { ArenaStatuses.breakConceal(owner); return; }
            hit.ifPresent(victim -> {
                try (var feedback = ArenaHitFeedback.scope(owner, null, serial)) {
                    ArenaServer.weaponHit(owner, victim, damage, str(weapon, "damageType", "physical"), owner.position());
                }
            });
        }
        ArenaStatuses.breakConceal(owner);
    }
    private LivingEntity forcedTarget() {
        var target = ArenaStatuses.forcedTarget(owner);
        return target != null && target(owner, target) && target.level() == owner.level() ? target : null;
    }
    private boolean canAttackByStatus() {
        return forcedTarget() != null ? ArenaStatuses.canForcedAttack(owner) : ArenaStatuses.canAttack(owner);
    }
    private boolean canAttack() {
        if (skills.castBlocksBasic(ArenaServer.now(owner))) return false;
        return canAttackByStatus();
    }
    private Vec3 attackDirection() {
        var target = forcedTarget();
        if (target != null) return target.getEyePosition().subtract(owner.getEyePosition()).normalize();
        if (tapDirection != null) return tapDirection;
        Vec3 aim = ServerAutoTarget.direction(owner);
        return aim == null ? owner.getLookAngle() : aim;
    }
    private Vec3 attackOrigin() {
        if (heroId.equals("ender_dragon") && rangedWeapon()) return DragonRework.mouth(owner);
        if (ArenaGeometry.usePlanar(owner))
            return new Vec3(owner.getX(), ArenaCombatLayers.surface(owner) + Math.min(1.05, owner.getEyeHeight() * .65), owner.getZ());
        return owner.getEyePosition().add(0, -.18, 0);
    }

    private boolean inLockRange(LivingEntity target) {
        return inLockRange(target, 0.0);
    }

    private boolean inLockRange(LivingEntity target, double extraMargin) {
        if (target == null || target.isRemoved() || world.getEntity(target.getId()) != target
                || !ServerAutoTarget.selectableForBasic(owner, target)) return false;
        double range = Math.clamp(pillager == null ? stat("attack_range") : pillager.range(ArenaServer.now(owner)), .1, 64) + extraMargin;
        if (ArenaGeometry.usePlanar(owner)) return ArenaGeometry.basicInRange(owner, target, range);
        return target.getBoundingBox().inflate(.28).distanceToSqr(attackOrigin()) <= range * range;
    }

    private Vec3 lockedDirection(LivingEntity target) {
        return lockedDirection(target, 0.0);
    }

    private Vec3 lockedDirection(LivingEntity target, double extraMargin) {
        if (!inLockRange(target, extraMargin)) return null;
        double range = Math.clamp(pillager == null ? stat("attack_range") : pillager.range(ArenaServer.now(owner)), .1, 64) + extraMargin;
        Vec3 from = attackOrigin(), center = ArenaGeometry.actorCenter(owner, target);
        boolean highSniper = EngineV2PhysicsBailout.isJockeyPerched(owner);
        if (!highSniper && !ArenaFields.sight(owner, from, center)) return null;
        Vec3 direction = ArenaGeometry.basicHeading(owner, center.subtract(from).normalize());
        if (direction.lengthSqr() < .0001) return null;
        Vec3 end = from.add(direction.scale(ArenaGeometry.basicTravel(owner, range)));
        var weapon = obj(hero, "weapon");
        if (!rangedWeapon())
            return direction;

        var rules = pillager == null ? ProjectileRules.of(weapon, true) : pillager.basicProjectileRules(ArenaServer.now(owner));
        if (!rules.canDamage(owner, target)) return null;
        if (rules.blockByWalls() && !highSniper) {
            var wall = ArenaFields.clip(owner, from, center);
            if (wall.getType() != HitResult.Type.MISS) return null;
        }
        return direction;
    }

    private Flight step(Flight flight) {
        Vec3 from = flight.position, direction = flight.direction;
        LivingEntity lock = flight.lock;
        if (lock != null) {
            if (lock.isRemoved() || !ArenaCombat.target(owner, lock)
                    || lock.isInvisibleTo(owner) && !PillagerRuntime.revealed(owner, lock) || !CombatVision.entity(owner, lock)
                    || !owner.level().hasChunkAt(lock.blockPosition()) || flight.hit.contains(lock.getUUID())
                    || ArenaGeometry.usePlanar(owner) && !ArenaCombatLayers.same(flight.surface, lock)) lock = null;
            else {
                Vec3 toward = ArenaGeometry.basicHeading(owner, ArenaGeometry.actorCenter(owner, lock).subtract(from).normalize());
                if (toward.lengthSqr() > .0001) direction = toward;
            }
        }
        double rate = EngineV2Mechanics.projectileSpeedMultiplier(owner, from);
        if (rate != flight.rate) {
            // Only on crossing an elder's slow field or a breeze corridor. The original
            // serial owns the mesh and trail throughout, even across overlapping fields.
            ArenaServer.fx(owner, BasicVisualRange.RATE_CHANGE + flight.serial, from,
                    new Vec3(rate, flight.left, 0), basicReleaseTicks(true, false, flight.left, flight.speed * rate));
        }
        double stepDist = Math.min(flight.speed * rate, flight.left);
        Vec3 to = from.add(direction.scale(stepDist));
        if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(to))) {
            ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, from, Vec3.ZERO, 0, 0);
            return null;
        }
        var wall = owner.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
        boolean blocked = flight.rules.blockByWalls() && !EngineV2PhysicsBailout.isJockeyPerched(owner)
                && wall.getType() != HitResult.Type.MISS;
        if (blocked) {
            to = ArenaGeometry.beforeWall(from, wall.getLocation());
            if (from.equals(to)) {
                ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, to, Vec3.ZERO, 0, 0);
                return null;
            }
        }
        var collision = flight.rules.sweep(owner, from, to, .12, flight.surface, false, true);
        Vec3 cursor = from;
        double damage = flight.damage;
        boolean planar = ArenaGeometry.usePlanar(owner);
        for (var target : collision) {
            if (flight.hit.contains(target.getUUID()) || planar && !ArenaGeometry.edgeInRange(owner, flight.origin, target, flight.reach)) continue;
            boolean damaging = flight.rules.canDamage(owner, target);
            if (!damaging && !flight.rules.blockByActors()) continue;
            Vec3 impact = ArenaGeometry.contact(owner, target, from, to, .12);
            if (ArenaObjects.strike(owner, cursor, impact, damage, .12, flight.rules.blockByWalls(), flight.surface)) {
                ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, impact, Vec3.ZERO, 0, 0);
                return null;
            }
            boolean intercepted;
            int priorHits = flight.hit.size();
            try (var feedback = ArenaHitFeedback.scope(owner, null, flight.serial)) {
                intercepted = damaging && ArenaStatuses.interceptProjectile(owner, target, from);
                if (damaging && !intercepted) ArenaServer.weaponHit(owner, target, damage, flight.kind + "_projectile", from);
            }
            flight.hit.add(target.getUUID());
            if (!damaging || intercepted || flight.rules.stopsAfter(priorHits)) {
                ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, impact, Vec3.ZERO, 0, 0);
                return null;
            }
            damage *= flight.rules.falloff();
            cursor = impact;
        }
        if (ArenaObjects.strike(owner, cursor, to, damage, .12, flight.rules.blockByWalls(), flight.surface)) {
            ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, to, Vec3.ZERO, 0, 0);
            return null;
        }
        double remaining = flight.left - from.distanceTo(to);
        if (blocked || remaining <= .001) {
            ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, to, Vec3.ZERO, 0, 0);
            return null;
        }
        return new Flight(flight.serial, to, direction, remaining, flight.speed, damage, flight.kind, flight.hero,
                flight.rules, flight.hit, lock, flight.surface, flight.origin, flight.reach, rate);
    }
    private record MeleeContact(LivingEntity target, double time) {}

    private List<LivingEntity> swept(Vec3 from, Vec3 to, double radius) {
        if (ArenaGeometry.usePlanar(owner)) {
            double range = Math.clamp(stat("attack_range"), .1, 64);
            var wall = ArenaFields.clip(owner, from, to);
            Vec3 limit = wall.getType() == HitResult.Type.MISS ? to : ArenaGeometry.beforeWall(from, wall.getLocation());
            if (from.equals(limit)) return List.of();
            return owner.level().getEntitiesOfClass(LivingEntity.class, ArenaGeometry.searchBox(owner, from, limit, radius),
                            target -> target(owner, target) && ArenaGeometry.basicInRange(owner, target, range))
                    .stream().map(target -> new MeleeContact(target, ArenaGeometry.contactFraction(owner, target, from, limit, radius, false)))
                    .filter(hit -> Double.isFinite(hit.time)
                            && ArenaFields.sight(owner, from, ArenaGeometry.actorCenter(owner, hit.target)))
                    .sorted(Comparator.comparingDouble(MeleeContact::time).thenComparingInt(hit -> hit.target.getId()))
                    .map(MeleeContact::target).toList();
        }
        return owner.level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(radius), t -> target(owner, t))
                .stream().filter(t -> {
                    var box = t.getBoundingBox().inflate(radius);
                    return (box.contains(from) || box.clip(from, to).isPresent())
                            && owner.level().clip(new ClipContext(from, t.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER,
                            ClipContext.Fluid.NONE, owner)).getType() == HitResult.Type.MISS;
                }).sorted(Comparator.comparingDouble(t -> from.distanceToSqr(t.getBoundingBox().getCenter()))).toList();
    }
    public static boolean target(ServerPlayer source, LivingEntity target) {
        if (MatchVision.isWard(target)) return MatchVision.hittableWard(source, target);
        boolean berserk = ArenaStatuses.has(source, "berserk");
        return target != source && (berserk || (!source.isAlliedTo(target) && !ArenaSummons.allied(source, target)))
                && target.isAlive() && !target.isSpectator() && !(target instanceof ArmorStand)
                && (!(target instanceof Player player) || !player.getAbilities().invulnerable && (berserk || source.canHarmPlayer(player)));
    }
    void sampleSneakState() { sneaking = owner.isShiftKeyDown(); }
    void tickSkills(long now) {
        if (pillager != null) pillager.tick(now);
        boolean pressed = owner.isShiftKeyDown();
        boolean rising = pressed && !sneaking;
        sneaking = pressed;
        if (rising) skills.trigger("sneak", null, now);
        skills.tick(now);
    }
    void tickResource(long now) {
        if (now % EngineClock.targetTps() != 0) return;
        resource(resourceRegeneration(now));
        double rawRegen = stat("health_regen");
        double recovery = ArenaStatuses.recovery(owner);
        double regenerationHealth = rawRegen * recovery;
        if (regenerationHealth > 0) owner.heal((float) regenerationHealth);
        double prevented = rawRegen - regenerationHealth;
        if (prevented > 0.05 && owner.getHealth() < owner.getMaxHealth() - 0.05F) {
            EngineV2SquadsBiomes.onPreventedHeal(owner, prevented);
        }
        persist(now);
    }
    void persist(long now) {
        var saved = new HashMap<String, Long>();
        skills.cooldownState().entrySet().forEach(e -> saved.put(e.getKey(), e.getValue().getAsLong()));
        HeroProfile.get(owner).combat((float) resource, skills.cooldownEnds(), saved).save(owner);
    }
    public void close(long now) {
        if (closed) return;
        closed = true;
        stop(); persist(now);
        for (var flight : flights) ArenaServer.cue(owner, null, Wire.CUE_FIELD_END, flight.serial, flight.position, Vec3.ZERO, 0, 0);
        flights.clear(); if (pillager != null) pillager.close(); skills.close();
    }
}
