package dev.mobarena.fullmod.server;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The five Crown Court portals. All signs and sculptures are presentation-only. */
final class HubGates implements AutoCloseable {
    private record Gate(String key, Vec3 center, int facingX, int facingZ, double halfWidth) {
        /** A wider exit threshold prevents repeated opens when a player stops near an edge. */
        boolean contains(Vec3 feet, double margin) {
            double height = feet.y - center.y;
            if (height < -.65 - margin || height > 2.65 + margin) return false;
            double dx = feet.x - center.x, dz = feet.z - center.z;
            double depth = dx * facingX + dz * facingZ;
            double lateral = dx * facingZ - dz * facingX;
            return Math.abs(depth) <= 1.85 + margin && Math.abs(lateral) <= halfWidth + margin;
        }

        Vec3 offset(double across, double up, double towardCourt) {
            return center.add(facingZ * across + facingX * towardCourt, up,
                    facingZ * towardCourt - facingX * across);
        }
    }

    private static final List<Gate> GATES = List.of(
            new Gate("battle", HubTerrain.gate("battle"), 0, 1, 7.25),
            new Gate("training", HubTerrain.gate("training"), 0, 1, 4.25),
            new Gate("parkour", HubTerrain.gate("parkour"), 0, 1, 4.25),
            new Gate("shop", HubTerrain.gate("shop"), 1, 0, 4.25),
            new Gate("social", HubTerrain.gate("social"), -1, 0, 4.25));

    static boolean atGate(Vec3 feet) {
        for (Gate gate : GATES) if (gate.contains(feet, .95)) return true;
        return false;
    }

    private final ServerLevel level;
    private final ClientboundBundlePacket show;
    private final ClientboundRemoveEntitiesPacket hide;
    // A respawn or reconnect replaces the player object, even if the UUID stays the same.
    private final Map<ServerPlayer, Gate> visitors = new HashMap<>();

    HubGates(ServerLevel level) {
        this.level = level;
        var art = new CourtArt(level);
        for (Gate gate : GATES) art.build(gate);
        show = new ClientboundBundlePacket(List.copyOf(art.packets));
        hide = new ClientboundRemoveEntitiesPacket(art.ids.stream().mapToInt(Integer::intValue).toArray());
    }

