"""Draw the 1.21.11 GUI sprites for hero states. Coordinates are on a 20-pixel grid."""
import argparse
from io import BytesIO
import json
from pathlib import Path

from PIL import Image, ImageColor, ImageDraw


PROJECT = Path(__file__).resolve().parents[1]
STATUSES = PROJECT / "src/main/resources/data/mobarena/mobarena/statuses"
SPRITES = PROJECT / "src/main/resources/assets/mobarena/textures/gui/sprites/status"

# Each stroke is a polyline. A closed silhouette begins with '*'.
GLYPHS = {
    "shed_stinger": "*2,15 7,9 8,12 10,11 8,15|*10,8 14,3 17,3 16,7 12,10 13,7",
    "claw": "2,14 6,7 5,12|7,16 11,6 10,12|12,15 17,4 15,11",
    "shield": "*4,4 10,2 16,4 15,12 10,17 5,12|7,6 10,5 13,6",
    "broken_shield": "9,3 3,5 4,12 8,16 8,11 10,10 8,8 10,6|13,3 17,5 16,12 11,17 12,11 11,9 14,7",
    "shield_step": "3,4 9,2 15,4 14,10 10,14 7,12|5,9 2,12 5,15|9,8 6,11",
    "shield_bow": "3,4 10,2 16,4 15,12 10,17 5,13|7,11 11,6 13,6 13,9 9,12 7,11",
    "bone": "3,13 3,16 6,17 7,14 14,7 17,6 16,3 13,3 12,6 6,12 3,13",
    "spike": "*3,16 9,11 14,3 13,9 17,5 14,12 9,16|6,13 3,11",
    "bow": "4,3 10,4 15,9 16,16 4,3|4,15 12,7 9,7 12,7 12,10",
    "quiver": "*4,11 9,9 14,14 10,18|9,10 14,4|12,11 17,5|13,5 16,3",
    "stride": "*4,11 8,12 9,6 13,7 12,13 15,13 16,15 12,16 5,14|2,7 6,7|3,4 8,4",
    "foot": "*5,5 10,4 11,11 16,13 16,15 6,15 4,13|4,17 15,17",
    "chain": "9,3 6,3 3,6 3,9 6,11 10,7|10,13 13,9 16,10 17,13 13,17 10,17 8,15|7,12 12,7",
    "lock": "*4,9 16,9 16,16 4,16|6,9 6,5 8,3 12,3 14,5 14,9",
    "arrow": "*3,14 5,16 13,8 14,11 17,3 9,5 12,6",
    "down": "*8,3 12,3 12,10 16,10 10,17 4,10 8,10",
    "up": "*8,16 12,16 12,9 16,9 10,2 4,9 8,9",
    "sword": "*5,13 13,4 17,2 16,7 7,15|3,10 10,17|2,17 6,13",
    "skull": "5,13 3,10 4,5 7,3 13,3 16,6 16,11 13,13 13,16 7,16 7,13 5,13|6,8 8,8|12,8 14,8|9,13 11,13",
    "crown": "3,6 7,9 10,3 13,9 17,6 15,14 5,14 3,6|5,17 15,17",
    "diamond": "10,2 16,10 10,17 4,10 10,2|10,5 10,13",
    "wing": "*3,15 5,9 8,6 17,2 15,7 11,9 15,8 12,12 8,13 10,14 5,16",
    "flame": "*5,16 3,12 5,8 7,10 10,2 13,8 15,7 16,12 13,16|8,14 10,9 12,14",
    "drop": "10,2 15,9 16,13 13,17 7,17 4,13 5,9 10,2|7,12 7,14 9,15",
    "wave": "2,10 5,7 8,10 11,10 14,7 17,10|3,14 6,12 9,14 12,14 15,12 17,14",
    "echo": "3,9 5,9 7,5 10,15 12,7 14,10 17,10|4,13 5,13",
    "bolt": "*10,2 16,2 11,8 15,8 6,18 8,11 4,11",
    "bars": "4,15 4,9|9,16 9,4|14,14 14,6",
    "eye": "2,10 6,6 12,5 17,9 14,13 8,14 2,10|8,9 10,7 12,9 11,12 9,12 8,9",
    "rift": "*14,2 12,8 14,8 6,18 8,12 6,12|4,7 5,5|15,14 17,11",
    "coin": "6,3 13,3 16,6 16,13 13,16 7,16 3,13 3,7 6,3|8,6 11,6 12,10 9,13 7,11",
    "target": "4,8 5,5 8,4|12,4 15,5 16,8|16,12 15,15 12,16|8,16 5,15 4,12|9,10 11,10",
    "block": "3,6 10,2 17,6 10,10 3,6 3,13 10,17 17,13 17,6|10,10 10,17",
    "moon": "*13,2 8,4 5,8 5,11 8,15 14,16 17,13 12,13 9,10 9,7",
    "heart": "*3,5 6,3 10,6 14,3 17,6 16,10 10,17 4,11",
    "hand": "3,10 6,12 6,6 8,6 8,10 9,3 11,4 11,10 13,5 15,6 14,11 16,8 17,10 15,15 12,17 7,17 3,12",
    "mask": "3,5 8,7 12,7 17,5 16,12 12,16 8,16 4,12 3,5|6,10 8,11|12,11 14,10",
    "tooth": "*3,5 7,7 8,15 10,10 13,14 16,5 11,8 8,7",
    "leaf": "3,16 6,7 11,4 17,3 16,10 11,14 3,16|4,15 13,7",
    "flower": "10,8 7,6 8,3 11,3 12,7 15,6 17,9 14,11 12,11 14,14 12,17 9,14 8,12 5,14 3,12 5,9 10,8",
    "hourglass": "4,3 16,3 14,6 9,10 15,15 16,17 4,17 5,14 10,10 5,6 4,3",
    "snow": "10,2 10,17|3,6 17,14|3,14 17,6|7,4 10,6 13,4|7,16 10,14 13,16",
    "frost_shard": "10,2 14,8 10,17 6,8 10,2|3,6 4,12 10,17 16,12 17,6|10,7 10,11",
    "crystal_ward": "3,5 10,2 17,5 16,12 10,17 4,12 3,5|*10,5 13,9 10,14 7,9",
    "fuse": "4,12 7,8 11,8 14,11 14,15 11,17 7,17 4,14 4,12|11,8 12,5 15,4|16,2 17,3",
    "ring": "4,10 5,5 10,3 15,5 16,10 14,15 9,17 5,14 4,10",
    "spark": "*10,2 12,8 17,10 12,12 10,17 8,12 3,10 8,8",
    "boot_down": "*4,4 9,4 10,9 14,10 14,12 5,12|4,15 9,18 14,15",
    "star": "3,12 6,6 10,9 14,4 17,8|7,15 11,13 14,15",
    "voice": "3,8 6,8 11,4 11,16 6,12 3,12 3,8|14,7 16,10 14,13",
    "sleep": "3,8 9,8 4,14 10,14|11,3 16,3 12,7 17,7",
    "loom": "4,16 4,11 6,6 10,3 14,6 16,11 16,16 12,14 10,17 7,14 4,16|7,9 8,10|12,10 13,9",
    "rod": "4,16 14,4|7,17 16,7|3,11 10,3",
    "totem": "7,3 12,3 13,8 10,10 6,8 7,3|3,7 3,11 7,13 9,17 11,17 13,13 16,11 16,7|8,6 11,6",
    "phase": "6,3 4,5 3,10 4,15 6,17|13,3 15,5 16,10 15,15 13,17|*6,11 10,6 13,9 9,14",
    "heartwood": "3,6 10,2 16,6 15,13 10,17 4,13 3,6|6,7 10,5 13,7 12,11 10,14 7,11 6,7|10,8 10,10",
    "oasis": "10,2 6,8 6,11 9,13 12,12 14,9 10,2|3,14 6,15 9,14 11,15 16,13|6,17 12,17",
    "blast": "*3,12 6,10 3,5 8,7 10,2 12,8 16,6 13,11 16,15 10,13 6,17 7,12|3,16 4,15|15,3 16,2",
    "bell": "7,5 9,3 11,3 13,5 14,10 16,13 4,13 6,10 7,5|8,16 11,16|3,4 2,8|16,4 17,8",
    "pierce": "3,8 4,5 8,3|13,16 16,13 17,10|*5,12 12,5 17,2 14,7 7,14|3,9 10,16|2,17 5,14",
    "cores": "10,2 14,6 10,9 6,6 10,2|6,10 9,14 6,17 2,14 6,10|14,10 17,14 14,17 11,14 14,10",
    "links": "3,5 8,4 8,8 6,10 3,9 3,5|12,11 17,10 17,14 14,17 12,15 12,11|6,7 13,13|10,3 15,3 15,7|4,13 4,16 9,16",
    "tent": "3,10 10,3 17,10 3,10|5,12 5,16 8,16 10,12 12,16 15,16 15,12",
    "borer": "4,3 3,10 6,15 9,16 7,11 9,7|15,3 17,9 14,14 11,16 13,11 11,7|8,3 12,3",
    "plague": "3,9 5,6 8,7 8,11 5,12 3,9|12,4 16,4 17,8 13,9 11,7 12,4|10,13 14,13 15,16 12,17 10,13|3,15 7,17|6,3 8,4",
    "duel": "4,3 15,15 16,17|15,3 4,15 3,17|2,10 9,17|10,17 17,10|4,3 8,5|15,3 11,5",
    "rebound": "3,7 13,7 16,10 16,14 13,16 7,16|3,7 7,3|3,7 7,11|12,3 16,4",
    "acid": "7,3 13,3|8,5 8,8 3,13 5,17 15,17 17,13 12,8 12,5|6,12 13,12|3,6 4,7|15,7 16,5",
    "frost_mix": "7,3 13,3|8,4 8,7 4,10 4,14 7,17 13,17 16,14 16,10 12,7 12,4|10,8 10,15|7,12 13,12",
    "nectar_mix": "6,3 14,3|8,5 8,7 5,10 4,14 8,17 12,17 16,14 15,10 12,7 12,5|*7,11 8,9 10,11 12,9 13,11 10,15|3,6 5,7",
    "split_coin": "10,3 5,4 3,10 6,16 9,17 8,12 10,9 7,7 10,3|13,4 17,7 17,12 12,16 13,11 12,7 13,4",
}

