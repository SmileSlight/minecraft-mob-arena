"""Original review rigs: a heavy oath blade and a returning tide fork. 40 Hz."""
from math import asin, atan2, cos, degrees, pi, radians, sin, sqrt, tau
from weapons import _bone, _block as block, _taper as rod

PIG = "zombified_piglin"
SEA = "drowned"
ICE, FOAM, ABYSS, AQUA = "#41ced2", "#ddffff", "#123452", "#4bffe1"
GOLD, BRASS, HOT, ASH = "#ffd353", "#aa5d18", "#ff4031", "#53233a"
SIDES = (-1, 1)
HIDE = [0, 0, 0, 0, 0, 0, .001, .001, .001]


def _ring(parts, radius, width, color, segments, gap=.1, tilt=False):
    for i in range(segments):
        a, b = tau * i / segments, tau * (i + 1 - gap) / segments
        def at(t):
            return radius * cos(t), radius * sin(t) if tilt else 0, 0 if tilt else radius * sin(t)
        rod(parts, color, at(a), at(b), width, width * .63)


def _gold(parts):
    # A broken bevel, a dark central fuller and old nicks along the cutting edge.
    block(parts, "#512f25", 0, 0, .06, 1.17, 1.17, 8.58)
    for z in (-2.8, -2.35, 2, 2.6, 3.93):
        block(parts, BRASS, 0, 0, z, 1.55, 1.55, .32)
    block(parts, "#773212", 0, 0, -4.34, 1.56, 4.08, 1.03)
    block(parts, GOLD, 0, 0, -4.85, 1.72, 4.71, .61)
    for s in SIDES:
        rod(parts, GOLD, (0, s * 2.22, -4.57), (0, s * 3.14, -5.32), .95, .4)
        block(parts, HOT, s * .99, 0, -4.49, .21, 1.19, 1.18)
        block(parts, "#f6b328", s * .58, 0, -8.85, .22, 1.08, 9.85)
    block(parts, BRASS, 0, 0, -9.51, 1.14, 2.85, 11.85)
    block(parts, GOLD, 0, -1.45, -9.57, .58, .43, 11.79)
    for z, length in ((-5.41, 3.35), (-9.26, 3.83), (-13.38, 3.45)):
        block(parts, "#fff19d", 0, 1.54, z, .43, .37, length)
    rod(parts, "#e89c29", (0, 0, -14.72), (0, -.79, -17.46), 2.02, .19)
    rod(parts, "#fff0ac", (0, 1.55, -15.07), (0, -.79, -17.46), .4, .11)


def _fork(parts):
    block(parts, "#24545d", 0, 0, -4.17, .98, .98, 20.76)
    for z in (-13.04, -12.21, -10.34, -3.08, 2.79, 4.96):
        block(parts, "#72c9bd", 0, 0, z, 1.31, 1.31, .46)
    rod(parts, "#95fadf", (0, 0, 5.01), (0, 0, 6.77), 1.45, .24)
    for s in SIDES:
        rod(parts, "#488d84", (0, 0, -11.7), (0, 3.23 * s, -13.65), 1.73, 1.32)
        rod(parts, ICE, (0, s * 3.22, -13.48), (0, s * 3.22, -17.5), 1.21, .9)
        rod(parts, FOAM, (0, s * 3.22, -17.22), (0, s * 2.9, -19.26), 1.17, .04)
        rod(parts, AQUA, (s * .47, 0, -12.38), (s * .44, 0, -18.45), .26, .16)
        block(parts, "#dab450", s * .82, 0, -13.61, .42, 1.81, 1.94)
    rod(parts, "#36a8ad", (0, 0, -13.22), (0, 0, -18.94), 1.95, .84)
    rod(parts, FOAM, (0, 0, -18.66), (0, 0, -21.18), 1.24, .04)


def _chain(parts):
    for i in range(11):
        z, d = -i * 2.75, 2.9
        for s in SIDES:
            x, y = (.58 * s, 0) if i % 2 else (0, .58 * s)
            rod(parts, GOLD, (x, y, z - .45), (x, y, z - d + .45), .36, .36)
            rod(parts, BRASS, (x, y, z - .45), (0, 0, z), .37, .33)
            rod(parts, GOLD, (x, y, z - d + .45), (0, 0, z - d), .34, .31)
    for s in SIDES:
        rod(parts, GOLD, (0, 0, -29.6), (s * 2.35, 0, -31.5), .97, .86)
        rod(parts, "#fff79d", (s * 2.35, 0, -31.5), (s * 1.68, 0, -34), .86, .11)


