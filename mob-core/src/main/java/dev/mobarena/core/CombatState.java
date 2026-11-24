package dev.mobarena.core;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import dev.mobarena.combat.api.Registration;
import dev.mobarena.combat.api.tick.TickPhase;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Profession selection is supplied by the authoritative owner. Progress is saved with the player.
 */
public final class CombatState implements Listener {
    public static final Map<String, Double> DEFAULTS =
            Map.ofEntries(
                    Map.entry("attack_damage", 4d),
                    Map.entry("ability_power", 0d),
                    Map.entry("armor", 0d),
                    Map.entry("magic_resist", 0d),
                    Map.entry("attack_speed", 2d),
                    Map.entry("health", 20d),
                    Map.entry("crit_chance", 0d),
                    Map.entry("crit_multiplier", 1.5d),
                    Map.entry("health_regen", 0d),
                    Map.entry("mana", 100d),
                    Map.entry("mana_regen", 2d),
                    Map.entry("ability_haste", 0d),
                    Map.entry("armor_penetration", 0d),
                    Map.entry("life_steal", 0d),
                    Map.entry("spell_vamp", 0d),
                    Map.entry("tenacity", 0d),
                    Map.entry("heal_shield_power", 0d),
                    Map.entry("attack_range", 3d),
                    Map.entry("move_speed", 0.1d));

    private record NativeStat(
            String key, Attribute attribute, double min, double max, boolean normalizeGear) {}

    private static final List<NativeStat> NATIVE_STATS =
            List.of(
                    new NativeStat("health", Attribute.MAX_HEALTH, 1, 1024, false),
                    new NativeStat("move_speed", Attribute.MOVEMENT_SPEED, 0, 1, false),
                    new NativeStat("attack_speed", Attribute.ATTACK_SPEED, 0.1, 20, true),
                    new NativeStat(
                            "attack_range", Attribute.ENTITY_INTERACTION_RANGE, 0, 64, false));
    private final MobCorePlugin plugin;
    private final Map<UUID, String> selected = new HashMap<>();
    private final Map<UUID, Double> resources = new HashMap<>();
    private final Map<UUID, String> resourceTypes = new HashMap<>();
    private final Map<UUID, PersistentDataContainer> loadedProgress = new HashMap<>();
    private final NamespacedKey progressKey;
    private final NamespacedKey sprintCorrection;
    private final Registration task;
    private int ticks;

    public CombatState(MobCorePlugin plugin) {
        this.plugin = plugin;
        this.progressKey = new NamespacedKey(plugin, "progress");
        this.sprintCorrection = new NamespacedKey(plugin, "combat_stride");
        Bukkit.getPluginManager().registerEvents(this, plugin);
        this.task = plugin.loop().repeat(TickPhase.RESOURCE, "actor-resources", 5, 5, this::tick);
    }

    public String profession(Player player) {
        return selected.getOrDefault(player.getUniqueId(), "");
    }

    Model.Profession definition(Player player) {
        return plugin.catalog().professions().get(profession(player));
    }

    boolean ranged(Player player) {
        var kit = definition(player);
        return kit != null && (kit.weapon() != null ? !kit.weapon().mode().equals("melee")
                : profession(player).equals("skeleton"));
    }

    double attackRange(Player player) {
        return Math.clamp(stat(player, "attack_range"), 0d, 64d);
    }

    double meleeReach(Player player) {
        return ranged(player) ? Math.min(3d, attackRange(player)) : attackRange(player);
    }

