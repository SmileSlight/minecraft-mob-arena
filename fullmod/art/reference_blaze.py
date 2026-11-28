"""The horned obsidian fire spirit from the eight-hero reference board."""
import math

from costume_shapes import Shape
from dragon_facets import facet, loft


PALETTE = ("302822", "342d28", "827260", "f3aa30", "494341", "fff4a5", "171615", "534b41")
MATERIALS = {
    "CINDER": "252422", "BASALT": "37322e", "SHEAR": "4c443c", "BURNT": "171616",
    "BRASS": "996327", "HONEY": "e29827", "GILT": "ffcd56", "MELT": "fff4a1",
}
PALETTES = {"blaze": PALETTE}
EXTRA_MATERIALS = {"blaze": MATERIALS}
EMISSIVE_BONES = {"blaze": ("core", "face_fire", "crown_fire")}
FLAT_MATERIALS = {"blaze": ("BRASS", "HONEY", "GILT", "MELT")}


def _radial(mesh, bone, rings, colors, count=8):
    """Ring sectors taper to actual points; each radial plane meets its neighbour."""
    for k, (first, second) in enumerate(zip(rings, rings[1:])):
        for i in range(count):
            a = math.tau*i/count - math.pi / 2
            b = a + math.tau/count
            corners = []
            for radius in (0, 1):
                for x, y, z, rx, rz, phase in (first, second):
                    for angle in (a, b):
                        corners.append((x + radius * rx * math.cos(angle + phase),
                                        y, z + radius * rz * math.sin(angle + phase)))
            facet(mesh, bone, colors[(i + k*3) % len(colors)], corners)


def _tile(mesh, bone, material, points, depth):
    """A slightly extruded triangle of the mask, ordered from the front camera."""
    a, b, c = points
    # Native winding across X and Y, with Z toward the back of the skull.
    if (b[0] - a[0])*(c[1] - a[1]) < (b[1] - a[1])*(c[0] - a[0]):
        b, c = c, b
    corners = [(x, y, z + layer) for column in ((a, c), (b, c))
               for x, y, z in column for layer in (0, depth)]
    facet(mesh, bone, material, corners)


def _blade(mesh, bone, palette, sections):
    loft(mesh, bone, palette, sections)


