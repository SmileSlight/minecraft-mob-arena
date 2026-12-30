package dev.mobarena.fullmod.vfx.presets;

import com.google.gson.*;
import dev.mobarena.fullmod.vfx.core.VfxRamp;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** A skin can replace a recipe without changing the combat catalogue or the wire. */
final class RosterLibrary {
    enum Style {
        CUT, CLEAVE, CLAW, JAB, SHOT, LANCE, CHAIN, STORM, FLARE, CRUSH, FAULT, BLOOM,
        GUARD, WARD, SUMMON, SIPHON, VEIL, POOL, VORTEX, TRAP, DASH, VOLLEY, WAVE, SEAL
    }
    record Mask(Identifier id, float[] uv, boolean transpose, float gain) {}
    record Look(Style style, Mask mark, Mask slash, Mask ring, Mask noise, Mask beam, Mask spark,
                Mask ground, Mask glint, VfxRamp palette, float sweep, float height, int count) {}
    record Timing(float hit, float collapse, float sweep, float burst, float rim) {}
    final Map<String,Map<String,Look>> heroes = new LinkedHashMap<>();
    final Map<String,RosterVfx.Route> routes = new LinkedHashMap<>();
    final Map<String, Mask> atlas = new LinkedHashMap<>();
    final Timing time;

    private static JsonObject read(String file, boolean custom) throws IOException {
        String path = "vfx/" + file + ".json";
        Minecraft mc = custom ? Minecraft.getInstance() : null;
        var pack = mc == null || mc.getResourceManager() == null ? null :
                mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("mobarena",path)).orElse(null);
        try (InputStream in = pack == null ? RosterLibrary.class.getResourceAsStream("/assets/mobarena/"+path) : pack.open()) {
            if (in == null) throw new FileNotFoundException(path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
    static RosterLibrary load() {
        try { return new RosterLibrary(true); }
        catch (IOException | RuntimeException bad) {
            org.slf4j.LoggerFactory.getLogger(RosterLibrary.class).warn("Invalid VFX overrides, reverting to bundled roster",bad);
            try { return new RosterLibrary(false); }
            catch (IOException missing) { throw new UncheckedIOException(missing); }
        }
    }
    private Mask mask(JsonObject row, String key) {
        return Objects.requireNonNull(atlas.get(row.get(key).getAsString()),key);
    }
    private static float value(JsonObject o,String key,float lo,float hi) {
        float v = o.get(key).getAsFloat();
        if (!(v>=lo && v<=hi)) throw new IllegalArgumentException(key);
        return v;
    }
    RosterLibrary(boolean custom) throws IOException {
        JsonObject manifest=read("roster",custom);
        if (!"$radius".equals(manifest.get("halfWidth").getAsString()) || !"$length".equals(manifest.get("reach").getAsString())
                || !"easeOutExpo".equals(manifest.get("attack").getAsString()) || !"easeOutCubic".equals(manifest.get("release").getAsString()))
            throw new IllegalArgumentException("Expected live combat bounds and eased envelopes");
        time=new Timing(value(manifest,"hit",.1f,.15f),value(manifest,"collapse",.3f,.35f),
                value(manifest,"sweep",.2f,.25f),value(manifest,"burst",.25f,.55f),value(manifest,"rim",1.8f,2f));
        read("atlas",custom).entrySet().forEach(e -> {
            var a=e.getValue().getAsJsonArray();
            var uv=new float[]{a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat(),a.get(3).getAsFloat()};
            atlas.put(e.getKey(),new Mask(Identifier.fromNamespaceAndPath("mobarena","textures/"+e.getKey()+".png"),
                    uv,a.get(4).getAsInt()!=0,a.get(5).getAsFloat()));
        });
        for (var id:manifest.getAsJsonArray("heroes")) {
            String hero=id.getAsString();
            JsonObject file=read("heroes/"+hero,custom);
            var colors=file.getAsJsonArray("palette");
            VfxRamp ramp=new VfxRamp(Integer.decode(colors.get(0).getAsString()),Integer.decode(colors.get(1).getAsString()),
                    Integer.decode(colors.get(2).getAsString()),.985f);
            Map<String,Look> actions=new LinkedHashMap<>();
            JsonObject base=file.getAsJsonObject("materials");
            file.getAsJsonObject("actions").entrySet().forEach(e -> {
                JsonObject a=e.getValue().getAsJsonObject();
                actions.put(e.getKey(),new Look(Style.valueOf(a.get("style").getAsString()),mask(a,"mark"),mask(base,"slash"),
                        mask(base,"ring"),mask(a,"noise"),mask(a,"beam"),mask(a,"spark"),mask(base,"ground"),
                        mask(base,"glint"),ramp,value(a,"turn",-540,540),value(a,"height",.1f,4), (int)value(a,"count",1,9)));
            });
            if (!actions.containsKey("basic") || hero.equals("wither_skeleton")) throw new IllegalArgumentException(hero);
            heroes.put(hero,actions);
            file.getAsJsonObject("events").entrySet().forEach(e -> {
                var a=e.getValue().getAsJsonArray();
                var route=new RosterVfx.Route(hero,a.get(0).getAsString(),a.get(1).getAsString(),a.get(2).getAsFloat());
                if (!actions.containsKey(route.skill()) || routes.putIfAbsent(e.getKey(),route)!=null)
                    throw new IllegalArgumentException("Invalid event "+e.getKey());
            });
        }
    }
}
