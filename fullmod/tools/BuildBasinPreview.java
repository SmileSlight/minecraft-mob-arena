import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.world.phys.Vec3;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Offline artwork for MatchPreview. Run from fullmod after compiling main:
 * java @build/loom-cache/argFiles/runServer tools/BuildBasinPreview.java
 * An optional output file receives a contact sheet at lobby scale.
 * World space is north-up, centred on the middle block of MatchMap.
 */
public final class BuildBasinPreview {
    static final File DIR = new File("src/main/resources/assets/mobarena/textures/gui/basin");
    static final MatchMap MAP = new MatchMap(0, 0, 0);
    static final int HALF = MatchMap.HALF;
    static final int TERRAIN = 1024, TILE = 512;
    static final int[] TEAM = {0x30c9ff, 0xff584e};
    static final int[] BRIGHT = {0xcbffff, 0xffe2b2};
    static final int NIGHT = 0x03111c, GOLD = 0xf6cc79;
    final Random random = new Random(47285);
    final Graphics2D g;

    public static void main(String[] args) throws Exception {
        DIR.mkdirs();
        BufferedImage base = image(TERRAIN, TERRAIN + TERRAIN / 2), atlas = image(TILE * 3, TILE * 5 / 2);
        new BuildBasinPreview(base.getSubimage(0, 0, TERRAIN, TERRAIN)).basin();
        // The GUI does not supply mipmaps. Keep a downsampled strip in each atlas.
        for (int w = TERRAIN / 2; w >= 128; w /= 2) {
            int u = w == TERRAIN / 2 ? 0 : TERRAIN - 4 * w;
            int v = w == TERRAIN / 2 ? 0 : TERRAIN;
            shrink(base, u, v, TERRAIN - 2 * w, TERRAIN, w);
        }
        for (int i = 0; i < 6; i++) {
            new BuildBasinPreview(atlas.getSubimage(i % 3 * TILE, i / 3 * TILE, TILE, TILE)).route(i);
            shrink(atlas, i % 3 * TILE, i / 3 * TILE, i * TILE / 2, TILE * 2, TILE / 2);
        }
        ImageIO.write(base, "png", new File(DIR, "valley.png"));
        ImageIO.write(atlas, "png", new File(DIR, "routes.png"));
        if (args.length > 0) {
            var sheet = image(672, 288);
            var pen = sheet.createGraphics();
            pen.setColor(rgb(NIGHT));
            pen.fillRect(0, 0, 672, 288);
            pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            pen.drawImage(base.getSubimage(512, TERRAIN, 256, 256), 8, 29, 230, 230, null);
            for (int i = 0; i < 6; i++) {
                int x = 251 + 140 * (i % 3), y = 10 + 140 * (i / 3);
                pen.drawImage(base.getSubimage(768, TERRAIN, 128, 128), x, y, 128, 128, null);
                pen.drawImage(atlas.getSubimage(i * TILE / 2, TILE * 2, TILE / 2, TILE / 2), x, y, 128, 128, null);
            }
            pen.dispose();
            ImageIO.write(sheet, "png", new File(args[0]));
        }
    }

    static BufferedImage image(int w, int h) {
        return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
    }

    static void shrink(BufferedImage sheet, int u, int v, int targetX, int targetY, int size) {
        Graphics2D pen = sheet.createGraphics();
        pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        pen.drawImage(sheet.getSubimage(u, v, size * 2, size * 2), targetX, targetY, size, size, null);
        pen.dispose();
    }

    BuildBasinPreview(BufferedImage layer) {
        g = layer.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        double scale = layer.getWidth() / (2.0 * HALF);
        g.scale(scale, scale);
        g.translate(HALF, HALF);
    }

    static Color rgb(int hex) { return new Color(hex); }
    static Color alpha(int hex, int a) { return new Color(hex & 0xffffff | a << 24, true); }
    static double x(Vec3 v) { return v.x - .5; }
    static double z(Vec3 v) { return v.z - .5; }
    double jitter(double s) { return (random.nextDouble() * 2 - 1) * s; }

    static Path2D path(double... coords) {
        Path2D p = new Path2D.Double();
        p.moveTo(coords[0], coords[1]);
        for (int i = 2; i < coords.length; i += 2) p.lineTo(coords[i], coords[i + 1]);
        return p;
    }

