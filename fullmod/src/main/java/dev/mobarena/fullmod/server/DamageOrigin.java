package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Scoped origin of a virtual projectile contact, including nested damage reactions. */
final class DamageOrigin implements AutoCloseable {
    private record Contact(ServerPlayer source, Vec3 position) {}
    private static final ThreadLocal<Contact> CURRENT = new ThreadLocal<>();
    private final Contact before;
    private DamageOrigin(ServerPlayer source, Vec3 at) {
        before = CURRENT.get(); CURRENT.set(new Contact(source, at));
    }
    static DamageOrigin at(ServerPlayer source, Vec3 at) { return new DamageOrigin(source, at); }
    static Vec3 of(ServerPlayer source) {
        var current = CURRENT.get();
        return current != null && current.source == source ? current.position : source.position();
    }
    @Override public void close() { if (before == null) CURRENT.remove(); else CURRENT.set(before); }
}
