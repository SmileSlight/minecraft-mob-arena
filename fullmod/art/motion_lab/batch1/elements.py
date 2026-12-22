"""Original review rigs for the fire and air elementals.

All motion is sampled in seconds; contact labels are animation beats. Long
throws and ground effects have been reduced to fit the orbit viewer.
"""
from math import pi, sin, cos, radians, degrees
from copy import deepcopy
from weapons import _bone, _block, _taper

TAU=2*pi
FIRE, SUN, HOT, COAL = '#ef5c1e', '#ffb02e', '#fff4a8', '#483131'
AIR, AQUA, SKY, DEEP = '#eaffff', '#6cece6', '#62acd7', '#2b6284'
HIDE=[0,0,0,0,0,0,.001,.001,.001]
GAITS={'walk':.48,'move':1.,'sprint':1.65}
LOOPS={'idle','ready','look','hot','turn','walk','move','sprint','stun','counter'}
HEROES=('blaze','breeze')


def _c(i,n,g,d,c,why,k='',*marks):
    return dict(id=i,name=n,group=g,duration=d,contact=c,cue=why,skill=k,
                marks=list(marks),loop=i in LOOPS)


def clips(hero):
    c=_c
    if hero=='blaze':
        return [
            c('idle','炉心微熹','待机',3.6,-1,'三层炉棒缓慢逆向巡行，炉壳与冠火错开呼吸。'),
            c('move','巡燃','移动',1.8,-1,'上层先行、下层拖后，炉心主动抵消俯冲。'),
            c('attack','火焰权杖 · 右列点火','普攻',.65,.125,'右侧上层炉棒离队，喷口抬平后打出一弹。','attack',(.125,'火弹出膛'),(.35,'炉棒回列')),
            c('q','炽焰三连 · 单次释放','技能',.625,.125,'一次消耗一层储能。逻辑前摇 50 毫秒，审阅稿延长到 5 帧看清压杆。','q',(.05,'点火'),(.125,'出膛')),
            c('w','蒸汽排热','技能',1.1,.25,'先收拢炉棒，排出一圈白汽，借反推加速。','w',(.2,'闭炉'),(.25,'排热'),(.55,'加速')),
            c('e','熔火烈焰卫士','技能',1.95,.15,'取出一对炉棒在身前铸成卫士，展示一次自主射击。','e',(.15,'抛出'),(.5,'成形'),(1.1,'卫士开火')),
            c('r','焚天熔炉','技能',2.5,.5,'炉甲两侧分开，白热炉心向前扇形喷火。每半秒后坐一次。','r',(.35,'卸甲'),(.5,'一轮'),(1.,'二轮'),(1.5,'三轮'),(2.,'四轮'),(2.25,'收甲')),
            c('ready','守炉戒备','待机',2.4,-1,'炉心下压，前列轮流前探，眼睛保持锁敌。'),
            c('look','检视偏炉','待机',3.8,-1,'偏头检查右侧浮起的短棒，敲回队列。'),
            c('hot','白热巡行 · 50 至 99 热','被动',2.1,-1,'外抛炉棒加速到三周，炉心出现不规则颤动。','passive'),
            c('passive','熔炉过载 · 100 热','被动',1.35,.3,'超温失稳，三层炉棒向外震散，喷出黑烟后重新聚合。','passive',(.3,'炸膛'),(.58,'震退'),(1.05,'降温')),
            c('walk','低温缓行','移动',2.85,-1,'低速漂移，炉棒的回摆幅度很小。'),
            c('sprint','高温疾驰','移动',1.275,-1,'向前压低脸部，白热下层反向拖尾。'),
            c('turn','侧摆追瞄','移动',2.1,-1,'视线先转，炉架侧倾追上，底层最后回正。'),
            c('attack_left','火焰权杖 · 左列点火','普攻',.7,.125,'换成左侧中层，火首随炉架偏转。','attack',(.125,'左列开火')),
            c('attack_move','滑停点射','普攻',1.15,.45,'先减速制动，再压住炉架射击，归队后才继续前倾。','attack',(.3,'悬停'),(.45,'出膛'),(.75,'再加速')),
            c('crit','双棒合燃 · 暴击','普攻',.925,.225,'两根上层炉棒围成聚焦口，合成一枚更大的白热弹。','attack',(.225,'合击')),
            c('q_pair','炽焰三连 · 两层储能','连招',1.025,.1,'两次独立释放接续，上下两层轮流回膛。','q',(.1,'一发'),(.475,'二发')),
            c('q_fan','炽焰三连 · 满储能','连招',1.35,.1,'满储能三次点射，每一发由不同炉棒发力。','q',(.1,'一发'),(.425,'二发'),(.75,'三发')),
            c('vent_move','排热接巡燃','连招',1.525,.25,'排汽后接急转，身后尾烟沿原方向继续飘散。','w',(.25,'排汽'),(.6,'切向疾驰')),
            c('r_cut','焚天熔炉 · 被打断','技能',1.45,.5,'第一轮喷射后突遭打断，炉甲失衡合拢，后续火舌熄灭。','r',(.5,'喷射'),(.825,'打断')),
            c('hurt','炉心失衡','受击',.675,.075,'右侧炉甲先吃力，反侧炉棒延迟补偿。','',(.075,'冲击')),
            c('stun','熄火眩晕','受击',1.9,-1,'公转停滞，头部低垂，炉棒断续下坠。'),
            c('death','炉冷灰落','生死',1.65,.25,'炉棒分层脱落、触地回弹，炉心缩灭。','',(.25,'失稳'),(.95,'散落')),
            c('revive','炉火重燃','生死',1.8,.975,'从残骸重新点亮核心，先收内甲，再抬升外层。','',(.4,'点火'),(.975,'重组')),
            c('recall','归炉封印','回城',3.75,2.775,'炉棒盘旋升高，合成光柱后化为灰烬。回城演示压缩时长。','',(1.,'汇火'),(2.775,'升腾'))
        ]
    if hero!='breeze':
        raise ValueError(hero)
    return [
        c('idle','浮风','待机',3.25,-1,'风裙分三层反向旋卷，眉梢与飘带延后落下。'),
        c('move','乘风','移动',1.6,-1,'风核向前，底部风尾顺势拖在身后。'),
        c('attack','风鸣核 · 右掌','普攻',.65,.125,'右臂轻旋蓄风，风核从掌前弹出，肩膀顺势回收。','attack',(.125,'弹出')),
        c('q','回旋折风刃','技能',1.425,.175,'右手掷出折刃，飞至尽头折返，转体用左手接回。','q',(.175,'离手'),(.575,'折返'),(1.025,'接刃')),
        c('w','涡流反投风幕','技能',2.25,.2,'聚风后向后翻身，气旋扩成球幕，展示两次拦截反击。','w',(.2,'后跃张幕'),(.875,'反投一'),(1.45,'反投二'),(2.,'收幕')),
        c('e','掠隙双风步 · 首段','技能',.95,.075,'贴地化风，风核先抵达，尾涡追上后旋身刹停。','e',(.075,'发力'),(.425,'到位')),
        c('r','风暴眼','技能',1.55,.55,'拔高聚压，风裙逆卷，下压引爆前方落点。','r',(.3,'逆卷'),(.55,'引爆'),(.775,'击飞')),
        c('ready','听风戒备','待机',2.2,-1,'双臂外展，视线先于眉梢扫动。'),
        c('look','掌中微风','待机',3.65,-1,'两手之间来回拨弄一颗小风核，眼神跟随。'),
        c('walk','逆风缓行','移动',2.4,-1,'小幅摆动双腕，底涡落后半拍。'),
        c('sprint','疾风掠行','移动',1.05,-1,'身体压低，双臂向后，风柱形成弯曲尾流。'),
        c('turn','横向折返','移动',1.8,-1,'先侧倾头部，胸腹和风裙依次换向。'),
        c('attack_left','风鸣核 · 左掌','普攻',.725,.125,'左掌从侧下方托起，甩射后前臂顺势上扬。','attack',(.125,'左掌出风')),
        c('attack_move','乘风急停射击','普攻',1.125,.425,'逆向摆尾制动，停稳后射击，再回到前倾姿势。','attack',(.275,'制动'),(.425,'发射')),
        c('crit','聚风重弹 · 暴击','普攻',.9,.25,'双腕合推，风核压缩成密集重弹，反冲抬高肩带。','attack',(.25,'重弹')),
        c('passive','逆风','被动',1.1,.15,'风弹命中后有一束较细回流，表现减速与法力回复。','passive',(.15,'射出'),(.475,'减速'),(.725,'回流')),
        c('q_wall','回旋折风刃 · 碰壁','技能',.975,.175,'短程碰壁提前折返，接刃重心随之提前。','q',(.175,'掷出'),(.35,'碰壁'),(.55,'接刃')),
        c('counter','风幕持续','技能',1.8,-1,'抬起双腕维持球形气流，上下两层反转。','w'),
        c('e_second','掠隙双风步 · 折向','技能',.975,.075,'向左转身侧掠，收紧内侧手臂，再展开风裙。','e',(.075,'折向'),(.425,'刹停')),
        c('e_pair','掠隙双风步 · 连段','连招',1.675,.075,'第一次落地借势折向，第二段逆侧压身。','e',(.075,'第一段'),(.425,'回卷'),(.775,'第二段'),(1.125,'着地')),
        c('r_cut','风暴眼 · 凝聚中断','技能',.95,-1,'蓄压被打断，散风泄回脚下，不出现落点龙卷。','r',(.4,'断风')),
        c('hurt','风壳偏折','受击',.625,.075,'头部偏转，风壳散开又聚拢。','',(.075,'受击')),
        c('stun','乱流眩晕','受击',1.95,-1,'风核偏心转动，头部低垂，两眉一高一低。'),
        c('death','风柱崩解','生死',1.475,.225,'底涡先散，风核和头部失重分落。','',(.225,'失压'),(.9,'落地')),
        c('revive','逐风复起','生死',1.65,.875,'残风由下往上卷回，双臂回到风核旁。','',(.4,'卷起'),(.875,'复位')),
        c('recall','螺旋升空','回城',3.5,2.55,'收臂凝聚，旋身升空留下一道弧形细风。回城时长已压缩。','',(1.25,'束风'),(2.55,'升空'))
    ]


