from pathlib import Path
ROOT = Path(__file__).resolve().parent
LAB = ROOT.parent
REPO = LAB.parents[2]
OUT = REPO / "target/motionlab/batch1"
MODULES = {
    "archer": "skeleton", "frost": "stray bogged", "prism": "parched illusioner",
    "piglin": "piglin piglin_brute", "duel": "vindicator wither_skeleton",
    "tide": "zombified_piglin drowned", "undead": "zombie husk",
    "giants": "mutant_zombie giant", "titans": "iron_golem warden",
    "shade": "creaking enderman", "summoner": "evoker vex",
    "alchemy": "witch zombie_villager", "storm": "creeper charged_creeper",
    "elements": "blaze breeze"
}
AUTHORS = {h: mod for mod, heroes in MODULES.items() for h in heroes.split()}
HEROES = ('skeleton stray bogged parched illusioner piglin vindicator piglin_brute '
          'wither_skeleton zombified_piglin zombie husk mutant_zombie iron_golem giant '
          'warden creaking enderman drowned evoker witch zombie_villager creeper '
          'charged_creeper vex blaze breeze').split()
assert len(HEROES) == len(AUTHORS) == 27 and set(HEROES) == set(AUTHORS)
