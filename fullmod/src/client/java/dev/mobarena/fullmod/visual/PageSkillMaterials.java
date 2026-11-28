package dev.mobarena.fullmod.visual;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientRoster;
import java.util.IdentityHashMap;
import net.minecraft.world.phys.Vec3;

/** UV tag layout shared with skill_surface.fsh. The regular effect and honey needle UVs stay below 40. */
final class PageSkillMaterials {
    private static final int PHYSICAL = 40;
    private static final int PERIMETER = 60;
    private static final int SHADOW = 62;
    private static final int GROUND = 64;
    private static final IdentityHashMap<JsonObject, Palette> PALETTES = new IdentityHashMap<>();

    private record Palette(int attack, int control, int benefit) {}

    private PageSkillMaterials() {}

    private static int color(JsonObject style, String role) {
        String hex = ClientRoster.string(style, role, "");
        if (hex.length() != 7 || hex.charAt(0) != '#') return -1;
        try {
            return Integer.parseInt(hex, 1, hex.length(), 16);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static int roleColor(JsonObject style, String role, int fallbackRgb) {
        if (style == null || style.isEmpty() || role == null || role.isEmpty()) return fallbackRgb & 0xffffff;
        Palette palette = PALETTES.get(style);
        if (palette == null) {
            // Each catalog snapshot shares one immutable groundFx object per skill.
            if (PALETTES.size() >= 256) PALETTES.clear();
            palette = new Palette(color(style, "attack"), color(style, "control"), color(style, "benefit"));
            PALETTES.put(style, palette);
        }
        int chosen = switch (role) {
            case "attack" -> palette.attack();
            case "control" -> palette.control();
            case "benefit" -> palette.benefit();
            default -> -1;
        };
        return chosen >= 0 ? chosen : fallbackRgb & 0xffffff;
    }

    static void surface(GpuSkillFx.Geometry out, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int material,
                        JsonObject style, String role) {
        if (out.quads.size() >= out.limit) return;
        if (style == null || style.isEmpty()) {
            out.surface(a, b, c, d, color, material);
            return;
        }
        if ((material == 2 || material == 4) && role != null && !role.isEmpty()) {
            int roleRgb = roleColor(style, role, color);
            if (roleRgb != (color & 0xffffff)) color = tintLight(color, roleRgb);
        }
        float v = PHYSICAL + 2 * Math.clamp(material, 0, 4);
        out.quads.add(new GpuSkillFx.Quad(out.vertex(a, 0, v, color), out.vertex(b, 1, v, color),
                out.vertex(c, 1, v + 1, color), out.vertex(d, 0, v + 1, color)));
    }

    private static int tintLight(int argb, int roleRgb) {
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
        // Retain the compiled face relief even on lights assigned a semantic hue.
        int peak = Math.max(r, Math.max(g, b));
        int rolePeak = Math.max(roleRgb >> 16, Math.max(roleRgb >> 8 & 255, roleRgb & 255));
        if (rolePeak == 0) return argb;
        int outR = (r + 2 * (roleRgb >> 16) * peak / rolePeak) / 3;
        int outG = (g + 2 * (roleRgb >> 8 & 255) * peak / rolePeak) / 3;
        int outB = (b + 2 * (roleRgb & 255) * peak / rolePeak) / 3;
        return argb & 0xff000000 | outR << 16 | outG << 8 | outB;
    }

    static boolean writesDepth(GpuSkillFx.Quad quad) {
        return opaque(quad.a()) && opaque(quad.b()) && opaque(quad.c()) && opaque(quad.d());
    }

    private static boolean opaque(GpuSkillFx.Vertex vertex) {
        return vertex.v() >= PHYSICAL && vertex.v() <= PHYSICAL + 1 && vertex.color() >>> 24 >= 240;
    }

    static int groundTag(String pattern, boolean warning) {
        int index = switch (pattern) {
            case "hex" -> 1;
            case "fracture" -> 2;
            case "weave" -> 3;
            case "current" -> 4;
            case "ember" -> 5;
            default -> 0;
        };
        return GROUND + 4 * index + (warning ? 2 : 0);
    }

    static GpuSkillFx.Vertex groundVertex(GpuSkillFx.Geometry out, Vec3 point, float u, float v,
                                         int color, int tag, double progress) {
        // A two-unit stride leaves a full UV of guard space after each progress value.
        int phase = (int)Math.round(Math.clamp(progress, 0, 1) * 255);
        return out.vertex(point, phase * 2 + Math.clamp(u, 0f, 1f), tag + Math.clamp(v, 0f, 1f), color);
    }

    static GpuSkillFx.Vertex edgeVertex(GpuSkillFx.Geometry out, Vec3 point, float across, int color) {
        return out.vertex(point, Math.clamp(across, 0f, 1f), PERIMETER, color);
    }

    static GpuSkillFx.Vertex shadowVertex(GpuSkillFx.Geometry out, Vec3 point, float u, float v, int color) {
        return out.vertex(point, Math.clamp(u, 0f, 1f), SHADOW + Math.clamp(v, 0f, 1f), color);
    }
}
