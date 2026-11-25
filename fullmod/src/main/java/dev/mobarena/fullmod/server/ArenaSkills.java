package dev.mobarena.fullmod.server;

import com.google.gson.*;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.CueIds;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillPresentation;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Configured skill timelines; no hero-specific damage or range is hard-coded here. */
public final class ArenaSkills implements AutoCloseable {
    private static final Set<String> MANUAL = Set.of("cast", "variant");
    private static final Set<String> MOBILITY = Set.of("blink", "blink_strike", "recoil", "dash");
    private static int chainDepth, effectsInChain;
    private static final Set<String> FIRED = new HashSet<>();
    private static int liveZones;
    private final ServerPlayer owner;
    private final String heroId;
    private final JsonObject hero, skills;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<String, Long> pulses = new HashMap<>();
    private final List<Zone> zones = new ArrayList<>();
    private final ArenaObjects objects;
    private Vec3 returnAnchor;
    private long returnUntil, clock;
    private boolean closed;

    private static final class Zone {
        final int serial = ArenaServer.nextCueSerial();
        final String id;
        final JsonObject skill, area;
        int rank;
        final long born;
        long until;
        final Vec3 origin, pathDirection;
        Vec3 center, previous, direction, reflectionPoint, reflectionNormal;
        final LivingEntity lock;
        final Set<UUID> hit = new HashSet<>();
        final Map<String, LivingEntity> members = new HashMap<>();
        final Set<String> seenMembers = new HashSet<>();
        final String lease = "aura/" + UUID.randomUUID();
        boolean selfHit, returning, bounced, released;
        int pathSegment;
        double returnSpeed = .8;
        Zone(String id, JsonObject skill, int rank, long now, Vec3 origin, Vec3 direction, LivingEntity lock) {
            this.id = id; this.skill = skill; this.area = obj(skill, "area"); this.rank = rank; this.born = now;
            this.until = now + Math.max(1, integer(area, "duration", 1)); this.origin = this.center = this.previous = origin;
            this.direction = this.pathDirection = direction; this.lock = lock;
        }
    }
    public ArenaSkills(ServerPlayer owner, String heroId, JsonObject hero) {
        this.owner = owner; this.heroId = heroId; this.hero = hero; this.skills = obj(hero, "skills"); this.objects = new ArenaObjects(owner);
    }
    private boolean valid() { return !closed && owner.isAlive() && !owner.isRemoved() && heroId.equals(ArenaServer.heroId(owner)); }
    public String activeSkill(int index) {
        String base = null;
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject(); if (integer(skill, "slot", 0) != index + 1) continue;
            String trigger = str(skill, "trigger", "cast");
            if (trigger.equals("variant") && ArenaStatuses.stacks(owner, str(skill, "activationBuff", "")) > 0) return row.getKey();
            if (trigger.equals("cast")) base = row.getKey();
        }
        return base;
    }
    private JsonObject baseSkill(int index) {
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject();
            if (str(skill, "trigger", "cast").equals("cast") && integer(skill, "slot", 0) == index + 1) return skill;
        }
        return new JsonObject();
    }
    public int maxRank(int index) { return integer(baseSkill(index), "maxRank", 4); }
    public int requiredLevel(int index, int nextRank) {
        var skill = baseSkill(index);
        return integer(skill, "requiredLevel", index == 3 ? 6 : 1) + Math.max(0, nextRank - 1) * integer(skill, "levelStep", index == 3 ? 3 : 2);
    }
    public int cooldownTicks(int index, long now) { String id = activeSkill(index); return id == null ? 0 : (int) Math.clamp(cooldowns.getOrDefault(id, 0L) - now, 0L, Integer.MAX_VALUE); }
    public JsonObject cooldownState() { var out = new JsonObject(); cooldowns.forEach(out::addProperty); return out; }
    public List<Long> cooldownEnds() {
        var out = new ArrayList<Long>(); for (int i = 0; i < 4; i++) { String id = activeSkill(i); out.add(id == null ? 0 : cooldowns.getOrDefault(id, 0L)); } return List.copyOf(out);
    }
    public void restoreCooldowns(List<Long> ends) { for (int i = 0; i < Math.min(4, ends.size()); i++) { String id = activeSkill(i); if (id != null) cooldowns.put(id, ends.get(i)); } }
    public void restoreCooldowns(JsonObject saved) { saved.entrySet().forEach(e -> cooldowns.put(e.getKey(), e.getValue().getAsLong())); }
    private int rank(String id, JsonObject skill) {
        if (MANUAL.contains(str(skill, "trigger", "cast"))) return ArenaServer.rank(owner, integer(skill, "slot", 1) - 1);
        int level = ArenaServer.level(owner), required = integer(skill, "requiredLevel", 1);
        if (level < required) return 0;
        if (obj(hero, "passiveValues").size() != 0) return Math.min(4, 1 + (level - 1) / 5);
        return Math.min(integer(skill, "maxRank", 1), 1 + (level - required) / Math.max(1, integer(skill, "levelStep", 5)));
    }
    public boolean cast(int index, long now) {
        if (index < 0 || index > 3) return false;
        String id = activeSkill(index); if (id == null) return false;
        var skill = skills.getAsJsonObject(id); clock = now;
        if (rank(id, skill) < 1) { ArenaServer.tip(owner, "尚未学习技能 · Ctrl + " + (index + 2) + " 加点"); return false; }
        if (!ArenaStatuses.canCast(owner)) { ArenaServer.tip(owner, "当前控制状态无法施法"); return false; }
        if (arr(skill, "effects").asList().stream().anyMatch(e -> MOBILITY.contains(str(e.getAsJsonObject(), "type", ""))) && !ArenaStatuses.canDash(owner)) {
            ArenaServer.tip(owner, "禁锢或残废期间无法使用位移"); return false;
        }
        if (!OpTraining.freeCooldown(owner) && cooldownTicks(index, now) > 0) { ArenaServer.tip(owner, "技能正在冷却"); return false; }
        var area = obj(skill, "area");
        double range = num(area, "range", num(skill, "targetRange", Math.max(8, ArenaServer.stat(owner, "attack_range"))));
        var target = ArenaFields.aim(owner, range);
        return inChain(() -> activate(id, skill, target, now));
    }
    public void trigger(String trigger, LivingEntity target, long now) {
        if (!valid() || ArenaStatuses.has(owner, "break_passive")) return;
        clock = now;
        inChain(() -> {
            for (var row : skills.entrySet()) {
                var skill = row.getValue().getAsJsonObject();
                String event = str(skill, "trigger", "");
                if (event.equals(trigger)) activate(row.getKey(), skill, target, now);
                else if (event.equals("basic_hit_or_blink")) {
                    if (trigger.equals("attack") && hostile(target)) activate(row.getKey(), skill, target, now);
                    else if (trigger.equals("skill_blink")) triggerAtLanding(row.getKey(), skill, now);
                }
            }
            return true;
        });
    }
    private boolean hostile(LivingEntity target) {
        return ArenaFields.recipient(owner, target, "enemy") && (target instanceof ServerPlayer
                || target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER
                || target instanceof Mob mob && mob.getTarget() == owner);
    }
    private void triggerAtLanding(String id, JsonObject skill, long now) {
        double range = num(skill, "blinkRadius", 0);
        var candidates = owner.level().getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(range),
                target -> hostile(target) && !target.isInvisibleTo(owner) && owner.distanceToSqr(target) <= range * range
                        && ArenaFields.sight(owner, owner.getEyePosition(), target.getEyePosition()));
        candidates.sort(Comparator.<LivingEntity, Boolean>comparing(target -> !(target instanceof ServerPlayer))
                .thenComparingDouble(owner::distanceToSqr).thenComparingInt(LivingEntity::getId));
        for (var target : candidates) if (activate(id, skill, target, now)) return;
    }
    private static boolean inChain(java.util.function.BooleanSupplier work) {
        boolean outer = chainDepth == 0;
        if (outer) { FIRED.clear(); effectsInChain = 0; }
        if (chainDepth >= 32) return false;
        chainDepth++;
        try { return work.getAsBoolean(); } finally { chainDepth--; if (outer) FIRED.clear(); }
    }
    private boolean activate(String id, JsonObject skill, LivingEntity target, long now) {
        if (!valid()) return false;
        boolean manual = MANUAL.contains(str(skill, "trigger", "cast")); int rank = rank(id, skill);
        String token = owner.getUUID() + "/" + id;
        if (rank < 1 || FIRED.contains(token) || FIRED.size() >= 64 || effectsInChain >= 2048) return false;
        if ((manual ? !OpTraining.freeCooldown(owner) : true) && cooldowns.getOrDefault(id, 0L) > now) return false;
        var area = obj(skill, "area"); boolean regional = skill.has("area");
        if (!regional && !matchesSkill(skill, target, now)) return false;
        if (!regional && arr(skill, "effects").asList().stream().noneMatch(e -> ArenaFields.recipient(owner, target, str(e.getAsJsonObject(), "target", "self")))) return false;
        if (regional && area.has("aura") && !auraEnabled(area)) return false;
        Vec3 origin = regional ? ArenaFields.origin(owner, area, target) : owner.position();
        if (origin == null) { if (manual) ArenaServer.tip(owner, "请瞄准范围内可站立的地面或无遮挡目标"); return false; }
        if (str(area, "anchor", "fixed").equals("lock") && (target == null || !ArenaFields.recipient(owner, target, "enemy") || !ArenaFields.sight(owner, owner.getEyePosition(), target.getEyePosition()))) return false;
        if (regional && area.has("aura") && !manual) for (var zone : zones) if (zone.id.equals(id)) {
            zone.until = now + Math.max(1, integer(area, "duration", 20)); zone.rank = rank; FIRED.add(token);
            showRegion(zone, Wire.REGION_REFRESH, now); return true;
        }
        Zone replacedAura = regional && area.has("aura") && manual ? zones.stream().filter(z -> z.id.equals(id)).findFirst().orElse(null) : null;
        int replacing = replacedAura == null ? 0 : 1;
        if (regional && (zones.size() - replacing >= 12 || liveZones - replacing >= 256)) { if (manual) ArenaServer.tip(owner, "持续区域已达上限"); return false; }
        for (var e : arr(skill, "effects")) if (str(e.getAsJsonObject(), "type", "").equals("function") && !objects.available(str(e.getAsJsonObject(), "key", ""))) {
            if (manual) ArenaServer.tip(owner, "数据包缺少函数 " + str(e.getAsJsonObject(), "key", "")); return false;
        }
        double cost = num(skill, "cost", 0);
        if (ArenaServer.resource(owner) < cost) { if (manual) ArenaServer.tip(owner, "资源不足"); return false; }
        FIRED.add(token); ArenaServer.resource(owner, -cost);
        long cooldown = (long) Math.ceil(num(skill, "cooldown", 0) * 20 / (1 + Math.max(0, ArenaServer.stat(owner, "ability_haste")) / 100));
        if (cooldown > 0 && (!manual || !OpTraining.freeCooldown(owner))) cooldowns.put(id, now + cooldown);
        if (manual) { ArenaStatuses.breakConceal(owner); CombatSounds.skill(owner, skill, integer(area, "delay", 0) > 0 ? "charge" : "release"); }
        if (replacedAura != null) stop(replacedAura, 0, now);
        if (!regional) {
            if (manual) ArenaServer.cue(owner, id, Wire.CUE_CAST, ArenaServer.nextCueSerial(), origin, owner.getLookAngle(), animationTicks(id, skill), rank & 7);
            apply(id, skill, target, rank, true, true, origin, null, now);
        } else {
            var zone = new Zone(id, skill, rank, now, origin, ArenaFields.heading(owner, area), target); zones.add(zone); liveZones++;
            showRegion(zone, Wire.REGION_START, now);
            ArenaServer.cue(owner, id, Wire.CUE_FIELD_START, zone.serial, origin, zone.direction, (int)(zone.until - now), rank & 3);
            if (manual) ArenaServer.cue(owner, id, integer(area, "delay", 0) > 0 ? Wire.CUE_WINDUP : Wire.CUE_CAST,
                    zone.serial, origin, zone.direction, integer(area, "delay", 0) > 0 ? integer(area, "delay", 0) : animationTicks(id, skill), rank & 7);
            if (integer(area, "delay", 0) == 0) { zone.released = true; scan(zone, now); }
        }
        return true;
    }
    public void tick(long now) {
        clock = now; if (!valid()) return;
        for (var row : skills.entrySet()) {
            var skill = row.getValue().getAsJsonObject(); String trigger = str(skill, "trigger", "cast");
            if (!Set.of("pulse", "area").contains(trigger) || now < pulses.getOrDefault(row.getKey(), 0L)) continue;
            if (ArenaStatuses.has(owner, "break_passive")) continue;
            pulses.put(row.getKey(), now + Math.max(1, integer(skill, "interval", 20)));
            inChain(() -> activate(row.getKey(), skill, null, now));
        }
        for (var zone : List.copyOf(zones)) {
            if (!valid() || !zones.contains(zone)) break;
            if (now >= zone.until || zone.lock != null && (!zone.lock.isAlive() || zone.lock.level() != owner.level()
                    || !ArenaStatuses.canCast(owner) || owner.distanceToSqr(zone.lock) > Math.pow(num(zone.area, "range", 10), 2)
                    || !ArenaFields.sight(owner, owner.getEyePosition(), zone.lock.getEyePosition()))
                    || zone.area.has("aura") && (!auraEnabled(zone.area) || ArenaStatuses.has(owner, "break_passive") && !MANUAL.contains(str(zone.skill, "trigger", "cast")))) {
                stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue;
            }
            if (!advance(zone, now)) { stop(zone, integer(obj(zone.area, "aura"), "linger", 0), now); continue; }
            if (zone.area.has("aura")) checkAura(zone, now);
            int age = (int) (now - zone.born), delay = integer(zone.area, "delay", 0);
            if (age < delay) continue;
            if (!zone.released) {
                zone.released = true;
                if (MANUAL.contains(str(zone.skill, "trigger", ""))) {
                    CombatSounds.skill(owner, zone.skill, "release");
                    ArenaServer.cue(owner, zone.id, Wire.CUE_CAST, zone.serial, zone.center, zone.direction, animationTicks(zone.id, zone.skill), zone.rank & 7);
                }
            }
            if ((age - delay) % Math.max(1, integer(zone.area, "every", 1)) == 0) inChain(() -> { scan(zone, now); return true; });
        }
        objects.tick(now);
    }
    private boolean auraEnabled(JsonObject area) { String key = str(obj(area, "aura"), "requiresBuff", ""); return key.isEmpty() || ArenaStatuses.stacks(owner, key) > 0; }
    private int animationTicks(String id, JsonObject skill) { return SkillPresentation.duration(heroId, id, skill); }
    private Wire.Region region(Zone zone, int mode, long now) {
        var snapshot = ArenaCatalog.snapshot();
        Vec3 at = mode == Wire.REGION_START ? zone.origin : zone.center;
        Vec3 dir = mode == Wire.REGION_START ? zone.pathDirection : zone.direction;
        int flags = zone.rank & 3;
        if (mode != Wire.REGION_START && zone.returning) flags |= Wire.REGION_RETURNING;
        else if (mode != Wire.REGION_START && zone.reflectionNormal != null) {
            flags |= Wire.REGION_REFLECTED;
            at = zone.reflectionPoint; dir = zone.reflectionNormal;
        } else if (mode != Wire.REGION_START && zone.bounced) {
            // For a straight projectile, the checkpoint is its new position and reflected direction.
            dir = zone.direction;
        }
        double returnSpeed = num(zone.area, "returnSpeed", zone.returnSpeed);
        return new Wire.Region(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, heroId), CueIds.skill(snapshot, heroId, zone.id),
                zone.serial, now, mode, at.x, at.y, at.z, (float)dir.x, (float)dir.y, (float)dir.z,
                (int)Math.clamp(zone.until - now, 0, 12000), zone.lock == null ? -1 : zone.lock.getId(), flags,
                (int)Math.clamp(now - zone.born, 0, Integer.MAX_VALUE), (float)returnSpeed);
    }
    private void showRegion(Zone zone, int mode, long now) { ArenaServer.region(owner, region(zone, mode, now)); }
    public void replay(ServerPlayer viewer) {
        long now = ArenaServer.now();
        for (Zone zone : zones) {
            ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_START, now));
            if (zone.returning || zone.bounced) ArenaServer.sendRegion(viewer, region(zone, Wire.REGION_REDIRECT, now));
            var snapshot = ArenaCatalog.snapshot();
            ArenaServer.sendCue(viewer, new Wire.Cue(snapshot.revision(), owner.getId(), CueIds.hero(snapshot, heroId),
                    CueIds.skill(snapshot, heroId, zone.id), Wire.CUE_FIELD_START, zone.serial, now,
                    zone.center.x, zone.center.y, zone.center.z, (float)zone.direction.x, (float)zone.direction.y,
                    (float)zone.direction.z, (int)Math.clamp(zone.until - now, 0, 12000), zone.rank & 3));
        }
        objects.replay(viewer);
    }
    private Vec3 local(Vec3 origin, Vec3 direction, JsonObject point) {
        Vec3 front = direction.multiply(1, 0, 1).normalize(), right = new Vec3(-front.z, 0, front.x);
        return origin.add(right.scale(num(point, "x", 0))).add(0, num(point, "y", 0), 0).add(front.scale(num(point, "z", 0)));
    }
    private boolean advance(Zone z, long now) {
        z.previous = z.center; String anchor = str(z.area, "anchor", "fixed"); long age = now - z.born;
        if (age == 0) return true;
        Vec3 next = z.center;
        boolean redirect = false;
        if (z.returning) {
            double speed = num(z.area, "returnSpeed", z.returnSpeed), remaining = z.center.distanceTo(z.origin);
            if (remaining <= speed) { next = z.origin; z.until = now + 1; }
            else next = z.center.add(z.origin.subtract(z.center).normalize().scale(speed));
        } else if (anchor.equals("follow")) { next = owner.position().add(0, num(z.area, "originHeight", 0), 0); z.direction = ArenaFields.heading(owner, z.area); }
        else if (anchor.equals("lock")) next = z.lock.position();
        else if (anchor.equals("projectile")) next = z.center.add(z.direction.scale(num(z.area, "speed", .8)));
        else if (anchor.equals("path")) {
            var path = arr(z.area, "path");
            if (path.size() >= 2) {
                JsonObject a = path.get(0).getAsJsonObject(), b = path.get(path.size() - 1).getAsJsonObject();
                int segment = path.size() - 2;
                for (int i = 1; i < path.size(); i++) if (age <= integer(path.get(i).getAsJsonObject(), "tick", 0)) { a = path.get(i - 1).getAsJsonObject(); b = path.get(i).getAsJsonObject(); segment = i - 1; break; }
                if (segment != z.pathSegment && str(z.area, "hit", "once").equals("per_leg")) { z.hit.clear(); z.selfHit = false; }
                z.pathSegment = segment;
                double t = Math.clamp((age - num(a, "tick", 0)) / Math.max(1, num(b, "tick", 0) - num(a, "tick", 0)), 0, 1);
                Vec3 pa = local(z.origin, z.pathDirection, a), pb = local(z.origin, z.pathDirection, b); next = pa.lerp(pb, t);
                if (z.reflectionNormal != null) next = next.subtract(z.reflectionNormal.scale(2 * next.subtract(z.reflectionPoint).dot(z.reflectionNormal))).add(z.reflectionNormal.scale(.06));
            }
        }
        if ((anchor.equals("projectile") || anchor.equals("path")) && !str(z.area, "obstacle", "stop").equals("ignore")) {
            if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(next))) return false;
            double collisionHeight = num(z.area, "originHeight", -1) < 0 ? .5 : 0;
            var wall = ArenaFields.clip(owner, z.center.add(0, collisionHeight, 0), next.add(0, collisionHeight, 0));
            if (wall.getType() != HitResult.Type.MISS) {
                String mode = str(z.area, "obstacle", "stop");
                Vec3 surface = wall.getLocation().add(0, -collisionHeight, 0);
                if (mode.equals("return") && !z.returning) {
                    var path = arr(z.area, "path");
                    if (path.size() >= 3) {
                        var tip = path.get(1).getAsJsonObject(); var end = path.get(2).getAsJsonObject();
                        z.returnSpeed = local(z.origin, z.direction, tip).distanceTo(z.origin) / Math.max(1, num(end, "tick", 20) - num(tip, "tick", 10));
                    }
                    z.returning = true; z.hit.clear(); z.selfHit = false;
                    redirect = true;
                    next = surface.subtract(z.direction.scale(.002));
                    z.until = now + (long) Math.ceil(next.distanceTo(z.origin) / Math.max(.01, z.returnSpeed)) + 1;
                }
                else if (mode.equals("bounce") && !z.bounced) {
                    var normal = switch (wall.getDirection()) { case UP -> new Vec3(0, 1, 0); case DOWN -> new Vec3(0, -1, 0); case EAST -> new Vec3(1, 0, 0); case WEST -> new Vec3(-1, 0, 0); case NORTH -> new Vec3(0, 0, -1); case SOUTH -> new Vec3(0, 0, 1); };
                    z.direction = z.direction.subtract(normal.scale(2 * z.direction.dot(normal))).normalize(); z.bounced = true; next = surface.add(normal.scale(.06));
                    redirect = true;
                    if (anchor.equals("path")) { z.reflectionPoint = surface; z.reflectionNormal = normal; }
                }
                else {
                    next = surface.subtract(z.direction.scale(.002));
                    z.until = now + 1;
                }
            }
        }
        z.center = next;
        if (redirect) showRegion(z, Wire.REGION_REDIRECT, now);
        return true;
    }
    private void scan(Zone z, long now) {
        boolean repeat = str(z.area, "hit", "once").equals("repeat"), aura = z.area.has("aura");
        if (aura) z.seenMembers.clear();
        if (repeat && !aura) { z.hit.clear(); z.selfHit = false; }
        var targets = ArenaFields.targets(owner, z.area, z.center, z.previous, z.direction);
        boolean selfEligible = matches(obj(z.skill, "condition"), null, now);
        for (var target : targets) {
            if (!valid()) return;
            if (!matchesSkill(z.skill, target, now)) continue;
            if (!str(z.area, "occlusion", "sight").equals("ignore") && !ArenaFields.sight(owner, z.center.add(0, .15, 0), target.getBoundingBox().getCenter())) continue;
            boolean targeted = aura || !z.hit.contains(target.getUUID());
            if (targeted) {
                apply(z.id, z.skill, target, z.rank, !z.selfHit, true, z.center, aura ? z : null, now);
                if (!aura) { z.hit.add(target.getUUID()); z.selfHit = true; }
            }
            selfEligible = true;
        }
        if (!z.selfHit && selfEligible) { apply(z.id, z.skill, null, z.rank, true, false, z.center, aura ? z : null, now); z.selfHit = !aura; }
        if (aura) for (String key : List.copyOf(z.members.keySet())) if (!z.seenMembers.contains(key)) {
            ArenaStatuses.releaseLease(z.members.remove(key), key.substring(key.indexOf('/') + 1), integer(obj(z.area, "aura"), "linger", 0), now);
        }
    }
    private boolean usesTarget(JsonObject condition) {
        String type = str(condition, "type", "always");
        if (Set.of("all", "any", "not").contains(type)) return arr(condition, "children").asList().stream().anyMatch(c -> usesTarget(c.getAsJsonObject()));
        return type.equals("looking_at") || !Set.of("always", "chance").contains(type) && str(condition, "subject", "self").equals("target");
    }
    private boolean matchesSkill(JsonObject skill, LivingEntity other, long now) {
        var condition = obj(skill, "condition");
        if (usesTarget(condition)) {
            boolean nonSelf = false, eligible = false;
            for (var row : arr(skill, "effects")) {
                String selection = str(row.getAsJsonObject(), "target", "self");
                if (selection.equals("self")) continue;
                nonSelf = true; eligible |= ArenaFields.recipient(owner, other, selection);
            }
            if (nonSelf && !eligible) return false;
        }
        return matches(condition, other, now);
    }
    private boolean matches(JsonObject c, LivingEntity other, long now) {
        String type = str(c, "type", "always"), subject = str(c, "subject", "self"), key = str(c, "key", "");
        LivingEntity target = subject.equals("target") ? other : owner; double value = num(c, "value", 1);
        return switch (type) {
            case "always" -> true;
            case "all" -> arr(c, "children").asList().stream().allMatch(child -> matches(child.getAsJsonObject(), other, now));
            case "any" -> arr(c, "children").asList().stream().anyMatch(child -> matches(child.getAsJsonObject(), other, now));
            case "not" -> arr(c, "children").size() == 1 && !matches(arr(c, "children").get(0).getAsJsonObject(), other, now);
            case "buff" -> target != null && ArenaStatuses.stacks(target, key) >= value;
            case "effect" -> target != null && ArenaStatuses.recent(target, key, value, now);
            case "surface_tag" -> target != null && ArenaFields.onSurface(target, key);
            case "health_below" -> target != null && target.getHealth() < target.getMaxHealth() * value;
            case "resource_at_least" -> target instanceof ServerPlayer p && ArenaServer.resource(p) >= value;
            case "level_at_least" -> target instanceof ServerPlayer p && ArenaServer.level(p) >= value;
            case "distance_at_least" -> other != null && owner.distanceToSqr(other) >= value * value;
            case "distance_at_most" -> other != null && owner.distanceToSqr(other) <= value * value;
            case "sprinting" -> target != null && target.isSprinting() && !target.isShiftKeyDown();
            case "moving" -> target != null && !target.isShiftKeyDown() && (target.getDeltaMovement().x * target.getDeltaMovement().x + target.getDeltaMovement().z * target.getDeltaMovement().z > .0004);
            case "chance" -> ThreadLocalRandom.current().nextDouble() < value;
            case "looking_at" -> {
                LivingEntity seen = target == owner ? other : owner;
                yield target != null && seen != null && target != seen && target.getLookAngle().dot(seen.getEyePosition().subtract(target.getEyePosition()).normalize()) >= Math.cos(Math.toRadians(value)) && ArenaFields.sight(owner, target.getEyePosition(), seen.getEyePosition());
            }
            default -> false;
        };
    }
    private double passiveValue(String key, int rank, double fallback) {
        var values = obj(hero, "passiveValues"); if (!values.has(key)) return fallback;
        var list = values.getAsJsonArray(key); return list.size() >= rank ? list.get(rank - 1).getAsDouble() : fallback;
    }
    private double magnitude(String id, JsonObject effect, int rank) {
        double amount = num(effect, "amount", 0) + (rank - 1) * num(effect, "perRank", 0);
        if (id.equals(str(hero, "passiveId", str(hero, "passive", "")))) {
            String type = str(effect, "type", ""), key = str(effect, "key", "");
            if (type.equals("resource")) {
                String resource = switch (str(obj(hero, "resource"), "type", "energy")) { case "rage" -> "rage"; case "mana" -> "mana"; default -> heroId.equals("piglin") ? "gold_nuggets" : "energy"; };
                amount = passiveValue(resource, rank, amount);
            } else if (type.equals("heal") || heroId.equals("slime") && (type.equals("function") || type.equals("object") && key.equals("blob"))) amount = passiveValue("heal", rank, amount);
            else if (type.equals("shield")) amount = passiveValue("shield", rank, amount);
            else if (type.equals("damage")) amount = passiveValue("retaliation_damage", rank, amount);
            else if (type.equals("break_shield")) amount = passiveValue("shield_break", rank, amount);
            else if (type.equals("buff") && key.equals("poison")) amount = passiveValue("damage_per_stack", rank, amount);
            else if (type.equals("buff") && key.equals("wither")) amount = passiveValue("damage_per_tick", rank, amount);
            else if (type.equals("buff") && key.equals("attack_haste")) amount = passiveValue("attack_speed_percent", rank, amount * 100) / 100;
            else if (type.equals("buff") && key.equals("skeleton_stride_040")) amount = passiveValue("move_percent", rank, 15) / 100;
        }
        return amount + num(effect, "adRatio", 0) * ArenaServer.stat(owner, "attack_damage") + num(effect, "apRatio", 0) * ArenaServer.stat(owner, "ability_power");
    }
    private void apply(String id, JsonObject skill, LivingEntity other, int rank, boolean self, boolean targeted, Vec3 center, Zone aura, long now) {
        boolean passive = !MANUAL.contains(str(skill, "trigger", "cast")); int index = 0;
        for (var item : arr(skill, "effects")) {
            if (!valid() || effectsInChain >= 2048) return;
            var effect = item.getAsJsonObject(); String selection = str(effect, "target", "self"); boolean isSelf = selection.equals("self");
            int effectIndex = index++;
            if (isSelf ? !self : !targeted || other == null) continue;
            if (aura != null && isSelf && (other != owner || !ArenaFields.inside(aura.area, center, center, aura.direction, owner))) continue;
            if (!ArenaFields.recipient(owner, other, selection) || !matches(obj(effect, "condition"), other, now)) continue;
            LivingEntity target = isSelf ? owner : other;
            if (target == null || !target.isAlive()) continue;
            double amount = magnitude(id, effect, rank); if (!Double.isFinite(amount)) continue;
            String type = str(effect, "type", ""), lease = aura == null ? "" : aura.lease + "/" + effectIndex;
            effectsInChain++;
            boolean done;
            if (aura != null && type.equals("buff")) {
                double scale = auraScale(aura, target, rank);
                done = ArenaStatuses.apply(owner, target, str(effect, "key", ""), amount * scale, Math.max(integer(effect, "duration", 0), integer(aura.area, "every", 4) + integer(obj(aura.area, "aura"), "linger", 0) + 2), integer(effect, "stacks", 1), lease, scale, passive, now);
                if (done) {
                    String membership = target.getUUID() + "/" + lease;
                    aura.members.put(membership, target); aura.seenMembers.add(membership);
                }
            } else done = effect(id, effect, target, amount, rank, center, passive, now);
            if (done && !str(effect, "tag", "").isEmpty() && target.isAlive()) ArenaStatuses.tag(target, str(effect, "tag", ""), now);
        }
    }
    private boolean effect(String id, JsonObject e, LivingEntity target, double amount, int rank, Vec3 center, boolean passive, long now) {
        String type = str(e, "type", ""), key = str(e, "key", ""); int duration = integer(e, "duration", 0), stacks = integer(e, "stacks", 1);
        if (MOBILITY.contains(type) && !ArenaStatuses.canDash(owner)) return false;
        if (Set.of("pull", "knockback").contains(type) && !ArenaStatuses.canDisplace(target)) return false;
        return switch (type) {
            case "damage" -> {
                String damage = key.isEmpty() ? "physical" : key;
                String anchor = str(obj(skills.getAsJsonObject(id), "area"), "anchor", "fixed");
                if (!damage.equals("true") && Set.of("path", "projectile").contains(anchor)) damage += "_projectile";
                yield amount > 0 && ArenaServer.damage(owner, target, amount, damage, false, id);
            }
            case "chain_damage" -> chainDamage(target, amount, key, id);
            case "heal" -> { if (amount <= 0) yield false; ArenaServer.heal(owner, target, amount); yield true; }
            case "shield" -> { ArenaStatuses.shield(owner, target, amount, duration, str(e, "shieldMode", "timed"), num(e, "decayPerSecond", 0), stacks, now, id); yield amount > 0; }
            case "buff" -> {
                double scale = 1;
                if (passive && key.equals("blaze_rods")) scale = passiveValue("armor", Math.min(4, 1 + Math.max(0, ArenaServer.level(owner) - 1) / 5), 16) / 16;
                if (passive && key.equals("wither_blue_mail_060")) scale = passiveValue("projectile_reduction_percent", Math.min(4, 1 + Math.max(0, ArenaServer.level(owner) - 1) / 5), 55) / 55;
                yield ArenaStatuses.apply(owner, target, key, amount, duration, stacks, "", scale, passive, now);
            }
            case "remove_buff" -> ArenaStatuses.remove(target, key);
            case "toggle_buff" -> ArenaStatuses.toggle(owner, target, key, amount, duration, stacks, passive, now);
            case "cleanse" -> ArenaStatuses.cleanse(target, key.isEmpty() ? "debuff" : key);
            case "slow" -> ArenaStatuses.apply(owner, target, "slow", amount, duration, 1, "", 1, passive, now);
            case "resource" -> { if (!(target instanceof ServerPlayer p)) yield false; double before = ArenaServer.resource(p); ArenaServer.resource(p, amount); yield before != ArenaServer.resource(p); }
            case "break_shield" -> ArenaStatuses.breakShield(target, amount);
            case "terrain" -> ArenaFields.terrain(owner, key, duration, now) != null;
            case "break_wall" -> ArenaFields.breakWall(owner) != null;
            case "visual" -> { ArenaServer.fx(owner, "visual:" + key, target.position(), owner.getLookAngle(), Math.max(6, duration)); yield true; }
            case "recoil", "dash", "knockback", "pull" -> {
                Vec3 dir = type.equals("pull") ? center.subtract(target.position()).multiply(1, 0, 1).normalize() : owner.getLookAngle().multiply(1, 0, 1).normalize();
                if (type.equals("recoil")) dir = dir.scale(-1);
                if (amount <= 0 || dir.lengthSqr() < .0001) yield false;
                if (target instanceof ServerPlayer player)
                    yield ServerMotion.impulse(player, dir, Math.min(3.5, amount), player == owner ? ArenaServer.inputSequence(owner) : 0,
                            player == owner && (type.equals("dash") || type.equals("recoil")));
                target.setDeltaMovement(dir.scale(Math.min(3.5, amount)).add(0, type.equals("dash") || type.equals("recoil") ? .25 : .12, 0)); target.hurtMarked = true; yield true;
            }
            case "blink" -> blink(key, amount, duration, now);
            case "blink_strike" -> {
                if (target == owner || !ArenaFields.sight(owner, owner.getEyePosition(), target.getEyePosition())) yield false;
                var dir = target.getLookAngle().multiply(1, 0, 1).normalize(); Vec3 to = floor(target.position().subtract(dir.scale(1.5)));
                yield to != null && skillBlink(to, now) && target.isAlive() && owner.distanceToSqr(target) <= 16 && ArenaServer.damage(owner, target, amount, key.isEmpty() ? "physical" : key, false, id);
            }
            case "function" -> objects.function(target, key, rank, amount, center, now);
            case "object" -> objects.create(key, amount, center, obj(e, "object"), now);
            default -> throw new IllegalStateException("Unsupported configured effect: " + type);
        };
    }
    private boolean chainDamage(LivingEntity first, double amount, String type, String id) {
        Set<UUID> hit = new HashSet<>(); var target = first;
        for (int hop = 0; hop < 3 && target != null && valid(); hop++) {
            if (!ArenaServer.damage(owner, target, amount, type.isEmpty() ? "magic" : type, false, id)) break;
            hit.add(target.getUUID()); Vec3 previous = target.getEyePosition();
            target = owner.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4), t -> ArenaFields.recipient(owner, t, "enemy") && !hit.contains(t.getUUID()) && t.getEyePosition().distanceToSqr(previous) <= 16 && ArenaFields.sight(owner, previous, t.getEyePosition()))
                    .stream().min(Comparator.comparingDouble(t -> t.getEyePosition().distanceToSqr(previous))).orElse(null);
        }
        return !hit.isEmpty();
    }
    private Vec3 floor(Vec3 guess) {
        var hit = ArenaFields.clip(owner, guess.add(0, 1.1, 0), guess.add(0, -2.1, 0));
        if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) return null;
        return new Vec3(guess.x, hit.getLocation().y + .001, guess.z);
    }
    private boolean blink(String mode, double amount, int duration, long now) {
        if (mode.equals("return")) {
            if (returnAnchor == null || returnUntil <= now || owner.position().distanceToSqr(returnAnchor) > 32 * 32) return false;
            boolean done = skillBlink(returnAnchor, now); if (done) returnAnchor = null; return done;
        }
        Vec3 from = owner.position(), direction = owner.getLookAngle().multiply(1, 0, 1).normalize();
        for (double distance = Math.min(32, amount); distance >= 1; distance -= .5) {
            var guess = from.add(direction.scale(distance));
            if (!owner.level().hasChunkAt(net.minecraft.core.BlockPos.containing(guess)) || !ArenaFields.sight(owner, from.add(0, .9, 0), guess.add(0, .9, 0))) continue;
            Vec3 to = floor(guess); if (to != null && skillBlink(to, now)) {
                if (mode.equals("depart")) { returnAnchor = from; returnUntil = now + Math.max(1, duration); }
                return true;
            }
        }
        return false;
    }
    private boolean skillBlink(Vec3 to, long now) {
        Vec3 from = owner.position();
        if (!ArenaFields.move(owner, to)) return false;
        if (owner.position().distanceToSqr(from) > 1.0e-4) trigger("skill_blink", null, now);
        return true;
    }
    private double auraScale(Zone z, LivingEntity target, int rank) {
        var aura = obj(z.area, "aura"); double r = Math.max(.01, num(z.area, "radius", 3)), distance = Math.clamp(target.position().distanceTo(z.center) / r, 0, 1);
        if (heroId.equals("panda") && z.id.equals(str(hero, "passiveId", "belly"))) {
            String key = distance < 1d / 3 ? "inner_weaken_percent" : distance < 2d / 3 ? "middle_weaken_percent" : "outer_weaken_percent";
            return passiveValue(key, rank, 25) / 25;
        }
        if (str(aura, "falloff", "none").equals("none")) return 1;
        if (str(aura, "falloff", "none").equals("steps")) { int count = Math.max(2, integer(aura, "steps", 3)); distance = Math.min(count - 1, Math.floor(distance * count)) / (count - 1); }
        return 1 - (1 - num(aura, "minMultiplier", .25)) * distance;
    }
    private void checkAura(Zone z, long now) {
        for (String key : List.copyOf(z.members.keySet())) {
            var target = z.members.get(key);
            if (!target.isAlive() || target.level() != owner.level() || !ArenaFields.inside(z.area, z.center, z.center, z.direction, target)) {
                int start = key.indexOf('/'); String lease = key.substring(start + 1); ArenaStatuses.releaseLease(target, lease, integer(obj(z.area, "aura"), "linger", 0), now); z.members.remove(key);
            }
        }
    }
    private void stop(Zone z, int linger, long now) {
        if (!zones.remove(z)) return; liveZones--;
        showRegion(z, Wire.REGION_END, now);
        ArenaServer.cue(owner, z.id, Wire.CUE_FIELD_END, z.serial, z.center, Vec3.ZERO, 0, 0);
        if (!z.released) ArenaServer.cue(owner, z.id, Wire.CUE_CANCEL, z.serial, z.center, Vec3.ZERO, 0, 0);
        for (var row : z.members.entrySet()) ArenaStatuses.releaseLease(row.getValue(), row.getKey().substring(row.getKey().indexOf('/') + 1), linger, now);
        z.members.clear();
    }
    public boolean deflect() { return objects.deflect(ArenaServer.now()); }
    @Override public void close() {
        if (closed) return; closed = true;
        for (var z : List.copyOf(zones)) stop(z, 0, clock);
        objects.close(); ArenaFields.clearSource(owner); ArenaStatuses.clearSource(owner); returnAnchor = null;
    }
}