    public void select(Player player, String id) {
        id = id == null ? "" : id;
        if (!id.isEmpty() && !plugin.catalog().professions().containsKey(id)) {
            throw new IllegalArgumentException("未知职业 " + id);
        }
        if (plugin.actors() != null) plugin.actors().invalidateClass(player);
        if (plugin.engine() != null) plugin.engine().clearClass(player);
        if (plugin.combat() != null) plugin.combat().invalidateClass(player);
        boolean changed = !id.equals(profession(player));
        boolean fresh = !resources.containsKey(player.getUniqueId());
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double fraction =
                maxHealth == null || maxHealth.getValue() <= 0
                        ? 1d
                        : Math.clamp(player.getHealth() / maxHealth.getValue(), 0d, 1d);
        if (id.isEmpty() || changed) {
            if (plugin.combat() != null) plugin.combat().clear(player);
            resources.remove(player.getUniqueId());
            resourceTypes.remove(player.getUniqueId());
        }
        if (id.isEmpty()) {
            selected.remove(player.getUniqueId());
            loadedProgress.remove(player.getUniqueId());
            removeAttributes(player);
            if (changed) {
                preserveHealth(player, fraction);
                player.sendExperienceChange(player.getExp(), player.getLevel());
            }
            return;
        }
        selected.put(player.getUniqueId(), id);
        String type = definition(player).resource().type();
        String previousType = resourceTypes.put(player.getUniqueId(), type);
        if (!type.equals(previousType)) resources.remove(player.getUniqueId());
        if (!resources.containsKey(player.getUniqueId())) {
            double initial =
                    definition(player).resource().type().equals("rage") ? 0d : maxResource(player);
            double stored =
                    player.getPersistentDataContainer()
                            .getOrDefault(resourceKey(player), PersistentDataType.DOUBLE, initial);
            setResource(
                    player,
                    Math.clamp(
                            Double.isFinite(stored) ? stored : initial, 0d, maxResource(player)));
        }
        sync(player);
        showExperience(player);
        if (changed || fresh) preserveHealth(player, fraction);
    }

    // Nested PDC keys keep stable progression across class switches, restarts and skill reordering.
    private PersistentDataContainer progress(Player player) {
        PersistentDataContainer root = player.getPersistentDataContainer();
        return loadedProgress.computeIfAbsent(
                player.getUniqueId(),
                ignored ->
                        root.getOrDefault(
                                progressKey,
                                PersistentDataType.TAG_CONTAINER,
                                root.getAdapterContext().newPersistentDataContainer()));
    }

    private NamespacedKey key(Player player, String field) {
        return new NamespacedKey(plugin, profession(player) + "/" + field);
    }

    private int read(Player player, String field, int fallback) {
        return progress(player)
                .getOrDefault(key(player, field), PersistentDataType.INTEGER, fallback);
    }

    private void put(PersistentDataContainer data, Player player, String field, int value) {
        data.set(key(player, field), PersistentDataType.INTEGER, value);
    }

    private void commit(Player player, PersistentDataContainer data) {
        player.getPersistentDataContainer()
                .set(progressKey, PersistentDataType.TAG_CONTAINER, data);
    }

    public int level(Player player) {
        return level(player, profession(player));
    }

    int level(Player player, String hero) {
        var definition = plugin.catalog().professions().get(hero);
        if (definition == null) return 0;
        int stored = progress(player).getOrDefault(new NamespacedKey(plugin, hero + "/level"),
                PersistentDataType.INTEGER, 1);
        return Math.clamp(stored, 1, definition.progression().maxLevel());
    }

    public int xp(Player player) {
        return definition(player) == null ? 0 : Math.max(0, read(player, "xp", 0));
    }

    public int points(Player player) {
        return definition(player) == null ? 0 : Math.max(0, read(player, "points", 0));
    }

    public int rank(Player player, String skillId) {
        return rank(player, profession(player), skillId);
    }

    int rank(Player player, String hero, String skillId) {
        Model.Profession profession = plugin.catalog().professions().get(hero);
        Model.Skill skill = profession == null ? null : profession.skills().get(skillId);
        if (skill != null && skill.trigger().equals("variant")) {
            skillId = profession.baseId(skill.slot());
            skill = profession.skills().get(skillId);
        }
        int level = level(player, hero);
        if (skill == null || level < skill.requiredLevel()) return 0;
        int allowed =
                skill.levelStep() <= 0
                        ? skill.maxRank()
                        : Math.min(
                                skill.maxRank(),
                                1 + (level - skill.requiredLevel()) / skill.levelStep());
        int stored = progress(player).getOrDefault(new NamespacedKey(plugin, hero + "/skill/" + skillId), PersistentDataType.INTEGER, 1);
        return Math.clamp(stored, 1, allowed);
    }

    public String addXp(Player player, int amount) {
        Model.Profession profession = definition(player);
        if (profession == null) return "请先装备职业。";
        if (amount <= 0) return "经验必须为正数。";
        Model.Progression rules = profession.progression();
        int before = level(player);
        if (before == rules.maxLevel()) return "此职业已满级。";
        int level = before;
        long remaining = (long) xp(player) + amount;
        while (level < rules.maxLevel()) {
            int need = rules.requiredXp(level);
            if (remaining < need) break;
            remaining -= need;
            level++;
        }
        applyProgress(player, profession, before, level, remaining);
        return "已增加 " + amount + " 职业经验。";
    }

