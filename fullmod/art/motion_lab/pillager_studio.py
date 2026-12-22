"""Build a self-contained, editable illager crossbow review from our own rig."""
from pathlib import Path
import json,sys,math
LAB=Path(__file__).resolve().parent
ROOT=LAB.parents[2]/'target/motionlab'
DEST=ROOT/'pillager-v1'
FPS=40
# First seven slots are stable across roster, editor and skill detail cards.
STATES=[
 ('idle','待机与观察','巡哨 · 低持弩',4.8,'弩托压在肋侧，视线先越过肩头，随后肩背才转向。',-1,'1.2 观察|3.4 回望'),
 ('move','移动','持弩跑',.75,'前脚接重，背旗与连弩比腰胯慢半拍。',-1,'0 左脚|.375 右脚'),
 ('attack','四膛连弩','普攻 · 抵肩散射',.75,'三联箭头同时出膛，主箭直飞，两支短箭向左右散开。弹芯收回，转轮进一格。',.225,'.125 抬弩|.225 散射|.325 后坐|.55 复弦'),
 ('q','技能','破甲延时火药矢',2.05,'沉肩送出重矢。视线沿弹道停留，随后火药在远端炸开。',.425,'.175 蓄力|.425 重矢|.75 抵达|1.35 延爆'),
 ('w','技能','窒息缚地黑硝幕',3.15,'左手撤离前把，向外抛出烟罐，收手后重新托弩。',.5,'.15 引臂|.5 脱手|.85 烟幕|1.175 托弩|2.85 消散'),
 ('e','技能','滑步快装',1.1,'压低重心，前脚铲入，滑动中拉动前把。演示台缩短了滑行距离。',.25,'.125 蹬地|.25 滑行|.4 拉栓|.575 复位|.925 收腿'),
 ('r','谢幕礼炮','灾厄谢幕礼炮',6.7,'从腰侧取出套件，推入弩口、回拉侧栓后架稳。第四炮后拔下套件抛出。',1.65,'.275 取件|.8 安装|.975 拉栓|1.35 架稳|1.65 第一炮|2.45 第二炮|3.3 第三炮|4.3 第四炮|5.7 拔出|5.85 抛开|6.525 满膛'),
 ('ready','待机与观察','战斗待机',2.6,'前脚向外，双肘张开，弩口随呼吸小幅摆动。',-1,'.65 吸气|1.95 呼气'),
 ('inspect','待机与观察','检查弹膛',3.15,'转腕侧看四膛，拨动拉柄，再抬眼确认前方。',1.5,'.6 侧弩|1.5 验膛|2.35 抬眼'),
 ('walk','移动','负重慢行',1.2,'减速时加长双脚交接的时间，弩口低垂。',-1,'0 左脚|.6 右脚'),
 ('sprint','移动','压肩疾行',.6,'高速时上身前倾，短暂腾空，双臂把弩压近身侧。',-1,'0 左脚|.3 右脚'),
 ('strafe_l','移动','向左横移',.85,'左脚先开，右脚跟进，视线保持在正前。',-1,'0 跨步|.425 跟步'),
 ('strafe_r','移动','向右横移',.85,'右脚先开，左脚跟进，弩口守住目标。',-1,'0 跨步|.425 跟步'),
 ('hip','四膛连弩','普攻 · 腰射',.75,'髋部先转，弩身横倾，借腰侧的支撑接住后坐。',.2,'.2 散射|.3 卸力|.5 上弦'),
 ('last','四膛连弩','第四发 · 破阵',1.2,'把重心移到前脚后击发红金火箭，肩胛向后让出余量。',.35,'.15 踏稳|.35 末发|.5 震退|.825 空膛'),
 ('reload','四膛连弩','空仓换弹',1.9,'倾弩露出弹膛，手掌推入新弹匣，转正再拉动前把。',.925,'.325 开膛|.925 换匣|1.4 拉栓|1.75 满仓'),
 ('barrage','四膛连弩','四发与换弹',4.4,'前三发装填三联箭头，每隔 0.75 秒散射一次。第四发换成红金火箭，随后用 1.9 秒补弹。',2.5,'.25 一|1 二|1.75 三|2.15 火箭上膛|2.5 末发|2.9 空膛|3.425 换匣|4.4 装填完成'),
 ('slide_attack','技能','滑步接强化射击',1.55,'演示满仓滑步后的强化普攻，刹停再开火。',.825,'.125 滑步|.5 架弩|.825 强化射击|1.175 回稳'),
 ('deploy','谢幕礼炮','装管与架炮',1.35,'左手从腰侧取出套件，套进弩口，拉栓锁定。收手托弩，右膝沉地。',.975,'.275 取件|.58 对正|.8 安装|.975 拉栓|1.35 架稳'),
 ('aim','谢幕礼炮','屏息待发',2.4,'视线越过炮管，托弩的手腕只随呼吸轻动。',-1,'.6 吸气|1.8 屏息'),
 ('track','谢幕礼炮','扇面转向',2.2,'以腰为轴，眼睛带动肩线，在扇形内左右扫视。',-1,'.55 左界|1.65 右界'),
 ('fire','谢幕礼炮','单炮 · 复瞄',.8,'前臂承力，肩背后让，回到同一个瞄准点。',.125,'.125 击发|.225 后坐|.6 复瞄'),
 ('finale','谢幕礼炮','第四炮 · 终奏',1.2,'火箭上膛后沉肩压弩，末炮抬高弩口，再把重量送回前膝。',.325,'.175 压弩|.325 终炮|.45 峰值|.975 余震'),
 ('stow','谢幕礼炮','拔管与补弹',1.7,'回拉侧栓解锁，缩回延长管，拔出后向左抛开。',.85,'.4 解锁|.7 拔出|.85 抛开|1.375 落地|1.525 补满'),
 ('cancel','谢幕礼炮','提前收炮',3.5,'架炮后没有开火，主动解锁，拔下套件抛开。',2.65,'.8 安装|.975 拉栓|1.35 架稳|1.8 解除|2.5 拔管|2.65 抛开'),
 ('to_run','谢幕礼炮','收炮接跑动',3.5,'套件甩出后蹬地起身，左手回到托弩的位置。',2.9,'.8 安装|1.35 架稳|2.5 拔管|2.65 抛开|2.9 蹬地|3.4 跑动'),
 ('hurt','反应与个性','受击',.625,'肩膀偏向受击侧，双脚留在原地，视线迅速找回敌人。',.1,'.1 受击|.275 卸力'),
 ('stun','反应与个性','眩晕',1.9,'手腕失力，旗杆延迟晃动。回神后由腰向上恢复支撑。',.225,'.225 失衡|1.4 回神'),
 ('death','反应与个性','倒地',1.975,'膝盖先失力，再向侧面倒下，武器随手落地。',1.325,'.4 屈膝|1.325 触地|1.75 静止'),
 ('revive','反应与个性','起身',2.15,'从倒地姿势收腿，抬起肩膀，前脚踏稳后站起。',1.25,'.35 抬头|1.25 支撑|1.9 站稳'),
 ('recall','反应与个性','回城 · 归队',3.8,'收弩转身，向后方点头示意，再转回警戒姿态。',2,'.7 回望|1.55 转身|2 致意|3.3 归位'),
 ('taunt','反应与个性','挑衅 · 亮膛',2.65,'挑眉抬颏，把弹膛偏向对手，最后用力扣回握把。',1.1,'.55 亮膛|1.1 挑眉|2.025 扣回')
]
LOOPS={'idle','ready','move','walk','sprint','strafe_l','strafe_r','aim','track'}
SKILLS={k:'r' for k in 'deploy aim track fire finale stow cancel to_run'.split()}|{'slide_attack':'e'}

