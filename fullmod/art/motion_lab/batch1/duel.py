"""Review-only combat acting for two very different duelists.

All timings here are presentation seconds. Hands are solved in shoulder-space,
feet on the floor. Only the release path of the blade emits the luminous edge.
"""
from math import atan2, acos, asin, cos, sin, sqrt, pi, degrees
from functools import lru_cache
from motions.melee import (_xyz, _apply, _compose, _angles, _transpose, _unit, _mul, _sub, _add, _dot, _cross,
                            _track, _ease, _pulse, _arm, _support, _lerp, _blade, _point)
from weapons import _block, _bone, _taper

AXE = 'vindicator'
SWORD = 'wither_skeleton'
TAU = 2*pi
HIDE = (0,0,0, 0,0,0, .001,.001,.001)


def _facet(parts, color, a, b):
    """Sections normal to the tang. (distance, near edge, far edge, half thickness)."""
    def point(section, x, y):
        d, inside, outside, width = section
        return [(-1,1)[x]*width, (inside,outside)[y], -d]
    parts.append(dict(v=[point(sec,x,y) for x in (0,1) for y in (0,1) for sec in (b,a)], c=[color]*6))


def _forge(axe):
    mesh=[]
    if axe:
        _block(mesh,'#572621',0,0,-7.45,1.26,1.4,18.55)
        for i in range(9):
            _block(mesh,'#873927' if i%2 else '#bc6240',0,0,1.16-i*1.25,1.36,1.47,.46)
        for z in (1.85,-9.75,-11.5,-17.72):
            _block(mesh,'#f3bc68',0,0,z,1.87,1.87,.63)
        _block(mesh,'#344359',0,.18,-14.75,2.28,3.35,5.6)
        _block(mesh,'#997053',0,-1.46,-14.83,1.93,.45,5.31)
        _facet(mesh,'#637789',(11.2,-2,-1,1.0),(14.2,-3.48,-1,.85))
        _facet(mesh,'#abb5be',(14.2,-3.48,-1,.85),(17.3,-2.75,-1,.82))
        # Bearded blade widens towards the curved, pale cutting edge. The blunt hammer is opposite.
        stations=((8.65,6.0,6.15),(10.35,4.35,6.65),(12.45,1.26,6.81),(15.4,1.18,6.66),
                  (17.6,1.25,6.08),(19.2,2.36,5.47),(20.85,4.15,4.36))
        colors=('#3a4d62','#516779','#53667b','#425368','#34465a','#2b3b50')
        for n, (a,b) in enumerate(zip(stations,stations[1:])):
            for low,high,w,col in [(0,.71,.88,colors[n]),(.71,.91,.76,'#a5bacb'),(.91,1,.32,'#e3f4f7')]:
                _facet(mesh,col,*[(d,u+(v-u)*low,u+(v-u)*high,w) for d,u,v in (a,b)])
        for side in (-1,1):
            for z,y,w,col in [(-14.6,0,2.26,'#d7a055'),(-14.6,0,1.4,'#7d121b'),(-14.6,0,.69,'#ff9f54')]:
                _block(mesh,col,side*(1.5-w*.15),y,z,.24,w,w)
            for j in (-1,0,1):
                _block(mesh,'#ff9f54',side*.914,2.92,-14.6+j*1.37,.13,1.42-abs(j)*.48,.31)
    else:
        _block(mesh,'#3a2431',0,0,-1.89,1,1.03,7.48)
        for i in range(8):
            _block(mesh,'#976747',0,0,1.24-i*.84,1.1,1.09,.29)
        _taper(mesh,'#8d543b',(0,0,1.5),(0,0,2.69),1.85,.8)
        _block(mesh,'#faa458',0,0,1.7,1.91,1.92,.34)
        for sign in (-1,1):
            _taper(mesh,'#594557',(0,.56*sign,-6),(0,3.63*sign,-5.39),1.9,.89)
            _taper(mesh,'#f08b42',(0,3.63*sign,-5.39),(0,4.3*sign,-6.25),.89,.04)
            _block(mesh,'#c56b47',sign*.89,0,-6,.37,2.74,1.7)
            _block(mesh,'#ffdd8b',sign*1.09,0,-6.14,.22,1.47,1.23)
        stations=[(6.3,1.85,.8),(9.25,1.64,.68),(10,1.16,.63),(12.5,1.33,.61),
                  (17.6,1.21,.5),(20.55,.96,.39),(23.8,.025,.02)]
        for i,(a,b) in enumerate(zip(stations,stations[1:])):
            _facet(mesh,['#343140','#282837','#323139'][i%3],*[(z,-y,y,x) for z,y,x in (a,b)])
            for sign in (-1,1):
                _facet(mesh,'#d7bd9f' if sign>0 else '#8b8294',
                       *[(z,y*sign-.21,y*sign+.21,x*.69) for z,y,x in (a,b)])
                pa,pb=[(sign*x, .12*(-1)**(i+j),-z) for j,(z,y,x) in enumerate((a,b))]
                _taper(mesh,'#ff9252',pa,pb,.28,.16)
                if i in (0,3,4):
                    _taper(mesh,'#f66938',pa,(sign*a[2],.7,-a[0]-.85),.17,.045)
    # A longer two-hand sword grip leaves room below the guard. Keep the pommel
    # inside the heel of the fist on high blocks, clear of the wrist cuff.
    for box in mesh:
        for v in box['v']:
            if not axe and v[2] < -4.8: v[2]-=.8
            if v[2] > 0: v[2]*=.30
            if v[2]>0:
                v[0]*=.75
                v[1]*=.75
    return mesh


