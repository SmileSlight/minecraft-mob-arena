package dev.mobarena.fullmod.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import dev.mobarena.fullmod.platform.NativeCombatActor;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Shared state store; gameplay, world cues and the HUD all read these exact layers. */
public final class ArenaStatuses {
    private static final Set<String> CONTROL = Set.of("slow", "root", "tether", "grounded", "stun", "silence", "disarm", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow", "berserk", "mining_fatigue");
    private static final Set<String> HARD = Set.of("stun", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "berserk");
    private static final Set<String> LOCK = Set.of("root", "tether", "stun", "suppression", "sleep", "airborne", "grab");
    private static final Set<String> FIXED = Set.of("suppression", "airborne", "grab");
    private static final Set<String> DOT = Set.of("ignite", "poison", "wither", "bleed");
    // A stronger application wins the stat/control calculation via best(), but
    // must not delete another caster's entitlement to an owned_buff follow-up.
    private static final Set<String> SOURCE_TRACKED = Set.of(RevealMark.KEY, SilverfishEffects.DRAIN,
            "armor_break", "mr_break", "attack_slow", "weaken", "grounded", "taunt", "airborne",
            "slow", "ignite", "wither", "blind", SixHeroReworkMechanics.VOLI_WOUND, "killer_rabbit_laceration_v6",
            "pillager_omen", "pillager_smoke_blind", "enderman_offended_060", "zombified_piglin_grudge",
            "iron_golem_bond_v19", EngineV2Mechanics.STATUS_PRISM_BRAND, EngineV2Mechanics.STATUS_PHANTOM_MARK,
            EngineV2Mechanics.STATUS_ELDER_FATIGUE, EngineV2Mechanics.STATUS_VIND_BLEED);
    private static final Set<String> SOFT = Set.of("slow", "grounded", "blind", "attack_slow", "mining_fatigue");
    private static final Set<String> CONCEAL = Set.of("invisible", "camouflage");
    private static final Map<LivingEntity, Map<String, List<Layer>>> STATES = new LinkedHashMap<>();
    private static final Map<LivingEntity, Map<String, Long>> TAGS = new HashMap<>();
    private static final Map<LivingEntity, Map<String, Long>> PRESENTED = new HashMap<>();
    private static final String SOOT_FX = "wither_skeleton_soot";
    private static final Set<LivingEntity> CONCEALED = new HashSet<>();

    /** Direct status stacks retain their caster and strength across other casters' applications. */
    static class SourceStacks<S> {
        final S source;
        final String lease;
        final double power;
        int stacks;
        long until;

        SourceStacks(S source, double power, int stacks, String lease, long until) {
            this.source = source; this.power = power; this.stacks = stacks;
            this.lease = lease; this.until = until;
        }
        boolean refreshFrom(S caster, long now, int duration) {
            if (source != caster || until <= now) return false;
            until = Math.max(until, now + duration);
            return true;
        }
        double totalPower() { return power * stacks; }
        double pulseDamage(JsonObject rule, double floor, double hpBonus, double health, double heroMaxHealth, boolean poison) {
            // Cap each dose before stacking so splitting a poison pool across owners cannot bypass the cap.
            double scaled = (Math.max(power, floor) + hpBonus) * num(rule, "pulseScale", 1);
            double cap = heroMaxHealth * num(rule, "heroMaxHealthCapRatio", 0);
            double damage = (cap > 0 ? Math.min(cap, scaled) : scaled) * stacks;
            return poison ? Math.min(damage, Math.max(0, health - 1)) : damage;
        }
    }
    private static final class Layer extends SourceStacks<ServerPlayer> {
        final String sourceHero;
        final double scale;
        final boolean passive;
        final long born;
        net.minecraft.world.phys.Vec3 anchor;
        final StatusPulse pulse;
        Layer(ServerPlayer source, double power, int stacks, String lease, double scale, boolean passive, long until, long now, StatusPulse pulse) {
            super(source, power, stacks, lease, until);
            this.sourceHero = ArenaServer.heroId(source); this.scale = scale; this.passive = passive;
            this.born = now; this.pulse = pulse;
        }
        double score() { return (power > 0 ? power : scale) * stacks; }
        boolean valid() { return source.isAlive() && !source.isRemoved() && sourceHero.equals(ArenaServer.heroId(source)); }
    }
    public static final class ShieldHit implements AutoCloseable {
        private final ArenaShields.Hit hit;
        ShieldHit(ArenaShields.Hit hit) { this.hit = hit; }
        public double remaining() { return hit.remaining(); }
        public double absorbed() { return hit.absorbed(); }
        public boolean blocked() { return hit.blocked(); }
        public void commit() { hit.commit(); }
        void feedback(LivingEntity attacker) { hit.feedback(attacker); }
        void notifyAbsorption(LivingEntity attacker) { hit.notifyAbsorption(attacker); }
        @Override public void close() { hit.close(); }
    }

    private ArenaStatuses() {}
    private static JsonObject rule(String key) { return ArenaCatalog.snapshot().buff(key); }
    private static String mechanic(String key) { return str(rule(key), "mechanic", "none"); }
    private static boolean hostile(JsonObject rule) { return Set.of("debuff", "mark").contains(str(rule, "kind", "buff")); }
    // Layer timestamps belong to the target's match. A different room may be running or paused.
    private static boolean activeLayer(LivingEntity target, String key, Layer layer, long now) {
        return layer.until > now && layer.valid() && layer.source.level() == target.level()
                && (!layer.passive || mechanic(key).equals("break_passive") || !has(layer.source, "break_passive"));
    }
    private static Layer best(LivingEntity target, String key) {
        var states = STATES.get(target); if (states == null) return null;
        var layers = states.get(key); if (layers == null) return null;
        // The poison HUD shows total stacks and the last active expiry. Damage is per caster.
        long now = ArenaServer.now(target);
        return layers.stream().filter(layer -> activeLayer(target, key, layer, now))
                .max(key.equals("poison") ? Comparator.comparingLong(l -> l.until)
                        : Comparator.comparingDouble(Layer::score).thenComparingLong(l -> l.until)).orElse(null);
    }
    private static int stacks(LivingEntity target, String key, Layer layer) {
        if (!key.equals("poison") && !independentPool(rule(key))) return layer.stacks;
        long now = ArenaServer.now(target);
        return STATES.get(target).get(key).stream().filter(other -> activeLayer(target, key, other, now)).mapToInt(other -> other.stacks).sum();
    }
    public static int stacks(LivingEntity target, String key) { var layer = best(target, key); return layer == null ? 0 : stacks(target, key, layer); }
    static long remainingTicks(LivingEntity target, String key) {
        var layer = best(target, key);
        return layer == null ? 0 : Math.max(0, layer.until - ArenaServer.now(target));
    }
    static JsonObject countProjection(LivingEntity target) {
        return countProjection(target, false);
    }
    static JsonObject countProjection(LivingEntity target, boolean includePrivate) {
        var counts = new JsonObject();
        var until = new JsonObject();
        long now = ArenaServer.now(target);
        var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            if (!includePrivate && bool(rule(key), "privateMark", false)) continue;
            var layer = best(target, key);
            if (layer == null) continue;
            counts.addProperty(key, stacks(target, key, layer));
            until.addProperty(key, states.get(key).stream().filter(candidate -> activeLayer(target, key, candidate, now))
                    .mapToLong(candidate -> candidate.until).max().orElse(layer.until));
        }
        var out = new JsonObject(); out.add("counts", counts); out.add("until", until); return out;
    }

