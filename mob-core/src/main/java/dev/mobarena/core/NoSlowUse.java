package dev.mobarena.core;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.UseEffects;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import org.bukkit.inventory.ItemStack;

import java.util.Objects;

/** Native held-input tracking without changing the player's movement attributes. */
final class NoSlowUse {
    static final String MINIMUM_MINECRAFT_VERSION = "1.21.11";
    static final int MINIMUM_CLIENT_PROTOCOL = 774;
    private static final int SNAPSHOT_PROTOCOL_FLAG = 1 << 30;
    private record Capability(DataComponentType.Valued<UseEffects> type, UseEffects value,
                              Consumable heldInput, String reason) {}
    private static final class NativeComponents {
        static volatile Capability capability = discover();
    }

    private NoSlowUse() {}

    static boolean available() {
        return NativeComponents.capability.type() != null;
    }

    static boolean supportsClient(int protocol) {
        return protocol >= MINIMUM_CLIENT_PROTOCOL && (protocol & SNAPSHOT_PROTOCOL_FLAG) == 0;
    }

    static String unavailableReason() {
        return NativeComponents.capability.reason();
    }

    /** False leaves a non-consuming item; callers must separately check the player's protocol. */
    static boolean configure(ItemStack item) {
        Objects.requireNonNull(item, "item");
        Capability nativeUse = NativeComponents.capability;
        if (nativeUse.type() == null) {
            item.unsetData(DataComponentTypes.CONSUMABLE);
            return false;
        }
        try {
            if (nativeUse.value().equals(item.getData(nativeUse.type()))
                    && nativeUse.heldInput().equals(item.getData(DataComponentTypes.CONSUMABLE))) return true;
            item.unsetData(DataComponentTypes.CONSUMABLE);
            // Apply USE_EFFECTS first: a failure must never leave the slow vanilla consumable.
            item.setData(nativeUse.type(), nativeUse.value());
            item.setData(DataComponentTypes.CONSUMABLE, nativeUse.heldInput());
            return true;
        } catch (RuntimeException | LinkageError failure) {
            NativeComponents.capability = unavailable(failure);
            item.unsetData(DataComponentTypes.CONSUMABLE);
            return false;
        }
    }

    static void clear(ItemStack item) {
        Objects.requireNonNull(item, "item").unsetData(DataComponentTypes.CONSUMABLE);
    }

    private static Capability discover() {
        try {
            UseEffects value = UseEffects.useEffects().canSprint(true).speedMultiplier(1.0f)
                    .interactVibrations(false).build();
            if (!value.canSprint() || value.speedMultiplier() != 1.0f)
                return new Capability(null, null, null, "USE_EFFECTS did not retain the no-slow settings");
            Consumable heldInput = Consumable.consumable().consumeSeconds(3600)
                    .animation(ItemUseAnimation.NONE).hasConsumeParticles(false).build();
            return new Capability(DataComponentTypes.USE_EFFECTS, value, heldInput, "");
        } catch (RuntimeException | LinkageError failure) {
            return unavailable(failure);
        }
    }

    private static Capability unavailable(Throwable failure) {
        return new Capability(null, null, null, "Paper " + MINIMUM_MINECRAFT_VERSION + "+ USE_EFFECTS unavailable: "
                + failure.getClass().getSimpleName()
                + (failure.getMessage() == null ? "" : ": " + failure.getMessage()));
    }
}
