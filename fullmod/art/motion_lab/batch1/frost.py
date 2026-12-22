"""Original first-pass frost javelin and marsh reed rigs for the motion review room.

All contacts are in seconds. The windup in the showroom is stretched to make
the shoulder, handoff and follow-through legible; it never sets game timing.
Coordinates below are model pixels in the root frame (Y down, -Z forward).
"""
from math import atan2, cos, degrees, hypot, radians, sin, sqrt, tau
import numpy as np

from weapons import _bone, _block, _taper


def clips(hero):
    rows = []

    def add(key, label, category, seconds, cue, contact=-1, skill='', marks=(), loop=False):
        rows.append(dict(id=key, name=label, group=category, duration=seconds, contact=contact,
                         cue=cue, skill=skill, marks=list(marks), loop=loop))

    frost = hero == 'stray'
    add('idle', '静候风雪' if frost else '苔下窥伺', '待机', 3.6,
        '斜握低垂的冰矛，肩甲先起，披风慢一拍。' if frost else '双手横托吹管，缩颈侧听，头顶菌伞轻晃。', loop=True)
    add('move', '薄冰疾行' if frost else '碎步潜行', '移动', .8 if frost else .7,
        '常速步态。留意落脚、髋部换重和武器的反向摆幅。', loop=True)
    if frost:
        add('attack', '普攻 · 过耳快掷', '普攻', 1.05, '左手校准，右手提至耳侧。送肩出手后重新凝矛。', .425, 'attack',
            ((.275,'耳侧引矛'),(.425,'脱手'),(.8,'凝矛')))
        add('q', '蓄力贯冰长枪', '技能', 2.175, '满蓄演示。冰枪随右臂后引逐渐增大，髋部领先肩膀前送。', 1.375,'q',
            ((.35,'架枪'),(1.15,'满蓄'),(1.375,'穿刺'),(1.625,'压步卸力')))
        add('w', '冰晶过载', '技能', 1.075, '横矛于身前，左掌顺矛杆抹向矛刃，寒光跟随手掌推进。', .475,'w',
            ((.275,'横矛'),(.475,'过载'),(.8,'收握')))
        add('e', '碎雪雹阵', '技能', 1.45, '仰身抛出冰棱束。冰矛沿斜上方飞出，散为落冰。', .525,'e',
            ((.325,'仰身'),(.525,'抛出'),(.975,'冰雹落下')))
        add('r', '永冬霜链蔓延', '技能', 2.325, '大步下压掷出核心，左掌展开，定桩后等候第二段蔓延。', .55,'r',
            ((.325,'举核'),(.55,'掷出'),(.8,'冻结'),(1.9,'霜链蔓延')))
    else:
        add('attack', '普攻 · 贴唇吹针', '普攻', .9, '横托转为双手抵唇，胸腹吸气，前探吐针后管口短促上挑。', .35,'attack',
            ((.225,'贴唇'),(.35,'吐针'),(.475,'回弹')))
        add('q', '沉沼潜伏', '技能', 1.525, '双肩内收，吹管贴胸，压低重心沉入菌雾。伪装步态可单独循环。', .75,'q',
            ((.275,'收管'),(.75,'入雾'),(1.175,'隐伏')))
        add('w', '腐泥毒菇瓶', '技能', 1.4, '左手把吹管移开，右臂从肩后将菌瓶抛出。留意离手和碎裂。', .55,'w',
            ((.25,'取瓶'),(.375,'后引'),(.55,'离手'),(1.05,'落地')))
        add('e', '拔毒爆蕈', '技能', 1.25, '右臂高举，张开指节后猛握回扯，满层菌冠炸开并向两侧扩散。', .525,'e',
            ((.375,'张指'),(.525,'响指'),(.775,'扩散')))
        add('r', '沼雾穿林连吹', '技能', 6.425, '持续5.5秒的强化窗口，演示连续下达普攻时的腹囊起伏、换气与贯穿。', .4,'r',
            ((.225,'吸气'),(.4,'强化'),(.65,'首针'),(5.9,'卸压')))
    add('ready','战斗待机 · 守线' if frost else '战斗待机 · 含针','待机',2.4,
        '肩线微侧，矛刃悬平，身体重心留在后脚。' if frost else '管口悬在唇边，保持一触即发的姿势。',loop=True)
    add('inspect','检视冰刃' if frost else '侧耳试压','待机',3.25,
        '托矛转腕，细看刃面结霜，再垂下矛尖。' if frost else '低头看气囊，轻敲竹节，再抬头张望。')
    add('walk','减速 · 踏雪' if frost else '减速 · 探泥','移动',1.25 if frost else 1.15,
        '步长缩短，肩胯换重变慢。',loop=True)
    add('sprint','高速 · 追猎' if frost else '高速 · 奔袭','移动',.6 if frost else .55,
        '上身前倾，摆腿加大，披挂跟随加速。',loop=True)
    add('strafe','侧移 · 封线' if frost else '侧移 · 伏击','移动',.95,
        '横向开步再并步，胸口持续朝向前方。',loop=True)
    add('turn','转身 · 警戒','移动',1.175,
        '视线先行，外侧脚换位，武器随肩转向后复位。',marks=((.475,'回望'),))
    if frost:
        add('step_attack','踏步接投','普攻',1.375,'迈步收足，踩稳前脚再转髋发力。',.75,'attack',((.3,'踏稳'),(.75,'投出')))
        add('side_attack','普攻 · 侧身平掷','普攻',1.025,'从侧腰引矛，横向送肩，保持低平的出手线。',.4,'attack')
        add('crit','暴击 · 踏地重投','普攻',1.35,'先后仰蓄势，再深踏前脚，矛尖穿出后大幅下压。',.55,'attack')
        add('passive','寒髓霜棘 · 骤速','被动',1.65,'三枚霜棘依次显形，左手引爆碎冰后收臂提速。',.95,'passive',
            ((.225,'一层'),(.45,'二层'),(.675,'三层'),(.95,'引爆')))
        add('q_short','贯冰 · 短蓄','技能变招',1.125,'不等枪体完全长成，沿较低的轨迹快速送出。',.4,'q')
        add('q_hold','贯冰 · 持枪蓄力','技能变招',1.2,'肩肘顶住后拉的长矛，矛身微颤。此段单独循环看持握。',-1,'q',loop=True)
        add('q_cancel','贯冰 · 取消','技能变招',1.25,'蓄力中断，晶刃消退，屈肘落矛，无飞行物。',-1,'q',((.475,'取消'),))
        add('w_attack','过载 · 强化普攻','技能变招',1.175,'右手提起发光冰矛，裹着冰刺投出，掌中再聚一矛。',.475,'w')
        add('r_spread','霜链 · 二次引导','技能变招',1.475,'定桩后的左臂向外引导，从主目标分出两道霜链。',.6,'r')
    else:
        add('step_attack','急停吹针','普攻',1.2,'碎步踩稳，双手抬起吹管，头颈向前送针。',.65,'attack',((.3,'制动'),(.65,'吐针')))
        add('low_attack','普攻 · 低姿伏射','普攻',1.025,'双膝错开，贴近地面仰角吹针。',.425,'attack')
        add('crit','暴击 · 破竹','普攻',1.15,'胸腹吸满，重心从后脚压向前脚，吹出带毒长针。',.475,'attack')
        add('passive','腐蕈蚀毒 · 五层菌冠','被动',2.15,'五层孢子沿弧线依次亮起，满层长出菌冠。',1.475,'passive',
            ((.275,'首层'),(1.475,'满层')))
        add('q_move','潜伏 · 伏行','技能变招',.925,'低伏抱管，用贴地的小步让过枝叶。',-1,'q',loop=True)
        add('q_exit','潜伏 · 破隐伏击','技能变招',1.25,'从低位蹿起，扬臂张肩，再抬管完成第一发加速普攻。',.675,'q',((.275,'破隐'),(.675,'吐针')))
        add('w_cancel','菌瓶 · 中断','技能变招',1.075,'后引时被打断，身体向一侧偏开，菌瓶收回。',-1,'w',((.4,'中断'),))
        add('e_light','拔毒 · 未满层','技能变招',1.05,'短促回扯，引爆已有孢子，不产生二次传染。',.45,'e')
        add('r_loop','穿林 · 连吹循环','技能变招',1.45,'强化姿势的两个普攻节拍，观察换气和托管的手。',.275,'r',((.275,'吹针'),(1,'第二针')),True)
    add('hurt','受击 · 卸力','状态',.675,'胸口先退，肩肘滞后，脚底保持支撑。',.15)
    add('stun','眩晕 · 失衡','状态',1.55,'双膝失力，头部缓慢垂落并侧摆。',loop=True)
    add('death','阵亡 · 冰封倾倒' if frost else '阵亡 · 毒管脱手','状态',1.85,
        '指节松开，矛身碎裂，躯干僵直后倾倒地。' if frost else '吹管滑脱滚落，蜷身倒地，余震逐渐停止。',1.2)
    add('revive','复活 · 凝霜起身' if frost else '复活 · 拾管起身','状态',1.9,
        '承接阵亡末帧。膝部先屈，随后抬肩、重新握住武器。')
    add('recall','回城 · 雪境归途' if frost else '回城 · 菌沼遁形','状态',3.6,
        '举矛凝结脚边冰棱，提身收回。' if frost else '抱管盘身，脚边生出一圈蕈伞，收束后隐去。',2.6,
        marks=((.65,'引导'),(2.6,'收束')))
    return rows


