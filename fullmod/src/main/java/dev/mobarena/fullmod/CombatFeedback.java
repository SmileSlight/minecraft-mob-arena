package dev.mobarena.fullmod;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Semantic keys for combat action-bar messages, with readable fallback text. */
public enum CombatFeedback {
    NOTICE("mobarena.feedback.combat_notice"),
    RESOURCE_SHORTAGE("mobarena.feedback.resource_shortage");

    private final String key;

    CombatFeedback(String key) {
        this.key = key;
    }

    public MutableComponent message(String text) {
        return Component.translatableWithFallback(key, "%s", text);
    }

    public boolean matches(Component message) {
        return message.getContents() instanceof TranslatableContents contents && key.equals(contents.getKey());
    }
}
