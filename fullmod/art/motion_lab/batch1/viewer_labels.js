// Localized display names only. Edits always serialize the original, unique IDs.
const batchLabel=(()=>{
 const body={
   breath_sac:'储气囊',reed_cheek:'鼓腮',grip:'握柄手指',hammer:'击锤',sun:'副手火铳',
   hem:'袍角',ratchet:'棘轮',stowed_axe:'背负战斧',knuckle:'指节',hinge:'关节铰链',
   twig:'枝指',mantle_front:'前披肩',mantle_back:'后披肩',oath_gem:'誓约石',
   crown:'杖冠',balance:'秤梁',pan_outer:'外秤盘',pan_inner:'内秤盘',
   phosphor_nozzle:'磷火喷口',throat:'喉部',ember:'余焰',storm_talons:'电爪',
   gate:'焰门',streamer:'飘带',wrist:'腕部'
 };
 const effect={
   chain:'锁链',charge:'蓄力',flying_lance:'飞矛',seed:'种子',crown:'菌盖',dart:'毒镖',
   dropped_reed:'抛落吹管',flask:'药剂',flask_air:'飞行药剂',flash:'闪光',rain:'落弹',
   slug:'铳弹',vent:'枪口硝烟',box:'匣体',echo:'幻影',flight:'飞刃',sentinel:'守卫',
   thread:'丝线',wisp:'微光',chip:'碎片',gilt:'金屑',guard:'护盾',pearl:'珍珠',
   duel_arc:'斩弧',duel_chip:'碎屑',duel_fault:'断层',duel_fence:'障壁',fault:'裂谷',
   seal:'封印',arc:'弧光',circle:'圆环',edge:'刃光',eyes:'眼光',loose:'散落物',
   spray:'飞溅',cut:'斩痕',eye:'眼光',grave:'墓冢',grit:'沙砾',ridge:'土脊',
   sink:'沉陷',sun:'日轮',wound:'伤痕',boulder:'巨石',crest:'隆起',plate:'岩板',
   rock:'岩块',crack:'裂痕',debris:'残片',flower:'花朵',lift:'托举',palm:'掌印',
   ripple:'波纹',shield:'护盾',front:'前缘',heart:'心脏',mark:'印记',sonic:'音波',
   tether:'牵引线',bark:'树皮',bit:'碎屑',slash:'爪痕',spire:'尖刺',double:'分身',
   shard:'碎片',bastion:'壁垒',conductor:'引雷',fork:'分叉',surf:'浪涌',bolt:'飞矢',
   burst:'爆裂',covenant:'契约',jaw:'咬合',sprite:'精灵',sprite_wing:'精灵翼',totem:'图腾',
   cauldron:'坩埚',loop:'法环',shot:'飞弹',spark:'火花',vial:'药瓶',emerald:'绿宝石',
   guard_a:'前护盾',guard_b:'后护盾',cinder:'余烬',decoy:'诱饵',drop:'液滴',pitch:'磷火',
   sickle:'镰刃',siphon:'吸取',wail:'啸声',claw:'爪痕',fangs:'獠牙',fracture:'裂缝',
   jump:'跃起',pulse:'脉冲',sigil:'符印',strike:'打击',brow:'眉光',chest:'胸光',
   cross:'交叉斩',plume:'羽流',soul:'灵魂',stream:'流光',ember:'余火',puff:'烟团',
   smoke:'烟气',blade:'风刃',column:'气柱',incoming:'来流',return:'回流',wake:'尾迹',
   wall:'风墙',windcore:'风核'
 };
 return (name,hero)=>{
   if(name==='weapon')return CATALOG[studioHero].weapon;
   const fx=name.startsWith('fx_'),parts=name.replace(/^fx_/,'').replace(/([a-z])(-?\d+)/g,'$1_$2').split('_');
   const side=parts.includes('left')?'左':parts.includes('right')?'右':'';
   const numbers=parts.filter(p=>/^-?\d+$/.test(p));
   const tag=parts.filter(p=>!['left','right',...numbers].includes(p)).join('_');
   const label=(fx?effect:body)[tag];
   if(!label)return boneLabel(name,hero);
   return (fx?'特效 · ':'')+side+label+(numbers.length?' '+numbers.join('·'):'')
 }
})();
