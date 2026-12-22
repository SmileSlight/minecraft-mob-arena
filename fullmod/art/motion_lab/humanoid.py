"""Anatomical bind poses for the motion lab, in the costume's native pixel axes.

The costume data is made of rigid boxes. Split the actual mesh at hinges so
bones carry geometry (including boots, wraps and fingers), not just sockets.
The original costume files and their palettes are never modified.
"""
from __future__ import annotations


# Elbow and palm centre measured down the hanging arm. A pre-authored elbow
# (the skeleton) or knee (mounted riders) takes precedence over this table.
_ARM = {
    "skeleton": (4.37, 9.24), "stray": (4.80, 9.85),
    "wither_skeleton": (4.80, 9.85), "pillager": (5.35, 9.40),
    "zombie": (4.55, 8.26), "drowned": (4.95, 9.38),
    "zombified_piglin": (5.05, 9.68), "enderman": (4.60, 9.91),
    "piglin": (5.00, 9.82), "piglin_brute": (5.00, 9.82),
    "giant": (5.88, 12.38), "creaking": (6.03, 11.18),
    "warden": (5.20, 9.80), "iron_golem": (5.20, 10.02),
    "mutant_zombie": (4.39, 9.80), "vex": (5.41, 10.30),
    "skeleton_horse_rider": (4.50, 9.06), "spider_jockey": (4.85, 9.56),
}

# A number of thinner torsos stop just above the waist, leaving open gaps
# when the torso swivels. These supports sit underneath the original costume.
_JOINT = {
    "skeleton": "#857563", "wither_skeleton": "#38343e",
    "stray": "#728593", "spider_jockey": "#786674",
    "skeleton_horse_rider": "#80776d",
}


def _joint(parent, x, y, z=0):
    return {"parent": parent, "offset": [x, y, z], "rotation": [0, 0, 0], "boxes": []}


def _sub(p, q):
    return [a - b for a, b in zip(p, q)]


def _local_box(box, pivot):
    return {**box, "v": [_sub(v, pivot) for v in box["v"]]}


def _split(boxes, dst, pivot, y, overlap=.19):
    """Local Y cut, with a short internal lap for flexion.

    Preserve tapered cross sections by interpolating the four source edge
    pairs. Don't flatten angled decorative plates onto a horizontal plane.
    When a rigid plate straddles the seam it follows its centre of mass.
    """
    upper = []
    for box in boxes:
        points = box["v"]
        # In the native corner order flipping bit 1 steps along local Y.
        edges = [(i, i + 2) for i in (0, 1, 4, 5)]
        if all(points[i][1] < y - overlap and points[j][1] > y + overlap
               for i, j in edges):
            top, bottom = list(points), list(points)
            for i, j in edges:
                start, end = points[i], points[j]
                for vertices, index, plane in ((top, j, y + overlap), (bottom, i, y - overlap)):
                    t = (plane - start[1]) / (end[1] - start[1])
                    vertices[index] = [a + (b - a) * t for a, b in zip(start, end)]
            upper.append({**box, "v": top})
            dst.append(_local_box({**box, "v": bottom}, pivot))
        elif sum(v[1] for v in points) >= 8 * y:
            dst.append(_local_box(box, pivot))
        else:
            upper.append(box)
    return upper


def _bend(bones, parent, name, pivot):
    """Attach a lower segment while retaining existing authored joints."""
    if name in bones:
        return bones[name]["offset"]
    x, y, z = pivot
    new = bones[name] = _joint(parent, x, y, z)
    upper = bones[parent]
    upper["boxes"] = _split(upper["boxes"], new["boxes"], pivot, y)
    for child_name, child in bones.items():
        if child_name == name or child["parent"] != parent:
            continue
        if child["offset"][1] >= y or "boot" in child_name:
            child["parent"] = name
            child["offset"] = _sub(child["offset"], pivot)
    return pivot


def _arm(hero, bones, side, sign):
    arm, fore, hand = (f"{side}_{name}" for name in ("arm", "forearm", "hand"))
    hinge, palm = _ARM.get(hero, (5.75, 10.55))
    elbow_x = palm_x = 0
    if hero == "giant":
        # Giant bracelets are offset outwards. Pin the elbow inside the cuff.
        bones[arm]["offset"][0] = sign * 6.35
        elbow_x, palm_x = sign * 1.55, sign * 2.3
    elbow = _bend(bones, arm, fore, [elbow_x, hinge, 0])
    anchor = _sub([palm_x, palm, 0], elbow)
    grip = bones[hand] = _joint(fore, *anchor)
    # The hand rotates about the grip; its mesh starts slightly above it.
    wrist = anchor[1] - (1.84 if hero == "giant" else 1.08)
    lower = bones[fore]
    lower["boxes"] = _split(lower["boxes"], grip["boxes"], anchor, wrist, .13)
    for name, child in bones.items():
        if child["parent"] == fore and ("finger" in name or "thumb" in name):
            child["parent"] = hand
            child["offset"] = _sub(child["offset"], anchor)


