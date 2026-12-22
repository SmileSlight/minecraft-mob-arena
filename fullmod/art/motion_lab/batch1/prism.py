"""Original dual flintlock and prism blade performances for the review rigs.

Y is down, -Z is forward. IK goals use a shoulder-height plane in chest
space. Both prop tangs sit at their respective palm pivots. VFX are preview
miniatures, not the trajectories or timing source used by the server.
"""
from math import sin, cos, sqrt, radians, degrees, atan2, pi, hypot
from weapons import _bone, _block, _taper

TAU = 2 * pi
SIDES = ((-1, 'right'), (1, 'left'))
HIDE = [0, 0, 0, 0, 0, 0, .001, .001, .001]
GOLD, DARK, SUN = '#e9a33e', '#372136', '#fff2a1'
INDIGO, GLASS, ICE = '#392754', '#7bddec', '#ebfaff'


def _blade(parts):
    # Split crystal has a deep indigo bevel and an independently lit spine.
    _taper(parts, INDIGO, (0, -.9, 0), (0, 1.9, 0), .55, .78)
    _block(parts, GOLD, 0, 1.55, 0, 2.45, .31, .72)
    for sign in (-1, 1):
        _taper(parts, '#765aa9', (sign*.28, 1.68, 0), (sign*1.32, 3, 0), .44, .68)
        _taper(parts, GLASS, (sign*1.32, 3, 0), (0, 7.3, 0), .7, .05)
    _taper(parts, ICE, (0, 1.6, 0), (0, 6.55, 0), .84, .04)
    _block(parts, '#bc77ee', 0, 2.08, -.46, .67, .72, .16)


def _gun(b, side, sign):
    main = 'weapon' if sign < 0 else 'sun_left'
    p = _bone(b, main, side+'_hand')
    _taper(p, '#6a301e', (0, .52, 1.74), (0, .22, -1.54), .86, 1.1)
    _block(p, GOLD, 0, .65, 1.68, 1.09, .72, .32)
    _taper(p, '#a34d26', (0, .05, -1.82), (0, 4.7, -1.92), 1.58, 1.09)
    _block(p, DARK, 0, 3.93, -2.31, 1.35, 7.24, 1.3)
    _block(p, '#715674', 0, 3.55, -2.95, .78, 6.4, .21)
    for yy, width in ((.18, .48), (1.45, .32), (4.45, .43), (6.92, .28), (7.42, .47)):
        _block(p, GOLD, 0, yy, -2.28, 1.63, width, 1.61)
    _block(p, DARK, 0, 7.68, -2.28, 1.1, .09, 1.1)
    _block(p, '#f56326', 0, 7.74, -2.28, .72, .08, .72)
    _block(p, SUN, .7*sign, 3, -2.3, .12, 4.87, .27)
    _block(p, '#fd8d2c', .79*sign, .62, -2.1, .2, .92, .94)
    _block(p, SUN, .92*sign, .62, -2.1, .12, .45, .46)
    _taper(p, GOLD, (0, 1.56, -.08), (0, 2.32, -.41), .26, .21)
    _taper(p, GOLD, (0, 2.32, -.41), (0, 2.14, -1.57), .21, .26)
    p = _bone(b, 'hammer_'+side, main, (sign*.42, -.19, -2.57))
    _taper(p, '#b97435', (0, 0, 0), (0, -.53, -1.1), .37, .47)
    _block(p, '#dddadc', 0, -.25, -1.06, .55, .88, .38)
    p = _bone(b, 'fx_flash_'+side, main, (0, 7.79, -2.28))
    _taper(p, '#ff7529', (0, 0, 0), (0, 1.9, 0), .85, 2.3)
    _taper(p, SUN, (0, 1.84, 0), (0, 6, 0), 2.35, .04)
    for axis in (-1, 1):
        _taper(p, GOLD, (0, 1, 0), (axis*2, 3, 0), .46, .03)
        _taper(p, '#ffdc68', (0, 1, 0), (0, 3.6, axis*1.6), .46, .04)
    p = _bone(b, 'fx_vent_'+side, main, (0, 7.8, -2.28))
    for i in range(4):
        _taper(p, ('#ffbc56', '#ff7844', '#e29764', '#ba8969')[i],
               (.43*cos(i*2), i+1, -i*.63), (.8*sin(i*2), i+2, -i*.7-.4), .48, .11)


def _prism(b):
    _blade(_bone(b, 'weapon', 'right_hand'))
    _blade(_bone(b, 'fx_flight', 'root'))
    for i in range(4):
        _blade(_bone(b, 'fx_thread_'+str(i), 'root'))
    for s, n in SIDES:
        # An articulated split hem continues the two existing embroidered cape panels.
        p = _bone(b, 'hem_'+n, 'ornament_'+n, (0, 12.3, .42))
        _block(p, '#241b45', 0, 1.95, 0, 3.78, 4.5, .52)
        _block(p, '#765694', 1.62*s, 1.93, .27, .45, 4.3, .28)
        _taper(p, '#34275b', (-s*.11, 4.12, 0), (s*1.31, 6.22, 0), 1.15, .09)
        _block(p, GLASS, 0, 3.72, .32, 2.77, .38, .17)
        p = _bone(b, 'fx_echo_'+n, 'root')
        _block(p, '#54407866', 0, -23.3, 0, 8, 8.9, 7)
        _block(p, '#43678f66', 0, -14.25, .6, 7.7, 9.6, 5)
        _block(p, '#9aebf3ad', 0, -23, -3.56, 5.8, .64, .18)
        for k in (-1, 1):
            _taper(p, '#6591ba88', (k*1.9, -12, .8), (k*4, -2, 4), 3.8, .25)
            _taper(p, '#87dafcaa', (k*4, -18.4, 0), (k*6, -11, -3), 2.7, .24)
    p = _bone(b, 'fx_sentinel', 'root')
    for s in (-1, 1):
        _taper(p, GLASS, (s*2.5, 0, 0), (0, -3.2, 0), .63, .28)
        _taper(p, GLASS, (s*2.5, 0, 0), (0, 3.2, 0), .63, .28)
        _taper(p, '#9885df', (s*1, 0, 0), (s*4.5, -1.6, 0), .91, .09)
    _block(p, '#2b386c', 0, 0, 0, 2.5, 2.45, 1.05)
    _block(p, ICE, 0, 0, -.61, 1.87, 1.48, .31)
    _block(p, INDIGO, 0, 0, -.84, .55, 1.13, .18)
    p = _bone(b, 'fx_box', 'root')
    _block(p, '#191631', 0, 0, 0, 6.4, 5.5, 5)
    for s, n in SIDES:
        _block(p, '#ab77d0', s*2.79, 0, 0, .52, 5.81, 5.32)
        _block(p, '#6989cd', 0, s*2.31, 0, 6.73, .48, 5.35)
        _block(p, GLASS, s*1.86, 0, -2.56, .18, 4.2, .18)
        _taper(p, GOLD, (s*1.45, 0, -2.63), (0, -1.55, -2.63), .31, .31)
        _taper(p, GOLD, (s*1.45, 0, -2.63), (0, 1.55, -2.63), .31, .31)
        lid = _bone(b, 'lid_'+n, 'fx_box', (3.2*s, -2.78, 0))
        _block(lid, '#69499a', -s*1.6, 0, 0, 3.2, .47, 5.48)
        _block(lid, GOLD, -s*3.06, -.13, 0, .28, .57, 5.58)
    _block(p, ICE, 0, 0, -2.73, .87, .87, .22)
    p = _bone(b, 'fx_wisp', 'root')
    _block(p, ICE, 0, -1.83, 0, 2.5, 2.5, 2.5)
    _taper(p, GLASS, (0, -.64, 0), (0, 2.72, 0), 1.81, .21)


