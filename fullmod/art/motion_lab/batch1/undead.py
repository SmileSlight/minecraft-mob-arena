"""Two original heavy unarmed rigs. Authoring units are pixels, degrees and seconds.

The review stage compresses spell distances to keep the actor and the point of
contact readable. The events and repeated pulses follow the champion catalogue.
Feet are solved against local ground targets. Arms have independent elbow and
wrist planes so the silhouettes can be edited without moving the torso.
"""
from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, sqrt, tau
from weapons import _bone, _block, _taper


SIDES = ((-1, 'right'), (1, 'left'))
OFF = (0, 0, 0, 0, 0, 0, .001, .001, .001)


def _joint(bones, parent, child, selected, pivot):
    boxes = bones[parent]['boxes']
    new = _bone(bones, child, parent, pivot)
    chosen = [boxes[i] for i in selected]
    for box in chosen:
        boxes.remove(box)
        for v in box['v']:
            for i in range(3):
                v[i] -= pivot[i]
        new.append(box)


def equip(hero, bones):
    z = hero == 'zombie'
    if not z and hero != 'husk':
        raise ValueError(hero)
    dark, mid, light = ('#3f5241', '#94c663', '#dcf9ab') if z else ('#965032', '#eda14a', '#ffeb9b')
    for s, side in SIDES:
        # Set the pivot outside the heavy collar. Keep a narrow lap at the seam.
        bones[side+'_arm']['offset'][0] = s * (6.73 if z else 5.95)
        # Bridge the shoulder seam at full abduction. Trim the medial plates
        # so they clear the jaw when he cranes his neck to either side.
        if z:
            _taper(bones['body']['boxes'],'#485a41',(s*3.8,2.1,0),
                   (s*6.73,2.1,0),3.17,2.44)
            for piece in bones[side+'_arm']['boxes']:
                for v in piece['v']:
                    if s*v[0] < 0:
                        v[0] *= .79
        else:
            _taper(bones['body']['boxes'],'#553225',(s*3.64,2.1,0),
                   (s*6.09,2.1,0),2.77,2.1)
        shin = bones[side+'_shin']['boxes']
        if z:
            # The baked toe cap was split across both sides of the ankle.
            # Keep the entire cap on the foot to avoid driving it into the floor.
            for piece in shin[4:]:
                for v in piece['v']:
                    v[1] -= 4
                bones[side+'_foot']['boxes'].append(piece)
            del shin[4:]
        for piece in shin:
            for v in piece['v']:
                if v[1] > 3.55:
                    amount = min(1.,(v[1]-3.55)/.46)
                    v[0] *= 1-.16*amount
                    v[2] *= 1-.24*amount
        if not z:
            hand = side+'_hand'
            for i in reversed(range(3)):
                pair = [8 + i*2, 9 + i*2]
                pts = bones[hand]['boxes'][pair[0]]['v']
                _joint(bones, hand, side+'_claw_'+str(i), pair,
                       (sum(p[0] for p in pts)/8, .48, -1.4))
            # Hang the kilt from the belt, rather than the pitching rib cage.
            for i in range(2):
                b = bones[f'ragged_skirt_{side}_{i}']
                b['parent'] = 'hips'
                b['offset'][1] -= 12
        p = _bone(bones, 'fx_cut_'+side, 'root')
        for i in range(3):
            x = (i-1)*1.14
            y = abs(i-1)*.55
            _taper(p, light, (x,y-4.7,-.25), (x*.96,y,-1.1), .025, .39)
            _taper(p, mid, (x*.96,y,-1.1), (x+s*.44,y+3.2,0), .4, .03)
        p = _bone(bones, 'fx_eye_'+side, 'head')
        _block(p, light, s*(1.92 if z else 1.47), -4.04, -3.94 if z else -3.8, 1.28, .45, .18)
    if z:
        _joint(bones, 'head', 'mandible', (4, 5, 14), (0, -1.21, -2.72))
        jaw = bones['mandible']['boxes']
        _block(jaw, '#3f5037', 0, .88, -.95, 3.58, .73, 1.12)
        for i in (-1, 1):
            _taper(jaw, '#d5cb99', (i*1.22,.67,-1.25), (i*1.13,-.19,-1.45), .42, .12)
            _taper(bones['head']['boxes'], '#e5dcab', (i*.59,-1.76,-3.9), (i*.55,-1.03,-4.04), .37, .18)
        for i in range(3):
            # Reduced corpse guards, individually emerging with bent reaching arms.
            p = _bone(bones, f'fx_guard{i}', 'root')
            _block(p, '#304634', 0, -4, 0, 3.95, 5.6, 2.3)
            _block(p, '#62815a', 0, -8.53, -.48, 4.7, 4.23, 4.22)
            _block(p, '#343e35', 0, -10.16, -.48, 5, 1.44, 4.45)
            _block(p, '#987350', 0, -10.07, -2.81, .47, 1.65, .32)
            _block(p, '#26302b', 0, -7.17, -2.66, 1.44, .56, .31)
            for s, side in SIDES:
                _block(p, light, s*1.08, -8.63, -2.69, .86, .41, .29)
                _taper(p, '#202e2c', (s*.98,-1.6,0),(s*1.31,0,s*.36),1.75,1.42)
                _taper(p, '#435447', (s*1.95,-6.75,0),(-s*1.88,-2.08,-1.5), .5, .32)
                arm = _bone(bones,f'fx_guard{i}_{side}', f'fx_guard{i}', (s*2.49,-5.8,0))
                _taper(arm, '#577755', (0,0,0), (s*.14,-.1,-3), 1.58, 1.32)
                _block(arm, '#92a068', s*.14, -.26,-3.53, 1.21, 1.08, 1.8)
        for s, side in SIDES:
            p = _bone(bones, 'fx_grave_'+side, 'root')
            _taper(p, '#415442', (s*.8,0,0), (0,-4,0), 3.22, 2.2)
            _block(p, '#738754', 0,-4,0, 2.36, 2.43, 4.1)
            for i in (-1,0,1):
                _taper(p, '#aabb78', (0,-4.6,1.4*i), (-.48*s,-7+abs(i)*.65,1.5*i), .98,.71)
                _taper(p, light, (-.48*s,-7+abs(i)*.65,1.5*i), (-s*2.31,-8+abs(i)*.5,1.19*i), .74, .07)
        p = _bone(bones,'fx_fault','root')
        for s in (-1,1):
            for j in range(5):
                a,b = -4.1*j, -4.1*(j+1)
                x,y = 3+(j%2)*1.3, 3+((j+1)%2)*1.3
                _taper(p, dark, (x*s,0,a),(y*s,0,b),.98,.82)
                _taper(p, mid, (x*s,-.38,a),(y*s,-.38,b),.53,.33)
                _taper(p, '#715e44', (x*s,-.27,a), ((x+1.2)*s,-1.5-(j%2),a+.6), 1.72,.34)
    else:
        p = _bone(bones, 'fx_wound', 'root')
        for s in (-1,1):
            _taper(p, '#b43c31', (-s*1.64,-1.9,0),(s*1.64,1.88,0), .62,.28)
            _taper(p, '#ffce73', (-s*1.64,-1.9,-.31),(.1*s,.14,-.31),.24,.06)
        p = _bone(bones, 'fx_sink', 'root')
        for i in range(12):
            a,b = tau*i/12,tau*(i+.94)/12
            _taper(p, ('#ce8f51','#96613c','#70402f')[i%3],
                   (7*cos(a),0,7*sin(a)), (7*cos(b),0,7*sin(b)), 1.35,.87)
            _taper(p, '#f6bf65', (6*cos(a),-.32,6*sin(a)),(3*cos(b),-.19,3*sin(b)),.76,.15)
            _taper(p, '#75462e', (4*cos(a),.12,4*sin(a)),(4*cos(b),.12,4*sin(b)), 1.39,.97)
        p = _bone(bones, 'fx_sun', 'chest')
        for s in (-1,1):
            for i in range(3):
                _taper(p, light,(s*.83,-6+i*1.2,-3.68),(s*3.4,-7+i*.9,-3.58), .4,.12)
    # Short suspended flakes, an open spiral broken into independently timed ribbons.
    for j in range(4):
        p = _bone(bones,f'fx_ridge{j}', 'root')
        for i in range(5):
            a,b = .258*i,.258*(i+1)
            _taper(p,(dark,mid,light,mid,dark)[i],
                   (10*cos(a),-.43*i,10*sin(a)),(10*cos(b),-.43*(i+1),10*sin(b)),
                   (.04,.31,.49,.55,.37)[i],(.31,.49,.55,.37,.04)[i])
    for j in range(8):
        p = _bone(bones,f'fx_grit{j}','root')
        _block(p, (light,mid,dark,mid)[j%4], 0,0,0,.75,.66,1.14)
        _block(p, (mid,light)[j%2], .39,-.92,.66,.32,.32,.38)