# A small secondary mark distinguishes a source or a mechanic sharing a silhouette.
MARKS = {"cut": "11,16 17,10", "plus": "14,11 14,17|11,14 17,14", "up": "11,15 14,12 17,15",
         "down": "11,12 14,15 17,12", "gem": "14,10 17,13 14,16 11,13 14,10",
         "spark": "14,10 14,16|11,13 17,13", "double": "11,13 16,11|12,16 17,14"}

DESIGNS = {
    "frenzy":"claw/up", "carapace":"shield/gem", "exhausted":"hourglass/down", "bone_notch":"spike",
    "skeleton_draw":"bow", "zombie_scent":"wave/cut", "zombie_march":"foot/plus", "dragon_grounded":"wing/down",
    "dragon_crack":"diamond/cut", "wither_blight":"skull/gem", "wither_eclipse":"moon/gem", "reef_spines":"spike/plus",
    "reef_steadfast":"wave/plus", "sculk_echo":"echo", "echo_stride":"echo/up", "skeleton_stride_040":"stride",
    "wither_chorus_050":"skull/double", "charged_fuse_060":"fuse", "wither_blue_mail_060":"shield/spark",
    "elder_fatigue_060":"eye/down", "zombified_piglin_grudge":"sword/gem", "zombified_piglin_march":"foot/double",
    "bee_spent":"spike/cut", "blaze_rods":"rod", "blaze_open":"flame/down", "piglin_brute_fury":"voice/up",
    "panda_prone":"foot/down", "enderman_offended_060":"rift", "enderman_cargo_060":"block",
    "mutant_zombie_frenzy_v6":"claw/double", "mutant_zombie_regeneration_v6":"heart/plus",
    "panda_tai_chi_v6":"moon/spark", "ravager_momentum_v6":"stride/up", "slime_gel_tenacity_v6":"drop/plus",
    "blaze_hot_v6":"flame/up", "charged_static_v6":"bolt/spark", "chicken_flock_v6":"wing/double",
    "chicken_quarry_v6":"target/up", "spider_ambush_v6":"tooth/gem",
    "dragon_crystal_ready_v6":"diamond/spark", "killer_rabbit_laceration_v6":"tooth/cut",
    "guardian_prism_sear_v6":"diamond/double", "horse_dismounted_v6":"foot/cut", "zombie_resilience_v6":"shield/up",
    "enderman_anchor_060":"moon/double", "enderman_court_060":"crown/gem", "piglin_trade_060":"coin/double",
    "piglin_wanted_060":"target/gem", "slow":"boot_down", "root":"lock", "tether":"chain", "grounded":"wing/cut",
    "stun":"star", "silence":"voice/cut", "disarm":"sword/cut", "suppression":"hand/down", "airborne":"up",
    "grab":"hand", "charm":"heart", "fear":"loom", "taunt":"voice", "sleep":"sleep", "blind":"eye/cut",
    "weaken":"down", "grievous":"heart/cut", "attack_slow":"arrow/down", "ignite":"flame", "poison":"drop/gem",
    "wither":"skull", "break_passive":"spark/cut", "armor_break":"broken_shield", "mr_break":"diamond/down",
    "resource_drain":"drop/down", "mark":"target", "haste":"wing", "attack_haste":"arrow/double",
    "lifesteal":"tooth/plus", "spellvamp":"drop/plus", "damage_boost":"sword/up", "exposed":"target/cut",
    "cc_immune":"chain/plus", "magic_immune":"diamond/plus", "invulnerable":"shield", "ethereal":"loom/spark",
    "renewal":"flower", "invisible":"eye", "camouflage":"leaf", "retreat_guard":"shield_step", "volley_guard":"shield_bow",
    "bee_stingless":"shed_stinger",
}

