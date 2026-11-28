"""Faceted bamboo guardian, sculpted on the existing four-footed combat rig."""
import math

from costume_shapes import Shape, C, P, T, A, M, E, D, S
from dragon_facets import facet, loft


PALETTES = {"panda": ("D8CBB1", "2D2B30", "344B36", "9D7E56", "E8DCC3", "C59458", "15151A", "705D48")}
EXTRA_MATERIALS = {"panda": {
    "PANDA_CREAM_SHADOW": "C9BAA3", "PANDA_CHARCOAL": "39363A",
    "PANDA_JADE_EDGE": "4C6348", "PANDA_JADE_FOLD": "253B2D",
    "PANDA_TOOTH": "E9D8B4", "PANDA_MOUTH": "3E2B30", "PANDA_FLANK": "B3A68F",
}}
FLAT_MATERIALS = {"panda": (E, "PANDA_TOOTH", "PANDA_MOUTH")}
CREAM_SHADOW, COAL = "PANDA_CREAM_SHADOW", "PANDA_CHARCOAL"
JADE_EDGE, JADE_FOLD = "PANDA_JADE_EDGE", "PANDA_JADE_FOLD"
TOOTH, MOUTH = "PANDA_TOOTH", "PANDA_MOUTH"


def barrel(mesh, bone, sections, material, sides=10, vertical=False):
    """Join elliptical cross sections with individually shaded polygon faces."""
    rings = []
    for i, (cx, cy, cz, rx, ry) in enumerate(sections):
        ring = []
        for j in range(sides):
            angle = (j + .5 + .10 * (i % 2)) * math.tau / sides
            x, y = rx * math.cos(angle), ry * math.sin(angle)
            ring.append((cx + x, cy, cz - y) if vertical else (cx + x, cy + y, cz))
        rings.append(ring)
    for i in range(len(rings) - 1):
        for j in range(sides):
            points = []
            for k in (j, (j + 1) % sides):
                for inward in (False, True):
                    for row in (i, i + 1):
                        p = rings[row][k]
                        center = sections[row]
                        points.append(tuple(a + .985 * (b-a) for a, b in zip(p,center)) if inward else p)
            shade = material(i, j) if callable(material) else material
            facet(mesh, bone, shade, points)


def point(mesh, bone, mat, a, waist, tip, radius):
    loft(mesh, bone, mat, [(*a, radius, radius * .73), (*waist, radius * .70, radius * .51),
                           (*tip, .025, .028)], beveled=False)


def panel(mesh, bone, mat, quad, thickness=(0, 0, .16)):
    a, b, c, d = quad
    corners = [tuple(x+t*offset for x,offset in zip(pos,thickness))
               for side in ((a,d), (b,c)) for pos in side for t in (0,1)]
    facet(mesh, bone, mat, corners)


def disc(mesh, bone, mat, center, rx, ry, depth, sides=12):
    x,y,z = center
    barrel(mesh,bone,[(x,y,z,rx,ry),(x,y,z+depth,rx,ry)],mat,sides)


def medallion(mesh, parent):
    node = mesh.bone("taiji_medallion", parent, (0, 3.95, -16.10), (7, 0, 0))
    disc(mesh,node,S,(0,0,0),2.26,2.26,.62,20)
    disc(mesh,node,A,(0,0,-.12),2.15,2.15,.22,20)
    radius = 1.86
    def border(y):
        edge = math.sqrt(max(0, radius*radius-y*y))
        half = radius/2
        partition = math.sqrt(max(0, half*half-(abs(y)-half)**2)) * (-1 if y >= 0 else 1)
        return (-edge, partition, edge)
    for i in range(18):
        y0, y1 = radius * (i/9-1), radius * ((i+1)/9-1)
        lo, hi = border(y0), border(y1)
        for k, mat in enumerate((D, M)):
            panel(mesh,node,mat,((lo[k],y0,-.16),(lo[k+1],y0,-.16),
                                 (hi[k+1],y1,-.16),(hi[k],y1,-.16)),(0,0,.07))
    disc(mesh,node,M,(0,-.93,-.22),.265,.265,.08,9)
    disc(mesh,node,D,(0,.93,-.22),.265,.265,.08,9)


