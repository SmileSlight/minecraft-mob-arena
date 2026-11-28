"""Five courses of fractured basalt around a molten spring. Y is down, -Z faces forward."""

import math
from pathlib import Path
from random import Random

from PIL import Image, ImageChops, ImageFilter
from costume_shapes import MonsterShape
from dragon_facets import facet
from magma_gilt import gilt


STYLE = "magma_cube"
REFERENCE = Path(__file__).resolve().parents[2] / "docs/art-concepts-v7-monsters/reference-updates/eight-heroes/magma_cube.jpg"
PALETTES = {STYLE: ("373337", "48434a", "80643d", "ff7813", "242024", "ffdf56", "1b1719", "c33607")}
EXTRA_MATERIALS = {STYLE: {"BASALT_SLATE": "514b53", "BASALT_SHADE": "282327",
                          "GILT_SHADE": "4c3825", "GILT_EDGE": "bda16b", "EYE_ORANGE": "ff940c",
                          "FISSURE_COAL": "993309", "FISSURE_LAVA": "ff7408", "FISSURE_HOT": "ffac23"}}
BONE_EMISSIVE = {STYLE: {"body": ("EYE", "ACCENT", "SECONDARY", "EYE_ORANGE",
                                 "FISSURE_COAL", "FISSURE_LAVA", "FISSURE_HOT")}}
PAINTED_ROCK = {"CLOTH", "PLATE", "BASALT_SLATE", "BASALT_SHADE"}
# (half width, height, irregular blocks across X). The crown tapers to 68% of the base.
COURSES = ((12.9, 5.65, 5), (11.9, 5.55, 5), (11.1, 5.12, 4),
           (10.1, 5.55, 5), (9.10, 4.80, 4))


def _square(x, z):
    """Clip the four corners of the stone stack, leaving broad flat faces."""
    return x * (1 - .148 * abs(z)**4), z * (1 - .148 * abs(x)**4)


def _block_course(mesh, bone, tier, radius, height, n):
    rng = Random(4751 + 73*tier)
    grid = []
    for ix in range(n + 1):
        col = []
        for iz in range(n + 1):
            x, z = -1 + 2*ix/n, -1 + 2*iz/n
            x += rng.uniform(-.34,.34)/n if 0 < ix < n else rng.uniform(-.013,.013)
            z += rng.uniform(-.42,.42)/n if 0 < iz < n else rng.uniform(-.014,.014)
            x, z = _square(x, z)
            crown = (1 - min(1, max(abs(x),abs(z)))) * (.48 if tier == 4 else .08)
            col.append((x*radius, z*radius, rng.uniform(-.28,.32)-crown, rng.uniform(-.23,.26)))
        grid.append(col)
    for ix in range(n):
        for iz in range(n):
            square = [grid[ix+i][iz+j] for i in (0,1) for j in (0,1)]
            cx = sum(p[0] for p in square)/4
            cz = sum(p[1] for p in square)/4
            rings = []
            # Loosen the outer courses into distinct angular boulders. Shared
            # shoulders nearly meet, but the chamfers leave deep crooked seams.
            for level, spread in ((-.50,.91),(-.26,1.015),(.18,1.014),(.55,.80)):
                ring = []
                for x,z,cap,base in square:
                    if tier == 4 and level == -.50:
                        # The crown is one continuous weathered cap with an
                        # irregular chipped underside, not a grid of paving stones.
                        ring.append((x*.948, height*level+cap, z*.948))
                        continue
                    f = spread + rng.uniform(-.07,.06) if abs(level) > .4 else spread + rng.uniform(-.035,.02)
                    bevel = rng.uniform(-.69,.63) if abs(level) < .4 else rng.uniform(-.31,.43)
                    ring.append((cx+(x-cx)*f, height*level + (cap if level<0 else base) + bevel, cz+(z-cz)*f))
                rings.append(ring)
            stone = rng.choice(("PLATE","CLOTH","PLATE","BASALT_SLATE","CLOTH"))
            # A projecting fracture ridge splits the outer rock into two
            # inclined faces, so even a single slab never reads as brickwork.
            if iz in (0,n-1) or ix in (0,n-1):
                across_x = iz in (0,n-1)
                surface = (0 if iz==0 else 1) if across_x else (0 if ix==0 else 1)
                mids = []
                for j,ring in enumerate(rings):
                    mid = []
                    t = .30 + .39*rng.random()
                    for column in (0,1):
                        a,b = (ring[column],ring[2+column]) if across_x else (ring[column*2],ring[column*2+1])
                        x,y,z = (a[i]+(b[i]-a[i])*t for i in range(3))
                        if column == surface:
                            outward = (-1 if surface==0 else 1) * ((.34,.87,.75,.12)[j]+rng.uniform(-.10,.30))
                            if across_x: z += outward
                            else: x += outward
                            y += rng.uniform(-.78,.87) if tier!=4 or j!=0 else 0
                        mid.append((x,y,z))
                    mids.append(mid)
                for half in (0,1):
                    section = []
                    for ring,mid in zip(rings,mids):
                        if across_x: section.append(ring[:2]+mid if half==0 else mid+ring[2:])
                        else: section.append([ring[0],mid[0],ring[2],mid[1]] if half==0 else [mid[0],ring[1],mid[1],ring[3]])
                    _stone_faces(mesh,bone,section,stone)
            else:
                _stone_faces(mesh,bone,rings,stone)