def clips(hero):
    z = hero == 'zombie'
    out = []

    def add(k, name, group, dur, cue, skill='', contact=-1, *marks, loop=False):
        out.append(dict(id=k, name=name, group=group, duration=dur, cue=cue,
                        skill=skill, contact=contact, marks=list(marks), loop=loop))

    add('idle', '垂颈寻声' if z else '守陵静息', '待机', 3.45 if z else 3.85,
        '左肩先塌，垂腕和下颌晚半拍跟上。' if z else '胸廓向上提，三根枯爪缓慢合拢。',loop=True)
    add('move', '沉步索敌' if z else '踏砂行进', '移动', .85 if z else .8,
        '一脚重踏，一脚拖地，双臂保持不同高度。' if z else '髋带步，肩线反扭，裙摆随腿展开。',loop=True)
    if z:
        add('attack','腐皮尸爪 · 右拍','普攻',.825,'肩先提，掌根斜压，指尖沿斜线扣下。','attack',.3,
            (.22,'提肩'),(.30,'斜拍'),(.425,'卸力'))
        add('q','尸瘟撕咬','技能',.9,'约里克式尸瘟撕咬：压颈张口撕咬，随后左手一扬从墓碑唤起喰尸鬼。','q',.25,
            (.175,'张口'),(.25,'咬合'),(.52,'起尸'))
        add('w','掘墓鬼爪','技能',1.325,'隔空高举随后砸地，唤出一圈约里克式环形枯骨围墙封锁退路。','w',.5,
            (.35,'举爪'),(.5,'围墙破土'),(.95,'骨爪合笼'))
        add('e','噬尸震爆','技能',1.275,'四股尸气卷入胸口，张臂震爆狂暴回血后探身追猎。','e',.225,
            (.15,'噬尸'),(.225,'震爆'),(.6,'追猎'))
        add('r','缝合尸王','技能',2.1,'约里克式海屿悼词：双臂高举向天咆哮，唤出巨型伴生缝合尸王。','r',.65,
            (.425,'仰天举臂'),(.65,'召唤尸王'),(.95,'裂土而出'),(1.35,'号令冲阵'))
    else:
        add('attack','枯砂双爪 · 钩切','普攻',.8,'右肘向外蓄劲，扭胯压肩，爪尖划过胸前。','attack',.3,
            (.225,'外张'),(.3,'钩切'),(.4,'掠砂'))
        add('q','葬沙重拍','技能',.975,'内瑟斯式沉重砸拍：双爪交汇蓄力猛砸地面并汲取生命。','q',.275,
            (.2,'高举蓄势'),(.275,'重拍汲魂'),(.5,'金砂回吸'))
        add('w','流沙漩涡','技能',3.1,'枯爪虚按旋腕，召出不断扩张并向心拖拽的流沙漩涡。','w',.4,
            (.4,'漩涡张开'),(1.4,'扩张拖拽'),(2.4,'流沙陷落'))
        add('e','化沙潜流','技能',1.1,'弗拉基米尔式化沙潜游：整身融化压扁沉入流动金沙，贴地疾游后破沙而出。','e',.225,
            (.12,'化沙下沉'),(.35,'贴地潜游'),(.78,'破沙重聚'))
        add('r','死寂沙城','技能',4.8,'内瑟斯式死神降临：仰天展臂体型暴涨，周身卷起吞噬一切的漫天沙暴。','r',.4,
            (.4,'巨化开域'),(1.2,'沙暴二'),(2.,'沙暴三'),(2.8,'沙暴四'),(3.6,'沙暴五'),(4.4,'退潮'))
    add('combat','俯身扣爪' if z else '侧身封喉','待机',2.225 if z else 2.55,
        '护住前胸，压低后腿，视线钉在目标上。',loop=True)
    add('inspect','听骨寻踪' if z else '指间流沙','待机',3.4,
        '颈部侧歪寻声，随后张口试咬。' if z else '举手审视掌中细沙，让砂粒从指缝中滑落。',loop=True)
    add('walk','减速 · 跛行' if z else '减速 · 逆风','移动',1.25 if z else 1.1,
        '保持受阻的短步，重心侧偏，后脚离地幅度收窄。',loop=True)
    add('sprint','高速 · 暴走' if z else '高速 · 驭风','移动',.625 if z else .575,
        '上身前压，后脚蹬出，双肩加大摆幅。',loop=True)
    add('strafe','横步压迫' if z else '侧步巡陵','移动',.925,
        '抬起行进侧脚，另一脚收拢，视线保持朝前。',loop=True)
    add('back','拖步后撤' if z else '戒备退步','移动',1.,
        '脚跟先探退路，胸口和前爪仍朝向目标。',loop=True)
    add('advance','顿步重拍' if z else '踏步横切','衔接',1.55,
        '脚掌刹停，身体压入攻击，掌根触敌后再收步。','attack',.825,(.525,'止步'),(.825,'命中'))
    add('attack_alt','腐皮尸爪 · 左捞' if z else '枯砂双爪 · 反挑','普攻',.825,
        '左爪从低位向上捞起，右肩随腰背向后让位。','attack',.3,(.225,'沉肩'),(.3,'反挑'))
    add('critical','暴击 · 双掌碎骨' if z else '暴击 · 断脊','普攻',1.05,
        '双手从头顶劈落，膝盖接住惯性。' if z else '后腰蓄力，迈步用双爪斜向剪切。','attack',.325,
        (.225,'蓄劲'),(.325,'重击'),(.45,'下沉'))
    if z:
        add('passive','不朽腐躯 · 夺生','被动',1.1,'左捞命中，萤绿碎片回到胸口并提振肩背。','passive',.3,
            (.3,'命中'),(.7,'回复'))
        add('frenzy','死战 · 低血韧性','被动',1.525,'低于 45% 生命的独立待机，颈部急促抽动，双手试抓。','passive',loop=True)
        out[-1]['skillId']='rot_resilience'
        add('spawn','尸瘟 · 腐尸苏醒','技能',1.9,'受感染的敌人阵亡时，转身以左掌引起一具腐尸。','q',.55,
            (.55,'破土'),(1.025,'起立'))
        add('empty','震爆 · 无尸可吞','技能',1.575,'无召唤物时仅小幅震爆，随后一具腐尸从右侧破土。','e',.225,
            (.225,'震爆'),(.6,'唤起'))
        add('cancel','尸潮 · 蓄势中断','衔接',1.15,'上举时被打断，双手分开吸收反冲，不产生裂隙。','r',-1,(.45,'打断'))
    else:
        add('passive','不息饥渴 · 重伤刷新','被动',1.8,'交替挥爪，两次命中刷新同一处重伤。','passive',.3,
            (.3,'重伤'),(1.1,'刷新'))
        add('boost','葬穴 · 双重汲髓','技能',1.3,'站在自己的流沙中撕开双爪，展示追加伤害和两股回复。','q',.275,
            (.275,'撕裂'),(.35,'追加'),(.675,'双重回复'))
        add('enter','踏入葬穴 · 荒漠汲髓','技能',2.95,'首次踏入流沙时，掌心托起回流的沙粒。','w',.4,(.4,'进入'),(2.65,'结束'))
        add('veil','障目 · 御沙追击','技能',.6,'旋身后的高速追击，沙带贴着侧腰掠向后方。','e',loop=True)
        add('cancel','饥荒 · 起势中断','衔接',1.025,'尚未展开沙域就被打断，压膝后撤卸力。','r',-1,(.3,'打断'))
    add('hurt','受击 · 锁链震颤' if z else '受击 · 沙甲卸力','状态',.625,
        '肩部先受力，头部滞后，站立点保持不变。','',.125,(.125,'受力'))
    add('stun','眩晕 · 失神','状态',1.3,'垂腕与头部摆动错开，双脚持续支撑。',loop=True)
    add('death','阵亡 · 抓空侧倒' if z else '阵亡 · 跪地崩沙','状态',1.85,
        '两手抓空，侧肩先落，手腕最后松开。' if z else '双膝先落沙，失去支撑后俯身坍落。','',1.15,
        (.475,'失衡'),(1.15,'着地'))
    add('revive','复活 · 撑地起身' if z else '复活 · 聚砂重生','状态',1.925,
        '从阵亡末帧起身，肩部先抬，单侧发力重新站稳。','',.7,(.7,'支撑'),(1.425,'起身'))
    add('recall','回城 · 墓门召归' if z else '回城 · 归于日轮','状态',3.7,
        '俯视裂隙涌出的鬼爪，举臂呼应后交握收回。' if z else '单膝下沉，举掌托沙，收束日轮后重新站起。','',2.55,
        (.8,'起势'),(2.55,'收束'))
    return out