# Kept separately so the v8 author can generate only new status sprites without
# invoking the historical Pillager illustration author or replacing old glyphs.
V8_DESIGNS = {
    "skeleton_return_shot_v8":"arrow/up", "zombie_carrion_windup_v8":"skull/up",
    "creeper_burning_run_v8":"flame/double", "creeper_high_pressure_v8":"fuse/up",
    "chicken_jockey_v8_feather_rush":"wing/up", "ghast_ethereal_v8":"loom/gem",
    "guardian_focus_v8":"eye/spark", "ravager_momentum_v8":"voice/double",
    "ravager_projectile_guard_v8":"shield_bow/double", "silverfish_resource_drain_v8":"drop/cut",
    "skeleton_horse_rider_front_guard_v8":"shield_step/up", "skeleton_horse_rider_slow_immunity_v8":"foot/spark",
    "skeleton_horse_rider_fracture":"broken_shield/spark",
    "zombified_piglin_red_eye_guard_v8":"eye/plus", "zombified_piglin_revenge_lifesteal_v8":"tooth/up",
}
DESIGNS.update(V8_DESIGNS)
DESIGNS.update({
    "creeper_slow_immune_v10": "shield_step/spark",
    "cave_spider_stride_v9": "stride/cut",
    "cave_spider_web_stride_v9": "loom/double",
    "slime_bank_shot_knockback_v9": "drop/up",
    "drowned_surge_v13": "wave/up",
    "undying_totem_v18": "totem", "void_phase_v18": "phase", "creaking_heartwood_v18": "heartwood",
    "famine_regen_v18": "oasis", "creeper_aftershock_v18": "blast", "caravan_escort_v18": "bell",
    "duelist_focus_v18": "pierce",
    "evoker_undying_totem_v19": "totem/plus", "evoker_totem_grace_v19": "spark/plus",
    "magma_split_stasis_v19": "cores", "iron_golem_bond_v19": "links",
    "camel_caravan_shelter_v19": "tent", "endermite_gnaw_armor_v19": "borer",
    "zombie_plague_v19": "plague", "wither_skeleton_duel_v19": "duel",
    "breeze_wind_curtain_v19": "rebound", "witch_brew_acid_v19": "acid",
    "witch_brew_frost_v19": "frost_mix", "witch_brew_nectar_v19": "nectar_mix",
    "piglin_coin_shred_v19": "split_coin",
    "stray_frost_v19": "frost_shard", "dragon_perch_guard_v19": "crystal_ward",
    "zombie_rush": "claw/up", "cave_spider_fang": "tooth/gem", "stray_frost_step": "snow/double",
})

