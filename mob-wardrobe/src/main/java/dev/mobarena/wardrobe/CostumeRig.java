package dev.mobarena.wardrobe;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Torso and two articulated limbs are meshes in the resource pack. The fourth mesh
 * marks the server's axis-aligned player bounds independently of body rotation. */
final class CostumeRig extends OutfitView {
    private double lastWidth = -1, lastHeight = -1;
    private final boolean wingMotion;
    private int lastPose = Integer.MIN_VALUE;

    CostumeRig(PacketDisplayRenderer renderer, LifecycleScope scope, Player owner, String id, Location base) {
        super(renderer, scope, owner, base);
        wingMotion = switch (id) {
            case "bee", "phantom", "ender_dragon", "guardian", "elder_guardian", "spider", "cave_spider",
                 "silverfish", "magma_cube", "slime", "wither", "blaze" -> true;
            default -> false;
        };
        try {
            for (String part : List.of("body", "left", "right", "bounds")) {
                var item = new ItemStack(Material.PAPER);
                String path = "outfit/" + (part.equals("bounds") ? "bounds" : id + "/" + part);
                item.editMeta(meta -> meta.setItemModel(new NamespacedKey("mobarena", path)));
                var at = base.clone();
                if (part.equals("bounds")) at.setYaw(0);
                var display = renderer.item(scope, at, item, audience());
                if (!display.alive()) throw new IllegalStateException("Costume display budget exhausted");
                displays.add(display);
                display.settings(PacketDisplayRenderer.Settings.defaults().brightness(-1, -1)
                        .viewRange(1.6f).culling(4, 3).teleportDuration(2));
            }
        } catch (RuntimeException e) {
            remove();
            throw e;
        }
    }

    @Override void update(Location at, long tick, double width, double height) {
        boolean moved = tick % 2 == 0 && !origin.equals(at);
        boolean changedPosition = moved && origin.distanceSquared(at) > 0;
        boolean dimensions = width != lastWidth || height != lastHeight;
        // Quantize the pose to avoid publishing four new matrices on every idle tick.
        int pose = (int) Math.round(4 * Math.sin(2 * Math.PI * (tick % 48) / 48));
        if (!dimensions && !moved && (pose == lastPose || tick % 3 != 0)) return;
        float relative = (float)(height / 1.8);
        for (int i = 0; i < displays.size(); i++) {
            var display = displays.get(i);
            boolean bounds = i == 3;
            if (moved && (!bounds || changedPosition)) {
                Location next = at.clone();
                if (bounds) next.setYaw(0);
                display.move(next);
            }
            boolean limb = i == 1 || i == 2;
            if (!dimensions && (!limb || tick % 3 != 0 || pose == lastPose)) continue;
            float angle = limb ? (float)Math.toRadians((i == 1 ? pose : -pose) * 1.6) : 0;
            Quaternionf rotation = wingMotion ? new Quaternionf().rotationZ(angle) : new Quaternionf().rotationX(angle);
            // Body and brackets share the midpoint of the current player bounding box.
            var offset = new Vector3f(0, .9f * relative, 0);
            Vector3f scale = new Vector3f((float)(width/.6), relative, (float)(width/.6));
            display.transform(new Transformation(offset, rotation, scale, new Quaternionf()), 3);
        }
        if (tick % 3 == 0 || dimensions) lastPose = pose;
        if (moved) origin = at.clone();
        lastWidth = width;
        lastHeight = height;
    }
}
