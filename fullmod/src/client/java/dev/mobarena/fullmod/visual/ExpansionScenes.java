package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.client.ClientRegions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Present only confirmed regions and contacts. Visual tails never extend a combat lease. */
final class ExpansionScenes {
    private ExpansionScenes() {}

    static boolean handles(String hero) {
        return hero != null && (ExpansionVisualsA.handles(hero) || ExpansionVisualsB.handles(hero));
    }

    // A fixed line for these charges is a maximum route. Only the actual hoof position
    // is a contact point, including a charge stopped at a wall.
    static boolean gallop(String hero, String skill) {
        return "camel_husk".equals(hero) && "q".equals(skill) || "zombie_horse".equals(hero) && "w".equals(skill);
    }

    /** Projectile samples use the same region clock as fields, but travel along the live path. */
    static int phase(int phase, String stage) {
        return phase == Wire.CUE_FIELD_START && stage.equals("projectile") ? Wire.CUE_PROJECTILE : phase;
    }

    static double releasedAge(double sampledAge, double delay, boolean expired) {
        // A single-tick release may fall between frames. An interrupted warning must disappear quietly.
        if (sampledAge < delay) return expired ? delay : -1;
        return sampledAge;
    }

    static void draw(GpuSkillFx.Geometry out, String hero, String skill, JsonObject area,
                     int phase, boolean warning, Vec3 at, Vec3 heading, Entity actor,
                     double age, double progress, float alpha, ClientRegions.Sample region,
                     int flags, int target, int serial, float partial) {
        if (ExpansionVisualsA.handles(hero)) {
            ExpansionVisualsA.draw(out, hero, skill, area, phase, warning, at, heading, actor, age,
                    progress, alpha, region, flags, target, serial, partial);
        } else {
            ExpansionVisualsB.draw(out, hero, skill, area, phase, warning, at, heading, actor, age,
                    progress, alpha, region, flags, target, serial, partial);
        }
    }
}
