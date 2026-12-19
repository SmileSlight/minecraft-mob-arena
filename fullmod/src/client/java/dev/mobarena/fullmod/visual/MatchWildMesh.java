package dev.mobarena.fullmod.visual;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Per-tile geometry baked only on first sight. All coordinates are relative to the map origin. */
final class MatchWildMesh {
    enum Material {
        TUFF(Blocks.TUFF), STONE(Blocks.ANDESITE), MOSS(Blocks.MOSS_BLOCK), SLATE(Blocks.COBBLED_DEEPSLATE),
        MASONRY(Blocks.CRACKED_STONE_BRICKS), NEEDLE(Blocks.WHITE_WOOL), BARK(Blocks.SPRUCE_LOG);
        final Block block;
        Material(Block block) { this.block = block; }
    }

    record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Material material, int color, Vec3 normal) {}
    private final List<Face> faces = new ArrayList<>(28);
    private final Vec3 origin;
    private final double angle;
    private int state;

    MatchWildMesh(double x, double y, double z, double facing, int seed) {
        origin = new Vec3(x, y, z);
        state = seed;
        angle = facing;
    }

    Face[] bake() { return faces.toArray(Face[]::new); }

    private double next() {
        state = state * 1664525 + 1013904223;
        return (state >>> 8) / 16777216.0;
    }

    private Vec3 at(double r, double y, double w) {
        return origin.add(radial(angle, r, y, w));
    }

    private static Vec3 radial(double a, double r, double y, double w) {
        double x = Math.cos(a), z = Math.sin(a);
        return new Vec3(x*r - z*w, y, z*r + x*w);
    }

    private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Material material, int tint) {
        Vec3 normal = c.subtract(a).cross(d.subtract(b)).normalize();
        if (normal.y < 0) normal = normal.scale(-1);
        faces.add(new Face(a, b, c, d, material, 0xff000000 | tint, normal));
    }

    void crag(boolean moss) {
        // A fractured slant face, short bevels and an uneven cap. No horizontal ground decal.
        stone(at(.07, -.08, -.05), .30 + .11*next(), .38 + .33*next(), moss, angle + next());
        if (next() < .76) stone(at(-.20, -.05, .22), .16, .19 + .16*next(), !moss, angle + 1.3);
    }

    void scree() {
        // The higher wall is immediately behind the ledge. Broken stone gets smaller down slope.
        stone(at(-.235, -.07, -.17), .25, .41 + .17*next(), true, angle + .4);
        stone(at(-.15, -.06, .23), .20, .23 + .12*next(), false, angle + 1.25);
        stone(at(.22, -.05, .05), .13, .16, false, angle + 1.7);
    }

    private void stone(Vec3 p, double r, double height, boolean green, double yaw) {
        Vec3[] foot = new Vec3[5], rim = new Vec3[5], top = new Vec3[5];
        Vec3 centre = p.add(radial(yaw, -.18*r, height, .05*r));
        for (int i = 0; i < 5; i++) {
            double a = yaw + i * Math.PI * .4 + .18*next();
            double w = r * (.86 + .15*next());
            foot[i] = p.add(radial(a, w, 0, 0));
            rim[i] = p.add(radial(a, w*(.76 + .23*next()), height*(.45 + .30*next()), 0));
            top[i] = centre.add(radial(a, .54*w, (.09*Math.cos(a - yaw) - .055*next())*height, 0));
        }
        for (int i = 0; i < 5; i++) {
            int j = (i + 1) % 5;
            face(foot[i], rim[i], rim[j], foot[j], Material.TUFF, i % 2 == 0 ? 0xA9B4B1 : 0xC2C8C0);
            face(rim[i], top[i], top[j], rim[j], green && i == 3 ? Material.MOSS : Material.STONE, 0xC0D1C4);
            face(top[i], centre, centre, top[j], green ? Material.MOSS : Material.STONE, 0xE1F2CB);
        }
    }

    /** Tallest point stays under one block above its seat, even on an isolated wall. */
    void ruin() {
        double height = .62 + .33*next();
        double lean = .09 + .10*next();
        for (int sign : new int[]{-1, 1}) {
            double w0 = sign * .012, w1 = sign * .32;
            double h = sign < 0 ? height : height*.73;
            Vec3 a = at(-.28, -.09, w0), b = at(.22, -.09, w0);
            Vec3 c = at(.22, -.09, w1), d = at(-.28, -.09, w1);
            Vec3 e = at(-.26 + lean, h - .13, w0), f = at(.20 + lean, h, w0);
            Vec3 g = at(.20 + lean, h - .065, w1), j = at(-.26 + lean, h - .21, w1);
            face(a, e, f, b, Material.SLATE, 0xB4C8BA);
            face(b, f, g, c, Material.MASONRY, 0xC0CEC2);
            face(c, g, j, d, Material.TUFF, 0xD5E2DC);
            face(d, j, e, a, Material.MASONRY, 0xADBBB5);
            face(e, f, g, j, sign == 1 ? Material.MOSS : Material.STONE, 0xDAECCA);
            // A chipped narrow raised rim following each broken half of the original coping.
            Vec3 lip = radial(angle, .045, 0, 0);
            Vec3 u = b.lerp(f, .55).add(lip), v = c.lerp(g, .55).add(lip);
            face(b.lerp(f, .48), u, v, c.lerp(g, .48), Material.STONE, 0xD2DFC9);
            face(u, b.lerp(f, .72).add(lip), c.lerp(g, .72).add(lip), v, Material.TUFF, 0xE5E6D4);
            face(b.lerp(f, .72).add(lip), b.lerp(f, .78), c.lerp(g, .78), c.lerp(g, .72).add(lip),
                    Material.STONE, 0xEFF3DA);
        }
    }

    void fern() {
        Vec3 root = at(.035, -.03, 0);
        for (int i = 0; i < 6; i++) {
            double a = angle + i*1.047 + .33*next();
            double len = .26 + .19*next();
            Vec3 middle = root.add(radial(a, len*.53, .24 + .16*next(), 0));
            Vec3 tip = root.add(radial(a, len, .18 + .20*next(), -.04));
            blade(root, middle, tip, a, .079, 0x59813F, 0x95B84E);
        }
    }

    void sprig() {
        // A single forked leader, not another tree on top of the existing leaf block.
        Vec3 root = at(.07, -.075, -.12);
        Vec3 joint = at(.15, .24, 0);
        Vec3 tip = at(.24, .46 + next()*.24, .09);
        blade(root, joint, tip, angle, .08, 0x2F6045, 0x567B4D);
        for (int i = 0; i < 6; i++) {
            double a = angle + i*2.4;
            Vec3 base = root.lerp(tip, .23 + i*.10);
            double w = .30 - i*.027;
            Vec3 mid = base.add(radial(a, w*.47, .034, 0));
            Vec3 end = base.add(radial(a, w, -.04 + .11*next(), .02));
            blade(base, mid, end, a, w*.39, 0x265142, 0x517C4F);
        }
    }

    private void blade(Vec3 base, Vec3 mid, Vec3 tip, double a, double size, int dark, int light) {
        Vec3 left = mid.add(radial(a, 0, -size*.38, -size));
        Vec3 right = mid.add(radial(a, 0, -size*.38, size));
        face(base, left, tip, mid, Material.NEEDLE, dark);
        face(base, mid, tip, right, Material.NEEDLE, light);
    }

    void reeds() {
        for (int i = 0; i < 7; i++) {
            double a = angle + i*2.4;
            Vec3 base = origin.add(radial(a, .15*next(), -.04, 0));
            Vec3 bend = base.add(radial(a, .08, .34, 0));
            Vec3 tip = base.add(radial(a, .16 + .13*next(), .37 + .33*next(), 0));
            blade(base, bend, tip, a, .046, 0x789044, 0xB6C76D);
            if (i % 3 == 0) {
                Vec3 seed = tip.add(radial(a, .04, .155, 0));
                Vec3 w = radial(a, 0, 0, .024);
                face(tip.subtract(w), seed.subtract(w), seed.add(w), tip.add(w), Material.BARK, 0xFFE7CD);
            }
        }
    }
}
