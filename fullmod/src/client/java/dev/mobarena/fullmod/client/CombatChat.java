package dev.mobarena.fullmod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/** Native chat entry and layout only; no chat messages are fabricated or sent here. */
public final class CombatChat {
    private static int openingKey = -1;
    private CombatChat() {}

    public static boolean key(long window, int action, KeyEvent event) {
        var client = Minecraft.getInstance();
        if (client.getWindow().handle() != window) return false;
        if (event.key() == openingKey) {
            if (action == GLFW.GLFW_RELEASE) { openingKey = -1; return true; }
            if (action == GLFW.GLFW_REPEAT) return true;
            openingKey = -1; // a fresh physical press still submits native chat normally
        }
        if (action != GLFW.GLFW_PRESS || event.key() != GLFW.GLFW_KEY_ENTER && event.key() != GLFW.GLFW_KEY_KP_ENTER
                || client.player == null || client.screen != null || client.getOverlay() != null || !client.isWindowActive()) return false;
        if (!MatchClient.paused() && ((!SkeletonClient.active() && !MobaCamera.observing())
                || !MobaCamera.active() || !client.player.isAlive())) return false;
        client.gui.getChat().openScreen(ChatComponent.ChatMethod.MESSAGE, ChatScreen::new);
        openingKey = event.key();
        return true;
    }

    public static int lift(int height) {
        if (!MobaCamera.active() || (!CombatPanels.visible() && !RespawnHud.details())) return 0;
        return Math.clamp(height - CombatPanels.chatBottom(), 0, Math.max(0, height - 64));
    }
}