def _skull(mesh, head):
    # Taper the chin into one point below the mouth; an elevated rear crown
    # surrounds the fire exposed on the forehead. The front is deliberately
    # recessed, leaving room for the projecting eyes, jaws and beak.
    _radial(mesh, head, [(0, -3.65, .55, .55, .72, 0),
                          (0, -1.95, .43, 3.0, 2.5, .14),
                          (0, .27, .22, 3.85, 2.75, 0),
                          (0, 2.55, .33, 3.05, 2.48, -.1),
                          (0, 4.6, .58, 1.87, 1.57, 0),
                          (0, 6.2, .9, .08, .06, 0)],
            ("CINDER", "BASALT", "SHEAR", "BASALT", "BURNT", "BASALT"))
    fire = mesh.bone("face_fire", head)
    crown = mesh.bone("crown_fire", head)
    _radial(mesh, crown, [(0, -4.64, .05, .03, .03, 0),
                          (0, -3.12, -.9, 1.45, .95, .14),
                          (0, -2.05, -1.22, 1.58, 1.14, -.12),
                          (0, -.12, -2.52, .05, .07, 0)],
            ("BRASS", "HONEY", "GILT", "HONEY", "MELT", "GILT"), 6)
    for sign in (-1, 1):
        def sym(point):
            return (sign*point[0], *point[1:])

        def plate(node, mat, *points, depth=.40):
            _tile(mesh, node, mat, [sym(point) for point in points], depth)

        def ridge(materials, route):
            _blade(mesh, head, materials, [sym(point) for point in route])

        # The horn flares over the temple and bends in toward its amber tip.
        ridge(("CINDER", "SHEAR", "BASALT", "BRASS", "GILT"),
              [(2.65, -.75, .1, 1.06, .95), (3.69, -1.95, .32, 1.0, 1.08),
               (4.38, -3.65, .82, .86, .95), (4.32, -4.98, 1.18, .65, .67),
               (3.91, -6.23, 1.72, .39, .44), (3.58, -7.53, 2.15, .03, .035)])
        # Dark swept cheek vanes and the rear crest reproduce the silhouette
        # in the side / rear views; they do not project through the eye.
        ridge(("CINDER", "BASALT"), [(2.56, 1.53, -.50, .85, 1.02),
              (3.92, .55, -.28, .56, .81), (4.93, -.77, .05, .04, .06)])
        ridge(("CINDER", "SHEAR"), [(2.23, 2.84, .10, .67, .73),
              (3.24, 2.31, .40, .53, .65), (4.23, 1.26, .85, .04, .05)])
        ridge(("BASALT", "SHEAR"), [(1.84, -.9, 1.85, .73, .84),
              (2.06, -2.59, 1.95, .60, .69), (1.87, -4.28, 1.83, .04, .05)])
        # Narrow amber seams snake between the black plates on the reverse;
        # individual surfaces remain readable when the mask turns away.
        ridge(("BRASS", "HONEY", "BRASS", "HONEY"),
              [(1.44, -3.06, 1.99, .05, .06), (1.78, -1.44, 2.47, .10, .08),
               (1.03, -.73, 2.90, .09, .08), (1.38, .51, 2.76, .065, .065),
               (1.75, .95, 2.53, .032, .032)])
        ridge(("CINDER", "SHEAR"), [(2.50, 1.65, 1.97, .52, .66),
              (2.25, .03, 2.42, .42, .48), (1.69, -1.72, 2.57, .04, .04)])
        # White-gold eye slanted up at the outside, with a cutting dark
        # eyebrow. The inner tip almost meets the top of the beak.
        inside, high, low = (.54, .72, -3.19), (2.95, -.72, -2.62), (2.23, .78, -2.92)
        plate(fire, "GILT", inside, high, low, depth=.25)
        plate(fire, "MELT", (.94, .55, -3.22), (2.74, -.53, -2.66),
              (2.13, .54, -3.03), depth=.12)
        plate(head, "BASALT", (.06, .81, -3.54), (3.65, -2.04, -2.28),
              (2.85, -.55, -2.76))
        plate(head, "SHEAR", (.06, .81, -3.54), (1.37, -1.36, -2.94),
              (3.65, -2.04, -2.28))
        plate(head, "CINDER", (1.84, 1.30, -3.01), (4.56, -.57, -1.48),
              (3.05, 1.75, -2.04))
        # Each side of the mouth includes a complete lightning notch. Its
        # lower zigzag remains visible between the projecting cheek plates.
        upper = [(0, 1.99, -3.29), (.51, 2.39, -3.26), (1.18, 1.40, -3.20),
                 (1.53, 2.24, -3.05), (2.48, 1.45, -2.83)]
        lower = [(0, 2.93, -3.29), (.54, 3.58, -3.23), (1.10, 2.52, -3.15),
                 (1.52, 3.12, -3.03), (2.48, 1.54, -2.83)]
        for i in range(4):
            plate(fire, "GILT", upper[i], upper[i+1], lower[i], depth=.19)
            plate(fire, "MELT" if i == 1 else "HONEY",
                  lower[i], upper[i+1], lower[i+1], depth=.19)
        plate(head, "SHEAR", (.06, 6.02, -2.12), (2.75, 2.81, -2.16), (1.36, 3.29, -2.94))
        plate(head, "BASALT", (0, 6.31, -2.11), (.03, 3.20, -3.20), (1.36, 3.29, -2.94))
    _blade(mesh, head, ("SHEAR", "BASALT"), [(0, -1.10, -2.39, .46, .51),
           (0, .78, -3.20, .63, .57), (0, 1.89, -3.28, .06, .075)])
    for x, tall in ((-1.30, 1.34), (.73, 1.29)):
        _blade(mesh, head, "BASALT", [(x, -2.1, 2.13, .65, .69),
               (x*1.11, -2.82, 1.93, .51, .52), (x*.82, -3.04-tall, 1.7, .02, .035)])


