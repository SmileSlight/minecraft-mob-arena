package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.vfx.presets.RosterGuards;
import dev.mobarena.fullmod.client.ClientHitFeedback;
import dev.mobarena.fullmod.client.ShieldFit;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One translucent surface per recipient. Shield capacity and individual leases stay on the server. */
final class ShieldSurface {
    static final int MIN_QUADS = 12 * 3;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private long start = Long.MAX_VALUE, end;
    private long mantleStart = Long.MAX_VALUE, mantleEnd;
    private int primary, secondary;
    private String source = "";
    private long sourceStart = Long.MIN_VALUE;
    private boolean honey;

    // A style packet normally accompanies a typed lease. Repeated packets never add opacity.
    void add(String kind, long since, long until) {
        int index = kind.indexOf(':') + 1;
        int split = kind.indexOf(':', index);
        String type = split < 0 ? kind.substring(index) : kind.substring(index, split);
        int priority = switch (type) {
            case "universal" -> 1;
            case "physical" -> 2;
            case "magic" -> 3;
            case "black" -> 4;
            case "projectile" -> 5;
            case "spell" -> 6;
            default -> 0;
        };
        if (priority == 0) return;
        if (RosterGuards.ward(kind)) {
            mantleStart = Math.min(mantleStart, since);
            mantleEnd = Math.max(mantleEnd, until);
        }
        if (priority > primary) {
            secondary = primary;
            primary = priority;
        } else if (priority < primary) secondary = Math.max(priority, secondary);
        if (split >= 0 && priority == 1 && since >= sourceStart) {
            source = kind.substring(split + 1);
            sourceStart = since;
        }
        honey |= kind.equals(BeeStingVisuals.WARD);
        start = Math.min(start, since);
        end = Math.max(end, until);
    }

    private int palette(int priority) {
        return switch (priority) {
            case 6 -> ClientHitFeedback.shieldColor("spell");
            case 5 -> ClientHitFeedback.shieldColor("projectile");
            case 4 -> ClientHitFeedback.shieldColor("black");
            case 3 -> ClientHitFeedback.shieldColor("magic");
            case 2 -> ClientHitFeedback.shieldColor("physical");
            default -> switch (source) {
                case "bee", "bee_sting" -> 0xffde78;
                case "blaze", "magma_cube" -> 0xff9650;
                case "piglin" -> 0xffc876;
                case "creeper", "zombie", "slime" -> 0x97ed8c;
                case "panda", "warden" -> 0x69f1cf;
                case "drowned", "elder_guardian" -> 0x5bddfc;
                case "ender_dragon", "enderman", "wither" -> 0xb894ff;
                case "silverfish", "iron_golem" -> 0xb1d5e8;
                default -> 0xbbeafa;
            };
        } & 0xffffff;
    }

    void prepare(GpuSkillFx.Geometry g, LivingEntity actor, float partial, long now, int allowance) {
        boolean mantle = mantleEnd > now;
        if (primary == 0 || !mantle && allowance < MIN_QUADS) return;
        ShieldFit.Prepared fit = ShieldFit.prepare(actor, partial);
        if (mantle) RosterGuards.mantle(actor.getId(), fit.resolve(), actor.getPosition(partial).y,
                (now - mantleStart) * 1e-9, (mantleEnd - now) * 1e-9);
        long arrival = honey ? BeeStingVisuals.wardStart(actor.getId(), start) : start;
        Appearance appearance = appearance(now, arrival, allowance);
        if (appearance == null) return;
        g.shields.add(new Pending(fit, appearance));
        g.shieldBudget += appearance.budget;
    }

    record Pending(ShieldFit.Prepared pose, Appearance appearance) {}
    record Appearance(int color, int accent, boolean honey, double opacity, int budget) {}

    Appearance appearance(long now, long arrival, int allowance) {
        if (allowance < MIN_QUADS || primary == 0) return null;
        // A typed shield and its caster style are separate messages. Treat arrivals in
        // one game tick as a single grant, but never blank out an older active shield.
        boolean freshWard = honey && primary == 1 && source.equals("bee_sting") && sourceStart - start <= 50_000_000L;
        long onset = freshWard ? Math.max(start, arrival) : start;
        boolean mantle = mantleEnd > now && primary <= 2;
        double fade = mantle ? RosterGuards.opacity((now - onset) * 1e-9, (end - now) * 1e-9)
                : Math.min(1, Math.min((now - onset) / 95e6, (end - now) / 175e6));
        if (fade <= 0) return null;
        int color = mantle ? dev.mobarena.fullmod.vfx.presets.RosterVfx.body("wither") : palette(primary);
        int accent = secondary == 0 || mantle ? color : palette(secondary);
        return new Appearance(color, accent, honey && now >= arrival, fade, Math.min(200, allowance));
    }

