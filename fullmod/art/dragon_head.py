"""Sculpted Ender Dragon skull, jaw and segmented crown on animated native bones."""
from dragon_facets import loft


def _paired(mesh, bone, material, side, path, beveled=True):
    loft(mesh, bone, material, [(side*x, y, z, w, h) for x,y,z,w,h in path], beveled)


def _teeth(mesh, bone, side, row, upper):
    for x,y,z,length in row:
        along = 1 if upper else -1
        root = .20 if length > .9 else .14
        _paired(mesh, bone, "DRAGON_ENAMEL", side, [
            (x, y, z, root, root*1.35),
            (x-.05, y+along*length*.53, z+.08, root*.68, root*.80),
            (x-.12, y+along*length, z+.24, .025, .032)], False)


def _fill_cheeks(mesh, head, jaw):
    """Add mass across the temples and jaw hinge, tapering into the neck and snout."""
    def fade(value):
        t = min(1, max(0, value))
        return t*t*(3-2*t)

    for name in (head, jaw, "eye_glow_left", "eye_glow_right"):
        bone = mesh.bones[name]
        lower = name == jaw
        for key, corners in bone["corners"].items():
            fitted = []
            for x, y, z in corners:
                skull_z = z + (bone["offset"][2] if lower else 0)
                fullness = fade((skull_z + 10.6)/7.3) * fade((4.1 - skull_z)/2.4)
                if not lower:
                    # The horn roots follow the broader temples; their free tips keep their sweep.
                    fullness *= fade((y + 4.5)/1.8)
                x *= 1 + (.10 if lower else .14)*fullness
                bite_plane = -.08 if lower else .28
                y += (y - bite_plane)*(.10 if lower else .13)*fullness
                fitted.append((round(x, 4), round(y, 4), z))
            # Native cuboid envelopes allocate the UVs and bound the deformed surface.
            origin = tuple(min(p[i] for p in fitted) for i in range(3))
            size = tuple(max(p[i] for p in fitted) - origin[i] for i in range(3))
            index = int(key)
            bone["boxes"][index] = (bone["boxes"][index][0], *origin, *size)
            bone["corners"][key] = fitted


