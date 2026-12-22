"""Six-kit review rigs: articulated four-foot terror and thunder actors.
Only preview props are scaled away. The body, skull and supports use the player's meshes.
"""
from math import acos, atan2, cos, degrees, hypot, pi, radians, sin, sqrt, tau
from functools import lru_cache

from weapons import _bone, _block, _taper

MOSS, GREEN, LIME, HOT = '#112c27', '#11b570', '#85ff90', '#efffd5'
NAVY, VOLT, ICE, WHITE = '#214c96', '#1688ff', '#62f1ff', '#f3ffff'
DARK = '#101729'
OFF = [0, 0, 0, 0, 0, 0, .001, .001, .001]


def _feet(h):
    for side, sign in (('right', -1), ('left', 1)):
        for front, direction in (('front', -1), ('rear', 1)):
            yield (f'leg_{front}_{side}' if h == 'creeper' else
                   f'{side}_{"front" if direction < 0 else "hind"}_leg'), sign, direction


def _shift(box, y):
    return {'v': [[a, b-y, c] for a, b, c in box['v']], 'c': box['c'][:]}


def _line(mesh, path, color, width=.3, taper=1):
    n = len(path) - 1
    for i in range(n):
        _taper(mesh, color, path[i], path[i+1], width*(1+(taper-1)*i/n), width*(1+(taper-1)*(i+1)/n))


def _hotline(mesh, path, color, width=.7, taper=.3):
    _line(mesh, path, color+'80', width*1.8, taper)
    _line(mesh, path, color, width, taper)
    _line(mesh, path, WHITE, width*.48, taper)


def _ring(mesh, color, radius, cant=0, n=12, width=.35):
    pts = [(radius*cos(tau*i/n), cant*sin(tau*i/n), radius*sin(tau*i/n)) for i in range(n+1)]
    _line(mesh, pts, color, width)


def equip(hero, bones):
    electric = hero == 'charged_creeper'
    # Move the pivot from the skull to the hip, then split the actual column at its belt.
    # Both halves overlap slightly at the waist so a bent pose never opens a void.
    old = dict(bones)
    bones.clear()
    bones['root'] = old.pop('root')
    _bone(bones, 'hips', 'root', (0, -8.45, 0))
    lower = _bone(bones, 'body', 'hips')
    upper = _bone(bones, 'ribcage', 'body', (0, -4.5, 0))
    for box in old.pop('body')['boxes']:
        if sum(pt[1] for pt in box['v']) > 8*11.5:
            lower.append(_shift(box, 15.55))
        else:
            upper.append(_shift(box, 11.05))
    _block(lower, '#283029', 0, -4.35, .1, 6.85, 3.0, 6.15)
    _block(upper, '#394b39', 0, -6.5, -.8, 5.6, 5.7, 5.4)
    legs = {name for name, _, _ in _feet(hero)}
    for name, b in old.items():
        if b['parent'] == 'body':
            if name in legs or name in ('tail_0', 'storm_arc_lower'):
                b['parent'] = 'hips'
                b['offset'][1] -= 15.55
            elif name == 'sternum_clasp':
                b['offset'][1] -= 15.55
            else:
                b['offset'][1] -= 11.05
                b['parent'] = 'ribcage'
        bones[name] = b
    glow = ICE if electric else LIME
    # Actual articulated chin under the voxel mask, with a recessed throat behind it.
    jaw = _bone(bones, 'mandible', 'head', (0, 2.65, -3.75))
    fixed = []
    for box in bones['head']['boxes']:
        if min(v[1] for v in box['v']) > 2.75 and min(v[2] for v in box['v']) < -6.1:
            jaw.append({'v': [[x, y-2.65, z+3.75] for x,y,z in box['v']], 'c': box['c'][:]})
        else:
            fixed.append(box)
    bones['head']['boxes'] = fixed
    _block(jaw, '#27392e', 0, 1.25, -2.12, 3.55, 1.05, 1.15)
    _block(jaw, '#15212a', 0, .62, -2.17, 3.45, .4, 1.03)
    if electric:
        for s in [-1,1]:
            _taper(jaw, ICE, (s*1.3,.85,-2.52), (s*1.47,-.53,-2.86), .62, .1)
    throat = _bone(bones, 'throat', 'head', (0, .32, -5.97))
    _block(throat, '#111723', 0, 1.12, -.04, 3.18, 2.24, .27)
    _block(throat, GLOW_DARK[electric], 0, 1.59, -.2, 2.46, 1.1, .13)
    _block(throat, glow, 0, 1.97, -.3, 1.58, .26, .09)
    for s in (-1,1):
        eye = _bone(bones, 'ember_'+str(s+1), 'head', (s*2.1, -.87, -5.98))
        _block(eye, '#162d2e', 0, 0, 0, 2.52, 2.02, .17)
        _block(eye, GLOW_DARK[electric], 0, .26, -.115, 2.24, 1.14, .14)
        _block(eye, glow, 0, .48, -.204, 1.74, .44, .06)
        _block(eye, WHITE, -.48*s, .51, -.26, .48, .29, .08)
    _bone(bones, 'breath_socket', 'head', (0, 1.7, -6.51))
    if electric:
        _electric(bones)
    else:
        _horror(bones)


GLOW_DARK = [GREEN, VOLT]


