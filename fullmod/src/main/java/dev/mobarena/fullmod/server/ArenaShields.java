package dev.mobarena.fullmod.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Typed shields never share vanilla absorption, which cannot distinguish damage kinds. */
final class ArenaShields {
    enum Type {
        UNIVERSAL("universal", "#F2F2EF"), MAGIC("magic", "#A575F3"), BLACK("black", "#15151B"),
        PHYSICAL("physical", "#E98736"), SPELL("spell", "#63D2D8"), PROJECTILE("projectile", "#78B4D8");
        final String key, color;
        Type(String key, String color) { this.key = key; this.color = color; }
        static Type parse(String key) {
            for (Type type : values()) if (type.key.equals(key)) return type;
            throw new IllegalArgumentException("Unknown shield type: " + key);
        }
        boolean capacity() { return this != SPELL && this != PROJECTILE; }
        boolean matches(String kind, boolean spell, boolean projectile) {
            return switch (this) {
                case UNIVERSAL -> true;
                case MAGIC, BLACK -> kind.equals("magic");
                case PHYSICAL -> kind.equals("physical");
                case SPELL -> spell;
                case PROJECTILE -> projectile;
            };
        }
    }

    static final class Layer {
        final ServerPlayer source;
        final String id, key, group, hero, skill, name;
        final Type type;
        final boolean projectileOnly;
        final long born, until;
        final double maximum, decay;
        double amount, reserved;
        int charges, reservedCharges;
        boolean absorptionNotified;
        Layer(ServerPlayer source, String id, String key, String group, String hero, String skill, String name, Type type,
              double amount, int duration, double decay, int charges, long now, boolean projectileOnly) {
            this.source = source; this.id = id; this.key = key; this.group = group; this.hero = hero; this.skill = skill;
            this.name = name; this.type = type; this.amount = this.maximum = amount;
            this.born = now; this.until = duration > 0 ? now + duration : Long.MAX_VALUE;
            this.decay = decay; this.charges = charges; this.projectileOnly = projectileOnly;
        }
        boolean live(long now) { return until > now && (type.capacity() ? amount > 0 && charges != 0 : charges > 0); }
    }

    private record Debit(Layer shield, double amount, int charges) {}
    static final class Hit implements AutoCloseable {
        private final LivingEntity target;
        private final List<Debit> debits;
        private final double remaining, absorbed;
        private final boolean blocked;
        private boolean closed, committed;
        Hit(LivingEntity target, List<Debit> debits, double remaining, double absorbed, boolean blocked) {
            this.target = target; this.debits = debits; this.remaining = remaining;
            this.absorbed = absorbed; this.blocked = blocked;
        }
        double remaining() { return remaining; }
        double absorbed() { return absorbed; }
        boolean blocked() { return blocked; }
        void commit() {
            if (closed) return;
            for (Debit debit : debits) {
                debit.shield.amount = Math.max(0, debit.shield.amount - debit.amount);
                if (debit.charges > 0) debit.shield.charges = Math.max(0, debit.shield.charges - debit.charges);
            }
            committed = true;
            close();
            clean(target, ArenaServer.now());
        }
        void notifyAbsorption(LivingEntity attacker) {
            if (!committed || debits.isEmpty() || !(target instanceof ServerPlayer owner) || !owner.isAlive()
                    || !ArenaServer.hostilePair(owner, attacker)) return;
            var combat = ArenaServer.combat(owner);
            if (combat == null) return;
            for (Debit debit : debits) {
                Layer layer = debit.shield;
                if (debit.amount <= 0 || layer.key.isEmpty() || layer.source != owner || !layer.hero.equals(combat.heroId)
                        || layer.absorptionNotified) continue;
                layer.absorptionNotified = true;
                combat.skills().shieldAbsorbed(layer.key, attacker, ArenaServer.now());
            }
        }
        @Override public void close() {
            if (closed) return;
            closed = true;
            for (Debit debit : debits) {
                debit.shield.reserved = Math.max(0, debit.shield.reserved - debit.amount);
                debit.shield.reservedCharges = Math.max(0, debit.shield.reservedCharges - debit.charges);
            }
        }
    }

    private static final Map<LivingEntity, List<Layer>> SHIELDS = new HashMap<>();
    private static long sequence;
    private ArenaShields() {}