def _javelin(boxes):
    # Alternating bright edge / dark socket gives a readable silhouette at a distance.
    _taper(boxes,'#385579',(0,0,2.12),(0,0,-10.8),.53,.73)
    _block(boxes,'#22344d',0,0,0,.86,.86,3.2)
    for z in (-9.7,-8.9,-1.65,1.84):
        _block(boxes,'#92e8f4',0,0,z,.92,.92,.27)
    _taper(boxes,'#8deeff',(0,0,2.03),(0,0,2.93),.73,.08)
    _taper(boxes,'#3783b9',(0,0,-9.8),(0,0,-12.2),.82,1.85)
    _taper(boxes,'#affbff',(0,0,-12.2),(0,0,-18.6),1.85,.045)
    _taper(boxes,'#ecffff',(0,-.8,-12.15),(0,-.02,-18.7),.56,.035)
    for s in (-1,1):
        _taper(boxes,'#68cdeb',(s*.36,0,-13),(s*1.56,0,-9.25),.96,.05)
        _taper(boxes,'#2cb2d1',(s*.34,0,-9.55),(s*.36,0,-2.0),.19,.11)


def _tube(b):
    _taper(b,'#526036',(0,0,-.35),(0,0,-15),.85,1.4)
    _block(b,'#b8d585',0,0,-.3,.86,.86,.6)
    for i,z in enumerate((-1.15,-3.9,-7.55,-8.25,-12.3,-14.4)):
        w=1.25+.1*i
        _block(b,'#c79c56' if i in (0,3,5) else '#8bbe63',0,0,z,w,w,.38)
    _block(b,'#192623',0,0,-15.15,1.1,1.1,.35)
    _block(b,'#b9f857',0,0,-15.34,.62,.62,.06)
    for side in (-1,1):
        _taper(b,'#9cac3d',(side*.5,.1,-10),(side*1.46,-.82,-13),.58,.12)
        _taper(b,'#2a4830',(side*.48,.1,-10.22),(side*1.85,.7,-11.9),.68,.08)
    for x,z in ((-1.48,-2.42),(1.54,-5.44)):
        _taper(b,'#503c2a',(0,0,z),(x,1.6,z),.8,.66)
        _block(b,'#ab7e46',x,1.48,z,.86,1.54,.84)


