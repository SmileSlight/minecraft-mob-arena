package dev.mobarena.platform.display;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.ProtocolManager;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.utility.MinecraftReflection;
import com.comphenix.protocol.wrappers.WrappedBlockData;
import com.comphenix.protocol.wrappers.WrappedChatComponent;
import com.comphenix.protocol.wrappers.WrappedDataValue;
import com.comphenix.protocol.wrappers.WrappedDataWatcher;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Version-gated transport. Allocating a packet ID never creates a world entity. */
final class DisplayPacketCodec implements DisplayTransport {
    private record Key(int index, WrappedDataWatcher.Serializer serializer) {
        WrappedDataValue value(Object value) {
            return WrappedDataValue.fromWrappedValue(index, serializer, value);
        }
    }

    private final ProtocolManager manager;
    private final AtomicInteger ids;
    private final Constructor<?> vector, spawn, position, positionPacket;
    private final Object zero, itemType, blockType, textType;
    private final Key flags, silent, gravity;
    private final Key start, duration, teleportDuration, translation, scale, left, right;
    private final Key billboard, brightness, viewRange, shadowRadius, shadowStrength, width, height, glow;
    private final Key item, itemTransform, block, text, lineWidth, background, opacity, textFlags;

    DisplayPacketCodec() {
        if (!"1.21.11".equals(Bukkit.getMinecraftVersion()))
            throw new IllegalStateException("MobPlatform display codec requires Minecraft 1.21.11; found "
                    + Bukkit.getMinecraftVersion());
        manager = ProtocolLibrary.getProtocolManager();
        try {
            Class<?> entity = MinecraftReflection.getEntityClass();
            Class<?> display = MinecraftReflection.getMinecraftClass("world.entity.Display");
            Class<?> items = MinecraftReflection.getMinecraftClass("world.entity.Display$ItemDisplay");
            Class<?> blocks = MinecraftReflection.getMinecraftClass("world.entity.Display$BlockDisplay");
            Class<?> texts = MinecraftReflection.getMinecraftClass("world.entity.Display$TextDisplay");
            flags = key(entity, "DATA_SHARED_FLAGS_ID");
            silent = key(entity, "DATA_SILENT");
            gravity = key(entity, "DATA_NO_GRAVITY");
            start = key(display, "DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID");
            duration = key(display, "DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID");
            teleportDuration = key(display, "DATA_POS_ROT_INTERPOLATION_DURATION_ID");
            translation = key(display, "DATA_TRANSLATION_ID");
            scale = key(display, "DATA_SCALE_ID");
            left = key(display, "DATA_LEFT_ROTATION_ID");
            right = key(display, "DATA_RIGHT_ROTATION_ID");
            billboard = key(display, "DATA_BILLBOARD_RENDER_CONSTRAINTS_ID");
            brightness = key(display, "DATA_BRIGHTNESS_OVERRIDE_ID");
            viewRange = key(display, "DATA_VIEW_RANGE_ID");
            shadowRadius = key(display, "DATA_SHADOW_RADIUS_ID");
            shadowStrength = key(display, "DATA_SHADOW_STRENGTH_ID");
            width = key(display, "DATA_WIDTH_ID");
            height = key(display, "DATA_HEIGHT_ID");
            glow = key(display, "DATA_GLOW_COLOR_OVERRIDE_ID");
            item = key(items, "DATA_ITEM_STACK_ID");
            itemTransform = key(items, "DATA_ITEM_DISPLAY_ID");
            block = key(blocks, "DATA_BLOCK_STATE_ID");
            text = key(texts, "DATA_TEXT_ID");
            lineWidth = key(texts, "DATA_LINE_WIDTH_ID");
            background = key(texts, "DATA_BACKGROUND_COLOR_ID");
            opacity = key(texts, "DATA_TEXT_OPACITY_ID");
            textFlags = key(texts, "DATA_STYLE_FLAGS_ID");
            validateKeys(item, itemTransform);
            validateKeys(block);
            validateKeys(text, lineWidth, background, opacity, textFlags);

            Field counter = entity.getDeclaredField("ENTITY_COUNTER");
            counter.setAccessible(true);
            ids = (AtomicInteger) counter.get(null);
            Class<?> vec = MinecraftReflection.getVec3DClass();
            vector = vec.getConstructor(double.class, double.class, double.class);
            zero = vector.newInstance(0d, 0d, 0d);
            Class<?> types = MinecraftReflection.getMinecraftClass("world.entity.EntityType");
            itemType = types.getField("ITEM_DISPLAY").get(null);
            blockType = types.getField("BLOCK_DISPLAY").get(null);
            textType = types.getField("TEXT_DISPLAY").get(null);
            spawn = MinecraftReflection.getMinecraftClass("network.protocol.game.ClientboundAddEntityPacket")
                    .getConstructor(int.class, UUID.class, double.class, double.class, double.class,
                            float.class, float.class, types, int.class, vec, double.class);
            Class<?> pose = MinecraftReflection.getMinecraftClass("world.entity.PositionMoveRotation");
            position = pose.getConstructor(vec, vec, float.class, float.class);
            positionPacket = MinecraftReflection.getMinecraftClass("network.protocol.game.ClientboundEntityPositionSyncPacket")
                    .getConstructor(int.class, pose, boolean.class);
            probe();
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new IllegalStateException("Minecraft 1.21.11 display metadata/packet initialization failed; "
                    + "use the pinned ProtocolLib build. No real-entity fallback is permitted.", error);
        }
    }

