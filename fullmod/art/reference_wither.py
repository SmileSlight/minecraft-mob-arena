"""Three-view Wither costume. Local units are model pixels; forward is -Z."""
import math

from costume_shapes import Shape
from dragon_facets import facet, loft


PALETTES = {"wither": ("302B3C","403949","827969","67B5C8",
                       "514957","B3F6FA","15141B","645B62")}
EXTRA_MATERIALS = {"wither": {
    "SKULL_BONE":"B3AA99", "BONE_LIGHT":"D4C9B1", "BONE_SHADOW":"736E68",
    "BONE_EDGE":"9F9586", "TOOTH":"D8CDB7", "MOUTH":"292326", "VOID":"17161B",
    "EYE_CYAN":"3BC6DF", "EYE_CORE":"C6FFFF", "OBSIDIAN":"34303D", "OB_EDGE":"554E60",
    "OB_HIGH":"6B6372", "OB_SHADOW":"24212D", "TABARD":"343042", "TABARD_FOLD":"272534",
    "TABARD_EDGE":"464052", "IRON":"484549", "IRON_LIT":"656167",
    "COLD_GEM":"63C6D8", "GEM_SHADOW":"388A9D", "GEM_LIGHT":"A5E6EA", "GEM_EDGE":"D6F4EE",
    "VERTEBRA":"736B63", "VERTEBRA_EDGE":"918476",
    "RIB_LIGHT":"B8AA97", "RIB_FRONT":"A29482", "RIB_BEVEL":"8B7D70", "RIB_UNDER":"64594F",
}}
BONE_EMISSIVE = {"wither": {"body": ("EYE_CORE","EYE_CYAN","COLD_GEM","GEM_SHADOW","GEM_LIGHT","GEM_EDGE")}}
FLAT_MATERIALS = {"wither": ("VOID","MOUTH","EYE_CYAN","EYE_CORE","GEM_LIGHT","COLD_GEM","GEM_SHADOW","GEM_EDGE")}


def _prism_face(mesh, bone, material, a, b, c, center, thickness=.06):
    """A thin triangular prism with the outward facet facing away from center."""
    ab = tuple(b[i] - a[i] for i in range(3))
    ac = tuple(c[i] - a[i] for i in range(3))
    normal = (ab[1]*ac[2]-ab[2]*ac[1], ab[2]*ac[0]-ab[0]*ac[2], ab[0]*ac[1]-ab[1]*ac[0])
    if sum(normal[i]*(a[i]-center[i]) for i in range(3)) < 0:
        b,c = c,b
        normal = tuple(-v for v in normal)
    d = math.hypot(*normal)
    inner = lambda p: tuple(p[i] - thickness*normal[i]/d for i in range(3))
    facet(mesh,bone,material,[inner(a),a,inner(c),c,inner(b),b,inner(c),c])


def _shard(mesh, bone, points, tip, materials, *, bottom=None):
    """Cut distinct planes around an asymmetric shoulder blade, gem or dorsal spine."""
    center = tuple(sum(p[i] for p in points)/len(points) for i in range(3))
    interior = tuple((center[i]*2 + tip[i])/3 for i in range(3))
    for i, a in enumerate(points):
        b = points[(i+1)%len(points)]
        _prism_face(mesh,bone,materials[i%len(materials)],a,b,tip,interior)
        if bottom is not None:
            _prism_face(mesh,bone,materials[(i+2)%len(materials)],b,a,bottom,center)