def _flask(b):
    _taper(b,'#476a44',(0,0,0),(0,1.28,0),1.1,2.6)
    _block(b,'#98d737',0,2,0,2.62,1.6,2.62)
    _taper(b,'#426733',(0,2.8,0),(0,3.3,0),2.62,1.8)
    _block(b,'#c6994a',0,.05,0,1.32,.68,1.32)
    _block(b,'#f0c67d',0,-.47,0,.76,.55,.76)
    _block(b,'#f7a7c9',0,-.83,0,1.56,.36,1.56)


def _mushroom(b):
    _taper(b,'#dce5a7',(0,0,0),(0,-2,0),.66,.45)
    _taper(b,'#5eab42',(0,-1.6,0),(0,-2.4,0),3.3,2.68)
    _taper(b,'#b8e141',(0,-2.4,0),(0,-3,0),2.7,1.4)
    _block(b,'#f7ffbb',.46,-2.96,-.2,.65,.25,.62)
    _block(b,'#ff90b1',-.76,-2.67,.44,.38,.26,.42)


def equip(hero,bones):
    frost=hero=='stray'
    for k in list(bones):
        if k in ('weapon','arrow','quiver') or k.startswith('bow_'):
            del bones[k]
    for side,sign in (('left',1),('right',-1)):
        arm=bones[side+'_arm']
        arm['offset'][0]=sign*(5.35 if frost else 5.24)
        # Shoulder caps, ice shards and fungi ride the clavicle, not the humerus.
        split=2 if frost else 4
        pauldron=_bone(bones,side+'_mantle','chest',arm['offset'])
        pauldron.extend(arm['boxes'][split:]); del arm['boxes'][split:]
        if frost:
            for k,b in bones.items():
                if b['parent']==side+'_arm' and k.startswith(('ice_tip','socket','spike')):
                    b['parent']='chest'
                    b['offset']=[x+y for x,y in zip(arm['offset'],b['offset'])]
        # Taper the heavy costume cuffs towards the wrist, keeping the
        # underlying bones continuous all the way to the articulated hands.
        for i,box in enumerate(bones[side+'_forearm']['boxes']):
            for v in box['v']:
                k=(.85 if frost else .76)-.11*max(0,v[1]-1.)/3
                v[0]*=k;v[2]*=k
                if i>=4:v[1]*=.84
        hand=bones[side+'_hand']
        i=3 if frost else 4
        for j in range(3):
            cube=hand['boxes'][i+j]
            pivot=[sum(axis)/8 for axis in zip(*cube['v'])]
            pivot[1 if frost else 2]+=-.54 if frost else .46
            _bone(bones,side+'_digit_'+str(j),side+'_hand',pivot).append(
                dict(v=[[x-y for x,y in zip(v,pivot)] for v in cube['v']],c=cube['c']))
        del hand['boxes'][i:i+3]
    if frost:
        _javelin(_bone(bones,'weapon','right_hand'))
        _javelin(_bone(bones,'fx_flying_lance','root'))
        for i in range(3):
            _taper(_bone(bones,'fx_charge_'+str(i)),('#9eefff','#528cd4','#d5ffff')[i],
                   (0,0,0),(0,0,-4.75),.55,.045)
        for i in range(3):
            _taper(_bone(bones,'fx_chain_'+str(i),'root'),'#95eafa',(0,0,0),(0,0,-1),.32,.21)
    else:
        _tube(_bone(bones,'weapon','left_hand'))
        _tube(_bone(bones,'fx_dropped_reed','root'))
        _flask(_bone(bones,'fx_flask','right_hand'))
        _flask(_bone(bones,'fx_flask_air','root'))
        _mushroom(_bone(bones,'fx_crown','root'))
        dart=_bone(bones,'fx_dart','root')
        _taper(dart,'#d8ff78',(0,0,0),(0,0,-4.6),.38,.025)
        _block(dart,'#ff89d2',0,0,-.4,.69,.69,.7)
        for s in (-1,1):
            sac=_bone(bones,'breath_sac_'+str(s+1),'body',(s*1.54,5.6,-2.48))
            _taper(sac,'#658a34',(0,-1,0),(0,1,0),1.47,1.9)
            _block(sac,'#c6eb69',0,.02,-.86,.86,.85,.34)
            cheek=_bone(bones,'reed_cheek_'+str(s+1),'head',(s*2.51,-1.63,-3.08))
            _block(cheek,'#91a969',0,0,0,.8,.95,.66)
    for i in range(8):
        geom=_bone(bones,'fx_seed_'+str(i),'root')
        if frost:
            _taper(geom,'#95eaff',(0,0,0),(0,-4,0),.95,.04)
            _taper(geom,'#498bd1',(0,0,0),(.8,-2,.22),.67,.07)
        else:
            _mushroom(geom)


# Two-bone solver. Targets are in the actor's coordinate system, independent
# of waist rotation. The feet and reed can therefore stay planted as the
# chest twists. Rotation channels are deltas after the rest matrix.
V=np.array
O=V([0.,0.,0.])
I=np.eye(3)
SHRUNK=[0.,0.,0.,0.,0.,0.,.001,.001,.001]
SIDES=(('right',-1),('left',1))


def rot(x=0,y=0,z=0):
    x,y,z=map(radians,(x,y,z))
    a,b,c=cos(x),cos(y),cos(z)
    d,e,f=sin(x),sin(y),sin(z)
    return V(((b*c,c*e*d-f*a,c*e*a+f*d),
              (b*f,f*e*d+c*a,f*e*a-c*d),(-e,b*d,b*a)))


def angles(r):
    m=hypot(r[0,0],r[1,0])
    return [degrees(atan2(r[2,1],r[2,2]) if m>1e-6 else atan2(-r[1,2],r[1,1])),
            degrees(atan2(-r[2,0],m)), degrees(atan2(r[1,0],r[0,0])) if m>1e-6 else 0.]


def cross(a,b):
    return V((a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]))


def unit(v):
    return v/max(1e-8,sqrt(v@v))


def align(y,ref):
    z=unit(cross(ref,y))
    return V((cross(y,z),y,z)).T


