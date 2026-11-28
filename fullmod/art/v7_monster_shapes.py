"""Creature-owned v7 rigs; coordinates are pixels, Y down, resting feet Y=24.

Every module returns a parent-before-child bone graph or None. No humanoid
shell is attached to these rigs. These meshes are visual only: collision,
mechanic, navigation and selection radii remain owned by server rules.
"""

from importlib import import_module

STYLES = frozenset((
    "creeper", "ender_dragon", "ender_dragon_grounded", "wither", "elder_guardian",
    "bee", "blaze", "cave_spider", "charged_creeper", "chicken_jockey", "ghast",
    "guardian", "killer_rabbit", "magma_cube", "panda", "phantom", "ravager",
    "silverfish", "slime", "spider",
))
MODULES = (
    "v7_monster_shapes_samples", "v7_monster_shapes_wave1", "v7_monster_shapes_wave2",
    "v7_monster_shapes_wave3", "v7_monster_shapes_wave4",
)

# These replacement rigs have their own three-view boards and material definitions.
REFERENCE_AUTHORS = {
    "blaze": "reference_blaze",
    "charged_creeper": "reference_creepers",
    "creeper": "reference_creepers",
    "magma_cube": "reference_magma_cube",
    "panda": "reference_panda",
    "silverfish": "reference_silverfish",
    "slime": "reference_slime",
    "wither": "reference_wither",
}


def author(style):
    if style not in STYLES:
        return None
    if style in REFERENCE_AUTHORS:
        return import_module(REFERENCE_AUTHORS[style])
    for name in MODULES:
        module = import_module(name)
        if style in getattr(module, "PALETTES", {}):
            return module
    raise ValueError(f"Missing v7 creature author: {style}")


def model(style):
    module = author(style)
    if module is None:
        return None
    bones = module.model(style)
    if not bones or "body" not in bones:
        raise ValueError(f"Missing v7 body: {style}")
    visited = set()
    for name, bone in bones.items():
        if bone["parent"] is not None and bone["parent"] not in visited:
            raise ValueError(f"Unordered/missing parent: {style}/{name}")
        visited.add(name)
    return bones


def palette(style, fallback):
    module = author(style)
    return module.PALETTES[style] if module is not None else fallback
