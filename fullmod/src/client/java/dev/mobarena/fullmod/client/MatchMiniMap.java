package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mobarena.fullmod.match.CampTiming;
import dev.mobarena.fullmod.match.MatchMap;
import dev.mobarena.fullmod.match.SightMask;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static dev.mobarena.fullmod.client.ClientMatchMap.screen;

/** North-up overview. The terrain is static, while all unit positions come from the viewer's snapshot. */
final class MatchMiniMap {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("mobarena", "dynamic/match_map");
    private static final int SIZE = SightMask.WIDTH;
    static final int MARKER_HOVER = 3;
    private static final int ALLY = 0xff66cdff, ENEMY = 0xffff736c, SELF = 0xff54ef88, NEUTRAL = 0xfff4d894;
    private final int[] terrain = new int[SIZE * SIZE];
    private final int[] hazed = new int[SIZE * SIZE];
    private final List<Marker> points = new ArrayList<>();
    private final List<Marker> heroes = new ArrayList<>();
    private DynamicTexture texture;
    private MatchMap map;
    private int viewerSide = -1;
    private boolean herald;
    private int blueDrakes, redDrakes;
    private Vec3 fallen;
    private String uploadedMask;

    private record Marker(String kind, String name, double x, double z, int color, double health, String uuid) {}

    // The map stays north-up. Only the minimap palette follows the viewer's team.
    static int markerColor(int viewer, int team, boolean self) {
        if (self) return SELF;
        if (team < 0 || team > 1) return NEUTRAL;
        return team == viewer ? ALLY : ENEMY;
    }

    private String relation(int side) { return side == viewerSide ? "己方" : "敌方"; }

    /** Fixed landmarks, even under fog. Dots are outlines, hashes are the emblem, stars are highlights. */
    private record Emblem(String name, int color, String... rows) {}
    private static final Map<String, Emblem> CAMPS = Map.of(
            "blue", new Emblem("潮汐守卫 · 蓝增益", 0xff509aff,
                    "  ...  ", " .#*#. ", ".##*##.", ".#*###.", " .###. ", "  .#.  ", "   .   "),
            "red", new Emblem("赤岩兽 · 红增益", 0xffff633a,
                    "   .   ", "  .#.  ", " .##.. ", ".###*#.", ".##*##.", " .###. ", "  ...  "),
            "wolves", new Emblem("苍狼群", 0xffb5cde4,
                    " .   . ", ".#. .#.", ".#####.", ".#.#.#.", " .###. ", "  .*.  ", "   .   "),
            "gromp", new Emblem("沼泽巨蛙", 0xff9ec958,
                    "       ", " .. .. ", ".*#.#*.", ".#####.", ".#...#.", " .###. ", "  ...  "),
            "krugs", new Emblem("岩甲兽群", 0xffdfab78,
                    "       ", "  ...  ", " .#*#. ", ".####..", ".###.#.", ".###.#.", " ..... "),
            "raptors", new Emblem("翎爪兽群", 0xffff8d87,
                    "  ..   ", " .##.. ", ".##*##.", ".###.. ", ".###.  ", ".##.   ", " ..    "),
            "scuttle", new Emblem("河道巡蟹", 0xff57e7cb,
                    "       ", ".     .", "#. . .#", ".#*#*#.", " .###. ", ".#. .#.", "       "),
            "dragon", new Emblem("小龙 · 风翼龙", 0xffffcd50,
                    "   .*.   ", " . .#. . ", ".###*###.", " .#####. ", "  .###.  ", "   .#.   ", "    .    "),
            "herald", new Emblem("峡谷先锋", 0xffb480f8,
                    "  .   .  ", " .#. .#. ", ".#######.", ".##.*.##.", " .#####. ", " .#...#. ", "  .   .  "),
            "baron", new Emblem("大龙 · 渊脊龙", 0xffd898ff,
                    " .  .  . ", ".#..*..#.", ".#######.", " .#*#*#. ", " .#####. ", "  .###.  ", "   ...   "));

