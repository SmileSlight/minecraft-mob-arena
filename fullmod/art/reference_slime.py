"""Faceted, hollow chartreuse gel mantle around a suspended forest-green core."""
import math

from costume_shapes import A, C, D, E, M, P, S, T, MonsterShape
from dragon_facets import facet


PALETTES = {"slime": ("77db50", "154728", "5d6941", "dcff8b",
                     "71b849", "a0fc38", "0a1c15", "538448")}
EXTRA_MATERIALS = {"slime": {
    "LIME": "a5e951", "APPLE": "68b43c", "GLASS": "a5ec86", "SKIRT": "6ab63b",
    "CLEAR_FACE": "75c656",
    "WET_EDGE": "d5f59a", "MOSS": "657346", "SHALE": "4f5543",
    "CORE_LIT": "387849", "CORE_GREEN": "1a5932", "CORE_SHADE": "123823",
    "RIM": "4c7451", "ORBIT": "102919", "BUBBLE": "b7e969",
}}
ALPHAS = {"slime": {C: 45, "LIME": 82, "APPLE": 63, "GLASS": 46, "SKIRT": 105,
                    "CLEAR_FACE": 28,
                    "WET_EDGE": 109, "BUBBLE": 131}}
FLAT_MATERIALS = {"slime": (C, P, A, M, E, D, S, T, *EXTRA_MATERIALS["slime"])}
BONE_EMISSIVE = {"slime": {"face": (E,)}}


def _gel_finish(color, glint):
    """Soft transmission across one facet; the core keeps a quieter satin finish."""
    rgb = tuple(int(color[i:i+2], 16) for i in (0,2,4))
    palette = []
    for i in range(32):
        shift = i/31 - .44
        palette.append("".join(f"{max(0,min(255,round(c*(1 + .41*shift) + v*shift))):02x}"
                               for c,v in zip(rgb, (24,28,18))))
    digits = "0123456789abcdefghijklmnopqrstuv"
    rows = []
    for y in range(24):
        row = []
        for x in range(24):
            u, v = x/23, y/23
            sheen = .54 - .22*v + .11*math.cos(math.pi*(u + .28*v))
            if glint:
                sheen += .27*math.exp(-((v + .55*u - .30)/.12)**2) * (1 - .7*u)
                sheen -= .10*math.exp(-((.67*u - v + .18)/.22)**2)
            row.append(digits[max(0, min(31, round(sheen*31)))])
        rows.append("".join(row))
    return {"palette": palette, "rows": rows, "faces": [(0,0,24,24)] * 6}


_COLORS = dict(zip((C,P,T,A,M,E,D,S), PALETTES["slime"])) | EXTRA_MATERIALS["slime"]
MATERIAL_TEXTURES = {"slime": {key: _gel_finish(_COLORS[key], is_glass)
                      for key,is_glass in ((C,True),("LIME",True),("APPLE",True),("SKIRT",True),
                                           ("GLASS",True),("CLEAR_FACE",True),(P,False),
                                           ("CORE_GREEN",False),("CORE_LIT",False),("CORE_SHADE",False))}}


def _ring(y, rx, rz, angles, jitter, dx=0, dz=0):
    return [(dx + rx * math.sin(angle) * (1 + jitter[i]),
             y + (.18 * math.sin(2 * angle + y) if rx > 1 and y < 10.75 else 0),
             dz - rz * math.cos(angle) * (1 + jitter[i]))
            for i, angle in enumerate(angles)]


def _surface(mesh, node, rings, materials, glass=False):
    """Only the thin skin is translucent; no radial partitions cross the core."""
    for j, (upper, lower) in enumerate(zip(rings, rings[1:])):
        for k in range(len(upper)):
            front = [row[(k + i) % len(row)] for i in range(2) for row in (upper, lower)]
            choices = materials[j]
            material = choices[(k * 7 + j * 3) % len(choices)]
            thickness = .968 if glass else .88
            corners = [point for x,y,z in front
                       for point in ((x,y,z), (x * thickness, y, z * thickness))]
            facet(mesh, node, material, corners)


def _liquid_edge(mesh, bone, start, end, width):
    # A few slender, broken reflections pick out large, irregular facet edges.
    mx = (start[0] + end[0]) / 2
    mz = (start[2] + end[2]) / 2
    r = max(.1, math.hypot(mx, mz))
    outward = (mx / r * .032, 0, mz / r * .032)
    dx, dy, dz = (b - a for a, b in zip(start, end))
    r = max(.1, math.hypot(dx, dz))
    side = (width * dz / r, .015, -width * dx / r)
    corners = []
    for along in (start, end):
        for sign in (-1, 1):
            for depth in (0, 1):
                corners.append(tuple(along[n] + sign * side[n] + (1 + depth) * outward[n]
                                     for n in range(3)))
    facet(mesh, bone, "WET_EDGE", corners)


def _nodule(mesh, bone, material, x, y, z, w, h, d):
    # A crooked octahedral inclusion. Two rings share the widest faces.
    def point(side, level, edge, half):
        scale = .28 if level in (0, 2) else 1
        return (x + w * scale * side + (level - 1) * .11 * w,
                y + h * (level - 1) + edge * h * .06,
                z + d * scale * edge + half * d * .06)
    for half in (0, 1):
        facet(mesh, bone, material, [point(side, half + level, edge, half)
              for side in (-1, 1) for level in (0, 1) for edge in (-1, 1)])