def _greave(hero, calf, foot, pivot):
    """Keep the heavy ankle guard on the boot as the calf pitches forward."""
    plates, calf["boxes"] = calf["boxes"], []
    # Taper the front of tall plates into the boot, so the rim clears the
    # floor in deep squats. Keep the layers slightly separated in depth.
    slope = .15 if hero == "mutant_zombie" else .38
    for plate in plates:
        if min(v[1] for v in plate["v"]) >= pivot[1] - 1.4:
            foot["boxes"].append(_local_box(plate, pivot))
            continue
        for vertex in plate["v"]:
            limit = 1.42 + max(0, pivot[1] - vertex[1]) * slope
            if vertex[2] < -limit:
                vertex[2] = -limit + .08 * (vertex[2] + limit)
        calf["boxes"].append(plate)


def _leg(hero, bones, side):
    leg, shin, foot = (f"{side}_{name}" for name in ("leg", "shin", "foot"))
    knee = _bend(bones, leg, shin, [0, 6, 0])
    ankle = 9.50 if hero == "spider_jockey" else 10
    pivot = _sub([0, ankle, 0], knee)
    _bend(bones, shin, foot, pivot)
    if hero in ("warden", "iron_golem", "mutant_zombie", "giant"):
        _greave(hero, bones[shin], bones[foot], pivot)
    # Some original boot boxes are in thigh coordinates even though their
    # pivot is at the hip. Rebase these decorations onto the ankle in place.
    boot = bones.get(side + "_boot")
    if boot and boot["parent"] == foot and not any(boot["rotation"]):
        # Separate the shaft of the boot from its toe. The leather above
        # the ankle follows the shin even when the foot plants on a slope.
        boot["offset"][1] += ankle
        toe = []
        shaft = _split(boot["boxes"], toe, [0, ankle, 0], ankle, .15)
        boot["boxes"] = toe
        shift = _sub(knee, boot["offset"])
        bones[shin]["boxes"].extend(_local_box(b, shift) for b in shaft)


def adapt(hero, bones):
    """Reparent the six independent body roots. Preserve bind-space placement."""
    from geometry import box

    hips = bones["hips"] = _joint("root", 0, -12)
    bones["chest"] = _joint("hips", 0, -2)
    for name, bone in bones.items():
        if name == "hips" or bone["parent"] != "root":
            continue
        lower = name in ("left_leg", "right_leg")
        bone["parent"] = "hips" if lower else "chest"
        bone["offset"] = _sub(bone["offset"], [0, -12 if lower else -14, 0])

    torso = bones["body"]
    torso["boxes"] = _split(torso["boxes"], hips["boxes"], [0, 12, 0], 10, .32)
    for name, bone in bones.items():
        if bone["parent"] == "body" and name.startswith(("pelvis_", "hip_kelp_", "powder_pouch", "smoke_tin")):
            bone["parent"] = "hips"
            bone["offset"] = _sub(bone["offset"], [0, 12, 0])

    # Narrow infill stays under the armour where separate costume sections
    # otherwise show daylight at the neck, shoulders or belt in a deep bend.
    shade = _JOINT.get(hero, torso["boxes"][0]["c"][4])
    torso["boxes"].append(box([-.82, -1.23, -.69], [.82, 1.18, .69], shade))
    if hero in _JOINT or hero in ("witch", "enderman"):
        torso["boxes"].append(box([-5.28, 1.21, -.69], [5.28, 2.62, .69], shade))
    if hero in _JOINT:
        hips["boxes"].append(box([-2.32, -2.73, -.82], [2.32, .43, .82], shade))
    elif hero in ("pillager", "zombie", "drowned", "zombified_piglin", "piglin",
                  "piglin_brute", "enderman", "warden", "iron_golem", "mutant_zombie"):
        trousers = bones["right_leg"]["boxes"][0]["c"][4]
        hips["boxes"].append(box([-2.9, -1.72, -1.21], [2.9, .52, 1.21], trousers))

    for side, sign in (("right", -1), ("left", 1)):
        _arm(hero, bones, side, sign)
        _leg(hero, bones, side)
