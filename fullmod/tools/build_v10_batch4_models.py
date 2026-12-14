"""Additional articulated costume pieces, mapped to the native costume atlas.

The existing materials retain their own UVs. A full-bright pass only takes
ownership of the small emissive insets, never their surrounding armour.
"""

from copy import deepcopy
from collections import Counter
import json
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
SIDES = (("left", 1), ("right", -1))


class Extension:
    def __init__(self, mesh):
        self.source = mesh["bones"]
        self.bones = {}
        self.passes = deepcopy(mesh["renderPasses"])
        self.opaque = self.passes[0]["boxes"]
        for layer in self.passes:
            if layer["id"] == "emissive_opaque":
                self.lit = layer["boxes"]
                break
        else:
            self.lit = {}
            self.passes.append({"id": "emissive_opaque", "blend": "opaque",
                                "emissive": True, "boxes": self.lit})

    def relight(self, bone, *indices):
        for index in indices:
            self.opaque[bone].remove(index)
            self.lit.setdefault(bone, []).append(index)
        if not self.opaque[bone]:
            del self.opaque[bone]

    def joint(self, name, parent, offset, rot=(0, 0, 0)):
        if parent not in self.source and parent not in self.bones:
            raise KeyError(parent)
        if name in self.source or name in self.bones:
            raise ValueError(f"Duplicate bone {name}")
        self.bones[name] = {"parent": parent, "offset": offset, "rotation": rot, "boxes": []}
        return name

    def piece(self, bone, swatch, center, size, *, lit=False, tip=1.0, sweep=0):
        """Fit a tapered solid into the chosen swatch without crossing its UV seam."""
        source, index = swatch
        u, v, _, _, _, w, h, d = self.source[source]["boxes"][index]
        part = self.bones[bone]
        local = len(part["boxes"])
        # The baked cube defines UV dimensions; the corners independently define shape.
        part["boxes"].append([u, v, -w / 2, -h / 2, -d / 2, w, h, d])
        (self.lit if lit else self.opaque).setdefault(bone, []).append(local)
        x, y, z = center
        dx, dy, dz = size
        corners = []
        for sx in (-1, 1):
            for sy in (-1, 1):
                taper = tip if sy > 0 else 1.0
                for sz in (-1, 1):
                    corners.append([round(x + sx * dx * taper / 2, 4),
                                    round(y + sy * dy / 2, 4),
                                    round(z + sz * dz * taper / 2 + sy * sweep / 2, 4)])
        part.setdefault("corners", {})[str(local)] = corners

    def save(self, name):
        # Catch duplicate full-bright geometry, unassigned pieces and stale atlas indices.
        expected = Counter((bone, i) for parts in (self.source, self.bones)
                           for bone, data in parts.items() for i in range(len(data["boxes"])))
        actual = Counter((bone, i) for layer in self.passes for bone, indices in layer["boxes"].items()
                         for i in indices)
        if not 1 <= len(self.passes) <= 4 or actual != expected:
            raise ValueError(f"Invalid material passes on {name}: missing {expected - actual}, extra {actual - expected}")
        path = ASSETS / "costume_extensions" / f"{name}.json"
        path.parent.mkdir(exist_ok=True)
        # Preserve all native pass assignments, including translucent smoke and wings.
        extension = {"bones": self.bones, "renderPasses": self.passes}
        path.write_text(json.dumps(extension, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def phantom(mesh):
    mesh.relight("head", 7, 8, 13, 14)
    for side, sign in SIDES:
        # A third small wing joint bends the scythe tip without stretching the membrane.
        falx = mesh.joint("falx_" + side, "wingtip_" + side, (6.53 * sign, .54, 1.36),
                          (84, -16 * sign, 0))
        mesh.piece(falx, ("head", 2), (0, .82, 0), (.91, 2.22, .42), tip=.23, sweep=-.28)
        mesh.piece(falx, ("tail_0", 3), (.28 * sign, .77, -.07), (.24, 1.83, .31), tip=.13, sweep=-.34)
        mesh.piece(falx, ("head", 7), (-.16 * sign, .58, -.23), (.17, 1.49, .1),
                   tip=.2, sweep=-.21, lit=True)
        pinion = mesh.joint("pinion_" + side, "tail_3", (.19 * sign, -.16, 1.42),
                            (85, 23 * sign, 0))
        mesh.piece(pinion, ("wing_left", 10), (0, .9, 0), (1.15, 2.32, .2), tip=.06)
        mesh.piece(pinion, ("head", 8), (0, .77, -.13), (.15, 1.66, .1), tip=.12, lit=True)
    mesh.save("phantom")


def bee(mesh):
    mesh.relight("royal_crest", 1, 2, 4, 6)
    for side, sign in SIDES:
        mesh.relight("pollen_" + side, 0, 1, 2)
        # Smaller articulated pollen bells sit below the existing pollen baskets.
        bell = mesh.joint("pollen_bell_" + side, "pollen_" + side, (0, .68, 0), (8, 0, -15 * sign))
        mesh.piece(bell, ("royal_crest", 5), (0, .08, 0), (.59, .22, .59), tip=.76)
        mesh.piece(bell, ("royal_crest", 2), (0, .38, 0), (.39, .52, .39), tip=.16, lit=True)
        # Two small contrasting carapace blades turn out when the sheath opens.
        barb = mesh.joint("barb_guard_" + side, "needle_sheath_" + side, (0, -.1, .34),
                          (82, 11 * sign, 0))
        mesh.piece(barb, ("stinger", 0), (0, .39, 0), (.59, 1.44, .47), tip=.12)
        mesh.piece(barb, ("royal_crest", 5), (0, .41, -.21), (.32, 1.13, .14), tip=.15, lit=True)
    mesh.save("bee")


def ghast(mesh):
    mesh.relight("mouth", 6)
    for side, sign in SIDES:
        mesh.relight("eye_" + side, 2)
        # Lantern tears have a second hinge so the ember trails the dark stone bead.
        teardrop = mesh.joint("tear_" + side, "eye_" + side, (1.27 * sign, 1.38, -.53),
                              (0, 0, -8 * sign))
        mesh.piece(teardrop, ("eye_left", 0), (0, 1.14, 0), (.66, 2.3, .42), tip=.6)
        mesh.piece(teardrop, ("eye_left", 1), (0, .98, -.21), (.39, 2.05, .16), tip=.37)
        flame = mesh.joint("teardrop_" + side, teardrop, (0, 2.25, 0), (0, 45, 0))
        mesh.piece(flame, ("eye_left", 2), (0, .53, 0), (.69, 1.34, .69), tip=.14, lit=True)
        mesh.piece(flame, ("gill_left", 1), (0, -.2, 0), (.57, .51, .57), tip=1.22)
    for index in (0, 2, 6, 8):
        joint = mesh.joint(f"cinder_{index}", f"tentacle_{index}_tip", (0, 3.24, 0))
        mesh.piece(joint, ("mouth", 5), (0, 0, 0), (1.51, .48, 1.51), tip=.89)
        mesh.piece(joint, ("mouth", 6), (0, .33, 0), (1.26, .27, 1.26), tip=.94, lit=True)
    mesh.save("ghast")


def wither(mesh):
    # Luminous slivers sit inside a dark frame instead of replacing the mantle.
    for side, sign in SIDES:
        spur = mesh.joint("shoulder_spur_" + side, "mantle_" + side,
                          (2.2 * sign, .11, -4.21), (10, 0, -22 * sign))
        mesh.piece(spur, ("mantle_left", 9), (0, 1.08, 0), (1.37, 3.78, .84), tip=.22, sweep=-.42)
        mesh.piece(spur, ("star_core", 2), (0, .84, -.4), (.52, 2.27, .23),
                   tip=.22, sweep=-.32, lit=True)
        mesh.piece(spur, ("mantle_left", 4), (0, -.33, -.06), (1.66, .68, 1.04), tip=.85)
        orb = mesh.joint("pendant_" + side, "chain_" + side, (0, 5.88, -.62), (0, 45, 0))
        mesh.piece(orb, ("mantle_left", 5), (0, -.07, 0), (.82, .87, .82), tip=1.25)
        mesh.piece(orb, ("star_core", 1), (0, .92, 0), (.84, 1.28, .84), tip=.12, lit=True)
    mesh.save("wither")


def blaze(mesh):
    # Inlays inherit the orbital transform of each stave. No extra world entities.
    for ring in (1, 2):
        for rod in range(4):
            segment = f"rod_{ring}_{rod}"
            fin = mesh.joint(f"fin_{ring}_{rod}", segment, (0, -.78, 0), (0, 45, 180))
            mesh.piece(fin, ("rod_1_0", 15), (0, .35, 0), (.83, .92, .83), tip=.71)
            mesh.piece(fin, ("core", 1), (0, .98, 0), (.56, .74, .56), tip=.11, lit=True)
            mesh.piece(fin, ("core", 7), (0, .13, 0), (.91, .17, .91), lit=True)
    mesh.save("blaze")


if __name__ == "__main__":
    meshes = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
    for author in (phantom, bee, ghast, wither, blaze):
        author(Extension(meshes[author.__name__]))
