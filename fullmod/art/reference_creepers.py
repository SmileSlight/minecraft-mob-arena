"""Leaf-armoured powder and storm creepers from the November turnaround sheets."""
import math

from costume_shapes import MonsterShape, SIDES
from dragon_facets import facet, loft
from reference_creeper_packs import add_pack, PACK_MATERIALS, PACK_EMISSIVE, PACK_BONE_ALPHAS


PALETTES = {
    "creeper": ("413722","49572C","7D7666","FFA53B","252B1C","FFE09A","181C13","66703B"),
    "charged_creeper": ("403525","49592E","78766A","44DDFF","1D342E","DAFFFF","13201B","657641"),
}
HIDE = "CREEPER_UNDERLEAF"
LEAF = "CREEPER_LEAF"
SAGE = "CREEPER_LEAF_LIGHT"
GREEN = "CREEPER_LEAF_DARK"
EDGE = "CREEPER_LEAF_RIDGE"
LEATHER = "CREEPER_STRAP"
SEAM = "CREEPER_STRAP_EDGE"
IRON = "CREEPER_IRON"
CLAW = "CREEPER_CLAW"
_SURFACES = {HIDE:"354128",LEAF:"526733",SAGE:"64793B",GREEN:"43582E",EDGE:"718147",
             LEATHER:"493A2B",SEAM:"6C5340",IRON:"68685F",CLAW:"464339",
             "CREEPER_INSET":"1B2117","CREEPER_COAL":"2B2113","CREEPER_EMBER":"AD611E",
             "CREEPER_GOLD":"FFBC4D","CREEPER_VOLTAIC":"279CA7","CREEPER_MINT":"90FFFF",
             "CREEPER_HOTSPOT":"DDFFFF","CREEPER_ARC":"A6FFFF","CREEPER_AURA":"40D4F4"}
EXTRA_MATERIALS = {k:dict(_SURFACES, **PACK_MATERIALS) for k in PALETTES}
EMISSIVE_BONES = {
    "creeper": ("face_embers", *PACK_EMISSIVE.get("creeper", ())),
    "charged_creeper": ("face_embers", "storm_arc_upper","storm_arc_middle","storm_arc_lower",
                        *PACK_EMISSIVE.get("charged_creeper", ())),
}
BONE_ALPHAS = {k:dict(PACK_BONE_ALPHAS.get(k, {})) for k in PALETTES}
BONE_ALPHAS["charged_creeper"].update({f"storm_arc_{layer}":{"CREEPER_AURA":100}
                                       for layer in ("upper","middle","lower")})


def _unit(seq):
    length=math.hypot(*seq)
    return tuple(v/length for v in seq)


def _cross(a,b):
    return a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]


def _leaf(mesh,bone,material,at,normal,towards,width,length,raise_by):
    """Two ridged triangular faces sweep toward a single crisp overlapping tip."""
    y=_unit(tuple(-v for v in normal))
    x=_unit(_cross(y,towards))
    z=_cross(x,y)
    def vertex(side, underside, row):
        t,w,relief=row
        depth=.09 if underside else -raise_by * relief * (1 if side==0 else .21)
        return tuple(at[k]+side*w*width*x[k]+depth*y[k]+t*length*z[k] for k in range(3))
    rows=((-0.43,.22,.20),(-.14,.52,.83),(.55,.016,1.0))
    for start,end in zip(rows,rows[1:]):
        for lo,hi in ((-1,0),(0,1)):
            facet(mesh,bone,material,[vertex(i,j,k) for i in (lo,hi) for j in (0,1) for k in (start,end)])


def _face_tile(mesh,bone,material,corners,thickness=.30):
    # Corners are top-left, bottom-left, top-right, bottom-right seen from the front.
    facet(mesh,bone,material,[(x,y,z+d) for x,y,z in corners for d in (0,thickness)])


