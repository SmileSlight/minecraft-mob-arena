"""Additional articulated armour and emissive UV channels for the six v10 batch 2 rigs.

The baked cube keeps its material's original UV dimensions. The eight corner
positions describe the new surface, including tapered tips and bevelled edges.
Neither the base atlas nor the other batches' meshes are regenerated.
"""
from __future__ import annotations

import json
import math
from pathlib import Path

from PIL import Image


ASSETS = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena"
MESHES = json.loads((ASSETS / "costume_meshes.json").read_text(encoding="utf-8"))
SIDES = (("right", -1), ("left", 1))
RESOLUTION = 8


def coords(vec):
    return [round(v, 4) for v in vec]


class Detail:
    def __init__(self, hero):
        self.hero = hero
        self.mesh = MESHES[hero]
        self.base = self.mesh["bones"]
        self.parts = {}
        size = tuple(self.mesh[key] * RESOLUTION for key in ("width", "height"))
        self.mask = Image.new("RGBA", size)

    def bone(self, name, parent, origin, rotation=(0, 0, 0)):
        if parent not in self.base and parent not in self.parts:
            raise KeyError(f"{self.hero}/{name}: no parent {parent}")
        if name in self.parts or name in self.base:
            raise ValueError(f"{self.hero}/{name}: duplicate bone")
        self.current = self.parts[name] = {
            "parent": parent, "offset": coords(origin), "rotation": coords(rotation),
            "boxes": [], "corners": {},
        }

    def plate(self, source, index, center, size, *, top=1, bottom=1, lean=(0, 0)):
        """Taper the upper/lower footprint and optionally offset the top in XZ."""
        u, v, _, _, _, w, h, d = self.base[source]["boxes"][index]
        x, y, z = center
        a, b, c = (n / 2 for n in size)
        points = []
        # Bit order matches ModelPart.Cube corner remapping in both rig paths.
        for i in range(8):
            sx, sy, sz = (1 if i & flag else -1 for flag in (4, 2, 1))
            taper = top if sy < 0 else bottom
            dx, dz = lean if sy < 0 else (0, 0)
            points.append(coords((x + sx*a*taper + dx, y + sy*b, z + sz*c*taper + dz)))
        boxes = self.current["boxes"]
        self.current["corners"][str(len(boxes))] = points
        boxes.append([u, v, *coords((x-w/2, y-h/2, z-d/2)), w, h, d])

    def glow(self, source, indices, color, strength, *, sides=False):
        """Rasterise selected fractional UV islands at pixel centres. Leave atlas gutters transparent."""
        rgb = bytes.fromhex(color)
        for idx in indices:
            u, v, _, _, _, w, h, d = self.base[source]["boxes"][idx]
            faces = [(u+d, v+d, w, h, 1.)]
            if sides:
                faces.extend(((u, v+d, d, h, .78), (u+d+w, v+d, d, h, .78),
                              (u+d*2+w, v+d, w, h, .75),
                              (u+d, v, w, d, .92), (u+d+w, v, w, d, .7)))
            for x, y, a, b, light in faces:
                for py in range(math.floor(y*RESOLUTION), math.ceil((y+b)*RESOLUTION)):
                    for px in range(math.floor(x*RESOLUTION), math.ceil((x+a)*RESOLUTION)):
                        dx = 2 * ((px+.5)/RESOLUTION - x) / a - 1
                        dy = 2 * ((py+.5)/RESOLUTION - y) / b - 1
                        if abs(dx) > 1 or abs(dy) > 1:
                            continue
                        falloff = 1 - .31 * (dx*dx + dy*dy)
                        gain = strength * light * falloff
                        alpha = round(255 * math.sqrt(gain))
                        if alpha > self.mask.getpixel((px, py))[3]:
                            self.mask.putpixel((px, py), (*[round(c*gain) for c in rgb], alpha))

    def save(self):
        patch = {"bones": self.parts}
        if "renderPasses" in self.mesh:
            passes = self.mesh["renderPasses"]
            opaque = next(p for p in passes if p["id"] == "opaque")["boxes"]
            for name, bone in self.parts.items():
                opaque[name] = list(range(len(bone["boxes"])))
            patch["renderPasses"] = passes
        folder = ASSETS / "costume_extensions"
        folder.mkdir(exist_ok=True)
        (folder / (self.hero + ".json")).write_text(
            json.dumps(patch, separators=(",", ":")) + "\n", encoding="utf-8")
        self.mask.save(ASSETS / "textures/entity/costume" / (self.hero + "_emissive.png"))
        print(self.hero, len(self.parts), "bones,", sum(len(b["boxes"]) for b in self.parts.values()), "cubes")


