package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The public Crown Court, permanently built in the overworld. Players arrive facing north. */
public final class HubTerrain implements AutoCloseable {
    private static final int CENTER = 4096, ALTITUDE = 224, HALF = 80;
    private final HubBuilder site;

    public HubTerrain(ServerLevel level) {
        site = new HubBuilder(level, "水晶王城", CENTER, ALTITUDE, CENTER, HALF, -18, 77, CrownCourt::paint);
    }

    static Vec3 point(int x, int y, int z) {
        return new Vec3(CENTER + x + .5, ALTITUDE + y, CENTER + z + .5);
    }

    public static Vec3 spawn() { return point(0, 0, 0); }

    public static boolean inside(Vec3 pos) {
        return Math.abs(pos.x - CENTER - .5) <= HALF + .5 && Math.abs(pos.z - CENTER - .5) <= HALF + .5
                && pos.y >= ALTITUDE - 18 && pos.y <= ALTITUDE + 90;
    }

    public static Vec3 gate(String key) {
        return switch (key) {
            case "battle" -> point(0, 5, -40);
            case "training" -> point(-25, 3, -27);
            case "parkour" -> point(25, 3, -27);
            case "shop" -> point(-37, 0, 0);
            case "social" -> point(37, 0, 0);
            default -> spawn();
        };
    }

    public void tick() { site.tick(); }
    public boolean ready() { return site.ready(); }
    public int progress() { return site.progress(); }
    public String error() { return site.error(); }
    @Override public void close() { site.close(); }
}