def _ease(t,a,b):
    x=max(0.,min(1.,(t-a)/(b-a)))
    return x*x*(3-2*x)


def _bell(t,a,b,c):
    return _ease(t,a,b)*(1-_ease(t,b,c))


def _hold(t,a,b,c,d):
    return _ease(t,a,b)*(1-_ease(t,c,d))


def _pose(rx=0,ry=0,rz=0,x=0,y=0,z=0,s=1):
    return [rx,ry,rz,x,y,z,*(s if isinstance(s,tuple) else (s,s,s))]


def _fx(p,key,s,x=0,y=0,z=0,rx=0,ry=0,rz=0,shape=(1,1,1)):
    if s>.001:
        p['fx_'+key]=_pose(rx,ry,rz,x,y,z,tuple(max(.001,s*n) for n in shape))


def _pivot(b,n,y):
    b[n]['offset'][1]+=y
    for x in b.values():
        if x['parent']==n:
            x['offset'][1]-=y
    for part in b[n]['boxes']:
        for v in part['v']:
            v[1]-=y


def _arc(parts,r,color,start,sweep,pitch,thick,count=7):
    def pt(i):
        u=i/count
        a=start+sweep*u
        return r*sin(a),pitch*(u-.5),r*cos(a)
    for i in range(count):
        _taper(parts,color,pt(i),pt(i+1),thick*(.13+.87*sin(pi*i/count)),thick*(.13+.87*sin(pi*(i+1)/count)))


