package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Uses the native server-synchronized team relation; no guessed closest-player alliances. */
public final class FriendlyConcealment {
    private FriendlyConcealment() {}

    public static boolean concealed(Entity entity) {
        if (!(entity instanceof Player) || !entity.isInvisible()) return false;
        String hero = HeroAppearance.all().get(entity.getId());
        return hero != null && !hero.isEmpty();
    }

    public static boolean friendly(Entity entity) {
        var viewer = Minecraft.getInstance().player;
        return viewer != null && (entity == viewer || viewer.isAlliedTo(entity));
    }

    public static boolean visible(Entity entity) { return concealed(entity) && friendly(entity); }
    public static boolean visible(int actor) {
        var level = Minecraft.getInstance().level;
        return level != null && visible(level.getEntity(actor));
    }
}