    private static Key key(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        Object accessor = field.get(null);
        Method index = accessor.getClass().getMethod("id");
        Method serializer = accessor.getClass().getMethod("serializer");
        int id = (Integer) index.invoke(accessor);
        var wrapped = WrappedDataWatcher.Registry.fromHandle(serializer.invoke(accessor));
        if (id < 0 || id > 254 || wrapped == null)
            throw new IllegalStateException("Invalid display metadata accessor " + owner.getName() + "." + name);
        return new Key(id, wrapped);
    }

    private void validateKeys(Key... specific) {
        Set<Integer> indices = new HashSet<>();
        List<Key> shared = List.of(flags, silent, gravity, start, duration, teleportDuration, translation,
                scale, left, right, billboard, brightness, viewRange, shadowRadius, shadowStrength, width, height, glow);
        for (Key key : shared) if (!indices.add(key.index()))
            throw new IllegalStateException("Duplicate shared display metadata index " + key.index());
        for (Key key : specific) if (!indices.add(key.index()))
            throw new IllegalStateException("Duplicate subtype display metadata index " + key.index());
    }

    private void probe() throws ReflectiveOperationException {
        Location at = new Location(null, 0, 0, 0);
        var transform = PacketDisplayRenderer.identity();
        var settings = PacketDisplayRenderer.Settings.defaults();
        for (var kind : PacketDisplayRenderer.Kind.values()) {
            Object content = switch (kind) {
                case ITEM -> new ItemStack(Material.STONE);
                case BLOCK -> Bukkit.createBlockData(Material.STONE);
                case TEXT -> Component.empty();
            };
            var sample = new DisplaySnapshot(1, UUID.randomUUID(), kind, at, content, transform, 0, settings);
            spawnPacket(sample);
            metadataPacket(sample, null);
            movementPacket(sample);
        }
        PacketContainer destroy = manager.createPacket(PacketType.Play.Server.ENTITY_DESTROY);
        if (destroy.getIntLists().size() == 0 && destroy.getIntegerArrays().size() == 0)
            throw new IllegalStateException("Unsupported entity destroy packet structure");
    }

    @Override public int nextEntityId() {
        return EntityIds.allocate(ids);
    }

    private PacketContainer spawnPacket(DisplaySnapshot display) throws ReflectiveOperationException {
        Location at = display.at();
        Object type = switch (display.kind()) {
            case ITEM -> itemType; case BLOCK -> blockType; case TEXT -> textType;
        };
        Object packet = spawn.newInstance(display.entityId(), display.entityUuid(), at.getX(), at.getY(), at.getZ(),
                at.getPitch(), at.getYaw(), type, 0, zero, (double) at.getYaw());
        return new PacketContainer(PacketType.Play.Server.SPAWN_ENTITY, packet);
    }

