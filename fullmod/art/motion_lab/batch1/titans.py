"""First review: the village forge and the deep dark. Times below are review seconds.

The golem's shoulders carry pendulous iron, the warden follows sound with its
feelers before the trunk catches up. No baked world translation for walk cycles.
"""
from math import sin, cos, pi, tau, radians, degrees, sqrt, acos, atan2, asin
from weapons import _bone, _taper, _block

IRON = 'iron_golem'
SIDES = (('right', -1), ('left', 1))


def clips(hero):
    rows = []

    def clip(id, name, group, duration, cue, skill='', contact=-1, *marks, loop=False):
        rows.append(dict(id=id, name=name, group=group, duration=duration, cue=cue, skill=skill,
                         contact=contact, marks=list(marks), loop=loop))
    if hero == IRON:
        clip('idle','村口驻守','待机',3.8,'承重腿轻换，双腕迟于肩甲回荡，胸花轻颤。',loop=True)
        clip('move','铸铁阔步','移动',1.3,'脚掌落地后肩甲下沉，长臂摆向对侧。',loop=True)
        clip('attack','锻铁巨腕 · 直拳','普攻',.925,'右肩拉弓，拳峰顶出后肘部折回。','attack',.275,(.15,'沉腕'),(.275,'冲拳'),(.425,'止摆'))
        clip('q','破空重拳','技能',1.125,'右肩压到最低，拳峰从脚边抄起，掀开前方一列碎石。','q',.35,(.225,'蓄铁'),(.35,'挑起'),(.475,'过顶'),(.75,'卸力'))
        clip('w','坚定铁域','技能',1.375,'波比式坚定风采：双铁臂胸前交叉再骤然横展，震开金色反突进穹顶结界拦截冲刺。','w',.22,(.12,'双臂蓄铁'),(.22,'结界爆开'),(.65,'金域守望'))
        clip('e','熔铸震击','技能',1.275,'双肩同起，双拳触地后金色炉纹由腕回流胸甲。','e',.30,(.175,'举锤'),(.30,'地裂'),(.55,'熔铸回流'))
        clip('r','英雄登场','技能',2.175,'加里奥式英雄登场：深蹲蓄力一飞冲天，高空张臂悬停锁定友军后陨石般重砸落地。','r',1.25,(.28,'深蹲蓄势'),(.55,'一飞冲天'),(1.25,'陨石砸地'),(1.65,'震波起立'))
        clip('guard','战备 · 护住村民','待机',2.45,'一臂横护，另一臂随时准备反击。',loop=True)
        clip('inspect','整备 · 扶正胸花','待机',3.1,'低头检查胸前虞美人，张指接住落瓣，再送回胸前。',loop=True)
        clip('walk','负重慢行','移动',1.85,'减速档，重心侧移后脚才离地。',loop=True)
        clip('sprint','增压奔袭','移动',.85,'高速档，前倾缩肘，提高跨步与抬膝幅度。',loop=True)
        clip('strafe','横挡补位','移动',1.5,'侧身移动，护臂始终放在危险方向。',loop=True)
        clip('turn','转身戒备','移动',1.4,'先寻声，再以两步调整肩线和朝向。')
        clip('stop_hit','截步出拳','普攻',1.425,'前脚踩稳才转肩，后脚蹬地把力量送入拳锋。','attack',.70,(.425,'踏实'),(.7,'出拳'))
        clip('backhand','锻铁巨腕 · 左摆','普攻',1,'重心先让给右腿，左腕由外向内扫出。','attack',.275,(.275,'横扫'))
        clip('crit','暴击 · 双腕抛掀','普攻',1.225,'双拳从低处托起，肩甲反扭抵消重腕惯性。','attack',.275,(.275,'抛掀'),(.45,'最高点'))
        clip('passive','百炼裂躯 · 四阶','被动',3.45,'四次冲击由胸口向四肢传递，裂纹分四阶增生。','passive',.3,(.3,'八成生命'),(.95,'六成'),(1.6,'四成'),(2.25,'两成'))
        clip('self','铁誓 · 独守','技能',1.2,'附近无队友时，金属护片从双腕向胸口合拢。','w',.06,(.06,'守誓'),(.325,'交臂'))
        clip('lock','镇压 · 持握','技能',1.2,'单独观察压制段的腕锁、屈肘和持续加压。','r',-1,loop=True)
        clip('release','镇压 · 失手','技能',.925,'目标脱离，手臂空合，脚跟压住前冲惯性。','r',-1,(.3,'失去目标'))
        clip('hurt','受击 · 铁屑','反应',.775,'左肩偏转卸力，铁屑沿来力方向剥落。','',.1,(.1,'中击'))
        clip('stun','眩晕 · 齿轮卡滞','反应',1.6,'传动受阻，肩部两次尝试抬起，腕部继续摆动。',loop=True)
        clip('death','阵亡 · 停炉','生死',2.075,'一膝先跪，重腕撑地，最后头和冠甲垂落。','',.9,(.525,'跪地'),(.9,'双腕撑地'),(1.6,'停炉'))
        clip('rise','复活 · 重燃','生死',2.25,'从停炉终姿起身，先握拳，再靠腿部顶起整副铁架。','',.875,(.375,'点火'),(.875,'撑起'))
        clip('recall','回城 · 守望之花','回城',3.4,'左掌托花，右臂守在胸口，金属护环向上合拢。','',2.6,(1.1,'献花'),(2.6,'归乡'))
    elif hero == 'warden':
        clip('idle','深暗静听','待机',3.4,'双触角交替探查，胸前魂核保持双脉搏。',loop=True)
        clip('move','循振踏步','移动',1.175,'低头探路，胸肩随每次脚步有延迟的前冲。',loop=True)
        clip('attack','幽匿重爪 · 砸拍','普攻',.95,'猛抬右爪，指尖朝下压过目标，胸腔滞后制动。','attack',.275,(.15,'扬爪'),(.275,'砸拍'))
        clip('q','撼地盲叩','技能',1.4,'头后仰，双爪张开，落地时声纹沿裂缝走向四周。','q',.55,(.325,'闷吼'),(.55,'双爪叩地'),(.775,'余震'))
        clip('w','幽匿听井','技能',1.75,'右爪贴地，两次间隔0.75秒的井振分别带动一侧触角。','w',.25,(.25,'首振'),(1,'二振'))
        clip('e','循声索命 · 双纹','技能',1.1,'先偏头辨位，再伸爪扣紧，两道声纹被扯近。','e',.3,(.125,'听声'),(.3,'锁定'),(.55,'扯回'))
        clip('r','深暗音爆','技能',1.85,'维克兹式胸腔开裂：双触角后抿、肋骨大张，吸气0.9秒后胸腔轰出穿墙音爆光柱。','r',.9,(.325,'引振'),(.725,'开膛聚核'),(.9,'深暗音爆'),(1.15,'重压反冲'))
        clip('guard','战备 · 逼近','待机',2.15,'垂头压肩，左右巨爪分别收紧。',loop=True)
        clip('inspect','嗅探 · 搜声','待机',3.75,'先以一侧触角贴近地面，随后向另一侧抬首寻找声源。',loop=True)
        clip('walk','缓步探路','移动',1.7,'减速档，双臂松垂，脚步迟疑。',loop=True)
        clip('sprint','狂怒追击','移动',.775,'高速档，压低胸膛向前扑进，触角向后飘。',loop=True)
        clip('strafe','绕声横移','移动',1.3,'横踏时脸朝声源，肩胛与爪子错开。',loop=True)
        clip('turn','惊觉转头','移动',1.15,'右触角先捕捉震动，头、胸、脚步依次跟上。')
        clip('stop_hit','刹步掏爪','普攻',1.325,'扑近目标前压腿制动，左爪贴地后撩起。','attack',.65,(.375,'停步'),(.65,'掏击'))
        clip('backhand','幽匿重爪 · 左扫','普攻',1.025,'头向左侧偏移，左爪掠过胸前。','attack',.275,(.275,'扫过'))
        clip('crit','暴击 · 裂骨爪','普攻',1.15,'双爪一前一后撞出，胸腔在第二次冲击后收紧。','attack',.275,(.275,'前爪'),(.4,'后爪跟进'))
        clip('passive','深暗回响 · 三层','被动',3.25,'两次脚步积累前两层，第三次攻击声引爆胸口魂火。','passive',.3,(.3,'左侧脚步'),(1.3,'右侧脚步'),(2.3,'攻击声'))
        clip('trace','循声索命 · 单纹','技能',.9,'只追加一层并减速，张开的爪子不回扯目标。','e',.3,(.3,'补纹'))
        clip('terror','循声索命 · 满纹','技能',1.35,'三层声纹齐聚时回扯，贴脸低吼造成恐惧。','e',.3,(.3,'锁定'),(.525,'回扯'),(.65,'恐惧'))
        clip('cancel','音爆 · 蓄力受阻','技能',1.375,'蓄力过程中突然受控，胸前肋骨弹回，声能从两肩漏出。','r',-1,(.625,'中断'))
        clip('hurt','受击 · 魂火散逸','反应',.775,'右肋受到冲击，头部和触角反向摆动。','',.1,(.1,'中击'))
        clip('stun','眩晕 · 失聪','反应',1.4,'失去方向，垂首摇晃，触角无序抽动。',loop=True)
        clip('death','阵亡 · 魂息沉落','生死',1.925,'双爪抓地，肋骨一层层闭合，触角最后失去张力。','',.8,(.475,'失衡'),(.8,'撑地'),(1.525,'熄灭'))
        clip('rise','复活 · 重返深暗','生死',2.1,'从伏地终姿开始，胸腔先发出心跳，触角展开后才站直。','',.95,(.3,'心跳'),(.95,'抬首'))
        clip('recall','回城 · 幽匿共鸣','回城',3.5,'双爪召出深暗井，俯身把魂火送回井心。','',2.75,(.7,'探井'),(2.75,'归魂'))
    else:
        raise KeyError(hero)
    return rows


