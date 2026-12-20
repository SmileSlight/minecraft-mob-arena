package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.combat.engine.damage.DamageMath;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One fighter inventory per participant. Read-only damage previews never spend on-hit effects. */
final class FighterGear implements GearEffect {
    private static final String TRINITY = "trinity", CLEAVER = "cleaver", SUNDERED = "sundered",
            STERAK = "sterak", DANCE = "dance", MAW = "maw", RAVENOUS = "ravenous", TITANIC = "titanic",
            STRIDE = "stride", SHOJIN = "shojin", HULL = "hullbreaker", HEX = "hexplate",
            SCIMITAR = "scimitar", ANGEL = "guardian_angel", WITS = "wits_end";
    private static final String SHRED = "gear_cleaver";
    private static final Set<String> REMOVABLE = Set.of("slow", "root", "tether", "grounded", "stun",
            "silence", "disarm", "suppression", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private boolean spellblade, colossal;
    private int hullHits, focus;
    private long focusUntil, reviveAt, sterakAt = -1;
    private final Bleeds<ServerPlayer> debts = new Bleeds<>();

    /** Six half-second installments per hit. Keep the attacker even for overlapping hits and delayed frames. */
    static final class Bleeds<T> {
        private record Wound<T>(T source, long start, long step, double total, int paid) {}
        private final List<Wound<T>> wounds = new ArrayList<>();
        void defer(T source, long now, long step, double amount) {
            if (amount > 0 && Double.isFinite(amount))
                wounds.add(new Wound<>(source, now, Math.max(1, step), amount, 0));
        }
        Map<T, Double> collect(long now) {
            if (wounds.isEmpty()) return Map.of();
            var due = new LinkedHashMap<T, Double>();
            for (var it = wounds.listIterator(); it.hasNext();) {
                var w = it.next();
                int paid = (int) Math.clamp((now - w.start) / w.step, 0L, 6L);
                if (paid <= w.paid) continue;
                due.merge(w.source, (paid - w.paid) * w.total / 6, Double::sum);
                if (paid == 6) it.remove();
                else it.set(new Wound<>(w.source, w.start, w.step, w.total, paid));
            }
            return due;
        }
        double remaining() {
            double amount = 0;
            for (var w : wounds) amount += w.total * (6 - w.paid) / 6;
            return amount;
        }
        void clear() { wounds.clear(); }
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        if (worn) return;
        // Selling items cancels readied attacks, never the debt or the item's cooldown.
        switch (id) {
            case TRINITY -> spellblade = false;
            case TITANIC -> colossal = false;
            case HULL -> hullHits = 0;
            case SHOJIN -> focus = 0;
            default -> {}
        }
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (g.has(STERAK)) extra.merge("attack_damage", .45 * g.base("attack_damage"), Double::sum);
    }

    @Override public void cast(Gear g, String skill, int slot) {
        if (g.has(TRINITY) && g.ready(TRINITY)) spellblade = true;
        if (slot == 3 && g.has(HEX) && g.ready(HEX)) {
            g.cd(HEX, 30);
            g.bonus(HEX, "attack_speed", .30, 8);
            g.bonus(HEX, "move_speed", .15, 8);
        }
    }

    private static String sunderedKey(LivingEntity target) { return SUNDERED + "/" + target.getUUID(); }

    @Override public boolean crit(Gear g, LivingEntity target) {
        return target instanceof ServerPlayer && target != g.p && g.has(SUNDERED) && g.ready(sunderedKey(target));
    }

    static double effectiveArmor(double raw, int stacks) {
        return raw > 0 ? raw * (1 - Math.clamp(stacks, 0, 5) * .06) : raw;
    }

    static double armor(LivingEntity target, double raw) {
        return effectiveArmor(raw, ArenaStatuses.stacks(target, SHRED));
    }

    static double hullDamage(double baseAd, double hp, boolean siege) {
        return (1.2 * baseAd + .05 * hp) * (siege ? 2 : 1);
    }

    static double titanicDamage(double hp, boolean active, boolean cone) {
        return hp * (cone ? (active ? .08 : .03) : (active ? .04 : .01));
    }

    int focus(long now) { return now < focusUntil ? focus : 0; }

    void stackFocus(long now, long duration) {
        focus = Math.min(4, focus(now) + 1);
        focusUntil = now + duration;
    }

    private double physicalOnHit(Gear g, GearHit h) {
        double extra = spellblade && g.has(TRINITY) ? 2 * g.base("attack_damage") : 0;
        if (hullHits == 4 && (h.siege() || h.hero()) && g.has(HULL))
            extra += hullDamage(g.base("attack_damage"), g.hp(), h.siege());
        if (!h.siege() && g.has(TITANIC)) extra += titanicDamage(g.hp(), colossal, false);
        return extra;
    }

    @Override public double outgoing(Gear g, GearHit h, double amount) {
        if (h.proc()) return amount;
        if (!h.basic()) return h.spell() && g.has(SHOJIN) ? amount * (1 + .03 * focus(g.now)) : amount;
        if (crit(g, h.target())) amount *= 1.75 / (h.critical() ? Math.max(1, g.stat("crit_multiplier")) : 1);
        // Append uncrittable physical procs after the crit roll. Nonphysical attacks pay separately.
        if (h.siege() || "physical".equals(h.kind())) amount += physicalOnHit(g, h);
        return amount;
    }

    @Override public void hit(Gear g, GearHit h, double dealt) {
        if (dealt <= 0 || h.proc()) return;
        if (!h.siege() && "physical".equals(h.kind()) && g.has(CLEAVER)) {
            g.buff(h.target(), SHRED, .06, 6);
            g.bonus(CLEAVER, "move_speed", 20.0 / 340, 2);
        }
        if (!h.basic()) {
            if (h.spell() && g.has(SHOJIN)) stackFocus(g.now, g.ticks(6));
            return;
        }
        double separate = h.siege() || "physical".equals(h.kind()) ? 0 : physicalOnHit(g, h);
        if (g.has(TRINITY)) {
            g.bonus(TRINITY, "move_speed", 20.0 / 340, 2);
            if (spellblade) {
                spellblade = false;
                g.cd(TRINITY, 1.5);
            }
        }
        if (g.has(HULL)) hullHits = (hullHits + 1) % 5;
        if (h.siege()) return;
        LivingEntity primary = h.target();
        if (crit(g, primary)) {
            g.cd(sunderedKey(primary), 8);
            g.heal(g.base("attack_damage") + .06 * Math.max(0, g.hp() - g.p.getHealth()));
        }
        if (separate > 0) g.damage(primary, separate, "physical");
        if (g.has(WITS)) g.damage(primary, 45, "magic");
        cleave(g, primary);
    }

    /** A 90-degree sector beyond the primary victim, independent of vertical model offsets. */
    static boolean behind(Vec3 attacker, Vec3 primary, Vec3 other) {
        double dx = primary.x - attacker.x, dz = primary.z - attacker.z;
        double ox = other.x - primary.x, oz = other.z - primary.z;
        double along = dx * ox + dz * oz;
        return along > 0 && along >= Math.abs(dx * oz - dz * ox);
    }

    private void cleave(Gear g, LivingEntity primary) {
        boolean titanic = g.has(TITANIC);
        double radial = (g.has(RAVENOUS) ? (g.ranged() ? .20 : .40) : 0) + (g.has(STRIDE) ? .40 : 0);
        if (radial == 0 && !titanic) return;
        double cone = titanic ? titanicDamage(g.hp(), colossal, true) : 0;
        colossal = false;
        Vec3 center = primary.position();
        for (var other : g.enemies(center, 3.5)) {
            if (other == primary) continue;
            double extra = radial * g.ad();
            if (cone > 0 && behind(g.p.position(), center, other.position())) extra += cone;
            if (extra > 0) g.damage(other, extra, "physical");
        }
    }

    static boolean canRemove(String mechanic) { return mechanic != null && REMOVABLE.contains(mechanic); }

    @Override public boolean active(Gear g, String id) {
        if (!g.has(id)) return false;
        switch (id) {
            case TITANIC -> {
                if (colossal) return false;
                colossal = true;
            }
            case RAVENOUS, STRIDE -> {
                boolean stride = STRIDE.equals(id);
                int heroes = 0;
                double stolen = 0, damage = .80 * g.ad();
                for (var unit : g.enemies(g.p.position(), stride ? 4.5 : 3.5)) {
                    double before = unit.getHealth() + unit.getAbsorptionAmount();
                    if (!g.damage(unit, damage, "physical")) continue;
                    if (stride) {
                        if (unit instanceof ServerPlayer) heroes++;
                        g.buff(unit, "slow", .35, 3);
                    } else {
                        double after = unit instanceof ServerPlayer hero && MatchParticipant.waiting(hero)
                                ? 0 : unit.getHealth() + unit.getAbsorptionAmount();
                        stolen += Math.max(0, before - after);
                    }
                }
                if (heroes > 0) g.bonus(STRIDE, "move_speed", heroes * .35, 3);
                if (stolen > 0) {
                    double heal = stolen * Math.clamp(g.stat("life_steal"), 0, 1);
                    if (heal > 0) {
                        g.effect(MarksmanGear.class).lifesteal(g, heal);
                        g.heal(heal);
                    }
                }
            }
            case SCIMITAR -> {
                // Normal cleanse spares suppression and removes airborne. Quicksilver is the reverse.
                boolean pulling = ArenaStatuses.has(g.p, "grab") && !ArenaStatuses.has(g.p, "airborne");
                for (var value : ArenaStatuses.reading(g.p)) {
                    var row = value.getAsJsonObject();
                    if (row.has("shieldType")) continue;
                    String key = ArenaJson.str(row, "id", "");
                    if (canRemove(ArenaJson.str(ArenaCatalog.snapshot().buff(key), "mechanic", "")))
                        ArenaStatuses.remove(g.p, key);
                }
                if (pulling) ServerMotion.cancel(g.p);
                else ServerMotion.stopSteering(g.p);
                g.bonus(SCIMITAR, "move_speed", .50, 1.5);
            }
            default -> { return false; }
        }
        return true;
    }

    static boolean crossesThreshold(double current, double max, double loss) {
        return loss > 0 && current > 0 && current - loss <= max * .30;
    }

    /** A Lifeline shield must be installed before the triggering hit reserves its shield budget. */
    static double projectedLoss(Gear g, GearHit h, double amount) {
        for (var layer : ArenaShields.layers(g.p)) {
            if (layer.projectileOnly || !layer.type.matches(h.kind(), h.spell(), false)) continue;
            if (!layer.capacity()) {
                if (layer.charges > layer.reservedCharges) return 0;
            } else amount -= Math.max(0, layer.amount - layer.reserved);
        }
        if (amount <= 0) return 0;
        if (!"true".equals(h.kind())) {
            boolean physical = "physical".equals(h.kind());
            double resistance = physical ? armor(g.p, g.stat("armor")) : g.stat("magic_resist");
            if (h.source() != null) {
                var attacking = SeasonGear.get(h.source());
                if (attacking != null) {
                    String pen = physical ? "armor_penetration" : "magic_penetration";
                    resistance = resistance * (1 - Math.clamp(attacking.stat(pen + "_percent"), 0, 1))
                            - Math.max(0, attacking.stat(pen));
                }
            }
            amount *= DamageMath.resistanceMultiplier(resistance);
        }
        if (g.has(DANCE)) amount -= deferred(amount, g.ranged(), h.kind());
        return Math.max(0, amount - g.p.getAbsorptionAmount());
    }

    @Override public double incoming(Gear g, GearHit h, double amount) {
        boolean sterak = g.has(STERAK) && g.ready(STERAK);
        boolean maw = "magic".equals(h.kind()) && g.has(MAW) && g.ready(MAW);
        if ((!sterak && !maw) || !crossesThreshold(g.p.getHealth(), g.hp(), projectedLoss(g, h, amount)))
            return amount;
        if (maw && ArenaStatuses.shield(g.p, g.p, 200 + 1.50 * Math.max(0, g.bonus("attack_damage")),
                60, "timed", 0, 0, g.now, "", MAW, "magic", "replace", false)) {
            g.cd(MAW, 90);
            g.bonus(MAW, "life_steal", .10, 5);
            g.bonus(MAW, "spell_vamp", .10, 5);
        }
        if (sterak) {
            double amountShield = .60 * Math.max(0, g.bonus("health"));
            if (ArenaStatuses.shield(g.p, g.p, amountShield, 90, "timed", 0, 0, g.now, "",
                    STERAK, "universal", "replace", false)) {
                g.cd(STERAK, 90);
                sterakAt = g.now;
            }
        }
        return amount;
    }

    static double deferred(double amount, boolean ranged, String kind) {
        // Do not defer Death's Dance's own true damage or turn executes into delayed kills.
        return "true".equals(kind) ? 0 : Math.max(0, amount) * (ranged ? .10 : .30);
    }

    @Override public double mitigated(Gear g, GearHit h, double amount) {
        if (amount <= 0 || !g.has(DANCE)) return amount;
        double debt = deferred(amount, g.ranged(), h.kind());
        if (debt > 0) debts.defer(h.source(), g.now, g.ticks(.5), debt);
        return amount - debt;
    }

    @Override public void takedown(Gear g, ServerPlayer victim, boolean assist) {
        if (g.has(DANCE)) {
            debts.clear();
            g.heal(.75 * Math.max(0, g.bonus("attack_damage")));
        }
    }

    /** Called only for a lethal hit not already prevented by the hero's intrinsic passive. */
    boolean preventDeath(Gear g) {
        if (reviveAt > 0) return true;
        if (!g.has(ANGEL) || !g.ready(ANGEL)) return false;
        // Clear outstanding damage and control before installing the stasis action lock.
        ArenaStatuses.cleanse(g.p, "debuff");
        if (!g.stasis(4)) return false;
        g.cd(ANGEL, 300);
        reviveAt = g.now + g.ticks(4);
        debts.clear();
        g.p.setHealth(1);
        g.p.setAbsorptionAmount(0);
        MatchRooms.cancelRecall(g.p);
        return true;
    }

    @Override public void tick(Gear g) {
        if (reviveAt > 0) {
            if (g.now >= reviveAt) {
                reviveAt = 0;
                g.p.setHealth((float) Math.clamp(.50 * g.base("health"), 1, g.hp()));
                g.mana(g.base("mana"));
            }
            return;
        }
        if (sterakAt >= 0) {
            // Decay against elapsed match time rather than the server's global second boundary.
            long duration = g.ticks(4.5);
            long elapsed = Math.max(0, g.now - sterakAt);
            sterakAt = -1;
            for (var layer : ArenaShields.layers(g.p)) {
                if (layer.source != g.p || !STERAK.equals(layer.key)) continue;
                double delta = elapsed * layer.maximum / duration;
                layer.amount = Math.max(layer.reserved, layer.amount - delta);
                if (layer.amount > 0) sterakAt = g.now;
                else ArenaShields.layers(g.p);
            }
        }
        for (var payment : debts.collect(g.now).entrySet()) {
            if (reviveAt > 0 || !g.p.isAlive() || MatchParticipant.waiting(g.p)) break;
            ArenaServer.transferDamage(g.p, payment.getKey(), "true", payment.getValue());
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        debts.clear();
        spellblade = colossal = false;
        hullHits = focus = 0;
        sterakAt = -1;
        reviveAt = 0;
    }

    private static String cooldown(Gear g, String id) {
        return g.ready(id) ? "就绪" : "冷却 " + (long)Math.ceil((double) g.left(id) / g.ticks(1)) + " 秒";
    }

    @Override public void describe(Gear g, JsonObject out) {
        if (g.has(TRINITY)) out.addProperty(TRINITY, spellblade ? "下一次普攻附带咒刃" : "咒刃" + cooldown(g, TRINITY));
        if (g.has(SHOJIN)) out.addProperty(SHOJIN, "专注 " + focus(g.now) + "/4 · 技能增伤 " + (3 * focus(g.now)) + "%");
        if (g.has(HULL)) out.addProperty(HULL, "破舰 " + hullHits + "/5");
        if (g.has(DANCE)) out.addProperty(DANCE, "待结算流血 " + Math.round(debts.remaining()));
        if (g.has(TITANIC) && colossal) out.addProperty(TITANIC, "下一次普攻强化");
        if (g.has(STERAK)) out.addProperty(STERAK, "衰减护盾" + cooldown(g, STERAK));
        if (g.has(MAW)) out.addProperty(MAW, "魔法盾" + cooldown(g, MAW));
        if (g.has(HEX)) out.addProperty(HEX, "过载" + cooldown(g, HEX));
        if (g.has(ANGEL)) out.addProperty(ANGEL, reviveAt > 0 ? "正在复活" : "复活" + cooldown(g, ANGEL));
    }
}
