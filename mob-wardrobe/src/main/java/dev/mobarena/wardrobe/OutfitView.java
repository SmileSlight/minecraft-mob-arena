package dev.mobarena.wardrobe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;

/** Per-audience outfit with no hitboxes. Visibility mutations run on the normal render tick. */
abstract class OutfitView {
    final List<Display> displays = new ArrayList<>();
    private final Set<Player> viewers = new HashSet<>();
    Location origin;

    OutfitView(Location origin) { this.origin = origin.clone(); }

    abstract void update(Location anchor, long tick, double width, double height);

    boolean isValidAt(Location at) {
        return origin.getWorld() == at.getWorld() && !displays.isEmpty() && displays.stream().allMatch(Display::isValid);
    }

    Set<Player> trackingViewers() { return displays.getFirst().getTrackedBy(); }

    void setViewers(Set<Player> wanted, MobWardrobePlugin plugin) {
        viewers.removeIf(p -> {
            if (wanted.contains(p)) return false;
            if (p.isOnline()) for (Display display : displays) p.hideEntity(plugin, display);
            return true;
        });
        for (Player p : wanted) {
            if (viewers.add(p)) for (Display display : displays) p.showEntity(plugin, display);
        }
    }

    void hideFrom(Player viewer, MobWardrobePlugin plugin) {
        if (viewers.remove(viewer)) for (Display display : displays) viewer.hideEntity(plugin, display);
    }

    void remove() {
        for (Display display : displays) display.remove();
        displays.clear();
        viewers.clear();
    }
}
