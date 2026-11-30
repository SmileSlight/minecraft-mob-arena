package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.FeedbackPackets;
import dev.mobarena.fullmod.engine.EngineClock;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Typed shields never share vanilla absorption, which cannot distinguish damage kinds. */
final class ArenaShields {
    enum Type {
        UNIVERSAL("universal", "#F2F2EF"), MAGIC("magic", "#A575F3"), BLACK("black", "#15151B"),
        PHYSICAL("physical", "#E98736"), SPELL("spell", "#F3D698"), PROJECTILE("projectile", "#78B4D8"),
        PHYSICAL_BLOCK("physical_block", "#E98736"), DAMAGE_BLOCK("damage_block", "#C5D2CF");
        final String key, color;
        Type(String key, String color) { this.key = key; this.color = color; }
        static Type parse(String key) {
            for (Type type : values()) if (type.key.equals(key)) return type;
            throw new IllegalArgumentException("Unknown shield type: " + key);
        }
        boolean capacity() { return this != SPELL && this != PROJECTILE && this != PHYSICAL_BLOCK && this != DAMAGE_BLOCK; }
        String feedbackKey() { return this == PHYSICAL_BLOCK ? PHYSICAL.key : this == DAMAGE_BLOCK ? UNIVERSAL.key : key; }
        boolean matches(String kind, boolean spell, boolean projectile) {
            return switch (this) {
                case UNIVERSAL, DAMAGE_BLOCK -> true;
                case MAGIC, BLACK -> kind.equals("magic");
                case PHYSICAL, PHYSICAL_BLOCK -> kind.equals("physical");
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
    private record Resolution(Type type, double absorbed, boolean broken, boolean blocked) {}
    static final class Hit implements AutoCloseable {
        private final LivingEntity target;
        private final List<Debit> debits;
        private final double remaining, absorbed;
        private final boolean blocked;
        private final boolean ravagerBlock, riderFrontGuard;
        private final float healthBefore;
        private final List<Resolution> resolutions = new ArrayList<>();
        private boolean closed, committed, feedbackSent, roleEventsSent;
        Hit(LivingEntity target, List<Debit> debits, double remaining, double absorbed, boolean blocked) {
            this(target, debits, remaining, absorbed, blocked, false, false);
        }
        Hit(LivingEntity target, List<Debit> debits, double remaining, double absorbed, boolean blocked,
            boolean ravagerBlock, boolean riderFrontGuard) {
            this.target = target; this.debits = debits; this.remaining = remaining;
            this.absorbed = absorbed; this.blocked = blocked;
            this.ravagerBlock = ravagerBlock; this.riderFrontGuard = riderFrontGuard;
            this.healthBefore = target.getHealth();
        }
        double remaining() { return remaining; }
        double absorbed() { return absorbed; }
        boolean blocked() { return blocked; }
        void commit() {
            if (closed) return;
            for (Debit debit : debits) {
                debit.shield.amount = Math.max(0, debit.shield.amount - debit.amount);
                if (debit.charges > 0) debit.shield.charges = Math.max(0, debit.shield.charges - debit.charges);
                Layer layer = debit.shield;
                resolutions.add(new Resolution(layer.type, layer.type.capacity() ? debit.amount : absorbed,
                        !layer.live(ArenaServer.now()), !layer.type.capacity()));
            }
            if (ravagerBlock && target instanceof ServerPlayer owner)
                ArenaStatuses.consumeStacksFrom(owner, target, RAVAGER_GUARD, 1);
            committed = true;
            close();
            clean(target, ArenaServer.now());
        }
        void feedback(LivingEntity attacker) {
            if (committed && !feedbackSent) {
                feedbackSent = true;
                for (Resolution result : resolutions)
                    ArenaHitFeedback.shield(attacker, target, result.type.feedbackKey(), result.absorbed, result.broken, result.blocked);
                if (ravagerBlock) ArenaHitFeedback.shield(attacker, target, "projectile", absorbed,
                        ArenaStatuses.stacks(target, RAVAGER_GUARD) == 0, true);
            }
        }
        void notifyAbsorption(LivingEntity attacker) {
            feedback(attacker);
            if (!committed || !(target instanceof ServerPlayer owner) || !owner.isAlive()
                    || !ArenaServer.hostilePair(owner, attacker)) return;
            var combat = ArenaServer.combat(owner);
            if (combat == null) return;
            if (!roleEventsSent) {
                roleEventsSent = true;
                if (ravagerBlock) combat.skills().roleE().onProjectileBlocked(attacker, ArenaServer.now());
                if (riderFrontGuard && target.getHealth() < healthBefore)
                    combat.skills().roleE().onFrontDamage(attacker, ArenaServer.now());
            }
            for (Debit debit : debits) {
                Layer layer = debit.shield;
                boolean successfulBlock = (layer.type == Type.PHYSICAL_BLOCK || layer.type == Type.DAMAGE_BLOCK) && debit.charges > 0;
                if (debit.amount <= 0 && !successfulBlock || layer.key.isEmpty() || layer.source != owner || !layer.hero.equals(combat.heroId)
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
            if (ravagerBlock) {
                int left = FRONT_PROJECTILE_RESERVED.getOrDefault(target, 0) - 1;
                if (left <= 0) FRONT_PROJECTILE_RESERVED.remove(target);
                else FRONT_PROJECTILE_RESERVED.put(target, left);
            }
        }
    }

    private static final Map<LivingEntity, List<Layer>> SHIELDS = new HashMap<>();
    private static final String RAVAGER_GUARD = "ravager_projectile_guard_v8";
    private static final String RIDER_GUARD = "skeleton_horse_rider_front_guard_v8";
    private static final Map<LivingEntity, Integer> FRONT_PROJECTILE_RESERVED = new HashMap<>();
    private static final Map<LivingEntity, EnumMap<Type, Long>> VISIBLE = new HashMap<>();
    private record Style(Type type, String hero) {}
    private static final Map<LivingEntity, Map<Style, Long>> STYLES = new HashMap<>();
    private static final Type[] TYPES = Type.values();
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
        prune(target, now);
        var layers = SHIELDS.computeIfAbsent(target, ignored -> new ArrayList<>());
        String hero = ArenaServer.heroId(source), group = (key.isEmpty() ? "skill/" + hero + "/" + skill : "key/" + key) + "/" + type.key;
        if (passive || !stackPolicy.equals("add")) layers.removeIf(shield -> shield.group.equals(group));
        if (layers.size() >= 32) return false;
        int lifetime = mode.equals("timed") || duration > 0 ? Math.max(1, EngineClock.legacyTicksToEngine(duration)) : 0;
        layers.add(new Layer(source, "shield_" + ++sequence, key, group, hero, skill, name, type, amount, lifetime,
                Math.max(0, decay), !type.capacity() || mode.equals("charges") ? Math.max(1, charges) : -1, now, projectileOnly));
        present(target, now);
        return true;
    }

    static Hit plan(LivingEntity target, double amount, String kind, boolean spell, boolean projectile, boolean ignore) {
        return plan(target, amount, kind, spell, projectile, ignore, null, null);
    }
    static Hit plan(LivingEntity target, double amount, String kind, boolean spell, boolean projectile, boolean ignore,
                    LivingEntity attacker, Vec3 incomingOrigin) {
        if (ignore || amount <= 0) return new Hit(target, List.of(), Math.max(0, amount), 0, false);
        clean(target, ArenaServer.now());
        boolean front = fromFront(target, attacker, incomingOrigin);
        if (projectile && front && availableFrontProjectileBlock(target)) {
            FRONT_PROJECTILE_RESERVED.merge(target, 1, Integer::sum);
            return new Hit(target, List.of(), 0, amount, true, true, false);
        }
        boolean riderGuard = front && target instanceof ServerPlayer owner && ArenaServer.heroId(owner).equals("skeleton_horse_rider")
                && ArenaStatuses.hasFrom(target, RIDER_GUARD, owner);
        double afterGuard = riderGuard ? amount * (1 - Math.clamp(ArenaStatuses.powerOf(target, RIDER_GUARD), 0, .95)) : amount;
        var layers = new ArrayList<>(SHIELDS.getOrDefault(target, List.of()));
        // Hit-blocking shields consume one charge before any capacity shield is spent.
        layers.sort(Comparator.<Layer, Boolean>comparing(layer -> layer.type.capacity()).thenComparingLong(layer -> layer.until));
        var debits = new ArrayList<Debit>();
        double remaining = afterGuard;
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
        // Frontal damage reduction is not shield absorption and never creates a capacity bar.
        return new Hit(target, List.copyOf(debits), remaining, afterGuard - remaining, blocked, false, riderGuard);
    }

    private static boolean fromFront(LivingEntity target, LivingEntity attacker, Vec3 incomingOrigin) {
        if (!(target instanceof ServerPlayer owner) || attacker == null || !ArenaServer.hostilePair(owner, attacker)) return false;
        Vec3 origin = incomingOrigin == null ? attacker.position() : incomingOrigin;
        Vec3 bearing = origin.subtract(target.position()).multiply(1, 0, 1);
        Vec3 facing = target.getLookAngle().multiply(1, 0, 1);
        return bearing.lengthSqr() > .000001 && facing.lengthSqr() > .000001 && facing.dot(bearing) >= 0;
    }

    private static boolean availableFrontProjectileBlock(LivingEntity target) {
        return target instanceof ServerPlayer owner && ArenaServer.heroId(owner).equals("ravager")
                && ArenaStatuses.stacksFrom(owner, target, RAVAGER_GUARD) > FRONT_PROJECTILE_RESERVED.getOrDefault(target, 0);
    }

    /** Called only at a real projectile contact after its target/occlusion checks. */
    static boolean blockProjectile(LivingEntity attacker, LivingEntity target, Vec3 incomingOrigin) {
        if (fromFront(target, attacker, incomingOrigin) && availableFrontProjectileBlock(target)
                && target instanceof ServerPlayer owner && ArenaStatuses.consumeStacksFrom(owner, target, RAVAGER_GUARD, 1)) {
            ArenaHitFeedback.shield(attacker, target, "projectile", 0, ArenaStatuses.stacks(target, RAVAGER_GUARD) == 0, true);
            var combat = ArenaServer.combat(owner);
            if (combat != null) combat.skills().roleE().onProjectileBlocked(attacker, ArenaServer.now());
            return true;
        }
        return block(target, Type.PROJECTILE);
    }

    static boolean block(LivingEntity target, Type type) {
        clean(target, ArenaServer.now());
        for (Layer layer : SHIELDS.getOrDefault(target, List.of())) {
            if (layer.type == type && layer.charges - layer.reservedCharges > 0) {
                layer.charges--;
                ArenaHitFeedback.shield(null, target, type.key, 0, layer.charges == 0, true);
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
            if (!layer.type.capacity()) {
                layer.charges = 0;
                ArenaHitFeedback.shield(null, target, layer.type.key, 0, true, false);
                continue;
            }
            double taken = Math.min(left, Math.max(0, layer.amount - layer.reserved));
            layer.amount -= taken; left -= taken;
            if (taken > 0) ArenaHitFeedback.shield(null, target, layer.type.key, taken, layer.amount <= 0, false);
        }
        clean(target, ArenaServer.now());
        return true;
    }
    private static void clean(LivingEntity target, long now) {
        if (prune(target, now)) present(target, now);
    }
    private static boolean prune(LivingEntity target, long now) {
        var layers = SHIELDS.get(target);
        if (layers == null) return false;
        boolean changed = layers.removeIf(layer -> !layer.live(now));
        if (layers.isEmpty()) SHIELDS.remove(target);
        return changed;
    }
    static void replay(LivingEntity target, ServerPlayer viewer) {
        long now = ArenaServer.now();
        var layers = SHIELDS.getOrDefault(target, List.of());
        for (Type type : TYPES) {
            if (type == Type.PHYSICAL_BLOCK || type == Type.DAMAGE_BLOCK) continue;
            long until = latest(layers, type, now);
            if (until > now) send(viewer, visual(target, type, until, now));
        }
        for (var entry : styles(layers, now).entrySet()) send(viewer, styleVisual(target, entry.getKey(), entry.getValue(), now));
    }
    private static void present(LivingEntity target, long now) {
        var layers = SHIELDS.getOrDefault(target, List.of());
        if (layers.isEmpty() && !VISIBLE.containsKey(target) && !STYLES.containsKey(target)) return;
        var before = VISIBLE.computeIfAbsent(target, ignored -> new EnumMap<>(Type.class));
        for (Type type : TYPES) {
            if (type == Type.PHYSICAL_BLOCK || type == Type.DAMAGE_BLOCK) continue;
            long previous = before.getOrDefault(type, 0L), until = latest(layers, type, now);
            if (previous == until) continue;
            // Refreshing an aura's shield preserves its loop and only resynchronizes near expiry.
            if (until > previous && previous > now + EngineClock.legacyTicksToEngine(8) && until != Long.MAX_VALUE) continue;
            if (until > now) before.put(type, until);
            else before.remove(type);
            broadcast(target, visual(target, type, until, now));
        }
        if (before.isEmpty()) VISIBLE.remove(target);
        Map<Style, Long> previousStyles = STYLES.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        Map<Style, Long> currentStyles = styles(layers, now);
        for (Style style : List.copyOf(previousStyles.keySet())) if (!currentStyles.containsKey(style)) {
            broadcast(target, styleVisual(target, style, 0, now));
            previousStyles.remove(style);
        }
        for (var entry : currentStyles.entrySet()) {
            long previous = previousStyles.getOrDefault(entry.getKey(), 0L), until = entry.getValue();
            if (previous == until || until > previous && previous > now + EngineClock.legacyTicksToEngine(8) && until != Long.MAX_VALUE) continue;
            previousStyles.put(entry.getKey(), until);
            broadcast(target, styleVisual(target, entry.getKey(), until, now));
        }
        if (previousStyles.isEmpty()) STYLES.remove(target);
    }
    private static Map<Style, Long> styles(List<Layer> layers, long now) {
        Map<Style, Long> styles = new LinkedHashMap<>();
        // A parry has its own blade stance, never a generic capacity-shield shell.
        for (Layer layer : layers) if (layer.live(now) && !layer.hero.isEmpty()) {
            String sourceStyle = layer.hero.equals("bee") && layer.skill.equals("sting") ? "bee_sting" : layer.hero;
            Style style = new Style(layer.type, sourceStyle);
            if (styles.size() < 32 || styles.containsKey(style)) styles.merge(style, Math.min(layer.until, now + 12000L * EngineClock.scale()), Math::max);
        }
        return styles;
    }
    private static long latest(List<Layer> layers, Type type, long now) {
        long until = 0;
        for (Layer layer : layers) if (layer.type == type && layer.live(now)) until = Math.max(until, layer.until);
        // Presentation leases are finite even for permanent shields; near-expiry replay renews the real live layer.
        return Math.min(until, now + 12000L * EngineClock.scale());
    }
    private static Wire.Fx visual(LivingEntity target, Type type, long until, long now) {
        boolean alive = until > now;
        String kind = (alive ? "shield:" : "shield_end:") + type.key;
        return new Wire.Fx(kind, target.getId(), target.getX(), target.getY(), target.getZ(), 0, 0, 0,
                alive ? (int)Math.min(Integer.MAX_VALUE, until - now) : 1);
    }
    private static Wire.Fx styleVisual(LivingEntity target, Style style, long until, long now) {
        boolean alive = until > now;
        return new Wire.Fx((alive ? "shield_style:" : "shield_style_end:") + style.type.key + ":" + style.hero,
                target.getId(), target.getX(), target.getY(), target.getZ(), 0, 0, 0,
                alive ? (int)Math.min(Integer.MAX_VALUE, until - now) : 1);
    }
    private static void broadcast(LivingEntity target, Wire.Fx event) {
        if (!(target.level() instanceof ServerLevel)) return;
        var viewers = PlayerLookup.tracking(target);
        for (ServerPlayer viewer : viewers) send(viewer, event);
        if (target instanceof ServerPlayer player && !viewers.contains(player)) send(player, event);
    }
    private static void send(ServerPlayer player, Wire.Fx event) {
        if (event.kind().startsWith("shield_style") && !ServerPlayNetworking.canSend(player, FeedbackPackets.Event.TYPE)) return;
        if (ServerPlayNetworking.canSend(player, Wire.Fx.TYPE)) ServerPlayNetworking.send(player, event);
    }
    static void tick(long now) {
        for (LivingEntity target : List.copyOf(SHIELDS.keySet())) {
            if (!target.isAlive() || target.isRemoved()) { clear(target); continue; }
            if (now % EngineClock.targetTps() == 0) for (Layer layer : SHIELDS.get(target))
                layer.amount = Math.max(0, layer.amount - layer.decay);
            boolean removed = prune(target, now);
            var visible = VISIBLE.get(target);
            var style = STYLES.get(target);
            int resync = EngineClock.legacyTicksToEngine(8);
            if (removed || visible != null && visible.values().stream().anyMatch(until -> until <= now + resync)
                    || style != null && style.values().stream().anyMatch(until -> until <= now + resync)) present(target, now);
        }
    }
    static void clearSource(ServerPlayer source) {
        for (LivingEntity target : List.copyOf(SHIELDS.keySet())) {
            if (!SHIELDS.get(target).removeIf(layer -> layer.source == source)) continue;
            long now = ArenaServer.now();
            prune(target, now);
            present(target, now);
        }
    }
    static void clear(LivingEntity target) {
        SHIELDS.remove(target);
        FRONT_PROJECTILE_RESERVED.remove(target);
        present(target, ArenaServer.now());
    }
    static void reset() {
        SHIELDS.clear();
        FRONT_PROJECTILE_RESERVED.clear();
        VISIBLE.clear();
        STYLES.clear();
    }
}
