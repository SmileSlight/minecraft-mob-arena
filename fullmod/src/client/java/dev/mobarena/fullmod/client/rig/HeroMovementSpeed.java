package dev.mobarena.fullmod.client.rig;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Read the server's split movement attribute for local players, remote heroes and bots alike. */
public final class HeroMovementSpeed {
    private static final Identifier BASE = id("speed");
    private static final Identifier BURST = id("burst_speed");
    private static final Identifier STATUS = id("status_speed");
    private static final Identifier RATIO = id("status_move_ratio");

    private HeroMovementSpeed() {}

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("mobarena", name);
    }

    private static double amount(AttributeInstance speed, Identifier modifier) {
        var value = speed.getModifier(modifier);
        return value == null ? 0 : value.amount();
    }

    public static float ratio(LivingEntity entity) {
        var speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return 1;
        return HeroGait.ratio(speed.getBaseValue() + amount(speed, BASE),
                amount(speed, BURST), amount(speed, STATUS), amount(speed, RATIO));
    }
}
