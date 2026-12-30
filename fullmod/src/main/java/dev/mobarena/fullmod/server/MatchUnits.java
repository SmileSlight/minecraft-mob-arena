package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.MinionBountyPacket;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.CampTiming;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.MatchPackets.Flight;
import dev.mobarena.fullmod.match.MatchPackets.Volley;
import dev.mobarena.fullmod.match.StructureProfile;
import dev.mobarena.fullmod.match.TowerCollision;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/** One room's wave clock, siege order, neutral camps and combat. Room time is in 20 Hz logical ticks. */
final class MatchUnits implements AutoCloseable {
    private static final int SECOND = 20;
    private static final int GROWTH_PERIOD = 90 * SECOND;
    private static final double GUARD_RADIUS = 7.5;
    private static final double MINION_SPEED = 3.15;
    private static final double CAMP_LEASH = 15.5;
    private static final int INHIBITOR_REBUILD = 300 * SECOND;
    // Bounds a deliberately stalled lane without removing or resetting units already in combat.
    private static final int MAX_PER_LANE = 36;
    private static final String MARKER = "mobarena_match_unit";
    private static final String BUILDING = "mobarena_match_building";
    private static final Map<UUID, Entity> TRACKED = new HashMap<>();
    private static final Map<UUID, Unit> ANCHORS = new HashMap<>();
    // Native mob pushes may occur between lane updates, outside the minion steering code.
    private static final Map<LivingEntity, MatchUnits> MOBILE_ROOMS = new IdentityHashMap<>();
    private static boolean registered;

    static int firstWave(MatchMap map) { return (map.singleLane() ? 20 : 30) * SECOND; }

    static int wavePeriod(MatchMap map, int age) {
        if (map.singleLane()) return 25 * SECOND;
        return (age >= 30 * 60 * SECOND ? 20 : age >= 14 * 60 * SECOND ? 25 : 30) * SECOND;
    }

    record Wave(int melee, int ranged, int heavy, boolean superWave) {
        int size() { return melee + ranged + heavy; }
    }

    static Wave wavePlan(MatchMap map, int age, int wave, boolean superWave, int breaches) {
        boolean bridge = map.singleLane();
        boolean middle = !bridge && age >= 14 * 60 * SECOND && age < 25 * 60 * SECOND;
        int interval = bridge ? 2 : age >= 25 * 60 * SECOND ? 1 : middle ? 2 : 3;
        boolean cannon = wave % interval == 0;
        int heavy = superWave ? !bridge && breaches == map.activeLanes().size() ? 2 : 1 : cannon ? 1 : 0;
        return new Wave(middle && cannon ? 2 : 3, !bridge && age >= 30 * 60 * SECOND ? 2 : 3,
                heavy, superWave);
    }

    static double rowOffset(int count, int index) {
        return (index - (count - 1) / 2.0) * (count == 2 ? 1.6 : 1.22);
    }

    // Clear the nexus plinth and separate adjacent lanes even when all three send double supers.
    static final double HEAVY_START = 2.5, RANGED_START = HEAVY_START + 1.5, MELEE_START = RANGED_START + 1.5;

    static double sharedXp(MatchMap map, int base, int players) {
        if (players < 1) return 0;
        if (players == 1) return base;
        // The bridge has one lane and no jungle income. Keep its five-way catch-up pool.
        return Math.min(base, base * (map.singleLane() ? 2.4 : 1.24) / players);
    }

    enum MinionLoot {
        FRONT(20, 62), BACK(14, 31), HEAVY(50, 75);

        final int base, xp;

        MinionLoot(int base, int xp) {
            this.base = base;
            this.xp = xp;
        }

        // Snapshot on spawn. The first cannon at 1:30 pays 50, the next at 3:00 pays 51.
        int gold(int departure) {
            return this == HEAVY ? base + Math.max(0, departure / GROWTH_PERIOD - 1) : base;
        }
    }

    private enum Type {
        // Health, damage, edge-to-edge range, period in room ticks, last-hit gold and XP.
        FRONT("近卫兵", EntityType.HUSK, .68, 210, 7, 1.45, 24, MinionLoot.FRONT),
        BACK("射手兵", EntityType.SKELETON, .61, 135, 12, 6.2, 30, MinionLoot.BACK),
        CANNON("破阵炮兵", EntityType.PILLAGER, .88, 450, 24, 6.75, 28, MinionLoot.HEAVY),
        SUPER("攻城卫士", EntityType.HUSK, 1.13, 950, 52, 1.8, 24, MinionLoot.HEAVY),
        // Towers use their own measured lane cross-section instead of a fixed edge-to-edge range.
        TOWER("防御塔", EntityType.HUSK, 1.69, 3350, MatchMissile.TowerHeat.base(0), 0, 24, 0, 0),
        INHIBITOR("兵营水晶", EntityType.HUSK, 1.37, 2650, 0, 0, 0, 50, 100),
        NEXUS("基地核心", EntityType.HUSK, 1.7, 4400, 0, 0, 0, 0, 0),
        BLUE("潮汐守卫", EntityType.IRON_GOLEM, 1.13, 950, 39, 1.8, 35, MatchJungle.Loot.BLUE),
        RED("赤岩兽", EntityType.RAVAGER, .96, 950, 43, 1.7, 36, MatchJungle.Loot.RED),
        WOLVES("苍狼", EntityType.WOLF, 1.28, 480, 24, 1.4, 30, MatchJungle.Loot.WOLVES),
        RAPTORS("翎爪兽", EntityType.SPIDER, 1.08, 375, 21, 1.3, 32, MatchJungle.Loot.RAPTORS),
        KRUGS("岩甲兽", EntityType.IRON_GOLEM, .8, 635, 33, 1.6, 38, MatchJungle.Loot.KRUGS),
        GROMP("沼泽巨蛙", EntityType.FROG, 2.8, 870, 39, 2.8, 37, MatchJungle.Loot.GROMP),
        SMALL_WOLF("幼狼", EntityType.WOLF, .82, 125, 7, 1.2, 34, MatchJungle.Loot.SMALL_WOLF),
        SMALL_RAPTOR("翎爪幼兽", EntityType.CAVE_SPIDER, .85, 95, 5, 1.2, 36, MatchJungle.Loot.SMALL_RAPTOR),
        SMALL_KRUG("岩甲幼兽", EntityType.IRON_GOLEM, .48, 175, 9, 1.3, 34, MatchJungle.Loot.SMALL_KRUG),
        SCUTTLE("河道巡蟹", EntityType.CAVE_SPIDER, 1.65, 690, 0, 0, 0, MatchJungle.Loot.SCUTTLE),
        DRAGON("小龙 · 风翼龙", EntityType.PHANTOM, 3.5, 3400, 80, 5, 35, MatchJungle.Loot.DRAGON),
        HERALD("峡谷先锋", EntityType.PHANTOM, 4, 5800, 105, 3.25, 35, MatchJungle.Loot.HERALD),
        BARON("大龙 · 渊脊龙", EntityType.PHANTOM, 5, 9000, 155, 5.5, 30, MatchJungle.Loot.BARON);

        final String name;
        final EntityType<? extends Mob> entity;
        final double scale, health, damage, range;
        final int period, gold, xp;

        Type(String name, EntityType<? extends Mob> entity, double scale, double health,
             double damage, double range, int period, MinionLoot loot) {
            this(name, entity, scale, health, damage, range, period, loot.base, loot.xp);
        }

        Type(String name, EntityType<? extends Mob> entity, double scale, double health,
             double damage, double range, int period, MatchJungle.Loot loot) {
            this(name, entity, scale, health, damage, range, period, loot.gold, loot.xp);
        }

        Type(String name, EntityType<? extends Mob> entity, double scale, double health,
             double damage, double range, int period, int gold, int xp) {
            this.name = name;
            this.entity = entity;
            this.scale = scale;
            this.health = health;
            this.damage = damage;
            this.range = range;
            this.period = period;
            this.gold = gold;
            this.xp = xp;
        }

        boolean minion() { return this == FRONT || this == BACK || this == CANNON || this == SUPER; }
        boolean structure() { return this == TOWER || this == INHIBITOR || this == NEXUS; }
        boolean boss() { return this == DRAGON || this == HERALD || this == BARON; }
        boolean archer() { return this == BACK || this == CANNON; }
        int windup() {
            return switch (this) {
                case FRONT -> 7;
                case SUPER -> 9;
                case BACK -> 10;
                case CANNON -> 12;
                default -> 0;
            };
        }

        // Growth is snapshotted on spawn. Neither the first pack nor the first epic gets
        // pre-spawn scaling, and a live unit never gains health in the middle of a fight.
        int growthSteps(MatchMap map, int age, Camp camp) {
            if (structure() || this == HERALD && camp == null) return 0;
            if (camp != null && !boss()) return Math.min(camp.level - 1, 16);
            int since = age - (minion() ? firstWave(map) : camp.timing.firstSpawn() * SECOND);
            return Math.clamp(since / GROWTH_PERIOD, 0, boss() ? 12 : 16);
        }
    }

    /** A wave keeps its formation across bends. Pursuit may take a unit past a waypoint without
     * ever touching it. Re-project from the new position and steer ahead, never back to the pull. */
    static final class LaneMarch {
        private final List<Vec3> route;
        private final double lateral;
        private int next = 1;
        private Vec3 forward;

        LaneMarch(List<Vec3> route, double lateral) {
            this.route = route;
            this.lateral = lateral;
            forward = route.get(next).subtract(route.get(next - 1)).normalize();
        }

        Vec3 spawnPosition(double ahead) {
            return route.getFirst().add(forward.x * ahead - forward.z * lateral, 0,
                    forward.z * ahead + forward.x * lateral);
        }

        private double ahead(Vec3 from, Vec3 goal) {
            return (goal.x - from.x) * forward.x + (goal.z - from.z) * forward.z;
        }

        Vec3 heading() { return forward; }

        boolean forwardStep(Vec3 motion) { return motion.dot(forward) >= -1e-8; }

        void observe(Vec3 position) {
            while (next < route.size() - 1 && ahead(position, route.get(next)) <= 1.25) {
                next++;
                forward = route.get(next).subtract(route.get(next - 1)).normalize();
            }
        }

        Vec3 goal(Vec3 position) {
            Vec3 end = route.get(next);
            double remaining = ahead(position, end);
            if (remaining <= 0) return position;
            // A short rolling lead rejoins the original file even on a long straight.
            // Look through intermediate waypoints. A live tower can occupy the waypoint itself.
            double back = next == route.size() - 1 ? Math.max(0, remaining - 3.5) : remaining - 3.5;
            return end.add(-forward.z * lateral - forward.x * back, 0, forward.x * lateral - forward.z * back);
        }

