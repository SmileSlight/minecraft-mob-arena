"""Exercise the real Rift draft, spells, rune stats, shop, gear callbacks and sound resources at 30% master volume.

From the repo root, after compiling both sides:
py -3.11 -B fullmod/tools/qa_v14/season.py qa21 --eula fullmod/run/server/eula.txt --build target/v21/build
Use a fresh run name each time. The isolated copy and logs stay in target/v14/qa/<name>.
"""

import json
import re
import time

import run
from prepare import after, args, ccwd, compile, out, prepare, put, read, script, source, volume_configured


def instrument():
    room = after(
        source("MatchRoom.java"),
        "    String act(ServerPlayer player, String action, String value) {",
        """        if ("season".equals(action) && "ArenaPreview".equals(player.getScoreboardName())
                && contains(player.getUUID()) && HeroKit.op(player)) {
            qaSeason(player, value);
            dirty = true;
            return "";
        }""",
    )
    room = after(room, "    boolean active() { return phase.equals(\"playing\"); }", read(script / "season.java.inc"))
    # The fixture only edits the isolated round. Keep the production page lock and player saves intact.
    pages = after(source("MatchRunes.java"), "final class MatchRunes {", """
    void qaPair(ServerPlayer player, List<String> pair) {
        if (!SummonerBook.valid(pair)) throw new IllegalArgumentException("Bad QA pair");
        pages.get(player.getUUID()).spells = pair;
    }""")
    # Reads during a cast can bind the same gear again. Hold a stable virtual time across these reads.
    gear = after(source("Gear.java"), "final class Gear {", "    long qaAdvance;")
    gear = after(gear, "        now = ArenaServer.now(player);", "        now += qaAdvance;")
    compile("Server", [put(out / "MatchRoom.java", room), put(out / "MatchRunes.java", pages),
                       put(out / "Gear.java", gear)])
    client = after(
        source("MatchClient.java"), "    private MatchClient() {}",
        "    private static int qaGearTime = -1;\n" + read(script / "client.java.inc"),
    )
    client = after(
        client,
        "        MatchFog.init();",
        "        ClientTickEvents.END_CLIENT_TICK.register(MatchClient::aimTick);",
    )
    client = after(
        client,
        "        snapshot = next;",
        """        if (!playing()) {
            System.out.println("QA_SEASON_PHASE " + phase + " progress=" + next.get("progress")
                    + " bots=" + next.get("bots") + " message=" + next.get("message") + " error=" + next.get("mapError"));
            if (phase.equals("runes")) {
                var page = next.getAsJsonObject("runes");
                System.out.println("QA_SEASON_DRAFT code=" + page.get("code").getAsString() + " spells=" + page.get("spells"));
            }
        } else {
            var gear = ClientStats.gear(next);
            var slots = next.getAsJsonArray("equipment");
            System.out.println("QA_SEASON_PHASE playing hero=" + SkeletonClient.hero() + " slots=" + slots
                    + " boots=" + gear.boots() + " task=" + !gear.laneTask().isEmpty());
            if (gear.bootSlot() && gear.boots().equals("berserker") && !gear.laneTask().isEmpty()
                    && !gear.detail("luden").isEmpty() && slots.size() == 6
                    && slots.toString().contains("luden") && slots.toString().contains("zhonya")) {
                int seconds = next.get("time").getAsInt();
                if (qaGearTime == -1) {
                    qaGearTime = seconds;
                    System.out.println("QA_SEASON_CLIENT_GEAR synchronized");
                } else if (qaGearTime >= 0 && seconds >= qaGearTime + 4) {
                    qaGearTime = -2;
                    System.out.println("QA_SEASON_AFTER_STASIS");
                }
            }
        }""",
    )
    compile("Client", [put(out / "MatchClient.java", client), script / "QuietWindow.java"])


def wait(token, timeout=20, *, client=False):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        server, game = run.log(run.slog), run.log(run.clog)
        for line in (server + "\n" + game).splitlines():
            if "QA_SEASON_FAIL" in line or "QA_SEASON_PHASE result " in line or "/FATAL]" in line:
                raise RuntimeError(line)
        if run.p.poll() is not None or run.c.poll() is not None:
            raise RuntimeError("Process exited while waiting for " + token)
        if token in (game if client else server):
            print(token, flush=True)
            return
        time.sleep(.15)
    raise RuntimeError(f"Timeout on {token}, see {run.slog} and {run.clog}")


