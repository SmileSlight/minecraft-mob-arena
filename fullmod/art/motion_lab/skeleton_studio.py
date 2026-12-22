"""Build an independent, editable Skeleton studio without overwriting the roster."""
import sys,json,math
from pathlib import Path

LAB=Path(__file__).resolve().parent
ROOT=LAB.parents[2]/'target/motionlab'
DEST=ROOT/'skeleton-v2'
# In, out, contact and phase points are local to each state, expressed in seconds.
# Display names for Q/W/E/R are always taken from the gameplay data.
STATES = [
 ('idle','待机与观察','低弓警戒','移重心后先转头搜索，肩带和箭袋随后跟进。',-1,'2.45 侧听|3.55 巡视|5.3 回正'),
 ('move','移动','持弓跑','双脚交替支撑，空闲手臂随步伐摆动。',-1,'0 左脚支撑|.363 右脚支撑'),
 ('attack','弓术','普攻 · 正射','开肩举弓，弦扣到颊侧。松弦后弓臂稳住，右手掠过耳侧。',.475,'.08 搭箭|.22 推弓|.425 靠弦|.475 离弦|.60 展臂|.87 收弓'),
 ('q','技能','回旋骨镖','空手侧后引镖，拧腰甩出，反向接回。为方便观察，压缩了镖的飞行距离。',.525,'.04 取镖|.25 背身|.525 脱手|.9 折返|1.275 接镖'),
 ('w','技能','反弦格挡','压低重心，弓横在胸前维持 0.9 秒。这里演示未触发反击的收势。',.275,'.025 架弓|.275 格挡|1.175 卸力'),
 ('e','技能','游侠滑步连珠','前脚蹬地，后脚先落，低姿制动。滑步后的强化普攻可在「快速连射」查看。',.15,'.025 压低|.15 蹬地|.34 腾挪|.58 落地|.71 回稳'),
 ('r','技能','推进破甲骨箭雨','仰射引导箭，头部跟随高空弧线。四轮骨箭雨在演示台上逐次前移，距离按比例缩短。',.4,'.04 蓄力|.25 仰弓|.4 仰射|.625 第一轮|1.225 第二轮|1.825 第三轮|2.425 第四轮'),
 ('ready','待机与观察','战斗待机','搭箭预压弓弦，箭尾随手腕呼吸起伏。',-1,'0 预张弓|1.2 移重心'),
 ('scan','待机与观察','验弦与索敌','低头检查弓弦，听到动静后迅速转向。',-1,'.52 提弓|1.55 试弦|2.87 警觉|3.94 放松'),
 ('walk','移动','巡逻慢行','放松持弓肩，脚跟着地后向前滚动。',-1,'0 左脚支撑|.55 右脚支撑'),
 ('sprint','移动','前倾冲刺','身体压低，双脚交替腾空，弓向外侧让位。',-1,'0 左脚支撑|.29 右脚支撑'),
 ('strafe_left','移动','左向游走','左脚打开步幅，右脚跟进，视线仍在正前方。',-1,'0 侧步|.4 跟步'),
 ('strafe_right','移动','右向游走','向右横移，持弓手补偿身体的侧向摆动。',-1,'0 侧步|.4 跟步'),
 ('attack2','弓术','普攻 · 斜射','屈膝沉肩，从低位斜架长弓，短促放箭。',.375,'.03 沉肩|.21 斜拉|.375 离弦|.56 收势'),
 ('crit','弓术','暴击 · 重弦','拉长准备时间，满弓后大幅展肩并回正。',.725,'.10 预备|.34 引弦|.675 锚定|.725 离弦|.85 展肩'),
 ('draw_in','弓术','开弓起手','从放松站姿抬弓搭箭，最后一帧衔接满弓瞄准。',-1,'.06 取箭|.25 举弓|.595 满弓'),
 ('aim','弓术','满弓瞄准','靠弦后稳住肩线，箭头随呼吸轻微调整。',-1,'0 靠弦|.9 稳弓'),
 ('release','弓术','松弦收势','从瞄准姿态松指，弦回弹后逐步卸去肩部力量。',.1,'.025 瞄准|.1 离弦|.20 展臂|.48 收弓'),
 ('guard','技能','格挡 · 保持','保持防守站姿。可单独慢放检查弓与手掌的接触。',-1,'0 稳住弓身'),
 ('counter','技能','格挡 · 反击','受力后撤肩卸力，借回正动作把弓翻回射击平面。',.4,'.025 受击|.15 转弓|.4 还击|.625 回正'),
 ('rapid','技能','滑步后 · 快速连射','展示强化期间连续普攻的节奏，每箭单独拉满再放出。',.325,'.08 开弓|.325 第一箭|.75 第二箭|1.175 第三箭|1.35 回正'),
 ('hit','反应与个性','受击','局部回震后屈膝回稳，脚下位置保持不变。',.1,'.10 回震|.21 下沉|.4 回正'),
 ('death','反应与个性','阵亡 · 散架','失衡屈膝后散落在地，弓随身体滑下。',1.025,'.22 失衡|.67 屈膝|1.025 散架|1.66 落定'),
 ('respawn','反应与个性','复生 · 重组','接续阵亡末帧，骨片逐个归位后重新起身。',1.2,'.38 浮起|1.2 重组|1.6 起身'),
 ('recall','反应与个性','回城 · 祈骨','收弓聚势后凌空举弓，落地收势。此处压缩了回城时间。',2.625,'.76 收弓|1.79 蓄势|2.625 举弓|3.23 落地'),
 ('taunt','反应与个性','挑衅 · 抛颅','取下头颅，抛起再接回，最后确认是否装正。',1.45,'.64 摘颅|1.45 抛起|2.11 接住|2.66 归位'),
]
LOOPS={'idle','ready','move','walk','sprint','strafe_left','strafe_right','aim','guard'}
FPS=40
def check_states(clips):
    # Compare rotations up to the antipodal quaternion sign.
    index={c['id']:c for c in clips}
    def connect(a,b,at=-1,to=0):
        for n in set(index[a]['tracks']) | set(index[b]['tracks']):
            if n in ('arrow','bone_blade','rain_arrow'):continue
            def pose(c,i):
                samples=index[c]['tracks'].get(n)
                return samples[i] if samples else [0,0,0,0,0,0,1,1,1,1]
            x,y=pose(a,at),pose(b,to)
            assert max(abs(x[k]-y[k]) for k in (0,1,2,7,8,9))<1e-4,(a,b,n)
            assert abs(sum(x[k]*y[k] for k in range(3,7)))>.99999,(a,b,n)
    for key in ('attack','attack2','crit','q','w','e','r','rapid','scan','hit','recall','taunt'):
        connect('idle',key)
        connect(key,'idle')
    connect('draw_in','aim')
    connect('aim','release')
    connect('w','guard',index['w']['contact'])
    connect('guard','counter')
    connect('counter','idle')
    connect('death','respawn')
    connect('respawn','idle')