def equip(hero,bones):
    axe = hero==AXE
    bones['weapon']['boxes'] = _forge(axe)
    # Shoulder pads and their horns ride the deltoid, not the rotating elbow axis.
    for side,sign in [('right',-1),('left',1)]:
        arm=side+'_arm'
        bones[arm]['offset'][0]=sign*(5.98 if axe else 5.85)
        for joint in (arm,side+'_forearm',side+'_hand'):
            stretch=1.02 if axe else 1.14
            if joint!=arm: bones[joint]['offset'][1]*=stretch
            if joint.endswith('_hand'): bones[joint]['offset'][1]+=.74
            for box in bones[joint]['boxes']:
                for v in box['v']:
                    # Give the axe shoulder spikes clearance when the head tilts back.
                    if axe and joint==arm and v[1]<-1.75:
                        v[1]=-1.75+.38*(v[1]+1.75)
                    v[0]*=.79
                    v[2]*=.78
                    if joint!=side+'_hand': v[1]*=stretch
        end=bones[side+'_hand']['offset'][1]
        _taper(bones[side+'_forearm']['boxes'],'#562f24' if axe else '#372c40',
               (0,end-2.2,0),(0,end-1.05,0),1.6,1.10)
        if not axe:
            # Preserve parent-before-child ordering in the header.
            for name,b in bones.items():
                if name.startswith('shoulder_') and b['parent']==arm:
                    b['parent']='chest'
                    b['offset']=list(_add(bones[arm]['offset'],b['offset']))
    if axe:
        _bone(bones,'stowed_axe','body',(0,5.0,6.25)).extend(_forge(True))
    bronze,ember=('#f34e32','#ffc471') if axe else ('#87323e','#fa9155')
    # The edge streaks are in stage space, so they follow the tip even as the trunk turns.
    for i in range(7):
        p=_bone(bones,'fx_duel_arc_'+str(i),'root')
        _block(p,bronze,0,.5,0,.83,1.07,.83)
        _block(p,ember,0,.5,-.32,.42,1.065,.42)
    for i in range(8):
        p=_bone(bones,'fx_duel_chip_'+str(i),'root')
        _taper(p,('#9a6745' if axe else '#463948'),(0,0,0),(.18,-1.34,0),.81,.54)
        _taper(p,ember,(.18,-1.34,0),(.42,-2,0),.55,.03)
    if axe:
        for i in range(5):
            p=_bone(bones,'fx_duel_fault_'+str(i),'root')
            _taper(p,'#5d3e32',(0,0,0),(0,-3.5,-.7),3.4,.57)
            _taper(p,'#fc9952',(0,-3.5,-.7),(0,-4.5,-.8),.62,.04)
            _block(p,'#ed6633',0,-.16,0,.86,.16,6.45)
    else:
        p=_bone(bones,'fx_duel_fence','root')
        for i in range(18):
            a=TAU*i/18
            x,z=sin(a)*25,cos(a)*25
            _taper(p,'#2b2235',(x,-.1,z),(x,-4,z),1.5,1.23)
            _taper(p,'#d9754d',(x,-4,z),(x,-6,z),1.21,.06)
            for j in range(4):
                b=a+TAU/18*(j+.5)/4
                _block(p,'#ff9d4f' if j==0 else '#6a4951',sin(b)*25,-3.1+sin((j+.5)*pi/4),cos(b)*25,1.54,.58,1.54)


