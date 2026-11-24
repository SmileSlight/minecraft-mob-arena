package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.Vector;
import dev.mobarena.combat.api.scope.ScopeLease;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Shared, bounded state store. Combat, appearance and UI read the same unexpired entries. */
final class SkillStatus implements Listener {
    static final String MECHANICS = "none slow root tether grounded stun silence disarm suppression airborne grab"
            + " charm fear taunt sleep blind weaken grievous attack_slow ignite poison wither break_passive"
            + " armor_break mr_break resource_drain mark haste attack_haste lifesteal spellvamp damage_boost"
            + " exposed cc_immune magic_immune invulnerable ethereal invisible camouflage";
    private static final Set<String> CONTROL = Set.of("slow", "root", "tether", "grounded", "stun", "silence",
            "disarm", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private static final Set<String> FIXED_TIME = Set.of("suppression", "airborne", "grab");
    private static final Set<String> HARD = Set.of("stun", "suppression", "airborne", "grab", "charm", "fear", "taunt", "sleep");
    private static final Set<String> FULL_LOCK = Set.of("stun", "suppression", "sleep");
    private static final Set<String> HORIZONTAL_LOCK = Set.of("root", "tether", "airborne", "grab");
    private static final Set<String> DOT = Set.of("ignite", "poison", "wither");
    private static final Set<String> CONCEAL = Set.of("invisible", "camouflage");
    private static final Set<String> FORCED = Set.of("grab", "charm", "fear", "taunt");
    private static final Set<String> SOFT = Set.of("slow", "grounded", "blind", "attack_slow");
    private static final Set<String> OFFENSIVE = Set.of("attack_damage", "attack_speed", "crit_chance",
            "crit_multiplier", "armor_penetration", "magic_penetration", "life_steal", "ability_power",
            "spell_vamp", "attack_range");
    private static final Set<String> OFFENSIVE_MECHANICS = Set.of("attack_haste", "lifesteal", "spellvamp", "damage_boost");

    /** Leased aura layers never dominate or delete another source's ordinary application. */
    static final class Layer {
        final long until;
        final UUID source;
        final boolean reaction, passive, objectSource;
        final double strength, statScale;
        final String lease, profession;
        final int stacks;
        long next, pulseAt;

        Layer(long until, UUID source, boolean reaction, double strength, long now, int interval,
              String lease, double statScale, int stacks, boolean passive, String profession, boolean objectSource) {
            this.until = until;
            this.source = source;
            this.reaction = reaction;
            this.strength = strength;
            this.lease = lease;
            this.statScale = statScale;
            this.stacks = stacks;
            this.passive = passive;
            this.profession = profession;
            this.objectSource = objectSource;
            next = now + interval;
            pulseAt = now;
        }

        double score() { return strength > 0 ? strength * stacks : statScale * stacks; }
    }

    static final class BuffStack {
        final List<Layer> layers = new ArrayList<>();
        boolean friendly;

        Layer current(long now) {
            Layer best = null;
            for (Layer row : layers) if (row.until > now && (best == null || row.score() > best.score()
                    || row.score() == best.score() && row.until > best.until)) best = row;
            return best;
        }
    }

    private record TagGate(String tag, String activationBuff, double window) {}
    private record Procs(Set<String> buffs, List<TagGate> tags) {}
    private record Slow(double strength, long until, UUID source) {}
    private record Applying(UUID target, UUID source, String key, String lease) {}
    static final int WEAPON = 1, AURA = 2;

    private final MobCorePlugin plugin;
    private final NamespacedKey slowKey;
    private final Map<UUID, Map<String, BuffStack>> buffs = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Long>> tags = new HashMap<>();
    private final Map<UUID, List<Slow>> slows = new HashMap<>();
    private final Map<Model.Profession, Procs> procs = new IdentityHashMap<>();
    private final Map<UUID, Boolean> concealed = new HashMap<>();
    private final Map<UUID, Integer> visibility = new HashMap<>();
    private final Map<UUID, Long> passiveBlockedUntil = new HashMap<>();
    private final Set<Applying> applying = new HashSet<>();
    private int count;
    private long clock, maxTagAge;
    private Model.Catalog forCatalog;

    SkillStatus(MobCorePlugin plugin) {
        this.plugin = plugin;
        slowKey = new NamespacedKey(plugin, "skill_slow");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    static boolean isControl(String mechanic) { return CONTROL.contains(mechanic); }

    boolean addBuff(LivingEntity entity, Model.Effect effect, long now) {
        return addBuff(entity instanceof Player p ? p : null, entity, effect, 0, false, now);
    }

    boolean addBuff(Player source, LivingEntity entity, Model.Effect effect, double amount, boolean reaction, long now) {
        return addBuff(source, entity, effect, amount, reaction, false, now);
    }

    boolean addBuff(Player source, LivingEntity entity, Model.Effect effect, double amount, boolean reaction, boolean passive, long now) {
        var rule = plugin.catalog().buffs().get(effect.key());
        if (rule == null) return false;
        return add(source, entity, effect.key(), amount > 0 ? amount : rule.strength(),
                effect.duration() > 0 ? effect.duration() : rule.duration(), effect.stacks(), reaction, "", 1, passive, false, false, now);
    }

    boolean addObjectBuff(Player source, LivingEntity target, Model.Effect effect, double amount, long now) {
        var rule = plugin.catalog().buffs().get(effect.key());
        if (rule == null) return false;
        return add(source, target, effect.key(), amount > 0 ? amount : rule.strength(),
                effect.duration() > 0 ? effect.duration() : rule.duration(), effect.stacks(), false, "", 1, false, false, true, now);
    }

    boolean addAura(Player source, LivingEntity target, String key, double strength, int duration,
                    int stacks, String lease, double statScale, long now) {
        if (lease == null || lease.isEmpty() || lease.length() > 192 || statScale < 0 || !Double.isFinite(statScale)) return false;
        return add(source, target, key, strength, duration, stacks, false, lease, statScale, false, false, false, now);
    }

    private boolean add(Player source, LivingEntity entity, String key, double strength, int duration,
                        int stacks, boolean reaction, String lease, double statScale, boolean passive, boolean stance,
                        boolean objectSource, long now) {
        Model.Buff rule = plugin.catalog().buffs().get(key);
        if (rule == null || entity.isDead() || !entity.isValid() || !Double.isFinite(strength)) return false;
        String mechanic = rule.mechanic();
        double power = normalizedStrength(mechanic, strength);
        if (CONCEAL.contains(mechanic) && (!(entity instanceof Player) || !plugin.supportsCombatVisibility())) return false;
        if (hostile(rule) && immune(entity, mechanic, now)) return false;
        if (duration > 0 && lease.isEmpty() && rule.tenacity() && CONTROL.contains(mechanic) && !FIXED_TIME.contains(mechanic))
            duration = plugin.combat().controlTicks(entity, duration);
        if (duration <= 0 && (lease.isEmpty() && !stance || duration != -1)) return false;
        UUID owner = source == null ? entity.getUniqueId() : source.getUniqueId();
        ScopeLease targetLife = plugin.combatActor(entity).classScope().lease();
        ScopeLease sourceLife = source == null ? null : plugin.combatActor(source).classScope().lease();
        String sourceProfession = source == null ? "" : plugin.state().profession(source);
        Map<String, BuffStack> previousStates = buffs.get(entity.getUniqueId());
        BuffStack existing = previousStates == null ? null : previousStates.get(key);
        if (!lease.isEmpty() && duration == -1 && existing != null) {
            for (Layer prior : existing.layers) if (prior.lease.equals(lease) && prior.until == Long.MAX_VALUE
                    && prior.source.equals(owner) && prior.strength == power && prior.statScale == statScale
                    && prior.stacks == Math.clamp(stacks, 1, rule.maxStacks()) && prior.profession.equals(sourceProfession)) return true;
        }
        StatusApplyEvent event = new StatusApplyEvent(source, entity, key, mechanic, power, duration,
                Math.clamp(stacks, 1, rule.maxStacks()), lease, statScale);
        Applying token = new Applying(entity.getUniqueId(), owner, key, lease);
        if (applying.size() >= 64 || !applying.add(token)) return false;
        boolean current;
        try { Bukkit.getPluginManager().callEvent(event); current = applying.contains(token); }
        finally { applying.remove(token); }
        if (!current || !targetLife.valid() || sourceLife != null && !sourceLife.valid()) return false;
        if (event.isCancelled()) {
            if (!lease.isEmpty()) clearAuraLease(entity, lease, now);
            return false;
        }
        if (rule != plugin.catalog().buffs().get(key) || entity.isDead() || !entity.isValid()
                || source != null && !sourceValid(source, entity, sourceProfession, objectSource)) return false;
        if (hostile(rule) && immune(entity, mechanic, now)) return false;
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        if (active == null) {
            if (buffs.size() >= 1024 || count >= 4096) return false;
            active = new LinkedHashMap<>();
            buffs.put(entity.getUniqueId(), active);
        }
        BuffStack group = active.get(key);
        if (group == null) {
            if (active.size() >= 64 || count >= 4096) return false;
            active.put(key, group = new BuffStack());
            count++;
        }
        group.layers.removeIf(row -> row.until <= now);
        Layer primary = group.current(now);
        long next = primary == null ? now + rule.interval() : primary.next;
        long pulseAt = primary == null ? now : primary.pulseAt;
        long until = duration == -1 ? Long.MAX_VALUE : now + duration;
        int layerStacks = Math.clamp(stacks, 1, rule.maxStacks());
        if (!lease.isEmpty()) {
            Layer leased = group.layers.stream().filter(row -> row.lease.equals(lease)).findFirst().orElse(null);
            if (leased != null && until == Long.MAX_VALUE && leased.until == Long.MAX_VALUE
                    && leased.source.equals(owner) && leased.strength == power && leased.statScale == statScale
                    && leased.stacks == layerStacks && leased.profession.equals(source == null ? "" : plugin.state().profession(source)))
                return true;
            next = leased == null ? now + rule.interval() : leased.next;
            pulseAt = leased == null ? now : leased.pulseAt;
            group.layers.removeIf(row -> row.lease.equals(lease));
            if (group.layers.stream().filter(row -> !row.lease.isEmpty()).count() >= 16) return false;
        } else if (rule.maxStacks() > 1) {
            Layer previous = group.layers.stream().filter(row -> row.lease.isEmpty() && row.until > now).findFirst().orElse(null);
            layerStacks = Math.min(rule.maxStacks(), (previous == null ? 0 : previous.stacks) + stacks);
            group.layers.removeIf(row -> row.lease.isEmpty());
        } else {
            boolean dominated = false;
            for (Layer row : group.layers) if (row.lease.isEmpty() && row.strength >= power && row.until >= until) dominated = true;
            if (dominated) return true;
            group.layers.removeIf(row -> row.lease.isEmpty() && row.strength <= power && row.until <= until);
            if (group.layers.stream().filter(row -> row.lease.isEmpty()).count() >= 16) return false;
        }
        Layer added = new Layer(until, owner, reaction, power, now, rule.interval(), lease, statScale,
                layerStacks, passive, sourceProfession, objectSource);
        added.next = next;
        added.pulseAt = pulseAt;
        group.layers.add(added);
        group.friendly = !hostile(rule);
        if (mechanic.equals("cc_immune")) cleanse(entity, "control", now);
        else if (mechanic.equals("magic_immune")) cleanse(entity, "debuff", now);
        else if (mechanic.equals("invulnerable")) removeNegative(entity, true);
        if (mechanic.equals("airborne") && lease.isEmpty())
            entity.setVelocity(entity.getVelocity().setY(power));
        refreshMovement(entity, now);
        updateVisibility(entity, now);
        sync(entity);
        return true;
    }

    private boolean sourceValid(Player source, LivingEntity target, String profession, boolean objectSource) {
        if (source == null || !source.isOnline() || source.isDead() || source.getWorld() != target.getWorld()) return false;
        boolean permitted = plugin.hasActiveHeroPermission(source);
        return profession.equals(plugin.state().profession(source))
                && (permitted || objectSource && profession.isEmpty());
    }

    boolean clearAuraLease(LivingEntity entity, String lease, long now) {
        var active = buffs.get(entity.getUniqueId());
        if (active == null) return false;
        boolean changed = false;
        for (String key : List.copyOf(active.keySet())) {
            BuffStack group = active.get(key);
            if (group.layers.removeIf(row -> row.lease.equals(lease))) changed = true;
            if (group.layers.isEmpty() && active.remove(key) != null) count--;
        }
        if (active.isEmpty()) buffs.remove(entity.getUniqueId());
        if (changed) { refreshMovement(entity, now); updateVisibility(entity, now); sync(entity); }
        return changed;
    }

    boolean releaseAuraLease(LivingEntity entity, String lease, int linger, long now) {
        if (linger <= 0) return clearAuraLease(entity, lease, now);
        var active = buffs.get(entity.getUniqueId());
        if (active == null) return false;
        boolean changed = false;
        for (var row : active.entrySet()) {
            var rule = plugin.catalog().buffs().get(row.getKey());
            int duration = Math.min(1200, linger);
            if (rule != null && rule.tenacity() && CONTROL.contains(rule.mechanic()) && !FIXED_TIME.contains(rule.mechanic()))
                duration = plugin.combat().controlTicks(entity, duration);
            var layers = row.getValue().layers;
            for (int i = 0; i < layers.size(); i++) {
                Layer layer = layers.get(i);
                if (!layer.lease.equals(lease)) continue;
                Layer timed = new Layer(now + duration, layer.source, layer.reaction, layer.strength, now,
                        rule == null ? 20 : rule.interval(), layer.lease, layer.statScale, layer.stacks, layer.passive,
                        layer.profession, layer.objectSource);
                timed.next = layer.next;
                timed.pulseAt = layer.pulseAt;
                layers.set(i, timed);
                changed = true;
            }
        }
        if (changed) { refreshMovement(entity, now); updateVisibility(entity, now); sync(entity); }
        return changed;
    }

    boolean toggleBuff(Player owner, Model.Effect effect, long now) {
        return toggleBuff(owner, effect, effect.amount(), false, now);
    }

    boolean toggleBuff(Player owner, Model.Effect effect, double amount, boolean passive, long now) {
        Model.Buff rule = plugin.catalog().buffs().get(effect.key());
        if (rule == null) return false;
        if (stacks(owner, effect.key(), now) > 0) {
            removeBuff(owner, effect.key());
            plugin.hint(owner, "已离开「" + rule.name() + "」");
            return true;
        }
        if (!add(owner, owner, effect.key(), amount > 0 ? amount : rule.strength(), -1, effect.stacks(),
                false, "", 1, passive, true, false, now)) return false;
        plugin.hint(owner, "进入「" + rule.name() + "」");
        return true;
    }

    int appearance(Player player, Model.Profession profession, long now) {
        var active = buffs.get(player.getUniqueId());
        var recent = tags.get(player.getUniqueId());
        int style = 0;
        Procs rules = profession == null ? null : procs.computeIfAbsent(profession, SkillStatus::procRules);
        if (active != null) for (var row : active.entrySet()) {
            if (effective(player, row.getValue(), now) == null || !row.getValue().friendly) continue;
            var template = plugin.catalog().buffs().get(row.getKey());
            if (template == null) continue;
            boolean weapon = rules != null && rules.buffs().contains(row.getKey()) || OFFENSIVE_MECHANICS.contains(template.mechanic());
            boolean body = false, beneficial = template.stats().isEmpty();
            for (var stat : template.stats().entrySet()) {
                if (stat.getValue() <= 0) continue;
                beneficial = true;
                if (OFFENSIVE.contains(stat.getKey())) weapon = true;
                else body = true;
            }
            if (!beneficial) continue;
            if (weapon) style |= WEAPON;
            if (body || !weapon) style |= AURA;
        }
        if (recent != null && rules != null) for (var gate : rules.tags()) {
            Long since = recent.get(gate.tag());
            if (since != null && now - since <= gate.window()
                    && (gate.activationBuff().isEmpty() || stacks(player, gate.activationBuff(), now) > 0)) style |= WEAPON;
        }
        if (profession != null) for (var potion : player.getActivePotionEffects()) {
            var type = potion.getType();
            if (type == org.bukkit.potion.PotionEffectType.STRENGTH || type == org.bukkit.potion.PotionEffectType.HASTE) style |= WEAPON;
            else if (type.getEffectCategory() == org.bukkit.potion.PotionEffectType.Category.BENEFICIAL
                    || type == org.bukkit.potion.PotionEffectType.LEVITATION) style |= AURA;
        }
        return style;
    }

    private static Procs procRules(Model.Profession profession) {
        Procs rules = new Procs(new HashSet<>(), new ArrayList<>());
        for (var skill : profession.skills().values()) {
            if (!Set.of("attack", "cast", "variant").contains(skill.trigger())) continue;
            if (!skill.activationBuff().isEmpty()) rules.buffs().add(skill.activationBuff());
            procCondition(skill.condition(), rules, skill.activationBuff(), true);
            for (var effect : skill.effects()) procCondition(effect.condition(), rules, skill.activationBuff(), true);
        }
        return rules;
    }

    private static void procCondition(Model.Condition c, Procs rules, String activation, boolean positive) {
        if (positive && c.subject().equals("self")) {
            if (c.type().equals("buff")) rules.buffs().add(c.key());
            if (c.type().equals("effect")) rules.tags().add(new TagGate(c.key(), activation, c.value()));
        }
        for (var child : c.children()) procCondition(child, rules, activation, positive != c.type().equals("not"));
    }

    int stacks(LivingEntity entity, String key, long now) {
        BuffStack entry = buffs.getOrDefault(entity.getUniqueId(), Map.of()).get(key);
        Layer layer = entry == null ? null : effective(entity, entry, now);
        return layer == null ? 0 : layer.stacks;
    }

    boolean any(LivingEntity entity, long now) {
        for (BuffStack group : buffs.getOrDefault(entity.getUniqueId(), Map.of()).values())
            if (effective(entity, group, now) != null) return true;
        for (Slow slow : slows.getOrDefault(entity.getUniqueId(), List.of())) if (slow.until > now) return true;
        return false;
    }

    List<Model.StatusView> reading(LivingEntity entity, long now) {
        List<Model.StatusView> result = new ArrayList<>();
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            Model.Buff rule = plugin.catalog().buffs().get(row.getKey());
            Layer layer = effective(entity, row.getValue(), now);
            if (rule != null && layer != null) result.add(new Model.StatusView(row.getKey(), rule.name(), rule.description(),
                    rule.kind(), rule.mechanic(), layer.until == Long.MAX_VALUE ? -1 : layer.until - now, layer.stacks,
                    layer.strength, rule.visual(), rule.color(), rule.icon(), rule.priority(), layer.statScale));
        }
        Slow strongest = null;
        for (Slow row : slows.getOrDefault(entity.getUniqueId(), List.of())) if (row.until > now && (strongest == null
                || row.strength > strongest.strength || row.strength == strongest.strength && row.until > strongest.until)) strongest = row;
        if (strongest != null) result.add(new Model.StatusView("legacy_slow", "减速", "移动速度降低", "debuff", "slow",
                strongest.until - now, 1, strongest.strength, "", "#92C6E8", "BLUE_ICE", 35));
        result.sort(Comparator.comparingInt(Model.StatusView::priority).reversed().thenComparing(Model.StatusView::key));
        return List.copyOf(result);
    }

    boolean has(LivingEntity entity, String mechanic, long now) {
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            Model.Buff rule = plugin.catalog().buffs().get(row.getKey());
            if (rule != null && rule.mechanic().equals(mechanic) && effective(entity, row.getValue(), now) != null) return true;
        }
        return false;
    }

