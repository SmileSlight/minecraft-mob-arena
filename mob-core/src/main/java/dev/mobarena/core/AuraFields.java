package dev.mobarena.core;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Source-scoped aura membership. Releasing a field never clears another field's same-name buff. */
final class AuraFields {
    @FunctionalInterface
    interface Admission {
        boolean accepts(LivingEntity target, Model.Effect effect);
    }

    @FunctionalInterface
    interface Application {
        boolean apply(LivingEntity target, Model.Effect effect, String lease, double multiplier);
    }

    private record Member(LivingEntity target, String lease) {}

    private static final class Field {
        final Player owner;
        final Model.Area area;
        final String scope;
        final Map<String, Member> members = new HashMap<>();

        Field(Player owner, Model.Area area, String scope) {
            this.owner = owner;
            this.area = area;
            this.scope = scope;
        }
    }

    private final SkillEngine engine;
    private final Map<Object, Field> fields = new IdentityHashMap<>();
    private long sequence;

    AuraFields(SkillEngine engine) {
        this.engine = engine;
    }

    boolean enabled(Player owner, Model.Area area) {
        return area.aura().requiresBuff().isEmpty()
                || engine.hasStatus(owner, area.aura().requiresBuff());
    }

    void scan(Object token, Player owner, Model.Skill skill, Location anchor, Vector direction,
              Admission admission, Application application) {
        Model.Area area = skill.area();
        if (!enabled(owner, area)) {
            stop(token, area.aura().linger());
            return;
        }
        Field field = fields.computeIfAbsent(token, ignored -> new Field(owner, area, "aura/" + ++sequence));
        Set<LivingEntity> targets = new LinkedHashSet<>(
                SkillSpace.targets(owner, area, anchor, anchor, direction, Set.of()));
        if (inside(owner, area, anchor, direction)) targets.add(owner);
        Set<String> seen = new LinkedHashSet<>();
        int index = 0;
        for (Model.Effect effect : skill.effects()) {
            String lease = field.scope + "/" + index++;
            if (!effect.type().equals("buff")) continue;
            for (LivingEntity target : targets) {
                if (fields.get(token) != field) return;
                if (!admission.accepts(target, effect)) continue;
                if (fields.get(token) != field) return;
                double scale = multiplier(area, anchor, target.getLocation());
                if (scale <= 0) continue;
                String key = target.getUniqueId() + "/" + lease;
                boolean changed = application.apply(target, effect, lease, scale);
                if (fields.get(token) != field) {
                    // A synchronous status callback can clear the field before this member is recorded.
                    release(new Member(target, lease), 0);
                    return;
                }
                if (changed || field.members.containsKey(key)) {
                    field.members.putIfAbsent(key, new Member(target, lease));
                    seen.add(key);
                }
            }
        }
        for (String key : new ArrayList<>(field.members.keySet())) {
            if (fields.get(token) != field) return;
            if (!seen.contains(key)) release(field.members.remove(key), area.aura().linger());
        }
    }

    /** Geometry-only exit checks run every tick; strength/conditions are sampled by area.every. */
    void check(Object token, Location anchor, Vector direction) {
        Field field = fields.get(token);
        if (field == null) return;
        if (!enabled(field.owner, field.area)) {
            stop(token, field.area.aura().linger());
            return;
        }
        for (String key : new ArrayList<>(field.members.keySet())) {
            if (fields.get(token) != field) return;
            Member member = field.members.get(key);
            if (member == null) continue;
            if (!member.target().isValid() || member.target().isDead()
                    || !member.target().getWorld().equals(anchor.getWorld())
                    || !field.owner.canSee(member.target())
                    || !inside(member.target(), field.area, anchor, direction))
                release(field.members.remove(key), field.area.aura().linger());
        }
    }

    private static boolean inside(LivingEntity entity, Model.Area area, Location anchor, Vector direction) {
        var box = entity.getBoundingBox();
        return SkillSpace.inside(area, anchor, anchor, direction, entity.getLocation(), box.getMinY(), box.getMaxY());
    }

    static double multiplier(Model.Area area, Location center, Location target) {
        Model.Aura aura = area.aura();
        if (aura.falloff().equals("none")) return 1;
        double dx = target.getX() - center.getX(), dz = target.getZ() - center.getZ();
        double dy = area.shape().equals("sphere") ? target.getY() - center.getY() : 0;
        double extent = Set.of("sphere", "ring").contains(area.shape())
                ? area.radius() : Math.max(area.length(), area.radius());
        double distance = Math.clamp(Math.sqrt(dx * dx + dy * dy + dz * dz) / extent, 0d, 1d);
        if (aura.falloff().equals("steps")) {
            distance = aura.steps() < 2 ? 0
                    : Math.min(aura.steps() - 1, Math.floor(distance * aura.steps())) / (aura.steps() - 1);
        }
        return 1 - (1 - aura.minMultiplier()) * distance;
    }

    void stop(Object token, int linger) {
        Field field = fields.remove(token);
        if (field != null) for (Member member : field.members.values()) release(member, linger);
    }

    void clear(Player owner) {
        for (Object token : new ArrayList<>(fields.keySet())) {
            Field field = fields.get(token);
            if (field != null && field.owner.equals(owner)) stop(token, 0);
        }
    }

    void close() {
        for (Object token : new ArrayList<>(fields.keySet())) stop(token, 0);
    }

    private void release(Member member, int linger) {
        if (member != null) engine.releaseAuraLease(member.target(), member.lease(), linger);
    }
}
