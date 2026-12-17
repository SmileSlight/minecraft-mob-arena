"""Author skeletal tracks for the 19 additions. Rerun after changing their cast timings.

Arm angles use the baked shoulder/elbow/wrist pivots, in degrees. Root displacement is
local to the costume. Server motion owns world movement, release timing and damage.
"""
import json
import math
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "src/main/resources"
ASSETS = ROOT / "assets/mobarena"
HEROES = ROOT / "data/mobarena/mobarena/professions"

# The short action bindings also drive hand poses in first-person and prediction.
PROFILES = {
    "evoker": "cast plant cast channel", "witch": "throw cast sweep plant",
    "zombie_villager": "thrust throw guard channel", "illusioner": "bow blink backflip cast",
    "bogged": "bow throw sweep bow", "parched": "bow sweep guard bow",
    "vindicator": "great_slash slam roar great_slash", "husk": "claw pull sweep spin",
    "giant": "slam roar slam uppercut", "creaking": "plant guard shield_charge roar",
    "vex": "thrust levitate slash blink", "hoglin": "uppercut slam shield_charge slam",
    "zoglin": "sweep roar slam roar", "camel_husk": "shield_charge guard uppercut slam",
    "zombie_horse": "slam shield_charge roar levitate", "endermite": "claw blink sweep thrust",
    "shulker": "cast levitate guard pull", "breeze": "throw backflip wingbeat channel",
    "zombie_nautilus": "thrust guard sweep pull",
}
ARCHERS = {"bogged", "parched", "illusioner"}
CASTERS = {"evoker", "witch", "zombie_villager"}
HEAVY = {"giant", "vindicator", "creaking", "husk"}
HOOVES = {"camel_husk", "zombie_horse", "hoglin", "zoglin"}
HUMAN = CASTERS | ARCHERS | HEAVY | {"vex"}
MELEE = HEAVY | HOOVES | {"vex", "endermite"}
CLIPS = {}


def read(file):
    return json.loads(file.read_text(encoding="utf-8"))


def write(file, data):
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


def t(rx=0, ry=0, rz=0, x=0, y=0, z=0):
    return rx, ry, rz, x, y, z


REST = t()


def scaled(pose, strength):
    return {bone: tuple(k * strength for k in tr) for bone, tr in pose.items()}


def interpolate(a, b, amount):
    return {key: tuple(x + (y-x)*amount for x,y in zip(a.get(key, REST), b.get(key, REST)))
            for key in sorted(a.keys() | b.keys())}


def frame(ms, transform, easing):
    values = [round(n, 2) if abs(n) >= .005 else 0 for n in transform]
    row = dict(timeMs=ms, easing=easing)
    if any(values[:3]):
        row["rot"] = values[:3]
    if any(values[3:]):
        row["pos"] = values[3:]
    return row


def emit(hero, name, layer, rows, notifies=()):
    duration = rows[-1][0]
    mask = "UPPER_BODY" if layer == 3 and hero in HUMAN else "FULL_BODY"
    tracks = {}
    for bone in sorted({b for _, pose, _ in rows for b in pose}):
        keys = [frame(ms, pose.get(bone, REST), easing) for ms, pose, easing in rows]
        assert all(a["timeMs"] < b["timeMs"] for a,b in zip(keys, keys[1:])), (hero, name)
        if any("rot" in k or "pos" in k for k in keys):
            tracks[bone] = keys
    clip = dict(id=f"{hero}/{name}", durationMs=duration, layer=layer, mask=mask,
                loop=layer == 1, notifies=list(notifies), bones=tracks)
    CLIPS[hero, name] = clip


def action(hero, name, load, impact, follow, socket, *, brace=False, blade=False, landing=False):
    """Set release on the weapon contact or spell telegraph, then animate the free tail."""
    basic = name.startswith("attack")
    if basic:
        duration = 850 if hero in HEAVY | HOOVES else 700
        contact = round(.34 * duration)
        active = 85
    else:
        skill = read(HEROES / (hero+".json"))["skills"][name]
        pres = skill["presentation"]
        fp = pres["frameProfile"]
        wind = fp.get("windupMs", fp["windupTicks"] * 50)
        active = fp.get("activeMs", fp.get("activeTicks",1) * 50)
        recovery = fp.get("animRecoveryMs", (pres.get("castRecovery",0)+fp.get("cancelableTicks",0))*50)
        total = wind+active+recovery
        contact = max(wind, 90)
        if landing:
            contact = max(contact, pres["castWindup"] * 50 + skill["travel"]["ticks"] * 50)
            active = 90
        duration = max(580, contact+active+200, total)
    # Keep a compact anticipation in short casts, hold the loaded pose on long telegraphs.
    apex = contact - min(round(.45*contact), 130)
    rise = round(apex*.54)
    if landing:
        rise = min(140, rise)
    after = contact + max(60, round(active*.8))
    settle = after + round((duration-after)*.46)
    rows = [(0, scaled(load,.28), "LINEAR"),
            (rise, scaled(load, .82 if landing else .65), "EASE_OUT"),
            (apex, load, "EASE_IN_OUT"),
            (contact, impact, "EASE_IN_OUT"),
            (after, follow, "EASE_OUT"),
            (settle, interpolate(follow, load, .28), "EASE_IN_OUT"),
            (duration, scaled(load, .19), "EASE_OUT")]
    events = []
    if blade:
        events.append(dict(timeMs=apex, type="TRAIL_ON", payload="width=0.82"))
    if socket == 'dust':
        events.append(dict(timeMs=contact, type="DUST_PUFF"))
    elif socket:
        events.append(dict(timeMs=contact, type="SOCKET_VFX", payload="socket="+socket))
    if blade:
        events.append(dict(timeMs=min(after+55,contact+175), type="TRAIL_OFF"))
    emit(hero, name, 4 if brace else 3, rows, events)


