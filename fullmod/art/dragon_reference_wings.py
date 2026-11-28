"""Articulated bat wings for the reference dragon. Author coordinates are unscaled."""

import math

from dragon_facets import facet, loft


SHOULDER = (0, 0, 0)
ELBOW = (8.1, -4.7, -5.8)
WRIST = (13.7, -4.0, 2.5)
ARM = (SHOULDER, (3.0, -2.2, -1.3), (6.2, -4.6, -5.9), ELBOW)
FOREARM = (ELBOW, (9.7, -5.4, -6.2), (11.8, -5.4, -2.0), WRIST)

# The last edge lines up with the hinged forearm seam. The remaining four
# curves are the wing's metacarpals, each rising into a hooked terminal tip.
FINGERS = (
    (WRIST, (20.4, -4.1, 1.3), (28.1, -6.4, 4.7), (31.5, -7.3, 9.0)),
    (WRIST, (17.8, -3.9, 5.2), (27.6, -3.6, 12.7), (30.0, -6.2, 18.5)),
    (WRIST, (16.6, -3.4, 7.4), (24.6, -.4, 16.5), (26.0, -3.9, 23.6)),
    (WRIST, (14.5, -3.1, 10.4), (18.7, .8, 18.8), (19.4, -2.4, 25.0)),
    (WRIST, (13.7, -4.0, 8.8), (13.7, -4.0, 15.1), (13.7, -4.0, 21.4)),
)


def _mix(a, b, amount):
    return tuple((1 - amount)*x + amount*y for x, y in zip(a, b))


def _bezier(points, t):
    a, b, c, d = points
    return _mix(_mix(_mix(a, b, t), _mix(b, c, t), t),
                _mix(_mix(b, c, t), _mix(c, d, t), t), t)


def add_wing(mesh, side, sign, grounded):
    """A shared set of hinge bones carries spars, web and finger phalanges."""
    def form(point):
        x, y, z = point
        if grounded:
            # Fold alongside the trunk, gathering the fan into a long pleat.
            x, y, z = .33*x, .52*y - .19*x + .36*z, .37*x + .73*z
        return (sign*x, y, z)

    def local(point, origin):
        return tuple(a - b for a, b in zip(form(point), form(origin)))

    root = mesh.bone("wing_" + side, "body", (sign*4.76, 5.65, -4.185))
    elbow = mesh.bone("wing_elbow_" + side, root, local(ELBOW, SHOULDER))
    wrist = mesh.bone("wing_wrist_" + side, elbow, local(WRIST, ELBOW))
    hand = mesh.bone("wingtip_" + side, wrist)

    def sail(bone, origin, vertices, material):
        # Adjacent patches have the same vertices along each sewn edge. The
        # extra depth gives the leathery membrane a visible edge from below.
        a, b, c, d = (local(point, origin) for point in vertices)
        # XZ order varies between the mirrored wing and the radial fan.
        if (c[0]-a[0])*(b[2]-a[2]) - (c[2]-a[2])*(b[0]-a[0]) < 0:
            a, b, c, d = c, d, a, b
        # The native top and bottom faces use opposite triangulation
        # diagonals. For a cambered patch this could bring the underside
        # through the lit top. Each closed triangular prism has planar caps.
        for edges in (((a, b), (a, d)), ((a, d), (c, d))):
            corners = [(p[0], p[1] + h, p[2])
                       for edge in edges for h in (-.047, .047) for p in edge]
            facet(mesh, bone, material, corners)

    def surface(bone, origin, point, radial, chord):
        for lo, hi in zip(radial, radial[1:]):
            for near, far in zip(chord, chord[1:]):
                material = "DRAGON_MEMBRANE_EDGE" if near == 0 and lo >= .84 else "DRAGON_MEMBRANE"
                sail(bone, origin, (point(lo, near), point(lo, far),
                                    point(hi, near), point(hi, far)), material)

    def spar(bone, origin, curve, samples, width, height, material):
        rows = []
        for t, scale in samples:
            p = local(_bezier(curve, t), origin)
            rows.append((*p, width*scale, height*scale))
        loft(mesh, bone, material, rows)

    # The inner flight skin disappears under the overlapping shoulder scales.
    # This overlap holds when the arm rolls and the narrow waist breathes.
    sail(root, SHOULDER, ((-1.55, .68, .9), (-1.85, 1.15, 9.1),
                         SHOULDER, (0, 0, 9.8)), "DRAGON_MEMBRANE")
    for bone, front, back_a, back_b, thickness in (
            (root, ARM, (0, 0, 9.8), (8.1, -4.7, 13.0), 1.14),
            (elbow, FOREARM, (8.1, -4.7, 13.0), FINGERS[-1][-1], .78)):
        def inner(u, v):
            front_edge = _bezier(front, u)
            rear = _mix(back_a, back_b, u)
            bow = math.sin(math.pi*u)
            point = _mix(front_edge, (rear[0], rear[1] + 1.75*bow, rear[2] - 1.2*bow), v)
            return (point[0], point[1] + .9*bow*math.sin(math.pi*v), point[2])

        surface(bone, front[0], inner, (0, .33, .67, 1), (0, .32, .68, 1))
        spar(bone, front[0], front, ((0, 1), (.35, .92), (.7, .77), (1, .81)),
             thickness, thickness*.85, "DRAGON_SCUTE")
        # A tapering tendon runs from the shoulder/elbow across the propatagium.
        # Sample the membrane itself so the vein remains seated on its camber.
        vein = []
        for t, s in ((0, .40), (.28, .30), (.53, .20), (.76, .13), (.94, .05)):
            x, y, z = inner(.11 + .66*t, t)
            vein.append((*local((x, y-.15, z), front[0]), s, .54*s))
        loft(mesh, bone, "DRAGON_RIDGE", vein, beveled=False)

    for index in range(len(FINGERS)-1):
        left, right = FINGERS[index:index+2]
        notch = (.26, .30, .29, .19)[index]

        def fan(t, v):
            # A concave trailing edge is cut between consecutive fingertips;
            # forward panels stay taut and the tip of each finger stays free.
            mt = t*(1 - notch * t**2.3 * math.sin(math.pi*v))
            point = _mix(_bezier(left, mt), _bezier(right, mt), v)
            camber = .72 * math.sin(math.pi*v) * math.sin(math.pi*t)
            return (point[0], point[1] + camber, point[2])

        surface(hand, WRIST, fan, (.025, .31, .61, .84, 1), (0, .26, .55, .79, 1))
        diameter = (.64, .48, .36, .27)[index]
        spar(hand, WRIST, left, ((0, 1.18), (.31, .90), (.61, .75), (.84, .48), (1, .09)),
             diameter, diameter*.88, "DRAGON_SCUTE")
        # Directional highlights run along only the leading finger and thumb.
        if index == 0:
            rim = tuple((x, y - diameter*.67, z) for x, y, z in left)
            spar(hand, WRIST, rim, ((.12, .72), (.43, 1), (.75, .59), (.96, .17)),
                 .22, .10, "DRAGON_RIDGE")

    thumb = (WRIST, (14.5, -5.0, 2.0), (14.65, -6.0, .9), (14.3, -6.1, -.5))
    spar(wrist, WRIST, thumb, ((0, 1), (.35, .72), (.65, .50), (1, .07)),
         .56, .54, "DRAGON_HORN")
