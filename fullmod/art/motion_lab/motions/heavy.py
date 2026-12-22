"""Authored strongman poses for the review armatures, in model pixels and degrees.

Each score has separate preparation, contact and recovery silhouettes. Hands
lag the shoulders on the upswing but arrive at contact on time. The legs are
solved against planted ankle targets rather than copied from torso rotations.
"""
from math import acos, asin, atan2, cos, degrees, pi, radians, sin, sqrt, tau


def key(at, pelvis, torso, right, left=None, look=(0, 0, 0)):
    """Pelvis XYZ, chest XYZ, arm elevation/splay/roll/elbow, gaze angles.

    Arm side angles are signed outward on either side of the body. Arm pitch
    is relative to gravity, rather than to the lean of the upper body.
    """
    return (at, (*pelvis, *torso, *right, *(left or right), *look))


REST = {
    "warden": key(0, (0, 1.2, .4), (14, 0, 0), (-6, 9, 16, 25), (-1, 12, 14, 29), (6, 9, 5)),
    "iron_golem": key(0, (0, .63, 0), (4, 0, 0), (5, 0, 12, 12), (1, 0, 12, 18), (3, 0, 0)),
    "mutant_zombie": key(0, (.35, 1.9, .8), (26, -8, 4), (-18, 9, 15, 18), (-32, 22, 22, 28), (6, 0, -7)),
    "giant": key(0, (0, 1.14, .75), (12, 5, 0), (5, 9, 15, 19), (-4, 2, 14, 17), (4, 0, 1)),
    "creaking": key(0, (.4, .93, .55), (9, 13, 9), (-7, 22, 14, 21), (12, -5, 23, 34), (0, -21, -14)),
}

# Warden. The short downward strike is on the near side of the body; the
# ultimate leaves the sternum uncovered for the entire resonant release.
WARDEN = {
    "attack": (
        key(.23, (-1.1, 1.93, 1), (18, 34, -7), (22, 42, 52, 55), (-52, 4, 13, 26), (2, -8, -6)),
        key(.42, (.8, 1.38, -.98), (23, -24, 8), (-79, 4, 17, 12), (20, 23, 35, 22), (9, 2, 4)),
        key(.55, (1, 2.12, -.6), (28, -43, 10), (-62, -5, 12, 32), (28, 18, 24, 12), (14, 9, 3)),
        key(.8, (.3, 1.4, .65), (15, -12, 6), (-20, 12, 13, 37), (4, 15, 22, 34)),
    ),
    "q": (
        key(.14, (0, 2.3, .8), (24, 0, 0), (-35, 18, 32, 32), look=(22, 0, 0)),
        key(.29, (0, .54, .6), (-14, 1, 0), (-151, 9, 4, 51), look=(-8, 2, -2)),
        key(.36, (0, 1.25, -.15), (10, 0, 0), (-119, 3, 13, 28), look=(20, 0, 0)),
        key(.42, (0, 5.8, 0), (68, 0, 0), (-7, 1, 4, 8), look=(45, 0, 2)),
        key(.5, (0, 5.76, -.12), (66, 0, 0), (-12, 0, 4, 11), look=(51, 0, 0)),
        key(.7, (0, 3.21, .5), (42, 0, 0), (-17, 11, 15, 12), look=(12, -6, 1)),
    ),
    "w": (
        key(.18, (-1, 1.55, .6), (11, 9, -12), (-18, 5, 44, 109), (-20, 10, 25, 28), (7, 28, -21)),
        key(.42, (-.85, 2.2, .05), (26, 17, -6), (-34, 3, 45, 117), (-55, 5, 15, 9), (15, 17, -22)),
        key(.57, (-.65, 2, .15), (23, 13, -5), (-29, 0, 40, 102), (-42, 5, 15, 20), (10, -8, -16)),
        key(.72, (-.8, 2.18, 0), (26, 18, -7), (-36, 2, 42, 104), (-61, 4, 16, 7), (13, -15, -20)),
    ),
    "e": (
        key(.21, (.72, 2, .9), (24, 23, 8), (-34, 34, 21, 64), (-10, 24, 24, 23), (12, -16, 10)),
        key(.42, (-.47, 1.69, -1.3), (27, -22, -5), (-88, 12, 4, 4), (19, 28, 29, 21), (-1, 1, -4)),
        key(.54, (-.8, 1.6, -.55), (17, -8, -3), (-67, -5, 7, 38), (-18, -8, 13, 24), (2, 2, -2)),
        key(.68, (.5, 1.39, 1.3), (-10, 27, 5), (-5, -11, 32, 94), (-54, -15, 11, 47), (-4, -7, 3)),
        key(.79, (.2, 1.5, 1), (-7, 23, 3), (4, -18, 25, 97), (-41, -9, 8, 49)),
    ),
    "r": (
        key(.14, (0, 2.2, .45), (22, 0, -2), (-10, -22, 25, 74), look=(32, 6, 5)),
        key(.3, (0, 3.4, .94), (36, -3, 0), (-27, -33, 19, 82), look=(54, -3, 1)),
        key(.36, (0, 2.97, .77), (25, 0, 0), (-26, -24, 24, 77), look=(32, 0, 0)),
        key(.42, (0, .7, -.62), (-14, 0, 0), (11, 19, 74, 18), look=(-27, 0, 0)),
        key(.54, (0, 1.04, .3), (-18, 0, 1), (24, 16, 78, 28), look=(-38, 3, 2)),
        key(.72, (0, 1.4, .42), (-7, 0, 0), (16, 20, 52, 13), look=(-9, -2, -2)),
        key(.85, (0, 1.85, .16), (13, 0, -2), (15, 13, 24, 17), look=(18, 6, 5)),
    ),
}