def equip(hero, bones):
    remove = {'quiver', 'weapon'}
    for n, rec in tuple(bones.items()):
        if n in remove or rec['parent'] in remove:
            remove.add(n)
            del bones[n]
    for s, side in SIDES:
        bones[side+'_arm']['offset'][0] = 6.38*s
        # The wide fixed cuff used by the bow kit must taper before
        # the wrist flexion crease for the flintlocks and sleight of hand.
        for box in bones[side+'_forearm']['boxes']:
            for v in box['v']:
                w=max(0,(v[1]-1.9)/2.15)
                v[0]*=1-.19*w
                v[2]*=1-.19*w
                v[1]-=.51*w
        # Open the three wrapped fingers independently of the cuff.
        hand = bones[side+'_hand']['boxes']
        digit = _bone(bones, 'grip_'+side, side+'_hand', (0, -.5, -1.19))
        for part in hand[4:7]:
            for v in part['v']:
                v[1] += .5
                v[2] += 1.19
            digit.append(part)
        del hand[4:7]
    if hero == 'parched':
        # Tuck the edges of the headdress just above the brass pauldron.
        for trim in bones['head']['boxes']:
            if max(abs(v[0]) for v in trim['v']) > 3 and max(v[1] for v in trim['v']) > 0:
                for v in trim['v']:
                    if v[1] > 0: v[1] -= .76
        for s, side in SIDES:
            _gun(bones, side, s)
        p = _bone(bones, 'fx_slug', 'root')
        _taper(p, '#f47523', (0, 0, 5.2), (0, 0, 0), .06, .82)
        _block(p, SUN, 0, 0, 0, 1, 1, 1)
        p = _bone(bones, 'fx_rain', 'root')
        for i in range(7):
            x,z=7*cos(i*2.6),5*sin(i*2.6)
            _taper(p, GOLD, (x, -i-5, z), (x, -i, z), .09, .64)
            _block(p, SUN, x, -i, z, .84, .82, .83)
    else:
        _prism(bones)


