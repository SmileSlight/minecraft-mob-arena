# Fabric artwork

## Current verification override (2026-11-28)

The user has stopped hash/strict reproduction checking for the current work.
The commands below document earlier author environments and historical passes;
do not rerun their `--check` or digest audits for this batch. Generate only the
changed styles normally, compile both source sets, and record any targeted
visual/function verification separately. Package new products with
`python package_playtest.py build/libs/mobarena-VERSION.jar --skip-checksums`;
existing digest files describe historical products only.

## Design v8 author order

The current data owner is `tools/roster_v8.py --write`, not the historical
v6/Paper recipes. With Python/Pillow below, generate only changed costumes:

```sh
python3 art/hero_costumes.py --styles ender_dragon ender_dragon_grounded
python3 art/v8_skill_icons.py
python3 art/v8_catalog_bindings.py
python3 art/build_native_skill_scenes.py --skip-fingerprints
```

The v8 binding author retains hand display cases, weapons, costume models and
existing dedicated flat icons; it removes retired skill routes and explicitly
maps every automatic helper. It does not invoke the historical Pillager digest
guard or the v5 derived-model author. The five new boards provide 27 flat icons;
the status author adds 14 new glyphs without changing the retained ones. Source
review and software previews do not constitute in-game artwork acceptance.

## Retained v7 author environment

Use an isolated environment with [Pillow 13.0.0](requirements.txt). Strict
reproduction was verified on CPython 3.11.8 / Windows AMD64 with the official
`pillow-13.0.0-cp311-cp311-win_amd64.whl` (libjpeg-turbo 3.2.0), SHA-256
`d7710eb676e9bb68965cb045be0d333b4c0d7f9dfbaa7fbf121385b1588683d3`.
The [Windows wheel lock](requirements-windows-cp311.lock) is platform-specific;
other platforms use the version pin and must pass the same strict checks.
Do not install over the system Python. From the repository root:

```sh
python3 -m venv target/art-author-env
# Windows: target/art-author-env/Scripts/python.exe
target/art-author-env/bin/python -m pip install -r fullmod/art/requirements.txt
target/art-author-env/bin/python -B fullmod/art/hero_costumes.py --check
target/art-author-env/bin/python -B fullmod/art/hero_costumes.py --v7 --check
```

On Windows, use `--require-hashes -r fullmod/art/requirements-windows-cp311.lock`
to verify the tested wheel. The current roster has 34 heroes; the v7 selective
author preserves the existing non-v7 artwork. Full and selective mesh encoders
place Pillager after the three legacy mount rows, without reading the target's
key order as the expected output. These checks do not replace in-game visual QA.

## alpha.6 retained costume and weapon author handoff

This section describes the new author sources and reproduction order. It does
not assert an alpha.6 build, GPU comparison, animation or 1:1 fidelity pass;
see the [current progress](../../docs/progress.zh-CN.md) for actual results.
The Pillow 13 environment and strict byte comparison above still apply.

[costume_shapes.py](costume_shapes.py) is the single dispatch point for 13
retained humanoids and two mounts. Its `RETAINED_AUTHORS` map lazily selects
eight independent authors; `humanoid()` and `mount()` retain the existing
Skeleton, Pillager, v7 creature and Chicken-mount routes.

| Author | Styles |
| --- | --- |
| [retained_drowned_shapes.py](retained_drowned_shapes.py) | `drowned` |
| [retained_zombie_shapes.py](retained_zombie_shapes.py) | `zombie` |
| [retained_horse_shapes.py](retained_horse_shapes.py) | `skeleton_horse_rider`, `skeleton_horse_mount` |
| [retained_spider_jockey_shapes.py](retained_spider_jockey_shapes.py) | `spider_jockey`, `spider_mount` |
| [retained_spectral_shapes.py](retained_spectral_shapes.py) | `stray`, `wither_skeleton` |
| [retained_sculk_piglin_shapes.py](retained_sculk_piglin_shapes.py) | `warden`, `zombified_piglin` |
| [retained_piglin_shapes.py](retained_piglin_shapes.py) | `piglin`, `piglin_brute` |
| [retained_giant_void_shapes.py](retained_giant_void_shapes.py) | `enderman`, `iron_golem`, `mutant_zombie` |

Each author supplies `model(style)`, optionally `PALETTES[style]` with eight
base RGB colors and `EXTRA_MATERIALS[style]` with named local RGB colors.
Extra names cannot replace reserved base materials or leak into another
style. These are reference-derived colors; a bright eye or rune color does
not enable emission. Retained costumes keep normal-light rendering.