def _sym_tile(mesh,bone,material,side,points,thickness=.36):
    pairs=points if side==1 else [points[i] for i in (2,3,0,1)]
    _face_tile(mesh,bone,material,[(side*x,y,z) for x,y,z in pairs],thickness)


def _head(mesh,charged):
    head=mesh.bone("head","body",(0,.35,-1.70))
    # A cropped crown with a receding nape. The front shell is open at eye
    # and mouth positions; its return at the back of each recess carries light.
    loft(mesh,head,HIDE,[(0,-.20,-4.97,4.56,4.22),(0,-.53,-3.60,5.06,4.76),
                         (0,-.42,-.48,5.26,4.87),(0,-.35,2.13,4.81,4.39),
                         (0,-.13,4.12,3.65,3.52)])
    face=mesh.bone("face_embers",head)
    for sign,_ in SIDES:
        # Dark stone-cut sockets below an angled brow, with light concentrated at the base.
        _sym_tile(mesh,head,"CREEPER_INSET",sign,[(.66,-1.68,-5.27),(.66,.39,-5.30),
                    (3.46,-2.37,-5.26),(3.46,.30,-5.33)])
        _sym_tile(mesh,face,"CREEPER_VOLTAIC" if charged else "CREEPER_COAL",sign,
                  [(.79,-1.52,-5.35),(.79,.26,-5.35),(3.34,-2.13,-5.35),(3.34,.20,-5.35)],.06)
        _sym_tile(mesh,face,"CREEPER_MINT" if charged else "CREEPER_EMBER",sign,
                  [(1.02,-.60 if charged else -.13,-5.39),(.82,.28,-5.39),
                   (3.13,-1.15 if charged else -.49,-5.39),(3.32,.19,-5.39)],.03)
        _sym_tile(mesh,face,"CREEPER_HOTSPOT" if charged else "CREEPER_GOLD",sign,
                  [(1.78,-.29 if charged else .16,-5.42),(1.47,.25,-5.42),
                   (2.69,-.44 if charged else -.03,-5.42),(2.88,.23,-5.42)],.03)
        _sym_tile(mesh,head,LEAF,sign,
                  [(0,-4.86,-5.07),(0,-.99,-5.94),(4.34,-5.18,-4.75),(3.46,-2.31,-5.82)],.75)
        _sym_tile(mesh,head,SAGE,sign,
                  [(.07,-5.12,-4.86),(.62,-2.22,-5.85),(2.53,-5.12,-4.78),(2.11,-3.21,-5.63)],.28)
        _sym_tile(mesh,head,LEAF,sign,
                  [(3.46,-2.31,-5.82),(3.42,.41,-5.85),(4.34,-5.18,-4.75),(4.89,.61,-4.74)],.80)
        _sym_tile(mesh,head,SAGE,sign,
                  [(3.42,.27,-5.85),(1.90,1.67,-5.85),(4.89,.58,-4.74),(4.76,2.99,-4.78)],.56)
        _sym_tile(mesh,head,LEAF,sign,
                  [(1.90,1.43,-5.87),(1.88,4.92,-5.44),(4.75,2.45,-4.84),(3.48,4.14,-5.15)],.58)
        _sym_tile(mesh,head,GREEN,sign,
                  [(.65,.31,-5.90),(.76,1.56,-5.87),(3.42,.21,-5.87),(2.02,1.50,-5.94)],.49)
        _leaf(mesh,head,EDGE,(sign*4.24,2.14,-4.87),(sign*.58,0,-.82),(sign*.13,.95,.12),1.29,4.30,.24)
    _face_tile(mesh,head,LEAF,[(-.66,-1.68,-5.85),(-.64,.44,-5.88),(.66,-1.68,-5.85),(.64,.44,-5.88)],.75)
    # The stepped mouth cavity extends below the centre bar. Its jaw/leaf tip is separate.
    _face_tile(mesh,head,"CREEPER_INSET",[(-.78,.43,-5.48),(-1.64,3.82,-5.42),
                                          (.78,.43,-5.48),(1.64,3.82,-5.42)])
    for low,high,mat,depth in [(1.04,2.21,"CREEPER_VOLTAIC" if charged else "CREEPER_COAL",-5.51),
                                (2.19,2.82,"CREEPER_MINT" if charged else "CREEPER_EMBER",-5.55),
                                (2.79,3.70,"CREEPER_HOTSPOT" if charged else "CREEPER_GOLD",-5.58)]:
        _face_tile(mesh,face,mat,[(-1.36,low,depth),(-1.48,high,depth),(1.36,low,depth),(1.48,high,depth)],.03)
    _leaf(mesh,head,LEAF,(0,3.93,-5.67),(0,.1,-1),(0,1,.15),2.90,2.65,.55)
    # Leaf coronet and raised side scales follow the side/rear plates on the turnaround.
    for i,(z,h,w) in enumerate(((-3.3,-4.84,3.18),(-.6,-5.14,3.32),(2.20,-4.57,2.78))):
        _leaf(mesh,head,SAGE if i==0 else LEAF,(0,h,z),(0,-1,.05),(0,-.35,1),w,3.58,.53)
    for sign,_ in SIDES:
        for i,(x,z,y) in enumerate(((3.38,-2.50,-4.06),(3.72,.15,-4.15),(3.51,2.57,-3.54))):
            _leaf(mesh,head,SAGE if i!=1 else EDGE,(sign*x,y,z),(sign*.60,-.82,0),
                  (sign*.20,-.78,1),3.46,4.11,.77)
        for row,(y,width) in enumerate(((-2.45,3.50),(-.10,3.69),(2.41,2.96))):
            for i,(z,r) in enumerate(((-3.21,4.83),(-.55,5.02),(2.18,4.73))):
                _leaf(mesh,head,(LEAF,GREEN,SAGE)[(row+i)%3],(sign*r,y,z), (sign,.03,.10),
                      (sign*.21,-.37,1),width,3.93,.55)
        # The nape has its own raised leaf rows; the faceted shell continues
        # behind the head where it is exposed above the pack or crystal.
        for j,(y,z) in enumerate(((-3.46,3.91),(-1.03,4.29),(1.26,4.31),(3.06,3.91))):
            _leaf(mesh,head,(SAGE,LEAF,GREEN,LEAF)[j],(sign*2.30,y,z),(sign*.21,-.04,1),
                  (sign*.14,-.75,.64),3.68,3.88,.68)
        _leaf(mesh,head,SAGE,(sign*2.03,-4.80,.78),(sign*.18,-1,.16),
              (sign*.19,-.33,1),3.63,4.43,.51)
    return head