RH, LH, TIP = "RightHandSocket", "LeftHandSocket", "WeaponTip"
CHEST, MOUTH = "ChestSocket", "MouthSocket"


def limb(side, angles):
    # Pitch, yaw, roll, elbow flex, forearm yaw, wrist pitch, wrist roll.
    p, y, r, e, by, w, roll = (*angles, *(0 for _ in range(7-len(angles))))
    return {"upper_arm_"+side:t(p, y, r), "forearm_"+side:t(e, by), "hand_"+side:t(w,0,roll)}


def humanoid(pitch, yaw, roll, arm, off, *, knee=0, look=0, step=0):
    result = {"spine":t(.5*pitch, yaw*.35, roll*.4), "chest":t(.5*pitch,yaw*.65,roll*.6),
              "head":t(-pitch*.67+look, -yaw*.75, -roll*.36),
              **limb("r", arm), **limb("l", off)}
    if knee or step:
        sink = .76 * (1 - math.cos(math.radians(knee*.53))) * 12
        result.update(pelvis=t(0,yaw*.16,0,x=step*.02,y=sink,z=-abs(step)*.03),
                      thigh_l=t(-.53*knee-step,0,-5), thigh_r=t(-.53*knee+step,0,5),
                      shin_l=t(knee+.27*step), shin_r=t(knee-.27*step),
                      foot_l=t(-.4*knee+.6*step), foot_r=t(-.4*knee-.6*step))
    return result


def archery(hero):
    # Solved on MultiJointHumanoidRig's 6 + 4 px arms and item wrist basis.
    # Right fingertips follow the nock at -3.95, -5.66, -7.67 px along
    # the bow's local X axis, scaled .88 by v14_weapons.display.
    # The two bracing styles interpolate between low and upright carry.
    brace = {"bogged":0, "illusioner":.45, "parched":1}[hero]
    nock = interpolate(
        humanoid(-2.8,26.8,4.8,(-99.6,-35.4,43.7,-40.6,-11.6,11),(-64.5,13.8,2.8,-2,-2.7,2.1,-38.5)),
        humanoid(-3,30.4,5,(-100.4,-37.3,41.8,-38,-10.8,11),(-61.4,10.8,9.6,-8.5,-6.3,-.8,-41.4)),
        brace)
    draw = interpolate(
        humanoid(-3.5,30.5,5.7,(-101.7,-35.2,43,-56.9,-13.6,11),(-74.2,6.7,-6.4,-4.4,-.4,1.7,-35)),
        humanoid(-3.7,34.3,6.1,(-102.5,-37.2,41.2,-53.7,-13,11),(-72.3,4.5,-.3,-9.8,-4.3,-.7,-37.3)),
        brace)
    release = interpolate(
        humanoid(-4.5,33.7,4.5,(-103.7,-34.5,42.7,-75.9,-15.3,11),(-80.8,.4,-10,-3.1,-.6,3.1,-32.2)),
        humanoid(-4.8,37.8,5.1,(-104.1,-36.6,41,-72.5,-14.6,11),(-79.8,-1.8,-4.3,-7.7,-4.6,.9,-34.4)),
        brace)
    recoil = humanoid(-8,36+5*brace,3,(-91,-27,62,-96,-15,15),(-81,-4,-12,-5,3,2,-28))
    emit(hero,"attack",3,[
        (0,scaled(nock,.27),"LINEAR"), (70,nock,"EASE_OUT"), (119,draw,"EASE_IN_OUT"),
        (172,release,"EASE_IN_OUT"), (238,release,"LINEAR"), (305,recoil,"EASE_OUT"),
        (452,interpolate(recoil,nock,.52),"EASE_IN_OUT"), (700,scaled(nock,.22),"EASE_OUT")
    ],[dict(timeMs=238,type="SOCKET_VFX",payload="socket="+LH)])
    # Preserve both hands' relative transform while aiming the entire upper body.
    # Apply pitch around model X to the canted spine's ZYX Euler rotation, then
    # solve back to ZYX. The arrow always travels forwards even at high elevation.
    def aim(pose, elevation, cant):
        x, y, z = (math.radians(v) for v in pose["spine"][:3])
        z += math.radians(cant)
        p = math.radians(-elevation)
        c, s = math.cos, math.sin
        z1 = math.atan2(c(p)*s(z)*c(y)+s(p)*s(y), c(z)*c(y))
        y1 = math.asin(c(p)*s(y)-s(p)*s(z)*c(y))
        x1 = math.atan2(s(p)*(s(z)*s(y)*s(x)+c(z)*c(x))+c(p)*c(y)*s(x),
                        s(p)*(s(z)*s(y)*c(x)-c(z)*s(x))+c(p)*c(y)*c(x))
        aimed = pose.copy()
        aimed["spine"] = t(*map(math.degrees,(x1,y1,z1)))
        h = pose["head"]
        aimed["head"] = t(h[0]+elevation*.54,h[1],h[2]-cant*.65)
        return aimed

    for name, elevation, cant in {
        "bogged":[("q",1,2), ("w",21,9), ("e",-6,-24), ("r",31,-7)],
        "parched":[("q",3,-5), ("w",-3,24), ("r",7,5)],
        "illusioner":[("q",-1,16)],
    }[hero]:
        skill = read(HEROES / (hero+".json"))["skills"][name]
        pp = skill["presentation"]
        fp = pp["frameProfile"]
        wind = fp.get("windupMs",fp["windupTicks"]*50)
        active = fp.get("activeMs",fp["activeTicks"]*50)
        tail = fp.get("animRecoveryMs",(pp["castRecovery"]+fp["cancelableTicks"])*50)
        duration = max(580,wind+active+tail)
        ready = aim(release,elevation,cant)
        kick = aim(recoil,elevation+4,cant*1.14)
        emit(hero,name,3,[
            (0,scaled(nock,.42),"LINEAR"),
            (round(.25*wind),aim(nock,elevation*.31,cant*.4),"EASE_OUT"),
            (round(.54*wind),aim(draw,elevation*.71,cant*.79),"EASE_IN_OUT"),
            (round(.82*wind),ready,"EASE_IN_OUT"),
            (wind,ready,"LINEAR"),
            (wind+100,kick,"EASE_OUT"),
            (wind+round(.61*(duration-wind)),interpolate(kick,nock,.64),"EASE_IN_OUT"),
            (duration,scaled(nock,.22),"EASE_OUT"),
        ],[dict(timeMs=wind,type="SOCKET_VFX",payload="socket="+LH)])
    if hero == "parched":
        action(hero,"e",
               humanoid(13,-25,2,(-70,-42,0,-70),(-56,38,-20,-49)),
               humanoid(-14,0,0,(-40,30,58,-55),(-120,4,-24,-23),look=-15),
               humanoid(-5,-18,3,(-18,-28,36,-58),(-70,20,-2,-17)),CHEST)
    if hero == "illusioner":
        action(hero,"w",
               humanoid(18,-10,0,(-82,-37,3,-85),(-68,39,0,-45)),
               humanoid(6,32,-12,(-45,51,64,-41),(-14,52,-50,-38)),
               humanoid(-5,52,-7,(-22,-5,26,-21),(26,-8,-58,-42)),RH)
        action(hero,"e",
               humanoid(18,27,13,(-41,25,34,-48),(-51,12,-32,-48),knee=38,step=11),
               humanoid(-12,-15,-2,(-84,-40,13,-16),(-74,41,-10,-9),knee=19,step=-14),
               humanoid(-9,-49,-10,(-15,15,56,-46),(-78,18,-24,-23),knee=26,step=18),CHEST,brace=True)
        action(hero,"r",
               humanoid(-13,-8,4,(-100,-31,32,-47),(-110,28,-11,-21),look=-17),
               humanoid(19,14,-8,(-88,-12,11,-6),(-31,14,-35,-45),knee=37,step=13),
               humanoid(15,22,-1,(-46,-7,32,-11),(-9,18,-60,-27),knee=26,step=6),RH,brace=True)


