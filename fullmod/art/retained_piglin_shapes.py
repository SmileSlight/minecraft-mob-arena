"""Reference-board Piglin and Piglin Brute in the retained player bind rig.

Only visual boxes, per-style colours and child bones are authored here.  The
native hand/leg joints, old named joints and gameplay size are not changed.
"""

import math


PALETTES = {
    "piglin": ("76252c", "302b25", "c49a42", "dbca9a", "b77b67", "eee0b8", "1e1b19", "543a29"),
    "piglin_brute": ("52382e", "35312c", "bd9844", "c83221", "a57160", "d4c49d", "1d1a18", "77262e"),
}


def model(style):
    if style not in PALETTES:
        raise ValueError(f"Retained piglin author cannot build {style}")
    from costume_shapes import Shape, C, P, T, A, M, E, D, S, SIDES

    brute = style == "piglin_brute"
    mesh = Shape()
    for name, parent, offset, rotation in (
        ("head", None, (0, 0, 0), (0, 0, 0)),
        ("hat", "head", (0, 0, 0), (0, 0, 0)),
        ("body", None, (0, 0, 0), (0, 0, 0)),
        ("right_arm", None, (-5, 2, 0), (0, 0, 0)),
        ("right_leg", None, (-1.9, 12, 0), (0, 0, 0)),
        ("left_arm", None, (5, 2, 0), (0, 0, 0)),
        ("left_leg", None, (1.9, 12, 0), (0, 0, 0)),
        ("ear_right", "head", (-3.95, -6.1, .3), (0, -6, -18)),
        ("ear_left", "head", (3.95, -6.1, .3), (0, 6, 18)),
        ("sling_left", "body", (3.31, .1, -2.65), (33.03, -89.081, 0)),
    ):
        mesh.bone(name, parent, offset, rotation)
    if brute:
        mesh.bone("sling_right", "body", (-3.25, .75, -2.67), (39.354, 89.116, 0))
        for sign, side in SIDES:
            mesh.bone("ornament_" + side, "body", (sign * .58, 1.08, 2.41), (7, sign * 9, -sign * 5))
    else:
        mesh.bone("crossbow_sling", "body", (-2.95, 9, 2.8), (145.675, 85.801, 0))

    # The helmet stops around the face.  A pink projecting muzzle, recessed
    # nostrils and actual tusks distinguish the silhouette from a generic mask.
    mesh.center("head", P, 0, -4.18, .08, 8.2, 8.12, 7.35)
    mesh.center("head", M, 0, -2.61, -3.54, 7.25, 4.82, 1.19)
    mesh.center("head", D, 0, -4.83, -3.84, 6.84, 1.31, .54)
    mesh.center("head", P, 0, -6.9, -.03, 8.29, 2.77, 7.53)
    mesh.center("head", M, 0, -2.0, -4.28, 3.42 if brute else 3.7, 2.26, 2.36)
    mesh.center("head", M, 0, -.86, -4.07, 3.85, .62, 1.76)
    for sign, _ in SIDES:
        mesh.center("head", D, sign * .78, -2.18, -5.5, .58, .81, .2)
        mesh.center("head", T if brute else E, sign * 1.83, -4.74, -4.16, 1.02, .68, .34)
        mesh.center("head", D, sign * (1.76 if brute else 1.96), -4.74, -4.36, .39, .65, .14)

    # Original ear roots retain their exact bind transforms.  The long three-
    # lobe hunter ears droop below the helmet; the brute has short pointed ears.
    for sign, side in SIDES:
        ear = "ear_" + side
        if brute:
            pieces = ((.55, -.03, 1.5, 1.47, 1.51), (1.58, -.51, 1.32, .9, 1.15),
                      (2.34, -.8, .63, .55, .85))
        else:
            pieces = ((.45, .15, 1.65, 1.76, 2.3), (1.6, 1.1, 1.75, 2.02, 2.15),
                      (2.58, 2.31, 1.47, 1.79, 1.95))
        for i, (x, y, w, h, d) in enumerate(pieces):
            mesh.center(ear, M, sign * x, y, -.1, w, h, d)
            if brute:
                mesh.center(ear, C, sign * x, y+.1, -.1-d/2, w*.52, h*.58, .17)

    # Warm ivory teeth come out of the sides of the muzzle, not two painted
    # light stripes.  The brute curves its large tusks back beside the cheeks.
    ivory = E if brute else A
    for sign, side in SIDES:
        if brute:
            points = ((sign*2.14, -.68, -3.97), (sign*2.76, -1.42, -4.48),
                      (sign*3.0, -2.43, -4.4), (sign*3.13, -3.12, -4.15))
            for i, (start, end) in enumerate(zip(points, points[1:])):
                mesh.rod(f"tusk_{side}_{i}", "head", ivory, start, end,
                         (.96, .75, .47)[i], (.91, .71, .45)[i])
        else:
            mesh.center("head", ivory, sign*2.02, -1.13, -5.0, .7, 1.38, .74)
            mesh.center("head", ivory, sign*2.1, -1.98, -4.91, .48, .58, .56)

    # Helmet metalwork: hunter brow band and central keeper; brute has strong
    # longitudinal gold ribs and a cheek rim without covering the pink snout.
    if brute:
        for x in (-3.02, 0, 3.02):
            mesh.center("head", T, x, -6.44, -3.87, .58 if x else .9, 3.86, .47)
            mesh.center("head", T, x, -8.31, .02, .58 if x else .9, .22, 7.49)
        for sign, _ in SIDES:
            mesh.center("head", T, sign*4.14, -3.98, .11, .34, 7.4, .55)
        mesh.center("head", T, 0, -.27, 3.83, 8.4, .41, .33)
        # A real open octagonal nose ring in front of the muzzle.
        ring = [(math.cos(i*math.pi/4)*.87, -1.2+math.sin(i*math.pi/4)*.88, -5.66)
                for i in range(8)]
        for i in range(8):
            mesh.rod(f"nose_ring_{i}", "head", T, ring[i], ring[(i+1)%8], .27, .27)
    else:
        mesh.center("head", T, 0, -5.91, -3.88, 8.3, .85, .49)
        mesh.center("head", T, 0, -5.62, -4.12, 1.18, 1.79, .5)
        for x in (-3.54, -2.78, 2.78, 3.54):
            mesh.center("head", T, x, -5.75, -4.13, .55, .63, .32)

    # Distinct clothing silhouettes: the hunter has visible dark-red tunic;
    # the brute has leather, an independent raised chest seal and red drapery.
    width, depth = (9.05, 5.05) if brute else (8.0, 4.33)
    mesh.center("body", C, 0, 5.15, .02, width, 10.3, depth)
    mesh.center("body", D, 0, .35, -.04, width*.43, .74, depth*.69)
    mesh.center("body", C, 0, 10.82, -.01, width*.94, 1.79, depth*.92)
    if brute:
        # Black plaque, metal border and raised red ring/sigil.  The plaque is
        # independent of the broad back cape and cannot turn into a thin strap.
        mesh.center("body", D, 0, 4.61, -2.86, 4.72, 4.87, .7)
        for sign in (-1, 1):
            mesh.center("body", P, sign*2.24, 4.61, -3.23, .4, 4.92, .36)
            mesh.center("body", P, 0, 4.61+sign*2.2, -3.23, 4.72, .4, .36)
        for x,y,w,h in ((-1.13,3.15,.62,.62),(0,2.91,1.3,.56),(1.13,3.15,.62,.62),
                        (-1.48,4.13,.58,.98),(1.48,4.13,.58,.98),(-1.13,5.17,.62,.62),
                        (0,5.47,1.36,.62),(1.13,5.17,.62,.62),(0,4.13,.6,1.31),
                        (.58,4.71,.65,.59)):
            mesh.center("body", A, x,y,-3.48,w,h,.31)
        for sign, side in SIDES:
            mesh.rod("chest_rail_"+side, "body", P, (sign*3.72,.38,-2.77),
                     (sign*2.4,7.2,-2.87), .67,.47)
    else:
        for sign, side in SIDES:
            mesh.rod("necklace_"+side,"body",T,(sign*2.33,.4,-2.38),
                     (0,3.65,-2.53), .37,.3)
        mesh.rod("pendant", "body", T, (0,3.4,-2.6), (-.58,5.16,-2.62), .51,.36)

    # Belt and square hollow buckle, shared only as geometry in this module.
    mesh.center("body", D, 0, 9.81, .03, width+ .46, 1.75, depth+.51)
    for sign in (-1,1):
        mesh.center("body", T, sign*.96,9.81,-depth/2-.46,.43,1.79,.48)
        mesh.center("body", T, 0,9.81+sign*.7,-depth/2-.46,2.32,.4,.48)
    mesh.center("body",T,.09,9.81,-depth/2-.74,.41,.36,.25)
    for sign, side in SIDES:
        mesh.center("body",T,sign*(width/2-.27),9.8,-depth/2-.38,.5,1.45,.3)

    for sign, side in SIDES:
        arm, leg = side+"_arm", side+"_leg"
        arm_width = 4.15 if brute else 3.4
        shoulder_x, shoulder_w = (sign*.97,5.74) if brute else (sign*.39,4.56)
        shoulder_h, shoulder_d = (4.37,5.46) if brute else (3.81,4.73)
        mesh.center(arm,M,sign*.19,3.47,0,arm_width,7.54,arm_width+.24)
        mesh.center(arm,P,shoulder_x,.12,0,shoulder_w,shoulder_h,shoulder_d)
        mesh.center(arm,P,shoulder_x,-1.59,-.02,shoulder_w-.27,.88,shoulder_d-.23)
        if brute:
            # Gold-edged box pauldrons form a broad heavy silhouette.
            for z in (-shoulder_d/2-.08,shoulder_d/2+.08):
                mesh.center(arm,T,shoulder_x,shoulder_h/2-.02,z,shoulder_w+.15,.43,.32)
                for sx in (-1,1):
                    mesh.center(arm,T,shoulder_x+sx*(shoulder_w/2-.18),.2,z,.41,4.42,.32)
            mesh.center(arm,T,shoulder_x,-2.08,0,shoulder_w,.33,shoulder_d)
        else:
            for x in (-1.4,1.4):
                mesh.center(arm,T,x+shoulder_x,.18,-shoulder_d/2-.12,.39,.46,.28)

        # Black bracers leave the pink upper arm and lower hand exposed.
        mesh.center(arm,P,sign*.13,7.13,-.02,arm_width+.08,3.4,arm_width+.55)
        for y in (5.65,8.62):
            mesh.center(arm,T,sign*.13,y,-.02,arm_width+.23,.42,arm_width+.73)
        mesh.center(arm,C if brute else M,sign*.09,9.85,-.11,arm_width*.88,2.35,arm_width*.79)
        for i,x in enumerate((-1.08,-.36,.36,1.08)):
            mesh.center(arm,D if brute else M,x+sign*.1,10.64,-.99,.57,.98,1.02)
        mesh.center(arm,C if brute else M,-sign*(arm_width*.47),9.53,-.47,.81,1.6,1.16)
        if not brute and side == "left":
            # The hunter's large octagonal gold wrist guard is not a tiny dot.
            for ix in (-1,0,1):
                for iy in (-1,0,1):
                    if abs(ix)==abs(iy)==1:
                        continue
                    mesh.center(arm,T,ix*1.05+sign*.13,7.04+iy*1.04,-2.36,1.22,1.22,.57)
            mesh.center(arm,D,sign*.13,7.04,-2.71,.96,.96,.18)

        # Leg panels stay attached to the native leg, leaving the hand/weapon
        # offsets untouched.  Brute tassets are real split red hanging panels.
        mesh.center(leg,P if brute else C,sign*.02,5.25,.02,3.62,10.5,4.12)
        if brute:
            mesh.center(leg,S,sign*.08,1.63,-2.29,3.55,3.69,.44)
            for i,x in enumerate((-1.19,0,1.19)):
                mesh.center(leg,S,x+sign*.08,3.53+(.23 if i%2 else 0),-2.32,.99,1.74,.4)
        # Gold knee strap and black knee shell, rather than uncoloured wraps.
        mesh.center(leg,P,0,5.35,-.03,3.83,2.65,4.41)
        mesh.center(leg,T,0,5.4,-.03,3.98,.51,4.57)
        if brute:
            mesh.center(leg,T,0,4.62,-2.37,3.46,.51,.43)
            mesh.center(leg,P,0,7.93,-.07,3.91,1.37,4.56)
        else:
            for sx in (-1,1):
                mesh.center(leg,T,sx*.68,5.4,-2.47,.4,1.61,.35)
                mesh.center(leg,T,0,5.4+sx*.6,-2.47,1.74,.39,.35)
        boot = mesh.bone(side+"_boot",leg,(sign*.28,0,0))
        mesh.center(boot,P,0,9.7,-.15,3.89,3.54,4.65)
        mesh.center(boot,D,0,11.71,-.75,4.18,.58,6.0)
        mesh.center(boot,P,0,10.66,-1.1,4.07,1.69,5.46)
        if brute:
            for sx in (-1,1):
                mesh.center(boot,T,sx*1.55,10.36,-3.73,.77,1.75,.4)
                mesh.center(boot,T,0,10.36+sx*.7,-3.73,3.87,.35,.4)
            mesh.center(boot,P,0,10.36,-3.73,2.35,1.1,.34)
            mesh.center(boot,T,0,9.72,-2.54,3.89,.47,2.59)
        else:
            for x in (-1.36,1.36):
                mesh.center(boot,T,x,10.51,-2.18,.48,1.52,3.44)
            mesh.center(boot,T,0,9.71,.02,4.02,.44,4.87)

    if brute:
        # The shoulder drape really descends from the original ornament joints;
        # the long lower cloth follows body instead of inheriting a rigid
        # twenty-pixel lever.  The layers overlap by over five model pixels.
        # This keeps the wide red silhouette while flex does not drive the hem
        # through the calves.  No overall raising or shortening is applied.
        lower=mesh.bone("cape_root", "body", (0,.24,2.87),(8,0,0))
        lengths=(1.1,.3,1.5,.7,2.1,.6,1.35,.2,1.0)
        for i in range(9):
            x=(i-4)*1.18
            length=17.6+lengths[i]

            def lower_depth(y):
                turn=max(0,min(1,(y-4.5)/5.5))
                return (.21+(i%2)*.27+.017*y+.012*max(0,y-7)**2
                        +.65*turn*turn*(3-2*turn))

            for j in range(6):
                y0=4.5+j*(length-4.5)/6-.075
                y1=4.5+(j+1)*(length-4.5)/6+.075
                mesh.rod(f"cape_lower_{i}_{j}",lower,S,
                         (x,y0,lower_depth(y0)),(x,y1,lower_depth(y1)),1.37,.47)
                if i%2:
                    mesh.rod(f"cape_lower_seam_{i}_{j}",lower,D,
                             (x+.48,y0,lower_depth(y0)-.28),
                             (x+.48,y1,lower_depth(y1)-.28),.11,.14)
            mesh.rod(f"cape_lower_hem_{i}",lower,S,
                     (x,length-.05,lower_depth(length-.05)),
                     (x+.1,length+.87,lower_depth(length+.87)),.91,.4)

        # Three inverse-bind nodes restore the intended shared rest position
        # below the old, unchanged ornament transforms.  Only the shoulder
        # overlay inherits their actual idle yaw and action flex.
        for sign, side in SIDES:
            original="ornament_"+side
            unpitch=mesh.bone("cape_"+side+"_unpitch",original,rotation=(-7,0,0))
            unyaw=mesh.bone("cape_"+side+"_unyaw",unpitch,rotation=(0,-sign*9,0))
            unroll=mesh.bone("cape_"+side+"_unroll",unyaw,rotation=(0,0,sign*5))
            cape=mesh.bone("cape_"+side+"_sheet",unroll,(-sign*.58,-.84,.81+sign*.025),(8,0,0))
            for column in range(5):
                i=4+sign*column
                x=sign*column*1.18
                width=2.0 if column==0 else 1.37
                for j in range(3):
                    y0=j*10.1/3-.075
                    y1=(j+1)*10.1/3+.075
                    z0=.21+(i%2)*.27+.017*y0
                    z1=.21+(i%2)*.27+.017*y1
                    mesh.rod(f"cape_{side}_{column}_{j}",cape,S,
                             (x,y0,z0),(x,y1,z1),width,.47)
            mesh.rod("cape_fold_"+side,cape,S,(sign*4.73,1,.27),(0,5.1,.55),.55,.36)
    else:
        # A slanted back quiver, with a complete gold lip/base band and three
        # visible feathered bolts.  The former sling-only back is not retained.
        quiver=mesh.bone("back_quiver","body",(2.55,9.0,4.1),(0,0,145))
        mesh.center(quiver,S,0,3.9,0,2.68,7.95,2.8)
        for x in (-1.13,1.13):
            mesh.center(quiver,D,x,3.88,-1.37,.31,8.02,.28)
        for y in (.27,7.15):
            mesh.center(quiver,T,0,y,0,2.9,.59,3.03)
        mesh.center(quiver,D,0,7.9,0,2.35,.19,2.4)
        for i,x in enumerate((-.78,0,.78)):
            bolt=mesh.bone(f"quiver_bolt_{i}",quiver,(x,7.8,(i%2-.5)*.66),(0,0,(i-1)*4))
            mesh.center(bolt,S,0,1.05,0,.3,2.5,.3)
            mesh.center(bolt,E,0,2.23,0,.62,.86,.43)
            mesh.center(bolt,E,0,2.23,0,.4,.89,.76)

    return mesh.bones