def build_dragon_head(mesh, head, grounded):
    # Broad temporal vault, pinched nasal bridge and narrow upturned nose.
    # The faceted profile is continuous along the whole skull.
    loft(mesh, head, "DRAGON_SKULL", [
        (0,-.62,-12.7,.58,.44), (0,-.65,-12.1,1.1,.63),
        (0,-.47,-10.7,1.40,.77), (0,-.48,-8.1,1.47,.84),
        (0,-.52,-6.0,1.72,1.02), (0,-.61,-4.6,2.04,1.35),
        (0,-.66,-3.0,2.69,1.85), (0,-.62,-1.15,2.91,1.97),
        (0,-.47,.72,2.72,1.75), (0,-.39,2.30,2.18,1.46),
        (0,-.34,3.40,1.58,1.13)])
    # Central carina and three overlapping arrowhead plates run with the snout.
    for z, y, width, height, length in ((-12.2,-1.16,.40,.28,3.15),
                (-9.65,-1.24,.59,.35,3.58),(-6.9,-1.61,.81,.43,3.7),
                (-4.4,-2.13,1.04,.54,3.7),(-1.85,-2.42,.92,.51,3.66)):
        loft(mesh, head, "DRAGON_RIDGE", [
            (0,y,z,.08,.07), (0,y-.18,z+length*.55,width,height),
            (0,y-.21,z+length,width*.5,height*.38)])

    jaw = mesh.bone("jaw", head, (0,.81,.76), (6 if grounded else 9,0,0))
    loft(mesh, jaw, "DRAGON_SKULL", [
        (0,.14,-12.8,.50,.25),(0,.30,-12.15,.98,.36),
        (0,.56,-10.5,1.24,.48),(0,.59,-7.95,1.32,.52),
        (0,.62,-5.65,1.52,.62),(0,.60,-3.80,1.68,.76),
        (0,.44,-1.9,1.96,.84),(0,.15,.30,2.10,.68),
        (0,-.14,1.38,1.62,.48)])
    loft(mesh, jaw, "DRAGON_GUM", [
        (0,-.06,-12.50,.34,.14),(0,-.05,-10.90,.85,.20),
        (0,-.02,-7.4,1.06,.23),(0,-.12,-4.8,1.27,.24),
        (0,-.26,-2.2,1.46,.26),(0,-.26,.20,1.26,.24)])
    loft(mesh, jaw, "DRAGON_MOUTH", [
        (0,-.12,-12.05,.35,.11),(0,-.24,-9.0,.72,.15),
        (0,-.25,-6.3,.88,.20),(0,-.36,-3.8,1.08,.20),(0,-.55,-1.2,.95,.25)])
    loft(mesh, head, "DRAGON_MOUTH", [
        (0,.00,-12.1,.46,.15),(0,.23,-10.7,.95,.18),
        (0,.31,-8.0,1.13,.17),(0,.47,-5.5,1.37,.21),
        (0,.84,-3.30,1.66,.26),(0,1.02,-1.45,1.59,.27)])
    socket = mesh.bone("breath_socket", head, (0,.08,-11.90))
    mesh.center(socket, "DRAGON_MOUTH", 0,0,0,.18,.14,.22)

    upper_row = ((.98,.01,-11.6,.55), (1.27,.10,-10.30,1.45),
                 (1.31,.14,-9.05,.59), (1.32,.17,-7.95,.68),
                 (1.43,.20,-6.81,.54), (1.59,.26,-5.63,1.08),
                 (1.73,.31,-4.67,.49), (1.91,.49,-3.65,.55))
    lower_row = ((.90,.00,-11.56,.42),(1.10,.15,-10.23,.47),
                 (1.18,.19,-8.95,.72),(1.23,.19,-7.62,.45),
                 (1.39,.14,-6.50,.62),(1.52,.15,-5.28,.44),(1.65,.02,-4.15,.68))
    for sign, side in ((1,"left"),(-1,"right")):
        _teeth(mesh, head, sign, upper_row, True)
        _teeth(mesh, jaw, sign, lower_row, False)
        # Raised nasal rails terminate at a recessed paired nostril.
        _paired(mesh, head,"DRAGON_BROW",sign, [
            (.52,-1.0,-12.53,.11,.10),(.96,-1.05,-11.87,.26,.24),
            (1.13,-.95,-10.7,.30,.23),(1.25,-.98,-9.65,.12,.13)])
        _paired(mesh,head,"DRAGON_NOSTRIL",sign,[
            (.86,-1.21,-11.95,.045,.06),(1.04,-1.21,-11.55,.17,.12),
            (1.17,-1.11,-10.94,.07,.05)])
        # Eyes sit on top-facing bevels as well as the flanks, under swept brows.
        eye = mesh.bone("eye_glow_"+side, head)
        _paired(mesh,head,"DRAGON_NOSTRIL",sign,[
            (1.91,-1.24,-4.86,.12,.10),(2.24,-1.54,-3.9,.52,.39),
            (2.52,-1.52,-2.79,.50,.44),(2.70,-1.43,-1.91,.15,.12)])
        _paired(mesh,eye,"DRAGON_IRIS",sign,[
            (2.19,-1.59,-4.60,.08,.070),(2.57,-1.85,-3.83,.43,.34),
            (2.77,-1.88,-3.08,.40,.34),(2.87,-1.65,-2.37,.05,.07)])
        _paired(mesh,eye,"DRAGON_PUPIL_LIGHT",sign,[
            (2.63,-2.12,-3.92,.035,.06),(2.86,-2.00,-3.61,.15,.19),
            (2.92,-1.89,-3.36,.045,.06)])
        _paired(mesh,head,"DRAGON_BROW",sign,[
            (1.05,-1.20,-7.02,.035,.04),(1.37,-1.54,-5.67,.30,.30),
            (1.77,-1.98,-4.32,.45,.38),(2.20,-2.30,-3.05,.52,.42),
            (2.76,-2.27,-1.78,.39,.32),(3.38,-2.50,.22,.045,.06)])
        _paired(mesh,head,"DRAGON_SCUTE",sign,[
            (1.60,-.55,-5.68,.10,.09),(2.16,-.75,-4.28,.29,.24),
            (2.72,-.74,-2.65,.40,.36),(3.58,-.83,-.68,.065,.06)])
        # Layered cheek blades sweep backward like the crown at a lower pitch.
        for i,(height,length,spread) in enumerate(((-.74,5.0,2.10),(.20,4.0,1.80),(.91,3.3,1.32))):
            z=-1.78 + i*.38
            _paired(mesh,head,"DRAGON_SCUTE" if i!=0 else "DRAGON_RIDGE",sign,[
                (2.1,height,z,.48,.57), (2.75,height-.1,z+1.15,.68,.57),
                (2.93+spread*.52,height-.23,z+length*.57,.45,.32),
                (2.93+spread,height-.64,z+length,.035,.05)])
        # Paired ridged horns trace an elongated reverse S from temple to tip.
        horn = [(1.46,-2.02,-.43,.82,.85),(1.83,-2.92,.59,.79,.75),
                (2.15,-3.55,2.08,.67,.62),(2.82,-3.93,3.74,.59,.57),
                (3.31,-4.17,5.25,.45,.43),(3.53,-4.66,6.7,.32,.31),
                (3.45,-5.29,7.89,.20,.19),(3.11,-5.94,8.75,.045,.045)]
        _paired(mesh,head,["DRAGON_HORN"]*5+["DRAGON_HORN_TIP"]*2,sign,horn)
        for i in (1,2,3,4):
            a=horn[i]; b=horn[i+1]
            ridge=[(a[0],a[1],a[2],a[3]*1.08,a[4]*1.08),
                   tuple(a[j]+(b[j]-a[j])*.34 for j in range(3))+(a[3]*.98,a[4]*.98)]
            _paired(mesh,head,"DRAGON_BROW",sign,ridge)
        _paired(mesh,head,"DRAGON_RIDGE",sign,[
            (.81,-2.36,-1.60,.40,.39),(1.15,-3.05,.23,.54,.48),
            (1.38,-3.78,1.74,.33,.36),(1.48,-4.60,3.33,.050,.07)])
    _fill_cheeks(mesh, head, jaw)
