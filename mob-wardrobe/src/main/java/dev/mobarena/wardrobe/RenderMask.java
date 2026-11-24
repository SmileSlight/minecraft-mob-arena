package dev.mobarena.wardrobe;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.Pair;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import com.comphenix.protocol.wrappers.WrappedDataWatcher;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Changes the appearance sent to observers while keeping the real player targetable. */
final class RenderMask {
    private static final NamespacedKey CARD_POSITION = new NamespacedKey("mobcore", "fixed-skill-position");
    private static final NamespacedKey LEGACY_SLOT = new NamespacedKey("mobcore", "skill-slot");
    private static final NamespacedKey HAND_WEAPON = new NamespacedKey("mobcore", "hand-weapon");
    private static final NamespacedKey FOCUS = new NamespacedKey("mobcore", "focus");
    private static final byte INVISIBLE = 0x20;
    private static final byte GLOWING = 0x40;
    private static final List<EquipmentSlot> PLAYER_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND);
    private final Map<Integer, Set<UUID>> audiences = new ConcurrentHashMap<>();
    private final Set<Integer> concealed = ConcurrentHashMap.newKeySet();
    private final ProtocolManager protocol = ProtocolLibrary.getProtocolManager();
    private final PacketAdapter listener;

    RenderMask(MobWardrobePlugin plugin) {
        listener = new PacketAdapter(plugin, ListenerPriority.HIGHEST,
                PacketType.Play.Server.ENTITY_METADATA, PacketType.Play.Server.ENTITY_EQUIPMENT) {
            @Override
            public void onPacketSending(PacketEvent event) {
                if (event.isCancelled()) return;
                PacketContainer packet = event.getPacket();
                int entityId = packet.getIntegers().read(0);
                Set<UUID> audience = audiences.get(entityId);
                boolean wearingModel = audience != null && audience.contains(event.getPlayer().getUniqueId());
                boolean hidden = concealed.contains(entityId) && entityId != event.getPlayer().getEntityId();
                if (event.getPacketType().equals(PacketType.Play.Server.ENTITY_METADATA)) {
                    if (wearingModel || hidden) maskFlags(event, packet, hidden);
                } else if (entityId != event.getPlayer().getEntityId()) {
                    maskEquipment(event, packet, wearingModel, hidden);
                }
            }
        };
        protocol.addPacketListener(listener);
    }

    private static void maskFlags(PacketEvent event, PacketContainer packet, boolean concealed) {
        List<WrappedDataValue> entries = packet.getDataValueCollectionModifier().read(0);
        for (int i = 0; i < entries.size(); i++) {
            WrappedDataValue entry = entries.get(i);
            if (entry.getIndex() == 0 && entry.getRawValue() instanceof Byte flags) {
                byte masked = (byte) (flags | INVISIBLE);
                // A vanilla glowing outline would reveal a concealed player. Preserve it for ordinary outfits.
                if (concealed) masked = (byte) (masked & ~GLOWING);
                if (masked == flags) return;
                // Vanilla can broadcast the same packet to many connections (including the owner).
                List<WrappedDataValue> values = new ArrayList<>(entries);
                values.set(i, new WrappedDataValue(0, entry.getSerializer(), masked));
                PacketContainer copy = packet.shallowClone();
                copy.getDataValueCollectionModifier().write(0, values);
                event.setPacket(copy);
                return;
            }
        }
    }

    private static void maskEquipment(PacketEvent event, PacketContainer packet, boolean hideAll, boolean concealed) {
        var equipment = packet.getSlotStackPairLists().read(0);
        List<Pair<EnumWrappers.ItemSlot, ItemStack>> filtered = null;
        for (int i = 0; i < equipment.size(); i++) {
            var pair = equipment.get(i);
            ItemStack item = pair.getSecond();
            boolean main = pair.getFirst() == EnumWrappers.ItemSlot.MAINHAND;
            boolean off = pair.getFirst() == EnumWrappers.ItemSlot.OFFHAND;
            ItemStack substitute = concealed ? new ItemStack(Material.AIR) : null;
            if (!concealed && main && item != null) {
                var data = item.getPersistentDataContainer();
                var weapon = data.getOrDefault(CARD_POSITION, PersistentDataType.INTEGER, -1) == 0
                        ? item.getItemMeta().getItemModel() : null;
                if (weapon == null && skillInput(item)) {
                    String key = data.get(HAND_WEAPON, PersistentDataType.STRING);
                    if (key != null) weapon = NamespacedKey.fromString(key, null);
                }
                if (weapon != null) {
                    // Both hotbar positions produce the same public equipment, even without the pack.
                    NamespacedKey model = weapon;
                    substitute = new ItemStack(Material.STICK);
                    var appearance = item.getItemMeta().getCustomModelDataComponent().getStrings();
                    substitute.editMeta(meta -> {
                        meta.setItemModel(model);
                        // The public hand carries the weapon art and phase, never the bound skill or cooldown.
                        if (appearance.size() == 2) {
                            var dataModel = meta.getCustomModelDataComponent();
                            dataModel.setStrings(appearance);
                            meta.setCustomModelDataComponent(dataModel);
                        }
                    });
                }
            }
            if (substitute == null && (hideAll || ((main || off) && skillInput(item))))
                substitute = new ItemStack(Material.AIR);
            if (substitute != null) {
                if (filtered == null) filtered = new ArrayList<>(equipment);
                filtered.set(i, new Pair<>(pair.getFirst(), substitute));
            }
        }
        if (filtered == null) return;
        PacketContainer copy = packet.shallowClone();
        copy.getSlotStackPairLists().write(0, filtered);
        event.setPacket(copy);
    }

    private static boolean skillInput(ItemStack item) {
        if (item == null) return false;
        if (item.getType() == Material.BLAZE_ROD)
            return item.getPersistentDataContainer().has(FOCUS, PersistentDataType.BYTE);
        if (item.getType() != Material.KNOWLEDGE_BOOK) return false;
        var data = item.getPersistentDataContainer();
        int pos = data.getOrDefault(CARD_POSITION, PersistentDataType.INTEGER, -1);
        return (pos >= 1 && pos <= 5) || data.has(LEGACY_SLOT, PersistentDataType.INTEGER);
    }

    void setViewers(Player owner, Set<Player> viewers) {
        Set<UUID> ids = new HashSet<>();
        for (Player viewer : viewers) ids.add(viewer.getUniqueId());
        int entityId = owner.getEntityId();
        Set<UUID> previous = audiences.getOrDefault(entityId, Set.of());
        if (previous.equals(ids)) return;
        if (ids.isEmpty()) audiences.remove(entityId);
        else audiences.put(entityId, Set.copyOf(ids));
        for (Player viewer : owner.getTrackedBy()) {
            UUID id = viewer.getUniqueId();
            if (ids.contains(id) != previous.contains(id)) refresh(viewer, owner);
        }
    }

    void setConcealed(Player owner, boolean hidden) {
        boolean changed = hidden ? concealed.add(owner.getEntityId()) : concealed.remove(owner.getEntityId());
        if (!changed || !owner.isOnline()) return;
        for (Player viewer : owner.getTrackedBy()) refresh(viewer, owner);
    }

    void deactivate(int entityId, Player owner) {
        concealed.remove(entityId);
        Set<UUID> audience = audiences.remove(entityId);
        if (audience == null || owner == null || !owner.isOnline() || owner.getEntityId() != entityId) return;
        for (Player viewer : owner.getTrackedBy()) {
            if (audience.contains(viewer.getUniqueId())) refresh(viewer, owner);
        }
    }

    void refresh(Player viewer, Player owner) {
        if (viewer.equals(owner) || !viewer.canSee(owner)) return;
        // Read the current flags and gear, including changes made while the outfit was worn.
        byte flags = WrappedDataWatcher.getEntityWatcher(owner).getByte(0);
        PacketContainer metadata = protocol.createPacket(PacketType.Play.Server.ENTITY_METADATA);
        metadata.getIntegers().write(0, owner.getEntityId());
        metadata.getDataValueCollectionModifier().write(0, List.of(new WrappedDataValue(0,
                WrappedDataWatcher.Registry.get((Type) Byte.class), flags)));
        protocol.sendServerPacket(viewer, metadata, true);
        Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : PLAYER_SLOTS) equipment.put(slot, owner.getInventory().getItem(slot));
        viewer.sendEquipmentChange(owner, equipment);
    }

    void close() {
        audiences.clear();
        concealed.clear();
        protocol.removePacketListener(listener);
    }
}
