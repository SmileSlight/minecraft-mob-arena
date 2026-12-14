package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** North-up overview. The terrain is static, while all unit positions come from the viewer's snapshot. */
final class MatchMiniMap {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("mobarena", "dynamic/match_map");
    private static final int SIZE = MatchMap.HALF;
    private static final int BLUE = 0xff66cdff, RED = 0xffff736c, SELF = 0xffcfff8b;
    private final int[] terrain = new int[SIZE * SIZE];
    private final List<Marker> points = new ArrayList<>();
    private final List<Marker> heroes = new ArrayList<>();
    private DynamicTexture texture;
    private MatchMap map;
    private boolean dirty;

    private record Marker(String kind, String name, double x, double z, int color, double health, String uuid) {}

    void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture = null;
        map = null;
        points.clear();
        heroes.clear();
    }

    void update(JsonObject state) {
        int cx = (int)ClientRoster.number(state, "centerX", 0);
        int cz = (int)ClientRoster.number(state, "centerZ", 0);
        if (map == null || map.centerX() != cx || map.centerZ() != cz) {
            map = new MatchMap(cx, (int)ClientRoster.number(state, "groundY", 0), cz);
            for (int row = 0; row < SIZE; row++) {
                for (int col = 0; col < SIZE; col++) {
                    Vec3 pos = map.at(2 * col + 1 - SIZE, 2 * row + 1 - SIZE);
                    terrain[row * SIZE + col] = terrainColor(pos);
                }
            }
        }
        dirty = true;
        points.clear();
        heroes.clear();
        String self = ClientRoster.string(state, "self", "");
        var data = ClientRoster.object(state, "units").getAsJsonArray("points");
        if (data == null) return;
        for (var entry : data) {
            if (!entry.isJsonObject()) continue;
            var point = entry.getAsJsonObject();
            String kind = ClientRoster.string(point, "k", "");
            double x = ClientRoster.number(point, "x", Double.NaN);
            double z = ClientRoster.number(point, "z", Double.NaN);
            if (!Double.isFinite(x) || !Double.isFinite(z)) continue;
            int side = (int)ClientRoster.number(point, "side", -1);
            int color = side == 0 ? BLUE : side == 1 ? RED : 0xfff4d894;
            boolean player = kind.equals("hero");
            if (player && self.equals(ClientRoster.string(point, "uuid", ""))) continue;
            String name = switch (kind) {
                case "hero" -> ClientRoster.name(ClientRoster.string(point, "hero", ""));
                case "nexus" -> "基地核心";
                case "inhibitor" -> "兵营水晶";
                case "tower" -> "防御塔";
                case "minion" -> "小兵";
                case "dragon" -> "小龙";
                case "baron" -> "大龙";
                case "scuttle" -> "河蟹";
                case "red" -> "红印野怪";
                case "blue" -> "蓝印野怪";
                default -> "野怪";
            };
            (player ? heroes : points).add(new Marker(kind, name, x, z, color,
                    ClientRoster.number(point, "hp", 1), ClientRoster.string(point, "uuid", "")));
        }
    }

    private int terrainColor(Vec3 pos) {
        if (map.wall(pos)) return 0xff10232f;
        if (map.brush(pos)) return 0xff599564;
        double path = map.distanceToLane(pos.x, pos.z);
        if (path <= 3.5) return 0xffb6a37b;
        if (path <= 4.8) return 0xff756950;
        if (Math.abs(pos.x - map.centerX() - pos.z + map.centerZ()) <= 10) return 0xff357f99;
        if (pos.distanceToSqr(map.nexus(0)) < 700) return 0xff355b7e;
        if (pos.distanceToSqr(map.nexus(1)) < 700) return 0xff87545a;
        return 0xff2a594e;
    }

    private void redraw() {
        if (texture == null || texture.getPixels() == null) {
            texture = new DynamicTexture("mobarena match map", SIZE, SIZE, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
            dirty = true;
        }
        if (!dirty) return;
        var pixels = texture.getPixels();
        if (pixels == null) return;
        for (int row = 0; row < SIZE; row += 2) {
            for (int col = 0; col < SIZE; col += 2) {
                boolean seen = MatchFog.visible(map.centerX() + col * 2 + 2 - SIZE, map.centerZ() + row * 2 + 2 - SIZE);
                for (int dy = 0; dy < 2; dy++) {
                    for (int dx = 0; dx < 2; dx++) {
                        int base = terrain[(row + dy) * SIZE + col + dx];
                        int color = seen ? base : 0xff000000 | ((base & 0xfefefe) >>> 1);
                        pixels.setPixel(col + dx, row + dy, color);
                    }
                }
            }
        }
        texture.upload();
        dirty = false;
    }

    String draw(GuiGraphics g, int x, int y, int size, int mx, int my) {
        if (map == null) return null;
        redraw();
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xff07121b);
        g.renderOutline(x - 1, y - 1, size + 2, size + 2, 0xffaa9469);
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, size, size, SIZE, SIZE, SIZE, SIZE);
        String hover = null;
        for (var marker : points) {
            int px = screen(x, size, marker.x(), map.centerX()), py = screen(y, size, marker.z(), map.centerZ());
            int radius = switch (marker.kind()) {
                case "nexus" -> 3;
                case "inhibitor", "dragon", "baron" -> 2;
                case "minion" -> 0;
                default -> 1;
            };
            int color = switch (marker.kind()) {
                case "red" -> 0xfff59357;
                case "blue" -> 0xff86b7fa;
                case "baron" -> 0xffde98ff;
                case "dragon" -> 0xffffc168;
                default -> marker.color();
            };
            if (radius > 0) g.fill(px - radius - 1, py - radius - 1, px + radius + 2, py + radius + 2, 0xff11191d);
            g.fill(px - radius, py - radius, px + radius + 1, py + radius + 1, color);
            if (Math.abs(mx - px) <= 3 && Math.abs(my - py) <= 3) hover = label(marker);
        }
        for (var ward : MatchFog.wards()) {
            int px = screen(x, size, ward.x(), map.centerX()), py = screen(y, size, ward.z(), map.centerZ());
            int color = ward.disabled() ? 0xff7d8587 : ward.ally() ? 0xffa9fbc5 : RED;
            g.renderOutline(px - 2, py - 2, 5, 5, color);
            if (ward.control()) g.fill(px, py, px + 1, py + 1, 0xffffa8c2);
            if (Math.abs(mx - px) <= 3 && Math.abs(my - py) <= 3) {
                hover = (ward.ally() ? "己方" : "敌方") + (ward.control() ? "探隐守卫" : "侦察守卫")
                        + (ward.disabled() ? " · 已压制" : ward.seconds() > 0 ? " · " + ward.seconds() + " 秒" : "");
            }
        }
        for (var marker : heroes) {
            int px = screen(x, size, marker.x(), map.centerX()), py = screen(y, size, marker.z(), map.centerZ());
            hero(g, px, py, marker.color());
            if (Math.abs(mx - px) <= 4 && Math.abs(my - py) <= 4) {
                int key = MobaCamera.observing() ? MatchObservation.shortcut(marker.uuid()) : 0;
                hover = key > 0 ? label(marker) + "  ·  点击或按 " + key + " 跟随" : label(marker);
            }
        }
        var me = Minecraft.getInstance().player;
        if (MobaCamera.observing()) {
            // The server-side spectator body is only a chunk anchor. Mark the lens, not that body.
            var center = MatchObservation.center();
            if (center != null && map.inside(center)) {
                double halfHeight = MobaCamera.distance() * Math.tan(Math.toRadians(MobaCamera.fov() * .5));
                // Both side cameras look along X. The map stays north-up.
                double halfX = halfHeight / Math.sin(Math.toRadians(MobaCamera.pitch()));
                double halfZ = halfHeight * g.guiWidth() / Math.max(1, g.guiHeight());
                int left = screen(x, size, center.x - halfX, map.centerX());
                int top = screen(y, size, center.z - halfZ, map.centerZ());
                int right = screen(x, size, center.x + halfX, map.centerX());
                int bottom = screen(y, size, center.z + halfZ, map.centerZ());
                g.renderOutline(left, top, right - left + 1, bottom - top + 1, 0xfffce9ad);
            }
        } else if (me != null && map.inside(me.position())) {
            int px = screen(x, size, me.getX(), map.centerX()), py = screen(y, size, me.getZ(), map.centerZ());
            hero(g, px, py, SELF);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xffffffff);
        }
        return hover;
    }

    private static int screen(int origin, int size, double value, int center) {
        return origin + Math.clamp((int)Math.round((value - center - .5 + SIZE) * (size - 1) / (2 * SIZE)), 0, size - 1);
    }

    private static String label(Marker point) {
        return point.name() + " " + Math.round(100 * Math.clamp(point.health(), 0, 1)) + "%";
    }

    private static void hero(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 3, y - 2, x + 4, y + 3, 0xff0a1219);
        g.fill(x - 2, y - 3, x + 3, y + 4, 0xff0a1219);
        g.fill(x - 2, y - 1, x + 3, y + 2, color);
        g.fill(x - 1, y - 2, x + 2, y + 3, color);
    }
}