def _orb(parts,color,rim):
    _block(parts,color,0,0,0,2.4,2.4,2.4)
    for i in range(4):
        a=i*pi/2
        _taper(parts,rim,(1.4*cos(a),1.4*sin(a),.7),(.45*cos(a),.45*sin(a),4.6),.89,.08)


def _strand(p,col,length=10):
    _taper(p,col,(0,0,0),(0,0,length),1.12,.05)
    _taper(p,col,(.65,-.48,.1),(.17,-.53,length*.68),.46,.02)


def _furnace(b):
    # One slot in the costume is the entire helical housing. Split the housing
    # and give that slot a genuine twelfth articulated rod with its own nozzle.
    shell=b['rod_0_0']['boxes']
    b['rod_0_0']['boxes']=deepcopy(b['rod_0_3']['boxes'])
    halves=[_bone(b,'gate_'+name,'body') for name in ('right','left')]
    for box in shell:
        halves[int(sum(v[0] for v in box['v'])>0)].append(box)
    for k in ('right','left'):
        _pivot(b,'gate_'+k,15)
    _pivot(b,'body',13)
    for l in range(3):
        for i in range(4):
            n=f'rod_{l}_{i}'
            rod=b[n]
            rod['offset']=[0,0,0]
            rod['rotation']=[0,0,0]
            parts=rod['boxes']
            lim=[(min(a),max(a)) for a in zip(*(v for box in parts for v in box['v']))]
            for box in parts:
                for v in box['v']:
                    for j,(lo,hi) in enumerate(lim):
                        v[j]=((v[j]-lo)/(hi-lo)-.5)*(1.33,4.18,1.22)[j]
            for sign in (-1,1):
                _block(parts,COAL,0,sign*1.68,0,1.54,.42,1.43)
                _block(parts,HOT,0,sign*1.99,0,1.27,.2,1.26)
            _block(parts,SUN,.01,.1,-.642,.33,2.31,.13)
            fin=f'fin_{l}_{i}'
            if fin in b:
                b[fin]['offset']=[0,-1.63,0]
            else:
                p=_bone(b,fin,n,(0,-1.63,0))
                _taper(p,SUN,(0,0,0),(0,-1.23,.22),.94,.21)
            _block(b[fin]['boxes'],HOT,0,(-.35 if l==0 else .35),0,1.07,.24,1.07)
    for i in range(3):
        _orb(_bone(b,f'fx_ember_{i}','body'),HOT,FIRE)
        p=_bone(b,f'fx_puff_{i}','body')
        for j in range(4):
            for k in range(2):
                a=j*pi/2+i*.33
                r=10+2*k
                _block(p,('#e7f8ffab','#b7b8c291')[k],r*cos(a),-k*1.6,r*sin(a),2+k,2+k,2+k)
        p=_bone(b,f'fx_smoke_{i}','body')
        for j in range(3):
            _block(p,'#52474b89',j*.78,-j*1.18,.4*j,1.9-j*.21,2.3-j*.31,1.7)
    for j in range(5):
        p=_bone(b,f'fx_plume_{j}','body')
        _taper(p,SUN,(0,0,0),(0,0,-9),1.3,3.35)
        _taper(p,FIRE,(0,0,-8.5),(.45,-1.12,-21),3.6,.08)
        _taper(p,HOT,(0,-.47,-4),(-.54,-2.52,-16),2.24,.08)
        _taper(p,'#ff9843a8',(0,.48,-6.1),(1.52,.81,-18.4),2.48,.05)
        _taper(p,'#ff724898',(0,.07,-7),(-1.61,-.14,-17.2),2.68,.11)
    p=_bone(b,'fx_guard','body')
    _block(p,COAL,0,0,0,4,3.65,3.42)
    _block(p,SUN,0,-1.33,0,4.36,.46,3.83)
    _block(p,FIRE,0,.25,-1.8,3.3,.84,.2)
    for sign in (-1,1):
        _block(p,HOT,sign*.84,.1,-1.98,.92,.52,.18)
        _taper(p,SUN,(sign*1.44,-1.46,0),(sign*2.03,-3.58,0),.94,.13)
        _taper(p,FIRE,(sign*1.15,1.92,-.2),(sign*.79,5.1,.39),1.36,.06)
    p=_bone(b,'fx_flash','core')
    _block(p,HOT,0,0,0,3,4.6,3)
    for j in range(4):
        a=j*pi/2
        _taper(p,SUN,(1.51*cos(a),1,1.51*sin(a)),(2.19*cos(a),-4.42,2.19*sin(a)),.87,.09)


