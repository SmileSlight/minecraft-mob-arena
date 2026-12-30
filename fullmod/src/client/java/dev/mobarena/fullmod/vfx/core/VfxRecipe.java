package dev.mobarena.fullmod.vfx.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.mobarena.fullmod.vfx.math.Easing;
import dev.mobarena.fullmod.vfx.math.FloatCurve;
import dev.mobarena.fullmod.vfx.mesh.VfxMesh;
import dev.mobarena.fullmod.vfx.mesh.VfxSurface;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Immutable after loading. Only world dimensions and event durations are supplied by gameplay. */
public final class VfxRecipe {
    public record Bindings(float radius, float length, float duration, float angle, float hole) {
        public Bindings(float radius, float length, float duration) {
            this(radius, length, duration, 360f, 0.55f);
        }

        public float value(String text) {
            if (text == null || text.isEmpty()) return 0f;
            String s = text.trim();
            if (s.startsWith("-")) return -value(s.substring(1));
            int star = s.indexOf('*');
            if (star > 0) {
                return value(s.substring(0, star)) * value(s.substring(star + 1));
            }
            float v = switch (s) {
                case "$radius" -> radius;
                case "$length" -> length;
                case "$duration" -> duration;
                case "$angle" -> angle > 0 ? angle : 360f;
                case "$hole" -> hole > 0 && hole < 1 ? hole : 0.55f;
                case "$tile" -> Math.max(1.0f, length / Math.max(0.75f, 2.0f * Math.max(0.25f, radius)));
                default -> Float.parseFloat(s);
            };
            if (!Float.isFinite(v)) throw new IllegalArgumentException("Unbound VFX parameter " + text);
            return v;
        }

        Vec3 vector(String[] xyz) {
            return new Vec3(value(xyz[0]), value(xyz[1]), value(xyz[2]));
        }
    }

    public record RouteSpec(String effect, String mode, float size) {}
    public record CastSpec(String effect, String anchor, float radius, float length, float duration) {}