def clips(hero):
    gun = hero == 'parched'
    result = []

    def put(key, name, group, length, cue, skill='', marks=(), loop=False, contact=None):
        result.append(dict(id=key, name=name, group=group, duration=length,
                           contact=marks[0][0] if contact is None and marks else -1 if contact is None else contact,
                           cue=cue, skill=skill, marks=list(marks), loop=loop))

    put('idle', '沙海守望' if gun else '袖中藏刃', '待机', 3.6 if gun else 4,
        '重心压右腿，双铳一高一低，胸腔与围巾错拍。' if gun else '兜帽侧向观众，右手捻刃轻转，左臂收在斗篷侧。', loop=True)
    put('move', '扬沙疾行' if gun else '追光滑行', '移动', .85 if gun else .9,
        '两铳跟随反侧步伐，枪管避开膝部。' if gun else '手臂微张贴地前滑，衣摆先抬后落。', loop=True)
    if gun:
        put('attack','右铳点射','普攻',.8,'右肩送出，燧石落下时枪口平直；左铳守在身侧。','attack',((.2,'右铳击发'),(.275,'后座峰值'),(.55,'压枪')))
        put('q','跳弹烈阳铳','技能',1.125,'侧腰蓄力，甩出右铳。弹丸首击停顿后折向后排，演示距离缩短。','q',((.25,'火石点燃'),(.45,'首击'),(.625,'跳弹抵达')))
        put('w','热浪踏沙步','技能',1,'从起步甩开双铳排热，头颈上提，接昂首大步。','w',((.15,'甩铳排热'),(.5,'踏步加速')))
        put('e','炙砂霰弹雨','技能',1.35,'两枪举至四十五度朝天连鸣，落砂缩演首轮，随后回腕。','e',((.3,'右铳朝天'),(.4,'左铳朝天'),(.875,'砂雨落点')))
        marks=[(round((.2+2.55*i/9)*40)/40,('右' if i%2==0 else '左')+'铳·第'+str(i+1)+'波') for i in range(10)]
        put('r','赤日焦土乱射','技能',3.55,'引导含起手共2.8秒。身体扎根，两枪轮流扫过扇区，十波后甩烟。','r',marks+[(3.175,'转铳收势')])
    else:
        put('attack','捻刃侧投','普攻',.925,'屈腕扣刃，开指后向右轻跃。实战按方向键滑出1.85格，演示压缩位移。','attack',((.2,'飞刃离掌'),(.35,'腾身'),(.525,'落脚')))
        put('q','穿心幻棱镖','技能',1.25,'合掌拉出长棱，腰肩带动贯掷，左跃接住重心。实战滑步1.85格，演示压缩位移。','q',((.125,'双掌凝刃'),(.325,'贯掷'),(.5,'幻步后摆'),(.725,'穿透转移')),contact=.325)
        put('w','镜灵哨兵','技能',2.25,'左袖上扬，镜灵离手转身巡查。巡查时长1.8秒，飞行距离缩示。','w',((.25,'镜灵离袖'),(1.15,'侦测'),(2.05,'巡查结束')))
        put('e','万刃撕裂','技能',1.2,'双臂张开带动斗篷，交叉攥紧时同步扯出四方飞刃。','e',((.2,'张袖'),(.425,'回扯'),(.5,'握拳顿住')),contact=.425)
        put('r','魔术黑箱 · 同契掷影','技能',2.225,'双臂开幕，光影代表友军。封箱保护0.9秒，投出后0.45秒落地，抛物线缩示。','r',((.35,'吸入同契'),(.625,'合盖'),(1.25,'抛箱'),(1.7,'落地冲击')))
    put('guard','对峙 · 轮换准星' if gun else '战斗 · 浮棱','待机',2.2,
        '放低重心，两侧手肘轮换探出。' if gun else '掌心上方飞刃翻转，兜帽始终追踪前方。',loop=True)
    put('flourish','燧石检视' if gun else '镜中戏法','个性',2.65,
        '侧眼查验燧石，单手外侧转铳，拇指扣回。' if gun else '从右手掷起飞刃，空中旋过一圈，左掌托起再送回右手。')
    put('walk','负伤慢行' if gun else '拖袍缓行','移动',1.35,'减速档。缩短步幅，重量从脚跟移向脚尖。',loop=True)
    put('sprint','踏沙昂首' if gun else '逐镜疾驰','移动',.65 if gun else .7,
        '热浪加速，昂首挺胸，双铳交错向外摆。' if gun else '高速档。身体前倾，袍角随大幅步伐向后翻卷。',loop=True)
    put('strafe','横步架枪' if gun else '横移护刃','移动',1.1,'先开侧脚再并步，上体维持对敌姿势。', loop=True)
    put('turn','回身警戒','移动',1.225,'头颈先行，转胯换脚后武器跟进，再回正。')
    put('walk_attack','急停短射' if gun else '踏步掷刃','普攻',1.475,'收脚制动，重心稳定后才出手，观察脚底和上肢时差。','attack',((.5,'制动'),(.775,'出手')),contact=.775)
    put('alt','左铳接射' if gun else '反腕低投','普攻',.85,'左肩送出，右手收回侧翼。' if gun else '向外侧压低腕部，抄起下路飞刃，站立不滑步。','attack',((.225,'接射' if gun else '反掷'),))
    put('critical','双焰重击' if gun else '棱面暴击','普攻',1.075,'低位双铳齐发，双肩共同承受后座。' if gun else '大幅拧腰过肩发力，刃尖与目光同向。','attack',((.3,'暴击'),))
    if gun:
        put('passive','炙阳换靶','被动',1.525,'目光先换靶，双臂错层交叉齐鸣，再向外转铳散烟。','passive',((.25,'换靶'),(.5,'交叉齐发'),(1.05,'退烟')),contact=.5)
        put('duet','左右连点','普攻',1.575,'左右两次相邻普攻，胸腰反向轮转，另一只手预备。','attack',((.225,'右击发'),(.875,'左击发')))
        put('r_cancel','赤日 · 移动中断','技能',1.75,'前三波后侧向撤步，后续枪火熄止，护住胸前。','r',((.2,'第1波'),(.475,'第2波'),(.775,'第3波'),(.925,'中断')))
    else:
        put('passive','幻步滑行 · 镜契','被动',1.225,'出手瞬间向左蹬地，斗篷和镜影留在后方。实战1.85格，演示压缩位移。','passive',((.25,'甩刃'),(.425,'镜影'),(.6,'缓冲')))
        put('stationary','定点抛刃','普攻',.775,'无方向输入时双脚保持在原位，收腕再凝刃。','attack',((.175,'平掷'),))
        put('r_solo','魔术黑箱 · 幻影箱','技能',1.425,'附近无队友，手势合拢直接抛出幻影，无吸入停顿。','r',((.4,'抛出幻影'),(.85,'落地冲击')))
    put('hurt','侧肩受击','状态',.725,'单肩受力，胸腔回缩，脚底不被推离地面。',marks=((.125,'受力'),))
    put('stun','眩晕失衡','状态',1.65,'膝盖松弛，低头晃动，双手卸力下垂。',loop=True)
    put('death','双铳坠沙' if gun else '碎镜谢幕','状态',1.95,
        '后退两步，双铳先后离掌落地，背部着地。' if gun else '飞刃碎散，镜影剥离，长袍与兜帽落地。',
        marks=((.55,'松手'),(1.45,'倒地')))
    put('revive','余烬复燃' if gun else '镜相重聚','状态',1.85,'从阵亡末帧起身，恢复握持，最后抬眼。',marks=((1.475,'站稳'),))
    put('recall','暮色归鞘' if gun else '魔术终场','回城',3.8,
        '交替吹散余烟，两手外旋落回腰侧，压缩回城演示。' if gun else '行礼，双袖拉幕，棱刃收拢化作镜门，压缩回城演示。',marks=((2.925,'回城'),))
    return result


# Column-vector transforms. The elbow plane is spun from a bend hint; the
# wrist cancels the final forearm rotation so shots stay aligned in a sweep.
X,Y,Z=(1.,0.,0.),(0.,1.,0.),(0.,0.,1.)
I=(X,Y,Z)
O=(0.,0.,0.)

def _add(a,b): return tuple(x+y for x,y in zip(a,b))
def _sub(a,b): return tuple(x-y for x,y in zip(a,b))
def _mul(a,k): return tuple(x*k for x in a)
def _dot(a,b): return sum(x*y for x,y in zip(a,b))
def _cross(a,b): return (a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0])
def _norm(a): return sqrt(_dot(a,a))
def _unit(a): return _mul(a,1/max(1e-8,_norm(a)))
def _inv(r): return tuple(zip(*r))
def _rot(r,a): return tuple(x*a[0]+y*a[1]+z*a[2] for x,y,z in zip(*r))
def _mm(a,b): return tuple(_rot(a,col) for col in b)
def _mat(x=0,y=0,z=0):
    a,b,c=map(radians,(x,y,z))
    u,v,w=sin(a),sin(b),sin(c)
    i,j,k=cos(a),cos(b),cos(c)
    return ((k*j,w*j,-v),(k*v*u-w*i,w*v*u+k*i,j*u),(k*v*i+w*u,w*v*i-k*u,j*i))