def mages(hero):
    # Caster gestures are differentiated by handle arc, guiding hand and stance.
    # Each line gives a preparatory pose, release and follow-through.
    a = humanoid
    if hero == "evoker":
        rows = [
            (a(-4,-28,4,(-57,21,29,-59),(-28,11,-29,-28)),
             a(12,19,-4,(-82,-12,18,-20),(-14,-20,-48,-38)),
             a(8,31,4,(-56,1,24,-25),(8,-9,-32,-22)), TIP),
            (a(-12,-30,5,(-118,24,24,-38),(-52,25,-30,-55)),
             a(17,18,-4,(-60,-18,12,-11),(-69,12,-13,-19)),
             a(24,30,-5,(-32,-19,14,-17),(-37,40,-33,-35)), "dust"),
            (a(9,27,0,(-34,28,43,-50),(-26,-12,-29,-54)),
             a(-12,-12,7,(-133,2,23,-16),(-135,0,-23,-14),look=-20),
             a(-7,-3,4,(-95,28,44,-18),(-91,-31,-45,-19)), LH),
            (a(12,-4,-6,(-57,-40,7,-74),(-44,36,-12,-54)),
             a(-4,27,4,(-72,32,44,-14),(-67,-35,-49,-11)),
             a(4,46,14,(-38,42,64,-9),(-35,-35,-68,-15)), CHEST),
            (a(-19,0,0,(-126,18,19,-25),(-126,-18,-19,-25),knee=14,look=-26),
             a(24,1,0,(-58,-18,12,-9),(-58,18,-12,-9),knee=55,look=11),
             a(30,0,0,(-32,-29,8,-10),(-32,29,-8,-10),knee=46), "dust")]
    elif hero == "witch":
        rows = [
            (a(-4,-46,5,(-28,29,21,-68),(-55,17,-27,-31)),
             a(7,10,-7,(-75,-18,18,-23,0,-19),(-15,-21,-49,-44)),
             a(15,27,-13,(-39,-43,12,-24,0,-35),(-9,-21,-35,-23)), TIP),
            (a(-10,20,9,(-27,15,30,-55),(-118,-23,-36,-59)),
             a(15,-26,-5,(-26,21,42,-44),(-90,14,-21,-7)),
             a(22,-49,10,(12,34,24,-24),(-44,35,-9,-17)), LH),
            (a(14,-13,9,(-56,-11,13,-55),(-41,26,-8,-65)),
             a(-11,-16,6,(-117,8,19,-10),(-78,-15,-36,-24),look=-13),
             a(-8,10,-7,(-85,22,30,-41),(-51,-31,-51,-35)), TIP),
            (a(20,39,-10,(-90,-44,6,-26),(-53,41,0,-44)),
             a(-10,1,3,(-44,23,56,-21),(-52,-24,-64,-10)),
             a(-16,-24,-6,(-23,31,72,-18),(-9,-45,-78,-8)), CHEST),
            (a(-10,-42,15,(-133,20,32,-29),(-67,3,-15,-18),knee=18),
             a(16,17,-14,(-98,-21,13,-16),(-66,8,-14,-18),knee=37,step=17),
             a(25,36,-9,(-56,-31,6,-13),(-42,-22,-41,-14),knee=34,step=14), TIP)]
    else:
        rows = [
            (a(5,17,-3,(-38,-18,16,-56),(-51,32,-28,-66)),
             a(7,-17,5,(-18,15,11,-58),(-84,18,-14,-9)),
             a(14,-29,7,(-9,22,21,-53),(-68,23,-8,-13)), LH),
            (a(8,-29,6,(-51,11,32,-52),(-61,3,-41,-31)),
             a(5,31,-6,(-89,-13,8,-7),(-17,4,-33,-49)),
             a(8,44,-6,(-64,-29,16,-8),(-8,-30,-38,-29)), TIP),
            (a(-5,31,8,(-47,-11,11,-38),(-50,-41,-46,-98)),
             a(-8,-21,2,(-14,16,24,-73),(-102,27,-17,-7)),
             a(6,-34,-7,(-12,11,38,-36),(-65,47,-17,-9)), LH),
            (a(14,12,-2,(-45,-27,10,-65),(-35,23,-11,-76)),
             a(6,1,0,(-89,1,29,-8),(-93,-12,-24,-7)),
             a(-8,8,6,(-72,31,45,-12),(-70,-38,-43,-11)), TIP),
            (a(23,0,0,(-26,-15,5,-76),(-27,13,-6,-72),knee=43,look=21),
             a(-8,0,0,(-144,5,12,-18),(-139,-8,-21,-15),knee=12,look=-23),
             a(-5,0,0,(-87,19,48,-33),(-89,-15,-57,-16),knee=18,look=-7), CHEST)]
    for name, poses in zip(("attack","q","w","e","r"), rows):
        action(hero,name,*poses,brace=name=="r")


