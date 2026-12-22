package dev.mobarena.fullmod.server;

import com.google.gson.JsonObject;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.match.MatchItems;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static dev.mobarena.fullmod.server.ArenaJson.*;

/** Room-owned, keyed by the participant's UUID. Rebind the avatar after respawn/reconnect. */
final class Gear {
    private record BonusKey(String source, String stat) {}
    private record Bonus(double value, long until) {}
    private final Map<BonusKey, Bonus> bonuses = new HashMap<>();
    private final Map<String,Long> cooldowns = new HashMap<>();
    private final List<String> inventory;
    private final LaneQuest quest;
    private Map<String,Double> computing;
    final MatchRoom room;
    RuneEffects runes = new RuneEffects("");
    final List<GearEffect> effects = List.of(new StarterGear(), new FighterGear(), new MarksmanGear(),
            new AssassinGear(), new TankGear(), new MageGear(), new SupportGear(),
            new PrecisionRunes(), new DominationRunes(), new ResolveRunes(), new InspirationRunes(),
            new ConsumableRunes(), new SorceryRunes());
    ServerPlayer p;
    long now, lastCombat = Long.MIN_VALUE / 2, stasisEnd;
    boolean dirty;
    private static final String SPELL_SHIELD = "spell_shield";
    // Only discrete casts/procs can change gait. Ordinary item stats, roaming
    // boots and continually renewed movement passives stay in the walking pace.
    private static final Set<String> SPEED_BURSTS = Set.of(
            "summoner_ghost", "phase", "nimbus", "fleet",
            "youmuu", "stride", "scimitar", "shurelya", "sleigh",
            "opportunity", "hexplate", "pet_blue");

    Gear(MatchRoom room, List<String> equipment, LaneQuest quest) {
        this.room = room;
        this.inventory = equipment;
        this.quest = quest;
    }
    Gear bind(ServerPlayer player) {
        if (p == null) runes = room.runes().effects(player.getUUID());
        p = player;
        now = ArenaServer.now(player);
        return this;
    }
    List<String> inventory() { return inventory; }
    LaneQuest quest() { return quest; }
    <T extends GearEffect> T effect(Class<T> type) {
        for (var module : effects) if (type.isInstance(module)) return type.cast(module);
        throw new IllegalArgumentException(type.getName());
    }
    boolean has(String id) { return inventory.contains(id); }
    boolean ranged() {
        var actor = ArenaServer.combat(p);
        return actor != null ? actor.rangedWeapon() : "ranged".equals(str(obj(ArenaServer.definition(p),"weapon"),"mode",""));
    }
    int level() { return ArenaServer.level(p); }
    double stat(String key) { return ArenaServer.stat(p, key); }
    double base(String key) {
        JsonObject hero = ArenaServer.definition(p);
        return num(obj(hero,"stats"), key, 0) + (level()-1)*num(obj(hero,"growth"), key, 0);
    }
    double bonus(String key) { return computing != null ? computing.getOrDefault(key, 0d) : stat(key) - base(key); }
    double ad() { return stat("attack_damage"); }
    double ap() { return stat("ability_power"); }
    double hp() { return p.getMaxHealth(); }
    boolean inCombat(double seconds) { return now - lastCombat < ticks(seconds); }
    long ticks(double seconds) { return EngineClock.secondsToTicks(seconds); }
    boolean ready(String key) { return left(key) == 0; }
    long left(String key) { return Math.max(0, cooldowns.getOrDefault(key, 0L) - now); }
    int itemCooldown(double seconds) {
        return EngineClock.secondsToTicks(seconds * 100 / (100 + (p == null ? 0 : Math.max(0, stat("item_haste")))));
    }
    void cd(String key, double seconds) {
        cooldowns.put(key, now + (MatchItems.find(key) != null || SPELL_SHIELD.equals(key) ? itemCooldown(seconds) : ticks(seconds)));
    }
    void refresh() { dirty = true; }
    void gold(int amount) { if (amount > 0) room.farm(p,amount); }
    void heal(double amount) { if (alive(p)) ArenaServer.heal(p,p,amount); }
    void mana(double delta) {
        if ("mana".equals(str(obj(ArenaServer.definition(p),"resource"),"type",""))) ArenaServer.resource(p,delta);
    }
    boolean damage(LivingEntity target, double amount, String kind) {
        if (target == null || p == target || !alive(p) || MatchUnits.building(target)
                || MatchVision.isWard(target) || !alive(target) || !Double.isFinite(amount) || amount <= 0) return false;
        boolean hit = ArenaServer.damage(p,target,amount,kind,false,SeasonGear.PROC);
        if (hit) effect(MarksmanGear.class).afterProc(this,target,kind);
        return hit;
    }
    boolean buff(LivingEntity target,String status,double value,double seconds) {
        return ArenaStatuses.apply(p,target,status,value,Math.max(1,(int)Math.round(seconds * 20)),1,"",1,false,now);
    }
    boolean shield(ServerPlayer target,String key,double amount,double seconds) {
        return ArenaStatuses.shield(p,target,amount,Math.max(1,(int)Math.ceil(seconds * 20)),"timed",0,0,now,
                "",key,"universal","replace",false);
    }
    private static boolean alive(LivingEntity entity) {
        return entity.isAlive() && !entity.isSpectator()
                && (!(entity instanceof ServerPlayer pl) || !MatchParticipant.waiting(pl));
    }
    List<LivingEntity> enemies(Vec3 at, double radius) {
        return p.level().getEntitiesOfClass(LivingEntity.class, new AABB(at,at).inflate(radius+1,8,radius+1),
                e -> e != p && alive(e) && !MatchUnits.building(e) && !MatchVision.isWard(e)
                     && e.position().subtract(at).horizontalDistanceSqr() <= radius*radius
                     && ArenaCombat.target(p,e));
    }
    List<ServerPlayer> allies(double radius) {
        return room.players().stream().filter(e -> alive(e) && e.level() == p.level()
                && room.side(e)==room.side(p) && ArenaGeometry.centerInRange(p,e,radius,false)).toList();
    }
    Vec3 aim() { return BattleLoadout.gearAim(p); }
    boolean stasis(double seconds) {
        if (!alive(p) || stasisEnd > now || seconds <= 0) return false;
        stasisEnd = now + ticks(seconds);
        MatchRooms.cancelRecall(p);
        ServerMotion.interruptControl(p);
        var actor = ArenaServer.combat(p);
        if (actor != null) actor.stop();
        ArenaStatuses.refreshControl(p);
        return true;
    }