    double strength(LivingEntity entity, String mechanic, long now) {
        double result = 0;
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            Model.Buff rule = plugin.catalog().buffs().get(row.getKey());
            Layer layer = effective(entity, row.getValue(), now);
            if (rule != null && rule.mechanic().equals(mechanic) && layer != null) result = Math.max(result, layer.strength * layer.stacks);
        }
        return result;
    }

    double bonus(LivingEntity entity, String stat, long now) {
        double result = 0;
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            Model.Buff template = plugin.catalog().buffs().get(row.getKey());
            Layer layer = effective(entity, row.getValue(), now);
            if (template != null && layer != null) result += layer.stacks * layer.statScale * template.stats().getOrDefault(stat, 0d);
        }
        result += switch (stat) {
            case "armor" -> -strength(entity, "armor_break", now);
            case "magic_resist" -> -strength(entity, "mr_break", now);
            case "life_steal" -> strength(entity, "lifesteal", now);
            case "spell_vamp" -> strength(entity, "spellvamp", now);
            default -> 0;
        };
        return result;
    }

    double statMultiplier(LivingEntity entity, String stat, long now) {
        return stat.equals("attack_speed") ? (1 + strength(entity, "attack_haste", now))
                * (1 - Math.clamp(strength(entity, "attack_slow", now), 0, .9)) : 1;
    }

    private Layer effective(LivingEntity entity, BuffStack group, long now) {
        if (passiveBlockedUntil.getOrDefault(entity.getUniqueId(), 0L) <= now) return group.current(now);
        Layer best = null;
        for (Layer row : group.layers) if (row.until > now && !(row.passive && row.source.equals(entity.getUniqueId()))
                && (best == null || row.score() > best.score() || row.score() == best.score() && row.until > best.until)) best = row;
        return best;
    }

    double outgoing(LivingEntity entity, long now) {
        return (1 + strength(entity, "damage_boost", now)) * (1 - Math.clamp(strength(entity, "weaken", now), 0, 1));
    }

    double incoming(LivingEntity entity, String kind, long now) {
        return (1 + strength(entity, "exposed", now)) * (kind.equals("magic") && has(entity, "ethereal", now) ? 1.35 : 1);
    }

    double recovery(LivingEntity entity, long now) { return 1 - Math.clamp(strength(entity, "grievous", now), 0, 1); }

    boolean damageImmune(LivingEntity entity, String kind, long now) {
        return has(entity, "invulnerable", now) || kind.equals("magic") && has(entity, "magic_immune", now)
                || kind.equals("physical") && has(entity, "ethereal", now);
    }

    private boolean immune(LivingEntity entity, String mechanic, long now) {
        if (has(entity, "invulnerable", now)) return true;
        if (mechanic.equals("suppression")) return false;
        return has(entity, "magic_immune", now) || CONTROL.contains(mechanic) && has(entity, "cc_immune", now);
    }

    boolean canAttack(LivingEntity entity, boolean forced, long now) {
        if (has(entity, "disarm", now) || has(entity, "blind", now) || has(entity, "ethereal", now)) return false;
        for (String mechanic : HARD) if ((!forced || !mechanic.equals("taunt")) && has(entity, mechanic, now)) return false;
        return true;
    }

    boolean canCast(LivingEntity entity, long now) {
        if (has(entity, "silence", now)) return false;
        for (String mechanic : HARD) if (has(entity, mechanic, now)) return false;
        return true;
    }

    boolean canDash(LivingEntity entity, long now) {
        if (has(entity, "grounded", now) || has(entity, "root", now) || has(entity, "tether", now)) return false;
        for (String mechanic : HARD) if (has(entity, mechanic, now)) return false;
        return true;
    }

    boolean canDisplace(LivingEntity entity, long now) {
        return !has(entity, "invulnerable", now) && !has(entity, "cc_immune", now)
                && !has(entity, "suppression", now) && !has(entity, "grab", now);
    }

    boolean removeBuff(LivingEntity entity, String key) {
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        if (active == null || active.remove(key) == null) return false;
        count--;
        if (active.isEmpty()) buffs.remove(entity.getUniqueId());
        refreshMovement(entity, clock);
        updateVisibility(entity, clock);
        sync(entity);
        return true;
    }

    boolean cleanse(LivingEntity entity, String mode, long now) {
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        boolean changed = false;
        if (active != null) {
            for (String key : List.copyOf(active.keySet())) {
                var rule = plugin.catalog().buffs().get(key);
                if (rule == null || rule.mechanic().equals("suppression")) continue;
                boolean matches = switch (mode) {
                    case "soft" -> SOFT.contains(rule.mechanic());
                    case "control" -> CONTROL.contains(rule.mechanic());
                    case "all", "debuff" -> hostile(rule);
                    default -> false;
                };
                if (matches && active.remove(key) != null) { count--; changed = true; }
            }
            if (active.isEmpty()) buffs.remove(entity.getUniqueId());
        }
        if (Set.of("all", "debuff", "control", "soft").contains(mode) && slows.remove(entity.getUniqueId()) != null) changed = true;
        if (changed) { refreshMovement(entity, now); updateVisibility(entity, now); sync(entity); }
        return changed;
    }

    private void removeNegative(LivingEntity entity, boolean suppression) {
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        if (active != null) for (String key : List.copyOf(active.keySet())) {
            var rule = plugin.catalog().buffs().get(key);
            if (rule != null && hostile(rule) && (suppression || !rule.mechanic().equals("suppression"))
                    && active.remove(key) != null) count--;
        }
        slows.remove(entity.getUniqueId());
    }

    void breakConceal(LivingEntity entity, long now) { removeMechanics(entity, CONCEAL, now); }
    void wake(LivingEntity entity, long now) { removeMechanics(entity, Set.of("sleep"), now); }

    private void removeMechanics(LivingEntity entity, Set<String> mechanics, long now) {
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        if (active == null) return;
        boolean removed = false;
        for (String key : List.copyOf(active.keySet())) {
            var rule = plugin.catalog().buffs().get(key);
            if (rule != null && mechanics.contains(rule.mechanic()) && active.remove(key) != null) { count--; removed = true; }
        }
        if (active.isEmpty()) buffs.remove(entity.getUniqueId());
        if (removed) { refreshMovement(entity, now); updateVisibility(entity, now); sync(entity); }
    }

    void tag(LivingEntity entity, String key, long now) { tags.computeIfAbsent(entity.getUniqueId(), ignored -> new HashMap<>()).put(key, now); }
    boolean recent(LivingEntity entity, String key, double age, long now) {
        Long last = tags.getOrDefault(entity.getUniqueId(), Map.of()).get(key);
        return last != null && now - last <= age;
    }

    boolean slow(LivingEntity entity, double strength, int ticks, long now) {
        return slow(entity instanceof Player p ? p : null, entity, strength, ticks, now);
    }

    boolean slow(Player source, LivingEntity entity, double strength, int ticks, long now) {
        if (entity.getAttribute(Attribute.MOVEMENT_SPEED) == null || strength <= 0 || ticks <= 0 || immune(entity, "slow", now)) return false;
        double capped = Math.min(1, strength);
        String profession = source == null ? "" : plugin.state().profession(source);
        ScopeLease targetLife = plugin.combatActor(entity).classScope().lease();
        ScopeLease sourceLife = source == null ? null : plugin.combatActor(source).classScope().lease();
        StatusApplyEvent event = new StatusApplyEvent(source, entity, "legacy_slow", "slow", capped, ticks, 1, "", 1);
        Applying token = new Applying(entity.getUniqueId(), source == null ? entity.getUniqueId() : source.getUniqueId(), "legacy_slow", "");
        if (applying.size() >= 64 || !applying.add(token)) return false;
        boolean current;
        try { Bukkit.getPluginManager().callEvent(event); current = applying.contains(token); }
        finally { applying.remove(token); }
        if (!current || !targetLife.valid() || sourceLife != null && !sourceLife.valid()
                || event.isCancelled() || !entity.isValid() || entity.isDead() || immune(entity, "slow", now)
                || source != null && !sourceValid(source, entity, profession, false)) return false;
        long until = now + ticks;
        List<Slow> active = slows.computeIfAbsent(entity.getUniqueId(), ignored -> new ArrayList<>());
        for (Slow slow : active) if (slow.strength >= capped && slow.until >= until) return false;
        active.removeIf(slow -> slow.until <= now || slow.strength <= capped && slow.until <= until);
        if (active.size() >= 32) return false;
        active.add(new Slow(capped, until, token.source()));
        refreshMovement(entity, now);
        return true;
    }

    private void refreshMovement(LivingEntity entity, long now) {
        long blockedUntil = 0;
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            var rule = plugin.catalog().buffs().get(row.getKey());
            if (rule != null && rule.mechanic().equals("break_passive"))
                for (Layer layer : row.getValue().layers) blockedUntil = Math.max(blockedUntil, layer.until);
        }
        if (blockedUntil > now) passiveBlockedUntil.put(entity.getUniqueId(), blockedUntil);
        else passiveBlockedUntil.remove(entity.getUniqueId());
        AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        double slow = Math.max(strength(entity, "slow", now), strength(entity, "grounded", now));
        for (Slow row : slows.getOrDefault(entity.getUniqueId(), List.of())) if (row.until > now) slow = Math.max(slow, row.strength);
        double factor = (1 - Math.clamp(slow, 0, 1)) * (1 + strength(entity, "haste", now));
        AttributeModifier previous = speed.getModifier(slowKey);
        if (previous != null && Math.abs(previous.getAmount() - (factor - 1)) < .0000001) return;
        if (previous != null) speed.removeModifier(slowKey);
        if (Math.abs(factor - 1) > .0000001)
            speed.addTransientModifier(new AttributeModifier(slowKey, factor - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (event instanceof PlayerTeleportEvent || event.getTo() == null) return;
        Player player = event.getPlayer();
        boolean full = false, horizontal = false, forced = false;
        for (String mechanic : FULL_LOCK) full |= has(player, mechanic, clock);
        for (String mechanic : HORIZONTAL_LOCK) horizontal |= has(player, mechanic, clock);
        for (String mechanic : FORCED) forced |= has(player, mechanic, clock);
        if (!full && !horizontal && !forced) return;
        Location from = event.getFrom(), to = event.getTo().clone();
        to.setX(from.getX());
        to.setZ(from.getZ());
        if (full || forced) to.setY(from.getY());
        event.setTo(to);
    }

    void tick(long now) {
        clock = now;
        int periodic = 0;
        for (UUID id : List.copyOf(buffs.keySet())) {
            var active = buffs.get(id);
            if (active == null) continue;
            Entity found = Bukkit.getEntity(id);
            if (!(found instanceof LivingEntity entity) || !entity.isValid() || entity.isDead()) {
                var gone = buffs.remove(id);
                if (gone != null) count -= gone.size();
                concealed.remove(id);
                visibility.remove(id);
                passiveBlockedUntil.remove(id);
                continue;
            }
            boolean changed = false;
            for (String key : List.copyOf(active.keySet())) {
                if (buffs.get(id) != active) break;
                BuffStack group = active.get(key);
                Model.Buff rule = plugin.catalog().buffs().get(key);
                if (group == null) continue;
                Layer previous = group.current(now - 1);
                Layer layer = group.current(now);
                if (rule == null || rule.mechanic().equals("ignite")
                        && (entity.isInWater() || has(entity, "magic_immune", now))) {
                    if (active.remove(key) != null) count--;
                    changed = true;
                    continue;
                }
                String mechanic = rule.mechanic();
                if (DOT.contains(mechanic) || mechanic.equals("resource_drain")) {
                    Layer due = previous == null ? layer : previous;
                    // Shadowed layers must not catch up the time when a stronger source was active.
                    for (Layer hidden : group.layers) if (hidden != due) {
                        hidden.pulseAt = now;
                        hidden.next = now + rule.interval();
                    }
                    if (due != null && (due.next <= now || due.until <= now) && periodic < 512) {
                        periodic++;
                        long elapsed = Math.max(0, Math.min(now, due.until) - due.pulseAt);
                        due.pulseAt = Math.min(now, due.until);
                        due.next = now + rule.interval();
                        Player source = Bukkit.getPlayer(due.source);
                        boolean validSource = sourceValid(source, entity, due.profession, due.objectSource);
                        if (buffs.get(id) != active) break;
                        if (active.get(key) != group || !group.layers.contains(due)) continue;
                        if (!validSource) {
                            group.layers.remove(due); changed = true;
                        }
                        else {
                            double amount = due.strength * due.stacks * elapsed / 20d;
                            if (mechanic.equals("resource_drain")) {
                                if (entity instanceof Player p && plugin.combat().canAffectHostile(source, p)) plugin.state().gain(p, -amount);
                            } else if (amount > 0) plugin.combat().hitPeriodic(source, entity, amount, "magic", mechanic.equals("poison"), due.reaction);
                            if (buffs.get(id) != active) break;
                            if (active.get(key) != group) continue;
                        }
                    }
                }
                group.layers.removeIf(row -> row.until <= now);
                layer = group.current(now);
                changed |= layer != previous;
                if (layer == null && active.remove(key) != null) { count--; changed = true; }
            }
            if (buffs.get(id) != active) continue;
            if (active.isEmpty()) buffs.remove(id);
            if (changed) { refreshMovement(entity, now); sync(entity); }
            forceMovement(entity, now);
            if (now % 2 == 0) updateVisibility(entity, now);
        }
        for (UUID id : List.copyOf(slows.keySet())) {
            List<Slow> rows = slows.get(id);
            if (rows == null) continue;
            if (rows.removeIf(entry -> entry.until <= now)) {
                if (rows.isEmpty()) slows.remove(id);
                if (Bukkit.getEntity(id) instanceof LivingEntity entity) refreshMovement(entity, now);
            }
        }
        if (now % 20 == 0) pruneTags(now);
    }

    private void forceMovement(LivingEntity entity, long now) {
        if (has(entity, "stun", now) || has(entity, "suppression", now) || has(entity, "sleep", now)) {
            entity.setVelocity(new Vector());
            return;
        }
        Map<String, BuffStack> active = buffs.getOrDefault(entity.getUniqueId(), Map.of());
        for (var row : active.entrySet()) {
            var rule = plugin.catalog().buffs().get(row.getKey());
            Layer layer = effective(entity, row.getValue(), now);
            if (rule == null || layer == null || !FORCED.contains(rule.mechanic())) continue;
            Entity found = Bukkit.getEntity(layer.source);
            if (!(found instanceof LivingEntity source) || !source.isValid() || source.isDead() || source.getWorld() != entity.getWorld()
                    || source.getLocation().distanceSquared(entity.getLocation()) > 32 * 32) continue;
            Location from = entity.getLocation(), to;
            Vector direction = source.getLocation().toVector().subtract(from.toVector()).setY(0);
            if (direction.lengthSquared() < .0001) direction = SkillSpace.heading(source);
            direction.normalize();
            if (rule.mechanic().equals("grab")) to = source.getLocation().add(SkillSpace.heading(source).multiply(Math.clamp(layer.strength > 0 ? layer.strength : 1.2, .7, 3.5)));
            else {
                if (rule.mechanic().equals("fear")) direction.multiply(-1);
                to = from.clone().add(direction.clone().multiply(.12));
            }
            to.setDirection(direction);
            if (loadedAndSafe(entity, from, to)) {
                boolean moved = entity.teleport(to, PlayerTeleportEvent.TeleportCause.PLUGIN);
                // Teleport listeners may cleanse this control or replace the actor's state.
                if (buffs.get(entity.getUniqueId()) != active || active.get(row.getKey()) != row.getValue()
                        || effective(entity, row.getValue(), now) != layer
                        || !entity.isValid() || entity.isDead() || !source.isValid() || source.isDead()
                        || entity.getWorld() != source.getWorld()) return;
                if (moved) entity.setVelocity(new Vector());
            }
            if (rule.mechanic().equals("taunt") && entity instanceof Player player
                    && source.getLocation().distanceSquared(player.getLocation()) <= 9) plugin.combat().forceBasic(player, source);
            break;
        }
        if (has(entity, "root", now) || has(entity, "tether", now) || has(entity, "airborne", now))
            entity.setVelocity(entity.getVelocity().setX(0).setZ(0));
    }

    private static boolean loadedAndSafe(LivingEntity entity, Location from, Location to) {
        if (from.getWorld() != to.getWorld() || !SkillSpace.loadedBetween(from, to) || !to.getWorld().getWorldBorder().isInside(to)
                || to.getY() < to.getWorld().getMinHeight() || to.getY() + entity.getHeight() >= to.getWorld().getMaxHeight()) return false;
        if (entity instanceof Player p && p.collidesAt(to)) return false;
        Vector delta = to.toVector().subtract(from.toVector());
        return delta.lengthSquared() < .0001 || from.getWorld().rayTraceBlocks(from.clone().add(0, entity.getHeight() / 2, 0),
                delta.clone().normalize(), delta.length(), org.bukkit.FluidCollisionMode.NEVER, true) == null;
    }

    boolean isConcealed(Player player) { return concealed.getOrDefault(player.getUniqueId(), false); }

    private void updateVisibility(LivingEntity entity, long now) {
        if (!(entity instanceof Player player)) return;
        boolean marked = has(player, "mark", now);
        boolean hidden = !marked && (has(player, "invisible", now) || has(player, "camouflage", now) && !nearEnemy(player));
        int state = (hidden ? 1 : 0) | (marked ? 2 : 0);
        if (state != visibility.getOrDefault(player.getUniqueId(), 0)) {
            boolean accepted = plugin.combatVisibility(player, hidden, marked);
            if (hidden && accepted) concealed.put(player.getUniqueId(), true);
            else concealed.remove(player.getUniqueId());
            if (state == 0 || !accepted) visibility.remove(player.getUniqueId());
            else visibility.put(player.getUniqueId(), state);
        }
    }

    private boolean nearEnemy(Player player) {
        var team = player.getScoreboard().getEntityTeam(player);
        for (Player other : player.getWorld().getNearbyPlayers(player.getLocation(), 5))
            if (other != player && !other.isDead() && other.getGameMode() != org.bukkit.GameMode.SPECTATOR && player.canSee(other)
                    && (team == null || !team.hasEntity(other))) return true;
        return false;
    }

    private void pruneTags(long now) {
        Model.Catalog catalog = plugin.catalog();
        if (forCatalog != catalog) {
            maxTagAge = 0;
            for (var profession : catalog.professions().values()) for (var skill : profession.skills().values()) {
                maxTagAge = Math.max(maxTagAge, longestWindow(skill.condition()));
                for (var effect : skill.effects()) maxTagAge = Math.max(maxTagAge, longestWindow(effect.condition()));
            }
            forCatalog = catalog;
        }
        tags.values().removeIf(map -> { map.values().removeIf(tick -> now - tick > maxTagAge); return map.isEmpty(); });
    }

    private long longestWindow(Model.Condition condition) {
        long longest = condition.type().equals("effect") ? (long) Math.ceil(condition.value()) : 0;
        for (Model.Condition child : condition.children()) longest = Math.max(longest, longestWindow(child));
        return longest;
    }

    static boolean hostile(Model.Buff rule) {
        return rule.kind().equals("debuff") || CONTROL.contains(rule.mechanic()) || DOT.contains(rule.mechanic())
                || Set.of("weaken", "grievous", "break_passive", "armor_break", "mr_break", "resource_drain", "exposed", "mark").contains(rule.mechanic())
                || !rule.kind().equals("form") && rule.stats().values().stream().anyMatch(value -> value < 0);
    }

    private static double normalizedStrength(String mechanic, double strength) {
        return switch (mechanic) {
            case "slow", "grounded", "weaken", "grievous", "lifesteal", "spellvamp" -> Math.clamp(strength, 0, 1);
            case "attack_slow" -> Math.clamp(strength, 0, .9);
            case "airborne" -> Math.clamp(strength > 0 ? strength : .75, 0, 2);
            case "grab" -> Math.clamp(strength > 0 ? strength : 1.2, .7, 3.5);
            case "ethereal" -> .35;
            default -> Math.max(0, strength);
        };
    }

    void clear(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        applying.removeIf(token -> token.target().equals(id) || token.source().equals(id));
        var removed = buffs.remove(id);
        if (removed != null) count -= removed.size();
        tags.remove(id);
        slows.remove(id);
        var speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(slowKey);
        concealed.remove(id);
        visibility.remove(id);
        passiveBlockedUntil.remove(id);
        if (entity instanceof Player player) plugin.combatVisibility(player, false, false);
        if (removed != null) sync(entity);
    }

    void clearClass(LivingEntity entity, long now) {
        UUID id = entity.getUniqueId();
        applying.removeIf(token -> token.target().equals(id) || token.source().equals(id));
        var active = buffs.get(id);
        if (active != null) {
            count -= removeOwnLayers(active, id);
            if (active.isEmpty()) buffs.remove(id);
        }
        tags.remove(id);
        var legacy = slows.get(id);
        if (legacy != null && legacy.removeIf(row -> row.source.equals(id)) && legacy.isEmpty()) slows.remove(id);
        refreshMovement(entity, now);
        updateVisibility(entity, now);
        sync(entity);
    }

    static int removeOwnLayers(Map<String, BuffStack> active, UUID owner) {
        int removed = 0;
        var groups = active.entrySet().iterator();
        while (groups.hasNext()) {
            BuffStack group = groups.next().getValue();
            group.layers.removeIf(row -> row.source.equals(owner));
            if (group.layers.isEmpty()) { groups.remove(); removed++; }
        }
        return removed;
    }

    private void sync(Entity entity) {
        if (entity instanceof Player player && player.isOnline() && !player.isDead()) { plugin.state().sync(player); plugin.updateSkillItems(player); }
    }

    void close() {
        Set<UUID> ids = new HashSet<>(buffs.keySet());
        ids.addAll(slows.keySet());
        ids.addAll(concealed.keySet());
        ids.addAll(visibility.keySet());
        for (UUID id : ids) if (Bukkit.getEntity(id) instanceof LivingEntity entity) clear(entity);
        buffs.clear();
        count = 0;
        procs.clear();
        tags.clear();
        slows.clear();
        concealed.clear();
        visibility.clear();
        passiveBlockedUntil.clear();
        applying.clear();
    }

    void unregister() { HandlerList.unregisterAll(this); }
}
