package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.data.ArenaCatalog;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** One holder per participant. Short effects live on their recipient, never in a global player map. */
final class SupportGear implements GearEffect {
    private static final Set<String> IMPAIR = Set.of("slow", "root", "tether", "stun", "suppression",
            "airborne", "grab", "charm", "fear", "taunt", "sleep");
    private static final Set<String> CLEANSE = Set.of("slow", "root", "tether", "grounded", "stun",
            "silence", "disarm", "grab", "charm", "fear", "taunt", "sleep", "blind", "attack_slow");
    private static final String LOCKET = "locket", MOON = "moonstone", VOW = "vow", ZAZ = "zaz";
    private static final List<String> PASSIVE_COOLDOWNS = List.of("bloodsong", "sleigh", "dreammaker", "zeke", ZAZ);
    private static final double REDEMPTION_RANGE = 55, REDEMPTION_RADIUS = 5.5, BURST_RADIUS = 2.75;
    private final Celestial guard = new Celestial();
    private final Dream bubbles = new Dream();
    private final Marks marks = new Marks();
    private final Blizzard storm = new Blizzard();
    private UUID knight, partner;
    private boolean bouncing, transferring;
    private long ardentUntil, bloodUntil, lightAt, burstAt;
    private Vec3 light, burst;
    private double burstPower;
    private ArenaShields.Layer fading;
    private long lastFade;
    private double regen;

    static boolean impairs(String status) { return status != null && IMPAIR.contains(status); }
    static boolean removable(String status) { return status != null && CLEANSE.contains(status); }
    static double scale(int level, double first, double last) {
        return first + (last - first) * (Math.clamp(level, 1, 18) - 1) / 17.0;
    }
    static double burstDamage(double ap, double maxHealth) { return 10 + .2 * ap + .03 * maxHealth; }
    static double bounce(double applied, boolean shield, double power) {
        // The originating aid already included heal/shield power. New targets apply their own modifiers.
        return applied * (shield ? .35 : .30) / (1 + Math.max(0, power));
    }
    static double fade(double maximum, double remaining, long elapsed, long lifetime) {
        return Math.max(0, remaining - maximum * Math.max(0, elapsed) / Math.max(1, lifetime));
    }

    static final class Celestial {
        private long readyAt, end;
        private boolean armed;
        void reset(long ready) { readyAt = ready; armed = false; end = 0; }
        boolean tick(long now, boolean fighting) {
            if (!armed && end == 0 && now >= readyAt && !fighting) armed = true;
            if (end == 0 || now < end) return false;
            end = 0;
            return true;
        }
        double incoming(long now, long window, long recharge, boolean hero, boolean ranged, double amount) {
            if (hero && armed) {
                armed = false;
                end = now + window;
                readyAt = now + recharge;
            }
            return now < end ? amount * (ranged ? .60 : .50) : amount;
        }
    }

    static final class Dream {
        private long until;
        private double damage, block;
        void grant(long deadline, int level) {
            until = deadline;
            damage = scale(level, 60, 90);
            block = scale(level, 75, 115);
        }
        double attack(long now) {
            double value = now < until ? damage : 0;
            damage = 0;
            return value;
        }
        double defend(long now, double amount) {
            if (now >= until || amount <= 0 || block == 0) return amount;
            double value = Math.max(0, amount - block);
            block = 0;
            return value;
        }
    }

    /** Different holders can mark the same enemy. Never consume a mark on its creator's hit. */
    static final class Marks {
        private final Map<UUID, Long> pending = new LinkedHashMap<>();
        void put(UUID source, long deadline) { pending.put(source, deadline); }
        UUID consume(UUID attacker, long now) {
            var iter = pending.entrySet().iterator();
            while (iter.hasNext()) {
                var mark = iter.next();
                if (now >= mark.getValue()) { iter.remove(); continue; }
                if (attacker.equals(mark.getKey())) continue;
                iter.remove();
                return mark.getKey();
            }
            return null;
        }
    }

    static final class Blizzard {
        private long next;
        private int remaining;
        void start(long now) { next = now; remaining = 5; }
        boolean pulse(long now, long interval) {
            if (remaining == 0 || now < next) return false;
            next += interval;
            --remaining;
            return true;
        }
    }