def _wind(b):
    # Keep the three wind layers independent of the flipping torso.
    _pivot(b,'body',7.4)
    # The breastplate is attached to the wind heart; it falls with it.
    badge=_bone(b,'heart_badge','core',(0,.02,0))
    badge.extend(b['body']['boxes'])
    b['body']['boxes']=[]
    for i in range(3):
        v=b['vortex_'+str(i)]
        v['parent']='root'
        v['offset'][1]-=16.6
    parts=b['head']['boxes']
    for side,s,i in [('right',-1,13),('left',1,6)]:
        for bone,box,x,y,z in [('brow',parts[i],s*1.88,-1.9,-3.1),('streamer',parts[i+2],s*3.6,-4,-.21)]:
            out=_bone(b,bone+'_'+side,'head',(x,y,z))
            for v in box['v']:
                v[0]-=x
                v[1]-=y
                v[2]-=z
            out.append(box)
        arm=b['arm_'+side]['boxes']
        wrist=_bone(b,'wrist_'+side,'arm_'+side,(2*s,3.07,-1.05))
        for box in arm[3:]:
            for v in box['v']:
                v[0]-=2*s
                v[1]-=3.07
                v[2]+=1.05
            wrist.append(box)
        del arm[3:]
    b['head']['boxes']=[v for i,v in enumerate(parts) if i not in (6,8,13,15)]
    p=_bone(b,'fx_windcore','root')
    _orb(p,AIR,AQUA)
    _arc(p,1.96,SKY,0,5.2,.85,.47,8)
    p=_bone(b,'fx_blade','root')
    _block(p,DEEP,0,0,0,1.36,.8,1.33)
    _block(p,AQUA,0,0,0,.86,1.3,.87)
    for j in range(3):
        a=j*TAU/3
        _taper(p,SKY,(0,0,0),(3.38*sin(a),.15,3.38*cos(a)),.82,.42)
        _arc(p,3.4,AIR,a-.2,1.75,.56,.76)
        _arc(p,2.78,AQUA,a,1.24,.25,.43,4)
    for i in range(3):
        p=_bone(b,f'fx_wall_{i}','root')
        for j in range(3):
            _arc(p,1,('#a1fbffb0','#8dc8ff9c','#e1ffffc9')[i],j*TAU/3,1.48,.39,.06,6)
        p=_bone(b,f'fx_column_{i}','root')
        for j in range(2):
            _arc(p,1,('#79d2e6bf','#b2eef5d2','#e4ffffd8')[i],j*pi,3.38,1.04,.21,9)
            _arc(p,.82,AQUA,j*pi-.21,2.85,.72,.075,6)
        p=_bone(b,f'fx_wake_{i}','root')
        _strand(p,('#9cbdddae','#8befecbd','#c2ffffcc')[i],11+i)
    p=_bone(b,'fx_return','root')
    _arc(p,3.4,AQUA,-1.85,3.6,1.1,.76,9)
    _arc(p,2.92,AIR,-1.8,3.3,.31,.41,8)
    _orb(_bone(b,'fx_incoming','root'),SUN,'#cd613b')
    p=_bone(b,'fx_debris','root')
    for j in range(7):
        a=j*TAU/7
        _block(p,(SKY,'#9f7860',DEEP)[j%3],sin(a)*4,(j%3)*1.6,cos(a)*4,.9,1.25,.87)


def equip(hero,bones):
    {'blaze':_furnace,'breeze':_wind}[hero](bones)


def _drift(key,t,d):
    # The carrier motion comes to rest briefly for a walking basic attack.
    u=t/d
    loop=key in LOOPS
    p=TAU*u if loop else 0
    phase=sin(p)
    speed=GAITS.get(key,0)
    if key=='attack_move':
        speed=_hold(t,0,.1,.14,.27)+_hold(t,.68,.87,d-.14,d)
    side=sin(p) if key=='turn' else 0
    turn=sin(p+.45) if key=='turn' else 0
    scan=sin(p)*sin(p*.5)**2 if key=='look' else 0
    hurt=_bell(t,0,.075,.36)-.39*_bell(t,.18,.4,.65) if key=='hurt' else 0
    daze=key=='stun'
    recall=_hold(t,0,1.6,d-.88,d) if key=='recall' else 0
    rise=_bell(t,1.6,d-.87,d) if key=='recall' else 0
    z=.4*phase+hurt*1.42
    lift=phase*(.82+.24*speed) +.27*sin(2*p) + .48*speed -(1.21+.35*sin(3*p))*daze+5.4*rise
    x=.51*phase+2.22*side-1.68*hurt
    yaw=5*phase+21*turn+11*scan-17*hurt
    roll=1.65*phase+13*side+13*hurt+12*daze*sin(p)
    pitch=1.72*sin(2*p)+7.7*speed-10*hurt+7*daze
    return p,speed,side,turn,scan,hurt,daze,recall,rise,x,lift,z,yaw,roll,pitch



def _collapse(k,t,d):
    if k=='death': return t/1.65
    if k=='revive': return 1-t/d
    return 0