def piglin():
    gear = Detail("piglin")
    # Belt purse with a folded lip, a locking strap and loose gold along the rim.
    gear.bone("trade_purse", "body", (2.77, 9.21, -2.37), (-9, -8, -7))
    gear.plate("body", 3, (0, 1.02, -.33), (2.47, 2.08, 1.46), top=.82)
    gear.plate("body", 3, (0, 2.26, -.33), (2.47, .46, 1.46), bottom=.68)
    gear.plate("body", 3, (0, .08, -.43), (2.22, .47, 1.53), top=1.08)
    gear.plate("body", 9, (0, 1, -1.10), (.49, 1.96, .17), bottom=.84)
    gear.plate("left_arm", 16, (0, .94, -1.28), (.85, .77, .21), top=.85)
    gear.plate("left_arm", 19, (0, .94, -1.41), (.43, .43, .12), bottom=.82)
    for i, x in enumerate((-.67, .56, .02)):
        gear.bone(f"trade_coin_{i}", "trade_purse", (x, -.13, -.39-i*.14),
                  (5 + i*13, 0, (-27, 35, -12)[i]))
        gear.plate("left_arm", 16, (0, 0, 0), (.83, .56, .18))
        gear.plate("left_arm", 15, (0, -.36, 0), (.83, .21, .18), top=.52)
        gear.plate("left_arm", 19, (0, -.08, -.12), (.38, .43, .09))
    # Finials on the quiver keep the ranged silhouette readable from above.
    for i in range(3):
        gear.bone(f"bolt_nock_{i}", f"quiver_bolt_{i}", (0, 2.68, 0))
        gear.plate("pendant", 0, (0, 0, 0), (.51, .29, .51), top=.77)
    gear.glow("head", (8, 11), "FFCC61", .94, sides=True)
    gear.glow("pendant", (0,), "FFB930", .51, sides=True)
    gear.glow("left_arm", (14, 15, 17, 18), "FFB438", .34)
    gear.glow("left_arm", (19,), "FFE59C", .86, sides=True)
    gear.save()


def brute():
    gear = Detail("piglin_brute")
    # Overlapping gold-edged blades swept back along the axe-side pauldron.
    for i, z in enumerate((-1.61, 0, 1.61)):
        height = (1.44, 2.13, 2.6)[i]
        gear.bone(f"furnace_fin_{i}", "right_arm", (-2.42, -2.04, z), (-12, 8, -20))
        gear.plate("right_arm", 1, (0, -.32, 0), (2.57, .83, 1.31), top=.86)
        gear.plate("right_arm", 9, (0, -.77, 0), (2.4, .21, 1.23), top=.95)
        gear.plate("right_arm", 4, (0, -.8-height/2, 0), (1.22, height, 1.01),
                   top=.17, lean=(-.72, .42))
    # A two-part boar's head with curved metal tusks, inset into the front plate.
    gear.bone("forge_mask", "right_arm", (-.97, -.14, -2.75))
    gear.plate("right_arm", 1, (0, 0, -.19), (3.48, 2.74, .53), bottom=.66)
    gear.plate("right_arm", 9, (0, .33, -.51), (1.55, 1.43, .66), top=.71)
    for side, sign in SIDES:
        gear.bone("forge_tusk_" + side, "forge_mask", (sign, .88, -.64), (2, 0, 16*sign))
        gear.plate("right_arm", 4, (0, -.47, 0), (.55, 1.26, .43), top=.18, lean=(.22*sign, -.32))
        gear.plate("body", 8, (-.35*sign, -1.48, -.03), (.74, .3, .19), top=.83)
    gear.glow("head", (8, 11), "FF7738", 1., sides=True)
    gear.glow("body", range(8, 16), "FF6D23", .62, sides=True)
    gear.glow("body", (16, 17), "FFE07B", .92, sides=True)
    gear.glow("nose_ring_1", (0,), "FFAF3E", .31, sides=True)
    gear.save()


