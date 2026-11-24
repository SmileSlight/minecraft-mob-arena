package dev.mobarena.platform.display;

import dev.mobarena.combat.api.MainThreadGuard;
import dev.mobarena.combat.engine.scope.DefaultLifecycleScope;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;

/** Only Bukkit interfaces are proxied. No server, NMS, ProtocolLib manager or world is started. */
final class DisplayFixture implements AutoCloseable {
    final World world = world();
    final World otherWorld = world();
    final Map<UUID, Person> people = new HashMap<>();
    final Transport transport = new Transport();
    final List<RuntimeException> failures = new ArrayList<>();
    final MainThreadGuard guard = () -> {};
    final DefaultLifecycleScope scope = new DefaultLifecycleScope("fixture", guard);
    final PacketDisplayRenderer renderer = new PacketDisplayRenderer(transport,
            new ViewerIndex(() -> people.values().stream().map(p -> p.player).toList(),
                    id -> people.containsKey(id) ? people.get(id).player : null,
                    id -> people.containsKey(id) ? people.get(id).player : null,
                    id -> world.getUID().equals(id) ? world : otherWorld.getUID().equals(id) ? otherWorld : null),
            guard::check, failures::add);

    Person person(double x) {
        var person = new Person(new Location(world, x, 64, 0));
        people.put(person.id, person);
        return person;
    }

    PacketDisplayRenderer.Handle label(Person observer) {
        return renderer.text(scope, new Location(world, 0, 64, 0), Component.text("health"),
                PacketDisplayRenderer.Audience.privateTo(observer.player));
    }

    static World world() {
        UUID id = UUID.randomUUID();
        return proxy(World.class, (self, method, args) -> switch (method.getName()) {
            case "getUID" -> id;
            case "getName", "toString" -> "fixture-" + id;
            case "spawn", "spawnEntity", "addEntity", "getEntities", "getEntitiesByClass" ->
                    throw new AssertionError("Packet rendering must never allocate or scan world entities");
            default -> objectOrDefault(self, method, args);
        });
    }

    static final class Person implements InvocationHandler {
        final UUID id = UUID.randomUUID();
        final Player player = proxy(Player.class, this);
        final List<String> sounds = new ArrayList<>();
        Location at;
        boolean online = true, valid = true, dead, invisible, canSee = true;

        Person(Location at) { this.at = at; }

        @Override public Object invoke(Object self, Method method, Object[] args) {
            return switch (method.getName()) {
                case "getUniqueId" -> id;
                case "getEntityId" -> id.hashCode() & Integer.MAX_VALUE;
                case "getName", "toString" -> "person-" + id;
                case "getLocation", "getEyeLocation" -> at.clone();
                case "getWorld" -> at.getWorld();
                case "isOnline" -> online;
                case "isValid" -> valid;
                case "isDead" -> dead;
                case "isInvisible" -> invisible;
                case "canSee" -> canSee;
                case "getBoundingBox" -> new BoundingBox(at.getX() - .3, at.getY(), at.getZ() - .3,
                        at.getX() + .3, at.getY() + 1.8, at.getZ() + .3);
                case "playSound" -> { sounds.add(String.valueOf(args[1])); yield null; }
                default -> objectOrDefault(self, method, args);
            };
        }
    }

    record Event(UUID viewer, String type, int id, DisplaySnapshot snapshot, DisplaySnapshot previous) {}

    static final class Transport implements DisplayTransport {
        final AtomicInteger ids = new AtomicInteger();
        final List<Event> events = new ArrayList<>();
        BiConsumer<String, DisplaySnapshot> callback = (type, snapshot) -> {};

        @Override public int nextEntityId() { return EntityIds.allocate(ids); }
        @Override public void spawn(Player viewer, DisplaySnapshot display) { event(viewer, "spawn", display, null); }
        @Override public void metadata(Player viewer, DisplaySnapshot display, DisplaySnapshot previous) {
            event(viewer, "metadata", display, previous);
        }
        @Override public void move(Player viewer, DisplaySnapshot display) { event(viewer, "move", display, null); }
        @Override public void destroy(Player viewer, int id) {
            events.add(new Event(viewer.getUniqueId(), "destroy", id, null, null));
            callback.accept("destroy", null);
        }

        private void event(Player viewer, String type, DisplaySnapshot display, DisplaySnapshot previous) {
            events.add(new Event(viewer.getUniqueId(), type, display.entityId(), display, previous));
            callback.accept(type, display);
        }

        List<String> types() { return events.stream().map(Event::type).toList(); }
        List<Event> forViewer(Person person) { return events.stream().filter(e -> e.viewer().equals(person.id)).toList(); }
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler);
    }

    private static Object objectOrDefault(Object self, Method method, Object[] args) {
        if (method.getName().equals("equals")) return self == args[0];
        if (method.getName().equals("hashCode")) return System.identityHashCode(self);
        Class<?> result = method.getReturnType();
        if (result == boolean.class) return false;
        if (result == int.class) return 0;
        if (result == long.class) return 0L;
        if (result == double.class) return 0d;
        if (result == float.class) return 0f;
        if (result == byte.class) return (byte) 0;
        if (result == short.class) return (short) 0;
        if (result == char.class) return (char) 0;
        return null;
    }

    @Override public void close() { scope.close(); renderer.close(); }
}
