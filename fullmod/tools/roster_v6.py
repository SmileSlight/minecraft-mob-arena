#!/usr/bin/env python3
"""Apply the implemented v6 hero rules to the tracked Fabric catalog."""

import argparse
from copy import deepcopy
import json

from roster_v5 import DATA, effect, helper, shield, write
from riders_v6 import configure_riders
from v6_core_roles import update as update_core_roles
from v6_creeper import update as update_creeper
from v6_dragon import update as update_dragon
from v6_final_roles import update as update_final_roles
from v6_fourth_batch import update as update_fourth_batch
from v6_killer_rabbit import update as update_killer_rabbit
from v6_second_batch import update as update_second_batch
from v6_third_batch import update as update_third_batch
from v6_progression_and_mobility import update as update_progression_and_mobility
from v7_combat_radii import update as update_combat_radii
from v7_pillager import update as update_pillager
from v7_feedback import update as update_feedback
from v7_base_stats import update as update_base_stats
from v7_skill_tuning import update as update_skill_tuning
from v7_hover import update as update_hover


def text(skill, name, summary, description):
    skill.update(name=name, summary=summary, description=description)


def buff(key, amount=0, duration=0, *, target="self", **fields):
    return effect("buff", target, key=key, amount=amount, duration=duration, **fields)


def condition(kind, value, *, subject="self", key=None):
    rule = dict(type=kind, subject=subject, value=value)
    if key is not None:
        rule["key"] = key
    return rule


def skeleton(hero, statuses):
    hero["description"] = "白骨挽弓，步步游射。骷髅靠远距普攻、折返骨镖和骨桩封锁战场，避开贴脸交战。"
    hero["stats"]["attack_range"] = 12
    hero["resource"].update(max=80, regen=7, initial=80)
    skills = hero["skills"]
    passive, q, w, e, r, kill = (skills[key] for key in ("notch", "shaft", "shove", "draw", "palisade", "kill_return"))
    passive["effects"][0].update(amount=8, perRank=0)
    passive["effects"][1].update(amount=.15, duration=30)
    kill["effects"][0]["seconds"] = 2.5
    kill["effects"][1].update(amount=15, perRank=0)
    text(passive, "七步穿杨", "远距离普攻命中回复能量并提速。击杀敌人回复能量并加快折返镖。",
         "普攻命中至少7格外的敌人时，回复8点能量并提高15%移速，持续1.5秒。该效果每2秒可触发一次。击杀敌人回复15点能量，并使「折返镖」剩余冷却缩短2.5秒。")
    text(kill, "猎骨回收", "击杀回能并加快折返镖。", "击杀敌人回复15点能量，使「折返镖」剩余冷却缩短2.5秒。")

    q["effects"][0].update(amount=52, perRank=16, adRatio=.40)
    q["effects"][1]["duration"] = 10
    q["effects"][2]["amount"] = 14
    text(q, "折返镖", "掷出可折返的骨镖。命中带骨刺的敌人时禁锢并破甲。",
         "掷出半径0.8格的骨镖，飞至前方8格或撞墙后折返。去程和回程各造成52/68/84/100（+40%攻击力）点物理伤害。每段可穿过一个敌人，第二个目标承受该段75%的伤害。命中带「骨刺」的敌人时，禁锢0.5秒并削减14点护甲，持续3秒。2.5秒内可连掷两次。")

    w.update(cooldown=9, effects=[
        effect("recoil", amount=.875), effect("cleanse", key="soft"), effect("visual", key="bone_sparks"),
    ])
    text(w, "后跃", "借弓弦反震向后撤步并净化软控制。",
         "向后跃出最多4.2格，净化自身软控制。地形会缩短跃退距离。禁锢与残废会阻止起跳。")

    window = "skeleton_draw"
    statuses[window].update(name="连弦箭雨", mechanic="attack_haste", strength=.4, stats={},
                            description="提高攻速，使普通攻击命中附加物理伤害。")
    statuses["skeleton_stride_040"]["description"] = "远距离普攻命中后短暂提高15%移速。"
    e.update(cooldown=9, effects=[buff(window, .4, 60, perRank=.05), effect("visual", key="bone_sparks")])
    helper(hero, "draw_impact", "attack", [
        effect("damage", "enemy", key="physical", amount=10, perRank=4),
    ], condition("buff", 1, key=window))
    hit = skills["draw_impact"]
    hit["learnedRankSlot"] = 3
    text(hit, "连弦骨矢", "速射期间普攻附带额外物理伤害。", "「连弦箭雨」存续期间，普攻附加10/14/18/22点物理伤害，随E的阶数成长。")
    text(e, "连弦箭雨", "进入速射状态，提高攻速并强化普攻。可储存三次充能。",
         "开启3秒速射。攻速提高40/45/50/55%，普攻命中附加10/14/18/22点物理伤害。最多储存3次充能，每9秒回复1次。")

    r["cooldown"] = 18
    r["recast"]["windowTicks"] = 50
    r["effects"][0].update(amount=105, perRank=30, adRatio=.58)
    r["effects"][2]["duration"] = 70
    text(r, "骨桩阵", "唤起环状骨桩和中央骨柱，伤害、减速敌人并留下骨刺。",
         "在12格内选地，预警0.6秒后升起外圈半径3.4格、内圈半径2格的骨桩阵。中央另有0.65格半径的骨柱，柱与环之间有空隙。首次触桩造成105/135/165/195（+58%攻击力）点物理伤害，使敌人减速50%持续1.2秒，并留下3.5秒的「骨刺」。2.5秒内可施放两次。")


