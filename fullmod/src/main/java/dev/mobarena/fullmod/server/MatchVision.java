package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/** Authoritative, team-private sight in one room. All durations here use the 20 Hz room clock. */
public final class MatchVision {
    private static final int SECOND = 20;
    private static final int WARD_RANGE = 9;
    private static final String MARKER = "mobarena_sight_ward";
    private static final Set<MatchVision> ROOMS = new HashSet<>();
    private static final Map<UUID, Ward> WARDS = new HashMap<>();
    private static boolean cleanupRegistered;

    private static final class Trinket {
        int charges = 1;
        long next = 110 * SECOND;

        void refresh(ServerPlayer holder, long now) {
            while (charges < 2 && now >= next) {
                charges++;
                next += recharge(holder);
            }
        }

        void spend(ServerPlayer holder, long now) {
            if (charges == 2) next = now + recharge(holder);
            charges--;
        }

        private int recharge(ServerPlayer holder) {
            return Math.clamp(112 - ArenaServer.level(holder) * 2, 75, 110) * SECOND;
        }
    }

    // A temporary attackable proxy has no sight, gold value or impact on ward limits.
    interface Trap {
        Vec3 point();
        boolean live(ServerPlayer owner);
        void disarm(ServerPlayer owner);
    }

    private static final class Ward {
        final MatchVision match;
        final UUID owner;
        final Mob body;
        final int side;
        final boolean control;
        final Vec3 point;
        final long born;
        final Trap trap;
        final ServerPlayer planter;
        long expires, sweptUntil;
        int hp;
        boolean disabled;
        long damaged;

        Ward(MatchVision match, ServerPlayer player, Mob body, Vec3 point, boolean control, Trap trap) {
            this.match = match;
            this.trap = trap;
            this.planter = trap == null ? null : player;
            this.owner = player.getUUID();
            this.body = body;
            this.control = control;
            this.side = match.room.side(player);
            this.point = point;
            this.hp = control ? 4 : 3;
            this.born = match.room.age();
            this.expires = trap != null ? born + 3 : control ? Long.MAX_VALUE : born + (90 + 2L * ArenaServer.level(player)) * SECOND;
        }
    }

    private final MatchRoom room;
    private final Map<UUID, Ward> wards = new LinkedHashMap<>();
    private final Map<UUID, Trinket> trinkets = new HashMap<>();
    private final Map<UUID, Integer> lastAttack = new HashMap<>();
    private final MatchSightField[] fields;
    private boolean dirty = true;

    MatchVision(MatchRoom room) {
        this.room = room;
        fields = new MatchSightField[] {new MatchSightField(room.map()), new MatchSightField(room.map())};
    }

    void begin() {
        ROOMS.add(this);
        refreshObservers();
        dirty = true;
    }

    void leave(UUID player) {
        for (Ward ward : List.copyOf(wards.values())) {
            if (ward.owner.equals(player)) remove(ward);
        }
        lastAttack.remove(player);
        trinkets.remove(player);
        dirty = true;
    }

    /** Retract the old life’s sight before the death snapshot or an enemy movement update is sent. */
    void lifeChanged(ServerPlayer player) {
        lastAttack.remove(player.getUUID());
        dirty = true;
        tick();
    }

    /** The native spectator selector bypasses entity tracking and can teleport by global player ID. */
    public static boolean viewingMatch(ServerPlayer viewer) {
        return !ROOMS.isEmpty() && MatchParticipant.waiting(viewer) && active(viewer) != null;
    }

