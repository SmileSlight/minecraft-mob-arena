package dev.mobarena.fullmod.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import static dev.mobarena.fullmod.data.DataJson.*;

/** Validate the complete transaction before any online hero sees new rules. */
public final class CatalogValidator {
    public static final Set<String> NEARBY_ALLY_EFFECTS = Set.of("buff", "heal", "shield", "cleanse");
    public static final Set<String> EFFECTS = Set.of("wall_climb", "blink", "blink_strike", "break_shield", "break_wall", "buff",
            "chain_damage", "cleanse", "damage", "dash", "function", "heal", "knockback", "pull", "recoil",
            "remove_buff", "resource", "shield", "terrain", "toggle_buff", "visual", "object", "slow", "cooldown", "execute", "summon", "summon_buff",
            "parasite_attach", "caravan_mount", "burrow_tunnel", "corpse_infect", "consume_summon_blast",
            "bodyguard_bond", "undying_pact", "split_rebirth", "swap_decoy", "skewer_toss", "sky_abduct",
            "damage_store_release", "soul_tether_duel", "brew_cycle", "alchemical_splash", "projectile_reflect_field", "coin_toss",
            "frost_overcharge_buff", "frost_tendril_spread", "ambush_stealth_steroid",
            "toxic_expunge_v20", "piercing_barrage_buff", "ricochet_slug_shot",
            "mirage_strut_boost", "solar_cone_barrage", "pierce_stack_transfer",
            "mirror_sentinel_patrol", "phantom_rend_rip", "magic_box_fate_call",
            "creeper_effigy_fear", "creeper_reap_core", "terrify_hiss_strike",
            "gunpowder_siphon_drain", "creeper_crowstorm_ambush", "thundering_smash_rush",
            "frenzied_thunder_maul", "sky_splitter_bolt", "stormbringer_leap",
            "dragon_fireball_pool", "dragon_form_shift",
            "dragon_perch_cataclysm",
            // Engine V2 (0.23.0 A+ 52-Hero Refactor)
            "shulker_shell_command", "shulker_levitate_field", "shulker_teleport_box", "shulker_singularity",
            "guardian_laser_tether", "guardian_prism_node", "guardian_prism_slice", "guardian_fusion_beam",
            "blaze_orbit_salvo", "blaze_fire_tripwire", "blaze_ember_siphon", "blaze_inferno_line",
            "creaking_heart_plant", "creaking_gaze_strike",
            "wither_blue_skull", "wither_soul_eclipse",
            "ghast_pingpong_fireball", "ghast_resonance_bell", "ghast_mist_recoil", "ghast_artillery_ritual",
            "silverfish_burrow_toggle", "silverfish_mana_void",
            "vex_spin_slash", "vex_wall_phase", "vex_blade_perch", "vex_shadow_infest",
            "phantom_dusk_glide", "phantom_sleep_mist", "phantom_nightfall_raid", "warden_darkness_sonic",
            "evoker_command_charge", "evoker_summon_soldier", "evoker_jaw_intersect",
            "zombie_grave_raise", "zombie_grave_cage", "zombie_flesh_abomination",
            "cave_twin_fang", "cave_toxic_mire", "cave_wall_tripwire", "cave_petrify_cone",
            "drowned_harpoon_pull", "drowned_tidal_swim", "drowned_phantom_dash", "drowned_x_execute",
            "husk_quicksand_vortex", "husk_sand_pool", "husk_sandstorm_domain",
            "bee_binding_sting", "bee_ripening_hive", "bee_pollen_shield", "bee_berserk_cloud",
            "witch_alch_puddle", "witch_cauldron_brew",
            "jockey_web_swing", "jockey_wall_perch", "jockey_pounce_net", "jockey_hunt_field",
            "giant_rock_ridge", "giant_rock_door", "giant_titan_clap", "giant_mountain_quake",
            "breeze_rocket_charge", "breeze_wind_wall", "breeze_air_dive", "breeze_gale_corridor",
            "elder_bullet_time", "golem_anti_dash_dome", "golem_shoulder_charge", "golem_hero_drop",
            "villager_golden_apple", "villager_tether_chain", "villager_warning_bell",
            "horse_soul_hook", "horse_phantom_saddle", "horse_bridle_charge", "horse_cavalry_highway",
            "mutant_live_throw", "mutant_unstoppable_rush",
            "zoglin_bone_pounce", "zoglin_blood_frenzy", "zoglin_clear_roar", "zoglin_undying_rage",
            "rabbit_vital_leap", "rabbit_vital_spin",
            "vindicator_apprehend", "vindicator_guillotine",
            "rider_whirl_halberd", "rider_lightning_ring", "rider_devastating_charge",
            "nautilus_anchor_hook", "nautilus_shell_roll", "nautilus_riptide_rings", "nautilus_depth_charge",
            "brute_shield_shatter", "brute_ragnarok",
            "wither_fiora_parry", "magma_slingshot", "magma_caldera_bounce",
            "slime_billiard_slam", "hoglin_ram_push", "hoglin_double_charge", "camel_dune_leap");
    private static final Set<String> OBJECTS = Set.of("tear", "feint", "salvo", "bank", "blob", "hop_blob", "pad");
    public static final Set<String> CONDITIONS = Set.of("always", "all", "any", "not", "buff", "effect",
            "health_below", "resource_at_least", "level_at_least", "chance", "distance_at_least", "distance_at_most",
            "sprinting", "moving", "looking_at", "surface_tag", "wall_nearby", "solid_wall_nearby", "climbable_wall",
            "cast_resource_at_least", "cast_strength_at_least", "cast_time_at_least", "consumed_buff", "own_area",
            "returning", "owned_buff", "chasing_mark");
    public static final Set<String> TRIGGERS = Set.of("cast", "variant", "attack", "basic_hit_or_blink", "offensive_hit",
            "support_hit", "hurt", "health_spent", "pulse", "area", "sneak", "kill", "linked_area", "trait", "shield_absorbed");
    private static final Set<String> SHAPES = Set.of("sphere", "ring", "cross", "cone", "line", "box", "ellipse", "line_fan");
    private static final Set<String> ANCHORS = Set.of("fixed", "follow", "ground", "path", "projectile", "lock");
    private static final Set<String> MECHANICS = Set.of("airborne", "armor_break", "attack_haste", "attack_slow", "blind", "bleed",
            "break_passive", "camouflage", "cc_immune", "charm", "damage_boost", "disarm", "ethereal", "exposed",
            "damage_reduction", "fear", "grab", "grievous", "grounded", "haste", "ignite", "invisible", "invulnerable", "lifesteal",
            "magic_immune", "mark", "missing_health_regen", "mr_break", "none", "poison", "resource_drain", "root", "silence", "sleep",
            "slow", "slow_immune", "unit_phase", "spellvamp", "stun", "suppression", "taunt", "tether", "weaken", "wither",
            "undying_totem", "split_rebirth", "projectile_reflect", "soul_duelist",
            "berserk", "wall_phase", "nearsight", "undying_rage", "bailout", "mining_fatigue");
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+(?::[a-z0-9_./-]+)?");
    private static final Pattern STAT_KEY = Pattern.compile("[a-z][a-z0-9_:.\\-/]*");
    private CatalogValidator() {}