def equip(hero, bones):
    if hero not in (PIG, SEA):
        raise ValueError(hero)
    pig = hero == PIG
    # The closed fist extends beyond the bracer; overlap its near cuff slightly.
    bones["right_hand"]["offset"][1]+=.82
    block(bones["right_hand"]["boxes"],"#613d30" if pig else "#255450",0,-1.35,0,2.09,1.64,2.29)
    if pig:
        # Bevel the inner edge of the high shoulder guards around the jaw.
        for side, sign in (("right",1),("left",-1)):
            for box in bones[side+"_arm"]["boxes"]:
                if max(pt[1] for pt in box["v"])>2.25:
                    continue
                for point in box["v"]:
                    if point[0]*sign>1 and point[1]<-.6:
                        point[0]=.53*sign
                        point[1]+=.76
    mesh = bones["weapon"]
    mesh.update(parent="right_hand", offset=[0, 0, 0], rotation=[0, 0, 0], boxes=[])
    (_gold if pig else _fork)(mesh["boxes"])
    # Same topology for the released prop. It is switched at the precise frame
    # of detachment and starts from the evaluated right hand transform.
    _bone(bones, "fx_loose", "root").extend(mesh["boxes"])
    if pig:
        _chain(_bone(bones, "fx_chain", "root"))
        eyes = _bone(bones, "fx_eyes", "head", (0, -4.62, -4.63))
        for s in SIDES:
            block(eyes, "#b31215", 1.76 * s, 0, 0, 1.82, .57, .18)
            block(eyes, "#ffb043", 1.59 * s, 0, -.12, .79, .34, .12)
        edge = _bone(bones, "fx_edge", "weapon", (0, 0, -3.6))
        rod(edge, HOT, (0, 1.7, 0), (0, 1.76, -11.5), .57, .25)
        rod(edge, "#ffac3a", (0, 1.78, -11.5), (0, -.79, -14.13), .28, .06)
        arc = _bone(bones, "fx_arc", "root")
        for i in range(12):
            def at(k, r):
                a = 1.07 - .157 * k
                return -r * sin(a), 0, -r * cos(a)
            rod(arc, HOT if i < 6 else "#ffac3a", at(i, 17), at(i+1, 17), .09+.07*i, .19+.07*i)
            rod(arc, "#ef7a30", at(i, 15.9), at(i+.67, 15.9), .47, .11)
    else:
        shield = _bone(bones, "fx_bastion", "root")
        _ring(shield, 5, .65, AQUA, 14, .04, True)
        for i in range(8):
            a = tau * i / 8
            x, y = 4.63 * cos(a), 4.63 * sin(a)
            rod(shield, ABYSS, (x, y, 0), (x * .27, y * .27, -2.31), 2.62, 1)
            rod(shield, "#4969bb", (x * .88, y * .88, -.96), (x * .13, y * .13, -2.8), .49, .16)
        block(shield, FOAM, 0, 0, -2.98, 1.04, 2.22, .71)
        for s in SIDES:
            surf = _bone(bones, "fx_surf_" + str(s + 1), "root")
            for i in range(5):
                y = i * 1.11
                rod(surf, ICE if i < 4 else FOAM, (s * 1.9, -y * .29, -10.5),
                    (s * (8.91 + i), -y, i * 1.91), 1.27, .23)
                rod(surf, AQUA, (s * (6.25 + i), -.5, i), (s * (8.55 + i), -1.4-y, i+2), .86, .16)
        bolt = _bone(bones, "fx_conductor", "root")
        for n, (x, y, z) in enumerate(((0,0,0), (-2,-4,1), (2,-9,2), (-1,-9,1), (3,-16,-1), (2,-22,0))):
            if n:
                rod(bolt, FOAM, last, (x,y,z), .74, .41)
                rod(bolt, ICE, (last[0]+.4, *last[1:]), (x+.42,y,z), .41, .25)
            last = x,y,z
        for i in range(2):
            lightning = _bone(bones, f"fx_fork_{i}", "root")
            for n in range(6):
                def at(k):
                    return k*3.32, (0, 1, -2, 2, 0, -1, 0)[k], -.74 * k
                rod(lightning, AQUA if n % 2 else FOAM, at(n), at(n+1), .75, .45)
    for i in range(2):
        ring = _bone(bones, "fx_circle_" + str(i), "root")
        _ring(ring, 15.3 - i * 1.44, .58 if not i else .35, (HOT, GOLD)[i] if pig else (ICE, FOAM)[i], 20, .17)
        for j in range(7):
            a = j * tau / 7
            x, z = 14 * sin(a), 14 * cos(a)
            rod(ring, GOLD if pig else AQUA, (x, 0, z), (x * 1.13, -1.27, z * 1.13), .65, .13)
    spray = _bone(bones, "fx_spray", "root")
    for i in range(11):
        x, z = 2.23 * sin(i * 2.4), 1.5 * cos(i * 2.4)
        rod(spray, (GOLD if pig else FOAM) if i%2 else (HOT if pig else ICE),
            (x, 0, z), (x * (1.5 + i % 4), -2 - (i * 3) % 7, z * 2), .56, .13)


