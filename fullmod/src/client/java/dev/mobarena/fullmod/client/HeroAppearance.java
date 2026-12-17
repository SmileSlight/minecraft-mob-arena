package dev.mobarena.fullmod.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.Collections;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.player.Player;

/** Server-authored hero identities; appearance never changes player hitboxes. */
public final class HeroAppearance {
    private static final Map<Integer, String> HEROES = new HashMap<>();
    private static final Set<EntityRenderState> GUI_STATES = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));
    private static Map<Integer,String> published=Map.of();
    private HeroAppearance() {}
    static void set(int entity, String hero) {
        if (!hero.equals(HEROES.get(entity))) {
            PlayerActions.clear(entity);
            ClientHitFeedback.clear(entity);
        }
        ClientHover.appearanceChanged(entity, hero);
        if (hero.isEmpty()) HEROES.remove(entity);
        else HEROES.put(entity, hero);
        published=Map.copyOf(HEROES);
    }
    static void clear() { HEROES.clear();published=Map.of();GUI_STATES.clear();ClientHover.clear(); }
    public static Map<Integer, String> all() {
        var corpse = CorpseCaptureScope.appearance();
        return corpse == null ? published : corpse;
    }
    public static void inventoryPreview(EntityRenderState state) { GUI_STATES.add(state); }
    public static boolean inventoryState(EntityRenderState state) { return GUI_STATES.contains(state); }
    public static boolean disguised(AvatarRenderState state) {
        var corpse = CorpseCaptureScope.actor(state.id);
        if (corpse != null) return !corpse.hero().isEmpty() && DefaultCostumes.available(corpse.hero());
        if (inventoryState(state)) {
            String hero = HEROES.get(state.id);
            return !state.isSpectator && state.deathTime <= 0
                    && (DefaultCostumes.isMonster(hero) || HumanoidCostumes.articulatedCostume(hero));
        }
        return disguised(state.id);
    }
    public static boolean concealed(AvatarRenderState state) {
        if (CorpseCaptureScope.actor(state.id) != null) return false;
        var mc = Minecraft.getInstance();
        return !GUI_STATES.contains(state) && HEROES.containsKey(state.id) && mc.level != null
                && mc.level.getEntity(state.id) instanceof Player player && player.isInvisible()
                && !FriendlyConcealment.visible(player) && !PillagerClient.revealed(mc, player);
    }
    public static boolean disguised(int entity) {
        var corpse = CorpseCaptureScope.actor(entity);
        if (corpse != null) return !corpse.hero().isEmpty() && DefaultCostumes.available(corpse.hero());
        String hero = HEROES.get(entity);
        if (hero == null) return false;
        var mc = Minecraft.getInstance();
        if(!DefaultCostumes.available(hero)) return false;
        if (mc.level == null || !(mc.level.getEntity(entity) instanceof Player player) || !player.isAlive()
                || player.isSpectator()) return false;
        if ((player.isInvisible() && !FriendlyConcealment.visible(player) || mc.player != null && player.isInvisibleTo(mc.player))
                && !PillagerClient.revealed(mc, player)) return false;
        var camera = mc.gameRenderer.getMainCamera();
        if (camera.entity() != null && camera.entity().getId() == entity && !camera.isDetached()) return false;
        return !camera.isInitialized() || player.distanceToSqr(camera.position()) <= 96 * 96;
    }
}
