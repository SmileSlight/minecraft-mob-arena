"""The hollow puppet and the rift stalker. Model pixels, 40 fps, review only.

The arena's real ranges belong to compose.DATA. World translation and effects
here are compressed for the orbit camera. The release markers, finger sockets,
and the departure pose of the shadow are all derived from the same rig.
"""
from math import sin, cos, pi, sqrt, radians
from motions.archery import add, sub, mul, mix, rot, compose, apply, angles, chain, ramp, window
from weapons import _bone, _block, _taper

TAU = 2*pi
SIDES = ((-1, 'right'), (1, 'left'))
HIDE = (0, 0, 0, 0, 0, 0, .001, .001, .001)
O = (0, 0, 0)
GLOW, BARK, GOLD = '#fff3aa', '#dacbad', '#ff7522'
PRISM, INK, LILAC = '#bc57f2', '#34204d', '#fad0ff'


def clips(hero):
    wood = hero == 'creaking'
    out = []

    def clip(key, name, group, frames, cue, skill='', marks=(), loop=False, variant=''):
        entry = dict(id=key, name=name, group=group, duration=frames/40,
                     contact=marks[0][0]/40 if marks else -1, cue=cue, skill=skill,
                     marks=sorted((i/40, label) for i, label in marks), loop=loop)
        if variant:
            entry['skillId'] = variant
        out.append(entry)

    if wood:
        clip('idle', '枯木伫立', '待机', 144, '先看颈木的两次错齿，再看指节如何延迟收紧。', loop=True)
        clip('move', '折膝追行', '移动', 38, '常速。右脚重踏，左腿甩开补步，肩架反向别动。', loop=True)
        clip('attack', '枯枝钩爪', '普攻', 30, '右肩先提，三根钩指斜抓后停顿回扣。', 'attack',
             [(9,'钩爪掠过'),(5,'抬肩'),(14,'顿住')])
        clip('q', '盲区盘根', '技能', 43, '右爪扎进地面，地根沿直线前刺并在末端合拢。', 'q',
             [(10,'扎根'),(15,'根尖出土'),(22,'合拢')])
        clip('w', '树脂坚壳', '技能', 48, '深蹲将嘎枝之心埋入树根锚点，随后双侧树皮咔嗒合壳护住心木。', 'w',
             [(6,'埋种心木'),(14,'合壳护心'),(33,'卸力')])
        clip('e', '折枝突围', '技能', 40, '肩肘折叠作低姿突进，掠地十六帧后重新撑开身架。', 'e',
             [(6,'折身'),(14,'掠地'),(22,'震开')])
        clip('r', '林间鬼影', '技能', 67, '卡西奥佩娅式视线裁决：头颅诡异错齿骤停，双臂大张亮起三眼凝视爆发。', 'r',
             [(24,'凝视裁决'),(12,'错齿抬臂'),(20,'三眼睁开'),(35,'鬼影收爪')])
        clip('watch', '目光锁死', '待机', 98, '冲到一半骤停。头颅反向盯住视线，右爪保持悬空。', loop=True)
        clip('combat', '双爪伏猎', '待机', 84, '压低肩架，前爪探出试距，后爪绷紧。', loop=True)
        clip('walk', '拖根慢行', '移动', 64, '减速。脚掌向后拖曳，前臂像松脱的吊索。', loop=True)
        clip('sprint', '失控疾追', '移动', 26, '高速。身体大幅前倾，拖臂与高抬膝交替。', loop=True)
        clip('turn', '回首拧身', '移动', 44, '先扭头定位，再换支撑脚转动整副木架。')
        clip('move_attack', '抢步勾击', '普攻', 42, '抢出半步，脚掌卡住后用左爪捞起敌人。', 'attack', [(19,'落脚勾击')])
        clip('attack_alt', '反枝横扫', '普攻', 32, '左肩外翻，手背带钩横扫，右爪反向压住重心。','attack',[(10,'手背横扫')])
        clip('crit', '裂木重劈', '普攻', 40, '双钩高举，大幅沉胯向下砸断。','attack',[(15,'砸击')])
        clip('passive', '树心反噬', '被动', 42, '胸口受击后短暂内陷，反震迸出树刺，暖光重新充盈。','passive',[(5,'反震'),(14,'回涌')])
        clip('root_bind', '盘根 · 背身禁锢', '技能', 64, '背身命中的分支。钩根合围后保持一秒，再分节退回。','q',[(10,'刺出'),(17,'成笼'),(57,'松根')])
        clip('shell', '坚壳守势', '技能', 100, '心木坚壳持续两秒半，木甲遮护胸口，头部仍在索敌。','w',loop=True)
        clip('cancel', '梦魇 · 打断', '技能', 38, '抬臂途中失力，一侧肩架先折落，震波未成形。','r',[(15,'被打断')])
        clip('hurt', '木屑飞散', '受击', 25, '右肩受创后扭身，断屑沿冲击方向散落。')
        clip('stun', '吊线断开', '受击', 72, '头颅垂下，腕节与颈部反相摆动。', loop=True)
        clip('death', '朽木崩解', '生死', 65, '先折膝再塌胸，脱榫的手臂与头颅分别弹落。',marks=[(32,'崩落')])
        clip('revive', '根须归榫', '生死', 70, '手臂拖拽残木，身架由下至上逐节归榫。',marks=[(41,'立起')])
        clip('recall', '归于苍园', '回城', 144, '脚下盘根，分叉嫩枝向上长成枝笼，心木熄光后整身沉入林地。',marks=[(119,'归林')])
    else:
        clip('idle', '侧身静候', '待机', 136, '从肩线看极轻的呼吸。指尖散落紫尘，长衣随后摆动。',loop=True)
        clip('move', '无声阔步', '移动', 36, '常速。跨步轻而长，两侧衣摆随膝盖依次分开。', loop=True)
        clip('attack', '虚空长臂', '普攻', 24, '收肘绷肩，双臂错层交斩，指尖留下一道锐痕。','attack',[(6,'交斩'),(10,'抽刃')])
        clip('q', '虚空背刺', '技能', 30, '折身消隐，越到目标背后压低刺入，沿交叉切口收手。','q',
             [(3,'背刺'),(2,'闪离'),(9,'拉开切口')],variant='ambush')
        clip('w', '虚空攫岩', '技能', 33, '双掌向内收拢，影砖从地面升至两掌之间，停在胸前。','w',
             [(4,'摄取'),(13,'双掌夹持')],variant='borrow')
        clip('e', '虚空残影隐遁', '技能', 61, '原地定格出完整假身。真身在侧前方化成细雾，一秒后重新显形。','e',
             [(0,'留下假身'),(2,'隐去'),(42,'真身显形')],variant='afterimage')
        clip('r', '终末夜庭禁域', '技能', 52, '长臂交叉蓄势，紫瞳亮起后向外撕开夜庭，界桩从四周落下。','r',
             [(12,'降下夜庭'),(8,'交臂'),(19,'展开')],variant='court')
        clip('combat', '伏身寻隙', '待机', 84, '前手低探，后手贴肩蓄力，紫瞳锁定前方。',loop=True)
        clip('snarl', '裂颚凝视', '待机', 116, '抬头错颚，手指依次张开，紫瞳熄亮后收颚。',loop=True)
        clip('walk', '曳衣缓行', '移动', 60, '减速。步幅收短，肩线舒展，指尖滞后。',loop=True)
        clip('sprint', '夜行突袭', '移动', 26, '高速。身体压低，前后摆臂拉长，衣摆扬起。',loop=True)
        clip('sidestep', '侧闪换架', '移动', 32, '保持正面凝视，先蹬后收，横移一步。')
        clip('move_attack', '停步截击', '普攻', 36, '迈步刹停，重心压向前脚，反手斜切。','attack',[(17,'截击')])
        clip('attack_alt', '反掌挑斩', '普攻', 25, '从左侧腰下向上挑击，抬肩随腕回弹。','attack',[(6,'挑击')])
        clip('crit', '裂隙断头剪', '普攻', 34, '两臂大张后错层剪切，紫刃在交点炸裂。','attack',[(10,'剪切')])
        clip('passive', '裂隙凝视', '被动', 36, '双眼点亮，指尖导出裂隙印记，能量逆流回手。','passive',[(8,'刻印')],variant='gaze')
        clip('harvest', '裂隙凝视 · 收割', '被动', 32, '击杀后收拢双臂，两束虚空余烬回到掌心。','passive',[(17,'回收')],variant='rift_return')
        clip('frenzy_step', '夜庭折影', '技能', 23, '夜庭内更快的背刺，从另一侧闪至背后，单臂反切后准备再闪。','q',[(2,'折影'),(5,'反切')],variant='frenzy_step')
        clip('carry', '影砖待掷', '技能', 76, '保持双手贴住砖的两侧，肩肘缓慢蓄力。','w',loop=True,variant='borrow')
        clip('hurl', '裂影飞岩', '技能', 37, '先向头顶引砖，再双手下压掷出。松手后砖沿离手方向独立飞行。','w',[(8,'松手'),(5,'高举'),(24,'命中')],variant='hurl')
        clip('break_wall', '攫岩 · 拆墙强化', '技能', 46, '临时掩体分裂成石片，在双掌之间包住影砖。','w',[(4,'拆墙'),(17,'成砖')],variant='borrow')
        clip('return_image', '折影归位', '技能', 30, '接隐遁末帧。真身返回假身的位置，落地张臂触发凝视。','e',[(0,'归位'),(2,'落稳'),(7,'刻印')],variant='return_image')
        clip('hurt', '卸力侧退', '受击', 22, '侧肩承受冲击，右臂向后卸力。')
        clip('stun', '失焦悬垂', '受击', 72, '脊背折弯，手臂无力，头部缓慢失衡。',loop=True)
        clip('death', '虚空离散', '生死', 68, '双手托住头侧仰天长啸，身形抽成紫线消散。',marks=[(40,'解体')])
        clip('revive', '星尘聚身', '生死', 64, '从死亡的空位开始，紫尘聚拢，先落脚再抬起头。',marks=[(24,'落地')])
        clip('recall', '折叠夜门', '回城', 144, '双掌分开一扇夜门，长衣浮起，躯体穿过门心后闭合。',marks=[(121,'入门')])
    return out