    public static void validate(JsonObject root) {
        finite(root, "$", 0);
        JsonObject heroes = obj(root, "professions"), buffs = obj(root, "buffs");
        require(!heroes.isEmpty() && heroes.size() <= 256, "professions", "requires 1..256 heroes");
        require(buffs.size() <= 2048, "buffs", "too many statuses");
        for (var entry : buffs.entrySet()) {
            String path = "buffs." + entry.getKey();
            id(entry.getKey(), path);
            JsonObject buff = object(entry.getValue(), path);
            text(buff, "name", 256, path);
            text(buff, "description", 4096, path);
            numericStats(buff, "stats", path);
            choice(str(buff, "mechanic", "none"), MECHANICS, path + ".mechanic");
            require(integer(buff, "duration", 20) >= 0, path + ".duration", "cannot be negative");
            require(integer(buff, "interval", 20) > 0, path + ".interval", "must be positive");
            require(integer(buff, "maxStacks", 1) > 0, path + ".maxStacks", "must be positive");
            scalar(buff, "perLevel", 0, 0, 1000, path);
            scalar(buff, "pulseScale", 1, 0, 1, path);
            scalar(buff, "heroMaxHealthCapRatio", 0, 0, 1, path);
            scalar(buff, "targetMaxHealthRatio", 0, 0, 1, path);
            scalar(buff, "monsterPercentCap", 0, 0, 100_000, path);
            boolField(buff, "independentStacks", path);
            boolField(buff, "privateMark", path);
            require(!bool(buff, "privateMark", false) || str(buff, "kind", "").equals("mark"),
                    path + ".privateMark", "requires a mark status");
            boolField(buff, "percentStats", path);
            if (bool(buff, "percentStats", false)) for (String stat : obj(buff, "stats").keySet()) {
                choice(stat, Set.of("move_speed", "attack_speed"), path + ".stats");
                scalar(obj(buff, "stats"), stat, 0, 0, 4, path + ".stats");
            }
            if (buff.has("decayStacksEvery")) {
                exactInteger(buff, "decayStacksEvery", 20, 1, 72000, path);
                require(integer(buff, "maxStacks", 1) > 1 && !bool(buff, "independentStacks", false), path,
                        "gradual decay requires shared expiry and multiple stacks");
            }
        }
        Set<String> assetKeys = new HashSet<>();
        for (var entry : heroes.entrySet()) {
            String path = "professions." + entry.getKey();
            id(entry.getKey(), path);
            require(assetKeys.add(entry.getKey().replace(':', '/')), path, "hero asset key collides with another stable ID");
            JsonObject hero = object(entry.getValue(), path);
            FeedbackProfile.validate(hero, path);
            FeedbackProfile.validate(obj(hero, "weapon"), path + ".weapon");
            frameProfile(obj(hero, "weapon"), path + ".weapon");
            boolField(obj(hero, "weapon"), "unarmed", path + ".weapon");
            boolField(hero, "riderInertia", path);
            if (hero.has("combatRadii")) {
                String radiiPath = path + ".combatRadii";
                JsonObject radii = object(hero.get("combatRadii"), radiiPath);
                require(radii.keySet().equals(Set.of("hit", "selection", "push")), radiiPath,
                        "requires hit, selection and push radii");
                for (String key : radii.keySet()) scalar(radii, key, 0, CombatRadii.MIN_RADIUS, CombatRadii.MAX_RADIUS, radiiPath);
            }
            if (hero.has("combatRadiusForms")) {
                String formsPath = path + ".combatRadiusForms";
                var forms = object(hero.get("combatRadiusForms"), formsPath);
                require(hero.has("combatRadii") && forms.size() <= 16, formsPath, "requires base radii and up to 16 form statuses");
                for (var form : forms.entrySet()) {
                    String formPath = formsPath + "." + form.getKey();
                    require(str(obj(buffs, form.getKey()), "kind", "").equals("form"), formPath, "requires a declared form status");
                    var radii = object(form.getValue(), formPath);
                    require(!radii.isEmpty() && Set.of("hit", "selection", "push").containsAll(radii.keySet()), formPath,
                            "requires one or more explicitly overridden radii");
                    for (String key : radii.keySet()) scalar(radii, key, 0, CombatRadii.MIN_RADIUS, CombatRadii.MAX_RADIUS, formPath);
                }
            }
            numericStats(hero, "stats", path);
            numericStats(hero, "growth", path);
            JsonObject stats = obj(hero, "stats");
            require(num(stats, "health", 0) > 0, path + ".stats.health", "must be positive");
            require(num(stats, "attack_speed", 0) > 0, path + ".stats.attack_speed", "must be positive");
            require(num(stats, "attack_range", 0) > 0 && num(stats, "attack_range", 0) <= 64,
                    path + ".stats.attack_range", "requires 0..64 blocks");
            require(num(stats, "move_speed", 0) > 0, path + ".stats.move_speed", "must be positive");
            JsonObject progression = obj(hero, "progression");
            int maximum = exactInteger(progression, "maxLevel", 18, 1, 1000, path + ".progression");
            JsonObject growth = obj(hero, "growth");
            Set<String> statKeys = new HashSet<>(stats.keySet());
            statKeys.addAll(growth.keySet());
            for (String key : statKeys) {
                double last = num(stats, key, 0) + num(growth, key, 0) * (maximum - 1);
                require(Double.isFinite(last), path + ".stats/growth." + key,
                        "non-finite growth result at configured maximum level " + maximum);
            }
            for (String key : new String[]{"health", "attack_speed"}) {
                double first = num(stats, key, 0);
                double last = first + num(growth, key, 0) * (maximum - 1);
                double minimum = key.equals("health") ? 1 : .1, upper = key.equals("health") ? 1_000_000 : 20;
                require(first >= minimum && first <= upper && last >= minimum && last <= upper,
                        path + ".stats/growth." + key, "all configured levels must remain in " + minimum + ".." + upper);
            }
            JsonObject resourceDefinition = obj(hero, "resource");
            String resource = str(resourceDefinition, "type", "none");
            require(!resource.isEmpty() && resource.length() <= 32, path + ".resource.type", "requires 1..32 characters");
            exactInteger(resourceDefinition, "decayAfterCombatTicks", 0, 0, 72000, path + ".resource");
            exactInteger(progression, "pointsPerLevel", 1, 0, 16, path + ".progression");
            if (progression.has("bonusPointLevels")) {
                JsonElement bonus = progression.get("bonusPointLevels");
                require(bonus.isJsonArray() && bonus.getAsJsonArray().size() <= 20,
                        path + ".progression.bonusPointLevels", "requires up to 20 increasing level thresholds");
                int lastLevel = 0;
                for (var threshold : bonus.getAsJsonArray()) {
                    require(threshold.isJsonPrimitive() && threshold.getAsJsonPrimitive().isNumber(),
                            path + ".progression.bonusPointLevels", "requires integer levels");
                    double level = threshold.getAsDouble();
                    require(level == Math.rint(level) && level > lastLevel && level <= integer(progression, "maxLevel", 18),
                            path + ".progression.bonusPointLevels", "requires increasing levels at or below the maximum");
                    lastLevel = (int) level;
                }
            }
            exactInteger(progression, "trainingXp", 12, 1, Integer.MAX_VALUE, path + ".progression");
            var xp = array(progression, "xpToNext");
            require(xp.size() == maximum - 1, path + ".progression.xpToNext", "requires maxLevel-1 experience thresholds");
            for (JsonElement threshold : xp) {
                require(threshold.isJsonPrimitive() && threshold.getAsJsonPrimitive().isNumber(), path + ".progression.xpToNext", "requires integer experience thresholds");
                double amount = threshold.getAsDouble();
                require(amount >= 1 && amount <= Integer.MAX_VALUE && amount == Math.rint(amount), path + ".progression.xpToNext", "requires positive integer thresholds");
            }
            sounds(obj(hero, "sounds"), path + ".sounds");
            projectile(obj(hero, "weapon"), path + ".weapon");
            String attackVisual = str(hero, "attackVisual", "");
            require(attackVisual.isBlank() || obj(root, "visuals").has(attackVisual), path + ".attackVisual",
                    "unknown visual " + attackVisual);
            HeroHover hover = HeroHover.read(hero, path);
            if (!hover.requiredBuff().isEmpty()) require(buffs.has(hover.requiredBuff()), path + ".presentation.hover.requiredBuff", "unknown status " + hover.requiredBuff());
            if (!hover.disabledBuff().isEmpty()) require(buffs.has(hover.disabledBuff()), path + ".presentation.hover.disabledBuff", "unknown status " + hover.disabledBuff());
            JsonObject skills = obj(hero, "skills");
            require(!skills.isEmpty() && skills.size() <= 64, path + ".skills", "requires 1..64 skills");
            if (hero.has("pillager")) pillager(hero, buffs, path);
            boolField(hero, "earlyOffensiveHit", path);
            if (hero.has("missingHealthResistance")) {
                String resistancePath = path + ".missingHealthResistance";
                JsonObject resistance = object(hero.get("missingHealthResistance"), resistancePath);
                text(resistance, "skill", 96, resistancePath);
                require(str(obj(skills, str(resistance, "skill", "")), "trigger", "").equals("trait"),
                        resistancePath + ".skill", "requires a declared passive trait");
                for (String key : Set.of("armor", "armorPerRank", "magicResist", "magicResistPerRank"))
                    scalar(resistance, key, 0, 0, 1000, resistancePath);
            }
            if (hero.has("resourceSpellBoost")) {
                String boostPath = path + ".resourceSpellBoost";
                var boost = object(hero.get("resourceSpellBoost"), boostPath);
                double minimum = scalar(boost, "minimum", 0, 0, 1_000_000, boostPath);
                double boostMaximum = scalar(boost, "maximum", 0, 0, 1_000_000, boostPath);
                require(boostMaximum > minimum, boostPath, "maximum must exceed minimum");
                scalar(boost, "multiplier", 1, 1, 10, boostPath);
            }
            if (hero.has("periodicHealing")) {
                String healPath = path + ".periodicHealing";
                JsonObject healing = object(hero.get("periodicHealing"), healPath);
                choice(str(healing, "mechanic", ""), Set.of("wither"), healPath + ".mechanic");
                scalar(healing, "fraction", 0, 0, 1, healPath);
                scalar(healing, "range", 0, 0, 32, healPath);
            }
            Set<Integer> activeSlots = new HashSet<>();
            for (var skillEntry : skills.entrySet()) {
                String skillPath = path + ".skills." + skillEntry.getKey();
                id(skillEntry.getKey(), skillPath);
                JsonObject skill = object(skillEntry.getValue(), skillPath);
                FeedbackProfile.validate(skill, skillPath);
                for (String key : Set.of("powderTrail", "smokeImpact", "salvo"))
                    require(!skill.has(key) || hero.has("pillager"), skillPath + "." + key,
                            "requires the Pillager magazine runtime");
                text(skill, "name", 256, skillPath);
                text(skill, "summary", 1024, skillPath);
                text(skill, "description", 4096, skillPath);
                String trigger = str(skill, "trigger", "cast");
                choice(trigger, TRIGGERS, skillPath + ".trigger");
                castPresentation(skill, trigger, skillPath);
                if (skill.has("rushContact")) {
                    String contactPath = skillPath + ".rushContact";
                    var contact = object(skill.get("rushContact"), contactPath);
                    require(entry.getKey().equals("zombie") && skillEntry.getKey().equals("ironhide")
                                    && buffs.has("slow") && buffs.has("zombie_rush")
                                    && contact.has("amount") && contact.has("duration"),
                            contactPath, "requires Zombie's sprint and a timed slow");
                    scalar(contact, "amount", 0, .01, .9, contactPath);
                    exactInteger(contact, "duration", 0, 1, 60, contactPath);
                }
                if (skill.has("attackEvery")) {
                    require(trigger.equals("attack"), skillPath + ".attackEvery", "requires the basic-hit trigger");
                    exactInteger(skill, "attackEvery", 1, 1, 64, skillPath);
                }
                if (skill.has("triggerSource")) {
                    text(skill, "triggerSource", 96, skillPath);
                    String source = str(skill, "triggerSource", "");
                    if (trigger.equals("shield_absorbed"))
                        require(!source.isEmpty() && hasReactiveShield(skills, source), skillPath + ".triggerSource",
                                "requires a named self capacity shield or one-hit damage block");
                    else require(trigger.equals("kill") && skills.has(source), skillPath + ".triggerSource",
                            "requires the kill trigger and a declared source skill");
                }
                require(!trigger.equals("shield_absorbed") || skill.has("triggerSource"), skillPath + ".triggerSource",
                        "a shield reaction must name its source shield");
                if (skill.has("linkedPassive")) {
                    text(skill, "linkedPassive", 96, skillPath);
                    JsonObject linked = obj(skills, str(skill, "linkedPassive", ""));
                    require(trigger.equals("cast") && skill.has("area") && str(linked, "trigger", "").equals("linked_area")
                                    && str(obj(linked, "area"), "anchor", "").equals("fixed"),
                            skillPath + ".linkedPassive", "requires an active region and a declared fixed linked area");
                }
                if (skill.has("learnedRankSlot")) {
                    require(!Set.of("cast", "variant").contains(trigger), skillPath + ".learnedRankSlot", "only automatic records may inherit an active slot");
                    exactInteger(skill, "learnedRankSlot", 1, 1, 4, skillPath);
                }
                if (skill.has("targetRange")) {
                    JsonElement range = skill.get("targetRange");
                    require(range.isJsonPrimitive() && range.getAsJsonPrimitive().isNumber()
                                    && range.getAsDouble() > 0 && range.getAsDouble() <= 64,
                            skillPath + ".targetRange", "requires a number greater than 0 and at most 64 blocks");
                }
                boolField(skill, "requireInitialTarget", skillPath);
                require(!bool(skill, "requireInitialTarget", false)
                                || (skill.has("area") || obj(skill, "v9").has("targetRetreat"))
                                && Set.of("cast", "variant").contains(trigger),
                        skillPath + ".requireInitialTarget", "requires an active regional or target-retreat skill");
                if (trigger.equals("basic_hit_or_blink")) {
                    require(!skill.has("area"), skillPath + ".area", "this trigger acts on one event target");
                    JsonElement radius = skill.get("blinkRadius");
                    require(radius != null && radius.isJsonPrimitive() && radius.getAsJsonPrimitive().isNumber()
                                    && radius.getAsDouble() > 0 && radius.getAsDouble() <= 32,
                            skillPath + ".blinkRadius", "requires a number greater than 0 and at most 32 blocks");
                }
                int slot = integer(skill, "slot", 0);
                require(slot >= 0 && slot <= 4, skillPath + ".slot", "requires slot 0..4");
                if (trigger.equals("cast")) {
                    require(slot > 0 && activeSlots.add(slot), skillPath + ".slot", "duplicate or invalid active slot");
                }
                require(num(skill, "cooldown", 0) >= 0, skillPath + ".cooldown", "cannot be negative");
                if (skill.has("cooldownPerRank")) {
                    scalar(skill, "cooldownPerRank", 0, -120, 120, skillPath);
                    require(slot > 0 && num(skill, "cooldown", 0) + num(skill, "cooldownPerRank", 0)
                                    * (SkillValues.learnedMaxRank(slot - 1, skill) - 1) > 0,
                            skillPath + ".cooldownPerRank", "requires a positive cooldown at every learned rank");
                }
                require(num(skill, "cost", 0) >= 0, skillPath + ".cost", "cannot be negative");
                scalar(skill, "shieldedDamageMultiplier", 1, 1, 3, skillPath);
                scalar(skill, "nonHeroVampMultiplier", 1, 0, 1, skillPath);
                scalar(skill, "healthCost", 0, 0, 1_000_000, skillPath);
                lifecycle(skill, trigger, skillPath);
                if (skill.has("v9")) v9Skill(skill, skills, buffs, trigger, skillPath);
                exactInteger(skill, "maxRank", 1, 1, SkillValues.MAX_LEARNED_RANK, skillPath);
                scalar(skill, "movementRangeScale", 1, .5, 1.6, skillPath);
                boolField(skill, "blinkOverWall", skillPath);
                exactInteger(skill, "requiredLevel", 1, 1, 1_000_000, skillPath);
                exactInteger(skill, "levelStep", 2, 1, 1_000_000, skillPath);
                if (skill.has("condition")) condition(skill.get("condition"), buffs, skillPath + ".condition", 0, null);
                if (skill.has("initialTargetCondition")) {
                    require(Set.of("cast", "variant").contains(trigger), skillPath + ".initialTargetCondition",
                            "requires a manually accepted skill");
                    condition(skill.get("initialTargetCondition"), buffs, skillPath + ".initialTargetCondition", 0, null);
                }
                if (skill.has("hostileTrigger")) {
                    boolField(skill, "hostileTrigger", skillPath);
                    require(Set.of("attack", "offensive_hit", "hurt", "kill", "shield_absorbed").contains(trigger), skillPath + ".hostileTrigger",
                            "requires an attacked, attacker, or slain entity");
                }
                String consumeBuff = str(skill, "consumeBuff", "");
                if (skill.has("consumeBuff")) {
                    text(skill, "consumeBuff", 96, skillPath);
                    require(Set.of("cast", "variant").contains(trigger) && buffs.has(consumeBuff),
                            skillPath + ".consumeBuff", "requires an active skill and a known status");
                }
                if (skill.has("startBuff")) {
                    String startPath = skillPath + ".startBuff";
                    JsonObject start = object(skill.get("startBuff"), startPath);
                    text(start, "key", 96, startPath);
                    require(Set.of("cast", "variant").contains(trigger) && buffs.has(str(start, "key", "")),
                            startPath + ".key", "requires an active skill and a known status");
                    if (start.has("remove")) require(buffs.has(str(start, "remove", "")), startPath + ".remove", "unknown status");
                    exactInteger(start, "duration", 20, 1, 72000, startPath);
                    scalar(start, "amount", 0, 0, 1_000_000, startPath);
                }
                require(integer(skill, "interval", 20) > 0 && integer(skill, "interval", 20) <= 72000,
                        skillPath + ".interval", "requires 1..72000 ticks");
                if (skill.has("area")) area(obj(skill, "area"), buffs, skillPath + ".area");
                if (skill.has("travel")) {
                    String travelPath = skillPath + ".travel";
                    var travel = object(skill.get("travel"), travelPath);
                    require(trigger.equals("cast") && skill.has("area"), travelPath, "requires an active regional skill");
                    choice(str(travel, "impact", "field"), Set.of("field", "landing", "line"), travelPath + ".impact");
                    scalar(travel, "distance", 5, .5, 16, travelPath);
                    if (travel.has("tideDistance")) {
                        scalar(travel, "tideDistance", 0, num(travel, "distance", 5), 16, travelPath);
                        require(buffs.has(DrownedTideRules.SURGE)
                                        && obj(skills, DrownedTideRules.POOL).has("area")
                                        && "follow".equals(str(obj(skill, "area"), "anchor", ""))
                                        && "field".equals(str(travel, "impact", "")),
                                travelPath, "tideDistance needs a tide pool, surge status and a moving field");
                    }
                    scalar(travel, "arc", .45, 0, 3, travelPath);
                    exactInteger(travel, "ticks", 6, 2, 30, travelPath);
                    if (travel.has("restoreForm")) require(buffs.has(str(travel, "restoreForm", "")), travelPath, "unknown status");
                    if (travel.has("finishRadius")) {
                        scalar(travel, "finishRadius", 1, .1, 16, travelPath);
                        require(str(travel, "impact", "").equals("line"), travelPath, "only line travel has a terminal impact");
                    }
                    if (travel.has("finishShape") || travel.has("finishLength") || travel.has("finishAngle")) {
                        choice(str(travel, "finishShape", ""), Set.of("cone"), travelPath + ".finishShape");
                        require(str(travel, "impact", "").equals("line") && travel.has("finishRadius"),
                                travelPath, "a terminal fan requires line travel with a terminal impact");
                        scalar(travel, "finishLength", 4, .1, 16, travelPath);
                        scalar(travel, "finishAngle", 110, 1, 179, travelPath);
                    }
                    if (travel.has("approachSpeedMultiplier")) {
                        scalar(travel, "approachSpeedMultiplier", 1.5, .1, 4, travelPath);
                        require(str(travel, "impact", "").equals("line") && skill.has("drag"),
                                travelPath, "an approach phase requires a dragged line-travel skill");
                    }
                    boolField(travel, "targetGround", travelPath);
                    boolField(travel, "stopOnEnemy", travelPath);
                    if (bool(travel, "targetGround", false))
                        require(str(travel, "impact", "").equals("landing") && str(obj(skill, "area"), "anchor", "").equals("ground"),
                                travelPath, "targeted landing requires a ground sphere");
                }
                var channelEnd = str(obj(skill, "channel"), "endBuff", "");
                if (!channelEnd.isEmpty()) require(buffs.has(channelEnd), skillPath + ".channel.endBuff", "unknown status");
                if (obj(skill, "channel").has("moveWhileBuff")) {
                    var config = obj(skill, "channel");
                    text(config, "moveWhileBuff", 96, skillPath + ".channel");
                    require(buffs.has(str(config, "moveWhileBuff", "")) && bool(config, "interruptible", true),
                            skillPath + ".channel.moveWhileBuff", "requires an interruptible channel and a declared status");
                }
                String activation = str(skill, "activationBuff", "");
                if (!activation.isBlank()) require(buffs.has(activation), skillPath + ".activationBuff", "unknown status " + activation);
                sounds(obj(skill, "sounds"), skillPath + ".sounds");
                if (skill.has("motionEffect")) motionEffect(skill, skills, buffs, skillPath + ".motionEffect", consumeBuff);
                for (JsonElement item : array(skill, "effects")) {
                    JsonObject effect = object(item, skillPath + ".effects");
                    String type = str(effect, "type", "");
                    choice(type, EFFECTS, skillPath + ".effects.type");
                    if (type.equals("wall_climb")) {
                        require(Set.of("spider", "spider_jockey").contains(entry.getKey())
                                && (trigger.equals("pulse") || trigger.equals("sneak")) && !skill.has("area") && !skill.has("travel")
                                && array(skill, "effects").size() == 1 && str(effect, "target", "").equals("self")
                                && str(obj(skill, "condition"), "type", "").equals("climbable_wall"),
                                skillPath, "wall_climb requires a self-only spider climb action on a climbable face");
                    }
                    String key = str(effect, "key", "");
                    if (Set.of("buff", "toggle_buff", "remove_buff", "summon_buff").contains(type))
                        require(buffs.has(key), skillPath + ".effects.key", "unknown status " + key);
                    if (type.equals("visual") && !key.isBlank())
                        require(obj(root, "visuals").has(key), skillPath + ".effects.key", "unknown visual " + key);
                    if (type.equals("object")) objectEffect(effect, buffs, skills, skillPath + ".effects.object");
                    boolField(effect, "firstPulse", skillPath + ".effects");
                    boolField(effect, "finishOnly", skillPath + ".effects");
                    if (bool(effect, "finishOnly", false))
                        require(obj(skill, "travel").has("finishRadius"), skillPath + ".effects.finishOnly", "requires a terminal travel impact");
                    if (type.equals("terrain") && effect.has("ringRadius")) {
                        scalar(effect, "ringRadius", 3.6, 1, 5, skillPath + ".effects");
                        require(key.equals("bamboo_block") && skill.has("area"), skillPath + ".effects", "requires a bamboo field");
                    }
                    if (bool(effect, "firstPulse", false)) {
                        JsonObject startArea = obj(skill, "area");
                        require((type.equals("buff") || type.equals("object") && key.equals("hop_blob")
                                        || type.equals("knockback") && str(effect, "target", "self").equals("enemy")
                                        || Set.of("resource", "function").contains(type) && str(effect, "target", "self").equals("self")
                                            && bool(effect, "oncePerCast", false))
                                        && integer(startArea, "delay", 0) > 0 && !startArea.has("aura")
                                        && Set.of("follow", "fixed").contains(str(startArea, "anchor", "fixed")),
                                skillPath + ".effects.firstPulse", "requires a start buff, hop, enemy knockback, or once-per-cast self resource/function in a delayed fixed or following area");
                    }
                    effectOptions(effect, type, skills, buffs, skillPath + ".effects");
                    if (effect.has("condition")) condition(effect.get("condition"), buffs, skillPath + ".effects.condition", 0, consumeBuff);
                }
                if (skill.has("aura")) {
                    JsonObject aura = obj(skill, "aura");
                    for (String key : new String[]{"selfBuff", "allyBuff", "enemyBuff"}) {
                        String value = str(aura, key, "");
                        if (!value.isBlank()) require(buffs.has(value), skillPath + ".aura." + key, "unknown status " + value);
                    }
                }
            }
            for (var skillEntry : skills.entrySet()) {
                JsonObject skill = skillEntry.getValue().getAsJsonObject();
                if (str(skill, "trigger", "").equals("variant"))
                    require(activeSlots.contains(integer(skill, "slot", 0)), path + ".skills." + skillEntry.getKey(), "variant requires a base active skill");
            }
        }
    }

