"""Two apothecaries for the review rig. Geometry in model pixels, cues in seconds.

Hands solve to authored targets in chest space, with the upper and lower arms
retaining their real lengths. Ground cues, detached props and ballistic paths
use the same root space as the review rig (Y down, -Z forward).
"""
from math import asin, atan2, cos, degrees, pi, radians, sin, sqrt

from weapons import _block, _bone, _taper


GOLD, BRASS, PALE = '#ffc662', '#975329', '#fff1b8'
MINT, BLUE, PINK, JADE = '#96ff49', '#6fdfff', '#ff589f', '#34f6b0'
NIGHT, INK, AIR = '#382149', '#152333', '#d5fff8'
REAGENTS = (MINT, BLUE, PINK)
TAU = pi*2
HIDE = [0, 0, 0, 0, 0, 0, .001, .001, .001]


def _clip(key, title, group, length, contact, cue, *marks, skill='', loop=False):
    return dict(id=key, name=title, group=group, duration=length, contact=contact, cue=cue,
                marks=list(marks), skill=skill, loop=loop)


def clips(hero):
    witch = hero == 'witch'

    def cast(key, title, duration, contact, cue, *marks, role=None):
        return _clip(key, title, '技能', duration, contact, cue, *marks, skill=role or key)

    def strike(key, title, duration, contact, cue):
        return _clip(key, title, '普攻', duration, contact, cue, (contact, '离杖'), skill='attack')

    def cycle(key, title, length, text, group='移动'):
        return _clip(key, title, group, length, -1, text, loop=True)

    idle = cycle('idle', '轻摇试剂' if witch else '倚秤盘账', 3.6 if witch else 4.25,
                 '左手轻晃，视线斜落药液，帽尖滞后回摆。' if witch else '身体压在秤杖上，左掌转动翡翠。', '待机')
    move = cycle('move', '轻快碎步' if witch else '跛行赶路', .75 if witch else .9,
                 '脚跟交替抬起，背瓶与帽檐各有惯性。' if witch else '右脚着地快，左脚拖后，秤盘反向摆动。')
    basic = strike('attack', '蒸馏飞沫' if witch else '掷翡翠印', .725, .125,
                   '腕先挑、杖尾随，药滴从蔷薇花心脱离。' if witch else '短促推秤，旋转印记从秤梁中央打出。')
    if witch:
        skills = [
            cast('q', '腐毒烧瓶', 1.15, .35, '侧身过肩扬瓶，松手后腐毒烧瓶沿高抛线翻滚落地化为酸池。',
                 (.175, '满弓'), (.35, '脱手'), (.775, '酸池爆裂')),
            cast('w', '冻霜烧瓶', .975, .25, '压低肩肘从外侧平甩出凝霜烧瓶，落地绽开霜雾与催化反应。',
                 (.14, '沉肘'), (.25, '平甩'), (.58, '冻霜爆散')),
            cast('e', '蔷薇蜜瓶', .925, .25, '屈膝托瓶掌根上挑，轻盈抛出一瓶蔷薇花露为友军回血催化。',
                 (.14, '托瓶'), (.25, '上挑'), (.62, '花露绽放')),
            cast('r', '炼金大坩埚', 4.4, .5, '大开双臂将沸腾炼金大坩埚砸落前方，挥杖搅动三轮催化爆沸。',
                 (.5, '立锅初沸'), (1.5, '二轮催化'), (2.5, '三轮催化'), (3.5, '终极爆沸')),
        ]
        variations = [
            cast('ice', '凝霜剂 · 平抛', 1.1, .35, '降低肘位，从肩外侧甩出冰瓶，落地绽冰。',
                 (.35, '甩瓶'), (.725, '凝霜'), role='q'),
            cast('rose', '蔷薇剂 · 托送', 1.2, .35, '屈膝托瓶，掌根上挑送出治疗药瓶，落点花露上升。',
                 (.35, '上挑'), (.85, '绽放'), role='q'),
            cast('double', '双充 · 转肩连掷', 1.85, .35, '第一瓶离手即借腰劲回旋，再从侧腰推出第二瓶。',
                 (.35, '第一瓶'), (.85, '再装填'), (1.1, '第二瓶'), role='q'),
            cast('mix', '三色魔药 · 行进连调', 2.4, .05, '利用三次翻腕演示调配循环，脚下不停。',
                 (.05, '青萤转冰蓝'), (.85, '冰蓝转蔷薇'), (1.65, '蔷薇转青萤'), role='e'),
            cast('passive', '余滴回炼', 1.15, .45, '杖首挑回毒滴，以掌中小瓶承接回流。',
                 (.45, '回收'), (.625, '入瓶')),
            cast('cancel', '坩埚 · 施法受阻', .95, .375, '锅体尚未成形即遭打断，肘部急收护住药瓶。',
                 (.375, '中断'), role='r'),
        ]
    else:
        skills = [
            cast('q', '虚弱药剂', .95, .2, '右肩挺出，天平杖平指，向前打出一道虚弱炼金药箭。',
                 (.2, '出药'), (.5, '致弱')),
            cast('w', '金果救赎', 1.375, .3, '烈娜塔式回光救赎：举起璀璨金苹果契印，果断前推赐予友军尸化回光。',
                 (.125, '举金果'), (.3, '降契救赎'), (.75, '金光灌注'), (1.025, '契成')),
            cast('e', '赎买锁链', 1.025, .2, '双臂横展掷出翡翠锁链，随后骤然胸前合掌将两名目标狠狠撞击。',
                 (.12, '展臂甩链'), (.2, '锁链拉紧'), (.425, '合掌对撞')),
            cast('r', '警世洪钟', 3.475, .35, '双手高举翡翠天平敲响村庄黄金大钟，三声洪亮钟波震退并显形敌军。',
                 (.35, '一鸣洪钟'), (1.1, '二鸣震波'), (1.85, '三鸣显形'), (2.6, '收钟归平')),
        ]
        variations = [
            cast('rescue', '赎命秘药 · 只救友军', 1.225, .3, '低位急送秘药，未波及敌人，损血后扶杖喘息。',
                 (.3, '递药'), (.675, '治疗'), role='w'),
            cast('guard', '封柜拒客 · 自护', 1.075, .2, '近身推拒后缩肩护脸，单片契约盾回拢至身前。',
                 (.2, '推拒'), (.45, '护身'), role='e'),
            cast('passive', '两清契据', 1.25, .525, '翻掌亮出双面契据，两股回流分别补充生命与法力。',
                 (.275, '亮契'), (.525, '两清')),
            cast('cancel', '公约 · 立誓中断', 1.075, .25, '顿杖前被打断，失去支撑，收回秤杖重新站稳。',
                 (.25, '打断'), role='r'),
        ]
    return [idle, move, basic, *skills,
            cycle('ready', '随时开瓶' if witch else '戒备护契', 2.35 if witch else 2.75,
                  '护住试剂，杖端锁向敌方。' if witch else '护住左掌翡翠，屈身举秤。', '待机'),
            cycle('inspect', '闻香辨药' if witch else '掌中鉴宝', 3.15 if witch else 3.85,
                  '低头嗅闻后被呛退，药瓶留在掌中。' if witch else '举宝凑近单眼，转腕比对翡翠棱面。', '待机'),
            cycle('walk', '减速 · 探步' if witch else '减速 · 拄杖蹒跚', 1.1 if witch else 1.325,
                  '短步试探，抬足高度降低。'),
            cycle('sprint', '高速 · 提裙疾行' if witch else '高速 · 护箱奔逃', .575 if witch else .65,
                  '身体前压，杖尾向后收起，衣饰追随步速。'),
            cycle('strafe', '侧步 · 让位', 1.05, '领步打开，后脚并拢，头部保持朝前。'),
            strike('sweep', '反腕侧挥' if witch else '横秤拨珠', .85, .225,
                   '从外侧扫回，左肩平衡反向转动。'),
            strike('critical', '暴击 · 玫瑰爆珠' if witch else '暴击 · 重印落槌', 1.025, .325,
                   '大幅提杖，重心压下的同时放出强化弹体。'),
            strike('step_attack', '急停 · 点射', 1.275, .575, '行进收脚，重心落稳才挥杖，出手后收势。'),
            *variations,
            _clip('hurt', '受击 · 失衡', '状态', .625, .075, '上身受力后倒，双腿留在原地缓冲。', (.075, '受击')),
            cycle('stun', '眩晕 · 摇摆', 1.55, '肩臂脱力，头部与躯干错相摇晃。', '状态'),
            _clip('death', '阵亡 · 碎瓶覆帽' if witch else '阵亡 · 折秤伏倒', '状态', 1.85, .675,
                  '瓶子坠地碎裂，帽檐落下遮脸。' if witch else '秤杖脱手断开，双手护胸向前伏倒。',
                  (.4, '脱手'), (.675, '破碎'), (1.45, '落地')),
            _clip('revive', '复活 · 重聚' if witch else '复活 · 重立契约', '状态', 2.05, 1.475,
                  '从倒地姿态撑起，收回遗落的道具。', (.575, '撑起'), (1.475, '重握')),
            _clip('recall', '回城 · 花露蒸腾' if witch else '回城 · 合契封印', '状态', 3.6, 2.825,
                  '把瓶中花露倾入锅内，随蒸汽升起。' if witch else '秤盘归平，盖印合契，翡翠光柱升起。',
                  (1.25, '准备'), (2.825, '升腾'))]


