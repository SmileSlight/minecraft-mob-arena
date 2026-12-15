package dev.mobarena.fullmod.data;

/** Drowned R and Charged Creeper Q. Wire.Cue stores unit direction, so carry the length in the upper flag bits.
 * Keep the lower 12 bits for the shared rank and combat flags. */
public final class SurgeCue {
    private SurgeCue() {}

    public static int lengthFlags(double distance) {
        return (int) Math.clamp(Math.round(distance * 256), 1L, 65535L) << 12;
    }

    public static double distance(int flags) {
        int encoded = (flags >>> 12) & 0xffff;
        return encoded == 0 ? 1.0 : encoded / 256.0;
    }
}
