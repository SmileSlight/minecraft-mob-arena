"""Species-specific cast silhouettes; these cosmetic meshes never define collision."""
import math


DEFAULT_BINDINGS = {
    "skeleton": {"shaft": "boomerang", "shove": "bone_kick", "draw": "bone_draw", "palisade": "palisade"},
    "zombie": {"lunge": "zombie_gate", "rend": "zombie_hands", "ironhide": "zombie_horde", "carrion": "zombie_tide"},
    "creeper": {"spark": "creeper_powder", "leap": "creeper_jet", "defuse": "creeper_pressure", "overload": "creeper_cross"},
    "ender_dragon": {"breath": "dragon_breath", "landed_jaws": "dragon_jaw", "sweep": "dragon_wing", "seam": "dragon_nest", "glide": "dragon_crystal", "cloud": "dragon_rift"},
    "wither": {"skull": "wither_skull", "chorus_skull": "wither_triskull", "brand": "wither_soul", "ward": "wither_casket", "chorus_break": "wither_breakcrown", "storm": "wither_chorus"},
    "elder_guardian": {"ray": "elder_eye", "reef": "elder_temple", "warding_tide": "elder_spines", "sanctum": "elder_tide"},
    "warden": {"tap": "sculk_ribs", "listen": "sculk_ear", "pursue": "sculk_lash", "sonic": "sculk_sonic"},
    "stray": {"fletch": "stray_frostarrow", "iceblind": "stray_mirror", "snowshoe": "stray_snowstep", "thaw": "stray_frosttombs"},
    "wither_skeleton": {"edge": "wsk_edge", "sidestep": "wsk_guard", "scabbard": "wsk_sheath", "sentence": "wsk_execution"},
    "drowned": {"tines": "drowned_anchor", "riptide": "drowned_riptide", "shore": "drowned_tidegate", "surge": "drowned_thunder"},
    "zombified_piglin": {"sword": "zpig_goldblade", "rally": "zpig_rally", "drag": "zpig_grudgechain", "warrant": "zpig_warrant"},
    "spider": {"pounce": "spider_pounce", "spool": "spider_tether", "molt": "spider_exuvia", "snare": "spider_fourweb"},
    "cave_spider": {"pinch": "cave_venomfang", "burrow": "cave_gap", "sac": "cave_sac", "mine": "cave_veins"},
    "silverfish": {"gnaw": "fish_mandibles", "sidetrack": "fish_burrowswarm", "masonry": "fish_crackedbrick", "fault": "fish_fault"},
    "bee": {"dust": "bee_pollen", "wingbeat": "bee_wing", "flower": "bee_hive", "sting": "bee_stinger"},
    "magma_cube": {"splash": "magma_press", "spring": "magma_spring", "vent": "magma_vent", "caldera": "magma_caldera"},
    "blaze": {"salvo": "blaze_triplet", "updraft": "blaze_funnel", "stoke": "blaze_rodshield", "furnace": "blaze_furnace"},
    "guardian": {"thread": "guardian_beam", "flick": "guardian_tailkick", "scale": "guardian_thorns", "prism": "guardian_prismroute"},
    "piglin_brute": {"axe": "brute_axe", "stamp": "brute_breach", "stride": "brute_march", "fervor": "brute_berserk"},
    "phantom": {"climb": "phantom_climb", "dive": "phantom_dive", "bank": "phantom_sleep", "flyby": "phantom_formation"},
    "iron_golem": {"uppercut": "golem_uppercut", "poppy": "golem_poppy", "repair": "golem_forge", "watch": "golem_clamp"},
    "panda": {"roll": "panda_roll", "nap": "panda_taiji", "sneeze": "panda_sneeze", "grove": "panda_bamboo"},
    "enderman": {"ambush": "enderman_backrift", "borrow": "enderman_cargo", "hurl": "enderman_shards", "afterimage": "enderman_depart", "return_image": "enderman_return", "court": "enderman_court", "frenzy_step": "enderman_chainstep"},
    "piglin": {"bolt": "piglin_blackbolt", "barter": "piglin_trade", "warrant": "piglin_bounty", "payout": "piglin_payout", "bargain_bolt": "piglin_cursebolt", "bargain_ward": "piglin_fireward", "bargain_pearl": "piglin_pearl"},
    "ghast": {"tear": "ghast_truecast", "feint": "ghast_feintcast", "updraft": "ghast_updraft", "salvo": "ghast_salvocast"},
    "slime": {"bank_shot": "slime_globcast", "body_slam": "slime_slam", "springboard": "slime_springpadcast", "quiver": "slime_quiver"},
}


def profiles():
    rules = {}

    def group(motion, names, grounded=False, lift=0.08, scale=(1, 1, 1)):
        for name in names.split():
            rules[name] = {"grounded": grounded, "motion": motion, "lift": lift, "scale": list(scale)}

    group("orbit", "boomerang", lift=0)
    group("rise", "palisade zombie_hands elder_temple sculk_ribs stray_mirror stray_frosttombs fish_crackedbrick fish_fault panda_bamboo", grounded=True, lift=0)
    group("thrust", "bone_kick zombie_gate creeper_jet dragon_jaw wither_skull sculk_lash sculk_sonic stray_frostarrow wsk_edge drowned_anchor drowned_thunder zpig_goldblade zpig_grudgechain spider_pounce spider_tether cave_venomfang fish_mandibles bee_stinger magma_press magma_vent blaze_triplet guardian_beam brute_axe phantom_dive golem_uppercut golem_clamp enderman_backrift enderman_shards enderman_chainstep piglin_blackbolt piglin_cursebolt ghast_truecast slime_globcast", lift=.05, scale=(.95, 1, 1.1))
    group("wing", "dragon_wing bee_wing phantom_climb", lift=.1, scale=(1.1, .85, 1))
    group("coil", "dragon_breath dragon_rift wither_soul elder_tide sculk_ear drowned_riptide cave_veins blaze_funnel guardian_prismroute enderman_depart enderman_return piglin_pearl ghast_updraft", lift=.1)
    group("shatter", "wither_breakcrown wsk_execution wsk_sheath brute_breach creeper_cross", lift=.06, scale=(1.1, 1, 1.1))
    group("bloom", "bee_pollen bee_hive golem_poppy phantom_sleep", grounded=True, lift=.03)
    group("rise", "bone_draw zombie_horde wither_triskull wither_chorus elder_eye elder_spines golem_forge piglin_trade piglin_bounty ghast_salvocast", lift=.12)
    group("pulse", "zombie_tide creeper_pressure dragon_nest dragon_crystal wither_casket wsk_guard drowned_tidegate zpig_rally zpig_warrant spider_exuvia cave_gap cave_sac fish_burrowswarm guardian_tailkick guardian_thorns brute_march brute_berserk phantom_formation enderman_cargo piglin_payout piglin_fireward ghast_feintcast", lift=.05)
    group("pulse", "creeper_powder spider_fourweb magma_spring magma_caldera blaze_rodshield blaze_furnace panda_roll panda_taiji panda_sneeze enderman_court slime_slam slime_springpadcast slime_quiver stray_snowstep", grounded=True, lift=0)
    return rules


PROFILES = profiles()


