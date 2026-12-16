package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.server.BasinPalette;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** Click the team's merchant stall using the same block columns as the live and distant terrain. */
final class MatchShopInteraction {
    private static MatchMap map;
    private static BasinPalette palette;

    private MatchShopInteraction() {}

    static boolean open(Minecraft mc, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT && button != GLFW.GLFW_MOUSE_BUTTON_RIGHT
                || mc.level == null || mc.player == null || mc.screen != null || mc.getOverlay() != null
                || !mc.isWindowActive() || !MatchClient.playing() || !MatchFog.active()) return false;
        var state = MatchClient.state();
        // The server authorizes the fountain radius and the waiting-to-respawn exception.
        int side = (int) ClientRoster.number(state, "side", -1);
        if (!ClientRoster.flag(state, "atShop") || side < 0 || side > 1
                || !state.has("centerX") || !state.has("groundY") || !state.has("centerZ")) return false;
        int x = state.get("centerX").getAsInt(), y = state.get("groundY").getAsInt(), z = state.get("centerZ").getAsInt();
        if (map == null || x != map.centerX() || y != map.groundY() || z != map.centerZ()) {
            map = new MatchMap(x, y, z);
            palette = new BasinPalette(map);
        }

        boolean overhead = MobaCamera.active();
        var camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.entity() != mc.player) return false;
        if (overhead) {
            if (!CombatPanels.cursorAvailable() || CombatPanels.pointerOverPanel()) return false;
        } else if (!mc.options.getCameraType().isFirstPerson() || mc.hitResult != null
                && mc.hitResult.getType() == HitResult.Type.ENTITY) return false;
        Vec3 ray = overhead ? MobaCamera.pointerRay(mc) : mc.player.getViewVector(camera.getPartialTickTime());
        if (ray == null) return false;
        Vec3 from = camera.position();
        var hit = CameraOcclusion.clipCursor(mc, from, from.add(ray.scale(overhead ? 96 : 24)));
        BlockPos pos = hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
        if (overhead && MobaCamera.observing()) {
            // A death camera can be in a different lane from its player. Test unloaded terrain
            // only up to the first real block, without requesting chunks or creating entities.
            BlockPos remote = distantHit(mc, from, hit.getLocation());
            if (remote != null) pos = remote;
        }
        if (pos == null || !CombatVisibility.overviewVisible(mc, Vec3.atCenterOf(pos))) return false;
        var expected = palette.merchantBlock(side, pos);
        if (expected == null || loaded(mc, pos) && !mc.level.getBlockState(pos).is(expected.getBlock())) return false;
        // A unit standing in front of the stall retains its normal attack/inspection action.
        if (overhead && (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? InspectionTarget.pick(mc) >= 0
                : !MobaCamera.observing() && MobaCamera.cursorTarget().entity() >= 0)) return false;
        MatchWalk.cancel();
        MatchHud.openShop();
        return true;
    }

    private static boolean loaded(Minecraft mc, BlockPos pos) {
        return mc.level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
    }

    private static BlockPos distantHit(Minecraft mc, Vec3 from, Vec3 end) {
        return BlockGetter.traverseBlocks(from, end, mc, (client, cell) -> {
            int offset = cell.getY() - map.groundY();
            if (offset < BasinPalette.MIN || offset > BasinPalette.MAX || loaded(client, cell)
                    || Math.abs(cell.getX() - map.centerX()) > MatchMap.HALF
                    || Math.abs(cell.getZ() - map.centerZ()) > MatchMap.HALF) return null;
            var state = palette.snapshot(cell.getX(), cell.getZ())[offset - BasinPalette.MIN];
            return state == null || state.getCollisionShape(EmptyBlockGetter.INSTANCE, cell).isEmpty()
                    ? null : cell.immutable();
        }, client -> null);
    }
}
