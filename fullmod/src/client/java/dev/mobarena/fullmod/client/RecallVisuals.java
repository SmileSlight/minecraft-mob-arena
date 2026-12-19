package dev.mobarena.fullmod.client;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.match.RecallTiming;
import java.util.ArrayList;
import java.util.List;

/** Channel poses and world art share the same visibility-limited snapshot and pause clock. */
public final class RecallVisuals {
    private static List<Sample> samples = List.of();
    private static long received;

    private RecallVisuals() {}

    public record Sample(int id, String uuid, int side, int remaining, int arrival) {
        public float channelProgress(double age) {
            if (remaining < 0 || age > 20) return -1;
            return (float)(1 - RecallTiming.remaining(remaining, age) / RecallTiming.CHANNEL);
        }

        public float arrivalProgress(double age) {
            if (arrival < 0 || arrival + age >= RecallTiming.ARRIVAL) return -1;
            return (float)((arrival + age) / RecallTiming.ARRIVAL);
        }
    }

    static void clear() { samples = List.of(); }

    static void update(JsonObject state) {
        clear();
        received = MatchClient.visualNanos(System.nanoTime());
        if (!ClientRoster.object(state, "fog").has("mask")) return;
        var points = ClientRoster.object(state, "units").getAsJsonArray("points");
        if (points == null) return;
        var next = new ArrayList<Sample>();
        String self = ClientRoster.string(state, "self", "");
        for (var raw : points) {
            if (!raw.isJsonObject()) continue;
            JsonObject row = raw.getAsJsonObject();
            if (!(row.has("recall") || row.has("arrival")) || !"hero".equals(ClientRoster.string(row, "k", ""))) continue;
            int id = (int)ClientRoster.number(row, "id", -1);
            int side = (int)ClientRoster.number(row, "side", -1);
            String uuid = ClientRoster.string(row, "uuid", "");
            if (id < 0 || side < 0 || side > 1 || uuid.isBlank()) continue;
            int ticks = (int)ClientRoster.number(row, "recall", -1);
            int arrival = (int)ClientRoster.number(row, "arrival", -1);
            if (ticks > 0 && ticks <= RecallTiming.CHANNEL) arrival = -1;
            else if (arrival >= 0 && arrival < RecallTiming.ARRIVAL) ticks = -1;
            else continue;
            var sample = new Sample(id, uuid, side, ticks, arrival);
            if (uuid.equals(self)) next.addFirst(sample);
            else next.add(sample);
        }
        samples = List.copyOf(next);
    }

    public static List<Sample> visible() { return samples; }
    public static double age() {
        return Math.max(0, (MatchClient.visualNanos(System.nanoTime()) - received) / 50_000_000d);
    }

    /** -1 means idle, cancelled, finished or no longer visible. */
    public static float progress(int entityId) {
        for (var sample : samples) if (sample.id == entityId) return sample.channelProgress(age());
        return -1;
    }
}
