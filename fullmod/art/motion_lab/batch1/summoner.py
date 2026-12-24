"""Oathkeeper and crimson wisp — authored at the shared 40 Hz review clock.
Hand and blade targets are in chest space. The nearby FX are schematic,
with distances compressed around the actor; no game logic is modified.
"""
from math import sin, cos, radians, degrees, atan2, acos, sqrt, pi, hypot
from weapons import _bone, _block, _taper

TAU = 2 * pi
SIDES = ((-1, 'right'), (1, 'left'))
DARK, BONE, GOLD = '#141525', '#fff0cd', '#e6b255'
SEA, JADE, GLINT = '#163d41', '#27bd98', '#c3ffef'
RED, ROSE, CYAN, ICE = '#bb1846', '#ff495d', '#41d7fc', '#e2faff'


def _spirit(p):
    _block(p, '#397498', 0, -1, 0, 3.6, 3.4, 3.4)
    _block(p, '#214060', 0, 1.9, 0, 2.3, 2.5, 1.9)
    _taper(p, CYAN, (0, 2.9, 0), (0, 4.1, 1.4), 1.45, .12)
    for s in (-1, 1):
        _block(p, ICE, .89*s, -.93, -1.72, .91, .55, .17)
        _taper(p, '#83e1ff', (1.21*s, 1.13, 0), (2.05*s, 2.36, -.8), .85, .72)
    _block(p, GOLD, -2.05, 2.36, -1.43, 1.55, .37, .42)
    _taper(p, ICE, (-2.05, 2.36, -1.45), (-2.6, .08, -4.3), .78, .12)


def _ritual(bones):
    # A compact staff appears from the open cuff. Four prongs hold a free gem.
    p = bones['weapon']['boxes']
    _taper(p, '#432832', (0, 0, 1.4), (0, 0, -7.5), .81, .98)
    for z in (1.42, -1.45, -5.8, -7):
        _block(p, GOLD, 0, 0, z, 1.27, 1.24, .45)
    for x, y in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        c = BONE if y else SEA
        _taper(p, GOLD, (0, 0, -6.3), (1.74*x, 1.74*y, -8.1), .72, 1.08)
        _taper(p, c, (1.74*x, 1.74*y, -8.1), (1.28*x, 1.28*y, -11.3), 1.14, .07)
    p = _bone(bones, 'oath_gem', 'weapon', (0, 0, -9.45))
    _block(p, JADE, 0, 0, 0, 1.66, 1.66, 1.66)
    _block(p, GLINT, 0, 0, -.85, 1.11, 1.11, .2)
    p = _bone(bones, 'fx_bolt', 'root')
    _taper(p, SEA, (0, 0, 6), (0, 0, 0), .07, 1.9)
    _taper(p, JADE, (0, 0, 0), (0, 0, -3), 1.9, .12)
    _block(p, GLINT, 0, 0, -.3, 1.4, 1.4, 1.4)
    for s, side in SIDES:
        p = _bone(bones, 'cuff_'+side, side+'_forearm', (0, 2, 0))
        # Open bell: the cuff rim surrounds the hand rather than filling it.
        for x, z in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            w, d = (.39, 4.26) if x else (4.27, .4)
            _block(p, '#10242c', 1.93*x, 1.52, 1.93*z, w, 3.84, d)
            _block(p, GOLD, 1.93*x, 3.11, 1.93*z, w*1.04, .49, d*1.04)
        _taper(p, SEA, (s*1.61, .06, 0), (s*2.4, 4.27, 1), 1.26, .23)
        _taper(p, JADE, (s*2.18, .22, 0), (s*2.42, 2.35, 0), .48, .15)
        p = _bone(bones, 'fx_sprite_'+side, 'root')
        _spirit(p)
        for sign in (-1, 1):
            p = _bone(bones, 'fx_sprite_wing_'+side+str(sign+1), 'fx_sprite_'+side, (1.1*sign, .96, .8))
            _taper(p, CYAN, (0, 0, 0), (3.8*sign, -3.7, .5), .84, .04)
            _taper(p, '#87b4ff', (0, .3, 0), (3.5*sign, -1.9, 1.1), .93, .07)
        p = _bone(bones, 'fx_burst_'+side, 'root')
        for j in range(6):
            a = j*TAU/6
            _taper(p, CYAN if j%2 else GLINT, (cos(a), sin(a), 0), (cos(a)*6, sin(a)*6, j%3-1), .94, .06)
    p = _bone(bones, 'fx_totem', 'chest')
    _block(p, GOLD, 0, -1.72, 0, 3.6, 3.05, 1.8)
    _block(p, '#91572e', 0, -1.55, -1, 3.37, 1.1, .22)
    _block(p, '#ffd56c', 0, -.65, -1.15, .73, 1.45, .68)
    _taper(p, GOLD, (0, -.15, 0), (0, 3.5, 0), 2.1, .8)
    _block(p, JADE, 0, 1, -1.1, 1, 1.2, .4)
    for s in (-1, 1):
        _block(p, GLINT, s*.91, -1.5, -1.14, .85, .83, .2)
        _taper(p, GOLD, (0, .45, 0), (3.63*s, -1.2, 0), 1.28, .46)
        _taper(p, JADE, (1.55*s, .45, 0), (3*s, 1.7, 0), .91, .12)
    p = _bone(bones, 'fx_covenant', 'root')
    for i in range(7):
        a = i*TAU/7
        x,z=6*cos(a), 6*sin(a)
        _taper(p, '#ffdd71' if i%2 else JADE, (x,0,z), (x,-27-3*(i%3),z), .71,.09)
        _block(p,GLINT,x,-5-i*2,z,.88,1.28,.88)
    for i in range(6):
        p = _bone(bones, 'fx_jaw_'+str(i), 'root')
        _block(p, DARK, 0, -.68, 0, 5.1, 1.56, 2.84)
        for s in (-1, 1):
            _taper(p, '#28233a', (1.45*s,-1,0), (2.24*s,-4.32,0), 2.38, 1.42)
            _taper(p, BONE, (2.24*s,-4.32,0), (.51*s,-8.55,-.76), 1.44,.08)
            _taper(p, JADE, (1.45*s,-1.3,-1.23), (2.24*s,-4.41,-.81), .42,.21)
        _block(p, GOLD, 0, -1.2, -1.35, 1.18, 1.35, .37)