def _stretch(bones, name, factor):
    for part in bones[name]['boxes']:
        for v in part['v']:
            v[1] *= factor
    for rec in bones.values():
        if rec['parent'] == name:
            rec['offset'][1] *= factor


def _fk(bones, pose, keys):
    """Resolve a branch in model coordinates relative to the ground point."""
    p, m = O, rot()
    for name in keys:
        b = bones[name]
        d = pose.get(name, O)
        p = add(p, apply(m, add(b['offset'], d[3:6] or O)))
        m = compose(m, compose(rot(*b['rotation']), rot(*d[:3])))
        if len(d) == 9:
            m = tuple(mul(c, k) for c,k in zip(m, d[6:]))
    return p,m


def _shadow(bones):
    # Freeze the departure silhouette in a single transform, including its
    # articulated cloak, so the double cannot follow the live actor's limbs.
    pose = _base(False, bones, _rest(False), 0)
    shadow = _bone(bones,'fx_double','root')
    for name,b in bones.items():
        if name == 'root' or name.startswith('fx_'):
            continue
        chain_keys = [name]
        while bones[chain_keys[0]]['parent'] != 'root':
            chain_keys.insert(0,bones[chain_keys[0]]['parent'])
        origin,m = _fk(bones,pose,chain_keys)
        for part in b['boxes']:
            col = part['c'][0] or '#282440'
            rgb = sum(int(col[i:i+2],16) for i in (1,3,5))
            tint = '#211532' if rgb < 64 else '#40245b' if rgb < 148 else '#8548bd' if rgb < 390 else LILAC
            shadow.append({'v':[list(add(origin,apply(m,v))) for v in part['v']], 'c':[tint]*6})


def _coat(bones):
    # Bake the fixed decorative strips onto two moving tails per side. Keep
    # the lapels fixed to the ribs. No expensive duplicate coat armature.
    for side,key in SIDES:
        top = 'ornament_'+key
        for face,x in [('front',-1),('back',1)]:
            node = 'mantle_'+face+'_'+key
            pivot = (2.85*side, 10.5, x*2.55)
            _bone(bones,node,top,pivot)
            for name,b in list(bones.items()):
                if b['parent'] != top or not name.startswith(('void_coat_', 'void_seam_')) or face not in name:
                    continue
                part = node if b['offset'][1] >= 12.8 else top
                m = rot(*b['rotation'])
                p = sub(b['offset'], pivot) if part == node else b['offset']
                for box in b['boxes']:
                    box['v'] = [list(add(p,apply(m,v))) for v in box['v']]
                    bones[part]['boxes'].append(box)
                del bones[name]


