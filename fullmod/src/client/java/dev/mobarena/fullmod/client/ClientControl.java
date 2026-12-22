package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.data.SkillPresentation;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.movement.HeroInput;
import dev.mobarena.fullmod.movement.NativeAttackItems;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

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
        flags = control.flags() & (Wire.CONTROL_MOVE | Wire.CONTROL_JUMP | Wire.CONTROL_ATTACK
                | Wire.CONTROL_CAST | Wire.CONTROL_SUPPRESSION | Wire.CONTROL_KEEP_TARGET);
        var level = Minecraft.getInstance().level;
        until = MatchClient.visualNanos(System.nanoTime()) + Math.clamp(control.duration(), 0, 1200 * EngineClock.scale(level)) * EngineClock.nanosPerTick(level);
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
        else if (MatchClient.visualNanos(System.nanoTime()) >= until) flags = 0;
    }

    public static int flags() {
        if (MatchClient.paused() || MobaCamera.observing()) return Wire.CONTROL_MOVE | Wire.CONTROL_JUMP | Wire.CONTROL_ATTACK
                | Wire.CONTROL_CAST | Wire.CONTROL_SUPPRESSION;
        return MatchClient.visualNanos(System.nanoTime()) < until ? flags : 0;
    }
    public static boolean locksMove() { return (flags() & Wire.CONTROL_MOVE) != 0; }
    public static boolean heroMovement() {
        return HeroInput.heroMovement(Minecraft.getInstance().player, SkeletonClient.active());
    }
    public static boolean locksJump() { return heroMovement() || (flags() & Wire.CONTROL_JUMP) != 0; }

    /** KeyboardInput and the path follower supply directions. Keep vanilla's axial
     * impulse in every direction, including after camera rotation. Shift remains
     * available for hero interactions, but doesn't apply a second speed multiplier. */
    public static Vec2 heroImpulse(Vec2 direction) {
        return direction.lengthSquared() == 0 ? Vec2.ZERO : direction.normalized().scale(.98f);
    }
    public static boolean allowsAttack() { return (flags() & Wire.CONTROL_ATTACK) == 0; }
    // A self-imposed ethereal form can suspend a retained target without allowing any new attack.
    static boolean canKeepTarget() { return canKeepTarget(flags()); }
    static boolean canKeepTarget(int control) {
        return (control & Wire.CONTROL_SUPPRESSION) == 0
                && ((control & Wire.CONTROL_ATTACK) == 0 || (control & Wire.CONTROL_KEEP_TARGET) != 0);
    }
    public static boolean allowsCast() { return (flags() & (Wire.CONTROL_CAST | Wire.CONTROL_SUPPRESSION)) == 0; }

    /** The default lock remains intact; only this actual active skill can cleanse its own control. */
    public static boolean allowsCast(int slot) { return allowsCast() || canCleanseCast(slot); }

    public static boolean canCleanseCast(int slot) {
        if ((flags() & Wire.CONTROL_SUPPRESSION) != 0 || slot < 2 || slot > 5 || !SkeletonClient.active()) return false;
        var client = Minecraft.getInstance();
        var meta = SkeletonClient.heroState();
        if (client.level == null || client.player == null || !client.player.isAlive() || client.player.isSpectator() || meta == null)
            return false;
        String id = switch (slot) {
            case 2 -> meta.activeQ(); case 3 -> meta.activeW();
            case 4 -> meta.activeE(); case 5 -> meta.activeR(); default -> "";
        };
        // A missing/delayed active-skill identity must not fall back to a possibly different base variant.
        return !id.isEmpty() && SkillPresentation.selfCleanse(ClientRoster.skill(meta.hero(), id));
    }

    public static Input clamp(Input input) {
        if (MatchClient.paused() || MobaCamera.observing()) return Input.EMPTY;
        return HeroInput.clampInput(input, flags(), ClientMotion.driving(), heroMovement());
    }
}
