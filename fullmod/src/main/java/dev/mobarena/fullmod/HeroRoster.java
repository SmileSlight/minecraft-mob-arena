package dev.mobarena.fullmod;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Shared combat tuning for both sides of the mod, keyed by the original profession ID. */
public final class HeroRoster {
    private static final Map<String, Hero> HEROES = readRoster();
    public static final Hero SKELETON = Objects.requireNonNull(HEROES.get("skeleton"));

    public record Hero(String name, boolean ranged, double baseAttackSpeed, double attackSpeedGrowth,
                       double attackRange, String passive, Map<String, List<Double>> passiveValues) {
        public Hero {
            if (baseAttackSpeed <= 0 || attackSpeedGrowth < 0 || attackRange <= 0)
                throw new IllegalArgumentException("Invalid attack stats for " + name);
            passiveValues = Map.copyOf(passiveValues);
            for (var entry : passiveValues.entrySet()) {
                if (entry.getValue().size() != 4)
                    throw new IllegalArgumentException(name + "/" + entry.getKey() + " requires four values");
            }
        }
        public double attackSpeed(int level) {
            return baseAttackSpeed + attackSpeedGrowth * (Math.clamp(level, 1, 18) - 1);
        }
        public int passiveRank(int level) {
            if (level <= 0) return 0;
            return passiveValues.isEmpty() ? 1 : 1 + (Math.min(level, 18) - 1) / 5;
        }
        public double passiveValue(String key, int level) {
            var values = Objects.requireNonNull(passiveValues.get(key), name + "/" + key);
            int rank = passiveRank(level);
            return rank == 0 ? 0 : values.get(rank - 1);
        }
    }

    private static Map<String, Hero> readRoster() {
        var stream = Objects.requireNonNull(HeroRoster.class.getResourceAsStream("/data/mobarena/hero_roster.json"));
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return Map.copyOf(new Gson().fromJson(reader, new TypeToken<Map<String, Hero>>() {}));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read hero roster", e);
        }
    }

    public static Hero hero(String id) { return Objects.requireNonNull(HEROES.get(id), id); }
    private HeroRoster() {}
}