def clips(hero):
    result = []
    def add(key, name, group, seconds, cue, skill="", contact=-1, marks=(), loop=False, skill_id=None):
        row = dict(id=key, name=name, group=group, duration=seconds, contact=contact, cue=cue,
                   skill=skill, marks=list(marks), loop=loop)
        if skill_id:
            row["skillId"] = skill_id
        result.append(row)
    pig = hero == PIG
    def choice(a,b):
        return a if pig else b
    add("idle",choice("锈刃垂地","潮息浮沉"),"待机",choice(3.4,3.9),choice("右肩低垂，残剑随呼吸曳在身后。","胸口抬起，戟尖和发梢晚半拍回落。"),loop=True)
    add("move",choice("负剑跋行","踏浪巡游"),"移动",choice(.95,1.05),choice("右手拖剑，左肩引步。","脚尖点地，长柄跟着髋部换侧。"),loop=True)
    add("attack",choice("旧金剑 · 斜砍","三叉戟 · 探刺"),"普攻",choice(.8,.85),choice("肩先拔剑，刀口压向左下。","右肘后收，腰部先转，戟尖沿直线送出。"),"attack",choice(.275,.325),[(.15,"蓄势"),(.51,"回手")])
    if pig:
        add("q","讨债重斩","技能",1.05,"重心压上前腿，举剑后斜向横扫。","q",.375,[(.2,"提刃"),(.375,"斩中"),(.56,"压腕")])
        add("w","赤目怒嚎","技能",1.25,"胸口内扣，随后仰头吼开气浪，剑尖仍压低。","w",.3,[(.2,"吸气"),(.3,"怒嚎"),(.65,"余震")])
        add("e","索命金链","技能",1.25,"左手甩出金链，扣牢后退步回拽。","e",.45,[(.25,"甩链"),(.45,"扣住"),(.85,"拉回")])
        add("r","血债屠营阵","技能",4.8,"落剑展开随身血阵。四次环斩每秒一次，脚下仍在前进。","r",.3,[(.3+i,f"环斩 {i+1}") for i in range(4)]+[(4.3,"阵散")])
    else:
        add("q","夺命三叉戟","技能",1.45,"派克式鱼叉蓄力旋腕、猛力直掷随后大幅后拉拽回目标。","q",.375,[(.22,"旋戟蓄力"),(.375,"鱼叉脱手"),(.62,"锁链勾中"),(.85,"强力拉回")])
        add("w","潜潮鬼泳","技能",1.05,"派克式潜潮伪装：压低重心沉入水纹、三叉戟低曳身后，鲨鳍般起伏潜游。","w",.2,[(.2,"潜入潮纹"),(.65,"疾游巡猎")])
        add("e","激流魅影","技能",1.25,"派克式魅影突进：贴浪前冲在起点留下残影，随后急停回身引残影穿回眩晕。","e",.25,[(.25,"破浪前冲"),(.55,"残影定桩"),(.95,"魅影穿回")])
        add("r","怒海断魂","技能",1.65,"派克式涌泉之恨：腾空跃起倒悬三叉戟，向X形海域中心俯冲处决劈落。","r",.45,[(.22,"腾空跃起"),(.45,"X形十字劈斩"),(.75,"处决引雷"),(1.1,"收戟稳身")])
    add("guard",choice("窥伺仇敌","横戟护卫"),"待机",2.1,choice("低身扣住剑柄，视线扫向对手。","重心沉在后脚，左手探出试流。"),loop=True)
    add("inspect",choice("端详豁口","抖落海藻"),"待机",3.25,choice("翻手看刃，再甩回身侧。","偏头查看三叉戟，迅速抖腕甩水。"))
    add("walk",choice("踉跄拖刃","逆流跬步"),"移动",1.45,"减速时步幅变短，武器的回摆仍有重量。",loop=True)
    add("sprint",choice("奔袭","逐浪疾驰"),"移动",.7,"高速档拉开步幅，腾空后落脚承重。",loop=True)
    add("sidestep",choice("错步架刀","侧身滑潮"),"移动",1.1,"朝右侧侧步，武器保护正面，后脚跟进。",loop=True)
    add("turn",choice("回身护颈","折返试探"),"移动",1.4,"视线先转，错步拧身，再转回迎敌。")
    add("stride",choice("追身斩","跨步追刺"),"普攻",1.4,"末步踩稳才出手，收势再起步。","attack",.7,[(.43,"落脚"),(.7,"命中")])
    add("alt",choice("旧金剑 · 上撩","三叉戟 · 横挑"),"普攻",.95,choice("低位从右侧撩起，肘部回收压住剑身。","右臂外展后向内上挑。"),"attack",.35)
    add("crit",choice("裂甲断头斩","沉肩穿刺"),"普攻",1.1,choice("提膝腾身，以体重砸下剑脊。","沉肩旋腰，一步送出整杆。"),"attack",.45,[(.3,"顶点"),(.45,"重击")])
    if pig:
        add("hunt","血债金契 · 追猎","被动",.65,"锁定仇敌，眼眶赤红，举剑全速追击。","passive",loop=True)
        add("feud","血债金契 · 记仇","被动",1.15,"肩膀吃下打击，转头锁定仇敌并扬起剑锋。","passive",.125)
        add("marked","讨债重斩 · 寻仇追击","变招",1.2,"带印记的目标触发重斩停顿，后续以剑刃震颤卸力。","q",.425)
        add("spin","血阵 · 行进环斩","变招",1.0,"拆看一圈中髋、肩、刀锋先后的发力顺序。","r",.25,[(.25,"切入"),(.5,"扫过身后")],True)
    else:
        add("shoal","暗潮巡游 · 涌潮","被动",.8,"涌潮后手臂压向后方，脚踝卷起短促水花。","passive",loop=True)
        add("longrush","激流破浪 · 涌潮增幅","变招",1.3,"加长的破浪冲锋接侧身制动，尾浪晚于停步消散。","w",.2,[(.2,"加速"),(.82,"制动")])
        add("brake","激流破浪 · 迎面受阻","变招",.925,"突进撞上障碍后肘部率先屈折，缩步缓冲。","w",.175)
        add("self","返潮圣盾 · 独守","变招",1.25,"身边没有友军时，左手回拢，护盾转到自身前侧。","e",.35)
    add("hurt","受击","状态",.7,"肩部先受力，髋部和武器滞后反弹。",contact=.1)
    add("stun","眩晕","状态",1.8,"双膝发软，头颈偏斜，持械手渐渐失力。",loop=True)
    add("death",choice("失剑跪地","溺落"),"状态",1.85,"武器离掌后倒插在身侧，躯干随之失去支撑。",contact=.55,marks=[(.35,"松手"),(.55,"入地"),(1.3,"倒伏")])
    add("revive",choice("拔剑起身","潮汐复苏"),"状态",1.9,"从倒地末姿起身，先收回武器再恢复警戒。",contact=1.15)
    add("recall",choice("血契归营","归入海眼"),"状态",3.5,"回城动作压缩演示，观察仪式、升起与回落。",contact=2.65)
    return result


def _s(t):
    t = max(0., min(1., t))
    return t*t*(3-2*t)


def _u(t, a, b):
    return _s((t-a)/(b-a))


def _gate(t, a, b, c, d):
    return _u(t,a,b)*(1-_u(t,c,d))


def _mix(a, b, w):
    return [i+(j-i)*w for i,j in zip(a,b)]


# State vector: torso pitch, yaw, bank, sword arm / elbow / spread,
# free arm / elbow / spread, world implement pitch / bearing / roll, legs, neck, drive.
_P = (9,-7,4, 11,-13,14, -1,-23,10, 32,146,20, -9,15,6,6, -.3)
_D = (5,8,1, -5,-39,17, 5,-28,12, -39,24,11, 5,8,-9,15, 0)
_GP = (15,16,-4, 24,-45,28, -47,-32,13, -14,57,29, 14,18,-28,37, -2)
_GD = (11,13,-4, 13,-57,28, -39,-28,18, -15,18,53, 11,17,-25,35, -1)
_STRIKE_P = (18,-21,-8, -62,-25,24, 31,-19,31, 5,-5,47, -37,41,14,28, -3)
_STRIKE_D = (16,-22,-6, -79,-10,12, 35,-22,29, -1,-2,64, -39,43,18,27, -5)


def _frames(t, start, frames, end):
    prev, pose = 0, start
    for at, target in frames:
        if t <= at:
            return _mix(pose, target, _u(t, prev, at))
        prev, pose = at, target
    return _mix(pose, start, _u(t, prev, end)) if end > prev else list(pose)


def _matrix(e):
    x,y,z = map(radians,e[:3])
    a,b,c,d,f,g=cos(x),sin(x),cos(y),sin(y),cos(z),sin(z)
    return ((f*c, f*d*b-g*a, f*d*a+g*b), (g*c,g*d*b+f*a,g*d*a-f*b), (-d,c*b,c*a))


def _apply(m,p):
    x,y,z=p
    return tuple(a*x+b*y+c*z for a,b,c in m)


def _mul(m,n):
    return tuple(zip(*(_apply(m,v) for v in zip(*n))))