def _wisp(bones):
    # Curved double bevel, heartstone and a red edge mounted at the grip pivot.
    p = bones['weapon']['boxes']
    _taper(p, DARK, (0,0,1.7), (0,0,-1.6), .65, .74)
    _block(p, ROSE, 0, 0, 1.64, .91,.91,.6)
    for s in (-1,1):
        _taper(p, '#658fab', (0,0,-1.44), (0,1.86*s,-1.76), .88,.48)
        _taper(p, ICE, (0,1.86*s,-1.76), (0,2.05*s,-2.89), .5,.07)
    _taper(p,'#325779',(0,0,-1.87),(0,-.14,-7.44),1.46,1.08)
    _taper(p,ICE,(0,-.14,-7.44),(0,-1.1,-10.85),1.09,.04)
    _taper(p,ROSE,(0,.73,-1.87),(0,.37,-7.4),.43,.36)
    _taper(p,CYAN,(0,-.79,-1.87),(0,-.69,-7.45),.38,.25)
    for s in (-1,1):
        _taper(p,ICE,(s*.74,0,-1.82),(s*.53,-.12,-7.4),.27,.13)
    p = _bone(bones, 'fx_edge', 'weapon')
    _taper(p, ROSE, (0,.69,-1.85),(0,-1.1,-11.7),.83,.19)
    for s,side in SIDES:
        p = _bone(bones,'fx_plume_'+side,'wing_'+side)
        _taper(p, RED, (.75*s,.32,-.65), (10*s,-7,3.14), 1.4,.39)
        _taper(p, ROSE, (.34*s,.78,-.98), (8.55*s,-3.75,1.76), .88,.12)
        p = _bone(bones,'fx_shard_'+side,'wingtip_'+side)
        _taper(p,ROSE, (0,0,-.83), (5.73*s,-4.4,.91), .93,.06)
        p = _bone(bones,'fx_cross_'+side,'root')
        for sign in (-1,1):
            _taper(p,CYAN, (0,0,0), (0,-.34,sign*19), 1.96,.07)
            _taper(p,ICE, (.91,-.36,sign*3), (.41,-.49,sign*15), .59,.09)
        p = _bone(bones,'fx_echo_'+side,'root')
        for sign in (-1,1):
            _taper(p,ROSE, (0,0,0), (0,-.71,sign*20), 1.26,.12)
        p = _bone(bones,'fx_stream_'+side,'root')
        _taper(p,ROSE,(0,0,0),(1.37*s,-1,14),1.35,.04)
        _taper(p,CYAN,(s,-1,1),(2*s,-2,9),.69,.04)
    p=_bone(bones,'fx_brow','head')
    for s in (-1,1):
        _taper(p,ROSE,(s*.73,-3.5,-4.1),(s*3.6,-4.6,-4.1),.73,.31)
        _block(p,'#ffb9be',s*1.55,-3.74,-4.44,1.13,.43,.24)
    p=_bone(bones,'fx_chest','body')
    for s in (-1,1):
        _taper(p,ROSE,(s*3.37,1.57,-3.42),(0,5.89,-3.76),.76,.41)
    p=_bone(bones,'fx_cut','root')
    for i in range(8):
        a,b=-1.22+i*.305,-.915+i*.305
        _taper(p, ROSE if i>1 else CYAN, (sin(a)*14,0,-cos(a)*14), (sin(b)*14,0,-cos(b)*14),
               .09+.96*sin(pi*i/8), .09+.96*sin(pi*(i+1)/8))
    p=_bone(bones,'fx_soul','root')
    for s in (-1,1):
        _taper(p,ROSE,(0,-1.4,0),(0,1.4,0),1.35,.14)
        _taper(p,ICE,(0,-1.15,0),(1.5*s,.96,0),.65,.09)


def equip(hero, bones):
    bones['weapon']['boxes'].clear()
    # Seat the pommel inside the fist. Leave the knuckles free to turn the
    # blade without driving the end cap into the sleeve during a forward jab.
    bones['weapon']['offset'][2]=-1.38 if hero=='vex' else -1.04
    for sign,side in SIDES:
        bones[side+'_arm']['offset'][0]=sign*(6 if hero=='evoker' else 5.55)
    (_ritual if hero=='evoker' else _wisp)(bones)


