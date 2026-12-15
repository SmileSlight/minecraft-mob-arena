"""Export the remapped Fabric mod, launcher import and checksums for handoff."""
import argparse
import hashlib
import json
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


def entry(archive, path, data):
    info = ZipInfo(path, (1980, 1, 1, 0, 0, 0))
    # JARs are already compressed. Keeping the byte stream intact lets Git share
    # the embedded mod with the standalone release instead of sending it twice.
    info.compress_type = ZIP_STORED if path.endswith(".jar") else ZIP_DEFLATED
    archive.writestr(info, data)


def package(jar, dest, checksums=True):
    with ZipFile(jar) as mod:
        metadata = json.loads(mod.read("fabric.mod.json"))
        if mod.testzip() or metadata["id"] != "mobarena":
            raise ValueError("Expected an intact MobArena release JAR")
    version = metadata["version"]
    if jar.name not in (f"mobarena-{version}.jar", f"mobarena-skeleton-{version}.jar"):
        raise ValueError("Use the remapped release JAR from build/libs")
    dest.mkdir(parents=True, exist_ok=True)
    raw = jar.read_bytes()
    release = dest / jar.name
    release.write_bytes(raw)
    pack = dest / f"MobArena-Fabric-{version}.mrpack"
    index = {
        "formatVersion": 1, "game": "minecraft", "versionId": version, "name": metadata["name"],
        "files": [FABRIC_API],
        "dependencies": {"minecraft": metadata["depends"]["minecraft"],
                         "fabric-loader": metadata["depends"]["fabricloader"].removeprefix(">=")},
    }
    with ZipFile(pack, "w") as archive:
        entry(archive, "modrinth.index.json", json.dumps(index, indent=2, ensure_ascii=False).encode("utf-8"))
        entry(archive, "overrides/mods/" + jar.name, raw)
    if checksums:
        products = sorted([*dest.glob("*.jar"), *dest.glob("*.mrpack")], key=lambda product: product.name)
        checksum = "".join(f"{hashlib.sha256(f.read_bytes()).hexdigest()}  {f.name}\n" for f in products)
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