def scarf(mesh, body):
    sash = mesh.bone("bamboo_sash", body)
    count = 22
    def curve(angle, across, inset):
        # Diagonal shawl from the withers down to the point of the breastbone.
        sn, cs = math.sin(angle), math.cos(angle)
        return (sn*(10.63-inset-.20*across),
                -3.40+cs*(6.85-inset)+across*(.19+.71*max(0,cs)),
                -8.85-5.45*cs+across*(.46+.46*max(0,-cs)))
    for i in range(count):
        angles = (math.tau * i/count, math.tau * (i+1)/count)
        for za, zb, mat in ((-2.05,-1.48,JADE_EDGE),(-1.48,.63,T),(.63,2.05,JADE_FOLD)):
            facet(mesh,sash,mat,[curve(angle,z,r) for angle in angles for r in (0,.38) for z in (za,zb)])
    # Two sewn ends emerge behind the medallion; stagger the hems and outside folds.
    for sign in (-1, 1):
        panel(mesh,sash,T,((sign*.15,3.1,-16.0),(sign*1.75,3,-15.84),
                           (sign*2.05,7.6,-14.78),(sign*.67,8.62-sign*.48,-15.00)))
        panel(mesh,sash,JADE_EDGE,((sign*.82,5.1,-15.61),(sign*1.06,5.04,-15.58),
                                  (sign*1.48,7.52,-14.99),(sign*1.16,7.91,-15.05)))
    medallion(mesh,sash)


def eye(mesh, head, sign, side):
    node = mesh.bone("eye_patch_"+side, head)
    # The patch follows the cheek plane and rises sharply at its outer brow.
    outline = [(1.12,-1.35),(3.43,-3.27),(4.7,-3.08),(5.83,-1.05),(4.92,1.48),(2.65,1.24),(1.58,.37)]
    def at(x,y,lift=0):
        return (sign*x, y, -7.70 + .234*x + .09*max(0,abs(y)-.7) - lift)
    middle = at(3.25,-.60,.21)
    for i,(x,y) in enumerate(outline):
        nx,ny=outline[(i+1)%len(outline)]
        a,b=at(x,y),at(nx,ny)
        panel(mesh,node,D if i in (0,1,2) else P,(middle,a,b,middle))
    def diamond(mat, x, y, w, h, lift):
        panel(mesh,node,mat,(at(x-w,y-.12,lift),at(x,y-h,lift),
                            at(x+w,y-.30,lift),at(x+.12,y+h,lift)))
    diamond(S,3.13,-1.03,.87,.55,.29)
    diamond(E,3.13,-1.07,.46,.40,.36)
    diamond(D,3.17,-1.08,.19,.26,.41)
    diamond(M,2.96,-1.25,.10,.10,.47)