def _expression(mesh, face):
    def panel(material, near, far, front_offset):
        # Both eye halves follow the two sloping planes at the front of the core.
        ends = sorted((near, far))
        corners = [(x, y, -6.12 + max(0, abs(x) - 1.7) * .34 + front_offset + depth)
                   for x, top, bottom in ends for y in (top, bottom) for depth in (0, .16)]
        facet(mesh, face, material, corners)

    for side in (-1, 1):
        panel("RIM", (side * 1.62, .34, 1.68), (side * 4.62, -1.74, 1.18), -.17)
        panel("ORBIT", (side * 1.69, .39, 1.48), (side * 4.40, -1.55, 1.02), -.26)
        panel(E, (side * 2.07, .35, .52), (side * 3.92, -.98, .42), -.36)
    for side in (-1, 1):
        panel("RIM", (0, 2.82, 4.05), (side * 1.48, 2.44, 3.52), -.12)
        panel(D, (0, 2.88, 3.72), (side * 1.32, 2.53, 3.37), -.22)


def model(style="slime"):
    if style != "slime":
        raise ValueError(style)
    mesh = MonsterShape()
    # The established squash animation pivots at Y=13.2 and keeps the sole at local 10.8.
    mesh.bone("body", offset=(0, 13.2, 0))
    shell = mesh.bone("shell", "body")
    core = mesh.bone("core", "body")
    face = mesh.bone("face", core)
    count = 11
    angles = [(i - .48) * math.tau / count for i in range(count)]
    jitter = (.018, -.009, .04, -.027, .015, .025, -.023, .036, -.008, -.022, .012)
    # Slightly off-centre glass crown, steep shoulders and a heavy flared footing.
    levels = [(-10.86, .11, .10, .48, .14), (-8.85, 5.38, 4.9, .28, .15),
              (-2.9, 8.03, 7.5, -.12, .18), (4.0, 8.45, 8.0, 0, -.03),
              (7.5, 9.16, 8.56, -.10, .08), (8.91, 10.76, 10.10, -.06, .04),
              (10.45, 10.1, 9.5, .02, .04), (10.8, 8.9, 8.35, .06, .02)]
    mantle = [_ring(y, w, d, [a + (.09 if j in (1,3,5) else 0) for a in angles],
                    jitter, dx, dz) for j,(y,w,d,dx,dz) in enumerate(levels)]
    _surface(mesh, shell, mantle,
             [("LIME","GLASS",C),("LIME",C,"APPLE",C), ("CLEAR_FACE","GLASS","CLEAR_FACE",C),
              ("CLEAR_FACE","APPLE","GLASS"),("LIME","GLASS",C),("SKIRT","APPLE",C),("SKIRT",)], glass=True)
    for j, k, across in ((1,0,True),(1,9,True),(1,2,False),(2,9,False),(4,10,False),
                         (5,1,True),(5,8,True),(2,4,False),(1,6,True),(4,6,False)):
        start = mantle[j][k]
        end = mantle[j][(k+1)%count] if across else mantle[j+1][k]
        end = tuple(a + (b-a)*.74 for a,b in zip(start,end))
        _liquid_edge(mesh, shell, start, end, .033)

    core_angles = [(i - .5) * math.tau / 8 for i in range(8)]
    still = (0,) * 8
    lens = [_ring(y,w,d,core_angles, still, dx, .12) for y,w,d,dx in
            ((-5.67,.22,.27,.25),(-4.56,4.5,4.72,.1),(-1.65,6.54,6.70,0),
             (4.08,6.43,6.47,0),(6.44,5.26,5.47,-.13),(6.82,.2,.26,-.16))]
    _surface(mesh, core, lens, [("CORE_LIT","CORE_GREEN"),("CORE_GREEN","CORE_LIT",P),
                                (P,"CORE_GREEN",P,"CORE_SHADE"),("CORE_SHADE",P),("CORE_SHADE",)])
    _expression(mesh, face)
    pebbles = mesh.bone("pebbles", "body")
    for i,(x,y,z,size) in enumerate(((-6.2,7.6,-4.65,.77),(4.48,7.96,-6.32,.99),
                       (6.7,5.08,-1.50,.65),(-6.7,6.7,3.37,.61),
                       (3.01,8.64,6.58,.73),(-2.35,7.30,6.3,.58))):
        _nodule(mesh, pebbles, ("SHALE","MOSS",T)[i%3], x,y,z,size,size*.83,size*.8)
    bubbles = mesh.bone("bubbles", "body")
    for x,y,z,r in ((6.72,2.86,-3.55,.36),(-5.9,4.3,-4.45,.34),(3.86,4.7,-6.4,.46),
                    (6.13,-1.65,-4.41,.20),(-2.5,-4.08,-5.34,.16),(-6.58,1.1,3.09,.33),
                    (5.8,3.9,4.0,.38),(2.4,5.1,6.32,.31),(-4.0,.7,5.08,.17)):
        _nodule(mesh, bubbles, "BUBBLE", x,y,z, r,r*1.08,r*.91)
        _nodule(mesh, bubbles, A, x-r*.24,y-r*.38,z-r*.71,r*.20,r*.13,r*.11)
    return mesh.bones