    /** Source projection of live stacks, including each caster's remaining poison. */
    static Map<ServerPlayer, JsonObject> privateMarkProjection(LivingEntity target) {
        Map<ServerPlayer, JsonObject> out = new LinkedHashMap<>();
        var states = STATES.get(target);
        if (states == null || !target.isAlive() || target.isRemoved() || target.isSpectator()) return out;
        long now = ArenaServer.now(target);
        for (var row : states.entrySet()) {
            String key = row.getKey();
            var config = rule(key);
            int maximum = integer(config, "maxStacks", 1);
            if (maximum <= 1 && !bool(config, "privateMark", false) || !hostile(config)) continue;
            for (Layer layer : row.getValue()) {
                ServerPlayer source = layer.source;
                if (layer.stacks <= 0 || !activeLayer(target, key, layer, now) || source.isSpectator() || !ArenaServer.active(source)
                        || !ArenaFields.recipient(source, target, "enemy")) continue;
                projectPrivateLayer(out, key, maximum, layer);
            }
        }
        return out;
    }

    static <S> void projectPrivateLayer(Map<S, JsonObject> out, String key, int maximum, SourceStacks<S> layer) {
        JsonObject projection = out.computeIfAbsent(layer.source, ignored -> emptyPrivateMarks());
        var counts = projection.getAsJsonObject("counts");
        var until = projection.getAsJsonObject("until");
        int count = layer.stacks + (counts.has(key) ? counts.get(key).getAsInt() : 0);
        counts.addProperty(key, Math.min(maximum, count));
        until.addProperty(key, Math.max(layer.until, until.has(key) ? until.get(key).getAsLong() : 0));
        projection.getAsJsonObject("maximum").addProperty(key, maximum);
    }

