    static final class ProbePlayer extends net.fabricmc.fabric.api.entity.FakePlayer {
        net.minecraft.world.level.GameType mode=net.minecraft.world.level.GameType.ADVENTURE;
        private net.minecraft.world.scores.PlayerTeam faction;
        @Override public net.minecraft.world.scores.PlayerTeam getTeam(){ return faction; }
        ProbePlayer(ServerLevel level,String name) {
            super(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),name));
            setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        }
        @Override public net.minecraft.world.level.GameType gameMode(){return mode==null?net.minecraft.world.level.GameType.ADVENTURE:mode;}
        @Override public boolean setGameMode(net.minecraft.world.level.GameType next){
            boolean changed=mode!=next;mode=next;next.updatePlayerAbilities(getAbilities());noPhysics=next==net.minecraft.world.level.GameType.SPECTATOR;return changed;
        }
        @Override public boolean isInvulnerableTo(ServerLevel w,DamageSource dmg){
            return isRemoved()||isSpectator()||MatchParticipant.waiting(this)||getAbilities().invulnerable;
        }
    }

    static ProbePlayer partner;
    private static void clearAlly() {
        if(partner==null)return;
        ArenaStatuses.clear(partner);
        if(partner.faction!=null)partner.level().getScoreboard().removePlayerFromTeam(partner.getScoreboardName());
        partner.level().removePlayerImmediately(partner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        partner=null;
    }
    private static void qaAlly(ServerPlayer p,double distance){
        var lvl=p.level();
        boolean enemy="stray_r".equals(qaCase);
        partner=new ProbePlayer(lvl,enemy?"EnemyQA":"AllyQA");
        // Use a real hero profile. Rescue skills intentionally ignore non-hero players.
        HeroProfile.get(partner).choose("skeleton").equip(
                java.util.Collections.nCopies(9,net.minecraft.world.item.ItemStack.EMPTY),0).save(partner);
        if(!enemy){
            partner.faction=p.getTeam();
            lvl.getScoreboard().addPlayerToTeam(partner.getScoreboardName(),p.getTeam());
        }
        var at=qaPoint().add(enemy?0:1.4,0,-distance);
        partner.snapTo(at.x,at.y,at.z,0,0);
        partner.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
        partner.setHealth(enemy?1000:200);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(
             java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                     net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE),List.of(partner)));
        lvl.addNewPlayer(partner);
        System.out.println((enemy?"QA_ENEMY":"QA_ALLY")+" case="+qaCase+" hp="+partner.getHealth()+" id="+partner.getId()+" active="+ArenaFields.recipient(p,partner,enemy?"enemy":"ally"));
    }
    static String qaCase="none";
    private static TrainingDummy qaBody;
    private static int qaSlot;
    private static long qaAt;
    private static float qaBase;
    private static boolean qaAttempt(ServerPlayer p,com.google.gson.JsonObject def,long now) {
        var skills=ArenaServer.combat(p).skills();
        if(dev.mobarena.fullmod.data.TargetCastRules.pointTarget(def))return skills.castTarget(qaSlot,now,qaBody);
        if(dev.mobarena.fullmod.data.TargetCastRules.groundPoint(def)||dev.mobarena.fullmod.data.TargetCastRules.cursorLanding(def))
            return skills.castGround(qaSlot,now,qaBody.position(),dev.mobarena.fullmod.Wire.CAST);
        return skills.cast(qaSlot,now);
    }
    private static net.minecraft.world.phys.Vec3 qaPoint(){return HubTraining.spawn().add(13,0,-23);}
    private static String qaId(ServerPlayer p){return qaSlot < 0 ? "basic" : ArenaServer.combat(p).skills().activeSkill(qaSlot);}
    private static boolean qaLevels(ServerPlayer p){
        var hero = HeroProfile.get(p);
        var grow=hero.progress(dev.mobarena.fullmod.Progression.fresh());
        int learned=0, gates=0;
        for(int level=1;level<=18;level++){
            if(grow.level()!=level || grow.points()!=1)return false;
            var ult=grow.learn(3);
            if((ult!=grow)!=(level==6||level==11||level==16))return false;
            if(ult!=grow){gates++;grow=ult;}
            else for(int index:new int[]{0,1,2}){
                var result=grow.learn(index);
                if(result!=grow){grow=result;break;}
            }
            if(grow.points()!=0)return false;
            learned++;
            if(level<18)grow=grow.gain(grow.need());
        }
        return hero.level()==18 && learned==18 && gates==3 && grow.build().equals(dev.mobarena.fullmod.Progression.trainingFull()) && grow.build().equals(hero.build());
    }
    private static String qaConsumedMark() {
        return switch(qaCase) {
            case "bogged_e" -> "bogged_venom_v20";
            case "illusioner_e" -> "illusion_spear_v20";
            case "stray_q", "stray_e" -> "stray_blight_v20";
            default -> null;
        };
    }
    private static void qaStage(ServerPlayer p,String cmd) {
        var combat=ArenaServer.combat(p);
        if(combat==null){System.out.println("QA_STAGE_FAILED cmd="+cmd);return;}
        var skills=combat.skills();
        long now=ArenaServer.now();
        if(cmd.equals("panel")){
            var details=dev.mobarena.fullmod.ControlTokens.DETAILS;
            if(!CombatSettings.enabled(p,details))CombatSettings.toggle(p,details);
            return;
        }
        if(cmd.equals("empty") || cmd.equals("balance")){
            if(cmd.equals("empty"))combat.resource(-4000);
            long clock=ArenaServer.now(p);
            System.out.println("QA_BALANCE case="+qaCase+" action="+cmd+" t="+clock
                +" tps="+dev.mobarena.fullmod.engine.EngineClock.targetTps()+" regen="+combat.resourceRegeneration(clock)
                +" resource="+combat.resource());
            return;
        }
        if(cmd.equals("form")){
            System.out.println("QA_FORM case="+qaCase+" perched="+DragonRework.perched(p)
                +" range="+combat.stat("attack_range")+" id="+skills.activeSkill(3)
                +" crystals="+DragonRework.activeCrystalCount(p,now)+" cd="+skills.cooldownTicks(3,now));
            return;
        }
        if(cmd.equals("probeHurt")){
            float before=p.getHealth();
            boolean took=p.hurtServer(p.level(),p.damageSources().mobAttack(qaBody),60f);
            System.out.println("QA_HURT case="+qaCase+" accepted="+took+" damage="+(before-p.getHealth())+" max="+p.getMaxHealth());
            return;
        }
        if(cmd.equals("probeAlly")){
            qaAlly(p,2.1);
            return;
        }
        if(cmd.equals("probeSlow")){
            boolean slowed=ArenaStatuses.apply(p,qaBody,"slow",.25,60,1,"",1,false,now);
            System.out.println("QA_SLOW case="+qaCase+" applied="+slowed);
            return;
        }
        if(cmd.equals("probeBefore")){
            System.out.println("QA_BEFORE case="+qaCase+" taunt="+ArenaStatuses.hasFrom(qaBody,"taunt",p)
                +" slow="+ArenaStatuses.stacks(qaBody,"slow")+" preDamage="+(qaBase-qaBody.getHealth())
                +" shield="+ArenaStatuses.shieldAmount(p)+" max="+p.getMaxHealth()+" AP="+combat.stat("ability_power"));
            return;
        }
        if(cmd.equals("observe")){
            if("stray_r".equals(qaCase) && partner!=null)
                System.out.println("QA_FROZEN case="+qaCase+" hp="+partner.getHealth()+" rooted="+ArenaStatuses.hasFrom(partner,"root",p)
                    +" stacks="+ArenaStatuses.stacksFrom(p,partner,"stray_blight_v20"));
            if("illusioner_r".equals(qaCase) && partner!=null)
                System.out.println("QA_BOX case="+qaCase+" held="+SunPrismRework.boxed(partner)
                    +" protected="+ArenaStatuses.hasFrom(partner,"invulnerable",p));
            String mark=qaConsumedMark();
            if(mark!=null)
                System.out.println("QA_CONSUMED case="+qaCase+" key="+mark+" after="+ArenaStatuses.stacksFrom(p,qaBody,mark));
            System.out.println("QA_STATE case="+qaCase+" passenger="+(partner!=null && V19SignatureMechanics.beingCarried(partner))
                    +" carried="+V19SignatureMechanics.beingCarried(p)
                    +" pact="+ArenaStatuses.hasFrom(p,"evoker_undying_totem_v19",p)
                    +" bond="+(partner!=null && ArenaStatuses.hasFrom(partner,"iron_golem_bond_v19",p))
                    +" plague="+ArenaStatuses.hasFrom(qaBody,"zombie_plague_v19",p));
            if(qaCase.equals("evoker_r") || qaCase.equals("magma_cube_r")){
                p.hurtServer(p.level(),p.damageSources().mobAttack(qaBody),100000f);
                System.out.println("QA_FATAL case="+qaCase+" hp="+p.getHealth()
                        +" grace="+ArenaStatuses.hasFrom(p,"evoker_totem_grace_v19",p)
                        +" split="+V19SignatureMechanics.splitting(p)
                        +" cores="+skills.summons().liveEntities("passive_split",false,now).size());
            }else if(qaCase.equals("iron_golem_w") && partner!=null){
                float before=p.getHealth();
                double shield=ArenaStatuses.shieldAmount(partner);
                partner.hurtServer(p.level(),partner.damageSources().mobAttack(qaBody),120f);
                System.out.println("QA_SHARE case="+qaCase+" loss="+(before-p.getHealth())
                        +" absorbed="+(shield-ArenaStatuses.shieldAmount(partner)));
            }else if(qaCase.equals("breeze_w")){
                float before=p.getHealth(), bodyBefore=qaBody.getHealth();
                var arrow=p.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                        .getOrThrow(net.minecraft.world.damagesource.DamageTypes.ARROW);
                p.hurtServer(p.level(),new DamageSource(arrow,qaBody),120f);
                System.out.println("QA_REFLECT case="+qaCase+" loss="+(before-p.getHealth())
                        +" returned="+(bodyBefore-qaBody.getHealth()));
            }else if(qaCase.equals("piglin_e")){
                combat.tapTarget(now,qaBody,null);
            }
            return;
        }
        if(cmd.equals("result")){
            if(qaCase.equals("magma_cube_r") || qaCase.equals("piglin_e"))
                System.out.println("QA_FOLLOWUP case="+qaCase+" ratio="+p.getHealth()/p.getMaxHealth()
                        +" split="+V19SignatureMechanics.splitting(p)+" cooldown="+V19SignatureMechanics.splitCooldownSeconds(p,now)
                        +" ricochet="+ArenaStatuses.hasFrom(qaBody,"piglin_coin_shred_v19",p));
            if(qaSlot>=0){
                var charge=skills.chargeState(qaId(p),now);
                if(charge!=null)System.out.println("QA_CHARGES case="+qaCase+" available="+charge.available()
                    +" max="+charge.maximum()+" next="+(charge.nextAt()-now));
            }
            System.out.println("QA_RESULT case="+qaCase+" id="+qaId(p)+" t="+(now-qaAt)+" cd="+(qaSlot<0?0:skills.cooldownTicks(qaSlot,now))+" resource="+ArenaServer.resource(p)
                +" hp="+p.getHealth()+" shield="+ArenaStatuses.shieldAmount(p)+" dmg="+(qaBase-qaBody.getHealth())+" move="+p.position().subtract(qaPoint()).horizontalDistance());
            if(partner!=null && !"stray_r".equals(qaCase))System.out.println("QA_FRIEND case="+qaCase+" hp="+partner.getHealth()
                +" shield="+ArenaStatuses.shieldAmount(partner)+" held="+SunPrismRework.boxed(partner)
                +" distance="+partner.position().subtract(qaPoint()).horizontalDistance());
            clearAlly();
            combat.stop();
            qaBody.clearStation();qaBody=null;
            return;
        }
        if(cmd.equals("basic")){
            qaAt=now;
            combat.tapTarget(now,qaBody,null);
            System.out.println("QA_TAP case="+qaCase+" windup="+combat.windingBasic()+" distance="+p.distanceTo(qaBody));
            return;
        }
        if(cmd.equals("start")){
            qaAt=now;
            String mark=qaConsumedMark();
            if(mark!=null){
                combat.stop();
                qaBase=qaBody.getHealth();
                System.out.println("QA_MARK case="+qaCase+" key="+mark+" before="+ArenaStatuses.stacksFrom(p,qaBody,mark));
            }
            if("husk_q".equals(qaCase)){
                combat.stop();
                qaBase=qaBody.getHealth();
                System.out.println("QA_GRIEVOUS case="+qaCase+" active="+ArenaStatuses.stacks(qaBody,"grievous")+" preDamage="+(qaBody.getMaxHealth()-qaBase));
            }
            p.setYRot(180);p.setXRot(0);p.setYHeadRot(180);p.yBodyRot=180;
            System.out.println("QA_START case="+qaCase+" id="+qaId(p)+" t="+now+" resource="+ArenaServer.resource(p)+" hp="+p.getHealth());
            return;
        }
        if(qaBody!=null)qaBody.clearStation();clearAlly();
        String[] args=cmd.split(";");
        qaCase=args[0];qaSlot=Integer.parseInt(args[1]);
        double distance=Double.parseDouble(args[2]);
        MatchParticipant.move(p,p.level(),qaPoint(),180,0);
        qaBody=TrainingDummy.spawn(p.level(),qaPoint().add(0,0,-distance),"标靶");
        qaBase=qaBody.getMaxHealth();
        OpTraining.restorePreferences(p,false,false);
        if("stray_r".equals(qaCase))qaAlly(p,distance+1.3); // The intervening dummy must not block an enemy hero.
        else if("illusioner_r".equals(qaCase))qaAlly(p,1.8);
        else if(Set.of("shulker_e","witch_w","witch_r","zombie_villager_w","zombie_villager_e","zombie_villager_r","camel_husk_w","iron_golem_w","camel_husk_r","zombie_nautilus_w","bee_w","drowned_e").contains(qaCase))
            qaAlly(p,distance);
        if(qaSlot>=0){
            // Start at full resource with missing health so recovery and lifesteal can be observed.
            var def=dev.mobarena.fullmod.data.ArenaCatalog.snapshot().skill(ArenaServer.heroId(p),qaId(p));
            var full=HeroProfile.get(p);
            try {
                full.progress(dev.mobarena.fullmod.Progression.fresh()).save(p);
                double original=combat.resource();
                boolean locked=qaAttempt(p,def,now);
                System.out.println("QA_LOCKED case="+qaCase+" rank="+ArenaServer.rank(p,qaSlot)+" accepted="+locked+" minus="+(original-combat.resource())+" cd="+skills.cooldownTicks(qaSlot,now));
            } finally { full.save(p); }
            if(ArenaJson.num(def,"cost",0)>0){
                combat.resource(-4000);
                boolean accepted=qaAttempt(p,def,now);
                System.out.println("QA_POOR case="+qaCase+" accepted="+accepted+" resource="+combat.resource()+" cd="+skills.cooldownTicks(qaSlot,now));
            }
            combat.resource(4000);
            p.setHealth(.68f*p.getMaxHealth());
        }
        System.out.println("QA_READY case="+qaCase+" hero="+ArenaServer.heroId(p)+" rank="+(qaSlot<0?0:ArenaServer.rank(p,qaSlot))+" id="+qaId(p)+" levels="+qaLevels(p)
                +" target="+qaBody.getId()+" cooldowns="+!OpTraining.freeCooldown(p)+" resourceCosts="+!OpTraining.freeResource(p)+" range="+combat.stat("attack_range")+" source="+p.getId());
    }
