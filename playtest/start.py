"""Run the project's local Minecraft 1.21.4 playtest on macOS or Windows."""
import argparse
from contextlib import contextmanager
from functools import partial
import hashlib
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import threading

ROOT = Path(__file__).resolve().parents[1]
PACK = "MobArena-SkillIcons-1.21.4.zip"
EULA = "https://www.minecraft.net/eula"


def java21():
    candidates = []
    exe = "java.exe" if os.name == "nt" else "java"
    if os.getenv("JAVA_HOME"):
        candidates.append(Path(os.environ["JAVA_HOME"]) / "bin" / exe)
    if sys.platform == "darwin":
        home = subprocess.run(["/usr/libexec/java_home", "-v", "21"], capture_output=True, text=True)
        if home.returncode == 0:
            candidates.append(Path(home.stdout.strip()) / "bin/java")
    if shutil.which(exe):
        candidates.append(Path(shutil.which(exe)))
    if os.name == "nt" and os.getenv("APPDATA"):
        base = Path(os.environ["APPDATA"]) / ".minecraft/runtime/java-runtime-delta"
        candidates.extend([base / "bin/java.exe", base / "windows-x64/java-runtime-delta/bin/java.exe"])
    for candidate in candidates:
        if candidate.is_file():
            info = subprocess.run([str(candidate), "-version"], capture_output=True, text=True, errors="replace")
            if info.returncode == 0 and re.search(r'version "21(?:[.+\-"]|$)', info.stderr + info.stdout):
                return str(candidate)
    raise ValueError("请先安装 JDK 21 并设置 JAVA_HOME。下载地址 https://adoptium.net/temurin/releases/?version=21")


@contextmanager
def locked_instance(work):
    work.mkdir(parents=True, exist_ok=True)
    with (work / ".playtest.lock").open("a+b") as handle:
        if not handle.tell():
            handle.write(b"0")
            handle.flush()
        handle.seek(0)
        try:
            if os.name == "nt":
                import msvcrt
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
            else:
                import fcntl
                fcntl.flock(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except OSError as error:
            raise ValueError("这个试玩目录已经被另一份启动器使用，请先在原控制台输入 stop。") from error
        yield


def configure(server, pack, port, pack_port):
    props = server / "server.properties"
    settings = {
        "server-ip": "127.0.0.1", "server-port": str(port), "online-mode": "true", "level-name": "world",
        "resource-pack": f"http://127.0.0.1:{pack_port}/{PACK}",
        "resource-pack-id": "07299f6b-110b-4c50-8f66-46bfa01c04ac",
        "resource-pack-sha1": hashlib.sha1(pack.read_bytes()).hexdigest(),
    }
    if not props.exists():
        settings.update({"motd": "MobArena | Local playtest", "max-players": "6", "difficulty": "normal",
                         "gamemode": "survival", "spawn-protection": "0", "view-distance": "6",
                         "simulation-distance": "4"})
    lines = props.read_text(encoding="latin-1").splitlines() if props.exists() else []
    lines = [line for line in lines if not any(
        re.match(r"^\s*" + re.escape(key) + r"(?:\s*[:=]|\s+|$)", line) for key in settings)]
    lines.extend(f"{key}={value}" for key, value in settings.items())
    with tempfile.NamedTemporaryFile(dir=server, delete=False) as temp:
        temp.write(("\n".join(lines) + "\n").encode("latin-1"))
    Path(temp.name).replace(props)


def accepted(server, consent):
    path = server / "eula.txt"
    if path.exists() and re.search(r"(?mi)^\s*eula\s*=\s*true\s*$", path.read_text(encoding="utf-8")):
        return
    if not consent and sys.stdin.isatty():
        consent = input(f"请阅读 Minecraft EULA（{EULA}）。同意在这台电脑开服请输入 yes：").strip().lower() == "yes"
    if not consent:
        raise ValueError(f"首次启动需要服主同意 Minecraft EULA（{EULA}）。")
    path.write_text("eula=true\n", encoding="utf-8")


def start_server(args):
    from install_server import prepare_server
    from savegame import restore_if_new
    work = args.instance.expanduser().resolve()
    if args.port == args.pack_port or not all(0 < p < 65536 for p in (args.port, args.pack_port)):
        raise ValueError("服务端和资源包需要两个不同的有效端口。")
    java = java21()
    with locked_instance(work):
        # Reserve the pack port before touching the instance or starting a second Paper.
        handler = partial(SimpleHTTPRequestHandler, directory=str(work / "packs"))
        with ThreadingHTTPServer(("127.0.0.1", args.pack_port), handler) as packs:
            with socket.socket() as check:
                check.bind(("127.0.0.1", args.port))
            restored = restore_if_new(work / "server")
            if restored:
                print("已将仓库中的试玩存档恢复到", work / "server", flush=True)
            server = prepare_server(work, java, build=args.build)
            configure(server, work / "packs" / PACK, args.port, args.pack_port)
            accepted(server, args.accept_eula)
            threading.Thread(target=packs.serve_forever, daemon=True).start()
            print(f"游戏地址 127.0.0.1:{args.port}。在此控制台输入 stop 保存并关服。", flush=True)
            try:
                with subprocess.Popen([java, "-Xms512M", "-Xmx2G", "-Dfile.encoding=UTF-8",
                                       "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
                                       "-Dterminal.jline=false", "-Dterminal.ansi=false",
                                       "-jar", "paper.jar", "--nogui"], cwd=server) as game:
                    try:
                        return game.wait()
                    except KeyboardInterrupt:
                        # The foreground JVM also receives the console interrupt and saves the world.
                        return game.wait()
            finally:
                packs.shutdown()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_subparsers(dest="mode", required=True)
    server = modes.add_parser("server", help="打开本机试玩服务器后台")
    server.add_argument("--instance", type=Path, default=ROOT / ".playtest", help="存放本机世界和运行文件")
    server.add_argument("--port", type=int, default=25565)
    server.add_argument("--pack-port", type=int, default=18764)
    server.add_argument("--build", action="store_true", help="从当前工作区源码重新构建插件和材质")
    server.add_argument("--accept-eula", action="store_true", help=f"表示服主已阅读并同意 {EULA}")
    modes.add_parser("client", help="打开官方 Minecraft 启动器")
    args = parser.parse_args()
    if args.mode == "client":
        from client import launch_client
        launch_client()
        return 0
    return start_server(args)


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, RuntimeError, subprocess.CalledProcessError) as exc:
        sys.exit(f"试玩启动失败：{exc}")