# Golem. A short piston jab, a deep rising uppercut, the flower presented
# on a turned palm, a two-fist quake, and a long two-handed restraint.
GOLEM = {
    "attack": (
        key(.21, (.55, 1.27, .3), (7, -27, 4), (-16, 5, 12, 37), (28, -6, 22, 69)),
        key(.42, (-.43, .76, -.98), (12, 26, -4), (14, 6, 21, 17), (-84, 11, 6, 5)),
        key(.54, (-.76, 1.15, -.72), (14, 31, -6), (22, 9, 25, 13), (-82, 14, 3, 7), (7, -3, 2)),
        key(.74, (.3, .9, .3), (6, 7, -2), (8, 2, 15, 10), (-38, 9, 8, 46)),
    ),
    "q": (
        key(.2, (-.94, 3.02, .55), (25, 33, -18), (26, -4, 29, 35), (-52, 4, 9, 29), (3, 2, -6)),
        key(.32, (-.75, 3.3, -.33), (29, 12, -13), (-5, 3, 18, 51), (-30, 11, 19, 34), (0, -5, -7)),
        key(.42, (.44, .98, -1.28), (4, -24, 10), (-72, 6, 7, 46), (8, 23, 23, 16), (-13, 7, 2)),
        key(.54, (.8, .72, -.36), (-11, -37, 15), (-135, 8, 2, 26), (24, 10, 26, 21), (-35, 14, 4)),
        key(.69, (.5, .92, .22), (-6, -28, 9), (-123, 16, 8, 30), (21, 0, 19, 13), (-16, 6, 0)),
    ),
    "w": (
        key(.24, (.2, .84, .33), (4, 5, 3), (-12, -33, 12, 74), (-27, -7, 11, 67), (12, 9, 3)),
        key(.42, (.34, .88, -.1), (8, 13, 2), (-13, -32, 13, 81), (-54, 5, 16, 34), (3, 1, -1)),
        key(.68, (.52, .97, -.4), (11, 15, 2), (-16, -32, 14, 80), (-66, 6, 18, 28), (-3, -6, -4)),
    ),
    "e": (
        key(.16, (0, .5, .4), (-7, 0, 0), (-102, 21, 31, 36), look=(-6, 0, 0)),
        key(.28, (0, .67, .55), (-10, 0, 0), (-139, 6, 18, 48), look=(9, 0, 0)),
        key(.42, (0, 5.5, -.4), (67, 0, 0), (-11, 3, 11, 6), look=(41, 0, 0)),
        key(.5, (0, 5.48, -.26), (66, 0, 0), (-12, 3, 10, 7), look=(47, 0, 0)),
        key(.62, (0, 3.55, .3), (39, 0, 0), (-15, 11, 29, 19), look=(22, 0, 0)),
        key(.79, (0, 1.31, .4), (3, 0, 0), (-7, -5, 28, 55), look=(-5, 0, 0)),
    ),
    "r": (
        key(.23, (0, 1.81, .74), (13, 0, 0), (-54, 51, 41, 26), look=(8, 0, 0)),
        key(.42, (0, 1.55, -1.64), (20, 0, 0), (-81, -9, 4, 8), look=(12, 0, 0)),
        key(.54, (.26, 2.42, -.98), (29, 6, 2), (-63, -17, 9, 30), (-53, -14, 10, 44), (22, -2, 4)),
        key(.77, (-.2, 2.55, -.84), (32, -4, -1), (-52, -15, 11, 35), (-59, -15, 12, 26), (27, 3, -2)),
        key(.85, (0, 1.46, .51), (9, 1, 1), (-40, 21, 31, 13), look=(7, 3, 0)),
    ),
}

