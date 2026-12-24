"""Blackstone bounty hunter and fortress breaker. Review-only rig in model pixels."""
from math import sin,cos,pi,tau
from copy import deepcopy
from motions.archery import add,sub,apply,rot
from weapons import _block,_bone,_taper

def clips(hero):
    hunter=hero=='piglin'
    rows=[]
    def new(key,title,group,duration,impact,cue,marks='',skill='',variant='',loop=False):
        beats=[(float(v),label) for v,label in (p.split(' ',1) for p in marks.split('|') if p)]
        row=dict(id=key,name=title,group=group,duration=duration,contact=impact,
                 cue=cue,marks=beats,skill=skill,loop=loop)
        if variant:row['skillId']=variant
        rows.append(row)
    def repeat(key,title,duration,cue,marks='',skill=''):
        new(key,title,'待机' if key in ('idle','ready','seethe') else '移动',duration,-1,cue,marks,skill,loop=True)
    if hunter:
        repeat('idle','寻金 · 嗅探',4.25,'鼻尖先偏转，左耳随声抬起，弩臂慢半拍转过去。','.9 嗅探|2.8 侧听')
        repeat('move','猎手跑',.7,'右手斜提黑石弩，左肘前后摆，金囊跟着腰线起伏。','0 左脚|.35 右脚')
        new('attack','普攻 · 快弩','黑石猎弩',.625,.15,'抬腕速射，弩弦先弹开再被滑扣拉回。','.15 离弦|.225 后坐|.45 上弦','attack')
        new('q','碎甲黑矢','猎弩与易物',.925,.325,'压低肩线，左手从下方撑起弩身，黑矢贴着导轨射出。','.175 沉肩|.325 破甲|.65 复弦','q')
        new('w','黄金易物','猎弩与易物',1.15,.35,'左手从腰间捞起金粒，翻腕亮出易物印，留出三个变招的选择。','.175 摸金|.35 翻腕|.5 亮印','w')
        new('e','黄金抛币悬赏','猎弩与易物',1.525,.375,'拇指一弹，金币翻转飞到前方，举弩望向悬停点。','.175 捻币|.375 弹出|.675 悬停','e')
        new('r','堡垒大清算','清算',1.525,.25,'侧身架稳，每隔 0.15 秒射出一支金矢。第三发抬高弩口，强调缴械重击。','.25 一|.4 二|.55 缴械|.7 四|.85 五|1.2 松肩','r')
        repeat('ready','弩机待发',2.25,'半蹲前倾，左手托住前柄，双耳压向后方。','.55 吸气|1.65 呼气')
        new('weigh','掂量收成','待机',2.1,.825,'低头取币，向上抛起，用掌心接住后收进金囊。','.3 取币|.825 抛起|1.35 接住|1.8 收好')
        repeat('walk','负重慢走',1.125,'脚跟先落，猎弩低垂，箭袋贴着肩胛摆动。')
        repeat('sprint','俯身疾行',.55,'重心前送，贴身收弩，左臂大幅前摆带动跨步。')
        repeat('strafe','侧步追踪',.85,'上身保持瞄准，两脚先后向左垫步。')
        new('step_shot','踏步接射','黑石猎弩',1.025,.45,'左脚向前落定后才击发，借后脚收回重心。','.3 落脚|.45 击发|.825 收步','attack')
        new('attack_alt','普攻 · 侧腕','黑石猎弩',.725,.2,'右肩送前，弩身侧倾，箭出后以手腕转回复位。','.2 侧射|.325 卸力','attack')
        new('crit','暴击 · 抢点','黑石猎弩',.875,.275,'先压低身体再猛然送出弩臂，反冲牵动双耳。','.15 蹬地|.275 暴击|.4 震肩','attack')
        new('nugget','黑石金囊','黑石猎弩',1.3,.25,'命中后金粒沿弧线汇回金囊，腰侧扣环跟着跳动。','.25 命中|.8 金粒归袋','passive')
        new('gold','禁魔金矢','猎弩与易物',1.3,.65,'从腰侧提金，拍入弩机，双手托稳后射出宽幅金矢。','.2 取金|.4 入槽|.65 禁魔|1 复位','q','bargain_bolt')
        new('ward','炽金护盾','猎弩与易物',1.65,.425,'攥紧金粒拍向胸甲，金焰自胸口撑开，蹬地提速。','.2 攥金|.425 拍胸|.625 撑盾|1.2 提步','w','bargain_ward')
        new('pearl','珍珠迁跃','猎弩与易物',1.6,.425,'前探掷珠，身形越过珠光。珍珠留在起点，半秒后碎裂。','.2 换珠|.425 迁跃|.575 落步|.925 碎裂','e','bargain_pearl')
        new('ricochet','抛币接跳弹','猎弩与易物',1.8,.85,'悬赏币在正前方停住，黑石弩击中金币后金光向侧方折射。','.375 弹币|.675 悬停|.85 射击|1.025 折射','e')
        new('short_salvo','两档清算','清算',1.15,.25,'只有两档金粒，第二发后手腕卸力，左手摸向空囊。','.25 一|.4 二|.8 摸囊','r')
        new('lost','清算 · 失去目标','清算',1.,.25,'锁定目标消失，耳朵抢先转向，弩口垂下，全程不扣弦。','.225 架稳|.25 失去目标|.55 撤弩','r')
    else:
        repeat('idle','守门 · 肩扛金斧',3.7,'右肩挑起斧柄，手指握稳木柄，随呼吸缓缓沉肩。','.9 扛斧|2.75 沉肩')
        repeat('move','重装奔跑',.825,'双脚轮番承重，斧头随肩线起伏，披风延迟摆动。')
        new('attack','普攻 · 平抡','守堡金斧',.9,.325,'右肩向后拧，转胯后以斧刃横扫，越过目标再收斧。','.15 引斧|.325 横扫|.525 止势','attack')
        new('q','裂盾金斧','守堡战技',1.225,.475,'左手握住斧尾，双臂一同拉斧，沉腰斜劈，切入时短暂停顿。','.225 合握|.475 碎盾|.575 压刃|.9 抽斧','q')
        new('w','震岳十字踏','守堡战技',1.325,.5,'横斧护胸，抬起右膝后跺地。震波从前方选定点向四面迸开。','.3 抬膝|.5 落足|.725 十字裂地','w')
        new('e','无畏蛮行','守堡战技',1.3,.575,'振臂解缚，压肩前冲，抵达终点后以斜震收势。','.15 解缚|.25 抢步|.575 震甲|.9 回稳','e')
        new('r','诸神战吼','守堡战技',1.925,.575,'奥拉夫式诸神黄昏：扯开双臂仰天战吼震碎硬控，赤金狂怒甲片烈燃展开。','.275 蓄劲|.575 解控怒吼|.825 诸神降临|1.5 收势','r')
        repeat('ready','低架守隘',2.35,'斧刃迎敌，左拳挡在胸前，重心在脚尖与脚跟间来回移。')
        new('inspect','刃口验金','待机',2.5,1.05,'把金斧举到眼前侧看，转腕让斧面吃光，再向外送回肩头。','.725 端平|1.05 转刃|1.7 收斧')
        repeat('walk','披甲巡行',1.25,'肩胛轮换承重，斧背微沉，左右脚缓缓交替。')
        repeat('sprint','挺肩急奔',.675,'身形压低，前腿迈开，金斧保持在外侧。')
        repeat('strafe','横步封路',.95,'膝盖朝外，向右跨步，斧柄护在外侧。')
        new('step_cut','踏步接劈','守堡金斧',1.2,.525,'跨出左脚，站稳后用右肩带动上劈。','.325 跨步|.525 入刃|.85 收脚','attack')
        new('attack_alt','普攻 · 劈落','守堡金斧',1.025,.4,'高举斧头，借身体下沉的重量砸向前方。','.175 举斧|.4 劈落|.675 提刃','attack')
        new('crit','暴击 · 沉肩崩斩','守堡金斧',1.175,.475,'蓄势时肩线反拧，金斧从斜上方砍入，停刃后借腰力拔出。','.25 引斧|.475 暴击|.8 拔斧','attack')
        new('breach','碎盾狂怒','守堡金斧',1.225,.425,'斧刃破开盾面，赤金碎片朝外迸出，护肩随怒气震起。','.425 破盾|.6 积怒','passive')
        repeat('seethe','满怒 · 喘息',1.2,'呼吸急促，低头露牙，肩胛与耳朵随气息抖动。','.3 仰头|.65 吐息','passive')
        repeat('rush','满怒 · 追猎',.575,'上身深压，后脚蹬伸，金斧低举，赤金余烬随肩线流动。','','passive')
        new('flurry','满怒 · 追斩','守堡金斧',1.425,.275,'两记短促挥斧后紧接沉肩重劈，膝盖连续吃力。','.275 一|.625 二|.975 终劈','attack')
        new('rupture','高怒裂盾','守堡战技',1.4,.5,'双手合握，斜劈后压住刃口，赤金交叉印标记被动封锁。','.25 双握|.5 碎盾|.7 封锁|1.1 拔刃','q')
        new('brace','冲锋 · 急停','守堡战技',1.025,.425,'短程冲刺后提早停步，前腿抵住惯性，震甲后立刻收势。','.15 起步|.425 震击|.8 回稳','e')
    new('hurt','受击' if hunter else '受击 · 怒血','反应',.625,.125,'肩膀先向后让，头部和耳朵稍后跟上，两脚保持支撑。','.125 受击|.35 回稳','' if hunter else 'passive')
    new('stun','眩晕','反应',1.9,.25,'手腕垂下，重心绕支撑腿晃动，最后抬眼找回目标。','.25 失衡|1.45 回神')
    new('death','跪倒 · 散金' if hunter else '仰倒 · 斧不离手','反应',2.,1.125,
        '踉跄跪倒，金粒从囊中弹出，落地滚散。' if hunter else '膝盖失力后向后倾倒，右手始终攥着斧柄。',
        '.35 失力|1.125 触地|1.85 静止')
    new('revive','复起','反应',1.9,1.,'从倒地姿态重新撑起，收脚站稳，再提起武器。','.5 支撑|1 起身|1.6 持械')
    new('recall','回城 · 满载而归' if hunter else '回城 · 凯旋','个性',3.5,1.75,
        '翻腕亮出黄金，转身收进钱袋。' if hunter else '擂胸行礼，举斧旋身，披风最后落下。','.575 起势|1.75 转身|2.8 归位')
    return rows


