package dev.mobarena.platform.display;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.util.Transformation;

/** Values are owned by the renderer and are never mutated after publication. */
record DisplaySnapshot(int entityId, UUID entityUuid, PacketDisplayRenderer.Kind kind,
                       Location at, Object content, Transformation transform,
                       int interpolationTicks, PacketDisplayRenderer.Settings settings) {}
