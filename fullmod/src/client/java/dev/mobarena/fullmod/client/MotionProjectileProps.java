package dev.mobarena.fullmod.client;

/** The studio clips include short, actor-relative flights. In a match, only the
 * world effect may draw them. Inspect the original clip sample before its
 * translation is blended back toward a loaded idle pose. */
final class MotionProjectileProps {
    private MotionProjectileProps() {}

    static boolean detached(String style, String bone, MotionLibrary.Clip clip, float time, float[] pose) {
        return switch (bone) {
            case "arrow" -> switch (style) {
                case "pillager" -> offRail(pose);
                // Keep the string stroke, including each draw in a rapid volley.
                case "skeleton" -> pose[1] > -3.0F;
                case "spider_jockey" -> pose[1] > -1.99F;
                // The hidden dart still travels in the source clip. Blending it
                // with a visible idle dart would make the empty rail fire again.
                case "piglin" -> pose[7] <= .0012F || pose[1] > 3F;
                default -> false;
            };
            case "bolt_heavy" -> style.equals("pillager") && offRail(pose);
            // During feeding and folding, each fork is 1.26 * scale from the
            // rail centre and never ahead of its fully seated tip at 10.95.
            case "bolt_left", "bolt_right" -> style.equals("pillager")
                    && (pose[1] > 10.96F || Math.abs(Math.abs(pose[0]) - 1.26F * pose[7]) > .01F);
            // Page3HeroVisuals draws the canister from the left hand onwards.
            case "smoke_ball" -> style.equals("pillager") && clip.id().equals("w");
            // skeleton_solo.throw_blade attaches it to the palm again at 80%.
            case "bone_blade" -> style.equals("skeleton") && clip.id().equals("q")
                    && time * (clip.frames() - 1) > clip.contact() && time < .8F;
            // The ricochet contact is the crossbow shot. The coin leaves the
            // hand earlier, at the same instant as in the ordinary E clip.
            case "coin" -> style.equals("piglin") && (clip.id().equals("e") || clip.id().equals("ricochet"))
                    && time * (clip.frames() - 1) > .375F * clip.fps();
            // Witch studio potion vials detach right at release contact so world-space lob projectiles take over!
            case "fx_vial0", "fx_vial1", "fx_vial2" -> style.equals("witch")
                    && time * (clip.frames() - 1) > Math.max(2, clip.contact());
            default -> false;
        };
    }

    private static boolean offRail(float[] pose) {
        // pillager_drum.apply_mag advances the nock from +.66 to -.70 as
        // the round grows. This also rejects the interpolated frame between
        // the demo projectile fading out in flight and the next round feeding.
        return pose[1] > .66F - 1.36F * pose[7] + .01F;
    }
}