def equip(hero,bones):
    wood = hero == 'creaking'
    if not wood:
        _coat(bones)
        brick = bones.pop('shadow_brick')
        bones['fx_rock'] = brick
        for face in (-1,1):
            for edge in (-1,1):
                _block(brick['boxes'],'#9c83b8',edge*2.3,face*2.32,0,.4,.36,5.05)
            _block(brick['boxes'],'#dda3ff',0,face*2.53,0,1.15,.09,1.15)
        # Arms and legs are selectively lengthened, leaving the palms, jaw,
        # costume width and soles intact. In particular no inverse scale on IK.
        bones['hips']['offset'][1] = -18
        _stretch(bones,'chest',1.17)
        _stretch(bones,'body',1.17)
        jaw = _bone(bones,'mandible','head',(0,-1.18,-2.42))
        part = bones['head']['boxes'].pop()
        for v in part['v']:
            v[1] += 1.18
            v[2] += 2.42
        jaw.append(part)
        _block(jaw,'#381641',0,.36,.35,4.5,.7,2.1)
        _block(jaw,'#b044cc',0,.28,-.54,3.9,.28,.4)
    for side,key in SIDES:
        arm = key+'_arm'
        bones[arm]['offset'][0] = side * (5.85 if wood else 5.2)
        if wood:
            # Unpin the three existing knuckles, then tip each with a hook.
            boxes = bones[key+'_hand']['boxes']
            for i,part in enumerate(boxes[1:]):
                pivot = ((.3 + i-1)*side, -.6,-1.1)
                finger = _bone(bones,'twig_'+key+str(i),key+'_hand',pivot)
                part['v'] = [list(sub(v,pivot)) for v in part['v']]
                finger.append(part)
                y = 3.5 if i==1 else 2.7
                _taper(finger,'#b9a27f',(0,y,0),(side*.12,y+.89,-.84),.81,.41)
                _taper(finger,'#fff1c9',(side*.12,y+.89,-.84),(0,y+.71,-1.85),.45,.07)
            del boxes[1:]
            branch = _bone(bones,'thorn_'+key,key+'_forearm',(side*1.3,1.4,.54))
            _taper(branch,'#766555',(0,0,0),(side*1.1,-1.5,.6),1.15,.6)
            _taper(branch,BARK,(side*1.1,-1.5,.6),(side*1.45,-3.5,1),.67,.09)
            if side < 0:
                _taper(branch,BARK,(side*.91,-1.23,.5),(side*2.8,-2.36,.33),.55,.07)
        else:
            for seg,f in [('arm',1.53),('forearm',1.52),('leg',1.6),('shin',1.6)]:
                _stretch(bones,key+'_'+seg,f)
            # Cut away the inside toe of the long shin guard for knee flexion.
            for box in bones[key+'_shin']['boxes']:
                for v in box['v']:
                    if v[1] > 5.9 and v[2] < -1:
                        v[1] -= .36
                        v[2] = max(v[2],-1.67)
    if not wood:
        _shadow(bones)
        _bone(bones,'fx_mark','root')
        mark = bones['fx_mark']['boxes']
        for s in (-1,1):
            _taper(mark,PRISM,(0,-3,0),(s*1.8,.15,0),.22,.7)
            _taper(mark,'#755add',(s*1.8,.15,0),(0,3,0),.7,.14)
            _taper(mark,LILAC,(0,0,0),(0,2*s,0),.58,.1)
        for i in range(6):
            b = _bone(bones,'fx_shard'+str(i),'root')
            _block(b,'#64576b',0,0,0,2.8,2.58,2.9)
            _block(b,PRISM,0,0,-1.46,.57,2.5,.09)
    else:
        core = _bone(bones,'fx_heart','body',(0,4,-3.9))
        for s in (-1,1):
            _taper(core,GOLD,(0,0,0),(0,s*3.3,0),3.15,.12)
            _taper(core,GLOW,(0,0,-.97),(0,s*2.65,-.1),1.96,.08)
            ribs = _bone(bones,'fx_bark'+str(s),'body',(s*3.75,4,-1.9))
            for j in (-1,0,1):
                _taper(ribs,'#876a4b',(0,2.2*j,0),(-s*2.7,1.36*j,-2.34),2.12,1.48)
                _taper(ribs,BARK,(-s*.33,2.22*j,-.95),(-s*2.87,1.26*j,-3.04),1.43,.9)
        eyes = _bone(bones,'fx_eyes','head',(0,-3.85,-3.6))
        for x in (-1,0,1):
            _block(eyes,GOLD,x*1.58,.8 if x else -.79,0,1.44 if x else .9,1.36 if x else 2.7,.38)
            _block(eyes,GLOW,x*1.58,.8 if x else -.79,-.23,.66,1 if x else 2.1,.18)
    for i in range(8):
        b = _bone(bones,'fx_spire'+str(i),'root')
        if wood:
            s = 1 if i%2 else -1
            _taper(b,'#665243',(0,0,0),(s*1.95,-6,.45),2.98,1.75)
            _taper(b,BARK,(s*1.95,-5.8,.45),(s*.75,-10,.2),1.97,.9)
            _taper(b,'#fff3ce',(s*.75,-10,.2),(-s*2.1,-12,-.27),.94,.05)
            _taper(b,'#cda87f',(s*1.68,-5,.3),(s*3.69,-8.45,-.3),1.2,.09)
            _taper(b,GOLD,(.03,-.43,-1.46),(s*1.92,-5.85,-.46),.43,.12)
        else:
            _taper(b,INK,(0,0,0),(0,-7,0),1.75,2.8)
            _taper(b,'#7d3ab1',(0,-7,0),(0,-13,0),2.84,.08)
            _taper(b,LILAC,(0,-2.7,-1.1),(0,-11,-.72),.66,.06)
            _block(b,PRISM,0,-6.69,0,3.17,.36,3.05)
    for i in range(10):
        b = _bone(bones,'fx_bit'+str(i),'root')
        _taper(b, (BARK if wood else '#8d4acd') if i%3 else (GLOW if wood else LILAC),
               (0,-1,0),(0,1,.31),.12,.76)
    for s,key in SIDES:
        b = _bone(bones,'fx_slash_'+key,'root')
        for i in range(8):
            a,beta = -.88+i*.22,-.88+(i+1)*.22
            _taper(b,(GLOW if wood else LILAC) if i>4 else (GOLD if wood else PRISM),
                   (12*sin(a),0,-12*cos(a)), (12*sin(beta),0,-12*cos(beta)),
                   .06+.82*sin(pi*i/8),.06+.82*sin(pi*(i+1)/8))



def _a(pitch, bend=-8, flare=12, turn=0, wrist=0):
    return pitch,bend,flare,turn,wrist


def _pose(drop,lean,twist,bank,right,left,nod=0,look=0,tilt=0,sway=0,drive=0):
    return [drop,lean,twist,bank,nod,look,tilt,*right,*left,sway,drive]


def _rest(wood):
    if wood:
        return _pose(.68,8,8,5,_a(-9,-13,15,7,15),_a(10,-26,22,5,-5),-6,-6,-11,.32)
    return _pose(.44,4,-11,2,_a(3,-13,9,6,-4),_a(-6,-10,8,2,6),-3,10,-3,.2)