def _euler(m):
    q=-asin(max(-1,min(1,m[2][0])))
    if abs(cos(q))<1e-6:
        return [0., degrees(q), degrees(atan2(-m[0][1],m[1][1]))]
    return [degrees(atan2(m[2][1],m[2][2])),degrees(q),degrees(atan2(m[1][0],m[0][0]))]


def _fk(p,bones,n):
    chain=[]
    while n!="root":
        chain.append(n)
        n=bones[n]["parent"]
    pos=(0,0,0)
    m=_matrix((0,0,0))
    for n in reversed(chain):
        v=p[n]
        o=bones[n]["offset"]
        off=_apply(m, [a+b for a,b in zip(o,v[3:6]) ] if len(v)>3 else o)
        pos=tuple(x+y for x,y in zip(pos,off))
        m=_mul(m,_matrix(v))
    return pos,m


def _dot(a,b):
    return sum(i*j for i,j in zip(a,b))


def _unit(v):
    m=max(1e-7,sqrt(_dot(v,v)))
    return tuple(x/m for x in v)


def _aim_y(frame,target):
    # Minimal rotation from the current limb vector to target. The local X
    # and Z axes stay untwisted, even for the pronated trident thrust.
    y=tuple(row[1] for row in frame)
    n=tuple(a+b for a,b in zip(target,y))
    x=tuple(row[0] for row in frame)
    factor=_dot(x,n)/max(1e-6,1+_dot(y,target))
    x=_unit(tuple(u-factor*v for u,v in zip(x,n)))
    z=tuple(x[(i+1)%3]*target[(i+2)%3]-x[(i+2)%3]*target[(i+1)%3] for i in range(3))
    return tuple(zip(x,target,z))


def _elbow(p,bones,shaft,pole_weight,weight):
    # Prevent the shaft from running down the sleeve. Bend at the elbow,
    # not at the grip. Preserve hand position as far as the upper arm allows.
    _,chest=_fk(p,bones,"chest")
    arm=_mul(chest,_matrix(p["right_arm"]))
    low=_mul(arm,_matrix(p["right_forearm"]))
    old=tuple(row[1] for row in low)
    ray=_apply(shaft,(0,0,-1))
    parallel=_dot(old,ray)
    if abs(parallel)<.36 or weight<=0:
        return
    bias=parallel+( (.36 if parallel>0 else -.36)-parallel)*weight
    tangent=[x-parallel*y for x,y in zip(old,ray)]
    # Stabilize near collinearity by keeping the elbow outboard.
    pole=_u(abs(parallel),.56,.99)*(.74 if parallel<0 else pole_weight)*weight
    for i in range(3):
        tangent[i]+=pole*((-1 if parallel<0 else 1)*((i==0)-ray[0]*ray[i]))
    new=tuple(bias*x+sqrt(1-bias*bias)*y for x,y in zip(ray,_unit(tangent)))
    ratio=bones["right_hand"]["offset"][1]/bones["right_forearm"]["offset"][1]
    upper=_unit(tuple(arm[i][1]+ratio*(old[i]-new[i]) for i in range(3)))
    arm=_aim_y(arm,upper)
    low=_aim_y(low,new)
    p["right_arm"][:3]=_euler(_mul(tuple(zip(*chest)),arm))
    p["right_forearm"]=_euler(_mul(tuple(zip(*arm)),low))


def _gait(pig,key,t):
    a=t*tau
    v=list(_P if pig else _D)
    slow=key=="walk"
    fast=key in ("sprint","hunt","shoal")
    shuf=key=="sidestep"
    stride=(14 if slow else 45 if fast else 28) if not shuf else 8
    sway=sin(a-.6)
    v[0]+= (13 if fast else 5) + 2.5*cos(2*a)
    v[1]+= (11 if fast else 7)*sway
    v[2]+= (6 if pig else 4)*cos(a)
    v[3]+= (13 if pig else 9)*sin(a)
    v[4]-= (21 if fast else 6) + 6*cos(a)
    v[5]+=8 if fast else 4
    v[6]-= (43 if fast else 27 if not slow else 16)*sin(a)
    v[7]-= (34 if fast else 6) - 12*sin(a)
    v[8]+= 3+4*sin(a)
    v[9]+= (6 if pig else 11)*sin(a-.78)
    v[10]+= 7*cos(a-.88)
    if shuf:
        v[:12]=list((_GP if pig else _GD)[:12])
        v[0]+=1.7*cos(2*a)
        v[1]+=6*sin(a)
        v[9]+=4*sin(a-.7)
    if key=="hunt":
        v[:6]=[24+4*cos(2*a),19+8*sin(a),-6,-104+13*sin(a),-29-5*cos(a),-12]
        v[9:12]=[-66+11*sin(a-.83),109+9*cos(a),15]
    elif key=="shoal":
        v[3:6]=[30+10*sin(a),-13,16]
        v[9:12]=[-8+4*cos(a),156+8*sin(a),76]
    elif fast and not pig:
        v[9:12]=[-13+8*cos(a),23+4*sin(a),56]
    for n,phase in ((12,a),(14,a+pi)):
        kick=max(0.,-cos(phase+.38))
        knee=(16 if shuf else 8)+(43 if fast else 16 if slow else 26)*kick
        v[n:n+2]=[stride*sin(phase)-.54*knee,knee]
    v[16]=0
    return v


