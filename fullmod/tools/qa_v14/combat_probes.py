"""Exercise portrait scaling, regeneration, cooldown holds and dragon forms in one disposable world."""

import json
import re

import run
from prepare import args, ccwd, out, prepare, put, read, volume_configured

# Values are (hotbar index, skill id). Keep the list in sync with the live roster.
holds = {
    "stray": (2, "pierce_lance"), "mutant_zombie": (2, "lunge"), "panda": (2, "roll"),
    "silverfish": (2, "gnaw"), "skeleton_horse_rider": (5, "sentence"),
}
args.only = ",".join(["zombified_piglin_panel", "illusioner_mana", "bogged_mana", "cave_spider_energy",
                      *(f"{hero}_hold" for hero in holds), "ender_dragon_form"])


def probe(hero, key):
    case = f"{hero}_{key}"
    print("Start", case, flush=True)
    slot = 3 if key == "form" else holds[hero][0] - 2 if key == "hold" else 0
    run.act(f">train {hero}\nwait .4\n>esc\n>camera 18\n>stage {case};{slot};5")
    run.wait_for(run.p, run.slog, f"QA_READY case={case} ", 5)
    run.act("wait .35\n>stage panel\nwait .45\n>stage start")
    if key == "panel":
        for size in (40, 50, 75, 100, 125):
            run.act(f">size {size}\nwait .25\n>probe scale{size}\n>shot panel{size}")
        run.op("size 50")
    elif key in ("mana", "energy"):
        run.act(">stage empty\nwait 4.2\n>stage balance")
    elif key == "hold":
        hotbar = holds[hero][0]
        run.act(f">aim {hero}_ready,{hotbar},5\nwait .63\n>probe {hero}_ready\n>shot {hero}_charge\n>up\nwait 1.1")
        # Neither a held key nor a HUD drag may start a second charge during cooldown.
        run.act(f">aim {hero}_blocked,{hotbar},5\nwait 1.55\n>probe {hero}_blocked\n>shot {hero}_cooldown\n>up")
        run.act(f">drag {hotbar}\nwait .3\n>probe {hero}_drag\n>enddrag\nwait .5")
    else:
        run.act(">stage form\n>aim diving,4,3\nwait .25\n>up\nwait 1.15\n>stage form")
        run.act(">aim double,5,2\nwait .25\n>up\nwait 1.35\n>stage form")
        run.act(">aim bite,2,2\nwait .23\n>up\nwait 1.2\n>aim gust,3,2\nwait .2\n>up\nwait 1.5")
        run.act(">aim rising,4,2\nwait .25\n>up\nwait 1.2\n>stage form")
    run.op("stage result")
    run.wait_for(run.p, run.slog, f"QA_RESULT case={case} ", 5)


def rows(log, prefix):
    return [dict(re.findall(r"(\w+)=([^ ]+)", s)) for s in log.splitlines() if prefix in s]


def verify():
    server, client = read(run.slog), read(run.clog)
    checks = {}

    def check(label, test):
        checks[label] = bool(test)
        print("PASS" if test else "FAIL", label, flush=True)

    check("volume and clean shutdown", volume_configured()
          and "All dimensions are saved" in server and "Stopping!" in client)
    check("no runtime exception", not any(("/ERROR]" in line and "Failed to retrieve profile key pair" not in line)
          or "/FATAL]" in line or "Exception in thread" in line for line in (server + client).splitlines()))
    hud = {r["tag"]: r for r in rows(client, "QA_HUD tag=")}
    for size in (40, 50, 75, 100, 125):
        row = hud.get(f"scale{size}", {})
        check(f"portrait {size}%", row.get("visible") == row.get("details") == "true"
              and row.get("zoom") == str(size) and (ccwd / f"screenshots/panel{size}.png").is_file())
    for case, rate in (("illusioner_mana", 4.8), ("bogged_mana", 4.5), ("cave_spider_energy", 2.4)):
        samples = rows(server, f"QA_BALANCE case={case} ")
        check(f"{case} sampled", len(samples) == 2)
        if len(samples) != 2:
            continue
        first, last = samples
        seconds = int(last["t"]) // int(last["tps"]) - int(first["t"]) // int(first["tps"])
        print(case, seconds, last["resource"], flush=True)
        check(f"{case} per second", float(first["resource"]) == 0 and 3 <= seconds <= 6
              and float(last["regen"]) == rate and abs(float(last["resource"]) - seconds * rate) < 1e-5)
    for hero, (hotbar, skill) in holds.items():
        for tag, preview in (("ready", str(hotbar)), ("blocked", "0"), ("drag", "0")):
            check(f"{hero} {tag} charge preview", hud.get(f"{hero}_{tag}", {}).get("preview") == preview)
        casts = rows(server, f"QA_CUE case={hero}_hold hero={hero} skill={skill} ")
        # A single input owns a single serial. Gnaw adds a bite windup and the rider
        # signals the end of his charge with a terminal slash on that same serial.
        cues = [r for r in casts if r["phase"] in ("2", "3")]
        check(f"{hero} only one charge serial", len({row["serial"] for row in cues}) == 1)
        expected = [("2", False), ("3", False)]
        if hero == "silverfish":
            expected.insert(1, ("2", False))
        if hero == "skeleton_horse_rider":
            expected.append(("3", True))
        check(f"{hero} exact windup and release sequence",
              [(row["phase"], bool(int(row["flags"]) & 1024)) for row in cues] == expected)
        check(f"{hero} only one payment", len(rows(server, f"QA_PAID case={hero}_hold skill={skill} ")) == 1)
        result = rows(server, f"QA_RESULT case={hero}_hold ")
        check(f"{hero} confirmed cooldown", len(result) == 1 and int(result[0]["cd"]) > 0)
    forms = rows(server, "QA_FORM case=ender_dragon_form ")
    check("both forms sampled", len(forms) == 4)
    if len(forms) == 4:
        sky, ground, ultimate, fly = forms
        check("sky weapon", sky["perched"] == "false" and abs(float(sky["range"]) - 7.4) < .001)
        check("ground weapon", ground["perched"] == "true" and abs(float(ground["range"]) - 3.1) < .001)
        check("double crystal", ultimate["id"] == "perch_cataclysm" and ultimate["crystals"] == "2")
        check("shared R", fly["id"] == "cloud" and 0 < int(fly["cd"]) < int(ultimate["cd"]))
    for skill in ("landed_jaws", "seam", "perch_cataclysm"):
        check(f"cast {skill}", len(rows(server, f"QA_PAID case=ender_dragon_form skill={skill} ")) == 1)
        check(f"mesh {skill}", any(int(r["faces"]) > 0 for r in rows(client, f"QA_FX hero=ender_dragon skill={skill} ")))
    put(out / "probe_checks.json", json.dumps(checks, indent=2))
    assert all(checks.values()), [k for k, v in checks.items() if not v]


if __name__ == "__main__":
    prepare()
    run.execute(probe)
    verify()