def _blend(a,b,u):
    return [x+(y-x)*u for x,y in zip(a,b)]


def _track(t,*frames):
    v = frames[0][1]
    for (a,w),(b,x) in zip(frames,frames[1:]):
        if t <= b:
            return _blend(w,x,ramp(t,a,b))
        v = x
    return list(v)


def _fx(p,key,offset=O,rotation=O,scale=1):
    if isinstance(scale,(float,int)):
        scale = (scale,)*3
    p['fx_'+key] = [*rotation,*offset,*(max(.001,x) for x in scale)]


def _base(wood,bones,v,f,feet=None,curl=0,wind=0):
    # Hip line stays level in stance. The ankle targets are independent
    # of weight transfer: the support foot never follows a reaching hand.
    out = {key:list(HIDE) for key in bones if key.startswith('fx_')}
    d,lean,yaw,roll,nod,look,tilt = v[:7]
    x,z = v[-2:]
    a,b = (6,4) if wood else (9.6,6.4)
    goals = feet or [(s*1.24,0,s*(1.33 if wood else 2.06)) for s in (-1,1)]
    vertical = [sqrt(max(.01,(a+b-.045)**2-(gx-x)**2-(gz-z)**2))+up for gx,up,gz in goals]
    d = max(d,a+b-min(vertical))
    out['hips'] = [0,0,0,x,d,z]
    out['chest'] = [lean,yaw,roll]
    out['head'] = [nod,look,tilt]
    for i,(s,key) in enumerate(SIDES):
        gx,up,gz = goals[i]
        chain(out, [key+'_'+n for n in ('leg','shin','foot')], (a,b),
              (gx-x,a+b-d-up,gz-z), (s*.15,0,-1),rot(0,-s*8,0),True)
        pitch,elbow,flare,turn,wrist = v[7+i*5:12+i*5]
        out[key+'_arm'] = [pitch,-s*turn,-s*flare]
        out[key+'_forearm'] = [elbow,0,0]
        out[key+'_hand'] = [wrist,0,0]
        if wood:
            out['thorn_'+key] = [0,s*(7+18*curl),s*7*curl]
            for j in range(3):
                out['twig_'+key+str(j)] = [-curl*(28+8*j),0,s*(1-j)*(6+7*curl)]
        else:
            for j in range(4):
                out['void_finger_'+key+'_'+str(j)] = [curl*(21+j*5),0,s*(j-1.5)*(3+4*curl)]
            out['mantle_front_'+key] = [min(-4,out[key+'_leg'][0]-lean-8)+.12*wind,
                                         -.33*yaw,-s*6]
            out['mantle_back_'+key] = [max(7,out[key+'_leg'][0]-lean+8)+.56*wind,
                                        -.26*yaw,-s*(8+.17*wind)]
    return out


def _stride(wood,mode,u):
    slow,run=mode=='walk',mode=='sprint'
    phase = u*TAU
    reach = (2.44 if slow else 4.76 if run else 3.68) * (1 if wood else 1.36)
    lift = (1.72 if slow else 4.1 if run else 2.8)
    gain = .52 if slow else 1.45 if run else 1.
    legs=[]
    for i,(s,key) in enumerate(SIDES):
        x=(u+.5*i)%1
        lock = .58 if slow else .48 if run else .52
        # Flat heel contact, travelling across the stance at constant speed,
        # then a curved swing with early toe clearance and late extension.
        v = max(0,(x-lock)/(1-lock))
        z = (2*x/lock-1 if x<=lock else cos(pi*v))*reach
        h = lift*sin(pi*v)*(1+.36*sin(TAU*v))
        if wood:
            h *= (1.24 if i==0 else .71)
            z += .45*sin(TAU*v)**3
        legs.append((s*(1.2+(.9 if wood else .26)*sin(pi*v)),h,z))
    p = cos(phase-.24)
    if wood:
        # Separate elbow and shoulder catches, two-frame stalls in the head.
        k = window(u,.11,.17,.38,.43)-window(u,.61,.67,.86,.92)
        swing = gain*(p*22+9*k)
        v = _pose(1.14+gain*(.82+.56*cos(2*phase)),14+gain*7-2*k,
                  6+gain*11*p,6*k,_a(1+swing,-29+12*k,16,4,-12*k),
                  _a(6-swing,-34-22*k,25,8,16*k),-10-gain*7,-6-9*k,9*k-7,
                  -.79*sin(phase))
    else:
        swing = gain*32*p
        v = _pose(.66+gain*(.94+.74*cos(2*phase)),4+gain*(12 if run else 7),-4+gain*11*p,
                  1+gain*3*sin(phase),_a(3+swing,-18-16*gain+7*p,12,6,7*p),
                  _a(3-swing,-18-16*gain-7*p,13,6,-7*p),-3-gain*6,5-gain*9*p,0,-.56*sin(phase))
    return v,legs


def _bits(p,u,wood,at,style='burst'):
    if not 0 < u < 1:
        return
    for i in range(10):
        theta=i*2.4
        v=ramp(u,(i%3)*.05,.84+(i%4)*.05)
        radius=3+(i*7%11)
        if style=='burst':
            point=(radius*cos(theta)*v,(i%4-1.5)*4*v-6*sin(v*pi),radius*sin(theta)*v)
        elif style=='flee':
            point=(radius*cos(theta)*.7,-2-24*v,radius*sin(theta)*.75)
        else:
            point=(radius*cos(theta)*(1-v),-4*(1-v)-5*sin(v*pi),radius*sin(theta)*(1-v))
        width=(1.42 if wood else 1)*sin(pi*v)**.56
        _fx(p,'bit'+str(i),add(at,point),(v*150,i*29,v*220+i*40),width)


def _slash(p,s,u,y=-19,z=-3,angle=25,power=1):
    if 0 < u < 1:
        q=sin(pi*u)**.72
        _fx(p,'slash_'+('right' if s<0 else 'left'),(s*1.1,y,z),
            (0,s*(48-87*u),s*angle),(power,q**1.5,power*(.8+.25*u)))


def _field(p,wood,u,radius):
    for i in range(8):
        v=(u-(i%3)*.045)/.89
        if not 0 < v < 1:
            continue
        a=i*pi/4+pi/8
        r=radius*(.4+.6*ramp(v,0,.38))
        sz=window(v,0,.31,.62,1)
        _fx(p,'spire'+str(i),(r*cos(a),0,r*sin(a)),(0,90-i*45,0),
            (.92*sz,sz*(.88+.11*(i%3)),sz))