def _angles(m):
    n=hypot(m[0][0],m[0][1])
    if n<1e-7:
        return [degrees(atan2(-m[2][1],m[1][1])), 90 if m[0][2]<0 else -90, 0]
    return [degrees(atan2(m[1][2],m[2][2])),degrees(atan2(-m[0][2],n)),degrees(atan2(m[0][1],m[0][0]))]

def _lerp(a,b,k): return tuple(x+(y-x)*k for x,y in zip(a,b))
def _clamp(x): return min(1,max(0,x))
def _s(t,start,end):
    x = _clamp((t-start)/(end-start))
    return x*x*(3-2*x)

def _hold(t,start,peak,stop,end):
    return _s(t,start,peak)*(1-_s(t,stop,end))

def _pulse(t,start,peak,end):
    return _hold(t,start,peak,peak,end)

def _pose(rotation=O, offset=O, scale=1):
    size = (scale,scale,scale) if isinstance(scale,(int,float)) else scale
    return [*rotation,*offset,*[max(.001,v) for v in size]]

def _chain(delta,pole,l1,l2,leg=False):
    # Law of cosines preserves both segment lengths even at the end of a reach.
    axis=_unit(delta)
    d=max(abs(l1-l2)+.001,min(_norm(delta),l1+l2-.001))
    distance=(d*d+l1*l1-l2*l2)/(2*d)
    bend=_unit(_sub(pole,_mul(axis,_dot(axis,pole))))
    elbow=_add(_mul(axis,distance),_mul(bend,sqrt(max(0,l1*l1-distance*distance))))
    end=_mul(axis,d)
    x=_unit(_cross(axis,bend))
    if leg: x=_mul(x,-1)
    up=_unit(elbow)
    low=_unit(_sub(end,elbow))
    return (x,up,_cross(x,up)),(x,low,_cross(x,low)),end


class _Actor:
    def __init__(self,hero, bones):
        self.gun=hero=='parched'
        self.b=bones
        self.p={n:HIDE[:] for n in bones if n.startswith('fx_')}
        self.root=[0.,0.,0.,0.,0.,0.]
        self.hip=[0., -4. if self.gun else 10.,0.,0., .89,0.]
        self.chest=[-2., -4. if self.gun else 12.,0.]
        self.head=[-2.,0.,0.]
        self.arm={-1:(-7.6,6,-5.1,-31,-13,-10),1:(7.5,7.7,-4.45,-43,14,14)} if self.gun else {
            -1:(-7.9,3.2,-6.8,-3,-27,24),1:(8.73,8.34,.73,-58,22,38)}
        self.foot={-1:(-3.22,1.18,0,-6,0),1:(3.3,-1.22,0,7,0)}
        self.hand={}
        self.spin={-1:0,1:0}
        self.twirl={-1:0,1:0}
        self.open={-1:0,1:0}
        self.size=(1,1,1)
        self.cloak=0.
        self.drift=0.
        self.flare=0.
        self.capePhase=0.
        self.bodyScale=1.
        self.drop=0.
        self.launch=None

    def aim(self,sign,target,k): self.arm[sign]=_lerp(self.arm[sign],target,k)
    def step(self,sign,target,k): self.foot[sign]=_lerp(self.foot[sign],target,k)
    def torso(self,lean,yaw,tilt,k):
        self.chest=list(_lerp(self.chest,(lean,yaw,tilt),k))

    def solve(self):
        p=self.p
        p['root']=list(self.root)
        p['hips']=_pose(self.hip[:3],self.hip[3:],self.bodyScale)
        p['chest']=list(self.chest)
        hr=_mat(*self.hip[:3])
        cr=_mm(hr,_mat(*self.chest))
        p['head']=_angles(_mm(_inv(cr),_mat(*self.head)))
        base=_add((0,-12,0),self.hip[3:])
        pivot=_add(base,_rot(hr,(0,-2,0)))
        for s,n in SIDES:
            x,z,lift,yaw,pitch=self.foot[s]
            foot=(x,-2-lift,z)
            root=self.b[n+'_leg']['offset']
            delta=_sub(_rot(_inv(hr),_sub(foot,base)),root)
            top,low,end=_chain(delta,(.16*s,.1,-1),6,4,True)
            p[n+'_leg']=_angles(top)
            p[n+'_shin']=_angles(_mm(_inv(top),low))
            p[n+'_foot']=_angles(_mm(_inv(_mm(hr,low)),_mat(pitch,yaw)))
            x,y,z,pitch,yaw,roll=self.arm[s]
            armroot=self.b[n+'_arm']['offset']
            delta=_sub((x,y-8,z),armroot)
            top,low,end=_chain(delta,(s*.87,.48,1),5.75,4.8)
            p[n+'_arm']=_angles(top)
            p[n+'_forearm']=_angles(_mm(_inv(top),low))
            # Y points down the bore, with roll about Y rather than around the global Z axis.
            palm=_mm(_mat(-90-pitch,-yaw,0),_mat(0,roll))
            if self.twirl[s]:
                # Align the index-finger pivot to the forearm. The muzzle now
                # circles outside the cuff rather than sawing through it.
                axis=_unit(_lerp(palm[0],_mul(_rot(cr,low[1]),-s),self.twirl[s]))
                bore=_unit(_cross(palm[2],axis))
                palm=(axis,bore,_cross(axis,bore))
            p[n+'_hand']=_angles(_mm(_inv(_mm(cr,low)),palm))
            p['grip_'+n]=[-32*self.open[s],0,-6*s*self.open[s]]
            center=_add(pivot,_rot(cr,_add(armroot,end)))
            self.hand[s]=(center,palm)
            if self.gun:
                p['weapon' if s<0 else 'sun_left']=[self.spin[s],0,0]
                p['scarf_0_'+str(s)]=[self.cloak*.6+4*sin(self.capePhase+s),self.drift, -s*self.flare*.52]
            else:
                swing=5*sin(self.capePhase+s*.5)
                p['ornament_'+n]=[self.cloak+swing,self.drift*.36,-s*self.flare+self.drift]
                p['hem_'+n]=[.46*self.cloak+5*sin(self.capePhase-.65+s*.27),self.drift*.6,-s*self.flare*.2+self.drift*.45]
        if not self.gun:
            p['weapon']=_pose((self.spin[-1],0,0),O,self.size)
        return p


