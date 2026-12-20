package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One marksman's attack counters and pending bolts. All windows use the room's combat clock. */
final class MarksmanGear implements GearEffect {
    private static final String BLOOD = "bloodthirster";
    private static final String RUINED = "ruined_king";
    private static final String RAPID = "rapidfire";
    private static final String RAGE = "guinsoo";
    private static final String TERMINUS = "terminus";
    private static final int CHAIN_LIMIT = 6;
    private final Rageblade rage = new Rageblade();
    private final Balance balance = new Balance();
    private final ThreeHits siphon = new ThreeHits();
    private final List<Bolt> bolts = new ArrayList<>(4);
    private int kraken;
    private double energy;
    private Vec3 previous;
    private long decayAfter;
    private boolean discharging;
    private ServerPlayer executing;

    static double growth(int level) { return Math.clamp(level - 1, 0, 17) / 17d; }
    static double krakenDamage(int level, boolean ranged, double hpRatio) {
        return (150 + 50 * growth(level)) * (ranged ? .8 : 1) * (1.5 - .5 * Math.clamp(hpRatio, 0, 1));
    }
    static double bloodCap(int level) { return 50 + 115 * growth(level); }
    static double overheal(double attempted, double remaining, double current, int level) {
        return Math.min(bloodCap(level), Math.max(0, current) + Math.max(0, attempted - Math.max(0, remaining)));
    }
    static boolean executable(double health, double max) { return health > 0 && health < max * .05; }
    static boolean inflictsWounds(String type) { return "physical".equals(type) || type.startsWith("physical_"); }
    static double essence(double bonusAd) { return 15 + .1 * Math.max(0, bonusAd); }
    static double rapidRange(double reach) { return Math.clamp(reach * .35, 0, 1.5); }
    static double energized(double current, double distance, boolean attack) {
        // One charge per 24 game units, plus six per attack. Ignore respawn/recall teleports.
        double movement = distance > 0 && distance <= 6 ? distance * (100d / 24) : 0;
        double result = current + movement + (attack ? 6 : 0);
        return result >= 100 - 1e-8 ? 100 : result;
    }
    static double bladeDamage(double hp, boolean ranged) { return Math.max(0, hp) * (ranged ? .05 : .08); }
    static double toothDamage(double ap) { return 15 + .15 * Math.max(0, ap); }

    static final class ThreeHits {
        private UUID last;
        private int count;
        private long until;
        boolean hit(UUID id, long now, long window) {
            if (!id.equals(last) || now >= until) count = 0;
            last = id;
            until = now + window;
            if (++count < 3) return false;
            clear();
            return true;
        }
        void clear() { last = null; count = 0; until = 0; }
    }

    static final class Rageblade {
        private int stacks, afterCap;
        private long until;
        boolean attack(long now, long window) {
            if (now >= until) clear();
            until = now + window;
            if (stacks < 4) { stacks++; return false; }
            if (++afterCap < 3) return false;
            afterCap = 0;
            return true;
        }
        double speed() { return .08 * stacks; }
        void clear() { stacks = 0; afterCap = 0; until = 0; }
    }

    static final class Balance {
        private int light, dark;
        private boolean nextDark;
        private long until;
        void hit(long now, long window) {
            if (now >= until) clear();
            if (nextDark) dark = Math.min(3, dark + 1);
            else light = Math.min(3, light + 1);
            nextDark = !nextDark;
            until = now + window;
        }
        double resist(int level) { return (7 + growth(level)) * light; }
        double penetration() { return dark / 10d; }
        void clear() { light = 0; dark = 0; nextDark = false; until = 0; }
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        if (worn) {
            if (RAPID.equals(id)) previous = g.p.position();
            return;
        }
        switch (id) {
            case "kraken" -> kraken = 0;
            case BLOOD -> removeBlood(g);
            case RUINED -> siphon.clear(); // The shared 15-second cooldown survives a repurchase.
            case RAPID -> {
                energy = 0;
                previous = null;
                g.bonus(RAPID, "attack_range", 0, .05);
            }
            case RAGE -> {
                rage.clear();
                g.bonus(RAGE, "attack_speed", 0, .05);
            }
            case TERMINUS -> {
                balance.clear();
                applyBalance(g, .05);
            }
            case "hurricane" -> bolts.clear();
            default -> {}
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        kraken = 0;
        rage.clear();
        balance.clear();
        siphon.clear();
        energy = 0;
        previous = null;
        bolts.clear();
        contact = null;
        removeBlood(g);
    }