def _s(x):
    x = max(0.,min(1.,x))
    return x*x*(3-2*x)


def _gate(t,a,b,c,d):
    return _s((t-a)/(b-a))*(1-_s((t-c)/(d-c)))


def _mix(a,b,w):
    if isinstance(a,(float,int)):
        return a + (b-a)*w
    return tuple(x+(y-x)*w for x,y in zip(a,b))


def _euler(m):
    return [degrees(atan2(m[2][1],m[2][2])),
            degrees(atan2(-m[2][0],hypot(m[2][1],m[2][2]))),
            degrees(atan2(m[1][0],m[0][0]))]


def _mat(x,y=0,z=0):
    a,b,c = radians(x),radians(y),radians(z)
    i,j,k,l,m,n = sin(a),sin(b),sin(c),cos(a),cos(b),cos(c)
    return ((n*m,n*j*i-k*l,n*j*l+k*i),(k*m,k*j*i+n*l,k*j*l-n*i),(-j,m*i,m*l))


def _vec(m, v):
    x,y,z = v
    return tuple(a*x+b*y+c*z for a,b,c in m)


def _mul(a,b):
    c = tuple(zip(*b))
    return tuple(_vec(c,row) for row in a)


def _relative(a,b):
    return _euler(_mul(tuple(zip(*a)),b))