def _skull(mesh, name, offset, scale, crowned):
    yaw = -22 if name=="head_left" else 19 if name=="head_right" else 0
    mesh.bone(name, "body", offset, (2 if yaw else 0,yaw,-yaw*.13))
    suffix = name.removeprefix("head")

    def scaled(p):
        return tuple(v * scale for v in p)

    def profile(bone, material, rows, bevel=True):
        loft(mesh, bone, material, [scaled(row) for row in rows], beveled=bevel)

    def plate(bone, material, points, thickness, sign=1):
        # Front plane in UV order. Real sidewalls expose each plate's thickness at oblique angles.
        a, b, c, d = [(sign*x, y, z) for x, y, z in points]
        if sign < 0:
            a, b, c, d = b, a, d, c
        facet(mesh, bone, material, [scaled((x, y, z+dz))
              for x, y, z in (a, d, b, c) for dz in (0, thickness)])

    # The dome ends behind the orbital bowls. No frontal solid passes through the eyes or nose.
    profile(name, ("BONE_SHADOW", "SKULL_BONE", "BONE_SHADOW", "BONE_SHADOW"),
            [(0,-1.10,-2.13,2.84,1.92), (0,-1.20,-1.10,3.38,2.82),
             (0,-1.35,.45,3.50,3.25), (0,-1.25,2.18,3.06,2.94),
             (0,-1.14,3.36,1.83,1.92)])
    # A dark nasopharynx and palate behind the teeth are visible through the open mandible.
    profile(name, "MOUTH", [(0,1.88,-2.20,1.69,.89),(0,1.74,-1.32,2.03,1.14),
                              (0,1.48,.82,1.52,.97)])
    plate(name,"BONE_EDGE",[(-.08,.53,-3.69),(.08,.53,-3.69),
          (.25,1.21,-3.94),(-.25,1.21,-3.94)],.34)
    for sign, side in ((1, "left"), (-1, "right")):
        # Frontal eminence: the two plates meet in a shield-shaped glabella over the nasal aperture.
        orbit = ((.0,-3.54,-2.42),(2.18,-3.91,-1.47),(2.75,-2.70,-2.95),(.0,-1.64,-4.03))
        eminence = (1.40,-2.98,-3.30)
        for edge, material in enumerate(("SKULL_BONE","BONE_EDGE","SKULL_BONE","BONE_LIGHT")):
            a,b=orbit[edge],orbit[(edge+1)%4]
            plate(name,material,[a,b,eminence,eminence],.91,sign)
        plate(name,"BONE_LIGHT",[(.0,-1.66,-4.03),(2.47,-2.85,-2.99),
              (2.76,-2.28,-3.28),(.40,-.99,-4.00)],.62,sign)
        plate(name,"BONE_SHADOW",[(2.39,-3.12,-2.45),(3.29,-2.29,-1.85),
              (3.48,-1.06,-1.45),(2.75,-2.23,-3.21)],.87,sign)
        # The rear wall is offset inward by about one pixel from the projecting brow and rim.
        plate(name,"VOID",[(.38,-1.14,-3.02),(2.81,-2.37,-2.48),
              (2.99,-.38,-2.37),(1.07,.30,-2.93)],.87,sign)
        eye = "eye_glow" + suffix + "_" + side + "_eye"
        mesh.bone(eye, name)
        profile(eye,"EYE_CYAN",[(sign*1.72,-.93,-3.38,.30,.30),
                (sign*1.74,-.95,-3.22,.48,.46),(sign*1.76,-.95,-2.89,.48,.46)])
        profile(eye,"EYE_CORE",[(sign*1.68,-.99,-3.49,.11,.14),
                (sign*1.70,-.98,-3.40,.22,.26),(sign*1.73,-.96,-3.29,.25,.26)])
        # Malar arc, zygomatic process, and narrow lower orbital rim.
        plate(name,"SKULL_BONE",[(2.76,-2.27,-3.21),(3.39,-1.94,-2.17),
              (3.61,-.25,-1.84),(2.80,-.60,-2.97)],1.03,sign)
        plate(name,"BONE_LIGHT",[(1.01,.12,-3.42),(2.85,-.77,-3.00),
              (3.40,-.31,-2.55),(1.36,.77,-3.40)],.78,sign)
        plate(name,"BONE_SHADOW",[(2.13,.32,-3.12),(3.41,-.32,-2.49),
              (3.08,.66,-1.10),(2.12,1.22,-2.63)],.56,sign)
        profile(name,"BONE_EDGE",[(sign*3.03,-.02,-2.27,.46,.36),
                (sign*3.39,-.45,-.30,.38,.30),(sign*3.05,-.71,1.38,.30,.40)])
        # Narrow triangular nose opening, separated from the orbital sockets by sloping nasal bones.
        plate(name,"VOID",[(.0,-.82,-3.44),(.09,-.71,-3.44),
              (.66,.80,-3.49),(.0,.68,-3.54)],.56,sign)
        plate(name,"BONE_EDGE",[(.0,-1.52,-4.00),(.43,-1.06,-4.04),
              (.83,.72,-3.64),(.63,.82,-3.73)],.52,sign)
        plate(name,"SKULL_BONE",[(.65,.60,-3.71),(1.26,.35,-3.48),
              (2.02,1.23,-3.15),(.20,1.28,-3.95)],.93,sign)
        plate(name,"SKULL_BONE",[(1.26,.38,-3.46),(2.34,.33,-3.06),
              (2.11,1.46,-2.73),(1.71,1.32,-3.31)],1.04,sign)
        # Rear calvarium has suture ridges and occipital spurs, visible from the overhead camera.
        profile(name,"BONE_EDGE",[(sign*2.75,-.48,1.54,.62,.64),
                (sign*2.56,-2.10,2.10,.50,.69),(sign*1.74,-3.50,2.09,.18,.36)])
        if not crowned:
            for x,y,z,dx,dy,dz,r in ((2.65,-2.42,.38,.88,-2.99,1.52,.98),
                                      (1.04,-3.43,1.43,-.18,-3.23,1.10,.85)):
                profile(name,("BONE_SHADOW","OB_EDGE","VERTEBRA_EDGE"),
                        [(sign*x,y,z,r,r*.82),(sign*(x+dx*.39),y+dy*.34,z+dz*.26,r*.90,r*.76),
                         (sign*(x+dx*.78),y+dy*.67,z+dz*.61,r*.52,r*.49),
                         (sign*(x+dx),y+dy,z+dz,.07,.08)])

    # The occipital sutures catch the light as broad triangulated bone plates.
    for s in (-1,1):
        rim=[scaled((s*x,y,z)) for x,y,z in ((.03,-3.9,2.53),(1.64,-3.11,2.95),
                    (2.36,-1.29,3.13),(1.54,.12,3.35),(.05,.34,3.51))]
        _shard(mesh,name,rim,scaled((s*.98,-1.52,3.73)),
               ("BONE_SHADOW","BONE_EDGE","SKULL_BONE","BONE_EDGE"))
    # Pivot behind the zygoma. All mandibular branches, the chin and lower teeth follow the jaw.
    hinge_y, hinge_z = 1.58, .53
    jaw = "jaw" + suffix
    mesh.bone(jaw, name, scaled((0,hinge_y,hinge_z)))
    mesh.bone("mouth_origin" + suffix, name, scaled((0,2.03,-3.72)))

    def jaw_rows(rows):
        return [(x,y-hinge_y,z-hinge_z,w,h) for x,y,z,w,h in rows]

    profile(jaw,"SKULL_BONE",jaw_rows([(0,3.64,-3.43,.83,.47),(0,3.71,-2.96,1.30,.57),
                                         (0,3.60,-2.37,1.63,.44)]))
    for sign in (-1,1):
        profile(jaw,("BONE_SHADOW","SKULL_BONE","BONE_EDGE","SKULL_BONE"),
                jaw_rows([(sign*2.69,1.25,.98,.42,.49),(sign*2.64,2.40,.17,.54,.68),
                          (sign*2.23,3.18,-1.23,.51,.69),(sign*1.71,3.52,-2.54,.48,.56),
                          (sign*.74,3.65,-3.06,.43,.46)]))
        # Incisors, longer canines and posterior teeth follow the arch of each jaw.
        for x, z, upper_y, width, length in ((.25,-3.80,1.17,.24,.64),
              (.71,-3.64,1.19,.25,.69),(1.20,-3.45,1.19,.24,.70),
              (1.67,-3.13,1.15,.28,1.02),(1.96,-2.59,1.22,.23,.66),
              (2.05,-2.07,1.24,.19,.58)):
            profile(name,"TOOTH",[(sign*x,upper_y,z,width,.28),
                    (sign*(x+.015),upper_y+length*.48,z+.04,width*.64,.18),
                    (sign*(x-.03),upper_y+length,z+.10,.026,.035)],False)
        for x,z,y,length in ((.47,-3.23,3.33,.66),(.99,-3.04,3.32,.59),
                (1.42,-2.80,3.22,.72),(1.80,-2.38,3.12,.69),(1.99,-1.91,2.99,.46)):
            profile(jaw,"TOOTH",jaw_rows([(sign*x,y+.11,z,.21,.23),
                    (sign*x,y-length*.48,z-.04,.14,.15),(sign*(x-.025),y-length,z-.08,.02,.03)]),False)
    if crowned:
        # A broken obsidian diadem. The center blade stands above two swept side tines and rear points.
        for sign in (-1,1):
            edge=((.0,-5.72,-2.10),(2.88,-5.32,-1.37),(3.31,-3.38,-1.68),(.0,-2.67,-3.12))
            ridge=(1.41,-4.24,-3.33)
            for i, material in enumerate(("OB_EDGE","OBSIDIAN","OBSIDIAN","OB_EDGE")):
                plate(name,material,[edge[i],edge[(i+1)%4],ridge,ridge],1.15,sign)
            for x,y,z,dx,dy,dz,r in ((2.58,-3.03,-.18,1.04,-5.23,1.47,1.21),
                                      (1.44,-3.35,1.68,.68,-4.21,1.34,1.03),
                                      (3.15,-1.24,.51,1.37,-1.87,1.90,.76)):
                profile(name,("OBSIDIAN","OB_EDGE","OB_HIGH"),[(sign*x,y,z,r,r*.84),
                        (sign*(x+dx*.72),y+dy*.38,z+dz*.26,r*.92,r*.81),
                        (sign*(x+dx*.75),y+dy*.70,z+dz*.59,r*.57,r*.47),
                        (sign*(x+dx),y+dy,z+dz,.043,.06)])
            # Join the lateral thorn bases to the back of the skull in a raised shell.
            profile(name,("OBSIDIAN","OB_EDGE","OB_SHADOW"),[
                    (sign*3.0,-.75,-1.59,.63,.88),(sign*3.29,-2.50,.12,1.01,1.14),
                    (sign*2.54,-3.72,1.74,1.35,1.30),(sign*1.0,-3.91,2.38,.86,1.08)])
        profile(name,("OBSIDIAN","OB_EDGE","OB_HIGH"),[(0,-3.53,-1.55,1.44,1.0),
                (0,-5.55,-1.86,1.14,.89),(0,-7.48,-1.27,.68,.60),(0,-9.82,-.43,.045,.08)])
    # Draw the jaw angles inward beneath the canines and let the chin drop.
    # Teeth and bones follow the same continuous envelope about the real hinge.
    for part in (name,jaw):
        b=mesh.bones[part]
        for key,corners in b["corners"].items():
            points=[]
            for x,y,z in corners:
                height=y/scale+(hinge_y if part==jaw else 0)
                t=min(1,max(0,(height-.64)/2.92))
                t=t*t*(3-2*t)
                points.append((round(x*(1-.29*t),4),round(y+.37*t*scale,4),z))
            lower=tuple(min(p[i] for p in points) for i in range(3))
            size=tuple(max(p[i] for p in points)-lower[i] for i in range(3))
            index=int(key)
            b["boxes"][index]=(b["boxes"][index][0],*lower,*size)
            b["corners"][key]=points