        boolean canPursue(Vec3 from, Vec3 target, double reach) {
            // An opponent crossing behind the line may still be struck from here.
            return ahead(from, target) >= 0 || horizontal(from, target) <= reach * reach;
        }
    }

    /** Tower fire and epic splash never qualify for on-basic gear reactions. */
    enum Contact {
        LANE, MONSTER, TOWER, SPLASH;

        boolean gearBasic() { return this == LANE || this == MONSTER; }
        double steelcaps(double amount) {
            return StarterGear.steelcaps(amount, gearBasic(), this == MONSTER);
        }
    }

    /** All direct unit hits use combat_physical. Keep splash separate from the main target
     * so a dragon cannot trigger Thornmail on each of its collateral victims. */
    static final class UnitAttack extends DamageSource {
        private final Type unit;
        private final Contact contact;

        private UnitAttack(Holder<DamageType> damage, Mob attacker, Type unit, boolean splash) {
            super(damage, attacker, attacker);
            this.unit = unit;
            contact = splash ? Contact.SPLASH : unit == Type.TOWER ? Contact.TOWER
                    : unit.minion() ? Contact.LANE : Contact.MONSTER;
        }

        @Override public boolean scalesWithDifficulty() { return false; }
        boolean projectile() { return unit.archer(); }
        boolean basic() { return contact != Contact.SPLASH; }
        boolean gearBasic() { return contact.gearBasic(); }

        double mitigate(Gear gear, double amount) {
            return contact == Contact.MONSTER && gear.has("steelcaps") ? contact.steelcaps(amount) : amount;
        }

        void retaliate(Gear gear, LivingEntity attacker) {
            if (!gearBasic() || !attacker.isAlive() || attacker.isRemoved() || !gear.p.isAlive()
                    || MatchParticipant.waiting(gear.p) || !gear.has("thornmail")) return;
            gear.buff(attacker, "grievous", .4, 3);
            gear.damage(attacker, TankGear.thorns(gear.bonus("armor")), "magic");
        }
    }

    private static final class Unit {
        final Type type;
        final Mob mob;
        final int side;
        final Vec3 home;
        final int lane;
        final int tier;
        final Camp camp;
        final float damage;
        final UnitAttack source, splash;
        final CannonAssists assists;
        final TowerOrder<LivingEntity> siege;
        LaneMarch march;
        MinionMotion forced;
        int nextAttack;
        int nextScan;
        int tauntUntil;
        final MatchMissile.TowerHeat heat;
        final MatchTowerReach coverage;
        TowerPlating plates;
        int gold;
        double siegeResistance = 1;
        int lastWaveNearby = Integer.MIN_VALUE;
        int returnStarted;
        int rejoinUntil;
        int lastAttack;
        boolean returning;
        Vec3 chaseOrigin;
        LivingEntity target;
        Windup windup;

        Unit(Type type, Mob mob, Vec3 home, int side, int lane, int tier, Camp camp, float damage, MatchTowerReach coverage) {
            this.type = type;
            this.mob = mob;
            this.home = home;
            this.side = side;
            this.lane = lane;
            this.tier = tier;
            this.camp = camp;
            this.damage = damage;
            this.coverage = coverage;
            heat = type == Type.TOWER ? new MatchMissile.TowerHeat() : null;
            plates = type == Type.TOWER ? new TowerPlating(lane >= 0) : null;
            gold = type.gold;
            assists = type == Type.CANNON ? new CannonAssists() : null;
            siege = type.minion() ? new TowerOrder<>() : null;
            var key = ResourceKey.create(Registries.DAMAGE_TYPE, HeroKit.id("combat_physical"));
            var registry = mob.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
            source = new UnitAttack(registry.getOrThrow(key), mob, type, false);
            splash = type.boss() ? new UnitAttack(registry.getOrThrow(key), mob, type, true) : null;
        }
    }

    private static final class Camp {
        final MatchMap.Camp site;
        CampTiming timing;
        final Vec3 patrol;
        Type leader;
        final List<Unit> pack = new ArrayList<>();
        final Map<UUID, Integer> contributors = new HashMap<>();
        int level;
        int due;
        int lastContact;
        int shrineSide = -1;
        int shrineUntil;

        Camp(MatchMap map, MatchMap.Camp site) {
            this.site = site;
            setLeader(site.kind().equals("baron") ? CampTiming.pitKind(0) : site.kind());
            patrol = leader == Type.SCUTTLE ? MatchJungle.patrolAxis(map, site.pos()) : Vec3.ZERO;
        }

        void setLeader(String kind) {
            leader = Type.valueOf(kind.toUpperCase(java.util.Locale.ROOT));
            timing = CampTiming.of(kind);
            due = timing.firstSpawn() * SECOND;
        }
    }

    private static final class Windup {
        final LivingEntity target;
        final Vec3 origin;
        final int release;
        Vec3 lastPosition;

        Windup(Unit u, int now) {
            target = u.target;
            origin = u.mob.position();
            lastPosition = target.position();
            release = now + u.type.windup();
        }
    }

    private record Shot(Unit shooter, LivingEntity target, MatchMissile missile, float damage) {}
    private record NeutralAttack(Unit shooter, LivingEntity target, int impact, float damage) {}

    private final MatchRoom room;
    private final MatchTowerPath towerPath = new MatchTowerPath();
    private final List<Unit> liveTowers = new ArrayList<>(22);
    private final Map<UUID, Unit> actors = new LinkedHashMap<>();
    private final List<Camp> camps = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<NeutralAttack> neutralAttacks = new ArrayList<>();
    private final Map<ServerPlayer, List<Flight>> volleys = new LinkedHashMap<>();
    private int missileId;
    private int towerReceipt;
    private boolean firstTowerPaid;
    private record Charge(Unit body, Unit tower, UUID summoner, int release) {}
    private Charge herald;
    private record TowerFall(int id, int side, Vec3 home, int start, boolean seenByAttackers) {}
    private final List<TowerFall> towerFalls = new ArrayList<>();
    private final Unit[][][] towers;
    private final Unit[][] inhibitors = new Unit[2][3];
    private final int[][] rebuild = new int[2][3];
    private final Unit[][] baseTowers = new Unit[2][2];
    private final int[] ancientUntil = new int[2];
    private final int[] drakes = new int[2];
    private final int[][] minions = new int[2][3];
    private int nextWave;
    private int wave;
    private boolean playing;

    MatchUnits(MatchRoom room) {
        this.room = room;
        towers = new Unit[2][3][room.map().laneTowerCount()];
        nextWave = firstWave(room.map());
    }