def slash(hero, name, wind, hit, exit, socket=RH, blade=False, brace=False):
    action(hero, name, wind, hit, exit, socket, blade=blade, brace=brace)


def infantry(hero):
    a = humanoid
    if hero == "vindicator":
        # Single-hand cross-cuts alternate, the off arm braces the haft on heavy strikes.
        slash(hero,"attack_1",
              a(-7,-47,14,(-99,20,43,-29),(-41,38,-5,-55)),
              a(11,29,-4,(-72,-9,6,-12),(-31,-21,-42,-24)),
              a(14,41,-11,(-39,-38,7,-19),(12,-34,-49,-24)),TIP,True)
        slash(hero,"attack_2",
              a(16,43,-10,(-42,-48,9,-40),(-16,-33,-36,-21)),
              a(-5,-5,4,(-86,17,18,-7),(-29,21,-34,-31)),
              a(-7,-43,11,(-85,38,44,-34),(-46,11,-9,-57)),TIP,True)
        slash(hero,"q",
              a(4,-65,18,(-67,34,69,-19),(-51,45,2,-71),knee=31,step=10),
              a(10,22,-4,(-83,-4,5,-7),(-64,15,0,-21),knee=28,step=21),
              a(14,73,-11,(-61,-19,19,-33),(-32,4,-6,-42),knee=33,step=26),TIP,True,True)
        slash(hero,"w",
              a(-18,-27,8,(-144,-14,14,-44),(-119,32,0,-46),knee=11,look=-12),
              a(32,14,-6,(-69,-9,9,-10),(-74,28,1,-11),knee=49,step=13),
              a(40,20,-9,(-56,-10,9,-18),(-56,27,2,-21),knee=57,step=13),"dust",True,True)
        slash(hero,"e",
              a(14,-18,4,(-68,-21,1,-71),(-55,25,14,-63)),
              a(-12,5,-2,(-124,29,34,-26),(-46,-11,-67,-45),look=-14),
              a(-6,12,8,(-97,22,45,-26),(-18,-15,-54,-27)),CHEST)
        slash(hero,"r",
              a(-22,-48,18,(-153,19,36,-25),(-121,40,-5,-27),knee=15,look=-12,step=-10),
              a(26,26,-9,(-83,-1,4,-10),(-79,30,2,-12),knee=41,step=24),
              a(37,55,-13,(-51,-18,13,-20),(-49,15,-15,-26),knee=48,step=26),"dust",True,True)
        return
    if hero == "vex":
        slash(hero,"attack_1",
              a(-7,-51,12,(-63,34,52,-61),(-70,16,-31,-37)),
              a(17,35,-8,(-89,-17,10,-6),(17,-1,-41,-31)),
              a(21,56,-11,(-61,-39,11,-21),(31,-7,-42,-29)), TIP,True)
        slash(hero,"attack_2",
              a(18,31,-6,(-61,-39,11,-21),(31,-7,-42,-29)),
              a(8,-10,8,(-87,11,17,-14),(-5,16,-47,-20)),
              a(-13,-38,13,(-104,33,34,-17),(-51,-21,-17,-41)), TIP,True)
        slash(hero,"q",
              a(-14,-53,11,(-23,16,40,-72),(-73,21,-7,-11)),
              a(17,23,4,(-109,-9,14,-8),(44,4,-33,-14)),
              a(30,32,-13,(-101,5,22,-21),(67,-11,-37,-12)), TIP,True)
        slash(hero,"w",
              a(-7,13,-4,(-41,22,51,-49),(-39,-23,-56,-52)),
              a(22,-21,14,(-45,-34,4,-91),(-41,35,0,-82)),
              a(-21,-39,-17,(-23,19,78,-41),(-19,-17,-79,-43)),CHEST)
        slash(hero,"e",
              a(-5,44,-19,(-101,-39,2,-17),(10,-19,-26,-29)),
              a(9,-13,14,(-86,12,11,-7),(-57,13,-26,-12)),
              a(23,-65,21,(-31,47,63,-11),(-81,11,-17,-23)),TIP,True)
        slash(hero,"r",
              a(-12,-65,-8,(-138,21,30,-47),(-61,8,-36,-22)),
              a(35,34,-18,(-102,-21,8,-9),(36,9,-57,-23)),
              a(40,77,14,(-32,-24,21,-24),(31,-25,-37,-31)),TIP,True)
        return
    # Punch, rake and timber-arm swipe vary in reach, rotation and guard width.
    sweep, curl, body = {"creaking": (54,12,12), "giant": (32,49,7), "husk": (39,32,17)}[hero]
    for i, side in enumerate((1,-1),1):
        def fist(lean,twist,pitch,yaw,spread,bend,off):
            striking = (pitch, side*yaw, side*spread, bend)
            counter = (off, side*21,-side*sweep*.64,-curl)
            return a(lean,side*twist,side*lean*.32, *( (striking, counter) if side>0 else (counter,striking) ))
        slash(hero,"attack_"+str(i),fist(body-8,-36,-46,17,sweep,-curl-24,-54),
              fist(body+6,18,-87,-11,12,-13,8),fist(body+9,39,-54,-18,23,-20,14), RH if side>0 else LH)
    if hero == "husk":
        slash(hero,"q",
              a(9,-35,11,(-45,39,52,-51),(-57,-28,-45,-42)),
              a(29,12,-4,(-94,-12,4,-11),(-83,28,-4,-23)),
              a(6,2,4,(-61,-36,2,-68),(-58,35,1,-57)), RH)
        slash(hero,"w",
              a(26,-26,-6,(-51,-21,2,-13),(-45,13,-8,-9),knee=37),
              a(-11,1,0,(-99,28,21,-26),(-99,-28,-21,-26),knee=23,look=-8),
              a(-13,12,-8,(-129,37,46,-31),(-96,-38,-59,-37),knee=16), "dust",brace=True)
        slash(hero,"e",
              a(11,48,7,(-73,-40,3,-34),(-13,11,-42,-26)),
              a(-5,-7,2,(-69,12,34,-28),(-80,-6,-43,-21)),
              a(19,-51,-13,(-31,40,61,-52),(-48,38,-14,-52)),LH)
        slash(hero,"r",
              a(19,-22,4,(-36,-28,-3,-81),(-52,42,9,-38),knee=39),
              a(-16,19,-19,(-127,17,47,-18),(-89,-32,-47,-28),knee=12,look=-8),
              a(-4,52,-9,(-69,-14,38,-14),(11,-39,-74,-27),knee=26),CHEST,brace=True)
    elif hero == "creaking":
        slash(hero,"q",
              a(11,18,7,(-49,14,44,-65),(-35,-31,-64,-39)),
              a(27,-28,16,(21,22,46,-43),(-80,17,-6,-10)),
              a(31,-40,11,(16,44,56,-25),(-55,24,-17,-12)),LH)
        slash(hero,"w",
              a(-8,-17,-8,(-75,35,66,-32),(-34,-15,-71,-36)),
              a(11,7,12,(-54,-41,5,-62),(-73,39,4,-27)),
              a(15,5,8,(-60,-44,3,-54),(-68,37,-1,-21)),CHEST)
        slash(hero,"e",
              a(-11,-38,7,(-31,41,42,-48),(-71,7,-27,-20),knee=43,step=-17),
              a(24,30,-18,(-95,-5,9,-8),(24,-11,-49,-26),knee=30,step=19),
              a(18,47,-11,(-82,15,19,-19),(38,-5,-44,-31),knee=27,step=22), RH,brace=True)
        slash(hero,"r",
              a(22,-7,-6,(-46,-26,2,-78),(-72,39,-7,-51),knee=45,look=11),
              a(-15,12,8,(-138,26,54,-23),(-87,-35,-69,-36),knee=17,look=-18),
              a(-11,22,14,(-123,15,21,-43),(-64,-18,-55,-11),knee=24,look=-7),CHEST,brace=True)
    else:
        slash(hero,"q",
              a(-18,-33,10,(-147,7,19,-26),(-68,4,-24,-37),knee=12,step=-8),
              a(29,17,-12,(-69,-18,18,-15),(-39,12,-48,-41),knee=42,step=21),
              a(36,23,-16,(-57,-16,13,-18),(-19,3,-51,-21),knee=49,step=21),"dust",brace=True)
        slash(hero,"w",
              a(-18,-19,13,(-65,27,57,-54),(-17,19,-39,-43)),
              a(13,2,5,(-24,-36,1,-112,-25),(-42,18,-24,-29)),
              a(-12,24,-5,(-36,-9,38,-57),(-25,41,-5,-107,23)), CHEST)
        slash(hero,"e",
              a(-4,-26,-13,(-67,21,51,-47),(-64,-26,-41,-39),knee=54,step=-37),
              a(27,19,18,(8,26,28,-49),(-81,-21,-24,-12),knee=48,step=22),
              a(30,26,10,(-32,13,41,-31),(-49,-11,-41,-21),knee=56,step=14),"dust",brace=True)
        slash(hero,"r",
              a(-21,-8,-3,(-137,3,31,-35),(-137,-8,-34,-29),knee=17,look=-21),
              a(33,6,2,(-73,-12,14,-9),(-73,12,-14,-9),knee=54,look=13),
              a(38,0,0,(-53,-22,18,-11),(-53,22,-18,-11),knee=62),"dust",brace=True)


