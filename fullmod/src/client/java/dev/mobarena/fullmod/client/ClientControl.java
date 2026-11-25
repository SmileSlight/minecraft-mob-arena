package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.movement.NativeAttackItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;

/** Input locks are leases; a lost lifecycle callback cannot leave the next world immobilized. */
public final class ClientControl {
    private static int serial = -1, flags;
    private static long until;
    private ClientControl() {}

    public static void receive(Wire.Control control) {
        var player = Minecraft.getInstance().player;
        if (player == null || control.actor() != player.getId() || control.serial() <= 0
                || control.serial() <= serial && !(serial > Integer.MAX_VALUE - 1024 && control.serial() < 1024)) return;
        serial = control.serial();
        flags = control.flags() & (Wire.CONTROL_MOVE | Wire.CONTROL_JUMP | Wire.CONTROL_ATTACK | Wire.CONTROL_CAST);
        until = System.nanoTime() + Math.clamp(control.duration(), 0, 1200) * 50_000_000L;
        if ((flags & Wire.CONTROL_ATTACK) != 0 && player.isUsingItem() && NativeAttackItems.offensive(player.getUseItem())) player.stopUsingItem();
        if ((flags & Wire.CONTROL_MOVE) != 0) {
            player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
            player.setSprinting(false);
        }
    }

    public static void clear() { flags = 0; until = 0; serial = -1; }

    public static void tick() {
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || !client.player.isAlive() || client.player.isSpectator()) clear();
        else if (System.nanoTime() >= until) flags = 0;
    }

    public static int flags() { return System.nanoTime() < until ? flags : 0; }
    public static boolean locksMove() { return (flags() & Wire.CONTROL_MOVE) != 0; }
    public static boolean locksJump() { return (flags() & Wire.CONTROL_JUMP) != 0; }
    public static boolean allowsAttack() { return (flags() & Wire.CONTROL_ATTACK) == 0; }
    public static boolean allowsCast() { return (flags() & Wire.CONTROL_CAST) == 0; }

    public static Input clamp(Input input) {
        boolean move = locksMove() || ClientMotion.driving();
        boolean jump = locksJump() || ClientMotion.driving();
        return !move && !jump ? input : new Input(!move && input.forward(), !move && input.backward(),
                !move && input.left(), !move && input.right(), !jump && input.jump(), input.shift(), !move && input.sprint());
    }
}