# Compact silhouettes survive the 12–20 px strip and overhead status display.
GLYPHS.update({
    "ice_spines": "2,7 7,10 10,3 13,10 18,7 14,15 10,17 6,15 2,7|10,9 10,15",
    "frost_core": "10,2 15,8 10,15 5,8 10,2|3,12 7,17 13,17 17,12|10,6 10,10",
    "wind_shard": "2,6 10,6 13,3|4,10 13,10 17,5|8,15 16,15 18,12",
    "spore": "2,11 4,6 8,3 12,3 16,6 18,11 2,11|8,11 7,16 13,16 12,11|6,8 8,7|12,6 13,7",
    "darts": "3,9 10,3 9,6|3,14 15,4 14,7|7,17 17,9 16,12",
    "ambush": "2,12 5,8 10,6 15,8 18,12 14,14 6,14 2,12|10,8 10,12|2,6 5,4|14,4 17,6",
    "crossfire": "3,6 8,6 10,9 12,6 17,6 17,10 13,10 11,16 9,16 7,10 3,10 3,6|10,2 10,5",
    "sandstep": "2,16 9,16 12,14 17,14|4,5 9,5 9,9 13,10 13,12 7,12 4,9 4,5|13,4 17,4",
    "prism_blade": "4,12 8,7 17,3 13,12 8,16 4,12|2,17 12,8|3,8 12,17",
    "effigy": "4,4 16,4 16,14 13,14 13,11 7,11 7,14 4,14 4,4|6,7 8,7|12,7 14,7|10,12 10,18",
    "chain_arc": "2,13 5,7 9,13 15,4|2,10 2,15 6,15|13,4 17,4 17,8",
    "storm_charge": "3,4 8,10 3,16|10,4 16,10 10,16|2,10 5,10",
    "bite": "3,4 7,6 6,13 10,8 14,13 13,6 17,4 16,12 12,16 8,16 4,12 3,4",
    "thunder_lord": "3,4 10,8 17,4 15,13 10,17 5,13 3,4|7,10 8,11|12,11 13,10|10,2 10,5",
})
SIX_DESIGNS = {
    "stray_blight_v20": "ice_spines", "stray_overcharge_v20": "frost_core", "stray_tempo_v20": "wind_shard",
    "bogged_ambush_as_v20": "ambush", "bogged_barrage_v20": "darts", "bogged_venom_v20": "spore",
    "parched_as_v20": "crossfire", "parched_strut_v20": "sandstep",
    "illusion_spear_v20": "prism_blade", "creeper_lurk_v20": "effigy",
    "volicreeper_rush_v20": "storm_charge", "volicreeper_stormform_v20": "thunder_lord",
    "volicreeper_storm_v20": "chain_arc", "volicreeper_wound_v20": "bite",
}
DESIGNS.update(SIX_DESIGNS)

