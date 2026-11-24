package dev.mobarena.wardrobe;

import dev.mobarena.combat.api.scope.LifecycleScope;
import dev.mobarena.platform.display.PacketDisplayRenderer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** A scope-owned, packet-only outfit; the real player remains the sole gameplay body. */
abstract class OutfitView {
    final List<PacketDisplayRenderer.Handle> displays = new ArrayList<>();
    final PacketDisplayRenderer renderer;
    final LifecycleScope scope;
    private final Player owner;
    private final Set<Player> viewers = new HashSet<>();
    private boolean respectInvisibility = true;
    Location origin;

    OutfitView(PacketDisplayRenderer renderer, LifecycleScope scope, Player owner, Location origin) {
        this.renderer = renderer; this.scope = scope; this.owner = owner; this.origin = origin.clone();
    }

    abstract void update(Location anchor, long tick, double width, double height);

    boolean isValidAt(Location at) {
        return !scope.closed() && origin.getWorld() == at.getWorld() && !displays.isEmpty()
                && displays.stream().allMatch(PacketDisplayRenderer.Handle::alive);
    }

    Set<Player> trackingViewers() {
        if (displays.isEmpty()) return Set.of();
        Set<Player> complete = new HashSet<>(displays.getFirst().viewers());
        for (int i = 1; i < displays.size() && !complete.isEmpty(); i++) complete.retainAll(displays.get(i).viewers());
        return complete;
    }

    PacketDisplayRenderer.Audience audience() {
        return PacketDisplayRenderer.Audience.explicit(viewers).observing(owner, true)
                .respectInvisibility(respectInvisibility);
    }

    void setViewers(Set<Player> wanted, boolean respectNativeInvisibility) {
        if (viewers.equals(wanted) && respectInvisibility == respectNativeInvisibility) return;
        viewers.clear(); viewers.addAll(wanted); respectInvisibility = respectNativeInvisibility;
        var audience = audience();
        for (var display : displays) display.audience(audience);
    }

    void hideFrom(Player viewer) {
        if (!viewers.remove(viewer)) return;
        var audience = audience();
        for (var display : displays) display.audience(audience);
    }

    void remove() {
        scope.close();
        displays.clear();
        viewers.clear();
    }
}