@lru_cache(maxsize=2)
def _clips(hero):
    axe=hero==AXE
    items=[]
    def clip(key,name,duration,cue,contact=-1,skill='',marks=(),loop=False,group='',variant=''):
        if not group: group={'attack':'普攻','passive':'被动','':'状态'}.get(skill,'技能')
        c=dict(id=key,name=name,duration=duration,group=group,cue=cue,contact=contact,
               skill=skill,marks=list(marks),loop=loop)
        if variant:c.update(skillId=variant)
        items.append(c)
    def cycle(key,name,duration,cue,group='移动',skill=''):
        clip(key,name,duration,cue,loop=True,group=group,skill=skill)
    cycle('idle','抱臂冷眼' if axe else '悬锋静候',3.2,'目光先动，胸廓缓慢起伏。','待机')
    cycle('move','提斧奔跑' if axe else '佩剑疾行',.8 if axe else .75,'前脚承重，手中武器延迟回摆。')
    if axe:
        clip('attack','断誓巨斧 · 斜劈',.85,'肩腰先行，外刃咬住后短暂停顿。',.3,'attack',[(.15,'引斧'),(.30,'咬刃'),(.55,'卸力')])
        clip('q','血月外刃斩',1.1,'双手拉斧，转髋推出宽弧，最亮处是外刃。',.4,'q',[(.225,'压柄'),(.4,'外刃'),(.6,'放手')])
        clip('w','断砧裂步',1.25,'举斧越肩，踏稳后劈地。碎石沿刃线前推。',.5,'w',[(.3,'举斧'),(.5,'裂地'),(.75,'拔斧')])
        clip('e','角斗士叫阵',1.55,'握点上滑，斧尾触地，扩胸仰首喝阵。',.475,'e',[(.475,'顿柄'),(.7,'怒喝'),(1.1,'息声')])
        clip('r','断首连环誓',1.55,'德莱厄斯式诺克萨斯断头台：腾空高跃悬停一瞬，随后双手巨斧雷霆纵劈斩杀。',.725,'r',[(.2,'蹬地跃起'),(.48,'高空悬停'),(.725,'断头重劈'),(.85,'重踏缓冲')])
        clip('draw','解抱拔斧',1.5,'右手绕肩接柄，先把斧头带离背部。',.625,'',[(.625,'接柄'),(1.05,'架斧')],group='待机')
    else:
        clip('attack','炭脊石剑 · 斜切',.725,'展肩平拉，剑脊斜走，剑尖最后离开。',.25,'attack',[(.15,'引剑'),(.25,'斜切')])
        clip('q','残月炭斩',1.3,'沉身压剑，蹬地后顺势旋转一整圈。',.475,'q',[(.25,'压剑'),(.475,'剑环'),(.85,'回身')])
        clip('w','卸刃回斩',1.525,'后撤、双手斜架，格挡成功后向前反挑。',.775,'w',[(.075,'后撤'),(.625,'挡击'),(.775,'反斩')])
        clip('e','烬锋突刺',1.275,'低身瞄准，再沿剑脊突进。位移在展台压缩。',.8,'e',[(.4,'起步'),(.8,'命中'),(.925,'横抹')])
        clip('r','凋零画地死斗场',4.95,'长剑遥指，锁链围住双方，剑士进入压迫步。',.45,'r',[(.45,'定敌'),(1.05,'落剑'),(4.45,'解界')])
        cycle('parry','卸刃回斩 · 架剑',1,'架势保持一秒，手腕吸收冲击。','技能','w')
        clip('counter','卸刃回斩 · 反斩',.85,'从双手剑格直接挑出，向身侧甩净剑刃。',.2,'w',[(.05,'受力'),(.2,'挑斩')],variant='parry_counter')
        clip('w_miss','卸刃回斩 · 空挡',1.425,'格挡期未受击，撤剑收身，不追加反斩。',.075,'w',[(.075,'架剑'),(1.075,'解除')])
    cycle('ready','重心前压' if axe else '侧身候隙',2.2,'重心在两脚之间缓慢转移，武器保持威胁线。','待机')
    cycle('inspect','试斧掂重' if axe else '检视石剑',3.4,'视线跟随刃端，掌腕小幅翻转试重。','待机')
    cycle('walk','重靴缓行' if axe else '曳锋缓行',1.25,'低速迈步，后脚跟上。')
    cycle('sprint','裂甲追奔' if axe else '奔袭',.625,'俯身加大跨步，副手摆臂维持平衡。')
    cycle('strafe','横向试探',1,'先移外脚，再收内脚，胸口始终朝敌。')
    cycle('retreat','撤步警戒',1.1,'持刃戒备，后脚先探。')
    clip('advance','进步劈斩' if axe else '踏步突剑',1.15,'前脚落地带动肩线出手，余势收回。',.525,'attack',[(.2,'进步'),(.525,'击中')])
    clip('attack2','反手回钩' if axe else '反手挑斩',.925 if axe else .775,'换刃面后从低位反向挑起。',.325,'attack',[(.2,'翻腕'),(.325,'反挑')])
    clip('crit','劈山暴击' if axe else '断脊暴击',1.075,'两手握紧，肩背带动重击后停顿。',.425,'attack',[(.25,'过顶'),(.425,'暴击')])
    clip('passive','裂甲追猎' if axe else '焦骨凋刃',1.35,'命中破甲后压肩抢步。' if axe else '胸前划出斜线，刃端剥落焦炭火屑。',.35,'passive',[(.35,'裂甲' if axe else '附着'),(.575,'追猎' if axe else '余烬')])
    clip('execute','断首连环誓 · 接续' if axe else '死斗场 · 处决',1.45 if axe else 1.85,
         '低位迅速拔斧，二次纵斩。' if axe else '双手高举，重剑下落，定格垂锋。',.575 if axe else .725,'r')
    clip('cancel','撤回重劈' if axe else '突刺收势',.85,'示范打断后的卸力，不触发命中和特效。')
    clip('hit','侧肩受创',.6,'肩膀先缩，头部惯性后摆，脚掌稳住。',.125)
    cycle('stun','失衡眩晕',1.55,'头颅下垂，腰部晃动，武器接近地面。','状态')
    clip('death','跪地倾倒' if axe else '撑剑倾颓',2.15,'单膝下沉，武器支撑身体，最后伏倒。',1.55,'',[(.6,'跪地'),(1.55,'倒下')])
    clip('respawn','复起',1.8,'从倒下的末帧开始，先撑地再站稳。',1.2)
    clip('recall','鸣斧归营' if axe else '封剑归烬',3.3,'立刃宣誓，碎光升起，最后恢复警戒。',1.6)
    return items


