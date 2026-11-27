"""Apply the eight v7 reference hover offsets without changing native physics."""


HEIGHTS = {
    "ender_dragon": .75,
    "wither": .50,
    "elder_guardian": .40,
    "bee": .45,
    "blaze": .40,
    "ghast": .80,
    "guardian": .45,
    "phantom": .65,
}


def update(catalog):
    for hero_id, height in HEIGHTS.items():
        hover = catalog["professions"][hero_id].setdefault("presentation", {}).setdefault("hover", {})
        hover.update(enabled=True, height=height)
        hover.setdefault("bobAmplitude", .03)
        hover.setdefault("bobPeriodTicks", 72)
        if hero_id == "ender_dragon":
            hover["disabledBuff"] = "dragon_grounded"