def solve(origin,goal,a,b,pole):
    delta=goal-origin
    d=min(a+b-.025,max(abs(a-b)+.025,sqrt(delta@delta)))
    line=unit(delta)
    mid=(a*a-b*b+d*d)/(2*d)
    hinge=line*mid+unit(pole-line*(pole@line))*sqrt(max(0,a*a-mid*mid))
    upper=hinge/a
    lower=(line*d-hinge)/b
    # A common hinge axis limits pronation without an Euler singularity.
    axis=unit(cross(lower,upper))
    return align(upper,axis),align(lower,axis),origin+line*d


def clamp(v): return max(0.,min(1.,v))
def S(x,a,b):
    v=clamp((x-a)/(b-a))
    return v*v*(3-2*v)
def window(t,a,b,c,d): return S(t,a,b)*(1-S(t,c,d))
def bump(t,a,b,c): return window(t,a,b,b,c)
def lerp(a,b,t): return (1-t)*a+t*b
def track(t,*points):
    for i in range(1,len(points)):
        end,v=points[i]
        if t<=end:
            start,u=points[i-1]
            return lerp(u,v,S(t,start,end))
    return points[-1][1]


def full(r=I,p=O,scale=1):
    axes=[scale]*3 if np.isscalar(scale) else scale
    return angles(r)+list(p)+[max(.001,float(x)) for x in axes]


class Pose:
    def __init__(self,bones,frost):
        self.b=bones; self.frost=frost
        self.p={k:SHRUNK[:] for k in bones if k.startswith('fx_')}
        self.hip=V([0.,-11.15 if frost else -10.65,0.])
        self.hip_yaw=0
        self.lean=V([4.,8.,-1.] if frost else [17.,-6.,1.])
        self.head=V([0.,-2.,1.] if frost else [7.,1.,-4.])
        self.neck=0.
        self.feet={s:V([sign*2.72,0.,-sign*1.35]) for s,sign in SIDES}
        self.turn=0.
        self.cloth=0.
        self.open={'right':0.,'left':0.}
        self.air=0.
        self.fall=0.
        self.recall=0.

    def spine(self):
        p=self.p
        m=rot(0,self.hip_yaw)
        r=rot(*self.lean); self.r=r
        self.h=rot(*self.head)
        # Chest and shoulders.
        p['hips']=angles(m)+list(self.hip+[0,12,0])
        p['chest']=angles(m.T@r)
        self.S=self.hip+[0,-2,0]+r@[0,-8,0]
        self.H=self.S+r@[0,-2,-self.neck]
        p['head']=angles(r.T@self.h)+[0,0,-self.neck]
        p['root']=[0,self.turn,0,0,-self.air,0]
        for side,s in SIDES:
            origin=self.hip+m@[s*1.9,0,0]
            goal=self.feet[side]-[0,2,0]
            # Knees point forwards.
            a,b,_=solve(origin,goal,6,4,V([s*.23,.05,-1.]))
            # Mirror the bend normal for the knee without reversing the meshes.
            flip=rot(0,180)
            a=a@flip;b=b@flip
            p[side+'_leg']=angles(m.T@a)
            p[side+'_shin']=angles(a.T@b)
            p[side+'_foot']=angles(b.T@rot(-min(22,-self.feet[side][1]*7),-s*8))
            if self.frost:
                p['ornament_'+side]=[self.cloth+s*1.2,0,-.11*self.lean[1]]
                for i in range(3):
                    p[f'tasset_{side}_{i}']=[-self.cloth*.28,0,0]
            else:
                for i in range(3):
                    p[f'hip_kelp_{s}_{i}']=[self.cloth*(.22+i*.09),0,s*2]
        return self

    def arm(self,side,goal,pole=None):
        # The clavicle may roll forward a little to meet a distant second grip.
        s=-1 if side=='right' else 1
        arm=side+'_arm';fore=side+'_forearm';hand=side+'_hand'
        start=self.S+self.r@[self.b[arm]['offset'][0],0,0]
        a=self.b[fore]['offset'][1]; b=self.b[hand]['offset'][1]
        delta=goal-start
        clavicle=unit(delta)*max(0,min(1.65,sqrt(delta@delta)-a-b+.07))
        bend=V([s*1.,.94,.55]) if pole is None else V(pole)
        u,v,at=solve(start+clavicle,goal,a,b,bend)
        self.p[arm]=angles(self.r.T@u)+list(self.r.T@clavicle)
        self.p[fore]=angles(u.T@v)
        self.p[hand]=[0,0,0]
        for i in range(3):
            spread=self.open[side]
            self.p[side+'_digit_'+str(i)]=[(-32 if self.frost else -41)*(1-spread),0,(1-i)*spread*19]
        return at,v

    def shoulder(self,s):
        return self.S+self.r@[s*(5.35 if self.frost else 5.24),0,0]

    def flare(self,i,position,size=1,angle=(0,0,0)):
        self.p['fx_seed_'+str(i)]=full(rot(*angle),position,size)

    def finish(self):
        if self.fall>0:
            # At half-fall the trailing heel can be below the shoulder. Check
            # actual foot and shin corners as well as the final head support.
            r=rot(-90*self.fall,0,(-9 if not self.frost else 2)*self.fall)
            near=0.
            axis={'root':(r[1],0.)}
            for name,bone in self.b.items():
                if name not in ('hips','chest','head','body','frost_hood') and not name.endswith(
                        ('_arm','_forearm','_hand','_leg','_shin','_foot')):continue
                parent,base=axis[bone['parent']]
                pose=self.p.get(name,[0,0,0])
                pos=base+parent@(V(bone['offset'])+(pose[3:6] if len(pose)>3 else O))
                normal=parent@rot(*bone['rotation'])@rot(*pose[:3])
                axis[name]=(normal,pos)
                if bone['boxes']:
                    near=max(near,pos+np.max(V([c['v'] for c in bone['boxes']])@normal))
            self.p['root']=angles(r)+[0,-max(near,(6.15 if self.frost else 4.9)*self.fall**3),0]
        return self.p


