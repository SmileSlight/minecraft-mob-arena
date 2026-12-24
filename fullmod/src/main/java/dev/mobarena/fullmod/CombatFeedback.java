package dev.mobarena.fullmod;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Semantic keys for combat action-bar messages, with readable fallback text. */
public enum CombatFeedback {
    TRAINING_METER("mobarena.feedback.training_meter"),
    NOTICE("mobarena.feedback.combat_notice"),
    TELEPORT("mobarena.feedback.teleport"),
    RESOURCE_SHORTAGE("mobarena.feedback.resource_shortage"),
    UNLEARNED_SKILL("mobarena.feedback.unlearned_skill");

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

    public static MutableComponent unlearnedSkill(int slot, boolean overhead) {
        String text = "尚未学习技能 · Ctrl + " + BattleKeys.skillNumber(slot, overhead) + " 加点";
        return Component.translatableWithFallback(UNLEARNED_SKILL.key, "%s", text, slot);
    }

    public static int unlearnedSlot(Component message) {
        if (!(message.getContents() instanceof TranslatableContents contents)
                || !UNLEARNED_SKILL.key.equals(contents.getKey())) return 0;
        Object[] args = contents.getArgs();
        if (args.length < 2 || !(args[1] instanceof Number number)) return 0;
        int slot = number.intValue();
        return slot >= 2 && slot <= 5 ? slot : 0;
    }
}
