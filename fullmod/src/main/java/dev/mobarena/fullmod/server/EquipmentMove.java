package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.MatchItems;
import java.util.Collections;
import java.util.List;

/** One left-button drag. Only the six hotkey slots may move. Never simulate a sale or re-equip. */
final class EquipmentMove {
    private EquipmentMove() {}

    static boolean apply(List<String> inventory, String request) {
        if (request == null || request.length() > 96 || inventory.size() < MatchItems.SLOTS) return false;
        String[] parts = request.split(":", -1);
        if (parts.length != 4 || parts[0].length() != 1 || parts[1].length() != 1) return false;
        int from = parts[0].charAt(0) - '0', to = parts[1].charAt(0) - '0';
        if (from < 0 || from >= MatchItems.SLOTS || to < 0 || to >= MatchItems.SLOTS || from == to) return false;
        // Compare both endpoints against the view used on mouse-down. A quest may have consumed
        // an item, moved boots, or upgraded a support starter while the packet was in flight.
        if (!parts[2].equals(inventory.get(from)) || !parts[3].equals(inventory.get(to))
                || parts[2].isEmpty() || parts[2].equals(parts[3])) return false;
        Collections.swap(inventory, from, to);
        return true;
    }
}