def _fire(k,t,d,b,o):
    p,v,lat,turn,look,hurt,daze,rec,up,x,h,z,ya,rl,pt=_drift(k,t,d)
    dead=_collapse(k,t,d)
    down=_ease(dead,.08,.72)
    hot=k=='hot'
    ready=k=='ready'
    vent=k in ('w','vent_move')
    burst=k=='passive'
    summon=k=='e'
    ult=k in ('r','r_cut')
    crash=_bell(t,.81,.94,1.32) if k=='r_cut' else 0
    pressure=_bell(t,0,.19,.34) if vent or burst else 0
    steam=_bell(t,.21,.36,.93) if vent else 0
    blow=_bell(t,.25,.39,1.05) if burst else 0
    cast=_hold(t,.035,.49,1.29,1.87) if summon else 0
    brace=_hold(t,.05,.4,d-.51,d-.015) if ult else 0
    fire=sum(_bell(t,a-.04,a+.055,a+.29) for a in ((.5,1,1.5,2) if k=='r' else (.5,))) if ult else 0
    embers={'attack':[(.125,0,0)],'attack_left':[(.125,1,1)],'attack_move':[(.45,0,0)],
            'crit':[(.225,0,0),(.225,0,1)],'q':[(.125,1,0)],
            'q_pair':[(.10,0,1),(.475,1,0)],'q_fan':[(.1,0,0),(.425,1,1),(.75,2,0)]}.get(k,())
    strike=sum(_bell(t,max(0,a-.05),a+.045,a+.24) for a,_,_ in embers)
    cock=sum(_bell(t,max(0,a-.20),a-.03,a+.06) for a,_,_ in embers)
    aim=sum((1 if i else -1)*_bell(t,max(0,a-.19),a,a+.33) for a,l,i in embers)
    surge=_hold(t,.33,.62,.87,d) if k=='vent_move' else 0
    heat=(hot+.64*burst*_hold(t,0,.15,.29,.65)+.65*brace+.3*cast+.28*fire)
    shake=heat*sin(19*p if hot else t*57)
    rise=(1.55*steam+1.42*blow+brace*.94+cast*.7+2.1*surge-.93*pressure)
    h+=rise+.11*shake+1.4*hot+.9*ready
    ya+=9*aim+21*surge+4*crash+3*shake
    rl+=6*aim-14*surge+10*crash
    pt+=4.3*cock-5.3*strike-9*fire+5.3*brace-10*blow+16*surge-8*crash
    z+=1.31*strike-.93*cock+1.67*fire+1.55*crash-2.81*surge
    o['body']=_pose(pt,ya,rl,x,-4.18-h,z)
    o['head']=_pose(-.75*pt+15*daze+3*look-4*strike-13*fire-6*blow+21*down,
                    -.56*ya+28*look+8*turn+13*down,-.74*rl+11*look+8*daze*sin(2*p)-9*down,
                    -2.2*down,-.49*sin(2*p)-brace-.9*steam+21.27*down-.92*_bell(dead,.59,.72,.84),-2.1*down)
    o['crown_fire']=_pose(4*v,0,5*sin(2*p),0,-.32*fire,0,(1,1+.13*sin(3*p)+.42*heat+.16*strike,1))
    o['face_fire']=_pose(s=(1,1+.11*heat+.05*strike,1))
    spin=p*(3 if hot else 2 if k in ('ready','sprint') else 0 if daze else 1)
    if k=='recall': spin=2*TAU*_ease(t,0,d)
    throat=1+.074*sin(2*p)+.33*heat+.21*strike+.47*cast+.26*blow+.35*rec
    o['core']=_pose(2*shake,12*sin(2*p),4*aim,0,-1.27*brace-.55*cast+.46*sin(p),
                    -2.72*brace-1.11*cast-1.92*strike,throat*(1-.997*_ease(dead,.14,.57)))
    flash=.55*hot+.87*brace+.56*blow+.49*strike+.64*cast+.62*rec+.71*_bell(dead,.05,.16,.34)
    _fx(o,'flash',flash,ry=degrees(2*spin)+22*fire)
    for sign,name in ((-1,'right'),(1,'left')):
        o['gate_'+name]=_pose(-3*strike,sign*(18*brace+4*steam),-sign*(15*brace+7*blow),
                                sign*(4.2*brace+1.3*steam+2.5*blow),-1.4*brace+.16*sin(p),1.9*brace,
                                1-.99*_ease(dead,.16,.64))
    for l in range(3):
        for i in range(4):
            idx=4*l+i
            phase=(i-.5)*pi/2+l*.11
            ang=phase+(-1 if l==1 else 1)*spin+.075*sin(2*p+phase)+.06*shake
            s=1 if i in (1,2) else -1
            r=(8.35,8.56,6.98)[l]+.28*sin(p+phase)+.91*hot+1.28*heat+1.58*rec-1.37*pressure
            wave=_bell(t,.21+.026*l,.37+.026*l,.91+.08*l) if vent else blow*1.43
            r+=4.1*wave+1.4*hurt*s
            rx=8*cos(ang)+7*heat+3.4*sin(2*p+phase)+13*wave
            rz=7*sin(ang)-12*heat*s-9*wave*s
            xx=r*sin(ang)
            yy=(-6.39,.46,7.45)[l]+.37*sin(2*p+phase)+.2*cos(p-l)+.77*wave*(l-1)-3.2*rec
            zz=-r*cos(ang)+l*.65*v
            if k=='look' and idx==0:
                inspect=_hold(t,.65,1.41,1.92,2.57)
                yy-=5.66*inspect
                zz-=2.1*inspect
                rx+=27*inspect
            if ult:
                open_=_hold(t,.04+.023*l,.35+.035*l,d-.48+.025*l,d-.12+.025*l)
                xx+=open_*(s*(10.1+1.32*l+fire)-xx)
                zz+=open_*((-4.55 if i<2 else 4.1)+.81*fire-zz)
                yy+=open_*((l-1)*5.55-1.3-yy)
                rz+=s*open_*(l-1)*28
                rx+=open_*(21 if i<2 else -16)
            if summon and l==1 and i<2:
                xx+=cast*(s*3.35-xx)
                yy+=cast*(-.4+.44*sin(10*t)-yy)-2.95*_bell(t,.1,.3,.5)
                zz+=cast*(-23-zz)
                rz+=s*17*cast
            for j,(a,level,index) in enumerate(embers):
                if level!=l or index!=i: continue
                hold=_hold(t,max(0,a-.22),a,a+.082,a+.41)
                kick=_bell(t,a,a+.064,a+.23)
                dx=(2.1 if k=='crit' else 4.44)*s
                dy=-1 if k=='crit' else (l-1)*3.15-.73
                xx+=(dx-xx)*hold
                yy+=(dy-yy)*hold
                zz+=(-11.83+1.6*kick-zz)*hold
                rx+=(90-rx)*hold
                rz*=1-hold
                if k=='crit' and j==1: continue
                travel=_ease(t,a,a+.355)
                sc=_hold(t,max(0,a-.063),a+.015,a+.18,a+.38)
                _fx(o,'ember_'+str(j),sc*(1.56 if k=='crit' else 1),0 if k=='crit' else dx*(1-.66*travel),
                    dy-travel*.81,-14.95-19*travel,rz=480*travel,shape=(1,1,1+travel))
            ry=0
            if dead:
                fall=_ease(dead,.087+.014*l,.53+.025*(idx%4)+.066*l)
                hop=_bell(dead,.5+.062*l,.63+.067*l,.79+.061*l)
                theta=(i-.5)*pi/2+(l-1)*pi/6+.1
                radius=10.5+2.95*l
                xx+=(sin(theta)*radius-xx)*fall
                zz+=(-cos(theta)*radius-zz)*fall
                yy+=(14.41-yy)*fall-1.84*hop
                rx+=(90-rx)*fall+8*hop
                ry=-degrees((theta+pi)%TAU-pi)*fall
                rz*=1-fall
            o[f'rod_{l}_{i}']=_pose(rx,ry,rz,xx,yy,zz)
            o[f'fin_{l}_{i}']=_pose(0,13*sin(2*p+phase),s*(25*wave+14*brace+9*heat),s=1+.51*heat)
    if summon:
        _fx(o,'guard',cast,0,-.3+.41*sin(10*t),-23+_bell(t,1.1,1.16,1.33),ry=7*sin(8*t))
        _fx(o,'ember_0',_hold(t,1.04,1.12,1.27,1.51),0,.1,-25-11*_ease(t,1.1,1.47),rz=t*480)
    for i in range(3):
        if vent:
            a=.23+.045*i
            u=_ease(t,a,a+.5)
            _fx(o,f'puff_{i}',_hold(t,a,a+.09,a+.32,a+.68)*(.68+u),0,1-4*u,0,ry=18*u)
        a=(t/d+i*.33)%1
        if burst or dead: a=(dead-.18-.05*i)/.61 if dead else (t-.25-.05*i)/.86
        scale=sin(pi*a)**2 if 0<a<1 else 0
        power=1.24 if dead or burst else .4 if hot else .28 if k=='idle' else 0
        _fx(o,'smoke_'+str(i),scale*power,(i-1)*3.55,-8-8*a,3.4+3*a,ry=147*a)
    if ult:
        for j in range(5):
            dt=t-.45-.014*abs(j-2)
            period=dt%.5
            life=_hold(dt,0,.12,.21 if k=='r_cut' else 1.58,.365 if k=='r_cut' else 1.84)
            reach=.72+.55*sin(period*pi*2)**2
            _fx(o,'plume_'+str(j),life,0,1.34,-2.74,rx=pt+3.55*sin(18*t+j),ry=(j-2)*20.5,
                shape=(1.05,.86+.38*fire,reach))