def face(mesh, body):
    head=mesh.bone("head",body,(0,-5.10,-10.2))
    barrel(mesh,head,[
        (0,-.20,-6.82,1.85,2.2),(0,-.35,-6.03,5.65,4.2),
        (0,-.37,-3.76,7.20,5.80),(0,-.18,-.40,7.75,6.19),
        (0,.15,3.0,6.45,5.35),(0,0,4.9,3.98,3.93)],C,14)
    for sign, side in ((-1,"right"),(1,"left")):
        ear=mesh.bone("ear_"+side,head,(sign*5.40,-5.2,-.7),(2,sign*12,sign*14))
        barrel(mesh,ear,[(0,0,-1.7,1.07,1.24),(0,-.06,-1.35,1.86,2.19),
                         (0,-.04,.30,2.03,2.13),(0,.04,1.43,1.34,1.54)],D)
        disc(mesh,ear,P,(0,-.22,-1.73),1.13,1.34,.24,9)
        eye(mesh,head,sign,side)
        # Cheek and nape fur creates a jagged collar from the ears to the jaw.
        for j,(x,y,z) in enumerate(((5.0,-3.3,1.9),(6.35,-1.9,1.0),(6.52,-.15,.20),
                                     (6.20,1.35,-1.22),(5.42,2.60,-2.50),(4.2,3.5,-3.2))):
            point(mesh,head,M if j in (0,2) else C,(sign*(x-.70),y,z),
                  (sign*(x+.32),y+.67,z+1.92),(sign*(x+1.05),y+1.52,z+3.75),1.39)
        # Broad angular locks overlap down the neck; the last corner of each drops past the jaw.
        for j,(x,y,z) in enumerate(((5.45,-4.3,1.3),(6.5,-2.9,-1.2),(7.0,-.85,-1.9),
                                     (6.81,1.22,-2.7),(5.35,3.26,-3.7))):
            tip=(sign*(x+1.88),y+2.61,z+2.70)
            a,b,c=(sign*x,y-1.02,z-1.91),(sign*(x+1.74),y-.04,z+.05),(sign*(x-.42),y+1.25,z-1.61)
            center=(sign*(x+1.16),y+.78,z-.40)
            panel(mesh,head,(M,C,CREAM_SHADOW,C,C)[j],(a,b,tip,center),(-sign*.65,.04,.24))
            panel(mesh,head,C if j%2 else CREAM_SHADOW,(a,center,tip,c),(-sign*.65,.04,.24))
    # Distinct open jaw, short cream snout and angled upper fangs.
    jaw=mesh.bone("jaw",head,(0,2.05,-4.91))
    barrel(mesh,jaw,[(0,1.11,-5.08,1.97,.46),(0,1.19,-4.47,2.79,.74),
                     (0,1.29,-2.25,3.28,1.10),(0,1.05,.24,2.56,1.38)],CREAM_SHADOW)
    barrel(mesh,jaw,[(0,.52,-5.07,1.78,.24),(0,.45,-4.24,2.71,.56),
                     (0,.51,-1.3,2.89,.74)],MOUTH)
    muzzle=mesh.bone("muzzle",head,(0,0,-.94))
    for sign in (-1,1):
        barrel(mesh,muzzle,[(sign*1.0,.90,-9.42,1.04,.77),(sign*1.13,.99,-8.53,1.78,1.24),
                          (sign*1.34,1.03,-6.91,1.96,1.43),(sign*1.40,1.23,-5.0,1.78,1.54)],M)
        for j in range(2):
            x = sign*(2.27-j*.60)
            point(mesh,muzzle,TOOTH,(x,1.86,-8.49-j*.24),(x,2.15,-8.49-j*.24),
                  (x-sign*.10,2.90 if j==0 else 2.42,-8.56-j*.24),.23 if j==0 else .14)
    barrel(mesh,muzzle,[(0,-.04,-9.93,1.30,.58),(0,-.10,-9.55,1.86,.90),
                     (0,-.06,-8.90,1.62,.83)],D,9)
    for x in (-.75,.75):
        disc(mesh,muzzle,P,(x,-.31,-9.96),.34,.20,.06,7)


def cuff(mesh, leg, front):
    def ring(t, height, index, strand):
        a = math.tau*t
        twist=math.tau*(8*t+index*.23)+strand*math.pi
        radius=(3.63 if front else 3.48)+.16*math.sin(twist)
        return (radius*math.cos(a), height + .19*math.cos(twist) + .45*math.cos(a+index*.67),
                -.1+radius*.92*math.sin(a))
    for index,height in enumerate((9.03,10.91) if front else (9.52,11.05)):
        for strand in (0,1):
            points=[(*ring(i/24,height,index,strand),.28,.23) for i in range(25)]
            loft(mesh,leg,A if strand==0 else S,points,beveled=False)