def _stride(a, kind, t, weight=1):
    slow=kind=='walk'
    fast=kind=='sprint'
    side=kind=='strafe'
    phase=t*TAU
    wave=sin(phase)
    pace= .57 if slow else 1.24 if fast else 1
    drop=.76 if slow else 1.62 if fast else 1.21
    bounce=cos(2*phase)
    a.hip[3]+=(.5 if a.gun else .68)*weight*wave
    a.hip[4]+=weight*(drop-.89-.48*pace*bounce)
    a.hip[1]+=weight*(5*wave*pace-(0 if a.gun else 5))
    a.torso((1 if a.gun else 13) if fast else 9 if slow else 6, -10*wave*pace, -3*wave, weight)
    a.head[0]+=weight*(4 if slow else -6 if fast and a.gun else 2)
    a.cloak+=weight*pace*(12 if a.gun else 19)
    a.capePhase=2*phase
    for s,n in SIDES:
        swing=wave*s
        z=3.6*pace*swing
        up=max(0,s*cos(phase))
        # Positive Z is backward. Lift only on the forward travelling half-step.
        lift=max(0,-s*cos(phase))**1.6
        a.step(s, (s*(3.18+1.35*wave) if side else s*2.81,
                   s*1.25 if side else z, lift*(1.4 if side else 2.4*pace),s*5,
                   16*lift-8*up*abs(swing)),weight)
        if a.gun:
            a.aim(s,(s*(7.62+abs(wave)*.55),7-1.1*swing,-2.75-4.3*swing*pace,
                     -33+17*swing, s*(16+9*wave),14*s),weight)
        else:
            a.aim(s,(s*(8.48+pace*1.05),6.8-1.2*swing,-1.85-4*swing,
                     -18+18*swing,s*34, s*48),weight)


def _common(a,key,t,d):
    z=t/d
    ph=z*TAU
    gun=a.gun
    if key=='idle':
        breath=sin(ph)
        a.hip[4]+=.24*breath
        a.chest[0]+=1.66*breath
        a.head[1]=6*sin(ph*2) if gun else -8-5*breath
        a.head[0]+=1.6*sin(ph-.53)
        a.capePhase=ph
        for s,n in SIDES:
            x,y,k,u,v,w=a.arm[s]
            a.arm[s]=x,y+.34*sin(ph+s*.6),k,u+4*breath,v+3*breath,w+5*sin(ph+s)
    elif key in ('move','sprint','walk','strafe'):
        _stride(a,key,z)
    elif key=='guard':
        a.hip[4]+=.84+.17*sin(ph*2)
        a.torso(6,-12*sin(ph),-2*cos(ph),1)
        a.head[1]=7*sin(ph)
        for s,n in SIDES:
            a.aim(s,(s*6.9,1.4+s*1.1*cos(ph),-7.7+s*1.3*sin(ph),
                     -5+7*s*sin(ph),s*8,s*18),1)
        if not gun:
            a.open[-1]=1
            a.arm[-1]=(-7,3,-6,-1,-15,28)
            a.size=(.001,)*3
            a.p['fx_flight']=_pose((-90,0,360*z),(-6,-21+.52*sin(ph*2),-10),.8)
    elif key=='turn':
        bend=_hold(z,.04,.43,.59,.99)
        a.root[1]=74*bend
        a.hip[4]+=.8*abs(sin(ph))
        a.chest[1]-=12*sin(ph)
        a.head[1]=27*sin(ph)
        for s,n in SIDES:
            lift=_pulse(z,.06,.24,.48) if s<0 else _pulse(z,.48,.7,.98)
            a.step(s,(s*3,1.1*s,2.1*lift,10*s,4*lift),1)
            a.aim(s,(s*7,4,-6.5,-16,7*s,15*s),bend)
        a.drift=18*sin(ph)
    elif key=='walk_attack':
        _stride(a,'move',z*1.58,1-_s(t,.3,.585))
    elif key in ('hurt','stun'):
        k=1 if key=='stun' else _pulse(t,0,.125,.65)
        tilt=sin(ph)*7 if key=='stun' else -9
        a.hip[4]+=1.84*k
        a.hip[3]+=.88*k*tilt/9
        a.torso(17 if key=='stun' else -15,13,tilt,k)
        a.head[0]+=k*(23+7*cos(ph*2) if key=='stun' else -21)
        a.head[2]+=k*tilt
        for s,n in SIDES:
            a.aim(s,(7.55*s,9.25,-.8,-64+s*tilt,15*s,s*15),k)
        a.cloak+=8*k
    elif key in ('death','revive'):
        f=z if key=='death' else 1-z
        fall=_s(f,.32,.76)
        stagger=sin(4*pi*min(f/.47,1))
        a.root=[-89*fall,0,0,0,-4.5*fall,3.4*_s(f,0,.48)-12*fall]
        a.hip[4]+=_pulse(f,.16,.41,.82)*2.65
        a.torso(0,0,0,_s(f,.1,.72))
        a.head=[-14*_pulse(f,.15,.33,.64),10*fall,9*fall]
        a.hip[1]*=1-fall
        for s,n in SIDES:
            a.step(s,(s*3.6,1.5*s*stagger,1.95*max(0,s*stagger),20*s,0),_s(f,0,.14))
            a.aim(s,(s*12.5,6,-.35,-53,s*26,s*40),_s(f,.15,.72))
            a.open[s]=_s(f,.27+s*.04,.39+s*.04)
        a.drop=f
        a.cloak=-10*fall
        if not gun:
            a.size=(max(.001,1-_s(f,.2,.37)),)*3
            a.bodyScale=1-.83*_s(f,.55,.91)
            a.root[4]=-4.5*fall*a.bodyScale
            a.root[5]=3.4*_s(f,0,.48)-12*fall*a.bodyScale
    if key in ('death','revive'): a.capePhase=TAU*abs(a.drop)
    elif key not in ('move','walk','strafe','sprint','idle'): a.capePhase+=ph


