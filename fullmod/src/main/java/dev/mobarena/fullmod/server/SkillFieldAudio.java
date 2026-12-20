package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.server.ArenaJson.*;

/** One timeline per real field, independent of the number of victims and damage pulses. */
final class SkillFieldAudio {
    private final boolean impact, loop, end;
    private boolean started;
    private long nextLoop;

    private SkillFieldAudio(boolean impact, boolean loop, boolean end) {
        this.impact = impact;
        this.loop = loop;
        this.end = end;
    }

    static SkillFieldAudio of(JsonObject skill) {
        boolean impact = CombatSounds.custom(skill, "impact");
        boolean loop = CombatSounds.custom(skill, "loop");
        boolean end = CombatSounds.custom(skill, "end");
        if (!(impact || loop || end)) return null;
        // These areas pick a point or victim. Their own runtime knows where and when
        // the actual projectile, trap, pool or duel starts and stops.
        if (MarksmanRework.ownsField(skill)) return null;
        for (var effect : arr(skill, "effects")) {
            switch (str(effect.getAsJsonObject(), "type", "")) {
                case "sticky_tnt_toss", "blast_jump_charge", "dragon_fireball_pool",
                        "dragon_form_shift", "soul_tether_duel" -> { return null; }
            }
        }
        return new SkillFieldAudio(impact, loop, end);
    }

    boolean begin() {
        if (started) return false;
        started = true;
        return impact;
    }
    boolean loopDue(long now) {
        if (!started || !loop || now < nextLoop) return false;
        nextLoop = now + EngineClock.msToTicks(800);
        return true;
    }
    boolean finish() {
        if (!started) return false;
        started = false;
        return end;
    }

    void tick(ServerPlayer owner, JsonObject skill, Vec3 at, long now) {
        if (begin()) CombatSounds.skillAt(owner, skill, "impact", at);
        if (loopDue(now)) CombatSounds.skillAt(owner, skill, "loop", at);
    }
}
