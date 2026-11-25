#!/usr/bin/env python3
"""Export the tracked profession catalog into the Fabric mod's default data pack."""

import json
from pathlib import Path
import re
import shutil


FULLMOD = Path(__file__).resolve().parents[1]
REPO = FULLMOD.parent
DATA = FULLMOD / "src/main/resources/data/mobarena"
CATALOG = DATA / "mobarena"
OBJECT_EFFECTS = {
    "mobarena:skills/ghast/tear": "tear",
    "mobarena:skills/ghast/feint": "feint",
    "mobarena:skills/ghast/salvo": "salvo",
    "mobarena:skills/slime/bank_shot": "bank",
    "mobarena:skills/slime/molt": "blob",
    "mobarena:skills/slime/body_slam": "blob",
    "mobarena:skills/slime/quiver": "hop_blob",
    "mobarena:skills/slime/springboard": "pad",
}
NATIVE_DESCRIPTION_REPLACEMENTS = (
    ("潜行需MobWardrobe与ProtocolLib，缺依赖时位移/盾仍执行并照付费但不会隐藏。", ""),
    ("隐身需MobWardrobe与ProtocolLib，缺依赖其他位移/锚仍执行并照付费。", ""),
    ("潜行需MobWardrobe与ProtocolLib，缺依赖只保留回能与加速，不会钻进实心墙。", "不改变真人碰撞箱，也不会钻进实心墙。"),
    ("需MobWardrobe与ProtocolLib，", ""),
    ("需MobWardrobe与ProtocolLib。", ""),
)

# These are registry identifiers, not external sound files. Data packs may override them.
SOUNDS = {
    "skeleton": ("block.tripwire.click_on", "entity.arrow.shoot", "entity.arrow.hit_player", "entity.skeleton.ambient", "entity.skeleton.death"),
    "zombie": ("entity.zombie.ambient", "entity.player.attack.strong", "entity.zombie.hurt", "entity.zombie.attack_wooden_door", "entity.zombie.death"),
    "creeper": ("entity.creeper.primed", "entity.player.attack.strong", "entity.player.attack.knockback", "entity.generic.explode", "entity.creeper.death"),
    "ender_dragon": ("entity.ender_dragon.flap", "entity.ender_dragon.growl", "entity.player.attack.strong", "entity.ender_dragon.shoot", "entity.ender_dragon.death"),
    "wither": ("entity.wither.ambient", "entity.wither.shoot", "entity.wither.hurt", "entity.wither.spawn", "entity.wither.death"),
    "elder_guardian": ("entity.elder_guardian.ambient", "entity.guardian.attack", "entity.elder_guardian.hurt", "entity.elder_guardian.curse", "entity.elder_guardian.death"),
    "warden": ("entity.warden.sonic_charge", "entity.warden.attack_impact", "entity.warden.hurt", "entity.warden.sonic_boom", "entity.warden.death"),
    "stray": ("block.tripwire.click_on", "entity.arrow.shoot", "entity.arrow.hit_player", "entity.stray.ambient", "entity.stray.death"),
    "wither_skeleton": ("entity.wither_skeleton.ambient", "entity.player.attack.sweep", "entity.wither_skeleton.hurt", "entity.wither_skeleton.step", "entity.wither_skeleton.death"),
    "drowned": ("entity.drowned.ambient", "entity.player.attack.sweep", "item.trident.hit", "item.trident.riptide_1", "entity.drowned.death"),
    "zombified_piglin": ("entity.zombified_piglin.angry", "entity.player.attack.sweep", "entity.zombified_piglin.hurt", "entity.zombified_piglin.ambient", "entity.zombified_piglin.death"),
    "spider": ("entity.spider.step", "entity.player.attack.weak", "entity.spider.hurt", "entity.spider.ambient", "entity.spider.death"),
    "cave_spider": ("entity.spider.step", "entity.player.attack.weak", "entity.spider.hurt", "entity.spider.ambient", "entity.spider.death"),
    "silverfish": ("entity.silverfish.step", "entity.player.attack.weak", "entity.silverfish.hurt", "entity.silverfish.ambient", "entity.silverfish.death"),
    "bee": ("entity.bee.loop", "entity.bee.sting", "entity.bee.hurt", "entity.bee.pollinate", "entity.bee.death"),
    "magma_cube": ("entity.magma_cube.jump", "entity.magma_cube.squish", "entity.magma_cube.hurt", "entity.magma_cube.squish", "entity.magma_cube.death"),
    "blaze": ("entity.blaze.ambient", "entity.blaze.shoot", "entity.blaze.hurt", "entity.blaze.burn", "entity.blaze.death"),
    "guardian": ("entity.guardian.ambient", "entity.guardian.attack", "entity.guardian.hurt", "entity.guardian.flop", "entity.guardian.death"),
    "piglin_brute": ("entity.piglin_brute.angry", "entity.player.attack.strong", "entity.piglin_brute.hurt", "entity.piglin_brute.ambient", "entity.piglin_brute.death"),
    "phantom": ("entity.phantom.flap", "entity.phantom.swoop", "entity.phantom.hurt", "entity.phantom.ambient", "entity.phantom.death"),
    "iron_golem": ("entity.iron_golem.step", "entity.iron_golem.attack", "entity.iron_golem.hurt", "entity.iron_golem.repair", "entity.iron_golem.death"),
    "panda": ("entity.panda.step", "entity.panda.bite", "entity.panda.hurt", "entity.panda.sneeze", "entity.panda.death"),
    "enderman": ("entity.enderman.ambient", "entity.player.attack.strong", "entity.enderman.hurt", "entity.enderman.teleport", "entity.enderman.death"),
    "piglin": ("entity.piglin.ambient", "item.crossbow.shoot", "entity.piglin.hurt", "entity.piglin.angry", "entity.piglin.death"),
    "ghast": ("entity.ghast.warn", "entity.ghast.shoot", "entity.ghast.hurt", "entity.ghast.scream", "entity.ghast.death"),
    "slime": ("entity.slime.jump", "entity.slime.attack", "entity.slime.hurt", "entity.slime.squish", "entity.slime.death"),
}


