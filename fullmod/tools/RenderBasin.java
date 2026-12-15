import dev.mobarena.fullmod.match.MatchMap;
import java.awt.*;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import net.minecraft.world.phys.Vec3;

/**
 * Render the actual gameplay grid, with the centre of each marker on its spawn.
 * From fullmod after compileJava, using the Loom server classpath:
 * java -Djava.awt.headless=true @build/loom-cache/argFiles/runServer tools/RenderBasin.java
 */
public final class RenderBasin {
    private static final MatchMap MAP = new MatchMap(0, 0, 0);
    private static final int STEP = 5, HALF = MatchMap.HALF, SIZE = (2 * HALF + 1) * STEP;
    private static final int X = 62, Y = 98, WIDTH = SIZE + X * 2, HEIGHT = Y + SIZE + 102;
    private static final int NIGHT = 0x071c25, TEXT = 0xf1efdb, GOLD = 0xffd486, MUTE = 0x93b8bb;
    private static final int BLUE = 0x47d9ff, RED = 0xff7774;
    private final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D g = image.createGraphics();
    private final String family = fontFamily();

    public static void main(String[] args) throws Exception {
        var target = Path.of(args.length == 0 ? "../docs/acceptance/v11/alpha5/basin.png" : args[0]);
        Files.createDirectories(target.toAbsolutePath().getParent());
        var preview = new RenderBasin();
        preview.draw();
        ImageIO.write(preview.image, "png", target.toFile());
    }

    private static String fontFamily() {
        for (String f : new String[]{"Microsoft YaHei", "PingFang SC", "Noto Sans CJK SC", "Dialog"})
            if (new Font(f, Font.PLAIN, 16).canDisplay('峡')) return f;
        throw new IllegalStateException("A Chinese font is required to render map labels");
    }

    private static int px(Vec3 p) { return X + (int)Math.round((p.x + HALF) * STEP); }
    private static int py(Vec3 p) { return Y + (int)Math.round((p.z + HALF) * STEP); }
    private void color(int rgb) { g.setColor(new Color(rgb)); }
    private void tint(int rgb, int a) { g.setColor(new Color(rgb | a << 24, true)); }
    private void disk(int x, int y, int r) { g.fillOval(x - r, y - r, r * 2, r * 2); }

    private void label(int x, int y, String text, int size, int rgb, boolean bold) {
        g.setFont(new Font(family, bold ? Font.BOLD : Font.PLAIN, size));
        var metrics = g.getFontMetrics();
        color(rgb);
        g.drawString(text, x - metrics.stringWidth(text) / 2, y + (metrics.getAscent() - metrics.getDescent()) / 2);
    }

    private void draw() {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        color(0x07161f);
        g.fillRect(0, 0, WIDTH, HEIGHT);
        label(130, 35, "裂晶峡谷", 32, TEXT, true);
        color(GOLD);
        g.fillRect(220, 24, 2, 26);
        label(335, 37, "5v5  战术地图", 21, GOLD, true);
        label(WIDTH - 240, 37, "225 × 225 格     /     中心为原点     /     北 ↑", 16, MUTE, false);
        tiles();
        grid();
        for (int side = 0; side < 2; side++) {
            int c = side == 0 ? BLUE : RED;
            mark(MAP.fountain(side), 0, c);
            mark(MAP.nexus(side), 1, c);
            for (int i = 0; i < 2; i++) mark(MAP.baseTower(side, i), 2, c);
            for (int lane = 0; lane < 3; lane++) {
                mark(MAP.inhibitor(side, lane), 3, c);
                for (int tier = 0; tier < 3; tier++) mark(MAP.tower(side, lane, tier), 2, c);
            }
        }
        for (var site : MAP.camps()) objective(site);
        caption(-82, -75, "上 路");
        caption(0, 0, "中 路");
        caption(78, 78, "下 路");
        caption(-88, 101, "蓝 方");
        caption(88, -101, "红 方");
        legend();
        g.dispose();
    }

    private void caption(int dx, int dz, String title) {
        int x = px(MAP.at(dx, dz)), y = py(MAP.at(dx, dz));
        tint(NIGHT, 208);
        g.fillRoundRect(x - 31, y - 15, 62, 30, 8, 8);
        label(x, y - 1, title, 17, TEXT, true);
    }

    private void tiles() {
        for (int z = -HALF; z <= HALF; z++) for (int x = -HALF; x <= HALF; x++) {
            Vec3 p = MAP.at(x, z);
            int u = X + (x + HALF) * STEP, v = Y + (z + HALF) * STEP;
            int n = (x * 15823 + z * 9873) ^ x * z * 52421;
            double lane = MAP.distanceToLane(p.x, p.z), river = MAP.distanceToRiver(p.x, p.z);
            boolean solid = MAP.wall(p), brush = MAP.brush(p);
            if (solid) color(0x142433);
            else if (brush) color(0x498f51);
            else if (lane <= 5.25) {
                if (river < 9.5) color(lane > 4.15 ? 0xf3c783 : 0xb9855a);
                else color(lane > 4.15 ? 0x74664b : lane < .6 ? 0xd9b77c : 0xb59869);
            } else if (river < 7.5) color(river < 3.5 ? 0x166485 : river < 6 ? 0x2686a5 : 0x4babae);
            else if (Math.min(Math.abs(x), Math.abs(z)) > 57 && Math.abs(z - x) >= 133)
                color(x < 0 ? 0x195473 : 0x663740);
            else color(0x235247);
            g.fillRect(u, v, STEP, STEP);
            tint(n % 3 == 0 ? 0xc2e992 : 0x001125, Math.floorMod(n, 31));
            g.fillRect(u, v, STEP, STEP);
            if (solid) {
                tint(0x92c3b7, 55);
                g.fillRect(u, v, STEP, 1);
                if (!MAP.wall(p.x, p.z - 1)) { color(0x6e958a); g.fillRect(u, v, STEP, 2); }
                if (!MAP.wall(p.x, p.z + 1)) { color(0x04111d); g.fillRect(u, v + 1, STEP, 4); }
            } else if (brush) {
                color((n & 4) == 0 ? 0xb6da72 : 0x88c95a);
                g.drawLine(u + 1, v + 3, u + 3, v + 1);
            }
        }
    }

