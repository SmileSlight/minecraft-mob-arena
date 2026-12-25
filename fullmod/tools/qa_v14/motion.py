"""Exercise real avatar animation on a disposable Fabric pair.

From the repository root, after the normal Loom build on Windows:
py -3.11 -B fullmod/tools/qa_v14/motion.py motion01 --eula fullmod/run/server/eula.txt

Use a fresh case name. --heroes skeleton,pillager,ender_dragon selects a subset.
No process attaches to the user's client. The staging account, world, GLFW
window, application settings, probes, screenshots and logs are temporary.
"""

import json
import re
import time

import prepare as qa
import run

# The first click for each hero uses the server's training target. Extra casts
# use the same real client keys and camera-ray targeting as run.py.
SPELLS = {
    "skeleton": "qwer",
    "pillager": "qr",
    "skeleton_horse_rider": "r",
    "spider_jockey": "q",
    "zombie": "q",
    "illusioner": "q",
    "creeper": "q",
    "silverfish": "q",
    "stray": "q",
    "panda": "q",
    "shulker": "q",
    "slime": "w",
    "bee": "r",
    "bogged": "w",
    "charged_creeper": "e",
    "parched": "q",
    "ender_dragon": "qre",
}

# Use a fresh training selection for each test case, except for the grounded
# dragon, which must result from the in-game transformation.
CLOSEUP = {"skeleton", "pillager", "spider_jockey", "skeleton_horse_rider", "ender_dragon"}


def instrument():
    qa.training_instrumentation()
    mc = qa.read(qa.out / "MatchClient.java")
    mc = qa.before(mc, '                case "esc" ->', '''
                case "motion" -> MotionTrace.label = parts[1];
                case "walk" -> mc.options.keyUp.setDown(parts[1].equals("on"));
                case "salvoShot" -> {
                    var button = new net.minecraft.client.input.MouseButtonInfo(0, 0);
                    SkeletonClient.mouse(mc.getWindow().handle(), button, 1);
                    SkeletonClient.mouse(mc.getWindow().handle(), button, 0);
                }
''')
    mc = re.sub(r"long\[\] captureMs=\{[\d,]+};", "long[] captureMs={145,335};", mc)
    assert "captureMs={145,335};" in mc
    # Observe only the first material pass, after applying the animated pose,
    # including dragon welding and the pillager's procedural magazine state.
    renderer = qa.before(qa.source("MotionRenderer.java"), "            if (primary) MotionSockets.update(",
                         "            if (primary) MotionTrace.observe(pose.actor, pose.style, pose.action, lookup);")
    qa.compile("Client", [
        qa.put(qa.out / "MotionRenderer.java", renderer),
        qa.put(qa.out / "MotionTrace.java", qa.read(qa.script / "motion.java.inc")),
        qa.put(qa.out / "MatchClient.java", mc),
    ])


def setup():
    # Copy only sound settings to the disposable options file when available.
    # Never change the live file or Windows mixer.
    options = qa.mod / "run/client/options.txt"
    volume = {}
    if options.is_file():
        volume = dict(line.split(":", 1) for line in qa.read(options).splitlines()
                      if line.startswith("soundCategory_") and ":" in line)
    qa.QA_MASTER = run.QA_MASTER = float(volume.get("soundCategory_master", qa.QA_MASTER))
    qa.prepare(instrument)
    qa.put(qa.out / "motion_volume.json", json.dumps(qa.QA_MASTER))
    if volume:
        temp = qa.ccwd / "options.txt"
        lines = [s for s in qa.read(temp).splitlines() if s.split(":", 1)[0] not in volume]
        qa.put(temp, "\n".join([*lines, *(f"{k}:{v}" for k, v in volume.items()), ""]))
    catalog = json.loads(qa.read(qa.demo / "resources/main/data/mobarena/mobarena/catalog/default.json"))
    visible = [h for h, spec in catalog["professions"].items() if not spec.get("hidden")]
    assert len(visible) == 52
    if not qa.args.only:
        selected = qa.args.heroes.split(",") if qa.args.heroes else visible
        cases = [f"{h}_{k}" for h in selected for k in ("basic", *SPELLS.get(h, ""))]
        qa.args.only = ",".join(cases)


