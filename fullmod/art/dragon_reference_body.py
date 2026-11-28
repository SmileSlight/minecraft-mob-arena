"""Obsidian dragon anatomy. +Y is down, -Z is the direction of the muzzle."""

import math

from costume_shapes import A, D, E, P, T, SIDES
from dragon_facets import facet, loft


SCUTE = "DRAGON_SCUTE"
RIDGE = "DRAGON_RIDGE"
BELLY = "DRAGON_VENTRAL"
CORE = "DRAGON_CORE"


def _unit(v):
    length = math.hypot(*v)
    return tuple(value / length for value in v)


def _cross(a, b):
    return (a[1]*b[2] - a[2]*b[1], a[2]*b[0] - a[0]*b[2], a[0]*b[1] - a[1]*b[0])


def scale_plate(mesh, bone, material, origin, normal, forward, width, length, relief):
    """Overlapping keeled scale. An eight-sided planform swells then ends in a trailing point."""
    inward = _unit(tuple(-v for v in normal))
    across = _unit(_cross(inward, forward))
    axis = _cross(across, inward)

    def point(x, y, z):
        return tuple(origin[i] + across[i]*x + inward[i]*y + axis[i]*z for i in range(3))

    rows = ((-.47, .31, .18), (-.20, .52, .88), (.15, .40, 1), (.56, .03, .12))
    for (z0, w0, r0), (z1, w1, r1) in zip(rows, rows[1:]):
        for low, high in ((-1, 0), (0, 1)):
            facet(mesh, bone, material, [
                point(side*w*width, .10 if bottom else -(r if side == 0 else r*.20)*relief, z*length)
                for side in (low, high) for bottom in (False, True) for z, w, r in ((z0, w0, r0), (z1, w1, r1))
            ])


def _back_spine(mesh, bone, at, height, rake, size, mat=RIDGE):
    x, y, z = at
    loft(mesh, bone, mat, [(x, y, z, size, size*1.20),
         (x, y-height*.4, z+rake*.28, size*.77, size*.90),
         (x, y-height*.78, z+rake*.66, size*.40, size*.47),
         (x, y-height, z+rake, .035, .045)], beveled=False)


def trunk(mesh, body):
    # A single curved barrel joins the withers, deep brisket, tucked abdomen
    # and muscular haunch, with contiguous sections under the bony armour.
    ribs = mesh.bone("ribcage", body, (0, 7.7, -5.4))
    sections = ((-12.7, -.85, 2.08, 2.05), (-9.7, -.58, 3.90, 3.66),
                (-5.8, -.36, 5.42, 4.62), (-1.55, -.16, 5.69, 4.86),
                (2.9, .21, 4.98, 4.27), (6.75, .52, 3.90, 3.56),
                (10.65, .45, 2.91, 2.83), (15.1, .55, 3.08, 2.94),
                (18.1, .57, 3.44, 2.88), (21.85, .70, 2.04, 1.75))
    loft(mesh, ribs, P, [(0, y, z, w, h) for z, y, w, h in sections])
    for i, (z, y, radius, height) in enumerate(sections[1:-1]):
        for sign, _ in SIDES:
            # Staggering the rows gives the flank a continuous shingled silhouette.
            for j, angle in enumerate((39, 72, 108)):
                a = math.radians(angle)
                normal = (sign*math.sin(a), -math.cos(a), -.08)
                origin = (sign*radius*math.sin(a)*.96, y-height*math.cos(a)*.96, z+.7*(j % 2))
                scale_plate(mesh, ribs, SCUTE if (i+j)%3 else RIDGE, origin, normal,
                            (sign*.05, .19 if j<2 else -.03, 1), radius*(.92 if j<2 else .81),
                            4.08 if i<5 else 3.67, .32 if j==1 else .26)
        scale_plate(mesh, ribs, SCUTE, (0,y-height+.13,z), (0,-1,0), (0,0,1),
                    radius*1.42, 4.3 if i<5 else 3.7, .37)
        scale_plate(mesh, ribs, BELLY, (0,y+height-.11,z), (0,1,0), (0,.1,1),
                    radius*1.13, 3.85, .23)
        _back_spine(mesh,ribs,(0,y-height-.22,z+.25),
                    (2.55,3.35,3.12,2.48,1.92,1.65,1.55,1.32)[i],
                    2.82 if i<4 else 2.0, .74 if i<4 else .50)

    # The twin sides of one amethyst heart sit under the scapula. The visor of
    # overlapping dark scales leaves an opening when seen from above or in profile.
    core = mesh.bone("heart_core", ribs)
    for sign, _ in SIDES:
        normal=(sign*.73,-.18,-.68)
        at=(sign*3.33,-.79,-10.05)
        axis=(sign*.14,1,-.11)
        scale_plate(mesh,ribs,D,at,normal,axis,3.96,4.12,.42)
        front=tuple(v+.30*n for v,n in zip(at,normal))
        scale_plate(mesh,core,CORE,front,normal,axis,2.52,2.82,.46)
        spark=tuple(v+.41*n for v,n in zip(front,normal))
        scale_plate(mesh,core,E,spark,normal,axis,.73,1.36,.18)
        for j in range(3):
            scale_plate(mesh,ribs,RIDGE,(sign*(3.29+j*.42),-.74+j*.65,-10.92+j*.95),
                        normal,(sign*.22,.42,1),.78,2.81,.34)