def golem():
    gear = Detail("iron_golem")
    # Protective leaf-shaped plates and fresh growth emerging from the seams.
    for side, sign in SIDES:
        arm = side + "_arm"
        gear.bone("bastion_" + side, arm, (sign * 2.84, -.24, .08), (0, 0, sign*9))
        gear.plate(arm, 5, (0, 0, 0), (1.39, 4.12, 4.73), bottom=.67)
        gear.plate(arm, 6, (0, -2.11, 0), (1.59, .43, 5.02), top=.86)
        gear.plate(arm, 7, (0, .91, 0), (1.37, .41, 3.99), bottom=.95)
        for i in range(3):
            gear.bone(f"ivy_{side}_{i}", "bastion_" + side,
                      (sign*.64, -1.62+.72*i, -.8+.54*i), (42-i*36, -sign*90, sign*16))
            gear.plate("golem_leaf_front_0_0", 0, (0, 0, -.12), (1.18, .72, .27), top=.45)
            gear.plate("golem_leaf_front_0_0", 0, (0, .65, -.12), (1.18, .61, .27), bottom=.12)
            gear.plate("golem_leaf_front_0_0", 1, (0, .23, -.26), (.14, 1.08, .11), bottom=.3)
    for i in (0, 1, 2):
        gear.bone(f"poppy_sepal_{i}", "poppy", (0, 0, .03), (0, 0, 37+120*i))
        gear.plate("golem_leaf_front_0_0", 0, (0, -1.02, 0), (.77, 1.24, .24), top=.06)
    gear.glow("head", (5, 9), "D83820", .74, sides=True)
    gear.glow("head", (6, 10), "FFBB57", 1., sides=True)
    gear.glow("poppy", (0,), "FFB547", .82, sides=True)
    gear.glow("poppy", range(1, 7), "E53929", .42, sides=True)
    for side, _ in SIDES:
        gear.glow(side + "_arm", (10, 12, 14), "82D776", .57, sides=True)
    gear.glow("golem_leaf_front_0_0", (1,), "8ED96A", .42, sides=True)
    gear.save()


def mutant():
    gear = Detail("mutant_zombie")
    # Staggered vertebrae protect the neck and frame the shoulders. Bind claws
    # to the existing finger pivots, so they follow the wrist during slams.
    for side, sign in SIDES:
        for i in range(3):
            gear.bone(f"osteophyte_{side}_{i}", side+"_arm",
                      (sign*(1.1+i*.74), -.74, -.91+i*1.02), (-14, 0, sign*(12+i*7)))
            height = (2.51, 1.91, 1.62)[i]
            gear.plate("scale_right_0", 0, (0, -.51, 0), (1.66, 1.27, 1.67), top=.7)
            gear.plate("scale_right_0", 1, (0, -.92-height/2, 0), (1.16, height, 1.24),
                       top=.15, lean=(sign*.17, .49))
            gear.plate("scale_right_0", 2, (0, -.63, -.66), (.92, .29, .27), top=.7)
        for i in range(4):
            finger = f"mutant_finger_{side}_{i}"
            length = gear.base[finger]["boxes"][0][6]
            gear.bone(f"ossified_nail_{side}_{i}", finger, (0, length-.24, 0))
            gear.plate(finger, 1, (0, .47, 0), (.86, 1.2, .89), bottom=.16, lean=(0, .29))
        gear.glow(side+"_arm", (6,), "9AE447", .63, sides=True)
        gear.glow(side+"_arm", (7,), "A5D84B", .43)
        gear.glow("scale_"+side+"_0", (2,), "87BE43", .38, sides=True)
    gear.glow("head", (4, 7), "BEF853", 1., sides=True)
    gear.glow("head", (19, 20), "A6D352", .32)
    gear.save()