    @Override public void equip(Gear g, String id, boolean worn) {
        switch (id) {
            case "celestial" -> guard.reset(g.now + g.ticks(18));
            case "bloodsong" -> bloodUntil = 0;
            case "zeke" -> storm.remaining = 0;
            case VOW -> { if (!worn) unbind(g); }
            default -> {}
        }
    }

    @Override public void death(Gear g, ServerPlayer killer) {
        guard.reset(g.now + g.ticks(18));
        bubbles.until = ardentUntil = bloodUntil = 0;
        marks.pending.clear();
        storm.remaining = 0;
        fading = null;
        light = burst = null;
    }

    @Override public void stats(Gear g, Map<String, Double> extra) {
        if (!g.has("dawncore")) return;
        regen = dawncore(extra);
    }

    static double dawncore(Map<String, Double> extra) {
        double ratio = Math.max(0, extra.getOrDefault("mana_regen_percent", 0d));
        if (ratio > 0) {
            extra.merge("ability_power", 10 * ratio, Double::sum);
            extra.merge("heal_shield_power", .02 * ratio, Double::sum);
        }
        return ratio;
    }

    @Override public void cast(Gear g, String skill, int slot) {
        if (g.has("bloodsong") && g.ready("bloodsong")) bloodUntil = g.now + g.ticks(10);
        if (slot == 3 && g.has("zeke") && g.ready("zeke")) {
            g.cd("zeke", 45);
            storm.start(g.now);
        }
    }

    @Override public void tick(Gear g) {
        // A fading shield loses capacity from the original budget, never refilling absorbed damage.
        if (fading != null) {
            if (!fading.live(g.now)) fading = null;
            else {
                fading.amount = Math.max(fading.reserved,
                        fade(fading.maximum, fading.amount, g.now - lastFade, fading.until - fading.born));
                lastFade = g.now;
            }
        }
        if (g.has("celestial") && guard.tick(g.now, g.inCombat(18))) {
            for (var enemy : g.enemies(g.p.position(), 4)) g.buff(enemy, "slow", .50, 1.5);
            show(g, g.p.position(), ParticleTypes.END_ROD, 1.8, .25);
        }
        if (storm.pulse(g.now, g.ticks(1))) {
            for (var enemy : g.enemies(g.p.position(), 3.5)) {
                g.buff(enemy, "slow", .30, 1);
                g.damage(enemy, 30, "magic_periodic");
            }
            show(g, g.p.position(), ParticleTypes.SNOWFLAKE, 1.5, .35);
        }
        if (light != null && g.now >= lightAt) {
            Vec3 at = light;
            light = null;
            show(g, at.add(0, 2, 0), ParticleTypes.END_ROD, .65, 2.5);
            for (var ally : g.room.players()) {
                if (ally.level() == g.p.level() && g.room.side(ally) == g.room.side(g.p)
                        && alive(ally) && !ally.isSpectator()
                        && ally.position().subtract(at).horizontalDistanceSqr() <= REDEMPTION_RADIUS * REDEMPTION_RADIUS)
                    ArenaServer.heal(g.p, ally, scale(ArenaServer.level(ally), 200, 400));
            }
            for (var enemy : g.enemies(at, REDEMPTION_RADIUS))
                g.damage(enemy, enemy.getMaxHealth() * .10, "true");
        }
        if (burst != null && g.now >= burstAt) {
            Vec3 at = burst;
            burst = null;
            show(g, at, ParticleTypes.WITCH, 1.25, .45);
            for (var enemy : g.enemies(at, BURST_RADIUS))
                g.damage(enemy, burstDamage(burstPower, enemy.getMaxHealth()), "magic");
        }
    }

    @Override public double incoming(Gear g, GearHit hit, double amount) {
        if (amount <= 0) return amount;
        if (g.has("celestial")) amount = guard.incoming(g.now, g.ticks(2), g.ticks(18),
                hit.source() != null && hit.source() != g.p, g.ranged(), amount);
        return bubbles.defend(g.now, amount);
    }