def clips(hero):
    return [{**c,'marks':list(c['marks'])} for c in _clips(hero)]


# body: lean, torque, roll, sink, lateral, advance, gaze.
# grip: x, height below shoulders, reach, blade tilt, yaw, cutting-plane roll.
def _k(time,b,g,f=(7,5,4),support=0):
    return (time,*b,*g,*f,support)


BASE=_k(0,(12,18,-3,1.35,0,0,4),(-8.6,6.5,3.6,10,44,-6),(5,3.3,7.8))
BLADE=_k(0,(4,-19,1,.8,-.2,0,1),(-7.6,7.5,6.5,16,44,-20),(7.8,7,.2))
FOLD=_k(0,(1,4,0,.56,0,0,4),(.85,1.45,7.35,0,0,0),(-.55,5.95,7.77))
PARRY=_k(0,(3,9,-6,2.45,.4,-1.4,2),(-4.9,2.3,8.1,-26,-64,26),(6,1,9),1)
GUARD=_k(0,(12,24,-6,2,-.6,-.75,2),(-7,3.5,6.15,-46,24,-10),(3.7,2,8))
EN_GARDE=_k(0,(8,-33,-4,1.76,-.2,0,0),(-4.55,2.6,10.3,-19,-15,-42),(7,3,-4))
BRACE=_k(0,(10,8,-2,1.85,0,-1,5),(-3.5,2,7.9,-51,-22,-8),(4,2,8),1)
HIGH=_k(0,(-8,6,2,1.5,0,-2,-15),(-.55,-2.95,8.2,-74,-17,0),(3,-4,8),1)
DROP=_k(0,(35,-14,5,3.1,.15,2.2,11),(-4.28,5.36,8.35,24,-39,-7),(4,5,8),1)
NEEDLE=_k(0,(23,25,-8,3.2,-1,-1.7,-1),(-8.2,3,2,-9,-17,-9),(4,1,7.5))
PIN=_k(0,(28,-57,8,2.32,.32,2.6,-2),(-2,1.8,14.1,-2,-4,-19),(7.2,4,-7))
START=_k(0,(7,46,-12,2.8,-1.3,-1.8,1),(-11,-2,1,-43,68,-38),(2,2,7))
CUT=_k(0,(19,-30,9,1.75,.35,1.8,1),(-2.4,3,12,3,-13,-53),(9,6,-3))
SWEEP=_k(0,(23,-53,14,2.9,1.2,2.45,8),(2.6,6,10,20,-58,-54),(7.3,7,-5))
HILT=_k(0,(-9,12,3,3.65,.5,0,-23),(-7.9,8.4,4.15,-70.5,7,85),(13,-1,2))
KNEEL=_k(0,(35,9,-6,3.9,-.7,.5,26),(-8.35,4.3,3,70,8,8),(6,8.75,4))
FALL=_k(0,(84,-8,7,4.22,-.6,.75,79),(-9.6,4.45,-1.4,1,52,0),(10,4.25,1))


def _at(t,pose):
    return (t,*pose[1:])


