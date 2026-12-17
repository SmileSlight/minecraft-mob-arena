"""Follow-up interactions using a copy of a prepared, isolated client and server."""

import json
import re
import shutil
import socket
import sys
import time

import run
from prepare import (
    after,
    args,
    base,
    ccwd,
    compile,
    cwd,
    demo,
    out,
    port,
    put,
    read,
)


def copy_snapshot():
    assert args.origin, "Indicate completed snapshot using --from NAME"
    origin = base / args.origin
    assert origin.resolve().parent == base and origin.is_dir() and not out.exists()
    with socket.socket() as s:
        s.bind(("127.0.0.1", port))
    out.mkdir()
    for name in ("launch.cfg", "runClient", "runServer"):
        config = (
            read(origin / name)
            .replace(str(origin), str(out))
            .replace(origin.as_posix(), out.as_posix())
        )
        assert (
            str(demo) in config
            and "ArenaTester" not in config
            and "25566" not in config
        )
        put(out / name, config)
    shutil.copytree(origin / "demo", demo)
    old = read(origin / "HubServer.java")
    hub = old
    # Training normally rejects every hostile attack on a trainee. Permit only the scripted
    # dummy attack on this private server while retaining the actual damage and shield path.
    hub = after(
        hub,
        "    static boolean allowDamage(LivingEntity target, DamageSource source) {",
        '        if(qaBody!=null && source.getEntity()==qaBody && target instanceof ServerPlayer p && "ArenaPreview".equals(p.getScoreboardName()) && qaCase.startsWith("camel_husk_"))return true;',
    )
    compile("Server", [put(out / "HubServer.java", hub)])
    ccwd.mkdir(parents=True)
    for name in ("eula.txt", "ops.json", "server.properties", "client/options.txt"):
        shutil.copy2(origin / "runtime" / name, cwd / name)


names = "giant_unmarked,giant_taunt,camel_husk_ally,camel_husk_solo,zombie_nautilus_clear,zombie_nautilus_slow"
results = []


def probe(hero, key):
    case = hero + "_" + key
    slot = 1 if key == "taunt" else -1
    run.act(f">train {hero}\nwait .38\n>esc\n>camera 16\n>stage {case};{slot};2.4")
    run.wait_for(run.p, run.slog, "QA_READY case=" + case + " ", 5)
    time.sleep(0.3)
    if key in ("ally", "slow", "clear"):
        run.act(">stage probeAlly\nwait .2")
    if key == "taunt":
        run.act(f">stage start\n>aim {case},3,2.4\nwait .18\n>up\nwait .41")
    elif key == "slow":
        run.act(">stage probeSlow\nwait .12")
    run.op("stage probeBefore")
    if key in ("ally", "solo"):
        run.act(f">stage probeHurt\nwait .28\n>shot {case}_shield\nwait .42")
    else:
        run.act(f">fire {case}\nwait 1.05")
    run.op("stage result")
    run.wait_for(run.p, run.slog, "QA_RESULT case=" + case + " ", 5)
    time.sleep(0.05)
    logs = run.log(run.slog).splitlines()

    def info(tag):
        row = next((s for s in logs if "QA_" + tag + " case=" + case + " " in s), "")
        return dict(re.findall(r"([A-Za-z]+)=([^ ]*)", row))

    def num(obj, k):
        return float(obj.get(k, "-1"))

    before = info("BEFORE")
    hit = info("HURT")
    after = info("RESULT")
    friend = info("FRIEND")
    paid = [s for s in logs if "QA_PAID case=" + case + " skill=passive " in s]
    checks = {
        "no_previous_shield": num(before, "shield") == 0,
        "passive_count": len(paid) == (0 if key == "unmarked" else 1),
    }
    if key in ("ally", "solo"):
        checks["actual_damage"] = (
            hit.get("accepted") == "true" and num(hit, "damage") > 0
        )
        amount = 72 + 0.02 * num(hit, "max")
        if key == "ally":
            checks["full_ally_shield"] = abs(num(friend, "shield") - amount) < 0.05
            checks["no_self_shield"] = num(after, "shield") == 0
        else:
            checks["half_solo_shield"] = abs(num(after, "shield") - 0.5 * amount) < 0.05
    else:
        checks["real_basic_damage"] = num(after, "dmg") > num(before, "preDamage") >= 0
        if hero == "giant":
            checks["own_taunt_present"] = before.get("taunt") == (
                "true" if key == "taunt" else "false"
            )
            expected = (125 + 0.06 * num(before, "max")) if key == "taunt" else 0
            checks["conditional_shield"] = abs(num(after, "shield") - expected) < 0.05
        if hero == "zombie_nautilus":
            checks["preexisting_slow"] = (num(before, "slow") > 0) == (key == "slow")
            expected = (36 + 0.10 * num(before, "AP")) if key == "slow" else 0
            checks["conditional_ally_heal"] = (
                abs(num(friend, "hp") - 200 - expected) < 0.05
            )
    summary = {
        "case": case,
        "checks": checks,
        "before": before,
        "hurt": hit,
        "result": after,
        "ally": friend,
    }
    results.append(summary)
    print(summary, flush=True)


if __name__ == "__main__":
    copy_snapshot()
    args.only = args.only or names
    assert set(args.only.split(",")) <= set(names.split(","))
    run.execute(probe)
    put(out / "reactions.json", json.dumps(results, ensure_ascii=False, indent=2))
    failed = [
        row["case"] + "/" + key
        for row in results
        for key, passed in row["checks"].items()
        if not passed
    ]
    print("checks:", sum(len(row["checks"]) for row in results), "failed:", failed)
    sys.exit(1 if failed else 0)
