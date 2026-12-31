package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchPackets;
import dev.mobarena.fullmod.visual.MatchProjectiles;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class MatchClient {
    private static JsonObject snapshot = new JsonObject();
    private static boolean closing, minimized, paused;
    private static long pauseOffset, pausedAt, visualStart, stoppedNanos;

    public static boolean paused() { return paused; }
    public static long gameTime(long raw) { return paused ? pausedAt : raw - pauseOffset; }
    public static long visualNanos(long raw) { return (paused ? visualStart : raw) - stoppedNanos; }

    private static void updateClock(Minecraft mc) {
        boolean next = playing() && snapshot.has("paused") && snapshot.get("paused").getAsBoolean();
        pauseOffset = playing() && snapshot.has("pauseOffset") ? snapshot.get("pauseOffset").getAsLong() : 0;
        pausedAt = next ? snapshot.get("pausedAt").getAsLong() : 0;
        if (paused == next) return;
        long now = System.nanoTime();
        if (next) visualStart = now;
        else stoppedNanos += Math.max(0, now - visualStart);
        paused = next;
        SkeletonClient.pauseChanged(mc);
    }

    private MatchClient() {}

    static void init() {
        MatchFog.init();
        MatchWalk.init();
        MatchThreats.init();
        MatchHud.init();
        HeroInspection.init();
        MatchScoreboard.init();
        MatchDecision.install();
        dev.mobarena.fullmod.visual.MatchDistantTerrain.init();
        dev.mobarena.fullmod.visual.MatchWildArt.init();
        dev.mobarena.fullmod.visual.MatchDistantUnits.init();
        HubItemActions.init();
        dev.mobarena.fullmod.visual.MatchStructureArt.init();
        ClientPlayNetworking.registerGlobalReceiver(MatchPackets.Volley.TYPE, (volley, context) ->
                MatchProjectiles.receive(context.client(), volley));
        ClientPlayNetworking.registerGlobalReceiver(MatchPackets.View.TYPE, (view, context) ->
                update(context.client(), JsonParser.parseString(view.json()).getAsJsonObject()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            clear();
            HeroSkins.clear();
            HubFrameArt.clear();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || client.screen != null || closing) return;
            if (inDraft()) client.setScreen(new MatchScreen(snapshot));
        });
        // Spectators have no vanilla hotbar. Keep the match layer alive through the respawn timer.
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("mobarena", "match"), (g, tick) -> {
                    if (playing() && !Minecraft.getInstance().options.hideGui) {
                        RespawnHud.draw(g);
                        MatchHud.draw(g);
                    }
                });
    }

    public static JsonObject state() { return snapshot; }

    private static String phase() { return snapshot.has("phase") ? snapshot.get("phase").getAsString() : ""; }

    static boolean playing() { return phase().equals("playing"); }

    private static boolean inDraft() {
        return switch (phase()) {
            case "lobby" -> !minimized;
            case "pick", "ban", "runes", "result" -> true;
            default -> false;
        };
    }

    public static void send(String action, String value) {
        if (!ClientPlayNetworking.canSend(MatchPackets.Action.TYPE)) return;
        if (paused && switch (action) {
            case "resume", "surrender", "leave", "open", "close" -> false;
            default -> true;
        }) return;
        if (action.equals("close")) closing = true;
        if (action.equals("open")) closing = false;
        ClientPlayNetworking.send(new MatchPackets.Action(action, value,
                snapshot.has("room") ? snapshot.get("room").getAsInt() : 0,
                snapshot.has("round") ? snapshot.get("round").getAsInt() : 0));
    }

    static void minimize() {
        if (!phase().equals("lobby")) return;
        minimized = true;
        var mc = Minecraft.getInstance();
        if (mc.screen instanceof MatchScreen) mc.setScreen(null);
    }

    private static void update(Minecraft mc, JsonObject next) {
        String phase = next.get("phase").getAsString();
        if (phase.equals("skin")) {
            int id = next.get("entityId").getAsInt();
            HeroSkins.apply(id, next.get("skin").getAsString());
            HubFrameArt.wear(id, next.get("frame").getAsString());
            return;
        }
        if (phase.equals("hub") || phase.equals("hub_close")) {
            boolean social = mc.screen instanceof HubSocialScreen;
            if (phase.equals("hub") && next.get("refresh").getAsBoolean() && !social) {
                send("unwatch", "");
                return;
            }
            if (phase().equals("lobby")) minimized = true;
            if (phase().equals("browser")) clear();
            if (phase.equals("hub_close")) {
                if (mc.screen instanceof HubScreen || social || mc.screen instanceof MatchScreen) mc.setScreen(null);
            } else if (next.get("page").getAsString().equals("social")) {
                if (mc.screen instanceof HubSocialScreen screen) screen.update(next);
                else mc.setScreen(new HubSocialScreen(next));
            } else if (mc.screen instanceof HubScreen screen) screen.update(next);
            else mc.setScreen(new HubScreen(next));
            return;
        }
        if (closing && phase.equals("browser") && !next.has("open")) return;
        closing = false;
        if (phase.equals("closed")) {
            clear();
            if (mc.screen instanceof MatchScreen || mc.screen instanceof MatchShopScreen
                    || mc.screen instanceof MatchDecision || mc.screen instanceof SpellSwapScreen) mc.setScreen(null);
            return;
        }
        if (!phase.equals("lobby") || !phase().equals("lobby") || next.has("open")) minimized = false;
        if (!phase.equals("playing") || ClientRoster.number(next, "respawn", 0) > 0) MatchWalk.cancel();
        snapshot = next;
        updateClock(mc);
        RespawnHud.update(next);
        SummonerHud.update(next, mc);
        if (!playing()) MatchProjectiles.clear();
        if (minimized) return;
        if (playing()) {
            if (mc.screen instanceof MatchScreen) mc.setScreen(null);
            MatchFog.update(next);
            RecallVisuals.update(next);
            MatchHud.update(next);
            HeroInspection.validate(mc);
            return;
        }
        MatchFog.clear();
        RecallVisuals.clear();
        MatchHud.clear();
        if (mc.screen instanceof MatchScreen screen) screen.update(next);
        else if (mc.player != null && mc.level != null) mc.setScreen(new MatchScreen(next));
    }

    private static void clear() {
        MatchWalk.cancel();
        minimized = false;
        closing = false;
        HeroInspection.clear();
        MatchProjectiles.clear();
        snapshot = new JsonObject();
        RespawnHud.clear();
        SummonerHud.cancelAim();
        updateClock(Minecraft.getInstance());
        MatchFog.clear();
        RecallVisuals.clear();
        MatchHud.clear();
    }
}
