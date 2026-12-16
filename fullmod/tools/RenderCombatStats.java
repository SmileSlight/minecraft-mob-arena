import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/**
 * Run from fullmod with Java 21:
 * java tools/RenderCombatStats.java src/main/resources/assets/mobarena/textures/gui/match/combat_stats.png
 */
public final class RenderCombatStats {
    private static final int SIZE = 32;
    private static final Color INK = new Color(0x081722);
    private static final Paint BRASS = gradient(0xfff9c8, 0xe69934);
    private final Graphics2D g;

    private RenderCombatStats(Graphics2D g) {
        this.g = g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Supply the output PNG path");
        Path out = Path.of(args[0]);
        var atlas = new BufferedImage(8 * SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        var graphics = atlas.createGraphics();
        try {
            var art = new RenderCombatStats(graphics);
            Runnable[] draw = {art::attackDamage, art::abilityPower, art::armor, art::magicResist,
                    art::attackSpeed, art::abilityHaste, art::critChance, art::moveSpeed};
            for (Runnable glyph : draw) {
                // Keep one transparent pixel between each rim and its UV boundary.
                graphics.setClip(1, 1, SIZE - 2, SIZE - 2);
                glyph.run();
                graphics.translate(SIZE, 0);
            }
        } finally {
            graphics.dispose();
        }
        Files.createDirectories(out.toAbsolutePath().getParent());
        ImageIO.write(atlas, "png", out.toFile());
    }

    private static Paint gradient(int light, int dark) {
        return new GradientPaint(9, 4, new Color(light), 19, 28, new Color(dark));
    }

    private static Shape path(int... xy) {
        var p = new Path2D.Float();
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i+1]);
        p.closePath();
        return p;
    }

    private void rim(Paint color, int... xy) {
        var p = path(xy);
        g.setColor(INK);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(p);
        g.setPaint(color);
        g.fill(p);
    }

    private void facet(int rgb, int... xy) {
        g.setColor(new Color(rgb));
        g.fill(path(xy));
    }

    private void attackDamage() {
        rim(gradient(0xffefa0, 0xe54227), 8,17, 21,4, 30,2, 28,11, 15,24);
        facet(0xff5935, 11,21, 30,2, 28,11, 15,24);
        facet(0xfff9dc, 8,17, 21,4, 30,2, 22,6, 10,19);
        rim(BRASS, 3,26, 10,19, 13,22, 6,29, 3,29);
        rim(BRASS, 3,11, 8,13, 19,24, 21,29, 15,27, 5,17);
        facet(0xaf3224, 7,20, 11,17, 15,21, 11,24);
    }

    private void abilityPower() {
        rim(gradient(0xffecff, 0xaf76ff), 2,28, 15,12, 20,17, 4,30);
        facet(0x885be2, 4,30, 16,15, 19,17);
        rim(gradient(0xffdaff, 0x9c52ff), 20,2, 23,9, 30,12, 23,15, 20,23, 16,15, 9,12, 16,9);
        facet(0xae59fb, 9,12, 20,12, 20,23, 16,15);
        facet(0xffffff, 20,5, 22,10, 27,12, 22,13, 20,18, 18,13, 13,12, 18,10);
        facet(0xf1c2ff, 6,2, 7,5, 10,6, 7,7, 6,10, 5,7, 2,6, 5,5);
    }

    private void armor() {
        rim(BRASS, 3,6, 16,2, 29,6, 28,17, 24,24, 16,30, 8,24, 4,17);
        facet(0x92531b, 6,9, 16,6, 26,9, 24,18, 16,26, 8,18);
        facet(0xffdb79, 8,11, 16,8, 16,24, 10,17);
        facet(0xd18a2d, 16,8, 24,11, 22,17, 16,24);
        facet(0xfffbe1, 3,6, 16,2, 29,6, 16,4, 5,8, 4,17);
    }

    private void magicResist() {
        rim(gradient(0x99f6ff, 0x9182ff), 2,5, 10,7, 16,3, 22,7, 30,5, 27,20, 16,30, 5,20);
        facet(0x292d74, 6,10, 16,7, 26,10, 24,18, 16,26, 8,18);
        rim(gradient(0xe5f6ff, 0x9261fb), 16,2, 24,12, 16,23, 8,12);
        facet(0x6b95ff, 8,12, 16,2, 14,12, 16,23);
        facet(0x6244ea, 14,12, 24,12, 16,23);
        facet(0xffffff, 16,4, 18,10, 22,12, 17,13, 16,18, 14,13, 10,12, 14,10);
    }

    private void attackSpeed() {
        facet(0xffca46, 2,8, 14,8, 11,11, 3,11);
        facet(0xffec94, 1,14, 10,14, 7,17, 2,17);
        facet(0xffc72b, 15,26, 24,26, 28,23, 18,23);
        rim(gradient(0xffffc8, 0xffba19), 2,23, 9,21, 19,11, 12,9, 30,2, 24,20,
                22,14, 12,24, 10,30, 3,29);
        facet(0xf49a17, 3,29, 30,2, 24,20, 22,14, 12,24, 10,30);
        facet(0xfffcdc, 12,9, 30,2, 20,10);
    }

    private void abilityHaste() {
        rim(BRASS, 11,2, 21,2, 21,6, 18,6, 18,9, 14,9, 14,6, 11,6);
        rim(BRASS, 23,9, 27,5, 30,8, 26,12);
        g.setPaint(gradient(0xd4ffff, 0x2ed9eb));
        g.fill(new Ellipse2D.Float(4, 6, 24, 24));
        g.setColor(new Color(0x10415e));
        g.fill(new Ellipse2D.Float(7, 9, 18, 18));
        facet(0x278eaf, 16,10, 21,12, 24,18, 16,18);
        facet(0xe6fffc, 14,10, 17,10, 17,17, 22,20, 20,23, 14,19);
    }

    private void critChance() {
        rim(gradient(0xffb9a2, 0xff355e), 15,2, 19,10, 28,4, 24,13, 30,17, 22,19,
                26,28, 17,23, 13,30, 11,22, 2,25, 8,17, 2,12, 11,12, 8,5, 14,9);
        facet(0xdf184a, 6,23, 15,15, 25,9, 22,15, 26,17, 19,18, 22,24, 16,20, 13,25, 13,19);
        facet(0xfff2be, 17,8, 19,14, 24,16, 18,17, 15,23, 13,18, 8,16, 14,14);
    }

    private void moveSpeed() {
        rim(gradient(0xabfff2, 0x14d8b3), 13,4, 22,6, 19,18, 21,24, 15,27, 4,29,
                2,25, 4,22, 10,19);
        facet(0x138d89, 13,9, 18,8, 15,18, 9,23, 5,23, 11,19);
        facet(0xe3fff3, 3,26, 12,24, 20,21, 21,24, 15,27, 4,29);
        rim(gradient(0xf2fff5, 0x4de3cd), 14,14, 30,3, 28,10, 22,13, 29,12, 26,17,
                19,18, 25,20, 20,22, 15,20);
        facet(0x31b9a6, 15,16, 28,10, 22,13, 18,16);
    }
}