def _horror(b):
    # Freeze the actual body before adding any spell geometry: the effigy must keep
    # the same proportions, lit face and belt when the caster turns away from it.
    decoy = _bone(b,'fx_decoy','root')
    for name, joint in b.items():
        if name == 'fx_decoy' or name.startswith('fuse_smoke'):
            continue
        chain = []
        node = name
        while node != 'root':
            part=b[node]
            x,y,z=map(radians,part['rotation'])
            chain.append((part['offset'],cos(x),sin(x),cos(y),sin(y),cos(z),sin(z)))
            node=part['parent']
        for box in joint['boxes']:
            if name not in ('ember_0','ember_2','fuse_flame','throat','fuse') and max(
                    max(a)-min(a) for a in zip(*box['v'])) < 1.65:
                continue
            verts=[]
            for x,y,z in box['v']:
                for (dx,dy,dz),a,c,d,f,g,i in chain:
                    y,z=a*y-c*z,c*y+a*z
                    x,z=d*x+f*z,-f*x+d*z
                    x,y,z=dx+g*x-i*y,dy+i*x+g*y,dz+z
                verts.append([x,y,z])
            decoy.append({'v':verts,'c':box['c'][:]})
    for i in range(3):
        p = _bone(b, f'fx_pitch_{i}', 'breath_socket')
        path = [(0,0,0), (.1,-.3,-5), (-.36,.16,-11), (.29,-.23,-17), (0,0,-24)]
        _hotline(p, path, LIME if not i else GREEN, 1 if not i else .57)
        _taper(p, HOT, (0,0,-21), (0,0,-26), 1.48, .08)
        p = _bone(b, f'fx_wail_{i}', 'breath_socket')
        # Rotating jagged wavefronts in the plane of the face.
        pts = [(cos(j*pi/8)*(5+j%2*1.1), sin(j*pi/8)*(5+j%2*1.1), j%2) for j in range(17)]
        _line(p, pts, [HOT,LIME,GREEN][i], .38)
        for j in range(0,16,4):
            x,y,z = pts[j]
            _taper(p, LIME, (x,y,z), (x*1.28,y*1.28,-3.5), .87, .06)
    for i in range(4):
        p = _bone(b, f'fx_siphon_{i}', 'phosphor_nozzle', (0,0,-1))
        _hotline(p, [(0,0,0),(1.2,2,-4),(-.3,3,-9),(-1.4,1,-14),(.2,1,-19),(0,3,-22)], GREEN, .6, .45)
        q = _bone(b, f'fx_drop_{i}', f'fx_siphon_{i}')
        _taper(q,HOT,(0,0,-1.65),(0,0,.76),.22,1.27)
        _taper(q,LIME,(0,0,.76),(0,0,1.4),1.27,.18)
    p = _bone(b, 'fx_sickle', 'root')
    for r, col, w, y in [(16,MOSS,2.6,.25),(17,GREEN,1.84,.02),(17.8,LIME,1.11,-.25),(18.31,HOT,.56,-.45)]:
        _line(p, [(r*sin(a/10), y+.8*sin(a/6), -r*cos(a/10)) for a in range(-11,14,2)], col, w, .09)
    for i in range(5):
        p = _bone(b, f'fx_cinder_{i}', 'root')
        pts = [(14*cos(a/8), -a*.63, 14*sin(a/8)) for a in range(10)]
        _line(p, pts, MOSS, 2.55,.05)
        _line(p, [(x*1.055,y-.65,z*1.055) for x,y,z in pts], GREEN,1.01,.05)
        _taper(p,HOT,(13.7,-.35,0),(14.1,.44,-4.1),1.35,.11)
        for k in range(3):
            _block(p, [LIME,MOSS,GREEN][k], 11+k*1.43, -1+k*1.77, 1+2.6*k, .76,1.18,.71)
    flare=_bone(b,'fx_flash_0','head')
    chest=_bone(b,'fx_flash_1','ribcage')
    for s in (-1,1):
        _hotline(flare,[(1.7*s,-.9,-6.4),(3.95*s,-.9,-6.4),(4.13*s,-1.8,-6.1),
                        (5.76*s,-2.5,-5.8),(7.9*s,-4.7,-7)],LIME,.64,.06)
        _line(flare,[(2.4*s,-.53,-6.48),(4.24*s,.51,-6.1),(5.5*s,2.31,-5.99)],HOT,.44,.1)
        _hotline(chest,[(0,-2.81,-5.91),(2.2*s,-3.51,-5.42),(4.6*s,-2.58,-4.75),
                        (5.35*s,-1.88,-2.41),(5.46*s,-.4,2.78)],LIME,.78,.15)
        _line(chest,[(1.75*s,-3.31,-5.67),(3.7*s,-5.11,-4.23),(6.42*s,-6.19,-4.22)],HOT,.55,.1)


def _electric(b):
    # The live mesh shares a green surface with the terror caster. Blue-green
    # conductive plates, swept horns and shoulder fins make the silhouette heavier.
    def coat(color):
        if not color: return color
        r,g,a = bytes.fromhex(color[1:7])
        if g<=r or g<=a*1.15:return color
        return '#%02x%02x%02x'%(int(r*.49),int(g*1.07),min(255,int(g*1.45)))+color[7:]
    for joint in b.values():
        for box in joint['boxes']:
            box['c']=[coat(k) for k in box['c']]
    for s,side in [(-1,'right'),(1,'left')]:
        horn=b['brow_plate_'+side]['boxes']
        _line(horn,[(0,-.22,-.55),(1.58*s,-2.4,.45),(2.03*s,-3.54,3.14)],'#233d56',2.02,.32)
        _line(horn,[(.08*s,-.52,-1.12),(1.71*s,-2.72,-.15),(2.02*s,-3.73,3.49)],ICE,.62,.09)
        fin=_bone(b,'coil_'+side,'ribcage',(4.1*s,-3.7,.1))
        for j in range(3):
            _line(fin,[(0,1.1*j,-1.9),(2.5*s,1.27*j-1,-1.2),(3.5*s,1.4*j-2.2,2.15)],'#184b76',1.76,.14)
            _line(fin,[(0,1.1*j-.4,-2.67),(2.8*s,1.27*j-1.56,-1.72),(3.55*s,1.4*j-2.42,2.15)],
                  [ICE,VOLT,'#619abb'][j],.45,.09)
    for side in (-1,1):
        p = _bone(b, 'fx_claw_'+str(side+1), 'ribcage', (5*side,-4.45,.75))
        for i in (-1,0,1):
            path = [(0,0,0),(side*4,1.7*i,-4),(side*6,2.2*i,-8),(side*4.5,2.5*i,-13),(side*1.7,2.3*i,-16)]
            _hotline(p, path, VOLT if i else ICE,1.2,.09)
        _line(p,[(0,-1,0),(2*side,-3,-2),(5*side,-2,-3),(4*side,0,-5),(5*side,2,-6)],WHITE,.4)
    for i in range(3):
        p = _bone(b, f'fx_jump_{i}', 'root')
        pts = [(0,0,0), (1.05,1.23,-3),(-.6,1,-4),(.25,-.54,-6),(-.86,-2.64,-8),(0,0,-12)]
        _hotline(p,pts,ICE,.65)
    p = _bone(b, 'fx_strike','root')
    pts = [(0,0,0),(-1,-10,2),(2,-16,1),(-3,-15,3),(2,-25,1),(0,-29,-1),(-3,-37,1),(2,-46,1)]
    _hotline(p,pts,VOLT,2.2,.48)
    for s in (-1,1):
        _line(p,[(0,-29,-1),(s*4,-20,1),(s*5.4,-22,2),(s*8,-10,1)],ICE,.95,.08)
    p = _bone(b,'fx_sigil','root')
    _ring(p, VOLT, 12, 0, 20,.7)
    _ring(p, ICE, 10.9, 0, 20,.24)
    for i in range(6):
        c,s = cos(tau*i/6),sin(tau*i/6)
        _taper(p, WHITE, (13*c,0,13*s), (8*c,-.4,8*s),1.23,.05)
    p = _bone(b, 'fx_guard', 'root')
    for i in range(6):
        c,s = cos(i*pi/3),sin(i*pi/3)
        _line(p,[(r*c,y,r*s) for r,y in [(3,16),(10.3,9),(12,0),(10.7,-9),(4,-16)]],ICE,.31)
    for r,y in [(10.6,-9),(12,0),(10.3,9)]:
        _line(p,[(r*cos(i*pi/6),y,r*sin(i*pi/6)) for i in range(13)],VOLT+'9f',.37)
    for i in range(4):
        p = _bone(b, f'fx_fracture_{i}', 'root')
        _hotline(p,[(0,0,0),(1.2,0,-4),(-1.7,-.1,-7),(2.1,0,-10),(0,0,-15)],VOLT,1.3,.1)
        for j in range(3):
            _taper(p, [DARK,NAVY,ICE][j],(j-1,-.45,-7.6-1.5*j),(j+.1,-3-j,-9-1.5*j),1.65,.17)
    p = _bone(b,'fx_fangs','breath_socket')
    for s in (-1,1):
        _hotline(p,[(s*.6,0,0),(s*3,-1.9,-2),(s*2,.2,-5),(s*1.45,2.3,-6.4)],ICE,1.15,.18)
        _taper(p,WHITE,(s*.7,2.35,-4),(s*1.6,-.15,-5.6),.63,.14)
    p = _bone(b,'fx_pulse','root')
    _ring(p,ICE,12,0,16,.7)
    _ring(p,VOLT+'80',12.8,0,16,1.1)

