"""De-duplicate repetitive cast shapes and ranges across Roster Pages 1-2.

Keeps all confirmed hero rules intact (Bee R, Creeper Q/R orthogonal +,
Charged Creeper Q/R diagonal X, Mutant Zombie R 3-hop, Cave Spider W on own webs,
Enderman stealth/decoy, Ender Dragon dual forms, Elder Guardian W 5x5 wall,
Guardian R 3-bounce prism, Killer Rabbit R execute + E retreat, Panda Q roll).
"""


def apply(catalog):
    heroes = catalog["professions"]

    # 1. Bee Q (金粉甘霖): Differentiate from E (ground circle) -> 7.5-block 65° forward pollen fan.
    bee_q = heroes["bee"]["skills"]["dust"]
    bee_q["input"] = "aimed"
    bee_q["area"] = {
        "shape": "cone", "anchor": "fixed", "length": 7.5, "radius": 1.0, "angle": 65,
        "originHeight": 0.6, "delay": 0, "duration": 1, "every": 1, "hit": "once",
        "outline": "#FFD447",
    }

    # 2. Cave Spider Q (淬毒噬咬): Differentiate from self-sphere AoE -> 3.4-block 75° forward venom fang bite.
    cs_q = heroes["cave_spider"]["skills"]["pinch"]
    cs_q["input"] = "aimed"
    cs_q["area"] = {
        "shape": "cone", "anchor": "fixed", "length": 3.4, "radius": 1.0, "angle": 75,
        "originHeight": 0.45, "delay": 0, "duration": 1, "every": 1, "hit": "once",
        "outline": "#3CFF4F",
    }

    # 3. Drowned Q (深海掷锚): Differentiate from remote ground circles -> 10.5x1.8 linear harpoon/anchor throw
    #    pulling enemies toward Drowned, tethering them, and spawning the 4s tide zone.
    drowned_q = heroes["drowned"]["skills"]["tines"]
    drowned_q["input"] = "aimed"
    drowned_q["area"] = {
        "shape": "line", "anchor": "fixed", "length": 10.5, "width": 1.8, "radius": 0.9,
        "originHeight": 0.55, "delay": 5, "duration": 6, "every": 1, "hit": "once",
        "outline": "#1CE8FF",
    }

    # 4. Elder Guardian Q (深渊死光): Differentiate from Guardian's single-target lock laser ->
    #    12x2.0 piercing frontal abyssal suppression beam hitting everyone along the line.
    eg_q = heroes["elder_guardian"]["skills"]["ray"]
    eg_q["input"] = "aimed"
    eg_q.pop("requireInitialTarget", None)
    eg_q.pop("targetRange", None)
    eg_q["area"] = {
        "shape": "line", "anchor": "fixed", "length": 12, "width": 2.0, "radius": 1.0,
        "originHeight": 0.95, "delay": 10, "duration": 41, "every": 10, "hit": "repeat",
        "outline": "#FF6B2B",
    }

    # 5. Ender Dragon Q1 (终界龙息): Differentiate from static ground circles ->
    #    11-block 50° sweeping aerial dragon-breath cone.
    ed_q = heroes["ender_dragon"]["skills"]["breath"]
    ed_q["input"] = "aimed"
    ed_q["area"] = {
        "shape": "cone", "anchor": "fixed", "length": 11, "radius": 1.0, "angle": 50,
        "originHeight": 1.15, "delay": 4, "duration": 40, "every": 10, "hit": "repeat",
        "outline": "#D946FF",
    }

    # 6. Iron Golem Q (破空重拳): Differentiate from 5 short forward cones ->
    #    5.5x2.0 linear seismic earth-shattering shockwave knockup (silver-gray steel palette).
    ig_q = heroes["iron_golem"]["skills"]["uppercut"]
    ig_q["input"] = "aimed"
    ig_q["area"] = {
        "shape": "line", "anchor": "fixed", "length": 5.5, "width": 2.0, "radius": 1.0,
        "originHeight": 0.5, "delay": 6, "duration": 7, "every": 1, "hit": "once",
        "outline": "#CBD6E0",
    }
    for sid in ("repair", "watch"):
        if "area" in heroes["iron_golem"]["skills"].get(sid, {}):
            heroes["iron_golem"]["skills"][sid]["area"]["outline"] = "#CBD6E0"

    # 7. Magma Cube Q (玄武重砸): Instant cast (no charge) + secondary same-range shockwave on hit enemies!
    mc_q = heroes["magma_cube"]["skills"]["splash"]
    mc_q["input"] = "aimed"
    mc_q.pop("charge", None)
    mc_q["echoOnHit"] = True
    mc_q["area"] = {
        "shape": "ellipse", "anchor": "fixed", "length": 5.2, "width": 3.0, "radius": 1.5,
        "originHeight": 0.35, "delay": 0, "duration": 1, "every": 1, "hit": "once",
        "outline": "#FF5E14",
    }

    # 8. Mutant Zombie: Unarmed (no held weapon in slot 1!), darker decayed olive-ochre palette,
    #    R 3-hop chain jump comfortably paced & auto-aimed!
    heroes["mutant_zombie"].setdefault("weapon", {})["unarmed"] = True
    mz_q = heroes["mutant_zombie"]["skills"]["lunge"]
    mz_q["input"] = "aimed"
    mz_q["area"] = {
        "shape": "box", "anchor": "fixed", "length": 4.5, "width": 2.8, "radius": 1.4,
        "originHeight": 0.6, "delay": 0, "duration": 1, "every": 1, "hit": "once",
        "outline": "#5D6E3A",
    }
    for sid in ("rend", "carrion"):
        if "area" in heroes["mutant_zombie"]["skills"].get(sid, {}):
            heroes["mutant_zombie"]["skills"][sid]["area"]["outline"] = "#665A3D"
    mz_r_v9 = heroes["mutant_zombie"]["skills"]["carrion"].get("v9", {}).get("jumpChain")
    if isinstance(mz_r_v9, dict):
        mz_r_v9["landingPauseTicks"] = 8

    # --- Additional Hero Mechanic & Feel Upgrades ---

    # Bee R: Remove bee_stingless ("失针") self-debuff completely.
    bee_r = heroes["bee"]["skills"]["sting"]
    bee_r["effects"] = [
        e for e in bee_r.get("effects", [])
        if not (e.get("type") == "buff" and e.get("key") == "bee_stingless")
    ]

    # Blaze Q: 3 charges unlocked only at max rank (1/1/2/2/3) + live caster origin -> initial target endpoint.
    blaze_q = heroes["blaze"]["skills"]["salvo"]
    blaze_q["charges"] = {"max": 3, "maxByRank": [1, 1, 2, 2, 3], "rechargeSeconds": 6}
    blaze_q["area"]["trackOriginToEnd"] = True

    # Cave Spider W: Double speed-boost duration (24 -> 48 ticks = 2.4s).
    cs_w = heroes["cave_spider"]["skills"]["burrow"]
    for e in cs_w.get("effects", []):
        if e.get("key") == "cave_spider_stride_v9":
            e["duration"] = 48

    # Charged Creeper Q & Creeper Q: Ground circle follows caster while charging / winding up.
    heroes["charged_creeper"]["skills"]["spark"]["area"]["anchor"] = "follow"
    heroes["creeper"]["skills"]["spark"]["area"]["anchor"] = "follow"

    # Drowned E: Double the spawned tide zone radius (2.5 -> 5.0).
    heroes["drowned"]["skills"]["shore"]["linkedAreaScale"] = 2.0

    # Drowned W: Extend dash distance inside water/tide zone to 7 blocks (5 -> 7).
    heroes["drowned"]["skills"]["riptide"]["travel"]["waterDistance"] = 7

    # Elder Guardian W: Wall blocks changed to stone_brick_wall (with glowing blue cracks & caster free pass-through!).
    eg_w = heroes["elder_guardian"]["skills"]["reef"]
    for e in eg_w.get("effects", []):
        if e.get("type") == "terrain":
            e["key"] = "stone_brick_wall"

    # Ghast MOBA Rework (Passive + Q + W): replace awkward bat-back mechanic with crisp MOBA artillery mage kit!
    ghast_skills = heroes["ghast"]["skills"]
    # Passive (return_to_sender -> 冥泣余烬): skill hits shred magic resist & refund mana!
    ghast_p = ghast_skills["return_to_sender"]
    ghast_p["trigger"] = "offensive_hit"
    ghast_p["cooldownSeconds"] = 3
    ghast_p["effects"] = [
        {"type": "buff", "target": "enemy", "key": "mr_break", "amount": 14, "duration": 60},
        {"type": "buff", "target": "enemy", "key": "ignite", "amount": 14, "duration": 40, "apRatio": 0.12},
        {"type": "resource", "target": "self", "amount": 10},
    ]
    # Q (tear -> 冥火泣弹): fast non-deflectable explosive Nether Fireball!
    ghast_q = ghast_skills["tear"]
    for e in ghast_q.get("effects", []):
        if e.get("type") == "object" and isinstance(e.get("object"), dict):
            e["object"]["deflectable"] = False
            e["object"]["speed"] = 0.95
            e["object"]["hitResourceMinRange"] = 8
            e["object"]["statuses"] = [{"scope": "hit", "key": "ignite", "strength": 12, "duration": 40}]
    # W (feint -> 哀嚎魂阵): ground-targeted spectral soul-fire mortar slowing & blinding enemies!
    ghast_w = ghast_skills["feint"]
    ghast_w["input"] = "ground"
    ghast_w["area"] = {
        "shape": "sphere", "anchor": "ground", "range": 18, "radius": 3.0,
        "delay": 9, "duration": 10, "every": 1, "hit": "once", "outline": "#78E6FF",
    }
    ghast_w["effects"] = [
        {"type": "damage", "target": "enemy", "key": "magic", "amount": 68, "perRank": 19, "apRatio": 0.55},
        {"type": "buff", "target": "enemy", "key": "slow", "amount": 0.4, "duration": 32},
        {"type": "buff", "target": "enemy", "key": "blind", "amount": 0, "duration": 24},
    ]
    # R (salvo): also non-deflectable!
    ghast_r = ghast_skills["salvo"]
    for e in ghast_r.get("effects", []):
        if e.get("type") == "object" and isinstance(e.get("object"), dict):
            e["object"]["deflectable"] = False
            e["object"]["speed"] = 0.92

    # Panda Q/W/E: high-contrast Black & White Tai Chi outlines!
    for sid in ("roll", "sneeze", "nap"):
        if "area" in heroes["panda"]["skills"].get(sid, {}):
            heroes["panda"]["skills"][sid]["area"]["outline"] = "#F2F5FA"

    return catalog
