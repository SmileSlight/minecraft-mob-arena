package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.match.HeroRoles;
import dev.mobarena.fullmod.match.MatchItems;
import dev.mobarena.fullmod.match.RuneBook;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Identity and shared state for one locked page. The modules in Gear own its individual procs. */
final class RuneEffects {
    final RuneBook.Rune stone;
    private final Set<String> chosen = new HashSet<>();
    private final Map<String, Contact> casts = new HashMap<>();
    private int layers, expires, duration;
    private boolean wasHidden;

    RuneEffects(String code) {
        var page = RuneBook.chosen(code);
        stone = page.isEmpty() ? null : page.getFirst();
        for (var rune : page) chosen.add(rune.id());
    }
    boolean has(String id) { return chosen.contains(id); }

    // AoE counts once per cast for Conqueror. Electrocute and Phase Rush track each victim.
    static final class Contact {
        private final Set<UUID> victims = new HashSet<>();
        boolean first, independent;
        void land(UUID victim) {
            first = victims.isEmpty();
            independent = victims.add(victim);
        }
    }
    void cast(String id) { casts.remove(id); }
    void land(GearHit hit) {
        if (hit.spell() && hit.hero()) casts.computeIfAbsent(hit.skill(), k -> new Contact()).land(hit.target().getUUID());
    }
    boolean independent(Gear g, GearHit h) {
        var state = casts.get(h.skill());
        return h.basic() || h.spell() && state != null && state.independent;
    }
    boolean firstContact(Gear g, GearHit h) {
        var state = casts.get(h.skill());
        return h.basic() || h.spell() && state != null && state.first;
    }
    void display(Gear g, String id, int count, double seconds) {
        if (stone == null || !stone.id().equals(id)) return;
        layers = Math.max(0, count);
        int ticks = (int)Math.ceil(seconds * 20);
        int deadline = seconds <= 0 ? Integer.MAX_VALUE : g.room.age() + ticks;
        if (deadline != expires) duration = Math.max(0, ticks);
        expires = deadline;
    }
    void clear(String id) {
        if (stone != null && stone.id().equals(id)) layers = expires = 0;
    }
    int remaining(int now) { return expires == Integer.MAX_VALUE ? 0 : Math.max(0, expires - now); }
    int duration() { return duration; }
    int layers(int now) { return now < expires ? layers : 0; }
    void died() {
        wasHidden = false;
        casts.clear();
        if (expires != Integer.MAX_VALUE) layers = expires = 0;
    }
    void summoned(Gear g, String id, int seconds) { g.effect(SorceryRunes.class).summoned(g,id,seconds); }
    void dash(Gear g) { if (has("sudden")) g.effect(DominationRunes.class).dash(g); }
    void tick(Gear g) {
        if (!has("sudden")) return;
        boolean hidden = g.p.isInvisible() || ArenaStatuses.has(g.p,"camouflage") || ArenaStatuses.has(g.p,"invisible");
        if (wasHidden && !hidden) dash(g);
        wasHidden = hidden;
    }
    static double scale(Gear g, double min, double max) {
        return min + (max - min) * (Math.clamp(g.level(), 1, 18) - 1) / 17d;
    }
    // Use purchased stats only, so adding adaptive points cannot flip the decision on the next refresh.
    boolean prefersAp(Gear g) {
        double ad = 0, ap = 0;
        for (String id : g.inventory()) {
            var item = MatchItems.find(id);
            if (item == null) continue;
            ad += item.stats().getOrDefault("attack_damage", 0d);
            ap += item.stats().getOrDefault("ability_power", 0d);
        }
        if (ad != ap * .6) return ad < ap * .6;
        String role = HeroRoles.profession(ArenaServer.heroId(g.p));
        return role.equals("法师") || role.equals("辅助") || g.base("ability_power") >= 30;
    }
    void adaptive(Gear g, Map<String,Double> stats, double force) { addForce(stats, force, prefersAp(g)); }
    boolean adaptive(Gear g, LivingEntity target, double amount) {
        return g.damage(target,amount,prefersAp(g) ? "magic" : "physical");
    }
    static void addForce(Map<String,Double> stats, double force, boolean ap) {
        stats.merge(ap ? "ability_power" : "attack_damage", force * (ap ? 1 : .6), Double::sum);
    }
    void shards(Map<String,Double> extra, int level, boolean ap) {
        for (var id : chosen) switch (id) {
            case "adaptive1", "adaptive2" -> addForce(extra,9,ap);
            case "attack_speed" -> extra.merge("attack_speed",.10,Double::sum);
            case "haste" -> extra.merge("ability_haste",8d,Double::sum);
            case "move_speed" -> extra.merge("move_speed",.025,Double::sum);
            case "health" -> extra.merge("health",65d,Double::sum);
            case "tenacity" -> {
                extra.merge("tenacity",.15,Double::sum);
                extra.merge("slow_resist",.15,Double::sum);
            }
            case "scaling2", "scaling3" -> extra.merge("health",10d * Math.clamp(level,1,18),Double::sum);
            case "revitalize" -> extra.merge("heal_shield_power",.05,Double::sum);
            default -> {}
        }
    }

    static boolean selected(LivingEntity p, String id) {
        Gear gear = p instanceof ServerPlayer player ? SeasonGear.get(player) : null;
        return gear != null && gear.runes.has(id);
    }
    static double aidBonus(ServerPlayer source, LivingEntity target) {
        return target.getHealth() < target.getMaxHealth() * .4 && selected(source,"revitalize") ? .1 : 0;
    }
}
