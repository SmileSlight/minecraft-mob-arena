"""Back equipment on the two leaf-armoured creepers, in the body's bind coordinates."""
from math import cos, sin, tau

from dragon_facets import facet, loft


PACK_MATERIALS = {
    "CREEPER_STAVE": "5C4431", "CREEPER_STAVE_LIGHT": "76563D", "CREEPER_STAVE_DARK": "4D382A",
    "CREEPER_PLANK_END": "493928", "CREEPER_HOOP": "55504D", "CREEPER_HOOP_LIP": "82746B",
    "CREEPER_LEATHER": "514031", "CREEPER_BRASS": "AD8B5B", "CREEPER_RIVET": "B6A083",
    "CREEPER_WICK": "725234", "CREEPER_WICK_TWIST": "BB8C57", "CREEPER_FLAME": "FF8E1D",
    "CREEPER_FLAME_CORE": "FFE897", "CREEPER_SMOKE": "AAA49C",
    "CREEPER_COPPER": "996240", "CREEPER_COPPER_LIP": "CF9266", "CREEPER_INSULATOR": "302E31",
    "CREEPER_CABLE": "42352F", "CREEPER_CRYSTAL": "32D3E7", "CREEPER_CRYSTAL_SIDE": "2C94B5",
    "CREEPER_CRYSTAL_RIM": "8FF8FF", "CREEPER_CRYSTAL_HEART": "CCFFFF",
}
PACK_EMISSIVE = {"creeper": ("fuse_flame",), "charged_creeper": ("capacitor_crystal",)}
PACK_BONE_ALPHAS = {"creeper": {"fuse_smoke": {"CREEPER_SMOKE": 100}}}


def _hoop(mesh, bone, y0, y1, radius0, radius1, thickness, material, *, count=12, gap=0):
    """Wedge segments share radial section edges and close the ring around the Y axis."""
    for i in range(count):
        a0, a1 = tau * (i + gap) / count, tau * (i + 1 - gap) / count
        color = material[i % len(material)] if isinstance(material, tuple) else material
        corners = []
        for a in (a0, a1):
            for y, radius in ((y0, radius0), (y1, radius1)):
                for r in (max(.015, radius - thickness), radius):
                    corners.append((sin(a)*r, y, cos(a)*r))
        facet(mesh, bone, color, corners)


def _loop(mesh, bone, material, points, radius):
    """A four-sided metal moulding or leather/cable kept on its source bone."""
    loft(mesh, bone, material, [(x, y, z, radius, radius) for x,y,z in points], False)


def _rear_straps(mesh, pack, charged):
    for s in (-1, 1):
        loft(mesh, "body", "CREEPER_LEATHER",
             [(s*3.74, 8.7 if not charged else 10.4, 1.1, .40, .22),
              (s*3.55, 8.6 if not charged else 10.6, 3.1, .46, .20),
              (s*2.55, 8.25 if not charged else 10.6, 5.0, .46, .22),
              (s*1.65, 7.60 if not charged else 10.2, 5.65, .42, .19)], False)
        mesh.center(pack, "CREEPER_RIVET", s*1.63, -2.20 if charged else -2.8, -1.48, .36,.36,.34)