def write_json(path, value, *, compact=False):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(value, ensure_ascii=False, separators=(",", ":") if compact else None,
                      indent=None if compact else 2, allow_nan=False)
    path.write_bytes((text + "\n").encode("utf-8"))


def normalize_native_descriptions(value):
    if isinstance(value, dict):
        for key, item in value.items():
            if key == "description" and isinstance(item, str):
                for old, new in NATIVE_DESCRIPTION_REPLACEMENTS:
                    item = item.replace(old, new)
                if "MobWardrobe" in item or "ProtocolLib" in item:
                    raise ValueError("Unmapped legacy dependency wording in description: " + item)
                value[key] = item
            else:
                normalize_native_descriptions(item)
    elif isinstance(value, list):
        for item in value:
            normalize_native_descriptions(item)


def localize_skill_units(text):
    def speed_per_second(match):
        speeds = (float(speed) * 20 for speed in match[1].split("/"))
        return "/".join(f"{speed:g}" for speed in speeds) + "格/秒"

    text = re.sub(r"(\d+(?:\.\d+)?(?:/\d+(?:\.\d+)?)*)格/tick", speed_per_second, text)
    for short, full in (("AD", "攻击力"), ("AP", "法术强度"), ("HP", "点生命"),
                        ("飘浮III", "三级飘浮"), ("飘浮II", "二级飘浮"), ("抗性提升I", "一级抗性提升")):
        text = text.replace(short, full)
    return text


