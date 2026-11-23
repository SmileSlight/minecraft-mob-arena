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
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Changes the appearance sent to observers while keeping the real player targetable. */
final class RenderMask {
    private static final byte INVISIBLE = 0x20;
    private static final List<EquipmentSlot> PLAYER_SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND);
    private final Map<Integer, Set<UUID>> audiences = new ConcurrentHashMap<>();
    private final ProtocolManager protocol = ProtocolLibrary.getProtocolManager();
    private final PacketAdapter listener;

    RenderMask(MobWardrobePlugin plugin) {
        listener = new PacketAdapter(plugin, ListenerPriority.HIGHEST,
                PacketType.Play.Server.ENTITY_METADATA, PacketType.Play.Server.ENTITY_EQUIPMENT) {
            @Override
            public void onPacketSending(PacketEvent event) {
                if (event.isCancelled()) return;
                PacketContainer packet = event.getPacket();
                Set<UUID> audience = audiences.get(packet.getIntegers().read(0));
                if (audience == null || !audience.contains(event.getPlayer().getUniqueId())) return;
                if (event.getPacketType().equals(PacketType.Play.Server.ENTITY_METADATA)) {
                    maskFlags(event, packet);
                } else {
                    maskEquipment(event, packet);
                }
            }
        };
        protocol.addPacketListener(listener);
    }

    private static void maskFlags(PacketEvent event, PacketContainer packet) {
        List<WrappedDataValue> entries = packet.getDataValueCollectionModifier().read(0);
        for (int i = 0; i < entries.size(); i++) {
            WrappedDataValue entry = entries.get(i);
            if (entry.getIndex() == 0 && entry.getRawValue() instanceof Byte flags) {
                if ((flags & INVISIBLE) != 0) return;
                // Vanilla can broadcast the same packet to many connections (including the owner).
                List<WrappedDataValue> values = new ArrayList<>(entries);
                values.set(i, new WrappedDataValue(0, entry.getSerializer(), (byte) (flags | INVISIBLE)));
                PacketContainer copy = packet.shallowClone();
                copy.getDataValueCollectionModifier().write(0, values);
                event.setPacket(copy);
                return;
            }
        }
    }

    private static void maskEquipment(PacketEvent event, PacketContainer packet) {
        List<Pair<EnumWrappers.ItemSlot, ItemStack>> hidden = new ArrayList<>();
        for (var item : packet.getSlotStackPairLists().read(0)) {
            hidden.add(new Pair<>(item.getFirst(), new ItemStack(Material.AIR)));
        }
        PacketContainer copy = packet.shallowClone();
        copy.getSlotStackPairLists().write(0, hidden);
        event.setPacket(copy);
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

    void deactivate(int entityId, Player owner) {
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
        protocol.removePacketListener(listener);
    }
}
