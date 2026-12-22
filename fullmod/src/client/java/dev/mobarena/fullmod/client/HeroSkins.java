package dev.mobarena.fullmod.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.mobarena.fullmod.visual.GpuSkillFx;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Client-side wardrobe. A server selection changes only the rendered materials and cosmetic lights. */
public final class HeroSkins {
    private static final Logger LOG = LoggerFactory.getLogger("MobArena/HeroSkins");
    private static final String DEFAULT = "default";
    private static final Int2ObjectOpenHashMap<String> WEARING = new Int2ObjectOpenHashMap<>();
    private static final Executor PAINTER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("MobArena-skin-painter").daemon(true).factory());
    // One shared texture per visible model/style, regardless of the number of players wearing it.
    private static final long CACHE_BYTES = 64L << 20;
    private static final Map<Key, Loaded> CACHE = new LinkedHashMap<>(32, .75F, true);
    private static final Set<Key> PENDING = new HashSet<>();
    private static final Set<Key> FAILED = new HashSet<>();
    private static volatile int generation;
    private static long allocated;
    private static long nextTrim;
    private static final Identifier SHEEN = Identifier.fromNamespaceAndPath("mobarena", "hero_skin/gold_leaf");
    private static boolean sheenLoaded;

    private record Palette(int natural, int chroma, int epic, int jewel) {}
    private record Key(String style, String skin, boolean portrait) {}
    public record Material(Identifier base, Identifier glow) {}
    private static final class Loaded {
        final Material material;
        final long bytes;
        long used;
        Loaded(Material material, long bytes) {
            this.material = material;
            this.bytes = bytes;
            this.used = System.nanoTime();
        }
    }

    // Materials share the hero's design language, including both halves of a mount and both dragon forms.
    private static final Map<String, Palette> PALETTES = Map.ofEntries(
            Map.entry("skeleton", new Palette(0xdceade, 0xd26365, 0x41cbbb, 0x46e4cf)),
            Map.entry("stray", new Palette(0xb5e6ff, 0xf4a350, 0x779bff, 0x98deff)),
            Map.entry("wither_skeleton", new Palette(0xe9a464, 0x778cfe, 0xff712e, 0xfc473c)),
            Map.entry("spider", new Palette(0xda4956, 0x2bb3a3, 0xf64176, 0xd92141)),
            Map.entry("zombie", new Palette(0xa9c77b, 0x956acf, 0x8edd37, 0xbaf05f)),
            Map.entry("drowned", new Palette(0x51dacf, 0xb65a9f, 0x1be9f8, 0x48e7ea)),
            Map.entry("zombified_piglin", new Palette(0xe5a571, 0x68bbe9, 0xf76254, 0xff7954)),
            Map.entry("enderman", new Palette(0xc376fa, 0x5bead1, 0xb743ff, 0xad6ffd)),
            Map.entry("pillager", new Palette(0xc6855b, 0x538dc5, 0xed635c, 0xff5436)),
            Map.entry("piglin", new Palette(0xf8c971, 0x38b88d, 0xff9931, 0xfa777b)),
            Map.entry("piglin_brute", new Palette(0xe98944, 0x964ddd, 0xfb5c25, 0xf92336)),
            Map.entry("iron_golem", new Palette(0xc7c9bb, 0xd98b72, 0x4fc596, 0x42d38c)),
            Map.entry("mutant_zombie", new Palette(0x9aab57, 0x509ee2, 0xc3ec37, 0x86ca32)),
            Map.entry("warden", new Palette(0x69f0cf, 0xc45756, 0x22e9b4, 0x50edcd)),
            Map.entry("ravager", new Palette(0xa0adb3, 0xd06841, 0x629bff, 0x4799ff)),
            Map.entry("skeleton_horse_rider", new Palette(0x9fcfe4, 0xcf4655, 0x68baff, 0x78e4ff)),
            Map.entry("spider_jockey", new Palette(0xc286f2, 0x4cb99f, 0xa651fe, 0xe283fe)),
            Map.entry("panda", new Palette(0xa7c377, 0xe28b65, 0x73cb53, 0x5ede8e)),
            Map.entry("killer_rabbit", new Palette(0xeea3b3, 0x7e76eb, 0xfb4075, 0xff6882)),
            Map.entry("cave_spider", new Palette(0x68b589, 0xba5078, 0x33df83, 0x2cd599)),
            Map.entry("silverfish", new Palette(0xacaca4, 0x4aaaac, 0xfa994f, 0x21cdc4)),
            Map.entry("bee", new Palette(0xffc844, 0x8f57df, 0xfda62a, 0x52e3de)),
            Map.entry("wither", new Palette(0x9084ba, 0xd5654a, 0x9764fc, 0x9d72f7)),
            Map.entry("ender_dragon", new Palette(0xc385ea, 0x367cae, 0xf35ee8, 0xab3bf1)),
            Map.entry("phantom", new Palette(0x719cd6, 0xdb6979, 0x63aaff, 0x36c3f8)),
            Map.entry("blaze", new Palette(0xff972d, 0x59baeb, 0xfb6526, 0xf4432d)),
            Map.entry("ghast", new Palette(0xe2dada, 0x73c7c6, 0xec6993, 0xf075a6)),
            Map.entry("slime", new Palette(0x9dea72, 0xfe8395, 0x47d955, 0x7bed9a)),
            Map.entry("magma_cube", new Palette(0xfb6b39, 0x5aa1ed, 0xfa581d, 0xec3b29)),
            Map.entry("creeper", new Palette(0x7ccd4d, 0xaf6ab9, 0x8eea2c, 0xa1f05e)),
            Map.entry("charged_creeper", new Palette(0x8cf3ff, 0xe7a05f, 0x4cb8ff, 0x45e9fa)),
            Map.entry("guardian", new Palette(0x48c6a6, 0xee8871, 0x28d1c5, 0x29d4ca)),
            Map.entry("elder_guardian", new Palette(0xa5d0d6, 0xac789c, 0x57baff, 0x6994f5)),
            Map.entry("shulker", new Palette(0xb698e8, 0x62bfad, 0xf07dcb, 0xad6fff)),
            Map.entry("endermite", new Palette(0xe471e1, 0x70c07b, 0x9974fb, 0xfe64c0)),
            Map.entry("breeze", new Palette(0x98e8e9, 0xf39e59, 0x3fa9ed, 0x52ecf2)),
            Map.entry("creaking", new Palette(0xf2a265, 0xa99cdf, 0xd55a29, 0x45d6ba)),
            Map.entry("evoker", new Palette(0x60cdaa, 0xd85e49, 0x46ec8d, 0x2ecda2)),
            Map.entry("vex", new Palette(0xa2daff, 0xefa6b6, 0xeb3c69, 0x4e94fd)),
            Map.entry("illusioner", new Palette(0x9285ec, 0xe0904a, 0x50dcec, 0xbb78fd)),
            Map.entry("witch", new Palette(0xa4d957, 0xed789d, 0x9b55f1, 0x95fb69)),
            Map.entry("bogged", new Palette(0x9abb62, 0xd8793b, 0xb355c2, 0x93d04c)),
            Map.entry("parched", new Palette(0xeac16c, 0x5cb2b7, 0xfb713a, 0xea5437)),
            Map.entry("vindicator", new Palette(0xdc6454, 0x57b0cd, 0xd7284b, 0xaaccf7)),
            Map.entry("husk", new Palette(0xcc8854, 0x59b7a0, 0xd68a28, 0x21cbce)),
            Map.entry("hoglin", new Palette(0xf3a34d, 0x7f91cc, 0xe45229, 0xff8641)),
            Map.entry("zoglin", new Palette(0xc0d363, 0x9c75c0, 0xb02243, 0xafea47)),
            Map.entry("giant", new Palette(0xb5cddf, 0xcd8469, 0x4d8cde, 0x638cff)),
            Map.entry("zombie_villager", new Palette(0x43e6a8, 0xc282db, 0x259885, 0x52ea96)),
            Map.entry("camel_husk", new Palette(0xe4bd75, 0x55a6aa, 0x25d8c5, 0x1dc8bb)),
            Map.entry("zombie_horse", new Palette(0x7dd4b7, 0xea6c5a, 0x8857f4, 0x6bf9c5)),
            Map.entry("zombie_nautilus", new Palette(0x8ad6f2, 0xe47d6c, 0x237be0, 0x32cad6))
    );

    private HeroSkins() {}

    private static String owner(String style) {
        if (style.startsWith(MotionGeometry.PALETTE)) style = style.substring(MotionGeometry.PALETTE.length());
        return switch (style) {
            case "ender_dragon_grounded" -> "ender_dragon";
            case "skeleton_horse_mount" -> "skeleton_horse_rider";
            case "spider_mount" -> "spider_jockey";
            default -> style;
        };
    }

    public static void apply(int entityId, String skin) {
        if ("epic".equals(skin) || "legend".equals(skin) || "chroma".equals(skin)) WEARING.put(entityId, skin);
        else WEARING.remove(entityId);
    }

    public static void clear() {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            client.execute(HeroSkins::clear);
            return;
        }
        WEARING.clear();
        invalidateTextures();
    }

    static void invalidateTextures() {
        generation++;
        HeroSkinPreview.invalidate();
        PENDING.clear();
        FAILED.clear();
        if (sheenLoaded) Minecraft.getInstance().getTextureManager().release(SHEEN);
        sheenLoaded = false;
        for (Loaded loaded : CACHE.values()) release(loaded);
        CACHE.clear();
        allocated = 0;
        nextTrim = 0;
    }

    static String skin(int entity) {
        if (entity < 0) {
            var corpse = CorpseCaptureScope.actor(entity);
            if (corpse != null) entity = corpse.entity();
        }
        return WEARING.getOrDefault(entity, DEFAULT);
    }

    public static boolean legendary(int entity) { return "legend".equals(WEARING.get(entity)); }

    public static boolean enhanced(int entity) {
        String skin = WEARING.get(entity);
        return "epic".equals(skin) || "legend".equals(skin);
    }

    public static int color(String hero, String skin) {
        Palette p = hero == null ? null : PALETTES.get(owner(hero));
        if (p == null) return 0xffd3c39a;
        int rgb = "legend".equals(skin) ? 0xffd178 : "epic".equals(skin) ? p.epic :
                "chroma".equals(skin) ? p.chroma : p.natural;
        return 0xff000000 | rgb;
    }

    /** Preserve input opacity, shadows, white-hot cores and differences in light intensity. */
    public static int effect(int actorId, int color) {
        String skin = WEARING.get(actorId);
        if (skin == null || "chroma".equals(skin)) return color;
        String hero = HeroAppearance.all().get(actorId);
        Palette p = hero == null ? null : PALETTES.get(hero);
        if (p == null) return color;
        int light = light(color);
        boolean gold = "legend".equals(skin);
        int key = gold ? (light < 125 ? p.jewel : 0xffcb56) : p.epic;
        int shade = light < 160 ? mix(0x060b19, key, light * 255 / 160)
                : mix(key, 0xfffbe4, (light - 160) * 255 / 95);
        return color & 0xff000000 | mix(color, shade, gold ? 186 : 151);
    }

    public static void preview(GuiGraphics gui, String hero, String skin, int x, int y, int width, int height) {
        if (hero == null || !PALETTES.containsKey(hero) || width < 1 || height < 1) return;
        if (HeroSkinPreview.draw(gui, hero, skin, x, y, width, height)) return;
        int size = Math.min(width, height);
        gui.blit(RenderPipelines.GUI_TEXTURED, portrait(hero, skin), x + (width - size) / 2,
                y + (height - size) / 2, 0, 0, size, size, 192, 192, 192, 192);
    }

    static Identifier portrait(String style, String skin) {
        return resolve(style, skin, true).base;
    }

    public static Material material(String style, String skin) {
        return resolve(style, skin, false);
    }

    private static Material resolve(String style, String skin, boolean portrait) {
        Palette palette = PALETTES.get(owner(style));
        if (palette == null || !("epic".equals(skin) || "chroma".equals(skin) || "legend".equals(skin)))
            return new Material(portrait ? CostumePortrait.texture(style) : MotionGeometry.texture(style), null);
        Key key = new Key(style, skin, portrait);
        Loaded loaded = CACHE.get(key);
        if (loaded != null) {
            loaded.used = System.nanoTime();
            if (allocated > CACHE_BYTES && loaded.used > nextTrim) trim(loaded.used);
            return loaded.material;
        }
        Identifier original = portrait ? CostumePortrait.texture(style) : MotionGeometry.texture(style);
        if (PENDING.size() < 16 && !FAILED.contains(key) && PENDING.add(key)) {
            Minecraft mc = Minecraft.getInstance();
            ResourceManager resources = mc.getResourceManager();
            int cycle = generation;
            PAINTER.execute(() -> {
                if (cycle != generation) return;
                try {
                    Painted images = paint(resources, original, key, palette);
                    mc.execute(() -> install(key, images, cycle));
                } catch (Exception ex) {
                    mc.execute(() -> {
                        if (cycle == generation) {
                            PENDING.remove(key);
                            FAILED.add(key);
                            LOG.warn("Skin {} could not be prepared, using original texture", key, ex);
                        }
                    });
                }
            });
        }
        return new Material(original, null);
    }

    private record Painted(NativeImage body, NativeImage glow) implements AutoCloseable {
        @Override public void close() {
            body.close();
            if (glow != null) glow.close();
        }
    }

    private static void install(Key key, Painted images, int cycle) {
        if (generation != cycle) {
            images.close();
            return;
        }
        PENDING.remove(key);
        String path = "hero_skin/" + key.skin + "/" + key.style + (key.portrait ? "_icon" : "");
        Identifier base = Identifier.fromNamespaceAndPath("mobarena", path);
        Identifier glow = images.glow == null ? null : Identifier.fromNamespaceAndPath("mobarena", path + "_luminous");
        long bytes = bytes(images.body) + bytes(images.glow);
        try {
            upload(base, images.body);
            if (glow != null) upload(glow, images.glow);
            CACHE.put(key, new Loaded(new Material(base, glow), bytes));
            allocated += bytes;
        } catch (RuntimeException ex) {
            release(new Loaded(new Material(base, glow), 0));
            images.close();
            FAILED.add(key);
            LOG.warn("Skin texture upload failed for {}", key, ex);
            return;
        }
        if (allocated > CACHE_BYTES) trim(System.nanoTime());
    }

    private static void trim(long now) {
        long recent = now - 2_000_000_000L;
        nextTrim = now + 1_000_000_000L;
        var it = CACHE.values().iterator();
        while (allocated > CACHE_BYTES && it.hasNext()) {
            Loaded old = it.next();
            // Never invalidate a texture referenced by a submitted frame or an active fight.
            if (old.used >= recent) break;
            it.remove();
            allocated -= old.bytes;
            release(old);
        }
    }

    private static long bytes(NativeImage image) {
        return image == null ? 0 : 4L * image.getWidth() * image.getHeight();
    }

    private static void upload(Identifier id, NativeImage image) {
        DynamicTexture texture = new DynamicTexture(id::toString, image);
        // These are immutable after their initial upload. Release the second full-size CPU copy.
        texture.setPixels(null);
        Minecraft.getInstance().getTextureManager().register(id, texture);
    }

    /** A short moving reflection on the nearest gilded surfaces. One small shared texture, no particle entities. */
    static RenderType sheen(int actor) {
        var mc = Minecraft.getInstance();
        if (actor >= 0) {
            if (mc.level == null || mc.player == null) return null;
            var entity = mc.level.getEntity(actor);
            if (entity == null || mc.player.distanceToSqr(entity) > 22 * 22) return null;
        }
        double cycle = (GpuSkillFx.visualTimeNanos() * 1.0e-9 + actor * .263) % 3.6;
        if (cycle < 0 || cycle > 1.08) return null;
        if (!sheenLoaded) {
            NativeImage sheet = new NativeImage(128, 128, true);
            for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) {
                int band = (x + (y >> 1)) & 127;
                double d = Math.abs(band - 70);
                int value = (int) (45 * Math.exp(-d * d / 39) + (d < 1 ? 56 : band == 79 ? 37 : 0));
                if (value > 0) sheet.setPixel(x, y, 0x88000000 | (value << 16) | ((value * 4 / 5) << 8) | value / 3);
            }
            upload(SHEEN, sheet);
            sheenLoaded = true;
        }
        return RenderTypes.energySwirl(SHEEN, (float) (cycle / 1.08), 0F);
    }

    private static void release(Loaded loaded) {
        var manager = Minecraft.getInstance().getTextureManager();
        manager.release(loaded.material.base);
        if (loaded.material.glow != null) manager.release(loaded.material.glow);
    }

    /** The UVs and transparency of every cutout on the original mesh remain unchanged. */
    private static Painted paint(ResourceManager resources, Identifier original, Key key, Palette p) throws IOException {
        NativeImage body;
        try (var stream = resources.open(original)) {
            body = NativeImage.read(NativeImage.Format.RGBA, stream);
        }
        int width = body.getWidth(), height = body.getHeight();
        boolean metal = "legend".equals(key.skin), chroma = "chroma".equals(key.skin);
        // Each motion palette pixel is a separate material. It has no
        // neighbouring edge and must retain an independent glow sample.
        boolean palette = key.style.startsWith(MotionGeometry.PALETTE);
        int shift = palette ? 0 : 1;
        NativeImage glow = !key.portrait && !chroma ? new NativeImage((width + shift) >> shift, (height + shift) >> shift, true) : null;
        int accent = metal ? p.jewel : chroma ? p.chroma : p.epic;
        NativeImage mask = null;
        try {
            if (glow != null && !palette) {
                var source = resources.getResource(HumanoidCostumes.texture(key.style + "_emissive"));
                if (source.isPresent()) try (var input = source.get().open()) {
                    mask = NativeImage.read(NativeImage.Format.RGBA, input);
                }
            }
            int[] tones = new int[256];
            int[] gems = new int[256];
            for (int i = 0; i < 256; i++) {
                gems[i] = ramp(i, 0x060b1c, mix(0x14203e, accent, 118), accent, mix(accent, 0xffffff, 195));
                tones[i] = metal ? ramp(i, 0x0d101e, 0x383857, 0xca8c39, 0xfff2c3)
                        : chroma ? gems[i] : ramp(i, 0x090919, mix(0x142046, accent, 45), mix(0x24618d, accent, 178), 0xf9f8ff);
            }
            int[] last = new int[width];
            for (int y = 0; y < height; y++) {
                int left = 0;
                for (int x = 0; x < width; x++) {
                    int pixel = body.getPixel(x, y);
                    int alpha = pixel >>> 24;
                    if (alpha == 0) { last[x] = left = 0; continue; }
                    int light = light(pixel);
                    int edge = Math.max(Math.abs(light - left), Math.abs(light - last[x]));
                    last[x] = left = light;
                    int lo = Math.min((pixel >>> 16) & 255, Math.min((pixel >>> 8) & 255, pixel & 255));
                    boolean jewel = !chroma && light > 66 && light - lo > (metal ? 65 : 41);
                    int shade = jewel ? gems[light] : tones[light];
                    int dyed = mix(pixel, shade, chroma ? 185 : metal ? 231 : 210);
                    boolean bevel = !palette && !chroma && edge > 28 && light > 85;
                    int etch = (x + y * 2 + (accent & 15)) & 31;
                    boolean filigree = !palette && metal && light > 90 && !key.portrait && etch == 0 && !jewel;
                    if (bevel || filigree) dyed = mix(dyed, metal ? 0xffda86 : accent, bevel ? 124 : 74);
                    body.setPixel(x, y, alpha << 24 | dyed);
                    if (glow == null || ((x | y) & shift) != 0) continue;
                    int intensity = bevel ? 102 : jewel && light > 103 ? 121 : filigree ? 74 : 0;
                    if (mask != null) {
                        int old = mask.getPixel(x * mask.getWidth() / width, y * mask.getHeight() / height);
                        intensity = Math.max(intensity, (old >>> 24) * light(old) / 255);
                    }
                    if (intensity == 0) continue;
                    int trim = metal && !jewel ? 0xffc455 : accent;
                    glow.setPixel(x >> shift, y >> shift, (alpha * intensity / 255) << 24 | mix(trim, 0xffffff, light / 3));
                }
            }
            return new Painted(body, glow);
        } catch (Exception ex) {
            body.close();
            if (glow != null) glow.close();
            throw ex;
        } finally {
            if (mask != null) mask.close();
        }
    }

    private static int ramp(int light, int shadow, int low, int medium, int high) {
        if (light < 70) return mix(shadow, low, light * 255 / 70);
        if (light < 158) return mix(low, medium, (light - 70) * 255 / 88);
        return mix(medium, high, (light - 158) * 255 / 97);
    }

    private static int light(int rgb) {
        int r = rgb >>> 16 & 255, g = rgb >>> 8 & 255, b = rgb & 255;
        return (r * 52 + g * 119 + b * 21 + Math.max(r, Math.max(g, b)) * 64) >>> 8;
    }

    private static int mix(int a, int b, int weight) {
        int k = 255 - weight;
        return (((a >>> 16 & 255) * k + (b >>> 16 & 255) * weight) / 255 << 16)
                | (((a >>> 8 & 255) * k + (b >>> 8 & 255) * weight) / 255 << 8)
                | (((a & 255) * k + (b & 255) * weight) / 255);
    }

    /** Gemstone and gilding pulse at different rates, without regenerating a texture per frame. */
    public static int glowTint(String skin, int actorId) {
        if (!"legend".equals(skin)) return 0xe6ffffff;
        double seconds = GpuSkillFx.visualTimeNanos() / 1.0e9 + actorId * .39;
        int alpha = (int) (197 + 58 * Math.sin(seconds * 3.1));
        int red = (int) (229 + 26 * Math.sin(seconds * 3.6));
        int blue = (int) (199 + 56 * Math.sin(seconds * 2.2 + 1.3));
        return alpha << 24 | red << 16 | 0xff00 | blue;
    }
}