def base(hero,key,t,d,bones):
    f=hero=='stray'; a=Pose(bones,f)
    u=t/d; x=tau*u; sa=sin(x); ca=cos(x)
    # Primary idle. Full loops share the initial and final pose exactly.
    breath=sa if key in ('idle','ready') else 0.
    a.lean[0]+=1.8*breath
    a.lean[2]+=.92*breath
    a.hip[1]+=.11*breath
    a.head[0]+=1.85*breath
    a.head[1]+=(-6 if f else -28)*bump(u,.04,.23,.48)*(key=='idle')
    a.head[1]+=(5 if f else 22)*bump(u,.5,.68,.97)*(key=='idle')
    a.cloth=4+1.9*breath
    pace=0.; swing=0.; steady=1. if key=='ready' else 0.
    if key in ('walk','move','sprint','strafe','q_move','step_attack'):
        run={'walk':.54,'move':1.,'sprint':1.38,'strafe':.72,'q_move':.62,'step_attack':1.}[key]
        if key=='step_attack':
            run*=1-S(t,.13,.3);x=tau*t/.6
        pace=run; swing=run*cos(x)
        crouch=key=='q_move'; sideStep=key=='strafe'
        a.hip[0]+=(.45 if f else .68)*run*sin(x)
        a.hip[1]+=(.34*sin(2*x+.6)+(.06 if f else .29))*run+2.9*crouch
        a.hip_yaw=7*run*cos(x)
        a.lean+=V([run*5.4+11*crouch,-13*swing,run*3*sin(x+.6)])
        a.head[1]+=3*swing
        a.cloth+=run*(11+4.5*sin(2*x-1.3))
        for side,s in SIDES:
            phase=x+(0 if s==1 else tau*.5)
            h=max(0,-sin(phase))
            z=run*(3.95 if f else 3.55)*cos(phase)
            a.feet[side]=V([s*(2.65+(.5*abs(z) if sideStep else .15*run*h)),
                           -h**1.6*run*(2.45 if f else 2.15),
                           -z*(.28 if sideStep else 1)])
    elif key=='turn':
        a.turn=54*window(u,.09,.47,.58,.98)
        a.head[1]+=28*bump(u,0,.26,.53)-18*bump(u,.53,.7,1)
        a.lean[1]+=17*sa
        a.feet['right'][1]-=2.15*bump(u,.02,.3,.52)
        a.feet['left'][1]-=1.8*bump(u,.45,.68,.95)
        a.cloth+=6*sa
    elif key=='hurt':
        hit=bump(t,0,.15,d)
        a.lean+=V([-24,17,6])*hit
        a.head+=V([-26,8,13])*bump(t,.06,.21,d)
        a.hip+=V([-.35,1.15,1.2])*hit
        a.cloth+=12*hit
    elif key=='stun':
        a.hip+=V([.85*sa,1.3+.23*sin(2*x),-.38])
        a.lean+=V([13+4*ca,7*sa,6*sa])
        a.head+=V([13+7*sa,-17*sa,7*ca])
    elif key=='recall':
        w=window(u,.05,.25,.74,.96)
        a.turn=17*sin(x)*w
        a.lean+=V([(12 if not f else -12),-12,3])*w
        a.head[0]+=(-25 if f else 20)*w
        a.hip[1]+=1.5*w
        a.air=3.2*bump(u,.55,.74,.96)
        a.recall=w
        for i in range(8):
            angle=tau*i/8+1.2*w
            h=window(u,.05+i*.042,.18+i*.042,.7+i*.012,.87+i*.012)
            a.flare(i,[8*sin(angle),a.air,8*cos(angle)],h*(1.25+.35*sin(3*x+i)))
    if key in ('death','revive'):
        # The end of death and the beginning of revival are the same body.
        v=u if key=='death' else 1-u
        w=window(v,0,.3,.58,.9)
        a.fall=S(v,.24,.66)
        a.hip[1]+=w*(1.75 if key=='death' else 2.6)+1.1*a.fall*(not f)
        a.lean+=V([(-7 if f else 17),6,5])*w
        a.head+=V([(-16 if f else 16),5,4])*w
        if not f:
            a.head[0]+=8*window(v,.5,.68,.84,1)*sin(9*tau*v)
        a.cloth-=5*a.fall
    return a,pace,swing,steady,breath


THROWS={'attack':.425,'q':1.375,'e':.525,'r':.55,'step_attack':.75,
        'side_attack':.4,'crit':.55,'q_short':.4,'w_attack':.475}
SHOTS={'attack':(.35,),'step_attack':(.65,),'low_attack':(.425,),'crit':(.475,),
       'q_exit':(.675,),'r':tuple((26+29*i)/40 for i in range(8)), 'r_loop':(.275,1.)}


def chain(a,i,start,end,weight):
    axis=end-start
    length=sqrt(axis@axis)
    v=axis/length
    m=rot(degrees(atan2(v[1],hypot(v[0],v[2]))),degrees(atan2(-v[0],-v[2])))
    a.p['fx_chain_'+str(i)]=full(m,start,[weight,weight,length*weight])