def _hinge(bones, names, pivot):
    first = bones[names[0]]
    origin = first['offset'][:]
    _bone(bones, pivot, first['parent'], origin)
    for name in names:
        old = bones.pop(name)
        old['offset'] = [a-b for a,b in zip(old['offset'],origin)]
        old['parent'] = pivot
        bones[name] = old
    return bones[pivot]['boxes']


def _ring(parts, color, radius=1., width=.06, count=20, start=0., stop=tau, depth=0., gap=0.):
    # Ring lies in X/Y; X rotation of 90 lays it flat.
    for i in range(count):
        lo = start + (stop-start)*i/count
        hi = lo + (stop-start)*(1-gap)/count
        _taper(parts, color, (radius*cos(lo),radius*sin(lo),depth),
               (radius*cos(hi),radius*sin(hi),depth),width,width*.83)


def equip(hero, bones):
    iron = hero == IRON
    tint, edge, metal = ('#ffbb43','#fff3c9','#6c716d') if iron else ('#09b9c5','#78fff3','#113d52')
    # A short articulated neck lets the low listening tilt clear the raised
    # inner shoulder plate. A solid collar fills the entire yaw range.
    if not iron:
        bones['head']['offset'][1] -= .58
        _block(bones['body']['boxes'],'#0e2331',0,-.28,0,5.25,2.52,3.56)
    # Lengthen segments, not pivot translations alone. Keep the shoulder socket
    # buried in the cuirass while giving the outer cap enough room to rotate.
    for side, sign in SIDES:
        a = bones[side+'_arm']
        a['offset'][0] = sign*(6.77 if iron else 6.64)
        _block(bones['body']['boxes'],metal,sign*4.9,2,0,2.9,2.4,2.5)
        for parent,child,length in [('arm','forearm',6.45 if iron else 5.85),
                                    ('forearm','hand',6.25 if iron else 5.35)]:
            f = bones[side+'_'+child]
            ratio = length / f['offset'][1]
            for box in bones[side+'_'+parent]['boxes']:
                for v in box['v']:
                    if v[1]>0: v[1]*=ratio
            f['offset'][1] = length
        palm = bones[side+'_hand']
        for j in range(3):
            finger=_bone(bones,side+'_digit_'+str(j),side+'_hand',
                         (sign*(j-1)*(1.25 if iron else 1.08)+sign*.35,.45,-1.6))
            if iron:
                _block(finger,'#777469',0,.68,0,.98,1.3,1.3)
                _block(finger,'#ece4cd',0,1.07,-.29,.9,.83,1.1)
            else:
                _taper(finger,'#16939c',(0,0,.4),(0,1.42,-.19),1.02,.86)
                _taper(finger,'#97e3cf',(0,1.4,-.19),(-sign*.12,2.25,-.88),.85,.12)
        if not iron:
            # The six original luminescent scales were baked into the head.
            # Carry each one on its own antenna section so no dots hang in air.
            flecks=[b for b in bones['head']['boxes'] if min(v[0]*sign for v in b['v'])>3.55
                    and max(abs(v[2]) for v in b['v'])<1]
            assert len(flecks)==6
            for j,n in enumerate(['horn_base_'+side]+[f'feeler_{side}_{i}' for i in range(1,5)]+['horn_tip_'+side]):
                name=f'antenna_{side}_{j}'
                parts=_hinge(bones,[n],name)
                fleck=flecks[j]
                bones['head']['boxes'].remove(fleck)
                for point in fleck['v']:
                    for d in range(3): point[d]-=bones[name]['offset'][d]
                parts.append(fleck)
            for j in range(4):
                rib=f'rib_{side}_{j}'
                _hinge(bones,[rib,rib+'_inner'],f'hinge_{side}_{j}')
        # Wrist tracers stay on the actual articulated hand, including while grabbing.
        f=_bone(bones,'fx_palm_'+side,side+'_hand',(sign*.18,1.28,-.45))
        _ring(f,tint,2.26,.32,10,0,tau,0,.2)
        _ring(f,edge,1.97,.16,12)
        bones['fx_palm_'+side]['rotation']=[90,0,0]
    if iron:
        for i in range(4):
            f=_bone(bones,f'fx_crack_{i}','body',(0,0,-3.05))
            x,y = [(.7,3.8),(.15,5.7),(.92,6.45),(.15,5.7)][i]
            for u,v in [[(-.1,2.7),(.45,2.1),(-.65,.6)],[(.7,3.8),(-.3,4.3),(-1.1,3.8)],
                        [(.15,5.7),(2.5,5.25),(3.2,4)],[(1.05,7.4),(.1,8.4),(.77,9.8)]][i]:
                _taper(f,'#5c392c',(x,y,0),(u,v,0),.37,.26)
                _taper(f,'#ffbb65',(x,y,-.2),(u,v,-.2),.16,.1)
                x,y=u,v
        f=_bone(bones,'fx_flower','left_hand',(0,2,-.8))
        _taper(f,'#438453',(0,-1,0),(0,2.4,0),.32,.23)
        for i in range(5):
            a=tau*i/5
            _taper(f,'#e23b3b' if i%2 else '#ff6d49',(0,2.25,0),(1.11*cos(a),2.85,1.11*sin(a)),.45,1.)
        _block(f,'#ffd763',0,2.86,0,.64,.48,.64)
        f=_bone(bones,'fx_chain','root')
        for i in range(9):
            d=i*1.65
            for k in (-.36,.36):
                _block(f,edge if i%2 else tint,k if i%2 else 0,d+.8,0 if i%2 else k,.27,1.92,.27)
            _block(f,tint,0,d+.01,0,1.1 if i%2 else .28,.3,.28 if i%2 else 1.1)
        f=_bone(bones,'fx_shield','chest',(0,-5,-10))
        for k in (-1,1):
            for a,b in (((0,-6),(4,-4)),((4,-4),(4,1)),((4,1),(0,5))):
                _taper(f,edge,(k*a[0],a[1],0),(k*b[0],b[1],0),.43,.45)
            _taper(f,tint,(0,-1,0),(2.65*k,-2.5,0),.87,.44)
        _taper(f,tint,(0,-3.8,.1),(0,2.4,.1),.92,.47)
        f=_bone(bones,'fx_restraint','root')
        for j in (-1,1):
            _ring(f,tint,3.9,.36,12,depth=j*1.48,gap=.08)
            _ring(f,edge,3.65,.15,12,depth=j*1.44)
        for j in range(4):
            a=pi*(j+.5)/2
            _block(f,'#8d7556',3.8*cos(a),3.8*sin(a),0,.65,.65,3.55)
        for j in range(3):
            f=_bone(bones,'fx_lift_'+str(j),'root')
            _taper(f,tint,(0,0,0),(0,-9,-3),1.15,.09)
            _taper(f,edge,(.71,0,-1.4),(.65,-7,-4.5),.47,.1)
    else:
        f=_bone(bones,'fx_heart','insignia',(0,0,-.89))
        _ring(f,edge,1.68,.22,14)
        _block(f,'#defffa',0,0,0,.54,2.55,.41)
        for j in range(4):
            _taper(f,tint,(0,0,0),(cos(j*pi/2)*1.42,sin(j*pi/2)*1.42,0),.74,.3)
        # Three concentric travelling pressure fronts with a 55 degree mouth.
        for j in range(3):
            f=_bone(bones,'fx_front_'+str(j),'root')
            _ring(f,edge if j==0 else tint,1,.057,18,gap=.08)
            _ring(f,tint if j==0 else edge,.84,.034,11,gap=.32)
        f=_bone(bones,'fx_sonic','root')
        for i in range(-3,4):
            x=i*.173
            _taper(f,edge if not i else tint,(0,0,0),(x,.024*sin(i*4),-1),.039,.005)
        f=_bone(bones,'fx_tether','root')
        _taper(f,tint,(0,0,0),(0,0,-1),.45,.23)
        for i in range(3):
            f=_bone(bones,f'fx_mark_{i}','root')
            _taper(f,edge,(0,-1.38,0),(.52,0,0),.23,.48)
            _taper(f,tint,(.52,0,0),(0,1.38,0),.48,.23)
            _taper(f,tint,(0,1.38,0),(-.52,0,0),.23,.48)
            _taper(f,edge,(-.52,0,0),(0,-1.38,0),.48,.23)
    for j in range(2):
        f=_bone(bones,'fx_ripple_'+str(j),'root')
        _ring(f,tint if j else edge,1,.047,24,gap=.19 if iron else .05)
    for i in range(7):
        f=_bone(bones,'fx_debris_'+str(i),'root')
        _block(f,metal,0,0,0,.79,1.1,.76)
        _taper(f,tint,(-.06,-.58,0),(.11,-1.65,.04),.44,.13)


