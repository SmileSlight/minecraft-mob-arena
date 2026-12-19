"""Strict, read-only terrain cutaway interface check; does not claim in-game acceptance.

Checks the CPU/GPU std140 contract and retains vanilla 1.21.11 terrain sampling.
The mapped client jar is supplied explicitly or found in the local Loom cache.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import re
import zipfile


ROOT = Path(__file__).resolve().parents[1]
CLIENT = ROOT / "src/client"


def code(value: str) -> str:
    return re.sub(r"\s+", "", re.sub(r"//[^\n]*|/\*.*?\*/", "", value, flags=re.S))


def functions(value: str, name: str) -> list[str]:
    result = []
    for match in re.finditer(r"\bvec4\s+" + name + r"\([^)]*\)\s*\{", value):
        begin, end, depth = match.start(), match.end(), 1
        while depth and end < len(value):
            depth += (value[end] == "{") - (value[end] == "}")
            end += 1
        if depth:
            raise AssertionError(f"Unbalanced {name}")
        result.append(code(value[begin:end]))
    return result


def java_body(value: str, signature: str) -> str:
    start = value.index(signature)
    begin = value.index("{", start)
    end, depth = begin + 1, 1
    while depth and end < len(value):
        depth += (value[end] == "{") - (value[end] == "}")
        end += 1
    assert depth == 0, f"Unbalanced {signature}"
    return re.sub(r"//[^\n]*|/\*.*?\*/", "", value[begin:end], flags=re.S)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--minecraft-jar", type=Path)
    args = parser.parse_args()
    jar = args.minecraft_jar
    if jar is None:
        jars = list((Path.home() / ".gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-clientonly").glob("1.21.11-*/minecraft-clientonly-1.21.11-*.jar"))
        if len(jars) != 1:
            raise SystemExit("Provide --minecraft-jar for the mapped vanilla 1.21.11 client jar")
        jar = jars[0]
    java = (CLIENT / "java/dev/mobarena/fullmod/client/CameraOcclusion.java").read_text("utf-8")
    shader = CLIENT / "resources/assets/mobarena/shaders/core/camera_roof"
    vert, frag = shader.with_suffix(".vsh").read_text("utf-8"), shader.with_suffix(".fsh").read_text("utf-8")
    with zipfile.ZipFile(jar) as archive:
        vanilla_v = archive.read("assets/minecraft/shaders/core/terrain.vsh").decode()
        vanilla_f = archive.read("assets/minecraft/shaders/core/terrain.fsh").decode()
    for name in ("sampleNearest", "sampleRGSS"):
        assert functions(frag, name) == functions(vanilla_f, name), f"Vanilla {name} sampling drift"
    assert functions(vert, "minecraft_sample_lightmap") == functions(vanilla_v, "minecraft_sample_lightmap"), "Lightmap drift"
    for assignment in (
        "vec3 pos = Position + (ChunkPosition - CameraBlockPos) + CameraOffset;",
        "gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);",
        "vertexColor = Color * minecraft_sample_lightmap(Sampler2, UV2);",
    ):
        assert code(assignment) in code(vert) and code(assignment) in code(vanilla_v), assignment
    assert "MAX_CELLS = 128" in java and "RoofCells[128]" in frag, "Cell budget mismatch"
    assert "(4 + MAX_CELLS) * 16" in java and "int index = 64" in java, "std140 byte budget mismatch"
    fields = re.search(r"uniform MobaRoof\s*\{(.*?)\};", frag, re.S).group(1)
    assert re.findall(r"vec4\s+(\w+)(?:\[128\])?;", fields) == ["RoofFocusCount", "RoofMin", "RoofMax", "RoofStyle", "RoofCells"], "std140 field order mismatch"
    for offset in (0, 4, 8, 12, 16, 20, 24, 32, 36, 40, 48, 52, 56):
        assert f"putFloat({offset}," in java, f"Missing uniform offset {offset}"
    assert "precompilePipeline(pipeline).isValid()" in java, "Cutaway pipeline guard missing"
    bind = java_body(java, "public static void bind(")
    assert not re.search(r"\b(upload|prepareFrame|mapBuffer|createCommandEncoder|rotate|precompilePipeline)\s*\(", bind), "GPU resource mutation inside active terrain pass"
    assert "uploadedRevision != revision" in bind, "Missing prepared-frame binding invariant"
    resolve = java_body(java, "public static Vec3 resolve(")
    returns = re.findall(r"\breturn\s+([^;]+);", resolve)
    assert returns and all(expr.strip() == "intended" for expr in returns), "Wall or shader failure can change the MOBA lens distance"
    assert "if (CELLS.isEmpty()) return intended;" in resolve and "maskFrame = renderFrame;" in resolve, "Missing terrain mask lifetime guard"
    trace = java_body(java, "private static void trace(")
    assert "trace(client, focus, floor)" in resolve and "LivingHealthBars.overheadAnchor(" in resolve, "Hero or health bar clearance missing"
    assert "collect(client, center)" in trace and "center.getY() >= floor" in trace, "Wall cutaway or base-course protection missing"
    assert "upload((float)(focus.y - actor.y), (float)rise);" in resolve and "fail(failure);" in resolve, "Pre-pass upload or failure handling missing"
    failed = java_body(java, "private static void fail(")
    assert "disabled = true;" in failed and "reset();" in failed, "Failed upload must invalidate cursor mask"
    assert "public static Snapshot snapshot()" in java, "Native fixture diagnostics missing"
    assert "MobaCamera.active()" in java and "maskFrame == renderFrame" in java, "Current MOBA frame scope missing"
    assert "client.level != maskWorld" in java and "client.player != maskPlayer" in java, "Cursor world/player snapshot guards missing"
    assert "from.distanceToSqr(eye)" in java and "camera.position().distanceToSqr(eye)" in java, "Cursor camera snapshot guard missing"
    assert "BlockGetter.traverseBlocks" in java and "clipWithInteractionOverride" in java, "Native cursor shape traversal missing"
    assert "CELLS.contains(cell)" in java and "CombatVisibility.region(client, hit)" in java, "Cursor exact-cell/region guard missing"
    assert "MASK_STATES.get(cell) != state" in java, "Cursor changed-block snapshot guard missing"
    assert "insideOpening(entry) && insideOpening(exit)" in java, "Opaque far-face cursor guard missing"
    assert "localBounds.maxY > 1" in java and "localBounds.minX < 0" in java, "Extended cursor shape guard missing"
    assert "CameraOcclusion.clipCursor(client, origin, end)" in (CLIENT / "java/dev/mobarena/fullmod/client/MobaCamera.java").read_text("utf-8"), "MOBA cursor integration missing"
    assert "CameraOcclusion.beginFrame();" in (CLIENT / "java/dev/mobarena/fullmod/client/mixin/CameraCursorFrameMixin.java").read_text("utf-8"), "Cursor frame hook missing"
    assert not re.search(r"\b(setBlock|setBlockAndUpdate|removeBlock|destroyBlock|setSectionDirty|setDirty|allChanged|needsUpdate)\s*\(", java), "World or section mutation in cutaway"
    assert "RenderPass;setPipeline" in (CLIENT / "java/dev/mobarena/fullmod/client/mixin/CameraOcclusionMixin.java").read_text("utf-8"), "Terrain pass hook missing"
    registered = json.loads((CLIENT / "resources/mobarena.client.mixins.json").read_text("utf-8"))["client"]
    assert all(name in registered for name in ("CameraOcclusionMixin", "CameraSectionOcclusionMixin", "CameraCursorFrameMixin")), "Cutaway mixin missing"
    assert not (CLIENT / "resources/assets/minecraft/shaders").exists(), "Vanilla shader namespace override"
    assert "localRoofCutaway();" in frag and "if (color.a < ALPHA_CUTOUT) discard;" in frag and "apply_fog" in frag, "Cutout or fog path missing"
    cut = java_body(frag, "void localRoofCutaway(")
    assert "discard" not in cut and "fragColor" not in cut, "A local wall must retain its lit texels"
    assert "gl_FragDepth = gl_FragCoord.z;" in cut and "max(gl_FragCoord.z, rearDepth)" in cut, "Depth must only move away from the lens"
    print("PASS camera cutaway: 128-cell/2112-byte CPU-GPU contract, vanilla terrain sampling/light/fog, scoped pipeline/mixins, fixed lens with wall cutaway, no world/section mutation")
    print("Boundary: source/interface verification only; GPU compilation and sealed-roof/canopy/solid-wall/F5/resource-reload acceptance require the live client.")


if __name__ == "__main__":
    main()
