package dev.mobarena.fullmod.data;

/** Slime-only impact flags. Bits 0..2 are reserved for the skill rank. */
public final class SlimeCue {
    public static final int ENEMY_CONTACT = 1 << 3;
    public static final int REPEAT_HIT = 1 << 4;
    public static final int FRIENDLY_CONTACT = 1 << 5;

    private SlimeCue() {}
}
