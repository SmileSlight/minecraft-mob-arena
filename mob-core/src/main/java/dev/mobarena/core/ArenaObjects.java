package dev.mobarena.core;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.player.PlayerArmSwingEvent;
import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.function.LongPredicate;

/**
 * The data pack creates non-persistent item displays. Only registered displays participate
 * in tracking, swept collisions and contestable pickups. No native explosion or world edit.
 */
final class ArenaObjects implements Listener {
    private enum Kind {
        TEAR, FEINT, SALVO, BANK, BLOB, HOP_BLOB, PAD;

        boolean missile() {
            return this == TEAR || this == FEINT || this == SALVO || this == BANK;
        }
    }

    private static final class Field {
        final ItemDisplay model;
        final UUID caster;
        final Kind kind;
        final double power;
        final Map<UUID, Integer> lastBounce = new HashMap<>();
        UUID controller;
        Vector heading;
        Location pos;
        int age;
        boolean redirected;
        boolean fooled;
        double remaining;
        final List<Impact> impacts;

        Field(ItemDisplay model, Player actor, Kind kind, double power, List<Impact> impacts) {
            this.model = model;
            caster = controller = actor.getUniqueId();
            this.kind = kind;
            this.power = power;
            this.impacts = impacts;
            pos = model.getLocation();
            heading = actor.getEyeLocation().getDirection().normalize();
            remaining = kind == Kind.BANK ? 12 : kind == Kind.FEINT ? 18 : 24;
        }
    }

    private static final String PREFIX = "mobarena.";
    private static final String STATUS_PREFIX = "mobarena.status/";
    private record Impact(String scope, String key, int duration, double strength, int stacks) {}
    private final MobCorePlugin plugin;
    private final Map<UUID, Field> fields = new LinkedHashMap<>();
    private record Watch(UUID owner, Runnable notifyCast) {}
    private Map<Long, Watch> currentCalls = new HashMap<>(), priorCalls = new HashMap<>();
    private Watch currentWatch;
    private long nextCall;