    void tick() {
        visitors.keySet().removeIf(player -> {
            if (present(player)) return false;
            removeSigns(player);
            return true;
        });
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (!present(player)) continue;
            if (!visitors.containsKey(player)) {
                player.connection.send(show);
                visitors.put(player, null);
            }
            Gate previous = visitors.get(player);
            if (previous != null) {
                if (previous.contains(player.position(), .95)) continue;
                visitors.put(player, null);
            }
            if (player.containerMenu != player.inventoryMenu) continue;
            for (Gate gate : GATES) {
                if (!gate.contains(player.position(), 0)) continue;
                visitors.put(player, gate);
                HubServer.open(player, gate.key);
                break;
            }
        }
    }

    private boolean present(ServerPlayer player) {
        return player.level() == level && !player.isRemoved() && player.isAlive() && !player.isSpectator()
                && HubTerrain.inside(player.position()) && HubServer.free(player) && player.connection != null
                && player.connection.isAcceptingMessages() && player.connection.hasClientLoaded();
    }

    private void removeSigns(ServerPlayer player) {
        if (player.connection != null && player.connection.isAcceptingMessages()) player.connection.send(hide);
    }

    @Override public void close() {
        visitors.keySet().forEach(this::removeSigns);
        visitors.clear();
    }

    /**
     * Compile one immutable packet bundle per courtyard. The display IDs are allocated by vanilla,
     * but nothing joins the world's entity index or save, even if the server stops mid-visit.
     */
    private static final class CourtArt {
        private static final Block STONE = Blocks.DEEPSLATE_TILES;
        private static final Block MARBLE = Blocks.SMOOTH_QUARTZ;
        private static final Block GOLD = Blocks.GOLD_BLOCK;
        private static final Block TEAL = Blocks.WAXED_OXIDIZED_CUT_COPPER;
        private final ServerLevel level;
        private final List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
        private final List<Integer> ids = new ArrayList<>();

        CourtArt(ServerLevel level) { this.level = level; }

        private void build(Gate gate) {
            switch (gate.key) {
                case "battle" -> {
                    label(gate, "5 对 5 对战", "裂晶峡谷  ·  春日深渊", 0x88E9FF);
                    sentinel(gate, -1);
                    sentinel(gate, 1);
                }
                case "training" -> {
                    label(gate, "英雄训练场", "自由选将  ·  练习连招", 0xFFAC77);
                    target(gate);
                }
                case "parkour" -> {
                    label(gate, "天穹跑酷", "冰川 · 熔炉 · 八段试炼", 0xE0B2FF);
                    wings(gate);
                }
                case "shop" -> {
                    label(gate, "王城商店", "购买英雄与时装", 0xFFDA7B);
                    scales(gate);
                }
                case "social" -> {
                    label(gate, "王城社交", "好友  ·  邀请组队", 0xFFAACA);
                    heart(gate);
                }
            }
        }

        private void label(Gate gate, String name, String caption, int color) {
            boolean main = gate.key.equals("battle");
            double height = main ? 5.35 : 4.35;
            text(gate.offset(0, height, 1.1), Component.literal(name)
                    .withStyle(style -> style.withColor(color).withBold(true)), main ? 5.4f : 4.4f);
            text(gate.offset(0, height - .95, 1.1), Component.literal(caption)
                    .withStyle(style -> style.withColor(0xF3F2E3)), main ? 2.9f : 2.45f);
        }

        private void text(Vec3 pos, Component message, float scale) {
            var display = new Display.TextDisplay(EntityType.TEXT_DISPLAY, level);
            display.setText(message);
            display.setLineWidth(320);
            display.setFlags(Display.TextDisplay.FLAG_SHADOW);
            display.setBackgroundColor(0xAA101F2D);
            display.setBillboardConstraints(Display.BillboardConstraints.CENTER);
            display.setBrightnessOverride(Brightness.FULL_BRIGHT);
            display.setTransformation(new Transformation(null, null, new Vector3f(scale), null));
            display.setWidth(12);
            display.setHeight(3);
            add(display, pos);
        }

        /** Coordinates are local to the gate. The polished side of each piece faces the court. */
        private void piece(Gate gate, Block block, double x, double y, double z,
                           float width, float height, float depth, float roll) {
            var display = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
            display.setBlockState(block.defaultBlockState());
            var rotation = new Quaternionf().rotateY((float)Math.atan2(gate.facingX, gate.facingZ)).rotateZ(roll);
            var origin = new Vector3f(-width / 2, -height / 2, -depth / 2).rotate(rotation);
            display.setTransformation(new Transformation(origin, rotation, new Vector3f(width, height, depth), null));
            display.setWidth(4);
            display.setHeight(4);
            if (block == Blocks.SEA_LANTERN || block == Blocks.PEARLESCENT_FROGLIGHT
                    || block == Blocks.OCHRE_FROGLIGHT) display.setBrightnessOverride(Brightness.FULL_BRIGHT);
            add(display, gate.offset(x, y, z));
        }

        private void add(Display display, Vec3 position) {
            display.setPos(position);
            display.setViewRange(1.6f);
            var values = display.getEntityData().getNonDefaultValues();
            if (values == null) return;
            ids.add(display.getId());
            packets.add(new ClientboundAddEntityPacket(display.getId(), display.getUUID(),
                    position.x, position.y, position.z, 0, 0, display.getType(), 0, Vec3.ZERO, 0));
            packets.add(new ClientboundSetEntityDataPacket(display.getId(), values));
        }

        private void plinth(Gate gate, double x, Block trim) {
            piece(gate, STONE, x, .23, 4, 1.88f, .46f, 1.72f, 0);
            piece(gate, trim, x, .545, 4, 1.7f, .17f, 1.55f, 0);
            piece(gate, MARBLE, x, .735, 4, 1.52f, .21f, 1.4f, 0);
        }

        /** Mirrored marble wardens stand outside the approach, each carrying a crystal standard. */
        private void sentinel(Gate gate, int sign) {
            double x = 5.8 * sign;
            plinth(gate, x, Blocks.DIAMOND_BLOCK);
            for (int s : new int[]{-1, 1}) {
                piece(gate, STONE, x + s * .33, 1.39, 4, .52f, 1.12f, .65f, 0);
                piece(gate, MARBLE, x + s * .33, 1.08, 4.12, .56f, .51f, .75f, 0);
                piece(gate, TEAL, x + s * .78, 2.9, 4, .63f, .63f, 1.11f, 0);
                piece(gate, GOLD, x + s * .78, 2.66, 4, .66f, .12f, 1.13f, 0);
                piece(gate, MARBLE, x + s * .8, 2.28, 4.17, .42f, .76f, .53f, -.12f * s);
            }
            piece(gate, TEAL, x, 2.38, 4, 1.23f, 1.15f, .87f, 0);
            piece(gate, MARBLE, x, 2.41, 4.42, 1.05f, .88f, .15f, 0);
            piece(gate, Blocks.SEA_LANTERN, x, 2.53, 4.54, .39f, .39f, .11f, .7854f);
            piece(gate, GOLD, x, 1.94, 4, 1.31f, .19f, .93f, 0);
            piece(gate, MARBLE, x, 3.48, 4, .95f, 1f, .94f, 0);
            piece(gate, STONE, x, 3.47, 4.47, .8f, .29f, .075f, 0);
            piece(gate, Blocks.SEA_LANTERN, x, 3.49, 4.52, .62f, .082f, .05f, 0);
            piece(gate, GOLD, x, 3.89, 4, 1.08f, .16f, 1.04f, 0);
            piece(gate, TEAL, x, 4.09, 3.9, .26f, .43f, .91f, 0);
            x -= sign * .89;
            piece(gate, GOLD, x, 2.56, 4.42, .12f, 3.45f, .12f, 0);
            piece(gate, Blocks.DIAMOND_BLOCK, x, 4.45, 4.42, .49f, .49f, .49f, .7854f);
            piece(gate, Blocks.SEA_LANTERN, x, 4.45, 4.68, .21f, .21f, .08f, .7854f);
        }

        private void target(Gate gate) {
            plinth(gate, -3, Blocks.WAXED_CUT_COPPER);
            piece(gate, Blocks.STRIPPED_SPRUCE_LOG, -3, 1.81, 4, .37f, 1.94f, .38f, 0);
            piece(gate, Blocks.STRIPPED_SPRUCE_LOG, -3, 2.38, 4, 2.32f, .24f, .27f, -.1f);
            piece(gate, Blocks.HAY_BLOCK, -3, 2.39, 4.15, 1.6f, 1.52f, .56f, 0);
            piece(gate, Blocks.RED_CONCRETE, -3, 2.39, 4.47, .96f, .96f, .08f, .7854f);
            piece(gate, MARBLE, -3, 2.39, 4.53, .64f, .64f, .06f, .7854f);
            piece(gate, Blocks.OCHRE_FROGLIGHT, -3, 2.39, 4.58, .32f, .32f, .06f, .7854f);
        }

        private void wings(Gate gate) {
            plinth(gate, 3, Blocks.AMETHYST_BLOCK);
            piece(gate, Blocks.AMETHYST_BLOCK, 3, 1.86, 4, .92f, .92f, .84f, .7854f);
            piece(gate, Blocks.PEARLESCENT_FROGLIGHT, 3, 1.86, 4.45, .56f, .56f, .12f, .7854f);
            for (int s : new int[]{-1, 1}) {
                for (int n = 0; n < 3; n++) {
                    piece(gate, n == 2 ? GOLD : MARBLE, 3 + s * (.55 + n * .26), 2.23 + n * .19,
                            4, .24f, .74f + n * .18f, .32f, s * -.52f);
                }
            }
        }

        private void scales(Gate gate) {
            plinth(gate, 3, GOLD);
            piece(gate, TEAL, 3, 1.91, 4, .22f, 2.14f, .27f, 0);
            piece(gate, GOLD, 3, 2.72, 4, 2.36f, .18f, .22f, 0);
            piece(gate, Blocks.OCHRE_FROGLIGHT, 3, 3.06, 4, .43f, .43f, .38f, .7854f);
            for (int s : new int[]{-1, 1}) {
                double x = 3 + s * .92;
                for (int edge : new int[]{-1, 1}) {
                    piece(gate, GOLD, x + edge * .17, 2.19, 4, .055f, 1f, .07f, edge * .35f);
                }
                piece(gate, Blocks.WAXED_CUT_COPPER, x, 1.72, 4, .83f, .18f, .7f, 0);
                piece(gate, s == 1 ? Blocks.EMERALD_BLOCK : Blocks.GOLD_BLOCK, x, 1.95, 4, .34f, .32f, .32f, 0);
            }
        }

        private void heart(Gate gate) {
            plinth(gate, -3, Blocks.PINK_GLAZED_TERRACOTTA);
            piece(gate, Blocks.PINK_CONCRETE, -3, 1.98, 4, 1.28f, 1.28f, .52f, .7854f);
            for (int s : new int[]{-1, 1}) {
                piece(gate, Blocks.PINK_CONCRETE, -3 + s * .49, 2.48, 4, .91f, .91f, .52f, 0);
            }
            piece(gate, Blocks.PEARLESCENT_FROGLIGHT, -3.53, 2.66, 4.3, .34f, .17f, .11f, 0);
            piece(gate, GOLD, -3, 1.08, 4, .27f, .51f, .31f, 0);
        }
    }
}