def _step(t,a,b):
    v=max(0.,min(1.,(t-a)/(b-a)))
    return v*v*(3-2*v)


def _gate(t,a,b,c,d):
    return _step(t,a,b)*(1-_step(t,c,d))


def _mix(a,b,w):
    return [x+(y-x)*w for x,y in zip(a,b)]


def _curve(t,*keys):
    """Monotone Hermite for each joint. Don't stop mid-arc at an inbetween."""
    if t<=keys[0][0]: return keys[0][1]
    if t>=keys[-1][0]:return keys[-1][1]
    i=1
    while keys[i][0]<t:i+=1
    a,p=keys[i-1]; b,q=keys[i]
    u=(t-a)/(b-a)
    def tangent(j,k):
        if j==0 or j==len(keys)-1:return 0
        l,m,r=keys[j-1:j+2]
        a=(m[1][k]-l[1][k])/(m[0]-l[0])
        b=(r[1][k]-m[1][k])/(r[0]-m[0])
        return 2*a*b/(a+b) if a*b>0 else 0
    return [v+(q[k]-v)*u*u*(3-2*u)+(b-a)*u*(1-u)*((1-u)*tangent(i-1,k)-u*tangent(i,k))
            for k,v in enumerate(p)]


def _matrix(x,y,z):
    x,y,z=map(radians,(x,y,z))
    a,b,c,d,e,f=cos(x),sin(x),cos(y),sin(y),cos(z),sin(z)
    return ((e*c,e*d*b-f*a,e*d*a+f*b),(f*c,f*d*b+e*a,f*d*a-e*b),(-d,c*b,c*a))


def _xyz(m,v):
    x,y,z=v
    return [a*x+b*y+c*z for a,b,c in m]