    /** The specialized runtime consumes these records outside the ordinary effect/area loop. */
    private static void pillager(JsonObject hero, JsonObject buffs, String heroPath) {
        String path = heroPath + ".pillager";
        JsonObject rule = object(hero.get("pillager"), path), skills = obj(hero, "skills");
        require(str(obj(hero, "resource"), "type", "none").equals("none"), heroPath + ".resource.type",
                "the four-round magazine is independent of mana/energy");
        require(str(obj(skills, str(hero, "passiveId", "")), "trigger", "").equals("trait"),
                heroPath + ".passiveId", "requires a declared magazine trait");
        JsonObject magazine = object(rule.get("magazine"), path + ".magazine");
        exactInteger(magazine, "capacity", 4, 4, 4, path + ".magazine");
        for (String key : Set.of("shotPeriodTicks", "reloadTicks", "idleRefillTicks"))
            exactInteger(magazine, key, 20, 1, 72000, path + ".magazine");
        for (String key : Set.of("scatterRange", "finaleRange"))
            scalar(magazine, key, 8.5, .1, 64, path + ".magazine");
        for (String key : Set.of("slideBoost", "slideBoostPerRank"))
            scalar(magazine, key, 0, 0, 1, path + ".magazine");
        JsonObject conversion = object(rule.get("attackSpeedConversion"), path + ".attackSpeedConversion");
        for (String key : Set.of("adPerBonus", "finaleHastePerBonus"))
            scalar(conversion, key, 0, 0, 10, path + ".attackSpeedConversion");
        JsonObject scatter = object(rule.get("scatter"), path + ".scatter");
        exactInteger(scatter, "pellets", 3, 3, 3, path + ".scatter");
        scalar(scatter, "angleDegrees", 24, 0, 180, path + ".scatter");
        for (String key : Set.of("firstHitRatio", "additionalHitRatio"))
            scalar(scatter, key, 1, 0, 10, path + ".scatter");
        JsonObject finale = object(rule.get("finale"), path + ".finale");
        for (String key : Set.of("attackRatio", "haste")) scalar(finale, key, 0, 0, 10, path + ".finale");
        for (String key : Set.of("missingHealthRatio", "splashRatio")) scalar(finale, key, 0, 0, 1, path + ".finale");
        scalar(finale, "blastRadius", 2.2, .1, 16, path + ".finale");
        for (String key : Set.of("hasteTicks", "omenHasteExtraTicks"))
            exactInteger(finale, key, 0, 0, 72000, path + ".finale");
        for (String key : Set.of("omenDamage", "omenDamagePerRank"))
            scalar(finale, key, 0, 0, 1_000_000, path + ".finale");
        projectile(finale, path + ".finale");
        pillagerStatus(finale, "omen", "mark", buffs, path + ".finale");
        pillagerStatus(finale, "hasteStatus", "haste", buffs, path + ".finale");
        JsonObject slide = object(rule.get("slide"), path + ".slide");
        pillagerStatus(slide, "armorStatus", "none", buffs, path + ".slide");
        exactInteger(slide, "armorTicks", 80, 1, 72000, path + ".slide");
        scalar(slide, "heroHitCooldownRefund", 1, 0, 60, path + ".slide");
        scalar(slide, "distance", 3.4, .1, 16, path + ".slide");
        exactInteger(slide, "durationTicks", 6, 2, 30, path + ".slide");
        scalar(slide, "arc", .08, 0, 3, path + ".slide");
        for (var row : skills.entrySet()) {
            JsonObject skill = object(row.getValue(), heroPath + ".skills." + row.getKey());
            String skillPath = heroPath + ".skills." + row.getKey();
            if (skill.has("powderTrail")) {
                String trailPath = skillPath + ".powderTrail";
                JsonObject trail = object(skill.get("powderTrail"), trailPath);
                require(str(obj(skill, "area"), "anchor", "").equals("projectile"), trailPath,
                        "requires a projectile area");
                scalar(trail, "length", 10, .1, 64, trailPath);
                scalar(trail, "blastRadius", 2, .1, 16, trailPath);
                int delay = exactInteger(trail, "delayTicks", 12, 1, 1200, trailPath);
                exactInteger(trail, "wallDelayTicks", 3, 1, delay, trailPath);
                pillagerDamage(trail.get("damage"), skills, buffs, trailPath + ".damage");
            }
            if (skill.has("smokeImpact")) {
                require(str(obj(skill, "area"), "anchor", "").equals("ground"), skillPath + ".smokeImpact",
                        "requires a ground smoke area");
                pillagerDamage(skill.get("smokeImpact"), skills, buffs, skillPath + ".smokeImpact");
            }
            if (skill.has("salvo")) {
                String salvoPath = skillPath + ".salvo";
                JsonObject salvo = object(skill.get("salvo"), salvoPath);
                exactInteger(salvo, "rounds", 4, 4, 4, salvoPath);
                exactInteger(salvo, "durationTicks", 120, 1, 1200, salvoPath);
                exactInteger(salvo, "shotPeriodTicks", 1, 1, 200, salvoPath);
                scalar(salvo, "collisionRadius", .9, .05, 4, salvoPath);
                scalar(salvo, "speed", 2.2, .05, 16, salvoPath);
                for (String key : Set.of("radius", "finaleRadius")) scalar(salvo, key, 2.2, .1, 16, salvoPath);
                exactInteger(salvo, "finalOmenStunTicks", 12, 0, 200, salvoPath);
                projectile(salvo, salvoPath);
                pillagerStatus(salvo, "aimingStatus", "none", buffs, salvoPath);
                require(str(obj(buffs, str(salvo, "aimingStatus", "")), "kind", "").equals("form"),
                        salvoPath + ".aimingStatus", "requires a form status");
                pillagerDamage(salvo.get("shotDamage"), skills, buffs, salvoPath + ".shotDamage");
                pillagerDamage(salvo.get("finalDamage"), skills, buffs, salvoPath + ".finalDamage");
                require(salvo.has("onShot") && salvo.get("onShot").isJsonArray() && array(salvo, "onShot").size() <= 8,
                        salvoPath + ".onShot", "requires up to eight enemy status effects");
                for (JsonElement item : array(salvo, "onShot")) {
                    JsonObject effect = object(item, salvoPath + ".onShot[]");
                    require(str(effect, "type", "").equals("buff") && str(effect, "target", "").equals("enemy"),
                            salvoPath + ".onShot[]", "requires an enemy buff effect");
                    require(buffs.has(str(effect, "key", "")), salvoPath + ".onShot[].key", "unknown status");
                    scalar(effect, "amount", 0, 0, 1_000_000, salvoPath + ".onShot[]");
                    exactInteger(effect, "duration", 20, 1, 72000, salvoPath + ".onShot[]");
                    effectOptions(effect, "buff", skills, buffs, salvoPath + ".onShot[]");
                    if (effect.has("condition")) condition(effect.get("condition"), buffs, salvoPath + ".onShot[].condition", 0, null);
                }
            }
        }
    }