def clips(hero):
    from compose import DATA
    e = hero == 'charged_creeper'
    data = DATA[hero]
    slot = {v['slot']:v for v in data['skills'].values()}
    out = []

    def add(key, name, group, duration, cue, skill='', contact=-1, marks=(), loop=False):
        out.append(dict(id=key,name=name,group=group,duration=duration,contact=contact,
                        cue=cue,skill=skill,marks=list(marks),loop=loop))

    def cycle(key, name, seconds, cue, group='移动', skill=''):
        add(key,name,group,seconds,cue,skill,loop=True)

    def act(key,name,duration,cue,skill,contact,*marks):
        group = {'attack':'普攻','passive':'被动'}.get(skill,'技能')
        add(key,name,group,duration,cue,skill,contact,marks)

    cycle('idle', '负重呼吸' if e else '听声歪首', 3.6 if e else 4.2,
          '肩壳逐层起落，晶体反向摆动。' if e else '先偏耳，再突然折颈，身体延后跟进。','待机')
    cycle('move','雷兽踏步' if e else '四足碎步',1 if e else .75,
          '前爪探出，后足蹬地，留意足垫承重。' if e else '对角交替，观察骨盆、引信与足尖的相位。')
    hit = data['weapon']['presentation']['frameProfile']['windupMs']/1000
    act('attack',data['weapon']['name'],.76 if e else .68,
        '重心压向支撑足，雷爪绕过肩壳横切。' if e else '缩颈蓄磷，口中喷束后引信回颤。',
        'attack',hit,(hit,'电爪接触' if e else '磷束出膛'))
    q,w,x,r = [slot[i]['name'] for i in range(1,5)]
    if e:
        act('q',q,1.75,'先俯身加速，示范接上下一次普攻时的头槌。','q',.12,(.12,'起跑'),(1.16,'撞击'),(1.43,'卸力'))
        act('w',w,.82,'低头前扑，咬住的瞬间短暂停顿，再将电痕甩开。','w',.18,(.18,'撕咬'),(.29,'留下雷痕'))
        act('e',x,2.18,'圈外施放，先昂首充云，落雷后收颚。','e',.24,(.24,'聚雷'),(1.4,'雷击'))
        act('r',r,2.3,'起跳后迅速扩大到1.35倍，压足落地，EMP从足底爆开。','r',.32,
            (.32,'腾空'),(.55,'巨化'),(.77,'砸地'),(1.31,'扬首怒吼'))
    else:
        act('q',q,.93,'下压扭颈后骤然伸长，咽腔和眼焰在嘶鸣点同时张开。','q',.26,(.26,'惊嚎'),(.4,'声浪'))
        act('w',w,2.62,'四足固定，胸口向四周抽取磷火，最后一次猛然鼓胀。','w',.18,
            (.18,'扎根'),*[(.58+.4*i, '末段引爆' if i==4 else f'第{i+1}跳') for i in range(5)])
        act('e',x,.99,'低头反向拧腰，甩出横向绿镰，弧心留下假身。','e',.25,(.25,'横斩'),(.38,'留影'))
        act('r',r,5.87,'按实战时长引导，闪烁后角色起伏，烟火绕身连续脉冲。','r',1.35,
            (.74,'压缩'),(1.35,'落点惊恐'),(2.45,'第三波'),(5.2,'末波'),(5.35,'消散'))
    cycle('combat','雷壳戒备' if e else '猎物在前',2.4 if e else 2.8,
          '绷紧身躯，小幅移重，视线保持锁定。','待机')
    cycle('quirk','抖落残电' if e else '引信试火',3.3 if e else 3.75,
          '电弧顺着头部甩向背壳，再滑落前足。' if e else '低头屏住火星，甩首重新点燃。','待机')
    cycle('walk','负伤缓行' if e else '屏息潜行',1.72 if e else 1.44,'单足依次抬起，保持三足支撑。')
    cycle('sprint','重甲飞奔' if e else '惊跳疾走',.72 if e else .59,'前后足成对错峰发力，背部配件延后摆动。')
    cycle('strafe','侧跨逼近' if e else '侧移窥视',1.18 if e else .93,'躯干侧倾，四足向侧方划步。')
    add('turn','回头警戒','移动',1.3,'头颅先转，腰带动短腿换向，短暂停留再回正。')
    act('step_hit','急停接普攻',1.54,'最后一步刹停，身体余力带入下一击。','attack',.95,(.72,'停步'),(.95,'命中'))
    act('attack_alt','反手雷爪' if e else '斜甩磷束',.9,'改用另一侧起手，观察换重和回摆。','attack',.24,(.24,'出手'))
    act('crit','双爪撕裂' if e else '磷火贯穿',1.05,'重击展示放慢蓄势，便于查看接触和余势。','attack',.33,(.33,'暴击'))
    if e:
        act('passive','无尽雷暴 · 五层',3.15,'每加一层电弧就更明亮，满层一爪触发三次跳电。','passive',2.3,
            *[(.25+.39*i,f'{i+1}层') for i in range(5)],(2.3,'连锁闪电'))
        cycle('charge','奔雷 · 持续冲锋',.67,'保持低头俯冲，观察四足推进节奏。','技能','q')
        act('q_cancel','奔雷 · 遭到硬控',1.18,'冲撞前反向急停，前爪打滑，电壳暂灭。','q',.54,(.54,'打断'))
        act('w_return','雷咬 · 过载复咬',1.26,'跃起张口后咬合，仰首将雷电回收到体内。','w',.32,(.32,'复咬'),(.71,'吸收'))
        act('e_guard','引雷 · 入体成盾',2.55,'站在雷圈内硬接雷击，护罩沿全身撑开。','e',1.4,(.24,'抬头'),(1.4,'承雷'),(1.52,'起盾'))
        cycle('giant','巨躯 · 震地步态',1.2,'巨化步态循环，每次落足从足底迸出雷纹。','技能','r')
    else:
        act('passive','静默假身 · 惊吓',1.93,'前段绝对静止，敌人接近后瞬间膨胀白闪，化烟消散。','passive',1.05,(1.05,'引信触发'),(1.38,'崩散'))
        cycle('lurk','潜伏 · 无声假身',2,'待机、火星、眼睛和足底全部冻结。','被动','passive')
        act('q_echo','嘶鸣 · 二次引爆',1.08,'已恐惧目标受到更强爆发，双波压紧后外放。','q',.26,(.26,'爆鸣'))
        act('w_cancel','噬魂 · 主动断线',1.42,'第一跳后身体撤步，丝线断开，失去后续吸取。','w',.75,(.58,'第一跳'),(.75,'断线'))
        act('r_cancel','狂潮 · 引导被打断',1.72,'膨胀至中段时遭受打断，喷烟泄压，不出现风暴。','r',.92,(.92,'中止'))
        cycle('tempest','狂潮 · 风暴环绕',2.2,'四轮脉冲持续环绕，旋涡与身体扭转方向相反。','技能','r')
    add('hurt','受击','反应',.72,'受力侧收缩，头颅与背部配件逐级回弹。',contact=.12,marks=[(.12,'受力')])
    cycle('stun','眩晕',1.8,'膝关节屈曲后维持失衡，头颅悬垂。','反应')
    add('death','电壳崩灭' if e else '引信哑火','状态',1.8,'电壳闪断，重重前倾倒地。' if e else '引信熄灭，身体逐级泄压后侧倒。',contact=1.08,marks=[(1.08,'倒地')])
    add('respawn','电流复苏' if e else '火星复燃','状态',1.83,'衔接倒地末帧，先唤醒核心，再撑起前胸。')
    add('recall','电磁升空' if e else '化烟归巢','状态',3.3,'回城节选，短足收拢，能量从地面向上卷起。')
    return out