def check_nocks(key,frames,bones):
    """Check actual sockets rather than assuming two IK targets were reached."""
    from motions import skeleton_solo as archer
    from motions.archery import dot, length, sub
    from motions.skeleton_reactions import _world
    if key=='rapid':
        shots=archer.RAPID
    elif key in archer.SHOTS:
        shots=(archer.SHOTS[key],)
    else:
        shots=()
    release={round(s*FPS) for s in shots}
    for i,frame in enumerate(frames):
        if i not in release and key not in ('ready','aim'):
            continue
        w=_world(bones,frame)
        gap=length(sub(w['right_hand'][0],w['arrow'][0]))
        assert gap<.001 and frame['arrow'][6]==1,(key,i+1,'nock',gap)
        if i in release or key=='aim':
            skew=dot(w['weapon'][1][2],w['left_forearm'][1][1])
            assert abs(skew)<math.sin(math.radians(1)),(key,i+1,'bow angle',skew)

def generate():
    from compose import build,quat,OUT
    from motions import skeleton_solo as archer, skeleton_gaits, skeleton_reactions
    source=json.loads((OUT/'final/skeleton.json').read_text('utf8'))
    durations=archer.DURATIONS|skeleton_gaits.DURATIONS|skeleton_reactions.DURATIONS
    assert {s[0] for s in STATES}==set(durations)
    b=build('skeleton')['bones']
    archer.equip(b)
    clips=[]
    for i,(key,group,name,cue,peak,marks) in enumerate(STATES):
        count=round(durations[key]*FPS)
        data=({k:v for k,v in source['clips'][i].items() if k!='tracks'} if i<7 else
              dict(id=key,skillId=key,logicContact=0,logicDuration=0))
        assert data['id']==key
        if 3<=i<=6:name=data['name']
        if key in ('guard','counter','rapid'):data['skillId']=source['clips'][5 if key=='rapid' else 4]['skillId']
        points=[dict(frame=round(float(s)*FPS)+1,label=n) for s,n in (pair.split(' ',1) for pair in marks.split('|'))]
        assert all(1<=p['frame']<=count+1 for p in points)
        frames=[archer.sample('skeleton',key,f/count,b) for f in range(count+1)]
        check_nocks(key,frames,b)
        tracks={}
        active=set().union(*frames)
        assert not active-set(b),active-set(b)
        for bone in b:
            if bone not in active:continue
            track=tracks[bone]=[]
            for f in frames:
                val=list(f.get(bone,(0,0,0)))
                assert len(val) in (3,6,9)
                val+=[0,0,0,0,0,0,1,1,1][len(val):]
                q=quat(*val[:3])
                if track and sum(x*y for x,y in zip(q,track[-1][3:7]))<0:q=[-x for x in q]
                v=[round(x,6) for x in (*val[3:6],*q,*val[6:])]
                assert all(map(math.isfinite,v))
                track.append(v)
            if key in LOOPS:assert track[0]==track[-1],(key,bone)
        data.update(name=name,group=group,cue=cue,marks=points,loop=key in LOOPS,tracks=tracks,
                    fps=FPS,frames=count+1,contact=-1 if peak<0 else round(peak*FPS))
        clips.append(data)
    check_states(clips)
    for d in ('raw','blend','final'):(DEST/d).mkdir(parents=True,exist_ok=True)
    (DEST/'raw/skeleton.json').write_text(json.dumps(dict(id='skeleton',name='骷髅射手',bones=b,clips=clips),
         ensure_ascii=False,allow_nan=False,separators=(',',':')),'utf8')
    print('Skeleton:',len(clips),'clips,',sum(c['frames'] for c in clips),'frames')