def _gem(parts, color, x=0, y=0, z=0, r=1):
    _taper(parts, color, (x, y-r, z), (x, y+.15*r, z), .08, 1.45*r)
    _taper(parts, color, (x, y+.15*r, z), (x, y+r, z), 1.45*r, .08)
    _block(parts, AIR, x-.24*r, y-.15*r, z-.54*r, .21*r, .31*r, .16*r)


def _loop(parts, color, r, thickness=.25, n=16):
    for i in range(n):
        def pos(k):
            return (r*cos(TAU*k/n), 0, r*sin(TAU*k/n))
        _taper(parts, color, pos(i), pos(i+1), thickness, thickness)


def equip(hero, bones):
    witch = hero == 'witch'
    for old in ('weapon', 'bottle'):
        bones.pop(old, None)
    if witch:
        bones['left_arm']['offset'][0] = 6.08
        bones['right_arm']['offset'][0] = -6.04  # Clear the hood's asymmetrical lower seam.
    shaft = _bone(bones, 'weapon', 'right_hand')
    _block(shaft, NIGHT if witch else INK, 0, 3.8, 0, .84, 11.8 if witch else 17.2, .84)
    _block(shaft, BRASS, 0, 0, 0, 1.12, 3.1, 1.12)
    end = 9.7 if witch else 12.4
    for y in (-1.7, 1.7, 3.6, end-.42):
        _block(shaft, GOLD, 0, y, 0, 1.37, .42, 1.37)
    crown = _bone(bones, 'crown', 'weapon', (0, -1.8, 0))
    _taper(crown, NIGHT if witch else INK, (0, .25, 0), (0, -9, 0), .86, 1.17)
    for y in (-1, -5.9, -7.8):
        _block(crown, GOLD, 0, y, 0, 1.55, .55, 1.55)
    if witch:
        _gem(crown, PINK, 0, -10, 0, 2.22)
        for i in range(5):
            x, z = 2.6*cos(TAU*i/5), 2.6*sin(TAU*i/5)
            _taper(crown, '#ac215f', (0, -7.3, 0), (x, -9.4, z), 1.05, 1.44)
            _taper(crown, '#ff8eaf', (x, -9.4, z), (.68*x, -11.9, .68*z), 1.45, .2)
        for i in (-1, 1):
            _taper(crown, '#58bed1', (0, -7.38, 0), (2.97*i, -8.96, 0), 1.2, .12)
    else:
        _gem(crown, JADE, 0, -10, 0, 1.65)
        beam = _bone(bones, 'balance', 'crown', (0, -8.65, 0))
        _block(beam, GOLD, 0, 0, 0, 8.7, .64, .77)
        for i, label in ((-1, 'outer'), (1, 'inner')):
            x = 4.05*i
            _gem(beam, PALE, x, 0, 0, .54)
            pan = _bone(bones, 'pan_'+label, 'balance', (x, 0, 0))
            for a in (-1, 1):
                _taper(pan, GOLD, (0, 0, 0), (a*1.22, 3.05, 0), .13, .13)
            _taper(pan, BRASS, (0, 3.04, 0), (0, 3.75, 0), 2.56, 1.3)
            _block(pan, GOLD, 0, 3, 0, 2.8, .22, 2.75)
            _gem(pan, JADE, 0, 2.52, 0, .8)
    for j, color in enumerate(REAGENTS if witch else (JADE,)):
        parts = _bone(bones, 'fx_vial'+str(j), 'root')
        _block(parts, color, 0, -.1, 0, 2.82, 2.1, 2.82)
        _taper(parts, color, (0, -1.1, 0), (0, -2, 0), 2.82, 1.28)
        _block(parts, '#b1dee2', 0, -2.15, 0, 1.38, .83, 1.38)
        _block(parts, GOLD, 0, -2.53, 0, 1.86, .34, 1.86)
        _block(parts, '#a56335', 0, -2.97, 0, 1.2, .58, 1.17)
        _block(parts, PALE, 0, 1, 0, 2.4, .27, 2.4)
        _block(parts, AIR, -.83, -.55, -1.43, .41, .95, .08)
        _block(parts, AIR, .85, .37, -1.43, .22, .3, .08)
    if witch:
        pot = _bone(bones, 'fx_cauldron', 'root')
        _taper(pot, NIGHT, (0, -5, 0), (0, 0, 0), 10.5, 7)
        _block(pot, '#604078', 0, -5.35, 0, 11.2, .88, 11.2)
        _block(pot, GOLD, 0, -5.9, 0, 11.4, .37, 11.4)
        for i, color in ((-1, MINT), (1, PINK)):
            _block(pot, color, 2.5*i, -6.2, 0, 4.68, .58, 9.75)
            _block(pot, BRASS, 6*i, -4, 0, 2.4, .76, 2.65)
            _gem(pot, color, 2*i, -3.5, -4.68, 1.16)
    else:
        _gem(_bone(bones, 'fx_emerald', 'root'), JADE, r=1.5)
        for name in ('a', 'b'):
            shield = _bone(bones, 'fx_guard_'+name, 'root')
            _block(shield, '#178670', 0, 0, 0, 6.6, 5.6, .55)
            for i in (-1, 1):
                _taper(shield, GOLD, (3.2*i, 2.8, 0), (0, 5.5, 0), .61, .53)
                _block(shield, GOLD, i*3.2, 0, 0, .5, 6.2, .72)
            _block(shield, PALE, 0, -2.78, 0, 6.8, .6, .78)
            _gem(shield, JADE, 0, .15, -.6, 2.42)
    for i in range(9):
        c = REAGENTS[i%3] if witch else (JADE, PALE, GOLD)[i%3]
        _gem(_bone(bones, f'fx_spark{i}', 'root'), c, r=1.17)
    for i, c in enumerate((PINK, MINT) if witch else (JADE, GOLD)):
        ring = _bone(bones, f'fx_loop{i}', 'root')
        _loop(ring, c, 5.5, .36)
        for k in range(4):
            _gem(ring, PALE, 5.5*cos(k*pi/2), 0, 5.5*sin(k*pi/2), .63)
    shot = _bone(bones, 'fx_shot', 'root')
    _gem(shot, PINK if witch else JADE, r=1.54)
    if not witch:
        _loop(shot, GOLD, 1.87, .49, 8)