def _torso(mesh):
    body=mesh.bone("body")
    loft(mesh,body,HIDE,[(0,2.79,-.40,2.75,2.58),(0,5.30,-.05,3.70,3.28),
                         (0,9.10,.14,4.00,3.72),(0,13.34,.45,3.87,3.66),
                         (0,16.20,.81,3.36,3.35),(0,17.84,.93,2.69,2.75)])
    for row,(y,rx,rz,cz) in enumerate(((5.43,3.61,3.22,-.05),(8.53,3.96,3.65,.12),
                            (11.63,3.94,3.70,.33),(14.57,3.67,3.48,.63),(16.34,3.22,3.13,.85))):
        for i in range(8):
            a=math.tau*i/8+(row%2)*math.pi/12
            n=(math.sin(a),.05,-math.cos(a))
            mat=(LEAF,GREEN,LEAF,SAGE,GREEN)[(i+row*3)%5]
            # Rest the root of every plate on the octagonal section, including
            # its diagonal face. An ellipse would bury the flank plates.
            sx,sz=abs(n[0]),abs(n[2])
            radial=1.018/max(sx,sz,(.57*sx+.43*sz)/.7549)
            _leaf(mesh,body,mat,(rx*radial*n[0],y,cz+rz*radial*n[2]),n,(n[0]*.16,1,n[2]*.16),
                  rx*1.05,4.66 if row<4 else 3.05,.45 if i%2==0 else .38)
    tail=mesh.bone("tail_0",body,(0,15.75,3.04))
    loft(mesh,tail,HIDE,[(0,.16,-.61,2.35,2.19),(0,.51,1.83,2.33,2.10),
                   (.24,1.26,4.55,1.84,1.54),(.54,2.04,7.83,1.10,1.02),(.77,2.31,10.24,.10,.14)])
    for j,(z,x,y,r) in enumerate(((.57,.02,-1.78,2.52),(3.00,.12,-1.08,2.13),(5.71,.39,-.03,1.66),(7.69,.58,.90,1.12))):
        _leaf(mesh,tail,SAGE,(x,y,z),(0,-1,0),(0,-.28,1),r*1.60,3.04,.47)
        for sign,_ in SIDES:
            _leaf(mesh,tail,LEAF,(x+sign*r*.82,y+r*.54,z),(sign*.91,-.34,0),
                  (sign*.14,.15,1),r,2.80,.35)