def _flatten(b,keys):
    for name in list(b):
        a=b[name]
        if a['parent'] not in keys:continue
        assert not any(x['parent']==name for x in b.values()),name
        origin,axes=a['offset'],rot(*a['rotation'])
        for box in a['boxes']:
            box['v']=[add(origin,apply(axes,v)) for v in box['v']]
            b[a['parent']]['boxes'].append(box)
        del b[name]

def equip(hero,b):
    hunter=hero=='piglin'
    _flatten(b,('left_foot','right_foot','cape_root','cape_left_sheet','cape_right_sheet'))
    # Rigid pauldrons float on the chest strap. The arm turns underneath
    # the metal plate instead of rotating its spikes into the wearer's face.
    for s,sign in (('right',-1),('left',1)):
        b[s+'_leg']['offset'][0]=2.18*sign
        b[s+'_arm']['offset']=[(6.31 if hunter else 6.92)*sign,-8,-1.1]
        armor=_bone(b,s+'_pauldron','chest',b[s+'_arm']['offset'])
        armor.extend(b[s+'_arm']['boxes'][1:])
        del b[s+'_arm']['boxes'][1:]
        for part in armor:
            part['v']=[(.84*x,y,.84*z) for x,y,z in part['v']]
        for n in b:
            if b[n]['parent']==s+'_arm' and n.startswith(('forge_','furnace_')):
                b[n]['parent']=s+'_pauldron'
        _taper(b['chest']['boxes'],'#643d32' if hunter else '#442635',
               (sign*3.48,-8.32,-.5),(sign*(6.3 if hunter else 6.95),-8,-1.2),3.34,2.8)
        b[s+'_forearm']['offset'][1]=5.7
        b[s+'_hand']['offset'][1]=4.98
        for part,scale,elongate in [('arm',.83,1.115),('forearm',.715 if hunter else .75,.97),('hand',.84 if hunter else .79,.98)]:
            for box in b[s+'_'+part]['boxes']:
                box['v']=[(x*scale,y*elongate,z*scale) for x,y,z in box['v']]
        for box in b[s+'_leg']['boxes']:
            box['v']=[(x*.945,y,z) for x,y,z in box['v']]
        # Reattach greave trim to the moving hoof, avoiding a false second sole.
        shin=b[s+'_shin']['boxes']
        start=5 if hunter else 3
        for box in shin[start:]:
            box['v']=[(x,y-4,z) for x,y,z in box['v']]
            b[s+'_foot']['boxes'].append(box)
        del shin[start:]
        for box in b[s+'_foot']['boxes']:
            box['v']=[(x,max(y,-.77),z) for x,y,z in box['v']]
        for box in shin:
            box['v']=[(x*(.68 if y>2.5 else .93),min(y,3.65),z*(.65 if y>2.5 else .89)) for x,y,z in box['v']]
    for n in list(b):
        if n.startswith(('forge_','furnace_')):b[n]=b.pop(n)
    if hunter:
        receiver=b['weapon']['boxes']
        receiver.clear()
        _block(receiver,'#462836',0,.19,-.52,1.22,1.11,3.02)
        _block(receiver,'#97633b',0,.95,-1.4,.65,.71,1.76)
        _block(receiver,'#4c3440',0,3.99,-2.28,1.77,9.84,1.39)
        _block(receiver,'#241d2d',0,4.13,-2.99,1.16,9.64,.43)
        _block(receiver,'#392331',0,4.71,-1.12,1.39,2.59,1.33)
        _block(receiver,'#9f613d',0,4.33,-.16,1.56,1.85,1.16)
        _block(receiver,'#f1a73f',0,-.51,-2.42,1.94,.42,1.09)
        for y in (-.5,1.63,5.78,8.53):
            _block(receiver,'#bc7845',0,y,-2.36,2.09,.41,1.84)
        for sign,side in [(-1,'right'),(1,'left')]:
            _block(receiver,'#483544',sign*.79,4.13,-3.04,.54,9.96,.73)
            _block(receiver,'#ffba41',sign*.85,4.13,-3.45,.22,10,.19)
            _taper(receiver,'#2a2432',(sign*.65,7.75,-2.51),(sign*4.4,7.48,-2.43),1.54,1.16)
            _taper(receiver,'#9b5e38',(sign*4.4,7.48,-2.43),(sign*6.75,5.62,-2.43),1.18,.68)
            _taper(receiver,'#ffcc56',(sign*.8,7.7,-3.3),(sign*4.4,7.5,-3.02),.37,.29)
            _block(receiver,'#ffc55a',sign*6.75,5.62,-2.43,.76,.75,1.02)
            cord=b['bow_string_'+side]
            cord['offset']=[sign*6.75,5.62,-2.43]
            cord['boxes'].clear()
            _block(cord['boxes'],'#f8daa3',-sign*3.375,0,0,6.75,.12,.12)
        rack=_bone(b,'ratchet')
        _block(rack,'#30202d',0,0,0,1.51,.58,.66)
        _block(rack,'#ffd763',0,.06,-.31,.73,.74,.34)
        _taper(b['arrow']['boxes'],'#1e1826',(0,9.25,0),(0,10.34,0),.53,.92)
        _bone(b,'fx_black_bolt','root').extend(deepcopy(b['arrow']['boxes']))
        for i in range(5):
            p=_bone(b,'fx_gilt_'+str(i),'root')
            _block(p,'#f6882a',0,4.48,0,.38,8.82,.38)
            _taper(p,'#ffe66e',(0,8.72,0),(0,11.39,0),1.24,.06)
            for s in (-1,1):
                _taper(p,'#fffab3',(s*.74,8.1,0),(0,10.98,0),.44,.17)
        p=_bone(b,'fx_pearl','root')
        _block(p,'#0e504c',0,0,0,2.14,2.14,2.14)
        for sign in (-1,1):
            _block(p,'#2dba9f',0,sign*1.17,0,1.7,.35,1.7)
            _block(p,'#346c81',0,0,1.17*sign,1.45,1.45,.36)
        _block(p,'#96fff4',-.45,-.62,-1.46,.59,.52,.21)
        _block(b['coin']['boxes'],'#ffd54d',0,0,0,2.05,.41,2.05)
    else:
        p=b['weapon']['boxes']
        # Rebuild the haft for a four-pixel second grip. Blade faces local
        # +Y, bevel follows the outer arc. Never mirror the right-handed axe.
        del p[:5]
        _block(p,'#6b362c',0,0,-2.81,1.25,1.25,15.45)
        for z in (-5.61,-4.93,1.42,-1.37,4.45):
            _block(p,'#ce8943',0,0,z,1.53,1.53,.49)
        _block(p,'#271d2d',0,0,4.86,1.49,1.46,.53)
        _taper(p,'#ffda65',(0,5.49,-11.96),(0,6.83,-8.3),1.09,.61)
        _taper(p,'#fff0a5',(0,6.83,-8.3),(0,6.31,-4.84),.61,.85)
        for sign in (-1,1):
            _taper(p,'#933d26',(1.31*sign,1.8,-10.35),(1.31*sign,4.81,-9.2),.36,.53)
            _taper(p,'#ffe377',(1.31*sign,4.81,-9.2),(1.31*sign,2.8,-6.79),.53,.29)
        crux=_bone(b,'fx_fault','root')
        for i in range(4):
            a=i*pi/2
            def at(x,z,y):return (x*cos(a)+z*sin(a),y,-x*sin(a)+z*cos(a))
            _taper(crux,'#f76b21',at(0,0,0),at(.2,11.42,-.05),1.24,.08)
            for j in range(3):
                s=1 if j%2 else -1
                _taper(crux,'#ffce54',at(.1,2+j*2.21,0),at(1.83*s,4.32+j*2.2,-.1),.7,.08)
                _taper(crux,'#693c3d',at(.84*s,1.31+j*3,.38),at(.98*s,2.15+j*3,-2.1+.51*j),1.33,.54)
        rune=_bone(b,'fx_seal','root')
        for s in (-1,1):
            _taper(rune,'#ffcd55',(-2.3,s*2.3,0),(2.3,-s*2.3,0),.62,.37)
        _block(rune,'#ed511d',0,0,0,1.33,1.33,1.33)
    for i in range(6):
        p=_bone(b,'fx_chip_'+str(i),'root')
        if hunter:
            _block(p,'#e89921',0,0,0,1.4,.31,1.87)
            _block(p,'#ffdd6e',0,0,0,1.87,.31,1.4)
            _block(p,'#fffaa3',0,0,0,.67,.41,.59)
        else:
            _taper(p,'#ffd262',(0,-1.85,0),(.27,1.62,.26),1.22,.29)
            _block(p,'#db451d',0,-1.28,0,1.29,.31,1.19)
        ward=_bone(b,'fx_guard_'+str(i),'root')
        _taper(ward,'#cc6025',(-1.7,-3,0),(-2.14,2,0),.45,.17)
        _taper(ward,'#ffce55',(1.7,-3,0),(2.14,2,0),.45,.17)
        _taper(ward,'#ffe178',(-1.7,-3,0),(0,-3.95,0),.49,.35)
        _taper(ward,'#ffe178',(1.7,-3,0),(0,-3.95,0),.49,.35)
        _taper(ward,'#ec681f',(0,-1.2,0),(0,2,0),1.47,.1)


def sample(hero,key,t,duration,bones):
    from .piglin_moves import animate
    return animate(hero,key,t,duration,bones)