def _arm(lift,outward,s,roll=0):
    # Local Y runs from shoulder to elbow. Lift in the sagittal plane, then
    # spread away from the ribs. Supination is around the long axis of the limb.
    return _mul(_mat(-lift),_mat(0,s*roll,-s*outward))


def _fx(p, key, scale, xyz=(0,0,0), angles=(0,0,0), shape=(1,1,1)):
    if scale > .001:
        p['fx_'+key] = [*angles,*xyz,*(max(.001,x*scale) for x in shape)]


class _Actor:
    def __init__(self,z):
        self.z = z
        # hip shift, crouch, advance, pelvic yaw, pitch, rib yaw, bank.
        self.body = (.15,.65,.2,-4,17,6,-4) if z else (0,.52,0,7,5,-12,1)
        self.head = (-7,-1,6) if z else (1,4,-2)
        # Upper elevation, forearm elevation, upper spread, lower spread,
        # wrist flexion, grasp, and forearm roll. All relative to rib cage.
        self.arms = [ (59,81,12,-10,12,.42,2), (41,70,18,-4,8,.2,-6) ] if z else [
            (19,49,19,-8,4,.3,7), (34,72,14,-18,7,.45,15)]
        self.feet = [(2.74,-1.05,0),(2.74,1.05,0)] if z else [(2.91,1.02,0),(2.91,-1.02,0)]
        self.jaw, self.size, self.spin = 3.,1.,0.
        self.scale_xyz = None

    def pose(self,w,body=None,head=None,right=None,left=None,jaw=None):
        if w <= 0:
            return
        if body: self.body = _mix(self.body,body,w)
        if head: self.head = _mix(self.head,head,w)
        if right: self.arms[0] = _mix(self.arms[0],right,w)
        if left: self.arms[1] = _mix(self.arms[1],left,w)
        if jaw is not None: self.jaw = _mix(self.jaw,jaw,w)

    def solve(self,p):
        dx,dy,dz,yaw,lean,twist,bank = self.body
        p['root'] = [0,self.spin,0]
        cy,sy = cos(radians(yaw)), sin(radians(yaw))
        targets = []
        for (s,side),(w,z,lift) in zip(SIDES,self.feet):
            # Transform planted ankle back to the pelvis. If a step exceeds
            # reach, soften the knee by sinking the hips instead of sliding feet.
            x = (s*w-dx)*cy-(z-dz)*sy-s*1.9
            f = (s*w-dx)*sy+(z-dz)*cy
            lift += .01*(not self.z)
            dy = max(dy, 10-lift-sqrt(max(.01,99.8-x*x-f*f)))
            targets.append((x,f,lift))
        p['hips'] = [0,yaw,0,dx,dy,dz]
        sx, sy, sz = self.scale_xyz if self.scale_xyz is not None else (self.size, self.size, self.size)
        p['chest'] = [lean,twist,bank,0,0,0,sx,sy,sz]
        p['head'] = [*self.head,0,-.79 if self.z else -.38,-.18]
        if self.z:
            p['mandible'] = [self.jaw,0,0,0,self.jaw*.011,-self.jaw*.015]
        for (s,side),(x,z,lift),arm in zip(SIDES,targets,self.arms):
            prefix = side+'_'
            y = 10-dy-lift
            dist = max(2.001,min(9.999,hypot(x,y,z)))
            bend = degrees(acos((dist*dist-52)/48))
            pitch = degrees(atan2(z,hypot(x,y))-acos((dist*dist+20)/(12*dist)))
            spread = degrees(atan2(-x,y))
            p[prefix+'leg'] = [pitch,0,spread]
            p[prefix+'shin'] = [bend,0,0]
            p[prefix+'foot'] = _relative(_mat(pitch+bend,0,spread),_mat(0,-yaw-s*5))
            if not self.z:
                for k in range(2):
                    p[f'ragged_skirt_{side}_{k}'] = [
                        min(0,pitch+13)-lift*1.9,0,min(0,-abs(spread)+5)*s]
            a,b,u,v,wrist,curl,roll = arm
            upper = _arm(a,u,s)
            lower = _arm(b,v,s,roll)
            p[prefix+'arm'] = _euler(upper)
            p[prefix+'forearm'] = _relative(upper,lower)
            p[prefix+'hand'] = [wrist,0,s*4*(1-curl)]
            if self.z:
                for j in range(4):
                    p[prefix+'finger_'+str(j)] = [-curl*(50+j*3)+4,0,s*(j-1.5)*(5-4*curl)]
                p[prefix+'thumb'] = [-26*curl,18*s*curl,s*8*(1-curl)]
            else:
                for j in range(3):
                    p[prefix+'claw_'+str(j)] = [9-(36+3*j)*curl,0,s*(j-1)*7*(1-curl)]


def _walk(a,phase,kind,weight=1):
    z = a.z
    slow,run,back,strafe = (kind==k for k in ('walk','sprint','back','strafe'))
    r = tau*phase
    size = 1.85 if slow else 4 if run else 2.15 if back else 3.16
    load = .5-.5*cos(2*r-.85)
    bob = (.65 if z else .46) * load * (.55 if slow else 1.48 if run else 1)
    shift = (.6 if z else .36)*sin(r)
    pitch = (24 if z else 10) + (9 if run else 0) - (6 if back or strafe else 0)
    rot = cos(r)*(-1 if back else 1)
    a.pose(weight,(shift,.89+bob,.42*sin(2*r),-rot*8,pitch+3*load,rot*15,-shift*9),
           (-pitch*.62+1.7*cos(r*2-.75),-rot*5,shift*6))
    for i,(s,side) in enumerate(SIDES):
        u = (phase+(.5 if i==0 else 0))%1
        swing = _s((u-.51)/.49)
        travel = (2*u/.51-1) if u < .51 else 1-2*swing
        lift = max(0,sin(pi*(u-.51)/.49))**2
        lift *= (.85 if slow else 2.55 if run else 1.65) * (.62 if z and i else 1)
        if strafe:
            stride = (3.53+s*travel*1.24,.6*s,lift)
        else:
            stride = (2.7+.32*load, size*travel*(-1 if back else 1),lift)
        a.feet[i] = _mix(a.feet[i],stride,weight)
        drive = (s*rot)*(13 if slow else 28 if run else 20)
        if z:
            arm = (57-i*20+drive, 83-i*15+drive*.76, 16+s*shift*5, -6, 9+5*sin(r-.32)*s,.29+.08*s*sin(r),4)
        else:
            arm = (24+drive*1.43,64+drive,17+4*load,-12,7,.31+load*.17,12)
        a.arms[i] = _mix(a.arms[i],arm,weight)
    if z:
        a.jaw += weight*(4+3*sin(2*r)+6*run)