    void clear() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture = null;
        uploadedMask = null;
        map = null;
        viewerSide = -1;
        fallen = null;
        points.clear();
        heroes.clear();
    }

    void update(JsonObject state) {
        MatchMap next = ClientMatchMap.from(state);
        int nextSide = (int) ClientRoster.number(state, "side", -1);
        var units = ClientRoster.object(state, "units");
        boolean nextHerald = units.has("herald");
        blueDrakes = (int) ClientRoster.number(units, "blueDrakes", 0);
        redDrakes = (int) ClientRoster.number(units, "redDrakes", 0);
        if (map != next || nextSide != viewerSide || herald != nextHerald) {
            map = next;
            herald = nextHerald;
            viewerSide = nextSide;
            bake();
            uploadedMask = null;
        }
        points.clear();
        heroes.clear();
        fallen = state.has("deathX") && state.has("deathZ")
                ? new Vec3(ClientRoster.number(state, "deathX", map.centerX()), map.groundY(),
                        ClientRoster.number(state, "deathZ", map.centerZ()))
                : null;
        String self = ClientRoster.string(state, "self", "");
        var landmarks = units.getAsJsonArray("landmarks");
        if (landmarks != null) for (var entry : landmarks) {
            if (!entry.isJsonObject()) continue;
            var point = entry.getAsJsonObject();
            String kind = ClientRoster.string(point, "k", "");
            String label = switch (kind) {
                case "nexus" -> "基地核心";
                case "inhibitor" -> "兵营水晶";
                case "tower" -> "防御塔";
                default -> "";
            };
            double x = ClientRoster.number(point, "x", Double.NaN), z = ClientRoster.number(point, "z", Double.NaN);
            if (label.isEmpty() || !Double.isFinite(x) || !Double.isFinite(z)) continue;
            int team = (int) ClientRoster.number(point, "side", -1);
            points.add(new Marker(kind, relation(team) + label + " · 暂无视野", x, z,
                    markerColor(viewerSide, team, false), Double.NaN, ""));
        }
        var data = units.getAsJsonArray("points");
        if (data == null) return;
        for (var entry : data) {
            if (!entry.isJsonObject()) continue;
            var point = entry.getAsJsonObject();
            String kind = ClientRoster.string(point, "k", "");
            if (ClientRoster.flag(point, "herald"))
                kind = ClientRoster.number(point, "side", -1) < 0 ? "herald" : "siegeHerald";
            if (map.singleLane() && CAMPS.containsKey(kind)) continue;
            double x = ClientRoster.number(point, "x", Double.NaN);
            double z = ClientRoster.number(point, "z", Double.NaN);
            if (!Double.isFinite(x) || !Double.isFinite(z)) continue;
            int side = (int)ClientRoster.number(point, "side", -1);
            int color = markerColor(viewerSide, side, false);
            boolean player = kind.equals("hero");
            if (player && !self.isEmpty() && self.equals(ClientRoster.string(point, "uuid", ""))) continue;
            String name = switch (kind) {
                case "hero" -> ClientRoster.name(ClientRoster.string(point, "hero", ""));
                case "nexus" -> "基地核心";
                case "inhibitor" -> "兵营水晶";
                case "tower" -> "防御塔";
                case "minion" -> "小兵";
                case "siegeHerald" -> "峡谷先锋";
                default -> CAMPS.containsKey(kind) ? CAMPS.get(kind).name() : "野怪";
            };
            if (side >= 0 && side <= 1) name = relation(side) + name;
            (player ? heroes : points).add(new Marker(kind, name, x, z, color,
                    ClientRoster.number(point, "hp", Double.NaN), ClientRoster.string(point, "uuid", "")));
        }
    }

    boolean visible(String kind) {
        for (var point : points) if (kind.equals(point.kind())) return true;
        return false;
    }

    private int terrainColor(Vec3 pos) {
        if (!map.inside(pos)) return 0xff0a1726;
        if (map.wall(pos)) return map.wall(pos.x, pos.z - 1) ? 0xff10232f : 0xff35515a;
        if (map.brush(pos)) return 0xff599564;
        for (int side = 0; side < 2; side++) {
            if (pos.distanceToSqr(map.shop(side)) < 6) return 0xfff7cb73;
            double fountain = pos.distanceToSqr(map.fountain(side));
            if (fountain <= 7 * 7) return fountain < 4 * 4 ? 0xffd7f5ef : markerColor(viewerSide, side, false);
        }
        double path = map.distanceToLane(pos.x, pos.z);
        if (path <= 3.5) return 0xffb6a37b;
        if (path <= 5.25) return 0xff756950;
        if (!map.singleLane() && map.river(pos.x, pos.z))
            return map.distanceToRiver(pos.x, pos.z) < 5 ? 0xff357f99 : 0xff3d6e7b;
        for (int side = 0; side < 2; side++)
            if (pos.distanceToSqr(map.nexus(side)) < 700) return side == viewerSide ? 0xff355b7e : 0xff87545a;
        return 0xff2a594e;
    }

    /** Filter the map art once per room. Preserve playable boundaries, brush and shop contrast. */
    private void bake() {
        var id = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/maps/" + map.key() + ".png");
        boolean loaded = false;
        try (var input = Minecraft.getInstance().getResourceManager().open(id);
             var source = NativeImage.read(NativeImage.Format.RGBA, input);
             var small = new NativeImage(SIZE, SIZE, false)) {
            source.resizeSubRectTo(0, 0, source.getWidth(), source.getHeight(), small);
            System.arraycopy(small.getPixels(), 0, terrain, 0, terrain.length);
            loaded = true;
        } catch (IOException | IllegalArgumentException invalid) {
            // A missing or broken resource pack can still use the logical map below.
            org.slf4j.LoggerFactory.getLogger("MobArena/Minimap").warn("Cannot read {}", id, invalid);
        }
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                int index = row * SIZE + col;
                Vec3 pos = map.at(col - MatchMap.HALF, row - MatchMap.HALF);
                int guide = terrainColor(pos);
                int color = guide;
                if (loaded) {
                    int raw = terrain[index];
                    int art = ARGB.srgbLerp((raw >>> 24) / 255f, 0xff101d2a, raw | 0xff000000);
                    float tint = guide == ALLY || guide == ENEMY ? .82f : map.brush(pos) ? .61f : map.wall(pos) ? .42f : .27f;
                    color = ARGB.srgbLerp(tint, art, guide);
                }
                terrain[index] = color;
                hazed[index] = ARGB.srgbLerp(.35f, color, 0xff10253d);
            }
        }
        // Mark only the fixed spawns. Live camp locations come from the viewer's filtered snapshot.
        for (var site : map.camps()) {
            Emblem art = CAMPS.get(campKind(site.kind()));
            if (art == null) continue;
            int px = screen(0, SIZE, site.pos().x, map.centerX());
            int py = screen(0, SIZE, site.pos().z, map.centerZ());
            for (int iy = 0; iy < art.rows().length; iy++) {
                String row = art.rows()[iy];
                for (int ix = 0; ix < row.length(); ix++) {
                    char pixel = row.charAt(ix);
                    if (pixel == ' ') continue;
                    int dx = px + 2 * ix - row.length(), dy = py + 2 * iy - art.rows().length;
                    int color = pixel == '.' ? 0xff0b1822 : pixel == '*' ? 0xfffff4ce : art.color();
                    for (int y = dy; y < dy + 2; y++) for (int x = dx; x < dx + 2; x++) {
                        int index = SightMask.index(x, y);
                        if (index >= 0) terrain[index] = hazed[index] = color;
                    }
                }
            }
        }
    }

    private void redraw() {
        if (texture == null || texture.getPixels() == null) {
            texture = new DynamicTexture("mobarena match map", SIZE, SIZE, false);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
            uploadedMask = null;
        }
        String mask = MatchFog.mask();
        if (mask.equals(uploadedMask)) return;
        var pixels = texture.getPixels();
        if (pixels == null) return;
        int minX = map.centerX() - MatchMap.HALF, minZ = map.centerZ() - MatchMap.HALF;
        for (int row = 0; row < SIZE; row++) for (int col = 0; col < SIZE; col++) {
            int index = row * SIZE + col;
            boolean seen = MatchFog.visible(minX + col, minZ + row);
            pixels.setPixel(col, row, seen ? terrain[index] : hazed[index]);
        }
        texture.upload();
        uploadedMask = mask;
    }

    String draw(GuiGraphics g, int x, int y, int size, int mx, int my) {
        if (map == null) return null;
        redraw();
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xff07121b);
        g.renderOutline(x - 1, y - 1, size + 2, size + 2, 0xffaa9469);
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y, 0, 0, size, size, SIZE, SIZE, SIZE, SIZE);
        String hover = null;
        boolean overMap = mx >= x && mx < x + size && my >= y && my < y + size;
        if (overMap) {
            int nearest = 1 + Math.max(9, size * size / 550);
            for (int team = 0; team < 2; team++) {
                Vec3 pos = map.fountain(team);
                int dx = screen(x, size, pos.x, map.centerX()) - mx;
                int dy = screen(y, size, pos.z, map.centerZ()) - my;
                if (dx * dx + dy * dy < nearest) hover = relation(team) + "泉水 · 商店";
            }
            for (var site : map.camps()) {
                Emblem art = CAMPS.get(campKind(site.kind()));
                if (art == null) continue;
                int dx = screen(x, size, site.pos().x, map.centerX()) - mx;
                int dy = screen(y, size, site.pos().z, map.centerZ()) - my;
                if (dx * dx + dy * dy >= nearest) continue;
                nearest = dx * dx + dy * dy;
                String region = site.side() < 0 ? "河道" : relation(site.side()) + "野区";
                hover = region + " · " + art.name() + schedule(campKind(site.kind()));
            }
        }
        for (var marker : points) {
            int px = screen(x, size, marker.x(), map.centerX()), py = screen(y, size, marker.z(), map.centerZ());
            // Only viewer-authorized, current snapshot points carry live position and health.
            var camp = CAMPS.get(marker.kind());
            if (camp != null) {
                g.fill(px - 1, py - 1, px + 2, py + 2, 0xff07121b);
                g.fill(px, py, px + 1, py + 1, 0xffffffff);
                if (overMap && Math.abs(mx - px) <= 2 && Math.abs(my - py) <= 2)
                    hover = label(marker) + schedule(marker.kind());
                continue;
            }
            int radius = switch (marker.kind()) {
                case "nexus" -> 3;
                case "inhibitor" -> 2;
                case "minion" -> 0;
                default -> 1;
            };
            if (radius > 0) g.fill(px - radius - 1, py - radius - 1, px + radius + 2, py + radius + 2, 0xff11191d);
            if (Double.isFinite(marker.health()))
                g.fill(px - radius, py - radius, px + radius + 1, py + radius + 1, marker.color());
            else // Fog landmarks retain their public allegiance but cannot imply a live health reading.
                g.renderOutline(px - radius, py - radius, radius * 2 + 1, radius * 2 + 1, marker.color());
            if (Math.abs(mx - px) <= MARKER_HOVER && Math.abs(my - py) <= MARKER_HOVER) hover = label(marker);
        }
        for (var ward : MatchFog.wards()) {
            int px = screen(x, size, ward.x(), map.centerX()), py = screen(y, size, ward.z(), map.centerZ());
            int color = ward.disabled() ? 0xff7d8587 : ward.ally() ? ALLY : ENEMY;
            g.renderOutline(px - 2, py - 2, 5, 5, color);
            if (ward.control()) g.fill(px, py, px + 1, py + 1, 0xffffa8c2);
            if (Math.abs(mx - px) <= MARKER_HOVER && Math.abs(my - py) <= MARKER_HOVER) {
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
        // During respawn the server player's position is a chunk anchor, not a hero.
        if (MobaCamera.observing() && fallen != null && map.inside(fallen)) {
            int px = screen(x, size, fallen.x, map.centerX()), py = screen(y, size, fallen.z, map.centerZ());
            for (int i = -2; i <= 2; i++) {
                g.fill(px + i, py + i, px + i + 1, py + i + 1, SELF);
                g.fill(px - i, py + i, px - i + 1, py + i + 1, SELF);
            }
            if (Math.abs(mx - px) <= 2 && Math.abs(my - py) <= 2) hover = "自己的阵亡位置";
        } else if (!MobaCamera.observing() && me != null && map.inside(me.position())) {
            int px = screen(x, size, me.getX(), map.centerX()), py = screen(y, size, me.getZ(), map.centerZ());
            hero(g, px, py, markerColor(viewerSide, viewerSide, true));
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xffc7ffd8);
        }
        Vec3 destination = MatchWalk.destination();
        if (destination != null && map.inside(destination) && !MobaCamera.observing()) {
            int px = screen(x, size, destination.x, map.centerX());
            int py = screen(y, size, destination.z, map.centerZ());
            int radius = 3 + (int)((System.nanoTime() / 240_000_000L) % 2);
            g.fill(px - 2, py - 2, px + 3, py + 3, 0xff10282b);
            g.fill(px - 1, py - 1, px + 2, py + 2, 0xffb5ffb0);
            g.renderOutline(px - radius, py - radius, radius * 2 + 1, radius * 2 + 1, 0xe09cffa4);
            if (Math.abs(mx - px) <= 3 && Math.abs(my - py) <= 3) hover = CombatPreferences.classic()
                    ? "移动目标 · 右键地面更改目的地" : "移动目标 · 按 WASD、攻击或施法中断";
        }
        var center = MobaCamera.mapCenter();
        // The lens can pan over scenery beyond the walkable bridge; keep its frame on the map.
        if (center != null) {
            double halfHeight = MobaCamera.distance() * Math.tan(Math.toRadians(MobaCamera.fov() * .5));
            // Screen horizontal follows X when facing north, Z when watching from either side.
            double depth = halfHeight / Math.sin(Math.toRadians(MobaCamera.pitch()));
            double breadth = halfHeight * g.guiWidth() / Math.max(1, g.guiHeight());
            double yaw = Math.toRadians(MobaCamera.yaw());
            double halfX = breadth * Math.abs(Math.cos(yaw)) + depth * Math.abs(Math.sin(yaw));
            double halfZ = breadth * Math.abs(Math.sin(yaw)) + depth * Math.abs(Math.cos(yaw));
            int left = screen(x, size, center.x - halfX, map.centerX());
            int top = screen(y, size, center.z - halfZ, map.centerZ());
            int right = screen(x, size, center.x + halfX, map.centerX());
            int bottom = screen(y, size, center.z + halfZ, map.centerZ());
            g.renderOutline(left, top, right - left + 1, bottom - top + 1, 0xdafce9ad);
        }
        return overMap ? hover : null;
    }

    private String campKind(String kind) {
        return herald && kind.equals("baron") ? "herald" : kind;
    }

    private String schedule(String kind) {
        var timing = CampTiming.of(kind);
        String first = "  |  首刷 " + clock(timing.firstSpawn());
        if (kind.equals("herald")) return first + " · " + clock(CampTiming.of("baron").firstSpawn()) + " 大龙接替";
        String spawn = first + " · 清营后 " + clock(timing.respawn()) + " 重生";
        if (!kind.equals("dragon")) return spawn;
        int own = viewerSide == 0 ? blueDrakes : redDrakes;
        int rival = viewerSide == 0 ? redDrakes : blueDrakes;
        return spawn + " · 己方 " + own + " / 敌方 " + rival;
    }

    private static String clock(int seconds) {
        return (seconds < 600 ? "0" : "") + seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private static String label(Marker point) {
        return Double.isFinite(point.health())
                ? point.name() + " " + Math.round(100 * Math.clamp(point.health(), 0, 1)) + "%" : point.name();
    }

    private static void hero(GuiGraphics g, int x, int y, int color) {
        g.fill(x - 3, y - 2, x + 4, y + 3, 0xff0a1219);
        g.fill(x - 2, y - 3, x + 3, y + 4, 0xff0a1219);
        g.fill(x - 2, y - 1, x + 3, y + 2, color);
        g.fill(x - 1, y - 2, x + 2, y + 3, color);
    }
}