def clips(hero):
    from compose import DATA
    out=[]
    priest=hero=='evoker'
    def add(key,name,group,d,c,cue,skill='',loop=False,marks=None):
        marks=marks or ([(c,'发力')] if c>=0 else [])
        out.append(dict(id=key,name=name,group=group,duration=d,contact=c,cue=cue,
                        skill=skill,marks=marks,loop=loop))
    def spell(k,d,c,cue,marks):
        add(k,DATA[hero]['skills'][k]['name'],'技能',d,c,cue,k,marks=marks)
    if priest:
        add('idle','合袖静候','待机',3.6,-1,'双袖合在腰前，背后誓带随呼吸轻摆。',loop=True)
        add('move','执礼常步','移动',1.1,-1,'脚跟交替着地，法袖稳在身前。',loop=True)
        add('attack','牙杖点射','普攻',.675,.15,'抽杖前点，契印从杖心脱出。','attack')
        spell('q',1.2,.30,'沙皇式挥杖前指，命令场上全体持剑侍从沿直线同步冲锋穿刺。',[(.125,'举杖点指'),(.30,'敕令冲锋'),(.675,'剑侍列阵')])
        spell('w',1.65,.25,'顿杖稳立，左手掌心向天升起召唤一尊悬空持剑灵侍。',[(.25,'立杖宣令'),(.50,'灵侍凝形'),(.95,'剑锋就位')])
        spell('e',1.2,.30,'双臂胸前交叉再骤然横劈，召唤两列交错剪合的地脊尖牙。',[(.15,'交臂蓄势'),(.30,'双颚剪合'),(.50,'交汇震爆')])
        spell('r',2.0,.65,'双袖大张高举不死图腾，赐予时光回溯契约金光。',[(.28,'高举图腾'),(.65,'降下誓约'),(.95,'圣光庇佑')])
        add('alert','开袖戒备','待机',2.4,-1,'杖首微扬，空掌朝前试探。',loop=True)
        add('inspect','循声问灵','待机',3.2,-1,'召出单只微灵，目送它绕过肩头回到袖口。',loop=True)
        add('walk','慎行慢步','移动',1.55,-1,'肩放低，前脚试探，小步拖慢袍摆。',loop=True)
        add('sprint','驱风疾行','移动',.75,-1,'前倾加长跨步，法袖交替开合，背后饰带飘起。',loop=True)
        add('turn','侧身顾盼','移动',1.2,-1,'先转头再撤半步，前臂护住躯干。')
        add('step_attack','顿步发令','普攻',1.125,.55,'迈步站定，借前脚承重向前送杖。','attack')
        add('attack_alt','挑杖送魂','普攻',.8,.20,'压低杖首，手腕向上挑出法弹。','attack')
        add('critical','重杖破阵','普攻',1,.30,'大幅转肩，重杖斜劈并由左手推出追光。','attack')
        add('passive','破咒契印','被动',1.4,.25,'杖击破印，双魂闻令向前疾扑。','passive')
        add('q_cancel','地脊牙 · 收印','技能',.85,.20,'结印被打断，手腕折回，不生成尖牙。','q')
        add('w_send','双魂 · 追令','技能',1.25,.35,'双手分开导向，双魂交错掠出。','w')
        add('e_solo','殉爆 · 孤阵','技能',1.05,.30,'未召出恼鬼时仅起近身牙阵。','e')
        add('r_cancel','图腾 · 失契','技能',1.25,.50,'仰头吟唱被截断，图腾崩落，身体前俯。','r')
        add('r_save','图腾 · 续命','技能',1.5,.40,'演示契约救下自己，重心下坠后被金绿光柱托起。','r')
    else:
        add('idle','悬刃游魂','待机',2.4,-1,'倒提绯痕剑，翼尖慢半拍回弹，双膝错开。',loop=True)
        add('move','逐风低掠','移动',1.2,-1,'上身前倾，剑随手拖在身后，双翼连续拨风。',loop=True)
        add('attack','绯刃斜切','普攻',.675,.175,'翼根带肩，斜切后用左手反向平衡。','attack')
        spell('q',1,.10,'红纹点燃，两翼收束，剑尖和身体沿同一轴冲刺旋斩。',[(.10,'点火'),(.40,'旋斩穿出'),(.58,'展翼制动')])
        spell('w',2.25,.05,'凯隐式掠墙灵体：双腿后收、双翼贴背如游鱼起伏穿行实体墙体。',[(.05,'灵化入墙'),(.8,'墙内潜游'),(1.85,'破壁显形')])
        spell('e',1.05,.20,'菲兹式倒悬鬼剑：180度倒立悬于铁剑剑柄顶端，随后空翻俯冲斜劈。',[(.12,'倒立撑剑'),(.48,'悬空不可选取'),(.78,'空翻劈落')])
        spell('r',1.375,.225,'凯隐式附影夺魂：直冲钻入敌方躯干潜伏，再按方向旋斩破体而出。',[(.10,'锁影'),(.25,'钻入附体'),(.72,'破体旋斩'),(.98,'悬停收剑')])
        add('alert','悬刃听风','待机',2,-1,'脚跟上提，剑尖向外警戒，两翼反复小幅换力。',loop=True)
        add('inspect','追逐魂火','待机',3.2,-1,'回头追视魂火，伸左手捉住，歪头看它溜走。',loop=True)
        add('walk','逆风缓飞','移动',1.6,-1,'身体直起顶风，双腿下垂，翼面张宽。',loop=True)
        add('sprint','剪翼疾飞','移动',.8,-1,'长距掠行，双翼紧贴身后，贴背冲风。',loop=True)
        add('turn','侧翼急转','移动',1.15,-1,'单侧翼突然收拢，通过肩胯错位改变飞行朝向。')
        add('step_attack','急停接斩','普攻',1,.45,'滑翔后先张翼减速，再向前送剑。','attack')
        add('attack_alt','回腕上挑','普攻',.8,.225,'剑从身下向外挑，手臂高过肩线。','attack')
        add('critical','坠翼重劈','普攻',1.1,.375,'抬膝抢高度，折翼俯冲后重劈。','attack')
        add('passive','索魂三击','被动',1.9,1.175,'斜切、反挑后第三击旋身一周，魂火回到胸前。','passive',marks=[(.175,'一斩'),(.625,'二挑'),(1.175,'夺魂'),(1.55,'回生')])
        add('q_phase','幽穿 · 薄暮突围','技能',1.35,.40,'先压低虚化，再把剑和翼尖压到同一条突进线上。','q')
        add('w_glide','薄暮 · 幽行','技能',1.2,-1,'虚化中的移动循环，剑收在侧后方。','w',True)
        add('e_phase','寒魄 · 破暮','技能',1.425,.50,'提前消耗虚化，红芒叠上蓝色十字，随后振翼提速。','e')
        add('r_cancel','夺魂 · 断势','技能',.9,.175,'锁定期间受控，向后弹开，闪斩未发生。','r')
    add('hit','正面受击','受击',.60,.10,'肩部先后撤，重心回稳后再抬头。')
    add('hit_side','侧向受击','受击',.75,.125,'左肩被击退，腰部拧转，右臂稳住平衡。')
    add('stun','失衡眩晕','受击',1.6,-1,'头部无力摇摆，手腕和肩松落，形成连续循环。',loop=True)
    add('death','折膝伏地' if priest else '折翼坠地','生死',1.45,.8,'膝部先着地，身体前折，最后垂下头。')
    add('revive','重拾契印' if priest else '振翼复苏','生死',1.75,.75,'从死亡末姿起身，重心回到待机位置。')
    add('recall','归墟仪式' if priest else '魂火折返','回城',3.2,2.45,'审阅缩时，蓄势后光芒升起，展示完整收势。')
    return out