    private static void pillagerStatus(JsonObject rule, String key, String mechanic, JsonObject buffs, String path) {
        text(rule, key, 96, path);
        String id = str(rule, key, "");
        require(buffs.has(id), path + "." + key, "unknown status " + id);
        require(str(obj(buffs, id), "mechanic", "none").equals(mechanic), path + "." + key,
                "requires a " + mechanic + " status");
    }

    private static void pillagerDamage(JsonElement value, JsonObject skills, JsonObject buffs, String path) {
        JsonObject effect = object(value, path);
        require(str(effect, "type", "").equals("damage") && str(effect, "target", "").equals("enemy"), path,
                "requires an enemy damage effect");
        choice(str(effect, "key", ""), Set.of("physical", "magic", "true"), path + ".key");
        for (String key : Set.of("amount", "perRank")) scalar(effect, key, 0, 0, 1_000_000, path);
        for (String key : Set.of("adRatio", "apRatio")) scalar(effect, key, 0, 0, 100, path);
        effectOptions(effect, "damage", skills, buffs, path);
        if (effect.has("condition")) condition(effect.get("condition"), buffs, path + ".condition", 0, null);
    }

    private static void area(JsonObject area, JsonObject buffs, String path) {
        boolField(area, "crossLayers", path);
        boolField(area, "consumeOnHit", path);
        projectile(area, path, true);
        exactInteger(area, "maxTargets", 64, 1, 64, path);
        choice(str(area, "shape", "sphere"), SHAPES, path + ".shape");
        boolField(area, "diagonalCross", path);
        if (area.has("diagonalCross"))
            require(str(area, "shape", "").equals("cross"), path + ".diagonalCross", "requires a cross-shaped area");
        choice(str(area, "anchor", "fixed"), ANCHORS, path + ".anchor");
        boolField(area, "lockedTargetOnly", path);
        if (bool(area, "lockedTargetOnly", false))
            require(str(area, "anchor", "").equals("lock"), path + ".lockedTargetOnly", "requires a locked target anchor");
        for (String key : new String[]{"radius", "length", "width", "height"})
            scalar(area, key, 1, 0, 128, path);
        scalar(area, "angle", 70, 0, 360, path);
        if (area.has("forwardOffset")) {
            require(str(area, "shape", "").equals("ellipse") && str(area, "anchor", "fixed").equals("fixed"),
                    path + ".forwardOffset", "requires a fixed ellipse");
            scalar(area, "forwardOffset", 0, 0, 128, path);
        }
        if (str(area, "shape", "sphere").equals("ellipse")) {
            scalar(area, "length", 1, .1, 128, path);
            scalar(area, "width", 1, .1, 128, path);
            require(area.has("length") && area.has("width"), path, "ellipse requires full length and full width");
        }
        if (area.has("startSweepRadius")) {
            String kind = str(area, "shape", "sphere");
            require(str(area, "anchor", "fixed").equals("fixed")
                    && Set.of("cone", "line", "box", "line_fan", "ellipse").contains(kind),
                    path + ".startSweepRadius", "requires a melee shape at the caster");
            double room = kind.equals("cone") ? num(area, "length", 1)
                    : num(area, "width", num(area, "radius", 1) * 2) * .5;
            scalar(area, "startSweepRadius", 0, 0, Math.min(room, 2), path);
        }
        if (str(area, "shape", "sphere").equals("line_fan")) {
            scalar(area, "length", 1, .1, 128, path);
            scalar(area, "width", 1, .1, 128, path);
            scalar(area, "endLength", 1, .1, 128, path);
            scalar(area, "endAngle", 70, .1, 360, path);
            scalar(area, "endSweepRadius", 0, 0, num(area, "endLength", 1), path);
            require(area.has("length") && area.has("width") && area.has("endLength") && area.has("endAngle"),
                    path, "line_fan requires its linear channel and terminal fan geometry");
        } else require(!area.has("endLength") && !area.has("endAngle")
                && !area.has("endSweepRadius"), path, "terminal fan options require line_fan");
        if (area.has("chargeGeometry")) {
            var geometry = object(area.get("chargeGeometry"), path + ".chargeGeometry");
            require(geometry.keySet().equals(Set.of("minLength", "maxLength", "minWidth", "maxWidth", "minTravelTicks", "maxTravelTicks")),
                    path + ".chargeGeometry", "requires complete minimum and maximum charge geometry");
            // The endpoints name minimum/maximum charge, not sorted dimensions:
            // a fully charged roll may be narrower and take fewer travel ticks.
            scalar(geometry, "minLength", 1, .01, 128, path + ".chargeGeometry");
            scalar(geometry, "maxLength", 1, .01, 128, path + ".chargeGeometry");
            scalar(geometry, "minWidth", 1, .01, 128, path + ".chargeGeometry");
            scalar(geometry, "maxWidth", 1, .01, 128, path + ".chargeGeometry");
            exactInteger(geometry, "minTravelTicks", 1, 1, 1200, path + ".chargeGeometry");
            exactInteger(geometry, "maxTravelTicks", 1, 1, 1200, path + ".chargeGeometry");
        }
        if (area.has("previewPattern")) {
            choice(str(area, "previewPattern", ""), Set.of("radial_web", "stacked_web"), path + ".previewPattern");
            String expected = str(area, "previewPattern", "").equals("radial_web") ? "sphere" : "box";
            require(str(area, "shape", "sphere").equals(expected), path + ".previewPattern", "requires the matching real web footprint");
        }
        double radius = num(area, "radius", 2.5);
        scalar(area, "innerRadius", radius * .5, 0, radius, path);
        scalar(area, "centerRadius", 0, 0, radius, path);
        int duration = integer(area, "duration", 1), delay = integer(area, "delay", 0);
        require(duration > delay && duration <= 72000 && delay >= 0, path, "duration must exceed delay and be at most 72000 ticks");
        if (area.has("advance")) {
            var advance = object(area.get("advance"), path + ".advance");
            require(advance.keySet().equals(Set.of("distance", "ticks")), path + ".advance", "requires distance and ticks");
            scalar(advance, "distance", 1, .01, 64, path + ".advance");
            int ticks = exactInteger(advance, "ticks", 1, 1, 1200, path + ".advance");
            require(Set.of("fixed", "ground").contains(str(area, "anchor", "fixed")) && duration >= delay + ticks,
                    path + ".advance", "requires a fixed or ground field whose active duration covers its motion");
        }
        if (area.has("ricochet")) {
            var ricochet = object(area.get("ricochet"), path + ".ricochet");
            require(Set.of("maxBounces", "totalLength", "enemyPriority", "originHeight").containsAll(ricochet.keySet()),
                    path + ".ricochet", "unknown ricochet field");
            exactInteger(ricochet, "maxBounces", 3, 0, 3, path + ".ricochet");
            scalar(ricochet, "totalLength", 14, .1, 128, path + ".ricochet");
            scalar(ricochet, "originHeight", 1, 0, 4, path + ".ricochet");
            boolField(ricochet, "enemyPriority", path + ".ricochet");
            require(bool(ricochet, "enemyPriority", true), path + ".ricochet.enemyPriority", "the ricochet solver prioritizes enemy redirection");
            require(str(area, "shape", "").equals("line") && str(area, "anchor", "fixed").equals("fixed"),
                    path + ".ricochet", "requires a fixed linear field");
        }
        require(integer(area, "every", 1) > 0 && integer(area, "every", 1) <= 72000, path + ".every", "requires 1..72000 ticks");
        if (area.has("hit")) choice(str(area, "hit", "once"), Set.of("once", "repeat", "per_leg"), path + ".hit");
        boolField(area, "penetrationPerLeg", path);
        if (bool(area, "penetrationPerLeg", false))
            require(str(area, "anchor", "").equals("path") && str(area, "hit", "").equals("per_leg"),
                    path + ".penetrationPerLeg", "requires a per-leg path");
        if (area.has("obstacle")) choice(str(area, "obstacle", "stop"), Set.of("stop", "return", "bounce", "ignore"), path + ".obstacle");
        if (str(area, "anchor", "fixed").equals("path")) {
            var points = array(area, "path");
            require(points.size() >= 2 && points.size() <= 256, path + ".path", "requires 2..256 points");
            int previous = -1;
            for (int index = 0; index < points.size(); index++) {
                JsonObject point = object(points.get(index), path + ".path[" + index + "]");
                int tick = integer(point, "tick", -1);
                require(tick > previous && (index != 0 || tick == 0) && tick < duration,
                        path + ".path[" + index + "].tick", "ticks must start at zero, increase strictly and stay inside duration");
                for (String axis : new String[]{"x", "y", "z"})
                    require(Math.abs(num(point, axis, 0)) <= 128, path + ".path[" + index + "]." + axis, "coordinate exceeds 128 blocks");
                previous = tick;
            }
        }
        if (area.has("aura")) {
            JsonObject aura = obj(area, "aura");
            choice(str(aura, "falloff", "none"), Set.of("none", "linear", "steps"), path + ".aura.falloff");
            require(num(aura, "minMultiplier", 1) >= 0 && num(aura, "minMultiplier", 1) <= 1, path + ".aura.minMultiplier", "requires 0..1");
            require(integer(aura, "steps", 3) >= 2 && integer(aura, "steps", 3) <= 32, path + ".aura.steps", "requires 2..32 steps");
            require(integer(aura, "linger", 0) >= 0 && integer(aura, "linger", 0) <= 72000, path + ".aura.linger", "requires 0..72000 ticks");
            String status = str(aura, "requiresBuff", "");
            if (!status.isEmpty()) require(buffs.has(status), path + ".aura.requiresBuff", "unknown status " + status);
        }
    }