def probe(hero, _):
    run.op("qa_audio")
    wait("QA_SEASON_CLIENT_AUDIO ", client=True)
    run.op("create rift")
    wait("QA_SEASON_PHASE lobby progress=100", 220, client=True)
    run.op("bots on")
    wait("QA_SEASON_PHASE lobby progress=100 bots=true", client=True)
    run.act(">lane bot\n>start")
    wait("QA_SEASON_PHASE ban ", client=True)
    run.op("ban")
    wait("QA_SEASON_PHASE pick ", client=True)
    run.op("pick " + hero)
    wait("QA_SEASON_PHASE runes ", client=True)
    # The screen clears its clickable regions until the next render after each click.
    # Select Barrier and Smite through the same Q/E grid as a player, then swap both ways.
    run.act("wait .9\n>qa_draft 55 214\nwait .3\n>qa_draft 46 321")
    wait('spells=["barrier","heal"]', client=True)
    run.act("wait .3\n>qa_draft 178 367")
    wait('spells=["barrier","smite"]', client=True)
    run.act("wait .3\n>qa_draft 112 214")
    wait('spells=["smite","barrier"]', client=True)
    run.act("wait .3\n>qa_draft 112 214")
    # Move the recommended page's secondary path to Inspiration, then pick Time Warp
    # and Cosmic Insight. Avoid adaptive shards that would change AD/AP while shopping.
    for pos, code in (("723 105", "012004201100"), ("625 199", "012004220100"),
                      ("541 242", "012004021100"), ("625 340", "012004021110")):
        run.act("wait .3\n>qa_draft " + pos)
        wait('QA_SEASON_DRAFT code=' + code + ' spells=["barrier","smite"]', client=True)
    run.act("wait .5\n>shot season_runes\nwait .3\n>qa_draft 672 430")
    wait("QA_SEASON_PHASE playing hero=skeleton ", 50, client=True)
    run.act(">camera 24\nwait .5\n>qa_listen")
    run.op("season start")
    wait("QA_SEASON_START ")
    wait("QA_SEASON_PLAY_BASIC ", client=True)
    run.op("buy doran_blade")
    wait('slots=["doran_blade"', client=True)
    run.op("season gear")
    wait("QA_SEASON_ACTIVE ")
    wait("QA_SEASON_PLAY_SKILL ", client=True)
    run.op("qa_unlisten")
    wait("QA_SEASON_CLIENT_GEAR synchronized", client=True)
    run.op("shot season_gear")
    wait("QA_SEASON_AFTER_STASIS", client=True)
    run.op("season recover")
    wait("QA_SEASON_RECOVER ")
    run.op("qa_shop")
    wait("QA_SEASON_CLIENT_SHOP open", client=True)
    run.act("wait .6\n>qa_gear_drag 1 4")
    wait('slots=["luden","","banshee","morello","zhonya",""]', client=True)
    run.act("wait .3\n>qa_gear_drag 4 0")
    wait('slots=["zhonya","","banshee","morello","luden",""]', client=True)
    run.act("wait .5\n>shot season_shop\nwait .3\n>esc")
    run.op("season slots")
    wait("QA_SEASON_SLOTS ")
    run.op("season spells")
    wait("QA_SEASON_CLEANSE ")
    run.op("season travel")
    wait("QA_SEASON_TELEPORT ")
    run.act(">leave\nwait .8")
    wait("QA_SEASON_PHASE browser ", client=True)


def verify():
    server, client = run.log(run.slog), run.log(run.clog)
    errors = [line for line in (server + "\n" + client).splitlines() if (
        "QA_SEASON_FAIL" in line or "/FATAL]" in line or "Exception in thread" in line
        or "/ERROR]" in line and "Failed to retrieve profile key pair" not in line
        or "mobarena:" in line and re.search(r"unknown sound|does not exist|missing sound|empty sound", line, re.I)
    )]
    events = [line.split("QA_SEASON_", 1)[1] for line in (server + "\n" + client).splitlines()
              if "QA_SEASON_" in line and "QA_SEASON_PHASE" not in line]
    unique = dict.fromkeys(events)
    checks = {
        "closed": run.p.returncode == 0 and run.c.returncode == 0
                  and "All dimensions are saved" in server and "Stopping!" in client,
        "audioEnabled": volume_configured() and "QA_SEASON_CLIENT_AUDIO" in client and "audioEnabled=true" in client,
        "noErrors": not errors,
        "serverAudio": "QA_SEASON_SERVER_AUDIO events=1153 clips=1257 heroes=52" in server,
        "clientAudio": "QA_SEASON_CLIENT_AUDIO events=1153 clips=1257" in client,
        "mobaBasicPlayback": "QA_SEASON_PLAY_BASIC id=mobarena:skeleton.basic.release " in client,
        "mobaSkillPlayback": "QA_SEASON_PLAY_SKILL id=mobarena:skeleton.q.release " in client,
        "draftCapture": (ccwd / "screenshots/season_runes.png").is_file(),
        "spellSwap": 'spells=["smite","barrier"]' in client and
                     'QA_SEASON_DRAFT code=012004021110 spells=["barrier","smite"]' in client,
        "shopDrag": 'slots=["luden","","banshee","morello","zhonya",""]' in client and
                    'slots=["zhonya","","banshee","morello","luden",""]' in client,
        "gearSync": "QA_SEASON_CLIENT_GEAR synchronized" in client,
        "gearCapture": (ccwd / "screenshots/season_gear.png").is_file(),
        "shopCapture": "QA_SEASON_CLIENT_SHOP open" in client and (ccwd / "screenshots/season_shop.png").is_file(),
    }
    for name in ("PLAYING", "RUNES", "SUMMONERS", "XP", "START", "POTION", "SHOP", "LANE", "JUNGLE",
                 "SUPPORT", "SHIELD", "DAMAGE", "ACTIVE", "RECOVER", "SLOTS", "CLOCK",
                 "GHOST", "HEAL", "IGNITE", "EXHAUST", "CLEANSE", "FLASH", "HEXFLASH", "TELEPORT"):
        checks[name.lower()] = server.count("QA_SEASON_" + name + " ") == 1
    report = dict(checks=checks, events=list(unique), errors=errors)
    put(out / "season_checks.json", json.dumps(report, indent=2, ensure_ascii=False))
    print(json.dumps(checks), out / "season_checks.json", flush=True)
    return [k for k, v in checks.items() if not v]


if __name__ == "__main__":
    args.only = "skeleton_season"
    prepare(instrument)
    failed = ["missing run logs"]
    try:
        run.execute(probe, training=False)
    finally:
        if run.slog.is_file() and run.clog.is_file() and getattr(run, "c", None):
            failed = verify()
    assert not failed, failed
