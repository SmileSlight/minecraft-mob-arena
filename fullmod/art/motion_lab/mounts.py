"""Mount the archer and lancer on a shared saddle space for Blender preview."""


def _joint(parent, offset):
    return {"parent": parent, "offset": offset, "rotation": [0, 0, 0], "boxes": []}


def _spider_legs(bones):
    """Add an ankle under each authored knee for foot lift and extension."""
    for side in ("left", "right"):
        for row in range(4):
            leg = f"m_spider_leg_{side}_{row}"
            # Give the rider's boot a channel between the first two leg roots.
            bones[leg]["offset"][2] += (-1.65, .65, .55, .3)[row]
            link = bones[f"m_spider_link_{side}_{row}_2"]
            joint = f"m_spider_ankle_{side}_{row}"
            bones[joint] = _joint(link["parent"], link["offset"])
            link.update(parent=joint, offset=[0, 0, 0])


def adapt(hero, bones):
    import geometry

    cavalry = hero == "skeleton_horse_rider"
    horse = geometry.raw("skeleton_horse_mount" if cavalry else "spider_mount")
    # Scale geometry about the ground marker, not the rider or their weapon.
    scale = 1.26 if cavalry else 1
    center = 12 if cavalry else 15
    bones["mount"] = _joint("root", [0, (center - 24) * scale, 0])
    for name, node in horse.items():
        if name == "root":
            continue
        node["offset"] = [v * scale for v in node["offset"]]
        if node["parent"] == "root":
            node["parent"] = "mount"
            node["offset"][1] -= bones["mount"]["offset"][1]
        else:
            node["parent"] = "m_" + node["parent"]
        for mesh in node["boxes"]:
            mesh["v"] = [[v * scale for v in point] for point in mesh["v"]]
        bones["m_" + name] = node
    if not cavalry:
        _spider_legs(bones)

    seat = bones["m_saddle"] = _joint("m_body", [0, 10 * scale if cavalry else 11.82, 1.05 if cavalry else -.25])
    slate, seam, edge = (("#292333", "#604035", "#d7a568") if cavalry
                         else ("#272132", "#4b385c", "#bd9bea"))
    seat["boxes"] = [
        geometry.box([-4.8, -.48, -2.75], [4.8, .4, 2.35], slate),
        geometry.box([-3.8, -1.14, -2.4], [3.8, -.24, 2.18], seam),
        geometry.box([-3.9, -1.46, 1.65], [3.9, -.5, 2.3], edge),
    ]
    bones["hips"].update(parent="m_saddle", offset=[0, -1.74, 0])
    for side, sign in (("right", -1), ("left", 1)):
        bones[side + "_leg"]["offset"][0] = sign * (3.45 if cavalry else 3.05)
        if cavalry:
            # Stirrups travel with the boot; the knee absorbs the rider's rising trot.
            loop = bones["m_stirrup_" + side]
            loop.update(parent=side + "_foot", offset=[0, .15, -.55])
            for shape in loop["boxes"]:
                for point in shape["v"]:
                    point[0] *= 1.95

    # Keep the horizontal cape strips together when trailing the shoulders.
    panel = [bone for name, bone in bones.items() if name.startswith("rider_cape_")]
    if panel and len({b["parent"] for b in panel}) == 1:
        pivot = [0, .45, 2.2]
        bones["rider_mantle"] = _joint(panel[0]["parent"], pivot)
        for bone in panel:
            bone["parent"] = "rider_mantle"
            bone["offset"] = [v - p for v, p in zip(bone["offset"], pivot)]