def _leg(mesh,side,sign,fore,charged):
    kind=("front" if fore else "hind") if charged else ("front" if fore else "rear")
    bone=mesh.bone(f"{side}_{kind}_leg" if charged else f"leg_{kind}_{side}", "body",
                   (sign*2.75,15.55,-1.75 if fore else 3.18))
    out=sign
    z=-1 if fore else 1
    loft(mesh,bone,HIDE,[(0,0,.02,1.57,1.63),(out*.49,1.57,z*.41,1.92,1.93),
                         (out*.96,3.36,z*1.35,1.59,1.61),(out*1.39,5.39,z*1.88,1.21,1.52),
                         (out*1.62,7.05,z*2.15,1.54,1.72),(out*1.68,8.36,z*2.13,1.62,1.76)])
    for j,(cx,cy,cz,sz) in enumerate(((.42,1.57,.55,3.38),(1.12,3.75,1.54,3.04),(1.45,5.67,1.91,2.45))):
        for k,a in enumerate((-.48,.65,2.10,3.55)):
            nx,nz=math.sin(a)*sign,-math.cos(a)
            _leaf(mesh,bone,(SAGE,LEAF,GREEN)[(j+k)%3],(sign*cx+nx*sz*.42,cy,cz*z+nz*sz*.40),
                  (nx,-.04,nz),(nx*.20,1,nz*.22),sz*.82,sz*1.14,.42)
    for j in range(3):
        dx=(j-1)*.97
        loft(mesh,bone,CLAW,[(out*1.64+dx,7.08,z*2.14-1.03,.49,.57),
                            (out*1.68+dx*1.08,7.67,z*2.14-1.76,.55,.59),
                            (out*1.68+dx*1.21,8.17,z*2.14-2.31,.38,.29),
                            (out*1.68+dx*1.24,8.39,z*2.14-2.53,.045,.045)],False)
    if charged:
        # Iron ankle strap; the hollow centre preserves the tapered shin outline.
        cy=6.60; cz=z*2.08
        for i in range(8):
            a,b=math.tau*i/8,math.tau*(i+1)/8
            points=[(out*1.59+math.sin(t)*r,cy+dy,cz+math.cos(t)*r*1.04)
                    for t in (a,b) for dy in (-.47,.47) for r in (1.97,2.10)]
            facet(mesh,bone,IRON,points)


def _strap(mesh,points):
    """A flat leather strap, slightly proud of the overlapping plates."""
    for a,b in zip(points,points[1:]):
        direction=_unit(tuple(b[i]-a[i] for i in range(3)))
        normal=_unit(((a[0]+b[0])*.09,0,-1 if (a[2]+b[2])<0 else 1))
        across=_unit(_cross(normal,direction))
        facet(mesh,"body",LEATHER,[tuple(q[k]+across[k]*x+normal[k]*h for k in range(3))
                                        for x in (-.56,.56) for h in (.04,.28) for q in (a,b)])