@lru_cache(maxsize=70)
def _keys(axe,key,d):
    base=BASE if axe else BLADE
    guard=GUARD if axe else EN_GARDE
    apex=HIGH
    if not axe:
        apex=_k(0,(-12,-7,-6,1,0,-1.4,-11),(-.45,-2.8,7.85,-75,-16,-9),(7,0,4),1)
    pull=START if axe else _k(0,(8,33,-7,1.9,-.65,-1,0),(-12,.4,2.4,-34,65,-60),(3,2,8))
    wind=_k(0,(17,40,-5,2.5,-.82,-1,0),(-10,5.55,2.4,4,68,-82),(2,2,7))
    close=_k(0,(12,-37,6,1.5,.3,1,1),(-1,1,11.9,-3,-19,-84),(8,5,-4))
    kneel=KNEEL if axe else _k(0,(20,-28,4,4.25,-1,0,20),(-8.4,4.45,6.15,65,18,-19),(8,9,1))
    rise=_k(0,(-4,12,-8,3.2,-.8,-1,-12),(-9,4,5,-27,19,-32),(9,5,5))
    drive=_k(0,(16,19,-4,2.68,-.4,.2,3),(-9,2.7,4.5,-31,33,-38),(3,1,9))
    recover=_k(0,(16,-11,4,2.33,.6,1,9),(-5.2,7.5,7.35,15,-15,-14),(6,7,3))
    salute=_k(0,(1,6,-3,.62,0,0,-1),(-4.35,1,8.1,-68,-25,-29),(6,4,8),.92)
    b,e=base,base
    if key=='attack':
        if axe: a=[_at(.16,pull),_k(.245,(13,10,0,1.4,0,.4,-3),(-8,-1,9,-25,38,-40),(6,3,6)),_at(.3,CUT),_at(.35,CUT),_at(.48,SWEEP),_at(.635,recover)]
        else: a=[_at(.135,pull),_at(.25,CUT),_at(.275,CUT),_at(.4,SWEEP),_at(.565,EN_GARDE)]
    elif key=='attack2':
        a=[_at(.15,recover),_k(.22,(15,-46,7,3,1,.6,7),(2,5,11,16,-48,132),(9.4,6,-3)),
           _k(.325,(13,-16,-5,1.4,0,1.58,0),(-3,1.8,11.4,-8,-5,135),(7.2,6,-2)),
           _k(.46,(0,24,-11,.82,-.4,0,-9),(-10,-3,5,-48,49,121),(5,3,6)),
           _at(d-.16,guard)]
    elif key=='crit':
        a=[_at(.12,BRACE),_at(.245,apex),_at(.425,DROP),_at(.5,DROP),_at(.742,recover)]
    elif key=='advance':
        a=[_at(.16,guard),_at(.33,pull if axe else NEEDLE),_at(.525,CUT if axe else PIN),
           _at(.595,CUT if axe else PIN),_at(.76,SWEEP if axe else close),_at(.945,recover)]
    elif key=='passive':
        a=[_at(.205,wind if axe else pull),_at(.35,CUT if axe else close),_at(.4,CUT if axe else close),
           _at(.55,SWEEP),_at(.785,drive if axe else EN_GARDE),
           _k(1.06,(20 if axe else 10,9,4,1.1,.5,1,2),(-9,6,4,10 if axe else -14,32,-16),(4,1.8,8))]
    elif key=='q' and axe:
        a=[_at(.135,BRACE),
           _k(.225,(23,58,-14,3.12,-1.27,-1.5,-2),(-8,4.3,3,-21,21,-72),(0,2,9),1),
           _k(.31,(15,26,-9,2.12,-.7,.15,0),(-10,3,6,-7,60,-89),(1.2,1,9),.4),
           _k(.4,(12,-23,5,1.63,.7,1.8,-4),(-3,3,11.9,0,-5,-92),(8,4,-3)),
           _k(.525,(17,-64,9,2.25,1,1.7,6),(4,3.6,9,3,-68,-86),(7.2,5,-5.7)),
           _at(.675,SWEEP),_at(.87,recover)]
    elif key=='q':
        a=[_at(.225,wind),_k(.36,(9,30,-6,1.8,-.5,0,-2),(-12,3,4,-4,72,-90),(1,4,8)),
           _at(.475,close),_at(.64,close),_at(.82,close),_at(1.02,SWEEP)]
    elif key=='w' and axe:
        a=[_at(.145,BRACE),_at(.3,apex),_at(.35,apex),_at(.5,DROP),_at(.61,DROP),
           _k(.775,(28,7,-8,2.6,-1,.6,14),(-4,5.1,7,-5,-14,2),(2,5,8),1),_at(.985,guard)]
    elif key in ('w','counter','w_miss'):
        if key=='counter': b=PARRY
        a=[] if key=='counter' else [_at(.125,PARRY)]
        if key=='w_miss': a += [_at(1.075,PARRY),_at(1.225,BRACE)]
        else:
            p=.775 if key=='w' else .2
            if key=='w': a.append(_at(.575,PARRY))
            a += [_k(p-.135,(15,11,-6,3,-.4,-2.05,3),(-4.93,2.3,7.42,-24,-61,26),(6,2,7),1),
                  _k(p,(16,-23,2,1.4,.7,2,-3),(-2.8,1,11,-18,-14,97),(9,5,-1)),
                  _k(p+.15,(-4,25,-9,.84,-.5,.5,-8),(-10,-4.2,6,-42,55,123),(4,3,7.5)),_at(d-.24,guard)]
    elif key=='e' and axe:
        a=[_k(.225,(16,31,-8,2.3,-.7,-1.1,-1),(-10,3.25,4,-67,34,12),(2,2,8)),
           _at(.475,HILT),_k(.72,(-14,10,3,3.55,.2,-.1,-31),(-7.9,8.5,4.15,-70.5,7,85),(14,-3.2,1)),
           _at(1.01,HILT),_at(1.28,GUARD)]
    elif key=='e':
        a=[_at(.21,EN_GARDE),_at(.4,NEEDLE),_at(.58,PIN),_at(.8,PIN),_at(.965,SWEEP),_at(1.095,recover)]
    elif key=='r' and axe:
        apex_dunk=_k(0,(-18,8,3,.4,0,-3.2,-22),(-.4,-4.2,8.4,-82,-16,0),(3.2,-5,8.2),1)
        a=[_at(.18,drive),_at(.30,BRACE),_at(.46,apex_dunk),_at(.57,apex_dunk),_at(.725,DROP),_at(.84,DROP),
            _at(1.05,recover),_at(1.28,guard)]
    elif key=='r':
        a=[_at(.2,NEEDLE),_at(.45,PIN),_at(.6,PIN),_at(.71,BRACE),_at(.8,apex),_at(1.05,DROP),
           _at(1.2,DROP),_at(1.62,EN_GARDE),_at(2.45,NEEDLE),_at(3.35,guard),
           _at(4.1,salute),_at(4.48,EN_GARDE)]
    elif key=='execute':
        b=DROP if axe else EN_GARDE
        p=.575 if axe else .725
        a=[_at(.17,BRACE),_at(p-.23,apex),_at(p-.175,apex),_at(p,DROP),_at(p+.13,DROP),
           _at(p+.39,recover),_at(d-.235,guard if axe else BLADE)]
    elif key=='draw':
        b=FOLD
        a=[_k(.3,(8,8,-2,1.25,0,0,8),(-10,6,1,-42,-90,0),(7,6,5)),
           _k(.625,(0,0,0,1.42,-.7,-.7,-4),(-8.45,2.8,-6.75,-42,-90,0),(5,2,8)),
           _k(.7375,(3,4,-1,1.26,-.6,-.15,-7),(-12,-1,-9.6,-88,-88,-14),(5,3,7)),
           _k(.8,(4,8,-1,1,-.65,0,-5),(-13,-2,-4,-78,51,-16),(5,4,6)),
           _k(.88,(3,15,-6,.97,-.57,0,-4),(-13,-2,0,-29,63,-23),(7,3,5)),
           _at(1.06,GUARD)]
    elif key=='cancel':
        a=[_at(.135,guard),_at(.29,BRACE if axe else NEEDLE),_at(.455,drive if axe else EN_GARDE),_at(.605,recover)]
    elif key=='hit':
        a=[_k(.125,(-13,-21,14,2.32,.86,-1.9,-21),(-9,4,5,-8,42,-12),(8,6,1.4)),
           _k(.245,(2,-16,9,2.6,.57,-1.22,-8),(-9,6,5,10,25,-2),(7,5,4)),_at(.405,drive)]
    elif key=='death':
        a=[_at(.19,rise),_at(.6,kneel),_at(.96,kneel),_at(1.55,FALL)]
        e=FALL
    elif key=='respawn':
        b=FALL
        a=[_at(.295,FALL),_at(.72,kneel),_at(1.2,rise),_at(1.51,guard)]
    elif key=='recall':
        a=[_at(.44,guard),_at(.97,salute),_at(1.6,apex),_at(1.94,salute),_at(2.49,kneel),_at(2.84,guard)]
    else:
        raise KeyError(key)
    return [b,*a,_at(d,e)]


