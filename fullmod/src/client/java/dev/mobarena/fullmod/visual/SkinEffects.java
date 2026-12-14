package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.HeroSkins;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;

/**
 * Client extraction only. The GPU frame, atlas sprites and saved ribbons consume the resulting
 * colors, never a reference to a caster. A hidden source cannot be identified by its palette.
 */
final class SkinEffects {
    private static final int[] keys = new int[64], colors = new int[64];
    private static int owner = -1;
    private static boolean legendary;

    private SkinEffects() {}

    /** Pass only actors that have already passed this draw's visibility rules. */
    static void source(Entity visible) {
        int id = visible == null ? -1 : visible.getId();
        if (id == owner) return;
        owner = id >= 0 && HeroSkins.enhanced(id) ? id : -1;
        legendary = owner >= 0 && HeroSkins.legendary(owner);
        if (owner >= 0) Arrays.fill(keys, -1);
    }

    /** Detached cues have only an actor id. A visible location does not grant sight of its owner. */
    static void detached(int id) {
        source(id >= 0 && HeroSkins.enhanced(id) ? GpuSkillFx.visibleActor(id) : null);
    }

    static void clear() {
        owner = -1;
        legendary = false;
    }

    static boolean active() { return owner >= 0; }

    static int vertex(int color, float v) {
        if (owner < 0) return color;
        // skill_surface.fsh encodes material in V. Solid bone/metal, honeycomb progress
        // (packed in the red channel), gameplay warnings, shadows and floor ink stay intact.
        if (v >= 7.5f && v < 9.5f || v >= 31.5f && v < 41.5f
                || v >= 59.5f && v < 119.5f) return color;
        return tint(color);
    }

    static int tint(int color) {
        if (owner < 0) return color;
        // Alpha varies at each vertex along a gradient. Cache the RGB conversion independently.
        int rgb = color & 0xFFFFFF;
        int i = (rgb ^ rgb >>> 8 ^ rgb >>> 16) & (keys.length - 1);
        if (keys[i] != rgb) {
            keys[i] = rgb;
            colors[i] = HeroSkins.effect(owner, rgb) & 0xFFFFFF;
        }
        return (color & 0xFF000000) | colors[i];
    }

    /** Follow the actual in-flight head. The two short filaments never predict the hit point. */
    static void wake(GpuSkillFx.Geometry g, Vec3 at, Vec3 direction, double age, int rgb, double alpha) {
        if (owner < 0 || age <= 0 || alpha <= .02 || direction.lengthSqr() < .00001
                || at.distanceToSqr(g.eye) > 40 * 40 || g.quads.size() + 3 > g.limit) return;
        Vec3 forward = direction.normalize();
        Vec3 tail = at.subtract(forward.scale(Math.min(.62, age * .55)));
        if (!CombatVisibility.region(Minecraft.getInstance(), at)
                || !CombatVisibility.region(Minecraft.getInstance(), tail)) return;
        g.line(tail, at, .032, HeroVfxPrimitives.tint(rgb, alpha * .72));
        if (!legendary) return;
        Vec3 side = forward.cross(Math.abs(forward.y) > .95 ? new Vec3(1, 0, 0) : HeroVfxPrimitives.UP).normalize();
        Vec3 twist = side.scale(.058 * Math.cos(age * .68))
                .add(forward.cross(side).scale(.058 * Math.sin(age * .68)));
        int edge = HeroVfxPrimitives.tint(0xFFF9E8, alpha * .85);
        g.line(tail.add(twist), at, .011, edge);
        g.line(tail.subtract(twist), at, .011, edge);
    }

    /** A small, short-lived glint at confirmed contact only. Follows the existing hit clock. */
    static void contact(GpuSkillFx.Geometry g, Vec3 at, Vec3 forward, Vec3 side, double progress, int rgb) {
        if (owner < 0 || progress >= .56 || at.distanceToSqr(g.eye) > 40 * 40
                || g.quads.size() + 3 > g.limit || !CombatVisibility.region(Minecraft.getInstance(), at)) return;
        double t = progress / .56, size = .035 + .18 * Math.sin(t * Math.PI);
        int main = HeroVfxPrimitives.tint(rgb, .75 * (1 - t));
        Vec3 slash = side.add(0, 1, 0).scale(size);
        g.line(at.subtract(slash), at.add(slash), .018, main);
        if (!legendary) return;
        int glint = HeroVfxPrimitives.tint(0xFFF9E8, .84 * (1 - t));
        Vec3 cross = side.add(0, -1, 0).scale(size * .68);
        g.line(at.subtract(cross), at.add(cross), .013, glint);
        g.line(at, at.add(forward.scale(size * 1.42)).add(0, size * .45, 0), .012, main);
    }
}