def _carved_rib(mesh,body,path):
    # A distinct upper bevel and underside keep the four ribs separate at gameplay distance.
    shape=((-1,-.63),(-.32,-.94),(.60,-1),(1,-.44),(.86,.46),(.16,.92),(-.85,.74))
    surfaces=("RIB_BEVEL","RIB_LIGHT","RIB_LIGHT","RIB_FRONT","RIB_BEVEL","RIB_UNDER","RIB_UNDER")
    rings=[]
    for x,y,z,radius,half_height in path:
        radial=math.hypot(x,z-.7)
        dx,dz=x/radial,(z-.7)/radial
        rings.append([(x+dx*radius*u,y+half_height*v,z+dz*radius*u) for u,v in shape])
    for k,(a,b) in enumerate(zip(rings,rings[1:])):
        ca,cb=path[k][:3],path[k+1][:3]
        for i,material in enumerate(surfaces):
            j=(i+1)%len(shape)
            # The second skin sits just inside the ring, preserving an honest beveled exterior.
            pts=[a[i],b[i],a[j],b[j]]
            sources=[ca,cb,ca,cb]
            inset=[tuple(c[n]+.88*(p[n]-c[n]) for n in range(3)) for p,c in zip(pts,sources)]
            # Pick the winding from the handed side and centre-line direction.
            u=tuple(pts[1][n]-pts[0][n] for n in range(3))
            v=tuple(pts[2][n]-pts[0][n] for n in range(3))
            normal=(u[1]*v[2]-u[2]*v[1],u[2]*v[0]-u[0]*v[2],u[0]*v[1]-u[1]*v[0])
            if sum(normal[n]*(pts[0][n]-ca[n]) for n in range(3)) < 0:
                pts=[pts[1],pts[0],pts[3],pts[2]]
                inset=[inset[1],inset[0],inset[3],inset[2]]
            facet(mesh,body,material,[q for idx in (0,2,1,3) for q in (inset[idx],pts[idx])])
    # The inner end terminates behind the crystal, except the distinctly visible top clavicle.
    for i in range(1,len(shape)-1):
        _prism_face(mesh,body,"RIB_BEVEL",rings[-1][0],rings[-1][i],rings[-1][i+1],
                    path[-2][:3],.035)


