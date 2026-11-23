package dev.mobarena.core;

import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Event-driven access to Java Edition's loaded functions and block tags. All calls are on the main thread. */
final class PackSkills implements Listener {
    private final CommandSender sender = Bukkit.createCommandSender(ignored -> {});
    private final Map<String, Optional<Tag<Material>>> tags = new HashMap<>();
    private final Map<Model.Skill, String> availability = new IdentityHashMap<>();
    private Set<String> functions;

    PackSkills(MobCorePlugin plugin) {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler
    public void onReload(ServerResourcesReloadedEvent event) {
        invalidate();
    }

    void invalidate() {
        functions = null;
        tags.clear();
        availability.clear();
    }

    private Set<String> functions() {
        if (functions == null) {
            var available = new HashSet<String>();
            try {
                // Paper 1.21.4 uses Mojang-mapped runtime names. Like the pack roster reader,
                // inspect only successfully loaded resources, not filenames on disk.
                var craft = Bukkit.getServer();
                var server = craft.getClass().getMethod("getServer").invoke(craft);
                var manager = Class.forName("net.minecraft.server.MinecraftServer")
                        .getMethod("getFunctions").invoke(server);
                var names = (Iterable<?>) Class.forName("net.minecraft.server.ServerFunctionManager")
                        .getMethod("getFunctionNames").invoke(manager);
                for (var id : names) available.add(id.toString());
            } catch (ReflectiveOperationException | LinkageError unavailable) {
                // No public Bukkit function registry. Paper's native /function completion
                // provider reads the same loaded library on remapped or downstream builds.
                var command = Bukkit.getCommandMap().getCommand("minecraft:function");
                if (command != null) {
                    for (String id : command.tabComplete(sender, "minecraft:function", new String[] {""}, null)) {
                        if (!id.startsWith("#")) available.add(id.contains(":") ? id : "minecraft:" + id);
                    }
                }
            }
            functions = Set.copyOf(available);
        }
        return functions;
    }

    private Optional<Tag<Material>> tag(String id) {
        return tags.computeIfAbsent(id, name -> Optional.ofNullable(
                Bukkit.getTag(Tag.REGISTRY_BLOCKS, NamespacedKey.fromString(name), Material.class)));
    }

    boolean onSurface(LivingEntity subject, String id) {
        var support = subject.getLocation().subtract(0, .01, 0);
        if (support.getBlockY() < subject.getWorld().getMinHeight()
                || support.getBlockY() >= subject.getWorld().getMaxHeight()) return false;
        var tag = tag(id);
        return tag.isPresent() && tag.get().isTagged(support.getBlock().getType());
    }

    private static void references(Model.Condition condition, Set<String> blockTags) {
        if (condition.type().equals("surface_tag")) blockTags.add(condition.key());
        for (var child : condition.children()) references(child, blockTags);
    }

    private static void references(Model.Skill skill, Set<String> called, Set<String> blockTags) {
        references(skill.condition(), blockTags);
        for (var effect : skill.effects()) {
            references(effect.condition(), blockTags);
            if (effect.type().equals("function")) called.add(effect.key());
        }
    }

    String missing(Model.Skill skill) {
        return availability.computeIfAbsent(skill, definition -> {
            var called = new TreeSet<String>();
            var blockTags = new TreeSet<String>();
            references(definition, called, blockTags);
            for (String id : called) if (!functions().contains(id)) return id;
            for (String id : blockTags) if (tag(id).isEmpty()) return "#" + id;
            return "";
        });
    }

    String status(Model.Catalog catalog) {
        var called = new TreeSet<String>();
        var blockTags = new TreeSet<String>();
        for (var hero : catalog.professions().values())
            for (var skill : hero.skills().values()) references(skill, called, blockTags);
        var missing = new TreeSet<String>();
        for (String id : called) if (!functions().contains(id)) missing.add(id);
        for (String id : blockTags) if (tag(id).isEmpty()) missing.add("#" + id);
        return "职业引用 " + called.size() + " 个函数、" + blockTags.size() + " 项方块标签。"
                + (missing.isEmpty() ? "均已加载。" : "缺少 " + String.join("、", missing));
    }

    boolean execute(Player caster, LivingEntity target, String id, int rank, double amount, Location center, long call) {
        if (!functions().contains(id)) return false;
        // No player input is evaluated. The catalog validates the resource ID; UUIDs, rank and
        // finite numeric magnitude come from the server. Arguments belong to this call only.
        var targetId = target.getUniqueId();
        String args = "{rank:" + rank + ",cast_id:\"" + call + "\",caster:\"" + caster.getUniqueId() + "\",target:\""
                + targetId + "\",amount:" + amount + "d,x:" + center.getX() + "d,y:" + center.getY()
                + "d,z:" + center.getZ() + "d}";
        return Bukkit.dispatchCommand(sender, "minecraft:execute as " + targetId
                + " at @s run function " + id + " " + args);
    }
}
