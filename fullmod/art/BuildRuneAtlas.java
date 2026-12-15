import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Original rune seals. From fullmod run "java art/BuildRuneAtlas.java".
 * Indices 0–39 are five 8-rune rows in RuneBook order, followed by nine stat
 * shards, five path crests, and the filled and unfilled default-page markers.
 */
public final class BuildRuneAtlas {
    private static final int[] HUES = {0xffbf48, 0xf96b71, 0xa397ff, 0x65d999, 0x59d7fa};
    private static final int[] SHARDS = {0xff9059, 0xb89cff, 0xffca6c, 0x8ee2fc, 0x97f1bf,
            0xe7bc75, 0xffba60, 0x999fff, 0x73efae};

    public static void main(String[] args) throws IOException {
        var file = Path.of("src/main/resources/assets/mobarena/textures/gui/match/runes.png");
        Files.createDirectories(file.getParent());
        var atlas = new BufferedImage(1024, 1280, BufferedImage.TYPE_INT_ARGB);
        var target = atlas.createGraphics();
        target.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        for (int index = 0; index < 56; index++) {
            BufferedImage symbol = new BufferedImage(512, 512, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = symbol.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.scale(5.12, 5.12);
            paint(g, index);
            g.dispose();
            for (int tile : new int[]{256, 128, 64, 32, 16}) {
                var scaled = new BufferedImage(tile, tile, BufferedImage.TYPE_INT_ARGB);
                var layer = scaled.createGraphics();
                layer.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                layer.drawImage(symbol, 0, 0, tile, tile, null);
                layer.dispose();
                symbol = scaled;
                if (tile == 256) continue;
                int band = switch (tile) { case 16 -> 1216; case 32 -> 1152; case 64 -> 896; default -> 0; };
                int columns = 1024 / tile;
                target.drawImage(scaled, index % columns * tile, band + index / columns * tile, null);
            }
        }
        target.dispose();
        ImageIO.write(atlas, "png", file.toFile());
    }

    private static void paint(Graphics2D g, int i) {
        int tone = i < 40 ? HUES[i / 8] : i < 49 ? SHARDS[i - 40] : i < 54 ? HUES[i - 49] : 0xffce63;
        var hue = new Color(tone);
        var glint = mix(hue, Color.WHITE, .72f);
        var deep = mix(hue, new Color(0x020719), .79f);
        boolean key = i < 40 && i % 8 < 2;
        boolean shard = i >= 40 && i <= 48;
        boolean crest = i >= 49 && i < 54;
        if (i >= 54) {
            var star = star(50, 50, 43, 22, 5);
            if (i == 55) {
                g.setColor(new Color(0x89a3bd));
                g.setStroke(new BasicStroke(5));
                g.draw(star);
            } else {
                g.setPaint(new GradientPaint(0, 10, glint, 0, 90, hue));
                g.fill(star);
                g.setColor(new Color(0xd17a26));
                g.fill(poly(50, 50, 50, 7, 63, 32, 91, 36, 50, 50, 75, 85, 50, 72, 25, 85));
            }
            return;
        }
        Shape rim = shard ? regular(6, 47) : crest ? regular(8, 47) : oval(50, 50, 45, 45);
        Color rimColor = key ? new Color(0xffcf70) : hue;
        g.setPaint(new RadialGradientPaint(50, 50, 50, new float[]{0, .84f, 1},
                new Color[]{deep, new Color(tone | 0x6a000000, true), new Color(tone, true)}));
        g.fill(oval(50, 50, 50, 50));
        g.setPaint(new RadialGradientPaint(50, 47, 46, new float[]{0, .73f, 1},
                new Color[]{mix(hue, Color.BLACK, .52f), deep, new Color(0x070e1c)}));
        g.fill(rim);
        g.setPaint(new LinearGradientPaint(30, 5, 70, 94, new float[]{0, .32f, .52f, .84f, 1},
                new Color[]{Color.WHITE, rimColor, deep, rimColor, glint}));
        g.setStroke(new BasicStroke(key || crest ? 4 : 3));
        g.draw(rim);
        if (!shard && !crest) {
            for (int a = 0; a < 360; a += 90) {
                g.setStroke(new BasicStroke(1.25f));
                g.draw(new Arc2D.Double(10, 10, 80, 80, a + 8, 74, Arc2D.OPEN));
            }
        }
        if (key || crest) {
            AffineTransform old = g.getTransform();
            for (int a = 0; a < 4; a++) {
                g.setColor(rimColor);
                g.fill(poly(50, 0, 55, 6, 50, 15, 45, 6));
                g.setColor(glint);
                g.fill(poly(50, 0, 50, 15, 45, 6));
                g.rotate(Math.PI / 2, 50, 50);
            }
            g.setTransform(old);
        }
        var emblem = emblem(i);
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(0x8b021020, true));
        g.draw(emblem);
        g.setPaint(new LinearGradientPaint(35, 20, 65, 79, new float[]{0, .4f, .52f, .9f, 1},
                new Color[]{Color.WHITE, glint, hue, mix(hue, Color.WHITE, .21f), glint}));
        g.fill(emblem);
        g.setColor(glint);
        g.setStroke(new BasicStroke(1.1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(emblem);
    }

    private static Color mix(Color a, Color b, float t) {
        return new Color(Math.round(a.getRed() * (1 - t) + b.getRed() * t),
                Math.round(a.getGreen() * (1 - t) + b.getGreen() * t),
                Math.round(a.getBlue() * (1 - t) + b.getBlue() * t));
    }

    private static Shape oval(double x, double y, double rx, double ry) {
        return new Ellipse2D.Double(x - rx, y - ry, 2 * rx, 2 * ry);
    }

    private static Shape poly(double... points) {
        var p = new Path2D.Double();
        p.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) p.lineTo(points[i], points[i + 1]);
        p.closePath();
        return p;
    }

    private static Shape star(double x, double y, double r, double small, int n) {
        var p = new double[n * 4];
        for (int i = 0; i < 2 * n; i++) {
            double step = i * Math.PI / n;
            p[i * 2] = x + (i % 2 == 0 ? r : small) * Math.sin(step);
            p[i * 2 + 1] = y - (i % 2 == 0 ? r : small) * Math.cos(step);
        }
        return poly(p);
    }

    private static Shape regular(int n, double r) { return star(50, 50, r, r * Math.cos(Math.PI / n), n); }

    private static Shape turn(Shape shape, double degrees) {
        return AffineTransform.getRotateInstance(Math.toRadians(degrees), 50, 50).createTransformedShape(shape);
    }

    /** Odd/even fill allows sharp cutouts, even at 16 px. */
    private static Shape join(Shape... parts) {
        var p = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        for (var part : parts) p.append(part, false);
        return p;
    }

    private static Shape drop() {
        var p = new Path2D.Double();
        p.moveTo(50, 17);
        p.curveTo(44, 31, 26, 45, 29, 61);
        p.curveTo(31, 84, 69, 84, 71, 61);
        p.curveTo(74, 45, 56, 31, 50, 17);
        return p;
    }

    private static Shape wave() {
        var p = new Path2D.Double();
        p.moveTo(19, 62);
        p.curveTo(42, 67, 30, 15, 70, 29);
        p.curveTo(44, 30, 48, 60, 79, 49);
        p.curveTo(69, 72, 43, 80, 19, 62);
        return p;
    }

    private static Shape flame() {
        return poly(39, 76, 25, 58, 27, 35, 39, 48, 54, 17, 61, 41,
                71, 33, 75, 56, 63, 75, 55, 77, 60, 60, 51, 46, 40, 62, 45, 78);
    }

    private static Shape plus() {
        return poly(43, 24, 57, 24, 57, 43, 76, 43, 76, 57, 57, 57, 57, 76,
                43, 76, 43, 57, 24, 57, 24, 43, 43, 43);
    }

    private static Shape shield() {
        return poly(50, 20, 75, 30, 71, 58, 63, 70, 50, 79, 37, 70, 29, 58, 25, 30);
    }

    private static Shape emblem(int i) {
        Shape shard = poly(50, 21, 66, 49, 50, 79, 34, 49);
        Shape bolt = poly(49, 20, 31, 54, 48, 54, 38, 80, 72, 42, 54, 42, 67, 20);
        Shape wing = poly(21, 34, 76, 22, 69, 35, 40, 43, 65, 42, 58, 53, 39, 56, 54, 60, 39, 77);
        return switch (i) {
            // 迅羽
            case 0 -> join(poly(19, 51, 41, 42, 59, 21, 79, 23, 76, 42, 54, 58, 44, 81,
                            42, 59, 68, 33, 38, 55),
                    poly(21, 79, 28, 61, 37, 62, 38, 70));
            case 1 -> join(poly(40, 23, 62, 50, 40, 77, 74, 50),
                    poly(23, 29, 38, 50, 23, 71, 51, 50));
            case 2 -> join(poly(31, 39, 50, 19, 69, 39, 55, 36, 50, 76, 45, 36),
                    poly(21, 48, 37, 44, 39, 70), poly(79, 48, 63, 44, 61, 70));
            case 3 -> join(poly(18, 49, 34, 32, 50, 28, 66, 32, 82, 49, 64, 66, 50, 70, 36, 66),
                    oval(50, 49, 16, 14), star(50, 49, 11, 5, 4));
            case 4 -> join(poly(23, 50, 35, 27, 26, 53, 36, 72),
                    poly(36, 50, 55, 19, 49, 45, 80, 50, 49, 55, 55, 81));
            case 5 -> join(shield(), poly(47, 24, 62, 44, 47, 71, 50, 49, 39, 46));
            case 6 -> join(drop(), poly(36, 53, 51, 70, 40, 68));
            case 7 -> join(poly(21, 55, 66, 43, 53, 33, 64, 25, 78, 41, 67, 53),
                    poly(25, 62, 71, 60, 56, 78, 52, 69, 63, 65));
            // 夜狩
            case 8 -> join(poly(20, 59, 29, 34, 54, 19, 42, 37), poly(25, 75, 38, 48, 74, 23, 58, 48),
                    poly(46, 80, 59, 62, 79, 40, 70, 66));
            case 9 -> join(poly(18, 43, 38, 24, 50, 39, 62, 24, 82, 43, 71, 70, 57, 61,
                    50, 79, 43, 61, 29, 70), poly(25, 41, 44, 47, 40, 54), poly(75, 41, 56, 47, 60, 54));
            case 10 -> join(poly(20, 35, 43, 31, 42, 50, 52, 77, 32, 63),
                    poly(54, 31, 78, 32, 70, 59, 58, 70, 62, 48));
            case 11 -> join(flame(), star(50, 63, 8, 4, 4));
            case 12 -> join(poly(44, 18, 17, 44, 30, 60, 39, 48, 31, 42),
                    poly(57, 82, 84, 56, 71, 40, 62, 52, 70, 58), bolt);
            case 13 -> join(regular(3, 31), star(50, 49, 12, 6, 4), poly(36, 71, 64, 71, 50, 81));
            case 14 -> join(oval(50, 59, 17, 14), oval(29, 40, 6, 9), oval(50, 30, 7, 10), oval(71, 40, 6, 9));
            case 15 -> turn(join(poly(50, 17, 60, 37, 55, 54, 45, 54, 40, 37),
                    poly(27, 56, 37, 59, 63, 59, 73, 56, 65, 66, 54, 66, 50, 84, 46, 66, 35, 66)), 41);
            // 星辉
            case 16 -> join(star(50, 50, 33, 16, 8), star(50, 50, 14, 6, 4));
            case 17 -> join(wave(), star(64, 40, 9, 4, 4));
            case 18 -> join(flame(), oval(50, 63, 6, 8));
            case 19 -> join(poly(22, 66, 29, 29, 69, 22, 77, 66, 50, 78),
                    poly(32, 61, 37, 37, 61, 32, 65, 61, 50, 67), star(50, 49, 13, 5, 4));
            case 20 -> poly(17, 52, 32, 46, 42, 20, 52, 59, 61, 37, 72, 48, 84, 53,
                    67, 56, 61, 53, 50, 81, 41, 45, 36, 55);
            case 21 -> join(star(43, 43, 25, 10, 4), star(65, 64, 15, 6, 4), star(67, 29, 8, 3, 4));
            case 22 -> join(star(63, 37, 20, 10, 5), poly(19, 58, 43, 46, 35, 60),
                    poly(25, 75, 55, 56, 46, 71), star(65, 67, 9, 4, 4));
            case 23 -> join(shield(), star(50, 49, 21, 9, 6));
            // 岩脉
            case 24 -> join(poly(24, 26, 37, 26, 37, 35, 44, 35, 44, 24, 56, 24, 56, 35, 63, 35, 63, 26, 76, 26,
                    70, 45, 73, 71, 56, 71, 56, 50, 44, 50, 44, 71, 27, 71, 30, 45));
            case 25 -> join(plus(), poly(18, 38, 24, 26, 38, 20), poly(62, 80, 76, 74, 82, 62));
            case 26 -> join(regular(6, 31), shard, poly(49, 35, 56, 49, 49, 62));
            case 27 -> poly(50, 79, 42, 53, 26, 47, 19, 28, 40, 31, 50, 48, 58, 28, 80, 20,
                    72, 45, 56, 54);
            case 28 -> join(poly(25, 28, 46, 28, 46, 46, 25, 46), poly(54, 28, 75, 28, 75, 46, 54, 46),
                    poly(21, 54, 34, 54, 34, 72, 26, 72), poly(41, 54, 59, 54, 59, 72, 41, 72),
                    poly(66, 54, 79, 54, 74, 72, 66, 72));
            case 29 -> join(poly(50, 18, 66, 34, 50, 50, 34, 34), poly(26, 37, 45, 56, 34, 68, 23, 54),
                    poly(74, 37, 55, 56, 66, 68, 77, 54), poly(50, 61, 60, 72, 50, 82, 40, 72));
            case 30 -> join(poly(17, 40, 50, 23, 83, 40, 50, 53), poly(21, 52, 50, 61, 79, 52, 50, 75));
            case 31 -> poly(42, 22, 58, 22, 55, 47, 75, 40, 59, 55, 78, 70, 55, 65,
                    50, 81, 45, 65, 22, 70, 41, 55, 25, 40, 45, 47);
            // 流泉
            case 32 -> join(drop(), poly(46, 43, 54, 43, 54, 52, 63, 52, 63, 60, 54, 60, 54, 69,
                    46, 69, 46, 60, 37, 60, 37, 52, 46, 52));
            case 33 -> join(oval(34, 50, 14, 21), oval(34, 50, 7, 13),
                    oval(66, 50, 14, 21), oval(66, 50, 7, 13));
            case 34 -> join(poly(50, 77, 23, 66, 17, 45, 36, 51), poly(50, 77, 77, 66, 83, 45, 64, 51),
                    poly(50, 60, 39, 36, 50, 17, 61, 36));
            case 35 -> join(poly(22, 42, 36, 32, 64, 42, 79, 35, 65, 53, 37, 44),
                    poly(22, 61, 36, 51, 64, 61, 79, 54, 65, 72, 37, 63));
            case 36 -> join(poly(50, 80, 31, 37, 48, 43, 49, 19, 62, 46, 76, 38),
                    poly(50, 68, 43, 48, 59, 52));
            case 37 -> join(poly(28, 59, 34, 33, 50, 21, 66, 33, 72, 59, 78, 64, 22, 64),
                    oval(50, 72, 8, 5));
            case 38 -> join(star(50, 35, 18, 8, 4), poly(44, 53, 56, 53, 69, 75, 31, 75),
                    poly(19, 30, 29, 36, 19, 44), poly(81, 30, 71, 36, 81, 44));
            case 39 -> join(poly(22, 55, 50, 65, 78, 55, 67, 72, 33, 72),
                    poly(34, 54, 26, 38, 40, 26), poly(50, 55, 42, 35, 54, 18), poly(63, 54, 62, 29, 73, 40));
            // Fragments
            case 40 -> turn(bolt, 33);
            case 41 -> star(50, 50, 32, 14, 6);
            case 42 -> bolt;
            case 43 -> poly(27, 25, 73, 25, 57, 50, 73, 75, 27, 75, 43, 50);
            case 44 -> wing;
            case 45 -> poly(25, 32, 41, 25, 50, 39, 59, 25, 75, 32, 77, 51, 50, 78, 23, 51);
            case 46 -> join(shield(), poly(50, 28, 67, 35, 63, 56, 50, 69));
            case 47 -> join(regular(6, 30), star(50, 50, 22, 9, 4));
            case 48 -> plus();
            // Path crests
            case 49 -> turn(wing, 19);
            case 50 -> join(poly(21, 25, 42, 37, 50, 28, 58, 37, 79, 25, 72, 56,
                    50, 78, 28, 56), poly(30, 44, 46, 51, 41, 59), poly(70, 44, 54, 51, 59, 59));
            case 51 -> join(star(50, 50, 32, 14, 4), star(70, 30, 8, 4, 4), star(30, 70, 8, 4, 4));
            case 52 -> join(poly(48, 21, 72, 70, 22, 70), poly(46, 46, 54, 61, 37, 61));
            case 53 -> join(drop(), oval(50, 57, 12, 12));
            default -> throw new IllegalArgumentException("Unknown rune " + i);
        };
    }
}
