package dev.mobarena.fullmod.visual;

/** Projection of the animated camp silhouette onto the camera's up axis, in blocks. */
final class CampBarHeight {
    private CampBarHeight() {}

    // Compare projected centres at the camp's depth. Reserve the hero's number above
    // the green bar and the shield/ammo row below it, even when a wolf stands at their feet.
    static double clearSelf(double rise, double dx, double dy, double scale) {
        if (scale <= 0 || Math.abs(dx) >= .72 * (1 + scale) || dy <= -.32 - .30 * scale) return rise;
        return rise + Math.max(0, .15 + .38 * scale - dy);
    }

    static double rise(String model, double cameraUpY) {
        double vertical = Math.clamp(Math.abs(cameraUpY), 0, 1);
        double horizontal = Math.sqrt(1 - vertical * vertical);
        // Keep the anchor stable during attacks. Include the wing stroke, jumping toad and
        // raised arms, rather than following the animated joints or the vanilla carrier.
        double height = MatchCampArt.height(model) + switch (model) {
            case "dragon" -> 1.22;
            case "gromp" -> .42;
            case "blue", "baron", "red", "herald" -> .26;
            default -> .14;
        };
        double radius = switch (model) {
            case "dragon" -> 3.32;
            case "baron" -> 2.55;
            case "herald" -> 2.40;
            case "red" -> 1.88;
            case "blue" -> 1.68;
            case "gromp", "wolves", "scuttle", "krugs" -> 1.38;
            case "raptors" -> 1.06;
            case "small_wolf" -> .91;
            case "small_krug" -> .83;
            case "small_raptor" -> .61;
            default -> 1;
        };
        return .22 + vertical * height + horizontal * radius;
    }
}