    @Override public void tick(Gear g) {
        if (g.has(RAPID)) {
            Vec3 pos = g.p.position();
            if (previous != null) energy = energized(energy, pos.subtract(previous).horizontalDistance(), false);
            previous = pos;
            if (energy >= 100) g.bonus(RAPID, "attack_range", rapidRange(g.base("attack_range")), .15);
        }
        if (rage.stacks != 0 && g.now >= rage.until) rage.clear();
        if (balance.light != 0 && g.now >= balance.until) balance.clear();
        if (siphon.count != 0 && g.now >= siphon.until) siphon.clear();
        if (g.has(BLOOD) && g.now >= decayAfter) {
            var shield = blood(g);
            if (shield != null) {
                shield.amount = Math.max(shield.reserved, shield.amount - bloodCap(g.level()) / 200);
                if (shield.amount <= 0) ArenaShields.layers(g.p); // prune this layer and update its visual
            }
        }
        while (!bolts.isEmpty() && g.now >= bolts.getFirst().due) land(g, bolts.removeFirst());
    }

    private static ArenaShields.Layer blood(Gear g) {
        for (var layer : ArenaShields.layers(g.p))
            if (layer.source == g.p && BLOOD.equals(layer.key)) return layer;
        return null;
    }

    private static void removeBlood(Gear g) {
        var layer = blood(g);
        if (layer != null) {
            layer.amount = 0;
            ArenaShields.layers(g.p);
        }
    }

    /** Called immediately before the real self heal. Absorbed damage never enters this amount. */
    void lifesteal(Gear g, double raw) {
        if (raw <= 0 || !g.has(BLOOD)) return;
        double attempted = raw * (1 + Math.max(0, g.stat("heal_shield_power"))) * ArenaStatuses.recovery(g.p);
        double missing = g.p.getMaxHealth() - g.p.getHealth();
        if (attempted <= missing) return;
        var shield = blood(g);
        double have = shield == null ? 0 : shield.amount;
        double amount = overheal(attempted, missing, have, g.level());
        if (amount <= have) return;
        // Already accounted for healing modifiers; use a dedicated, capped, non-expiring layer.
        ArenaShields.add(g.p, g.p, amount, 0, "decay", 0, 1, g.now, "", BLOOD, "universal",
                "replace", false, "饮血剑 · 过量治疗", false);
        decayAfter = g.now + g.ticks(25);
    }

    @Override public void hurt(Gear g, GearHit h, double dealt) {
        if (g.has(BLOOD) && dealt > 0) decayAfter = g.now + g.ticks(25);
    }

    private void applyBalance(Gear g, double seconds) {
        double light = balance.resist(g.level()), dark = balance.penetration();
        g.bonus(TERMINUS, "armor", light, seconds);
        g.bonus(TERMINUS, "magic_resist", light, seconds);
        g.bonus(TERMINUS, "armor_penetration_percent", dark, seconds);
        g.bonus(TERMINUS, "magic_penetration_percent", dark, seconds);
    }