def _mix(a, b, k):
    return tuple(x+(y-x)*k for x, y in zip(a, b))


def _add(a, b, k=1):
    return tuple(x+k*y for x, y in zip(a, b))


def _unit(v):
    length = max(.000001, sqrt(sum(x*x for x in v)))
    return tuple(x/length for x in v)


def _cross(a, b):
    x, y, z = a
    u, v, w = b
    return y*w-z*v, z*u-x*w, x*v-y*u


def _transpose(m):
    return tuple(zip(*m))


def _vec(m, v):
    x, y, z = v
    return tuple(a*x+b*y+c*z for a, b, c in m)


def _mul(m, n):
    return _transpose([_vec(m, c) for c in _transpose(n)])


def _rot(angles):
    x, y, z = map(radians, angles)
    a, b, c = cos(x), cos(y), cos(z)
    d, e, f = sin(x), sin(y), sin(z)
    return ((b*c, c*d*e-a*f, a*c*e+d*f), (b*f, a*c+d*e*f, a*e*f-c*d), (-e, b*d, a*b))


def _angles(m):
    if abs(m[2][0]) > .9999999:
        return [degrees(atan2(-m[1][2], m[1][1])), -90 if m[2][0] > 0 else 90, 0]
    return [degrees(atan2(m[2][1], m[2][2])), degrees(asin(-m[2][0])), degrees(atan2(m[1][0], m[0][0]))]


def _joint(v, pole, lengths):
    """Analytic two-link solution, local Y follows each limb."""
    a, b = lengths
    d = min(a+b-.008, max(abs(a-b)+.01, sqrt(sum(x*x for x in v))))
    u = _unit(v)
    x = _unit(_cross(u, pole))
    side = _cross(x, u)
    mid = (a*a-b*b+d*d)/(2*d)
    h = sqrt(max(0, a*a-mid*mid))
    first = tuple((mid*y+h*z)/a for y, z in zip(u, side))
    second = tuple(((d-mid)*y-h*z)/b for y, z in zip(u, side))
    return (_transpose((x, first, _cross(x, first))), _transpose((x, second, _cross(x, second))))