def aim(case, key, distance, hold=.21, delay=.95):
    run.act(f">motion {case}\n>aim {case},{2+'qwer'.index(key)},{distance}\nwait {hold}\n>up\nwait {delay}")


def exercise(hero, key):
    case = f"{hero}_{key}"
    slot = -1 if key == "basic" else "qwer".index(key)
    info = run.catalog[hero]
    distance = run.distanceFor(hero, slot, info)
    if slot < 0:
        distance = min(distance, .87 * info["weapon"]["range"])
    zoom = 17 if hero in {"ender_dragon", "skeleton_horse_rider", "giant"} else 12.5
    print(f"[{time.strftime('%H:%M:%S')}] {case}", flush=True)
    run.act(f">motion -\n>train {hero}\nwait .22\n>esc\n>camera {zoom}\n>stage {case};{slot};{distance}")
    run.wait_for(run.p, run.slog, f"QA_READY case={case} ", 5)
    run.act(f"wait .15\n>inventory\n>motion {case}\nwait .10")
    if slot < 0:
        run.op("fire " + case)
        time.sleep(.65)
        if hero == "pillager":
            run.act("wait 1.85\n>shot pillager_fourth\nwait 1.65\n>shot pillager_reload")
        if hero in CLOSEUP:
            run.act(f">stage result\nwait .14\n>motion {hero}_walk\n>walk on\nwait .55\n>shot {hero}_walk\n>walk off\nwait .20")
        else:
            run.op("stage result")
    else:
        run.op("stage start")
        if case == "ender_dragon_r":
            run.act(f">aim {case},5,2\nwait .2\n>move 7.1\nwait .2\n>up\nwait 1.20")
        elif case == "pillager_r":
            aim(case, key, distance, delay=1.0)
            for i in range(4):
                run.act(f">salvoShot\nwait .22\n>shot salvo_{i+1}\nwait .58")
            run.act("wait .20\n>shot salvo_stow\nwait .72")
        elif case == "ender_dragon_e":
            run.op("stage form")
            aim(case, "e", 3, delay=1.2)
            run.act(">stage form\n>shot grounded_idle")
            aim("grounded_bite", "q", 2, delay=1.1)
            aim("grounded_gust", "w", 2, delay=1.15)
            aim("grounded_altar", "r", 2, delay=1.55)
            # Ender Dragon E form-shift cooldown is 7.5s since 0.23.0; let it finish before rising.
            run.act("wait 2.2")
            aim("grounded_rise", "e", 2, delay=1.25)
            run.act(">stage form\n>shot back_to_sky")
        else:
            hold = .80 if case in ("stray_q", "silverfish_q", "panda_q", "skeleton_horse_rider_r") else .21
            aim(case, key, distance, hold, delay=1.40 if case == "bee_r" else .95)
        run.op("stage result")
    run.wait_for(run.p, run.slog, f"QA_RESULT case={case} ", 5)


def rows(log, prefix):
    return [dict(re.findall(r"(\w+)=([^ ]+)", line)) for line in log.splitlines() if prefix in line]