    private record Contact(UUID target, long at, double hp) {}
    private Contact contact;

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        // Capture pre-impact HP without advancing counters on a parry, a dodge or a rejected hit.
        if (h.basic() && !h.proc() && !h.siege() && (g.has(RUINED) || g.has("kraken")))
            contact = new Contact(h.target().getUUID(), g.now, h.target().getHealth());
        return amount;
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.proc() || h.siege()) return;
        if (g.has(BLOOD)) decayAfter = g.now + g.ticks(25);
        LivingEntity target = h.target();
        if (inflictsWounds(h.kind())) wound(g, target);
        if (h.basic()) {
            double before = contact != null && contact.at == g.now && contact.target.equals(target.getUUID())
                    ? contact.hp : Math.min(target.getMaxHealth(), target.getHealth() + dealt);
            contact = null;
            if (g.has("essence")) g.mana(essence(g.bonus("attack_damage")));
            boolean doubled = false;
            if (g.has(RAGE)) {
                doubled = rage.attack(g.now, g.ticks(3));
                g.bonus(RAGE, "attack_speed", rage.speed(), 3);
            }
            if (g.has(TERMINUS)) {
                balance.hit(g.now, g.ticks(5));
                applyBalance(g, 5);
            }
            boolean third = g.has("kraken") && ++kraken >= 3;
            if (third) kraken = 0;
            if (g.has("hurricane")) split(g, target, doubled);
            if (g.has(RAPID)) {
                boolean charged = energy >= 100;
                energy = charged ? 0 : energized(energy, 0, true);
                if (charged) {
                    g.bonus(RAPID, "attack_range", 0, .05);
                    if (enemy(g, target)) g.damage(target, 40, "magic");
                }
            }
            if (g.has(RUINED) && h.hero() && g.ready(RUINED) && enemy(g, target)
                    && siphon.hit(target.getUUID(), g.now, g.ticks(6))) {
                g.cd(RUINED, 15);
                g.buff(target, "slow", .30, 1);
                g.buff(g.p, "haste", .30, 1);
            }
            if (third && enemy(g, target))
                g.damage(target, krakenDamage(g.level(), g.ranged(), before / Math.max(1, target.getMaxHealth())), "physical");
            applyOnHit(g, target, before, false, doubled);
        }
        execute(g, target);
    }

    private static boolean enemy(Gear g, LivingEntity target) {
        return ArenaFields.recipient(g.p, target, "enemy");
    }

    /** All equipment damage, including those from other categories, reaches this hook once. */
    void afterProc(Gear g, LivingEntity target, String kind) {
        if (inflictsWounds(kind)) wound(g, target);
        if (!kind.contains("_execute")) execute(g, target);
    }

    private void execute(Gear g, LivingEntity target) {
        if (!(target instanceof ServerPlayer player) || executing == player || !g.has("collector") || !enemy(g, target)
                || !executable(target.getHealth(), target.getMaxHealth())) return;
        // Executing a champion may chain Statikk to another champion. Only suppress re-entry on this one.
        ServerPlayer prior = executing;
        executing = player;
        try {
            g.damage(target, target.getHealth() + target.getAbsorptionAmount() + ArenaStatuses.shieldAmount(target),
                    "true_execute");
        } finally {
            executing = prior;
        }
    }

    private static void wound(Gear g, LivingEntity target) {
        if (g.has("mortal") && enemy(g, target)) g.buff(target, "grievous", .4, 3);
    }

    static double magicDamage(boolean rage, boolean tooth, boolean balance, double ap) {
        return (rage ? 30 : 0) + (balance ? 30 : 0) + (tooth ? toothDamage(ap) : 0);
    }

    // Reapply attack effects only. A phantom strike or a bolt is not another attack:
    // it cannot charge Rapid Firecannon, split again, grant mana or advance Kraken.
    private static void applyOnHit(Gear g, LivingEntity target, double before, boolean split, boolean doubled) {
        boolean ruined = g.has(RUINED);
        boolean nashor = g.has("nashor");
        double magic = magicDamage(g.has(RAGE), nashor, g.has(TERMINUS), nashor ? g.ap() : 0);
        if (!ruined && magic <= 0 && !split) return;
        for (int i = 0; i < (doubled ? 2 : 1) && enemy(g, target); i++) {
            if (ruined) g.damage(target, bladeDamage(i == 0 ? before : target.getHealth(), g.ranged()), "physical");
            // FighterGear handles the primary strike from Wit's End.
            double extra = magic + ((split || i > 0) && g.has("wits_end") ? 45 : 0);
            if (extra > 0 && enemy(g, target)) g.damage(target, extra, "magic");
        }
    }

    private record Bolt(LivingEntity target, Vec3 from, double damage, boolean doubled, long due) {}

    private void split(Gear g, LivingEntity primary, boolean doubled) {
        Vec3 from = ArenaGeometry.actorCenter(g.p, g.p);
        double range = g.stat("attack_range");
        var secondary = g.enemies(primary.position(), 4.5).stream()
                .filter(t -> t != primary && enemy(g, t) && CombatVision.entity(g.p, t)
                        && ArenaGeometry.basicInRange(g.p, t, range)
                        && ArenaFields.sight(g.p, from, ArenaGeometry.actorCenter(g.p, t)))
                .sorted(Comparator.<LivingEntity>comparingDouble(t -> primary.distanceToSqr(t))
                        .thenComparingInt(LivingEntity::getId)).limit(2).toList();
        for (var t : secondary) {
            Vec3 to = ArenaGeometry.actorCenter(g.p, t);
            V19SignatureMechanics.fx(g.p, "ricochet", from, to.subtract(from), 5);
            bolts.add(new Bolt(t, from, .55 * g.ad(), doubled, g.now + g.ticks(.25)));
        }
    }

    private static void land(Gear g, Bolt bolt) {
        var target = bolt.target;
        if (!enemy(g, target) || !ArenaFields.sight(g.p, bolt.from, ArenaGeometry.actorCenter(g.p, target))
                || ArenaStatuses.interceptProjectile(g.p, target, bolt.from)) return;
        double before = target.getHealth();
        if (!g.damage(target, bolt.damage, "physical_projectile")) return;
        applyOnHit(g, target, before, true, bolt.doubled);
    }

    @Override public void kill(Gear g, LivingEntity target) {
        if (!(target instanceof ServerPlayer)) discharge(g, target, 60);
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        // Collector's 25 gold belongs to the killer in the room economy, not to assistants.
        discharge(g, victim, 185);
    }

    private void discharge(Gear g, LivingEntity victim, double damage) {
        if (discharging || !g.has("statikk") || victim == null || victim.level() != g.p.level()) return;
        discharging = true;
        try {
            var visited = new HashSet<UUID>();
            visited.add(victim.getUUID());
            LivingEntity from = victim;
            for (int i = 0; i < CHAIN_LIMIT; i++) {
                Vec3 start = ArenaGeometry.actorCenter(g.p, from);
                LivingEntity next = g.enemies(from.position(), 5.5).stream()
                        .filter(t -> !visited.contains(t.getUUID()) && enemy(g, t) && CombatVision.entity(g.p, t)
                                && ArenaFields.sight(g.p, start, ArenaGeometry.actorCenter(g.p, t)))
                        .min(Comparator.<LivingEntity>comparingDouble(t -> t.position().distanceToSqr(start))
                                .thenComparingInt(LivingEntity::getId)).orElse(null);
                if (next == null) break;
                visited.add(next.getUUID());
                V19SignatureMechanics.fx(g.p, "arc", start, ArenaGeometry.actorCenter(g.p, next).subtract(start), 7);
                g.damage(next, damage, "magic");
                from = next;
            }
        } finally {
            discharging = false;
        }
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has("kraken")) out.addProperty("kraken", "海妖 " + kraken + "/3");
        if (g.has(BLOOD)) {
            var shield = blood(g);
            out.addProperty(BLOOD, "护盾 " + Math.round(shield == null ? 0 : shield.amount) + "/" + Math.round(bloodCap(g.level())));
        }
        if (g.has(RAPID)) out.addProperty(RAPID, energy >= 100 ? "盈能就绪" : "盈能 " + (int)energy + "/100");
        if (g.has(RUINED)) out.addProperty(RUINED, g.ready(RUINED) ? "夺速 " + siphon.count + "/3"
                : "夺速冷却 " + (long)Math.ceil(g.left(RUINED) / (double)g.ticks(1)) + " 秒");
        if (g.has(RAGE)) out.addProperty(RAGE, "狂怒 " + rage.stacks + "/4" + (rage.stacks == 4 ? " · 双击 " + rage.afterCap + "/3" : ""));
        if (g.has(TERMINUS)) out.addProperty(TERMINUS, "光明 " + balance.light + "/3 · 黑暗 " + balance.dark + "/3");
    }
}
