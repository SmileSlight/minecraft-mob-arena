package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.HeroRoster;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.engine.EngineClock;
import dev.mobarena.fullmod.engine.EnginePhysics;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

final class SkeletonCombat {
    static final int[] COST = {10,10,12,22}, COOLDOWN = {100,160,200,340};
    private static final double Q_SPEED = .8;
    private static final class Flight {
        final Vec3 launch, dir;
        Vec3 position;
        final double damage;
        final boolean basic;
        boolean returning;
        double remaining;
        final Set<Integer> hits = new HashSet<>();
        Flight(Vec3 start, Vec3 dir, double damage, boolean basic) {
            this.launch = this.position = start;
            this.dir = dir;
            this.damage = damage;
            this.basic = basic;
            remaining = basic ? HeroRoster.SKELETON.attackRange() : 8;
        }
    }
    private record Field(Vec3 center, long start, double damage, Set<Integer> hits) {}
    final List<Flight> flights = new ArrayList<>();
    final List<Field> fields = new ArrayList<>();
    final long[] cooldown = new long[4];
    final ServerPlayer owner;
    final ServerLevel world;
    float energy;
    boolean held;
    long nextAttack, passiveReady, hasteEnd, strideEnd, shieldWEnd, shieldEEnd;
    private long releaseAt = -1;
    private double attackTickRemainder;
    float shieldW, shieldE;
    Wire.State lastState;
    Wire.Guards lastGuards;