def _sample(axe,key,t,d):
    p=(t/d)%1
    s,c=sin(TAU*p),cos(TAU*p)
    b=BASE if axe else BLADE
    if key in ('walk','move','sprint','strafe','retreat'):
        pace={'walk':.32,'move':.72,'sprint':1.,'strafe':.43,'retreat':.4}[key]
        side=key=='strafe'
        swing=c*(-1 if key=='retreat' else 1)
        sink=1.55+pace*.25+(.45+.7*pace)*cos(TAU*2*p-1.15)
        return (5+17*pace+(4 if axe else -1)+2.6*sin(2*TAU*p),7+14*swing*pace,-4*s,
                sink,-.7*s,.3,1+1.6*sin(2*TAU*p),-8.65,.85*cos(TAU*2*p)+6.8,4-3.3*swing*pace,
                (-29 if side else 3)+7*swing,27+9*s,-19+10*swing,6.7,5.05+1.42*c,3.2+5.6*swing*pace,0)
    if key in ('idle','ready','inspect','stun','parry'):
        if key=='parry':b=PARRY
        elif key=='ready':b=GUARD if axe else EN_GARDE
        elif key=='idle' and axe:b=FOLD
        elif key=='inspect':
            return _track([b,_at(.66,BRACE),_k(1.27,(4,28,-6,1,0,0,14),(-8,1,6.5,-24,13,30),(4.7,6.5,5)),
                _k(1.98,(10,21,-5,1.5,-.5,0,21),(-7,3.3,7.05,-16,4,-46),(4.3,5.1,7)),_at(2.48,BRACE),_at(d,b)],t)
        elif key=='stun':
            b=_k(0,(28+6*s,12*c,-10*s,2.5+.6*c,.8*s,0,37+6*c),(-8,8,2,19,29,-16),(8,9,2))
        g=.34 if key=='parry' else .55 if key=='idle' and axe else 1
        return _add(b[1:],_mul((2*s,3*c,.91*s,.2*s,.24*c,0, -2.4*s, .19*c,.44*s,.38*c,3*s,2*c,2.1*s,
                                 -.25*c,.42*s,-.2*c,0),g))
    return _track(_keys(axe,key,d),t)