[hero_costumes.py](hero_costumes.py) reads these palettes/materials only in
the retained humanoid/mount branch and writes the actual bind-pose
`visualBounds` and `previewScale`. These support visual culling and inventory
framing; they do not mark the model `rig:monster`, change player/block
collision, or change gameplay, selection or pathfinding radii. Model size,
rider posture and weapon attachment still require runtime comparison.

Run this complete order from `fullmod/`, using the pinned interpreter above
(`python3` below stands for that interpreter). The explicit style list is
required: `--v7` alone does not generate these 15 retained styles.

```sh
python3 -B art/hero_costumes.py --styles drowned enderman iron_golem mutant_zombie piglin piglin_brute skeleton_horse_mount skeleton_horse_rider spider_jockey spider_mount stray warden wither_skeleton zombie zombified_piglin
python3 -B art/hero_costumes.py --v7
python3 -B art/retained_weapons.py
python3 -B art/roster_v5_art.py

python3 -B art/hero_costumes.py --styles drowned enderman iron_golem mutant_zombie piglin piglin_brute skeleton_horse_mount skeleton_horse_rider spider_jockey spider_mount stray warden wither_skeleton zombie zombified_piglin --check
python3 -B art/hero_costumes.py --v7 --check
python3 -B art/hero_costumes.py --check
python3 -B art/retained_weapons.py --check
python3 -B art/roster_v5_art.py --check
```

[retained_weapons.py](retained_weapons.py) is the authorized selective author
for Wither Skeleton's revised greatblade: exactly 18 existing weapon JSON
paths, with no PNG or gameplay writes. It uses the pure geometry helper in
[tools/weapon_art.py](../../tools/weapon_art.py), not the old Paper build
entry point. Validation checks atlas references, positive cuboid volume,
vanilla model coordinates in `[-16,32]`, and the existing holding-pose
contract. [roster_v5_art.py](roster_v5_art.py) canonically incorporates its
`build()`, `validate()`, weapon metadata and source hashes into derived
outputs and the manifest.

The selective weapon author must run **before** the roster-art author:
the latter intentionally refuses to overwrite differing retained item/model
outputs. This sequence writes the authorized 18 outputs first, then updates
the canonical derived manifest; it preserves that production guard.
The rider's lance uses the explicit `LEGACY_PROFILE` and
`legacy_geometry/frame/flat` recipe for the original nine-box base sword,
then applies its own features and thrust poses. It must not inherit the new
Wither Skeleton blade through whichever source model happens to be on disk.

Silverfish has a separate requested **2.5x visual override** in
[v7_monster_shapes_wave3.py](v7_monster_shapes_wave3.py). The complete rig,
child offsets and cuboids scale together around feet Y=24; original reference
images stay unchanged. Actual visual bounds and attachment metadata follow
the enlarged mesh, while collision and all three gameplay radii remain
unchanged. `hero_costumes.py --v7` generates this override. Reference parity,
new geometry reproduction and in-game fidelity are separate checks.

Multiplayer performance was accepted by the user without measurement and is
not scheduled by this handoff. Source/UV/author checks are not FPS/TPS or GPU
acceptance results.

## Historical beta.10 native scenes

The active catalog is Fabric v6: 33 heroes, 205 skill records and 87 statuses.
Do not run the historical v5 recipes below over it. From `fullmod/`:

```sh
python3 -B tools/roster_v6.py --check
python3 -B art/hero_costumes.py --check
python3 -B art/v6_skill_effects.py --check
python3 -B art/v6_skill_icons.py --check
python3 -B art/build_native_skill_scenes.py
python3 -B art/build_native_skill_scenes.py --check
python3 -B art/preview_native_scenes.py
python3 -B art/preview_native_scenes.py --check
```

The three `vfx_scenes_01_11.py`, `vfx_scenes_12_22.py` and
`vfx_scenes_23_33.py` modules explicitly author each skill stage. Shared status
and six-shield silhouettes live in `vfx_shared_scenes.py`. Their compiler writes
`assets/mobarena/native_skill_scenes.json`, `native_skill_scenes_report.json`
and the [coverage report](../../docs/skill-vfx-coverage.zh-CN.md).
Unknown skills fail instead of silently inheriting a generic slot effect.

`NativeSkillScenes` submits bounded native GPU geometry, not ItemDisplay or
armor-stand assemblies. Runtime regions provide actual targets, charge scale,
drag length and path tangents. Temporary terrain seams use exact server-owned
cells and lifetimes, never material scans of natural buildings. Hostile stack
marks read private caster-only metadata; victim Debuff HUD data stays public
to the victim. Invalid resource-pack scenes fall back safely after load-time
schema/mesh checks. See the [runtime handoff](../../docs/skill-vfx-runtime.zh-CN.md).

