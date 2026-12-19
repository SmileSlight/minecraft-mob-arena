"""Inlaid roads and foundations. Every course is made from ordinary full blocks."""
import numpy as np
from scipy import ndimage as nd

from voxelize import X, Z, distance

BRONZE = 'waxed_exposed_cut_copper'
COPPER = 'waxed_cut_copper'
TEAL = 'waxed_oxidized_cut_copper'
GILT = 'waxed_chiseled_copper'


def _rift(top, bed, plan, clearance, broad, fleck, grid):
    lanes = np.minimum.reduce([distance(path) for path in plan['routes'] if path])
    river = distance(plan['river'])
    wear = .87 * broad + .65 * fleck

    # Linked patches of moss and earth under the canopy. The worn trails follow
    # the actual gaps between rocks, even in the narrowest jungle entrances.
    top[:] = 'moss_block'
    top[(broad < -.76) & (fleck < .25)] = 'green_terracotta'
    top[(broad > .9) & (fleck > .3)] = 'green_wool'
    fringe = clearance + .84 * wear
    top[(fringe < 1.3) & (fleck > -.3)] = 'mossy_cobblestone'
    path = grid["path"] & (lanes > 5.9)
    top[path] = 'packed_mud'
    top[path & (fringe < 3.05)] = 'coarse_dirt'
    top[path & (wear > .76)] = 'rooted_dirt'
    top[path & (fleck < -.7)] = 'tuff'
    for _, kind, _, x, z in plan['camps']:
        if kind in ('scuttle', 'baron', 'dragon'):
            continue
        r = np.hypot(X - x, Z - z)
        top[r < 3.1 + .35 * wear] = 'packed_mud'
        top[(r < 3.7) & (r >= 2.5) & (fleck > -.35)] = 'mossy_cobblestone'
        if kind in ('blue', 'red'):
            top[r <= 2.3] = 'polished_tuff'
            top[(r < 2.3) & ((X == x) | (Z == z))] = 'dark_prismarine' if kind == 'blue' else 'brown_terracotta'
            top[r < 1.25] = TEAL if kind == 'blue' else COPPER

    # Interrupted, overgrown curb and long flagstones, with a ford at midfield.
    curb = lanes + .32 * wear
    top[(curb < 6.4) & (curb >= 4.7)] = 'moss_block'
    top[(curb < 5.35) & (broad > -.86)] = 'mossy_stone_bricks'
    top[(lanes <= 4.45) & (wear > -.7)] = 'tuff_bricks'
    road = curb < 3.48
    top[road] = 'stone'
    top[road & (wear < -.82)] = 'andesite'
    top[road & (broad > .06)] = 'stone_bricks'
    top[road & (broad > .65) & (fleck < .3)] = 'cracked_stone_bricks'
    top[road & (curb > 2.2) & (fleck > .18)] = 'mossy_stone_bricks'

    # Stained glass over an undulating patina-coloured bed. The waterline and
    # shallows are decorative and have the same walking surface as the roads.
    water = grid["river"] & (lanes > 4.15)
    depth = np.maximum(0,7 - nd.distance_transform_edt(water)) + .62 * wear + .42 * np.sin((X + Z) * .65)
    bed[water] = 'prismarine'
    bed[water & (depth < 3.8)] = 'dark_prismarine'
    bed[water & (depth < 1.7)] = 'warped_planks'
    bed[water & (depth > 5.8)] = 'waxed_weathered_cut_copper'
    bed[water & (fleck > 2.48)] = 'sea_lantern'
    top[water] = 'cyan_stained_glass'
    top[water & (depth > 5.8)] = 'light_blue_stained_glass'
    crossing = (river < 8) & (lanes <= 4.15) & (lanes > 3)
    top[crossing] = 'dark_prismarine'
    top[crossing & ((X - Z) % 10 < 2)] = BRONZE

    for _, kind, _, x, z in plan['camps']:
        if kind not in ('dragon', 'baron'):
            continue
        dx, dz = X - x, Z - z
        r = np.hypot(dx, dz)
        ancient = kind == 'baron'
        mark = 'amethyst_block' if ancient else COPPER
        ink = 'purple_terracotta' if ancient else 'terracotta'
        rays = (dx == 0) | (dz == 0) | (abs(dx) == abs(dz))
        top[r <= 7.6] = 'tuff_bricks'
        top[(r <= 7.6) & (fleck < -.2)] = 'mossy_stone_bricks'
        top[r < 6.5] = 'deepslate_bricks'
        top[r < 5.6] = 'polished_tuff'
        top[(r < 6.5) & rays] = ink
        top[(r < 6.5) & (r >= 5.3) & rays] = mark
        top[r < 3.6] = 'smooth_basalt'
        top[abs(dx) + abs(dz) <= 3] = ink
        top[abs(dx) + abs(dz) == 2] = mark


