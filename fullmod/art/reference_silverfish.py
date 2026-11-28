"""The obsidian-and-steel burrower on the silverfish turnaround sheet."""
from costume_shapes import A, C, D, E, M, P, S, T, Shape
from dragon_facets import facet, loft


PALETTES = {"silverfish": (
    "464852", "666874", "90929C", "8166BA", "545560", "D680FA", "272730", "373741"
)}
EXTRA_MATERIALS = {"silverfish": {"FAULT_GLINT": "82BCCE"}}
BONE_EMISSIVE = {"silverfish": {
    "eye_left": (A,E), "eye_right": (A,E),
    **{f"joint_light_{i}": (A,"FAULT_GLINT") for i in range(6)}
}}


def panel(mesh, bone, material, start, end, inner_start, inner_end, inset):
    corners = []
    for edge in ((start,inner_start), (end,inner_end)):
        corners.extend(edge)
        corners.extend(tuple(p[j] + inset[j] for j in range(3)) for p in edge)
    facet(mesh,bone,material,corners)


def plate(mesh, bone, rim, peak, inset, colors, bevel=False):
    """Forge a closed shield from its irregular outline and raised ridge vertex."""
    for i, start in enumerate(rim):
        end = rim[(i + 1) % len(rim)]
        # Set winding in the ground plane for both mirrored sides.
        area = ((end[0]-start[0])*(peak[2]-start[2])
                - (end[2]-start[2])*(peak[0]-start[0]))
        if area < 0:
            start, end = end, start
        material=colors[i % len(colors)]
        if bevel:
            # The outer facet turns more sharply than the inner plane.
            def rolled_edge(p):
                return tuple(q+(t-q)*a for q,t,a in zip(p,peak,(.54,.72,.54)))
            a,b=rolled_edge(start),rolled_edge(end)
            panel(mesh,bone,material,start,end,a,b,inset)
            panel(mesh,bone,M if i in (2,3) else P,a,b,peak,peak,inset)
        else:
            panel(mesh,bone,material,start,end,peak,peak,inset)


def mirrored(sign, points):
    return [(sign*x, y, z) for x, y, z in points]


def paired_loft(mesh, bone, material, sign, sections, bevel=True):
    loft(mesh, bone, material, [(sign*x, y, z, w, h) for x,y,z,w,h in sections], bevel)


def skull(mesh, parent):
    # A long interlocking brow shields both eyes. Lower jaws remain open at rest.
    head = mesh.bone("head", parent, (0, .90, -3.0), (14,0,0))
    loft(mesh, head, [D, S, C], [
        (0,1.75,-9.0,.27,.35), (0,1.1,-6.7,2.6,1.05),
        (0,.15,-2.7,4.05,2.12), (0,.05,.8,3.2,2.5)])
    plate(mesh, head, [(0,2.32,-10.0), (-2.18,-.12,-6.8), (-3.87,-2.0,-1.5),
          (0,-4.65,.65),(3.87,-2.0,-1.5),(2.18,-.12,-6.8)],
          (0,-2.4,-5.45),(0,.32,0),(P,C,M,P,C,P))
    for sign, side in ((1,"left"),(-1,"right")):
        # Side profile has a distinct temple blade projecting over the purple eye.
        plate(mesh, head, mirrored(sign,[(1.10,1.29,-8.58),(2.2,-.65,-6.45),
              (3.65,-2.34,-3.1),(4.38,-2.58,-.54),(4.0,-.92,-2.15),
              (2.85,.45,-5.56)]), (2.88*sign,-.99,-5.5),(-sign*.12,.16,0),
              (M,P,T,M,C))
        eye = mesh.bone("eye_"+side, head)
        paired_loft(mesh,eye,D,sign,[(1.65,1.36,-8.05,.12,.09),(2.63,.57,-6.48,.42,.52),
                    (3.56,-.29,-4.25,.29,.55),(3.87,-.76,-3.40,.035,.06)])
        paired_loft(mesh,eye,A,sign,[(2.01,1.00,-7.56,.04,.04),(2.97,.34,-6.24,.28,.32),
                    (3.65,-.27,-4.62,.19,.27),(3.80,-.56,-4.05,.025,.03)],False)
        paired_loft(mesh,eye,E,sign,[(2.64,.71,-6.91,.055,.08),(3.29,.29,-6.03,.27,.21),
                    (3.72,-.16,-5.00,.085,.08)],False)
        # The base behind the eye is armored; the antenna itself is narrow and bare.
        horn = mesh.bone("antenna_"+side,head,(sign*2.68,-2.05,-3.70))
        paired_loft(mesh,horn,[M,P,T],sign,[(0,0,0,.74,.67),(.32,-2.50,.92,.53,.51),
                    (.68,-7.40,4.50,.27,.30),(.87,-10.55,8.18,.027,.034)])
        jaw = mesh.bone("jaw_"+side,head,(sign*3.12,1.73,-2.13))
        paired_loft(mesh,jaw,[D,M,T],sign,[(0,0,0,.78,.73),(.30,1.02,-2.42,.81,.65),
                    (-.50,1.71,-5.08,.50,.44),(-1.54,1.43,-7.41,.034,.038)])
        for z,x,y in ((-1.72,.16,.51),(-3.31,-.02,1.10),(-4.61,-.35,1.37)):
            paired_loft(mesh,jaw,M,sign,[(x,y,z,.38,.37),(x-.13,y-1.00,z+.24,.035,.045)],False)
        for z,x,y in ((-5.1,3.02,.44),(-6.4,2.69,.85),(-7.58,2.05,1.25)):
            paired_loft(mesh,head,M,sign,[(x,y,z,.28,.30),(x-.11,y+.94,z-.22,.032,.04)],False)


