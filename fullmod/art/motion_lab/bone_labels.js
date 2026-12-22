// Labels are relative to the character's own left and right. Keep the
// original bone ID for every transform, including names that look numeric.
const motionBoneInfo = (() => {
  // Main pivots belong to articulated chains. A hand, its weapon, arrow and
  // both bow limbs can share a pivot; reserve that handle for the hand.
  const primary = {
    root:'整体', hips:'骨盆', chest:'胸腰', body:'躯干', abdomen:'腹部',
    neck:'颈部', neck_base:'颈根', neck_upper:'上颈', head:'头部',
    arm:'上臂', forearm:'前臂', hand:'手腕', leg:'大腿', shin:'小腿', foot:'脚踝',
    front_leg:'前腿', leg_front:'前腿', hind_leg:'后腿', leg_rear:'后腿',
    front_elbow:'前肘', hind_elbow:'后腿关节', hind_hock:'后腿跗关节',
    front_knee:'前膝', leg_front_knee:'前膝', front_leg_knee:'前膝',
    hind_knee:'后膝', leg_rear_knee:'后膝', hind_leg_knee:'后膝',
    front_ankle:'前踝', hind_ankle:'后踝', front_paw:'前掌', hind_paw:'后掌',
    front_hoof:'前蹄', hind_hoof:'后蹄', front_leg_pad:'前足垫', hind_leg_pad:'后足垫',
    leg_front_pad:'前足垫', leg_rear_pad:'后足垫',
    mount:'坐骑整体', spider_leg:'步足', spider_knee:'足膝', spider_ankle:'足踝',
    knee:'足膝', claw:'足爪', segment:'体节', tail:'尾节', tail_base:'尾根',
    tail_center:'中尾', tail_fin:'尾鳍', wing:'翼根', wingtip:'翼尖',
    wing_elbow:'翼肘', wing_wrist:'翼腕', wing_rear:'后翼根',
    stinger_base:'尾针根部', gel_arm:'凝胶臂', gel_palm:'凝胶掌',
    layer:'岩层', basalt_fist:'岩拳', tentacle:'触须根部', rod:'烈焰棒'
  };
  const secondary = {
    drum:'转轮弹仓', chamber:'弹芯', sleeve:'炮管套筒', sleeve_tip:'伸缩炮口', sleeve_bolt:'套件侧栓',
    lever:'上膛杆', bolt:'弩矢', bolt_left:'左侧短箭', bolt_right:'右侧短箭', bolt_heavy:'红金火箭', smoke_ball:'烟幕弹',
    weapon:'武器', bow_upper:'上弓臂', bow_lower:'下弓臂', bow_string:'弩弦',
    bow_string_top:'上弓弦', bow_string_bottom:'下弓弦', arrow:'箭矢', bone_blade:'回旋骨镖',rain_arrow:'骨箭雨',
    coin:'金币', shadow_brick:'影砖', bottle:'药瓶', flask:'药壶', codex:'法典',
    standard:'战旗', ominous_banner:'灾厄旗', saddle:'鞍座', rein:'缰绳',
    horn:'角', horn_base:'角根', ear:'耳朵', jaw:'下颌', horse_jaw:'下颌',
    horse_ear:'耳朵', mandible:'大颚', outer_mandible:'外颚', mouth:'嘴部',
    eye:'眼睛', iris:'虹膜', pupil:'瞳孔', face:'面部', muzzle:'口鼻',
    antenna:'触角', spinnerets:'纺器', spinneret:'吐丝口', venom_sac:'毒囊',
    palp:'须肢', stinger:'尾针', fin:'鳍', sail:'背鳍', tentacle_mid:'触须中段',
    tentacle_tip:'触须末端', ribcage:'胸腔', core:'核心', star_core:'星核',
    heart_core:'心核', shell:'外壳', spiral:'螺壳', guard:'护甲', lid:'眼睑',
    cuff:'腕甲', vortex:'旋风', fuse:'引线', powder_tank:'火药罐',
    capacitor_crystal:'储能晶体', mantle:'肩甲', cape_root:'披风根部',
    scarf:'围巾', bubbles:'凝胶气泡组'
  };
  // Detail controls are available in the full list without obscuring the
  // larger handles on a rig with hundreds of trim pieces.
  const detail = {
    fx_flash_gold:'弩口金焰', fx_flash_red:'末发赤焰', fx_cinder:'余烬', fx_wisp:'弩口硝烟',
    fx_burst:'火药爆心', fx_grit:'飞屑', fx_soot:'黑烟',
    hat:'头饰', brim:'帽檐', quiver:'箭袋', quiver_bolt:'备用弩箭', back_quiver:'背部箭袋',
    boot:'战靴', finger:'手指', thumb:'拇指', pauldron:'肩铠', ornament:'饰品',
    clasp:'搭扣', buckle:'腰扣', collar:'衣领', lapel:'衣襟', necklace:'项链', pendant:'坠饰',
    hip_kelp:'腰部海草', chest_edge:'胸甲边', chest_lower_edge:'胸甲下沿', back_kelp:'背部海草',
    drowned_shell:'背甲', face_kelp:'面部海草', great_coral_base:'主珊瑚根', great_coral_tip:'主珊瑚尖',
    great_coral_fork:'主珊瑚枝', lesser_coral_base:'小珊瑚根', lesser_coral_tip:'小珊瑚尖',
    lesser_coral_fork:'小珊瑚枝', waist_coral_base:'腰珊瑚根', waist_coral_tip:'腰珊瑚尖',
    waist_coral_fork:'腰珊瑚枝', void_fin_base:'虚空鳍根', void_fin_tip:'虚空鳍尖',
    void_collar:'虚空领', void_lapel:'虚空衣襟', void_lapel_trim:'衣襟镶边', void_rune:'虚空符文',
    void_finger:'指节', void_thumb:'拇指', void_boot_gem:'靴宝石', void_rear_center_tail:'后衣尾',
    void_back_fissure:'背部裂隙', void_coat_front:'前衣片', void_coat_edge_front:'前衣边',
    void_seam_front:'前衣缝', void_coat_back:'后衣片', void_coat_edge_back:'后衣边', void_seam_back:'后衣缝',
    insignia:'徽记', ragged_skirt:'破裙摆', vine_top:'藤根', vine_tip:'藤尖', golem_leaf_front:'前叶',
    golem_vine_back:'背藤', golem_leaf_back:'背叶', golem_shoulder_vine:'肩藤', poppy:'虞美人花',
    poppy_sepal:'花萼', bastion:'臂盾', ivy:'常春藤', mutant_brow:'眉骨', mutant_tusk:'獠牙',
    mutant_vest_lapel:'背心衣襟', mutant_lapel_buckle:'衣襟扣', scale:'鳞甲', mutant_finger:'变异指节',
    mutant_thumb:'拇指', osteophyte:'骨刺', ossified_nail:'骨爪',
    sling:'吊带', crossbow_sling:'弩带', trade_purse:'金袋', trade_coin:'备用金币', bolt_nock:'弩箭尾',
    tusk:'獠牙', chest_rail:'胸甲护栏', cape:'披风', cape_lower:'下披风', cape_lower_hem:'下摆',
    cape_lower_seam:'下披风缝', cape_unpitch:'披风俯仰', cape_unyaw:'披风偏转', cape_unroll:'披风侧倾',
    cape_sheet:'披风布片', cape_fold:'披风褶边', furnace_fin:'熔炉散热片', forge_mask:'锻造面甲',
    forge_tusk:'锻造护牙', rear_harness:'背带', ammunition_band:'弹带', finale_cartridge:'终弹',
    powder_pouch:'火药袋', smoke_tin:'烟罐', coat:'外衣', banner_pole:'旗杆', tasset:'腿甲',
    frost_hood:'冰霜兜帽', ice_mantle:'霜肩甲', ice_tip:'冰尖', feeler:'感须', rib_inner:'内肋',
    back_rib:'背肋', back_rib_inner:'内背肋', back_clavicle:'后锁骨', knee_trim:'护膝',
    resonator:'共鸣器', sculk_shelf:'幽匿甲片', skull_cheek:'颊骨',
    shoulder_horn_base_front:'前肩角根', shoulder_horn_tip_front:'前肩角尖',
    shoulder_horn_base_back:'后肩角根', shoulder_horn_tip_back:'后肩角尖', chain_front_a:'前链甲',
    chain_front_b:'前链乙', chain_back:'背链', chain_back_drop:'背部垂链', chain_front_link:'前链环',
    chain_rear_link:'后链环', medicine_case:'药匣',
    banner:'旗帜', banner_sigil:'旗纹', banner_rear_fold:'旗后褶', nose_ring:'鼻环', nose_ring_segment:'鼻环节',
    front_toe:'前趾', hind_toe:'后趾', brush:'尾穗', brow:'眉', brow_plate:'眉甲', brow_tip:'眉尖',
    face_embers:'面部火星', sternum_clasp:'胸扣', capacitor_cup:'储能槽', storm_arc_upper:'上电弧',
    storm_arc_middle:'中电弧', storm_arc_lower:'下电弧', storm_arc_upper_segment:'上电弧段',
    storm_arc_middle_segment:'中电弧段', storm_arc_lower_segment:'下电弧段', fuse_smoke:'引线烟雾',
    fuse_flame:'引线火焰', breath_socket:'吐息起点', eye_glow:'眼光', ear_tip:'耳尖', scarf_tail:'围巾末端',
    steel_claw:'钢爪', seam:'熔岩缝', lens:'眼晶', eye_patch:'眼斑', bamboo_sash:'竹腰带',
    taiji_medallion:'太极章', horn_tip:'角尖', horn_ivory:'象牙角', saddle_chain_upper:'上鞍链',
    saddle_chain_lower:'下鞍链', rear_chain:'后链', cheek_chain:'颊链', shoulder_plate:'肩甲片',
    tail_link:'尾链', ram_boss:'撞角甲', yoke:'轭具', horn_collar:'角环', saddle_brace:'鞍架',
    saddle_strap:'鞍带', stirrup:'脚镫', horse_rib:'马肋骨', horse_cheek:'面颊',
    mane_rise:'鬃毛根', mane_fall:'鬃毛末端', breast_trim:'胸带', tail_lock_rise:'尾毛根',
    tail_lock_fall:'尾毛末端', rib:'肋骨', rib_side:'侧肋', head_ridge_single:'头脊根',
    head_ridge_single_fall:'头脊末端', rider_plume:'盔羽根', rider_plume_fall:'盔羽尖',
    rider_pauldron:'骑手肩甲', socket:'嵌槽', spike:'尖刺', rider_cape:'骑手披风',
    rider_cape_bone_edge:'披风骨边', rider_cape_edge:'骑手披风边', pelvis:'髋甲',
    rider_shoulder_spike:'肩甲刺', web:'蛛网', rider_web_spoke:'骑手网辐', rider_web_arc:'骑手网弧',
    rider_quiver:'骑手箭袋', rider_arrow:'骑手备用箭', saddle_rail:'鞍栏', saddle_back:'鞍背',
    mandible_hook:'颚钩', outer_mandible_hook:'外颚钩', spider_link:'足连杆', mount_web_spoke:'网辐',
    mount_web_arc:'网弧', pebbles:'碎石', seed:'凝胶核', digit:'指节', bubble:'凝胶气泡',
    royal_crest:'王冠', crest_prong:'冠尖', shoulder_scale:'肩鳞', antenna_stem:'触角杆',
    antenna_hook:'触角钩', wing_vein:'主翼脉', wing_branch:'主翼支脉', wing_rim:'主翼边',
    wing_rear_vein:'后翼脉', wing_rear_branch:'后翼支脉', wing_rear_rim:'后翼边', leg_upper:'足上段',
    leg_lower:'足下段', pollen:'花粉篮', pollen_bell:'花粉铃', stinger_barb:'尾针倒钩', barb_guard:'倒钩护片',
    needle_sheath:'针鞘', face_fire:'面焰', crown_fire:'冠焰', venom_core:'毒核', sac_rib:'毒囊肋',
    abdomen_silk:'腹丝', abdomen_silk_detail:'腹丝纹', silk_cross:'交叉丝', silk_cross_detail:'交叉丝纹',
    outer_silk:'外丝', outer_silk_detail:'外丝纹', outer_cross_silk:'外横丝', outer_cross_silk_detail:'外横丝纹',
    rear_silk:'后丝', rear_silk_detail:'后丝纹', rear_cross_silk:'后横丝', rear_cross_silk_detail:'后横丝纹',
    silk_crown:'丝冠', fang_base:'毒牙根', fang_tip:'毒牙尖', upper:'上足节', lower:'下足节',
    leg_seta:'足毛', dorsal_spur:'背刺', weed:'海草', weed_front:'前海草', thorn:'刺尖', diadem:'冠饰',
    fin_ray_upper:'上鳍条', fin_ray_lower:'下鳍条', crest:'脊冠', joint_light:'关节光',
    gill:'鳃', mouth_cover:'唇片', mouth_frown:'嘴角', corner:'边角', chain:'锁链',
    tentacle_smoke:'触须烟雾', tear:'泪痕', teardrop:'泪滴', cinder:'余烬',
    wing_leading:'翼前缘', wingtip_leading:'翼尖前缘', wing_spar_inner:'内翼骨', wing_spar_middle:'中翼骨',
    wing_spar_outer:'外翼骨', dorsal:'背鳍骨', tail_feather:'尾羽', falx:'翼刃', pinion:'尾翼羽',
    eye_glow_eye:'眼光', mouth_origin:'口部起点', tabard_front:'前战袍', tabard_back:'后战袍',
    shoulder_spur:'肩刺'
  };

  const humanoids = new Set(('bogged creaking drowned enderman evoker giant husk illusioner iron_golem ' +
    'mutant_zombie parched piglin piglin_brute pillager skeleton skeleton_horse_rider spider_jockey ' +
    'stray vex vindicator warden witch wither_skeleton zombie zombie_villager zombified_piglin').split(' '));
  const weapons = {
    skeleton:'白骨弓', stray:'寒骨弓', bogged:'腐蕈毒吹弓', parched:'赤昼穿云反曲弓',
    illusioner:'万花幻镜弦', spider_jockey:'蛛网骨弓', piglin:'黑石猎弩', pillager:'灾厄连弩',
    drowned:'三叉戟', evoker:'缄誓牙杖', piglin_brute:'守堡金斧', skeleton_horse_rider:'亡骑骨矛',
    vex:'绯痕裂刃', vindicator:'断誓巨斧', witch:'蔷薇蒸馏杖', wither_skeleton:'炭脊石剑',
    zombie_villager:'翡翠秤杖', zombified_piglin:'旧金剑'
  };
  const sign = {left:'左', right:'右'};
  const numbered = new Set(('segment leg knee claw leg_upper leg_lower upper lower spider_leg spider_ankle '+
    'spider_knee spider_link layer front_toe hind_toe tail seam spike thorn vortex bubble finger '+
    'mutant_finger void_finger digit fx_cinder fx_wisp fx_grit fx_soot').split(' '));
  const cache = new Map();

  function resolve(name,hero) {
    const mounted = name.startsWith('m_');
    const raw = mounted ? name.slice(2) : name;
    const tokens = raw.split('_');
    const direction = tokens.filter(t=>t==='left'||t==='right').map(t=>sign[t]);
    const nums = tokens.filter(t=>/^-?\d/.test(t));
    const id = tokens.filter(t=>t!=='left'&&t!=='right'&&!/^-?\d/.test(t)).join('_');
    let priority = Object.hasOwn(primary,id) ? 2 : Object.hasOwn(secondary,id) ? 1 : 0;
    let label = [detail,secondary,primary][priority][id] || id;
    let side = direction.join('');
    let suffix = nums.length ? ' '+nums.map(n=>numbered.has(id) ? Number(n)+1 : n).join('·') : '';
    const idx = Number(nums[0]);

    if(id==='body'&&!mounted&&humanoids.has(hero)) {
      label='躯干外形';priority=0;
    } else if(id==='weapon') {
      label=weapons[hero] || label;
    } else if(id==='leg'&&nums.length) {
      label='步足';
      if(hero==='bee') {
        label=['前足','中足','后足'][idx]; suffix='';
      }
    } else if(id==='tail'&&!nums.length&&!side) {
      label='尾巴';
    } else if(id==='tail'&&idx>=2) {
      priority=1;
    } else if(id==='spinneret'&&nums.length) {
      side=idx<0?'右':'左';suffix='';
    } else if(id==='tentacle'||id.startsWith('tentacle_')) {
      if(hero==='ghast') {
        side=['右','中','左'][idx%3]+['前','中','后'][Math.floor(idx/3)];
        if(idx===4)side='中央';
        suffix='';
      } else if(hero==='zombie_nautilus'){
        side=idx<3?'右':'左';suffix=' '+(idx<3?3-idx:idx-2);
      }
    } else if(id==='rod'||(id==='fin'&&hero==='blaze')) {
      side=['上','中','下'][idx]+'层';
      suffix=' '+(Number(nums[1])+1);
      if(id==='fin')priority=0;
    }

    if((id==='mantle'||id==='scarf')&&nums.length)priority=0;
    if(hero==='wither') {
      if(id==='eye_glow_eye')side=(direction.length===2?direction[0]:'中')+'头'+direction.at(-1);
      if(id==='head')label=side?'头':'中央头部';
      if(!side&&['jaw','mouth_origin'].includes(id))side='中头';
    }
    if(hero==='shulker'&&['lid','shell'].includes(id)){
      label=id==='lid'?'上壳':'下壳';priority=2;
    }
    if(hero==='ghast'&&id==='head'){label='面部';priority=1}
    if(hero==='ghast'&&id==='mouth')priority=2;
    if(hero==='guardian'&&id==='head')label='眼部';
    if(hero==='elder_guardian'&&id==='eye')priority=2;
    if(hero==='killer_rabbit'&&id==='ear')priority=2;
    if(hero==='zombie_nautilus'&&id==='wing')label='侧鳍';
    if(hero==='bee'&&id==='wing')label='前翼根';
    if(hero.startsWith('ender_dragon')&&id==='wingtip')priority=1; // same origin as wing_wrist
    if(['silverfish','endermite'].includes(hero)&&id==='knee')priority=1;
    if(hero==='spider_jockey'&&id==='spider_ankle')priority=1;
    if(mounted&&id==='saddle')label='骑手支点';

    const prefix = mounted ? (hero==='spider_jockey'?'蛛':'马')+'·' : '';
    return {label:prefix+side+label+suffix,priority};
  }
  return (name,hero)=>{
    if(!name)return {label:'未选择',priority:0};
    const id=typeof hero==='string'?hero:hero?.id||'';
    const key=id+'/'+name;
    if(!cache.has(key))cache.set(key,resolve(name,id));
    return cache.get(key);
  };
})();

function boneLabel(name,hero){return motionBoneInfo(name,hero).label}
function bonePriority(name,hero){return motionBoneInfo(name,hero).priority}
