"""North-up terrain plate for the Rift menu and minimap, sampled from the final [z,x,y] columns.

The client supplies unit markers, allegiance colours and fog. The paving here belongs to the
floor, so an empty tower socket stays accurate when the tower falls or teams switch sides.
"""
from pathlib import Path
from random import Random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter
from scipy import ndimage as nd
from voxelize import distance

OUTPUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/mobarena/textures/gui/maps/rift.png'
SIZE = 1024
SCALE = SIZE / 225


def _up(a):
    return np.asarray(Image.fromarray(np.asarray(a, np.float32)).resize((SIZE, SIZE), Image.Resampling.BICUBIC))


def _edge(mask):
    """Signed shoreline in block units, softly chamfering the one-block steps."""
    mask = np.asarray(mask, bool)
    d = nd.distance_transform_edt(mask) - nd.distance_transform_edt(~mask)
    return _up(nd.gaussian_filter((d - .5 * np.sign(d)).astype('f'), .46))


def _ramp(x):
    t = np.clip(x, 0, 1)
    return t * t * (3 - 2*t)


def _paint(img, colour, alpha):
    a = alpha[..., None]
    img += (np.asarray(colour, np.float32) - img) * a


def _relief(tops):
    """Sun from the upper left. Tall trees cast shadows without moving their walkable edge."""
    height = np.maximum(0, tops - 19).astype('f')
    shadow = height * 0
    for step in range(1, 11):
        source = nd.shift(height, (step, round(step * .62)), order=0, mode='nearest')
        shadow = np.maximum(shadow, (source - height - step * 1.58) / 3)
    shade = _up(nd.gaussian_filter(shadow.clip(0, 1), .68))
    ao = _up(nd.gaussian_filter(np.clip(nd.maximum_filter(height, 3)-height, 0, 2) / 2, .56))
    # The higher frequency component retains facets of the individual, uneven stone courses.
    smooth = nd.gaussian_filter(height, .78)
    slope = nd.sobel(smooth, 0) * .12 + nd.sobel(smooth, 1) * .085
    facets = nd.sobel(height, 0) * .1 + nd.sobel(height, 1) * .075
    light = _up(np.tanh(slope) * .26 + np.tanh(facets - slope) * .14)
    return (1.02 + light - shade * .32 - ao * .21).clip(.43, 1.40)


def _masonry(img, point, radius, mode, grain):
    """Local stone and brass inlays. The caller clips these to the walkable floor."""
    cx, cz = [(v + 112.5) * SCALE for v in point]
    reach = (radius + 1) * SCALE
    x0, z0 = max(0, int(cx-reach)), max(0, int(cz-reach))
    sl = np.s_[z0:int(cz+reach+1), x0:int(cx+reach+1)]
    patch = img[sl]
    z, x = np.indices(patch.shape[:2], dtype='f')
    x, z = (x+x0+.5-cx) / SCALE, (z+z0+.5-cz) / SCALE
    r, theta = np.hypot(x, z), np.arctan2(z, x)
    stone = np.empty_like(patch)
    court = mode == 'court'
    stone[:] = (126, 143, 139) if court else (96, 112, 113)
    course = radius / (10 if court else 4)
    level = np.floor(r / course)
    sectors = theta * (6 + level * 5) / (2*np.pi) + .33 * level
    joint = (r % course < .15) | ((sectors % 1 < .07) & (level > 0))
    shade = 6 * np.cos(np.floor(sectors)*2.1 + level) + 9 * grain[sl] - joint * 19
    stone += shade[..., None]
    if court:
        rings = [radius-1, radius*.67, radius*.38]
        spokes = np.abs(np.sin(theta*4)) * r < 1
        stone[spokes] *= .82
    else:
        rings = [radius-.28, radius*.58]
        _paint(stone, (54, 77, 83), _ramp((radius*.59-r)*4))
        facets = (np.cos(theta*4)*.5+.5) * _ramp((radius*.52-r)*3)
        _paint(stone, (107, 125, 119), facets)
        if mode in ('dragon', 'baron', 'spring'):
            glow = {'dragon': (224, 120, 58), 'baron': (137, 99, 208), 'spring': (101, 205, 190)}[mode]
            _paint(stone, glow, .77 * np.exp(-np.square(r/(radius*.44))))
    for ring in rings:
        edge = abs(r - ring)
        _paint(stone, (35, 49, 55), .53*_ramp((.62-edge)*4))
        _paint(stone, (212, 180, 119), .79*_ramp((.28-edge)*6) * (np.cos(theta*8) < .92))
    _paint(patch, stone, _ramp((radius-r)*(.46 if court else 1.6)))