def leg(mesh, segment, rank, sign, side, width, mount_y):
    # Forefeet hook forward, hindfeet brace rearwards. All toes share the ground plane.
    knee_sweep = (.95,1.28,1.62,2.06,2.14)[rank]
    toe_sweep = (-3.65,-2.85,-1.28,.98,2.23)[rank]
    hip = mesh.bone(f"leg_{side}_{rank}",segment,(sign*width*.78,1.10,.22))
    knee_x = (3.05,3.78,4.03,3.64,2.83)[rank]
    knee_y = (2.85,3.02,3.03,2.78,2.34)[rank]
    paired_loft(mesh,hip,[C,M],sign,[(0,0,0,.90,.82),(.98,.27,knee_sweep*.13,1.03,.92),
                (knee_x,knee_y,knee_sweep,.73,.65)])
    knee = mesh.bone(f"knee_{side}_{rank}",hip,(sign*knee_x,knee_y,knee_sweep))
    ankle_y = 23.75 - (mount_y+1.10+knee_y)
    paired_loft(mesh,knee,[P,C,T],sign,[(0,0,0,.69,.63),(.75,ankle_y*.46,toe_sweep*.22,.72,.58),
                (1.17,ankle_y*.68,toe_sweep*.44,.52,.43),(1.89,ankle_y,toe_sweep,.040,.048)])


def shell(mesh, bone, i, w, h):
    # A slate dorsal ridge sits between two broad rows of individually beveled flank plates.
    crest_tip = (2.8,3.55,3.95,3.48,2.72,2.22,1.64)[i]
    length = (4.45,4.58,4.65,4.42,3.96,3.45,2.86)[i]
    plate(mesh,bone,[(0,-h*.64,-length*.78),(-w*.65,-h*.57,-length*.32),
          (-w*.59,-h*.88,length*.45),(0,-h-crest_tip,length*.81),
          (w*.59,-h*.88,length*.45),(w*.65,-h*.57,-length*.32)],
          (0,-h-crest_tip*.60,-length*.14),(0,.45,0),(C,M,P,P,C,M))
    for sign in (1,-1):
        plate(mesh,bone,mirrored(sign,[(w*.29,-h*.71,-length*.53),
              (w*.80,-h*.46,-length*.72),(w*1.03,.06,-length*.33),
              (w*1.09,.46,length*.37),(w*.94,-h*.21,length*.65),
              (w*.73,-h-crest_tip*.36,length*.68)]),
              (sign*w*.84,-h*.62,-length*.11),(-sign*.24,.21,0),(M,P,C,S,P,M),bevel=True)
        # Only a hairline within the shell joints glows. Most visible surface is metal.
        if i<6:
            light = f"joint_light_{i}"
            paired_loft(mesh,light,A,sign,[(w*.25,-h*.81,length*.50,.033,.043),
                        (w*.50,-h*.61,length*.59,.13,.12),
                        (w*.75,-h*.44,length*.58,.085,.09),
                        (w*.90,-h*.24,length*.48,.025,.036)],False)
            # A fleck remains visible where the trailing bevel meets the shoulder.
            paired_loft(mesh,light,[A,"FAULT_GLINT",A],sign,[
                        (w*.46,-h*.89-crest_tip*.17,length*-.10,.048,.055),
                        (w*.53,-h*.92-crest_tip*.22,length*.07,.16,.15),
                        (w*.56,-h*.97-crest_tip*.25,length*.13,.13,.12),
                        (w*.61,-h*.99-crest_tip*.29,length*.30,.048,.055)],False)


def model(style):
    if style != "silverfish":
        raise KeyError(style)
    mesh=Shape(uv_bounds=(254,254))
    body=mesh.bone("body")
    # Bind coordinates in costume pixels. The rig keeps the previously enlarged footprint.
    centers = [(-10.6,15.8,4.35,2.90),(-6.75,15.25,5.30,3.72),
               (-2.55,15.0,5.83,4.23),(1.74,15.43,5.57,4.03),
               (5.87,16.30,4.70,3.42),(9.73,17.05,3.68,2.79),(13.12,17.89,2.65,2.00)]
    previous,py,pz=body,0,0
    for i,(z,y,w,h) in enumerate(centers):
        segment=mesh.bone(f"segment_{i}",previous,(0,y-py,z-pz))
        if i<6:
            mesh.bone(f"joint_light_{i}",segment)
        loft(mesh,segment,[D,S,D],[(0,.32,-2.82,w*.66,h*.63),(0,.08,-1.46,w*.90,h*.85),
                    (0,.04,1.27,w*.91,h*.85),(0,.30,2.85,w*.65,h*.58)])
        shell(mesh,segment,i,w,h)
        if i==0:
            skull(mesh,segment)
        if i in (0,1,2,4,5):
            rank=(0,1,2,4,5).index(i)
            for sign,side in ((1,"left"),(-1,"right")):
                leg(mesh,segment,rank,sign,side,w,y)
        previous,py,pz=segment,y,z
    for sign,side in ((1,"left"),(-1,"right"),(0,"center")):
        tail=mesh.bone("tail_"+side,previous,(1.85*sign,0,1.18))
        if sign:
            paired_loft(mesh,tail,[C,P,M],sign,[(0,0,0,1.04,.76),(.55,.41,2.37,1.31,.79),
                        (1.44,1.01,4.35,.78,.49),(2.88,1.94,7.65,.04,.04)])
        else:
            loft(mesh,tail,[C,P,T],[(0,0,0,1.71,1.07),(0,.24,2.83,1.65,.91),
                    (0,.76,5.55,1.18,.66),(0,1.86,10.2,.044,.05)])
    return mesh.bones
