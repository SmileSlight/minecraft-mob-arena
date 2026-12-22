// Batch 2 extended Chinese labels for custom procedural props and skill FX bones.
(()=>{
  const extra={
    fx_burst:'爆裂核心', fx_flash_main:'主能量闪光', fx_flash_alt:'副能量闪光',
    fx_flash_gold:'金焰闪光', fx_flash_red:'赤焰闪光', fx_flash_void:'虚空闪光',
    fx_flash_jade:'青焰闪光', fx_web:'蛛网实体', fx_web_trap:'捕猎网阱',
    fx_web_band:'狩猎网带', fx_web_line:'缚魂蛛丝', fx_decoy:'蜕壳假身',
    fx_spear:'飞出骨矛', fx_lance_wave:'外环矛气', fx_shockwave:'冲击波环',
    fx_sand_ring:'沙暴坠环', fx_sand_tent:'护驾沙帐', fx_sand_shield:'驼铃沙盾',
    fx_slash_l:'左爪斩弧', fx_slash_r:'右爪斩弧', fx_blood_ring:'血雾光环',
    fx_taiji:'太极劲环', fx_bamboo_0:'翠竹柱 1', fx_bamboo_1:'翠竹柱 2',
    fx_bamboo_2:'翠竹柱 3', fx_bamboo_3:'翠竹柱 4', fx_bamboo_4:'翠竹柱 5',
    fx_bamboo_5:'翠竹柱 6', fx_horn_wave:'崩山角浪', fx_ghost_hoof:'磷火蹄环',
    fx_crystal_l:'左末影水晶', fx_crystal_r:'右末影水晶', fx_fireball:'终界龙火弹',
    fx_acid_pool:'紫酸火海', fx_beam:'能量光束', fx_beam_b:'折射光束',
    fx_pollen:'金蜜花粉', fx_flower:'芳林花圃', fx_worker_0:'护巢工蜂 1',
    fx_worker_1:'护巢工蜂 2', fx_worker_2:'护巢工蜂 3', fx_stardust:'催眠星尘',
    fx_wing_arc:'夜幕翼刃弧', fx_tear_ball:'冥火泣弹', fx_wail_ring:'哀嚎魂阵',
    fx_reef_0:'神殿礁柱 1', fx_reef_1:'神殿礁柱 2', fx_reef_2:'神殿礁柱 3',
    fx_reef_3:'神殿礁柱 4', fx_vortex:'深海漩眼', fx_skull_c:'中黑颅弹',
    fx_skull_l:'左黑颅弹', fx_skull_r:'右黑颅弹', fx_bone_shield:'焦骨护障',
    fx_anchor:'深海夺命锚', fx_chain:'锚链光束', fx_pearl:'珠母摇篮',
    fx_jet:'逆流高压水柱', fx_gel_drop:'活性遗胶', fx_springboard:'奇趣弹床',
    fx_lava_wave:'玄武震波', fx_lava_vent:'推进赤流脉', fx_caldera:'熔渊火山口',
    fx_mini_0:'分裂小熔核 1', fx_mini_1:'分裂小熔核 2', fx_mini_2:'分裂小熔核 3',
    fx_bullet:'坠星螺弹', fx_antigrav:'反重力环', fx_grav_well:'重力井',
    fx_venom_sac:'剧毒蛛囊', fx_spiderling_0:'矿蛛幼蛛 1', fx_spiderling_1:'矿蛛幼蛛 2',
    fx_needle:'折射虚空针', fx_void_slash:'终末寄噬斩', fx_portal_a:'蛀石暗道口 A',
    fx_portal_b:'蛀石暗道口 B', fx_masonry:'掀砖石块', fx_fault:'地脉断层',
  };
  const origLabel=window.boneLabel;
  const origPrio=window.bonePriority;
  if(typeof origLabel==='function'){
    window.boneLabel=(name,hero)=>extra[name]||origLabel(name,hero);
  }
  if(typeof origPrio==='function'){
    window.bonePriority=(name,hero)=>extra[name]?0:origPrio(name,hero);
  }
})();
