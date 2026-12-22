import json
import re
import sys

from prepare import ccwd, cwd, demo, out, put, read, volume_configured

slog = read(cwd / "qa-server.log")
clog = read(ccwd / "qa-client.log")
cases = json.loads(read(out / "cases.json"))
catalog = json.loads(
    read(demo / "resources/main/data/mobarena/mobarena/catalog/default.json")
)["professions"]
visible = {h for h, d in catalog.items() if not d.get("hidden", False)}
release = json.loads(read(demo / "resources/main/fabric.mod.json"))["version"]


def split(row):
    return dict(re.findall(r"([A-Za-z]+)=([^ ]*)", row))


def val(row, key):
    return float(row.get(key, -1))


def lines(data, prefix):
    return [s for s in data.splitlines() if prefix in s]


passlist = []
fail = []
record = []


def check(cond, k):
    (passlist if cond else fail).append(k)


def one(s, prefix):
    arr = lines(s, prefix)
    return split(arr[0]) if arr else {}


def verify(hero, k):
    case = f"{hero}_{k}"
    h = catalog[hero]
    slot = ("basic", "q", "w", "e", "r").index(k)
    skill = (
        "basic"
        if slot == 0
        else next(
            id
            for id, v in h["skills"].items()
            if v.get("trigger") == "cast" and v.get("slot") == slot
        )
    )

    def ok(cond, description):
        check(cond, case + ": " + description)

    ready = one(slog, "QA_READY case=" + case + " ")
    result = one(slog, "QA_RESULT case=" + case + " ")
    cue = [split(row) for row in lines(slog, "QA_CUE case=" + case + " ")]
    marker = "AIM_OP stage " + case + ";"
    idx = clog.find(marker)
    if idx < 0:
        ok(False, "stage marker")
        return
    win = clog[idx:].split("AIM_OP stage result", 1)[0]
    inv = one(win, "QA_INV ")
    ok(
        ready.get("hero") == hero
        and inv.get("hero") == hero
        and ready.get("id") == skill,
        "server & client hero selected",
    )
    ok(
        inv.get("visible") == "true" and val(inv, "count") == len(visible),
        "selected hero visible in synchronized roster",
    )
    ok(
        ready.get("levels") == "true"
        and val(ready, "rank") == (0 if not slot else 3 if slot == 4 else 5),
        "18 learned points; ultimate at levels 6/11/16; active rank",
    )
    ok(
        ready.get("cooldowns") == ready.get("resourceCosts") == "true",
        "cooldown and resource rules enabled",
    )
    expected = "".join(
        f"{i}:"
        + (
            "null"
            if i == 0 and h["weapon"].get("unarmed", False)
            else "mobarena:kit/" + hero + "/" + key
        )
        + ","
        for i, key in enumerate(("basic", "q", "w", "e", "r", "passive"))
    )
    ok(inv.get("slots") == expected, "hotbar basic/empty, Q, W, E, R & passive")
    actual = "null" if not slot else skill
    phases = [
        int(s["phase"]) for s in cue if s["skill"] == actual and s["hero"] == hero
    ]
    serials = {v.get("serial") for v in cue if v.get("skill") == actual}
    clips = [
        x["clip"]
        for x in map(split, lines(win, "QA_CLIP hero="))
        if x.get("serial") in serials
    ]
    ok(
        bool(
            lines(
                win,
                "QA_OUTFIT hero="
                + hero
                + " actor="
                + ready.get("source", "none")
                + " ",
            )
        ),
        "costume submitted on player avatar",
    )
    fx = [split(s) for s in lines(win, "QA_FX hero=" + hero + " skill=" + skill + " ")]
    images = [
        s.name
        for s in sorted((ccwd / "screenshots").glob(case + "_*.png"))
        if s.stat().st_size > 10000
    ]
    ok(
        3 in phases or (not slot and 7 in phases),
        "server released skill" if slot else "server released basic",
    )
    ok(
        clips and all(s.startswith(hero + "/") for s in clips),
        "client played hero-specific animation",
    )
    if slot:
        press = one(win, "AIM_PRESS " + case + " ")
        up = one(win, "AIM_RELEASE " + case + " ")
        defn = h["skills"][skill]
        instant = not any(
            key in defn for key in ("area", "charge", "drag", "travel")
        ) and all(
            not (row.get("target") == "enemy" and row["type"] != "visual")
            and row["type"]
            not in (
                "dash",
                "recoil",
                "object",
                "terrain",
                "break_wall",
                "caravan_mount",
                "bodyguard_bond",
                "consume_summon_blast",
                "burrow_tunnel",
                "swap_decoy",
                "toxic_expunge_v20", "phantom_rend_rip", "magic_box_fate_call",
                "gunpowder_siphon_drain", "dragon_perch_cataclysm",
                "coin_toss",
                "alchemical_splash",
                "damage_store_release",
                "blink",
                "blink_strike",
            )
            for row in defn.get("effects", [])
        )
        if defn.get("input") == "aimed":
            instant = False
        ok(
            press.get("handled") == up.get("handled") == "true"
            and val(press, "preview") == (0 if instant else slot + 1),
            "client key release handled with instant-self or aimed preview",
        )
        costs = [
            split(s)
            for s in lines(slog, "QA_PAID case=" + case + " ")
            if "manual=true" in s
        ]
        expected_costs = [float(defn.get("cost", 0))]
        if case == "illusioner_w":
            bank = one(slog, "QA_CHARGES case=illusioner_w ")
            ok(val(bank, "available") == 0 and val(bank, "max") == 2
               and val(bank, "next") == val(result, "cd") > 0, "both sentinels spent and recharging")
            expected_costs *= 2
        elif defn.get("charges", {}).get("max", 1) >= 2:
            expected_costs.append(expected_costs[0])
        elif defn.get("recast", {}).get("count", 1) >= 2:
            expected_costs.append(0)
        ok(
            len(costs) == len(expected_costs)
            and all(row.get("skill") == skill and abs(val(row, "minus") - expected) < .001
                    for row, expected in zip(costs, expected_costs)),
            "each charge pays the authored cost, linked recasts are free",
        )
        expected_state = {"camel_husk_w": "passenger", "endermite_w": "carried",
                          "evoker_r": "pact", "iron_golem_w": "bond", "zombie_q": "plague"}.get(case)
        if expected_state:
            ok(one(slog, "QA_STATE case=" + case + " ").get(expected_state) == "true",
               "confirmed server state " + expected_state)
        if case == "breeze_w":
            reflect = one(slog, "QA_REFLECT case=" + case + " ")
            ok(val(reflect, "loss") == 0 and val(reflect, "returned") > 0,
               "the projectile was reflected back to its shooter")
        if case == "evoker_r":
            fatal = one(slog, "QA_FATAL case=" + case + " ")
            ok(fatal.get("grace") == "true" and val(fatal, "hp") > 1,
               "lethal hit consumed the totem and granted healing and immunity")
        if case == "iron_golem_w":
            share = one(slog, "QA_SHARE case=" + case + " ")
            ok(val(share, "loss") > 0 and val(share, "absorbed") > 0,
               "the guard and the ally shield both took part of the hit")
        if case == "magma_cube_r":
            fatal = one(slog, "QA_FATAL case=" + case + " ")
            follow = one(slog, "QA_FOLLOWUP case=" + case + " ")
            ok(fatal.get("split") == "true" and val(fatal, "cores") == 3 and val(fatal, "hp") == 1,
               "lethal hit created three cores")
            ok(follow.get("split") == "false" and .479 <= val(follow, "ratio") <= .50
               and 145 <= val(follow, "cooldown") <= 150,
               "surviving cores restored health and put rebirth on cooldown")
        if case == "piglin_e":
            ok(one(slog, "QA_FOLLOWUP case=" + case + " ").get("ricochet") == "true",
               "weapon hit triggered the coin and armor break")
        retry = one(win, "QA_REPEAT case=" + case + " ")
        ok(
            retry.get("down") == "true"
            and retry.get("up") == "true"
            and len(
                {
                    v["serial"]
                    for v in cue
                    if v.get("phase") == "3"
                    and v.get("skill") == skill
                    and not int(v.get("flags", "0")) & 1024
                }
            )
            == len(expected_costs),
            "second press releases only a stored charge or a valid recast",
        )
        if defn.get("cost", 0) > 0:
            poor = one(slog, "QA_POOR case=" + case + " ")
            ok(
                poor.get("accepted") == "false"
                and val(poor, "cd") == 0
                and "QA_SHORTAGE case=" + case + " " in slog,
                "insufficient resource prevented original cast without consuming cooldown",
            )
        if case in (
            "witch_w",
            "witch_r",
            "zombie_nautilus_w",
            "zombie_villager_w",
            "zombie_villager_r",
        ):
            ok(
                val(one(slog, "QA_FRIEND case=" + case + " "), "hp") > 200,
                "injured ally regained health",
            )
        if case in ("shulker_e", "camel_husk_w", "iron_golem_w", "zombie_villager_e"):
            ok(
                val(one(slog, "QA_FRIEND case=" + case + " "), "shield") > 0,
                "injured ally gained a shield",
            )
        lock = one(slog, "QA_LOCKED case=" + case + " ")
        ok(
            lock.get("accepted") == "false"
            and val(lock, "rank") == val(lock, "cd") == val(lock, "minus") == 0,
            "unlearned skill rejected without cost or cooldown",
        )
        if case in ("witch_w", "witch_r", "husk_q"):
            ok(
                any(
                    split(s)["target"] == ready["source"] and val(split(s), "gain") > 0
                    for s in lines(slog, "QA_HEAL case=" + case + " ")
                ),
                "caster recovered health",
            )
        if case in ("bogged_e", "illusioner_e", "stray_q", "stray_e"):
            before = one(slog, "QA_MARK case=" + case + " ")
            after = one(slog, "QA_CONSUMED case=" + case + " ")
            ok(before.get("key") == after.get("key") and val(before, "before") > 0
               and val(after, "after") == 0 and val(result, "dmg") > 0,
               "the caster's own marks detonated and were consumed")
        if case == "stray_r":
            enemy = one(slog, "QA_ENEMY case=stray_r ")
            frozen = one(slog, "QA_FROZEN case=stray_r ")
            ok(enemy.get("active") == "true" and frozen.get("rooted") == "true"
               and val(frozen, "stacks") == 3 and 0 < val(frozen, "hp") < val(enemy, "hp"),
               "frost chain passed a non-hero and rooted the enemy hero at three stacks")
        if case == "illusioner_r":
            ally = one(slog, "QA_ALLY case=illusioner_r ")
            box = one(slog, "QA_BOX case=illusioner_r ")
            landing = one(slog, "QA_FRIEND case=illusioner_r ")
            ok(ally.get("active") == box.get("held") == box.get("protected") == "true"
               and landing.get("held") == "false" and val(landing, "distance") > 4 and val(result, "dmg") > 0,
               "protected a teammate, launched them and hit the target near their landing")
        if case == "charged_creeper_e":
            ok(val(result, "shield") > 0, "standing within the delayed bolt granted a shield")
        if case in ("creeper_r", "charged_creeper_r"):
            ok(val(result, "move") > 1, "ultimate landed away from the cast origin")
        if case == "husk_q":
            mark = one(slog, "QA_GRIEVOUS case=" + case + " ")
            ok(
                val(mark, "active") > 0 and val(mark, "preDamage") > 0,
                "basic attack applied grievous before conditional skill heal",
            )
        if case == "evoker_w":
            ok(
                len(lines(slog, "QA_SUMMON case=" + case + " "))
                == 2,
                "expected companions created",
            )
        if any(
            e["type"] in ("damage", "blink_strike", "skewer_toss", "sky_abduct", "soul_tether_duel",
                          "damage_store_release", "alchemical_splash", "parasite_attach", "corpse_infect",
                          "ricochet_slug_shot", "solar_cone_barrage", "pierce_stack_transfer",
                          "mirror_sentinel_patrol", "terrify_hiss_strike", "gunpowder_siphon_drain",
                          "creeper_crowstorm_ambush", "frenzied_thunder_maul", "sky_splitter_bolt",
                          "stormbringer_leap") and not e.get("condition")
            for e in defn.get("effects", [])
        ):
            ok(val(result, "dmg") > 0, "damaging skill hit targeted dummy")
        ok(val(result, "cd") > 0, "skill went on cooldown")
        ok(
            any(val(x, "faces") > 0 for x in fx),
            "native mesh renderer submitted geometry",
        )
        ok(case + "_preview.png" in images, "client preview screenshot")
    else:
        ok(
            1 in phases
            and one(slog, "QA_TAP case=" + case + " ").get("windup") == "true",
            "basic attack entered windup",
        )
        ok(val(result, "dmg") > 0, "basic attack damaged target")
    ok(len(images) >= 5, "native screenshot sequence")
    record.append(
        {
            "case": case,
            "hero": hero,
            "skillId": skill,
            "slot": slot,
            "phases": phases,
            "clips": clips,
            "stages": sorted({x["stage"] for x in fx}),
            "maxFaces": max((int(x["faces"]) for x in fx), default=0),
            "payments": [
                split(v)
                for v in lines(slog, "QA_PAID case=" + case + " ")
                if "manual=true" in v
            ],
            "heals": [
                round(val(split(v), "gain"), 3)
                for v in lines(slog, "QA_HEAL case=" + case + " ")
            ],
            "friend": one(slog, "QA_FRIEND case=" + case + " "),
            "rank": val(ready, "rank"),
            "remainingCooldown": val(result, "cd"),
            "travel": round(val(result, "move"), 2),
            "dummyHPDelta": round(val(result, "dmg"), 3),
            "shield": round(val(result, "shield"), 3),
            "screenshots": images,
        }
    )


