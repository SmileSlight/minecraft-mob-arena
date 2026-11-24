"""Reproducible authoring recipe for the 26-kit status redesign, not a startup migration.

The resulting professions.json is the editable source of truth. Run this recipe only
when intentionally restoring the stock v2 design; it replaces those kit fields.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "mob-core/src/main/resources/professions.json"


def fx(kind, target="enemy", key=None, amount=None, **fields):
    value = {"type": kind, "target": target}
    if key is not None:
        value["key"] = key
    if amount is not None:
        value["amount"] = amount
    value.update(fields)
    return value


def state(key, target="enemy", duration=None, strength=None, **fields):
    if duration is not None:
        fields["duration"] = duration
    return fx("buff", target, key, strength, **fields)


def hurt(amount, per=0, ad=0, ap=0, kind="physical", **fields):
    return fx("damage", key=kind, amount=amount, perRank=per, adRatio=ad, apRatio=ap, **fields)


def has(key, count=1, subject="target"):
    return {"type": "buff", "subject": subject, "key": key, "value": count}


def recent(key, age=1, subject="self"):
    return {"type": "effect", "subject": subject, "key": key, "value": age}


def low(value, subject="target"):
    return {"type": "health_below", "subject": subject, "value": value}


def all_of(*conditions):
    return {"type": "all", "children": list(conditions)}


def not_(condition):
    return {"type": "not", "children": [condition]}


def soil(tag, subject="self"):
    return {"type": "surface_tag", "subject": subject, "key": "mobarena:roster/" + tag}


def visual(key, target="enemy"):
    return fx("visual", target, key)


def heal(amount, per=0, ap=0, target="self", **fields):
    return fx("heal", target, amount=amount, perRank=per, apRatio=ap, **fields)


def shield(amount, per=0, ap=0, target="self", duration=40, **fields):
    return fx("shield", target, amount=amount, perRank=per, apRatio=ap, duration=duration, **fields)


def function(key, target="self", **fields):
    return fx("function", target, "mobarena:skills/" + key, **fields)


def remove(key, target="self", **fields):
    return fx("remove_buff", target, key, **fields)


def define_states(catalog):
    # Shared mechanic IDs keep cross-profession counterplay and UI/VFX consistent.
    standard = [
        ("slow", "减速", "debuff", .3, 24, "ICE", "#79BFEA", 40, True, "移动速度按强度比例降低；多个来源取当前最强，强短结束后弱长仍可继续。"),
        ("root", "禁锢", "debuff", 0, 16, "IRON_CHAIN", "#C1D9E8", 75, True, "锁住水平移动，仍可转向、普攻和使用非位移技能。"),
        ("tether", "缠绕", "debuff", 0, 24, "COBWEB", "#DBDFB8", 78, True, "固定水平位置并禁止位移技能；不同于只限制走路的减速。"),
        ("grounded", "残废", "debuff", .25, 30, "COBWEB", "#9FAFA5", 65, True, "降低移动速度并禁止冲刺、后跳与瞬移类技能，仍可走路及施放其他技能。"),
        ("stun", "眩晕", "debuff", 0, 14, "GLOWSTONE_DUST", "#F5D25E", 85, True, "无法主动移动、普攻或施法。"),
        ("silence", "沉默", "debuff", 0, 20, "ECHO_SHARD", "#527EBD", 72, True, "禁止全部主动技能，移动与普通攻击不受影响。"),
        ("disarm", "缴械", "debuff", 0, 20, "IRON_NUGGET", "#D0CED7", 70, True, "禁止职业普通攻击，仍可移动与使用技能。"),
        ("suppression", "压制", "debuff", 0, 24, "NETHERITE_SCRAP", "#6F778C", 100, False, "锁住行动，穿过免控与魔免；普通净化不能解除，无敌会阻止新压制。"),
        ("airborne", "击飞", "debuff", .65, 12, "FEATHER", "#E2F1F0", 88, False, "施加向上初速度，期间禁止主动移动、普攻和施法；时长不受韧性缩短。"),
        ("grab", "抓取", "debuff", 1.2, 10, "LEAD", "#B9A790", 90, False, "短暂拉至施法者前方的安全位置，期间失去行动；遇障碍或传送取消不强塞入方块。"),
        ("charm", "魅惑", "debuff", 0, 12, "PINK_DYE", "#F7A9CB", 82, True, "不能普攻或施法，强制缓慢走向施法者。"),
        ("fear", "恐惧", "debuff", 0, 12, "SOUL_SAND", "#806CA9", 82, True, "不能普攻或施法，强制缓慢背离施法者。"),
        ("taunt", "嘲讽", "debuff", 0, 18, "RED_DYE", "#E87863", 83, True, "强制接近并尝试普通攻击施法者，不能主动施法。"),
        ("sleep", "睡眠", "debuff", 0, 40, "BLUE_DYE", "#8B9BDA", 84, True, "失去行动；下一次成功的直接伤害解除睡眠，持续伤害不唤醒。"),
        ("blind", "致盲", "debuff", 0, 20, "INK_SAC", "#393C65", 68, True, "普通攻击无法命中；主动技能仍可使用，不自动施加原版失明黑屏。"),
        ("weaken", "虚弱", "debuff", .2, 50, "GRAY_DYE", "#9AA79D", 52, True, "所有输出伤害按强度比例降低。"),
        ("grievous", "重伤", "debuff", .4, 60, "FERMENTED_SPIDER_EYE", "#BC4858", 64, False, "受到的治疗与新增护盾按强度比例减少；已有护盾不消失，100%为禁疗禁新盾。"),
        ("attack_slow", "攻速减缓", "debuff", .25, 40, "PRISMARINE_SHARD", "#9CBBB4", 50, True, "普通攻击速度按强度比例降低，不伪装成挖掘速度减益。"),
        ("ignite", "引燃", "debuff", 14, 40, "BLAZE_POWDER", "#F49B47", 58, False, "每秒结算由强度指定的魔法持续伤害；入水或原版抗火会提前熄灭。"),
        ("poison", "毒伤", "debuff", 8.4, 80, "SPIDER_EYE", "#70BA63", 60, False, "每层每秒魔法持续伤害，最多四层；只由该毒伤结算时最低保留1HP。"),
        ("wither", "凋零", "debuff", 12, 60, "WITHER_ROSE", "#767084", 61, False, "每秒暗影魔法持续伤害，可以致死；不会遮住数字血条。"),
        ("break_passive", "破坏", "debuff", 0, 40, "CRACKED_STONE_BRICKS", "#BE76B2", 80, False, "暂停被动触发与本人的被动增益，计时仍继续；已经生成的独立机关不会凭空删除。"),
        ("armor_break", "破甲", "debuff", 12, 60, "FLINT", "#D79A6C", 48, False, "降低由强度指定的固定护甲点数，仍受核心抗性下限规则约束。"),
        ("mr_break", "魔抗降低", "debuff", 12, 60, "AMETHYST_SHARD", "#CA91D9", 48, False, "降低由强度指定的固定魔抗点数。"),
        ("resource_drain", "法力流失", "debuff", 4, 40, "LAPIS_LAZULI", "#7991DF", 46, False, "每秒削减强度指定的职业资源；无资源职业不会凭空获得蓝条。"),
        ("mark", "标记", "mark", 0, 60, "GLOW_INK_SAC", "#E9D785", 45, False, "显眼状态提示与发光反馈；职业独有标记另有稳定ID供组合技能读取。"),
        ("haste", "加速", "buff", .15, 40, "SUGAR", "#BCE2BB", 30, False, "按强度比例提高移动速度。"),
        ("attack_haste", "攻速加成", "buff", .25, 60, "ARROW", "#E6D698", 32, False, "按强度比例提高职业普通攻击速度。"),
        ("lifesteal", "吸血", "buff", .18, 60, "ROTTEN_FLESH", "#C2756C", 35, False, "普通攻击物理伤害增加强度比例的生命偷取，受重伤与治疗属性影响。"),
        ("spellvamp", "法术吸血", "buff", .18, 60, "GHAST_TEAR", "#BA94C7", 35, False, "技能魔法伤害增加强度比例的法术吸血，受重伤与治疗属性影响。"),
        ("damage_boost", "增伤", "buff", .15, 40, "BLAZE_ROD", "#F2BA60", 34, False, "全部输出伤害按强度比例提高。"),
        ("exposed", "易伤", "debuff", .15, 40, "REDSTONE", "#DA867D", 54, False, "全部受到伤害按强度比例提高。"),
        ("cc_immune", "免疫控制", "buff", 0, 30, "GOLD_INGOT", "#F4D98A", 95, False, "拒绝除压制之外的控制和强制位移，不免疫正常伤害。"),
        ("magic_immune", "魔免", "buff", 0, 30, "DIAMOND", "#9ED7EA", 96, False, "免疫魔法伤害与常规敌方技能减益；不免疫物理伤害或压制。"),
        ("invulnerable", "无敌", "buff", 0, 6, "NETHER_STAR", "#FFF2CF", 100, False, "拒绝伤害与新控制，通常只用于很短的回避窗口。"),
        ("ethereal", "虚无", "form", .35, 44, "PHANTOM_MEMBRANE", "#B3D8E9", 94, False, "免疫物理伤害且无法普攻，承受额外35%魔法伤害，技能仍可使用。"),
        ("invisible", "隐身", "buff", 0, 24, "ENDER_PEARL", "#9E8CB8", 76, False, "隐藏外观与装备；普攻或施法解除，标记临时揭露，受伤不解除。需MobWardrobe与ProtocolLib，不改变服务器碰撞体。"),
        ("camouflage", "潜行", "buff", 0, 40, "MOSS_BLOCK", "#8FAD86", 74, False, "远距隐藏，敌方五格警戒圈或标记暂时揭露；离开后剩余时间内可再隐藏，攻击或施法解除。需MobWardrobe与ProtocolLib。"),
    ]
    library = catalog["buffs"]
    for key, name, kind, strength, ticks, icon, color, priority, tenacity, description in standard:
        library[key] = {"name": name, "description": description, "kind": kind,
                        "mechanic": key, "strength": strength, "maxStacks": 4 if key == "poison" else 1,
                        "duration": ticks, "stats": {}, "visual": "", "color": color,
                        "icon": icon, "priority": priority, "tenacity": tenacity, "interval": 20}
    marks = {"bone_notch", "dragon_crack", "wither_blight", "sculk_echo",
             "zombified_piglin_grudge", "enderman_offended_060", "piglin_wanted_060"}
    forms = {"dragon_grounded", "enderman_anchor_060", "enderman_court_060",
             "piglin_trade_060", "panda_prone", "piglin_brute_fury", "charged_fuse_060"}
    for key, rule in library.items():
        if key in {entry[0] for entry in standard}:
            continue
        harmful = key in {"exhausted", "elder_fatigue_060", "bee_spent", "blaze_open"}
        kind = "mark" if key in marks else "form" if key in forms else "debuff" if harmful else "buff"
        rule.update(description=rule.get("description", "按本职业技能说明增加或降低列出的属性，到期自动结束。"),
                    kind=kind, mechanic="mark" if key in marks else "none", strength=0,
                    visual="", color="#D8C080" if kind == "mark" else "#B486BE" if kind == "form"
                    else "#CD877E" if harmful else "#8ECEAE", icon="PAPER",
                    priority=55 if kind == "mark" else 40 if kind == "form" else 25,
                    tenacity=False, interval=20)
    library["bone_notch"].update(name="骨刺", maxStacks=1, duration=60, stats={},
                                description="骨桩留下的三秒标记；折返骨镖可将带骨刺者短暂禁锢并破甲。")
    library["zombie_scent"].update(name="尸味", maxStacks=1, duration=60, stats={}, kind="mark",
                                  mechanic="mark", description="尸潮留下的三秒标记；破门撕咬对其追加护甲削减。")
    library["skeleton_stride_040"].update(stats={}, mechanic="haste", strength=.15,
                                         description="远距离普攻后的1.5秒游射窗口，提高15%移动速度。")
    library["zombie_march"].update(description="群聚3秒：攻速+0.35次/秒、移速+0.008，到期自动结束。")
    library["dragon_grounded"].update(description="栖落相：+16护甲、+12魔抗、-0.015移速；潜行切回盘旋后消失。")
    library["wither_chorus_050"].update(description="六秒合唱：+56法强，Q和E切换为强化招式。", kind="form")
    library["wither_blue_mail_060"].update(description="四秒蓝甲：职业箭矢与三叉戟物理伤害降低55%，可由E提前收起。")
    library["zombified_piglin_grudge"].update(description="四秒仇敌标记；所有同职业的讨债与金链技能共享此标记。")
    library["sculk_echo"].update(description="最多三层、六秒声纹；R要求满三层并在成功伤害后消耗。")
    library["enderman_offended_060"].update(description="四秒冒犯者标记；凝视、背袭及夜庭共用，不是持续眩晕。")
    library["piglin_wanted_060"].update(description="五秒黄金悬赏；猪灵重矢和清算共用，不直接给商店加金币。")
    library["piglin_brute_fury"].update(duration=80, stats={"attack_speed": .6, "armor": -18, "magic_resist": -12},
                                      description="四秒死斗：+0.6次/秒攻速，但护甲-18、魔抗-12。免控与魔免是同期独立状态。")
    library["panda_prone"].update(description="两秒仰卧：护甲+18、移速-0.026；期间维持3格三档太极虚弱光环，越近越强，离开立即解除该光环来源。")
    library["bee_spent"].update(description="四秒失针：攻击力-22，普攻转为回春带粉循环。")
    library["blaze_open"].update(description="开炉后3.5秒护甲-13，E可以提前归拢炉棒移除。")
    library["renewal"] = {"name": "花粉回春", "description": "每秒增加7点生命恢复，持续三秒，受重伤影响。",
                          "kind": "buff", "mechanic": "none", "strength": 0, "maxStacks": 1,
                          "duration": 60, "stats": {"health_regen": 7}, "visual": "",
                          "color": "#B8D98A", "icon": "DANDELION", "priority": 30,
                          "tenacity": False, "interval": 20}


def redesign(catalog):
    define_states(catalog)
    roster = catalog["professions"]
    touched = set()

    def kit(hero, description):
        roster[hero]["description"] = description
        touched.add(hero)

    def skill(hero, ident, description, effects=None, **fields):
        row = roster[hero]["skills"][ident]
        row["description"] = description
        if effects is not None:
            row["effects"] = effects
        row.update(fields)

    kit("skeleton", "新手游射射手。七格距离给游射，骨桩留下骨刺，折返骨镖把标记转成短禁锢和破甲；先练横移与回程预判。")
    skill("skeleton", "notch", "普攻命中距自己至少7格的敌人，回复6能量并获得15%加速1.5秒。不是叠层被动；贴身时没有这份回能与游射。", [fx("resource", "self", amount=6), state("skeleton_stride_040", "self"), visual("bone_sparks")])
    skill("skeleton", "shaft", "胸高骨镖半径0.8格，0.5秒飞至前方8格，再用0.5秒返回；去、回程各造成28/36.4/44.8/53.2（+36%AD）物伤。命中带骨刺的敌人时，附加0.45秒禁锢与3秒破甲12点。去程撞墙提前折返，回程再撞墙消散。", [hurt(28,8.4,.36), state("root",duration=9,condition=has("bone_notch")), state("armor_break",duration=60,strength=12,condition=has("bone_notch")), visual("bone_flight")])
    skill("skeleton", "shove", "反向跃出，水平初速0.85/0.95/1.05/1.15格/tick，获得28盾1.5秒，并解除自身软控制。不能用这招逃离禁锢、缠绕或压制。", [fx("recoil","self",amount=.85,perRank=.1), fx("cleanse","self","soft"), shield(28,duration=30), visual("bone_sparks","self")])
    skill("skeleton", "draw", "绷弦3秒：获得35%攻速加成及28/39.2/50.4/61.6盾。与游射的加速独立显示；适合利用骨桩禁锢窗口打出连续普攻。", [state("attack_haste","self",duration=60,strength=.35), shield(28,11.2,duration=60), visual("bone_sparks","self")])
    skill("skeleton", "palisade", "在12格内选地，0.6秒后竖起2至3.4格骨桩环和中央0.65格骨柱，持续3秒。首次触桩者受56/72.8/89.6/106.4（+55%AD）物伤、50%减速1.2秒和骨刺标记3秒。柱与环之间可安全站立；Q可把骨刺换成短禁锢和破甲。", [hurt(56,16.8,.55,tag="bone_splinter_060"), state("slow",duration=24,strength=.5), state("bone_notch"), visual("bone_sparks"), visual("bone_splinter_glint_060")])

    kit("zombie", "新手续航前排。破门、尸手抓取、群聚呼号；先用尸潮挂尸味，再撕咬破甲。吸血必须继续命中，重伤与拉扯能克制它。")
    skill("zombie", "frenzy", "低于55%生命时普攻命中，回复21（+12%AD）生命，并获得18%吸血3秒；每5秒一次。吸血只靠后续物理普攻回血，不是脱战自动回满。", [heal(21,adRatio=.12), state("lifesteal","self",duration=60,strength=.18), visual("rot_bite")])
    skill("zombie", "lunge", "撕咬身边2.4格，造成33.6/44.8/56/67.2（+55%AD）物伤与25%减速1秒；带尸味者再失去12护甲3秒。准星4格内的敌方临时墙可整面拆除，成功拆墙留下3秒破门先机，原地图不拆。", [fx("break_wall","self",tag="gate_breach_060"), hurt(33.6,11.2,.55), state("slow",duration=20,strength=.25), state("armor_break",duration=60,strength=12,condition=has("zombie_scent")), visual("rot_bite")])
    skill("zombie", "rend", "8格内选半径1.8格泥坑，0.4秒后尸手造成28/39.2/50.4/61.6（+30%AD）物伤，将敌人安全抓向你身前0.4秒，结束后留40%减速1秒。抓取不穿保护区或实心墙。", [hurt(28,11.2,.3), state("grab",duration=8,strength=1.6), state("slow",duration=28,strength=.4), visual("rot_bite")])
    skill("zombie", "ironhide", "自己与5格同队玩家回复21/29.4/37.8/46.2生命，获得3秒群聚（攻速+0.35次/秒、移速+0.008）。破门先机仍在时，各加21/28/35/42盾3秒。增益、治疗和护盾独立，重伤降低后两项。", [heal(21,8.4), heal(21,8.4,target="ally"), state("zombie_march","self"), state("zombie_march","ally"), visual("horde_call","self"), shield(21,7,duration=60,condition=recent("gate_breach_060",60)), shield(21,7,target="ally",duration=60,condition=recent("gate_breach_060",60))])
    skill("zombie", "carrion", "6格长、半宽0.75格的尸手先在0.5秒内扫向左3格，再在1秒内扫向右3格。每敌一次70/89.6/109.2/128.8（+75%AD）物伤、35%减速1.2秒和尸味3秒；Q追咬尸味可破甲。中心撞墙停止。", [hurt(70,19.6,.75), state("slow",duration=24,strength=.35), state("zombie_scent"), visual("rot_bite")])

    kit("creeper", "新手爆破。火药减速封路、W调爆心、E护盾蓄压；高压R附破甲，但十字斜角依然是安全走位。")
    skill("creeper", "fuse", "普攻命中回16怒气，上限100、每秒自然回3；命中还取得10%加速1秒，帮助短距离跟进引信。高压状态由满怒E开启，不需要叠一串命中层。", [fx("resource","self",amount=16), state("haste","self",duration=20,strength=.1)])
    skill("creeper", "spark", "脚下2.1格火药层预警0.4秒，随后留4秒；每敌首次踩入受36.4/47.6/58.8/70（+35%AP）魔伤和40%减速1秒。火药亮圈公开可见，可以绕行。", [hurt(36.4,11.2,ap=.35,kind="magic"), state("slow",duration=20,strength=.4), visual("fuse_spark")])
    skill("creeper", "leap", "沿准星爆跳，初速0.75/0.83/0.91/0.99格/tick，获得15%加速1秒。R倒计时中也可改爆心，但残废、缠绕或压制会禁止这个位移。", [fx("dash","self",amount=.75,perRank=.08), state("haste","self",duration=20,strength=.15), visual("powder_blast","self")])
    skill("creeper", "defuse", "花15怒气取得56/67.2/78.4/89.6（+25%AP）盾3秒并净化软控制。满100怒气起手时，另获5秒高压引信；该状态强化R外端并留下破甲。", [shield(56,11.2,.25,duration=60), fx("cleanse","self","soft"), visual("fuse_spark","self"), state("charged_fuse_060","self",condition={"type":"resource_at_least","subject":"self","value":85}), function("charged_fuse",condition={"type":"resource_at_least","subject":"self","value":85})])
    charged = all_of(has("charged_fuse_060",subject="self"), {"type":"distance_at_least","subject":"target","value":3})
    skill("creeper", "overload", "嘶响1秒后炸出四条5格长、半宽0.9格的十字臂：98/121.8/145.6/169.4（+85%AP）魔伤。普通受击者被0.9推力击退；高压时失去18护甲3秒，距爆心至少3格者再受28/35/42/49（+15%AP）魔伤并改为1.1初速向中心拉拢。斜角仍可避开。", [hurt(98,23.8,ap=.85,kind="magic"), fx("knockback",amount=.9,condition=not_(charged)), hurt(28,7,ap=.15,kind="magic",condition=charged), fx("pull",amount=1.1,condition=charged), state("armor_break",duration=60,strength=18,condition=has("charged_fuse_060",subject="self")), visual("powder_blast")])

    kit("ender_dragon", "两相领地法坦。盘旋铺息、栖落守巢，咬合惩罚留在龙息的人；折界龙影打开短霸体窗口而不是永久飞行无敌。")
    skill("ender_dragon", "crystal", "开始潜行切盘旋/栖落。栖落增加16护甲与12魔抗、移速减0.015，持续到下次切相；Q/W随相改变，E只在栖落可用。切相后获得0.35秒免控，仍会受伤且挡不住压制。", [fx("toggle_buff","self","dragon_grounded"), state("cc_immune","self",duration=7), visual("ender_ring","self")])
    skill("ender_dragon", "breath", "13格内半径2.8格龙息池在0.4、1.1、1.8秒喷三波，每波19.6/25.2/30.8/36.4（+18%AP）魔伤、20%减速0.6秒与裂晶标记2秒。栖落Q咬中裂晶者可削魔抗，不强迫自己一直留在同一形态。", [hurt(19.6,5.6,ap=.18,kind="magic"), state("slow",duration=12,strength=.2), state("dragon_crack",duration=40), visual("ender_mark")])
    skill("ender_dragon", "landed_jaws", "栖落龙颚合拢前方3.6格85°扇区：56/68.6/81.2/93.8（+62%AD）物伤。带裂晶者另失去14魔抗3秒；若反复转相组合龙息，能为后续法系队友打开窗口。", [hurt(56,12.6,.62), state("mr_break",duration=60,strength=14,condition=has("dragon_crack")), visual("ender_mark")])
    skill("ender_dragon", "sweep", "沿准星掠行，初速0.8/0.9/1/1.1格/tick，起手获0.4秒免控。抬头越矮墙、低头落巢；免控不提供免伤，残废已生效时不能起飞。", [fx("dash","self",amount=.8,perRank=.1), state("cc_immune","self",duration=8), visual("ender_ring","self")])
    skill("ender_dragon", "seam", "栖落鼓翼冲开4格内敌人：39.2/50.4/61.6/72.8（+35%AP）魔伤和1.1水平击退。击中有裂晶者时另施20%虚弱2秒，可以把近身敌人推回已铺的龙息。", [hurt(39.2,11.2,ap=.35,kind="magic"), fx("knockback",amount=1.1), state("weaken",duration=40,strength=.2,condition=has("dragon_crack")), visual("ender_ring")])
    skill("ender_dragon", "glide", "仅栖落可用：回复14/17/20/23法力、28/35/42/49（+18%AP）生命，并取得15%法术吸血3秒。晶巢地表额外回8法力与21/28/35/42生命。盘旋起手拒绝，不建造或伪装成可拆水晶。", [fx("resource","self",amount=14,perRank=3), heal(28,7,.18), state("spellvamp","self",duration=60,strength=.15), visual("ender_mark","self"), fx("resource","self",amount=8,condition={"type":"surface_tag","subject":"self","key":"mobarena:crystal_roost"}), heal(21,7,condition={"type":"surface_tag","subject":"self","key":"mobarena:crystal_roost"}), function("crystal_pulse",condition={"type":"surface_tag","subject":"self","key":"mobarena:crystal_roost"})])
    skill("ender_dragon", "cloud", "弧形龙影依次走右4前3、右4前7、前9、左4前6，耗时1.7秒，每敌一次70/91/112/133（+72%AP）魔伤与15%易伤2秒。释放者在首个判定点取得0.45秒免控，不是整段无敌；中心撞墙结束。", [state("cc_immune","self",duration=9), hurt(70,21,ap=.72,kind="magic"), state("exposed",duration=40,strength=.15), visual("ender_ring")])

    kit("wither", "可致死凋零与三首连锁法坦。Q持续腐蚀，W对凋零残血者噤声；R变招和法吸让它能换血，重伤与物理近身仍可反制。")
    skill("wither", "armor", "受有效伤害后低于50%生命时，蓝甲4秒让箭矢/三叉戟物伤减少55%，并取得0.8秒魔免；每12秒一次，触发这一击仍按原防御结算。E可提前收甲换盾。", [state("wither_blue_mail_060","self"), state("magic_immune","self",duration=16), visual("wither_mail_flash_060","self")])
    skill("wither", "skull", "黑颅半径0.85格、水平最多12格，穿过每敌造成37.8/49/60.2/71.4（+42%AP）魔伤，并施凋零3秒（每秒10+8%AP、可致死）及魔抗降低10点3秒。中心撞墙结束。", [hurt(37.8,11.2,ap=.42,kind="magic"), state("wither",duration=60,strength=10,apRatio=.08), state("mr_break",duration=60,strength=10), visual("black_bloom")])
    skill("wither", "chorus_skull", "合唱中Q接力，首敌32格内，再从它跳向4格内最近敌人、最多3个不同目标。每跳42/53.2/64.4/75.6（+45%AP）魔伤；首目标另受凋零2秒（每秒10+8%AP），接力目标只承受伤害。每段需视线，可用墙拆开链条。", [fx("chain_damage",key="magic",amount=42,perRank=11.2,apRatio=.45), state("wither",duration=40,strength=10,apRatio=.08)])
    skill("wither", "brand", "锁定32格内低于60%生命的敌人，造成53.2/67.2/81.2/95.2（+50%AP）魔伤，自己回复28/33.6/39.2/44.8生命；若目标正在凋零，先让其沉默0.7秒。血线或视线不满足不扣资源与冷却。", [state("silence",duration=14,condition=has("wither")), hurt(53.2,14,ap=.5,kind="magic"), heal(28,5.6)])
    skill("wither", "ward", "收颅获49/63/77/91（+25%AP）盾3秒，取得15%法术吸血2秒；蓝甲仍在时另加28/35/42/49盾3秒并主动收掉甲膜。盾不会替你免疫持续凋零，重伤会削弱新增盾。", [shield(49,14,.25,duration=60), state("spellvamp","self",duration=40,strength=.15), shield(28,7,duration=60,condition=has("wither_blue_mail_060",subject="self")), remove("wither_blue_mail_060"), visual("crown_chord","self")])
    skill("wither", "chorus_break", "提前结束合唱，在4格内造成56/72.8/89.6/106.4（+55%AP）魔伤、0.9水平击退与25%虚弱2秒。即使空放也消耗合唱；法吸与强化Q同时结束。", [remove("wither_chorus_050"), remove("spellvamp"), hurt(56,16.8,ap=.55,kind="magic"), fx("knockback",amount=.9), state("weaken",duration=40,strength=.25), visual("crown_chord")])
    skill("wither", "storm", "合唱6秒：法强+56，获得28/42/56/70盾6秒与20%法术吸血6秒。Q切接力、E切碎冠，W保持不变；强化和基础技能各计冷却。对手可用重伤克制续航，或逼你提前碎冠。", [state("wither_chorus_050","self"), state("spellvamp","self",duration=120,strength=.2), shield(28,14,duration=120), visual("crown_chord","self")])

    kit("elder_guardian", "神殿防线辅助。视线充能缴械炮台，造墙保护后排，群盾配韧性；潮眼反复拉拢但留出走出/遮光的反制。")
    skill("elder_guardian", "spines", "受有效伤害展开棘壳3秒（+10护甲），反弹21（+20%AP）魔伤并令敌方来源虚弱15%1秒；环境伤害只有自身棘壳。反伤不会无限互相触发。", [state("reef_spines","self"), hurt(21,ap=.2,kind="magic"), state("weaken",duration=20,strength=.15), visual("ocean_ring","self")])
    skill("elder_guardian", "ray", "锁定12格敌人并持续看见0.8秒，半径1.1格爆点50.4/64.4/78.4/92.4（+60%AP）魔伤、缴械0.9秒与攻速减缓30%2.5秒。光束被墙或射程截断会失去已付消耗；疲劳不再只是假药水图标。", [hurt(50.4,14,ap=.6,kind="magic"), state("disarm",duration=18), state("attack_slow",duration=50,strength=.3), visual("prism_ray")])
    skill("elder_guardian", "reef", "面前3格建最多三宽两高海晶墙4秒，获得28/37.8/47.6/57.4盾2秒与15%加速1秒。每列需允许建造的空位和实心支撑；墙失败不伪称成功，后续自身盾仍可获得。", [fx("terrain","self","prismarine",duration=80), shield(28,9.8,duration=40), state("haste","self",duration=20,strength=.15), visual("ocean_ring","self")])
    skill("elder_guardian", "warding_tide", "给自己和5格同队玩家42/53.2/64.4/75.6（+30%AP）盾3秒及25%韧性3秒，并解除软控制。韧性只缩短受支持控制，不能缩短压制或击飞。", [shield(42,11.2,.3,duration=60), shield(42,11.2,.3,target="ally",duration=60), state("reef_steadfast","self"), state("reef_steadfast","ally"), fx("cleanse","self","soft"), fx("cleanse","ally","soft"), visual("ocean_ring","self")])
    skill("elder_guardian", "sanctum", "13格内半径4格潮眼于0.5、1.5、2.5秒涌潮；每波16.8/22.4/28/33.6（+16%AP）魔伤，向中心拉拢初速最多0.5并减速25%0.6秒。圈内队友每波回22.4/28/33.6/39.2（+18%AP）生命；不持续缴械整个团战。", [hurt(16.8,5.6,ap=.16,kind="magic"), fx("pull",amount=.5), state("slow",duration=12,strength=.25), heal(22.4,5.6,.18,target="ally"), visual("ocean_ring")])

    kit("warden", "听觉控制与穿墙终结。仅这一套保留三层声纹门槛，羊毛和慢步能断被动；近身噤声/恐惧与远程音爆承担不同职责。")
    skill("warden", "vibration", "每秒监听6格内的冲刺敌人，叠1层声纹6秒、最多3层；声纹作为标记可见并供R读取。步行、潜行或站在羊毛/羊毛毯等消声地表时不留下新的被动声纹。", [state("sculk_echo")])
    skill("warden", "tap", "脚下3.2格叩击，造成39.2/50.4/61.6/72.8（+46%AD）物伤、1层声纹与0.7秒沉默。近身震地能在羊毛上生效；敌人仍能走开或普攻，沉默不是眩晕。", [hurt(39.2,11.2,.46), state("sculk_echo"), state("silence",duration=14), visual("sculk_wave")])
    skill("warden", "listen", "10格内半径3格听井立即、1秒、2秒探测，每波11.2/15.4/19.6/23.8（+10%AP）魔伤、1层声纹与0.6秒致盲。每波单独检查地表，羊毛可避开该波全部效果，已有声纹照常计时。", [hurt(11.2,4.2,ap=.1,kind="magic"), state("sculk_echo"), state("blind",duration=12), visual("sculk_wave")])
    skill("warden", "pursue", "锁定32格内至少2层声纹敌人，补1层声纹，再以0.55/0.65/0.75/0.85水平初速向自己拉动并留下30%减速1.2秒；若命中前已经3层，另使其恐惧0.45秒。需视线，不隔墙抓人。", [state("fear",duration=9,condition=has("sculk_echo",3)), state("sculk_echo"), fx("pull",amount=.55,perRank=.1), state("slow",duration=24,strength=.3), visual("sculk_wave")])
    skill("warden", "sonic", "0.6秒公开预警后击穿长12格、半径1.25格声道的地形。只有仍在声道且带3层声纹者受98/121.8/145.6/169.4（+55%AP）真伤与1秒沉默，成功后清掉声纹。横移离声道比堆墙更有效。", [hurt(98,23.8,ap=.55,kind="true"), state("silence",duration=20), remove("sculk_echo","enemy"), visual("sonic_trace")])

    kit("stray", "寒霜禁疗狙击。对走位者减速，对已经减速仍冲刺者缚地；大招的满额重伤能封治疗和新盾，但不是永久冻结。")
    skill("stray", "rime", "每2秒在冰雪地表回9能量、获12盾1.5秒及15%加速1秒。寒地资源路线公开，敌人可堵住冰面而不是陪你站桩。", [fx("resource","self",amount=9), shield(12,duration=30), state("haste","self",duration=20,strength=.15)])
    skill("stray", "fletch", "寒矢最多飞12格，造成32/40/48/56（+45%AD）物伤；本来已减速且还在冲刺者先获25%残废1.3秒。所有命中者减速30%与攻速减缓20%1.5秒，冲刺者另受18/22/26/30魔伤。先后顺序不会让首箭自动缚地。", [state("grounded",duration=26,strength=.25,condition=all_of(has("slow"),{"type":"sprinting","subject":"target","value":1})), hurt(32,8,.45), hurt(18,4,kind="magic",condition={"type":"sprinting","subject":"target","value":1}), state("slow",duration=30,strength=.3), state("attack_slow",duration=30,strength=.2)])
    skill("stray", "iceblind", "面前三格建三宽两高浮冰墙4秒，获得20/27/34/41盾2秒。墙能截断视线和骨镖去程；不会假称有尚未实现的友军弹道折射。", [fx("terrain","self","packed_ice",duration=80), shield(20,7,duration=40), state("cc_immune","self",duration=5)])
    skill("stray", "snowshoe", "后跳初速0.58/0.65/0.72/0.79格/tick，得到3秒缓降和20%加速1.5秒，并解除软控制。禁锢、缠绕和残废仍会阻止起跳，不能靠净化顺序绕过位移门禁。", [fx("recoil","self",amount=.58,perRank=.07), fx("cleanse","self","soft"), function("roster/stray/snowshoe"), state("haste","self",duration=30,strength=.2)])
    skill("stray", "thaw", "12格内划1.8至3.8格霜环，0.65秒后留场3秒；首次踩环受53/66/79/92（+50%AP）魔伤、55%减速1.5秒及100%重伤2秒，期间治疗和新增盾归零。环心仍安全，已有护盾不被直接消除。", [hurt(53,13,ap=.5,kind="magic"), state("slow",duration=30,strength=.55), state("grievous",duration=40,strength=1)])

    kit("wither_skeleton", "剑尖与致命黑火决斗。可致死凋零配重伤，Q外圈破甲、E出鞘追斩；数字生命不做故意遮蔽，处决仍为可防御直接伤害。")
    skill("wither_skeleton", "soot", "每1.5秒一次，普攻施凋零3秒（每秒10+8%AD）与40%重伤3秒。目标当时低于55%生命再给自己18盾2秒。黑火能致死，但不会遮住对手数字血条。", [state("wither",duration=60,strength=10,adRatio=.08), state("grievous",duration=60,strength=.4), shield(18,duration=40,condition=low(.55))], name="蚀骨凋零", cooldown=1.5, condition={"type":"always"})
    skill("wither_skeleton", "edge", "蓄剑0.35秒，只劈起手点1.5至3.5格外环，37/47/57/67（+55%AD）物伤并破甲16点3秒。贴住内圈能躲剑尖，之后E可把你推回外环。", [hurt(37,10,.55), state("armor_break",duration=60,strength=16)])
    skill("wither_skeleton", "sidestep", "反向退步初速0.55，获24/32/40/48（+20%AP）盾2秒及20%加速1秒。可重置剑尖距离，但残废或缠绕会禁用退步。", [fx("recoil","self",amount=.55), shield(24,8,.2,duration=40), state("haste","self",duration=20,strength=.2)])
    skill("wither_skeleton", "scabbard", "震退身边2.6格敌人，造成22/29/36/43（+25%AD）物伤、0.65水平推力，自己获15%增伤2秒。先推开再Q外环是位置连招，不要求额外叠层。", [hurt(22,7,.25), fx("knockback",amount=.65), state("damage_boost","self",duration=40,strength=.15)])
    skill("wither_skeleton", "sentence", "锁9格敌人看见0.6秒后砸其脚下1格：58/72/86/100（+60%AD）物伤；起手判定时低于40%生命者先受20/26/32/38魔伤。再施50%重伤3秒；这不是无条件处决，护盾/防御与掩体都能反制。", [hurt(20,6,kind="magic",condition=low(.4)), hurt(58,14,.6), state("grievous",duration=60,strength=.5)])

    kit("drowned", "潮汐缠绕战士。海晶路线回蓝，掷戟钉地控制、激流破圈，雷击先打资源再接近身；不凭空生成未经实现的相连水网络。")
    skill("drowned", "shoal", "每2秒踩海晶类或海晶灯回9法力、给4秒水下呼吸与15%加速1秒。固有海底地表是补给点，不需要在全场维持叠层。", [fx("resource","self",amount=9), function("roster/drowned/breathe"), state("haste","self",duration=20,strength=.15)])
    skill("drowned", "tines", "10格选地，半径2.5格于0.4秒后造成32/42/52/62（+45%AD）物伤，以最多0.58水平初速拉向落点并缠绕0.65秒。缠绕锁走步与位移，但目标仍可还击或使用非位移技能。", [fx("pull",amount=.58), hurt(32,10,.45), state("tether",duration=13)])
    skill("drowned", "riptide", "沿准星突进0.68/0.76/0.84/0.92格/tick，获15%增伤1.5秒；起步脚部在水中时另有4秒海豚恩惠。用E先推开再换气，缠绕和残废不能靠这一招逃脱。", [function("roster/drowned/riptide"), fx("dash","self",amount=.68,perRank=.08), state("damage_boost","self",duration=30,strength=.15)])
    skill("drowned", "shore", "返潮推开3.5格内敌人（0.75水平初速），自己和同队玩家回22/29/36/43（+20%AP）生命并净化减速、残废、致盲与攻速减缓。不会解除引燃、压制或完整硬控；引燃要靠水或抗火熄灭。", [fx("knockback",amount=.75), heal(22,7,.2), heal(22,7,.2,target="ally"), fx("cleanse","self","soft"), fx("cleanse","ally","soft")])
    skill("drowned", "surge", "锁首敌、每跳需视线、4格接力至多3敌，每敌47/59/71/83（+48%AP）魔伤。首敌再受30%减速1.5秒与资源流失3秒（每秒6）；接力敌只承受伤害，不假称逐跳自动附上同一减益。", [fx("chain_damage",key="magic",amount=47,perRank=12,apRatio=.48), state("slow",duration=30,strength=.3), state("resource_drain",duration=60,strength=6)])

    kit("zombified_piglin", "记仇团战战士。受伤给共享仇敌，金链定目标、红眼嘲讽迫近身；追击增益与反复战吼有持续时间，拖过仇恨就能拆连招。")
    skill("zombified_piglin", "feud", "受攻击给敌方来源记仇4秒、同职业共享；自己获20%加速和25%攻速加成2秒，每4秒一次。仇敌会有标记与倒计时，不因一次伤害永久全图追杀。", [state("zombified_piglin_grudge"), state("haste","self",duration=40,strength=.2), state("attack_haste","self",duration=40,strength=.25)])
    skill("zombified_piglin", "sword", "前方3.6格80°剑弧30/39/48/57（+46%AD）物伤；已有仇敌先受额外21/26/31/36物伤和10点破甲2秒。Q本身不给无辜者自动记仇。", [hurt(21,5,condition=has("zombified_piglin_grudge")), hurt(30,9,.46), state("armor_break",duration=40,strength=10,condition=has("zombified_piglin_grudge"))])
    skill("zombified_piglin", "rally", "自己及5格同队玩家获3秒同群追击（移速+0.022）和19/25/31/37盾2秒；周围敌人被嘲讽0.6秒，强制接近并尝试普攻你，不能主动施法。可绕开圈再集火。", [state("zombified_piglin_march","self"), state("zombified_piglin_march","ally"), shield(19,6,duration=40), shield(19,6,target="ally",duration=40), state("taunt",duration=12)])
    skill("zombified_piglin", "drag", "准星选32格无遮挡仇敌，以0.6/0.7/0.8/0.9水平初速牵向自己，并施35%残废1秒。它还能移动但不能靠后跳/瞬移立刻逃离金链；无仇恨目标不能起手。", [fx("pull",amount=.6,perRank=.1), state("grounded",duration=20,strength=.35)])
    skill("zombified_piglin", "warrant", "4格随身金环在立即、1秒、2秒踏三次，每次13/17/21/25（+14%AD）物伤，原有仇敌额外10魔伤。每次给圈内敌人记仇4秒与20%减速0.6秒；自己每拍获20%攻速加成0.8秒。退到圈外能断续航，不生成假幻象追砍。", [hurt(10,kind="magic",condition=has("zombified_piglin_grudge")), hurt(13,4,.14), state("zombified_piglin_grudge"), state("slow",duration=12,strength=.2), state("attack_haste","self",duration=16,strength=.2)])

    kit("spider", "爬壁网控刺客。保留真实近墙飘浮攀壁，蛛丝锁位移、落点逼走位，空蜕的远距潜行给侧翼选择；不声称改变真人碰撞箱。")
    skill("spider", "feet", "开始潜行时探测周围0.55格可攀墙面，近墙给1秒飘浮II；每1.5秒可尝试一次。真人碰撞箱不改变，也不会自动进入未实现的墙顶潜行。", [function("roster/spider/climb")])
    skill("spider", "pounce", "8格内选2格落点，0.3秒后34/44/54/64（+45%AD）物伤与25%残废1秒，自身以0.55初速跃出并获18%吸血2秒。绊住位移后继续咬才有续航。", [hurt(34,10,.45), state("grounded",duration=20,strength=.25), fx("dash","self",amount=.55), state("lifesteal","self",duration=40,strength=.18)])
    skill("spider", "spool", "锁定无遮挡敵人，0.38/0.46/0.54/0.62水平初速向自己牵引，随后缠绕0.75秒并标记3秒。缠绕固定水平位置、禁止位移；敌人仍能转身还击，非完整眩晕。", [fx("pull",amount=.38,perRank=.08), state("tether",duration=15), state("mark",duration=60)])
    skill("spider", "molt", "后撤初速0.7，获得23/31/39/47盾2秒、2秒缓降、15%加速1秒与潜行1.5秒。敌方五格内或标记暂时揭露；攻击/施法解除。潜行需MobWardrobe与ProtocolLib，缺依赖时位移/盾仍执行并照付费但不会隐藏。缠绕/残废会禁起手位移。", [fx("recoil","self",amount=.7), shield(23,8,duration=40), function("roster/spider/silkfall"), fx("cleanse","self","soft"), state("haste","self",duration=20,strength=.15), state("camouflage","self",duration=30)])
    skill("spider", "snare", "10格内选十字网，0.55秒预警、四臂4格半宽0.7格，留场3秒。首次触网48/60/72/84（+45%AD）物伤、缠绕0.7秒及35%残废1.4秒；斜角可走，网并非未经实现的可破坏实体。", [hurt(48,12,.45), state("tether",duration=14), state("grounded",duration=28,strength=.35)])

    kit("cave_spider", "非致死毒与封被动游击。只有此套核心保留四层毒判断，满毒触发破坏和重伤；末牙/毒脉直伤能终结1HP目标。")
    full_poison = has("poison",4)
    poison = lambda **fields: state("poison",duration=80,strength=8.4,apRatio=.08,**fields)
    shutoff = [state("break_passive",duration=40,condition=full_poison), state("grievous",duration=60,strength=.5,condition=full_poison)]
    skill("cave_spider", "poison", "普攻每1秒可叠一层4秒毒傷，最多4层，每层每秒8.4（+8%AP）魔伤；只由此毒结算时最低留1HP。满4层立刻封被动2秒并给50%重伤3秒。不能靠毒本身杀人，需Q/R直伤收尾。", [poison(), *shutoff], cooldown=1)
    extras = [hurt(7,2,ap=.04,kind="magic",condition=has("poison",count)) for count in range(1,5)]
    skill("cave_spider", "pinch", "贴身2.4格咬25/32/39/46（+35%AD）物伤；命中前每层毒另造成7/9/11/13（+4%AP）魔伤，最多4份。取得25%法术吸血1秒再结算本次技能；随后叠一层毒，满毒触发破坏和50%重伤。直伤可收掉毒留的1HP。", [state("spellvamp","self",duration=20,strength=.25), *extras, hurt(25,7,.35), poison(), *shutoff])
    skill("cave_spider", "burrow", "准星短突进0.55/0.62/0.69/0.76格/tick，获得12秒夜视、25%加速1.4秒及0.25秒无敌。只是可见的短回避，不伪称全隐身或穿过矮缝改变真人碰撞箱。", [fx("dash","self",amount=.55,perRank=.07), function("roster/cave_spider/darkadapt"), state("haste","self",duration=28,strength=.25), state("invulnerable","self",duration=5)])
    skill("cave_spider", "sac", "9格内半径1.9格毒囊区预警0.5秒、留4秒，每敵首次踩中27/35/43/51（+35%AP）魔伤，叠2层毒並减速45%1.3秒；满毒附破坏2秒与50%重伤3秒。这是感应区域，不宣称有未实现的可打碎毒囊实体。", [hurt(27,8,ap=.35,kind="magic"), poison(stacks=2), state("slow",duration=26,strength=.45), *shutoff])
    skill("cave_spider", "mine", "10格内半径3.3格毒脉在0.5、1.5、2.5秒各结算19/25/31/37（+18%AP）魔法直伤，叠一层毒；已有满4层者每波另受14/18/22/26（+12%AP）直伤。随后刷新破坏2秒與50%重伤3秒。区域直伤可致死，毒不能。", [hurt(14,4,ap=.12,kind="magic",condition=full_poison), hurt(19,6,ap=.18,kind="magic"), poison(), *shutoff], name="毒脉痉挛")

    kit("silverfish", "石纹资源骚扰者。石材上补能，短无敌换穴和虫潮抽资源；保留安全突进，暂不承诺真的在实心墙内自由行走。")
    skill("silverfish", "hide", "在可钻石材上开始潜行回7能量，获20%加速与潜行2秒；每5秒一次。敌方五格警戒圈或标记临时揭露，离开可再隐藏；攻击/施法解除。潜行需MobWardrobe与ProtocolLib，缺依赖只保留回能与加速，不会钻进实心墙。", [fx("resource","self",amount=7), state("haste","self",duration=40,strength=.2), state("camouflage","self",duration=40)])
    skill("silverfish", "gnaw", "2.4格砾齿30/39/48/57（+43%AD）物伤与资源流失2秒（每秒5）。自己站可钻石材时另12/15/18/21魔伤；对无资源職业只剩伤害，不把它变成有蓝英雄。", [hurt(30,9,.43), hurt(12,3,kind="magic",condition=soil("burrow")), state("resource_drain",duration=40,strength=5)])
    skill("silverfish", "sidetrack", "沿准星突进0.61/0.68/0.75/0.82格/tick，取得0.4秒免控與15%加速1.2秒，并在原点响碎石。不会把人穿进实心墙，已存在残废/缠绕时仍不能起手。", [fx("dash","self",amount=.61,perRank=.07), state("cc_immune","self",duration=8), state("haste","self",duration=24,strength=.15), visual("silverfish_hit","self")])
    skill("silverfish", "masonry", "8格内2格裂缝预警0.4秒，以最多0.5初速向中心拉敵，再击飞0.5秒（向上初速0.48格/tick）；自己取得22/29/36/43盾2秒。击飞不按韧性缩时，但免控可阻止。", [fx("pull",amount=.5), state("airborne",duration=10,strength=.48), shield(22,7,duration=40)])
    skill("silverfish", "fault", "虫潮1.5秒内走左3前4→右3前8→前10，每敵一次51/64/77/90（+48%AP）魔伤、20%减速1秒與资源流失3秒（每秒8）。中心撞墙停，空旷地上不能靠石纹无限补能。", [hurt(51,13,ap=.48,kind="magic"), state("slow",duration=20,strength=.2), state("resource_drain",duration=60,strength=8)])

    kit("bee", "失针后转辅助的搏命蜜蜂。花粉虚弱、花圃回春、留针毒與重伤；R的高爆发后有明确四秒攻击惩罚。")
    skill("bee", "nectar", "失针期间普攻命中每2秒回20（+18%AP）生命與4法力，获得20%加速1秒。进攻留针後要靠带粉续航或回到花圃，平時不白送治疗。", [heal(20,ap=.18), fx("resource","self",amount=4), state("haste","self",duration=20,strength=.2)])
    skill("bee", "dust", "8格选半径2.5格花粉，0.3秒后敵人22/29/36/43（+32%AP）魔伤、30%减速1秒和20%虚弱2秒；圈中队友回20/26/32/38（+20%AP）生命并获花粉回春3秒（每秒+7生命恢复）。", [hurt(22,7,ap=.32,kind="magic"), state("slow",duration=20,strength=.3), state("weaken",duration=40,strength=.2), heal(20,6,.2,target="ally"), state("renewal","ally")])
    skill("bee", "wingbeat", "沿准星振翅0.55/0.62/0.69/0.76格/tick，获3秒缓降與20%加速1.5秒。若自己失针，额外回复12/16/20/24生命；被缠绕不能靠小体型逃脱控制。", [fx("dash","self",amount=.55,perRank=.07), function("roster/bee/buzz"), state("haste","self",duration=30,strength=.2), heal(12,4,condition=has("bee_spent",subject="self"))])
    skill("bee", "flower", "10格内种下半径3.6格花圃4秒，每0.2秒更新光环。自己与队友获得花粉回春，中心每秒+7生命恢复、向外线性降到+1.75；敌人中心减速20%、边缘5%。离开保留1秒尾效，重新进入按新距离更新。光环不是可打碎蜂巢或瞬间连发治疗。", [state("renewal","self",duration=20), state("renewal","ally",duration=20), state("slow",duration=20,strength=.2)], name="花圃回春", area={"shape":"sphere","anchor":"ground","radius":3.6,"range":10,"duration":80,"every":4,"hit":"repeat","outline":"#B8D98A","aura":{"falloff":"linear","minMultiplier":.25,"steps":3,"linger":20,"requiresBuff":""}})
    skill("bee", "sting", "0.3秒后刺3.7格60°扇区，61/75/89/103（+68%AD）物伤，施2层毒2秒（每层每秒8.4+8%AP）與50%重伤3秒；自己失针4秒、攻击力-22，普攻转触发带粉回血。不要把失针当无代价爆发。", [hurt(61,14,.68), state("poison",duration=40,strength=8.4,apRatio=.08,stacks=2), state("grievous",duration=60,strength=.5), state("bee_spent","self")])

    kit("magma_cube", "弹节熔炉近战。热地补能、起跳霸体、熔缝引燃，环心安全的火口负责逼位；不是粘液怪换个颜色。")
    skill("magma_cube", "hearth", "每2秒踩热地回7能量、得4秒抗火與10%增伤1秒。热地包括岩浆块/下界岩/黑石/玄武岩/下界砖；把它逼离热地能断这份補给。", [fx("resource","self",amount=7), function("roster/magma_cube/hearth"), state("damage_boost","self",duration=20,strength=.1)])
    skill("magma_cube", "splash", "脚下2.8格於0.25秒后拍地，33/42/51/60（+42%AD）物伤、0.45水平推力；若敌人本来已引燃，则先眩晕0.45秒。先熔缝再近身拍，首次拍地不会自动眩晕。", [state("stun",duration=9,condition=has("ignite")), hurt(33,9,.42), fx("knockback",amount=.45)])
    skill("magma_cube", "spring", "得到1秒飘浮III、3秒缓降、24/33/42/51（+20%AP）盾2.5秒與0.8秒免控。这是向上弹节，屋顶可限高；免控不能免伤或挡压制。", [function("roster/magma_cube/spring"), shield(24,9,.2,duration=50), state("cc_immune","self",duration=16)])
    skill("magma_cube", "vent", "7格长、半宽0.9格熔缝預警0.45秒，24/32/40/48（+32%AP）魔伤與45%减速1.1秒，附引燃2秒（每秒12+8%AP）。水或抗火可灭火，解除火后Q不能吃条件眩晕。", [hurt(24,8,ap=.32,kind="magic"), state("slow",duration=22,strength=.45), state("ignite",duration=40,strength=12,apRatio=.08)])
    skill("magma_cube", "caldera", "11格选1.8至4格火口环，0.6、1.4、2.2秒各涌23/29/35/41（+20%AP）魔伤，附引燃1.5秒（每秒12+8%AP）與20%易伤1秒。环心安全；易伤时可接拍地，但不能在环边站桩。", [hurt(23,6,ap=.2,kind="magic"), state("ignite",duration=30,strength=12,apRatio=.08), state("exposed",duration=20,strength=.2)])

    kit("blaze", "炉棒开合火力法师。三拍引燃接开炉减魔抗，合棒用盾换安全；开炉自降甲的代价可见且能被逼出E。")
    skill("blaze", "cage", "普攻命中且没有炉心外露时，每3秒可归拢炉棒（+16护甲3秒），并取得10%法术吸血1.5秒。开炉风险状态不会白吃被动护甲。", [state("blaze_rods","self"), state("spellvamp","self",duration=30,strength=.1)])
    skill("blaze", "salvo", "9格火线半宽0.75，在0.2、0.55、0.9秒各射13/17/21/25（+16%AP）魔伤，每拍刷新引燃1.5秒（每秒10+8%AP）。同名引燃不堆无穷层，强短/弱长分开维护。", [hurt(13,4,ap=.16,kind="magic"), state("ignite",duration=30,strength=10,apRatio=.08)])
    skill("blaze", "updraft", "获得20/26/32/38盾2秒與20%加速1秒；脚部不在水中时另有1秒飘浮II和3秒缓降。入水会阻止热浮升，也能熄掉受支持的引燃。", [shield(20,6,duration=40), function("roster/blaze/uplift"), state("haste","self",duration=20,strength=.2)])
    skill("blaze", "stoke", "移除炉心外露、归拢炉棒（护甲+16三秒），得到26/33/40/47（+22%AP）盾2秒並净化软控制。不是刷新大招冷却，攻防切换要自己选择。", [remove("blaze_open"), state("blaze_rods","self"), shield(26,7,.22,duration=40), fx("cleanse","self","soft")])
    skill("blaze", "furnace", "0.5秒后喷9格75°扇区，63/78/93/108（+60%AP）魔伤；目标在本次喷发前已引燃時先失去16魔抗3秒。喷完自己失去炉棒护甲且护甲-13持续3.5秒，改用E归位或吃物理反击。", [state("mr_break",duration=60,strength=16,condition=has("ignite")), hurt(63,15,ap=.6,kind="magic"), remove("blaze_rods"), state("blaze_open","self")])

    kit("guardian", "持续光束吸血法师。减魔抗打开三拍光丝，逆鳞推回棱光轨迹；后撤可以保持光束，墙和缴械要用不同方式应对。")
    skill("guardian", "quill", "受伤每5秒一次反弹14（+16%AP）魔伤，给敌方来源標记2秒與魔抗降低8点2秒。来源无效时不乱给环境怪追踪。", [hurt(14,ap=.16,kind="magic"), state("mark",duration=40), state("mr_break",duration=40,strength=8)])
    skill("guardian", "thread", "锁12格敵人，在其脚下0.9格於0.4、1.1、1.8秒各结算14/18/22/26（+18%AP）魔伤，刷新魔抗降低10点2秒；自己每拍得15%法术吸血0.8秒。先给法吸再伤害；墙或射程断开会截后续脉冲。", [state("spellvamp","self",duration=16,strength=.15), hurt(14,4,ap=.18,kind="magic"), state("mr_break",duration=40,strength=10)])
    skill("guardian", "flick", "后撤初速0.57/0.65/0.73/0.81格/tick，获18盾1.5秒、20%加速1秒；光丝持续时可改变站位维持视线。缴械仍能施法，残废和缠绕则会封这次位移。", [fx("recoil","self",amount=.57,perRank=.08), shield(18,duration=30), state("haste","self",duration=20,strength=.2)])
    skill("guardian", "scale", "3格内逆鳞25/32/39/46（+32%AP）魔伤、0.65水平推力與20%虚弱1.5秒。能保护光束通道，但别把對手推到完全失去视线的位置。", [hurt(25,7,ap=.32,kind="magic"), fx("knockback",amount=.65), state("weaken",duration=30,strength=.2)])
    skill("guardian", "prism", "1格棱光1.6秒走右3前4→前8→左3前4→起点，每敌一次51/65/79/93（+55%AP）魔伤與魔抗降低14点3秒；释放者得20%法术吸血3秒。不是单一正面线，中心撞墙结束。", [state("spellvamp","self",duration=60,strength=.2), hurt(51,14,ap=.55,kind="magic"), state("mr_break",duration=60,strength=14)])

    kit("piglin_brute", "反盾破机制决斗战士。重斧破盾/破甲，满怒追加破坏；死斗免控魔免但双抗下降，压制和物理拉扯可解它。")
    roster["piglin_brute"]["resource"] = {"type":"rage", "max":100, "regen":3}
    skill("piglin_brute", "breach", "普攻结算后每3秒削去敵人至多23剩余职业盾，自己获15%吸血2秒與8怒气。护盾有真实容量，不把可挡次数当物品数量。", [fx("break_shield",amount=23), state("lifesteal","self",duration=40,strength=.15), fx("resource","self",amount=8)])
    skill("piglin_brute", "axe", "前3.8格75°斧弧预警0.35秒，先破35/47/59/71职业盾，打32/41/50/59（+48%AD）物伤并破甲18点3秒。命中时扣费后仍至少92怒气，另封被动2秒；满100怒气起手可满足，期间资源变化按实际值再判，不删除已在场机关。", [fx("break_shield",amount=35,perRank=12), hurt(32,9,.48), state("armor_break",duration=60,strength=18), state("break_passive",duration=40,condition={"type":"resource_at_least","subject":"self","value":92})])
    skill("piglin_brute", "stamp", "8格内选十字壕线，臂长4半宽0.8，0.35秒后27/34/41/48（+25%AD）物伤與35%残废1.2秒。只封位移不封施法，对手可沿斜角避开。", [hurt(27,7,.25), state("grounded",duration=24,strength=.35)])
    skill("piglin_brute", "stride", "获29/37/45/53盾2秒，解除可净化控制與软减益，随后25%加速1.5秒。纯增益能在缠绕中尝试，但眩晕、沉默或压制禁止施法时不能反向用它解除；压制本身永远不被普通净化移除。", [shield(29,8,duration=40), fx("cleanse","self","control"), state("haste","self",duration=30,strength=.25)])
    skill("piglin_brute", "fervor", "4秒死斗：攻速+0.6次/秒、护甲-18、魔抗-12，同时免控與魔免4秒，获18%吸血4秒；附近3格受43/54/65/76（+42%AD）物伤。物理仍正常伤它，压制绕过免控，拖过窗口可反打。", [state("piglin_brute_fury","self"), state("cc_immune","self",duration=80), state("magic_immune","self",duration=80), state("lifesteal","self",duration=80,strength=.18), hurt(43,11,.42)])

    kit("phantom", "睡眠与立体俯冲收割。落影先标猎物、催眠翼尘封行动，斜落编队对睡者先结算破眠加伤；屋檐/错开落点能反制。")
    skill("phantom", "nightfall", "普攻命中低于45%生命敵人，每4秒回6能量、给对方3秒标记，自己取得3秒缓降、12秒夜视與15%增伤1秒。标记提示猎物而不是累积六七种层数。", [fx("resource","self",amount=6), function("roster/phantom/night"), state("mark",duration=60), state("damage_boost","self",duration=20,strength=.15)])
    skill("phantom", "climb", "沿准星拉升初速0.65/0.73/0.81/0.89格/tick，获18盾1.5秒與20%加速1秒。屋顶限制真实移动，不能把网页高空演示当穿顶能力。", [fx("dash","self",amount=.65,perRank=.08), shield(18,duration=30), state("haste","self",duration=20,strength=.2)])
    skill("phantom", "dive", "11格内2.2格落影预警0.5秒，35/45/55/65（+45%AD）物伤与标记3秒、25%减速1秒。用减速引導E催眠落点，落影本身不把真人传送到半空。", [hurt(35,10,.45), state("mark",duration=60), state("slow",duration=20,strength=.25)])
    skill("phantom", "bank", "10格内2格翼尘落点预警0.6秒，无直接伤害，令圈内敌人各睡眠1.5秒；下一次成功直伤会叫醒，毒伤/引燃不惊醒。自己获3秒缓降与27/34/41/48（+20%AP）盾2.5秒。圈可躲，不能用睡眠自动连续控制。", [state("sleep",duration=30), shield(27,7,.2,duration=50), function("roster/phantom/bank")], name="催眠翼尘", area={"shape":"sphere","anchor":"ground","range":10,"radius":2,"delay":12,"duration":13,"every":1,"hit":"once","outline":"#8799CC"}, input="aimed")
    skill("phantom", "flyby", "1.5秒立体编队走右3高3前4→前8→左3高1前10，每敌一次52/66/80/94（+58%AD）物伤。命中前仍在睡眠者先受额外18/24/30/36（+20%AD）物伤并惊醒。只是带造型的技能轨迹，不假称两只可受击AI分身。", [hurt(18,6,.2,condition=has("sleep")), hurt(52,14,.58), state("slow",duration=20,strength=.2)])

    kit("iron_golem", "压制守护巨坦。真击飞/破甲、虞美人群盾、敲铁修复；近距铁腕压制穿过免控魔免，不实现未有安全原语的友军抛投。")
    skill("iron_golem", "cracks", "受伤后低于50%生命，每8秒取得32盾2秒與1秒原版抗性提升I；同时获10点护甲2秒。裂纹防御可由重伤和破盾克制，触发当击不倒回改伤害。", [shield(32,duration=40), function("roster/iron_golem/brace"), state("reef_spines","self",duration=40)])
    skill("iron_golem", "uppercut", "0.3秒后掀前方3.6格80°，36/46/56/66（+47%AD）物伤，向上初速0.68击飞0.7秒并破甲15点3秒。击飞不能用韧性缩短，可先开免控；不等同只给飘浮药水。", [hurt(36,10,.47), state("airborne",duration=14,strength=.68), state("armor_break",duration=60,strength=15)])
    skill("iron_golem", "poppy", "自己16/21/26/31盾，5格队友28/36/44/52（+25%AP）盾，均3秒；低于半血队友再回16生命。自己与同队圈内者都获0.5秒免控，救场要预判而非净化压制。", [shield(16,5,duration=60), shield(28,8,.25,target="ally",duration=60), heal(16,target="ally",condition=low(.5)), state("cc_immune","self",duration=10), state("cc_immune","ally",duration=10)])
    skill("iron_golem", "repair", "敲铁立即回26/34/42/50（+32%AP）生命並净化软控制；站铁块/各类铁砧时再加22盾2秒。是一次直接修复，不宣称有未实现的可打断1.6秒治疗引导。", [heal(26,8,.32), fx("cleanse","self","soft"), shield(22,duration=40,condition=soil("forge"))])
    skill("iron_golem", "watch", "锁4格内敌人脚下0.55格镇压点，0.25秒后每0.4秒打12/15.5/19/22.5（+12.5%AD）物伤共4次，每次刷新压制0.5秒及破甲18点2秒。自己同期禁锢0.5秒；总压制最长1.7秒，普通净化/免控/魔免不能挡，新无敌可阻止施加。墙或射程断开会截剩余脉冲。", [state("root","self",duration=10), state("suppression",duration=10), hurt(12,3.5,.125), state("armor_break",duration=40,strength=18)], name="铁腕镇压", area={"shape":"sphere","anchor":"lock","radius":.55,"range":4,"delay":5,"duration":30,"every":8,"hit":"repeat","outline":"#AAB3AC"}, input="aimed")

    kit("panda", "仰卧光环太极前排。躺平时三档虚弱场随人移动，喷嚏缴械、竹圈护幼；离开光环立即解除本来源，不靠受击反伤变成另一只远古守卫者。")
    skill("panda", "belly", "仰卧期间每0.5秒维持跟随自己的3格太极软场，每0.2秒更新。敌人距你0至1格虚弱25%、1至2格17.5%、2至3格10%；离开立刻解除本光环来源，仰卧结束场也消失。已有其他来源的虚弱不会被误删。", [state("weaken",duration=5,strength=.25)], name="太极软场", trigger="area", cooldown=0, interval=10, condition=has("panda_prone",subject="self"), area={"shape":"sphere","anchor":"follow","radius":3,"duration":20,"every":4,"hit":"repeat","outline":"#C1CCA5","aura":{"falloff":"steps","minMultiplier":.4,"steps":3,"linger":0,"requiresBuff":"panda_prone"}})
    skill("panda", "roll", "沿准星翻滚0.6/0.68/0.76/0.84格/tick，起手周围2.3格敵人24（+36%AD）物伤與25%减速1秒。取得15%加速1秒；墙仍会挡滚，不宣称完美反弹轨迹。", [hurt(24,ad=.36), state("slow",duration=20,strength=.25), fx("dash","self",amount=.6,perRank=.08), state("haste","self",duration=20,strength=.15)])
    skill("panda", "nap", "仰卧2秒（护甲+18、移速-0.026）、获23/31/39/47盾2秒，半径2.4格敌人被嘲讽0.65秒。仰卧随后激活3格太极虚弱光环，近处更弱、走出立即取消；等躺平结束或从圈外输出可反制。", [state("panda_prone","self"), shield(23,8,duration=40), state("taunt",duration=13)], area={"shape":"sphere","anchor":"fixed","radius":2.4,"duration":1,"every":1,"hit":"once","outline":"#C1CCA5"})
    skill("panda", "sneeze", "4格85°喷嚏25/32/39/46（+30%AP）魔伤、0.9水平击退、虚弱25%2秒及缴械0.6秒；自己后撤初速0.5并缓降2秒。只缴械不禁敌方施法，远程法师仍可追打。", [hurt(25,7,ap=.3,kind="magic"), fx("knockback",amount=.9), state("weaken",duration=40,strength=.25), state("disarm",duration=12), fx("recoil","self",amount=.5), function("roster/panda/sniff")])
    skill("panda", "grove", "3.5格随身竹圈0.4、1.4、2.4秒三拍，每拍敵人18/23/28/33（+17%AD）物伤與30%减速0.8秒，其他队友回12（+12%AP）生命并获得花粉回春2秒。大招保护与追击，不对所有人叠同一层伤。", [hurt(18,5,.17), state("slow",duration=16,strength=.3), heal(12,ap=.12,target="ally"), state("renewal","ally",duration=40)])

    kit("enderman", "凝视与返影刺客。冒犯者决定背袭，抱砖眩晕、成功瞬移后隐身短窗；保留安全落脚与返程，不把普通紫雾叫可战斗幻象。")
    skill("enderman", "gaze", "每0.5秒察看12格內敵人，视线直看你的眼（12°內无遮挡）且没有冒犯者标记时，给4秒冒犯者并回8能量。标记可见但不眩晕；低头/掩体能回避。", [state("enderman_offended_060"), fx("resource","self",amount=8), visual("enderman_offense_060")])
    skill("enderman", "ambush", "锁12格冒犯者，安全瞬移至其背后1.5格，成功后35/46.2/57.4/68.6（+45%AD）物伤、30%减速1秒与资源流失2秒（每秒5）。落点受阻或传送取消时，伤害与后续减益均不发生。", [fx("blink_strike",key="physical",amount=35,perRank=11.2,adRatio=.45,tag="enderman_backhit_090"), state("slow",duration=20,strength=.3,condition=recent("enderman_backhit_090",1,"target")), state("resource_drain",duration=40,strength=5,condition=recent("enderman_backhit_090",1,"target"))])
    skill("enderman", "borrow", "抱影砖4秒（+10护甲），W可换投砖。准星4格內敌方临时墙还可整面拆下，并取得4秒拆墙碎石；原地图不破坏。抱砖状态有特效和计时，不是假隐身。", [fx("break_wall","self",tag="enderman_stolen_060"), state("enderman_cargo_060","self"), visual("enderman_cargo_060","self")])
    skill("enderman", "hurl", "消费影砖射出半径0.7格碎石、最多10格，每敵35/46.2/57.4/68.6（+45%AD）物伤與眩晕0.55秒；在拆墙后4秒內再加14/19.6/25.2/30.8物伤。中心撞墙结束；眩晕可受韧性缩短。", [remove("enderman_cargo_060"), hurt(35,11.2,.45), hurt(14,5.6,condition=recent("enderman_stolen_060",80)), state("stun",duration=11), visual("enderman_cargo_060")])
    skill("enderman", "afterimage", "安全闪现最多7格，成功后保留2.5秒返程锚、0.3秒免控与1.2秒隐身，E换回影。攻击/施法解除隐身，标记临时揭露，受伤不解除。隐身需MobWardrobe与ProtocolLib，缺依赖其他位移/锚仍执行并照付费。失败不给状态，紫雾不是分身。", [visual("enderman_offense_060","self"), fx("blink","self","depart",amount=7,duration=50,tag="enderman_depart_060"), state("enderman_anchor_060","self",condition=recent("enderman_depart_060")), state("cc_immune","self",duration=6,condition=recent("enderman_depart_060")), state("invisible","self",duration=24,condition=recent("enderman_depart_060")), function("enderman/depart",condition=recent("enderman_depart_060"))])
    skill("enderman", "return_image", "安全返回返程锚，成功後得35/44.8/54.6/64.4盾1.5秒並解除软控制，再消费返影状态。锚被占、跨世界或超32格时失败；不会失败也净化/发盾。", [fx("blink","self","return",tag="enderman_return_060"), shield(35,9.8,duration=30,condition=recent("enderman_return_060")), fx("cleanse","self","soft",condition=recent("enderman_return_060")), remove("enderman_anchor_060",condition=recent("enderman_return_060"))])
    skill("enderman", "court", "脚下7格夜庭预警0.5秒，随后一次判定圈内敌人：冒犯者4秒及资源流失2秒（每秒4）；自己随后获3.4秒夜庭变招窗口，Q换6能量、1.4秒冷却折影并获15%加速3.4秒。走出预警圈可避开，仍需后续背袭安全落脚。", [state("enderman_court_060","self"), state("haste","self",duration=68,strength=.15), state("enderman_offended_060"), state("resource_drain",duration=40,strength=4), visual("enderman_offense_060")])
    skill("enderman", "frenzy_step", "夜庭Q：锁8格冒犯者，安全背袭21/28/35/42（+28%AD）物伤，成功后30%减速0.6秒與资源流失1秒（每秒5）。耗6能量、1.4秒冷却；每次都检查背后落脚，不穿墙硬追。", [fx("blink_strike",key="physical",amount=21,perRank=7,adRatio=.28,tag="enderman_step_hit_090"), state("slow",duration=12,strength=.3,condition=recent("enderman_step_hit_090",1,"target")), state("resource_drain",duration=20,strength=5,condition=recent("enderman_step_hit_090",1,"target"))])

    kit("piglin", "交易悬赏弩手。金粒在战斗内循环，选择重矢缴械/抗火盾/珍珠；诱赏短魅惑、清算吃钱，黄金诅咒不假称改变真人猪模型。")
    skill("piglin", "nugget", "普攻命中回5金粒，每秒自然回2.5，最多100、20粒一锭；命中有黄金悬赏者再给10%加速1秒。金粒與商店货币严格分开，不触发虚构掉金拾取。", [fx("resource","self",amount=5), state("haste","self",duration=20,strength=.1,condition=has("piglin_wanted_060"))])
    skill("piglin", "bolt", "黑石重矢半径0.55、最多14格，每敵32.2/42/51.8/61.6（+48%AD）物伤與破甲10点2秒；黄金悬赏者先加14/18.2/22.4/26.6物伤。中心碰墙停，同名破甲取更强不会无限叠。", [hurt(14,4.2,condition=has("piglin_wanted_060")), hurt(32.2,9.8,.48), state("armor_break",duration=40,strength=10), visual("piglin_bolt_060")])
    skill("piglin", "barter", "付20金粒开3秒交易：Q选禁金重矢（缴械）、W选抗火短盾、E选安全珍珠。只有一次成交，超时丢订金；金色状态與剩余时间提示交易窗口，不随机强迫玩家切牌。", [state("piglin_trade_060","self"), function("piglin/trade")])
    skill("piglin", "warrant", "对14格敵人挂黄金悬赏5秒，施0.45秒魅惑让其短步朝你靠近；自己得15%加速1秒。所有猪灵Q共享标记加伤，R必须挂赏；掩体能截后续兑现。不是朝未实现落地金锭的魅惑。", [state("piglin_wanted_060"), state("charm",duration=9), state("haste","self",duration=20,strength=.15), visual("piglin_warrant_060")])
    payout = [hurt(16.8,4.2,.18,condition={"type":"resource_at_least","subject":"self","value":v}) for v in (20,40,60,80,100)]
    skill("piglin", "payout", "锁14格悬赏敵人且至少有20金粒，每整锭打16.8/21/25.2/29.4（+18%AD）物伤，最多五段；末后施缴械0.6秒並清空整个钱袋（含零头）。爆发代价可从资源条看见，不当成商店扣款。", [*payout, state("disarm",duration=12), fx("resource","self",amount=-100), visual("piglin_purse_060")])
    skill("piglin", "bargain_bolt", "成交，禁金重矢宽1格、最多11格，每敵49/61.6/74.2/86.8（+52%AD）物伤、缴械0.8秒與40%减速1.2秒。与W抗火或E珍珠互斥；不会把敵人模型假变成猪。", [remove("piglin_trade_060"), hurt(49,12.6,.52), state("disarm",duration=16), state("slow",duration=24,strength=.4), visual("piglin_bolt_060")], name="换物 · 禁金重矢")
    skill("piglin", "bargain_ward", "成交，49/61.6/74.2/86.8（+24%AD）盾3秒、原版抗火3秒，并解除软控制。占用同一易物窗口，不能再同时领珍珠与重矢；抗火會熄灭受支持引燃。", [remove("piglin_trade_060"), fx("shield","self",amount=49,perRank=12.6,adRatio=.24,duration=60), function("piglin/fire_ward"), fx("cleanse","self","soft")])
    skill("piglin", "bargain_pearl", "成交后水平安全闪现5/5.5/6/6.5格，成功取得20%加速1秒。必须有可站位置，墙截短；无落脚也会消费交易机会，但失败不额外发加速。", [remove("piglin_trade_060"), fx("blink","self","forward",amount=5,perRank=.5,tag="piglin_pearl_090"), state("haste","self",duration=20,strength=.2,condition=recent("piglin_pearl_090"))])

    kit("ghast", "虚无與真假弹反炮台。真球可拍、假球骗拍致盲，虚无废普攻却吃更疼魔法；恐惧先驱开近身敵人再三炮。")
    skill("ghast", "return_to_sender", "普攻命中每1秒回2法力；敌人在3.75格内对准真球挥主手可改向一次，改向后伤害155%并归拍球者。若反弹真球成功打中原恶魂，它眩晕0.8秒；保持距离才不会误拍假球。")
    skill("ghast", "tear", "真火球蓄势0.3秒，以0.65格/tick飞24格，爆点2.6格内无遮挡敵人56/70/84/98（+60%AP）魔伤，成功受伤者引燃2秒（每秒14+10%AP）。拍后1.1格/tick再飞24格；伤害归属随反弹改变。")
    skill("ghast", "feint", "假弹同哭声、0.3秒蓄势、飞18格。误拍时在挥手者身边炸42/53.2/64.4/75.6（+45%AP）魔伤，附致盲1.2秒和35%减速1.2秒；正常撞击只有40%伤害与20%减速1秒。必须真的命中后才挂减益。")
    skill("ghast", "updraft", "获1秒飘浮II、4秒缓降、35/44.8/54.6/64.4（+25%AP）盾3秒，同期进入虚无2.2秒：不能普攻且免物伤，但多承受35%魔伤。虚无是战术取舍，不是魔免或无敌。", [function("ghast/updraft"), shield(35,9.8,.25,duration=60), state("ethereal","self",duration=44)])
    skill("ghast", "salvo", "0、0.5、1秒各向当时准星发真球，30.8/39.2/47.6/56（+34%AP）魔伤、爆点2格，每球可拍且命中引燃2秒。公开恐惧波使3.5格内敌人恐惧0.6秒，同一目标本次窗口不会连续刷新；本体不假称五炮悬停或自动免反弹。", [function("ghast/salvo",amount=30.8,perRank=8.4,apRatio=.34), state("fear",duration=12,tag="ghast_fear_090",condition=not_(recent("ghast_fear_090",21,"target")))], area={"shape":"sphere","anchor":"follow","radius":3.5,"duration":21,"every":10,"hit":"repeat","outline":"#DFB7C1"})

    kit("slime", "争夺胶块與公共弹床坦克。反墙胶弹禁锢、压顶击飞、连续震胶逼位；保留可被敌踩掉的续航，不声称有未实现的分裂重生。")
    skill("slime", "molt", "受伤每6秒脚下掉一团凝胶，0.6秒后可争夺、7秒消失；自己踩回35（+15%AP）生命，敵人踩碎，同到时敌优先。触发时还得15%加速1秒帮助抢胶，不附虚构复活。", [function("slime/molt",amount=35,apRatio=.15), state("haste","self",duration=20,strength=.15)])
    skill("slime", "bank_shot", "胶弹0.9格/tick直飞12格，33.6/43.4/53.2/63（+40%AP）魔伤并减速35%1.2秒。首碰实心面按入射角折射、续8格；折射伤害135%，改附禁锢1秒。对手可站空旷处避反墙角。")
    skill("slime", "body_slam", "8格选地、0.45秒后2.4格黏团44.8/58.8/72.8/86.8（+48%AP）魔伤與击飞0.6秒（向上0.55初速），留可争胶块，拾回28/33.6/39.2/44.8（+15%AP）生命。不是真人必须先跳到落点。", [hurt(44.8,14,ap=.48,kind="magic"), state("airborne",duration=12,strength=.55), function("slime/body_slam",amount=28,perRank=5.6,apRatio=.15)])
    skill("slime", "springboard", "8格选地、0.3秒后展开两格胶垫5秒，敌我生存/冒险玩家通用，沿本人朝向弹起（水平0.25、垂直0.85），每人1.5秒一次，潜行可踏过；自己14/21/28/35盾2秒與0.4秒免控。胶床不是只弹敵人。", [function("slime/springboard"), shield(14,7,duration=40), state("cc_immune","self",duration=8)])
    skill("slime", "quiver", "0.3秒绿圈后每0.5秒脚下3.2格震一次、共3次，每次30.8/39.2/47.6/56（+32%AP）魔伤、0.45外推與20%减速0.6秒；自己小跳並各留一胶块（拾回14/16.8/19.6/22.4）。续航可争夺，仍非分裂复活。", [hurt(30.8,8.4,ap=.32,kind="magic"), fx("knockback",amount=.45), state("slow",duration=12,strength=.2), function("slime/quiver",amount=14,perRank=2.8)])

    if touched != set(roster):
        raise ValueError("The redesign must cover every stock profession")
    if sum(len(hero["skills"]) for hero in roster.values()) != 140:
        raise ValueError("Do not accidentally change the stable skill/icon roster")
    for profession in roster.values():
        profession["description"] = simplify(profession["description"])
        for entry in profession["skills"].values():
            entry["description"] = simplify(entry["description"])
    return catalog


def simplify(text):
    return text.translate(str.maketrans({"敵":"敌", "並":"并", "與":"与", "內":"内", "職":"职",
                                        "為":"为", "傷":"伤", "後":"后", "時":"时", "補":"补",
                                        "於":"于", "標":"标", "對":"对", "預":"预"}))


if __name__ == "__main__":
    stock = json.loads(CATALOG.read_text(encoding="utf-8"))
    CATALOG.write_text(json.dumps(redesign(stock), ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Updated 26 stable professions / 140 skills with shared status definitions")