    static Shape disc(double x, double z, double r) {
        return new Ellipse2D.Double(x - r, z - r, r * 2, r * 2);
    }

    static Shape gem(double x, double z, double r) {
        Path2D p = path(x, z - r, x + r, z, x, z + r, x - r, z);
        p.closePath();
        return p;
    }

    void fill(Shape shape, Paint paint) {
        g.setPaint(paint);
        g.fill(shape);
    }

    void line(Shape shape, double w, Paint paint) {
        g.setPaint(paint);
        g.setStroke(new BasicStroke((float)w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
    }

    void halo(double x, double y, double r, int color, int strength) {
        var paint = new RadialGradientPaint((float)x, (float)y, (float)r, new float[]{0,.45f,1},
                new Color[]{alpha(color, strength), alpha(color, strength / 2), alpha(color, 0)});
        fill(disc(x, y, r), paint);
    }

    void basin() {
        fill(new Rectangle2D.Double(-HALF, -HALF, 2 * HALF, 2 * HALF),
                new GradientPaint(-90, -92, rgb(0x143339), 70, 95, rgb(0x0b2730)));
        halo(0, 0, 123, 0x348472, 182);
        for (int i = 0; i < 540; i++) {
            halo(jitter(HALF), jitter(HALF), 9 + jitter(6), i % 2 == 0 ? 0x1f8162 : 0x001423, 110);
        }
        // Forest crowns bound the walkable spaces. The ridgelines are taken from the actual wall grid.
        for (int i = 0; i < 1880; i++) {
            double x = jitter(HALF), y = jitter(HALF);
            if (MAP.distanceToRiver(x, y) < 9 || Math.abs(x - y) > 136 || MAP.distanceToLane(x, y) < 7) continue;
            crown(x, y, 2.1 + jitter(1.25), false);
        }
        river();
        for (int y = -HALF; y < HALF; y += 2) for (int x = -HALF; x < HALF; x += 2) {
            if (MAP.wall(x + .5, y + .5)) rock(x + jitter(.5), y + jitter(.4), 2.4 + jitter(.7));
        }
        for (var bush : MAP.brushes()) {
            for (int i = 0; i < bush.radiusX() * bush.radiusZ() * .95; i++) {
                double a = jitter(Math.PI), r = Math.sqrt(random.nextDouble());
                crown(x(bush.center()) + Math.cos(a) * bush.radiusX() * r,
                        z(bush.center()) + Math.sin(a) * bush.radiusZ() * r, 1.9 + jitter(.75), true);
            }
        }
        for (int side = 0; side < 2; side++) {
            var base = MAP.nexus(side);
            double x = x(base), y = z(base);
            halo(x, y, 45, TEAM[side], 115);
            fill(disc(x, y, 25), alpha(0x081e2a, 178));
            line(disc(x, y, 25), 1.2, alpha(TEAM[side], 132));
            line(disc(x, y, 22.8), .45, alpha(GOLD, 160));
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                line(path(x, y, x + Math.cos(a) * 25, y + Math.sin(a) * 25), .55, alpha(0x799e9c, 135));
            }
        }
        for (int lane = 0; lane < 3; lane++) road(lane);
        for (var camp : MAP.camps()) objective(camp);
        frame();
        buildings();
        g.dispose();
    }

    void rock(double x, double y, double r) {
        fill(disc(x, y + 1, r + .4), alpha(0x021221, 195));
        fill(path(x - r, y, x - .3 * r, y - r, x + .6 * r, y - .8 * r, x + r, y + .5 * r,
                x + .1 * r, y + r, x - .7 * r, y + .6 * r), rgb(0x18313d));
        fill(path(x - r, y, x - .3 * r, y - r, x + .6 * r, y - .8 * r, x + .2 * r, y + .08 * r),
                rgb(random.nextBoolean() ? 0x467574 : 0x355762));
        line(path(x - r, y, x - .3 * r, y - r, x + .6 * r, y - .8 * r), .3, alpha(0x96dbc0, 150));
    }

    void crown(double x, double y, double r, boolean brush) {
        fill(disc(x + .5, y + .65, r), alpha(NIGHT, 160));
        fill(disc(x, y, r), rgb(brush ? 0x175643 : 0x103b37));
        fill(path(x - r, y + .3 * r, x - .55 * r, y - .82 * r, x, y - r, x + r, y,
                x, y + .6 * r), rgb(brush ? 0x3d935d : random.nextBoolean() ? 0x245946 : 0x1c5044));
        fill(path(x - r, y + .3 * r, x - .55 * r, y - .82 * r, x, y - r, x - .2 * r, y),
                rgb(brush ? 0x8dc870 : 0x407258));
    }

    void river() {
        var points = MAP.riverPath();
        Path2D stream = path(x(points.getFirst()), z(points.getFirst()));
        for (int i = 1; i < points.size(); i++) stream.lineTo(x(points.get(i)), z(points.get(i)));
        line(stream, 18, alpha(NIGHT, 175));
        line(stream, 16.4, rgb(0x3f826f));
        line(stream, 14.8, rgb(0x52b0a6));
        line(stream, 13.4, rgb(0x236b7a));
        line(stream, 10, rgb(0x155572));
        line(stream, 6, rgb(0x114761));
        for (int i = 0; i < 480; i++) {
            int j = random.nextInt(points.size() - 1);
            Vec3 point = points.get(j).lerp(points.get(j + 1), random.nextDouble());
            double x = x(point) + jitter(3.5), y = z(point) + jitter(3.5);
            double s = 1.4 + jitter(1);
            line(path(x, y, x + s, y + s * .8), .2 + random.nextDouble() * .35, alpha(0x8bf6e4, 90));
        }
    }

    static Path2D lanePath(int lane) {
        var points = MAP.lane(lane);
        Path2D p = path(x(points.getFirst()), z(points.getFirst()));
        for (int i = 1; i < points.size(); i++) p.lineTo(x(points.get(i)), z(points.get(i)));
        return p;
    }

    void road(int lane) {
        var road = lanePath(lane);
        line(road, 13.3, alpha(NIGHT, 190));
        line(road, 10.8, rgb(0x857c57));
        line(road, 9, rgb(0x4e584e));
        line(road, 7.5, rgb(0x867e5d));
        line(road, 6, rgb(0x9e926e));
        var points = MAP.lane(lane);
        for (int i = 1; i < points.size(); i++) {
            var a = points.get(i - 1); var b = points.get(i);
            double dx = b.x - a.x, dz = b.z - a.z, d = Math.hypot(dx, dz);
            for (double t = 1; t < d; t += 2.4) {
                double x = x(a) + t * dx / d, y = z(a) + t * dz / d;
                double h = 3.3 / d;
                line(path(x - dz * h, y + dx * h, x + dz * h, y - dx * h), .4, alpha(NIGHT, 68));
                if (MAP.distanceToRiver(x + .5, y + .5) < 9.5) {
                    line(path(x - dz * 5 / d, y + dx * 5 / d, x + dz * 5 / d, y - dx * 5 / d),
                            1.7, rgb(0xc39763));
                }
            }
        }
        line(road, 1, alpha(0xfad89b, 90));
    }
    void objective(MatchMap.Camp camp) {
        double x = x(camp.pos()), y = z(camp.pos());
        switch (camp.kind()) {
            case "baron", "dragon" -> {
                boolean violet = camp.kind().equals("baron");
                int glow = violet ? 0xc886ff : 0xffac41;
                fill(disc(x, y, 10), rgb(NIGHT));
                line(disc(x, y, 10.4), 1.4, rgb(0x081c27));
                line(disc(x, y, 9.5), .85, rgb(glow));
                halo(x, y, 10, glow, 150);
                // The northern boss has a three-pronged crown. The southern one has swept wings.
                for (int d : new int[]{-1, 1}) {
                    if (violet) {
                        fill(path(x, y + 6.4, x + d * 4.6, y + 2, x + d * 6.1, y - 5.3,
                                x + d * 2, y - 2.8, x, y - 7.3), rgb(0xdea4ff));
                    } else {
                        fill(path(x, y + 6.2, x + d * 3.6, y + .1, x + d * 7.7, y - 4.8,
                                x + d * 2.8, y - 3.2, x, y - 5.2), rgb(0xffc262));
                        fill(path(x + d * 3, y + 4.6, x + d * 5, y + .3, x + d * 7.1, y - 1.1,
                                x + d * 6.8, y + 2.3), rgb(0xffdf8d));
                    }
                    fill(path(x + d * .65, y + 1, x + d * 3.4, y - .3, x + d * 2.7, y + 1.9),
                            rgb(NIGHT));
                }
                fill(gem(x, y - 2.8, 1.55), rgb(0xffffe3));
            }
            case "scuttle" -> {
                fill(disc(x, y, 3.7), rgb(0x062b3d));
                fill(gem(x, y, 2.8), rgb(0x72eacb));
                line(path(x - 3.8, y - 1.9, x - 3.6, y + .9, x - 2.2, y + 2.1), .95, rgb(0x79e7ca));
                line(path(x + 3.8, y - 1.9, x + 3.6, y + .9, x + 2.2, y + 2.1), .95, rgb(0x79e7ca));
            }
            case "red", "blue" -> {
                int side = camp.kind().equals("red") ? 1 : 0;
                fill(disc(x, y, 5.4), rgb(NIGHT));
                line(disc(x, y, 4.6), .9, rgb(TEAM[side]));
                halo(x, y, 5, TEAM[side], 200);
                fill(path(x, y - 3.4, x + 2.8, y, x + 1.5, y + 2.4, x - 1.6, y + 2.4,
                        x - 2.8, y), rgb(TEAM[side]));
                fill(gem(x, y + .8, 1.5), rgb(BRIGHT[side]));
            }
            default -> {
                fill(disc(x, y, 3.6), rgb(0x082020));
                line(disc(x, y, 3), .65, rgb(0x619975));
                fill(gem(x, y, 2.35), rgb(0xb5cc8d));
            }
        }
    }

    void buildings() {
        for (int side = 0; side < 2; side++) {
            for (int lane = 0; lane < 3; lane++) {
                for (int tier = 0; tier < 3; tier++) tower(MAP.tower(side, lane, tier), side, 1);
                var v = MAP.inhibitor(side, lane);
                fill(gem(x(v), z(v), 5.8), rgb(NIGHT));
                line(gem(x(v), z(v), 4.5), .65, rgb(GOLD));
                crystal(x(v), z(v), 3.5, side);
            }
            double x = x(MAP.fountain(side)), y = z(MAP.fountain(side));
            halo(x, y, 7, TEAM[side], 190);
            fill(disc(x, y, 4), rgb(NIGHT));
            line(disc(x, y, 4), .7, rgb(TEAM[side]));
            line(path(x - 2.2, y, x + 2.2, y), 1.55, rgb(BRIGHT[side]));
            line(path(x, y - 2.2, x, y + 2.2), 1.55, rgb(BRIGHT[side]));
            x = x(MAP.nexus(side)); y = z(MAP.nexus(side));
            fill(disc(x, y, 6.2), rgb(NIGHT));
            halo(x, y, 13, TEAM[side], 180);
            line(disc(x, y, 5.8), .85, rgb(GOLD));
            line(disc(x, y, 4.9), .55, rgb(TEAM[side]));
            crystal(x, y, 5.1, side);
            for (int index = 0; index < 2; index++) tower(MAP.baseTower(side, index), side, .64);
        }
    }

    void crystal(double x, double y, double r, int side) {
        fill(gem(x, y, r), rgb(TEAM[side]));
        fill(path(x - r, y, x, y - r, x + r, y, x, y - r * .26), rgb(BRIGHT[side]));
        fill(path(x + r, y, x, y + r, x, y - r * .26), alpha(0x040e48, 106));
        fill(gem(x, y, r * .41), rgb(0xffffff));
    }

    void tower(Vec3 v, int side, double scale) {
        var before = g.getTransform();
        g.translate(x(v), z(v));
        g.scale(scale, scale);
        fill(disc(0, 0, 4.7), rgb(NIGHT));
        line(disc(0, 0, 4.1), .7, rgb(TEAM[side]));
        fill(path(-2.75, -2.8, -1.55, -1.85, 0, -3, 1.55, -1.85, 2.75, -2.8, 2.45, -.1,
                1.5, .3, 1.95, 2.65, -1.95, 2.65, -1.5, .3, -2.45, -.1), rgb(TEAM[side]));
        line(path(-1.7, -.4, 1.7, -.4), 1.05, rgb(BRIGHT[side]));
        g.setTransform(before);
    }

    void frame() {
        var bronze = new GradientPaint(-HALF, -HALF, rgb(0xffde90), 0, 0, rgb(0x6d512d), true);
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 10; j++) {
                line(path(-HALF, -HALF + j, HALF, -HALF + j), 1.45, alpha(NIGHT, 226 - 21 * j));
            }
            line(path(-HALF, -111, HALF, -111), 1.4, bronze);
            line(path(-108, -108.8, 108, -108.8), .45, alpha(GOLD, 135));
            // The actual spawns now sit within eight blocks of the rim. Recess the
            // two base corners to leave the fountain cross visible at small GUI scales.
            if (i % 2 == 0) {
                fill(path(-112, -112, -82, -112, -101, -108, -108, -101, -112, -82), rgb(NIGHT));
                line(path(-112, -82, -108, -101, -101, -108, -82, -112), 1.05, bronze);
                fill(gem(-107.8, -107.8, 2.55), rgb(GOLD));
            } else {
                fill(path(-112, -112, -104, -112, -112, -104), rgb(NIGHT));
                line(path(-112, -104, -104, -112), 1.05, bronze);
            }
            fill(path(-13, -112, 0, -106.65, 13, -112), rgb(NIGHT));
            line(path(-13, -111, 0, -106.65, 13, -111), .68, bronze);
            fill(gem(0, -109.8, 1.87), rgb(0xfbe4a8));
            g.rotate(Math.PI / 2);
        }
    }

    // The atlas carries only translucent selection paint. Gaps leave the structure silhouettes legible.
    void route(int key) {
        boolean auto = key == 5, jungle = key == 4, support = key == 3;
        int color = support ? 0x53ffd7 : 0xffc23f;
        int core = support ? 0xe1ffff : 0xfff4b0;
        if (auto || jungle) {
            for (var camp : MAP.camps()) {
                double x = x(camp.pos()), y = z(camp.pos());
                boolean boss = camp.kind().equals("baron") || camp.kind().equals("dragon");
                double r = boss ? 11.6 : 6.6;
                halo(x, y, r * 2, color, auto ? 88 : 142);
                line(disc(x, y, r), 2.9, alpha(color, auto ? 48 : 118));
                line(disc(x, y, r), auto ? .75 : 1.45, alpha(core, auto ? 164 : 251));
                if (jungle && !boss) fill(gem(x, y, 2.7), rgb(core));
            }
        }
        if (!jungle) {
            for (int lane = 0; lane < 3; lane++) {
                if (!auto && lane != Math.min(key, 2)) continue;
                var path = lanePath(lane);
                line(path, 17, alpha(color, 35));
                line(path, 12, alpha(color, 92));
                line(path, 7.4, alpha(color, 201));
                line(path, 3.8, rgb(core));
                line(path, 1.25, rgb(0xffffff));
                for (int side = 0; side < 2; side++) {
                    erase(MAP.nexus(side), 7.6);
                    for (int index = 0; index < 2; index++) erase(MAP.baseTower(side, index), 3.4);
                    erase(MAP.inhibitor(side, lane), 4.6);
                    for (int tier = 0; tier < 3; tier++) erase(MAP.tower(side, lane, tier), 4.6);
                }
            }
        }
        if (support) {
            // Two small ward beacons on the river entrances distinguish support from the bottom carry.
            var crab = MAP.camps().stream().filter(c -> c.id().equals("scuttle_south")).findFirst().orElseThrow().pos();
            for (int sign : new int[]{-1, 1}) {
                double x = x(crab) + sign * 13, y = z(crab) + sign * 13;
                halo(x, y, 10, color, 135);
                fill(path(x - 6, y, x, y - 4, x + 6, y, x, y + 4), rgb(NIGHT));
                line(gem(x, y, 5), 1, rgb(color));
                fill(disc(x, y, 2.4), rgb(core));
            }
        }
        g.dispose();
    }

    void erase(Vec3 v, double r) {
        g.setComposite(AlphaComposite.Clear);
        fill(disc(x(v), z(v), r), rgb(NIGHT));
        g.setComposite(AlphaComposite.SrcOver);
    }
}