def _stone_faces(mesh,bone,rings,stone):
    if bone == "layer_3":
        # Cut the face stones back into two sockets before adding the lids.
        # Interpolating the recessed vertices clears the complete aperture.
        for ring in rings:
            for i,(x,y,z) in enumerate(ring):
                if z < -7.3:
                    side = min(1,max(0,abs(x)-.30),max(0,8.15-abs(x)))
                    ring[i] = (x,y,z+2.22*side)
    for j,(upper,lower) in enumerate(zip(rings,rings[1:])):
        material = "BASALT_SHADE" if j == 2 else stone
        facet(mesh,bone,material,[row[side*2+depth]
              for side in (0,1) for row in (upper,lower) for depth in (0,1)])


def _shell_wedge(mesh, bone, material, a, b, high, low):
    """Join two circumferential cuts. Each cut has outer/inner, top/bottom corners."""
    facet(mesh,bone,material,[cut[vertical][depth] for cut in (a,b)
                              for vertical in (high,low) for depth in (0,1)])


def _bedrock(mesh, bone, radius, height):
    """Deep creases between the raised chunks expose the same slab of stone."""
    ring = []
    for k in range(16):
        angle = math.tau*k/16
        x,z = math.sin(angle), -math.cos(angle)
        edge = max(abs(x),abs(z))
        x,z = _square(x/edge,z/edge)
        ring.append([((x*radius*r, height*y, z*radius*r), (x*.15,height*y,z*.15))
                     for r,y in ((.88,-.42),(.904,.43))])
    for k,cut in enumerate(ring):
        _shell_wedge(mesh,bone,"BASALT_SHADE",cut,ring[(k+1)%16],0,1)


def _melt(mesh,bone,tier,radius,height):
    # Fractures between courses: the amber liquid is recessed below the rock
    # shoulders, with irregular menisci and periodic nearly white hot pools.
    cuts = []
    for k in range(32):
        ang = math.tau*k/32
        x, z = math.sin(ang), -math.cos(ang)
        span = max(abs(x),abs(z))
        x,z = _square(x/span,z/span)
        lip = -.5*height - .18 + .48*math.sin(3*ang+tier*.64) + .25*math.cos(9*ang+tier)
        radius_at = radius*(.887 + .03*math.sin(7*ang+tier))
        cut = []
        for dy, r in ((-.79,.908),(-.24,.982),(.03,1.0),(.36,.99),(.88,.925)):
            y = lip + dy
            cut.append(((x*r*radius_at, y, z*r*radius_at),
                        (x*.65*radius_at, y+.10, z*.65*radius_at)))
        cuts.append(cut)
    for k,a in enumerate(cuts):
        b = cuts[(k+1)%len(cuts)]
        for j,material in enumerate(("FISSURE_COAL", "FISSURE_LAVA",
                                      "FISSURE_HOT" if (k+3*tier)%7 in (0,1) else "FISSURE_LAVA","FISSURE_COAL")):
            _shell_wedge(mesh,bone,material,a,b,j,j+1)