def _dust(p,t,cx=0,cz=0,start=3,end=12,y=0,height=8,count=8):
    for i in range(count):
        u = t - .023*(i%4)
        if not 0 < u < 1: continue
        angle = i*2.4+.53*u
        r = _mix(start,end,u)
        _fx(p,'grit'+str(i),sin(pi*u)**.7,
            (cx+cos(angle)*r,-.65+y-4*height*(1-.11*(i%3))*u*(1-u),cz+sin(angle)*r),
            (91*i+105*u,230*u,i*46))


def _ridges(p,w,angle,radius,level,slope=0,cz=0):
    for i in range(4):
        _fx(p,'ridge'+str(i),w,(0,-level-i*.56,cz),
            (slope,angle+90*i,slope*.44),(radius,.67,radius))


def _corpse(p,i,u,x,z,look,scale):
    if scale <= .001: return
    k = 'guard'+str(i)
    _fx(p,k,scale,(x,-.14,z),(-31*(1-u),look,4*sin(pi*u)),(1,.23+.77*u,1))
    for s,side in SIDES:
        _fx(p,k+'_'+side,1,angles=(57*(1-u)+s*16, -s*9, 0))


def _strike(a,p,t,mode):
    z = a.z
    alt, crit = mode=='attack_alt',mode=='critical'
    load = _gate(t,0,.205,.207,.323)
    hit = _gate(t,.2,.318,.356,.53)
    lag = _gate(t,.33,.52,.525,1.05 if crit else .8)
    if crit:
        a.pose(load,(-.34,.74,.65,5,-10,9,-1), (16,-9,-2),
               (137,158,24,3,3,.92,0),(130,156,29,0,5,.84,0), 13)
        lead = (62,87,18,-23,-9,.81,0)
        a.pose(hit,(.1,2.5,-1.8,-6,46 if z else 30,-4,-5),(0,4,0),
               lead, (59,85,14,-20,0,.82,0),20)
        a.pose(lag,(.35,2.4,-1.8,-9,45 if z else 27,7,-3),
               (-24,-6,3),(25,55,21,-6,20,.45,4),(27,59,23,-6,16,.35,6),6)
    elif alt:
        a.pose(load,(.63,1.9,.58,-9,31 if z else 15,-24,10),(-14,24,-8),
               (58,98,30,-8,15,.39,0),(5,34,31,-2,3,.15,-21),11)
        a.pose(hit,(-.4,1.04,-1.34,13,22 if z else 12,17,-4),(-14,-19,0),
               (25,58,21,9,12,.32,0),(91,114,14,-44,-9,.71,-31),17)
        a.pose(lag,(-.48,.82,-.2,9,9,14,-11),(0,-20,8),
               (20,42,20,9,9,.49,0),(98,128,23,-17,11,.52,-16),6)
    else:
        a.pose(load,(-.55,1.5,.69,10,8 if z else 3,21,-8),(1,-25,8),
               (116 if z else 72,139 if z else 109,39 if z else 56,6,5,.12,-12),
               (56,81,12,-20,12,.42,4),8)
        a.pose(hit,(.33,1.6,-1.55,-11,28 if z else 18,-17,5),(-16,20,-5),
               (85,100,12,-32,-8,.51,14),(12,57,21,15,11,.49,0), 13)
        a.pose(lag,(.53,1.93,-1.24,-9,33 if z else 19,-20,9),(-15,25,-8),
               (47,75,17,-24,12,.84,18),(5,45,14,19,10,.43,0), 4)
    flash = _gate(t,.25,.315,.335,.51)
    for s,side in SIDES:
        if (s>0) == alt or crit:
            _fx(p,'cut_'+side,flash, (s*(4 if crit else 1.22), -17+(-1 if alt else 1)*30*(t-.3),-16.4),
                (-11,s*15, (14*s if crit else -41 if z else -63)))
    if not z or crit:
        _dust(p,(t-.3)/.45,cz=-11,start=1,end=7,y=-2,height=4)