def _leg(out, side, sign, drop, shift, travel, step, lift, sidestep):
    # Plant ankle at a known world-space point using the original 6+4 shin chain.
    dx=sign*.8+sidestep-shift
    dz=-step-travel
    dy=max(.4,10-drop-lift)
    length=sqrt(dx*dx+dy*dy+dz*dz)
    if length>9.999:
        dy=sqrt(max(.15,99.98-dx*dx-dz*dz))
        length=sqrt(dx*dx+dy*dy+dz*dz)
    length=max(2.01,min(9.999,length))
    roll=-atan2(dx,dy)
    knee=acos((length*length-52)/48)
    thigh=atan2(dz,sqrt(dx*dx+dy*dy))-atan2(4*sin(knee),6+4*cos(knee))
    out[side+'_leg']=[degrees(thigh),0,degrees(roll)]
    out[side+'_shin']=[degrees(knee),0,0]
    # Inverse of Rz(roll) Rx(knee+thigh) keeps the entire sole horizontal.
    x=-knee-thigh
    z=-roll
    out[side+'_foot']=[degrees(atan2(sin(x)*cos(z),cos(x))),
                       -degrees(asin(sin(x)*sin(z))),degrees(atan2(cos(x)*sin(z),cos(z)))]


def _base(iron,p):
    breath=sin(p)
    sway=sin(p*2)
    body=([.57+.12*breath,.28*sway,.06*breath,3.4+1.3*breath,3*sin(p),1*sway,1,4*sway,0] if iron
          else [1.02+.23*breath,.41*sway,-.1,13.2+2.1*breath,4*sway,2*sin(p),-3+3*sway,6*sin(p),3*cos(p)])
    # Arm tuple: flexion, outward yaw, abduction, elbow curl, wrist bend, grip.
    a=([(-5+2.3*sin(p-.6*s),2,4+s*breath,9+1.5*s*sway,-2,.46) for s in (-1,1)] if iron
        else [(-14+4*sin(p-.65*s),5,8+2*s*sway,20+4*s*breath,-3,.26) for s in (-1,1)])
    return body,a


def _stride(iron,key,p):
    slow,fast,side=key=='walk',key=='sprint',key=='strafe'
    reach=1.65 if slow else 3.72 if fast else 2.66
    lift=1.25 if slow else 3.52 if fast else 2.25
    angle=15 if slow else 46 if fast else 31
    drop=(.74 if iron else 1.18)+(.83 if fast else .4)*(.55+.45*cos(2*p-.68))
    body=(drop,-.74*sin(p),.1,(16 if iron else 26) if fast else 5 if iron else 13,
          (8 if iron else 12)*cos(p)-(19 if side else 0),-3*sin(p-.37),
          -9 if fast else -2,16 if side else -5*cos(p),-2*sin(p))
    arms=[]; feet=[]
    for s in (-1,1):
        w=s*cos(p-.37)
        arm=angle*w
        arms.append((arm-(6 if iron else 13),3,10+3*s*sin(p),
                     (8 if iron else 21)+(24 if fast else 9)*(.5+.5*w),-7*w,.75 if fast else .38))
        if side:
            arms[-1]=(-43+s*18+w*7,7,23,33-s*12,1,.55)
        feet.append((0 if side else reach*s*cos(p),lift*max(0,-s*sin(p))**2,
                     .98*s*cos(p) if side else 0))
    return body,arms,feet


def _articulate(iron,bones,out,body,arms,feet):
    drop,x,z,pitch,yaw,tilt,nod,look,lean=body
    out['chest']=[pitch,yaw,tilt]
    arc=_step(abs(lean)+.31*abs(look),4,17)
    out['head']=[nod,look,lean,0,-arc*(.5 if iron else .73),0]
    for j,(side,s) in enumerate(SIDES):
        flex,spread,flare,curl,wrist,grip=arms[j]
        out[side+'_arm']=[flex,-s*spread,-s*flare]
        out[side+'_forearm']=[-curl,0,s*(5 if iron else 8)]
        out[side+'_hand']=[wrist,0,s*6*grip]
        for k in range(3):
            out[f'{side}_digit_{k}']=[(46 if iron else 63)*grip-8,0,s*(k-1)*7*(1-grip)]
    z+=3.41*_step(drop,2.25,5.5)
    out['hips']=[0,0,0,x,drop,z]
    for j,(side,s) in enumerate(SIDES):
        _leg(out,side,s,drop,x,z,*feet[j])