def _face_plate(mesh,bone,material,outline,z_at,relief):
    """Extrude an oblique front-facing quadrilateral. Ordering is LT, RT, RB, LB."""
    if outline[0][0] > outline[1][0]:
        outline = [outline[i] for i in (1,0,3,2)]
    facet(mesh,bone,material,[(x,y,z_at(x)-front) for index in (0,3,1,2)
                              for x,y in [outline[index]] for front in (relief,0)])


def _eyes(mesh,bone,radius):
    def front(x):
        return -radius*(1.028-.148*(abs(x)/radius)**4)
    for sign in (-1,1):
        def eye(material, contour, offset, thickness):
            _face_plate(mesh,bone,material,[(sign*x,y) for x,y in contour],lambda x: front(x)-offset,thickness)
        # Stone brows pinch toward the centre. The lowest, narrowest tip of
        # each incandescent eye is at the nose; there is no cartoon pupil.
        eye("BASALT_SHADE",[(.80,.80),(7.12,-2.32),(6.63,1.12),(1.60,2.47)],-1.30,1.52)
        eye("DARK",[(1.23,1.34),(6.82,-2.05),(6.10,1.0),(2.05,2.19)],.21,.035)
        eye("SECONDARY",[(1.70,1.36),(6.32,-1.56),(5.88,.75),(2.16,1.88)],.24,.06)
        eye("EYE_ORANGE",[(2.04,1.36),(6.03,-1.28),(5.60,.65),(2.38,1.66)],.31,.055)
        eye("EYE",[(2.47,1.33),(5.52,-.65),(5.13,.56),(2.62,1.50)],.38,.04)
        eye("CLOTH",[(.91,.79),(6.97,-2.13),(6.59,-1.80),(1.29,1.39)],-1.02,1.46)


def model(style=STYLE):
    if style != STYLE:
        raise KeyError(style)
    mesh=MonsterShape()
    body=mesh.bone("body",offset=(0,24,0))
    core=mesh.bone("core",body,(0,-13.4,0))
    mesh.center(core,"SECONDARY",0,0,0,11.6,26.8,11.6)
    mesh.center(core,"ACCENT",0,0,0,9.7,26.7,12.0)
    bottom=0
    for i,(radius,height,n) in enumerate(COURSES):
        layer=mesh.bone(f"layer_{i}",body,(0,bottom-height/2,0))
        _bedrock(mesh,layer,radius,height)
        _block_course(mesh,layer,i,radius,height,n)
        if i < len(COURSES)-1:
            _melt(mesh,layer,i,radius,height)
        if i == 3: _eyes(mesh,layer,radius)
        if i in (0,4): gilt(mesh,layer,i,radius,height)
        bottom-=height+.36
    return mesh.bones