def quadruped(hero):
    # Angles: back bank, neck, skull yaw, jaw, foreleg pitch, knee flex and weight transfer.
    def animal(bank, neck, yaw, jaw, reach=0, knee=0, dip=0, lead=0):
        pose = {"body":t(0,0,bank,y=dip), "neck":t(neck,yaw*.32,-bank*.46),
                "head":t(neck*.23,yaw*.68,-bank*.15), "jaw":t(jaw),
                "tail_0":t(-neck*.46,-yaw*.74,bank*.60)}
        if knee or reach:
            for side, direction in (("left",1),("right",-1)):
                pose[side+"_front_leg"] = t(reach+lead*direction, 0, -direction*6)
                pose[side+"_front_knee"] = t(knee-lead*direction*.35)
                pose[side+"_hind_leg"] = t(-.26*reach,0,-direction*4)
                pose[side+"_hind_knee"] = t(-.58*knee)
        return pose
    for i,s in enumerate((1,-1),1):
        if hero == "zombie_horse":
            load = animal(-7*s, -22, -10*s, 18, -41, 43,-1.2,18*s)
            hit = animal(8*s, 18, 8*s, 11, -22, 12, .25,-19*s)
            after = animal(4*s, 25, 10*s, 8, -5,14,.7,0)
        elif hero == "camel_husk":
            load = animal(-6*s, -11, -14*s, 9, -27, 31,-.72,-17*s)
            hit = animal(4*s, 14, 6*s, 17, -28, 8, .31,24*s)
            after = animal(6*s, 18, 7*s, 11, -8, 15,.53,-7*s)
        elif hero == "zoglin":
            load,hit,after = (animal(-12*s,8,-22*s,31), animal(4*s,2,18*s,2),animal(15*s,9,26*s,13))
        else:
            load,hit,after = (animal(-8*s,21,-27*s,24), animal(6*s,-8,9*s,4),animal(11*s,-17,21*s,8))
        action(hero, "attack_"+str(i),load,hit,after,"dust" if hero in ("zombie_horse", "camel_husk") else MOUTH)
    # Braced rush, roaring guard and weight-bearing slam each use a different footfall.
    motions = {
        "hoglin":[
            ((-7,31,-20,15,-17,25,1), (6,-17,8,31,-27,24,-1), (11,-27,18,19,-8,12,-1.2)),
            ((4,-16,7,12,-33,35,-1), (0,29,0,23,-5,9,1.25), (-2,35,0,11,-8,19,1.4)),
            ((-6,-13,-16,17,-25,23,-.8,13), (6,19,2,7,-14,12,.5,22), (0,10,0,9,-9,18,.24,-19)),
            ((-7,31,-17,14,-35,37,1.2), (6,-21,2,34,-46,21,-1.2), (2,-34,12,19,-28,33,-1.4))],
        "zoglin":[
            ((-14,8,-48,33),(3,4,14,4),(15,-6,47,10)),
            ((7,26,18,7),(-12,-22,-18,36),(-7,-17,-27,24)),
            ((4,-22,-7,29,-54,42,-.7,8), (1,27,0,8,-8,17,1.15),(-4,31,7,16,-11,23,1.45)),
            ((12,21,24,3,-14,19,.7), (-7,-26,-6,38,-43,38,-1.5), (-15,-20,-21,34,-21,21,-1))],
        "camel_husk":[
            ((-11,-16,-14,18,-32,33,-1,14),(5,17,6,11,-25,19,.24,-18),(3,11,-3,12,-11,13,.28,21)),
            ((3,17,8,9), (1,-18,-4,23),(-5,-25,-12,16)),
            ((-7,-22,4,19,-54,52,-1.4,13),(4,-13,-10,14,-73,12,-1,8),(4,17,-7,9,-24,27,.2,-12)),
            ((-6,-19,10,14,-59,44,-1.2,7),(0,19,0,8,-18,9,1.1),(2,24,-5,9,-14,23,1.4))],
        "zombie_horse":[
            ((6,-18,16,9,-44,37,-1.15,17),(-3,15,-4,14,-15,8,1,-5),(-5,23,-9,19,-7,16,1.33)),
            ((7,-14,14,19,-24,28,-.61,-18), (-7,19,2,7,-21,24,.8,19), (5,8,-6,11,-14,13,.41,-19)),
            ((-6,9,12,9),(4,-19,-13,27),(7,-25,-16,23)),
            ((7,24,15,7,-21,16,1.2),(-9,-31,-14,34,-39,42,-1.4,-13),(11,-17,24,24,-35,24,-.7,19))]
    }
    for k, row in zip("qwer",motions[hero]):
        fall = (hero,k) in {("zoglin","e"), ("camel_husk","r")}
        stamp = fall or (hero,k) in {("zombie_horse","q"),("hoglin","w"),("hoglin","r")}
        action(hero,k,*(animal(*x) for x in row),"dust" if stamp else MOUTH,
               brace=len(row[0])>4,landing=fall)