    void bonus(String source,String stat,double amount,double seconds) {
        var key = new BonusKey(source,stat);
        var old = (amount == 0 || seconds <= 0) ? bonuses.remove(key)
                : bonuses.put(key,new Bonus(amount,now+ticks(seconds)));
        if ((old == null ? 0 : old.value) != amount || old != null && seconds <= 0) dirty = true;
    }
    void equip(String id, boolean worn) {
        if (!worn) bonuses.keySet().removeIf(k -> k.source.equals(id));
        for (var e : effects) e.equip(this,id,worn);
    }
    double burstSpeedRatio() {
        double ratio = 0;
        for (var row : bonuses.entrySet()) {
            var key = row.getKey();
            var bonus = row.getValue();
            if (bonus.until > now && key.stat.equals("move_speed") && SPEED_BURSTS.contains(key.source))
                ratio += bonus.value;
        }
        // Celerity's unconditional 1% remains part of the normal pace.
        return runes.has("celerity") ? SorceryRunes.amplifiedSpeed(ratio) : ratio;
    }
    Map<String,Double> modifiers() {
        Map<String,Double> extra = new HashMap<>();
        for (var id : inventory) {
            var item = MatchItems.find(id);
            if (item != null) item.stats().forEach((key, value) -> extra.merge(key,value,Double::sum));
        }
        for (var row : bonuses.entrySet())
            if (row.getValue().until > now) extra.merge(row.getKey().stat,row.getValue().value,Double::sum);
        computing = extra;
        try {
            effect(SorceryRunes.class).addMana(this, extra);
            runes.shards(extra, level(), runes.prefersAp(this));
            for (var e : effects) e.stats(this,extra);
            if (extra.containsKey("flat_move_speed")) extra.merge("move_speed",extra.remove("flat_move_speed")/340,Double::sum);
            for (String stat : List.of("mana_regen","health_regen"))
                if (extra.containsKey(stat+"_percent")) extra.merge(stat,base(stat)*extra.remove(stat+"_percent"),Double::sum);
        } finally { computing = null; }
        dirty = false;
        return extra;
    }
    boolean block(GearHit hit) {
        if (stasisEnd > now) return true;
        if (!hit.hero() || hit.source() == null || hit.source()==p) return false;
        // Direct-damage skills outside the usual cast pipeline still respect a spell shield.
        return hit.spell() && !hit.periodic() && consumeSpellShield();
    }
    boolean consumeSpellShield() {
        if (stasisEnd > now || !ready(SPELL_SHIELD) || !(has("edge_night") || has("banshee"))) return false;
        cd(SPELL_SHIELD, 40);
        lastCombat = now;
        return true;
    }
    void championHit() {
        // Ordinary attacks delay a broken shield's recovery but never remove a ready one.
        if (!ready(SPELL_SHIELD)) cd(SPELL_SHIELD, 40);
    }
    void describe(JsonObject details) {
        for (var module : effects) module.describe(this, details);
        if (has("edge_night") || has("banshee")) {
            String shield = ready(SPELL_SHIELD) ? "法术护盾已就绪"
                    : "法术护盾还需脱战 " + Math.ceilDiv(left(SPELL_SHIELD), ticks(1)) + " 秒";
            if (has("edge_night")) details.addProperty("edge_night", shield);
            if (has("banshee")) details.addProperty("banshee", shield);
        }
    }
    void tick(boolean down) {
        if (stasisEnd != 0 && now >= stasisEnd) {
            stasisEnd = 0;
            ArenaStatuses.refreshControl(p);
        }
        quest.tick(this);
        if (!down) {
            runes.tick(this);
            for (var e : effects) e.tick(this);
        } else {
            effect(ConsumableRunes.class).tick(this);
            effect(InspirationRunes.class).tick(this);
        }
        dirty |= bonuses.values().removeIf(b -> b.until <= now);
        if (dirty) MatchEconomy.refresh(p);
    }
}