def check(clips):
    table={c['id']:c for c in clips}
    def link(a,b):
        for key in set(table[a]['tracks'])|set(table[b]['tracks']):
            # Magazine phase belongs to the firing sequence, not the body loop.
            if key in ('arrow','bolt_left','bolt_right','bolt_heavy','drum') or key.startswith('chamber_'):continue
            def pose(name,i):
                return table[name]['tracks'].get(key,[[0,0,0,0,0,0,1,1,1,1]])[i]
            x,y=pose(a,-1),pose(b,0)
            assert max(abs(x[i]-y[i]) for i in (0,1,2,7,8,9))<1e-4,(a,b,key,x,y)
            assert abs(sum(x[i]*y[i] for i in range(3,7)))>.99999,(a,b,key)
    for k in LOOPS:link(k,k)
    for k in 'attack q w e r hip last reload barrage slide_attack inspect cancel hurt stun recall taunt'.split():
        link('idle',k)
        link(k,'idle')
    link('idle','to_run')
    link('to_run','move')
    seq='idle deploy aim track fire finale stow idle death revive idle'.split()
    for a,b in zip(seq,seq[1:]):link(a,b)

def generate():
    from compose import build,quat
    from motions import pillager
    source=json.loads((ROOT/'final/pillager.json').read_text('utf8'))
    b=build('pillager')['bones']
    pillager.equip(b)
    clips=[]
    for i,(key,group,name,duration,cue,peak,marks) in enumerate(STATES):
        count=round(duration*FPS)
        data=({k:v for k,v in source['clips'][i].items() if k!='tracks'} if i<7 else
              dict(id=key,skillId=key,logicContact=0,logicDuration=0))
        assert data['id']==key
        if 3<=i<=6:name=data['name']
        if key in SKILLS:data['skillId']=next(c['skillId'] for c in clips if c['id']==SKILLS[key])
        points=[dict(frame=round(float(s)*FPS)+1,label=n) for s,n in (pair.split(' ',1) for pair in marks.split('|'))]
        assert all(1<=p['frame']<=count+1 for p in points)
        frames=[pillager.sample(b,key,f/FPS,duration) for f in range(count+1)]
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
        data.update(name=name,group=group,cue=cue,marks=points,loop=key in LOOPS,tracks=tracks,
                    fps=FPS,frames=count+1,contact=-1 if peak<0 else round(peak*FPS))
        clips.append(data)
    check(clips)
    for d in ('raw','blend','final'):(DEST/d).mkdir(parents=True,exist_ok=True)
    (DEST/'raw/pillager.json').write_text(json.dumps(dict(id='pillager',name='掠夺者',bones=b,clips=clips),
         ensure_ascii=False,allow_nan=False,separators=(',',':')),'utf8')
    print('Pillager:',len(b),'bones,',len(clips),'clips,',sum(c['frames'] for c in clips),'frames')

