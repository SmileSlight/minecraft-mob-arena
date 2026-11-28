"""Textured convex sections carried by the costume's regular animated bones."""
import math


def facet(mesh, bone, material, corners):
    """Warp a native UV cuboid. Corner index = xSide*4 + ySide*2 + zSide."""
    if len(corners) != 8 or any(len(p) != 3 or not all(map(math.isfinite, p)) for p in corners):
        raise ValueError(f"Invalid corners on {bone}")
    corners = [tuple(round(n, 4) for n in p) for p in corners]
    lower = tuple(min(p[i] for p in corners) for i in range(3))
    size = tuple(max(p[i] for p in corners) - lower[i] for i in range(3))
    index = len(mesh.bones[bone]["boxes"])
    mesh.add(bone, material, *lower, *size)
    mesh.bones[bone].setdefault("corners", {})[str(index)] = corners


def _unit(v):
    length = math.hypot(*v)
    if length < 1e-6:
        raise ValueError("Coincident loft sections")
    return tuple(n / length for n in v)


def loft(mesh, bone, material, sections, beveled=True):
    """Join (x, y, z, halfWidth, halfHeight) sections along a curved axis.

    Horizontal paths keep widths transverse to the path. Vertical paths keep
    widths along X. Neighbouring segments reuse the exact shared ring.
    """
    cuts = ((-1, .43), (-.57, 1), (.57, 1), (1, .43)) if beveled else ((-1, 1), (1, 1))
    previous = None
    for i, (x, y, z, width, height) in enumerate(sections):
        a = sections[max(0, i - 1)]
        b = sections[min(len(sections) - 1, i + 1)]
        along = _unit(tuple(b[j] - a[j] for j in range(3)))
        # Parallel transport the width across sharp bends and horn tips.
        guide = lateral if previous is not None else ((1, 0, 0) if abs(along[0]) < .92 else (0, 0, 1))
        dot = sum(guide[j] * along[j] for j in range(3))
        lateral = _unit(tuple(guide[j] - along[j] * dot for j in range(3)))
        up = (along[1]*lateral[2] - along[2]*lateral[1],
              along[2]*lateral[0] - along[0]*lateral[2],
              along[0]*lateral[1] - along[1]*lateral[0])
        center = (x, y, z)
        ring = [[tuple(center[j] + u*width*lateral[j] + sign*v*height*up[j] for j in range(3))
                 for sign in (-1, 1)] for u, v in cuts]
        if previous is not None:
            for band in range(len(cuts) - 1):
                face_material = material if isinstance(material, str) else material[i - 1]
                facet(mesh, bone, face_material, [plane[band + side][edge]
                      for side in (0, 1) for edge in (0, 1) for plane in (previous, ring)])
        previous = ring