def publish(directory=DEST,studio_link=''):
    from publish import icon,guide,ASSETS,compact,b64,gzip
    src=json.loads((DEST/'final/skeleton.json').read_text('utf8'))
    clips=src['clips']
    src['clips']=clips[:7]
    guide('skeleton',src)
    src['clips']=clips
    for i,c in enumerate(clips):
        if i in (4,5) or c['id'] in ('counter','rapid','guard'):
            c['effect']=clips[5 if c['id']=='rapid' or i==5 else 4]['effect']
        c['icon']=icon(ASSETS/'textures/item/skill/skeleton'/(c['skillId']+'.png'))
        if i==2:c['icon']=icon(ASSETS/'textures/item/basic/skeleton.png') or icon(ASSETS/'textures/item/weapon/skeleton/attack.png')
        for k,samples in c['tracks'].items():
            if samples.count(samples[0])==len(samples):c['tracks'][k]=samples[:1]
    bundle=compact({'skeleton':b64(gzip.compress(compact(src).encode(),compresslevel=6,mtime=0))})
    script='const SKELETON_STUDIO=true,CATALOG={skeleton:{name:"骷髅射手",style:"archery",batch:0}},LIST=[["skeleton"]],BUNDLES='+bundle+';'
    script+='\nconst SKELETON_BLEND="'+b64((DEST/'blend/skeleton.blend').read_bytes())+'";'
    read=lambda f:(LAB/f).read_text('utf8')
    page=read('review.html').replace('<!--STUDIO_LINK-->',studio_link)
    lib='/*'+(ROOT/'three.LICENSE').read_text('utf8')+'*/\n'+(ROOT/'three.min.js').read_text('utf8')
    sources={'LIB':lib,'DATA':script,'EDITOR_CSS':read('pose_editor.css'),'SKELETON_CSS':read('skeleton_view.css'),
            'SKELETON_JS':read('skeleton_view.js')+'\n'+read('skeleton_export.js'),'POSE_EDITOR':'\n'.join(map(read,('bone_labels.js','pose_ik.js','pose_editor.js')))}
    for k,v in sources.items():
        marker='/*'+k+'*/'
        assert marker in page,k
        page=page.replace(marker,v)
    (directory/'MobArena-Motion.html').write_text(page,'utf8')
    print('Preview:',directory/'MobArena-Motion.html')

if __name__=='__main__':
    if sys.argv[1:]==['blend']:
        import blend
        blend.OUT=DEST
        blend.build('skeleton')
    elif sys.argv[1:]==['viewer']:
        sys.argv[1:]=[str(DEST)]
        publish()
    else:generate()