def mite(hero):
    # One wave from rear shell to mandibles. Side bends are local to each carapace plate.
    def coil(tilt, turn, open_jaw, pitch, bunch):
        pose = {"head":t(pitch,turn,tilt, z=-.4*bunch),
                "jaw_left":t(pitch*.15,-open_jaw,3), "jaw_right":t(pitch*.15,open_jaw,-3),
                "antenna_left":t(-pitch*.56,-turn*.42), "antenna_right":t(-pitch*.56,turn*.42)}
        prior = REST
        for i in range(7):
            u = i/6
            v = math.sin(u*math.pi)
            # Consecutive plates are parented. Apply the change in slope at each joint
            # so the head can bite down without driving the last five feet underground.
            target = t(-pitch*.22*(1-2*u), turn*.43*(1-2*u), tilt*.46*(1-u),
                       x=turn*.024*v, y=-v*bunch*.62, z=(.5-u)*bunch)
            pose["segment_"+str(i)] = tuple(a-b for a,b in zip(target, prior))
            prior = target
            pose["crest_"+str(i)] = t(-bunch*5*v,tilt*.26*v)
        for side, n in (("left",-1),("center",0),("right",1)):
            pose["tail_"+side] = t(-pitch*.48,turn*.74+n*bunch*5,-tilt)
        return pose
    patterns = {
        "attack_1": [(-7,-18,21,-9,1.4), (6,6,1,18,-.5), (9,11,5,12,.18)],
        "attack_2": [(9,19,22,10,1.25), (-5,-9,1,-11,-.5), (-7,-14,6,-6,.18)],
        "q": [(0,-6,28,-22,1.65),(-3,2,2,14,-.83),(4,7,3,23,.22)],
        "w": [(3,11,5,21,1.72),(-17,-9,14,-21,-.54),(8,-4,9,2,.88)],
        "e": [(-12,-31,18,16,.79),(8,9,27,-8,-.35),(16,33,6,-11,.58)],
        "r": [(21,24,26,19,1.73),(-9,-14,1,-21,-.85),(-22,-27,6,-3,.14)]
    }
    for name, phases in patterns.items():
        action(hero,name,*(coil(*b) for b in phases), MOUTH,brace=name in ("r","w"))