    private PacketContainer metadataPacket(DisplaySnapshot display, DisplaySnapshot previous) {
        boolean initial = previous == null;
        var values = new ArrayList<WrappedDataValue>(24);
        if (initial) {
            values.add(flags.value((byte) 0));
            values.add(silent.value(true));
            values.add(gravity.value(true));
            values.add(shadowRadius.value(0f));
            values.add(shadowStrength.value(0f));
            values.add(glow.value(-1));
        }
        if (initial || !display.settings().equals(previous.settings())) {
            var setting = display.settings();
            values.add(teleportDuration.value(setting.teleportTicks));
            values.add(billboard.value((byte) setting.billboard.ordinal()));
            values.add(brightness.value(setting.blockLight < 0 ? -1 : setting.blockLight << 4 | setting.skyLight << 20));
            values.add(viewRange.value(setting.viewRange));
            values.add(width.value(setting.width));
            values.add(height.value(setting.height));
            if (display.kind() == PacketDisplayRenderer.Kind.ITEM)
                values.add(itemTransform.value((byte) setting.itemTransform.ordinal()));
            if (display.kind() == PacketDisplayRenderer.Kind.TEXT) {
                values.add(lineWidth.value(setting.lineWidth));
                values.add(background.value(setting.background));
                values.add(opacity.value(setting.opacity));
                values.add(textFlags.value((byte) ((setting.shadowed ? 1 : 0) | (setting.seeThrough ? 2 : 0))));
            }
        }
        if (initial || display.interpolationTicks() != previous.interpolationTicks()
                || !display.transform().equals(previous.transform())) {
            values.add(start.value(0));
            values.add(duration.value(display.interpolationTicks()));
            var pose = display.transform();
            values.add(translation.value(pose.getTranslation()));
            values.add(scale.value(pose.getScale()));
            values.add(left.value(pose.getLeftRotation()));
            values.add(right.value(pose.getRightRotation()));
        }
        if (initial || display.content() != previous.content()) {
            switch (display.kind()) {
                case ITEM -> values.add(item.value(display.content()));
                case BLOCK -> values.add(block.value(WrappedBlockData.createData((BlockData) display.content())));
                case TEXT -> values.add(text.value(WrappedChatComponent.fromJson(
                        GsonComponentSerializer.gson().serialize((Component) display.content()))));
            }
        }
        PacketContainer packet = manager.createPacket(PacketType.Play.Server.ENTITY_METADATA);
        packet.getIntegers().write(0, display.entityId());
        packet.getDataValueCollectionModifier().write(0, values);
        return packet;
    }

    private PacketContainer movementPacket(DisplaySnapshot display) throws ReflectiveOperationException {
        Location at = display.at();
        Object coordinates = vector.newInstance(at.getX(), at.getY(), at.getZ());
        Object pose = position.newInstance(coordinates, zero, at.getYaw(), at.getPitch());
        return new PacketContainer(PacketType.Play.Server.ENTITY_POSITION_SYNC,
                positionPacket.newInstance(display.entityId(), pose, false));
    }

    @Override public void spawn(Player viewer, DisplaySnapshot display) {
        try {
            manager.sendServerPacket(viewer, spawnPacket(display));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot construct a virtual display spawn packet", error);
        }
    }

    @Override public void metadata(Player viewer, DisplaySnapshot display, DisplaySnapshot previous) {
        manager.sendServerPacket(viewer, metadataPacket(display, previous));
    }

    @Override public void move(Player viewer, DisplaySnapshot display) {
        try {
            manager.sendServerPacket(viewer, movementPacket(display));
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot construct a virtual display position packet", error);
        }
    }

    @Override public void destroy(Player viewer, int entityId) {
        PacketContainer packet = manager.createPacket(PacketType.Play.Server.ENTITY_DESTROY);
        if (packet.getIntLists().size() > 0) packet.getIntLists().write(0, List.of(entityId));
        else packet.getIntegerArrays().write(0, new int[] {entityId});
        manager.sendServerPacket(viewer, packet);
    }
}