    @Override public double mitigated(Gear g, GearHit hit, double amount) {
        if (amount <= 0 || knight == null || transferring) return amount;
        var owner = swornKnight(g);
        if (owner == null) return amount;
        var effect = owner.effect(SupportGear.class);
        // Route the already-mitigated portion once, with the original attacker for credit.
        double share = amount * .12;
        effect.transferring = true;
        try {
            return ArenaServer.transferDamage(owner.p, hit.source(), "true", share) ? amount - share : amount;
        } finally { effect.transferring = false; }
    }

    @Override public void hit(Gear g, GearHit hit, double dealt) {
        if (dealt <= 0 || hit.siege() || hit.proc()) return;
        LivingEntity target = hit.target();
        if (hit.hero() && knight != null) {
            var owner = swornKnight(g);
            if (owner != null) owner.heal(dealt * .10);
        }
        if (hit.hero() && hit.spell() && g.has(ZAZ) && g.ready(ZAZ)) {
            g.cd(ZAZ, scale(g.level(), 8, 6));
            burst = target.position();
            burstAt = g.now + g.ticks(.65);
            burstPower = g.ap();
            show(g, burst, ParticleTypes.REVERSE_PORTAL, .8, .12);
        }
        if (target instanceof ServerPlayer victim && alive(victim)) {
            var defender = support(victim);
            if (defender != null) {
                UUID source = defender.marks.consume(g.p.getUUID(), g.now);
                if (source != null) {
                    var ally = teammate(g, source);
                    if (ally != null && ally.has("mandate")) {
                        ally.damage(victim, .1 * victim.getHealth(), "magic");
                        show(g, target.position(), ParticleTypes.ELECTRIC_SPARK, .5, .4);
                    }
                }
            }
        }
        if (!hit.basic()) return;
        double magic = (g.now < ardentUntil ? 20 : 0) + bubbles.attack(g.now);
        if (g.now < bloodUntil && g.has("bloodsong") && g.ready("bloodsong")) {
            bloodUntil = 0;
            g.cd("bloodsong", 1.5);
            if (alive(target)) g.damage(target, 1.5 * g.base("attack_damage"), "physical");
            if (alive(target)) g.buff(target, "exposed", g.ranged() ? .06 : .10, 4);
        }
        if (magic > 0 && alive(target)) g.damage(target, magic, "magic");
    }

    @Override public void control(Gear g, ServerPlayer target, String status) {
        if (!impairs(status) || !alive(target) || g.room.side(g.p) == g.room.side(target)) return;
        if (g.has("mandate")) {
            String key = "mandate/" + target.getUUID();
            var enemy = support(target);
            if (enemy != null && g.ready(key)) {
                g.cd(key, 9);
                enemy.marks.put(g.p.getUUID(), g.now + g.ticks(5));
                show(g, target.position().add(0, 1.45, 0), ParticleTypes.WAX_ON, .22, .1);
            }
        }
        if (g.has("sleigh") && g.ready("sleigh")) {
            g.cd("sleigh", 20);
            var ally = weakest(g.allies(10), g.p, null);
            sleigh(g, g);
            if (ally != null) sleigh(g, SeasonGear.get(ally));
        }
    }

    private static void sleigh(Gear g, Gear recipient) {
        if (recipient == null) return;
        double health = scale(g.level(), 100, 230);
        float before = recipient.p.getHealth(), oldMax = recipient.p.getMaxHealth();
        recipient.bonus("sleigh", "health", health, 4);
        recipient.bonus("sleigh", "move_speed", .20, 2);
        // A normal stat refresh preserves health percentage. Increase both totals by the same amount.
        MatchEconomy.refresh(recipient.p);
        float gained = recipient.p.getMaxHealth() - oldMax;
        if (gained > 0) recipient.p.setHealth(Math.min(recipient.p.getMaxHealth(), before + gained));
    }

