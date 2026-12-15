package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.HubToken;
import dev.mobarena.fullmod.client.mixin.SelectedSlotSync;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Dispatch one intent at the click edge. The matching vanilla interaction must not follow it. */
public final class HubItemActions {
    private static long pickerUntil;

    private HubItemActions() {}

    static void init() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> pickerUntil = 0);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (client.screen != null || client.player == null || !bound(client)) return;
            // Prevent client-side removal and offhand flicker before the server's slot lock runs.
            drain(client.options.keyDrop);
            drain(client.options.keySwapOffhand);
            drain(client.options.keyPickItem);
        });
    }

    private static boolean bound(Minecraft client) {
        return HubToken.of(client.player.getInventory().getItem(HubToken.SOCIAL.slot)) == HubToken.SOCIAL;
    }

    private static void drain(KeyMapping key) {
        while (key.consumeClick()) { /* discard queued inventory actions */ }
    }

    public static boolean holding() {
        var client = Minecraft.getInstance();
        return client.player != null && HubToken.of(client.player.getMainHandItem()) != null;
    }

    public static boolean click(boolean attack) {
        var client = Minecraft.getInstance();
        if (client.screen != null || client.getOverlay() != null || client.player == null || !holding()) return false;
        if (client.gameMode != null) ((SelectedSlotSync) client.gameMode).mobarena$syncSlot();
        if (!attack) client.options.keyUse.setDown(false);
        return activate(client.player.getMainHandItem(), attack);
    }

    static boolean activate(ItemStack stack, boolean attack) {
        var token = HubToken.of(stack);
        if (token == null) return false;
        pickerUntil = 0;
        var client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.player.isSpectator()) return true;
        boolean shortcut = !attack && client.screen == null
                && (client.options.keyShift.isDown() || client.player.isShiftKeyDown());
        if (token == HubToken.BATTLE) {
            MatchClient.send("hub", shortcut ? "runes" : "battle");
        } else if (attack) {
            Player target = aimedPlayer(client);
            if (target != null) MatchClient.send("social_add", target.getUUID().toString());
            else {
                pickerUntil = System.nanoTime() + 3_000_000_000L;
                MatchClient.send("hub", "social");
            }
        } else {
            MatchClient.send("hub", shortcut ? "menu" : "social");
        }
        return true;
    }

    /** An empty swing requests the player list, even if a party invitation is waiting. */
    static boolean consumePlayerPicker() {
        long until = pickerUntil;
        pickerUntil = 0;
        return until != 0 && System.nanoTime() < until;
    }

    private static Player aimedPlayer(Minecraft client) {
        var self = client.player;
        var from = self.getEyePosition();
        var end = from.add(self.getLookAngle().scale(12));
        var hit = ProjectileUtil.getEntityHitResult(client.level, self, from, end,
                new AABB(from, end).inflate(.25), e -> e instanceof Player p && p != self
                        && p.isAlive() && !p.isSpectator() && !p.isInvisibleTo(self), .10F);
        if (hit == null || !(hit.getEntity() instanceof Player target) || !self.hasLineOfSight(target)) return null;
        return target;
    }
}
