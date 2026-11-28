"""Author the first sixteen roster cards' 20 Hz attack and skill presentation."""
from dataclasses import dataclass


@dataclass(frozen=True)
class Frame:
    windup: int
    active: int
    recovery: int
    tail: int
    origin: str
    tier: str
    move: float = 0
    source: str = "cast"
    interrupt: str = "STANDARD"
    early_dash: bool = False
    sound: str = ""


def proc(origin, tier="utility", sound=""):
    # Passive/linked events illustrate the original trigger. They cannot lock input.
    return Frame(0, 1, 0, 0, origin, tier, 1, "trigger", "NONE", sound=sound)


# One explicit entry per move, including transformed slots and passive callbacks.
# Four numbers are anticipation, contact, firm recovery, and interruptible tail.
# For a basic attack the tail is the visible portion; the attack-speed clock
# determines the remaining movable interval before another attack can connect.
PAGES = {
    "bee": ("honey", {
        "basic": Frame(2, 1, 1, 4, "tail", "light", 1),
        "nectar": proc("wing"),
        "dust": Frame(3, 2, 2, 4, "wing", "normal"),
        "wingbeat": Frame(0, 6, 1, 4, "wing", "utility", 1),
        "flower": Frame(4, 2, 2, 5, "feet", "utility", .75),
        # R keeps its own five-needle action, audio, timings and cancellation.
        "sting": None,
    }),
    "blaze": ("fire", {
        "basic": Frame(3, 1, 2, 5, "core", "light", 1),
        "cage": proc("core", "normal"),
        # Heat is immediate. The existing first-tick delay belongs to the first flame wave.
        "salvo": Frame(0, 2, 2, 5, "core", "normal", .75),
        "updraft": Frame(2, 2, 2, 4, "core", "control"),
        "stoke": Frame(0, 1, 1, 4, "body", "utility", 1, interrupt="NONE"),
        "furnace": Frame(0, 3, 4, 7, "mouth", "normal", 0, "channel"),
        "heat_indicator_v6": proc("core"),
    }),
    "cave_spider": ("venom", {
        "basic": Frame(2, 1, 1, 3, "mouth", "light", 1),
        "poison": proc("mouth", "light"),
        "pinch": Frame(3, 1, 2, 4, "mouth", "normal"),
        "burrow": Frame(0, 1, 1, 3, "feet", "utility", 1, interrupt="NONE"),
        "sac": Frame(10, 2, 3, 5, "tail", "normal", .75, "area"),
        "mine": Frame(6, 2, 3, 6, "tail", "control", .75),
    }),
    "charged_creeper": ("thunder", {
        "basic": Frame(3, 1, 2, 4, "body", "normal", 1),
        "fuse": proc("core"),
        "spark": Frame(0, 3, 3, 6, "core", "control", .70, "charge"),
        "leap": Frame(0, 6, 2, 4, "body", "normal", 1),
        "defuse": Frame(0, 1, 1, 3, "body", "utility", 1, interrupt="NONE"),
        "overload": Frame(40, 4, 6, 8, "feet", "heavy", .70, "area", "HARD_CC_ONLY"),
        "anger_hit": proc("core", "light"),
        "anger_hurt": proc("core"),
    }),
    "creeper": ("powder", {
        "basic": Frame(3, 1, 2, 4, "body", "normal", 1),
        "fuse": proc("core"),
        # The charge duration is voluntary. This fuse still burns 8 ticks after release.
        "spark": Frame(8, 3, 3, 6, "core", "control", .70, "charge"),
        "leap": Frame(0, 1, 1, 3, "body", "utility", 1),
        "defuse": Frame(0, 1, 1, 3, "body", "utility", 1, interrupt="NONE"),
        "overload": Frame(20, 4, 5, 7, "feet", "heavy", .70, "area", "HARD_CC_ONLY"),
        "anger_hurt": proc("core"),
    }),
    "drowned": ("tide", {
        "basic": Frame(3, 1, 2, 4, "weapon", "normal", 1),
        "shoal": proc("feet"),
        "tines": Frame(8, 2, 3, 5, "weapon", "control", .75, "area"),
        "riptide": Frame(1, 6, 2, 4, "weapon", "normal", 1),
        "shore": Frame(0, 2, 2, 4, "feet", "utility", 1, interrupt="NONE"),
        "surge": Frame(15, 2, 3, 6, "weapon", "normal", 0, "channel", sound="thunder"),
        "drowned_tide_v6": proc("feet"),
    }),
    "elder_guardian": ("prism", {
        "basic": Frame(3, 1, 2, 5, "eye", "light", 1),
        "spines": proc("body", "normal"),
        "ray": Frame(10, 2, 3, 5, "eye", "control", 0, "channel"),
        "reef": Frame(6, 2, 3, 5, "feet", "control", .75),
        "warding_tide": Frame(0, 1, 2, 4, "body", "utility", 1, interrupt="NONE", sound="tide"),
        "sanctum": Frame(12, 3, 5, 7, "feet", "heavy", .70, sound="tide"),
    }),
    "ender_dragon": ("dragon", {
        "basic": Frame(4, 2, 3, 5, "forelimb", "heavy", 1),
        "crystal": proc("core"),
        "breath": Frame(10, 2, 3, 5, "mouth", "normal", 0, "channel"),
        "landed_jaws": Frame(5, 2, 3, 5, "mouth", "control", .75),
        "sweep": Frame(1, 5, 2, 4, "wing", "normal", 1),
        "seam": Frame(5, 2, 3, 5, "wing", "control", .75),
        "glide": Frame(1, 2, 1, 4, "wing", "utility", 1),
        "cloud": Frame(0, 3, 4, 7, "feet", "heavy", 1),
        "crystal_followup": proc("core", "normal"),
    }),
    "enderman": ("void", {
        "basic": Frame(3, 1, 1, 4, "hand", "light", 1),
        "gaze": proc("hand"),
        "ambush": Frame(1, 3, 2, 4, "hand", "normal", 1, early_dash=True),
        "borrow": Frame(2, 1, 2, 4, "hand", "utility", 1),
        "hurl": Frame(4, 2, 3, 5, "hand", "control", early_dash=True),
        "afterimage": Frame(0, 3, 1, 4, "body", "utility", 1, interrupt="NONE"),
        "return_image": Frame(0, 3, 1, 3, "body", "utility", 1, interrupt="NONE"),
        "court": Frame(5, 2, 3, 6, "feet", "normal", .75, early_dash=True),
        "frenzy_step": Frame(1, 3, 1, 3, "hand", "normal", 1, early_dash=True),
        "rift_return": proc("body"),
    }),
    "ghast": ("soul", {
        "basic": Frame(3, 1, 2, 4, "mouth", "light", 1),
        "return_to_sender": proc("mouth", "normal"),
        "tear": Frame(4, 2, 3, 5, "mouth", "normal"),
        "feint": Frame(3, 1, 2, 5, "mouth", "normal"),
        "updraft": Frame(0, 1, 1, 3, "body", "utility", 1, interrupt="NONE"),
        "salvo": Frame(0, 3, 4, 7, "mouth", "normal", 1, "channel"),
    }),
    "guardian": ("prism", {
        "basic": Frame(3, 1, 2, 4, "eye", "light", 1),
        "quill": proc("body", "normal"),
        "thread": Frame(10, 2, 2, 5, "eye", "normal", 1, "channel"),
        "flick": Frame(1, 1, 1, 4, "eye", "utility", 1),
        "scale": Frame(5, 2, 3, 5, "body", "control", .75),
        "prism": Frame(5, 2, 3, 6, "eye", "control", .75),
    }),
    "iron_golem": ("iron", {
        "basic": Frame(5, 2, 3, 5, "forelimb", "heavy", 1),
        "cracks": proc("body"),
        "uppercut": Frame(6, 2, 3, 5, "forelimb", "control", .75, "area"),
        "poppy": Frame(1, 1, 2, 4, "hand", "utility", 1),
        "repair": Frame(5, 3, 4, 5, "forelimb", "control", .75),
        "watch": Frame(7, 3, 4, 7, "forelimb", "control", .70),
    }),
    "killer_rabbit": ("fang", {
        "basic": Frame(2, 1, 1, 3, "mouth", "light", 1),
        "belly": proc("feet"),
        "roll": Frame(0, 6, 1, 4, "mouth", "normal", 1),
        "nap": Frame(3, 1, 2, 4, "mouth", "normal", early_dash=True),
        "sneeze": Frame(0, 6, 1, 3, "feet", "utility", 1, interrupt="NONE"),
        "grove": Frame(5, 2, 3, 5, "mouth", "control", .75, early_dash=True),
    }),
    "magma_cube": ("magma", {
        "basic": Frame(4, 2, 3, 5, "body", "heavy", 1),
        "hearth": proc("feet", "normal"),
        "splash": Frame(0, 3, 3, 6, "feet", "control", .70, "charge"),
        "spring": Frame(0, 6, 2, 4, "feet", "normal", 1),
        "vent": Frame(4, 2, 3, 5, "core", "normal"),
        "caldera": Frame(12, 3, 5, 7, "feet", "heavy", .70, "area", "HARD_CC_ONLY"),
    }),
    "mutant_zombie": ("earth", {
        "basic": Frame(5, 2, 3, 5, "forelimb", "heavy", 1),
        "frenzy": proc("body"),
        "lunge": Frame(0, 3, 4, 6, "forelimb", "control", .70, "charge"),
        "rend": Frame(11, 3, 4, 6, "hand", "control", .70, "area"),
        "ironhide": Frame(0, 1, 2, 4, "body", "utility", 0, "channel", "HARD_CC_ONLY"),
        "carrion": Frame(1, 4, 4, 7, "feet", "heavy", 1, interrupt="HARD_CC_ONLY"),
    }),
    "panda": ("bamboo", {
        "basic": Frame(4, 2, 3, 5, "forelimb", "heavy", 1),
        "belly": proc("body"),
        "roll": Frame(0, 4, 2, 4, "body", "control", 0, "charge"),
        "nap": Frame(0, 2, 2, 4, "body", "utility", 0, "channel", "HARD_CC_ONLY"),
        "sneeze": Frame(5, 2, 3, 5, "mouth", "control", .75),
        "grove": Frame(8, 3, 4, 6, "feet", "control", .75),
        "tai_chi_strike": proc("forelimb", "heavy"),
    }),
}