def warden():
    gear = Detail("warden")
    # The rib cage opens around the resonator during sonic. These prongs are
    # carried by the rotating seal so its charge remains visible edge-on.
    for i in range(6):
        gear.bone(f"resonator_{i}", "insignia", (0, 0, 0), (0, 0, 30 + 60*i))
        gear.plate("insignia", 0, (0, -1.83, -.32), (.59, 1.34, .64),
                   top=.15, lean=(.42, -.23))
        gear.plate("insignia", 1, (.08, -1.84, -.76), (.25, 1.02, .22),
                   top=.18, lean=(.34, -.16))
    for side, sign in SIDES:
        arm = side + "_arm"
        for i in range(3):
            gear.bone(f"sculk_shelf_{side}_{i}", arm, (sign*1.75, .24+i*1.06, .1),
                      (-7, 0, 27*sign))
            gear.plate(arm, 1, (0, -.42, 0), (2.47, 1.43, 4.89-.47*i), top=.6, lean=(sign*.73, .48))
            gear.plate(arm, 3, (sign*.72, -1.17, .47), (1.51, .24, 3.05-.31*i), top=.72)
        gear.glow("horn_tip_"+side, (0,), "81FFE3", .95, sides=True)
        gear.glow("feeler_"+side+"_4", (0,), "2DCBBE", .57, sides=True)
        gear.glow(arm, (14,), "74EADF", .68, sides=True)
        gear.glow(arm, (3, 6, 9), "26CBC9", .37, sides=True)
    gear.glow("insignia", range(1, 13), "2EECD4", .71, sides=True)
    gear.glow("insignia", (13,), "BFFFE6", 1., sides=True)
    gear.save()


def ravager():
    gear = Detail("ravager")
    # Iron-capped yoke and horn collars are fixed to the head, independent
    # of saddle pitch and banner flutter during a charge.
    gear.bone("ram_boss", "head", (0, -2.15, -5.82), (-10, 0, 0))
    gear.plate("saddle", 10, (0, 0, -.47), (4.46, 4.19, 1.41), bottom=.57)
    gear.plate("saddle", 11, (0, -.18, -1.26), (2.16, 3.02, .84), bottom=.41)
    gear.plate("head", 8, (0, -.24, -1.76), (.49, 2.1, .27), bottom=.36)
    for side, sign in SIDES:
        gear.bone("yoke_" + side, "ram_boss", (sign*1.12, -1.39, .67), (0, -sign*14, -sign*14))
        gear.plate("saddle", 10, (2.6*sign, 0, 0), (5.86, .82, 1.54), top=.89)
        gear.bone("horn_collar_" + side, "horn_ivory_"+side+"_1", (0, .86, 0))
        gear.plate("saddle", 11, (0, -.43, 0), (3.05, .51, 3.09), top=.86)
        gear.plate("saddle", 10, (0, .09, 0), (2.91, .55, 2.97))
        gear.plate("saddle", 11, (0, .59, 0), (3.06, .45, 3.09), bottom=.86)
        gear.bone("saddle_brace_" + side, "saddle", (sign*4.8, -1.28, .1), (0, 0, sign*13))
        gear.plate("saddle", 11, (0, -.44, 0), (1.25, 1.24, 12.07), top=.74)
        for j in range(-2, 3):
            gear.plate("brow_right", 2, (0, -1.16, j*2.38), (.73, .4, .73), top=.64)
        gear.glow("banner_sigil_"+side+"_0", (0,), "B74027", .29, sides=True)
    gear.glow("head", (6, 8, 10, 12), "FF5328", .91, sides=True)
    gear.glow("brow_right", (2, 3, 4), "FFAC50", .38, sides=True)
    gear.glow("brow_left", (2, 3, 4), "FFAC50", .38, sides=True)
    gear.save()


if __name__ == "__main__":
    piglin()
    brute()
    golem()
    mutant()
    warden()
    ravager()
