package dev.mobarena.core;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

/** Shared, validated combat definitions. IDs are the keys of the containing maps. */
public final class Model {
    private Model() {}

    public record Catalog(
            int version,
            Map<String, Profession> professions,
            Map<String, Buff> buffs,
            Map<String, Visual> visuals,
            Map<String, JsonObject> models) {}

    public record Profession(
            String name,
            String description,
            String icon,
            boolean hidden,
            List<String> skins,
            Map<String, Double> stats,
            Map<String, Double> growth,
            Resource resource,
            Progression progression,
            Map<String, Skill> skills,
            String attackVisual, Weapon weapon) {
        String baseId(int slot) {
            for (var entry : skills.entrySet()) {
                var skill = entry.getValue();
                if (skill.trigger().equals("cast") && skill.slot() == slot) return entry.getKey();
            }
            return null;
        }
    }

    public record Weapon(String name, String model, String mode, String projectile,
                         double projectileSpeed, String damageType, String empoweredProjectile) {
        public Weapon(String name, String model, String mode) {
            this(name, model, mode, "arrow", 3, "physical", "");
        }
    }

    public record Resource(String type, double max, double regen) {}

    public record Progression(
            int maxLevel, int xpBase, int xpStep, List<Integer> xpToNext, int pointsPerLevel, int killXp) {
        /** Linear progression used by pre-0.7 configurations and API callers. */
        public Progression(int maxLevel, int xpBase, int xpStep, int pointsPerLevel, int killXp) {
            this(maxLevel, xpBase, xpStep, List.of(), pointsPerLevel, killXp);
        }

        public int requiredXp(int level) {
            return xpToNext.isEmpty() ? xpBase + (level - 1) * xpStep : xpToNext.get(level - 1);
        }
    }

    public record Skill(
            String name,
            String description,
            String trigger,
            int slot,
            int maxRank,
            int requiredLevel,
            int levelStep,
            double cooldown,
            double cost,
            int interval,
            Area area,
            Condition condition,
            List<Effect> effects,
            String activationBuff,
            String input) {}

    public record Area(
            String shape,
            String anchor,
            double radius,
            double length,
            double angle,
            double speed,
            int duration,
            int every,
            String hit,
            String obstacle,
            List<Waypoint> path,
            String outline,
            int delay,
            String castVisual,
            double innerRadius,
            double range,
            double originHeight, double centerRadius, Aura aura) {
        public Area(String shape, String anchor, double radius, double length, double angle, double speed,
                    int duration, int every, String hit, String obstacle, List<Waypoint> path, String outline,
                    int delay, String castVisual, double innerRadius, double range, double originHeight,
                    double centerRadius) {
            this(shape, anchor, radius, length, angle, speed, duration, every, hit, obstacle, path,
                    outline, delay, castVisual, innerRadius, range, originHeight, centerRadius, null);
        }
        public Area(String shape, String anchor, double radius, double length, double angle, double speed,
                    int duration, int every, String hit, String obstacle, List<Waypoint> path, String outline,
                    int delay, String castVisual, double innerRadius, double range, double originHeight) {
            this(shape, anchor, radius, length, angle, speed, duration, every, hit, obstacle, path,
                    outline, delay, castVisual, innerRadius, range, originHeight, 0);
        }
        public Area(String shape, String anchor, double radius, double length, double angle,
                double speed, int duration, int every, String hit, List<Waypoint> path,
                String outline, int delay, String castVisual, double innerRadius, double range) {
            this(shape, anchor, radius, length, angle, speed, duration, every, hit, "stop", path,
                    outline, delay, castVisual, innerRadius, range, -1);
        }
    }

    public record Aura(String falloff, double minMultiplier, int steps, int linger, String requiresBuff) {}

    public record Waypoint(int tick, double x, double y, double z) {}

    public record Condition(
            String type, String subject, String key, double value, List<Condition> children) {}

    public record Effect(
            String type,
            String target,
            String key,
            String tag,
            double amount,
            double perRank,
            double adRatio,
            double apRatio,
            int duration,
            int stacks, String shieldMode, double decayPerSecond, Condition condition) {}

    public record Buff(String name, int maxStacks, int duration, Map<String, Double> stats,
                       String description, String kind, String mechanic, double strength,
                       String visual, String color, String icon, int priority, boolean tenacity,
                       int interval) {
        public Buff(String name, int maxStacks, int duration, Map<String, Double> stats) {
            this(name, maxStacks, duration, stats, "", stats.values().stream().anyMatch(value -> value < 0) ? "debuff" : "buff", "none", 0, "", "#86D5B2",
                    "PAPER", 20, false, 20);
        }
    }

    /** Immutable view of the same active state used by combat; -1 denotes a persistent stance. */
    public record StatusView(String key, String name, String description, String kind, String mechanic,
                             long remainingTicks, int stacks, double strength, String visual,
                             String color, String icon, int priority, double statScale) {
        public StatusView(String key, String name, String description, String kind, String mechanic,
                          long remainingTicks, int stacks, double strength, String visual,
                          String color, String icon, int priority) {
            this(key, name, description, kind, mechanic, remainingTicks, stacks, strength, visual, color, icon, priority, 1);
        }
    }

    public record Visual(
            String name,
            String particle,
            String color,
            String sound,
            String pattern,
            int count,
            double size,
            int duration) {}
}