def _breastplate(mesh, body):
    # Narrow dark lap through the open ends of the ribs; a broad back tapers to the pelvis.
    loft(mesh,body,"OBSIDIAN",[(0,-2.4,.75,3.62,2.80),(0,.5,.80,5.62,3.45),
            (0,3.6,.85,4.78,2.88),(0,6.3,1.0,3.78,2.18),
            (0,9.0,.90,2.51,1.64),(0,11.2,.65,2.65,1.67)])
    for sign in (-1,1):
        _shard(mesh,body,[(0,-.66,-2.10),(sign*1.1,-2.15,-1.77),
                          (sign*3.96,-1.81,-1.59),(sign*2.62,-.08,-2.34)],
               (sign*1.54,-1.07,-2.79),("OB_EDGE","OBSIDIAN","OB_HIGH","OB_SHADOW"))
        for height,width,depth in ((-.30,5.65,2.95),(1.72,5.46,3.22),
                (3.76,5.12,3.06),(5.72,4.46,2.78)):
            # Scapular ends reach around the flanks; each cut rib projects at the sternum.
            path = [(sign*(width-.66),height-.36,1.40,.42,.54),
                    (sign*width,height-.67,-.32,.39,.51),
                    (sign*(width-.26),height-.32,-1.88,.43,.53),
                    (sign*(width*.74),height+.48,-depth,.45,.46),
                    (sign*(width*.41),height+.94,-depth-.30,.51,.49),
                    (sign*.83,height+.98,-depth-.46,.37,.38)]
            _carved_rib(mesh,body,path)
        for i in range(3):
            y=i*2.44-.72
            pts=[(sign*2.4,y+.85,1.93),(sign*4.6,y+.23,1.40),
                 (sign*4.77,y+2.1,.45),(sign*3.33,y+3.64,1.65),(sign*2.25,y+2.72,2.67)]
            _shard(mesh,body,pts,(sign*4.28,y+1.4,3.71),("OB_SHADOW","OBSIDIAN","OB_EDGE"))
    # Convex, diamond-cut star of cold light set against the dark sternum.
    core = mesh.bone("star_core",body,(0,3.59,-4.26))
    diamond=[(0,-3.25,0),(1.08,-.06,.10),(1.65,.20,.16),(0,3.19,.12),(-1.65,.20,.16),(-1.08,-.06,.10)]
    _shard(mesh,core,diamond,(0,-.40,-1.17),
           ("GEM_LIGHT","COLD_GEM","GEM_SHADOW","COLD_GEM","GEM_LIGHT","GEM_EDGE"),
           bottom=(0,.12,.66))
    # A narrow crown facet and two alternate teal pavilion faces catch the rim light.
    _prism_face(mesh,core,"GEM_EDGE",(-.05,-3.09,-.08),(-.84,-.66,-.72),
                (-.28,-.52,-1.05),(0,0,.33),.04)
    _prism_face(mesh,core,"GEM_LIGHT",(-.10,-.38,-1.19),(-.56,.17,-.85),
                (-.13,2.66,-.18),(0,0,.33),.04)
    # The back reads as overlapping keeled plates in the rear view.
    for i, (y,w,l) in enumerate(((-3.7,2.65,4.11),(-1.35,2.85,4.20),(1.52,2.42,4.03),
                                  (4.5,1.99,3.47),(7.05,1.42,2.83))):
        z=(3.62,4.38,4.41,3.91,3.24)[i]
        _shard(mesh,body,[(0,y-1.1,z-.36),(w,y+.50,z-.24),(w*.66,y+2.3,z+.08),
                          (0,y+l,z+.02),(-w*.66,y+2.3,z+.08),(-w,y+.50,z-.24)],
               (0,y+1.1,z+1.30),("OB_EDGE","OBSIDIAN","OB_SHADOW","OBSIDIAN","OB_EDGE"))