def _harness(mesh,charged):
    for sign,_ in SIDES:
        _strap(mesh,[(sign*3.52,5.19,3.03),(sign*4.06,7.72,.83),(sign*3.99,9.01,-2.44),
                     (sign*2.70,10.09,-3.80),(0,12.27,-4.04)])
        if charged:
            _strap(mesh,[(0,12.27,-4.04),(-sign*2.66,14.15,-3.70),(-sign*3.80,15.13,-1.84),
                         (-sign*3.58,15.71,1.43),(-sign*2.54,15.84,3.43)])
        buckle=mesh.bone("buckle_"+str(sign),"body",(sign*3.64,8.97,-2.91),(-9,sign*-39,sign*48))
        for x in (-.57,.57):
            mesh.center(buckle,IRON,x,0,0,.18,1.35,.24)
        for y in (-.59,.59):
            mesh.center(buckle,SEAM,0,y,-.02,1.30,.20,.23)
        mesh.center(buckle,IRON,0,0,-.12,.15,.93,.21)
    pin=mesh.bone("sternum_clasp","body",(0,12.30,-4.42),(0,0,45))
    mesh.center(pin,SEAM,0,0,0,1.31,1.31,.25)
    mesh.center(pin,IRON,0,0,-.16,.58,.58,.14)


def _lightning(mesh,root,route):
    # Each bright broken segment uses the existing animation controller's index,
    # allowing its white centre and cyan fringe to drift/flicker together.
    for i,(a,b) in enumerate(zip(route,route[1:])):
        node=mesh.bone(root+"_segment_"+str(i),root,a)
        d=tuple(b[k]-a[k] for k in range(3))
        mid=(d[0]*.48+(.20 if i%2 else -.24),d[1]*.43,d[2]*.54)
        for material,radius,shift in (("CREEPER_AURA",.119,0),("CREEPER_ARC",.052,-.07)):
            loft(mesh,node,material,[(0,shift,0,radius,radius),(*mid,radius*.87,radius*.86),
                  (d[0],d[1]+shift,d[2],radius*.7,radius*.7)],False)


def _electric(mesh):
    patterns=(
        ("upper","head",[(-4.2,-4.9,.94),(-4.81,-5.91,1.15),(-3.87,-6.52,1.32),
          (-2.8,-6.31,.99),(-2.12,-7.16,1.15),(-.80,-6.66,.62),(.16,-7.32,1.03),
          (1.23,-6.89,.94),(2.42,-7.78,.10),(2.27,-8.37,-.28)]),
        ("middle","body",[(4.07,14.14,-2.04),(4.57,12.96,-2.35),(4.51,11.98,-1.87),
          (5.15,11.19,-1.12),(4.94,10.29,-.29),(5.64,9.06,.62),(5.41,8.30,1.65),
          (6.09,7.36,2.68),(5.79,6.59,2.79)]),
    )
    for name,parent,points in patterns:
        root=mesh.bone("storm_arc_"+name,parent)
        _lightning(mesh,root,points)
    lower=mesh.bone("storm_arc_lower","body")
    for sign,side in SIDES:
        branch=mesh.bone("storm_arc_lower_"+side,lower)
        _lightning(mesh,branch,[(sign*x,y,z) for x,y,z in [(3.42,18.78,-3.47),(4.73,18.46,-3.80),
                  (4.64,19.64,-4.69),(5.46,20.03,-4.54),(5.59,21.12,-5.16),
                  (6.35,21.84,-4.78),(6.53,22.65,-4.26)]])


def model(style):
    if style not in PALETTES:
        return None
    charged=style=="charged_creeper"
    mesh=MonsterShape()
    _torso(mesh)
    _head(mesh,charged)
    for sign,side in SIDES:
        for fore in (True,False):
            _leg(mesh,side,sign,fore,charged)
    _harness(mesh,charged)
    add_pack(mesh,charged)
    if charged:
        _electric(mesh)
    return mesh.bones