    private void applyProgress(Player player, Model.Profession profession, int before, int level, long remaining) {
        var rules = profession.progression();
        int count = level - before;
        PersistentDataContainer data = progress(player);
        put(
                data,
                player,
                "xp",
                level >= rules.maxLevel() ? 0 : (int) Math.min(Integer.MAX_VALUE, remaining));
        put(data, player, "level", level);
        put(
                data,
                player,
                "points",
                (int)
                        Math.min(
                                Integer.MAX_VALUE,
                                points(player) + (long) count * rules.pointsPerLevel()));
        commit(player, data);
        showExperience(player);
        if (count > 0) {
            sync(player);
            player.sendMessage(
                    "职业 "
                            + profession.name()
                            + " 升至 "
                            + level
                            + " 级，剩余技能点 "
                            + points(player)
                            + "。");
        }
    }

    private void showExperience(Player player) {
        var rules = definition(player).progression();
        int level = level(player);
        float fraction = level >= rules.maxLevel() ? 1f
                : Math.clamp((float) xp(player) / rules.requiredXp(level), 0f, 1f);
        player.sendExperienceChange(fraction, level);
    }

    String nextLevel(Player player) {
        var profession = definition(player);
        if (profession == null) return "请先装备职业。";
        int level = level(player);
        if (level == profession.progression().maxLevel()) return "此职业已满级。";
        // One use always means one level, even if an administrator lowered the active XP curve.
        int excess = Math.max(0, xp(player) - profession.progression().requiredXp(level));
        applyProgress(player, profession, level, level + 1, excess);
        return "职业等级 " + (level + 1) + " · 可用技能点 " + points(player);
    }

    public String upgrade(Player player, String skillId) {
        Model.Profession profession = definition(player);
        if (profession == null) return "请先装备职业。";
        Model.Skill skill = profession.skills().get(skillId);
        if (skill == null) return "当前职业没有该技能。";
        if (skill.trigger().equals("variant")) {
            skillId = profession.baseId(skill.slot());
            skill = profession.skills().get(skillId);
        }
        int rank = rank(player, skillId);
        if (rank >= skill.maxRank()) return "该技能已满阶。";
        long required = (long) skill.requiredLevel() + (long) rank * skill.levelStep();
        if (level(player) < required) return "职业达到 " + required + " 级后可升级。";
        if (points(player) < 1) return "技能点不足。";
        PersistentDataContainer data = progress(player);
        put(data, player, "points", points(player) - 1);
        put(data, player, "skill/" + skillId, rank + 1);
        commit(player, data);
        return "已将 " + skill.name() + " 升至 " + (rank + 1) + " 阶。";
    }

    public double stat(Player player, String key) {
        double value = ruleStat(player, key);
        return plugin.actors() == null ? value : plugin.actors().stat(player, key, value);
    }

    double ruleStat(Player player, String key) {
        Model.Profession definition = definition(player);
        if (definition == null) return 0;
        double base = definition.stats().getOrDefault(key, DEFAULTS.getOrDefault(key, 0d));
        double growth = definition.growth().getOrDefault(key, 0d);
        double bonus = plugin.engine() == null ? 0 : plugin.engine().buffBonus(player, key);
        double result = base + growth * (level(player) - 1d) + bonus;
        return plugin.engine() == null ? result : result * plugin.engine().statusStatMultiplier(player, key);
    }

    public double maxResource(Player player) {
        Model.Profession profile = definition(player);
        if (profile == null) return 0;
        return switch (profile.resource().type()) {
            case "none" -> 0;
            case "mana" -> Math.max(0, stat(player, "mana"));
            default -> Math.max(0, profile.resource().max());
        };
    }

    public double resource(Player player) {
        return Math.clamp(
                resources.getOrDefault(player.getUniqueId(), 0d), 0d, maxResource(player));
    }

    public boolean spend(Player player, double amount) {
        if (!Double.isFinite(amount) || amount < 0 || resource(player) < amount) return false;
        if (amount > 0) setResource(player, resource(player) - amount);
        return true;
    }

    public void gain(Player player, double amount) {
        if (definition(player) != null && Double.isFinite(amount)) {
            setResource(player, Math.clamp(resource(player) + amount, 0d, maxResource(player)));
        }
    }

    private NamespacedKey resourceKey(Player player) {
        return new NamespacedKey(
                plugin,
                "resources/" + profession(player) + "/" + definition(player).resource().type());
    }

