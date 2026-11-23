"""Compositions for the expanded roster. The central item and movement cues both describe its skill."""
# Light, shadow and secondary accents derived from each mob's block/material palette.
THEMES = {
    "stray": ("packed_ice", "B4E6EF", "6C8D9C", "F6E8AF"),
    "wither_skeleton": ("polished_basalt_side", "B5A6CE", "6A6684", "A3DDD2"),
    "drowned": ("dark_prismarine", "85D8B6", "517C78", "FAD784"),
    "zombified_piglin": ("mossy_cobblestone", "C7A087", "966F69", "F3D25E"),
    "spider": ("black_wool", "BA9B94", "655964", "F76B66"),
    "cave_spider": ("warped_wart_block", "78C6BC", "447375", "E6CE73"),
    "silverfish": ("stone_bricks", "C9C4B9", "737C77", "D9AE74"),
    "bee": ("honeycomb_block", "FAD468", "A67843", "B4EBE3"),
    "magma_cube": ("magma", "F9A15D", "9B5150", "FFE98A"),
    "blaze": ("gilded_blackstone", "F2B76B", "997044", "FFF39B"),
    "guardian": ("prismarine", "84CFB7", "557F81", "FFB56E"),
    "piglin_brute": ("polished_blackstone_bricks", "E3AC6C", "9F775F", "FFE3A0"),
    "phantom": ("blue_terracotta", "95A8DB", "5D628B", "B7F492"),
    "iron_golem": ("iron_block", "D5D3BF", "879281", "F19078"),
    "panda": ("stripped_bamboo_block", "DADCD2", "748475", "B3DF79"),
    "enderman": ("obsidian", "BC98FA", "77619B", "F6A1EF"),
    "piglin": ("raw_gold_block", "F0B87F", "AC8163", "FBE576"),
    "ghast": ("soul_soil", "DFDDDC", "838694", "FFA167"),
    "slime": ("slime_block", "A1E18D", "638F71", "E5F9AB"),
}