def _feet(out,bones,axe,key,t,d,b):
    lean,turn,bank,sink,shift,drive,gaze=b
    waist=_xyz(0,turn*.31,bank*.23)
    chest=_xyz(lean,turn,bank)
    ankles=[]
    for side,sign in (('right',-1),('left',1)):
        top=bones[side+'_leg']['offset']
        a,bone=6,4
        stride={'move':4.32,'walk':2.74,'sprint':5.55,'strafe':0,'retreat':-2.93}.get(key)
        spread,front,lift,toe=1.36 if axe else .9,(1.75 if axe else -2.08)*sign,0,0
        if stride is not None:
            phase=TAU*((t/d)%1)
            swing=max(0,-sign*sin(phase))
            lift=swing**1.48*(1.9 if key in ('strafe','retreat','walk') else 3.91)
            toe=22*swing
            spread=.67 if key!='strafe' else 1.83+1.33*cos(phase)
            front=sign*stride*cos(phase)
        if key in ('death','respawn','recall'):
            kneel=_ease(2.6,3.9,sink)
            front+=(2.85 if sign>0 else -1.85)*kneel
            toe=0
        if key=='r' and axe:
            jump=_pulse(t,.2,.46,.725)
            lift+=jump*(2 if sign==1 else 4.8)
            front+=jump*(1.6 if sign==1 else -3.05)
            toe+=(35 if sign==-1 else 15)*jump
        if key=='advance':
            front+=sign*1.8*_pulse(t,.12,.48,.99)
            lift+=2.15*_pulse(t,.05,.25,.46) if sign==1 else 1.4*_pulse(t,.47,.66,.9)
        hip=_apply(waist,top)
        dx=top[0]+sign*spread-shift-hip[0]
        dz=drive-front-hip[2]
        height=10-lift-hip[1]-.2*_ease(1.65,3.18,sink)
        sink=max(sink,height-sqrt(max(.04,9.97**2-dx*dx-dz*dz)))
        ankles.append((side,sign,dx,height,dz,toe))
    for side,sign,x,h,z,toe in ankles:
        y=h-sink
        length=min(9.98,max(2.05,sqrt(x*x+y*y+z*z)))
        roll=degrees(atan2(-x,y))
        bend=degrees(acos((length**2-52)/48))
        pitch=degrees(asin(max(-1,min(1,z/length)))-acos((length**2+20)/(length*12)))
        thigh=_xyz(pitch,0,roll)
        shin=_xyz(pitch+bend,0,roll)
        out[side+'_leg']=_angles(_compose(_transpose(waist),thigh))
        out[side+'_shin']=[bend,0,0]
        out[side+'_foot']=_angles(_compose(_transpose(shin),_xyz(toe,-sign*11,0)))
    out['hips']=[0,turn*.31,bank*.23,shift,sink,-drive]
    out['chest']=_angles(_compose(_transpose(waist),chest))
    scan=18*_pulse(t,.6,1.12,1.85)-13*_pulse(t,1.94,2.41,2.97) if key=='idle' else 0
    out['head']=_angles(_compose(_transpose(chest),_xyz(gaze,.21*turn+scan,.27*bank)))
    return chest,_add((shift,sink-12,-drive),_add(_apply(waist,(0,-2,0)),_apply(chest,(0,-8,0))))


def _solve(axe,key,t,d,bones):
    vals=_sample(axe,key,t,d)
    b,grip,free,support=vals[:7],vals[7:13],vals[13:16],vals[16]
    yaw,jump,advance=0,0,0
    if not axe and key=='q':
        yaw=-360*_ease(.39,.871,t)
    if axe and key=='r':
        jump=10.25*_ease(.2,.44,t)*(1-_ease(.544,.725,t))
    if not axe and key=='e':
        advance=17*_ease(.4,.8,t)
        jump=2*_pulse(t,.4,.59,.8)
    if key=='w' and not axe or key=='w_miss':advance=-4*_ease(0,.15,t)*(1-_ease(.62 if key=='w' else 1.075,d-.18,t))
    if key=='passive' and axe:advance=6*_ease(.49,1.05,t)
    if key=='advance':advance=8*_ease(.075,.52,t)
    scale=1 if axe else 1.12
    out={'root':[0,yaw,0,0,-jump*scale,-advance*scale,scale,scale,scale]}
    chest,mid=_feet(out,bones,axe,key,t,d,b)
    tilt,yawarm,roll=grip[3:]
    grip=_point(*grip[:3])
    free=_point(*free)
    # Keep the free hand outside the shoulder pad during running and counters.
    if support<1:
        shoulder=_apply(chest,(bones['left_arm']['offset'][0],0,0))
        line=_sub(free,shoulder)
        n=sqrt(_dot(line,line))
        if n < 5.15:free=_add(shoulder,_mul(line,5.15/max(.01,n)))
    slide=0
    if key=='e' and axe:
        plant=_ease(.20,.475,t)*(1-_ease(1.02,1.29,t))
        slide=min(9.37,max(0,-mid[1]-grip[1]-.34))*plant
    tip=(0,6.8,-13.3) if axe else (0,0,-24.6)
    for attempt in range(5):
        orient=_blade(tilt,yawarm,roll)
        gap=_apply(orient,(0,0,-4.26 if axe else -4.11))
        anchor=_support(grip,gap,chest,bones,support) if support else grip
        right=_arm(out,bones,'right',chest,anchor,orient,'duel',key,0)
        edge=_add(_add(mid,right),_apply(orient,(0,0,slide)))
        # Resolve floor clearance from the outer cutting edge rather than the handle.
        corners=((0,4.4,-20.85),(0,6.7,-15.4),(0,6.15,-17.6),(0,6.85,-12.45)) if axe else ((0,.2,-24.6),(0,1.24,-21.35))
        excess=edge[1]-jump+max(_apply(orient,v)[1] for v in corners)+.21
        if excess<0 or tilt< -30:break
        tilt-=min(46,excess*(3.7 if axe else 2.9))
    _arm(out,bones,'left',chest,_lerp(free,_add(right,gap),support),None,'duel',key,0)
    shown=not axe or key not in ('idle','draw') or key=='draw' and t>=.625
    size=1 if shown else .001
    out['weapon']=[0,0,0,0,0,slide,size,size,size]
    if axe:
        size=.001 if shown else 1
        out['stowed_axe']=[0,0,-121,0,0,0,size,size,size] if shown else [*_angles(_blade(-42,-90,0)),-8.45,-.2,.5,size,size,size]
        s=sin(TAU*((t/d)%1))
        for side,sign in [('right',-1),('left',1)]:
            out['ornament_'+side]=[b[0]*.29+3.2*s+(10 if key in ('move','sprint') else 0),-b[1]*.13,1.7*s*sign]
        out['standard']=[b[0]*.18,0,1.8*s]
    else:
        for side,sign in [('right',-1),('left',1)]:
            out['ornament_'+side]=[11+max(0,-b[0])+1.9*b[3]+2.42*sin(TAU*((t/d)%1)),0,-.65*b[2]]
    point=_add(edge,_apply(orient,tip))
    # Convert to stage coordinates so the streak is independent of the rotating parent.
    return out,_add(_apply(_xyz(0,yaw,0),point),(0,-jump,-advance))


