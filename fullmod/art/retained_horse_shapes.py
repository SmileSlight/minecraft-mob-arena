"""Reference-led bone rider and horse, authored independently of the shared rig.

The body/arm/hip attachment points retain the vanilla player bind contract.  The
horse's saddle stays at y=10.6; its neck and proportions grow around that seat,
not by moving the player or the ground.  Knees are explicit child joints: the
runtime seated pose must counter-rotate ``*_shin`` by +1.4137 radians, while the
dismounted pose leaves their bind rotations at zero.
"""

STYLES = ("skeleton_horse_rider", "skeleton_horse_mount")
EXTRA_MATERIALS = {style: {"PLUME_WHITE": "e2edf1", "PLUME_BLUE": "9ebfcf"}
                   for style in STYLES}
SHIN_JOINTS = {"right_shin": ("right_leg", (0, 5.2, 0)),
               "left_shin": ("left_leg", (0, 5.2, 0))}
SEATED_SHIN_PITCH = 1.4137


def model(style):
    if style == "skeleton_horse_rider":
        return _rider()
    if style == "skeleton_horse_mount":
        return _horse()
    raise ValueError(f"Not a retained horse costume: {style}")


def _rider():
    from costume_shapes import Shape, C, P, T, A, M, E, D, S

    mesh = Shape()
    mesh.bone("head")
    mesh.bone("hat", "head")
    mesh.bone("body")
    # Navy padded coat: the rib plate sits over cloth, not a single cream box.
    mesh.center("body", C, 0, 5.1, .15, 7.0, 10.1, 3.65)
    mesh.center("body", D, 0, 2.4, .15, 6.75, 4.4, 3.8)
    mesh.center("body", T, 0, 3.65, -2.01, .72, 6.1, .62)
    for i in range(5):
        y = 1.2 + i * 1.22
        reach = 3.05 - i * .28
        for sign, side in ((-1, "right"), (1, "left")):
            name = mesh.rod(f"rib_{side}_{i}", "body", T,
                            (sign * .28, y, -2.04),
                            (sign * reach, y + .45, -1.94), .60, .58)
            mesh.center(name, P, 0, .3, .05, .65, .65, .65)
    mesh.center("body", M, 0, 9.4, -.03, 7.45, 1.12, 4.05)
    for x in (-2.8, -1.55, 1.55, 2.8):
        mesh.center("body", P, x, 9.3, -2.15, .71, .75, .4)
    mesh.center("body", D, 0, 9.32, -2.25, 1.55, 1.19, .42)
    for x in (-.6, .6):
        mesh.center("body", T, x, 9.32, -2.51, .23, 1.2, .21)
    mesh.center("body", T, 0, 8.85, -2.51, 1.4, .23, .21)
    mesh.center("body", T, 0, 9.79, -2.51, 1.4, .23, .21)

    # The reference's skull helmet is open around the eyes, with a long grille.
    mesh.center("head", D, 0, -4.20, -.05, 5.9, 6.8, 5.65)
    mesh.center("head", T, 0, -7.50, -.02, 6.30, .85, 5.85)
    mesh.center("head", P, 0, -6.73, .15, 6.13, 1.0, 5.7)
    mesh.center("head", T, 0, -5.74, -2.95, 6.28, .75, .70)
    mesh.center("head", T, 0, -4.65, -3.14, 1.05, 1.70, 1.0)
    for sign, _ in ((-1, "right"), (1, "left")):
        mesh.center("head", T, sign * 2.65, -4.5, -2.75, .70, 2.5, 1.1)
        mesh.center("head", E, sign * 1.45, -5.08, -3.01, 1.10, .40, .27)
        mesh.center("head", P, sign * 2.18, -2.70, -2.86, 1.30, 2.05, 1.12)
    mesh.center("head", D, 0, -2.08, -3.0, 3.58, 2.55, .79)
    for x in (-1.56, -.78, 0, .78, 1.56):
        mesh.center("head", T, x, -2.17, -3.50, .40, 2.70, .61)
    mesh.center("head", P, 0, -.82, -3.30, 3.80, .51, .90)

    # Layered white-blue crest sweeps backwards and down, not two small horns.
    for i in range(11):
        x = ((i % 5) - 2) * .58
        lift = 1.6 + (1 - abs(i - 4) / 7) * 2.2
        z = -.85 + i * .40
        start = (x, -7.30, z)
        knee = (x * 1.8, -7.6 - lift, z + 2.3)
        end = (x * 2.9, -5.5 + i * .15, z + 5.3)
        name = f"head_ridge_single_{i}" if i < 2 else f"rider_plume_{i}"
        plume = "PLUME_BLUE" if i % 3 == 0 else "PLUME_WHITE"
        mesh.rod(name, "head", plume, start, knee, .73, .69)
        mesh.rod(name + "_fall", "head", plume, knee, end, .59, .54)

    for sign, side in ((-1, "right"), (1, "left")):
        arm = mesh.bone(side + "_arm", offset=(sign * 5, 2, 0))
        leg = mesh.bone(side + "_leg", offset=(sign * 1.9, 12, 0))
        mesh.center(arm, C, sign * .1, 4.3, .1, 2.95, 10.7, 3.05)
        mesh.center(arm, D, sign * .06, 9.1, -.10, 2.80, 1.95, 3.12)
        # Two depth layers, eye sockets and lower teeth form real skull pauldrons.
        shoulder = mesh.bone("rider_pauldron_" + side, arm, (sign * .32, -.60, -.05), (0, 0, sign * 7))
        mesh.center(shoulder, P, 0, 0, 0, 4.55, 3.2, 4.5)
        mesh.center(shoulder, T, 0, -.76, -.12, 3.92, 2.08, 4.05)
        mesh.center(shoulder, T, 0, .22, -2.22, 3.84, 1.28, .66)
        for x in (-.95, .95):
            mesh.center(shoulder, D, x, .16, -2.57, .80, .64, .18)
            mesh.center(shoulder, E, x, .11, -2.70, .35, .29, .11)
        mesh.center(shoulder, D, 0, 1.14, -2.40, 1.33, 1.1, .51)
        for x in (-1.2, -.6, 0, .6, 1.2):
            mesh.center(shoulder, T, x, 1.40, -2.62, .32, 1.05, .50)
        # Preserve old skill-adapter socket/spike names, now the skull side horns.
        for i in range(2):
            socket = mesh.bone(f"socket_{side}_{i}", arm,
                               (sign * (1.2 + i * .6), -.55 + i * .7, .15))
            mesh.center(socket, P, 0, 0, 0, 1.25, 1.05, 1.2)
            start = (sign * (1.2 + i * .6), -.55 + i * .7, .15)
            mesh.rod(f"spike_{side}_{i}", arm, T, start,
                     (start[0] + sign * 1.0, start[1] - .9 - .25 * i, start[2] + .1), .72, .7)
        for i in range(3):
            mesh.center(arm, T, sign * .02, 5.0 + i * 1.03, -1.75, 3.18, .62, .80)
        mesh.center(arm, P, 0, 6.25, -1.55, 2.76, 4.3, .72)
        for x in (-.85, 0, .85):
            mesh.center(arm, T, x, 6.35, -1.96, .50, 3.65, .40)
        mesh.center(leg, C, 0, 2.5, .1, 3.0, 5.25, 3.25)
        mesh.center(leg, T, 0, 3.35, -1.68, 2.85, 2.30, .66)
        # The knee follows the thigh; runtime seated mode rotates just the shin.
        shin = mesh.bone(side + "_shin", leg, (0, 5.2, 0))
        mesh.center(shin, C, 0, 2.9, .05, 2.82, 5.7, 3.1)
        mesh.center(shin, P, 0, .8, -1.67, 2.96, 2.3, .70)
        mesh.center(shin, T, 0, 2.55, -1.72, 2.6, 2.8, .65)
        for i in range(3):
            mesh.center(shin, T, 0, 1.12 + i * 1.12, -2.0, 2.85 - .25 * i, .49, .48)
        mesh.center(shin, D, 0, 5.95, -.72, 3.25, 1.70, 4.5)
        mesh.center(shin, M, 0, 5.07, -.45, 3.35, .63, 3.85)

    # Broad swept cape, a continuous overlapping fan with a jagged hem.
    mesh.bone("ornament_right", "body")
    mesh.bone("ornament_left", "body")
    for i in range(11):
        x = (i - 5) * .88
        length = 16.8 - abs(i - 5) * .47 + (i % 3) * .28
        name = f"rider_cape_{i}"
        parent = "ornament_right" if x < 0 else "ornament_left"
        mesh.rod(name, parent, C if i % 3 else S,
                 (x * .73, .65 + abs(i - 5) * .05, 2.04),
                 (x * 1.12, length, 4.2 + abs(i - 5) * .12), 1.17, .55)
        if i in (0, 10):
            mesh.rod(name + "_bone_edge", parent, T,
                     (x * .73, 1.05, 2.50),
                     (x * 1.12, length - .6, 4.68 + abs(i - 5) * .12), .28, .25)
    # Collar V remains visible above the cape's top edge.
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("collar_" + side, "body", T,
                 (sign * 3.25, .6, 2.65), (0, 3.1, 2.82), .48, .42)
    # Slender cavalry silhouette; keep six native hand/hip bind anchors and
    # both shin pivots unchanged, so the held lance and saddle remain aligned.
    for name, bone in mesh.bones.items():
        if bone["parent"] is not None:
            x, y, z = bone["offset"]
            bone["offset"] = (x*.87, y*1.10 if name.startswith(("rider_plume_", "head_ridge_")) else y, z)
        bone["boxes"] = [(mat, x*.87, y*1.10 if name in ("head", "hat") else y,
                           z, w*.87, h*1.10 if name in ("head", "hat") else h, d)
                         for mat, x, y, z, w, h, d in bone["boxes"]]
    return mesh.bones