def verify():
    qa.QA_MASTER = json.loads(qa.read(qa.out / "motion_volume.json"))
    server, client = qa.read(run.slog), qa.read(run.clog)
    cases = json.loads(qa.read(qa.out / "cases.json"))
    records = rows(client, "QA_MOTION case=")
    screenshots = {f.stem for f in (qa.ccwd / "screenshots").glob("*.png") if f.stat().st_size > 2000}
    checks, actions = {}, {}

    def check(name, result):
        checks[name] = bool(result)
        if not result:
            print("FAIL", name, flush=True)

    def sample(case, style):
        sampled = [r for r in records if r["case"] == case and r["style"] == style and int(r["joints"]) >= 2]
        actions[case] = sorted(set(r["clip"] for r in sampled))
        check(f"{case} fitted pose", bool(sampled))
        check(f"{case} nonstatic", len({s["motion"] for s in sampled}) > 1)
        check(f"{case} screenshot", case in screenshots if case.endswith("_walk")
              else {case+"_1", case+"_2"} <= screenshots)
        return sampled

    check("preserved audio and clean shutdown", qa.volume_configured()
          and "All dimensions are saved" in server and "Stopping!" in client)
    errors = [s for s in (client + server).splitlines()
              if ("/ERROR]" in s and "Failed to retrieve profile key pair" not in s)
              or "/FATAL]" in s or "Exception in thread" in s or "QA_MOTION_MISSING" in s]
    check("no runtime errors", not errors)
    for hero, key in cases:
        case = f"{hero}_{key}"
        seen = sample(case, hero)
        ready = rows(server, f"QA_READY case={case} ")
        cue = rows(server, f"QA_CUE case={case} hero={hero} ")
        section = client.split(f"AIM_OP stage {case};")[-1].split("AIM_OP stage result")[0]
        check(f"{case} roster", len(ready) == 1 and ready[0]["hero"] == hero
              and f"QA_INV hero={hero} count=52 visible=true" in section)
        if key == "basic":
            check(f"{case} server attack", any(c["phase"] == "1" for c in cue)
                  and any(c["skill"] == "null" and c["phase"] in ("3", "7") for c in cue))
            attack = [r for r in seen if r["source"] == "basic" and (
                r["skill"] == "attack" or r["clip"].startswith(("attack", "crit"))
                or r["clip"] in ("hip", "last", "slide_attack", "flurry"))]
            check(f"{case} attack pose", bool(attack))
            if hero == "pillager":
                check("pillager four-shot sequence", {"attack", "hip", "last", "reload"} <= set(actions[case]))
            if hero in CLOSEUP:
                walk = sample(f"{hero}_walk", hero)
                check(f"{hero} walking", any(r["clip"] in ("walk", "move", "glide_slow", "sprint") for r in walk))
        else:
            skill = ready[0]["id"] if ready else ""
            check(f"{case} server skill", any(c["skill"] == skill and c["phase"] == "3" for c in cue))
            check(f"{case} cast pose", any(r["source"] == skill and r["skill"] == skill
                                           for r in seen))
            if case == "pillager_r":
                check("pillager salvo shots", len({c["serial"] for c in cue
                      if c["skill"] == skill and c["phase"] == "7"}) == 4)
                check("pillager cannon sequence", {"deploy", "aim", "fire", "finale", "stow"} <= set(actions[case]))
    if ["ender_dragon", "e"] in cases:
        forms = rows(server, "QA_FORM case=ender_dragon_e ")
        check("dragon sky to ground and back", [f["perched"] for f in forms] == ["false", "true", "false"])
        for suffix, key in [("bite", "q"), ("gust", "w"), ("altar", "r"), ("rise", "e")]:
            seen = sample("grounded_"+suffix, "ender_dragon_grounded")
            check("grounded "+key, any(r["clip"].startswith(key) for r in seen))
    report = {
        "version": json.loads(qa.read(qa.demo / "resources/main/fabric.mod.json"))["version"],
        "heroes": len({h for h, _ in cases}),
        "forms": sorted({r["style"] for r in records if int(r["joints"]) >= 2}),
        "cases": len(cases),
        "screenshots": len(screenshots),
        "checks": len(checks),
        "failures": [k for k, v in checks.items() if not v],
        "errors": errors[:15],
        "actions": actions,
        "results": checks,
    }
    qa.put(qa.out / "motion_checks.json", json.dumps(report, indent=2, ensure_ascii=False))
    print({k: v for k, v in report.items() if k not in ("results", "actions")}, flush=True)
    assert all(checks.values()), report["failures"]


if __name__ == "__main__":
    setup()
    run.execute(exercise)
    verify()