def configure_enderman(catalog):
    hero = catalog["professions"]["enderman"]
    hero["description"] = "以裂隙印记追猎的近战刺客。普攻或瞬移留下印记，借印记背袭敌人，再循锚点撤回。"
    mark = "enderman_offended_060"
    marked = {"type": "buff", "subject": "target", "key": mark, "value": 1}
    skills = hero["skills"]
    skills["gaze"] = {
        "name": "裂隙回响",
        "description": "普攻命中敌人时留下裂隙印记。职业技能成功瞬移后，也会给落点4格内最近的可见敌人留下印记，优先敌方玩家。印记持续4秒，每次新标记回复5/7/9/11能量。目标已有印记时，持续时间与能量均保持原值。",
        "trigger": "basic_hit_or_blink", "blinkRadius": 4, "slot": 0, "maxRank": 4,
        "requiredLevel": 1, "levelStep": 5, "cooldown": 0, "cost": 0,
        "effects": [
            {"type": "buff", "target": "enemy", "key": mark},
            {"type": "resource", "target": "self", "amount": 5, "perRank": 2, "condition": marked},
        ],
        "condition": {"type": "not", "children": [marked]},
    }
    skills["ambush"]["name"] = "裂隙背袭"
    skills["ambush"]["targetRange"] = 12
    skills["ambush"]["description"] = "锁定12格内带有裂隙印记的敌人，闪至其身后1.5格。成功背袭造成35/46.2/57.4/68.6（+45%AD）物理伤害，减速30%持续1秒，并使目标每秒流失5点资源，持续2秒。身后须有安全落点。"
    skills["afterimage"]["description"] = "向前闪现最多7格，留下可维持2.5秒的返程锚点，并获得0.3秒免控和1.2秒隐身。可再次施放E返回。去程与返程成功落地时都可触发裂隙回响。攻击或施法会解除隐身。"
    skills["return_image"]["description"] = "闪回32格内的返程锚点。成功返回时触发裂隙回响，解除软控制，并获得35/44.8/54.6/64.4点护盾，持续1.5秒。锚点须与自己处于同一世界，且有安全落点。"
    skills["court"]["description"] = "在脚下展开半径7格的夜庭。预警0.5秒后，圈内敌人获得4秒裂隙印记，并在2秒内每秒流失4点资源。自身移速提高15%，Q变为「夜庭 · 折影」，持续3.4秒。夜庭直接施加的印记不会触发回能。"
    skills["frenzy_step"]["targetRange"] = 8
    skills["frenzy_step"]["description"] = "夜庭期间，锁定8格内带有裂隙印记的敌人，闪至其身后造成21/28/35/42（+28%AD）物理伤害，减速30%持续0.6秒，并使目标流失5点资源。每次背袭都须有安全落点。"
    catalog["buffs"][mark].update(name="裂隙印记", color="#C49CE9",
        description="持续4秒。末影人可对带有印记的目标施放裂隙背袭或夜庭 · 折影。")
    catalog["visuals"]["enderman_offense_060"]["name"] = "裂隙余辉"


def gallery_summaries(professions):
    """Use the published skill gallery as the single source of the short in-game cards."""
    gallery = REPO / "docs/fabric-skill-gallery.zh-CN.md"
    rows = {}
    pattern = re.compile(r"/textures/item/skill/([a-z0-9_]+/[a-z0-9_]+)\.png\)\s*\|[^|]+\|\s*([^|]+?)\s*\|\s*$")
    for line in gallery.read_text(encoding="utf-8").splitlines():
        row = pattern.search(line)
        if row:
            key, summary = row.groups()
            if key in rows:
                raise ValueError(f"Duplicate skill in {gallery.name}: {key}")
            rows[key] = summary.strip()
    expected = {f"{hero_id}/{skill_id}" for hero_id, hero in professions.items() for skill_id in hero["skills"]}
    if rows.keys() != expected:
        raise ValueError(f"Skill gallery differs from the roster: missing {sorted(expected - rows.keys())}, "
                         f"unexpected {sorted(rows.keys() - expected)}")
    return rows