    SkeletonCombat(ServerPlayer owner) {
        this.owner = owner;
        this.world = owner.level();
        var p = SkeletonProfile.get(owner);
        energy = p.energy();
        for (int i=0; i<4; i++) cooldown[i] = p.cooldownEnds().get(i);
    }
    void persist() {
        var p = SkeletonProfile.get(owner);
        if (p.energy() != energy || !p.cooldownEnds().equals(List.of(cooldown[0],cooldown[1],cooldown[2],cooldown[3])))
            p.combat(energy,List.of(cooldown[0],cooldown[1],cooldown[2],cooldown[3])).save(owner);
    }
    static void fx(ServerPlayer p, String kind, Vec3 origin, Vec3 dir, int duration) {
        var msg = new Wire.Fx(kind,p.getId(),origin.x,origin.y,origin.z,(float)dir.x,(float)dir.y,(float)dir.z,duration);
        for (var viewer : p.level().players())
            if (viewer.distanceToSqr(origin)<96*96 && ServerPlayNetworking.canSend(viewer,Wire.Fx.TYPE))
                ServerPlayNetworking.send(viewer,msg);
    }
    private BlockHitResult clip(Vec3 from, Vec3 to) {
        return world.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,owner));
    }
    Vec3 ground() {
        Vec3 from = owner.getEyePosition(), dir = owner.getLookAngle(), to = from.add(dir.scale(12));
        var hit = clip(from,to);
        if (hit.getType()!=HitResult.Type.MISS) to = hit.getLocation().subtract(dir.scale(.02));
        var floor = clip(to,to.add(0,-8,0));
        return floor.getType()!=HitResult.Type.MISS && floor.getDirection()==Direction.UP
                ? floor.getLocation().add(0,.015,0) : null;
    }
    void cast(int index, long now) {
        var profile = SkeletonProfile.get(owner);
        int rank = profile.rank(index);
        if (rank == 0) {
            int required = Progression.requiredLevel(index, 1);
            SkeletonServer.tip(owner, profile.level() < required ? "需要英雄 " + required + " 级"
                    : "尚未学习 " + HeroKit.NAMES[index + 1] + " · Ctrl + " + (index + 2) + " 加点");
            return;
        }
        boolean freeCooldown = OpTraining.freeCooldown(owner);
        boolean waiting = !freeCooldown && cooldown[index] > now;
        if (waiting || energy<COST[index]) {
            SkeletonServer.tip(owner,waiting ? "技能正在冷却" : "能量不足");
            return;
        }
        Vec3 rawDir = owner.getLookAngle();
        Vec3 flat = rawDir.multiply(1, 0, 1);
        Vec3 direction = flat.lengthSqr() > 1e-6 ? flat.normalize()
                : new Vec3(-Math.sin(Math.toRadians(owner.getYRot())), 0, Math.cos(Math.toRadians(owner.getYRot())));
        Vec3 start = owner.position().add(0, 1.0, 0);
        if (index==0) {
            flights.add(new Flight(start,direction,28+8.4*(rank-1)+.36*profile.ad(),false));
            fx(owner,"q_out",start,direction,EngineClock.legacyTicksToEngine(10));
        } else if (index==1) {
            if (SkeletonServer.rooted(owner,now)) { SkeletonServer.tip(owner,"禁锢期间无法腾跃"); return; }
            double yaw = Math.toRadians(owner.getYRot());
            double power = .85 + .1*(rank-1);
            Vec3 velocity = new Vec3(EngineClock.perLegacyTickToEngine(Math.sin(yaw)*power),
                    EnginePhysics.scaleJumpPower(world, .25F), EngineClock.perLegacyTickToEngine(-Math.cos(yaw)*power));
            owner.removeEffect(net.minecraft.world.effect.MobEffects.SLOWNESS);
            SkeletonServer.clearSlow(owner);
            owner.setDeltaMovement(velocity);
            owner.hurtMarked=true;
            shield(false,28,now+EngineClock.legacyTicksToEngine(30));
            fx(owner,"w",owner.position(),velocity,EngineClock.legacyTicksToEngine(30));
        } else if (index==2) {
            hasteEnd=now+EngineClock.legacyTicksToEngine(60);
            shield(true,28+11.2f*(rank-1),hasteEnd);
            fx(owner,"e",owner.position(),direction,EngineClock.legacyTicksToEngine(60));
        } else {
            Vec3 center=ground();
            if (center==null) { SkeletonServer.tip(owner,"请瞄准 12 格以内的地面"); return; }
            fields.add(new Field(center,now+EngineClock.legacyTicksToEngine(12),56+16.8*(rank-1)+.55*profile.ad(),new HashSet<>()));
            fx(owner,"r_warn",center,Vec3.ZERO,EngineClock.legacyTicksToEngine(12));
        }
        if (!freeCooldown) cooldown[index]=now+EngineClock.legacyTicksToEngine(COOLDOWN[index]);
        energy-=COST[index];
        cancelDraw();
        persist();
    }
    private void shield(boolean e, float amount, long until) {
        reconcileShield();
        float before=shieldW+shieldE;
        if (e) { shieldE=amount; shieldEEnd=until; } else { shieldW=amount; shieldWEnd=until; }
        owner.setAbsorptionAmount(Math.max(0,owner.getAbsorptionAmount()-before+shieldW+shieldE));
    }
    private void reconcileShield() {
        float before=shieldW+shieldE;
        float consumed=Math.max(0,shieldW+shieldE-owner.getAbsorptionAmount());
        if (shieldWEnd <= shieldEEnd) {
            float used=Math.min(shieldW,consumed); shieldW-=used; shieldE=Math.max(0,shieldE-consumed+used);
        } else {
            float used=Math.min(shieldE,consumed); shieldE-=used; shieldW=Math.max(0,shieldW-consumed+used);
        }
        if (before>0 && shieldW+shieldE==0) fx(owner,"shield_end",owner.position(),Vec3.ZERO,1);
    }
    void clearShields() {
        reconcileShield();
        owner.setAbsorptionAmount(Math.max(0,owner.getAbsorptionAmount()-shieldW-shieldE));
        shieldW=shieldE=0;
    }
    void tick(long now) {
        reconcileShield();
        if (shieldW>0 && now>=shieldWEnd) shield(false,0,0);
        if (shieldE>0 && now>=shieldEEnd) shield(true,0,0);
        if (now>=strideEnd) SkeletonServer.mod(owner,Attributes.MOVEMENT_SPEED,"stride",0);
        if (owner.containerMenu!=owner.inventoryMenu || owner.getInventory().getSelectedSlot()!=0) {
            held=false;
            cancelDraw();
        } else {
            if (releaseAt>=0 && now>=releaseAt) releaseBasic();
            if (held && now>=nextAttack) drawBasic(now);
        }
        flights.removeIf(f -> step(f,now));
        fields.removeIf(f -> field(f,now));
        if (now%EngineClock.targetTps()==0) {
            energy=Math.min(80,energy+7);
            owner.heal(1.68f);
            persist();
        }
    }
    void pressBasic(long now) {
        held=true;
        if (releaseAt<0 && now>=nextAttack) drawBasic(now);
    }
    private void drawBasic(long now) {
        // Carry the fraction across consecutive shots to preserve the configured attacks per second.
        double cycle=EngineClock.targetTps()/(SkeletonProfile.get(owner).speed()*(hasteEnd>now?1.35:1));
        double ticks=cycle + (now==nextAttack ? attackTickRemainder : 0);
        int period=Math.max(2,(int)Math.floor(ticks));
        attackTickRemainder=ticks-period;
        nextAttack=now+period;
        releaseAt=now+(period*2/3);
        fx(owner,"basic_draw",owner.getEyePosition(),owner.getLookAngle(),period);
    }
    void cancelDraw() {
        if (releaseAt<0) return;
        releaseAt=-1;
        fx(owner,"basic_cancel",owner.position(),Vec3.ZERO,0);
    }
    private void releaseBasic() {
        releaseAt=-1;
        var p=SkeletonProfile.get(owner);
        Vec3 start=owner.position().add(0,1.0,0);
        Vec3 rawDir=owner.getLookAngle();
        Vec3 flat=rawDir.multiply(1,0,1);
        Vec3 dir=flat.lengthSqr()>1e-6 ? flat.normalize()
                : new Vec3(-Math.sin(Math.toRadians(owner.getYRot())),0,Math.cos(Math.toRadians(owner.getYRot())));
        flights.add(new Flight(start,dir,p.ad(),true));
        fx(owner,"basic",start,dir,EngineClock.legacyTicksToEngine(4));
    }
    private boolean target(LivingEntity t) {
        return t!=owner && t.isAlive() && !t.isSpectator() && !(t instanceof ArmorStand)
                && (!(t instanceof Player p) || (!p.getAbilities().invulnerable && owner.canHarmPlayer(p)));
    }
    private boolean hit(LivingEntity t, double base) {
        double armor=SkeletonServer.defense(t);
        double factor=armor>=0 ? 100/(100+armor) : 2-100/(100-armor);
        int previous=t.invulnerableTime;
        t.invulnerableTime=0;
        boolean success=t.hurtServer(world,owner.damageSources().playerAttack(owner),(float)(base*factor));
        t.invulnerableTime=previous;
        if (success) fx(owner,"hit",t.getBoundingBox().getCenter(),Vec3.ZERO,EngineClock.legacyTicksToEngine(5));
        return success;
    }
    private boolean step(Flight f, long now) {
        double speed=EngineClock.perLegacyTickToEngine(f.basic?3:Q_SPEED);
        Vec3 dir=f.returning?f.launch.subtract(f.position).normalize():f.dir;
        Vec3 from=f.position, to=from.add(dir.scale(Math.min(speed,f.remaining)));
        var wall=clip(from,to);
        boolean blocked=wall.getType()!=HitResult.Type.MISS;
        if (blocked) to=wall.getLocation().subtract(dir.scale(.002));
        double radius=Math.max(f.basic?.45:.8, .45);
        Vec3 endpoint=to;
        var targets=world.getEntitiesOfClass(LivingEntity.class,new AABB(from.x,from.y-2.5,from.z,to.x,to.y+2.5,to.z).inflate(radius),this::target)
                .stream().map(t -> {
                    var raw=t.getBoundingBox();
                    var box=new AABB(raw.minX-radius,t.getY()-.35,raw.minZ-radius,raw.maxX+radius,t.getY()+t.getBbHeight()+.45,raw.maxZ+radius);
                    return Map.entry(t,box.contains(from) ? Optional.of(from) : box.clip(from,endpoint));
                }).filter(e -> e.getValue().isPresent())
                .sorted(Comparator.comparingDouble(e->from.distanceToSqr(e.getValue().orElseThrow()))).toList();
        for (var pair:targets) {
            var t=pair.getKey();
            if (!f.hits.add(t.getId())) continue;
            // A swept radius must not hit through the wall that stops the central ray.
            if (clip(pair.getValue().orElseThrow(),t.getBoundingBox().getCenter()).getType()!=HitResult.Type.MISS) continue;
            if (hit(t,f.damage)) {
                int level = SkeletonProfile.get(owner).level();
                if (f.basic && now>=passiveReady && owner.distanceToSqr(t)>=49 && HeroRoster.SKELETON.passiveRank(level)>0) {
                    energy=(float)Math.min(80,energy+HeroRoster.SKELETON.passiveValue("energy",level));
                    strideEnd=now+EngineClock.legacyTicksToEngine(30); passiveReady=now+EngineClock.legacyTicksToEngine(40);
                    SkeletonServer.mod(owner,Attributes.MOVEMENT_SPEED,"stride",.105*HeroRoster.SKELETON.passiveValue("move_percent",level)/100.0);
                    fx(owner,"stride",owner.position(),dir,EngineClock.legacyTicksToEngine(30));
                } else if (!f.basic && t.isAlive() && SkeletonServer.marked(t,now)) {
                    SkeletonServer.rootAndBreak(t,now);
                }
            }
            if (f.basic) {
                fx(owner,"basic_end",pair.getValue().orElseThrow(),Vec3.ZERO,1);
                return true;
            }
        }
        f.remaining-=from.distanceTo(to);
        f.position=to;
        if (!blocked && f.remaining>.001) return false;
        if (f.basic) { fx(owner,"basic_end",to,Vec3.ZERO,1); return true; }
        if (f.returning || f.launch.distanceTo(to)<.005) {
            fx(owner,"q_end",to,Vec3.ZERO,1);
            return true;
        }
        f.returning=true; f.hits.clear(); f.remaining=to.distanceTo(f.launch);
        fx(owner,"q_back",to,f.launch.subtract(to).normalize(),(int)Math.ceil(f.remaining/EngineClock.perLegacyTickToEngine(Q_SPEED)));
        return false;
    }
    private boolean field(Field f, long now) {
        long age=now-f.start;
        if (age<0) return false;
        if (age>=EngineClock.legacyTicksToEngine(60)) return true;
        if (age==0) fx(owner,"r",f.center,Vec3.ZERO,EngineClock.legacyTicksToEngine(60));
        if (age%EngineClock.legacyTicksToEngine(2)!=0) return false;
        var c=f.center;
        var box=new AABB(c.x-3.4,c.y-.2,c.z-3.4,c.x+3.4,c.y+2.4,c.z+3.4);
        for (var t:world.getEntitiesOfClass(LivingEntity.class,box,this::target)) {
            var b=t.getBoundingBox();
            double dx=Math.max(0,Math.max(b.minX-c.x,c.x-b.maxX)), dz=Math.max(0,Math.max(b.minZ-c.z,c.z-b.maxZ));
            double farX=Math.max(Math.abs(b.minX-c.x),Math.abs(b.maxX-c.x)), farZ=Math.max(Math.abs(b.minZ-c.z),Math.abs(b.maxZ-c.z));
            double near=dx*dx+dz*dz;
            if ((near<=.65*.65 || near<=3.4*3.4 && farX*farX+farZ*farZ>=4) && f.hits.add(t.getId()) && hit(t,f.damage) && t.isAlive())
                SkeletonServer.mark(t,now);
        }
        return false;
    }
}