def _tree(key,f,n,bones):
    u=f/n
    phase=TAU*u
    idle=_rest(True)
    v=list(idle)
    ready=_pose(1.66,16,-17,4,_a(-39,-51,19,14,-16),_a(16,-36,18,8,-7),-12,18,-9)
    folded=_pose(3.7,34,7,5,_a(-24,-46,13,12),_a(29,-54,24,7),-23,4,9)
    high=_pose(1.05,-12,-5,1,_a(-30,-34,130,0,-21),_a(-37,-13,139,0,-25),-15,5,9)
    gaze=heat=shell=curl=0
    travel=O
    feet=None
    if key=='idle':
        a=window(f,32,34,48,50)
        b=window(f,49,51,78,83)
        c=window(f,106,108,118,122)
        v[6] += 22*a+12*b-12*c
        v[5] -= 11*a+5*b+7*c
        v[4] -= 5*c
        v[7] -= 6*window(f,37,39,58,61)
        v[16] += 14*window(f,54,56,69,72)
        curl=.72*window(f,42,54,78,93)
        gaze=.45*a
    elif key in ('move','walk','sprint'):
        v,feet=_stride(True,key,u)
        curl=.35+.22*cos(2*phase)
    elif key=='combat':
        v=list(ready)
        v[0]+=.25*sin(phase)
        v[11]-=15*window(f,20,23,33,42)
        v[4]+=11*window(f,54,56,64,67)
        curl=.62+.3*cos(phase)
    elif key=='watch':
        v=_pose(1.33,19,-25,-9,_a(32,-14,29,18),_a(-47,-37,29,12,26),-7,26,17)
        jerk=window(f,19,21,59,61)
        v[6]-=jerk*31
        v[5]+=jerk*22
        v[16]-=12*window(f,65,66,89,90)
        gaze=jerk*.76
    elif key=='turn':
        wind=_pose(1.19,6,39,-8,_a(14,-14,23),_a(-11,-47,26),-9,21,8)
        v=_track(f,(0,idle),(4,_pose(.7,8,8,5,_a(-9,-13,15),_a(10,-26,22),-7,40,1)),
                 (8,wind),(18,wind),(27,ready),(n,idle))
        side=window(f,4,11,27,38)
        feet=[(-1.24,0,-1.33),(1.24+1.6*side,2*sin(pi*side),1.33-4*side)]
    elif key in ('attack','attack_alt','move_attack','crit'):
        double=key=='crit'
        reverse=key in ('attack_alt','move_attack')
        strike={'attack':9,'attack_alt':10,'move_attack':19,'crit':15}[key]
        pull=_pose(1.64,4,-34,9,_a(-57,-49,41,47),_a(-19,-36,19),-4,32,-4,-.58,.69)
        hit=_pose(2.28,22,23,-7,_a(-98,-9,18,-12,8),_a(25,-26,18),-18,-20,6,.55,-1.56)
        end=_pose(2.48,19,37,-5,_a(-81,-25,7,-13),_a(28,-35,25),-14,-31,13,.9,-1.13)
        if reverse:
            pull=_pose(2.58,18,35,-9,_a(-27,-50,17),_a(1,-31,42,8),-11,-34,9,.58)
            hit=_pose(1.65,10,-24,7,_a(29,-27,21),_a(-82,-13,21,-18),-8,28,-13,-.74,-1.33)
            end=_pose(1.2,5,-33,8,_a(34,-13,17),_a(-98,-28,17,-16),-1,32,-1,-.8,-.7)
        if double:
            pull=_pose(.54,-13,-7,0,_a(-136,-25,8,24),_a(-128,-37,8,24),12,6,0,0,.9)
            hit=_pose(3.1,28,4,2,_a(-73,-11,11,0,10),_a(-80,-11,14,0,9),-27,-5,0,0,-1.67)
            end=folded
        v=_track(f,(0,idle),(strike-6,pull),(strike-4,pull),(strike,hit),
                 (strike+4,end),(strike+7,end),(n-4,idle))
        if key=='move_attack' and f<12:
            moving,legs=_stride(True,'move',f/38)
            w=1-ramp(f,6,12)
            v=_blend(v,moving,w)
            feet=[mix((s*1.24,0,s*1.33),g,w) for (s,_),g in zip(SIDES,legs)]
        curl=window(f,strike-2,strike+4,strike+7,n)
    elif key in ('q','root_bind'):
        start=_pose(1.33,1,-21,11,_a(-104,-66,26,18),_a(10,-38,14),5,22,-4,.33,1.1)
        bury=_pose(3.29,49,0,-7,_a(-57,3,2,-3,11),_a(36,-20,28),-29,4,8,-.51,-.74)
        rip=_pose(2.25,29,9,-9,_a(-86,-19,17,1),_a(23,-13,26),-24,-5,8,-.31,-1)
        v=_track(f,(0,idle),(6,start),(10,bury),(12,bury),(17,rip),(22,rip),(33,ready),(n,idle))
        curl=window(f,13,19,29,37)
        heat=window(f,7,12,23,n)
    elif key in ('w','shell','passive'):
        opened=_pose(.68,-9,-4,-2,_a(-9,-26,69,3),_a(-8,-32,78,7),-12,8,7)
        closed=_pose(1.82,14,5,3,_a(-39,-45,23,-4),_a(-42,-31,22,2),-16,-5,-5)
        if key=='shell':
            v=list(closed)
            v[5]+=18*window(f,8,17,38,41)-14*window(f,57,60,78,84)
            shell=1
            heat=.67+.17*cos(phase*2)
        else:
            reflect=key=='passive'
            h=5 if reflect else 6
            if reflect:
                opened=_pose(1.89,-9,29,1,_a(16,-4,38),_a(-19,-32,41),-2,-30,14)
            else:
                # Plant Heartwood anchor downward before snapping bark shields shut
                opened=_pose(3.2,28,-6,-4,_a(-68,-14,22,6),_a(-52,-18,28,8),-18,6,8)
            v=_track(f,(0,idle),(h-2,folded),(h,opened),(h+3,opened),(16,closed),(26,closed),(n,idle))
            heat=window(f,1,h,h+2,15)+.75*window(f,14,19,27,n)
            shell=0 if reflect else window(f,7,12,33,46)
            v[3]+=3.5*cos(f*2.45)*window(f,2,h,12,19)
        curl=shell*.63
    elif key=='e':
        gather=_pose(3.8,33,-14,13,_a(-32,-51,22),_a(-34,-51,19),-24,11,-4)
        run=_pose(4.2,66,6,3,_a(-6,-12,21),_a(3,-26,29),-43,-5,0)
        brake=_pose(3,28,10,-11,_a(-71,-21,62),_a(-66,-12,50),-32,-11,17)
        v=_track(f,(0,idle),(5,gather),(8,run),(19,run),(22,brake),(25,brake),(n,idle))
        travel=(0,-1.68*window(f,6,13,15,22),9-18*ramp(f,6,22))
        heat=window(f,6,12,21,30)
    elif key in ('r','cancel'):
        gather=_pose(1.43,-3,-8,6,_a(4,-43,67),_a(-11,-32,73,13),-10,8,10)
        shock=_pose(3.15,39,0,-2,_a(-47,-15,78,19,6),_a(-44,-18,84,10,12),-27,-7,-8,0,-.86)
        if key=='r':
            v=_track(f,(0,idle),(7,gather),(11,gather),(17,high),(22,high),(24,shock),(30,shock),(46,folded),(n,idle))
            gaze=window(f,11,20,29,42)
            heat=window(f,17,24,28,40)
            v[6]+=6*cos(f*2.7)*gaze
        else:
            v=_track(f,(0,idle),(9,gather),(15,high),(18,folded),(23,folded),(n,idle))
            gaze=window(f,9,15,16,18)
    elif key=='hurt':
        v=_track(f,(0,idle),(4,_pose(2.2,-12,31,-10,_a(21,-21,47),_a(-32,-50,14),-10,-25,2)),
                 (10,ready),(n,idle))
    elif key=='stun':
        v=_pose(2.41,20,3,6*sin(phase),_a(-21,-3,13,1,21*cos(phase)),
                _a(-14,-22,17,0,-18*cos(phase)),21,4,15*cos(phase))
    elif key in ('death','revive'):
        fall=key=='death'
        g=u if fall else 1-u
        collapse=ramp(g,.17,.68)
        v=_blend(idle,_pose(3.6,76,-6,3,_a(-46,-12,47),_a(-48,-16,51),13,21,8,0,1.17),collapse)
        heat=window(g,.055,.12,.19,.29) if fall else window(g,.11,.33,.46,.65)
    elif key=='recall':
        v=_track(f,(0,idle),(37,ready),(83,high),(109,high),(122,folded),(n,folded))
        heat=window(f,22,64,104,125)
        gaze=window(f,70,93,108,121)
    out=_base(True,bones,v,f,feet,curl)
    if heat>0:
        _fx(out,'heart',scale=heat)
    if gaze>0:
        _fx(out,'eyes',scale=.62+.64*gaze)
    if shell>0:
        for s,_ in SIDES:
            _fx(out,'bark'+str(s),rotation=(0,-s*28*(1-shell),0),scale=shell)
    if key in ('attack','attack_alt','move_attack','crit'):
        for s,_ in SIDES:
            if double or (s>0)==reverse:
                _slash(out,s,(f-strike+2)/9,-17,-5,54 if double else -22 if reverse else 29,1.12)
        if double:
            _bits(out,(f-strike)/16,True,(0,-8,-13))
    elif key in ('q','root_bind'):
        _bits(out,(f-10)/18,True,(-5,-1,-9))
        for i in range(8):
            row=i//2
            side=i%2*2-1
            h=window(f,10+row,14+row,n-8-row,n-row)
            height=(1.1 if key=='root_bind' else .86) if row==3 else .38+row*.095
            _fx(out,'spire'+str(i),(side*(1.9+row*.4),0,-7-6*row),(0,0,-side*9*(1-h)),
                (.86*h,height*h,.87*h))
    elif key in ('w','passive','hurt'):
        _bits(out,(f-(2 if key=='hurt' else 5))/18,True,(-4 if key=='hurt' else 0,-19,-3))
        if key=='passive':
            _bits(out,(f-20)/18,True,(0,-19,-3),'return')
    elif key=='e':
        out['root']=[0,0,0,*travel]
        a=window(f,5,9,18,22)
        for s,k in SIDES:
            out[k+'_forearm'] += [s*a*.75,1.4*a,1.66*a]
        _bits(out,(f-6)/24,True,(0,-5,6))
    elif key=='r':
        _field(out,True,(f-21)/29,19)
        _bits(out,(f-24)/21,True,(0,-18,-5))
    elif key in ('death','revive'):
        # Snap the outer joints apart. Each fragment falls independently
        # and comes to rest on the same floor before the branch reassembles.
        for i,k in enumerate(('left_arm','right_arm','head')):
            h=ramp(g,.31+i*.033,.7+i*.045)
            if h:
                dest = [rot(8,14,-89),rot(9,-16,88),rot(83,23,11)][i]
                _,m=_fk(bones,out,['hips','chest'])
                orient = angles(compose(tuple(zip(*m)),dest))
                out[k][:3]=_blend(out[k][:3],orient,h)
                pt,_=_fk(bones,out,['hips','chest',k])
                extent = max(apply(dest,p)[1] for part in bones[k]['boxes'] for p in part['v'])
                goal=((1 if i==0 else -1)*(8 if i<2 else 1), -extent,-5 if i<2 else -15)
                delta=apply(tuple(zip(*m)),sub(add(goal,(0,-2.6*sin(pi*h),0)),pt))
                out[k] += list(mul(delta,h))
        _bits(out,(g-.34)/.61,True,(0,-5,-5))
    elif key=='recall':
        _field(out,True,(f-21)/129,10.6)
        _bits(out,(f-83)/60,True,(0,-3,0),'flee')
        a=1-ramp(f,111,136)
        out['hips'][4]=(out['hips'][4]-12)*a+12
        out['hips'] += [max(.001,a)]*3
    return out