def _blow(pig,key,t,d,c):
    idle=_P if pig else _D
    back=(6,29,8, 30,-68,36, -46,-41,26, -54,102,32, 12,21,-21,33, .61) if pig else (
        9,29,4, 47,-55,34, -47,-25,14, -5,12,42, 14,15,-24,39, 1.1)
    hit=_STRIKE_P if pig else _STRIKE_D
    follow=(24,-31,-4, -51,-14,7, 39,-19,32, 16,-37,65, -38,44,13,32, -3.3) if pig else (
        17,-24,-4, -77,-15,13, 41,-17,28, 1,-2,62, -40,47,16,31, -5.5)
    hold=c+.055
    if key in ("q","marked","crit") and pig:
        back=(-8,25,4, -110,-40,-17, -67,-31,20, -79,98,12, 20,25,-31,39, .2)
        hit=(23,-18,-9, -75,-9,14, 32,-15,34, -3,1,18, -43,50,14,34, -4.6)
        follow=(29,-32,-5, -57,-15,12, 45,-32,21, 19,-26,36, -46,62,19,30, -5.1)
        if key=="marked":
            hold=c+.145
        elif key=="crit":
            back=(-9,11,7,-121,-34,-8, -64,-56,23, -76,126,17, -47,79,14,16,.1)
            follow=(30,-14,-6,-43,-19,17, 33,-15,41, 25,-4,14, -46,76,10,34,-4.4)
    elif key=="crit":
        back=(14,31,12, 51,-74,32, -51,-27,26, -25,37,24, 4,53,-36,48, 1.74)
        hit=(19,-28,-4,-75,-4,9, 43,-20,34, -2,0,79, -49,49,22,25,-6.6)
    elif key=="alt":
        back=(18,22,8, 13,-12,28, -37,-50,35, 21,69,63, 7,39,-34,49, .63)
        hit=(6,-8,-7, -48,-26,22, 31,-15,41, -12,3,47, -31,36,5,25,-2.6)
        follow=(-4,-18,-6, -88,-31,17, 29,-10,14, -52,-16,39, -21,22,5,17,-2.96)
        if not pig:
            back=(13,24,6, 3,-29,34, -43,-42,25, 8,46,87, 9,24,-27,34, .56)
            hit=(10,-13,-6, -51,-31,14, 23,-29,41, -5,1,85, -29,33,4,19,-3.4)
            follow=(4,-23,-6, -62,-29,15, 35,-20,31, -22,-36,88, -21,28,2,17,-3.8)
    v=_frames(t,idle,[(c*.62,back),(c,hit),(hold,hit),(hold+.135,follow)],d)
    if key=="marked":
        v[9]+=2.2*sin(115*t)*_gate(t,c,c+.03,c+.13,c+.18)
    return v


def _special(pig,key,t,d):
    idle,guard=(_P,_GP) if pig else (_D,_GD)
    if pig and key=="w":
        keys=[(.2,(24,9,7, 0,-45,19, -12,-64,16, 19,87,24, -35,64,-25,52, .72)),
              (.34,(-14,-2,-2, 23,-13,46, 17,-37,51, 26,66,18, -21,26,-9,21, -.75)),
              (.68,(-9,-3,1, 18,-20,43, 12,-39,44, 32,81,26, -23,36,-12,26, -.4))]
    elif pig and key=="e":
        keys=[(.21,(10,-29,-7, 9,-18,27, 49,-29,36, 21,124,14, -19,30,7,24, .96)),
              (.34,(16,17,6, 28,-17,19, -74,-14,8, 16,158,27, 16,25,-29,32,-2.5)),
              (.47,(17,24,6, 33,-17,23, -76,-12,7, 16,148,25, 13,21,-32,33,-3)),
              (.82,(-6,-24,-5, 6,-23,34, 23,-83,18, 22,86,31, -26,37,12,27,1.14)),
              (.94,(4,-21,-3, -4,-17,22, 32,-75,12, 28,88,24, -12,22,6,32,1.48))]
    elif pig and key=="feud":
        keys=[(.125,(-6,14,12,27,-16,28,-11,-40,30,16,163,23,19,18,-31,39,2)),
              (.38,(18,19,7,18,-35,13,-19,-48,13,11,100,24,17,26,-29,38,1.5)),
              (.76,(13,-9,-5,-49,-54,23,5,-34,16,-55,26,18,-26,27,4,14,-1))]
    elif key=="q":
        # Pyke Q Bone Skewer: low coiled harpoon windup -> fierce straight thrust throw -> violent backward chain yank!
        keys=[(.22,(14,38,10, 68,-96,68, -76,-18,8, -12,18,74, 24,28,-34,42,.95)),
              (.375,(20,-24,-9,-82,-8,14, 18,-51,29, 0,0,77, -44,48,18,22,-4.2)),
              (.58,(18,-28,-6,-68,-14,10, 38,-42,22, -4,-6,80, -40,52,16,30,-4.4)),
              (.82,(-16,28,11, 46,-78,34, 42,-88,26, -34,44,42, 22,26,-36,52,3.4)),
              (1.12,(4,10,6, 8,-58,22, -24,-24,14,-44,18,24, -4,18,-10,16,.2))]
    elif key in ("w","longrush","brake"):
        # Pyke W Ghostwater Dive: crouching predatory stealth shark-prowl swim (zero spear-lunge dash!)
        sway = sin(t*14)
        keys=[(.16,(32,12,8, 34,-32,26, -42,-36,20, -14,132,68, -32,62,-38,68,-.4)),
              (.48,(38,-14,-9, 44,-24,32, -28,-46,24, -18,148,74, -44,72,-28,56,-1.6)),
              (.78,(34,14,8, 38,-28,28, -46,-32,22, -12,138,70, -28,58,-42,70,-1.8)),
              (d-.12,(18,6,2, 16,-44,22, -14,-24,18, -28,46,34, -16,28,-14,26,-.6))]
    elif key in ("e","self"):
        # Pyke E Phantom Undertow: explosive low phantom dash forward + sharp turnaround as phantom snaps back!
        keys=[(.14,(28,18,9, 28,-38,24, -44,-34,26, -12,26,56, -24,52,-46,66,.8)),
              (.30,(34,-22,-11,-66,-12,18, 38,-28,26, -8,146,82, -46,56,28,38,-6.8)),
              (.62,(26,-32,-8,-44,-22,24, 34,-36,28, -14,128,76, -38,52,18,32,-7.6)),
              (.92,(10,26,10, 24,-54,28, -58,-28,34, -22,36,44, 16,28,-32,44,-5.4))]
    elif key=="r":
        # Pyke R Death from Below (X-Execute): rocket skyward -> overhead cross-trident plunge -> brutal center slam!
        keys=[(.14,(26,14,8, 22,-42,26,-38,-56,28,-4,22,64,-34,68,-38,72,.6)),
              (.30,(-18,12,6,-138,-24,18,-48,-24,46,-82,24,14,-18,46,-28,54,-2.4)),
              (.45,(42,-28,-12,-92,-10,22,36,-22,48,38,-14,44,-46,54,22,36,-5.8)),
              (.66,(48,-30,-8,-62,-24,18,28,-24,36,44,-18,52,-52,66,18,42,-6.2)),
              (1.08,(14,-6,-4,-16,-50,24,-25,-36,29,-26,11,31,-23,27,6,21,-2.5))]
    else:
        return list(idle)
    return _frames(t,idle,keys,d)