def _ramp(t,a,b):
    u=max(0,min(1,(t-a)/(b-a)))
    return u*u*(3-2*u)


def _pulse(t,a,b,c,d):
    return _ramp(t,a,b)*(1-_ramp(t,c,d))


def _mix(a,b,w):
    return tuple(x+(y-x)*w for x,y in zip(a,b))


def _dot(a,b): return sum(x*y for x,y in zip(a,b))
def _unit(v): return tuple(x/max(.00001,sqrt(_dot(v,v))) for x in v)
def _cross(a,b):
    x,y,z=a
    i,j,k=b
    return y*k-z*j,z*i-x*k,x*j-y*i


def _matrix(angles):
    x,y,z=map(radians,angles)
    a,b,c=cos(x),cos(y),cos(z)
    d,e,f=sin(x),sin(y),sin(z)
    return ((b*c,c*d*e-a*f,d*f+a*c*e),(b*f,a*c+d*e*f,a*e*f-c*d),(-e,b*d,a*b))


def _angles(m):
    return [degrees(a) for a in (atan2(m[2][1],m[2][2]),atan2(-m[2][0],hypot(m[0][0],m[1][0])),atan2(m[1][0],m[0][0]))]


def _gem_origin(p, bones):
    """Sample the open staff once at release, independent of the returning arm."""
    xyz=(0,0,0)
    node='oath_gem'
    while node!='root':
        part=bones[node]
        transform=p.get(node,[0,0,0])
        delta=transform[3:6] if len(transform)>3 else (0,0,0)
        xyz=tuple(u+v+_dot(row,xyz) for u,v,row in zip(part['offset'],delta,_matrix(transform[:3])))
        node=part['parent']
    return xyz


def _arm(p,bones,s,side,goal,grip):
    # Analytical two-link reach. Elbows stay on the outside when sleeves meet.
    a=bones[side+'_forearm']['offset'][1]
    b=bones[side+'_hand']['offset'][1]
    aim=tuple(v-u for v,u in zip(goal,bones[side+'_arm']['offset']))
    dist=min(a+b-.025,max(abs(a-b)+.05,sqrt(_dot(aim,aim))))
    f=_unit(aim)
    pole=(s*1.15,.65,1.3) if 'wing_left' in bones else (s*.95,1,.87)
    bend=_unit(_cross(_cross(f,pole),f))
    along=(dist*dist+a*a-b*b)/(2*dist)
    outside=sqrt(max(0,a*a-along*along))
    y=tuple((dx*along+dy*outside)/a for dx,dy in zip(f,bend))
    x=_unit(_cross(f,bend))
    z=_cross(x,y)
    p[side+'_arm']=_angles(tuple(zip(x,y,z)))
    elbow=-acos((dist*dist-a*a-b*b)/(2*a*b))
    p[side+'_forearm']=[degrees(elbow),0,0]
    if grip is None:
        p[side+'_hand']=[-6,0,0]
    else:
        # Inverse forearm orientation makes the physical weapon track its aim.
        fore=[x,tuple(v*cos(elbow)+w*sin(elbow) for v,w in zip(y,z)),
              tuple(w*cos(elbow)-v*sin(elbow) for v,w in zip(y,z))]
        goal_axes=list(zip(*_matrix(grip)))
        p[side+'_hand']=_angles([[_dot(axis,col) for col in goal_axes] for axis in fore])


def _show(p,key,w,at=(0,0,0),rot=(0,0,0),size=(1,1,1)):
    if w>.001:
        p[key]=[*rot,*at,*[max(.001,v*w) for v in size]]


def _leg(p,s,side,y,z,toe=0):
    # Six-pixel thigh and four-pixel calf, ankle planted in the hip plane.
    length=min(9.999,max(2.01,hypot(y,z)))
    hip=atan2(z,y)-acos((length**2+20)/(12*length))
    knee=acos((length**2-52)/48)
    p[side+'_leg']=[degrees(hip),0,0]
    p[side+'_shin']=[degrees(knee),0,0]
    p[side+'_foot']=[toe-degrees(hip+knee),0,0]


def _lives(key,u):
    if key=='death': return _ramp(u,.07,.57), _ramp(u,.32,.88)
    if key=='revive': return 1-_ramp(u,.24,.81), 1-_ramp(u,.04,.62)
    return 0,0


def _hurt(key,t,u):
    hit=_pulse(t,0,.10,.13,.59) if key=='hit' else 0
    side=_pulse(t,0,.125,.17,.74) if key=='hit_side' else 0
    dizzy=1 if key=='stun' else 0
    return hit,side,dizzy


def _spirits(p,t,paths):
    for s,side in SIDES:
        amount,x,y,z,yaw=paths(s)
        _show(p,'fx_sprite_'+side,amount,(x,y,z),(-8,yaw,s*10*sin(t*9)))
        for d in (-1,1):
            _show(p,'fx_sprite_wing_'+side+str(d+1),1 if amount>.001 else 0,
                  rot=(0,-d*(26+30*cos(t*TAU*6)),d*19*sin(t*TAU*6)))


