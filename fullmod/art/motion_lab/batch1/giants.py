"""Two weight-bearing unarmed rigs for the review stage. Angles in local degrees."""
from math import sin, cos, pi, hypot, atan2, acos, degrees, radians, asin
from weapons import _bone, _block, _taper

M = 'mutant_zombie'
SIDES = (('right', -1), ('left', 1))
HIDE = (0, 0, 0, 0, 0, 0, .001, .001, .001)
TAU = 2*pi


def equip(hero, bones):
    flesh = hero == M
    for side, sign in SIDES:
        # Set the shoulder socket outside the rib cage. Keep the hand and individual
        # claws on their original parent chains. Separate the giant's four knuckles.
        bones[side+'_arm']['offset'][0] += sign*(.85 if flesh else .42)
        if not flesh:
            palm = bones[side+'_hand']['boxes']
            for i in range(4):
                off = (sign*2.35, -.65, -3.76+i*1.65)
                dst = _bone(bones, f'knuckle_{side}_{i}', side+'_hand', off)
                for box in palm[6+3*i:9+3*i]:
                    dst.append(dict(c=box['c'], v=[[x-y for x,y in zip(v,off)] for v in box['v']]))
            del palm[6:18]
        crest = _bone(bones, 'fx_crest_'+side, side+'_forearm')
        color = '#f56748' if flesh else '#7cfcf2'
        for j in range(3):
            x = sign * (2.35 if flesh else 2.72)
            y = 1.38+j*1.48
            _taper(crest,color,(x,y,-1.9),(x+sign*.6,y-.74,.46),.48,.09)
            _taper(crest,'#ffde89',(x,y,-1.9),(x-sign*1.8,y+.54,-2.6),.5,.09)
    if flesh:
        rock = _bone(bones,'fx_boulder','root')
        _block(rock,'#544339',0,0,0,8.4,6.4,7.6)
        _block(rock,'#79624a',-.44,.15,-.21,6.4,8.6,6.2)
        _block(rock,'#847461',.9,-.48,0,6,6.2,8.65)
        _taper(rock,'#ae965c',(-2.8,-2.4,-4),(2.8,.68,-4.25),.58,.18)
        _taper(rock,'#c17034',(1,0,-4.2),(.03,2.68,-4.2),.33,.12)
        for j in range(4):
            _block(rock,('#50633a','#798342')[j%2],(j%2)*3-1.7,-4.24,(j//2)*2-1.2,2.75,.7,2.29)
    # Independent tapered shards at different radii. The crystal seams stay on
    # their stone and the moving debris follows its own ballistic arc.
    for i in range(9):
        parts = _bone(bones,'fx_rock_'+str(i),'root')
        _taper(parts,('#514537','#5b4c44','#493d41')[i%3] if flesh else
               ('#283c50','#415871','#2a4858')[i%3],(0,0,0),(.6,-5,.52),3.9,1.88)
        _taper(parts,'#a08558' if flesh else '#7396ab',(.57,-4.7,.53),(.83,-6.2,.36),2.08,.38)
        _taper(parts,'#d2f270' if flesh else '#53e8de',(-.94,-.82,-1.78),(.35,-3.89,-.9),.48,.19)
        _taper(parts,'#93835e' if flesh else '#c78b45',(-1.6,-.1,-1),(-2.3,-2.52,-1.32),1.44,.38)
        dust = _bone(bones,'fx_chip_'+str(i),'root')
        _block(dust,'#c8a573' if flesh else '#75afb7',0,0,0,1.46,1.21,1)
        _block(dust,'#907251' if flesh else '#dcab59',.83,-.64,.48,.62,.65,.75)
    for i in range(6):
        ridge = _bone(bones,'fx_plate_'+str(i),'root')
        edge,mid = ('#d4ee8a','#91c25dab') if flesh else ('#f5c55d','#47d0d99c')
        _block(ridge,mid,0,0,0,5.85,7.12,.36)
        for sign in (-1,1):
            _block(ridge,edge,sign*3,0,.01,.31,7.45,.48)
            _taper(ridge,edge,(sign*3,-3.58,0),(0,-5.7,0),.46,.27)
            _taper(ridge,edge,(sign*3,3.48,0),(0,5.3,0),.46,.27)
            _taper(ridge,'#f7faaf',(sign*1.77,-.69,-.25),(0,1.6,-.25),.54,.25)


def clips(hero):
    flesh = hero == M
    rows = []
    def add(key, name, group, length, contact, cue, skill='', marks=(), loop=False):
        row = dict(id=key, name=name, group=group, duration=length, contact=contact,
                   cue=cue, skill=skill, marks=list(marks), loop=loop)
        if flesh and skill in ('q','w','e','r','passive'):
            row['skillId'] = dict(q='lunge', w='rend', e='ironhide', r='carrion', passive='frenzy')[skill]
        rows.append(row)
    add('idle','垂爪喘息' if flesh else '岩层吐息','待机',3.4 if flesh else 4,-1,
        '胸腔先起，肩与指尖迟一拍下坠。',loop=True)
    add('move','拖肩阔步' if flesh else '山岳迈步','移动',1 if flesh else 1.2,-1,
        '观察脚跟承重，左右肩随步伐反摆。',marks=[(0,'右脚受重'),(.5 if flesh else .6,'左脚受重')],loop=True)
    add('attack','裂躯巨爪 · 掏击' if flesh else '磐岩巨掌 · 横拍','普攻',.975,.275,
        '右肩收紧后拧腰前击，腕部在命中后继续送出。','attack',[(.175,'引臂'),(.275,'命中'),(.42,'卸力')])
    if flesh:
        add('q','蓄力裂地锤 · 满蓄','技能',2.2,1.425,'两臂过顶，背骨逐节绷紧。满蓄后锤向地面，碎岩向前收束。','q',
            [(.55,'可击飞'),(1.3,'松手'),(1.425,'落锤'),(1.65,'震裂')])
        add('w','活体抛投','技能',1.75,.875,'瑟提与赛恩式活体擒拿：双巨掌探前锁擒目标举过头顶，随后猛力前摔轰击地面。','w',
            [(.3,'擒拿锁腰'),(.675,'过顶举人'),(.875,'猛力抛摔'),(1.35,'落地爆震')])
        add('e','噬腐涅槃','技能',1.8,.9,'屈膝，捶胸两次，脊背逐节扩张。引导完成后展开护盾。','e',
            [(.3,'捶胸'),(.6,'再锤'),(.9,'引导完成'),(1.15,'护盾成形')])
        add('r','蛮牛冲撞','技能',3.75,.75,'赛恩式不可阻挡冲撞：沉肩化作攻城重锤全速冲锋，末端猛烈撞击引爆震波。','r',
            [(.25,'沉肩起步'),(.75,'全速重冲'),(1.8,'不可阻挡'),(2.75,'终结重撞')])
        add('q_tap','裂地巨锤 · 轻按','变招',.9,.225,'短促提肘后砸向近处，裂纹较宽，未达击飞阈值。','q',[(.225,'短锤')])
        add('q_break','裂地巨锤 · 蓄力打断','变招',1.35,-1,'外力使扣紧的双臂侧倾散开，身躯踉跄，不产生地裂。','q',[(.7,'中断')])
        add('q_hold','裂地巨锤 · 极限悬停','变招',1.1,-1,'单独审阅满蓄时肘部、胸腔与背刺的细微颤动。','q',loop=True)
        add('e_break','噬腐涅槃 · 引导打断','变招',1.375,-1,'第二次捶胸前被硬控打断，血肉纹路退去，不套盾。','e',[(.55,'硬控')])
        add('r_place','撼世三连砸 · 原地补砸','变招',1.55,.75,'没有改选落点时原地再起跳，空中屈膝，落下时双拳和双脚同时承重。','r',[(.25,'腾空'),(.75,'原地砸落')])
        add('passive','血肉狂化 · 两层','被动',2.1,1.1,'首层从右臂亮起，第二层蔓延至左臂，背刺与巨爪逐次绷紧。','passive',[(.43,'一层'),(1.1,'两层')])
    else:
        add('q','踏裂造山','技能',1.25,.4,'奥恩式重掌裂地：高举右掌猛拍地面，沿直线隆起一道嶙峋黑曜岩脊。','q',
            [(.225,'高举'),(.4,'裂地重掌'),(.575,'岩脊隆起')])
        add('w','坚不可摧','技能',1.5,.4,'布隆式防弹巨门：双臂平推托起宽幅黑曜防弹岩门，沉膝横步格挡全部飞行物。','w',
            [(.18,'举臂架门'),(.4,'黑曜门展开'),(.95,'持门横护')])
        add('e','泰坦合拍','技能',2.65,.45,'扎克式双臂合拍：双巨臂水平大张一百八十度，随后迎面爆裂合掌对拍眩晕夹击。','e',
            [(.24,'双臂大张'),(.45,'泰坦合拍'),(.75,'震波夹晕')])
        add('r','群山俯首','技能',1.925,.7,'后仰举臂，双拳并拢后直锤地面。岩峰沿 75° 扇面先近后远掀起。','r',
            [(.45,'举拳'),(.6,'悬停'),(.7,'裂地'),(1.125,'扇面展开')])
        add('q_left','镇岳重掌 · 左掌分镜','变招',1.25,.4,'左腕外翻，侧身塌肩，把掌根送入矩形打击区。','q',[(.4,'掌根落地')])
        add('w_beat','擂胸邀战 · 慢镜','变招',2.25,.9,'分解两次击胸与胸腔反震。仅作慢速姿态审阅。','w',[(.35,'右拳压胸'),(.725,'左拳压胸'),(.9,'展开')])
        add('e_step','沉陆之足 · 起脚衔接','变招',1.5,.725,'从前一步落脚转为单腿承重，重点观察支撑膝。','e',[(.275,'换脚'),(.725,'踏落')])
        add('r_break','群山俯首 · 起手受阻','变招',1.625,-1,'最高点受击，双拳错开，后脚承担反冲，不生成裂隙。','r',[(.525,'打断')])
        add('passive','防弹岩躯 · 挡弹','被动',2.125,.275,'重掌击中后凝结岩盾，迎面来弹撞在前侧盾片上。','passive',[(.275,'命中'),(.65,'岩盾展开'),(1.3,'挡弹')])
    add('ready','绷爪逼近' if flesh else '立拳守阵','待机',2.2 if flesh else 2.8,-1,'收低重心，视线盯住前方，双手进入迎击位。',loop=True)
    add('gesture','磨爪嗅探' if flesh else '检视护腕','个性',2.9,-1,'低头观察掌心，指节依次收拢，抬眼回望。')
    add('walk','负重跛行' if flesh else '缓行负重','移动',1.55 if flesh else 1.825,-1,'减速时缩短步距，延长双脚同时承重的阶段。',loop=True)
    add('sprint','暴走猛冲' if flesh else '开山疾进','移动',.725 if flesh else .825,-1,'高速时前倾加深，摆臂加大，步幅随蹬伸拉长。',loop=True)
    add('sidestep','侧身横移','移动',1.25,-1,'抬脚让路，侧向移重，另一脚随进。',loop=True)
    add('turn','回身警戒','移动',1.4,-1,'头先锁定侧后方，胸肩追随，脚下换重。')
    add('move_attack','停步接普攻','普攻',1.6,.9,'迈步急停，先钉住前脚，随后发力。','attack',[(.625,'定步'),(.9,'命中')])
    add('attack_left','反手撕扯' if flesh else '左拳上撩','普攻',1.05,.275,'左肘从低处划过，甩腕挑起，身体向反侧回收。','attack',[(.275,'挑击')])
    add('crit','狂化重殴' if flesh else '崩石重拳','普攻',1.175,.325,'沉髋压肩，右拳由上而下贯穿目标，附带短促碎屑。','attack',[(.325,'重击')])
    add('hit','肩部受击','受击',.625,.075,'胸先转，头部和指尖滞后，双脚不被弹开。',marks=[(.075,'震肩')])
    add('stun','眩晕失衡','受击',1.45,-1,'头部低垂，身体摇晃，手臂随重力摆动。',loop=True)
    add('death','扑地崩落' if flesh else '仰倒崩塌','生死',2.125,1.3,'膝部先软，躯干失去支撑，倒地后回震一次。',marks=[(.6,'失衡'),(1.3,'触地')])
    add('revive','撑地复起' if flesh else '翻身复起','生死',2.25,-1,'从阵亡末帧接起，先收膝再提肩，逐步站稳。')
    add('recall','腐骨归巢' if flesh else '岩座归阵','回城',3.25,2.55,'收拢双臂，脚下岩柱依次拔起，身形随光晕升起后复位。',marks=[(.8,'收势'),(2.55,'升起')])
    return rows


def _clip(z, lo=0, hi=1):
    return min(hi, max(lo,z))


def _smooth(z):
    z = _clip(z)
    return z*z*(3-2*z)


def _env(t,a,b,c,d):
    return _smooth((t-a)/(b-a)) * (1-_smooth((t-c)/(d-c)))


def _mix(a,b,k):
    return [x+(y-x)*k for x,y in zip(a,b)]


def _curve(t, *keys):
    for (a,x),(b,y) in zip(keys,keys[1:]):
        if t <= b:
            return _mix(x,y,_smooth((t-a)/(b-a)))
    return list(keys[-1][1])


# Pitch, yaw, bank, knee compression, weight transfer, pelvis depth, head pitch,
# finger tension, then shoulder, elbow, spread, internal yaw, elbow adduction, wrist.
def _p(torso,r,l=None):
    return [*torso,*r,*(l or r)]


def _rest(m,u=0,ready=False):
    a,b = sin(TAU*u), sin(TAU*u-.72)
    if m:
        return _p([21+2*a, -7+2*b, 3+b, 1.38-.24*a, .42*b, 0, -15-2*b,.24+.12*a],
                  [-24+b*4,-23-a*3,22+2*b,-5,2,5],[-16-b*3,-31+4*a,18,-7,4,-4]) if not ready else \
               _p([29+2*a,18+2*b,5,2.1-.27*a,.42*b,.65,-23-2*b,.53+.11*a],
                  [-42,-64+5*b,31,16,21,4],[-68+4*b,-36,24,12,13,4])
    return _p([8+1.1*a,4+2*b,1-.55*a,.96-.12*a,.35*b,.2,-6-b,.3+.08*b],
              [-11+2*b,-19-3*a,12+2*b,2,2,2],[-15-2*b,-20+2*a,11,-4,0,0]) if not ready else \
           _p([12+1.4*a,-19+2*b,2,1.6-.17*a,.37*b,0,-10-1.2*b,.87],
              [-30,-76+3*b,28,16,24,8],[-56+2*a,-40,18,13,12,3])


def _raise(m, shake=0):
    return _p([-21+shake,-2,0,.83,0,1.35,-10+shake,1],
              [-148+shake,-37,9 if m else 11,1,7,2],[-146-shake,-39,9 if m else 11,1,7,-1])


def _slam(m,side=0):
    # The two shoulders lead the wrists. Side 0 interlocks both palms.
    a = [-72 if m else -89,-10,4,10,16 if m else 24,-2]
    b = [22,-39,26,-16,4,-7]
    if side:
        a = [-74 if m else -87,-13,7,12,8,-8]
    return _p([54 if m else 62,side*12,side*8,3.29 if m else (2.43 if side else 2.95),side*.87,-1.22,-27,.76 if m else 1],
              b if side>0 else a,b if side<0 else a)


def _strike(m,k,t):
    rest=_rest(m)
    if k=='attack_left':
        return _curve(t,(0,rest),(.16,_p([24,32,10,2.4,.87,.9,-23,.78],
            [-53,-39,24,4,10,0],[12,-32,33,-34,0,0])),
            (.275,_p([11,-15,-5,1,-.44,-1,-16,.86],[-16,-40,25,2,5,0],[-84,-16,14,23,8,5])),
            (.39,_p([-7,-29,-11,1,-.76,-.7,2,.55],[3,-44,25,-8,0,2],[-108,-27,11,22,11,9])),
            (.64,_p([12,-16,-5,1.54,-.6,0,-8,.43],[-18,-32,11,0,4,0],[-63,-35,25,12,9,-4])),(1.05,rest))
    if k=='crit':
        return _curve(t,(0,rest),(.19,_p([-8,-29,-9,1.4,-.85,.4,-14,1],
            [-126,-56,30,-9,14,0],[-65,-17,23,10,0,0])),
            (.325,_p([32,17,-12,2.1,.42,-1,-28,1],[-93,-17,4,14,8,-12],[12,-42,34,-16,0,4])),
            (.465,_slam(m,-1)),(.59,_slam(m,-1)),(.91,_rest(m,0,True)),(1.175,rest))
    return _curve(t,(0,rest),(.16,_p([14 if m else 2,-35,9,1.87,-.72,1,-11,.73],
        [-44 if m else -68,-77,56,-18,4,3],[-58,-32,21,15,9,0])),
        (.275,_p([21 if m else 14,16,-5,1.26,.44,-1,-14,.92],
            [-97,-12,7,15,6,-3],[-12,-49,25,-12,8,2])),
        (.39,_p([29 if m else 20,27,-8,1.92,.65,-.8,-13,.75],
            [-87,-18,13,24,9,6],[8,-44,24,-17,3,-4])),
        (.62,_p([22,14,-5,1.82,.4,.1,-16,.5],[-39,-38,20,15,4,-8],[-4,-37,21,-9,3,-2])),
        (.975,rest))


def _chestbeat(m,t,grow):
    rest=_rest(m)
    brace=_p([19,0,0,2.33,0,1,-9,.9],[-50,-72,53,-13,5,0])
    beat=[-30,-84,40,39,39,4]
    out=[-43,-56,49,-19,2,4]
    roar=_p([-17 if m else -12,0,0,1.14,0,.42,-28,1],
            [-58,-36,67,-50,-4,9],[-53,-42,67,-48,-5,6])
    x=t/(.9 if grow else .4)
    p=_curve(x,(0,rest),(.16,brace),
        (.35,_p([12,13,-5,2.1,.47,.35,-20,1],beat,out)),
        (.52,brace),(.73,_p([6,-11,7,2.35,-.43,.48,-23,1],out,beat)),
        (.84,_p([23,-2,-1,2.7,0,.8,-8,1],[-43,-96,32,18,24,-4])),
        (1,roar))
    if x>1:
        aft=t-(.9 if grow else .4)
        p=_curve(aft,(0,roar),(.18,_p([-22,1,0,1,0,.6,-26,.79],[-69,-34,68,-49,-4,4])),
                 (.42,_p([-4,4,2,1.4,.21,0,-17,.62],[-28,-49,51,-15,0,-3])),
                 (.9 if grow else 1.1,rest))
    return p


def _hammer(m,t,k):
    rest=_rest(m)
    if k=='q_hold': return _raise(m,1.58*sin(TAU*7*t/1.1))
    if k=='q_tap':
        return _curve(t,(0,rest),(.12,_p([5,0,0,1.5,0,.3,-3,.91],[-92,-42,18,8,6,3])),
                      (.225,_slam(m)),(.33,_slam(m)),(.61,_rest(m,0,True)),(.9,rest))
    start=1.3 if m else .6
    impact=1.425 if m else .7
    peak=_raise(m,(1.5 if m else .73)*sin(58*t)*_env(t,.15,start*.79,start,impact))
    up=_p([-5,0,0,1.18,0,.5,-12,.9],[-109,-38,31,2,6,0])
    if k in ('q_break','r_break'):
        b=.7 if m else .525
        return _curve(t,(0,rest),(.32,up),(b,peak),
          (b+.135,_p([-2,-30,18,2.8,-1,1.5,16,.35],[-103,-44,17,-24,0,0],[-33,-19,49,-11,0,0])),
          (b+.36,_p([34,-21,-12,3,-.7,.6,-14,.36],[-44,-38,37,-10,0,0],[5,-37,32,0,0,0])),
          (1.35 if m else 1.625,rest))
    return _curve(t,(0,rest),(.18,_p([23,0,0,2.7,0,.74,-18,.87],[-58,-42,23,12,12,6])),
        (.41 if m else .34,up),(.97 if m else .46,peak),(start,peak),
        (impact,_slam(m)),(impact+.105,_slam(m)),(impact+.27,_p([35,0,0,2.8,0,-.42,-12,.6],[-42,-31,19,2,0,-5])),
        (1.94 if m else 1.38,_rest(m,0,True)),(2.2 if m else 1.925,rest))


def _pluck(t):
    return _curve(t,(0,_rest(True)),(.3,_p([55,0,0,3.8,0,-.4,-22,.62],[-78,-18,8,7,6,2])),
        (.41,_p([39,0,0,3.7,0,-.19,-20,.69],[-83,-24,8,5,4,1])),
        (.54,_p([8,0,0,2.25,0,.53,-16,.7],[-91,-17,8,3,1,0])),
        (.675,_p([-12,0,0,1,0,.8,-24,.71],[-129,-28,3,0,3,0])),
        (.766,_p([-18,0,0,.94,0,1.15,-19,.71],[-135,-32,3,0,3,0])),
        (.875,_p([19,0,0,1.28,0,-.9,-16,.33],[-110,-10,5,3,1,0])),
        (1.04,_p([37,0,0,2.48,0,-1.12,-18,.24],[-65,-17,22,-4,1,-5])),
        (1.36,_rest(True,.4,True)),(1.75,_rest(True)))


def _jump(t,repeat):
    pos=((0,0),(-5,-4),(5,-8),(0,-12)) if repeat else ((0,0),(0,0))
    i=min(len(pos)-2,int(t))
    a=t-i
    x0,z0=pos[i]
    x1,z1=pos[i+1]
    u=_clip((a-.25)/.5)
    arc=4*u*(1-u)
    h=(10,11.5,14.3)[i]*arc
    turn=(1,-1,.38)[i] if repeat else 0
    crouch=_p([39,15*turn,2,3.95,-turn,.52,-31,.9],[-38,-47,24,7,8,-3])
    launch=_p([6,-9*turn,3*turn,.38,0,0,-14,.81],[-102,-44,19,2,5,0])
    high=_p([-16,-17*turn,-5*turn,2.7,.32*turn,0,-7,.98],[-146,-41,10,2,7,0])
    slam=_slam(True)
    end=3.75 if repeat else 1.55
    if a>.75 and i==len(pos)-2:
        p=_curve(t,(i+.75,slam),(i+.88,slam),(i+1.1,crouch),(end,_rest(True)))
    else:
        p=_curve(a,(0,slam if i else _rest(True)),(.145,crouch),(.25,launch),(.49,high),
                 (.58,high),(.75,slam),(.844,slam),(1,slam))
    return p, (x0+(x1-x0)*u,h,z0+(z1-z0)*u),arc


def _walk(m,key,u):
    pace={'move':1,'walk':.55,'sprint':1.36,'sidestep':.77}[key]
    side=key=='sidestep'
    p=_rest(m)
    w=TAU*u
    p[0]+=pace*(6 if m else 4)+1.8*cos(2*w)+(8 if key=='sprint' else 0)
    p[1]=-cos(w)*pace*(15 if m else 10)
    p[2]=pace*6*sin(w)
    p[3]=1.95+.52*sin(2*w+.27)+.25*(m or side)
    p[4]=-sin(w)*1.12
    p[6]=-p[0]*.77
    feet={}
    for name,sign in SIDES:
        v=(u+(.5 if sign>0 else 0))%1
        lift=max(0,-sin(v*TAU))**1.5
        reach=cos(v*TAU)*pace
        feet[name]=(lift*(2.45*pace+.63), (-1.02 if side else -3.17)*reach,
                    1.2+(sign*1.4*reach if side else 0))
        j=8 if sign<0 else 14
        p[j]+=cos(v*TAU-.34)*pace*(27 if m else 21)
        p[j+1]-=10*pace*(1-cos(v*TAU-.65))
        p[j+2]+=4*pace*lift
    return p,feet


def _angles(m,k,t,d):
    u=t/d
    rest=_rest(m);feet={};loc=(0,0,0);down=0
    if k in ('idle','ready'): p=_rest(m,u,k=='ready')
    elif k in ('walk','move','sprint','sidestep'): p,feet=_walk(m,k,u)
    elif k=='move_attack' and t<.625:
        p,feet=_walk(m,'move',t/1.05)
        stop=_smooth((t-.39)/.235)
        p=_mix(p,rest,stop)
        feet={s:_mix(v,(0,sign*1.33,1),stop) for (s,sign),v in zip(SIDES,feet.values())}
    elif k in ('attack','attack_left','crit','move_attack'):
        p=_strike(m,k,t-.625 if k=='move_attack' else t)
    elif m and k in ('q','q_tap','q_hold','q_break') or not m and k in ('r','r_break'):
        p=_hammer(m,t,k)
    elif m and k=='w':
        # Sett/Sion Live Grab & Overhead Throw: reach wide at chest height -> clamp victim -> hoist overhead -> slam hurl!
        p=_curve(t,(0,rest),
            (.18,_p([22,0,0,2.2,0,-.6,-14,.4],[-86,-22,52,-18,8,0],[-86,-22,52,-18,8,0])),
            (.30,_p([28,0,0,2.6,0,-1.1,-16,.96],[-84,-34,6,26,18,4],[-84,-34,6,26,18,4])),
            (.52,_p([8,0,0,1.9,0,.2,-18,.98],[-112,-28,8,12,8,2],[-112,-28,8,12,8,2])),
            (.675,_p([-16,0,0,.9,0,.9,-24,1.],[-142,-26,6,4,4,0],[-142,-26,6,4,4,0])),
            (.875,_p([34,0,0,2.1,0,-1.4,-16,.3],[-96,-10,12,4,2,-8],[-96,-10,12,4,2,-8])),
            (1.18,_p([42,0,0,2.8,0,-1.2,-18,.24],[-62,-18,24,-4,2,-6],[-62,-18,24,-4,2,-6])),
            (1.45,_rest(True,.4,True)),(1.75,rest))
    elif m and k in ('e','e_break'):
        p=_chestbeat(m,t,k in ('e','e_break'))
        if k=='e_break' and t>.55:
            p=_curve(t,(.55,_chestbeat(True,.55,True)),(.72,_p([44,23,-12,2.84,.66,0,2,.15],[8,-52,39,4,2,-7],[-24,-42,45,-6,8,-19])),(d,rest))
    elif not m and k in ('w','w_beat'):
        # Braum E Unbreakable: hoist giant directional obsidian bulwark door forward & strafe-brace behind it!
        shield_hold=_p([14,-18,-4,2.55,.45,-.6,-10,.95],
                       [-84,-68,26,28,22,4],[-92,-52,22,22,18,4])
        shield_strafe=_p([16,-16,-6,2.75,-.55,-.7,-10,.95],
                         [-86,-66,28,26,22,4],[-90,-54,20,24,18,4])
        p=_curve(t,(0,rest),(.18,_p([20,-8,2,2.4,.2,.4,-12,.85],[-56,-76,42,14,16,2],[-62,-72,38,14,16,2])),
                 (.38,shield_hold),(.82,shield_strafe),(1.15 if k=='w' else 1.85,shield_hold),(d,rest))
    elif m and k in ('r','r_place'):
        if k=='r':
            # Sion R Unstoppable Onslaught: drop right shoulder into locomotive battering-ram sprint -> seismic crash!
            if t < 2.65:
                p,feet=_walk(True,'sprint',(t*2.4)%1)
                ram=_smooth((t-.18)/.24)*(1-_smooth((t-2.45)/.2))
                ram_pose=_p([44,34,-12,2.95,.6,-1.6,-26,1.],[-72,-92,16,38,34,6],[28,-46,34,-18,8,-6])
                p=_mix(p,ram_pose,.72*ram)
                loc=(0,0,-14*_smooth((t-.2)/2.35))
            else:
                crash=_slam(True)
                p=_curve(t,(2.65,_p([48,28,-10,3.2,.5,-1.8,-24,1.],[-82,-40,18,16,12,0],[18,-42,30,-12,4,0])),
                         (2.75,crash),(3.05,crash),(d,rest))
                loc=(0,0,-14)
        else:
            p,loc,arc=_jump(t,False)
            for name,sgn in SIDES: feet[name]=(arc*(2.25+sgn*.65),1.33*sgn+arc*2,1+arc*.28)
    elif k in ('q','q_left'):
        s=1 if k=='q_left' else -1
        strike=_slam(False,s)
        a=[-141,-34,16,-1,6,1]
        b=[-51,-30,28,13,7,0]
        high=_p([-13,17*s,-7*s,1.05,.81*s,.67,-5,1],a if s<0 else b,b if s<0 else a)
        p=_curve(t,(0,rest),(.225,high),(.31,high),(.4,strike),(.53,strike),
                 (.76,_p([28,-5*s,6*s,2,.65*s,0,-10,.53],[-47,-22,21,-6,3,0])),(1.25,rest))
        if s>0:p[13+6]=22*_env(t,.2,.37,.5,.7)
    elif k in ('e','e_step'):
        # Zac Q / Titan Clap: fling BOTH giant arms 180° wide open -> thunderous front-chest twin-palm CLAP!
        a=t-(.275 if k=='e_step' else 0)
        wide=_p([-12,0,0,1.2,0,.7,-16,.25],[-86,-12,84,-52,-12,8],[-86,-12,84,-52,-12,8])
        clap=_p([32,0,0,2.95,0,-1.4,-18,1.],[-88,-24,-8,38,34,6],[-88,-24,-8,38,34,6])
        recoil=_p([22,0,0,2.2,0,-.6,-12,.75],[-72,-36,24,12,14,0],[-72,-36,24,12,14,0])
        p=_curve(a,(0,rest),(.24,wide),(.34,wide),(.45,clap),(.62,clap),(.95,recoil),(1.45,_rest(False,.1,True)),(d-(.275 if k=='e_step' else 0),rest))
        if a<0:
            p0,foot=_walk(False,'move',t*.85)
            p=_mix(p0,p,t/.275);feet={s:_mix(v,(0,sign*1.33,1),t/.275)for (s,sign),v in zip(SIDES,foot.values())}
    elif k=='passive':
        if m:
            p=_curve(t,(0,rest),(.43,_p([12,-19,-11,1,-.5,0,-8,.76],[-48,-69,36,21,20,5],[-17,-33,21,4,0,0])),
                (.83,_rest(True,0,True)),(1.1,_p([-11,0,0,1,0,.6,-21,1],[-53,-76,51,-13,7,3])),(1.58,_rest(True,.5,True)),(d,rest))
        else:
            p=_strike(False,'attack',t)
            if t>.46:p=_curve(t,(.46,_strike(False,'attack',.46)),(.72,_rest(False,0,True)),
                (1.23,_rest(False,.45,True)),(1.32,_p([-5,-18,5,1.87,.36,.8,11,1],[-38,-75,38,21,31,4],[-66,-51,20,21,14,4])),(1.64,_rest(False,.8,True)),(d,rest))
    elif k=='gesture':
        p=_curve(t,(0,rest),(.72,_p([18,-13,2,1.8,-.5,0,11,.12],[-59,-79,28,20,17,9],[-11,-46,20,2,7,0])),
           (1.26,_p([19,-22,6,2,-.73,.2,13,.96],[-44,-94,32,29,18,6],[-34,-59,29,19,25,0])),
           (1.84,_p([13,-9,-6,1.45,.44,0,-24,.63],[-38,-91,38,9,22,4],[-14,-38,31,3,8,0])),(d,rest))
        p[7]+=.12*sin(14*t)*sin(pi*u)
    elif k=='turn':
        a=_env(u,0,.39,.53,1)
        p=_mix(rest,_rest(m,.45,True),a)
        p[1]=56*a;p[4]=1.34*a;feet['left']=(1.56*_env(u,.09,.25,.32,.46),1.33+1.86*a,1+.67*a)
    elif k=='hit':
        p=_curve(t,(0,rest),(.075,_p([-13,-25,9,2.16,.64,.9,16,.3],[-39,-45,36,-15,8,5],[0,-32,32,-18,9,0])),
            (.175,_p([7,-14,7,2.28,.8,.5,-24,.48],[-13,-36,27,-6,7,9])),(d,rest))
    elif k=='stun':
        p=_rest(m,u);p[:7]=[22+6*cos(TAU*u),12*sin(TAU*u),10*sin(TAU*u),2.6+.35*cos(2*TAU*u),sin(TAU*u),.9,14+6*sin(TAU*u-.5)]
        for j in [8,14]:p[j:j+2]=[-13-5*sin(TAU*u-.6),-13]
    elif k in ('death','revive'):
        a=t if k=='death' else (1-u)*2.125
        down=_smooth((a-.65)/.65)-.082*_env(a,1.3,1.42,1.425,1.64)
        p=_curve(a,(0,rest),(.34,_p([12,20,-7,2.5,.76,.61,-19,.55],[-33,-54,33,7,5,3])),
            (.7,_p([34 if m else -14,-14,6,3.6,-.94,1,6,.3],[-12,-28,39,-8,2,0])),
            (1.3,_p([0,0,0,1,0,0,0,.36],[-9 if m else 20,-13,38,-7,0,0],[12 if m else 6,-18,29,-4,0,0])))
        if k=='revive':
            a=_env(u,.09,.29,.45,.71)
            p[8]-=34*a;p[14]-=23*a;p[1]+=13*a;p[6]-=11*a
    elif k=='recall':
        p=_curve(t,(0,rest),(.76,_p([19,0,0,3.3,0,.64,5,1],[-47,-74,31,21,24,8])),
                 (1.85,_p([5,0,0,1,0,0,-14,.61],[-60,-27,52,-18,1,4])),
                 (2.55,_p([-9,0,0,1.2,0,0,-23,.46],[-94,-22,43,-19,5,0])),(d,rest))
        loc=(0,5.65*_env(t,1.22,2.54,2.56,3.25),0)
    else:raise ValueError(k)
    return p,feet,loc,down



# Local-to-stage FK for support and the two-handed release. Unlike a root bob,
# support is measured on the posed mesh, including the knees during a collapse.
def _rot(v):
    a,b,c=map(radians,v[:3])
    sx,sy,sz=sin(a),sin(b),sin(c)
    cx,cy,cz=cos(a),cos(b),cos(c)
    return ((cy*cz,sx*sy*cz-cx*sz,cx*sy*cz+sx*sz),
            (cy*sz,sx*sy*sz+cx*cz,cx*sy*sz-sx*cz),(-sy,sx*cy,cx*cy))


def _mul(a,b):
    x,y,z=b
    return tuple((u*x[0]+v*y[0]+w*z[0],u*x[1]+v*y[1]+w*z[1],u*x[2]+v*y[2]+w*z[2]) for u,v,w in a)


def _stage(bones,pose):
    out={'root':(_rot((0,0,0)),(0,0,0))}
    for name,b in bones.items():
        if name=='root' or name.startswith('fx_'):continue
        mat,o=out[b['parent']]
        v=pose.get(name,(0,0,0))
        x,y,z=b['offset']
        if len(v)>3:x+=v[3];y+=v[4];z+=v[5]
        origin=tuple(n+u*x+j*y+w*z for (u,j,w),n in zip(mat,o))
        if any(b['rotation']):mat=_mul(mat,_rot(b['rotation']))
        if any(v[:3]):mat=_mul(mat,_rot(v))
        out[name]=mat,origin
    return out


def _settle(bones,pose):
    bottom=-1e4
    for name,(mat,o) in _stage(bones,pose).items():
        if not bones[name]['boxes']:continue
        a,b,c=mat[1]
        y=max(a*x+b*y+c*z for part in bones[name]['boxes'] for x,y,z in part['v'])
        bottom=max(bottom,o[1]+y)
    pose['hips'][4]-=bottom


def _carry(bones,pose):
    joints=_stage(bones,pose)
    # Preserve contact at the side of the boulder and stay clear of the face.
    tips=[]
    for name in ('right_hand','left_hand'):
        mat,o=joints[name]
        tips.append(tuple(k+2.78*b-1.1*c for (a,b,c),k in zip(mat,o)))
    center=[(a+b)*.5 for a,b in zip(*tips)]
    y,z=center[1:]
    head=joints['head'][1]
    center[1]=min(y,-3.72)
    if y<head[1]+5 and y>head[1]-12:
        center[2]=min(z,head[2]-8.42)
    return center

def _solve(m,k,t,d,bones):
    p,feet,(x,h,z),down=_angles(m,k,t,d)
    pitch,yaw,roll,sink,dx,dz,nod,fist=p[:8]
    out={'hips':[(89 if m else -88)*down,0,0,x+dx,sink-h+7.4*down,z+dz],
         'chest':[pitch,yaw,roll],'head':[nod,-.72*yaw,-.66*roll]}
    if k=='turn':out['head'][1]+=67*_env(t,0,.23,.62,1.3)
    if k=='gesture':out['head'][1]+=30*_env(t,.2,.72,1.38,2.02)
    for (s,sign),offset in zip(SIDES,(8,14)):
        a,b,flare,twist,curl,wrist=p[offset:offset+6]
        high=_smooth((-a-80)/52)
        lateral=(1.06 if m else .16)+high*(.69 if m else .26)
        if m and k in ("attack","attack_left","move_attack","gesture"):lateral+=.52*_smooth((-a-28)/38)
        if m and k=="gesture":lateral+=.76*_env(t,.45,.85,1.3,1.81)
        if m and k=='w': lateral *= .37
        if m and k=='w' and high>0:
            # Scoop with open elbows rather than letting the stone touch the brow.
            a += 8*high
        if m and k!='w':
            flare=flare*(1-high)-7*high
            twist*=1-.72*high
            curl*=1-.4*high
        if not m:
            flare=flare*(1-high)-3*high
            curl*=1-.29*high
        if (m and k in ('q','q_break','q_hold','r','r_place')) or (not m and k in ('r','r_break')):
            # Bring fists together on the forward side of the forehead.
            close=_smooth((-a-112)/29)
            a+=close*(33 if m else 31)
            twist+=close*(8 if m else 6)
            curl+=close*(32 if m else 43)
            b+=close*12
        out[s+'_arm']=[a,sign*twist,-sign*flare,sign*lateral,0,-.28]
        out[s+'_forearm']=[b,0,sign*curl]
        out[s+'_hand']=[wrist,sign*4*fist,-sign*7*fist]
        # The foot targets remain planted while the pelvis moves over them.
        lift,reach,width=feet.get(s,(0,sign*1.33,1))
        sx=width*sign-dx
        sy=max(.1,10-sink-lift)
        sz=reach-dz
        a=degrees(atan2(sz,hypot(sx,sy)))
        l=_clip(hypot(sx,sy,sz),2.01,9.998)
        thigh=a-degrees(acos(_clip((l*l+20)/(12*l),-1,1)))
        knee=degrees(acos(_clip((l*l-52)/48,-1,1)))
        lateral=degrees(atan2(-sx,sy))
        out[s+'_leg']=_mix([thigh,0,lateral],[-6,0,-sign*9],down)
        out[s+'_shin']=[knee*(1-down)+12*down,0,0]
        ax,az=radians(-thigh-knee),radians(-lateral)
        level=[degrees(atan2(sin(ax)*cos(az),cos(ax))),degrees(asin(-sin(ax)*sin(az))),degrees(atan2(cos(ax)*sin(az),cos(az)))]
        out[s+'_foot']=_mix(level,[21,0,0],down)
        for j in range(4):
            f=_clip(fist+j*.032)
            if m:
                out[f'mutant_finger_{s}_{j}']=[-48*f,sign*3*f,sign*(j-1.5)*(1-f)*2]
                out[f'ossified_nail_{s}_{j}']=[-26*f,0,0]
            else:out[f'knuckle_{s}_{j}']=[0,0,sign*(13*f-8)]
        if m:
            out['mutant_thumb_'+s]=[-16*fist,0,sign*8*fist]
            for j in range(3):
                out[f'osteophyte_{s}_{j}']=[-4-9*fist,sign*3*fist,sign*3*fist]
            for j in range(7):out[f'scale_{s}_{j}']=[3*sin(2*pi*t/d-j*.5)-14*fist,0,0]
            out[f'mutant_brow_{sign}']=[0,0,sign*(5-13*fist)]
    if k in ('death','revive'):_settle(bones,out)
    return out,(x,h,z)


def _fx(pos, rot=(0,0,0), size=1):
    return [*rot,*pos,*([max(.001,size)]*3 if isinstance(size,(int,float)) else size)]


def _burst(out,t,x,z,m,pattern='ring',power=1):
    for i in range(9):
        if pattern=='fan' or pattern=='line':
            row,col=divmod(i,3);u=t-row*.082
            mult=(.85+row*.16)*power
            if pattern=='fan':
                angle=(col-1)*.61;dist=12+row*9
                px=x+sin(angle)*dist;pz=z-cos(angle)*dist
            else:
                px=x+(col-1)*(3.7 if m else 5.1)*power;pz=z-9-row*6*power
        else:
            angle=TAU*i/9;mult=power
            u=t-(i%3)*.017
            px=x+sin(angle)*8.4*mult;pz=z+cos(angle)*8.4*mult
        amount=_env(u,0,.108,.33 if pattern!='pit' else 1.7,.67 if pattern!='pit' else 2)
        if amount>.001 and pattern!='dust':
            out['fx_rock_'+str(i)]=_fx((px,0,pz),(19 if pattern!='pit' else 3,37*i,(-1)**i*14),mult*amount*(.7+.14*(i%3)))
        a=(t-i%3*.016)/(.45+.08*(i%4))
        if 0<a<1:
            out['fx_chip_'+str(i)]=_fx((px+sin(i*4)*a*6,-1-4*a*(1-a)*(3+i%4*2),pz+cos(i*4)*a*5),
                (a*242,i*23,a*185),(.62+.14*(i%3))*sin(pi*a))


def _shield(out,t,limit,m,pulse=False):
    for i in range(6):
        a=t-i*.028
        amount=_env(a,0,.28,limit-.4,limit)
        if amount>.001:
            angle=(i-2.5)*.79
            radius=11+(1-amount)*4+(t*11 if pulse else 0)
            if not m and not pulse:radius-=1.5*_env(t,.935,1.025,1.05,1.2)
            out['fx_plate_'+str(i)]=_fx((sin(angle)*radius,-17+1.5*cos(2*a),-cos(angle)*radius),
                 (0,-degrees(angle),0),amount*(.73 if pulse else 1.23))


def _effects(m,k,t,d,p,loc,bones):
    x,h,z=loc
    if m and k in ('q','q_tap'):
        _burst(p,t-(1.425 if k=='q' else .225),0,0,True,'line',1 if k=='q' else .64)
    elif m and k in ('r','r_place'):
        # A crater stays at its own landing point after the next leap begins.
        n=min(2,max(0,int(t-.75))) if k=='r' else 0
        cx,cz=((-5,-4),(5,-8),(0,-12))[n] if k=='r' else (0,0)
        _burst(p,t-n-.75,cx,cz,True,'ring',.84+n*.17)
    elif m and k=='w':
        a=_clip((t-.875)/.475)
        size=_env(t,.21,.3,1.345,1.42)
        if size>.001:
            pos=_carry(bones,p if t<=.875 else _solve(True,'w',.875,d,bones)[0])
            y=pos[1]+(-4.2-pos[1])*a-7*4*a*(1-a)
            p['fx_boulder']=_fx((0,y,pos[2]+(-34-pos[2])*a),(-240*a,6,a*108),size)
        _burst(p,t-1.35,0,-34,True)
    elif m and k=='e':_shield(p,t-.9,.89,True)
    elif not m and k in ('q','q_left'):_burst(p,t-.4,1 if k=='q_left' else -1,0,False,'line')
    elif not m and k=='r':_burst(p,t-.7,0,0,False,'fan',1.15)
    elif not m and k in ('e','e_step'):_burst(p,t-(.45 if k=='e' else .725),0,-12,False,'ring',1.1)
    elif not m and k in ('w','w_beat'):
        # Braum flat vertical 6-panel obsidian bulwark door directly in front of Giant!
        wall_w = _env(t,.18,.38,d-.35,d-.05)
        if wall_w > .001:
            for i in range(6):
                col, row = i%3 - 1, i//3
                p['fx_plate_'+str(i)]=_fx((col*6.1, -11.5 - row*7.4, -14.8), (0,0,0), wall_w*1.12)
    elif not m and k=='passive':
        _shield(p,t-.275,1.8,False)
        a=_clip((t-.88)/.42)
        if 0<a<1:p['fx_chip_0']=_fx((0,-16,-38+27*a),(24,10,68),(1.2,1.2,5))
        if t>=1.3:_burst(p,t-1.3,0,-11,False,'dust',.27)
    elif k=='death':_burst(p,t-1.3,0,-9 if m else 8,m,'dust')
    elif k=='crit':_burst(p,t-.435,0,-9,m,'dust',.63)
    elif k=='recall':
        _burst(p,t-.82,0,0,m,'pit',1.26)
        _shield(p,t-1.3,1.82,m)
    for s,sign in SIDES:
        v=0
        if m:
            if k=='passive':v=_env(t,.2 if sign<0 else .91,.43 if sign<0 else 1.1,1.61,2.05)
            elif k in ('q','q_break','q_hold'):v=1 if k=='q_hold' else _env(t,.22,.56,.72 if k=='q_break' else 1.4,.9 if k=='q_break' else 1.76)
            elif k in ('e','e_break'):v=_env(t,.14,.42,.55 if k=='e_break' else .92,.7 if k=='e_break' else 1.41)
        elif k in ('r','r_break','w','q','q_left','passive'):
            v=_env(t,.04,.25,.57,.8)
        if v>.001:p['fx_crest_'+s]=_fx((0,0,0),size=v)


def sample(hero,key,t,duration,bones):
    if key=='revive' and t<=0: return sample(hero,'death',2.125,2.125,bones)
    if key in ('idle','move','walk','sprint','sidestep','ready','stun','q_hold') and t>=duration-1e-7:t=0
    m=hero==M
    pose,loc=_solve(m,key,t,duration,bones)
    for name in bones:
        if name.startswith('fx_'):pose[name]=list(HIDE)
    _effects(m,key,t,duration,pose,loc,bones)
    return pose