def _mantle(mesh, body, side, sign):
    bone=mesh.bone("mantle_"+side,body,(sign*7.95,-.06,.60))
    def p(x,y,z): return (sign*x,y,z)
    # Deltoid cap with a forward chine, a rear point, and three downward knives.
    base=[p(-3.69,-.53,-1.45),p(-2.36,-2.31,-.44),p(-1.02,-3.17,.59),
          p(.78,-2.95,.82),p(2.49,-1.87,.15),p(4.26,.51,-1.01),
          p(5.09,2.50,-1.76),p(3.14,3.29,-2.47),p(.43,3.77,-3.16),
          p(-1.83,2.49,-2.70),p(-3.35,1.33,-2.16)]
    _shard(mesh,bone,base,p(.86,.37,-4.23),
           ("OB_EDGE","OBSIDIAN","OBSIDIAN","OB_EDGE","OB_EDGE","OBSIDIAN","OB_SHADOW"),
           bottom=p(.62,.16,3.37))
    # Overlapping downhill faces break the edge into three heavy, raked plates.
    for x,y,z,size in ((-.93,.19,-3.49,1.24),(.81,.93,-3.93,1.34),(2.53,1.64,-3.39,1.25)):
        corners=[p(x-1.58*size,y+.3*size,z+.32),p(x-.85*size,y-.97*size,z+.45),
                 p(x+1.19*size,y-.28*size,z+.42),p(x+1.58*size,y+.73*size,z+.48)]
        _shard(mesh,bone,corners,p(x+.76*size,y+2.18*size,z+.09),
               ("OBSIDIAN","OB_EDGE","OBSIDIAN","OB_SHADOW"))
    for x,y,z,reach in ((.05,-.18,-.66,4.13),(1.40,-.37,.28,3.96),
                         (2.23,-.67,1.07,3.0),(-1.23,-.35,1.50,2.80)):
        _shard(mesh,bone,[p(x-1.31,y,z-.65),p(x+.92,y-.92,z-.39),
                          p(x+1.36,y+.30,z+.75),p(x-.20,y+.76,z+1.38)],
               p(x+.94,y+reach,z+.44),("OBSIDIAN","OB_SHADOW","OB_EDGE","OBSIDIAN"))
    for x,y,z,l in ((-3.21,-.51,-.10,5.99),(-.87,-1.0,1.82,4.68),(2.1,-1.23,1.16,4.17)):
        _shard(mesh,bone,[p(x-1.31,y,z),p(x-.4,y-.75,z-1.18),
                           p(x+.87,y-.39,z-.18),p(x+.46,y+.18,z+1.46)],
               p(x+.65,y-l,z+.77),("OBSIDIAN","OB_EDGE","OB_HIGH","OB_SHADOW"))
    # Rear plane wraps across the hanging blade, so the pauldron reads from behind.
    _shard(mesh,bone,[p(-2.77,-.64,.94),p(.0,-2.20,1.83),p(3.31,-.16,1.45),
                     p(3.71,1.27,1.29),p(.93,2.67,1.73),p(-2.91,1.19,1.36)],
           p(.41,.06,3.21),("OB_EDGE","OBSIDIAN","OB_SHADOW","OBSIDIAN"))