    private void setResource(Player player, double value) {
        Double previous = resources.get(player.getUniqueId());
        if (previous != null && Double.compare(previous, value) == 0) return;
        resources.put(player.getUniqueId(), value);
        player.getPersistentDataContainer()
                .set(resourceKey(player), PersistentDataType.DOUBLE, value);
    }

    public void sync(Player player) {
        if (definition(player) == null) return;
        for (NativeStat mapping : NATIVE_STATS) {
            AttributeInstance instance = player.getAttribute(mapping.attribute());
            if (instance == null) continue;
            NamespacedKey key = new NamespacedKey(plugin, "stat/" + mapping.key());
            AttributeModifier current = instance.getModifier(key);
            double desired = Math.clamp(stat(player, mapping.key()), mapping.min(), mapping.max());
            if (mapping.attribute() == Attribute.ENTITY_INTERACTION_RANGE) desired = meleeReach(player);
            double delta = desired - instance.getBaseValue();
            if (mapping.normalizeGear()) {
                // Swords and axes have large additive speed penalties against the vanilla base of
                // four.
                // The profession owns base attack cadence. Multipliers such as Haste still apply.
                for (AttributeModifier modifier : instance.getModifiers()) {
                    if (!modifier.getKey().equals(key)
                            && modifier.getOperation() == AttributeModifier.Operation.ADD_NUMBER)
                        delta -= modifier.getAmount();
                }
            }
            if (current != null && Math.abs(current.getAmount() - delta) < 0.0000001) continue;
            if (current != null) instance.removeModifier(key);
            if (Math.abs(delta) > 0.0000001) {
                instance.addTransientModifier(
                        new AttributeModifier(key, delta, AttributeModifier.Operation.ADD_NUMBER));
            }
        }
        limitHealth(player);
        syncStride(player, player.isSprinting());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        if (definition(event.getPlayer()) != null)
            syncStride(event.getPlayer(), event.isSprinting());
    }

    private void syncStride(Player player, boolean sprinting) {
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed == null) return;
        // Vanilla multiplies ground speed by 1 + 0.3F while sprinting. Keep the sprint flag
        // (skills use it), and preserve independent buffs, slows and profession growth.
        if (sprinting && speed.getModifier(sprintCorrection) == null) {
            speed.addTransientModifier(new AttributeModifier(sprintCorrection,
                    1d / (1d + 0.3F) - 1d, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        } else if (!sprinting && speed.getModifier(sprintCorrection) != null) {
            speed.removeModifier(sprintCorrection);
        }
    }

    private void removeAttributes(Player player) {
        syncStride(player, false);
        for (NativeStat stat : NATIVE_STATS) {
            AttributeInstance instance = player.getAttribute(stat.attribute());
            if (instance != null)
                instance.removeModifier(new NamespacedKey(plugin, "stat/" + stat.key()));
        }
        limitHealth(player);
    }

    private void limitHealth(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (!player.isDead() && max != null && player.getHealth() > max.getValue())
            player.setHealth(max.getValue());
    }

    private void preserveHealth(Player player, double fraction) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        if (!player.isDead() && player.getHealth() > 0 && max != null && fraction > 0) {
            player.setHealth(Math.min(max.getValue(), fraction * max.getValue()));
        }
    }

    private void tick() {
        ticks += 5;
        for (UUID id : List.copyOf(selected.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || player.isDead()) continue;
            Model.Profession definition = definition(player);
            if (definition == null) {
                select(player, "");
                continue;
            }
            sync(player);
            // A client-only overlay also wins back the bar after vanilla gives or spends XP.
            // Real XP, enchantment costs, death drops and orb pickup stay under vanilla control.
            showExperience(player);
            if (ticks % 20 != 0) continue;
            double regen =
                    definition.resource().type().equals("mana")
                            ? stat(player, "mana_regen")
                            : definition.resource().regen();
            gain(player, regen);
            double health = stat(player, "health_regen");
            if (health > 0) plugin.combat().heal(player, player, health);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (definition(player) != null)
            player.getPersistentDataContainer().remove(resourceKey(player));
        resources.remove(player.getUniqueId());
        plugin.engine().clear(player);
        plugin.combat().clear(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        select(event.getPlayer(), "");
    }

    public void close() {
        task.close();
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) select(player, "");
        selected.clear();
        resources.clear();
        resourceTypes.clear();
        loadedProgress.clear();
    }
}