def _rock_board():
    """Extract neutral basalt reflectance. Eye, gold and lava belong to their own raised geometry."""
    with Image.open(REFERENCE) as ref:
        board = ref.convert("RGB")
    r,g,b = board.split()
    # Lift the darkest image shadows a little; world lights still shade the actual rock normals.
    rock = board.point([min(255, round(i*1.03+4)) for i in range(256)]*3)
    mask = ImageChops.subtract(r,b).point([255 if i < 21 else 0 for i in range(256)])
    mask = ImageChops.darker(mask, ImageChops.subtract(r,g).point([255 if i < 17 else 0 for i in range(256)]))
    mask = ImageChops.darker(mask, ImageChops.subtract(g,r).point([255 if i < 6 else 0 for i in range(256)]))
    mask = ImageChops.darker(mask, r.point([255 if 10 < i < 155 else 0 for i in range(256)]))
    tile = rock.crop((173,137,237,168))
    fill = Image.new("RGB", rock.size)
    for y in range(0,board.height,tile.height):
        for x in range(0,board.width,tile.width):
            fill.paste(tile,(x,y))
    return Image.composite(rock,fill,mask).filter(ImageFilter.GaussianBlur(.68))


def _fracture_strips():
    """Follow each pictured fault across the three figures and unwrap its hot and dark pockets."""
    with Image.open(REFERENCE) as ref:
        rock = ref.convert("RGB")
    rgb = rock.load()
    strips = {}
    for view, center in enumerate((228,638,1054)):
        for tier, row in enumerate((481,398,313,226)):
            strip = Image.new("RGB",(360,40))
            pixels = strip.load()
            span = (162,145,132,117)[tier]
            for col in range(360):
                u = center + round((col-180)*span/180)
                # A narrow neighbourhood follows the sloping seam through dark
                # inclusions instead of painting a stripe of constant temperature.
                def heat(py):
                    return sum(rgb[px,py][0]-.46*rgb[px,py][1]-.65*rgb[px,py][2]
                               for px in (u-2,u,u+2)) - 1.7*abs(py-row)
                peak = max(range(row-13,row+14),key=heat)
                for v in range(40):
                    r,g,b = rgb[u,peak+v-20]
                    if r < g*1.20+5 or r < b*1.38+4:
                        # A solid fleck in the molten material stays a cool clinker.
                        r,g,b = max(32,round(r*.87)), round(g*.47), round(b*.32)
                    pixels[col,v] = r,g,b
            strips[view,tier] = strip
    return strips