def _tabard(mesh,body,back=False):
    direction = 1 if back else -1
    cloth=mesh.bone("tabard_back" if back else "tabard_front",body,(0,10.14,.54))
    # A stitched row of unequal drapes; the cut hem hangs off-centre and never closes the spine gap.
    xs=(-4.28,-2.8,-1.45,-.08,1.18,2.59,4.27)
    hems=(6.8,10.2,13.9,11.6,8.5,9.1,4.8) if not back else (5.1,9.7,13.7,11.6,10.1,8.9,6.1)
    centers=[(-.16,.11),(-.28,.82),(-.64,1.20)]
    rows=[]
    for v,(drift,pleat) in enumerate(centers):
        t=(0,.52,1)[v]; line=[]
        for i, (x, hem) in enumerate(zip(xs,hems)):
            z=direction*(2.29-.071*x*x + (0.13 if i%2 else -.10)*pleat+.37*t)
            if back: z+=1.81*t
            y=(.60-.09*abs(x))*(1-t)+hem*t
            line.append((x*(1-.28*t)+drift*t,y,z))
        rows.append(line)
    for v in range(2):
        for i in range(len(xs)-1):
            # Use an outward-facing bulge to catch the violet fold on its edge.
            a,b=rows[v][i:i+2];d,c=rows[v+1][i:i+2]
            center=(0,(a[1]+c[1])/2,0)
            _prism_face(mesh,cloth,("TABARD","TABARD_FOLD","TABARD")[i%3],a,b,c,center,.13)
            _prism_face(mesh,cloth,("TABARD_FOLD","TABARD","TABARD")[i%3],a,c,d,center,.13)
    # The outer wrap crosses the waist diagonally and hangs to one side of the spine.
    tip=(-1.97,13.94,direction*(2.72+(1.81 if back else 0)))
    hem=(-2.41,8.31,direction*(2.86+(1.03 if back else 0)))
    fold=(1.43,4.76,direction*(3.13+(.67 if back else 0)))
    start=(3.67,.46,direction*1.87)
    _prism_face(mesh,cloth,"TABARD_EDGE",start,fold,(-3.10,.81,direction*2.12),(0,4,0),.10)
    _prism_face(mesh,cloth,"TABARD",(-3.10,.81,direction*2.12),fold,hem,(0,4,0),.10)
    _prism_face(mesh,cloth,"TABARD",hem,fold,tip,(0,6,0),.10)