    static void install() {
        CombatVision.install(new CombatVision.Provider() {
            @Override public boolean canSee(ServerPlayer viewer, LivingEntity target) {
                return allowTracking(viewer, target);
            }
            @Override public boolean canExplore(ServerPlayer viewer, Vec3 point) {
                return allowRegion(viewer, point);
            }
        });
        if (!cleanupRegistered) {
            cleanupRegistered = true;
            ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
                if (entity.getTags().contains(MARKER) && !isWard(entity)) {
                    world.getScoreboard().removePlayerFromTeam(entity.getScoreboardName());
                    entity.discard();
                }
            });
        }
    }

    private static MatchVision active(ServerPlayer player) {
        MatchRoom room = MatchRooms.room(player);
        return room != null && room.active() ? room.vision() : null;
    }

    // The arena is a raised island in the Overworld. Never use its X/Z mask for the world below it.
    private boolean contains(Vec3 at) {
        return at.y >= room.map().groundY() - 5 && room.map().inside(at);
    }

    private boolean contains(Entity entity) {
        return entity.level() == room.level() && contains(entity.position());
    }

    private boolean explored(ServerPlayer viewer, Vec3 point) {
        int side = room.side(viewer);
        return side >= 0 && viewer.level() == room.level() && contains(point) && fields[side].visible(point);
    }

    /** Terrain-only flight coordinates. No entity information or tracking access is granted. */
    static boolean flybyPoint(ServerPlayer viewer, Vec3 point) {
        MatchVision match = active(viewer);
        if (match == null) return CombatVision.region(viewer, point);
        return match.room.side(viewer) >= 0 && viewer.level() == match.room.level()
                && match.contains(point) && PillagerRuntime.canExplore(viewer, point);
    }

    private static boolean allowRegion(ServerPlayer viewer, Vec3 point) {
        if (ROOMS.isEmpty()) return true;
        MatchVision match = active(viewer);
        if (match != null) return match.explored(viewer, point);
        for (var other : ROOMS)
            if (viewer.level() == other.room.level() && other.contains(point)) return false;
        return true;
    }

    /** Also called by vanilla entity pairing and locator-bar authorization. */
    public static boolean allowTracking(ServerPlayer viewer, Entity subject) {
        if (subject == viewer || ROOMS.isEmpty()) return true;
        MatchVision match = active(viewer);
        if (match == null) {
            for (var other : ROOMS) if (other.contains(subject)) return false;
            return true;
        }
        if (subject.level() != match.room.level()) return false;
        if (subject instanceof LivingEntity living) return match.sees(viewer, living);
        return match.explored(viewer, subject.position());
    }

    static boolean allowEffect(ServerPlayer viewer, int actor, Vec3 point) {
        if (ROOMS.isEmpty()) return true;
        Entity source = actor < 0 ? null : viewer.level().getEntity(actor);
        if (source != null && !allowTracking(viewer, source)) return false;
        if (source == viewer || source != null && source.isAlliedTo(viewer)) {
            MatchVision match = active(viewer);
            if (match != null) return viewer.level() == match.room.level() && match.contains(point);
        }
        return allowRegion(viewer, point);
    }

    static void attacked(ServerPlayer source) {
        MatchVision match = active(source);
        if (match != null && match.contains(source) && match.room.map().brush(source.position())) {
            match.lastAttack.put(source.getUUID(), match.room.age() + 2 * SECOND);
            match.dirty = true;
        }
    }

    static boolean revealed(ServerPlayer viewer, LivingEntity target) {
        if (ROOMS.isEmpty() || !target.isInvisible()) return false;
        MatchVision match = active(viewer);
        return match != null && target.level() == viewer.level()
                && match.piercesCamouflage(match.room.side(viewer), target) && PillagerRuntime.canSee(viewer, target);
    }

    private boolean piercesCamouflage(int side, LivingEntity target) {
        return side >= 0 && target instanceof ServerPlayer player && contains(player) && room.side(player) == 1 - side
                && player.isAlive() && !player.isRemoved() && !player.isSpectator() && !MatchParticipant.waiting(player)
                && (MatchEconomy.trueSight(player,side)
                    || !player.hasEffect(MobEffects.INVISIBILITY)
                    && ArenaStatuses.has(player, "camouflage") && !ArenaStatuses.has(player, "invisible")
                    && (detects(side, player.position()) || ArenaStatuses.revealMarked(player, room, side)));
    }

    private boolean detects(int side, Vec3 point) {
        return fields[side].detected(point) || room.units().detector(point, side);
    }

    /** A smoke mask belongs to an individual observer, even for a target revealed to their team. */
    boolean sees(ServerPlayer viewer, LivingEntity target) {
        return sees(room.side(viewer), target)
                && (viewer == target || viewer.isAlliedTo(target) || PillagerRuntime.canSee(viewer, target));
    }

    boolean sees(int side, LivingEntity target) {
        if (side < 0 || !contains(target) || target.isRemoved()) return false;
        Ward ward = WARDS.get(target.getUUID());
        if (ward != null) return ward.match == this && visibleWard(side, ward);
        if (target instanceof ServerPlayer player) {
            if (room.side(player) < 0 || player.isSpectator() || MatchParticipant.waiting(player)) return false;
            if (room.side(player) == side) return true;
            if (MatchEconomy.trueSight(player,side)) return true;
            if (player.isInvisible()) return piercesCamouflage(side, target);
        } else {
            if (room.units().side(target) == side) return true;
            ServerPlayer summoner = ArenaSummons.owner(target);
            if (summoner != null && room.side(summoner) == side) return true;
            if (target.isInvisible()) return false;
        }
        return fields[side].unitVisible(target.position(), lastAttack.containsKey(target.getUUID()),
                ArenaStatuses.revealMarked(target, room, side));
    }

    // Probe before starting the cooldown. Once active the scan follows the owner, revealing only
    // hostile wards/traps to their team. It never grants true sight of champions or nearby brush.
    boolean sweep(ServerPlayer viewer, boolean reveal) {
        int side = room.side(viewer);
        if (side < 0 || !room.active() || !contains(viewer) || !viewer.isAlive() || viewer.isSpectator()
                || MatchParticipant.waiting(viewer)) return false;
        Vec3 at = viewer.position();
        boolean found = false;
        for (var ward : wards.values()) {
            if (ward.side == side || ward.trap != null || room.age() >= ward.expires || !withinScan(at, ward.point)) continue;
            if (!reveal) return true;
            ward.sweptUntil = room.age() + 3;
            found = true;
        }
        for (var owner : room.players()) {
            if (room.side(owner) != 1 - side) continue;
            for (var spore : MarksmanRework.traps(owner)) {
                if (scanTrap(at, owner, spore, reveal)) {
                    if (!reveal) return true;
                    found = true;
                }
            }
            if (scanTrap(at, owner, CreeperRework.groundTrap(owner), reveal)) {
                if (!reveal) return true;
                found = true;
            }
        }
        return found;
    }

    static boolean withinScan(Vec3 at, Vec3 point) {
        return at.subtract(point).horizontalDistanceSqr() <= 8 * 8;
    }

    private boolean scanTrap(Vec3 at, ServerPlayer owner, Trap trap, boolean reveal) {
        if (trap == null || !withinScan(at, trap.point()) || !contains(trap.point()) || !trap.live(owner)) return false;
        if (!reveal) return true;
        for (var ward : wards.values()) {
            if (ward.trap != trap) continue;
            ward.expires = room.age() + 3;
            return true;
        }
        var ward = createWard(owner, trap.point(), false, trap);
        if (ward == null) return false;
        wards.put(ward.body.getUUID(), ward);
        dirty = true;
        return true;
    }

    private boolean visibleWard(int side, Ward ward) {
        if (ward.trap != null) return side == 1 - ward.side && room.age() < ward.expires && ward.trap.live(ward.planter);
        if (ward.side == side || ward.sweptUntil > room.age() || detects(side, ward.point)) return true;
        return (ward.control || room.age() < ward.born + SECOND)
                && fields[side].unitVisible(ward.point, false);
    }

    static int wardSide(LivingEntity entity) {
        Ward ward = WARDS.get(entity.getUUID());
        return ward == null || ward.trap != null || !ward.body.isAlive()
                || ward.match.room.age() >= ward.expires ? -1 : ward.side;
    }

    public static boolean isWard(Entity entity) {
        if (entity == null || WARDS.isEmpty()) return false;
        Ward ward = WARDS.get(entity.getUUID());
        return ward != null && ward.body == entity;
    }

    static boolean hittableWard(ServerPlayer source, LivingEntity target) {
        Ward ward = WARDS.get(target.getUUID());
        if (ward == null || ward.body != target || active(source) != ward.match || !ward.match.contains(source)
                || !target.isAlive() || target.isRemoved() || !ward.match.contains(target)) return false;
        int side = ward.match.room.side(source);
        return side >= 0 && side != ward.side && ward.match.visibleWard(side, ward);
    }

    static int wardDamage(boolean umbral) { return umbral ? 3 : 1; }

    static boolean strike(ServerPlayer source, LivingEntity target, boolean basic) {
        if (!basic || !hittableWard(source, target)) return false;
        Ward ward = WARDS.get(target.getUUID());
        ward.damaged = ward.match.room.age();
        Gear gear = SeasonGear.get(source);
        ward.hp -= wardDamage(gear != null && gear.has("umbral"));
        if (ward.hp <= 0) {
            if (ward.trap == null && gear != null) gear.effect(DominationRunes.class).ward(gear,true);
            ward.match.remove(ward);
            if (ward.trap != null) ward.trap.disarm(ward.planter);
            else ward.match.room.economy().reward(source, ward.control ? 20 : 10);
        } else {
            target.setHealth(ward.hp);
        }
        attacked(source);
        return true;
    }

    void place(ServerPlayer player, Vec3 target, boolean control) {
        if (active(player) != this || !contains(player) || room.side(player) < 0
                || !player.isAlive() || player.isSpectator() || MatchParticipant.waiting(player)
                || !ArenaStatuses.canCast(player) || target == null
                || !Double.isFinite(target.x) || !Double.isFinite(target.z)) return;
        Vec3 point = new Vec3(target.x, room.map().groundY() + .03, target.z);
        var cell = BlockPos.containing(point);
        var floor = cell.below();
        if (!room.map().inside(point) || room.map().wall(point)
                || point.subtract(player.position()).horizontalDistanceSqr() > WARD_RANGE * WARD_RANGE
                || !room.level().hasChunkAt(cell)
                || room.level().getBlockState(floor).getCollisionShape(room.level(), floor).isEmpty()
                || !room.level().getBlockState(cell).getCollisionShape(room.level(), cell).isEmpty()) {
            ArenaServer.tip(player, "守卫需放在 9 格内的可行走地面");
            return;
        }
        var trinket = trinkets.computeIfAbsent(player.getUUID(), id -> new Trinket());
        trinket.refresh(player, room.age());
        if (control && MatchEconomy.wards(player) < 1 || !control && trinket.charges < 1) {
            ArenaServer.tip(player, control ? "可在泉水商店购买探隐守卫" : "侦察守卫正在充能");
            return;
        }
        var ward = createWard(player, point, control, null);
        if (ward == null) return;
        if (control && !MatchEconomy.consumeWard(player)) {
            remove(ward);
            return;
        }
        if (!control) trinket.spend(player, room.age());
        var owned = wards.values().stream().filter(w -> w.trap == null && w.owner.equals(ward.owner) && w.control == control).toList();
        if (owned.size() >= (control ? 1 : 3)) remove(owned.getFirst());
        wards.put(ward.body.getUUID(), ward);
        dirty = true;
    }

    private Ward createWard(ServerPlayer player, Vec3 point, boolean control, Trap trap) {
        var body = EntityType.RABBIT.create(room.level(), EntitySpawnReason.TRIGGERED);
        if (body == null) return null;
        var ward = new Ward(this, player, body, point, control, trap);
        body.addTag(MARKER);
        body.setCustomName(Component.translatableWithFallback("mobarena.object.ward",
                trap != null ? "显形陷阱" : control ? "探隐守卫" : "侦察守卫"));
        body.setNoAi(true);
        body.setNoGravity(true);
        body.setSilent(true);
        body.setInvulnerable(true);
        body.noPhysics = true;
        body.setPersistenceRequired();
        body.setPos(point);
        body.getAttribute(Attributes.MAX_HEALTH).setBaseValue(ward.hp);
        body.getAttribute(Attributes.SCALE).setBaseValue(1.4);
        body.setHealth(ward.hp);
        WARDS.put(body.getUUID(), ward);
        if (!room.level().addFreshEntity(body)) {
            WARDS.remove(body.getUUID());
            body.discard();
            return null;
        }
        if (player.getTeam() != null)
            room.level().getScoreboard().addPlayerToTeam(body.getScoreboardName(), player.getTeam());
        return ward;
    }

    private void remove(Ward ward) {
        WARDS.remove(ward.body.getUUID(), ward);
        wards.remove(ward.body.getUUID(), ward);
        room.level().getScoreboard().removePlayerFromTeam(ward.body.getScoreboardName());
        ward.body.discard();
        dirty = true;
    }

    void tick() {
        if (!room.active()) return;
        if (!dirty && room.age() % 3 != 0) return;
        for (Ward ward : List.copyOf(wards.values())) {
            if (room.age() >= ward.expires || !ward.body.isAlive() || ward.body.isRemoved()
                    || ward.trap != null && !ward.trap.live(ward.planter)) {
                if (ward.trap == null && !ward.control && room.age() >= ward.expires) {
                    for (var actor : room.players()) if (actor.getUUID().equals(ward.owner)) {
                        var gear = SeasonGear.get(actor);
                        if (gear != null) gear.effect(DominationRunes.class).ward(gear,false);
                        break;
                    }
                }
                remove(ward);
                continue;
            }
            if (ward.body.position().distanceToSqr(ward.point) > .0001) ward.body.setPos(ward.point);
            ward.body.setDeltaMovement(Vec3.ZERO);
            if (ward.control && ward.hp < 4 && room.age() - ward.damaged >= 6 * SECOND) {
                ward.hp++;
                ward.body.setHealth(ward.hp);
                ward.damaged = room.age() - 5 * SECOND;
            }
        }
        lastAttack.values().removeIf(until -> until <= room.age());
        List<ServerPlayer> players = room.players();
        for (int side = 0; side < fields.length; side++) {
            MatchSightField field = fields[side];
            field.clear();
            field.add(room.map().fountain(side), 19, true);
            room.units().vision((at, radius) -> { if (contains(at)) field.add(at, radius); }, field::addTower, side);
            for (ServerPlayer player : players) {
                if (contains(player) && player.isAlive() && !player.isSpectator()
                        && !MatchParticipant.waiting(player) && room.side(player) == 1 - side
                        && MatchEconomy.trueSight(player,side)) field.add(player.position(),1);
                if (contains(player) && player.isAlive() && !player.isSpectator()
                        && !MatchParticipant.waiting(player) && room.side(player) == side) {
                    field.add(player.position(), 17);
                    Gear gear = SeasonGear.get(player);
                    if (gear != null) gear.effect(MageGear.class).vision(gear, field);
                }
            }
            for (var ward : wards.values())
                if (ward.side == side && ward.control) field.add(ward.point, 13, true);
        }
        for (Ward ward : wards.values()) {
            if (ward.control || ward.trap != null) continue;
            ward.disabled = fields[1 - ward.side].detected(ward.point);
            if (!ward.disabled) fields[ward.side].add(ward.point, 14);
        }
        for (ServerPlayer player : players) {
            if (lastAttack.containsKey(player.getUUID()) && room.side(player) >= 0 && contains(player)
                    && player.isAlive() && !player.isSpectator() && !MatchParticipant.waiting(player))
                fields[1 - room.side(player)].expose(player.position());
        }
        dirty = false;
        // A stationary enemy may enter or leave team sight when only a distant ally moves.
        for (ServerPlayer player : players)
            if (!MatchBot.isBot(player) && player.level() == room.level() && !player.hasDisconnected())
                room.level().getChunkSource().move(player);
    }

    int wardCharges(ServerPlayer player) {
        var trinket = trinkets.computeIfAbsent(player.getUUID(), id -> new Trinket());
        trinket.refresh(player, room.age());
        return trinket.charges;
    }

    void write(ServerPlayer viewer, JsonObject root) {
        int side = room.side(viewer);
        if (side < 0 || !room.active()) return;
        root.addProperty("wardCharges", wardCharges(viewer));
        var trinket = trinkets.get(viewer.getUUID());
        root.addProperty("wardSeconds", trinket.charges == 2 ? 0 : (trinket.next - room.age() + SECOND - 1) / SECOND);
        root.addProperty("controlWards", MatchEconomy.wards(viewer));
        root.addProperty("wardRange", WARD_RANGE);
        var fog = new JsonObject();
        fog.addProperty("x", room.map().centerX() - MatchMap.HALF);
        fog.addProperty("z", room.map().centerZ() - MatchMap.HALF);
        fog.addProperty("y", room.map().groundY());
        fog.addProperty("mask", fields[side].encoded());
        var eyes = new JsonArray();
        for (Ward ward : wards.values()) {
            if (!visibleWard(side, ward)) continue;
            var row = new JsonObject();
            row.addProperty("id", ward.body.getId());
            row.addProperty("x", ward.point.x);
            row.addProperty("z", ward.point.z);
            row.addProperty("ally", ward.side == side);
            row.addProperty("control", ward.control);
            row.addProperty("hp", ward.hp);
            row.addProperty("seconds", ward.control ? -1 : (ward.expires - room.age() + SECOND - 1) / SECOND);
            row.addProperty("disabled", ward.disabled);
            eyes.add(row);
        }
        fog.add("wards", eyes);
        var revealed = new JsonArray();
        for (var target : room.players())
            if (piercesCamouflage(side, target) && PillagerRuntime.canSee(viewer, target)) revealed.add(target.getId());
        fog.add("revealed", revealed);
        // This list bypasses only the terrain mask, never invisibility or smoke. It contains no positions.
        var marked = new JsonArray();
        for (var target : ArenaStatuses.revealCandidates()) {
            if (!target.isInvisible() && target.isAlive() && contains(target)
                    && ArenaStatuses.revealMarked(target, room, side) && sees(viewer, target)) marked.add(target.getId());
        }
        fog.add("marked", marked);
        root.add("fog", fog);
    }

    // A stationary nonparticipant may have been tracking an entity in these columns before start.
    private void refreshObservers() {
        int radius = MatchMap.HALF + 32 + 16 * room.level().getServer().getPlayerList().getViewDistance();
        for (var player : room.level().players())
            if (!player.hasDisconnected() && room.side(player) < 0
                    && Math.abs(player.getX() - room.map().centerX()) <= radius
                    && Math.abs(player.getZ() - room.map().centerZ()) <= radius)
                room.level().getChunkSource().move(player);
    }

    void close() {
        if (!ROOMS.remove(this)) return;
        for (var ward : List.copyOf(wards.values())) remove(ward);
        lastAttack.clear();
        trinkets.clear();
        refreshObservers();
        for (var player : room.players()) {
            if (!MatchBot.isBot(player) && !player.hasDisconnected() && player.level() == room.level())
                room.level().getChunkSource().move(player);
        }
    }
}