def paws(mesh,body):
    for sign, side in ((-1,"right"),(1,"left")):
        for front in (True,False):
            node=mesh.bone(("front_" if front else "hind_")+side+"_leg",body,
                            (sign*(6.43 if front else 6.34),-1.8,-8.38 if front else 8.86))
            # Thick shoulders/haunches slope into vertical shins and a broad flat sole.
            barrel(mesh,node,[(0,-2.60,1.13,3.22,3.62),(sign*.22,-.40,.83,4.55,4.72),
                 (sign*.38,2.80,.54,4.72,4.45),(sign*.36,5.40,.41,4.15,3.92),
                 (sign*.19,7.83,.20,3.71,3.46),(0,10.52,-.06,3.50,3.28),
                 (0,12.1,-.38,3.46,3.39)],lambda i,j: COAL if i in (1,2) and j in (7,8) else P,11,True)
            barrel(mesh,node,[(0,11.43,-.62,3.13,3.60),(0,12.58,-1.13,3.51,4.0),
                (0,14.45,-1.45,3.59,4.21),(0,15.1,-1.35,3.25,3.88)],P,10,True)
            cuff(mesh,node,front)
            for j in range(4):
                x=(j-1.5)*1.41
                reach=5.31-.33*abs(j-1.5)
                point(mesh,node,TOOTH,(x,13.58,-reach),(x,14.13,-reach-.66),
                      (x+sign*.04,15.04,-reach-1.13),.41)


def model(style="panda"):
    if style != "panda":
        raise KeyError(style)
    mesh=Shape(uv_bounds=(152,128))
    body=mesh.bone("body",offset=(0,10.7,0))
    # Cream rear coat meets a broad black shoulder mantle under the green wrap.
    barrel(mesh,body,[(0,.1,-12.63,5.58,4.49),(0,-.92,-10.43,8.18,6.86),
        (0,-1.81,-6.28,9.79,7.93),(0,-1.50,-1.03,9.49,8.30),
        (0,-1.11,3.45,9.52,8.17),(0,-.77,7.72,9.51,7.72),
        (0,-.32,11.74,8.44,6.63),(0,-.11,14.48,6.90,5.30),
        (0,.15,16.32,3.43,3.20)], lambda i,j: (P if i<2 or i==2 and j in (0,1,6,7)
              else "PANDA_FLANK" if j in (2,3,4) else CREAM_SHADOW if j in (1,5,6)
              else M if j in (9,10,11) and (i+j)%3==0 else C),14)
    for sign in (-1,1):
        # Jagged cream fur bridges the rump and charcoal thigh instead of a straight-edged stripe.
        for j,(x,y,z) in enumerate(((8.8,-3.88,5.55),(8.98,-3.98,8.38),(8.26,-3.41,11.13))):
            tip=(sign*(x+.77),y+3.33,z+.72)
            a,b,c=(sign*(x-.70),y-.10,z-1.43),(sign*(x+.05),y-.72,z+1.41),(sign*(x+.45),y+.99,z+.25)
            panel(mesh,body,C if j!=1 else CREAM_SHADOW,(a,b,tip,c),(-sign*.72,.13,0))
    tail=mesh.bone("tail",body,(0,-.23,15.51))
    barrel(mesh,tail,[(0,.10,-.53,1.35,2.12),(0,.30,.54,2.13,2.58),
         (0,.68,2.16,1.32,1.95),(0,1.02,2.95,.41,.76)],M,9)
    face(mesh,body)
    paws(mesh,body)
    scarf(mesh,body)
    # Bring the shoulders higher on the upright, weight-bearing limbs, keeping all soles at Y=24.
    for name,bone in mesh.bones.items():
        x,y,z=bone["offset"]
        bone["offset"]=(x,24+(y-24)*1.16 if name=="body" else y*1.16,z)
        bone["boxes"]=[(mat,x,y*1.16,z,w,h*1.16,d) for mat,x,y,z,w,h,d in bone["boxes"]]
        if "corners" in bone:
            bone["corners"]={i:[(x,y*1.16,z) for x,y,z in points] for i,points in bone["corners"].items()}
    return mesh.bones