def _spiral(mesh, node):
    # Three broken lengths of one tapering basalt helix. Its front-facing
    # lengths sit above/below the jewel, so the crystal has a clear window.
    for start, end, intervals in ((0, .29, 6), (.325, .68, 9), (.714, 1, 7)):
        previous = None
        for i in range(intervals+1):
            t = start + (end-start) * i / intervals
            a = .84 + (t - .46) * 10.8
            radius = .36 + 4.62 * math.sin(math.pi*t)**.80
            y = 6.58 + 18.8*t
            edge = min(1, .10 + .80*min(i, intervals-i))
            half = (.36+.73*math.sin(math.pi*t))*edge
            width = (.39+.67*math.sin(math.pi*t))*edge
            ring = [[(math.cos(a)*(radius+dr), y+dy, math.sin(a)*(radius+dr))
                     for dy in (-thick+tilt, thick+tilt)]
                    for dr, thick, tilt in ((-width, half*.24, half*.48), (0, half, 0),
                                             (width, half*.21, -half*.45))]
            if previous:
                for band in (0,1):
                    material = ("BASALT", "SHEAR", "CINDER", "BASALT")[(i + band) % 4]
                    facet(mesh, node, material, [plane[band+side][j] for side in (0,1)
                                                 for j in (0,1) for plane in (previous,ring)])
            previous = ring


def _shard(mesh, node, length, width, lean):
    _radial(mesh, node,
            [(lean*.70, -length*.54, .10, .025, .035, 0),
             (lean*.18, -length*.12, -.12, width*.90, width*.67, .18),
             (0, length*.15, -.05, width*.82, width*.66, -.11),
             (-lean*.52, length*.52, .18, .035, .045, 0)],
            ("BRASS", "GILT", "HONEY", "BRASS", "HONEY", "GILT"), 5)
    # A dark sliver on the back half ties the loose hot splinters to the mask.
    _blade(mesh, node, "BASALT", [(lean*.16 + width*.48, -length*.09, .22,
           width*.28, width*.22), (-lean*.28 + width*.27, length*.32, .22,
           width*.22, width*.15), (-lean*.51, length*.52, .18, .035, .04)])


def model(style="blaze"):
    if style != "blaze":
        raise KeyError(style)
    mesh = Shape(uv_bounds=(152, 128))
    body = mesh.bone("body")
    head = mesh.bone("head", body, (0, .32, 0))
    _skull(mesh, head)
    core = mesh.bone("core", body, (0, 15.23, -.42))
    _radial(mesh, core, [(.17, -3.94, .19, .045, .045, 0),
                         (0, -.53, 0, 1.58, 1.29, .02),
                         (.06, .67, -.09, 1.48, 1.20, .42),
                         (-.08, 3.91, .07, .035, .035, .12)],
            ("MELT", "GILT", "HONEY", "GILT", "MELT", "BRASS"), 6)
    # The regular heat-dependent orbit clock also turns the floating helix
    # about the body axis. Its anchor stays centred throughout all skill poses.
    helix = mesh.bone("rod_0_0", body)
    _spiral(mesh, helix)
    for ring, (radius, y, phase) in enumerate(((6.08, 9.4, .32), (6.48, 15.25, 1.11),
                                             (4.55, 20.84, .48))):
        for i in range(4):
            if (ring, i) == (0,0):
                continue
            a = phase + math.pi*.5*i
            size = (1.06, .43, .82, 1.17)[(i+ring)%4]
            joint = mesh.bone(f"rod_{ring}_{i}", body,
                              (math.cos(a)*radius, y+math.sin(a*1.3)*.86, math.sin(a)*radius),
                              (math.degrees(math.sin(a)*.41), -math.degrees(a), -24))
            _shard(mesh, joint, 4.94*size, .81*size, 1.34*size)
    return mesh.bones