def _clamp(v):
    return max(0., min(v, 1.))


def _ramp(t,a,b):
    u = _clamp((t-a)/(b-a))
    return u*u*(3-2*u)


def _win(t,a,b,c,d):
    return _ramp(t,a,b)*(1-_ramp(t,c,d))


def _bell(t,m,w):
    return _ramp(abs(t-m),w,0)


def _trs(rx=0,ry=0,rz=0,x=0,y=0,z=0,s=1):
    return [rx,ry,rz,x,y,z,*((s,s,s) if isinstance(s,(float,int)) else s)]


def _pose():
    return dict(pitch=0,yaw=0,roll=0,nod=0,look=0,tilt=0,jaw=0,puff=0,neck=0,drop=0,
                x=0,y=0,z=0,turn=0,scale=1,energy=.22,sway=0,lash=0,hunch=0,face=1,fold=0,
                gait=0,step=0,drive=0,lift=0,wide=0,side=0,bound=0,walk=0,clutch=0,flat=0)


def _step(v, u, power, drive, lift, *, walk=False, bound=False, side=False):
    v.update(step=u, gait=power, drive=drive, lift=lift, walk=walk, bound=bound, side=side)
    v['sway'] += power*3.5*sin(tau*u)
    v['pitch'] += power*(6+drive*1.8+3*sin(2*tau*u))
    v['roll'] += power*(2.9 if not side else 6)*cos(tau*u)
    v['nod'] -= power*5*cos(2*tau*u+.4)
    v['lash'] += power*10*sin(tau*u-.6)
    v['drop'] += power*(.39+.34*cos(2*tau*u))
    if bound:
        v['y'] -= power*1.4*max(0,-sin(tau*u))**2


def _feet_pose(p,v,hero):
    # Solve every pad relative to the hip. Matching pitch cancellation keeps contact
    # faces parallel to the floor independently of upper body recoil.
    for name, side, direction in _feet(hero):
        shift = (.5 if side < 0 else 0) + (.25 if v['walk'] else .5) * (direction > 0)
        if v['bound']:
            shift = .085*(side < 0)+.44*(direction > 0)
        u = (v['step']+shift)%1
        swing = .31 if v['walk'] else .47 if not v['bound'] else .56
        if u < swing:
            stride = cos(pi*u/swing)
            up = sin(pi*u/swing)**2
        else:
            stride = -1+2*(u-swing)/(1-swing)
            up = 0
        travel = stride*v['drive']*v['gait']
        fly = up*v['lift']*v['gait']
        if v['clutch']*side>0 and direction<0:
            fly += 2.45*abs(v['clutch'])
            travel -= 2*abs(v['clutch'])
        dy = 7.05-v['drop']-fly-v['fold']*(2.7+.24*side*direction)
        dz = (2.15+.88*v['fold']+.28*v['drop'])*direction + (0 if v['side'] else travel)
        dest = hypot(dy,dz)
        a,b = hypot(3.36,1.35),hypot(3.69,.8)
        stretch = max(1,dest/(a+b-.005))
        radius = dest/stretch
        target = atan2(dz,dy)
        def knee(x,y):
            return acos(max(-1,min(1,(radius*radius+x*x-y*y)/(2*radius*x))))
        top = target + direction*knee(a,b)
        low = target - direction*knee(b,a)
        hip = degrees(top-atan2(1.35*direction,3.36))
        shin = degrees(low-atan2(.8*direction,3.69))
        spread = side*(.25*v['drop']+v['wide']+.45*v['fold'])
        if v['side']:
            spread += .54*travel
        p[name] = _trs(hip,0,0,spread,0,0)
        p[name+'_knee'] = _trs(shin-hip,0,0,0,(stretch-1)*3.36,(stretch-1)*1.35*direction)
        p[name+'_pad'] = _trs(-shin+3.9*fly*direction,0,0,0,(stretch-1)*3.69,(stretch-1)*.8*direction)