def _waist(mesh,body):
    for sign,side in ((1,"left"),(-1,"right")):
        loft(mesh,body,["OBSIDIAN","OB_EDGE","OBSIDIAN"],[(sign*4.20,9.44,.26,.69,.51),
             (sign*3.62,9.98,-1.60,.67,.62),(sign*1.37,10.85,-2.10,.72,.56),
             (sign*.06,11.1,-2.27,.51,.46)],False)
        root=mesh.bone("chain_"+side,body,(sign*4.56,9.83,.29))
        for i in range(5):
            # Alternating link planes leave a real aperture in each elongated iron loop.
            theta=math.radians(23 if i%2==0 else 74)
            tx,tz=math.cos(theta),math.sin(theta)
            center=(sign*(.18+i*.33),.42+i*1.16,-.38-.17*i)
            outer=[]
            for sx,sy in ((-.29,-.81),(.29,-.81),(.45,-.54),(.45,.55),
                          (.23,.79),(-.26,.79),(-.45,.54),(-.45,-.55)):
                outer.append((center[0]+sx*tx,center[1]+sy,center[2]+sx*tz))
            for j,a in enumerate(outer):
                b=outer[(j+1)%len(outer)]
                loft(mesh,root,"IRON_LIT" if j in (0,7) else "IRON",
                     [(*a,.138,.12),(*b,.138,.12)],False)
    for dir in (-1,1):
        z=dir*2.25+.54
        _shard(mesh,body,[(0,9.04,z),(1.57,10.85,z),(.98,11.64,z),(0,12.60,z),
                          (-.98,11.64,z),(-1.57,10.85,z)],
               (0,10.89,z+dir*.89),("OB_HIGH","OB_EDGE","OB_SHADOW","OBSIDIAN"))
    _tabard(mesh,body)
    _tabard(mesh,body,back=True)