def lance(hero,key,t,d,bones,launch=False):
    a,pace,swing,ready,breath=base(hero,key,t,d,bones)
    u=t/d; x=tau*u
    contact=THROWS.get(key)
    throwing=contact is not None
    hold=key=='q_hold'; cancel=key=='q_cancel'
    side=key=='side_attack'; heavy=key in ('q','r','crit'); up=key=='e'
    charge=coil=throw=follow=reach=extend=0.
    roll=0.;size=1.;hand=1.; smear=0.
    if throwing or hold or cancel:
        c=contact or .75
        start=.3 if key=='step_attack' else 0
        raise_at=(.4 if key=='q' else c-.17)
        if hold: coil=1.;charge=1.
        elif cancel:
            coil=window(t,.025,.385,.48,1.15)
            charge=window(t,.1,.45,.48,.8)
        else:
            coil=window(t,start,raise_at,c-.12,c)
            throw=window(t,c-.16,c,c+.015,c+.24)
            follow=window(t,c,c+.18,c+.23,min(d,c+.63))
            charge=window(t,start,1.15 if key=='q' else raise_at,c,c+.15)
            reach=window(t,start,raise_at,c+.05,min(d,c+.54))
            if key=='r': extend=window(t,c+.04,c+.32,1.95,d)
            if t>=c: hand=S(t,max(c+.19,d-.43),d-.135)
        if hold or cancel: reach=coil
        size=1.+charge*(.43 if key in ('q','q_hold','q_cancel') else .2 if heavy else 0)
        a.hip_yaw+=12*coil-15*throw-9*follow
        a.lean+=V([(-17 if heavy or up else -10)*coil+(12 if not up else -21)*throw+
                   (20 if heavy else 14)*follow, (23 if not side else 31)*coil-31*throw-20*follow, -5*coil+6*throw+3*follow])
        a.head+=V([-5*coil-(28 if up else 0)*throw+5*follow,7*coil-4*throw,-4*coil+2*throw])
        a.hip+=V([-.54*coil+.61*throw+.55*follow, (.7 if heavy else .38)*reach+.55*follow,
                  (1.3 if heavy else .6)*coil-(1.72 if heavy else 1.1)*throw-1.2*follow])
        a.feet['left']+=V([.58*reach,-1.55*bump(t,max(start,c-.28),c-.14,c) if throwing else 0,-reach*(2.72 if heavy else 1.64)])
        a.feet['right']+=V([-.65*reach,-1.4*throw,.85*reach])
        a.cloth+=14*throw+8*follow
        a.open['left']=coil+.7*extend
        a.open['right']=follow
    elif key in ('w','inspect'):
        smear=window(u,.01,.26,.54 if key=='w' else .7,.94)
        a.lean[1]-=7*smear
        a.head[0]+=19*smear
        a.head[1]+=(24-36*S(u,.24,.52))*smear
        roll=sin(x*1.7)*26*smear
        charge=window(u,.24,.48,.76,.98)
        a.open['left']=smear*(1-S(u,.36,.53))
    elif key=='passive':
        extend=window(u,.07,.36,.61,1.)
        a.lean+=V([-6,19,-4])*extend
        a.open['left']=extend*(1-S(t,.85,.99))
    elif key=='r_spread':
        extend=window(u,.02,.25,.72,.99)
        a.lean+=V([9,-23,4])*extend
        a.open['left']=extend
    cut=0.
    if key in ('death','revive'):
        cut=S(u if key=='death' else 1-u,.06,.31)
        hand=1-cut
        a.open['right']=cut
    a.spine()
    R=a.shoulder(-1);L=a.shoulder(1)
    right=R+[-2.95-.5*pace,7.9-.6*pace-2.6*ready+.21*breath,-3.35-2.55*swing-2.2*ready]
    left=L+[1.52,8.65-pace*1.55-3.4*ready,-2.05+3.3*swing-3.2*ready]
    if key=='stun':
        right+=V([-.6,.3,-.3]);left+=V([.8,.5,1.2])
    if key=='hurt': left+=V([.58,-3,-2])*bump(t,0,.18,d)
    if key=='recall':
        right=lerp(right,a.S+[-10.5,1,-4.2],a.recall)
        left=lerp(left,a.S+[4,1,-7.2],a.recall)
    aim=V([17-pace*8+2*swing-14*ready-91*a.recall,5+2.6*breath,roll])
    if throwing or hold or cancel:
        ear=a.S+V([-10.6,-5.2 if heavy or up else -3.8,6.15 if heavy else 4.7])
        if side: ear=a.S+[-11,2.8,4.65]
        if key=='q_short': ear=a.S+[-9.5,-2.65,2.8]
        # The throwing hand clears the tip of the hood on its way past the ear.
        right=lerp(right,ear,coil)
        right=lerp(right,a.S+[-8.25,-6.1 if up else (2.25 if side else -2.4), -10.2 if not up else -8.0],throw)
        right=lerp(right,a.S+[-5.9,5.9,-6.35],follow)
        right+=V([-2.35,0,0])*min(1,4*coil*throw)
        left=lerp(left,L+[-1.2,-1.3 if not up else -3.25,-9.3],coil)
        left=lerp(left,L+[3.42,4.24,-3.1],throw)
        left=lerp(left,L+[1.95,6.24,1.82],follow)
        jitter=(sin(6*x) if hold else sin(42*t))*charge
        aim=lerp(aim,V([-9-3*heavy+1.1*jitter,-3.,-12]),coil)
        aim=lerp(aim,V([-45 if up else -2.,0.,0.]),throw)
        aim=lerp(aim,V([16.,6.,0.]),follow)
        if key=='w_attack':charge=window(u,.12,.26,.45,.61)
    if extend:
        left=lerp(left,a.S+[11.5,-2,-5.6],extend)
    if smear:
        right=lerp(right,a.S+[-4.9,2.4,-7.2],smear)
        aim=lerp(aim,V([-12.,-87.,roll]),smear)
    wm=rot(*aim)
    at,rm=a.arm('right',right,[-1.55-.7*coil,.98,1.0])
    shaft=wm[:,2]
    # As the forearm lines up with the throwing axis, the projection alone
    # can flip the wrist 180 degrees. Bias it toward the outside of the arm.
    pole=rm[:,1]
    normal=unit(pole-shaft*(shaft@pole))
    if throwing or hold or cancel:
        swing_angle=.5*tau*((.45 if side else .89)*coil+(.46 if side or up else .78)*throw)
        normal=wm@[-sin(swing_angle),cos(swing_angle),0.]
    palm=V((shaft,normal,cross(shaft,normal))).T
    grip=normal*1.16
    at=at+grip
    a.p['right_hand']=angles(rm.T@palm)
    if smear:
        left=lerp(left,at+wm@[0,1.14,-(5.12+3.1*S(u,.24,.505))],smear)
    lp,_=a.arm('left',left)
    if launch:return at,wm,size
    a.p['weapon']=full(palm.T@wm,palm.T@grip,[hand,hand,hand*size])
    for i in range(3):
        az=tau*i/3+x*2
        a.p['fx_charge_'+str(i)]=full(rot(-5,0,0),
            V([1.53*cos(az),1.53*sin(az),-5.3-4.7*charge]),charge if hand>.01 else .001)
    if throwing and t>=contact:
        dt=t-contact
        origin,m,sc=lance(hero,key,contact,d,bones,True)
        length=19 if key=='r' else 37
        flight=min(1,dt/(.25 if key=='r' else .31))
        end=origin+m@[0,0,-length*flight]
        if key=='r':
            fade=1-S(t,1.88,2.08)
            chain(a,0,lp,end+V([0,0,-17]),window(t,.615,.84,1.88,2.03))
            for j,s in enumerate((-1,1)):
                tip=end+V([0,0,-17])
                chain(a,j+1,tip,tip+V([14*s,4,2]),window(t,1.81,1.955,2.07,2.3))
        else:fade=1-S(dt,.16,.33)
        a.p['fx_flying_lance']=full(m,end,[fade,fade,sc*fade])
        if up:
            for i in range(8):
                q=t-.69-.04*i
                a.flare(i,[((i*5)%9-4)*2,-36+36*S(q,.01,.325),-19-i%3*4],
                        window(q,0,.06,.3,.4),(-16,i*27,0))
        elif dt>.12 and dt<.59:
            for i in range(5):
                v=clamp((dt-.12)/.47)
                z=tau*i/5
                a.flare(i,origin+[8*v*sin(z),7*v*cos(z)+2*v*v,-17-10*v],
                        .8*sin(v*tau/2),(90,0,12*i))
    if key=='passive':
        for i in range(3):
            w=window(t,.14+.225*i,.26+.225*i,.95,1.25)
            a.flare(i,V([6+(i-1)*2.7,-16,-17])+V([4*(i-1),-6,1])*S(t,.94,1.23),w,(0,0,26*(i-1)))
    if key=='r_spread':
        for i in range(3):
            pin=V([5,-15,-17])
            chain(a,i,lp if i==0 else pin,pin if i==0 else pin+V([15*(-1 if i==1 else 1),3,-3]),
                  extend if i==0 else window(t,.53,.75,1.,d))
    if cut:
        for i in range(8):
            a.flare(i,at+wm@[sin(i)*cut*3,cut*(3+i%3),3-i*2.7],.67*sin(cut*tau/2),(i*38,0,-18))
    return a.finish()


