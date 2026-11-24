package dev.mobarena.fullmod.server;

import dev.mobarena.fullmod.Wire;
import dev.mobarena.fullmod.TrainingTokens;
import dev.mobarena.fullmod.Progression;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.*;

public final class SkeletonServer {
    private static final Map<UUID,SkeletonCombat> HEROES=new HashMap<>();
    private static final Map<LivingEntity,Debuffs> DEBUFFS=new HashMap<>();
    private static final Map<UUID,Mob> DUMMIES=new HashMap<>();
    private static final class Debuffs { long mark, slow, root, broken; }
    private SkeletonServer() {}
    public static void init() {
        SkeletonProfile.register();
        Wardrobe.register();
        OpTraining.register();
        ServerPlayNetworking.registerGlobalReceiver(Wire.Input.TYPE,(input,ctx)->input(ctx.player(),input));
        ServerPlayConnectionEvents.JOIN.register((handler,sender,server)->{
            var p=handler.player;
            if (active(p)) {
                resume(p,false);
                var profile = SkeletonProfile.get(p);
                say(p, "已恢复骷髅 · 等级 " + profile.level() + " · 可用技能点 " + profile.points());
            } else {
                HeroKit.giveSelector(p);
                say(p,"骷髅试炼 · 右键英雄名册开始，或输入 /mobarena select");
            }
            sync(p);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{
            clear(handler.player);
            removeDummy(handler.player);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive)->{
            clear(old);
            if (active(p)) resume(p,!alive);
            sync(p);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{ HEROES.clear(); DEBUFFS.clear(); DUMMIES.clear(); });
        ServerLivingEntityEvents.AFTER_DEATH.register((dead,source)->{
            if (dead instanceof ServerPlayer p) clear(p);
            if (source.getEntity() instanceof ServerPlayer p && active(p) && p!=dead) gain(p,12);
        });
        ServerEntityEvents.ENTITY_LOAD.register((e,world)->{
            if (e instanceof ItemEntity drop && HeroKit.isKit(drop.getItem())) e.discard();
        });
        AttackEntityCallback.EVENT.register((p,w,hand,target,hit)->
                p instanceof ServerPlayer sp && active(sp) ? InteractionResult.FAIL : InteractionResult.PASS);
        CommandRegistrationCallback.EVENT.register((dispatcher,access,env)->dispatcher.register(
                Commands.literal("mobarena")
                        .then(Commands.literal("kit").executes(c->{HeroKit.giveSelector(c.getSource().getPlayerOrException());return 1;}))
                        .then(Commands.literal("select").executes(c->{select(c.getSource().getPlayerOrException());return 1;}))
                        .then(Commands.literal("leave").executes(c->{leave(c.getSource().getPlayerOrException());return 1;}))
                        .then(Commands.literal("level").requires(s->s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c->{level(c.getSource().getPlayerOrException());return 1;}))
                        .then(Commands.literal("dummy").requires(s->s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .executes(c->{dummy(c.getSource().getPlayerOrException());return 1;}))));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            long now=server.overworld().getGameTime();
            DEBUFFS.entrySet().removeIf(e->expire(e.getKey(),e.getValue(),now));
            for (var p:server.getPlayerList().getPlayers()) {
                if (!p.isAlive() || !active(p)) continue;
                var h=HEROES.get(p.getUUID());
                boolean lostTrainingPermission = SkeletonProfile.get(p).beforeTraining().isPresent() && !HeroKit.op(p);
                if (h==null || h.world!=p.level() || h.owner!=p || lostTrainingPermission) {
                    clear(p); resume(p,false); h=HEROES.get(p.getUUID());
                }
                p.setSprinting(false);
                if (p.getFoodData().getFoodLevel()<20) p.getFoodData().setFoodLevel(20);
                if (now%10==0) HeroKit.repair(p);
                h.tick(now);
                if (now%4==0) sync(p);
            }
        });
    }

    static void tip(ServerPlayer p,String msg) { p.displayClientMessage(Component.literal(msg),true); }
    private static void say(ServerPlayer p,String msg) { p.sendSystemMessage(Component.literal(msg)); }
    public static boolean active(ServerPlayer p) { return SkeletonProfile.get(p).active(); }
    private static long now(ServerPlayer p) { return p.level().getGameTime(); }
    private static void input(ServerPlayer p,Wire.Input input) {
        if (!p.isAlive() || p.isSpectator()) return;
        if (input.action()==Wire.SELECT) { select(p); return; }
        if (!active(p)) return;
        var h=HEROES.get(p.getUUID());
        if (h==null || h.world!=p.level()) return;
        int i=input.slot()-2;
        switch(input.action()) {
            case Wire.TEST_COOLDOWN, Wire.TEST_LEVEL -> {
                var token = input.action() == Wire.TEST_COOLDOWN ? TrainingTokens.COOLDOWN : TrainingTokens.LEVEL;
                if (input.slot() == token.index && p.containerMenu == p.inventoryMenu) OpTraining.use(p, token);
                return;
            }
            case Wire.BASIC_START -> { if (p.containerMenu==p.inventoryMenu && p.getInventory().getSelectedSlot()==0) h.pressBasic(now(p)); }
            case Wire.BASIC_STOP -> h.held=false;
            case Wire.CAST -> {
                if (i<0 || i>3 || p.containerMenu!=p.inventoryMenu) return;
                h.held=false;
                h.cast(i,now(p));
                HeroKit.selectWeapon(p,0);
            }
            case Wire.UPGRADE -> {
                if (i<0 || i>3) return;
                upgrade(p,i);
                HeroKit.selectWeapon(p,0);
            }
            case Wire.LEAVE -> { if (HeroKit.op(p)) leave(p); }
            case Wire.LEVEL_UP -> { if (HeroKit.op(p)) level(p); }
            default -> { return; }
        }
        sync(p);
    }
    private static void select(ServerPlayer p) {
        if (active(p) || !p.isAlive() || p.isSpectator()) return;
        if (!ServerPlayNetworking.canSend(p,Wire.State.TYPE)) { say(p,"请使用 MobArena 模组客户端"); return; }
        HeroKit.equip(p);
        resume(p,false);
        say(p,"已选择骷髅 · 数字键 2–5 松开施法，右键取消预览，Ctrl 加数字键升级");
        sync(p);
    }
    private static void resume(ServerPlayer p,boolean full) {
        var profile = SkeletonProfile.get(p);
        if (profile.beforeTraining().isPresent() && !HeroKit.op(p)) profile.restoreTraining().save(p);
        HEROES.put(p.getUUID(),new SkeletonCombat(p));
        attributes(p,full);
        HeroKit.repair(p);
        sendDebuffs(p);
    }
    private static void clear(ServerPlayer p) {
        var h=HEROES.remove(p.getUUID());
        if (h!=null) { h.cancelDraw(); h.persist(); h.clearShields(); }
        mod(p,Attributes.MOVEMENT_SPEED,"stride",0);
    }
    private static void leave(ServerPlayer p) {
        if (!active(p)) return;
        clear(p);
        var profile = SkeletonProfile.get(p);
        if (profile.beforeTraining().isPresent()) profile.restoreTraining().save(p);
        float fraction=p.getHealth()/p.getMaxHealth();
        p.getAttribute(Attributes.MAX_HEALTH).removeModifier(HeroKit.id("health"));
        mod(p,Attributes.MOVEMENT_SPEED,"speed",0);
        mod(p,Attributes.MAX_ABSORPTION,"shields",0);
        p.setHealth(Math.max(1,p.getMaxHealth()*fraction));
        HeroKit.restore(p);
        HeroKit.giveSelector(p);
        sync(p);
        say(p,"已退出骷髅，原快捷栏已恢复");
    }
    static void mod(LivingEntity e,Holder<Attribute> key,String name,double amount) {
        var a=e.getAttribute(key);
        if (a==null) return;
        var id=HeroKit.id(name);
        if (amount==0) a.removeModifier(id);
        else a.addOrUpdateTransientModifier(new AttributeModifier(id,amount,AttributeModifier.Operation.ADD_VALUE));
    }
    private static void attributes(ServerPlayer p,boolean full) {
        float fraction=p.getHealth()/p.getMaxHealth();
        var health=p.getAttribute(Attributes.MAX_HEALTH);
        var id=HeroKit.id("health");
        // A permanent modifier survives vanilla's HP clamp during player data loading.
        health.addOrReplacePermanentModifier(new AttributeModifier(id,SkeletonProfile.get(p).hp()-health.getBaseValue(),AttributeModifier.Operation.ADD_VALUE));
        p.setHealth(full ? p.getMaxHealth() : Math.max(1,p.getMaxHealth()*fraction));
        mod(p,Attributes.MOVEMENT_SPEED,"speed",.105-p.getAttributeBaseValue(Attributes.MOVEMENT_SPEED));
        mod(p,Attributes.MAX_ABSORPTION,"shields",128);
    }
    private static void gain(ServerPlayer p,int amount) {
        var old=SkeletonProfile.get(p);
        var updated=old.progress(old.build().gain(amount));
        updated.save(p);
        if (updated.level()>old.level()) {
            attributes(p,false);
            say(p,"骷髅升至 "+updated.level()+" 级 · 可用技能点 "+updated.points());
        }
        sync(p);
    }
    private static void level(ServerPlayer p) {
        if (!active(p)) return;
        var profile=SkeletonProfile.get(p);
        if (profile.need()==0) { tip(p,"英雄已满级"); return; }
        gain(p,profile.need()-profile.xp());
    }
    static void toggleTrainingLevel(ServerPlayer p) {
        if (!active(p) || !HeroKit.op(p)) return;
        clear(p);
        var profile = SkeletonProfile.get(p).toggleTraining();
        profile.save(p);
        resume(p, true);
        say(p, "训练等级 " + profile.level() + " · 退出英雄后恢复原进度");
        sync(p);
    }
    private static void upgrade(ServerPlayer p,int i) {
        var profile=SkeletonProfile.get(p);
        int rank=profile.rank(i);
        int required=Progression.requiredLevel(i,rank+1);
        if (rank>=Progression.MAX_RANK) tip(p,"此技能已满阶");
        else if (profile.level()<required) tip(p,"需要英雄 "+required+" 级");
        else if (profile.points()<1) tip(p,"技能点不足");
        else {
            profile.progress(profile.build().learn(i)).save(p);
            tip(p,HeroKit.NAMES[i+1]+" · "+(rank+1)+" 阶");
        }
    }
    private static int left(long until,long now) { return (int)Math.clamp(until-now,0,Integer.MAX_VALUE); }
    static void sync(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p,Wire.State.TYPE)) return;
        var profile=SkeletonProfile.get(p);
        var h=HEROES.get(p.getUUID());
        long now=now(p);
        boolean on=profile.active() && h!=null;
        boolean showCooldown = on && !OpTraining.freeCooldown(p);
        var s=new Wire.State(on,profile.level(),profile.xp(),profile.need(),profile.points(),p.getHealth(),p.getMaxHealth(),on?h.energy:0,80,
                on?h.shieldW+h.shieldE:0,profile.rank(0),profile.rank(1),profile.rank(2),profile.rank(3),
                showCooldown?left(h.cooldown[0],now):0,showCooldown?left(h.cooldown[1],now):0,
                showCooldown?left(h.cooldown[2],now):0,showCooldown?left(h.cooldown[3],now):0,
                on?left(h.strideEnd,now):0,on?left(h.hasteEnd,now):0,
                on?left(Math.max(h.shieldW>0?h.shieldWEnd:0,h.shieldE>0?h.shieldEEnd:0),now):0);
        if (on && ServerPlayNetworking.canSend(p,Wire.Guards.TYPE)) {
            var guards=new Wire.Guards(h.shieldW,h.shieldW>0 ? left(h.shieldWEnd,now) : 0,
                    h.shieldE,h.shieldE>0 ? left(h.shieldEEnd,now) : 0);
            if (!guards.equals(h.lastGuards)) {
                ServerPlayNetworking.send(p,guards);
                h.lastGuards=guards;
            }
        }
        if (h!=null && s.equals(h.lastState)) return;
        ServerPlayNetworking.send(p,s);
        if (h!=null) h.lastState=s;
    }
    static boolean marked(LivingEntity t,long now) { var d=DEBUFFS.get(t); return d!=null && d.mark>now; }
    static boolean rooted(LivingEntity t,long now) { var d=DEBUFFS.get(t); return d!=null && d.root>now; }
    private static void sendDebuffs(LivingEntity t) {
        if (!(t instanceof ServerPlayer p) || !active(p) || !ServerPlayNetworking.canSend(p,Wire.Debuffs.TYPE)) return;
        var d=DEBUFFS.get(t);
        long now=now(p);
        var message=d==null ? new Wire.Debuffs(0,0,0,0) :
                new Wire.Debuffs(left(d.mark,now),left(d.root,now),left(d.broken,now),left(d.slow,now));
        ServerPlayNetworking.send(p,message);
    }
    static void clearSlow(LivingEntity t) {
        var d=DEBUFFS.get(t);
        if (d!=null) d.slow=0;
        mod(t,Attributes.MOVEMENT_SPEED,"slow",0);
        sendDebuffs(t);
    }
    static void mark(LivingEntity t,long now) {
        var d=DEBUFFS.computeIfAbsent(t,k->new Debuffs());
        d.mark=now+60; d.slow=now+24;
        var speed=t.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed!=null) speed.addOrUpdateTransientModifier(new AttributeModifier(HeroKit.id("slow"),-.5,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        sendDebuffs(t);
    }
    static void rootAndBreak(LivingEntity t,long now) {
        var d=DEBUFFS.computeIfAbsent(t,k->new Debuffs());
        d.root=now+9; d.broken=now+60;
        var speed=t.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed!=null) speed.addOrUpdateTransientModifier(new AttributeModifier(HeroKit.id("root"),-1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        t.setDeltaMovement(0,t.getDeltaMovement().y,0);
        if (t instanceof ServerPlayer) t.hurtMarked=true;
        if (!(t instanceof ServerPlayer p && active(p))) mod(t,Attributes.ARMOR,"armor_break",-12);
        sendDebuffs(t);
    }
    static double defense(LivingEntity t) {
        var d=DEBUFFS.get(t);
        return t instanceof ServerPlayer p && active(p) ? 8+.85*Math.max(0,SkeletonProfile.get(p).level()-1)
                -(d!=null && d.broken>now(p)?12:0) : 0;
    }
    private static boolean expire(LivingEntity t,Debuffs d,long now) {
        if(t.isRemoved() || !t.isAlive()) return true;
        if(d.root!=0 && d.root<=now) { mod(t,Attributes.MOVEMENT_SPEED,"root",0); d.root=0; }
        if(d.slow!=0 && d.slow<=now) { clearSlow(t); }
        if(d.broken!=0 && d.broken<=now) { mod(t,Attributes.ARMOR,"armor_break",0); d.broken=0; }
        return Math.max(Math.max(d.root,d.slow),Math.max(d.mark,d.broken))<=now;
    }
    private static void removeDummy(ServerPlayer p) {
        var old=DUMMIES.remove(p.getUUID());
        if (old!=null && !old.isRemoved()) old.discard();
    }
    private static void dummy(ServerPlayer p) {
        var world=p.level();
        var yaw=Math.toRadians(p.getYRot());
        var start=p.position().add(-Math.sin(yaw)*7.8,2.5,Math.cos(yaw)*7.8);
        var floor=world.clip(new ClipContext(start,start.add(0,-8,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if (floor.getType()==HitResult.Type.MISS) { tip(p,"请面向开阔平地"); return; }
        var dummy=EntityType.HUSK.create(world,EntitySpawnReason.COMMAND);
        if (dummy==null) return;
        dummy.snapTo(floor.getLocation());
        if (!world.noCollision(dummy)) { tip(p,"训练位置被挡住了"); return; }
        removeDummy(p);
        dummy.setNoAi(true);
        dummy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        dummy.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        dummy.setHealth(1000);
        dummy.setCustomName(Component.literal("训练傀儡"));
        dummy.setCustomNameVisible(true);
        if(world.addFreshEntity(dummy)) DUMMIES.put(p.getUUID(),dummy);
        say(p,"训练傀儡 · 1000 生命 · 前方 7.8 格");
    }
}