def _spine(mesh,body):
    parent=body
    for i in range(7):
        width=(2.55,2.41,2.23,1.98,1.65,1.31,.94)[i]
        length=(2.48,2.46,2.38,2.33,2.19,2.05,1.66)[i]
        node=mesh.bone("tail_"+str(i),parent,
            (0,10.61,1.04) if i==0 else (.19 if i<5 else .08,prev_length-.25,.16),
            (5 if i<3 else 2,0,-3 if i<4 else 2))
        loft(mesh,node,"VERTEBRA",[(0,-.21,0,width*.58,width*.57),
             (0,.70,.05,width*.82,width*.72),(.04,1.43,.1,width*.54,width*.52),
             (.12,length,.15,width*.50,width*.46)])
        for sign in (-1,1):
            x=sign*width
            _shard(mesh,node,[(.16,.19,-width*.44),(x*.76,.24,-width*.50),
                             (x*.82,.97,width*.38),(.13,1.43,width*.58)],
                   (x*1.38,1.60,width*.10),("VERTEBRA_EDGE","VERTEBRA","BONE_SHADOW"))
        _shard(mesh,node,[(-width*.71,.14,width*.23),(width*.71,.14,width*.23),
                          (width*.51,1.15,width*.50),(-width*.45,1.15,width*.5)],
               (0,.56,width*1.24),("VERTEBRA","VERTEBRA_EDGE","OB_EDGE"))
        if i==6:
            loft(mesh,node,"VERTEBRA_EDGE",[(0,.10,.05,.75,.63),
                 (.17,1.38,.19,.55,.43),(.46,3.06,.31,.055,.065)],False)
        parent=node;prev_length=length


def model(style):
    if style!="wither":
        return None
    mesh=Shape(uv_bounds=(152,128))
    body=mesh.bone("body",offset=(0,-1.46,0))
    _breastplate(mesh,body)
    for sign,side in ((1,"left"),(-1,"right")):
        _mantle(mesh,body,side,sign)
        # Three exposed bars of the cervical column disappear behind each skull.
        loft(mesh,body,"OB_SHADOW",[(sign*3.22,.19,.69,1.16,1.21),
             (sign*6.10,-.87,.80,.85,1.01),(sign*8.89,-2.10,.43,1.13,1.16)])
        _shard(mesh,body,[(sign*1.32,-3.62,.78),(sign*2.33,-6.01,1.0),
                          (sign*3.43,-2.14,1.45),(sign*5.85,-1.04,.71),
                          (sign*4.82,.27,-1.13),(sign*2.14,-.67,-1.93)],
               (sign*2.55,-2.34,-2.14),("OBSIDIAN","OB_EDGE","OBSIDIAN","OB_SHADOW"),
               bottom=(sign*2.93,-2.83,1.97))
    loft(mesh,body,"OB_SHADOW",[(0,-.32,.83,2.34,2.24),(0,-2.47,.61,1.90,1.81),
                                (0,-5.16,.56,1.44,1.38)])
    _skull(mesh,"head",(0,-6.82,-.71),1.06,True)
    _skull(mesh,"head_left",(8.74,-3.81,.24),.86,False)
    _skull(mesh,"head_right",(-8.74,-3.81,.24),.86,False)
    _waist(mesh,body)
    _spine(mesh,body)
    return mesh.bones