def reed(hero,key,t,d,bones,launch=False):
    a,pace,swing,ready,breath=base(hero,key,t,d,bones)
    u=t/d; x=tau*u
    shots=SHOTS.get(key,())
    big=key in ('r','r_loop','crit')
    if key=='r_loop':
        times=[s+j*d for j in (-1,0,1) for s in shots]
    else: times=shots
    first=shots[0] if shots else 0
    aim=ready*.88
    inhale=push=rebound=0.
    throw=coil=snap=free=veil=breakout=drop=0.
    if shots:
        if key=='r_loop': aim=1.
        else: aim=window(t,max(0,first-(.65 if big else .35)),first-.125,shots[-1]+.145,d-.025)
        inhale=sum(bump(t,s-.275,s-.0625,s+.04) for s in times)
        push=sum(bump(t,s-.075,s+.035,s+.165) for s in times)
        rebound=sum(bump(t,s+.005,s+.115,s+.29) for s in times)
        if key=='low_attack':
            a.hip[1]+=2.08*aim
            a.lean[0]+=6*aim
        if key=='q_exit':
            veil=1-S(t,.045,.4)
            breakout=bump(t,.075,.28,.55)
            a.air=1.1*breakout
        a.lean+=V([-6.3*inhale+6.4*push,-3*aim,-3*inhale+3*push])
        a.head+=V([-8.5*aim-3.25*inhale-5.4*rebound+2.2*push-(9*aim if key=='low_attack' else 0),-aim,4*aim])
        a.neck=.75*push
        a.hip+=V([-.38*inhale,.42*aim+.4*push,.45*inhale-.7*push])
        for side,s in SIDES:
            a.feet[side][0]+=s*(.62 if big else .29)*aim
    if key=='q':
        veil=window(t,0,.68,1.075,d)
        for i in range(8):
            v=window(t,.24+.037*i,.7+.026*i,1.02,1.47)
            a.flare(i,[6.9*sin(i*2.4),.25,6.3*cos(i*2.4)],v*(1+.19*(i%3)))
    elif key=='q_move':veil=.8
    if veil or breakout:
        a.hip[1]+=(0 if key=='q_move' else 3.08)*veil
        a.lean+=V([12*veil-23*breakout,11*veil,-2*veil])
        a.head[0]+=7*veil-21*breakout
    if key in ('w','w_cancel','e','e_light'):
        flask=key.startswith('w')
        free=window(u,0,.17,.64,.985)
        if flask:
            coil=window(t,.1,.35,.415,.55 if key=='w' else .85)
            if key=='w':
                throw=window(t,.405,.55,.56,1.12)
            a.lean+=V([-16*coil+11*throw,29*coil-17*throw,-8*coil+6*throw])
            a.head[0]-=13*coil
            a.hip[2]+=1.03*coil-1.32*throw
            a.open['right']=throw
        else:
            c=.525 if key=='e' else .45
            coil=window(t,.04,c-.175,c-.055,c+.04)
            snap=window(t,c-.075,c+.04,c+.16,d-.12)
            a.head[1]+=23*coil-8*snap
            a.hip[1]+=.88*snap
            a.lean+=V([-14*coil+7*snap,-18*coil+17*snap,-4*coil])
            a.open['right']=coil
    if key=='inspect':
        a.head+=V([17,12,-9])*window(u,.09,.25,.48,.71)
        a.head[1]-=26*bump(u,.55,.7,.98)
        inhale=window(u,.285,.43,.5,.675)
    if key in ('death','revive'):
        v=u if key=='death' else 1-u
        drop=S(v,.05,.31);a.open['right']=a.open['left']=drop
    a.spine()
    # Interpolate the lip end, not the centre of the tube. Its final socket
    # shares the jaw matrix with the moving head through every exhalation.
    mouth=a.H+a.h@[0,-1.36,-3.685]
    handle=a.S+[-4.46,1.1+breath*.12-.3*veil-.42*pace+.19*swing,-5.3-.14*pace-.2*veil]
    if key=='hurt': handle+=V([.4,-1.21,.2])*bump(t,0,.18,d)
    tube=V([-5.-3*breath+2*pace,-64.+swing*3,-3.])
    if key=='inspect':tube[0]-=9*inhale
    if free:
        handle=lerp(handle,a.S+[-.68,1.82,-5.53],free)
        tube=lerp(tube,V([6.,-71.,2.]),free)
    if breakout:
        handle+=V([.35,-4,-1.15])*breakout
    if a.recall:
        handle+=V([.6,-.9,-.2])*a.recall
        tube[0]-=9*a.recall
    if drop:
        handle+=V([-1.1,1.5,1])*drop
    m=rot(*lerp(tube,a.head,aim))
    p=lerp(handle,mouth,aim)
    # The two offset sockets let the hands cradle the pipe instead of
    # occupying the same volume, including at the cheek.
    left=p+m@[1.54,1.58,-5.44]
    right=p+m@[-1.48,1.58,-2.42]
    if free:
        r=a.shoulder(-1)
        target=r+[-2.36,7.25,-3.1]
        if key.startswith('w'):
            target=lerp(target,a.S+[-11.,-5.,3.35],coil)
            target=lerp(target,a.S+[-7.9,-1.65,-9.6],throw)
        else:
            target=lerp(target,a.S+[-9.65,-6.3,-4.9],coil)
            target=lerp(target,a.S+[-6.3,1.6,-5.4],snap)
        right=lerp(right,target,free)
    if drop:
        right=lerp(right,a.S+[-3.3,4.8,-5.6],drop)
        left=lerp(left,a.S+[4.05,5.35,-5.24],drop)
    lp,lm=a.arm('left',left,[1.35,1.6,.56])
    rp,rm=a.arm('right',right,[-.5-free,2.9-1.62*free,.34+.47*free])
    if launch: return (rp,I) if key=='w' else (p,m)
    a.p['weapon']=full(lm.T@m,lm.T@(p-lp),1-drop)
    swell=inhale*(.65 if big else .36)+.21*aim
    for s in ('0','2'):
        a.p['breath_sac_'+s]=full(scale=1+swell)
        a.p['reed_cheek_'+s]=full(scale=1+inhale*.66+.16*push)
    for c in times:
        q=t-c
        if 0<=q<=.325:
            origin,axis=reed(hero,key,c,d,bones,True)
            a.p['fx_dart']=full(axis,origin+axis@[0,0,-15.35-q*94],(1.4 if big else 1)*(1-S(q,.19,.325)))
            for i in range(5):
                z=i*tau/5
                a.flare(i,origin+axis@[q*12*sin(z),q*12*cos(z),-15.5-q*(18+i*3)],.18*sin(q/.325*tau/2),(90,0,0))
    if key.startswith('w'):
        in_hand=window(t,.125,.24,.55 if key=='w' else .7,.575 if key=='w' else .88)
        a.p['fx_flask']=full(rm.T,O,in_hand)
        if key=='w' and .55<=t<=1.12:
            origin,_=reed(hero,key,.55,d,bones,True)
            f=clamp((t-.55)/.5)
            end=V([-1.,-2.8,-23.])
            a.p['fx_flask_air']=full(rot(360*f,8*f,28*f),lerp(origin,end,f)-V([0,8.4*4*f*(1-f),0]),1-S(f,.94,1))
        if key=='w' and t>.99:
            f=window(t,.99,1.12,1.29,d)
            for i in range(8):
                a.flare(i,[-1+5*sin(i*2.4),0,-23+5*cos(i*2.4)],f*(1+.23*(i%3)),(0,0,23*cos(i*2.4)))
    if key in ('passive','e','e_light'):
        n=3 if key=='e_light' else 5
        stop=1.475 if key=='passive' else (.525 if n==5 else .45)
        blow=S(t,stop,stop+.37) if key!='passive' else 0.
        for i in range(n):
            v=(i-(n-1)/2)*.64
            start=(stop-.30*(4-i)-.12 if key=='passive' else .055*i)
            h=window(t,start,start+.12,stop+(.31 if not blow else .06),d if not blow else stop+.42)
            a.flare(i,[-5.5+(5+4*blow)*sin(v),-10.-(4+4*blow)*cos(v),-18+2*sin(i*2.)],.72*h,(0,0,degrees(v)))
        if n==5:
            a.p['fx_crown']=full(I,V([-5.5,-15.3-2*blow,-18]),window(t,stop-.185,stop,stop+.08,d-.05)*(1.15+.74*blow))
            if key=='e':
                for i in range(3):
                    a.flare(i+5,[-5.5+blow*12*cos(i*2.1),-12+6*blow*sin(i*2.1),-18],.6*sin(blow*tau/2))
    if drop:
        # Detached prop is a root child; invert the body fall to keep it on
        # the floor while it settles and rolls away from the body.
        pose=a.finish()
        root=pose['root']; inv=rot(*root[:3]).T
        q=drop; f=S(v,.075,.53)
        pos=lerp(p,V([-7.,-1.83,-6.4]),f)+V([-4.5*S(v,.47,.75),-1.2*bump(v,.53,.58,.66),0])
        pose['fx_dropped_reed']=full(inv@rot(-5*(1-f),-74+48*f,160*f),inv@(pos-root[3:6]),q)
        return pose
    return a.finish()


_LOOPS={h:{c['id'] for c in clips(h) if c['loop']} for h in ('stray','bogged')}


def sample(hero,key,t,duration,bones):
    if t>=duration and key in _LOOPS[hero]:t=0
    return (lance if hero=='stray' else reed)(hero,key,t,duration,bones)