def _ease(x):
    v = min(1, max(0, x))
    return v*v*(3-2*v)


def _rise(t, a, b):
    return _ease((t-a)/(b-a))


def _env(t, a, b, c, d):
    return _rise(t, a, b)*(1-_rise(t, c, d))


STRIKE = {'attack': .125, 'sweep': .225, 'critical': .325, 'step_attack': .575}
GAIT = {'walk': .53, 'move': 1, 'sprint': 1.38, 'strafe': .74, 'step_attack': .9, 'mix': .91}


def _actor(witch, key, t, duration, bones):
    u = t/duration
    wave = sin(TAU*u)
    breath = wave*.26 if key in ('idle', 'ready', 'inspect', 'stun') else 0
    # Torso pitch, twist, roll, knee bend, shift. Hand targets from the shoulders.
    state = dict(body=(7 if witch else 16, -7 if witch else 4, 1, 1.1+breath, -.32),
                 face=(-4 if witch else -11, 6 if witch else -4, -5 if witch else 3),
                 r=(-3.65, 5.4, -6.6) if witch else (-3.5, 5.8, -6.9),
                 l=(2.65, 3.25, -7.15) if witch else (.9, 4.9, -6.2),
                 staff=(19, -15, -12) if witch else (12, 12, -5),
                 wrist=(0, 0, 0))
    travel, lift = [0, 0], [0, 0]
    spread = swing = support = sink = levitate = 0
    fall = key in ('death', 'revive')

    def pose(w, body=None, r=None, l=None, staff=None, face=None, wrist=None):
        for part, goal in (('body', body), ('r', r), ('l', l), ('staff', staff),
                           ('face', face), ('wrist', wrist)):
            if goal is not None:
                state[part] = _mix(state[part], goal, w)

    if key in GAIT:
        speed = GAIT[key]
        phase = TAU * (t/.8 if key in ('step_attack', 'mix') else u)
        gate = 1-_rise(t, .22, .5) if key == 'step_attack' else 1
        foot, lead = sin(phase), cos(phase)
        bob = (1-cos(phase*2))*.5
        if key == 'strafe':
            spread = .62+.75*foot
            travel = [.5*foot, -.5*foot]
        else:
            travel = [3.2*speed*foot, -3.2*speed*foot]
        travel = [x*gate for x in travel]
        lift = [max(0, sign*lead)**2*(1.65 if witch else 1.38+.38*sign)*speed*gate for sign in (1, -1)]
        sway = speed*foot
        pose(gate, (4+8*speed if witch else 14+6*speed, -8*sway,
                    2.5*lead, .98+.85*speed*bob, .7*foot),
             (-3.65-.42*speed, 5-1.55*sway, -5.95-2.12*sway),
             (2.8, 3.6+.75*sway, -6.8+.95*sway) if witch else (1.4, 5.2+sway, -5.55+2.45*sway),
             (13+16*speed+9*sway, -18+8*foot, -16+4*lead) if witch else (19+6*speed+4*sway, 12, -9),
             (-5 if witch else -13, 6*sway, -1.8*lead))
        swing = speed*gate*sin(phase-.48)
    if key == 'idle':
        if witch:
            pose((1-cos(u*TAU))*.5, (9, -16, 3, 1, .48), l=(2.1, 1+wave, -8.4),
                 face=(9, -20, 6), wrist=(5*wave, 0, 17*sin(u*TAU*4)))
        else:
            pose((1-cos(u*TAU))*.5, (19, 1, -6, 1.4, -.83), l=(-1.35, 3.2, -7.1),
                 face=(11, -16, -5), wrist=(0, 25*sin(u*TAU*3), 6*wave))
    elif key == 'ready':
        pose(1, (12 if witch else 18, 14, -2, 1.9+breath, -.63), (-3, 2.7+wave*.6, -8.1),
             (1, 4, -7.6), (33+3*wave, -20, -12), (-12, -11, 3))
    elif key == 'inspect':
        pose(_env(u, .03, .32, .6, .95), (11, -9, 4, 1.26, .4), l=(-2.05, .85, -8.85),
             face=(12, -9, 5), wrist=(11, 40*wave, 8))
        if witch:
            pose(_env(u, .48, .57, .62, .86), (-13, 7, -8, 1.85, -.8),
                 l=(3, 2, -9.3), staff=(8, 15, -24), face=(-18, 13, -16))
    if key in STRIKE:
        c = STRIKE[key]
        side = key == 'sweep'
        heavy = key == 'critical'
        pose(_env(t, max(0, c-.34), c*.57 if c < .4 else .46, c-.1 if c > .25 else c*.57, c+.012),
             (-8 if heavy else 1, 24, -7, 1.55, -.78), (-5.3, -2 if heavy else 4.1, -5),
             (2, 3, -7), (-32 if heavy else -4, -5, -25 if side else -12), (3, -20, 5))
        pose(_env(t, c-.12, c+.025, c+.07, c+.5),
             (16 if heavy else 9, -14 if not side else -25, 4, 2 if heavy else 1.25, .74),
             (-1, 3.2, -9.6), (4, 5, -4.7), (38 if heavy else 34, 2, 16 if side else -3),
             (-12, 12, -4))
        swing += _env(t, c-.075, c+.06, c+.14, c+.44)
    elif witch and key in ('q', 'double', 'ice', 'rose'):
        for i in range(2 if key == 'double' else 1):
            dt = t-.75*i
            side, low = key == 'ice' or i, key == 'rose'
            pose(_env(dt, 0, .175, .185, .345),
                 (0 if low else -10, -33, 12, 2 if low else 1, -.65), (-4, 4, -7),
                 (6.9, 1.1, 4.8) if side else (4.4, 7.5, 2.4) if low else (5, -6.3, 4.25),
                 (19, -25, -19), (3, 23, -8), (-17, 0, 15))
            if not (side or low):
                pose(_env(dt, 0, .065, .08, .19), l=(7.46, -.1, -2.6))
            pose(_env(dt, .16, .26, .27, .35), l=(7.8, -1, -2.8) if side else
                 (5, 7.6, -3) if low else (5.4, -7.46, -3.25))
            pose(_env(dt, .255, .35, .375, .68),
                 (10 if low else 16, 21, -9, 1.6, .9), (-4.65, 5, -3),
                 (1.25, .6 if side else 2.6 if low else -3.2, -9.68),
                 (18, -16, -17), (-15, -18, 5), (12, 0, -8))
            pose(_env(dt, .37, .51, .53, .81), l=(-2.9, 4.3, -8.3), wrist=(28, 8, -6))
    elif witch and key == 'w':
        # W: Frost Vial Smash (crisp low sidearm ice-vial sling!)
        pose(_env(t, 0, .14, .16, .27), (-2, -34, 14, 1.4, -.8), (-4.2, 4.4, -6.5),
             (7.4, 1.2, 4.4), (16, -24, -18), (4, 24, -8), (-18, 0, 16))
        pose(_env(t, .16, .25, .32, .68), (15, 22, -10, 1.75, .95), (-4.8, 5.2, -3.2),
             (.9, .4, -9.8), (22, -14, -18), (-14, -20, 6), (16, 0, -12))
    elif witch and key in ('e', 'mix'):
        # E: Rose Nectar Vial Lob (graceful kneeling underhand-to-high loft!)
        dt = t%.8 if key == 'mix' else t
        pose(_env(dt, 0, .14, .16, .27), (6, -26, 9, 2.3, -.5), (-3.8, 4.6, -6.4),
             (4.8, 7.6, 2.2), (14, -20, -16), (6, 18, -6), (-12, 0, 14))
        pose(_env(dt, .16, .25, .34, .76), (-8, 16, -6, .85, .65), (-4.4, 4.2, -4.4),
             (1.4, -4.2, -9.6), (8, -16, -12), (-14, -12, 4), (18, 0, -10))
    elif not witch and key in ('w', 'rescue'):
        # Renata W Golden Apple Bailout: raise glowing pact high, snap forward open-palm blessing!
        pose(_env(t, 0, .14, .17, .29), (-8, -14, -6, 1.05, -.6), (-3.6, 3.8, -6.2),
             (.6, -3.4, -7.8), (8, 8, -8), (-14, 12, -8))
        pose(_env(t, .17, .30, .42, .85), (12, 18, -5, 1.45, .85), (-4.2, 4.8, -6.6),
             (.4, -1.8 if key == 'w' else 1.2, -10.4), (16, 18, -10), (-10, -14, 4))
        pose(_env(t, .55, .85, .95, duration), (18, 2, -4, 1.75, -.5),
             l=(-1.2, 3.6, -6.8), face=(4, -10, 2))
    elif not witch and key in ('q', 'e', 'guard'):
        seal = key == 'q'
        if seal:
            pose(_env(t, 0, .105, .12, .21), (7, 19, -3, 2, -.56),
                 (-2.7, 4.1, -5.3), (-1.2, 3.4, -6.25), (11, -14, -8))
            pose(_env(t, .1, .21, .32, .78), (14, -16, 1, 1.68, .6),
                 (-.3, 2, -10), (3.8, 4.4, -4.6), (37, 1, -6), (-9, 12, 2), (16, 0, -15))
        else:
            # E: Ransom Chain Lash + Twin Clap Slam!
            pose(_env(t, 0, .12, .14, .24), (4, 8, -2, 1.5, -.3),
                 (-8.4, 2.2, -6.8), (8.2, 2.0, -6.8), (12, -26, -24), (-6, 6, 0))
            pose(_env(t, .14, .24, .42, .82), (18, -4, 2, 2.1, .3),
                 (-.6, 2.6, -9.8), (.6, 2.6, -9.8), (24, 12, 16), (-12, 0, 2), (18, 0, -18))
            if key == 'guard':
                pose(_env(t, .35, .50, .70, 1), (21, 8, -3, 2.8, -.6),
                     (-2, 4, -8), (-2.3, 1, -7.8), (12, -26, -15))

    elif key in ('r', 'cancel'):
        end = .5 if witch else .35
        cancel = key == 'cancel'
        pose(_env(t, 0, end*.6, end*.62, end), (-11, 8, -5, .75, -.45),
             (-5.4, -6, -5.4) if witch else (-2.8, -4.5, -7.8),
             (6.7, -5.15, -4.75) if witch else (3.2, -3, -8),
             (-28, -4, -6), (-18, -7, 8))
        if cancel:
            pose(_env(t, end*.6, end, end+.08, duration), (-10, -12, 7, 2.32, .88),
                 (-5.2, 5, -6.15), (-1.4, 3, -6.4), (17, -3, -15), (9, 7, -5))
        else:
            for i in range(4):
                beat = end + i*(1 if witch else .75)
                strength = _env(t, beat-.17, beat, beat+.06, beat+.62)
                if witch:
                    pose(strength, (16, -10, 5, 2.21 if not i else 1.3, .76),
                         (-1.5, 2.5, -9.4), (4.25, 1.5-1.25*i, -6.3), (52, -15, -8),
                         (-13, 10, -6))
                elif i < 2:
                    support = max(support, _env(t, beat-.13, beat, beat+.11, beat+.53))
                    pose(strength, (14, 0, -1, 1.74, -.6), (3.3, 6.4, -7.4),
                         (-4, 2.8, -6.7), (14, 3, 6), (6, 0, -3))
                else:
                    pose(strength, (5, 10, 3, 1, .5), (-4, 3.8, -7.8),
                         (3, -3.2, -8.7), (6, -20, -13), (-9, -10, 4))
    elif key == 'passive':
        pose(_env(u, 0, .32, .45, .9), (5, -18, 5, 1, .66), (-2.4, 1.7, -8),
             (2.3, 1.6, -8.2), (24, -5, 6), (7, -12, 5))
        pose(_env(u, .45, .6, .68, 1), l=(-1.35, 4, -7), face=(15, -9, 6), wrist=(5, -20, 17))
    elif key == 'hurt':
        pose(_env(t, 0, .08, .11, .51), (-11, -16 if witch else 18, -8, 2, -.82),
             (-6, 6, -1), (3, 2, -7), (27, -25, -18), (-6, 10, -3))
    elif key == 'stun':
        pose(1, (18+4*wave, -7*wave, 7*wave, 1.98+breath, -.73*wave),
             (-3.6, 6.6, -4.8), (3, 7, -4.4), (19+4*wave, 3, -9),
             (9-6*wave, 12*cos(TAU*u), 7*wave))
    elif key == 'recall':
        pose(_env(u, 0, .28, .44, .7), (19, 2, 3, 2.1, 0), (-1.6, 2.4, -8.7),
             (-1.2, 2.6, -8.45), (36, -18, 4), (11, 3, -2), (15, 0, -69))
        levitate = _env(u, .57, .81, .84, 1)
        pose(levitate, (-3, 6, -2, 1, 0), (-6, -3.6, -6.2), (7, -2, -5),
             (-27, -6, -8), (-16, -5, 4))
    elif fall:
        f = u if key == 'death' else 1-u
        sink = _rise(f, .11, .73)
        pose(_rise(f, 0, .2), (26, 0, 3, 3.5, 0), (-3, 5, -5.3),
             (-2.6, 4, -6.7), (15, 12, -8), (13, 3, -3))
        pose(_rise(f, .24, .75), (77, 0, 0, 4.44, 0),
             (2.4, 5, -6.3), (-2.45, 2, -6.4), face=(-19, 7, -3))

    pitch, turn, lean, bend, shift = state['body']
    hips = (shift, -12+bend-4.6*levitate, 0)
    chest = _add(hips, (0, -2, 0))
    body = _rot((pitch, turn, lean))
    posemap = {'hips': [0, 0, 0, shift, hips[1]+12, 0], 'chest': [pitch, turn, lean],
               'head': list(state['face'])}
    hands = {}
    staff = _rot(state['staff'])
    for j, side in enumerate(('right', 'left')):
        sign = 2*j-1
        arm = side+'_arm'
        fore = side+'_forearm'
        hand = side+'_hand'
        anchor = bones[arm]['offset']
        desired = state[side[0]]
        if j and support:
            hold = _add(prop, _vec(staff, (0, -5.27 if witch else -4.22, 0)))
            desired = _mix(desired, _add(_vec(_transpose(body), _add(hold, chest, -1)), anchor, -1), support)
        if not j and not witch and not fall:
            # The lower ferrule may touch the floor, never sink into it.
            y = chest[1]+_vec(body, _add(anchor, desired))[1]+12.4*staff[1][1]
            if y > -.82:
                desired = _add(desired, _vec(_transpose(body), (0, -y-.82, 0)))
        lengths = (bones[fore]['offset'][1], bones[hand]['offset'][1])
        upper, lower = _joint(desired, (1.25*sign, .89, .21) if j else (-.96, 1.3, .5), lengths)
        if not j and not witch and (key == 'idle' or support):
            # Solve the hand back from the planted ferrule instead of allowing
            # its endpoint to drift as the merchant shifts weight or bows.
            foot = (-7.86, -.05, -5.06) if key == 'idle' else (-2.78, -.05, -5.25)
            grip = _add(foot, _vec(staff, (0, -12.4, 0)))
            wanted = _add(_vec(_transpose(body), _add(grip, chest, -1)), anchor, -1)
            prior = desired
            for _ in range(3):
                axis = _transpose(lower)[1]
                front = _unit(_cross((1, 0, 0), axis))
                wrist = _add(_add(wanted, axis, -.908), front, -.06348)
                desired = _mix(prior, wrist, 1 if key == 'idle' else support)
                upper, lower = _joint(desired, (-.96, 1.3, .5), lengths)
        if j and support:
            desired = _add(desired, _vec(lower, (0, -.92*support, 0)))
            upper, lower = _joint(desired, (1.25, .89, .21), lengths)
        for joint, matrix in ((arm, upper), (fore, lower)):
            # Distribute roll along the sleeve, avoiding a twisted cuff.
            axis = _transpose(matrix)[1]
            front = _unit(_cross((1, 0, 0), axis))
            frame = _transpose((_cross(axis, front), axis, front))
            if joint == arm:
                # Rotation-minimizing swing from the hanging arm remains well
                # defined as an overhand elbow travels across the X axis.
                if j:
                    x, y, z = axis
                    d = max(.01, 1+y)
                    frame = _transpose(((1-x*x/d, -x, -x*z/d), axis, (-x*z/d, -z, 1-z*z/d)))
                upper = frame
                posemap[arm] = _angles(frame)
            else:
                lower = frame
                posemap[fore] = _angles(_mul(_transpose(upper), lower))
        posemap[hand] = list(state['wrist']) if j else [4, 0, 0]
        elbow = _add(anchor, _vec(upper, (0, lengths[0], 0)))
        grip = _add(elbow, _vec(lower, (0, lengths[1], 0)))
        hands[side] = _add(chest, _vec(body, grip))
        if not j:
            hand_frame = _mul(_mul(body, lower), _rot(posemap[hand]))
            prop = _add(hands['right'], _vec(hand_frame, (0, 1.035 if witch else .91, 0)))
        foot = (sign*(2.62+spread), -2.015-lift[j]-5*levitate, travel[j]+sign*.53)
        hip = _add(hips, (sign*1.9, 0, 0))
        if fall:
            foot = _mix(foot, (sign*2.78, -3.38, 6.5), _rise(f, .05, .52))
        thigh, shin = _joint(_add(foot, hip, -1), (0, 0, -1), (6, 4))
        flip = ((-1, 0, 0), (0, 1, 0), (0, 0, -1))
        thigh, shin = _mul(thigh, flip), _mul(shin, flip)
        posemap[side+'_leg'] = _angles(thigh)
        posemap[side+'_shin'] = _angles(_mul(_transpose(thigh), shin))
        posemap[side+'_foot'] = _angles(_mul(_transpose(shin), _rot((sink*62+lift[j]*14, -sign*6, 0))))
    if witch:
        for j, side in enumerate(('right', 'left')):
            posemap['ornament_'+side] = [-pitch*.65+5+abs(swing)*10+6*swing*(1-2*j), 0, 3*swing]
        posemap['brim'] = [-state['face'][0]*.24+3*swing+sink*24, 2*breath, -lean*.6+2*swing, 0, 3.3*sink, -1.2*sink]
        posemap['flask'] = [2*swing, -turn*.2, 3*breath]
    else:
        posemap['medicine_case'] = [2*swing, -turn*.14, 2*breath]
    if fall:
        k = _rise(f, .215, .57)
        prop = _mix(prop, (-15, -3.27 if witch else -1.76, 1), k)
        staff = _rot(_mix(state['staff'], (90, 0, 0), k))
        px, py, pz = prop
        px += (-15-px)*_rise(f, .215, .398)
        prop = (px, min(py, -.5-(9.7 if witch else 12.4)*staff[1][1]), pz)
        if not witch:
            posemap['crown'] = [0, 0, -15*k, 0, -3*k, 1.2*k]
    local = _transpose(hand_frame)
    posemap['weapon'] = _angles(_mul(local, staff))+list(_vec(local, _add(prop, hands['right'], -1)))
    if not witch:
        posemap['balance'] = [0, 0, swing*7+breath*9-lean*.46]
        for label in ('outer', 'inner'):
            posemap['pan_'+label] = [-state['staff'][0]*.54+11*swing, 0, -4*swing-lean*.46]
    return posemap, _add(prop, _vec(staff, (0, -11.8, 0))), hands['left']