    private static void condition(JsonElement value, JsonObject buffs, String path, int depth, String consumeBuff) {
        require(depth <= 32, path, "condition nesting exceeds 32");
        JsonObject condition = object(value, path);
        String type = str(condition, "type", "always");
        choice(type, CONDITIONS, path + ".type");
        if (type.equals("wall_nearby"))
            require(str(condition, "key", "").matches("[a-z0-9_./-]+(?::[a-z0-9_./-]+)?"), path + ".key", "requires a block tag ID");
        if (type.equals("own_area")) id(str(condition, "key", ""), path + ".key");
        if (type.equals("solid_wall_nearby")) scalar(condition, "value", 1, .1, 1, path);
        if (type.equals("buff")) require(buffs.has(str(condition, "key", "")), path + ".key", "unknown status");
        if (type.equals("returning")) {
            require(consumeBuff != null, path, "requires an impact effect condition with a live cast lease");
            require(!condition.has("key") && !condition.has("value") && !condition.has("subject") && !condition.has("angle"),
                    path, "returning reads only the current region leg, not a key, threshold, subject or angle");
        }
        if (type.equals("owned_buff") || type.equals("chasing_mark")) {
            text(condition, "key", 96, path);
            require(buffs.has(str(condition, "key", "")), path + ".key", "unknown status");
            text(condition, "subject", 16, path);
            if (type.equals("owned_buff")) {
                choice(str(condition, "subject", "self"), Set.of("self", "target"), path + ".subject");
                scalar(condition, "value", 1, 1, 1, path);
                require(!condition.has("angle"), path + ".angle", "owned_buff tests source ownership, not direction");
            } else {
                choice(str(condition, "subject", "self"), Set.of("self"), path + ".subject");
                scalar(condition, "value", 1, 0, 32, path);
                scalar(condition, "angle", 60, 0, 180, path);
            }
        }
        if (type.equals("cast_resource_at_least")) {
            require(consumeBuff != null && condition.has("value"), path, "requires an effect condition and resource threshold");
            scalar(condition, "value", 0, 0, 1_000_000, path);
        }
        if (type.equals("cast_strength_at_least") || type.equals("cast_time_at_least")) {
            require(consumeBuff != null && condition.has("value"), path, "requires an effect condition and threshold");
            scalar(condition, "value", 1, 0, type.equals("cast_strength_at_least") ? 8 : 72000, path);
        }
        if (type.equals("consumed_buff")) {
            require(consumeBuff != null && !consumeBuff.isEmpty() && consumeBuff.equals(str(condition, "key", "")),
                    path, "requires a key matching this skill's consumeBuff");
        }
        require(!condition.has("condition") && !condition.has("child") && !condition.has("conditions"), path,
                "logical conditions use the canonical children array");
        if (Set.of("all", "any", "not").contains(type)) {
            var children = array(condition, "children");
            require(children.size() > 0 && children.size() <= 128 && (!type.equals("not") || children.size() == 1),
                    path + ".children", "all/any require non-empty children; not requires exactly one child");
            for (JsonElement child : children) condition(child, buffs, path + ".children", depth + 1, consumeBuff);
        } else require(!condition.has("children"), path + ".children", "only logical conditions accept children");
    }

    private static boolean hasReactiveShield(JsonObject skills, String key) {
        return skills.entrySet().stream().flatMap(row -> array(row.getValue().getAsJsonObject(), "effects").asList().stream())
                .filter(JsonElement::isJsonObject).map(JsonElement::getAsJsonObject)
                .anyMatch(effect -> str(effect, "type", "").equals("shield") && str(effect, "target", "self").equals("self")
                        && str(effect, "shieldKey", "").equals(key)
                        && Set.of("universal", "physical", "magic", "black", "physical_block", "damage_block").contains(str(effect, "shieldType", "universal")));
    }

    private static void objectEffect(JsonObject effect, JsonObject buffs, JsonObject skills, String path) {
        choice(str(effect, "key", ""), OBJECTS, path + ".key");
        if (effect.has("anchor")) choice(str(effect, "anchor", ""), Set.of("owner", "ground"), path + ".anchor");
        JsonObject options = obj(effect, "object");
        boolField(options, "crossLayers", path + ".object");
        if (options.has("enemySlow") || options.has("enemySlowTicks")) {
            require(Set.of("pad", "blob").contains(str(effect, "key", "")), path + ".object",
                    "enemy contact slow requires a pad or blob");
            scalar(options, "enemySlow", 0, 0, 1, path + ".object");
            exactInteger(options, "enemySlowTicks", 20, 1, 1200, path + ".object");
        }
        if (options.has("direction") || options.has("bounceDistance") || options.has("bounceTicks")
                || options.has("bounceArc") || options.has("enemyBounceMultiplier")) {
            require(str(effect, "key", "").equals("pad"), path + ".object", "movement bounce options require an elastic pad");
            choice(str(options, "direction", "movement"), Set.of("movement"), path + ".object.direction");
            scalar(options, "bounceDistance", 4.2, .5, 16, path + ".object");
            scalar(options, "enemyBounceMultiplier", .5, 0, 1, path + ".object");
            exactInteger(options, "bounceTicks", 12, 2, 30, path + ".object");
            scalar(options, "bounceArc", .85, 0, 3, path + ".object");
        }
        projectile(options, path);
        double hitSeconds = scalar(options, "hitCooldownSeconds", 0, 0, 3600, path);
        if (options.has("hitCooldownSkill") || hitSeconds > 0)
            require(skills.has(str(options, "hitCooldownSkill", "")) && hitSeconds > 0, path + ".hitCooldownSkill",
                    "requires a declared skill and a positive cooldown reduction");
        scalar(options, "hitResource", 0, 0, 1_000_000, path);
        scalar(options, "hitResourceMinRange", 0, 0, 64, path);
        scalar(options, "health", 0, 0, 1_000_000, path);
        for (String key : new String[]{"range", "radius", "bounceRange"}) {
            double value = num(options, key, 1);
            require(value >= 0 && value <= 64, path + "." + key, "requires 0..64 blocks");
        }
        require(num(options, "speed", 1) >= .05 && num(options, "speed", 1) <= 10, path + ".speed", "requires 0.05..10 blocks per tick");
        if (options.has("duration")) exactInteger(options, "duration", 200, 1, 72000, path);
        if (options.has("windup")) exactInteger(options, "windup", 0, 0, 72000, path);
        if (options.has("duration") && options.has("windup"))
            require(integer(options, "duration", 200) > integer(options, "windup", 0), path, "duration must exceed windup");
        for (String key : new String[]{"directMultiplier", "returnMultiplier", "bankMultiplier", "feintMultiplier"})
            require(num(options, key, 1) >= 0 && num(options, key, 1) <= 10, path + "." + key, "requires 0..10 multiplier");
        if (options.has("damageType")) choice(str(options, "damageType", "physical"), Set.of("physical", "magic", "true"), path + ".damageType");
        var statuses = array(options, "statuses");
        require(statuses.size() <= 32, path + ".statuses", "at most 32 status bindings");
        for (JsonElement row : statuses) {
            JsonObject status = object(row, path + ".statuses");
            choice(str(status, "scope", "hit"), Set.of("hit", "direct", "bank", "fooled", "return"), path + ".statuses.scope");
            require(buffs.has(str(status, "key", "")), path + ".statuses.key", "unknown status");
            require(num(status, "strength", 0) >= 0, path + ".statuses.strength", "cannot be negative");
            exactInteger(status, "duration", 20, 1, 72000, path + ".statuses");
            exactInteger(status, "stacks", 1, 1, 64, path + ".statuses");
        }
        var pickupStatuses = array(options, "pickupStatuses");
        require(pickupStatuses.size() <= 8 && (pickupStatuses.isEmpty() || Set.of("blob", "hop_blob").contains(str(effect, "key", ""))),
                path + ".pickupStatuses", "only collectible blobs support at most eight pickup statuses");
        scalar(options, "scatter", 0, 0, 6, path);
        for (JsonElement row : pickupStatuses) {
            JsonObject status = object(row, path + ".pickupStatuses");
            require(buffs.has(str(status, "key", "")), path + ".pickupStatuses.key", "unknown status");
            scalar(status, "strength", 0, 0, 1_000_000, path + ".pickupStatuses");
            exactInteger(status, "duration", 20, 1, 72000, path + ".pickupStatuses");
            exactInteger(status, "stacks", 1, 1, 64, path + ".pickupStatuses");
        }
    }