def _motion(pig,key,t,d):
    u=t/d
    phase=tau*u
    a,b=sin(phase),cos(phase)
    idle,guard=(_P,_GP) if pig else (_D,_GD)
    if key in ("walk","move","sprint","sidestep","hunt","shoal"):
        return _gait(pig,key,u)
    if key in ("idle","guard","stun"):
        v=list(guard if key=="guard" else idle)
        if key=="stun":
            v=list((21,7,6,17,-11,21,13,-18,18,22,114 if pig else 43,16,-21,43,-26,51,0))
        v[0]+=a*(4 if key=="stun" else 1.56 if pig else 2.71)
        v[1]+=b*(6 if key!="idle" else 2)
        v[2]+=sin(phase-.4)*(7 if key=="stun" else 1.8)
        v[3]+=2.3*b
        v[4]+=2.9*sin(phase-.44)
        v[6]+=4*sin(phase+.56)
        v[9]+=3.2*sin(phase-1)
        v[10]+=3.5*b
        return v
    if key in ("attack","alt","crit","marked") or pig and key=="q":
        return _blow(pig,key,t,d,{"attack":.275 if pig else .325,"alt":.35,"crit":.45,"marked":.425,"q":.375}[key])
    if key=="stride":
        v=_gait(pig,"move",t/.85)
        strike=_blow(pig,"attack",t-.415,.79,.285)
        return _mix(v,strike,_gate(t,.25,.48,.95,1.26))
    if key=="spin" or pig and key=="r":
        lap=(t-.05) if key=="r" else t
        step=lap*tau
        cut=sin(step-.76)
        swing=[12+3*cos(2*step),18*sin(step+.35),-6*cut,-54+11*cos(step),
               -17+9*sin(step-.32),38+14*cut,-3,-56,21,-3+11*cos(step-.7),
               39-32*cut,82+6*cos(step),-14+17*sin(step),29+12*cos(step),-14-17*sin(step),29-12*cos(step),0]
        if key=="spin":return swing
        v=_frames(t,idle,[(.17,(-7,17,4,-94,-28,24,-54,-34,28,-71,85,25,11,21,-26,34,.24)),(.3,_STRIKE_P)],.75)
        return _mix(v,swing,_gate(t,.25,.49,4.02,4.8))
    if key=="turn":
        return _frames(t,idle,[(.23,guard),(.62,_gait(pig,"sidestep",.72)),(.95,guard)],d)
    if key=="hurt":
        return _frames(t,idle,[(.1,(-8,-19,10,29,-15,27,12,-42,34,6,127 if pig else 33,18,8,24,-32,33,2)),
                               (.27,(11,8,6,12,-22,23,1,-46,25,18,98 if pig else 32,19,7,36,-36,43,1.7))],d)
    if key=="inspect":
        v=_frames(t,idle,[(.53,guard),(1.21,(4,8,-3,-12,-47,32,-23,-63,11,-54,-9,49,-12,19,4,11,-.3)),
                          (1.94,(9,-8,-6,-23,-44,29,-17,-47,12,-37,3,87,-11,23,5,17,-.5)),
                          (2.27,(12,3,4,8,-34,31,6,-24,17,7,54,32,-15,23,4,13,-.55))],d)
        if not pig:v[9]+=6*sin(37*t)*_gate(t,1.92,2.18,2.43,2.73)
        return v
    if key in ("death","revive"):
        final=(59 if pig else 68,-8,10 if pig else -21, -27,-23,33,-21,-19,22,90,0,0, -37,122,-34,117, -.85)
        fall=(-6,17,13,28,-13,29,12,-29,35,31,64,15,-18,49,-38,61,.87)
        kneel=(22,2,10,6,-12,28,-19,-42,26,72,12,5,-28,113,-33,112,-.56)
        if key=="revive":
            return _frames(t,final,[(.38,(46,2,-12,-46,-17,28,-22,-20,24,90,0,0,-34,118,-27,103,-1)),
                                     (.82,kneel),(1.15,(-6,5,3,8,-36,32,-27,-52,14,33,32,5,-33,54,17,34,.64)),
                                     (1.48,guard),(d,idle)],d)
        return _frames(t,idle,[(.2,fall),(.48,kneel),(.72,(11,-6,-4,28,-16,32,-5,-23,25,90,0,0,-28,116,-31,114,-1.1)),(1.45,final),(d,final)],d)
    if key=="recall":
        return _frames(t,idle,[(.66,guard),(1.18,(16,-8,4,-6,-28,27,-15,-64,19,43 if pig else -78,25,17,-28,95,-45,75,-.51)),
                              (2.04,(6,11,6,-26,-56,31,-25,-74,16,-52,12,20,-28,46,-24,52,-.75)),
                              (2.65,(-9,8,2,-117,-31,-9,-44,-23,48,-79,44,24,-18,19,16,15,-1))],d)
    return _special(pig,key,t,d)


def _show(p,key,pos,scale=1,rot=(0,0,0)):
    size=[scale]*3 if isinstance(scale,(int,float)) else list(scale)
    if max(size)>.002:
        p["fx_"+key]=[*rot,*pos,*[max(.001,item) for item in size]]


def _spin(lap):
    cycles=int(lap)
    return -360*(cycles+_u(lap-cycles,.045,.945))


