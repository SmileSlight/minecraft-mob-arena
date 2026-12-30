package dev.mobarena.fullmod.data;

/** Rod centres and the separate inner and outer damage boundaries used by tickBlaze. */
public enum BlazeOrbitRange {
    NORMAL(1.8, 0, ""),
    EXPANDED(3.2, 40, "blaze_orbit_expand"),
    OVERHEATED(4.2, 70, "blaze_overheat");

    public final double track;
    public final int legacyTicks;
    public final String event;
    private final String kind;

    BlazeOrbitRange(double track, int legacyTicks, String event) {
        this.track = track;
        this.legacyTicks = legacyTicks;
        this.event = event;
        this.kind = "visual:v23_" + event;
    }

    public static BlazeOrbitRange active(boolean overheat, boolean expanded) {
        return overheat ? OVERHEATED : expanded ? EXPANDED : NORMAL;
    }

    public double seconds() { return legacyTicks / 20.0; }
    public double radiansPerTick() { return this == OVERHEATED ? .22 : .12; }
    public double inner(double radius) { return this == OVERHEATED ? 0 : Math.max(.4, radius - .85); }
    public double outer(double radius) { return radius + .5; }
    public String kind() { return kind; }
}
