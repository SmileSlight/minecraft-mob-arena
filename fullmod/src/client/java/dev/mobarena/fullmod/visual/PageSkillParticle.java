package dev.mobarena.fullmod.visual;

import dev.mobarena.fullmod.client.MatchClient;
import com.google.gson.JsonObject;
import dev.mobarena.fullmod.client.ClientRoster;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;

/** A small native particle-atlas sprite with a damped trajectory and bounded live cohort. */
final class PageSkillParticle extends SingleQuadParticle {
    private static final List<PageSkillParticle> LIVE = new ArrayList<>();
    private final JsonObject style;
    private final int owner;
    private final float extent, opacity;

    private PageSkillParticle(ClientLevel level, int owner, JsonObject style, TextureAtlasSprite sprite,
                              Vec3 at, Vec3 speed, int color, int i, boolean mist) {
        super(level, at.x,at.y,at.z,sprite);
        this.owner = owner;
        this.style = style;
        extent = .030f + .01f * (i % 6);
        opacity = mist ? .53f : .81f;
        lifetime = 8 + i%5;
        friction = .86f;
        gravity = mist ? -.012f : .018f;
        setParticleSpeed(speed.x,speed.y,speed.z);
        setColor((color>>16&255)/255f,(color>>8&255)/255f,(color&255)/255f);
        setAlpha(0);
        setSize(extent, extent);
    }

    @Override protected Layer getLayer() { return Layer.TRANSLUCENT; }

    @Override public float getQuadSize(float partial) {
        float p = Math.clamp((age + (MatchClient.paused() ? 0 : partial)) / lifetime, 0, 1);
        float tail = (1-p)/.85f;
        return extent * (p < .15f ? Math.min(1,p/.15f) : tail*tail);
    }

    @Override public void tick() {
        if (MatchClient.paused()) { xo = x; yo = y; zo = z; return; }
        super.tick();
        float p = Math.clamp((float)age/lifetime,0,1);
        setAlpha(opacity * Math.min(1,p/.15f) * (1-p)*(1-p));
    }

    static int emit(Minecraft client, int owner, JsonObject style, JsonObject accent, int requested,
                    Vec3 at, Vec3 direction) {
        if (MatchClient.paused() || client.level == null || requested <= 0) return 0;
        LIVE.removeIf(particle -> !particle.isAlive());
        int count = switch (client.options.particles().get()) {
            case MINIMAL -> 0;
            case DECREASED -> (requested+1)/2;
            default -> requested;
        };
        int allowed = (int)Math.clamp(ClientRoster.number(style,"budget",24),1,48);
        for (PageSkillParticle particle : LIVE) if (particle.owner == owner && particle.style == style) allowed--;
        count = Math.min(count, Math.min(allowed, 384-LIVE.size()));
        if (count <= 0) return 0;
        String type = ClientRoster.string(accent, "type", "");
        String spriteName = switch (type) {
            case "flame" -> "flame";
            case "smoke", "cloud", "ash" -> "big_smoke_4";
            case "electric" -> "spark_3";
            case "crit" -> "critical_hit";
            case "soul", "dragon_breath" -> "soul_4";
            case "splash" -> "splash_1";
            case "bubble_pop" -> "bubble_pop_1";
            case "snow" -> "spark_5";
            case "honey", "wax", "slime", "spore" -> "generic_4";
            default -> null;
        };
        if (spriteName == null) return 0;
        var sprite = client.getAtlasManager().getAtlasOrThrow(AtlasIds.PARTICLES)
                .getSprite(Identifier.withDefaultNamespace(spriteName));
        String role = ClientRoster.string(accent,"role",ClientRoster.string(style,"role","attack"));
        int color = Integer.parseInt(ClientRoster.string(style,role,"#C4CBC5").substring(1),16);
        color = SkinEffects.tint(color);
        boolean mist = type.equals("smoke") || type.equals("cloud") || type.equals("spore");
        for (int i=0; i<count; i++) {
            double angle = i*2.399963 + MatchClient.gameTime(client.level.getGameTime())*.43;
            Vec3 ray = new Vec3(Math.cos(angle), .45+(i%3)*.2, Math.sin(angle));
            PageSkillParticle particle = new PageSkillParticle(client.level,owner,style,sprite,
                    at.add(ray.scale(.04+(i%3)*.025)),direction.scale(.05).add(ray.scale(.043)),
                    color,i,mist);
            LIVE.add(particle);
            client.particleEngine.add(particle);
        }
        return count;
    }

    static void end(int actor) {
        LIVE.removeIf(p -> {
            if (p.owner != actor) return false;
            p.remove();
            return true;
        });
    }

    static void clear() {
        LIVE.forEach(PageSkillParticle::remove);
        LIVE.clear();
    }
}
