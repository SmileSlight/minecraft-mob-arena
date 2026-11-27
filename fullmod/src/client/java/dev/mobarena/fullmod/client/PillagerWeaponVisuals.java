package dev.mobarena.fullmod.client;

/** Native item motion follows the same confirmed projectile as the actor rig. */
public final class PillagerWeaponVisuals {
    private PillagerWeaponVisuals() {}

    public static String selector(int actor) {
        float phase = PlayerActions.shotPhase(actor);
        int frame = phase < 0 ? -1 : Math.clamp((int)(phase * 6), 0, 5);
        boolean finale = PlayerActions.shotEmpowered(actor);
        return PillagerClient.weaponSelector(actor, frame, finale);
    }
}