def _gesture(iron,key,t,d):
    """Chest keys (lower, lateral, back, tilt, twist, bank, head xyz) and individual arms."""
    loop=key in ('idle','guard','inspect','walk','move','sprint','strafe','lock','stun')
    p=t/d*tau if loop and t<d else 0
    home,arms=_base(iron,p if key=='idle' else 0)
    rt,lt=arms
    body=home; feet=[(0,0,0),(0,0,0)]
    blend=lambda a,b,w: _mix(a,b,w)
    if key in ('walk','move','sprint','strafe'):
        return _stride(iron,key,p)
    if key=='guard':
        body=[1.3+.24*sin(p*2),.46*sin(p),.2,7 if iron else 18,-22+3*sin(p),4,
              -4,20+4*sin(p*2),-2]
        arms=[(-36+5*sin(p),-16,11,61,3,.85),(-6+3*cos(p),12,10,24,-3,.62)] if iron else [
            (-38+7*sin(p),-8,21,40,7,.47+.4*sin(p)),(-21+5*cos(p),16,19,20,3,.5-.36*sin(p))]
    if key=='inspect':
        if iron:
            w=_gate(t,.2,.93,2.12,3)
            body=blend(home,(.78,.42,.2,8,6,1,21,-15,6),_gate(t,0,.54,2.32,d))
            arms=[blend(rt,(8,6,6,21,2,.35),w),
                  _curve(t,(0,lt),(.78,(-38,-19,9,69,11,.09)),(1.43,(-41,-22,6,82,-4,.04)),
                         (2.11,(-32,-24,5,73,1,.05)),(d,lt))]
        else:
            body=_curve(t,(0,home),(.55,(2,-.76,0,25,18,-9,7,19,-15)),
                        (1.45,(3.25,-.94,.32,33,28,-12,11,7,-6)),
                        (1.98,(1.45,.21,.34,4,2,3,-14,-32,13)),
                        (2.66,(1.86,.77,0,22,-22,9,-6,-7,5)),(d,home))
            arms=[blend(rt,(-54,4,17,10,-2,.21),_gate(t,.15,.72,1.38,2.16)),
                  blend(lt,(-38,26,18,13,7,.73),_gate(t,1.54,2,2.7,d))]
    if key=='turn':
        w=_gate(t,.07,.45,d-.52,d)
        body=blend(home,(1.52,.53,0,6 if iron else 14,38,4,1,0,0),w)
        body[7]+=28*_gate(t,0,.14,.35,.61)-23*_gate(t,d-.59,d-.43,d-.29,d)
        arms=[blend(rt,(-25,4,6,22,1,.7),w),blend(lt,(16,9,12,17,-4,.54),w)]
        feet=[(1.2*w,2*_gate(t,.17,.28,.29,.47),0),(-1*w,2*_gate(t,d-.47,d-.32,d-.31,d-.14),0)]
    if key in ('attack','backhand','crit','stop_hit'):
        if key=='stop_hit':
            wait=.425 if iron else .375
            if t<wait:
                b,a,f=_stride(iron,'move',tau*(t/wait*.4+.02))
                u=_step(t,wait*.52,wait)
                return blend(b,home,u),[blend(j,k,u) for j,k in zip(a,arms)],[blend(j,(0,0,0),u) for j in f]
            d-=wait; t-=wait
        if key=='crit':
            body=_curve(t,(0,home),(.17,(2.7,0,.55,19,10,-2,1,-8,0)),
                         (.37,(.53,0,-1.2,-7,-8,1,8,6,0)),(.68,(1.46,0,.2,8,5,-1,0,0,0)),(d,home))
            arms=[]
            for j,ref in enumerate((rt,lt)):
                lag=0 if iron else .118*j
                arms.append(_curve(t,(0,ref),(.137+lag,(32 if iron else -108,9,17,25,1,.88)),
                    (.275+lag,(-47 if iron else -67,-8,10,26,2,.96)),
                    (.445+lag,(-126 if iron else -49,0,7,18,-8,1)),(.83+lag,(4,8,4,24,-7,.54)),(d,ref)))
        else:
            left=key in ('backhand','stop_hit')
            s=1 if left else -1
            body=_curve(t,(0,home),(.144,(1.48,-s*.57,.55,2,-s*32,-s*6,0,s*24,0)),
                        (.275,(1.36,s*.34,-1.17,14 if iron else 21,s*17,s*5,-8,-s*16,0)),
                        (.41,(2.05,s*.63,-1.32,15 if iron else 26,s*26,s*8,-8,-s*12,0)),
                        (.7,(.92,-s*.21,.15,5,-s*6,-2*s,0,3*s,0)),(d,home))
            wind= (43,5,15,39,-4,.87) if iron else (-132,14,7,24,-8,.3)
            hit=(-92,1,12,12,1,.93) if iron else (-78,-5,16,13,-9,.82)
            follow=(-71,-6,10,17,-4,1) if iron else (-51,-10,15,14,9,1)
            if key=='backhand':
                wind=(-47,46,32,26,1,.5)
                hit=(-85,-16,6,17,-4,.96)
                follow=(-68,-26,7,34,-8,.9)
            elif key=='stop_hit' and not iron:
                wind=(17,5,12,22,7,.26); hit=(-54,-9,11,24,-4,.62); follow=(-103,-13,6,15,0,.92)
            arms=[rt,lt]
            j=int(left)
            arms[j]=_curve(t,(0,arms[j]),(.145,wind),(.275,hit),(.405,follow),
                           (.65,(-21,8,9,45,4,.69)),(d,arms[j]))
            arms[1-j]=_curve(t,(0,arms[1-j]),(.19,(-42,0,5,30,0,.79)),(.39,(34,6,15,11,-2,.56)),(d,arms[1-j]))


    if (iron and key=='e') or (not iron and key=='q'):
        hit=.30 if iron else .55
        h=hit-(.135 if iron else .159)
        body=_curve(t,(0,home),(h,(.45,0,.46,-9,1,0,-16,0,0)),
                    (hit,(5.57,0,-.95,48,0,0,-6,0,0)),(hit+.11,(5.7,0,-1.,49,0,0,-2,0,0)),
                    (hit+.29,(4.73,.16,-.63,42,-3,0,-10,0,0)),(hit+.67,(1,0,.24,7,1,1,3,1,0)),(d,home))
        arms=[]
        for j,ref in enumerate((rt,lt)):
            arms.append(_curve(t,(0,ref),(h-.02*j,(-153,6,0,19,-7,.8)),
                        (hit,(-44,1,9,13,3,.85 if iron else .15)),
                        (hit+.19,(-48,-1,11,11,3,.9 if iron else .23)),
                        (hit+.42,(-61,2,11,13,-5,.5)),(hit+.76,(9,4,8,15,-7,.56)),(d,ref)))
    if iron and key=='q':
        body=_curve(t,(0,home),(.215,(3.38,-.81,.45,25,29,-11,-9,-18,4)),
                    (.35,(1.84,-.6,-1,13,-11,-4,-6,12,1)),(.468,(.42,-.25,-.5,-7,-26,6,6,19,0)),
                    (.69,(1.1,.37,.2,6,-14,4,1,16,0)),(.932,(1.2,.18,0,9,3,-2,1,2,0)),(d,home))
        arms=[_curve(t,(0,rt),(.19,(26,3,16,17,1,.9)),(.27,(-11,2,7,10,0,1)),
                     (.35,(-71,-10,6,24,-3,1)),(.47,(-153,6,0,18,0,1)),(.55,(-148,2,0,15,-6,.9)),
                     (.74,(-61,4,5,34,4,.67)),(.945,(13,7,6,20,3,.5)),(d,rt)),
              _curve(t,(0,lt),(.24,(-48,-17,12,38,-2,.7)),(.42,(41,7,22,18,4,.92)),
                     (.8,(-21,0,5,19,-4,.52)),(d,lt))]
    if iron and key in ('w','self','recall'):
        own=key=='self'; recall=key=='recall'
        if recall:
            w=_gate(t,0,1.05,2.55,d)
            body=blend(home,(2,.16,-.45,12,13,3,18,-17,4),w)
            arms=[blend(rt,(-42,-27,6,53,2,.7),w),
                  blend(lt,(-33,-8,8,65,22,0),_gate(t,.01,.95,2.62,d))]
        else:
            # Poppy W Steadfast Presence: cross iron fists over chest -> explosive horizontal spread anti-dash dome!
            body=_curve(t,(0,home),(.14,(2.4,0,.4,20,0,0,10,0,0)),
                        (.26,(.6,0,-.5,-14,0,0,-16,0,0)),(.68,(1.1,0,-.2,-6,0,0,-8,0,0)),(d,home))
            arms=[_curve(t,(0,ref),(.14,(-54,-38,8,72,6,.95)),(.26,(-68,48,68,16,-8,.9)),
                         (.72,(-58,36,52,24,-4,.82)),(d,ref)) for ref in (rt,lt)]
    if iron and key in ('r','lock','release'):
        lock=key=='lock'
        sway=sin(p) if lock else sin((t-.35)*tau/1.2)*_gate(t,.35,.48,1.42,1.55)
        if lock:
            body=(.5+.25*sway,.2*sway,-.5,-10+2*sway,0,0,-14,0,0)
            arms=[(-112,34,64,14,-6,.75),(-112,34,64,14,-6,.75)]
        elif key=='release':
            body=_curve(t,(0,home),(.25,(3.1,0,.6,24,0,0,12,0,0)),(.52,(1.4,.2,-.3,12,6,-1,8,-3,0)),(d,home))
            arms=[_curve(t,(0,ref),(.22,(-46,24,26,34,2,.5)),(.5,(-32,12,18,22,1,.3)),(d,ref)) for ref in (rt,lt)]
        else:
            # Galio R Hero's Entrance: deep crouch -> rocket skyward with wide wingspan -> meteor superhero 3-point slam!
            body=_curve(t,(0,home),(.28,(4.6,0,.9,38,0,0,14,0,0)),
                        (.55,(.4,0,-.6,-16,0,0,-18,0,0)),(1.02,(.3,0,-.4,-12,0,0,-22,0,0)),
                        (1.25,(5.8,0,-1.1,54,0,0,-8,0,0)),(1.52,(5.5,0,-1.0,50,0,0,-4,0,0)),
                        (1.88,(1.8,0,.2,12,0,0,2,0,0)),(d,home))
            arms=[_curve(t,(0,ref),(.28,(22,14,22,38,4,.9)),
                         (.55,(-124,42,74,12,-8,.85)),(1.02,(-138,38,68,14,-6,.92)),
                         (1.25,(-52,4,14,14,4,1.) if j==0 else (34,12,28,22,-4,.9)),
                         (1.55,(-54,6,14,14,4,.95) if j==0 else (28,10,24,20,-4,.8)),
                         (d,ref)) for j,ref in enumerate((rt,lt))]
    if not iron and key=='w':
        body=_curve(t,(0,home),(.125,(1.6,-.4,.2,19,5,-6,-5,4,0)),
                    (.25,(4.73,-.35,-.44,38,-6,-9,-4,14,-10)),(.49,(4.3,-.23,0,35,0,-6,6,24,-12)),
                    (1,(4.91,-.4,-.38,39,-5,-8,3,-18,9)),(1.25,(3.42,.1,0,26,6,4,-10,-16,4)),(d,home))
        arms=[_curve(t,(0,rt),(.124,(-78,4,10,27,-6,.13)),(.25,(-42,0,12,11,1,.09)),
                     (.57,(-43,5,10,13,-5,.23)),(1,(-38,5,10,12,-1,.03)),(1.34,(-35,15,18,26,4,.57)),(d,rt)),
              _curve(t,(0,lt),(.24,(23,2,26,15,-7,.81)),(1,(10,4,22,8,-1,.67)),(d,lt))]
    if not iron and key in ('e','trace','terror'):
        short=key=='trace'; full=key=='terror'
        body=_curve(t,(0,home),(.126,(1.12,.23,.45,12,15,5,2,34,-14)),
                    (.3,(2.3,-.67,-1.11,26,-21,-9,-13,21,-4)),
                    (.56,(1.43,.42,.78,4,25,6,-7,-23,3) if not short else (1.83,-.32,-.4,15,-9,-3,1,14,-2)),(d,home))
        if full:
            body[3]+=18*_gate(t,.55,.71,.85,1.2)
            body[6]-=17*_gate(t,.51,.64,.82,1.06)
        arms=[_curve(t,(0,rt),(.15,(-30,15,21,47,-9,.52)),(.3,(-108,-12,13,12,-5,.04)),
                     (.405,(-101,-14,8,18,8,.16 if short else .97)),
                     (.55,(-73,-4,15,15,0,.2) if short else (15,0,28,93,23,1.)),
                     (d,rt)),_curve(t,(0,lt),(.33,(21,9,24,12,8,.66)),(.58,(-44,12,15,23,-4,.61)),(d,lt))]
    if not iron and key in ('r','cancel'):
        cancel=key=='cancel'
        rel=.625 if cancel else .9
        back=(2.2,0,.59,-7,0,0,-14,0,0)
        body=_curve(t,(0,home),(.24,(2.86,0,-.15,23,0,0,8,1,1)),
                    (rel-.075,back),(rel,(1.42,0,-.88,9,0,0,-8,0,0)),
                    (rel+.17,(3.19,.06,.8,28,7,6,8,1,3) if cancel else (2.7,0,1.61,-8,0,0,-9,0,1)),
                    (rel+.43,(2.26,.23,.62,22,2,-1,3,4,1)),(d,home))
        body[5]+=1.05*sin(59*t)*_gate(t,.29,rel-.08,rel,rel+.18)
        arms=[]
        for i,ref in enumerate((rt,lt)):
            arms.append(_curve(t,(0,ref),(.226,(-46,-9,10,39,3,.76)),(rel-.1,(27,7,43,16,-7,.23)),
                     (rel,(53,6,44,7,-16,.05)),(rel+.18,(-28,22,28,24,7,.8) if cancel else (58,8,28,13,0,.36)),
                     (rel+.48,(-26,12,17,21,3,.76)),(d,ref)))
    if key in ('passive','hurt','stun'):
        flinch=0; turn=0
        if key=='stun':
            body=(2.35+.34*sin(p*3),.68*sin(p),0,17+5*sin(p*2),10*sin(p),6*cos(p),13,12*cos(p),8*sin(p))
            arms=[(-16+8*sin(p*2+s),5,11+3*cos(p),12+8*sin(2*p),10,.1) for s in (-1,1)]
        else:
            pulses=[.1] if key=='hurt' else [.30,.95,1.6,2.25] if iron else [.3,1.3,2.3]
            for j,a in enumerate(pulses):
                flinch+=_gate(t,a-.09,a,a+.015,a+.38)
                turn+=(-1)**j*_gate(t,a-.06,a+.05,a+.13,a+.61)
            sign=1 if iron else -1
            body=blend(home,(2,sign*.34,.4,0,0,0,-7,0,0),flinch)
            body[4]+=turn*sign*14;body[5]+=turn*sign*6
            body[7]+=turn*(9 if iron else -36);body[8]+=turn*(5 if iron else -12)
            arms=[blend(ref,(-18+sign*s*13,8,24,28,7,.8),flinch) for ref,(_,s) in zip(arms,SIDES)]
            if iron:
                for arm in arms: arm[2]+=4*abs(turn)
    if key in ('death','rise'):
        u=t/d if key=='death' else 1-t/d
        if key=='rise': u=u*u*(2-u)
        body=_curve(u,(0,home),(.11,(1.3,.42,.4,2,4,6,-9,3,-2)),
                    (.28,(4.72,-.54,.35,25,-8,-8,-6,6,-3)),(.45,(5.8,0,-.93,52,0,0,-4,0,0)),
                    (.56,(5.34,.18,-.67,46,4,2,1,3,3)),(.88,(6.05,.4,-.91,58,6,6,12,-6,9)),(1,(6.05,.4,-.91,58,6,6,12,-6,9)))
        arms=[_curve(u,(0,ref),(.16,(19,5,11,12,-9,.25)),(.44,(-52,7,6,10,0,.22)),
                      (1,(-65+6*s,11,9,17,4,.25))) for ref,(_,s) in zip(arms,SIDES)]
        feet=[(-1.45*_step(u,.1,.36),0,0),(0,0,0)]
    if not iron and key=='recall':
        body=_curve(t,(0,home),(.64,(2,0,.3,-4,0,0,-18,0,0)),
                    (1.82,(2.73,0,.4,16,-8,0,8,6,2)),(2.75,(4.87,0,-.21,43,0,0,7,0,0)),(d,home))
        arms=[_curve(t,(0,ref),(.65,(-97,24,36,14,-4,.16)),(1.93,(-72,-11,7,19,6,.24)),
                      (2.75,(-58,-4,10,8,5,.07)),(d,ref)) for ref in arms]
    return body,arms,feet


