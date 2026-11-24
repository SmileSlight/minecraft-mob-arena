"""Embed icons and game-preview meshes in the standalone editor. Run from any directory."""
import base64
import json
from pathlib import Path
import re
import struct
from zipfile import ZipFile

import preview_assets


ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / "mob-core/src/main/resources"
TEXTURES = ROOT / "skill-pack/assets/mobarena/textures/item/skill"


def main():
    professions = json.loads((RESOURCES / "professions.json").read_text(encoding="utf-8"))["professions"]
    keys = sorted(f"{hero}/{skill}" for hero, kit in professions.items() for skill in kit["skills"])
    icons = {}
    for key in keys:
        path = TEXTURES / f"{key}.png"
        image = path.read_bytes()
        if image[:8] != b"\x89PNG\r\n\x1a\n" or image[12:16] != b"IHDR":
            raise ValueError(f"{path}: expected a PNG texture")
        width, height = struct.unpack_from(">II", image, 16)
        if width != height or width == 0:
            raise ValueError(f"{path}: expected a square texture")
        icons[key] = base64.b64encode(image).decode("ascii")
    editor = RESOURCES / "editor.html"
    html = editor.read_text(encoding="utf-8")
    data = json.dumps(icons, separators=(",", ":"))
    marker = r'(<script type="application/json" id="skill-icons">).*?(</script>)'
    updated, count = re.subn(marker, lambda match: match[1] + data + match[2], html, flags=re.DOTALL)
    if count != 1:
        raise ValueError(f"{editor}: expected one skill-icons data element")
    pack = ROOT / "target/MobArena-SkillIcons-1.21.4.zip"
    with ZipFile(pack) as archive:
        prefix = "assets/mobarena/textures/item/hud/"
        hud = {key[len(prefix):-4]: base64.b64encode(archive.read(key)).decode("ascii")
               for key in archive.namelist() if key.startswith(prefix) and key.endswith(".png")}
    if not hud or "clock_face" not in hud:
        raise ValueError("Rebuild the skill resource pack before syncing the editor")
    def inject(script, body, raw=False):
        content = body if raw else json.dumps(body, ensure_ascii=False, separators=(",", ":")).replace("<", "\\u003c")
        if raw and "</script" in content.lower():
            raise ValueError("Inline preview renderer cannot contain a closing script tag")
        result, count = re.subn(r'(<script[^>]*id="' + re.escape(script) + r'"[^>]*>).*?(</script>)',
                               lambda m: m[1] + content + m[2], updated, flags=re.DOTALL)
        if count != 1:
            raise ValueError(f"{editor}: expected one {script} data element")
        return result
    updated = inject("hud-art", hud)
    updated = inject("starter", json.loads((RESOURCES / "professions.json").read_text(encoding="utf-8")))
    game = preview_assets.sources()
    updated = inject("game-preview-assets", game)
    updated = inject("game-preview-renderer", (ROOT / "tools/editor-game-renderer.js").read_text(encoding="utf-8"), raw=True)
    if updated != html:
        editor.write_text(updated, encoding="utf-8")
    print(f"{len(icons)} skill icons synchronized")
    print(json.dumps(preview_assets.summary(game), sort_keys=True))


if __name__ == "__main__":
    main()
