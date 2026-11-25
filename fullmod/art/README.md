# Fabric artwork

The full roster reuses the released Java 1.21.11 artwork in
`playtest/bundle-paper-1.21.11/MobArena-SkillIcons-1.21.11.zip`. It does not
rebuild or synchronize the historical HTML editor. Hand-authored 0.2.0
skeleton assets are preserved when importing the archive.

From `fullmod/`:

```sh
python3 art/import_roster.py
python3 art/import_roster.py --check
python3 art/icons_3d.py
python3 art/icons_3d.py --check --preview
```

## Native relief skill icons

The current 140 skills use native JSON cuboid models, not a new painted shadow
layer on the historical PNGs. Each square icon has a two-unit backing, beveled
species-colored rim, raised semantic geometry and side-lit GUI presentation.
The inventory view is tilted 12 degrees around X and -18 degrees around Y.
Every relief has distinct geometry, using 14-63 elements including the backing.
The existing flat bitmaps, weapon meshes, world cast meshes and costumes are
not repainted or changed by this recipe.

`icons_3d.py` reads the current Fabric default professions and the shipped
semantic cast bindings. The 114 active/variant reliefs adapt their matching
cast silhouette for inventory use: long paths and flat floor shapes choose
a readable front/top projection, depth is compressed for shallow relief, and small
parts have a readable minimum thickness. Nonplanar rotations are voxelized
only in the icon copy; this does not change the original effect or collision.
The 26 passives have dedicated sculptures, such as the skeleton crosshair,
creeper fuse, dragon paired wings/crystal, warden ears/ribs, bee pollen cell,
piglin purse and slime recovery gel.

Native output lives in `assets/mobarena/models/item/icon3d/<hero>/<skill>.json`.
Stable `skill_icon/<hero>/<skill>` and kit inventory fallbacks select the new
reliefs; their first-/third-person branches still show the basic weapon.
The legacy importer retains installed native relief bindings when run again.
`icons-3d-manifest.json` records the identity, semantic source, geometry budget
and SHA-256 of every generated model. The check verifies all 140 identities,
finite positive-volume geometry, distinct shapes and installed selectors.

[All native model previews](previews/icons-3d.png) and
[direct 24-pixel model projections](previews/icons-3d-24px.png) are author
contact sheets. The latter rasterizes the geometry at 24 pixels directly; it
does not shrink the larger contact sheet. Index labels follow the manifest's
icon order. Per-hero sheets are under `previews/icons-3d/`.
These software projections average each face's original texture region for
legibility review. They are **not Minecraft screenshots** and do not prove
the exact game lighting, client filtering, GUI placement or runtime model
loading. The game uses the original sampled textures and native renderer.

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