# Stop (ms), amplitude (blocks), shake duration (ms) for one confirmed hit.
IMPACT = {
    "utility": (0, 0, 0), "light": (16, .015, 65), "normal": (42, .045, 105),
    "control": (70, .085, 135), "heavy": (100, .13, 185),
}


def apply(catalog):
    """Annotate supported built-in rows; all original gameplay payloads stay in place."""
    for hero_id, (family, moves) in PAGES.items():
        hero = catalog["professions"][hero_id]
        if moves.keys() - {"basic"} != hero["skills"].keys():
            raise ValueError(f"Unreviewed skill change for {hero_id}")
        for skill_id, frame in moves.items():
            if frame is None:
                continue
            basic = skill_id == "basic"
            row = hero["weapon"] if basic else hero["skills"][skill_id]
            manual = row.get("trigger") in {"cast", "variant"}
            passive = not basic and not manual
            if passive != (frame.source == "trigger"):
                raise ValueError(f"Wrong timing source for {hero_id}/{skill_id}")
            presentation = row.setdefault("presentation", {})
            presentation["frameProfile"] = {
                "windupTicks": frame.windup, "activeTicks": frame.active, "cancelableTicks": frame.tail,
                "bufferTicks": 0 if passive else 3, "windupMoveSpeedMult": frame.move,
                "interruptibleBy": frame.interrupt,
                "interruptCooldownTicks": 40 if manual and (frame.windup or frame.source == "charge")
                    and frame.interrupt != "NONE" else 0,
                "earlyDash": frame.early_dash, "feedbackTier": frame.tier,
                "soundFamily": frame.sound or family, "origin": frame.origin, "windupSource": frame.source,
            }
            if not passive:
                presentation["castWindup"] = frame.windup if frame.source == "cast" else 0
                presentation["castRecovery"] = frame.recovery
            if manual:
                presentation.setdefault("castAim", "accept")
                row.setdefault("sounds", {}).update(windup="", release="")
            stop, amplitude, duration = IMPACT[frame.tier]
            if basic and frame.tier == "heavy":
                stop, amplitude, duration = 48, .05, 100
            if frame.source == "channel" or row.get("area", {}).get("hit") == "repeat":
                # A beam or field can hit several times per second; keep its pulses light.
                stop, amplitude, duration = min(stop, 14), min(amplitude, .025), min(duration, 70)
            feedback = presentation.setdefault("feedback", {})
            feedback["hitstopMs"] = stop
            feedback.setdefault("cameraShake", {}).update(amplitude=amplitude, durationMs=duration)
    return catalog