def _hold():
    return _pose(.86,4,0,0,_a(-57,-41,0),_a(-57,-41,0),4,0,0)


def _rock(p,bones):
    # No parent switching at release. The rigid grip is solved in stage
    # space from two independent sockets so the flight starts at that pose.
    palms=[]
    for s,k in SIDES:
        hand,m = _fk(bones,p,['hips','chest',k+'_arm',k+'_forearm',k+'_hand'])
        palms.append(add(hand,apply(m,(0,1.05,0))))
    return mix(*palms,.5),m


def _lift(key,f,n):
    hold=_hold()
    if key=='carry':
        a=sin(TAU*f/n)
        hold[1]+=1.15*a
        hold[7]+=2.3*a
        hold[12]+=2.3*a
        hold[4]-=a*3.7
        return hold
    if key=='hurl':
        over=_pose(1.47,-8,0,0,_a(-119,-23,0),_a(-119,-23,0),-12,0,0,0,1.36)
        launch=_pose(1.93,13,0,0,_a(-97,-8,0),_a(-97,-8,0),-11,0,0,0,-1.48)
        follow=_pose(2.8,27,0,1,_a(-67,-5,16,5),_a(-67,-5,16,5),-24,0,0,0,-1.98)
        return _track(f,(0,hold),(5,over),(8,launch),(13,follow),(17,follow),(n,_rest(False)))
    pull=_pose(1.82,15,0,0,_a(-57,-11,17,8),_a(-57,-11,17,8),-4,0,0,0,-1)
    return _track(f,(0,_rest(False)),(4,pull),(13 if key=='w' else 17,hold),(n,hold))


