package dev.mobarena.fullmod;

import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.List;

/** Dictionary order belongs to a catalog generation, never to a player's selected hero. */
public final class CueIds {
    private CueIds() {}

    public static String hero(ArenaCatalog.Snapshot snapshot, int index) {
        List<String> ids = snapshot.heroIds();
        return index >= 0 && index < ids.size() ? ids.get(index) : "";
    }
    public static int hero(ArenaCatalog.Snapshot snapshot, String id) { return snapshot.heroIds().indexOf(id); }
    public static String skill(ArenaCatalog.Snapshot snapshot, String hero, int index) {
        List<String> ids = snapshot.skillIds(hero);
        return index >= 0 && index < ids.size() ? ids.get(index) : "";
    }
    public static int skill(ArenaCatalog.Snapshot snapshot, String hero, String id) {
        return snapshot.skillIds(hero).indexOf(id);
    }
    public static boolean valid(Wire.Cue cue, ArenaCatalog.Snapshot snapshot) {
        String hero = hero(snapshot, cue.hero());
        return cue.revision() == snapshot.revision() && !hero.isEmpty()
                && (cue.skill() == -1 || !skill(snapshot, hero, cue.skill()).isEmpty())
                && cue.phase() >= Wire.CUE_BASIC && cue.phase() <= Wire.CUE_CANCEL
                && cue.duration() >= 0 && cue.duration() <= 12000
                && Double.isFinite(cue.x()) && Double.isFinite(cue.y()) && Double.isFinite(cue.z())
                && Float.isFinite(cue.dx()) && Float.isFinite(cue.dy()) && Float.isFinite(cue.dz());
    }
}
