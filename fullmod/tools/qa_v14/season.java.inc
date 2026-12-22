    // Injected only into a copy in target/v14/qa. No console command or networking hook ships.
    private int qaPhase;
    private double qaAttack;
    private long qaGold;
    private int qaSlot;
    private long qaStarted, qaCooldownEnd;
    private int qaAge;

    private static void qaRequire(boolean value, String reason) {
        if (!value) throw new IllegalStateException(reason);
    }

    private static long qaMoney(ServerPlayer p) {
        return BattleLoadout.snapshot(p).gold();
    }

    private static int qaSlot(ServerPlayer p, String id) {
        var slots = BattleLoadout.snapshot(p).equipment();
        for (int i = 0; i < slots.size(); i++) if (id.equals(slots.get(i).id())) return i;
        return -1;
    }

    private static void qaAudio(ServerPlayer p) throws java.io.IOException {
        var catalog = dev.mobarena.fullmod.data.ArenaCatalog.snapshot().professions();
        var registered = new java.util.HashSet<String>();
        var files = new java.util.HashSet<String>();
        JsonObject bank;
        try (var input = MatchRoom.class.getResourceAsStream("/assets/mobarena/sounds.json")) {
            qaRequire(input != null, "Server missing sound bank");
            bank = com.google.gson.JsonParser.parseReader(
                new java.io.InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        }
        for (var hero : catalog.values()) {
            var actions = new ArrayList<JsonObject>();
            actions.add(hero);
            for (var skill : hero.getAsJsonObject("skills").entrySet()) {
                var action = skill.getValue().getAsJsonObject();
                if (action.has("sounds")) actions.add(action);
            }
            for (var action : actions) {
                for (var entry : action.getAsJsonObject("sounds").entrySet()) {
                    var cue = CombatSounds.resolve(hero, action == hero ? null : action, entry.getKey());
                    String expected = entry.getValue().getAsString();
                    qaRequire(cue != null && expected.equals(cue.sound()) && cue.volume() > 0, "Bad cue " + expected);
                    var id = net.minecraft.resources.Identifier.parse(expected);
                    qaRequire(id.getNamespace().equals("mobarena") && bank.has(id.getPath()), "Unknown " + expected);
                    registered.add(expected);
                    for (var sound : bank.getAsJsonObject(id.getPath()).getAsJsonArray("sounds")) {
                        var clip = net.minecraft.resources.Identifier.parse(sound.getAsString());
                        String path = "/assets/" + clip.getNamespace() + "/sounds/" + clip.getPath() + ".ogg";
                        qaRequire(MatchRoom.class.getResource(path) != null, "Missing " + path);
                        files.add(path);
                    }
                }
            }
        }
        CombatSounds.basic(p, "release");
        System.out.println("QA_SEASON_SERVER_AUDIO events=" + registered.size() + " clips=" + files.size()
                + " heroes=" + catalog.size());
    }

    private void qaSummoners(ServerPlayer p) {
        qaRequire(runes.spells(p.getUUID()).equals(List.of("barrier", "smite")), "Lost draft spells");
        var before = BattleLoadout.snapshot(p).summoners();
        qaRequire(before.size() == 2 && "barrier".equals(before.get(0).id()) && "smite".equals(before.get(1).id())
                && before.stream().allMatch(s -> s.enabled() && s.cooldownTicks() == 0), "Spell loadout " + before);
        qaRequire(MatchEconomy.smiteDamage(p) == 600 && MatchEconomy.smiteCharges(p) == 2,
                "Unexpected starting Smite damage or charges");
        double summonerHaste = ArenaServer.stat(p, "summoner_haste"), itemHaste = ArenaServer.stat(p, "item_haste");
        qaRequire(Math.abs(summonerHaste - 18) < .01 && Math.abs(itemHaste - 10) < .01,
                "Cosmic Insight bonuses " + summonerHaste + "/" + itemHaste);
        System.out.println("QA_SEASON_RUNES cosmic summonerHaste=" + summonerHaste + " itemHaste=" + itemHaste);

        qaRequire(BattleLoadout.useSummoner(p, 0), "Level 1 Barrier activation rejected");
        var barrier = ArenaShields.layers(p).stream()
                .filter(layer -> layer.source == p && layer.key.equals("summoner_barrier")).findFirst().orElseThrow();
        qaRequire(Math.abs(barrier.amount - 120) < .01 && barrier.until - barrier.born ==
                dev.mobarena.fullmod.engine.EngineClock.secondsToTicks(2.5), "Barrier value or duration " + barrier.amount);
        var post = BattleLoadout.snapshot(p).summoners();
        int cooldown = post.getFirst().cooldownTicks();
        int expected = dev.mobarena.fullmod.engine.EngineClock.secondsToTicks(180 * 100d / 118);
        qaRequire(Math.abs(cooldown - expected) <= 1 && post.getFirst().totalCooldownTicks() == cooldown
                && post.get(1).cooldownTicks() == 0 && !BattleLoadout.useSummoner(p, 0),
                "Barrier cooldown or spell isolation " + post);
        System.out.println("QA_SEASON_SUMMONERS q=barrier shield=" + barrier.amount + " cooldown=" + cooldown
                + " e=smite damage=" + MatchEconomy.smiteDamage(p));
    }

    private void qaStart(ServerPlayer p) throws java.io.IOException {
        qaRequire(active() && !paused() && !map.singleLane() && soloExit() && terrain.ready(), "Not in solo Rift");
        qaRequire(bots.size() == 9 && players().size() == 10 && draft.count(0) == 5 && draft.count(1) == 5,
                "Expected 5v5 with nine bots");
        qaRequire(lane(p).equals("bot") && HeroProfile.get(p).hero().equals("skeleton")
                && players().stream().allMatch(ArenaServer::active), "Did not equip all ten heroes");
        qaRequire(economy.atShop(p), "Not in fountain");
        System.out.println("QA_SEASON_PLAYING bots=" + bots.size() + " lane=" + lane(p) + " hero=" + HeroProfile.get(p).hero());
        qaStarted = level.getGameTime();
        qaAge = age();
        qaSummoners(p);

        var ally = bots.values().stream().filter(b -> side(b) == side(p)).findFirst().orElseThrow();
        var first = HeroProfile.get(p);
        var friend = HeroProfile.get(ally);
        qaRequire(first.level() == 1 && first.xp() == 0 && first.need() == 280, "Wrong XP table " + first.need());
        for (int i = 0; i < 2; i++) shareXp(List.of(p, ally), 3);
        qaRequire(HeroProfile.get(p).xp() == first.xp() + 3 && HeroProfile.get(ally).xp() == friend.xp() + 3,
                "Shared fractional XP did not carry");
        xp(p, first.need() - 3);
        var next = HeroProfile.get(p);
        qaRequire(next.level() == 2 && next.xp() == 0 && next.need() == 380, "XP rollover");
        System.out.println("QA_SEASON_XP shared=3 level=" + next.level() + " need=" + next.need());

        qaAudio(p);
        qaGold = qaMoney(p);
        qaAttack = ArenaServer.stat(p, "attack_damage");
        qaRequire(qaGold == 500, "Wrong starting gold " + qaGold);
        act(p, "buy", "zhonya");
        act(p, "buy", "pet_red");
        act(p, "buy", "atlas");
        qaRequire(qaMoney(p) == qaGold && qaSlot(p, "zhonya") < 0 && qaSlot(p, "pet_red") < 0
                && qaSlot(p, "atlas") < 0, "Shop did not reject invalid purchases");
        System.out.println("QA_SEASON_START gold=" + qaGold + " ad=" + qaAttack);
    }

    private void qaShop(ServerPlayer p) {
        // Separate the skill from the basic release in qaAudio so both can be identified by ear.
        var shaft = ArenaServer.definition(p).getAsJsonObject("skills").getAsJsonObject("shaft");
        CombatSounds.skill(p, shaft, "release");
        int starter = qaSlot(p, "doran_blade");
        double attack = ArenaServer.stat(p, "attack_damage");
        qaRequire(starter >= 0 && qaMoney(p) == qaGold - 450, "Starter purchase via room packet failed");
        qaRequire(Math.abs(attack - qaAttack - 10) < .01, "Starter attack delta " + (attack - qaAttack));
        act(p, "sell", Integer.toString(starter));
        qaRequire(qaMoney(p) == qaGold - 450 + 315 && qaSlot(p, "doran_blade") < 0
                && Math.abs(ArenaServer.stat(p, "attack_damage") - qaAttack) < .01, "Starter sale or rollback failed");
        act(p, "buy", "potion");
        int potion = qaSlot(p, "potion");
        qaRequire(qaMoney(p) == qaGold - 450 + 315 - 50 && potion >= 0, "Potion purchase failed");
        p.setHealth(p.getMaxHealth() - 100);
        float wounded = p.getHealth();
        qaRequire(BattleLoadout.useEquipment(p, potion) && qaSlot(p, "potion") < 0
                && Math.abs(p.getHealth() - wounded - 48) < .01, "Time Warp instant potion recovery");
        System.out.println("QA_SEASON_POTION price=50 immediate=" + (p.getHealth() - wounded) + " emptied=" + potion);
        qaRequire(reward(p, 20000, 0) == 20000, "QA gold grant failed");
        long before = qaMoney(p);
        double ap = ArenaServer.stat(p, "ability_power");
        act(p, "buy", "spark");
        act(p, "buy", "spark");
        act(p, "buy", "luden");
        qaRequire(qaMoney(p) == before - 2850 && qaSlot(p, "spark") < 0 && qaSlot(p, "luden") >= 0,
                "Failed two-component credit");
        qaRequire(Math.abs(ArenaServer.stat(p, "ability_power") - ap - 100) < .01, "AP after component replacement");
        act(p, "buy", "luden");
        qaRequire(qaMoney(p) == before - 2850, "Duplicate legendary was bought");
        act(p, "buy", "zhonya");
        qaSlot = qaSlot(p, "zhonya");
        qaRequire(qaSlot >= 0 && qaMoney(p) == before - 6100, "Zhonya purchase failed");
        System.out.println("QA_SEASON_SHOP starterAD=" + (attack - qaAttack) + " refund=315 paid=" + (before - qaMoney(p)));
    }

    private void qaLane(ServerPlayer p) {
        act(p, "buy", "boots");
        qaRequire(qaSlot(p, "boots") >= 0, "No boots in normal slots");
        long before = qaMoney(p);
        qaRequire(MatchEconomy.minionGold(p, "mid", 20) == 10, "Missing off-lane deduction");
        for (int i = 0; i < 99; i++)
            qaRequire(MatchEconomy.minionGold(p, "bot", 20) == 20, "Early bonus before 100");
        qaRequire(qaMoney(p) == before && qaSlot(p, "boots") >= 0, "Early boot slot");
        qaRequire(MatchEconomy.minionGold(p, "bot", 20) == 20 && qaMoney(p) == before + 300, "Missing 100-CS reward");
        qaRequire(MatchEconomy.minionGold(p, "bot", 20) == 22 && economy.takedownBonus(p, false) == 50,
                "Missing post-quest rewards");
        var root = new JsonObject();
        economy.write(p, root);
        qaRequire(root.get("bootSlot").getAsBoolean() && root.get("boots").getAsString().equals("boots")
                && qaSlot(p, "boots") < 0, "Boot slot migration");
        act(p, "buy", "berserker");
        economy.write(p, root);
        qaRequire(root.get("boots").getAsString().equals("berserker") && qaMoney(p) == before + 300 - 800,
                "Boot upgrade price or placement");
        System.out.println("QA_SEASON_LANE cs=100 reward=300 extra=2 takedown=50 boots=berserker");
    }

    private void qaJungle(ServerPlayer p) {
        var bot = bots.values().stream().filter(b -> side(b) == side(p) && lane(b).equals("jungle"))
                .findFirst().orElseThrow();
        var pos = bot.position();
        try {
            var spawn = map.fountain(side(bot));
            bot.setPos(spawn.x, spawn.y, spawn.z);
            if (MatchEconomy.pet(bot).isBlank()) {
                reward(bot, 500, 0);
                act(bot, "buy", "pet_red");
            }
            String pet = MatchEconomy.pet(bot);
            qaRequire(!pet.isBlank() && qaSlot(bot, pet) >= 0, "No pet for jungle bot");
            for (int i = 0; i < 34; i++) {
                qaRequire(MatchEconomy.smiteDamage(bot) == (i < 20 ? 600 : 900), "Wrong Smite damage at " + i);
                qaRequire(MatchEconomy.camp(bot) == 0, "Early jungle bonus");
            }
            qaRequire(!MatchEconomy.petDone(bot) && MatchEconomy.smiteDamage(bot) == 900, "Early smite upgrade");
            qaRequire(MatchEconomy.camp(bot) == 0 && MatchEconomy.petDone(bot)
                    && MatchEconomy.smiteDamage(bot) == 1200 && qaSlot(bot, pet) < 0, "Camp 35 evolution failed");
            qaRequire(MatchEconomy.camp(bot) == 10, "No post-quest jungle income");
            System.out.println("QA_SEASON_JUNGLE pet=" + pet + " camps=0/20/35 smite=600/900/1200 extra=10");
        } finally {
            bot.setPos(pos.x, pos.y, pos.z);
        }
    }

    private void qaSupport(ServerPlayer p) {
        var bot = bots.values().stream().filter(b -> side(b) == side(p) && lane(b).equals("support"))
                .findFirst().orElseThrow();
        var enemy = bots.values().stream().filter(b -> side(b) != side(p)).findFirst().orElseThrow();
        var pos = bot.position();
        var gear = SeasonGear.get(bot);
        long original = gear.now;
        try {
            var spawn = map.fountain(side(bot));
            bot.setPos(spawn.x, spawn.y, spawn.z);
            if (!gear.has("atlas")) {
                reward(bot, 400, 0);
                act(bot, "buy", "atlas");
            }
            qaRequire(gear.has("atlas"), "No support starter");
            long before = qaMoney(bot);
            int rate = gear.ranged() ? 20 : 22;
            var contact = new GearHit(bot, enemy, "physical", "", true, false, false, false, false);
            // Step only the support item's clock and synthesize successful contacts.
            gear.quest().tick(gear);
            for (int earned = 0; earned < 800; earned += rate) {
                gear.now = original + (earned / rate + 1) * gear.ticks(18);
                gear.quest().hit(gear, contact);
                int total = earned + rate;
                String expected = total < 400 ? "atlas" : total < 800 ? "compass" : "bounty_world";
                qaRequire(qaMoney(bot) == before + total && gear.has(expected), "Support progress " + total);
            }
            gear.now = original;
            long balance = qaMoney(bot);
            act(bot, "buy", "celestial");
            act(bot, "buy", "bloodsong");
            qaRequire(gear.has("celestial") && !gear.has("bloodsong") && !gear.has("bounty_world")
                    && qaMoney(bot) == balance, "One free support choice");
            System.out.println("QA_SEASON_SUPPORT income=" + (balance - before) + " choice=celestial cost=0");
        } finally {
            gear.now = original;
            bot.setPos(pos.x, pos.y, pos.z);
        }
    }

    private void qaHit(ServerPlayer p) {
        // The damage callback is real. The fixture bypasses aiming so bot pathing cannot make it flaky.
        var enemy = bots.values().stream().filter(b -> side(b) != side(p) && ArenaCombat.target(p, b)
                && b.getHealth() > 350 && !ArenaStatuses.immune(b, "magic"))
                .max(java.util.Comparator.comparingDouble(ServerPlayer::getHealth)).orElseThrow();
        var pos = enemy.position();
        float health = enemy.getHealth();
        try {
            enemy.setPos(p.getX() + 2, p.getY(), p.getZ());
            var gear = SeasonGear.get(p);
            qaRequire(gear.ready("luden"), "Luden not ready");
            qaRequire(ArenaServer.damage(p, enemy, 12, "magic", false, "shaft"), "Spell damage rejected");
            double damage = health - enemy.getHealth();
            qaRequire(!gear.ready("luden") && damage > 20, "No extra damage from Luden " + damage);
            act(p, "buy", "banshee");
            qaRequire(qaSlot(p, "banshee") >= 0, "No spell shield");
            gear.championHit();
            qaRequire(ArenaStatuses.blockSpell(enemy, p) && !ArenaStatuses.blockSpell(enemy, p),
                    "Banshee should block exactly one hostile cast after a basic attack");
            act(p, "buy", "morello");
            qaRequire(gear.damage(enemy, 8, "magic") && ArenaStatuses.has(enemy, "grievous"),
                    "Equipment magic damage did not apply grievous wounds");
            System.out.println("QA_SEASON_SHIELD spellBlocked=1 itemWounds=true");
            System.out.println("QA_SEASON_DAMAGE raw=12 total=" + damage + " cooldown=" + gear.left("luden"));
        } finally {
            enemy.setPos(pos.x, pos.y, pos.z);
        }

        qaRequire(BattleLoadout.useEquipment(p, qaSlot), "Zhonya activation rejected");
        var item = BattleLoadout.snapshot(p).equipment().get(qaSlot);
        qaRequire(item.cooldownTicks() > 0 && SeasonGear.stasis(p)
                && !BattleLoadout.useEquipment(p, qaSlot), "No active cooldown or stasis");
        int expected = dev.mobarena.fullmod.engine.EngineClock.secondsToTicks(120 * 100d / 110);
        qaRequire(Math.abs(item.cooldownTicks() - expected) <= 1, "Item haste missing " + item.cooldownTicks());
        float hp = p.getHealth();
        double shields = ArenaStatuses.shieldAmount(p);
        ArenaServer.damage(enemy, p, 50, "true", false, "shaft");
        qaRequire(p.getHealth() == hp && ArenaStatuses.shieldAmount(p) == shields, "Damage leaked through stasis");
        System.out.println("QA_SEASON_ACTIVE item=" + item.id() + " cooldown=" + item.cooldownTicks() + " blocked=50");
    }

    private void qaRecover(ServerPlayer p) {
        var item = BattleLoadout.snapshot(p).equipment().get(qaSlot);
        qaRequire("zhonya".equals(item.id()) && item.cooldownTicks() > 0 && item.cooldownTicks() < item.totalCooldownTicks(),
                "Cooldown not counting down");
        qaRequire(!SeasonGear.stasis(p) && ArenaStatuses.canCast(p)
                && !BattleLoadout.useEquipment(p, qaSlot), "Unexpected readiness after stasis");
        int left = item.cooldownTicks();
        qaRequire(ArenaShields.layers(p).stream().noneMatch(layer -> layer.key.equals("summoner_barrier")),
                "Barrier did not expire");
        act(p, "sell", Integer.toString(qaSlot));
        qaRequire(qaSlot(p, "zhonya") < 0, "Zhonya sale");
        act(p, "buy", "zhonya");
        int index = qaSlot(p, "zhonya");
        qaRequire(index >= 0 && BattleLoadout.snapshot(p).equipment().get(index).cooldownTicks() == left
                && !BattleLoadout.useEquipment(p, index), "Rebuy reset active cooldown");
        qaCooldownEnd = ArenaServer.now(p) + left;
        qaGold = qaMoney(p);
        System.out.println("QA_SEASON_RECOVER readyToCast=true retained=" + left);
    }

    private void qaSlots(ServerPlayer p) {
        // Two client-side drags already moved the hourglass to an empty slot, then exchanged it with Luden.
        var loadout = BattleLoadout.snapshot(p);
        var item = loadout.equipment().getFirst();
        qaRequire(qaSlot(p, "zhonya") == 0 && qaSlot(p, "luden") == 4 && loadout.equipment().get(1).id().isEmpty()
                && MatchEconomy.boots(p).equals("berserker") && qaMoney(p) == qaGold, "Unexpected drag result " + loadout);
        qaRequire(item.cooldownTicks() > 0 && ArenaServer.now(p) + item.cooldownTicks() == qaCooldownEnd
                && !BattleLoadout.useEquipment(p, 0), "Moving a cooling item reset its cooldown");
        act(p, "move_gear", "4:0:zhonya:luden");  // delayed duplicate
        act(p, "move_gear", "0:6:zhonya:berserker");  // dedicated boots slot
        qaRequire(BattleLoadout.snapshot(p).equipment().equals(loadout.equipment())
                && MatchEconomy.boots(p).equals("berserker") && qaMoney(p) == qaGold, "Stale or invalid move accepted");
        System.out.println("QA_SEASON_SLOTS zhonya=0 luden=4 retained=" + item.cooldownTicks() + " boots=berserker");
        int roomTicks = age() - qaAge;
        long worldTicks = level.getGameTime() - qaStarted;
        float targetTps = level.tickRateManager().tickrate();
        qaRequire(targetTps == 60 && roomTicks > 0 && Math.abs(worldTicks - 3L * roomTicks) < 3,
                "Clock mismatch " + targetTps + " TPS " + worldTicks + "/" + roomTicks);
        System.out.println("QA_SEASON_CLOCK target=" + targetTps + " worldTicks=" + worldTicks + " roomTicks=" + roomTicks);
    }

    private void qaMoreSpells(ServerPlayer p) {
        var ally = bots.values().stream().filter(b -> side(b) == side(p) && SummonerTargets.live(b))
                .findFirst().orElseThrow();
        var enemy = bots.values().stream().filter(b -> side(b) != side(p) && ArenaCombat.target(p, b)
                && !b.isInvisible() && !ArenaStatuses.immune(b, "magic") && !ArenaStatuses.has(b, "cc_immune")
                && !ArenaStatuses.has(b, "slow_immune") && !ArenaStatuses.has(b, "grievous"))
                .findFirst().orElseThrow();
        var pair = runes.spells(p.getUUID());
        var enemyPair = runes.spells(enemy.getUUID());
        var allyPos = ally.position();
        var enemyPos = enemy.position();
        try {
            ally.setPos(p.getX() - 2, p.getY(), p.getZ());
            enemy.setPos(p.getX() + 2, p.getY(), p.getZ());
            runes.qaPair(p, List.of("ghost", "heal"));
            var gear = SeasonGear.get(p);
            double speed = gear.modifiers().getOrDefault("move_speed", 0d);
            qaRequire(BattleLoadout.useSummoner(p, 0) && MatchEconomy.ghosting(p)
                    && MatchEconomy.spells(p).ghostUntil - gear.now == gear.ticks(10)
                    && !BattleLoadout.useSummoner(p, 0), "Ghost duration, movement or cooldown");
            double delta = gear.modifiers().getOrDefault("move_speed", 0d) - speed;
            qaRequire(Math.abs(delta - (.24 + .24 / 17)) < .001, "Level 2 Ghost " + delta);
            System.out.println("QA_SEASON_GHOST speed=" + delta + " seconds=10");

            p.setHealth(p.getMaxHealth() - 160);
            ally.setHealth(ally.getMaxHealth() - 160);
            float self = p.getHealth(), friend = ally.getHealth();
            qaRequire(BattleLoadout.useSummoner(p, 1, 0, 0, ally.position())
                    && Math.abs(p.getHealth() - self - 94) < .01 && ally.getHealth() - friend >= 93.99
                    && ArenaStatuses.powerOf(p, "haste") >= .2999, "Level 2 Heal or patient selection");
            System.out.println("QA_SEASON_HEAL self=" + (p.getHealth() - self) + " ally=" + (ally.getHealth() - friend));

            runes.qaPair(p, List.of("ignite", "exhaust"));
            runes.qaPair(enemy, List.of("cleanse", "blink"));
            qaRequire(!BattleLoadout.useSummoner(p, 0, 0, 0, ally.position())
                    && BattleLoadout.useSummoner(p, 0, 0, 0, enemy.position())
                    && MatchEconomy.ignited(enemy) && MatchEconomy.trueSight(enemy, side(p))
                    && !MatchEconomy.trueSight(enemy, side(enemy))
                    && Math.abs(ArenaStatuses.recovery(enemy) - .60) < .001, "Ignite target, reveal or wounds");
            System.out.println("QA_SEASON_IGNITE recovery=0.6 trueSight=true");
            qaRequire(BattleLoadout.useSummoner(p, 1, 0, 0, enemy.position()) && MatchEconomy.exhausted(enemy)
                    && ArenaStatuses.has(enemy, "slow") && Math.abs(ArenaStatuses.powerOf(enemy, "weaken") - .35) < .001,
                    "Exhaust did not slow and weaken");
            System.out.println("QA_SEASON_EXHAUST weaken=0.35 slow=true");
            qaRequire(ArenaStatuses.apply(p, enemy, "stun", 1, 20, 1, "", 1, false, ArenaServer.now(p))
                    && !ArenaStatuses.canCast(enemy) && BattleLoadout.useSummoner(enemy, 0)
                    && ArenaStatuses.canCast(enemy) && !MatchEconomy.ignited(enemy) && !MatchEconomy.exhausted(enemy)
                    && !ArenaStatuses.has(enemy, "slow") && !ArenaStatuses.has(enemy, "weaken")
                    && !ArenaStatuses.has(enemy, "grievous"), "Cleanse left hostile effects");
            System.out.println("QA_SEASON_CLEANSE cleared=stun,ignite,grievous,slow,weaken");
        } finally {
            runes.qaPair(p, pair);
            runes.qaPair(enemy, enemyPair);
            ally.setPos(allyPos.x, allyPos.y, allyPos.z);
            enemy.setPos(enemyPos.x, enemyPos.y, enemyPos.z);
        }
    }

    private void qaTravel(ServerPlayer p) {
        var gear = SeasonGear.get(p);
        var spells = MatchEconomy.spells(p);
        var original = p.position();
        var pair = runes.spells(p.getUUID());
        var page = gear.runes;
        long now = gear.now, combat = gear.lastCombat;
        try {
            runes.qaPair(p, List.of("blink", "teleport"));
            gear.runes = new RuneEffects(dev.mobarena.fullmod.match.RuneBook.recommend("warden", "support"));
            gear.lastCombat = Long.MIN_VALUE / 2;
            var spot = original.add(2, 0, 0);
            qaRequire(BattleLoadout.useSummoner(p, 0, 0, 0, spot)
                    && p.position().subtract(spot).horizontalDistanceSqr() < .01, "Flash did not reach cursor");
            var slot = BattleLoadout.snapshot(p).summoners().getFirst();
            qaRequire("hexflash".equals(slot.id()) && slot.cooldownTicks() == 0, "No Hexflash substitution " + slot);
            System.out.println("QA_SEASON_FLASH moved=2 substituted=hexflash");
            qaRequire(BattleLoadout.useSummoner(p, 0, 0, 0, original) && spells.channeling(), "No Hexflash channel");
            // Advance just the channel's own clock. The live world and other participants are untouched.
            gear.qaAdvance = gear.ticks(2) - 1;
            gear.bind(p);
            spells.tick(gear, false);
            qaRequire(spells.channeling() && p.position().subtract(spot).horizontalDistanceSqr() < .01, "Early Hexflash");
            gear.qaAdvance = gear.ticks(2);
            gear.bind(p);
            spells.tick(gear, false);
            qaRequire(!spells.channeling() && p.position().subtract(original).horizontalDistanceSqr() < .01,
                    "Hexflash did not return to " + original + " pos=" + p.position()
                    + " elapsed=" + (gear.now - now) + " channeling=" + spells.channeling());
            System.out.println("QA_SEASON_HEXFLASH seconds=2 returned=true");

            gear.qaAdvance = 0;
            gear.bind(p);
            var tower = map.tower(side(p), 1, 2);
            qaRequire(!BattleLoadout.useSummoner(p, 1, 0, 0, map.tower(1 - side(p), 1, 2))
                    && BattleLoadout.useSummoner(p, 1, 0, 0, tower) && spells.channeling(), "Teleport anchor");
            gear.qaAdvance = gear.ticks(4) - 1;
            gear.bind(p);
            spells.tick(gear, false);
            qaRequire(spells.channeling() && p.position().subtract(original).horizontalDistanceSqr() < .01, "Early TP");
            gear.qaAdvance = gear.ticks(4);
            gear.bind(p);
            spells.tick(gear, false);
            double distance = p.position().subtract(tower).horizontalDistance();
            qaRequire(!spells.channeling() && distance > 1 && distance < 4.1, "Teleport landing " + distance);
            System.out.println("QA_SEASON_TELEPORT seconds=4 towerDistance=" + distance);
        } finally {
            gear.qaAdvance = 0;
            gear.bind(p);
            gear.lastCombat = combat;
            gear.runes = page;
            runes.qaPair(p, pair);
            p.setPos(original.x, original.y, original.z);
        }
    }

    private void qaSeason(ServerPlayer p, String step) {
        try {
            switch (step) {
                case "start" -> { qaRequire(qaPhase == 0, step); qaStart(p); }
                case "gear" -> {
                    qaRequire(qaPhase == 1, step);
                    qaShop(p);
                    qaLane(p);
                    qaJungle(p);
                    qaSupport(p);
                    qaHit(p);
                }
                case "recover" -> { qaRequire(qaPhase == 2, step); qaRecover(p); }
                case "slots" -> { qaRequire(qaPhase == 3, step); qaSlots(p); }
                case "spells" -> { qaRequire(qaPhase == 4, step); qaMoreSpells(p); }
                case "travel" -> { qaRequire(qaPhase == 5, step); qaTravel(p); }
                default -> throw new IllegalArgumentException(step);
            }
            qaPhase++;
        } catch (Exception ex) {
            System.out.println("QA_SEASON_FAIL " + step + " " + ex);
            ex.printStackTrace();
        }
    }
