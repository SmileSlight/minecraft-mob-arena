package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.platform.NativeCombatActor;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.util.*;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Shared state store; gameplay, world cues and the HUD all read these exact layers. */
public final class ArenaStatuses {
    private static final Set<String> CONTROL = Set.of("slow", "root", "tether", "grounded", "stun", "silence", "disarm", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private static final Set<String> HARD = Set.of("stun", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep");
    private static final Set<String> LOCK = Set.of("root", "tether", "stun", "suppression", "sleep", "airborne", "grab");
    private static final Set<String> FIXED = Set.of("suppression", "airborne", "grab");
    private static final Set<String> DOT = Set.of("ignite", "poison", "wither");
    private static final Set<String> SOFT = Set.of("slow", "grounded", "blind", "attack_slow");
    private static final Set<String> CONCEAL = Set.of("invisible", "camouflage");
    private static final Map<LivingEntity, Map<String, List<Layer>>> STATES = new LinkedHashMap<>();
    private static final Map<LivingEntity, Map<String, Long>> TAGS = new HashMap<>();
    private static final Map<LivingEntity, List<Shield>> SHIELDS = new HashMap<>();
    private static final Map<LivingEntity, Map<String, Long>> PRESENTED = new HashMap<>();
    private static final Set<LivingEntity> CONCEALED = new HashSet<>();
    private static long clock, sequence;

    private static final class Layer {
        final ServerPlayer source;
        final String sourceHero, lease;
        final double power, scale;
        final int stacks;
        final boolean passive;
        final long born;
        net.minecraft.world.phys.Vec3 anchor;
        long until, next;
        Layer(ServerPlayer source, double power, int stacks, String lease, double scale, boolean passive, long until, long now, int interval) {
            this.source = source; this.sourceHero = ArenaServer.heroId(source); this.power = power;
            this.stacks = stacks; this.lease = lease; this.scale = scale; this.passive = passive;
            this.until = until; this.born = now; this.next = now + interval;
        }
        double score() { return (power > 0 ? power : scale) * stacks; }
        boolean valid() { return source.isAlive() && !source.isRemoved() && sourceHero.equals(ArenaServer.heroId(source)); }
    }
    private static final class Shield {
        final String id, hero, skill, name;
        final long born, until;
        final double decay;
        double amount;
        int charges;
        Shield(String id, String hero, String skill, String name, double amount, int duration, double decay, int charges, long now) {
            this.id = id; this.hero = hero; this.skill = skill; this.name = name;
            this.amount = amount; this.born = now; this.until = duration > 0 ? now + duration : Long.MAX_VALUE;
            this.decay = decay; this.charges = charges;
        }
    }

    private ArenaStatuses() {}
    private static JsonObject rule(String key) { return ArenaCatalog.snapshot().buff(key); }
    private static String mechanic(String key) { return str(rule(key), "mechanic", "none"); }
    private static boolean hostile(JsonObject rule) { return Set.of("debuff", "mark").contains(str(rule, "kind", "buff")); }
    private static Layer best(LivingEntity target, String key) {
        var states = STATES.get(target); if (states == null) return null;
        var layers = states.get(key); if (layers == null) return null;
        // Break-passive markers bypass suppression to avoid mutual-source recursion.
        return layers.stream().filter(l -> l.until > clock && l.valid() && l.source.level() == target.level()
                && (!l.passive || mechanic(key).equals("break_passive") || !has(l.source, "break_passive")))
                .max(Comparator.comparingDouble(Layer::score).thenComparingLong(l -> l.until)).orElse(null);
    }
    public static int stacks(LivingEntity target, String key) { var layer = best(target, key); return layer == null ? 0 : layer.stacks; }
    public static boolean has(LivingEntity target, String mechanic) {
        var states = STATES.get(target); return states != null && states.keySet().stream().anyMatch(k -> mechanic(k).equals(mechanic) && best(target, k) != null);
    }
    private static double strength(LivingEntity target, String mechanic) {
        double value = 0; var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key);
            if (l != null && mechanic(key).equals(mechanic)) value = Math.max(value, l.power * l.stacks);
        }
        return value;
    }
    public static boolean canCast(LivingEntity target) { return !has(target, "silence") && HARD.stream().noneMatch(m -> has(target, m)); }
    public static boolean canAttack(LivingEntity target) { return !has(target, "disarm") && !has(target, "blind") && !has(target, "ethereal") && HARD.stream().noneMatch(m -> has(target, m)); }
    public static boolean canForcedAttack(LivingEntity target) { return !has(target, "disarm") && !has(target, "blind") && !has(target, "ethereal") && HARD.stream().filter(m -> !m.equals("taunt")).noneMatch(m -> has(target, m)); }
    public static LivingEntity forcedTarget(LivingEntity target) {
        var states = STATES.get(target); if (states == null) return null;
        for (String key : states.keySet()) if (mechanic(key).equals("taunt")) { var layer = best(target, key); if (layer != null && layer.source.level() == target.level()) return layer.source; }
        return null;
    }
    public static boolean canMove(LivingEntity target) { return LOCK.stream().noneMatch(m -> has(target, m)) && !has(target, "charm") && !has(target, "fear") && !has(target, "taunt"); }
    public static boolean canDash(LivingEntity target) { return canMove(target) && !has(target, "grounded"); }
    private static boolean fixedControl(LivingEntity target) {
        return Set.of("root", "tether", "stun", "suppression", "sleep").stream().anyMatch(m -> has(target, m));
    }
    public static boolean canDisplace(LivingEntity target) { return !has(target, "cc_immune") && !has(target, "invulnerable") && !has(target, "suppression") && !has(target, "grab"); }
    public static double bonus(LivingEntity target, String stat) {
        double value = 0; var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key); if (l == null) continue;
            value += num(obj(rule(key), "stats"), stat, 0) * l.stacks * l.scale;
        }
        if (stat.equals("armor")) value -= strength(target, "armor_break");
        if (stat.equals("magic_resist")) value -= strength(target, "mr_break");
        if (stat.equals("life_steal")) value += strength(target, "lifesteal");
        if (stat.equals("spell_vamp")) value += strength(target, "spellvamp");
        if (stat.equals("projectile_resist")) value += strength(target, "projectile_resist");
        return value;
    }
    public static double multiplier(LivingEntity target, String stat) {
        return switch (stat) {
            case "attack_speed" -> (1 + strength(target, "attack_haste")) * (1 - Math.clamp(strength(target, "attack_slow"), 0, 1));
            case "move_speed" -> (1 + strength(target, "haste")) * (1 - Math.clamp(Math.max(strength(target, "slow"), strength(target, "grounded")), 0, 1));
            default -> 1;
        };
    }
    public static double outgoing(LivingEntity target) { return (1 + strength(target, "damage_boost")) * (1 - Math.clamp(strength(target, "weaken"), 0, 1)); }
    public static double incoming(LivingEntity target, String kind) { return (1 + strength(target, "exposed")) * (kind.equals("magic") && has(target, "ethereal") ? 1 + strength(target, "ethereal") : 1); }
    public static double recovery(LivingEntity target) { return 1 - Math.clamp(strength(target, "grievous"), 0, 1); }
    public static boolean immune(LivingEntity target, String kind) { return has(target, "invulnerable") || kind.equals("magic") && has(target, "magic_immune") || kind.equals("physical") && has(target, "ethereal"); }

    public static boolean apply(ServerPlayer source, LivingEntity target, String key, double amount, int duration, int stacks, String lease, double scale, boolean passive, long now) {
        clock = Math.max(clock, now); var rule = rule(key);
        if (rule == null || source == null || !source.isAlive() || !target.isAlive() || source.level() != target.level() || !Double.isFinite(amount) || !Double.isFinite(scale)) return false;
        String m = mechanic(key);
        boolean alreadyControlled = has(target, m);
        if (hostile(rule) && (has(target, "invulnerable") || !m.equals("suppression") && (has(target, "magic_immune") || CONTROL.contains(m) && has(target, "cc_immune")))) return false;
        if (STATES.size() >= 1024 && !STATES.containsKey(target)) return false;
        if (duration <= 0) duration = integer(rule, "duration", 20);
        if (lease.isEmpty() && bool(rule, "tenacity", false) && !FIXED.contains(m) && target instanceof ServerPlayer p)
            duration = Math.max(1, (int) Math.ceil(duration * (1 - Math.clamp(ArenaServer.stat(p, "tenacity"), 0, .8))));
        double power = amount > 0 ? amount : num(rule, "strength", 0);
        int max = integer(rule, "maxStacks", 1);
        var states = STATES.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        if (states.size() >= 64 && !states.containsKey(key)) return false;
        var layers = states.computeIfAbsent(key, ignored -> new ArrayList<>());
        layers.removeIf(l -> l.until <= now || !l.valid());
        long nextPulse = layers.stream().filter(l -> lease.isEmpty() ? l.lease.isEmpty() : l.lease.equals(lease)).mapToLong(l -> l.next).min().orElse(now + Math.max(1, integer(rule, "interval", 20)));
        int count = Math.clamp(stacks, 1, max);
        if (!lease.isEmpty()) layers.removeIf(l -> l.lease.equals(lease));
        else if (max > 1) {
            count = Math.min(max, count + layers.stream().filter(l -> l.lease.isEmpty()).mapToInt(l -> l.stacks).max().orElse(0));
            layers.removeIf(l -> l.lease.isEmpty());
        } else {
            long end = now + duration;
            for (var prior : layers) if (prior.lease.isEmpty() && prior.power >= power && prior.until >= end) return true;
            layers.removeIf(l -> l.lease.isEmpty() && l.power <= power && l.until <= end);
        }
        if (layers.size() >= 16) return false;
        NativeCombatActor.get(target);
        var added = new Layer(source, power, count, lease, scale, passive, now + duration, now, Math.max(1, integer(rule, "interval", 20)));
        added.anchor = target.position();
        added.next = nextPulse;
        layers.add(added);
        if (m.equals("cc_immune")) cleanse(target, "control");
        if (m.equals("magic_immune")) cleanse(target, "debuff");
        if (m.equals("invulnerable")) cleanse(target, "all");
        if (!alreadyControlled && target instanceof ServerPlayer player
                && Set.of("root", "tether", "stun", "suppression", "sleep", "charm", "fear", "taunt", "grab").contains(m))
            ServerMotion.interruptControl(player);
        if (m.equals("airborne")) {
            if (target instanceof ServerPlayer player) ServerMotion.launch(player, power, duration);
            else { target.setDeltaMovement(target.getDeltaMovement().x, power, target.getDeltaMovement().z); target.hurtMarked = true; }
        }
        movement(target); visibility(target);
        present(target);
        return true;
    }
    public static boolean remove(LivingEntity target, String key) {
        var states = STATES.get(target); if (states == null || states.remove(key) == null) return false;
        movement(target); visibility(target); present(target); return true;
    }
    public static boolean toggle(ServerPlayer source, LivingEntity target, String key, double amount, int duration, int stacks, boolean passive, long now) {
        return remove(target, key) || apply(source, target, key, amount, duration, stacks, "", 1, passive, now);
    }
    public static boolean cleanse(LivingEntity target, String selection) {
        var states = STATES.get(target); if (states == null) return false;
        boolean changed = states.keySet().removeIf(key -> {
            var r = rule(key); String m = mechanic(key);
            if (m.equals("suppression")) return false;
            return selection.equals("all") ? hostile(r) : selection.equals("control") ? CONTROL.contains(m) : selection.equals("soft") ? SOFT.contains(m) : selection.equals("debuff") ? hostile(r) : selection.equals(key);
        });
        movement(target); visibility(target); present(target); return changed;
    }
    public static void releaseLease(LivingEntity target, String lease, int linger, long now) {
        var states = STATES.get(target); if (states == null) return;
        for (var layers : states.values()) {
            if (linger <= 0) layers.removeIf(l -> l.lease.equals(lease));
            else for (var layer : layers) if (layer.lease.equals(lease)) layer.until = Math.min(layer.until, now + linger);
        }
        movement(target); visibility(target); present(target);
    }
    public static void tag(LivingEntity target, String tag, long now) { TAGS.computeIfAbsent(target, ignored -> new HashMap<>()).put(tag, now); }
    public static boolean recent(LivingEntity target, String tag, double window, long now) { return now - TAGS.getOrDefault(target, Map.of()).getOrDefault(tag, Long.MIN_VALUE / 2) <= window * 20; }
    public static void wake(LivingEntity target) { removeMechanic(target, Set.of("sleep")); }
    public static void breakConceal(LivingEntity target) { removeMechanic(target, CONCEAL); }
    private static void removeMechanic(LivingEntity target, Set<String> mechanics) {
        var states = STATES.get(target); if (states != null) states.keySet().removeIf(k -> mechanics.contains(mechanic(k)));
        visibility(target); movement(target); present(target);
    }
    private static void movement(LivingEntity target) {
        if (target instanceof ServerPlayer player) {
            int mask = (!canMove(target) ? Wire.CONTROL_MOVE | Wire.CONTROL_JUMP : 0)
                    | (has(target, "grounded") ? Wire.CONTROL_JUMP : 0)
                    | (!canAttack(target) ? Wire.CONTROL_ATTACK : 0) | (!canCast(target) ? Wire.CONTROL_CAST : 0);
            long until = clock;
            var states = STATES.getOrDefault(target, Map.of());
            for (String key : states.keySet()) {
                Layer layer = best(target, key);
                if (layer != null) until = Math.max(until, layer.until);
            }
            ServerControl.update(player, mask, mask == 0 ? 0 : (int)Math.clamp(until - clock, 1, 1200));
        }
        var speed = target.getAttribute(Attributes.MOVEMENT_SPEED); if (speed == null) return;
        var additive = Identifier.fromNamespaceAndPath("mobarena", "status_speed");
        var ratio = Identifier.fromNamespaceAndPath("mobarena", "status_move_ratio");
        speed.removeModifier(additive); speed.removeModifier(ratio);
        double extra = bonus(target, "move_speed");
        if (extra != 0) speed.addOrUpdateTransientModifier(new AttributeModifier(additive, extra, AttributeModifier.Operation.ADD_VALUE));
        double multiply = canMove(target) ? multiplier(target, "move_speed") : 0;
        if (multiply != 1) speed.addOrUpdateTransientModifier(new AttributeModifier(ratio, multiply - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    private static void visibility(LivingEntity target) {
        boolean reveal = has(target, "mark") || has(target, "camouflage") && target.level().getEntitiesOfClass(ServerPlayer.class, target.getBoundingBox().inflate(5), p -> p != target && !p.isAlliedTo(target)).size() > 0;
        boolean hide = (has(target, "invisible") || has(target, "camouflage")) && !reveal;
        // Own only the flag we introduced; vanilla potion invisibility remains untouched.
        if (hide) {
            if (!target.isInvisible()) CONCEALED.add(target);
            if (CONCEALED.contains(target)) target.setInvisible(true);
        } else if (CONCEALED.remove(target)) target.setInvisible(target.hasEffect(MobEffects.INVISIBILITY));
    }
    private static Wire.Fx statusMessage(LivingEntity target, String kind, int duration) {
        var p = target.position();
        return new Wire.Fx(kind, target.getId(), p.x, p.y, p.z, 0, 0, 0, duration);
    }
    static void replayRiftMark(LivingEntity target, ServerPlayer viewer) {
        String key = "enderman_offended_060";
        var mark = best(target, key);
        if (mark == null) return;
        long remaining = mark.until - ArenaServer.now();
        if (remaining > 0 && ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE))
            ServerPlayNetworking.send(viewer, statusMessage(target, "status:" + key, (int) Math.min(remaining, Integer.MAX_VALUE)));
    }
    private static void statusCue(LivingEntity target, String kind, int duration) {
        if (!(target.level() instanceof ServerLevel level)) return;
        var cue = statusMessage(target, kind, duration);
        for (var viewer : level.players()) if (viewer.distanceToSqr(target) < 96 * 96 && ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) ServerPlayNetworking.send(viewer, cue);
    }
    private static void present(LivingEntity target) {
        var before = PRESENTED.computeIfAbsent(target, ignored -> new HashMap<>());
        var states = STATES.getOrDefault(target, Map.of());
        for (String key : List.copyOf(before.keySet())) if (!states.containsKey(key) || best(target, key) == null) {
            statusCue(target, "status_end:" + key, 1); before.remove(key);
        }
        for (var row : states.entrySet()) {
            if (best(target, row.getKey()) == null) continue;
            long until = row.getValue().stream().filter(l -> l.until > clock && l.valid()).mapToLong(l -> l.until).max().orElse(0);
            if (until > clock && (!before.containsKey(row.getKey()) || Math.abs(until - before.get(row.getKey())) >= 8)) {
                statusCue(target, "status:" + row.getKey(), (int) Math.clamp(until - clock, 1, Integer.MAX_VALUE)); before.put(row.getKey(), until);
            }
        }
        if (before.isEmpty()) PRESENTED.remove(target);
    }
    public static void tick(long now) {
        clock = now;
        for (var target : List.copyOf(STATES.keySet())) {
            if (!target.isAlive() || target.isRemoved()) { clear(target); continue; }
            var states = STATES.get(target);
            boolean fixed = fixedControl(target);
            if (fixed && target instanceof ServerPlayer player) ServerMotion.interruptControl(player);
            for (String key : List.copyOf(states.keySet())) {
                var r = rule(key); var layers = states.get(key);
                if (r == null) { states.remove(key); continue; }
                layers.removeIf(l -> l.until <= now || !l.valid() || l.source.level() != target.level());
                if (layers.isEmpty()) { states.remove(key); continue; }
                var layer = best(target, key); if (layer == null) continue;
                String m = mechanic(key);
                if (m.equals("ignite") && (target.isInWater() || target.hasEffect(MobEffects.FIRE_RESISTANCE))) { states.remove(key); continue; }
                if (now >= layer.next) {
                    layer.next = now + Math.max(1, integer(r, "interval", 20));
                    if (DOT.contains(m)) {
                        double amount = layer.power * layer.stacks;
                        if (m.equals("poison")) amount = Math.min(amount, Math.max(0, target.getHealth() - 1));
                        if (amount > 0) ArenaServer.damage(layer.source, target, amount, m.equals("poison") ? "magic_poison_periodic" : "magic_periodic", false);
                    } else if (m.equals("resource_drain") && target instanceof ServerPlayer p) ArenaServer.resource(p, -layer.power * layer.stacks);
                }
                if (Set.of("charm", "fear", "taunt", "grab").contains(m) && !fixed && !has(target, "airborne")) {
                    var direction = layer.source.position().subtract(target.position()).multiply(1, 0, 1).normalize();
                    if (m.equals("fear")) direction = direction.scale(-1);
                    if (target instanceof ServerPlayer player) ServerMotion.steer(player, direction, m.equals("grab") ? .35 : .09);
                    else { target.setDeltaMovement(direction.scale(m.equals("grab") ? .35 : .09).add(0, target.getDeltaMovement().y, 0)); target.hurtMarked = true; }
                }
                if (Set.of("root", "tether", "stun", "suppression", "sleep").contains(m) && layer.anchor != null) {
                    if (target instanceof ServerPlayer player) {
                        // Input and packet clamps own the horizontal lock. Falling stays native; no repeated teleport packets.
                        if (!ServerMotion.active(player)) player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
                        continue;
                    }
                    boolean full = Set.of("stun", "suppression", "sleep").contains(m);
                    var current = target.position(); var anchor = layer.anchor;
                    double y = full ? anchor.y : current.y;
                    if ((current.x - anchor.x) * (current.x - anchor.x) + (current.z - anchor.z) * (current.z - anchor.z) > .0001 || full && Math.abs(current.y - y) > .01) {
                        target.setPos(anchor.x, y, anchor.z);
                    }
                    target.setDeltaMovement(0, full ? 0 : target.getDeltaMovement().y, 0); target.hurtMarked = true;
                }
            }
            if (states.isEmpty()) STATES.remove(target);
            movement(target); visibility(target); present(target);
        }
        TAGS.entrySet().removeIf(e -> !e.getKey().isAlive() || e.getKey().isRemoved());
        for (var tags : TAGS.values()) tags.entrySet().removeIf(e -> now - e.getValue() > 2400);
        for (var target : List.copyOf(SHIELDS.keySet())) {
            if (!target.isAlive() || target.isRemoved()) { clearShields(target); continue; }
            reconcile(target); var shields = SHIELDS.get(target);
            double before = total(shields);
            for (var shield : shields) if (now % 20 == 0) shield.amount = Math.max(0, shield.amount - shield.decay);
            shields.removeIf(s -> s.amount <= 0 || s.until <= now || s.charges == 0);
            target.setAbsorptionAmount((float) Math.max(0, target.getAbsorptionAmount() - before + total(shields)));
            if (shields.isEmpty()) SHIELDS.remove(target);
        }
    }
    private static double total(List<Shield> shields) { return shields.stream().mapToDouble(s -> s.amount).sum(); }
    private static void reconcile(LivingEntity target) {
        var shields = SHIELDS.get(target); if (shields == null) return;
        double used = Math.max(0, total(shields) - target.getAbsorptionAmount());
        shields.sort(Comparator.comparingLong(s -> s.until));
        for (var shield : shields) {
            double consumed = Math.min(used, shield.amount);
            shield.amount -= consumed; used -= consumed;
            if (consumed > 0 && shield.charges > 0) shield.charges--;
        }
    }
    public static void shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode, double decay, int charges, long now) {
        shield(source, target, amount, duration, mode, decay, charges, now, "");
    }
    public static void shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode, double decay, int charges, long now, String skill) {
        reconcile(target); amount *= recovery(target) * (1 + ArenaServer.stat(source, "heal_shield_power"));
        if (amount <= 0 || !Double.isFinite(amount)) return;
        var list = SHIELDS.computeIfAbsent(target, ignored -> new ArrayList<>()); if (list.size() >= 32) return;
        String hero = ArenaServer.heroId(source); var definition = ArenaCatalog.snapshot().skill(hero, skill);
        String name = definition == null ? "护盾" : str(definition, "name", skill) + " · 护盾";
        list.add(new Shield("shield_" + ++sequence, hero, skill, name, amount, mode.equals("timed") ? Math.max(1, duration) : 0, Math.max(0, decay), mode.equals("charges") ? Math.max(1, charges) : -1, now));
        target.setAbsorptionAmount((float) (target.getAbsorptionAmount() + amount));
    }
    public static boolean breakShield(LivingEntity target, double amount) {
        reconcile(target); var list = SHIELDS.get(target); if (list == null || list.isEmpty()) return false;
        double before = total(list), remaining = amount > 0 ? amount : before;
        for (var shield : list) { double remove = Math.min(remaining, shield.amount); shield.amount -= remove; remaining -= remove; }
        target.setAbsorptionAmount((float) Math.max(0, target.getAbsorptionAmount() - before + total(list))); return true;
    }
    public static double shieldAmount(LivingEntity target) { reconcile(target); return total(SHIELDS.getOrDefault(target, List.of())); }
    private static void clearShields(LivingEntity target) { var list = SHIELDS.remove(target); if (list != null) target.setAbsorptionAmount((float) Math.max(0, target.getAbsorptionAmount() - total(list))); }
    public static void clearSource(ServerPlayer source) {
        for (var target : List.copyOf(STATES.keySet())) {
            for (var layers : STATES.get(target).values()) layers.removeIf(l -> l.source == source);
            movement(target); visibility(target); present(target);
        }
    }
    public static void clear(LivingEntity target) { STATES.remove(target); TAGS.remove(target); clearShields(target); movement(target); visibility(target); present(target); }
    public static void reset() { for (var target : List.copyOf(STATES.keySet())) clear(target); for (var target : List.copyOf(SHIELDS.keySet())) clearShields(target); for (var target : List.copyOf(CONCEALED)) visibility(target); TAGS.clear(); PRESENTED.clear(); }
    public static JsonArray reading(LivingEntity target) {
        var out = new JsonArray(); var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key); if (l == null) continue;
            var r = rule(key); var row = new JsonObject(); row.addProperty("id", key);
            row.addProperty("name", str(r, "name", key)); row.addProperty("kind", str(r, "kind", "buff"));
            row.addProperty("description", str(r, "description", "")); row.addProperty("duration", Math.max(1, l.until - l.born));
            row.addProperty("remaining", Math.max(0, l.until - clock)); row.addProperty("stacks", l.stacks); row.addProperty("shield", 0); out.add(row);
        }
        reconcile(target);
        for (var s : SHIELDS.getOrDefault(target, List.of())) if (s.amount > 0) {
            var row = new JsonObject(); row.addProperty("id", s.skill.isEmpty() ? "shield" : s.skill); row.addProperty("hero", s.hero); row.addProperty("icon", s.skill.isEmpty() ? "shield" : "skill:" + s.hero + "|" + s.skill); row.addProperty("name", s.name); row.addProperty("kind", "buff");
            row.addProperty("description", "吸收伤害；各层护盾按到期顺序消耗。"); row.addProperty("duration", s.until == Long.MAX_VALUE ? 0 : s.until - s.born);
            row.addProperty("remaining", s.until == Long.MAX_VALUE ? -1 : Math.max(0, s.until - clock)); row.addProperty("stacks", 1); row.addProperty("shield", s.amount); out.add(row);
        }
        return out;
    }
}