def zombie(hero, statuses):
    hero["description"] = "不死的近战重装。僵尸用破门撕咬打开阵地，再以生命换取更强的掘墓爪。"
    hero["stats"]["attack_range"] = 2.8
    skills = hero["skills"]
    passive, q, w, e, r = (skills[key] for key in ("frenzy", "lunge", "rend", "ironhide", "carrion"))

    passive.update(trigger="attack", cooldown=1, effects=[
        effect("heal", amount=4, perRank=1, perMissingHealthTenth=True),
    ], condition=condition("health_below", .9))
    resilience = "zombie_resilience_v6"
    statuses[resilience] = dict(name="腐躯韧性", description="韧性提高30%，可缩短受韧性影响的控制。",
                               kind="buff", mechanic="none", duration=6, stats={"tenacity": .3}, color="#ACBF71")
    helper(hero, "rot_resilience", "pulse", [
        buff(resilience, condition=condition("health_below", .4)),
        effect("remove_buff", key=resilience, condition={"type": "not", "children": [condition("health_below", .4)]}),
    ])
    skills["rot_resilience"]["interval"] = 5
    text(skills["rot_resilience"], "腐躯韧性", "濒危时提高韧性。", "生命低于40%时，韧性提高30%。")
    text(passive, "腐朽不屈", "生命越低，普攻回血越多。生命低于40%时获得韧性。",
         "每损失10%最大生命，普攻命中额外回复4/5/6/7点生命。回血每1秒可触发一次。生命低于40%时，韧性提高30%。")

    wall_event = q["effects"][0]["tag"]
    q["effects"][1].update(amount=62, perRank=20, adRatio=.55)
    q["effects"][3]["amount"] = 14
    text(q, "破门咬", "撕咬周围敌人并拆临时掩体。成功命中可加快掘墓爪。",
         "撕咬半径2.4格内的敌人，并拆除前方4格内瞄准的敌方技能掩体。撕咬造成62/82/102/122（+55%攻击力）点物理伤害并减速25%，持续1秒。带「尸味」的敌人额外损失14点护甲，持续3秒。成功造成伤害后，「掘墓爪」剩余冷却缩短2秒。")
    w["effects"][0].update(amount=52, perRank=20, adRatio=.32, scaling={"ownerMissingHealth": .14})
    w["effects"][1]["grabToCenter"] = True
    text(w, "掘墓爪", "消耗生命掘裂地面，抓取并减速敌人。生命越低，抓挠越重。",
         "消耗45点生命，在8格内选地。预警0.4秒后撕裂半径1.8格，造成52/72/92/112（+32%攻击力，+14%自身已损生命）点物理伤害。抓取敌人0.4秒并减速40%，持续1.4秒。")

    e.pop("area", None)
    e["effects"] = [
        shield("physical", amount=120, duration=60, perRank=25, scaling={"ownerMaxHealth": .06}),
        buff("zombie_march", duration=60),
        shield("universal", amount=60, duration=60, perRank=15,
               condition=condition("effect", 60, key=wall_event)),
        effect("visual", key="horde_call"),
    ]
    text(e, "腐甲狂行", "获得物理护盾并提高移速和攻速。刚拆墙时附加白盾。",
         "获得120/145/170/195（+6%自身最大生命）点物理护盾，持续3秒。同时获得「群聚」3秒。过去3秒内若用「破门咬」拆除了敌方掩体，再获得60/75/90/105点白盾，持续3秒。")

    r["effects"][0].update(amount=130, perRank=35, adRatio=.75)
    r["effects"][1]["duration"] = 28
    r["effects"][2]["duration"] = 80
    r["effects"][-1]["summon"].update(health=140, damage=26)
    r["area"] = dict(shape="line", anchor="fixed", length=6.5, radius=.8, outline="#ACBF71", delay=20, duration=21, hit="once")
    r["channel"].update(durationTicks=20, interruptOnDamage=False)
    text(r, "尸潮过境", "蓄势后沿直线卷起尸潮，伤害并减速敌人，唤出两只僵尸协战。",
         "蓄势1秒后向前释放长6.5格、宽1.6格的尸潮。硬控可以打断蓄势。命中造成130/165/200/235（+75%攻击力）点物理伤害，使敌人减速35%持续1.4秒，并留下4秒「尸味」。召唤两只僵尸协战9秒，每只拥有140点生命，每秒可攻击一次，造成26点伤害。")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="confirm the generated rules match the tracked files")
    args = parser.parse_args()
    path = DATA / "catalog/default.json"
    before = json.loads(path.read_text(encoding="utf-8"))
    catalog = deepcopy(before)
    heroes, statuses = catalog["professions"], catalog["buffs"]
    skeleton(heroes["skeleton"], statuses)
    zombie(heroes["zombie"], statuses)
    update_creeper(catalog)
    update_dragon(catalog)
    update_killer_rabbit(catalog)
    configure_riders(catalog)
    update_second_batch(catalog)
    update_third_batch(catalog)
    update_fourth_batch(catalog)
    update_core_roles(catalog)
    update_final_roles(catalog)
    update_progression_and_mobility(catalog)
    # Pillager's authored 3.4-block slide is independent of the v6 movement increase.
    update_pillager(catalog)
    update_combat_radii(catalog)
    update_base_stats(catalog)
    update_skill_tuning(catalog)
    update_feedback(catalog)
    update_hover(catalog)
    catalog["designVersion"] = 7

    records = [(path, catalog, True)]
    records += [(DATA / f"professions/{key}.json", row, False) for key, row in heroes.items()]
    records += [(DATA / f"statuses/{key}.json", row, False) for key, row in statuses.items()]
    records += [(DATA / f"visuals/{key}.json", catalog["visuals"][key], False)
                for key in ("pillager_scatter_hit", "pillager_finale_blast")]
    for output, row, compact in records:
        if args.check:
            if not output.exists() or json.loads(output.read_bytes()) != row:
                raise ValueError(f"Run tools/roster_v6.py to synchronize {output.name}")
        else:
            write(output, row, compact)


if __name__ == "__main__":
    main()
