package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Lobby schematic uses the same lane paths, camps and buildings as the playable map. */
final class MatchPreview {
    private static final MatchMap MAP = new MatchMap(0, 0, 0);
    private static final int WATER = 0xff266375;
    private static final int STONE = 0xff8b8666;
    private static final int PATH = 0xffc0ad7c;
    private static final int[] SIDES = {0xff61ccff, 0xffff8077};

    private MatchPreview() {}

    static void draw(GuiGraphics g, int x, int y, int size, String lane) {
        int span = 2 * MatchMap.HALF;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale((float)size / span, (float)size / span);
        g.fillGradient(0, 0, span, span, 0xff14372f, 0xff172b30);
        g.pose().translate(MatchMap.HALF, MatchMap.HALF);
        for (var bush : MAP.brushes()) {
            var at = bush.center();
            g.fill((int)(at.x() - bush.radiusX()), (int)(at.z() - bush.radiusZ()),
                    (int)(at.x() + bush.radiusX()), (int)(at.z() + bush.radiusZ()), 0xff34604a);
        }
        int reach = MatchMap.HALF - 7;
        Vec3 north = new Vec3(-reach, 0, -reach);
        Vec3 south = new Vec3(reach, 0, reach);
        stroke(g, north, south, 16, WATER);
        stroke(g, north, south, 2, 0xff457c82);
        for (int path = 0; path < 3; path++) {
            boolean chosen = switch (path) {
                case 0 -> lane.equals("top");
                case 1 -> lane.equals("mid");
                default -> lane.equals("bot") || lane.equals("support");
            };
            List<Vec3> points = MAP.lane(path);
            for (int i = 1; i < points.size(); i++) {
                Vec3 start = points.get(i - 1), end = points.get(i);
                stroke(g, start, end, 9, STONE);
                stroke(g, start, end, 4, chosen ? 0xffffec91 : PATH);
            }
        }
        for (var camp : MAP.camps()) {
            int color = switch (camp.kind()) {
                case "baron" -> 0xffca96ff;
                case "dragon" -> 0xfff7bc5b;
                case "scuttle" -> 0xff7be1ca;
                case "blue" -> 0xff6baeff;
                case "red" -> 0xffff8077;
                default -> lane.equals("jungle") ? 0xffffec91 : 0xff6c9580;
            };
            boolean objective = camp.kind().equals("baron") || camp.kind().equals("dragon");
            marker(g, camp.pos(), objective ? 5 : 2, color);
        }
        for (int side = 0; side < 2; side++) {
            int color = SIDES[side];
            for (int path = 0; path < 3; path++) {
                for (int tier = 0; tier < 3; tier++) marker(g, MAP.tower(side, path, tier), 3, color);
                marker(g, MAP.inhibitor(side, path), 3, color);
            }
            for (int i = 0; i < 2; i++) marker(g, MAP.baseTower(side, i), 2, color);
            marker(g, MAP.nexus(side), 6, color);
            marker(g, MAP.fountain(side), 3, 0xffd7fff8);
        }
        g.pose().popMatrix();
        g.renderOutline(x, y, size, size, 0xff58736a);
    }

    private static void marker(GuiGraphics g, Vec3 point, int radius, int color) {
        int x = (int)Math.round(point.x()), y = (int)Math.round(point.z());
        g.fill(x - radius - 1, y - radius - 1, x + radius + 1, y + radius + 1, 0xff102128);
        g.fill(x - radius, y - radius, x + radius, y + radius, color);
    }

    private static void stroke(GuiGraphics g, Vec3 from, Vec3 to, int size, int color) {
        double dx = to.x() - from.x(), dz = to.z() - from.z();
        g.pose().pushMatrix();
        g.pose().translate((float)from.x(), (float)from.z());
        g.pose().rotate((float)Math.atan2(dz, dx));
        int length = (int)Math.ceil(Math.hypot(dx, dz));
        g.fill(-1, -size / 2, length + 1, (size + 1) / 2, color);
        g.pose().popMatrix();
    }
}