# Each recipe pairs one vanilla texture (or a face of a vanilla texture) with the
# silhouette of the action. A resolved recipe is mandatory for every skill ID.
RECIPES = {
    "stray": {
        "rime": ("snowflake", "snowball"), "fletch": ("flight", "arrow"),
        "iceblind": ("brick", "@packed_ice"), "snowshoe": ("bounce", "leather_boots"),
        "thaw": ("rim", "powder_snow_bucket")},
    "wither_skeleton": {
        "soot": ("smoke", "charcoal"), "edge": ("sweep", "stone_sword"),
        "sidestep": ("rewind", "bone"), "scabbard": ("blast", "netherite_scrap"),
        "sentence": ("drop", "stone_sword")},
    "drowned": {
        "shoal": ("pool", "nautilus_shell"), "tines": ("drop", "trident"),
        "riptide": ("spiral", "trident"), "shore": ("wave", "heart_of_the_sea"),
        "surge": ("chain", "prismarine_crystals")},
    "zombified_piglin": {
        "feud": ("eye", "rotten_flesh"), "sword": ("sweep", "golden_sword"),
        "rally": ("horn", "gold_nugget"), "drag": ("hook", "golden_sword"),
        "warrant": ("march", "rotten_flesh")},
    "spider": {
        "feet": ("climb", "spider_eye"), "pounce": ("drop", "spider_eye"),
        "spool": ("hook", "string"), "molt": ("rewind", "string"),
        "snare": ("cross", "@cobweb")},
    "cave_spider": {
        "poison": ("drip", "fermented_spider_eye"), "pinch": ("jaws", "spider_eye"),
        "burrow": ("tunnel", "string"), "sac": ("trap", "fermented_spider_eye"),
        "mine": ("rim", "@cobweb")},
    "silverfish": {
        "hide": ("brick", "@stone_bricks"), "gnaw": ("jaws", "flint"),
        "sidetrack": ("rewind", "clay_ball"), "masonry": ("hook", "@cracked_stone_bricks"),
        "fault": ("zigzag", "flint")},
    "bee": {
        "nectar": ("drip", "honey_bottle"), "dust": ("swarm", "honeycomb"),
        "wingbeat": ("wings", "feather"), "flower": ("pool", "@dandelion"),
        "sting": ("flight", "honeycomb")},
    "magma_cube": {
        "hearth": ("stack", "@magma"), "splash": ("blast", "magma_cream"),
        "spring": ("bounce", "magma_cream"), "vent": ("zigzag", "fire_charge"),
        "caldera": ("rim", "blaze_powder")},
    "blaze": {
        "cage": ("orbit", "blaze_rod"), "salvo": ("volley", "fire_charge"),
        "updraft": ("climb", "blaze_powder"), "stoke": ("shield", "blaze_rod"),
        "furnace": ("fan", "blaze_powder")},
    "guardian": {
        "quill": ("thorn", "prismarine_shard"), "thread": ("ray", "prismarine_crystals"),
        "flick": ("rewind", "cod"), "scale": ("blast", "turtle_scute"),
        "prism": ("prism", "heart_of_the_sea")},
    "piglin_brute": {
        "breach": ("split", "golden_axe"), "axe": ("sweep", "golden_axe"),
        "stamp": ("cross", "golden_boots"), "stride": ("march", "golden_boots"),
        "fervor": ("horn", "golden_axe")},
    "phantom": {
        "nightfall": ("moon", "phantom_membrane"), "climb": ("climb", "phantom_membrane"),
        "dive": ("drop", "feather"), "bank": ("rewind", "phantom_membrane"),
        "flyby": ("zigzag", "phantom_membrane")},
    "iron_golem": {
        "cracks": ("split", "iron_ingot"), "uppercut": ("climb", "iron_ingot"),
        "poppy": ("shield", "@poppy"), "repair": ("stitch", "iron_nugget"),
        "watch": ("pool", "iron_ingot")},
    "panda": {
        "belly": ("shield", "bamboo"), "roll": ("spiral", "bamboo"),
        "nap": ("moon", "@white_wool"), "sneeze": ("fan", "slime_ball"),
        "grove": ("rim", "bamboo")},
    "enderman": {
        "gaze": ("eye", "ender_eye"), "ambush": ("rewind", "ender_pearl"),
        "borrow": ("brick", "@end_stone"), "hurl": ("flight", "@end_stone"),
        "afterimage": ("trail", "ender_pearl"), "return_image": ("hook", "ender_pearl"),
        "court": ("rim", "ender_eye"), "frenzy_step": ("split", "ender_eye")},
    "piglin": {
        "nugget": ("coin", "gold_nugget"), "bolt": ("flight", "crossbow_pulling_2"),
        "barter": ("orbit", "gold_ingot"), "warrant": ("eye", "gold_nugget"),
        "payout": ("volley", "spectral_arrow"), "bargain_bolt": ("thorn", "spectral_arrow"),
        "bargain_ward": ("shield", "potion"), "bargain_pearl": ("tunnel", "ender_pearl")},
    "ghast": {
        "return_to_sender": ("rewind", "fire_charge"), "tear": ("drip", "ghast_tear"),
        "feint": ("smoke", "gunpowder"), "updraft": ("climb", "white_dye"),
        "salvo": ("volley", "fire_charge")},
    "slime": {
        "molt": ("split", "slime_ball"), "bank_shot": ("zigzag", "slime_ball"),
        "body_slam": ("drop", "slime_ball"), "springboard": ("bounce", "@slime_block"),
        "quiver": ("wave", "slime_ball")},
}

