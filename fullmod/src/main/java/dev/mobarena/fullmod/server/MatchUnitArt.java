package dev.mobarena.fullmod.server;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Non-colliding masonry and crystal shells. Only the central living anchor can take damage. */
final class MatchUnitArt {
    private MatchUnitArt() {}

    static void uniform(Mob mob, int side, boolean heavy, Item hand) {
        int dye = side == 0 ? 0x34a7ff : 0xed4337;
        equip(mob, EquipmentSlot.HEAD, heavy ? (side == 0 ? Items.DIAMOND_HELMET : Items.GOLDEN_HELMET)
                : Items.LEATHER_HELMET, heavy ? 0 : dye);
        equip(mob, EquipmentSlot.CHEST, Items.LEATHER_CHESTPLATE, dye);
        if (heavy) equip(mob, EquipmentSlot.LEGS, Items.IRON_LEGGINGS, 0);
        equip(mob, EquipmentSlot.MAINHAND, hand, 0);
    }

    private static void equip(Mob mob, EquipmentSlot slot, Item item, int dye) {
        ItemStack stack = new ItemStack(item);
        // Team colours must never give one wave a higher physical resistance.
        stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        if (dye != 0) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(dye));
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, 0);
    }

    static List<Display.BlockDisplay> monument(ServerLevel world, Vec3 at, int side, String kind) {
        var parts = new ArrayList<Display.BlockDisplay>();
        Block stone = side == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.POLISHED_BLACKSTONE_BRICKS;
        Block trim = side == 0 ? Blocks.OXIDIZED_COPPER : Blocks.CUT_COPPER;
        Block gem = side == 0 ? Blocks.DIAMOND_BLOCK : Blocks.REDSTONE_BLOCK;
        Block lens = side == 0 ? Blocks.SEA_LANTERN : Blocks.OCHRE_FROGLIGHT;
        boolean tower = kind.equals("tower");
        float scale = kind.equals("nexus") ? 1.35f : 1;
        piece(world, at, parts, stone, 0, 0, 0, 2.45f * scale, .45f, 2.45f * scale, 0, false);
        piece(world, at, parts, trim, 0, .44f, 0, 2.05f * scale, .25f, 2.05f * scale, 0, false);
        if (tower) {
            piece(world, at, parts, stone, 0, .65f, 0, 1.6f, 1.85f, 1.6f, 0, false);
            piece(world, at, parts, gem, 0, 1.05f, 0, 1.7f, .17f, 1.7f, 0, true);
            piece(world, at, parts, trim, 0, 2.44f, 0, 2.06f, .34f, 2.06f, 0, false);
            piece(world, at, parts, lens, 0, 2.77f, 0, 1.27f, 1.16f, 1.27f, .7854f, true);
            for (int sign : new int[]{-1, 1}) {
                piece(world, at, parts, stone, sign * .86f, 2.65f, 0, .39f, 1.28f, .78f, 0, false);
            }
        } else {
            piece(world, at, parts, gem, 0, .66f, 0, 1.6f * scale, 1.8f * scale, 1.6f * scale, .7854f, true);
            piece(world, at, parts, lens, 0, 1.57f * scale, 0, 1.73f * scale, .23f, 1.73f * scale, .7854f, true);
            piece(world, at, parts, lens, 0, 1.8f * scale + .66f, 0, .82f * scale, .42f, .82f * scale, .7854f, true);
            for (int sign : new int[]{-1, 1}) {
                piece(world, at, parts, trim, sign * 1.15f * scale, .6f, 0, .39f, 1.36f * scale, .65f, 0, false);
            }
        }
        return parts;
    }

    private static void piece(ServerLevel world, Vec3 at, List<Display.BlockDisplay> parts, Block block,
                              float x, float y, float z, float width, float height, float depth,
                              float yaw, boolean glow) {
        var display = EntityType.BLOCK_DISPLAY.create(world, EntitySpawnReason.TRIGGERED);
        if (display == null) return;
        display.setBlockState(block.defaultBlockState());
        display.setPos(at);
        var rotation = new Quaternionf().rotateY(yaw);
        var origin = new Vector3f(-width * .5f, 0, -depth * .5f).rotate(rotation).add(x, y, z);
        display.setTransformation(new Transformation(origin, rotation, new Vector3f(width, height, depth), null));
        display.setWidth(5);
        display.setHeight(5);
        if (glow) display.setBrightnessOverride(Brightness.FULL_BRIGHT);
        if (MatchUnits.place(world, display)) parts.add(display);
    }
}