def _horse():
    from costume_shapes import Shape, C, P, T, A, M, E, D, S

    mesh = Shape()
    body = mesh.bone("body")
    # The saddle is the unchanged player-hip anchor; grow anatomy around it.
    mesh.center(body, D, 0, 12.60, .50, 9.50, 5.20, 14.40)
    mesh.center(body, P, 0, 12.45, .55, 8.90, 4.70, 14.80)
    mesh.center(body, C, 0, 12.65, .55, 9.70, 5.05, 14.25)
    mesh.center(body, M, 0, 10.60, .1, 7.35, 1.15, 8.25)
    mesh.center(body, D, 0, 10.20, 2.92, 7.2, 1.6, 1.95)
    for sign, side in ((-1, "right"), (1, "left")):
        # Segmented dark-blue side cloth has separate ivory hem and visible ribs.
        for i in range(6):
            z = -5.55 + i * 2.4
            depth = 2.66
            drop = 2.85 + .55 * (i % 2)
            mesh.center(body, C if i % 2 else S, sign * 4.76, 12.9 + drop / 2, z, .68, drop, depth)
            mesh.center(body, T, sign * 5.08, 12.7 + drop, z, .27, .47, depth)
        for i in range(4):
            z = -4.70 + i * 2.45
            mesh.rod(f"horse_rib_{side}_{i}", body, T,
                     (sign * 4.90, 12.2, z), (sign * 4.88, 16.65 - .25 * i, z + .5), .60, .69)
        # Harness lies above the cloth, and real rectangular stirrups hang below.
        mesh.rod("saddle_strap_" + side, body, M,
                 (sign * 4.0, 10.15, -.3), (sign * 5.1, 17.65, .35), .72, .52)
        stirrup = mesh.bone("stirrup_" + side, body, (sign * 5.05, 17.65, .35))
        for x in (-.64, .64):
            mesh.center(stirrup, P, x, .78, 0, .28, 1.78, .38)
        mesh.center(stirrup, P, 0, 1.58, 0, 1.55, .31, .38)
        for z, gait in ((-4.9, "front"), (5.7, "hind")):
            leg = mesh.bone(f"{side}_{gait}_leg", body, (sign * 3.02, 14.15, z))
            mesh.center(leg, P, 0, 1.6, .02, 1.72, 4.5, 1.83)
            mesh.center(leg, T, 0, 3.9, .13, 1.97, 1.05, 1.97)
            mesh.center(leg, P, 0, 6.05, -.04, 1.14, 3.82, 1.35)
            mesh.center(leg, T, 0, 7.8, -.09, 1.55, .71, 1.70)
            mesh.center(leg, D, 0, 8.80, -.32, 2.15, 1.80, 2.70)
            mesh.center(leg, M, 0, 8.20, -.50, 2.18, .50, 2.59)
    # Long upright neck, a recognizable nasal cavity, cheek and hooked jaw.
    neck = mesh.bone("neck", body, (0, 11.85, -5.9), (24, 0, 0))
    mesh.center(neck, D, 0, -4.1, .1, 4.2, 10.35, 4.35)
    mesh.center(neck, C, 0, -4.2, -.42, 4.62, 10.45, 3.95)
    for i in range(7):
        y = -.7 - i * 1.26
        mesh.center(neck, T, 0, y, -2.53, 4.83 - i * .14, .55, .56)
        for sign, _ in ((-1, "right"), (1, "left")):
            mesh.center(neck, P, sign * 2.07, y, -2.14, .58, .71, 1.1)
    head = mesh.bone("head", neck, (0, -10.1, -.32), (-18, 0, 0))
    mesh.center(head, D, 0, -.37, -1.95, 3.86, 5.15, 6.70)
    mesh.center(head, P, 0, -1.16, -2.01, 3.92, 3.45, 6.62)
    mesh.center(head, T, 0, -.40, -4.52, 2.87, 2.62, 3.60)
    mesh.center(head, P, 0, 1.64, -4.13, 2.75, 1.13, 3.60)
    mesh.center(head, D, 0, .17, -6.28, 1.50, 1.13, .22)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.center(head, D, sign * 1.89, -.96, -2.42, .24, 1.63, 2.04)
        mesh.center(head, E, sign * 2.04, -1.03, -2.58, .16, .67, .91)
        mesh.rod("horse_cheek_" + side, head, T,
                 (sign * 1.93, -.08, -.95), (sign * 1.58, 1.85, -4.25), .62, .66)
        mesh.rod("horse_ear_" + side, head, T,
                 (sign * 1.02, -2.51, .33), (sign * 1.65, -5.55, 1.0), .79, .81)
        # Bridles connect the skull sides to the saddle, no separate actor.
        mesh.rod("rein_" + side, body, M,
                 (sign * 2.65, 7.3, -8.6), (sign * 3.15, 10.45, -.3), .29, .28)
    # White-blue mane follows both sides of the neck, broad at the poll.
    for i in range(10):
        y = -9.5 + i * .91
        for sign, side in ((-1, "right"), (1, "left")):
            root = (sign * .25, y, 2.03)
            mid = (sign * (.62 + .04 * i), y - 1.85 + .09 * i, 4.13)
            end = (sign * (1.1 + .04 * i), y + 1.2, 6.35 - .12 * i)
            mat = "PLUME_WHITE" if (i + (sign > 0)) % 3 else "PLUME_BLUE"
            mesh.rod(f"mane_{side}_{i}_rise", neck, mat, root, mid, .77, .78)
            mesh.rod(f"mane_{side}_{i}_fall", neck, mat, mid, end, .70, .69)
    # A full layered tail spreads at the croup then falls almost to the fetlocks.
    tail = mesh.bone("tail_base", body, (0, 11.50, 8.2), (-15, 0, 0))
    for i in range(11):
        x = (i - 5) * .46
        bend = (abs(i - 5) % 3) * .22
        start = (x * .45, .25, .05)
        mid = (x, 3.85 + bend, 2.05)
        end = (x * .8, 10.25 - abs(i - 5) * .50, 3.35 + (i % 3) * .18)
        mat = "PLUME_WHITE" if i % 3 else "PLUME_BLUE"
        mesh.rod(f"tail_lock_{i}_rise", tail, mat, start, mid, .79, .83)
        mesh.rod(f"tail_lock_{i}_fall", tail, mat, mid, end, .69, .72)
    # Pointed breast drape and ivory diamond identify the saddle's front view.
    for i in range(5):
        x = (i - 2) * 1.5
        mesh.center(body, C if i % 2 else S, x, 15.3 - abs(i - 2) * .25,
                    -7.16, 1.74, 5.0 - abs(i - 2) * 1.02, .62)
    for sign, side in ((-1, "right"), (1, "left")):
        mesh.rod("breast_trim_" + side, body, T,
                 (sign * 3.85, 12.65, -7.40), (0, 18.0, -7.46), .43, .35)
    mesh.center(body, T, 0, 15.70, -7.59, 1.08, 1.67, .38)
    # One visual size step: the trunk grows longitudinally, and the upright
    # neck/head grows upward. Saddle Y=10.6 and the four old hoof soles remain
    # fixed, avoiding a detached rider or a visual floor penetration.
    for name, bone in mesh.bones.items():
        node = name
        while node is not None and node != "neck":
            node = mesh.bones[node]["parent"]
        neck_part = node == "neck"
        x, y, z = bone["offset"]
        bone["offset"] = (x, y*1.35 if neck_part and name != "neck" else y, z*1.20)
        bone["boxes"] = [(mat, x, y*1.35 if neck_part else y, z*1.20,
                           w, h*1.35 if neck_part else h, d*1.20)
                         for mat, x, y, z, w, h, d in bone["boxes"]]
    return mesh.bones