def _keg(mesh):
    # A coopering profile with a crown of twelve individually coloured staves.
    keg = mesh.bone("powder_tank", "body", (0, 8.7, 5.75), (-8, 0, 0))
    wood = ("CREEPER_STAVE","CREEPER_STAVE_LIGHT","CREEPER_STAVE",
            "CREEPER_STAVE_DARK","CREEPER_STAVE","CREEPER_STAVE_LIGHT")
    _hoop(mesh,keg,-3.55,-2.15,1.65,2.10,.38,wood,gap=.014)
    _hoop(mesh,keg,-2.15,1.72,2.10,2.20,.38,wood,gap=.014)
    _hoop(mesh,keg,1.72,3.57,2.20,1.97,.38,wood,gap=.014)
    _hoop(mesh,keg,3.48,3.61,1.94,1.91,2.0,"CREEPER_PLANK_END")
    _hoop(mesh,keg,-3.64,-3.52,1.56,1.62,1.71,"CREEPER_PLANK_END")
    for y,r in ((-3.48,1.71),(-2.10,2.16),(2.35,2.18)):
        _hoop(mesh,keg,y-.25,y+.26,r,r,.16,"CREEPER_HOOP")
        _hoop(mesh,keg,y-.28,y-.17,r+.04,r+.03,.15,"CREEPER_HOOP_LIP")
    # The barrel face carries the reference's hollow brass oval and two iron rivets.
    for s in (-1,1):
        _loop(mesh,keg,"CREEPER_BRASS",[(0,-.97,2.21),(s*.40,-.91,2.15),(s*.49,-.65,2.12),
              (s*.51,.57,2.16),(s*.32,.80,2.19),(0,.81,2.25)],.11)
        for y in (-2.03,2.44):
            mesh.center(keg,"CREEPER_RIVET",s*1.05,y,1.93,.19,.18,.16)
    _loop(mesh,keg,"CREEPER_HOOP", [(-.78,-3.57,.04),(-.74,-4.15,.05),(-.23,-4.84,.04),
           (.24,-4.83,.04),(.74,-4.13,.05),(.78,-3.57,.04)],.18)
    _rear_straps(mesh,keg,False)

    # The lit cord emerges from the crown, so the flame follows the head while looking around.
    wick = mesh.bone("fuse", "head", (0,-5.12,2.23))
    _hoop(mesh,wick,-.35,.34,.82,.96,.90,"CREEPER_HOOP",count=8)
    _hoop(mesh,wick,-.48,-.24,.69,.81,.75,"CREEPER_BRASS",count=8)
    path=[(0,-.25,0),(.05,-1.17,.02),(.33,-1.93,.10),(.92,-2.61,.18),
          (1.49,-2.90,.23),(1.83,-3.06,.33)]
    _loop(mesh,wick,"CREEPER_WICK",path,.27)
    # Three short spiralling strands make the rope legible from the side.
    for j in range(3):
        phase=tau*j/3; strand=[]
        for i,(a,b) in enumerate(zip(path,path[1:])):
            for k in range(3):
                t=k/3
                x,y,z=[p+(q-p)*t for p,q in zip(a,b)]
                angle=phase+(i+t)*2.3
                strand.append((x+.20*cos(angle),y+.08*sin(angle),z+.23*sin(angle)))
        _loop(mesh,wick,"CREEPER_WICK_TWIST",strand,.060)
    tip=path[-1]
    flame=mesh.bone("fuse_flame",wick,tip)
    loft(mesh,flame,"CREEPER_FLAME",[(0,.15,0,.26,.22),(0,-.34,0,.46,.40),
         (-.06,-.72,.01,.36,.30),(.20,-1.25,.08,.17,.16),(.10,-1.79,.13,.02,.02)])
    loft(mesh,flame,"CREEPER_FLAME_CORE",[(0,.14,.18,.13,.10),(.06,-.36,.29,.22,.16),
         (.04,-.70,.25,.13,.09),(.15,-.95,.20,.02,.02)],False)
    smoke=mesh.bone("fuse_smoke",wick,tip)
    for i in range(6):
        side=(-1)**i
        name=mesh.bone("fuse_smoke_"+str(i),smoke,(side*(.10+.025*i),-2.55-i*.7,.035*i))
        r=.15+.034*i
        loft(mesh,name,"CREEPER_SMOKE",[(0,.75*r,0,.43*r,.4*r),(.14*r,0,.1*r,r,.85*r),
             (.7*r,-.87*r,0,.61*r,.57*r)],False)


def _capacitor(mesh):
    cup=mesh.bone("capacitor_cup","body",(0,12.1,5.6),(-15,0,0))
    # Copper collector has an open dark mouth and ribs wrapping its tapered ceramic body.
    _hoop(mesh,cup,-1.75,1.9,2.30,1.70,.61,"CREEPER_INSULATOR")
    _hoop(mesh,cup,1.90,2.43,1.70,1.32,1.77,"CREEPER_INSULATOR")
    jacket=((-1.91,2.35),(-1.05,2.24),(-.19,2.10),(.67,1.97),(1.53,1.82))
    for y,r in jacket:
        _hoop(mesh,cup,y,y+.49,r,r-.06,.26,"CREEPER_COPPER")
        _hoop(mesh,cup,y-.045,y+.10,r+.035,r+.03,.18,"CREEPER_COPPER_LIP")
    for s in (-1,1):
        _loop(mesh,cup,"CREEPER_CABLE",[(s*.83,2.21,-.4),(s*1.0,2.98,-.61),(s*1.6,3.4,-1.1),
              (s*2.24,2.94,-2.01),(s*2.88,2.23,-2.61)],.14)
    _rear_straps(mesh,cup,True)
    gem=mesh.bone("capacitor_crystal",cup)
    # A single asymmetrical spear-shaped crystal. Six individually lit faces
    # meet at an offset tip, with transparent-looking cyan caustics inside.
    count=6; phi=.2
    rings=((-1.51,-.10,0,.91),(-3.07,-.08,.04,1.10),(-4.04,.09,.12,.94),(-5.72,.34,.24,.027))
    def point(level,a,scale=1):
        y,x,z,r=level
        return (x+sin(a)*r*scale,y,z+cos(a)*r*scale)
    for row,(low,high) in enumerate(zip(rings,rings[1:])):
        for i in range(count):
            a,b=phi+i*tau/count,phi+(i+1)*tau/count
            corners=[point(level,ang,rad) for ang in (a,b) for level in (high,low) for rad in (.02,1)]
            mat=("CREEPER_CRYSTAL","CREEPER_CRYSTAL_SIDE","CREEPER_CRYSTAL","CREEPER_CRYSTAL_RIM",
                 "CREEPER_CRYSTAL_SIDE","CREEPER_CRYSTAL")[i]
            facet(mesh,gem,mat,corners)
            if i%2==0 or row==2:
                _loop(mesh,gem,"CREEPER_CRYSTAL_RIM",[point(low,a,1.015),point(high,a,1.015)],.04)
    # Two slanting caustics cross the rear facets and remain visible below the tip.
    for i in (0,5):
        a=phi+i*tau/count
        _loop(mesh,gem,"CREEPER_CRYSTAL_HEART",[point(rings[0],a,1.03),point(rings[1],a+.35,1.05),
              point(rings[2],a+.7,1.03)],.065)


def add_pack(mesh, charged):
    if charged:
        _capacitor(mesh)
    else:
        _keg(mesh)