def _trees(img, a, height, leaf, rng):
    """Paint tiered, sunlit crowns directly over the surviving trunk columns, back to front."""
    trees = a[:, :, 20:]
    pine = np.any(trees == 'spruce_log', axis=2)
    trunks = pine | np.any(trees == 'oak_log', axis=2)
    canopy = nd.uniform_filter(leaf.astype('f'), 5)
    draw = ImageDraw.Draw(img, 'RGBA')
    for z, x in zip(*np.where(trunks & (canopy > .13))):
        px, pz = (x+.5)*SCALE, (z+.5)*SCALE
        r = SCALE * (.85 + 1.68*canopy[z, x]) * rng.uniform(.81, 1.17)
        sun = rng.uniform(.84, 1.12) * (.84 + .022*height[z, x])
        def tint(rgb):
            return tuple(int(v*sun) for v in rgb)
        draw.ellipse((px-r*.68, pz-r*.65, px+r*1.18, pz+r*1.03), (6, 25, 36, 137))
        if pine[z, x]:
            # Three overlapping whorls, each with a light face and a lee face.
            for j in range(3):
                w = r*(.96-.19*j)
                sy = pz+r*(.70-j*.52)
                tip = (px+rng.uniform(-.18,.11)*w, sy-w*1.34)
                left = (px-w, sy+.06*w)
                right = (px+w, sy+.18*w)
                low = (px+w*.18, sy+.26*w)
                draw.polygon([left, tip, right, low], tint((14, 48+6*j, 55+4*j)))
                draw.polygon([left, tip, low, (px-w*.28, sy-w*.09)], tint((32+j*8, 92+11*j, 81+6*j)))
                draw.line([left, tip], tint((93+12*j, 144+10*j, 102+7*j)))
        else:
            for dx, dz, k in [(.29,.30,.76),(-.37,.18,.64),(.36,-.32,.63),(-.13,-.45,.66)]:
                cx, cz, w = px+r*dx, pz+r*dz, r*k*rng.uniform(.82,1.14)
                draw.ellipse((cx-w, cz-w, cx+w, cz+w), tint((22, 65, 61)))
                draw.ellipse((cx-w, cz-w, cx+w*.66, cz+w*.46), tint((62, 114, 73)))
                draw.arc((cx-w, cz-w, cx+w, cz+w), 178, 282, tint((147, 166, 86)))