# The mutant favours its longer claw. The left shoulder leads on the stone
# throw; the right hand gathers from below, crosses overhead, then uncurls.
MUTANT = {
    "attack": (
        key(.21, (.91, 2.84, .5), (30, -34, 16), (-21, 11, 18, 29), (-51, 51, 53, 43), (8, 0, 14)),
        key(.42, (-.58, 1.83, -1.1), (18, 25, -13), (25, 19, 39, 13), (-83, -5, 12, 13), (10, -6, -10)),
        key(.54, (-.92, 2.5, -.7), (30, 44, -18), (35, 22, 44, 18), (-38, -27, 8, 34), (25, -13, -13)),
        key(.78, (.53, 2.1, .6), (25, 17, -5), (-12, 4, 20, 18), (-23, 14, 23, 26)),
    ),
    "q": (
        key(.15, (-.67, 3.8, .55), (35, 10, -8), (-39, -9, 19, 38), (-29, -19, 19, 48), (33, 0, -6)),
        key(.3, (-.38, 1.1, .8), (-18, 7, 4), (-151, 3, 0, 37), (-145, 2, 2, 48), (-16, -4, -3)),
        key(.35, (0, 1.21, .5), (-8, 3, 1), (-146, 2, 2, 31), look=(5, -2, -5)),
        key(.42, (.1, 5.32, -1.21), (49, 1, 0), (-21, -9, 3, 9), look=(36, 0, -2)),
        key(.51, (.23, 5.19, -.93), (48, 2, 2), (-24, -7, 4, 11), look=(48, 0, 0)),
        key(.68, (.52, 3.35, .3), (40, -4, 6), (-28, 3, 23, 12), look=(14, 7, -10)),
    ),
    "w": (
        key(.13, (-1, 6.02, .42), (46, -11, -9), (-25, 3, 8, 9), (-66, 46, 26, 25), (36, 19, -6)),
        key(.29, (-1, 1.83, 1.15), (-6, 41, -13), (-135, 24, 5, 72), (-63, -23, 19, 17), (-12, -14, -14)),
        key(.36, (0, 1.16, .46), (2, 21, -5), (-161, 9, 8, 34), (-29, -5, 28, 15), (-12, -6, -10)),
        key(.42, (.72, 1.7, -1.1), (18, -25, 9), (-114, 12, 9, 7), (14, 28, 41, 11), (-19, 0, 8)),
        key(.57, (1.08, 3.29, -.67), (41, -56, 14), (-39, -20, 5, 13), (39, 38, 23, 20), (5, 4, 16)),
        key(.75, (.7, 2.71, .33), (31, -32, 10), (-15, 4, 26, 14), (9, 23, 19, 13), (-2, 8, 6)),
    ),
    "e": (
        key(.15, (-.26, 3.36, .65), (42, 13, -7), (-29, -28, 12, 67), (-33, -23, 19, 77), (49, -4, 7)),
        key(.32, (.35, 3.67, .33), (46, -6, 3), (-36, -20, 18, 83), (-28, -24, 18, 84), (56, 4, -7)),
        key(.42, (0, .97, 0), (-21, 0, -4), (4, 15, 62, 73), look=(-41, 0, -6)),
        key(.52, (.24, 1, .31), (-24, 0, 5), (23, 38, 64, 38), look=(-50, 8, 6)),
        key(.72, (.51, 1.77, .66), (3, 3, 0), (15, 13, 36, 32), look=(-18, 14, -1)),
    ),
    "r": (
        key(.09, (0, 4.3, .6), (41, 3, -4), (31, 13, 31, 13), look=(20, 0, -4)),
        key(.18, (0, .97, -.71), (8, 5, 0), (-68, 21, 21, 26), look=(-24, 0, 0)),
        key(.31, (0, 1, 0), (-8, 8, -5), (-137, 8, 1, 56), (-105, 28, 12, 25), (9, 6, 6)),
        key(.42, (0, 5.29, -.7), (51, -15, -4), (-22, 5, 17, 7), (-32, 17, 24, 23), (31, 4, -9)),
        key(.45, (0, 5.31, -.65), (51, -9, -3), (-22, 4, 15, 8), (-31, 12, 22, 18), (41, 4, -6)),
        key(.55, (0, .85, 0), (-4, -21, 8), (-97, 15, 26, 21), (-137, 14, 4, 49), (8, -7, 9)),
        key(.65, (0, 5.48, -.64), (51, 15, 4), (-32, 17, 24, 23), (-22, 5, 17, 7), (31, -4, 9)),
        key(.68, (0, 5.51, -.51), (51, 9, 3), (-31, 12, 22, 18), (-22, 4, 15, 8), (41, -4, 6)),
        key(.78, (0, .98, 0), (-15, 0, 0), (-143, 6, 4, 37), look=(12, 0, -4)),
        key(.88, (0, 5.64, -1.1), (52, 0, 0), (-22, 1, 9, 12), look=(42, 0, 1)),
        key(.92, (0, 5.52, -1.05), (52, 0, 0), (-23, 1, 10, 11), look=(46, 0, 0)),
    ),
}

