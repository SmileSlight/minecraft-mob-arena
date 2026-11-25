# Fabric artwork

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