def _point(bones,out,name,local=(0,0,0)):
    v=local
    while name!='root':
        part=bones[name]
        anim=out.get(name,(0,0,0))
        v=_xyz(_matrix(*anim[:3]),v)
        if any(part['rotation']): v=_xyz(_matrix(*part['rotation']),v)
        v=[v[i]+part['offset'][i]+(anim[i+3] if len(anim)>=6 else 0) for i in range(3)]
        name=part['parent']
    return v


def _touch(iron,key,t,d,bones,out,body,arms,feet):
    # Solve the pelvis height against the lowest knuckle instead of sliding
    # rigid limbs through the floor. Both feet are re-solved afterwards.
    if key not in ('q','e','w','rise','death','recall','inspect'):return
    depth=body[0]
    vulnerable=[]
    for side,_ in SIDES:
        # Propagate just the height row of the world matrix. Include curled
        # fingers, whose lowest point can change over the final two frames.
        row=(0,1,0)
        y=0
        def project(n,row,y):
            joint=bones[n]
            v=out[n]
            y+=sum(a*b for a,b in zip(row,joint['offset']))
            if len(v)>3: y+=sum(a*b for a,b in zip(row,v[3:6]))
            m=_matrix(*v[:3])
            return tuple(i*row[0]+j*row[1]+k*row[2] for i,j,k in zip(*m)),y
        def low(n,row,y):
            i,j,k=row
            return y+max(i*x+j*v+k*z for cell in bones[n]['boxes'] for x,v,z in cell['v'])
        for n in ('hips','chest',side+'_arm',side+'_forearm',side+'_hand'):
            row,y=project(n,row,y)
        vulnerable.append(low(side+'_hand',row,y))
        for j in range(3):
            n=f'{side}_digit_{j}'
            vulnerable.append(low(n,*project(n,row,y)))
    grounded=0
    if iron and key=='e':grounded=_gate(t,.224,.30,.43,.63)
    if not iron and key=='q':grounded=_gate(t,.458,.55,.72,.92)
    if not iron and key=='w':grounded=max(_gate(t,.18,.25,.36,.59),_gate(t,.72,1,1.08,1.3))
    correction=-max(vulnerable)
    change=min(0,correction)+min(6.45-depth,max(0,correction))*grounded
    if abs(change)>.0001:
        body=list(body)
        body[0]+=change
        _articulate(iron,bones,out,body,arms,feet)


