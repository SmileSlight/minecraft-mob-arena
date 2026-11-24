"""Run the two ends of the isolated Fabric playtest with the pinned Gradle wrapper."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import uuid


ROOT = Path(__file__).resolve().parent
SERVER = ROOT / "run" / "server"
TESTER = "ArenaTester"
PORT = 25566


def prepare_server(accepted):
    SERVER.mkdir(parents=True, exist_ok=True)
    eula = SERVER / "eula.txt"
    if accepted:
        eula.write_text("eula=true\n", encoding="ascii")
    if not eula.exists() or "eula=true" not in eula.read_text().splitlines():
        raise SystemExit("阅读 https://www.minecraft.net/eula 并同意后，使用 server --accept-eula 启动。")

    properties = SERVER / "server.properties"
    if not properties.exists():
        properties.write_text(
            f"server-ip=127.0.0.1\nserver-port={PORT}\nonline-mode=false\n"
            "enforce-secure-profile=false\ngamemode=survival\nspawn-protection=0\n"
            "difficulty=normal\nlevel-type=minecraft:flat\nlevel-name=skeleton-practice\n"
            "generate-structures=false\nmotd=MobArena Skeleton Practice\n",
            encoding="ascii",
        )
    settings = dict(line.split("=", 1) for line in properties.read_text().splitlines()
                    if "=" in line and not line.startswith("#"))
    if settings.get("server-ip") != "127.0.0.1" or settings.get("server-port") != str(PORT):
        raise SystemExit(f"此启动器用于本机练习服，请检查 {properties} 的地址和端口。")

    # The Loom development profile uses the local server's offline UUID.
    offline_id = uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{TESTER}".encode()).digest(), version=3)
    opfile = SERVER / "ops.json"
    ops = json.loads(opfile.read_text(encoding="utf-8")) if opfile.exists() else []
    if not any(entry.get("uuid") == str(offline_id) for entry in ops):
        ops.append(dict(uuid=str(offline_id), name=TESTER, level=4, bypassesPlayerLimit=False))
        opfile.write_text(json.dumps(ops, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("side", choices=["server", "client"])
    parser.add_argument("--accept-eula", action="store_true", help="accept the Minecraft server EULA")
    parser.add_argument("--restore-checkpoint", action="store_true", help="restore the bundled practice world into a new instance")
    args = parser.parse_args()
    if args.restore_checkpoint and args.side != "server":
        parser.error("--restore-checkpoint applies to the server")
    if args.side == "server":
        prepare_server(args.accept_eula)
        if args.restore_checkpoint:
            sys.path.insert(0, str(ROOT.parent / "playtest"))
            from savegame import restore_if_new
            restored = restore_if_new(SERVER / "skeleton-practice", ROOT / "checkpoint")
            print("已恢复仓库中的练习世界。" if restored else "检测到本机练习世界，继续使用本机进度。", flush=True)
    wrapper = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    command = [wrapper, "--console=plain", "runServer" if args.side == "server" else "runClient"]
    raise SystemExit(subprocess.call(command, cwd=ROOT))


if __name__ == "__main__":
    main()