def sample(hero,key,t,duration,bones):
    pig=hero==PIG
    if t>=duration and key in ("move","idle","walk","guard","sprint","sidestep","hunt","shoal","stun","spin"):
        t=0.
    u=t/duration
    a=0. if t>=duration else u*tau
    v=_motion(pig,key,t,duration)
    # One shared seam for idle -> action -> idle. Chained death / revive
    # and the running attack use their own transitions instead.
    if key in ("attack","q","w","e","r","alt","crit","hurt","marked","feud","self","longrush","brake","recall","inspect","turn"):
        if t<=0 or t>=duration:
            return sample(hero,"idle",0,duration,bones)
        if t<.085 or duration-t<.085:
            v=_mix(_motion(pig,"idle",0,duration),v,_s(min(t,duration-t)/.085))
    tilt,yaw,roll,ra,rf,rs,la,lf,ls,pitch,bearing,twist,rk,rx,lk,lx,drive=v
    gait=key in ("walk","move","sprint","sidestep","hunt","shoal")
    fight=key=="spin" or pig and key=="r"
    lap=t if key=="spin" else t-.05
    heading=_spin(max(0,min(4,lap))) if fight else 0
    lateral=(.9 if pig else 1.35)*cos(a) if gait else -.045*roll
    if key=="turn":heading=112*_gate(t,.12,.59,.77,1.32)
    if key=="sidestep":lateral=1.38*sin(a)
    hop=0
    if key=="crit" and pig:hop=-2.65*_gate(t,.12,.3,.31,.455)
    if key=="r" and not pig:hop=-10.2*_gate(t,.12,.30,.33,.465)
    if key in ("w","longrush") and not pig:hop=2.1*_gate(t,.08,.24,duration-.24,duration-.05)
    if key=="recall":hop=-4.35*_gate(t,1.82,2.65,2.79,3.42)
    if gait and key in ("hunt","sprint","shoal"):hop=-.97*sin(a*2)**2
    p={n:list(HIDE) for n in bones if n.startswith("fx_")}
    p.update(root=[0,heading,0,0,hop,drive],hips=[0,yaw*.27,0,lateral,0,0],
             chest=[tilt,yaw*.73,roll],head=[-tilt*.64,-yaw*.64,-roll*.55],
             right_arm=[ra,4,rs,-.62,.1,0],right_forearm=[rf,-3,0],right_hand=[0,0,0],
             left_arm=[la,-5,-ls,.62,.1,0],left_forearm=[lf,4,0],left_hand=[-.12*lf,4,-5])
    if not pig and key=="q":
        p["right_arm"][1]-=60*_gate(t,.01,.25,.25,.375)
    if not pig and key=="r":
        p["right_arm"][2]-=31*_gate(t,.13,.32,.45,.56)
    if key=="turn":p["head"][1]+=32*(_gate(t,.01,.18,.25,.51)-_gate(t,.66,.79,.84,1.23))
    if key=="inspect":
        w=_gate(t,.45,1.06,2.12,2.58)
        p["head"][1]+=27*w
        p["head"][0]+=12*w
    if key=="w" and pig:p["head"][0]-=28*_gate(t,.21,.35,.55,.98)
    if key=="r" and not pig:p["head"][0]-=25*_gate(t,.12,.32,.45,.57)
    if key=="stun":p["head"]=[11*sin(2*a)+17,12*sin(a),15*cos(a)]
    if key in ("death","revive"):p["head"][0]+=46*(_u(t,.43,1.4) if key=="death" else 1-_u(t,.13,.91))
    for side,j,knee,shin in (("right",1,rk,rx),("left",-1,lk,lx)):
        spread=4.25 + (4.4 if key=="guard" else 0)
        if key=="sidestep":spread+=11*(1+j*sin(a))
        if fight:spread+=(4+3*j*sin(lap*tau))*(1 if key=="spin" else _gate(t,.15,.48,4.13,4.68))
        p[side+"_leg"]=[knee,6*j-yaw*.17,spread*j]
        p[side+"_shin"]=[shin,0,0]
        p[side+"_foot"]=[-knee-shin,0,-spread*j]
    if pig:
        p["right_arm"][3]=-1.42
        p["left_arm"][3]=1.42
        if key in ("q","marked","crit"):
            p["right_arm"][3]-=.52*_gate(t,.04,.18,.34,.58)
            p["left_arm"][3]+=.2*_gate(t,.23,.42,.76,.92)
    elif key=="r":
        p["right_arm"][3]-=.42*_gate(t,.11,.28,.51,.74)
    # Ground the lower sole (including its local offset) and roll the trailing ankle.
    heights=[]
    for side in ("right","left"):
        pos,m=_fk(p,bones,side+"_foot")
        heights.append(pos[1]+2*m[1][1])
        shin,rm=_fk(p,bones,side+"_shin")
        heights.append(shin[1]+4.19*rm[1][1]+abs(3.08*rm[1][2])+abs(2.05*rm[1][0]))
    p["hips"][4]=-max(heights)
    if key in ("idle","guard","stun"):p["hips"][4]+=(.13 if pig else .33)*sin(a)
    if pig:
        for side,n in (("right",1),("left",-1)):
            p["ear_"+side]=[3*sin(a-.64),0,n*(3*cos(a)+.17*tilt)]
            for i in range(3):
                p[f"ragged_skirt_{side}_{i}"]=[-.28*(rk if n>0 else lk)+5*sin(a-i*.3),0,1.5*n]
    else:
        for i in range(5):
            for k in range(2):
                n=f"back_kelp_{i}_{k+3}"
                if n in bones:p[n]=[3*sin(a-.3*i-.58*k)-.18*tilt,0,4*cos(a-.79*k+.24*i)]
    # Keep the grip exactly at the wrist origin. Compensate shoulder and elbow
    # rotation, preserving a world-space edge angle through a torso turn.
    shaft=_matrix((pitch,bearing,twist))
    weight=1
    if key=="death":weight=1-_u(t,.35,.68)
    if key=="revive":weight=_u(t,.84,1.14)
    pole=.74
    if not pig:
        if key in ("attack","stride","crit"):pole=.16
        if key=="alt":pole=-.67
    _elbow(p,bones,shaft,pole,weight)
    h,m=_fk(p,bones,"right_hand")
    p["right_hand"]=_euler(_mul(tuple(zip(*m)),_matrix((pitch,bearing,twist))))
    p["weapon"]=[0,0,0]
    if not pig and key in ("w","longrush","brake","attack","alt","stride","crit","q","r"):
        # Drive the grip toward the butt for long reaches. The tail clears the
        # forearm as the shaft aligns with the stretched arm.
        pressure={
            "attack":(.1,.27,.43,.71), "alt":(.09,.29,.54,.79),
            "crit":(.15,.36,.56,.89), "stride":(.46,.65,.78,1.01),
            "w":(.085,.2,.65,.92), "longrush":(.09,.2,.82,1.11), "brake":(.08,.175,.375,.64),
            "r":(.18,.32,.72,1.13), "q":(.2,.345,.41,.65)
        }
        p["weapon"]=[0,0,0,0,0,-3.98*_gate(t,*pressure[key])]
    if not pig and key in ("e","self"):
        # Keep trident trailing low during Pyke phantom dash instead of planting butt
        p["weapon"]=[0,0,0,0,0,-2.6*_gate(t,.14,.32,.65,.92)]
    if key in ("death","revive"):
        fall=key=="death"
        detach=t>=.35 if fall else t<1.15
        if detach:
            p["weapon"]=list(HIDE)
            w=_u(t,.35,.55) if fall else 1-_u(t,.86,1.15)
            goal=(-10.75,-14.7 if pig else -18.12,1.2)
            _show(p,"loose",_mix(h,goal,w),1,_mix([pitch,bearing,twist],[90,0,0],w))
    if not pig and key=="q" and .375<=t<1.025:
        # A single separated prop. Condense a replacement from water after the throw.
        v=_u(t,.375,.675)
        flight=_mix([h[0],h[1],h[2]-3.98],(-3.5,-21,-40),v)
        flight[1]-=2.15*sin(pi*v)
        _show(p,"loose",flight,1-_u(t,.67,.8),(pitch*(1-v),0,77))
        s=max(.001,_u(t,.825,1.025))
        p["weapon"]=[0,0,0,0,0,0,s,s,s]
    _effects(p,bones,pig,key,t,u,h,(pitch,bearing,twist),lap)
    return p