GIANT = {
    "attack": (
        key(.24, (-1, 1.99, 1.3), (17, 29, -10), (-41, 47, 39, 47), (-49, 0, 21, 12), (2, 4, -3)),
        key(.42, (.71, 1.54, -.97), (19, -22, 9), (-66, 4, 13, 29), (21, 11, 32, 11), (7, 1, 2)),
        key(.56, (.96, 2.07, -.65), (25, -38, 11), (-46, -14, 9, 37), (29, 19, 36, 17), (11, 5, 8)),
        key(.78, (.44, 1.62, .4), (16, -5, 3), (-4, 12, 21, 28), (5, 5, 19, 24)),
    ),
    "q": (
        key(.16, (.85, 2.31, 1), (24, -17, 10), (-51, 12, 29, 19), (12, 12, 25, 43), (16, -5, 8)),
        key(.29, (.35, 1.04, .55), (-15, -28, -7), (-44, -11, 21, 11), (-144, 11, -6, 35), (-10, 5, -8)),
        key(.42, (-.41, 4.91, -.61), (41, 17, 8), (26, 22, 34, 38), (-22, 2, 8, 8), (32, 0, 8)),
        key(.53, (-.5, 4.76, -.71), (42, 20, 9), (32, 23, 46, 32), (-23, 0, 7, 9), (37, 9, 4)),
        key(.72, (.71, 2.2, .21), (26, 14, 7), (-9, 4, 23, 15), (-45, 5, 13, 24), (16, -2, 3)),
    ),
    "w": (
        key(.11, (.47, 1.49, .88), (15, 18, 5), (-43, 24, 44, 52), (-17, -31, 12, 76), (12, -4, -9)),
        key(.21, (-.57, 1.76, .79), (14, -12, -6), (-23, -33, 8, 82), (-44, 21, 49, 62), (8, 10, 6)),
        key(.32, (0, 2.25, .41), (26, 8, 5), (-19, -29, 14, 68), (-22, -27, 17, 72), (25, 6, -3)),
        key(.42, (0, .96, .14), (-19, 0, 0), (14, 17, 70, 46), look=(-47, 0, 0)),
        key(.59, (-.31, 1.16, .14), (-16, -8, -3), (21, 17, 63, 26), look=(-32, -15, -4)),
        key(.74, (.39, 1.27, .56), (-1, 7, 2), (12, 17, 45, 14), look=(-9, 12, 6)),
    ),
    "e": (
        key(.17, (1.75, 1.86, -.53), (12, -16, 10), (-22, 17, 31, 12), (9, 12, 41, 23), (13, 12, 7)),
        key(.3, (2.24, .86, -.2), (-11, -13, 8), (-108, 24, 12, 27), (21, 19, 38, 14), (26, 9, -5)),
        key(.42, (-.71, 3.16, -.57), (30, -7, -13), (-7, 25, 34, 13), (-16, 25, 44, 14), (26, 5, -12)),
        key(.52, (-1.33, 3.48, -.91), (33, 4, -13), (-4, 27, 37, 13), (-49, 13, 35, 12), (38, 8, -5)),
        key(.77, (-.82, 1.79, .16), (13, 15, 1), (9, 11, 21, 19), (-23, 13, 28, 21), (12, -4, 7)),
    ),
    "r": (
        key(.12, (0, 2.48, .6), (26, 0, 0), (-35, 32, 43, 34), look=(11, 0, 0)),
        key(.28, (0, 1, .42), (-14, 0, 0), (-145, -2, 33, 30), look=(-15, 0, 0)),
        key(.35, (0, 1, .37), (-19, 0, 0), (-152, 1, 31, 42), look=(-18, 0, 0)),
        key(.42, (0, 4.72, -.8), (43, 0, 0), (-27, -20, -4, 3), look=(31, 0, 0)),
        key(.49, (0, 4.55, -.85), (44, 0, 0), (-24, -16, -2, 6), look=(41, 0, 0)),
        key(.69, (0, 3.48, -.25), (37, 0, 0), (-14, 14, 38, 11), look=(20, 0, 0)),
        key(.87, (0, 1.42, .73), (9, 0, 0), (21, 27, 24, 21), look=(3, 0, 0)),
    ),
}