# Lines are deliberately stepped to preserve their shape at item-bar resolution.
# Layout: sprite bounding box, back-lit middle strokes, hot leading marks.
CUES = {
    "snowflake": ((8,9,17,16), ["6,5 15,14 26,25","5,26 16,15 26,5","3,15 28,15"], ["7,9 7,5 11,5","22,25 27,25 27,21"]),
    "flight": ((11,3,18,19), ["3,26 11,20 17,16","4,20 9,17 11,16"], ["5,27 14,23","3,14 7,12"]),
    "brick": ((7,6,19,16), ["3,12 15,6 28,10 17,17 3,12","3,13 3,22 16,28 28,20 28,10","16,17 16,28"], ["5,24 13,28","23,22 28,19"]),
    "bounce": ((14,3,14,15), ["3,10 7,18 12,24 17,17 23,8","4,26 12,28 20,25"], ["12,25 16,26","5,17 8,19"]),
    "rim": ((10,7,13,12), ["3,17 8,12 18,10 26,13 29,18 26,23 15,26 6,22 3,17","8,17 14,14 23,15 24,18 17,20 9,19 8,17"], ["7,22 15,25 23,23","22,12 25,13"]),
    "smoke": ((4,16,14,12), ["12,21 20,20 23,16 18,13 15,9 19,5","18,24 25,22 28,18"], ["21,12 24,12 25,9","12,13 9,10"]),
    "sweep": ((7,6,19,19), ["3,20 7,12 15,6 24,4","7,26 17,25 25,17 28,9"], ["14,26 21,22 25,17","6,10 10,7"]),
    "rewind": ((14,4,14,17), ["25,24 18,26 9,23 5,18 5,12 9,8","5,12 4,7 10,7"], ["12,21 17,23 23,22"]),
    "blast": ((10,8,14,14), ["3,9 10,13","3,20 10,18","8,27 13,22","17,29 18,23","25,25 21,19","29,16 23,15","25,5 21,10"], ["2,25 4,23","25,9 28,6"]),
    "drop": ((7,2,17,18), ["9,2 12,8","4,5 9,13","12,12 21,24","11,24 17,22 25,22 29,25 22,28 14,27 11,24"], ["22,18 22,22 18,21","24,27 28,25"]),
    "pool": ((10,4,14,15), ["3,21 9,15 19,14 28,19 25,24 15,27 6,24 3,21","7,21 15,18 22,20"], ["10,25 16,26 23,24","24,16 27,18"]),
    "spiral": ((11,10,12,12), ["2,15 4,9 12,5 21,6 27,13 28,20 22,26 13,27 7,23 6,18 10,13 17,11 22,14"], ["7,9 13,6","22,25 27,20"]),
    "wave": ((4,12,14,14), ["3,17 8,12 13,13 17,17 23,17 28,11","4,24 11,20 15,22 21,25 26,21"], ["17,12 21,10 25,11 28,7"]),
    "chain": ((2,17,12,12), ["5,23 14,16 11,14 22,9 19,7 27,4"], ["13,20 21,15 18,13 25,10"]),
    "eye": ((11,11,11,11), ["2,16 8,10 15,7 21,8 29,15","3,18 8,22 16,25 23,22 28,17"], ["4,15 8,12","19,8 24,11"]),
    "horn": ((8,8,16,17), ["2,13 6,10 5,16","24,11 27,9 29,12","23,6 27,4","4,23 7,25"], ["6,6 10,9","25,18 29,19"]),
    "hook": ((2,16,14,13), ["8,22 11,16 19,17 25,13 26,7 23,4 18,5 17,9"], ["18,7 17,10 21,9","17,19 22,18"]),
    "march": ((11,5,17,17), ["2,23 5,22 8,23","6,27 11,26 13,27","9,18 13,17 14,18","19,24 24,23"], ["3,18 6,17","14,27 18,26"]),
    "climb": ((8,7,16,17), ["4,26 7,24 8,20","18,29 22,22 23,15","23,13 25,8 24,4"], ["19,9 24,4 28,8","5,18 9,15"]),
    "jaws": ((8,9,15,15), ["3,12 9,7 15,10 11,12","28,15 24,22 19,25 15,22","5,24 8,21"], ["8,8 13,10","21,24 25,20"]),
    "tunnel": ((14,8,13,14), ["3,20 6,10 12,6 20,7 24,12","5,24 13,27 22,25","8,19 10,14 14,12"], ["3,17 6,12","18,27 24,24"]),
    "drip": ((8,3,17,19), ["5,15 7,19","13,22 12,26 14,28 17,26 15,22","22,20 23,24"], ["23,25 26,24","4,23 6,22"]),
    "trap": ((7,8,17,16), ["4,4 6,10 10,13","26,4 23,9 21,12","4,26 10,23 13,24","28,24 23,22"], ["4,5 6,9","25,6 24,9"]),
    "swarm": ((9,9,14,15), ["3,12 8,9","19,5 23,5","25,13 29,12","4,22 9,20","21,25 27,24"], ["4,7 5,7","24,20 26,19","13,27 15,26"]),
    "wings": ((12,12,12,13), ["3,8 9,11 14,17 8,15 4,12 3,8","28,6 23,9 17,17 23,14 27,10 28,6"], ["5,8 11,12","23,10 27,7"]),
    "stack": ((8,6,16,17), ["4,15 15,18 27,14","4,20 15,23 27,19","5,24 16,28 27,24"], ["16,26 24,24","5,18 9,19"]),
    "zigzag": ((4,17,14,13), ["4,25 14,17 11,12 19,13 23,7 28,4"], ["15,22 20,20 19,17 26,12"]),
    "orbit": ((9,8,15,16), ["3,16 9,9 20,6 28,9 26,14 18,19 7,24 4,22 3,16","8,7 15,5"], ["6,21 13,20","24,10 27,9"]),
    "volley": ((12,4,15,15), ["2,24 10,18 16,14","6,27 14,21 20,18","2,17 9,12 12,11"], ["17,25 22,21","6,12 12,8"]),
    "shield": ((10,8,13,13), ["5,8 10,9 16,5 22,9 27,8 26,17 23,23 16,28 9,23 6,17 5,8"], ["9,19 12,23 16,26"]),
    "fan": ((2,16,14,13), ["7,23 15,11 23,4","9,23 17,16 28,9","11,24 19,21 29,18"], ["22,6 26,3","23,12 28,10"]),
    "thorn": ((9,9,14,15), ["3,17 9,13 7,6 14,10 18,3 20,11 27,8 25,16 29,20 23,21 22,28 15,23 10,27 9,20 3,17"], ["7,8 12,11","20,25 22,22"]),
    "ray": ((2,15,14,14), ["6,24 14,17 21,13 28,5"], ["14,22 23,16","21,9 25,7"]),
    "prism": ((10,10,11,12), ["2,19 12,6 18,3 28,14 18,23 12,28 2,19","12,6 16,15 28,14"], ["8,24 12,27 18,22"]),
    "split": ((8,7,15,17), ["5,8 12,6 15,11 12,15 15,17 11,25 5,21","24,5 19,12 22,15 18,25 26,20"], ["14,19 12,24","22,9 25,6"]),
    "moon": ((10,12,13,11), ["21,3 14,4 8,9 6,17 9,23 16,27 23,25 27,20 19,20 14,16 15,9 21,3"], ["7,16 8,21","24,7 26,7"]),
    "stitch": ((11,10,15,14), ["4,6 11,10 8,14 14,17 11,21 17,26","5,12 10,13","10,20 15,21"], ["20,5 23,9","24,9 27,9"]),
    "trail": ((14,5,14,15), ["3,24 7,19 12,20 8,25 3,24","7,19 11,14 17,15 13,20 7,19"], ["4,27 11,26","13,23 18,21"]),
    "coin": ((8,8,16,15), ["5,12 10,7 21,7 26,12 26,22 19,26 9,24 5,20 5,12","5,17 12,20 20,20 26,16"], ["11,23 18,24 23,21"]),
    "cross": ((10,10,13,13), ["13,4 18,4 18,12 27,12 27,17 19,17 19,27 13,27 13,18 4,18 4,13 13,13 13,4"], ["5,14 10,14","18,23 18,26"]),
}


def paint(artist, recipe):
    cue, item = recipe
    box, back, accents = CUES[cue]
    for stroke in back:
        artist.stroke(stroke, "main", 2, True)
    for stroke in accents:
        artist.stroke(stroke, "hot", 2)
    path = "block/" + item[1:] if item.startswith("@") else "item/" + item
    # Keep iconic material colors. Crop animated block textures to a single frame.
    image = artist.source(path)
    crop = (0, 0, image.width, image.width) if image.height > image.width * 2 else None
    artist.sprite(path, box, crop=crop)