def _jaws(p,t,start,line=False,implosion=False):
    for i in range(6):
        age=t-start-(i*.075 if line else (i%2)*.025)
        opening=_pulse(age,0,.115,.22,.43)
        if line:
            x,z,yaw=0,-6-i*5.9,5*(-1)**i
        else:
            theta=(i+.5)*TAU/6
            r=14+5*(1-_ramp(age,.04,.24)) if implosion else 13
            x,z,yaw=r*sin(theta),-r*cos(theta),-degrees(theta)
        if opening>0:
            _show(p,'fx_jaw_'+str(i),1,(x,0,z),
                  (-9+26*_ramp(age,.11,.24),yaw,0),(.85+.15*opening,opening,.94))


def _ritual_pose(key,t,u,b,p):
    beat=TAU*u
    sway=sin(beat)
    breathe=cos(beat)
    fall,bow=_lives(key,u)
    hit,sidehit,stun=_hurt(key,t,u)
    turn=_pulse(u,0,.4,.6,1) if key=='turn' else 0
    guard=1 if key=='alert' else 0
    inspect=_pulse(u,.02,.23,.68,.98) if key=='inspect' else 0
    pace={'walk':.52,'move':.86,'sprint':1.27}.get(key,0)
    step=_pulse(t,0,.20,.27,.48) if key=='step_attack' else 0
    pace+=step
    phase=beat if not step else TAU*t/.84
    stride=sin(phase)*pace
    rush=(key=='sprint')
    call=key in ('w','w_send')
    burst=key in ('e','e_solo')
    channel=key in ('r','r_cancel','r_save','recall')
    charge=release=punch=recoil=0
    fired={'attack':.15,'step_attack':.55,'attack_alt':.20,'critical':.30,'passive':.25}.get(key)
    lift=hold=knock=raise_staff=contract=0
    if fired:
        ready=.37 if key=='step_attack' else 0
        charge=_pulse(t,ready,fired-.075,fired-.069,fired+.035)
        punch=_pulse(t,fired-.105,fired,fired+.085,fired+.39)
        recoil=_pulse(t,fired+.016,fired+.11,fired+.15,fired+.38)
        raise_staff=_pulse(t,ready,fired-.05,fired+.14,fired+.41)
    elif key in ('q','q_cancel'):
        # Azir Q: Commanding forward staff sweep + blade soldiers surging linearly forward
        charge=_pulse(t,0,.175,.18,.34)
        if key=='q':
            punch=_pulse(t,.18,.30,.52,.98)
            raise_staff=_pulse(t,.01,.18,.65,.95)
            def dash_cmd(s):
                d=_ramp(t,.24,.88)
                return _pulse(t,.08,.22,.82,1.12),s*(9-5*d),-17-2*sin(pi*d),-6-26*d,s*(14-14*d)
            _spirits(p,t,dash_cmd)
        else:
            knock=_pulse(t,.17,.29,.36,.76)
            raise_staff=_pulse(t,0,.16,.18,.41)
    elif call:
        # Azir W: Plant staff solidly, raise left palm skyward to materialize hovering blade soldier
        lift=_pulse(t,0,.25,.7,1.27)
        release=_pulse(t,.26,.61,.82,1.21)
        raise_staff=_pulse(t,.05,.25,1.0,1.45)
        if key=='w':
            def launch(s):
                a=t-.25-(s+1)*.035
                flight=_ramp(a,0,.54)
                return (_pulse(a,-.025,.20,.9,1.19),s*(10-4*flight),-8-16*flight,
                        -12-8*flight,s*(-12+12*flight))
            _spirits(p,t,launch)
        else:
            def guide(s):
                d=_ramp(t,.35,1.0)
                return _pulse(t,0,.15,.75,1.14),s*(13-21*d),-15-7*d+s*3*sin(pi*d),-9-18*d,26*s*(1-d)
            _spirits(p,t,guide)
    elif burst:
        # Swain E + Intersecting Diagonal Jaws: cross arms inward then whip apart horizontally!
        lift=_pulse(t,0,.14,.165,.30)
        punch=_pulse(t,.17,.30,.45,.96)
        recoil=_pulse(t,.312,.405,.46,.86)
        for i in range(6):
            side_j = -1 if i<3 else 1
            step_j = i%3
            age = t - .24 - step_j*.065
            opening = _pulse(age,0,.11,.22,.43)
            if opening>0:
                x_j = side_j*(12 - step_j*5.2)
                z_j = -8 - step_j*6.2
                _show(p,'fx_jaw_'+str(i),1,(x_j,0,z_j),(-9+26*_ramp(age,.11,.24),side_j*34,0),(.85+.15*opening,opening,.94))
        if key=='e':
            for s,side in SIDES:
                _show(p,'fx_burst_'+side,_pulse(t,.32,.45,.5,.75),(s*4,-18,-20),(0,0,35*s*t))
    elif channel:
        stamp={'r':.65,'r_cancel':.65,'r_save':.40,'recall':2.45}[key]
        lift=_pulse(t,0,stamp,.19+stamp,min(stamp+.81,t/u-.05 if u else 4))
        hold=_pulse(t,0,.22,stamp+.33,stamp+.65)
        if key=='r_cancel':
            knock=_pulse(t,.47,.62,.67,1.15)
            lift*=1-_ramp(t,.45,.73)
            hold*=1-_ramp(t,.47,.76)
        elif key=='r_save':
            knock=_pulse(t,0,.29,.33,.79)
        else:
            _jaws(p,t,stamp-.018,implosion=True)
        if key!='r_cancel':
            contract=_pulse(t,stamp-.025,stamp+.135,stamp+.36,stamp+.695)
            _show(p,'fx_covenant',contract,(0,0,0),(0,24*(t-stamp),0))
        _show(p,'fx_totem',hold,(0,-5-12.7*lift-4*contract,-8.4+1.1*lift),
              (-9+9*lift,8*sin(t*4),0),(1+contract*.3,1+contract*.3,1+contract*.3))
    if key=='passive':
        launch=_ramp(t,.28,1.08)
        _spirits(p,t,lambda s:(_pulse(t,.04,.24,.89,1.29),s*(13-8*launch),-18-3*sin(pi*launch),-3-22*launch,18*s))
    if key=='inspect':
        lift=inspect
        _spirits(p,t,lambda s:(inspect if s==1 else 0,12+3*sway,-21-7*inspect,-8*breathe,-35))

    # Feet trace a short closed step in place. The broad split mantle follows the hips.
    offset=1.08+.16*sway+stride*stride*.35+1.24*punch+.55*pace+.96*knock+1.4*stun
    offset-=.69*lift+.28*hold
    offset=offset*(1-fall)+4.39*fall
    p['root']=[0,-32*turn,0,0,0,0]
    p['hips']=[0,0,0,.62*stride-.63*sidehit,offset,0]
    for s,side in SIDES:
        phase_s=phase if s==1 else phase+pi
        swing=max(0,cos(phase_s))
        z=s*(.52-1.04*turn)-3.38*stride*s+5.2*fall
        toe=pace*(13*swing**2-7*max(0,sin(phase_s))**6)-52*fall
        _leg(p,s,side,10-offset-1.96*fall-1.8*pace*swing**2,z,toe)
    lean=3+1.5*breathe+pace*6+10*punch-5*charge-9*lift-13*hit+18*knock+12*stun-5*recoil
    twist=5*stride+15*charge-14*punch+38*sidehit-9*turn+13*inspect
    if burst: twist*=.18
    if channel: twist*=.18
    roll=.9*sway+12*sidehit+6*stun*breathe+(7*sin(t*10)*lift if call else 0)
    p['chest']=list(_mix((lean,twist,roll),(51,0,3),bow))
    p['head']=list(_mix((1-lean*.54+8*hit-22*lift+14*stun, -twist*.68-17*turn-18*inspect, -roll*.55+6*inspect),(23,0,-8),bow))
    for s,side in SIDES:
        p['ornament_'+side]=[4+pace*13+3*sin(2*beat+.6*s)+18*lift+22*bow,0,-s*(6+7*lift)-3*sway]
    p['codex']=[2*breathe+7*pace+6*lift,0,-roll*.5]
    _show(p,'weapon',max(guard,raise_staff))
    p['oath_gem']=[t*95*raise_staff,0,t*176*raise_staff+30*sway]

    for s,side in SIDES:
        arm=(s*2.08,-3.86+.12*breathe+s*.23,-7.4)
        if rush:
            arm=(s*8.15,-.88+s*1.53*stride,-3.72-s*2.7*stride)
        arm=_mix(arm,(s*7.6,-5.18+s*.86,-7.4),guard)
        arm=_mix(arm,(s*6.3,-2.2,-4.9),turn)
        grip=(-39,8,26)
        if inspect and s==1: arm=_mix(arm,(10,-9,-6.3),inspect)
        if fired or key in ('q','q_cancel'):
            if s==-1:
                sweep=key=='attack_alt'
                heavy=key=='critical'
                arm=_mix(arm,(-9.5,-2.5 if sweep else -13 if heavy else -8,-5.7),charge)
                grip=_mix(grip,(24 if sweep else -59,20,0),charge)
                arm=_mix(arm,(-6.7,-6.7-1.5*recoil,-10.1+1.3*recoil),punch)
                grip=_mix(grip,(-lean-13*recoil,-twist,7),punch)
            else:
                arm=_mix(arm,(3.6,-9.3,-6.8),charge)
                arm=_mix(arm,(6,-1,-7.6) if key=='q' else (9,-4,-3.1),punch)
        if call or burst:
            arm=_mix(arm,(s*14.6,-12.4 if call else -7.5,-3.75),lift)
            if key=='w':
                arm=_mix(arm,(s*(10.4+1.6*sin(t*10)),-17.2,-2.55),lift)
            if key=='w_send': arm=_mix(arm,(s*4.1,-7,-9.5),release)
            if burst: arm=_mix(arm,(s*(2.18+.58*recoil),-6.2,-9+recoil),punch)
        if channel:
            arm=_mix(arm,(s*(2.29+1.29*lift),-4.4-10.25*lift,-8+1.21*lift),hold)
        arm=_mix(arm,(s*7.1,-1.3,-4.65),max(knock,hit,sidehit,stun))
        arm=_mix(arm,(s*7.25,-1.05,-6.4),bow)
        _arm(p,b,s,side,arm,grip if s==-1 and (fired or key in ('q','q_cancel','alert')) else None)
        p['cuff_'+side]=[0,0,0,0,0,0,1+.15*lift,1.22-.48*max(raise_staff,lift,punch,guard),1+.17*lift]
    if fired and fired<=t<fired+.26:
        age=t-fired
        launch=p
        if age>0:
            launch={}
            _ritual_pose(key,fired,fired*u/t,b,launch)
        x,y,z=_gem_origin(launch,b)
        _show(p,'fx_bolt',_pulse(age,-.018,.025,.162,.26),
              (x-12*x*age/5,y,z-58*age),(0,0,age*400),
              (1.4,1.4,1.15) if key=='critical' else (1,1,1))