    static void draw(GpuSkillFx.Geometry g, ShieldFit.Envelope fit, Appearance shield) {
        int allowance = Math.min(shield.budget, g.limit - g.quads.size());
        if (allowance < MIN_QUADS) return;
        Vec3 eye = local(fit, g.eye.subtract(fit.center()));
        double distance = eye.length();
        if (!(distance > 1.08)) return; // camera inside (including first person)
        int alpha = (int)(255 * shield.opacity * Math.min(1, (distance - 1.08) * 2.5)) << 24;
        int color = alpha | shield.color;
        int accent = alpha | shield.accent;

        // In unit-sphere space the visible cap ends at z=1/d. Construct just that cap, so
        // back faces never double the tint. Use a single continuous UV disk, including the halo.
        Vec3 front = eye.scale(1 / distance);
        Vec3 right = (Math.abs(front.y) > .999 ? new Vec3(0,0,1) : UP).cross(front).normalize();
        Vec3 up = front.cross(right);
        int rings = allowance >= 160 && distance < 20 ? 5 : allowance >= 80 ? 4 : 3;
        int slices = Math.min(allowance / rings, distance < 12 ? 40 : distance < 28 ? 28 : 18);
        // Inscribed facets need a little extra clearance, especially at the coarsest LOD.
        double scale = 1.0 / (Math.cos(Math.PI / slices) * Math.cos(Math.acos(1 / distance) / (2 * rings)));
        double tangentZ = Math.min(.999, scale / distance);
        double angle = Math.acos(tangentZ);
        double rimRadius = Math.sin(angle);
        Vec3 pole = world(fit, front).scale(scale);
        Vec3 x = world(fit, right).scale(scale), y = world(fit, up).scale(scale);
        float tag = shield.honey ? 166 : 162;
        var tip = g.vertex(fit.center().add(pole), 0, tag, color);
        var prev = new GpuSkillFx.Vertex[slices];
        java.util.Arrays.fill(prev, tip);
        double[] cos = new double[slices], sin = new double[slices];
        for (int i = 0; i < slices; i++) {
            double a = i * 2 * Math.PI / slices;
            cos[i] = Math.cos(a);
            sin[i] = Math.sin(a);
        }
        for (int ring = 1; ring <= rings; ring++) {
            // Extend the last strip beyond the tangent instead of bending around the back.
            double theta = angle * ring / rings;
            double h = Math.cos(theta);
            double r = Math.sin(theta) * (ring == rings ? 1.095 : 1);
            double uv = r / rimRadius * (distance - scale * tangentZ) / (distance - scale * h);
            Vec3 center = fit.center().add(pole.scale(h));
            var next = new GpuSkillFx.Vertex[slices];
            for (int i = 0; i < slices; i++) {
                Vec3 pos = center.add(x.scale(r * cos[i])).add(y.scale(r * sin[i]));
                int band = sin[i] < -.1 ? accent : color;
                next[i] = g.vertex(pos, (float)(uv * cos[i]), tag + (float)(uv * sin[i]), band);
            }
            for (int i = 0; i < slices; i++) {
                int j = (i + 1) % slices;
                g.quads.add(new GpuSkillFx.Quad(prev[i], next[i], next[j], prev[j]));
            }
            prev = next;
        }
    }

    /** Forward parry, independent of any full-body absorption. UV 170 carries the bone inlay. */
    static void guard(GpuSkillFx.Geometry g, Vec3 center, Vec3 forward, Vec3 side, double opacity) {
        int cols = 8, rows = 6;
        if (g.limit - g.quads.size() < cols * rows) return;
        int color = HeroVfxPrimitives.tint(0x70eed2, opacity);
        Vec3 vertical = UP.scale(.94).subtract(forward.scale(.34));
        var row = new GpuSkillFx.Vertex[cols + 1];
        for (int j = 0; j <= rows; j++) {
            double v = 2.0*j/rows - 1;
            GpuSkillFx.Vertex previous = null;
            for (int i = 0; i <= cols; i++) {
                double u = 2.0*i/cols - 1;
                // Narrow towards the lower point, with the rim swept back from the raised boss.
                Vec3 p = center.add(vertical.scale(.89*v)).add(side.scale(u*(.7 + .15*v)))
                        .add(forward.scale(.15 - .19*u*u - .09*v*v));
                var vertex = g.vertex(p, (float)u*1.09f, 170 + (float)v*1.09f, color);
                if (i > 0 && j > 0) g.quads.add(new GpuSkillFx.Quad(previous, row[i], vertex, row[i-1]));
                previous = row[i];
                row[i] = vertex;
            }
        }
    }

    static Vec3 local(ShieldFit.Envelope fit, Vec3 vector) {
        return new Vec3(vector.dot(fit.x()) / fit.x().lengthSqr(), vector.dot(fit.y()) / fit.y().lengthSqr(),
                vector.dot(fit.z()) / fit.z().lengthSqr());
    }

    static Vec3 world(ShieldFit.Envelope fit, Vec3 vector) {
        return fit.x().scale(vector.x).add(fit.y().scale(vector.y)).add(fit.z().scale(vector.z));
    }
}
