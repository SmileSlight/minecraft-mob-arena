package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import dev.mobarena.fullmod.client.ClientRoster;
import dev.mobarena.fullmod.client.ClientStatusCounts;
import dev.mobarena.fullmod.client.HeroAppearance;
import dev.mobarena.fullmod.engine.EngineClock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

import static dev.mobarena.fullmod.visual.HeroVfxPrimitives.*;

/** The mantle is local. The bite and each confirmed empowered contact have independent world points. */
public final class SilverfishVisuals {
    private static final int SHELL = 0x233946, RIDGE = 0x597B82, EDGE = 0x98F7E5, AMBER = 0xFFB653;
    private SilverfishVisuals() {}

    public static float localCloakWeight(int actor, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.getId() != actor || mc.level == null
                || !mc.player.isAlive() || mc.player.isSpectator()
                || !"silverfish".equals(HeroAppearance.all().get(actor))) return 0;
        double ticks = ClientStatusCounts.remainingTicks(actor, "camouflage") - partial;
        if (ticks <= 0) return 0;
        var hide = ClientRoster.skill("silverfish", "hide");
        if (!hide.has("effects")) return 0;
        for (var element : hide.getAsJsonArray("effects")) {
            var effect = element.getAsJsonObject();
            if ("camouflage".equals(ClientRoster.string(effect, "key", "")))
                return cloakWeight(EngineClock.engineTicksToLegacy(ticks, mc.level), ClientRoster.number(effect, "duration", 0));
        }
        return 0;
    }

    static float cloakWeight(double remaining, double duration) {
        return (float) (ease((duration - remaining) / 3.0) * ease(remaining / 4.0));
    }

    static void drawLocal(GpuSkillFx.Geometry g, float partial) {
        var mc = Minecraft.getInstance();
        var self = mc.player;
        if (self == null || g.quads.size() >= g.limit) return;
        float weight = localCloakWeight(self.getId(), partial);
        if (weight <= .01F) return;
        var at = self.getPosition(partial);
        if (at.add(0, 1, 0).distanceToSqr(g.eye) < 2.25 || at.distanceToSqr(g.eye) > 48 * 48) return;
        var front = Vec3.directionFromRotation(0, self.yBodyRot);
        SkinEffects.source(self);
        mantle(g, at, front, EngineClock.engineTicksToLegacy(MatchClient.gameTime(mc.level.getGameTime()) + partial, mc.level), weight);
        SkinEffects.clear();
    }

    /** No world particles or stored trails. Ending concealment removes all traces in this frame. */
    static void mantle(GpuSkillFx.Geometry g, Vec3 at, Vec3 front, double age, double weight) {
        if (weight <= .01) return;
        Vec3 side = rightOf(front);
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 outward = side.scale(sign);
            for (int i = 0; i < 4 && g.quads.size() < g.limit; i++) {
                double wave = .5 + .5 * Math.sin(age * .38 - i * 1.45);
                Vec3 tip = at.add(front.scale(.91 - i * .47))
                        .add(outward.scale(.71 - .035 * i + .07 * wave)).add(0, .36 + .13 * wave, 0);
                Vec3 ridge = tip.subtract(front.scale(.23)).add(outward.scale(.19)).add(0, .09, 0);
                Vec3 base = tip.subtract(front.scale(.51)).add(0, -.14, 0);
                Vec3 edge = tip.subtract(front.scale(.35)).add(outward.scale(.34)).add(0, -.22, 0);
                double alpha = weight * (.55 + .33 * wave);
                g.surfaceGradient(tip, ridge, edge, base, tint(RIDGE, alpha), tint(SHELL, alpha),
                        tint(SHELL, .08 * weight), tint(RIDGE, .12 * weight), 0);
                g.line(tip, ridge, .025, tint(EDGE, alpha));
                g.line(ridge, base, .018, tint(EDGE, alpha * .64));
                if (wave > .55) crystal(g, ridge, .048, .062, AMBER, alpha * (wave - .55) * 2, 2);
            }
        }
    }

    /** Seams bloom at the actual cast radius only when camouflage was spent, even on a miss. */
    static void ambush(GpuSkillFx.Geometry g, Vec3 floor, Vec3 front, Vec3 side, double radius, double age, double a) {
        double open = easeOut(age / 3.4), fade = 1 - ease((age - 4) / 6);
        if (fade * a < .01 || radius <= 0) return;
        for (int i = 0; i < 8 && g.quads.size() < g.limit; i++) {
            Vec3 axis = sweep(front, side, Math.PI * (.125 + i * .25));
            Vec3 across = rightOf(axis);
            double reach = radius * (.46 + .52 * open);
            Vec3 tip = floor.add(axis.scale(reach)).add(0, .055, 0);
            Vec3 inner = floor.add(axis.scale(reach * .59)).add(0, .04, 0);
            Vec3 bend = inner.lerp(tip, .49).add(across.scale(.12)).add(0, .2 * fade, 0);
            double alpha = fade * a;
            g.surface(inner, bend, tip, bend.subtract(across.scale(.25)), tint(SHELL, alpha * .9), 0);
            g.line(inner, bend, .043, tint(AMBER, alpha));
            g.line(bend, tip, .036, tint(EDGE, alpha));
        }
    }

    /** A compact second pair of jaws at the struck body. Never project a trail back to the caster. */
    static void rupture(GpuSkillFx.Geometry g, Vec3 hit, Vec3 front, Vec3 side, double age, double alpha) {
        double close = easeOut(age / 3.2), split = easeOut((age - 3.2) / 6.8);
        double a = alpha * (1 - split);
        if (a <= .01) return;
        for (int sign = -1; sign <= 1; sign += 2) {
            Vec3 outward = side.scale(sign);
            Vec3 base = hit.add(outward.scale(.66 - .22 * close + .22 * split)).subtract(front.scale(.4));
            Vec3 edge = hit.add(outward.scale(.97 - .48 * close + .26 * split)).add(0, .34, 0);
            Vec3 fang = hit.add(outward.scale(.57 * (1 - close) + .22 * split))
                    .add(front.scale(.31)).add(0, .13, 0);
            Vec3 bevel = edge.subtract(outward.scale(.24)).add(0, -.13, 0);
            g.surface(base, edge, fang, bevel, tint(RIDGE, a), 0);
            g.surface(base, bevel, fang, edge.add(0, -.29, 0), tint(SHELL, a), 0);
            g.line(base, edge, .048, tint(AMBER, a));
            g.line(edge, fang, .068, tint(EDGE, a));
            for (int i = 0; i < 3 && g.quads.size() < g.limit; i++) {
                Vec3 shard = hit.add(outward.scale((.27 + .18 * i) * (1 - close + split)))
                        .add(front.scale(.32 * (i - 1))).add(0, .08 + .26 * i + .44 * split, 0);
                crystal(g, shard, .072, .14, i == 1 ? AMBER : EDGE, a * .95, 2);
            }
        }
    }
}