def shell(hero):
    def hinge(gap, tilt, yaw, extension, spread):
        return {"lid": t(tilt,yaw*.35,-tilt*.24,y=-gap), "shell":t(-tilt*.21,-yaw*.13),
                "head":t(tilt*.51,yaw,z=-extension,y=-gap*.23),
                "guard_left":t(0,-spread*.5,-spread,x=gap*.14),
                "guard_right":t(0,spread*.5,spread,x=-gap*.14)}
    for name, stages in {
        "attack": [(-2.1,1,-7,-.5,1),(2.8,-7,2,1.6,15),(1.8,4,7,.8,8)],
        "q": [(-2.8,2,-20,-1.7,0),(3.6,-9,6,2.1,23),(2.3,3,17,1.4,12)],
        "w": [(-3.4,0,0,-1.1,1),(4,-14,0,1.4,37),(3.6,-10,0,1.1,25)],
        "e": [(2.1,-9,5,.5,24),(-4,0,0,-1.4,-11),(-3.6,0,-5,-1.35,-7)],
        "r": [(3.5,-6,-25,.1,39),(-2.3,2,16,-.6,5),(-3.8,0,1,-1.2,-5)]
    }.items():
        action(hero,name,*(hinge(*s) for s in stages),MOUTH if name in ("attack","q") else CHEST)


def gust(hero):
    def sweep(lean,yaw,bank,right,left,compress):
        return {"core":t(lean,yaw,bank,y=compress), "head":t(-lean*.65,-yaw*.38,-bank*.3,y=compress*.7),
                "arm_right":t(*right,y=compress*.8), "arm_left":t(*left,y=compress*.8),
                "vortex_0":t(0,0,bank*.33,y=compress*.66),
                "vortex_1":t(0,0,bank*.21,y=compress*.36),
                "vortex_2":t(0,0,bank*.11,y=compress*.19)}
    rows = [
        ((-5,-24,10,(-24,39,22),(-46,23,-28),.33),(11,17,-8,(-86,-11,19),(4,-23,-41),-.75),
         (6,26,-6,(-68,-25,20),(12,-22,-26),-.15)),
        ((-9,-43,14,(-56,49,45),(-60,34,-21),.57),(15,11,-11,(-79,-21,22),(-67,19,-16),-.72),
         (9,47,-3,(-49,-42,13),(11,-28,-46),-.18)),
        ((11,13,-10,(-44,-18,11),(-44,22,-11),1.04),(-11,0,4,(-82,25,31),(-82,-25,-31),-1.6),
         (-7,5,11,(-25,38,66),(-18,-25,-62),-.86)),
        ((-14,29,-7,(-86,-5,21),(-40,-16,-28),.9),(25,-16,13,(21,29,31),(-101,12,-8),-.8),
         (15,-32,23,(48,34,44),(-82,6,-18),-.24)),
        ((15,0,0,(-27,-17,5),(-27,17,-5),1.49),(-14,18,11,(-132,3,33),(-143,-9,-41),-2.05),
         (-8,-21,-16,(-101,26,61),(-95,-23,-74),-1.06))]
    for name, poses in zip(("attack","q","w","e","r"),rows):
        action(hero,name,*(sweep(*stage) for stage in poses),LH if name=="e" else RH,brace=name in ("e","w","r"))


def tentacle(i, bend, fan, swirl):
    d = (i-2.5)/2.5
    return {f"tentacle_{i}":t(bend, -fan*d+swirl, d*fan*.3),
            f"tentacle_{i}_mid":t(-bend*.48, d*fan*.42+swirl*.55,0),
            f"tentacle_{i}_tip":t(-bend*.58, d*fan*.29+swirl*.45,0)}


def nautilus(hero):
    def pulse(tilt, turn, bend, fan, swirl):
        p = {"head":t(tilt,turn,-turn*.45,z=bend*.037), "body":t(0,0,turn*.18)}
        for i in range(6):
            phase = (1 - abs((i-2.5)/3))*.32
            p.update(tentacle(i,bend*(1-phase),fan,swirl*(1-phase)))
        return p
    for name, poses in {
        "attack":[(-5,-6,18,8,5),(6,0,-25,-9,-2),(1,4,-12,4,-3)],
        "q":[(7,-15,22,12,-19),(-8,3,-34,-15,13),(-12,10,-21,7,18)],
        "w":[(12,3,16,-6,-7),(-22,-2,-25,30,2),(-14,0,-17,34,9)],
        "e":[(-5,21,17,-7,15),(3,-3,-31,33,-7),(7,-22,-18,43,-18)],
        "r":[(-18,-20,-26,31,-19),(16,11,20,-14,24),(11,17,27,-8,9)]
    }.items():
        action(hero,name,*(pulse(*row) for row in poses), MOUTH if name in ("attack","q") else LH)


