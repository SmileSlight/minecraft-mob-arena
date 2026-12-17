"""Attach the expansion's material, contact and particle cues to the shipped scene table.

The hero-specific release meshes live in ExpansionVisualsA/B. The accents here
follow real emitters and contact coordinates, never a second guessed trajectory.
"""
import argparse
import json
from pathlib import Path

OUTPUT = Path(__file__).resolve().parents[1] / "src/main/resources/assets/mobarena/native_skill_scenes.json"
STAGES = ("windup", "cast", "warning", "field", "projectile", "impact")
SLOTS = ("passive", "q", "w", "e", "r")
ROLES = {"a": "attack", "c": "control", "b": "benefit"}

# Attack, control, benefit, surface, gathering/release particles, roles and
# rig sockets (passive / Q / W / E / R). The passive's socket is also used for basic feedback.
HEROES = {
    "shulker": ("D1A3FF BBC0FF FFD990", "hex", "soul wax", "bacbc", "eye eye core core eye"),
    "endermite": ("D461EE B196FD FD9FB8", "weave", "dragon_breath crit", "aabca", "mouth mouth core claw mouth"),
    "breeze": ("9EEBFD A4B3FF FEE2B2", "current", "cloud electric", "caccc", "core core core feet core"),
    "creaking": ("FF9944 FBD875 B0E6A8", "fracture", "ash spore", "bcbcc", "core claw core claw feet"),
    "evoker": ("FAD89B 83D3AD AAEAC3", "fracture", "ash crit", "aaccc", "weapon weapon weapon feet weapon"),
    "vex": ("EF6475 9ADDFF EAB1FA", "weave", "soul crit", "aabca", "weapon weapon core weapon weapon"),
    "illusioner": ("C6A5FF 64DEEE EBD48E", "hex", "soul electric", "cabcc", "weapon weapon core weapon weapon"),
    "witch": ("ADDD56 D68AF6 FFA9C5", "ripple", "spore bubble_pop", "babcb", "weapon weapon weapon core weapon"),
    "bogged": ("ADF07D D292F2 76E9BF", "weave", "spore slime", "aacca", "weapon weapon weapon weapon weapon"),
    "parched": ("FFC364 F78A64 F6E6AE", "ember", "ash flame", "caaba", "weapon weapon weapon core weapon"),
    "vindicator": ("F27972 BADFF5 FFCD77", "fracture", "crit electric", "aaaca", "weapon weapon weapon core weapon"),
    "husk": ("E89E62 EBD08B A9D5B0", "ember", "ash smoke", "aacca", "claw claw feet core core"),
    "hoglin": ("F3A34D F7D5A7 ED9A64", "fracture", "ash crit", "aaacc", "mouth mouth feet mouth feet"),
    "zoglin": ("C0D363 F17875 A9E8A4", "ember", "ash spore", "bacab", "mouth mouth mouth feet core"),
    "giant": ("B5CDDF F4CC88 AAD7EA", "fracture", "cloud crit", "bacac", "core claw core feet feet"),
    "zombie_villager": ("EFD37E ACD6FE 43E6A8", "hex", "wax spore", "babbb", "weapon weapon weapon weapon weapon"),
    "camel_husk": ("F4BF65 80E2DD A0E7CB", "weave", "ash wax", "bcbcc", "core feet core feet feet"),
    "zombie_horse": ("7AE2B8 BC94EE CDF5DB", "ember", "soul smoke", "bcabc", "feet feet mouth core feet"),
    "zombie_nautilus": ("88D6FD FF9C8F E3F9EE", "current", "bubble_pop splash", "cabcc", "mouth mouth core mouth core"),
}


def scene(hero, index):
    colors, pattern, particles, roles, sockets = HEROES[hero]
    style = {k: "#" + v for k, v in zip(ROLES.values(), colors.split(), strict=True)}
    socket, role = sockets.split()[index], ROLES[roles[index]]
    passive, ultimate = index == 0, index == 4
    style.update(socket=socket, role=role, budget=48 if ultimate else 24, pattern=pattern)
    grain, burst = particles.split()
    # The particle engine also emits a small number of physical flecks over
    # the validated footprint. This table controls only the material spark at the core.
    accents = {"impact": {"type": burst, "count": 3 if passive else 4}}
    stages = {k: [] for k in STAGES}
    if not passive:
        for stage, kind, count in [
            ("windup", grain, 4), ("cast", burst, 5), ("projectile", grain, 2),
            ("field", burst, 3), ("warning", grain, 2), ("residue", grain, 2),
        ]:
            accents[stage] = {"type": kind, "count": count + (2 if ultimate else 0)}
        # Two beveled inlays fold together at the actual weapon, claw, shell or hoof.
        # Keep them small enough that they cannot obscure a first-person crosshair.
        size = .14 if ultimate else .095
        stages["windup"].append({
            "id": "paired-inlays", "sourceSocket": True, "space": "actor",
            "alpha": .8, "motion": "grow", "offset": [0, .14 if socket == "feet" else .04, .12],
            "mesh": [{"kind": "shard", "material": "glass", "color": style[role],
                      "center": [size * sign, .04, .025],
                      "size": [.06, size * 2, .09], "rotation": [25, 0, -32 * sign]}
                     for sign in (-1, 1)]
        })
    # A passive's effect plays only at the first successful contact. All other
    # confirmed hits break off a few flecks locally, without repeating the main area.
    stages["impact"].append({
        "id": "contact-inlay", "space": "unit", "motion": "shatter", "alpha": .74,
        "mesh": [{"kind": "spike", "material": "energy", "color": style[role],
                  "center": [.20 * side, .11 + .064 * side, -.04],
                  "size": [.05, .17, .048], "rotation": [15, 0, -56 * side]}
                 for side in (-1, 1)]
    })
    return {"stages": stages, "visual": {
        "layered": True, "groundFx": style, "particles": accents,
        "castTicks": 16 if ultimate else 12, "impactTicks": 8 if passive else 10,
        "fieldTailTicks": 0 if passive else 16 if ultimate else 12, "tailHold": .30,
    }}


def update(path=OUTPUT, check=False):
    table = json.loads(path.read_bytes())
    for hero in HEROES:
        group = table["skills"].setdefault(hero, {})
        for i, slot in enumerate(SLOTS):
            data = scene(hero, i)
            if check and group.get(slot) != data:
                raise SystemExit(f"Missing or stale scene: {hero}/{slot}")
            group[slot] = data
    if not check:
        path.write_bytes(json.dumps(table, ensure_ascii=False, separators=(",", ":"), sort_keys=True).encode())
    print(f"{len(HEROES)} new heroes, {len(HEROES) * len(SLOTS)} scene bindings")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    update(check=parser.parse_args().check)