    static boolean add(ServerPlayer source, LivingEntity target, double amount, int duration, String mode,
                       double decay, int charges, long now, String skill, String key, String typeKey,
                       String stackPolicy, boolean passive, String name, boolean projectileOnly) {
        if (!target.isAlive() || !source.isAlive() || target.level() != source.level()
                || !Double.isFinite(amount) || amount < 0) return false;
        Type type = Type.parse(typeKey);
        if (type.capacity() && amount <= 0) return false;
        if (SHIELDS.size() >= 1024 && !SHIELDS.containsKey(target)) return false;
        clean(target, now);
        var layers = SHIELDS.computeIfAbsent(target, ignored -> new ArrayList<>());
        String hero = ArenaServer.heroId(source), group = (key.isEmpty() ? "skill/" + hero + "/" + skill : "key/" + key) + "/" + type.key;
        if (passive || !stackPolicy.equals("add")) layers.removeIf(shield -> shield.group.equals(group));
        if (layers.size() >= 32) return false;
        int lifetime = mode.equals("timed") || duration > 0 ? Math.max(1, duration) : 0;
        layers.add(new Layer(source, "shield_" + ++sequence, key, group, hero, skill, name, type, amount, lifetime,
                Math.max(0, decay), !type.capacity() || mode.equals("charges") ? Math.max(1, charges) : -1, now, projectileOnly));
        return true;
    }

    static Hit plan(LivingEntity target, double amount, String kind, boolean spell, boolean projectile, boolean ignore) {
        if (ignore || amount <= 0) return new Hit(target, List.of(), Math.max(0, amount), 0, false);
        clean(target, ArenaServer.now());
        var layers = new ArrayList<>(SHIELDS.getOrDefault(target, List.of()));
        // Hit-blocking shields consume one charge before any capacity shield is spent.
        layers.sort(Comparator.<Layer, Boolean>comparing(layer -> layer.type.capacity()).thenComparingLong(layer -> layer.until));
        var debits = new ArrayList<Debit>();
        double remaining = amount;
        boolean blocked = false;
        for (Layer layer : layers) {
            if (layer.projectileOnly && !projectile || !layer.type.matches(kind, spell, projectile)) continue;
            if (!layer.type.capacity()) {
                if (layer.charges - layer.reservedCharges <= 0) continue;
                layer.reservedCharges++;
                debits.add(new Debit(layer, 0, 1));
                remaining = 0; blocked = true; break;
            }
            double take = Math.min(remaining, Math.max(0, layer.amount - layer.reserved));
            if (take <= 0 || layer.charges == 0 || layer.charges > 0 && layer.charges - layer.reservedCharges <= 0) continue;
            int charge = layer.charges > 0 ? 1 : 0;
            layer.reserved += take; layer.reservedCharges += charge;
            debits.add(new Debit(layer, take, charge));
            remaining -= take;
            if (remaining <= 0) break;
        }
        return new Hit(target, List.copyOf(debits), remaining, amount - remaining, blocked);
    }

    static boolean block(LivingEntity target, Type type) {
        clean(target, ArenaServer.now());
        for (Layer layer : SHIELDS.getOrDefault(target, List.of())) {
            if (layer.type == type && layer.charges - layer.reservedCharges > 0) {
                layer.charges--;
                clean(target, ArenaServer.now());
                return true;
            }
        }
        return false;
    }
    static boolean controlImmune(LivingEntity target) {
        return layers(target).stream().anyMatch(layer -> layer.type == Type.BLACK && layer.amount > layer.reserved
                && (layer.charges < 0 || layer.charges > layer.reservedCharges));
    }
    static List<Layer> layers(LivingEntity target) {
        clean(target, ArenaServer.now());
        return List.copyOf(SHIELDS.getOrDefault(target, List.of()));
    }
    static double amount(LivingEntity target) {
        return layers(target).stream().filter(layer -> layer.type.capacity()).mapToDouble(layer -> layer.amount).sum();
    }
    static boolean breakShield(LivingEntity target, double amount) {
        var layers = layers(target);
        if (layers.isEmpty()) return false;
        double left = amount > 0 ? amount : Double.POSITIVE_INFINITY;
        for (Layer layer : layers) {
            if (!layer.type.capacity()) { layer.charges = 0; continue; }
            double taken = Math.min(left, Math.max(0, layer.amount - layer.reserved));
            layer.amount -= taken; left -= taken;
        }
        clean(target, ArenaServer.now());
        return true;
    }
    private static void clean(LivingEntity target, long now) {
        var layers = SHIELDS.get(target);
        if (layers == null) return;
        layers.removeIf(layer -> !layer.live(now));
        if (layers.isEmpty()) SHIELDS.remove(target);
    }
    static void tick(long now) {
        for (LivingEntity target : List.copyOf(SHIELDS.keySet())) {
            if (!target.isAlive() || target.isRemoved()) { clear(target); continue; }
            if (now % 20 == 0) for (Layer layer : SHIELDS.get(target))
                layer.amount = Math.max(0, layer.amount - layer.decay);
            clean(target, now);
        }
    }
    static void clearSource(ServerPlayer source) {
        for (LivingEntity target : List.copyOf(SHIELDS.keySet())) {
            SHIELDS.get(target).removeIf(layer -> layer.source == source);
            clean(target, ArenaServer.now());
        }
    }
    static void clear(LivingEntity target) { SHIELDS.remove(target); }
    static void reset() { SHIELDS.clear(); }
}