The preview exporter needs Python 3 and Pillow. Its 33 hero sheets plus one
six-shield sheet in [previews/native-scenes/](previews/native-scenes/) are
explicitly labeled `SOFTWARE / AUTHOR SPACE / NOT IN-GAME`. Mutually exclusive
variants are separate rows. These images prove only authored geometry and
hash closure, not actual Minecraft lighting, shaders, hit areas or fidelity.
The beta.10 work does not regenerate costume or skill-icon assets, and does
not synchronize HTML.

The historical Pillow 12.2.0 / libjpeg-turbo 3.1.4.1 reproduction gap was
resolved on 2026-11-28 by fixing the author environment above. The two isolated
environments decode the reference JPEG identically; their BOX-resized 12x12
`cloth` and `shaft` material samples differ. Pillow 12.2.0 reproduces the
reported 8,296 changed pixels / 9,592 changed channels (absolute difference 1),
while Pillow 13.0.0 reproduces the existing skeleton atlas, portrait and model
byte-for-byte. No asset was repainted, rewritten or accepted with a tolerance.
This identifies the observed resampling boundary, not the original author's
unrecorded environment. Archive parity remains separate from author checks
and actual Minecraft fidelity. The previous failure record remains in
[the verification limits](../../docs/skill-vfx-runtime.zh-CN.md#构建与验证).

## Historical 0.5.0 recipe

The local 0.5.0 catalog is authored by `tools/roster_v5.py`. Do not run the
historical importer below to restore a 26-hero catalog over it. After an explicit
rule edit, use these commands from `fullmod/`:

```sh
python3 tools/roster_v5.py --check
python3 art/roster_v5_art.py
python3 art/roster_v5_art.py --check
```

The v5 art recipe writes JSON only. It covers 33 heroes, 194 skill records,
142 active/alternate action bindings, 462 normal/empowered weapon frames,
33 portraits, 1178 reachable local models and 565 reproducible JSON outputs.
Seven new species/variants receive explicit horns, web braces, bone lances,
electrode cages, incisors and oversized claw geometry. GUI icons explicitly
inherit same-family existing PNGs; portraits use species-specific JSON geometry.
No PNG was repainted.
`roster_v5_art_manifest.json` records rule hashes and every derived output.
An optional local official 1.21.11 client JAR checks native outfit texture paths
without downloading or launching Minecraft.

The active costume renderer is `DefaultCostumes`: native mob rigs, seated rider
layers and variant overlays keep the original player collision box. The legacy
three-part costumes below are only a fallback, not the default 0.5.0 renderer.
Runtime regions provide the actual charge scale, drag length and channel timing
to both the GPU and model renderer. Instant release uses the original world
origin/direction cached by actor/serial for 60 ticks after the lease ends; the
cache is visual only. League controls show private attack range only while A is
held. Skill/status cooldowns use radial masks plus existing number/rank artwork;
charge stock is a separate client overlay, never an item-count cooldown.

These checks prove reproducibility and local reference closure, not graphical
Minecraft, Mixin loading, correct mounting poses, shaders, FPS or multiplayer.
HTML remains frozen. See [the 0.5.0 handoff](../../docs/handoff-fabric-0.5.0.zh-CN.md).

## Historical import and legacy presentation

The full roster reuses the released Java 1.21.11 artwork in
`playtest/bundle-paper-1.21.11/MobArena-SkillIcons-1.21.11.zip`. It does not
rebuild or synchronize the historical HTML editor. Hand-authored 0.2.0
skeleton assets are preserved when importing the archive.

From `fullmod/`:

```sh
python3 art/import_roster.py
python3 art/import_roster.py --check
```

## Skill icons

The hotbar, inventory and hero and training menus use 32×32 pixel art. Most
sprites come from Fabric 0.3.0. Run `python3 art/status_icons.py` to regenerate
the Enderman's Rift Echo passive icon and the HUD status sprites using the
current Fabric palette. The shipped roster covers 114 active skills and alternate
casts plus 26 passives. Each `skill_icon/<hero>/<id>` selector points to a
`minecraft:item/generated` model in `models/item/skill`. Its layer0 texture
is the matching PNG under `textures/item/skill`. Kit slots use the same flat
model for their inventory fallback. Left and right hands in first and third person
all select the hero’s 3D basic weapon. Cooldowns and rank badges are drawn over
the item by the client. [Skeleton and phantom icon samples](previews/icons-2d.png)

The reliefs from 0.3.1 and 0.4.0 remain available to artists.
`python3 art/icons_3d.py --check --preview` checks the archived models and
renders their [software contact sheet](previews/icons-3d.png).
The relief recipe only regenerates its models and manifest. The roster importer
owns the live skill and kit selectors.

The importer adds all 26 species weapons, normal/empowered six-frame series,
140 skill icons, 72 mechanic/color status icons and body symbols, public cast
meshes, projectiles and three-part costumes.
It creates `kit/<hero>/<slot>`, `skill_icon/<hero>/<skill>`, `portrait/<hero>`,
`weapon/<hero>/<frame>`, and `fx/cast/<hero>/<skill>` item selectors. The
source archive hash and semantic motion profiles are in
`assets/mobarena/arena_art.json`. The local-reference check reads models,
parents, selectors, textures and atlas sources, and checks the complete shipped
roster's bindings, without launching Minecraft or compiling code. Importing
again skips existing archive files; in particular it does not overwrite the
0.2.0 skeleton's authored meshes, textures, nocking or recoil assets.

The attack-range outline is client-owned and shown only for the local player's
equipped slot-one basic weapon, while alive, focused and outside screens,
overlays or skill aiming. The supported range is 0.1-64 blocks. It
projects the configured attack range onto nearby walkable surfaces, leaves gaps
behind obstructions and at large height changes, and samples 64 circle intervals
(65 endpoints, each with at most one floor ray and one visibility ray) every
two ticks. Movement and range-stat changes do not bypass this query budget;
range changes appear within two ticks. An independent per-world query clock
also prevents screen/weapon toggles from resetting the budget. It is a guide to
horizontal reach, not authorization
to hit through walls or across vertical distance.

`zone:<serial>:<hero>|<skill>` and `object:<kind>:<serial>` effects render the
server's actual position with two-tick interpolation. They do not independently
advance the gameplay path. Private aiming reads the current server catalog;
damaging regions, cooldowns and collisions remain server-authoritative.
`skill:<hero>|<skill>` is the accepted cast cue. IDs cannot contain `|`, so
namespaced hero and skill IDs remain unambiguous.

`basic_draw:<hero>[|charged]` starts the server's attack period.
`basic:<hero>|<serial>[|charged]` releases a uniquely identified projectile;
`basic_end:<hero>|<serial>` removes only that projectile, including when multiple
shots are in flight at high attack speed. Bow nocking/recoil and other weapons'
six-frame loops use that accepted period; one-tick attacks are not stretched to
two ticks. The renderer does not schedule damage, shots or audio independently.

Statuses use stable IDs, shared icon resources and semantic body symbols based
on their mechanic/color. `status:<id>` uses the recipient's entity ID and actual
remaining ticks; `status_end:<id>` clears the same recipient's presentation.
The wire sends only dynamic fields. Names and descriptions come from the
client's server-synchronized catalog, and shields use their source skill's icon
and name. New/custom statuses can supply artwork in a resource pack; an unknown
status uses the generic mark icon/symbol rather than hiding the player or failing.

For namespaced IDs, asset keys replace `:` with `/`: `example:dragon` becomes
`kit/example/dragon/basic`, and `example:root` becomes
`fx/status/example/root`. The datapack validator rejects colliding asset keys.
Custom assets may provide `weapon/<key>/<frame>`, `skill_icon/<hero>/<skill>`,
`portrait/<hero>`, `status_icon/<status>`, `fx/status/<status>` and
`fx/cast/<hero>/<skill>` under the `mobarena` resource namespace. Missing skill
or projectile art uses an existing species-appropriate icon/weapon or the
skeleton projectile; missing animation frames fall back to the available idle
mesh. This is a rendering fallback, not a change to the configured gameplay.

Non-skeleton appearances use the legacy species-specific three-part meshes.
They remain visual costumes on the original player hitbox, not native mob
entities or altered collision sizes. A costume must have all three selectors
(`outfit/<key>/body`, `left`, `right`) before the original body is hidden.
Within the 96-block costume budget, the base player, skin overlays, humanoid
armor, cape/wings and head attachments are suppressed; other players outside
that budget or without complete costume assets remain visible as vanilla
players. The original visibility flags are restored before the next avatar's
animation setup. Invisibility also hides the costume, outward status symbols
and third-person equipment/weapon, while the recipient still sees their status HUD.
First-person hands stay vanilla. The inventory's separate player preview keeps
the vanilla avatar rather than becoming blank; this scene does not submit a
world costume. The skeleton keeps its 0.2.0 wearable bone armor.
Sound playback is owned by the server; this renderer never duplicates it.

Resource closure and compilation do not prove first-person feel, lighting,
terrain placement, runtime mixin application, costume placement, frame rate,
audio playback or multiplayer timing. Those require graphical client acceptance.
Rendering caps at 1024 active timed cues and 2048 submitted mesh pieces per
frame; private range/aim and costumes are submitted before public timed cues.