def _point(b,p,k,v):
    """Track an effect to the animated wrist while the torso banks and rises."""
    x,y,z=v
    while k:
        bone=b[k]
        a=p.get(k,(0,0,0,0,0,0,1,1,1))
        x,y,z=x*a[6],y*a[7],z*a[8]
        rx,ry,rz=map(radians,a[:3])
        y,z=y*cos(rx)-z*sin(rx),y*sin(rx)+z*cos(rx)
        x,z=x*cos(ry)+z*sin(ry),z*cos(ry)-x*sin(ry)
        x,y=x*cos(rz)-y*sin(rz),x*sin(rz)+y*cos(rz)
        x+=a[3]+bone['offset'][0]
        y+=a[4]+bone['offset'][1]
        z+=a[5]+bone['offset'][2]
        k=bone['parent'] if bone['parent']!='root' else None
    return x,y,z


def _air(k,t,d,b,o,hands_only=False):
    p,v,lat,turn,look,hurt,daze,rec,up,x,h,z,ya,rl,pt=_drift(k,t,d)
    dead=_collapse(k,t,d)
    down=_ease(dead,.13,.67)
    ready=k=='ready'
    charge=k in ('r','r_cut')
    blade=k in ('q','q_wall')
    wall=k in ('w','counter')
    dash=k in ('e','e_second','e_pair')
    a={'attack':.125,'attack_left':.125,'attack_move':.425,'crit':.25,'passive':.15}.get(k,0)
    throwing=a or (.175 if blade else 0)
    side=1 if k=='attack_left' else -1
    rev=.35 if k=='q_wall' else .575
    catch=.55 if k=='q_wall' else 1.025
    load=_bell(t,max(0,throwing-.23),throwing-.045,throwing+.022) if throwing else 0
    whip=_bell(t,max(0,throwing-.1),throwing+.015,throwing+.29) if throwing else 0
    reach=_hold(t,max(0,throwing-.15),throwing,throwing+.066,throwing+.37) if throwing else 0
    recv=_bell(t,rev,catch,catch+.33) if blade else 0
    catchRoll=_bell(t,catch-.05,catch+.095,catch+.39) if blade else 0
    flip=_ease(t,.21,.72) if k=='w' else 0
    deploy=_hold(t,.13,.32,1.89,2.18) if k=='w' else 1 if k=='counter' else 0
    recoil=_bell(t,.15,.46,.82) if k=='w' else 0
    evade=_hold(t,.17,.58,1.58,2.23) if k=='w' else 0
    q=_bell(t,0,.41,.63) if charge else 0
    surge=_bell(t,.45,.6,1.0) if k=='r' else 0
    fade=_bell(t,.4,.52,.94) if k=='r_cut' else 0
    thrust=curl=slide=lean=brake=0
    if dash:
        for start,sign in ([(0,-1),(.7,1)] if k=='e_pair' else [(0,1 if k=='e_second' else -1)]):
            dt=t-start
            press=_hold(dt,.02,.115,.306,.455)
            slow=_bell(dt,.325,.454,.685)
            thrust+=press
            brake+=slow
            lean+=sign*(press-.71*slow)
            slide+=sign*_hold(dt,.064,.436,.49,.91)
            curl+=sign*_ease(dt,.265,.685)
    arc=_bell(t,.01,.465,.935) if dash else 0
    if k=='e_pair': arc=.84*_hold(t,.02,.42,1.23,d)
    x+=slide*(11.4 if k=='e_second' else 8.25)+1.9*lean+1.28*side*load
    z+=evade*8.5-arc*12.4+recoil*2.15+whip*.91
    ya+=side*(26*load-17*whip)+31*recv-18*catchRoll+360*curl+360*(_ease(t,.52,2.96) if k=='recall' else 0)
    rl+=side*(6*load-8*whip)-14*recv+16*lean-7*fade+6*rec
    pt+=9*load-7*whip+6*recv+21*thrust-11*brake-11*q+12*surge-8*fade
    h+=6.24*q-1.32*surge+7.1*recoil-1.86*thrust+1.14*brake+.94*recv+.71*ready
    o['body']=_pose(pt-360*flip,ya,rl,x,-3.65-h,z)
    o['head']=_pose(-.72*pt+11*daze+13*surge+4*look+18*down,
                    -.42*(ya-360*curl)+6*turn+17*look+13*whip-21*recv-8*down,
                    -.54*rl-8*daze*sin(2*p)+21*down,
                    1.76*down,-.48*sin(p)-1.11*q+23.54*down-1.72*_bell(dead,.55,.68,.8),-.48*whip-3.91*down)
    o['core']=_pose(.55*rl,-8*sin(p)-39*deploy,7*load,0,.24*sin(p)+17.86*down,6.1*down,
                    1+.043*sin(2*p)+.18*q-.18*thrust+.14*load-.48*down)
    for s,n in ((-1,'right'),(1,'left')):
        active=1 if k=='crit' or s==side else 0
        grab=recv if s==1 else 0
        play=(_hold(t,0,.66,d-.68,d)*(.6-.39*s*cos(p))) if k=='look' else 0
        armOut=active*reach+grab+.52*play
        drop=_ease(dead,.1,.61+(s+1)*.041)
        pull=active*load
        o['brow_'+n]=_pose(0,0,s*(8*ready+7*reach-11*play+9*surge+11*daze*s),
                          0,-.21*sin(p+s*.6)-.43*play+.32*reach,0)
        o['streamer_'+n]=_pose(-10*v-18*thrust+6*sin(2*p-.4*s)-14*surge,4*s*turn,6*s*q)
        clasp=reach if k=='crit' else 0
        o['arm_'+n]=_pose(7+5*sin(p+.74*s)+12*v+27*thrust-75*armOut+20*pull-37*deploy-25*q-44*surge+
                           14*rec+19*daze+12*drop,
                           s*(11*armOut+8*play-11*pull+15*q+21*clasp),
                           -s*(7+5.2*cos(p+s)+10*ready+24*deploy+10*thrust+28*q+18*recv+8*play+28*drop),
                           s*(1.27+1.11*deploy+1.23*armOut+1.98*drop-clasp),-.31*sin(p+s)-1.18*q+(14.9+.035*(s+1))*drop,
                           .7*v-1.63*armOut+1.78*drop)
        o['wrist_'+n]=_pose(-14*pull+31*armOut-12*deploy-15*q+22*surge+16*drop,
                             s*(5*sin(2*p)+8*armOut+18*deploy+13*rec+34*clasp),s*(8*sin(p+.54*s)+21*grab+19*play))
    if hands_only:
        return o
    spin=p*(.55 if daze else 3 if k=='sprint' else 2)
    if daze: spin=.54*sin(2*p)
    if k not in LOOPS:
        spin=TAU*(max(1,round(d*1.17))*t/d)
    if charge: spin=-TAU*(_ease(t,0,.55)+_ease(t,0,d))
    for i in range(3):
        lag=(i+1)/3
        vx=x-lag*(2.61*lat+5.42*lean+1.5*hurt)+.41*sin(p-i*.91)
        vy=-3.65-h+lag*(1.31*v+4.15*q+3.74*recoil)+.29*sin(p-i*.75)
        vz=z+lag**1.5*(5.14*v+11.2*thrust-4*brake-4*recoil)+1.4*lag*whip
        scale=(1+(.18+.17*lag)*deploy+.16*ready-.24*thrust+.27*brake+.18*surge-.12*q)
        dissolve=_ease(dead,.07+.06*(2-i),.44+.06*(2-i))
        size=max(.001,scale*(1-dissolve))
        angle=(-1 if i==1 else 1)*(degrees(spin)*(1+.5*(i%2) if k in LOOPS and k!='sprint' else 1)+26*i)
        if k=='sprint': angle+=i*degrees(p)
        o['vortex_'+str(i)]=_pose(6*v+13*thrust-8*brake+2*sin(p-i*.74),angle,
                                   11*lean+4*lat+5*sin(p-i*.45),vx,vy,vz,
                                   (size,max(.001,size*(1-.23*deploy-.15*thrust)),size))
        wake=max(.36 if k=='sprint' else 0,thrust+.42*brake,up*.69)
        _fx(o,'wake_'+str(i),wake,vx+(i-1)*3.95,vy-11.1+i*2.5,vz+3.9,
            rx=8*i-11,ry=-17*lean,shape=(.8,1,1.27))
    def palm(n,when=t):
        pose=o if when==t else _air(k,when,d,b,{},True)
        return _point(b,pose,'wrist_'+n,(0,2.24,-6.03))
    if throwing or k=='look':
        # Sample the actual release and catch sockets once per simulation
        # frame. Recoil must not pull a released projectile back to the hand.
        release=min(t,throwing) if throwing else t
        src=palm('left' if side==1 else 'right',release)
        if k=='crit':
            src=tuple((u+w)*.5 for u,w in zip(src,palm('left',release)))
        if k=='look':
            a=sin(p)**2
            src=tuple((1-a)*u+a*w for u,w in zip(palm('right'),palm('left')))
            _fx(o,'windcore',.74*_hold(t,0,.55,d-.55,d),src[0],src[1]-4-3.5*a,src[2],rz=degrees(2*p))
        elif blade:
            dst=palm('left',max(t,catch))
            out=_ease(t,.175,rev)
            back=_ease(t,rev,catch)
            path=out-back
            s=_hold(t,.015,.175,catch,catch+.155)
            xx=(src[0]*(1-back)+dst[0]*back)*(1-path)
            yy=(src[1]*(1-back)+dst[1]*back)*(1-path)-path*18.1
            zz=(src[2]*(1-back)+dst[2]*back)*(1-path)-path*(21.5 if k=='q_wall' else 34)
            _fx(o,'blade',s,xx,yy,zz,rx=8+14*back,ry=1100*t,rz=-19*sin(TAU*out)+14*back)
            _fx(o,'return',.79*_bell(t,rev-.06,rev+.04,rev+.17),xx,yy,zz,ry=180)
        else:
            fly=_ease(t,a,a+.339)
            s=_hold(t,max(0,a-.17),a,a+.244,a+.4)
            _fx(o,'windcore',s*(1.48 if k=='crit' else 1),src[0]*(1-.83*fly),src[1]-1.88*fly,
                src[2]-23*fly,rz=680*fly,shape=(1,1,1+.29*fly))
            if k=='passive':
                back=_ease(t,.475,.75)
                _fx(o,'return',.78*_hold(t,.435,.485,.724,.89),0,-17.4,-31+26*back,rz=220*back)
    if wall:
        for i in range(3):
            u=(-1 if i==1 else 1)
            s=(12.5 if i==1 else 10.3)*deploy
            _fx(o,'wall_'+str(i),s,x,-15.1+(i-1)*6.7,z,rx=u*12,ry=degrees(spin)*u,
                rz=12*sin((2*p if k=='counter' else t*6)+i))
        if k=='w':
            for stamp,sign in ((.875,-1),(1.45,1)):
                ft=t-stamp
                if -.29<ft<.31:
                    px=x+sign*5
                    _fx(o,'incoming',_hold(ft,-.29,-.2,-.01,.048),px,-14.7,z-12-18*(1-_ease(ft,-.29,0)),ry=180)
                    _fx(o,'return',1.23*_hold(ft,-.02,.038,.17,.31),px,-14.7,z-11-20*_ease(ft,0,.29),ry=180,rz=sign*17)
    if k=='r' or rec:
        dt=(t-.55) if k=='r' else (t-1.41)*.55
        for i in range(3):
            u=dt-.044*i
            scale=_hold(u,-.13,.105,.4,.81)
            height=-3.77-i*5.87
            _fx(o,'column_'+str(i),scale*(4.3+2.37*i),0,height,-22 if k=='r' else 0,
                ry=dt*730+121*i,shape=(1,1.24-i*.14,1))
        if k=='r':
            _fx(o,'debris',_hold(dt,0,.16,.57,.9),0,-3-18*_bell(dt,0,.37,.91),-22,ry=dt*410)


def sample(hero,key,t,duration,bones):
    if hero not in HEROES:
        raise ValueError(hero)
    if key in LOOPS and t>=duration-1e-8:
        t=0.
    o={k:HIDE.copy() for k in bones if k.startswith('fx_')}
    (_fire if hero=='blaze' else _air)(key,t,duration,bones,o)
    return o