def _effects(p,bones,pig,key,t,u,h,angles,lap):
    def wave(a,d,radius=1,back=False):
        for i in range(2):
            q=(t-a-i*.075)/d
            if 0<q<1:
                x=_s(q)
                s=(.27+.8*(1-x if back else x))*radius
                _show(p,f"circle_{i}",(0,-.28-i*.17,0),
                      [s,1.15*(1-x),s] if q<.87 else [s*(1-_u(q,.87,1)),.08,s*(1-_u(q,.87,1))],
                      (0,(-1 if i else 1)*q*41,0))
    if pig:
        fire=0
        if key=="hunt":fire=1
        if key=="feud":fire=_gate(t,.11,.2,.78,1.14)
        if key=="w":
            fire=_gate(t,.11,.31,.81,1.18)
            wave(.3,.7)
        if key in ("marked","q"):fire=_gate(t,.06,.24,.51,.86)
        if key=="e":
            hand,_=_fk(p,bones,"left_hand")
            alpha=_gate(t,.24,.45,.46,.85)
            if alpha>.002:
                _show(p,"chain",hand,[min(1,alpha*3),min(1,alpha*3),alpha],
                      (1-6*sin(alpha*pi),6*(1-alpha),16*sin(alpha*pi)))
                _show(p,"spray",(hand[0],hand[1],hand[2]-32*alpha),_gate(t,.45,.49,.53,.69)*.48)
        if key in ("attack","q","marked","alt","crit","stride"):
            c={"attack":.275,"q":.375,"marked":.425,"alt":.35,"crit":.45,"stride":.7}[key]
            eff=_gate(t,c-.065,c+.025,c+.105,c+.28)
            if eff>.002:
                _show(p,"arc",(0,-16,0),(1,.52*eff,1),(1,-36*_u(t,c-.065,c+.25),-26 if key=="alt" else 21))
                if key in ("q","marked","crit"):
                    _show(p,"spray",(0,-10,-17),eff*.86)
                    fire=max(fire,.95*eff)
        if key in ("spin","r"):
            w=1 if key=="spin" else _gate(t,.22,.32,4.12,4.35)
            fire=.89*w
            _show(p,"circle_0",(0,-.19,0),w,(0,-p["root"][1],0))
            _show(p,"circle_1",(0,-.35,0),w*(1+.056*cos(tau*lap)),(0,-p["root"][1]+18,0))
            _show(p,"arc",(0,-16,0),(1.09*w,.74*w,1.09*w),(0,38-32*sin(tau*lap-.76),7))
        _show(p,"eyes",(0,0,0),fire)
        _show(p,"edge",(0,0,0),fire)
    else:
        if key in ("w","longrush","brake"):
            stop={"w":.65,"longrush":.82,"brake":.375}[key]
            e=_gate(t,.09,.23,stop,stop+.27)
            for s in SIDES:
                _show(p,"surf_"+str(s+1),(0,-1.1,1+1.7*sin(18*t)),e*(1.13 if key=="longrush" else 1))
            _show(p,"spray",(0,-.5,-8),_gate(t,stop-.06,stop+.055,stop+.12,stop+.35))
        elif key in ("self","e"):
            wave(.35,.68,1.16)
            arm,_=_fk(p,bones,"left_hand")
            s=_gate(t,.38,.62,.86,1.23)
            pos=(0,-15,-10) if key=="self" else (12,-16,-16)
            _show(p,"bastion",_mix(arm,pos,_u(t,.43,.68)),s*(1.52 if key=="self" else 1),(0,0,t*42))
        elif key=="q":
            wave(.375,.92,.83)
            _show(p,"spray",(-3.5,-21,-41),_gate(t,.61,.69,.75,.88))
        elif key=="r":
            tip=_apply(_matrix(angles),(0,0,-21.18+p['weapon'][5]))
            pos=[x+y for x,y in zip(h,tip)]
            _show(p,"conductor",pos,_gate(t,.24,.4,.46,.54),(0,t*710,0))
            for i in range(2):
                start=.52+i*.115
                _show(p,"fork_"+str(i),(-11+20*i,-16,-11-4*i),
                      _gate(t,start,start+.045,start+.135,start+.25),(sin(t*63)*50,0,0))
            wave(.56,.8,1.16,True)
        elif key in ("move","shoal","sprint","walk"):
            side="right" if u<.5 else "left"
            pos,_=_fk(p,bones,side+"_foot")
            scale=_gate(u%.5,.06,.16,.18,.45)
            _show(p,"spray",(pos[0],-.15,pos[2]),scale*(.74 if key=="shoal" else .31))
        elif key in ("attack","alt","crit","stride"):
            start={"attack":.325,"alt":.35,"crit":.45,"stride":.7}[key]
            _show(p,"spray",(-2,-19,-23),_gate(t,start,start+.06,start+.11,start+.26)*.57)
        elif key=="inspect":
            _show(p,"spray",(h[0],h[1],h[2]-8),.44*_gate(t,2.1,2.21,2.29,2.54))
    if key=="recall":wave(1,1.91,1,True)
    if key=="revive":wave(.1,1.42,.66,True)
    if key=="death":_show(p,"spray",(-10.75,-.16,1.2),_gate(t,.53,.64,.69,.89)*.64)