def _throat(mesh, bone, start, end, w0, w1, count):
    for i in range(count):
        t=(i+.5)/count
        x,y,z=(a+(b-a)*t for a,b in zip(start,end))
        width=w0+(w1-w0)*t
        for sign, _ in SIDES:
            scale_plate(mesh,bone,SCUTE,(x+sign*width*.88,y-.29,z),
                        (sign*.87,-.32,-.36),(sign*.06,-.32,1),width*1.04,2.62,.30)
        scale_plate(mesh,bone,BELLY,(x,y+width*.64,z-.4),(0,.8,-.56),
                    (0,.34,1),width*1.50,2.12,.24)
        _back_spine(mesh,bone,(x,y-width*.80,z+.13),1.84*width/2.3,1.68*width/2.3,.46)


def neck(mesh, body, grounded):
    base = mesh.bone("neck_base", body, (0,6,-14.4))
    lift = -5.1 if grounded else -4.2
    loft(mesh,base,P,[(0,1.6,2.65,3.39,3.31),(0,.65,.5,3.30,3.29),
                     (0,-1.05,-1.20,2.94,3.02),(0,-2.95,-2.55,2.54,2.49),
                     (0,lift-.15,-3.26,2.19,2.14)])
    _throat(mesh,base,(0,.94,1.3),(0,lift,-3.35),3.23,2.18,4)
    upper=mesh.bone("neck_upper",base,(0,lift,-3.1),(-7 if grounded else -4,0,0))
    end_y=-2.9 if grounded else -2.2
    # Prominent nape arches up and then rolls forward to the skull base.
    loft(mesh,upper,P,[(0,.31,.3,2.18,2.12),(0,-1.42,-.60,2.05,1.92),
                       (0,-2.83,-1.86,1.85,1.74),(0,end_y-.4,-3.06,1.73,1.56),
                       (0,end_y,-4.33,1.68,1.44)])
    _throat(mesh,upper,(0,-.08,.05),(0,end_y-.26,-3.92),2.01,1.73,3)
    return mesh.bone("head",upper,(0,end_y,-3.7),(7 if grounded else 4,0,0))