def sample(hero, key, t, duration, bones):
    witch = hero == 'witch'
    if key in ('idle', 'ready', 'inspect', 'walk', 'move', 'sprint', 'strafe', 'stun') and t >= duration:
        t = 0
    p, tip, palm = _actor(witch, key, t, duration, bones)
    p.update((k, HIDE[:]) for k in bones if k.startswith('fx_'))

    def fx(name, pos, scale=1, angles=(0, 0, 0)):
        if isinstance(scale, (float, int)):
            scale = (scale,)*3
        if max(scale) > .001:
            p['fx_'+name] = [*angles, *pos, *[max(.001, s) for s in scale]]

    def spark(i, pos, size=1, tilt=0):
        fx(f'spark{i}', pos, size, (0, tilt*2, tilt))

    def ring(i, pos, k, tilt=0, spin=0):
        fx(f'loop{i}', pos, k, (tilt, spin, 0))

    def socket(hand, angle):
        return _add(hand, _vec(_rot(angle), (0, -2.27, 0)))

    def anchor(at):
        actor, cap, hand = _actor(witch, key, at, duration, bones)
        return cap, socket(hand, actor['left_hand'])

    def shower(center, phase, tone, count=3, up=6):
        if 0 <= phase <= 1:
            for i in range(count):
                a = TAU*(i/count+.21*phase)
                spark((3*i+tone)%9, _add(center, (6*phase*cos(a), -up*4*phase*(1-phase), 5*phase*sin(a))),
                      1.08*(1-phase**2), phase*132)

    tilt = list(p['left_hand'])
    vial = socket(palm, tilt)
    f = (1-t/duration) if key == 'revive' else t/duration
    if key in ('death', 'revive'):
        k = _rise(f, .215, .365)
        vial = _mix(vial, (7, -1.7, -7), k)
        tilt[2] += 87*k
        fx('vial0' if witch else 'emerald', vial, 1-_rise(f, .34, .37), tilt)
        for j in range(3):
            shower((6, -1.3, -7), (f-.357-.025*j)/.24, j, up=5+j)
        return p

    # Bottle fly-out uses the exact same glass mesh as the held pose.
    toss = (witch and key in ('q', 'w', 'e', 'ice', 'rose', 'double')) or (not witch and key in ('w', 'rescue'))
    if toss:
        second = key == 'double' and t >= .8
        release = (1.1 if second else .25 if key in ('w', 'e') else .35) if witch else .3
        flight = (.375 if key in ('w', 'ice', 'rescue') else .48 if key in ('e', 'rose') else .425 if witch else .45)
        part = (t-release)/flight
        tone = (1 if key in ('w', 'ice') else 2 if key in ('e', 'rose') else 0) if witch else 0
        size = 1
        if not witch:
            size = _rise(t, .1, .2)
            spark(2, vial, _env(t, 0, .115, .15, .235)*1.35)
        elif second:
            size = _rise(t, .8, .93)
        if part >= 0:
            _, start = anchor(release)
            dest = (-2 if second else 1, -2.2, -32 if key != 'rescue' else -27)
            if part < 1:
                vial = _mix(start, dest, part)
                height = 4.9 if key in ('ice', 'rescue') else 8.95
                vial = _add(vial, (2.3*sin(pi*part), -height*4*part*(1-part), 0))
                tilt = [12+345*part, 28*part, -8+83*part]
                for j in range(3):
                    spark(j*3+tone, _add(vial, (.64*j, .31*j, 2.4+j)), (.65-.15*j)*_rise(part, 0, .12))
            else:
                size = _rise(part, 1.08, 1.49) if witch and (key != 'double' or second) else 0
                shower(dest, (part-1)*1.45, tone, up=8)
                ring(0 if tone == 2 else 1, dest, _env(part, 1, 1.23, 1.36, 1.63)*1.25)
                if key == 'w':
                    for i in range(3):
                        k = (t-.78-i*.045)/.27
                        if 0 < k < 1:
                            spark(3*i, _add(_mix(dest, vial, k), (0, -6*sin(k*pi), 0)), sin(pi*k))
        fx('vial'+str(tone), vial, size, tilt)
    elif witch:
        color = 0
        size = 1
        if key in ('e', 'mix'):
            dt = t%.8 if key == 'mix' else t
            color = (int(t/.8)+int(dt >= .05))%3
            arc = max(0, min((dt-.05)/.3, 1))
            if 0 < arc < 1:
                vial = _add(vial, (1.4*sin(pi*arc), -6.65*sin(pi*arc), 0))
                tilt = [tilt[0], tilt[1]+180*sin(pi*arc), tilt[2]+360*arc]
            shower(vial, (dt-.05)/.27, color, up=2.7)
        elif key == 'w':
            size = 1-_env(t, .01, .14, .45, .725)
        elif key == 'recall':
            color = 2
        elif key == 'passive':
            size += .21*_env(t, .52, .64, .7, 1)
        elif key == 'inspect':
            shower(vial, (f-.48)/.2, 0, up=4.5)
        fx(f'vial{color}', vial, size, tilt)
    elif key in ('idle', 'inspect', 'passive', 'ready'):
        fx('emerald', vial, 1, (0, t*360/duration, tilt[2]))
    if key in STRIKE:
        launch = STRIKE[key]
        dt = (t-launch)/.375
        if 0 <= dt < 1:
            origin, _ = anchor(launch)
            target = (0, -17 if key != 'critical' else -11, -37)
            pos = _mix(origin, target, dt)
            size = (1.55 if key == 'critical' else 1)* (1-_rise(dt, .7, 1))
            fx('shot', pos, size, (90, dt*360, 40*dt))
            if key == 'critical':
                ring(0, pos, .61*size, 90, dt*230)
            for i in range(3):
                spark(i*3+(2 if witch else 0), _mix(origin, target, max(0, dt-.09*(i+1))),
                      (.82-.17*i)*size)
    elif key == 'w' and witch:
        origin, _ = anchor(.2)
        for i in range(9):
            a = (t-.2-.035*(i//3))/.46
            if 0 < a < 1:
                side = i/4-1
                end = (13*side, -11, -28+abs(side)*3)
                loc = _add(_mix(origin, end, a), (0, -6*sin(pi*a), 0))
                spark(i, loc, sin(pi*a)*(.64 if i%3 != 2 else 1.22), -54*side)
        for j in (0, 1):
            ring(j, (12*j-6, -12, -27), .65*_env(t, .56, .675, .72, .93), 14, 88*t)
    elif key == 'passive':
        for i in range(3 if witch else 6):
            a = (t-.13-i*.036)/.52
            if 0 < a < 1:
                pos = _mix(tip if witch else vial, vial if witch else (0, -18, -5), a)
                spark(3*i if witch else i, _add(pos, (0, -5*sin(pi*a), -4*sin(pi*a))), sin(a*pi))
        if not witch:
            ring(1, vial, .4*_env(t, .125, .36, .54, .81), 60, 150*t)
    elif key == 'q' and not witch:
        origin, _ = anchor(.2)
        for i in range(3):
            a = (t-.2-.042*i)/.42
            if 0 <= a < 1:
                pos = _mix(origin, (origin[0], origin[1], -41), a)
                if i == 0:
                    ring(1, pos, .68*(1-_rise(a, .84, 1)), 90, a*180)
                spark(i*3+2, pos, 1.6*(1-.24*i)*(1-_rise(a, .84, 1)), a*270)
    elif key in ('e', 'guard') and not witch:
        for i in range(9):
            a = (t-.2)/.32
            if 0 <= a < 1:
                theta = radians(10*i-40)
                spark(i, ((8+16*a)*sin(theta), -13+4*a, -(11+15*a)*cos(theta)), sin(pi*a), -i*10)
        k = _env(t, .24, .44, .68, .99)
        if key == 'guard':
            fx('guard_a', (0, -17, -13), 1.38*k, (-7, 0, 0))
        else:
            for name, sign in (('guard_a', -1), ('guard_b', 1)):
                fx(name, (sign*(9+5*k), -15, -12), k, (0, -23*sign, 9*sign))
    elif key in ('r', 'cancel', 'recall'):
        recall = key == 'recall'
        zone = (1, -.55, -20 if not recall else -12)
        if witch:
            k = _env(t, .1, .36, 3.8, 4.32) if key == 'r' else _env(t, .17, .34, .38, .6)
            if recall:
                k = _env(f, .09, .29, .62, .77)
            fx('cauldron', _add(zone, (0, 0 if recall else -12*(1-_rise(t, .31, .5)), 0)),
               k, (0, 13*sin(t*TAU), 0))
        if recall:
            for i in (0, 1):
                ring(i, (0, -1-(i+1)*8*_rise(f, .49, .83), 0), 2*_env(f, .04, .22, .78, .97), 0, 240*t)
            for i in range(9):
                a = t*3+i*TAU/9
                spark(i, (10*cos(a), -2-(t*18+i*5)%30, 10*sin(a)), _env(f, .26, .45, .8, .94))
        elif key == 'r':
            for n in range(4):
                phase = (t-(.5+n if witch else .35+.75*n))/(.82 if witch else .7)
                if 0 <= phase <= 1:
                    r = _env(phase, 0, .23, .67, 1)
                    if witch:
                        for i in (0, 1):
                            origin = _add(zone, (i*5-2.5, -6, 0))
                            shower(origin, phase, 2 if i else 0, up=10.2)
                            ring(1-i, _add(origin, (0, -5*phase, 0)), r*.85, 8-16*i, t*90)
                    else:
                        heal = n >= 2
                        ring(0 if heal else 1, zone, r*1.96, 0, 110*t)
                        for i in range(9):
                            angle = i*TAU/9+phase
                            height = (phase if heal else 1-phase)*13
                            pos = _add(zone, (8.75*cos(angle), -height, 8.75*sin(angle)))
                            spark(i, pos, r*(1.46 if i%3 == (0 if heal else 2) else .49))
    return p