def build(a, grid, plan):
    """Write one deterministic 1024² texture. No source image, entity or HUD data is needed."""
    if plan['key'] != 'rift' or a.shape != (225, 225, 35):
        raise ValueError('Expected the final 225 x 225 x 35 Rift columns')
    rng = np.random.default_rng(54031)
    def noise(width):
        return _up(rng.standard_normal((width, width), dtype='f'))
    broad, broken, speck = noise(24), noise(117), noise(452)
    fleck = .45*broad + .45*broken + .22*speck
    grain = noise(SIZE)
    axis = (np.arange(SIZE, dtype='f')+.5)/SCALE - 112.5
    x, z = axis[None, :], axis[:, None]
    tops = 34 - np.argmax(a[:, :, ::-1] != 'air', axis=2)
    top = np.take_along_axis(a, tops[..., None], axis=2)[:, :, 0]
    leaf = np.isin(top, [s for s in np.unique(top) if s.endswith('_leaves')])
    floor = a[:, :, 19]
    walls = grid['wall'] & ~grid['merchant']
    ridges = _edge(walls) + .06*speck
    # "path" is the imported jungle trail. The paved lanes are separate courses laid
    # around the authored minion waypoints by paving._rift, including the central ford.
    lanes = np.minimum.reduce([distance(route) for route in plan['routes'] if route])
    lane = 4.45 - _up(lanes)
    river = _edge(grid['river'] & (lanes > 4.15) & ~walls)
    brush = _edge(grid['brush'] > 0)
    # Mottled heath, with ochre earth visible on worn paths through the jungle.
    img = np.empty((SIZE, SIZE, 3), dtype='f')
    img[:] = (68, 120, 84)
    img += fleck[..., None] * [18, 19, 9]
    dirt = np.isin(floor, ['packed_mud', 'coarse_dirt', 'rooted_dirt', 'dirt', 'gravel'])
    dirt |= grid['path'] & (lanes > 5.9)
    _paint(img, (165, 145, 98), .86*_up(nd.gaussian_filter(dirt.astype('f'), .66)).clip(0, 1))
    # Pale worn flagstones with interrupted joints and a moss shoulder.
    p, q = (x+z)*.7071, (x-z)*.7071
    joints = ((p % 2.35 < .18) | ((q+np.floor(p/2.35)*1.5) % 3.9 < .16)) & (broken > -.35)
    road = _ramp((lane+.23+.25*fleck)*.75)
    _paint(img, (197, 177, 137), road*.93)
    img += ((fleck*13 - joints*17 + np.sin(p*2.68)*2)*road)[..., None]
    _paint(img, (226, 204, 147), .46*np.exp(-((lane-1.04)*3)**2))
    # Shoals brighten towards the banks. The ford and the clearings come from the masks.
    wet = _ramp((river + .2 + .07*speck)*2.7)
    _paint(img, (32, 103, 134), wet)
    _paint(img, (78, 184, 177), wet*np.exp(-np.maximum(0, river)*.32))
    waves = np.sin(4*q + np.sin(p*.6) + .87*broken)
    shimmer = np.maximum(0, waves-.76) * np.maximum(0, fleck+.1)
    img += (wet*(broken*4 + shimmer*105 + 50*np.exp(-((river-.42)*4)**2)))[..., None]
    for base in plan['bases']:
        _masonry(img, base['nexus'], 27.2, 'court', fleck)
        _masonry(img, base['nexus'], 6.5, 'core', fleck)
        _masonry(img, base['fountain'], 7.25, 'spring', fleck)
        for point in base['guards']:
            _masonry(img, point, 3.5, 'stone', fleck)
        for i in plan['lanes']:
            _masonry(img, base['inhibitor'][i], 4.5, 'stone', fleck)
            for point in base['tower'][i]:
                _masonry(img, point, 3.5, 'stone', fleck)
    for _, kind, _, cx, cz in plan['camps']:
        if kind in ('dragon', 'baron'):
            _masonry(img, (cx, cz), 7.35, kind, fleck)
    # Dark fault lines at the foot of ledges, stone ridges, turfed crests and a deep canopy.
    _paint(img, (24, 41, 49), .78*_ramp((ridges+1)*1.7))
    stone = _ramp((ridges-.05)*2.1)
    _paint(img, (90, 104, 107), stone)
    # Give the flat ramparts an exposed upper lip and broken masonry joints. Avoid
    # extending this high-contrast edge past the actual collision footprint.
    caps = np.isin(top, ['polished_andesite', 'chiseled_tuff_bricks', 'tuff_bricks',
                         'stone_bricks', 'dark_prismarine', 'red_nether_bricks'])
    courses = _up(caps).clip(0, 1)*stone
    seams = ((z % 1.63 < .17) | ((x + np.floor(z/1.63)*1.32) % 2.8 < .18))
    img += (courses * (15 - 28*seams))[..., None]
    lip = np.exp(-((ridges-.78)*3.4)**2)
    img += (lip * (12 + 7*broken))[..., None]
    moss = np.isin(top, ['moss_block','mossy_cobblestone','mossy_stone_bricks'])
    _paint(img, (62, 102, 74), _up(moss & walls).clip(0,1)*.91)
    _paint(img, (22, 66, 69), _up(leaf).clip(0,1))
    img += (fleck*_ramp(ridges)*11)[..., None]
    # Bright brush is walkable and must remain separate from raised trees.
    _paint(img, (30, 69, 45), _ramp((brush+.37)*3))
    _paint(img, (123, 181, 61), _ramp(brush*1.8))
    blades = np.sin((x-z*.39)*9 + broken*2.5)
    img += (_ramp(brush)*(blades*18 + 22*fleck + grain*5))[..., None]
    img *= _relief(tops)[..., None]
    img += (grain*2.6 + speck*3)[..., None]
    lamps = np.isin(top, ['sea_lantern','ochre_froglight','pearlescent_froglight'])
    img += _up(nd.gaussian_filter(lamps.astype('f'), .72)).clip(0,1)[..., None]*[228, 153, 58]
    plate = Image.fromarray(img.clip(0,255).astype('uint8'))
    _trees(plate, a, tops-19, leaf, Random(1817))
    # Fade the outermost impassable forest, without darkening the playable corners.
    rim = _ramp((np.maximum(abs(x),abs(z))-101)/11)
    img = np.asarray(plate).astype('f')
    _paint(img, (9, 27, 41), .66 * rim * _ramp(ridges+.5))
    plate = Image.fromarray(img.clip(0,255).astype('uint8')).filter(ImageFilter.UnsharpMask(1.1, 57, 3))
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    plate.save(OUTPUT)
