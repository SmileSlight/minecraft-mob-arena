"""Run the isolated 19-hero exercise. Use report.py to check the resulting logs."""

import ctypes
import json
import socket
import subprocess
import time
from ctypes import wintypes as w
from subprocess import CREATE_NO_WINDOW, DEVNULL, PIPE, STDOUT, Popen

from prepare import args as settings
from prepare import (
    QA_MASTER,
    base,
    bin,
    ccwd,
    cwd,
    demo,
    heroes,
    out,
    port,
    prepare,
    put,
    read,
    volume_configured,
)


def args(role):
    return [
        bin / "java.exe",
        "-Xmx3000m",
        "-Duser.language=en",
        "-XX:ActiveProcessorCount=5",
        f"-Dfabric.dli.config={out}/launch.cfg",
        "-Dfabric.dli.env=" + role.lower(),
        "-Dfabric.dli.main=net.fabricmc.loader.impl.launch.knot.Knot" + role,
        "@" + str(out / ("run" + role)),
        "net.fabricmc.devlaunchinjector.Main",
    ]


def windows(pid, closing=False):
    u = ctypes.windll.user32

    @ctypes.WINFUNCTYPE(w.BOOL, w.HWND, w.LPARAM)
    def window(hwnd, lp):
        val = w.DWORD()
        u.GetWindowThreadProcessId(hwnd, ctypes.byref(val))
        if val.value == pid and (closing or u.IsWindowVisible(hwnd)):
            name = ctypes.create_unicode_buffer(256)
            u.GetWindowTextW(hwnd, name, 255)
            if "Minecraft" in name.value:
                if closing:
                    u.PostMessageW(hwnd, 0x10, 0, 0)
                else:
                    u.ShowWindowAsync(hwnd, 0)
        return True

    u.EnumWindows(window, 0)


def send(s):
    p.stdin.write((s + "\n").encode())
    p.stdin.flush()


slog = cwd / "qa-server.log"
clog = ccwd / "qa-client.log"


def log(path):
    return path.read_text("utf8", errors="replace")


def wait_for(proc, path, word, limit):
    end = time.monotonic() + limit
    while time.monotonic() < end:
        if proc.poll() is not None:
            raise RuntimeError(f"exited {proc.pid}:{proc.returncode} before {word}")
        if proc is c:
            windows(c.pid)
        if word in log(path):
            return
        time.sleep(0.065 if limit <= 10 else 0.25)
    raise RuntimeError(f"timeout waiting for {word}")


def op(command):
    fp = ccwd / "probe.txt"
    tmp = ccwd / "probe.tmp"
    tmp.write_text(command, encoding="utf8")
    tmp.replace(fp)
    for _ in range(400):
        if not fp.exists():
            return
        if c.poll() is not None or p.poll() is not None:
            raise RuntimeError(f"client or server exited on {command}")
        time.sleep(0.015)
    raise RuntimeError(f"timeout on {command}")


def act(lines):
    for m in lines.splitlines():
        if m.startswith(">"):
            op(m[1:])
        elif m.startswith("wait "):
            time.sleep(float(m[5:]))
        else:
            send(m)


def distanceFor(hero, slot, h):
    if slot < 0:
        return 4.7 if h["weapon"]["mode"] == "ranged" else 1.95
    dist = {
        "shulker": [5, 4.7, 2.6, 4.3],
        "endermite": [2.2, 3.7, 4.2, 4.9],
        "phantom": [4, 4, 5, 5],
        "piglin": [5, 3, 4.4, 4],
        "breeze": [4.7, 2.2, 3.35, 4],
        "creaking": [3.1, 2, 3.5, 2.8],
        "evoker": [4.4, 4.1, 2.5, 4.7],
        "vex": [3.35, 2.5, 2.35, 4.3],
        "illusioner": [5, 4.2, 2.1, 4.5],
        "witch": [4, 2.15, 2.15, 3.0],
        "bogged": [5.2, 4, 2.5, 4.2],
        "parched": [5.45, 4.2, 1.8, 4.8],
        "creeper": [4.5, 4.2, 1.95, 2.0],
        "charged_creeper": [1.9, 3.1, 1.95, 4.0],
        "ender_dragon": [4.8, 3.6, 4.0, 4.8],
        "stray": [5.0, 3.1, 3.9, 4.2],
        "vindicator": [2.2, 3.4, 2.45, 2.8],
        "husk": [2.5, 3.9, 2.4, 2.3],
        "hoglin": [2.4, 2.2, 4.2, 4.8],
        "zoglin": [2.55, 2.6, 4.5, 2.5],
        "giant": [3.5, 2.6, 4.2, 4.8],
        "zombie_villager": [4.45, 4.35, 3, 4.45],
        "camel_husk": [3.8, 2.7, 2.3, 4.5],
        "zombie_horse": [2.3, 3.85, 2.15, 2.20],
        "zombie_nautilus": [4.85, 4.45, 2.8, 4.35],
    }.get(hero, [2.15, 2.1, 2.3, 2.3])[slot]
    return dist