    @Override public void aid(Gear g, ServerPlayer target, double amount, boolean shield) {
        if (target == g.p || amount <= 0 || !alive(target) || g.room.side(target) != g.room.side(g.p)) return;
        var ally = SeasonGear.get(target);
        if (ally == null || ally.room != g.room) return;
        var state = ally.effect(SupportGear.class);
        if (state == null) return;
        if (g.has("ardent")) {
            state.ardentUntil = g.now + g.ticks(6);
            ally.bonus("ardent", "attack_speed", .25, 6);
        }
        if (g.has("flowing")) {
            g.bonus("flowing", "ability_power", 45, 6);
            ally.bonus("flowing", "ability_power", 45, 6);
        }
        if (g.has("dreammaker") && g.ready("dreammaker")) {
            g.cd("dreammaker", 8);
            state.bubbles.grant(g.now + g.ticks(3), g.level());
            show(g, target.position(), ParticleTypes.END_ROD, .36, .5);
        }
        if (!g.has(MOON) || bouncing) return;
        ServerPlayer other = weakest(ally.allies(8), g.p, target);
        if (other == null) return;
        double echo = bounce(amount, shield, g.stat("heal_shield_power"));
        // A bounced shield may trigger allied empowerment, but can never start another bounce.
        bouncing = true;
        try {
            if (shield) g.shield(other, MOON, echo, 2.5);
            else ArenaServer.heal(g.p, other, echo);
        } finally { bouncing = false; }
    }

    @Override public boolean active(Gear g, String id) {
        if (!g.has(id)) return false;
        switch (id) {
            case "redemption" -> {
                Vec3 point = g.p instanceof MatchBot ? null : g.aim();
                if (point == null) {
                    var target = weakest(g.allies(10), null, null);
                    point = target == null ? g.p.position() : target.position();
                }
                light = clampPoint(g.p.position(), point);
                lightAt = g.now + g.ticks(2.5);
                show(g, light, ParticleTypes.END_ROD, 2.3, .15);
            }
            case LOCKET -> {
                boolean applied = false;
                for (var ally : g.allies(8.5)) {
                    if (!g.shield(ally, LOCKET, scale(ArenaServer.level(ally), 200, 360), 2.5)) continue;
                    applied = true;
                    var recipient = support(ally);
                    if (recipient != null) {
                        for (var layer : ArenaShields.layers(ally)) {
                            if (layer.source != g.p || !layer.key.equals(LOCKET)) continue;
                            recipient.fading = layer;
                            recipient.lastFade = g.now;
                        }
                    }
                    show(g, ally.position(), ParticleTypes.WAX_ON, .4, .4);
                }
                return applied;
            }
            case "shurelya" -> {
                boolean applied = false;
                for (var ally : g.allies(10)) {
                    var recipient = SeasonGear.get(ally);
                    if (recipient == null) continue;
                    recipient.bonus("shurelya", "move_speed", .30, 4);
                    show(g, ally.position(), ParticleTypes.CLOUD, .4, .18);
                    applied = true;
                }
                return applied;
            }
            case "mikael" -> {
                var target = choose(g, true);
                if (target == null) return false;
                for (var row : ArenaStatuses.reading(target)) {
                    if (row.getAsJsonObject().has("shieldType")) continue;
                    String key = row.getAsJsonObject().get("id").getAsString();
                    var rule = ArenaCatalog.snapshot().buff(key);
                    if (rule != null && removable(ArenaJson.str(rule, "mechanic", "")))
                        ArenaStatuses.remove(target, key);
                }
                ArenaServer.heal(g.p, target, scale(ArenaServer.level(target), 100, 250));
                show(g, target.position(), ParticleTypes.HAPPY_VILLAGER, .35, .48);
            }
            case VOW -> {
                var target = choose(g, false);
                if (target == null || target.getUUID().equals(partner)) return false;
                var state = support(target);
                if (state == null || state.boundKnight(g, target) != null) return false;
                unbind(g);
                state.knight = g.p.getUUID();
                partner = target.getUUID();
                show(g, target.position(), ParticleTypes.WAX_ON, .38, .58);
            }
            default -> { return false; }
        }
        return true;
    }

    private static ServerPlayer choose(Gear g, boolean cleanse) {
        List<ServerPlayer> allies = g.allies(7.5);
        Vec3 aim = g.p instanceof MatchBot ? null : g.aim();
        if (aim != null) {
            var focused = allies.stream().filter(p -> p != g.p || cleanse)
                    .filter(p -> p.position().subtract(aim).horizontalDistanceSqr() <= 2.25)
                    .min(Comparator.comparingDouble(p -> p.position().subtract(aim).horizontalDistanceSqr()));
            if (focused.isPresent()) return focused.get();
        }
        if (cleanse) {
            var controlled = allies.stream().filter(p -> CLEANSE.stream().anyMatch(m -> ArenaStatuses.has(p, m)))
                    .min(Comparator.comparingDouble(SupportGear::fraction));
            if (controlled.isPresent()) return controlled.get();
        }
        return weakest(allies, cleanse ? null : g.p, null);
    }

