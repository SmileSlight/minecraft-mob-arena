package dev.mobarena.core;

import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

/** The inventory and its escrow are both saved in the same player data record. Main thread only. */
final class FixedHotbar {
    static final int SIZE = 6;
    static final int TRAINING_SLOT = 7;
    final NamespacedKey position;
    private final NamespacedKey original, overflow, trainingOriginal;

    FixedHotbar(MobCorePlugin plugin) {
        position = new NamespacedKey(plugin, "fixed-skill-position");
        original = new NamespacedKey(plugin, "original-hotbar");
        overflow = new NamespacedKey(plugin, "pending-hotbar-items");
        trainingOriginal = new NamespacedKey(plugin, "original-training-slot");
    }

    int position(ItemStack item) {
        if (empty(item)) return -1;
        return item.getPersistentDataContainer()
                .getOrDefault(position, PersistentDataType.INTEGER, -1);
    }

    boolean reserved(Player player) {
        return player.getPersistentDataContainer().has(original, PersistentDataType.BYTE_ARRAY);
    }

    boolean locked(Player player, int slot) {
        if (slot < 0) return false;
        return slot < SIZE || (slot == TRAINING_SLOT && player.getPersistentDataContainer().has(trainingOriginal));
    }

    static boolean empty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private ItemStack[] saved(Player player, NamespacedKey key) {
        byte[] bytes = player.getPersistentDataContainer().get(key, PersistentDataType.BYTE_ARRAY);
        return bytes == null ? new ItemStack[0] : ItemStack.deserializeItemsFromBytes(bytes);
    }

    // External inventory managers may write into a reserved cell. Move their item intact to a
    // free cell, or hold it in player data until space becomes available. Never drop it on repair.
    private void deposit(Player player, ItemStack[] storage, int from, List<ItemStack> extra) {
        var data = player.getPersistentDataContainer();
        if (extra.isEmpty() && !data.has(overflow)) return;
        List<ItemStack> pending = new ArrayList<>(Arrays.asList(saved(player, overflow)));
        pending.addAll(extra);
        int next = from;
        var remainder = new ArrayList<ItemStack>();
        for (var item : pending) {
            if (empty(item)) continue;
            while (next < storage.length && !empty(storage[next])) next++;
            if (next < storage.length) storage[next++] = item;
            else remainder.add(item);
        }
        if (remainder.isEmpty()) data.remove(overflow);
        else
            data.set(
                    overflow,
                    PersistentDataType.BYTE_ARRAY,
                    ItemStack.serializeItemsAsBytes(remainder));
    }

    private void releaseTraining(Player p, ItemStack[] storage, List<ItemStack> extra) {
        var data = p.getPersistentDataContainer();
        if (!data.has(trainingOriginal)) return;
        var savedSlot = saved(p, trainingOriginal);
        if (savedSlot.length != 1) throw new IllegalStateException("暂存的训练栏长度无效");
        var current = storage[TRAINING_SLOT];
        if (!empty(current) && position(current) < 0) extra.add(current);
        storage[TRAINING_SLOT] = savedSlot[0];
        data.remove(trainingOriginal);
    }

    boolean ensure(Player p, IntFunction<ItemStack> create) {
        var inv = p.getInventory();
        boolean first = !reserved(p);
        boolean hadTraining = p.getPersistentDataContainer().has(trainingOriginal);
        boolean training = p.isOp();
        boolean repair = first || p.getPersistentDataContainer().has(overflow)
                || training != hadTraining || (training && position(inv.getItem(TRAINING_SLOT)) != TRAINING_SLOT);
        for (int i = 0; i < SIZE && !repair; i++) repair = position(inv.getItem(i)) != i;
        if (!repair) return false;
        var storage = inv.getStorageContents();
        var savedSlots = new ItemStack[SIZE];
        var extra = new ArrayList<ItemStack>();
        for (int i = 0; i < SIZE; i++) {
            var old = storage[i];
            if (position(old) == i) continue;
            if (!empty(old) && position(old) < 0) {
                if (first) savedSlots[i] = old;
                else extra.add(old);
            }
            storage[i] = create.apply(i);
        }
        if (first)
            p.getPersistentDataContainer()
                    .set(
                            original,
                            PersistentDataType.BYTE_ARRAY,
                            ItemStack.serializeItemsAsBytes(savedSlots));
        if (training) {
            ItemStack old = storage[TRAINING_SLOT];
            if (!hadTraining) {
                ItemStack[] originalSlot = {position(old) < 0 ? old : null};
                p.getPersistentDataContainer().set(trainingOriginal, PersistentDataType.BYTE_ARRAY,
                        ItemStack.serializeItemsAsBytes(originalSlot));
            } else if (!empty(old) && position(old) < 0) {
                extra.add(old);
            }
            if (position(old) != TRAINING_SLOT) storage[TRAINING_SLOT] = create.apply(TRAINING_SLOT);
        } else {
            releaseTraining(p, storage, extra);
        }
        deposit(p, storage, SIZE, extra);
        inv.setStorageContents(storage);
        return first;
    }

    void release(Player p) {
        var data = p.getPersistentDataContainer();
        if (!reserved(p) && !data.has(trainingOriginal) && !data.has(overflow)) return;
        var inv = p.getInventory();
        var storage = inv.getStorageContents();
        var extra = new ArrayList<ItemStack>();
        if (reserved(p)) {
            var previous = saved(p, original);
            if (previous.length != SIZE) throw new IllegalStateException("暂存的快捷栏长度无效");
            for (int i = 0; i < SIZE; i++) {
                if (!empty(storage[i]) && position(storage[i]) < 0) extra.add(storage[i]);
                storage[i] = previous[i];
            }
        }
        releaseTraining(p, storage, extra);
        deposit(p, storage, 0, extra);
        inv.setStorageContents(storage);
        data.remove(original);
    }

    void prepareDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(item -> position(item) >= 0);
        e.getItemsToKeep().removeIf(item -> position(item) >= 0);
        var p = e.getEntity();
        if (!e.getKeepInventory()) {
            for (var key : List.of(original, trainingOriginal, overflow)) {
                for (ItemStack item : saved(p, key)) {
                    if (!empty(item) && !item.containsEnchantment(Enchantment.VANISHING_CURSE))
                        e.getDrops().add(item);
                }
            }
        }
        // Paper has already collected the drop list, but reads the actual inventory after the
        // event to retain individual stacks via getItemsToKeep(). Restoring it now also keeps
        // the player's original items intact if another plugin cancels the death.
        release(p);
    }

    void finishDeath(PlayerDeathEvent e) {
        // Overflow that did not fit the restored inventory was included in the original drop
        // list. Commit its removal only after other listeners have decided the death outcome.
        if (!e.getKeepInventory()) e.getEntity().getPersistentDataContainer().remove(overflow);
    }
}
