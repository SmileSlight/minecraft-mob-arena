package dev.mobarena.core;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Loaded, collision-checked destinations. No temporary entity, terrain mutation or chunk ticket. */
final class PhaseSteps {
    private record Anchor(Location feet, long until) {}

    private final Map<UUID, Anchor> anchors = new HashMap<>();
    private static final Set<Material> UNSAFE = Set.of(Material.LAVA, Material.FIRE,
            Material.SOUL_FIRE, Material.MAGMA_BLOCK, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
            Material.CACTUS, Material.POWDER_SNOW, Material.SWEET_BERRY_BUSH);

    Location destination(Player player, String mode, double reach, long tick) {
        Location start = player.getLocation();
        if (mode.equals("return")) {
            var anchor = anchors.get(player.getUniqueId());
            if (anchor == null) return null;
            if (tick >= anchor.until() || anchor.feet().getWorld() != player.getWorld()) {
                clear(player.getUniqueId());
                return null;
            }
            if (start.distanceSquared(anchor.feet()) > 32 * 32) return null;
            return safe(player, anchor.feet()) ? anchor.feet().clone() : null;
        }
        if (reach < 1) return null;
        Vector heading = SkillSpace.heading(player);
        Location probe = start.clone().add(0, .9, 0);
        double distance = Math.min(32, reach);
        // Clip before any unloaded chunk. The ray itself never asks the server to load terrain.
        while (distance >= 1 && !SkillSpace.loadedBetween(probe, probe.clone().add(heading.clone().multiply(distance))))
            distance -= .5;
        if (distance < 1) return null;
        var block = player.getWorld().rayTraceBlocks(probe, heading, distance, FluidCollisionMode.NEVER, true);
        if (block != null)
            distance = Math.min(distance, block.getHitPosition().distance(probe.toVector()) - player.getWidth() / 2 - .05);
        for (double d = distance; d >= 1; d -= .5) {
            Location landing = ground(player, start.clone().add(heading.clone().multiply(d)));
            if (landing != null) return landing;
        }
        return null;
    }

    Location behind(Player player, LivingEntity target) {
        if (target == null || target.getWorld() != player.getWorld() || target.isDead() || !player.hasLineOfSight(target))
            return null;
        var start = target.getLocation();
        var back = SkillSpace.heading(target).multiply(-1);
        var guess = start.clone().add(back.clone().multiply(1.5));
        if (!SkillSpace.loadedBetween(start, guess)
                || target.getWorld().rayTraceBlocks(start.clone().add(0, .8, 0), back, 1.5,
                        FluidCollisionMode.NEVER, true) != null) return null;
        var landing = ground(player, guess);
        if (landing != null) landing.setDirection(SkillSpace.heading(target));
        return landing;
    }

    boolean blink(Player player, Model.Effect effect, double reach, long tick, BooleanSupplier stillValid) {
        if (!stillValid.getAsBoolean()) return false;
        var from = player.getLocation();
        if (effect.key().equals("depart") && !safe(player, from)) return false;
        var to = destination(player, effect.key(), reach, tick);
        // Teleport callbacks may clear the owner or reset the original skill chain.
        if (!move(player, to) || !stillValid.getAsBoolean()) return false;
        if (effect.key().equals("depart")) anchors.put(player.getUniqueId(), new Anchor(from, tick + effect.duration()));
        if (effect.key().equals("return")) clear(player.getUniqueId());
        return true;
    }

    static boolean move(Player player, Location destination) {
        if (destination == null || player.isInsideVehicle() || player.isDead()) return false;
        Location origin = player.getLocation();
        if (!player.teleport(destination, PlayerTeleportEvent.TeleportCause.PLUGIN)
                || player.getWorld() != destination.getWorld()
                || player.getLocation().distanceSquared(destination) > .25) return false;
        player.setFallDistance(0);
        for (Location feet : new Location[]{origin, destination}) {
            feet.getWorld().spawnParticle(Particle.PORTAL, feet.clone().add(0, .9, 0), 14, .27, .42, .27, .12);
        }
        return true;
    }

    private static Location ground(Player player, Location guess) {
        Location probe = guess.clone().add(0, 1.1, 0);
        if (!loadedFootprint(player, guess) || probe.getY() >= guess.getWorld().getMaxHeight()) return null;
        var hit = guess.getWorld().rayTraceBlocks(probe, new Vector(0,-1,0), 3.2, FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlockFace() != BlockFace.UP) return null;
        Location landing = guess.clone();
        landing.setY(hit.getHitPosition().getY() + .001);
        return safe(player, landing) ? landing : null;
    }

    private static boolean loadedFootprint(Player player, Location feet) {
        double radius = player.getWidth() / 2 + .01;
        var a = feet.clone().subtract(radius, 0, radius);
        var b = feet.clone().add(radius, 0, radius);
        return SkillSpace.loadedBetween(a, b) && feet.getWorld().getWorldBorder().isInside(a)
                && feet.getWorld().getWorldBorder().isInside(b);
    }

    private static boolean safe(Player player, Location feet) {
        if (!loadedFootprint(player, feet) || feet.getY() < feet.getWorld().getMinHeight()
                || feet.getY() + player.getHeight() >= feet.getWorld().getMaxHeight()
                || player.collidesAt(feet)) return false;
        var ground = feet.clone().add(0,.06,0);
        var floor = feet.getWorld().rayTraceBlocks(ground, new Vector(0,-1,0), .13,
                FluidCollisionMode.NEVER, true);
        if (floor == null || floor.getHitBlockFace() != BlockFace.UP || floor.getHitBlock() == null
                || UNSAFE.contains(floor.getHitBlock().getType())) return false;
        for (double y : new double[]{.04, Math.max(.05, player.getHeight() - .1)}) {
            var body = feet.clone().add(0, y, 0).getBlock();
            if (body.isLiquid() || UNSAFE.contains(body.getType())) return false;
        }
        return true;
    }

    void clear(UUID player) { anchors.remove(player); }
    void reset() { anchors.clear(); }
}