def _flint(a,key,t,d):
    z=t/d
    shots=[]
    if key in ('attack','walk_attack','alt','q','critical','duet','passive'):
        shots={'attack':[(.2,-1)],'walk_attack':[(.775,-1)],'alt':[(.225,1)],
               'q':[(.25,-1)],'critical':[(.3,-1),(.3,1)],
               'duet':[(.225,-1),(.875,1)],'passive':[(.5,-1),(.5,1)]}[key]
        first=shots[0][0]
        double=key in ('critical','passive')
        for fire,s in shots:
            raise_arm=_hold(t,fire-.22,fire-.015,fire+.075,fire+.49)
            brace=_hold(t,fire-.24,fire-.04,fire+.075,fire+.41)
            if not double:
                a.torso(3,s*(26 if key=='q' else 14),-4*s,brace)
                a.hip[1]-=6*s*brace
                a.aim(-s,(-s*8.3,6.7,-1.8,-24,-s*29,-s*27),brace)
            goal=(s*5.75, 1 if double else .69, -10.18,0,0,-s*(19 if key=='q' else 6))
            if key=='passive':
                # One grip is higher and further forward so the barrels clear one another.
                goal=(-s*.19, .89-s*3.08, -8.06, 0, -s*9, -s*13)
            a.aim(s,goal,raise_arm if key!='passive' else _hold(t,.23,.48,.54,.73))
        if double:
            k=_hold(t,first-.33,first-.04,first+.11,first+.49)
            a.torso(-5,0,0,k)
            a.hip[4]+=k*1.36
        if key=='passive':
            a.head[1]=-25*_pulse(t,0,.2,.46)
            for s,n in SIDES:
                a.aim(s,(s*11.5,4.1,-5.85,-9,18*s,20*s),_hold(t,.64,.84,1.24,d))
                a.twirl[s]=_hold(t,.66,.812,1.275,1.48)
                a.spin[s]=360*(_s(t,.815,1.275)-int(t>=1.275))
                a.open[s]=.55*_hold(t,.815,.925,1.15,1.27)
        elif key=='q':
            a.hip[4]+=.86*_pulse(t,.04,.225,.73)
            a.head[1]=14*_pulse(t,.33,.56,.92)
            if .25<=t<=.625:
                start=_clamp((t-.25)/.2)
                jump=_s(t,.45,.625)
                a.launch=('fx_slug',.25,-1,(0,7.75,-2.28))
                a.p['fx_slug']=_pose((-8*jump,-32*jump,0),(7*jump,2*start,-8*start-6*jump))
    elif key=='e':
        shots=[(.3,-1),(.4,1)]
        k=_hold(t,0,.285,.51,1.11)
        a.torso(-12,0,0,k)
        a.head[0]-=31*k
        a.hip[4]+=.73*k
        for s,n in SIDES:
            a.aim(s,(s*7.8,-3.78,-8.7,45,s*7,s*9),
                  _hold(t,.03+.04*s,.295+.02*s,.55+.04*s,1.14))
        if .56<t<1.19:
            f=_s(t,.56,1.105)
            a.p['fx_rain']=_pose((0,5,0),(0,-34+32*f,-14),_hold(t,.56,.68,1.035,1.19))
    elif key=='w':
        _stride(a,'sprint',z*1.18,_hold(z,.05,.31,.66,1))
        k=_hold(t,0,.15,.27,.53)
        a.torso(-9,0,0,k)
        a.head[0]-=10*k
        for s,n in SIDES:
            a.aim(s,(13.35*s,2,-3.1,-17,65*s,58*s),k)
            a.p['fx_vent_'+n]=_pose((0,0,0),O,1.3*_hold(t,.125,.225,.39,.64))
    elif key in ('r','r_cancel'):
        cancelled=key=='r_cancel'
        end=.925 if cancelled else 2.8
        shots=[(round((.2+2.55*i/9)*40)/40, (-1,1)[i%2]) for i in range(3 if cancelled else 10)]
        k=_hold(t,0,.196,end,end+.45)
        sweep=sin((t-.2)*TAU/.98-.67)
        a.torso(-9,-5*sweep,1.8*cos(t*TAU/.98),k)
        a.hip[4]+=k*(1.44+.12*cos((t-.2)*TAU/.283))
        a.head[1]=-11*k*sweep
        a.cloak+=12*k
        for s,n in SIDES:
            a.aim(s,(s*5.5+1.44*sweep,.71,-9.92,0,15*sweep+3*s,12*s),k)
            a.step(s,(s*4.52,-s*1.15,1.64*_pulse(t,0,.085,.18) if s>0 else 0,14*s,0),k)
            if cancelled:
                away=_hold(t,.93,1.25,1.37,d)
                a.aim(s,(s*7.32,4.13,-5.81,20,s*14,26*s),away)
                a.step(s,(s*3.65,s*2.5,1.86*_pulse(t,.95,1.15,1.32),-13,0),away)
                a.hip[3]+=away*1.27
                a.head[1]+=away*6
            else:
                f=_hold(t,2.85,3,3.29,d)
                a.aim(s,(s*12,4.1,-5.67,-12,23*s,15*s),f)
                a.twirl[s]=_hold(t,2.84,3,3.38,3.55)
                a.spin[s]=360*(_s(t,3,3.38)-int(t>=3.38))
                a.p['fx_vent_'+n]=_pose(O,O,_hold(t,2.81,2.94,3.05,3.3))
    elif key in ('flourish','recall'):
        for s,n in SIDES:
            if s>0 and key=='flourish': continue
            delay=.94 if s>0 else 0
            x=t-delay
            hold=_hold(x,0,.43,.85,1.33)
            raise_arm=_hold(x,.88,1.32,1.9,2.32)
            a.torso(4,s*13,4*s,hold)
            a.head[0]+=14*hold
            a.head[1]-=s*35*hold
            a.aim(s,(s*5.7,1.26,-7.7,31,s*17,56*s),hold)
            a.aim(s,(s*12.3,2,-4.92,-12,s*21,9*s),raise_arm)
            a.twirl[s]=_hold(x,.98,1.25,1.86,2.13)
            a.spin[s]=360*(_s(x,1.25,1.86)-int(x>=1.86))
            a.p['hammer_'+n]=[31*_hold(x,.28,.56,.7,.84),0,0]
            if key=='recall':
                a.p['fx_vent_'+n]=_pose(O,O,_pulse(x,.45,.77,1.19))
                a.aim(s,(s*7.03,8.44,-1.12,-71,s*17,22*s),_hold(t,2.61,3,3.27,d))
        if key=='recall':
            a.hip[4]+=2.5*_pulse(t,2.54,3.05,d)
            a.head[0]+=20*_pulse(t,2.65,3.26,d)
    for fire,s in shots:
        n='left' if s>0 else 'right'
        elapsed=t-fire
        if -.095<elapsed<.38:
            recoil=_pulse(elapsed,0,.073,.3 if key=='r' else .365)
            impulse=_pulse(elapsed,0,.07,.19)
            x,y,depth,angle,pan,roll=a.arm[s]
            a.arm[s]=x,y-recoil*.72,depth+1.15*impulse,angle+recoil*(31 if key=='q' else 14),pan,roll+s*5*recoil
            a.chest[0]-=2.1*impulse
            a.chest[1]-=s*3.7*impulse
            a.head[0]-=1.6*recoil
            a.p['hammer_'+n]=[28*_hold(elapsed,-.095,-.045,-.02,0)-18*_pulse(elapsed,-.022,0,.088),0,0]
            if 0<=elapsed<.115:
                size=1-.94*_s(elapsed,.024,.115)
                a.p['fx_flash_'+n]=_pose((0,elapsed*640,0),O,(size,size*(1.32 if key=='q' else 1),size))
            if .064<elapsed<.335:
                a.p['fx_vent_'+n]=_pose(O,(0,2*elapsed,-6*elapsed),_pulse(elapsed,.064,.14,.335))


