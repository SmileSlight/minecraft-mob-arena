"""Orient charged Overload's four arms diagonally relative to the caster."""


def apply(catalog):
    hero = catalog["professions"]["charged_creeper"]
    ult = hero["skills"]["overload"]
    ult["area"]["diagonalCross"] = True
    ult.update(
        name="交雷审判",
        summary="四道斜向雷痕随身展开，短暂预警后降下真伤。高压引信会将外端的敌人拉回中心。",
        description=(
            "以自身为中心，沿面朝方向的左前、右前、左后和右后方各划出一道雷痕，组成X形雷阵。"
            "每道雷痕长5格、宽1.8格。2秒后同时落雷，对命中敌人造成175/220/265/310/355"
            "（+80%法术强度+8%自身最大生命值）真实伤害并击退。"
            "若带有高压引信，距自身至少3格的命中目标会被拉向中心，取代击退，并额外受到"
            "55/70/85/100/115（+15%法术强度+8%自身最大生命值）真实伤害。"
        ),
    )
    hero["description"] = (
        "以怒气强化雷电爆破的坦克。蓄力电爆最高造成双倍伤害，泄放怒气可净化软控并获得免控黑盾。"
        "大招在四个斜方向降下天雷，最大生命值越高，雷击的真实伤害越高。"
    )
    catalog["buffs"]["charged_fuse_060"]["description"] = (
        "持续5秒。交雷审判命中距自身至少3格的敌人时，将其拉向雷阵中心并追加真实伤害。"
    )
    return catalog
