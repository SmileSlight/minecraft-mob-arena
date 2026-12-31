package dev.mobarena.fullmod.movement;

import dev.mobarena.fullmod.Wire;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;

/** One movement policy for client prediction and authoritative player packets. */
public final class HeroInput {
    private HeroInput() {}

    /** Practice uses the right-side camera. Match view 0 is north-up. */
    public static float overheadYaw(boolean match, int view) {
        if (!match) return -90;
        return switch (view) {
            case 1 -> 90;
            case 2 -> -90;
            default -> 180;
        };
    }

    /** Includes practice heroes. Hub visitors and parkour runners have no active hero. */
    public static boolean heroMovement(Player player, boolean active) {
        return active && player != null && player.isAlive() && !player.isSpectator()
                && !player.isPassenger() && !player.getAbilities().flying;
    }

    public static Input clampInput(Input input, int flags, boolean motion, boolean hero) {
        boolean move = motion || (flags & Wire.CONTROL_MOVE) != 0;
        boolean jump = hero || motion || (flags & Wire.CONTROL_JUMP) != 0;
        boolean shift = hero || move;
        boolean sprint = hero || move;
        if (!move && !(jump && input.jump()) && !(shift && input.shift()) && !(sprint && input.sprint())) return input;
        return new Input(!move && input.forward(), !move && input.backward(), !move && input.left(),
                !move && input.right(), !jump && input.jump(), !shift && input.shift(), !sprint && input.sprint());
    }
}
