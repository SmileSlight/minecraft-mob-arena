package dev.mobarena.fullmod.client;

import dev.mobarena.fullmod.CorpsePackets;
import java.util.Map;

/** Only active while detaching a corpse's native submissions; never spans a frame or deferred draw. */
public final class CorpseCaptureScope implements AutoCloseable {
    private record Context(CorpsePackets.Add seed, int visualId, Map<Integer,String> appearance) {}
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();
    private final Context before;

    private CorpseCaptureScope(CorpsePackets.Add seed, int visualId) {
        before = CURRENT.get();
        Map<Integer,String> appearance = seed.hero().isEmpty() ? Map.of()
                : Map.of(seed.entity(), seed.hero(), visualId, seed.hero());
        CURRENT.set(new Context(seed, visualId, appearance));
    }
    static CorpseCaptureScope enter(CorpsePackets.Add seed, int visualId) { return new CorpseCaptureScope(seed, visualId); }
    public static CorpsePackets.Add actor(int entity) {
        var current = CURRENT.get();
        return current != null && (entity == current.visualId || entity == current.seed.entity()) ? current.seed : null;
    }
    public static Map<Integer,String> appearance() { var value = CURRENT.get(); return value == null ? null : value.appearance; }
    @Override public void close() { if (before == null) CURRENT.remove(); else CURRENT.set(before); }
}