def _bridge(top, clearance, broad, fleck):
    # Bridge courses run parallel to its diagonal, keyed to the pier spacing.
    u = abs(X + Z)
    v = abs(X - Z)
    top[:] = 'stone_bricks'
    top[fleck > .27] = 'andesite'
    top[broad < -.85] = 'cracked_stone_bricks'
    top[(u > 10) & (broad > .18)] = 'mossy_stone_bricks'
    top[(u > 11) & (broad > .7)] = 'moss_block'
    top[(u > 12) & (broad < .02)] = 'clay'
    top[(u > 12) & (broad + fleck * .4 < -.52)] = 'white_concrete'
    top[(u > 12) & (broad + fleck * .4 < -1.15)] = 'snow_block'
    top[(u > 12) & (clearance < 1.5)] = 'tuff_bricks'
    for station in (15, 45, 67, 80, 95, 110, 125):
        joint = abs(v - round(station * np.sqrt(2)))
        top[(u > 8) & (joint < 3)] = 'polished_tuff'
        top[(u > 8) & (joint == 0)] = BRONZE
        top[(u == 11) & (joint < 2)] = GILT
    top[(u == 7) | (u == 9)] = 'tuff_bricks'
    top[u == 8] = BRONZE
    top[(u == 8) & (v % 14 < 5)] = COPPER
    top[(u < 6) & (fleck < .33)] = 'stone'
    top[(u < 6) & ((v - u) % 14 < 2)] = 'polished_andesite'
    # The central keystone is an eight-point compass, clear of all tower rings.
    r = np.hypot(X, Z)
    rays = (u == 0) | (v == 0) | (X == 0) | (Z == 0)
    top[r < 8.3] = 'polished_tuff'
    top[r < 7.2] = 'stone_bricks'
    top[(r < 7.2) & rays] = BRONZE
    top[(r < 8.3) & (r > 6) & rays] = GILT
    top[r < 4.6] = 'tuff_bricks'
    top[r < 3.5] = 'polished_andesite'
    top[(r < 3.5) & rays] = TEAL
    top[r < 1.3] = 'sea_lantern'


def _bases(top, bed, plan, broad, fleck):
    for side, base in enumerate(plan['bases']):
        jewel, enamel, glass, light = (
            (TEAL, 'dark_prismarine', 'light_blue_stained_glass', 'sea_lantern') if side == 0 else
            (COPPER, 'mangrove_planks', 'red_stained_glass', 'ochre_froglight'))
        dx, dz = X - base['nexus'][0], Z - base['nexus'][1]
        r = np.hypot(dx, dz)
        if plan['key'] == 'rift':
            # A quarter-court with inlaid radial dividers and a broken outer rim.
            court = (r < 28) & (abs(X) < 107) & (abs(Z) < 107)
            top[court] = 'stone'
            top[court & (fleck > .3)] = 'polished_andesite'
            top[court & (broad < -.85)] = 'stone_bricks'
            spokes = (dx == 0) | (dz == 0) | (abs(dx) == abs(dz))
            top[court & spokes] = 'polished_tuff'
            top[court & ((abs(r - 10) < .56) | (abs(r - 25) < .56))] = BRONZE
            top[court & (abs(r - 18) < 1.12)] = 'smooth_stone'
            top[court & (r >= 26.3)] = 'tuff_bricks'
            top[court & (r >= 26.3) & (fleck > .16)] = 'mossy_stone_bricks'
            top[court & (r >= 26.3) & spokes] = jewel

        def ring(point, radius, spring=False):
            x, z = X - point[0], Z - point[1]
            d = np.hypot(x, z)
            rays = (x == 0) | (z == 0) | (abs(x) == abs(z))
            rim = (d <= radius) & (d > radius - .95)
            top[rim] = 'polished_deepslate'
            top[rim & rays] = GILT
            top[d <= radius - .95] = 'polished_andesite'
            top[(d <= radius - .95) & rays] = jewel
            top[d <= radius - 2] = enamel
            if radius >= 6:
                top[(d <= radius - 2) & rays] = BRONZE
                top[d <= radius - 3] = glass
                bed[d <= radius - 3] = jewel
                bed[(d <= radius - 3) & rays] = light
                top[rim & rays] = light if spring else jewel

        for point in base['guards']:
            ring(point, 3.5)
        for lane in plan['lanes']:
            for point in base['tower'][lane]:
                ring(point, 3.5)
            ring(base['inhibitor'][lane], 4.5)
        ring(base['nexus'], 6.5)
        ring(base['fountain'], 7.25, True)


def build(a, grid, plan):
    """Write only walkable columns, never altering the collision or vision mask."""
    walk = ~grid['wall']
    clearance = nd.distance_transform_edt(walk)
    rng = np.random.default_rng(703)

    def patch(size):
        field = nd.gaussian_filter(rng.standard_normal(X.shape), size)
        return field / field.std()

    broad, fleck = patch(2.5), patch(.66)
    top = np.full(X.shape, 'stone', dtype=object)
    bed = np.full(X.shape, 'tuff', dtype=object)
    if plan['key'] == 'abyss':
        _bridge(top, clearance, broad, fleck)
        a[walk, 16] = 'deepslate_bricks'
        a[walk, 17] = 'tuff_bricks'
        bed[:] = 'stone_bricks'
    else:
        _rift(top, bed, plan, clearance, broad, fleck, grid)
    _bases(top, bed, plan, broad, fleck)
    top[grid['brush'] != 0] = 'moss_block'
    a[walk, 18] = bed[walk]
    a[walk, 19] = top[walk]
