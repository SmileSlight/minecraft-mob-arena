import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Original tintable material sheet for Shard Basin architecture. Regenerate from fullmod/
 * with "java art/BuildStructureAtlas.java". Each 128px tile is sampled inside a 2px gutter.
 */
public final class BuildStructureAtlas {
    private static final int TILE = 128;
    private static final Random grain = new Random(501718);

    public static void main(String[] args) throws IOException {
        var file = Path.of("src/main/resources/assets/mobarena/textures/entity/arena/structure.png");
        Files.createDirectories(file.getParent());
        var atlas = new BufferedImage(4 * TILE, 2 * TILE, BufferedImage.TYPE_INT_ARGB);
        for (int tile = 0; tile < 8; tile++) {
            for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
                double u = Math.clamp((x - 1.5) / (TILE - 4), 0, 1);
                double v = Math.clamp((y - 1.5) / (TILE - 4), 0, 1);
                atlas.setRGB((tile % 4) * TILE + x, (tile / 4) * TILE + y, tile(tile, u, v));
            }
        }
        ImageIO.write(atlas, "png", file.toFile());
    }

    private static int tile(int tile, double u, double v) {
        double grainy = grain.nextDouble() - .5;
        double rim = Math.min(Math.min(u, 1 - u), Math.min(v, 1 - v));
        double x = 2 * u - 1, y = 2 * v - 1, d = Math.hypot(x, y);
        double ridge = Math.abs(x) + Math.abs(y);
        double value;
        double alpha = 1;
        switch (tile) {
            case 0, 7 -> {
                // Staggered blocks with bevels, stepped hairline fractures and mica.
                int row = Math.min(2, (int) (v * 3));
                double q = u * 1.9 + row * .51 + Math.sin(row + 3) * .1;
                double a = q - Math.floor(q), b = v * 3 - row;
                double chip = .007 * Math.sin(Math.floor(v * 36)) + .004 * Math.cos(Math.floor(u * 40));
                double border = Math.min(Math.min(a, 1 - a), Math.min(b, 1 - b)) + chip;
                value = .86 + .046 * Math.sin(Math.floor(q) * 3.8 + row * 2.9)
                        + .026 * Math.cos(Math.floor(u * 19) * 3 + Math.floor(v * 19) * 7)
                        + .043 * grainy + .05 * (1 - b);
                if (border < .016) value *= .56;
                else if (border < .061) value += b < .08 || a < .08 ? .15 : -.12;
                if (tile == 7) value *= .71 + .12 * Math.cos(27 * u + 8 * v);
                if (grainy > .485) value += .12;
            }
            case 1 -> {
                double band = u * .68 + v * .33 + .012 * Math.sin(v * 7);
                value = .75 + .09 * Math.cos(11 * band) + .15 * Math.exp(-130 * sq(band - .47))
                        + .022 * Math.sin(Math.floor(142 * v) * 37) + .04 * grainy;
                if (rim < .018) value = .44;
                else if (rim < .052) value = v < .057 || u < .057 ? 1 : .63;
                if (Math.hypot(Math.abs(x) - .79, Math.abs(y) - .79) < .066) value = .98;
            }
            case 2 -> {
                double chev = Math.abs(Math.abs(y) + Math.abs(x) * .96 - .85);
                value = .75 + .08 * Math.cos(8 * Math.PI * v) + grainy * .046;
                if (Math.abs(y) > .86 || chev < .13) value = .52;
                if (Math.abs(y) > .92 || chev < .058 || ridge < .35) value = 1;
                if (ridge < .19) value = .55;
            }
            case 3 -> {
                // A split lozenge surrounded by an inset runic border.
                double line = Math.min(Math.abs(ridge - .71), Math.abs(ridge - .43));
                value = .23 + .52 * Math.exp(-15 * line);
                if (line < .043 || Math.abs(x) < .052 && Math.abs(y) > .30 || ridge < .22) value = 1;
                if (Math.abs(x) > .6 && Math.abs(y) < .037) value = .98;
            }
            case 4 -> {
                double f = Math.abs(x * .52 - y * .4 + .18), p = Math.abs(y + .7 * x - .25);
                value = .73 + .14 * Math.sin(3.5 * u - 2.1 * v) + .03 * grainy;
                if (p < .45) value += .07;
                if (f < .18) value += .12;
                if (f < .023 || p < .013 || rim < .025) value = 1;
                if (x > .35 && y > x - .7) value -= .11;
            }
            case 5 -> {
                double ripple = Math.sin(13 * x + Math.cos(y * 11)) + Math.cos(17 * y + Math.sin(x * 8));
                value = .76 + .22 * Math.exp(-9 * sq(ripple)) - .08 * Math.sin(7 * d) + .023 * grainy;
            }
            case 6 -> {
                value = 1;
                alpha = Math.pow(Math.max(0, 1 - d), 2.35) * (.68 + .32 * Math.exp(-120 * d * d));
            }
            default -> throw new AssertionError();
        }
        int intensity = (int) (255 * Math.clamp(value, 0, 1));
        return ((int) Math.round(alpha * 255) << 24) | intensity * 0x010101;
    }

    private static double sq(double d) { return d * d; }
}
