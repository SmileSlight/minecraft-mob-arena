package dev.mobarena.fullmod.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Gameplay hooks for match loadouts. Outside the arena there is no gear state. */
final class SeasonGear {
    static final String PROC = "match_equipment";
    private SeasonGear() {}

    static Gear get(ServerPlayer p) { return p == null ? null : MatchEconomy.gear(p); }
    static boolean has(ServerPlayer p,String id) { Gear g=get(p); return g!=null && g.has(id); }
    static boolean has(LivingEntity e,String id) { return e instanceof ServerPlayer p && has(p,id); }
    static boolean stasis(ServerPlayer p) { Gear g=get(p); return g!=null && g.stasisEnd>g.now; }

    static boolean blockSpell(ServerPlayer target) {
        Gear g = get(target);
        return g != null && (g.stasisEnd > g.now || g.consumeSpellShield());
    }
    static boolean crit(Gear g, LivingEntity target) {
        if (g!=null) for (var e:g.effects) if (e.crit(g,target)) return true;
        return false;
    }
    static void cast(ServerPlayer p,String id,int slot) {
        if (slot < 0 || slot > 3) return;
        Gear g=get(p);
        if (g != null) {
            g.runes.cast(id);
            for (var e : g.effects) e.cast(g, id, slot);
        }
    }
    static double before(Gear attacker,Gear defender,GearHit hit,double amount) {
        if (defender!=null && defender.block(hit)) return 0;
        return modifyUnblocked(attacker,defender,hit,amount);
    }
    static double modifyUnblocked(Gear attacker,Gear defender,GearHit hit,double amount) {
        if (attacker != null && !"summoner".equals(hit.skill())) {
            if (hit.proc()) amount = attacker.effect(MageGear.class).outgoing(attacker, hit, amount);
            else for (var e : attacker.effects) amount = e.outgoing(attacker, hit, amount);
        }
        if (defender!=null)
            for(var e:defender.effects) amount=e.incoming(defender,hit,amount);
        return amount;
    }
    static double afterArmor(Gear attacker,Gear defender,GearHit hit,double amount) {
        if (amount<=0) return 0;
        if (defender!=null) for(var e:defender.effects) amount=e.mitigated(defender,hit,amount);
        if (attacker!=null && !hit.proc()) amount=attacker.quest().execute(attacker,hit,amount);
        return Math.max(0,amount);
    }
    static boolean prevent(Gear g,double damage) {
        return g!=null && damage>=g.p.getHealth()+g.p.getAbsorptionAmount() && g.effect(FighterGear.class).preventDeath(g);
    }
    /** Unit strikes have no attacking hero. Carry the same classification through shield planning,
     * armor, fatal interception and post-hit effects without granting hero attack procs. */
    static GearHit environment(ServerPlayer target, boolean basic) {
        return new GearHit(null, target, "physical", null, basic, false, false, false, false);
    }
    static void landed(Gear a,Gear d,GearHit h,double dealt) {
        if (d!=null) {
            if (a!=null) {
                d.championHit();
                d.lastCombat=d.now;
                a.lastCombat=a.now;
            }
            if (d.p.isAlive() && !MatchParticipant.waiting(d.p))
                for (var e:d.effects) e.hurt(d,h,dealt);
        }
        if (a == null || "summoner".equals(h.skill())) return;
        if (h.proc()) {
            // Apply global magic damage effects once, without starting another equipment attack.
            a.effect(MageGear.class).hit(a, h, dealt);
            return;
        }
        a.runes.land(h);
        a.quest().hit(a,h);
        for(var e:a.effects) e.hit(a,h,dealt);
    }
    static void unitKill(ServerPlayer p,LivingEntity unit) {
        var g=get(p);
        if(g!=null) for(var e:g.effects) e.kill(g,unit);
    }
    static void death(ServerPlayer victim,ServerPlayer killer) {
        var g=get(victim);
        if (g == null) return;
        for (var e : g.effects) e.death(g,killer);
        g.runes.died();
    }
    static void takedown(ServerPlayer p, ServerPlayer victim, boolean assist, int age) {
        var g = get(p);
        if (g == null) return;
        for (var e : g.effects) e.takedown(g, victim, assist);
        if (g.runes.has("triumph") && age <= 3 * MatchPhaseClock.SECOND) {
            g.heal(PrecisionRunes.triumph(g.p.getHealth(), g.hp()));
            g.room.reward(p, 20, 0);
        }
    }
    static void control(ServerPlayer p,ServerPlayer target,String key,double seconds) {
        if(p==target) return;
        var g=get(p);
        if(g==null || g.room.side(target)!=1-g.room.side(p)) return;
        g.room.control(p,target);
        var affected = get(target);
        if (affected != null) affected.effect(ResolveRunes.class).controlled(affected,seconds);
        if (ResolveRunes.immobilizes(key)) g.effect(InspirationRunes.class).immobilize(g,target,seconds);
        for(var e:g.effects) e.control(g,target,key);
    }
    private static boolean relaying;
    static void aid(ServerPlayer p,LivingEntity target,double amount,boolean shield) {
        if(relaying || p==target || amount<=0 || !(target instanceof ServerPlayer ally)) return;
        var g=get(p);
        if(g==null || g.room.side(ally)!=g.room.side(p)) return;
        g.room.aid(p,ally);
        relaying=true;
        try { for(var e:g.effects) e.aid(g,ally,amount,shield); }
        finally { relaying=false; }
    }
}