    static Vec3 clampPoint(Vec3 source, Vec3 aim) {
        Vec3 delta = aim.subtract(source);
        if (!Double.isFinite(delta.lengthSqr())) return source;
        double dist = delta.horizontalDistance();
        return dist > REDEMPTION_RANGE ? source.add(delta.scale(REDEMPTION_RANGE / dist)) : aim;
    }

    private static ServerPlayer weakest(List<ServerPlayer> allies, ServerPlayer excluded, ServerPlayer second) {
        return allies.stream().filter(p -> p != excluded && p != second)
                .min(Comparator.comparingDouble(SupportGear::fraction)).orElse(null);
    }

    private static double fraction(ServerPlayer p) { return p.getHealth() / Math.max(1d, p.getMaxHealth()); }
    private static boolean alive(LivingEntity p) {
        return p.isAlive() && !p.isRemoved() && (!(p instanceof ServerPlayer player) || !MatchParticipant.waiting(player));
    }

    private static SupportGear support(ServerPlayer target) {
        var ally = SeasonGear.get(target);
        return ally == null ? null : ally.effect(SupportGear.class);
    }

    private static Gear teammate(Gear g, UUID id) {
        if (id == null) return null;
        for (var p : g.room.players())
            if (id.equals(p.getUUID()) && g.room.side(g.p) == g.room.side(p)) return SeasonGear.get(p);
        return null;
    }

    private Gear swornKnight(Gear g) {
        var guardian = boundKnight(g, g.p);
        return guardian != null && alive(guardian.p) ? guardian : null;
    }
    private Gear boundKnight(Gear g, ServerPlayer protectedPlayer) {
        var guardian = teammate(g, knight);
        if (guardian == null || !guardian.has(VOW)) return null;
        var state = guardian.effect(SupportGear.class);
        return state != null && protectedPlayer.getUUID().equals(state.partner) ? guardian : null;
    }

    private void unbind(Gear g) {
        var bound = teammate(g, partner);
        if (bound != null) {
            var state = bound.effect(SupportGear.class);
            if (state != null && g.p.getUUID().equals(state.knight)) state.knight = null;
        }
        partner = null;
    }

    private static void show(Gear g, Vec3 at, SimpleParticleType particle, double spread, double height) {
        for (var viewer : g.room.humans()) {
            if (viewer.distanceToSqr(at) > 48 * 48 || !MatchVision.allowEffect(viewer, -1, at)) continue;
            g.room.level().sendParticles(viewer, particle, false, false,
                    at.x, at.y + .5, at.z, 20, spread, height, spread, .025);
        }
    }

    @Override public void describe(Gear g, JsonObject out) {
        for (String id : PASSIVE_COOLDOWNS) {
            if (!g.has(id)) continue;
            long seconds = (long) Math.ceil((double) g.left(id) / g.ticks(1));
            out.addProperty(id, seconds > 0 ? "冷却 " + seconds + " 秒" : "被动就绪");
        }
        if (g.has("celestial")) out.addProperty("celestial", guard.armed ? "保护就绪"
                : guard.end > g.now ? "保护生效中" : "脱战 18 秒后就绪");
        if (g.has("bloodsong") && bloodUntil > g.now) out.addProperty("bloodsong", "下次普攻已强化");
        if (g.has(VOW)) {
            var ally = teammate(g, partner);
            out.addProperty(VOW, ally == null ? "尚未绑定队友" : "守护 " + ally.p.getGameProfile().name());
        }
        if (g.has("dawncore")) out.addProperty("dawncore", "额外法强 +" + (10 * regen)
                + "  治疗护盾 +" + (2 * regen) + "%");
        if (g.has("zeke") && storm.remaining > 0) out.addProperty("zeke", "冰霜风暴 · 余下 " + storm.remaining + " 次");
        if (g.has("redemption") && light != null) out.addProperty("redemption", "光柱即将落下");
    }
}