def _zombie(a,p,t,key,dur):
    if key=='q':
        a.pose(_gate(t,0,.16,.17,.26),(.22,2.4,.28,-4,32,4,-2),(-33,2,2),
               (51,77,43,13,8,.12,-6),(46,81,47,18,4,.06,-4),33)
        a.pose(_gate(t,.17,.25,.295,.48),(-.21,1.5,-2.4,0,49,-3,4),(-43,4,-4),
               (96,127,31,-14,18,.86,0),(94,128,32,-17,15,.83,0),0)
        a.pose(_gate(t,.295,.45,.475,.9),(.53,1.5,-1.41,-5,35,-21,9),
               (-27,-7,-11),(53,92,25,-9,15,.74,7),(69,110,15,-19,11,.79,9),9)
        _dust(p,(t-.23)/.51,cz=-18,start=.6,end=7,height=3,y=-16)
        _ridges(p,_gate(t,.23,.34,.36,.67),t*110,.52+(t-.23)*1.92,3,4)
    elif key=='w':
        a.pose(_gate(t,0,.375,.41,.53),(-.16,.44,.35,4,-5,-6,-1),(14,6,1),
               (121,137,34,3,-12,.02,16),(125,148,30,6,-8,.02,9),7)
        a.pose(_gate(t,.4,.52,.63,.93),(.13,1.85,-1.32,3,32,-6,2),(-18,1,-4),
               (81,91,22,-24,17,.44,8),(86,94,24,-21,14,.44,8),12)
        a.pose(_gate(t,.63,.95,.98,dur),(-.19,1,.13,2,16,-4,2),(-7,1,-1),
               (45,112,18,-34,-11,.98,24),(42,114,19,-32,-12,.99,23),5)
        for s,side in SIDES:
            u = _s((t-.5)/.45)
            _fx(p,'grave_'+side,_gate(t,.48,.635,1.01,1.25),
                (s*(8.6-5.8*u),-.23,-18.5),(0,s*11,-s*(24-39*u)))
        _dust(p,(t-.455)/.68,cz=-18.5,start=9,end=1,height=3.45)
    elif key in ('e','empty'):
        fed = key=='e'
        a.pose(_gate(t,0,.135,.14,.23),(-.22,1.83,.8,2,29,0,2),(5,-1,-3),
               (42,84,16,-31,-3,.84,10),(50,90,17,-31,-4,.93,15),11)
        a.pose(_gate(t,.14,.23,.36,.615),(0,.42,0,-3,-13+3*sin(76*t),5,-1),(-13,0,5),
               (66,93,69,52,4,.03,0),(70,94,69,56,4,.05,0),32)
        a.pose(_gate(t,.46,.7,.83,dur),(.49,1.51,-1.3,-8,35,13,-4),(-23,-3,2),
               (91,104,22,-11,14,.54,12),(16,49,32,8,13,.26,0),10)
        if fed and t < .23:
            for i in range(4):
                u = _s(t/.21)
                s = 1 if i%2 else -1
                _fx(p,'grit'+str(i), 2*sin(pi*u), (s*(12-11*u),-4-13*u,-5-(i//2)*(1-u)*5))
        _ridges(p,_gate(t,.195,.28,.42,.73),t*199,(.46+(t-.2)*2.6)*(1 if fed else .74),4+4*t,7)
        if fed: _dust(p,(t-.24)/.79,start=4,end=14,height=12)
        else: _corpse(p,0,_s((t-.56)/.43),-11,-6,-9,_gate(t,.51,.67,1.18,1.5))
    elif key in ('r','cancel'):
        a.pose(_gate(t,0,.22,.225,.425),(.14,1.8,.71,2,29,-3,0),
               (-16,1,0),(46,87,44,6,1,.74,0),(39,85,45,6,0,.75,0),5)
        a.pose(_gate(t,.18,.445,.49,.66),(0,.26,.08,1,-8,1,0),(9,0,0),
               (149,167,28,3,0,1,0),(146,167,27,4,0,1,0),19)
        if key=='cancel':
            a.pose(_gate(t,.44,.64,.695,dur),(-.41,2.04,.88,7,-6,18,9),
                   (19,-11,-8),(60,100,52,26,14,.12,9),(44,77,38,29,8,.28,0),13)
            return
        a.pose(_gate(t,.49,.65,.86,1.34),(0,3.71,.21,0,84.8,0,0),(-25,0,0),
               (78,82,13,-18,3,.88,0),(78,82,13,-18,3,.84,0),12)
        a.pose(_gate(t,1.,1.38,1.53,dur),(.23,1.52,-.6,6,22,-17,-3),
               (-19,8,3),(115,125,20,-6,15,.08,9),(21,57,30,4,16,.21,5),24)
        _fx(p,'fault',_gate(t,.61,.704,1.51,1.97),(0,-.12,-8),
            shape=(1,1,_s((t-.63)/.31)))
        _dust(p,(t-.635)/.75,cz=-13,start=2,end=11,height=9)
        for i in range(3):
            dt = t-.705-i*.108
            _corpse(p,i,_s(dt/.41),(-6.55,6.55,0)[i],-13-5.55*i,
                    (-9,11,0)[i],_gate(dt,0,.16,.865,1.128))
    elif key=='spawn':
        a.pose(_gate(t,.02,.43,.55,.8),(.23,2.06,-.73,6,33,19,6),(-18,-23,-9),
               (14,48,32,8,14,.68,13),(67,90,24,-12,15,.14,9),5)
        a.pose(_gate(t,.5,.876,1.23,dur),(-.5,.65,.5,5,8,14,-11),(-1,-7,5),
               (20,54,28,-11,11,.36,9),(95,136,34,12,-15,.55,17),17)
        _corpse(p,0,_s((t-.55)/.58),10,-12,8,_gate(t,.54,.71,1.48,1.86))
        _dust(p,(t-.52)/.74,cx=10,cz=-12,start=1,end=6,height=4)


def _husk(a,p,t,key,dur):
    if key in ('q','boost'):
        # The lower arm threads below the high claw at the crossing.
        a.pose(_gate(t,0,.185,.19,.297),(-.23,1.41,.55,-7,10,15,-4),(1,-10,4),
               (59,76,-5,-65,13,.39,14),(98,122,-5,-63,15,.43,-12))
        a.pose(_gate(t,.18,.297,.355,.61),(.05,1.71,-1.27,2,22,0,-1),(-13,-4,0),
               (95,112,46,29,-15,.12,-20),(84,101,53,32,-11,.11,-27))
        a.pose(_gate(t,.39,.61,.64,dur),(.28,.76,.43,7,6,-12,4),(-6,5,-4),
               (39,98,21,-39,-3,.88,34),(52,109,14,-32,2,.91,35))
        for s,side in SIDES:
            _fx(p,'cut_'+side,_gate(t,.21,.27,.31,.49),(s*(3.6+29*(t-.23)),-16-2*s,-15.5),
                (0,12*s,-s*58))
        _dust(p,(t-.296)/.465,cz=-8,start=14,end=1,height=4,y=-12)
        if key=='boost':
            _fx(p,'sink',_gate(t,0,.096,.96,dur),(0,-.31,0),(0,-112*t,0))
            _ridges(p,_gate(t,.29,.36,.48,.79),t*295,1.22-(t-.36),6+t*5,4)
            if t>=.76: _dust(p,(t-.76)/.46,cz=-3,start=8,end=1,height=5,y=-10)
    elif key=='w':
        # Expanding Quicksand Vortex: withered hand twisting curse + widening sinkhole!
        a.pose(_gate(t,0,.305,.32,.43),(-.35,.6,.38,5,-3,9,-6),(12,-16,4),
               (116,142,22,7,-4,.05,0),(14,62,24,-8,11,.39,4))
        pulse = max(_gate(t,.296+j,.42+j,.5+j,1+j) for j in range(3))
        expand = .65 + .85*_s((t-.35)/2.2)
        a.pose(_gate(t,.285,.41,2.5,dur),(.22,1.1,-.65,-11,11,-17,4),(-1,21,-3),
               (94,102,13,-13,-4,.13,-4),(20,59,31,1,12,.54,11))
        a.pose(pulse,(-.22,1.62,-1.05,-12,19,-15,7),(-6,22,-7),
               (65,82,6,-23,22,.87,7),(15,53,35,16,16,.37,4))
        _fx(p,'sink',_gate(t,.18,.4,2.65,dur),(0,-.32,-17.4),(0,145*t,0),(expand,1,expand))
        for j in range(3):
            u = (t-.399-j)/.61
            if 0<=u<1:
                _dust(p,u,cz=-17.4,start=10*expand,end=.6,height=3.7)
                _ridges(p,_gate(u,0,.12,.49,1),240*u,expand*(.85-.65*u),.55,cz=-17.4)
    elif key=='e':
        # Vladimir W Sand Pool: melt DOWN flat into a rushing untargetable pool of sand, then erupt back upright!
        sink = _gate(t,.08,.24,.68,.92)
        a.pose(sink,(0,7.2,-4.5*_s((t-.14)/.65),0,74,0,0),(-42,0,0),
               (15,35,62,38,10,.1,-18),(15,35,62,38,10,.1,-18))
        a.scale_xyz = (1+.38*sink, max(.24, 1-.76*sink), 1+.38*sink)
        _fx(p,'sink',sink*1.18,(0,-.24,-4.5*_s((t-.14)/.65)),(0,-240*t,0))
        _ridges(p,_gate(t,.12,.22,.72,.96),-220*t,1.15+.35*sink,1.8,6,cz=-4.5*_s((t-.14)/.65))
        _dust(p,(t-.16)/.84,cz=-3,start=3,end=15,height=7)
    elif key in ('r','cancel'):
        if key=='r':
            # Nasus R Fury of the Sands: dramatic titan ascension scaling up +28% with towering sandstorm!
            env = _gate(t,.65,1.28,3.75,4.52)
            _walk(a,(t-.65)/.85,'move',env)
            a.size += .28*_gate(t,.24,.55,4.25,4.72)
            a.pose(_gate(t,.675,1.12,4.21,dur),right=(31,76,37,15,11,.52,-16),
                   left=(42,98,35,-3,2,.39,9))
            pulse = max(_gate(t,.355+.8*j,.469+.8*j,.51+.8*j,1.02+.8*j) for j in range(5))
            w = _gate(t,.326,.45,4.29,4.62)
            _ridges(p,w,260*t,1.25+.65*pulse,5.5+4.2*pulse,12)
            _fx(p,'sun',w*(1.12+.18*pulse))
            _dust(p,((t-.4)% .8)/.73 if .4<=t<4.4 else -1,start=4,end=16,height=10.5)
        a.pose(_gate(t,0,.184,.19,.356),(.21,2.01,.48,0,26,0,2),(6,1,-4),
               (48,95,21,-31,13,.86,0),(51,89,20,-27,8,.82,0))
        a.pose(_gate(t,.165,.4,.58,1.18),(0,.38,.28,0,-16,0,1),(-24,0,0),
               (146,162,48,14,-10,.1,15),(146,160,46,15,-8,.12,18))
        if key=='cancel':
            a.pose(_gate(t,.3,.51,.631,dur),(.68,1.89,.95,-7,-11,19,7),
                   (14,-5,-13),(20,59,49,21,4,.65,7),(87,108,27,-8,4,.23,19))
            if t>.61: a.pose(_s((t-.61)/.4), *_rest(a.z))


def _rest(z):
    a = _Actor(z)
    return a.body, a.head, *a.arms, a.jaw


def _fallen(a,p,bones,t,key,dur):
    # Death and revival share one contact pose. Revival leads with one
    # shoulder rather than simply playing the fall in reverse.
    z = a.z
    revive = key=='revive'
    u = 1.6*(1-_s(t/dur)) if revive else t
    sag = _s((u-.13)/.52)
    land = _s((u-.53)/.61)
    settle = _s((u-1.14)/.46)
    a.pose(sag,(-.72,3.41,.79,8,28 if z else 16,15,-9),(10,7,11),
           (96,138,39,17,13,.09,0),(128,152,29,11,14,.08,6),25)
    a.pose(land,(0,4.61,0,1,8 if z else 36,-3,-3),(-2,-9,2),
           (68,93,4,-11,12,.36,2),(39,64,27,4,15,.27,4),9)
    if z:
        a.pose(settle,head=(6,-8,5),left=(23,40,14,-3,22,.15,0),jaw=2)
    else:
        a.pose(settle,(.1,4.81,.15,0,54,0,0),(-14,2,-3),
               (51,88,19,9,7,.47,0),(36,73,19,3,14,.43,0))
        _dust(p,(u-.77)/.735,start=2,end=10,height=5)
    if revive:
        a.pose(_gate(t,.27,.74,1.,1.695),(-.52,3.65,-.62,-2,38,-14,5),
               (-18,7,-7),(24,46,13,4,0,.25,10),(63,91,27,-14,14,.54,0),8)
    a.solve(p)
    if z:
        p['root'] = [0,0,-88*land]
    else:
        for s,side in SIDES:
            fall = _s((u-.26+s*.05)/.53)
            for k,r in (('leg',[-9,0,-s*8]),('shin',[103,0,0]),('foot',[-1,0,0])):
                p[side+'_'+k] = list(_mix(p[side+'_'+k],r,fall))
        p['root'] = [16*land,0,0]
    if u > .16:
        # Ground on the actual extreme of the tilted costume, including boots.
        transforms = {}
        lowest = -100
        for k,b in bones.items():
            if k.startswith(('fx_','chain_','sling_')): continue
            row = p.get(k,(0,0,0))
            m = _mul(_mat(*b['rotation']),_mat(*row[:3]))
            offset = b['offset']
            if len(row)>=6:
                offset = tuple(x+y for x,y in zip(offset,row[3:6]))
            if b['parent']:
                parent,origin = transforms[b['parent']]
                offset = tuple(x+y for x,y in zip(origin,_vec(parent,offset)))
                m = _mul(parent,m)
            transforms[k] = (m,offset)
            if b['boxes']:
                x,y,z = m[1]
                lowest = max(lowest,offset[1]+max(x*d+y*e+z*f for box in b['boxes'] for d,e,f in box['v']))
        p['root'] += [0,24-lowest,0]


def sample(hero,key,t,duration,bones):
    z = hero=='zombie'
    a = _Actor(z)
    p = {k:list(OFF) for k in bones if k.startswith('fx_')}
    phase = t/duration
    r = tau*(phase%1)
    if key in ('idle','combat','inspect','stun','frenzy'):
        danger = key=='frenzy'
        if key=='combat' or danger:
            a.pose(1,(-.43,1.15,.25,-10,25 if z else 13,15,-5),(-16 if z else -6,-7,4),
                   (67,88,22,-19,8,.4,4),(49,80,27,-12,8,.53,7),7)
        breath = sin(r)
        sway = sin(r-.34) if z else sin(r-.34)*.4
        dx,dy,dz,yaw,lean,twist,bank = a.body
        a.body = (dx+.31*sway,dy+.16*breath,dz,yaw+1.42*sway,lean+2.4*breath,twist-2*sway,bank+2.7*sway)
        a.head = (a.head[0]-2*sin(r-.55), a.head[1]+4*sin(r-.63),a.head[2]-.94*sway)
        for i,arm in enumerate(a.arms):
            u = sin(r-.51-i*.73)
            x,b,c,d,w,g,m = arm
            a.arms[i] = x+4*u,b+4*sin(r-.8-i),c,d,w+3*u,g+.13*u,m
        a.jaw += 1.8*breath
        if danger:
            a.pose(.67,(.27,2.1+.42*breath,-.72,6,35+6*sin(2*r),-9,7*sway),
                   (-15+8*sin(3*r),17*sway,10*breath),
                   (86,115,31,-10,12,.42+.3*sway,17),(54,80,36,8,4,.55-.3*sway,7),17+11*sin(r*2))
            for s,side in SIDES: _fx(p,'eye_'+side,.83+.15*breath)
        elif key=='stun':
            a.pose(1,(.51*sway,1.4+.28*breath,.3,4*sway,24+3*breath,6*sway,8*sway),
                   (15+6*sway,13*breath,-17*sin(r-.89)),
                   (13+4*sway,24,14,-4,21,.12,0),(4,23-5*sway,19,-8,17,.19,4),13+3*breath)
        elif key=='inspect':
            a.pose(_gate(t,.08,1.05,1.6,2.83),(.27,.82,.29,8,11,11,8),
                   (5,16 if z else 7,-10 if z else -7),
                   (19,83,28,-12,4,.28,0) if z else (53,123,23,-38,-17,.44,33),
                   (61,77,28,6,7,.23,0),17)
            if z:
                a.pose(_gate(t,1.48,1.77,1.81,2.47),(-.65,1.6,-.69,12,32,17,-8),(-24,15,3),
                       (73,103,29,-17,12,.82,11),(87,127,23,6,-6,.7,4),0)
            else:
                for j in range(7):
                    u = (t-.97-.123*j)/.78
                    if 0<u<1:
                        _fx(p,'grit'+str(j),.64*sin(pi*u),(-7+sin(j),-20+19*u*u,-12+cos(j)),(j*37,88*u,16))
    elif key in ('move','walk','sprint','strafe','back','veil'):
        _walk(a,phase%1,'sprint' if key=='veil' else key)
        if key=='veil':
            _ridges(p,.86,360*(phase%1),.88,6+sin(r),9)
            a.pose(.85,right=(19,41,37,8,17,.36,4),left=(75,101,27,-4,11,.32,3))
    elif key in ('attack','attack_alt','critical','advance','passive'):
        if key=='advance':
            _walk(a,t/.8,'move',_gate(t,0,.15,.25,.525))
            t -= .525
        if key=='passive':
            if z:
                _strike(a,p,t,'attack_alt')
                _dust(p,(t-.32)/.43,cz=-8,start=9,end=1,height=3,y=-13)
                boost = _gate(t,.41,.65,.72,1.1)
                a.pose(boost,(.12,.45,.41,-4,5,4,0),(-11,1,1),jaw=19)
                for s,side in SIDES: _fx(p,'eye_'+side,boost)
            else:
                _strike(a,p,t if t<.8 else t-.8,'attack' if t<.8 else 'attack_alt')
                flash = _gate(t,.27,.33,.38,.51)+_gate(t,1.07,1.13,1.18,1.31)
                _fx(p,'wound',_gate(t,.29,.36,1.43,1.77)*(.83+.52*flash),(0,-13,-16.45))
        else:
            _strike(a,p,t,'attack' if key=='advance' else key)
    elif key=='hurt':
        a.pose(_gate(t,0,.123,.14,.41),(-.37,1.42,.31,7,-6,19,-8),
               (-12,-13,8),(55,87,35,5,17,.32,9),(33,64,37,5,14,.12,3),14)
        a.pose(_gate(t,.15,.32,.328,duration),(.25,1.64,.27,-3,26 if z else 14,-6,6),(2,4,-9),jaw=8)
        if z:
            for i in range(6):
                p['chain_back_drop_'+str(i)] = [0,0,0,.16*i*sin(21*t)*_gate(t,.1,.19,.31,.6),0,0]
    elif key in ('death','revive'):
        _fallen(a,p,bones,t,key,duration)
        return p
    elif key=='recall':
        a.pose(_gate(t,0,.74,.83,1.68),(.66,2.65,.74,-6,31,9,7),(8,-4,-7),
               (47,76,31,15,9,.19,9),(57,75,33,8,11,.23,7),3)
        a.pose(_gate(t,.88,1.94,2.27,2.71),(.1,.38,.1,4,-7,-2,0),
               (-17,2,0),(111,142,38,4,-4,.11,0),(115,146,37,7,-6,.13,4),19)
        a.pose(_gate(t,2.17,2.57,2.86,duration),(.16,1.47,.45,-4,19,11,-7),(9,4,7),
               (43,96,13,-44,-5,.82,19),(68,115,13,-34,1,.79,9),3)
        env = _gate(t,.31,.75,2.41,2.97)
        if z:
            for s,side in SIDES:
                _fx(p,'grave_'+side,env,(12*s,-.09,-4),(0,3,8*s))
        else:
            _fx(p,'sink',env,(0,-.36,0),(0,91*t,0))
            _fx(p,'sun',env)
        _ridges(p,env,193*t,1.24-.79*_s((t-2)/.83),3+14*_s((t-.77)/1.82),9)
    elif z:
        _zombie(a,p,t,key,duration)
    else:
        _husk(a,p,t,key,duration)
    a.solve(p)
    return p
