"""Chased bronze corner clasps on the crown and foot of the basalt spring."""

import math

from dragon_facets import facet


# Cross-sections run from one edge of a folded bronze leaf across its ridge to the other.
# The near-black reverse face is visible where a prong bends over the capstone.
def _leaf(mesh, bone, point, rows, edge):
    cuts = ((-1, 0), (-.09, 1), (.03, .98), (1, 0)) if edge else ((-1, 0), (-.09, 1), (1, 0))
    previous = None
    for row_id, (x, y, outward, half_width, depth) in enumerate(rows):
        ring = [(point(x + u*half_width, y, outward + relief*depth),
                 point(x + u*half_width, y, outward - .19))
                for u, relief in cuts]
        if previous:
            # Gold is restricted to one sharp arris. Alternate shadow at the
            # bends so adjacent fold planes separate even under flat light.
            left = 'GILT_SHADE' if row_id%2 else 'TRIM'
            right = 'TRIM' if row_id%2 else 'DARK'
            materials = (left, 'GILT_EDGE' if row_id <= 2 else 'GILT_SHADE', right) if edge else (left, right)
            for i, material in enumerate(materials):
                facet(mesh, bone, material, [ring_at[i+side][z] for side in (0, 1)
                                             for ring_at in (previous, ring) for z in (0, 1)])
        previous = ring


def gilt(mesh, bone, tier, radius, height):
    """Four fitted clasps on each end course; row Y coordinates span one stone course."""
    if tier not in (0, 4):
        return
    if tier == 4:
        # The two fork tines lie across the top, turn over the lip, and meet
        # in a small front-facing keel pointed toward the molten seam below.
        leaves = (
            (((-1.33,-.555,-.89,.06,.06),(-.92,-.534,-.28,.40,.16),
              (-.65,-.445,.16,.50,.36),(-.25,-.17,.40,.36,.31),(.04,.04,.36,.09,.12)), True),
            (((1.57,-.55,-1.04,.045,.07),(1.21,-.525,-.38,.42,.17),
              (.96,-.40,.21,.62,.37),(.39,-.16,.46,.48,.24),(.17,.07,.37,.06,.11)), False),
            (((.10,-.40,.28,.08,.11),(.03,-.19,.47,.58,.42),
              (.12,.065,.53,.76,.36),(-.12,.30,.38,.39,.25),(-.36,.49,.16,.04,.07)), True),
        )
    else:
        # Four overlapping flakes grow from one low root. Their open notches
        # expose the basalt between them rather than reading as one gold cone.
        leaves = (
            (((-.62,-.46,.06,.04,.06),(-.39,-.34,.22,.42,.33),
              (.07,-.08,.39,.70,.45),(.24,.17,.43,.43,.29),(.18,.39,.24,.07,.09)), True),
            (((-1.87,-.14,.01,.045,.05),(-1.32,-.045,.20,.46,.25),
              (-1.08,.15,.36,.70,.31),(-.27,.35,.44,.54,.26),(.01,.46,.20,.10,.09)), False),
            (((1.85,-.26,-.09,.05,.07),(1.41,-.16,.14,.34,.26),
              (1.07,.06,.34,.55,.36),(.55,.19,.44,.39,.23),(.17,.37,.37,.09,.12)), True),
            (((-1.47,.23,.17,.04,.08),(-1.04,.31,.34,.42,.24),
              (-.38,.43,.36,.57,.18),(.16,.49,.14,.09,.08)), False),
        )
    for quarter in range(4):
        angle = math.tau*(quarter+.5)/4
        nx, nz = math.sin(angle), -math.cos(angle)
        cx, cz = math.copysign(radius*.851, nx), math.copysign(radius*.851, nz)

        def point(t, y, outward):
            # Wrap the tips against the octagonal corners. The recessed ends
            # on the cap and foot follow the stone chamfer.
            outward -= .12*t*t + .38*max(0, abs(y)-.28)
            return (cx - nz*t + nx*outward, y*height, cz + nx*t + nz*outward)

        for rows, edge in leaves:
            _leaf(mesh, bone, point, rows, edge)