    private static final Pattern TEXTURE = Pattern.compile("vfx/(slashes|rings|noises|beams|sparks|decals)/[a-z0-9_]+");
    private record Palette(String shadow, String body, String highlight, float threshold) {
        private static int rgb(String hex) {
            if (!hex.matches("#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException(hex);
            return Integer.parseInt(hex.substring(1), 16);
        }
        VfxRamp compile() { return new VfxRamp(rgb(shadow), rgb(body), rgb(highlight), threshold); }
    }

    private record File(int version, Map<String, Palette> ramps, Map<String, JsonArray> curves,
                        Map<String, Float> timings, Map<String, RouteSpec> routes,
                        Map<String, CastSpec> casts, Map<String, List<Layer>> effects) {}

    private static final class Layer {
        String mesh, ramp, mainTex, noiseTex, duration, opacity, dissolve, turn, motion;
        String angle, hole;
        VfxBlendMode blend = VfxBlendMode.ALPHA_BLEND;
        String[] scale = {"1","1","1"}, offset = {"0","0","0"}, delta = {"0","0","0"};
        String[] growth = new String[3];
        float[] uv, rotation = new float[3], scroll = new float[4], fade = {0,0};
        JsonArray tile;
        boolean transpose, billboard, invert;
        float radialFade, rimWidth = 1, cameraPull;
        float delay, arc, softness = .12f;
        float spin = 0f, gain = 1f, hdr = 1f, erodeRim = 0f;
        Burst burst;
        transient VfxMesh surface;
        transient boolean dynamicRadial;
        transient Identifier main, noise;
        transient VfxRamp palette;

        void prepare(Map<String,VfxRamp> ramps) {
            main = texture(mainTex);
            noise = texture(noiseTex);
            if (!noiseTex.startsWith("vfx/noises/")) throw new IllegalArgumentException(noiseTex);
            palette = Objects.requireNonNull(ramps.get(ramp), ramp);
            dynamicRadial = ("cone".equals(mesh) || "sector".equals(mesh) || "ring".equals(mesh))
                    && (angle == null || angle.contains("$") || hole == null || hole.contains("$"));
            float initAngle = angle != null && !angle.contains("$") ? Float.parseFloat(angle) : 85f;
            float initHole = hole != null && !hole.contains("$") ? Float.parseFloat(hole)
                    : ("ring".equals(mesh) ? 0.55f : 0f);
            surface = VfxSurface.of(mesh, initAngle, initHole, uv, transpose, rimWidth);
            if (cameraPull != 0 && (!billboard || !(cameraPull > 0 && cameraPull <= 1)))
                throw new IllegalArgumentException("Camera pull is only supported on small hit billboards");
            if (burst != null && (burst.count < 1 || burst.count > 24))
                throw new IllegalArgumentException("Invalid burst count");
            if (gain < 0f || gain > 2f) throw new IllegalArgumentException("Invalid mask gain " + gain);
        }

        float tileValue(int index, Bindings args) {
            if (tile == null || index >= tile.size()) return 1f;
            JsonElement el = tile.get(index);
            return el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()
                    ? el.getAsFloat() : args.value(el.getAsString());
        }

        VfxMesh resolveSurface(Bindings args) {
            if (!dynamicRadial) return surface;
            float a = angle == null ? args.angle() : args.value(angle);
            float h = hole == null ? ("ring".equals(mesh) ? args.hole() : 0f) : args.value(hole);
            return VfxSurface.of(mesh, a, h, uv, transpose, rimWidth);
        }

        private static Identifier texture(String key) {
            if (!TEXTURE.matcher(key).matches()) throw new IllegalArgumentException("Invalid VFX texture " + key);
            return Identifier.fromNamespaceAndPath("mobarena", "textures/" + key + ".png");
        }
    }
    private record Burst(int count, String reach, float fraction, float spread) {}

    private final Map<String, List<Layer>> effects;
    private final Map<String, Float> timings;
    private final Map<String, RouteSpec> routes;
    private final Map<String, CastSpec> casts;
    private final Map<String, VfxRamp> compiledRamps;
    private final Map<String, FloatCurve.Key[]> curves = new LinkedHashMap<>();

    public static VfxRecipe load(InputStream input) throws IOException {
        try (var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            return new VfxRecipe(new Gson().fromJson(reader, File.class));
        }
    }

    private VfxRecipe(File file) {
        if (file.version != 1 && file.version != 2)
            throw new IllegalArgumentException("Unsupported VFX format " + file.version);
        effects = Objects.requireNonNull(file.effects, "effects");
        timings = file.timings == null ? Map.of() : Map.copyOf(file.timings);
        routes = file.routes == null ? Map.of() : Map.copyOf(file.routes);
        casts = file.casts == null ? Map.of() : Map.copyOf(file.casts);
        Map<String,VfxRamp> colors = new LinkedHashMap<>();
        file.ramps.forEach((name, value) -> colors.put(name, value.compile()));
        compiledRamps = Map.copyOf(colors);
        file.curves.forEach((name, keys) -> {
            FloatCurve.Key[] out = new FloatCurve.Key[keys.size()];
            float previous = -1;
            for (int i = 0; i < keys.size(); i++) {
                JsonArray k = keys.get(i).getAsJsonArray();
                float time = k.get(0).getAsFloat(), value = k.get(1).getAsFloat();
                Easing curve = k.size() > 2 ? easing(k.get(2)) : Easing.SMOOTHSTEP;
                if (!(time > previous && time >= 0 && time <= 1 && Float.isFinite(value)))
                    throw new IllegalArgumentException("Invalid keyframe in " + name);
                out[i] = FloatCurve.key(time, value, curve);
                previous = time;
            }
            if (out.length == 0) throw new IllegalArgumentException("Empty VFX curve " + name);
            curves.put(name, out);
        });
        effects.forEach((id, rows) -> {
            rows.forEach(r -> r.prepare(colors));
            // Resolve every dependency up front, even for rarely reached finishers.
            if (layers(id, new Bindings(1,1,1,85,0.55f)).isEmpty()) throw new IllegalArgumentException("Empty effect " + id);
        });
        routes.forEach((ev, spec) -> {
            if (!effects.containsKey(spec.effect()))
                throw new IllegalArgumentException("Route " + ev + " references missing effect " + spec.effect());
        });
        casts.forEach((sk, spec) -> {
            if (!effects.containsKey(spec.effect()))
                throw new IllegalArgumentException("Cast " + sk + " references missing effect " + spec.effect());
        });
    }

    private static Easing easing(JsonElement key) {
        return switch (key.getAsString()) {
            case "easeOutExpo" -> Easing.EASE_OUT_EXPO;
            case "easeInCubic" -> Easing.EASE_IN_CUBIC;
            case "easeOutCubic" -> Easing.EASE_OUT_CUBIC;
            case "easeInQuad" -> Easing.EASE_IN_QUAD;
            case "easeOutQuad" -> Easing.EASE_OUT_QUAD;
            case "easeInOutCubic" -> Easing.EASE_IN_OUT_CUBIC;
            case "smoothstep" -> Easing.SMOOTHSTEP;
            default -> throw new IllegalArgumentException("Expected eased VFX curve, got " + key);
        };
    }

    private FloatCurve curve(String name, float amplitude) {
        if (name == null) return FloatCurve.constant(amplitude);
        var values = Objects.requireNonNull(curves.get(name), name);
        if (amplitude == 1) return FloatCurve.of(values);
        FloatCurve.Key[] scaled = new FloatCurve.Key[values.length];
        for (int i = 0; i < scaled.length; i++) {
            var k = values[i];
            scaled[i] = FloatCurve.key(k.time(), k.value() * amplitude, k.easing());
        }
        return FloatCurve.of(scaled);
    }

    public boolean hasEffect(String id) { return id != null && effects.containsKey(id); }
    public Map<String, RouteSpec> routes() { return routes; }
    public Map<String, CastSpec> casts() { return casts; }
    public CastSpec cast(String skill) { return casts.get(skill); }
    public Map<String, VfxRamp> ramps() { return compiledRamps; }
    public java.util.Set<String> effectIds() { return effects.keySet(); }

    public float seconds(String key) {
        Float s = timings.get(key);
        if (s == null || !Float.isFinite(s) || s <= 0) throw new IllegalArgumentException(key);
        return s;
    }

    public float secondsOrDefault(String key, float fallback) {
        Float s = timings.get(key);
        return (s != null && Float.isFinite(s) && s > 0) ? s : fallback;
    }

    public List<VfxLayer> layers(String id, Bindings args) {
        List<VfxLayer> result = new ArrayList<>();
        for (Layer row : Objects.requireNonNull(effects.get(id), id)) {
            float duration = args.value(row.duration);
            if (duration <= 0) throw new IllegalArgumentException("Invalid duration in " + id);
            Vec3 offset = args.vector(row.offset);
            FloatCurve x = curve(row.growth[0], args.value(row.scale[0]));
            FloatCurve y = curve(row.growth[1], args.value(row.scale[1]));
            FloatCurve z = curve(row.growth[2], args.value(row.scale[2]));
            VfxLayer.Builder b = VfxLayer.builder(row.resolveSurface(args))
                    .blend(row.blend).mainTexture(row.main).noiseTexture(row.noise)
                    .timing(row.delay, duration).billboard(row.billboard).cameraPull(row.cameraPull)
                    .offset(offset.x, offset.y, offset.z).scaleCurves(x,y,z)
                    .rotationDeg(row.rotation[0], row.rotation[1], row.rotation[2])
                    .invertMask(row.invert).radialSoftEdge(row.radialFade)
                    .maskGain(row.gain).hdr(row.hdr).spinDegPerSec(row.spin)
                    .ramp(row.palette).opacity(curve(row.opacity, 1)).erodeRimGlow(row.erodeRim)
                    .dissolve(curve(row.dissolve, row.dissolve == null ? 0 : 1)).dissolveSoftness(row.softness)
                    .uvTiling(row.tileValue(0, args), row.tileValue(1, args))
                    .edgeFade(row.fade[0],row.fade[1])
                    .uvScroll(row.scroll[0],row.scroll[1],row.scroll[2],row.scroll[3]);
            if (row.turn != null) b.turn(curve(row.turn,1));
            if (row.motion != null) b.motion(args.vector(row.delta), curve(row.motion,1), row.arc);
            if (row.burst == null) result.add(b.build());
            else {
                var burst = row.burst;
                float reach = args.value(burst.reach) * burst.fraction;
                for (int i = 0; i < burst.count; i++) {
                    double yaw = row.rotation[1] + burst.spread * ((i + .5) / burst.count - .5) + 5 * Math.sin(i*5);
                    double radians = Math.toRadians(yaw);
                    double distance = reach * (.82 + .18 * Math.cos(i * 2.3));
                    Vec3 delta = new Vec3(Math.sin(radians) * distance, 0, Math.cos(radians) * distance);
                    result.add(b.rotationDeg(row.rotation[0], yaw, row.rotation[2])
                            .motion(delta, curve(row.motion,1), row.arc * (.7f + .15f * (i%3))).build());
                }
            }
        }
        return List.copyOf(result);
    }
}