    static JsonObject emptyPrivateMarks() {
        var out = new JsonObject();
        out.add("counts", new JsonObject()); out.add("until", new JsonObject()); out.add("maximum", new JsonObject());
        return out;
    }
    static boolean hasFrom(LivingEntity target, String key, ServerPlayer source) {
        var states = STATES.get(target);
        var layers = states == null ? null : states.get(key);
        if (layers == null) return false;
        long now = ArenaServer.now(target);
        return layers.stream().anyMatch(layer -> layer.source == source && activeLayer(target, key, layer, now));
    }
    static boolean hasLease(LivingEntity target, String key, String lease, long now) {
        var states = STATES.get(target);
        var layers = states == null ? null : states.get(key);
        return layers != null && layers.stream().anyMatch(l -> lease.equals(l.lease) && activeLayer(target, key, l, now));
    }
    static List<LivingEntity> revealCandidates() {
        return STATES.entrySet().stream().filter(row -> row.getValue().containsKey(RevealMark.KEY))
                .map(Map.Entry::getKey).toList();
    }
    static boolean revealMarked(LivingEntity target, MatchRoom room, int side) {
        var states = STATES.get(target);
        var layers = states == null ? null : states.get(RevealMark.KEY);
        if (layers == null) return false;
        boolean privateMark = bool(rule(RevealMark.KEY), "privateMark", false);
        long now = ArenaServer.now(target);
        for (var layer : layers) {
            if (!activeLayer(target, RevealMark.KEY, layer, now) || layer.source.isSpectator()) continue;
            int sourceSide = room == null ? side : room.side(layer.source);
            if (RevealMark.shared(RevealMark.KEY, privateMark, layer.sourceHero, sourceSide, side)) return true;
        }
        return false;
    }
    public static boolean has(LivingEntity target, String mechanic) {
        if (mechanic.equals("cc_immune") && ArenaShields.controlImmune(target)) return true;
        var states = STATES.get(target); return states != null && states.keySet().stream().anyMatch(k -> mechanic(k).equals(mechanic) && best(target, k) != null);
    }
    private static double strength(LivingEntity target, String mechanic) {
        double value = 0; var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key);
            if (l != null && mechanic(key).equals(mechanic)) value = Math.max(value, l.power * stacks(target, key, l));
        }
        return value;
    }
    private static boolean splitting(LivingEntity target) {
        return target instanceof ServerPlayer player && (V19SignatureMechanics.splitting(player) || SeasonGear.stasis(player));
    }
    public static boolean canCast(LivingEntity target) { return !SunPrismRework.boxed(target) && !splitting(target) && !has(target, "silence") && HARD.stream().noneMatch(m -> has(target, m)); }
    /** A declared immediate self cleanse may be used under removable control, never suppression. */
    public static boolean canCleanseCast(LivingEntity target, JsonObject skill) {
        return target != null && target.isAlive() && !SunPrismRework.boxed(target) && !splitting(target) && !has(target, "suppression")
                && dev.mobarena.fullmod.data.SkillPresentation.selfCleanse(skill);
    }
    static boolean canChannel(LivingEntity target, boolean interruptOnSilence) {
        return !SunPrismRework.boxed(target) && !splitting(target) && (!interruptOnSilence || !has(target, "silence")) && HARD.stream().noneMatch(m -> has(target, m));
    }
    private static boolean attackControlled(LivingEntity target) {
        return SunPrismRework.boxed(target) || splitting(target) || has(target, "disarm") || has(target, "blind") || HARD.stream().anyMatch(m -> has(target, m));
    }
    public static boolean canAttack(LivingEntity target) { return !has(target, "ethereal") && !attackControlled(target); }
    static boolean suspendsOwnAttack(ServerPlayer player) {
        if (attackControlled(player)) return false;
        for (String key : STATES.getOrDefault(player, Map.of()).keySet())
            if (mechanic(key).equals("ethereal") && hasFrom(player, key, player)) return true;
        return false;
    }
    public static boolean canForcedAttack(LivingEntity target) { return !SunPrismRework.boxed(target) && !splitting(target) && !has(target, "disarm") && !has(target, "blind") && !has(target, "ethereal") && HARD.stream().filter(m -> !m.equals("taunt") && !m.equals("berserk")).noneMatch(m -> has(target, m)); }
    public static LivingEntity forcedTarget(LivingEntity target) {
        var states = STATES.get(target);
        if (states != null && has(target, "berserk") && target instanceof ServerPlayer victim) {
            return victim.level().players().stream()
                    .filter(p -> p != victim && p.isAlive() && !p.isSpectator() && !MatchParticipant.waiting(p)
                            && EngineV2Mechanics.alliedHero(victim, p)
                            && victim.distanceToSqr(p) <= 10.0 * 10.0)
                    .min(Comparator.comparingDouble(victim::distanceToSqr))
                    .orElse(null);
        }
        if (target instanceof ServerPlayer zoglinOwner) {
            LivingEntity frenzyTarget = EngineV2PhysicsBailout.zoglinForcedTarget(zoglinOwner);
            if (frenzyTarget != null) return frenzyTarget;
        }
        if (states == null) return null;
        for (String key : states.keySet()) if (mechanic(key).equals("taunt")) { var layer = best(target, key); if (layer != null && layer.source.level() == target.level()) return layer.source; }
        return null;
    }
    public static boolean canMove(LivingEntity target) { return !SunPrismRework.boxed(target) && !splitting(target) && !PillagerRuntime.immobile(target) && !EngineV2Mechanics.immobile(target) && LOCK.stream().noneMatch(m -> has(target, m)) && !has(target, "charm") && !has(target, "fear") && !has(target, "taunt") && !has(target, "berserk"); }
    public static boolean canDash(LivingEntity target) { return canMove(target) && !has(target, "grounded"); }
    private static boolean fixedControl(LivingEntity target) {
        return Set.of("root", "tether", "stun", "suppression", "sleep").stream().anyMatch(m -> has(target, m));
    }
    public static boolean canDisplace(LivingEntity target) {
        return !splitting(target) && !MatchUnits.building(target) && !MatchVision.isWard(target)
                && !has(target, "cc_immune") && !has(target, "invulnerable")
                && !has(target, "suppression") && !has(target, "grab");
    }
    public static double bonus(LivingEntity target, String stat) {
        double value = 0; var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key); if (l == null) continue;
            var config = rule(key);
            if (!bool(config, "percentStats", false)) value += num(obj(config, "stats"), stat, 0) * stacks(target, key, l) * l.scale;
        }
        if (stat.equals("armor")) value -= strength(target, "armor_break");
        if (stat.equals("magic_resist")) value -= strength(target, "mr_break");
        if (stat.equals("life_steal")) value += strength(target, "lifesteal");
        if (stat.equals("spell_vamp")) value += strength(target, "spellvamp");
        if (stat.equals("projectile_resist")) value += strength(target, "projectile_resist");
        return value;
    }
    public static double multiplier(LivingEntity target, String stat) {
        double ratio = 0;
        var states = STATES.get(target);
        if (states != null && (stat.equals("attack_speed") || stat.equals("move_speed"))) for (String key : states.keySet()) {
            var config = rule(key);
            if (!bool(config, "percentStats", false)) continue;
            var layer = best(target, key);
            if (layer != null) ratio += num(obj(config, "stats"), stat, 0) * stacks(target, key, layer) * layer.scale;
        }
        double hasteFactor = stat.equals("move_speed") && RuneEffects.selected(target, "celerity") ? 1.07 : 1;
        if (ratio > 0) ratio *= hasteFactor;
        return (1 + ratio) * switch (stat) {
            case "attack_speed" -> (1 + strength(target, "attack_haste") + strength(target, "berserk"))
                    * (1 - Math.clamp(Math.max(strength(target, "attack_slow"), strength(target, "mining_fatigue")), 0, 1));
            case "move_speed" -> (1 + strength(target, "haste") * hasteFactor) * (1 - Math.clamp(Math.max(
                    has(target, "slow_immune") ? 0 : strength(target, "slow"), strength(target, "grounded")), 0, 1));
            default -> 1;
        };
    }
    public static double outgoing(LivingEntity target) { return (1 + strength(target, "damage_boost")) * (1 - Math.clamp(strength(target, "weaken"), 0, 1)); }
    public static double incoming(LivingEntity target, String kind) {
        return (1 + strength(target, "exposed")) * (1 - Math.clamp(strength(target, "damage_reduction"), 0, 1))
                * (kind.equals("magic") && has(target, "ethereal") ? 1 + strength(target, "ethereal") : 1);
    }
    public static double recovery(LivingEntity target) { return splitting(target) ? 0 : (1 - Math.clamp(strength(target, "grievous"), 0, 1)) * (SeasonGear.has(target,"visage") ? 1.25 : 1); }
    public static boolean immune(LivingEntity target, String kind) { return splitting(target) || has(target, "invulnerable") || kind.equals("magic") && has(target, "magic_immune") || kind.equals("physical") && has(target, "ethereal"); }

    public static boolean apply(ServerPlayer source, LivingEntity target, String key, double amount, int duration, int stacks, String lease, double scale, boolean passive, long now) {
        return apply(source, target, key, amount, duration, stacks, lease, scale, passive, now, null);
    }

    static boolean applyEngineTicks(ServerPlayer source, LivingEntity target, String key, double amount, int engineDuration, int stacks, String lease, double scale, boolean passive, long now) {
        return applyInternal(source, target, key, amount, engineDuration, true, stacks, lease, scale, passive, now, null);
    }

    static boolean apply(ServerPlayer source, LivingEntity target, String key, double amount, int duration, int stacks, String lease, double scale, boolean passive, long now, Vec3 grabCenter) {
        return applyInternal(source, target, key, amount, duration, false, stacks, lease, scale, passive, now, grabCenter);
    }

    /** A private one-stack mark is capped per caster, never across the whole team. */
    static boolean independentPool(JsonObject rule) {
        return bool(rule, "independentStacks", false)
                && (!bool(rule, "privateMark", false) || integer(rule, "maxStacks", 1) > 1);
    }

    /** Reserve space before merging the caster's surviving poison. Aura leases remain independent. */
    static <S> int reserveStacks(List<? extends SourceStacks<S>> layers, S source, int count, int max, boolean poison) {
        var direct = layers.stream().filter(l -> l.lease.isEmpty()).sorted(Comparator.comparingLong(l -> l.until)).toList();
        int excess = count + direct.stream().mapToInt(l -> l.stacks).sum() - max;
        for (var layer : direct) {
            if (excess > 0) {
                int removed = Math.min(excess, layer.stacks);
                excess -= removed;
                layer.stacks -= removed;
            }
            if (layer.stacks == 0) layers.remove(layer);
            else if (poison && layer.source == source) {
                count += layer.stacks;
                layers.remove(layer);
            }
        }
        return count;
    }
    /** A bleed refresh only replaces its caster's own stacks. The strongest bleed wins each pulse. */
    static <S> int mergeStacks(List<? extends SourceStacks<S>> layers, S source, int count, int max, boolean bySource) {
        int prior = 0;
        for (var it = layers.iterator(); it.hasNext();) {
            var layer = it.next();
            if (!layer.lease.isEmpty() || bySource && layer.source != source) continue;
            prior = Math.max(prior, layer.stacks);
            it.remove();
        }
        return Math.min(max, count + prior);
    }
    /** A longer, stronger direct effect may replace only layers whose ownership is interchangeable. */
    static <S> boolean reserveSingle(List<? extends SourceStacks<S>> layers, String key, S source, double power, long end) {
        boolean perSource = SOURCE_TRACKED.contains(key);
        for (var prior : layers) if (prior.lease.isEmpty() && (!perSource || prior.source == source)
                && prior.power >= power && prior.until >= end) return false;
        layers.removeIf(l -> l.lease.isEmpty() && (!perSource || l.source == source) && l.power <= power && l.until <= end);
        return true;
    }

    private static boolean applyInternal(ServerPlayer source, LivingEntity target, String key, double amount, int duration, boolean durationInEngineTicks, int stacks, String lease, double scale, boolean passive, long now, Vec3 grabCenter) {
        if (MatchUnits.building(target) || MatchVision.isWard(target)) return false;
        var rule = rule(key);
        if (rule == null || source == null || !source.isAlive() || !target.isAlive() || source.level() != target.level() || !Double.isFinite(amount) || !Double.isFinite(scale)) return false;
        String m = mechanic(key);
        boolean alreadyControlled = has(target, m);
        if (hostile(rule)) {
            if (target instanceof ServerPlayer holder && SeasonGear.stasis(holder) || has(target, "invulnerable")
                    || m.equals("slow") && has(target, "slow_immune")
                    || !m.equals("suppression") && has(target, "magic_immune")) return false;
            if (CONTROL.contains(m) && has(target, "cc_immune")) {
                if (ArenaServer.hostilePair(source, target)) EngineV2PhysicsBailout.blockedControl(target, now);
                return false;
            }
        }
        if ((m.equals("airborne") || m.equals("grab")) && MatchUnits.laneMotion(source, target) != null
                && !canDisplace(target) && !(m.equals("grab") && hasFrom(target, "grab", source))) return false;
        if (STATES.size() >= 1024 && !STATES.containsKey(target)) return false;
        if (duration <= 0) duration = EngineClock.legacyTicksToEngine(integer(rule, "duration", 20));
        else if (!durationInEngineTicks) duration = EngineClock.legacyTicksToEngine(duration);
        if (lease.isEmpty() && bool(rule, "tenacity", false) && !FIXED.contains(m) && target instanceof ServerPlayer p)
            duration = Math.max(1, (int) Math.ceil(duration * (1 - Math.clamp(ArenaServer.stat(p, "tenacity"), 0, .8))));
        double floor = num(rule, "strength", 0) + num(rule, "perLevel", 0) * Math.max(0, ArenaServer.level(source) - 1);
        double power = m.equals("ignite") || m.equals("bleed") ? Math.max(floor, amount) : (amount > 0 ? amount : floor);
        if (m.equals("slow") && target instanceof ServerPlayer holder)
            power *= 1 - Math.clamp(ArenaServer.stat(holder,"slow_resist"),0,1);
        int max = integer(rule, "maxStacks", 1);
        var states = STATES.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        if (states.size() >= 64 && !states.containsKey(key)) return false;
        var layers = states.computeIfAbsent(key, ignored -> new ArrayList<>());
        layers.removeIf(l -> l.until <= now || !l.valid());
        StatusPulse pulse = null;
        if (DOT.contains(m) || m.equals("resource_drain") || m.equals("missing_health_regen")) {
            // Poison shares the same clock across sources. A new dose never restarts the interval.
            // Independently healing stacks each need a full interval of their own.
            boolean separate = m.equals("missing_health_regen");
            for (var prior : layers) {
                if (separate && (!prior.lease.equals(lease)
                        || lease.isEmpty() && bool(rule, "independentStacks", false))) continue;
                pulse = prior.pulse;
                break;
            }
            if (pulse == null) pulse = new StatusPulse(now, EngineClock.legacyTicksToEngine(integer(rule, "interval", 20)));
        }
        // Read the source's live count before a lease replacement removes its previous layer.
        // Never broadcast private marks, immune/rejected applications or duration-only refreshes.
        boolean watch = PassiveVisuals.eligibleLayer(key, passive)
                && (target != source || !key.equals("haste"))
                && PassiveVisuals.indicator(ArenaServer.heroId(source), key);
        int beforeStacks = watch ? stacksFrom(source, target, key) : 0;
        int count = Math.clamp(stacks, 1, max);
        if (!lease.isEmpty()) layers.removeIf(l -> l.lease.equals(lease));
        else if (key.equals("poison") || independentPool(rule))
            count = reserveStacks(layers, source, count, max, key.equals("poison"));
        else if (max > 1) {
            count = mergeStacks(layers, source, count, max, m.equals("bleed"));
        } else if (!reserveSingle(layers, key, source, power, now + duration)) return true;
        if (layers.size() >= 16) return false;
        NativeCombatActor.get(target);
        var added = new Layer(source, power, count, lease, scale, passive, now + duration, now, pulse);
        added.anchor = m.equals("grab") ? grabCenter : target.position();
        layers.add(added);
        if (CONTROL.contains(m) && target instanceof ServerPlayer enemy && enemy != source)
            SeasonGear.control(source,enemy,m,EngineClock.ticksToSeconds(duration));
        // Immunity prevents new effects; only an explicit cleanse effect removes existing layers.
        if (!alreadyControlled && target instanceof ServerPlayer player
                && Set.of("root", "tether", "stun", "suppression", "sleep", "charm", "fear", "taunt", "grab").contains(m))
            ServerMotion.interruptControl(player);
        if (target instanceof ServerPlayer player && source != player
                && Set.of("root", "tether", "grounded", "stun", "silence", "disarm", "suppression", "airborne",
                        "grab", "charm", "fear", "taunt", "sleep", "blind").contains(m)) {
            ArenaCombat combat = ArenaServer.combat(player);
            if (combat != null) combat.stop();
        }
        if (m.equals("airborne")) {
            int ticks = Math.max(1, (int) Math.round(EngineClock.engineTicksToLegacy(duration)));
            var lane = MatchUnits.laneMotion(source, target);
            if (lane != null) {
                Vec3 offset = grabCenter != null && "silverfish".equals(added.sourceHero)
                        ? SilverfishEffects.upheavalOffset(target.position(), grabCenter, power) : Vec3.ZERO;
                lane.launch(offset, power, ticks);
            } else if (grabCenter != null && "silverfish".equals(added.sourceHero)) {
                Vec3 offset = SilverfishEffects.upheavalOffset(target.position(), grabCenter, power);
                if (target instanceof ServerPlayer player) ServerMotion.silverfishUpheaval(player, offset, power, ticks);
                else {
                    target.setDeltaMovement(offset.scale(EngineClock.perLegacyTickToEngine(1.0 / ticks))
                            .add(0, EnginePhysics.scaleJumpPower(target.level(), (float) power), 0));
                    target.hurtMarked = true;
                }
            } else if (target instanceof ServerPlayer player) ServerMotion.launch(player, power, ticks);
            else { target.setDeltaMovement(target.getDeltaMovement().x, EnginePhysics.scaleJumpPower(target.level(), (float) power), target.getDeltaMovement().z); target.hurtMarked = true; }
        }
        movement(target); visibility(target);
        if (m.equals("invisible") || m.equals("camouflage")) ArenaStealth.forgetEnemyTargets(target);
        present(target);
        if (watch && PassiveVisuals.rose(key, beforeStacks, stacksFrom(source, target, key)))
            ArenaSkills.confirmedPassive(source, target, now,
                    PassiveVisuals.ownerOnly(key, bool(rule, "privateMark", false)));
        ArenaHitFeedback.control(source, target, m, duration, null);
        return true;
    }
    public static boolean remove(LivingEntity target, String key) {
        var states = STATES.get(target); if (states == null || states.remove(key) == null) return false;
        movement(target); visibility(target); present(target); return true;
    }
    /** Consume live stacks in place: no new layer, owner change or lifetime refresh. */
    public static boolean consumeStacks(LivingEntity target, String key, int count) {
        return consumeStacksFrom(null, target, key, count);
    }
    static int stacksFrom(ServerPlayer source, LivingEntity target, String key) {
        var states = STATES.get(target);
        var layers = states == null ? null : states.get(key);
        if (layers == null) return 0;
        long now = ArenaServer.now(target);
        return layers.stream()
                .filter(layer -> (source == null || layer.source == source) && activeLayer(target, key, layer, now))
                .mapToInt(layer -> layer.stacks).sum();
    }
    static double powerOf(LivingEntity target, String key) {
        var layer = best(target, key);
        if (layer != null && key.equals("poison")) {
            long now = ArenaServer.now(target);
            return STATES.get(target).get(key).stream()
                    .filter(l -> activeLayer(target, key, l, now)).mapToDouble(Layer::totalPower).sum();
        }
        return layer == null ? 0 : layer.power * stacks(target, key, layer);
    }
    static boolean consumeStacksFrom(ServerPlayer source, LivingEntity target, String key, int count) {
        if (count <= 0 || stacksFrom(source, target, key) < count) return false;
        var states = STATES.get(target);
        var layers = states.get(key);
        var ordered = new ArrayList<>(layers);
        ordered.sort(Comparator.comparingLong(layer -> layer.until));
        int remaining = count;
        long now = ArenaServer.now(target);
        for (var layer : ordered) {
            if (remaining <= 0) break;
            if (source != null && layer.source != source || !activeLayer(target, key, layer, now)) continue;
            int taken = Math.min(remaining, layer.stacks);
            layer.stacks -= taken;
            remaining -= taken;
        }
        layers.removeIf(layer -> layer.stacks <= 0);
        if (layers.isEmpty()) states.remove(key);
        if (states.isEmpty()) STATES.remove(target);
        movement(target); visibility(target); present(target);
        return remaining == 0;
    }
    /** Refresh an existing source's layers without adding stacks or replacing their ownership. */
    public static boolean refresh(ServerPlayer source, LivingEntity target, String key, int duration, long now) {
        var states = STATES.get(target);
        var layers = states == null ? null : states.get(key);
        if (layers == null) return false;
        int engineDuration = Math.max(1, EngineClock.legacyTicksToEngine(duration));
        boolean refreshed = false;
        for (var layer : layers) if (activeLayer(target, key, layer, now))
            refreshed |= layer.refreshFrom(source, now, engineDuration);
        return refreshed;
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
        int engineLinger = EngineClock.legacyTicksToEngine(linger);
        for (var layers : states.values()) {
            if (engineLinger <= 0) layers.removeIf(l -> l.lease.equals(lease));
            else for (var layer : layers) if (layer.lease.equals(lease)) layer.until = Math.min(layer.until, now + engineLinger);
        }
        movement(target); visibility(target); present(target);
    }
    public static void tag(LivingEntity target, String tag, long now) { TAGS.computeIfAbsent(target, ignored -> new HashMap<>()).put(tag, now); }
    public static boolean recent(LivingEntity target, String tag, double window, long now) { return now - TAGS.getOrDefault(target, Map.of()).getOrDefault(tag, Long.MIN_VALUE / 2) <= window * EngineClock.targetTps(); }
    public static void wake(LivingEntity target) { removeMechanic(target, Set.of("sleep")); }
    static void clearSlows(LivingEntity target) { removeMechanic(target, Set.of("slow")); }
    public static void breakConceal(LivingEntity target) { removeMechanic(target, CONCEAL); }
    private static void removeMechanic(LivingEntity target, Set<String> mechanics) {
        var states = STATES.get(target); if (states != null) states.keySet().removeIf(k -> mechanics.contains(mechanic(k)));
        visibility(target); movement(target); present(target);
    }
    static void refreshControl(ServerPlayer player) { movement(player); }
    private static void movement(LivingEntity target) {
        double frameSpeed = 1;
        if (target instanceof ServerPlayer player) {
            int mask = (!canMove(target) ? Wire.CONTROL_MOVE | Wire.CONTROL_JUMP : 0)
                    | (has(target, "grounded") ? Wire.CONTROL_JUMP : 0)
                    | (!canAttack(target) ? Wire.CONTROL_ATTACK : 0) | (!canCast(target) ? Wire.CONTROL_CAST : 0)
                    | (has(target, "suppression") ? Wire.CONTROL_SUPPRESSION : 0);
            if ((mask & Wire.CONTROL_ATTACK) != 0 && suspendsOwnAttack(player)) mask |= Wire.CONTROL_KEEP_TARGET;
            var combat = ArenaServer.combat(player);
            if (combat != null) combat.skills().interruptWindupIfControlled();
            boolean charging = combat != null && combat.skills().chargeMovementLocked();
            long clock = ArenaServer.now(target);
            boolean sting = combat != null && combat.skills().stingMovementLocked(clock);
            if (combat != null) frameSpeed = combat.skills().frameMoveSpeed(clock);
            boolean frozen = charging || sting || frameSpeed == 0;
            if (frozen) mask |= Wire.CONTROL_MOVE | Wire.CONTROL_JUMP;
            long until = frozen ? clock + EngineClock.legacyTicksToEngine(24) : clock;
            var states = STATES.getOrDefault(target, Map.of());
            for (String key : states.keySet()) {
                Layer layer = best(target, key);
                if (layer != null) until = Math.max(until, layer.until);
            }
            ServerControl.update(player, mask, mask == 0 ? 0 : (int)Math.clamp(until - clock, 1, 1200 * EngineClock.scale()));
        }
        var speed = target.getAttribute(Attributes.MOVEMENT_SPEED); if (speed == null) return;
        var additive = Identifier.fromNamespaceAndPath("mobarena", "status_speed");
        var ratio = Identifier.fromNamespaceAndPath("mobarena", "status_move_ratio");
        speed.removeModifier(additive); speed.removeModifier(ratio);
        double extra = bonus(target, "move_speed");
        if (extra != 0) speed.addOrUpdateTransientModifier(new AttributeModifier(additive, extra, AttributeModifier.Operation.ADD_VALUE));
        double multiply = canMove(target) ? multiplier(target, "move_speed") * frameSpeed : 0;
        if (multiply != 1) speed.addOrUpdateTransientModifier(new AttributeModifier(ratio, multiply - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    private static void visibility(LivingEntity target) {
        boolean camouflage = has(target, "camouflage");
        boolean nearby = camouflage && !target.level().getEntitiesOfClass(ServerPlayer.class,
                target.getBoundingBox().inflate(5), p -> p != target && !p.isSpectator() && !p.isAlliedTo(target)).isEmpty();
        // Match observers receive an actor-specific reveal. Never clear the global entity flag for their team.
        boolean practiceReveal = camouflage && (!(target instanceof ServerPlayer player) || MatchRooms.room(player) == null)
                && revealMarked(target, null, 0);
        boolean hide = RevealMark.concealed(has(target, "invisible"), camouflage, nearby, practiceReveal);
        // Own only the flag we introduced; vanilla potion invisibility remains untouched.
        if (hide) {
            if (!target.isInvisible()) CONCEALED.add(target);
            if (CONCEALED.contains(target)) target.setInvisible(true);
        } else if (CONCEALED.remove(target)) target.setInvisible(target.hasEffect(MobEffects.INVISIBILITY));
    }
    private static Wire.Fx statusMessage(LivingEntity target, String kind, int duration) {
        var p = target.position();
        // Status packets have no direction. Mark authored presentations so the client keeps
        // the normal status timer/badge without overlaying generic particle emitters.
        Layer source = kind.startsWith("status:") ? best(target, kind.substring(7)) : null;
        boolean authored = source != null && ("wither_skeleton".equals(source.sourceHero)
                ? switch (kind) {
                    case "status:wither", "status:armor_break", "status:grievous", "status:duelist_focus_v18",
                            "status:damage_boost", "status:haste", "status:cc_immune", "status:damage_block" -> true;
                    default -> false;
                }
                : ArenaCatalog.snapshot().hero(source.sourceHero) != null);
        float style = authored ? Wire.Fx.AUTHORED_STATUS : 0;
        return new Wire.Fx(kind, target.getId(), p.x, p.y, p.z, style, 0, 0, duration);
    }
    private static boolean privatePresentation(String key) {
        return bool(rule(SOOT_FX.equals(key) ? "wither" : key), "privateMark", false);
    }
    static void replayPresentation(LivingEntity target, ServerPlayer viewer) {
        StatusCountSync.replay(target, viewer);
        var current = PRESENTED.get(target);
        if (current == null || !ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) return;
        long now = ArenaServer.now(target);
        for (var entry : current.entrySet()) {
            if (privatePresentation(entry.getKey())) continue;
            if (entry.getKey().equals("horse_dismounted_v6")) continue; // Included in appearance transfer.
            long remaining = entry.getValue() - now;
            if (remaining > 0)
                ServerPlayNetworking.send(viewer, statusMessage(target, "status:" + entry.getKey(), (int)Math.min(remaining, Integer.MAX_VALUE)));
        }
    }
    static void replayPresentationStatus(LivingEntity target, ServerPlayer viewer, String key) {
        if (bool(rule(key), "privateMark", false)) return;
        var layer = best(target, key);
        if (layer == null || !ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) return;
        long remaining = layer.until - ArenaServer.now(target);
        if (remaining > 0)
            ServerPlayNetworking.send(viewer, statusMessage(target, "status:" + key, (int)Math.min(remaining, Integer.MAX_VALUE)));
    }
    private static void statusCue(LivingEntity target, String kind, int duration) {
        if (privatePresentation(kind.substring(kind.indexOf(':') + 1))) return;
        if (!(target.level() instanceof ServerLevel level)) return;
        var cue = statusMessage(target, kind, duration);
        for (var viewer : level.players())
            if (viewer.distanceToSqr(target) < 96 * 96 && MatchVision.allowTracking(viewer, target)
                    && ServerPlayNetworking.canSend(viewer, Wire.Fx.TYPE)) ServerPlayNetworking.send(viewer, cue);
    }
    private static void presentStatus(LivingEntity target, Map<String, Long> before, String key, long until, long clock) {
        if (until <= clock) {
            if (before.remove(key) != null) statusCue(target, "status_end:" + key, 1);
            return;
        }
        Long prior = before.get(key);
        int threshold = key.equals(SOOT_FX) ? 1 : EngineClock.legacyTicksToEngine(8);
        if (prior == null || Math.abs(until - prior) >= threshold) {
            statusCue(target, "status:" + key, (int) Math.clamp(until - clock, 1, Integer.MAX_VALUE));
            before.put(key, until);
        }
    }
    private static void present(LivingEntity target) {
        long clock = ArenaServer.now(target);
        var before = PRESENTED.computeIfAbsent(target, ignored -> new HashMap<>());
        var states = STATES.getOrDefault(target, Map.of());
        for (String key : List.copyOf(before.keySet())) if (!states.containsKey(key) && !key.equals(SOOT_FX))
            presentStatus(target, before, key, 0, clock);
        long sootUntil = 0;
        for (var row : states.entrySet()) {
            String key = row.getKey();
            long until = 0;
            if (key.equals("wither")) {
                // Only the attack passive supplies soot. Duel and other heroes share the gameplay key.
                for (Layer layer : row.getValue()) if (activeLayer(target, key, layer, clock)) {
                    if (layer.passive && "wither_skeleton".equals(layer.sourceHero)) sootUntil = Math.max(sootUntil, layer.until);
                    until = Math.max(until, layer.until);
                }
            } else if (best(target, key) != null) {
                until = row.getValue().stream().filter(l -> l.until > clock && l.valid()).mapToLong(l -> l.until).max().orElse(0);
            }
            presentStatus(target, before, key, until, clock);
        }
        if (sootUntil > clock || before.containsKey(SOOT_FX)) presentStatus(target, before, SOOT_FX, sootUntil, clock);
        if (before.isEmpty()) PRESENTED.remove(target);
        StatusCountSync.present(target);
        if (target instanceof ServerPlayer player) ServerHeroHover.refresh(player);
    }
    private static void damagePulse(LivingEntity target, Layer layer, String mechanic, JsonObject rule) {
        double floor = 0;
        if (mechanic.equals("ignite") || mechanic.equals("bleed")) {
            floor = num(rule, "strength", 0) + num(rule, "perLevel", 0) * Math.max(0, ArenaServer.level(layer.source) - 1);
        }
        double hpRatio = num(rule, "targetMaxHealthRatio", 0);
        double hpBonus = 0;
        if (hpRatio > 0) {
            hpBonus = hpRatio * target.getMaxHealth();
            if (!(target instanceof ServerPlayer)) {
                double cap = num(rule, "monsterPercentCap", 0);
                if (cap > 0) hpBonus = Math.min(hpBonus, cap);
            }
        }
        double amount = layer.pulseDamage(rule, floor, hpBonus, target.getHealth(),
                EngineV2Mechanics.heroTarget(target) ? target.getMaxHealth() : 0, mechanic.equals("poison"));
        if (amount > 0) ArenaServer.damage(layer.source, target, amount, switch (mechanic) {
            case "poison" -> "magic_poison_periodic";
            case "wither" -> "magic_wither_periodic";
            default -> "magic_periodic";
        }, false);
    }
    public static void tick(long raw) {
        for (var target : List.copyOf(STATES.keySet())) {
            if (!target.isAlive() || target.isRemoved()) { clear(target); continue; }
            if (MatchRooms.paused(target)) continue;
            long now = MatchRooms.localTime(target, raw);
            var states = STATES.get(target);
            if (states == null) continue;
            boolean fixed = fixedControl(target);
            if (fixed && target instanceof ServerPlayer player) ServerMotion.interruptControl(player);
            for (String key : List.copyOf(states.keySet())) {
                var r = rule(key); var layers = states.get(key);
                if (layers == null) continue;
                if (r == null) { states.remove(key); continue; }
                int step = EngineClock.legacyTicksToEngine(integer(r, "decayStacksEvery", 0));
                if (step > 0) for (Layer candidate : layers) if (candidate.until <= now && candidate.stacks > 1) {
                    int lost = (int)Math.min(candidate.stacks - 1, 1 + (now - candidate.until) / step);
                    candidate.stacks -= lost;
                    candidate.until += (long)lost * step;
                }
                layers.removeIf(l -> l.until <= now || !l.valid() || l.source.level() != target.level());
                if (layers.isEmpty()) { states.remove(key); continue; }
                var layer = best(target, key); if (layer == null) continue;
                String m = mechanic(key);
                if (m.equals("missing_health_regen")) {
                    for (Layer recovery : List.copyOf(layers)) if (activeLayer(target, key, recovery, now)
                            && recovery.pulse != null && recovery.pulse.claim(now, recovery.until)) {
                        double missing = Math.max(0, target.getMaxHealth() - target.getHealth());
                        if (missing > 0) ArenaServer.heal(recovery.source, target, missing * recovery.power * recovery.stacks);
                    }
                    continue;
                }
                if (m.equals("ignite") && (target.hasEffect(MobEffects.FIRE_RESISTANCE) || ArenaSummons.fireImmune(target))) { states.remove(key); continue; }
                if (layer.pulse != null && layer.pulse.claim(now, layer.until)) {
                    if (DOT.contains(m)) {
                        if (key.equals("poison") && layers.size() > 1) {
                            // Claim once. A callback can cleanse, replace a dose, or change the target's health.
                            for (var dose : List.copyOf(layers)) {
                                if (STATES.get(target) != states || states.get(key) != layers || !target.isAlive()) break;
                                if (layers.contains(dose) && activeLayer(target, key, dose, now)) damagePulse(target, dose, m, r);
                            }
                        } else damagePulse(target, layer, m, r);
                        // Death and kill callbacks may have removed or replaced this status map.
                        if (STATES.get(target) != states) break;
                    } else if (SilverfishEffects.DRAIN.equals(key) && target instanceof ServerPlayer p) {
                        SilverfishEffects.drain(layer.source, p, layer.power * layer.stacks);
                        if (STATES.get(target) != states) break;
                    } else if (m.equals("resource_drain") && target instanceof ServerPlayer p) {
                        double before = ArenaServer.resource(p);
                        ArenaServer.resource(p, -layer.power * layer.stacks);
                        ArenaHitFeedback.benefit(layer.source, p, p, "resource", ArenaServer.resource(p) - before, "drain");
                    }
                }
                if (Set.of("charm", "fear", "taunt", "grab", "berserk").contains(m) && (m.equals("grab") || !fixed) && !has(target, "airborne")) {
                    var lane = MatchUnits.laneMotion(layer.source, target);
                    LivingEntity berserkAlly = m.equals("berserk") ? forcedTarget(target) : null;
                    Vec3 destination = m.equals("berserk") && berserkAlly != null ? berserkAlly.position()
                            : m.equals("grab") && layer.anchor != null ? layer.anchor : layer.source.position();
                    var direction = destination.subtract(target.position()).multiply(1, 0, 1).normalize();
                    if (m.equals("fear")) direction = direction.scale(-1);
                    if (target instanceof ServerPlayer player) {
                        if (!m.equals("grab") || !ServerMotion.active(player))
                            ServerMotion.steer(player, direction, m.equals("grab") ? .35 : .09);
                    } else if (m.equals("grab") && layer.anchor != null) {
                        Vec3 remaining = destination.subtract(target.position()).multiply(1, 0, 1);
                        Vec3 stepMove = remaining.scale(1.0 / Math.max(1, layer.until - now));
                        double maxStep = EngineClock.perLegacyTickToEngine(1.5);
                        if (stepMove.lengthSqr() > maxStep * maxStep) stepMove = stepMove.normalize().scale(maxStep);
                        Vec3 next = target.position().add(stepMove);
                        if (lane != null) {
                            lane.carry(next);
                            continue;
                        }
                        if (target.level().hasChunkAt(net.minecraft.core.BlockPos.containing(next))
                                && target.level().getWorldBorder().isWithinBounds(net.minecraft.core.BlockPos.containing(next)))
                            target.move(net.minecraft.world.entity.MoverType.SELF, stepMove);
                        target.setDeltaMovement(0, target.getDeltaMovement().y, 0); target.hurtMarked = true;
                    } else if (lane != null) {
                        lane.steer(direction.scale(EngineClock.perLegacyTickToEngine(m.equals("grab") ? .35 : .09)));
                    } else { target.setDeltaMovement(direction.scale(EngineClock.perLegacyTickToEngine(.09)).add(0, target.getDeltaMovement().y, 0)); target.hurtMarked = true; }
                }
                if (Set.of("root", "tether", "stun", "suppression", "sleep").contains(m) && layer.anchor != null) {
                    // Lane AI already honors movement locks. Do not teleport a stunned unit
                    // back to its pre-impact anchor after a wall slam or a knock-up.
                    if (has(target, "grab") || MatchUnits.laneMotion(layer.source, target) != null) {
                        layer.anchor = target.position();
                        continue;
                    }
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
            if (STATES.get(target) != states) continue;
            if (states.isEmpty()) STATES.remove(target);
            movement(target); visibility(target); present(target);
        }
        TAGS.entrySet().removeIf(row -> {
            var target = row.getKey();
            if (!target.isAlive() || target.isRemoved()) return true;
            long now = MatchRooms.localTime(target, raw);
            row.getValue().values().removeIf(stamp -> now - stamp > EngineClock.legacyTicksToEngine(2400));
            return row.getValue().isEmpty();
        });
        StatusCountSync.tick(raw);
        ArenaShields.tick(raw);
    }
    public static void shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode, double decay, int charges, long now) {
        shield(source, target, amount, duration, mode, decay, charges, now, "");
    }
    public static void shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode, double decay, int charges, long now, String skill) {
        shield(source, target, amount, duration, mode, decay, charges, now, skill, "", "universal", "replace", false, false);
    }
    public static boolean shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode,
                                 double decay, int charges, long now, String skill, String key, String type,
                                 String stackPolicy, boolean passive) {
        return shield(source, target, amount, duration, mode, decay, charges, now, skill, key, type, stackPolicy, passive, false);
    }
    public static boolean shield(ServerPlayer source, LivingEntity target, double amount, int duration, String mode,
                                 double decay, int charges, long now, String skill, String key, String type,
                                 String stackPolicy, boolean passive, boolean projectileOnly) {
        // Anti-heal affects healing, not the strength of newly created shields.
        amount *= 1 + Math.max(-1, ArenaServer.stat(source, "heal_shield_power") + RuneEffects.aidBonus(source, target));
        if (SeasonGear.has(target,"visage")) amount *= 1.25;
        amount *= AssassinGear.shieldScale(target);
        String hero = ArenaServer.heroId(source); var definition = ArenaCatalog.snapshot().skill(hero, skill);
        if (definition != null && RuneEffects.selected(source,"axiom")) amount *= SorceryRunes.axiomMultiplier(definition);
        String suffix = type.equals("physical_block") || type.equals("damage_block") ? "格挡" : "护盾";
        String name = definition == null ? suffix : str(definition, "name", "技能") + " · " + suffix;
        boolean added = ArenaShields.add(source, target, amount, duration, mode, decay, charges, now, skill, key,
                type, stackPolicy, passive, name, projectileOnly);
        if (added && target instanceof ServerPlayer player) {
            Gear recipient = SeasonGear.get(player);
            if (recipient != null) recipient.effect(ResolveRunes.class).shielded(recipient,amount);
        }
        if (added) SeasonGear.aid(source,target,amount,true);
        return added;
    }
    public static boolean breakShield(LivingEntity target, double amount) {
        return ArenaShields.breakShield(target, amount);
    }
    public static double shieldAmount(LivingEntity target) { return ArenaShields.amount(target); }
    public static ShieldHit planShield(LivingEntity target, double amount, String kind, boolean spell,
                                       boolean projectile, boolean ignoreShield) {
        return new ShieldHit(ArenaShields.plan(target, amount, kind, spell, projectile, ignoreShield));
    }
    public static ShieldHit planShield(LivingEntity target, double amount, String kind, boolean spell,
                                       boolean projectile, boolean ignoreShield, LivingEntity attacker, Vec3 incomingOrigin) {
        return new ShieldHit(ArenaShields.plan(target, amount, kind, spell, projectile, ignoreShield, attacker));
    }
    public static boolean blockSpell(ServerPlayer source, LivingEntity target) {
        return source != target && ArenaFields.recipient(source, target, "enemy")
                && (ArenaShields.block(target, ArenaShields.Type.SPELL)
                    || target instanceof ServerPlayer player && SeasonGear.blockSpell(player));
    }
    public static boolean interceptProjectile(LivingEntity target) {
        return ArenaShields.block(target, ArenaShields.Type.PROJECTILE);
    }
    public static boolean interceptProjectile(LivingEntity attacker, LivingEntity target, Vec3 incomingOrigin) {
        return V19SignatureMechanics.reflectProjectile(attacker, target)
                || EngineV2Mechanics.interceptProjectile(attacker, target, incomingOrigin)
                || interceptProjectile(target);
    }
    public static void clearSource(ServerPlayer source) {
        // A match knockout drops the hero's transient skill state. A summoner debuff already
        // applied to an opponent belongs to that opponent until its own expiry or cleanse.
        boolean knockout = !source.isRemoved() && !source.hasDisconnected() && MatchParticipant.waiting(source);
        for (var target : List.copyOf(STATES.keySet())) {
            var states = STATES.get(target);
            if (states == null) continue;
            boolean changed = false;
            for (var layers : states.values()) changed |= layers.removeIf(l -> l.source == source
                    && !(knockout && SummonerRuntime.survivesKnockout(l.lease)));
            if (!changed) continue;
            states.values().removeIf(List::isEmpty);
            if (states.isEmpty()) STATES.remove(target);
            movement(target); visibility(target); present(target);
        }
        ArenaShields.clearSource(source);
    }
    public static void clear(LivingEntity target) { STATES.remove(target); TAGS.remove(target); ArenaShields.clear(target); movement(target); visibility(target); present(target); }
    public static void reset() { for (var target : List.copyOf(STATES.keySet())) clear(target); ArenaShields.reset(); for (var target : List.copyOf(CONCEALED)) visibility(target); TAGS.clear(); PRESENTED.clear(); StatusCountSync.reset(); }
    public static JsonArray reading(LivingEntity target) {
        return reading(target, true);
    }
    static JsonArray reading(LivingEntity target, boolean includePrivate) {
        long clock = ArenaServer.now(target);
        var out = new JsonArray(); var states = STATES.get(target);
        if (states != null) for (String key : states.keySet()) {
            var l = best(target, key); if (l == null) continue;
            var r = rule(key);
            if (!includePrivate && bool(r, "privateMark", false)) continue;
            var row = new JsonObject(); row.addProperty("id", key);
            row.addProperty("name", str(r, "name", key)); row.addProperty("kind", str(r, "kind", "buff"));
            row.addProperty("description", str(r, "description", "")); row.addProperty("duration", Math.max(1, l.until - l.born));
            row.addProperty("maxDuration", Math.max(1, l.until - l.born)); row.addProperty("started", l.born);
            row.addProperty("color", str(r, "color", hostile(r) ? "#E37575" : "#81C8A7"));
            row.addProperty("remaining", Math.max(0, l.until - clock)); row.addProperty("stacks", stacks(target, key, l)); row.addProperty("shield", 0); out.add(row);
        }
        for (var s : ArenaShields.layers(target)) {
            var row = new JsonObject(); row.addProperty("id", s.skill.isEmpty() ? "shield" : s.skill); row.addProperty("hero", s.hero); row.addProperty("icon", s.skill.isEmpty() ? "shield" : "skill:" + s.hero + "|" + s.skill); row.addProperty("name", s.name); row.addProperty("kind", "buff");
            row.addProperty("description", switch (s.type) {
                case UNIVERSAL -> "吸收物理、魔法与真实伤害。";
                case MAGIC -> "仅吸收魔法伤害。";
                case BLACK -> "仅吸收魔法伤害，存续时阻止新控制，不解除已生效控制。";
                case PHYSICAL -> s.projectileOnly ? "仅吸收飞行弹道造成的物理伤害。" : "仅吸收物理伤害。";
                case SPELL -> "抵挡一次敌方技能及其附带效果。";
                case PROJECTILE -> s.capacity() ? "仅吸收敌方弹道造成的伤害，护盾耗尽后剩余伤害仍会命中。" : "拦截命中自己的敌方弹道。";
                case PHYSICAL_BLOCK -> "完整阻断下一次独立物理伤害后消耗；没有护盾容量，魔法或真实伤害不消耗此架势。";
                case DAMAGE_BLOCK -> "完整阻断下一次独立伤害后消耗；没有护盾容量。持续伤害的一次结算也会消耗架势。";
            });
            row.addProperty("duration", s.until == Long.MAX_VALUE ? 0 : s.until - s.born);
            row.addProperty("maxDuration", s.until == Long.MAX_VALUE ? 0 : s.until - s.born); row.addProperty("started", s.born);
            row.addProperty("shieldType", s.type.key); row.addProperty("color", s.type.color); row.addProperty("maxShield", s.maximum);
            row.addProperty("remaining", s.until == Long.MAX_VALUE ? -1 : Math.max(0, s.until - clock));
            row.addProperty("stacks", s.charges > 0 ? s.charges : 1); row.addProperty("shield", s.capacity() ? s.amount : 0); out.add(row);
        }
        return out;
    }
}