# Creaking. Broken, asymmetrical silhouettes separated by freezes.
TREE = {
    "attack": (
        key(.2, (.66, 1.24, .43), (5, -24, 14), (-12, -8, 16, 28), (23, 22, 43, 66), (-14, 16, 26)),
        key(.32, (.69, 1.23, .44), (4, -26, 15), (-12, -8, 16, 28), (25, 22, 43, 67), (-12, -8, 26)),
        key(.42, (-.82, 1.68, -.43), (27, 29, -17), (36, 28, 27, 21), (-85, 12, 3, 5), (9, -5, -17)),
        key(.6, (-.81, 1.65, -.47), (29, 32, -18), (38, 28, 30, 21), (-88, 11, 3, 6), (3, 14, -20)),
        key(.77, (.38, 1.21, .43), (6, 4, 6), (-23, -12, 9, 21), (-7, 6, 31, 55), (-9, -19, -4)),
    ),
    "q": (
        key(.16, (-.8, 2.1, .71), (28, 35, -14), (20, -12, 26, 88), (-19, 14, 39, 34), (7, 11, -29)),
        key(.3, (-.81, 2.15, .72), (31, 38, -14), (21, -12, 26, 88), (-27, 14, 41, 28), (6, -11, -26)),
        key(.42, (.22, 2.08, -1.5), (39, -19, 7), (-55, 5, 7, 4), (34, 11, 43, 9), (22, 7, 6)),
        key(.54, (.39, 2.2, -1.5), (41, -23, 8), (-57, 3, 7, 5), (39, 8, 37, 14), (25, 7, 6)),
        key(.76, (.32, 1.53, 0), (31, -5, -3), (-26, -11, 14, 42), (-12, 21, 36, 49), (6, 5, -21)),
    ),
    "w": (
        key(.21, (0, 2.32, .43), (32, 11, 11), (-31, -31, 12, 79), (-21, -32, 9, 83), (39, -12, 18)),
        key(.42, (0, .58, .13), (-13, 3, 1), (-44, 51, 58, 9), (-101, 42, 37, 39), (-23, 6, -13)),
        key(.62, (0, 1.08, .44), (5, 13, -3), (-24, -27, 21, 78), (-33, -32, 15, 82), (6, -19, -19)),
        key(.79, (0, 1.18, .43), (6, 12, -2), (-22, -27, 22, 76), (-32, -31, 15, 78), (11, -4, -19)),
    ),
    "e": (
        key(.2, (-.93, 2.62, 1), (34, 31, -12), (-52, -9, 13, 41), (-22, 18, 22, 52), (16, -9, 14)),
        key(.42, (.67, 2.02, -1.15), (53, -25, 6), (32, 18, 20, 9), (18, 11, 29, 14), (6, 13, -7)),
        key(.61, (.62, 1.9, -.77), (52, -29, 5), (35, 21, 22, 8), (32, 17, 37, 8), (3, 7, -8)),
        key(.76, (-.35, 2.6, .25), (14, 16, -13), (-21, 17, 47, 27), (-47, -6, 21, 19), (18, 18, -23)),
    ),
    "r": (
        key(.09, (.57, 1.07, .45), (9, 15, 9), (-11, 21, 14, 27), (12, -2, 24, 32), (-8, 32, 19)),
        key(.23, (.16, 3.24, .57), (39, -18, -8), (-18, -22, 24, 87), (-21, -12, 13, 97), (58, 12, -23)),
        key(.34, (.16, 3.28, .57), (39, -17, -8), (-18, -22, 24, 87), (-21, -12, 13, 97), (-1, -4, 17)),
        key(.42, (0, .47, 0), (-17, -9, -11), (-118, 41, -18, 56), (-67, 48, 47, 46), (-18, 9, 26)),
        key(.55, (0, .49, .02), (-16, -9, -11), (-122, 44, -15, 48), (-62, 52, 49, 36), (-11, 13, 28)),
        key(.72, (-.31, .94, .03), (-6, 18, 9), (-77, 44, 45, 51), (-113, 41, -23, 38), (4, -27, -19)),
        key(.85, (-.29, 1, .02), (2, 13, 8), (-28, 61, 27, 32), (-61, 46, 21, 37), (2, -23, -18)),
    ),
}

