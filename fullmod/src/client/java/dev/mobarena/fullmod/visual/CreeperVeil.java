package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.CombatVisibility;
import dev.mobarena.fullmod.client.FriendlyConcealment;
import dev.mobarena.fullmod.client.HeroAppearance;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.tint;

/** Ambush tell for the caster and allies. A hidden enemy's position is never drawn. */
public final class CreeperVeil {
    public static final int TINT = 0xa391b6a3;
    private static final long LIFETIME = 680_000_000L;
    private static final Map<Integer, Pulse> PULSES = new HashMap<>();

    private CreeperVeil() {}

    public static boolean active(int actor) {
        return actor >= 0 && ClientStatusCounts.count(actor, "creeper_lurk_v20") > 0;
    }

    static void clear() { PULSES.clear(); }
    static void end(int actor) { PULSES.remove(actor); }

    record Pulse(boolean hidden, long start, Vec3 center) {
        static Pulse update(Pulse last, boolean hidden, long now, Vec3 at) {
            if (last == null) return hidden ? new Pulse(true, now, at) : null;
            if (hidden != last.hidden) return new Pulse(hidden, now, at);
            return !hidden && now - last.start >= LIFETIME ? null : last;
        }
    }

    static void draw(GpuSkillFx.Geometry g, Minecraft client, long now, float partial) {
        var roster = HeroAppearance.all();
        PULSES.keySet().removeIf(id -> !"creeper".equals(roster.get(id)));
        for (var hero : roster.entrySet()) {
            if (!"creeper".equals(hero.getValue())) continue;
            int id = hero.getKey();
            if (!(client.level.getEntity(id) instanceof LivingEntity actor) || !FriendlyConcealment.friendly(actor)
                    || !CombatVisibility.entity(client, actor)) {
                end(id);
                continue;
            }
            Pulse last = PULSES.get(id);
            boolean hidden = active(id);
            if (!hidden && last == null) continue;
            Pulse pulse = Pulse.update(last, hidden, now, actor.getPosition(partial));
            if (pulse == null) { end(id); continue; }
            if (last != pulse) PULSES.put(id, pulse);
            double t = (now - pulse.start) / (double)LIFETIME;
            if (t < 0 || t >= 1 || pulse.center.distanceToSqr(g.eye) > 48 * 48) continue;
            mist(g, pulse.center, t, hidden);
        }
    }

    // Each cloud is a separate soft-edged smoke material, staggered around the feet.
    static void mist(GpuSkillFx.Geometry g, Vec3 at, double t, boolean entering) {
        Vec3 view = g.eye.subtract(at).normalize();
        Vec3 right = new Vec3(view.z, 0, -view.x).normalize();
        if (right.lengthSqr() < .5) right = new Vec3(1, 0, 0);
        Vec3 up = view.cross(right).normalize();
        for (int i = 0; i < 16 && g.quads.size() < g.limit; i++) {
            double u = (t - i % 4 * .028) / .91;
            if (u <= 0 || u >= 1) continue;
            double a = 2 * Math.PI * i / 16 + .083 * Math.sin(i * 9.7) + (entering ? .28 : -.19) * u;
            double radius = (entering ? .92 - .53 * u : .34 + .85 * u) + .064 * Math.sin(i * 5.2);
            double size = (.21 + .18 * u) * (.95 + .19 * Math.cos(i * 3.4));
            double opacity = Math.sin(Math.PI * u) * (.53 - .19 * u);
            Vec3 p = at.add(Math.cos(a) * radius, .18 + u * (.26 + .15 * Math.cos(i * 4.6)), Math.sin(a) * radius);
            Vec3 x = right.scale(size * 1.25), y = up.scale(size);
            int tint = tint((i & 1) == 0 ? 0x345d54 : 0x8bc59a, opacity);
            g.surface(p.subtract(x).subtract(y), p.add(x).subtract(y), p.add(x).add(y), p.subtract(x).add(y), tint, 3);
        }
    }
}