def check_case(hero, k):
    slot = ("basic", "q", "w", "e", "r").index(k) - 1
    case = hero + "_" + k
    h = catalog[hero]
    distance = distanceFor(hero, slot, h)
    zoom = settings.zoom or (
        16
        if hero
        in (
            "zombie_nautilus",
            "giant",
            "shulker",
            "breeze",
            "camel_husk",
            "zombie_horse",
            "witch",
            "parched",
            "evoker",
            "bogged",
        )
        else 14.35
    )
    print(f"[{time.strftime('%H:%M:%S')}] {case}: ", end="", flush=True)
    act(
        f">train {hero}\nwait .32\n>esc\n>camera {zoom}\n>stage {case};{slot};{distance}"
    )
    wait_for(p, slog, "QA_READY case=" + case + " ", 5)
    time.sleep(0.29)
    op("inventory")
    if slot < 0:
        op("fire " + case)
        time.sleep(1.1)
    else:
        if case in ("husk_q", "bogged_e", "illusioner_e", "stray_q", "stray_e"):
            act(">stage basic\nwait .70")
        if case == "stray_q":
            act(f">stage start\n>aim {case},2,{distance}\nwait .87\n>shot {case}_preview\n>up")
        elif case == "ender_dragon_r":
            act(f">stage start\n>aim {case},5,2\nwait .18\n>move 7.1\nwait .2\n>shot {case}_preview\n>up")
        else:
            act(f">stage start\n>aim {case},{slot + 2},{distance}\nwait .19\n>shot {case}_preview\n>up")
        time.sleep(0.96)
        op("stage observe")
        op("repeat")
        if case == "illusioner_w":
            # Both sentinels have been spent. A third request must be rejected.
            act("wait .5\n>repeat")
        # The passenger gains the shield on dismount at 2.2s.
        duration = max(settings.duration, {
            "creeper_q": 2.6, "creeper_w": 2.6, "creeper_r": 5.8, "charged_creeper_r": 2.5,
            "illusioner_r": 2.7, "charged_creeper_e": 2.4, "bogged_w": 3.7, "parched_r": 3.4,
            "camel_husk_w": 2.75, "magma_cube_r": 4.0, "piglin_e": 2.1,
        }.get(case, 0))
        time.sleep(max(0.42, duration - 0.96))
    op("stage result")
    wait_for(p, slog, "QA_RESULT case=" + case + " ", 5)
    print(
        next(
            s.split("QA_RESULT ")[1]
            for s in log(slog).splitlines()
            if "QA_RESULT case=" + case + " " in s
        ),
        flush=True,
    )


def execute(case_fn=check_case, *, training=True):
    global p, c, catalog
    assert (
        out.resolve().parent == base
        and cwd.resolve() == out / "runtime"
        and ccwd.resolve() == cwd / "client"
        and (cwd / "isolated-v14").resolve() == cwd / "isolated-v14"
    )
    assert {
        "server-ip=127.0.0.1",
        "server-port=" + str(port),
        "level-name=isolated-v14",
        "enable-rcon=false",
    } <= set(read(cwd / "server.properties").splitlines())
    assert volume_configured()
    assert "QuietWindow" in read(demo / "resources/client/mobarena.client.mixins.json")
    assert (
        not slog.exists() and not clog.exists() and not (cwd / "isolated-v14").exists()
    )
    with socket.socket() as s:
        s.bind(("127.0.0.1", port))
    catalog = json.loads(
        read(demo / "resources/main/data/mobarena/mobarena/catalog/default.json")
    )["professions"]
    selected = (settings.heroes or ",".join(heroes)).split(",")
    cases = [(h, k) for h in selected for k in settings.keys.split(",")]
    if settings.only:
        cases = [tuple(v.rsplit("_", 1)) for v in settings.only.split(",")]
    assert len(cases) == len(set(cases)) and all(h in catalog and not catalog[h].get("hidden") for h, k in cases)
    if case_fn is check_case:
        assert all(k in ("basic", "q", "w", "e", "r") for h, k in cases)
    put(out / "cases.json", json.dumps(cases))
    si = subprocess.STARTUPINFO()
    si.dwFlags |= subprocess.STARTF_USESHOWWINDOW
    si.wShowWindow = 0
    with slog.open("wb") as serverlog, clog.open("wb") as clientlog:
        p = Popen(
            args("Server") + ["nogui"],
            cwd=cwd,
            creationflags=CREATE_NO_WINDOW,
            stdin=PIPE,
            stdout=serverlog,
            stderr=STDOUT,
        )
        print("Test server", p.pid, "port", port, flush=True)
        c = None
        try:
            wait_for(p, slog, "Done (", 120)
            c = Popen(
                args("Client")
                + [
                    "--username",
                    "ArenaPreview",
                    "--width",
                    "1280",
                    "--height",
                    "720",
                    "--quickPlayMultiplayer",
                    f"127.0.0.1:{port}",
                ],
                cwd=ccwd,
                creationflags=CREATE_NO_WINDOW,
                stdin=DEVNULL,
                stdout=clientlog,
                stderr=STDOUT,
                startupinfo=si,
            )
            print("Test client", c.pid, f"master volume {QA_MASTER:.0%}", flush=True)
            wait_for(c, slog, "ArenaPreview joined", 120)
            time.sleep(3)
            act("time set noon\nweather clear\n>esc")
            if training:
                for _ in range(60):
                    if "QA_TRAINING_READY" in log(slog):
                        break
                    act(">hub training\nwait 1")
                wait_for(p, slog, "QA_TRAINING_READY", 3)
                time.sleep(2)
            for hero, k in cases:
                case_fn(hero, k)
            if training:
                act(">hub home\nwait .7")
        finally:
            if c and c.poll() is None:
                try:
                    op("finish")
                except RuntimeError:
                    windows(c.pid, True)
                try:
                    c.wait(timeout=14)
                except subprocess.TimeoutExpired:
                    windows(c.pid, True)
                    try:
                        c.wait(timeout=5)
                    except subprocess.TimeoutExpired:
                        c.terminate()
                        c.wait(timeout=5)
            if p.poll() is None:
                send("stop")
                try:
                    p.wait(timeout=45)
                except subprocess.TimeoutExpired:
                    p.terminate()
                    p.wait(timeout=10)
                    raise
            print("done", p.returncode, c and c.returncode, flush=True)


if __name__ == "__main__":
    prepare()
    execute()
    import runpy

    runpy.run_module("report", run_name="__main__")
