"""Run the two ends of the isolated Fabric playtest with the pinned Gradle wrapper."""
import argparse
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import tempfile
import uuid
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parent
SERVER = ROOT / "run" / "server"
TESTER = "ArenaTester"
PORT = 25566


def restore_if_new(world: Path, saves: Path = ROOT / "checkpoint", *, manual=False) -> bool:
    """Install one practice world without replacing local progress or merging the two saves."""
    if world.is_symlink() or (world.exists() and any(world.iterdir())):
        return False
    if manual and world.resolve() == (SERVER / "skeleton-practice").resolve():
        raise ValueError("独立试玩存档必须恢复到主练习服以外的目录。")

    manifest_path = saves / "manifest.json"
    if not manifest_path.is_file():
        raise FileNotFoundError(f"未找到本地存档清单 {manifest_path}。如需创建新世界，请去掉 --restore-checkpoint。")
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    entry = manifest["manualPlaytestCopy"] if manual else manifest
    archive = saves / entry["archive"]
    if (archive.parent != saves or archive.is_symlink() or archive.stat().st_size != entry["bytes"]
            or entry["world"] != world.name):
        raise ValueError("请检查练习存档的文件名、大小和目标世界目录。")

    world.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(archive) as bundle, tempfile.TemporaryDirectory(dir=world.parent) as tmp:
        if len(bundle.infolist()) != entry["files"]:
            raise ValueError("练习存档文件数与清单不符。")
        staged = Path(tmp) / world.name
        staged.mkdir()
        for item in bundle.infolist():
            name = PurePosixPath(item.filename)
            if (not name.parts or name.parts[0] != world.name or ".." in name.parts
                    or "\\" in item.filename or ":" in item.filename):
                raise ValueError("练习存档中有无效路径。")
            target = staged.joinpath(*name.parts[1:])
            if item.is_dir():
                target.mkdir(parents=True, exist_ok=True)
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            with bundle.open(item) as src, target.open("xb") as dest:
                shutil.copyfileobj(src, dest)
        if not (staged / "level.dat").is_file():
            raise ValueError("练习存档缺少 level.dat。")

        # Recheck after staging. Windows requires an absent target for the final rename.
        if world.exists():
            if world.is_symlink() or any(world.iterdir()):
                return False
            world.rmdir()
        staged.rename(world)
    return True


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
            "generate-structures=false\nmotd=MobArena Fabric\n",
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
    parser.add_argument("--restore-checkpoint", action="store_true", help="restore an optional local checkpoint into an empty world directory")
    args = parser.parse_args()
    if args.restore_checkpoint and args.side != "server":
        parser.error("--restore-checkpoint applies to the server")
    if args.side == "server":
        prepare_server(args.accept_eula)
        if args.restore_checkpoint:
            try:
                restored = restore_if_new(SERVER / "skeleton-practice")
            except (FileNotFoundError, ValueError) as exc:
                parser.error(str(exc))
            print("已恢复本地备份的练习世界。" if restored else "检测到本机练习世界，继续使用本机进度。", flush=True)
    wrapper = str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew"))
    command = [wrapper, "--console=plain", "runServer" if args.side == "server" else "runClient"]
    raise SystemExit(subprocess.call(command, cwd=ROOT))


if __name__ == "__main__":
    main()
