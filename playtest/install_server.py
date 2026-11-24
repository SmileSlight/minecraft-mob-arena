"""Install the project's game files and pinned upstream dependencies into one test instance."""
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
BUNDLE = ROOT / "playtest" / "bundle"
MODULES = {"MobCore": "mob-core", "MobShop": "mob-shop", "MobWardrobe": "mob-wardrobe"}
DATA = "MobArena-Gameplay-1.21.4.zip"
ICONS = "MobArena-SkillIcons-1.21.4.zip"
PAPER_SHA = "5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc"
# Paper build 232 (Fill v3), the upstream JAR named in its META-INF/download-context,
# and the ProtocolLib GitHub release asset. Always verify downloads before installation.
UPSTREAM = [
    ("paper-1.21.4-232.jar", "paper.jar",
     f"https://fill-data.papermc.io/v1/objects/{PAPER_SHA}/paper-1.21.4-232.jar", PAPER_SHA),
    ("mojang_1.21.4.jar", "cache/mojang_1.21.4.jar",
     "https://piston-data.mojang.com/v1/objects/4707d00eb834b446575d89a61a11b5d548d8c001/server.jar",
     "1066970b09e9c671844572291c4a871cc1ac2b85838bf7004fa0e778e10f1358"),
    ("ProtocolLib-5.4.0.jar", "plugins/ProtocolLib.jar",
     "https://github.com/dmulloy2/ProtocolLib/releases/download/5.4.0/ProtocolLib.jar",
     "ee2e7ab9b5386f2d103081c4d108e61b1035df2ca692b53d6e2409fb1f5caccf"),
]
USER_AGENT = "MobArena-playtest/1.0 (https://github.com/SmileSlight/minecraft-mob-arena)"


def digest(path):
    hasher = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            hasher.update(chunk)
    return hasher.hexdigest()


def matches(path, expected):
    return path.is_file() and digest(path) == expected


def store(stream, target, expected):
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(dir=target.parent, prefix=".install-", delete=False) as out:
        temp = Path(out.name)
    try:
        with temp.open("wb") as out:
            shutil.copyfileobj(stream, out, 1 << 20)
        if digest(temp) != expected:
            raise ValueError(f"SHA-256 校验失败：{target.name}")
        os.replace(temp, target)
    finally:
        temp.unlink(missing_ok=True)


def install(source, target, expected):
    if not matches(target, expected):
        with source.open("rb") as handle:
            store(handle, target, expected)


def bundled():
    names = {f"{name}.jar" for name in MODULES} | {DATA, ICONS}
    checks = {}
    for line in (BUNDLE / "SHA256SUMS.txt").read_text(encoding="utf-8").splitlines():
        match = re.fullmatch(r"([0-9a-fA-F]{64})\s+\*?(\S+)", line)
        if not match or match[2] not in names or match[2] in checks:
            raise ValueError("随仓库提供的 SHA256SUMS.txt 格式错误。")
        checks[match[2]] = match[1].lower()
    if set(checks) != names:
        raise ValueError("SHA256SUMS.txt 未包含全部三个插件和两个资源包。")
    files = {name: (BUNDLE / name, value) for name, value in checks.items()}
    for source, expected in files.values():
        if not matches(source, expected):
            raise ValueError(f"随仓库提供的文件缺失或校验失败：{source.name}")
    return files


def build_files(java):
    project = ET.parse(ROOT / "pom.xml").getroot()
    paper = project.findtext("{*}properties/{*}paper.version", "")
    if not paper.startswith("1.21.4-"):
        raise ValueError("此启动器仅用于已保留的 1.21.4 历史试玩包，不能构建/加载当前 1.21.11 插件。"
                         "请按 docs/handoff-basic-v3.zh-CN.md 在独立目录验证新候选版，勿直接升级旧世界。")
    for script in ("build_datapack.py", "build_skill_pack.py"):
        subprocess.run([sys.executable, "-X", "utf8", str(ROOT / "tools" / script)], cwd=ROOT, check=True)
    env = os.environ.copy()
    # The executable can be an absolute JDK path or a command resolved by the caller.
    executable = shutil.which(java)
    if not executable:
        raise ValueError(f"找不到 Java：{java}")
    selected = Path(executable).resolve()
    if (selected.parent / ("javac.exe" if os.name == "nt" else "javac")).is_file():
        env["JAVA_HOME"] = str(selected.parent.parent)
        env["PATH"] = str(selected.parent) + os.pathsep + env.get("PATH", "")
    wrapper = [str(ROOT / "mvnw.cmd")] if os.name == "nt" else ["sh", str(ROOT / "mvnw")]
    # Clean only the modules. The reactor root target contains the just-built packs.
    subprocess.run(wrapper + ["-B", "-ntp", "-pl", ",".join(MODULES.values()),
                              "-Dmaven.test.skip=true", "clean", "package"], cwd=ROOT, env=env, check=True)
    version = ET.parse(ROOT / "pom.xml").getroot().findtext("{*}version")
    files = {f"{name}.jar": ROOT / module / "target" / f"{name}-{version}.jar"
             for name, module in MODULES.items()}
    files.update({name: ROOT / "target" / name for name in (DATA, ICONS)})
    return {name: (path, digest(path)) for name, path in files.items()}


def prepare_server(work: Path, java: str, build: bool = False) -> Path:
    server = work / "server"
    files = build_files(java) if build else bundled()
    for filename, dest, url, expected in UPSTREAM:
        target = server / dest
        if matches(target, expected):
            continue
        cached = work / "cache" / filename
        if not matches(cached, expected):
            print(f"下载 {filename} …", flush=True)
            request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            try:
                with urllib.request.urlopen(request, timeout=90) as response:
                    store(response, cached, expected)
            except OSError as exc:
                raise OSError(f"无法下载 {filename}。可重试，或将官方文件放到 {cached} 后再启动。\n{url}\n{exc}") from exc
        install(cached, target, expected)

    destinations = {f"{name}.jar": server / "plugins" / f"{name}.jar" for name in MODULES}
    destinations[DATA] = server / "world" / "datapacks" / DATA
    destinations[ICONS] = work / "packs" / ICONS
    for name, (source, expected) in files.items():
        install(source, destinations[name], expected)

    # Versions formerly used MobCore-X.Y.Z.jar etc.; retain a copy outside Paper's scan path.
    for name in MODULES:
        for old in (server / "plugins").glob(f"{name}-*.jar"):
            if re.fullmatch(rf"{name}-\d+\.\d+\.\d+(?:-[\w.-]+)?\.jar", old.name):
                backup = work / "previous-plugins" / digest(old) / old.name
                backup.parent.mkdir(parents=True, exist_ok=True)
                old.replace(backup)
    return server
