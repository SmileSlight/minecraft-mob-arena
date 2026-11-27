"""Author five active ranks and the longer voluntary movement ranges."""

from decimal import Decimal
import re


RANK_SERIES = re.compile(r"(?<![\d./])[-+]?\d+(?:\.\d+)?(?:/[-+]?\d+(?:\.\d+)?){3}(?![\d./])")
MOVEMENT_SENTENCE = re.compile(
    r"((?:突进|跃进|后撤|撤步|向后退|跃出|闪现|前跃|冲锋|横移)(?:\s*最快|\s*)最多\s*)"
    r"\d+(?:\.\d+)?(?:/\d+(?:\.\d+)?)*\s*格"
)
DISTANCE_LINE = re.compile(r"\n最远位移：[^\n]+")
MOTION_NOTE = "瞄准点越过薄障碍中线时可闪到墙后，落点须有足够空间。"


def fifth_value(match):
    parts = [Decimal(value) for value in match[0].split("/")]
    step = parts[1] - parts[0]
    if all(right - left == step for left, right in zip(parts, parts[1:])):
        return match[0] + "/" + format((parts[-1] + step).normalize(), "f")
    return match[0]


def distance_text(distances):
    return "/".join(dict.fromkeys(f"{distance:.3f}".rstrip("0").rstrip(".") for distance in distances))


def update(catalog):
    for hero in catalog["professions"].values():
        hero.setdefault("progression", {})["bonusPointLevels"] = [17, 18]
        for skill in hero["skills"].values():
            if skill.get("trigger") in ("cast", "variant") or skill.get("learnedRankSlot"):
                skill["maxRank"] = 5
            if skill.get("maxRank") == 5:
                for field in ("description", "summary"):
                    if field in skill:
                        skill[field] = RANK_SERIES.sub(fifth_value, skill[field])

            travel = skill.get("travel", {})
            effects = [effect for effect in skill["effects"]
                       if effect["type"] in ("dash", "recoil", "blink") and effect.get("target", "self") == "self"
                       and effect.get("key") != "return" and effect.get("amount", 0) > 0]
            if travel.get("impact") in ("field", "landing"):
                distances = [travel.get("distance", 5)]
            elif effects:
                effect = effects[0]
                conversion = 1 if effect["type"] == "blink" else 4.8
                distances = [(effect["amount"] + rank * effect.get("perRank", 0)) * conversion
                             for rank in range(skill.get("maxRank", 1))]
            else:
                continue

            if min(distances) > 8:
                continue
            skill["movementRangeScale"] = 1.3
            wall_blink = any(effect["type"] == "blink" for effect in effects)
            if wall_blink:
                skill["blinkOverWall"] = True
            display = distance_text(min(distance * 1.3, 32) for distance in distances)
            for field in ("description", "summary"):
                copy = DISTANCE_LINE.sub("", skill.get(field, ""))
                copy, replaced = MOVEMENT_SENTENCE.subn(lambda match: match[1] + display + "格", copy, count=1)
                if field == "description" and not replaced:
                    copy += f"\n最远位移：{display}格。"
                if field == "description" and wall_blink and MOTION_NOTE not in copy:
                    copy += "\n" + MOTION_NOTE
                skill[field] = copy