def _fx(out,name,s,at=(0,0,0),rot=(0,0,0)):
    if isinstance(s,(float,int)): s=(s,)*3
    if max(s)>.001:
        out['fx_'+name]=[*rot,*at,*[max(.001,v) for v in s]]


def _wardensoul(out,bones,key,t,d):
    phase=t/d*tau if t<d else 0
    loop=key in ('idle','guard','inspect','walk','move','sprint','strafe','stun')
    clock=phase if loop else 0
    w=1 if loop else _gate(t,0,.12,d-.13,d)
    alert=.54 if key=='guard' else 1 if key in ('w','passive','terror','stun','e','inspect') else .09
    alert*=w
    charge=0;drain=0
    if key in ('r','cancel'):
        rel=.9 if key=='r' else .625
        charge=_gate(t,.18,rel-.08,rel+.05,rel+.43)
    if key=='passive':charge=.66*_gate(t,2.19,2.34,2.65,3.25)
    if key=='recall':charge=.8*_gate(t,.17,.64,1.61,2.7)
    if key=='q':charge=.59*_gate(t,.05,.3,.54,.85)
    if key=='death':drain=_step(t,.65,1.5)
    if key=='rise':drain=1-_step(t,.1,.68)
    beat=(.5+.5*cos(2*clock if loop else tau*t*2))**5
    beat+=.56*(.5+.5*cos((2*clock if loop else tau*t*2)-1.48))**11
    beat=beat*w+(1-w)*(1+.56*(.5+.5*cos(-1.48))**11)
    aperture=(.07*beat+.94*charge)*(1-drain)
    for side,s in SIDES:
        for j in range(6):
            # All six rest-space pivots share the same continuous flexure,
            # including the separately modelled luminous spots.
            k=j/5
            name=f'antenna_{side}_{j}'
            x,y,z=bones[name]['offset']
            theta=(3*sin(2*clock+s)+alert*(10*sin((9*clock if loop else t*33)+s)-5)
                   -14*charge+22*drain)*s
            a=radians(theta)
            xx=x-3.65*s;yy=y+5.8
            out[name]=[0,0,theta,(cos(a)-1)*xx-sin(a)*yy,sin(a)*xx+(cos(a)-1)*yy,
                       k*k*(.55*sin(clock+s)+alert*.66*sin((12*clock if loop else 40*t)+s)-1.3*charge+1.2*drain)]
        for j in range(4):
            u=aperture*(.86+.14*sin(j*pi/3))
            out[f'hinge_{side}_{j}']=[0,-s*54*u,-s*9*u,s*.14*u,0,-.13*u]
    for i in range(6):
        angle=radians(60*i+30)
        out['resonator_'+str(i)]=[0,0,23*aperture,1.38*aperture*sin(angle),-1.38*aperture*cos(angle),0]
    _fx(out,'heart',(.27+.25*beat+.98*charge)*(1-drain),rot=(0,0,18*sin(clock)+55*charge))
    if key=='r':
        # The emitter follows the chest while the wavefronts travel forward.
        x,y,z=_point(bones,out,'insignia',(0,0,-1.2))
        v=_gate(t,.875,.97,1.025,1.18)
        _fx(out,'sonic',(32*v,6*v,32*v),(x,y,z))
        for i in range(3):
            u=(t-.9-i*.073)/.42
            if 0<u<1:
                radius=(1.4+17*u)*(1-_step(u,.76,1))
                _fx(out,'front_'+str(i),(radius,radius*.48,radius*.8),(x,y,z-34*u),(0,0,13*i))
    if key in ('e','trace','terror'):
        x,y,z=_point(bones,out,'right_hand',(0,1,0))
        width=_gate(t,.22,.31,.43 if key=='trace' else .55,.69 if key=='trace' else .81)
        pull=0 if key=='trace' else _step(t,.36,.55)
        dist=20-15*pull
        _fx(out,'tether',(width,width,dist),(x,y,z))
        for i in range(3 if key=='terror' else 2):
            _fx(out,f'mark_{i}',width*_step(t,.2+.103*i,.3+.103*i),
                (x+(i-(1 if key=='terror' else .5))*1.7,y-2.1,z-dist))
    if key=='passive':
        for i in range(3):
            _fx(out,f'mark_{i}',_gate(t,.24+i,.41+i,2.7,3.19),((i-1)*1.9,-21,-15))
    if key=='w':
        for i in range(2):
            u=t-.25-i*.75
            if 0<=u<.65:
                radius=(1.1+8.6*_step(u,0,.61))*(1-_step(u,.48,.65))
                _fx(out,f'ripple_{i}',(radius,radius,.86),(-2,-.18,-19),(90,0,22*i))
        for i in range(3):
            h=(.54+.32*cos(t*8.38+i)) * _gate(t,.18,.33,1.17,1.66)
            _fx(out,f'mark_{i}',(1,h*3.2,1),(-2+4*cos(tau*i/3),-5.5*h,-19+4*sin(tau*i/3)))