def publish(directory=DEST,studio_link=''):
    from publish import icon,guide,ASSETS,compact,b64,gzip
    src=json.loads((DEST/'final/pillager.json').read_text('utf8'))
    clips=src['clips']
    src['clips']=clips[:7]
    guide('pillager',src)
    src['clips']=clips
    for i,c in enumerate(clips):
        if c['id'] in SKILLS:c['effect']=next(a['effect'] for a in clips if a['id']==SKILLS[c['id']])
        c['icon']=icon(ASSETS/'textures/item/skill/pillager'/(c['skillId']+'.png'))
        if i==2:c['icon']=icon(ASSETS/'textures/item/basic/pillager.png') or icon(ASSETS/'textures/item/weapon/pillager/attack.png')
        for k,samples in c['tracks'].items():
            if samples.count(samples[0])==len(samples):c['tracks'][k]=samples[:1]
    bundle=compact({'pillager':b64(gzip.compress(compact(src).encode(),compresslevel=6,mtime=0))})
    script="""const SKELETON_STUDIO=true,STUDIO_HERO='pillager',CATALOG={pillager:{name:"掠夺者",style:"archery",batch:0}},LIST=[["pillager"]],BUNDLES="""+bundle+';'
    script+='\nconst SKELETON_BLEND="'+b64((DEST/'blend/pillager.blend').read_bytes())+'";'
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
        blend.build('pillager')
    elif sys.argv[1:]==['viewer']:
        sys.argv[1:]=[str(DEST)]
        publish()
    else:generate()
