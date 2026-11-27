"""Restore the private playtest save into a fresh Paper server directory."""

import hashlib
import json
from pathlib import Path, PurePosixPath
import shutil
import tempfile
from zipfile import ZipFile


SAVES = Path(__file__).resolve().parent / "saves"


def restore_if_new(server: Path, saves: Path = SAVES) -> bool:
    """Install the bundled save once. An existing nonempty server takes precedence."""
    if server.exists() and any(server.iterdir()):
        return False

    manifest = json.loads((saves / "manifest.json").read_text(encoding="utf-8"))
    archive = saves / manifest["archive"]
    if archive.parent != saves or archive.stat().st_size != manifest["bytes"]:
        raise ValueError("测试存档文件或大小与清单不符，请重新拉取仓库。")

    server.parent.mkdir(parents=True, exist_ok=True)
    with archive.open("rb") as source:
        # New checkpoints may explicitly omit digests at the owner's request.
        # Historical manifests retain their existing integrity policy.
        if manifest.get("checksumPolicy") != "not-generated-user-request":
            digest = hashlib.sha256()
            for block in iter(lambda: source.read(1024 * 1024), b""):
                digest.update(block)
            if digest.hexdigest() != manifest["sha256"]:
                raise ValueError("测试存档 SHA-256 校验失败，请重新拉取仓库。")

        source.seek(0)
        with ZipFile(source) as bundle, tempfile.TemporaryDirectory(dir=server.parent) as tmp:
            staged = Path(tmp) / "server"
            staged.mkdir()
            if len(bundle.infolist()) != manifest["files"]:
                raise ValueError("测试存档文件数与清单不符。")
            for item in bundle.infolist():
                name = PurePosixPath(item.filename)
                if (name.is_absolute() or ".." in name.parts or "\\" in item.filename
                        or ":" in item.filename or not name.parts):
                    raise ValueError("测试存档中有无效路径。")
                parts = name.parts
                # Fabric passes its world directory, while historical Paper
                # archives contain several worlds below a server directory.
                if manifest.get("world") == server.name:
                    if parts[0] != server.name:
                        raise ValueError("单世界快照包含不属于本世界的文件。")
                    parts = parts[1:]
                    if not parts:
                        continue
                target = staged.joinpath(*parts)
                if item.is_dir():
                    target.mkdir(parents=True, exist_ok=True)
                    continue
                target.parent.mkdir(parents=True, exist_ok=True)
                with bundle.open(item) as entry, target.open("xb") as out:
                    shutil.copyfileobj(entry, out)

            # On Windows a directory rename requires an absent destination. rmdir
            # only succeeds for an empty directory, preserving any local progress.
            if server.exists():
                if any(server.iterdir()):
                    return False
                server.rmdir()
            staged.rename(server)
    return True
