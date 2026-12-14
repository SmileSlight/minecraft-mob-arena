package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mobarena.fullmod.match.MatchPackets;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class MatchClient {
    private static JsonObject snapshot = new JsonObject();
    private static boolean closing;

    private MatchClient() {}

    static void init() {
        MatchFog.init();
        ClientPlayNetworking.registerGlobalReceiver(MatchPackets.View.TYPE, (view, context) ->
                update(context.client(), JsonParser.parseString(view.json()).getAsJsonObject()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null || client.screen != null || closing) return;
            if (inDraft()) client.setScreen(new MatchScreen(snapshot));
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("mobarena", "match"), (g, tick) -> {
                    if (playing() && !Minecraft.getInstance().options.hideGui) MatchHud.draw(g);
                });
    }

    public static JsonObject state() { return snapshot; }

    private static String phase() { return snapshot.has("phase") ? snapshot.get("phase").getAsString() : ""; }

    static boolean playing() { return phase().equals("playing"); }

    private static boolean inDraft() {
        return switch (phase()) {
            case "lobby", "pick", "ban", "result" -> true;
            default -> false;
        };
    }

    public static void send(String action, String value) {
        if (!ClientPlayNetworking.canSend(MatchPackets.Action.TYPE)) return;
        if (action.equals("close")) closing = true;
        if (action.equals("open")) closing = false;
        ClientPlayNetworking.send(new MatchPackets.Action(action, value,
                snapshot.has("room") ? snapshot.get("room").getAsInt() : 0,
                snapshot.has("round") ? snapshot.get("round").getAsInt() : 0));
    }

    private static void update(Minecraft mc, JsonObject next) {
        String phase = next.get("phase").getAsString();
        if (closing && phase.equals("browser") && !next.has("open")) return;
        closing = false;
        if (phase.equals("closed")) {
            clear();
            if (mc.screen instanceof MatchScreen || mc.screen instanceof MatchShopScreen) mc.setScreen(null);
            return;
        }
        snapshot = next;
        if (playing()) {
            if (mc.screen instanceof MatchScreen) mc.setScreen(null);
            MatchFog.update(next);
            MatchHud.update(next);
            return;
        }
        MatchFog.clear();
        MatchHud.clear();
        if (mc.screen instanceof MatchScreen screen) screen.update(next);
        else if (mc.player != null && mc.level != null) mc.setScreen(new MatchScreen(next));
    }

    private static void clear() {
        closing = false;
        snapshot = new JsonObject();
        MatchFog.clear();
        MatchHud.clear();
    }
}