def _trace(a,b,thickness):
    v=_sub(b,a)
    length=sqrt(_dot(v,v))
    if length<.05:return HIDE
    y=_unit(v)
    x=_cross(y,(0,0,1))
    if _dot(x,x)<.001:x=_cross(y,(1,0,0))
    x=_unit(x)
    return [*_angles(_transpose((x,y,_cross(x,y)))),*a,thickness,length,thickness]


def sample(hero,key,t,duration,bones):
    axe=hero==AXE
    d=duration
    c=next(c for c in _clips(hero) if c['id']==key)
    t=max(0,min(d,t))
    if c['loop'] and t>=d-1e-8:t=0
    out,point=_solve(axe,key,t,d,bones)
    for name in bones:
        if name.startswith('fx_'):out[name]=list(HIDE)
    hit=c['contact']
    if hit<0 or key in ('hit','respawn','death','draw','w_miss'):return out
    _,yaw,_,_,y,z,scale=out['root'][:7]
    def local(v):
        return _apply(_xyz(0,-yaw,0),_sub(v,(0,y/scale,z/scale)))
    event=1.05 if not axe and key=='r' else hit
    age=t-event
    end=.47 if key=='q' and not axe else .275
    if -.12<age<end and not (key=='e' and axe or key=='recall'):
        a=point
        for i in range(7):
            _,b=_solve(axe,key,max(0,t-(i+1)*.021),d,bones)
            strength=_pulse(age,-.12,.06,end)*(1-i*.11)
            if strength>.015:out['fx_duel_arc_'+str(i)]=list(_trace(local(a),local(b),strength))
            a=b
    if -.01<age<.58 or key=='recall' and 0<age<1.47:
        elapsed=age/(1.47 if key=='recall' else .58)
        for i in range(8):
            a=i*TAU/8.0+.17
            r=(3+elapsed*8.3)
            height=(8+i%3*2)*4*elapsed*(1-elapsed)
            dist=16
            if key=='recall':dist=0;height=elapsed*31;r=9;a+=elapsed*3.6
            if key=='e' and axe:dist=0;r=6+elapsed*17
            if not axe and key=='e':dist=17
            pos=local((sin(a)*r,-height-.18,-dist+cos(a)*r))
            sc=max(.001,(1-elapsed)*(.75+.24*(i%3)))
            out['fx_duel_chip_'+str(i)]=[17+i*25+elapsed*88,i*51,i*33,*pos,sc,sc,sc]
    if axe and key in ('w','r','execute'):
        for i in range(5):
            u=age-i*.052
            if .001<u<.46:
                f=_pulse(u,0,.094,.46)
                out['fx_duel_fault_'+str(i)]=[0,4*(-1)**i,17*(-1)**i,(-1)**i*.94,0,-18-i*5.45,f,f*(1+i*.19),1]
    if not axe and key=='r' and .45<t<4.58:
        a=max(.001,_ease(.45,.72,t)*(1-_ease(4.3,4.58,t)))
        out['fx_duel_fence']=[0,0,0,0,0,-9,1,a,1]
    return out