    private static void lifecycle(JsonObject skill, String trigger, String path) {
        boolean manual = trigger.equals("cast") || trigger.equals("variant");
        for (String key : new String[]{"charges", "recast", "channel", "charge", "drag"})
            if (skill.has(key)) { object(skill.get(key), path + "." + key); require(manual, path + "." + key, "only manually cast skills have input lifecycle options"); }
        require(!(skill.has("charges") && skill.has("recast")), path, "charges and recast cannot share one skill");
        if (skill.has("charges")) {
            var options = obj(skill, "charges");
            exactInteger(options, "max", 1, 1, 8, path + ".charges");
            if (options.has("maxByRank")) {
                var arr = array(options, "maxByRank");
                require(arr.size() >= 1 && arr.size() <= 8, path + ".charges.maxByRank", "requires 1..8 entries");
                for (var item : arr) {
                    require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isNumber(), path + ".charges.maxByRank", "requires integer");
                    int v = item.getAsInt();
                    require(v >= 1 && v <= 8, path + ".charges.maxByRank", "requires 1..8");
                }
            }
            scalar(options, "rechargeSeconds", 1, .05, 3600, path + ".charges");
        }
        if (skill.has("recast")) {
            var options = obj(skill, "recast");
            exactInteger(options, "count", 2, 2, 6, path + ".recast");
            exactInteger(options, "windowTicks", 1, 1, 200, path + ".recast");
        }
        if (skill.has("channel")) {
            var options = obj(skill, "channel");
            int duration = exactInteger(options, "durationTicks", 20, 1, 1200, path + ".channel");
            int interval = exactInteger(options, "intervalTicks", 0, 0, 1200, path + ".channel");
            require(interval <= duration, path + ".channel.intervalTicks", "must not exceed durationTicks");
            boolField(options, "interruptible", path + ".channel"); boolField(options, "interruptOnDamage", path + ".channel");
            boolField(options, "interruptOnSilence", path + ".channel");
            if (skill.has("area")) require(!obj(skill, "area").has("aura"), path + ".channel", "channel pulses and leased auras are separate lifecycles");
        }
        if (skill.has("charge")) {
            var options = obj(skill, "charge");
            exactInteger(options, "maxTicks", 40, 1, 200, path + ".charge");
            double minimum = scalar(options, "minMultiplier", 1, .1, 8, path + ".charge");
            double maximum = scalar(options, "maxMultiplier", minimum, .1, 8, path + ".charge");
            require(maximum >= minimum, path + ".charge.maxMultiplier", "cannot be less than minMultiplier");
            boolField(options, "scaleRadius", path + ".charge");
            boolField(options, "scaleDamage", path + ".charge");
            boolField(options, "autoRelease", path + ".charge");
            boolField(options, "cooldownOnCancel", path + ".charge");
            boolField(options, "lockMovement", path + ".charge");
            boolField(options, "allowTurn", path + ".charge");
        }
        if (skill.has("drag")) {
            var options = obj(skill, "drag");
            scalar(options, "startRange", 10, 1, 64, path + ".drag"); scalar(options, "maxLength", 12, .1, 64, path + ".drag");
            require(skill.has("area"), path + ".drag", "drag casts require an authored area footprint");
        }
    }

    private static void v9Skill(JsonObject skill, JsonObject skills, JsonObject buffs, String trigger, String path) {
        var rules = object(skill.get("v9"), path + ".v9");
        require(!rules.isEmpty() && Set.of("basicKnockback", "splitSlam", "jumpChain", "targetRetreat", "visualFlight").containsAll(rules.keySet()),
                path + ".v9", "unknown or empty v9 runtime contract");
        require(!(rules.has("splitSlam") && rules.has("jumpChain")), path + ".v9", "one skill cannot run two landing timelines");
        for (var entry : rules.entrySet()) {
            String key = entry.getKey(), rulePath = path + ".v9." + key;
            var rule = object(entry.getValue(), rulePath);
            if (key.equals("visualFlight")) {
                require(trigger.equals("linked_area") && rule.keySet().equals(Set.of("arc")), rulePath,
                        "visual flight belongs to an existing child-impact helper");
                scalar(rule, "arc", .9, 0, 3, rulePath);
                continue;
            }
            require(Set.of("cast", "variant").contains(trigger), rulePath, "requires an active skill");
            switch (key) {
                case "basicKnockback" -> {
                    require(rule.keySet().equals(Set.of("status", "power")), rulePath, "requires a status and knockback power");
                    text(rule, "status", 96, rulePath);
                    require(buffs.has(str(rule, "status", "")), rulePath + ".status", "unknown status");
                    scalar(rule, "power", .45, 0, 1.6, rulePath);
                }
                case "splitSlam" -> {
                    require(Set.of("jumpTicks", "jumpArc", "count", "spreadRadius", "fragmentRadius", "firstDelayTicks",
                                    "intervalTicks", "fragmentMultiplier", "bonus", "repeatDebuff").containsAll(rule.keySet()),
                            rulePath, "unknown split-slam field");
                    require(skill.has("area") && str(obj(skill, "area"), "anchor", "").equals("ground"), rulePath, "requires a selected landing point");
                    exactInteger(rule, "jumpTicks", 10, 4, 30, rulePath); scalar(rule, "jumpArc", 1.25, .3, 3, rulePath);
                    exactInteger(rule, "count", 5, 1, 5, rulePath); scalar(rule, "spreadRadius", 2.4, .1, 8, rulePath);
                    scalar(rule, "fragmentRadius", 1.7, .1, 8, rulePath);
                    exactInteger(rule, "firstDelayTicks", 5, 1, 40, rulePath); exactInteger(rule, "intervalTicks", 2, 1, 20, rulePath);
                    scalar(rule, "fragmentMultiplier", .5, 0, 4, rulePath);
                    if (rule.has("bonus")) pillagerDamage(rule.get("bonus"), skills, buffs, rulePath + ".bonus");
                    if (rule.has("repeatDebuff")) {
                        var debuff = object(rule.get("repeatDebuff"), rulePath + ".repeatDebuff");
                        require(str(debuff, "type", "").equals("buff") && str(debuff, "target", "").equals("enemy")
                                        && buffs.has(str(debuff, "key", "")), rulePath + ".repeatDebuff", "requires a declared enemy status effect");
                        scalar(debuff, "amount", 0, 0, 1_000_000, rulePath + ".repeatDebuff");
                        scalar(debuff, "perRank", 0, 0, 1_000_000, rulePath + ".repeatDebuff");
                        exactInteger(debuff, "duration", 20, 1, 72000, rulePath + ".repeatDebuff");
                        exactInteger(debuff, "stacks", 1, 1, 64, rulePath + ".repeatDebuff");
                        effectOptions(debuff, "buff", skills, buffs, rulePath + ".repeatDebuff");
                        if (debuff.has("condition")) condition(debuff.get("condition"), buffs, rulePath + ".repeatDebuff.condition", 0, null);
                    }
                }
                case "jumpChain" -> {
                    require(Set.of("count", "jumpTicks", "jumpArc", "landingPauseTicks").containsAll(rule.keySet()), rulePath, "unknown jump-chain field");
                    require(skill.has("area") && str(obj(skill, "area"), "anchor", "").equals("ground"), rulePath, "requires a selected landing point");
                    exactInteger(rule, "count", 3, 1, 3, rulePath); exactInteger(rule, "jumpTicks", 10, 4, 30, rulePath);
                    scalar(rule, "jumpArc", 1.3, .3, 3, rulePath); exactInteger(rule, "landingPauseTicks", 6, 1, 40, rulePath);
                }
                case "targetRetreat" -> {
                    require(Set.of("distance", "ticks", "arc").containsAll(rule.keySet()), rulePath, "unknown target-retreat field");
                    require(bool(skill, "requireInitialTarget", false), rulePath, "requires a real initial enemy target");
                    scalar(rule, "distance", 3.2, .5, 16, rulePath); exactInteger(rule, "ticks", 9, 2, 30, rulePath);
                    scalar(rule, "arc", .75, 0, 3, rulePath);
                }
                default -> throw new IllegalArgumentException(rulePath + ": unknown v9 runtime contract");
            }
        }
    }
    private static void castPresentation(JsonObject skill, String trigger, String path) {
        frameProfile(skill, path);
        var presentation = obj(skill, "presentation");
        boolean authored = presentation.has("castWindup") || presentation.has("castRecovery")
                || presentation.has("castAim") || presentation.has("castProgress");
        if (!authored) return;
        String castPath = path + ".presentation";
        require(Set.of("cast", "variant").contains(trigger), castPath,
                "cast timing and aim policies require a manually cast skill");
        exactInteger(presentation, "castWindup", 0, 0, 40, castPath);
        exactInteger(presentation, "castRecovery", 6, 0, 40, castPath);
        if (presentation.has("logicRecoveryMs")) exactInteger(presentation, "logicRecoveryMs", 0, 0, 5000, castPath);
        if (presentation.has("animRecoveryMs")) exactInteger(presentation, "animRecoveryMs", 0, 0, 10000, castPath);
        if (presentation.has("castProgress")) {
            text(presentation, "castProgress", 16, castPath);
            choice(str(presentation, "castProgress", ""), Set.of("channel", "windup"), castPath + ".castProgress");
            FrameProfile frame = FrameProfile.of(skill);
            require(frame != null && !skill.has("charge") && !skill.has("channel")
                    && (integer(presentation, "castWindup", 0) > 0
                    || frame.windupSource().equals("area") && integer(obj(skill, "area"), "delay", 0) > 0
                    && !skill.has("travel")), castPath + ".castProgress",
                    "requires a cast or delayed area windup without an existing charge or channel");
        }
        text(presentation, "castAim", 16, castPath);
        choice(str(presentation, "castAim", "accept"), Set.of("accept", "release"), castPath + ".castAim");
    }

    private static void frameProfile(JsonObject item, String path) {
        JsonObject presentation = obj(item, "presentation");
        if (!presentation.has("frameProfile")) return;
        path += ".presentation.frameProfile";
        JsonObject profile = obj(presentation, "frameProfile");
        require(profile.keySet().containsAll(Set.of("windupTicks", "activeTicks", "cancelableTicks",
                "bufferTicks", "windupMoveSpeedMult", "interruptibleBy", "interruptCooldownTicks",
                "earlyDash", "feedbackTier", "soundFamily", "origin", "windupSource")), path, "incomplete frame profile");
        exactInteger(profile, "windupTicks", 0, 0, 400, path);
        exactInteger(profile, "activeTicks", 1, 1, 400, path);
        exactInteger(profile, "cancelableTicks", 0, 0, 100, path);
        exactInteger(profile, "bufferTicks", 0, 0, 3, path);
        exactInteger(profile, "interruptCooldownTicks", 0, 0, 40, path);
        if (profile.has("windupMs")) exactInteger(profile, "windupMs", 0, 0, 20000, path);
        if (profile.has("activeMs")) exactInteger(profile, "activeMs", 50, 1, 20000, path);
        if (profile.has("logicRecoveryMs")) exactInteger(profile, "logicRecoveryMs", 0, 0, 5000, path);
        if (profile.has("animRecoveryMs")) exactInteger(profile, "animRecoveryMs", 0, 0, 10000, path);
        if (profile.has("cancelableMs")) exactInteger(profile, "cancelableMs", 0, 0, 5000, path);
        if (profile.has("bufferMs")) exactInteger(profile, "bufferMs", 0, 0, 500, path);
        scalar(profile, "windupMoveSpeedMult", 1, 0, 1, path);
        boolField(profile, "earlyDash", path);
        choice(str(profile,"interruptibleBy",""), Set.of("STANDARD","HARD_CC_ONLY","NONE"), path+".interruptibleBy");
        choice(str(profile,"feedbackTier",""), Set.of("light","normal","control","heavy","utility"), path+".feedbackTier");
        choice(str(profile,"windupSource",""), Set.of("cast","area","charge","channel","trigger","basic"), path+".windupSource");
        choice(str(profile,"origin",""), Set.of("tail","mouth","eye","forelimb","weapon","core","feet","wing","hand","body"), path+".origin");
        text(profile, "soundFamily", 24, path);
    }

    private static void projectile(JsonObject container, String path) {
        projectile(container, path, false);
    }

    private static void projectile(JsonObject container, String path, boolean regional) {
        if (!container.has("projectile")) return;
        JsonObject rule = object(container.get("projectile"), path + ".projectile");
        for (String key : new String[]{"blockByActors", "blockByWalls", "hitPlayers", "hitMobs", "passThroughExcluded", "hitAllies"}) boolField(rule, key, path + ".projectile");
        exactInteger(rule, "penetration", 0, 0, 16, path + ".projectile");
        scalar(rule, "falloff", 1, 0, 1, path + ".projectile");
        if (rule.has("volleyCount")) {
            exactInteger(rule, "volleyCount", 1, 1, 3, path + ".projectile");
            require(regional && Set.of("projectile", "path").contains(str(container, "anchor", "fixed")),
                    path + ".projectile.volleyCount", "requires a projectile or path skill region");
        }
        require(!rule.has("volleyOrigins"), path + ".projectile.volleyOrigins", "head origins use the shared pose sampler preset");
        if (rule.has("originPreset")) {
            choice(str(rule, "originPreset", ""), Set.of("wither_center", "wither_heads"), path + ".projectile.originPreset");
            boolean heads = str(rule, "originPreset", "").equals("wither_heads");
            require(regional && str(container, "anchor", "fixed").equals("projectile")
                            && integer(rule, "volleyCount", 1) == (heads ? 3 : 1)
                            && (!heads || str(rule, "volleyPattern", "").equals("converge"))
                            && !container.has("originHeight"),
                    path + ".projectile.originPreset", "requires a matching head volley without a second origin-height offset");
        }
        if (rule.has("volleyPattern")) {
            choice(str(rule, "volleyPattern", ""), Set.of("converge"), path + ".projectile.volleyPattern");
            require(regional && str(container, "anchor", "fixed").equals("projectile")
                            && integer(rule, "volleyCount", 1) == 3 && num(container, "range", 0) > 0
                            && str(rule, "originPreset", "").equals("wither_heads"),
                    path + ".projectile.volleyPattern", "requires three projectile regions with a shared positive-range endpoint");
        }
    }
    private static void motionEffect(JsonObject skill, JsonObject skills, JsonObject buffs, String path, String consumeBuff) {
        var motion = object(skill.get("motionEffect"), path);
        String anchor = str(motion, "anchor", "");
        choice(anchor, Set.of("arrival", "departure", "path"), path + ".anchor");
        require(motion.has("radius"), path, "missing contact radius");
        scalar(motion, "radius", 0, .1, 6, path);
        exactInteger(motion, "delay", 0, 0, anchor.equals("path") ? 0 : 40, path);
        exactInteger(motion, "tail", 10, 1, 40, path);
        boolField(motion, "preferHero", path);
        if (motion.has("empowerMark")) require(buffs.has(str(motion, "empowerMark", "")), path, "unknown mark");
        boolean blink = bool(skill, "blinkOverWall", false);
        require(!skill.has("area") && !skill.has("travel") && skill.has("presentation")
                && (blink ? !anchor.equals("path") : !anchor.equals("departure")),
                path, "anchor does not match movement");
        var effects = array(skill, "effects");
        boolean found = false;
        for (int index = 0; index < effects.size(); index++) {
            var effect = object(effects.get(index), path);
            String type = str(effect, "type", "");
            if (!type.equals("blink") && !type.equals("dash")) continue;
            // Blink destinations are validated against the first effect before paying the cast cost.
            require(!found && str(effect, "target", "").equals("self") && (blink
                    ? index == 0 && type.equals("blink") && str(effect, "key", "").equals("forward")
                    : type.equals("dash")), path, "requires one matching forward blink or self dash");
            found = true;
        }
        require(found, path, "missing movement effect");
        var contacts = array(motion, "effects");
        require(contacts.size() > 0 && contacts.size() <= 8, path, "expected 1-8 contact effects");
        for (var row : contacts) {
            JsonObject e = object(row, path);
            String type = str(e, "type", "");
            choice(type, Set.of("buff", "damage"), path + ".effects.type");
            require(str(e, "target", "").equals("enemy") && !e.has("motionEffect") && !e.has("effects"),
                    path, "motion contacts must be direct enemy effects");
            if (type.equals("buff")) require(buffs.has(str(e, "key", "")), path, "unknown status");
            effectOptions(e, type, skills, buffs, path + ".effects");
            if (e.has("condition")) condition(e.get("condition"), buffs, path + ".effects.condition", 0, consumeBuff);
        }
    }

    private static void effectOptions(JsonObject effect, String type, JsonObject skills, JsonObject buffs, String path) {
        if (effect.has("wallShape") || effect.has("wallWidth") || effect.has("wallHeight")
                || effect.has("atCenter") || effect.has("contactBuffs")) {
            require(type.equals("terrain"), path, "wall options require a terrain effect");
            choice(str(effect, "wallShape", "line"), Set.of("line", "square"), path + ".wallShape");
            exactInteger(effect, "wallWidth", 3, 1, 9, path);
            exactInteger(effect, "wallHeight", 2, 1, 4, path);
            boolField(effect, "atCenter", path);
            require(!effect.has("ringRadius"), path, "grid wall options cannot be combined with a terrain ring");
            if (str(effect, "wallShape", "line").equals("square"))
                require(bool(effect, "atCenter", false) && integer(effect, "wallWidth", 3) >= 3,
                        path, "a square enclosure requires a selected center and at least three cells per side");
            if (effect.has("contactBuffs")) {
                var contacts = array(effect, "contactBuffs");
                require(effect.get("contactBuffs").isJsonArray() && contacts.size() > 0 && contacts.size() <= 4,
                        path + ".contactBuffs", "requires one to four wall-contact statuses");
                for (var entry : contacts) {
                    var contact = object(entry, path + ".contactBuffs[]");
                    require(Set.of("key", "amount", "duration").containsAll(contact.keySet()),
                            path + ".contactBuffs[]", "unknown wall-contact status field");
                    String key = str(contact, "key", "");
                    require(buffs.has(key) && Set.of("attack_slow", "silence").contains(str(obj(buffs, key), "mechanic", "none")),
                            path + ".contactBuffs[].key", "requires an attack-speed slow or silence status");
                    scalar(contact, "amount", 0, 0, 1, path + ".contactBuffs[]");
                    exactInteger(contact, "duration", 20, 1, 200, path + ".contactBuffs[]");
                }
            }
        }
        boolField(effect, "refreshOnly", path);
        if (effect.has("refreshOnly")) {
            require(type.equals("buff"), path + ".refreshOnly", "only status application can refresh an existing owned layer");
            exactInteger(effect, "duration", 0, 0, 72000, path);
        }
        if (effect.has("allyOrder")) {
            text(effect, "allyOrder", 32, path);
            require(effect.has("allyRadius"), path + ".allyOrder", "requires the nearby-ally selector");
            choice(str(effect, "allyOrder", "lowest_health"), Set.of("nearest", "lowest_health"), path + ".allyOrder");
        }
        boolField(effect, "pullToCaster", path);
        if (effect.has("pullToCaster")) require(type.equals("pull"), path + ".pullToCaster", "requires a pull effect");
        if (effect.has("toCasterFront")) {
            scalar(effect, "toCasterFront", 1.2, 0, 4, path);
            require(type.equals("pull") && bool(effect, "pullToCaster", false) && effect.has("duration"),
                    path + ".toCasterFront", "requires a timed pull to the caster");
            exactInteger(effect, "duration", 0, 1, 40, path);
        } else if (type.equals("pull") && bool(effect, "pullToCaster", false))
            exactInteger(effect, "duration", 0, 0, 40, path);
        boolField(effect, "radial", path);
        require(!bool(effect, "radial", false) || Set.of("knockback", "pull").contains(type),
                path + ".radial", "requires a knockback or pull effect");
        boolField(effect, "oncePerCast", path);
        boolField(effect, "onceAcrossTargets", path);
        require(!bool(effect, "onceAcrossTargets", false) || bool(effect, "oncePerCast", false),
                path + ".onceAcrossTargets", "requires oncePerCast");
        if (effect.has("soloShieldScale")) {
            require(type.equals("shield") && effect.has("allyRadius"), path, "solo shield requires an ally shield");
            scalar(effect, "soloShieldScale", 0, .01, 1, path);
        }
        if (effect.has("allyRadius")) {
            require(str(effect, "target", "self").equals("self") && NEARBY_ALLY_EFFECTS.contains(type),
                    path + ".allyRadius", "requires a self-scoped buff, heal, shield, or cleanse");
            scalar(effect, "allyRadius", 0, .25, 16, path);
            exactInteger(effect, "allyCount", 64, 1, 64, path);
            boolField(effect, "useCenter", path);
        }
        if (effect.has("summonStacks")) {
            require(type.equals("buff") && str(effect, "target", "self").equals("self"), path + ".summonStacks", "requires a self buff");
            String stackPath = path + ".summonStacks";
            var summon = object(effect.get("summonStacks"), stackPath);
            choice(str(summon, "type", ""), SummonTypes.TYPES, stackPath + ".type");
            scalar(summon, "radius", 14, 1, 32, stackPath);
            exactInteger(summon, "max", 5, 1, 8, stackPath);
        }
        boolField(effect, "perMissingHealthTenth", path);
        boolField(effect, "grabToCenter", path);
        require(!bool(effect, "grabToCenter", false) || type.equals("buff"), path + ".grabToCenter", "requires a buff effect");
        if (effect.has("requireHit")) {
            boolean enemyFollowup = str(effect, "target", "self").equals("enemy")
                    && (Set.of("buff", "knockback", "pull", "creeper_reap_core", "chain_damage", "damage",
                               "sky_abduct", "skewer_toss", "corpse_infect", "parasite_attach").contains(type)
                        || type.equals("remove_buff") && !bool(effect, "oncePerCast", false));
            boolean selfReward = str(effect, "target", "self").equals("self")
                    && Set.of("heal", "resource", "buff", "shield", "remove_buff",
                              "consume_summon_blast", "swap_decoy").contains(type)
                    && bool(effect, "oncePerCast", false);
            require(type.equals("cooldown") || enemyFollowup || selfReward, path + ".requireHit",
                    "requires cooldown, enemy follow-up, or a once-per-cast self reward");
            boolField(effect, "requireHit", path);
        }
        if (effect.has("requireHeroHit")) {
            boolField(effect, "requireHeroHit", path);
            require(bool(effect, "requireHit", false) && bool(effect, "oncePerCast", false)
                    && str(effect, "target", "self").equals("self"), path + ".requireHeroHit",
                    "requires a hit-gated once-per-cast self reward");
        }
        if (effect.has("recipient")) {
            require(type.equals("cooldown"), path + ".recipient", "only cooldown effects have a separate cooldown recipient");
            choice(str(effect, "recipient", "target"), Set.of("self", "target"), path + ".recipient");
        }
        require(!effect.has("adScale") && !effect.has("apScale"), path, "use canonical adRatio/apRatio damage coefficients");
        if (Set.of("damage", "chain_damage", "blink_strike").contains(type))
            require(!effect.has("damageType"), path + ".damageType", "damage effects use key; weapon/object options use damageType");
        if (effect.has("centerDamageBonus")) {
            require(type.equals("damage"), path + ".centerDamageBonus", "requires a damage effect");
            scalar(effect, "centerDamageBonus", 0, 0, 5, path);
        }
        if (type.equals("chain_damage")) {
            boolField(effect, "chainSecondaryOnly", path);
            if (effect.has("chainBuffs")) {
                var chainBuffs = array(effect, "chainBuffs");
                require(effect.get("chainBuffs").isJsonArray() && chainBuffs.size() <= 4, path + ".chainBuffs", "requires up to four statuses");
                for (var entry : chainBuffs) {
                    String buffPath = path + ".chainBuffs[]";
                    var chainBuff = object(entry, buffPath);
                    require(buffs.has(str(chainBuff, "key", "")), buffPath + ".key", "unknown status");
                    scalar(chainBuff, "amount", 0, 0, 1_000_000, buffPath);
                    exactInteger(chainBuff, "duration", 20, 1, 72000, buffPath);
                }
            }
        }
        if (Set.of("blink", "dash", "recoil", "blink_strike").contains(type))
            require(!effect.has("length"), path + ".length", "movement effects use amount; length belongs to area geometry");
        if (effect.has("scaling")) {
            var scaling = object(effect.get("scaling"), path + ".scaling");
            for (var row : scaling.entrySet()) {
                choice(row.getKey(), Set.of("ownerMaxHealth", "ownerMissingHealth", "targetMaxHealth", "targetMissingHealth", "resource", "attackSpeed"), path + ".scaling");
                scalar(scaling, row.getKey(), 0, -100, 100, path + ".scaling");
            }
        }
        if (type.equals("shield")) {
            choice(str(effect, "shieldType", "universal"), Set.of("universal", "magic", "black", "physical", "spell", "projectile", "physical_block", "damage_block"), path + ".shieldType");
            boolField(effect, "projectileOnly", path);
            require(!bool(effect, "projectileOnly", false) || str(effect, "shieldType", "").equals("physical"),
                    path + ".projectileOnly", "requires a physical shield");
            choice(str(effect, "shieldMode", "timed"), Set.of("timed", "decay", "charges"), path + ".shieldMode");
            choice(str(effect, "stackPolicy", "replace"), Set.of("replace", "add"), path + ".stackPolicy");
            if (effect.has("shieldKey")) id(str(effect, "shieldKey", ""), path + ".shieldKey");
            exactInteger(effect, "stacks", 1, 1, 32, path); exactInteger(effect, "duration", 20, 0, 72000, path);
            scalar(effect, "decayPerSecond", 0, 0, 1_000_000, path);
            if (Set.of("physical_block", "damage_block").contains(str(effect, "shieldType", "universal"))) {
                for (String key : new String[]{"amount", "perRank", "adRatio", "apRatio", "decayPerSecond"})
                    scalar(effect, key, 0, 0, 0, path);
                require(!effect.has("scaling") || obj(effect, "scaling").isEmpty(), path + ".scaling",
                        "a one-hit damage block has charges, not scalable capacity");
                choice(str(effect, "shieldMode", "timed"), Set.of("timed", "charges"), path + ".shieldMode");
            }
        } else if (type.equals("cooldown")) {
            String key = str(effect, "key", "");
            require(key.isEmpty() || key.equals("all") || skills.has(key), path + ".key", "cooldown key must identify a skill or all");
            scalar(effect, "seconds", 0, 0, 3600, path); scalar(effect, "percent", 0, 0, 1, path);
            boolField(effect, "refillCharge", path);
            boolField(effect, "refillAll", path);
            require(!bool(effect, "refillAll", false) || bool(effect, "refillCharge", false),
                    path + ".refillAll", "requires a charge refund");
            if (bool(effect, "refillCharge", false))
                require(skills.has(key) && obj(skills, key).has("charges"), path + ".refillCharge", "requires a specific skill with charges");
        } else if (type.equals("execute")) {
            scalar(effect, "threshold", .15, 0, 1, path); boolField(effect, "ignoreShield", path);
            boolField(effect, "exclusiveThreshold", path);
        } else if (type.equals("summon_buff")) {
            require(Set.of("type", "target", "key", "amount", "perRank", "adRatio", "apRatio", "scaling",
                            "duration", "stacks", "condition", "oncePerCast", "onceAcrossTargets", "tag",
                            "perMissingHealthTenth", "firstPulse", "finishOnly").containsAll(effect.keySet()),
                    path, "summon_buff supports owned summons only, without radius or entity-type selectors");
            text(effect, "key", 96, path);
            require(str(effect, "target", "self").equals("self"), path + ".target", "only buffs the caster's owned summons");
            require(buffs.has(str(effect, "key", "")), path + ".key", "unknown status");
            scalar(effect, "amount", 0, 0, 1_000_000, path);
            scalar(effect, "perRank", 0, 0, 1_000_000, path);
            exactInteger(effect, "duration", 0, 0, 72000, path);
            exactInteger(effect, "stacks", 1, 1, 64, path);
        } else if (type.equals("summon")) {
            choice(str(effect, "key", ""), SummonTypes.TYPES, path + ".key");
            exactInteger(effect, "count", 1, 1, 6, path); exactInteger(effect, "duration", 200, 1, 1200, path);
            var summon = effect.has("summon") ? object(effect.get("summon"), path + ".summon") : new JsonObject();
            boolField(summon, "atCaster", path + ".summon");
            boolField(summon, "fireImmune", path + ".summon");
            if (summon.has("appearance")) {
                choice(str(summon, "appearance", ""), Set.of("owner_costume"), path + ".summon.appearance");
                require(str(summon, "behavior", "attack").equals("decoy"), path + ".summon.appearance", "requires a decoy");
            }
            if (summon.has("targetPriorityBuff")) require(buffs.has(str(summon, "targetPriorityBuff", "")),
                    path + ".summon.targetPriorityBuff", "requires a declared status");
            choice(str(summon, "behavior", "attack"), Set.of("attack", "guard", "decoy"), path + ".summon.behavior");
            choice(str(summon, "damageType", "physical"), Set.of("physical", "magic", "true"), path + ".summon.damageType");
            scalar(summon, "health", 100, 1, 1_000_000, path + ".summon"); scalar(summon, "damage", 0, 0, 1_000_000, path + ".summon");
            scalar(summon, "range", 12, 1, 32, path + ".summon"); exactInteger(summon, "intervalTicks", 20, 5, 200, path + ".summon");
            scalar(summon, "spawnAhead", 0, 0, 4, path + ".summon");
            scalar(summon, "hitSlow", 0, 0, 1, path + ".summon");
            scalar(summon, "hitResourceDrain", 0, 0, 1_000_000, path + ".summon");
            scalar(summon, "deathSlowRadius", 0, 0, 4, path + ".summon");
            exactInteger(summon, "rushTicks", 0, 0, 90, path + ".summon");
        } else if (Set.of("parasite_attach", "caravan_mount", "burrow_tunnel", "corpse_infect",
                "consume_summon_blast", "bodyguard_bond", "undying_pact", "split_rebirth",
                "swap_decoy", "skewer_toss", "sky_abduct", "damage_store_release",
                "soul_tether_duel", "brew_cycle", "alchemical_splash",
                "projectile_reflect_field", "coin_toss",
                "frost_overcharge_buff", "frost_tendril_spread", "ambush_stealth_steroid",
                "toxic_expunge_v20", "piercing_barrage_buff", "ricochet_slug_shot",
                "mirage_strut_boost", "solar_cone_barrage", "pierce_stack_transfer",
                "mirror_sentinel_patrol", "phantom_rend_rip", "magic_box_fate_call",
                "creeper_effigy_fear", "creeper_reap_core", "terrify_hiss_strike",
                "gunpowder_siphon_drain", "creeper_crowstorm_ambush", "thundering_smash_rush",
                "frenzied_thunder_maul", "sky_splitter_bolt", "stormbringer_leap",
            "dragon_fireball_pool", "dragon_form_shift",
                "dragon_perch_cataclysm").contains(type)) {
            for (String sKey : new String[]{"statusKey", "selfStatusKey", "graceStatusKey"}) {
                if (effect.has(sKey)) {
                    String sid = str(effect, sKey, "");
                    require(!sid.isEmpty() && buffs.has(sid), path + "." + sKey, "unknown status " + sid);
                }
            }
            if (effect.has("damageKey"))
                choice(str(effect, "damageKey", "physical"), Set.of("physical", "magic", "true"), path + ".damageKey");
            if (effect.has("mode"))
                text(effect, "mode", 32, path);
            if (effect.has("radius")) scalar(effect, "radius", 3, .5, 20, path);
            if (effect.has("length")) scalar(effect, "length", 4, .5, 20, path);
            if (effect.has("width")) scalar(effect, "width", 2.5, .5, 16, path);
            if (effect.has("redirectRatio")) scalar(effect, "redirectRatio", .38, .05, .85, path);
            if (effect.has("outsideReduction")) scalar(effect, "outsideReduction", .40, .05, .85, path);
            if (effect.has("throwDistance")) scalar(effect, "throwDistance", 2.5, .5, 8, path);
            if (effect.has("maxCount")) exactInteger(effect, "maxCount", 4, 1, 8, path);
            if (effect.has("statusDuration")) exactInteger(effect, "statusDuration", 40, 1, 1200, path);
            boolField(effect, "consume", path);
        }
    }
    private static double scalar(JsonObject object, String key, double fallback, double minimum, double maximum, String path) {
        JsonElement value = object.get(key); if (value == null) return fallback;
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), path + "." + key, "requires a number");
        double number = value.getAsDouble();
        require(Double.isFinite(number) && number >= minimum && number <= maximum, path + "." + key, "requires " + minimum + ".." + maximum);
        return number;
    }
    private static void boolField(JsonObject object, String key, String path) {
        if (object.has(key)) require(object.get(key).isJsonPrimitive() && object.get(key).getAsJsonPrimitive().isBoolean(), path + "." + key, "requires boolean");
    }

    private static void sounds(JsonObject sounds, String path) {
        for (var entry : sounds.entrySet()) {
            JsonElement value = entry.getValue();
            if (entry.getKey().equals("volume") || entry.getKey().equals("pitch")) {
                double amount = value.getAsDouble();
                require(amount >= (entry.getKey().equals("pitch") ? .1 : 0) && amount <= 4,
                        path + "." + entry.getKey(), "invalid sound scalar");
                continue;
            }
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                require(value.getAsString().isEmpty() || ID.matcher(value.getAsString()).matches(), path + "." + entry.getKey(), "invalid sound identifier");
            } else if (value.isJsonObject()) {
                JsonObject sound = value.getAsJsonObject();
                String key = str(sound, "sound", "");
                require(key.isEmpty() || ID.matcher(key).matches(), path + "." + entry.getKey(), "invalid sound identifier");
                require(num(sound, "volume", .65) >= 0 && num(sound, "volume", .65) <= 4, path, "volume requires 0..4");
                require(num(sound, "pitch", 1) >= .1 && num(sound, "pitch", 1) <= 4, path, "pitch requires 0.1..4");
            } else require(false, path + "." + entry.getKey(), "requires sound identifier or object");
        }
    }

    private static void finite(JsonElement value, String path, int depth) {
        require(depth <= 64, path, "JSON nesting exceeds 64");
        if (value.isJsonObject()) {
            for (var entry : value.getAsJsonObject().entrySet()) finite(entry.getValue(), path + "." + entry.getKey(), depth + 1);
        } else if (value.isJsonArray()) {
            for (var child : value.getAsJsonArray()) finite(child, path + "[]", depth + 1);
        } else if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber())
            require(Double.isFinite(value.getAsDouble()), path, "non-finite number");
    }

    private static JsonObject object(JsonElement value, String path) {
        require(value != null && value.isJsonObject(), path, "requires JSON object");
        return value.getAsJsonObject();
    }
    private static int exactInteger(JsonObject object, String key, int fallback, int minimum, int maximum, String path) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), path + "." + key, "requires integer");
        double amount = value.getAsDouble();
        require(amount >= minimum && amount <= maximum && amount == Math.rint(amount), path + "." + key,
                "requires integer " + minimum + ".." + maximum);
        return (int) amount;
    }
    private static void text(JsonObject object, String key, int maximum, String path) {
        JsonElement value = object.get(key);
        if (value == null) return;
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), path + "." + key, "requires a string");
        require(value.getAsString().length() <= maximum, path + "." + key, "exceeds " + maximum + " characters");
    }
    private static void numericStats(JsonObject object, String key, String path) {
        JsonElement value = object.get(key);
        if (value == null) return;
        JsonObject stats = object(value, path + "." + key);
        for (var entry : stats.entrySet()) {
            String field = path + "." + key + "." + entry.getKey();
            require(STAT_KEY.matcher(entry.getKey()).matches(), field, "invalid combat-platform stat key");
            require(entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber(), field, "requires a number");
        }
    }
    private static void id(String id, String path) { require(id.length() <= 96 && ID.matcher(id).matches(), path, "stable identifier requires at most 96 characters"); }
    private static void choice(String value, Set<String> choices, String path) { require(choices.contains(value), path, "unsupported value " + value); }
    private static void require(boolean valid, String path, String reason) {
        if (!valid) throw new IllegalArgumentException(path + ": " + reason);
    }
}