    static void register() {
        if (registered) return;
        registered = true;
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity.getTags().contains(MARKER) && TRACKED.get(entity.getUUID()) != entity) {
                level.getScoreboard().removePlayerFromTeam(entity.getScoreboardName());
                entity.discard();
            }
        });
    }

    static boolean place(ServerLevel level, Entity entity) {
        entity.addTag(MARKER);
        TRACKED.put(entity.getUUID(), entity);
        if (level.addFreshEntity(entity)) return true;
        TRACKED.remove(entity.getUUID(), entity);
        entity.discard();
        return false;
    }

    private void discard(Entity entity) {
        TRACKED.remove(entity.getUUID(), entity);
        if (entity.getTeam() != null) room.level().getScoreboard().removePlayerFromTeam(entity.getScoreboardName());
        if (!entity.isRemoved()) entity.discard();
    }

    static boolean objective(LivingEntity entity) {
        return entity != null && entity.getTags().contains(MARKER);
    }

    static boolean building(LivingEntity entity) {
        return entity != null && entity.getTags().contains(BUILDING);
    }

    static boolean tower(LivingEntity target) {
        if (!building(target)) return false;
        var anchor = ANCHORS.get(target.getUUID());
        return anchor != null && anchor.mob == target && anchor.type == Type.TOWER;
    }

    /** Bot safety uses exactly the same contact distance as the server's tower order. */
    static double towerReach(LivingEntity tower, LivingEntity target) {
        var anchor = ANCHORS.get(tower.getUUID());
        if (anchor == null || anchor.mob != tower || anchor.coverage == null) return 0;
        return reach(anchor, target);
    }

    /** Only caps basic attacks against towers. The caller still adds both units' contact radii. */
    static double siegeRange(LivingEntity target, double range) {
        if (!tower(target)) return range;
        return ANCHORS.get(target.getUUID()).coverage.siegeRange(range, ArenaRadii.hit(target));
    }

    /** Buildings have collidable attack anchors but no hero health, status or execute mechanics. */
    static final class Siege {
        private Siege() {}

        static boolean directBasic(boolean weaponContact, String skill, String type) {
            return weaponContact && skill == null && switch (type) {
                case "physical", "physical_projectile", "magic", "magic_projectile" -> true;
                default -> false;
            };
        }

        static double multiplier(int lastWaveNearby) {
            return lastWaveNearby == Integer.MIN_VALUE ? .30 : 1;
        }

        static boolean canDamage(int attackingSide, int defendingSide, boolean exposed,
                                 boolean heroStrike, boolean laneStrike) {
            return attackingSide == 1 - defendingSide && exposed && (heroStrike || laneStrike);
        }
    }

    static double siegeScale(LivingEntity target) {
        Unit structure = ANCHORS.get(target.getUUID());
        return structure != null && structure.mob == target
                ? Siege.multiplier(structure.lastWaveNearby) * structure.siegeResistance : 0;
    }

    private Unit unit(LivingEntity entity) {
        if (entity == null) return null;
        var found = actors.get(entity.getUUID());
        return found != null && found.mob == entity ? found : null;
    }

    boolean owns(LivingEntity target) { return unit(target) != null; }
    List<Mob> visibleUnits(int side) {
        List<Mob> visible = new ArrayList<>();
        for (Unit u : actors.values())
            if (u.mob.isAlive() && !u.mob.isRemoved() && room.vision().sees(side, u.mob)) visible.add(u.mob);
        return visible;
    }
    boolean canSiege(LivingEntity target) {
        Unit u = unit(target);
        return u != null && !u.returning && exposed(u);
    }
    boolean targeting(LivingEntity source, LivingEntity target) {
        Unit u = unit(source);
        return u != null && u.target == target;
    }
    boolean largeMonster(LivingEntity target) {
        var u = unit(target);
        return u != null && u.camp != null && u.tier == 0;
    }
    boolean laneMinion(LivingEntity target) {
        var u = unit(target);
        return u != null && u.type.minion();
    }
    boolean jungle(LivingEntity target) { var u = unit(target); return u != null && u.camp != null; }
    boolean fromCamp(LivingEntity target, MatchMap.Camp site) {
        Unit u = unit(target);
        return u != null && u.camp != null && u.camp.site.equals(site);
    }
    int side(LivingEntity target) { var u = unit(target); return u == null ? -1 : u.side; }

    void start() {
        if (playing) return;
        playing = true;
        MatchMap map = room.map();
        for (int side = 0; side < 2; side++) {
            for (int lane : map.activeLanes()) {
                for (int tier = 0; tier < map.laneTowerCount(); tier++) {
                    towers[side][lane][tier] = spawn(Type.TOWER, map.tower(side, lane, tier), side, lane, tier, null);
                }
                inhibitors[side][lane] = spawn(Type.INHIBITOR, map.inhibitor(side, lane), side, lane, 0, null);
            }
            for (int i = 0; i < 2; i++) {
                baseTowers[side][i] = spawn(Type.TOWER, map.baseTower(side, i), side, -1, i, null);
            }
            spawn(Type.NEXUS, map.nexus(side), side, -1, -1, null);
        }
        for (var site : map.camps()) camps.add(new Camp(map, site));
    }

    private Unit spawn(Type type, Vec3 at, int side, int lane, int tier, Camp camp) {
        ServerLevel level = room.level();
        Mob mob = type.entity.create(level, EntitySpawnReason.TRIGGERED);
        if (mob == null) throw new IllegalStateException("Unable to create " + type);
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.setPersistenceRequired();
        mob.setCanPickUpLoot(false);
        mob.skipDropExperience();
        mob.setNoGravity(true);
        mob.getAttribute(Attributes.SCALE).setBaseValue(type.scale);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(type.structure() || type.boss() ? 1 : .35);
        if (type.structure()) mob.addTag(BUILDING);
        if (type.minion()) {
            var weapon = switch (type) {
                case BACK -> Items.BOW;
                case CANNON -> Items.CROSSBOW;
                case SUPER -> Items.DIAMOND_AXE;
                default -> Items.IRON_SWORD;
            };
            MatchUnitArt.uniform(mob, side, type == Type.SUPER || type == Type.CANNON, weapon);
            if (mob instanceof Raider raider) raider.setCanJoinRaid(false);
            // A lane archer's uniform must not wear out in daylight and expose it to sun damage.
            if (type == Type.BACK)
                mob.getItemBySlot(EquipmentSlot.HEAD).set(DataComponents.UNBREAKABLE, net.minecraft.util.Unit.INSTANCE);
            if (!type.archer()) {
                // Align the middle of the weapon stroke with contact, including at 60 native ticks/s.
                mob.getMainHandItem().set(DataComponents.SWING_ANIMATION,
                        new SwingAnimation(SwingAnimationType.WHACK, EngineClock.legacyTicksToEngine(2 * type.windup())));
            }
        }
        mob.setPos(at);
        int steps = type.growthSteps(room.map(), room.age(), camp);
        double health = type == Type.HERALD && side >= 0 ? 1600
                : type.health * (1 + steps * (type.minion() ? .075 : type.boss() ? .05 : .09));
        double damage = type.damage * (1 + steps * (type.minion() ? .045 : type.boss() ? .025 : .035));
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.round(health));
        mob.setHealth(mob.getMaxHealth());
        if (mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) mob.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(0);
        String label = type == Type.TOWER && lane < 0 ? "核心守卫塔" : type.name;
        if (type == Type.HERALD && side >= 0) label = sideName(side) + " · 峡谷先锋";
        var name = type.structure() ? Component.literal(label)
                : Component.translatableWithFallback("mobarena.object.unit." + type.name() + "." + side, label);
        mob.setCustomName(name.withStyle(side == 0 ? ChatFormatting.AQUA
                : side == 1 ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (type.structure()) MatchUnitArt.anchor(mob);
        mob.setCustomNameVisible(type.structure() || type.boss());
        if (side >= 0) level.getScoreboard().addPlayerToTeam(mob.getScoreboardName(), room.team(side));
        if (!place(level, mob)) {
            level.getScoreboard().removePlayerFromTeam(mob.getScoreboardName());
            throw new IllegalStateException("Unable to place " + type + " at " + at);
        }
        MatchTowerReach coverage = type == Type.TOWER ? MatchTowerReach.at(room.map(), side, lane, tier) : null;
        var u = new Unit(type, mob, at, side, lane, tier, camp, (float)damage, coverage);
        actors.put(mob.getUUID(), u);
        if (type.minion()) minions[side][lane]++;
        if (type.structure()) ANCHORS.put(mob.getUUID(), u);
        else MOBILE_ROOMS.put(mob, this);
        if (type == Type.TOWER) {
            u.siegeResistance = TowerPlating.resistanceMultiplier(lane, tier, room.age());
            towerPath.add(at, mob::isAlive);
            liveTowers.add(u);
        }
        if (camp != null) camp.pack.add(u);
        return u;
    }

    private void spawnPack(Camp camp) {
        var at = camp.site.pos();
        camp.contributors.clear();
        double average = room.players().stream().mapToInt(ArenaServer::level).average().orElse(1);
        camp.level = MatchJungle.campLevel(average, camp.level == 0 && camp.site.side() >= 0);
        spawn(camp.leader, at, -1, -1, 0, camp);
        switch (camp.leader) {
            case WOLVES -> {
                spawn(Type.SMALL_WOLF, at.add(1.6, 0, 1.2), -1, -1, 1, camp);
                spawn(Type.SMALL_WOLF, at.add(-1.6, 0, 1.2), -1, -1, 2, camp);
            }
            case RAPTORS -> {
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2;
                    spawn(Type.SMALL_RAPTOR, at.add(1.65 * Math.cos(a), 0, 1.65 * Math.sin(a)), -1, -1, i + 1, camp);
                }
            }
            case KRUGS -> spawn(Type.SMALL_KRUG, at.add(1.5, 0, 0), -1, -1, 1, camp);
            default -> {}
        }
        if (camp.leader.boss()) announce(camp.leader.name + " 已降临河谷");
    }

    private int breaches(int side) {
        int count = 0;
        for (int lane : room.map().activeLanes()) if (inhibitors[side][lane] == null) count++;
        return count;
    }

    private void spawnWave() {
        MatchMap map = room.map();
        wave++;
        int departure = nextWave;
        nextWave += wavePeriod(map, departure);
        for (int side = 0; side < 2; side++) {
            int breaches = breaches(1 - side);
            for (int lane : map.activeLanes()) {
                if (minions[side][lane] >= MAX_PER_LANE) continue;
                List<Vec3> route = map.lane(side, lane);
                var plan = wavePlan(map, departure, wave, inhibitors[1 - side][lane] == null, breaches);
                spawnRow(side, lane, route, Type.FRONT, plan.melee, MELEE_START, departure);
                spawnRow(side, lane, route, Type.BACK, plan.ranged, RANGED_START, departure);
                spawnRow(side, lane, route, plan.superWave ? Type.SUPER : Type.CANNON,
                        plan.heavy, HEAVY_START, departure);
            }
        }
    }

    private void spawnRow(int side, int lane, List<Vec3> route,
                          Type type, int count, double ahead, int departure) {
        for (int i = 0; i < count; i++) {
            var march = new LaneMarch(route, rowOffset(count, i));
            Unit minion = spawn(type, march.spawnPosition(ahead), side, lane, -1, null);
            minion.march = march;
            if (type == Type.CANNON || type == Type.SUPER) minion.gold = MinionLoot.HEAVY.gold(departure);
        }
    }

    private boolean exposed(Unit u) {
        if (!u.type.structure()) return true;
        if (u.type == Type.TOWER && u.lane >= 0) return u.tier == 0 || towers[u.side][u.lane][u.tier - 1] == null;
        if (u.type == Type.INHIBITOR) return towers[u.side][u.lane][room.map().laneTowerCount() - 1] == null;
        if (u.type == Type.NEXUS && (baseTowers[u.side][0] != null || baseTowers[u.side][1] != null)) return false;
        return breaches(u.side) > 0;
    }

    private int allegiance(LivingEntity entity) {
        if (entity instanceof ServerPlayer p) return room.side(p);
        ServerPlayer owner = ArenaSummons.owner(entity);
        return owner != null ? room.side(owner) : side(entity);
    }

    boolean allowDamage(LivingEntity target, DamageSource source) {
        Unit u = unit(target);
        if (u == null) return !building(target);
        if (!playing || !(source.getEntity() instanceof LivingEntity attacker)) return false;
        int team = allegiance(attacker);
        if (u.type.structure()) {
            // Native attacks, thorns and summoned bodies must not sidestep the hero damage gate.
            Unit lane = unit(attacker);
            return Siege.canDamage(team, u.side, exposed(u),
                    attacker instanceof ServerPlayer && ArenaServer.preparedStrike(target, source),
                    lane != null && source == lane.source && (lane.type.minion()
                            || herald != null && lane == herald.body && u == herald.tower));
        }
        return team >= 0 && team != u.side && !u.returning && exposed(u);
    }

    /** Called only for real health losses. A hero damaging a defender draws tower and minion aggro. */
    void hit(ServerPlayer attacker, LivingEntity target) {
        if (!playing || room.side(attacker) < 0) return;
        Unit victim = unit(target);
        if (victim != null && victim.assists != null && room.side(attacker) == 1 - victim.side)
            victim.assists.hit(attacker.getUUID(), room.age());
        if (victim != null && victim.camp != null) {
            if (victim.type == Type.DRAGON) victim.camp.contributors.put(attacker.getUUID(), room.age());
            alert(victim.camp, attacker);
        } else if (target instanceof ServerPlayer defender && room.side(defender) == 1 - room.side(attacker)) {
            for (Unit u : actors.values()) {
                if (u.side != room.side(defender) || !u.type.minion() && u.type != Type.TOWER) continue;
                boolean tower = u.type == Type.TOWER;
                if (!tower && (horizontal(u.mob.position(), defender.position()) > GUARD_RADIUS * GUARD_RADIUS
                        || towerOrder(u, false).covered)) continue;
                if (!inSight(u, attacker, tower ? reach(u, attacker) : GUARD_RADIUS)) continue;
                u.rejoinUntil = 0;
                if (u.target != attacker) endWindup(u);
                u.target = attacker;
                u.tauntUntil = room.age() + (tower ? 3 * SECOND : 32);
            }
        }
    }

    /** Retain the first tank while it is in contact. Damage over time cannot restart the windup. */
    private void alert(Camp camp, ServerPlayer attacker) {
        if (camp.pack.isEmpty() || camp.pack.stream().anyMatch(u -> u.returning)) return;
        LivingEntity previous = camp.pack.getFirst().target;
        if (previous == attacker || previous != null && contact(camp, previous)) return;
        int now = room.age();
        if (previous == null) camp.lastContact = now;
        for (Unit u : camp.pack) {
            if (previous == null) u.nextAttack = Math.max(u.nextAttack, now + 8 + 2 * u.tier);
            u.target = attacker;
        }
    }

    private boolean contact(Camp camp, LivingEntity target) {
        if (horizontal(camp.site.pos(), target.position()) > CAMP_LEASH * CAMP_LEASH) return false;
        for (Unit member : camp.pack)
            if (member.mob.isAlive() && inSight(member, target, CAMP_LEASH * 2 + 2)) return true;
        return false;
    }

    private void updateCamp(Camp camp, int now) {
        if (camp.leader == Type.SCUTTLE || camp.pack.isEmpty()) return;
        LivingEntity target = camp.pack.getFirst().target;
        if (target == null) return;
        if (contact(camp, target)) {
            camp.lastContact = now;
            return;
        }
        // Ignore brief breaks in line of sight. A pack cannot heal one small monster at a time
        // simply because the player is fighting from the far edge of the camp.
        if (now - camp.lastContact < SECOND) return;
        for (Unit member : camp.pack) {
            member.target = null;
            member.returning = true;
            member.returnStarted = now;
        }
    }

    /** Called at the actual native health change, including hits from lane units. */
    void breakPlates(LivingEntity target, ServerPlayer dealer) {
        Unit u = unit(target);
        if (!playing || u == null || u.plates == null) return;
        if (dealer != null && room.side(dealer) == 1 - u.side) u.plates.hit(dealer.getUUID(), room.age());
        if (target.getHealth() > 0) payPlates(u, target.getHealth());
    }

    private void payPlates(Unit tower, float health) {
        int broken = tower.plates.breakThrough(health, tower.mob.getMaxHealth());
        if (broken == 0) return;
        int price = TowerPlating.price(tower.lane, tower.tier, room.age());
        var recipients = room.players().stream().filter(p -> room.side(p) == 1 - tower.side
                && p.level() == room.level() && MatchParticipant.saved(p)
                && tower.plates.eligible(p.getUUID(), room.age(), p.isAlive() && !p.isSpectator()
                    && !MatchParticipant.waiting(p), horizontal(p.position(), tower.home)))
                .sorted(java.util.Comparator.comparingDouble((ServerPlayer p) -> horizontal(p.position(), tower.home))
                        .thenComparing(ServerPlayer::getUUID)).toList();
        // Positive receipt keys belong to minions. Each tower can issue several receipts per second.
        int receipt = --towerReceipt;
        for (int i = 0; i < recipients.size(); i++) {
            ServerPlayer player = recipients.get(i);
            int paid = room.reward(player, TowerPlating.share(price, broken, recipients.size(), i), 0);
            if (paid > 0 && !MatchBot.isBot(player) && ServerPlayNetworking.canSend(player, MinionBountyPacket.TYPE)
                    && room.vision().sees(player, tower.mob) && CombatVision.region(player, tower.home)) {
                ServerPlayNetworking.send(player, new MinionBountyPacket(room.id(), room.round(), receipt,
                        tower.home.add(0, StructureProfile.TOWER_BOUNTY, 0), paid, false));
            }
        }
    }

    boolean death(LivingEntity dead, DamageSource source) {
        Unit u = unit(dead);
        if (u == null) return false;
        if (!actors.remove(dead.getUUID(), u)) return true;
        if (playing && (u.type.minion() || u.camp != null)) {
            for (var player : room.players()) {
                if (!player.isAlive() || player.isSpectator() || player.level() != dead.level()
                        || MatchParticipant.waiting(player) || horizontal(player.position(), dead.position()) > 225) continue;
                var gear = SeasonGear.get(player);
                if (gear != null && gear.runes.has("overgrowth")) gear.effect(ResolveRunes.class).nearbyDeath(gear);
            }
        }
        if (playing && u.type == Type.TOWER) {
            room.objectiveBounty(1 - u.side);
            if (source.getEntity() instanceof ServerPlayer p && room.side(p) == 1 - u.side)
                u.plates.hit(p.getUUID(), room.age());
            payPlates(u, 0);
            towerFalls.add(new TowerFall(dead.getId(), u.side, u.home, room.age(),
                    room.vision().sees(1 - u.side, dead)));
        }
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer player ? player
                : source.getEntity() instanceof LivingEntity mob ? ArenaSummons.owner(mob) : null;
        if (killer == null && herald != null && source == herald.body.source)
            killer = room.players().stream().filter(p -> p.getUUID().equals(herald.summoner)).findFirst().orElse(null);
        if (killer != null && room.side(killer) < 0) killer = null;
        if (u.type == Type.HERALD && u.camp == null) {
            remove(u);
            return true;
        }
        if (playing && killer != null && u.type.minion()) {
            var credited = LaneQuest.sharedKill(room, killer, dead);
            if (credited != killer && u.assists != null) u.assists.remove(killer.getUUID());
            killer = credited;
        }
        if (playing && killer != null && (u.type.minion() || u.camp != null))
            SeasonGear.unitKill(killer, dead);
        if (u.type.minion()) {
            // The award checks the dying body's actual visibility before discard removes it.
            try {
                if (playing) shareWave(u, killer);
            } finally {
                remove(u);
            }
            return true;
        }
        remove(u);
        if (!playing) return true;
        if (u.camp != null) {
            if (u.type == Type.HERALD) u.camp.setLeader("baron");
            else if (u.camp.pack.isEmpty()) u.camp.due = room.age() + u.camp.timing.respawn() * SECOND;
            if (killer != null) neutralReward(u, killer);
        } else {
            destroy(u, killer);
        }
        return true;
    }

    static boolean inWaveRange(double horizontalSquared) { return horizontalSquared <= 15 * 15; }

    private void shareWave(Unit u, ServerPlayer killer) {
        var team = room.players().stream().filter(p -> room.side(p) == 1 - u.side
                && p.level() == room.level() && MatchParticipant.saved(p)).toList();
        var nearby = team.stream().filter(p -> p.isAlive() && !p.isSpectator() && !MatchParticipant.waiting(p)
                && inWaveRange(horizontal(p.position(), u.mob.position()))).toList();
        double xp = sharedXp(room.map(), u.type.xp, nearby.size());
        String lane = switch (u.lane) { case 0 -> "top"; case 2 -> "bot"; default -> "mid"; };
        int share = room.map().singleLane() && (u.type == Type.FRONT || u.type == Type.BACK) ? 4 : 0;
        Map<UUID, Integer> assists = u.assists == null ? Map.of()
                : u.assists.split(room.age(), u.gold, killer == null ? null : killer.getUUID(),
                        id -> team.stream().anyMatch(p -> p.getUUID().equals(id)));
        for (ServerPlayer player : team) {
            boolean lastHit = player == killer;
            if (nearby.contains(player))
                room.xp(player, xp * (lastHit ? MatchEconomy.laneFactor(player, lane) : 1));
            int gold = lastHit ? MatchEconomy.minionGold(player, lane, u.gold)
                    : assists.getOrDefault(player.getUUID(), nearby.contains(player) ? share : 0);
            if (gold <= 0) continue;
            int paid = room.farm(player, gold);
            // Passive bridge income is not a last hit or a cannon assist.
            if (paid > 0 && (player == killer || u.assists != null)
                    && !MatchBot.isBot(player) && ServerPlayNetworking.canSend(player, MinionBountyPacket.TYPE)
                    && room.vision().sees(player, u.mob) && CombatVision.region(player, u.mob.position())) {
                ServerPlayNetworking.send(player, new MinionBountyPacket(room.id(), room.round(), u.mob.getId(),
                        u.mob.position().add(0, u.mob.getBbHeight() + .34, 0), paid, player != killer));
            }
        }
    }

    private void neutralReward(Unit u, ServerPlayer killer) {
        int side = room.side(killer);
        long now = ArenaServer.now(killer);
        // Compute the losing side's bonus before either team or last-hit income changes the deficit.
        if (u.type.boss()) room.objectiveBounty(side);
        int extra = u.tier == 0 ? MatchEconomy.camp(killer) : 0;
        room.farm(killer, u.type.gold + extra);
        if (u.type.boss()) {
            epicReward(u, killer, side, now);
            if (extra > 0) room.xp(killer, extra);
            return;
        }
        boolean jungler = "jungle".equals(room.lane(killer)) && !MatchEconomy.pet(killer).isEmpty();
        // Every monster pays its own last hitter. Small escorts cannot complete a large-monster quest.
        room.xp(killer, MatchJungle.monsterXp(u.type.xp, u.camp.level, jungler) + extra);
        if (u.camp.pack.isEmpty() && jungler && killer.isAlive() && !MatchParticipant.waiting(killer)) {
            double missing = Math.max(0, killer.getMaxHealth() - killer.getHealth());
            ArenaServer.heal(killer, killer, Math.min(missing * .18, killer.getMaxHealth() * .08));
        }
        switch (u.type) {
            case RED, BLUE -> room.economy().grant(killer, u.camp.site.kind(), now + EngineClock.secondsToTicks(120));
            case SCUTTLE -> {
                u.camp.shrineSide = side;
                u.camp.shrineUntil = room.age() + 90 * SECOND;
            }
            default -> {}
        }
    }

    private void epicReward(Unit u, ServerPlayer killer, int side, long now) {
        var players = room.players();
        var allies = players.stream().filter(p -> room.side(p) == side).toList();
        double friendlyLevel = allies.stream().mapToInt(ArenaServer::level).average().orElse(0);
        double enemyLevel = players.stream().filter(p -> room.side(p) == 1 - side)
                .mapToInt(ArenaServer::level).average().orElse(0);
        double catchup = MatchJungle.catchup(friendlyLevel, enemyLevel);
        if (u.type == Type.BARON) {
            ancientUntil[side] = room.age() + 180 * SECOND;
            for (var ally : allies) {
                room.reward(ally, 300, 0);
                room.xp(ally, u.type.xp * catchup);
                if (ally.isAlive() && !MatchParticipant.waiting(ally))
                    room.economy().grant(ally, "ancient", now + EngineClock.secondsToTicks(180));
            }
            announce(sideName(side) + "击败了" + u.type.name + "，全队获得远古龙威，兵线强化 3 分钟");
            return;
        }
        boolean herald = u.type == Type.HERALD;
        var local = allies.stream().filter(p -> p.level() == room.level()
                && MatchJungle.epicContributor(herald, horizontal(p.position(), u.mob.position()),
                        p.isAlive() && !p.isSpectator() && !MatchParticipant.waiting(p), p == killer,
                        room.age(), u.camp.contributors.get(p.getUUID()))).toList();
        if (herald) {
            room.shareXp(local, u.type.xp);
            announce(sideName(side) + "击败了峡谷先锋，将召唤先锋冲击敌塔");
            heraldCharge(killer);
            return;
        }
        room.shareXp(local, MatchJungle.dragonPool(u.camp.level, room.age() / SECOND, catchup));
        int previous = drakes[side];
        drakes[side] = MatchJungle.nextDrakes(previous, drakes[1 - side]);
        if (drakes[side] > previous) {
            String blessing = drakes[side] == 4 ? "dragonSoul" : "dragon" + drakes[side];
            for (var ally : allies) room.economy().grant(ally, blessing, Long.MAX_VALUE);
        }
        String result = drakes[side] == 4 && previous < 4 ? "，全队获得风翼龙魂"
                : "，风翼祝福 " + drakes[side] + " 层";
        announce(sideName(side) + "击败了" + u.type.name + result);
    }

    /** Deploy from the allied approach to the closest exposed lane tower. The enemy can kill the charge. */
    private void heraldCharge(ServerPlayer killer) {
        int side = room.side(killer);
        if (!playing || side < 0 || herald != null) return;
        var tower = liveTowers.stream().filter(u -> u.mob.isAlive() && u.side == 1 - side && u.lane >= 0 && exposed(u))
                .min(java.util.Comparator.comparingDouble(u -> horizontal(u.home, killer.position()))).orElse(null);
        if (tower == null) return;
        Vec3 spot = heraldStart(room.map(), side, tower.lane, tower.home);
        if (spot == null) return;
        Unit body = spawn(Type.HERALD, spot, side, tower.lane, -1, null);
        body.target = tower.mob;
        face(body.mob, tower.home.subtract(spot));
        herald = new Charge(body, tower, killer.getUUID(), room.age() + 2 * SECOND);
        announce(sideName(side) + "在" + laneName(tower.lane) + "召唤峡谷先锋，准备冲击防御塔");
    }

    static Vec3 heraldStart(MatchMap map, int side, int lane, Vec3 tower) {
        List<Vec3> route = map.lane(side, lane);
        int index = 0;
        for (int i = 1; i < route.size(); i++)
            if (horizontal(tower, route.get(i)) < horizontal(tower, route.get(index))) index = i;
        for (int i = index - 1; i >= 0; i--) {
            Vec3 delta = route.get(i).subtract(tower).multiply(1, 0, 1);
            if (delta.lengthSqr() < 36) continue;
            Vec3 dir = delta.normalize();
            Vec3 open = null;
            for (int step = 1; step <= 24 && step * .5 <= delta.length(); step++) {
                Vec3 spot = tower.add(dir.scale(step * .5));
                if (!map.inside(spot) || map.wall(spot)) break;
                if (step >= 10) open = spot;
            }
            if (open != null) return open;
        }
        return null;
    }

    // A scaled phantom's footprint may reach the plinth before its centre comes within three blocks.
    static double heraldContact(double radius) { return Math.max(3, TowerCollision.RADIUS + radius + .10); }

    private void runCharge(Charge charge, int now) {
        Unit body = charge.body, tower = charge.tower;
        if (now < charge.release) return;
        if (tower.mob.isAlive() && !tower.mob.isRemoved() && exposed(tower) && now < charge.release + 5 * SECOND) {
            double contact = heraldContact(body.mob.getBbWidth() * .5);
            if (horizontal(body.mob.position(), tower.home) > contact * contact) {
                move(body, tower.home, contact - .05, 10);
                return;
            }
            tower.plates.hit(charge.summoner, now);
            tracer(body, tower.mob);
            strike(body, tower.mob, tower.mob.getMaxHealth() * .40f);
        }
        if (actors.remove(body.mob.getUUID(), body)) remove(body);
    }

    private void destroy(Unit u, ServerPlayer killer) {
        int winningSide = 1 - u.side;
        if (u.type == Type.NEXUS) {
            playing = false;
            room.finish(winningSide);
            return;
        }
        if (u.type == Type.INHIBITOR) {
            inhibitors[u.side][u.lane] = null;
            rebuild[u.side][u.lane] = room.age() + INHIBITOR_REBUILD;
        } else if (u.lane < 0) {
            baseTowers[u.side][u.tier] = null;
        } else {
            towers[u.side][u.lane][u.tier] = null;
        }
        if (killer != null && room.side(killer) != winningSide) killer = null;
        Map<UUID, Integer> receipts = new java.util.HashMap<>();
        boolean tower = u.type == Type.TOWER;
        if (!tower && killer != null) receipts.put(killer.getUUID(), room.reward(killer, u.type.gold, u.type.xp));
        var team = room.players().stream().filter(p -> room.side(p) == winningSide)
                .sorted(java.util.Comparator.comparing(ServerPlayer::getUUID)).toList();
        boolean first = tower && !firstTowerPaid;
        if (first) {
            firstTowerPaid = true;
            announce(sideName(winningSide) + "摧毁首座防御塔，全队额外平分 " + TowerPlating.FIRST_TOWER + " 金币");
        }
        for (int i = 0; i < team.size(); i++) {
            ServerPlayer player = team.get(i);
            int extra = first ? TowerPlating.share(TowerPlating.FIRST_TOWER, 1, team.size(), i) : 0;
            receipts.merge(player.getUUID(), room.reward(player, TowerPlating.TEAM_GOLD + extra, 0), Integer::sum);
        }
        room.structureFell(winningSide, u.type == Type.TOWER, u.lane, u.tier, killer, receipts);
    }

    private void announce(String message) {
        for (ServerPlayer p : room.players()) p.sendSystemMessage(Component.literal(message).withStyle(ChatFormatting.GOLD));
    }

    private static String laneName(int lane) {
        return switch (lane) { case 0 -> "上路"; case 1 -> "中路"; default -> "下路"; };
    }

    private static String sideName(int side) { return side == 0 ? "蓝方" : "红方"; }

    void tick() {
        if (!playing) return;
        if (room.level().getDifficulty() == Difficulty.PEACEFUL) {
            playing = false;
            announce("世界已切换到和平难度，比赛中止");
            room.finish(-1);
            return;
        }
        int now = room.age();
        for (int side = 0; side < 2; side++) {
            for (int lane : room.map().activeLanes()) {
                if (inhibitors[side][lane] == null && now >= rebuild[side][lane]) {
                    inhibitors[side][lane] = spawn(Type.INHIBITOR, room.map().inhibitor(side, lane), side, lane, 0, null);
                    announce(sideName(side) + laneName(lane) + "的兵营水晶已重建");
                }
            }
        }
        if (!towerFalls.isEmpty()) towerFalls.removeIf(event -> now - event.start >= 48);
        if (now % (60 * SECOND) == 0)
            for (var tower : liveTowers) tower.siegeResistance = TowerPlating.resistanceMultiplier(tower.lane, tower.tier, now);
        if (now >= nextWave) spawnWave();
        for (Camp camp : camps) {
            if (camp.leader == Type.HERALD && now >= CampTiming.of("baron").firstSpawn() * SECOND) {
                // Despawning an undefeated Herald never awards a kill or queues a siege.
                for (var herald : List.copyOf(camp.pack)) {
                    actors.remove(herald.mob.getUUID(), herald);
                    remove(herald);
                }
                camp.setLeader("baron");
            }
            if (camp.pack.isEmpty() && now >= camp.due) spawnPack(camp);
            if (camp.shrineSide >= 0 && now < camp.shrineUntil && now % SECOND == 0) {
                for (var player : room.players()) {
                    if (room.side(player) != camp.shrineSide || player.isSpectator() || !player.isAlive()
                            || MatchParticipant.waiting(player) || player.level() != room.level()
                            || horizontal(player.position(), camp.site.pos()) > 6 * 6) continue;
                    room.economy().grant(player, "scuttle", ArenaServer.now(player) + EngineClock.legacyTicksToEngine(30));
                }
            }
            updateCamp(camp, now);
        }
        volleys.clear();
        for (ServerPlayer viewer : room.humans())
            if (viewer.level() == room.level() && ServerPlayNetworking.canSend(viewer, Volley.TYPE))
                volleys.put(viewer, new ArrayList<>());

        // Damage callbacks may remove units or close the entire room. Consume before applying.
        for (int i = neutralAttacks.size() - 1; i >= 0 && playing; i--) {
            NeutralAttack attack = neutralAttacks.get(i);
            if (!validShot(attack.shooter, attack.target)) neutralAttacks.remove(i);
            else if (now >= attack.impact) {
                neutralAttacks.remove(i);
                strike(attack.shooter, attack.target, attack.damage);
            }
        }
        for (int i = shots.size() - 1; i >= 0 && playing; i--) {
            Shot shot = shots.get(i);
            if (!validShot(shot.shooter, shot.target) || allegiance(shot.target) != 1 - shot.shooter.side) {
                shots.remove(i);
                continue;
            }
            Flight step = shot.missile.advance(shot.target.getBoundingBox().getCenter());
            if (step == null) { shots.remove(i); continue; }
            showFlight(shot, step);
            if (!step.hit()) continue;
            shots.remove(i);
            float damage = shot.shooter.heat != null && shot.target instanceof ServerPlayer
                    ? shot.shooter.heat.contact(now) : shot.damage;
            strike(shot.shooter, shot.target, damage);
        }
        if (!playing) return;
        for (Unit u : List.copyOf(actors.values())) {
            if (!playing) break;
            if (u.mob.isRemoved() || !u.mob.isAlive()) {
                if (actors.remove(u.mob.getUUID(), u)) replaceLost(u);
                continue;
            }
            u.mob.clearFire();
            u.mob.setDeltaMovement(Vec3.ZERO);
            if (u.forced != null && u.forced.tick()) {
                endWindup(u);
                u.target = null;
                u.chaseOrigin = null;
                u.tauntUntil = 0;
                u.nextScan = now + 6;
                u.rejoinUntil = now + SECOND;
                continue;
            }
            if (u.type.structure()) {
                if (u.mob.distanceToSqr(u.home) > .001) u.mob.setPos(u.home);
                if (now % 10 == Math.floorMod(u.mob.getId(), 10)) updateProtection(u);
                if (u.type != Type.TOWER) continue;
            }
            if (herald != null && u == herald.body) runCharge(herald, now);
            else if (u.camp != null) runNeutral(u, now);
            else runLane(u, now);
        }
        if (playing) volleys.forEach((viewer, flights) -> {
            if (!flights.isEmpty()) ServerPlayNetworking.send(viewer, new Volley(room.id(), room.round(), flights));
        });
        volleys.clear();
    }

    private boolean validShot(Unit shooter, LivingEntity target) {
        return !target.isRemoved() && target.isAlive() && target.level() == room.level()
                && shooter.mob.isAlive() && !shooter.mob.isRemoved()
                && !target.isSpectator() && !(target instanceof ServerPlayer p && MatchParticipant.waiting(p));
    }

    // Authorize each segment before contact can remove its target, including individual smoke masks.
    private void showFlight(Shot shot, Flight step) {
        for (var entry : volleys.entrySet()) {
            var viewer = entry.getKey();
            if (entry.getValue().size() >= Volley.LIMIT) continue;
            // A tower may disappear behind the viewer's fog while its missile is still in sight.
            // Only send the visible segment, never the hidden origin or a concealed target.
            if (shot.shooter.type != Type.TOWER && !room.vision().sees(viewer, shot.shooter.mob)) continue;
            if (room.vision().sees(viewer, shot.target) && CombatVision.region(viewer, step.from())
                    && CombatVision.region(viewer, step.to())) entry.getValue().add(step);
        }
    }

    private void updateProtection(Unit structure) {
        boolean escorted = false;
        for (Unit other : actors.values()) {
            if (other.side == 1 - structure.side && other.type.minion() && other.mob.isAlive()
                    && horizontal(other.mob.position(), structure.home) <= 15 * 15) {
                escorted = true;
                break;
            }
        }
        if (escorted) structure.lastWaveNearby = room.age();
        else if (room.age() - (long) structure.lastWaveNearby > 3 * SECOND) structure.lastWaveNearby = Integer.MIN_VALUE;
        boolean locked = !exposed(structure);
        String label = structure.type == Type.TOWER && structure.lane < 0 ? "核心守卫塔" : structure.type.name;
        Component title = Component.literal(locked ? "◆ " + label + " · 封印" : label)
                .withStyle(structure.side == 0 ? ChatFormatting.AQUA : ChatFormatting.RED);
        title = MatchUnitArt.anchorTitle(title);
        if (!title.equals(structure.mob.getCustomName())) structure.mob.setCustomName(title);
    }

    private void replaceLost(Unit u) {
        // An unloaded escort or externally discarded anchor never grants a bounty or opens a siege gate.
        float health = u.mob.getHealth();
        remove(u);
        if (u.type.structure()) {
            Unit replacement = spawn(u.type, u.home, u.side, u.lane, u.tier, null);
            replacement.plates = u.plates;
            replacement.mob.setHealth(Math.max(health, 1));
            if (u.type == Type.INHIBITOR) inhibitors[u.side][u.lane] = replacement;
            else if (u.type == Type.TOWER && u.lane >= 0) towers[u.side][u.lane][u.tier] = replacement;
            else if (u.type == Type.TOWER) baseTowers[u.side][u.tier] = replacement;
        } else if (u.camp != null && u.camp.pack.isEmpty()) {
            u.camp.due = room.age() + SECOND;
        }
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /** Shared by target acquisition, server contact and this particular viewer's attack ring. */
    private static double reach(Unit u, LivingEntity target) {
        if (u.coverage != null) return u.coverage.against(ArenaRadii.hit(target));
        return u.type.range <= 0 ? 0 : u.type.range + ArenaRadii.hit(u.mob) + ArenaRadii.hit(target);
    }

    private boolean inSight(Unit u, LivingEntity target, double range) {
        return target != null && target.isAlive() && !target.isRemoved() && !target.isSpectator()
                && (!(target instanceof ServerPlayer player) || room.side(player) >= 0 && !MatchParticipant.waiting(player))
                && target.level() == room.level() && horizontal(u.mob.position(), target.position()) <= range * range
                && (u.side < 0 ? !ArenaStealth.hiddenFrom(u.mob, target) : room.vision().sees(u.side, target))
                && u.mob.hasLineOfSight(target);
    }

    /** A sealed or occluded tower still suppresses hero pursuit, but cannot be attacked through a wall. */
    static final class TowerOrder<T> {
        boolean covered;
        T target;
        private double best = Double.POSITIVE_INFINITY;

        void reset() {
            covered = false;
            target = null;
            best = Double.POSITIVE_INFINITY;
        }

        boolean covers(int side, int defender, boolean alive, double distanceSquared, double reach) {
            if (!alive || defender != 1 - side || distanceSquared > reach * reach) return false;
            covered = true;
            return true;
        }

        void consider(T tower, double distanceSquared, boolean current, boolean exposed, boolean visible) {
            if (!exposed || !visible) return;
            // Stay on the first selected twin guard while it is legal, even when the other is closer.
            double score = current ? -1 : distanceSquared;
            if (score < best) {
                best = score;
                target = tower;
            }
        }
    }

    private TowerOrder<LivingEntity> towerOrder(Unit minion, boolean select) {
        var order = minion.siege;
        order.reset();
        double radius = ArenaRadii.hit(minion.mob);
        for (int i = 0; i < liveTowers.size(); i++) {
            Unit tower = liveTowers.get(i);
            double range = tower.coverage.against(radius);
            double d = horizontal(minion.mob.position(), tower.home);
            if (!order.covers(minion.side, tower.side, tower.mob.isAlive() && !tower.mob.isRemoved(), d, range)) continue;
            if (!select) break;
            order.consider(tower.mob, d, minion.target == tower.mob, exposed(tower), inSight(minion, tower.mob, range));
        }
        return order;
    }

    private void runLane(Unit u, int now) {
        boolean tower = u.type == Type.TOWER;
        boolean covered = false;
        if (!tower) {
            u.march.observe(u.mob.position());
            var order = towerOrder(u, true);
            covered = order.covered;
            // Resolve before the windup release check; missiles already in flight are independent.
            if (order.target != null) {
                if (u.target != order.target) endWindup(u);
                u.target = order.target;
                u.tauntUntil = 0;
                u.chaseOrigin = null;
                if (u.windup == null || !tickWindup(u, now)) engage(u, now);
                return;
            }
            // The inhibitor may have just respawned, resealing an already targeted guard.
            if (covered && tower(u.target)) {
                endWindup(u);
                u.target = null;
                u.nextScan = now;
            }
        }
        // Revalidate player orders every room tick, not merely at the next broad-phase scan.
        // Team sight accounts for brush, allied wards, camouflage and true invisibility.
        if (u.target instanceof ServerPlayer || u.target != null && ArenaSummons.owner(u.target) != null) {
            double contact = reach(u, u.target);
            boolean lost = !inSight(u, u.target, tower ? contact : Math.max(GUARD_RADIUS, contact));
            if (covered || lost || !tower && !u.march.canPursue(u.mob.position(), u.target.position(), contact)
                    || !tower && u.chaseOrigin != null
                    && horizontal(u.chaseOrigin, u.mob.position()) > GUARD_RADIUS * GUARD_RADIUS) {
                endWindup(u);
                u.target = null;
                u.tauntUntil = 0;
                u.nextScan = tower ? now : now + 6;
                if (!tower) u.rejoinUntil = now + SECOND;
            }
        }
        // Never allow a periodic scan to substitute a different victim during a committed swing.
        if (u.windup != null && tickWindup(u, now)) return;
        double acquisition = tower ? u.coverage.acquisition() : 10.5;
        if (now >= u.nextScan || u.target != null && !u.target.isAlive()) {
            u.nextScan = now + 5 + Math.floorMod(u.mob.getId(), 3);
            boolean keep = u.target != null && inSight(u, u.target, tower ? reach(u, u.target) : GUARD_RADIUS)
                    && allegiance(u.target) == 1 - u.side;
            if (!keep || !tower && now >= u.tauntUntil) {
                LivingEntity next = findTarget(u, acquisition, covered);
                u.target = next;
            }
        }
        if (u.target != null && (!u.target.isAlive() || u.target.isRemoved() || u.target.level() != room.level()))
            u.target = null;
        if (!tower) {
            if (u.target instanceof ServerPlayer || u.target != null && ArenaSummons.owner(u.target) != null) {
                if (u.chaseOrigin == null) u.chaseOrigin = u.mob.position();
            } else u.chaseOrigin = null;
        }
        if (u.target == null) {
            if (!tower) advance(u);
            return;
        }
        engage(u, now);
    }

    private LivingEntity findTarget(Unit u, double radius, boolean covered) {
        double bestScore = Double.POSITIVE_INFINITY;
        LivingEntity best = null;
        for (LivingEntity candidate : room.level().getEntitiesOfClass(LivingEntity.class, u.mob.getBoundingBox().inflate(radius))) {
            if (candidate == u.mob || allegiance(candidate) != 1 - u.side || MatchVision.isWard(candidate)) continue;
            Unit other = unit(candidate);
            boolean structure = other != null && other.type.structure();
            if (structure && (u.type == Type.TOWER || !exposed(other))) continue;
            // Unprovoked minions stay on the lane. Only nearby champions draw them off an empty wave.
            double d = horizontal(candidate.position(), u.mob.position());
            boolean champion = candidate instanceof ServerPlayer;
            if (u.type.minion() && !structure) {
                if ((covered || room.age() < u.rejoinUntil) && (champion || ArenaSummons.owner(candidate) != null)) continue;
                if (!u.march.canPursue(u.mob.position(), candidate.position(), reach(u, candidate))) continue;
            }
            double limit = u.type == Type.TOWER ? reach(u, candidate)
                    : champion ? Math.max(5.5, reach(u, candidate)) : radius;
            double score = d + (champion ? 400 : structure ? 500 : 0);
            if (score < bestScore && inSight(u, candidate, limit)) {
                bestScore = score;
                best = candidate;
            }
        }
        return best;
    }

    private void advance(Unit u) {
        move(u, u.march.goal(u.mob.position()), .2, MINION_SPEED);
    }

    private void runNeutral(Unit u, int now) {
        if (u.type == Type.SCUTTLE) {
            Vec3 axis = u.camp.patrol;
            double along = 5.1 * Math.sin(now / 65.0);
            if (inSight(u, u.target, 5)) {
                along = u.mob.position().subtract(u.target.position()).dot(axis) > 0 ? 6 : -6;
            } else u.target = null;
            move(u, u.home.add(axis.scale(along)), .12, 3.6);
            return;
        }
        if (u.returning) {
            move(u, u.home, .15, 5.0);
            if (now % 4 == 0) u.mob.heal(u.mob.getMaxHealth() * .09f);
            if (horizontal(u.mob.position(), u.home) < .35 * .35 || now - u.returnStarted >= 4 * SECOND) {
                u.mob.setPos(u.home);
                u.mob.setHealth(u.mob.getMaxHealth());
                u.returning = false;
            }
        } else if (u.target != null && u.camp.lastContact == now && !ArenaStealth.hiddenFrom(u.mob, u.target)) {
            engage(u, now);
        }
    }

    static int escortBonus(int ownerSide, int unitSide, double distanceSquared) {
        return ownerSide >= 0 && ownerSide == unitSide && distanceSquared <= 10 * 10 ? 30 : 0;
    }

    /** Resolve at impact. Multiple carriers never stack, and swapping lanes, dying or selling
     * the item takes effect before the next hit, even for a missile already in flight. */
    static int hullResistance(LivingEntity target) {
        var owner = MOBILE_ROOMS.get(target);
        if (owner == null || !owner.playing) return 0;
        var unit = owner.unit(target);
        if (unit == null || unit.type != Type.CANNON && unit.type != Type.SUPER) return 0;
        for (var carrier : owner.room.players()) {
            if (!carrier.isAlive() || carrier.isSpectator() || MatchParticipant.waiting(carrier)
                    || carrier.level() != target.level()) continue;
            int bonus = escortBonus(owner.room.side(carrier), unit.side, horizontal(carrier.position(), target.position()));
            if (bonus > 0 && SeasonGear.has(carrier, "hullbreaker")) return bonus;
        }
        return 0;
    }

    /** Structures use TowerCollision/voxel plinths; leashing monsters & displaced minions ignore unit blocks. */
    static boolean phasedMatchUnit(LivingEntity entity) {
        if (entity.getTags().contains(BUILDING)) return true;
        var units = MOBILE_ROOMS.get(entity);
        if (units == null) return false;
        Unit u = units.unit(entity);
        return u != null && (u.type.structure() || u.returning || (u.forced != null && u.forced.displacing()));
    }

    static List<Vec3> towerCenters(LivingEntity actor) {
        if (actor instanceof ServerPlayer player) {
            if (player.isSpectator() || !player.isAlive()) return List.of();
            var match = MatchRooms.room(player);
            if (match == null || !match.active() || match.level() != player.level()) return List.of();
            return match.units().towerPath.centers();
        }
        var units = MOBILE_ROOMS.get(actor);
        return units == null ? List.of() : units.towerPath.centers();
    }

    static boolean towerClear(LivingEntity actor, Vec3 point) {
        return TowerCollision.clear(towerCenters(actor), point, actor.getBbWidth() * .5);
    }

    static Vec3 clipTowers(LivingEntity actor, Vec3 from, Vec3 to) {
        return TowerCollision.clip(towerCenters(actor), from, to, actor.getBbWidth() * .5);
    }

    Vec3 clipTowerMotion(LivingEntity body, Vec3 from, Vec3 desired) {
        return towerPath.clip(from, desired, body.getBbWidth() * .5);
    }

    /** The objective tag also identifies camps and buildings. Only real lane units have this controller. */
    static MinionMotion laneMotion(ServerPlayer source, LivingEntity target) {
        if (!objective(target) || !target.isAlive() || target.isRemoved()) return null;
        MatchRoom match = MatchRooms.room(source);
        if (match == null || !match.active() || match.level() != target.level()) return null;
        MatchUnits units = match.units();
        Unit u = units.unit(target);
        if (u == null || !u.type.minion()) return null;
        if (u.forced == null) u.forced = new MinionMotion(new LaneBody(units, u), u.home.y);
        return u.forced;
    }

    private record LaneBody(MatchUnits units, Unit unit) implements MinionMotion.Body {
        @Override public Vec3 position() { return unit.mob.position(); }

        @Override public void moveTo(Vec3 desired) {
            Mob body = unit.mob;
            Vec3 from = body.position();
            Vec3 delta = units.clipTowerMotion(body, from, desired).subtract(from);
            if (delta.horizontalDistanceSqr() > 0) {
                var level = body.level();
                // A gravity-free minion must still have room to land under its arc.
                var landing = body.getBoundingBox().move(delta.x, unit.home.y - from.y, delta.z);
                if (!level.hasChunkAt(net.minecraft.core.BlockPos.containing(from.add(delta)))
                        || !level.getWorldBorder().isWithinBounds(landing)
                        || level.getBlockCollisions(body, landing).iterator().hasNext())
                    delta = new Vec3(0, delta.y, 0);
            }
            body.move(MoverType.SELF, delta);
            body.setDeltaMovement(Vec3.ZERO);
            // Gravity is disabled, so the native physics tick may never report the landing.
            body.setOnGround(Math.abs(body.getY() - unit.home.y) < 1e-5);
            body.fallDistance = 0;
        }
    }

    private void move(Unit u, Vec3 goal, double stop, double speed) {
        if (!ArenaStatuses.canMove(u.mob)) return;
        double step = speed * Math.clamp(ArenaStatuses.multiplier(u.mob, "move_speed"), .1, 2.5) / SECOND;
        Vec3 motion;
        if (u.type.minion()) {
            Vec3 from = u.mob.position();
            double radius = u.mob.getBbWidth() * .5;
            Unit inhibitor = inhibitors[u.side][u.lane];
            Vec3 crystal = inhibitor != null && inhibitor.mob.isAlive() ? inhibitor.home : null;
            motion = towerPath.step(from, goal, stop, step, radius, u.march.lateral,
                    u.target == null ? u.march.heading() : null, crystal);
            // An enemy across the base may be slightly ahead while the only short detour
            // would send us backwards. Treat that as a lost chase, just like a lost sight line.
            if (u.target != null && !u.march.forwardStep(motion) && !building(u.target)) {
                u.target = null;
                u.chaseOrigin = null;
                u.tauntUntil = 0;
                u.nextScan = room.age() + 6;
                u.rejoinUntil = room.age() + SECOND;
                motion = towerPath.step(from, u.march.goal(from), .2, step, radius, u.march.lateral, u.march.heading(), crystal);
            }
            if (motion == Vec3.ZERO) return;
        } else {
            Vec3 delta = goal.subtract(u.mob.position()).multiply(1, 0, 1);
            double distance = delta.horizontalDistance();
            if (distance <= stop) return;
            motion = delta.scale(Math.min(step, distance - stop) / distance);
        }
        face(u.mob, motion);
        u.mob.move(MoverType.SELF, motion);
        // Units are rooted to this flat arena, including after champion displacements.
        if (Math.abs(u.mob.getY() - u.home.y) > .02 && !ArenaStatuses.has(u.mob, "airborne"))
            u.mob.setPos(u.mob.getX(), u.home.y, u.mob.getZ());
    }

    private static void face(Mob mob, Vec3 direction) {
        float yaw = (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.yBodyRot = yaw;
    }

    // Guard both attack start and windup release. Shots already in flight remain independent.
    private static boolean attackBlocked(Unit u) {
        return !ArenaStatuses.canAttack(u.mob) || (u.type == Type.TOWER && TerrorStormRework.empDisabled(u.mob));
    }

    private void engage(Unit u, int now) {
        LivingEntity target = u.target;
        double reach = reach(u, target);
        if (horizontal(u.mob.position(), target.position()) > reach * reach) {
            if (u.type.minion() && !building(target)
                    && !u.march.canPursue(u.mob.position(), target.position(), reach)) {
                u.target = null;
                u.nextScan = now + 1;
                advance(u);
            } else if (u.type != Type.TOWER) move(u, target.position(), reach * .9, u.camp == null ? MINION_SPEED : 3.35);
            return;
        }
        if (now < u.nextAttack || !inSight(u, target, reach) || attackBlocked(u)) return;
        if (u.type.minion() && target instanceof ServerPlayer player && ServerMotion.active(player)) return;
        face(u.mob, target.position().subtract(u.mob.position()));
        double speed = Math.clamp(ArenaStatuses.multiplier(u.mob, "attack_speed"), .25, 2);
        u.nextAttack = now + (int)Math.ceil(u.type.period / speed);
        if (u.type.minion()) {
            u.windup = new Windup(u, now);
            u.lastAttack = 0;
            u.mob.setAggressive(true);
            if (u.type.archer()) {
                if (u.mob instanceof CrossbowAttackMob crossbow) crossbow.setChargingCrossbow(true);
                u.mob.startUsingItem(InteractionHand.MAIN_HAND);
            } else u.mob.swing(InteractionHand.MAIN_HAND);
            return;
        }
        u.mob.swing(InteractionHand.MAIN_HAND);
        release(u, target, now);
    }

    /** Cancellation consumes the started attack cycle. Only this order's original target can be hit. */
    private boolean tickWindup(Unit u, int now) {
        Windup windup = u.windup;
        LivingEntity target = windup.target;
        if (u.target != target || allegiance(target) != 1 - u.side || attackBlocked(u)
                || u.mob.position().distanceToSqr(windup.origin) > .25
                || target instanceof ServerPlayer player && ServerMotion.active(player)
                || target.position().distanceToSqr(windup.lastPosition) > 1.25 * 1.25
                || !inSight(u, target, reach(u, target))) {
            endWindup(u);
            return false;
        }
        windup.lastPosition = target.position();
        face(u.mob, target.position().subtract(u.mob.position()));
        if (now < windup.release) return true;
        endWindup(u);
        if (u.type.archer()) u.mob.swing(InteractionHand.MAIN_HAND);
        release(u, target, now);
        return true;
    }

    private static void endWindup(Unit u) {
        if (u.windup == null) return;
        u.windup = null;
        u.mob.setAggressive(false);
        if (u.mob instanceof CrossbowAttackMob crossbow) crossbow.setChargingCrossbow(false);
        // Stop the native drawing pose without spawning a second, vanilla projectile.
        if (u.type.archer() && u.mob.isUsingItem()) u.mob.stopUsingItem();
    }

    private void release(Unit u, LivingEntity target, int now) {
        if (!u.type.structure()) {
            u.lastAttack = now;
            WardenEcho.released(u.mob, ArenaServer.now(u.mob));
        }
        double power = u.damage;
        Unit victim = unit(target);
        if (u.type.minion() && victim != null) {
            if (victim.type.minion()) {
                // Keep waves moving without granting the same current-health damage against champions.
                power += target.getHealth() * switch (u.type) {
                    case FRONT -> .02;
                    case BACK -> .035;
                    default -> .05;
                };
            } else if (victim.type == Type.TOWER) power *= u.type == Type.CANNON ? .84 : .60;
        }
        if (u.camp != null && !u.type.boss() && target instanceof ServerPlayer player
                && "jungle".equals(room.lane(player))) power *= .5;
        if (u.type.minion() && now < ancientUntil[u.side]) power *= 1.45;
        if (u.type == Type.TOWER && victim != null && victim.type.minion()) {
            // A tower must leave a last-hit window even for the first wave's low-health casters.
            power = target.getMaxHealth() * switch (victim.type) {
                case FRONT -> .45;
                case BACK -> .70;
                case CANNON -> .14;
                default -> .10;
            };
        } else if (u.type == Type.TOWER && target instanceof Mob) power *= 1.15;
        if (u.type.boss()) {
            for (var other : room.players()) {
                if (playing && other != target && inSight(u, other, 6) && other.distanceToSqr(target) <= 16)
                    other.hurtServer(room.level(), u.splash, (float)(power * .42));
            }
        }
        if (u.type == Type.TOWER || u.type.archer()) {
            MatchMissile.Kind kind = switch (u.type) {
                case TOWER -> MatchMissile.Kind.TOWER;
                case CANNON -> MatchMissile.Kind.CANNON;
                default -> MatchMissile.Kind.ARCHER;
            };
            Vec3 origin = u.type == Type.TOWER ? u.home.add(0, StructureProfile.TOWER_LENS, 0)
                    : u.mob.position().add(0, u.mob.getBbHeight() * .66, 0);
            Shot shot = new Shot(u, target, new MatchMissile(++missileId, u.side, kind, origin), (float)power);
            shots.add(shot);
            showFlight(shot, shot.missile.launch());
        } else if (u.type.range > 4) {
            int travel = Math.clamp((int)Math.ceil(u.mob.distanceTo(target) / 2.25), 1, 8);
            neutralAttacks.add(new NeutralAttack(u, target, now + travel, (float)power));
            tracer(u, target);
        } else strike(u, target, (float)power);
    }

    private void strike(Unit u, LivingEntity target, float damage) {
        if (target.isRemoved() || !target.isAlive() || !playing) return;
        if (u.type.minion() && tower(target)) damage *= (float)ANCHORS.get(target.getUUID()).siegeResistance;
        target.hurtServer(room.level(), u.source, damage);
    }

    private void tracer(Unit u, LivingEntity target) {
        Vec3 origin = u.mob.position().add(0, u.mob.getBbHeight() * .7, 0);
        Vec3 end = target.getBoundingBox().getCenter();
        Vec3 delta = end.subtract(origin);
        var dust = new DustParticleOptions(u.side == 0 ? 0x67d9ff : u.side == 1 ? 0xff7451 : 0xedb4ff,
                u.type.boss() ? 1.05f : .60f);
        for (var viewer : room.players()) {
            if (viewer.level() != room.level() || viewer.distanceToSqr(origin) > 48 * 48) continue;
            int team = room.side(viewer);
            if (team < 0 || !room.vision().sees(team, u.mob) || !room.vision().sees(team, target)) continue;
            int count = u.type.boss() ? 8 : 3;
            for (int i = 1; i <= count; i++) {
                Vec3 p = origin.add(delta.scale(i / (double)count));
                room.level().sendParticles(viewer, dust, false, false, p.x, p.y, p.z, 1, .02, .02, .02, 0);
            }
            room.level().sendParticles(viewer, ParticleTypes.CRIT, false, false, end.x, end.y, end.z, 3, .09, .08, .09, .04);
        }
    }

    void vision(BiConsumer<Vec3, Integer> add, BiConsumer<Vec3, MatchTowerReach> watch, int side) {
        for (Unit u : actors.values()) {
            if (u.side != side || !u.mob.isAlive() || u.mob.isRemoved()) continue;
            if (u.coverage != null) watch.accept(u.home, u.coverage);
            else add.accept(u.mob.position(), u.type.minion() ? 12 : 17);
        }
        for (Camp camp : camps) {
            if (camp.shrineSide == side && room.age() < camp.shrineUntil) add.accept(camp.site.pos(), 17);
        }
    }

    boolean detector(Vec3 point, int side) {
        for (Unit u : actors.values()) {
            if (u.side == side && u.type == Type.TOWER && u.mob.isAlive() && horizontal(point, u.home) <= 9 * 9)
                return true;
        }
        return false;
    }

    void write(ServerPlayer viewer, JsonObject root, TeleportMarkers teleports) {
        int viewerSide = room.side(viewer);
        if (!playing || viewerSide < 0) return;
        JsonObject state = new JsonObject();
        var points = new JsonArray();
        var landmarks = new JsonArray();
        state.addProperty("wave", wave);
        state.addProperty("nextWave", countDown(nextWave));
        state.addProperty("blueDrakes", drakes[0]);
        state.addProperty("redDrakes", drakes[1]);
        for (Camp camp : camps) {
            if (camp.leader == Type.HERALD) {
                state.addProperty("herald", camp.pack.isEmpty() ? countDown(camp.due) : 0);
                state.addProperty("baron", countDown(CampTiming.of("baron").firstSpawn() * SECOND));
            } else if (camp.leader.boss()) state.addProperty(camp.site.kind(), camp.pack.isEmpty() ? countDown(camp.due) : 0);
        }
        for (Unit u : actors.values()) {
            if (u.mob.isRemoved() || !u.mob.isAlive()) continue;
            if (u.side != viewerSide && !room.vision().sees(viewer, u.mob)) {
                // Buildings are public map landmarks. Never expose a hidden entity, HP or aggro.
                if (u.type.structure()) {
                    var marker = new JsonObject();
                    marker.addProperty("k", u.type.name().toLowerCase(java.util.Locale.ROOT));
                    marker.addProperty("side", u.side);
                    marker.addProperty("x", u.home.x);
                    marker.addProperty("z", u.home.z);
                    landmarks.add(marker);
                }
                continue;
            }
            String kind = u.camp != null ? u.camp.site.kind() : u.type.minion() ? "minion" : u.type.name().toLowerCase(java.util.Locale.ROOT);
            JsonObject point = point(u.mob, u.side, kind);
            teleports.write(u.mob.getId(), point);
            point.addProperty("range", reach(u, viewer));
            if (u.type == Type.TOWER) {
                point.addProperty("siegeLimit", u.coverage.siegeLimit(ArenaRadii.hit(viewer)));
                point.addProperty("plates", u.plates.remaining());
            }
            if (u.type.minion() || u.camp != null || u.type == Type.HERALD) {
                point.addProperty("m", u.type.name());
                if (u.type == Type.HERALD) point.addProperty("herald", true);
                if (u.camp != null) point.addProperty("level", u.camp.level);
                // Contact is phase .5. An interrupted windup never starts recovery.
                int duration = u.type.minion() ? u.type.windup() : 10;
                if (u.windup != null)
                    point.addProperty("swing", .5f - .5f * (u.windup.release - room.age()) / duration);
                else if (u.lastAttack > 0 && room.age() - u.lastAttack < duration)
                    point.addProperty("swing", .5f + .5f * (room.age() - u.lastAttack) / duration);
            }
            point.addProperty("aggro", u.target == viewer);
            points.add(point);
        }
        for (ServerPlayer hero : room.players()) {
            if (!hero.isAlive() || hero.isSpectator() || MatchParticipant.waiting(hero) || hero.level() != room.level()) continue;
            int side = room.side(hero);
            if (side < 0 || side != viewerSide && !room.vision().sees(viewer, hero)) continue;
            JsonObject point = point(hero, side, "hero");
            String heroId = ArenaServer.heroId(hero);
            point.addProperty("hero", heroId);
            point.addProperty("skin", MatchBot.isBot(hero) || !ArenaServer.active(hero)
                    ? "default" : HubEconomy.skin(hero, heroId));
            point.addProperty("uuid", hero.getUUID().toString());
            room.writeRecall(hero, point);
            points.add(point);
        }
        if (!towerFalls.isEmpty()) {
            var events = new JsonArray();
            for (var event : towerFalls) {
                int age = room.age() - event.start;
                if (age < 0 || age >= 48 || viewerSide != event.side && !event.seenByAttackers) continue;
                var row = new JsonObject();
                row.addProperty("id", event.id);
                row.addProperty("side", event.side);
                row.addProperty("x", event.home.x);
                row.addProperty("z", event.home.z);
                row.addProperty("age", age);
                events.add(row);
            }
            if (!events.isEmpty()) state.add("towerFalls", events);
        }
        state.add("points", points);
        state.add("landmarks", landmarks);
        root.add("units", state);
    }

    private int countDown(int deadline) {
        return Math.max(0, (deadline - room.age() + SECOND - 1) / SECOND);
    }

    private static JsonObject point(LivingEntity entity, int side, String kind) {
        JsonObject point = new JsonObject();
        point.addProperty("id", entity.getId());
        point.addProperty("k", kind);
        point.addProperty("side", side);
        point.addProperty("x", Math.round(entity.getX() * 10) / 10.0);
        point.addProperty("y", Math.round(entity.getY() * 100) / 100.0);
        point.addProperty("z", Math.round(entity.getZ() * 10) / 10.0);
        point.addProperty("yaw", Math.round(entity.getYRot()));
        point.addProperty("hp", Math.round(100 * entity.getHealth() / Math.max(1, entity.getMaxHealth())) / 100.0);
        return point;
    }

    private void remove(Unit u) {
        if (herald != null && u == herald.body) herald = null;
        endWindup(u);
        if (u.type.minion()) minions[u.side][u.lane]--;
        if (u.type.structure()) ANCHORS.remove(u.mob.getUUID(), u);
        else MOBILE_ROOMS.remove(u.mob);
        if (u.type == Type.TOWER) {
            towerPath.remove(u.home);
            liveTowers.remove(u);
        }
        if (u.camp != null) u.camp.pack.remove(u);
        discard(u.mob);
    }

    @Override public void close() {
        playing = false;
        shots.clear();
        towerFalls.clear();
        neutralAttacks.clear();
        volleys.clear();
        for (Unit u : actors.values()) remove(u);
        actors.clear();
        camps.clear();
    }
}