def _wisp_pose(key,t,u,b,p):
    beat=TAU*u
    sway=sin(beat)
    wave=cos(beat)
    fall,bow=_lives(key,u)
    hit,sidehit,stun=_hurt(key,t,u)
    guard=key=='alert'
    turn=_pulse(u,0,.4,.6,1) if key=='turn' else 0
    study=_pulse(u,0,.24,.72,1) if key=='inspect' else 0
    pace={'walk':.37,'move':.76,'sprint':1.16}.get(key,0)
    if key=='step_attack': pace=_pulse(t,0,.12,.18,.34)
    flutter=beat*{'idle':8,'alert':8,'inspect':11,'sprint':5,'move':6,'walk':5,'stun':3,'w_glide':4}.get(key,round(4*t/u) if u else 4)
    thrust=mist=flare=bank=swipe=draw=lift=spin=brake=vanish=drop=0
    dx=dy=dz=0
    cut=key
    power=0
    perch=0
    invert=0
    if key in ('q','q_phase'):
        start=.3 if key=='q_phase' else 0
        if start: mist=_pulse(t,0,.06,.39,.82)
        a=t-start
        thrust=_pulse(a,0,.115,.38,.68)
        flare=_pulse(a,0,.09,.39,.79)
        brake=_pulse(a,.36,.49,.56,.8)
        flight=_ramp(a,.10,.40)
        dz=-14*flight
        dy=-2*sin(pi*flight)
        spin=360*_ramp(a,.10,.52)
        bank=19*thrust-14*brake
    elif key in ('w','w_glide'):
        # Kayn E Wall Phase: sleek horizontal swimming body undulation through solid stone
        mist=1 if key=='w_glide' else _pulse(t,0,.085,1.85,2.16)
        dx=2.6*sway*mist
        dy=-1.4*wave*mist
        bank=22*wave*mist
        if key=='w': dz=-9*_ramp(t,.06,1.84)
    elif key in ('e','e_phase'):
        # Fizz E Playful/Trickster: invert 180° upside-down perched atop iron sword pommel, then flip into overhead slam!
        start=.24 if key=='e_phase' else 0
        if start: mist=_pulse(t,0,.05,.25,.42)
        a=t-start
        perch=_pulse(a,.05,.18,.52,.66)
        invert=180*_ramp(a,.04,.18) + 180*_ramp(a,.54,.76)
        draw=_pulse(a,0,.12,.14,.22)
        swipe=_pulse(a,.64,.76,.82,.98)
        power=_pulse(a,.70,.82,.88,1.02)
        brake=_pulse(a,.72,.86,.92,1.04)
        dy=-8.5*perch - 2.2*sin(a*12)*perch + 3.2*swipe
        dz=-5.5*_ramp(a,.52,.78)
        bank=14*sin(a*9)*perch + 28*swipe
        flare=_pulse(a,.08,.2,.72,.98)
        for s,side in SIDES:
            age=a-.68-(s+1)*.025
            size=_ramp(age,0,.12)
            _show(p,'fx_cross_'+side,_pulse(age,0,.06,.20,.36),(0,2.26,-5.5),(0,s*45,0),(1.1,1.1,size))
            if start:
                _show(p,'fx_echo_'+side,_pulse(age,.015,.08,.24,.40),(0,1.1,-5.5),(0,s*45,0),(1.3,1.3,size))
    elif key in ('r','r_cancel'):
        # Kayn R Umbral Trespass: lunge and vanish INSIDE target chest, then violently erupt outward in a spinning slash!
        flare=_pulse(t,0,.105,.88,1.25)
        draw=_pulse(t,0,.115,.15,.245)
        if key=='r':
            vanish=_pulse(t,.18,.28,.62,.74)
            swipe=_pulse(t,.68,.80,.92,1.15)
            power=_pulse(t,.76,.92,1.08,1.30)
            brake=_pulse(t,.88,1.05,1.18,1.35)
            spin=360*_ramp(t,.68,1.08)
            dz=-12*_ramp(t,.12,.30) - 6*_ramp(t,.70,.95)
            dy=-3.5*draw - 5.2*swipe
            bank=24*draw - 48*swipe + 32*power
            _show(p,'fx_cut',_pulse(t,.72,.82,.96,1.16),(0,-19,-14),(-6,-21,44))
            _show(p,'fx_soul',_pulse(t,.24,.34,.64,.78),(0,-18,-12),(0,0,t*540),(1.45,1.45,1.45))
        else:
            flare*=1-_ramp(t,.17,.33)
            hit=_pulse(t,.16,.25,.32,.84)
            dx=4*hit
            dz=5*hit
    elif key in ('attack','attack_alt','critical','step_attack','passive'):
        c={'attack':.175,'attack_alt':.225,'critical':.375,'step_attack':.45,'passive':.175}[key]
        if key=='passive':
            if t>.46: cut='attack_alt'; c=.625
            if t>.89: cut='spin'; c=1.175
        high=cut=='critical'
        flip=cut=='attack_alt'
        whirling=cut=='spin'
        a=t-c
        draw=_pulse(a,-(.36 if high else .16),-.08,-.072,.035)
        swipe=_pulse(a,-.09,.022,.067,.24 if key=='passive' else .39)
        lift=draw if high else 0
        bank=(15*draw-26*swipe)*(-1 if flip else 1)
        brake=_pulse(a,.01,.112,.138,.245 if key=='passive' else .43)
        dy=-5.9*lift+2*swipe
        dz=-3*swipe
        if whirling:
            spin=360*_ramp(a,-.20,.245)
            flare=_pulse(a,-.17,-.04,.17,.46)
            life=_ramp(a,.09,.45)
            _show(p,'fx_soul',_pulse(a,0,.11,.39,.57),(7*(1-life),-21-4*sin(pi*life),-16+11*life),(0,0,life*190))
        tilt=-36 if flip else 67 if high else 0 if whirling else 33
        _show(p,'fx_cut',_pulse(a,-.052,.04,.09,.24),(0,-20.6,0),(0,15-140*a,tilt))
    elif key=='inspect':
        _show(p,'fx_soul',study,(10+4*sway,-24+2.45*wave,-8+1.12*sway),(0,0,360*u))
    elif key=='recall':
        lift=_pulse(t,.25,.85,1.85,2.40)
        spin=-360*_ramp(t,.68,2.44)
        flare=_pulse(t,.13,.65,2.49,3.03)
        vanish=.68*_pulse(t,2.12,2.45,2.50,3.15)
        dy=1.5*lift-9*_pulse(t,1.65,2.46,2.53,3.06)
        _show(p,'fx_soul',flare,(11*sin(beat),-10-15*u,-11*cos(beat)),(0,0,300*u))

    # Lift follows wing downstrokes with a small phase delay. Body turns occur about the pelvis.
    heat=max(flare,mist)
    for mark in ('fx_chest','fx_brow','fx_edge'):
        _show(p,mark,heat)
    flit=sin(flutter)
    rise=-4.85+.76*sway+.18*cos(flutter-.2)+dy+1.35*mist-.9*pace+1.2*stun
    p['root']=[0,0,0,dx,rise*(1-fall),dz]
    bank+=19*turn+12*sidehit+8*stun*sway-6*study
    pitch=7+21*pace+27*thrust+38*mist-8*brake-13*hit+13*stun+7*swipe
    yaw=33*turn+12*draw-19*swipe+25*power-18*study+21*sidehit
    scale=max(.08, 1-.90*vanish-.15*mist)
    p['hips']=[invert,spin+turn*23,0,.43*sway,4.58*fall,0,scale,scale,scale]
    p['chest']=list(_mix((pitch,yaw,bank+2*sway),(47,0,-6),bow))
    # Keep the chin clear of the shoulder guard on the second bank of the blink.
    p['head']=list(_mix((-pitch*.83+13*stun,-yaw*.7-17*study,-bank*(.11 if key=='r' else .52)-3*sway), (22,0,8),bow))
    for s,side in SIDES:
        knee=17+16*pace+8*s*wave+18*draw-9*thrust-10*mist+26*perch
        thigh=8+s*9+19*pace+16*thrust+48*mist-21*lift-6*guard-22*perch
        _leg(p,s,side,3.8,5.55,-49)
        for suffix,pose in [('_leg',(thigh-4*sway,0,-s*6)),('_shin',(knee,0,0)),('_foot',(15+6*s*wave+25*mist,0,0))]:
            p[side+suffix]=list(_mix(pose,p[side+suffix],fall))

        # Two separately driven joints, rolled out of phase while banking.
        fold=17+14*pace+28*thrust+42*mist-18*brake-9*draw-14*perch
        amplitude=max(5,17+6*pace-13*thrust-12*mist-7*stun+6*perch)
        yaw_w=max(4,min(69,fold+12*flit+s*bank*.29))
        wag=amplitude*cos(flutter)-12*brake+16*thrust+7*mist
        p['wing_'+side]=list(_mix((4+6*flit,-s*yaw_w,s*wag),(7,-s*52,63*s),fall))
        p['wingtip_'+side]=list(_mix((4*flit,-s*(17+11*sin(flutter-.75)),s*amplitude*.82*cos(flutter-.74)),
                                     (18,-s*18,s*23),fall))
        _show(p,'fx_plume_'+side,heat)
        _show(p,'fx_shard_'+side,heat)
        _show(p,'fx_stream_'+side,max(thrust,mist,vanish), (s*(6+wave),-15+3*flit,4),
              (-4+flit*3,s*6,0),(1,1,.6+.45*thrust))

    hand=(-8.55,-.8+.45*sway,-1.9)
    guard_hand=(7.4,-2.45-.57*sway,-3.41)
    sword=(111+4*wave,7,13)
    def reach(a,r,l,w):
        nonlocal hand,sword,guard_hand
        hand=_mix(hand,a,w)
        sword=_mix(sword,r,w)
        guard_hand=_mix(guard_hand,l,w)
    reach((-8,-4,-6.6),(-26,21,5),(8,-5,-4.7),guard)
    reach((-10,-3,4.2),(146,19,10),(8,-3.25,-5.33),min(1,pace+mist))
    if key in ('q_phase','e_phase'):
        # The blade must clear the folded wing before the dash or crosscut.
        reach((-11,-7,-4.6),(14,29,4),(10,-3,0),_pulse(t,.12,.30,.38,.62))
    reach((-11,-3,-.5),(94,18,3),(10,-10,-6),study)
    reach((-11,-4,-5.5),(67,26,4),(11,-5,1),turn)
    if cut=='attack_alt':
        reach((-9,-1,-3.4),(65,22,5),(9,-7,-5),draw)
        reach((-7,-12,-8),(-47,-15,0),(10,-1,1),swipe)
    elif cut=='critical' or key=='recall':
        reach((-10,-15,-4),(-59,19,6),(9,-11,-4),lift)
        reach((-7,-4.1,-9),(21,-26,8),(12,-9,1),swipe)
    elif cut=='spin':
        reach((-12,-7,-4),(15,51,9),(11,-6,-3),max(draw,flare))
        reach((-14,-9,-5),(0,67,6),(13,-7,1),swipe)
    else:
        reach((-12,-11,-4),(-36,40,2),(8.8,-6,-4),draw)
        reach((-4,-6,-9.57),(8,-49,-17),(11,-4,1.5),swipe)
        reach((-10,-9.1,-7.4),(-5,36,0),(10,-7,-4),power)
    reach((-5.8,-12.8,-8.8),(-32,-4,0),(10,-2,3.5),thrust)
    # Fizz E inverted sword-pommel perch: right hand holds sword straight upward (world down when inverted!)
    reach((-2.5,-13.8,-2.5),(-88,0,0),(11,-4,2),perch)
    reach((-8,-1.1,-1.46),(89,0,0),(8,-1.2,-1),max(stun,hit,sidehit))
    reach((-8.1,-2.55,-6.4),(-32,32,2),(7,-2,-6.8),bow)
    sword=_mix(sword,(-30,25,2),fall*.55*(1-bow))
    _arm(p,b,-1,'right',hand,sword)
    _arm(p,b,1,'left',guard_hand,None)


def sample(hero,key,t,duration,bones):
    p={name:[0,0,0,0,0,0,.001,.001,.001] for name in bones if name.startswith('fx_')}
    if hero=='evoker':
        p['weapon']=[0,0,0,0,0,0,.001,.001,.001]
        _ritual_pose(key,t,t/duration,bones,p)
    else:
        p['weapon']=[0,0,0]
        _wisp_pose(key,t,t/duration,bones,p)
    return p
