package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.MatchMap;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** The preview and the selected lane use exactly the block centres and waypoints of the match. */
enum MatchPreview {
    RIFT("rift", "裂晶峡谷", "三路推塔", 0xff79e7ca),
    ABYSS("abyss", "春日深渊", "单路大乱斗", 0xffffbbd1);

    static final List<MatchPreview> OPTIONS = List.of(RIFT, ABYSS);
    static final int BLUE = 0xff59d4ff, RED = 0xffff7774, BARON = 0xffca96ff, DRAGON = 0xffffbe50;
    // Local preference only. A joined room always uses its authoritative map.
    static MatchPreview preferred = RIFT;

    final String key, title, mode;
    final int accent;
    private final Identifier texture;
    private MatchMap geometry;

    MatchPreview(String key, String title, String mode, int accent) {
        this.key = key;
        this.title = title;
        this.mode = mode;
        this.accent = accent;
        texture = Identifier.fromNamespaceAndPath("mobarena", "textures/gui/maps/" + key + ".png");
    }

    static MatchPreview read(JsonObject snapshot) {
        return ABYSS.key.equals(ClientRoster.string(snapshot, "mapId", "")) ? ABYSS : RIFT;
    }

    boolean singleLane() { return this == ABYSS; }

    String displayName(JsonObject snapshot) {
        String name = ClientRoster.string(snapshot, "mapName", "");
        return name.isBlank() ? title : name;
    }

    String defaultLaneFilter(String assigned) {
        return singleLane() || "auto".equals(assigned) ? "" : assigned;
    }

    private MatchMap geometry() {
        if (geometry == null) geometry = new MatchMap(0, 0, 0, key);
        return geometry;
    }

    void thumbnail(GuiGraphics g, int x, int y, int size) {
        g.fill(x, y, x + size, y + size, 0xff081522);
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0, 0, size, size, 1024, 1024, 1024, 1024);
    }

    void draw(GuiGraphics g, int x, int y, int size, String highlight) {
        if (size <= 0) return;
        g.renderOutline(x - 2, y - 2, size + 4, size + 4, 0xff8b805d);
        thumbnail(g, x, y, size);
        var map = geometry();
        boolean jungle = "jungle".equals(highlight) && !singleLane();
        int selected = switch (highlight) {
            case "top" -> 0;
            case "mid" -> 1;
            case "bot", "support" -> 2;
            default -> -1;
        };
        if (selected >= 0 || jungle) g.fill(x, y, x + size, y + size, 0x4d041020);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        for (int lane : map.activeLanes()) {
            if (jungle || selected >= 0 && selected != lane) continue;
            boolean bright = selected == lane;
            var route = map.lane(lane);
            stroke(g, route, size, bright ? 4f : 3f, 0x84061729);
            stroke(g, route, size, bright ? 2.3f : 1.25f, bright ? 0xffffe491 : 0xc0fceacc);
            if (bright) for (int side = 0; side < 2; side++) {
                for (int tier = 0; tier < map.laneTowerCount(); tier++)
                    marker(g, map.tower(side, lane, tier), size, 2, side == 0 ? BLUE : RED);
            }
        }
        if (selected < 0) for (var camp : map.camps()) {
            int color = switch (camp.kind()) {
                case "dragon" -> DRAGON;
                case "baron" -> BARON;
                default -> jungle ? 0xff96fadb : 0;
            };
            if (color != 0) marker(g, camp.pos(), size, jungle || size < 160 ? 2 : 3, color);
        }
        marker(g, map.nexus(0), size, size < 160 ? 3 : 4, BLUE);
        marker(g, map.nexus(1), size, size < 160 ? 3 : 4, RED);
        g.pose().popMatrix();
    }

    // Use the same north-up projection as the live minimap.
    private static int pixel(double world, int size) {
        return ClientMatchMap.screen(0, size, world, 0);
    }

    private static void marker(GuiGraphics g, Vec3 pos, int size, int r, int color) {
        int x = pixel(pos.x, size), y = pixel(pos.z, size);
        MatchScreen.diamond(g, x, y, r + 1, 0xff081725);
        MatchScreen.diamond(g, x, y, r, color);
        if (r > 2) MatchScreen.diamond(g, x, y, 1, 0xfffff2ce);
    }

    private static void stroke(GuiGraphics g, List<Vec3> points, int size, float width, int color) {
        for (int i = 1; i < points.size(); i++) {
            Vec3 a = points.get(i - 1), b = points.get(i);
            float x = pixel(a.x, size), y = pixel(a.z, size);
            float dx = pixel(b.x, size) - x, dy = pixel(b.z, size) - y;
            float length = (float)Math.hypot(dx, dy);
            if (length < .01f) continue;
            g.pose().pushMatrix();
            g.pose().translate(x, y);
            g.pose().rotate((float)Math.atan2(dy, dx));
            g.pose().translate(-.3f, -width / 2);
            g.pose().scale(length + .6f, width);
            g.fill(0, 0, 1, 1, color);
            g.pose().popMatrix();
        }
    }
}