# Engine V2 (0.23.0 A+ 52-Hero Refactor) distinct status silhouettes.
GLYPHS.update({
    "prism_brand": "*10,2 17,10 10,17 3,10|6,10 10,6 14,10 10,14 6,10",
    "furnace_over": "*4,16 3,9 7,3 13,3 17,9 16,16|7,13 10,7 13,13|6,16 14,16",
    "mortar_sight": "10,2 10,17|2,10 17,10|5,5 15,5 15,15 5,15 5,5",
    "burrow_helm": "3,14 5,8 10,5 15,8 17,14|2,16 18,16|7,11 13,11",
    "wall_wraith": "3,3 3,17|16,3 16,17|*6,10 10,5 14,10 10,15",
    "night_hunt": "3,15 9,10 16,4|5,6 11,4 16,9|12,15 17,12",
    "dark_fog": "3,6 8,4 13,6 17,4|2,11 7,9 13,11 18,9|4,16 10,14 16,16",
    "sand_drain": "3,4 17,4 12,10 17,16 3,16 8,10 3,4|10,6 10,14",
    "pollen_frenzy": "*10,3 13,7 17,7 14,11 16,16 10,13 4,16 6,11 3,7 7,7",
    "dismount_boot": "4,4 8,4 8,12 16,13 16,16 4,16 4,4|12,5 17,10|17,5 12,10",
    "pick_fatigue": "4,5 10,3 16,5|10,3 10,17|5,13 15,13",
    "gold_apple": "*6,6 10,4 14,6 16,11 13,16 7,16 4,11|10,4 12,2|8,9 12,9",
    "burn_decay": "4,16 6,9 9,12 12,4 15,10 17,16|3,17 17,17|8,6 10,8",
    "boar_frenzy": "3,13 5,6 10,8 15,6 17,13|6,15 10,12 14,15|7,4 9,6|13,4 11,6",
    "undying_rage": "*10,2 15,6 14,14 10,17 6,14 5,6|10,5 10,13|7,9 13,9",
    "axe_bleed": "*5,4 14,4 16,8 12,11 6,9|10,10 10,17|14,13 15,16",
    "blood_fury": "*3,10 8,4 10,8 12,4 17,10 12,16 10,12 8,16",
    "revenge_fist": "*5,6 15,6 16,13 12,17 7,17 4,13|7,9 7,12|10,9 10,12|13,9 13,12",
    "emerald_forge": "*10,2 16,7 14,16 6,16 4,7|10,5 13,9 10,13 7,9 10,5",
    "pollen_stack": "*10,3 15,6 15,13 10,16 5,13 5,6|10,7 10,13|7,10 13,10",
    "crimson_wing": "3,15 8,5 10,9 12,5 17,15|5,11 10,16 15,11",
    "tusk_bleed": "4,5 7,14 10,17|16,5 13,14 10,17|10,4 10,11",
    "crimson_curse": "*10,3 14,8 17,10 14,12 10,17 6,12 3,10 6,8|10,7 10,13",
})
V23_DESIGNS = {
    "guardian_prism_brand_v23": "prism_brand",
    "blaze_overheat_v23": "furnace_over",
    "ghast_artillery_v23": "mortar_sight",
    "silverfish_burrowed_v23": "burrow_helm",
    "vex_wall_phase_v23": "wall_wraith",
    "phantom_blood_mark_v23": "night_hunt",
    "nightfall_nearsight_v23": "dark_fog",
    "husk_drain_grievous_v23": "sand_drain",
    "bee_berserk_v23": "pollen_frenzy",
    "bee_pollen_stacks_v23": "pollen_stack",
    "jockey_dismounted_v23": "dismount_boot",
    "elder_mining_fatigue_v23": "pick_fatigue",
    "villager_bailout_v23": "gold_apple",
    "villager_bailout_burn_v23": "burn_decay",
    "zoglin_frenzy_v23": "boar_frenzy",
    "zoglin_undying_v23": "undying_rage",
    "zoglin_bleed_v23": "tusk_bleed",
    "zoglin_crimson_curse_v23": "crimson_curse",
    "vindicator_bleed_v23": "axe_bleed",
    "vindicator_blood_fury_v23": "blood_fury",
    "vex_crimson_frenzy_v24": "crimson_wing",
    "mutant_revenge_v23": "revenge_fist",
    "villager_masterwork_v23": "emerald_forge",
}
DESIGNS.update(V23_DESIGNS)