def _stone(p,bones,key,f,n):
    at,m = _rock(p,bones)
    orient=angles(m)
    size=1.525
    if key=='hurl' and f>8:
        origin,m=_rock(_base(False,bones,_lift('hurl',8,n),8),bones)
        u=min(1,(f-8)/16)
        at=add(origin,(0,3.5*u-2.6*sin(u*pi),-22*u))
        orient=[angles(m)[0]-255*u,35*u,25*u]
        size*=1-ramp(f,24,26)
        _bits(p,(f-23)/14,False,at)
    elif key in ('w','break_wall'):
        v=ramp(f,3,13 if key=='w' else 17)
        at=mix((0,-4,-16) if key=='w' else (0,-18,-25),at,v)
        size*=v
        if key=='w':
            _bits(p,(f-3)/12,False,at,'return')
        else:
            for i in range(6):
                origin=((i%3-1)*3.01,-15-2.7*(i//3),-23)
                g=ramp(f,4+i*.6,16+i*.35)
                center=add(mix(origin,at,g),(2*cos(i)*sin(pi*g),-2.8*sin(pi*g),0))
                _fx(p,'shard'+str(i),center,(g*120,g*32+i*13*g,30*g),1-g)
    _fx(p,'rock',at,orient,size)


def _vanish(p,amount,tip=0):
    # Keep the pivot at the ground under the actor. Stretch vertically
    # only while the outline still exists, then contract into a point.
    d=p['hips']
    sw=max(.001,amount)
    h=max(.001,amount+tip)
    d[4]=(d[4]-18)*h+18-.61*tip
    d.extend([sw,h,sw])


def _blink_origin():
    return 13,0,-10


def _ender(key,f,n,bones):
    idle=_rest(False)
    u=f/n
    phase=u*TAU
    v=list(idle)
    guard=_pose(1.88,18,-22,4,_a(-48,-49,16,-3,-10),_a(25,-32,15,0,7),-14,20,-8,.42,-.6)
    cross=_pose(1.57,10,2,-2,_a(-75,-40,4,-36),_a(-43,-42,4,-37),-10,-2,4)
    open_arms=_pose(1.23,-4,0,0,_a(-28,-18,90,15,-11),_a(-29,-14,93,15,-14),9,0,0)
    crouch=_pose(3.64,29,16,-8,_a(-52,-28,23,4),_a(21,-16,24,8),-26,-15,4,-.72,-1.4)
    feet=None
    shift=O
    wind=curl=jaw=0
    if key=='idle':
        v[1]+=.87*sin(phase)
        v[15]+=3*(sin(phase+.45)-sin(.45))
        v[4]+=2.6*sin(phase)
        v[5]+=8*window(f,46,64,79,113)
        v[11]+=4*sin(phase)
        curl=.23*sin(phase)**2
    elif key in ('walk','move','sprint'):
        v,feet=_stride(False,key,u)
        wind={'walk':7,'move':23,'sprint':47}[key]+5*sin(2*phase)
        curl=.31
    elif key=='combat':
        v=list(guard)
        v[0]+=.24*sin(phase)
        v[3]+=1.42*sin(phase)
        v[7]-=3*sin(phase)
        v[11]+=5.4*cos(phase)
        curl=.42+.33*cos(phase)
    elif key=='snarl':
        g=window(f,16,45,72,102)
        v=_blend(idle,_pose(1.3,-11,4,-3,_a(7,-21,32),_a(17,-22,30),-26,-4,3),g)
        v[6]+=1.75*sin(5*f)*g
        jaw=g
        curl=-.32*g
    elif key=='sidestep':
        g=ramp(f,5,22)
        v=_track(f,(0,idle),(5,crouch),(13,guard),(20,_pose(2.52,16,-12,8,_a(10,-30,27),_a(-43,-39,17),-11,14,-7)),(n,idle))
        shift=(10*g,0,0)
        feet=[(-1.24+10*(ramp(f,11,25)-g),2.4*window(f,11,17,18,25),-2.06),
              (1.24+10*(ramp(f,4,15)-g),2.1*window(f,4,9,11,15),2.06)]
        wind=17*sin(pi*g)
    elif key in ('w','hurl','carry','break_wall'):
        v=_lift(key,f,n)
        wind=21*window(f,5,11,12,24) if key=='hurl' else 0
    elif key in ('attack','attack_alt','crit','move_attack'):
        alt=key in ('attack_alt','move_attack')
        strong=key=='crit'
        h=17 if key=='move_attack' else 10 if strong else 6
        coil=_pose(1.83,7,-36,6,_a(-44,-44,31,17),_a(-69,-11,7,-17),-7,31,-4,.48,.35)
        hit=_pose(2.45,18,16,-5,_a(-106,-11,1,-28),_a(-68,-12,3,-21),-17,-15,1,-.31,-1.5)
        finish=_pose(2,17,39,-8,_a(-72,-29,9,-26),_a(23,-20,20),-13,-35,7,-.62,-.84)
        if alt:
            coil=_pose(2.6,23,34,-7,_a(-29,-66,19),_a(-6,-19,31,17),-19,-26,6,-.41,.8)
            hit=_pose(2.2,16,-18,8,_a(14,-22,17),_a(-84,-18,5,-12),-12,16,-6,.42,-1.35)
            finish=_pose(1.43,8,-38,2,_a(19,-20,14),_a(-108,-34,9,-22),-7,35,-4,.72,-.86)
        if strong:
            coil=open_arms
            hit=list(cross)
            hit[0]=3.6
            hit[-1]=-2.14
            finish=guard
        v=_track(f,(0,idle),(h-3,coil),(h,hit),(h+4,finish),(h+6,finish),(n,idle))
        if key=='move_attack' and f<12:
            moving,legs=_stride(False,'move',f/36)
            w=1-ramp(f,7,12)
            v=_blend(v,moving,w)
            feet=[mix((s*1.24,0,s*2.06),g,w) for (s,_),g in zip(SIDES,legs)]
        wind=18*window(f,h-3,h+1,h+6,n)
        curl=window(f,h,h+3,h+5,n)
    elif key in ('q','frenzy_step'):
        frenzy=key=='frenzy_step'
        h=2 if frenzy else 3
        shift=O if f<h else ((-8,0,-8) if frenzy else (7,0,-10))
        stab=_pose(3.73,28,2,-3,_a(-123,-8,8,-33),_a(-95,-7,4,-34),-25,-5,3,.41,-1.5)
        if frenzy:
            stab=_pose(1.89,15,-27,9,_a(22,-28,24),_a(-111,-10,9,-6),-13,23,-9,-.5,-1.6)
        v=_track(f,(0,idle),(h-1,guard),(h,stab),(h+3,stab),
                 (h+7,open_arms if not frenzy else crouch),(n,idle))
        wind=46*window(f,0,h,h+4,n)
    elif key in ('e','return_image'):
        back=key=='return_image'
        g=(f if back else f-40)
        shift=_blink_origin() if (f<2 if back else f>=2) else O
        if back:
            v=_track(f,(0,idle),(2,crouch),(7,open_arms),(n,idle))
        else:
            v=_track(f,(0,idle),(2,guard),(38,guard),(42,crouch),(n,idle))
        wind=25*window(g,0,2,5,17)
    elif key=='r':
        v=_track(f,(0,idle),(7,cross),(11,cross),(14,open_arms),(20,open_arms),(32,guard),(n,idle))
        v[4]-=10*window(f,4,11,12,22)
        curl=window(f,0,7,9,14)
        jaw=.57*window(f,9,13,18,26)
        wind=41*window(f,10,15,23,36)
    elif key in ('passive','harvest'):
        prime=_pose(1,-5,13,-2,_a(-92,-13,10,-4),_a(16,-24,17),6,-11,2)
        v=_track(f,(0,idle),(6,open_arms if key=='harvest' else prime),(10,prime),(17,cross),(n,idle))
        curl=.78*window(f,8,17,22,n)
    elif key=='hurt':
        v=_track(f,(0,idle),(3,_pose(2.08,-15,27,-8,_a(26,-12,28),_a(-27,-38,21),-7,-18,5)),
                 (9,crouch),(n,idle))
        jaw=.41*window(f,0,4,5,15)
    elif key=='stun':
        v=_pose(2.64,23,4,7*cos(phase),_a(-24+6*sin(phase),-4,11),_a(-19-4*sin(phase),-9,14),
                19,5,9*sin(phase))
        jaw=.25
    elif key=='death':
        agony=_pose(3.92,-15,1,0,_a(-103,-119,1,0),_a(-103,-119,1,0),-21,0,0)
        v=_track(f,(0,idle),(9,crouch),(21,agony),(36,agony),(45,open_arms),(n,idle))
        jaw=window(f,9,23,36,43)
    elif key=='revive':
        v=_track(f,(0,idle),(13,open_arms),(24,crouch),(35,guard),(n,idle))
    elif key=='recall':
        v=_track(f,(0,idle),(26,cross),(58,open_arms),(93,open_arms),(113,guard),(n,idle))
        shift=(0,-4*window(f,44,77,112,125),-9*ramp(f,109,125))
        wind=35*window(f,46,65,115,125)
    p=_base(False,bones,v,f,feet,curl,wind)
    p['root']=[0,0,0,*shift]
    p['mandible']=[-jaw*18,0,0,0,jaw*1.11,-.14*jaw]
    if key in ('w','carry','hurl','break_wall'):
        _stone(p,bones,key,f,n)
    elif key in ('attack','attack_alt','move_attack','crit'):
        _slash(p,1 if alt else -1,(f-h+2)/8,-23,-9,-44 if alt else 32,1.11)
        if strong or not alt:
            _slash(p,1,(f-h+1)/8,-20,-7,32,1.08)
        if strong:
            _bits(p,(f-h)/15,False,(0,-24,-17))
    elif key in ('q','frenzy_step'):
        if h-1<=f<h:
            _vanish(p,.16,1.11)
        elif f==h:
            _vanish(p,.77,.31)
        _slash(p,1,(f-h+1)/8,-23,-10,35 if not frenzy else -22)
        if not frenzy:
            _slash(p,-1,(f-h+2)/10,-21,-9,38)
        _bits(p,(f-h+1)/17,False,(0,-18,-9))
    elif key in ('e','return_image'):
        if not back or f<2:
            _fx(p,'double',mul(shift,-1))
        if f==1 or not back and f==41:
            _vanish(p,.12,1.21)
        elif not back and 2<=f<=40:
            _vanish(p,0)
        if not back and 1<f<42:
            _bits(p,(f-1)/41,False,(0,-6,0),'flee')
        else:
            _bits(p,(g-1)/18,False,(0,-16,0))
        if back:
            _fx(p,'mark',(0,-23,-12),(0,0,4),window(f,3,7,10,19))
    elif key=='r':
        _field(p,False,(f-9)/40,18)
        _bits(p,(f-9)/22,False,(0,-20,0))
        for s,_ in SIDES:
            _slash(p,s,(f-9)/14,-26,-5,11,1.3)
    elif key in ('passive','harvest'):
        _fx(p,'mark',(0,-24,-19),(0,0,0),window(f,2,8,14,23))
        _bits(p,(f-9)/21,False,(0,-24,-8),'return')
        if key=='harvest':
            for s,k in SIDES:
                a=window(f,1,5,13,22)
                z=ramp(f,7,19)
                _fx(p,'shard'+str((s+1)//2),(s*(11-7*z),-26+3*z,-17+9*z),(17,35,45),.58*a)
    elif key=='death':
        _vanish(p,1-ramp(f,38,46),.65*window(f,37,40,41,44))
        _bits(p,(f-34)/31,False,(0,-5,0),'flee')
    elif key=='revive':
        _vanish(p,ramp(f,11,20),.56*window(f,10,14,15,19))
        _bits(p,(28-f)/28,False,(0,-4,0),'flee')
    elif key=='recall':
        for i in range(8):
            a=(i-3.5)*pi/8
            x=(14*sin(a) if a else 1)
            z=window(f,20+i*2,58+i*2,119+i,134+i)
            _fx(p,'spire'+str(i),(x*z,-19-18*cos(a),-8-shift[2]),(0,0,-a*180/pi),z)
        _bits(p,(f-76)/65,False,(0,-9,-4),'flee')
        _vanish(p,1-ramp(f,116,123),.6*window(f,112,117,118,122))
    elif key in ('idle','snarl'):
        for i in range(4):
            a=(u+i*.25)%1
            _fx(p,'bit'+str(i),((1 if i%2 else -1)*(7+1.8*sin(a*pi)),-8-12*a,2*cos(TAU*a+i)),
                (0,i*22,45),.62*sin(a*pi)**2)
    return p


def sample(hero,key,t,duration,bones):
    frame = max(0., min(round(duration*40), round(t*40, 7)))
    count = round(duration*40)
    if key in ('idle','move','combat','watch','snarl','walk','sprint','stun','carry','shell') and frame>=count:
        frame=0.
    return (_tree if hero=='creaking' else _ender)(key,frame,count,bones)