def _base(v, p, e, key, u, t):
    phase = tau*u
    a = sin(phase)
    if key == 'idle':
        if e:
            v.update(drop=.28+.24*a,pitch=8+2.7*a,nod=-2-4*sin(phase-.55),puff=.065*a,
                     look=6*sin(phase+.52),sway=4*a,energy=.32+.14*cos(3*phase))
        else:
            twitch = _win(u,.36,.401,.46,.57)-.2*_win(u,.57,.61,.63,.78)
            v.update(pitch=4+2*a,roll=-6*twitch,nod=4*sin(phase-.4),
                     tilt=83*twitch+3*a,look=-21*twitch+5*a,neck=.85*abs(twitch),
                     jaw=.24*abs(twitch),puff=.032*a,energy=.26+.14*sin(phase*2))
    if key == 'combat':
        v.update(drop=.82+.17*a,pitch=(19 if e else 13)+2*sin(phase*2),roll=4*a,
                 yaw=(7 if e else -12)+5*a,look=(-5 if e else 11)-6*a,
                 nod=-6-3*sin(phase*2),tilt=4*a if e else -18+6*a,wide=.37,
                 jaw=.17+.08*a,puff=.086+.058*a,energy=.56+.24*sin(phase*3))
    if key == 'quirk':
        if e:
            j = _win(u,.12,.28,.72,.89)
            v.update(yaw=12*j*sin(phase*4),pitch=7+10*j,roll=8*j*cos(phase*3),
                     nod=-20*j+7*j*cos(phase*4),look=35*j*sin(phase*4-.4),tilt=13*j*cos(phase*4),
                     energy=.25+.75*j,lash=20*j*sin(phase*3-.8),drop=.54*j,jaw=.36*j)
        else:
            d = _win(u,.07,.32,.47,.59)
            h = _bell(u,.61,.15)
            v.update(pitch=24*d-10*h,nod=22*d-30*h,look=-32*d+14*h,
                     neck=-.62*d+1.07*h,energy=.22-.2*d+1.04*h,drop=.78*d,
                     jaw=.5*h,tilt=12*d-8*h,puff=.08*h)
    if key in ('move','walk','sprint','strafe','charge','giant'):
        drive,lift = {'move':(2.21,1.68),'walk':(1.59,.93),'sprint':(2.87,2.35),'strafe':(1.7,1.32),
                      'charge':(3,2.49),'giant':(2.5,2.03)}[key]
        _step(v,u,1,drive*(1 if e else .78),lift,walk=key=='walk',side=key=='strafe',bound=key in ('charge','sprint'))
        if e:
            v['puff']=.06+.035*cos(phase*2)
            v['nod']-=6
            v['wide']=.22
            v['energy']=.39+.1*a
        else:
            v['look']=7*sin(phase+.2)
            v['tilt']=10*sin(phase-.8)
            v['drop']+=.23*sin(phase*4)
            v['jaw']=.16+.095*cos(phase*2)
            if key=='walk':
                v['drop']+=.49
                v['hunch']=13
        if key=='strafe':
            v['yaw']=18+7*a
            v['look']=-20-7*a
        if key=='charge':
            v['pitch']+=25
            v.update(energy=1,wide=.58,jaw=.6,neck=.43)
        if key=='giant':
            v.update(scale=1.35,energy=1,puff=.11,wide=.54)
            v['drop'] += .62*_bell(u% .5,.26,.12)
            for i in range(4):
                f=(u+.5*(i//2))%1
                if 0<f<.46:
                    k=sin(pi*f/.46)
                    p[f'fx_fracture_{i}']=_trs(0,-93+65*(i%2)+180*(i//2),0,0,-.18,0,(k,k,.16+.58*f/.46))
    if key=='turn':
        h=_win(u,.04,.31,.58,.87)
        r=_win(u,.2,.53,.62,.97)
        _step(v,u*2,.86*_win(u,.12,.22,.83,.98),1.32,1.13,side=True)
        v.update(turn=81*r,yaw=29*(h-r),look=54*(h-r),tilt=-11*(h-r))
    if key=='hurt':
        k=_bell(t,.12,.12)
        back=_bell(t,.26,.24)
        f=_bell(t,.46,.2)
        v.update(drop=.91*back,pitch=-17*k+10*f,yaw=-19*k+11*back,
                 roll=13*k-4*f,look=22*back-8*f,nod=16*back-10*k,lash=20*back,energy=.25+.67*k)
    if key=='stun':
        v.update(drop=1.12+.19*cos(2*phase),pitch=13+3*sin(2*phase),roll=12*a,
                 look=-14*sin(phase-.7),tilt=-23*sin(phase-.28),nod=25+6*sin(2*phase),
                 jaw=.52,energy=.085,neck=-.45)
    if key in ('death','respawn'):
        down=key=='death'
        fall = _ramp(t,.44,1.08) if down else 1-_ramp(t,.38,1.36)
        snap = _bell(t,1.08,.17) if down else _bell(t,.83,.32)
        charge = _win(t,0,.26,.46,.84) if down else _bell(t,1.38,.44)
        spark = (sin(6*tau*t)**4)*charge if down else _bell(t,.4,.31)
        v.update(energy=.22*(1-fall)+.86*spark,face=1-.92*fall,flat=fall,drop=1.12*fall+1.18*snap,
                 pitch=(96 if e else 14)*fall-9*charge,roll=(-7 if e else 106)*fall-.89*snap,
                 yaw=(6 if e else -14)*fall,tilt=13*fall,nod=(63 if e else 14)*fall+11*charge,
                 jaw=.4*charge+.18*fall,puff=.14*charge-(.04 if e else .19)*fall,
                 lash=23*charge-14*fall,neck=-.44*fall)
        if not down and e:
            p['fx_pulse']=_trs(0,0,0,0,-.16,0,(.25+2*t,spark,.25+2*t)) if spark>.03 else OFF
    if key=='recall':
        hold=_win(u,.06,.21,.74,.96)
        lift=_win(u,.23,.53,.72,.89)
        v.update(y=-8*lift,drop=1.23*(hold-lift),fold=lift,nod=-18*lift,
                 tilt=12*hold*a,turn=360*_ramp(u,.23,.87),energy=.24+hold*.85,lash=18*hold,
                 pitch=13*(hold-lift),puff=.14*hold)
        if e:
            if hold>0:
                p['fx_sigil']=_trs(0,-270*u,0,0,-.2+8*lift,0,(1.02,hold,1.02))
                p['fx_guard']=_trs(0,240*u,0,0,-15,0,lift) if lift>.05 else OFF
        else:
            _vortex(p,u*2,hold,.74)


def _vortex(p,u,power,size=1):
    if power<.02:return
    for i in range(5):
        q=(i/5+u)%1
        b=power*(.55+.38*sin(pi*q))
        p[f'fx_cinder_{i}']=_trs(0,72*i-360*u+12*sin(q*tau),0,0,
                                   -4.25-4.48*i+1.32*sin(q*tau),0,
                                   (size*b*(1+i*.073),b,size*b*(1+i*.073)))


def _strike(v,p,key,t,e,contact,energy=1):
    alt=key=='attack_alt'
    crit=key=='crit'
    side=-1 if alt else 1
    back=_bell(t,contact*.57,contact*.57)
    hit=_win(t,contact*.56,contact,contact+.065,contact+.29)
    tail=_bell(t,contact+.255,.206)
    push=hit*(1.28 if crit else 1)
    v['pitch']+=-12*back+(20 if e else 14)*push-5*tail
    v['yaw']+=side*((-25 if e else -14)*back+(26 if e else 9)*push-7*tail)
    v['roll']+=side*(6*back-9*push+2*tail)
    v['look']+=side*(12*back-(10 if e else 8)*push+5*tail)
    v['tilt']+=side*(8*back-6*push)
    v['drop']+=.67*back+.52*push
    v['energy']+=energy*(.28*back+.75*push)
    v['neck']+=1.07*push-.52*back
    v['jaw']+=.94*push+.17*tail
    v['puff']+=.13*back-.024*hit
    v['nod']+=-13*back+5*push-7*tail
    v['lash']+=13*tail-15*push
    if e:
        v['clutch']=side*(.85*back+.42*hit)
        for i in (-1,1) if crit else (side,):
            if hit>.01 or back>.08:
                q=_ramp(t,contact*.45,contact+.17)
                scale=.46*back+hit*(1.23 if crit else 1)
                p['fx_claw_'+str(i+1)]=_trs(12-33*q,i*(70*q-20),i*(25*q-10),0,0,0,scale)
    else:
        for i in range(3 if crit else 2):
            start=contact+i*.031
            k=_win(t,start-.04,start+.05,start+.115,start+.34)
            if k>.01:
                p[f'fx_pitch_{i}']=_trs(i*4-1,(-3 if i==1 else 1)*side,140*i,
                                        0,0,-7*_ramp(t,start+.09,start+.35),
                                        (k*(1.36 if crit else 1),k,.3+1.08*_ramp(t,start-.04,start+.095)))

def _terror(v,p,key,t,u):
    if key=='lurk':
        v.update(energy=0,face=.34,pitch=3)
    if key=='passive':
        h=_win(t,1,1.05,1.17,1.44)
        v.update(pitch=3+8*h,nod=-21*h,jaw=h,puff=.23*h,neck=1.4*h,energy=h,
                 face=.34+.66*h,scale=(1+.25*h)*(1-.999*_ramp(t,1.31,1.73)))
        if h>.1:
            p['fx_flash_0']=_trs(s=h)
            p['fx_flash_1']=_trs(s=h)
        _vortex(p,u,.91*_bell(t,1.32,.28))
    if key in ('q','q_echo','passive'):
        start=1.05 if key=='passive' else .26
        if key!='passive':
            d=_bell(t,.137,.136)
            hit=_win(t,.138,.26,.38,.67)
            tail=_bell(t,.53,.35)
            v.update(drop=1.86*d+.4*tail,pitch=-8*d+22*hit-7*tail,
                     roll=-8*d+5*tail,tilt=28*d-6*tail,neck=2.29*hit-.6*d,
                     nod=20*d-18*hit+12*tail,jaw=1.17*hit,puff=.13*d+.14*hit-.1*tail,
                     energy=.22+1.2*hit,lash=18*tail-22*hit)
        for i in range(3):
            f=(t-start-i*.074)/.33
            if 0<f<1:
                a=sin(pi*f)**.56
                m=(1.45 if key=='q_echo' else 1)*(.46+1.1*f)*a
                p[f'fx_wail_{i}']=_trs(0,0,i*21+f*45,0,0,-3-20*f,(m,m,a))
    if key in ('w','w_cancel'):
        stop=.75 if key=='w_cancel' else 2.18
        k=_win(t,.02,.18,stop,stop+.22)
        beat=((t-.18)/.4)%1
        pulse=_bell(beat,.91,.32)*k
        finish=_bell(t,stop+.05,.27)
        finish*=1 if key=='w' else -.6
        v.update(drop=1.03*k+.57*pulse,wide=.62*k,energy=.22+.52*k+.51*pulse,
                 pitch=-24*k+3*k*sin(tau*8*t)+17*finish,nod=-17*k+8*pulse,
                 tilt=8*k*sin(tau*4*t),yaw=4*k*sin(tau*5*t),neck=.77*k,
                 puff=.09*k+.08*pulse+.21*finish,jaw=.73*k,lash=16*finish)
        for i,ang in enumerate((-87,-34,34,87)):
            f=_win(t,.12,.25,stop,stop+.12)
            if f>.01:
                p[f'fx_siphon_{i}']=_trs(33+6*sin(7*t+i),ang,5*sin(t*13+i),0,0,0,(f,f,.23+.77*f))
                b=1-beat
                p[f'fx_drop_{i}']=_trs(0,0,42*i,sin(tau*b),2-1.2*sin(1.65*tau*b),-22*b,
                                        .001+1.5*sin(pi*b)**.5)
        if key=='w_cancel':
            v['look']+=32*_bell(t,.91,.31)
            v['roll']-=13*_bell(t,.93,.35)
    if key=='e':
        twist=_bell(t,.16,.16)
        hit=_win(t,.155,.29,.365,.77)
        recoil=_bell(t,.64,.31)
        v.update(pitch=11*twist+19*hit-3*recoil,yaw=-56*twist+54*hit-11*recoil,
                 roll=10*twist-13*hit,look=-18*twist+21*hit,tilt=-9*twist+23*hit,
                 drop=.68*twist+1.15*hit,lash=18*twist-23*hit,
                 energy=.22+.81*hit,jaw=.45*hit,wide=.26*(twist+hit))
        f=_win(t,.17,.26,.39,.71)
        if f>.01:
            g=_ramp(t,.17,.51)
            p['fx_sickle']=_trs(3,-71+135*g,9-19*g,0,-12,-7*g,(f,f,.35+.65*f))
        f=_win(t,.3,.48,.79,.99)
        if f>.01:p['fx_decoy']=_trs(0,-18,0,15,0,-9,f)
    if key in ('r','r_cancel','tempest'):
        loop=key=='tempest'
        stop=.92 if key=='r_cancel' else 1.35
        d=0 if loop else _win(t,0,1.26,stop-.03,stop+.06)
        f=1 if loop else 0 if key=='r_cancel' else _win(t,1.31,1.41,5.35,5.81)
        cycles=4*u if loop else (t-1.35)/.55
        charge=d*(.62+.38*cos((2.4*t+3.7*t*t)*tau))
        beat=cos(tau*cycles)
        swell=f*(.5+.5*beat)
        v.update(drop=1.91*d+.86*swell,pitch=24*d+10*f+8*swell,
                 yaw=18*sin(tau*cycles)*f+6*d*sin(39*t),
                 roll=13*f*sin(pi*cycles)+3*d*cos(27*t),
                 nod=-11*f+8*d+7*sin(tau*cycles)*f,
                 look=22*f*sin(tau*cycles+.5),tilt=18*f*cos(pi*cycles),
                 jaw=.51*d+.77*f,neck=-.68*d+.85*swell,fold=.42*f*(1-swell),
                 puff=.21*d+.15*charge+.16*swell,energy=.22+charge+1.04*f,
                 y=-2.61*f*(1-swell),lash=21*f*sin(tau*cycles+.3))
        if key=='r':
            v['turn']=720*_ramp(t,1.35,5.45)
            v['z']=4.5*_win(t,0,.74,1.3,1.36)-5*_win(t,1.3,1.37,5.28,5.85)
        if key=='r_cancel':
            a=_bell(t,.99,.31)
            v.update(roll=17*a,look=-38*a,neck=-.88*a,jaw=.83*a)
        if charge>.45:
            p['fx_flash_0']=_trs(s=.84+.24*charge)
            p['fx_flash_1']=_trs(s=.89+.22*charge)
        _vortex(p,cycles*.5,f,.95+.23*swell)


def _pulse(p,t,start):
    f=(t-start)/.56
    if 0<=f<1:
        p['fx_pulse']=_trs(0,0,0,0,-.38,0,(.36+1.48*sqrt(f),max(.001,1-f),.36+1.48*sqrt(f)))


def _thunder(v,p,key,t,u):
    if key in ('q','q_cancel'):
        stop=.54 if key=='q_cancel' else 1.16
        a=_win(t,.01,.15,stop-.12,stop+.035)
        h=_bell(t,stop,.177)
        r=_bell(t,stop+.21,.31)
        _step(v,t*1.73,a,2.76,2.42,bound=True)
        v['pitch']+=26*a+(32 if key=='q' else -25)*h-7*r
        v['nod']+=-7*a-27*h+15*r
        v.update(jaw=.5*a+.97*h,energy=.22+.68*a+.87*h,neck=1.23*h,puff=.09*a+.24*h,
                 wide=.47*a,roll=(16 if key=='q_cancel' else 5)*r,lash=-17*h+13*r)
        if key=='q': _pulse(p,t,stop)
        else:v['energy']*=1-.91*r
    if key in ('w','w_return'):
        hard=key=='w_return'
        start=.32 if hard else .18
        a=_bell(t,start*.61,start*.61)
        h=_win(t,start*.56,start,start+.086,start+.29)
        r=_bell(t,start+.33,.33)
        lift=_win(t,.07,.25,.32,.49) if hard else 0
        v.update(pitch=5*a+(38 if hard else 31)*h-(26 if hard else 7)*r,
                 nod=-32*a+14*h-18*r,yaw=-14*a+16*h,tilt=13*a-15*h+3*r,
                 neck=1.4*h+.57*r,jaw=(1.2*a+.54*r)*(1-.74*h),
                 drop=1.12*h+.36*a,puff=.12*h+.18*r,lash=-16*h+17*r,
                 energy=.22+.8*h+(.86 if hard else .12)*r,y=-3.66*lift,fold=.78*lift)
        z=a+.72*h
        if z>.04:p['fx_fangs']=_trs(s=z*(1.43 if hard else .94))
        if hard and r>.03:p['fx_guard']=_trs(0,360*r,0,0,-15,0,(1.42-r*.55,r,1.42-r*.55))
    if key in ('e','e_guard'):
        self_cast=key=='e_guard'
        pos=0 if self_cast else -16
        a=_win(t,0,.24,.55,1.24)
        h=_bell(t,1.45,.21)
        r=_bell(t,1.72,.39)
        v.update(pitch=-13*a+(17 if self_cast else 6)*h-9*r,nod=-34*a+15*h-12*r,
                 neck=1.08*a,energy=.22+.7*a+1.3*h+.64*r,jaw=.85*a+.5*r,
                 drop=(1.66 if self_cast else .4)*h,puff=.11*a+.25*r,lash=16*h)
        k=_win(t,.01,.31,1.39,1.64)
        if k>.02:p['fx_sigil']=_trs(0,152*t,0,0,-.27,pos,(k,k,k))
        k=_win(t,1.35,1.4,1.53,1.72)
        if k>.01:p['fx_strike']=_trs(0,16*sin(57*t),0,0,-.12,pos,(k,1,k))
        if self_cast:
            g=_win(t,1.39,1.55,2.19,2.54)
            if g>.025:p['fx_guard']=_trs(0,149*t,0,0,-15.14,-.7,g*(1+.13*cos(14*t)))
        _pulse(p,t,1.4)
        if 'fx_pulse' in p and p['fx_pulse']!=OFF:p['fx_pulse'][5]=pos
    if key=='r':
        d=_bell(t,.22,.22)
        f=_clamp((t-.32)/.45)
        air=4*f*(1-f)
        land=_win(t,.64,.77,.845,1.22)
        roar=_bell(t,1.32,.54)
        giant=_ramp(t,.33,.61)
        v.update(pitch=24*d-11*air+28*land-12*roar,nod=10*d-13*air+3*land-23*roar,
                 yaw=12*d-12*air+6*roar,drop=1.98*d+2.22*land,
                 neck=.8*roar,wide=.67*land,fold=air*.85,
                 puff=.12*d+.16*land+.13*roar,jaw=.6*air+.4*land+roar,
                 energy=.22+.76*d+.81*giant+.49*land,
                 y=-13*air,z=5*_ramp(t,0,.22)-11*_ramp(t,.32,.77),
                 scale=1+.35*giant,lash=-25*land+14*air+13*roar)
        _pulse(p,t,.77)
        for i in range(4):
            m=_win(t,.756,.86,1.05,1.54)
            if m>.01:p[f'fx_fracture_{i}']=_trs(0,45+i*90,0,0,-.18,0,(m,m,.3+.81*m))
    if key=='passive':
        v.update(energy=.12+sum(.21*_ramp(t,.14+.39*i,.25+.39*i) for i in range(5)),
                 puff=.04+.06*sin(2*t),pitch=7+5*sin(tau*t/.39)*_win(t,.04,.24,1.74,2.13))
        if t>2:_strike(v,p,key,t-2,True,.3)
        for i in range(3):
            k=_win(t,2.29+.08*i,2.37+.08*i,2.47+.08*i,2.71+.08*i)
            if k>.02:
                x,y,z,a=[(4,-16,-14,70),(-7.28,-16,-18.1,-40),(.42,-16,-27.29,-92)][i]
                p[f'fx_jump_{i}']=_trs(0,a,0,x,y,z,(k,k,1))


def _assemble(h, p, v, t):
    e=h=='charged_creeper'
    power=max(.001,v['energy'])
    a=v['puff']
    p['root']=_trs(0,v['turn'],0,v['x'],v['y'],v['z'],v['scale'])
    p['hips']=_trs(0,0,0,0,v['drop'],0)
    p['body']=_trs(.37*v['pitch'],.34*v['yaw']+v['sway'],.36*v['roll'])
    p['ribcage']=_trs(.63*v['pitch']+v['hunch'],.66*v['yaw'],.64*v['roll'],
                       0,0,0,(1+a,1-.29*a+.035*v['neck'],1+a))
    p['head']=_trs(v['nod']-.65*v['pitch']-.64*v['hunch'],v['look'],v['tilt'],
                   0,-v['neck']-.32*abs(v['tilt']/30),-.67*max(0,v['neck']))
    p['mandible']=_trs(15*v['jaw'],0,0,0,1.42*v['jaw'],-.76*v['jaw'])
    p['throat']=_trs(s=(1+.09*v['jaw'],1+v['jaw'],1))
    p['tail_0']=_trs(-5+.34*v['lash'],v['sway']-v['yaw']*.35)
    p['brush']=_trs(.46*v['lash'],-v['yaw']*.36)
    for sign in (-1,1):
        p[f'ember_{sign+1}']=_trs(s=(1,v['face']*(.85+.37*power),1))
        side='left' if sign>0 else 'right'
        p[f'brow_plate_{side}']=_trs(0,0,-sign*(4+12*power),0,-.34*v['jaw'],0)
        p[f'brow_tip_{side}']=_trs(-8*power,sign*7*v['jaw'],0)
    _feet_pose(p,v,h)
    if e:
        p['capacitor_cup']=_trs(.31*v['lash'])
        p['capacitor_crystal']=_trs(3*power,8*v['sway'],0,0,0,0,(1,1+.73*power,1))
        p['storm_arc_upper']=_trs(0,-12*v['sway'],0)
        p['storm_arc_middle']=_trs(0,13*v['sway'],0)
        p['storm_arc_lower']=_trs(0,0,0,0,-v['drop'],0)
        for sign,side in [(-1,'right'),(1,'left')]:
            p['coil_'+side]=_trs(6*power,sign*8*v['lash']/15,-sign*(3+12*power))
        for i in range(4):
            n=('upper','middle','lower_left','lower_right')[i]
            for j in range((9,8,6,6)[i]):
                amp=max(.001,min(1.54,(power*1.54-.065*i)*(.76+.31*sin(t*tau*4-j*.65+i))))
                p[f'storm_arc_{n}_segment_{j}']=_trs(0,0,6*sin(j+t*tau*4),0,.13*sin(t*tau*4+j),0,amp)
    else:
        p['fuse']=_trs(6*v['jaw']+.34*v['lash'],0,-.29*v['tilt'])
        p['fuse_smoke']=_trs(0,0,-85*v['flat'])
        p['fuse_flame']=_trs(0,0,7*sin(t*tau*5),0,0,0,max(.001,power*(1.74+.15*cos(t*tau*5))))
        p['powder_tank']=_trs(.32*v['lash'],.22*v['sway'])
        for j in range(6):
            p[f'fuse_smoke_{j}']=_trs(0,0,0,.43*sin(t*tau*2-j),.27*cos(t*tau*2-j),0,
                                       max(.001,power*(1.56+.48*sin(t*tau*2-j))))
    return p


@lru_cache(None)
def _loops(hero):
    return {c['id'] for c in clips(hero) if c['loop']}


def sample(hero,key,t,duration,bones):
    e=hero=='charged_creeper'
    if key in _loops(hero) and t>=duration-1e-8:t=0.
    u=t/duration
    p={k:OFF[:] for k in bones if k.startswith('fx_')}
    v=_pose()
    _base(v,p,e,key,u,t)
    if key in ('attack','attack_alt','crit','step_hit'):
        s=t
        if key=='step_hit':
            _step(v,u*2.6,_win(t,0,.17,.56,.72),2,1.7,bound=False)
            s-=.72
        _strike(v,p,key,s,e,{'crit':.33,'attack_alt':.24,'step_hit':.23}.get(key,.165 if e else .16))
    if e:_thunder(v,p,key,t,u)
    else:_terror(v,p,key,t,u)
    clock=t
    if key=='lurk' or key=='passive' and not e and t<=1:clock=0
    if key in _loops(hero):clock=round(duration)*u
    if key=='lurk':clock=0
    if key=='death' and t>=1.4 or key=='respawn' and t<=.13:clock=0
    return _assemble(hero,p,v,clock)
