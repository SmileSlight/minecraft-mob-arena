package dev.mobarena.combat.engine.geometry;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.actor.ActorId;
import dev.mobarena.combat.api.geometry.Aabb;
import dev.mobarena.combat.api.geometry.CollisionSpace;
import dev.mobarena.combat.api.geometry.ProjectileHit;
import dev.mobarena.combat.api.geometry.ProjectileSpec;
import dev.mobarena.combat.api.geometry.TargetBox;
import dev.mobarena.combat.api.geometry.Vec3;
import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.combat.api.scope.ScopeLease;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Objects;
import java.util.function.Consumer;

public final class VirtualProjectile implements Registration {
    private record Contact(TargetBox target, double fraction) {}
    private final MainThreadGuard guard;
    private final ProjectileSpec spec;
    private final Consumer<ProjectileHit> contactHandler;
    private final ScopeLease lease;
    private final HashSet<ActorId> hit = new HashSet<>();
    private Registration ownership = Registration.EMPTY;
    private final long startTick;
    private long lastTick;
    private Vec3 position;
    private Vec3 velocity;
    private double travelled;
    private boolean active = true;

    public VirtualProjectile(MainThreadGuard guard, ProjectileSpec spec, long startTick,
                              LifecycleScope scope, Consumer<ProjectileHit> contactHandler) {
        this.guard = Objects.requireNonNull(guard, "guard");
        this.spec = Objects.requireNonNull(spec, "spec");
        this.contactHandler = Objects.requireNonNull(contactHandler, "contactHandler");
        if (startTick < 0) throw new IllegalArgumentException("Negative projectile start tick");
        this.startTick = startTick; lastTick = startTick;
        position = spec.origin(); velocity = spec.velocity();
        lease = scope.lease(); ownership = scope.onClose(this);
    }

    public Vec3 position() { guard.check(); return position; }
    public boolean active() { guard.check(); return active && lease.valid(); }

    public void step(long tick, CollisionSpace world) {
        guard.check();
        Objects.requireNonNull(world, "world");
        if (!active()) { close(); return; }
        if (tick != lastTick + 1) throw new IllegalArgumentException("Projectile must advance one consecutive tick at a time");
        lastTick = tick;
        if (tick - startTick > spec.lifetimeTicks()) { close(); return; }
        Vec3 from = position;
        double length = velocity.length(), remaining = Math.max(0, spec.maxRange() - travelled);
        Vec3 to = from.add(length > remaining ? velocity.multiply(remaining / length) : velocity);
        double segmentLength = to.subtract(from).length();
        double wall = world.blockFraction(spec.worldId(), from, to, spec.radius());
        if (Double.isNaN(wall) || wall < 0) throw new IllegalStateException("Invalid block sweep result");
        var contacts = new ArrayList<Contact>();
        int scanned = 0;
        for (TargetBox target : world.targets(spec.worldId(), Aabb.aroundSegment(from, to, spec.radius()))) {
            if (++scanned > 4096) throw new IllegalStateException("Projectile broad phase exceeded 4096 targets");
            if (hit.contains(target.actor()) || !target.lease().valid()) continue;
            var fraction = SweptAabb.intersectionFraction(from, to, target.bounds(), spec.radius());
            if (fraction.isPresent() && fraction.getAsDouble() < wall) contacts.add(new Contact(target, fraction.getAsDouble()));
        }
        contacts.sort(Comparator.comparingDouble(Contact::fraction).thenComparing(c -> c.target.actor().value()));
        for (Contact contact : contacts) {
            if (!active() || !contact.target.lease().valid() || hit.contains(contact.target.actor())) continue;
            position = from.lerp(to, contact.fraction);
            hit.add(contact.target.actor());
            try { contactHandler.accept(new ProjectileHit(contact.target.actor(), position, contact.fraction, tick)); }
            catch (RuntimeException failure) { close(); throw failure; }
            if (hit.size() >= spec.maxHits()) { travelled += segmentLength * contact.fraction; close(); return; }
        }
        if (!active()) { close(); return; }
        if (wall <= 1) {
            position = from.lerp(to, wall); travelled += segmentLength * wall; close(); return;
        }
        position = to; travelled += segmentLength;
        velocity = velocity.add(new Vec3(0, -spec.gravity(), 0));
        if (travelled >= spec.maxRange() || tick - startTick >= spec.lifetimeTicks()) close();
    }

    @Override public void close() {
        guard.check();
        if (!active) return;
        active = false;
        ownership.close();
    }
}