SCORES = dict(warden=WARDEN, iron_golem=GOLEM, mutant_zombie=MUTANT, giant=GIANT, creaking=TREE)
# half stance added to the hip socket, stagger, walking stride, toe height, shoulder swing, sway
GAIT = {
    "warden": (1.37, .82, 7.9, 2.25, 31, 1.06),
    "iron_golem": (1.18, -.59, 7.1, 1.86, 23, .92),
    "mutant_zombie": (1.68, -.91, 8.2, 2.5, 39, 1.30),
    "giant": (2.15, .8, 7.65, 2.16, 24, 1.25),
    "creaking": (1.13, -.5, 8.15, 3.12, 29, 1.06),
}


def duration(hero, action):
    if action == "move":
        return {"giant": 1.34, "iron_golem": 1.24, "mutant_zombie": 1.16,
                "warden": 1.18, "creaking": 1.04}[hero]
    if action == "idle":
        return 3.4 if hero == "creaking" else 2.75
    return {("mutant_zombie", "r"): 2.6, ("mutant_zombie", "q"): 1.38,
            ("iron_golem", "w"): .86, ("creaking", "w"): .82}.get((hero, action))


def _ease(u):
    u = max(0., min(1., u))
    return u*u*(3 - 2*u)


def _arch(t, a, apex, b):
    return _ease((t-a)/(apex-a)) if t < apex else _ease((b-t)/(b-apex))


def _shape(t, seq):
    """Cubic monotone Hermite interpolation. Stop on a reversal or hold."""
    j = next((i for i, (at, _) in enumerate(seq) if at > t), len(seq)-1)
    a, x = seq[j-1]
    b, y = seq[j]
    h = b-a
    u = (t-a)/h
    p, v = seq[max(0, j-2)]
    q, w = seq[min(j+1, len(seq)-1)]
    def tangent(d1, d2):
        return 2*d1*d2/(d1+d2) if d1*d2 > 0 else 0.
    result = []
    for l, r, s, f in zip(v, x, y, w):
        slope = (s-r)/h
        m = tangent((r-l)/(a-p), slope) if p < a else 0.
        n = tangent(slope, (f-s)/(q-b)) if b < q else 0.
        result.append(r+(s-r)*_ease(u)+h*u*(1-u)*((1-u)*m-u*n))
    return result