def mix(a, b, factor):
    return tuple(round(x + (y - x) * factor) for x, y in zip(a, b))


def strokes(draw, shape, color, offset=0, width=2):
    for line in shape.split("|"):
        solid = line.startswith("*")
        points = [tuple(int(v) + offset for v in p.split(",")) for p in line.lstrip("*").split()]
        if solid:
            draw.polygon(points, fill=color)
        else:
            draw.line(points, fill=color, width=width)


def draw_sprite(shape, tint):
    canvas = Image.new("RGBA", (20, 20))
    draw = ImageDraw.Draw(canvas)
    dark = mix(tint, (6, 13, 23), .82)
    light = mix(tint, (255, 250, 235), .34)
    draw.rounded_rectangle((0, 0, 19, 19), radius=3, fill=dark, outline=mix(tint, dark, .60))
    main, _, mark = shape.partition("/")
    strokes(draw, GLYPHS[main], (11, 16, 23), 1, 3)
    strokes(draw, GLYPHS[main], light)
    if mark:
        strokes(draw, MARKS[mark], dark, 0, 4)
        strokes(draw, MARKS[mark], mix(tint, (255, 202, 111), .45))
    return canvas


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    # These five high-resolution status illustrations have their own pinned
    # original-board author. Keep the historical glyph recipe unchanged.
    from v7_pillager_status_icons import STATUSES as PILLAGER_STATUSES, apply as pillager_icons
    pillager_icons(check=args.check, bind=args.check)
    custom_sprites = set(PILLAGER_STATUSES) | {"gear_cleaver"}
    palette = {path.stem: json.loads(path.read_text(encoding="utf-8"))["color"]
               for path in STATUSES.glob("*.json") if path.stem not in custom_sprites}
    palette.update(retreat_guard="#87cbf3", volley_guard="#86d8dc")
    missing = set(palette) - set(DESIGNS)
    if missing:
        raise ValueError(f"Status catalogue lacks glyph designs: {missing}")
    if not args.check:
        SPRITES.mkdir(parents=True, exist_ok=True)
    images = set()
    # Historical glyph definitions remain available when a v8 kit removes a
    # status. Only statuses in the current catalog (plus native HUD guards)
    # produce sprites; obsolete definitions do not block the new catalog.
    for key in palette:
        design = DESIGNS[key]
        sprite = draw_sprite(design, ImageColor.getrgb(palette[key]))
        if sprite.tobytes() in images:
            raise ValueError("Duplicate status sprite: " + key)
        images.add(sprite.tobytes())
        output = SPRITES / (key + ".png")
        data = BytesIO()
        sprite.save(data, format="PNG")
        if not output.is_file() or output.read_bytes() != data.getvalue():
            if args.check:
                raise ValueError(f"Missing or stale status icon: {key}")
            output.write_bytes(data.getvalue())
    print(f"{len(palette)} current glyphs and {len(PILLAGER_STATUSES)} distinct 256px Pillager status icons verified")