def _forge(out,bones,key,t,d):
    for side,s in SIDES:
        for i in range(3):
            out[f'ivy_{side}_{i}']=[5*sin(2*tau*t/d+s+.44*i),0,0]
    out['poppy']=[4*sin(tau*t/d),0,5*sin(2*tau*t/d)]
    if key in ('w','inspect','recall'):
        a,b,c,e={'w':(.04,.21,.64,1.08),'inspect':(.72,1.15,1.86,2.29),'recall':(.4,.94,2.67,3.12)}[key]
        _fx(out,'flower',_gate(t,a,b,c,e),rot=(0,0,-12))
    if key in ('w','self'):
        v=_gate(t,.03,.23,.72,d-.08)
        _fx(out,'shield',v,(0,0,-20) if key=='w' else (0,0,0))
        if key=='w' and v>0:
            palm=_point(bones,out,'left_hand',(0,1.9,0))
            target=_point(bones,out,'fx_shield')
            x,y,z=(a-b for a,b in zip(target,palm))
            length=sqrt(x*x+y*y+z*z)
            growth=_gate(t,.18,.41,.76,d-.14)
            _fx(out,'chain',(.86*v*growth,length/14.9*growth,.86*v*growth),palm,
                (degrees(asin(z/length)),0,degrees(atan2(-x,y))))
    if key in ('passive','e','rise','death'):
        for i in range(4):
            if key=='passive': weight=_gate(t,.24+.65*i,.38+.65*i,2.8,d)
            elif key=='e':weight=_gate(t,.23,.38,.63-.06*i,1.02-.064*i)
            elif key=='death':weight=_step(t,.14*i,.14*i+.1)
            else:weight=1-_step(t,.46-.07*i,.92-.08*i)
            _fx(out,'crack_'+str(i),weight)
    if key=='q':
        for i in range(3):
            u=(t-.33-i*.054)/.38
            if 0<u<1:
                h=sin(pi*u)**.8
                _fx(out,'lift_'+str(i),(.98*h,1.5*h,.94*h),(-4.4+.27*i,-.21,-9-5*i))
    if key in ('r','lock'):
        w=1 if key=='lock' else _gate(t,.28,.36,1.55,1.75)
        at=[sum(pair)*.5 for pair in zip(_point(bones,out,'right_hand'),_point(bones,out,'left_hand'))]
        at[2]+=1.73
        _fx(out,'restraint',(w,w,w),at,(90,0,24*w))


def sample(hero,key,t,duration,bones):
    iron=hero==IRON
    d=duration
    out={n:[0,0,0,0,0,0,.001,.001,.001] for n in bones if n.startswith('fx_')}
    body,arms,feet=_gesture(iron,key,t,d)
    _articulate(iron,bones,out,body,arms,feet)
    _touch(iron,key,t,d,bones,out,body,arms,feet)
    if iron:_forge(out,bones,key,t,d)
    else:_wardensoul(out,bones,key,t,d)
    impact={'attack':.275,'backhand':.275,'crit':.275,'stop_hit':.7 if iron else .65,
            'hurt':.1,'death':.9 if iron else .8,'passive':.3}
    if iron: impact.update(e=.30,q=.35)
    else: impact.update(q=.55,cancel=.625)
    if key in impact:
        hit=impact[key]
        floor=key in ('death','e') or key=='q' and not iron
        if key=='passive' and iron:hit+=.65*max(0,min(3,int((t-hit)/.65)))
        for i in range(7):
            u=(t-hit-i%3*.025)/.41
            if not 0<u<1:continue
            a=tau*i/7
            length=(4+9*u) if floor else (1+6*u)
            p=(length*cos(a),-.63-4*sin(pi*u),length*sin(a)-6) if floor else (
               length*cos(a),-18+length*sin(a)+u*u*5,-5-u*4 if key in ('hurt','passive','cancel') else -12-u*5)
            _fx(out,'debris_'+str(i),sin(pi*u)**.74*(.86 if floor else .44),p,(180*u,60*i,90*u-60*i))
    if iron and key=='r':
        # Galio R Sky Leap altitude envelope & landing shockwave rings
        soar = _gate(t,.28,.54,1.02,1.25)
        if soar > .001:
            out['hips'][4] -= 16.5*soar
            for side,s in SIDES:
                out[side+'_leg'] = [-18*soar, 0, s*12*soar]
                out[side+'_shin'] = [42*soar, 0, 0]
                out[side+'_foot'] = [18*soar, 0, 0]
        for i in range(2):
            u=(t-(1.25+i*.11))/.68
            if 0<u<1:
                radius=(1-_step(u,.76,1))*(3+22*_step(u,0,.82))
                _fx(out,'ripple_'+str(i),(radius,radius,1.25),(0,-.25,0),(90,0,75*u))
    if iron and key in ('w','self'):
        # Poppy W Anti-Dash Golden Dome pulse rings
        for i in range(2):
            u=(t-(.22+i*.18))/.72
            if 0<u<1:
                radius=(1-_step(u,.78,1))*(3+17*_step(u,0,.78))
                _fx(out,'ripple_'+str(i),(radius,radius,1.15),(0,-.3-i*3.5,0),(90,0,50*u))
    if key=='recall' or (iron and key=='e') or (not iron and key=='q'):
        recall=key=='recall'
        for i in range(2):
            u=(t-(.58+i*.32 if recall else impact[key]+i*.12))/(2.32 if recall else .51)
            if 0<u<1:
                radius=(1-_step(u,.76,1))*(10+2*cos(u*tau) if recall else 2+18*_step(u,0,.79))
                _fx(out,'ripple_'+str(i),(radius,radius,1.1),(0,-.27-(u*22 if recall else 0),0 if recall else -5.7),
                    (90,0,60*u))
    for i,(side,s) in enumerate(SIDES):
        w=0
        if key in ('attack','backhand','stop_hit','crit') and (i==int(key in ('backhand','stop_hit')) or key=='crit'):
            hit=impact[key]
            w=_gate(t,hit-.147,hit,hit+.045,hit+.21)
        if iron and key=='q' and not i: w=_gate(t,.04,.29,.454,.72)
        if iron and key in ('r','self','w'):w=_gate(t,.07,.26,min(d-.4,1.55),d-.12)
        if (iron and key=='e') or (not iron and key=='q'):
            hit=impact[key]
            w=_gate(t,.05,hit-.038,hit+.12,hit+.38)
        _fx(out,'palm_'+side,w)
    return out