def _base(hero, action, t):
    rest = REST[hero]
    if action not in ("idle", "move"):
        seq = (rest, *SCORES[hero][action], (1., rest[1]))
        value = _shape(t, seq)
        # Pause on the impact; secondary joints drag only between accents.
        if not (hero == "mutant_zombie" and action == "r"):
            follow = _shape(t - .032*sin(pi*t)**2*(1-_arch(t,.3,.42,.53)), seq)
            for i in (9,13,16):
                value[i] = follow[i]
        return value
    v = list(rest[1])
    phase = tau*t
    if action == "idle":
        if hero == "creaking":
            v[15] += 51*_arch(t,.22,.29,.79)
            v[16] += 29*(_ease((t-.24)/.11)-_ease((t-.73)/.11))
            v[10] -= 12*_arch(t,.6,.65,.79)
        else:
            b = sin(phase)
            drift = sin(phase-.42)+sin(.42)
            v[1] += .18*b
            v[3] += (3.6 if hero == "mutant_zombie" else 1.9)*b
            v[6] -= 3*drift
            v[10] -= 2*drift
            v[14] += 2*sin(phase*2)
            v[15] -= (18 if hero == "warden" else 7)*(1-cos(phase))
            v[16] += (9 if hero == "warden" else 3)*drift
    else:
        _, _, _, _, amplitude, sway = GAIT[hero]
        beat = _arch((t*2)%1, 0, .21, .78)
        v[0] = -sway*sin(phase)
        v[1] += .56*beat + .21*cos(phase*2)
        v[2] = .27*sin(phase*2)
        v[3] += 5+2.6*sin(phase*2-.62)
        v[4] -= 12*cos(phase-.32)
        v[5] -= 5*sin(phase-.24)
        v[14] += 2*sin(phase*2-.76)
        v[15] += 6*cos(phase-.84)
        for i, sign in ((6,1), (10,-1)):
            drive = sign*cos(phase-.34)
            v[i] += amplitude*drive
            v[i+3] += 9-8*drive
            v[i+2] += 6*sin(phase)**2
        if hero == "creaking":
            v[16] += 25*(_ease((t-.12)/.12)-_ease((t-.65)/.1))
            v[13] += 48*beat
    return v


def _foot(hero, action, t, sign):
    width, stagger, stride, lift, _, _ = GAIT[hero]
    position = [sign*width, 0., sign*stagger, 0.]
    if action == "move":
        u = (t + (.5 if sign > 0 else 0)) % 1
        # 58% support, including a short double-support phase at heel strike.
        if u < .58:
            position[2] = stride*(u/.58-.5)
        else:
            u = (u-.58)/.42
            arc = sin(pi*u)**2
            position[1] = lift*arc
            position[0] += sign*.48*arc
            position[2] = stride*(.5-_ease(u))
            position[3] = 34*arc*cos(pi*u)
    elif hero == "giant" and action == "e" and sign < 0:
        arc = _arch(t, .055, .28, .42)
        position[1] = 5.7*arc
        position[2] -= 2.4*arc+1.25*(_ease((t-.23)/.19)-_ease((t-.58)/.31))
        position[3] = -16*arc
    elif hero == "mutant_zombie" and action == "r":
        tuck = sum(_arch(t, a, b, c) for a,b,c in ((.18,.29,.42),(.45,.55,.65),(.68,.78,.88)))
        position[1] = tuck*(2.9+sign*.45)
        position[2] += tuck*sign*3
        position[3] = 29*tuck
    elif hero == "creaking" and action == "e":
        arc = _arch(t, .2, .52, .79)
        position[1] = (1.45+.6*sign)*arc
        position[2] += (1.4+.7*sign)*arc
        position[3] = 21*arc
    return position


def _legs(out, bones, hero, action, t, x, y, z):
    """Solve a lateral tilt then a two-segment hinge pair in that plane."""
    # A heavy squat drives the hips back. This keeps the heels planted
    # and the knees above the ankles even on the deepest impacts.
    z += (2.52-z)*_ease((y-2.35)/2.25)
    feet = []
    for side, sign in (("right",-1),("left",1)):
        u = bones.get(side+"_shin", {}).get("offset", [0,6,0])[1]
        v = bones.get(side+"_foot", {}).get("offset", [0,4,0])[1]
        dx, height, dz, toe = _foot(hero, action, t, sign)
        dx -= x
        dz -= z
        # Drop the pelvis instead of stretching a supporting leg.
        y = max(y, u+v-height-sqrt(max(.01,(u+v-.04)**2-dx*dx-dz*dz)))
        feet.append((side, u, v, dx, height, dz, toe))
    out["hips"] = [0,0,0,x,y,z]
    for side,u,v,dx,height,dz,toe in feet:
        dy = u+v-y-height
        roll = atan2(-dx,dy)
        knee = acos(max(-1., min(1., (dx*dx+dy*dy+dz*dz-u*u-v*v)/(2*u*v))))
        thigh = atan2(dz,sqrt(dx*dx+dy*dy))-atan2(v*sin(knee),u+v*cos(knee))
        out[side+"_leg"] = [degrees(thigh),0,degrees(roll)]
        out[side+"_shin"] = [degrees(knee),0,0]
        # Rfoot = inverse(Rz(roll) Rx(thigh+knee)) Rx(toe).
        total = thigh+knee
        out[side+"_foot"] = [
            toe+degrees(atan2(-sin(total)*cos(roll),cos(total))),
            degrees(asin(-sin(total)*sin(roll))),
            degrees(atan2(-cos(total)*sin(roll),cos(roll)))
        ]