def leg(mesh, body, sign, side, fore, grounded, angles):
    kind = "front" if fore else "hind"
    stem = side+"_"+kind
    upper_angle,knee_angle,ankle_angle=angles
    leg=mesh.bone(stem+"_leg",body,(sign*(4.70 if fore else 2.67),9.8 if fore else 9.9,
                                     -6.75 if fore else 12.3),upper_angle)
    width=1.75 if fore else 2.17
    loft(mesh,leg,P,[(0,-.95,.08,width*.74,width*.86),(sign*.18,.84,0,width,width*1.16),
                     (sign*.38,2.42,-.20,width*1.02,width*1.1),
                     (sign*.48,4.36,-.12 if fore else .65,width*.72,width*.74),
                     (sign*.45,5.45,-.18 if fore else .79,width*.61,width*.64)])
    for i in range(2):
        scale_plate(mesh,leg,SCUTE,(sign*(width*.86+.13),.84+i*1.80,-.15),
                    (sign,.03,-.27),(0,1,.18),width*1.55,2.70,.30)
    # Broad scapular cap and haunch roll into the upper limb, leaving the hock and toes lean.
    scale_plate(mesh,leg,RIDGE,(sign*width*.61,.48,-width*.67),
                (sign*.62,-.27,-.74),(sign*.10,1,.08),width*1.38,3.12,.46)
    knee=mesh.bone(stem+"_knee",leg,(sign*.45,5.2,-.2 if fore else .8),knee_angle)
    shin=.96 if fore else 1.12
    loft(mesh,knee,P,[(0,-.28,.15,shin,shin),(sign*.11,1.65,.29,shin*.88,shin*1.02),
                      (sign*.04,3.95,-.01,shin*.53,shin*.71),(0,6.15,-.24,shin*.50,shin*.53)])
    scale_plate(mesh,knee,RIDGE,(sign*.12,.20,-shin*.81),(0,-.25,-1),(0,1,-.05),
                shin*1.85,2.40,.32)
    _back_spine(mesh,knee,(sign*.18,.22,shin*.71),.99,1.08,.35)
    ankle=mesh.bone(stem+"_ankle",knee,(0,6.0,-.2),ankle_angle)
    loft(mesh,ankle,SCUTE,[(0,.41,1.29,.69,.62),(0,.74,-.28,1.13,.76),
                          (0,1.07,-1.72,1.40,.70),(0,1.26,-2.48,1.10,.46)])
    for i in range(3):
        spread=i-1
        toe=mesh.bone(stem+f"_toe_{i}",ankle,(spread*.88,1.22,-2.16),(0 if grounded else 22,0,0))
        reach=1.0 if i==1 else .87
        loft(mesh,toe,P,[(0,-.03,.16,.39,.34),(spread*.21,.18,-.82,.39,.38),
                        (spread*.41,.46,-1.72*reach,.29,.31),(spread*.47,.58,-2.10*reach,.22,.24)])
        loft(mesh,toe,T,[(spread*.46,.53,-1.86*reach,.235,.26),(spread*.58,.59,-2.42*reach,.18,.19),
                        (spread*.62,.83,-2.85*reach,.095,.13),(spread*.61,1.03,-2.96*reach,.027,.035)],False)


def tail(mesh, body):
    node=mesh.bone("tail_0",body,(0,8.50,15.90),(-5,0,0))
    widths=(2.88,2.29,1.72,1.36,.98,.61)
    for i,width in enumerate(widths):
        length=(2.8-i*.14)*1.24
        next_width=widths[i+1] if i+1<len(widths) else .27
        loft(mesh,node,P,[(0,0,-.22,width,width*.83),(0,-.03,length*.58,
                       (width+next_width)*.52,(width+next_width)*.40),
                       (0,.05,length+.15,next_width,next_width*.8)])
        for sign,_ in SIDES:
            scale_plate(mesh,node,SCUTE,(sign*width*.73,-width*.28,length*.39),
                        (sign*.80,-.55,0),(0,0,1),width*.87,length*.95,.18)
        _back_spine(mesh,node,(0,-width*.70,length*.35),width*.63+.18,
                    1.65-i*.15,width*.22)
        if i+1<len(widths):
            node=mesh.bone(f"tail_{i+1}",node,(0,.03,length),(-3.0-i,4.8-i*.55,0))
    # A single keratin lance continues the centreline into a needle tip.
    loft(mesh,node,RIDGE,[(0,.04,1.74,.49,.36),(.14,-.13,2.50,.60,.31),
                          (.26,-.42,3.42,.40,.19),(.36,-.76,4.82,.033,.04)],False)