    private void grid() {
        int mid = SIZE / 2;
        for (int n = -100; n <= 100; n += 25) {
            int u = X + mid + n * STEP, v = Y + mid + n * STEP;
            tint(0xd9ece2, n == 0 ? 56 : 25);
            g.drawLine(u, Y, u, Y + SIZE);
            g.drawLine(X, v, X + SIZE, v);
            label(u, Y - 16, Integer.toString(n), 14, MUTE, false);
            label(X - 28, v, Integer.toString(n), 14, MUTE, false);
        }
        label(X + SIZE + 28, Y - 16, "X", 15, GOLD, true);
        label(X - 28, Y + SIZE + 18, "Z", 15, GOLD, true);
        color(0x947747);
        g.drawRect(X - 2, Y - 2, SIZE + 3, SIZE + 3);
        color(GOLD);
        for (int a : new int[]{-1, 1}) for (int b : new int[]{-1, 1}) {
            int x = a < 0 ? X - 3 : X + SIZE + 1, y = b < 0 ? Y - 3 : Y + SIZE + 1;
            g.fillRect(a < 0 ? x : x - 22, y, 24, 2);
            g.fillRect(x, b < 0 ? y : y - 22, 2, 24);
        }
    }

    private void mark(Vec3 pos, int kind, int c) { glyph(px(pos), py(pos), kind, c); }

    private void glyph(int x, int y, int kind, int c) {
        int r = kind == 0 ? 17 : kind == 1 ? 19 : 13;
        color(NIGHT); disk(x, y, r + 3);
        color(c); disk(x, y, r + 1);
        color(NIGHT); disk(x, y, r - 1);
        color(c);
        if (kind == 0) {
            g.setStroke(new BasicStroke(2.5f));
            g.drawArc(x - 10, y - 1, 20, 11, 185, 170);
            g.drawArc(x - 10, y - 6, 10, 12, 0, 140);
            g.drawArc(x, y - 6, 10, 12, 40, 140);
            g.drawLine(x, y - 10, x, y + 4);
            g.setStroke(new BasicStroke(1));
        } else if (kind == 2) {
            g.fillRect(x - 5, y - 5, 10, 12);
            for (int i = -1; i <= 1; i++) g.fillRect(x + 5 * i - 2, y - 8, 4, 6);
            g.fillRect(x - 7, y + 5, 14, 3);
            color(NIGHT); g.fillRect(x - 1, y - 2, 2, 6);
        } else {
            int h = r - 4, w = h * 3 / 4;
            var crystal = new Path2D.Double();
            crystal.moveTo(x, y - h); crystal.lineTo(x - w, y);
            crystal.lineTo(x, y + h); crystal.lineTo(x + w, y); crystal.closePath();
            g.fill(crystal);
            color(TEXT); g.fillPolygon(new int[]{x, x + w, x}, new int[]{y - h, y, y + 2}, 3);
        }
    }

    private void objective(MatchMap.Camp site) {
        int x = px(site.pos()), y = py(site.pos());
        String title = switch (site.kind()) {
            case "baron" -> "大龙"; case "dragon" -> "小龙"; case "scuttle" -> "河蟹";
            case "blue" -> "蓝"; case "red" -> "红"; case "wolves" -> "苍狼";
            case "raptors" -> "翎爪"; case "krugs" -> "岩甲"; case "gromp" -> "巨蛙";
            default -> throw new IllegalArgumentException(site.kind());
        };
        int c = switch (site.kind()) {
            case "blue" -> BLUE; case "red" -> RED; case "baron" -> 0xd4a5ff;
            case "dragon" -> 0xffad61; case "scuttle" -> 0x8fefdc; default -> GOLD;
        };
        boolean boss = site.kind().equals("baron") || site.kind().equals("dragon");
        int r = boss ? 42 : 25;
        tint(NIGHT, 189); disk(x, y, r);
        tint(c, 165); g.drawOval(x - r, y - r, 2 * r, 2 * r);
        color(c); disk(x, y, 4);
        if (boss) {
            for (int j : new int[]{-1, 1})
                g.fillPolygon(new int[]{x + 5 * j, x + 23 * j, x + 16 * j, x + 9 * j},
                        new int[]{y - 2, y - 15, y + 1, y + 6}, 4);
            label(x, y + 20, title, 18, c, true);
        } else {
            color(NIGHT); g.fillRoundRect(x - 20, y + 5, 40, 21, 8, 8);
            label(x, y + 15, title, 15, c, true);
        }
    }

    private void legend() {
        int y = Y + SIZE + 51;
        String[] names = {"泉水", "基地", "防御塔", "兵营水晶", "岩墙", "草丛", "兵线", "河道"};
        int[] colors = {0x142433, 0x88c95a, 0xb59869, 0x2686a5};
        for (int i = 0; i < names.length; i++) {
            int x = X + 27 + 142 * i;
            if (i < 4) glyph(x, y, i, GOLD);
            else {
                color(colors[i - 4]); g.fillRoundRect(x - 12, y - 11, 24, 22, 6, 6);
                tint(TEXT, 120); g.drawRoundRect(x - 12, y - 11, 24, 22, 6, 6);
            }
            label(x + 58, y - 1, names[i], 16, TEXT, false);
        }
    }
}