def main():
    source = REPO / "mob-core/src/main/resources/professions.json"
    catalog = json.loads(source.read_text(encoding="utf-8"))
    normalize_native_descriptions(catalog)
    configure_enderman(catalog)
    summaries = gallery_summaries(catalog["professions"])
    descriptions = json.loads(Path(__file__).with_name("player_descriptions.zh-CN.json").read_text(encoding="utf-8"))
    # The Fabric bone effects use the weapon's ash-white tone for both outlined skills.
    for skill in catalog["professions"]["skeleton"]["skills"].values():
        area = skill.get("area", {})
        if area.get("outline") == "#E2CB8E":
            area["outline"] = "#C5C7C4"
    growth = json.loads((DATA / "hero_roster.json").read_text(encoding="utf-8"))
    vibration = catalog["professions"]["warden"]["skills"]["vibration"]
    for condition in vibration["condition"]["children"]:
        if condition.get("type") == "sprinting":
            condition["type"] = "moving"
    for hero_id, hero in catalog["professions"].items():
        hero["id"] = hero_id
        hero["passiveId"] = growth[hero_id]["passive"]
        hero["passiveValues"] = growth[hero_id]["passiveValues"]
        hero["description"] = descriptions["professions"].get(hero_id, hero["description"])
        rank_values = {key: "/".join(f"{number:g}" for number in ranks)
                       for key, ranks in hero["passiveValues"].items()}
        names = ("windup", "release", "hit", "cast", "kill")
        hero["sounds"] = {key: "minecraft:" + value for key, value in zip(names, SOUNDS[hero_id])}
        hero["sounds"]["cancel"] = "minecraft:block.tripwire.click_off"
        for skill_id, skill in hero["skills"].items():
            skill["summary"] = summaries[f"{hero_id}/{skill_id}"]
            wording = descriptions["skills"].get(f"{hero_id}/{skill_id}", skill["description"])
            skill["description"] = localize_skill_units(wording.format_map(rank_values))
            for effect in skill.get("effects", []):
                old_key = effect.get("key", "")
                if effect.get("type") == "function" and old_key in OBJECT_EFFECTS:
                    effect["type"] = "object"
                    effect["key"] = OBJECT_EFFECTS[old_key]
                    if old_key == "mobarena:skills/slime/body_slam":
                        effect["anchor"] = "ground"
        write_json(CATALOG / "professions" / (hero_id + ".json"), hero)
    for status_id, status in catalog["buffs"].items():
        if status_id in descriptions["statuses"]:
            status["description"] = descriptions["statuses"][status_id]
        if status_id == "resource_drain":
            status["name"] = "资源流失"
        write_json(CATALOG / "statuses" / (status_id + ".json"), status)
    for group in ("visuals", "models"):
        for entry_id, entry in catalog.get(group, {}).items():
            write_json(CATALOG / group / (entry_id + ".json"), entry)
    extras = {key: value for key, value in catalog.items()
              if key not in ("professions", "buffs", "visuals", "models")}
    write_json(CATALOG / "catalog/config.json", extras)
    write_json(CATALOG / "catalog/default.json", catalog, compact=True)
    for path in (REPO / "datapack/data/mobarena").rglob("*"):
        if path.is_file():
            target = DATA / path.relative_to(REPO / "datapack/data/mobarena")
            relative = path.relative_to(REPO / "datapack/data/mobarena").as_posix()
            old_functions = {"function/" + key.split(":", 1)[1] + ".mcfunction" for key in OBJECT_EFFECTS}
            if relative in old_functions:
                # These historical functions only spawned Paper-owned display objects.
                target.unlink(missing_ok=True)
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, target)
    damage_ids = []
    for kind in ("physical", "magic", "true"):
        name = "combat_" + kind
        damage_ids.append("mobarena:" + name)
        write_json(DATA / "damage_type" / (name + ".json"), {
            "message_id": "player", "scaling": "when_caused_by_living_non_player", "exhaustion": 0.0,
        })
    for tag in ("bypasses_armor", "bypasses_enchantments", "bypasses_resistance"):
        write_json(DATA.parent / "minecraft/tags/damage_type" / (tag + ".json"), {
            "replace": False, "values": damage_ids,
        })
    print(f"Imported {len(catalog['professions'])} heroes, "
          f"{sum(len(h['skills']) for h in catalog['professions'].values())} skills, "
          f"{len(catalog['buffs'])} statuses into the Fabric data pack")


if __name__ == "__main__":
    main()