def gait(hero, kind, angle):
    """Additive detail on the locomotion layer. Travel drives feet, age drives hovering."""
    run = kind == "move"
    ready = kind == "ready"
    breath, lag = math.sin(angle), math.sin(angle-.76)
    if hero in HOOVES:
        h = {"camel_husk":1.25, "zombie_horse":1.42, "hoglin":.84, "zoglin":1.08}[hero]
        p = {"neck":t((2.4 if run else 1.2)*lag*h + (6 if ready else 0)),
             "head":t(-1.2*breath*h,-lag*h*2.9),
             "jaw":t((4 if ready else 1.7)+1.5*breath),
             "tail_0":t(h*breath*3.5, lag*8*h)}
        if run:
            for side, s in (("left",1),("right",-1)):
                p[side+"_front_knee"] = t(6.5*h*max(0,s*lag))
                p[side+"_hind_knee"] = t(-5*h*max(0,-s*lag))
        return p
    if hero == "endermite":
        return {"antenna_left":t(5*lag,7*breath), "antenna_right":t(-6*lag,6*breath),
                "jaw_left":t(0,-3-lag*2-(6 if ready else 0)),
                "jaw_right":t(0,3+lag*2+(6 if ready else 0))}
    if hero == "shulker":
        gap = (1.1 if ready else -.75 if run else 0) + .55 * breath
        return {"lid":t(0,0,lag*.7,y=-gap), "guard_left":t(0,-gap,-gap*4),
                "guard_right":t(0,gap,gap*4),"head":t(1.4*lag,breath*2.8,y=-gap*.23)}
    if hero == "breeze":
        reach = -33 if ready else 22 if run else -5
        return {"arm_left":t(reach+lag*9,-6,-23-7*breath), "arm_right":t(reach-6*lag,6,23+7*breath),
                "core":t(5 if run else 0,7*breath,y=.56*lag), "head":t(-2*lag,-5*breath)}
    if hero == "zombie_nautilus":
        pose = {}
        for i in range(6):
            bend = (13 if run else -7 if ready else 4)+7*math.sin(angle-i*.59)
            pose.update(tentacle(i,bend,6+5*breath,4*lag))
        return pose
    gain = 1.15 if run else .68 if ready else 1
    if hero == "vex":
        return {"root":t(y=1.4*breath*gain), "spine":t(4+lag,3*breath),
                "thigh_l":t(8*lag*gain), "thigh_r":t(-6*lag*gain),
                "forearm_l":t(-24+lag*7), "hand_r":t(4*breath,0,5*lag)}
    # Add a distinct guard atop procedural foot planting, ready posture and recoil.
    lean,turn,lift,off,elbow = {
        "giant":(2,-3,9,-7,-7), "vindicator":(3,-17,-16,-20,-23),
        "husk":(6,-4,3,-7,3), "creaking":(8,7,6,-11,4),
        "evoker":(-3,-11,-14,-7,-22), "witch":(4,-13,-7,-16,-29),
        "zombie_villager":(1,8,-14,-22,-16), "illusioner":(-3,7,-1,-6,-7),
        "parched":(1,-6,-3,3,-4), "bogged":(5,3,-9,-3,4)
    }[hero]
    return {"spine":t(lean+breath*1.8*gain,0,lag*1.6),
            "chest":t(-.8*lag,turn+3.2*breath*gain),
            "head":t(-lean*.8 - .9*lag,-turn*.7,1.6*lag),
            "upper_arm_r":t(lift+2.7*lag*gain-(6 if ready else 0),0,6+1.7*breath),
            "upper_arm_l":t(off-2.7*lag*gain-(9 if ready else 0),0,-6-1.7*breath),
            "forearm_r":t(elbow-3.5*breath), "forearm_l":t(-3+3*breath)}


def locomotion(hero, index):
    pulse = 2170 + index%7*110
    for name,duration in (("idle",pulse), ("ready",pulse-650), ("move",640+index%5*75)):
        rows = [(round(duration*i/12),gait(hero,name,math.tau*i/12),"LINEAR") for i in range(13)]
        emit(hero,name,1,rows)


def bind():
    actions = read(ASSETS / "player_actions.json")
    adapters = read(ASSETS / "v7_action_profiles.json")
    for hero, names in PROFILES.items():
        h = read(HEROES / (hero+".json"))
        item = {"passive": {"profile":"guard", "duration":8, "power":.35}}
        for slot, profile in zip("qwer", names.split(),strict=True):
            ms = CLIPS[hero,slot]["durationMs"]
            item[slot] = {"profile":profile,"duration":math.ceil(ms/50)}
        actions["skills"][hero] = item
        profile = ("quadruped_beast" if hero in HOOVES else
                   "arthropod_creeping" if hero == "endermite" else
                   "humanoid_heavy_65_80" if hero in HEAVY else
                   "floating_hover" if hero not in HUMAN or hero=="vex" else "humanoid_agile_65")
        hit = h["combatRadii"]["hit"]
        tier = 55 if hit<.6 else 80 if hit>=.72 else 65
        adapters["heroes"][hero] = dict(rigAdapter=profile,hurtProfile=profile,radiusTier=tier,
                                          hurtDegrees={55:9,65:7,80:4}[tier],recoilTicks=3)
    write(ASSETS/"player_actions.json",actions)
    write(ASSETS/"v7_action_profiles.json",adapters)


def main():
    for idx, hero in enumerate(PROFILES):
        locomotion(hero, idx)
        if hero in ARCHERS:
            archery(hero)
        elif hero in CASTERS:
            mages(hero)
        elif hero in HEAVY or hero=="vex":
            infantry(hero)
        elif hero in HOOVES:
            quadruped(hero)
        else:
            {"endermite":mite, "breeze":gust, "shulker":shell, "zombie_nautilus":nautilus}[hero](hero)
    for (hero,name),clip in CLIPS.items():
        write(ASSETS/"animations"/hero/(name+".json"),clip)
    bind()
    print(len(CLIPS), "clips,", sum(len(c["bones"]) for c in CLIPS.values()), "tracks,",
          sum(len(t) for c in CLIPS.values() for t in c["bones"].values()), "keys")


if __name__ == "__main__":
    main()
