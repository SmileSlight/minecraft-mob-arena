"""Export the remapped Fabric mod, launcher import and checksums for handoff."""
import argparse
import hashlib
import json
import shutil
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile, ZipInfo


ROOT = Path(__file__).resolve().parent
FABRIC_API = {
    "path": "mods/fabric-api-0.141.6+1.21.11.jar",
    "hashes": {
        "sha1": "c98467cbbaf4d197377266795ae015f4130d65b6",
        "sha512": "852d3682c4f353fd0ca86546af8578513e8bcf628377fa9d49c556bc59c5024c69ab56c92fc6dfba11fed19e4316a3f5636e7e07fd3d96f7043b531aef59b637",
    },
    "downloads": ["https://cdn.modrinth.com/data/P7dR8mSH/versions/6qAuTtLR/fabric-api-0.141.6%2B1.21.11.jar"],
    "fileSize": 2426039,
    "env": {"client": "required", "server": "required"},
}


def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def package(jar, dest, checksums=True):
    with ZipFile(jar) as mod:
        metadata = json.loads(mod.read("fabric.mod.json"))
        if mod.testzip() or metadata["id"] != "mobarena":
            raise ValueError("Expected an intact MobArena release JAR")
    version = metadata["version"]
    if jar.name not in (f"mobarena-{version}.jar", f"mobarena-skeleton-{version}.jar"):
        raise ValueError("Use the remapped release JAR from build/libs")
    dest.mkdir(parents=True, exist_ok=True)
    release = dest / jar.name
    if not release.exists() or not jar.samefile(release):
        shutil.copyfile(jar, release)
    pack = dest / f"MobArena-Fabric-{version}.mrpack"
    index = {
        "formatVersion": 1, "game": "minecraft", "versionId": version, "name": metadata["name"],
        "files": [FABRIC_API],
        "dependencies": {"minecraft": metadata["depends"]["minecraft"],
                         "fabric-loader": metadata["depends"]["fabricloader"].removeprefix(">=")},
    }
    with ZipFile(pack, "w") as archive:
        archive.writestr(ZipInfo("modrinth.index.json"), json.dumps(index, indent=2, ensure_ascii=False),
                         compress_type=ZIP_DEFLATED)
        # Keep the standalone JAR bytes and deterministic ZIP headers without buffering the JAR.
        info = ZipInfo("overrides/mods/" + jar.name)
        info.compress_type = ZIP_STORED
        info.file_size = release.stat().st_size
        with release.open("rb") as source, archive.open(info, "w") as target:
            shutil.copyfileobj(source, target, length=1024 * 1024)
    if checksums:
        products = sorted([*dest.glob("*.jar"), *dest.glob("*.mrpack")], key=lambda product: product.name)
        checksum = "".join(f"{sha256(f)}  {f.name}\n" for f in products)
        (dest / "SHA256SUMS").write_bytes(checksum.encode("ascii"))
        print(checksum, end="")
    else:
        print(f"Exported {release.name} and {pack.name}; checksum generation skipped.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--output", type=Path, default=ROOT / "dist")
    parser.add_argument("--skip-checksums", action="store_true",
                        help="Export only the new JAR/MRPACK without computing or updating historical digests")
    args = parser.parse_args()
    package(args.jar, args.output, checksums=not args.skip_checksums)