    ArenaObjects(MobCorePlugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    /** Associate an accepted display with precisely the function call that summoned it. */
    boolean duringFunction(Player owner, Runnable onSpawn, LongPredicate call) {
        Watch previous = currentWatch;
        currentWatch = new Watch(owner.getUniqueId(), onSpawn);
        long id = ++nextCall;
        currentCalls.put(id, currentWatch);
        try {
            return call.test(id);
        } finally {
            currentWatch = previous;
        }
    }

    @EventHandler
    public void spawned(EntityAddToWorldEvent event) {
        if (!(event.getEntity() instanceof ItemDisplay display)
                || !display.getScoreboardTags().contains("mobarena.object")) return;
        display.setPersistent(false);
        var tags = display.getScoreboardTags();
        try {
            var actor = Bukkit.getPlayer(UUID.fromString(value(tags, "owner.")));
            Kind kind = Kind.valueOf(value(tags, "kind.").toUpperCase(Locale.ROOT));
            double power = Double.parseDouble(value(tags, "power."));
            if (actor == null || !actor.getWorld().equals(display.getWorld()) || actor.isDead()
                    || !Double.isFinite(power) || power < 0 || power > 1_000_000 || fields.size() >= 256
                    || fields.values().stream().filter(f -> f.caster.equals(actor.getUniqueId())).count() >= 12) {
                discardNew(display);
                return;
            }
            // Validate macro-derived ownership before entering the active set.
            display.setTeleportDuration(1);
            fields.put(display.getUniqueId(), new Field(display, actor, kind, power, impacts(tags, actor)));
            // Native /function can enqueue its commands until an outer command returns.
            // Older, synchronously summoned map objects can still use the active call.
            Watch watch = currentWatch;
            for (String tag : tags) if (tag.startsWith("mobarena.cast.")) {
                long id = Long.parseLong(tag.substring("mobarena.cast.".length()));
                watch = currentCalls.get(id);
                if (watch == null) watch = priorCalls.get(id);
                break;
            }
            if (watch != null && watch.owner().equals(actor.getUniqueId())) watch.notifyCast().run();
            if (kind == Kind.HOP_BLOB) {
                Vector velocity = actor.getVelocity();
                actor.setVelocity(velocity.setY(.39));
                actor.setFallDistance(0);
            }
        } catch (IllegalArgumentException ex) {
            discardNew(display);
        }
    }

    private void discardNew(Entity entity) {
        // Do not remove an entity from within the world's add callback.
        Bukkit.getScheduler().runTask(plugin, entity::remove);
    }

    private static String value(Set<String> tags, String suffix) {
        String prefix = PREFIX + suffix;
        for (String tag : tags) if (tag.startsWith(prefix)) return tag.substring(prefix.length());
        throw new IllegalArgumentException("Incomplete arena object");
    }

    private List<Impact> impacts(Set<String> tags, Player actor) {
        List<Impact> rules = new ArrayList<>();
        for (String tag : new TreeSet<>(tags)) {
            if (!tag.startsWith(STATUS_PREFIX)) continue;
            String[] parts = tag.substring(STATUS_PREFIX.length()).split("/", -1);
            if (parts.length != 7 || !Set.of("hit", "direct", "bank", "fooled", "return").contains(parts[0])
                    || !parts[1].matches("[a-z0-9][a-z0-9_-]{0,47}"))
                throw new IllegalArgumentException("Invalid object status rule");
            int duration = Integer.parseInt(parts[2]), stacks = Integer.parseInt(parts[6]);
            double base = Double.parseDouble(parts[3]), ap = Double.parseDouble(parts[4]), ad = Double.parseDouble(parts[5]);
            if (rules.size() >= 8 || duration < 1 || duration > 1200 || stacks < 1 || stacks > 100
                    || !Double.isFinite(base) || base < 0 || base > 1_000_000
                    || !Double.isFinite(ap) || ap < 0 || ap > 10
                    || !Double.isFinite(ad) || ad < 0 || ad > 10
                    || !plugin.catalog().buffs().containsKey(parts[1]))
                throw new IllegalArgumentException("Invalid object status magnitude");
            double strength = base + ap * plugin.state().stat(actor, "ability_power")
                    + ad * plugin.state().stat(actor, "attack_damage");
            if (!Double.isFinite(strength) || strength > 1_000_000)
                throw new IllegalArgumentException("Invalid object status strength");
            rules.add(new Impact(parts[0], parts[1], duration, strength, stacks));
        }
        return List.copyOf(rules);
    }

    private void applyImpacts(Field field, Player source, LivingEntity target) {
        for (Impact impact : field.impacts) {
            if (!active(field, source)) return;
            boolean accepted = switch (impact.scope()) {
                case "hit" -> true;
                case "direct" -> !field.redirected && !field.fooled;
                case "bank" -> field.kind == Kind.BANK && field.redirected;
                case "fooled" -> field.kind == Kind.FEINT && field.fooled;
                case "return" -> field.redirected && field.caster.equals(target.getUniqueId());
                default -> false;
            };
            if (accepted) plugin.engine().applyObjectStatus(source, target, impact.key(), impact.strength(),
                    impact.duration(), impact.stacks());
        }
    }

    private boolean active(Field field, Player source) {
        if (fields.get(field.model.getUniqueId()) != field || !field.model.isValid()
                || !field.controller.equals(source.getUniqueId()) || !source.isOnline() || source.isDead()
                || !source.getWorld().equals(field.pos.getWorld())) return false;
        // Permission checks may synchronously remove an expired OP trial's fields.
        plugin.hasActiveHeroPermission(source);
        if (!field.caster.equals(field.controller)) {
            Player caster = Bukkit.getPlayer(field.caster);
            if (caster != null) plugin.hasActiveHeroPermission(caster);
        }
        return fields.get(field.model.getUniqueId()) == field;
    }

    @EventHandler
    public void removed(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof ItemDisplay) fields.remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void reloaded(ServerResourcesReloadedEvent event) {
        reset();
    }

    void clear(UUID player) {
        for (Field f : List.copyOf(fields.values()))
            if (f.caster.equals(player) || f.controller.equals(player)) discard(f);
    }

    void reset() {
        for (Field f : List.copyOf(fields.values())) discard(f);
        fields.clear();
        currentCalls.clear();
        priorCalls.clear();
    }

    private void discard(Field f) {
        fields.remove(f.model.getUniqueId());
        if (f.model.isValid()) f.model.remove();
    }

    private boolean foe(Player owner, Entity entity) {
        if (!SkillSpace.candidate(owner, entity) || !(entity instanceof LivingEntity living)) return false;
        var team = owner.getScoreboard().getEntityTeam(owner);
        return (team == null || !team.hasEntity(living)) && plugin.combat().canAffectHostile(owner, living);
    }

    void tick() {
        priorCalls.clear();
        var expired = priorCalls;
        priorCalls = currentCalls;
        currentCalls = expired;
        if (fields.isEmpty()) return;
        for (Field f : List.copyOf(fields.values())) {
            // Combat callbacks can cause death or class changes, which clear other fields mid-tick.
            if (fields.get(f.model.getUniqueId()) != f) continue;
            Player owner = Bukkit.getPlayer(f.controller);
            f.age++;
            if (!f.model.isValid() || owner == null || owner.isDead() || !owner.getWorld().equals(f.pos.getWorld())) {
                discard(f);
                continue;
            }
            // A player without a hero can deflect a fireball. Reconcile both actors so an
            // expired trial clears its objects, without requiring the deflector to select a hero.
            plugin.hasActiveHeroPermission(owner);
            if (!f.caster.equals(f.controller)) {
                Player caster = Bukkit.getPlayer(f.caster);
                if (caster != null) plugin.hasActiveHeroPermission(caster);
            }
            if (fields.get(f.model.getUniqueId()) != f) continue;
            if (f.kind.missile()) {
                fly(f, owner);
            } else if (f.age > (f.kind == Kind.PAD ? 100 : 140)) {
                discard(f);
            } else if (f.age % 2 == 0) {
                step(f, owner);
            }
        }
    }

    private void fly(Field f, Player owner) {
        if (f.age <= (f.kind == Kind.BANK ? 1 : 6)) return;
        double speed = f.kind == Kind.BANK ? .9 : f.redirected ? 1.1 : .65;
        double jump = Math.min(speed, f.remaining);
        Location next = f.pos.clone().add(f.heading.clone().multiply(jump));
        if (jump <= .001 || !SkillSpace.loadedBetween(f.pos, next)) {
            discard(f);
            return;
        }
        var world = f.pos.getWorld();
        var hit = world.rayTrace(f.pos, f.heading, jump, FluidCollisionMode.NEVER, true,
                f.kind == Kind.BANK ? .28 : .5, e -> foe(owner, e));
        if (hit != null) {
            f.pos = hit.getHitPosition().toLocation(world);
            if (f.kind == Kind.BANK && hit.getHitBlockFace() != null && !f.redirected) {
                Vector normal = hit.getHitBlockFace().getDirection();
                f.heading.subtract(normal.clone().multiply(2 * f.heading.dot(normal))).normalize();
                f.pos.add(normal.multiply(.06));
                f.remaining = 8;
                f.redirected = true;
                world.playSound(f.pos, Sound.BLOCK_SLIME_BLOCK_HIT, .7f, 1.35f);
                f.model.teleport(f.pos);
                return;
            }
            if (f.kind == Kind.BANK) {
                if (hit.getHitEntity() instanceof LivingEntity victim
                        && plugin.combat().hit(owner, victim, f.power * (f.redirected ? 1.35 : 1), "magic")
                        && active(f, owner))
                    applyImpacts(f, owner, victim);
                if (!active(f, owner)) return;
                world.spawnParticle(Particle.ITEM_SLIME, f.pos, 8, .2, .2, .2, .04);
            } else {
                burst(f, owner, f.kind == Kind.FEINT ? .40 : f.redirected ? 1.55 : 1);
            }
            discard(f);
            return;
        }
        f.remaining -= jump;
        f.pos = next;
        f.model.teleport(next);
        if (f.age % 2 == 0) {
            Particle p = f.kind == Kind.BANK ? Particle.ITEM_SLIME
                    : f.kind == Kind.FEINT ? Particle.ASH : f.redirected ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
            world.spawnParticle(p, next, 2, .06, .06, .06, .01);
        }
    }

    private void burst(Field f, Player owner, double multiplier) {
        double radius = f.kind == Kind.SALVO ? 2 : 2.6;
        var world = f.pos.getWorld();
        world.spawnParticle(Particle.EXPLOSION, f.pos, 1);
        world.playSound(f.pos, Sound.ENTITY_GENERIC_EXPLODE, .65f, 1.4f);
        // Move the visibility origin a little off the impact face to permit near-side splash.
        Location origin = f.pos.clone().subtract(f.heading.clone().multiply(.10));
        for (var victim : world.getNearbyLivingEntities(f.pos, radius, e -> foe(owner, e))) {
            if (!active(f, owner)) return;
            if (victim.getBoundingBox().getCenter().distanceSquared(f.pos.toVector()) > radius * radius
                    || !visible(origin, victim.getEyeLocation())) continue;
            boolean landed = plugin.combat().hit(owner, victim, f.power * multiplier, "magic");
            if (!active(f, owner)) return;
            if (landed) applyImpacts(f, owner, victim);
        }
    }

    private static boolean visible(Location from, Location to) {
        var delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        return length < .02 || SkillSpace.loadedBetween(from, to)
                && from.getWorld().rayTraceBlocks(from, delta.normalize(), length, FluidCollisionMode.NEVER, true) == null;
    }

    boolean preview(Player owner, String function, AimOverlay preview) {
        double range = switch (function) {
            case "mobarena:skills/ghast/tear" -> 24;
            case "mobarena:skills/ghast/feint" -> 18;
            case "mobarena:skills/slime/bank_shot" -> 12;
            default -> 0;
        };
        if (range == 0) return false;
        boolean bank = function.endsWith("/bank_shot");
        Location eye = owner.getEyeLocation();
        Vector dir = eye.getDirection();
        for (int leg = 0; leg < (bank ? 2 : 1); leg++) {
            Location end = SkillSpace.loadedEnd(eye, dir, range);
            double distance = eye.distance(end);
            if (distance < .01) break;
            var hit = eye.getWorld().rayTrace(eye, dir, distance, FluidCollisionMode.NEVER, true,
                    bank ? .28 : .5, e -> foe(owner, e));
            Location stop = hit == null ? end : hit.getHitPosition().toLocation(eye.getWorld());
            preview.trace(eye, stop);
            preview.point(stop, hit != null);
            if (!bank || hit == null || hit.getHitBlockFace() == null) break;
            Vector normal = hit.getHitBlockFace().getDirection();
            dir = dir.subtract(normal.clone().multiply(2 * dir.dot(normal))).normalize();
            eye = stop.add(normal.multiply(.06));
            range = 8;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void swing(PlayerArmSwingEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || fields.isEmpty()) return;
        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) return;
        if (!plugin.engine().canBasicAttack(player)) return;
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        Field selected = null;
        double nearest = 3.75;
        for (Entity nearby : player.getNearbyEntities(4.5, 4.5, 4.5)) {
            Field f = fields.get(nearby.getUniqueId());
            if (f == null || !f.kind.missile() || f.kind == Kind.BANK || f.redirected) continue;
            Player caster = Bukkit.getPlayer(f.controller);
            if (caster == null || !foe(caster, player)) continue;
            Vector to = f.pos.toVector().subtract(eye.toVector());
            double along = look.dot(to);
            if (along < 0 || along >= nearest || to.lengthSquared() - along * along > .8 * .8 || !visible(eye, f.pos)) continue;
            nearest = along;
            selected = f;
        }
        if (selected == null) return;
        Field shot = selected;
        if (shot.kind == Kind.FEINT) {
            Player owner = Bukkit.getPlayer(shot.controller);
            if (owner != null) {
                // The player may swing from outside the normal splash radius. The feint snaps to the hitter.
                shot.pos = player.getEyeLocation();
                shot.fooled = true;
                burst(shot, owner, 1);
            }
            discard(shot);
            return;
        }
        shot.controller = player.getUniqueId();
        shot.heading = look;
        shot.remaining = 24;
        shot.age = Math.max(shot.age, 6);
        shot.redirected = true;
        shot.pos.getWorld().playSound(shot.pos, Sound.BLOCK_ANVIL_LAND, .5f, 1.75f);
    }

    private void step(Field f, Player owner) {
        if (f.kind != Kind.PAD && f.age < 12) return;
        var world = f.pos.getWorld();
        boolean pad = f.kind == Kind.PAD;
        var contacts = world.getNearbyPlayers(f.pos, pad ? 1.0 : .85, .9, pad ? 1.0 : .85,
                player -> !player.isDead() && (player.getGameMode() == GameMode.ADVENTURE
                        || player.getGameMode() == GameMode.SURVIVAL) && owner.canSee(player)
                        && visible(f.pos.clone().add(0,.22,0), player.getLocation().add(0,.3,0)));
        if (pad) {
            for (Player p : contacts) {
                if (p.isSneaking() || f.age - f.lastBounce.getOrDefault(p.getUniqueId(), -40) < 30) continue;
                f.lastBounce.put(p.getUniqueId(), f.age);
                p.setFallDistance(0);
                p.setVelocity(SkillSpace.heading(p).multiply(.25).setY(.85));
                world.playSound(f.pos, Sound.BLOCK_SLIME_BLOCK_FALL, .6f, 1.2f);
            }
        } else {
            // Opponents can deny the pickup even if the caster steps on it at the same time.
            boolean crushed = contacts.stream().anyMatch(p -> foe(owner, p));
            if (crushed || contacts.contains(owner)) {
                if (!crushed) plugin.combat().heal(owner, owner, f.power);
                world.spawnParticle(Particle.ITEM_SLIME, f.pos, 7, .22, .15, .22, .03);
                discard(f);
            }
        }
    }
}
