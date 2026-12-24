package dev.mobarena.fullmod.server;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mobarena.fullmod.Progression;
import dev.mobarena.fullmod.data.ArenaCatalog;
import dev.mobarena.fullmod.data.SkillValues;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Stable hero IDs preserve separate builds; inventory escrow is shared across hero switches. */
public record HeroProfile(String hero, Map<String, Entry> entries, List<ItemStack> escrow,
                          int originalSlot, Optional<Entry> beforeTraining, boolean skillTonic) {
    public HeroProfile(String hero, Map<String, Entry> entries, List<ItemStack> escrow,
                       int originalSlot, Optional<Entry> beforeTraining) {
        this(hero, entries, escrow, originalSlot, beforeTraining, false);
    }
    static final List<Long> READY = List.of(0L, 0L, 0L, 0L);
    public record Entry(Progression build, float energy, List<Long> cooldowns, Map<String, Long> skillCooldowns,
                        boolean riderV6Slots) {
        private static final Codec<Progression> BUILD = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 1000).fieldOf("level").forGetter(Progression::level),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("xp").forGetter(Progression::xp),
                Codec.intRange(0, SkillValues.MAX_LEARNED_RANK).listOf(4, 4).fieldOf("ranks").forGetter(Progression::ranks)
        ).apply(i, Progression::new));
        private static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BUILD.fieldOf("build").forGetter(Entry::build),
                Codec.FLOAT.fieldOf("energy").forGetter(Entry::energy),
                Codec.LONG.listOf(4, 4).fieldOf("cooldowns").forGetter(Entry::cooldowns),
                Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("skill_cooldowns", Map.of()).forGetter(Entry::skillCooldowns),
                Codec.BOOL.optionalFieldOf("rider_v6_slots", false).forGetter(Entry::riderV6Slots)
        ).apply(i, Entry::new));
        public Entry { cooldowns = List.copyOf(cooldowns); skillCooldowns = Map.copyOf(skillCooldowns); }
        public Entry(Progression build, float energy, List<Long> cooldowns, Map<String, Long> skillCooldowns) {
            this(build, energy, cooldowns, skillCooldowns, false);
        }
        public Entry(Progression build, float energy, List<Long> cooldowns) { this(build, energy, cooldowns, Map.of()); }
    }
    static final Codec<HeroProfile> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("hero").forGetter(HeroProfile::hero),
            Codec.unboundedMap(Codec.STRING, Entry.CODEC).fieldOf("heroes").forGetter(HeroProfile::entries),
            ItemStack.OPTIONAL_CODEC.listOf(0, 9).fieldOf("escrow").forGetter(HeroProfile::escrow),
            Codec.intRange(0, 8).fieldOf("selected").forGetter(HeroProfile::originalSlot),
            Entry.CODEC.optionalFieldOf("before_training").forGetter(HeroProfile::beforeTraining),
            Codec.BOOL.optionalFieldOf("skill_tonic", false).forGetter(HeroProfile::skillTonic),
            Codec.BOOL.optionalFieldOf("v20_skills", false).forGetter(profile -> true)
    ).apply(i, HeroProfileV20::decode));
    private static AttachmentType<HeroProfile> data;

    public HeroProfile { entries = Map.copyOf(entries); escrow = List.copyOf(escrow); }

    static void register() {
        SkeletonProfile.register();
        data = AttachmentRegistry.create(HeroKit.id("hero_profile"), b -> b.persistent(CODEC).copyOnDeath());
        HubTraining.register();
    }
    public static HeroProfile get(ServerPlayer player) {
        var stored = player.getAttached(data);
        if (stored != null) {
            var migrated = stored.migrateRiderSlots();
            if (migrated != stored) migrated.save(player);
            return migrated;
        }
        var legacy = SkeletonProfile.get(player);
        var entry = new Entry(legacy.build(), legacy.energy(), legacy.cooldownEnds());
        var migrated = new HeroProfile(legacy.active() ? "skeleton" : "", Map.of("skeleton", entry),
                legacy.escrow(), legacy.originalSlot(), legacy.beforeTraining().map(build -> new Entry(build, legacy.energy(), legacy.cooldownEnds())));
        migrated.save(player);
        return migrated;
    }
    public void save(ServerPlayer player) { player.setAttached(data, this); }
    private static final String HORSE_RIDER = "skeleton_horse_rider";
    private static boolean usesNewRiderSlots() {
        var rider = ArenaCatalog.snapshot().hero(HORSE_RIDER);
        return ArenaJson.bool(rider, "riderInertia", false);
    }
    private HeroProfile migrateRiderSlots() {
        var old = entries.get(HORSE_RIDER);
        if (old == null || !usesNewRiderSlots()) return this;
        var restored = hero.equals(HORSE_RIDER) ? beforeTraining.map(HeroProfile::swapRiderSlots) : beforeTraining;
        if (old.riderV6Slots() && restored.equals(beforeTraining)) return this;
        var map = new HashMap<>(entries);
        map.put(HORSE_RIDER, swapRiderSlots(old));
        return new HeroProfile(hero, map, escrow, originalSlot, restored, skillTonic);
    }
    private static Entry swapRiderSlots(Entry old) {
        if (old.riderV6Slots()) return old;
        // Before v6, "sidestep" was W and "scabbard" was E. Cooldowns keyed by ID already follow the skill.
        var b = old.build();
        var ranks = b.ranks();
        var cooldowns = old.cooldowns();
        return new Entry(new Progression(b.level(), b.xp(), List.of(ranks.get(0), ranks.get(2), ranks.get(1), ranks.get(3))),
                old.energy(), List.of(cooldowns.get(0), cooldowns.get(2), cooldowns.get(1), cooldowns.get(3)),
                old.skillCooldowns(), true);
    }
    public boolean active() { return !hero.isEmpty() && escrow.size() == 9; }
    public Entry entry() {
        return hero.isEmpty() ? entries.getOrDefault("skeleton", new Entry(Progression.fresh(), 0, READY)) : entry(hero);
    }
    private Entry entry(String id) {
        var found = entries.get(id);
        if (found != null) return found;
        var definition = ArenaCatalog.snapshot().hero(id);
        var resource = ArenaJson.obj(definition, "resource");
        float maximum = (float) Math.max(0, ArenaJson.num(resource, "max", 0));
        float initial = (float) Math.clamp(ArenaJson.num(resource, "initial", maximum), 0, maximum);
        return new Entry(Progression.fresh(), initial, READY, Map.of(), id.equals(HORSE_RIDER) && usesNewRiderSlots());
    }
    public Progression build() { return entry().build(); }
    public int level() { return build().level(); }
    public int rank(int slot) { return build().ranks().get(slot); }
    public int maxLevel() { return Math.max(1, ArenaJson.integer(ArenaJson.obj(ArenaCatalog.snapshot().hero(hero), "progression"), "maxLevel", 18)); }
    public int points() {
        return Math.max(0, pointBudget(level()) - build().ranks().stream().mapToInt(Integer::intValue).sum());
    }
    /** Only the temporary match profile gets this grant. Its saved lobby profile remains separate. */
    HeroProfile grantSkillTonic() {
        if (skillTonic || level() < 9) return this;
        return new HeroProfile(hero, entries, escrow, originalSlot, beforeTraining, true);
    }
    private int pointBudget(int level) {
        var rules = ArenaJson.obj(ArenaCatalog.snapshot().hero(hero), "progression");
        int granted = level * Math.max(0, ArenaJson.integer(rules, "pointsPerLevel", 1));
        for (var threshold : ArenaJson.arr(rules, "bonusPointLevels"))
            if (level >= threshold.getAsInt()) granted++;
        if (skillTonic && level >= 9) granted++;
        return Math.min(granted, maxRank(0) + maxRank(1) + maxRank(2) + maxRank(3));
    }
    public int xp() { return build().xp(); }
    public int need() { return need(level()); }
    private int need(int level) {
        if (level >= maxLevel()) return 0;
        var rules = ArenaJson.obj(ArenaCatalog.snapshot().hero(hero), "progression");
        if (level == 0) return Math.max(1, ArenaJson.integer(rules, "trainingXp", 12));
        var xp = ArenaJson.arr(rules, "xpToNext");
        return level <= xp.size() ? xp.get(level - 1).getAsInt() : level < 18 ? new Progression(level, 0, List.of(0, 0, 0, 0)).xpNeeded() : 2000;
    }
    private com.google.gson.JsonObject baseSkill(int slot) {
        for (var row : ArenaCatalog.snapshot().skills(hero).entrySet()) {
            var skill = row.getValue().getAsJsonObject();
            if (ArenaJson.integer(skill, "slot", 0) == slot + 1 && ArenaJson.str(skill, "trigger", "cast").equals("cast")) return skill;
        }
        return new com.google.gson.JsonObject();
    }
    public int maxRank(int slot) { return SkillValues.learnedMaxRank(slot, baseSkill(slot)); }
    public int requiredLevel(int slot, int next) {
        return SkillValues.requiredLevel(slot, next, baseSkill(slot));
    }
    HeroProfile gain(int amount) {
        if (amount <= 0 || level() >= maxLevel()) return this;
        int next = level(); long xp = (long) xp() + amount;
        while (next < maxLevel() && xp >= need(next)) xp -= need(next++);
        return progress(new Progression(next, next >= maxLevel() ? 0 : (int) xp, build().ranks()));
    }
    HeroProfile learn(int slot) {
        if (points() <= 0 || rank(slot) >= maxRank(slot) || level() < requiredLevel(slot, rank(slot) + 1)) return this;
        var ranks = new java.util.ArrayList<>(build().ranks()); ranks.set(slot, rank(slot) + 1);
        return progress(new Progression(level(), xp(), ranks));
    }
    HeroProfile reconcile() {
        if (ArenaCatalog.snapshot().hero(hero) == null) return this;
        int legalLevel = Math.min(level(), maxLevel());
        var ranks = new java.util.ArrayList<>(build().ranks());
        for (int i = 0; i < 4; i++) {
            int rank = Math.min(ranks.get(i), maxRank(i));
            while (rank > 0 && requiredLevel(i, rank) > legalLevel) rank--;
            ranks.set(i, rank);
        }
        int legalXp = legalLevel >= maxLevel() ? 0 : Math.clamp(xp(), 0, Math.max(0, need(legalLevel) - 1));
        return progress(new Progression(legalLevel, legalXp, ranks).fitBudget(pointBudget(legalLevel)));
    }
    HeroProfile choose(String id) {
        return restoreTraining().selectEntry(id);
    }
    private HeroProfile selectEntry(String id) {
        var map = new HashMap<>(entries);
        map.putIfAbsent(id, entry(id));
        return new HeroProfile(id, map, escrow, originalSlot, Optional.empty());
    }
    /** Only used inside the temporary practice profile. The outer save lives in the court's return attachment. */
    HeroProfile switchInCourt(String id) {
        if (id.equals(hero)) return this;
        var next = selectEntry(id);
        // Keep the last sandbox build and cooldowns of each hero. A first visit inherits the training level,
        // but an unfinished build needs its own skill choices.
        if (entries.containsKey(id)) return next;
        if (level() >= maxLevel()) return next.toggleTraining();
        return next.progress(new Progression(Math.min(level(), next.maxLevel()), 0, Progression.trainingZero().ranks()));
    }
    HeroProfile equip(List<ItemStack> items, int slot) {
        return new HeroProfile(hero, entries, items, slot, beforeTraining, skillTonic);
    }
    HeroProfile combat(float resource, List<Long> cooldowns) {
        return update(new Entry(build(), resource, cooldowns, entry().skillCooldowns()));
    }
    HeroProfile combat(float resource, List<Long> cooldowns, Map<String, Long> skillCooldowns) {
        return update(new Entry(build(), resource, cooldowns, skillCooldowns));
    }
    HeroProfile progress(Progression next) { return update(new Entry(next, entry().energy(), entry().cooldowns(), entry().skillCooldowns())); }
    private HeroProfile update(Entry entry) {
        var map = new HashMap<>(entries);
        if (entry().riderV6Slots() && !entry.riderV6Slots())
            entry = new Entry(entry.build(), entry.energy(), entry.cooldowns(), entry.skillCooldowns(), true);
        map.put(hero, entry);
        return new HeroProfile(hero, map, escrow, originalSlot, beforeTraining, skillTonic);
    }
    HeroProfile unequip() { return new HeroProfile("", entries, List.of(), originalSlot, Optional.empty()); }
    HeroProfile toggleTraining() {
        var original = beforeTraining.isPresent() ? beforeTraining : Optional.of(entry());
        var next = level() >= maxLevel() ? Progression.trainingZero()
                : new Progression(maxLevel(), 0, List.of(maxRank(0), maxRank(1), maxRank(2), maxRank(3)));
        var updated = progress(next).combat(entry(hero).energy(), READY, Map.of());
        return new HeroProfile(hero, updated.entries, escrow, originalSlot, original);
    }
    HeroProfile restoreTraining() {
        if (beforeTraining.isEmpty()) return this;
        var restored = update(beforeTraining.get());
        return new HeroProfile(hero, restored.entries, escrow, originalSlot, Optional.empty()).reconcile();
    }
}
