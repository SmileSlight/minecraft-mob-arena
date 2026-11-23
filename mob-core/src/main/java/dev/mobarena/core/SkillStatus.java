package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class SkillStatus {
    private record BuffStack(int stacks, long until, boolean friendly) {}

    private record TagGate(String tag, String activationBuff, double window) {}
    private record Procs(Set<String> buffs, List<TagGate> tags) {}
    static final int WEAPON = 1, AURA = 2;
    private final Map<Model.Profession, Procs> procs = new IdentityHashMap<>();
    private static final Set<String> OFFENSIVE = Set.of("attack_damage", "attack_speed", "crit_chance",
            "crit_multiplier", "armor_penetration", "magic_penetration", "life_steal", "ability_power",
            "spell_vamp", "attack_range");

    private record Slow(double strength, long until) {}

    private final MobCorePlugin plugin;
    private final NamespacedKey slowKey;
    private final Map<UUID, Map<String, BuffStack>> buffs = new HashMap<>();
    private final Map<UUID, Map<String, Long>> tags = new HashMap<>();
    private final Map<UUID, List<Slow>> slows = new HashMap<>();
    private long maxTagAge;
    private Model.Catalog forCatalog;

    SkillStatus(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.slowKey = new NamespacedKey(plugin, "skill_slow");
    }

    boolean addBuff(LivingEntity entity, Model.Effect effect, long now) {
        Model.Buff rule = plugin.catalog().buffs().get(effect.key());
        if (rule == null) return false;
        Map<String, BuffStack> active =
                buffs.computeIfAbsent(entity.getUniqueId(), ignored -> new HashMap<>());
        int count = Math.min(rule.maxStacks(), stacks(entity, effect.key(), now) + effect.stacks());
        int duration = effect.duration() > 0 ? effect.duration() : rule.duration();
        active.put(effect.key(), new BuffStack(count, now + Math.max(1, duration),
                effect.target().equals("self") || effect.target().equals("ally")
                        || rule.stats().values().stream().anyMatch(value -> value > 0)));
        sync(entity);
        return true;
    }

    boolean toggleBuff(Player owner, Model.Effect effect, long now) {
        Model.Buff rule = plugin.catalog().buffs().get(effect.key());
        if (rule == null) return false;
        if (stacks(owner, effect.key(), now) > 0) {
            removeBuff(owner, effect.key());
            plugin.hint(owner, "已离开「" + rule.name() + "」");
        } else {
            buffs.computeIfAbsent(owner.getUniqueId(), ignored -> new HashMap<>())
                    .put(
                            effect.key(),
                            new BuffStack(
                                    Math.min(rule.maxStacks(), effect.stacks()), Long.MAX_VALUE, true));
            sync(owner);
            plugin.hint(owner, "进入「" + rule.name() + "」");
        }
        return true;
    }

    /** Read the very entries used by skill conditions, so consumed and expired procs share their lifetime. */
    int appearance(Player player, Model.Profession profession, long now) {
        var active = buffs.get(player.getUniqueId());
        var recent = tags.get(player.getUniqueId());
        int style = 0;
        if (active != null || recent != null) {
            var rules = profession == null ? null : procs.computeIfAbsent(profession, SkillStatus::procRules);
            if (active != null) for (var row : active.entrySet()) {
                if (row.getValue().until <= now) continue;
                var template = plugin.catalog().buffs().get(row.getKey());
                if (template == null || !row.getValue().friendly) continue;
                boolean weapon = rules != null && rules.buffs().contains(row.getKey());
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
                        && (gate.activationBuff().isEmpty() || stacks(player, gate.activationBuff(), now) > 0))
                    style |= WEAPON;
            }
        }
        if (profession != null) {
            for (var potion : player.getActivePotionEffects()) {
                var type = potion.getType();
                if (type == org.bukkit.potion.PotionEffectType.STRENGTH
                        || type == org.bukkit.potion.PotionEffectType.HASTE) style |= WEAPON;
                else if (type.getEffectCategory() == org.bukkit.potion.PotionEffectType.Category.BENEFICIAL
                        || type == org.bukkit.potion.PotionEffectType.LEVITATION) style |= AURA;
            }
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
        return entry == null || entry.until <= now ? 0 : entry.stacks;
    }

    double bonus(LivingEntity entity, String stat, long now) {
        double result = 0;
        for (var row : buffs.getOrDefault(entity.getUniqueId(), Map.of()).entrySet()) {
            Model.Buff template = plugin.catalog().buffs().get(row.getKey());
            if (template != null && row.getValue().until > now) {
                result += row.getValue().stacks * template.stats().getOrDefault(stat, 0d);
            }
        }
        return result;
    }

    boolean removeBuff(LivingEntity entity, String key) {
        Map<String, BuffStack> active = buffs.get(entity.getUniqueId());
        if (active == null || active.remove(key) == null) return false;
        if (active.isEmpty()) buffs.remove(entity.getUniqueId());
        sync(entity);
        return true;
    }

    void tag(LivingEntity entity, String key, long now) {
        tags.computeIfAbsent(entity.getUniqueId(), ignored -> new HashMap<>()).put(key, now);
    }

    boolean recent(LivingEntity entity, String key, double age, long now) {
        Long last = tags.getOrDefault(entity.getUniqueId(), Map.of()).get(key);
        return last != null && now - last <= age;
    }

    boolean slow(LivingEntity entity, double strength, int ticks, long now) {
        AttributeInstance speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null || strength <= 0 || ticks <= 0) return false;
        double capped = Math.min(1, strength);
        long until = now + ticks;
        List<Slow> active =
                slows.computeIfAbsent(entity.getUniqueId(), ignored -> new ArrayList<>());
        // Keep only non-dominated slows. A long weak slow resumes when a short strong one expires.
        for (Slow slow : active) {
            if (slow.strength >= capped && slow.until >= until) return false;
        }
        active.removeIf(
                slow -> slow.until <= now || (slow.strength <= capped && slow.until <= until));
        if (active.size() >= 32) return false;
        active.add(new Slow(capped, until));
        applySlow(speed, active);
        return true;
    }

    private void applySlow(AttributeInstance speed, List<Slow> active) {
        speed.removeModifier(slowKey);
        double highest = 0;
        for (Slow slow : active) highest = Math.max(highest, slow.strength);
        if (highest > 0) {
            speed.addTransientModifier(
                    new AttributeModifier(
                            slowKey, -highest, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    void tick(long now) {
        var buffTargets = buffs.entrySet().iterator();
        while (buffTargets.hasNext()) {
            var row = buffTargets.next();
            if (row.getValue().values().removeIf(entry -> entry.until <= now)) {
                if (row.getValue().isEmpty()) buffTargets.remove();
                sync(Bukkit.getEntity(row.getKey()));
            }
        }
        var slowTargets = slows.entrySet().iterator();
        while (slowTargets.hasNext()) {
            var row = slowTargets.next();
            if (row.getValue().removeIf(entry -> entry.until <= now)) {
                if (row.getValue().isEmpty()) slowTargets.remove();
                if (Bukkit.getEntity(row.getKey()) instanceof LivingEntity entity) {
                    var speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
                    if (speed != null) applySlow(speed, row.getValue());
                }
            }
        }
        if (now % 20 == 0) {
            Model.Catalog catalog = plugin.catalog();
            if (forCatalog != catalog) {
                maxTagAge = 0;
                for (var profession : catalog.professions().values()) {
                    for (var skill : profession.skills().values()) {
                        maxTagAge = Math.max(maxTagAge, longestWindow(skill.condition()));
                        for (var effect : skill.effects())
                            maxTagAge = Math.max(maxTagAge, longestWindow(effect.condition()));
                    }
                }
                forCatalog = catalog;
            }
            tags.values()
                    .removeIf(
                            map -> {
                                map.values().removeIf(tick -> now - tick > maxTagAge);
                                return map.isEmpty();
                            });
        }
    }

    private long longestWindow(Model.Condition condition) {
        long longest = condition.type().equals("effect") ? (long) Math.ceil(condition.value()) : 0;
        for (Model.Condition child : condition.children())
            longest = Math.max(longest, longestWindow(child));
        return longest;
    }

    void clear(LivingEntity entity) {
        UUID id = entity.getUniqueId();
        boolean hadBuffs = buffs.remove(id) != null;
        tags.remove(id);
        if (slows.remove(id) != null) {
            var speed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(slowKey);
        }
        if (hadBuffs) sync(entity);
    }

    private void sync(Entity entity) {
        if (entity instanceof Player player && player.isOnline() && !player.isDead()) {
            plugin.state().sync(player);
            plugin.updateSkillItems(player);
        }
    }

    void close() {
        for (UUID id : List.copyOf(slows.keySet())) {
            if (Bukkit.getEntity(id) instanceof LivingEntity entity) clear(entity);
        }
        var remaining = List.copyOf(buffs.keySet());
        buffs.clear();
        for (UUID id : remaining) sync(Bukkit.getEntity(id));
        procs.clear();
        tags.clear();
        slows.clear();
    }
}