def species_motifs(b, base):
    result = {}

    def put(name, pieces):
        if name in result or not 1 <= len(pieces) <= 64:
            raise ValueError(f"Invalid motif {name}: {len(pieces)} elements")
        result[name] = pieces

    def ring(x=8, y=8, z=8, r=7, tone=1, h=.7, n=8):
        pieces = []
        for i in range(n):
            a = i * math.tau / n
            xx, zz = x + math.sin(a)*r, z + math.cos(a)*r
            length = max(1, 2*r*math.sin(math.pi/n))
            if n == 8:
                w, d = (length, .75) if i % 4 in (0, 1, 3) else (.75, length)
                rot = ("y", 45 if i % 4 == 1 else -45) if i % 2 else None
            else:
                w, d, rot = 1.5, 1.5, None
            pieces.append(b(xx,y,zz,w,h,d,tone,rot))
        return pieces

    def crystal(x=8, y=8, z=8, size=1, tone=0):
        return [b(x,y,z,4*size,6*size,4*size,tone,("y",45)),
                b(x,y+3.4*size,z,2.2*size,1.8*size,2.2*size,1,("y",45)),
                b(x,y-3.4*size,z,2.2*size,1.8*size,2.2*size,3,("y",45))]

    def skull(x=8, y=10, z=8, size=1, tone=0):
        return [b(x,y,z,7.5*size,6*size,6.5*size,tone),
                b(x,y-3.5*size,z+.7*size,5.5*size,1.5*size,4.8*size,1),
                b(x-1.7*size,y+.2*size,z+3.4*size,2*size,1.7*size,.4*size,2),
                b(x+1.7*size,y+.2*size,z+3.4*size,2*size,1.7*size,.4*size,2),
                b(x,y-1.5*size,z+3.45*size,1*size,1.5*size,.45*size,3),
                b(x,y+3.2*size,z,2.5*size,.75*size,3*size,1)]

    def head(x=8,y=10,z=8,size=1):
        return [b(x,y,z,6*size,5.5*size,5.4*size,0),
                b(x-1.4*size,y+.4*size,z+2.9*size,1.2*size,.9*size,.5*size,3),
                b(x+1.4*size,y+.4*size,z+2.9*size,1.2*size,.9*size,.5*size,3),
                b(x,y-1.7*size,z+2.9*size,3*size,.9*size,.5*size,2)]

    def hand(x,y,z,size=1,iron=False):
        pieces = [b(x,y,z,4*size,3.8*size,2.4*size,0),
                  b(x,y-4*size,z,2.5*size,5.2*size,2*size,2),
                  b(x,y-6.7*size,z,3*size,1.1*size,2.8*size,1)]
        for i in range(4):
            pieces.append(b(x+(-1.5+i)*size,y+2.5*size+(i%2)*.4*size,z+.5*size,
                            .7*size,2.9*size,1.2*size,1 if iron else 0,("x",-22.5)))
        pieces += [b(x-2.4*size,y+.1*size,z+.8*size,1.2*size,2.2*size,1.6*size,1,("z",-22.5)),
                   b(x,y+.3*size,z+1.35*size,2.4*size,1.7*size,.3*size,3)]
        return pieces

    def flower(x,y,z,size=1):
        pieces = [b(x,y-2*size,z,.65*size,4*size,.65*size,2),
                  b(x,y,z,2.2*size,1.3*size,2.2*size,3)]
        for i in range(4):
            a = i*math.pi/2
            pieces.append(b(x+math.sin(a)*2*size,y,z+math.cos(a)*2*size,
                            2*size,.75*size,2*size,1))
        return pieces

    def honey_cell(x,y,z,size=1):
        pieces = [b(x,y+3*size,z,6*size,.8*size,1.2*size,1),
                  b(x,y-3*size,z,6*size,.8*size,1.2*size,2)]
        for side in (-1,1):
            for row in (-1,1):
                pieces.append(b(x+side*4.5*size,y+row*1.5*size,z,4.24*size,.8*size,1.2*size,0,
                                ("z", -side*row*45)))
        pieces.append(b(x,y,z,4*size,3.7*size,.6*size,3))
        return pieces

    def bird(x=8,y=8,z=8,size=1,fold=False):
        pieces = [b(x,y,z,2.2*size,1.5*size,5*size,0),
                  b(x,y,z+3*size,2.3*size,1.6*size,2.2*size,1),
                  b(x,y+.1*size,z+4.2*size,.9*size,.7*size,1*size,3)]
        for side in (-1,1):
            pieces += [b(x+side*(2.6 if fold else 4)*size,y,z,5.2*size,.7*size,3.4*size,0,("y",side*22.5)),
                       b(x+side*(4 if fold else 6.5)*size,y+.3*size,z-1.2*size,2.7*size,.55*size,2.8*size,1,("y",side*45)),
                       b(x+side*1.3*size,y-.8*size,z+1.9*size,.6*size,1.4*size,1.4*size,2)]
        pieces += [b(x-.8*size,y,z-3.5*size,.65*size,.6*size,3*size,1,("y",-22.5)),
                   b(x+.8*size,y,z-3.5*size,.65*size,.6*size,3*size,1,("y",22.5))]
        return pieces

    def spider(x=8,y=8,z=8,size=1,shed=False):
        pieces = ([b(x-2.1*size,y,z,1.3*size,3.4*size,4.5*size,0),
                   b(x+2.1*size,y,z,1.3*size,3.4*size,4.5*size,1),
                   b(x,y+1.6*size,z,3.4*size,.65*size,4.5*size,1)] if shed
                  else [b(x,y,z,5*size,3.7*size,5.5*size,0)])
        pieces += [b(x,y,z+4*size,4.2*size,2.5*size,3*size,2),
                   b(x-1.2*size,y+.5*size,z+5.6*size,.8*size,.65*size,.4*size,3),
                   b(x+1.2*size,y+.5*size,z+5.6*size,.8*size,.65*size,.4*size,3)]
        for side in (-1,1):
            for i in range(4):
                zz = z + (-2.7+i*1.8)*size
                pieces += [b(x+side*4.3*size,y-.3*size,zz,4*size,.7*size,.8*size,0,("y",side*(22.5 if i%2 else -22.5))),
                           b(x+side*6.3*size,y-1.5*size,zz+(.9 if i%2 else -.9)*size,.7*size,3.2*size,.7*size,1,("z",side*22.5))]
        return pieces

    def fish(x,y,z,size=1):
        pieces = []
        for i in range(4):
            pieces += [b(x,y+(i%2)*.2*size,z+(i-1.5)*1.8*size,(3.1-.25*i)*size,1.8*size,2.1*size,i%2),
                       b(x,y+1.1*size,z+(i-1.5)*1.8*size,1.2*size,.5*size,1.2*size,2)]
        for side in (-1,1):
            for i in (-1,1):
                pieces.append(b(x+side*2*size,y-.6*size,z+i*1.7*size,2*size,.4*size,.4*size,1,("y",side*i*22.5)))
        return pieces

    def sword(x=8,y=8,z=8,size=1,inverted=False):
        sign = -1 if inverted else 1
        return [b(x,y-sign*5*size,z,1.2*size,4*size,1.3*size,2),
                b(x,y-sign*2.5*size,z,6*size,1.1*size,1.6*size,1),
                b(x,y+sign*2.4*size,z,2.6*size,8.5*size,1*size,0),
                b(x+.9*size,y+sign*2.4*size,z,.55*size,8.5*size,1.2*size,3),
                b(x,y+sign*7.4*size,z,1.6*size,1.8*size,1*size,1)]

    def bolt(x=8,y=8,z=8,size=1):
        return [b(x,y,z,1.4*size,1.3*size,13*size,2),
                b(x,y,z+7*size,3.7*size,1.7*size,3.8*size,0,("y",45)),
                b(x,y,z+9.2*size,1.1*size,1*size,2*size,1),
                b(x,y,z-5.2*size,3.6*size,.55*size,3*size,1),
                b(x,y,z-5.2*size,.55*size,3.6*size,3*size,3)]

    def eye(x=8,y=10,z=8,size=1,spines=True):
        pieces = [b(x,y,z,6.5*size,5.5*size,6*size,0),
                  b(x,y,z+3.3*size,4.2*size,3.7*size,.7*size,1),
                  b(x,y,z+3.75*size,1.8*size,2.8*size,.45*size,2),
                  b(x+.3*size,y+.7*size,z+4.05*size,.75*size,.75*size,.3*size,3)]
        if spines:
            for side in (-1,1):
                pieces += [b(x+side*4.2*size,y,z,2.9*size,1.2*size,1.2*size,1),
                           b(x,y+side*3.7*size,z,1.3*size,2.4*size,1.3*size,2)]
        return pieces

    def portal(x=8,y=10,z=8,size=1):
        pieces = [b(x-5*size,y,z,1.3*size,14*size,1.4*size,0),
                  b(x+5*size,y,z,1.3*size,14*size,1.4*size,1),
                  b(x,y-7*size,z,11.3*size,1.3*size,1.4*size,2),
                  b(x,y+7*size,z,11.3*size,1.3*size,1.4*size,3)]
        for side in (-1,1):
            pieces += [b(x+side*4.1*size,y+3.7*size,z+.1*size,.7*size,2.7*size,1.7*size,3),
                       b(x+side*4.1*size,y-3.7*size,z+.1*size,.7*size,2.7*size,1.7*size,3)]
        return pieces

    def bamboo(x,y,z,size=1):
        pieces = []
        for i in range(3):
            pieces += [b(x,y+i*4*size,z,1.25*size,3.6*size,1.25*size,0),
                       b(x,y+(i*4+1.9)*size,z,1.8*size,.5*size,1.8*size,1)]
        for side in (-1,1):
            pieces += [b(x+side*1.6*size,y+5.6*size,z,3.3*size,.5*size,.5*size,2,("z",side*22.5)),
                       b(x+side*3.3*size,y+6.4*size,z,2.9*size,.45*size,1.9*size,3,("z",side*22.5))]
        return pieces

    def ghost(x=8,y=11,z=8,size=1,flat=False):
        depth = 2.3 if flat else 6
        pieces = [b(x,y,z,8*size,6.5*size,depth*size,1),
                  b(x-1.7*size,y+.4*size,z+depth*.55*size,1.8*size,.8*size,.4*size,2),
                  b(x+1.7*size,y+.4*size,z+depth*.55*size,1.8*size,.8*size,.4*size,2),
                  b(x,y-1.5*size,z+depth*.55*size,2.4*size,1.4*size,.5*size,3)]
        for side in (-1,1):
            pieces.append(b(x+side*2*size,y-1.3*size,z+depth*.56*size,.6*size,2.1*size,.5*size,3))
        for i in range(4):
            pieces.append(b(x+(-2.4+i*1.6)*size,y-5*size,z+(i%2)*size,.8*size,3.7*size,.8*size,i%2))
        return pieces

    # Skeleton: the jump draws elbowed bones; the stance is a real bowed frame and string.
    put("bone_kick", [b(8,8,8,7,2,2,2), b(8,10,8,3,2,3,1)] +
        [b(8+s*4.8,8.5,8,7,1.3,1.5,0,("z",s*22.5)) for s in (-1,1)] +
        [b(8+s*7.1,10,8,1.3,4.5,1.5,1) for s in (-1,1)] + ring(y=5.5,r=6,h=.4))
    pieces = [b(8,8,8,.45,15,.45,2), b(8,8,8,1.7,3.5,1.7,0)]
    for side in (-1,1):
        pieces += [b(5.9,8+side*3.3,8,1.4,6.7,1.8,0,("z",side*22.5)),
                   b(7.1,8+side*6.6,8,1.2,3,1.6,1,("z",side*45)),
                   b(8.5,8+side*7.6,8,2,.9,1.7,3)]
    put("bone_draw", pieces+bolt(8,8,9,.55))

    # Zombie: intact/broken planks, clawing forearms, gathered heads and advancing rib fronts.
    gate = [b(8+s*5.5,10,6,1.4,14,1.6,2) for s in (-1,1)] + [b(8,17.2,6,12.5,1.2,1.6,1)]
    for i in range(4):
        gate += [b(4.5+i*2.3,9.5+(i%2)*.5,6.1,1.9,9.5,1.1,0,("z",22.5 if i%2 else -22.5))]
    put("zombie_gate", gate + head(8,10,9,.8) + [b(6.4,6.8,12,.9,3,1,1),b(9.6,6.8,12,.9,3,1,1)])
    put("zombie_hands", hand(2,13,8,.85)+hand(8,15,6,1)+hand(14,12.5,10,.8)+ring(y=5.2,r=8,tone=2,h=.7))
    put("zombie_horde", head(1.5,10,8,.7)+head(8,13,8,1)+head(14.5,10,8,.7)+ring(y=5,r=8,tone=2)+
        [b(8+s*4,6.2,7,2.3,4.7,2.3,0) for s in (-1,1)])
    tide = []
    for i in range(3):
        tide += hand(2+i*6,10+i%2*2,7+i*2,.65)
        tide += [b(2+i*6,5.5,5+i*2,4.8,.7,2.8,2),b(2+i*6,6.7,5+i*2,3.7,.6,2.7,1)]
    put("zombie_tide", tide)

    # Creeper: low fuse canisters, directional jets, a pressured cage and four piston arms.
    powder = [b(8,8,8,5.5,4,5.5,0),b(8,10.3,8,4.2,.7,4.2,2),b(8,12,8,.8,3,.8,3)]
    for i in range(6):
        a=i*math.tau/6
        powder.append(b(8+math.sin(a)*6,6.7,8+math.cos(a)*6,2.6,1.2,2.2,2 if i%2 else 0))
    put("creeper_powder", powder+[b(6.3,8.5,11,1.3,1.3,.4,3),b(9.7,8.5,11,1.3,1.3,.4,3),b(8,7,11,2.4,.7,.4,2)])
    put("creeper_jet", [b(8,7,8,5,4.4,5,0),b(8,5.2,8,7,.6,7,2),b(8,10,8,3,1.1,3,1)]+
        [b(8+s*2.5,4.5,8,1.2,4.6,1.2,3,("z",s*22.5)) for s in (-1,1)]+[b(8,4,11.5,1.5,5,1.5,3,("x",22.5))])
    pressure = [b(8,8,8,5.3,5.3,5.3,0),b(8,11.1,8,3.6,.8,3.6,1),b(8,13,8,.8,3,.8,3)]
    for s in (-1,1):
        pressure += [b(8+s*4.6,8,8,1.2,9,9,2),b(8,8,8+s*4.6,8.5,8,1.2,1),b(8+s*4.4,12.4,8,1,1.2,8.5,3)]
    put("creeper_pressure", pressure)
    cross = [b(8,8,8,6,5,6,0),b(8,11,8,4,.8,4,3)]
    for s in (-1,1):
        cross += [b(8+s*8,8,8,10,1.7,2.5,2),b(8,8,8+s*8,2.5,1.7,10,2),
                  b(8+s*13,8.7,8,2.3,3.2,3.5,1),b(8,8.7,8+s*13,3.5,3.2,2.3,1)]
    put("creeper_cross", cross)

    # Dragon: jaws, ribbed wings, a crystal nest and two folded dimensional frames.
    breath = ring(y=5.8,r=8,tone=2)+ring(y=7.4,r=5.6,tone=1)
    for i in range(5):
        a=i*math.tau/5
        breath += [b(8+math.sin(a)*4,9.5+i%2,8+math.cos(a)*4,3.4,2.5,3.1,3)]
    put("dragon_breath", breath+skull(8,9,4,.75)+[b(8,9,10,2.4,2.4,6,3)])
    jaw = [b(8,12.3,8,12,2.3,9,0),b(8,5.2,9,10.8,1.7,9.2,1),b(8,13.5,4,8,2,4,2)]
    for s in (-1,1):
        jaw += [b(8+s*5,9,6,2,6.5,4,0),b(8+s*4.6,15.5,5.5,1.4,4.8,1.7,1,("z",s*22.5))]
    for i in range(4):
        jaw += [b(4.4+i*2.4,10.7,11.6,1,2.4,1.3,1),b(4.8+i*2.1,6.6,12,1,2,1.3,3)]
    put("dragon_jaw", jaw)
    wing = [b(8,8,8,2,2,8,2)]
    for s in (-1,1):
        wing += [b(8+s*5.6,9,8,10,1.1,6,0,("z",s*22.5)),b(8+s*9.8,11,5,3,1.1,8.8,1,("y",s*45)),
                 b(8+s*6.8,9.6,6,1,1.3,9,3,("y",s*22.5)),b(8+s*3.7,8.7,7,1,1.3,7.8,1,("y",s*22.5)),
                 b(8+s*11.1,12,2,1.1,2.8,1.1,2)]
    put("dragon_wing", wing)
    nest = ring(y=6,r=8,tone=0,h=1.2)+ring(y=9,r=7.2,tone=1,h=.65)
    for s in (-1,1):
        nest += [b(8+s*8,9,8,3,5.5,8,0,("z",s*22.5)),b(8+s*10,12.8,6,1.2,3,1.2,3)]
    put("dragon_nest", nest)
    crystal_nest = crystal(size=1.5)+ring(y=4.8,r=7,tone=2,h=.8)
    for s in (-1,1):
        crystal_nest += [b(8+s*4.5,8,8,1.1,10,1.1,0),b(8,8,8+s*4.5,1.1,10,1.1,0)]
    put("dragon_crystal", crystal_nest)
    put("dragon_rift", portal(2,10,7,.7)+portal(14,10,10,.7)+skull(8,10,9,.75)+
        [b(8+s*4,11,7,4.8,.65,6,0,("y",s*22.5)) for s in (-1,1)])

    put("wither_skull", skull(size=1.15)+[b(8,10,2.5,3,2.5,5,2),b(8,10,-.5,1.8,1.8,2.2,3)])
    put("wither_triskull", skull(8,11,8,.85)+skull(1,8.7,8,.6)+skull(15,8.7,8,.6)+
        [b(8,7,8,13,1.3,2,2),b(8,5,8,2,3.3,2,1)])
    put("wither_soul", ring(y=8,r=6,tone=2)+skull(8,12,8,.55)+
        [b(8+s*3.3,7,8,1.1,6,1.1,3,("z",s*22.5)) for s in (-1,1)]+crystal(8,5,8,.6,3))
    casket = [b(8,8,8,9,10,1.5,0),b(8,13.5,8,10,1,2,1),b(8,2.5,8,7,1,2,2)]
    casket += skull(2.1,9,8,.45)+skull(13.9,9,8,.45)+[b(8,8,9,3,5,.65,3)]
    put("wither_casket", casket)
    crown = ring(y=8.5,r=8,tone=1)
    for i in range(3):
        a=i*math.tau/3
        crown += skull(8+math.sin(a)*7,11.5,8+math.cos(a)*7,.45)+[b(8+math.sin(a)*7,15,8+math.cos(a)*7,1.1,4,1.1,3)]
    put("wither_breakcrown", crown)
    chorus = skull(8,15,8,.9)+skull(.7,12.3,8,.65)+skull(15.3,12.3,8,.65)
    chorus += [b(8,9,8,14.5,1.3,2,2),b(8,6.8,8,2.3,8,2.3,0)]
    for i in range(3):
        chorus += [b(8,4.3+i*2.2,8,8.5-i*1.3,.7,2,1)]
    put("wither_chorus", chorus)

    put("elder_eye", eye(size=1.15)+crystal(8,10,15,.7,3)+ring(y=5,r=7.6,tone=2))
    temple = [b(8,4.7,8,19,1.2,10,2),b(8,6,8,16,1.2,8,0),b(8,7.3,8,13,1.2,6,1)]
    for s in (-1,1):
        temple += [b(8+s*5.5,11.3,8,3,7,4,0),b(8+s*5.5,15.3,8,4,1.3,5,1),b(8+s*5.5,11.3,10.2,.8,5,.5,3)]
    put("elder_temple", temple+[b(8,16.4,8,14,1.2,4,2),b(8,14.2,8,3,1.2,3,3)])
    spines = ring(y=6.2,r=7.3,tone=2)+ring(y=12.5,r=7.3,tone=1)
    for i in range(8):
        a=i*math.pi/4
        spines += [b(8+math.sin(a)*8.7,9.8,8+math.cos(a)*8.7,1.1,5.8,1.1,0),
                   b(8+math.sin(a)*8.7,13.1,8+math.cos(a)*8.7,.7,1.4,.7,3)]
    put("elder_spines", spines)
    put("elder_tide", ring(y=6,r=9,tone=0,h=1.5)+ring(y=7.4,r=6.5,tone=1)+
        crystal(8,10,8,.9,2)+[b(8+s*6,8,8+s*2,3.8,.65,5.2,3,("y",s*45)) for s in (-1,1)])

    ribs = [b(8,5,8,2,1.6,12,0)]
    for i in range(4):
        for s in (-1,1):
            ribs += [b(8+s*3.5,7.5,3+i*3.2,5.8,.9,1.2,1,("z",s*22.5)),b(8+s*6,10,3+i*3.2,1.2,5,1.3,3)]
    put("sculk_ribs", ribs+[b(8,8,14,4,3,2,2),b(8,8,15.2,2.5,1.8,.5,3)])
    ears = ring(y=5,r=8,tone=0)+ring(y=6.2,r=5.3,tone=3)+[b(8,8,8,4,3,4,2)]
    for s in (-1,1):
        ears += [b(8+s*4.8,10,8,1.7,8,2,1),b(8+s*6,14,8,3,1.5,2,3),b(8+s*6.8,16,8,1.5,3.5,1.5,1)]
    put("sculk_ear", ears)
    lash = []
    for i in range(5):
        lash += [b(8+(-1 if i%2 else 1)*1.6,8,1+i*3.5,3.7,.9,2.2,3,("y",22.5 if i%2 else -22.5)),
                 b(8,9.3,1+i*3.5,.75,1.8,.85,1)]
    put("sculk_lash", lash)
    sonic = [b(8,9,3,8,6,2,0),b(8,9,4.3,5,3.5,.6,2),b(8,9,10,1.5,1.5,13,3)]
    for s in (-1,1):
        sonic += [b(8+s*4.6,12.5,3,1.3,5.4,1.4,1,("z",s*22.5))]
    for z in (8,14,19):
        sonic += [b(8+s*2.7,9,z,.7,5.4,.75,1) for s in (-1,1)]
        sonic += [b(8,9+s*2.7,z,5.4,.7,.75,3) for s in (-1,1)]
    put("sculk_sonic", sonic)

    put("stray_frostarrow", bolt(size=.95)+crystal(8,8,16.4,.6,1)+
        [b(8+s*3.4,8,2,1,1.3,5,3,("y",s*45)) for s in (-1,1)])
    mirror = portal(8,10,8,.85)+[b(8,10,8,7.2,10,.6,3),b(8,10,8,8.2,.5,1.2,1,("z",45))]
    mirror += crystal(2.8,4.2,8,.6)+crystal(13.2,4.2,8,.6)
    put("stray_mirror", mirror)
    snowsteps = []
    for s in (-1,1):
        snowsteps += [b(8+s*3,7.3,8,3.5,.8,9,1,("y",s*22.5)),b(8+s*3,8.5,8,2.8,1.5,4,0),
                      b(8+s*3,8.8,5.3,1.1,1.1,1.4,3),b(8+s*3,6,8,.65,2,8,2)]
    put("stray_snowstep", snowsteps+ring(y=5,r=7,tone=3,h=.4))
    tombs = []
    for x,z in ((0,8),(8,0),(16,8),(8,16)):
        tombs += [b(x,8,z,3.7,5,3.7,0),b(x,11,z,4.7,.9,4.7,1),b(x,12.1,z,2.7,1.6,2.7,3),
                  b(x,8,z+2,1.1,2.7,.35,3)]
    put("stray_frosttombs", tombs+ring(y=5.5,r=8,tone=1,h=.6))

    edge = []
    for i in range(7):
        a=(-.85+i*.28)*math.pi
        edge += [b(8+math.sin(a)*8,8,8+math.cos(a)*8,3.6,.9,1.8,0,("y",22.5 if i%2 else -22.5)),
                 b(8+math.sin(a)*9.5,8.3,8+math.cos(a)*9.5,1.2,.5,1.4,1)]
    put("wsk_edge", edge+[b(8,8,9,1.4,1.4,6,2)])
    put("wsk_guard", [b(8,8,8,9,8,1.8,0),b(8,12.7,8,10,1.1,2,1),b(8,3.3,8,6,1.1,2,2)]+
        sword(8,8,9,.55)+[b(8+s*4.8,8,8,1.3,7,1.7,3) for s in (-1,1)])
    put("wsk_sheath", [b(8+s*4,8,8,2,12,2,2,("z",s*22.5)) for s in (-1,1)]+sword(8,9,9,.8)+ring(y=7,r=8,tone=0))
    put("wsk_execution", sword(8,10,8,1.4,True)+skull(8,20,8,.5)+
        [b(8+s*5,7,8,3,.6,5,3,("y",s*45)) for s in (-1,1)])

    anchor = [b(8,8,8,1.8,1.8,14,2),b(8,8,14,11,1.7,2.3,0),b(8,8,17,1.3,1.3,6,3)]
    for s in (-1,1):
        anchor += [b(8+s*4.8,8,16,1.3,1.5,7,1),b(8+s*4.8,8,19.5,2.4,1,2.4,3,("y",45))]
    put("drowned_anchor", anchor+ring(y=6,r=6.7,tone=1,h=.5))
    riptide=[]
    for i in range(12):
        a=i*math.pi/3
        riptide += [b(8+math.sin(a)*3.5,8+math.cos(a)*3.5,-1+i*1.6,1.8,1.1,3.4,1 if i%3 else 3)]
    put("drowned_riptide", riptide+[b(8,8,8,1.2,1.2,18,2)])
    tidegate = ring(y=6,r=7.5,tone=0,h=1.5)
    for s in (-1,1):
        tidegate += [b(8+s*5,9,8,1.4,6,10,1),b(8,9,8+s*5,10,6,1.4,2),
                     b(8+s*6.5,12,8,1.5,1.2,9,3),b(8,12,8+s*6.5,9,1.2,1.5,3)]
    put("drowned_tidegate", tidegate)
    thunder = [b(8,9,8,1.6,15,1.6,2),b(8,17,8,8,1.3,2,1)]
    for s in (-1,1):
        thunder += [b(8+s*3.5,20,8,1.3,6,1.3,3),b(8+s*3.5,12,8,1.2,6,1.2,3,("z",s*45)),
                    b(8+s*5.5,8,8,1.2,5,1.2,1,("z",-s*45))]
    put("drowned_thunder", thunder+ring(y=4.5,r=6,tone=3,h=.4))

    put("zpig_goldblade", sword(8,8,8,1.1)+[b(8,12,8,6.5,5,1.2,1),b(4.2,14,8,1.1,5.2,1.4,2,("z",-22.5))]+head(8,3.3,8,.45))
    rally = head(8,12,8,1)+[b(8,5,8,1.6,8,1.6,2),b(8,3,8,8,.8,5,1)]
    for s in (-1,1):
        rally += [b(8+s*4.5,11,8,1,9,1.2,2),b(8+s*6.2,13,8,3.2,4.7,.8,1),b(8+s*4.4,16,8,1.7,1.2,1.7,3)]
    put("zpig_rally", rally)
    links=[]
    for i in range(4):
        z=2+i*4
        for s in (-1,1):
            links += [b(8+s*2,8,z,.8,1,4,1),b(8,8,z+s*1.6,4.5,1,.8,2)]
    put("zpig_grudgechain", links+head(8,8,18,.65))
    warrant=ring(y=5.5,r=8,tone=2)
    for x,z in ((1,5),(15,5),(8,15)):
        warrant+=sword(x,11,z,.7)
    put("zpig_warrant", warrant+[b(8,7.7,8,3,2,3,3)])

    put("spider_pounce", spider(size=1.1)+[b(6.5,5,14,1,2.6,1.1,1),b(9.5,5,14,1,2.6,1.1,1)])
    tether=ring(y=8,r=6.8,tone=1,h=.35)
    for i in range(4):
        tether.append(b(8,8,8,17 if i!=2 else .5,.4,.5 if i!=2 else 17,2,("y",45 if i==1 else -45) if i%2 else None))
    put("spider_tether", tether+spider(8,10.3,8,.45)+[b(8,8,18,.55,.55,10,3)])
    put("spider_exuvia", spider(8,10,8,1.05,True)+[b(8,7.8,8,3.5,.5,6,2),b(8,11.8,8,.55,.55,4,3)])
    fourweb=[]
    for s in (-1,1):
        for j in range(3):
            fourweb += [b(8+s*(4+j*3),8,8,1.8,.35,12,1),b(8,8,8+s*(4+j*3),12,.35,1.8,1)]
        fourweb += [b(8+s*10,10.4,8,1,5,1,2),b(8,10.4,8+s*10,1,5,1,2)]
    put("spider_fourweb", fourweb+spider(8,9,8,.35))

    venom = [b(8,9,5.5,7,3.5,5,0),b(8,10,6.5,4,.7,4,3)]
    for s in (-1,1):
        venom += [b(8+s*3.5,8,10,2,2,9,1,("y",-s*22.5)),b(8+s*4.8,7.2,14.4,1.1,2,2.4,3),
                  b(8+s*4.9,4.5,14.7,.85,2.1,.85,3)]
    put("cave_venomfang", venom)
    gap=[b(8,5,8,15,1,12,2),b(8,12.4,8,15,1.2,12,0)]
    for s in (-1,1):
        gap += [b(8+s*6.9,8.7,8,1.2,7,11,1),b(8+s*5.6,7.3,8,.7,3.8,10,3)]
    put("cave_gap", gap+spider(8,7.5,8,.45))
    sac=[b(8,8,8,6.3,7.5,5.3,0),b(8,12.5,8,4.5,1.5,4.2,1),b(8,4,8,3.5,1.5,3.1,3),b(8,15.5,8,.7,5,.7,2)]
    for i in range(3):
        a=i*math.tau/3
        sac += [b(8+math.sin(a)*2.9,8.6,8+math.cos(a)*2.6,1,6.2,1,2),
                b(8+math.sin(a)*3.5,6.8,8+math.cos(a)*3.4,1.4,1.2,1.4,3)]
    put("cave_sac", sac)
    veins=[]
    for s in (-1,1):
        veins += [b(8+s*4.5,7,8,9,1.1,1.2,3,("y",s*22.5)),b(8+s*8.5,7,11.3,1,1.2,7,1),
                  b(8+s*4.2,7,2.8,6,1,1.3,3,("y",-s*45)),b(8+s*8.5,8.7,13.8,3.5,3,3.5,0)]
    put("cave_veins", veins+crystal(8,9,8,1,3)+ring(y=6.4,r=5,tone=2,h=.45))

    put("fish_mandibles", fish(8,8,6,1.1)+[b(8+s*2.7,8,12.8,1.4,1.5,6,1,("y",-s*22.5)) for s in (-1,1)]+[b(8,8,16,1,1,2,3)])
    put("fish_burrowswarm", fish(2,8.5,7,.85)+fish(8,10,10,1)+fish(14,7.5,5,.8))
    bricks=[b(3,7,8,5,5.5,6,0),b(12.5,7,8,7,5.5,6,1),b(8,10.2,8,14,1,6.5,2),b(8,12,8,3,2.5,3,3)]
    bricks += [b(8+s*6.2,10.7,8,2.2,2.5,3.8,1,("z",s*22.5)) for s in (-1,1)]
    put("fish_crackedbrick", bricks+fish(8,6,12,.75))
    fault=[]
    for i in range(3):
        x=1.5+i*6.5
        fault += [b(x,7.5+i*1.5,8,5.4,4+i*1.3,7,0,("z",22.5 if i%2 else -22.5))]
        fault += fish(x,5.7+i*1.5,12,.6)
    put("fish_fault", fault+[b(8,5,8,18,.65,10,2)])

    pollen=[]
    for x,z in ((3,3),(13,3),(8,8),(3,13),(13,13)):
        pollen+=flower(x,8.4+(x%2)*.4,z,.65)
    pollen += [b(8+s*3,13,8,1,1.1,1,3) for s in (-1,1)]
    put("bee_pollen", pollen)
    bee_wing=[b(8,8,8,2.5,2.4,7,2),b(8,8,13,3,2.7,3,0)]
    for s in (-1,1):
        bee_wing += [b(8+s*4.5,9,7,7.5,.5,5.8,1,("y",s*22.5)),b(8+s*4.2,9,12,5.8,.5,4.3,3,("y",-s*22.5)),
                     b(8+s*4.5,9.4,7,.5,.5,5.3,2),b(8+s*.9,8.5,15,.5,2,.5,3)]
    put("bee_wing", bee_wing)
    hive=[]
    for x,y in ((3.5,6.5),(12.5,6.5),(8,12),(3.5,17.5),(12.5,17.5)):
        hive+=honey_cell(x,y,8,.7)
    put("bee_hive", hive+flower(1,5,14,.45)+flower(15,5,14,.45)+[b(8,3.5,8,15,.8,6,2)])
    stinger=[b(8,8,5,6,4.8,6.7,0),b(8,8,5,6.4,1.1,7,2),b(8,8,9.2,4.2,3,3.5,1),b(8,8,13.5,1.4,1.4,7,3)]
    for s in (-1,1):
        stinger += [b(8+s*1.6,8,12,3.5,.8,1.1,1,("y",s*45)),b(8+s*1.1,8,15.3,2.3,.55,.7,2,("y",s*45))]
    put("bee_stinger", stinger)

    press=[b(8,5.5,8,13,1.5,13,2),b(8,6.7,8,8,.8,8,3)]
    for s in (-1,1):
        press += [b(8+s*5.6,9,8,3.8,7,8,0),b(8+s*5.6,12.8,8,4.5,1,8.5,1),b(8+s*5.3,9,12.4,.8,4,.4,3)]
    put("magma_press", press)
    spring=[]
    for i in range(4):
        spring += [b(8,4.5+i*3.3,8,11-i*.8,1.5,11-i*.8,0),b(8,5.4+i*3.3,8,8-i*.5,.5,8-i*.5,3)]
    spring += [b(8+s*4.8,10,8,1.2,9,1.2,2) for s in (-1,1)]
    put("magma_spring", spring)
    vent=[]
    for i in range(5):
        z=1.5+i*3
        vent += [b(4.7-i%2,7,z,4.5,2.5,3.4,0),b(11.3+i%2,7,z,4.5,2.5,3.4,1),
                 b(8,7.4+i%2,z,1.5,1.2,3.5,3),b(8,9.3+i%2,z,1,2.2,1,3)]
    put("magma_vent", vent)
    caldera=ring(y=6.8,r=8.4,tone=0,h=2.2)+ring(y=8.2,r=7.5,tone=1,h=.8)
    for i in range(8):
        a=i*math.pi/4
        caldera += [b(8+math.sin(a)*8.5,9,8+math.cos(a)*8.5,2,2.3,2,3),b(8+math.sin(a)*9.5,7.8,8+math.cos(a)*9.5,2.4,2.3,2.4,2)]
    put("magma_caldera", caldera)

    triplet=[]
    for x,y in ((3,8),(8,11),(13,8)):
        triplet += [b(x,y,8,1.7,1.7,15,0),b(x,y,16,2.6,2.6,2.5,3),b(x,y,2,2.6,2.6,1,1)]
    put("blaze_triplet", triplet+[b(8,8,2,12,1.1,1.1,2)])
    funnel=[]
    for i in range(8):
        a=i*math.pi/4
        funnel += [b(8+math.sin(a)*5,6.5+i*.65,8+math.cos(a)*5,1.1,5.5,1.1,0),
                   b(8+math.sin(a)*5,9.6+i*.65,8+math.cos(a)*5,1.3,.8,1.3,3)]
    put("blaze_funnel", funnel+crystal(8,11,8,.75,3))
    rodshield=[]
    for i in range(9):
        a=i*math.tau/9
        rodshield += [b(8+math.sin(a)*6.5,9,8+math.cos(a)*6.5,1.3,10,1.3,0),b(8+math.sin(a)*6.5,14.4,8+math.cos(a)*6.5,1.5,.8,1.5,1)]
    put("blaze_rodshield", rodshield+ring(y=6.5,r=6.5,tone=3,h=.4))
    furnace=[b(8,8,5.7,7,7,6,0),b(8,8,9,5.4,4.4,.6,2),b(8,8,12,3.8,3.8,5.3,3)]
    for s in (-1,1):
        furnace += [b(8+s*5.6,10,5.5,1.2,12,1.2,1,("z",s*22.5)),b(8+s*6.5,8,11,1.1,1.1,10,0,("y",s*22.5)),
                    b(8+s*2.6,7,16,2.2,2.4,3.5,3)]
    put("blaze_furnace", furnace)

    put("guardian_beam", eye(8,10,3,.9)+[b(8,10,12,1.3,1.3,13,3)]+crystal(8,10,17.5,.55,1))
    tailkick=[]
    for s in (-1,1):
        tailkick += [b(8+s*3.9,8,9,6.5,1.3,5,0,("y",s*22.5)),b(8+s*6.5,8.6,12,3,.8,5.6,1,("y",s*45)),
                     b(8+s*2.6,7,4.5,3.2,.6,5.7,3,("y",-s*22.5))]
    put("guardian_tailkick", tailkick+[b(8,8,4.7,3,2.5,6,2)])
    thorns=eye(size=.75)
    for i in range(8):
        a=i*math.pi/4
        thorns += [b(8+math.sin(a)*6.1,9.5,8+math.cos(a)*6.1,1.5,5.6,1.5,1),b(8+math.sin(a)*7,12.8,8+math.cos(a)*7,.8,1.6,.8,3)]
    put("guardian_thorns", thorns)
    put("guardian_prismroute", crystal(1,8,8,.8)+crystal(8,13,8,1)+crystal(15,8,8,.8)+
        [b(8+s*4,9.7,8,7.5,.65,1,3,("z",s*22.5)) for s in (-1,1)]+ring(y=5.5,r=8.5,tone=2,h=.5))

    axe=[b(8,8,8,1.9,16,2,2),b(5.5,13,8,5,4,2.5,0),b(2.6,12,8,2.7,7,2.6,1,("z",-22.5)),
         b(10,13,8,3,3.3,2.7,3),b(8,16.6,8,2.7,1,2.9,1)]
    put("brute_axe", axe+[b(3,13.3,9.5,1,2.5,.45,3),b(3,10.1,9.5,1,2,.45,2)])
    breach=[b(8,6,8,16,1.4,16,2)]
    for s in (-1,1):
        breach += [b(8+s*7,8.5,8,8,3.2,3.5,0,("y",s*22.5)),b(8,8.5,8+s*7,3.5,3.2,8,1,("y",s*22.5)),
                   b(8+s*8,11,8,2.7,2.1,2.7,3),b(8,11,8+s*8,2.7,2.1,2.7,3)]
    put("brute_breach", breach)
    march=[]
    for s in (-1,1):
        march += [b(8+s*3.8,7,8,3.6,6.8,4,0),b(8+s*3.8,3.7,10,4.5,1.3,6,1),
                  b(8+s*3.8,8.3,10.3,2.3,3,.6,3),b(8+s*3.8,10.8,8,4.4,.7,4.5,2)]
    put("brute_march", march+ring(y=4,r=7.3,tone=2,h=.5))
    berserk=head(8,12,8,1.25)+[b(8,6.5,8,9,3.7,5,2)]
    for s in (-1,1):
        berserk += [b(8+s*5.3,14.3,8,2.3,5,2.6,1,("z",s*22.5)),b(8+s*4.3,9,12,1.6,4.6,1.5,3),
                    b(8+s*7.3,7.5,8,2.1,7,6,0,("z",s*22.5))]
    put("brute_berserk", berserk+ring(y=4.3,r=8,tone=1,h=.5))

    put("phantom_climb", bird(size=1.35)+[b(8,8,1,1.8,1,4,3)])
    put("phantom_dive", bird(8,9,8,1.2,True)+[b(8,7.7,15,2.5,2.1,4,2),b(8,6.3,17,1.4,1.4,2,3)])
    sleep=[]
    for i in range(5):
        a=(.2+i*.3)*math.pi
        sleep += [b(8+math.sin(a)*6.7,9.5,8+math.cos(a)*6.7,2.4,.7,2,1),
                  b(8+math.sin(a)*6.7,10.6,8+math.cos(a)*6.7,.8,.8,.8,3)]
    put("phantom_sleep", sleep+bird(8,8,8,.55)+[b(6,13.6,8,1.2,.8,1.2,3),b(9,15.6,8,1.2,.8,1.2,3)])
    put("phantom_formation", bird(8,11,11,.8)+bird(1,9,5,.65)+bird(15,9,5,.65))

    put("golem_uppercut", hand(2.9,13,8,1.1,True)+hand(13.1,13,8,1.1,True)+
        [b(8,6,8,8,1.2,5,2),b(8,7.2,8,5,.6,3,3)])
    poppy=flower(8,12,10,1.1)+[b(8,5.5,8,10,4.5,2.3,0),b(8,8.7,8,11,1.2,2.3,1)]
    for s in (-1,1):
        poppy += [b(8+s*6,7.5,8,1.3,7.2,2,2),b(8+s*3.7,9.5,10,3.7,.5,2.2,3,("z",s*22.5))]
    put("golem_poppy", poppy)
    forge=[b(8,5,8,10,1.3,7,2),b(8,7,8,4.7,3,4.5,0),b(8,9,8,12,1.3,5,1),b(3,9.6,8,3,.75,5.5,1),
           b(11.5,15,8,1.2,8,1.5,2,("z",-22.5)),b(12.8,18.2,8,5,2.5,3,0,("z",-22.5))]
    forge += [b(3.5+i*3,12+i%2,9,1,1.2,1,3) for i in range(4)]
    put("golem_forge", forge)
    clamp=[b(8,6,8,11,1.5,5,2),b(8,8,4.7,4,5,1.5,0)]
    for s in (-1,1):
        clamp += [b(8+s*6,9,8,3.5,9.7,4,0),b(8+s*3.8,13,10,6.5,3,4.8,1),
                  b(8+s*1.5,11.3,12,1.7,4,2.7,2),b(8+s*5.9,14.3,8,3.5,.8,4,3)]
    put("golem_clamp", clamp)

    roll=[b(8,8,8,9,8,9,1),b(8,8,8,9.5,2.5,9.5,0),b(8,10,12.6,6,4,.5,1)]
    for s in (-1,1):
        roll += [b(8+s*2,10,13,1.7,1.7,.45,0),b(8+s*3.7,13,8,2.5,2.2,2.5,0),b(8+s*4,6.4,8,2.4,2.4,5,2)]
    put("panda_roll", roll+ring(y=5.2,r=7,tone=3,h=.4))
    taiji=[]
    for i in range(8):
        a=i*math.pi/4
        taiji += [b(8+math.sin(a)*6.5,8,8+math.cos(a)*6.5,4.2,1.1,3.2,0 if i<4 else 1)]
    taiji += [b(8,8.8,11.2,4,1.2,4,0),b(8,8.8,4.8,4,1.2,4,1),b(8,9.6,11.2,1.3,.45,1.3,1),b(8,9.6,4.8,1.3,.45,1.3,0)]
    put("panda_taiji", taiji+ring(y=7.2,r=8.5,tone=2,h=.45))
    sneeze=[b(8,8,4,5,3,3,0),b(8,8,6,3,2,1,1)]
    for i in range(7):
        x=8+(i-3)*2.2
        sneeze += [b(x,9+i%2*.5,10+abs(i-3)*.6,3.8,.6,5.2,3,("y",22.5 if i<3 else -22.5 if i>3 else 0)),
                   b(x,9.5+i%2*.5,10+abs(i-3)*.6,.65,.55,4.7,2)]
    put("panda_sneeze", sneeze)
    grove=[]
    for x,z in ((1,1),(15,1),(1,15),(15,15)):
        grove+=bamboo(x,6,z,.75)
    put("panda_bamboo", grove+ring(y=5.2,r=8.4,tone=2,h=.45)+flower(8,7.5,8,.6))

    put("enderman_backrift", portal(8,10,8,.9)+[b(6,11,9,1.7,.7,.55,3),b(10,11,9,1.7,.7,.55,3),
        b(8,7.5,11,1.2,1.2,8,2),b(8,7.5,15.6,3,1,2.6,1,("y",45))])
    cargo=[b(8,10,8,6,6,6,0),b(8,13.4,8,5.5,.7,5.5,1),b(8,10,11.3,2.2,2.2,.7,3)]
    for s in (-1,1):
        cargo += [b(8+s*4.3,9.4,8,1.1,7,1.2,2),b(8+s*3.4,6.7,10,2.7,1.1,4.7,1),b(8+s*2.2,8,11,1,3.2,1,3)]
    put("enderman_cargo", cargo)
    shards=[b(8,8,8,4.5,4.5,4.5,0),b(8,11,8,3.7,.7,3.7,3)]
    for i,(x,y,z) in enumerate(((-4,1,-3),(4,2,-1),(-2,-1,5),(3,-2,5),(0,3,2))):
        shards.append(b(8+x,8+y,8+z,2.7,2.3,3,1 if i%2 else 2,("y",22.5 if i%2 else -22.5)))
    put("enderman_shards", shards+[b(8,8,16,.8,.8,7,3)])
    put("enderman_depart", portal(8,11,8,1.05)+[b(8,11,8,3,7,.7,0),b(8,15.2,8,4,2,.8,1),
        b(6.8,15.3,8.6,.9,.5,.3,3),b(9.2,15.3,8.6,.9,.5,.3,3),b(8,6.5,8,1.2,2,.7,2)])
    put("enderman_return", portal(3,10,8,.58)+portal(13,10,8,.58)+ring(y=5.7,r=6.5,tone=3,h=.45)+
        [b(8+s*2.1,6.6,10,1.4,.7,3.2,1,("y",s*22.5)) for s in (-1,1)])
    court=[]
    for x in (0,8,16):
        court += [b(x,8,8,2,10,2,0),b(x,13.3,8,3.3,1,3.3,1),b(x,14.7,8,4,1.3,3,2),b(x,14.7,9.8,1.5,.65,.35,3)]
    put("enderman_court", court+[b(8,4.5,8,19,1,10,2),b(8,16.5,8,20,1,2,0)]+ring(y=5.3,r=8.5,tone=1,h=.4))
    put("enderman_chainstep", portal(2.5,9,5,.45)+portal(13.5,9,12,.45)+
        [b(4+i*2.3,6.5,5+i*1.8,1.1,.55,2.4,3,("y",22.5)) for i in range(4)])

    put("piglin_blackbolt", bolt(size=1.03)+[b(8+s*2.8,8,15,1.4,1.4,5,1,("y",s*22.5)) for s in (-1,1)]+[b(8,8,3,3.2,3.2,1.2,0)])
    trade=[b(8,6.5,8,12,4,8,0),b(8,8.8,8,11,1,7,1),b(8,9.8,8,1,1.1,7,2)]
    trade += bolt(2.8,10.5,8,.36)+[b(8,10.7,8,3.3,3.4,1,1),b(8,10.7,8.6,1.3,2,.4,3)]+crystal(13,11,8,.45,3)
    put("piglin_trade", trade)
    bounty=portal(8,10,8,.72)+[b(8,10,8,6.3,8,.45,1),b(8,12,8.5,3.2,2,.4,0),b(8,8.5,8.5,4.2,.7,.4,2),b(8,6.8,8.5,3,.7,.4,2)]
    put("piglin_bounty", bounty+ring(y=4,r=6.7,tone=3,h=.6))
    payout=[b(8,4.8,3.7,11,3.6,6,0),b(8,6.9,3.7,11.6,.8,6.4,1),b(8,8.6,1,11,3,.9,2),b(8,5,7,2,2,.5,3)]
    for i in range(5):
        payout+=bolt(8+(i-2)*3.6,9+(i%2)*1.3,10,.55)
    put("piglin_payout", payout)
    # The bracket is a shackle-shaped arrowhead, not a transformed target entity.
    cursebolt=bolt(size=.95)+[b(8,8,12,6,1,1,3)]
    for s in (-1,1):
        cursebolt += [b(8+s*3,8,13.6,1,1,4,1),b(8+s*2.2,8,15.7,2.6,1,1,2)]
    put("piglin_cursebolt", cursebolt)
    fireward=[b(8,8,8,9.5,10,1.8,0),b(8,13.8,8,10.7,1.2,2.3,1),b(8,2.2,8,6,1.1,2,2),b(8,8,9.2,4.7,5.4,.6,3)]
    for s in (-1,1):
        fireward += [b(8+s*2.5,8.2,9.5,1.1,4.6,.4,2,("z",s*22.5))]
    put("piglin_fireward", fireward)
    put("piglin_pearl", crystal(size=1.2,tone=3)+ring(y=5.4,r=6.4,tone=1)+ring(y=11.5,r=7.4,tone=2,h=.4))

    put("ghast_truecast", ghost(size=1)+[b(8,9.5,13.5,3,2.8,4,3),b(8,9.5,16,1.6,1.6,2,1)])
    put("ghast_feintcast", ghost(size=1.05,flat=True)+[b(8+s*4.8,12,8,3,1,3.5,0,("z",s*22.5)) for s in (-1,1)]+[b(8,9.2,9.6,3.6,.7,.5,2)])
    updraft=ring(y=10.5,r=6,tone=1,h=1.4)+ring(y=14,r=4,tone=3,h=.6)
    for i in range(8):
        a=i*math.pi/4
        updraft += [b(8+math.sin(a)*5,7.2,8+math.cos(a)*5,.8,5.8,.8,0),b(8+math.sin(a)*5.4,4.7,8+math.cos(a)*5.4,1.7,1.3,1.7,1)]
    put("ghast_updraft", updraft)
    put("ghast_salvocast", ghost(1,10,7,.55)+ghost(8,12,10,.65)+ghost(15,10,7,.55)+
        [b(x,9,13,1.7,1.7,4,3) for x in (1,8,15)])

    globcast=[b(8,8,8,8.3,6.2,8.3,0),b(8,11.5,8,5.8,1.2,5.8,1),b(8,8,13,4.5,3,4,2),b(8,8,15.4,2.2,1.6,1.5,3)]
    put("slime_globcast", globcast+[b(8+s*1.6,9.4,12.7,1.1,.75,.4,3) for s in (-1,1)])
    slam=[b(8,6.5,8,13,2.5,12,0),b(8,8.6,8,10,1.7,9,1),b(8,10.3,8,6.5,1.7,6,2)]
    for i in range(8):
        a=i*math.pi/4
        slam += [b(8+math.sin(a)*7.5,6.2,8+math.cos(a)*7.5,2.8,1.1,2.6,3)]
    put("slime_slam", slam)
    pad=[b(8,5.4,8,14,1.1,14,2),b(8,10,8,12,1.8,12,0),b(8,11.2,8,10.5,.7,10.5,1)]
    for x,z in ((3,3),(13,3),(3,13),(13,13)):
        pad += [b(x,7.1,z,1.9,1.1,1.9,3),b(x,8.4,z,2.5,.5,2.5,1),b(x,6,z,2.5,.5,2.5,1)]
    put("slime_springpadcast", pad)
    put("slime_quiver", ring(y=5.3,r=8.8,tone=0,h=1.3)+ring(y=6.8,r=6.3,tone=1,h=.8)+ring(y=8,r=3.9,tone=3,h=.55)+
        [b(8,10,8,4.7,2.6,4.7,0),b(8,11.6,8,3.2,.6,3.2,1)])

    # Keep the data-pack object strings stable while giving them recognizable bodies.
    fireball=[b(8,8,8,9,9,9,3),b(8,8,8,11.6,4.3,6.4,0),b(8,8,8,6.4,4.3,11.6,2)]
    for s in (-1,1):
        fireball += [b(8+s*4.2,10.6,8,2.2,5.2,2.2,1,("z",s*22.5)),b(8,10.6,8+s*4.2,2.2,5.2,2.2,3,("x",s*22.5)),
                     b(8+s*2,8.6,13,1.6,1.1,.5,2)]
    fireball += [b(8,6.8,13,2.4,1.2,.55,1),b(8,8,2,4,2.3,5,3)]
    result["fireball"]=fireball
    result["glob"]=[b(8,8,8,10,8.5,10,0),b(8,12.7,8,6.8,.9,6.8,1),b(8,8,8,6.5,5.5,6.5,2),
                    b(6,9.8,13.2,1.4,1.2,.45,3),b(10,9.8,13.2,1.4,1.2,.45,3),b(8,7.2,13.2,2,1,.45,1)]
    result["pickup"]=[b(8,7.2,8,11,4.3,9,0),b(8,10,8,7.4,2.1,6,1),b(8,11.6,8,3.5,1.2,3.5,3),
                      b(4,5.7,11.8,2.1,1.2,2,2),b(11.8,5.7,5.2,2.1,1.2,2,2),b(8,8.8,11.3,1.8,.9,.35,3)]
    result["springpad"]=[b(8,8,8,16,1.3,15,2),b(8,9.4,8,12.4,1.1,12,0),b(8,10.8,8,14.5,1.5,13.8,1),
                         b(8,11.8,8,10.8,.5,10.4,3),b(8,12.1,8,4.7,.3,4.7,2,("y",45))]
    for x,z in ((2.5,2.5),(13.5,2.5),(2.5,13.5),(13.5,13.5)):
        result["springpad"].append(b(x,9.2,z,1.5,2.2,1.5,3))
    return result