def _echoes(a,t,start,side,fromx=0):
    for i,(_,name) in enumerate(SIDES):
        u=_clamp((t-start-.065*i)/.365)
        if 0<u<1:
            fade=_hold(u,0,.11,.5,1)
            a.p['fx_echo_'+name]=_pose((4,15*side,side*8),(fromx-side*(2+3*i+3*u),-1,1+i),
                                            (.69*fade,.9*sqrt(fade),.7*fade))


def _prismatic(a,key,t,d):
    z=t/d
    if key in ('attack','q','stationary','passive','critical','walk_attack','alt'):
        fire={'attack':.2,'q':.325,'stationary':.175,'passive':.25,'critical':.3,'walk_attack':.775,'alt':.225}[key]
        charge=_pulse(t,fire-.32 if key=='q' else fire-.195,fire-.109,fire)
        thrust=_hold(t,fire-.145,fire,fire+.056,fire+.4)
        finish=_pulse(t,fire+.02,fire+.18,fire+.48)
        long=key=='q'
        high=key=='critical'
        low=key=='alt'
        a.torso(-8,32,-6,charge)
        a.torso(10,-23 if long else -14,7,thrust)
        a.hip[1]+=9*charge-14*thrust
        a.hip[4]+=.97*charge+.52*finish
        a.aim(-1,(-10.86,5 if low else -1.7,-3.3,6,-39,-44),charge)
        a.aim(1,(10.13,5.61,-3.2,-13,39,53),charge)
        if long:
            meet=_hold(t,0,.125,.17,.268)
            a.aim(-1,(-1.89,2.1,-7.43,0,-5,70),meet)
            a.aim(1,(1.89,2,-7.56,0,6,-70),meet)
            a.cloak+=15*thrust
        a.aim(-1,(-4,4.22 if low else -1.8 if high else .48,-10.22,0,0,68 if low else -41),thrust)
        a.aim(1,(11.7,4.94,3.12,-19,36,39),thrust)
        a.aim(-1,(-1.77,3.5,-8.15,-15,34,-26),finish*.85)
        a.open[-1]=_hold(t,fire-.035,fire+.015,fire+.184,fire+.37)
        a.open[1]=thrust
        extend=1+1.07*_s(t,.103,fire) if long else 1+.31*charge if high else 1
        respawn=_s(t,fire+.268,fire+.465) if t>=fire else 1
        a.size=(max(.001,respawn),max(.001,respawn*(extend if t<fire else 1)),max(.001,respawn))
        if key in ('attack','passive','q','walk_attack'):
            side=1 if long or key=='passive' else -1
            u=_clamp((t-fire)/.335)
            drift=_hold(t,fire,fire+.335,fire+.38,d)
            jump=4*u*(1-u)
            a.root[3]+=side*(7.1 if long else 5.6)*drift
            a.root[4]-=(3.75 if long else 2.94)*jump
            a.hip[4]+=1.5*_pulse(t,fire+.235,fire+.36,d-.04)
            a.chest[2]-=side*14*jump
            a.head[2]-=side*7*jump
            a.drift+=side*26*jump
            a.cloak+=24*jump
            for s,n in SIDES:
                a.step(s,(s*3.3-side*1.6,-s*side*2.6,(2.64-1.43*side*s)*jump,8*s,27*jump),jump)
            _echoes(a,t,fire,side)
        if fire<=t<=fire+.4:
            f=(t-fire)/.4
            # Blade travels independently of the wrist for the full follow-through.
            length=(2.07 if long else 1)
            a.launch=('fx_flight',fire,-1,O)
            a.p['fx_flight']=_pose((-90,0,(-68 if low else 41)+620*f),(0,0,-22*f),
                    (1-_s(f,.73,1),length*(1-_s(f,.8,1)),1-_s(f,.73,1)))
            if long and f>.52:
                for i in range(2):
                    a.p['fx_thread_'+str(i)]=_pose((-90,0,100*i),
                           (1.8*(i*2-1)-a.root[3],-20+i-a.root[4],-19-12*f),.56*_pulse(f,.52,.76,1))
    elif key=='w':
        k=_hold(t,0,.25,.61,1.3)
        a.torso(1,18,-5,k)
        a.aim(1,(6.1,-.91,-10.25,5,3,35),k)
        a.aim(-1,(-9.81,6.82,2,-18,-44,35),k)
        a.open[1]=k
        a.flare=14*k
        a.head[1]=-7*_hold(t,.1,.52,1.72,2.22)
        u=_clamp((t-.25)/1.8)
        if .14<t<2.08: a.launch=('fx_sentinel',.25,1,(0,1,0))
        a.p['fx_sentinel']=_pose((4*sin(u*TAU),720*u,12*cos(u*TAU)),
                (.54*sin(2*TAU*u),-2.2*sin(u*pi),-17*u),
                _hold(t,.14,.27,1.97,2.08))
    elif key=='e':
        spread=_hold(t,0,.2,.239,.429)
        pull=_hold(t,.22,.425,.554,.91)
        a.torso(-11,15,0,spread)
        a.torso(13,-14,5,pull)
        a.hip[4]+=1.77*pull
        a.flare=27*spread+13*_pulse(t,.35,.55,1)
        a.cloak=12*pull
        a.head[0]+=9*pull
        a.size=(1-_hold(t,0,.17,.71,1.07),)*3
        for s,n in SIDES:
            a.aim(s,(s*14.9,1.24,-3.65,-14,s*36,50*s),spread)
            a.aim(s,(-s*.25,1.55+2.73*s,-7.8,-21,-s*22,51*s),pull)
            a.open[s]=spread
        for i in range(4):
            f=_s(t,.36+.014*i,.68+.018*i)
            side=1 if i%2 else -1
            a.p['fx_thread_'+str(i)]=_pose((82,side*35,side*23),
                (side*(14+2*cos(i))*(1-.66*f),-12-4*(i//2)-5*f,-13-i+7*f),
                .75*_hold(t,.08,.21,.53,.735))
    elif key in ('r','r_solo'):
        solo=key=='r_solo'
        fire=.4 if solo else 1.25
        lock=_hold(t,0,.245 if solo else .35,fire-.18,fire)
        throw=_hold(t,fire-.255,fire,fire+.12,fire+.62)
        follow=_pulse(t,fire,fire+.22,fire+.7)
        a.torso(-14,6,0,lock)
        a.torso(22,-5,-1,throw)
        a.head[0]+=9*throw-17*lock
        a.hip[4]+=2.5*throw
        a.cloak+=17*throw
        a.flare+=31*lock+27*throw
        a.size=(1-_hold(t,0,.21,fire+.225,d-.04),)*3
        for s,n in SIDES:
            a.aim(s,(11.77*s,-5.93,-4.91,37,s*34,s*33),lock)
            a.aim(s,(6*s,-2.7,-9.36,0,s*4,s*39),throw)
            a.aim(s,(6.3*s,4.57,-7.85,-18,25*s,40*s),follow)
            a.open[s]=max(lock,throw)
        if not solo:
            absorb=_s(t,.22,.56)
            a.p['fx_wisp']=_pose((0,120*absorb,0),(13*(1-absorb),-23-6*sin(absorb*pi),-9.2),
                                  _hold(t,.035,.215,.41,.565))
        flight=_clamp((t-fire)/.45)
        opacity=_hold(t,.055,.274,fire+.453,fire+.612)
        if t<fire:
            up=_s(t,.07,min(fire,.32))*(1-_s(t,fire-.22,fire))
            pos=(0,-20.6-4.45*up,-11.45-1.92*_s(t,fire-.25,fire))
        else:
            pos=(0,-20.6+17.55*flight-6.7*sin(pi*flight),-13.37-15*flight)
        a.p['fx_box']=_pose((-360*flight,180*flight,0),pos,opacity)
        for s,n in SIDES:
            opening=0 if solo else 80*_hold(t,.11,.31,.52,.64)
            a.p['lid_'+n]=[0,0,s*(opening+72*_s(t,fire+.435,fire+.55))]
        for i in range(4):
            f=_s(t,fire+.412,fire+.65)
            a.p['fx_thread_'+str(i)]=_pose((-180,0,(i-1.5)*29),
                ((i-1.5)*4*f,-2-5*f,-28+2*cos(i)),.86*_pulse(t,fire+.409,fire+.518,fire+.745))
    elif key in ('flourish','recall'):
        display=_hold(z,0,.17,.64,.91)
        bow=_pulse(z,.55,.746,.98) if key=='recall' else 0
        a.torso(39*bow,-9*sin(TAU*z),2,display)
        a.head[0]=-12*display+41*bow
        a.head[1]=-17*cos(TAU*z)*display
        a.flare=18*display
        for s,n in SIDES:
            a.aim(s,(s*8.36,1.84,-6.9,2,21*s,40*s),display)
            a.open[s]=display
        f=_clamp((z-.16)/.515)
        a.size=(1-_hold(z,.12,.16,.67,.76),)*3
        a.p['fx_flight']=_pose((-90+720*f,0,370*f),(-8.3*cos(TAU*f),-18.2-10*abs(sin(TAU*f)),-9),
                                 _hold(z,.12,.16,.67,.76))
        if key=='recall':
            for i in range(4):
                v=TAU*(i*.25+.74*z)
                a.p['fx_thread_'+str(i)]=_pose((-40,0,-degrees(v)),(14*cos(v),-16+14*sin(v),4),
                                               _hold(z,.23,.5,.77,.984))
    elif key in ('death','revive'):
        f=a.drop
        for i in range(4):
            u=_s(f,.19,.76)
            a.p['fx_thread_'+str(i)]=_pose((160*u,i*90,(i-1.5)*84*u),
                ((i-1.5)*8*u,-18+13*u,-4-i),.77*_hold(f,.182,.284,.52,.737))


def _dropped(a):
    # Interpolate from hand attachment to two fixed ground-space props so no
    # dropped flintlock follows the defeated actor as the torso hits the sand.
    rr=_mat(*a.root[:3])
    for s,n in SIDES:
        k=_s(a.drop,.274+s*.041,.517+s*.041)
        if k==0: continue
        hand,rot=a.hand[s]
        h=_add(a.root[3:],_rot(rr,hand))
        aim=_mm(_mat(0,26*s,0),_mat(-90,0,0))
        aim=_mm(aim,_mat(0,s*90))
        goal=(s*15.15,-1.03,3.3+s)
        offset=_rot(_inv(_mm(rr,rot)),_sub(goal,h))
        angle=_angles(_mm(_inv(_mm(rr,rot)),aim))
        a.p['weapon' if s<0 else 'sun_left']=_pose(_mul(angle,k),_mul(offset,k))


def sample(hero,key,t,duration,bones):
    a=_Actor(hero,bones)
    # Explicit seam evaluation keeps the two ends bit-identical even after
    # conversion of unwrapped rotations into Euler angles for Blender.
    if key in ('idle','move','walk','sprint','strafe','guard','stun') and t>=duration-1e-8: t=0.
    _common(a,key,t,duration)
    if a.gun: _flint(a,key,t,duration)
    else: _prismatic(a,key,t,duration)
    out=a.solve()
    if a.gun and key in ('death','revive'): _dropped(a)
    if a.launch:
        # Resolve the exact emitter once at release time. The bolt then moves
        # through stage space even when the hand recoils or the actor leaps.
        name,fire,sign,offset=a.launch
        origin=a
        if t>fire:
            origin=_Actor(hero,bones)
            _common(origin,key,fire,duration)
            (_flint if a.gun else _prismatic)(origin,key,fire,duration)
            origin.solve()
        hand,rotation=origin.hand[sign]
        start=_add(_add(hand,_rot(rotation,offset)),origin.root[3:])
        out[name][3:6]=_add(_sub(start,a.root[3:]),out[name][3:6])
    return out