for h, k in cases:
    verify(h, k)
errors = [
    s[:340]
    for s in (slog + clog).splitlines()
    if (
        "/ERROR]" in s
        and "Failed to retrieve profile key pair" not in s
        or "/FATAL]" in s
        or "Exception in thread" in s
        or "java.lang.IllegalStateException:" in s
    )
]
check(not errors, "no non-authentication errors")
check(
    "ArenaPreview joined" in slog
    and "All dimensions are saved" in slog
    and "Stopping!" in clog,
    "login and graceful shutdown",
)
check(volume_configured(), "isolated client master volume")
check(
    "mobarena " + release in slog and "mobarena " + release in clog,
    "matching Fabric versions",
)
check(len(visible) == 52, "visible roster count")
stats = {
    "version": release,
    "selected": len({h for h, k in cases}),
    "visible": len(visible),
    "cases": len(cases),
    "passed": len(passlist),
    "failed": len(fail),
    "errors": errors,
    "shotCount": sum(len(x["screenshots"]) for x in record),
}
put(out / "summary.json", json.dumps(stats, ensure_ascii=False, indent=2))
put(
    out / "checks.json",
    json.dumps(
        {"summary": stats, "failed": fail, "checks": passlist, "actions": record},
        ensure_ascii=False,
        indent=2,
    ),
)
print(stats)
for line in fail[:75]:
    print("FAIL:", line)
print(
    "No direct hit (includes self/team buffs, summons & movements)",
    [v["case"] for v in record if v["dummyHPDelta"] == 0],
)
page = [
    """<!doctype html><meta charset="UTF-8"><title>技能实测</title><style>body{font:16px system-ui;background:#10202e;color:#f6e0b2}section{padding:4px 0 14px;display:flex;flex-flow:row wrap;gap:4px}a{width:24%;text-decoration:none;color:#adcede}img{width:100%;display:block}h2{position:sticky;top:0;background:#10202e;padding:6px;font-size:18px}main{max-width:2210px;margin:auto}</style><main>"""
]
for r in record:
    h = catalog[r["hero"]]
    name = "普攻" if r["slot"] == 0 else h["skills"][r["skillId"]]["name"]
    page.append(f"<h2>{h['name']}　{name}　{r['case']}</h2><section>")
    for f in sorted(r["screenshots"], key=lambda n: 0 if "preview" in n else 1):
        img = "runtime/client/screenshots/" + f
        page.append(
            f'<a target="_blank" href="{img}"><img loading="lazy" src="{img}" alt="{f}">{f}</a>'
        )
    page.append("</section>")
page.append("</main>")
put(out / "frames.html", "".join(page))
if fail:
    sys.exit(1)