def _ornaments(out, hero, action, t):
    cycle = action in ("idle","move")
    a = t*tau
    energy = 0 if cycle else _arch(t,0,.42,.96)
    lag = sin(2*a)*.26 if cycle else _arch(t,.38,.5,.74)-.5*_arch(t,.08,.28,.38)
    for side, sign in (("right",-1),("left",1)):
        if hero == "warden":
            pulse = energy if action == "r" else .15*energy
            listen = energy if action == "w" else 0.
            for j in range(4):
                ripple = sin(2*a-.46*j+sign) - sin(-.46*j+sign)
                out[f"feeler_{side}_{j+1}"] = [(3+12*listen)*ripple+8*lag,0,sign*7*pulse]
                out[f"rib_{side}_{j}"] = [pulse*(-21+j*2)+2*sin(2*a),0,sign*5*pulse]
        elif hero == "mutant_zombie":
            grip = energy
            if action == "w":
                grip = _arch(t,.04,.23,.45) - .25*_arch(t,.4,.48,.74)
            elif action == "r":
                grip = sum(_arch(t,k-.1,k,k+.08) for k in (.42,.65,.88))
            if action == "q":
                plant = _arch(t, .31, .42, .72)
            elif action == "w":
                plant = _arch(t, .04, .13, .23)
            elif action == "r":
                plant = grip
            else:
                plant = 0.
            for j in range(4):
                curl = 10+grip*(38-3*j)+3*sin(a)
                out[f"mutant_finger_{side}_{j}"] = [curl+(6-curl)*plant,0,sign*(j-1.5)*(3-3*grip)]
            out[f"mutant_thumb_{side}"] = [0,sign*18*grip,0]
            for j in range(6):
                flare = _arch(t,j*.04,.42+j*.03,.88) if action == "e" else 0.
                out[f"scale_{side}_{j}"] = [-29*flare,0,sign*11*flare]
        elif hero == "iron_golem":
            for j in range(3):
                out[f"ivy_{side}_{j}"] = [lag*(16+j*5),0,sign*12*lag]
    if hero == "iron_golem":
        for j in range(3):
            out[f"vine_{j}_tip"] = [lag*(13+4*j),0,9*lag]
        if action == "w":
            for j in range(3):
                out[f"poppy_sepal_{j}"] = [energy*28,0,13*energy]
            out["left_hand"][1] += 59*energy


def sample(hero, action, t, bones):
    if t >= 1 or t <= 0:
        t = 0
        if action != "move":
            action = "idle"
    x, y, z, pitch, yaw, roll, *v = _base(hero,action,t)
    out = {"root":[0,0,0,0,0,0], "chest":[pitch,yaw,roll],
           "head":[v[8]-.85*pitch,v[9]-.73*yaw,v[10]-.66*roll]}
    if hero == "mutant_zombie" and action == "r":
        for start, end, rise in ((.16,.42,9),(.45,.65,7.3),(.68,.88,10.7)):
            u = (t-start)/(end-start)
            if 0 < u < 1:
                out["root"][4] = -4*rise*u*(1-u)
    if hero == "creaking" and action == "e":
        out["root"][4] = -1.2*_arch(t,.2,.46,.79)
    _legs(out,bones,hero,action,t,x,y,z)
    for side,i,sign in (("right",0,1),("left",4,-1)):
        lift,spread,side_roll,elbow = v[i:i+4]
        out[side+"_arm"] = [lift-pitch,sign*spread,sign*side_roll]
        out[side+"_forearm"] = [-elbow,0,0]
        out[side+"_hand"] = [elbow*.12,sign*.14*spread,0]
    _ornaments(out,hero,action,t)
    return {bone:pose for bone,pose in out.items() if bone in bones}