def _sample_patch(board, fissures, eye, corners, material, colors, size):
    """Project bind-space faces into the matching front, flank, back or crown swatch."""
    x,y,z = (sum(p[i] for p in corners)/4 for i in range(3))
    if material in {"EYE","EYE_ORANGE"}:
        eye_y = 24 - sum(height+.36 for _,height,_ in COURSES[:3]) - COURSES[3][1]/2
        coords = [(184+10.45*abs(px),295+11*(py-eye_y)) for px,py,_ in corners]
        patch = eye.transform(size,Image.Transform.QUAD,[c for i in (0,3,2,1) for c in coords[i]],Image.Resampling.BILINEAR)
        red,green,blue = patch.split()
        return Image.merge("RGB",(red.point([max(154,i) for i in range(256)]),
                                  green.point([max(49,i) for i in range(256)]),
                                  blue.point([min(112,i) for i in range(256)])))
    if material.startswith("FISSURE_"):
        seams = []
        floor = 24
        for _,height,_ in COURSES[:-1]:
            floor -= height
            seams.append(floor-.18)
            floor -= .36
        tier = min(range(4),key=lambda i: abs(seams[i]-y))
        radius = COURSES[tier][0]
        view = 1 if abs(x)>abs(z)*1.12 else 2 if z>0 else 0
        coords = []
        for px,py,pz in corners:
            across = (pz if x>0 else -pz) if view==1 else -px if view==2 else px
            col = max(1,min(358,180 + 166*across/radius))
            row = max(1,min(38,20 + (py-seams[tier])*9))
            coords.append((col,row))
        patch = fissures[view,tier].transform(size,Image.Transform.QUAD,
                            [c for i in (0,3,2,1) for c in coords[i]],Image.Resampling.BILINEAR)
        gain = {"FISSURE_COAL":.78, "FISSURE_LAVA":1.02, "FISSURE_HOT":1.09}[material]
        return patch.point([min(255,round(i*gain)) for i in range(256)]*3)
    if material not in PAINTED_ROCK:
        # Keep true saturated lava out of the darker rock atlas. Borrow the
        # reference's fine grain from contiguous forehead planes, then tint it
        # to the metal/fissure material so no second painted eye can appear.
        base = colors[material]
        u = 176 + (x*1.8 + z*.6) % 40
        v = 139 + (y*1.13) % 14
        grain = board.transform(size,Image.Transform.EXTENT,(u,v,u+16,v+11),Image.Resampling.BILINEAR).convert("L")
        strength = .22 if material in ("DARK","ACCENT","EYE","EYE_ORANGE","SECONDARY") else .72
        return Image.merge("RGB", [grain.point([round(max(0,min(255,c + (i-65)*strength))) for i in range(256)]) for c in base])

    vx = tuple(corners[1][i]-corners[0][i] for i in range(3))
    vz = tuple(corners[3][i]-corners[0][i] for i in range(3))
    normal_y = vx[2]*vz[0] - vx[0]*vz[2]
    top = normal_y > .55*math.hypot(*vx)*math.hypot(*vz)
    side = abs(x) > abs(z)*1.12
    if top:
        coords = [(223+px*8.3,151+pz*1.6) for px,_,pz in corners]
    else:
        coords = []
        for px,py,pz in corners:
            if side:
                lateral,depth = (pz if x > 0 else -pz), abs(px)
                center = 638
            elif z > 0:
                lateral,depth = -px, pz
                center = 1054
            else:
                lateral,depth = px,-pz
                center = 228
            # The three drawings all expose a little of the figure's right
            # flank and crown; preserve the corresponding surface grain.
            u = center + (lateral*.965-depth*.26)*15.75
            v = 192 + py*14.5 + (depth*.965+lateral*.26)*2.25
            coords.append((u,v))
    sample = board.transform(size,Image.Transform.QUAD,
                        [c for i in (0,3,2,1) for c in coords[i]], Image.Resampling.BILINEAR)
    # The board already has dramatic lighting and dark silhouettes. Only
    # transfer their surface detail: geometry supplies the in-game shadows.
    base = {"BASALT_SHADE": (41,37,41), "CLOTH": (53,49,53),
            "PLATE": (58,54,58), "BASALT_SLATE": (64,59,63)}[material]
    seam_distance = min(abs(y-v) for v in (.87,6.78,12.26,18.17))
    bounce = max(0,1-seam_distance/1.45)*min(1,max(0,max(abs(x),abs(z))-7))
    return sample.point([round(c + .63*max(-26,min(43,i-53)) + light*bounce)
                         for c,light in zip(base,(22,5,0)) for i in range(256)])


def bake(mesh, shapes, colors, density, costume_faces, transform):
    """Bake the latest three-view reference into the regular UV atlas used by the game."""
    board = _rock_board()
    fissures = _fracture_strips()
    with Image.open(REFERENCE) as source:
        eye = source.convert("RGB")
    image = Image.new("RGB",(mesh["width"]*density,mesh["height"]*density))
    for name,bone in mesh["bones"].items():
        chain = [bone]
        while chain[-1]["parent"] is not None:
            chain.append(mesh["bones"][chain[-1]["parent"]])
        for i,box in enumerate(bone["boxes"]):
            material = shapes[name]["boxes"][i][0]
            for corners,u,v,width,height,_,_ in costume_faces(bone,i,box):
                world = list(corners)
                for parent in chain:
                    world = [transform(point,parent) for point in world]
                x,y = (box[0]+u)*density, (box[1]+v)*density
                size = (max(1,math.ceil(x+width*density)-math.floor(x)),
                        max(1,math.ceil(y+height*density)-math.floor(y)))
                patch = _sample_patch(board,fissures,eye,world,material,colors,size)
                image.paste(patch,(math.floor(x),math.floor(y)))
    return image
